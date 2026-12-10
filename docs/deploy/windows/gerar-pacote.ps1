<#
  Gera, na máquina de desenvolvimento, o pacote completo para o servidor Windows.

  Faz: build do backend (com a suíte de testes), build do painel e monta a pasta
       pacote-producao\ com tudo no lugar certo, mais o zip dela:
         SmartAcessoWeb\backend\  smartacesso-web.jar, smartacesso-web.xml (modelo), instalar.ps1
         SmartAcessoWeb\painel\   build do painel
         SmartAcessoWeb\certs\    vazia (os certificados entram no servidor)
         nginx\                   nginx-svc.xml, conf\nginx.conf (Fase A), nginx-fase-b.conf
         VERSAO.txt               commits usados no build
  Não faz: não baixa WinSW, Nginx nem Java; não preenche senhas; não envia nada para o servidor.

  Uso (PowerShell, na pasta deste script):
    powershell -ExecutionPolicy Bypass -File .\gerar-pacote.ps1
  Opções: -PainelRepo <pasta do smart-acesso-web-app>  -Saida <pasta>  -PularTestes (só para ensaio)
          -JavaHome <pasta de um JDK 25> (sem ela, o script procura um JDK 25 instalado)
#>
[CmdletBinding()]
param(
    [string]$WebRepo = '',
    [string]$PainelRepo = '',
    [string]$Saida = '',
    [string]$JavaHome = '',
    [switch]$PularTestes
)

# Maven, npm e git escrevem em stderr; o resultado é conferido pelo código de saída.
$ErrorActionPreference = 'Continue'

function Write-Passo([string]$texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }
function Stop-Pacote([string]$texto) { Write-Host "ERRO: $texto" -ForegroundColor Red; exit 1 }

# PowerShell 5.1 não preenche $PSScriptRoot nos padrões do param: calcula aqui.
if (-not $WebRepo) { $WebRepo = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path }
if (-not $PainelRepo) { $PainelRepo = Join-Path (Split-Path $WebRepo -Parent) 'smart-acesso-web-app' }
if (-not $Saida) { $Saida = Join-Path $WebRepo 'target\pacote-producao' }
$modelos = $PSScriptRoot

foreach ($p in @((Join-Path $WebRepo 'mvnw.cmd'), (Join-Path $PainelRepo 'package.json'))) {
    if (-not (Test-Path $p)) { Stop-Pacote "Não encontrei $p. Use -WebRepo / -PainelRepo." }
}

Write-Passo 'Conferindo os repositórios'
$versao = @("Gerado em $(Get-Date -Format 'yyyy-MM-dd HH:mm')")
foreach ($repo in @($WebRepo, $PainelRepo)) {
    $nome = Split-Path $repo -Leaf
    $branch = (git -C $repo branch --show-current) 2>$null
    $commit = (git -C $repo rev-parse --short HEAD) 2>$null
    $sujo = (git -C $repo status --porcelain --untracked-files=no) 2>$null
    if ($branch -ne 'main') { Write-Host "ATENÇÃO: $nome está no branch '$branch', não no main." -ForegroundColor Yellow }
    if ($sujo) { Write-Host "ATENÇÃO: $nome tem alterações não commitadas; elas entram no pacote." -ForegroundColor Yellow }
    $versao += "${nome}: $branch $commit$(if ($sujo) { ' (com alterações locais)' })"
    Write-Host "$nome  $branch  $commit"
}

# O painel precisa sair com VITE_API_BASE_URL vazio: em produção ele chama /api no próprio endereço.
foreach ($nomeEnv in @('.env', '.env.local', '.env.production', '.env.production.local')) {
    $arq = Join-Path $PainelRepo $nomeEnv
    if ((Test-Path $arq) -and (Select-String -Path $arq -Pattern '^\s*VITE_API_BASE_URL\s*=\s*\S' -Quiet)) {
        Stop-Pacote "$arq define VITE_API_BASE_URL. Em produção ele fica vazio; remova ou renomeie o arquivo e rode de novo."
    }
}

Write-Passo 'Procurando o JDK 25'
# O backend compila com release 25; um JAVA_HOME antigo (ex.: 21 das estações) faz o Maven falhar.
function Test-Jdk25([string]$pasta) {
    if (-not $pasta) { return $false }
    $javac = Join-Path $pasta 'bin\javac.exe'
    if (-not (Test-Path $javac)) { return $false }
    return ((& $javac -version 2>&1 | ForEach-Object { "$_" }) -join ' ') -match 'javac 25(\.|$|\s)'
}
if (-not $JavaHome) {
    $candidatos = @($env:JAVA_HOME) + (
        @('C:\Program Files\Java', 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Microsoft',
          'C:\Program Files\Zulu', 'C:\Program Files\BellSoft', (Join-Path $env:USERPROFILE '.jdks')) |
        Where-Object { Test-Path $_ } |
        ForEach-Object { Get-ChildItem $_ -Directory } |
        Where-Object { $_.Name -match '25' } | Sort-Object Name -Descending | ForEach-Object FullName)
    $JavaHome = $candidatos | Where-Object { Test-Jdk25 $_ } | Select-Object -First 1
}
if (-not (Test-Jdk25 $JavaHome)) { Stop-Pacote 'Não achei um JDK 25. Instale o Temurin 25 ou passe -JavaHome <pasta do JDK 25>.' }
$env:JAVA_HOME = $JavaHome.TrimEnd('\')
Write-Host "JDK: $env:JAVA_HOME"

Write-Passo 'Backend: mvnw clean package'
Push-Location $WebRepo
try {
    if ($PularTestes) {
        Write-Host 'ATENÇÃO: testes pulados. Este jar não deve ir para produção.' -ForegroundColor Yellow
        & .\mvnw.cmd -q clean package -DskipTests
    } else {
        & .\mvnw.cmd -q clean package
    }
    if ($LASTEXITCODE -ne 0) { Stop-Pacote 'O build do backend falhou (veja a saída acima). Nada foi empacotado.' }
} finally { Pop-Location }
$jar = Get-ChildItem (Join-Path $WebRepo 'target') -Filter 'smartacesso-web-*.jar' |
    Where-Object { $_.Name -notlike '*-plain.jar' -and $_.Name -notlike '*sources*' } | Select-Object -First 1
if (-not $jar) { Stop-Pacote 'Não achei o jar em target\.' }

Write-Passo 'Painel: npm ci e npm run build'
Push-Location $PainelRepo
try {
    & npm.cmd ci --no-audit --no-fund
    if ($LASTEXITCODE -ne 0) { Stop-Pacote 'npm ci falhou.' }
    & npm.cmd run build
    if ($LASTEXITCODE -ne 0) { Stop-Pacote 'O build do painel falhou.' }
} finally { Pop-Location }
$dist = Join-Path $PainelRepo 'dist'
if (-not (Test-Path (Join-Path $dist 'index.html'))) { Stop-Pacote 'O build do painel não gerou dist\index.html.' }

Write-Passo "Montando $Saida"
if (Test-Path $Saida) { Remove-Item $Saida -Recurse -Force }
$raiz = Join-Path $Saida 'SmartAcessoWeb'
$backend = Join-Path $raiz 'backend'
$nginx = Join-Path $Saida 'nginx'
New-Item -ItemType Directory -Force $backend, (Join-Path $raiz 'painel'), (Join-Path $raiz 'certs'), (Join-Path $nginx 'conf') | Out-Null

Copy-Item $jar.FullName (Join-Path $backend 'smartacesso-web.jar')
Copy-Item (Join-Path $modelos 'smartacesso-web.xml') $backend
Copy-Item (Join-Path $modelos 'instalar.ps1') $raiz
Copy-Item (Join-Path $dist '*') (Join-Path $raiz 'painel') -Recurse
Copy-Item (Join-Path $modelos 'nginx-svc.xml') $nginx
Copy-Item (Join-Path $modelos 'nginx-fase-a.conf') (Join-Path $nginx 'conf\nginx.conf')
Copy-Item (Join-Path $modelos 'nginx-fase-b.conf') $nginx
Set-Content -Path (Join-Path $raiz 'certs\COLOQUE-OS-CERTIFICADOS-AQUI.txt') -Encoding UTF8 -Value @(
    'fullchain.pem e privkey.pem: certificado atual da porta 4443.',
    'painel-fullchain.pem e painel-privkey.pem: certificado do endereço do painel.',
    'Chaves privadas nunca vão para o Git nem para e-mail.')
$versao += "jar: $($jar.Name)$(if ($PularTestes) { ' (TESTES PULADOS - não usar em produção)' })"
Set-Content -Path (Join-Path $Saida 'VERSAO.txt') -Encoding UTF8 -Value $versao

$zip = "$Saida.zip"
if (Test-Path $zip) { Remove-Item $zip -Force }
Compress-Archive -Path (Join-Path $Saida '*') -DestinationPath $zip

Write-Passo 'Pronto'
$versao | ForEach-Object { Write-Host "  $_" }
Write-Host "Pasta: $Saida"
Write-Host "Zip:   $zip ($([math]::Round((Get-Item $zip).Length / 1MB, 1)) MB)"
Write-Host 'Próximo passo: guia rápido, etapa 2 (montar o servidor).'

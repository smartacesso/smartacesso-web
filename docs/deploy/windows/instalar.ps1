<#
  Instala a web nova num servidor Windows (Fase A do roteiro de implantação).

  Pré-requisitos (o script confere e para se faltar algo):
    C:\SmartAcessoWeb\backend\  smartacesso-web.jar, smartacesso-web.exe (WinSW-x64 2.x renomeado),
                                smartacesso-web.xml preenchido (sem PREENCHER)
    C:\SmartAcessoWeb\painel\   conteúdo do dist\ do painel (index.html na raiz)
    C:\SmartAcessoWeb\certs\    fullchain.pem, privkey.pem, painel-fullchain.pem, painel-privkey.pem
    C:\nginx\                   nginx.exe, conf\nginx.conf (nginx-fase-a.conf preenchido),
                                nginx-svc.exe (WinSW renomeado), nginx-svc.xml
    Temurin 25 instalado, no caminho que está no smartacesso-web.xml.

  O que faz: protege as pastas com senhas e chaves, registra e sobe os dois serviços, espera o health
  do backend e abre no firewall só as portas 443 e 4443. Pode rodar de novo: o que já existe é mantido.

  Não faz: não mexe no WildFly, no MySQL nem no banco; não liga as rotinas da Fase B.

  Uso, num PowerShell como Administrador:
    powershell -ExecutionPolicy Bypass -File .\instalar.ps1
#>
[CmdletBinding()]
param(
    [string]$Raiz = 'C:\SmartAcessoWeb',
    [string]$NginxDir = 'C:\nginx',
    # A primeira subida roda o Liquibase; o changeset 014 pode levar minutos em TB_PEDESTRE.
    [int]$EsperaHealthSegundos = 900
)

$ErrorActionPreference = 'Stop'

function Write-Passo([string]$texto) { Write-Host "`n==> $texto" -ForegroundColor Cyan }
function Stop-Instalacao([string]$texto) { Write-Host "ERRO: $texto" -ForegroundColor Red; exit 1 }

$admin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
    [Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $admin) { Stop-Instalacao 'Abra o PowerShell como Administrador.' }

$backend = Join-Path $Raiz 'backend'
$painel  = Join-Path $Raiz 'painel'
$certs   = Join-Path $Raiz 'certs'
$xmlBackend = Join-Path $backend 'smartacesso-web.xml'

Write-Passo 'Conferindo arquivos'
$obrigatorios = @(
    (Join-Path $backend 'smartacesso-web.jar'),
    (Join-Path $backend 'smartacesso-web.exe'),
    $xmlBackend,
    (Join-Path $painel 'index.html'),
    (Join-Path $certs 'fullchain.pem'),
    (Join-Path $certs 'privkey.pem'),
    (Join-Path $certs 'painel-fullchain.pem'),
    (Join-Path $certs 'painel-privkey.pem'),
    (Join-Path $NginxDir 'nginx.exe'),
    (Join-Path $NginxDir 'conf\nginx.conf'),
    (Join-Path $NginxDir 'nginx-svc.exe'),
    (Join-Path $NginxDir 'nginx-svc.xml')
)
$faltando = $obrigatorios | Where-Object { -not (Test-Path $_) }
if ($faltando) { Stop-Instalacao ("Faltam arquivos:`n  " + ($faltando -join "`n  ")) }

[xml]$cfg = Get-Content -Raw -Encoding UTF8 $xmlBackend
# Só os valores ativos contam: comentários do modelo podem citar PREENCHER.
$valores = @($cfg.service.executable, $cfg.service.arguments) + @($cfg.service.env | ForEach-Object value)
if ($valores | Where-Object { $_ -like '*PREENCHER*' }) { Stop-Instalacao "Ainda há PREENCHER em $xmlBackend." }
$confNginx = Join-Path $NginxDir 'conf\nginx.conf'
$linhas = Select-String -Path $confNginx -Pattern 'PREENCHER' -SimpleMatch |
    Where-Object { $_.Line.TrimStart() -notlike '#*' }
if ($linhas) {
    Stop-Instalacao ("Ainda há PREENCHER em $confNginx, linhas: " + (($linhas | ForEach-Object LineNumber) -join ', '))
}

# Java e Nginx escrevem em stderr; com ErrorActionPreference=Stop o PowerShell 5.1 trataria isso como erro.
function Invoke-Nativo([scriptblock]$bloco) {
    $anterior = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { & $bloco 2>&1 | ForEach-Object { "$_" } } finally { $ErrorActionPreference = $anterior }
}

$java = $cfg.service.executable
if (-not (Test-Path $java)) { Stop-Instalacao "java.exe não encontrado em '$java'. Corrija <executable> no XML." }
$versao = Invoke-Nativo { & $java -version } | Select-Object -First 1
if ($versao -notmatch '"25') { Stop-Instalacao "O backend precisa do Java 25; encontrado: $versao" }
Write-Host "Java: $versao"

$jwt = ($cfg.service.env | Where-Object { $_.name -eq 'JWT_SECRET' }).value
if (-not $jwt -or [Text.Encoding]::UTF8.GetByteCount($jwt) -lt 32) {
    Stop-Instalacao 'JWT_SECRET vazio ou com menos de 32 bytes. Use o mesmo jwt.secret do WildFly.'
}
$rotinas = $cfg.service.env | Where-Object { $_.name -like '*_ENABLED' -and $_.name -ne 'AGENDAMENTO_LIBERACAO_ENABLED' -and $_.value -eq 'true' }
if ($rotinas) {
    Write-Host ('ATENÇÃO: rotinas ligadas (' + (($rotinas | ForEach-Object name) -join ', ') + '). ' +
        'Com o WildFly no ar o trabalho sai duplicado; só ligue na Fase B.') -ForegroundColor Yellow
}

Write-Passo 'Protegendo as pastas com senhas e chaves (só SYSTEM e Administradores)'
foreach ($pasta in @($backend, $certs)) {
    # SIDs: funcionam em Windows em qualquer idioma.
    & icacls $pasta /inheritance:r /grant:r '*S-1-5-18:(OI)(CI)F' '*S-1-5-32-544:(OI)(CI)F' | Out-Null
    if ($LASTEXITCODE -ne 0) { Stop-Instalacao "icacls falhou em $pasta" }
}
New-Item -ItemType Directory -Force (Join-Path $backend 'logs') | Out-Null

Write-Passo 'Serviço do backend'
if (-not (Get-Service -Name 'smartacesso-web' -ErrorAction SilentlyContinue)) {
    & (Join-Path $backend 'smartacesso-web.exe') install
    if ($LASTEXITCODE -ne 0) { Stop-Instalacao 'WinSW não instalou o serviço smartacesso-web.' }
}
if ((Get-Service smartacesso-web).Status -ne 'Running') { Start-Service smartacesso-web }

Write-Host "Esperando o health em 127.0.0.1:8090 (até $EsperaHealthSegundos s; a 1ª subida roda o Liquibase)..."
$limite = (Get-Date).AddSeconds($EsperaHealthSegundos)
$ok = $false
while ((Get-Date) -lt $limite) {
    try {
        $r = Invoke-RestMethod -Uri 'http://127.0.0.1:8090/sistema/actuator/health' -TimeoutSec 5
        if ($r.status -eq 'UP') { $ok = $true; break }
    } catch { }
    if ((Get-Service smartacesso-web).Status -ne 'Running') { break }
    Start-Sleep -Seconds 5
}
if (-not $ok) {
    Stop-Instalacao "O backend não respondeu UP. Veja $backend\logs\smartacesso-web.err.log e .out.log."
}
Write-Host 'Backend UP.' -ForegroundColor Green

Write-Passo 'Nginx'
New-Item -ItemType Directory -Force (Join-Path $NginxDir 'logs'), (Join-Path $NginxDir 'temp') | Out-Null
Push-Location $NginxDir
try {
    Invoke-Nativo { & .\nginx.exe -t } | Write-Host
    if ($LASTEXITCODE -ne 0) { Stop-Instalacao 'nginx -t acusou erro em conf\nginx.conf.' }
} finally { Pop-Location }
if (-not (Get-Service -Name 'nginx' -ErrorAction SilentlyContinue)) {
    & (Join-Path $NginxDir 'nginx-svc.exe') install
    if ($LASTEXITCODE -ne 0) { Stop-Instalacao 'WinSW não instalou o serviço nginx.' }
}
if ((Get-Service nginx).Status -ne 'Running') { Start-Service nginx }

Write-Passo 'Firewall: só 443 e 4443'
if (-not (Get-NetFirewallRule -DisplayName 'Smart Acesso HTTPS' -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName 'Smart Acesso HTTPS' -Direction Inbound -Protocol TCP `
        -LocalPort 443, 4443 -Action Allow | Out-Null
}
$expostas = Get-NetTCPConnection -State Listen -LocalPort 8090 -ErrorAction SilentlyContinue |
    Where-Object { $_.LocalAddress -notin @('127.0.0.1', '::1') }
if ($expostas) { Stop-Instalacao 'A porta 8090 está escutando fora do loopback. Confira --server.address no XML.' }

Write-Passo 'Pronto'
Write-Host 'Confira agora, de outra máquina:'
Write-Host '  - painel: https://<endereço do painel>/ com um usuário real'
Write-Host '  - uma estação continua logando e sincronizando (ainda pelo WildFly)'
Write-Host 'Logs: backend em' (Join-Path $backend 'logs') '; nginx em' (Join-Path $NginxDir 'logs')

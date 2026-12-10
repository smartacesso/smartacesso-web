# Teste local integrado (web nova + painel + estação + app)

Objetivo: rodar tudo numa máquina, com uma cópia do banco do legado, sem o WildFly. O legado pode continuar no ar
em produção; nada aqui fala com ele.

## 1. Banco

1. Suba um MySQL local (qualquer porta livre) e restaure nele um dump do banco do legado.
2. O Liquibase da web nova roda na subida: o que já existe no banco do legado fica `MARK_RAN`, o que falta é criado.
3. Não aponte para o banco de produção.

## 2. Web nova (backend)

No PC da portaria a 8080 é do TopData e a 8882 é do Core. Rode a web em outra porta, por exemplo 8090.

Variáveis obrigatórias (perfil `prod`):

| Variável | O que é |
|----------|---------|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `DB_URL` | `jdbc:mysql://127.0.0.1:<porta>/<banco>?useSSL=false&allowPublicKeyRetrieval=true` |
| `DB_USERNAME`, `DB_PASSWORD` | usuário do MySQL local |
| `JWT_SECRET` | segredo com pelo menos 32 bytes, gerado para o teste (não reaproveite o de produção) |

Opcionais:

| Variável | Para quê |
|----------|----------|
| `LINKS_URL_PUBLICA` | endereço do painel, terminado em `/` (ex.: `http://localhost:5180/`): base dos links de cadastro facial e de troca de senha |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_REMETENTE` | e-mails (sem `SMTP_HOST` ficam desligados) |
| `ALERTA_PERMANENCIA_ENABLED`, `RHID_ROTINAS_ENABLED`, `REPROCESSAR_CADASTROS_ERRO_ENABLED`, `SALESIANO_ENABLED` | rotinas automáticas; deixe `false` enquanto o legado de produção roda as mesmas rotinas no mesmo RHID/TOTVS |
| `SALESIANO_TOTVS_URL`, `SALESIANO_TOTVS_USUARIO`, `SALESIANO_TOTVS_SENHA` | integração Salesiano |

Subida:

```powershell
./mvnw spring-boot:run "-Dspring-boot.run.arguments=--server.port=8090 --server.address=127.0.0.1"
```

Confira `http://127.0.0.1:8090/sistema/actuator/health`.

## 3. Painel (front)

```powershell
$env:API_PROXY_TARGET = 'http://localhost:8090'; npm run dev
```

O Vite encaminha `/api` para `{API_PROXY_TARGET}/sistema/api`. As páginas públicas
(`/cadastroFacialPorLink.xhtml`, `/esqueci-senha`, `/redefinir-senha`, `/aprovacao-totem`) também saem daqui.

## 4. Estação (Core, TopData, Electron)

1. TopData e Core seguem como estão (8080 e 8882, só locais).
2. No desktop, em Configurações da estação (ou na tela de login, no primeiro acesso), troque a **URL do sistema**
   para `http://<ip-da-web>:8090/sistema`. O Core passa a usar `/sistema/restful-services` e
   `ws://<ip>:8090/sistema/ws/...` dessa URL.
   Em desenvolvimento também vale o endereço do painel (`http://localhost:5180/sistema`): o Vite repassa
   `/sistema` (REST e WebSocket) ao backend, como o Nginx em produção. Antes disso só `/api` era repassado e o
   login da estação dava 404.
3. A conta da máquina é criada no painel em **Cadastros → Cadastro de Máquinas** (login, senha forte e se é a
   estação principal). A Organização do login é a unidade organizacional do cliente.
4. Faça o login da estação de novo (`POST /login/estacao`): o `station-web.jwt` antigo foi emitido pelo legado e
   não vale na web nova se o `JWT_SECRET` for outro.
5. Confira no painel: Relatórios → Saúde das estações (batimento) e Dispositivos → Câmeras (estação principal
   conectada, Hikvision online).

## 5. Aplicativo

Use APK ou development build (push não funciona no Expo Go). No login do app, informe o servidor
`http://<ip-da-web>:8090`; o app chama `/sistema/restful-services/app`.

## 6. Roteiro mínimo

- Login no painel; cadastro rápido de um visitante; edição rápida.
- Estação: sincronismo (pedestres descem), passagem na catraca (log sobe), liberação manual pelo painel.
- Facial: link de pré-cadastro gerado pela estação → página pública → foto → face nas câmeras.
- Câmeras: atualizar inventário, testar câmera, sincronizar faces.
- Correspondência: cadastro na portaria → push e e-mail; retirada pelo app.
- App: login, convite de visitante, aprovação de login do app pelo painel (e-mail ao morador).
- Esqueci minha senha (com SMTP).

## 7. Volta

Para voltar a estação ao legado, troque de novo a URL do sistema no desktop e refaça o login da estação.

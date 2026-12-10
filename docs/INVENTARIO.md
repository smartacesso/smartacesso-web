# Inventário do legado e plano de migração

Fonte: `C:\ambiente\workspaces\smart-acesso-web` (EAR WildFly / Jakarta EE 10).

## Módulos do legado

| Módulo | Papel | Destino nesta reescrita |
|--------|--------|-------------------------|
| `ControleAcesso` | WAR JSF 4 + PrimeFaces 14 + RESTEasy + WebSocket | API REST neste repo; UI web em etapa posterior |
| `ControleAcesso-ejb` | 10 EJBs, 44 entidades, integrações | Services + JPA |
| `ControleAcesso-ear` | Empacote, context root `/sistema` | `server.servlet.context-path=/sistema` |
| `controle-acesso-pedestre` | App Android legado | Consome `/pedestre/*` (ainda não migrado) |
| `ControleAcesso-luxand-*` | Facial local | Fora do escopo desta etapa |
| `controleaccesso-swing` | Desktop catracas | Consome `/login/*`, `/access/*`, `/photo/*`, WS |

## Regras de negócio já portadas

1. **Multi-tenant por unidade** (`ClienteEntity.nomeUnidadeOrganizacional`).
2. **Login das estações** (`POST /login/do`, `POST /login/estacao`, `POST /login/station-refresh`), com JWT de estação no formato do `JwtUtil` do legado (typ=station, clienteId, estacaoId, nome, login; 24 h; refresh até 30 dias da emissão). Usuário: unidade existe → exatamente 1 usuário com o login → senha confere → usuário ATIVO → plano ATIVO com `fim >= agora` → registra `TB_ACESSO_SISTEMA`. Estação: mesma unidade e login exato, senha antiga passa a PBKDF2 no login. Acesso WEB exige `acessaWeb != false`.
3. **`GET /login/do` e `GET /login/interno` respondem 405**, como no legado atual.
4. **WebSocket só com JWT de estação**, como o `WebSocketAuthConfigurator` do legado. O token `{timestamp}-{id}-{hashSenha}` não é mais aceito.
5. **Matriz de permissões web** por perfil, com override por cliente; `ANALISTA` sem permissões padrão.
6. **Login app**: `login` e `cliente` em minúsculas, `removido is null` (não `false`), JWT 8h, exige `perfilApp`. Erro no formato `{message, code}` e a mesma resposta `INVALID_CREDENTIALS` para usuário inexistente e senha errada.

## API da estação (Fase 4): concluída

Tudo o que o Core (`smartAcesso`) e o desktop Electron chamam em `/restful-services/access`, `/photo` e `/ws/liberacao` existe na web nova, com o cliente sempre vindo do JWT de estação (os acessos cruzados por id do legado foram fechados):

- Sincronismo: `requestAll*`, `/access/request`, `registerlog`, `heartbeat`, `requestAccessHistory`, `requestStationConfig`/`updateStationConfig`, `saveBackupByUser`.
- Cadastros da estação: `uploadVisitantes`, `uploadLocais`, `uploadRegras`, `saveBiometry`/`deleteOneBiometry`, `/photo/*`, `checkDuplicates`, `garantirUniqueId`, `preencherUniqueIds`, `solicitarExcecao` (com push aos gerenciais).
- Liberação: `releaseTurnstile`, `releaseHikivision` e o canal `/ws/liberacao/{clienteId}`.
- Telas do desktop (DesktopParidadeApi e DesktopModulosApi): correspondências, avisos, totem, regras, usuários, estações, parâmetros, matriz, empresas, componentes, responsáveis, portaria, convites, login do app, relatórios (com Excel), ocupação, alteração em massa, cadastros com erro, configuração RHID, exportação de pedestres e fotos, link facial.

Não portados porque só o Swing legado chamava: `getLastVersion`, `uploadPhotos`, `downloadBackedUpPhotos`, `deleteFacialPhotos`, `deleteBiometry`, `saveBackup`, `getBackup`, `getBackupByUser`.

Lacunas conhecidas:

- `/pedestres/importar` (CSV) vem com a importação da Etapa 5.
- `/ws/pendente` não migrado (no legado o recebimento estava comentado: código morto). O inventário de câmeras passa a ser atualizado pelo ACK de `GET_STATUS`/`REFRESH_INVENTORY` da estação principal.
- Na lista de login do app, `documento` traz o CPF informado no pedido, como no legado.

## API do app e integrações (Etapa 4)

- API do app (`/restful-services/app`): todas as rotas que o `smartacessomobile` chama, só com o token do app (typ=app sem audiência web; o da web e o da estação são recusados), erros no formato `{message, code}` do legado. Sem token: `login`, `health` e `solicitar-login`. A senha nova (credenciais e pedido de acesso) sai em PBKDF2, que o legado também confere.
- Integração RHID/TOTVS: configuração pela web (`/api/v1/rhid`, permissões `WEB_CONFIG_RHID_*`), importação completa, incremental e parcial (TOTVS wsConsultaSQL → RHID, com mapa em `TB_CONFIG_RHID_MAPA`, preservação de cartão no PUT e pedestres opcionais) e exportação de AFD para disco. As rotinas automáticas existem, mas ficam desligadas (`RHID_ROTINAS_ENABLED=false`) enquanto o legado roda as dele.
- TOTVS Educacional (`POST /restful-services/educacional/alunos`): confere o token `TOTVS_EDUCACIONAL_TOKEN` e confirma; o processamento continua desligado, como no legado.
- Salesiano (TOTVS RM Educacional, sentença RDC.API.002): importação a cada 3 min, completa na primeira vez e logo depois da meia-noite, incremental nas outras; cria o cliente da coligada/filial, pessoas, empresa/departamento/cargo/centro de custo, login do app do responsável (CPF) e o vínculo responsável → aluno. Desligada por padrão; ligar com `SALESIANO_ENABLED` e `SALESIANO_TOTVS_URL/USUARIO/SENHA` (no legado o endereço e a senha estavam fixos no código). Diferença: se a consulta falhar, a data da última importação não avança (o legado avançava e perdia as alterações).
- "TOTVS RM" no legado = a fonte TOTVS do RHID (portada) + o TOTVS Educacional do Salesiano (portado). A integração TOTVS Protheus (`ImportarTotvsTask`) estava com o timer comentado e não foi portada.
- E-mail (SMTP, `SMTP_HOST` etc.): chegada e retirada de correspondência, login do app aprovado, link facial pela estação e troca de senha do painel.

## Telas e rotinas portadas depois da Fase 4

- Cadastro facial por link (pré-cadastro e convite) em página pública do painel, com os mesmos parâmetros; `/sistema/cadastroFacialPorLink.xhtml` e `cadastroAutoatendimento.xhtml` redirecionam ao painel (`LINKS_URL_PUBLICA`).
- Câmeras (`/cameras`): situação, inventário, sincronizar faces, listeners, horários, fotos, limpar erros, remover visitantes, liberar/testar câmera.
- Esqueci minha senha (`/esqueci-senha`, `/redefinir-senha`), no lugar de `alterarDados.xhtml`.
- Cadastro rápido (`/pedestres/rapido`, `/visitantes/rapido`), no lugar de `cadastroSimplificado.xhtml`.
- Reprocessamento automático dos cadastros com erro a cada 5 min (`REPROCESSAR_CADASTROS_ERRO_ENABLED`).
- Alteração em massa (`/alteracoes-em-massa`, antes `alteracoesEmMassa.xhtml`): empresa/departamento/centro de custo/cargo, sempre liberado, regra (com créditos, período e escala 3x3) e período de liberação com justificativa, para os marcados ou todos os filtrados.
- Menu do painel com os mesmos lugares do legado: Cadastro de Máquinas (`/estacoes`) e Cadastro de Locais em Cadastros.

## Não portado de propósito

- `/restful-services/facial/*`: só o servidor Luxand (facial legado opcional) usava.
- `/restful-services/pedestre/*`: API de um app antigo do pedestre, sem consumidor hoje.
- `/ws/pendente`: código morto no legado.
- `cadastroFacialExterno.xhtml` (3 fotos guardadas para baixar): era do facial antigo (parâmetro de reconhecimento facial da era Luxand); o link facial novo manda a face direto às câmeras Hikvision.

## Regras de negócio ainda não portadas (próximas etapas)

- Integrações Senior, SOC, AD, Sponte e Teknisa.
- Telas JSF restantes.

## Riscos críticos de segurança (legado)

| Risco | Tratamento nesta etapa | Pendente |
|-------|------------------------|----------|
| `/access/*`, `/photo/*`, `/facial/*` sem autenticação | Só JWT de estação, como o `StationApiAuthFilter` do legado (inclusive `access_token` na query e conferência de `client`/`idUser` com o token). Token do app e da web nova recusados | — |
| Token do app (sub = pedestre) e da web nova (sub = usuário) com o mesmo `typ=app` | Token da web nova leva `aud=web`; só ele autentica em `/api/**`. O do app continua no formato do legado | — |
| Token desktop contém hash da senha | Preservado por contrato Swing | Trocar por JWT quando o desktop for atualizado |
| Login GET com senha na query | Preservado em `/login/do` | Adicionar POST paralelo |
| SHA-256 sem salt | Dual hasher SHA-256 + BCrypt; upgrade desligado | Ligar upgrade após novo token |
| Secrets hardcoded (Teknisa, TOTVS, AES) | Não copiados | Externalizar na migração de cada integração |
| WebSockets sem auth | Handshake exige JWT de estação, de usuário ou token desktop do mesmo cliente; origens de navegador só as listadas | Migrar `/ws/pendente` (`/ws/liberacao` já migrado) |
| `/app/health` vazava paths | Health sem caminho de arquivo | — |
| Session web 7 dias | API stateless | UI futura com sessão curta |

## Estratégia

Strangler fig: o Spring Boot assume o mesmo context root `/sistema` e os mesmos paths REST. Clientes apontam para o novo host quando o contrato daquele grupo de endpoints estiver coberto por testes.

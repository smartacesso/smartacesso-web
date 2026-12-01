# Documentação WebSocket — Sincronização em Tempo Real com Estações Desktop

Este documento especifica o protocolo WebSocket exposto pelo backend **SmartAcesso Web** (`smartacesso-web`, Spring Boot) para sincronização em tempo real de cadastros, reconhecimento facial e comandos operacionais com clientes desktop (**SmartAcesso Core / Electron**, **Swing legado** ou novos consumidores).

---

## 1. Visão Geral e URLs dos Endpoints

O backend é servido com `server.servlet.context-path=/sistema`. Todas as URLs WebSocket incluem esse prefixo:

| Canal | Caminho (Path) | URL Local (dev) | URL Produção (TLS / proxy) | Finalidade |
|---|---|---|---|---|
| **Cadastro (principal)** | `/sistema/ws/cadastro/{clienteId}` | `ws://localhost:8080/sistema/ws/cadastro/{clienteId}` | `wss://<host>/sistema/ws/cadastro/{clienteId}` | Receber cadastros/atualizações de pedestres e visitantes em tempo real (fan-out + fallback facial). |
| **Cadastro (alias legado)** | `/sistema/ws/local/{clienteId}` | `ws://localhost:8080/sistema/ws/local/{clienteId}` | `wss://<host>/sistema/ws/local/{clienteId}` | Alias 100% equivalente ao canal `/ws/cadastro/{clienteId}`, mantido para compatibilidade direta com clientes Desktop Core (`WebSocketUrlFactory`) e Swing. |
| **Comandos** | `/sistema/ws/comando/{clienteId}` | `ws://localhost:8080/sistema/ws/comando/{clienteId}` | `wss://<host>/sistema/ws/comando/{clienteId}` | Receber comandos operacionais (`SYNC_ONE_FACE`, `SYNC_ALL_FROM_WEB`, `GET_STATUS`, etc.), devolver ACKs correlacionados por `requestId` e retransmitir `ACCESS_NOTIFICATION`. |

> **Observação sobre proxy reverso (Nginx):** em produção atrás de Nginx, configure `proxy_http_version 1.1`, `Upgrade`, `Connection "upgrade"`, `proxy_read_timeout` alto (ex.: `3600s`) e `client_max_body_size` compatível com payloads com foto Base64 (ex.: `10m`).

---

## 2. Autenticação no Handshake

Toda conexão WebSocket passa pelo `WebSocketAuthHandshakeInterceptor` antes do upgrade HTTP `101 Switching Protocols`.

### 2.1. Como enviar o token

O servidor procura o token na seguinte ordem de precedência:

1. **Header HTTP `Authorization`** *(recomendado para clientes Java/OkHttp/Node/Electron)*:
   ```http
   Authorization: Bearer <token>
   ```
   *(também aceita o token sem o prefixo `Bearer `)*.
2. **Header `Sec-WebSocket-Protocol`** *(útil em ambientes browser que não permitem header `Authorization`)*:
   ```http
   Sec-WebSocket-Protocol: bearer, <jwt>
   ```
3. **Query string** *(suportado por proxies/clientes legados — use sempre sob `wss://` em produção)*:
   ```text
   ?access_token=<token>
   ```
   ou
   ```text
   ?token=<token>
   ```

> **Dica de robustez:** assim como o Desktop Core (`OkHttpWebSocketConnection`), clientes nativos podem enviar o token tanto no header `Authorization: Bearer <token>` quanto no query param `access_token` para atravessar proxies corporativos que removem headers no upgrade.

### 2.2. Tipos de token aceitos

| Tipo de Token | Formato / Claims | Validação de Tenant (`clienteId`) |
|---|---|---|
| **JWT de Estação** *(recomendado)* | HS256 com `typ = "station"`, `sub = "<usuarioId/estacaoId>"`, `clienteId = <Long>`, opcional `estacaoId` | `claims.clienteId` deve ser exatamente igual ao `{clienteId}` do path. |
| **JWT de Usuário Web** | HS256 emitido por `POST /sistema/api/login` (`typ = "app"`, `sub = "<usuarioId>"`) | Usuário deve existir no banco, estar `ATIVO`, não removido e com `usuario.cliente.id == {clienteId}`. |
| **Token Desktop Legado** | `<timestamp>-<userId>-<hashSenha>` emitido por `GET /sistema/restful-services/login/do` | Usuário deve existir no banco, estar `ATIVO`, não removido, com hash compatível e `usuario.cliente.id == {clienteId}`. |

Tokens de pedestre (`typ = "pedestre"`) são **sempre recusados** nos canais desktop.

### 2.3. Modos de segurança (`smartacesso.websocket.auth-mode`)

- **`STRICT` *(padrão seguro)***: exige token válido em todas as conexões. Qualquer tentativa sem token ou com token inválido/expirado/de outro tenant é rejeitada antes do upgrade.
- **`COMPAT` *(opt-in explícito via `WEBSOCKET_AUTH_MODE=COMPAT`)***: permite conexões **sem token** exclusivamente para transição controlada de estações Swing legadas que ainda não enviam credenciais no WebSocket, registrando um `WARN` no log. Mesmo em modo `COMPAT`, se um token for enviado, ele é validado rigorosamente (tokens inválidos ou de outro tenant continuam sendo recusados).

### 2.4. Motivos e códigos HTTP de rejeição no handshake

| HTTP Status | Causa |
|---|---|
| `400 Bad Request` | `{clienteId}` ausente ou não numérico no path da URL. |
| `401 Unauthorized` | Token ausente (em modo `STRICT`), JWT inválido/expirado, assinatura incorreta, JWT sem `clienteId`/`sub`, usuário inexistente/inativo ou token desktop legado com hash inválido. |
| `403 Forbidden` | Token válido, mas pertence a outro `{clienteId}` (violação de isolamento de tenant) ou é token do tipo `pedestre`. |

---

## 3. Parâmetros de Conexão e Gestão de Sessões

### 3.1. Query parameters de identificação

| Parâmetro | Tipo | Obrigatório | Descrição |
|---|---|---|---|
| `principal` | `true` \| `false` \| `1` \| `yes` | Não (default `false`) | Indica se esta estação atua como **estação principal** da unidade (responsável por operações de hardware facial Hikvision e alvo preferencial de comandos exclusivos). |
| `access_token` / `token` | `string` | Depende | Credencial de autenticação quando não enviada via header `Authorization`. |
| `usuarioId` | `Long` | Não *(apenas `COMPAT`)* | Ignorado quando há token autenticado (o `usuarioId` vem sempre do token). Utilizado apenas em modo `COMPAT` sem token. |

Exemplo de URL completa (estação principal do cliente `10`):

```text
wss://acesso.empresa.com.br/sistema/ws/cadastro/10?principal=true&access_token=<JWT>
wss://acesso.empresa.com.br/sistema/ws/comando/10?principal=true&access_token=<JWT>
```

### 3.2. Regras de múltiplas estações e reconexão

- **Múltiplas estações por cliente:** várias máquinas podem se conectar simultaneamente ao mesmo `{clienteId}`. Cadastros são entregues em **fan-out** para todas as estações abertas daquele cliente.
- **Substituição de sessão na reconexão:** quando uma estação com o mesmo `usuarioId` abre uma nova sessão no mesmo `{clienteId}`, o servidor fecha automaticamente a sessão anterior (`CloseStatus.NORMAL`), evitando duplicação de eventos no fan-out e falhando imediatamente eventuais esperas obsoletas.
- **Regra da estação `principal`:**
  - Quando existe exatamente **uma** sessão conectada com `principal=true` para o cliente, ela é selecionada como principal.
  - Se houver **duas ou mais** estações conectadas com `principal=true` simultaneamente sem uma estação principal designada na unidade, o servidor registra `WARN` e **não escolhe uma arbitrariamente** para comandos faciais exclusivos (evitando duplicidade em câmeras Hikvision). Garanta que apenas uma estação por unidade se conecte com `principal=true`.
- **Buffer máximo de mensagem:** o servidor configura **10 MB** (`10485760` bytes, ajustável em `smartacesso.websocket.max-text-message-buffer-size`) para acomodar cadastros com `fotoBase64` e listas de regras/biometrias.

---

## 4. Contrato do Canal `/ws/cadastro/{clienteId}` (e `/ws/local/{clienteId}`)

### 4.1. Mensagens enviadas pelo Servidor → Cliente

O servidor envia um objeto JSON compatível com `WebSocketPedestrianAccessTO` (`WebSocketPedestrianAccessDTO`). Campos nulos são omitidos (`JsonInclude.NON_NULL`).

#### Campos principais

| Campo | Tipo | Descrição |
|---|---|---|
| `id` | `number` | ID do pedestre/visitante no banco web (`TB_PEDESTRE.ID_PEDESTRE`). |
| `name` | `string` | Nome completo do pedestre/visitante. |
| `cardNumber` | `string` | Código do cartão de acesso normalizado (sem zeros à esquerda). |
| `tipo` | `string` | `"PEDESTRE"` ou `"VISITANTE"`. |
| `status` | `string` | `"ATIVO"` ou `"INATIVO"`. |
| `removido` | `boolean` | Indica exclusão lógica (`true`/`false`). |
| `cpf` | `string` | CPF somente dígitos (11 caracteres). |
| `rg` | `string` | RG do pedestre/visitante. |
| `sempreLiberado` | `boolean` | Flag de acesso sempre liberado. |
| `envioFacial` | `boolean` | No fan-out inicial de cadastro é **`false`** (a estação deve apenas persistir localmente e não disparar Hikvision neste momento). Em mensagens de fallback facial direcionadas apenas à principal é **`true`**. |
| `reenvioFacialObrigatorio` | `boolean` | Quando `true` (ex.: salvamento de visitante ou totem), indica que a estação principal deve repor crédito e forçar o reenvio da face às câmeras mesmo que já enviada anteriormente. |
| `fotoBase64` | `string` | Foto JPEG codificada em Base64 (sem prefixo `data:image/...;base64,`). String vazia `""` quando sem foto. |
| `uuidLocal` | `string` | UUID do local padrão associado ao pedestre/visitante. |
| `uniqueId` | `string` | UUID único da entidade. |
| `idEmpresa` | `number` | ID da empresa visitada (para visitantes) ou da empresa do colaborador. |
| `idLocal` / `idTemp` | `number` | Campos opcionais de paridade legada. |
| `lastAccess*` | vários | Campos opcionais (`lastAccessDirection`, `lastAccessDateEpoch`, `lastAccessStatus`, `lastAccessEquipament`, `lastAccessCard`, `lastAccessLocation`, `lastAccessReason`) usados em propagação de acesso. |
| `pedestreRegras` | `array` | Regras de acesso ativas vinculadas ao pedestre/visitante. |
| `biometrias` | `array` | Digitais cadastradas (`dedo`, `template` Base64, `sample` Base64). |

> **Formato de datas em `pedestreRegras` e `horarios`:** strings no padrão Gson US `MMM dd, yyyy h:mm:ss a` (ex.: `"Dec 01, 2026 12:00:00 AM"`), compatível simultaneamente com o parser do Swing legado (`SimpleDateFormat`) e com o `FlexibleDateDeserializer` do Desktop Core.

#### Exemplo real de payload recebido pelo cliente

```json
{
  "id": 501,
  "name": "Maria Visitante",
  "cardNumber": "84920174",
  "tipo": "VISITANTE",
  "status": "ATIVO",
  "removido": false,
  "cpf": "12345678901",
  "sempreLiberado": false,
  "envioFacial": false,
  "reenvioFacialObrigatorio": true,
  "fotoBase64": "/9j/4AAQSkZJRgABAQAAAQABAAD...",
  "uuidLocal": "uuid-portaria-1",
  "uniqueId": "8f2a9c41-4c9e-4c68-9e21-88a5b9a3d102",
  "idEmpresa": 5,
  "pedestreRegras": [
    {
      "id": 910,
      "idRegra": 99,
      "qtdeDeCreditos": 1,
      "qtdeTotalDeCreditos": 1,
      "tipo": "ACESSO_UNICO"
    }
  ]
}
```

### 4.2. ACK enviado pelo Cliente → Servidor (`/ws/cadastro/{clienteId}`)

Após concluir o upsert local do pedestre/visitante, o cliente responde em texto simples:

| Mensagem de ACK | Significado |
|---|---|
| `ok` | Upsert local concluído com sucesso. |
| `error` | Erro genérico ao processar o payload ou usuário desktop não logado. |
| `FotoErro` | Foto inválida/corrompida ou rejeitada na validação facial. |
| `UsuarioErro` | Erro ao cadastrar/atualizar usuário no equipamento. |
| `CartaoErro` | Erro relacionado ao cartão de acesso no equipamento. |

> **Importante:** o cliente deve responder `ok` logo após o upsert local, sem bloquear a resposta aguardando chamadas lentas à Hikvision (o servidor usa timeout padrão de `15s` quando aguarda ACK no canal de cadastro).

---

## 5. Contrato do Canal `/ws/comando/{clienteId}`

### 5.1. Envelope de comando (Servidor → Cliente)

```json
{
  "action": "SYNC_ONE_FACE",
  "requestId": "9c6f8e2a-4d1b-4c6f-a31b-3a94c5192f1e",
  "payload": {
    "pedestreId": 501,
    "forcarReenvio": true
  }
}
```

- `action` *(string, obrigatório)*: identificador do comando em `UPPER_SNAKE_CASE`.
- `requestId` *(string UUID)*: chave de correlação obrigatória para comandos que aguardam ACK. O cliente **deve** devolver exatamente o mesmo `requestId` no JSON de ACK.
- `payload` *(objeto, opcional)*: parâmetros específicos da ação.

### 5.2. Comandos suportados

| `action` | Destino | Timeout padrão | Payload principal | Comportamento esperado no cliente |
|---|---|---|---|---|
| `SYNC_ONE_FACE` | **Principal** | `20s` | `pedestreId`, `forcarReenvio` *(opcional)* | Busca o pedestre/visitante no banco local e envia a face para as câmeras Hikvision configuradas. Se `forcarReenvio=true`, ignora cache de dedup e reenvia a face. |
| `SYNC_ALL_FROM_WEB` | **Todas** (fire-and-forget no sync imediato) | `30s` | `full` (`false` = incremental, `true` = completo) | Inicia sincronização de dados a partir da API web (usado pelo `notificarSyncImediato`). |
| `SYNC_FACES` | **Principal** | `20s` | `dataInicio`, `dataFim`, `devicesToSync` | Agenda job de sincronização de faces nas câmeras Hikvision. |
| `REMOVE_VISITORS` | **Principal** | `30s` | `devicesToSync` | Remove visitantes das câmeras Hikvision. |
| `RETRY_HIKVISION` | **Principal** | `30s` | `devicesToSync` | Reprocessa pendências/erros na fila Hikvision. |
| `SYNC_PARAMETROS` | **Todas** | `60s` | `parametros` | Atualiza parâmetros locais da unidade. |
| `SYNC_SCHEDULES` | **Todas** | `30s` | — | Sincroniza planos de horário nas câmeras. |
| `SYNC_FINGERPRINTS` | **Todas** | `30s` | — | Sincroniza templates biométricos nas catracas. |
| `PUSH_ACCESSES_TO_WEB` | **Todas** | `30s` | — | Envia logs de acesso locais pendentes para o backend web. |
| `GET_STATUS` | **Estação alvo / Todas** | `15s` | — | Retorna status da estação, TopData e Hikvision (`cameraCount`, `turnstileCount`, `topDataOnline`, `hikivisionOnline`). |
| `GET_JOB` | **Estação alvo** | `15s` | `jobId` | Consulta progresso (`percent`, `jobStatus`) de um job assíncrono previamente aceito. |
| `REFRESH_INVENTORY` / `REFRESH_TURNSTILES` | **Todas** | `30s` | — | Atualiza inventário de câmeras e catracas da estação. |
| `APPLY_STATION_CONFIG` | **Estação alvo** | `15s` | `principalMode`, `topdataUrl`, `hikivision*` | Aplica configuração local da estação. |
| `APPLY_WEB_PREFERENCES` / `CONNECT_ALL_TURNSTILES` | **Estação alvo** | `120s` | — | Aplica preferências web ou reconecta todas as catracas. |
| `ACCESS_NOTIFICATION` | **Bidirecional (fan-out)** | — | `name`, `message`, `type`, `authorized`, `base64Image` | Quando enviado por uma estação ao servidor em `/ws/comando/{clienteId}`, o servidor retransmite automaticamente para **todas as demais estações** do mesmo `{clienteId}` (sem eco à origem). |

#### Exemplos de comandos

**`SYNC_ALL_FROM_WEB` (Sync imediato):**
```json
{
  "action": "SYNC_ALL_FROM_WEB",
  "requestId": "44d9e890-81c4-47fa-a91e-1d82908bf5a1",
  "payload": {
    "full": false
  }
}
```

**`ACCESS_NOTIFICATION` (Estação → Servidor → Demais estações):**
```json
{
  "action": "ACCESS_NOTIFICATION",
  "payload": {
    "name": "Maria Visitante",
    "message": "ENTRADA LIBERADA",
    "type": "VISITANTE",
    "authorized": true,
    "base64Image": "/9j/4AAQSkZJRg..."
  }
}
```

### 5.3. Formato exato de ACK (`WebSocketComandoAckDTO`)

Ao processar qualquer comando com `requestId`, o cliente deve responder no mesmo socket `/ws/comando/{clienteId}`:

```json
{
  "requestId": "9c6f8e2a-4d1b-4c6f-a31b-3a94c5192f1e",
  "action": "SYNC_ONE_FACE",
  "ok": true,
  "status": "ok",
  "message": "Face enviada para 2 dispositivo(s)."
}
```

#### Campos do ACK

| Campo | Tipo | Obrigatório | Descrição |
|---|---|---|---|
| `requestId` | `string` | **Sim** | Mesmo `requestId` recebido no comando (usado para correlação concorrente). |
| `action` | `string` | Recomendado | Mesmo `action` do comando recebido. |
| `ok` | `boolean` | **Sim** | `true` se executado/aceito com sucesso, `false` em erro ou recusa. |
| `status` | `string` | Recomendado | `"ok"`, `"accepted"`, `"busy"`, `"partial"` ou `"error"`. Quando `"busy"`, o backend classifica como `TipoResultadoComandoDesktop.BUSY`. |
| `message` | `string` | Recomendado | Mensagem descritiva do resultado ou motivo do erro. |
| `jobId` / `percent` / `jobStatus` | `string` / `int` / `string` | Opcional | Retornados em comandos assíncronos (`SYNC_FACES`, `GET_JOB`, etc.). |
| `cameraCount`, `turnstileCount`, `topDataOnline`, `hikivisionOnline`, `hikivisionConfigured`, `devices`, `turnstiles` | vários | Opcional | Retornados em comandos de inventário/status (`GET_STATUS`, `REFRESH_INVENTORY`, `REFRESH_TURNSTILES`). |

#### Mensagens especiais interpretadas pela fila facial (`SYNC_ONE_FACE`)

Quando `ok: false` em `SYNC_ONE_FACE`, o servidor analisa `message` para decidir entre retry, encerramento ou fallback:

- **Contém `"nao encontrado"` ou `"não encontrado"`**: o servidor entende que o upsert local do fan-out ainda não finalizou na principal e executa **até 3 retentativas** com backoff (`700ms * tentativa`). Se ainda não existir após os retries, dispara o payload completo com `envioFacial=true` no canal de cadastro como fallback.
- **Contém `"Pedestre sem cartao de acesso"` ou `"Pedestre sem foto local"`**: o servidor reconhece recusa definitiva de cadastro e encerra sem retry nem fallback.

---

## 6. Fluxos Fim-a-Fim

### 6.1. Cadastro automático no Totem de Visitantes (`POST /sistema/api/v1/totem-visitantes`)

Quando a empresa visitada tem `autoAtendimentoLiberado = true`:

```mermaid
sequenceDiagram
    participant Totem as Totem / Web App
    participant API as SmartAcesso Web (Spring Boot)
    participant CadWS as WS /ws/cadastro/{clienteId}
    participant CmdWS as WS /ws/comando/{clienteId}
    participant Principal as Estação Principal
    participant Sec as Estações Secundárias

    Totem->>API: POST /sistema/api/v1/totem-visitantes
    API->>API: Salva visitante, regra ACESSO_UNICO, crédito e foto (COMMIT)
    API-->>Totem: 200 OK (APROVADO_AUTOMATICAMENTE)
    Note over API: Disparo pós-commit (afterCommit), sem bloquear resposta HTTP
    API->>CadWS: Fan-out JSON (envioFacial=false, reenvioFacialObrigatorio=true)
    CadWS-->>Principal: WebSocketPedestrianAccessDTO
    CadWS-->>Sec: WebSocketPedestrianAccessDTO
    API->>CmdWS: Broadcast SYNC_ALL_FROM_WEB (full=false)
    CmdWS-->>Principal: SYNC_ALL_FROM_WEB
    CmdWS-->>Sec: SYNC_ALL_FROM_WEB
    opt ParametroCatalogo.ENVIO_FACIAL == true e visitante tem foto
        API->>API: Enfileira na fila facial serializada do cliente
        Note over API: Aguarda delay inicial (400ms) para upsert local assentar
        API->>CmdWS: SYNC_ONE_FACE (pedestreId, forcarReenvio=true) -> Principal
        CmdWS-->>Principal: SYNC_ONE_FACE
        Principal-->>CmdWS: ACK { requestId, ok: true, status: "ok" }
    end
```

Quando a empresa visitada tem `autoAtendimentoLiberado = false`, a solicitação fica pendente em `TB_CADASTRO_EXTERNO` e **nenhum** evento WebSocket de cadastro é disparado até a aprovação.

### 6.2. Cadastro ou edição normal de Pedestre / Visitante (`SalvarPedestreUseCase`)

1. O cadastro é validado e persistido em `TB_PEDESTRE`.
2. Após o **commit** da transação, o backend dispara `notificarCadastroMelhorEsforco(salvo, envioFacial, salvo.isVisitante())`:
   - Se não houver estação conectada para o cliente, registra log informativo e segue sem erro (a sincronização periódica busca o registro).
   - Se houver estações conectadas, realiza fan-out (`envioFacial=false`, `reenvioFacialObrigatorio=true` se visitante) para todas e, caso `ENVIO_FACIAL=true` e haja foto, enfileira `SYNC_ONE_FACE` na fila serializada do cliente.

### 6.3. Fila Facial Serializada por Cliente

- Cada `{clienteId}` possui uma fila dedicada com **1 envio facial por vez** para evitar sobrecarga/concorrência nas câmeras Hikvision:
  - **Fila de alta prioridade (`alta`)**: fluxos síncronos que aguardam confirmação real (`notificarCadastroAguardandoFacial`), com até 2 retries adicionais (`1500ms * tentativa`).
  - **Fila normal (`normal`)**: fluxos assíncronos de portaria/totem (`notificarCadastro` / `notificarCadastroMelhorEsforco`).
- **Fallback automático:** se o canal `/ws/comando/{clienteId}` estiver desconectado ou sem estação principal conectada (`principal_offline`), a fila envia o payload completo de cadastro com `envioFacial=true` diretamente à estação principal pelo canal `/ws/cadastro/{clienteId}` (com até 3 retries de backoff `2000ms * tentativa` se a principal reconectar no intervalo).

---

## 7. Boas Práticas para Clientes WebSocket

1. **Reconexão com backoff exponencial e jitter:** em caso de queda (`onClose`/`onFailure`), reconecte com atraso crescente (ex.: `1s → 2s → 5s → 10s → 30s` com jitter aleatório de ±20%) para evitar tempestade de reconexões após reinício do servidor.
2. **Heartbeat (Ping/Pong):** configure `pingInterval` no cliente (ex.: `25s`–`30s` no OkHttp/Node `ws`) para detectar conexões half-open e manter a conexão ativa através de NATs e proxies reversos.
3. **Renovação de token antes de reconectar:** se o handshake falhar com HTTP `401`, renove o JWT de estação antes de tentar novo upgrade; nunca fique em loop tentando conectar sem token no modo `STRICT`.
4. **Suporte a payloads grandes (foto Base64):** configure o cliente WebSocket para aceitar frames de texto de até **10 MB** (padrão do servidor).
5. **Idempotência no upsert local:** trate mensagens duplicadas de cadastro (ex.: fan-out + fallback + sync periódico) serializando o upsert por `id`/`uniqueId` no banco local.
6. **Não bloquear o ACK de cadastro:** ao receber mensagem em `/ws/cadastro/{clienteId}`, persista localmente, responda `"ok"` imediatamente e só processe integrações de hardware pesadas (Hikvision) de forma assíncrona ou quando receber `SYNC_ONE_FACE` em `/ws/comando/{clienteId}`.
7. **Correlação fiel de `requestId`:** sempre preserve e ecoe exatamente o campo `requestId` no JSON de ACK em `/ws/comando/{clienteId}`; múltiplos comandos podem trafegar em paralelo na mesma conexão.
8. **Apenas uma estação `principal=true` por unidade:** configure `principal=true` somente na estação master responsável pelas câmeras Hikvision. Todas as demais estações da mesma unidade devem conectar com `principal=false` (ou omitir o parâmetro).

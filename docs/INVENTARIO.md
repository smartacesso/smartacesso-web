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
2. **Login desktop** (regra de validação portada; o endpoint `POST /login/do` ainda não, ver Fase 4): unidade existe → exatamente 1 usuário com o login → senha confere → usuário ATIVO → plano ATIVO com `fim >= agora` → registra `TB_ACESSO_SISTEMA`. Acesso WEB exige `acessaWeb != false`.
3. **`GET /login/do` e `GET /login/interno` respondem 405**, como no legado atual.
4. **WebSocket só com JWT de estação**, como o `WebSocketAuthConfigurator` do legado. O token `{timestamp}-{id}-{hashSenha}` não é mais aceito.
5. **Matriz de permissões web** por perfil, com override por cliente; `ANALISTA` sem permissões padrão.
6. **Login app**: `login` e `cliente` em minúsculas, `removido is null` (não `false`), JWT 8h, exige `perfilApp`. Erro no formato `{message, code}` e a mesma resposta `INVALID_CREDENTIALS` para usuário inexistente e senha errada.

## Regras de negócio ainda não portadas (próximas etapas)

- Login das estações: `POST /login/do`, `POST /login/estacao`, `POST /login/station-refresh` (Fase 4).
- Sync incremental de pedestres/empresas/regras/locais/parâmetros/planos (`/access/request*`).
- Upload de visitantes, locais, regras, logs, biometria, fotos, backups.
- Dedup de logs de acesso e merge INDEFINIDO (`config.tempo.dispositivo`).
- Visitante, créditos, escalas, QR, totem, facial por link.
- Correspondência, avisos, responsáveis.
- Relatórios.
- Integrações RHID, Senior, TOTVS, SOC, AD, Sponte, Teknisa.
- WebSockets `/ws/liberacao` e `/ws/pendente/{clienteId}` (cadastro/local e comando já existem).
- Telas JSF.

## Riscos críticos de segurança (legado)

| Risco | Tratamento nesta etapa | Pendente |
|-------|------------------------|----------|
| `/access/*`, `/photo/*`, `/facial/*` sem autenticação | Exigem autenticação (`desktop-api-mode: REQUIRED`, como o `StationApiAuthFilter` do legado atual); endpoints ainda não migrados | Migrar com JWT de estação (Fase 4) |
| Token desktop contém hash da senha | Preservado por contrato Swing | Trocar por JWT quando o desktop for atualizado |
| Login GET com senha na query | Preservado em `/login/do` | Adicionar POST paralelo |
| SHA-256 sem salt | Dual hasher SHA-256 + BCrypt; upgrade desligado | Ligar upgrade após novo token |
| Secrets hardcoded (Teknisa, TOTVS, AES) | Não copiados | Externalizar na migração de cada integração |
| WebSockets sem auth | Handshake exige JWT de estação, de usuário ou token desktop do mesmo cliente; origens de navegador só as listadas | Migrar `/ws/liberacao` e `/ws/pendente` |
| `/app/health` vazava paths | Health sem caminho de arquivo | — |
| Session web 7 dias | API stateless | UI futura com sessão curta |

## Estratégia

Strangler fig: o Spring Boot assume o mesmo context root `/sistema` e os mesmos paths REST. Clientes apontam para o novo host quando o contrato daquele grupo de endpoints estiver coberto por testes.

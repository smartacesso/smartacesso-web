# Smart Acesso Web — Spring Boot

Reescrita incremental do monólito Jakarta EE / WildFly (`smart-acesso-web`) para Spring Boot 4.1 / Java 25.

Este repositório **não substitui o legado de imediato**. Ele preserva os contratos HTTP usados pelo desktop Swing, pelos apps móveis e pelo servidor facial, e migra funcionalidade por funcionalidade.

## Estado atual

Ver [Inventário](docs/INVENTARIO.md). O backend pode rodar sobre o MySQL do legado, ao lado dele (ver [ADR 0003](docs/adr/0003-convivencia-com-o-legado.md)).

Principais pontos já migrados:

- Fundação Spring Boot: segurança, JPA, Actuator, OpenAPI, testes.
- Login desktop: `GET /sistema/restful-services/login/action|do|interno`
- Health da API de sync: `GET /sistema/restful-services/access/action`
- Login do app: `POST /sistema/restful-services/app/login` e `GET /app/health`
- API do painel web (`/sistema/api/v1/...`): pedestres, visitantes, empresas, regras, usuários, permissões, parâmetros, correspondência, avisos do app e totem
- WebSocket de cadastro (`/ws/cadastro`, alias `/ws/local`) e de comando (`/ws/comando`)

Ainda **não** migrados: API de sincronismo da estação (`/access/*`, login de estação), fotos, biometria, WebSockets de liberação e pendente, API do aplicativo, integrações RHID e TOTVS educacional.

## Como rodar

Requisito: JDK 25 e Maven 3.9+ (ou o wrapper `./mvnw`). O perfil `dev` conecta ao MySQL local; inicie o serviço antes da aplicação.

```bash
# Não há perfil padrão: sem perfil a aplicação não sobe. O dev usa MySQL local
# e cria o usuário admin/123456 na unidade "desenvolvimento".
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- API base: http://localhost:8080/sistema
- Swagger: http://localhost:8080/sistema/swagger-ui.html
- Health: http://localhost:8080/sistema/actuator/health

Login desktop de exemplo:

```
GET /sistema/restful-services/login/do?unidadeName=desenvolvimento&loginName=admin&passwd=123456
```

## Perfis

| Perfil | Banco | DDL | Observação |
|--------|--------|-----|------------|
| `dev` | MySQL local | `none` + Liquibase | Bootstrap de dados de desenvolvimento |
| `test` | H2 | `create-drop` | Liquibase desabilitado; usado pelos testes |
| `prod` | MySQL | `validate` + Liquibase | Exige `JWT_SECRET` e `DB_*` |

Copie `.env.example` para `.env` e preencha os secrets. Nunca commite `.env`.

Para apontar para o MySQL do legado (o Liquibase só registra as migrações; ver ADR 0003):

```
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:mysql://host:3306/controle_acesso
DB_USERNAME=...
DB_PASSWORD=...
JWT_SECRET=...
```

## Testes

```bash
./mvnw test
```

Convivência com o legado (precisa de um MySQL com o schema de produção, só estrutura):

```powershell
$env:LEGADO_DB_URL="jdbc:mysql://127.0.0.1:3306/legado_estrutura"; $env:LEGADO_DB_USER="root"; .\mvnw.cmd test "-Dtest=ConvivenciaLegadoIT"
```

## Documentação

- [Inventário do legado e plano de migração](docs/INVENTARIO.md)
- [ADR 0001 — Arquitetura alvo](docs/adr/0001-arquitetura-alvo.md)
- [ADR 0002 — Segurança e compatibilidade](docs/adr/0002-seguranca-e-compatibilidade.md)
- [ADR 0003 — Convivência com o legado no mesmo MySQL](docs/adr/0003-convivencia-com-o-legado.md)
- [Nginx de convivência](docs/deploy/nginx-convivencia.conf)

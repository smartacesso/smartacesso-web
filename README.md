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
| `prod` | MySQL, SQL Server ou Oracle | `validate` + Liquibase | Exige `JWT_SECRET` e `DB_*` |

Copie `.env.example` para `.env` e preencha os secrets. Nunca commite `.env`.

Para apontar para o MySQL do legado (o Liquibase só registra as migrações; ver ADR 0003):

```
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:mysql://host:3306/controle_acesso
DB_USERNAME=...
DB_PASSWORD=...
JWT_SECRET=...
```

## Banco de dados: MySQL, SQL Server ou Oracle

O banco sai do `DB_URL`. Não há outra chave: o driver e o dialeto do Hibernate são escolhidos pela URL
(`BancoDeDadosConfig`). O mesmo changelog do Liquibase serve aos três; o caminho até `/sistema`, o contrato
de sincronismo com as estações e o JWT não mudam de banco para banco.

| Banco | Versões | `DB_URL` de exemplo |
|-------|---------|---------------------|
| MySQL | 5.7 (legado) e 8.x | `jdbc:mysql://host:3306/controle_acesso?useSSL=false&allowPublicKeyRetrieval=true` |
| SQL Server | 2019 ou mais novo | `jdbc:sqlserver://host:1433;databaseName=controle_acesso;encrypt=true;trustServerCertificate=true` |
| Oracle | 19c ou mais novo (23ai incluído) | `jdbc:oracle:thin:@//host:1521/SERVICO` |

Usuário e senha em `DB_USERNAME` e `DB_PASSWORD`, nos três. O usuário precisa criar tabelas, índices,
chaves e (no Oracle) sequências no banco/esquema da aplicação: o Liquibase cria o esquema na primeira subida
e cada versão nova aplica só o que falta.

**MySQL.** Nada mudou: os mesmos changesets, o mesmo `MySQLDialect`. Sem `serverTimezone` na URL.

**SQL Server.**
- Crie o banco antes (`CREATE DATABASE controle_acesso`), com collation que não diferencie maiúsculas, como o
  padrão `Latin1_General_CI_AS` (o MySQL também compara sem diferenciar). Texto fica em `varchar`; para guardar
  caracteres fora do Latin-1 use uma collation UTF-8 (`Latin1_General_100_CI_AS_SC_UTF8`).
- Habilite TCP/IP na instância (o SQL Server Express vem com TCP desligado). Para instância nomeada, use a porta
  fixa na URL ou `;instanceName=SQLEXPRESS` com o serviço SQL Server Browser ligado.
- Autenticação do SQL Server (usuário e senha). Autenticação do Windows (`integratedSecurity=true`) exige a DLL
  `mssql-jdbc_auth` no `java.library.path`; prefira usuário e senha.
- Tipos criados: `bigint IDENTITY`, `bit`, `datetime2(6)`, `varchar(n)`, `varchar(max)`, `varbinary(max)` para fotos
  e digitais. A numeração da correspondência usa a tabela `SEQ_CORRESPONDENCIA` (como o legado no SQL Server e
  como no MySQL), não uma sequência.

**Oracle.**
- Conecte com o dono do esquema (o Liquibase cria as tabelas no esquema do usuário da conexão). Para usar outro
  esquema: `SPRING_JPA_PROPERTIES_HIBERNATE_DEFAULT_SCHEMA`, `SPRING_LIQUIBASE_DEFAULT_SCHEMA` e
  `SPRING_DATASOURCE_HIKARI_CONNECTION_INIT_SQL="ALTER SESSION SET CURRENT_SCHEMA=ESQUEMA"` (as consultas nativas do
  sincronismo não levam prefixo de esquema).
- Banco com `NLS_CHARACTERSET` AL32UTF8. Texto em `VARCHAR2(n CHAR)` (tamanho em caracteres, como no MySQL),
  `CLOB` e `BLOB` para textos longos, fotos e digitais; `NUMBER(19)` com `GENERATED BY DEFAULT AS IDENTITY` nos ids;
  booleanos em `NUMBER(1)` (0/1), também no 23ai, igual ao legado; `TIMESTAMP(6)` nas datas e horas.
- No Oracle, texto vazio (`''`) é gravado como nulo. Campos que no MySQL ficam vazios descem nulos para a estação
  e para o aplicativo, como no legado em Oracle.
- Comparações de texto diferenciam maiúsculas no Oracle. Login, unidade organizacional e o login da estação são
  procurados como foram digitados no cadastro (no MySQL, `Admin` e `admin` dão no mesmo).

**Fuso.** Datas e horas são gravadas sem fuso, na hora local da JVM, nos três bancos (`datetime`/`datetime2`/
`TIMESTAMP`). Mantenha `-Duser.timezone=America/Sao_Paulo` na JVM, como hoje, e não ponha fuso na URL.

**Banco do legado em SQL Server ou Oracle.** Como no MySQL, o Liquibase só registra o que já existe e cria o que
falta. O dialeto do SQL Server aceita os ids `numeric(19,0)` que o Hibernate 5 do legado criou. Antes de apontar a
web para o banco de um cliente, rode-a numa cópia do banco: com `ddl-auto: validate` ela não sobe se uma coluna
estiver com tipo incompatível, e a mensagem diz qual. Último recurso, só depois de conferir a divergência:
`SPRING_JPA_HIBERNATE_DDL_AUTO=none`.

**Dialeto manual.** `SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT` prevalece sobre a escolha pela URL.

## Testes

```bash
./mvnw test
```

A suíte roda em H2. Dois testes protegem os três bancos sem precisar de nenhum: `ChecksumChangesetsTest` (nenhum
changeset já publicado pode mudar, senão o Liquibase recusa subir em produção) e `EsquemaPorBancoTest` (o esquema
que o Liquibase cria do zero em SQL Server e Oracle passa na validação do Hibernate).

SQL Server e Oracle de verdade, do zero (Liquibase + `validate` + sincronismo de pedestres + relatórios). Com Docker,
o Testcontainers sobe os bancos (a imagem do SQL Server exige aceitar a licença da Microsoft); sem Docker, aponte para
um banco vazio com `SMARTACESSO_IT_SQLSERVER_URL`/`_USUARIO`/`_SENHA` (ou `SMARTACESSO_IT_ORACLE_...`). Sem nenhum dos
dois, os testes são pulados.

```powershell
.\mvnw.cmd test "-Dtest=*SqlServerIT,*OracleIT"
```

SQL Server local com autenticação do Windows (TCP/IP ligado na instância, banco vazio já criado): o driver precisa da
DLL `mssql-jdbc_auth` da mesma versão do `mssql-jdbc` (`.\mvnw.cmd dependency:copy "-Dartifact=com.microsoft.sqlserver:mssql-jdbc_auth:13.4.0.x64:dll" "-DoutputDirectory=PASTA"`):

```powershell
$env:SMARTACESSO_IT_SQLSERVER_URL="jdbc:sqlserver://127.0.0.1:1433;databaseName=smartacesso_it;integratedSecurity=true;encrypt=false"; .\mvnw.cmd test "-Dtest=*SqlServerIT" "-DargLine=-Djava.library.path=PASTA"
```

Já rodados: os 23 testes `*SqlServerIT` passaram num SQL Server 2025 Express (17.0) do zero. Os `*OracleIT` ainda não
rodaram contra um Oracle de verdade (só a validação offline do `EsquemaPorBancoTest`).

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

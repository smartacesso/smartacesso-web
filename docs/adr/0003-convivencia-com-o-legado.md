# ADR 0003 — Convivência com o legado no mesmo MySQL

## Contexto

A migração é incremental: o legado (`smart-acesso-web`, WildFly) e este backend gravam no mesmo
MySQL de produção até o legado ser desligado. O schema de produção foi criado pelo `hbm2ddl=update`
do legado ao longo dos anos. Este projeto nasceu com schema próprio (Liquibase 001-011), geração de
IDs por tabela (`TB_ID_GENERATOR`) e alguns tipos diferentes. Nessa forma ele não subia no banco do
legado e, se subisse, geraria IDs repetidos.

## Decisões

1. **O schema do legado é a referência.** As entidades deste projeto usam os mesmos nomes e tipos
   de coluna do legado. Coluna nova só entra quando o legado também a tiver ou com changeset próprio.
2. **IDs iguais aos do legado.** `GenerationType.IDENTITY` (AUTO_INCREMENT) em todas as entidades.
   `TB_CORRESPONDENCIA` usa a sequência `SEQ_CORRESPONDENCIA` com `allocationSize = 1`, como no
   legado. IDENTITY também existe no SQL Server, então a portabilidade continua.
3. **Liquibase não altera o banco do legado.** Os changesets 001-013 só rodam em banco criado por
   este projeto. No banco do legado, o 001 vê `TB_CLIENTE` e é registrado (`MARK_RAN`), e os outros
   seguem o 001. Bancos criados pelo 001-011 (desenvolvimento) são convertidos pelo 012 e pelo 013.
4. **Exceção controlada:** o 014 alarga para `LONGBLOB` as colunas de foto e arquivo que ainda forem
   `TINYBLOB` ou `BLOB` (255 bytes / 64 KB). Só alarga, nunca reduz, e também corrige o legado.
   Em `TB_PEDESTRE` o MySQL 5.7 recria a tabela: publicar fora do horário de pico.
5. **Quem altera o schema durante a convivência:** o legado continua com `hbm2ddl=update`. Toda
   coluna nova no legado precisa de changeset aqui no mesmo PR (lista "a portar"). Quando o legado
   for desligado, o Liquibase passa a ser o único dono do schema.
6. **Mesmo token de estação.** Os dois lados assinam com HS256 sobre os bytes UTF-8 do mesmo
   `jwt.secret` (no WildFly) / `JWT_SECRET` (aqui) e usam os claims `sub`, `typ=station`,
   `clienteId`, `estacaoId` e `perfil`.
7. **Segurança não pode ficar abaixo do legado.** `/restful-services/access/**` exige autenticação
   (`desktop-api-mode: REQUIRED`), o WebSocket só aceita origens de navegador listadas e o Swagger
   fica desligado em produção.
8. **Datas no horário local, como o legado.** O legado grava `java.util.Date` no fuso da JVM do
   WildFly, sem conversão. Este backend não força fuso no JDBC (sem `hibernate.jdbc.time_zone` e
   sem `serverTimezone`/`connectionTimeZone` no `DB_URL`) e a JVM roda no mesmo fuso do WildFly
   (ex.: `-Duser.timezone=America/Sao_Paulo`). Com UTC forçado, um acesso das 08:00 gravado pelo
   legado era lido como 05:00, e a `DATA_ALTERACAO` gravada aqui ficava 3 horas à frente, que é o
   cursor do sincronismo das estações.
9. **Senhas no formato do legado.** O legado grava senha nova em PBKDF2
   (`PBKDF2$120000$sal$hash`, `EncryptionUtils.hashPassword`) e aceita também o SHA-256 antigo.
   Este backend grava no mesmo PBKDF2 e verifica PBKDF2, SHA-256 e BCrypt (gravado por versões
   anteriores daqui). Antes ele gravava BCrypt e não lia PBKDF2: quem trocava a senha num sistema
   não entrava pelo outro. O Core da estação só confere SHA-256 localmente; para os outros formatos
   ele pergunta à web, como já faz com o legado. `PasswordHasherTest` usa um hash gerado pela classe
   do legado.

## Como verificar

`ConvivenciaLegadoIT` sobe a aplicação contra um banco com o schema do legado (Liquibase ligado,
`ddl-auto=validate`) e confere: nenhuma migração executada, IDs dos dois lados sem colisão,
sequência da correspondência compartilhada, `REMOVIDO` como bit, `UNIQUE_ID` preservado e status
da empresa em ordinal.

```powershell
$env:LEGADO_DB_URL="jdbc:mysql://127.0.0.1:3399/legado"; $env:LEGADO_DB_USER="root"; .\mvnw.cmd test "-Dtest=ConvivenciaLegadoIT"
```

O banco de teste deve ser um **dump só de estrutura do MySQL de produção** (`mysqldump --no-data`).
Um schema gerado pelas entidades do legado com o Hibernate atual não é idêntico ao de produção: as
colunas antigas foram criadas por versões anteriores do Hibernate (por exemplo, `@Lob` virava
`LONGBLOB` e hoje vira `TINYBLOB`).

Dois testes rodam em toda build, sem MySQL:

- `ContratoLegadoTest` compara status e corpo deste backend com as respostas do legado descritas em
  `src/test/resources/contratos/legado/*.json`. Todo endpoint portado ganha um arquivo ali.
- `EfeitoNaEstacaoIntegrationTest` conecta uma estação no WebSocket, cadastra e exclui um pedestre
  pela API do painel e confere o aviso em tempo real, o `uniqueId` e o avanço de `DATA_ALTERACAO`
  (cursor do sincronismo). Toda gravação nova que afete a estação deve entrar nesse teste.


## Consequências

- O backend pode ir para produção ao lado do legado, roteado por caminho no Nginx
  (`docs/deploy/nginx-convivencia.conf`).
- Bancos de desenvolvimento antigos são convertidos sem perda de dados pelos changesets 012 e 013.
- Mudanças de schema no legado passam a ter custo: precisam ser espelhadas aqui.

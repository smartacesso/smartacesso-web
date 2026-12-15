package br.com.startjob.acesso.dataprovider.liquibase;

import br.com.startjob.acesso.dataprovider.dialeto.OracleSmartAcessoDialect;
import br.com.startjob.acesso.dataprovider.dialeto.SqlServerSmartAcessoDialect;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import liquibase.change.Change;
import liquibase.change.ColumnConfig;
import liquibase.change.core.AddColumnChange;
import liquibase.change.core.AddForeignKeyConstraintChange;
import liquibase.change.core.AddUniqueConstraintChange;
import liquibase.change.core.CreateIndexChange;
import liquibase.change.core.CreateSequenceChange;
import liquibase.change.core.CreateTableChange;
import liquibase.change.core.DropColumnChange;
import liquibase.change.core.DropTableChange;
import liquibase.change.core.InsertDataChange;
import liquibase.change.core.ModifyDataTypeChange;
import liquibase.change.core.RawSQLChange;
import liquibase.change.core.RenameColumnChange;
import liquibase.change.core.RenameTableChange;
import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.DatabaseList;
import liquibase.datatype.DataTypeFactory;
import liquibase.parser.ChangeLogParserFactory;
import liquibase.precondition.Precondition;
import liquibase.precondition.core.AndPrecondition;
import liquibase.precondition.core.ColumnExistsPrecondition;
import liquibase.precondition.core.IndexExistsPrecondition;
import liquibase.precondition.core.NotPrecondition;
import liquibase.precondition.core.OrPrecondition;
import liquibase.precondition.core.PreconditionContainer;
import liquibase.precondition.core.SqlPrecondition;
import liquibase.precondition.core.TableExistsPrecondition;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.naming.ImplicitNamingStrategyLegacyJpaImpl;
import org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl;
import org.hibernate.boot.model.relational.Namespace;
import org.hibernate.boot.model.relational.Sequence;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.Dialect;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Table;
import org.hibernate.tool.schema.extract.internal.ColumnInformationImpl;
import org.hibernate.tool.schema.extract.spi.ColumnInformation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.lang.reflect.Method;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Sem banco: o esquema que o Liquibase cria num SQL Server ou Oracle novo passa no {@code ddl-auto: validate} do
 * Hibernate?
 * <p>
 * Simula o changelog como num banco vazio (avaliando as pré-condições num modelo em memória), resolve cada tipo
 * com os tipos do Liquibase daquele banco (inclusive os deste projeto) e confere cada coluna de cada entidade com
 * a mesma regra que o Hibernate usa na validação ({@code ColumnDefinitions.hasMatchingType}). O que o driver
 * informaria sobre cada tipo (código JDBC, nome, tamanho) está em {@link #informacaoJdbc}. A prova no banco de
 * verdade são os testes {@code *SqlServerIT} e {@code *OracleIT} (Docker ou banco externo).
 */
class EsquemaPorBancoTest {

    private static final String MASTER = "db/changelog/db.changelog-master.xml";
    private static final Pattern LOG = Pattern.compile("WHERE ID = '([^']+)' AND EXECTYPE = '(\\w+)'", Pattern.CASE_INSENSITIVE);

    record Banco(String nome, String liquibase, Dialect dialeto) {
        @Override
        public String toString() {
            return nome;
        }
    }

    static Stream<Banco> bancos() {
        return Stream.of(
                new Banco("SQL Server 2019", "offline:mssql?version=15", new SqlServerSmartAcessoDialect(DatabaseVersion.make(15))),
                new Banco("SQL Server 2022", "offline:mssql?version=16", new SqlServerSmartAcessoDialect(DatabaseVersion.make(16))),
                new Banco("Oracle 19", "offline:oracle?version=19", new OracleSmartAcessoDialect(DatabaseVersion.make(19))),
                new Banco("Oracle 23", "offline:oracle?version=23", new OracleSmartAcessoDialect(DatabaseVersion.make(23))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("bancos")
    void esquemaDoLiquibasePassaNaValidacaoDoHibernate(Banco banco) throws Exception {
        Database db = DatabaseFactory.getInstance().openDatabase(banco.liquibase(), null, null, null, null);
        Modelo modelo = simular(db);

        Metadata metadata = metadata(banco.dialeto());
        Method hasMatchingType = Class.forName("org.hibernate.tool.schema.internal.ColumnDefinitions")
                .getDeclaredMethod("hasMatchingType", Column.class, ColumnInformation.class, Metadata.class, Dialect.class);
        hasMatchingType.setAccessible(true);

        List<String> erros = new ArrayList<>();
        for (Namespace ns : metadata.getDatabase().getNamespaces()) {
            for (Table tabela : ns.getTables()) {
                Map<String, String> colunas = modelo.tabelas.get(chave(tabela.getName()));
                if (colunas == null) {
                    erros.add("tabela que falta: " + tabela.getName());
                    continue;
                }
                // No SQL Server o Hibernate só acha a tabela com o nome na mesma caixa (visto num SQL Server real).
                if (db.getShortName().equals("mssql") && !tabela.getName().equals(modelo.nomes.get(chave(tabela.getName())))) {
                    erros.add("tabela com outra caixa: %s criada como %s".formatted(tabela.getName(),
                            modelo.nomes.get(chave(tabela.getName()))));
                }
                for (Column coluna : tabela.getColumns()) {
                    String ddl = colunas.get(chave(coluna.getName()));
                    if (ddl == null) {
                        erros.add("coluna que falta: " + tabela.getName() + "." + coluna.getName());
                        continue;
                    }
                    ColumnInformation info = informacaoJdbc(db, coluna.getName(), ddl);
                    if (!(boolean) hasMatchingType.invoke(null, coluna, info, metadata, banco.dialeto())) {
                        erros.add("tipo: %s.%s criado como %s, o Hibernate espera %s".formatted(tabela.getName(),
                                coluna.getName(), ddl, coluna.getSqlType(metadata)));
                    }
                }
            }
            for (Sequence seq : ns.getSequences()) {
                if (!modelo.sequencias.contains(chave(seq.getName().getSequenceName().getText()))) {
                    erros.add("sequência que falta: " + seq.getName().getSequenceName().getText());
                }
            }
        }
        assertThat(erros).as("divergências entre o Liquibase e as entidades em " + banco.nome()).isEmpty();
    }

    // ---------------------------------------------------------------- Liquibase num banco vazio

    static final class Modelo {
        final Map<String, Map<String, String>> tabelas = new LinkedHashMap<>();
        /** Nome da tabela como foi criado (a chave de {@link #tabelas} é em maiúsculas). */
        final Map<String, String> nomes = new LinkedHashMap<>();
        final Set<String> indices = new LinkedHashSet<>();
        final Set<String> sequencias = new LinkedHashSet<>();
        final Map<String, String> registro = new LinkedHashMap<>();
    }

    private static Modelo simular(Database db) throws Exception {
        ClassLoaderResourceAccessor acesso = new ClassLoaderResourceAccessor();
        DatabaseChangeLog log = ChangeLogParserFactory.getInstance().getParser(MASTER, acesso)
                .parse(MASTER, new ChangeLogParameters(db), acesso);
        Modelo m = new Modelo();
        for (ChangeSet cs : log.getChangeSets()) {
            if (!DatabaseList.definitionMatches(cs.getDbmsSet(), db, true)) {
                continue;
            }
            PreconditionContainer pre = cs.getPreconditions();
            boolean roda = pre == null || todas(pre.getNestedPreconditions(), m, cs);
            if (!roda && pre.getOnFail() != PreconditionContainer.FailOption.MARK_RAN) {
                fail("pré-condição falharia sem MARK_RAN em " + cs.getId());
            }
            m.registro.put(cs.getId(), roda ? "EXECUTED" : "MARK_RAN");
            if (roda) {
                for (Change c : cs.getChanges()) {
                    aplicar(c, db, m, cs);
                }
            }
        }
        return m;
    }

    private static boolean todas(List<Precondition> lista, Modelo m, ChangeSet cs) {
        for (Precondition p : lista) {
            if (!avaliar(p, m, cs)) {
                return false;
            }
        }
        return true;
    }

    private static boolean avaliar(Precondition p, Modelo m, ChangeSet cs) {
        return switch (p) {
            case NotPrecondition n -> !todas(n.getNestedPreconditions(), m, cs);
            case OrPrecondition o -> o.getNestedPreconditions().stream().anyMatch(x -> avaliar(x, m, cs));
            case AndPrecondition a -> todas(a.getNestedPreconditions(), m, cs);
            case TableExistsPrecondition t -> m.tabelas.containsKey(chave(t.getTableName()));
            case ColumnExistsPrecondition c -> m.tabelas.getOrDefault(chave(c.getTableName()), Map.of())
                    .containsKey(chave(c.getColumnName()));
            case IndexExistsPrecondition i -> m.indices.contains(chave(i.getIndexName()));
            case SqlPrecondition s -> {
                Matcher x = LOG.matcher(s.getSql());
                if (!s.getSql().toUpperCase(Locale.ROOT).contains("DATABASECHANGELOG") || !x.find()) {
                    throw new AssertionError("sqlCheck que a simulação não sabe avaliar em " + cs.getId() + ": " + s.getSql());
                }
                String contagem = x.group(2).equalsIgnoreCase(m.registro.get(x.group(1))) ? "1" : "0";
                yield contagem.equals(s.getExpectedResult().trim());
            }
            default -> throw new AssertionError("pré-condição desconhecida na simulação em " + cs.getId() + ": " + p.getName());
        };
    }

    private static void aplicar(Change c, Database db, Modelo m, ChangeSet cs) {
        switch (c) {
            case CreateTableChange t -> {
                Map<String, String> colunas = new LinkedHashMap<>();
                for (ColumnConfig col : t.getColumns()) {
                    colunas.put(chave(col.getName()), tipo(col.getType(), db));
                }
                m.tabelas.put(chave(t.getTableName()), colunas);
                m.nomes.put(chave(t.getTableName()), t.getTableName());
            }
            case AddColumnChange a -> a.getColumns().forEach(col ->
                    tabela(m, a.getTableName(), cs).put(chave(col.getName()), tipo(col.getType(), db)));
            case DropColumnChange d -> tabela(m, d.getTableName(), cs).remove(chave(d.getColumnName()));
            case RenameColumnChange r -> {
                Map<String, String> t = tabela(m, r.getTableName(), cs);
                t.put(chave(r.getNewColumnName()), t.remove(chave(r.getOldColumnName())));
            }
            case ModifyDataTypeChange md -> tabela(m, md.getTableName(), cs).put(chave(md.getColumnName()),
                    tipo(md.getNewDataType(), db));
            case RenameTableChange r -> {
                m.tabelas.put(chave(r.getNewTableName()), m.tabelas.remove(chave(r.getOldTableName())));
                m.nomes.remove(chave(r.getOldTableName()));
                m.nomes.put(chave(r.getNewTableName()), r.getNewTableName());
            }
            case DropTableChange d -> m.tabelas.remove(chave(d.getTableName()));
            case CreateSequenceChange s -> m.sequencias.add(chave(s.getSequenceName()));
            case CreateIndexChange i -> m.indices.add(chave(i.getIndexName()));
            case AddForeignKeyConstraintChange ignored -> { }
            case AddUniqueConstraintChange ignored -> { }
            case InsertDataChange ignored -> { }
            case RawSQLChange sql -> {
                String s = sql.getSql().trim().toUpperCase(Locale.ROOT);
                if (!s.startsWith("UPDATE ") && !s.startsWith("INSERT ")) {
                    throw new AssertionError("SQL que a simulação não sabe aplicar em " + cs.getId() + ": " + sql.getSql());
                }
            }
            default -> throw new AssertionError("mudança desconhecida na simulação em " + cs.getId() + ": "
                    + c.getClass().getSimpleName());
        }
    }

    private static Map<String, String> tabela(Modelo m, String nome, ChangeSet cs) {
        Map<String, String> t = m.tabelas.get(chave(nome));
        if (t == null) {
            throw new AssertionError("tabela inexistente " + nome + " em " + cs.getId());
        }
        return t;
    }

    private static String tipo(String descricao, Database db) {
        return DataTypeFactory.getInstance().fromDescription(descricao, db).toDatabaseDataType(db).toString();
    }

    private static String chave(String nome) {
        return nome.toUpperCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- o que o driver informaria

    private static final Pattern DDL = Pattern.compile("\\s*([A-Za-z0-9 ]+?)\\s*(?:\\((.*)\\))?\\s*");

    /** Código JDBC, nome, tamanho e casas como o mssql-jdbc e o ojdbc informam em {@code getColumns}. */
    static ColumnInformation informacaoJdbc(Database db, String coluna, String ddl) {
        Matcher x = DDL.matcher(ddl);
        if (!x.matches()) {
            throw new AssertionError("tipo não reconhecido: " + ddl);
        }
        String base = x.group(1).trim().toLowerCase(Locale.ROOT);
        String[] args = x.group(2) == null ? new String[0] : x.group(2).split(",");
        int a0 = args.length > 0 ? numero(args[0]) : 0;
        int a1 = args.length > 1 ? numero(args[1]) : 0;
        Identifier id = Identifier.toIdentifier(coluna);
        boolean oracle = db.getShortName().equals("oracle");
        int codigo;
        String nome;
        int tamanho = a0;
        int casas = a1;
        switch (base) {
            case "bigint" -> { codigo = Types.BIGINT; nome = "bigint"; tamanho = 19; }
            case "int" -> { codigo = Types.INTEGER; nome = "int"; tamanho = 10; }
            case "tinyint" -> { codigo = Types.TINYINT; nome = "tinyint"; tamanho = 3; }
            case "bit" -> { codigo = Types.BIT; nome = "bit"; tamanho = 1; }
            case "datetime2" -> { codigo = Types.TIMESTAMP; nome = "datetime2"; casas = a0; tamanho = 27; }
            case "date" -> { codigo = oracle ? Types.TIMESTAMP : Types.DATE; nome = oracle ? "DATE" : "date"; }
            case "varchar" -> { codigo = Types.VARCHAR; nome = "varchar"; tamanho = a0 == 0 ? Integer.MAX_VALUE : a0; }
            case "varbinary" -> { codigo = Types.VARBINARY; nome = "varbinary"; tamanho = Integer.MAX_VALUE; }
            case "float" -> {
                codigo = oracle ? Types.FLOAT : Types.DOUBLE;
                nome = oracle ? "FLOAT" : "float";
                tamanho = oracle ? 126 : 53;
            }
            case "double precision" -> { codigo = Types.FLOAT; nome = "FLOAT"; tamanho = 126; }
            case "char" -> { codigo = Types.CHAR; nome = oracle ? "CHAR" : "char"; }
            case "number" -> { codigo = Types.NUMERIC; nome = "NUMBER"; }
            case "timestamp" -> { codigo = Types.TIMESTAMP; nome = "TIMESTAMP(" + (a0 == 0 ? 6 : a0) + ")"; casas = a0; }
            case "varchar2" -> { codigo = Types.VARCHAR; nome = "VARCHAR2"; }
            case "clob" -> { codigo = Types.CLOB; nome = "CLOB"; tamanho = Integer.MAX_VALUE; }
            case "blob" -> { codigo = Types.BLOB; nome = "BLOB"; tamanho = Integer.MAX_VALUE; }
            default -> throw new AssertionError("tipo sem correspondência JDBC na simulação: " + ddl);
        }
        return new ColumnInformationImpl(null, id, codigo, nome, tamanho, casas, true);
    }

    private static int numero(String s) {
        String d = s.replaceAll("[^0-9]", "");
        return d.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(d);
    }

    // ---------------------------------------------------------------- Hibernate sem banco

    private static Metadata metadata(Dialect dialeto) throws ClassNotFoundException {
        StandardServiceRegistry registro = new StandardServiceRegistryBuilder()
                .applySetting(AvailableSettings.DIALECT, dialeto)
                .applySetting(AvailableSettings.ALLOW_METADATA_ON_BOOT, false)
                .applySetting(AvailableSettings.PHYSICAL_NAMING_STRATEGY, PhysicalNamingStrategyStandardImpl.INSTANCE)
                .applySetting(AvailableSettings.IMPLICIT_NAMING_STRATEGY, ImplicitNamingStrategyLegacyJpaImpl.INSTANCE)
                .build();
        MetadataSources fontes = new MetadataSources(registro);
        ClassPathScanningCandidateComponentProvider busca = new ClassPathScanningCandidateComponentProvider(false);
        busca.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        busca.addIncludeFilter(new AnnotationTypeFilter(Converter.class));
        for (var bd : busca.findCandidateComponents("br.com.startjob.acesso.dataprovider")) {
            fontes.addAnnotatedClass(Class.forName(bd.getBeanClassName()));
        }
        return fontes.buildMetadata();
    }
}

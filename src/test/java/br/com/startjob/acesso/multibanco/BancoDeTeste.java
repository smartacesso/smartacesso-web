package br.com.startjob.acesso.multibanco;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.mssqlserver.MSSQLServerContainer;
import org.testcontainers.oracle.OracleContainer;

import java.util.Locale;

/**
 * Banco dos testes {@code *SqlServerIT} e {@code *OracleIT}: a web sobe do zero (Liquibase + {@code ddl-auto: validate})
 * e roda os mesmos testes de integração que rodam no H2.
 * <p>
 * De onde vem o banco, nesta ordem:
 * <ol>
 *   <li>banco externo, por variável de ambiente ou {@code -D}: {@code SMARTACESSO_IT_SQLSERVER_URL},
 *       {@code SMARTACESSO_IT_SQLSERVER_USUARIO}, {@code SMARTACESSO_IT_SQLSERVER_SENHA} (idem {@code _ORACLE_}).
 *       Para "do zero", o banco precisa estar vazio na primeira execução;</li>
 *   <li>Docker, pelo Testcontainers (uma instância por execução, compartilhada pelos testes);</li>
 *   <li>sem os dois, os testes são pulados.</li>
 * </ol>
 * O contêiner do SQL Server aceita a licença (EULA) da imagem da Microsoft: rodar estes testes com Docker implica
 * aceitá-la.
 */
public enum BancoDeTeste {

    SQLSERVER("com.microsoft.sqlserver.jdbc.SQLServerDriver") {
        @Override
        JdbcDatabaseContainer<?> novoContainer() {
            return new MSSQLServerContainer("mcr.microsoft.com/mssql/server:2022-latest").acceptLicense();
        }
    },
    ORACLE("oracle.jdbc.OracleDriver") {
        @Override
        JdbcDatabaseContainer<?> novoContainer() {
            return new OracleContainer("gvenzl/oracle-free:23-slim-faststart");
        }
    };

    private final String driver;
    private JdbcDatabaseContainer<?> container;

    BancoDeTeste(String driver) {
        this.driver = driver;
    }

    abstract JdbcDatabaseContainer<?> novoContainer();

    /** Para {@code @EnabledIf("br.com.startjob.acesso.multibanco.BancoDeTeste#sqlServerDisponivel")}. */
    public static boolean sqlServerDisponivel() {
        return SQLSERVER.disponivel();
    }

    /** Para {@code @EnabledIf("br.com.startjob.acesso.multibanco.BancoDeTeste#oracleDisponivel")}. */
    public static boolean oracleDisponivel() {
        return ORACLE.disponivel();
    }

    public boolean disponivel() {
        return externo("URL") != null || docker();
    }

    /** Aponta a web para este banco, com Liquibase e validação do esquema ligados (o perfil test usa H2). */
    public synchronized void registrar(DynamicPropertyRegistry r) {
        String url = externo("URL");
        String usuario = externo("USUARIO");
        String senha = externo("SENHA");
        if (url == null) {
            if (container == null) {
                container = novoContainer();
                container.start();
            }
            url = container.getJdbcUrl();
            usuario = container.getUsername();
            senha = container.getPassword();
        }
        String u = url, us = usuario, s = senha;
        r.add("spring.datasource.url", () -> u);
        r.add("spring.datasource.username", () -> us == null ? "" : us);
        r.add("spring.datasource.password", () -> s == null ? "" : s);
        r.add("spring.datasource.driver-class-name", () -> driver);
        r.add("spring.liquibase.enabled", () -> "true");
        r.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    private String externo(String campo) {
        String nome = "SMARTACESSO_IT_" + name().toUpperCase(Locale.ROOT) + "_" + campo;
        String v = System.getProperty(nome, System.getenv(nome));
        return v == null || v.isBlank() ? null : v;
    }

    private static boolean docker() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable e) {
            return false;
        }
    }
}

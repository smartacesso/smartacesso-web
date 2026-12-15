package br.com.startjob.acesso.dataprovider.dialeto;

import java.util.Locale;

/** Banco de dados de produção, pela URL JDBC. Decide o dialeto do Hibernate. */
public enum TipoBanco {

    MYSQL("org.hibernate.dialect.MySQLDialect"),
    SQLSERVER(SqlServerSmartAcessoDialect.class.getName()),
    ORACLE(OracleSmartAcessoDialect.class.getName()),
    OUTRO(null);

    /** Dialeto fixo; nulo quando o Hibernate detecta sozinho (H2 dos testes). MySQL: o mesmo de antes do multibanco. */
    private final String dialeto;

    TipoBanco(String dialeto) {
        this.dialeto = dialeto;
    }

    public String getDialeto() {
        return dialeto;
    }

    public static TipoBanco porUrl(String url) {
        String u = url == null ? "" : url.trim().toLowerCase(Locale.ROOT);
        if (u.startsWith("jdbc:mysql:") || u.startsWith("jdbc:mariadb:")) {
            return MYSQL;
        }
        if (u.startsWith("jdbc:sqlserver:")) {
            return SQLSERVER;
        }
        if (u.startsWith("jdbc:oracle:")) {
            return ORACLE;
        }
        return OUTRO;
    }
}

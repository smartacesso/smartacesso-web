package br.com.startjob.acesso.dataprovider.dialeto;

import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.OracleDialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.sql.ast.spi.SqlAppender;

import java.sql.Types;

/**
 * Oracle com booleanos sempre em {@code NUMBER(1)} (0/1), também no Oracle 23, que tem BOOLEAN nativo.
 * <p>
 * O banco do legado no Oracle tem {@code NUMBER(1)} e o Liquibase deste projeto cria o mesmo
 * ({@code BooleanoOracleType}). Sem isto, no Oracle 23 o Hibernate esperaria colunas BOOLEAN e
 * escreveria {@code = false} no SQL. O resto é o {@code OracleDialect}.
 */
public class OracleSmartAcessoDialect extends OracleDialect {

    public OracleSmartAcessoDialect() {
        super();
    }

    public OracleSmartAcessoDialect(DatabaseVersion version) {
        super(version);
    }

    public OracleSmartAcessoDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    public int getPreferredSqlTypeCodeForBoolean() {
        return Types.BIT;
    }

    @Override
    public void appendBooleanValueString(SqlAppender appender, boolean bool) {
        appender.appendSql(bool ? '1' : '0');
    }
}

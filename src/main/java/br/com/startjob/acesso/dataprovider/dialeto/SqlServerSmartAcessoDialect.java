package br.com.startjob.acesso.dataprovider.dialeto;

import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.SQLServerDialect;
import org.hibernate.dialect.sequence.NoSequenceSupport;
import org.hibernate.dialect.sequence.SequenceSupport;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.type.descriptor.jdbc.JdbcType;
import org.hibernate.type.descriptor.jdbc.spi.JdbcTypeRegistry;

import java.sql.Types;

/**
 * SQL Server, aceitando o banco do legado na validação do esquema ({@code ddl-auto: validate}).
 * <p>
 * O legado criou o banco com o {@code SQLServerDialect} do Hibernate 5, que grava {@code Long} como
 * {@code numeric(19,0)}. O Hibernate 7 espera {@code bigint} e recusaria a coluna, embora leia e grave nela
 * sem problema. Aqui {@code numeric(p,0)} conta como inteiro (até 10 dígitos {@code INTEGER}, até 19
 * {@code BIGINT}), como o próprio Hibernate já faz no Oracle.
 * <p>
 * Sequências: o mesmo dialeto do legado não as tinha, e o gerador da correspondência ({@code SEQ_CORRESPONDENCIA})
 * ficou numa tabela com {@code next_val}, como no MySQL. Sem sequências aqui o Hibernate usa essa mesma tabela,
 * e legado e web, juntos no mesmo banco, não repetem número. O 000 do Liquibase cria a tabela em banco novo.
 * O resto é o {@code SQLServerDialect}.
 */
public class SqlServerSmartAcessoDialect extends SQLServerDialect {

    public SqlServerSmartAcessoDialect() {
        super();
    }

    public SqlServerSmartAcessoDialect(DatabaseVersion version) {
        super(version);
    }

    public SqlServerSmartAcessoDialect(DialectResolutionInfo info) {
        super(info);
    }

    @Override
    public SequenceSupport getSequenceSupport() {
        return NoSequenceSupport.INSTANCE;
    }

    @Override
    public JdbcType resolveSqlTypeDescriptor(String columnTypeName, int jdbcTypeCode, int precision, int scale,
                                             JdbcTypeRegistry jdbcTypeRegistry) {
        if ((jdbcTypeCode == Types.NUMERIC || jdbcTypeCode == Types.DECIMAL) && scale == 0 && precision > 0) {
            if (precision <= 10) {
                return jdbcTypeRegistry.getDescriptor(Types.INTEGER);
            }
            if (precision <= 19) {
                return jdbcTypeRegistry.getDescriptor(Types.BIGINT);
            }
        }
        return super.resolveSqlTypeDescriptor(columnTypeName, jdbcTypeCode, precision, scale, jdbcTypeRegistry);
    }
}

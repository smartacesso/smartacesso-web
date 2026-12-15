package br.com.startjob.acesso.dataprovider.liquibase;

import liquibase.database.Database;
import liquibase.database.core.OracleDatabase;
import liquibase.datatype.DataTypeInfo;
import liquibase.datatype.DatabaseDataType;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.BigIntType;

/** {@code BIGINT} no Oracle: {@code NUMBER(19)}, como o Hibernate mapeia {@code Long} (o Liquibase gera NUMBER(38, 0)). */
@DataTypeInfo(name = "bigint", aliases = {"java.sql.Types.BIGINT", "java.math.BigInteger", "java.lang.Long", "integer8",
        "bigserial", "serial8", "int8"}, minParameters = 0, maxParameters = 1, priority = LiquibaseDataType.PRIORITY_DATABASE)
public class InteiroLongoOracleType extends BigIntType {

    @Override
    public boolean supports(Database database) {
        return database instanceof OracleDatabase;
    }

    @Override
    public DatabaseDataType toDatabaseDataType(Database database) {
        return database instanceof OracleDatabase ? new DatabaseDataType("NUMBER", 19) : super.toDatabaseDataType(database);
    }
}

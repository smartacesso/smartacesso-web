package br.com.startjob.acesso.dataprovider.liquibase;

import liquibase.database.Database;
import liquibase.database.core.OracleDatabase;
import liquibase.datatype.DataTypeInfo;
import liquibase.datatype.DatabaseDataType;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.IntType;

/** {@code INT} no Oracle: {@code NUMBER(10)}, como o Hibernate mapeia {@code Integer} (o Liquibase gera INTEGER, NUMBER(38)). */
@DataTypeInfo(name = "int", aliases = {"integer", "java.sql.Types.INTEGER", "java.lang.Integer", "serial", "int4", "serial4"},
        minParameters = 0, maxParameters = 1, priority = LiquibaseDataType.PRIORITY_DATABASE)
public class InteiroOracleType extends IntType {

    @Override
    public boolean supports(Database database) {
        return database instanceof OracleDatabase;
    }

    @Override
    public DatabaseDataType toDatabaseDataType(Database database) {
        return database instanceof OracleDatabase ? new DatabaseDataType("NUMBER", 10) : super.toDatabaseDataType(database);
    }
}

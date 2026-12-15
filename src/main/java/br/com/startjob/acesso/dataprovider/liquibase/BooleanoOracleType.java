package br.com.startjob.acesso.dataprovider.liquibase;

import liquibase.database.Database;
import liquibase.database.core.OracleDatabase;
import liquibase.datatype.DataTypeInfo;
import liquibase.datatype.DatabaseDataType;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.BooleanType;

/**
 * {@code BOOLEAN} e {@code BIT(1)} no Oracle: sempre {@code NUMBER(1)}, também no Oracle 23 (que tem BOOLEAN).
 * O banco do legado no Oracle tem NUMBER(1) e o Hibernate é configurado para o mesmo
 * ({@code OracleSmartAcessoDialect}), assim banco novo e banco do legado ficam iguais.
 */
@DataTypeInfo(name = "boolean", aliases = {"java.sql.Types.BOOLEAN", "java.lang.Boolean", "bit", "bool"},
        minParameters = 0, maxParameters = 1, priority = LiquibaseDataType.PRIORITY_DATABASE)
public class BooleanoOracleType extends BooleanType {

    @Override
    public boolean supports(Database database) {
        return database instanceof OracleDatabase;
    }

    @Override
    public DatabaseDataType toDatabaseDataType(Database database) {
        return database instanceof OracleDatabase ? new DatabaseDataType("NUMBER", 1) : super.toDatabaseDataType(database);
    }
}

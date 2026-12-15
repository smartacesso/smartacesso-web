package br.com.startjob.acesso.dataprovider.liquibase;

import liquibase.change.core.LoadDataChange;
import liquibase.database.Database;
import liquibase.database.core.MSSQLDatabase;
import liquibase.database.core.OracleDatabase;
import liquibase.datatype.DataTypeInfo;
import liquibase.datatype.DatabaseDataType;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.DateTimeType;

/**
 * {@code DATETIME} e {@code DATETIME(n)} dos changesets, em SQL Server e Oracle.
 * <p>
 * O Liquibase gera {@code datetime} no SQL Server mesmo para {@code DATETIME(6)}: precisão de 3,33 ms e
 * arredondamento (…,999 vira o segundo seguinte). Aqui vira {@code datetime2(n)}, que é o que o Hibernate
 * espera. No Oracle, {@code TIMESTAMP(n)}. Sem precisão, 6, como o {@code DATETIME(6)} do MySQL.
 * Os dois sem fuso: a hora gravada é a local da JVM, como no MySQL. No MySQL nada muda.
 */
@DataTypeInfo(name = "datetime", aliases = {"java.sql.Types.DATETIME", "java.util.Date", "smalldatetime", "datetime2"},
        minParameters = 0, maxParameters = 1, priority = LiquibaseDataType.PRIORITY_DATABASE)
public class DataHoraPorBancoType extends DateTimeType {

    @Override
    public boolean supports(Database database) {
        return database instanceof MSSQLDatabase || database instanceof OracleDatabase;
    }

    @Override
    public DatabaseDataType toDatabaseDataType(Database database) {
        Object[] p = getParameters();
        String precisao = p != null && p.length > 0 && p[0] != null ? p[0].toString().trim() : "6";
        if (database instanceof MSSQLDatabase) {
            return new DatabaseDataType("datetime2", precisao);
        }
        if (database instanceof OracleDatabase) {
            return new DatabaseDataType("TIMESTAMP", precisao);
        }
        return super.toDatabaseDataType(database);
    }

    @Override
    public LoadDataChange.LOAD_DATA_TYPE getLoadTypeName() {
        return LoadDataChange.LOAD_DATA_TYPE.DATE;
    }
}

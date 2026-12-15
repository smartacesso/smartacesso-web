package br.com.startjob.acesso.dataprovider.liquibase;

import liquibase.database.Database;
import liquibase.database.core.OracleDatabase;
import liquibase.datatype.DataTypeInfo;
import liquibase.datatype.DatabaseDataType;
import liquibase.datatype.LiquibaseDataType;
import liquibase.datatype.core.VarcharType;

/**
 * {@code VARCHAR(n)} no Oracle: {@code VARCHAR2(n CHAR)}. O padrão do Oracle conta bytes, e em AL32UTF8 um nome
 * acentuado com o tamanho máximo da coluna não caberia (no MySQL o tamanho é em caracteres).
 */
@DataTypeInfo(name = "varchar", aliases = {"java.sql.Types.VARCHAR", "java.lang.String", "varchar2", "character varying"},
        minParameters = 0, maxParameters = 1, priority = LiquibaseDataType.PRIORITY_DATABASE)
public class TextoOracleType extends VarcharType {

    @Override
    public boolean supports(Database database) {
        return database instanceof OracleDatabase;
    }

    @Override
    public DatabaseDataType toDatabaseDataType(Database database) {
        Object[] p = getParameters();
        if (database instanceof OracleDatabase && p != null && p.length > 0 && p[0] != null) {
            String tamanho = p[0].toString().trim();
            if (tamanho.matches("\\d+")) {
                return new DatabaseDataType("VARCHAR2", tamanho + " CHAR");
            }
        }
        return super.toDatabaseDataType(database);
    }
}

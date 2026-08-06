package cz.iocb.sparql.mapping.r2rml;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;
import cz.iocb.sparql.engine.database.Table;


/**
 * Lazy cache over {@link DatabaseMetaData#getColumns} that resolves a
 * {@code TYPE_NAME} (e.g. {@code "int4"}, {@code "varchar"}) for a given
 * {@link Table} + column name pair.
 *
 * <p>{@code cz.iocb.sparql.engine.database.DatabaseSchema} does not expose
 * TYPE_NAME — it discards it after reading nullability — so the loader needs
 * its own lookup.
 */
class ColumnTypeResolver
{
    private final DataSource datasource;
    private final Map<Table, Map<String, String>> cache = new HashMap<>();

    private boolean metadataLoaded;
    private String currentSchema;
    private String searchStringEscape;


    ColumnTypeResolver(DataSource datasource)
    {
        this.datasource = datasource;
    }


    String typeOf(Table table, String column) throws R2RMLSchemaException
    {
        Map<String, String> cols = columnsOf(table);

        String type = cols.get(column);
        if(type == null)
            throw new R2RMLSchemaException("column \"" + column + "\" not found in table " + table);
        return type;
    }


    /** Resolves an unqualified table in the connection's default schema. */
    Table resolve(Table table) throws R2RMLSchemaException
    {
        if(table.getSchema() != null)
        {
            columnsOf(table);
            return table;
        }

        loadDatabaseMetadata();
        if(currentSchema == null || currentSchema.isBlank())
            throw new R2RMLSchemaException(
                    "the JDBC connection did not report a default schema for unqualified rr:tableName \""
                            + table.getName() + "\"");

        Table resolved = new Table(currentSchema, table.getName());
        columnsOf(resolved);
        return resolved;
    }


    private Map<String, String> columnsOf(Table table) throws R2RMLSchemaException
    {
        Map<String, String> columns = cache.get(table);
        if(columns == null)
        {
            columns = loadColumns(table);
            cache.put(table, columns);
        }
        return columns;
    }


    private Map<String, String> loadColumns(Table table) throws R2RMLSchemaException
    {
        loadDatabaseMetadata();

        try(Connection c = datasource.getConnection())
        {
            DatabaseMetaData md = c.getMetaData();
            Map<String, String> cols = new HashMap<>();

            try(ResultSet rs = md.getColumns(null, escapePattern(table.getSchema()), escapePattern(table.getName()),
                    null))
            {
                while(rs.next())
                    cols.put(rs.getString("COLUMN_NAME"), rs.getString("TYPE_NAME").toLowerCase());
            }

            if(cols.isEmpty())
                throw new R2RMLSchemaException("table " + table + " has no columns or does not exist");

            return cols;
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("failed to introspect table " + table + ": " + e.getMessage(), e);
        }
    }


    private void loadDatabaseMetadata() throws R2RMLSchemaException
    {
        if(metadataLoaded)
            return;

        try(Connection c = datasource.getConnection())
        {
            currentSchema = c.getSchema();
            searchStringEscape = c.getMetaData().getSearchStringEscape();
            metadataLoaded = true;
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("failed to read database metadata: " + e.getMessage(), e);
        }
    }


    /** Escapes JDBC metadata wildcard characters in identifiers. */
    private String escapePattern(String value)
    {
        if(value == null || searchStringEscape == null || searchStringEscape.isEmpty())
            return value;

        StringBuilder pattern = new StringBuilder(value.length());

        for(int index = 0; index < value.length(); index++)
        {
            char c = value.charAt(index);
            if(c == '_' || c == '%' || searchStringEscape.indexOf(c) >= 0)
                pattern.append(searchStringEscape);
            pattern.append(c);
        }

        return pattern.toString();
    }
}

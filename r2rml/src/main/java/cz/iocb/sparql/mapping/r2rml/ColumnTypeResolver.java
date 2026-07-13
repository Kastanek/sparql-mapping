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


    ColumnTypeResolver(DataSource datasource)
    {
        this.datasource = datasource;
    }


    String typeOf(Table table, String column) throws R2RMLSchemaException
    {
        Map<String, String> cols = cache.computeIfAbsent(table, this::loadColumns);

        String type = cols.get(column);
        if(type == null)
            throw new R2RMLSchemaException("column \"" + column + "\" not found in table " + table);
        return type;
    }


    /**
     * Forces introspection of {@code table}, raising a schema error if it does
     * not exist. Used to validate tables reachable only through constant term
     * maps, which never trigger a column-type lookup.
     */
    void requireTable(Table table)
    {
        cache.computeIfAbsent(table, this::loadColumns);
    }


    private Map<String, String> loadColumns(Table table)
    {
        try(Connection c = datasource.getConnection())
        {
            DatabaseMetaData md = c.getMetaData();
            Map<String, String> cols = new HashMap<>();

            try(ResultSet rs = md.getColumns(null, table.getSchema(), table.getName(), null))
            {
                while(rs.next())
                    cols.put(rs.getString("COLUMN_NAME"), rs.getString("TYPE_NAME").toLowerCase());
            }

            if(cols.isEmpty())
                throw new R2RMLSchemaRuntimeException("table " + table + " has no columns or does not exist");

            return cols;
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaRuntimeException("failed to introspect table " + table + ": " + e.getMessage(), e);
        }
    }


    /**
     * Internal wrapper that lets {@link #loadColumns} surface failures through
     * {@code computeIfAbsent}; unwrapped by {@link #typeOf}'s caller paths.
     */
    static final class R2RMLSchemaRuntimeException extends RuntimeException
    {
        // Throwable is Serializable; pinned so trivial edits don't break serialization compatibility.
        private static final long serialVersionUID = 1L;

        R2RMLSchemaRuntimeException(String message)
        {
            super(message);
        }

        R2RMLSchemaRuntimeException(String message, Throwable cause)
        {
            super(message, cause);
        }
    }
}

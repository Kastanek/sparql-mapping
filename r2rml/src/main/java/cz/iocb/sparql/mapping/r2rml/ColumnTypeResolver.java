package cz.iocb.sparql.mapping.r2rml;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;


/**
 * Lazy cache of the columns of logical tables: the PostgreSQL {@code TYPE_NAME}
 * (e.g. {@code "int4"}, {@code "varchar"}) of every column of a base table,
 * read through {@link DatabaseMetaData#getColumns}, or of every result column
 * of an R2RML view, read through the metadata of its prepared query.
 *
 * <p>The loader keeps the PostgreSQL type name besides the engine's
 * {@link SqlType} because it chooses the natural RDF mapping by it, and
 * several PostgreSQL types (e.g. {@code timestamp}, {@code time}) have no
 * built-in engine type.
 */
class ColumnTypeResolver
{
    /** PostgreSQL's limit on the declared length of a character type. */
    private static final int MAX_CHAR_LENGTH = 10_485_760;

    private final DataSource datasource;
    private final DatabaseSchema schema;
    private final Map<SourceTable, Map<String, String>> cache = new HashMap<>();
    private final Map<SourceTable, Map<String, Integer>> charLengths = new HashMap<>();

    private boolean metadataLoaded;
    private String currentSchema;
    private String searchStringEscape;


    ColumnTypeResolver(DataSource datasource, DatabaseSchema schema)
    {
        this.datasource = datasource;
        this.schema = schema;
    }


    String typeOf(SourceTable table, String column) throws R2RMLSchemaException
    {
        Map<String, String> cols = columnsOf(table);

        String type = cols.get(column);
        if(type == null)
            throw new R2RMLSchemaException("column \"" + column + "\" not found in table " + table);
        return type;
    }


    /** The typed table column, as a join condition compares it. */
    TableColumn tableColumn(SourceTable table, String name) throws R2RMLSchemaException
    {
        return new TableColumn(name, SqlType.of(typeOf(table, name)));
    }


    /**
     * The column as a term map reads it: the typed table column; a
     * {@code CHAR(n)} value padded to its length, as PostgreSQL drops the
     * padding of a {@code bpchar} in any cast, while R2RML keeps the SQL value
     * (section 10.2); or — when the database orders the values by a collation
     * other than code points, which the engine refuses for a mapped column —
     * the column read in the {@code "C"} collation.
     *
     * <p>The engine checks a term column of a join mapping against every table
     * of the join by its name, so a column is not read bare either when
     * another resolved table has a column of that name in such a collation;
     * all logical tables are resolved before any term map is built.
     */
    Column column(SourceTable table, String name) throws R2RMLSchemaException
    {
        TableColumn column = tableColumn(table, name);
        Integer length = charLengths.getOrDefault(table, Map.of()).get(name);

        if(length != null)
            return R2RMLSql.paddedChar(column, length);

        if(schema == null || cache.keySet().stream().allMatch(t -> schema.getForeignCollation(t, column) == null))
            return column;

        if(R2RMLSql.isCollatableSqlType(typeOf(table, name)))
            return R2RMLSql.codePointCollated(column);

        // Only the name collides: the same value, as an expression the check passes by.
        return R2RMLSql.expression(column.toString(), column.getType());
    }


    /** Resolves an unqualified table in the connection's default schema. */
    DatabaseTable resolve(String schemaName, String tableName) throws R2RMLSchemaException
    {
        if(schemaName != null)
        {
            DatabaseTable table = new DatabaseTable(schemaName, tableName);
            columnsOf(table);
            return table;
        }

        loadDatabaseMetadata();
        if(currentSchema == null || currentSchema.isBlank())
            throw new R2RMLSchemaException(
                    "the JDBC connection did not report a default schema for unqualified rr:tableName \""
                            + tableName + "\"");

        DatabaseTable resolved = new DatabaseTable(currentSchema, tableName);
        columnsOf(resolved);
        return resolved;
    }


    /**
     * Reads the result columns of an R2RML view, in their order, from the
     * metadata of its prepared query; the query is not executed.
     *
     * @throws R2RMLSchemaException if the query is not valid SQL for the
     *             database or its result has duplicate or unnamed columns
     */
    Map<String, String> describeQuery(SourceTable table, String query) throws R2RMLSchemaException
    {
        Map<String, String> cols = new LinkedHashMap<>();

        try(Connection c = datasource.getConnection();
                PreparedStatement statement = c.prepareStatement(R2RMLSql.viewColumnsQuery(query)))
        {
            ResultSetMetaData md = statement.getMetaData();
            if(md == null)
                throw new R2RMLSchemaException("rr:sqlQuery does not return a result: " + query);

            for(int index = 1; index <= md.getColumnCount(); index++)
            {
                String name = md.getColumnLabel(index);
                if(name == null || name.isEmpty() || name.equals("?column?"))
                    throw new R2RMLSchemaException("rr:sqlQuery result column " + index
                            + " has no name; name every computed column with AS: " + query);

                if(cols.put(name, md.getColumnTypeName(index).toLowerCase()) != null)
                    throw new R2RMLSchemaException(
                            "rr:sqlQuery result has the duplicate column name \"" + name + "\": " + query);

                recordCharLength(table, name, cols.get(name), md.getPrecision(index));
            }
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("invalid rr:sqlQuery: " + e.getMessage() + ": " + query, e);
        }

        cache.put(table, cols);
        return cols;
    }


    private Map<String, String> columnsOf(SourceTable table) throws R2RMLSchemaException
    {
        Map<String, String> columns = cache.get(table);
        if(columns == null)
        {
            if(!(table instanceof DatabaseTable databaseTable))
                throw new IllegalStateException("columns of " + table + " were not described");

            columns = loadColumns(databaseTable);
            cache.put(table, columns);
        }
        return columns;
    }


    private Map<String, String> loadColumns(DatabaseTable table) throws R2RMLSchemaException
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
                {
                    String name = rs.getString("COLUMN_NAME");
                    cols.put(name, rs.getString("TYPE_NAME").toLowerCase());

                    recordCharLength(table, name, cols.get(name), rs.getInt("COLUMN_SIZE"));
                }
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


    /**
     * Records the declared length of a {@code CHAR(n)} column. A {@code bpchar} without one, which the driver reports
     * as {@link Integer#MAX_VALUE}, has no padding to keep.
     */
    private void recordCharLength(SourceTable table, String column, String type, int length)
    {
        if(type.equals("bpchar") && length > 0 && length <= MAX_CHAR_LENGTH)
            charLengths.computeIfAbsent(table, key -> new HashMap<>()).put(column, length);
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

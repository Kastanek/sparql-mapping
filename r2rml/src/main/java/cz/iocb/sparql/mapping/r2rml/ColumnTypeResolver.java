package cz.iocb.sparql.mapping.r2rml;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.VirtualTable;


/**
 * Lazy cache of the columns of logical tables: the PostgreSQL type name (e.g. {@code "int4"}, {@code "varchar"}) of
 * every column of a base table or of every result column of an R2RML view, read through the metadata of a prepared
 * query over it.
 *
 * <p>The loader keeps the PostgreSQL type name besides the engine's {@link SqlType} because it chooses the natural RDF
 * mapping by it, and several PostgreSQL types (e.g. {@code timestamp}, {@code time}) have no built-in engine type.
 */
class ColumnTypeResolver
{
    private record ResultColumn(String name, String type)
    {
    }


    /** PostgreSQL's limit on the declared length of a character type. */
    private static final int MAX_CHAR_LENGTH = 10_485_760;

    private final DataSource datasource;
    private final DatabaseSchema schema;
    private final Map<SourceTable, Map<String, String>> cache = new HashMap<>();
    private final Map<SourceTable, Map<String, Integer>> charLengths = new HashMap<>();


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
     * The column as a term map reads it: the typed table column; a {@code CHAR(n)} value padded to its length, as
     * PostgreSQL drops the padding of a {@code bpchar} in any cast, while R2RML keeps the SQL value (section 10.2); or,
     * when the database orders the values by a collation other than code points, which the engine refuses for a mapped
     * column, the column read in the {@code "C"} collation.
     *
     * <p>The engine checks a term column of a join mapping against every table of the join by its name, so a column is
     * not read bare either when another resolved table has a column of that name in such a collation; all logical
     * tables are resolved before any term map is built.
     */
    Column column(SourceTable table, String name) throws R2RMLSchemaException
    {
        TableColumn column = tableColumn(table, name);
        Integer length = charLengths.getOrDefault(table, Map.of()).get(name);

        if(length != null)
            return R2RMLSql.paddedChar(column, length);

        // A view preserves its query's collation for joins. JDBC does not report it, so collate all text terms.
        if(table instanceof VirtualTable && R2RMLSql.isCollatableSqlType(typeOf(table, name)))
            return R2RMLSql.codePointCollated(column);

        if(cache.keySet().stream().allMatch(t -> schema.getForeignCollation(t, column) == null))
            return column;

        if(R2RMLSql.isCollatableSqlType(typeOf(table, name)))
            return R2RMLSql.codePointCollated(column);

        // only the name collides, a non-character column cannot be collated
        return R2RMLSql.expression(column.toString(), column.getType());
    }


    /**
     * Resolves the parts of an {@code rr:tableName} to a database table. An unqualified name is resolved through the
     * search path, as the effective SQL query {@code SELECT * FROM name} resolves it (R2RML section 5.1); a catalog
     * must name the current database, the only one PostgreSQL can reach. The table gets the names the catalog stores,
     * which PostgreSQL truncates to 63 bytes, as the engine finds its keys and collations by them.
     */
    DatabaseTable resolve(String catalogName, String schemaName, String tableName) throws R2RMLParseException
    {
        DatabaseTable table;

        try(Connection c = datasource.getConnection())
        {
            if(catalogName != null && !catalogName.equals(c.getCatalog()))
                throw new R2RMLUnsupportedException("rr:tableName names the catalog \"" + catalogName
                        + "\", but only the current database \"" + c.getCatalog() + "\" can be queried");

            table = catalogTable(c, schemaName, tableName);
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("failed to resolve table \"" + tableName + "\": " + e.getMessage(), e);
        }

        columnsOf(table);
        return table;
    }


    /**
     * Reads the result columns of an R2RML view, in their order, from the metadata of its query read with no rows.
     *
     * @throws R2RMLSchemaException if the query is not valid SQL for the database or its result has duplicate or
     *             unnamed columns
     */
    Map<String, String> describeQuery(SourceTable table, String query) throws R2RMLSchemaException
    {
        Map<String, String> cols = new LinkedHashMap<>();

        try
        {
            for(ResultColumn column : describe(table, R2RMLSql.viewQuery(query)))
            {
                if(column.name() == null || column.name().isEmpty() || column.name().equals("?column?"))
                    throw new R2RMLSchemaException("rr:sqlQuery result column " + (cols.size() + 1)
                            + " has no name; name every computed column with AS: " + query);

                if(cols.put(column.name(), column.type()) != null)
                    throw new R2RMLSchemaException(
                            "rr:sqlQuery result has the duplicate column name \"" + column.name() + "\": " + query);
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
        Map<String, String> cols = new LinkedHashMap<>();

        try
        {
            for(ResultColumn column : describe(table, R2RMLSql.tableColumnsQuery(table)))
                cols.put(column.name(), column.type());
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("cannot read table " + table + ": " + e.getMessage(), e);
        }

        if(cols.isEmpty())
            throw new R2RMLSchemaException("table " + table + " has no columns");

        return cols;
    }


    /**
     * The result columns of a query, from the metadata of its result limited to no rows. The server describes a column
     * of a domain by its base type, as the natural mapping needs it. A plain statement is used, as the engine runs the
     * query: a prepared one would take the {@code ?} of an operator such as {@code jsonb ? 'key'} for a parameter.
     */
    private List<ResultColumn> describe(SourceTable table, String query) throws SQLException, R2RMLSchemaException
    {
        try(Connection c = datasource.getConnection(); Statement statement = c.createStatement();
                ResultSet result = statement.executeQuery(query + " LIMIT 0"))
        {
            ResultSetMetaData md = result.getMetaData();

            List<ResultColumn> columns = new ArrayList<>(md.getColumnCount());

            for(int index = 1; index <= md.getColumnCount(); index++)
            {
                ResultColumn column = new ResultColumn(md.getColumnLabel(index), typeName(md.getColumnTypeName(index)));
                columns.add(column);
                recordCharLength(table, column.name(), column.type(), md.getPrecision(index));
            }

            return columns;
        }
    }


    /**
     * The database type of a column as the driver names it. The driver reports an integer column whose default takes
     * the next value of a sequence by the pseudo-type it may have been declared with, which is not a type.
     */
    private static String typeName(String driverTypeName)
    {
        return switch(driverTypeName)
        {
            case "smallserial" -> "int2";
            case "serial" -> "int4";
            case "bigserial" -> "int8";
            default -> driverTypeName;
        };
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


    /** The table a schema, or the search path when it is null, and a name refer to, by its names in the catalog. */
    private static DatabaseTable catalogTable(Connection c, String schemaName, String tableName)
            throws SQLException, R2RMLSchemaException
    {
        try(PreparedStatement statement = c.prepareStatement(R2RMLSql.TABLE_NAME_QUERY))
        {
            statement.setString(1, schemaName);
            statement.setString(2, tableName);

            try(ResultSet rs = statement.executeQuery())
            {
                if(!rs.next())
                    throw new R2RMLSchemaException("table \"" + tableName + "\" does not exist "
                            + (schemaName == null ? "in the search path" : "in schema \"" + schemaName + "\""));
                return new DatabaseTable(rs.getString(1), rs.getString(2));
            }
        }
    }
}

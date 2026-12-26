package cz.iocb.sparql.mapping.r2rml;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sql.DataSource;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.DatabaseSchema;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlCode;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.VirtualTable;


/**
 * Lazy cache of the columns of logical tables: the PostgreSQL type name (e.g. {@code "int4"}, {@code "varchar"}) of
 * every column of a base table or of every result column of an R2RML view, read through the metadata of a query over
 * it that returns no rows. The database role needs the SELECT privilege only on the columns of a base table that the
 * mapping uses.
 *
 * <p>The loader keeps the PostgreSQL type name besides the engine's {@link SqlType} because it chooses the natural RDF
 * mapping by it, and several PostgreSQL types (e.g. {@code timestamp}, {@code time}) have no built-in engine type.
 */
class ColumnTypeResolver
{
    private record ResultColumn(String name, String type)
    {
    }


    private final DataSource datasource;
    private final DatabaseSchema schema;
    private final Map<SourceTable, Map<String, String>> cache = new HashMap<>();
    private final Map<SourceTable, Set<String>> unreadable = new HashMap<>();
    private final Map<SourceTable, String> viewQueries = new HashMap<>();
    private final Set<String> checkedJoins = new HashSet<>();


    ColumnTypeResolver(DataSource datasource, DatabaseSchema schema)
    {
        this.datasource = datasource;
        this.schema = schema;
    }


    String typeOf(SourceTable table, String column) throws R2RMLSchemaException
    {
        Map<String, String> cols = columnsOf(table);

        String type = cols.get(column);
        if(type == null && unreadable.getOrDefault(table, Set.of()).contains(column))
            throw new R2RMLSchemaException("the database role has no SELECT privilege on column \"" + column
                    + "\" of table " + table);
        if(type == null)
            throw new R2RMLSchemaException("column \"" + column + "\" not found in table " + table);
        return type;
    }


    /** The typed table column, as a join condition compares it. */
    TableColumn tableColumn(SourceTable table, String name) throws R2RMLSchemaException
    {
        String type = typeOf(table, name);
        TableColumn declared = schema.getColumn(table, name);
        return declared != null ? declared : new TableColumn(name, SqlType.of(type));
    }


    /**
     * A term sees the SQL value with any CHAR padding intact. Character terms use code-point collation.
     * Join columns retain their declared type (including domains) and collation.
     *
     * <p>The engine checks a term column of a join mapping against every table of the join by its name, so a column is
     * not read bare either when another resolved table has a column of that name in such a collation; all logical
     * tables are resolved before any term map is built.
     */
    Column column(SourceTable table, String name) throws R2RMLSchemaException
    {
        TableColumn column = tableColumn(table, name);
        String type = typeOf(table, name);

        if(type.equals("bpchar"))
            return R2RMLSql.paddedChar(column);

        // A view preserves its query's collation for joins. JDBC does not report it, so collate all text terms.
        if(table instanceof VirtualTable && R2RMLSql.isCollatableSqlType(type))
            return R2RMLSql.codePointCollated(column);

        if(cache.keySet().stream().allMatch(t -> schema.getForeignCollation(t, column) == null))
            return column;

        if(R2RMLSql.isCollatableSqlType(type))
            return R2RMLSql.codePointCollated(column);

        // Only the name collides. Keep the declared type without spelling a possibly quoted domain in SQL.
        return new ExpressionColumn(SqlCode.of("(", column, ")"), column.getType());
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
            for(ResultColumn column : describe(R2RMLSql.viewQuery(query)))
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
        viewQueries.put(table, query);
        return cols;
    }


    /**
     * Checks that the database can compare the columns of a join, by the metadata of the join read with no rows. Two
     * types may have no common equality, as {@code int4} and {@code varchar}, or a type may have none, as
     * {@code json}. The engine only stores the SQL of a join, so each query that uses it would fail instead.
     *
     * @throws R2RMLSchemaException if the database refuses the join
     */
    void checkJoin(SourceTable child, SourceTable parent, List<Column> childColumns, List<Column> parentColumns)
            throws R2RMLSchemaException
    {
        String query = R2RMLSql.joinQuery(source(child), source(parent), childColumns, parentColumns);

        if(checkedJoins.contains(query))
            return;

        try
        {
            describe(query);
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("the database cannot compare the columns of the rr:joinCondition: child "
                    + child + " " + childColumns + ", parent " + parent + " " + parentColumns + ": " + e.getMessage(),
                    e);
        }

        checkedJoins.add(query);
    }


    /** The SQL of a table in a FROM clause: its name, or the query of a view, which has no name in the database. */
    private String source(SourceTable table)
    {
        String query = viewQueries.get(table);
        return query == null ? table.toString() : "(" + R2RMLSql.viewQuery(query) + ")";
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
        List<String> readable = new ArrayList<>();
        Set<String> denied = new HashSet<>();

        try
        {
            readColumnNames(table, readable, denied);

            if(readable.isEmpty())
                throw new R2RMLSchemaException(denied.isEmpty() ? "table " + table + " has no columns"
                        : "cannot read table " + table + ": the database role has no SELECT privilege on it");

            for(ResultColumn column : describe(R2RMLSql.tableColumnsQuery(table, readable)))
                cols.put(column.name(), column.type());
        }
        catch(SQLException e)
        {
            throw new R2RMLSchemaException("cannot read table " + table + ": " + e.getMessage(), e);
        }

        unreadable.put(table, denied);
        return cols;
    }


    /** Reads the columns the database role may read, as SQL identifiers, and the names of the other ones. */
    private void readColumnNames(DatabaseTable table, List<String> readable, Set<String> denied) throws SQLException
    {
        try(Connection c = datasource.getConnection();
                PreparedStatement statement = c.prepareStatement(R2RMLSql.TABLE_COLUMNS_QUERY))
        {
            statement.setString(1, table.toString());

            try(ResultSet rs = statement.executeQuery())
            {
                while(rs.next())
                {
                    if(rs.getBoolean(3))
                        readable.add(rs.getString(2));
                    else
                        denied.add(rs.getString(1));
                }
            }
        }
    }


    /**
     * The result columns of a query, from the metadata of its result limited to no rows. The server describes a column
     * of a domain by its base type, as the natural mapping needs it. A plain statement is used, as the engine runs the
     * query: a prepared one would take the {@code ?} of an operator such as {@code jsonb ? 'key'} for a parameter.
     */
    private List<ResultColumn> describe(String query) throws SQLException
    {
        try(Connection c = datasource.getConnection(); Statement statement = c.createStatement();
                ResultSet result = statement.executeQuery(query + " LIMIT 0"))
        {
            ResultSetMetaData md = result.getMetaData();

            List<ResultColumn> columns = new ArrayList<>(md.getColumnCount());

            for(int index = 1; index <= md.getColumnCount(); index++)
                columns.add(new ResultColumn(md.getColumnLabel(index), typeName(md.getColumnTypeName(index))));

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

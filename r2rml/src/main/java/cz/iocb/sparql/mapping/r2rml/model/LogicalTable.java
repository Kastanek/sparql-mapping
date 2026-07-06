package cz.iocb.sparql.mapping.r2rml.model;


/**
 * The source relation of an R2RML TriplesMap ({@code rr:logicalTable}): either
 * a base table/view addressed by name ({@code rr:tableName}) or an R2RML view
 * defined by a SQL query ({@code rr:sqlQuery}, optionally tagged with
 * {@code rr:sqlVersion}).
 */
public sealed interface LogicalTable
{
    /**
     * {@code rr:logicalTable [ rr:tableName "schema.table" ]}. The name may be
     * schema-qualified as {@code "schema.table"}; splitting is deferred to the
     * translator.
     */
    record BaseTableName(String tableName) implements LogicalTable
    {
        public BaseTableName
        {
            if(tableName == null || tableName.isEmpty())
                throw new IllegalArgumentException("rr:tableName must be non-empty");
        }
    }

    /**
     * {@code rr:logicalTable [ rr:sqlQuery "SELECT ..." ; rr:sqlVersion <...> ]}.
     * {@code sqlVersion} is the optional {@code rr:sqlVersion} identifier (IRI
     * or literal lexical form); {@code null} when absent.
     */
    record SqlQuery(String query, String sqlVersion) implements LogicalTable
    {
        public SqlQuery
        {
            if(query == null || query.isEmpty())
                throw new IllegalArgumentException("rr:sqlQuery must be non-empty");
        }
    }
}

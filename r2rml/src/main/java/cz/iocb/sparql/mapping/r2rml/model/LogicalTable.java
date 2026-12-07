package cz.iocb.sparql.mapping.r2rml.model;

import java.util.List;


/**
 * The logical table of a triples map ({@code rr:logicalTable}): a base table or view named by {@code rr:tableName}, or
 * an R2RML view defined by {@code rr:sqlQuery}.
 */
public sealed interface LogicalTable
{
    /** {@code rr:tableName}, which may be qualified by a schema and a catalog. */
    record BaseTableName(String tableName) implements LogicalTable
    {
    }


    /** {@code rr:sqlQuery} with its {@code rr:sqlVersion}s, which may be none. */
    record SqlQuery(String query, List<String> sqlVersions) implements LogicalTable
    {
        public SqlQuery
        {
            sqlVersions = List.copyOf(sqlVersions);
        }
    }
}

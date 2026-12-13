package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLSchemaException;


@DisplayName("Resolution of table names")
class LogicalTableIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("a database view backs a logical table like a base table")
    void databaseViewIsAValidLogicalTable() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book_view" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?t WHERE { ?s ex:title ?t }"),
                row("<http://ex/book/isbn-1>", "\"REFACTORING\"" + STRING),
                row("<http://ex/book/isbn-2>", "\"SICP\"" + STRING));
    }


    @Test
    @DisplayName("an unqualified name resolves to the first schema of the search path that has it")
    void unqualifiedTableNameResolvesThroughTheSearchPath() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "unqualified" ];
                      rr:subjectMap [ rr:template "http://ex/u/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:label; rr:objectMap [ rr:column "label" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?l WHERE { ?s ex:label ?l }"),
                row("<http://ex/u/1>", "\"from public\"" + STRING));
    }


    @Test
    @DisplayName("an unqualified name of a table outside the search path is absent")
    void unqualifiedTableNameOutsideTheSearchPathIsAbsent()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("book"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("an unqualified name does not reach a same-named table in another schema")
    void unqualifiedTableNameDoesNotReachAnotherSchema()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "unqualified" ];
                      rr:subjectMap [ rr:template "http://ex/u/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "only_in_t" ] ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("only_in_t"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("'_' in a table name is not a metadata wildcard")
    void underscoreInATableNameIsNotAWildcard()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book_data" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "only_in_x" ] ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("only_in_x"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("a table whose name contains '_' still maps normally")
    void underscoreTableStillMaps() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book_data" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:pages; rr:objectMap [ rr:column "pages" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?p WHERE { ?s ex:pages ?p }"),
                row("<http://ex/book/isbn-1>", "\"464\"^^<http://www.w3.org/2001/XMLSchema#integer>"));
    }


    @Test
    @DisplayName("a table name longer than PostgreSQL keeps resolves to the table, whose collation is then known")
    void tableNameLongerThanPostgreSQLKeepsIsResolved() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName
                          "t.a_table_whose_name_is_longer_than_the_sixty_three_bytes_that_postgresql_keeps" ];
                      rr:subjectMap [ rr:template "http://ex/c/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        assertEquals(List.of(literal("B"), literal("a"), literal("c")),
                column(loadAndQuery(ttl, EX + "SELECT ?n WHERE { ?s ex:name ?n } ORDER BY ?n")));
    }
}

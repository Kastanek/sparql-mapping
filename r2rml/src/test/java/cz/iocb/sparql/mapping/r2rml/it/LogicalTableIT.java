package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLSchemaException;


@DisplayName("R2RML logical tables — name resolution")
class LogicalTableIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";
    private static final String STRING = "^^<http://www.w3.org/2001/XMLSchema#string>";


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
    @DisplayName("an unqualified name resolves through the connection's default schema")
    void unqualifiedTableNameResolvesThroughTheDefaultSchema() throws Exception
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
    @DisplayName("an unqualified name present only outside the default schema is absent")
    void unqualifiedTableNamePresentOnlyOutsideDefaultSchemaIsAbsent()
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
}

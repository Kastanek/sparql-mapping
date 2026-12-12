package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLSchemaException;


/** R2RML views: logical tables defined by {@code rr:sqlQuery} (R2RML section 5.2). */
class SqlQueryIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("an R2RML view computes the values of its term maps")
    void viewComputesItsColumns() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery \"""
                          SELECT isbn, upper(title) AS label, length(title) AS size FROM t.book
                          \""" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:label; rr:objectMap [ rr:column "LABEL" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:size; rr:objectMap [ rr:column "size" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?l ?n WHERE { ?s ex:label ?l; ex:size ?n }"),
                row("<http://ex/book/isbn-1>", literal("REFACTORING"), "\"11\"" + INTEGER),
                row("<http://ex/book/isbn-2>", literal("SICP"), "\"4\"" + INTEGER));
    }


    @Test
    @DisplayName("a view with a trailing semicolon and an rr:sqlVersion is accepted")
    void trailingSemicolonAndSqlVersion() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn FROM t.book WHERE isbn = 'isbn-1' ;  ";
                                        rr:sqlVersion rr:SQL2008 ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:class ex:Book ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Book }"), row("<http://ex/book/isbn-1>"));
    }


    @Test
    @DisplayName("a view whose last line is a comment is read in full")
    void trailingLineComment() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn FROM t.book -- every book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:class ex:Book ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Book }"),
                row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }


    @Test
    @DisplayName("a view that cannot stand in a subselect is rejected when the mapping is loaded")
    void viewThatCannotBeNestedRejected()
    {
        // the semicolon is not last, so it is not dropped
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn FROM t.book; -- every book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:class ex:Book ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("invalid rr:sqlQuery"), ex::getMessage);
    }


    @Test
    @DisplayName("a referencing object map joins a view with a base table")
    void viewJoinsBaseTable() throws Exception
    {
        String ttl = PREFIXES + """
                <#Emp> rr:logicalTable [ rr:sqlQuery "SELECT id, dept_id FROM t.emp WHERE name <> 'Bob'" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                       rr:predicateObjectMap [ rr:predicate ex:department;
                           rr:objectMap [ rr:parentTriplesMap <#Dept>;
                                          rr:joinCondition [ rr:child "dept_id"; rr:parent "id" ] ] ].
                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:department ?o }"),
                row("<http://ex/emp/1>", "<http://ex/dept/10>"));
    }


    @Test
    @DisplayName("triples maps over the same query share their logical table")
    void sameQueryIsOneLogicalTable() throws Exception
    {
        String ttl = PREFIXES + """
                <#A> rr:logicalTable [ rr:sqlQuery "SELECT id, name FROM t.dept" ];
                     rr:subjectMap [ rr:template "http://ex/a/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:same; rr:objectMap [ rr:parentTriplesMap <#B> ] ].
                <#B> rr:logicalTable [ rr:sqlQuery "SELECT id, name FROM t.dept" ];
                     rr:subjectMap [ rr:template "http://ex/b/{name}" ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:same ?o }"),
                row("<http://ex/a/10>", "<http://ex/b/Engineering>"),
                row("<http://ex/a/20>", "<http://ex/b/Sales>"));
    }


    @Test
    @DisplayName("string values of a view are ordered by code points")
    void viewStringsOrderByCodePoints() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT id, name FROM t.collated" ];
                      rr:subjectMap [ rr:template "http://ex/c/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        assertEquals(List.of(literal("B"), literal("a"), literal("c")),
                column(loadAndQuery(ttl, EX + "SELECT ?n WHERE { ?s ex:name ?n } ORDER BY ?n")));
    }


    @Test
    @DisplayName("a view with duplicate result column names is rejected")
    void duplicateColumnNamesRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn, title AS isbn FROM t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("duplicate column name"), ex::getMessage);
    }


    @Test
    @DisplayName("an unnamed computed column of a view is rejected")
    void unnamedColumnRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn, upper(title) || '!' FROM t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("has no name"), ex::getMessage);
    }


    @Test
    @DisplayName("a view that is not valid SQL is rejected when the mapping is loaded")
    void invalidQueryRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn FROM t.no_such_table" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("invalid rr:sqlQuery"), ex::getMessage);
    }


    @Test
    @DisplayName("a term map referencing a column the view does not return is rejected")
    void missingViewColumnRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT isbn FROM t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        assertThrows(R2RMLSchemaException.class, () -> load(ttl));
    }


    @Test
    void identicalEffectiveQueriesAllowReferencesInBothDirections() throws Exception
    {
        String ttl = PREFIXES + """
                <#A> rr:logicalTable [ rr:tableName "t.dept" ];
                     rr:subjectMap [ rr:template "http://ex/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#B> ] ].
                <#B> rr:logicalTable [ rr:sqlQuery "SELECT * FROM t.dept" ];
                     rr:subjectMap [ rr:template "http://ex/{name}" ];
                     rr:predicateObjectMap [ rr:predicate ex:q; rr:objectMap [ rr:parentTriplesMap <#A> ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?a ?b WHERE { ?a ex:p ?b . ?b ex:q ?a }"),
                row("<http://ex/10>", "<http://ex/Engineering>"), row("<http://ex/20>", "<http://ex/Sales>"));
    }


    @Test
    void quotedQuestionMarksSurviveMetadataLookup() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery \"""SELECT '?' || $$?$$ AS "a?b"
                                  WHERE jsonb_exists('["?"]'::jsonb, '?') /* ? */\""" ];
                     rr:subject ex:s; rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column '"a?b"' ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:p ?o }"), row(literal("??")));
    }


    @Test
    void viewJoinsPreserveTheSqlCollation() throws Exception
    {
        String ttl = PREFIXES + """
                <#A> rr:logicalTable [ rr:sqlQuery "SELECT 'A' COLLATE t.case_insensitive AS k" ];
                     rr:subject ex:a;
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#B>;
                         rr:joinCondition [ rr:child "k"; rr:parent "k" ] ] ].
                <#B> rr:logicalTable [ rr:sqlQuery "SELECT 'a' COLLATE t.case_insensitive AS k" ];
                     rr:subject ex:b.
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ex:a ex:p ?o }"), row("<http://example.com/ns#b>"));
    }
}

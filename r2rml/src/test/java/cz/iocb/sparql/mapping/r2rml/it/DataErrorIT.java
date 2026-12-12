package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;


/**
 * A data error aborts the query that generates the invalid term (R2RML section 4.3); the mapping itself loads, as
 * it is conforming.
 */
class DataErrorIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("an IRI-valued column holding an invalid IRI raises a data error")
    void invalidColumnIriRaisesADataError() throws Exception
    {
        SparqlDatabaseConfiguration config = load(PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.bad_iri" ];
                      rr:subjectMap [ rr:template "http://ex/r/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:ref;
                                              rr:objectMap [ rr:column "uri"; rr:termType rr:IRI ] ].
                """);

        Exception ex = assertThrows(Exception.class, () -> rows(config, EX + "SELECT ?o WHERE { ?s ex:ref ?o }"));
        assertTrue(causeMessages(ex).contains("R2RML data error: generated IRI is not valid: http://example.com/not ok"),
                () -> causeMessages(ex));

        // a query that does not generate the invalid term is unaffected
        assertRows(rows(config, EX + "SELECT ?o WHERE { <http://ex/r/1> ex:ref ?o }"),
                row("<http://example.com/ok>"));
    }


    @Test
    @DisplayName("a template whose fixed text is not a valid IRI raises a data error")
    void invalidTemplateTextRaisesADataError() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.dept" ];
                      rr:subjectMap [ rr:template "http://ex/a dept/{id}" ].
                      <#TM> rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        SparqlDatabaseConfiguration config = load(ttl);

        Exception ex = assertThrows(Exception.class, () -> rows(config, "SELECT ?s WHERE { ?s ?p ?o }"));
        assertTrue(causeMessages(ex).contains("R2RML data error: generated IRI is not valid"), () -> causeMessages(ex));
    }


    @Test
    void negativeIntegerCannotCompleteAPercentEscape() throws Exception
    {
        var config = load(PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery "SELECT -1 AS id" ];
                     rr:subjectMap [ rr:template "http://example.org/%2{id}"; rr:class ex:C ].
                """);

        var error = assertThrows(java.sql.SQLException.class, () -> rows(config, EX + "SELECT ?s WHERE { ?s a ex:C }"));
        assertTrue(causeMessages(error).contains("R2RML data error"));
    }


    @Test
    void invalidPortsBecomePathTextAfterBaseConcatenation() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery "SELECT -1 AS id, 'http://example.org:abc/' AS x" ];
                     rr:subjectMap [ rr:template "http://example.org:{id}/" ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column "x"; rr:termType rr:IRI ] ].
                """;

        assertRows(loadAndQuery(ttl, "http://base.example/", EX + "SELECT ?s ?o WHERE { ?s ex:p ?o }"),
                row("<http://base.example/http://example.org:-1/>", "<http://base.example/http://example.org:abc/>"));
    }
}

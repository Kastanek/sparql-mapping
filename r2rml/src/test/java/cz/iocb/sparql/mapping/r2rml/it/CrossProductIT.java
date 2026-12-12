package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;


/**
 * End-to-end coverage for the predicate x object cross product (R2RML section 11.1)
 * and the graph union of subject-map and predicate-object-map graphs.
 */
@DisplayName("Cross product of predicate and object maps, and union of graphs")
class CrossProductIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("multiple rr:predicate emit one triple per predicate")
    void multiplePredicates() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:title, ex:label ;
                          rr:objectMap [ rr:column "title" ];
                      ].
                """;

        // both predicates relate the subject to the same object
        List<List<String>> r = loadAndQuery(ttl,
                EX + "SELECT ?p WHERE { <http://ex/book/isbn-1> ?p \"Refactoring\" }");

        assertRows(r, row("<http://example.com/ns#title>"), row("<http://example.com/ns#label>"));
    }


    @Test
    @DisplayName("multiple rr:objectMap emit one triple per object map")
    void multipleObjectMaps() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:field ;
                          rr:objectMap [ rr:column "isbn" ] ;
                          rr:objectMap [ rr:column "title" ] ;
                      ].
                """;

        List<List<String>> r = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { <http://ex/book/isbn-1> ex:field ?o }");

        assertRows(r, row("\"isbn-1\"" + STRING), row("\"Refactoring\"" + STRING));
    }


    @Test
    @DisplayName("predicates x objects produce the full cross product")
    void predicateObjectCrossProduct() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:a, ex:b ;
                          rr:objectMap [ rr:column "isbn" ] ;
                          rr:objectMap [ rr:column "title" ] ;
                      ].
                """;

        // 2 predicates x 2 object maps = 4 triples for isbn-1
        List<List<String>> r = loadAndQuery(ttl,
                EX + "SELECT ?p ?o WHERE { <http://ex/book/isbn-1> ?p ?o }");

        assertRows(r,
                row("<http://example.com/ns#a>", "\"isbn-1\"" + STRING),
                row("<http://example.com/ns#a>", "\"Refactoring\"" + STRING),
                row("<http://example.com/ns#b>", "\"isbn-1\"" + STRING),
                row("<http://example.com/ns#b>", "\"Refactoring\"" + STRING));
    }


    @Test
    @DisplayName("subject-map and POM graphs are unioned, not overridden")
    void subjectAndPomGraphsUnioned() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:graph ex:sg ];
                      rr:predicateObjectMap [
                          rr:predicate ex:title;
                          rr:objectMap [ rr:column "title" ];
                          rr:graph ex:pg ;
                      ].
                """;

        // in both the subject map graph and the predicate-object map graph
        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { GRAPH ex:sg { ?s ex:title ?o } }"),
                row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));

        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { GRAPH ex:pg { ?s ex:title ?o } }"),
                row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
    }
}

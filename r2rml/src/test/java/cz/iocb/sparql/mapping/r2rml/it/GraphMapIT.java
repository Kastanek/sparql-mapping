package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.request.RdfNode;


@DisplayName("R2RML graph maps")
class GraphMapIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";
    private static final String STRING = "^^<http://www.w3.org/2001/XMLSchema#string>";


    @Test
    @DisplayName("rr:graph on the subject map routes triples into a named graph")
    void constantGraphViaRrGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:graph ex:books ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> inGraph = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { GRAPH ex:books { ?s ex:title ?o } }");

        assertRows(inGraph, row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
    }


    @Test
    @DisplayName("rr:graphMap rr:constant is equivalent to rr:graph")
    void constantGraphViaGraphMap() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [
                          rr:template "http://ex/book/{isbn}";
                          rr:graphMap [ rr:constant ex:books ];
                      ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> bound = loadAndQuery(ttl,
                EX + "SELECT ?g WHERE { GRAPH ?g { <http://ex/book/isbn-1> ex:title ?o } }");

        assertRows(bound, row("<http://example.com/ns#books>"));
    }


    @Test
    @DisplayName("a named-graph triple is not visible in the default graph")
    void namedGraphTripleAbsentFromDefaultGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:graph ex:books ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> inDefault = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:title ?o }");

        assertRows(inDefault); // empty
    }


    @Test
    @DisplayName("a graph-less mapping's triples are in the default graph")
    void graphlessTripleInDefaultGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> inDefault = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:title ?o }");

        assertRows(inDefault, row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
    }


    @Test
    @DisplayName("a triple is not visible from an unrelated named graph")
    void absentFromOtherGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:graph ex:books ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { GRAPH ex:other { ?s ex:title ?o } }");

        assertRows(r); // empty
    }


    @Test
    @DisplayName("per-predicate-object-map rr:graph routes only that map's triples")
    void perPomGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:title;
                          rr:objectMap [ rr:column "title" ];
                          rr:graph ex:titles;
                      ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { GRAPH ex:titles { ?s ex:title ?o } }");

        assertRows(r, row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
    }
}

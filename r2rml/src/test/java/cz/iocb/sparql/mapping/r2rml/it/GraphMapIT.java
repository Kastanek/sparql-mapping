package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;


@DisplayName("R2RML graph maps")
class GraphMapIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("rr:graph on the subject map routes triples into a named graph")
    void constantGraphViaRrGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:graph ex:books ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<String>> inGraph = loadAndQuery(ttl,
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

        List<List<String>> bound = loadAndQuery(ttl,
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

        List<List<String>> inDefault = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:title ?o }");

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

        List<List<String>> inDefault = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:title ?o }");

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

        List<List<String>> r = loadAndQuery(ttl,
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

        List<List<String>> r = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { GRAPH ex:titles { ?s ex:title ?o } }");

        assertRows(r, row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
    }


    @Test
    @DisplayName("rr:defaultGraph can be combined with a named graph")
    void explicitDefaultAndNamedGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [
                          rr:template "http://ex/book/{isbn}";
                          rr:graph rr:defaultGraph, ex:books;
                      ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;
        var config = load(ttl);

        assertRows(rows(config, EX + "SELECT ?o WHERE { ?s ex:title ?o }"),
                row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
        assertRows(rows(config, EX + "SELECT ?o WHERE { GRAPH ex:books { ?s ex:title ?o } }"),
                row("\"Refactoring\"" + STRING), row("\"SICP\"" + STRING));
    }


    @Test
    @DisplayName("rr:class triples inherit subject graphs")
    void classesUseSubjectGraphs() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [
                          rr:template "http://ex/book/{isbn}";
                          rr:class ex:Book, ex:Publication;
                          rr:graph ex:books;
                      ].
                """;
        var config = load(ttl);

        assertRows(rows(config, EX + "SELECT ?s ?type WHERE { GRAPH ex:books { ?s a ?type } }"),
                row("<http://ex/book/isbn-1>", "<http://example.com/ns#Book>"),
                row("<http://ex/book/isbn-1>", "<http://example.com/ns#Publication>"),
                row("<http://ex/book/isbn-2>", "<http://example.com/ns#Book>"),
                row("<http://ex/book/isbn-2>", "<http://example.com/ns#Publication>"));
        assertRows(rows(config, EX + "SELECT ?s WHERE { ?s a ?type }"));
    }


    @Test
    @DisplayName("the same subject and predicate-object graph is emitted once")
    void duplicateTargetGraphIsCollapsed() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:graph ex:books ];
                      rr:predicateObjectMap [
                          rr:predicate ex:title;
                          rr:objectMap [ rr:column "title" ];
                          rr:graph ex:books;
                      ].
                """;

        assertRows(loadAndQuery(ttl,
                EX + "SELECT ?s WHERE { GRAPH ex:books { ?s ex:title ?title } }"),
                row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }


    @Test
    @DisplayName("a named graph that receives no triples is not part of the dataset")
    void emptyNamedGraphIsNotEnumerated() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.empty" ];
                      rr:subjectMap [ rr:template "http://ex/e/{id}"; rr:graph ex:emptyGraph ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        assertRows(loadAndQuery(ttl, "SELECT ?g WHERE { GRAPH ?g { } }"));
        assertRows(loadAndQuery(ttl, "SELECT ?g WHERE { GRAPH ?g { ?s ?p ?o } }"));
    }


    @Test
    void subjectWithAGraphCanBeReusedAsAnObject() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery "SELECT 1 AS id" ];
                     rr:subjectMap <#m>; rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap <#m> ].
                <#m> rr:template "http://example.org/{id}"; rr:graph ex:g.
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { GRAPH ex:g { ?s ex:p ?s } }"),
                row("<http://example.org/1>"));
    }
}

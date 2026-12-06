package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLUnsupportedException;


/** Column- and template-valued predicate and graph maps (R2RML sections 6.3, 7.2, 7.3 and 9). */
class RowDependentTermMapIT extends AbstractR2RMLIntegrationTest
{
    private static final String G = "http://example.com/graph/";


    @Test
    @DisplayName("a template-valued predicate map generates the predicate per row")
    void templatePredicateMap() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.facts" ];
                      rr:subjectMap [ rr:template "http://ex/thing/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicateMap [ rr:template "http://example.com/ns#{property}" ];
                          rr:objectMap [ rr:column "value" ] ].
                """;

        assertRows(loadAndQuery(ttl, "SELECT ?s ?p ?o WHERE { ?s ?p ?o }"),
                row("<http://ex/thing/1>", "<http://example.com/ns#color>", literal("red")),
                row("<http://ex/thing/2>", "<http://example.com/ns#size>", literal("large")),
                row("<http://ex/thing/3>", "<http://example.com/ns#color>", literal("blue")));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:color ?o }"), row(literal("red")),
                row(literal("blue")));
    }


    @Test
    @DisplayName("a column-valued predicate map uses the IRI in the column")
    void columnPredicateMap() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.iri_vals" ];
                      rr:subjectMap [ rr:template "http://ex/r/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicateMap [ rr:column "uri" ];
                          rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, "SELECT ?p WHERE { <http://ex/r/2> ?p ?o }"),
                row("<http://example.com/thing/2>"));
    }


    @Test
    @DisplayName("a template-valued graph map assigns each row to its graph")
    void templateGraphMap() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.facts" ];
                      rr:subjectMap [ rr:template "http://ex/thing/{id}";
                                      rr:graphMap [ rr:template "http://example.com/graph/{graph}" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:value; rr:objectMap [ rr:column "value" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?g ?o WHERE { GRAPH ?g { ?s ex:value ?o } }"),
                row("<" + G + "g1>", literal("red")),
                row("<" + G + "g2>", literal("large")),
                row("<" + G + "g2>", literal("blue")));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { GRAPH <" + G + "g2> { ?s ex:value ?o } }"),
                row(literal("large")), row(literal("blue")));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:value ?o }"));
    }


    @Test
    @DisplayName("a row-dependent graph map combines with constant graphs and the default graph")
    void rowGraphMapWithConstantGraphs() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.facts" ];
                      rr:subjectMap [ rr:template "http://ex/thing/{id}"; rr:graph rr:defaultGraph ];
                      rr:predicateObjectMap [ rr:predicate ex:value; rr:objectMap [ rr:column "value" ];
                                              rr:graphMap [ rr:column "graph"; rr:termType rr:IRI ] ].
                """;

        // The column holds relative IRIs, which get the processor base.
        assertRows(loadAndQuery(ttl, "http://base.example/",
                EX + "SELECT ?g WHERE { GRAPH ?g { <http://ex/thing/1> ex:value ?o } }"),
                row("<http://base.example/g1>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/thing/1> ex:value ?o }"),
                row(literal("red")));
    }


    @Test
    @DisplayName("a row-dependent graph map generating rr:defaultGraph assigns the row to the default graph")
    void rowGraphMapGeneratingTheDefaultGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.graph_rows" ];
                      rr:subjectMap [ rr:template "http://ex/row/{id}"; rr:graphMap [ rr:column "g" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?g ?s WHERE { GRAPH ?g { ?s ex:id ?o } }"),
                row("<" + G + "a>", "<http://ex/row/1>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:id ?o }"), row("<http://ex/row/2>"));
    }


    @Test
    @DisplayName("blank nodes generated into different row-dependent graphs are distinct")
    void blankNodesAreScopedToRowGraphs() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.facts" ];
                      rr:subjectMap [ rr:column "property"; rr:termType rr:BlankNode;
                                      rr:graphMap [ rr:template "http://example.com/graph/{graph}" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:value; rr:objectMap [ rr:column "value" ] ].
                """;

        // ids 1 and 3 share the property "color" but go to the graphs g1 and g2, so a shared
        // blank node would carry both of their values
        assertRows(loadAndQuery(ttl, EX + """
                SELECT ?a ?b WHERE {
                    GRAPH ?g1 { ?s1 ex:value ?a } GRAPH ?g2 { ?s2 ex:value ?b }
                    FILTER(sameTerm(?s1, ?s2) && ?a != ?b)
                }"""));
        assertRows(loadAndQuery(ttl, EX + "SELECT (COUNT(DISTINCT ?s) AS ?n) WHERE { GRAPH ?g { ?s ex:value ?o } }"),
                row("\"3\"" + INTEGER));
    }


    @Test
    @DisplayName("a referencing object map takes its row-dependent predicate and graph from the child row")
    void referencingObjectMapWithRowDependentPredicateAndGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#Emp> rr:logicalTable [ rr:tableName "t.emp" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                       rr:predicateObjectMap [
                           rr:predicateMap [ rr:template "http://example.com/ns#worksAs{id}" ];
                           rr:graphMap [ rr:template "http://example.com/graph/{name}" ];
                           rr:objectMap [ rr:parentTriplesMap <#Dept>;
                                          rr:joinCondition [ rr:child "dept_id"; rr:parent "id" ] ] ].
                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """;

        assertRows(loadAndQuery(ttl, "SELECT ?g ?p ?o WHERE { GRAPH ?g { <http://ex/emp/2> ?p ?o } }"),
                row("<" + G + "Bob>", "<http://example.com/ns#worksAs2>", "<http://ex/dept/20>"));
    }


    @Test
    @DisplayName("a join to blank-node subjects in a row-dependent graph is reported as unsupported")
    void joinToBlankNodesInRowGraphIsUnsupported()
    {
        String ttl = PREFIXES + """
                <#Emp> rr:logicalTable [ rr:tableName "t.emp" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}";
                                       rr:graphMap [ rr:template "http://example.com/graph/{name}" ] ];
                       rr:predicateObjectMap [ rr:predicate ex:department;
                           rr:objectMap [ rr:parentTriplesMap <#Dept>;
                                          rr:joinCondition [ rr:child "dept_id"; rr:parent "id" ] ] ].
                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:column "name"; rr:termType rr:BlankNode ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("row-dependent graph"), ex::getMessage);
    }


    @Test
    @DisplayName("a row-dependent graph map that generates a constant graph adds no second copy of its triples")
    void rowGraphMapOverlappingAConstantGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.overlaps" ];
                      rr:subjectMap [ rr:template "http://ex/row/{id}";
                                      rr:graph <http://example.com/graph/a>; rr:graphMap [ rr:column "g" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?g ?s WHERE { GRAPH ?g { ?s ex:id ?o } }"),
                row("<" + G + "a>", "<http://ex/row/1>"),
                row("<" + G + "a>", "<http://ex/row/2>"),
                row("<" + G + "a>", "<http://ex/row/3>"),
                row("<" + G + "b>", "<http://ex/row/2>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:id ?o }"), row("<http://ex/row/3>"));
    }


    @Test
    @DisplayName("a row-dependent graph map that generates rr:defaultGraph adds no second copy to a default graph")
    void rowGraphMapOverlappingTheConstantDefaultGraph() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.overlaps" ];
                      rr:subjectMap [ rr:template "http://ex/row/{id}";
                                      rr:graph rr:defaultGraph; rr:graphMap [ rr:column "g" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:id ?o }"),
                row("<http://ex/row/1>"), row("<http://ex/row/2>"), row("<http://ex/row/3>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?g ?s WHERE { GRAPH ?g { ?s ex:id ?o } }"),
                row("<" + G + "a>", "<http://ex/row/1>"),
                row("<" + G + "b>", "<http://ex/row/2>"));
    }


    @Test
    @DisplayName("two row-dependent graph maps generating one graph add one copy, also when the first one is null")
    void overlappingRowGraphMaps() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [
                          rr:sqlQuery "SELECT id, CASE WHEN id = 2 THEN NULL ELSE g END AS g1, g AS g2 FROM t.overlaps" ];
                      rr:subjectMap [ rr:template "http://ex/row/{id}";
                                      rr:graphMap [ rr:column "g1" ], [ rr:column "g2" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?g ?s WHERE { GRAPH ?g { ?s ex:id ?o } }"),
                row("<" + G + "a>", "<http://ex/row/1>"),
                row("<" + G + "b>", "<http://ex/row/2>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:id ?o }"), row("<http://ex/row/3>"));
    }


    @Test
    @DisplayName("a row-dependent predicate map that generates a constant predicate adds no second copy")
    void rowPredicateMapOverlappingAConstantPredicate() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.overlaps" ];
                      rr:subjectMap [ rr:template "http://ex/row/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:predicateMap [ rr:column "p" ];
                                              rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, "SELECT ?s ?p WHERE { ?s ?p ?o }"),
                row("<http://ex/row/1>", "<http://example.com/ns#p>"),
                row("<http://ex/row/2>", "<http://example.com/ns#p>"),
                row("<http://ex/row/2>", "<http://example.com/ns#q>"),
                row("<http://ex/row/3>", "<http://example.com/ns#p>"));
    }
}

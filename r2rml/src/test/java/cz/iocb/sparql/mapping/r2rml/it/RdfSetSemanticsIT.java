package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.mapping.JoinTableQuadMapping;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;


/**
 * The output dataset is a set of quads (R2RML section 11), and blank nodes are scoped to their graph (section 9.1).
 */
class RdfSetSemanticsIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("duplicate rows of a keyless table generate each triple once")
    void duplicateRowsGenerateOneTriple() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.dup" ];
                      rr:subjectMap [ rr:template "http://ex/person/{name}"; rr:class ex:Person ];
                      rr:predicateObjectMap [ rr:predicate ex:city; rr:objectMap [ rr:column "city" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?c WHERE { ?s ex:city ?c }"),
                row("<http://ex/person/Bob>", literal("London")),
                row("<http://ex/person/Ann>", literal("Paris")));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Person }"),
                row("<http://ex/person/Bob>"), row("<http://ex/person/Ann>"));
    }


    @Test
    @DisplayName("duplicate rows of a view generate each triple once")
    void duplicateViewRowsGenerateOneTriple() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT name, city FROM t.dup" ];
                      rr:subjectMap [ rr:column "name"; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [ rr:predicate ex:city; rr:objectMap [ rr:column "city" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?c WHERE { ?s ex:city ?c }"), row(literal("London")),
                row(literal("Paris")));
    }


    @Test
    @DisplayName("a non-1:1 referencing join generates each triple once")
    void nonOneToOneJoinGeneratesOneTriple() throws Exception
    {
        String ttl = PREFIXES + """
                <#Child> rr:logicalTable [ rr:tableName "t.dup_child" ];
                         rr:subjectMap [ rr:template "http://ex/child/{id}" ];
                         rr:predicateObjectMap [ rr:predicate ex:city;
                             rr:objectMap [ rr:parentTriplesMap <#Parent>;
                                            rr:joinCondition [ rr:child "code"; rr:parent "code" ] ] ].
                <#Parent> rr:logicalTable [ rr:tableName "t.dup_parent" ];
                          rr:subjectMap [ rr:template "http://ex/city/{label}" ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:city ?o }"),
                row("<http://ex/child/1>", "<http://ex/city/London>"));
    }


    @Test
    @DisplayName("child rows joined by different keys to parents of one object generate one triple")
    void joinOverDistinctKeysToOneObjectGeneratesOneTriple() throws Exception
    {
        String ttl = PREFIXES + """
                <#Enrol> rr:logicalTable [ rr:tableName "t.enrol" ];
                         rr:subjectMap [ rr:template "http://ex/student/{student}" ];
                         rr:predicateObjectMap [ rr:predicate ex:dept;
                             rr:objectMap [ rr:parentTriplesMap <#Course>;
                                            rr:joinCondition [ rr:child "course"; rr:parent "id" ] ] ].
                <#Course> rr:logicalTable [ rr:tableName "t.course" ];
                          rr:subjectMap [ rr:template "http://ex/dept/{dept}" ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:dept ?o }"),
                row("<http://ex/student/1>", "<http://ex/dept/CS>"));
    }


    @Test
    @DisplayName("blank nodes generated from one row into two named graphs are distinct")
    void blankNodesAreScopedToConstantGraphs() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:column "isbn"; rr:termType rr:BlankNode; rr:graph ex:g1, ex:g2 ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + """
                SELECT ?t WHERE {
                    GRAPH ex:g1 { ?a ex:title ?t } GRAPH ex:g2 { ?b ex:title ?t } FILTER(sameTerm(?a, ?b))
                }"""));
        assertRows(loadAndQuery(ttl, EX + """
                SELECT ?t WHERE { GRAPH ex:g1 { ?a ex:title ?t } GRAPH ex:g1 { ?b ex:title ?t } FILTER(sameTerm(?a, ?b)) }
                """), row(literal("Refactoring")), row(literal("SICP")));
    }


    @Test
    @DisplayName("a joined blank node belongs to each constant graph its triple is generated into")
    void joinedBlankNodesAreScopedToConstantGraphs() throws Exception
    {
        SparqlDatabaseConfiguration config = load(PREFIXES + """
                <#Emp> rr:logicalTable [ rr:tableName "t.emp" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}"; rr:graph ex:g1, ex:g2 ];
                       rr:predicateObjectMap [ rr:predicate ex:department;
                           rr:objectMap [ rr:parentTriplesMap <#Dept>;
                                          rr:joinCondition [ rr:child "dept_id"; rr:parent "id" ] ] ].
                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:column "name"; rr:termType rr:BlankNode; rr:graph ex:g1, ex:g2 ];
                        rr:predicateObjectMap [ rr:predicate ex:label; rr:objectMap [ rr:column "name" ] ].
                """);

        // both keys are known, so the engine joins the tables itself
        assertTrue(config.getMappings(null).stream().anyMatch(JoinTableQuadMapping.class::isInstance));
        assertRows(rows(config, EX + "SELECT ?s ?l WHERE { GRAPH ex:g1 { ?s ex:department ?o . ?o ex:label ?l } }"),
                row("<http://ex/emp/1>", literal("Engineering")), row("<http://ex/emp/2>", literal("Sales")));
        assertRows(rows(config, EX + """
                SELECT ?s WHERE { GRAPH ex:g1 { ?s ex:department ?o } GRAPH ex:g2 { ?s ex:department ?o } }"""));
    }


    @Test
    void shortcutAndEquivalentConstantGenerateOneTriple() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery "SELECT 1 AS id" ];
                     rr:subject ex:s;
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:o; rr:objectMap [ rr:constant ex:o ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:p ?o }"), row("<http://example.com/ns#o>"));
    }


    @Test
    void disjointSubjectTemplatesKeepTheirIntegerKeys() throws Exception
    {
        var config = load(PREFIXES + """
                <#E> rr:logicalTable [ rr:tableName "t.emp" ];
                     rr:subjectMap [ rr:template "http://ex/employee/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                <#D> rr:logicalTable [ rr:tableName "t.dept" ];
                     rr:subjectMap [ rr:template "http://ex/department/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """);

        // A UNION would give the same answer but hide both integer keys behind text expressions.
        assertEquals(2, config.getMappings(null).size());
        for(var mapping : config.getMappings(null))
        {
            assertInstanceOf(IntegerUserIriClass.class, mapping.getSubject().getResourceClass(null));
            assertInstanceOf(TableColumn.class, mapping.getSubject().getColumns(null).getFirst());
        }
        assertRows(rows(config, EX + "SELECT ?n WHERE { <http://ex/employee/1> ex:name ?n }"), row(literal("Alice")));
    }


    @Test
    void extendedPrefixCanStillGenerateTheSameIri() throws Exception
    {
        String ttl = PREFIXES + """
                <#A> rr:logicalTable [ rr:sqlQuery "SELECT 12 AS id" ];
                     rr:subjectMap [ rr:template "http://ex/a{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:o ].
                <#B> rr:logicalTable [ rr:sqlQuery "SELECT 2 AS id" ];
                     rr:subjectMap [ rr:template "http://ex/a1{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:o ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:p ex:o }"), row("<http://ex/a12>"));
    }


    @Test
    void disjointLiteralClassesKeepSeparateMappings() throws Exception
    {
        var config = load(PREFIXES + """
                <#T> rr:logicalTable [ rr:tableName "t.emp" ];
                     rr:subjectMap [ rr:template "http://ex/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:p;
                         rr:objectMap [ rr:column "name"; rr:language "en" ],
                                      [ rr:column "name"; rr:language "cs" ],
                                      [ rr:column "name" ], [ rr:column "id" ] ].
                """);

        assertEquals(4, config.getMappings(null).size());
        assertRows(rows(config, EX + "SELECT ?o WHERE { <http://ex/1> ex:p ?o }"),
                row("\"Alice\"@en"), row("\"Alice\"@cs"), row(literal("Alice")), row("\"1\"" + INTEGER));
    }


    @Test
    void overlappingSourcesAreDistinctBeforeProjectionAndAggregation() throws Exception
    {
        String ttl = PREFIXES + """
                <#A> rr:logicalTable [ rr:tableName "t.emp" ];
                     rr:subjectMap [ rr:template "http://ex/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:object "Alice" ].
                <#B> rr:logicalTable [ rr:sqlQuery "SELECT id, name FROM t.emp WHERE id = 1" ];
                     rr:subjectMap [ rr:template "http://ex/{id}" ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column "name" ] ].
                """;

        var config = load(ttl);
        assertRows(rows(config, EX + "SELECT ?o WHERE { ?s ex:p ?o }"),
                row(literal("Alice")), row(literal("Alice")), row(literal("Alice")));
        assertRows(rows(config, EX + "SELECT (COUNT(*) AS ?n) WHERE { ?s ex:p ?o }"), row("\"3\"" + INTEGER));
    }


    @Test
    void equalNumericValuesWithDifferentLexicalFormsStayDistinct() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery "SELECT 1 AS id" ]; rr:subject ex:s;
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:object "01"^^xsd:integer, "1"^^xsd:integer;
                                             rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:p ?o }"),
                row("\"01\"" + INTEGER), row("\"1\"" + INTEGER));
    }


    @Test
    void constantAndGeneratedGraphsShareBlankNodeIdentity() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:sqlQuery "SELECT 7 AS id, 'http://example.com/ns#g' AS g" ];
                     rr:subjectMap [ rr:column "id"; rr:termType rr:BlankNode ];
                     rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:a; rr:graph ex:g ];
                     rr:predicateObjectMap [ rr:predicate ex:q; rr:object ex:b; rr:graphMap [ rr:column "g" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { GRAPH ex:g { ?s ex:p ex:a; ex:q ex:b } }"), row("_:"));
    }


    @Test
    @DisplayName("a triple of constants is generated once, whatever the number of rows, and not for an empty table")
    void constantTriplesAreGeneratedOnce() throws Exception
    {
        String mapping = PREFIXES + """
                <#Rows> rr:logicalTable [ rr:tableName "t.dup" ];
                        rr:subjectMap [ rr:constant ex:Company; rr:class ex:Org ];
                        rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:o ].
                <#None> rr:logicalTable [ rr:tableName "t.empty" ];
                        rr:subjectMap [ rr:constant ex:Nobody; rr:class ex:Org ].
                """;

        assertRows(loadAndQuery(mapping, EX + "SELECT ?s ?c WHERE { ?s a ?c }"), row("<http://example.com/ns#Company>",
                "<http://example.com/ns#Org>"));
        assertRows(loadAndQuery(mapping, EX + "SELECT ?o WHERE { ex:Company ex:p ?o }"),
                row("<http://example.com/ns#o>"));
        assertRows(loadAndQuery(mapping, EX + "SELECT (COUNT(*) AS ?n) WHERE { ?s ?p ?o }"), row("\"2\"" + INTEGER));
    }


    @Test
    @DisplayName("a converted literal and the equal literal of a native column are one term in a union")
    void convertedAndNativeLiteralsOfOneTermAreOne() throws Exception
    {
        String ttl = PREFIXES + """
                <#Native> rr:logicalTable [ rr:tableName "t.types" ];
                          rr:subjectMap [ rr:constant ex:all ];
                          rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "c_int" ] ].
                <#Converted> rr:logicalTable [ rr:sqlQuery "SELECT '42'::varchar AS v UNION ALL SELECT '043'" ];
                             rr:subjectMap [ rr:constant ex:all ];
                             rr:predicateObjectMap [ rr:predicate ex:v;
                                 rr:objectMap [ rr:column "v"; rr:datatype xsd:integer ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?v WHERE { ex:all ex:v ?v }"), row("\"42\"" + INTEGER),
                row("\"43\"" + INTEGER), row("\"043\"" + INTEGER));
    }


    @Test
    @DisplayName("two bigint keys equal to one double precision value generate the same triple only once")
    void mixedTypeJoinDeduplicatesAfterComparison() throws Exception
    {
        String ttl = PREFIXES + """
                <#Child> rr:logicalTable [ rr:tableName "t.float_child" ];
                         rr:subjectMap [ rr:template "http://ex/child/{id}" ];
                         rr:predicateObjectMap [ rr:predicate ex:p;
                             rr:objectMap [ rr:parentTriplesMap <#Parent>;
                                 rr:joinCondition [ rr:child "fk"; rr:parent "id" ] ] ].
                <#Parent> rr:logicalTable [ rr:tableName "t.bigint_parent" ];
                          rr:subject ex:one.
                """;

        assertRows(loadAndQuery(ttl, "SELECT ?s ?p ?o WHERE { ?s ?p ?o }"),
                row("<http://ex/child/1>", "<http://example.com/ns#p>", "<http://example.com/ns#one>"));
    }


    @ParameterizedTest
    @ValueSource(strings = { "t.text_parent", "t.ci_parent" })
    @DisplayName("two parent keys equal to one child key in its collation generate the same triple only once")
    void caseInsensitiveJoinDeduplicatesAfterComparison(String parent) throws Exception
    {
        String ttl = PREFIXES + """
                <#Child> rr:logicalTable [ rr:tableName "t.ci_child" ];
                         rr:subjectMap [ rr:template "http://ex/child/{id}" ];
                         rr:predicateObjectMap [ rr:predicate ex:p;
                             rr:objectMap [ rr:parentTriplesMap <#Parent>;
                                 rr:joinCondition [ rr:child "code"; rr:parent "code" ] ] ].
                <#Parent> rr:logicalTable [ rr:tableName "%s" ];
                          rr:subjectMap [ rr:template "http://ex/dept/{dept}" ].
                """.formatted(parent);

        SparqlDatabaseConfiguration config = load(ttl);

        // the number of rows of a direct join depends on the plan PostgreSQL chooses
        assertFalse(config.getMappings(null).getFirst() instanceof JoinTableQuadMapping);
        assertRows(rows(config, "SELECT (COUNT(*) AS ?n) WHERE { ?s ?p ?o }"), row("\"20\"" + INTEGER));
        assertRows(rows(config, "SELECT ?o WHERE { <http://ex/child/1> ?p ?o }"), row("<http://ex/dept/CS>"));
    }


    @Test
    @DisplayName("a constant subject and object are not repeated per row when FROM merges their generated graph")
    void constantSubjectAndObjectInAGeneratedGraphGiveOneSolution() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:tableName "t.facts" ];
                     rr:subjectMap [ rr:constant ex:Company; rr:class ex:Org;
                                     rr:graphMap [ rr:template "http://example.com/graph/{graph}" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s FROM <http://example.com/graph/g2> WHERE { ?s a ex:Org }"),
                row("<http://example.com/ns#Company>"));
    }


    @Test
    @DisplayName("a constant subject and object are not repeated per row for a negated property path")
    void constantSubjectAndObjectGiveOneSolutionForANegatedPath() throws Exception
    {
        String ttl = PREFIXES + """
                <#T> rr:logicalTable [ rr:tableName "t.facts" ];
                     rr:subject ex:s;
                     rr:predicateObjectMap [ rr:predicateMap [ rr:template "http://example.com/ns#{property}" ];
                                             rr:object ex:o ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s !ex:size ?o }"),
                row("<http://example.com/ns#s>"));
    }
}

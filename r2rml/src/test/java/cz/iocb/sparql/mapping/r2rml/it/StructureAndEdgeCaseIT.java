package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.request.RdfNode;


@DisplayName("R2RML structure & edge cases")
class StructureAndEdgeCaseIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";
    private static final String STRING = "^^<http://www.w3.org/2001/XMLSchema#string>";
    private static final String INTEGER = "^^<http://www.w3.org/2001/XMLSchema#integer>";


    @Test
    @DisplayName("multiple predicate-object maps on one subject")
    void multiplePredicateObjectMaps() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:num; rr:objectMap [ rr:column "c_int" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:str; rr:objectMap [ rr:column "c_varchar" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?p ?o WHERE { <http://ex/t/1> ?p ?o }");

        assertRows(r,
                row("<http://example.com/ns#num>", "\"42\"" + INTEGER),
                row("<http://example.com/ns#str>", "\"hello\"" + STRING));
    }


    @Test
    @DisplayName("multiple triples maps over different tables are all loaded")
    void multipleTriplesMaps() throws Exception
    {
        String ttl = PREFIXES + """
                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ];
                        rr:predicateObjectMap [ rr:predicate ex:label; rr:objectMap [ rr:column "name" ] ].

                <#Book> rr:logicalTable [ rr:tableName "t.book" ];
                        rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                        rr:predicateObjectMap [ rr:predicate ex:label; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:label ?o }");

        assertRows(r,
                row("\"Engineering\"" + STRING),
                row("\"Sales\"" + STRING),
                row("\"Refactoring\"" + STRING),
                row("\"SICP\"" + STRING));
    }


    @Test
    @DisplayName("NULL column value emits no triple for that row")
    void nullColumnSkipped() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:opt; rr:objectMap [ rr:column "c_opt" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:opt ?o }");

        // id=2 has c_opt = NULL, so only id=1 produces a triple.
        assertRows(r, row("<http://ex/t/1>", "\"present\"" + STRING));
    }


    @Test
    @DisplayName("a mapping over an empty table yields no triples")
    void emptyTable() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.empty" ];
                      rr:subjectMap [ rr:template "http://ex/e/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:name ?o }");

        assertRows(r); // empty
    }
}

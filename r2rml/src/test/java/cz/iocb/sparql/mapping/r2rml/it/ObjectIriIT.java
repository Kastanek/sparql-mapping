package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;


@DisplayName("IRI object maps")
class ObjectIriIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("rr:constant IRI object")
    void constantIriObject() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:license;
                          rr:objectMap [ rr:constant <http://creativecommons.org/licenses/by/4.0/> ];
                      ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/book/isbn-1> ex:license ?o }");

        assertRows(r, row("<http://creativecommons.org/licenses/by/4.0/>"));
    }


    @Test
    @DisplayName("an IRI-valued column gives the object IRI")
    void columnAsIriObject() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.iri_vals" ];
                      rr:subjectMap [ rr:template "http://ex/iv/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:ref;
                          rr:objectMap [ rr:column "uri"; rr:termType rr:IRI ];
                      ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:ref ?o }");

        assertRows(r, row("<http://example.com/thing/1>"), row("<http://example.com/thing/2>"));
    }


    @Test
    @DisplayName("rr:template IRI object map")
    void templateIriObject() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:deptRef;
                          rr:objectMap [ rr:template "http://ex/dept/{dept_id}" ];
                      ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:deptRef ?o }");

        // Carol's dept_id is NULL, so no object for her
        assertRows(r, row("<http://ex/dept/10>"), row("<http://ex/dept/20>"));
    }


    @Test
    @DisplayName("a template without column references generates the IRI that a column with the same text does")
    void columnFreeTemplateAgreesWithAColumn() throws Exception
    {
        List<String> texts = List.of("urn:uuid:graph", "urn:x:1", "http://user@example.com/x", "file:/x", "http:x",
                "http://[::1]:80/x", "http://example.com:abc/", "HTTP://Example.com/%c3%a9?q#f", "kořen/a", "a#b", "");

        for(String text : texts)
        {
            String ttl = PREFIXES + """
                    <#T> rr:logicalTable [ rr:sqlQuery "SELECT '%1$s'::varchar AS v" ]; rr:subject ex:s;
                         rr:predicateObjectMap [ rr:predicate ex:template; rr:objectMap [ rr:template "%1$s" ] ],
                             [ rr:predicate ex:column; rr:objectMap [ rr:column "v"; rr:termType rr:IRI ] ].
                    """.formatted(text);

            List<List<String>> rows = loadAndQuery(ttl, "http://base.example/",
                    EX + "SELECT ?t ?c WHERE { ex:s ex:template ?t; ex:column ?c }");

            assertEquals(1, rows.size(), text);
            assertEquals(rows.getFirst().get(1), rows.getFirst().get(0), text);
        }
    }
}

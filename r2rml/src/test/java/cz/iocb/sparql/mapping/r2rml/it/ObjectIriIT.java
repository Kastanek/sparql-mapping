package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.request.RdfNode;


@DisplayName("R2RML object maps — IRIs")
class ObjectIriIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";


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

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/book/isbn-1> ex:license ?o }");

        assertRows(r, row("<http://creativecommons.org/licenses/by/4.0/>"));
    }


    @Test
    @DisplayName("rr:column + rr:termType rr:IRI — the column value is the object IRI")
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

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:ref ?o }");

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

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:deptRef ?o }");

        // Carol's dept_id is NULL, so no object IRI is produced for her row.
        assertRows(r, row("<http://ex/dept/10>"), row("<http://ex/dept/20>"));
    }
}

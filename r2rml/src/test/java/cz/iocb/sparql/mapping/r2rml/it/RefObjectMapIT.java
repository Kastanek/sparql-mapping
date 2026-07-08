package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.request.RdfNode;


@DisplayName("R2RML referencing object maps (joins)")
class RefObjectMapIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";


    @Test
    @DisplayName("single-column join; non-matching (NULL) child row is filtered out")
    void singleColumnJoin() throws Exception
    {
        String ttl = PREFIXES + """
                <#Emp> rr:logicalTable [ rr:tableName "t.emp" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                       rr:predicateObjectMap [
                           rr:predicate ex:department;
                           rr:objectMap [
                               rr:parentTriplesMap <#Dept>;
                               rr:joinCondition [ rr:child "dept_id"; rr:parent "id" ];
                           ];
                       ].

                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:department ?o }");

        // Carol (id=3) has a NULL dept_id, so the join produces no triple for her.
        assertRows(r,
                row("<http://ex/emp/1>", "<http://ex/dept/10>"),
                row("<http://ex/emp/2>", "<http://ex/dept/20>"));
    }


    @Test
    @DisplayName("multi-column join; unmatched composite key is filtered out")
    void multiColumnJoin() throws Exception
    {
        String ttl = PREFIXES + """
                <#Cell> rr:logicalTable [ rr:tableName "t.cell" ];
                        rr:subjectMap [ rr:template "http://ex/cell/{id}" ];
                        rr:predicateObjectMap [
                            rr:predicate ex:coord;
                            rr:objectMap [
                                rr:parentTriplesMap <#Coord>;
                                rr:joinCondition [ rr:child "row_id"; rr:parent "r" ];
                                rr:joinCondition [ rr:child "col_id"; rr:parent "c" ];
                            ];
                        ].

                <#Coord> rr:logicalTable [ rr:tableName "t.coord" ];
                         rr:subjectMap [ rr:template "http://ex/coord/{id}" ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:coord ?o }");

        // Cell 102 references (9,9), absent from coord, so it yields no triple.
        assertRows(r,
                row("<http://ex/cell/100>", "<http://ex/coord/1>"),
                row("<http://ex/cell/101>", "<http://ex/coord/2>"));
    }
}

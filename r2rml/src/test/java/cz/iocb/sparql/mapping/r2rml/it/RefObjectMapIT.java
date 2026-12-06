package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLSyntaxException;


@DisplayName("R2RML referencing object maps (joins)")
class RefObjectMapIT extends AbstractR2RMLIntegrationTest
{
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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:department ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:coord ?o }");

        // Cell 102 references (9,9), absent from coord, so it yields no triple.
        assertRows(r,
                row("<http://ex/cell/100>", "<http://ex/coord/1>"),
                row("<http://ex/cell/101>", "<http://ex/coord/2>"));
    }


    @Test
    @DisplayName("referencing object map triples can target a named graph")
    void joinInNamedGraph() throws Exception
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
                           rr:graph ex:links;
                       ].

                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """;
        var config = load(ttl);

        assertRows(rows(config, EX + "SELECT ?s ?o WHERE { GRAPH ex:links { ?s ex:department ?o } }"),
                row("<http://ex/emp/1>", "<http://ex/dept/10>"),
                row("<http://ex/emp/2>", "<http://ex/dept/20>"));
        assertRows(rows(config, EX + "SELECT ?s ?o WHERE { ?s ex:department ?o }"));
    }


    @Test
    @DisplayName("explicit same-table join aliases child and parent tables")
    void sameTableJoinCondition() throws Exception
    {
        String ttl = PREFIXES + """
                <#Child> rr:logicalTable [ rr:tableName "t.emp" ];
                         rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                         rr:predicateObjectMap [
                             rr:predicate ex:sameAs;
                             rr:objectMap [
                                 rr:parentTriplesMap <#Parent>;
                                 rr:joinCondition [ rr:child "id"; rr:parent "id" ];
                             ];
                         ].

                <#Parent> rr:logicalTable [ rr:tableName "t.emp" ];
                          rr:subjectMap [ rr:template "http://ex/emp-copy/{id}" ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:sameAs ?o }"),
                row("<http://ex/emp/1>", "<http://ex/emp-copy/1>"),
                row("<http://ex/emp/2>", "<http://ex/emp-copy/2>"),
                row("<http://ex/emp/3>", "<http://ex/emp-copy/3>"));
    }


    @Test
    @DisplayName("no join condition over the same logical table links each row to itself")
    void noJoinSameTable() throws Exception
    {
        String ttl = PREFIXES + """
                <#A> rr:logicalTable [ rr:tableName "t.emp" ];
                     rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                     rr:predicateObjectMap [
                         rr:predicate ex:sameAs;
                         rr:objectMap [ rr:parentTriplesMap <#B> ];
                     ].

                <#B> rr:logicalTable [ rr:tableName "t.emp" ];
                     rr:subjectMap [ rr:template "http://ex/emp2/{id}" ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:sameAs ?o }");

        assertRows(r,
                row("<http://ex/emp/1>", "<http://ex/emp2/1>"),
                row("<http://ex/emp/2>", "<http://ex/emp2/2>"),
                row("<http://ex/emp/3>", "<http://ex/emp2/3>"));
    }


    @Test
    @DisplayName("no join condition across different logical tables is rejected")
    void noJoinDifferentTablesRejected()
    {
        String ttl = PREFIXES + """
                <#Emp> rr:logicalTable [ rr:tableName "t.emp" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                       rr:predicateObjectMap [
                           rr:predicate ex:department;
                           rr:objectMap [ rr:parentTriplesMap <#Dept> ];
                       ].

                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("same logical table"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("an unmapped child column in a locale collation does not reject a parent column of the same name")
    void joinIgnoresTheCollationOfAnUnmappedNamesake() throws Exception
    {
        String ttl = PREFIXES + """
                <#Parent> rr:logicalTable [ rr:tableName "t.name_parent" ];
                          rr:subjectMap [ rr:column "name"; rr:termType rr:BlankNode ].
                <#Child> rr:logicalTable [ rr:tableName "t.name_child" ];
                         rr:subjectMap [ rr:template "http://ex/child/{id}" ];
                         rr:predicateObjectMap [ rr:predicate ex:parent;
                             rr:objectMap [ rr:parentTriplesMap <#Parent>;
                                            rr:joinCondition [ rr:child "pid"; rr:parent "id" ] ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:parent ?o }"), row("<http://ex/child/1>"));
    }
}

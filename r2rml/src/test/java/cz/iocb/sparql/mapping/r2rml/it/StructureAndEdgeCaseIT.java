package cz.iocb.sparql.mapping.r2rml.it;

import java.io.StringReader;
import java.util.List;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLLoader;


@DisplayName("Structure and edge cases")
class StructureAndEdgeCaseIT extends AbstractR2RMLIntegrationTest
{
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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?p ?o WHERE { <http://ex/t/1> ?p ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:label ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:opt ?o }");

        // c_opt of id 2 is NULL, so only id 1 has a triple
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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:name ?o }");

        assertRows(r); // empty
    }


    @Test
    @DisplayName("documents that use the same names are served together by merging their graphs")
    void mergedDocuments() throws Exception
    {
        Model mapping = ModelFactory.createDefaultModel();
        RDFDataMgr.read(mapping, new StringReader(PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT id FROM t.emp WHERE id = 1" ];
                      rr:subjectMap [ rr:template "http://ex/emp/{id}"; rr:class ex:Employee ].
                """), "http://example.com/employees", Lang.TURTLE);
        RDFDataMgr.read(mapping, new StringReader(PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT id FROM t.dept WHERE id = 10" ];
                      rr:subjectMap [ rr:template "http://ex/dept/{id}"; rr:class ex:Department ].
                """), "http://example.com/departments", Lang.TURTLE);

        var config = new R2RMLLoader().load(null, DATASOURCE, mapping, R2RMLLoader.DEFAULT_BASE_IRI);

        assertRows(rows(config, EX + "SELECT ?s ?c WHERE { ?s a ?c }"),
                row("<http://ex/emp/1>", "<http://example.com/ns#Employee>"),
                row("<http://ex/dept/10>", "<http://example.com/ns#Department>"));
    }
}

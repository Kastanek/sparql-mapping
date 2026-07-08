package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.request.RdfNode;


@DisplayName("R2RML subject maps")
class SubjectMapIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";


    @Test
    @DisplayName("rr:template subject over an integer column")
    void templateSubjectIntColumn() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "c_int" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:v ?o }");

        assertRows(r, row("<http://ex/t/1>"), row("<http://ex/t/2>"));
    }


    @Test
    @DisplayName("rr:template subject over a varchar column")
    void templateSubjectVarcharColumn() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:title ?o }");

        assertRows(r, row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }


    @Test
    @DisplayName("rr:column subject — the column value is itself the IRI")
    void columnSubject() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.iri_vals" ];
                      rr:subjectMap [ rr:column "uri" ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:id ?o }");

        assertRows(r, row("<http://example.com/thing/1>"), row("<http://example.com/thing/2>"));
    }


    @Test
    @DisplayName("rr:subject constant shortcut — every row shares one subject IRI")
    void constantSubjectShortcut() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subject ex:Company;
                      rr:predicateObjectMap [ rr:predicate ex:employee; rr:objectMap [ rr:column "name" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ex:Company ex:employee ?o }");

        assertRows(r,
                row("\"Alice\"^^<http://www.w3.org/2001/XMLSchema#string>"),
                row("\"Bob\"^^<http://www.w3.org/2001/XMLSchema#string>"),
                row("\"Carol\"^^<http://www.w3.org/2001/XMLSchema#string>"));
    }


    @Test
    @DisplayName("blank-node subject from an integer column (rr:termType rr:BlankNode)")
    void blankNodeSubjectIntColumn() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:column "id"; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:name ?o }");

        assertRows(r,
                row("_:", "\"Alice\"^^<http://www.w3.org/2001/XMLSchema#string>"),
                row("_:", "\"Bob\"^^<http://www.w3.org/2001/XMLSchema#string>"),
                row("_:", "\"Carol\"^^<http://www.w3.org/2001/XMLSchema#string>"));
    }


    @Test
    @DisplayName("blank-node subject from a varchar column (rr:termType rr:BlankNode)")
    void blankNodeSubjectVarcharColumn() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:column "isbn"; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:title ?o }");

        assertRows(r,
                row("_:", "\"Refactoring\"^^<http://www.w3.org/2001/XMLSchema#string>"),
                row("_:", "\"SICP\"^^<http://www.w3.org/2001/XMLSchema#string>"));
    }


    @Test
    @DisplayName("rr:class shortcut emits an rdf:type triple")
    void classShortcutEmitsType() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:class ex:Book ];
                      rr:predicateObjectMap [ rr:predicate ex:title; rr:objectMap [ rr:column "title" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Book }");

        assertRows(r, row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }
}

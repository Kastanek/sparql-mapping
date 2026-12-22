package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.mapping.r2rml.R2RMLLoader;
import cz.iocb.sparql.mapping.r2rml.R2RMLSyntaxException;


@DisplayName("R2RML subject maps")
class SubjectMapIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("rr:template subject over an integer column")
    void templateSubjectIntColumn() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "c_int" ] ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:v ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:title ?o }");

        assertRows(r, row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }


    @Test
    @DisplayName("a column-valued subject map gives the subject IRI")
    void columnSubject() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.iri_vals" ];
                      rr:subjectMap [ rr:column "uri" ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:id ?o }");

        assertRows(r, row("<http://example.com/thing/1>"), row("<http://example.com/thing/2>"));
    }


    @Test
    @DisplayName("the rr:subject shortcut gives every row one subject")
    void constantSubjectShortcut() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subject ex:Company;
                      rr:predicateObjectMap [ rr:predicate ex:employee; rr:objectMap [ rr:column "name" ] ].
                """;

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { ex:Company ex:employee ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:name ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:title ?o }");

        assertRows(r,
                row("_:", "\"Refactoring\"^^<http://www.w3.org/2001/XMLSchema#string>"),
                row("_:", "\"SICP\"^^<http://www.w3.org/2001/XMLSchema#string>"));
    }


    @Test
    @DisplayName("an integer template with the placeholder in a fragment generates and finds its IRIs")
    void integerTemplateInAFragment() throws Exception
    {
        SparqlDatabaseConfiguration config = load(PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:template "http://ex/emp#{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """);

        assertInstanceOf(IntegerUserIriClass.class,
                config.getMappings(null).getFirst().getSubject().getResourceClass(null));
        assertRows(rows(config, EX + "SELECT ?s WHERE { ?s ex:name ?n }"),
                row("<http://ex/emp#1>"), row("<http://ex/emp#2>"), row("<http://ex/emp#3>"));
        assertRows(rows(config, EX + "SELECT ?n WHERE { <http://ex/emp#2> ex:name ?n }"), row(literal("Bob")));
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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Book }");

        assertRows(r, row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }


    @Test
    @DisplayName("an IRI template without column references is a constant, resolved against the base IRI")
    void columnFreeIriTemplateIsAConstant() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.dup" ];
                      rr:subjectMap [ rr:template "company"; rr:class ex:Org ];
                      rr:predicateObjectMap [ rr:predicateMap [ rr:template "http://example.com/ns#p" ];
                          rr:objectMap [ rr:template "http://ex/fixed"; rr:termType rr:IRI ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:p ?o }"),
                row("<" + R2RMLLoader.DEFAULT_BASE_IRI + "company>", "<http://ex/fixed>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Org }"),
                row("<" + R2RMLLoader.DEFAULT_BASE_IRI + "company>"));
    }


    @Test
    @DisplayName("an IRI template without column references that generates an invalid IRI is rejected")
    void columnFreeInvalidIriTemplateIsRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.dup" ];
                      rr:subjectMap [ rr:template "not an iri" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("has no column references"), ex::getMessage);
    }
}

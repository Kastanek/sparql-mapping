package cz.iocb.sparql.mapping.r2rml.it;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;


@DisplayName("R2RML normative term-generation behavior")
class R2RMLConformanceIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("IRI templates apply the R2RML IRI-safe transformation")
    void iriSafeTemplateValues() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.template_values" ];
                      rr:subjectMap [ rr:template "http://example.com/value/{value}"; rr:class ex:Value ].
                """;

        List<List<String>> rows = loadAndQuery(ttl,
                EX + "SELECT ?s WHERE { ?s a ex:Value }");
        assertRows(rows,
                row("<http://example.com/value/Hello%20World%21>"),
                row("<http://example.com/value/2011-08-23T22%3A17%3A00Z>"),
                row("<http://example.com/value/葉篤正>"),
                row("<http://example.com/value/~A_17.1-2>"),
                row("<http://example.com/value/>"));
    }


    @Test
    @DisplayName("IRI templates keep exactly the ucschar ranges of RFC 3987 unencoded")
    void iriSafeEncodingAtTheBoundariesOfUcschar() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery \"""
                          SELECT chr(c) AS v FROM unnest(ARRAY[159, 160, 55295, 57344, 63744, 65519, 65520,
                                                               128512, 921599, 921600]) AS t(c)
                          \""" ];
                      rr:subjectMap [ rr:template "http://example.com/c/{v}"; rr:class ex:C ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:C }"),
                row(iri("%C2%9F")), row(iri("\u00A0")), row(iri("\uD7FF")), row(iri("%EE%80%80")),
                row(iri("\uF900")), row(iri("\uFFEF")), row(iri("%EF%BF%B0")), row(iri(Character.toString(0x1F600))),
                row(iri("%F3%A0%BF%BF")), row(iri(Character.toString(0xE1000))));
    }


    private static String iri(String value)
    {
        return "<http://example.com/c/" + value + ">";
    }


    @Test
    @DisplayName("relative column-valued IRIs use the processor base")
    void relativeColumnIriUsesBase() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://example.com/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:related;
                          rr:objectMap [ rr:column "isbn"; rr:termType rr:IRI ];
                      ].
                """;

        List<List<String>> rows = loadAndQuery(ttl, "http://data.example/book/",
                EX + "SELECT ?o WHERE { <http://example.com/book/isbn-1> ex:related ?o }");
        assertRows(rows, row("<http://data.example/book/isbn-1>"));
    }


    @Test
    @DisplayName("relative template IRIs use the processor base")
    void relativeTemplateIriUsesBase() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "people/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:value; rr:objectMap [ rr:column "c_int" ] ].
                """;

        assertRows(loadAndQuery(ttl, "http://base.example/resource/",
                EX + "SELECT ?s WHERE { ?s ex:value ?value }"),
                row("<http://base.example/resource/people/1>"),
                row("<http://base.example/resource/people/2>"));
    }


    @Test
    @DisplayName("the document base resolves the IRIs of the mapping, the processor base the generated ones")
    void documentAndProcessorBasesAreSeparate() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.dept" ];
                      rr:subjectMap [ rr:template "row/{id}"; rr:class <Thing> ].
                """;

        assertRows(rows(load(ttl, "http://doc.example/", "http://proc.example/"), "SELECT ?s ?c WHERE { ?s a ?c }"),
                row("<http://proc.example/row/10>", "<http://doc.example/Thing>"),
                row("<http://proc.example/row/20>", "<http://doc.example/Thing>"));
    }


    @Test
    @DisplayName("absolute column-valued IRIs are not prefixed with the base")
    void absoluteColumnIriIsUnchanged() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.iri_vals" ];
                      rr:subjectMap [ rr:template "http://example.com/row/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:value;
                          rr:objectMap [ rr:column "uri"; rr:termType rr:IRI ];
                      ].
                """;

        List<List<String>> rows = loadAndQuery(ttl, "http://base.example/",
                EX + "SELECT ?o WHERE { <http://example.com/row/1> ex:value ?o }");
        assertRows(rows, row("<http://example.com/thing/1>"));
    }


    @Test
    @DisplayName("compound templates and trailing text are supported")
    void compoundTemplate() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.coord" ];
                      rr:subjectMap [ rr:template "http://example.com/{r}/column/{c}/cell"; rr:class ex:Cell ].
                """;

        List<List<String>> rows = loadAndQuery(ttl,
                EX + "SELECT ?s WHERE { ?s a ex:Cell }");
        assertRows(rows,
                row("<http://example.com/1/column/1/cell>"),
                row("<http://example.com/1/column/2/cell>"));
    }


    @Test
    @DisplayName("rr:termType has no effect on constant-valued maps")
    void constantTermTypeIsIgnored() throws Exception
    {
        // t.book only provides rows for the constant mapping
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:constant ex:Subject; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [
                          rr:predicate ex:value;
                          rr:objectMap [ rr:constant ex:Object; rr:termType rr:BlankNode ];
                      ].
                """;

        List<List<String>> rows = loadAndQuery(ttl,
                EX + "SELECT DISTINCT ?s ?o WHERE { ?s ex:value ?o }");
        assertRows(rows, row("<http://example.com/ns#Subject>", "<http://example.com/ns#Object>"));
    }


    @Test
    @DisplayName("delimited table and column identifiers are parsed")
    void delimitedIdentifiers() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName '\"quoted.schema\".\"Table.With.Dot\"' ];
                      rr:subjectMap [ rr:template 'http://example.com/{\"Identifier \"\"quoted\"\"\"}' ];
                      rr:predicateObjectMap [
                          rr:predicate ex:value;
                          rr:objectMap [ rr:column '\"Value Column\"' ];
                      ].
                """;

        List<List<String>> rows = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { <http://example.com/row-1> ex:value ?o }");
        assertRows(rows,
                row("\"quoted value\"^^<http://www.w3.org/2001/XMLSchema#string>"));
    }
}

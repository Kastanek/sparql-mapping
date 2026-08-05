package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import cz.iocb.sparql.engine.request.LanguageTaggedLiteral;
import cz.iocb.sparql.engine.request.RdfNode;
import cz.iocb.sparql.engine.request.TypedLiteral;


@DisplayName("R2RML object maps — literals")
class ObjectLiteralIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";
    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";


    /** Map one column of t.types as an object literal and return the value for row id=1. */
    private static RdfNode objectFor(String column, String extraObjectProps) throws Exception
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "%s" %s ] ].
                """).formatted(column, extraObjectProps);

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/t/1> ex:v ?o }");
        assertEquals(1, r.size(), "exactly one object expected for the id=1 subject");
        return r.get(0).get(0);
    }


    static List<Arguments> naturalTypes()
    {
        // column, expected XSD datatype, expected lexical value (null = don't assert value)
        return List.of(
                Arguments.of("c_smallint", XSD + "integer",  "7"),
                Arguments.of("c_int",      XSD + "integer",  "42"),
                Arguments.of("c_bigint",   XSD + "integer",  "9000000000"),
                Arguments.of("c_numeric",  XSD + "decimal",  null),
                Arguments.of("c_real",     XSD + "double",   null),
                Arguments.of("c_double",   XSD + "double",   null),
                Arguments.of("c_bool",     XSD + "boolean",  "true"),
                Arguments.of("c_date",     XSD + "date",     "1999-07-08"),
                Arguments.of("c_ts",       XSD + "dateTime", "1999-07-08T10:11:12"),
                Arguments.of("c_varchar",  XSD + "string",   "hello"));
    }


    @DisplayName("natural SQL → XSD datatype mapping")
    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("naturalTypes")
    void naturalTypeMapping(String column, String datatypeIri, String expectedValue) throws Exception
    {
        RdfNode node = objectFor(column, "");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node,
                () -> column + " should map to a typed literal, got " + node);
        assertEquals(datatypeIri, lit.getDatatype().getValue(), () -> "datatype for " + column);

        if(expectedValue != null)
            assertEquals(expectedValue, lit.getValue(), () -> "lexical value for " + column);
    }


    @Test
    @DisplayName("rr:datatype xsd:integer is preserved on an integer column")
    void datatypeIntegerIsPreserved() throws Exception
    {
        RdfNode node = objectFor("c_int", "; rr:datatype xsd:integer");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "integer", lit.getDatatype().getValue());
        assertEquals("42", lit.getValue());
    }


    @Test
    @DisplayName("rr:datatype xsd:string casts an integer and remains comparable as a string")
    void datatypeStringOnIntegerSupportsStringFilter() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:v;
                          rr:objectMap [ rr:column "c_int"; rr:datatype xsd:string ];
                      ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + """
                SELECT ?v WHERE {
                    <http://ex/t/1> ex:v ?v .
                    FILTER(?v = "42")
                }
                """);

        assertRows(r, row("\"42\"^^<" + XSD + "string>"));
    }


    @Test
    @DisplayName("rr:datatype xsd:decimal on a numeric column maps to xsd:decimal")
    void datatypeDecimalOnNumericColumn() throws Exception
    {
        RdfNode node = objectFor("c_numeric", "; rr:datatype xsd:decimal");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "decimal", lit.getDatatype().getValue());
    }


    @Test
    @DisplayName("rr:datatype xsd:integer on a fractional column raises a data error")
    void datatypeIntegerOnFractionalColumnRaisesADataError()
    {
        Exception ex = assertThrows(Exception.class, () -> objectFor("c_numeric", "; rr:datatype xsd:integer"));

        assertTrue(rootMessage(ex).contains("R2RML data error"), () -> "message: " + rootMessage(ex));
    }


    private static String rootMessage(Throwable t)
    {
        StringBuilder all = new StringBuilder();
        for(Throwable c = t; c != null; c = c.getCause())
            all.append(c.getMessage()).append('\n');
        return all.toString();
    }


    @Test
    @DisplayName("rr:datatype xsd:string keeps a timestamp's natural lexical form")
    void datatypeStringKeepsTheNaturalLexicalForm() throws Exception
    {
        RdfNode node = objectFor("c_ts", "; rr:datatype xsd:string");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "string", lit.getDatatype().getValue());
        assertEquals("1999-07-08T10:11:12", lit.getValue());
    }


    @Test
    @DisplayName("a datatype the engine has no class for is still generated")
    void datatypeOutsideTheBuiltinSetIsGenerated() throws Exception
    {
        RdfNode node = objectFor("c_int", "; rr:datatype xsd:positiveInteger");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "positiveInteger", lit.getDatatype().getValue());
        assertEquals("42", lit.getValue());
    }


    @Test
    @DisplayName("rr:datatype xsd:decimal casts an integer column")
    void datatypeDecimalOnIntegerColumn() throws Exception
    {
        RdfNode node = objectFor("c_int", "; rr:datatype xsd:decimal");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "decimal", lit.getDatatype().getValue());
        assertEquals("42", lit.getValue());
    }


    @Test
    @DisplayName("a built-in override preserves lexical spelling and numeric semantics")
    void datatypeIntegerPreservesLexicalSpellingAndNumericSemantics() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:v;
                          rr:objectMap [ rr:column "c_integer_lex"; rr:datatype xsd:integer ];
                      ].
                """;

        assertRows(loadAndQuery(ttl, EX + """
                SELECT ?v WHERE {
                    <http://ex/t/1> ex:v ?v .
                    FILTER(?v = 1)
                }
                """), row("\"01\"^^<" + XSD + "integer>"));
    }


    @Test
    @DisplayName("an incompatible timestamp-to-date override raises a data error")
    void datatypeDateOnTimestampRaisesADataError()
    {
        assertThrows(Exception.class, () -> objectFor("c_ts", "; rr:datatype xsd:date"));
    }


    @Test
    @DisplayName("xsd:hexBinary rejects a value outside its lexical space")
    void datatypeHexBinaryRejectsInvalidLexicalForm()
    {
        Exception ex = assertThrows(Exception.class,
                () -> objectFor("c_bad_hex", "; rr:datatype xsd:hexBinary"));

        assertTrue(rootMessage(ex).contains("R2RML data error"), () -> "message: " + rootMessage(ex));
    }


    @Test
    @DisplayName("xsd:boolean rejects PostgreSQL-only boolean spellings")
    void datatypeBooleanRejectsNonXsdLexicalForm()
    {
        Exception ex = assertThrows(Exception.class,
                () -> objectFor("c_varchar", "; rr:datatype xsd:boolean"));

        assertTrue(rootMessage(ex).contains("R2RML data error"), () -> "message: " + rootMessage(ex));
    }


    @Test
    @DisplayName("literal rr:template is instantiated")
    void literalTemplate() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:label;
                          rr:objectMap [ rr:template "Title: {title}"; rr:termType rr:Literal ];
                      ].
                """;

        List<List<RdfNode>> rows = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { <http://ex/book/isbn-1> ex:label ?o }");
        assertRows(rows, row("\"Title: Refactoring\"^^<" + XSD + "string>"));
    }


    @Test
    @DisplayName("a literal template can be overridden to a numeric datatype")
    void typedLiteralTemplate() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:v;
                          rr:objectMap [ rr:template "0{c_int}"; rr:datatype xsd:integer ];
                      ].
                """;

        assertRows(loadAndQuery(ttl, EX
                + "SELECT ?v WHERE { <http://ex/t/1> ex:v ?v . FILTER(?v = 42) }"),
                row("\"042\"^^<" + XSD + "integer>"));
    }


    @Test
    @DisplayName("rr:language makes a template-valued object map literal")
    void languageAnnotatedLiteralTemplate() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:label;
                          rr:objectMap [ rr:template "{title}"; rr:language "en" ];
                      ].
                """;

        List<List<RdfNode>> rows = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { <http://ex/book/isbn-2> ex:label ?o }");
        assertRows(rows, row("\"SICP\"@en"));
    }


    @Test
    @DisplayName("rr:language produces a language-tagged literal")
    void languageTaggedLiteral() throws Exception
    {
        RdfNode node = objectFor("c_varchar", "; rr:language \"en\"");

        LanguageTaggedLiteral lit = assertInstanceOf(LanguageTaggedLiteral.class, node);
        assertEquals("en", lit.getLanguage());
        assertEquals("hello", lit.getValue());
    }


    @Test
    @DisplayName("rr:object literal shortcut yields a constant string literal")
    void constantLiteralShortcut() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:format; rr:object "hardcover" ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/book/isbn-1> ex:format ?o }");

        assertRows(r, row("\"hardcover\"^^<" + XSD + "string>"));
    }


    @Test
    @DisplayName("rr:objectMap rr:constant literal yields a constant string literal")
    void constantLiteralObjectMap() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:format; rr:objectMap [ rr:constant "paperback" ] ].
                """;

        List<List<RdfNode>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/book/isbn-2> ex:format ?o }");

        assertRows(r, row("\"paperback\"^^<" + XSD + "string>"));
    }


    @Test
    @DisplayName("typed and language-tagged constant literals retain their RDF terms")
    void annotatedConstantLiterals() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:number; rr:object "5"^^xsd:integer ];
                      rr:predicateObjectMap [
                          rr:predicate ex:label;
                          rr:objectMap [ rr:constant "book"@en ];
                      ].
                """;

        assertRows(loadAndQuery(ttl, EX + """
                SELECT ?book ?number ?label WHERE {
                    ?book ex:number ?number; ex:label ?label .
                }
                """),
                row("<http://ex/book/isbn-1>", "\"5\"^^<" + XSD + "integer>", "\"book\"@en"),
                row("<http://ex/book/isbn-2>", "\"5\"^^<" + XSD + "integer>", "\"book\"@en"));
    }
}

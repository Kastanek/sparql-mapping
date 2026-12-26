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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.rdf.LangStringLiteral;
import cz.iocb.sparql.engine.rdf.RdfTerm;
import cz.iocb.sparql.engine.rdf.TypedLiteral;
import cz.iocb.sparql.mapping.r2rml.R2RMLSyntaxException;


@DisplayName("Literal object maps")
class ObjectLiteralIT extends AbstractR2RMLIntegrationTest
{
    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";


    private static final String OBJECT_QUERY = EX + "SELECT ?o WHERE { <http://ex/t/1> ex:v ?o }";


    /** A mapping of one column of t.types as an object literal. */
    private static String objectMapping(String column, String extraObjectProps)
    {
        return PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "%s" %s ] ].
                """).formatted(column, extraObjectProps);
    }


    /** Map one column of t.types as an object literal and return the value for row id=1. */
    private static RdfTerm objectFor(String column, String extraObjectProps) throws Exception
    {
        List<List<RdfTerm>> r = loadAndQueryTerms(objectMapping(column, extraObjectProps), OBJECT_QUERY);
        assertEquals(1, r.size(), "exactly one object expected for the id=1 subject");
        return r.get(0).get(0);
    }


    /**
     * Asserts that the mapping of {@link #objectFor} loads, as a data error does not make a mapping invalid, and that
     * generating the object raises the data error of an ill-typed literal of the datatype.
     */
    private static void assertDataError(String column, String extraObjectProps, String datatype) throws Exception
    {
        SparqlDatabaseConfiguration config = load(objectMapping(column, extraObjectProps));

        Exception ex = assertThrows(Exception.class, () -> terms(config, OBJECT_QUERY));
        assertTrue(causeMessages(ex).contains("R2RML data error: ill-typed literal of datatype <" + XSD + datatype + ">"),
                () -> "message: " + causeMessages(ex));
    }


    static List<Arguments> naturalTypes()
    {
        // column, datatype, lexical form (null = not checked)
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
        RdfTerm node = objectFor(column, "");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node,
                () -> column + " should map to a typed literal, got " + node);
        assertEquals(datatypeIri, lit.getType().getValue(), () -> "datatype for " + column);

        if(expectedValue != null)
            assertEquals(expectedValue, lit.getValue(), () -> "lexical value for " + column);
    }


    @Test
    @DisplayName("rr:datatype xsd:integer is preserved on an integer column")
    void datatypeIntegerIsPreserved() throws Exception
    {
        RdfTerm node = objectFor("c_int", "; rr:datatype xsd:integer");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "integer", lit.getType().getValue());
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

        List<List<String>> r = loadAndQuery(ttl, EX + """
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
        RdfTerm node = objectFor("c_numeric", "; rr:datatype xsd:decimal");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "decimal", lit.getType().getValue());
    }


    @Test
    @DisplayName("rr:datatype xsd:integer on a fractional numeric value raises a data error")
    void datatypeIntegerOnFractionalColumnRaisesADataError() throws Exception
    {
        assertDataError("c_numeric", "; rr:datatype xsd:integer", "integer");
    }


    @Test
    @DisplayName("rr:datatype xsd:string keeps a timestamp's natural lexical form")
    void datatypeStringKeepsTheNaturalLexicalForm() throws Exception
    {
        RdfTerm node = objectFor("c_ts", "; rr:datatype xsd:string");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, node);
        assertEquals(XSD + "string", lit.getType().getValue());
        assertEquals("1999-07-08T10:11:12", lit.getValue());
    }


    @Test
    @DisplayName("a datatype override converts an integer column lexically")
    void datatypeOverrideConvertsAnIntegerColumnLexically() throws Exception
    {
        TypedLiteral lit = assertInstanceOf(TypedLiteral.class,
                objectFor("c_int", "; rr:datatype xsd:positiveInteger"));

        assertEquals(XSD + "positiveInteger", lit.getType().getValue());
        assertEquals("42", lit.getValue());
    }


    @Test
    @DisplayName("rr:datatype xsd:decimal on an integer column keeps the natural lexical form")
    void datatypeDecimalOnIntegerColumn() throws Exception
    {
        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, objectFor("c_int", "; rr:datatype xsd:decimal"));

        assertEquals(XSD + "decimal", lit.getType().getValue());
        assertEquals("42", lit.getValue());
    }


    @Test
    @DisplayName("a numeric override on character storage keeps the exact lexical form")
    void datatypeIntegerOnCharacterStorage() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:v;
                          rr:objectMap [ rr:column "c_integer_lex"; rr:datatype xsd:integer ];
                      ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?v WHERE { ?s ex:v ?v }"),
                row("\"01\"^^<" + XSD + "integer>"), row("\"2\"^^<" + XSD + "integer>"));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:v ?v FILTER(?v = 1) }"),
                row("<http://ex/t/1>"));
    }


    @Test
    @DisplayName("a timestamp-to-date override raises a data error")
    void datatypeDateOnTimestampRaisesADataError() throws Exception
    {
        assertDataError("c_ts", "; rr:datatype xsd:date", "date");
    }


    @ParameterizedTest
    @DisplayName("a valid literal that its PostgreSQL type cannot hold raises a data error")
    @CsvSource({
            "dateTime,        2020-01-01T00:00:00.123456, 2020-01-01T00:00:00.1234567",
            "dateTime,        294276-12-31T23:59:59Z,     294277-01-01T00:00:00Z",
            "dateTime,        -4713-11-24T00:00:00Z,      -4713-11-23T00:00:00Z",
            "date,            5874897-12-31,              5874898-01-01",
            "date,            -4713-11-24,                -4713-11-23",
            "dayTimeDuration, PT0.123456S,                PT0.1234567S",
            "dayTimeDuration, P106751991D,                P106751992D"
    })
    void literalOutsideItsPostgresTypeRaisesADataError(String datatype, String last, String beyond) throws Exception
    {
        assertLexicalSpace(datatype, last, beyond);
    }


    @ParameterizedTest
    @DisplayName("an override converts text to a numeric datatype and raises a data error outside its lexical space")
    @CsvSource({
            "byte,               -128,                 128",
            "short,              -32768,               32768",
            "int,                -2147483648,          2147483648",
            "long,               -9223372036854775808, 9223372036854775808",
            "float,              1.50E0,               1.5E",
            "double,             1.50E0,               1.5E",
            "unsignedByte,       255,                  256",
            "unsignedShort,      65535,                65536",
            "unsignedInt,        4294967295,           4294967296",
            "unsignedLong,       18446744073709551615, 18446744073709551616",
            "nonPositiveInteger, 0,                    1",
            "negativeInteger,    -1,                   0",
            "nonNegativeInteger, 0,                    -1"
    })
    void textConvertsToANumericDatatype(String datatype, String valid, String invalid) throws Exception
    {
        assertLexicalSpace(datatype, valid, invalid);
    }


    /** Asserts that text overridden to the datatype keeps the valid form and raises a data error for the invalid one. */
    private static void assertLexicalSpace(String datatype, String valid, String invalid) throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT '%s'::varchar AS v" ]; rr:subject ex:s;
                      rr:predicateObjectMap [ rr:predicate ex:v;
                                              rr:objectMap [ rr:column "v"; rr:datatype xsd:%s ] ].
                """;
        String query = EX + "SELECT ?o WHERE { ex:s ex:v ?o }";

        assertRows(loadAndQuery(ttl.formatted(valid, datatype), query),
                row("\"" + valid + "\"^^<" + XSD + datatype + ">"));

        SparqlDatabaseConfiguration config = load(ttl.formatted(invalid, datatype));
        Exception ex = assertThrows(Exception.class, () -> terms(config, query));
        assertTrue(causeMessages(ex).contains("R2RML data error: ill-typed literal of datatype <" + XSD + datatype + ">"),
                () -> "message: " + causeMessages(ex));
    }


    @Test
    @DisplayName("an ill-typed xsd:hexBinary override raises a data error")
    void datatypeHexBinaryRaisesADataErrorWhenIllTyped() throws Exception
    {
        assertDataError("c_bad_hex", "; rr:datatype xsd:hexBinary", "hexBinary");

        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT id, c_bad_hex FROM t.types WHERE id = 2" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v;
                          rr:objectMap [ rr:column "c_bad_hex"; rr:datatype xsd:hexBinary ] ].
                """;
        assertRows(loadAndQuery(ttl, EX + "SELECT ?v WHERE { ?s ex:v ?v }"),
                row("\"00\"^^<" + XSD + "hexBinary>"));
    }


    @Test
    @DisplayName("xsd:boolean on a non-boolean string raises a data error")
    void datatypeBooleanOnCharacterStorageRaisesADataError() throws Exception
    {
        assertDataError("c_varchar", "; rr:datatype xsd:boolean", "boolean");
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

        List<List<String>> rows = loadAndQuery(ttl,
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

        assertRows(loadAndQuery(ttl, EX + "SELECT ?v WHERE { ?s ex:v ?v }"),
                row("\"042\"^^<" + XSD + "integer>"), row("\"043\"^^<" + XSD + "integer>"));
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

        List<List<String>> rows = loadAndQuery(ttl,
                EX + "SELECT ?o WHERE { <http://ex/book/isbn-2> ex:label ?o }");
        assertRows(rows, row("\"SICP\"@en"));
    }


    @Test
    @DisplayName("rr:language produces a language-tagged literal")
    void languageTaggedLiteral() throws Exception
    {
        RdfTerm node = objectFor("c_varchar", "; rr:language \"en\"");

        LangStringLiteral lit = assertInstanceOf(LangStringLiteral.class, node);
        assertEquals("en", lit.getTag());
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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/book/isbn-1> ex:format ?o }");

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

        List<List<String>> r = loadAndQuery(ttl, EX + "SELECT ?o WHERE { <http://ex/book/isbn-2> ex:format ?o }");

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


    private static String naturalMoreObject(String column) throws Exception
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "t.natural_more" ];
                      rr:subjectMap [ rr:template "http://ex/n/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "%s" ] ].
                """).formatted(column);

        return column(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ?s ex:v ?o }")).get(0);
    }


    @Test
    @DisplayName("a CHAR(n) value keeps its padding")
    void charValueKeepsItsPadding() throws Exception
    {
        assertEquals("\"ab    \"^^<" + XSD + "string>", naturalMoreObject("code"));
    }


    @Test
    @DisplayName("a BPCHAR value without a declared length has no padding to keep")
    void unboundedCharValueIsNotPadded() throws Exception
    {
        assertEquals("\"xy\"^^<" + XSD + "string>", naturalMoreObject("free"));
    }


    @Test
    @DisplayName("character columns of a view without a declared length or a collation map to strings")
    void viewCharacterColumnsWithoutLengthOrCollation() throws Exception
    {
        // coalesce over char(n) gives bpchar without a length; "char" has no collation
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT id, coalesce(code, free) AS code, flag FROM t.natural_more" ];
                      rr:subjectMap [ rr:template "http://ex/n/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:code; rr:objectMap [ rr:column "code" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:flag; rr:objectMap [ rr:column "flag" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?c ?f WHERE { ?s ex:code ?c; ex:flag ?f }"),
                row(literal("ab    "), literal("y")));
    }


    @Test
    @DisplayName("TIME and TIME WITH TIME ZONE values map to xsd:time, the latter in UTC")
    void timeValuesMapToXsdTime() throws Exception
    {
        assertEquals("\"10:11:12.5\"^^<" + XSD + "time>", naturalMoreObject("at"));
        assertEquals("\"08:11:12Z\"^^<" + XSD + "time>", naturalMoreObject("atz"));
    }


    @Test
    @DisplayName("TIME WITH TIME ZONE values map to xsd:time in UTC, also those of offsets xsd:time cannot represent")
    void timeWithTimeZoneValuesMapToUtc() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.time_offsets" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:v; rr:objectMap [ rr:column "at" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?o WHERE { ?s ex:v ?o }"),
                row("<http://ex/t/1>", "\"09:09:09Z\"^^<" + XSD + "time>"),
                row("<http://ex/t/2>", "\"19:11:12Z\"^^<" + XSD + "time>"),
                row("<http://ex/t/3>", "\"12:11:12Z\"^^<" + XSD + "time>"));
    }


    @Test
    @DisplayName("a BYTEA value maps to xsd:hexBinary")
    void binaryValueMapsToHexBinary() throws Exception
    {
        assertEquals("\"0AFF\"^^<" + XSD + "hexBinary>", naturalMoreObject("bin"));
    }


    @Test
    @DisplayName("a REAL value keeps the decimal value it denotes as an xsd:double")
    void realValueKeepsItsValue() throws Exception
    {
        assertEquals("\"9.031E1\"^^<" + XSD + "double>", naturalMoreObject("f4"));
    }


    @Test
    @DisplayName("a constant literal keeps its non-canonical lexical form and its value")
    void constantLiteralKeepsItsLexicalForm() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:rank; rr:object "01"^^xsd:integer ].
                """;

        assertEquals("\"01\"^^<" + XSD + "integer>",
                column(loadAndQuery(ttl, EX + "SELECT DISTINCT ?r WHERE { ?s ex:rank ?r }")).get(0));
        assertEquals(2, loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:rank ?r FILTER(?r = 1 && ?r < 2) }").size());
    }


    @Test
    @DisplayName("a column of a locale collation is mapped and ordered by code points")
    void collatedColumnOrdersByCodePoints() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.collated" ];
                      rr:subjectMap [ rr:template "http://ex/c/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        assertEquals(List.of(literal("B"), literal("a"), literal("c")),
                column(loadAndQuery(ttl, EX + "SELECT ?n WHERE { ?s ex:name ?n } ORDER BY ?n")));
        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s ex:name \"a\" }"), row("<http://ex/c/1>"));
    }


    @Test
    @DisplayName("dates and timestamps before the common era have the negative years of XML Schema 1.1")
    void datesBeforeTheCommonEraHaveNegativeYears() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT * FROM t.far_dates WHERE id = 1" ];
                      rr:subjectMap [ rr:template "http://ex/d/{id}" ];
                      rr:predicateObjectMap
                          [ rr:predicate ex:d; rr:objectMap [ rr:column "d"; rr:datatype xsd:string ] ],
                          [ rr:predicate ex:ts; rr:objectMap [ rr:template "{ts}"; rr:termType rr:Literal ] ],
                          [ rr:predicate ex:tstz; rr:objectMap [ rr:column "tstz"; rr:datatype xsd:string ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?d ?ts ?tstz WHERE { ?s ex:d ?d; ex:ts ?ts; ex:tstz ?tstz }"),
                row(literal("-0043-03-15"), literal("-0043-03-15T10:11:12"), literal("0000-01-01T10:11:12Z")));
    }


    @Test
    @DisplayName("an infinite date has no lexical form and raises a data error")
    void infiniteDateRaisesADataError() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT * FROM t.far_dates WHERE id = 2" ];
                      rr:subjectMap [ rr:template "http://ex/d/{id}" ];
                      rr:predicateObjectMap
                          [ rr:predicate ex:d; rr:objectMap [ rr:column "d"; rr:datatype xsd:string ] ].
                """;
        SparqlDatabaseConfiguration config = load(ttl);

        Exception ex = assertThrows(Exception.class, () -> terms(config, EX + "SELECT ?d WHERE { ?s ex:d ?d }"));
        assertTrue(causeMessages(ex).contains("R2RML data error: an infinite date or timestamp has no lexical form"),
                () -> "message: " + causeMessages(ex));
    }


    @Test
    @DisplayName("a literal template without column references is a constant, also over an empty table")
    void columnFreeLiteralTemplateIsAConstant() throws Exception
    {
        String ttl = PREFIXES + """
                <#Rows> rr:logicalTable [ rr:tableName "t.types" ];
                        rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                        rr:predicateObjectMap [ rr:predicate ex:v;
                            rr:objectMap [ rr:template "5"; rr:termType rr:Literal; rr:datatype xsd:integer ] ].
                <#None> rr:logicalTable [ rr:tableName "t.empty" ];
                        rr:subjectMap [ rr:constant ex:none ];
                        rr:predicateObjectMap [ rr:predicate ex:v;
                            rr:objectMap [ rr:template "x"; rr:termType rr:Literal; rr:datatype xsd:time ] ].
                """;

        assertThrows(R2RMLSyntaxException.class, () -> load(ttl));
        assertRows(loadAndQuery(ttl.substring(0, ttl.indexOf("<#None>")), EX + "SELECT ?s ?v WHERE { ?s ex:v ?v }"),
                row("<http://ex/t/1>", "\"5\"" + INTEGER), row("<http://ex/t/2>", "\"5\"" + INTEGER));
    }


    @Test
    @DisplayName("a view can return different lengths of CHAR padding in one column")
    void charPaddingIsPerValue() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT 'A'::char(2) AS v UNION ALL SELECT 'A'::char(3)" ];
                      rr:subject ex:s;
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column "v" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?o WHERE { ex:s ex:p ?o }"),
                row(literal("A ")), row(literal("A  ")));
    }
}

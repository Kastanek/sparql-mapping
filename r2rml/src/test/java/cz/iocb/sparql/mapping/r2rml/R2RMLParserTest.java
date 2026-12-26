package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import cz.iocb.sparql.mapping.r2rml.model.LogicalTable;
import cz.iocb.sparql.mapping.r2rml.model.ObjectMapSpec;
import cz.iocb.sparql.mapping.r2rml.model.TermSource;
import cz.iocb.sparql.mapping.r2rml.model.TermType;
import cz.iocb.sparql.mapping.r2rml.model.TriplesMap;


class R2RMLParserTest
{
    private static final String PREFIXES = """
            @prefix rr: <http://www.w3.org/ns/r2rml#>.
            @prefix rdf: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>.
            @prefix ex: <http://example.com/ns#>.
            @prefix xsd: <http://www.w3.org/2001/XMLSchema#>.
            """;


    @Test
    void sqlQueryParsesToSqlQueryLogicalTable()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT 1" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        TriplesMap tm = assertParses(ttl).get(0);
        LogicalTable.SqlQuery sq = assertInstanceOf(LogicalTable.SqlQuery.class, tm.logicalTable());
        assertEquals("SELECT 1", sq.query());
        assertEquals(List.of(), sq.sqlVersions());
    }


    @Test
    void sqlVersionOnBaseTableRejected()
    {
        // rr:sqlVersion belongs to R2RML views only
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T"; rr:sqlVersion <http://www.w3.org/ns/r2rml#SQL2008> ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("rr:sqlVersion"), () -> "message: " + ex.getMessage());
    }


    @Test
    void sqlVersionCapturedOnSqlQuery()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT 1";
                                        rr:sqlVersion <http://www.w3.org/ns/r2rml#SQL2008>,
                                                      <http://www.w3.org/ns/r2rml#PostgreSQL> ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        TriplesMap tm = assertParses(ttl).get(0);
        LogicalTable.SqlQuery sq = assertInstanceOf(LogicalTable.SqlQuery.class, tm.logicalTable());
        assertEquals(Set.of("http://www.w3.org/ns/r2rml#SQL2008", "http://www.w3.org/ns/r2rml#PostgreSQL"),
                Set.copyOf(sq.sqlVersions()));
    }


    @Test
    void undefinedSqlVersionRejected()
    {
        // R2RMLTC0003a: undefined SQL version
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT 1"; rr:sqlVersion rr:SQL1979 ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("undefined SQL version identifier"), () -> "message: " + ex.getMessage());
    }


    @Test
    void literalSqlVersionRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT 1"; rr:sqlVersion "SQL2008" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("rr:sqlVersion"), () -> "message: " + ex.getMessage());
    }



    @Test
    void datatypeParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:datatype xsd:integer ];
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals("http://www.w3.org/2001/XMLSchema#integer", t.datatypeIri());
        assertEquals(TermType.LITERAL, t.termType());
        assertEquals("Y", assertInstanceOf(TermSource.Column.class, t.source()).name());
    }


    @Test
    void languageParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:language "en" ];
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals("en", t.language());
        assertEquals(TermType.LITERAL, t.termType());
    }


    @Test
    void graphMapConstantParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [
                          rr:template "http://ex/{X}";
                          rr:graphMap [ rr:constant ex:g ];
                      ].
                """;

        TriplesMap tm = parse(ttl).get(0);
        assertEquals(List.of("http://example.com/ns#g"), iris(tm.subject().graphMaps()));
    }


    @Test
    void graphShortcutParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [
                          rr:template "http://ex/{X}";
                          rr:graph ex:g ;
                      ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y" ];
                          rr:graph ex:gpom ;
                      ].
                """;

        TriplesMap tm = parse(ttl).get(0);
        assertEquals(List.of("http://example.com/ns#g"), iris(tm.subject().graphMaps()));
        assertEquals(List.of("http://example.com/ns#gpom"), iris(tm.predicateObjectMaps().get(0).graphMaps()));
    }


    @Test
    void multiplePredicatesParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:a, ex:b ;
                          rr:objectMap [ rr:column "Y" ];
                      ].
                """;

        var pom = parse(ttl).get(0).predicateObjectMaps().get(0);
        assertEquals(Set.of("http://example.com/ns#a", "http://example.com/ns#b"),
                new HashSet<>(iris(pom.predicateMaps())));
    }


    @Test
    void verboseAndShortcutPredicatesAreCombined() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:shortcut;
                          rr:predicateMap [ rr:constant ex:verbose ];
                          rr:objectMap [ rr:column "Y" ];
                      ].
                """;

        var predicates = iris(parse(ttl).get(0).predicateObjectMaps().get(0).predicateMaps());
        assertEquals(Set.of("http://example.com/ns#shortcut", "http://example.com/ns#verbose"),
                new HashSet<>(predicates));
    }


    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "rr:predicate \"literal\"                      | rr:predicate must be an IRI",
            "rr:predicateMap [ rr:constant \"literal\" ]   | rr:predicateMap rr:constant must be an IRI",
            "rr:predicateMap [ ]                           | rr:predicateMap must specify exactly one of"
    })
    void invalidPredicateMapsAreRejected(String predicate, String message)
    {
        assertRejected(message, predicateObjectMapping(predicate));
    }


    @Test
    void rowDependentPredicateMapsAreParsed() throws R2RMLParseException
    {
        assertEquals(List.of(new TermSource.Template("http://ex/{X}")), parse(predicateObjectMapping(
                "rr:predicateMap [ rr:template \"http://ex/{X}\" ]")).get(0).predicateObjectMaps().get(0)
                .predicateMaps());
        assertEquals(List.of(new TermSource.Column("X")), parse(predicateObjectMapping(
                "rr:predicateMap [ rr:column \"X\"; rr:termType rr:IRI ]")).get(0).predicateObjectMaps().get(0)
                .predicateMaps());
    }


    @ParameterizedTest
    @ValueSource(strings = {
            "rr:predicateMap [ rr:column \"X\"; rr:termType rr:Literal ]",
            "rr:predicateMap [ rr:template \"http://ex/{X}\"; rr:termType rr:BlankNode ]",
            "rr:predicateMap [ rr:column \"X\"; rr:template \"http://ex/{X}\" ]"
    })
    void predicateMapsGeneratingNonIrisAreRejected(String predicate)
    {
        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class,
                () -> parse(predicateObjectMapping(predicate)));
        assertTrue(ex.getMessage().contains("rr:predicateMap"), () -> "message: " + ex.getMessage());
    }


    private static String predicateObjectMapping(String predicate)
    {
        return PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          %s;
                          rr:objectMap [ rr:column "Y" ];
                      ].
                """).formatted(predicate);
    }


    @Test
    void multipleObjectMapsParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p ;
                          rr:objectMap [ rr:column "Y" ] ;
                          rr:objectMap [ rr:column "Z" ] ;
                      ].
                """;

        var pom = parse(ttl).get(0).predicateObjectMaps().get(0);
        assertEquals(2, pom.objects().size());
    }


    @Test
    void multipleGraphsParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}"; rr:graph ex:g1, ex:g2 ].
                """;

        var subject = parse(ttl).get(0).subject();
        assertEquals(Set.of("http://example.com/ns#g1", "http://example.com/ns#g2"),
                new HashSet<>(iris(subject.graphMaps())));
    }


    @Test
    void explicitDefaultGraphIsTheDefaultGraph() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [
                          rr:template "http://ex/{X}";
                          rr:graph rr:defaultGraph, ex:g;
                      ].
                """;

        List<String> graphs = iris(parse(ttl).get(0).subject().graphMaps());
        assertEquals(2, graphs.size());
        assertTrue(graphs.contains(null));
        assertTrue(graphs.contains("http://example.com/ns#g"));
    }


    @Test
    void inverseExpressionIsAcceptedAndIgnored() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [
                          rr:column "X";
                          rr:inverseExpression "{X} = value";
                      ].
                """;

        TriplesMap tm = parse(ttl).get(0);
        assertEquals("X", assertInstanceOf(TermSource.Column.class, tm.subject().source()).name());
    }


    @ParameterizedTest
    @ValueSource(strings = {
            "rr:subjectMap [ rr:constant ex:s; rr:inverseExpression \"{X} = value\" ]",
            "rr:subjectMap [ rr:column \"X\"; rr:inverseExpression ex:notALiteral ]",
            "rr:subjectMap [ rr:column \"X\"; rr:inverseExpression \"  \" ]"
    })
    void malformedInverseExpressionsAreRejected(String subjectMap)
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      %s.
                """).formatted(subjectMap);

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("inverseExpression"), () -> "message: " + ex.getMessage());
    }


    @Test
    void blankNodeTermTypeParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:column "X"; rr:termType rr:BlankNode ].
                """;

        TriplesMap tm = parse(ttl).get(0);
        assertEquals(TermType.BLANK_NODE, tm.subject().termType());
        assertEquals("X", assertInstanceOf(TermSource.Column.class, tm.subject().source()).name());
    }


    @Test
    void columnSubjectMapParsed() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:column "X" ].
                """;

        TriplesMap tm = parse(ttl).get(0);
        assertEquals("X", assertInstanceOf(TermSource.Column.class, tm.subject().source()).name());
        assertEquals(TermType.IRI, tm.subject().termType());
    }


    @ParameterizedTest
    @ValueSource(strings = {
            "rr:template \"http://ex/g/{X}\"",
            "rr:column \"G\""
    })
    void rowDependentGraphMapIsParsed(String graphTermMap) throws R2RMLParseException
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [
                          rr:template "http://ex/{X}";
                          rr:graphMap [ %s ];
                      ].
                """).formatted(graphTermMap);

        TermSource graph = parse(ttl).get(0).subject().graphMaps().get(0);
        assertTrue(graph instanceof TermSource.Template || graph instanceof TermSource.Column, graph::toString);
    }


    @Test
    void graphMapGeneratingLiteralsIsRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [
                          rr:template "http://ex/{X}";
                          rr:graphMap [ rr:column "G"; rr:termType rr:Literal ];
                      ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("rr:graphMap"), () -> "message: " + ex.getMessage());
    }


    @ParameterizedTest
    @ValueSource(strings = { "en", "en-US", "zh-Hant-TW", "sgn-BE-FR", "x-private", "i-klingon", "de-CH-1996",
            "qaa-Qaaa-QM", "en-US-u-ca-gregory", "zh-cmn-Hans" })
    void validLanguageTagsAreAccepted(String tag)
    {
        assertTrue(LanguageTags.valid(tag), tag);
    }


    @ParameterizedTest
    @ValueSource(strings = { "english", "spanish", "abcd", "en_US", "", "en-", "zz", "en-Abcd",
            "de-1901-1901", "en-u-ca-u-nu" })
    void invalidLanguageTagsAreRejected(String tag)
    {
        // R2RMLTC0015b: well-formed, but not a registrable primary subtag
        assertTrue(!LanguageTags.valid(tag), tag);
    }


    @Test
    void datatypeAndLanguageMutuallyExclusive()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:datatype xsd:integer; rr:language "en" ];
                      ].
                """;

        assertRejected("mutually exclusive", ttl);
    }


    @Test
    void objectMapMultipleSourcesRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:template "http://ex/{Z}" ];
                      ].
                """;

        assertRejected("must specify exactly one of", ttl);
    }


    @Test
    void objectShortcutYieldsConstantIri() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:object ex:Foo;
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals(TermType.IRI, t.termType());
        assertEquals("http://example.com/ns#Foo",
                assertInstanceOf(TermSource.ConstantIri.class, t.source()).iri());
    }


    @Test
    void objectShortcutLiteralYieldsConstantLiteral() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:object "hardcover";
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals(TermType.LITERAL, t.termType());
        assertEquals("hardcover",
                assertInstanceOf(TermSource.ConstantLiteral.class, t.source()).lexicalForm());
    }


    @Test
    void subjectShortcutYieldsConstantIri() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subject ex:Foo .
                """;

        TriplesMap tm = parse(ttl).get(0);
        assertEquals(TermType.IRI, tm.subject().termType());
        assertEquals("http://example.com/ns#Foo",
                assertInstanceOf(TermSource.ConstantIri.class, tm.subject().source()).iri());
    }


    @Test
    void termTypeDoesNotChangeConstantIri() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:constant ex:Subject; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:constant ex:Object; rr:termType rr:BlankNode ];
                      ].
                """;

        TriplesMap tm = parse(ttl).get(0);
        ObjectMapSpec.TermObject object = (ObjectMapSpec.TermObject) tm.predicateObjectMaps().get(0).objects().get(0);
        assertEquals(TermType.IRI, tm.subject().termType());
        assertEquals(TermType.IRI, object.termType());
    }


    @Test
    void termTypeDoesNotChangeConstantLiteral() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:constant "literal"; rr:termType rr:IRI ];
                      ].
                """;

        ObjectMapSpec.TermObject object = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0)
                .objects().get(0);
        assertEquals(TermType.LITERAL, object.termType());
        assertEquals("literal",
                assertInstanceOf(TermSource.ConstantLiteral.class, object.source()).lexicalForm());
    }


    @Test
    void termTypeIriOnObjectColumn() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:termType rr:IRI ];
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals(TermType.IRI, t.termType());
        assertEquals("Y", assertInstanceOf(TermSource.Column.class, t.source()).name());
    }


    @Test
    void malformedTurtleRaisesSyntaxException()
    {
        String ttl = "@prefix rr <broken>"; // no colon

        assertRejected("invalid R2RML Turtle", ttl);
    }


    @Test
    void logicalTableMissingTableNameAndSqlQueryRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("rr:tableName"), () -> "message: " + ex.getMessage());
    }


    @Test
    void logicalTableWithBothTableNameAndSqlQueryRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T"; rr:sqlQuery "SELECT 1" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("both"), () -> "message: " + ex.getMessage());
    }


    @Test
    void duplicateTemplateRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}"; rr:template "http://ex/{Y}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("must not be repeated"), () -> "message: " + ex.getMessage());
    }


    @Test
    void duplicateSubjectMapRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:subjectMap [ rr:template "http://ex/{Y}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("must not be repeated"), () -> "message: " + ex.getMessage());
    }


    @Test
    void duplicateDatatypeRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:datatype xsd:integer, xsd:string ];
                      ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("must not be repeated"), () -> "message: " + ex.getMessage());
    }


    @Test
    void subjectMapAndSubjectShortcutRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:subject ex:Foo .
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("shortcut"), () -> "message: " + ex.getMessage());
    }


    @Test
    void multipleParentTriplesMapRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:parentTriplesMap <#A>, <#B> ];
                      ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("must not be repeated"), () -> "message: " + ex.getMessage());
    }


    @Test
    void predicateObjectMapLiteralRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap "oops" .
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("resource"), () -> "message: " + ex.getMessage());
    }


    @Test
    void multipleSqlVersionAccepted()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [
                          rr:sqlQuery "SELECT 1";
                          rr:sqlVersion <http://www.w3.org/ns/r2rml#SQL2008>,
                                        <http://www.w3.org/ns/r2rml#PostgreSQL> ;
                      ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        TriplesMap tm = assertParses(ttl).get(0);
        assertInstanceOf(LogicalTable.SqlQuery.class, tm.logicalTable());
    }


    @Test
    void templateObjectWithDatatypeDefaultsToLiteral() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:template "http://ex/{Y}"; rr:datatype xsd:integer ];
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals(TermType.LITERAL, t.termType());
        assertEquals("http://ex/{Y}", assertInstanceOf(TermSource.Template.class, t.source()).value());
        assertEquals("http://www.w3.org/2001/XMLSchema#integer", t.datatypeIri());
    }


    @Test
    void templateObjectWithLanguageDefaultsToLiteral() throws R2RMLParseException
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:template "http://ex/{Y}"; rr:language "en" ];
                      ].
                """;

        ObjectMapSpec.TermObject t = (ObjectMapSpec.TermObject) parse(ttl).get(0).predicateObjectMaps().get(0).objects().get(0);
        assertEquals(TermType.LITERAL, t.termType());
        assertEquals("en", t.language());
    }


    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "rr:constant \"01\"; rr:datatype xsd:integer | rr:datatype is not allowed on rr:constant",
            "rr:constant \"5\"^^xsd:integer; rr:datatype xsd:integer | rr:datatype is not allowed on rr:constant",
            "rr:constant \"5\"^^xsd:integer; rr:datatype xsd:decimal | rr:datatype is not allowed on rr:constant",
            "rr:constant \"value\"@en; rr:datatype xsd:string       | rr:datatype is not allowed on rr:constant",
            "rr:constant \"5\"^^xsd:integer; rr:language \"en\"      | rr:language is not allowed on rr:constant",
            "rr:constant \"value\"@en; rr:language \"fr\"             | rr:language is not allowed on rr:constant"
    })
    void annotationsOnConstantLiteralsAreRejected(String objectMap, String message)
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ %s ];
                      ].
                """).formatted(objectMap);

        assertRejected(message, ttl);
    }


    @ParameterizedTest
    @CsvSource(delimiter = '|', emptyValue = "", value = {
            "''                                                       | rr:subjectMap / rr:subject missing",
            "; rr:subjectMap [ rr:constant \"literal\" ]              | rr:subjectMap rr:constant must be an IRI",
            "; rr:subjectMap [ rr:column \"X\"; rr:termType rr:Literal ] | must be rr:IRI or rr:BlankNode",
            "; rr:subjectMap [ rr:class ex:Class ]                    | rr:subjectMap must specify exactly one of",
            "; rr:subjectMap [ rr:template \"http://ex/{X}\"; rr:column \"X\" ] | must specify exactly one of",
            "; rr:subjectMap [ rr:column \"X\"; rr:datatype xsd:integer ] | rr:datatype is not allowed",
            "; rr:subjectMap [ rr:column \"X\"; rr:class \"Class\" ]    | rr:class must be an IRI"
    })
    void malformedSubjectMapsAreRejected(String subjectMap, String message)
    {
        assertRejected(message, PREFIXES + "<#TM> rr:logicalTable [ rr:tableName \"T\" ]" + subjectMap + ".");
    }


    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "rr:object ex:Object | requires rr:predicate or rr:predicateMap",
            "rr:predicate ex:p   | missing rr:objectMap / rr:object",
            "rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#Parent>; rr:column \"Y\" ] | cannot combine with",
            "rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#Parent>; rr:joinCondition [ rr:parent \"id\" ] ]"
                    + " | rr:child missing",
            "rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#Parent>; rr:joinCondition [ rr:child \"id\" ] ]"
                    + " | rr:parent missing",
            "rr:predicate ex:p; rr:objectMap [ rr:column \"Y\"; rr:termType ex:Unknown ] | unknown rr:termType",
            "rr:predicate ex:p; rr:objectMap [ rr:template \"http://ex/{Y}\"; rr:termType rr:IRI; rr:language \"en\" ]"
                    + " | rr:language requires rr:termType rr:Literal"
    })
    void malformedPredicateObjectMapsAreRejected(String predicateObjectMap, String message)
    {
        assertRejected(message, PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [ %s ].
                """).formatted(predicateObjectMap));
    }


    @Test
    void graphOnObjectMapIsReportedAsMalformed()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "Y"; rr:graph ex:g ];
                      ].
                """;

        assertRejected("is not allowed on an object map", ttl);
    }


    @Test
    void dynamicGraphMapOnObjectMapIsReportedAsMalformed()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [
                              rr:column "Y";
                              rr:graphMap [ rr:template "http://ex/graph/{G}" ];
                          ];
                      ].
                """;

        assertRejected("is not allowed on an object map", ttl);
    }


    @Test
    void rdfTypeTriplesMapHasNoEffect()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ].

                <#AnnotationOnly> rdf:type rr:TriplesMap.
                """;

        assertEquals(1, assertParses(ttl).size());
    }


    @Test
    void literalLogicalTableIsRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable "T";
                      rr:subjectMap [ rr:template "http://ex/{X}" ].
                """;

        assertRejected("rr:logicalTable must reference a resource", ttl);
    }


    @Test
    void happyPathExample1Shape()
    {
        String ttl = PREFIXES + """
                <#TriplesMap1>
                    rr:logicalTable [ rr:tableName "example1.EMP" ];
                    rr:subjectMap [
                        rr:template "http://data.example.com/employee/{EMPNO}";
                        rr:class ex:Employee;
                    ];
                    rr:predicateObjectMap [
                        rr:predicate ex:name;
                        rr:objectMap [ rr:column "ENAME" ];
                    ];
                    rr:predicateObjectMap [
                        rr:predicate ex:department;
                        rr:objectMap [
                            rr:parentTriplesMap <#TriplesMap2>;
                            rr:joinCondition [ rr:child "DEPTNO"; rr:parent "DEPTNO" ];
                        ];
                    ].

                <#TriplesMap2>
                    rr:logicalTable [ rr:tableName "example1.DEPT" ];
                    rr:subjectMap [
                        rr:template "http://data.example.com/department/{DEPTNO}";
                        rr:class ex:Department;
                    ];
                    rr:predicateObjectMap [
                        rr:predicate ex:name;
                        rr:objectMap [ rr:column "DNAME" ];
                    ];
                    rr:predicateObjectMap [
                        rr:predicate ex:location;
                        rr:objectMap [ rr:column "LOC" ];
                    ].
                """;

        List<TriplesMap> tms = assertParses(ttl);
        assertEquals(2, tms.size(), "two TriplesMaps expected");

        TriplesMap tm1 = tms.stream().filter(t -> "example1.EMP".equals(baseTableName(t))).findFirst().orElseThrow();
        TriplesMap tm2 = tms.stream().filter(t -> "example1.DEPT".equals(baseTableName(t))).findFirst().orElseThrow();

        assertEquals("http://data.example.com/employee/{EMPNO}",
                assertInstanceOf(TermSource.Template.class, tm1.subject().source()).value());
        assertEquals(List.of("http://example.com/ns#Employee"), tm1.subject().classes());

        Set<String> tm1Preds = new HashSet<>();
        for(var pom : tm1.predicateObjectMaps())
            tm1Preds.addAll(iris(pom.predicateMaps()));
        assertEquals(Set.of("http://example.com/ns#name", "http://example.com/ns#department"), tm1Preds);

        var deptPom = tm1.predicateObjectMaps().stream()
                .filter(p -> iris(p.predicateMaps()).contains("http://example.com/ns#department"))
                .findFirst().orElseThrow();
        ObjectMapSpec.RefObject ref = assertInstanceOf(ObjectMapSpec.RefObject.class, deptPom.objects().get(0));
        assertEquals(tm2.id(), ref.parentTriplesMapId());
        assertEquals(1, ref.joins().size());
        assertEquals("DEPTNO", ref.joins().get(0).childColumn());
        assertEquals("DEPTNO", ref.joins().get(0).parentColumn());

        assertEquals(2, tm2.predicateObjectMaps().size());
    }


    @ParameterizedTest
    @ValueSource(strings = { "rr:tableName \"\"", "rr:tableName \"  \"", "rr:sqlQuery \"\"", "rr:sqlQuery \"  \"" })
    void emptyLogicalTableRejected(String logicalTable)
    {
        String ttl = PREFIXES + "<#TM> rr:logicalTable [ " + logicalTable + " ]; rr:subjectMap [ rr:template "
                + "\"http://ex/{X}\" ].";

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("must not be empty"), ex::getMessage);
    }


    @Test
    void constantLiteralWithAnUnregisteredLanguageTagIsRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:object "value"@english ].
                """;

        assertRejected("rr:constant has the invalid language tag \"english\"", ttl);
    }


    @ParameterizedTest
    @ValueSource(strings = { "langString", "dirLangString" })
    void constantLiteralOfALanguageStringNeedsALanguageTag(String datatype)
    {
        assertRejected("rr:constant has the datatype <http://www.w3.org/1999/02/22-rdf-syntax-ns#" + datatype
                + "> but no language tag", PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p;
                          rr:object "value"^^<http://www.w3.org/1999/02/22-rdf-syntax-ns#%s> ].
                """.formatted(datatype));
    }


    @Test
    void errorInAShortcutNamesThePropertyAndItsOwner()
    {
        // rr:object instead of rr:objectMap
        String object = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ]; rr:subject ex:s;
                      rr:predicateObjectMap <#POM>.
                <#POM> rr:predicate ex:p; rr:object [ rr:column "X" ].
                """;
        String subject = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ]; rr:subject [ rr:template "http://ex/{X}" ].
                """;

        assertRejected("rr:object of " + R2RMLLoader.DEFAULT_BASE_IRI + "#POM", object);
        assertRejected("rr:subject of " + R2RMLLoader.DEFAULT_BASE_IRI + "#TM", subject);
    }


    @ParameterizedTest
    @ValueSource(strings = { "ltr", "rtl" })
    void constantLiteralWithABaseDirectionIsUnsupported(String direction)
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:object "value"@he--%s ].
                """.formatted(direction);

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains("base direction \"" + direction + "\""), ex::getMessage);
    }


    @ParameterizedTest
    @ValueSource(strings = { "rr:datatype xsd:string", "rr:language \"en\"" })
    void literalAnnotationsOnAReferencingObjectMapAreRejected(String annotation)
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subjectMap [ rr:template "http://ex/{X}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#TM>; %s ] ].
                """).formatted(annotation);

        assertRejected("is not allowed on a referencing object map", ttl);
    }


    @Test
    void documentGivesTheSameTriplesMapsOnEveryParse() throws Exception
    {
        StringBuilder ttl = new StringBuilder(PREFIXES);
        for(int index = 0; index < 20; index++)
            ttl.append("""
                    [] rr:logicalTable [ rr:tableName "T%d" ];
                       rr:subjectMap [ rr:template "http://ex/{X}"; rr:class ex:A, ex:B, ex:C; rr:graph ex:g, ex:h ];
                       rr:predicateObjectMap
                           [ rr:predicate ex:p, ex:q, ex:r; rr:predicateMap [ rr:column "P" ], [ rr:column "Q" ];
                             rr:object ex:o, "o", 1; rr:objectMap [ rr:column "Y" ], [ rr:template "{Z}" ] ],
                           [ rr:predicate ex:s; rr:graphMap [ rr:column "G" ], [ rr:column "H" ];
                             rr:objectMap [ rr:parentTriplesMap <#P>;
                                 rr:joinCondition [ rr:child "A"; rr:parent "B" ],
                                                  [ rr:child "C"; rr:parent "D" ] ] ].
                    """.formatted(index));

        List<TriplesMap> first = parse(ttl.toString());
        assertEquals(20, first.size());

        for(int run = 0; run < 5; run++)
            assertEquals(first, parse(ttl.toString()));
    }


    @ParameterizedTest
    @ValueSource(strings = {
            "rr:subject <http://ex/{X}>",
            "rr:subjectMap [ rr:constant <http://ex/{X}> ]",
            "rr:subjectMap [ rr:template \"http://ex/{X}\"; rr:class <http://ex/{X}> ]",
            "rr:subjectMap [ rr:template \"http://ex/{X}\"; rr:graph <http://ex/{X}> ]",
            "rr:subject ex:s; rr:predicateObjectMap [ rr:predicate <http://ex/{X}>; rr:object ex:o ]",
            "rr:subject ex:s; rr:predicateObjectMap [ rr:predicate ex:p; rr:object <http://ex/{X}> ]",
            "rr:subject ex:s; rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:o; rr:graph <http://ex/{X}> ]",
            "rr:subject ex:s; rr:predicateObjectMap [ rr:predicate ex:p; rr:object \"v\"^^<http://ex/{X}> ]",
            "rr:subject ex:s; rr:predicateObjectMap [ rr:predicate ex:p; "
                    + "rr:objectMap [ rr:column \"X\"; rr:datatype <http://ex/{X}> ] ]",
            "rr:subject ex:s; rr:predicateObjectMap [ rr:predicate ex:p; "
                    + "rr:objectMap [ rr:template \"{X}\"; rr:datatype <http://ex/{X}> ] ]"
    })
    void constantIriThatIsNotValidIsRejected(String maps)
    {
        assertRejected("is not a valid IRI: <http://ex/{X}>",
                PREFIXES + "<#TM> rr:logicalTable [ rr:tableName \"T\" ]; " + maps + ".");
    }


    @ParameterizedTest
    @ValueSource(strings = { "urn:uuid:0", "http://user@ex.com/x", "http://ex.com/kořen#f" })
    void constantIriIsCheckedWithoutTheRulesOfItsScheme(String iri) throws Exception
    {
        TriplesMap tm = parse(PREFIXES + "<#TM> rr:logicalTable [ rr:tableName \"T\" ]; rr:subject <" + iri + ">.")
                .getFirst();

        assertEquals(new TermSource.ConstantIri(iri), tm.subject().source());
    }


    @Test
    void shortcutsLeaveTheMappingGraphUnchanged() throws Exception
    {
        Model model = ModelFactory.createDefaultModel();
        try(InputStream in = new ByteArrayInputStream((PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "T" ];
                      rr:subject ex:s;
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:object ex:o ].
                """).getBytes(StandardCharsets.UTF_8)))
        {
            RDFDataMgr.read(model, in, R2RMLLoader.DEFAULT_BASE_IRI, Lang.TURTLE);
        }

        long size = model.size();
        new R2RMLParser().parse(model);
        assertEquals(size, model.size());
    }


    /** Asserts that the mapping is rejected as malformed by the rule whose message contains {@code message}. */
    private static void assertRejected(String message, String ttl)
    {
        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> parse(ttl));
        assertTrue(ex.getMessage().contains(message), () -> "expected \"" + message + "\" in: " + ex.getMessage());
    }


    private static String baseTableName(TriplesMap tm)
    {
        return ((LogicalTable.BaseTableName) tm.logicalTable()).tableName();
    }


    private static List<TriplesMap> parse(String ttl) throws R2RMLParseException
    {
        try(InputStream in = new ByteArrayInputStream(ttl.getBytes(StandardCharsets.UTF_8)))
        {
            return new R2RMLParser().parse(in, R2RMLLoader.DEFAULT_BASE_IRI);
        }
        catch(java.io.IOException e)
        {
            throw new AssertionError(e);
        }
    }


    /**
     * Projects predicate or graph maps to strings: the IRI of a constant ({@code null} for {@code rr:defaultGraph}),
     * {@code template:...} or {@code column:...} otherwise.
     */
    private static List<String> iris(List<TermSource> maps)
    {
        List<String> iris = new ArrayList<>();
        for(TermSource map : maps)
            iris.add(switch(map)
            {
                case TermSource.ConstantIri constant ->
                    constant.iri().equals("http://www.w3.org/ns/r2rml#defaultGraph") ? null : constant.iri();
                case TermSource.Template template -> "template:" + template.value();
                case TermSource.Column column -> "column:" + column.name();
                case TermSource.ConstantLiteral literal -> "literal:" + literal.lexicalForm();
            });
        return iris;
    }


    private static List<TriplesMap> assertParses(String ttl)
    {
        try
        {
            return parse(ttl);
        }
        catch(R2RMLParseException e)
        {
            throw new AssertionError("expected parse to succeed but got " + e, e);
        }
    }
}

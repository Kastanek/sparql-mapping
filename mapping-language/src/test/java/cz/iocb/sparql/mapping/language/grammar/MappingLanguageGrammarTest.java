package cz.iocb.sparql.mapping.language.grammar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;



/**
 * Keeps the grammar and the design examples in step: every {@code design/examples/*.map} must parse, every
 * {@code design/examples/invalid/*.map} must fail first where its {@code # Error at: line:column} line says, so a
 * typo elsewhere in it cannot hide a construct the grammar has come to accept. Every
 * {@code design/examples/rejected/*.map} must parse and state the diagnostic the loader is to give in an
 * {@code # Expected:} line: it breaks a rule the grammar cannot check. The design view's playground runs the same
 * grammar, generated for JavaScript.
 */
class MappingLanguageGrammarTest
{
    private static final Path EXAMPLES = Path.of("design", "examples");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[^{}]*\\}");
    private static final String ERROR_AT = "# Error at: ";


    static Stream<Path> validExamples() throws IOException
    {
        return mapFiles(EXAMPLES);
    }


    static Stream<Path> invalidExamples() throws IOException
    {
        return mapFiles(EXAMPLES.resolve("invalid"));
    }


    static Stream<Path> rejectedExamples() throws IOException
    {
        return mapFiles(EXAMPLES.resolve("rejected"));
    }


    @ParameterizedTest(name = "{0}")
    @MethodSource("validExamples")
    void exampleParses(Path file) throws IOException
    {
        assertEquals(List.of(), syntaxErrors(Files.readString(file)), file + " must match the grammar");
    }


    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidExamples")
    void rejectedExampleFails(Path file) throws IOException
    {
        String text = Files.readString(file);
        String position = text.lines().filter(l -> l.startsWith(ERROR_AT)).map(l -> l.substring(ERROR_AT.length()))
                .findFirst().orElse(null);
        assertNotNull(position, file + " must state where it fails in an '" + ERROR_AT + "line:column' line");

        List<String> errors = syntaxErrors(text);
        assertFalse(errors.isEmpty(), file + " must not match the grammar");
        assertTrue(errors.get(0).startsWith(position.strip() + " "),
                file + " must fail at " + position.strip() + ", not at " + errors.get(0));
    }


    @ParameterizedTest(name = "{0}")
    @MethodSource("rejectedExamples")
    void rejectedByLoaderParses(Path file) throws IOException
    {
        String text = Files.readString(file);
        assertEquals(List.of(), syntaxErrors(text), file + " must match the grammar");
        assertTrue(text.lines().anyMatch(l -> l.startsWith("# Expected: ")), file + " must state the diagnostic");
    }


    @Test
    void examplesExist() throws IOException
    {
        assertFalse(validExamples().toList().isEmpty(), "no valid examples in " + EXAMPLES);
        assertFalse(invalidExamples().toList().isEmpty(), "no invalid examples in " + EXAMPLES.resolve("invalid"));
        assertFalse(rejectedExamples().toList().isEmpty(), "no rejected examples in " + EXAMPLES.resolve("rejected"));
    }


    @Test
    void keywordsAreCaseInsensitiveAndMayNameColumns()
    {
        String text = """
                prefix ex: <http://example.org/>
                Mapping Target ex:a(source) ex:p ex:b(class, "First Name") . Source hr.people
                """;

        assertEquals(List.of(), syntaxErrors(text));
    }


    @Test
    void verbAMayNameColumnsParametersAndAliases()
    {
        String text = """
                PREFIX ex: <http://example.org/>
                IRI CLASS ex:c(a int4) ex:c/{a->t(a,b)}
                MAPPING TARGET ex:c(a.a) a ex:C . SOURCE t a JOIN u b ON a.x = b.y WHERE a.active = true
                """;

        assertEquals(List.of(), syntaxErrors(text));
    }


    @Test
    void sqlConstantsAndQuotedNamesFollowSql()
    {
        MappingLanguageParser.SourceContext source = source("""
                "First""Name" WHERE active = TRUE AND done = False AND name = 'O''Brien' AND kind = 'App\\Models' \
                AND ratio = 1.5e0
                """);

        assertEquals("\"First\"\"Name\"", source.tableRef().sqlName().getText());
        assertNull(source.tableRef().alias());
        List<String> constants = source.condition().conjunction(0).predicate().stream()
                .map(p -> p.operand(1).sqlConstant().getText()).toList();
        assertEquals(List.of("TRUE", "False", "'O''Brien'", "'App\\Models'", "1.5e0"), constants);
    }


    @Test
    void graphWithoutSpacesIsNoTemplate()
    {
        for(String graph : List.of("ex:g{<a><b><c>}", "ex:g{ex:p(id)ex:q(id)ex:r(id)}", "ex:g{_:b<p>1}"))
        {
            MappingLanguageParser.BlockContext block = parse("GRAPH " + graph, MappingLanguageParser::block);

            assertEquals("ex:g", block.node().getText());
            assertEquals(1, block.wrappedGraph().triplesBlock().triples().size());
        }
    }


    @Test
    void lookupTakesQuotedNamesAndAParameterDoesNot()
    {
        String text = """
                PREFIX ex: <http://example.org/>
                IRI CLASS ex:c(id int4) ex:c/%s
                IRI CLASS ex:d(id int4) <http://example.org/d/%s>
                """;

        String lookup = "{id->geo.\"Countries\"(\"Id\",qid)}";
        assertEquals(List.of(), syntaxErrors(text.formatted(lookup, lookup)));
        assertEquals(2, syntaxErrors(text.formatted("{\"Id\"}", "{\"Id\"}")).size());
    }


    @Test
    void sqlTokensLeaveTrigStringsAlone()
    {
        String text = "PREFIX ex: <http://example.org/>\n"
                + "MAPPING TARGET ex:a ex:p \"\", '', \"a\\\"b\", \"\"\"x \"y\" z\"\"\", '''it''s''' .";

        assertEquals(List.of(), syntaxErrors(text));
    }


    @Test
    void escapedQuoteAtTheEndOfATrigStringEndsNoSqlToken()
    {
        MappingLanguageParser.ObjectListContext objects = parse("""
                "5\\"" , "6\\"" , 'it\\'' , 'b' , "x\\""@en , "y"
                """, MappingLanguageParser::objectList);

        assertEquals(List.of("\"5\\\"\"", "\"6\\\"\"", "'it\\''", "'b'", "\"x\\\"\"@en", "\"y\""),
                objects.object().stream().map(ParserRuleContext::getText).toList());
    }


    @Test
    void annotationBelongsToItsReifier()
    {
        MappingLanguageParser.ObjectListContext objects = parse("ex:o ~ _:r(id) {| ex:q 1 |} , ex:o2",
                MappingLanguageParser::objectList);

        assertEquals(2, objects.object().size());
        assertEquals("_:r(id)", objects.annotation(0).reifier(0).node().getText());
        assertEquals("ex:q1", objects.annotation(0).annotationBlock(0).predicateObjectList().getText());
        assertEquals(0, objects.annotation(1).reifier().size());
    }


    @Test
    void selectorsBelongToTheClass()
    {
        MappingLanguageParser.ObjectListContext objects = parse(
                "xsd:date@-05:30(d) , rdf:dirLangString@ar--rtl(v) , rdfs:Resource@iri(u)",
                MappingLanguageParser::objectList);

        assertEquals(List.of("@-05:30", "@ar--rtl", "@iri"), objects.object().stream()
                .map(o -> o.node().mappedTerm().selector().getText()).toList());
    }


    @Test
    void joinKeepsItsPairsAndAliases()
    {
        MappingLanguageParser.JoinSourceContext join = source("a x JOIN b AS y ON x.i = y.i AND x.j = y.j JOIN c ON y.k = c.k")
                .joinSource();

        assertEquals(List.of("ax", "bASy", "c"), join.tableRef().stream().map(ParserRuleContext::getText).toList());
        assertEquals(List.of("x.i=y.i", "x.j=y.j", "y.k=c.k"),
                join.joinPair().stream().map(ParserRuleContext::getText).toList());
    }


    @Test
    void sqlJoinWordsAreNoAliasesButMayNameColumns()
    {
        for(String word : List.of("LEFT", "right", "FULL", "inner", "OUTER", "cross", "NATURAL"))
        {
            String mapping = "PREFIX ex: <http://example.org/>\nMAPPING TARGET ex:p(id) a ex:P .\n";

            assertTrue(syntaxErrors(mapping + "SOURCE hr.people " + word + " JOIN hr.depts d ON people.dept = d.code")
                    .get(0).startsWith("3:17 "), word + " must not be taken for an alias");
            assertFalse(syntaxErrors(mapping + "SOURCE hr.people AS " + word).isEmpty(), "AS " + word);
            assertEquals(List.of(), syntaxErrors(mapping + "SOURCE hr.people WHERE " + word + " = 1"));
        }
    }


    @Test
    void largeGraphDoesNotOverflowTheStack()
    {
        StringBuilder text = new StringBuilder("PREFIX ex: <http://example.org/>\nMAPPING TARGET GRAPH ex:g {\n");

        for(int i = 0; i < 50_000; i++)
            text.append("ex:s ex:p ex:o .\n");

        assertEquals(List.of(), syntaxErrors(text.append("}").toString()));
    }


    private static MappingLanguageParser.SourceContext source(String text)
    {
        return parse(text, MappingLanguageParser::source);
    }


    /**
     * Parses the whole text with one rule, without a syntax error.
     */
    private static <T> T parse(String text, Function<MappingLanguageParser, T> rule)
    {
        List<String> errors = new ArrayList<>();
        MappingLanguageParser parser = parser(tokens(text, errors), errors);
        T tree = rule.apply(parser);
        assertEquals(List.of(), errors);
        assertEquals(Token.EOF, parser.getCurrentToken().getType());
        return tree;
    }


    /**
     * Syntax errors of a document, including those of the placeholders inside template tokens, which are parsed on
     * their own with the {@code placeholder} rule.
     */
    static List<String> syntaxErrors(String text)
    {
        List<String> errors = new ArrayList<>();
        CommonTokenStream tokens = tokens(text, errors);
        parser(tokens, errors).document();

        for(Token token : tokens.getTokens())
        {
            if(token.getType() != MappingLanguageLexer.IRI_TEMPLATE
                    && token.getType() != MappingLanguageLexer.PNAME_TEMPLATE)
                continue;

            Matcher matcher = PLACEHOLDER.matcher(token.getText());

            while(matcher.find())
            {
                List<String> inner = new ArrayList<>();
                MappingLanguageParser parser = parser(tokens(matcher.group(), inner), inner);
                parser.placeholder();

                if(parser.getCurrentToken().getType() != Token.EOF)
                    inner.add("trailing input after the placeholder");

                inner.forEach(e -> errors.add(token.getLine() + ":" + token.getCharPositionInLine() + " placeholder "
                        + matcher.group() + ": " + e));
            }
        }

        return errors;
    }


    private static CommonTokenStream tokens(String text, List<String> errors)
    {
        MappingLanguageLexer lexer = new MappingLanguageLexer(CharStreams.fromString(text));
        lexer.removeErrorListeners();
        lexer.addErrorListener(collector(errors));
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        tokens.fill();
        return tokens;
    }


    private static MappingLanguageParser parser(CommonTokenStream tokens, List<String> errors)
    {
        MappingLanguageParser parser = new MappingLanguageParser(tokens);
        parser.removeErrorListeners();
        parser.addErrorListener(collector(errors));
        return parser;
    }


    private static BaseErrorListener collector(List<String> errors)
    {
        return new BaseErrorListener()
        {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object symbol, int line, int column, String message,
                    RecognitionException e)
            {
                errors.add(line + ":" + column + " " + message);
            }
        };
    }


    private static Stream<Path> mapFiles(Path directory) throws IOException
    {
        try(Stream<Path> files = Files.list(directory))
        {
            return files.filter(p -> p.toString().endsWith(".map")).sorted().toList().stream();
        }
    }
}

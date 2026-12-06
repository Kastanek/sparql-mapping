package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.jena.datatypes.TypeMapper;
import org.apache.jena.graph.Node;
import org.apache.jena.graph.NodeFactory;
import org.apache.jena.rdf.model.Model;
import org.apache.jena.rdf.model.ModelFactory;
import org.apache.jena.rdf.model.Property;
import org.apache.jena.rdf.model.Resource;
import org.apache.jena.rdf.model.ResourceFactory;
import org.apache.jena.riot.Lang;
import org.apache.jena.riot.RDFDataMgr;
import org.apache.jena.riot.RDFParser;
import org.apache.jena.sparql.core.DatasetGraph;
import org.apache.jena.sparql.core.DatasetGraphFactory;
import org.apache.jena.sparql.core.Quad;
import org.apache.jena.sparql.util.IsoMatcher;
import org.apache.tomcat.jdbc.pool.DataSource;
import org.apache.tomcat.jdbc.pool.PoolProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicTest;
import org.opentest4j.AssertionFailedError;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.rdf.BlankNode;
import cz.iocb.sparql.engine.rdf.Iri;
import cz.iocb.sparql.engine.rdf.LangStringLiteral;
import cz.iocb.sparql.engine.rdf.RdfTerm;
import cz.iocb.sparql.engine.rdf.TypedLiteral;
import cz.iocb.sparql.engine.rdf.Variable;
import cz.iocb.sparql.engine.request.Engine;
import cz.iocb.sparql.engine.request.Request;
import cz.iocb.sparql.engine.request.Result;
import cz.iocb.sparql.mapping.r2rml.R2RMLLoader;
import cz.iocb.sparql.mapping.r2rml.R2RMLParseException;


/**
 * Manifest-driven harness for the official W3C RDB2RDF test-suite snapshot.
 *
 * <p>The unmodified W3C archive is kept in the test resources. This class reads
 * its RDF manifests, creates one isolated PostgreSQL schema per input database,
 * loads each R2RML mapping, materializes the virtual dataset through SPARQL, and
 * compares it with the expected N-Quads dataset modulo blank-node labels.
 *
 * <p>Known unsupported cases are reported as skipped in the regular build. Run
 * with {@code -Dr2rml.w3c.strict=true} to execute them too and expose every
 * unsupported feature as an ordinary test failure.
 */
@DisplayName("Official W3C R2RML test suite")
class W3CR2RMLTestSuiteIT extends AbstractR2RMLIntegrationTest
{
    private static final String ARCHIVE = "/w3c-rdb2rdf/rdb2rdf-ts.zip";
    private static final String EXCLUSIONS = "/w3c-rdb2rdf/known-unsupported.properties";
    private static final String BASE_IRI = "http://example.com/base/";
    private static final String RDB2RDF = "http://purl.org/NET/rdb2rdf-test#";
    private static final String DCTERMS = "http://purl.org/dc/elements/1.1/";

    private static final Resource R2RML_TEST = ResourceFactory.createResource(RDB2RDF + "R2RML");
    private static final Property IDENTIFIER = ResourceFactory.createProperty(DCTERMS + "identifier");
    private static final Property TITLE = ResourceFactory.createProperty(DCTERMS + "title");
    private static final Property DATABASE = ResourceFactory.createProperty(RDB2RDF + "database");
    private static final Property SQL_SCRIPT = ResourceFactory.createProperty(RDB2RDF + "sqlScriptFile");
    private static final Property MAPPING_DOCUMENT = ResourceFactory.createProperty(RDB2RDF + "mappingDocument");
    private static final Property HAS_EXPECTED_OUTPUT = ResourceFactory.createProperty(RDB2RDF + "hasExpectedOutput");
    private static final Property OUTPUT = ResourceFactory.createProperty(RDB2RDF + "output");
    private static final Property FAIL_MESSAGE = ResourceFactory.createProperty(RDB2RDF + "failMessage");

    private static final Map<String, byte[]> FILES = readArchive();
    private static final List<OfficialTestCase> TEST_CASES = readTestCases();
    private static final Properties KNOWN_UNSUPPORTED = readKnownUnsupported();
    private static final Map<String, TestDatabase> DATABASES = new HashMap<>();


    @Test
    @DisplayName("the vendored snapshot exposes the complete 63-case R2RML manifest")
    void completeManifestIsLoaded()
    {
        assertEquals(63, TEST_CASES.size());

        Set<String> ids = new HashSet<>();
        for(OfficialTestCase testCase : TEST_CASES)
            assertTrue(ids.add(testCase.identifier()), "duplicate W3C test identifier " + testCase.identifier());

        for(String excluded : KNOWN_UNSUPPORTED.stringPropertyNames())
            assertTrue(ids.contains(excluded), "unknown test in known-unsupported.properties: " + excluded);
    }


    @TestFactory
    Stream<DynamicTest> officialR2rmlTestCases()
    {
        boolean strict = Boolean.getBoolean("r2rml.w3c.strict");

        return TEST_CASES.stream().map(testCase -> DynamicTest.dynamicTest(
                testCase.identifier() + " — " + testCase.title(),
                () -> {
                    String reason = KNOWN_UNSUPPORTED.getProperty(testCase.identifier());
                    assumeTrue(strict || reason == null,
                            () -> "known unsupported: " + reason + " (rerun with -Dr2rml.w3c.strict=true)");
                    try
                    {
                        execute(testCase);
                    }
                    catch(AssertionFailedError e)
                    {
                        throw new AssertionFailedError(testCase.identifier() + ": " + e.getMessage(), e);
                    }
                }));
    }


    private static void execute(OfficialTestCase testCase) throws Exception
    {
        TestDatabase database = database(testCase);

        if(testCase.hasExpectedOutput())
        {
            SparqlDatabaseConfiguration config = loadMapping(testCase, database);
            DatasetGraph actual = materialize(config);
            DatasetGraph expected = expectedDataset(testCase);

            assertTrue(IsoMatcher.isomorphic(expected, actual),
                    () -> "datasets are not isomorphic\nexpected:\n" + render(expected) + "\nactual:\n" + render(actual));
        }
        else if(testCase.isDataError())
        {
            SparqlDatabaseConfiguration config = loadMapping(testCase, database);
            Exception e = assertThrows(Exception.class, () -> materialize(config),
                    "the conforming mapping must raise a data error when its output is accessed");
            assertTrue(causeMessages(e).contains("R2RML data error"),
                    () -> "expected an R2RML data error, got:\n" + causeMessages(e));
        }
        else
        {
            assertThrows(R2RMLParseException.class, () -> loadMapping(testCase, database),
                    "the non-conforming mapping must be rejected when it is loaded");
        }
    }


    private static SparqlDatabaseConfiguration loadMapping(OfficialTestCase testCase, TestDatabase database)
            throws Exception
    {
        try(InputStream mapping = stream(testCase.path(testCase.mappingDocument())))
        {
            return new R2RMLLoader().load(null, database.datasource(), mapping, BASE_IRI, BASE_IRI);
        }
    }


    private static DatasetGraph expectedDataset(OfficialTestCase testCase)
    {
        DatasetGraph expected = DatasetGraphFactory.createTxnMem();
        RDFParser.source(stream(testCase.path(testCase.output())))
                .lang(Lang.NQUADS)
                .base(BASE_IRI)
                .parse(expected);
        return expected;
    }


    private static DatasetGraph materialize(SparqlDatabaseConfiguration config) throws Exception
    {
        DatasetGraph dataset = DatasetGraphFactory.createTxnMem();
        Set<Quad> seen = new HashSet<>();
        Engine engine = new Engine(config);

        try(Request request = engine.getRequest())
        {
            try(Result result = request.execute("SELECT ?s ?p ?o WHERE { ?s ?p ?o }"))
            {
                collect(result, false, dataset, seen);
            }

            try(Result result = request.execute("SELECT ?g ?s ?p ?o WHERE { GRAPH ?g { ?s ?p ?o } }"))
            {
                collect(result, true, dataset, seen);
            }
        }

        return dataset;
    }


    private static void collect(Result result, boolean namedGraph, DatasetGraph dataset, Set<Quad> seen)
            throws SQLException
    {
        List<Quad> duplicates = new ArrayList<>();

        while(result.next())
        {
            Node graph = namedGraph ? jenaNode(result.get(new Variable("g"))) : Quad.defaultGraphNodeGenerated;
            Quad quad = new Quad(graph, jenaNode(result.get(new Variable("s"))), jenaNode(result.get(new Variable("p"))),
                    jenaNode(result.get(new Variable("o"))));

            if(!seen.add(quad))
                duplicates.add(quad);
            else
                dataset.add(quad);
        }

        assertTrue(duplicates.isEmpty(),
                () -> "the virtual RDF dataset exposed duplicate quads: " + duplicates);
    }


    private static Node jenaNode(RdfTerm term)
    {
        return switch(term)
        {
            case Iri iri -> NodeFactory.createURI(iri.getValue());
            case BlankNode node -> NodeFactory.createBlankNode(node.getLabel());
            case LangStringLiteral literal -> NodeFactory.createLiteralLang(literal.getValue(), literal.getTag());
            case TypedLiteral literal -> NodeFactory.createLiteralDT(literal.getValue(),
                    TypeMapper.getInstance().getSafeTypeByName(literal.getType().getValue()));
            default -> throw new IllegalArgumentException("unknown engine RDF term " + term.getClass().getName());
        };
    }


    private static synchronized TestDatabase database(OfficialTestCase testCase) throws Exception
    {
        TestDatabase existing = DATABASES.get(testCase.databaseIdentifier());
        if(existing != null)
            return existing;

        String schema = "w3c_" + testCase.databaseIdentifier().substring(0, 4).toLowerCase();

        try(Connection connection = DriverManager.getConnection(CONTAINER.getJdbcUrl(), CONTAINER.getUsername(),
                CONTAINER.getPassword()); Statement statement = connection.createStatement())
        {
            connection.setAutoCommit(true);
            statement.execute("CREATE SCHEMA \"" + schema + "\"");
        }

        PoolProperties properties = new PoolProperties();
        String separator = CONTAINER.getJdbcUrl().contains("?") ? "&" : "?";
        properties.setUrl(CONTAINER.getJdbcUrl() + separator + "currentSchema="
                + URLEncoder.encode(schema, StandardCharsets.UTF_8));
        properties.setUsername(CONTAINER.getUsername());
        properties.setPassword(CONTAINER.getPassword());
        properties.setDriverClassName(org.postgresql.Driver.class.getCanonicalName());
        properties.setTestOnBorrow(true);
        properties.setInitialSize(0);
        properties.setMinIdle(0);
        properties.setMaxIdle(1);
        properties.setMaxActive(4);
        properties.setDefaultAutoCommit(true);

        DataSource datasource = new DataSource();
        datasource.setPoolProperties(properties);

        String sql = text(testCase.path(testCase.sqlScript()));
        sql = adaptSqlForPostgreSQL(testCase.databaseIdentifier(), sql);

        try(Connection connection = datasource.getConnection(); Statement statement = connection.createStatement())
        {
            statement.execute(sql);
        }
        catch(Exception exception)
        {
            datasource.close();
            throw exception;
        }

        TestDatabase database = new TestDatabase(schema, datasource);
        DATABASES.put(testCase.databaseIdentifier(), database);
        return database;
    }


    /**
     * The W3C snapshot uses the SQL:2008 VARBINARY type and binary literal
     * syntax. PostgreSQL's equivalent is bytea with decode(..., 'hex').
     */
    private static String adaptSqlForPostgreSQL(String databaseIdentifier, String sql)
    {
        if(!databaseIdentifier.startsWith("D016-"))
            return sql;

        return sql.replace("VARBINARY(200)", "BYTEA")
                .replaceAll("X'([0-9A-Fa-f]+)'", "decode('$1', 'hex')");
    }


    private static Map<String, byte[]> readArchive()
    {
        Map<String, byte[]> files = new HashMap<>();

        try(InputStream resource = requiredResource(ARCHIVE); ZipInputStream archive = new ZipInputStream(resource))
        {
            for(ZipEntry entry; (entry = archive.getNextEntry()) != null;)
            {
                if(entry.isDirectory())
                    continue;

                String name = entry.getName();
                if(name.startsWith("/") || name.contains("../"))
                    throw new IllegalStateException("unsafe path in W3C test-suite archive: " + name);

                files.put(name, archive.readAllBytes());
            }
        }
        catch(IOException exception)
        {
            throw new ExceptionInInitializerError(exception);
        }

        return Map.copyOf(files);
    }


    private static List<OfficialTestCase> readTestCases()
    {
        List<OfficialTestCase> result = new ArrayList<>();

        FILES.keySet().stream().filter(path -> path.endsWith("/manifest.ttl")).sorted().forEach(manifestPath -> {
            Model manifest = ModelFactory.createDefaultModel();
            RDFParser.source(stream(manifestPath)).lang(Lang.TURTLE).base(BASE_IRI).parse(manifest);
            String directory = manifestPath.substring(0, manifestPath.lastIndexOf('/'));

            manifest.listResourcesWithProperty(org.apache.jena.vocabulary.RDF.type, R2RML_TEST).forEachRemaining(test -> {
                Resource database = requiredResource(test, DATABASE);
                boolean hasExpectedOutput = requiredBoolean(test, HAS_EXPECTED_OUTPUT);
                result.add(new OfficialTestCase(
                        requiredString(test, IDENTIFIER),
                        requiredString(test, TITLE),
                        requiredString(database, IDENTIFIER),
                        directory,
                        requiredString(database, SQL_SCRIPT),
                        requiredString(test, MAPPING_DOCUMENT),
                        hasExpectedOutput ? requiredString(test, OUTPUT) : null,
                        optionalString(test, FAIL_MESSAGE),
                        hasExpectedOutput));
            });
        });

        result.sort(Comparator.comparing(OfficialTestCase::identifier));
        return List.copyOf(result);
    }


    private static Properties readKnownUnsupported()
    {
        Properties properties = new Properties();

        try(InputStream input = requiredResource(EXCLUSIONS);
                InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8))
        {
            properties.load(reader);
        }
        catch(IOException exception)
        {
            throw new ExceptionInInitializerError(exception);
        }

        return properties;
    }


    private static Resource requiredResource(Resource subject, Property property)
    {
        if(!subject.hasProperty(property) || !subject.getProperty(property).getObject().isResource())
            throw new IllegalStateException("missing resource " + property + " on " + subject);
        return subject.getPropertyResourceValue(property);
    }


    private static String requiredString(Resource subject, Property property)
    {
        String value = optionalString(subject, property);
        if(value == null)
            throw new IllegalStateException("missing literal " + property + " on " + subject);
        return value;
    }


    private static String optionalString(Resource subject, Property property)
    {
        if(!subject.hasProperty(property))
            return null;
        if(!subject.getProperty(property).getObject().isLiteral())
            throw new IllegalStateException("expected literal " + property + " on " + subject);
        return subject.getProperty(property).getString();
    }


    private static boolean requiredBoolean(Resource subject, Property property)
    {
        if(!subject.hasProperty(property) || !subject.getProperty(property).getObject().isLiteral())
            throw new IllegalStateException("missing boolean " + property + " on " + subject);
        return subject.getProperty(property).getBoolean();
    }


    private static InputStream stream(String path)
    {
        byte[] data = FILES.get(path);
        if(data == null)
            throw new IllegalStateException("missing file in W3C test-suite archive: " + path);
        return new ByteArrayInputStream(data);
    }


    private static String text(String path)
    {
        try(InputStream input = stream(path))
        {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch(IOException exception)
        {
            throw new IllegalStateException("cannot read " + path, exception);
        }
    }


    private static InputStream requiredResource(String name)
    {
        InputStream resource = W3CR2RMLTestSuiteIT.class.getResourceAsStream(name);
        if(resource == null)
            throw new IllegalStateException("test resource not found: " + name);
        return resource;
    }


    private static String render(DatasetGraph dataset)
    {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        RDFDataMgr.write(output, dataset, Lang.NQUADS);
        String rendered = output.toString(StandardCharsets.UTF_8);
        return rendered.length() <= 12_000 ? rendered : rendered.substring(0, 12_000) + "\n…";
    }


    @AfterAll
    static synchronized void closeDatabasePools()
    {
        DATABASES.values().forEach(database -> database.datasource().close());
        DATABASES.clear();
    }


    private record OfficialTestCase(String identifier, String title, String databaseIdentifier, String directory,
            String sqlScript, String mappingDocument, String output, String failureMessage, boolean hasExpectedOutput)
    {
        String path(String file)
        {
            return directory + "/" + file;
        }


        boolean isDataError()
        {
            return failureMessage != null && failureMessage.toLowerCase().contains("data error");
        }
    }


    private record TestDatabase(String schema, DataSource datasource)
    {
    }
}

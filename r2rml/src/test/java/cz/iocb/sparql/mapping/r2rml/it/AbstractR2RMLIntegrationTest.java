package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.apache.tomcat.jdbc.pool.PoolProperties;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.DockerImageName;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.rdf.BlankNode;
import cz.iocb.sparql.engine.rdf.DirLangStringLiteral;
import cz.iocb.sparql.engine.rdf.Iri;
import cz.iocb.sparql.engine.rdf.LangStringLiteral;
import cz.iocb.sparql.engine.rdf.RdfTerm;
import cz.iocb.sparql.engine.rdf.TypedLiteral;
import cz.iocb.sparql.engine.request.Engine;
import cz.iocb.sparql.engine.request.Request;
import cz.iocb.sparql.engine.request.Result;
import cz.iocb.sparql.mapping.r2rml.R2RMLLoader;


/**
 * Base class for the R2RML end-to-end integration tests.
 *
 * <p>Uses the Testcontainers <em>singleton container</em> pattern: a single
 * PostgreSQL + pgsparql container (built from {@code src/test/resources/docker})
 * is started once in a static initializer and shared by every {@code *IT} class.
 *
 * <p>Subclasses describe a scenario as an inline R2RML Turtle string, load it
 * with {@link #load(String)}, run a SPARQL query with {@link #rows}, and assert
 * the resulting triples.
 */
abstract class AbstractR2RMLIntegrationTest
{
    /** Prefixes shared by the inline mappings. */
    protected static final String PREFIXES = """
            @prefix rr:  <http://www.w3.org/ns/r2rml#>.
            @prefix ex:  <http://example.com/ns#>.
            @prefix xsd: <http://www.w3.org/2001/XMLSchema#>.
            """;
    protected static final String EX = "PREFIX ex: <http://example.com/ns#>\n";
    protected static final String STRING = "^^<http://www.w3.org/2001/XMLSchema#string>";
    protected static final String INTEGER = "^^<http://www.w3.org/2001/XMLSchema#integer>";

    protected static final PostgreSQLContainer<?> CONTAINER;
    protected static final org.apache.tomcat.jdbc.pool.DataSource DATASOURCE;

    static
    {
        String dockerPath = "src/test/resources/docker";
        String imageName = new ImageFromDockerfile("sparql-r2rml-test")
                .withFileFromPath(".", Paths.get(dockerPath)).get();
        DockerImageName image = DockerImageName.parse(imageName).asCompatibleSubstituteFor("postgres");

        @SuppressWarnings("resource")
        PostgreSQLContainer<?> container = new PostgreSQLContainer<>(image).withSharedMemorySize(1L << 30);
        container.start();
        CONTAINER = container;

        PoolProperties p = new PoolProperties();
        p.setUrl(container.getJdbcUrl());
        p.setUsername(container.getUsername());
        p.setPassword(container.getPassword());
        org.apache.tomcat.jdbc.pool.DataSource ds = new org.apache.tomcat.jdbc.pool.DataSource();
        ds.setPoolProperties(p);
        ds.setTestOnBorrow(true);
        ds.setDriverClassName(org.postgresql.Driver.class.getCanonicalName());
        DATASOURCE = ds;
    }


    /** Load an inline R2RML mapping against the shared datasource. */
    protected static SparqlDatabaseConfiguration load(String turtle) throws Exception
    {
        return load(turtle, R2RMLLoader.DEFAULT_BASE_IRI);
    }


    protected static SparqlDatabaseConfiguration load(String turtle, String baseIri) throws Exception
    {
        return load(turtle, baseIri, baseIri);
    }


    protected static SparqlDatabaseConfiguration load(String turtle, String documentBaseIri, String processorBaseIri)
            throws Exception
    {
        try(InputStream in = new ByteArrayInputStream(turtle.getBytes(StandardCharsets.UTF_8)))
        {
            return new R2RMLLoader().load(null, DATASOURCE, in, documentBaseIri, processorBaseIri);
        }
    }


    /** Load a classpath R2RML fixture against the shared datasource. */
    protected static SparqlDatabaseConfiguration loadResource(String resource) throws Exception
    {
        try(InputStream in = AbstractR2RMLIntegrationTest.class.getResourceAsStream(resource))
        {
            if(in == null)
                throw new IllegalArgumentException("mapping resource not found: " + resource);

            return new R2RMLLoader().load(null, DATASOURCE, in);
        }
    }


    /** Run a SPARQL query and return the rows as canonical term strings (see {@link #format}). */
    protected static List<List<String>> rows(SparqlDatabaseConfiguration config, String sparql) throws Exception
    {
        Engine engine = new Engine(config);

        try(Request request = engine.getRequest(); Result result = request.execute(sparql))
        {
            return collect(result);
        }
    }


    /** Run a SPARQL query and return the rows as the engine's result terms. */
    protected static List<List<RdfTerm>> terms(SparqlDatabaseConfiguration config, String sparql) throws Exception
    {
        Engine engine = new Engine(config);

        try(Request request = engine.getRequest(); Result result = request.execute(sparql))
        {
            List<List<RdfTerm>> rows = new ArrayList<>();
            while(result.next())
                rows.add(Arrays.asList(result.getRow()));
            return rows;
        }
    }


    /** Load the mapping and run the query, returning the result terms. */
    protected static List<List<RdfTerm>> loadAndQueryTerms(String turtle, String sparql) throws Exception
    {
        return terms(load(turtle), sparql);
    }


    /** Load the mapping and run the query in one step. */
    protected static List<List<String>> loadAndQuery(String turtle, String sparql) throws Exception
    {
        return rows(load(turtle), sparql);
    }


    protected static List<List<String>> loadAndQuery(String turtle, String baseIri, String sparql) throws Exception
    {
        return rows(load(turtle, baseIri), sparql);
    }


    private static List<List<String>> collect(Result it) throws java.sql.SQLException
    {
        List<List<String>> result = new ArrayList<>();

        if(it.getHeads().isEmpty())
        {
            while(it.next())
                result.add(new ArrayList<>());
        }
        else
        {
            while(it.next())
                result.add(Arrays.stream(it.getRow()).map(AbstractR2RMLIntegrationTest::format).toList());
        }

        return result;
    }


    /**
     * N-Triples-like canonical form of a result term; an unbound value is {@code UNBOUND}. Blank-node labels are
     * non-deterministic, so they are normalised to a stable marker and expected values mention them by shape
     * ({@code "_:"}).
     */
    protected static String format(RdfTerm term)
    {
        return switch(term)
        {
            case null -> "UNBOUND";
            case Iri iri -> "<" + iri.getValue() + ">";
            case BlankNode ignored -> "_:";
            case DirLangStringLiteral literal -> quote(literal.getValue()) + "@" + literal.getTag() + "--"
                    + literal.getDirection().toString().toLowerCase(java.util.Locale.ROOT);
            case LangStringLiteral literal -> quote(literal.getValue()) + "@" + literal.getTag();
            case TypedLiteral literal -> quote(literal.getValue()) + "^^<" + literal.getType().getValue() + ">";
            default -> throw new IllegalArgumentException("unexpected result term " + term);
        };
    }


    private static String quote(String value)
    {
        return "\"" + value.replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }



    /** The messages of the exception and all its causes, one per line. */
    protected static String causeMessages(Throwable t)
    {
        StringBuilder all = new StringBuilder();
        for(Throwable c = t; c != null; c = c.getCause())
            all.append(c.getMessage()).append('\n');
        return all.toString();
    }


    /** One expected row, as canonical node strings. */
    protected static List<String> row(String... cells)
    {
        return List.of(cells);
    }


    protected static String literal(String value)
    {
        return "\"" + value + "\"" + STRING;
    }


    /** Asserts that the query result has exactly the given rows, in any order. */
    @SafeVarargs
    protected static void assertRows(List<List<String>> actual, List<String>... expected)
    {
        List<List<String>> rows = new ArrayList<>(expected.length);
        for(List<String> row : expected)
            rows.add(row);

        assertEquals(sorted(rows), sorted(actual));
    }


    private static List<List<String>> sorted(List<List<String>> rows)
    {
        return rows.stream().sorted(Comparator.comparing(List::toString)).toList();
    }


    /** Project a single-column result to a flat list of canonical strings. */
    protected static List<String> column(List<List<String>> actual)
    {
        List<String> values = new ArrayList<>();
        for(List<String> r : actual)
            values.add(r.get(0));
        return values;
    }
}

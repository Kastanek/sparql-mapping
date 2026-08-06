package cz.iocb.sparql.mapping.r2rml.it;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.tomcat.jdbc.pool.PoolProperties;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.DockerImageName;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.request.BNode;
import cz.iocb.sparql.engine.request.Engine;
import cz.iocb.sparql.engine.request.RdfNode;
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
    /** Prefixes shared by the inline mappings; matches the unit tests style. */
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
        try(InputStream in = new ByteArrayInputStream(turtle.getBytes(StandardCharsets.UTF_8)))
        {
            return new R2RMLLoader().load(null, DATASOURCE, in, baseIri);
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


    /** Run a SPARQL query and return the rows as canonical {@link RdfNode} lists. */
    protected static List<List<RdfNode>> rows(SparqlDatabaseConfiguration config, String sparql) throws Exception
    {
        Engine engine = new Engine(config);

        try(Request request = engine.getRequest())
        {
            return collect(request.execute(sparql));
        }
    }


    /** Load the mapping and run the query in one step. */
    protected static List<List<RdfNode>> loadAndQuery(String turtle, String sparql) throws Exception
    {
        return rows(load(turtle), sparql);
    }


    protected static List<List<RdfNode>> loadAndQuery(String turtle, String baseIri, String sparql) throws Exception
    {
        return rows(load(turtle, baseIri), sparql);
    }


    private static List<List<RdfNode>> collect(Result it) throws java.sql.SQLException
    {
        List<List<RdfNode>> result = new ArrayList<>();

        if(it.getHeads().isEmpty())
        {
            while(it.next())
                result.add(new ArrayList<>());
        }
        else
        {
            while(it.next())
            {
                RdfNode[] row = it.getRow();

                // Blank-node labels are non-deterministic; normalise to a stable
                // marker so expected values can mention them by shape ("_:").
                for(int i = 0; i < row.length; i++)
                    if(row[i] instanceof BNode)
                        row[i] = new BNode("");

                result.add(Arrays.asList(row));
            }
        }

        return result;
    }


    // ----- assertion helpers --------------------------------------------------

    /** One expected row, as canonical node strings. */
    protected static List<String> row(String... cells)
    {
        return List.of(cells);
    }


    protected static String literal(String value)
    {
        return "\"" + value + "\"" + STRING;
    }


    private static List<String> project(List<RdfNode> row)
    {
        List<String> cells = new ArrayList<>(row.size());
        for(RdfNode n : row)
            cells.add(n == null ? "UNBOUND" : n.toString());
        return cells;
    }


    /** Assert the query result equals the given rows, in any order. */
    @SafeVarargs
    protected static void assertRows(List<List<RdfNode>> actual, List<String>... expected)
    {
        List<List<String>> projected = new ArrayList<>();
        for(List<RdfNode> r : actual)
            projected.add(project(r));

        if(expected.length == 0)
            assertThat(projected, empty());
        else
            assertThat(projected, containsInAnyOrder(expected));
    }


    /** Project a single-column result to a flat list of canonical strings. */
    protected static List<String> column(List<List<RdfNode>> actual)
    {
        List<String> values = new ArrayList<>();
        for(List<RdfNode> r : actual)
            values.add(r.get(0) == null ? "UNBOUND" : r.get(0).toString());
        return values;
    }
}

package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import org.apache.tomcat.jdbc.pool.DataSource;
import org.apache.tomcat.jdbc.pool.PoolProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.mapping.r2rml.R2RMLLoader;
import cz.iocb.sparql.mapping.r2rml.R2RMLSchemaException;
import cz.iocb.sparql.mapping.r2rml.R2RMLUnsupportedException;


@DisplayName("Reading tables and column types from the database")
class DatabaseIntrospectionIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("serial, identity and domain columns map by their integer type")
    void serialIdentityAndDomainColumnsAreIntegers() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.serial_keys" ];
                      rr:subjectMap [ rr:template "http://ex/s/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:big;   rr:objectMap [ rr:column "big" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:small; rr:objectMap [ rr:column "small" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:ident; rr:objectMap [ rr:column "ident" ] ];
                      rr:predicateObjectMap [ rr:predicate ex:n;     rr:objectMap [ rr:column "n" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?big ?small ?ident ?n WHERE { "
                + "?s ex:big ?big; ex:small ?small; ex:ident ?ident; ex:n ?n }"),
                row("<http://ex/s/1>", "\"1\"" + INTEGER, "\"1\"" + INTEGER, "\"1\"" + INTEGER,
                        "\"5\"" + INTEGER));
    }


    @Test
    @DisplayName("a serial column used in a view is an integer too")
    void serialColumnOfAViewIsAnInteger() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT id FROM t.serial_keys" ];
                      rr:subjectMap [ rr:template "http://ex/s/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:id; rr:objectMap [ rr:column "id" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?id WHERE { ?s ex:id ?id }"),
                row("<http://ex/s/1>", "\"1\"" + INTEGER));
    }


    @Test
    @DisplayName("an unqualified name resolves through the whole search path")
    void unqualifiedNameResolvesThroughTheSearchPath() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "found_late" ];
                      rr:subjectMap [ rr:template "http://ex/l/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:label; rr:objectMap [ rr:column "label" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?l WHERE { ?s ex:label ?l }"),
                row("<http://ex/l/1>", literal("late")));
    }


    @Test
    @DisplayName("a catalog naming the current database is accepted")
    void catalogOfTheCurrentDatabaseIsAccepted() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "%s.t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}"; rr:class ex:Book ].
                """.formatted(CONTAINER.getDatabaseName());

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s WHERE { ?s a ex:Book }"),
                row("<http://ex/book/isbn-1>"), row("<http://ex/book/isbn-2>"));
    }


    @Test
    @DisplayName("a catalog naming another database is rejected")
    void catalogOfAnotherDatabaseIsRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "elsewhere.t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("elsewhere"), ex::getMessage);
    }


    @Test
    @DisplayName("a view may use the ? operator of jsonb")
    void viewMayUseTheQuestionMarkOperator() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT 1 AS id, '{\\"k\\": 1}'::jsonb ? 'k' AS has_k" ];
                      rr:subjectMap [ rr:template "http://ex/j/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:hasK; rr:objectMap [ rr:column "has_k" ] ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?s ?k WHERE { ?s ex:hasK ?k }"),
                row("<http://ex/j/1>", "\"true\"^^<http://www.w3.org/2001/XMLSchema#boolean>"));
    }


    @Test
    @DisplayName("dates and timestamps keep their XML Schema form whatever the DateStyle")
    void lexicalFormsDoNotDependOnTheDateStyle() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}/{c_date}/{c_ts}" ];
                      rr:predicateObjectMap [ rr:predicate ex:ts; rr:objectMap [ rr:column "c_ts";
                                                                                  rr:datatype xsd:string ] ].
                """;

        DataSource german = dataSource("-c DateStyle=German");

        try(InputStream in = new ByteArrayInputStream(ttl.getBytes(StandardCharsets.UTF_8)))
        {
            SparqlDatabaseConfiguration config = new R2RMLLoader().load(null, german, in);

            assertRows(rows(config, EX + "SELECT ?s ?ts WHERE { ?s ex:ts ?ts } ORDER BY ?ts LIMIT 1"),
                    row("<http://ex/t/1/1999-07-08/1999-07-08T10%3A11%3A12>", literal("1999-07-08T10:11:12")));
        }
        finally
        {
            german.close();
        }
    }


    @Test
    @DisplayName("string constants keep their backslashes whatever standard_conforming_strings")
    void stringConstantsDoNotDependOnStandardConformingStrings() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT name, '10:11:12x5'::varchar AS t FROM t.dup" ];
                      rr:subjectMap [ rr:template "http://ex/p/{name}" ];
                      rr:predicateObjectMap [ rr:predicate ex:text;
                          rr:objectMap [ rr:template "a\\\\\\\\b{name}"; rr:termType rr:Literal ] ],
                      [ rr:predicate ex:time; rr:objectMap [ rr:column "t"; rr:datatype xsd:time ] ].
                """;

        DataSource legacy = dataSource("-c standard_conforming_strings=off");

        try(InputStream in = new ByteArrayInputStream(ttl.getBytes(StandardCharsets.UTF_8)))
        {
            SparqlDatabaseConfiguration config = new R2RMLLoader().load(null, legacy, in);

            assertRows(rows(config, EX + "SELECT ?o WHERE { <http://ex/p/Ann> ex:text ?o }"),
                    row(literal("a\\bAnn")));

            // with the backslash of its pattern lost, '.' would match the 'x'
            Exception ex = assertThrows(Exception.class, () -> rows(config, EX + "SELECT ?o WHERE { ?s ex:time ?o }"));
            assertTrue(causeMessages(ex).contains("R2RML data error: ill-typed literal"),
                    () -> "message: " + causeMessages(ex));
        }
        finally
        {
            legacy.close();
        }
    }


    @Test
    @DisplayName("the text of an interval follows the IntervalStyle, and only iso_8601 gives an xsd:dayTimeDuration")
    void intervalTextFollowsTheIntervalStyle() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT interval '1 day 2 hours' AS v" ]; rr:subject ex:s;
                      rr:predicateObjectMap [ rr:predicate ex:text; rr:objectMap [ rr:column "v" ] ],
                          [ rr:predicate ex:duration;
                            rr:objectMap [ rr:column "v"; rr:datatype xsd:dayTimeDuration ] ].
                """;
        String text = EX + "SELECT ?o WHERE { ex:s ex:text ?o }";
        String duration = EX + "SELECT ?o WHERE { ex:s ex:duration ?o }";

        SparqlDatabaseConfiguration standard = load(ttl);
        assertRows(rows(standard, text), row(literal("1 day 02:00:00")));
        Exception ex = assertThrows(Exception.class, () -> rows(standard, duration));
        assertTrue(causeMessages(ex).contains("R2RML data error: ill-typed literal"),
                () -> "message: " + causeMessages(ex));

        DataSource iso = dataSource("-c IntervalStyle=iso_8601");

        try(InputStream in = new ByteArrayInputStream(ttl.getBytes(StandardCharsets.UTF_8)))
        {
            SparqlDatabaseConfiguration config = new R2RMLLoader().load(null, iso, in);

            assertRows(rows(config, text), row(literal("P1DT2H")));
            assertRows(rows(config, duration),
                    row("\"P1DT2H\"^^<http://www.w3.org/2001/XMLSchema#dayTimeDuration>"));
        }
        finally
        {
            iso.close();
        }
    }


    /** A data source whose connections start with the given server options. */
    private static DataSource dataSource(String options)
    {
        String url = CONTAINER.getJdbcUrl();
        String separator = url.contains("?") ? "&" : "?";

        PoolProperties p = new PoolProperties();
        p.setUrl(url + separator + "options=" + URLEncoder.encode(options, StandardCharsets.UTF_8));
        p.setUsername(CONTAINER.getUsername());
        p.setPassword(CONTAINER.getPassword());
        p.setDriverClassName(org.postgresql.Driver.class.getCanonicalName());
        return new DataSource(p);
    }


    @Test
    @DisplayName("domain columns retain their declared join type and use the base type for IRI templates")
    void domainInTemplateAndJoin() throws Exception
    {
        String ttl = PREFIXES + """
                <#Child> rr:logicalTable [ rr:tableName "t.serial_keys" ];
                         rr:subjectMap [ rr:template "http://ex/id/{id}" ];
                         rr:predicateObjectMap [ rr:predicate ex:p;
                             rr:objectMap [ rr:parentTriplesMap <#Parent>;
                                 rr:joinCondition [ rr:child "n"; rr:parent "n" ] ] ].
                <#Parent> rr:logicalTable [ rr:tableName "t.serial_keys" ];
                          rr:subjectMap [ rr:template "http://ex/n/{n}"; rr:class ex:Parent ].
                """;

        var config = load(ttl);
        assertRows(rows(config, EX + "SELECT ?s WHERE { ?s a ex:Parent }"), row("<http://ex/n/5>"));
        assertRows(rows(config, EX + "SELECT ?s ?o WHERE { ?s ex:p ?o }"),
                row("<http://ex/id/1>", "<http://ex/n/5>"));
    }


    @Test
    @DisplayName("database errors during IRI class registration reach the caller as SQLExceptions")
    void registrationPreservesSqlException() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.serial_keys" ];
                      rr:subjectMap [ rr:template "http://ex/s/{id}"; rr:class ex:Example ].
                """;

        SQLException error = assertThrows(SQLException.class, () -> loadAs("no_extension", ttl));
        assertEquals("42501", error.getSQLState());
        assertTrue(error.getMessage().contains("sparql"), error::getMessage);
    }


    @Test
    @DisplayName("the database role needs the SELECT privilege only on the columns the mapping uses")
    void onlyTheMappedColumnsNeedToBeReadable() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "name" ] ].
                """;

        assertRows(rows(loadAs("column_reader", ttl), EX + "SELECT ?s ?n WHERE { ?s ex:name ?n }"),
                row("<http://ex/emp/1>", literal("Alice")), row("<http://ex/emp/2>", literal("Bob")),
                row("<http://ex/emp/3>", literal("Carol")));
    }


    @Test
    @DisplayName("a mapped column or table the database role may not read is reported when the mapping is loaded")
    void unreadableColumnsAndTablesAreRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "%s" ];
                      rr:subjectMap [ rr:template "http://ex/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column "%s" ] ].
                """;

        R2RMLSchemaException column = assertThrows(R2RMLSchemaException.class,
                () -> loadAs("column_reader", ttl.formatted("t.emp", "dept_id")));
        assertTrue(column.getMessage().contains("no SELECT privilege on column \"dept_id\""), column::getMessage);

        R2RMLSchemaException missing = assertThrows(R2RMLSchemaException.class,
                () -> loadAs("column_reader", ttl.formatted("t.emp", "nothing")));
        assertTrue(missing.getMessage().contains("column \"nothing\" not found"), missing::getMessage);

        R2RMLSchemaException table = assertThrows(R2RMLSchemaException.class,
                () -> loadAs("column_reader", ttl.formatted("t.dept", "name")));
        assertTrue(table.getMessage().contains("cannot read table"), table::getMessage);
    }


    private static SparqlDatabaseConfiguration loadAs(String role, String ttl) throws Exception
    {
        var ds = new PGSimpleDataSource();
        ds.setUrl(CONTAINER.getJdbcUrl());
        ds.setUser(role);
        ds.setPassword("test");
        try(InputStream in = new ByteArrayInputStream(ttl.getBytes(StandardCharsets.UTF_8)))
        {
            return new R2RMLLoader().load(null, ds, in);
        }
    }
}

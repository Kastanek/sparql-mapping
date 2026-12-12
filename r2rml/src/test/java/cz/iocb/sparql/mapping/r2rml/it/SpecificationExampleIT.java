package cz.iocb.sparql.mapping.r2rml.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;


/**
 * The examples of R2RML section 2 written with regular identifiers, which fold to the lower-case tables of the test
 * database. The mappings that r2rml-mapping-example serves are tested in that repository, against its own database.
 */
@DisplayName("The examples of R2RML section 2")
class SpecificationExampleIT extends AbstractR2RMLIntegrationTest
{
    private static final String RDF_TYPE = "<http://www.w3.org/1999/02/22-rdf-syntax-ns#type>";
    private static final String NS = "http://example.com/ns#";
    private static final String DATA = "http://data.example.com/";
    private static final String ALL_TRIPLES = "SELECT ?s ?p ?o WHERE { ?s ?p ?o }";


    @Test
    @DisplayName("example 1 emits exactly the six baseline triples")
    void example1MatchesBaseline() throws Exception
    {
        assertRows(rows(loadResource("/rdf/example1.ttl"), ALL_TRIPLES),
                row(iri("employee/7369"), RDF_TYPE, iriNs("Employee")),
                row(iri("employee/7369"), iriNs("name"), literal("SMITH")),
                row(iri("employee/7369"), iriNs("department"), iri("department/10")),
                row(iri("department/10"), RDF_TYPE, iriNs("Department")),
                row(iri("department/10"), iriNs("name"), literal("APPSERVER")),
                row(iri("department/10"), iriNs("location"), literal("NEW YORK")));
    }


    @Test
    @DisplayName("example 2 emits exactly the fifteen baseline triples")
    void example2MatchesBaseline() throws Exception
    {
        assertRows(rows(loadResource("/rdf/example2.ttl"), ALL_TRIPLES),
                row(iri("employee/7369"), RDF_TYPE, iriNs("Employee")),
                row(iri("employee/7369"), iriNs("name"), literal("SMITH")),
                row(iri("employee/7370"), RDF_TYPE, iriNs("Employee")),
                row(iri("employee/7370"), iriNs("name"), literal("SMITH")),
                row(iri("employee/7400"), RDF_TYPE, iriNs("Employee")),
                row(iri("employee/7400"), iriNs("name"), literal("JONES")),
                row(iri("department/10"), RDF_TYPE, iriNs("Department")),
                row(iri("department/10"), iriNs("name"), literal("APPSERVER")),
                row(iri("department/10"), iriNs("location"), literal("NEW YORK")),
                row(iri("department/20"), RDF_TYPE, iriNs("Department")),
                row(iri("department/20"), iriNs("name"), literal("RESEARCH")),
                row(iri("department/20"), iriNs("location"), literal("BOSTON")),
                row(iri("employee/7369"), iriNs("department"), iri("department/10")),
                row(iri("employee/7370"), iriNs("department"), iri("department/20")),
                row(iri("employee/7400"), iriNs("department"), iri("department/10")));
    }


    @Test
    @DisplayName("a bound employee IRI is inverted to its integer identifier")
    void boundEmployeeIriMatchesItsRow() throws Exception
    {
        String query = """
                PREFIX ex: <http://example.com/ns#>
                SELECT ?name WHERE {
                    <http://data.example.com/employee/7369> ex:name ?name
                }
                """;

        assertRows(rows(loadResource("/rdf/example2.ttl"), query), row(literal("SMITH")));
    }


    private static String iri(String suffix)
    {
        return "<" + DATA + suffix + ">";
    }


    private static String iriNs(String suffix)
    {
        return "<" + NS + suffix + ">";
    }
}

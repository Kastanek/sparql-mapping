package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import cz.iocb.sparql.engine.rdf.RdfTerm;
import cz.iocb.sparql.engine.rdf.TypedLiteral;
import cz.iocb.sparql.mapping.r2rml.R2RMLSchemaException;
import cz.iocb.sparql.mapping.r2rml.R2RMLSyntaxException;


/** Mappings that the loader rejects as it resolves them against the database. */
@DisplayName("Mappings that do not fit the database")
class SchemaErrorIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("reference to a non-existent table is rejected")
    void missingTableRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.does_not_exist" ];
                      rr:subjectMap [ rr:template "http://ex/x/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column "id" ] ].
                """;

        assertThrows(R2RMLSchemaException.class, () -> load(ttl));
    }


    @Test
    @DisplayName("reference to a non-existent column is rejected")
    void missingColumnRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/x/{no_such_column}" ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:column "title" ] ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("no_such_column"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("constant-only mapping over a non-existent table is rejected")
    void constantMappingMissingTableRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.does_not_exist" ];
                      rr:subjectMap [ rr:constant ex:s ];
                      rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:constant ex:o ] ].
                """;

        assertThrows(R2RMLSchemaException.class, () -> load(ttl));
    }


    @Test
    @DisplayName("language-tagged non-existent column is rejected")
    void missingLanguageColumnRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/x/{isbn}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:p;
                          rr:objectMap [ rr:column "no_such_col"; rr:language "en" ];
                      ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("no_such_col"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("join condition on a non-existent column is rejected")
    void missingJoinColumnRejected()
    {
        String ttl = PREFIXES + """
                <#Emp> rr:logicalTable [ rr:tableName "t.emp" ];
                       rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                       rr:predicateObjectMap [
                           rr:predicate ex:department;
                           rr:objectMap [
                               rr:parentTriplesMap <#Dept>;
                               rr:joinCondition [ rr:child "no_such_child"; rr:parent "id" ];
                           ];
                       ].

                <#Dept> rr:logicalTable [ rr:tableName "t.dept" ];
                        rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """;

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("no_such_child"), () -> "message: " + ex.getMessage());
    }


    @ParameterizedTest
    @DisplayName("a join condition on columns that the database cannot compare is rejected")
    @CsvSource(delimiter = '|', value = {
            "rr:tableName \"t.emp\"                                  | dept_id | name",
            "rr:sqlQuery \"SELECT dept_id FROM t.emp -- a comment\"  | dept_id | name",
            "rr:sqlQuery \"SELECT '1'::json AS doc\"                 | doc     | doc"
    })
    void incomparableJoinColumnsRejected(String childTable, String childColumn, String parentColumn)
    {
        String ttl = PREFIXES + """
                <#Child> rr:logicalTable [ %s ]; rr:subject ex:s;
                         rr:predicateObjectMap [ rr:predicate ex:p; rr:objectMap [ rr:parentTriplesMap <#Parent>;
                             rr:joinCondition [ rr:child "%s"; rr:parent "%s" ] ] ].
                <#Parent> rr:logicalTable [ rr:sqlQuery "SELECT id, name, '1'::json AS doc FROM t.dept" ];
                          rr:subjectMap [ rr:template "http://ex/dept/{id}" ].
                """.formatted(childTable, childColumn, parentColumn);

        R2RMLSchemaException ex = assertThrows(R2RMLSchemaException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("operator does not exist"), () -> "message: " + ex.getMessage());
        assertTrue(ex.getMessage().contains(childColumn), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("unknown parent triples map is rejected")
    void unknownParentTriplesMapRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:template "http://ex/emp/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:department;
                          rr:objectMap [ rr:parentTriplesMap <#Missing> ];
                      ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("unknown TriplesMap"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("a constant literal keeps a datatype the engine has no class for")
    void constantLiteralWithAnEngineUnknownDatatypeIsReturnedUnchanged() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [ rr:template "http://ex/book/{isbn}" ];
                      rr:predicateObjectMap [ rr:predicate ex:year; rr:object "2000"^^xsd:gYear ].
                """;

        List<List<RdfTerm>> r = loadAndQueryTerms(ttl,
                "SELECT ?y WHERE { ?s <http://example.com/ns#year> ?y } LIMIT 1");

        TypedLiteral lit = assertInstanceOf(TypedLiteral.class, r.get(0).get(0));
        assertEquals("2000", lit.getValue());
        assertEquals("http://www.w3.org/2001/XMLSchema#gYear", lit.getType().getValue());
    }
}

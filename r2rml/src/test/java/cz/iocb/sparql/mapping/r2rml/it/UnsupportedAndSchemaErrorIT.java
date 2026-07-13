package cz.iocb.sparql.mapping.r2rml.it;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.mapping.r2rml.R2RMLSchemaException;
import cz.iocb.sparql.mapping.r2rml.R2RMLSyntaxException;
import cz.iocb.sparql.mapping.r2rml.R2RMLUnsupportedException;


/**
 * End-to-end negative tests: the full {@link cz.iocb.sparql.mapping.r2rml.R2RMLLoader}
 * (including live schema introspection) must reject out-of-scope constructs and
 * schema mismatches with the right exception type. The schema-mismatch cases can
 * only be exercised against a real database, which is why they live here rather
 * than in the parser unit tests.
 */
@DisplayName("R2RML loader — unsupported constructs & schema errors")
class UnsupportedAndSchemaErrorIT extends AbstractR2RMLIntegrationTest
{
    @Test
    @DisplayName("rr:sqlQuery logical table is rejected")
    void sqlQueryRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:sqlQuery "SELECT * FROM t.book" ];
                      rr:subjectMap [ rr:template "http://ex/x/{isbn}" ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("sqlQuery"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("rr:sqlVersion on a base table is rejected as malformed")
    void sqlVersionOnBaseTableRejected()
    {
        // rr:sqlVersion is only meaningful on an rr:sqlQuery view; combined with
        // a plain rr:tableName it is malformed R2RML — a syntax error, not an
        // unsupported-feature error.
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book"; rr:sqlVersion <http://www.w3.org/ns/r2rml#SQL2008> ];
                      rr:subjectMap [ rr:template "http://ex/x/{isbn}" ].
                """;

        R2RMLSyntaxException ex = assertThrows(R2RMLSyntaxException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("sqlVersion"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("non-constant rr:graphMap is rejected")
    void nonConstantGraphMapRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.book" ];
                      rr:subjectMap [
                          rr:template "http://ex/x/{isbn}";
                          rr:graphMap [ rr:template "http://ex/g/{isbn}" ];
                      ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("graphMap"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("multi-column IRI template is rejected (Plan A restriction)")
    void multiColumnTemplateRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}/{c_int}" ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("multi-column"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("rr:datatype xsd:decimal on an integer column is rejected at load time")
    void decimalDatatypeOnIntColumnRejected()
    {
        // The engine's xsdDecimal class reads a BigDecimal; on an int4 column it
        // would throw a ClassCastException at query time. The loader must fail
        // up front rather than emit a config that crashes when queried.
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [
                          rr:predicate ex:n;
                          rr:objectMap [ rr:column "c_int"; rr:datatype xsd:decimal ];
                      ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("decimal"), () -> "message: " + ex.getMessage());
    }


    @Test
    @DisplayName("natural mapping of a timestamp column is unsupported")
    void timestampNaturalMappingRejected()
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.types" ];
                      rr:subjectMap [ rr:template "http://ex/t/{id}" ];
                      rr:predicateObjectMap [ rr:predicate ex:ts; rr:objectMap [ rr:column "c_ts" ] ].
                """;

        R2RMLUnsupportedException ex = assertThrows(R2RMLUnsupportedException.class, () -> load(ttl));
        assertTrue(ex.getMessage().contains("timestamp"), () -> "message: " + ex.getMessage());
    }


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
}

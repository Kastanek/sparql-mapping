package cz.iocb.sparql.mapping.r2rml.it;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;


@DisplayName("R2RML blank-node objects")
class BlankNodeObjectIT extends AbstractR2RMLIntegrationTest
{
    private static final String EX = "PREFIX ex: <http://example.com/ns#>\n";


    @ParameterizedTest(name = "blank-node identity from {0}")
    @ValueSource(strings = { "id", "name" })
    void columnBlankNodeMatchesSubject(String column) throws Exception
    {
        String ttl = PREFIXES + ("""
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:column "%s"; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [
                          rr:predicate ex:self;
                          rr:objectMap [ rr:column "%s"; rr:termType rr:BlankNode ];
                      ].
                """).formatted(column, column);

        assertRows(loadAndQuery(ttl, EX + "SELECT ?node WHERE { ?node ex:self ?node }"),
                row("_:"), row("_:"), row("_:"));
    }


    @Test
    @DisplayName("template blank-node objects match template blank-node subjects")
    void templateBlankNodeMatchesSubject() throws Exception
    {
        String ttl = PREFIXES + """
                <#TM> rr:logicalTable [ rr:tableName "t.emp" ];
                      rr:subjectMap [ rr:template "employee-{id}"; rr:termType rr:BlankNode ];
                      rr:predicateObjectMap [
                          rr:predicate ex:self;
                          rr:objectMap [ rr:template "employee-{id}"; rr:termType rr:BlankNode ];
                      ].
                """;

        assertRows(loadAndQuery(ttl, EX + "SELECT ?node WHERE { ?node ex:self ?node }"),
                row("_:"), row("_:"), row("_:"));
    }
}

package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.VirtualTable;
import cz.iocb.sparql.engine.database.VirtualTableDefinition;


class R2RMLLoaderTest
{
    @Test
    void missingEngineSchemaIsAnInternalError() throws Exception
    {
        var config = new SparqlDatabaseConfiguration(null, null, null, false);
        var table = new VirtualTable("test");
        var definition = new VirtualTableDefinition("SELECT 1 AS id");
        assertThrows(IllegalStateException.class, () -> R2RMLTranslator.registerWithEngine("view",
                () -> config.addVirtualTable(table, definition)));
    }


    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "relative/base/", "http://example.com/invalid base/" })
    void invalidProcessorBaseIsRejectedBeforeDatabaseAccess(String baseIri)
    {
        ByteArrayInputStream mapping = new ByteArrayInputStream(new byte[0]);
        R2RMLSyntaxException error = assertThrows(R2RMLSyntaxException.class,
                () -> new R2RMLLoader().load(null, null, mapping, baseIri));
        assertTrue(error.getMessage().startsWith("processor base IRI must be"), error::getMessage);
    }


    @ParameterizedTest
    @ValueSource(strings = { "http://example.com/", "urn:example:base", "https://example.com/kořen/" })
    void validProcessorBasePassesValidation(String baseIri)
    {
        byte[] turtle = "not turtle".getBytes(StandardCharsets.UTF_8);
        ByteArrayInputStream mapping = new ByteArrayInputStream(turtle);
        R2RMLSyntaxException error = assertThrows(R2RMLSyntaxException.class,
                () -> new R2RMLLoader().load(null, null, mapping, baseIri));
        assertTrue(error.getMessage().startsWith("invalid R2RML Turtle:"), error::getMessage);
    }
}

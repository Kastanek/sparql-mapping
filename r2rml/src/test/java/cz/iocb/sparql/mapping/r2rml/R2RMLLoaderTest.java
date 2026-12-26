package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.charset.Charset;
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
    @NullSource
    @ValueSource(strings = { "relative/base/", "http://example.com/invalid base/" })
    void invalidDocumentBaseIsRejectedBeforeDatabaseAccess(String baseIri)
    {
        ByteArrayInputStream mapping = new ByteArrayInputStream(new byte[0]);
        R2RMLSyntaxException error = assertThrows(R2RMLSyntaxException.class,
                () -> new R2RMLLoader().load(null, null, mapping, baseIri, "http://example.com/"));
        assertTrue(error.getMessage().startsWith("document base IRI must be"), error::getMessage);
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


    @ParameterizedTest
    @ValueSource(strings = { "", "@prefix rr: <http://www.w3.org/ns/r2rml#>.\n" })
    void failureToReadTheDocumentReachesTheCaller(String readBefore)
    {
        IOException failure = new IOException("connection reset");
        InputStream broken = new InputStream()
        {
            @Override
            public int read() throws IOException
            {
                throw failure;
            }
        };
        InputStream mapping = new SequenceInputStream(
                new ByteArrayInputStream(readBefore.getBytes(StandardCharsets.UTF_8)), broken);

        assertSame(failure, assertThrows(IOException.class, () -> new R2RMLLoader().load(null, null, mapping)));
    }


    @Test
    void documentThatIsNotUtf8IsRejected()
    {
        byte[] turtle = "<http://ex/s> <http://ex/p> \"Kladská\".".getBytes(Charset.forName("windows-1250"));

        R2RMLSyntaxException error = assertThrows(R2RMLSyntaxException.class,
                () -> new R2RMLLoader().load(null, null, new ByteArrayInputStream(turtle)));
        assertTrue(error.getMessage().contains("not valid UTF-8"), error::getMessage);
    }
}

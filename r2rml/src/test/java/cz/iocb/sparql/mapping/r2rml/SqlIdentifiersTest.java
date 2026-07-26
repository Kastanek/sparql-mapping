package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import cz.iocb.sparql.engine.database.Table;


class SqlIdentifiersTest
{
    @Test
    void parsesDelimitedIdentifiersWithDotsAndEscapedQuotes() throws Exception
    {
        assertEquals(List.of("catalog", "schema.with.dot", "Table \"A\""),
                SqlIdentifiers.parseQualifiedName("catalog.\"schema.with.dot\".\"Table \"\"A\"\"\""));
    }


    @Test
    void parsesSchemaQualifiedTable() throws Exception
    {
        assertEquals(new Table("schema.with.dot", "Table \"A\""),
                R2RMLTranslator.parseTableRef("\"schema.with.dot\".\"Table \"\"A\"\"\""));
    }


    @Test
    void rejectsCatalogBecauseEngineCannotRepresentIt()
    {
        assertThrows(R2RMLUnsupportedException.class, () -> R2RMLTranslator.parseTableRef("cat.schema.table"));
    }


    @Test
    void rejectsQualifiedColumn()
    {
        assertThrows(R2RMLSyntaxException.class, () -> SqlIdentifiers.parseColumnName("table.column"));
    }


    @ParameterizedTest
    @ValueSource(strings = { "\"unclosed", "\"\"", "1table", "a b", "a." })
    void rejectsMalformedIdentifiers(String identifier)
    {
        assertThrows(R2RMLSyntaxException.class, () -> SqlIdentifiers.parseQualifiedName(identifier));
    }
}

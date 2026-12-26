package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;


class SqlIdentifiersTest
{
    @Test
    void parsesDelimitedIdentifiersWithDotsAndEscapedQuotes() throws Exception
    {
        assertEquals(List.of("catalog", "schema.with.dot", "Table \"A\""),
                SqlIdentifiers.parseQualifiedName("catalog.\"schema.with.dot\".\"Table \"\"A\"\"\""));
    }


    @Test
    void foldsRegularIdentifiersButPreservesDelimitedIdentifiers() throws Exception
    {
        assertEquals(List.of("book"), SqlIdentifiers.parseQualifiedName("BOOK"));
        assertEquals(List.of("BOOK"), SqlIdentifiers.parseQualifiedName("\"BOOK\""));
        assertEquals(List.of("t", "book"), SqlIdentifiers.parseQualifiedName("T.BOOK"));
        assertEquals(List.of("T", "BOOK"), SqlIdentifiers.parseQualifiedName("\"T\".\"BOOK\""));
    }


    @Test
    void foldsOnlyAsciiLettersAsPostgreSQLDoes() throws Exception
    {
        assertEquals(List.of("École"), SqlIdentifiers.parseQualifiedName("ÉCOLE"));
    }


    @Test
    void acceptsCoreSqlUnicodeIdentifierParts() throws Exception
    {
        assertEquals(List.of("a\u0301\u203Fb"), SqlIdentifiers.parseQualifiedName("A\u0301\u203FB"));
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

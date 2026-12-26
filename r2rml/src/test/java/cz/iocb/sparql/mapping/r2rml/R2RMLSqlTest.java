package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;


class R2RMLSqlTest
{
    @Test
    void stringConstantsStandForTheirTextWhateverStandardConformingStrings()
    {
        assertEquals("'it''s'::varchar", R2RMLSql.stringLiteral("it's"));
        assertEquals("E'a\\\\b''c'::varchar", R2RMLSql.stringLiteral("a\\b'c"));
    }


    @Test
    void patternsOfLexicalSpacesKeepTheirBackslashes()
    {
        String sql = R2RMLSql.checkedLexical("x", "^\\.$", "http://example.com/dt");

        assertTrue(sql.contains("~ E'^\\\\.$'"), sql);
    }


    @Test
    void dataErrorMessagesAreStringConstants()
    {
        assertEquals("((E'R2RML data error: a \\\\ b: ' || (x))::int4)::varchar", R2RMLSql.dataError("a \\ b", "x"));
    }
}

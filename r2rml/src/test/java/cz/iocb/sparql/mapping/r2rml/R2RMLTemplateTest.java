package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;


class R2RMLTemplateTest
{
    private static final SourceTable TABLE = new DatabaseTable("s", "t");


    @Test
    void escapedBracesAndBackslashAreLiteralText() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("literal\\{brace\\}\\\\tail");

        assertEquals(Optional.empty(), template.singleColumn());
        assertEquals("((E'literal{brace}\\\\tail'::varchar)::varchar COLLATE \"C\")",
                template.toLiteralSql(TABLE, resolver(Map.of())).toString());
    }


    @Test
    void columnFreeTemplateProducesAConstantSqlExpression() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("constant");

        assertEquals(Optional.empty(), template.singleColumn());
        assertEquals("(('constant'::varchar)::varchar COLLATE \"C\")",
                template.toLiteralSql(TABLE, resolver(Map.of())).toString());
    }


    @Test
    void onlyAColumnFreeTemplateHasAConstantText() throws Exception
    {
        assertEquals(Optional.of("a{b}"), R2RMLTemplate.parse("a\\{b\\}").constantText());
        assertEquals(Optional.empty(), R2RMLTemplate.parse("a{b}").constantText());
    }


    @Test
    void repeatedColumnIsUsedTwice() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("{id}-{id}");

        assertEquals(Optional.empty(), template.singleColumn());
        assertEquals("(((\"id\")::varchar || '-'::varchar || (\"id\")::varchar)::varchar COLLATE \"C\")",
                template.toLiteralSql(TABLE, resolver(Map.of("id", "int4"))).toString());
    }


    @Test
    void singleColumnExposesItsFixedPrefixAndSuffix() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("employee/\\{{id}\\}/profile");

        assertEquals(new R2RMLTemplate.SingleColumn("employee/{", "id", "}/profile"),
                template.singleColumn().orElseThrow());
    }


    @Test
    void timestampColumnsUseTheR2rmlLexicalForm() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("{created}");

        String sql = template.toLiteralSql(TABLE, resolver(Map.of("created", "timestamp"))).toString();

        assertTrue(sql.contains("FROM (SELECT to_json(\"created\") #>> '{}' AS r2rml_iso)"), sql);
        assertTrue(sql.endsWith("::varchar COLLATE \"C\")"), sql);
    }


    @Test
    void escapedBraceInAColumnNameIsPartOfTheName() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("http://ex/{\"a\\{b\"}");

        assertEquals("a{b", template.singleColumn().orElseThrow().column());
    }


    @ParameterizedTest
    @ValueSource(strings = { "}", "trailing\\", "{}", "{unclosed", "{a\\b}", "{a{b}", "{\"a{b\"}", "{a\\" })
    void malformedTemplatesAreRejected(String template)
    {
        assertThrows(R2RMLSyntaxException.class, () -> R2RMLTemplate.parse(template));
    }


    private static ColumnTypeResolver resolver(Map<String, String> columns)
    {
        return new ColumnTypeResolver(null, null)
        {
            @Override
            String typeOf(SourceTable table, String column) throws R2RMLSchemaException
            {
                String type = columns.get(column);
                if(type == null)
                    throw new R2RMLSchemaException("unknown column " + column);
                return type;
            }


            @Override
            Column column(SourceTable table, String name) throws R2RMLSchemaException
            {
                return new TableColumn(name, SqlType.of(typeOf(table, name)));
            }
        };
    }
}

package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import cz.iocb.sparql.engine.database.Table;


class R2RMLTemplateTest
{
    private static final Table TABLE = new Table("s", "t");


    @Test
    void escapedBracesAndBackslashAreLiteralText() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("literal\\{brace\\}\\\\tail");

        assertEquals(0, template.columns().size());
        assertEquals("('literal{brace}\\tail'::varchar)::varchar",
                template.toLiteralSql(TABLE, resolver(Map.of())).toString());
    }


    @Test
    void columnFreeTemplateProducesAConstantSqlExpression() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("constant");

        assertEquals(0, template.columns().size());
        assertEquals("('constant'::varchar)::varchar",
                template.toLiteralSql(TABLE, resolver(Map.of())).toString());
    }


    @Test
    void repeatedColumnIsResolvedOnceButUsedTwice() throws Exception
    {
        R2RMLTemplate template = R2RMLTemplate.parse("{id}-{id}");

        assertEquals(List.of("id"), template.columns());
        assertEquals(Optional.empty(), template.singleColumn());
        assertEquals("((\"id\")::varchar || '-'::varchar || (\"id\")::varchar)::varchar",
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

        assertEquals("(replace((\"created\")::varchar, ' ', 'T'))::varchar",
                template.toLiteralSql(TABLE, resolver(Map.of("created", "timestamp"))).toString());
    }


    @ParameterizedTest
    @ValueSource(strings = { "}", "trailing\\", "{}", "{unclosed" })
    void malformedTemplatesAreRejected(String template)
    {
        assertThrows(R2RMLSyntaxException.class, () -> R2RMLTemplate.parse(template));
    }


    private static ColumnTypeResolver resolver(Map<String, String> columns)
    {
        return new ColumnTypeResolver((DataSource) null)
        {
            @Override
            String typeOf(Table table, String column) throws R2RMLSchemaException
            {
                String type = columns.get(column);
                if(type == null)
                    throw new R2RMLSchemaException("unknown column " + column);
                return type;
            }
        };
    }
}

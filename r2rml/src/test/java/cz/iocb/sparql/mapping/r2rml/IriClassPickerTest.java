package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.engine.parser.model.IRI;


class IriClassPickerTest
{
    private static final Table T = new Table("s", "t");
    private static final String BASE = "http://base.example/";


    @Test
    void integerTemplateUsesTypedClassAndOriginalColumn() throws Exception
    {
        IriClassPicker picker = picker(Map.of("empno", "int4"));
        IriClassPicker.IriMapping mapping = picker.pick(T, "http://data.example.com/employee/{EMPNO}");
        IntegerUserIriClass iriClass = assertInstanceOf(IntegerUserIriClass.class, mapping.iriClass());

        assertInstanceOf(TableColumn.class, mapping.columns().get(0));
        assertEquals("\"empno\"", mapping.columns().get(0).toString());
        assertEquals(List.of("integer"), iriClass.getSqlTypes());
        assertTrue(iriClass.match(null, new IRI("http://data.example.com/employee/7369")));
        assertEquals("'7369'::integer",
                iriClass.toColumns(null, new IRI("http://data.example.com/employee/7369")).get(0).toString());
    }


    @Test
    void integerTemplateSupportsRelativePrefixSuffixAndSignedTypeLimits() throws Exception
    {
        IriClassPicker picker = picker(Map.of("id", "int2"));
        IntegerUserIriClass iriClass = assertInstanceOf(IntegerUserIriClass.class,
                picker.pick(T, "people/{ID}/profile").iriClass());

        assertTrue(iriClass.match(null, new IRI(BASE + "people/0/profile")));
        assertTrue(iriClass.match(null, new IRI(BASE + "people/32767/profile")));
        assertTrue(iriClass.match(null, new IRI(BASE + "people/-32768/profile")));
        assertFalse(iriClass.match(null, new IRI(BASE + "people/32768/profile")));
        assertFalse(iriClass.match(null, new IRI(BASE + "people/-32769/profile")));
        assertFalse(iriClass.match(null, new IRI(BASE + "people/01/profile")));
        assertFalse(iriClass.match(null, new IRI(BASE + "people/+1/profile")));
    }


    @Test
    void identicalIntegerShapesShareOneClass() throws Exception
    {
        IriClassPicker picker = picker(Map.of("a", "int8", "b", "int8"));

        assertSame(picker.pick(T, "http://example/{A}").iriClass(),
                picker.pick(T, "http://example/{B}").iriClass());
    }


    @Test
    void templateIsPercentEncodedAndResolved() throws Exception
    {
        IriClassPicker picker = picker(Map.of("name", "varchar"));
        IriClassPicker.IriMapping mapping = picker.pick(T, "people/{NAME}/profile");
        String sql = mapping.columns().get(0).toString();

        assertSame(GeneratedIriClass.INSTANCE, mapping.iriClass());
        assertTrue(sql.contains("regexp_split_to_table((\"name\")::varchar, '')"), sql);
        assertTrue(sql.contains("sparql.encode_for_uri_string(r2rml_char)"), sql);
        assertTrue(sql.contains("'http://base.example/'::varchar"), sql);
        assertTrue(sql.contains("'/profile'::varchar"), sql);
    }


    @Test
    void compoundTemplateIsSupported() throws Exception
    {
        IriClassPicker picker = picker(Map.of("a", "int4", "b", "varchar"));
        String sql = picker.pick(T, "http://example/{A}/x/{B}").columns().get(0).toString();

        assertTrue(sql.contains("regexp_split_to_table((\"a\")::varchar, '')"), sql);
        assertTrue(sql.contains("regexp_split_to_table((\"b\")::varchar, '')"), sql);
    }


    @Test
    void repeatedIntegerPlaceholderUsesCompleteIriFallback() throws Exception
    {
        IriClassPicker.IriMapping mapping = picker(Map.of("a", "int4")).pick(T, "http://example/{A}/{A}");

        assertSame(GeneratedIriClass.INSTANCE, mapping.iriClass());
        assertTrue(mapping.columns().get(0).toString().contains("\"a\""));
    }


    @Test
    void columnIriUsesBaseWithoutPercentEncoding() throws Exception
    {
        IriClassPicker picker = picker(Map.of("isbn", "varchar"));
        String sql = picker.pickForColumn(T, "ISBN").columns().get(0).toString();

        assertTrue(sql.contains("'http://base.example/'::varchar || (\"isbn\")::varchar"), sql);
        assertTrue(!sql.contains("encode_for_uri"), sql);
    }


    @Test
    void delimitedColumnReferenceIsUnquotedForEngine() throws Exception
    {
        IriClassPicker picker = picker(Map.of("A.B", "varchar"));
        String sql = picker.pickForColumn(T, "\"A.B\"").columns().get(0).toString();
        assertTrue(sql.contains("\"A.B\""), sql);
    }


    private static IriClassPicker picker(Map<String, String> columns)
    {
        return new IriClassPicker(new FakeResolver(Map.of(T, columns)), BASE);
    }


    private static final class FakeResolver extends ColumnTypeResolver
    {
        private final Map<Table, Map<String, String>> tables;


        FakeResolver(Map<Table, Map<String, String>> tables)
        {
            super((DataSource) null);
            this.tables = tables;
        }


        @Override
        String typeOf(Table table, String column) throws R2RMLSchemaException
        {
            String type = tables.get(table).get(column);
            if(type == null)
                throw new R2RMLSchemaException("unknown column " + column);
            return type;
        }
    }
}

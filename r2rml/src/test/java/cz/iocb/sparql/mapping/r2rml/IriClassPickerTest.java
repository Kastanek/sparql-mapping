package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.database.Table;


class IriClassPickerTest
{
    private static final Table T = new Table("s", "t");
    private static final String BASE = "http://base.example/";


    @Test
    void templateIsPercentEncodedAndResolved() throws Exception
    {
        IriClassPicker picker = picker(Map.of("NAME", "varchar"));
        IriClassPicker.IriMapping mapping = picker.pick(T, "people/{NAME}/profile");
        String sql = mapping.columns().get(0).toString();

        assertSame(GeneratedIriClass.INSTANCE, mapping.iriClass());
        assertTrue(sql.contains("regexp_split_to_table((\"NAME\")::varchar, '')"), sql);
        assertTrue(sql.contains("sparql.encode_for_uri_string(r2rml_char)"), sql);
        assertTrue(sql.contains("'http://base.example/'::varchar"), sql);
        assertTrue(sql.contains("'/profile'::varchar"), sql);
    }


    @Test
    void compoundTemplateIsSupported() throws Exception
    {
        IriClassPicker picker = picker(Map.of("A", "int4", "B", "varchar"));
        String sql = picker.pick(T, "http://example/{A}/x/{B}").columns().get(0).toString();

        assertTrue(sql.contains("regexp_split_to_table((\"A\")::varchar, '')"), sql);
        assertTrue(sql.contains("regexp_split_to_table((\"B\")::varchar, '')"), sql);
    }


    @Test
    void columnIriUsesBaseWithoutPercentEncoding() throws Exception
    {
        IriClassPicker picker = picker(Map.of("ISBN", "varchar"));
        String sql = picker.pickForColumn(T, "ISBN").columns().get(0).toString();

        assertTrue(sql.contains("'http://base.example/'::varchar || (\"ISBN\")::varchar"), sql);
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

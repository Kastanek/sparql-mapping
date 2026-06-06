package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.engine.mapping.classes.StringUserIriClass;
import cz.iocb.sparql.engine.mapping.classes.UserIriClass;


class IriClassPickerTest
{
    private static final Table T = new Table("s", "t");


    @Test
    void pickForColumnInteger() throws Exception
    {
        IriClassPicker p = new IriClassPicker(new FakeResolver(Map.of(T, Map.of("ID", "int4"))));
        UserIriClass cls = p.pickForColumn(T, "ID");
        assertInstanceOf(IntegerUserIriClass.class, cls);
        assertEquals("r2rml:s.t:col:ID", cls.getName());
    }


    @Test
    void pickForColumnString() throws Exception
    {
        IriClassPicker p = new IriClassPicker(new FakeResolver(Map.of(T, Map.of("ISBN", "varchar"))));
        UserIriClass cls = p.pickForColumn(T, "ISBN");
        assertInstanceOf(StringUserIriClass.class, cls);
        assertEquals("r2rml:s.t:col:ISBN", cls.getName());
    }


    @Test
    void pickForColumnMemoised() throws Exception
    {
        IriClassPicker p = new IriClassPicker(new FakeResolver(Map.of(T, Map.of("ID", "int4"))));
        UserIriClass a = p.pickForColumn(T, "ID");
        UserIriClass b = p.pickForColumn(T, "ID");
        assertEquals(a, b);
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
            return tables.get(table).get(column);
        }
    }
}

package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.util.HashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.DateConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;


/**
 * Verifies the decision tree in {@link LiteralClassPicker}: language wins,
 * then explicit datatype, then natural mapping from the SQL TYPE_NAME.
 */
class LiteralClassPickerTest
{
    private static final Table T = new Table("s", "t");


    @Test
    void naturalMappingPerType() throws Exception
    {
        Map<String, String> cols = new HashMap<>();
        cols.put("i2", "int2");
        cols.put("i4", "int4");
        cols.put("i8", "int8");
        cols.put("num", "numeric");
        cols.put("dec", "decimal");
        cols.put("f4", "float4");
        cols.put("f8", "float8");
        cols.put("b", "bool");
        cols.put("v", "varchar");

        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        assertSame(BuiltinClasses.xsdShort, p.pick(T, "i2", null, null));
        assertSame(BuiltinClasses.xsdInt, p.pick(T, "i4", null, null));
        assertSame(BuiltinClasses.xsdLong, p.pick(T, "i8", null, null));
        assertSame(BuiltinClasses.xsdDecimal, p.pick(T, "num", null, null));
        assertSame(BuiltinClasses.xsdDecimal, p.pick(T, "dec", null, null));
        assertSame(BuiltinClasses.xsdFloat, p.pick(T, "f4", null, null));
        assertSame(BuiltinClasses.xsdDouble, p.pick(T, "f8", null, null));
        assertSame(BuiltinClasses.xsdBoolean, p.pick(T, "b", null, null));
        assertSame(BuiltinClasses.xsdString, p.pick(T, "v", null, null));
    }


    @Test
    void dateColumnMapsToDateConstantZoneClass() throws Exception
    {
        Map<String, String> cols = Map.of("d", "date");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        LiteralClass cls = p.pick(T, "d", null, null);
        assertSame(DateConstantZoneClass.get(Integer.MIN_VALUE), cls);
    }


    @Test
    void timestampColumnsStillRejected()
    {
        Map<String, String> cols = Map.of("ts", "timestamp", "tstz", "timestamptz");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        assertThrows(R2RMLUnsupportedException.class, () -> p.pick(T, "ts", null, null));
        assertThrows(R2RMLUnsupportedException.class, () -> p.pick(T, "tstz", null, null));
    }


    @Test
    void explicitIntegerOnInt4UsesNativeClass() throws Exception
    {
        Map<String, String> cols = Map.of("i4", "int4");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        // xsd:integer on int4 is accepted but yields xsdInt — the engine's
        // xsdInteger class is backed by decimal storage and would mismatch.
        assertSame(BuiltinClasses.xsdInt, p.pick(T, "i4", "http://www.w3.org/2001/XMLSchema#integer", null));
    }


    @Test
    void explicitDecimalOnNumericColumn() throws Exception
    {
        Map<String, String> cols = Map.of("num", "numeric");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        // xsd:decimal on a numeric column is honoured.
        assertSame(BuiltinClasses.xsdDecimal, p.pick(T, "num", "http://www.w3.org/2001/XMLSchema#decimal", null));
    }


    @Test
    void explicitDecimalOnInt4Rejected()
    {
        Map<String, String> cols = Map.of("i4", "int4");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        // xsd:decimal on an integer column has no engine bridge: xsdDecimal reads
        // a BigDecimal and would throw a ClassCastException on an int column at
        // query time, so the loader must reject it up front.
        assertThrows(R2RMLUnsupportedException.class,
                () -> p.pick(T, "i4", "http://www.w3.org/2001/XMLSchema#decimal", null));
    }


    @Test
    void explicitDatatypeIncompatibleWithSqlTypeRejected()
    {
        Map<String, String> cols = Map.of("v", "varchar");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        // xsd:boolean on a varchar column has no SQL bridge in the engine.
        assertThrows(R2RMLUnsupportedException.class,
                () -> p.pick(T, "v", "http://www.w3.org/2001/XMLSchema#boolean", null));
    }


    @Test
    void languageShortCircuitsBeforeDatatype() throws Exception
    {
        Map<String, String> cols = Map.of("v", "varchar");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        LiteralClass cls = p.pick(T, "v", null, "en");
        assertEquals(LangStringConstantTagClass.get("en"), cls);
    }


    @Test
    void unmappedDatatypeRejected()
    {
        Map<String, String> cols = Map.of("v", "varchar");
        LiteralClassPicker p = new LiteralClassPicker(new FakeResolver(Map.of(T, cols)));

        assertThrows(R2RMLUnsupportedException.class,
                () -> p.pick(T, "v", "http://www.w3.org/2001/XMLSchema#gYear", null));
    }


    /**
     * In-memory {@link ColumnTypeResolver} so picker tests don't need a JDBC
     * connection. {@code DataSource} stays null — it's never dereferenced
     * because {@link #typeOf} bypasses the cache load by reading our fixed map
     * directly. Reading from the actual cache field would require reflection;
     * extending the class and overriding {@code typeOf} is simpler.
     */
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
            Map<String, String> cols = tables.get(table);
            if(cols == null)
                throw new R2RMLSchemaException("unknown table " + table);
            String t = cols.get(column);
            if(t == null)
                throw new R2RMLSchemaException("unknown column " + column);
            return t;
        }
    }
}

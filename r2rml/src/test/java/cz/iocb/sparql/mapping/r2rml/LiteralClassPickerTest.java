package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.DateConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.DateTimeConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.UserLiteralClass;


class LiteralClassPickerTest
{
    private static final Table T = new Table("s", "t");


    @Test
    void naturalMappingUsesR2RMLDatatypes() throws Exception
    {
        Map<String, String> cols = new HashMap<>();
        cols.put("i2", "int2");
        cols.put("i4", "int4");
        cols.put("i8", "int8");
        cols.put("num", "numeric");
        cols.put("f4", "float4");
        cols.put("f8", "float8");
        cols.put("b", "bool");
        cols.put("v", "varchar");

        LiteralClassPicker picker = picker(cols);

        assertSame(BuiltinClasses.xsdInteger, picker.pick(T, "i2", null, null));
        assertSame(BuiltinClasses.xsdInteger, picker.pick(T, "i4", null, null));
        assertSame(BuiltinClasses.xsdInteger, picker.pick(T, "i8", null, null));
        assertSame(BuiltinClasses.xsdDecimal, picker.pick(T, "num", null, null));
        assertSame(BuiltinClasses.xsdDouble, picker.pick(T, "f4", null, null));
        assertSame(BuiltinClasses.xsdDouble, picker.pick(T, "f8", null, null));
        assertSame(BuiltinClasses.xsdBoolean, picker.pick(T, "b", null, null));
        assertSame(BuiltinClasses.xsdString, picker.pick(T, "v", null, null));
    }


    @Test
    void naturalIntegerAndRealMappingsInjectRequiredCasts() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4", "f4", "float4"));

        assertEquals("(\"i4\")::decimal", picker.pickMapping(T, "i4", null, null).columns().get(0).toString());
        assertEquals("(\"f4\")::float8", picker.pickMapping(T, "f4", null, null).columns().get(0).toString());
    }


    @Test
    void dateAndTimestampNaturalMappingsAreRepresented() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("d", "date", "ts", "timestamp", "tstz", "timestamptz"));

        assertSame(DateConstantZoneClass.get(Integer.MIN_VALUE), picker.pick(T, "d", null, null));
        assertSame(DateTimeConstantZoneClass.get(Integer.MIN_VALUE), picker.pick(T, "ts", null, null));
        assertSame(DateTimeConstantZoneClass.get(0), picker.pick(T, "tstz", null, null));
        assertEquals("(\"ts\" AT TIME ZONE 'UTC')",
                picker.pickMapping(T, "ts", null, null).columns().get(0).toString());
    }


    @Test
    void explicitDatatypeIsPreservedWithCast() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4"));

        LiteralClassPicker.LiteralMapping integer = picker.pickMapping(T, "i4",
                "http://www.w3.org/2001/XMLSchema#integer", null);
        assertSame(BuiltinClasses.xsdInteger, integer.literalClass());
        assertEquals("(\"i4\")::decimal", integer.columns().get(0).toString());

        LiteralClassPicker.LiteralMapping decimal = picker.pickMapping(T, "i4",
                "http://www.w3.org/2001/XMLSchema#decimal", null);
        assertInstanceOf(LexicalLiteralClass.class, decimal.literalClass());
        assertSame(BuiltinClasses.xsdDecimal, decimal.literalClass().getGeneralClass());
        assertEquals(2, decimal.columns().size());
        assertTrue(decimal.columns().get(0).toString().contains("R2RML data error"));
        assertTrue(decimal.columns().get(0).toString().contains("\"i4\""));
        assertTrue(decimal.columns().get(1).toString().contains("::decimal"));

        LiteralClassPicker.LiteralMapping string = picker.pickMapping(T, "i4",
                "http://www.w3.org/2001/XMLSchema#string", null);
        assertSame(BuiltinClasses.xsdString, string.literalClass());
        assertEquals("((\"i4\")::varchar)::varchar", string.columns().get(0).toString());
    }


    @Test
    void stringOverrideKeepsTheNaturalLexicalFormOfATimestamp() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("ts", "timestamp"));

        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "ts",
                "http://www.w3.org/2001/XMLSchema#string", null);

        assertSame(BuiltinClasses.xsdString, mapping.literalClass());
        assertEquals("(replace((\"ts\")::varchar, ' ', 'T'))::varchar", mapping.columns().get(0).toString());
    }


    @Test
    void integerOverrideOnAFractionalSourceRaisesADataError() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("num", "numeric"));

        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "num",
                "http://www.w3.org/2001/XMLSchema#integer", null);

        assertInstanceOf(LexicalLiteralClass.class, mapping.literalClass());
        assertSame(BuiltinClasses.xsdInteger, mapping.literalClass().getGeneralClass());
        assertTrue(mapping.columns().get(0).toString().contains("R2RML data error"));
        assertEquals(2, mapping.columns().size());
    }


    @Test
    void datatypesOutsideTheBuiltinSetUseAUserLiteralClass() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4"));

        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "i4",
                "http://www.w3.org/2001/XMLSchema#positiveInteger", null);

        assertInstanceOf(UserLiteralClass.class, mapping.literalClass());
        assertEquals("http://www.w3.org/2001/XMLSchema#positiveInteger",
                mapping.literalClass().getTypeIri().getValue());
        assertEquals("((\"i4\")::varchar)::varchar", mapping.columns().get(0).toString());
        assertEquals(1, picker.userDataTypes().size());
    }


    @Test
    void explicitDateTimeUsesTheSourceTimezoneSemantics() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("ts", "timestamp", "tstz", "timestamptz"));
        String dateTime = "http://www.w3.org/2001/XMLSchema#dateTime";

        LiteralClassPicker.LiteralMapping timestamp = picker.pickMapping(T, "ts", dateTime, null);
        assertSame(DateTimeConstantZoneClass.get(Integer.MIN_VALUE), timestamp.literalClass());
        assertEquals("(\"ts\" AT TIME ZONE 'UTC')", timestamp.columns().get(0).toString());

        LiteralClassPicker.LiteralMapping timestampWithZone = picker.pickMapping(T, "tstz", dateTime, null);
        assertSame(DateTimeConstantZoneClass.get(0), timestampWithZone.literalClass());
        assertEquals("\"tstz\"", timestampWithZone.columns().get(0).toString());
    }


    @Test
    void timeTypesAreRejectedUntilTheEngineHasAnXsdTimeClass()
    {
        assertThrows(R2RMLUnsupportedException.class, () -> LiteralClassPicker.naturalMapping("time"));
        assertThrows(R2RMLUnsupportedException.class, () -> LiteralClassPicker.naturalMapping("timetz"));
    }


    @Test
    void languageMappingUsesNaturalLexicalString() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4"));
        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "i4", null, "en");

        assertEquals(LangStringConstantTagClass.get("en"), mapping.literalClass());
        assertEquals("((\"i4\")::varchar)::varchar", mapping.columns().get(0).toString());
    }


    @Test
    void aDatatypeTheEngineDoesNotKnowIsStillUsable() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("v", "varchar"));

        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "v",
                "http://www.w3.org/2001/XMLSchema#gYear", null);

        assertInstanceOf(UserLiteralClass.class, mapping.literalClass());
        assertEquals("http://www.w3.org/2001/XMLSchema#gYear", mapping.literalClass().getTypeIri().getValue());
        assertEquals("\"v\"", mapping.columns().get(0).toString());
    }


    @Test
    void builtInOverridePreservesLexicalFormAndNativeQuerySemantics() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("v", "varchar"));
        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "v",
                "http://www.w3.org/2001/XMLSchema#integer", null);

        assertInstanceOf(LexicalLiteralClass.class, mapping.literalClass());
        assertSame(BuiltinClasses.xsdInteger, mapping.literalClass().getGeneralClass());
        assertEquals(2, mapping.columns().size());
        assertTrue(mapping.columns().get(0).toString().contains("\"v\""));
        assertTrue(mapping.columns().get(0).toString().contains("R2RML data error"));
        assertTrue(mapping.columns().get(1).toString().contains("::decimal"));
    }


    @Test
    void incompatibleTimestampToDateOverrideRaisesInsteadOfDroppingTime() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("ts", "timestamp"));
        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "ts",
                "http://www.w3.org/2001/XMLSchema#date", null);

        assertInstanceOf(LexicalLiteralClass.class, mapping.literalClass());
        assertSame(BuiltinClasses.xsdDate, mapping.literalClass().getGeneralClass());
        assertTrue(mapping.columns().get(0).toString().contains("R2RML data error"));
        assertTrue(mapping.columns().stream().noneMatch(c -> c.toString().equals("(\"ts\")::date")));
    }


    @Test
    void timeHexBinaryAndBooleanOverridesValidateTheirExactLexicalSpaces() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("v", "varchar"));

        for(String datatype : List.of("time", "hexBinary", "boolean"))
        {
            LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "v",
                    "http://www.w3.org/2001/XMLSchema#" + datatype, null);
            assertTrue(mapping.columns().get(0).toString().contains("R2RML data error"), datatype);
        }
    }


    private static LiteralClassPicker picker(Map<String, String> columns)
    {
        return new LiteralClassPicker(new FakeResolver(Map.of(T, columns)));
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
            Map<String, String> cols = tables.get(table);
            if(cols == null || !cols.containsKey(column))
                throw new R2RMLSchemaException("unknown column " + column);
            return cols.get(column);
        }
    }
}

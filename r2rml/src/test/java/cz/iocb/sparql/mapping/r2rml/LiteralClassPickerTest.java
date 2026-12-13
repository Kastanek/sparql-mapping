package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.ValueColumn;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.DateInZoneClass;
import cz.iocb.sparql.engine.mapping.classes.DateTimeInZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringWithTagClass;
import cz.iocb.sparql.engine.mapping.classes.ResourceClass;
import cz.iocb.sparql.engine.mapping.datatypes.Datatype;
import cz.iocb.sparql.engine.rdf.Iri;


class LiteralClassPickerTest
{
    private static final SourceTable T = new DatabaseTable("s", "t");
    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";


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

        assertSame(BuiltinClasses.xsdInteger, classOf(picker, "i2", null));
        assertSame(BuiltinClasses.xsdInteger, classOf(picker, "i4", null));
        assertSame(BuiltinClasses.xsdInteger, classOf(picker, "i8", null));
        assertSame(BuiltinClasses.xsdDecimal, classOf(picker, "num", null));
        assertSame(BuiltinClasses.xsdDouble, classOf(picker, "f4", null));
        assertSame(BuiltinClasses.xsdDouble, classOf(picker, "f8", null));
        assertSame(BuiltinClasses.xsdBoolean, classOf(picker, "b", null));
        assertSame(BuiltinClasses.xsdString, classOf(picker, "v", null));
    }


    @Test
    void naturalIntegerAndRealMappingsInjectRequiredCasts() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4", "f4", "float4", "num", "numeric"));

        assertEquals("(\"i4\")::numeric", sql(picker, "i4", null, 0));
        assertEquals("((\"f4\")::varchar)::float8", sql(picker, "f4", null, 0));
        assertEquals("\"num\"", sql(picker, "num", null, 0));
    }


    @Test
    void dateAndTimestampNaturalMappingsAreRepresented() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("d", "date", "ts", "timestamp", "tstz", "timestamptz"));

        assertSame(DateInZoneClass.get(Integer.MIN_VALUE), classOf(picker, "d", null));
        assertSame(DateTimeInZoneClass.get(Integer.MIN_VALUE), classOf(picker, "ts", null));
        assertSame(DateTimeInZoneClass.get(0), classOf(picker, "tstz", null));
        assertEquals("(\"ts\" AT TIME ZONE 'UTC')::timestamptz", sql(picker, "ts", null, 0));
        assertEquals("\"tstz\"", sql(picker, "tstz", null, 0));
    }


    @Test
    void overrideToTheNaturalDatatypeKeepsTheNaturalMapping() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4", "ts", "timestamp"));

        assertSame(BuiltinClasses.xsdInteger, classOf(picker, "i4", XSD + "integer"));
        assertEquals("(\"i4\")::numeric", sql(picker, "i4", XSD + "integer", 0));
        assertSame(DateTimeInZoneClass.get(Integer.MIN_VALUE), classOf(picker, "ts", XSD + "dateTime"));
    }


    @Test
    void matchingNativeSqlTypesUseDedicatedBuiltinClasses() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i2", "int2", "i4", "int4", "i8", "int8", "num", "numeric",
                "f4", "float4", "f8", "float8", "b", "bool"));

        assertSame(BuiltinClasses.xsdShort, classOf(picker, "i2", XSD + "short"));
        assertSame(BuiltinClasses.xsdInt, classOf(picker, "i4", XSD + "int"));
        assertSame(BuiltinClasses.xsdLong, classOf(picker, "i8", XSD + "long"));
        assertSame(BuiltinClasses.xsdDecimal, classOf(picker, "num", XSD + "decimal"));
        assertSame(BuiltinClasses.xsdFloat, classOf(picker, "f4", XSD + "float"));
        assertSame(BuiltinClasses.xsdDouble, classOf(picker, "f8", XSD + "double"));
        assertSame(BuiltinClasses.xsdBoolean, classOf(picker, "b", XSD + "boolean"));
        assertEquals("\"i2\"", sql(picker, "i2", XSD + "short", 0));
    }


    @Test
    void stringOverrideKeepsTheNaturalLexicalForm() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("ts", "timestamp", "v", "varchar", "t", "text"));

        assertSame(BuiltinClasses.xsdString, classOf(picker, "ts", XSD + "string"));
        assertTrue(sql(picker, "ts", XSD + "string", 0).contains("to_json(\"ts\") #>> '{}'"));
        assertEquals("\"v\"", sql(picker, "v", XSD + "string", 0));
        assertEquals("((\"t\")::varchar COLLATE \"C\")", sql(picker, "t", null, 0));
    }


    @Test
    void overridesThatConvertTheLexicalFormCheckIt() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("v", "varchar", "num", "numeric", "ts", "timestamp", "i4",
                "int4"));

        for(String column : List.of("v", "num", "i4"))
        {
            assertSame(BuiltinClasses.box, classOf(picker, column, XSD + "positiveInteger"));
            String sql = sql(picker, column, XSD + "positiveInteger", 0);
            assertTrue(sql.contains("sparql.cast_as_positiveinteger_from_string(r2rml_lexical)"), sql);
            assertTrue(sql.contains("sparql.strdt_string(r2rml_lexical, '" + XSD + "positiveInteger'::varchar)"),
                    sql);
            assertTrue(sql.contains("R2RML data error"), sql);
        }

        assertSame(BuiltinClasses.box, classOf(picker, "num", XSD + "integer"));
        assertSame(BuiltinClasses.box, classOf(picker, "ts", XSD + "date"));
        assertTrue(sql(picker, "ts", XSD + "date", 0).contains("sparql.cast_as_date_from_string"));
        assertTrue(sql(picker, "v", XSD + "dateTime", 0).contains("sparql.cast_as_datetime_from_string"));
    }


    @Test
    void datatypesWithoutAnEngineClassKeepTheirLexicalFormAndIri() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("v", "varchar", "i4", "int4"));

        for(String datatype : List.of(XSD + "time", XSD + "hexBinary", XSD + "gYear", "http://example.com/dt"))
        {
            LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "v", datatype, null);
            assertSame(BuiltinClasses.unsupportedType, mapping.resourceClass());
            assertEquals(datatype, ((ValueColumn) mapping.columns().get(1)).getValue());
        }

        // the lexical spaces of the natural mappings are checked, others are not
        assertTrue(sql(picker, "v", XSD + "hexBinary", 0).contains("R2RML data error"));
        assertTrue(sql(picker, "v", XSD + "time", 0).contains("R2RML data error"));
        assertEquals("\"v\"", sql(picker, "v", XSD + "gYear", 0));
        assertEquals("\"v\"", sql(picker, "v", "http://example.com/dt", 0));

        assertSame(BuiltinClasses.unsupportedType, classOf(picker, "i4", "http://example.com/dt"));
    }


    @Test
    void timeAndBinaryNaturalMappingsKeepTheirXsdDatatype() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("t", "time", "tz", "timetz", "bin", "bytea"));

        for(String column : List.of("t", "tz", "bin"))
            assertSame(BuiltinClasses.unsupportedType, classOf(picker, column, null));

        assertEquals(XSD + "time", ((ValueColumn) column(picker, "t", null, 1)).getValue());
        assertEquals(XSD + "time", ((ValueColumn) column(picker, "tz", null, 1)).getValue());
        assertEquals(XSD + "hexBinary", ((ValueColumn) column(picker, "bin", null, 1)).getValue());
        assertTrue(sql(picker, "tz", null, 0).contains("regexp_replace"));
        assertTrue(sql(picker, "bin", null, 0).contains("upper(encode(\"bin\", 'hex'))"));
    }


    @Test
    void languageMappingUsesNaturalLexicalString() throws Exception
    {
        LiteralClassPicker picker = picker(Map.of("i4", "int4"));
        LiteralClassPicker.LiteralMapping mapping = picker.pickMapping(T, "i4", null, "en-US");

        assertEquals(LangStringWithTagClass.get("en-us"), mapping.resourceClass());
        assertEquals("(((\"i4\")::varchar)::varchar COLLATE \"C\")", mapping.columns().get(0).toString());
    }


    @Test
    void languageStringDatatypesNeedRrLanguage()
    {
        LiteralClassPicker picker = picker(Map.of("v", "varchar"));

        assertThrows(R2RMLUnsupportedException.class, () -> picker.pickMapping(T, "v",
                "http://www.w3.org/1999/02/22-rdf-syntax-ns#langString", null));
    }


    private static ResourceClass classOf(LiteralClassPicker picker, String column, String datatype)
            throws Exception
    {
        return picker.pickMapping(T, column, datatype, null).resourceClass();
    }


    private static cz.iocb.sparql.engine.database.Column column(LiteralClassPicker picker, String column,
            String datatype, int index) throws Exception
    {
        return picker.pickMapping(T, column, datatype, null).columns().get(index);
    }


    private static String sql(LiteralClassPicker picker, String column, String datatype, int index)
            throws Exception
    {
        return column(picker, column, datatype, index).toString();
    }


    @Test
    void columnFreeTemplatesAreCheckedAsATemplateOfAColumnWouldBe() throws Exception
    {
        SparqlDatabaseConfiguration config = new SparqlDatabaseConfiguration(null, null, null, false);
        Datatype integer = config.getDatatype(new Iri(XSD + "integer"));

        LiteralClassPicker.checkConstantTemplate(integer, "5", "5", XSD + "integer");
        LiteralClassPicker.checkConstantTemplate(null, "10:00:00", "10:00:00", XSD + "time");
        LiteralClassPicker.checkConstantTemplate(null, "x", "x", "http://example.com/custom");
        LiteralClassPicker.checkConstantTemplate(null, "x", "x", null);

        assertThrows(R2RMLSyntaxException.class,
                () -> LiteralClassPicker.checkConstantTemplate(integer, "x", "x", XSD + "integer"));
        assertThrows(R2RMLSyntaxException.class,
                () -> LiteralClassPicker.checkConstantTemplate(null, "25:00:00", "25:00:00", XSD + "time"));
        assertThrows(R2RMLUnsupportedException.class, () -> LiteralClassPicker.checkConstantTemplate(null, "x", "x",
                "http://www.w3.org/1999/02/22-rdf-syntax-ns#langString"));
    }


    private static LiteralClassPicker picker(Map<String, String> columns)
    {
        return new LiteralClassPicker(new FakeResolver(Map.of(T, columns)));
    }


    static final class FakeResolver extends ColumnTypeResolver
    {
        private final Map<SourceTable, Map<String, String>> tables;


        FakeResolver(Map<SourceTable, Map<String, String>> tables)
        {
            super(null, null);
            this.tables = tables;
        }


        @Override
        String typeOf(SourceTable table, String column) throws R2RMLSchemaException
        {
            Map<String, String> cols = tables.get(table);
            if(cols == null || !cols.containsKey(column))
                throw new R2RMLSchemaException("unknown column " + column);
            return cols.get(column);
        }


        @Override
        Column column(SourceTable table, String name) throws R2RMLSchemaException
        {
            return new TableColumn(name, SqlType.of(typeOf(table, name)));
        }
    }
}

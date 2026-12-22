package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.ValueColumn;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.engine.rdf.Iri;


class IriClassPickerTest
{
    private static final SourceTable T = new DatabaseTable("s", "t");
    private static final String BASE = "http://base.example/";

    private SparqlDatabaseConfiguration config;


    @BeforeEach
    void createConfiguration() throws Exception
    {
        config = new SparqlDatabaseConfiguration(null, null, null, false);
    }


    @Test
    void integerTemplateUsesTypedClassAndOriginalColumn() throws Exception
    {
        IriClassPicker picker = picker(Map.of("empno", "int4"));
        IriClassPicker.IriMapping mapping = picker.pick(config, T, "http://data.example.com/employee/{EMPNO}");
        IntegerUserIriClass iriClass = assertInstanceOf(IntegerUserIriClass.class, mapping.iriClass());

        assertInstanceOf(TableColumn.class, mapping.columns().get(0));
        assertEquals("\"empno\"", mapping.columns().get(0).toString());
        assertEquals(List.of(SqlType.INT4), iriClass.getSqlTypes());
        assertSame(iriClass, config.getIriClass(iriClass.getResourceName()));
        assertTrue(iriClass.match(null, new Iri("http://data.example.com/employee/7369")));
        assertEquals("7369", ((ValueColumn) iriClass.toColumns(null,
                new Iri("http://data.example.com/employee/7369")).get(0)).getValue());
    }


    @Test
    void integerTemplateSupportsRelativePrefixSuffixAndSignedTypeLimits() throws Exception
    {
        IriClassPicker picker = picker(Map.of("id", "int2"));
        IntegerUserIriClass iriClass = assertInstanceOf(IntegerUserIriClass.class,
                picker.pick(config, T, "people/{ID}/profile").iriClass());

        assertTrue(iriClass.match(null, new Iri(BASE + "people/0/profile")));
        assertTrue(iriClass.match(null, new Iri(BASE + "people/32767/profile")));
        assertTrue(iriClass.match(null, new Iri(BASE + "people/-32768/profile")));
        assertFalse(iriClass.match(null, new Iri(BASE + "people/32768/profile")));
        assertFalse(iriClass.match(null, new Iri(BASE + "people/-32769/profile")));
        assertFalse(iriClass.match(null, new Iri(BASE + "people/01/profile")));
        assertFalse(iriClass.match(null, new Iri(BASE + "people/+1/profile")));
    }


    @Test
    void integerTemplateWithAFragmentOrAnyValidSchemeKeepsTheTypedClass() throws Exception
    {
        IriClassPicker picker = picker(Map.of("id", "int4"));

        for(String prefix : List.of("http://example/item#", "http://example/doc#part-", "urn:x:", "urn:uuid:"))
        {
            IriClassPicker.IriMapping mapping = picker.pick(config, T, prefix + "{id}");
            IntegerUserIriClass iriClass = assertInstanceOf(IntegerUserIriClass.class, mapping.iriClass(), prefix);

            assertInstanceOf(TableColumn.class, mapping.columns().get(0));
            assertEquals("5", ((ValueColumn) iriClass.toColumns(null, new Iri(prefix + "5")).get(0)).getValue());
        }
    }


    @Test
    void engineRejectionKeepsTheOriginalCause() throws Exception
    {
        // Independent pickers assign the same first class name to different templates.
        picker(Map.of("id", "int4")).pick(config, T, "http://example/a/{id}");
        IriClassPicker second = picker(Map.of("id", "int4"));
        var error = assertThrows(R2RMLUnsupportedException.class,
                () -> second.pick(config, T, "http://example/b/{id}"));
        assertInstanceOf(IllegalArgumentException.class, error.getCause());
        assertTrue(error.getMessage().contains("IRI class"), error::getMessage);
    }


    @Test
    void identicalIntegerShapesShareOneClass() throws Exception
    {
        IriClassPicker picker = picker(Map.of("a", "int8", "b", "int8"));

        assertSame(picker.pick(config, T, "http://example/{A}").iriClass(),
                picker.pick(config, T, "http://example/{B}").iriClass());
    }


    @Test
    void integerClassesThatMayShareIrisAreDeclaredOverlapping() throws Exception
    {
        IriClassPicker picker = picker(Map.of("a", "int4", "b", "int8", "c", "int4", "d", "int4"));

        IntegerUserIriClass a = (IntegerUserIriClass) picker.pick(config, T, "http://example/a{A}").iriClass();
        IntegerUserIriClass b = (IntegerUserIriClass) picker.pick(config, T, "http://example/a{B}").iriClass();
        IntegerUserIriClass c = (IntegerUserIriClass) picker.pick(config, T, "http://example/a1{C}").iriClass();
        IntegerUserIriClass d = (IntegerUserIriClass) picker.pick(config, T, "http://example/b{D}").iriClass();

        assertNotSame(a, b);
        assertTrue(config.mayOverlap(a, b), "same template, different SQL types");
        assertTrue(config.mayOverlap(a, c), "prefix a1 extends prefix a");
        assertTrue(config.mayOverlap(b, c));
        assertFalse(config.mayOverlap(a, d), "prefixes a and b are disjoint");
        assertFalse(config.mayOverlap(c, d));
    }


    @Test
    void templateIsPercentEncodedResolvedAndChecked() throws Exception
    {
        IriClassPicker picker = picker(Map.of("name", "varchar"));
        IriClassPicker.IriMapping mapping = picker.pick(config, T, "people/{NAME}/profile");
        String sql = mapping.columns().get(0).toString();

        assertSame(BuiltinClasses.iri, mapping.iriClass());
        assertTrue(sql.contains("regexp_split_to_table((\"name\")::varchar, '')"), sql);
        assertTrue(sql.contains("sparql.encode_for_uri_string(r2rml_char)"), sql);
        assertTrue(sql.contains("'http://base.example/'::varchar"), sql);
        assertTrue(sql.contains("'/profile'::varchar"), sql);
        assertTrue(sql.contains("sparql.iri_string(''::varchar, r2rml_iri) IS NOT NULL"), sql);
        assertTrue(sql.contains("R2RML data error: generated IRI is not valid"), sql);
    }


    @Test
    void compoundTemplateIsSupported() throws Exception
    {
        IriClassPicker picker = picker(Map.of("a", "int4", "b", "varchar"));
        String sql = picker.pick(config, T, "http://example/{A}/x/{B}").columns().get(0).toString();

        assertTrue(sql.contains("regexp_split_to_table((\"a\")::varchar, '')"), sql);
        assertTrue(sql.contains("regexp_split_to_table((\"b\")::varchar, '')"), sql);
    }


    @Test
    void repeatedIntegerPlaceholderUsesCompleteIriFallback() throws Exception
    {
        IriClassPicker.IriMapping mapping = picker(Map.of("a", "int4")).pick(config, T, "http://example/{A}/{A}");

        assertSame(BuiltinClasses.iri, mapping.iriClass());
        assertTrue(mapping.columns().get(0).toString().contains("\"a\""));
    }


    @Test
    void integerTemplateWithAnInvalidFixedTextUsesTheCheckedFallback() throws Exception
    {
        IriClassPicker.IriMapping mapping = picker(Map.of("a", "int4")).pick(config, T, "http://example/a b/{A}");

        assertSame(BuiltinClasses.iri, mapping.iriClass());
        assertTrue(mapping.columns().get(0).toString().contains("R2RML data error"));
    }


    @Test
    void columnIriUsesBaseWithoutPercentEncoding() throws Exception
    {
        IriClassPicker picker = picker(Map.of("isbn", "varchar"));
        String sql = picker.pickForColumn(T, "ISBN").columns().get(0).toString();

        assertTrue(sql.contains("'http://base.example/'::varchar || r2rml_value"), sql);
        assertTrue(sql.contains("((\"isbn\")::varchar)::varchar AS r2rml_value"), sql);
        assertTrue(!sql.contains("encode_for_uri"), sql);
    }


    @Test
    void delimitedColumnReferenceIsUnquotedForEngine() throws Exception
    {
        IriClassPicker picker = picker(Map.of("A.B", "varchar"));
        String sql = picker.pickForColumn(T, "\"A.B\"").columns().get(0).toString();
        assertTrue(sql.contains("\"A.B\""), sql);
    }


    @Test
    void columnFreeTemplateIsResolvedAndCheckedWhenLoaded() throws Exception
    {
        IriClassPicker picker = picker(Map.of());

        assertEquals("http://ex/a", picker.constantIri("http://ex/a", "http://ex/a"));
        assertEquals("http://ex/ns#a", picker.constantIri("http://ex/ns#a", "http://ex/ns#a"));
        assertEquals(BASE + "a#b", picker.constantIri("a#b", "a#b"));
        assertEquals(BASE + "a/b", picker.constantIri("a/b", "a/b"));
        // valid by RFC 3987, whatever the rules of their schemes
        for(String iri : List.of("urn:uuid:graph", "urn:x:1", "http://user@ex.com/x", "file:/x", "http:x"))
            assertEquals(iri, picker.constantIri(iri, iri));
        assertThrows(R2RMLSyntaxException.class, () -> picker.constantIri("a b", "a b"));
    }


    private static IriClassPicker picker(Map<String, String> columns)
    {
        return new IriClassPicker(new LiteralClassPickerTest.FakeResolver(Map.of(T, columns)), BASE);
    }
}

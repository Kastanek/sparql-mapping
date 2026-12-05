package cz.iocb.sparql.mapping.r2rml;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.ValueColumn;
import cz.iocb.sparql.engine.mapping.ParametrisedLiteralMapping;
import cz.iocb.sparql.engine.mapping.ParametrisedTermMapping;
import cz.iocb.sparql.engine.mapping.TermMapping;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.DateInZoneClass;
import cz.iocb.sparql.engine.mapping.classes.DateTimeInZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringWithTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;
import cz.iocb.sparql.engine.mapping.classes.ResourceClass;


/**
 * Selects the engine resource class of a column- or template-valued literal map and the SQL expressions of its
 * columns (R2RML section 10).
 *
 * <ul>
 * <li>The natural mapping of a SQL type, and an override whose datatype the SQL type natively stores, use the
 * engine's dedicated literal class, so SPARQL compares and orders the values natively.</li>
 * <li>An override to another built-in datatype is a lexical conversion: the literal is built in the engine's universal
 * box from the natural lexical form, and an ill-typed result raises a data error (section 10.3).</li>
 * <li>A datatype the engine has no class for (a custom datatype, {@code xsd:time}, {@code xsd:hexBinary}) keeps its
 * natural lexical form and datatype IRI exactly; such literals are compared by term.</li>
 * </ul>
 */
final class LiteralClassPicker
{
    record LiteralMapping(ResourceClass resourceClass, List<Column> columns)
    {
        TermMapping toTermMapping()
        {
            if(resourceClass instanceof LiteralClass literalClass)
                return new ParametrisedLiteralMapping(literalClass, columns);

            return new ParametrisedTermMapping(resourceClass, columns);
        }
    }


    private record Natural(LiteralClass literalClass, String datatypeIri)
    {
    }


    static final String XSD = "http://www.w3.org/2001/XMLSchema#";

    private final ColumnTypeResolver columnTypes;
    private final Map<MemoKey, LiteralMapping> memo = new HashMap<>();


    LiteralClassPicker(ColumnTypeResolver columnTypes)
    {
        this.columnTypes = columnTypes;
    }


    LiteralMapping pickMapping(SourceTable table, String column, String datatypeIri, String language)
            throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        MemoKey key = new MemoKey(table, name, datatypeIri, language);
        LiteralMapping cached = memo.get(key);
        if(cached != null)
            return cached;

        String sqlType = columnTypes.typeOf(table, name);
        LiteralMapping mapping = mapping(columnTypes.column(table, name), sqlType, datatypeIri, language);
        memo.put(key, mapping);
        return mapping;
    }


    LiteralMapping pickTemplate(Column templateValue, String datatypeIri, String language)
            throws R2RMLUnsupportedException
    {
        return mapping(templateValue, "varchar", datatypeIri, language);
    }


    private static LiteralMapping mapping(Column source, String sqlType, String datatypeIri, String language)
            throws R2RMLUnsupportedException
    {
        if(language != null)
            return new LiteralMapping(LangStringWithTagClass.get(language.toLowerCase(Locale.ROOT)),
                    List.of(naturalLexicalColumn(source, sqlType)));

        Natural natural = naturalMapping(sqlType);

        if(datatypeIri == null || datatypeIri.equals(natural.datatypeIri()))
            return naturalLiteral(source, sqlType, natural);

        if(datatypeIri.equals(XSD + "string"))
            return new LiteralMapping(BuiltinClasses.xsdString, List.of(naturalLexicalColumn(source, sqlType)));

        LiteralClass nativeClass = nativeOverrideClass(sqlType, datatypeIri);
        if(nativeClass != null)
            return new LiteralMapping(nativeClass, List.of(castColumn(source, sqlType, nativeClass)));

        String castFunction = lexicalCastFunction(datatypeIri);
        if(castFunction != null)
            return convertedLiteral(source, sqlType, datatypeIri, castFunction);

        if(datatypeIri.equals(R2RMLVocab.RDF_LANG_STRING) || datatypeIri.equals(R2RMLVocab.RDF_DIR_LANG_STRING))
            throw new R2RMLUnsupportedException("rr:datatype <" + datatypeIri
                    + "> needs a language tag; use rr:language instead");

        return opaqueLiteral(checkedLexicalColumn(naturalLexicalColumn(source, sqlType), datatypeIri), datatypeIri);
    }


    /** The natural literal of the SQL type (R2RML section 10.2). */
    private static LiteralMapping naturalLiteral(Column source, String sqlType, Natural natural)
    {
        if(natural.literalClass() == null)
            return opaqueLiteral(naturalLexicalColumn(source, sqlType), natural.datatypeIri());

        if(natural.literalClass() == BuiltinClasses.xsdString)
            return new LiteralMapping(BuiltinClasses.xsdString, List.of(naturalLexicalColumn(source, sqlType)));

        return new LiteralMapping(natural.literalClass(), List.of(castColumn(source, sqlType, natural.literalClass())));
    }


    /**
     * A literal of a datatype the engine has no class for, kept as its lexical form and datatype IRI: SPARQL treats
     * it, like any constant of such a datatype, as a term without a value space.
     */
    private static LiteralMapping opaqueLiteral(Column lexical, String datatypeIri)
    {
        return new LiteralMapping(BuiltinClasses.unsupportedType,
                List.of(lexical, new ValueColumn(datatypeIri, SqlType.VARCHAR)));
    }


    /**
     * A datatype-override literal requiring a lexical conversion (R2RML section 10.3): the natural lexical form with
     * the given datatype, built in the box so the engine still knows its value. An ill-typed literal raises a data
     * error when it is generated.
     */
    private static LiteralMapping convertedLiteral(Column source, String sqlType, String datatypeIri,
            String castFunction)
    {
        String lexical = R2RMLSql.sql(naturalLexicalColumn(source, sqlType));
        String literal = "SELECT CASE WHEN r2rml_lexical IS NULL OR sparql." + castFunction
                + "(r2rml_lexical) IS NOT NULL THEN sparql.strdt_string(r2rml_lexical, "
                + R2RMLSql.stringLiteral(datatypeIri) + ") ELSE ("
                + R2RMLSql.dataError("ill-typed literal of datatype <" + datatypeIri + ">", "r2rml_lexical")
                + ")::sparql.rdfbox END FROM (SELECT (" + lexical + ")::varchar AS r2rml_lexical) AS r2rml_l";

        return new LiteralMapping(BuiltinClasses.box, List.of(R2RMLSql.expression("(" + literal + ")",
                SqlType.RDFBOX)));
    }


    /**
     * Guards the lexical form of an override to an XSD datatype the engine has no class for but whose lexical space
     * R2RML's natural mappings use (section 10.2), so an ill-typed literal raises a data error (section 10.3). Other
     * datatypes without an engine class are not validated.
     */
    private static Column checkedLexicalColumn(Column lexical, String datatypeIri)
    {
        String pattern = switch(datatypeIri)
        {
            case XSD + "hexBinary" -> "^([0-9A-Fa-f]{2})*$";
            case XSD + "time" -> "^(([01][0-9]|2[0-3]):[0-5][0-9]:[0-5][0-9](\\.[0-9]+)?|24:00:00(\\.0+)?)"
                    + "(Z|[+-]((0[0-9]|1[0-3]):[0-5][0-9]|14:00))?$";
            default -> null;
        };

        if(pattern == null)
            return lexical;

        String checked = "SELECT CASE WHEN r2rml_lexical IS NULL OR r2rml_lexical ~ '" + pattern
                + "' THEN r2rml_lexical ELSE "
                + R2RMLSql.dataError("ill-typed literal of datatype <" + datatypeIri + ">", "r2rml_lexical")
                + " END FROM (SELECT (" + R2RMLSql.sql(lexical) + ")::varchar AS r2rml_lexical) AS r2rml_l";

        return R2RMLSql.varchar("(" + checked + ")");
    }


    /** Implements the PostgreSQL counterparts of the R2RML natural SQL mappings. */
    private static Natural naturalMapping(String pgTypeName)
    {
        return switch(pgTypeName)
        {
            case "int2", "int4", "int8" -> new Natural(BuiltinClasses.xsdInteger, XSD + "integer");
            case "numeric" -> new Natural(BuiltinClasses.xsdDecimal, XSD + "decimal");
            case "float4", "float8" -> new Natural(BuiltinClasses.xsdDouble, XSD + "double");
            case "bool" -> new Natural(BuiltinClasses.xsdBoolean, XSD + "boolean");
            case "date" -> new Natural(DateInZoneClass.get(Integer.MIN_VALUE), XSD + "date");
            case "timestamp" -> new Natural(DateTimeInZoneClass.get(Integer.MIN_VALUE), XSD + "dateTime");
            case "timestamptz" -> new Natural(DateTimeInZoneClass.get(0), XSD + "dateTime");
            case "time", "timetz" -> new Natural(null, XSD + "time");
            case "bytea" -> new Natural(null, XSD + "hexBinary");
            default -> new Natural(BuiltinClasses.xsdString, XSD + "string");
        };
    }


    /** The engine class of an override whose datatype the SQL type stores natively, or null. */
    private static LiteralClass nativeOverrideClass(String sqlType, String datatypeIri)
    {
        return switch(datatypeIri.startsWith(XSD) ? datatypeIri.substring(XSD.length()) : "")
        {
            case "short" -> sqlType.equals("int2") ? BuiltinClasses.xsdShort : null;
            case "int" -> sqlType.equals("int4") ? BuiltinClasses.xsdInt : null;
            case "long" -> sqlType.equals("int8") ? BuiltinClasses.xsdLong : null;
            case "float" -> sqlType.equals("float4") ? BuiltinClasses.xsdFloat : null;
            default -> null;
        };
    }


    /** The pgsparql function parsing a lexical form of a built-in datatype to its value, or null. */
    private static String lexicalCastFunction(String datatypeIri)
    {
        if(!datatypeIri.startsWith(XSD))
            return null;

        return switch(datatypeIri.substring(XSD.length()))
        {
            case "boolean", "byte", "short", "int", "long", "integer", "decimal", "float", "double", "date" ->
                "cast_as_" + datatypeIri.substring(XSD.length()) + "_from_string";
            case "unsignedByte", "unsignedShort", "unsignedInt", "unsignedLong", "nonPositiveInteger",
                    "negativeInteger", "nonNegativeInteger", "positiveInteger" ->
                "cast_as_" + datatypeIri.substring(XSD.length()).toLowerCase(Locale.ROOT) + "_from_string";
            case "dateTime" -> "cast_as_datetime_from_string";
            case "dayTimeDuration" -> "cast_as_daytimeduration_from_string";
            default -> null;
        };
    }


    /** Converts a column to the SQL type of the native literal class representing its values. */
    private static Column castColumn(Column source, String sourceSqlType, LiteralClass literalClass)
    {
        SqlType targetType = literalClass.getSqlTypes().get(0);

        if(literalClass instanceof DateTimeInZoneClass && sourceSqlType.equals("timestamp"))
            return R2RMLSql.expression(R2RMLSql.sql(source) + " AT TIME ZONE 'UTC'", targetType);

        // A real widened to a double keeps the value the real denotes only through its shortest text form:
        // (90.31::real)::float8 is 90.30999755859375.
        if(sourceSqlType.equals("float4") && targetType.equals(SqlType.FLOAT8))
            return R2RMLSql.expression("(" + R2RMLSql.sql(source) + ")::varchar", targetType);

        if(source.getType().equals(targetType))
            return source;

        return R2RMLSql.expression(R2RMLSql.sql(source), targetType);
    }


    /** The natural lexical form of a value (R2RML section 10.4) as a varchar column. */
    private static Column naturalLexicalColumn(Column source, String sourceSqlType)
    {
        if(R2RMLSql.isCharacterSqlType(sourceSqlType))
            return source.getType().equals(SqlType.VARCHAR) ? source : R2RMLSql.varchar(R2RMLSql.sql(source));

        return R2RMLSql.varchar(R2RMLSql.naturalLexical(R2RMLSql.sql(source), sourceSqlType));
    }




    private record MemoKey(SourceTable table, String column, String datatypeIri, String language)
    {
    }
}

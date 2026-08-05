package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.BuiltinDataTypes;
import cz.iocb.sparql.engine.mapping.classes.DataType;
import cz.iocb.sparql.engine.mapping.classes.DateConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.DateTimeConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;
import cz.iocb.sparql.engine.mapping.classes.UserLiteralClass;


/** Selects the RDF literal class and any SQL cast required by that class. */
final class LiteralClassPicker
{
    record LiteralMapping(LiteralClass literalClass, List<Column> columns)
    {
    }


    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";

    private static final String INTEGER_LEXICAL = "^[+-]?[0-9]+$";
    private static final String DECIMAL_LEXICAL = "^[+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)$";
    private static final String FLOAT_LEXICAL =
            "^([+-]?([0-9]+(\\.[0-9]*)?|\\.[0-9]+)([eE][+-]?[0-9]+)?|-?INF|NaN)$";
    private static final String DATE_BODY =
            "-?([1-9][0-9]{3,}|0[0-9][0-9][1-9]|0[0-9][1-9][0-9]|0[1-9][0-9][0-9])"
                    + "-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])";
    private static final String TIME_BODY =
            "(([01][0-9]|2[0-3]):[0-5][0-9]:[0-5][0-9](\\.[0-9]+)?|24:00:00(\\.0+)?)";
    private static final String ZONE = "(Z|[+-]((0[0-9]|1[0-3]):[0-5][0-9]|14:00))?";
    private static final String DATE_LEXICAL = "^" + DATE_BODY + ZONE + "$";
    private static final String TIME_LEXICAL = "^" + TIME_BODY + ZONE + "$";
    private static final String DATETIME_LEXICAL = "^" + DATE_BODY + "T" + TIME_BODY + ZONE + "$";
    private static final String HEX_BINARY_LEXICAL = "^([0-9A-Fa-f]{2})*$";

    private final ColumnTypeResolver columnTypes;
    private final Map<MemoKey, LiteralMapping> memo = new HashMap<>();
    private final Map<String, DataType> userDataTypes = new LinkedHashMap<>();


    LiteralClassPicker(ColumnTypeResolver columnTypes)
    {
        this.columnTypes = columnTypes;
    }


    LiteralClass pick(Table table, String column, String datatypeIri, String language) throws R2RMLParseException
    {
        return pickMapping(table, column, datatypeIri, language).literalClass();
    }


    LiteralMapping pickMapping(Table table, String column, String datatypeIri, String language)
            throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        MemoKey key = new MemoKey(table, name, datatypeIri, language);
        LiteralMapping cached = memo.get(key);
        if(cached != null)
            return cached;

        String sqlType = columnTypes.typeOf(table, name);
        LiteralMapping mapping = mapping(SqlIdentifiers.column(name), sqlType, datatypeIri, language);
        memo.put(key, mapping);
        return mapping;
    }


    LiteralMapping pickTemplate(Column templateValue, String datatypeIri, String language)
            throws R2RMLUnsupportedException
    {
        return mapping(templateValue, "varchar", datatypeIri, language);
    }


    /** Returns a built-in datatype or registers a varchar-backed user datatype. */
    DataType dataTypeFor(String datatypeIri)
    {
        DataType builtin = builtinDataType(datatypeIri);

        if(builtin != null)
            return builtin;

        return userDataTypes.computeIfAbsent(datatypeIri, UserDataTypes::get);
    }


    Collection<DataType> userDataTypes()
    {
        return userDataTypes.values();
    }


    private LiteralMapping mapping(Column source, String sqlType, String datatypeIri, String language)
            throws R2RMLUnsupportedException
    {
        if(language != null)
            return new LiteralMapping(LangStringConstantTagClass.get(language),
                    List.of(naturalLexicalColumn(source, sqlType)));

        LiteralClass naturalClass = naturalMapping(sqlType);
        if(datatypeIri == null)
            return new LiteralMapping(naturalClass, List.of(adaptNaturalColumn(source, sqlType, naturalClass)));

        LiteralClass explicitClass = resolveExplicit(datatypeIri, sqlType);

        if(explicitClass.getTypeIri().equals(naturalClass.getTypeIri()))
            return new LiteralMapping(naturalClass, List.of(adaptNaturalColumn(source, sqlType, naturalClass)));

        Column lexical = validatedLexicalColumn(source, sqlType, datatypeIri);

        if(explicitClass == BuiltinClasses.xsdString || explicitClass instanceof UserLiteralClass)
            return new LiteralMapping(explicitClass, List.of(lexical));

        LiteralClass generalClass = (LiteralClass) explicitClass.getGeneralClass();
        List<Column> columns = new ArrayList<>(generalClass.getColumnCount() + 1);
        columns.add(lexical);
        columns.addAll(parseLexical(lexical, datatypeIri, generalClass));
        return new LiteralMapping(LexicalLiteralClass.get(generalClass), List.copyOf(columns));
    }


    LiteralClass resolveExplicit(String iri, String sqlType)
    {
        LiteralClass literalClass = builtinLiteralClass(iri, sqlType);

        if(literalClass != null)
            return literalClass;

        return (LiteralClass) dataTypeFor(iri).getGeneralLiteralClass();
    }


    private static LiteralClass builtinLiteralClass(String iri, String sqlType)
    {
        return switch(iri.startsWith(XSD) ? iri.substring(XSD.length()) : "")
        {
            case "integer" -> BuiltinClasses.xsdInteger;
            case "int" -> BuiltinClasses.xsdInt;
            case "long" -> BuiltinClasses.xsdLong;
            case "short" -> BuiltinClasses.xsdShort;
            case "decimal" -> BuiltinClasses.xsdDecimal;
            case "double" -> BuiltinClasses.xsdDouble;
            case "float" -> BuiltinClasses.xsdFloat;
            case "boolean" -> BuiltinClasses.xsdBoolean;
            case "string" -> BuiltinClasses.xsdString;
            case "date" -> DateConstantZoneClass.get(Integer.MIN_VALUE);
            case "dateTime" -> DateTimeConstantZoneClass.get(sqlType.equals("timestamptz") ? 0 : Integer.MIN_VALUE);
            default -> null;
        };
    }


    private static DataType builtinDataType(String iri)
    {
        return switch(iri)
        {
            case XSD + "integer" -> BuiltinDataTypes.xsdIntegerType;
            case XSD + "int" -> BuiltinDataTypes.xsdIntType;
            case XSD + "long" -> BuiltinDataTypes.xsdLongType;
            case XSD + "short" -> BuiltinDataTypes.xsdShortType;
            case XSD + "decimal" -> BuiltinDataTypes.xsdDecimalType;
            case XSD + "double" -> BuiltinDataTypes.xsdDoubleType;
            case XSD + "float" -> BuiltinDataTypes.xsdFloatType;
            case XSD + "boolean" -> BuiltinDataTypes.xsdBooleanType;
            case XSD + "string" -> BuiltinDataTypes.xsdStringType;
            case XSD + "date" -> BuiltinDataTypes.xsdDateType;
            case XSD + "dateTime" -> BuiltinDataTypes.xsdDateTimeType;
            default -> null;
        };
    }


    /** Implements the PostgreSQL counterparts of the R2RML natural SQL mappings. */
    static LiteralClass naturalMapping(String pgTypeName) throws R2RMLUnsupportedException
    {
        return switch(pgTypeName)
        {
            case "int2", "int4", "int8" -> BuiltinClasses.xsdInteger;
            case "numeric", "decimal" -> BuiltinClasses.xsdDecimal;
            case "float4", "float8" -> BuiltinClasses.xsdDouble;
            case "bool" -> BuiltinClasses.xsdBoolean;
            case "date" -> DateConstantZoneClass.get(Integer.MIN_VALUE);
            case "timestamp" -> DateTimeConstantZoneClass.get(Integer.MIN_VALUE);
            case "timestamptz" -> DateTimeConstantZoneClass.get(0);
            case "time", "timetz" -> throw new R2RMLUnsupportedException(
                    "SQL type '" + pgTypeName + "' has no xsd:time class in the engine");
            default -> BuiltinClasses.xsdString;
        };
    }


    private static Column adaptNaturalColumn(Column source, String sourceSqlType, LiteralClass literalClass)
    {
        if(literalClass == BuiltinClasses.xsdString)
            return isCharacterSqlType(sourceSqlType) ? source : naturalLexicalColumn(source, sourceSqlType);

        if(literalClass instanceof UserLiteralClass)
            return naturalLexicalColumn(source, sourceSqlType);

        String targetSqlType = literalClass.getSqlTypes().get(0);

        if(literalClass instanceof DateTimeConstantZoneClass && sourceSqlType.equals("timestamp"))
            return new ExpressionColumn("(" + source + " AT TIME ZONE 'UTC')");

        if(sourceSqlType.equals(targetSqlType) || sourceSqlType.equals("numeric") && targetSqlType.equals("decimal"))
            return source;

        return new ExpressionColumn("(" + source + ")::" + targetSqlType);
    }


    private static Column naturalLexicalColumn(Column source, String sourceSqlType)
    {
        if(isCharacterSqlType(sourceSqlType))
            return source;

        return new ExpressionColumn("(" + R2RMLTemplate.naturalLexicalSql(source.toString(), sourceSqlType)
                + ")::varchar");
    }


    private static boolean isCharacterSqlType(String sqlType)
    {
        return sqlType.equals("varchar") || sqlType.equals("text") || sqlType.equals("bpchar")
                || sqlType.equals("char") || sqlType.equals("name");
    }


    /** Validates recognized lexical spaces; invalid rows deliberately fail in SQL. */
    private static Column validatedLexicalColumn(Column source, String sourceSqlType, String datatypeIri)
    {
        String lexical = naturalLexicalColumn(source, sourceSqlType).toString();
        String localName = datatypeIri.startsWith(XSD) ? datatypeIri.substring(XSD.length()) : "";

        return switch(localName)
        {
            case "boolean" -> validated(lexical, "boolean", lexical + " ~ '^(true|false|1|0)$'");
            case "integer", "int", "long", "short" ->
                validatedWithCast(lexical, localName, INTEGER_LEXICAL, targetSqlType(localName));
            case "decimal" -> validatedWithCast(lexical, localName, DECIMAL_LEXICAL, "decimal");
            case "double", "float" -> validatedFloat(lexical, localName);
            case "date" -> validatedWithCast(lexical, localName, DATE_LEXICAL, "sparql.zoneddate");
            case "dateTime" ->
                validatedWithCast(lexical, localName, DATETIME_LEXICAL, "sparql.zoneddatetime");
            case "time" -> validatedWithCast(lexical, localName, TIME_LEXICAL, "timetz");
            case "hexBinary" -> validated(lexical, localName, lexical + " ~ '" + HEX_BINARY_LEXICAL + "'");
            default -> new ExpressionColumn(lexical);
        };
    }


    private static List<Column> parseLexical(Column lexical, String datatypeIri, LiteralClass generalClass)
    {
        String value = lexical.toString();
        String localName = datatypeIri.substring(XSD.length());
        Column expression;

        if(localName.equals("boolean"))
            expression = new ExpressionColumn("(CASE " + value
                    + " WHEN 'true' THEN TRUE WHEN '1' THEN TRUE WHEN 'false' THEN FALSE WHEN '0' THEN FALSE END)");
        else if(localName.equals("double") || localName.equals("float"))
            expression = new ExpressionColumn("(CASE WHEN " + value + " = 'INF' THEN 'Infinity' WHEN " + value
                    + " = '-INF' THEN '-Infinity' ELSE " + value + " END)::" + targetSqlType(localName));
        else if(localName.equals("date"))
            expression = new ExpressionColumn("(" + value + ")::sparql.zoneddate");
        else if(localName.equals("dateTime"))
            expression = new ExpressionColumn("(" + value + ")::sparql.zoneddatetime");
        else
            expression = new ExpressionColumn("(" + value + ")::" + targetSqlType(localName));

        return generalClass.fromExpression(expression);
    }


    private static Column validatedFloat(String lexical, String datatype)
    {
        String castValue = "(CASE WHEN " + lexical + " = 'INF' THEN 'Infinity' WHEN " + lexical
                + " = '-INF' THEN '-Infinity' ELSE " + lexical + " END)";
        String valid = "CASE WHEN " + lexical + " ~ '" + FLOAT_LEXICAL + "' THEN (" + castValue + ")::"
                + targetSqlType(datatype) + " IS NOT NULL ELSE FALSE END";
        return validated(lexical, datatype, valid);
    }


    private static Column validatedWithCast(String lexical, String datatype, String pattern, String sqlType)
    {
        // Avoid casting malformed lexical forms.
        String valid = "CASE WHEN " + lexical + " ~ '" + pattern + "' THEN (" + lexical + ")::" + sqlType
                + " IS NOT NULL ELSE FALSE END";
        return validated(lexical, datatype, valid);
    }


    private static Column validated(String lexical, String datatype, String valid)
    {
        String failure = "(('R2RML data error: not an xsd:" + datatype + " value: ' || " + lexical
                + ")::int4)::varchar";
        return new ExpressionColumn("(CASE WHEN " + lexical + " IS NULL THEN NULL WHEN (" + valid + ") THEN "
                + lexical + " ELSE " + failure + " END)");
    }


    private static String targetSqlType(String datatype)
    {
        return switch(datatype)
        {
            case "integer", "decimal" -> "decimal";
            case "int" -> "int4";
            case "long" -> "int8";
            case "short" -> "int2";
            case "double" -> "float8";
            case "float" -> "float4";
            default -> throw new IllegalArgumentException("no SQL target for xsd:" + datatype);
        };
    }


    private record MemoKey(Table table, String column, String datatypeIri, String language)
    {
    }
}

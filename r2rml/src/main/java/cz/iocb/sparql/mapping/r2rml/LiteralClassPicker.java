package cz.iocb.sparql.mapping.r2rml;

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

        if(explicitClass == BuiltinClasses.xsdString)
            return new LiteralMapping(explicitClass, List.of(naturalLexicalColumn(source, sqlType)));

        if(!hasCompatibleSqlType(sqlType, datatypeIri))
            throw new R2RMLUnsupportedException("rr:datatype <" + datatypeIri + "> is incompatible with SQL type '"
                    + sqlType + "'; datatype conversion is not supported");

        return new LiteralMapping(explicitClass, List.of(adaptNaturalColumn(source, sqlType, explicitClass)));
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

        return new ExpressionColumn("(" + R2RMLSql.naturalLexical(source.toString(), sourceSqlType)
                + ")::varchar");
    }


    private static boolean isCharacterSqlType(String sqlType)
    {
        return sqlType.equals("varchar") || sqlType.equals("text") || sqlType.equals("bpchar")
                || sqlType.equals("char") || sqlType.equals("name");
    }


    private static boolean hasCompatibleSqlType(String sqlType, String datatypeIri)
    {
        if(!datatypeIri.startsWith(XSD))
            return false;

        return switch(datatypeIri.substring(XSD.length()))
        {
            case "short" -> sqlType.equals("int2");
            case "int" -> sqlType.equals("int4");
            case "long" -> sqlType.equals("int8");
            case "decimal" -> sqlType.equals("numeric") || sqlType.equals("decimal");
            case "float" -> sqlType.equals("float4");
            case "double" -> sqlType.equals("float8");
            case "boolean" -> sqlType.equals("bool");
            case "date" -> sqlType.equals("date");
            case "dateTime" -> sqlType.equals("timestamp") || sqlType.equals("timestamptz");
            default -> false;
        };
    }


    private record MemoKey(Table table, String column, String datatypeIri, String language)
    {
    }
}

package cz.iocb.sparql.mapping.r2rml;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.DateConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.DateTimeConstantZoneClass;
import cz.iocb.sparql.engine.mapping.classes.LangStringConstantTagClass;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;


/** Selects the RDF literal class and any SQL cast required by that class. */
final class LiteralClassPicker
{
    record LiteralMapping(LiteralClass literalClass, List<Column> columns)
    {
    }


    private static final String XSD = "http://www.w3.org/2001/XMLSchema#";

    private final ColumnTypeResolver columnTypes;
    private final Map<MemoKey, LiteralMapping> memo = new HashMap<>();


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


    private static LiteralMapping mapping(Column source, String sqlType, String datatypeIri, String language)
            throws R2RMLUnsupportedException
    {
        LiteralClass literalClass;

        if(language != null)
            literalClass = LangStringConstantTagClass.get(language);
        else if(datatypeIri != null)
            literalClass = resolveExplicit(datatypeIri, sqlType);
        else
            literalClass = naturalMapping(sqlType);

        Column value = adaptColumn(source, sqlType, literalClass, language != null);
        return new LiteralMapping(literalClass, List.of(value));
    }


    static LiteralClass resolveExplicit(String iri, String sqlType) throws R2RMLUnsupportedException
    {
        LiteralClass literalClass = switch(iri.startsWith(XSD) ? iri.substring(XSD.length()) : "")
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
            case "dateTime" -> DateTimeConstantZoneClass.get(
                    sqlType.equals("timestamptz") ? 0 : Integer.MIN_VALUE);
            default -> null;
        };

        if(literalClass == null)
            throw new R2RMLUnsupportedException("rr:datatype <" + iri + "> is not supported");
        return literalClass;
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


    private static Column adaptColumn(Column source, String sourceSqlType, LiteralClass literalClass,
            boolean stringContext)
    {
        if(stringContext)
            return new ExpressionColumn(
                    "(" + R2RMLTemplate.naturalLexicalSql(source.toString(), sourceSqlType) + ")::varchar");

        String targetSqlType = literalClass.getSqlTypes().get(0);

        if(literalClass instanceof DateTimeConstantZoneClass && sourceSqlType.equals("timestamp"))
            return new ExpressionColumn("(" + source + " AT TIME ZONE 'UTC')");

        if(sourceSqlType.equals(targetSqlType)
                || sourceSqlType.equals("numeric") && targetSqlType.equals("decimal"))
            return source;

        return new ExpressionColumn("(" + source + ")::" + targetSqlType);
    }


    private record MemoKey(Table table, String column, String datatypeIri, String language)
    {
    }
}

package cz.iocb.sparql.mapping.r2rml;

import java.util.List;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.mapping.classes.LiteralClass;


/** Builds SQL that validates and parses lexical forms of supported XSD datatypes. */
final class XsdLexicalConverter
{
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


    private XsdLexicalConverter()
    {
    }


    /** Validates recognized lexical spaces; invalid rows deliberately fail in SQL. */
    static Column validate(Column lexicalColumn, String datatypeIri)
    {
        String lexical = lexicalColumn.toString();
        String localName = localName(datatypeIri);

        return switch(localName)
        {
            case "boolean" -> invalidRowsFail(lexical, "boolean", lexical + " ~ '^(true|false|1|0)$'");
            case "integer", "int", "long", "short" ->
                validateCast(lexical, localName, INTEGER_LEXICAL, targetSqlType(localName));
            case "decimal" -> validateCast(lexical, localName, DECIMAL_LEXICAL, "decimal");
            case "double", "float" -> validateFloat(lexical, localName);
            case "date" -> validateCast(lexical, localName, DATE_LEXICAL, "sparql.zoneddate");
            case "dateTime" -> validateCast(lexical, localName, DATETIME_LEXICAL, "sparql.zoneddatetime");
            case "time" -> validateCast(lexical, localName, TIME_LEXICAL, "timetz");
            case "hexBinary" ->
                invalidRowsFail(lexical, localName, lexical + " ~ '" + HEX_BINARY_LEXICAL + "'");
            default -> lexicalColumn;
        };
    }


    /** Parses a validated lexical value into the engine class's general SQL columns. */
    static List<Column> parse(Column lexical, String datatypeIri, LiteralClass generalClass)
    {
        String value = lexical.toString();
        String localName = localName(datatypeIri);
        Column expression = switch(localName)
        {
            case "boolean" -> new ExpressionColumn("(CASE " + value
                    + " WHEN 'true' THEN TRUE WHEN '1' THEN TRUE WHEN 'false' THEN FALSE WHEN '0' THEN FALSE END)");
            case "double", "float" -> new ExpressionColumn("(CASE WHEN " + value
                    + " = 'INF' THEN 'Infinity' WHEN " + value + " = '-INF' THEN '-Infinity' ELSE " + value
                    + " END)::" + targetSqlType(localName));
            case "date" -> new ExpressionColumn("(" + value + ")::sparql.zoneddate");
            case "dateTime" -> new ExpressionColumn("(" + value + ")::sparql.zoneddatetime");
            default -> new ExpressionColumn("(" + value + ")::" + targetSqlType(localName));
        };

        return generalClass.fromExpression(expression);
    }


    private static String localName(String datatypeIri)
    {
        return datatypeIri.startsWith(XSD) ? datatypeIri.substring(XSD.length()) : "";
    }


    private static Column validateFloat(String lexical, String datatype)
    {
        String castValue = "(CASE WHEN " + lexical + " = 'INF' THEN 'Infinity' WHEN " + lexical
                + " = '-INF' THEN '-Infinity' ELSE " + lexical + " END)";
        String valid = "CASE WHEN " + lexical + " ~ '" + FLOAT_LEXICAL + "' THEN (" + castValue + ")::"
                + targetSqlType(datatype) + " IS NOT NULL ELSE FALSE END";
        return invalidRowsFail(lexical, datatype, valid);
    }


    private static Column validateCast(String lexical, String datatype, String pattern, String sqlType)
    {
        // Guard the cast so malformed values reach the controlled data-error branch.
        String valid = "CASE WHEN " + lexical + " ~ '" + pattern + "' THEN (" + lexical + ")::" + sqlType
                + " IS NOT NULL ELSE FALSE END";
        return invalidRowsFail(lexical, datatype, valid);
    }


    private static Column invalidRowsFail(String lexical, String datatype, String valid)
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
}

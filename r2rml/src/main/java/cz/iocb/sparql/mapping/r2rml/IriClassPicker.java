package cz.iocb.sparql.mapping.r2rml;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.engine.mapping.classes.UserIriClass;


/** Uses typed engine mappings for simple integer templates and complete IRI expressions for everything else. */
final class IriClassPicker
{
    record IriMapping(UserIriClass iriClass, List<Column> columns)
    {
    }


    private record IntegerTemplate(String sqlType, String prefix, String suffix)
    {
    }


    private static final Pattern ABSOLUTE_IRI = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");

    private final ColumnTypeResolver columnTypes;
    private final String baseIri;
    private final Map<IntegerTemplate, IntegerUserIriClass> integerClasses = new HashMap<>();
    private int nextIntegerClass;


    IriClassPicker(ColumnTypeResolver columnTypes, String baseIri)
    {
        this.columnTypes = columnTypes;
        this.baseIri = baseIri;
    }


    IriMapping pick(Table table, String template) throws R2RMLParseException
    {
        R2RMLTemplate parsed = R2RMLTemplate.parse(template);
        R2RMLTemplate.SingleColumn single = parsed.singleColumn().orElse(null);

        if(single != null)
        {
            String databaseType = columnTypes.typeOf(table, single.column());
            String engineType = engineIntegerType(databaseType);

            if(engineType != null)
            {
                String sample = single.prefix() + "0" + single.suffix();
                String prefix = ABSOLUTE_IRI.matcher(sample).find() ? single.prefix() : baseIri + single.prefix();
                String suffix = single.suffix().isEmpty() ? null : single.suffix();
                IntegerTemplate descriptor = new IntegerTemplate(databaseType, prefix, suffix);
                IntegerUserIriClass iriClass = integerClasses.computeIfAbsent(descriptor,
                        key -> new IntegerUserIriClass("r2rml:integer-template:" + nextIntegerClass++, engineType,
                                key.prefix(), 0, integerPattern(databaseType), key.suffix()));

                return new IriMapping(iriClass, List.of(SqlIdentifiers.column(single.column())));
            }
        }

        ExpressionColumn value = parsed.toSql(table, columnTypes, true);
        return generated(resolveRelative(value));
    }


    IriMapping pickForColumn(Table table, String column) throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        String type = columnTypes.typeOf(table, name);
        String value = R2RMLTemplate.naturalLexicalSql(SqlIdentifiers.column(name).toString(), type);
        return generated(resolveRelative(new ExpressionColumn(value)));
    }


    private IriMapping generated(Column expression)
    {
        return new IriMapping(GeneratedIriClass.INSTANCE, List.of(expression));
    }


    private ExpressionColumn resolveRelative(Column value)
    {
        String sql = value.toString();
        String base = R2RMLTemplate.sqlString(baseIri);
        String expression = "CASE WHEN " + sql + " ~ '^[A-Za-z][A-Za-z0-9+.-]*:' THEN " + sql + " ELSE " + base
                + " || " + sql + " END";
        return new ExpressionColumn("(" + expression + ")::varchar");
    }


    private static String engineIntegerType(String databaseType)
    {
        return switch(databaseType)
        {
            case "int2" -> "smallint";
            case "int4" -> "integer";
            case "int8" -> "bigint";
            default -> null;
        };
    }


    private static String integerPattern(String databaseType)
    {
        return switch(databaseType)
        {
            case "int2" -> signedIntegerPattern("32767", "32768");
            case "int4" -> signedIntegerPattern("2147483647", "2147483648");
            case "int8" -> signedIntegerPattern("9223372036854775807", "9223372036854775808");
            default -> throw new IllegalArgumentException("unsupported SQL integer type: " + databaseType);
        };
    }


    private static String signedIntegerPattern(String positiveMax, String negativeAbsoluteMax)
    {
        return "(?:0|" + positivePattern(positiveMax) + "|-(?:" + positivePattern(negativeAbsoluteMax) + "))";
    }


    /** Pattern for canonical positive decimal integers in the inclusive range 1..max. */
    private static String positivePattern(String max)
    {
        StringBuilder result = new StringBuilder("(?:");

        if(max.length() > 1)
            result.append("[1-9][0-9]{0,").append(max.length() - 2).append("}|");

        for(int index = 0; index < max.length(); index++)
        {
            int digit = max.charAt(index) - '0';
            int lower = index == 0 ? 1 : 0;
            if(digit > lower)
            {
                result.append(max, 0, index);
                if(digit == lower + 1)
                    result.append(lower);
                else
                    result.append('[').append(lower).append('-').append(digit - 1).append(']');

                if(index + 1 < max.length())
                    result.append("[0-9]{").append(max.length() - index - 1).append('}');
                result.append('|');
            }
        }

        return result.append(max).append(')').toString();
    }
}

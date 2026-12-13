package cz.iocb.sparql.mapping.r2rml;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.apache.jena.irix.IRIException;
import org.apache.jena.irix.IRIx;
import cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.SourceTable;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.mapping.classes.BuiltinClasses;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.engine.mapping.classes.IriClass;


/**
 * Uses typed engine IRI classes for simple integer templates and the engine's general IRI class over a complete IRI
 * expression for everything else.
 */
final class IriClassPicker
{
    /**
     * @param iriClass the engine IRI class
     * @param columns  the columns of the class
     * @param sql      SQL text of the generated IRI as a string, for places that need the IRI itself
     */
    record IriMapping(IriClass iriClass, List<Column> columns, String sql)
    {
    }


    private record IntegerTemplate(SqlType sqlType, String prefix, String suffix)
    {
    }


    private static final Pattern ABSOLUTE_IRI = Pattern.compile(R2RMLSql.ABSOLUTE_IRI_PATTERN);

    private final ColumnTypeResolver columnTypes;
    private final String baseIri;
    private final Map<IntegerTemplate, IntegerUserIriClass> integerClasses = new LinkedHashMap<>();


    IriClassPicker(ColumnTypeResolver columnTypes, String baseIri)
    {
        this.columnTypes = columnTypes;
        this.baseIri = baseIri;
    }


    IriMapping pick(SparqlDatabaseConfiguration config, SourceTable table, String template)
            throws R2RMLParseException
    {
        R2RMLTemplate parsed = R2RMLTemplate.parse(template);
        R2RMLTemplate.SingleColumn single = parsed.singleColumn().orElse(null);

        if(single != null)
        {
            String databaseType = columnTypes.typeOf(table, single.column());
            SqlType engineType = engineIntegerType(databaseType);
            String sample = single.prefix() + "0" + single.suffix();
            String prefix = ABSOLUTE_IRI.matcher(sample).find() ? single.prefix() : baseIri + single.prefix();

            // A signed number is safe in a path, query or fragment, except inside a percent escape.
            // A sample alone cannot prove this for a port or an IP literal.
            if(engineType != null && safeIntegerPosition(prefix) && isValidAbsoluteIri(prefix + "0" + single.suffix()))
            {
                String suffix = single.suffix().isEmpty() ? null : single.suffix();
                IntegerUserIriClass iriClass = integerClass(config, new IntegerTemplate(engineType, prefix, suffix));
                Column column = columnTypes.column(table, single.column());
                // A domain has the right natural type but cannot be registered as a bare integer column.
                if(!column.getType().equals(engineType))
                    column = R2RMLSql.expression(R2RMLSql.sql(column), engineType);
                return new IriMapping(iriClass, List.of(column), R2RMLSql.integerTemplateIri(prefix, column, suffix));
            }
        }

        return generated(R2RMLSql.sql(parsed.toIriSql(table, columnTypes)));
    }


    /**
     * The IRI of a template without column references, resolved as {@link #generated} resolves a value at query time:
     * a relative IRI gets the base IRI by simple concatenation (R2RML section 7.3).
     *
     * @throws R2RMLSyntaxException if the IRI is not valid, as it would then be a data error for every row
     */
    String constantIri(String template, String text) throws R2RMLSyntaxException
    {
        String iri = ABSOLUTE_IRI.matcher(text).find() && isValidIri(text) ? text : baseIri + text;

        if(!isValidIri(iri))
            throw new R2RMLSyntaxException("rr:template '" + template + "' has no column references and generates "
                    + "the invalid IRI <" + iri + ">");

        return iri;
    }


    IriMapping pickForColumn(SourceTable table, String column) throws R2RMLParseException
    {
        String name = SqlIdentifiers.parseColumnName(column);
        String type = columnTypes.typeOf(table, name);
        return generated(R2RMLSql.naturalLexical(R2RMLSql.sql(columnTypes.column(table, name)), type));
    }


    /**
     * Registers the class of an integer template, declaring it to overlap every earlier class it may share IRIs with:
     * the engine takes registered classes as disjoint otherwise. Two classes can share an IRI only when one prefix
     * extends the other (an IRI of prefix {@code a} and number {@code 15} is also one of prefix {@code a1} and number
     * {@code 5}); classes of the same template and different SQL types share all their common numbers.
     */
    private IntegerUserIriClass integerClass(SparqlDatabaseConfiguration config, IntegerTemplate descriptor)
            throws R2RMLUnsupportedException
    {
        IntegerUserIriClass existing = integerClasses.get(descriptor);
        if(existing != null)
            return existing;

        IntegerUserIriClass iriClass = new IntegerUserIriClass("r2rml:integer-template:" + integerClasses.size(),
                descriptor.sqlType(), descriptor.prefix(), 0, integerPattern(descriptor.sqlType()),
                descriptor.suffix());
        R2RMLTranslator.registerWithEngine("IRI class " + iriClass.getResourceName(), () -> config.addIriClass(iriClass));

        for(Map.Entry<IntegerTemplate, IntegerUserIriClass> other : integerClasses.entrySet())
        {
            String otherPrefix = other.getKey().prefix();
            if(otherPrefix.startsWith(descriptor.prefix()) || descriptor.prefix().startsWith(otherPrefix))
                R2RMLTranslator.registerWithEngine("IRI class overlap",
                        () -> config.addIriClassOverlap(other.getValue(), iriClass));
        }

        integerClasses.put(descriptor, iriClass);
        return iriClass;
    }


    /**
     * Maps a string expression to the engine's general IRI class: a relative IRI gets the base IRI by simple
     * concatenation (R2RML section 7.3), and an invalid result raises a data error when the term is generated
     * (R2RML section 4.3) rather than reaching the query result.
     */
    private IriMapping generated(String value)
    {
        Column column = R2RMLSql.varchar("(" + R2RMLSql.checkedIri(value, baseIri) + ")");
        return new IriMapping(BuiltinClasses.iri, List.of(column), R2RMLSql.sql(column));
    }


    /** Whether the string is a valid absolute IRI, as RFC 3987 defines it. */
    static boolean isValidAbsoluteIri(String iri)
    {
        if(iri == null)
            return false;

        try
        {
            IRIx parsed = IRIx.create(iri);
            return parsed.isAbsolute() && !parsed.hasViolations();
        }
        catch(IRIException e)
        {
            return false;
        }
    }


    /** Whether the string is a valid IRI with a scheme, which, unlike an absolute IRI, may have a fragment. */
    private static boolean isValidIri(String iri)
    {
        try
        {
            IRIx parsed = IRIx.create(iri);
            return (parsed.isAbsolute() || parsed.isReference()) && !parsed.hasViolations();
        }
        catch(IRIException e)
        {
            return false;
        }
    }


    private static boolean safeIntegerPosition(String prefix)
    {
        int start = prefix.indexOf(':') + 1;
        if(start == 0 || prefix.endsWith("%") || prefix.length() >= 2 && prefix.charAt(prefix.length() - 2) == '%')
            return false;

        if(!prefix.startsWith("//", start))
            return true;

        int authority = start + 2;
        return prefix.indexOf('/', authority) >= 0 || prefix.indexOf('?', authority) >= 0
                || prefix.indexOf('#', authority) >= 0;
    }


    private static SqlType engineIntegerType(String databaseType)
    {
        return switch(databaseType)
        {
            case "int2" -> SqlType.INT2;
            case "int4" -> SqlType.INT4;
            case "int8" -> SqlType.INT8;
            default -> null;
        };
    }


    private static String integerPattern(SqlType sqlType)
    {
        if(sqlType == SqlType.INT2)
            return signedIntegerPattern("32767", "32768");
        if(sqlType == SqlType.INT4)
            return signedIntegerPattern("2147483647", "2147483648");
        if(sqlType == SqlType.INT8)
            return signedIntegerPattern("9223372036854775807", "9223372036854775808");
        throw new IllegalArgumentException("unsupported SQL integer type: " + sqlType);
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

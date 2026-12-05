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


    private static final Pattern ABSOLUTE_IRI = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");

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

            // A template whose fixed text is not a valid IRI goes the checked way below, so that
            // every generated term raises the data error R2RML requires.
            if(engineType != null && isValidIri(prefix + "0" + single.suffix()))
            {
                String suffix = single.suffix().isEmpty() ? null : single.suffix();
                IntegerUserIriClass iriClass = integerClass(config, new IntegerTemplate(engineType, prefix, suffix));
                Column column = columnTypes.column(table, single.column());
                String sql = R2RMLSql.stringLiteral(prefix) + " || (" + R2RMLSql.sql(column) + ")::varchar"
                        + (suffix == null ? "" : " || " + R2RMLSql.stringLiteral(suffix));

                return new IriMapping(iriClass, List.of(column), sql);
            }
        }

        return generated(R2RMLSql.sql(parsed.toIriSql(table, columnTypes)));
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
    {
        IntegerUserIriClass existing = integerClasses.get(descriptor);
        if(existing != null)
            return existing;

        IntegerUserIriClass iriClass = new IntegerUserIriClass("r2rml:integer-template:" + integerClasses.size(),
                descriptor.sqlType(), descriptor.prefix(), 0, integerPattern(descriptor.sqlType()),
                descriptor.suffix());
        config.addIriClass(iriClass);

        for(Map.Entry<IntegerTemplate, IntegerUserIriClass> other : integerClasses.entrySet())
        {
            String otherPrefix = other.getKey().prefix();
            if(otherPrefix.startsWith(descriptor.prefix()) || descriptor.prefix().startsWith(otherPrefix))
                config.addIriClassOverlap(other.getValue(), iriClass);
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
        // The value is bound once in a scalar subselect, as a template expression may be large.
        String base = R2RMLSql.stringLiteral(baseIri);
        String checked = "SELECT CASE WHEN r2rml_iri IS NULL OR sparql.iri_string(''::varchar, r2rml_iri) IS NOT NULL"
                + " THEN r2rml_iri ELSE " + R2RMLSql.dataError("generated IRI is not valid", "r2rml_iri")
                + " END FROM (SELECT CASE WHEN r2rml_value ~ '^[A-Za-z][A-Za-z0-9+.-]*:' THEN r2rml_value ELSE "
                + base + " || r2rml_value END AS r2rml_iri FROM (SELECT (" + value
                + ")::varchar AS r2rml_value) AS r2rml_v) AS r2rml_r";

        Column column = R2RMLSql.varchar("(" + checked + ")");
        return new IriMapping(BuiltinClasses.iri, List.of(column), R2RMLSql.sql(column));
    }


    private static boolean isValidIri(String iri)
    {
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

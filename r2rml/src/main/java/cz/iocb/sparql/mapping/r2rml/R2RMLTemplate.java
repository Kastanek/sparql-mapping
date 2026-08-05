package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.Table;


/** Parsed rr:template with SQL generation for literal and IRI term maps. */
final class R2RMLTemplate
{
    record SingleColumn(String prefix, String column, String suffix)
    {
    }


    private sealed interface Part permits TextPart, ColumnPart
    {
    }


    private record TextPart(String value) implements Part
    {
    }


    private record ColumnPart(String name) implements Part
    {
    }


    private final List<Part> parts;


    private R2RMLTemplate(List<Part> parts)
    {
        this.parts = parts;
    }


    static R2RMLTemplate parse(String template) throws R2RMLSyntaxException
    {
        List<Part> parts = new ArrayList<>();
        StringBuilder text = new StringBuilder();

        for(int index = 0; index < template.length();)
        {
            char c = template.charAt(index++);

            if(c == '\\')
            {
                if(index == template.length())
                    throw new R2RMLSyntaxException("rr:template ends with an incomplete escape: '" + template + "'");

                char escaped = template.charAt(index++);
                if(escaped != '\\' && escaped != '{' && escaped != '}')
                    throw new R2RMLSyntaxException("invalid rr:template escape \\" + escaped + " in '" + template + "'");
                text.append(escaped);
                continue;
            }

            if(c == '}')
                throw new R2RMLSyntaxException("unescaped '}' in rr:template '" + template + "'");

            if(c != '{')
            {
                text.append(c);
                continue;
            }

            if(!text.isEmpty())
            {
                parts.add(new TextPart(text.toString()));
                text.setLength(0);
            }

            StringBuilder column = new StringBuilder();
            boolean closed = false;
            while(index < template.length())
            {
                c = template.charAt(index++);
                if(c == '\\')
                {
                    if(index == template.length())
                        throw new R2RMLSyntaxException(
                                "rr:template ends with an incomplete escape: '" + template + "'");
                    column.append(template.charAt(index++));
                }
                else if(c == '}')
                {
                    closed = true;
                    break;
                }
                else
                {
                    column.append(c);
                }
            }

            if(!closed || column.isEmpty())
                throw new R2RMLSyntaxException("unclosed or empty column reference in rr:template '" + template + "'");

            parts.add(new ColumnPart(SqlIdentifiers.parseColumnName(column.toString())));
        }

        if(!text.isEmpty() || parts.isEmpty())
            parts.add(new TextPart(text.toString()));

        return new R2RMLTemplate(List.copyOf(parts));
    }


    List<String> columns()
    {
        return parts.stream().filter(ColumnPart.class::isInstance).map(ColumnPart.class::cast).map(ColumnPart::name)
                .distinct().toList();
    }


    /** Returns the fixed text around a template containing exactly one placeholder occurrence. */
    Optional<SingleColumn> singleColumn()
    {
        int placeholder = -1;

        for(int index = 0; index < parts.size(); index++)
            if(parts.get(index) instanceof ColumnPart)
            {
                if(placeholder >= 0)
                    return Optional.empty();
                placeholder = index;
            }

        if(placeholder < 0)
            return Optional.empty();

        StringBuilder prefix = new StringBuilder();
        StringBuilder suffix = new StringBuilder();

        for(int index = 0; index < placeholder; index++)
            prefix.append(((TextPart) parts.get(index)).value());
        for(int index = placeholder + 1; index < parts.size(); index++)
            suffix.append(((TextPart) parts.get(index)).value());

        return Optional.of(new SingleColumn(prefix.toString(), ((ColumnPart) parts.get(placeholder)).name(),
                suffix.toString()));
    }


    ExpressionColumn toSql(Table table, ColumnTypeResolver columnTypes, boolean iriSafe)
            throws R2RMLParseException
    {
        List<String> expressions = new ArrayList<>(parts.size());

        for(Part part : parts)
        {
            if(part instanceof TextPart text)
            {
                expressions.add(sqlString(text.value()));
            }
            else if(part instanceof ColumnPart column)
            {
                String type = columnTypes.typeOf(table, column.name());
                String value = naturalLexicalSql(SqlIdentifiers.column(column.name()).toString(), type);
                expressions.add(iriSafe ? iriSafeSql(value) : value);
            }
        }

        return new ExpressionColumn("(" + String.join(" || ", expressions) + ")::varchar");
    }


    /** Returns SQL for the value's natural RDF lexical form (R2RML 10.2). */
    static String naturalLexicalSql(String columnSql, String sqlType)
    {
        return switch(sqlType)
        {
            case "timestamp" -> "replace((" + columnSql + ")::varchar, ' ', 'T')";
            case "timestamptz" ->
                "(replace(((" + columnSql + ") AT TIME ZONE 'UTC')::varchar, ' ', 'T') || 'Z')";
            case "bool" -> "(CASE WHEN " + columnSql + " THEN 'true' WHEN NOT " + columnSql + " THEN 'false' END)";
            case "float4", "float8" -> "(CASE WHEN " + columnSql + " = 'Infinity'::float8 THEN 'INF' WHEN " + columnSql
                    + " = '-Infinity'::float8 THEN '-INF' WHEN " + columnSql + " = 'NaN'::float8 THEN 'NaN' ELSE ("
                    + columnSql + ")::varchar END)";

            default -> "(" + columnSql + ")::varchar";
        };
    }


    private static String iriSafeSql(String value)
    {
        String codePoint = "ascii(r2rml_char)";
        String unicodeAllowed = codePoint + " BETWEEN 160 AND 55295 OR "
                + codePoint + " BETWEEN 63744 AND 64975 OR "
                + codePoint + " BETWEEN 65008 AND 65519 OR "
                + codePoint + " BETWEEN 65536 AND 131069 OR "
                + codePoint + " BETWEEN 131072 AND 196605 OR "
                + codePoint + " BETWEEN 196608 AND 262141 OR "
                + codePoint + " BETWEEN 262144 AND 327677 OR "
                + codePoint + " BETWEEN 327680 AND 393213 OR "
                + codePoint + " BETWEEN 393216 AND 458749 OR "
                + codePoint + " BETWEEN 458752 AND 524285 OR "
                + codePoint + " BETWEEN 524288 AND 589821 OR "
                + codePoint + " BETWEEN 589824 AND 655357 OR "
                + codePoint + " BETWEEN 655360 AND 720893 OR "
                + codePoint + " BETWEEN 720896 AND 786429 OR "
                + codePoint + " BETWEEN 786432 AND 851965 OR "
                + codePoint + " BETWEEN 851968 AND 917501 OR "
                + codePoint + " BETWEEN 917504 AND 983037";

        String encoded = "(SELECT string_agg(CASE WHEN r2rml_char ~ '^[A-Za-z0-9._~-]$' OR " + unicodeAllowed
                + " THEN r2rml_char ELSE sparql.encode_for_uri_string(r2rml_char) END, '' ORDER BY r2rml_pos) "
                + "FROM regexp_split_to_table(" + value
                + ", '') WITH ORDINALITY AS r2rml_chars(r2rml_char, r2rml_pos))";

        return "(CASE WHEN " + value + " IS NULL THEN NULL ELSE coalesce(" + encoded + ", ''::text) END)";
    }


    static String sqlString(String value)
    {
        return "'" + value.replace("'", "''") + "'::varchar";
    }
}

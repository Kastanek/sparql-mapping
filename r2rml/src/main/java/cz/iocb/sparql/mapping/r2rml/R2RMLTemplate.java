package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.SourceTable;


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
                text.append(escaped(template, index++));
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
                    column.append(escaped(template, index++));
                }
                else if(c == '}')
                {
                    closed = true;
                    break;
                }
                else if(c == '{')
                {
                    throw new R2RMLSyntaxException("unescaped '{' in a column name of rr:template '" + template + "'");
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


    /**
     * The character escaped at {@code index}. R2RML escapes a backslash and the curly braces, in the text and in
     * column names alike (section 7.3).
     */
    private static char escaped(String template, int index) throws R2RMLSyntaxException
    {
        if(index == template.length())
            throw new R2RMLSyntaxException("rr:template ends with an incomplete escape: '" + template + "'");

        char c = template.charAt(index);
        if(c != '\\' && c != '{' && c != '}')
            throw new R2RMLSyntaxException("invalid rr:template escape \\" + c + " in '" + template + "'");

        return c;
    }


    /** Returns the text of a template without column references, which generates the same value for every row. */
    Optional<String> constantText()
    {
        StringBuilder text = new StringBuilder();

        for(Part part : parts)
        {
            if(!(part instanceof TextPart textPart))
                return Optional.empty();
            text.append(textPart.value());
        }

        return Optional.of(text.toString());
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


    /** Renders a template whose placeholder values keep their natural lexical form. */
    ExpressionColumn toLiteralSql(SourceTable table, ColumnTypeResolver columnTypes)
            throws R2RMLParseException
    {
        return renderSql(table, columnTypes, UnaryOperator.identity());
    }


    /** Renders an IRI template, percent-encoding each placeholder value. */
    ExpressionColumn toIriSql(SourceTable table, ColumnTypeResolver columnTypes) throws R2RMLParseException
    {
        return renderSql(table, columnTypes, R2RMLSql::encodeIriPlaceholder);
    }


    private ExpressionColumn renderSql(SourceTable table, ColumnTypeResolver columnTypes,
            UnaryOperator<String> placeholderTransform) throws R2RMLParseException
    {
        List<String> expressions = new ArrayList<>(parts.size());

        for(Part part : parts)
        {
            if(part instanceof TextPart text)
            {
                expressions.add(R2RMLSql.stringLiteral(text.value()));
            }
            else if(part instanceof ColumnPart column)
            {
                String type = columnTypes.typeOf(table, column.name());
                String value = R2RMLSql.naturalLexical(R2RMLSql.sql(columnTypes.column(table, column.name())), type);
                expressions.add(placeholderTransform.apply(value));
            }
        }

        return R2RMLSql.varchar(R2RMLSql.concat(expressions));
    }
}

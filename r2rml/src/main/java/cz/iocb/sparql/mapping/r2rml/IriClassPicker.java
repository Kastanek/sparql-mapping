package cz.iocb.sparql.mapping.r2rml;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import cz.iocb.sparql.engine.database.Table;
import cz.iocb.sparql.engine.mapping.classes.IntegerUserIriClass;
import cz.iocb.sparql.engine.mapping.classes.StringUserIriClass;
import cz.iocb.sparql.engine.mapping.classes.UserIriClass;


/**
 * Picks (and memoises) a {@link UserIriClass} for a given table + IRI template.
 *
 * <p>Plan A only handles single-column templates with no trailing text after
 * the placeholder: {@code "http://.../{C}"}. Templates with multiple
 * placeholders or text after {@code "{C}"} fail with
 * {@link R2RMLUnsupportedException}.
 *
 * <p>Class selection: integer columns ({@code int2}/{@code int4}/{@code int8})
 * map to {@link IntegerUserIriClass} with the matching engine SQL type; any
 * other column type falls back to {@link StringUserIriClass} with the engine's
 * default {@code .*} regex.
 */
final class IriClassPicker
{
    private final ColumnTypeResolver columnTypes;
    private final Map<MemoKey, UserIriClass> memo = new HashMap<>();


    IriClassPicker(ColumnTypeResolver columnTypes)
    {
        this.columnTypes = columnTypes;
    }


    UserIriClass pick(Table table, String template) throws R2RMLParseException
    {
        MemoKey key = new MemoKey(table, "tpl:" + template);
        UserIriClass cached = memo.get(key);
        if(cached != null)
            return cached;

        List<String> columns = extractTemplateColumns(template);

        if(columns.isEmpty())
            throw new R2RMLUnsupportedException(
                    "constant IRI template '" + template + "' — Plan A requires at least one {column}");

        if(columns.size() > 1)
            throw new R2RMLUnsupportedException(
                    "multi-column IRI template not supported in Plan A: '" + template + "'");

        String column = columns.get(0);
        int openIdx = template.indexOf("{" + column + "}");
        String prefix = template.substring(0, openIdx);
        String suffix = template.substring(openIdx + column.length() + 2);

        if(!suffix.isEmpty())
            throw new R2RMLUnsupportedException(
                    "IRI template with trailing text after the column is not supported in Plan A: '" + template + "'");

        String typeName = columnTypes.typeOf(table, column);
        String name = synthesiseName(table, template);

        UserIriClass cls = switch(typeName)
        {
            case "int2" -> new IntegerUserIriClass(name, "smallint", prefix);
            case "int4" -> new IntegerUserIriClass(name, "integer", prefix);
            case "int8" -> new IntegerUserIriClass(name, "bigint", prefix);
            default -> new StringUserIriClass(name, prefix);
        };

        memo.put(key, cls);
        return cls;
    }


    /**
     * Picks (and memoises) a {@link UserIriClass} for an {@code rr:column}-form
     * subject or object map. No template prefix is available, so the generated
     * class accepts the bare column value as the IRI.
     */
    UserIriClass pickForColumn(Table table, String column) throws R2RMLParseException
    {
        MemoKey key = new MemoKey(table, "col:" + column);
        UserIriClass cached = memo.get(key);
        if(cached != null)
            return cached;

        String typeName = columnTypes.typeOf(table, column);
        String qualified = (table.getSchema() != null ? table.getSchema() + "." : "") + table.getName();
        String name = "r2rml:" + qualified + ":col:" + column;

        UserIriClass cls = switch(typeName)
        {
            case "int2" -> new IntegerUserIriClass(name, "smallint", "");
            case "int4" -> new IntegerUserIriClass(name, "integer", "");
            case "int8" -> new IntegerUserIriClass(name, "bigint", "");
            default -> new StringUserIriClass(name, "");
        };

        memo.put(key, cls);
        return cls;
    }


    static List<String> extractTemplateColumns(String template)
    {
        // R2RML templates allow escaping '{' as '\\{' and '\\' as '\\\\'. Plan A
        // doesn't aim for full spec parity here — both example mappings use the
        // simple "{COL}" form — but the basic escape is cheap to honour so
        // contrived templates don't silently misparse.
        List<String> cols = new java.util.ArrayList<>();
        StringBuilder cur = null;
        boolean escaped = false;

        for(int i = 0; i < template.length(); i++)
        {
            char c = template.charAt(i);

            if(escaped)
            {
                escaped = false;
                continue;
            }

            if(c == '\\')
            {
                escaped = true;
                continue;
            }

            if(cur == null)
            {
                if(c == '{')
                    cur = new StringBuilder();
            }
            else
            {
                if(c == '}')
                {
                    cols.add(cur.toString());
                    cur = null;
                }
                else
                {
                    cur.append(c);
                }
            }
        }

        return cols;
    }


    private static String synthesiseName(Table table, String template)
    {
        String qualified = (table.getSchema() != null ? table.getSchema() + "." : "") + table.getName();
        return "r2rml:" + qualified + ":" + sha1Hex(template).substring(0, 8);
    }


    private static String sha1Hex(String s)
    {
        try
        {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for(byte b : digest)
                sb.append(String.format("%02x", b));
            return sb.toString();
        }
        catch(NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("SHA-1 unavailable on this JVM", e);
        }
    }


    private record MemoKey(Table table, String key)
    {
    }
}

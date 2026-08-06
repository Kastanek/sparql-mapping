package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.List;


/** SQL fragments shared by R2RML term-map translators. */
final class R2RMLSql
{
    private record CodePointRange(int first, int last)
    {
    }


    /**
     * Unicode ranges accepted by the existing R2RML IRI encoder without percent encoding.
     *
     * <p>These are the {@code ucschar} production of RFC 3987 section 2.2
     * (https://www.rfc-editor.org/rfc/rfc3987#section-2.2).
     */
    private static final List<CodePointRange> UNENCODED_UNICODE_RANGES = List.of(
            new CodePointRange(0xA0, 0xD7FF),
            new CodePointRange(0xF900, 0xFDCF),
            new CodePointRange(0xFDF0, 0xFFEF),
            new CodePointRange(0x10000, 0x1FFFD),
            new CodePointRange(0x20000, 0x2FFFD),
            new CodePointRange(0x30000, 0x3FFFD),
            new CodePointRange(0x40000, 0x4FFFD),
            new CodePointRange(0x50000, 0x5FFFD),
            new CodePointRange(0x60000, 0x6FFFD),
            new CodePointRange(0x70000, 0x7FFFD),
            new CodePointRange(0x80000, 0x8FFFD),
            new CodePointRange(0x90000, 0x9FFFD),
            new CodePointRange(0xA0000, 0xAFFFD),
            new CodePointRange(0xB0000, 0xBFFFD),
            new CodePointRange(0xC0000, 0xCFFFD),
            new CodePointRange(0xD0000, 0xDFFFD),
            new CodePointRange(0xE1000, 0xEFFFD));

    private static final String UNENCODED_UNICODE_SQL = unencodedUnicodeSql();


    private R2RMLSql()
    {
    }


    /** Returns SQL for a value's natural RDF lexical form (R2RML section 10.2). */
    static String naturalLexical(String columnSql, String sqlType)
    {
        return switch(sqlType)
        {
            case "timestamp" -> "replace((" + columnSql + ")::varchar, ' ', 'T')";
            case "timestamptz" ->
                "(replace(((" + columnSql + ") AT TIME ZONE 'UTC')::varchar, ' ', 'T') || 'Z')";
            case "bool" ->
                "(CASE WHEN " + columnSql + " THEN 'true' WHEN NOT " + columnSql + " THEN 'false' END)";
            case "float4", "float8" ->
                "(CASE WHEN " + columnSql + " = 'Infinity'::float8 THEN 'INF' WHEN " + columnSql
                        + " = '-Infinity'::float8 THEN '-INF' WHEN " + columnSql
                        + " = 'NaN'::float8 THEN 'NaN' ELSE (" + columnSql + ")::varchar END)";
            default -> "(" + columnSql + ")::varchar";
        };
    }


    /** Percent-encodes characters that are unsafe in an IRI template placeholder. */
    static String encodeIriPlaceholder(String value)
    {
        String encoded = "(SELECT string_agg(CASE WHEN r2rml_char ~ '^[A-Za-z0-9._~-]$' OR "
                + UNENCODED_UNICODE_SQL
                + " THEN r2rml_char ELSE sparql.encode_for_uri_string(r2rml_char) END, '' ORDER BY r2rml_pos) "
                + "FROM regexp_split_to_table(" + value
                + ", '') WITH ORDINALITY AS r2rml_chars(r2rml_char, r2rml_pos))";

        return "(CASE WHEN " + value + " IS NULL THEN NULL ELSE coalesce(" + encoded + ", ''::text) END)";
    }


    private static String unencodedUnicodeSql()
    {
        String codePoint = "ascii(r2rml_char)";
        List<String> allowedRanges = new ArrayList<>(UNENCODED_UNICODE_RANGES.size());

        for(CodePointRange range : UNENCODED_UNICODE_RANGES)
            allowedRanges.add(codePoint + " BETWEEN " + range.first() + " AND " + range.last());

        return String.join(" OR ", allowedRanges);
    }


    static String stringLiteral(String value)
    {
        return "'" + value.replace("'", "''") + "'::varchar";
    }
}

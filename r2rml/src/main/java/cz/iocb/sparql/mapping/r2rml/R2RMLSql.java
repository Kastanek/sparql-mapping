package cz.iocb.sparql.mapping.r2rml;

import java.util.ArrayList;
import java.util.List;
import cz.iocb.sparql.engine.database.Column;
import cz.iocb.sparql.engine.database.DatabaseTable;
import cz.iocb.sparql.engine.database.ExpressionColumn;
import cz.iocb.sparql.engine.database.SqlCode;
import cz.iocb.sparql.engine.database.SqlType;
import cz.iocb.sparql.engine.database.TableColumn;
import cz.iocb.sparql.engine.database.ValueColumn;


/**
 * The SQL that the loader generates: what R2RML requires beyond the engine's classes (lexical forms, IRI encoding,
 * data errors, the code-point collation), the queries of views, and the queries reading the database's metadata.
 *
 * <p>A checked value is bound once in a subselect, {@code SELECT CASE WHEN x IS NULL OR <x valid> THEN x ELSE <data
 * error> END FROM (SELECT (<value>)::varchar AS x)}, so that a large template expression is written once.
 */
final class R2RMLSql
{
    private record CodePointRange(int first, int last)
    {
    }


    /** The ranges that IRI templates keep without percent-encoding: the {@code ucschar} of RFC 3987, section 2.2. */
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

    /** An IRI scheme followed by its colon, which makes an IRI absolute (RFC 3987). */
    static final String ABSOLUTE_IRI_PATTERN = "^[A-Za-z][A-Za-z0-9+.-]*:";

    /**
     * The schema and the name of the relation that a schema (null when the name is unqualified, so that the search path
     * finds it as a query does) and a name denote, as the catalog stores them: truncated to 63 bytes.
     */
    static final String TABLE_NAME_QUERY = "SELECT n.nspname, c.relname FROM pg_catalog.pg_class c "
            + "JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace WHERE c.oid = pg_catalog.to_regclass("
            + "coalesce(pg_catalog.quote_ident(?::text) || '.', '') || pg_catalog.quote_ident(?::text))";

    /**
     * The columns of a table, given by its name as SQL text, in their order: the name, the name as an SQL identifier,
     * and whether the current role may read the column.
     */
    static final String TABLE_COLUMNS_QUERY = "SELECT a.attname, pg_catalog.quote_ident(a.attname), "
            + "pg_catalog.has_column_privilege(a.attrelid, a.attnum, 'SELECT') FROM pg_catalog.pg_attribute a "
            + "WHERE a.attrelid = pg_catalog.to_regclass(?::text) AND a.attnum > 0 AND NOT a.attisdropped "
            + "ORDER BY a.attnum";


    private R2RMLSql()
    {
    }


    // Basics

    /** SQL text of a column, as it is written in an expression over its table. */
    static String sql(Column column)
    {
        return column.getCode().getText();
    }


    /**
     * The text as a varchar constant, written by {@link ValueColumn#quote} so that it stands for the text whatever the
     * setting {@code standard_conforming_strings} of the server is.
     */
    static String stringLiteral(String value)
    {
        return ValueColumn.quote(value) + "::varchar";
    }


    /** The value as varchar: PostgreSQL's own text form of it. */
    static String text(String sql)
    {
        return "(" + sql + ")::varchar";
    }


    /** String concatenation of the operands, each written as it is. */
    static String concat(List<String> operands)
    {
        return String.join(" || ", operands);
    }


    /** An expression of the given type, cast to it as the engine expects of an expression column. */
    static ExpressionColumn expression(String sql, SqlType type)
    {
        return new ExpressionColumn(new SqlCode("(" + sql + ")::" + type.getName()), type);
    }


    /**
     * A varchar expression in the {@code "C"} collation: SPARQL compares and orders strings by code points, and the
     * engine assumes that of every expression column without checking it.
     */
    static ExpressionColumn varchar(String sql)
    {
        return new ExpressionColumn(new SqlCode("(" + text(sql) + " COLLATE \"C\")"), SqlType.VARCHAR);
    }


    static boolean isCharacterSqlType(String sqlType)
    {
        return isCollatableSqlType(sqlType) || sqlType.equals("char");
    }


    /** A character type that takes a collation; the single-byte {@code "char"} is a character type that does not. */
    static boolean isCollatableSqlType(String sqlType)
    {
        return sqlType.equals("varchar") || sqlType.equals("text") || sqlType.equals("bpchar")
                || sqlType.equals("name");
    }


    // Column access

    /**
     * The column read in the {@code "C"} collation. The engine refuses a mapped column whose collation orders strings
     * other than by code points, as SPARQL does.
     */
    static ExpressionColumn codePointCollated(TableColumn column)
    {
        return new ExpressionColumn(new SqlCode("(" + column + " COLLATE \"C\")"), column.getType());
    }


    /** Unlike a cast to text, the output function preserves each value's padding even without a type modifier. */
    static ExpressionColumn paddedChar(TableColumn column)
    {
        return varchar("pg_catalog.bpcharout(" + column + ")::text");
    }


    /**
     * A timestamp without time zone read as one in UTC, the type of the engine's dateTime classes; R2RML gives the
     * value no zone, and UTC keeps its digits.
     */
    static String atUtc(String sql)
    {
        return sql + " AT TIME ZONE 'UTC'";
    }


    // Lexical forms

    /** Returns SQL for a value's natural RDF lexical form (R2RML section 10.2). */
    static String naturalLexical(String columnSql, String sqlType)
    {
        return switch(sqlType)
        {
            case "date", "timestamp" -> isoText(columnSql);
            // UTC with Z
            case "timestamptz" -> "(" + isoText(atUtc("(" + columnSql + ")")) + " || 'Z')";
            // t/f -> true/false
            case "bool" ->
                "(CASE WHEN " + columnSql + " THEN 'true' WHEN NOT " + columnSql + " THEN 'false' END)";
            // XSD spelling of the special values
            case "float4", "float8" ->
                "(CASE WHEN " + columnSql + " = 'Infinity'::float8 THEN 'INF' WHEN " + columnSql
                        + " = '-Infinity'::float8 THEN '-INF' WHEN " + columnSql
                        + " = 'NaN'::float8 THEN 'NaN' ELSE (" + columnSql + ")::varchar END)";
            // UTC with Z, as PostgreSQL allows offsets like +15 or +01:02:03 that xsd:time does not
            case "timetz" -> "regexp_replace(((" + columnSql + ") AT TIME ZONE 'UTC')::varchar, '[+]00$', 'Z')";
            case "bytea" -> "upper(encode(" + columnSql + ", 'hex'))";
            default -> text(columnSql);
        };
    }


    /**
     * A date or timestamp in the ISO 8601 form of XML Schema (2020-01-01T10:00:00), which PostgreSQL writes to JSON
     * whatever the {@code DateStyle} of the session. JSON writes a year before the common era as that year and a final
     * {@code " BC"}; the loader writes it as XML Schema 1.1 and the engine do, 0000 for 1 BC and -0043 for 44 BC (four
     * digits suffice, as PostgreSQL goes back to 4713 BC). An infinite value has no lexical form: a data error.
     */
    private static String isoText(String sql)
    {
        String year = "split_part(r2rml_iso, '-', 1)::int";

        return "(SELECT CASE WHEN r2rml_iso IS NULL OR r2rml_iso ~ '^[0-9]' AND r2rml_iso !~ ' BC$' THEN r2rml_iso"
                + " WHEN r2rml_iso ~ '^[0-9]' THEN (CASE WHEN " + year + " = 1 THEN '0000' ELSE '-' || lpad(("
                + year + " - 1)::text, 4, '0') END) || regexp_replace(substr(r2rml_iso, strpos(r2rml_iso, '-')),"
                + " ' BC$', '') ELSE " + dataError("an infinite date or timestamp has no lexical form", "r2rml_iso")
                + " END FROM (SELECT to_json(" + sql + ") #>> '{}' AS r2rml_iso) AS r2rml_t)";
    }


    // IRIs

    /**
     * Percent-encodes characters that are unsafe in an IRI template placeholder: the value is split into characters,
     * each unreserved or {@code ucschar} one kept and any other encoded by pgsparql, and joined back in order.
     */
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


    /** The {@code ucschar} ranges as they are written inside a character class of a Java pattern. */
    static String ucscharClass()
    {
        StringBuilder ranges = new StringBuilder();

        for(CodePointRange range : UNENCODED_UNICODE_RANGES)
            ranges.append(String.format("\\x{%x}-\\x{%x}", range.first(), range.last()));

        return ranges.toString();
    }


    /**
     * The IRI of an integer template, prefix, number and suffix, which an integer IRI class represents by the number
     * alone. The suffix may be null.
     */
    static String integerTemplateIri(String prefix, Column column, String suffix)
    {
        return stringLiteral(prefix) + " || " + text(sql(column))
                + (suffix == null ? "" : " || " + stringLiteral(suffix));
    }


    /**
     * A generated IRI (R2RML section 7.3): a relative IRI gets the base IRI by simple concatenation, and an invalid
     * result, as pgsparql's {@code iri_string} parses it, raises a data error (section 4.3).
     */
    static String checkedIri(String value, String baseIri)
    {
        return "SELECT CASE WHEN r2rml_iri IS NULL OR sparql.iri_string(''::varchar, r2rml_iri) IS NOT NULL"
                + " THEN r2rml_iri ELSE " + dataError("generated IRI is not valid", "r2rml_value")
                + " END FROM (SELECT r2rml_value, CASE WHEN r2rml_value ~ " + ValueColumn.quote(ABSOLUTE_IRI_PATTERN)
                + " AND sparql.iri_string(''::varchar, r2rml_value) IS NOT NULL THEN r2rml_value ELSE "
                + stringLiteral(baseIri) + " || r2rml_value END AS r2rml_iri FROM (SELECT " + text(value)
                + " AS r2rml_value) AS r2rml_v) AS r2rml_r";
    }


    // Data errors and checked literals

    /**
     * An expression that aborts the query with an R2RML data error when it is evaluated. SQL has no expression that
     * raises, so it casts the message to int4, which fails with the message in the error. It interpolates the
     * offending row value, which keeps it row-dependent: the planner would otherwise fold a constant failing cast
     * into an unconditional error. Its type is varchar, so it can stand in any branch producing a string.
     */
    static String dataError(String message, String value)
    {
        return "((" + ValueColumn.quote("R2RML data error: " + message + ": ") + " || (" + value + "))::int4)::varchar";
    }


    /**
     * A literal of a datatype override requiring a lexical conversion (R2RML section 10.3), as an rdfbox: pgsparql's
     * {@code cast_as_<datatype>_from_string} function validates the lexical form, {@code strdt_string} builds the
     * literal, and an ill-typed form raises a data error.
     */
    static String convertedLiteral(String lexical, String castFunction, String datatypeIri)
    {
        return "SELECT CASE WHEN r2rml_lexical IS NULL OR sparql." + castFunction
                + "(r2rml_lexical) IS NOT NULL THEN sparql.strdt_string(r2rml_lexical, "
                + stringLiteral(datatypeIri) + ") ELSE ("
                + dataError("ill-typed literal of datatype <" + datatypeIri + ">", "r2rml_lexical")
                + ")::sparql.rdfbox END FROM (SELECT " + text(lexical) + " AS r2rml_lexical) AS r2rml_l";
    }


    /** The lexical form, or a data error when it does not match the pattern of the datatype's lexical space. */
    static String checkedLexical(String lexical, String pattern, String datatypeIri)
    {
        return "SELECT CASE WHEN r2rml_lexical IS NULL OR r2rml_lexical ~ " + ValueColumn.quote(pattern)
                + " THEN r2rml_lexical ELSE "
                + dataError("ill-typed literal of datatype <" + datatypeIri + ">", "r2rml_lexical")
                + " END FROM (SELECT " + text(lexical) + " AS r2rml_lexical) AS r2rml_l";
    }


    // Views, graphs and blank nodes

    /** Use the same subquery for JDBC metadata and the virtual table. A final line comment must end before ')'. */
    static String viewQuery(String query)
    {
        return "SELECT * FROM (" + query + "\n) AS r2rml_query";
    }


    /** The given columns of a base table, written as SQL identifiers. */
    static String tableColumnsQuery(DatabaseTable table, List<String> columns)
    {
        return "SELECT " + String.join(", ", columns) + " FROM " + table;
    }


    /**
     * The join of two sources, each a table or a subquery, under the comparison a join condition gives. Its result is
     * not used, only whether the database accepts it.
     */
    static String joinQuery(String child, String parent, List<Column> childColumns, List<Column> parentColumns)
    {
        List<String> comparisons = new ArrayList<>();
        for(int i = 0; i < childColumns.size(); i++)
            comparisons.add("c." + childColumns.get(i) + " = r." + parentColumns.get(i));

        return "SELECT 1 AS joined FROM " + child + " AS c JOIN " + parent + " AS r ON "
                + String.join(" AND ", comparisons);
    }


    /**
     * A blank-node value scoped by the IRI of its row-dependent graph (section 9.1). An IRI contains no space, so
     * distinct graph and value pairs give distinct strings.
     */
    static String graphScopedValue(String graphIri, String value)
    {
        return concat(List.of("(" + graphIri + ")", "' '", "(" + value + ")"));
    }
}

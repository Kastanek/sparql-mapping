package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;


class R2RMLSqlTest
{
    /** The ucschar production of RFC 3987 section 2.2, transcribed independently of the implementation. */
    private static final int[][] UCSCHAR = { { 0xA0, 0xD7FF }, { 0xF900, 0xFDCF }, { 0xFDF0, 0xFFEF },
            { 0x10000, 0x1FFFD }, { 0x20000, 0x2FFFD }, { 0x30000, 0x3FFFD }, { 0x40000, 0x4FFFD },
            { 0x50000, 0x5FFFD }, { 0x60000, 0x6FFFD }, { 0x70000, 0x7FFFD }, { 0x80000, 0x8FFFD },
            { 0x90000, 0x9FFFD }, { 0xA0000, 0xAFFFD }, { 0xB0000, 0xBFFFD }, { 0xC0000, 0xCFFFD },
            { 0xD0000, 0xDFFFD }, { 0xE1000, 0xEFFFD } };


    @Test
    void iriPlaceholderEncoderPassesThroughExactlyIunreserved()
    {
        List<String> ranges = new ArrayList<>(UCSCHAR.length);

        for(int[] range : UCSCHAR)
            ranges.add("ascii(r2rml_char) BETWEEN " + range[0] + " AND " + range[1]);

        String allowed = "r2rml_char ~ '^[A-Za-z0-9._~-]$' OR " + String.join(" OR ", ranges) + " THEN r2rml_char";
        String sql = R2RMLSql.encodeIriPlaceholder("\"c\"");

        assertTrue(sql.contains(allowed), sql);
    }
}

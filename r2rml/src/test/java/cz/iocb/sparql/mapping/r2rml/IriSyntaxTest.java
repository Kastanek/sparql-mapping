package cz.iocb.sparql.mapping.r2rml;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;


class IriSyntaxTest
{
    @ParameterizedTest
    @ValueSource(strings = { "http://example.com", "http://example.com/a/../b?q=1&r#f", "HTTP://Example.com:80/",
            "http://user:pw@example.com/x", "http://example.com:/x", "http://a%20b/%c3%a9", "http:///x", "http:x",
            "http:/x", "file:/x", "file:///x", "urn:x:1", "urn:uuid:graph", "mailto:a@b.c", "x:", "a+b-c.d:e",
            "http://example.com/ko\u0159en", "http://example.com/\uD83D\uDE00", "http://example.com/?\uE000",
            "http://1.2.3.4/", "http://999.1.1.1/", "http://[::1]:80/", "http://[1:2:3:4:5:6:7:8]/",
            "http://[1::7:8]/", "http://[::ffff:1.2.3.4]/", "http://[v1.a:b]/", "x://", "http://example.com/a//b" })
    void iriIsAccepted(String iri)
    {
        assertTrue(IriSyntax.isIri(iri), iri);
    }


    @ParameterizedTest
    @ValueSource(strings = { "", "a", "/a", "//example.com/a", "#a", ":a", "1a:b", "ko\u0159en:a", "http://a b/",
            "http://example.com/a b", "http://example.com/{id}", "http://example.com/a|b", "http://example.com/a\\b",
            "http://example.com/<a>", "http://example.com/%2", "http://example.com/%zz", "http://example.com/#a#b",
            "http://example.com:abc/", "http://a@b@c/", "http://example.com/\uE000", "http://example.com/#\uE000",
            "http://example.com/\uD83D", "http://example.com/\u0080", "http://example.com/a\n", "http://[::1/",
            "http://[1:2:3]/", "http://[1::2::3]/", "http://[::1]a/", "http://[::1.2.3.256]/", "http://a[b]/" })
    void anythingElseIsRejected(String iri)
    {
        assertFalse(IriSyntax.isIri(iri), iri);
    }


    @Test
    void longIriDoesNotExhaustTheStack()
    {
        String path = "a%20/".repeat(100_000);

        assertTrue(IriSyntax.isIri("http://example.com/" + path + "?" + path + "#" + path));
        assertFalse(IriSyntax.isIri("http://example.com/" + path + " "));
    }
}

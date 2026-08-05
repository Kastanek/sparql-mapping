# W3C R2RML Test-Suite Status

The `r2rml` module runs the 63 R2RML cases in the official [R2RML and Direct
Mapping Test Cases](https://www.w3.org/TR/rdb2rdf-test-cases/) snapshot. The
harness reads the suite's RDF manifests instead of duplicating the cases in
Java. For each case it:

1. creates an isolated PostgreSQL schema and executes the associated SQL script;
2. loads the associated R2RML mapping with the mandated
   `http://example.com/base/` base IRI;
3. materializes the default and named graphs through SPARQL;
4. compares the result with the expected N-Quads dataset using RDF dataset
   isomorphism, including blank-node identity; or
5. verifies that a case declared erroneous by the manifest raises an error.

The materializer also rejects duplicate quad rows. An RDF graph is a set of
triples, so exposing the same quad more than once through a basic graph pattern
is a conformance failure even though inserting the rows into a Jena dataset
would otherwise hide it.

## Result

Last verified: 2026-08-05.

| Status | Cases |
|---|---:|
| Pass the official expectation | 39 |
| Known unsupported | 24 |
| Total official R2RML cases | 63 |

The following 39 cases pass:

`R2RMLTC0000`, `R2RMLTC0001a`, `R2RMLTC0001b`, `R2RMLTC0002a`,
`R2RMLTC0002b`, `R2RMLTC0002c`, `R2RMLTC0002e`, `R2RMLTC0002f`,
`R2RMLTC0002g`, `R2RMLTC0002h`, `R2RMLTC0003a`, `R2RMLTC0003c`,
`R2RMLTC0004a`, `R2RMLTC0004b`, `R2RMLTC0006a`, `R2RMLTC0007a`,
`R2RMLTC0007b`, `R2RMLTC0007c`, `R2RMLTC0007d`, `R2RMLTC0007e`,
`R2RMLTC0007f`, `R2RMLTC0007g`, `R2RMLTC0007h`, `R2RMLTC0008b`,
`R2RMLTC0008c`, `R2RMLTC0009a`, `R2RMLTC0009b`, `R2RMLTC0010a`,
`R2RMLTC0010b`, `R2RMLTC0010c`, `R2RMLTC0011b`, `R2RMLTC0012c`,
`R2RMLTC0012d`, `R2RMLTC0013a`, `R2RMLTC0015b`, `R2RMLTC0016a`,
`R2RMLTC0016c`, `R2RMLTC0016d`, and `R2RMLTC0020a`.

Some are negative tests. A pass for such a case means that the processor
correctly rejected the invalid mapping; it does not imply support for a related
valid construct.

## Known unsupported cases

| Limitation | Official cases |
|---|---|
| Query-backed logical tables (`rr:sqlQuery`) | `R2RMLTC0002d`, `R2RMLTC0002i`, `R2RMLTC0002j`, `R2RMLTC0003b`, `R2RMLTC0009c`, `R2RMLTC0009d`, `R2RMLTC0011a`, `R2RMLTC0014a`, `R2RMLTC0014b`, `R2RMLTC0014c`, `R2RMLTC0014d`, `R2RMLTC0015a`, `R2RMLTC0019a` |
| Duplicate source rows remain visible as duplicate triples | `R2RMLTC0005a`, `R2RMLTC0005b`, `R2RMLTC0012a`, `R2RMLTC0012b`, `R2RMLTC0012e` |
| Template-valued `rr:graphMap` | `R2RMLTC0008a` |
| Floating-point natural lexical forms | `R2RMLTC0016b` |
| Binary natural mapping | `R2RMLTC0016e` |
| SQL `CHAR` right-padding | `R2RMLTC0018a` |
| Invalid generated IRI does not raise a data error | `R2RMLTC0019b`, `R2RMLTC0020b` |

The machine-readable source of this list is
`r2rml/src/test/resources/w3c-rdb2rdf/known-unsupported.properties`. Every
official R2RML case not listed there is required to pass the regular build.

## Running the suite

The regular build treats known unsupported cases as skipped:

```sh
mvn -pl r2rml verify
```

Strict mode executes all 63 cases, making the 24 unsupported cases ordinary
test failures:

```sh
mvn -pl r2rml verify -Dit.test=W3CR2RMLTestSuiteIT -Dr2rml.w3c.strict=true
```

The W3C snapshot targets SQL:2008, while the harness uses PostgreSQL. The
vendored archive remains byte-for-byte unchanged. At execution time only the
D016 binary fixture is translated from `VARBINARY` and SQL binary literals to
PostgreSQL `bytea` and `decode(..., 'hex')`. The remaining PostgreSQL-specific
differences are reported as unsupported rather than silently rewriting expected
RDF terms.

This suite is standardized end-to-end evidence, but it is not exhaustive. For
example, it does not cover every open limitation in
`docs/r2rml-conformance.md`, such as dynamic predicate maps, blank-node scope
across target graphs, or catalog-qualified table names.

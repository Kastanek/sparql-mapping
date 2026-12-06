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

Last verified: 2026-11-21, against the `next` branch of `sparql-engine`
(`ce4ebe02`) and `pgsparql` `next` (`743e225`).

| Status | Cases |
|---|---:|
| Pass the official expectation | 63 |
| Known unsupported | 0 |
| Total official R2RML cases | 63 |

Every official R2RML case passes; `known-unsupported.properties` is empty. Some
are negative tests. A pass for such a case means that the processor correctly
rejected the invalid mapping, or raised the data error the case requires, when
the output was accessed.

On the earlier engine baseline (`develop`, verified 2026-08-06) 39 cases passed
and 24 were known unsupported. The engine's `next` branch removed the blocking
limitations, and the loader now implements the corresponding constructs:

| Former limitation | Official cases | Resolved by |
|---|---|---|
| Query-backed logical tables (`rr:sqlQuery`) | `R2RMLTC0002d`, `R2RMLTC0002i`, `R2RMLTC0002j`, `R2RMLTC0003b`, `R2RMLTC0009c`, `R2RMLTC0009d`, `R2RMLTC0011a`, `R2RMLTC0014a`, `R2RMLTC0014b`, `R2RMLTC0014c`, `R2RMLTC0014d`, `R2RMLTC0015a`, `R2RMLTC0019a` | each view is an engine virtual table |
| Duplicate source rows visible as duplicate triples | `R2RMLTC0005a`, `R2RMLTC0005b`, `R2RMLTC0012a`, `R2RMLTC0012b`, `R2RMLTC0012e` | every quad mapping is registered as distinct |
| Template-valued `rr:graphMap` | `R2RMLTC0008a` | graph maps are general term maps |
| Floating-point natural lexical forms | `R2RMLTC0016b` | a `real` widens to `xsd:double` through its shortest text form |
| Binary natural mapping | `R2RMLTC0016e` | `bytea` maps to `xsd:hexBinary` as an exact typed literal |
| SQL `CHAR` right-padding | `R2RMLTC0018a` | `CHAR(n)` values are re-padded to their declared length |
| Invalid generated IRI does not raise a data error | `R2RMLTC0019b`, `R2RMLTC0020b` | generated IRIs are checked by `sparql.iri_string` |

Supporting `rr:sqlQuery` also turned one former pass for the wrong reason into a
real check: `R2RMLTC0003a` (an undefined `rr:sqlVersion` identifier) used to be
rejected only because every view was; the parser now validates the identifier.
Likewise `R2RMLTC0015b` (`rr:language "english"`) now fails because the tag is
not a valid BCP 47 tag, rather than because its view was unsupported.

## Running the suite

The regular build treats known unsupported cases as skipped:

```sh
mvn -pl r2rml verify
```

Strict mode executes all 63 cases, making any case listed as known unsupported
an ordinary test failure (with the list empty, both modes run the same cases):

```sh
mvn -pl r2rml verify -Dit.test=W3CR2RMLTestSuiteIT -Dr2rml.w3c.strict=true
```

The W3C snapshot targets SQL:2008, while the harness uses PostgreSQL. The
vendored archive remains byte-for-byte unchanged. At execution time only the
D016 binary fixture is translated from `VARBINARY` and SQL binary literals to
PostgreSQL `bytea` and `decode(..., 'hex')`. The remaining PostgreSQL-specific
differences are handled by the loader's PostgreSQL profile rather than by
rewriting expected RDF terms.

This suite is standardized end-to-end evidence, but it is not exhaustive. It does
not exercise, for example, row-dependent predicate maps, blank-node scope across
target graphs, or catalog-qualified table names; the focused integration tests
cited in `docs/r2rml-conformance.md` cover those.

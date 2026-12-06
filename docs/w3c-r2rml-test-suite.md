# W3C R2RML Test Suite

The `r2rml` module runs the 63 R2RML cases of the official
[R2RML and Direct Mapping Test Cases](https://www.w3.org/TR/rdb2rdf-test-cases/). The harness,
`W3CR2RMLTestSuiteIT`, reads the RDF manifests of the suite rather than repeating the cases in Java. For each case
it:

1. creates a PostgreSQL schema of its own and runs the SQL script of the case in it;
2. loads the R2RML mapping of the case with the base IRI `http://example.com/base/` that the suite prescribes;
3. depending on the expectation of the case:
   - reads the default and named graphs through SPARQL and compares them with the expected N-Quads, as RDF datasets
     up to the labels of blank nodes; a quad returned more than once fails the case, as an RDF graph is a set;
   - for a mapping the suite declares invalid, requires the loader to reject it with an `R2RMLParseException`;
   - for a data error, requires the mapping to load and reading its dataset to fail with an R2RML data error.

## Result

All 63 cases pass, verified on 2026-12-07 against the engine's `next` branch at `4e6e749f` and `pgsparql` `next` at
`743e225`:

| Expectation | Cases |
|---|---:|
| the expected dataset | 50 |
| the mapping is rejected | 11 |
| a data error | 2 |
| **Total** | **63** |

## Running the suite

```sh
mvn -pl r2rml verify -Dit.test=W3CR2RMLTestSuiteIT
```

A failure names the case, for example `R2RMLTC0015b: ...`.

## Notes

The archive of the suite (`r2rml/src/test/resources/w3c-rdb2rdf/rdb2rdf-ts.zip`) is kept unchanged; its SHA-256 is
in the README of that directory. The suite targets SQL:2008, and only one fixture needs translating to PostgreSQL:
the binary column of database D016, whose `VARBINARY` type and binary literals become `bytea` and
`decode(..., 'hex')` when the harness runs the script. The expected RDF is never rewritten.

The suite is evidence that the loader generates the right dataset, but it reads each dataset with one query. It does
not exercise, for example, row-dependent predicate maps, the scope of blank nodes across graphs, catalog-qualified
table names, or queries that bind a generated IRI; the integration tests named in
[`r2rml-conformance.md`](r2rml-conformance.md) cover those.

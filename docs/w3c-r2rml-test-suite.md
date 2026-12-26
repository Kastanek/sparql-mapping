# W3C R2RML Test Suite

The `r2rml` module runs the 63 R2RML cases of the official
[R2RML and Direct Mapping Test Cases](https://www.w3.org/TR/rdb2rdf-test-cases/). The harness
`W3CR2RMLTestSuiteIT` reads the RDF manifests and creates one PostgreSQL schema per database
identifier. Cases using that identifier share the initialized schema. Each mapping uses the suite's
base IRI `http://example.com/base/`.

| Manifest expectation | Harness check |
|---|---|
| Expected dataset | Compare default and named graphs with the expected N-Quads up to blank-node labels and reject repeated quads. |
| Invalid mapping | Require `R2RMLSyntaxException` or `R2RMLSchemaException` at load time. |
| Data error | Require successful loading followed by an R2RML data error when reading the dataset. |

## Result

All 63 cases passed on 2026-12-22 with the loader of the commit that records this run, engine `4e6e749f`,
`pgsparql` `743e225` and PostgreSQL 16 Alpine.
The local run used Maven 3.9.12 and JDK 26.0.1 on macOS arm64.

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

For each expected dataset the harness issues two SPARQL queries, one for the default graph and a
`GRAPH ?g` query for named graphs. It checks for repeated quads before inserting them into the Jena dataset.
The 64 checks reported by Failsafe include one manifest check in addition to the 63 cases.

The rejection cases test the category of the outcome. A rejection can occur before the rule named by a fixture
is reached. In `R2RMLTC0002h`, PostgreSQL folds the unquoted `ID` to `id` and cannot resolve the quoted
column `"ID"`. The view therefore fails before the duplicate column check. The separate
`SqlQueryIT.duplicateColumnNamesRejected` test isolates that rule.

These results describe the archived cases. Bound IRIs, joins between SPARQL patterns, aggregate multiplicity,
graph-scoped blank nodes and PostgreSQL-specific behavior need separate tests. See the
[implementation coverage notes](r2rml-conformance.md).

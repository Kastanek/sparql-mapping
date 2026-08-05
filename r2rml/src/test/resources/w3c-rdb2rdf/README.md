# W3C RDB2RDF test-suite snapshot

`rdb2rdf-ts.zip` is the unmodified official W3C RDB2RDF test-suite archive linked
from the [R2RML and Direct Mapping Test Cases Working Group
Note](https://www.w3.org/TR/rdb2rdf-test-cases/).

- Source: `https://dvcs.w3.org/hg/rdb2rdf-tests/raw-file/default/rdb2rdf-ts.zip`
- SHA-256: `128270b483042fd7612e10c071c3b81eb44c1c534f341ec6d5c2286675781f71`
- Snapshot date: 2012-08-10 (latest file timestamp in the archive)

The harness selects the 63 resources typed `rdb2rdftest:R2RML` from the Turtle
manifests. Direct Mapping cases are outside this module's scope.

The archive targets SQL:2008. The harness keeps it byte-for-byte intact and
adapts only the D016 binary fixture at execution time: `VARBINARY` becomes
PostgreSQL `bytea`, and SQL binary literals become `decode(..., 'hex')`.

# sparql-mapping

Mapping-language frontends for the [IDSM SPARQL engine](https://github.com/idsm-src): they parse user-authored mapping documents into a `cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration` that the engine can serve.



## Build

Requires **JDK 21**. Depends on a local install of `cz.iocb.sparql:sparql-engine:0.9.0-SNAPSHOT` — publish it once with `mvn -f ../sparql install -DskipTests`.

```bash
mvn -pl r2rml test      # fast: unit tests only, no Docker (Surefire)
mvn -pl r2rml verify    # full: unit + DB-backed integration tests (Failsafe)
mvn install             # build + verify + install to ~/.m2
```

The **integration tests need Docker**: they build a `postgres:16-alpine` + [`pgsparql`](https://github.com/idsm-src/pgsparql) image (`r2rml/src/test/resources/docker/`) via Testcontainers and run real SPARQL through the engine. Unit tests (`*Test`) are pure and Docker-free; integration tests (`*IT`) run only under `verify` — **point CI at `mvn verify`, not `mvn test`**, or the `*IT` suite is skipped. (IDEs run `*IT` classes directly regardless.)

`mvn verify` includes a manifest-driven harness for all 63 official W3C R2RML
test cases. Known unsupported cases are reported as skipped; strict mode runs
them as ordinary failures:

```bash
mvn -pl r2rml verify -Dit.test=W3CR2RMLTestSuiteIT -Dr2rml.w3c.strict=true
```

The current case-level result is documented in
[`docs/w3c-r2rml-test-suite.md`](docs/w3c-r2rml-test-suite.md).

## Coordinates

```xml
<dependency>
  <groupId>cz.iocb.sparql</groupId>
  <artifactId>sparql-r2rml</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

---

# `r2rml/` — R2RML loader

Loads an [R2RML](https://www.w3.org/TR/r2rml/) mapping (Turtle) and produces a configured engine `SparqlDatabaseConfiguration`.

```java
SparqlDatabaseConfiguration config =
    new R2RMLLoader().load(serviceIri /* or null */, dataSource, r2rmlTurtleInputStream);

// Use the processor base required by R2RML when generated IRIs can be relative.
SparqlDatabaseConfiguration configWithBase =
    new R2RMLLoader().load(serviceIri, dataSource, r2rmlTurtleInputStream,
            "https://data.example/base/");
```

`dataSource` is a live JDBC pool: the loader introspects the database schema (column SQL types) to pick engine IRI/literal classes, so it must be reachable at load time.

Two bases take part in a load. The *document base* resolves relative IRIs written in the mapping document; the *processor base* resolves relative IRIs the mapping generates from database values, using R2RML's required simple-concatenation rule. The four-argument overload applies one value to both, the five-argument overload takes them separately, and a further overload accepts an already parsed Jena `Model` alongside the processor base. The three-argument overload retains the default base `http://iocb.cz/r2rml/` for callers whose mappings generate only absolute IRIs.

## Pipeline

```mermaid
flowchart LR
    ttl["R2RML Turtle"] -- "Jena" --> parser["R2RMLParser<br/>validation scans"]
    parser --> records["immutable model records<br/>(model/*)"]
    records --> translator["R2RMLTranslator<br/>IriClassPicker · LiteralClassPicker"]
    db[("live database<br/>JDBC metadata")] -. "column types,<br/>default schema" .-> translator
    translator --> config["SparqlDatabaseConfiguration<br/>addIriClass · addQuadMapping · addDataType"]
```

Component-level diagrams — where the loader sits relative to the engine, the
term-map decision flows, and the error model — are in
[`docs/architecture.md`](docs/architecture.md).

## Supported boundary

The loader covers base-table R2RML constructs that the current engine can represent, including templates, natural and explicit datatypes, language tags, blank nodes, constant graphs, joins, processor-base resolution, IRI-safe template substitution, and delimited SQL identifiers. The integration suite includes the R2RML specification's example mappings and targeted checks derived from the W3C Recommendation.

Single-placeholder templates backed by PostgreSQL `int2`, `int4`, or `int8` columns use the engine's `IntegerUserIriClass` and retain the original source column, so bound IRIs can be translated back to typed integer comparisons. String, repeated-placeholder, compound, and other templates keep the complete generated-IRI expression path, which preserves full template and percent-encoding correctness without introducing a separate inverse codec.

An `rr:datatype` may name any datatype IRI. Built-in overrides retain the exact natural lexical form for result serialization alongside the parsed native value used for SPARQL comparisons and arithmetic; recognised XSD lexical spaces, including `xsd:time` and `xsd:hexBinary`, are validated and invalid values abort the query. Other datatype IRIs use a varchar-backed `UserLiteralClass`. `rr:inverseExpression` is validated and then ignored, which is conformant because it is an optimization hint that cannot change the generated dataset.

The loader rejects constructs that still require engine primitives rather than silently dropping them: `rr:sqlQuery` (and therefore `rr:sqlVersion`), non-constant `rr:graphMap`, non-constant `rr:predicateMap`, and catalog-qualified table names. SQL `TIME`/`TIME WITH TIME ZONE` columns are also rejected because the engine has no native `xsd:time` class. These are explicit engine-deferred limitations, not claims of full W3C processor conformance; `docs/r2rml-conformance.md` audits every section of the Recommendation and gives a reason for each one that remains open.

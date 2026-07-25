# sparql-mapping

Mapping-language frontends for the [IDSM SPARQL engine](https://github.com/idsm-src). Master's-thesis deliverables: parsing user-authored mapping documents into a `cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration` that the engine can serve.



## Build

Requires **JDK 21**. Depends on a local install of `cz.iocb.sparql:sparql-engine:0.9.0-SNAPSHOT` — publish it once with `mvn -f ../sparql install -DskipTests`.

```bash
mvn -pl r2rml test      # fast: unit tests only, no Docker (Surefire)
mvn -pl r2rml verify    # full: unit + DB-backed integration tests (Failsafe)
mvn install             # build + verify + install to ~/.m2
```

The **integration tests need Docker**: they build a `postgres:16-alpine` + [`pgsparql`](https://github.com/idsm-src/pgsparql) image (`r2rml/src/test/resources/docker/`) via Testcontainers and run real SPARQL through the engine. Unit tests (`*Test`) are pure and Docker-free; integration tests (`*IT`) run only under `verify` — **point CI at `mvn verify`, not `mvn test`**, or the `*IT` suite is skipped. (IDEs run `*IT` classes directly regardless.)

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

The four-argument overload applies the processor base to relative IRIs in the mapping graph and to generated column/template IRIs. R2RML's required simple-concatenation rule is used for generated terms. The three-argument overload retains the default base `http://iocb.cz/r2rml/` for callers whose mappings generate only absolute IRIs.

## Pipeline

```
R2RML Turtle ──Jena──▶ RDF Model ──R2RMLParser──▶ immutable model records ──R2RMLTranslator──▶ SparqlDatabaseConfiguration
                                    (model/*)                                (addQuadMapping / addIriClass)
```
> R2RML section numbers above are as cited from the [Recommendation](https://www.w3.org/TR/r2rml/); confirm the exact subsection for predicate-object maps against your copy before quoting in the thesis.

## Supported boundary

The loader covers base-table R2RML constructs that the current engine can represent, including templates, natural and explicit datatypes, language tags, blank nodes, constant graphs, joins, processor-base resolution, IRI-safe template substitution, and delimited SQL identifiers. The integration suite includes the exact Phase 1 supervisor mappings and targeted checks derived from the W3C Recommendation.

Single-placeholder templates backed by PostgreSQL `int2`, `int4`, or `int8` columns use the engine's `IntegerUserIriClass` and retain the original source column, so bound IRIs can be translated back to typed integer comparisons. String, repeated-placeholder, compound, and other templates keep the complete generated-IRI expression path, which preserves full template and percent-encoding correctness without introducing a separate inverse codec.

The loader rejects constructs that still require engine primitives rather than silently dropping them: `rr:sqlQuery`, `rr:sqlVersion`, `rr:inverseExpression`, non-constant `rr:graphMap`, and catalog-qualified table names. SQL `TIME`/`TIME WITH TIME ZONE` literals are also rejected because the engine has no `xsd:time` literal class. These are explicit engine-deferred limitations, not claims of full W3C processor conformance.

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
```

`dataSource` is a live JDBC pool: the loader introspects the database schema (column SQL types) to pick engine IRI/literal classes, so it must be reachable at load time.

## Pipeline

```
R2RML Turtle ──Jena──▶ RDF Model ──R2RMLParser──▶ immutable model records ──R2RMLTranslator──▶ SparqlDatabaseConfiguration
                                    (model/*)                                (addQuadMapping / addIriClass)
```
> R2RML section numbers above are as cited from the [Recommendation](https://www.w3.org/TR/r2rml/); confirm the exact subsection for predicate-object maps against your copy before quoting in the thesis.

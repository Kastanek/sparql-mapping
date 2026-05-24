# sparql-mapping

Mapping-language frontends for the [IDSM SPARQL engine](https://github.com/idsm-src). Master's-thesis deliverables: parsing user-authored mapping documents into a `cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration` that the engine can serve.

Two phases planned:

| Module | Phase | Status | Description |
|---|---|---|---|
| `r2rml/` | 1 | skeleton | R2RML Turtle → `SparqlDatabaseConfiguration` loader. Source-of-truth scope: `../diplomka/PHASE1.md`. |
| _tbd_   | 2 | not started | Custom mapping language with engine-specific extensions (UserIriClass variants, user datatypes, procedures, conditions). |

## Build

Requires JDK 21 and a local install of `cz.iocb.sparql:sparql-engine:0.9.0-SNAPSHOT` (publish it once via `mvn -f ../sparql install -DskipTests` from this repo's parent directory).

```bash
mvn install            # builds + tests + installs to ~/.m2
mvn -pl r2rml test     # run only the r2rml module's tests
```

## Coordinates

```xml
<dependency>
  <groupId>cz.iocb.sparql</groupId>
  <artifactId>sparql-r2rml</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

# sparql-mapping

Mapping-language frontends for the [IDSM SPARQL engine](https://github.com/idsm-src).
They parse a user-authored mapping document into a
`cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration`, which the engine then
serves as a virtual RDF graph — no triples are materialized, every SPARQL query is
translated to SQL against the live database.

| Module  | Artifact       | What it does                                                            |
| ------- | -------------- | ----------------------------------------------------------------------- |
| `r2rml` | `sparql-r2rml` | Loads an [R2RML](https://www.w3.org/TR/r2rml/) mapping (Turtle) into the engine |
| `mapping-language` | `sparql-mapping-language` | Custom mapping language — in design, see [`mapping-language/design`](mapping-language/design/README.md) |

```xml
<dependency>
  <groupId>cz.iocb.sparql</groupId>
  <artifactId>sparql-r2rml</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## Documentation

| Document | Contents |
| -------- | -------- |
| [`docs/architecture.md`](docs/architecture.md) | Load pipeline, term-map decision flows, error model |
| [`docs/r2rml-conformance.md`](docs/r2rml-conformance.md) | Section-by-section audit of the R2RML Recommendation |
| [`docs/w3c-r2rml-test-suite.md`](docs/w3c-r2rml-test-suite.md) | Case-level result for the 63 official W3C test cases |

## Example

Given this database:

```sql
create table "example1"."DEPT" ("DEPTNO" integer primary key, "DNAME" varchar, "LOC" varchar);
create table "example1"."EMP"  ("EMPNO" integer primary key, "ENAME" varchar,
                                "DEPTNO" integer references "example1"."DEPT"("DEPTNO"));

insert into "example1"."DEPT" values (10, 'APPSERVER', 'NEW YORK');
insert into "example1"."EMP"  values (7369, 'SMITH', 10);
```

and this mapping:

```turtle
@prefix rr: <http://www.w3.org/ns/r2rml#>.
@prefix ex: <http://example.com/ns#>.

<#TriplesMap1>
    rr:logicalTable [ rr:tableName "example1.EMP" ];
    rr:subjectMap [ rr:template "http://data.example.com/employee/{EMPNO}"; rr:class ex:Employee ];
    rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column "ENAME" ] ];
    rr:predicateObjectMap [
        rr:predicate ex:department;
        rr:objectMap [
            rr:parentTriplesMap <#TriplesMap2>;
            rr:joinCondition [ rr:child "DEPTNO"; rr:parent "DEPTNO" ];
        ];
    ].

<#TriplesMap2>
    rr:logicalTable [ rr:tableName "example1.DEPT" ];
    rr:subjectMap [ rr:template "http://data.example.com/department/{DEPTNO}"; rr:class ex:Department ];
    rr:predicateObjectMap [ rr:predicate ex:name;     rr:objectMap [ rr:column "DNAME" ] ];
    rr:predicateObjectMap [ rr:predicate ex:location; rr:objectMap [ rr:column "LOC" ] ].
```

loading and querying:

```java
SparqlDatabaseConfiguration config;

try(InputStream mapping = Files.newInputStream(Path.of("example1.ttl")))
{
    // service IRI (may be null), live JDBC pool, mapping document
    config = new R2RMLLoader().load(null, datasource, mapping);
}

try(Request request = new Engine(config).getRequest())
{
    Result result = request.execute("""
            PREFIX ex: <http://example.com/ns#>
            SELECT ?name ?location WHERE {
                ?e a ex:Employee; ex:department [ ex:location ?location ] .
                ?e ex:name ?name .
            }""");

    while(result.next())
        System.out.println(Arrays.toString(result.getRow()));   // "SMITH", "NEW YORK"
}
```

`datasource` must be reachable at load time: the loader introspects column SQL
types to pick engine IRI and literal classes, so a mapping referencing a missing
table or column fails immediately with `R2RMLSchemaException`.

### Base IRIs

Two bases take part in a load. The **document base** resolves relative IRIs
written in the mapping document; the **processor base** resolves relative IRIs the
mapping *generates* from database values, using R2RML's simple-concatenation rule.

```java
new R2RMLLoader().load(service, ds, ttl);                       // both default to http://iocb.cz/r2rml/
new R2RMLLoader().load(service, ds, ttl, base);                 // one value for both
new R2RMLLoader().load(service, ds, ttl, docBase, procBase);    // separately
new R2RMLLoader().load(service, ds, jenaModel, procBase);       // already parsed mapping graph
```

## Commands

Requires **JDK 21** and a local install of `cz.iocb.sparql:sparql-engine:0.9.0-SNAPSHOT`
built from the engine's **`next`** branch (`mvn -f ../sparql install -DskipTests`)

```bash
mvn -pl r2rml test        # unit tests only — fast, no Docker (Surefire)
mvn -pl r2rml verify      # unit + DB-backed integration tests (Failsafe)
mvn install               # build + verify + install into ~/.m2

mvn -pl r2rml test -Dtest=R2RMLTemplateTest        # one unit test class
mvn -pl r2rml verify -Dit.test=RefObjectMapIT      # one integration test class

# W3C R2RML suite (all 63 official cases pass); strict mode also runs any known-unsupported case
mvn -pl r2rml verify -Dit.test=W3CR2RMLTestSuiteIT -Dr2rml.w3c.strict=true
```

**Integration tests need Docker.** They build a `postgres:16-alpine` +
[`pgsparql`](https://github.com/idsm-src/pgsparql) image (`r2rml/src/test/resources/docker/`),
with `pgsparql` pinned to the commit of its `next` branch that the engine's `next` branch needs,
via Testcontainers and run real SPARQL through the engine. Only `*Test` classes run
under `test`; `*IT` classes run under `verify`

## Serving a mapping over HTTP

The loader plugs into the engine's `EndpointServlet` through a JNDI `ObjectFactory`
that reads the mapping at startup — see
[`r2rml-mapping-example`](https://github.com/Kastanek/r2rml-mapping-example), which
starts a PostgreSQL Testcontainer and an embedded Tomcat with three mappings loaded:

```bash
cd ../r2rml-mapping-example
mvn compile exec:java          # must run from the project dir — the Dockerfile path is relative
mvn compile exec:java -Dport=8081   # when port 8080 is taken
```

Then query the endpoint over the SPARQL 1.1 protocol:

```bash
curl http://localhost:8080/example1 \
  -H 'Accept: application/sparql-results+json' \
  --data-urlencode 'query=PREFIX ex: <http://example.com/ns#>
                          SELECT * WHERE { ?s ex:name ?name }'
```

## Supported constructs

The whole of R2RML: base tables and R2RML views (`rr:sqlQuery`), templates,
columns and constants in every term-map position (subject, predicate, object
and graph), natural and overridden datatypes, language tags, blank nodes, named
and row-dependent graphs, joins, processor-base resolution, IRI-safe template
substitution, delimited SQL identifiers, and the required data errors. All 63
official W3C R2RML test cases pass.

A few translation decisions are worth knowing about:

- **IRI templates.** A single-placeholder template over an `int2`/`int4`/`int8`
  column becomes an `IntegerUserIriClass` that retains the source column, so bound
  IRIs translate back into typed integer comparisons. All other templates (string,
  repeated-placeholder, compound) keep the full generated-IRI expression, which
  preserves template and percent-encoding correctness without a separate inverse
  codec, and which raises a data error for an invalid IRI. Possible safe uses of
  the engine's other IRI classes are discussed under
  [Future specialized IRI classes](docs/architecture.md#future-specialized-iri-classes).
- **Datatypes.** Natural mappings follow the SQL column type. An override to a
  datatype the SQL type stores natively keeps the engine's native class; any
  other built-in override is converted lexically and raises a data error when the
  value is ill-typed; a datatype the engine has no class for (custom datatypes,
  `xsd:time`, `xsd:hexBinary`) keeps its exact lexical form and datatype IRI.
  Constant literals keep their exact lexical form. `rr:inverseExpression` is
  validated then ignored — conformant, since it is an optimization hint that
  cannot change the generated dataset.
- **Set semantics.** Every mapping is registered as distinct, so duplicate rows do
  not produce duplicate triples; for keyed tables the engine drops the needless
  deduplication.
- **Collations.** A character column ordered by a locale collation is read in the
  `"C"` collation, as SPARQL orders strings by code points.

What remains **rejected**, not silently dropped: catalog-qualified table names
(the engine's table has no catalog), and a referencing object map to blank-node
subjects in a row-dependent graph. [`docs/r2rml-conformance.md`](docs/r2rml-conformance.md)
audits every section of the Recommendation and gives a reason for each open item.

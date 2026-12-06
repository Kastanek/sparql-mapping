# sparql-mapping

Mapping languages for the [IDSM SPARQL engine](https://github.com/idsm-src/sparql). A mapping document is loaded
into a `cz.iocb.sparql.engine.config.SparqlDatabaseConfiguration`, which the engine serves as a virtual RDF graph: no
triples are materialized, and every SPARQL query is translated to SQL over the live database.

| Module | Artifact | What it does |
|---|---|---|
| `r2rml` | `sparql-r2rml` | Loads an [R2RML](https://www.w3.org/TR/r2rml/) mapping (Turtle) into the engine |

```xml
<dependency>
  <groupId>cz.iocb.sparql</groupId>
  <artifactId>sparql-r2rml</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

## Documentation

| Document | Contents |
|---|---|
| [`docs/architecture.md`](docs/architecture.md) | the load pipeline, how term maps become engine mappings, the error model |
| [`docs/r2rml-conformance.md`](docs/r2rml-conformance.md) | conformance with the R2RML Recommendation, section by section, and its open items |
| [`docs/w3c-r2rml-test-suite.md`](docs/w3c-r2rml-test-suite.md) | the official W3C test cases and how they are run |

## Example

Given this database:

```sql
create table "example1"."DEPT" ("DEPTNO" integer primary key, "DNAME" varchar, "LOC" varchar);
create table "example1"."EMP"  ("EMPNO" integer primary key, "ENAME" varchar,
                                "DEPTNO" integer references "example1"."DEPT"("DEPTNO"));

insert into "example1"."DEPT" values (10, 'APPSERVER', 'NEW YORK');
insert into "example1"."EMP"  values (7369, 'SMITH', 10);
```

and this mapping (the identifiers are delimited, as the tables were created with upper-case names):

```turtle
@prefix rr: <http://www.w3.org/ns/r2rml#>.
@prefix ex: <http://example.com/ns#>.

<#TriplesMap1>
    rr:logicalTable [ rr:tableName '"example1"."EMP"' ];
    rr:subjectMap [ rr:template 'http://data.example.com/employee/{"EMPNO"}'; rr:class ex:Employee ];
    rr:predicateObjectMap [ rr:predicate ex:name; rr:objectMap [ rr:column '"ENAME"' ] ];
    rr:predicateObjectMap [
        rr:predicate ex:department;
        rr:objectMap [
            rr:parentTriplesMap <#TriplesMap2>;
            rr:joinCondition [ rr:child '"DEPTNO"'; rr:parent '"DEPTNO"' ];
        ];
    ].

<#TriplesMap2>
    rr:logicalTable [ rr:tableName '"example1"."DEPT"' ];
    rr:subjectMap [ rr:template 'http://data.example.com/department/{"DEPTNO"}'; rr:class ex:Department ];
    rr:predicateObjectMap [ rr:predicate ex:name;     rr:objectMap [ rr:column '"DNAME"' ] ];
    rr:predicateObjectMap [ rr:predicate ex:location; rr:objectMap [ rr:column '"LOC"' ] ].
```

the mapping is loaded and queried like this:

```java
SparqlDatabaseConfiguration config;

try(InputStream mapping = Files.newInputStream(Path.of("example1.ttl")))
{
    // service IRI (may be null), JDBC data source, mapping document
    config = new R2RMLLoader().load(null, datasource, mapping);
}

try(Request request = new Engine(config).getRequest(); Result result = request.execute("""
        PREFIX ex: <http://example.com/ns#>
        SELECT ?name ?location WHERE {
            ?e a ex:Employee; ex:name ?name; ex:department [ ex:location ?location ] .
        }"""))
{
    while(result.next())
        System.out.println(Arrays.toString(result.getRow()));   // "SMITH", "NEW YORK"
}
```

The data source must be reachable when the mapping is loaded: the loader reads the types of the mapped columns to
choose the engine's IRI and literal classes, so a mapping that references a missing table or column fails at once
with an `R2RMLSchemaException`.

### Base IRIs

Two base IRIs take part in a load. The document base resolves the relative IRIs written in the mapping document; the
processor base resolves the relative IRIs that the mapping generates from database values, by simple concatenation
as R2RML specifies.

```java
new R2RMLLoader().load(service, ds, ttl);                       // both default to http://iocb.cz/r2rml/
new R2RMLLoader().load(service, ds, ttl, base);                 // one value for both
new R2RMLLoader().load(service, ds, ttl, docBase, procBase);    // separately
new R2RMLLoader().load(service, ds, jenaModel, procBase);       // a parsed mapping graph
```

### Errors

`load` throws a subclass of `R2RMLParseException`:

| Exception | Cause |
|---|---|
| `R2RMLSyntaxException` | the document is not valid R2RML (or not Turtle) |
| `R2RMLSchemaException` | the mapping does not fit the database: a missing table or column, or a view the database rejects |
| `R2RMLUnsupportedException` | a valid mapping the loader cannot execute (see the open items of the conformance document) |

Data errors, such as a generated IRI that is not valid, are raised by the query that generates the term, not by
`load` (R2RML section 4.3).

## Building

Requires JDK 25 or later, Maven and, for the integration tests, Docker. The engine is not published, so install it
first from the commit that CI builds against (`ENGINE_REF` in [`.github/workflows/ci.yml`](.github/workflows/ci.yml)):

```bash
git clone https://github.com/idsm-src/sparql.git
git -C sparql checkout 4e6e749f
mvn -f sparql install -DskipTests
```

The engine's `next` branch compiles for Java 25; this repository compiles for Java 21 but links against it.

```bash
mvn -pl r2rml test        # unit tests, no Docker
mvn -pl r2rml verify      # unit and integration tests
mvn install               # build, verify and install into ~/.m2

mvn -pl r2rml test -Dtest=R2RMLTemplateTest        # one unit test class
mvn -pl r2rml verify -Dit.test=RefObjectMapIT      # one integration test class
mvn -pl r2rml verify -Dit.test=W3CR2RMLTestSuiteIT # the official W3C test cases
```

The integration tests build a `postgres:16-alpine` image with [`pgsparql`](https://github.com/idsm-src/pgsparql)
(`r2rml/src/test/resources/docker/`, pinned to the commit of its `next` branch that the engine needs), start it with
Testcontainers, and run SPARQL queries through the engine. `*Test` classes run in the `test` phase, `*IT` classes in
`verify`.

## Serving a mapping over HTTP

[`r2rml-mapping-example`](https://github.com/Kastanek/r2rml-mapping-example) serves three mappings as SPARQL
endpoints of an embedded Tomcat, through a JNDI `ObjectFactory` that loads a mapping when the endpoint starts. Its
README describes how to run it.

## What the loader supports

All of R2RML: base tables, SQL views and R2RML views (`rr:sqlQuery`); constants, columns and templates in every
position (subject, predicate, object and graph); natural and overridden datatypes; language tags; blank nodes; named
and row-dependent graphs; referencing object maps; IRI-safe templates; delimited identifiers; base IRIs; and the
data errors R2RML requires. All 63 official W3C R2RML test cases pass.

[`docs/r2rml-conformance.md`](docs/r2rml-conformance.md) lists where the loader departs from the Recommendation:

- a referencing object map to blank-node subjects in a row-dependent graph is rejected as unsupported;
- two term maps that generate the same triple expose it twice, as do child rows that reach one object through
  different join keys;
- a blank node generated into one graph both by a constant and by a row-dependent graph map is two nodes;
- a join condition between R2RML views compares character columns by code points;
- floating-point numbers in strings keep PostgreSQL's spelling (`1e+20`).

Some choices of the translation:

- **IRI templates.** A template with a single placeholder of an `int2`, `int4` or `int8` column becomes an engine
  `IntegerUserIriClass`, so a constant IRI in a query becomes a comparison of the integer column. Every other
  template keeps the whole generated IRI as an SQL expression, which keeps the percent-encoding exact and raises a
  data error for an invalid IRI, but cannot use an index.
- **Datatypes.** A natural mapping follows the SQL type of the column. An override to a datatype that the SQL type
  stores natively keeps the engine's class of that datatype; another override to a built-in datatype converts the
  lexical form and raises a data error for an ill-typed value; a datatype the engine has no class for (a custom
  datatype, `xsd:time`, `xsd:hexBinary`) keeps the lexical form and the datatype IRI. Constant literals keep their
  lexical form. `rr:inverseExpression` is checked and ignored, which R2RML allows.
- **Collations.** A character column of a locale collation is read in the `"C"` collation, as SPARQL orders strings
  by code points.
- **R2RML views.** The query of a view is executed as part of every query that reads it, so a mapping is trusted
  configuration; connect as a read-only role where that matters.

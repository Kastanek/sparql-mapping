# sparql-mapping

The R2RML loader builds a `SparqlDatabaseConfiguration` for the
[IDSM SPARQL engine](https://github.com/idsm-src/sparql). The engine translates queries over the mapped
RDF dataset into SQL against PostgreSQL. Loading the mapping does not copy the data into a triple store.

| Module | Artifact | What it does |
|---|---|---|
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
|---|---|
| [`docs/architecture.md`](docs/architecture.md) | the load pipeline, how term maps become engine mappings, the error model |
| [`docs/r2rml-conformance.md`](docs/r2rml-conformance.md) | implementation coverage, test evidence and remaining limits by section of the Recommendation |
| [`docs/w3c-r2rml-test-suite.md`](docs/w3c-r2rml-test-suite.md) | the official W3C test cases and how they are run |

## Example

The example uses a PostgreSQL database with the engine’s `pgsparql` extension installed.
The [integration fixture](r2rml/src/test/resources/docker/initdb.sql) shows the extension setup.

```sql
create schema "example1";
create table "example1"."DEPT" ("DEPTNO" integer primary key, "DNAME" varchar, "LOC" varchar);
create table "example1"."EMP"  ("EMPNO" integer primary key, "ENAME" varchar,
                                "DEPTNO" integer references "example1"."DEPT"("DEPTNO"));

insert into "example1"."DEPT" values (10, 'APPSERVER', 'NEW YORK');
insert into "example1"."EMP"  values (7369, 'SMITH', 10);
```

Save this mapping as `example1.ttl`. Delimited identifiers preserve the upper-case table and column names.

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

The following Java example loads the mapping and queries it.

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

The loader needs a live connection to read column types and choose the engine's IRI and literal classes.
It reports missing tables and columns, and join columns the database cannot compare, at load time through
`R2RMLSchemaException`.

### Java model changes

The `R2RMLLoader.load` overloads accept Turtle or a Jena model. Code that constructs the Java records in
`r2rml.model` directly needs to migrate from `PredicateObjectMap.predicates()` to `predicateMaps()` and from
`SubjectMap.graphIris()` and `PredicateObjectMap.graphIris()` to `graphMaps()`. The corresponding constructor
arguments and accessors now use `List<TermSource>` to support templates and columns as well as constant IRIs.
Wrap each fixed IRI in `TermSource.ConstantIri`. For an explicit default graph, use the IRI
`http://www.w3.org/ns/r2rml#defaultGraph` in place of a null entry. An empty list means no graph map was given.
The parser checks mapping constraints during loading. Direct record construction bypasses that validation.

The overloads that take an `InputStream` also declare `IOException`, which a failure to read the document raises.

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

### Several mapping documents

The names that a load gives to IRI classes and virtual tables are unique within that load only. The engine therefore
refuses to combine most pairs of loaded configurations by `SparqlDatabaseConfiguration.addService`. To serve several
documents together, merge their graphs and load the merged one. Give each document its own base, so that a
`<#TriplesMap1>` in two of them stays two triples maps:

```java
Model mapping = ModelFactory.createDefaultModel();
RDFParser.source(Path.of("employees.ttl")).base("http://example.com/employees").parse(mapping);
RDFParser.source(Path.of("projects.ttl")).base("http://example.com/projects").parse(mapping);
config = new R2RMLLoader().load(service, ds, mapping, procBase);
```

### Errors

The loader reports mapping errors through subclasses of `R2RMLParseException`.
The loader also propagates `SQLException` when the engine reads the schema or checks an IRI class in PostgreSQL, and
`IOException` when the mapping document cannot be read.

| Exception | Cause |
|---|---|
| `R2RMLSyntaxException` | the document is not valid R2RML (or not UTF-8 Turtle) |
| `R2RMLSchemaException` | the mapping does not fit the database: a missing table or column, or a view the database rejects |
| `R2RMLUnsupportedException` | a feature the loader cannot execute, such as a table in a different database |

Data errors can surface when a query evaluates a term, for example when IRI generation fails
(R2RML section 4.3). A successful load does not validate the contents of the database.

## Building

Requires JDK 25 or later, Maven and, for the integration tests, Docker. The engine is not published, so install it
first from the commit that CI builds against (`ENGINE_REF` in [`.github/workflows/ci.yml`](.github/workflows/ci.yml)):

```bash
git clone https://github.com/idsm-src/sparql.git
git -C sparql checkout 4e6e749fa6a07bdf720c1aff6083f4312ffe0dbc
mvn -f sparql -pl engine -am install -DskipTests
```

The loader targets Java 21 bytecode. Its engine dependency requires Java 25 or later.
The compiler configuration enables `-Xlint:all` and treats warnings as errors for both main and test code.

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

[`r2rml-mapping-example`](https://github.com/Kastanek/r2rml-mapping-example/tree/5d161338cbd0beefed05038e375aecc328b8c87c) serves three mappings as SPARQL
endpoints of an embedded Tomcat, through a JNDI `ObjectFactory` that loads a mapping when the endpoint starts. Its
README describes how to run it. Use the linked revision (`5d16133`) and install this checkout of
`sparql-mapping` before starting the examples. Check that both `java -version` and `mvn -version` report JDK 25
or later.

## Scope and evidence

The loader implements base tables, SQL views and R2RML views, term maps, joins, graph selection, blank nodes,
datatype conversion and query-time data errors for the IDSM engine on PostgreSQL. The
[W3C test report](docs/w3c-r2rml-test-suite.md) records 63 passing R2RML cases. This result is specific to the
fixtures, queries and versions described there. The [coverage notes](docs/r2rml-conformance.md) explain the
remaining limits and link requirements to tests.

- The parser checks mapping structure and selected vocabulary constraints. It does not validate arbitrary SQL
  dialects, the semantics of inverse expressions or the lexical spaces of unknown datatypes.
- A single integer placeholder can use an invertible IRI class when its location is safe for signed values.
  Other templates use SQL expressions that encode placeholders and check the resulting IRI. Actual index use
  depends on the mapping and query plan.
- The employee and department mappings above keep separate integer keys for `ex:name`. Sources that may
  overlap can require a SQL union over generated terms, which can prevent a key lookup. Joins without a
  suitable key guarantee may require a distinct projection.
- SQL views execute author-provided SQL in the database. Treat mapping documents as trusted configuration
  and use a database account with the appropriate read privileges.

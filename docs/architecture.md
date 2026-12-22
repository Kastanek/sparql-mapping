# Architecture

How the `r2rml` module turns an R2RML mapping document into a live engine
configuration. Usage and the supported-construct boundary are in the
[README](../README.md); per-spec-section conformance decisions are in
[`r2rml-conformance.md`](r2rml-conformance.md).

## Where the loader sits

The loader runs once at startup and produces a `SparqlDatabaseConfiguration`:
quad mappings, IRI classes, and virtual tables for views and selected quad projections. No triples are
materialized; the configuration holds *mappings* (SQL fragments and term
classes) that PostgreSQL evaluates at query time.

```mermaid
flowchart LR
    subgraph loadtime["Load time: once, at startup"]
        ttl["R2RML mapping<br/>(Turtle)"]
        loader["R2RMLLoader"]
        config["SparqlDatabaseConfiguration"]
        ttl --> loader --> config
    end

    subgraph querytime["Query time: every request"]
        q["SPARQL query"]
        engine["sparql-engine<br/>SPARQL→SQL"]
        q --> engine
    end

    db[("PostgreSQL<br/>+ pgsparql")]

    db -. "schema introspection" .-> loader
    config --> engine
    engine -- "generated SQL" --> db
```

One database serves both phases: the loader reads the types of the mapped
columns to pick engine classes, and the engine runs the generated SQL against
it. `R2RMLLoader.load` therefore needs a live `DataSource`, and a mapping that
references a missing table or column, or an `rr:sqlQuery` the database
rejects, fails at load time with `R2RMLSchemaException`.

The loader targets the `next` branch of `sparql-engine`, which needs the `next`
branch of `pgsparql`; the test and example Docker images pin the `pgsparql`
commit.

## Load pipeline

```mermaid
flowchart TD
    input["InputStream + document base"]
    jena["Jena RDFParser<br/>Turtle → RDF model"]
    parser["R2RMLParser<br/>parse + document-wide checks"]
    records["immutable model records<br/>TriplesMap, SubjectMap, …"]
    translator["R2RMLTranslator<br/>two passes"]
    config["SparqlDatabaseConfiguration"]

    input --> jena --> parser --> records --> translator --> quad["QuadSource<br/>group and register"] --> config

    subgraph helpers["collaborators"]
        ctr["ColumnTypeResolver"]
        iripick["IriClassPicker"]
        litpick["LiteralClassPicker"]
        tmpl["R2RMLTemplate"]
        sql["R2RMLSql"]
        irisyntax["IriSyntax"]
        ident["SqlIdentifiers"]
    end

    translator --- helpers
    iripick --> ctr
    litpick --> ctr
    iripick --> irisyntax
    tmpl --> sql
    db[("live database")] -.-> ctr
```

`R2RMLLoader.load` also accepts a parsed Jena `Model`, which enters the
pipeline at `R2RMLParser`; the parser does not modify it. Blank nodes of a
Turtle document are labelled in document order and triples maps are sorted by
their identifiers to stabilize the order of the two passes. A `Model` keeps the
labels its creator gave, so the names of views, IRI classes and virtual tables,
and the first error reported, may change between runs; the generated quads do
not. The parser checks `rr:inverseExpression` and then ignores it. The collaborators:

- `ColumnTypeResolver` reads the column types of tables and of R2RML views from
  the metadata of a query over them that returns no rows, which selects only the
  columns of a table that the database role may read, and resolves unqualified table
  names through the search path. It also gives the column a term map reads,
  padded for `CHAR(n)` or read in the `"C"` collation where needed.
- `IriClassPicker` and `LiteralClassPicker` choose the engine class of a term
  map.
- `R2RMLTemplate` parses templates and renders literal and IRI templates.
- `R2RMLSql` holds the SQL the loader generates: literals and casts, the `"C"`
  collation and `CHAR(n)` padding, natural lexical forms, IRI percent-encoding
  and the checked general IRI, data errors and checked literals, the queries of
  views, and graph-scoped blank-node values.
- `IriSyntax` checks an IRI known when the mapping is loaded against the RFC 3987
  grammar, as `pgsparql` checks a generated one.
- `SqlIdentifiers` parses delimited and regular identifiers and folds regular
  ones as PostgreSQL does.

Two bases are in play: the **document base** resolves relative IRIs written in
the mapping document (Jena applies it while parsing; a `@base` directive wins),
the **processor base** resolves relative IRIs generated from database values
(`IriClassPicker` bakes it into the generated SQL).

The translator runs two passes over the parsed triples maps:

1. resolve the logical table of each triples map (a base table, or an R2RML
   view, which becomes an engine `VirtualTable`), then build the subject
   mapping of each;
2. emit quads: one `rdf:type` quad per `rr:class`, then the cross product of
   predicate maps, object maps and target graphs.

A referencing object map uses the resolved subject of its parent as the object.
When there are no join conditions, both maps must share a source or have identical
effective queries. For instance, a table `t.emp` and the view `SELECT * FROM t.emp`
can share a row. The translator rebuilds the parent subject against the child source
in that case. An explicit join takes the graph, subject and predicate from the child
and the object from the parent.

### Preserving RDF set semantics

`QuadSource` collects possible sources of quads before they reach the engine.
It collapses equal sources and groups the rest by possible overlap. Two sources
cannot overlap if one uses the default graph and the other a named graph, if a
position has incompatible term kinds, or if it has two different constants.
For terms with known engine classes, `ResourceClass.areDisjunct` also
checks whether those classes can share an RDF term. It uses the IRI class
overlaps registered by `IriClassPicker`. A constant IRI gets its class at
request time, so the loader assumes that it can match a generated IRI.
A variable predicate can connect several otherwise separate groups.

In the README example, employees and departments both have `ex:name`.
Their integer subject templates have disjoint prefixes. Keeping separate
mappings lets the engine translate a lookup of `…/employee/7369` into
an equality on `EMPNO` and omit the department table. Conversely,
`…/a{n}` with 12 and `…/a1{m}` with 2 generate the same IRI. Their
sources still need deduplication if the other positions can agree.

An isolated single-table source uses the engine's distinct flag, which the
engine reads as a request to remove duplicates over the columns of the terms a
query reads. A source with a constant subject and object may have none, as `FROM`
leaves out the graph and a negated property path the predicate, so it goes through
the virtual table below instead and generates each quad once. A join can use
the engine's direct join mapping when the subject columns cover a child key and
the parent lookup is unique, provided each pair of join columns has the
same SQL type, no parent blank node needs a dynamic child graph, and every
join column has the default collation or one that orders by code points.
Implicit conversion can make two distinct `bigint` keys equal to one
`double precision` value, and a nondeterministic collation can make the keys
`a` and `A` equal to one child value. Other joins use a virtual table that projects the terms and drops
the join keys before applying `DISTINCT`. For example, two enrolments of one
student in different courses of the same department yield a single
student–department triple.

Multiple overlapping sources use SQL `UNION` over the graph (for named graphs),
subject, predicate and object. The branches represent IRIs as text, blank nodes
by their value within the graph and literals as engine RDF boxes. This places
deduplication before SPARQL projection. Two distinct subjects with the same
object can still give two answers to `SELECT ?o`. A general IRI expression
or a boxed literal can still cause conservative grouping. Comparing the
resulting text IRI can require a scan where comparing an integer key
would allow an index lookup. PostgreSQL chooses the actual plan.
`RdfSetSemanticsIT` checks the retained integer columns and classes,
overlapping prefixes, distinct language tags, counts and lexical identity.

### R2RML views

An `rr:sqlQuery` becomes a `VirtualTable` named `r2rml_view_<n>`, which the
engine declares in a `WITH` clause of every statement that reads it. The loader
runs the same subquery with `LIMIT 0` to read its result columns and their
types. It uses a plain JDBC statement, as the engine does: a prepared statement
would take the `?` of an operator such as `jsonb ? 'key'` for a parameter. The
loader rejects duplicate labels, PostgreSQL's unnamed expression label and
unrecognized SQL version identifiers.
The view keeps SQL collations for joins. Term mappings apply code-point
collation to character values.

### Graphs and predicates

Predicate and graph maps are general term maps generating IRIs, built like any
IRI term map below. A row-dependent graph map yields two targets over the same
rows: the generated named graph, and, for rows whose IRI is `rr:defaultGraph`,
the default graph (R2RML section 9). A null graph generates neither. Constant
and generated graph or predicate maps can overlap across rows and across
triples maps. The grouping step handles those intersections.

## How a term map becomes an engine mapping

### IRI term maps

```mermaid
flowchart TD
    tm{"IRI term map"}
    tm -- "rr:constant" --> const["ConstantIriMapping"]
    tm -- "rr:column" --> col["engine iri class<br/>no percent-encoding (section 7.4)"]
    tm -- "rr:template" --> single{"one int2 / int4 / int8 placeholder<br/>in a safe position?"}
    single -- "yes" --> intcls["IntegerUserIriClass<br/>typed, invertible"]
    single -- "no" --> gen["engine iri class<br/>percent-encoded placeholders"]
```

Integer templates can keep their source column when substitution cannot
change IRI validity. The picker checks the fixed text with a sample value
against the RFC 3987 grammar, so a placeholder in a fragment is allowed,
and excludes authority positions and incomplete percent escapes. For example,
zero would complete `%2{id}` as `%20`, but −1 would produce `%2-1`. A bound IRI
can translate back to a column comparison when the typed class is retained.
Two registered integer classes are marked as potentially overlapping whenever
one prefix extends the other.

The general path constructs the string in SQL. A scheme prefix alone does
not establish validity. The loader tests the absolute candidate, then tries
the processor base concatenated with the original string. If both fail,
reading the term raises a data error. A column supplies its natural lexical
form directly. An IRI template percent-encodes each placeholder first.

Other engine IRI classes, such as `StringUserIriClass`, keep the
source column of a template and turn a constant IRI into an indexable
comparison. Using one is correct only when its inverse is exactly R2RML's
percent-encoding, which a character column type alone does not guarantee
(spaces, `%`, `/`, `#` and others are encoded), so the loader does not choose
them; doing so for templates whose values provably need no encoding is the
natural next optimization.

### Literal object maps

```mermaid
flowchart TD
    om{"literal object map"}
    om -- "rr:language" --> lang["LangStringWithTagClass"]
    om -- "no rr:datatype, or<br/>rr:datatype = natural datatype" --> nat["natural mapping (10.2)<br/>built-in class from the SQL type"]
    om -- "rr:datatype xsd:string" --> str["xsd:string"]
    om -- "built-in datatype with<br/>matching native SQL type" --> native["matching built-in class"]
    om -- "other built-in datatype" --> conv["lexical conversion in the box<br/>data error if ill-typed (10.3)"]
    om -- "datatype without an<br/>engine class" --> opaque["unsupportedType<br/>lexical form + datatype IRI"]
```

A natural mapping to an engine class, and an override the SQL type stores
natively, cast the SQL value; language-tagged literals, `xsd:string`, lexical
conversions and datatypes without an engine class read the column's natural
lexical form. The natural mapping follows the SQL type: integers map to
`xsd:integer`, `numeric` to `xsd:decimal`, floating-point types to `xsd:double`,
and likewise `bool`, `date` and `timestamp`; `time` and `timetz` map to
`xsd:time`, `bytea` to `xsd:hexBinary`, and the rest to `xsd:string`. A `real`
widens to `xsd:double` through its shortest text form, so `90.31` stays
`9.031E1`, and a `CHAR(n)` value keeps its padding.

A datatype override keeps the natural mapping's native class when it is the SQL
type's natural datatype or the datatype the SQL type stores natively
(`int2`/`xsd:short`, `int4`/`xsd:int`, `int8`/`xsd:long`, `float4`/`xsd:float`),
so SPARQL compares and orders those values natively. An override to any other
built-in datatype is a lexical conversion (section 10.3): the literal is the
natural lexical form with the requested datatype, built by `sparql.strdt_string`
in the engine's universal box, so it keeps its exact lexical form and its value;
when the `pgsparql` cast of the datatype rejects the lexical form, the term
raises a data error. A datatype the engine has no class for (a custom datatype,
`xsd:time`, `xsd:hexBinary`, `xsd:gYear`) keeps its lexical form and datatype
IRI in the engine's `unsupportedType` class; for `xsd:time` and
`xsd:hexBinary`, whose lexical spaces R2RML's natural mappings use, the lexical
form is checked too.

A constant literal keeps exactly the lexical form the mapping gives: its
datatype classifies it into the engine class of that form, so
`"01"^^xsd:integer` stays `"01"` and still compares and orders as the integer
1.

### Blank nodes

Column- and template-valued blank-node maps both use the engine's string
blank-node class over the natural lexical form, so `int` `42` and `varchar`
`'42'` identify the same blank node, as R2RML requires.

The default graph uses blank-node segment zero. In named graphs segment one
stores the graph IRI, a space and the value. An IRI cannot contain a literal
space. Constant and generated graph maps therefore share the same identity
rule. For a joined parent blank node in a generated graph, the virtual table
exposes both the child graph and the parent value before scoping.

### SQL collations

SPARQL compares and orders strings by code points, and the engine refuses a
mapped character column whose collation orders differently. The loader reads
such a column through `COLLATE "C"`, and every string expression it generates
(templates, lexical forms, generated IRIs) is in the `"C"` collation as well.
The engine checks the term columns of a join mapping against every joined table
by name only, so a column is also read through an expression when any logical
table of the mapping has a namesake column of such a collation; the loader
therefore resolves every logical table before it builds a term map. Join
conditions use the SQL columns with their original collations. Index selection
depends on the resulting SQL and the database planner.

## Error model

Mapping errors have a checked exception hierarchy. Reading the engine schema and
validating IRI classes in PostgreSQL can also raise `SQLException`, and reading the
mapping document `IOException`. The loader unwraps the engine's `SQLRuntimeException`
to preserve the original SQL state.

```mermaid
classDiagram
    Exception <|-- R2RMLParseException
    R2RMLParseException <|-- R2RMLSyntaxException
    R2RMLParseException <|-- R2RMLUnsupportedException
    R2RMLParseException <|-- R2RMLSchemaException
```

- **`R2RMLSyntaxException`**: the document is not valid R2RML: bad Turtle, a
  triples map without `rr:logicalTable`, an empty `rr:tableName`, an invalid
  language tag or constant IRI, an undefined `rr:sqlVersion`, a graph map on an
  object-only resource, a predicate or graph map generating something other than IRIs.
- **`R2RMLUnsupportedException`** covers foreign databases, explicit datatype
  overrides of `rdf:langString` or `rdf:dirLangString`, and constant literals with
  a base direction. It also preserves the original `IllegalArgumentException` when
  the engine rejects an IRI class, an overlap declaration, a virtual table or a quad
  mapping during registration.
  An internal `IllegalStateException` propagates to the caller.
- **`R2RMLSchemaException`**: the mapping does not fit the database: a
  referenced table or column is missing, or an `rr:sqlQuery` is invalid or has
  duplicate or unnamed result columns.

**Data errors** (R2RML section 4.3) are raised at query time, by the generated
SQL, when a query generates an invalid term: an invalid IRI, or an ill-typed
literal of a datatype override. The SQL interpolates the offending value into a
failing cast, which keeps the error row-dependent so the planner cannot fold it
into an unconditional one. The message reads `R2RML data error: …`.
The planner determines which expressions a query evaluates. `DataErrorIT`
checks that a bound lookup can read a valid row beside an invalid one.

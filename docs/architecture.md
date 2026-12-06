# Architecture

How the `r2rml` module turns an R2RML mapping document into a live engine
configuration. Usage and the supported-construct boundary are in the
[README](../README.md); per-spec-section conformance decisions are in
[`r2rml-conformance.md`](r2rml-conformance.md).

## Where the loader sits

The loader runs once at startup and produces a `SparqlDatabaseConfiguration`:
quad mappings, IRI classes, and one virtual table per R2RML view. No triples are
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
references a missing table or column, or an `rr:sqlQuery` the database cannot
prepare, fails at load time with `R2RMLSchemaException`.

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

    input --> jena --> parser --> records --> translator --> config

    subgraph helpers["collaborators"]
        ctr["ColumnTypeResolver"]
        iripick["IriClassPicker"]
        litpick["LiteralClassPicker"]
        tmpl["R2RMLTemplate"]
        sql["R2RMLSql"]
        ident["SqlIdentifiers"]
    end

    translator --- helpers
    iripick --> ctr
    litpick --> ctr
    tmpl --> sql
    db[("live database")] -.-> ctr
```

`R2RMLLoader.load` also accepts a parsed Jena `Model`, which enters the
pipeline at `R2RMLParser`; the parser does not modify it. Blank nodes of a
Turtle document are labelled in document order and triples maps are sorted by
their identifiers, so a document always yields the same configuration. The
parser checks `rr:inverseExpression` and then ignores it. The collaborators:

- `ColumnTypeResolver` reads the column types of tables and of R2RML views from
  the description of a prepared query over them, and resolves unqualified table
  names through the search path. It also gives the column a term map reads,
  padded for `CHAR(n)` or read in the `"C"` collation where needed.
- `IriClassPicker` and `LiteralClassPicker` choose the engine class of a term
  map.
- `R2RMLTemplate` parses templates and renders literal and IRI templates.
- `R2RMLSql` holds the SQL the loader generates: literals and casts, the `"C"`
  collation and `CHAR(n)` padding, natural lexical forms, IRI percent-encoding
  and the checked general IRI, data errors and checked literals, the queries of
  views, and graph-scoped blank-node values.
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

Every quad mapping is registered as *distinct*: an RDF graph is a set, so
duplicate rows of a keyless table or view must not show up as duplicate
triples. The engine leaves the deduplication out when a key of the table covers
the columns of the mapping. A join mapping is deduplicated per table, not over
the joined result, so child rows that reach one object through different join
keys still repeat a triple (`r2rml-conformance.md`, section 11.1).

Two passes, because a referencing object map (`rr:parentTriplesMap`) reuses the
*parent's* subject mapping as its object, which must already exist regardless
of document order:

```mermaid
flowchart LR
    childtm["child TriplesMap<br/>EMP"] --> jq
    parenttm["parent TriplesMap<br/>DEPT"] -- "subject mapping<br/>reused as object" --> jq
    jq["JoinTableQuadMapping<br/>EMP ⋈ DEPT on rr:joinCondition"]
```

Without a join condition, child and parent must share the same logical table and
the quad stays a plain single-table mapping; two views share a logical table
when their queries are the same text. The join takes the graph, the subject and
the predicate from the child row and the object from the parent row.

### R2RML views

An `rr:sqlQuery` becomes a `VirtualTable` named `r2rml_view_<n>`, which the
engine declares in a `WITH` clause of every statement that reads it. The loader
prepares the query (without executing it) to read its result columns and their
types; duplicate or unnamed result columns are rejected, as is an `rr:sqlVersion`
outside the identifiers R2RML section 5.2 refers to. Character columns are
re-collated to `"C"` in the view's projection, since SPARQL orders strings by
code points. Nothing is known about the keys of a view, so the engine always
deduplicates its rows.

### Graphs and predicates

Predicate and graph maps are general term maps generating IRIs, built like any
IRI term map below. A row-dependent graph map yields two targets over the same
rows: the generated named graph, and, for rows whose IRI is `rr:defaultGraph`,
the default graph (R2RML section 9). The engine adds the quads of distinct
mappings together, so the constant graphs and predicates of a position come
first and every row-dependent one leaves out the rows whose IRI an earlier one
already generates (a null earlier IRI compares as the empty string, which no
generated IRI is).

## How a term map becomes an engine mapping

### IRI term maps

```mermaid
flowchart TD
    tm{"IRI term map"}
    tm -- "rr:constant" --> const["ConstantIriMapping"]
    tm -- "rr:column" --> col["engine iri class<br/>no percent-encoding (section 7.4)"]
    tm -- "rr:template" --> single{"single placeholder,<br/>int2 / int4 / int8 column?"}
    single -- "yes" --> intcls["IntegerUserIriClass<br/>typed, invertible"]
    single -- "no" --> gen["engine iri class<br/>percent-encoded placeholders"]
```

Integer is the only *typed* fast path: an integer's lexical form is provably
IRI-safe, so percent-encoding is the identity on it. Keeping the source column
means a bound IRI translates back to an integer comparison on it. The engine
takes two registered IRI classes as disjoint unless told otherwise, so the
picker declares two integer classes overlapping whenever one prefix extends the
other (prefix `a` and number `15` is also prefix `a1` and number `5`).

Every other term map gets an expression of the engine's general `iri` class,
whose SQL value *is* the finished IRI, with the processor base applied when the
result is relative. The expression checks the IRI with `sparql.iri_string` and
raises an R2RML data error when it is not valid (section 4.3), so an invalid
term never reaches a result. That preserves R2RML's template and encoding
semantics exactly, at the cost of matching those IRIs as opaque strings. A
template whose fixed text is not a valid IRI goes this checked way even when its
placeholder is an integer.

The engine has other IRI classes, such as `StringUserIriClass`, which keep the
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

Everything but the override paths uses the column's natural lexical form. The
natural mapping follows the SQL type: integers map to `xsd:integer`, `numeric`
to `xsd:decimal`, floating-point types to `xsd:double`, and likewise `bool`,
`date` and `timestamp`; `time` and `timetz` map to `xsd:time`, `bytea` to
`xsd:hexBinary`, and the rest to `xsd:string`. A `real` widens to `xsd:double`
through its shortest text form, so `90.31` stays `9.031E1`, and a `CHAR(n)`
value keeps its padding.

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

Blank nodes are scoped to their graph (section 9.1). Every constant target
graph gets a blank-node segment of its own, so one value yields distinct blank
nodes in distinct graphs. In a row-dependent graph the blank node's value is
prefixed by the graph IRI, which contains no space. A referencing object map to
blank-node subjects is rejected in a row-dependent graph, as the parent's blank
node would need the child row's graph IRI.

### SQL collations

SPARQL compares and orders strings by code points, and the engine refuses a
mapped character column whose collation orders differently. The loader reads
such a column through `COLLATE "C"`, and every string expression it generates
(templates, lexical forms, generated IRIs) is in the `"C"` collation as well.
The engine checks the term columns of a join mapping against every joined table
by name only, so a column is also read through an expression when any logical
table of the mapping has a namesake column of such a collation; the loader
therefore resolves every logical table before it builds a term map. Join
conditions compare the plain columns, so they stay indexable, except those of
R2RML views, whose projection is already read in `"C"` (a recorded limitation
for nondeterministic collations).

## Error model

One checked exception hierarchy, split by the cause of the failure:

```mermaid
classDiagram
    Exception <|-- R2RMLParseException
    R2RMLParseException <|-- R2RMLSyntaxException
    R2RMLParseException <|-- R2RMLUnsupportedException
    R2RMLParseException <|-- R2RMLSchemaException
```

- **`R2RMLSyntaxException`**: the document is not valid R2RML: bad Turtle, a
  triples map without `rr:logicalTable`, an empty `rr:tableName`, an invalid
  language tag, an undefined `rr:sqlVersion`, a graph map on an object map, a
  predicate or graph map generating something other than IRIs.
- **`R2RMLUnsupportedException`**: valid R2RML that the loader cannot execute: a
  table of another database, `rr:datatype rdf:langString`, a referencing object
  map to blank-node subjects in a row-dependent graph, or a mapping the engine
  refuses. The loader rejects these rather than leave out part of the mapping.
- **`R2RMLSchemaException`**: the mapping does not fit the database: a
  referenced table or column is missing, or an `rr:sqlQuery` is invalid or has
  duplicate or unnamed result columns.

**Data errors** (R2RML section 4.3) are raised at query time, by the generated
SQL, when a query generates an invalid term: an invalid IRI, or an ill-typed
literal of a datatype override. The SQL interpolates the offending value into a
failing cast, which keeps the error row-dependent so the planner cannot fold it
into an unconditional one; the message reads `R2RML data error: …`. A query that
does not generate the invalid term is unaffected.

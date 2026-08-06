# Architecture

How the `r2rml` module turns an R2RML mapping document into a live engine
configuration. Usage and the supported-construct boundary are in the
[README](../README.md); per-spec-section conformance decisions are in
[`r2rml-conformance.md`](r2rml-conformance.md).

## Where the loader sits

The loader runs once at startup and produces a `SparqlDatabaseConfiguration` —
quad mappings, IRI classes, datatypes. No triples are materialized: it emits
*mappings* (SQL fragments and term classes) that PostgreSQL evaluates at query
time.

```mermaid
flowchart LR
    subgraph loadtime["Load time — once, at startup"]
        ttl["R2RML mapping<br/>(Turtle)"]
        loader["R2RMLLoader"]
        config["SparqlDatabaseConfiguration"]
        ttl --> loader --> config
    end

    subgraph querytime["Query time — every request"]
        q["SPARQL query"]
        engine["sparql-engine<br/>SPARQL→SQL"]
        q --> engine
    end

    db[("PostgreSQL<br/>+ pgsparql")]

    db -. "schema introspection" .-> loader
    config --> engine
    engine -- "generated SQL" --> db
```

One database serves both phases: the loader introspects its JDBC metadata to
pick engine classes, the engine runs the generated SQL against it. Hence
`R2RMLLoader.load` needs a live `DataSource`, and a mapping referencing a
missing table or column fails at load time with `R2RMLSchemaException`.

## Load pipeline

```mermaid
flowchart TD
    input["InputStream + document base"]
    jena["Jena RDFDataMgr<br/>Turtle → RDF model"]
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

`R2RMLLoader.load` also accepts an already parsed Jena `Model`, entering the
pipeline at `R2RMLParser`. The document-wide checks perform basic structural
checks on `rr:inverseExpression` and then ignore it; they also reject
non-constant `rr:graphMap` and malformed `rr:logicalTable`. The collaborators:

- `ColumnTypeResolver` — JDBC metadata: column SQL types, default-schema
  resolution, wildcard escaping
- `IriClassPicker` / `LiteralClassPicker` — choose the engine class for a term map
- `R2RMLTemplate` — parse template syntax and render literal or IRI templates
- `R2RMLSql` — natural lexical forms, IRI percent encoding, and SQL string literals
- `SqlIdentifiers` — delimited/regular identifier parsing, lowercase folding

Two bases are in play: the **document base** resolves relative IRIs written in
the mapping document (Jena applies it while parsing; a `@base` directive wins),
the **processor base** resolves relative IRIs generated from database values
(`IriClassPicker` bakes it into the generated SQL).

The translator runs two passes over the parsed triples maps:

1. resolve each triples map's logical table (identifier parsing, default-schema
   resolution, existence check) and build its subject `NodeMapping`;
2. emit quads — one `rdf:type` quad per `rr:class`, then the cross product of
   predicates × object maps × target graphs — and register the user-defined
   datatypes collected along the way via `addDataType`.

Two passes, because a referencing object map (`rr:parentTriplesMap`) reuses the
*parent's* subject `NodeMapping` as its object, which must already exist
regardless of document order:

```mermaid
flowchart LR
    childtm["child TriplesMap<br/>EMP"] --> jq
    parenttm["parent TriplesMap<br/>DEPT"] -- "subject mapping<br/>reused as object" --> jq
    jq["JoinTableQuadMapping<br/>EMP ⋈ DEPT on rr:joinCondition"]
```

Without a join condition, child and parent must share the same logical table and
the quad stays a plain single-table mapping.

## How a term map becomes an engine mapping

### IRI term maps

```mermaid
flowchart TD
    tm{"IRI term map"}
    tm -- "rr:constant" --> const["ConstantIriMapping"]
    tm -- "rr:column" --> col["GeneratedIriClass<br/>no percent-encoding (§7.4)"]
    tm -- "rr:template" --> single{"single placeholder,<br/>int2 / int4 / int8 column?"}
    single -- "yes" --> intcls["IntegerUserIriClass<br/>typed, invertible"]
    single -- "no" --> gen["GeneratedIriClass<br/>percent-encoded placeholders"]
```

Integer is the only *typed* fast path: an integer's lexical form is provably
IRI-safe, so percent-encoding is the identity on it. Keeping the source column
means a bound IRI translates back to an integer comparison on it. Every other
column type gets a `GeneratedIriClass` expression — a singleton identity class
whose SQL value *is* the finished IRI, with the processor base applied when the
result is relative. That preserves R2RML's template and encoding semantics
exactly, at the cost of matching those IRIs as opaque strings.

#### Future specialized IRI classes

The engine provides additional `UserIriClass` implementations, but selecting one
is correct only when its forward and inverse transformations are exactly the
ones required by the R2RML term map. Standard R2RML normally does not state the
data constraints or database functions needed to prove that equivalence, so a
SQL type alone is not sufficient. In the absence of such proof, the complete
`GeneratedIriClass` expression remains the correctness-preserving fallback.

| Engine class | Potential R2RML use | Information or implementation still needed |
| --- | --- | --- |
| `StringUserIriClass` | A template with one string placeholder | An explicit guarantee that every value needs no R2RML placeholder encoding. A conservative initial contract could allow only `[A-Za-z0-9._~-]*`; merely knowing that a column is `varchar` is insufficient. |
| `EnumUserIriClass` | A template over a PostgreSQL enum column | Schema introspection must enumerate every label and calculate its correctly encoded resulting IRI. |
| `ListUserIriClass` | An `rr:column` whose values are already complete IRIs | A guarantee that every stored value is a valid absolute IRI; otherwise processor-base resolution and invalid-value handling still require the generated path. |
| `MapUserIriClass` | A narrow lookup-table or referencing-object-map shape | Recognition of a compatible join and proof that replacing the general `JoinTableQuadMapping` with a lookup preserves its semantics. |
| `GeneralUserIriClass` | A complex or multi-column IRI transformation | Suitable forward and inverse database functions. Ordinary R2RML does not name these functions, so this requires an extension, external configuration, or generated database functions. |

`StringUserIriClass` is the most direct next optimization: for a declared-safe,
single-placeholder string template it can retain the source column, concatenate
the fixed prefix and suffix, and turn a bound IRI back into an indexable string
comparison. Automatic selection must not infer the safety guarantee from the
column's character SQL type, because spaces, `%`, `/`, `?`, `#`, `:` and other
placeholder characters would have to be percent-encoded. A future implementation
should therefore require an explicit constraint (or prove one from database
metadata) and otherwise continue to use `GeneratedIriClass`.

### Literal object maps

```mermaid
flowchart TD
    om{"literal object map"}
    om -- "rr:language" --> lang["LangStringConstantTagClass"]
    om -- "no rr:datatype, or<br/>rr:datatype = natural datatype" --> nat["natural mapping (§10.2)<br/>built-in class from the SQL type"]
    om -- "rr:datatype xsd:string" --> str["xsd:string"]
    om -- "built-in datatype with<br/>matching native SQL type" --> native["matching built-in class"]
    om -- "incompatible or custom<br/>dynamic datatype" --> reject["R2RMLUnsupportedException"]
```

Everything but the override paths uses the column's natural lexical form. The
natural mapping follows the SQL type — int → `xsd:integer`, numeric →
`xsd:decimal`, float → `xsd:double`, likewise bool, date, timestamp — and falls
back to `xsd:string`.

Dynamic datatype overrides are intentionally restricted to combinations that do
not require lexical parsing. An override is accepted when it is the SQL type's
natural R2RML datatype, when it is `xsd:string`, or when the source uses the
built-in class's native PostgreSQL storage (`int2`/`xsd:short`, `int4`/`xsd:int`,
`int8`/`xsd:long`, `numeric`/`xsd:decimal`, `float4`/`xsd:float`,
`float8`/`xsd:double`, `bool`/`xsd:boolean`, and matching date/time types).
Other column- and template-valued overrides fail while loading the mapping.
Typed constant literals remain supported because their value is parsed from the
mapping document rather than converted from database rows.

### Blank nodes

Column- and template-valued blank-node maps both use the engine's string
blank-node class over the natural lexical form, so `int` `42` and `varchar`
`'42'` identify the same blank node, as R2RML requires.

## Error model

One checked exception hierarchy, split by *whose fault* the failure is:

```mermaid
classDiagram
    Exception <|-- R2RMLParseException
    R2RMLParseException <|-- R2RMLSyntaxException
    R2RMLParseException <|-- R2RMLUnsupportedException
    R2RMLParseException <|-- R2RMLSchemaException
```

- **`R2RMLSyntaxException`** — the document is malformed: bad Turtle, a triples
  map without `rr:logicalTable`, an ill-formed language tag, a `rr:graphMap` on
  an object map.
- **`R2RMLUnsupportedException`** — valid R2RML needing an engine primitive that
  does not exist yet: `rr:sqlQuery` logical tables, non-constant graph or
  predicate maps, catalog-qualified table names, SQL `TIME` columns, or a
  datatype override requiring lexical conversion. Failing loudly is deliberate
  — dropping a construct silently would mask a broken mapping as a working one.
- **`R2RMLSchemaException`** — the mapping is fine, the database it was loaded
  against is not: a referenced table or column is missing.

The loader performs no row-time datatype conversion. Incompatible datatype
overrides fail during configuration; runtime validation of generated IRIs
remains an engine limitation.

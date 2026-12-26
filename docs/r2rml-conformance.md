# R2RML implementation coverage

This document follows the [R2RML Recommendation](https://www.w3.org/TR/r2rml/).
It describes the loader's behavior on PostgreSQL, the assumptions behind it
and tests for individual rules. The [W3C test report](w3c-r2rml-test-suite.md)
records the observed outcomes. Neither the finite test suite nor this review
establishes complete processor conformance.

## Scope at a glance

| Sections | Evidence | Limits |
|---|---|---|
| 3–4 · processor and input | Turtle parsing, base IRIs, mapping checks, query-time errors | No standalone data validator or default mapping generator |
| 5 · logical tables | Database metadata, view preparation, quoted names and collation tests | Only the connected PostgreSQL database and SQL it accepts |
| 6–7 · triples and terms | Parser, template, IRI and literal tests | Registry snapshot, dialect allowlist and limited inverse-expression checks |
| 8–9 · references and graphs | Single and composite joins, same-row references, named graphs and blank-node identity | Same-query matching does not infer general SQL equivalence |
| 10 · conversion | Natural, native, lexical and opaque mappings | Unknown lexical spaces and PostgreSQL number formatting |
| 11 · output | Dataset comparison plus overlap, projection and count tests | Query rewrites and optimizer behavior are tested on selected inputs |

## 1 Introduction

The loader builds an engine configuration for virtual access to the
output dataset. The engine translates queries over the mapping into SQL
against the live database.

## 2 R2RML Overview and Example

The examples of the section are served by
[`r2rml-mapping-example`](https://github.com/Kastanek/r2rml-mapping-example/tree/5d161338cbd0beefed05038e375aecc328b8c87c),
including the R2RML views of sections 2.4 and 2.7.

## 3 Conformance evidence

The loader provides virtual access through the IDSM SPARQL engine. All 63
archived R2RML cases passed on the versions in the test report. These cases
exercise whole-dataset reads, mapping rejection or data errors. Focused
integration tests additionally exercise bound terms, joins and aggregates.
A passing result for a fixture covers the outcome the harness checked.

## 4 R2RML Processors and Mapping Documents

The loader requires a JDBC data source, checks that the processor base is an
absolute IRI, and applies the simple-concatenation rule to relative generated
IRIs.

### 4.1 Mapping Graphs and the R2RML Vocabulary

The parser finds mapping components in a Jena RDF graph by their R2RML
properties. It does not require `rdf:type` statements. Unrelated metadata
is ignored, and so are unknown or misplaced terms of the `rr:` namespace
([known limits](#known-limits)). Components identified by IRIs or blank nodes can be
referenced and reused. A triples map is recognised by any of its defining
properties (`rr:logicalTable`, `rr:subjectMap`, `rr:subject`,
`rr:predicateObjectMap`), so an incomplete one is reported rather than skipped.
The parser does not modify the mapping graph it is given.

### 4.2 RDF-based Turtle Syntax; Media Type

The loader reads UTF-8 Turtle with Jena's parser. A document that is not valid
UTF-8 is rejected with `R2RMLSyntaxException`, and a failure to read it reaches
the caller as the `IOException` it is (`R2RMLLoaderTest`). The document base and
the processor base are separate parameters of `R2RMLLoader.load`; another
overload takes a parsed Jena `Model`.

### 4.3 Data Errors

The loader generates SQL for data-dependent checks. For an IRI, the general
path checks the candidate as an absolute IRI and tries the processor base
concatenated with it if that fails. A malformed port can thus become valid
path text. A scheme prefix alone does not establish validity. When both
candidates fail, the error message identifies the input value. The integer
optimization excludes substitutions in an authority or an incomplete percent
escape. `DataErrorIT` covers both cases.

For recognized override datatypes a failed lexical conversion raises an
error when the expression is evaluated. PostgreSQL determines which expressions
a query evaluates. `DataErrorIT` exercises both a failing scan and a successful
lookup of a valid row in the same table. `ObjectLiteralIT` and the official
cases `R2RMLTC0019b` and `R2RMLTC0020b` provide additional examples.
The loader preserves the lexical form of unrecognized datatypes without
validating their value spaces. An infinite date or timestamp in a string
context (section 10.4) has no lexical form and raises a data error.

A template without column references generates the same term for every row,
so the loader builds it as a constant term and checks it when the mapping is
loaded: an invalid IRI, or a literal that its `rr:datatype` makes ill-typed,
is rejected with `R2RMLSyntaxException` (`SubjectMapIT`, `ObjectLiteralIT`).
`IriSyntax` checks the RFC 3987 grammar that `pgsparql` checks at query time,
without the rules of particular schemes that Jena adds, so `urn:uuid:graph`
stays as it is in a template and in a column (`ObjectIriIT`, `IriSyntaxTest`).
This is stricter than R2RML for an empty table, which would generate nothing
and so no error. Checking such a template in SQL is not an option: the check
has no row value, and PostgreSQL folds the constant failing branch into an
error of every query, valid template or not.

### 4.4 Default Mappings

The loader has no default mapping generator, which is optional.

## 5 Defining Logical Tables

A logical table is a base table, a SQL view or an R2RML view. Column names are
parsed as SQL identifiers and checked against the columns of the table, or of
the query of an R2RML view, when the mapping is loaded. PostgreSQL
folds the ASCII letters of a regular identifier to lower case, so the loader
does too; a delimited identifier keeps its spelling.

The loader reads a column's type from the metadata of a query over the table,
so a column of a domain has the type of the domain's base type, and a column
declared `serial`, `bigserial` or `smallserial` (or as an identity) has its
integer type. A join condition compares a column of a domain by its declared
type, as the engine knows it, and an integer IRI template casts it to the base
type.

The database role needs the `SELECT` privilege only on the columns of a table
or SQL view that the mapping uses, although the effective query of section 5.1
is `SELECT *`. A mapped column it may not read is an error when the mapping is
loaded (`DatabaseIntrospectionIT`).

### 5.1 Base Tables and SQL Views (`rr:tableName`)

The parser requires exactly one literal `rr:tableName` that is not empty. A name
may be qualified by a schema, and that by a catalog; PostgreSQL can query the
current database only, so a catalog must name it, and another catalog is
rejected as unsupported. An unqualified name is resolved through the search
path, as the effective query `SELECT * FROM name` resolves it, and the
schema-qualified table it resolves to is used from then on. The table takes
the names the catalog stores, which PostgreSQL truncates to 63 bytes, as the
engine finds its keys and collations by them. The same path reads tables and
database views. `LogicalTableIT` and `DatabaseIntrospectionIT` cover
these.

### 5.2 R2RML Views (`rr:sqlQuery`, `rr:sqlVersion`)

The loader strips surrounding whitespace and trailing semicolons, runs the
view as a subquery with `LIMIT 0` and reads its result metadata. This catches
SQL errors, duplicate labels and PostgreSQL's unnamed expression label
`?column?`. Assign explicit aliases to computed columns. The loader and the
engine use plain JDBC statements, so the driver does not take a `?` for a
parameter: JSONB operators such as `data ? 'key'` and question marks in quoted
names work (`DatabaseIntrospectionIT`, `SqlQueryIT`).

View joins use the query's collation. Character values read as RDF terms
use the code-point collation. `SqlQueryIT` tests both ordering and a join
between views whose keys compare equal under a case-insensitive ICU collation.
The loader assumes no keys for a view.

The repeatable `rr:sqlVersion` must be an IRI. The loader accepts `rr:SQL2008`
and a fixed list in `R2RMLVocab` based on the working group's non-normative
[list of identifiers](https://www.w3.org/2001/sw/wiki/RDB2RDF/SQL_Version_IRIs).
This policy rejects `rr:SQL1979` in `R2RMLTC0003a`. Accepting an identifier
does not translate SQL between dialects. PostgreSQL must accept the query.

The engine executes view SQL as part of queries that read the view. Treat
mappings as trusted configuration and restrict database privileges accordingly.

## 6 Mapping Logical Tables to RDF with Triples Maps

The parser requires exactly one resource-valued `rr:logicalTable` and exactly
one subject map, given by `rr:subjectMap` or the `rr:subject` shortcut, and
accepts any number of predicate-object maps. The columns that the subject,
predicate, object, graph and join maps reference are checked against the
logical tables they belong to.

### 6.1 Creating Resources with Subject Maps

A subject map is a term map whose term is the subject of every triple generated
from a row. Both `rr:subjectMap` and the `rr:subject` shortcut are supported.

### 6.2 Typing Resources (`rr:class`)

The parser accepts any number of IRI-valued `rr:class` properties. Every
generated subject gets an `rdf:type` triple for each class, in the graphs of the
subject map.

### 6.3 Creating Properties and Values with Predicate-Object Maps

Predicate maps are term maps generating IRIs: a constant (also the
`rr:predicate` shortcut), a column or a template; one that states another term
type is rejected. Object maps generate terms or reference another triples map,
also through shortcuts, and the predicate and object maps of a predicate-object
map combine as a cross product. The predicate of a referencing object map is
generated from the child row. `RowDependentTermMapIT` covers template- and
column-valued predicate maps, also on joins.

## 7 Creating RDF Terms with Term Maps

Every term map has exactly one of `rr:constant`, `rr:column` and `rr:template`,
and each of them is supported in all four positions.

### 7.1 Constant RDF Terms (`rr:constant`)

A constant must be an IRI in subject, predicate and graph maps, and an IRI or a
literal in object maps; the shortcut properties are read as the constant maps
they abbreviate. An `rr:termType` of a constant map is ignored.
A constant IRI, and one given by `rr:class`, must be valid by the grammar of
section 4.3. Jena only warns about `<http://example.com/{id}>`, a template
written as a constant, which would map every row to that IRI.
A constant map has no term type under [§7.4](https://www.w3.org/TR/r2rml/#termtype).
It therefore cannot be datatypeable. [§7.6](https://www.w3.org/TR/r2rml/#typed-literals)
prohibits a separate `rr:datatype` even if it matches the literal's datatype.
The parser also rejects a separate `rr:language`. Put the datatype or language
directly on the RDF literal.

For example, the constant `"01"^^xsd:integer` retains its lexical form
`"01"` and compares numerically as 1. Literals of unknown datatypes
retain their lexical form and datatype IRI.

A constant literal of `rdf:langString` or `rdf:dirLangString` without a language
tag, `"x"^^rdf:langString`, is not an RDF literal and is rejected with
`R2RMLSyntaxException`.

A literal with a base direction (`"x"@he--rtl`, RDF 1.2) is rejected as
unsupported, as the literal without the direction would be a different term.

### 7.2 From a Column (`rr:column`)

The value of `rr:column` is parsed as a column name and checked against the
logical table.

### 7.3 From a Template (`rr:template`)

Templates support column references, escaped curly braces and backslashes in
the text and in column names, SQL null, and IRI-safe UTF-8 percent-encoding of
the substituted values. An unescaped curly brace or any other escape is
rejected. The referenced columns are checked against the logical table. A
template without column references is a constant (section 4.3).

### 7.4 IRIs, Literals, Blank Nodes (`rr:termType`)

The parser checks the term types allowed in each position, applies the default
term type of object maps (a literal for a column, a language tag or a datatype),
and takes the term type of a constant from the constant. Section 4.3 describes
the query-time checks for generated IRIs.

### 7.5 Language Tags (`rr:language`)

Only a literal-valued column or template map can specify `rr:language`.
The parser rejects multiple values and combinations with `rr:datatype`.
Jena checks syntax. `LanguageTags` checks subtags against the bundled
[IANA registry](https://www.iana.org/assignments/language-subtag-registry/language-subtag-registry)
snapshot of 2026-11-30, rejects duplicate variants and extension singletons,
and recognizes private-use and grandfathered tags. The language tag of a
constant literal is checked the same way. The engine stores tags in lower case. `R2RMLParserTest` includes `zz`, `english`, private-use ranges
and a repeated variant.

The snapshot contains lowercase `Subtag` or `Tag` entries grouped by `Type`,
with private-use ranges expanded. New registrations require a snapshot
update. The loader does not validate extension-specific vocabularies or
enforce the registry's subtag prefix recommendations.

### 7.6 Typed Literals (`rr:datatype`)

At most one IRI-valued `rr:datatype` is allowed, on a literal term map without a
language tag. Any valid IRI is accepted as the datatype of column and template
maps, except `rdf:langString` and `rdf:dirLangString`, which need a language tag
and are rejected as unsupported in favour of `rr:language`. An IRI that is not
valid is rejected with `R2RMLSyntaxException`, also as the datatype of a constant
literal. Section 10.3 describes the generated values.

### 7.7 Inverse Expressions (`rr:inverseExpression`)

An inverse expression is a hint that cannot change the output dataset, so a
processor may ignore it. The loader checks that it is a non-empty literal on a
column- or template-valued term map, then ignores it. The loader does not
check the SQL expression, its column references or whether it inverts the term map.

## 8 Foreign Key Relationships among Logical Tables

A referencing object map has exactly one resource-valued `rr:parentTriplesMap`
and any number of `rr:joinCondition`s, each with exactly one literal `rr:child`
and `rr:parent`. The child and parent columns are checked against their logical
tables, and the subject map of the parent generates the object. Single-column,
composite and self joins work, as does a reference without a join condition
between triples maps of the same logical table, and either logical table may be
an R2RML view. SQL null never joins. Join conditions compare the plain columns
of base tables, so they can use indexes.

A table and a view whose SQL equals the table's effective query can share a
row without an explicit join. `SqlQueryIT` checks references in both directions.
For explicit joins, the loader uses a direct engine join when key information
is sufficient, each pair of join columns has the same SQL type, every join column
has the default collation or one that orders by code points, and the join does
not generate a blank node of the parent into a row-dependent graph (section 9.1).
Otherwise it projects the terms of the joined rows before
removing duplicates. See section 11.1.

PostgreSQL compares the join columns, so their types need a common equality. The
loader lets it check every join when the mapping is loaded and rejects one it
cannot compare, such as `integer` with `varchar` or any `json` column, with
`R2RMLSchemaException`. Convert such a column in an R2RML view (`SchemaErrorIT`).

## 9 Assigning Triples to Named Graphs

Graph maps are term maps on subject maps and predicate-object maps, given in
full or by the `rr:graph` shortcut: constants, and columns or templates that
generate a graph IRI per row. A mapping without graph maps generates into the
default graph; the graphs of a subject map and of a predicate-object map are
combined; `rr:defaultGraph`, also when a row-dependent graph map generates it,
is the default graph; repeated graph maps are collapsed; and `rdf:type` triples
go to the graphs of the subject map only. A graph map on an object-only resource is rejected.
A resource used in both subject and object roles can carry a graph for its
subject role. `RowDependentTermMapIT` and `GraphMapIT` exercise these paths.
The official case `R2RMLTC0008a` uses a template-valued graph map.

### 9.1 Scope of Blank Nodes

The default graph has its own blank-node segment. Named graphs share
another segment, with each value prefixed by the graph IRI and a space.
A constant graph and a generated graph that name the same IRI therefore
use the same representation. A join that needs a child graph and a parent
blank-node value projects both in a virtual table before applying the scope.
`RdfSetSemanticsIT` and `RowDependentTermMapIT` exercise these paths.

## 10 Datatype Conversions

The loader implements the natural mappings, the datatype-override mappings and
the natural lexical forms in string contexts for PostgreSQL.

### 10.1 Introduction

This section of the Recommendation is informative.

### 10.2 Natural Mapping of SQL Values

| SQL type | RDF |
|---|---|
| `smallint`, `integer`, `bigint` (also `serial` and identity columns) | `xsd:integer` |
| `numeric` | `xsd:decimal` |
| `real`, `double precision` | `xsd:double`; a `real` widens through its shortest text form, so `90.31` stays `9.031E1` rather than `9.030999755859375E1` |
| `boolean` | `xsd:boolean` |
| `date` | `xsd:date` |
| `timestamp`, `timestamp with time zone` | `xsd:dateTime`; a zoned value in UTC with `Z` |
| `time`, `time with time zone` | `xsd:time`; a zoned value in UTC with `Z`, as PostgreSQL allows offsets such as `+15` or `+01:02:03` that `xsd:time` cannot represent |
| `bytea` | `xsd:hexBinary`, in upper case |
| character and all other types | `xsd:string` |

A `CHAR(n)` value keeps its padding. The loader reads each value through
`pg_catalog.bpcharout` so even a view combining different widths preserves
the trailing spaces. A column of
a domain maps as the base type of the domain. The engine has no `xsd:time` or
`xsd:hexBinary` class, so those literals keep their lexical form and datatype
IRI and are compared as terms. Infinite dates and timestamps and the special
values of `numeric` have no correct mapping ([known limits](#known-limits)).

Character values are typed `xsd:string`, where R2RML 1.0 speaks of plain
literals; RDF 1.1 made the two the same terms, as the official cases expect.
`ObjectLiteralIT`, `DatabaseIntrospectionIT` and the official cases
`R2RMLTC0016a` to `R2RMLTC0016e` and `R2RMLTC0018a` cover the mappings.

### 10.3 Datatype-override Mapping of SQL Values

An override to the natural datatype keeps the natural mapping, and
`xsd:string` keeps the natural lexical form. An override to a datatype the SQL
type stores natively (`smallint` to `xsd:short`, `integer` to `xsd:int`,
`bigint` to `xsd:long`, `real` to `xsd:float`) uses the engine's class of that
datatype. Any other override converts the natural lexical form: `'01'`
overridden to `xsd:integer` is `"01"^^xsd:integer`. A literal of `xsd:boolean`,
`xsd:decimal`, `xsd:integer` and its derived integer types, `xsd:float`,
`xsd:double`, `xsd:date`, `xsd:dateTime` or `xsd:dayTimeDuration` is built in
the engine's universal literal type, which keeps both its lexical form and its
value, and an ill-typed one raises a data error (section 4.3). The value is one
of a PostgreSQL type, so a valid literal outside that type raises the same
error: a fraction of a second beyond microseconds, an `xsd:dateTime` after the
year 294276, an `xsd:date` after 5874897, either of them before 24 November
-4713, or an `xsd:dayTimeDuration` of 106751992 days or more (`ObjectLiteralIT`).
An `xsd:time` or
`xsd:hexBinary` literal is checked against the lexical space of its datatype
and raises a data error when it does not match. A literal of any other
datatype, such as `xsd:gYear`, `xsd:anyURI` or a custom one, keeps its lexical
form and datatype IRI without a check.

### 10.4 Non-String Columns in String Contexts

IRI and literal templates, language-tagged literals, `xsd:string` overrides and
blank-node column maps convert a value to its natural lexical form in the same
way: a date or timestamp in the form of XML Schema (`2020-01-01T10:00:00`),
whatever the `DateStyle` of the session, with the years before the common era
of XML Schema 1.1, which the engine also uses (`0000` for 1 BC, `-0043` for
44 BC); an infinite value is a data error; a zoned timestamp or time in UTC with
`Z`; a boolean as `true` or `false`; the special floating-point values as
`INF`, `-INF` and `NaN`; binary values in upper-case hexadecimal.

The other conversions use PostgreSQL's text output, which assumes the default
`extra_float_digits` of at least 1 (since PostgreSQL 12, the shortest exact
form of a floating-point number). The text of an `interval` follows the
`IntervalStyle` of the session: `1 day 02:00:00` by default, and `P1DT2H`, the
only form an override to `xsd:dayTimeDuration` accepts, with `iso_8601`. String
constants in the generated SQL are
written as the engine writes them, so they do not depend on
`standard_conforming_strings` (`DatabaseIntrospectionIT`).

**Number formatting in string contexts.** PostgreSQL can render a double
as `1e+20` where the canonical XSD spelling is `1.0E20`, and can retain a
numeric scale such as `1.50`. Section 10.4 prefers canonical forms. The loader
uses PostgreSQL's output for these substitutions. Do not rely on canonical
number spelling in generated identifiers.

### 10.5 Summary of XSD Lexical Forms

This section of the Recommendation is informative. Sections 10.2 and 10.4
describe the lexical forms that the loader generates.

## 11 The Output Dataset

Only the tables and columns the mapping references contribute triples. A named
graph without triples is not part of the dataset: the engine evaluates graph
patterns over the graphs the mappings generate, so the graph of an empty table
cannot be enumerated (`GraphMapIT`).

### 11.1 The Generated RDF Triples of a Triples Map

The loader generates the cross product of predicate maps and object maps,
`rdf:type` triples for every class of the subject map, the combined graphs of
the subject map and the predicate-object map, and, for a referencing object
map, the parent's subject. A triple is not generated when its subject,
predicate, object or graph is null. The engine requires the terms a query reads
to be present; the loader adds the condition for a row-dependent predicate,
which a negated property path does not read.

An RDF graph is a set. SPARQL solutions can have multiplicity. The loader
therefore removes repeated quads before projecting query variables.
Merging several graphs with `FROM` and tables with inheritance children are the
exceptions ([known limits](#known-limits)).
`QuadSource` groups sources that may agree in all four positions.
Disjoint engine classes can rule out a match, for example when two integer
templates have incompatible prefixes or literal maps use different fixed
language tags. Isolated single-table sources use the engine's distinct flag,
which removes duplicates over the columns of the terms a query reads. A query
with `FROM` does not read the graph, and a negated property path does not read
the predicate, so a source with a constant subject and object may have no such
columns. It takes the `UNION` path, which generates each quad once, and none
for an empty table.
Potentially overlapping sources use SQL `UNION` over the generated terms.
If the subject and parent lookup do not guarantee a unique result,
the loader projects distinct terms without the join keys. The [architecture](architecture.md) describes the
selection criteria and the cost of conservative grouping.

`RdfSetSemanticsIT` covers duplicate rows, constant triples over many rows,
a converted literal equal to a native one, equivalent object shortcuts,
different join keys reaching one object, lexical variants of an integer,
and an overlap between a base table and a view. In the last case, three
different subjects share the same object. The projected object must occur
three times and the duplicate source must not add a fourth occurrence.
`RowDependentTermMapIT` checks overlaps involving predicates and graphs.
The W3C harness checks for duplicate quads before dataset comparison.

### 11.2 The Generated RDF Term of a Term Map

A constant map generates its term exactly. Column and template maps generate
no term for SQL null; IRI templates percent-encode the substituted values;
the processor base is tried when the original IRI is invalid. The checks in
section 4.3 can raise data errors. Literals follow the mappings of section 10. Every
column-valued blank-node map reads the natural lexical form of the value, so the
integer `42` and the string `"42"` are one blank node within a graph.

## Appendices

Appendices A, B and D are informative, and appendix C lists references.

## Known limits

The mapping loads in the following cases, except for the long column name, but
a query can give a wrong result or fail:

- **Several `FROM` graphs.** SPARQL merges the graphs of `FROM <g1> FROM <g2>`
  into one default graph, where a triple exists once. The engine only unites
  them, so a triple that is in both graphs is returned twice and counted twice.
- **Tables with inheritance children.** PostgreSQL enforces a unique index only
  within one table, but a query of a parent table also reads the rows of its
  `INHERITS` children. The engine takes the index for a key of all these rows, so
  a triple generated from a parent row and from a child row with the same key is
  returned twice. An R2RML view over the table has no key and gives the triple
  once. Partitioned tables are not affected, as their unique indexes cover all
  partitions.
- **Number of solutions of a negated property path.** Two triples that differ
  only in the predicate, `ex:s ex:a "x"` and `ex:s ex:b "x"`, can give
  `?s !ex:c ?o` one solution or two. SPARQL 1.1 (section 18.4) defines the result
  as a set, so one is expected. The engine returns one when a row-dependent
  predicate map generates both triples and the loader can rule out that another
  map generates them too, and otherwise two. An added triples map can therefore
  change a `COUNT(*)`; use `SELECT DISTINCT` or `COUNT(DISTINCT ...)`.
- **Infinite and special values.** Without a datatype override, an infinite
  `date` gives the wrong literal `"+999999999-12-31"^^xsd:date`. An infinite
  `timestamp`, and `NaN` or an infinity of `numeric`, fail when the result is
  read, and `STR` of such a `numeric` gives `"NaN.0"` or `"Infinity.0"`. XML
  Schema has no such dates or decimals. The values of `real` and
  `double precision` are correct, and in a string context (section 10.4) an
  infinite date or timestamp is a data error.
- **Unknown or misplaced `rr:` terms.** The parser ignores them without a
  message, as section 4.1 of the Recommendation allows. A misspelled
  `rr:joinConditions` therefore removes the join: the referencing object map
  then takes the parent's subject from the same row.
- **Text that depends on the session.** The text of a range, an array of dates
  or timestamps, or another type without a natural mapping is PostgreSQL's
  output, so it follows the `DateStyle` and `TimeZone` of the session, and the
  text of `money` follows `lc_monetary`. Set them for the data source, or
  convert the value in an R2RML view.
- **Long column names.** PostgreSQL keeps 63 bytes of a name. The mapping can
  use the full name of a table, but it has to name a column as the catalog
  stores it; a longer name is rejected with `R2RMLSchemaException`.
- **Joins under a nondeterministic collation.** When several parent keys equal
  one child value only by the collation, for example `a` and `A`, and a unique
  index tells them apart, PostgreSQL 16 can stop at the first parent it finds.
  A triple with another parent can then be missing, depending on the query plan.

## Tests

`mvn verify` runs the unit tests, the integration tests against PostgreSQL with
pgsparql, and the official W3C test suite (a check of the manifest and the 63
R2RML cases, all of which must pass). See
[`w3c-r2rml-test-suite.md`](w3c-r2rml-test-suite.md) for the suite. The table links specific
behaviors to the tests that exercise them.

| Claim | Test |
|---|---|
| a database view backs a logical table | `LogicalTableIT` |
| regular identifiers fold, delimited ones keep their spelling | `SqlIdentifiersTest` |
| an unqualified name resolves through the search path; a catalog must name the current database | `LogicalTableIT`, `DatabaseIntrospectionIT` |
| `serial`, identity and domain columns map by their integer type | `DatabaseIntrospectionIT` |
| the database role needs to read only the mapped columns | `DatabaseIntrospectionIT` |
| an R2RML view computes columns and joins with tables and views | `SqlQueryIT` |
| a view with duplicate or unnamed columns, or invalid SQL, is rejected | `SqlQueryIT` |
| question marks in quoted names and the JSONB `?` operator | `SqlQueryIT`, `DatabaseIntrospectionIT` |
| an undefined `rr:sqlVersion` is rejected | `R2RMLParserTest` |
| row-dependent predicates and graphs, also on joins | `RowDependentTermMapIT` |
| a row-dependent `rr:defaultGraph` is the default graph | `RowDependentTermMapIT` |
| a row-dependent graph or predicate equal to a constant one generates each triple once | `RowDependentTermMapIT` |
| a row with a null predicate matches no negated property path | `RowDependentTermMapIT` |
| a constant subject and object are not repeated per row under `FROM` or a negated property path | `RdfSetSemanticsIT` |
| blank nodes, also joined ones, are scoped to constant and row-dependent graphs | `RdfSetSemanticsIT`, `RowDependentTermMapIT` |
| duplicate rows, also on either side of a join, generate each triple once | `RdfSetSemanticsIT` |
| parent keys that are equal only by an implicit conversion or a collation generate each triple once | `RdfSetSemanticsIT` |
| disjoint employee and department templates retain integer keys, while overlapping prefixes can produce a single quad | `RdfSetSemanticsIT` |
| an empty named graph is not enumerated | `GraphMapIT` |
| invalid generated IRIs and ill-typed override literals raise a data error, and the mapping still loads | `DataErrorIT`, `ObjectLiteralIT` |
| overrides convert lexically and keep the lexical form | `ObjectLiteralIT`, `LiteralClassPickerTest` |
| `CHAR(n)`, `time`, `timetz`, `bytea` and `real` natural mappings | `ObjectLiteralIT` |
| lexical forms of dates and timestamps do not depend on `DateStyle`, the text of an interval follows `IntervalStyle` | `DatabaseIntrospectionIT` |
| constant literals keep their lexical form and value | `ObjectLiteralIT` |
| a constant literal with a base direction, or of `rdf:langString` without a language tag, is rejected | `R2RMLParserTest` |
| a constant IRI that is not valid is rejected in every position, also as a datatype | `R2RMLParserTest` |
| a document that is not UTF-8 is rejected, and a failure to read it is an `IOException` | `R2RMLLoaderTest` |
| several mapping documents are served together by merging their graphs | `StructureAndEdgeCaseIT` |
| a template without column references generates the IRI that a column with the same text does | `ObjectIriIT`, `IriSyntaxTest` |
| a column of a locale collation is mapped and ordered by code points | `ObjectLiteralIT`, `SqlQueryIT` |
| a join is not rejected for a namesake column of a locale collation | `RefObjectMapIT` |
| registered subtags, duplicate variants and private-use tags | `R2RMLParserTest` |
| template escapes are checked in the text and in column names | `R2RMLTemplateTest` |
| a mapping that does not fit the database is rejected when it is loaded | `SchemaErrorIT`, `SqlQueryIT` |
| foreign catalogs and overrides requiring language tags are rejected | `DatabaseIntrospectionIT`, `LiteralClassPickerTest` |

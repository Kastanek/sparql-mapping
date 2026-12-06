# R2RML Conformance

This document compares the R2RML loader with the
[W3C R2RML Recommendation](https://www.w3.org/TR/r2rml/), section by section, and
names the tests that support each conclusion.

Each section has one of these statuses:

- **Conformant**: the loader meets every requirement of the section, and tests
  cover them.
- **Partial**: an open item remains in the section or in one of its
  subsections.
- **Informative**: the section states no requirement of a processor.

A section is conformant only when all its subsections are. Each open item is
one of:

- **Engine-blocked**: the fix needs a primitive the IDSM SPARQL engine does not
  provide. The item names the primitive.
- **Non-conformance**: the loader breaks a requirement of the Recommendation to
  keep the engine's optimizations; the item states the trade.
- **Deviation**: the loader departs from a preference (a *should*) of the
  Recommendation.
- **Known limitation**: a PostgreSQL behaviour outside the scope of the
  Recommendation that the loader does not reproduce.

## Summary

| Section | Status |
|---|---|
| 1 Introduction | Informative |
| 2 R2RML Overview and Example | Informative |
| 3 Conformance | Partial |
| 4 R2RML Processors and Mapping Documents | Conformant |
| 5 Defining Logical Tables | Partial (5.2) |
| 6 Mapping Logical Tables to RDF with Triples Maps | Conformant |
| 7 Creating RDF Terms with Term Maps | Conformant |
| 8 Foreign Key Relationships among Logical Tables | Conformant |
| 9 Assigning Triples to Named Graphs | Partial (9.1) |
| 10 Datatype Conversions | Partial (10.4) |
| 11 The Output Dataset | Partial (11.1) |

The open items are:

| Section | Item | Kind |
|---|---|---|
| 5.2 | a join condition between views compares character columns by code points | Known limitation |
| 9.1 | a referencing object map to blank-node subjects cannot target a row-dependent graph | Engine-blocked |
| 9.1 | a blank node generated into one graph both by a constant and by a row-dependent graph map is two nodes | Non-conformance |
| 10.4 | floating-point exponents keep PostgreSQL's spelling in string contexts | Deviation |
| 11.1 | two term maps that generate the same triple expose it twice | Non-conformance |
| 11.1 | child rows that reach one object through different join keys repeat the triple | Non-conformance |

## 1 Introduction: Informative

The section describes the purpose and processing model of R2RML. The loader
gives virtual access to the output dataset: it builds an engine configuration,
and the engine translates every SPARQL query to SQL over the live database.

## 2 R2RML Overview and Example: Informative

The examples of the section are served by
[`r2rml-mapping-example`](https://github.com/Kastanek/r2rml-mapping-example),
including the R2RML views of sections 2.4 and 2.7.

## 3 Conformance: Partial

The loader is an R2RML processor that gives virtual access to the output
dataset through the SPARQL engine, and it passes all 63 official W3C R2RML
test cases. It executes every construct of the Recommendation but one
combination: a referencing object map to blank-node subjects in a row-dependent
graph (section 9.1). Its output dataset differs from the one the Recommendation
defines in the cases listed as non-conformances above: it can contain a triple
more than once, and in one combination of graph maps it splits a blank node in
two.

## 4 R2RML Processors and Mapping Documents: Conformant

The loader requires a JDBC data source, checks that the processor base is an
absolute IRI, and applies the simple-concatenation rule to relative generated
IRIs.

### 4.1 Mapping Graphs and the R2RML Vocabulary: Conformant

The parser reads the document into a Jena RDF graph and finds the mapping
components by their R2RML properties, not by `rdf:type` statements. Other
triples have no effect, and components identified by IRIs or blank nodes can be
referenced and reused. A triples map is recognised by any of its defining
properties (`rr:logicalTable`, `rr:subjectMap`, `rr:subject`,
`rr:predicateObjectMap`), so an incomplete one is reported rather than skipped.
The parser does not modify the mapping graph it is given.

### 4.2 RDF-based Turtle Syntax; Media Type: Conformant

The loader reads UTF-8 Turtle with Jena's parser. The document base and the
processor base are separate parameters of `R2RMLLoader.load`; another overload
takes a parsed Jena `Model`.

### 4.3 Data Errors: Conformant

An operation that accesses an invalid generated term fails. The generated SQL
raises the error at query time, for the rows that generate the term:

- an IRI generated from a column or a template is checked by the RFC 3987
  parser of pgsparql (`sparql.iri_string`); an invalid one raises
  `R2RML data error: generated IRI is not valid: ...`;
- a literal of an overridden datatype that the loader recognises (the built-in
  XSD datatypes of the engine, `xsd:hexBinary` and `xsd:time`) is checked
  against the lexical space of the datatype; an ill-typed one raises
  `R2RML data error: ill-typed literal of datatype <...>`.

A query that does not generate the invalid term is unaffected. A literal of a
datatype the loader does not recognise (a custom datatype, `xsd:gYear`) is not
ill-typed (RDF 1.1 Concepts, section 3.3), so it raises no error. The mapping
itself still loads. `DataErrorIT`, `ObjectLiteralIT` and the official cases
`R2RMLTC0019b` and `R2RMLTC0020b` cover these.

### 4.4 Default Mappings: Informative

The loader has no default mapping generator, which is optional.

## 5 Defining Logical Tables: Partial

A logical table is a base table, a SQL view or an R2RML view. Column names are
parsed as SQL identifiers and checked against the columns of the table, or of
the prepared query of an R2RML view, when the mapping is loaded. PostgreSQL
folds the ASCII letters of a regular identifier to lower case, so the loader
does too; a delimited identifier keeps its spelling.

The loader reads a column's type from the metadata of a query over the table,
so a column of a domain has the type of the domain's base type, and a column
declared `serial`, `bigserial` or `smallserial` (or as an identity) has its
integer type.

### 5.1 Base Tables and SQL Views (`rr:tableName`): Conformant

The parser requires exactly one literal `rr:tableName` that is not empty. A name
may be qualified by a schema, and that by a catalog; PostgreSQL can query the
current database only, so a catalog must name it, and another catalog is
rejected as unsupported. An unqualified name is resolved through the search
path, as the effective query `SELECT * FROM name` resolves it, and the
schema-qualified table it resolves to is used from then on. The same path reads
tables and database views. `LogicalTableIT` and `DatabaseIntrospectionIT` cover
these.

### 5.2 R2RML Views (`rr:sqlQuery`, `rr:sqlVersion`): Partial

An `rr:sqlQuery` becomes an engine virtual table defined by the query, which
every statement reading it declares in a `WITH` clause. The loader prepares the
query, without executing it, to read the result columns and their types. A
query the database cannot prepare, a result with duplicate column names (which
R2RML forbids) and an unnamed computed column are rejected when the mapping is
loaded. The query is prepared inside the subselect the engine reads it from, so
a query that cannot stand there is rejected too. A trailing semicolon is
dropped, a query may end in a line comment, and it may use the `?` operators of
`jsonb`. Views of the same query text are one logical table, so a referencing
object map between them needs no join condition. Character columns are read in
the `"C"` collation (section 10). Nothing is known about the keys of a view, so
the engine reads it as it would a table without keys.

The query is SQL the mapping author writes, and the engine executes it as part
of every query that reads the view. A mapping is therefore trusted
configuration, like the SQL of a programmatic configuration; a deployment that
must not modify data should connect as a role that can only read.

`rr:sqlVersion` is repeatable and must be an IRI that the section names:
`rr:SQL2008` or one of the list kept by the RDB2RDF working group
(`rr:PostgreSQL`, `rr:MySQL`, `rr:Oracle`, ...). An undefined identifier is
rejected, as the official case `R2RMLTC0003a` requires. `SqlQueryIT` covers
views, joins to and between views, the checks of the result columns, and
ordering by code points; thirteen official cases use views.

**Open: a join condition between views compares character columns by code
points.** *Known limitation.* A `rr:joinCondition` compares the columns of the
view's projection, which reads them in the `"C"` collation. Under a
nondeterministic collation, such as a case-insensitive ICU collation, keys
`'A'` and `'a'` join in SQL but not in the mapping. The join conditions of base
tables compare the plain columns and are unaffected. A view could expose each
character column twice, in its own collation for joins and in `"C"` for terms,
at the cost of a wider virtual table for every view.

## 6 Mapping Logical Tables to RDF with Triples Maps: Conformant

The parser requires exactly one resource-valued `rr:logicalTable` and exactly
one subject map, given by `rr:subjectMap` or the `rr:subject` shortcut, and
accepts any number of predicate-object maps. The columns that the subject,
predicate, object, graph and join maps reference are checked against the
logical tables they belong to.

### 6.1 Creating Resources with Subject Maps: Conformant

A subject map is a term map whose term is the subject of every triple generated
from a row. Both `rr:subjectMap` and the `rr:subject` shortcut are supported.

### 6.2 Typing Resources (`rr:class`): Conformant

The parser accepts any number of IRI-valued `rr:class` properties. Every
generated subject gets an `rdf:type` triple for each class, in the graphs of the
subject map.

### 6.3 Creating Properties and Values with Predicate-Object Maps: Conformant

Predicate maps are term maps generating IRIs: a constant (also the
`rr:predicate` shortcut), a column or a template; one that states another term
type is rejected. Object maps generate terms or reference another triples map,
also through shortcuts, and the predicate and object maps of a predicate-object
map combine as a cross product. The predicate of a referencing object map is
generated from the child row. `RowDependentTermMapIT` covers template- and
column-valued predicate maps, also on joins.

## 7 Creating RDF Terms with Term Maps: Conformant

Every term map has exactly one of `rr:constant`, `rr:column` and `rr:template`,
and each of them is supported in all four positions.

### 7.1 Constant RDF Terms (`rr:constant`): Conformant

A constant must be an IRI in subject, predicate and graph maps, and an IRI or a
literal in object maps; the shortcut properties are read as the constant maps
they abbreviate. An `rr:termType` of a constant map is ignored. A constant
literal is exactly the term the mapping gives: `"01"^^xsd:integer` is returned as
`"01"` and still compares and orders as the integer 1, and a literal of a
datatype the engine does not know keeps its lexical form and datatype IRI.

### 7.2 From a Column (`rr:column`): Conformant

The value of `rr:column` is parsed as a column name and checked against the
logical table.

### 7.3 From a Template (`rr:template`): Conformant

Templates support column references, escaped curly braces and backslashes in
the text and in column names, SQL null, and IRI-safe UTF-8 percent-encoding of
the substituted values. An unescaped curly brace or any other escape is
rejected. The referenced columns are checked against the logical table.

### 7.4 IRIs, Literals, Blank Nodes (`rr:termType`): Conformant

The parser checks the term types allowed in each position, applies the default
term type of object maps (a literal for a column, a language tag or a datatype),
and takes the term type of a constant from the constant. A term map that
generates an invalid IRI raises a data error (section 4.3).

### 7.5 Language Tags (`rr:language`): Conformant

`rr:language` is allowed on literal term maps only, at most once, and not
together with `rr:datatype`. The tag must be well-formed (Jena's `LangTagX`) and
have a primary language subtag that can be registered: BCP 47 reserves
four-letter subtags and registers none of five to eight letters, so `"english"`
(official case `R2RMLTC0015b`) is rejected, while the `x-` and `i-` prefixes are
accepted. The loader does not check the other subtags against the IANA
registry. The engine stores tags in lower case, which RDF 1.1 treats as the same
tag.

### 7.6 Typed Literals (`rr:datatype`): Conformant

At most one IRI-valued `rr:datatype` is allowed, on a literal term map without a
language tag. Any datatype IRI is accepted for column and template maps, except
`rdf:langString` and `rdf:dirLangString`, which need a language tag and are
rejected as unsupported in favour of `rr:language`. Section 10.3 describes the
generated values.

### 7.7 Inverse Expressions (`rr:inverseExpression`): Conformant

An inverse expression is a hint that cannot change the output dataset, so a
processor may ignore it. The loader checks that it is a non-empty literal on a
column- or template-valued term map, as the section requires, and then ignores
it.

## 8 Foreign Key Relationships among Logical Tables: Conformant

A referencing object map has exactly one resource-valued `rr:parentTriplesMap`
and any number of `rr:joinCondition`s, each with exactly one literal `rr:child`
and `rr:parent`. The child and parent columns are checked against their logical
tables, and the subject map of the parent generates the object. Single-column,
composite and self joins work, as does a reference without a join condition
between triples maps of the same logical table, and either logical table may be
an R2RML view. SQL null never joins. Join conditions compare the plain columns
of base tables, so they can use indexes.

Duplicate rows of either joined table generate each triple once
(`RdfSetSemanticsIT`). The exception, child rows that reach one object through
different join keys, is an open item of section 11.1.

## 9 Assigning Triples to Named Graphs: Partial

Graph maps are term maps on subject maps and predicate-object maps, given in
full or by the `rr:graph` shortcut: constants, and columns or templates that
generate a graph IRI per row. A mapping without graph maps generates into the
default graph; the graphs of a subject map and of a predicate-object map are
combined; `rr:defaultGraph`, also when a row-dependent graph map generates it,
is the default graph; repeated graph maps are collapsed; and `rdf:type` triples
go to the graphs of the subject map only. A graph map on an object map is
rejected as invalid. `RowDependentTermMapIT` and `GraphMapIT` cover these, and
the official case `R2RMLTC0008a` uses a template-valued graph map.

### 9.1 Scope of Blank Nodes: Partial

Blank nodes are scoped to the graph they are generated into. Each constant
graph has a blank-node segment of its own in the engine's string blank-node
class, so a value generates the same blank node within a graph and distinct
ones across graphs. In a row-dependent graph, the value of a blank node is
prefixed by the generated graph IRI (which contains no space), which scopes it
in the same way. `RdfSetSemanticsIT` and `RowDependentTermMapIT` cover both.

**Open: a referencing object map to blank-node subjects cannot target a
row-dependent graph.** *Engine-blocked.* The parent's blank node would have to
carry the graph IRI generated from the child row, but a join mapping of the
engine takes each term from the columns of one table, and the object comes from
the parent's. It needs a term computed from the columns of several joined
tables. The loader rejects such a mapping as unsupported. Registering the SQL
join of the two tables as a virtual table would express it, at the cost of
hiding both tables, their keys and indexes from the engine's optimizations.

**Open: a blank node generated into one graph both by a constant and by a
row-dependent graph map is two nodes.** *Non-conformance.* When one triples map
names a graph by a constant and another generates the same graph IRI per row,
one value gives two blank nodes in that graph, one of each representation.
Unifying them would put the graph IRI into the value of every blank node of
every constant graph, which lengthens the key of every blank-node join for a
combination no official test case uses.

## 10 Datatype Conversions: Partial

The loader implements the natural mappings, the datatype-override mappings and
the natural lexical forms in string contexts for PostgreSQL.

### 10.1 Introduction: Informative

### 10.2 Natural Mapping of SQL Values: Conformant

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

A `CHAR(n)` value keeps its padding: PostgreSQL drops it in any cast of a
`bpchar`, so the loader pads the value back to the declared length. A column of
a domain maps as the base type of the domain. The engine has no `xsd:time` or
`xsd:hexBinary` class, so those literals keep their lexical form and datatype
IRI and are compared as terms.

Character values are typed `xsd:string`, where R2RML 1.0 speaks of plain
literals; RDF 1.1 made the two the same terms, as the official cases expect.
`ObjectLiteralIT`, `DatabaseIntrospectionIT` and the official cases
`R2RMLTC0016a` to `R2RMLTC0016e` and `R2RMLTC0018a` cover the mappings.

### 10.3 Datatype-override Mapping of SQL Values: Conformant

An override to the natural datatype keeps the natural mapping, and
`xsd:string` keeps the natural lexical form. An override to a datatype the SQL
type stores natively (`smallint` to `xsd:short`, `integer` to `xsd:int`,
`bigint` to `xsd:long`, `real` to `xsd:float`) uses the engine's class of that
datatype. Any other override converts the natural lexical form: `'01'`
overridden to `xsd:integer` is `"01"^^xsd:integer`. A literal of a built-in
datatype is built in the engine's universal literal type, which keeps both its
lexical form and its value, and an ill-typed one raises a data error
(section 4.3). A literal of a datatype without an engine class keeps its
lexical form and datatype IRI.

### 10.4 Non-String Columns in String Contexts: Partial

IRI and literal templates, language-tagged literals, `xsd:string` overrides and
blank-node column maps convert a value to its natural lexical form in the same
way: a date or timestamp in the form of XML Schema (`2020-01-01T10:00:00`),
whatever the `DateStyle` of the session; a zoned timestamp or time in UTC with
`Z`; a boolean as `true` or `false`; the special floating-point values as
`INF`, `-INF` and `NaN`; binary values in upper-case hexadecimal.

The other conversions use PostgreSQL's text output, which assumes the defaults
of two settings: `extra_float_digits` of at least 1 (since PostgreSQL 12, the
shortest exact form of a floating-point number) and
`standard_conforming_strings` on (since PostgreSQL 9.1).

**Open: floating-point exponents keep PostgreSQL's spelling in string
contexts.** *Deviation.* A `double precision` value in a string renders as
`1e+20` where the canonical `xsd:double` form is `1.0E20`, and a `numeric`
keeps its scale (`1.50`, not `1.5`). The section prefers canonical forms but
does not require them, and producing them would mean reimplementing XSD number
formatting in SQL. Literal values are unaffected: the engine prints a natural
`xsd:double` or `xsd:decimal` canonically.

### 10.5 Summary of XSD Lexical Forms: Informative

## 11 The Output Dataset: Partial

Only the tables and columns the mapping references contribute triples. A named
graph without triples is not part of the dataset: the engine evaluates graph
patterns over the graphs the mappings generate, so the graph of an empty table
cannot be enumerated (`GraphMapIT`).

### 11.1 The Generated RDF Triples of a Triples Map: Partial

The loader generates the cross product of predicate maps and object maps,
`rdf:type` triples for every class of the subject map, the combined graphs of
the subject map and the predicate-object map, and, for a referencing object
map, the parent's subject. A triple is not generated when its subject,
predicate, object or graph is null.

The engine adds up the quads of all mappings, so the loader makes the graph maps
of a position, and the predicate maps of a predicate-object map, disjoint: a
row-dependent graph or predicate map leaves out the rows whose IRI a constant
map, or an earlier row-dependent map, of the same position already generates.
A row whose graph column names the constant graph, or `rr:defaultGraph` next to
a constant `rr:defaultGraph`, therefore generates each triple once
(`RowDependentTermMapIT`).

Every quad mapping is registered as distinct, so duplicate rows of a table or a
view, and duplicate rows on either side of a join, generate each triple once.
The engine leaves out the deduplication when a key of the table covers the
columns of the mapping, which holds for a mapping of plain key columns, but not
for one that reads an expression, such as a generated IRI, a padded `CHAR(n)`
value or a column read in the `"C"` collation. `RdfSetSemanticsIT` and the
official cases `R2RMLTC0005a`, `R2RMLTC0005b`, `R2RMLTC0012a`, `R2RMLTC0012b` and
`R2RMLTC0012e` cover it; the W3C harness fails on any repeated quad.

**Open: two term maps that generate the same triple expose it twice.**
*Non-conformance.* Each object map, predicate-object map and triples map
registers a mapping of its own. Two object maps of one predicate that generate
the same object, or two triples maps that generate the same triple (for
instance the same `rr:class` for one subject), expose the triple twice to a
query without `DISTINCT`, so a count over them is too high. Making the mappings
disjoint would need a condition comparing the terms of every such pair, also
for literals of different classes and lexical forms, or reading their union as
one virtual table with `SELECT DISTINCT`, which hides the base tables, their
keys and indexes from the engine's optimizations. No official test case covers
it.

**Open: child rows that reach one object through different join keys repeat
the triple.** *Non-conformance.* The engine reads each table of a join mapping
as distinct, over the columns of its terms and its join, but does not
deduplicate the joined rows. Enrolments `(1, 'A')` and `(1, 'B')` joined to
courses `A` and `B` of one department `CS` give `<student/1> ex:dept <dept/CS>`
twice. Registering such a join as a virtual table with `SELECT DISTINCT` over
its terms would remove the repetition, but it hides both tables from the
engine's join optimizations for every referencing object map of that shape. No
official test case covers it; `RdfSetSemanticsIT` records it as a disabled
test.

### 11.2 The Generated RDF Term of a Term Map: Conformant

A constant map generates its term exactly. Column and template maps generate
no term for SQL null; IRI templates percent-encode the substituted values;
relative IRIs get the processor base; invalid IRIs and ill-typed literals raise
data errors; and literals follow the mappings of section 10. Every
column-valued blank-node map reads the natural lexical form of the value, so the
integer `42` and the string `"42"` are one blank node within a graph.

## Appendices: Informative

Appendices A, B and D are informative, and appendix C lists references.

## Tests

`mvn verify` runs the unit tests, the integration tests against PostgreSQL with
pgsparql, and the official W3C test suite (a check of the manifest and the 63
R2RML cases, all of which must pass). See
[`w3c-r2rml-test-suite.md`](w3c-r2rml-test-suite.md) for the suite. The tests
behind the conclusions above:

| Claim | Test |
|---|---|
| a database view backs a logical table | `LogicalTableIT` |
| regular identifiers fold, delimited ones keep their spelling | `SqlIdentifiersTest` |
| an unqualified name resolves through the search path; a catalog must name the current database | `LogicalTableIT`, `DatabaseIntrospectionIT` |
| `serial`, identity and domain columns map by their integer type | `DatabaseIntrospectionIT` |
| an R2RML view computes columns and joins with tables and views | `SqlQueryIT` |
| a view with duplicate or unnamed columns, or invalid SQL, is rejected | `SqlQueryIT` |
| an undefined `rr:sqlVersion` is rejected | `R2RMLParserTest` |
| row-dependent predicates and graphs, also on joins | `RowDependentTermMapIT` |
| a row-dependent `rr:defaultGraph` is the default graph | `RowDependentTermMapIT` |
| a row-dependent graph or predicate equal to a constant one generates each triple once | `RowDependentTermMapIT` |
| blank nodes are scoped to constant and row-dependent graphs | `RdfSetSemanticsIT`, `RowDependentTermMapIT` |
| duplicate rows, also on either side of a join, generate each triple once | `RdfSetSemanticsIT` |
| an empty named graph is not enumerated | `GraphMapIT` |
| invalid generated IRIs and ill-typed override literals raise a data error, and the mapping still loads | `DataErrorIT`, `ObjectLiteralIT` |
| overrides convert lexically and keep the lexical form | `ObjectLiteralIT`, `LiteralClassPickerTest` |
| `CHAR(n)`, `time`, `timetz`, `bytea` and `real` natural mappings | `ObjectLiteralIT` |
| lexical forms of dates and timestamps do not depend on `DateStyle` | `DatabaseIntrospectionIT` |
| constant literals keep their lexical form and value | `ObjectLiteralIT` |
| a column of a locale collation is mapped and ordered by code points | `ObjectLiteralIT`, `SqlQueryIT` |
| a join is not rejected for a namesake column of a locale collation | `RefObjectMapIT` |
| a valid, not only well-formed, language tag is required | `R2RMLParserTest` |
| template escapes are checked in the text and in column names | `R2RMLTemplateTest` |
| a mapping that does not fit the database is rejected when it is loaded | `SchemaErrorIT`, `SqlQueryIT` |
| unsupported constructs are rejected as unsupported | `DatabaseIntrospectionIT`, `RowDependentTermMapIT` |

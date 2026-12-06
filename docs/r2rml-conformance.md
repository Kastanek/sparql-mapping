# R2RML Conformance Audit

This document tracks the conformance of the R2RML processor in this repository
with the [W3C R2RML Recommendation](https://www.w3.org/TR/r2rml/). Each normative
section and subsection is audited independently. A parent section is conformant
only when all of its normative subsections are conformant.

Status symbols:

- ✅ **Conformant** — reviewed against the implementation and supported by
  adequate tests.
- ⚠️ **Partial** — some requirements are supported, but an issue or limitation
  remains.
- ❌ **Non-conformant** — a valid R2RML construct or required behavior is not
  supported.
- ℹ️ **Informative or not applicable** — no processor requirement to audit.

Sections 1–11, comprising the normative body of the Recommendation, have been
systematically audited. This revision audits the loader on the `next` branch of
`sparql-engine` (with `pgsparql` `next`). The earlier revision, against the
engine's `develop` branch, recorded thirteen engine-blocked issues; the `next`
branch provides the missing primitives — virtual tables, general term mappings
in the graph and predicate positions, distinct table access, blank-node
segments, typed literal classes that keep lexical forms — and every one of
those issues the engine could unblock is now resolved in the loader.

## Why the remaining issues remain

Each open issue carries one of these reasons.

- **Engine-blocked** — the fix needs a primitive `repos/sparql` does not
  provide. The engine is the supervisor's repository and is not modified by this
  work, so these are recorded rather than fixed. Each one names the missing
  primitive.
- **Deliberate deviation** — the loader could conform, but doing so would cost
  more than it gains. Each one states the trade.

## 1 Introduction — ℹ️ Informative or not applicable

The section establishes the purpose and conceptual processing model of R2RML but
contains no independently testable processor requirement. The loader and engine
fit the described virtual-access model.

### 1.1 Document Conventions — ℹ️ Informative or not applicable

The namespace bindings and presentation conventions used by the Recommendation
do not impose processor behavior.

## 2 R2RML Overview and Example — ℹ️ Informative

The entire section is explicitly informative. Its example mappings are useful
test inputs but do not determine conformance; `r2rml-mapping-example` serves
them, including the R2RML views of sections 2.4 and 2.7.

### 2.1 Example Input Database — ℹ️ Informative

### 2.2 Desired RDF Output — ℹ️ Informative

### 2.3 Example: Mapping a Simple Table — ℹ️ Informative

### 2.4 Example: Computing a Property with an R2RML View — ℹ️ Informative

### 2.5 Example: Linking Two Tables — ℹ️ Informative

### 2.6 Example: Many-to-Many Tables — ℹ️ Informative

### 2.7 Example: Translating Database Type Codes to IRIs — ℹ️ Informative

## 3 Conformance — ⚠️ Partial

The implementation is an R2RML processor that executes every construct of the
Recommendation except catalog-qualified table names (Section 5.1), and it
passes all 63 official W3C R2RML test cases. It provides virtual access to the
output dataset through the SPARQL engine.

## 4 R2RML Processors and Mapping Documents — ✅ Conformant

The loader provides virtual access to the output dataset, requires a JDBC data
source, validates that the processor base is an absolute IRI and applies the
required simple-concatenation rule to relative generated IRIs. Logical-table
metadata is read through the same table identity that the generated SQL uses,
and JDBC metadata patterns are escaped.

### 4.1 Mapping Graphs and the R2RML Vocabulary — ✅ Conformant

The parser reads the document into a Jena RDF graph and determines triples maps
and other mapping components from their R2RML properties rather than from
explicit `rdf:type` statements. Non-R2RML triples have no processing effect, and
IRI- or blank-node-identified resources can be referenced and reused as mapping
components. A triples map is recognised from any of its defining properties —
`rr:logicalTable`, `rr:subjectMap`, `rr:subject`, `rr:predicateObjectMap` — so a
structurally invalid triples map is reported rather than silently skipped.

### 4.2 RDF-based Turtle Syntax; Media Type — ✅ Conformant

The loader accepts UTF-8 Turtle through Jena's Turtle parser, as recommended.
The document base and the processor base are separate parameters of
`R2RMLLoader.load`, and a further overload accepts an already parsed Jena
`Model` alongside the processor base.

### 4.3 Data Errors — ✅ Conformant

An operation that accesses an invalid generated term aborts with an error. The
generated SQL raises it at query time, for the rows that generate the term:

- an IRI generated from a column or a template is checked by the extension's
  RFC 3987 parser (`sparql.iri_string`); an invalid one raises
  `R2RML data error: generated IRI is not valid: …`;
- a datatype-override literal of a datatype the processor recognises — the
  built-in XSD datatypes of the engine, plus `xsd:hexBinary` and `xsd:time` — is
  checked against the datatype's lexical space; an ill-typed one raises
  `R2RML data error: ill-typed literal of datatype <…>`.

A query that does not generate the invalid term is unaffected, as the model of
virtual access requires. A literal of a datatype the processor does not
recognise (a custom datatype, `xsd:gYear`) is not ill-typed by definition (RDF
1.1 Concepts, section 3.3), so it raises no error. `DataErrorIT`,
`ObjectLiteralIT` and the official cases `R2RMLTC0019b` and `R2RMLTC0020b`
cover these.

### 4.4 Default Mappings — ℹ️ Not applicable

The processor does not include a default mapping generator. Such a generator is
optional, so the Direct Graph and duplicate-row documentation requirements do
not apply.

## 5 Defining Logical Tables — ⚠️ Partial

Logical tables may be base tables, SQL views and R2RML views. Column references
are parsed as Core SQL identifiers and checked against JDBC metadata — of the
table, or of the prepared query of an R2RML view — before the engine
configuration is returned. PostgreSQL regular identifiers are folded to
lowercase while delimited identifiers preserve their spelling. Section 5 is
partial only because of the catalog-qualified table names of Section 5.1.

### 5.1 Base Tables and SQL Views (`rr:tableName`) — ⚠️ Partial

The parser enforces exactly one literal `rr:tableName`, supports regular and
delimited identifiers, and accepts both one-part and `schema.table` names. The
loader verifies that the referenced relation and its mapped columns exist, and
the same engine path can query tables and database views. An unqualified name
is resolved only in the connection's default schema, and that resolved,
schema-qualified identity is used for everything afterwards. `LogicalTableIT`
covers a database view, a one-part name resolved in the default schema, a name
present only outside it, and a mapping that must not take columns from another
schema.

**Open — catalog-qualified table names are rejected.** *Engine-blocked.* R2RML
permits `catalog.schema.table`, but the engine's `DatabaseTable` stores only a
schema and a table name, and its SQL rendering has nowhere to put a catalog.
PostgreSQL itself accepts a catalog qualifier only when it names the current
database, so the gap matters only for portability.

### 5.2 R2RML Views (`rr:sqlQuery`, `rr:sqlVersion`) — ✅ Conformant

An `rr:sqlQuery` becomes an engine virtual table whose definition is the query;
every generated statement that reads it declares it in a `WITH` clause. The
loader prepares the query, without executing it, to read the result columns and
their types; a query the database cannot prepare, a result with duplicate column
names (which R2RML forbids) and an unnamed computed column are rejected when the
mapping is loaded. A trailing semicolon is dropped, and a query may end in a line
comment. The query is prepared inside the subselect the engine reads it from, so
one that cannot stand there, such as a semicolon followed by a comment, is
rejected when the mapping is loaded too. Views of the same query text
are one logical table, so a referencing object map between them needs no join
condition. Character columns are re-collated to `"C"` in the view's projection
(see Section 10). Nothing is known about a view's keys, so the engine treats its
rows conservatively.

**Open — a join condition between views compares character columns by code
points.** *Known limitation.* The re-collated projection is also what a
`rr:joinCondition` compares, so a join key of a nondeterministic collation, such
as a case-insensitive ICU collation, no longer matches values its collation
deems equal: keys `'A'` and `'a'` join in SQL but not in the mapping. Base
tables are unaffected, as their join conditions compare the plain columns. A
view could expose each character column twice, in its own collation for joins
and in `"C"` for terms, at the cost of a wider virtual table for every view; no
official test case uses a nondeterministic collation.

`rr:sqlVersion` is repeatable and IRI-valued, and must be an identifier the
section refers to: `rr:SQL2008` or one of the list maintained by the RDB2RDF
working group (`rr:PostgreSQL`, `rr:MySQL`, `rr:Oracle`, …). An undefined
identifier is rejected, as the official case `R2RMLTC0003a` requires. `SqlQueryIT`
covers views, joins to and between views, the duplicate and unnamed column
checks, and code-point ordering; thirteen official cases use views.

## 6 Mapping Logical Tables to RDF with Triples Maps — ✅ Conformant

The parser enforces exactly one resource-valued `rr:logicalTable` and exactly one
subject map, accepting either `rr:subjectMap` or its `rr:subject` shortcut. It
accepts zero or more predicate-object maps and validates that columns referenced
by every subject, predicate, object, graph and join map exist in the
appropriate logical table.

### 6.1 Creating Resources with Subject Maps — ✅ Conformant

Subject maps are parsed as term maps and used as the shared subject of the
triples emitted for each logical-table row. The verbose `rr:subjectMap` form and
constant `rr:subject` shortcut are both supported.

### 6.2 Typing Resources (`rr:class`) — ✅ Conformant

The parser accepts any number of IRI-valued `rr:class` properties and rejects
non-IRI values. The translator emits an `rdf:type` triple for every generated
subject and every declared class, in the subject map's target graphs.

### 6.3 Creating Properties and Values with Predicate-Object Maps — ✅ Conformant

Predicate maps are general term maps: a constant (also the `rr:predicate`
shortcut), a column or a template generating IRIs; a predicate map stating
another term type is rejected as malformed. Term-valued object maps,
referencing object maps and their shortcut forms are supported, and multiple
predicate and object maps are combined as a full cross product. A row-dependent
predicate of a referencing object map is generated from the child row.
`RowDependentTermMapIT` covers template- and column-valued predicate maps,
also on a join.

## 7 Creating RDF Terms with Term Maps — ✅ Conformant

The parser enforces exactly one of `rr:constant`, `rr:column` and `rr:template`
on every term map, and the translator implements constant, column and template
term generation in all four positions.

### 7.1 Constant RDF Terms (`rr:constant`) — ✅ Conformant

The parser enforces exactly one constant value, requires an IRI for subject,
predicate and graph maps, permits an IRI or literal for object maps, and treats
the four constant shortcut properties like their verbose forms. An
`rr:termType` annotation on a constant map is correctly ignored. A constant
literal keeps exactly the term the mapping names: its datatype classifies it
into the engine class of its lexical form, so `"01"^^xsd:integer` is returned as
`"01"` and still compares and orders as the integer 1, and a datatype the engine
has no class for keeps its lexical form and IRI. (The earlier revision
canonicalized such constants as a deliberate deviation; the engine's base
literal classes, which store the lexical form alongside the value, remove the
trade.)

### 7.2 From a Column (`rr:column`) — ✅ Conformant

Column-valued term maps are supported in every position; the single
`rr:column` value is parsed as a column name and verified against the logical
table.

### 7.3 From a Template (`rr:template`) — ✅ Conformant

Template-valued term maps are supported in every position, with column
placeholders, escaped braces and backslashes, null propagation and IRI-safe
UTF-8 percent-encoding of substituted values. Referenced placeholders are
validated against the logical table.

### 7.4 IRIs, Literals, Blank Nodes (`rr:termType`) — ✅ Conformant

The parser validates the permitted term types for every position, implements
the object-map defaulting rules for columns, language tags and datatypes, and
derives constant-map term kinds directly from `rr:constant`. An IRI-valued
term map that generates an invalid IRI raises a data error (Section 4.3).

### 7.5 Language Tags (`rr:language`) — ✅ Conformant

The parser restricts `rr:language` to literal term maps, enforces its
cardinality and mutual exclusion with `rr:datatype`, and requires a *valid*
BCP 47 tag: well-formed (Jena's `LangTagX`) and with a primary language subtag
that can be registered. BCP 47 reserves the four-letter subtags and the
registry holds none of five to eight letters, so `"english"` — well-formed, but
the subject of the official case `R2RMLTC0015b` — is rejected; the `x-` and `i-`
prefixes remain valid. The engine stores tags in lowercase, which RDF 1.1 treats
as the same tag.

### 7.6 Typed Literals (`rr:datatype`) — ✅ Conformant

The parser permits at most one IRI-valued `rr:datatype` and restricts it to
literal term maps without a language tag. Any datatype IRI is accepted for
constant, column and template maps; Section 10.3 describes how the values are
generated.

### 7.7 Inverse Expressions (`rr:inverseExpression`) — ✅ Conformant

An inverse expression is an optional optimization hint that cannot change the
generated RDF dataset, so a processor stays conformant by ignoring it. The
loader validates it — a literal value, non-empty, and only on a column- or
template-valued term map, as R2RML requires — and then drops it.

## 8 Foreign Key Relationships among Logical Tables — ✅ Conformant

The parser enforces exactly one resource-valued `rr:parentTriplesMap`, accepts
one or more resource-valued `rr:joinCondition` properties, and enforces exactly
one literal `rr:child` and `rr:parent` per condition. The loader resolves the
parent triples map, validates child and parent columns against their respective
logical tables, and reuses the parent subject mapping as the generated object.
Single-column, composite, explicit self-joins and same-logical-table references
without a join condition work end to end, including SQL null semantics, and
either logical table may be an R2RML view. Join conditions compare the plain
columns, so they remain indexable.

Duplicate rows of either joined table expose each generated triple once, as
every table of the join mapping is read as distinct (Section 11.1);
`RdfSetSemanticsIT` covers a parent with duplicate rows. Child rows that reach
one object through different join keys are the exception recorded in
Section 11.1.

## 9 Assigning Triples to Named Graphs — ✅ Conformant

Graph maps are general term maps on subject maps and predicate-object maps, in
verbose and shortcut forms: constants, and columns or templates generating a
graph IRI per row. A mapping without graph maps targets the default graph;
subject and predicate-object graph sets are combined; `rr:defaultGraph` — also
when a row-dependent graph map generates it — selects the default graph;
duplicate graph declarations are collapsed; and class triples inherit only the
subject map's graphs. A graph map attached to an object map is rejected as
malformed R2RML. `RowDependentTermMapIT` and `GraphMapIT` cover these, and the
official case `R2RMLTC0008a` uses a template-valued graph map.

### 9.1 Scope of Blank Nodes — ⚠️ Partial

Blank nodes are scoped to the graph they are generated into. Every constant
target graph has a blank-node segment of its own in the engine's string
blank-node class, so one value generates the same blank node within a graph and
distinct blank nodes across graphs. In a row-dependent graph, the blank node's
value is prefixed by the generated graph IRI (which contains no space), which
gives the same scoping per generated graph. `RdfSetSemanticsIT` and
`RowDependentTermMapIT` cover both.

**Open — a referencing object map to blank-node subjects cannot target a
row-dependent graph.** *Engine-blocked.* The parent's blank node would carry the
graph IRI that the child row generates, but a join mapping takes each term from
one table: the object from the parent's. Supporting it needs terms computed from
the columns of several joined tables. The mapping is rejected as unsupported.

**Open — a blank node generated into a graph both constantly and row-dependently
is two nodes.** *Deliberate deviation.* When one triples map names a graph as a
constant and another generates the same graph IRI per row, the blank nodes
generated for one value in that graph come from two different representations
and are distinct. Unifying them would put the graph IRI into the value of every
blank node of every constant graph, which would cost every blank-node join a
longer key for a combination no mapping in the test corpus uses.

## 10 Datatype Conversions — ✅ Conformant

The PostgreSQL path implements the natural mappings, the datatype-override
mappings, and the natural lexical forms in string contexts.

### 10.1 Introduction — ℹ️ Informative

### 10.2 Natural Mapping of SQL Values — ✅ Conformant

Integer types map to `xsd:integer`, `numeric` to `xsd:decimal`, `real` and
`double precision` to `xsd:double` (a `real` widens through its shortest text
form, so `90.31` remains `9.031E1` rather than `9.030999755859375E1`), `boolean`
to `xsd:boolean`, `date` to `xsd:date`, `timestamp` and `timestamptz` to
`xsd:dateTime`, `time` and `timetz` to `xsd:time` (a `timetz` normalised to UTC
with a `Z` offset, as PostgreSQL allows offsets such as `+15` or `+01:02:03`
that `xsd:time` cannot represent), and `bytea` to
`xsd:hexBinary` in uppercase hexadecimal. Character types and every other type
map to string literals; a `CHAR(n)` value keeps its padding, which PostgreSQL
drops in any cast of a `bpchar`, by being re-padded to the declared length. The
engine has no `xsd:time` or `xsd:hexBinary` class, so those literals keep their
lexical form and datatype IRI exactly and are compared by term.

Character values are typed `xsd:string`, which R2RML 1.0 calls plain literals;
RDF 1.1 made simple literals and `xsd:string` literals the same terms, and the
official cases agree. `ObjectLiteralIT` covers the mappings, and the official
cases `R2RMLTC0016a`–`R2RMLTC0016e` and `R2RMLTC0018a` pass.

### 10.3 Datatype-override Mapping of SQL Values — ✅ Conformant

An override to the natural datatype keeps the natural mapping, and `xsd:string`
keeps the natural lexical form. An override to a datatype the SQL type stores
natively (`int2`/`xsd:short`, `int4`/`xsd:int`, `int8`/`xsd:long`,
`real`/`xsd:float`) uses the engine's native class. Every other override is a
lexical conversion: the literal is the natural lexical form with the requested
datatype, so `'01'` overridden to `xsd:integer` is `"01"^^xsd:integer`. For a
built-in datatype the literal is built in the engine's universal box, which
keeps its lexical form and its value; an ill-typed one raises a data error
(Section 4.3). A datatype without an engine class keeps the lexical form and
datatype IRI.

### 10.4 Non-String Columns in String Contexts — ⚠️ Partial

IRI maps, templates, language-tagged literals, `xsd:string` overrides and
blank-node column maps share one natural-lexical-form conversion: unzoned
timestamps get the `T` separator, zoned timestamps and times are normalised to
UTC with a `Z` offset, booleans are `true`/`false`, the special floating-point
values are `INF`, `-INF` and `NaN`, and binary values are uppercase hexadecimal.

**Open — floating-point exponents keep PostgreSQL's spelling in string
contexts.** *Deliberate deviation.* A `double precision` interpolated into a
string renders as `1e+20` where the canonical `xsd:double` form is `1.0E20`.
The subsection states the canonical form as a preference rather than a
requirement, and canonicalizing it would mean reimplementing XSD double
formatting in SQL. Literal values are unaffected: the engine prints a natural
`xsd:double` canonically.

### 10.5 Summary of XSD Lexical Forms — ℹ️ Informative

## 11 The Output Dataset — ⚠️ Partial

Only tables and columns referenced by the loaded mapping contribute triples, and
the loader adds no unrelated application data to the output dataset. A named
graph that receives no triples is not part of the dataset: the engine evaluates
graph patterns over the graphs the mappings generate, so a graph of an empty
table cannot be enumerated (`GraphMapIT`).

### 11.1 The Generated RDF Triples of a Triples Map — ⚠️ Partial

The translator implements the predicate-map/object-map cross product, emits
`rdf:type` triples for every subject class, combines subject-map and
predicate-object-map graph targets, and uses the parent subject map for
referencing object maps. SQL null filters abort triples whose subject,
predicate, object or graph term is empty.

The engine adds the quads of distinct mappings together, so the graph maps of a
position and the predicate maps of a predicate-object map are made disjoint: a
row-dependent graph or predicate map leaves out the rows whose IRI a constant
map, or an earlier row-dependent map, of the same position already generates.
A row whose graph column names the constant graph, or `rr:defaultGraph` next to
a constant `rr:defaultGraph`, therefore generates each triple once
(`RowDependentTermMapIT`).

**Open — distinct object maps, predicate-object maps or triples maps that
generate one triple repeat it.** *Deliberate deviation.* Each of them registers
a mapping of its own, so two object maps of one predicate that generate the same
object, or two triples maps that generate the same triple, expose it twice to a
query without `DISTINCT`. Making them disjoint would need a condition comparing
the terms of every pair of such maps — for literals, terms of different classes
and lexical forms — or reading their union as one distinct virtual table, which
hides the base tables, keys and indexes from the engine's optimisations. No
official test case covers it.

Every quad mapping is registered as distinct, so duplicate rows of a table or a
view, and duplicate rows on either side of a join, generate each triple once.
The engine leaves the deduplication out wherever a key of the table implies it,
so keyed base tables pay nothing. `RdfSetSemanticsIT` and the official cases
`R2RMLTC0005a`, `R2RMLTC0005b`, `R2RMLTC0012a`, `R2RMLTC0012b` and
`R2RMLTC0012e` cover it; the W3C harness rejects any duplicate quad.

**Open — a referencing object map can repeat a triple when child rows reach one
object through different join keys.** *Deliberate deviation.* The engine reads
each table of a join mapping as distinct, over the columns of its terms and its
join columns, but does not deduplicate the joined result. A child subject with
two join keys whose parent rows generate the same object therefore yields that
triple twice: enrolments `(1, 'A')` and `(1, 'B')` joined to courses `A` and `B`
of one department `CS` give `<student/1> ex:dept <dept/CS>` twice. The loader
could deduplicate by registering such a join as a virtual table with
`SELECT DISTINCT` over its term columns, but that hides the base tables, their
keys and indexes from the engine's join optimizations for every referencing
object map of that shape, and the case needs a join key that the generated
object does not identify. No official test case covers it;
`RdfSetSemanticsIT` records it as a disabled test.

### 11.2 The Generated RDF Term of a Term Map — ✅ Conformant

Constant maps return their declared terms exactly. Column and template maps
propagate SQL null to an empty term; IRI templates percent-encode substituted
values; relative IRI strings receive the processor base IRI; invalid generated
IRIs and ill-typed literals raise data errors; and literals follow the natural
or override mapping of Section 10. Every column-valued blank-node map goes
through one string-backed class over the value's natural lexical form, so
integer `42` and character `"42"` are one blank node within a graph.

## Appendices — ℹ️ Informative or not applicable

Appendices A, B and D are informative, and Appendix C contains references rather
than processor requirements.

## Verification status

`mvn verify` runs the unit tests (Surefire, no Docker), the focused
PostgreSQL-backed integration tests, and the official W3C harness (one manifest
integrity check plus 63 R2RML cases, all required to pass). The database-backed
tests share one `pgsparql` Testcontainer, built from the `next` branch of
`pgsparql` at a pinned commit. See `docs/w3c-r2rml-test-suite.md` for the
case-level results and commands. The cases supporting this audit's conclusions
are:

| Claim | Test |
|---|---|
| a database view backs a logical table | `LogicalTableIT` |
| regular identifiers fold while delimited identifiers preserve case | `SqlIdentifiersTest`, `R2RMLAcceptanceIT` |
| a one-part name resolves only in the default schema | `LogicalTableIT` |
| an R2RML view computes columns and joins with tables and views | `SqlQueryIT` |
| a view with duplicate or unnamed columns, or invalid SQL, is rejected | `SqlQueryIT` |
| an undefined `rr:sqlVersion` is rejected | `R2RMLParserTest` |
| row-dependent predicates and graphs, also on joins | `RowDependentTermMapIT` |
| a row-dependent `rr:defaultGraph` selects the default graph | `RowDependentTermMapIT` |
| a row-dependent graph or predicate equal to a constant one generates each triple once | `RowDependentTermMapIT` |
| blank nodes are scoped to constant and row-dependent graphs | `RdfSetSemanticsIT`, `RowDependentTermMapIT` |
| duplicate rows, including those on either side of a join, generate each triple once | `RdfSetSemanticsIT` |
| an empty named graph is not enumerated | `GraphMapIT` |
| invalid generated IRIs raise a data error | `DataErrorIT` |
| ill-typed override literals raise a data error | `ObjectLiteralIT` |
| overrides convert lexically and keep the lexical form | `ObjectLiteralIT`, `LiteralClassPickerTest` |
| `CHAR(n)`, `time`, `timetz` (in UTC), `bytea` and `real` natural mappings | `ObjectLiteralIT` |
| constant literals keep their lexical form and value | `ObjectLiteralIT` |
| a column of a locale collation is mapped and ordered by code points | `ObjectLiteralIT`, `SqlQueryIT` |
| a join is not rejected for a namesake column of a locale collation | `RefObjectMapIT` |
| a valid, not merely well-formed, language tag is required | `R2RMLParserTest` |
| unsupported constructs fail with the right exception type | `UnsupportedAndSchemaErrorIT`, `RowDependentTermMapIT` |

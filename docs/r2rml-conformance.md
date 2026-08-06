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
systematically audited. Every issue the audit raised has since been either
resolved or classified below with an explicit reason.

## Why the remaining issues remain

Each open issue carries one of these reasons.

- **Engine-blocked** — the fix needs a primitive `repos/sparql` does not
  provide. The engine is the supervisor's repository and is not modified by this
  work, so these are recorded rather than fixed. Each one names the missing
  primitive.
- **Deliberate deviation** — the loader could conform, but doing so would cost
  more than it gains: typically it would trade a SPARQL query capability the
  engine provides for a lexical detail that leaves the RDF term value-equal.
  Each one states the trade.

## 1 Introduction — ℹ️ Informative or not applicable

The section establishes the purpose and conceptual processing model of R2RML but
contains no independently testable processor requirement. The loader and engine
fit the described virtual-access model.

### 1.1 Document Conventions — ℹ️ Informative or not applicable

The namespace bindings and presentation conventions used by the Recommendation
do not impose processor behavior.

## 2 R2RML Overview and Example — ℹ️ Informative

The entire section is explicitly informative. Its example mappings are useful
test inputs but do not determine conformance.

### 2.1 Example Input Database — ℹ️ Informative

### 2.2 Desired RDF Output — ℹ️ Informative

### 2.3 Example: Mapping a Simple Table — ℹ️ Informative

### 2.4 Example: Computing a Property with an R2RML View — ℹ️ Informative

The example uses `rr:sqlQuery`, which is a known unsupported construct recorded
under Section 5.2.

### 2.5 Example: Linking Two Tables — ℹ️ Informative

### 2.6 Example: Many-to-Many Tables — ℹ️ Informative

### 2.7 Example: Translating Database Type Codes to IRIs — ℹ️ Informative

The example uses `rr:sqlQuery`, which is a known unsupported construct recorded
under Section 5.2.

## 3 Conformance — ❌ Non-conformant

The implementation is an R2RML processor, but it cannot claim full W3C processor
conformance while it rejects valid constructs such as `rr:sqlQuery` and dynamic
predicate and graph maps, and while an invalid generated IRI is returned instead
of raising a data error. It conforms to the base-table profile described
throughout this document, which is a project scope rather than a W3C conformance
class.

## 4 R2RML Processors and Mapping Documents — ❌ Non-conformant

The loader provides virtual access to the output dataset, requires a JDBC data
source, validates that the processor base is an absolute IRI and applies the
required simple-concatenation rule to relative generated IRIs. Logical-table
metadata is now read through the same table identity that the generated SQL
uses, and JDBC metadata patterns are escaped, so a mapping can no longer take a
column's SQL type from an unrelated relation. Section 4 is nevertheless
non-conformant because the data-error behavior in Section 4.3 is only partly
implemented.

### 4.1 Mapping Graphs and the R2RML Vocabulary — ✅ Conformant

The parser reads the document into a Jena RDF graph and determines triples maps
and other mapping components from their R2RML properties rather than from
explicit `rdf:type` statements. Non-R2RML triples have no processing effect, and
IRI- or blank-node-identified resources can be referenced and reused as mapping
components. A triples map is recognised from any of its defining properties —
`rr:logicalTable`, `rr:subjectMap`, `rr:subject`,
`rr:predicateObjectMap` — so a structurally invalid triples map is reported
rather than silently skipped. As required, an explicit
`rdf:type rr:TriplesMap` declaration has no processing effect.

### 4.2 RDF-based Turtle Syntax; Media Type — ✅ Conformant

The loader accepts UTF-8 Turtle through Jena's Turtle parser, as recommended.
The document base and the processor base are separate parameters of
`R2RMLLoader.load`: the five-argument overload takes both, the shorter overloads
use one value for both, and a further overload accepts an already parsed Jena
`Model` alongside the processor base for callers that parse elsewhere.

### 4.3 Data Errors — ❌ Non-conformant

The Recommendation requires an operation that inspects or returns an invalid
generated RDF term to abort and report an error. Datatype overrides now do this
for the recognised datatype lexical spaces, but generated IRIs are still
returned unchecked.

**Open — invalid generated IRIs are returned without validation.**
*Engine-blocked.* Column- and template-valued IRI maps can pass arbitrary
strings to the engine, and `Result.next()` constructs an `IriNode` without
checking IRI validity. An absolute IRI-valued column containing a space is
therefore returned as an invalid RDF term instead of aborting the query. The
engine exposes no way for a mapping to abort a result row, and validating every
generated IRI in SQL would need an RFC 3987 grammar check on the engine's
hottest path. Note that this is reachable only through `rr:column` with term
type `rr:IRI` and through the fixed text of a template: template substitutions
are already percent-encoded to be IRI-safe under Section 7.3.

**Addressed — ill-typed literals from datatype overrides.** A datatype override
is now built from the value's natural lexical form and validates the recognised
XSD lexical spaces before returning it. This includes exact boolean validation
(`true`, `false`, `1`, `0` only), the engine-native integer types, decimal and
floating-point forms, date/dateTime/time, and `hexBinary`. A value outside the
lexical or value space aborts the query with a propagated database error, which
is the operation-abort-and-report behavior this section requires. The mapping
keeps the validated lexical form for result serialization and a parsed native
value for SPARQL comparisons and arithmetic.

### 4.4 Default Mappings — ℹ️ Not applicable

The processor does not include a default mapping generator. Such a generator is
optional, so the Direct Graph and duplicate-row documentation requirements do
not apply.

## 5 Defining Logical Tables — ❌ Non-conformant

The translator can execute logical tables backed by database tables and views,
but it cannot execute query-backed R2RML views. Column references in supported
logical tables are parsed as Core SQL identifiers — including the non-spacing
marks, spacing combining marks, connector punctuation and formatting characters
the standard permits after the first character — and checked against JDBC
metadata before the engine configuration is returned. PostgreSQL regular
identifiers are folded to lowercase while delimited identifiers preserve their
spelling, so `BOOK` and `"BOOK"` no longer select the same relation.

### 5.1 Base Tables and SQL Views (`rr:tableName`) — ⚠️ Partial

The parser enforces exactly one literal `rr:tableName`, supports regular and
delimited identifiers, and accepts both one-part and `schema.table` names. The
loader verifies that the referenced relation and its mapped columns exist, and
the same engine path can query JDBC tables and database views.

An unqualified name is resolved only in the connection's default schema, as
R2RML specifies, and that resolved, schema-qualified identity is used for
everything afterwards: the loader's own column-type lookups, the engine's
`DatabaseSchema` nullability and key metadata, and the generated SQL. A
same-named table that exists only in another schema is therefore absent, not
adopted merely because it is the sole metadata match. `LogicalTableIT` covers a
database view, a one-part name resolved in the default schema, a name present
only outside it, and a mapping that must not take columns from another schema.

**Open — catalog-qualified table names are rejected.** *Engine-blocked.* R2RML
permits `catalog.schema.table`, but the engine's `Table` type stores only an
optional schema and a table name, and its SQL rendering has nowhere to put a
catalog. Supporting the three-part form requires catalog-aware table identity in
the engine.

### 5.2 R2RML Views (`rr:sqlQuery`, `rr:sqlVersion`) — ❌ Non-conformant

`rr:sqlVersion` is now represented faithfully: it is repeatable, every value must
be an IRI, and all of the identifiers are retained on the parsed
`LogicalTable.SqlQuery`.

**Open — all query-backed logical tables are rejected.** *Engine-blocked.* The
parser captures an `rr:sqlQuery`, but the translator can represent a row source
only as a physical `Table` identified by schema and name. Supporting R2RML views
requires a derived-query row-source primitive in the engine, with SQL aliasing
and result-column metadata including duplicate-column detection, plus
conservative handling of the optimizer rules that currently depend on catalogued
primary and foreign keys. The loader rejects such a mapping with an explicit
unsupported-construct error rather than dropping it.

## 6 Mapping Logical Tables to RDF with Triples Maps — ❌ Non-conformant

The parser enforces exactly one resource-valued `rr:logicalTable` and exactly one
subject map, accepting either `rr:subjectMap` or its `rr:subject` shortcut. It
accepts zero or more resource-valued predicate-object maps and validates that
columns referenced by every supported subject, object and join map exist in the
appropriate logical table. A triples map that omits its logical table is
reported as malformed R2RML instead of loading silently and contributing
nothing. Section 6 is nevertheless non-conformant because Section 6.3 cannot
execute non-constant predicate maps.

### 6.1 Creating Resources with Subject Maps — ✅ Conformant

Subject maps are parsed as term maps and used as the shared subject of the
triples emitted for each logical-table row. The verbose `rr:subjectMap` form and
constant `rr:subject` shortcut are both supported; detailed term-generation
behavior is audited separately in Section 7.

### 6.2 Typing Resources (`rr:class`) — ✅ Conformant

The parser accepts any number of IRI-valued `rr:class` properties and rejects
non-IRI values. The translator emits an `rdf:type` triple for every generated
subject and every declared class, including multiple classes and blank-node
subjects; integration tests also verify that these triples inherit the subject
map's target graphs.

### 6.3 Creating Properties and Values with Predicate-Object Maps — ❌ Non-conformant

Constant predicate maps, term-valued object maps, referencing object maps and
their shortcut forms are supported. Multiple predicate and object maps are
combined as a full cross product, with end-to-end coverage. A column- or
template-valued predicate map is now reported as an unsupported construct rather
than as malformed R2RML, which is the accurate report for valid R2RML this
processor cannot execute.

**Open — column- and template-valued predicate maps are rejected.**
*Engine-blocked.* A predicate map is a general term map and may generate its IRI
from `rr:column` or `rr:template`, but every `addQuadMapping` overload types the
predicate position as `ConstantIriMapping`. Supporting row-dependent predicates
requires the engine to accept a general `NodeMapping` there.

## 7 Creating RDF Terms with Term Maps — ❌ Non-conformant

For supported subject and object maps, the parser enforces exactly one of
`rr:constant`, `rr:column` and `rr:template`, and the translator implements
constant, column and template term generation. Term maps are still not supported
uniformly in all four positions, and the data-error requirement of Section 4.3
remains open for IRIs.

### 7.1 Constant RDF Terms (`rr:constant`) — ⚠️ Partial

The parser enforces exactly one constant value, requires an IRI for subject,
predicate and graph maps, permits an IRI or literal for object maps, and treats
the four constant shortcut properties like their verbose forms. An
`rr:termType` annotation on a constant map is correctly ignored. A constant
literal whose datatype the engine has no built-in class for — `"2000"^^xsd:gYear`
is the audit's original example — is now carried by a varchar-backed
`UserLiteralClass` and returned with its lexical form and datatype IRI intact.

**Open — constants using a built-in datatype are canonicalized.** *Deliberate
deviation.* For the datatypes the engine does have a class for, the loader parses
the lexical form into a Java value and the constant mapping serializes it back,
so `"01"^^xsd:integer` comes back as `"1"^^xsd:integer` — value-equal, but not
the exact term the mapping named. Routing these through `UserLiteralClass` too
would preserve the spelling but reduce them to equality-only terms, losing the
ordering and arithmetic SPARQL gets from the engine's native numeric and date
classes. The spelling is the smaller loss.

### 7.2 From a Column (`rr:column`) — ⚠️ Partial

Column-valued subject and object maps are supported, their single `rr:column`
value is parsed as a column name, and the loader verifies the referenced column
against the logical table.

**Open — column-valued predicate maps are rejected.** *Engine-blocked.* Same
constant-predicate limitation as Section 6.3.

**Open — column-valued graph maps are rejected.** *Engine-blocked.* Same
constant-graph limitation as Section 9.

### 7.3 From a Template (`rr:template`) — ⚠️ Partial

Template-valued subject and object maps support column placeholders, escaped
braces and backslashes, null propagation and IRI-safe UTF-8 percent-encoding of
substituted values. Referenced placeholders are validated against the logical
table.

**Open — template-valued predicate maps are rejected.** *Engine-blocked.* Same
constant-predicate limitation as Sections 6.3 and 7.2.

**Open — template-valued graph maps are rejected.** *Engine-blocked.* Same
constant-graph limitation as Sections 7.2 and 9.

### 7.4 IRIs, Literals, Blank Nodes (`rr:termType`) — ⚠️ Partial

The parser validates the permitted term types for subject and object positions,
implements the object-map defaulting rules for columns, language tags and
datatypes, and derives constant-map term kinds directly from `rr:constant`.
IRI, blank-node and literal generation are covered end to end for the supported
term-map positions.

**Open — invalid IRI-valued term maps do not cause data errors.**
*Engine-blocked.* Same missing runtime validation described in Section 4.3.

### 7.5 Language Tags (`rr:language`) — ✅ Conformant

The parser restricts `rr:language` to literal term maps, enforces its
cardinality and mutual exclusion with `rr:datatype`, validates the value as a
well-formed BCP 47 language tag through Jena's `LangTagX`, and the result path
emits language-tagged literals.

### 7.6 Typed Literals (`rr:datatype`) — ✅ Conformant

The parser permits at most one IRI-valued `rr:datatype` and restricts it to
literal term maps without a language tag. Any datatype IRI is now accepted: the
engine's built-in class is used where one exists, and every other IRI — the
Recommendation's `xsd:positiveInteger` example included — is served by a
varchar-backed `UserLiteralClass` over the value's natural lexical form, which
is exactly the term Section 10.3 prescribes. For built-in datatypes, an
additional lexical-backed class preserves that exact form in results while
exposing the parsed engine class for normal SPARQL semantics. Recognised XSD
lexical and value spaces are validated, including `xsd:time` and
`xsd:hexBinary`, and invalid values abort the operation.

### 7.7 Inverse Expressions (`rr:inverseExpression`) — ✅ Conformant

An inverse expression is an optional optimization hint that cannot change the
generated RDF dataset, so a processor stays conformant by ignoring it. The
loader validates it — a literal value, non-empty, and only on a column- or
template-valued term map, as R2RML requires — and then drops it. Exploiting the
hint would require term-map-local, safely parameterized SQL predicate templates
instead of the fixed inverse functions the engine attaches to IRI classes; that
is an optimization, not a conformance requirement.

## 8 Foreign Key Relationships among Logical Tables — ⚠️ Partial

The parser enforces exactly one resource-valued `rr:parentTriplesMap`, accepts
one or more resource-valued `rr:joinCondition` properties, and enforces exactly
one literal `rr:child` and `rr:parent` per condition. The loader resolves the
parent triples map, validates child and parent columns against their respective
logical tables, and reuses the parent subject mapping as the generated object.
Single-column, composite, explicit self-joins and same-logical-table references
without a join condition work end to end, including SQL null semantics. Join
columns are parsed with the full Core SQL identifier grammar.

**Open — non-1:1 joins can expose duplicate RDF triples.** *Engine-blocked.*
Section 8 explicitly does not restrict referencing object maps to 1:1 joins, but
the engine exposes the matching rows of a `JoinTableQuadMapping` without
collapsing equal subject-predicate-object results. A focused probe where two
matching parent rows generated the same parent subject returned five
basic-graph-pattern solutions for three distinct RDF triples. Eliminating them
requires a distinct step at the mapping boundary inside the engine's query
translator; see Section 11.1.

**Open — joins involving an R2RML view are unsupported.** *Engine-blocked.*
Either logical table may be query-backed, and Section 8 defines the join over
their effective SQL queries. The `rr:sqlQuery` limitation of Section 5.2
prevents all such referencing object maps.

## 9 Assigning Triples to Named Graphs — ❌ Non-conformant

Constant graph maps are supported on subject maps and predicate-object maps in
both verbose and shortcut forms. A mapping without graph maps targets the
default graph; subject and predicate-object graph sets are combined; the
special `rr:defaultGraph` IRI works alongside named graphs; duplicate graph
declarations are collapsed; and class triples inherit only the subject map's
graphs. A graph map attached to an object map is now rejected as malformed
R2RML — R2RML associates graph maps only with subject maps and predicate-object
maps — rather than mislabelled as an unsupported construct.

**Open — column- and template-valued graph maps are rejected.**
*Engine-blocked.* R2RML permits a graph map to select a graph IRI per row,
including the Section 9 job-title example, but every `addQuadMapping` overload
types the graph position as `ConstantIriMapping`. Supporting them requires a
general graph `NodeMapping` in the engine and runtime named-graph selection in
the SPARQL-to-SQL path; the loader rejects the mapping explicitly meanwhile.

### 9.1 Scope of Blank Nodes — ❌ Non-conformant

**Open — generated blank-node identity is shared across target graphs.**
*Engine-blocked.* The same blank-node mapping is reused for every constant
target graph, and its result identity contains the term-map value and engine
blank-node class but no graph identity. A focused query using `sameTerm`
therefore matched the subjects generated from one row into two different named
graphs, where R2RML requires distinct nodes. Scoping them needs the graph to
participate in blank-node identity inside the engine's blank-node classes.

## 10 Datatype Conversions — ⚠️ Partial

The PostgreSQL path implements natural mappings for integer, decimal,
floating-point, boolean, date and timestamp values, including the required
integer datatype unification, lowercase booleans and timestamp `T` separator.
Datatype overrides follow the specified lexical-preservation and data-error
behavior. The section remains partial because the natural-mapping table is
still incomplete.

### 10.1 Introduction — ℹ️ Informative

### 10.2 Natural Mapping of SQL Values — ❌ Non-conformant

**Open — character and fallback values are emitted as `xsd:string` typed
literals.** *Engine-blocked.* `LiteralClassPicker` maps character types and all
unrecognized SQL types to `BuiltinClasses.xsdString`, and `Result` constructs an
explicitly typed literal. The 2012 Recommendation instead requires an untagged
plain literal both for character strings and for the cast-to-string fallback.
The engine has no plain-literal term form distinct from `xsd:string`. RDF 1.1
later made simple literals equivalent to `xsd:string`, so the terms are equal
under current RDF semantics even though the spelling differs from R2RML 1.0.

**Open — the binary natural mapping is absent.** *Engine-blocked.* Neither the
loader nor the engine provides a native `xsd:hexBinary` literal class or
natural lexical transformation, so PostgreSQL `bytea` falls through to the
`xsd:string` path. An explicit `xsd:hexBinary` override is still validated
under Section 10.3.

**Open — SQL time values are unsupported.** *Engine-blocked.* R2RML maps SQL
`TIME` to `xsd:time`, but the engine has no native `xsd:time` literal class.
The loader therefore rejects PostgreSQL `time` and `timetz` columns instead of
exposing a wrong natural mapping. An explicit `xsd:time` override on a
string-valued term map remains supported and validated.

### 10.3 Datatype-override Mapping of SQL Values — ✅ Conformant

Overrides now behave as specified: the loader takes the SQL value's natural RDF
lexical form and applies the requested datatype IRI to it, instead of casting
the value to the datatype's preferred SQL type. A timestamp overridden to
`xsd:string` therefore keeps its `xsd:dateTime` lexical form with the `T`
separator, and any datatype IRI is accepted, using the engine's built-in class
where one exists and a `UserLiteralClass` otherwise. Conversions that do reach a
built-in SQL type retain both representations: the exact lexical form is used
for the result term, while a parsed native value preserves comparison,
ordering and arithmetic behavior. Exact lexical guards cover boolean, numeric,
date/time and hexadecimal forms; incompatible values abort and report a data
error instead of being coerced. Thus a timestamp overridden to `xsd:date`
raises rather than silently dropping its time, while `"01"` overridden to
`xsd:integer` is returned unchanged and still compares numerically as one.

### 10.4 Non-String Columns in String Contexts — ⚠️ Partial

The subsection's preference for canonical forms is explicitly not strict. IRI
maps, templates, language-tagged literals, `xsd:string` overrides and
blank-node column maps all share one natural-lexical-form conversion, which now
covers the types whose PostgreSQL rendering differs from the XSD lexical form:
unzoned timestamps (`T` separator), zoned timestamps (normalised to UTC with a
`Z` offset instead of PostgreSQL's `+02`), booleans (`true`/`false` instead of
`t`/`f`) and the special floating-point values (`INF`, `-INF`, `NaN`).

**Open — floating-point exponents keep PostgreSQL's spelling.** *Deliberate
deviation.* A `float8` renders as `1e+20` where the canonical `xsd:double`
lexical form is `1.0E20`. This subsection states the canonical form as a
preference rather than a requirement, and a full canonicalization would mean
reimplementing XSD double formatting in SQL.

### 10.5 Summary of XSD Lexical Forms — ℹ️ Informative

## 11 The Output Dataset — ❌ Non-conformant

For the supported base-table subset, only tables and columns referenced by the
loaded mapping contribute triples, and the loader does not add unrelated
application data to the R2RML output dataset. The dataset is nevertheless not
conformant because its graph registry can expose graphs that contain no
generated triples, and the two generation algorithms below are incomplete.

**Open — constant named graphs are registered before any triple is generated.**
*Engine-blocked.* Loading a quad mapping immediately adds its constant graph IRI
to the engine's graph registry, so the graph can be enumerated even when the
logical table is empty or every candidate triple is suppressed by a null term.
R2RML cannot generate an empty named graph. Deriving graph availability from
generated triples means making the engine's graph enumeration query the mappings
rather than read a registry populated at load time.

### 11.1 The Generated RDF Triples of a Triples Map — ❌ Non-conformant

Within its supported subset, the translator implements the required
predicate-map/object-map cross product, emits `rdf:type` triples for every
subject class, combines subject-map and predicate-object-map graph targets, and
uses the parent subject map for referencing object maps. SQL null filters also
abort triples whose supported subject, predicate or object term is empty.

**Open — equal generated triples retain SQL bag multiplicity.**
*Engine-blocked.* The query translator combines applicable mapping branches with
`UNION ALL` and applies no final RDF-term-level distinct operation, so duplicate
source rows, overlapping triples maps and non-1:1 joins expose repeated
basic-graph-pattern solutions for one RDF triple. The focused join probe in
Section 8 demonstrates it.

**Open — query-backed row generation is unavailable.** *Engine-blocked.* Same
`rr:sqlQuery` limitation as Section 5.2.

**Open — row-dependent predicates are omitted from the cross product.**
*Engine-blocked.* Same constant-predicate limitation as Section 6.3.

**Open — row-dependent target graphs cannot be generated.** *Engine-blocked.*
Same constant-graph limitation as Section 9.

**Open — blank nodes are not scoped independently to each target graph.**
*Engine-blocked.* Same limitation as Section 9.1.

### 11.2 The Generated RDF Term of a Term Map — ❌ Non-conformant

Supported constant IRI and language-tagged literal maps return their declared
terms. Supported column and template maps propagate SQL null to an empty term;
IRI templates percent-encode substituted values; relative IRI strings receive
the processor base IRI; and literals use the natural or requested datatype path.

Blank-node generation now follows the algorithm's identity rule: every
column-valued blank-node map goes through one string-backed class over the
value's natural lexical form. Previously integer columns were routed to an
`int4`-backed class, which made integer `42` and character `"42"` distinct nodes
despite equal lexical forms, did not fit a `bigint` value at all, and left every
other non-character type uncast and failing at query time.

**Open — invalid generated IRIs do not cause a data error.** *Engine-blocked.*
Same as Section 4.3.

**Open — constant typed literals with a built-in datatype are canonicalized.**
*Deliberate deviation.* Same as Section 7.1.

**Open — natural literal generation inherits the incomplete Section 10.2
mapping.** *Engine-blocked.* Character and fallback values are represented as
explicitly `xsd:string`-typed terms rather than plain literals, binary values do
not produce `xsd:hexBinary`, and SQL time values cannot produce `xsd:time`.

## Appendices — ℹ️ Informative or not applicable

Appendices A, B and D are informative, and Appendix C contains references rather
than processor requirements.

## Verification status

`mvn verify` runs 116 unit tests (Surefire, no Docker), 92 focused
PostgreSQL-backed integration tests, and the official W3C harness (one manifest
integrity check plus 63 R2RML cases, of which 24 known gaps are skipped in
regular mode). The database-backed tests share one pgsparql Testcontainer. The
cases supporting this audit's conclusions are:

| Claim | Test |
|---|---|
| a database view backs a logical table | `LogicalTableIT` |
| regular identifiers fold while delimited identifiers preserve case | `SqlIdentifiersTest`, `R2RMLAcceptanceIT` |
| a one-part name resolves only in the default schema | `LogicalTableIT` |
| `_` in a table name is not a metadata wildcard | `LogicalTableIT` |
| an `xsd:string` override keeps the natural lexical form | `ObjectLiteralIT` |
| an `xsd:integer` override on a fractional value raises a data error | `ObjectLiteralIT` |
| a built-in override preserves lexical spelling and native SPARQL semantics | `ObjectLiteralIT` |
| invalid `xsd:boolean`, `xsd:date` and `xsd:hexBinary` overrides abort | `ObjectLiteralIT` |
| a datatype outside the engine's built-in set is generated | `ObjectLiteralIT` |
| a constant literal keeps such a datatype unchanged | `UnsupportedAndSchemaErrorIT` |
| explicit `rdf:type rr:TriplesMap` has no processing effect | `R2RMLParserTest` |
| an object-map graph map is reported as malformed | `R2RMLParserTest` |
| unsupported constructs fail with the right exception type | `UnsupportedAndSchemaErrorIT` |

The project also runs all 63 R2RML cases from the official W3C RDB2RDF test
corpus through a manifest-driven PostgreSQL harness. As of 2026-08-06, 39 cases
pass their official expectation and 24 are classified as known unsupported:
13 require `rr:sqlQuery`, five expose duplicate RDF triples, one requires a
template-valued graph map, three require natural lexical forms the PostgreSQL
path does not preserve, and two require invalid generated IRIs to raise a data
error. Regular `mvn verify` reports those 24 as skipped and enforces the other
39; strict mode executes all 63 as ordinary tests. See
`docs/w3c-r2rml-test-suite.md` for the case-level matrix and commands.

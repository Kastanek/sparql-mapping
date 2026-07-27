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
- ⬜ **Not yet audited** — no conformance conclusion has been made.
- ℹ️ **Informative or not applicable** — no processor requirement to audit.

Sections 1–11, comprising the normative body of the Recommendation, have now
been systematically audited.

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
conformance while it rejects valid constructs such as `rr:sqlQuery`, dynamic
graph maps and `rr:inverseExpression`. It conforms to the narrower Phase 1
base-table profile, which is a project scope rather than a W3C conformance class.

## 4 R2RML Processors and Mapping Documents — ❌ Non-conformant

The loader provides virtual access to the output dataset, requires a JDBC data
source, validates that the processor base is an absolute IRI and applies the
required simple-concatenation rule to relative generated IRIs. Section 4 is
nevertheless non-conformant because the mandatory data-error behavior in Section
4.3 is not implemented.

**Issue — unqualified-table metadata does not follow the connection's default
schema.** SQL generated for an unqualified `rr:tableName` correctly leaves the
name unqualified, but `ColumnTypeResolver` passes a null schema pattern to
`DatabaseMetaData.getColumns`, which searches every schema rather than the
connection's default schema. It can therefore merge or select column types from
a same-named table in another schema, while `DatabaseSchema` also keeps
nullability and key metadata only under schema-qualified table identities. The
loader should first resolve the table through the connection's default schema
and use that resolved identity consistently for metadata and SQL generation.

### 4.1 Mapping Graphs and the R2RML Vocabulary — ✅ Conformant

The parser reads the document into a Jena RDF graph and determines triples maps
and other mapping components from their R2RML properties rather than from
explicit `rdf:type` statements. Non-R2RML triples and explicit R2RML class
declarations have no processing effect, and IRI- or blank-node-identified
resources can be referenced and reused as mapping components.

### 4.2 RDF-based Turtle Syntax; Media Type — ⚠️ Partial

The loader accepts UTF-8 Turtle through Jena's Turtle parser, as recommended.

**Issue — the Turtle document base and processor base are conflated.** The
four-argument `load` method passes the same `baseIri` both to Jena for resolving
relative IRIs in the mapping document and to term generation for resolving
relative IRIs produced from database values. These bases have different roles
and can legitimately differ, so an `InputStream` mapping without its own
`@base` cannot preserve its document base while selecting a different processor
base. The API should expose separate document and processor bases, or accept an
already parsed RDF model alongside the processor base.

### 4.3 Data Errors — ❌ Non-conformant

The Recommendation requires an operation that inspects or returns an invalid
generated RDF term to abort and report an error. The current result path does
not provide this behavior.

**Issue — invalid generated IRIs are returned without validation.** Column- and
template-valued IRI maps can pass arbitrary strings to the engine, and
`Result.next()` constructs an `IriNode` directly without checking IRI validity.
For example, an absolute IRI-valued column containing a space can be returned as
an invalid RDF term instead of aborting the query and reporting a data error.

**Issue — datatype overrides can return ill-typed literals.** The loader relies
mainly on SQL casts and the result tag associated with the requested datatype,
but this does not validate every XSD value space. In particular, a PostgreSQL
`numeric` value such as `39.99` overridden with `rr:datatype xsd:integer` is
left as `decimal` SQL data and is serialized with the `xsd:integer` datatype,
producing an ill-typed literal instead of aborting and reporting a data error.

### 4.4 Default Mappings — ℹ️ Not applicable

The processor does not include a default mapping generator. Such a generator is
optional, so the Direct Graph and duplicate-row documentation requirements do
not apply.

## 5 Defining Logical Tables — ❌ Non-conformant

The translator can execute logical tables backed by database tables and views,
but it cannot execute query-backed R2RML views. Column references in supported
logical tables are parsed as unqualified identifiers and checked against JDBC
metadata before the engine configuration is returned.

**Issue — the Core SQL identifier grammar is narrowed.** `SqlIdentifiers`
allows only letters, digits and underscores in a regular identifier, while Core
SQL also permits non-spacing marks, spacing combining marks, connector
punctuation and formatting characters after the first character. Valid mappings
using those characters in table or column names are therefore rejected before
they reach the database.

### 5.1 Base Tables and SQL Views (`rr:tableName`) — ⚠️ Partial

The parser enforces exactly one literal `rr:tableName`, supports regular and
delimited identifiers, and accepts both one-part and `schema.table` names. The
loader verifies that the referenced relation and its mapped columns exist, and
the same engine path can query JDBC tables and database views.

**Issue — catalog-qualified table names are rejected.** R2RML permits
`catalog.schema.table`, but the engine's `Table` type stores only an optional
schema and a table name. Supporting the three-part form requires catalog-aware
table identity and rendering, or at minimum validation and normalization when
the named catalog is the current PostgreSQL database.

**Issue — unqualified names are not resolved consistently.** Generated SQL
correctly leaves a one-part table name to the connection's default schema, but
loader and engine metadata are not keyed through that same resolution. As
described in Section 4, a same-named table in another schema can supply the
wrong type metadata, while nullability and key metadata can be lost entirely.

**Verification gap — database views and default-schema names are not covered
end to end.** The current integration mappings use schema-qualified base tables;
none maps a database view or exercises a one-part `rr:tableName` against the
connection's configured default schema.

### 5.2 R2RML Views (`rr:sqlQuery`, `rr:sqlVersion`) — ❌ Non-conformant

**Issue — all query-backed logical tables are rejected.** The parser captures an
`rr:sqlQuery`, but the translator can represent a row source only as a physical
`Table` identified by schema and name. Supporting R2RML views requires a
derived-query row-source primitive with SQL aliasing and result-column metadata,
including duplicate-column detection, plus conservative handling of optimizer
rules that currently depend on catalogued primary and foreign keys.

**Issue — `rr:sqlVersion` is not represented faithfully.** R2RML permits one or
more SQL version identifiers and requires every value to be an IRI, but the
parser also accepts a literal value and the `LogicalTable.SqlQuery` record keeps
only one arbitrary identifier. This is currently masked by the unconditional
`rr:sqlQuery` rejection; query support should instead retain all identifiers as
IRIs, even if the processor ultimately treats them only as declarations.

## 6 Mapping Logical Tables to RDF with Triples Maps — ❌ Non-conformant

The parser enforces exactly one resource-valued `rr:logicalTable` and exactly one
subject map, accepting either `rr:subjectMap` or its `rr:subject` shortcut. It
accepts zero or more resource-valued predicate-object maps and validates that
columns referenced by every supported subject, object and join map exist in the
appropriate logical table. Section 6 is nevertheless non-conformant because
Section 6.3 rejects valid non-constant predicate maps.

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
combined as a full cross product, with end-to-end coverage.

**Issue — column- and template-valued predicate maps are rejected.** A predicate
map is a general term map and may generate its IRI using `rr:column` or
`rr:template`, but `parsePredicates` accepts only `rr:predicate` or
`rr:predicateMap [ rr:constant ... ]`. The parsed model consequently stores
predicate IRIs as constant strings and the translator always constructs a
`ConstantIriMapping`. Supporting valid dynamic predicates requires representing
predicate term maps explicitly and carrying a parameterized IRI mapping through
the configuration APIs.

## 7 Creating RDF Terms with Term Maps — ❌ Non-conformant

For supported subject and object maps, the parser enforces exactly one of
`rr:constant`, `rr:column` and `rr:template`, and the translator implements
constant, column and template term generation. Term maps are not supported
uniformly in all four positions, however, and the language, datatype and
data-error requirements have additional gaps described below.

### 7.1 Constant RDF Terms (`rr:constant`) — ⚠️ Partial

The parser enforces exactly one constant value, requires an IRI for subject,
predicate and graph maps, permits an IRI or literal for object maps, and treats
the four constant shortcut properties like their verbose forms. An
`rr:termType` annotation on a constant map is correctly ignored.

**Issue — constant object literals are restricted to engine-known datatypes.**
A constant-valued term map already contains the complete RDF term and must
reproduce it unchanged, but the translator tries to map its datatype to an
engine literal class. It consequently rejects valid RDF literals such as
`"2000"^^xsd:gYear` instead of exposing the constant term.

### 7.2 From a Column (`rr:column`) — ⚠️ Partial

Column-valued subject and object maps are supported, their single
`rr:column` value is parsed as a column name, and the loader verifies the
referenced column against the logical table.

**Issue — column-valued predicate maps are rejected.** `parsePredicates`
accepts only constant predicate IRIs, although a predicate map may use
`rr:column` with the required `rr:IRI` term type. The model and engine mapping
path would need to represent a row-dependent predicate rather than a constant
string.

**Issue — column-valued graph maps are rejected.** Graph parsing accepts only
constant IRIs, although a graph map may use `rr:column` to generate an IRI for
each row. This requires the general graph `NodeMapping` support described in
Section 9.

### 7.3 From a Template (`rr:template`) — ⚠️ Partial

Template-valued subject and object maps support column placeholders, escaped
braces and backslashes, null propagation and IRI-safe UTF-8 percent-encoding of
substituted values. Referenced placeholders are validated against the logical
table.

**Issue — template-valued predicate maps are rejected.** A predicate map may
legally use `rr:template`, but the predicate parser and translator support only
constant predicate IRIs. This is the same row-dependent predicate limitation
recorded in Sections 6.3 and 7.2.

**Issue — template-valued graph maps are rejected.** A graph map may legally
use `rr:template`, but graph parsing and the engine quad mapping accept only a
constant graph IRI. This is the same dynamic-graph limitation recorded in
Sections 7.2 and 9.

### 7.4 IRIs, Literals, Blank Nodes (`rr:termType`) — ⚠️ Partial

The parser validates the permitted term types for subject and object positions,
implements the object-map defaulting rules for columns, language tags and
datatypes, and derives constant-map term kinds directly from `rr:constant`.
IRI, blank-node and literal generation are covered end to end for the supported
term-map positions.

**Issue — invalid IRI-valued term maps do not cause data errors.** A column- or
template-valued map with term type `rr:IRI` can return an invalid generated IRI
instead of aborting and reporting an error. This is the same missing runtime
validation described in Section 4.3.

### 7.5 Language Tags (`rr:language`) — ⚠️ Partial

The parser restricts `rr:language` to literal term maps, enforces its
cardinality and mutual exclusion with `rr:datatype`, and the result path emits
language-tagged literals.

**Issue — `rr:language` values are not validated as language tags.** Any literal
string is accepted and passed to `LangStringConstantTagClass`, which merely
lowercases it. A malformed value therefore reaches generated results instead of
being rejected as an invalid mapping.

### 7.6 Typed Literals (`rr:datatype`) — ⚠️ Partial

The parser permits at most one IRI-valued `rr:datatype`, restricts it to literal
term maps without a language tag, and uses the column's SQL datatype or
`varchar` for a template's implicit SQL datatype. Natural and explicit
generation works for the engine's supported datatype classes.

**Issue — valid specified datatype IRIs are rejected outside a fixed
allowlist.** `LiteralClassPicker` accepts only a small set of built-in XSD
datatypes. It rejects even the Recommendation's `xsd:positiveInteger` example,
although an R2RML datatype override may use any datatype IRI and should produce
the correspondingly typed literal.

**Issue — datatype overrides are not checked for ill-typed results.** For
validatable datatypes, a lexical value outside the datatype's lexical space
must cause a data error. As described in Section 4.3, the current SQL-cast and
result-tag path can instead expose an ill-typed literal.

### 7.7 Inverse Expressions (`rr:inverseExpression`) — ❌ Non-conformant

**Issue — every inverse expression is rejected.** An inverse expression is an
optional optimization hint on a column- or template-valued term map and does
not change the generated RDF dataset. The loader could therefore validate and
ignore a valid expression while preserving correct results. Exploiting the hint
would require term-map-local, safely parameterized SQL predicate templates
instead of the fixed inverse functions currently attached to engine IRI
classes.

## 8 Foreign Key Relationships among Logical Tables — ⚠️ Partial

The parser enforces exactly one resource-valued `rr:parentTriplesMap`, accepts
one or more resource-valued `rr:joinCondition` properties, and enforces exactly
one literal `rr:child` and `rr:parent` per condition. The loader resolves the
parent triples map, validates child and parent columns against their respective
logical tables, and reuses the parent subject mapping as the generated object.
Single-column, composite, explicit self-joins and same-logical-table references
without a join condition work end to end, including SQL null semantics.

**Issue — non-1:1 joins can expose duplicate RDF triples.** Section 8 explicitly
does not restrict referencing object maps to 1:1 joins, but the engine exposes
the matching rows of a `JoinTableQuadMapping` without collapsing equal
subject-predicate-object results. A focused probe where two matching parent
rows generated the same parent subject returned five basic-graph-pattern
solutions for three distinct RDF triples. The mapping boundary must eliminate
duplicate generated triples, or prove their uniqueness, before exposing the
virtual graph.

**Issue — joins involving an R2RML view are unsupported.** Either the child or
parent logical table may be query-backed, and Section 8 defines the join over
their effective SQL queries. The unconditional `rr:sqlQuery` rejection from
Section 5.2 prevents all such valid referencing object maps, including
same-query references without an explicit join condition.

**Issue — join columns inherit the narrowed SQL identifier grammar.** Both
`rr:child` and `rr:parent` are parsed through `SqlIdentifiers`, so valid Core
SQL identifiers containing combining marks, connector punctuation or formatting
characters are rejected as described in Section 5.

## 9 Assigning Triples to Named Graphs — ❌ Non-conformant

Constant graph maps are supported on subject maps and predicate-object maps in
both verbose and shortcut forms. A mapping without graph maps targets the
default graph; subject and predicate-object graph sets are combined; the
special `rr:defaultGraph` IRI works alongside named graphs; duplicate graph
declarations are collapsed; and class triples inherit only the subject map's
graphs.

**Issue — column-valued graph maps are rejected.** R2RML permits a graph map
such as `rr:graphMap [ rr:column ... ]` to select a graph IRI separately for
each logical-table row, but the parser's global unsupported-feature scan
rejects the mapping. The parsed model and engine quad mappings represent graphs
only as constant strings and `ConstantIriMapping` instances.

**Issue — template-valued graph maps are rejected.** R2RML likewise permits
row-dependent graph IRIs generated with `rr:template`, including the Section 9
job-title example. Supporting them requires a general graph `NodeMapping`,
IRI-safe template evaluation and runtime named-graph selection in the
SPARQL-to-SQL path.

### 9.1 Scope of Blank Nodes — ❌ Non-conformant

**Issue — generated blank-node identity is shared across target graphs.** The
same blank-node subject or object mapping is reused for every constant target
graph, and its result identity contains the term-map value and engine blank-node
class but no graph identity. A focused query using `sameTerm` therefore matched
the subjects generated from one row into two different named graphs. R2RML
requires these to be distinct nodes while preserving shared identity for
occurrences within the same graph.

## 10 Datatype Conversions — ⚠️ Partial

The PostgreSQL path implements natural mappings for integer, decimal,
floating-point, boolean, date and timestamp values, including the required
integer datatype unification, lowercase booleans and timestamp `T` separator.
The section remains partial because the natural-mapping table is incomplete and
datatype overrides do not implement the specified lexical-preservation and
validation behavior.

### 10.1 Introduction — ℹ️ Informative

### 10.2 Natural Mapping of SQL Values — ❌ Non-conformant

**Issue — character and fallback values are emitted as `xsd:string` typed
literals.** `LiteralClassPicker` maps character types and all unrecognized SQL
types to `BuiltinClasses.xsdString`, and `Result` constructs an explicitly typed
literal. The 2012 Recommendation instead requires an untagged plain literal both
for character strings and for the cast-to-string fallback. RDF 1.1 later made
simple literals equivalent to `xsd:string`, but this is still not the RDF-term
form stated by R2RML 1.0.

**Issue — the binary natural mapping is absent.** Neither the loader nor the
engine provides an `xsd:hexBinary` literal class or lexical transformation.
PostgreSQL binary data such as `bytea` consequently falls through to the
`xsd:string` path, so the required Core SQL binary-family mapping cannot be
represented.

**Issue — SQL time values are unsupported.** R2RML maps SQL `TIME` values to
`xsd:time`, but the engine has no `xsd:time` literal class. The loader explicitly
rejects PostgreSQL `time` and `timetz` columns instead of exposing their natural
RDF values; support requires correct lexical conversion, comparison and result
decoding.

### 10.3 Datatype-override Mapping of SQL Values — ❌ Non-conformant

**Issue — datatype overrides convert the SQL value instead of preserving its
natural RDF lexical form.** After selecting the requested engine datatype,
`adaptColumn` normally casts the source column to that datatype's preferred SQL
type. For example, a timestamp overridden to `xsd:string` becomes a PostgreSQL
`varchar` containing a space, whereas R2RML requires the timestamp's natural
`xsd:dateTime` lexical form with `T` and only then applies the specified datatype
IRI. Other casts can likewise coerce the value rather than merely relabel its
natural lexical form.

**Issue — valid datatype IRIs outside a fixed allowlist are rejected.**
`LiteralClassPicker` accepts only the engine's small set of built-in XSD
classes. R2RML permits any datatype IRI and requires lexical validation only for
the validatable datatype set, so custom datatypes and valid XSD datatypes such
as `xsd:positiveInteger`, `xsd:time` and `xsd:hexBinary` cannot be used as
overrides. This is the datatype-class limitation also recorded in Section 7.6.

**Issue — ill-typed override literals do not raise a data error.** No lexical
space validation runs after the requested datatype is applied. A `numeric`
value such as `39.99` overridden to `xsd:integer` is retained as decimal SQL
data and serialized as `"39.99"^^xsd:integer`, rather than aborting and
reporting the data error required here and in Section 4.3.

### 10.4 Non-String Columns in String Contexts — ⚠️ Partial

The subsection's preference for canonical forms is explicitly not strict, and
the mapping-author portability advice does not itself require the processor to
reject such mappings. The implementation does route IRI-valued columns,
templates and language-tagged columns through a shared string conversion, but
that conversion is incomplete.

**Issue — non-string blank-node column maps bypass lexical conversion.** For
every non-integer `rr:column` blank-node map, the translator selects a
varchar-backed blank-node class but passes the original database column
unchanged. A timestamp, decimal or boolean column therefore does not go through
the natural lexical conversion used by templates and IRI maps and can instead
produce a SQL type mismatch or an identity based on the wrong representation.

**Issue — the shared natural-lexical converter only handles unzoned
timestamps.** `naturalLexicalSql` special-cases PostgreSQL `timestamp` by
replacing its space with `T`; every other non-string type is merely cast to
`varchar`. Supported vendor values such as `timestamptz`, as well as binary and
special floating-point forms, can consequently retain PostgreSQL spellings that
are not the appropriate natural RDF lexical forms when used in IRIs, templates
or language-tagged literals.

### 10.5 Summary of XSD Lexical Forms — ℹ️ Informative

## 11 The Output Dataset — ❌ Non-conformant

For the supported base-table subset, only tables and columns referenced by the
loaded mapping contribute triples, and the loader does not add unrelated
application data to the R2RML output dataset. The dataset is nevertheless not
conformant because its graph registry can expose graphs that contain no
generated triples, and the two generation algorithms below are incomplete.

**Issue — constant named graphs are registered before any triple is
generated.** Loading a quad mapping immediately adds its constant graph IRI to
the engine's graph registry. The graph can therefore be enumerated even when
the logical table is empty or every candidate triple is suppressed by a null
term. R2RML cannot generate an empty named graph; graph availability must be
derived from generated triples rather than only from mapping declarations.

### 11.1 The Generated RDF Triples of a Triples Map — ❌ Non-conformant

Within its supported subset, the translator implements the required
predicate-map/object-map cross product, emits `rdf:type` triples for every
subject class, combines subject-map and predicate-object-map graph targets, and
uses the parent subject map for referencing object maps. SQL null filters also
abort triples whose supported subject, predicate or object term is empty.

**Issue — equal generated triples retain SQL bag multiplicity.** The query
translator combines applicable mapping branches with `UNION ALL` and does not
apply a final RDF-term-level distinct operation. Duplicate source rows,
overlapping triples maps and non-1:1 joins can consequently expose repeated
basic-graph-pattern solutions for one RDF triple, although inserting the same
triple repeatedly into an RDF graph must have the same effect as inserting it
once. The focused join probe described in Section 8 demonstrates this defect.

**Issue — query-backed row generation is unavailable.** The algorithm is
defined over each triples map's effective SQL query, but the loader rejects
every `rr:sqlQuery`. Valid R2RML views therefore cannot contribute their rows,
class triples, predicate-object triples or referencing-object-map results to the
output dataset.

**Issue — row-dependent predicates are omitted from the cross product.** The
parser accepts only constant predicate maps, so a valid predicate generated
from an `rr:column` or `rr:template` never participates in the required
predicate-map/object-map combinations.

**Issue — row-dependent target graphs cannot be generated.** The loader
represents graph maps only as constant IRIs and rejects column- and
template-valued graph maps. It therefore cannot compute the required per-row
union of subject-map and predicate-object-map target graphs.

**Issue — blank nodes are not scoped independently to each target graph.** As
demonstrated in Section 9.1, one generated blank-node identity is reused when a
triple is placed into multiple named graphs. The per-target-graph executions of
the generation algorithm must instead produce graph-local blank nodes.

### 11.2 The Generated RDF Term of a Term Map — ❌ Non-conformant

Supported constant IRI and language-tagged literal maps return their declared
terms. Supported column and template maps propagate SQL null to an empty term;
IRI templates percent-encode substituted values; relative IRI strings receive
the mapping base IRI; and common literal types use the natural or requested
datatype path. The following defects prevent the algorithm from covering all
valid term maps and values.

**Issue — invalid generated IRIs do not cause a data error.** Column and
template IRI values are classified as absolute with a scheme-shaped regular
expression or are prefixed with the base IRI, then passed to the result layer
without validating the resulting absolute IRI. Malformed values can therefore
be exposed as RDF terms instead of raising the data error required by the term
generation algorithm.

**Issue — constant typed literals are not returned unchanged.** For a supported
datatype, the loader parses the lexical form into a Java value and the constant
mapping serializes that value back into SQL. This canonicalizes valid but
non-canonical constants—for example, `"01"^^xsd:integer` becomes
`"1"^^xsd:integer`—even though a constant-valued term map must return exactly
its `rr:constant` RDF term.

**Issue — constant literals with otherwise valid datatype IRIs are rejected.**
The loader requires a datatype to belong to the engine's built-in allowlist
before it will construct a constant literal. Valid constants using a custom
datatype or an unsupported XSD datatype such as `xsd:gYear` therefore never
reach the constant-map branch of the algorithm.

**Issue — integer blank-node maps use an `int4`-backed identity class.** The
loader routes `int2`, `int4` and `int8` columns directly to the same class, whose
SQL representation is fixed to `int4`. A valid `BIGINT` source value can thus
encounter a type mismatch or overflow instead of generating the blank node
corresponding to its natural lexical form.

**Issue — blank-node identity depends on the source SQL type.** Numeric columns
use an integer blank-node class while character columns and templates use a
separate string class. Equal natural lexical forms such as integer `42` and
character `"42"` can therefore produce distinct blank nodes, contrary to the
required identity based on the natural RDF lexical form. Other non-string
blank-node columns also bypass natural lexical conversion as detailed in
Section 10.4.

**Issue — natural literal generation inherits the incomplete Section 10.2
mapping.** Character and fallback values are represented as explicitly
`xsd:string`-typed terms rather than the required plain literals, binary values
do not produce `xsd:hexBinary`, and SQL time values cannot produce `xsd:time`.

**Issue — datatype-override literal generation inherits the Section 10.3
defects.** The engine casts the SQL value instead of retaining its natural RDF
lexical form, rejects datatype IRIs outside a fixed allowlist, and does not
raise a data error when a generated lexical form is outside a validatable
datatype's lexical space.

## Appendices — ℹ️ Informative or not applicable

Appendices A, B and D are informative, and Appendix C contains references rather
than processor requirements.

## Verification status

The project has targeted unit and PostgreSQL-backed integration tests derived
from the Recommendation, but it does not run the official W3C R2RML test corpus.
This is not itself a processor-conformance violation, but it leaves supported
features without standardized end-to-end conformance evidence.

# Coverage

Checks the design against its inputs: the open points of the Google Doc,
every construct of `r2r-mapping-example`, and what the production configurations
use beyond it. Grammar draft v0.2. "Parses" means
[`examples/`](examples/) has it and `MappingLanguageGrammarTest` accepts it. What
the loader then has to check is listed under *Still open*.

## Google Doc: open points

| Point of the document | Where | State |
| --- | --- | --- |
| Ontop-like target + source, optional id | D1 | decided |
| The source is an SQL `SELECT` | [Q2](decisions/q02-sources.md) | proposal, departs from the Google Doc: tables and joins in a small syntax of our own, any SQL in `$$ … $$`; for the supervisor to approve |
| Target from TriG 1.2 `block`, no implicit terms | D2, [Q17](decisions/q17-explicit-reifiers.md) | decided; what a reifier gives proposed |
| `_:id` needs a blank-node class | [Q8](decisions/q08-blank-nodes.md) | proposal; segment numbering and multi-column labels open |
| Mapped terms `name(columns)`, no braces | D3 | decided |
| `ex:` in a class name: a prefix or not? | [Q14](decisions/q14-class-names.md) | proposal: an IRI; functions and procedures (Q20, Q21) are IRIs anyway, which supports it |
| Template ≡ simple class definition, with SQL types | [Q3](decisions/q03-template-iri-class.md), [Q4](decisions/q04-placeholder-syntax.md) | proposal; several placeholders need a new `TemplateUserIriClass` |
| `{c%5}` exact / `{c%5+}` minimal width | Q4 | proposal; values that do not fit are written unpadded; with `%5` they are then not found by their IRI |
| Other definitions refer to a Java class | [Q5](decisions/q05-other-iri-classes.md), [Q25](decisions/q25-java-references.md) | proposal; declarative forms for enum, list, generic; Java with string arguments |
| Literal classes built in | D4 | decided |
| Constant arguments `xsd:date(d, '0'::int4)` | [Q7](decisions/q07-constant-arguments.md) | proposal: allowed, against the Google Doc's leaning; procedure results and about 80 production mappings need them |
| `xsd:date<ZONE>` vs `@selector` for zones and language tags | [Q6](decisions/q06-parametrised-literals.md), [Q15](decisions/q15-selector-lexing.md) | proposal: `@selector`, only for language tags, dates, date-times |
| Names of classes with no datatype of their own | [Q27](decisions/q27-special-class-names.md) | proposal: `xsd:date(d)` no zone, `@zoned`, `@lexical`, `rdf:PlainLiteral`, `rdfs:Resource`, `rdfs:Resource@iri` |
| Sections or directives | [Q1](decisions/q01-document-structure.md) | proposal: statements |
| Several files, shared definitions | [Q10](decisions/q10-files-and-imports.md) | proposal: `IMPORT`, one class namespace |
| IRI classes disjoint, so kept together | D5, [Q24](decisions/q24-class-overlaps.md) | decided; `OVERLAP` proposed |

Not in the Google Doc but needed: extensions
([Q9](decisions/q09-engine-extensions.md), Q20–Q25), constant quads
([Q26](decisions/q26-constant-mappings.md)), endpoint prefixes
([Q11](decisions/q11-endpoint-prefixes.md)), the default graph
([Q28](decisions/q28-default-graph.md)), duplicate triples
([Q29](decisions/q29-duplicate-triples.md)), column types
([Q30](decisions/q30-column-types.md)).

## `r2r-mapping-example`

`ExampleDatabaseConfiguration`, construct by construct, in
[`examples/r2r-example.map`](examples/r2r-example.map). The example is still on
the engine's `develop` API; the "engine (`next`)" column names what the loader
will call.

| Java (`develop`) | Engine (`next`) | Language | Rests on | Parses |
| --- | --- | --- | --- | --- |
| `IntegerUserIriClass("…/ID", -4, "_SUFFIX")` | same, `length = -4` | `<…/ID{id%4+}_SUFFIX>` | Q4 | yes |
| `StringUserIriClass(prefix, pattern, suffix)` | same | `(id varchar PATTERN "…")  <…/{id}_SUFFIX>` | Q4 | yes |
| `MapUserIriClass(table, id, iri, prefix, ".*", suffix)` | same | `{id->example.iri_map(id,iri)}` | Q4 | yes |
| `EnumUserIriClass(varchar, map)` | same | `ENUM { 'SMILES' -> enum:SMILES, … }` | Q5 | yes |
| `ListUserIriClass(table, iri)` | same | `IN example.iri_list(iri)` | Q5 | yes |
| `GeneralUserIriClass(schema, fn, types, regex, NEVER)` | `GenericUserIriClass` | `FUNCTION example.twointiri MATCHING "…"` | Q5 | yes |
| `MyUserIriClass(name, prefix, types)` | a `UserIriClass` subclass | `JAVA "…MyUserIriClass"("http://example.com/my/ID")`; used with a `smallint` column | Q25 | yes; the port has to give it Q25's constructor `(name, types, args…)` |
| `UserIntBlankNodeClass`, `UserStrBlankNodeClass` | `Int/StrBlankNodeInSegmentClass` | `_:int(id)`, `_:str(label)` | Q8 | yes |
| `LangStringConstantTagClass.get("en")` | `LangStringWithTagClass` | `rdf:langString@en(c)` | Q6 | yes |
| `DateTimeConstantZoneClass.get(3600)` | `DateTimeInZoneClass` | `xsd:dateTime@+01:00(c)` | Q6, Q15 | yes |
| `DateConstantZoneClass.get(MIN_VALUE)` (no zone) | `DateInZoneClass.get(MIN_VALUE)` | `xsd:date(c)` | Q27 | yes |
| `UserLiteralClass` + `DataType(…, IntArray::valueOf)` | `UserDatatype` subclass | `DATATYPE ex:intarray int4[] JAVA "…"` | Q22, Q25 | yes; `IntArrayDatatype` is to be written in the port |
| `FunctionDefinition(sql:repeat, …, 2, false, true)` | same | `FUNCTION sql:repeat(xsd:string, xsd:int) RETURNS xsd:string AS pg_catalog.repeat` | Q20 | yes |
| `Condition` `isNull`, `isNotNull`, `areEqual`, `areNotEqual` | `Conditions` | `WHERE (label IS NOT NULL AND id = 1) OR (label IS NULL AND id != int4 '2')`; the Java file builds them but maps nothing with them | Q2 | yes |
| `Conditions(true)`, `and`, `or` | same | `AND`, `OR`, parentheses; true is no `WHERE` | Q2 | yes |
| `Conditions(false)` | same | no syntax: a mapping that never holds gives nothing | Q2 | — |
| `ConstantIriMapping`, `ConstantLiteralMapping` | same | TriG IRIs and literals, `"1.0"^^xsd:double` | D2 | yes |
| `ParametrisedIriMapping`, `ParametrisedLiteralMapping` | `createIriMapping`, `createLiteralMapping` | `cls:map(id)`, `xsd:int(id)` | D3 | yes |
| `addQuadMapping(null, const…)` | `addQuadMapping(graph, s, p, o)` | mapping without `SOURCE` | Q26 | yes |
| `addQuadMapping(table, …)` | same | `SOURCE example.iri_map` | Q2 | yes |
| `addQuadMapping(tables, joinColumns, …)` | `JoinTableQuadMapping` | `SOURCE example.iri_map m JOIN example.data d ON m.id = d.id` | Q2 | yes |
| `ProcedureDefinition` + defaults + unnamed result | same | `PROCEDURE range:generate(…, range:step xsd:decimal = "1.0"^^xsd:decimal) RETURNS xsd:decimal(value) AS …` | Q21 | yes |
| … with two named results | same | `RETURNS ( range:index xsd:long(row_no), range:value xsd:decimal(value) )` | Q21 | yes |

Result: every construct of the example has syntax except `Conditions(false)`,
and the whole file parses.
Sources with views and the special literal classes are in [`examples/sources.map`](examples/sources.map).

## Production configurations (`repos/server/config`)

What they use beyond the example, in
[`examples/idsm-extensions.map`](examples/idsm-extensions.map):

| Construct | Where | Language | Rests on |
| --- | --- | --- | --- |
| Procedure parameter of an IRI class with an IRI default | SACHEM | `sachem:searchMode sachem:searchMode = sachem:substructureSearch` | Q21 |
| Hidden fixed arguments (`#index` first, `#sort` near the end) | SACHEM | `FIXED xsd:string = "pubchem"`, `FIXED xsd:boolean = false` | Q21 |
| Result of a multi-column IRI class | SACHEM | `pubchem:compound(compound)` | Q21 |
| One result of several classes | integrated SACHEM | `pubchem:compound(a) \| chembl:compound(b)` | Q21 |
| A constant in a procedure result | integrated and ChEBI SACHEM | `ontology:resource(7, chebi)` | Q21, Q7 |
| A procedure returning a value, not a row | `fulltext:bioassaySearch` | `RETURNS pubchem:bioassay` | Q21 |
| A constant column of a term (about 80) | ChEBI and other ontology terms | `ontology:resource(7, chebi)` | Q7 |
| An expression column of a term (about 70) | ChEMBL, PubChem, MoNA | `xsd:string($$ coalesce(pref_name, chembl_id) $$)` | Q7 |
| Pattern of a looked-up id | ISDB, molmedb | `PATTERN` at the parameter | Q4 |
| Custom IRI classes (24, of 6 Java classes) | ISDB (11), VoID (6), ontology, molmedb (6, of 3 classes) | `JAVA "…"`; the constructors have to be adapted, `OntologyResource` takes the configuration; `pdb:chem_comp` is an anonymous class and needs a name | Q25 |
| Subset literal classes (6, created at 11 places) | molfiles, `string-others` | `LITERAL CLASS … SUBSET OF xsd:string` | Q23 |
| Function with optional arguments | matchms | `OPTIONAL xsd:float, …` | Q20 |
| String-literal argument class | `fulltext:match` | `rdf:PlainLiteral` | Q27 |
| User datatype | matchms `ms:spectrum` | `DATATYPE ms:spectrum pgms.spectrum JAVA "…"`; the `UserDatatype` subclass is to be written | Q22 |
| `MapUserIriClass` (18 files), `GeneralUserIriClass` (4) | many | as above | Q4, Q5 |
| Predeclared query prefixes | all | root document's `PREFIX` | Q11 |
| One expression in a condition | `pubchem/Concept.java` (`iri like 'ATC%'`) | `WHERE $$ iri LIKE 'ATC%' $$` | Q2 |
| A `char(n)` column (`inchikey`, `pdblink`; 5 mappings) | PubChem | a load error by Q30: an expression, or SQL for the one over a join; see *Still open* there | Q30 |
| A lookup over a column that is no key (`molmedb.substance_bases.identifier`; 10 classes) | molmedb | a load error by Q4; see *Still open* there | Q4 |
| A key the catalog does not have (`molfile`, 4 tables) | `IdsmConfiguration` | not covered: no statement adds facts to a real table; see *Still open* | — |
| `xsd:string` turned into `string-others` everywhere | `SparqlDatabaseOptimisedConfiguration` | a subset named at each use, constants not covered (279 in `IdsmConfiguration`) | Q23 |
| Service description | `IdsmConfiguration` | not covered; see *Still open* | — |
| Hints about tables: `addDictionaryTable`, `addProbedTable`, `addTableStatistics` | no use found in production; part of the engine's API | not covered; see *Still open* | — |
| Several services merged (`addService`) | 2 files | not covered: one document is one configuration; `IdsmConfiguration` serves 16 more services | Q10 |

### Converted as a whole

On 2026-12-29 the 24 production configurations were run against the engine's `develop`
branch without a database, written out as `.map` documents by a script, parsed with the
grammar and compared with the Java objects.

| Checked | Result |
| --- | --- |
| Declarations read back with the same meaning (prefixes, classes, functions, procedures, quads) | 5740 of 5740; `IdsmConfiguration` alone has 337 IRI classes, 2187 quad mappings, 7 procedures and 6 functions |
| Written differently than in Java | the fixed length of a string class as a `PATTERN`; the condition of `pubchem/Concept.java` as a source in SQL, before `WHERE` took an expression (Q2) |
| Lost | the subset of constant strings (Q23) |
| Read back, but fixed | two `dcterms:issued` of `VoidConfiguration`, which `IdsmConfiguration` takes over. `Void.java` puts the start of the service into their SQL, `greatest('<start>'::timestamptz, date)`; a document holds the time of its conversion. `now()` would give the time of the query instead |
| Column types, join columns and lookup keys, by the SQL schemas of `repos/server/loaders` | the 5 mappings (Q30) and 10 classes (Q4) in the table above would be load errors |

The comparison leaves out the logic of the Java classes. ChEMBL's own columns were not
checked, as their definitions are not in the repository. Whether the documents give the
same query results can be tested only with a loader.

## Still open

### Questions for the supervisor

Every item below has a proposal in its decision file. Only the supervisor can
decide: where `TemplateUserIriClass` lives (Q3), whether the engine itself should
leave out a value its class has no IRI for (Q4, Q5, Q21), whether `FIXED` needs an
unnamed engine parameter (Q21), keyword selectors `@zoned` / `@lexical` and a
class for `timestamp` columns (Q27), and Java for user datatypes (Q22).

- [ ] Start with [date classes](decisions/q27-special-class-names.md),
  [join filters and virtual table metadata](decisions/q02-sources.md) and
  [reversible IRI templates](decisions/q03-template-iri-class.md).
- [ ] Confirm how [imports](decisions/q10-files-and-imports.md) affect
  [blank node identity](decisions/q08-blank-nodes.md) and how
  [partial NULLs](decisions/q13-partial-null.md) affect individual triples.
- [ ] Review [fixed procedure arguments and result types](decisions/q21-procedures.md),
  [SQL quoting](decisions/q19-sql-quoting.md), [function keywords](decisions/q20-functions.md)
  and [Java requirements for datatypes](decisions/q22-user-datatypes.md).

Also for the supervisor, from the review of the PR: the source syntax instead of the Google Doc's
`SELECT` (Q2), constants and expressions as
arguments (Q7), the union default graph (Q28), distinct by default or by the author
(Q29), class names as IRIs (Q14), a default literal class (Q23), engine and service settings left to the deployment
([Q31](decisions/q31-settings-in-deployment.md)), and three gaps without a proposal:

- **Keys of real tables.** `IdsmConfiguration` tells the optimiser that `molfile` is
  unique. Either a statement (`TABLE molecules.pubchem KEY (molfile)`) or a unique index
  in the database. Neither is enough alone: `molfile` is `text`, so the loader casts it
  ([Q30](decisions/q30-column-types.md)) and the engine does not match a cast column with a key.
- **Hints about tables.** The engine can be told that a table is a dictionary
  (`addDictionaryTable`) or worth probing during translation (`addProbedTable`), and be
  given statistics in place of the catalog's (`addTableStatistics`). The first two could
  be clauses of the same statement (`TABLE t KEY (…) DICTIONARY PROBED`); statistics
  change with the data and rather belong to the deployment.
- **Service description.** `IdsmConfiguration` sets the description graph, calls
  `addBasicServiceDescription()` and adds two quads per prefix. Either the loader does it,
  or the deployment.

### Semantic checks and examples

- [ ] Document the agreed rules alongside the relevant [grammar sections](grammar.md).
  Cover name resolution, duplicate declarations, class arity, SQL types and
  conversions, column aliases, and the requirement that each mapped term draw
  its columns from one table of a join. Check RDF positions, including the
  restriction to IRIs for graphs and predicates.
- [ ] Pair each validation rule with a valid example and an expected diagnostic.
  Still without one: a lookup in a `VIEW` (Q4), a repeated IRI in `ENUM` and `IN` over a
  `VIEW` (Q5), one label over two SQL types (Q8), `\"` in a name and `\'` in a constant
  (Q16, Q19), a class repeated among alternatives (Q21), `@zoned` over another type (Q27),
  a literal as a subject, predicate or graph.
  Reserve [invalid syntax examples](examples/invalid/) for parser failures.
- [ ] Record conclusions in the [decision files](decisions/), update examples
  and coverage, regenerate the index and run the grammar tests before v1.0.

### Engine comparison

- **Validation in practice.** `r2r-mapping-example` is on the `develop` API. To
  load `r2r-example.map` and compare it with the Java configuration it has to be
  ported to `next` (including `MyUserIriClass` with Q25's constructor and an
  `IntArrayDatatype`).

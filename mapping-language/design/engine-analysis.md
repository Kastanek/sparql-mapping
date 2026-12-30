# Proposal vs. the engine's `next` API

Engine baseline: `repos/sparql` `next` at `4e6e749f`. Paths below are relative to
`engine/src/main/java/cz/iocb/sparql/engine/`.

## Construct → engine primitive

| Language construct | Engine primitive | Notes |
| --- | --- | --- |
| `{c%5}` / `{c%5+}` / `{c}` over an integer column | `IntegerUserIriClass(name, sqlType, prefix, length, pattern, suffix)` with `length` 5 / −5 / 0 | Positive length = exact zero-padded width, negative = minimal width. The exact width pads with `lpad`, which also cuts a longer value, and `lpad` cuts long negative values of a minimal width too, so a subclass writes values that do not fit unpadded, and as the engine's own pattern has no negative numbers, the loader passes one that has; a minimal width must stay below the digits of the type's largest value ([Q4](decisions/q04-placeholder-syntax.md)). |
| `{c}` over a varchar column | `StringUserIriClass(name, prefix, length, pattern, suffix)` | `length` is a fixed length without padding (a negative one is ignored), so the language gives strings a `PATTERN`, not a width. The class inserts the value as is, whereas R2RML percent-encodes ([Q4](decisions/q04-placeholder-syntax.md)). |
| Multi-column template `…/{x}/{y}` | **No built-in class.** Single-column classes extend `SimpleUserIriClass`; the only multi-column one is `GenericUserIriClass`, which needs SQL functions in the database. | Phase 1 maps such templates to `BuiltinClasses.iri` over an expression column, losing the inverse parse. `UserIriClass` is `non-sealed` with public abstract methods, so a `TemplateUserIriClass` can live in this module without touching the engine. |
| Map / enum / list / generic IRI classes | `MapUserIriClass`, `EnumUserIriClass`, `ListUserIriClass`, `GenericUserIriClass` | All have declarative parameters (mapping table + columns, value list, SQL function + regex) — no Java class needed. A Java class reference remains for truly custom classes. |
| `xsd:date(...)` | Canonical: `date@2c` (`DateCompositeClass`, date + int4), `date@1c` (`DateScalarClass`, `sparql.zoneddate`), `date$<zone>` (`DateInZoneClass.get(zone)`, date only); plus the base class `genDate` (date, zone, lexical form) keeping non-canonical lexical forms | Arity + `@` disambiguate: `xsd:date(d)` no zone, `xsd:date(d, z)` composite, `xsd:date@Z(d)` fixed zone, `xsd:date@zoned(d)` scalar, `xsd:date@lexical(s)` built in the universal box from a string ([Q6](decisions/q06-parametrised-literals.md)). Same for `xsd:dateTime`, except that `DateTimeInZoneClass` takes `timestamptz` only and there is no `timestamp` type, so `xsd:dateTime(t)` without a zone has no column. |
| `rdf:langString@en(v)` / `rdf:langString(v, t)` | `LangStringWithTagClass.get("en")` / `LangStringClass` | RDF 1.2 adds `DirLangStringWithTagClass.get(direction, tag)`; `rdf:dirLangString@en--ltr(v)` reuses TriG 1.2's `LANG_DIR` token ([Q6](decisions/q06-parametrised-literals.md)). |
| Other literals | `BuiltinClasses.xsd*` (canonical) and `gen*` (base, any lexical form) | A literal that keeps its lexical form, which Phase 1 needs for R2RML datatype overrides, is `xsd:date@lexical(s)`, built in the universal box ([Q6](decisions/q06-parametrised-literals.md)). |
| Names of classes | `ResourceClass.getResourceName()`: `int`, `string`, `lang-en`, `date$3600`, `iblanknode-…` | The engine does **not** name built-ins `xsd:date` etc., so the language keeps its own name → class / selector table. |
| `_:b` in a target | `ConstantBlankNodeMapping` | Row-dependent blank nodes: `IntBlankNodeInSegmentClass(segment)` over `int4` / `StrBlankNodeInSegmentClass(segment)` over `varchar`, segment allocated by the loader, non-negative (the engine's own blank nodes use negative segments) ([Q8](decisions/q08-blank-nodes.md)). |
| `<<( s p o )>>` | `TripleTermClass(subject, predicate, object)`; columns = concatenation of the components' | Works with mapped components; not mentioned by the proposal. |
| `GRAPH g { … }` | graph `TermMapping` of `addQuadMapping` | Row-dependent graphs are supported on `next`. |
| Mapped predicate | predicate `TermMapping` (must be able to hold an IRI, `checkIriMapping`) | TriG's `verb` admits only `iri` / `a`; needs extending. |
| `SOURCE t`; `SOURCE $$ SELECT … $$` and a `VIEW` | `DatabaseTable` (facts from the catalog); `VirtualTable` + `VirtualTableDefinition` (facts declared: columns, nullability, keys, FKs, unjoinable pairs, dependencies) | See *Sources* below. A column of a virtual table is NOT NULL unless declared nullable. |
| Simple filters in a source | `Conditions` (`createAreEqualCondition` joins its values by OR, `createAreNotEqualCondition` by AND; `createIsNullCondition`, `createIsNotNullCondition`; `Conditions.and` / `or` return new objects) | Any other condition is an `ExpressionColumn` equal to `true`: `WHERE $$ expr $$` ([Q33](decisions/q33-joins-and-conditions.md)). An access with an expression is not merged into a table that refers to it by a foreign key (`SqlTableAccess.canBeJoinedByForeignKey`). |
| Computed columns, constants | `ExpressionColumn` written as `(expr)::type`, `ValueColumn` as `'7'::int2` | As arguments: `c($$ expr $$)`, `c(7)` ([Q7](decisions/q07-constant-arguments.md)). In a join the engine evaluates an expression inside the access to one table (`PathTranslateVisitor`, `SqlTableAccess`), with unqualified columns; the language has no syntax naming the table yet. |
| Joins in a source | `JoinTableQuadMapping` | `distinct` applies per table only (supervisor's e-mail). |
| Overlapping IRI classes | `addIriClassOverlap(a, b)` | Classes are disjoint unless declared: `OVERLAP a, b` ([Q24](decisions/q24-class-overlaps.md)); both classes must be registered first. |
| Functions / procedures | `FunctionDefinition`, `ProcedureDefinition` (+ `ParameterDefinition`, `ResultDefinition`, optional Java `ProcedureSpecializer`) | Not in the Google Doc; `FUNCTION` / `PROCEDURE` statements ([Q20](decisions/q20-functions.md), [Q21](decisions/q21-procedures.md)). |
| User datatypes / literal classes | `UserDatatype`, `UserLiteralClass`, `SubsetLiteralClass` | `DATATYPE … JAVA` ([Q22](decisions/q22-user-datatypes.md)); subsets declarative, `LITERAL CLASS … SUBSET OF` ([Q23](decisions/q23-subset-literal-classes.md)). |
| Prefixes | `addPrefix` | Those of the root document become the endpoint's predeclared query prefixes ([Q11](decisions/q11-endpoint-prefixes.md)). |
| Several configurations | `addService(other, merge)` | Takes over the classes, overlaps, virtual tables and mappings, but each configuration has to be complete on its own, so files are better one logical document ([Q10](decisions/q10-files-and-imports.md)). |

## Sources (the main open engineering question)

The optimiser relies on schema facts (keys, foreign keys, nullability,
statistics). A `DatabaseTable` gets them from the catalog; a `VirtualTable` only
has what its definition declares. Mapping every `source` to a virtual table
would therefore lose optimisations on IDSM-sized data. Options:

- recognise simple shapes — `SELECT … FROM t [WHERE simple conditions]` →
  `DatabaseTable` + `Conditions`, computed select items → `ExpressionColumn`,
  joins → `JoinTableQuadMapping` — and fall back to a virtual table otherwise
  (needs an SQL parser or a restricted source syntax, e.g. a bare table name);
- give the language a way to declare the facts of a virtual table.

Since `f4c94783` virtual tables are declared `NOT MATERIALIZED` by default
(`VirtualTableDefinition.setInlined`), so PostgreSQL evaluates the query in
place, with the conditions of the place and the indexes of the underlying
tables. This lowers the cost of the fallback, but the engine's own optimiser
still needs the declared facts, and the language should be able to opt a source
out of inlining (expensive query read at several places). `setInlined(false)`
only drops `NOT MATERIALIZED`: PostgreSQL still inlines a CTE read once.

## Grammar: what to drop from TriG 1.2

Constructs that create terms implicitly:

- `ANON` (`[]`) and `blankNodePropertyList` (`[ p o ]`);
- `collection` (`( … )`) — dropping it also frees `name(` to start a mapped term
  unambiguously (in TriG, `ex:p ( 1 2 )` is a collection object);
- `reifiedTriple` without a reifier (`<< s p o >>`), a bare `~`, and an
  `annotationBlock` (`{| … |}`) not preceded by an explicit reifier.

Kept: `tripleTerm` (`<<( s p o )>>`) and reification with an explicit reifier
(`~ x`).

## NULL semantics

All-NULL columns of a term encode unbound; the engine tolerates some NULL columns
of an IRI (supervisor's e-mail). It tells whether a term is there from one
column (`VariableBinding.getNullWitness`), but first requires every nullable determining
column of a matched term to be NOT NULL (`PathTranslateVisitor.addPresenceConditions`), so a
partially NULL term gives no triple, as in R2RML. A column is determining unless its class says
otherwise (`ResourceClass.isOptionalColumn`, false by default); NULL in an optional column is a
part of the value. The loader adds the condition only
for graphs and predicates, which the engine does not always match
([Q13](decisions/q13-partial-null.md)).

## Values a class cannot represent

The engine tests the stored columns only, not the term made from them
(`PathTranslateVisitor.addPresenceConditions`), and its classes do not say which values they
expect. A stored value the class has no IRI for is therefore not left out, and nothing is
reported. Checked by queries on `4e6e749f`:

| Class | Stored value | A query for all terms gives | A query for that IRI |
| --- | --- | --- | --- |
| `MapUserIriClass` | no row in the table | a solution with the variable unbound, which even `COUNT(?v)` counts | – |
| `EnumUserIriClass` | not in the enum | the same | – |
| `ListUserIriClass` | not in the table | the stored IRI | finds nothing |
| `IntegerUserIriClass`, length 3 | `1234` | `…/123`, the IRI of another value | finds the row of `123` only |
| `IntegerUserIriClass`, length 3 | `-5` | `…/0-5` | finds nothing |
| `IntegerUserIriClass`, length 0 | `-5` | `…/-5` | finds nothing: the engine's own pattern has no negative numbers |

A procedure returning these values gives the same terms. The engine takes its result for always
bound (`SqlProcedureCall`), so for an unbound one even `BOUND(?v)` is true
([Q21](decisions/q21-procedures.md)). For mappings the loader makes up for it, by
conditions and by a subclass ([Q34](decisions/q34-values-without-a-term.md)); the R2RML loader
already passes a pattern with negative numbers for the last row (`IriClassPicker`). Whether the
engine should do it instead is open in Q34.

## Engine changes `ce4ebe02..4e6e749f` relevant to the design

- `EngineSettings` / `ServletSettings` replace `setJoinOptimizer`; settings come
  from the attributes of the JNDI resource in `context.xml`. Engine and service
  settings therefore belong to the deployment, not to the mapping language.
- `ExtendedStatistics` generates the `CREATE STATISTICS` a configuration needs
  (columns holding one term together, join columns), to be rerun when the mapping
  changes — the loader could offer to emit it.
- `IriClass.fromOrderColumns` / `getOrderTable` (MIN/MAX of IRIs) — defaults
  exist, but a custom `TemplateUserIriClass` should consider them.
- The PostgreSQL driver is now `provided` by the deployment.

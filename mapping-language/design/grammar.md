# Grammar — draft v0.2

The rules live in one place, the ANTLR grammar
[`MappingLanguage.g4`](../src/main/antlr4/cz/iocb/sparql/mapping/language/grammar/MappingLanguage.g4).
The Java parser, the railroad diagrams of the design view and its playground are
all generated from it, and `MappingLanguageGrammarTest` checks that every file in
[`examples/`](examples/) parses and every file in `examples/invalid/` does not.
This file explains the rules section by section; the sections match the
`// ===== … =====` banners of the grammar.

The draft takes the current proposals of the open questions as given; every rule
names the questions it rests on. The target is TriG 1.2 without implicit terms
([where each production went](origins.md#target)).

## Document

A document is a sequence of statements. Each starts with a keyword, so none needs
a terminator. `PREFIX` and `BASE` are TriG's SPARQL-style directives; the
`@prefix … .` form is not supported.

## IRI classes

A class has a name, typed parameters and a body, usually a template: an IRI or a
prefixed name with `{…}` placeholders. A template is one token; each placeholder
inside it is parsed on its own with the `placeholder` rule.

## Extensions

Statements for what the engine offers beyond classes and quads ([Q9](decisions/q09-engine-extensions.md)):
subset literal classes, user datatypes, extension functions and procedures. They
name classes in signatures with `classRef`, an IRI with an optional selector, as
mapped terms do (Q14, Q6, Q27). A procedure result reuses the mapped-term form
`class(fields)`, the fields being those of the SQL function's result row or
constants; a bare class says that the function returns the value itself. Java
classes are referred to by `javaRef`, whose string arguments are appended to a
fixed constructor ([Q25](decisions/q25-java-references.md)).

## Mappings

Every mapping starts with `MAPPING`; the id after it is optional (D1). `SOURCE`
is left out when the target maps no column ([Q26](decisions/q26-constant-mappings.md)).

## Sources

A source is either a small table syntax of our own or raw SQL in `$$ … $$`
([Q2](decisions/q02-sources.md)). The table syntax is exactly what the engine
can use with full schema facts: a table, joins on equal columns
([Q33](decisions/q33-joins-and-conditions.md)), and conditions built from `IS [NOT] NULL`,
`=` and `!=`. Any other condition on one table is an SQL expression, `WHERE $$ iri LIKE 'ATC%' $$`: the table stays a table, but the engine does not
understand the condition. Everything else is SQL and becomes a virtual table, so no SQL parser is needed and what stays a real table is visible
in the text. In a join, term columns are qualified by the alias of their table;
`DISTINCT` is not allowed with a join, since the engine removes duplicates per
table only.

A `VIEW` statement names SQL and declares the facts a table would get from the
catalog (keys, non-null columns, foreign keys) and whether it is inlined;
`SOURCE` then names the view like a table. A column of SQL is nullable unless
`NOT NULL` lists it.

Rules the grammar does not check (joins form a tree, each conjunct of a join's
`WHERE` names one table, a term's columns come from one table) are the loader's. The examples
in `examples/rejected/` show the most important ones, each with the expected diagnostic;
what is missing is listed in [coverage](coverage.md#still-open).

## Target

TriG 1.2 from `block` down. `[ … ]`, `( … )`, `[]` and implicit reifiers are gone;
`node` stands wherever TriG has an IRI or a blank node. Which triples a written reifier gives is in
[Q17](decisions/q17-explicit-reifiers.md).

The grammar lets any `node` stand anywhere; its class decides, checked by the
loader:

| Position | Allowed classes |
| --- | --- |
| graph, predicate | IRI |
| subject, reifier | IRI, blank node |
| object | any |
| subject of a triple term | not a triple term |

## Terms

`node` and `mappedTerm` both start with `iri`; the token after it (`@…` or `(`)
decides. Since collections are gone, `(` after a name can only start arguments.

An argument is a column, a constant or an SQL expression in `$$ … $$`
([Q7](decisions/q07-constant-arguments.md)); the class gives the type of the last two,
and the loader casts a column where no value is lost
([Q30](decisions/q30-column-types.md)).

Keywords are tokens of their own, so `columnName` lists them: a column may be
called `source`, `class` or `a`. Only `true`, `false`, `null` and `distinct` have to be
quoted, as in SQL. An alias in a source is never a keyword, so it cannot swallow `WHERE`,
`JOIN` or the keyword of the next statement. The words of SQL's other joins (`LEFT`, `OUTER`, …)
are keywords only for this reason: no rule uses them ([Q33](decisions/q33-joins-and-conditions.md)).

## Keywords

Case-insensitive, as TriG's `PREFIX` and `GRAPH`. v0.2 adds the keywords of the
extensions and sources; all of them but `DISTINCT` and `NULL` may still name columns.

## Tokens

The new tokens, then TriG 1.2's. `ANON` (`[]`) is dropped. `SQL_QUOTED_NAME`,
`SQL_STRING` and `SQL_BOOLEAN` are what SQL writes and TriG does not (`"a""b"`,
`'O''Brien'`, `TRUE`). They leave a backslash before a quote to TriG, so that `"5\"" , "6"`
stays two strings; where both have the token, TriG's wins and the loader reads
it by SQL's rules in an SQL position ([Q16](decisions/q16-column-names.md),
[Q19](decisions/q19-sql-quoting.md)). Dollar quoting takes
only `$$`: a tag (`$tag$ … $tag$`) would need a target-specific lexer predicate.

A placeholder holds no space, `<` or `:`. The first term of a graph always has one of the last
two, so `ex:g{<a><b><c>}` stays a graph and is not read as a template
([Q4](decisions/q04-placeholder-syntax.md)).

## Engine mapping

| Written | Engine |
| --- | --- |
| `ex:person/{id%6}` over `int4` | subclass of `IntegerUserIriClass`, length 6, that does not cut values ([Q4](decisions/q04-placeholder-syntax.md)) |
| `ex:dept/{code}` over `varchar` | `StringUserIriClass` (+ `PATTERN`) |
| two or more placeholders | `TemplateUserIriClass`, new ([Q3](decisions/q03-template-iri-class.md)) |
| `{id->t(a,b)}` | `MapUserIriClass` |
| `ENUM`, `IN`, `FUNCTION` | `EnumUserIriClass`, `ListUserIriClass`, `GenericUserIriClass` |
| `xsd:date(d)`, `xsd:date@Z(d)`, `xsd:date(d, z)`, `xsd:date@zoned(d)`, `xsd:date@lexical(s)` | no zone, fixed zone, `date@2c`, `date@1c`, universal box from a string ([Q6](decisions/q06-parametrised-literals.md)) |
| `rdfs:Resource@iri(c)` | `BuiltinClasses.iri` ([Q27](decisions/q27-special-class-names.md)) |
| `rdf:langString@en(v)` | `LangStringWithTagClass` |
| `rdf:dirLangString@en--ltr(v)`, `rdf:dirLangString@ltr(v, tag)` | `DirLangStringWithTagClass`, `DirLangStringClass` (Q6) |
| `_:x`, `_:x(c)` | constant blank node, `…BlankNodeInSegmentClass` |
| `{x} … CHECK IF MATCH` | `GenericUserIriClass.SqlCheck` |
| `JAVA "C"("arg")` | `C(name, types, "arg")`, or with the configuration in front ([Q25](decisions/q25-java-references.md)); a class with another constructor needs adapting |
| `OVERLAP a, b` | `addIriClassOverlap` |
| `LITERAL CLASS c SUBSET OF xsd:string` | `SubsetLiteralClass` |
| `DATATYPE d t JAVA "C"` | `UserDatatype` subclass + `addDatatype` |
| `FUNCTION f(…) RETURNS c AS s.fn` | `FunctionDefinition` + `addFunction` |
| `PROCEDURE p(…) RETURNS … AS s.fn` | `ProcedureDefinition` + `addProcedure` |
| `c(7)`, `c($$ expr $$)` | `ValueColumn` with the constant in the engine's form, `ExpressionColumn` ([Q7](decisions/q07-constant-arguments.md)) |
| `RETURNS c` | `ResultDefinition(c)`, the function's value itself |
| `SOURCE schema.table` | `DatabaseTable` |
| `SOURCE t WHERE …` | `DatabaseTable` + `Conditions` |
| `WHERE $$ expr $$` | an `ExpressionColumn` equal to `true` ([Q33](decisions/q33-joins-and-conditions.md)) |
| `SOURCE t a JOIN u b ON a.x = b.y` | `JoinTableQuadMapping` |
| `SOURCE $$ … $$` | `VirtualTable` ([Q2](decisions/q02-sources.md)) |
| `VIEW v AS $$ … $$ KEY (…) …` | `VirtualTable` + `VirtualTableDefinition` ([Q32](decisions/q32-views.md)) |
| no `SOURCE` | constant quad mapping ([Q26](decisions/q26-constant-mappings.md)) |

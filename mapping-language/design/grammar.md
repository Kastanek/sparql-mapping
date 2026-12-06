# Grammar — draft v0.1

The rules live in one place, the ANTLR grammar
[`MappingLanguage.g4`](../src/main/antlr4/cz/iocb/sparql/mapping/language/grammar/MappingLanguage.g4).
The Java parser, the railroad diagrams of the design view and its playground are
all generated from it, and `MappingLanguageGrammarTest` checks that every file in
[`examples/`](examples/) parses and every file in `examples/invalid/` does not.
This file explains the rules section by section; the sections match the
`// ===== … =====` banners of the grammar.

The draft takes the current proposals of the open questions as given; every rule
names the questions it rests on. The target is TriG 1.2 without implicit terms
([derivation](trig-derivation.md)).

## Document

A document is a sequence of statements. Each starts with a keyword, so none needs
a terminator. `PREFIX` and `BASE` are TriG's SPARQL-style directives; the
`@prefix … .` form is not supported.

## IRI classes

A class has a name, typed parameters and a body, usually a template: an IRI or a
prefixed name with `{…}` placeholders. A template is one token; each placeholder
inside it is parsed on its own with the `placeholder` rule.

## Mappings

Every mapping starts with `MAPPING`; the id after it is optional (D1). The source
is a table name or raw SQL in `$$ … $$`.

## Target

TriG 1.2 from `block` down. `[ … ]`, `( … )`, `[]` and implicit reifiers are gone;
`node` stands wherever TriG has an IRI or a blank node.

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

Keywords are tokens of their own, so `columnName` lists them: a column may be
called `source` or `class`. Only `a`, `true` and `false` can never be column
names.

## Keywords

Case-insensitive, as TriG's `PREFIX` and `GRAPH`.

## Tokens

The new tokens, then TriG 1.2's. `ANON` (`[]`) is dropped. Dollar quoting takes
only `$$`: a tag (`$tag$ … $tag$`) would need a target-specific lexer predicate.

## Engine mapping

| Written | Engine |
| --- | --- |
| `ex:person/{id%6}` over `int4` | `IntegerUserIriClass`, length 6 |
| `ex:dept/{code}` over `varchar` | `StringUserIriClass` (+ `PATTERN`) |
| two or more placeholders | `TemplateUserIriClass`, new ([Q3](decisions/q03-template-iri-class.md)) |
| `{id->t(a, b)}` | `MapUserIriClass` |
| `ENUM`, `IN`, `FUNCTION` | `EnumUserIriClass`, `ListUserIriClass`, `GenericUserIriClass` |
| `xsd:date@Z(d)`, `xsd:date(d, z)` | `DateInZoneClass`, `date@2c` |
| `rdf:langString@en(v)` | `LangStringWithTagClass` |
| `_:x`, `_:x(c)` | constant blank node, `…BlankNodeInSegmentClass` |
| `SOURCE schema.table` | `DatabaseTable` |
| `SOURCE $$ … $$` | `DatabaseTable` + `Conditions`, or `VirtualTable` ([Q2](decisions/q02-sources.md)) |

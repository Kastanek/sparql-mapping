# Inputs

## Thesis assignment

Add R2RML support to the IDSM SPARQL engine (Phase 1, done) and design and
implement a custom mapping language that *fully exploits the capabilities of the
engine* (Phase 2). Today every mapping is built programmatically by subclassing
`SparqlDatabaseConfiguration`.

Coverage targets:

- `repos/r2r-mapping-example` — exercises the whole programmatic API (every user
  IRI class flavour, user datatypes, functions, procedures, single- and
  multi-table quad mappings, conditions). Still on the engine's `develop` API.
- `repos/server/config` — the production IDSM configurations (~12k LoC), also on
  `develop`.

## Supervisor's Google Doc

[*Mapping Language*](https://docs.google.com/document/d/1GdcgyFMBqfCM3AXO1TJe4A0VmlqPMjezjXMksgaYLTo/edit?tab=t.0), sent with the supervisor's last e-mail. Summary of the proposal:

1. **Ontop-like structure.** A mapping is a `target` (a block of triples, possibly
   complex) plus a `source` (an SQL `SELECT` providing the rows). The mapping id
   should be optional at least — inventing ids is tedious.
2. **Target syntax derived from TriG 1.2**, from its `block` production, with two
   changes:
   - besides IRIs, blank nodes and literals it admits *mapped terms* built from the
     source;
   - it drops every construct that creates terms implicitly (e.g.
     `[ a foaf:Person ]`), since there is nothing to map such a blank node to.
     Explicit `_:id` labels stay, though they have to be assigned some blank-node
     class.
3. **Mapped terms are not R2RML/Ontop templates.** `ex:person/{ssn}` cannot cover
   every IRI class of the engine, and `{col}^^datatype` is ambiguous because one
   datatype can be mapped in several ways. Instead: `name(columns)`, e.g.
   `person(ssn)`, `string(fname)`, where the name refers to a named term mapping.
   Names may contain a colon — `ex:person(ssn)`, `xsd:string(fname)` — like the
   engine's resource-class names; such a "prefix" is unrelated to IRI prefixes
   (possibly confusing). Braces around column names become redundant.
4. **Defining term mappings.**
   - A simple way to say that `ex:person(column)` corresponds to the template
     `ex:person/{column}`.
   - The definition declares the SQL types of its parameters, SQL style:
     `ex:person(column varchar)`.
   - Template placeholders need formatting, e.g. zero padding: `{column%5}` (exact
     width 5), `{column%5+}` (at least 5). Exact vs minimal width does not change
     the generated IRI but affects how efficiently it is parsed back.
   - Templates will not cover everything; in general a definition may refer to a
     Java class that implements it.
5. **Literal mappings are built in** and usable without a definition
   (`xsd:string(fname)`). Some are parametrised by more than columns:
   - an xsd:date is a date plus a timezone; the general class is
     `xsd:date(date, zone)`, but usually a class with a fixed zone is wanted;
   - passing the zone as a constant argument (`xsd:date(d, '0'::int4)`) could be
     forbidden — a constant can always be part of the source select;
   - generics like `xsd:date<ZONE>(d date)` would clash with `<IRI>` syntax and
     would need a way to declare parametrised mappings;
   - the same problem exists for language tags.
   - Proposal: no general mechanism yet, only for language-tagged literals,
     `xsd:date` and `xsd:dateTime`: `rdf:lang@en(value)`, `xsd:date@+01:00(date)`,
     with the general forms `rdf:lang(value, tag)` and `xsd:date(date, zone)`.
     Generalisable later: the text between `@` and `(` is a string parameter by
     which a "selector" class picks the resource class.
6. **Sections vs directives — open.** Ontop organises the file into sections
   (`[PrefixDeclaration]`, …); alternatively the file has directives
   (`prefix ex: <…>`), also for term mappings and triple mappings (closer to
   Virtuoso, whose mapping is a sequence of statements).
7. **Several files — open.** The real mappings are large, so splitting into files
   is a must, while IRI/literal class definitions must be shared between them.
   Sections would need an import section; directives could use an import
   directive or plain concatenation in a suitable order. Directives let a class be
   defined next to its only use; on the other hand IRI classes are disjoint by
   default, so keeping them together may be better.
8. **Suggested first step:** take the TriG grammar from `block` down, remove
   everything that creates RDF terms implicitly (`blankNodePropertyList`,
   `collection`, …), and extend it with terms built from a resource class and
   column names.

## Supervisor's e-mail (2026-10-13) — state of the engine

- Everything planned for the engine is implemented on the `next` branches,
  including SPARQL 1.2; testing and fixing follows.
- `rr:sqlQuery` can be implemented as a virtual table in the configuration; graphs
  can be parametrised.
- A quad mapping can request `distinct`, fully for `SingleTableQuadMapping`; for
  `JoinTableQuadMapping` it applies to each table separately, which may not remove
  all duplicates (that would need a virtual table).
- The engine tolerates NULL in some of the columns of an IRI, but not in all of
  them, since all-NULL encodes an unbound value.

## Meeting notes (mine)

- Look at how Ontop, Virtuoso and others conform to R2RML.
- R2RML without optimisations is enough for now.
- Custom language similar to Ontop — stick to it, only IRI classes defined
  separately.
- Possible evaluation dataset: <https://github.com/DominikMartinat/rdf-mmdb>.

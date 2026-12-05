# Decision log

## Decided

| # | Decision | Why / source |
| --- | --- | --- |
| D1 | Ontop-like mapping: a *target* block of triples plus a *source* SQL query; the mapping id is optional. | Supervisor's design note; meeting notes ("similar to Ontop, stick to it"). |
| D2 | The target syntax is derived from TriG 1.2 (`block` down), without constructs that create terms implicitly, extended with mapped terms. | Supervisor's design note. |
| D3 | Mapped terms are written `name(columns)`; the name refers to a named term mapping (resource class) and may contain a colon, unrelated to IRI prefixes. | Supervisor's design note. |
| D4 | Literal term mappings are built in and usable without a definition. | Supervisor's design note. |
| D5 | IRI classes are defined separately from the triple mappings. | Meeting notes ("only IRI classes aside"); disjointness by default. |
| D6 | Engine and service settings are not part of the language; they stay in the deployment (`context.xml`). | Engine `next` moved them to `EngineSettings` set by resource attributes. |

## Open

| # | Question | Current leaning |
| --- | --- | --- |
| Q1 | Sections (Ontop) or directives (TriG/Virtuoso)? | Directives — the direct continuation of TriG's `PREFIX`; "IRI classes aside" can be a convention (own file / block) rather than mandatory sections. |
| Q2 | How much of `source` is parsed: simple shapes → `DatabaseTable` + `Conditions` / `JoinTableQuadMapping`, the rest a virtual table? How are the facts (keys, nullability) of a virtual table declared, and inlining switched off? | Recognise simple shapes, fall back to a virtual table; discuss with the supervisor before fixing syntax. |
| Q3 | Multi-column IRI templates: own `TemplateUserIriClass` in this module? | Yes, if the supervisor agrees — keeps the inverse parse. |
| Q4 | Template placeholder syntax beyond `%n` / `%n+`: string length, regex pattern, percent-encoding. | — |
| Q5 | Map / enum / list / generic IRI classes: declarative syntax, or Java class reference? | Declarative for the engine's built-in kinds; Java reference only for custom classes. |
| Q6 | Parametrised literal classes: `@param` only for language tags, `xsd:date`, `xsd:dateTime` (+ directional language tags)? How to name base (non-canonical) classes? | `@` as proposed; base classes need a name. |
| Q7 | Constants as arguments of mapped terms: forbid? | Supervisor leans to forbid (constant can go to the source select). |
| Q8 | Blank nodes: scope of `_:b` labels (mapping, file, document); syntax for row-dependent blank nodes and their class. | — |
| Q9 | Functions, procedures, user datatypes, `SubsetLiteralClass`, IRI-class overlaps — in the language, and how? | Not covered by the note; needed for "fully exploit the engine". |
| Q10 | Several files and imports: textual inclusion vs separate configurations merged by `addService`. | One logical document (shared class namespace), import directive. |
| Q11 | Do mapping prefixes become the endpoint's predeclared query prefixes? | — |
| Q12 | Relation to R2RML: share an intermediate layer with the Phase 1 loader, or keep separate? | — |
| Q13 | Partially NULL multi-column terms: no triple? | As R2RML: no triple. |

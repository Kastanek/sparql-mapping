# TriG 1.2 → target: derivation

Source: [RDF 1.2 TriG](https://www.w3.org/TR/rdf12-trig/), W3C Working Draft
2026-11-26, section 4.5 (productions [1]–[41], terminals [43]–[68]; there is no
[42]). Production numbers below are the spec's. The productions are restated from
the spec's structure; check them against the spec text when the ANTLR grammar is
written.

How the target part of [`grammar.md`](grammar.md) was derived from TriG 1.2,
production by production. The lexical questions this raised are
[Q14](decisions/q14-class-names.md), [Q15](decisions/q15-selector-lexing.md) and
[Q16](decisions/q16-column-names.md).

## Production by production

Rule applied: drop everything that creates a term implicitly (a fresh blank node
the mapping could not tie to any row), add mapped terms wherever a term may
stand.

| # | Production | Verdict | Change |
| --- | --- | --- | --- |
| [1] | `trigDoc ::= (directive \| block)*` | replaced | The document level is ours ([Q1](decisions/q01-document-structure.md)). A target is `block+`. |
| [2] | `block ::= triplesOrGraph \| wrappedGraph \| triples2 \| "GRAPH" labelOrSubject wrappedGraph` | changed | `triples2` dropped. |
| [3] | `triplesOrGraph ::= labelOrSubject (wrappedGraph \| predicateObjectList '.') \| reifiedTriple predicateObjectList? '.'` | kept | — |
| [4] | `triples2 ::= blankNodePropertyList predicateObjectList? '.' \| collection predicateObjectList '.'` | **dropped** | Both alternatives start with an implicit term. |
| [5] | `wrappedGraph ::= '{' triplesBlock? '}'` | kept | — |
| [6] | `triplesBlock ::= triples ('.' triplesBlock?)?` | kept | — |
| [7] | `labelOrSubject ::= iri \| BlankNode` | changed | `BlankNode` → `BLANK_NODE_LABEL`, add `mappedTerm`. As a graph label only an IRI-valued term is allowed (semantic check, below). |
| [8]–[15] | directives | moved | Document level. |
| [16] | `triples ::= subject predicateObjectList \| blankNodePropertyList predicateObjectList? \| reifiedTriple predicateObjectList?` | changed | `blankNodePropertyList` alternative dropped. |
| [17] | `predicateObjectList` | kept | — |
| [18] | `objectList ::= object annotation (',' object annotation)*` | kept | — |
| [19] | `verb ::= predicate \| 'a'` | kept | — |
| [20] | `subject ::= iri \| BlankNode \| collection` | changed | `collection` dropped, `BlankNode` → `BLANK_NODE_LABEL`, add `mappedTerm`. |
| [21] | `predicate ::= iri` | changed | add `mappedTerm` (IRI class only). |
| [22] | `object ::= iri \| BlankNode \| collection \| blankNodePropertyList \| literal \| tripleTerm \| reifiedTriple` | changed | `collection`, `blankNodePropertyList` dropped, `BlankNode` → `BLANK_NODE_LABEL`, add `mappedTerm`. |
| [23]–[31] | literals, `iri`, `PrefixedName` | kept | Constant terms as in TriG. |
| [24] | `blankNodePropertyList ::= '[' predicateObjectList ']'` | **dropped** | Fresh blank node. |
| [25] | `collection ::= '(' object* ')'` | **dropped** | Fresh blank node per element. Also frees `(` after a name to start a mapped term unambiguously. |
| [32] | `BlankNode ::= BLANK_NODE_LABEL \| ANON` | changed | `ANON` (`[]`) dropped; only labels remain. |
| [33] | `reifier ::= '~' (iri \| BlankNode)?` | changed | The reifier term becomes **mandatory** (a bare `~` allocates a fresh blank node); add `mappedTerm`. |
| [34] | `reifiedTriple ::= '<<' rtSubject verb rtObject reifier? '>>'` | changed | `reifier` becomes **mandatory** (without one the reifier is a fresh blank node). |
| [35]–[36] | `rtSubject`, `rtObject` | changed | `BlankNode` → `BLANK_NODE_LABEL`, add `mappedTerm`. |
| [37] | `tripleTerm ::= '<<(' ttSubject verb ttObject ')>>'` | kept | Creates no term; the engine has `TripleTermClass`. |
| [38]–[39] | `ttSubject`, `ttObject` | changed | `BlankNode` → `BLANK_NODE_LABEL`, add `mappedTerm`. |
| [40] | `annotation ::= (reifier \| annotationBlock)*` | changed | `(reifier annotationBlock?)*` — an annotation block without a preceding reifier gets a fresh blank node. |
| [41] | `annotationBlock ::= '{\|' predicateObjectList '\|}'` | kept | — |
| [59] | `ANON` | **dropped** | — |
| other terminals | | kept | New terminals for mapped terms, below. |

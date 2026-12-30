# Mapping language — design workspace

Working area for designing the custom relational-to-RDF mapping language (thesis
Phase 2). Nothing here is final until it is recorded as decided in
[`decisions.md`](decisions.md); the Java code of this module follows the design,
not the other way round.

| File | Contents |
| ---- | -------- |
| [`inputs.md`](inputs.md) | What the design starts from: the assignment, the supervisor's Google Doc and e-mail, meeting notes, prior art (Ontop) |
| [`coverage.md`](coverage.md) | The design checked against the Google Doc, `r2r-mapping-example` and the production configurations |
| [`engine-analysis.md`](engine-analysis.md) | How the proposed constructs map onto the engine's `next` API, and what the engine offers that the proposal does not cover yet |
| [`MappingLanguage.g4`](../src/main/antlr4/cz/iocb/sparql/mapping/language/grammar/MappingLanguage.g4) | **The grammar** (ANTLR 4): the single source of the rules, each tagged new / changed / TriG and with the decisions it rests on |
| [`grammar.md`](grammar.md) | The grammar explained, section by section, and how its constructs map onto the engine |
| [`origins.md`](origins.md) | Where every construct comes from (TriG 1.2 production by production, Ontop, Virtuoso, SQL, the engine) and how it was changed |
| [`examples/`](examples/) | Example documents in the current draft; `examples/invalid/` holds documents the grammar must reject, `examples/rejected/` documents that parse but the loader must reject |
| [`decisions.md`](decisions.md) | Decision log: index of what is decided (D*n*) and what is open (Q*n*), with the current leaning — generated |
| [`decisions/`](decisions/) | One file per decision and open question: the text that is discussed and commented on |

## How we iterate

- Every decision and open question is a file `decisions/d<nn>-….md` /
  `q<nn>-….md` with a small front matter (`id`, `title`, `status`
  `decided`/`leaning`/`open`, `group`, `topic`, `depends`) and these sections, short:
  - *Context* — only if the options need it;
  - *Options* — a table of what was considered, with for and against;
  - *Proposal* (Q) or *Decision* (D) — the choice, with an example in a
    ` ```map ` block;
  - *Why* — the reasons that decided it;
  - *Still open* — only if anything is;
  - *History* — dated entries, oldest first, of where each step came from:
    the Google Doc (with its page), the supervisor's e-mail, a meeting,
    something I decided, asked or added, or a proposal not yet confirmed by
    anyone. The Google Doc is *Mapping Language* from the supervisor's last e-mail,
    with the pages of its PDF export; its entries carry 2026-12-05, when it entered
    the design.

  `build_view.py` warns when *Options*, the answer, *Why* or *History* is missing. When a
  question is settled, its file is replaced by a `D` file that links the
  discussion it came from (meeting, e-mail, review comment).
- One item is one question that can be answered on its own. `group` (Q only) says when: `now`, what
  the shape of the language rests on; `second`, what can wait until the first group is settled;
  `details`, details of the notation. The page and `decisions.md` show the groups in this order.
  Inside a group the items go by `order`, where they have one, then by number.
- Numbers never change and are never used again. An item merged into another one loses its file,
  and `merged: Q15` in the other says where it went; `split-from: Q2` says what a new item was a
  part of. The index lists both.
- `depends` names what the answer rests on; the build fails on a cycle.
- The front matter also carries `question` (Q only, one line), `summary`
  (the decision or proposal, one line) and `origin`, the kinds of source in
  *History* (`google-doc`, `email`, `meeting`, `me`, `proposal`); keep them short,
  they are what the overview shows.
- Grammar rules in `MappingLanguage.g4` carry a comment line above them,
  `// new|changed|trig · D… Q… · note`; the build checks that the referenced
  decisions exist. A `// ===== Title =====` banner starts a section, explained by
  the `## Title` of `grammar.md`.
- Every rule of the grammar belongs to an entry of `origins.md`; the build warns of one that
  does not. The form of an entry is described in a comment at the top of that file.
- `mvn test` (`MappingLanguageGrammarTest`) parses every `examples/*.map`, which
  must pass, and every `examples/invalid/*.map`, which must fail. Every
  `examples/rejected/*.map` must parse and state in an `# Expected:` line the
  diagnostic the loader is to give: it breaks a rule the grammar cannot check.
- Review happens in the pull request: comments go to the lines of the
  `decisions/` files.
- Example mapping documents go to `examples/` as soon as there is syntax to write
  them in; the programmatic configurations of `r2r-mapping-example` and the
  production configurations of `repos/server/config` are the coverage targets
  they are checked against.

## Local view

```bash
python3 mapping-language/design/tools/build_view.py --open
```

Regenerates `decisions.md` and writes `mapping-language/target/design-view/index.html`
(not committed): the decisions in their groups, the grammar as railroad
diagrams linked to the decisions, the examples with syntax colouring linked to the
grammar, a playground and the origins of every construct. The other files here open in a
side panel from the links that point at them, `inputs.md` from *Inputs* at the top. Needs `pandoc`, a JDK and Maven, not the engine.

The playground runs the real parser: `build_view.py` has ANTLR generate it from
`MappingLanguage.g4` for JavaScript (`tools/pom.xml`) and inlines it with the ANTLR
runtime from `tools/vendor/`. It accepts exactly what the Java parser accepts,
placeholders included. Beyond the grammar it checks
prefixes, class names and column counts (`tools/playground.js`). The grammar page
shows whether the files in `examples/` still pass.

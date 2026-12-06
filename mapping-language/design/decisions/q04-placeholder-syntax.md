---
id: Q4
title: Template placeholders
status: leaning
topic: iri
depends: Q3
question: What can a template placeholder express?
summary: "`{c}`, `{c%6}` exact, `{c%6+}` minimal width; regex as `PATTERN`; no encoding."
---

## Proposal

| Written | Meaning | Engine |
| --- | --- | --- |
| `{id}` | the value as is | length 0 |
| `{id%6}` | exactly 6 characters, zero-padded | length 6 |
| `{id%6+}` | at least 6, zero-padded | length −6 |
| `(code varchar PATTERN "[A-Z]+")` | allowed values | pattern |
| `{id->t(a, b)}` | look the value up in a table | `MapUserIriClass` |

- A template is an IRI `<…/{id}>` or a prefixed name `ex:person/{id}`.
- No percent-encoding: the engine inserts the value as is; `PATTERN` keeps it IRI-safe.

---
id: Q8
title: Blank nodes and segments
status: leaning
topic: bnodes
depends: D3, D7, Q10
question: What do `_:x` and row-dependent blank nodes mean, and who picks their segments?
summary: "`_:x` is one node, `_:x(col)` one per value; each label gets its own segment."
---

## Engine model

- A blank node is a pair *(segment, value)*; equal iff both are equal.
- Mapping class: `Int/StrBlankNodeInSegmentClass(seg)`, value from one column.
- Same segment: mappings join on the value. Different: disjoint.
- Reusing a segment by accident silently merges unrelated nodes.

| Segment | Taken by |
| --- | --- |
| `Integer.MIN_VALUE` | `BNODE()` |
| `MIN_VALUE+1`, … | procedure results |
| `-1`, `-2`, … per query | `SERVICE`, `CONSTRUCT` templates |
| `0 … MAX_VALUE` | free for mappings |

## Proposal

| Written | Meaning | Engine |
| --- | --- | --- |
| `_:dataset` | one node for all rows | `ConstantBlankNodeMapping`, value 0 |
| `_:addr(ssn)` | one node per value | `ParametrisedBlankNodeMapping` |

- A label's scope is the whole document, over all files.
- Each label gets one non-negative segment.
- Int or string class follows the column's SQL type.
- One label, one shape: the same arity and type everywhere, else an error.

## Still open

| Question | Options |
| --- | --- |
| How are segments numbered? | order of appearance · alphabetical · hash of the label |
| What does `_:x(a, b)` become? | values concatenated into a string · a new class |

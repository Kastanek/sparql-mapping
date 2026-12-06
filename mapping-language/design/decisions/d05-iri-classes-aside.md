---
id: D5
title: IRI classes declared separately
status: decided
topic: structure
depends: D1
summary: IRI classes are declared on their own, not inline in mappings.
---

## Decision

An IRI class is a statement of its own; mappings only refer to it by name.

## Why

- Meeting notes: "only IRI classes aside".
- Classes are disjoint unless declared otherwise, so they are best checked together.

Section or convention: [Q1](q01-document-structure.md).

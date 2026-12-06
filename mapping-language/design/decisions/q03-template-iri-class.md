---
id: Q3
title: IRIs from several columns
status: leaning
topic: iri
depends: D3
question: What engine class backs a template with several placeholders, `…/{a}/{b}`?
summary: A new `TemplateUserIriClass` in this module, keeping the inverse parse.
---

## Context

- The engine has no multi-column template class.
- `GenericUserIriClass` would need an SQL function in the database.
- `UserIriClass` is non-sealed, so a new class can live in this module.

## Proposal

- Add `TemplateUserIriClass`, if the supervisor agrees.
- It must also implement `fromOrderColumns` / `getOrderTable`.

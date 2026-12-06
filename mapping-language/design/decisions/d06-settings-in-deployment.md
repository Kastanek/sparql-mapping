---
id: D6
title: Settings stay in the deployment
status: decided
topic: scope
summary: Engine and service settings live in `context.xml`, not in the language.
---

## Decision

No engine or service settings in mapping documents.

## Why

Engine `next` moved them to `EngineSettings` / `ServletSettings`, read from the
JNDI resource attributes.

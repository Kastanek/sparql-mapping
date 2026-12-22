---
id: D6
title: Settings stay in the deployment
status: decided
topic: scope
summary: Engine and service settings live in `context.xml`, not in the language.
origin: proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Settings in the mapping document | one file | one mapping cannot run with test and production settings |
| **Settings in the deployment** | as the engine reads them | two places |

## Decision

No engine or service settings in mapping documents.

## Why

Engine `next` reads `EngineSettings` / `ServletSettings` from the attributes of
the JNDI resource in `context.xml`; the mapping says what the data means, the
deployment how it is served.

## History

- 2026-12-05 · Proposed from the engine analysis: engine `next` reads `EngineSettings` / `ServletSettings` from the JNDI resource. Recorded as decided when I set up the design workspace; not yet confirmed by the supervisor.

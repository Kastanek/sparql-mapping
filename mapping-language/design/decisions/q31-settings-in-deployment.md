---
id: Q31
title: Settings stay in the deployment
status: leaning
group: second
merged: D6
topic: scope
question: Does a mapping document hold settings of the engine and the service?
summary: No, they stay in the deployment (`context.xml`).
origin: proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| Settings in the mapping document | one file | one mapping cannot run with test and production settings |
| **Settings in the deployment** | as the engine reads them | two places |

## Proposal

No engine or service settings in mapping documents.

## Why

Engine `next` reads `EngineSettings` / `ServletSettings` from the attributes of
the JNDI resource in `context.xml`; the mapping says what the data means, the
deployment how it is served.

## History

- 2026-12-05 · Proposed from the engine analysis: engine `next` reads `EngineSettings` / `ServletSettings` from the JNDI resource. Recorded as decided (D6) when I set up the design workspace; not yet confirmed by the supervisor.
- 2026-12-26 · Back to a proposal after the fourth review of the PR, as nobody has confirmed it. Formerly D6.

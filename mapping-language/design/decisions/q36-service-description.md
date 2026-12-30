---
id: Q36
title: Service description
status: open
group: second
topic: scope
depends: Q11, Q31
question: Who adds the service description of the endpoint, the loader or the deployment?
summary: —
origin: proposal
---

## Context

A SPARQL service describes itself: the language it supports, its formats, functions and
procedures. In Java the configuration asks for it. `IdsmConfiguration` does three things:

- it gives the constructor the IRI of the graph for the description;
- it calls `addBasicServiceDescription()`, which adds the quads. The method needs the IRI of the
  service, and describes only the functions and procedures added before the call;
- it adds two quads for each prefix offered to queries ([Q11](q11-endpoint-prefixes.md)).

## Options

| Option | For | Against |
| --- | --- | --- |
| The loader adds it, as its last step | nothing to write; all functions and procedures are there | the IRI of the graph has to come from somewhere, the document has no place for it |
| The deployment asks for it | the IRI of the service is there too ([Q31](q31-settings-in-deployment.md)) | a setting that does not exist yet |

## Still open

- Which of the two it is, and where the IRI of the graph is given.
- Whether the prefixes are described too, as in `IdsmConfiguration`.

## History

- 2026-12-26 · Named in [coverage](../coverage.md) as a gap without a proposal.
- 2026-12-30 · Made an item after the fifth review of the PR, so that it can be commented on.

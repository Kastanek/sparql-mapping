---
id: Q28
title: The default graph
status: leaning
group: now
order: 11
topic: sources
depends: D2
question: Is a triple mapped in `GRAPH g { … }` also in the default graph?
summary: Yes, the default graph is the union of all graphs, as the engine has it by default. A setting to switch it off does not exist yet.
origin: proposal
---

## Options

| Option | For | Against |
| --- | --- | --- |
| As in TriG: only what is written outside `GRAPH` | the document reads as TriG | a query without `GRAPH` finds nothing of a mapping that uses named graphs |
| **The union of all graphs** | the engine's default; queries need not know the graphs | differs from TriG |

## Proposal

```map
MAPPING TARGET GRAPH ex:hr { ex:person(id) a ex:Person . } SOURCE hr.people
# SELECT * { ?p a ex:Person }                    finds it
# SELECT * { GRAPH ex:hr { ?p a ex:Person } }    finds it
```

- The loader passes `autoAddToDefaultGraph = true` to the constructor of the configuration.
- A triple whose graph is NULL is in no graph, so not in the default one either; the
  loader adds the condition ([Q13](q13-partial-null.md)).
- A triple mapped into two named graphs is in the union twice
  ([Q29](q29-duplicate-triples.md)).

Nothing can switch the union off today. In the engine it is an argument of the constructor only:
it decides for each mapping as it is added, and the R2RML loader of Phase 1 passes `false`. No
engine or service setting has this name.

A setting would have to be made. It would belong to the deployment
([Q31](q31-settings-in-deployment.md)), as an attribute of the JNDI resource, and the factory that
creates the configuration from a document would read it, before the first mapping is added. The
engine's `SparqlDatabaseConfigurationFactory` cannot do it: it applies the attributes after the
configuration is built.

## Why

The production configurations and `r2r-mapping-example` use the engine's default, the
union. SPARQL leaves the default graph of a dataset to the service.

## Still open

Whether the departure from TriG is acceptable, and whether the setting is worth making. The
supervisor's call.

## History

- 2026-12-26 · Proposed after the review of the PR: the design did not say it.
- 2026-12-30 · Proposed after the fifth review of the PR: switching the union off is no ready option, the engine has only an argument of a constructor; what a setting would need.

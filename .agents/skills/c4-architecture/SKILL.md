---
name: c4-architecture
description: Document or update software architecture with the C4 model as Mermaid diagrams in Markdown. Use when asked for an architecture diagram, C4 diagram, system context, container, component, dynamic or deployment view, or to document or visualize the architecture of hopps or one of its services.
---

# C4 architecture documentation

Write architecture docs as code: Markdown files with Mermaid C4 diagrams, which GitHub renders. Read the code first;
every element and relationship in a diagram must exist in the code, the config or an accepted decision. Mark planned
parts as planned.

## Where things go

- One folder per topic under `architecture/`, e.g. `architecture/hoppler/`.
- `README.md` in that folder: goal, scope, quality goals, constraints, links to the views and decisions
  (an arc42-lite frame: only the sections that have content).
- One view per file, named after its level:
  - `c4-context.md`: the system, its users and the external systems. Always.
  - `c4-containers.md`: deployable units and data stores. Always.
  - `c4-components-<container>.md`: inside one container. Only where it helps.
  - `c4-dynamic-<flow>.md`: numbered steps of one important flow. Only for flows that are not obvious.
  - `c4-deployment.md`: nodes and environments. Only when the deployment is settled.
- Decisions go to `decisions/NNNN-short-title.md` in MADR format (see below). Never rewrite an accepted decision:
  add a new one with status "supersedes NNNN".

## Diagram rules

- Use Mermaid C4 blocks: `C4Context`, `C4Container`, `C4Component`, `C4Dynamic`, `C4Deployment`.
- Every diagram has a `title`.
- Every element has a name, a technology (containers and components) and a description under ~50 characters.
- Aliases are descriptive (`org`, `chatbot`, `regioai`), never `a`, `b`, `c1`.
- Arrows point one way, from the caller to the callee. Label them with a verb and the protocol:
  `Rel(chatbot, org, "Calls tools", "MCP over HTTPS")`.
- At most about 20 elements per diagram. Split by boundary or by flow before it gets crowded.
- Planned elements carry `(planned)` in the description, so readers can tell what exists today.
- Below each diagram: one short paragraph on what to take away, then a table of elements only where the diagram
  cannot carry the detail.

## Decision records (MADR)

```markdown
# NNNN Title as a decision

- Status: proposed | accepted | superseded by NNNN
- Date: YYYY-MM-DD

## Context
What forces the decision, in a few sentences.

## Decision
What we do.

## Consequences
What becomes easier, what becomes harder, what we must watch.

## Alternatives considered
Each option in one or two lines with why it lost.
```

## hopps rules

- The repository is public: no customer names, personal data, API keys, tenant ids or internal URLs.
- Technical docs are in English (American spelling).
- When a view changes because the code changed, update it in the same pull request.

## Common mistakes

- Mixing levels in one diagram (a database table next to a whole system).
- Showing libraries or classes as containers. A container runs or stores data on its own.
- Two-way arrows or unlabeled arrows.
- Drawing the wished-for architecture without marking what is planned.

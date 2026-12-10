---
name: c4-architecture
description: Document or update software architecture with the C4 model as Mermaid diagrams in Markdown. Use when asked for an architecture diagram, C4 diagram, system context, container, component, dynamic or deployment view, or to document or visualize the architecture of hopps or one of its services.
---

# C4 architecture documentation

Write architecture docs as code: Markdown files with Mermaid C4 diagrams, which GitHub renders. Read the code first;
every element and relationship in a diagram must exist in the code, the config or an accepted decision. Mark planned
parts as planned.

## Where things go

- **Architecture:** one file per topic, `architecture/<topic>/architecture.md`, e.g. `architecture/hoppler/architecture.md`.
  Sections in this order, only those that have content:
  1. A short intro and a link to the spec.
  2. `## System context` (flowchart). Always.
  3. `## Containers` (flowchart with the system as boundary). Always.
  4. `## Components of <container>` (flowchart with the container as boundary). Only where it helps.
  5. `## Message flow` or similar: one Mermaid `flowchart` for the main decision path.
  6. `## Sequence: <flow>`: Mermaid `sequenceDiagram` for flows that are not obvious.
  7. `## Deployment` (flowchart, hosts as boundaries). Only when the deployment is settled.
- **Spec:** `specs/<topic>/README.md`: goals and scope, phases, quality goals, constraints, open questions, a link to
  the architecture and the ADR index. Requirements and plans go here, not into the architecture file.
- **ADRs:** `architecture/<topic>/adr/NNNN-short-title.md`, next to `architecture.md`, in MADR format (see below). Never rewrite an accepted decision:
  add a new one with status "supersedes NNNN".

## Diagram rules

Use C4 levels for thinking, but draw them as Mermaid `flowchart` (structure) and `sequenceDiagram` (order). Do not
use Mermaid's `C4Context`/`C4Container`/`C4Component`/`C4Dynamic` blocks: their layout overlaps labels and is hard to read.

| Element | Mermaid | Style |
| --- | --- | --- |
| Our part (system, container, component) | `id["Name<br/>type · what it does"]` | `own` |
| External system or person | same | `ext` (dashed blue) |
| Data store | `id[("Name<br/>type")]` | `own` or `ext` |
| Boundary (system, container, package) | `subgraph id["Name · type"]` | `style id stroke-dasharray:2 2` |
| Call or data flow | `a -->\|"verb"\| b` | solid |
| Implements, configures | `a -.->\|"verb"\| b` | dashed |

End every `flowchart` with:

```
classDef own stroke-width:1.5px
classDef ext stroke:#3b82f6,stroke-width:1.5px,stroke-dasharray:5 3
```

- One sentence above each diagram states the question it answers.
- Never set fill or text colors and no `%%{init}%%`: GitHub dark mode and IDE previews force their own text color.
- At most about 9 boxes per diagram; split by boundary or flow before it gets crowded.
- Every box: name, then type and a short job (under ~40 characters). Planned parts say `planned`.
- Every arrow has a verb and points one way, from caller to callee. Protocol after a `·` if it matters.
- Aliases are descriptive (`org`, `chatbot`, `regioai`), never `a`, `b`, `c1`.
- `flowchart LR` across systems, `TB` for layers. Declare boxes in reading order.
- Sequences: participants left to right in call order, `->>` for calls, `-->>` for answers, `autonumber`.
- Wrap labels in `"..."`; avoid unescaped `{}` and quotes inside them.
- Below each diagram: one short paragraph on what to take away, then a table only where the diagram cannot carry the
  detail.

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

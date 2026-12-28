# Hoppler spec

Hoppler is the AI assistant in the hopps app and on the website. It answers questions about hopps and takes reports to
the hopps team.

Status: **planned**. The chatbot service it builds on is in draft PR
[#949](https://github.com/hopps-app/hopps/pull/949). Issues: epic [#936](https://github.com/hopps-app/hopps/issues/936),
[#938](https://github.com/hopps-app/hopps/issues/938) (answer questions),
[#939](https://github.com/hopps-app/hopps/issues/939) (reports),
[#940](https://github.com/hopps-app/hopps/issues/940) (questions to the team),
[#941](https://github.com/hopps-app/hopps/issues/941) (team view).

## Goals and scope

| Phase | Capability | Issues |
| --- | --- | --- |
| 1 | Answer questions in the SPA and on the website from a curated FAQ and knowledge articles only | #938 |
| 2 | In report mode Hoppler writes and stores reports (bug, feature, complaint, open question) itself; team view "Meldungen" in the admin app, where the team keeps or deletes them; answers to open questions are stored with the report, shown in the hopps app later | #939, #940, #941 |

Out of scope for now: merging the WhatsApp receipt bot into Hoppler. Both live in the same service but stay separate
flows until that is decided.

## Quality goals

1. **Correctness over fluency.** FAQ answers are sent verbatim from the file. Explanations use only the bundled guides.
   When Hoppler does not know, it says so.
2. **No data access.** The chat never reads data of the Vereine or reports; org is only asked for the caller's own
   Verein, with the caller's token.
3. **The team decides about reports.** Hoppler writes reports only in report mode, as a draft the person confirms before it is
   sent; the team keeps or deletes them.
4. **Data protection.** Processing stays in the EU. No internal team data reaches the chat.
5. **Self-hostable.** Everything runs from the existing Compose and Helm setups with plain environment variables.

## Constraints

- Language model: RegioAI through its OpenAI-compatible API (`/chat/completions`, `/models`). It has no embeddings
  endpoint. Its own `memory` and `server_tools` options are not used. See [0002](../../architecture/hoppler/adr/0002-regioai-as-llm-provider.md).
- Backend stack: Java 21, Quarkus, LangChain4j. Login: Keycloak (OIDC).
- German and English.
- The repository is public: the FAQ and guides for Hoppler must not contain internal information.

## Model use by phase

| Phase | Model calls | Tools |
| --- | --- | --- |
| 1 | `IntentRouter` (structured output), `HopplerAssistant` (streamed explanation) | None |
| 2 | Additionally `ReportWriter` (structured output), only in report mode | None |

## Architecture and plan

- Diagrams, message flow and sequences: [architecture/hoppler/architecture.md](../../architecture/hoppler/architecture.md)
- How it is built: [plan.md](plan.md), tables: [data-model.md](data-model.md), order of work: [tasks.md](tasks.md)
- How hopps works from the user's point of view, step by step with the real button names: [user-journeys.md](user-journeys.md)

## Architecture decision records

| # | Decision | Status |
| --- | --- | --- |
| [0001](../../architecture/hoppler/adr/0001-hoppler-in-chatbot-service.md) | Build Hoppler in the chatbot service | accepted |
| [0002](../../architecture/hoppler/adr/0002-regioai-as-llm-provider.md) | RegioAI as the language model provider | accepted |
| [0003](../../architecture/hoppler/adr/0003-faq-answers-verbatim.md) | FAQ answers are sent verbatim | accepted, mechanism superseded by 0006 |
| [0004](../../architecture/hoppler/adr/0004-conversation-memory.md) | Conversation memory: Postgres first, Hindsight under evaluation | proposed |
| [0005](../../architecture/hoppler/adr/0005-own-agent-loop.md) | Own agent loop instead of an agent framework | accepted |
| [0006](../../architecture/hoppler/adr/0006-intent-router-picks-faq-and-articles.md) | An intent router picks the FAQ and the articles, not a tool call | accepted |
| [0007](../../architecture/hoppler/adr/0007-faq-in-the-database.md) | The FAQ lives in the database | accepted |
| [0008](../../architecture/hoppler/adr/0008-similar-faq-entries-with-local-embeddings.md) | Similar FAQ entries with a local embedding model and pgvector | accepted |

## Open questions

- Structured output for router and report writer. Spike (`dev/regioai_spike.py`, model `deepseek-v41-flash`): plain
  chat, streaming and the `tools` parameter work. `response_format` with a JSON schema returns HTTP 200 but the schema
  is not enforced (`{"route":"faq","id":"f1"}` instead of the requested fields), so use JSON in the prompt plus
  validation (T003). A one-line prompt reports about 1000 prompt tokens, so check what RegioAI adds to requests.
- Retention. Decided: transcripts 30 days after the last message, question log 12 months, reports 12 months after
  "erledigt", answered questions 90 days after the answer, screenshots with their report, open reports kept (plan 2.6).
  The privacy text of hopps (`datenschutz`) has to name these periods.
- Who checks the "Meldungen" page regularly. There is no notification by design, so it needs a clear owner.
- Deployment details for hopps.cloud; a deployment view follows once they are settled.

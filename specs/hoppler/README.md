# Hoppler spec

Hoppler is the help chat in the hopps app and on the website. It answers questions about hopps and takes reports to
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
| 2 | Draft reports (bug, feature, complaint, open question) and submit them after the person confirms; team view "Meldungen" in the admin app; answers to open questions by e-mail | #939, #940, #941 |

Out of scope for now: merging the WhatsApp receipt bot into Hoppler. Both live in the same service but stay separate
flows until that is decided.

## Quality goals

1. **Correctness over fluency.** FAQ answers are sent verbatim from the file. Explanations use only the bundled guides.
   When Hoppler does not know, it says so.
2. **No data access.** The chat never reads data of the Vereine or reports; org is only asked for the caller's own
   Verein, with the caller's token.
3. **No reports without confirmation.** The model only drafts; the person checks and confirms before anything is sent.
4. **Data protection.** Processing stays in the EU. No internal team data reaches the chat.
5. **Self-hostable.** Everything runs from the existing Compose and Helm setups with plain environment variables.

## Constraints

- Language model: RegioAI through its OpenAI-compatible API (`/chat/completions`, `/models`). It has no embeddings
  endpoint. Its own `memory` and `server_tools` options are not used. See [0002](../../architecture/hoppler/adr/0002-regioai-as-llm-provider.md).
- Backend stack: Java 21, Quarkus, LangChain4j. Login: Keycloak (OIDC).
- German first; English and Ukrainian follow.
- The repository is public: the FAQ and guides for Hoppler must not contain internal information.

## Model use by phase

| Phase | Model calls | Tools |
| --- | --- | --- |
| 1 | `IntentRouter` (structured output), `HopplerAssistant` (streamed explanation) | None |
| 2 | Additionally `ReportDrafter` (structured output); the person confirms every report | None |

## Architecture

Diagrams, message flow and sequences: [architecture/hoppler/architecture.md](../../architecture/hoppler/architecture.md).

## Architecture decision records

| # | Decision | Status |
| --- | --- | --- |
| [0001](../../architecture/hoppler/adr/0001-hoppler-in-chatbot-service.md) | Build Hoppler in the chatbot service | accepted |
| [0002](../../architecture/hoppler/adr/0002-regioai-as-llm-provider.md) | RegioAI as the language model provider | accepted |
| [0003](../../architecture/hoppler/adr/0003-faq-answers-verbatim.md) | FAQ answers are sent verbatim | accepted, mechanism superseded by 0006 |
| [0004](../../architecture/hoppler/adr/0004-conversation-memory.md) | Conversation memory: Postgres first, Hindsight under evaluation | proposed |
| [0005](../../architecture/hoppler/adr/0005-own-agent-loop.md) | Own agent loop instead of an agent framework | accepted |
| [0006](../../architecture/hoppler/adr/0006-intent-router-picks-faq-and-articles.md) | An intent router picks the FAQ and the articles, not a tool call | accepted |

## Open questions

- Whether RegioAI supports structured output (`response_format` JSON schema) for router and drafter. Verified with
  the first API call; otherwise JSON in the prompt plus validation.
- How the Hoppler chat steps sit next to the existing `ChatService` of #949 (extend it or a separate class).
- Retention, German address form in free answers, mail sender, owner of the admin page: open points O1 to O4 of the
  implementation plan.
- Deployment details for hopps.cloud; a deployment view follows once they are settled.

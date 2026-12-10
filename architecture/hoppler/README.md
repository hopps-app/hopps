# Hoppler architecture

Hoppler is the assistant inside hopps. It answers questions about hopps, takes reports to the hopps team, and later
acts in hopps on behalf of the logged-in user. It is one agent behind every channel: the SPA first, then the website
and, later, WhatsApp.

Status: **planned**. The chatbot service it builds on is in draft PR
[#949](https://github.com/hopps-app/hopps/pull/949). Issues: epic [#936](https://github.com/hopps-app/hopps/issues/936),
[#938](https://github.com/hopps-app/hopps/issues/938) (answer questions),
[#939](https://github.com/hopps-app/hopps/issues/939) (reports),
[#940](https://github.com/hopps-app/hopps/issues/940) (questions to the team),
[#941](https://github.com/hopps-app/hopps/issues/941) (team view).

## Goals and scope

| Phase | Capability | Issues |
| --- | --- | --- |
| 1 | Answer questions in the SPA from a curated FAQ and feature guides only | #938 |
| 2 | Draft reports (bug, wish, complaint, open question) and send them after the user confirms; team view; website widget | #939, #940, #941 |
| 3 | Read and change data in hopps through MCP tools, as the logged-in user | not filed yet |

Out of scope for now: merging the WhatsApp receipt bot into Hoppler. Both live in the same service but stay separate
flows until that is decided.

## Quality goals

1. **Correctness over fluency.** FAQ answers are sent verbatim from the file. Explanations use only the bundled guides.
   When Hoppler does not know, it says so.
2. **Least privilege.** Hoppler never does more than the user could do in the SPA. Permissions are enforced by org, not
   by the prompt.
3. **No surprise writes.** Every change to data needs the user's explicit confirmation.
4. **Data protection.** Processing stays in the EU. No internal team data reaches the chat.
5. **Self-hostable.** Everything runs from the existing Compose and Helm setups with plain environment variables.

## Constraints

- Language model: RegioAI through its OpenAI-compatible API (`/chat/completions`, `/models`). It has no embeddings
  endpoint. Its own `memory` and `server_tools` options are not used. See [0002](decisions/0002-regioai-as-llm-provider.md).
- Backend stack: Java 21, Quarkus, LangChain4j. Login: Keycloak (OIDC).
- German first; English and Ukrainian follow.
- The repository is public: the FAQ and guides for Hoppler must not contain internal information.

## Views

- [System context](c4-context.md)
- [Containers](c4-containers.md)
- [Components of the Hoppler service](c4-components-hoppler.md)
- [Flow: question answered from the FAQ](c4-dynamic-faq-answer.md)
- [Flow: action with confirmation](c4-dynamic-confirmed-action.md)

## Decisions

| # | Decision | Status |
| --- | --- | --- |
| [0001](decisions/0001-hoppler-in-chatbot-service.md) | Build Hoppler in the chatbot service | accepted |
| [0002](decisions/0002-regioai-as-llm-provider.md) | RegioAI as the language model provider | accepted |
| [0003](decisions/0003-mcp-server-in-org.md) | MCP server in org, MCP client in Hoppler | accepted |
| [0004](decisions/0004-faq-answers-verbatim.md) | FAQ answers are sent verbatim | accepted |
| [0005](decisions/0005-conversation-memory.md) | Conversation memory: Postgres first, Hindsight under evaluation | proposed |
| [0006](decisions/0006-own-agent-loop.md) | Own agent loop instead of an agent framework | accepted |

## Open questions

- Where reports from #939 to #941 are stored (planned: org service). Decided before Phase 2.
- Whether RegioAI passes our `tools` parameter through for every model. Verified with the first API call.
- Deployment details for hopps.cloud; a deployment view follows once they are settled.

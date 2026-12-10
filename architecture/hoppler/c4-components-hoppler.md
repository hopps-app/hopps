# Components of the Hoppler service

```mermaid
C4Component
  title Components of the Hoppler service

  Container(spa, "SPA", "React", "Hoppler chat panel")
  System_Ext(whatsapp, "WhatsApp Cloud API", "Messaging")

  Container_Boundary(chatbot, "Hoppler service") {
    Component(web, "Web channel", "JAX-RS, OIDC", "POST /hoppler/messages (planned)")
    Component(wa, "WhatsApp channel", "JAX-RS", "Webhook, signature check")
    Component(chat, "ChatService", "CDI bean", "One entry for all channels")
    Component(knowledge, "Knowledge files", "YAML, Markdown", "FAQ and guides (planned)")
    Component(local, "Local tools", "Java", "answer_faq, explain (planned)")
    Component(agent, "Agent loop", "LangChain4j AI service", "Plans, calls tools (planned)")
    Component(memory, "Chat memory store", "LangChain4j", "Per conversation (planned)")
    Component(mcp, "MCP client", "LangChain4j MCP", "Org tools, user token (planned)")
    Component(guard, "Guardrails", "Java", "Confirmation, audit log (planned)")
  }

  ContainerDb(db, "Postgres", "PostgreSQL 16", "Chat memory")
  Container(org, "org service", "Quarkus", "Business data, roles, MCP server")
  System_Ext(regioai, "RegioAI", "Language model")

  Rel(spa, web, "Sends message", "JSON/HTTPS")
  Rel(whatsapp, wa, "Delivers message", "Webhook")
  Rel(web, chat, "Passes message")
  Rel(wa, chat, "Passes message")
  Rel(chat, agent, "Hands over free text")
  Rel(agent, regioai, "Completes chat", "HTTPS")
  Rel(agent, local, "Calls")
  Rel(local, knowledge, "Reads")
  Rel(agent, guard, "Routes write tools through")
  Rel(guard, mcp, "Calls after confirmation")
  Rel(mcp, org, "Calls tools", "MCP over HTTPS")
  Rel(agent, memory, "Loads and stores")
  Rel(memory, db, "Persists", "JDBC")

  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

The model decides which tool to call; the service decides whether the call may run. Read-only tools run directly,
tools that change data go through the guardrails and wait for the user's confirmation.

| Component | Responsibility |
| --- | --- |
| Web channel | Validates the Keycloak token, keeps it for the MCP calls of this request, one conversation id per browser session. A public, rate-limited variant follows for the website. |
| WhatsApp channel | Exists in #949: webhook, signature check, media download. Stays a separate flow for now. |
| ChatService | Exists in #949: channel-neutral entry. Commands and attachments are handled before the model is involved. |
| Agent loop | LangChain4j AI service with tools. Pinned RegioAI model, low temperature. Replaces the current `HoppsAssistant` prompt for Hoppler. |
| Local tools | `answer_faq(id)` returns the FAQ text verbatim ([0004](decisions/0004-faq-answers-verbatim.md)); `explain(topic)` returns the matching guide text for the model to explain. |
| Knowledge files | `faq.yaml` and `guides/*.md`, derived from `docs/wissensdatenbank/` without internal information, bundled at build time. |
| Guardrails | Holds a write tool call until the user confirms it, then executes it. Logs every tool call with user, tool, arguments and result. |
| MCP client | Connects to org's MCP server and forwards the user's token on each call. |
| Chat memory store | Replaces the in-memory window from #949, so conversations survive restarts and multiple instances ([0005](decisions/0005-conversation-memory.md)). |

## Tools by phase

| Tool | Phase | Kind | Confirmation |
| --- | --- | --- | --- |
| `answer_faq` | 1 | Local, read | No |
| `explain` | 1 | Local, read | No |
| `draft_report`, `ask_team` | 2 | Org, write | Yes |
| Org reads (find receipt, list transactions) | 3 | MCP, read | No |
| Org writes (book, create bommel, upload receipt) | 3 | MCP, write | Yes |

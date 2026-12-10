# Containers

```mermaid
C4Container
  title Containers of hopps relevant to Hoppler

  Person(treasurer, "Treasurer", "Logged-in user")
  Person(team, "hopps team", "Reviews reports")

  System_Boundary(hopps, "hopps") {
    Container(spa, "SPA", "React, Vite", "Web app with the Hoppler chat panel")
    Container(admin, "Admin app", "React", "Team view for reports (planned)")
    Container(chatbot, "Hoppler service", "Quarkus, LangChain4j", "Agent: channels, tools, guardrails")
    Container(org, "org service", "Quarkus", "Vereine, members, receipts, roles; MCP server (planned)")
    ContainerDb(db, "Postgres", "PostgreSQL 16", "org data, reports and chat memory (planned)")
    Container(docai, "Document AI", "Quarkus", "Receipt analysis")
  }

  System_Ext(keycloak, "Keycloak", "OIDC")
  System_Ext(regioai, "RegioAI", "Language model")
  System_Ext(whatsapp, "WhatsApp Cloud API", "Messaging")

  Rel(treasurer, spa, "Chats", "HTTPS")
  Rel(team, admin, "Reviews reports", "HTTPS")
  Rel(spa, chatbot, "Sends messages with user token", "JSON/HTTPS")
  Rel(spa, org, "Uses hopps", "JSON/HTTPS")
  Rel(admin, org, "Reads reports", "JSON/HTTPS")
  Rel(whatsapp, chatbot, "Delivers messages", "Webhook")
  Rel(chatbot, regioai, "Completes chats with tools", "HTTPS")
  Rel(chatbot, org, "Calls tools as the user", "MCP over HTTPS")
  Rel(chatbot, keycloak, "Validates tokens", "OIDC")
  Rel(org, db, "Reads and writes", "JDBC")
  Rel(org, docai, "Analyzes receipts", "HTTPS")

  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

The Hoppler service is the chatbot service from [#949](https://github.com/hopps-app/hopps/pull/949). It owns no
business data: everything about Vereine, receipts and permissions stays in org, and Hoppler reaches it through MCP tools
with the user's own token ([0003](decisions/0003-mcp-server-in-org.md)).

What exists today (in #949) and what is new:

| Container | Today | New for Hoppler |
| --- | --- | --- |
| Hoppler service | WhatsApp webhook, debug chat, `ChatService`, free-text assistant, internal API to org | Web channel with Keycloak login, agent loop, tools, guardrails, persistent memory |
| org service | REST API, roles, `/internal/whatsapp/*` for the chatbot | MCP server exposing selected use cases as tools; reports (Phase 2) |
| SPA | Everything except the chat | Hoppler chat panel |
| Admin app | Admin of Vereine | Team view for reports (Phase 2) |

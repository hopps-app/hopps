# System context

```mermaid
C4Context
  title System context of hopps with Hoppler

  Person(treasurer, "Treasurer", "Member of a Verein using hopps")
  Person(visitor, "Website visitor", "Not logged in (planned)")
  Person(team, "hopps team", "Handles reports and questions")

  System(hopps, "hopps", "Accounting for Vereine, with Hoppler as assistant")

  System_Ext(keycloak, "Keycloak", "Login (OIDC)")
  System_Ext(regioai, "RegioAI", "Language model, OpenAI-compatible API")
  System_Ext(whatsapp, "WhatsApp Cloud API", "Meta messaging platform")
  System_Ext(azure, "Azure Document Intelligence", "Reads receipts")

  Rel(treasurer, hopps, "Uses, chats with Hoppler", "HTTPS")
  Rel(treasurer, whatsapp, "Sends receipts and messages")
  Rel(visitor, hopps, "Asks questions on hopps.app", "HTTPS")
  Rel(team, hopps, "Reviews reports", "HTTPS")
  Rel(whatsapp, hopps, "Delivers messages", "Webhook, HTTPS")
  Rel(hopps, keycloak, "Authenticates users", "OIDC")
  Rel(hopps, regioai, "Sends prompts and tools", "HTTPS")
  Rel(hopps, azure, "Analyzes documents", "HTTPS")

  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

Hoppler is part of hopps, not a system of its own: it shares login, data and permissions with the rest of hopps. The
only new external system is RegioAI, which replaces Azure OpenAI as the language model for Hoppler.

| Element | Notes |
| --- | --- |
| Treasurer | Logged in through Keycloak. Phase 1 serves only this user, in the SPA. |
| Website visitor | Phase 2: public, rate-limited chat on hopps.app, without access to any Verein's data. |
| hopps team | Phase 2: sees reports in the admin app. |
| RegioAI | Receives the conversation and the tool definitions. Its own memory and server tools stay off. |

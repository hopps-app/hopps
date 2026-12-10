# 0003 MCP server in org, MCP client in Hoppler

- Status: accepted
- Date: 2026-12-10

## Context
Hoppler will read and change data in hopps (receipts, bookings, bommel, reports). The data and the role checks live in
the org service. Hoppler runs as a separate service and needs a standard way to call these use cases as tools.

## Decision
The org service exposes selected use cases as MCP tools (Quarkus MCP server extension). Each tool is a thin wrapper
around the existing service layer. Hoppler connects as an MCP client and forwards the logged-in user's Keycloak token
on every call; org checks the role exactly as for a REST request.

## Consequences
- One place for business rules and permissions; Hoppler can never do more than the user could in the SPA.
- Other agents can use the same MCP server later.
- org gets a second API surface that needs the same care as REST: tests, documentation, a small tool list.
- `/internal/*` with the shared secret stays for service-to-service calls without a user (WhatsApp invitations).

## Alternatives considered
- **MCP server in the chatbot service:** would have to repeat the permission rules or call org's REST API anyway.
- **A separate MCP adapter service:** keeps org untouched, but adds a service and a hop. Possible later without
  changing Hoppler, which only knows the MCP URL.
- **Hoppler calls the generated REST client directly:** works, but every new use case needs Hoppler code; MCP tools
  describe themselves to the model.

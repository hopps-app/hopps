# 0006 Own agent loop instead of an agent framework

- Status: accepted
- Date: 2026-12-10

## Context
Agent runtimes such as Hermes Agent (Nous Research) bring memory, MCP, many messaging channels and an
OpenAI-compatible API out of the box. Hoppler, however, serves many users of many Vereine and must act strictly with
each user's own permissions.

## Decision
Hoppler uses a small agent loop of its own, built with LangChain4j in the Quarkus service. Agent runtimes may be used for
internal team tooling (for example triaging reports), where they act with the team's rights.

## Consequences
- Full control over per-request user tokens, confirmations, tenancy and the tool list.
- Some features (memory, channels) are built or integrated by us instead of configured.

## Alternatives considered
- **Hermes Agent as Hoppler's runtime:** strong feature set, but designed as a personal, self-improving agent with
  shell access; tenancy and passing a per-request user token to MCP servers are not documented. Would also add a Python
  service.

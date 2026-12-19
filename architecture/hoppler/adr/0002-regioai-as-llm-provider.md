# 0002 RegioAI as the language model provider

- Status: accepted
- Date: 2026-12-10

## Context
The chatbot uses Azure OpenAI in production. hopps wants to use RegioAI, which offers an OpenAI-compatible API
(`POST /chat/completions`, `GET /models`) with several models and an `auto` mode. It has no embeddings endpoint.
It also offers its own `memory` and `server_tools` options, which belong to the API key, not to individual users.

## Decision
- Hoppler uses RegioAI through LangChain4j's OpenAI provider with a configurable base URL, key and model
  (`HOPPS_LLM_BASE_URL`, `HOPPS_LLM_API_KEY`, `HOPPS_LLM_MODEL`). Self-hosters can point these at any
  OpenAI-compatible endpoint.
- A fixed model is configured instead of `auto`, so behavior and tests are reproducible.
- `memory` and `server_tools` stay off: they would share one memory across all users and add web search, which
  conflicts with answering only from our own material.
- Support for our own `tools` parameter is assumed and verified with the first API call.

## Consequences
- Hoppler gets its own named model `hoppler`; the WhatsApp assistant keeps the default model on Azure OpenAI and its
  `%prod` pin. The two stay independent until they are merged later.
- Anything that needs embeddings (e.g. search over the knowledge base, Hindsight) needs a local embedding model.
- The sub-processor list in `docs/wissensdatenbank/03-technik-hosting-datenschutz.md` has to name RegioAI.

## Alternatives considered
- **Stay on Azure OpenAI for Hoppler too:** works today, but is not the provider hopps wants to use for it.
- **Replace Azure in the chatbot service:** would change the WhatsApp assistant, which is not part of Hoppler.
- **RegioAI with `memory` and `server_tools`:** less code, but no per-user separation and no control over sources.

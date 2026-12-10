# 0004 Conversation memory: Postgres first, Hindsight under evaluation

- Status: proposed
- Date: 2026-12-10

## Context
The chatbot keeps the last 20 messages per conversation in memory. That is lost on restart and not shared between
several instances of the service. Long term, Hoppler should also remember context per user and per Verein. Hindsight
(Vectorize) is a candidate for that: it extracts facts from conversations with an LLM and stores them in Postgres with
pgvector, and offers REST and MCP access.

## Decision
- Phase 1 stores the chat history in Postgres through a LangChain4j chat memory store.
- Hindsight is evaluated in a spike before long-term memory is needed: as long-term memory only, never as the source for FAQ answers or
  business data. The spike checks that it can use RegioAI for extraction, which embedding model it uses (RegioAI has
  none), cost per conversation, and deletion per user and Verein.

## Consequences
- Conversations survive restarts and work with several instances from the start.
- Business data is always read live from org; remembered facts are never used for amounts or permissions.
- If Hindsight is adopted, it is an additional Python service for self-hosters and a new entry in the data-processing
  documentation.

## Alternatives considered
- **Keep the in-memory window:** no persistence, breaks with more than one instance.
- **Hindsight right away:** more capability, but unverified with RegioAI and extra LLM cost for every stored message.
- **RegioAI's `memory` option:** tied to the API key, so all users would share one memory.

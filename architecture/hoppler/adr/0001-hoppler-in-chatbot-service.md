# 0001 Build Hoppler in the chatbot service

- Status: accepted
- Date: 2026-12-10

## Context
Hoppler needs a language model, tools, memory and several channels. The chatbot service from
[#949](https://github.com/hopps-app/hopps/pull/949) already has a Quarkus skeleton, LangChain4j, a channel-neutral
`ChatService`, an internal API to org and a debug chat. #949 is still a draft.

## Decision
Hoppler is built inside the chatbot service, on top of #949, without waiting for its merge. Hoppler gets its own agent
next to the WhatsApp assistant; the WhatsApp receipt flow stays separate for now.

## Consequences
- Setup, CI and Docker are already there; LLM load and failures stay out of the core accounting service.
- The service needs Keycloak token validation for web users, which #949 does not have.
- Work on Hoppler has to follow changes to the #949 branch until it is merged.
- One more service to run for self-hosters (already the case with #949).

## Alternatives considered
- **Hoppler in the org service:** login, roles and the database for free, but LLM calls and their dependencies would
  run inside the core service, and the WhatsApp channel lives elsewhere.
- **A new, separate Hoppler service:** a third place for the same plumbing, with no advantage over the chatbot service.

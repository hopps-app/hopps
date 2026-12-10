# 0006 An intent router picks the FAQ and the articles, not a tool call

- Status: accepted, supersedes the mechanism in 0003
- Date: 2026-12-10

## Context
[0003](0003-faq-answers-verbatim.md) keeps FAQ answers verbatim by letting the model call `answer_faq(id)` as a tool.
Phases 1 and 2 (#938 to #941) give the model no tools at all, and whether RegioAI passes our `tools` parameter through
for every model is not verified ([0002](0002-regioai-as-llm-provider.md)). Explanations should also see only the
articles that matter, without a vector store: RegioAI has no embeddings endpoint.

## Decision
- Before every answer a small structured-output call (`IntentRouter`) gets the question, the last messages, a FAQ index
  (id, question, variants) and an article index (id, title, summary, topic). It never sees FAQ answers or article text.
- It returns `FAQ` or `EXPLAIN`, a FAQ id, up to 3 article ids, a topic and a neutral one-line summary for the
  question log. It never produces answer text.
- `FAQ`: the backend sends the stored answer verbatim, as decided in 0003. `EXPLAIN`: the `ContextAssembler` loads
  only the selected articles and the FAQ of the topic for the assistant; with no valid selection it sends all articles.

## Consequences
- Works without tool calling; the verbatim guarantee of 0003 stays.
- An explanation costs two model calls; a FAQ answer costs one.
- The indexes must stay small; when they grow to hundreds of articles, search (with a local embedding model) is needed.
- Router choices are stored on the message and evaluated with a golden set of questions.

## Alternatives considered
- **Tool call `answer_faq` (0003):** needs tool support in RegioAI and an agent loop already in Phase 1.
- **Whole FAQ and all articles in every prompt:** simple, but grows with the knowledge and costs tokens on every call.
- **Vector search:** needs embeddings, which RegioAI does not offer.

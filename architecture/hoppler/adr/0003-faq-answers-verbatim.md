# 0003 FAQ answers are sent verbatim

- Status: accepted; mechanism (tool call) superseded by [0006](0006-intent-router-picks-faq-and-articles.md)
- Date: 2026-12-10

## Context
#938 requires that simple questions get the answer the hopps team prepared, unchanged, and that explanations use only
the FAQ and the feature guides, not the model's general knowledge.

## Decision
- The FAQ lives in the repository as structured data (id, topic, question, similar phrasings, answer).
- The model only selects a FAQ entry by calling `answer_faq(id)`. The backend sends that entry's answer text straight
  to the user, without passing it through the model again.
- For explanations the model calls `explain(topic)` and may only use the returned guide text. If nothing fits, it
  answers that it does not know.

## Consequences
- Prepared answers cannot be changed or embellished by the model; the team edits them in pull requests.
- The FAQ and guides must stay free of internal information, because the repository is public.
- A golden set of test questions checks that matching works and that unknown questions are admitted.

## Alternatives considered
- **Let the model write every answer from a prompt that contains the FAQ:** simpler, but cannot guarantee unchanged text.
- **Store the FAQ in a vector or memory store:** useful for search, but returns extracted or chunked text, not the
  exact answer under a stable id.

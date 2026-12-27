# 0007 The FAQ lives in the database

- Status: accepted; the storage part of [0003](0003-faq-answers-verbatim.md) is superseded
- Date: 2026-12-28

## Context
An open question the team answers should help the next person with the same question, without a code change and
without a second list to keep. Today the FAQ is `faq.yaml` in the repository, so every new entry needs a pull request
and a deployment.

## Decision
- The FAQ entries (question, variants, topic, channels, answer in de and en) live in the database and are edited in the
  admin app. `faq.yaml` is imported once as the starting set; later imports only add entries whose id is missing.
- Answers are still sent verbatim, now from the database. The router and the rest of the chat do not change; the FAQ
  is a second `KnowledgeSource` next to the articles.
- Every change is stored with who made it and when.
- When the team answers an open question it can release the answer for everyone, which creates the entry.
- The articles stay files in the public repository.

## Consequences
- No pull request or deployment between an answered question and Hoppler's next answer.
- The Git history of the FAQ is gone for new changes; the change table replaces it.
- The router prompt grows with the FAQ, so a save is rejected when the list would exceed the existing token budget, and the editor shows similar entries first.
- Nothing internal may be in an entry; the same check runs for the shipped files and for every save.

## Alternatives considered
- **Pull request from the admin app:** one source, but needs a GitHub token and is not automatic.
- **The model writes FAQ entries itself:** no human check; an error would reach everyone.

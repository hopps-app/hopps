# Hoppler tasks

Ordered work for the [plan](plan.md). `[P]` = can run in parallel with the other `[P]` tasks of the same block.
Each block is one sub-branch from `hoppler` and one pull request back into `hoppler`.

Branch names cannot start with `hoppler/` while the branch `hoppler` exists; use the names below.

## 0. Check RegioAI · `spike/hoppler-regioai`

- [x] T001 Get a RegioAI key for dev and choose the fixed model (ADR 0002)
- [x] T002 One call each: plain chat, streaming, `response_format` with a JSON schema; note results in [spec.md](spec.md#open-questions)
- [x] T003 Decide router and report writer output: structured output or JSON in the prompt with validation (JSON in the prompt plus validation)

## 1. Foundation · `feat/hoppler-foundation`

Backend (`backend/app.hopps.chatbot`):
- [x] T010 Add RegioAI as the named model `hoppler` (`quarkus-langchain4j-openai` with base URL, `HOPPS_LLM_*`); Azure and the WhatsApp assistant stay untouched
- [x] T011 Datasource `chatbot`, Flyway, `V1.0.0__conversation_and_messages.sql`
- [x] T012 `quarkus-oidc` (service mode, dev Keycloak of org), `proactive=false`; webhook, `/internal/*` and debug chat unaffected
- [x] T013 Package `app.hopps.chatbot.hoppler`, `CallerIdentity`, `ConversationTokens` (sign, verify)
- [x] T014 `OrgUserClient` for `GET /organization/my` with the caller's token
- [x] T015 `POST /chat/conversations`, `GET /chat/context` with OpenAPI annotations
- [x] T016 [P] Rate limiter and token budget (`TokenUsageListener`, `token_usage_daily`)
- [x] T019 Hide webhook, `/internal/*` and debug endpoints from OpenAPI
- [x] T020 Tests: tokens, limiter, budget, boot against Postgres dev service, `/internal/*` still 401 without token

Frontend:
- [x] T021 api-client: `hoppler-service(-local).nswag`, `generate:hoppler` scripts, `Hoppler` namespace, `streamMessage` helper
- [x] T022 `frontend/hoppler-widget`: package, two Vite builds, Shadow DOM styles, element API, store, locales, `de-address` test
- [x] T023 Playground page against the local chatbot service

## 2. Content · `docs/hoppler-knowledge` [P to blocks 1 and 3]

- [x] T030 `faq.yaml` from `docs/wissensdatenbank/05-faq.md` and `faq-draft.md`, neutral German, `de` required (53 entries; the 14 questions of 05-faq.md are all covered; entries that are how-to guides moved to the articles)
- [x] T031 Articles: `erste-schritte`, `belege-und-upload-links`, `transaktionen`, `bankkonten-und-import`, `kategorien`, `bommel`, `mitglieder-und-rollen`, `login-und-konto`, `auswertungen`, `roadmap`, `glossar`

## 3. #938 Answer questions · `feat/938-hoppler-answers`

Backend:
- [x] T040 `KnowledgeLoader`, `KnowledgeCatalog`, indexes, startup validation, `KnowledgeLintTest` (the topic enum is `shared/domain/Topic`)
- [x] T041 `IntentRouter` with router prompt (returns JSON text, `RoutingService` validates, retries once, then falls back; `MessageMode` in `shared/domain`)
- [x] T042 `ContextAssembler` with fallback and metric (in `assistant/`, `quarkus-micrometer` added; previous articles count as a selection, so the fallback only happens when no article is known at all; it loads the articles of the topic, all only for `OTHER` or an empty topic)
- [x] T043 `HopplerAssistant` with system prompt, `MarkerParser`; no chat memory (stateless, the last messages are part of the prompt; long-term memory is ADR 0004, Hindsight)
- [x] T044 `HopplerChatService` and `POST /chat/conversations/{id}/messages` as SSE; CORS (`quarkus.http.cors.*`, `HOPPLER_ALLOWED_ORIGINS`, header `x-hoppler-conversation`) and the client IP from `X-Forwarded-For` for the limits
- [x] T045 `V1.0.1__question_log.sql`, `QuestionLogService` (uses `AnswerKind`)
- [x] T046 Unit and `@QuarkusTest` tests with fake models (the router and assistant services are replaced, not the models; the prompt rendering is only checked against the real model, see T047)
- [x] T047 Eval set (`mvn test -Peval`, 48 questions in `src/test/resources/hoppler/eval/questions.yaml`, report in `target/hoppler-eval/report.md`; needs the RegioAI key, about 250k tokens and 2.5 minutes because of the 60 calls per minute limit; explanations with articles follow with T031)

Frontend:
- [x] T048 [P] Widget UI: `Launcher`, `Panel`, `MessageList`, `Composer`, `FallbackNotice` built on a `ChatTransport` (api-client adapter and `MockTransport`), typed message blocks, design tokens, starter questions by route, teaser, full screen below 768 px. There is no "Ausführlicher erklären" button; questions without a FAQ match are explained from the articles anyway. Hoppler face is the plush bunny (upper body) on the launcher and in the avatars, not the hopps logo; the launcher and desktop panel scale up on big screens (1.15× from 1600 px, 1.3× from 2200 px)
- [x] T049 [P] SPA: `VITE_HOPPLER_URL` (off when unset, placeholder-safe check in `lib/hopplerUrl.ts`), `HopplerMount` in `AuthLayout` (lazy import of `@hopps/hoppler-widget`, token, language, theme, reset on leave), standalone bundle copied to `dist/hoppler/v1/hoppler.js` by `scripts/copy-hoppler.mjs`, Dockerfile, `replaceEnvs.sh`, `frontend.yml` (widget build, path filters). Not wired yet: organization slug (the `/v/{slug}` prefix is not on this branch)
- [x] T051 Widget and SPA tests (widget 49, `HopplerMount` and `hopplerUrl` 7; `streamMessage` test in api-client does not run yet, vitest is missing there)

## 4. #939 Reports · `feat/939-hoppler-reports`

- [x] T017 [P] `FileStorage` (s3|local) copied from org, plus `quarkus-amazon-s3` (screenshots only, so it waits for reports)
- [x] T018 [P] `RetentionJob` (transcripts 30 days after the last message, question log 365 days, done reports 365 days after "erledigt" with screenshots and history, answered questions 90 days after the answer, open reports kept), `V1.0.9__retention.sql` (screenshots outlive their conversation), `UnboundAttachmentCleanup`, `RetentionJobTest`
- [x] T068 `ReportKind` interface, `ReportFlow`, `ReportContext`, `AbstractReportKind` and `ReportKinds` registry, with a fake kind in tests
- [x] T069 `BugReport`, `FeatureReport`, `ComplaintReport` with their prompt files; `reportKinds[]` in `/chat/context` (`QuestionReport` moved to T080)
- [x] T060 `V1.0.2__reports.sql`, domain and repositories (plus `V1.0.3` and `V1.0.4` for the screenshot offer)
- [x] T061 `ReportWriter`, `[[report]]`, `[[choices]]` and `[[suggest]]` markers, `ReportService` (contact from token and org or stored website contact) (done: `ReportWriter`, `[[report]]`, `[[choices]]`, `ReportService`; `[[suggest]]`; the stored website contact moved to T087)
- [x] T062 `AttachmentService` (validation, re-encoding, bound to the conversation) and `POST /chat/attachments`, plus `DELETE /chat/attachments/{id}` and the screenshot offer before the draft
- [x] T063 `PUT /chat/conversations/{id}/contact`, fallback `POST /chat/reports` with honeypot (done: `POST /chat/reports` with honeypot and rate limit; `PUT /chat/conversations/{id}/contact` moved to T087)
- [x] T064 Backend tests (for everything built; tests for T086 and T087 come with them)
- [x] T065 [P] Widget: `ReportTiles`, `DropZone`, `ChoiceCards`, `ReportOffer`, `ReportDraft`, `ContactPrompt`, `ReportNotice`, `FallbackReportForm`, tests (done: report cards in the welcome, choices in the answer, `DropZone`, draft card, report start line, confirmation, tests; `ReportOffer`; `ContactPrompt` moved to T087, `FallbackReportForm` to T086)
- [x] T066 [P] SPA: help button (question mark icon) above the name in both sidebars, opens the widget, hidden when it is off
- [x] T067 Report quality checked on 10 sample conversations per type (scripted against the real model in dev, 30 conversations; prompts tightened and 17 repeated; open: Hoppler sometimes still asks for an area that is clear)

## 4a. Reports in org · [ADR 0009](../../architecture/hoppler/adr/0009-reports-live-in-the-org-service.md)

- [x] T100 org slice `report` (`V1.0.60__report.sql`, `ReportService`, `AttachmentService`, `ReportRetentionJob`), endpoints `/reports`, `/reports/mine`, `/reports/attachments`, `/admin/reports`, `/internal/reports`; tests (`ReportApiTest`, `ReportRetentionJobTest`, `ImageSanitizerTest`)
- [x] T101 Chatbot hands bugs, feature requests and complaints to org (`OrgReportGateway`); screenshot code and table removed; questions stay
- [x] T102 SPA: `CreateReportDrawer` and "Meine Meldungen" (org reports and forwarded questions) use the org client; admin app reads org for reports and the chatbot for questions
- [x] T103 Separate model for forwarded questions in the chatbot (slice `forward`: `ForwardedQuestion`, `forwarded_question`, `/admin/forwarded-questions`, `/chat/questions/mine`, no `type` and no `client_meta`; the report kinds are `BugKind`, `FeatureKind`, `ComplaintKind`, `QuestionKind`)
- [x] T106 The router reads the FAQ entries closest to the question (`KnowledgeShortlist`, 15 candidates), not the whole FAQ; the articles stay complete
- [ ] T104 Owner of a single-tenant instance reads reports (new permission and a view in the SPA); only if someone runs such an instance and wants it
- [ ] T105 Privacy text: retention periods per service

## 4b. Fallback form · [#1053](https://github.com/hopps-app/hopps/issues/1053) (sub-issue of #939)

- [x] ~~T086 `FallbackReportForm` in the widget on `503` and when the conversation cannot be started, entry from the failure message and the report cards; uses `POST /chat/reports`; tests~~ (dropped: reports and questions no longer go through a fallback form)

## 4c. Website · [#1054](https://github.com/hopps-app/hopps/issues/1054) (sub-issue of #936)

- [ ] T050 [P] Website: script tag, JSX types, privacy section (`landing-page` repo), tracked in hopps-app/landing-page#41
- [ ] T087 Website contact: `PUT /chat/conversations/{id}/contact` (stored on the conversation, used by `ReportResource` when the body has none), `ContactPrompt` once when a report starts on the website (name, Verein, e-mail, all optional, "Überspringen", privacy link), tests

## 5. #941 Team view · `feat/941-hoppler-team-view`

- [x] T070 `/admin/reports` list, summary, detail, status, delete, attachment, `export.csv` (done: endpoints and the retention of done reports with their screenshots, built with T018)
- [x] T071 `/admin/questions/stats`, `/admin/questions`
- [x] T072 Backend tests (role, filters, CSV)
- [x] T073 [P] Admin app: env, client, route and menu "Meldungen", `features/reports/` skeleton (list and drawer)
- [x] T074 Admin app: overview matrix, question stats, filter bar, Vitest (the CSV export button is left out for now, the endpoint exists)

## 6. #940 Open questions · `feat/940-hoppler-open-questions`

Needs the "Meldungen" skeleton from T073.

Order: the FAQ first (T080 to T082, T089, T083), the forwarding builds on it ("für alle künftigen Fragen verwenden").

- [x] T080 `V1.0.6__faq.sql`, `StoredFaq` and change history, `DatabaseFaqSource`, `FaqService`, import of `faq.yaml` (adds missing ids only), catalog reload (after every change and every 30 s for other instances), token budget and content check ([ADR 0007](../../architecture/hoppler/adr/0007-faq-in-the-database.md))
- [x] T081 `/admin/faq` endpoints (list, create, change, withdraw, restore, history)
- [x] T082 Backend tests (import, catalog reload, history, budget, content check, similar entries)
- [x] T089 Similar FAQ entries with a local embedding model and pgvector ([ADR 0008](../../architecture/hoppler/adr/0008-similar-faq-entries-with-local-embeddings.md)): pgvector image for dev and tests, `V1.0.7__faq_phrase.sql`, `EmbeddingService` in `shared/embedding` for any feature (ONNX, `langchain4j-embeddings`), vector on save and at startup, `FaqSimilarity` on the database, download script and Docker build step for the model file, tests (replaces the word comparison used until then). Docker: a build stage downloads the model with the pinned, checksum-checked script and the image carries it (`.dockerignore` lets the script into the context)
- [x] T083 [P] Admin app: FAQ menu with list (columns question, topic, channel, variants, status; filters topic, channel, status, search), editor drawer (similar entries while typing, adds the typed question as a variant), history as a table, dialog before withdrawing, message after saving
- [x] T084 `QuestionReport` (the typed question as description, the `ReportWriter` rewording as title, no follow-up questions, no screenshots, outside the token budget; one writer prompt file), `V1.0.8__report_answers.sql` (`answer_text`, `faq_entry_id`, `answered_by`, `answered_at`), `POST /chat/conversations/{id}/forward` through `QuestionReport` (sets `forwarded`)
- [x] T085 `/admin/reports/counts`, `AnswerService` (`POST /admin/reports/{id}/answer` with `faqEntryId` or `text`, sets `DONE`, one answer only)
- [x] T086 Backend tests (forward, answer by entry and by text, second answer, counts)
- [x] T087 [P] Widget: forward button after `UNKNOWN`, reuses `ReportNotice` from T065
- [x] T088 [P] Admin app: badge with the open questions in the menu, "Fragen" filter chip, "Offene Frage" label in the list, "Beantworten" in the footer of the report drawer (dialog with the four ways: existing entry, extend an entry, new entry, only for this person), similar entries from the FAQ search; a `Select` component like the one of the SPA for the forms

## 7. Done and rollout · `feat/hoppler-rollout`

- [ ] T091 Helm: chatbot values for database, OIDC, storage, Hoppler off by default; chart version bump. `hopps.cloud`: database `hoppler` with `CREATE EXTENSION vector` by a superuser, backups configured first (see the rollout table in the plan)
- [ ] T092 hopps.cloud: database, SOPS secrets, ingress only `/chat/*` and `/admin/*`, HelmRelease version, frontend env vars
- [ ] T093 `docs/wissensdatenbank/`: RegioAI as sub-processor, Hoppler rows in `02-funktionsumfang.md`
- [ ] T094 Merge `hoppler` into `main`, after the team has reviewed the knowledge articles and the FAQ (no internal information, the repo is public)

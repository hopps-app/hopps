# app.hopps.chatbot

One Quarkus service with two independent parts:

- **WhatsApp chatbot**: receipts by WhatsApp and a free-text assistant for invited people. Spec and status: issue #947.
- **Hoppler**: the AI assistant in the hopps app and on the website, with reports to the team and a FAQ the team
  maintains. Spec: [`specs/hoppler`](../../specs/hoppler/spec.md).

They share the service, the build and `.env`; they do not share code paths, models or a database (see each section).

## Local development (both parts)

```bash
cp .env.example .env   # fill in what you need; Quarkus dev mode reads .env from this directory
./mvnw quarkus:dev     # http://localhost:8104
```

Quarkus also reads `.env` in tests and treats an empty value as set: leave unused variables commented out
instead of empty.

## WhatsApp chatbot

People invited to a bommel send photos or PDFs of receipts via WhatsApp; hopps files them in that bommel. Free-text questions are answered by an LLM assistant.

### How it fits together

1. A member invites a person with name and WhatsApp number in the SPA (Struktur → Bommel → WhatsApp).
2. org stores the contact (`INVITED`) and calls `POST /internal/invitations` here.
3. The chatbot sends the WhatsApp template `hopps_bommel_invitation` with the buttons *Annehmen* / *Ablehnen*
   (payloads `hopps-accept:<token>` / `hopps-decline:<token>`).
4. The button press arrives at `/webhooks/whatsapp`; the chatbot tells org, which sets the contact `ACTIVE`.
5. Photos and PDFs from an active number are downloaded from Meta and filed in org as receipts.

org and the chatbot call each other only under `/internal/*`, authenticated with the shared secret
`HOPPS_INTERNAL_API_TOKEN` (header `X-Hopps-Internal-Token`). Never route `/internal/*` from a public ingress.

### Without WhatsApp: debug chat

http://localhost:8104/debug/chat (dev and test only, not in the prod image). It simulates a phone number. With the
default `HOPPS_CHATBOT_INVITATION_CHANNEL=debug`, invitations from the SPA land in the debug chat's inbox instead of
WhatsApp and show up there with their buttons.

### LLM

Azure OpenAI (EU) by default. For dev, an OpenAI platform key works too (US processing, test data only; ignored in
prod):

```
HOPPS_LLM_PROVIDER=openai
HOPPS_OPENAI_API_KEY=sk-...
```

### With real WhatsApp (hybrid test)

Needs a Meta app with the WhatsApp product and your phone added as test recipient.

1. `.env`: `HOPPS_WHATSAPP_PHONE_NUMBER_ID`, `HOPPS_WHATSAPP_ACCESS_TOKEN`, `HOPPS_WHATSAPP_VERIFY_TOKEN`,
   `HOPPS_WHATSAPP_APP_SECRET`, and `HOPPS_CHATBOT_INVITATION_CHANNEL=whatsapp`.
2. Template `hopps_bommel_invitation` (language `de`, category Utility) approved in the WhatsApp Manager:
   body `Einladung von {{1}}: Belege für {{2}} ({{3}}) lassen sich ab jetzt per WhatsApp an hopps schicken. Einfach
   ein Foto oder PDF in diesen Chat senden.`, quick-reply buttons *Annehmen*, *Ablehnen*. Meta rejects bodies that
   start or end with a placeholder.
3. Webhook: expose **only** `/webhooks/whatsapp` through a tunnel (the debug chat has no login), e.g. a Cloudflare
   tunnel ingress rule with `path: ^/webhooks/whatsapp$`. Dev mode only accepts `Host: localhost`, so also set
   `QUARKUS_HTTP_HOST_VALIDATION_ALLOWED_HOSTS=localhost,127.0.0.1,<your tunnel host>` in `.env`. Register the URL and
   verify token in the Meta app (WhatsApp → Configuration → Webhooks) and subscribe to `messages`.
4. **Limitation:** while the Meta app is unpublished, Meta delivers only dashboard test webhooks, no real incoming
   messages. Sending works, so the invitation reaches the phone; tapping *Annehmen* there opens WhatsApp's 24-hour
   reply window but does not reach the chatbot. Simulate the delivery with
   [`dev/simulate_webhook.py`](dev/simulate_webhook.py), using the invitation token from org's `whatsapp_contact`
   table:

   ```bash
   python3 -I dev/simulate_webhook.py .env http://localhost:8104/webhooks/whatsapp button <phone> hopps-accept:<token>
   ```

   The chatbot's confirmation then arrives on the phone as a real WhatsApp message.

## Hoppler

The AI assistant of hopps: it answers questions from a FAQ and from help articles, explains features, and passes
reports and unanswered questions on to the team. It is off by default in the apps; the widget
(`frontend/hoppler-widget`) and the admin app (`frontend/admin`, menu *Hoppler-Meldungen* and *FAQ*) are the clients.
Architecture: [`architecture/hoppler`](../../architecture/hoppler/architecture.md), decisions in its `adr/` folder.

- **API:** `/chat/*` (people and website visitors; a logged-in caller sends the Keycloak token, a visitor a signed
  conversation token) and `/admin/*` (role `admin`, the team). The OpenAPI spec feeds `@hopps/api-client`.
- **Database:** own PostgreSQL database `hoppler` (user `hoppler`) with the `vector` extension, Flyway migrations only.
  In dev and tests Quarkus Dev Services start a `pgvector/pgvector:pg17` container (port 5679), so Docker must run.
  In prod set `HOPPS_DB_URL`, `HOPPS_DB_USERNAME`, `HOPPS_DB_PASSWORD`; a superuser runs `CREATE EXTENSION vector`
  once, the app user cannot.
- **Files:** screenshots of reports go to `FileStorage` (`hoppler.storage.type`: `s3` or `local`; dev and tests use
  `local`).
- **CORS:** `HOPPLER_ALLOWED_ORIGINS` lists the origins of the apps and the website; dev allows `localhost:5173` and
  `5174`.
- **Conversation secret:** `HOPPLER_CONVERSATION_SECRET` signs the tokens of anonymous conversations.

### LLM

Hoppler has its own model and does not use Azure. It talks to RegioAI or any OpenAI-compatible
endpoint, configured through the named model `hoppler`:

```
HOPPS_LLM_BASE_URL=https://...
HOPPS_LLM_API_KEY=...
HOPPS_LLM_MODEL=deepseek-v41-flash
```


### Embedding model (similar FAQ entries)

Similar FAQ entries are found with a local multilingual model (ADR 0008), so no text leaves the service for this. The
files (`model.onnx`, `tokenizer.json`, 118 MB) are not in Git:

```bash
scripts/download-embedding-model.sh    # once, into embedding-model/ (ignored by Git)
```

The script pins the model revision and checks SHA-256 sums; on arm64 (`TARGETARCH` or the machine) it takes the arm64
file. Without the files the service still runs, but finds no similar entries. The Docker image brings the model: a build
stage runs the same script, and `HOPPS_CHATBOT_HOPPLER_EMBEDDING_MODEL_DIR` points to it
(`/deployments/embedding-model`). Override the folder the same way outside Docker.

### Retention

`RetentionJob` runs nightly at 03:00 (`hoppler.retention.cron`) and deletes: conversations 30 days after the last
message, the question statistic after 365 days, done reports 365 days after "erledigt" and answered questions 90 days
after the answer, both with their screenshots. Open reports stay. Screenshots no report took go after 24 hours. All
periods are settings under `hoppler.retention.*`; see plan section 2.6.

### Run it locally

1. Start `org` first: it brings the dev Keycloak on port 8554 that logged-in callers need. Anonymous calls work without
   it.
2. Download the embedding model (above), then `./mvnw quarkus:dev` here. Without LLM credentials routing and
   explanations fail; reports, the FAQ and the admin endpoints still work.
3. Try it in the widget playground (`pnpm run dev` in `frontend/hoppler-widget`, proxy to port 8104).

# WhatsApp setup: status

Stand: 2026-12-14, 19:51. Goal: test the chatbot end to end with the real hopps Meta account, then take it to
production. No secrets in this file; tokens live only in the local `backend/app.hopps.chatbot/.env` (git-ignored).

## Done

### Meta (business portfolio "Hopps", ID 2450693138460027)

- Business info filled in (name, address, phone, website `https://hopps.app/`). Business verification: not done,
  Meta currently says it is not required. Limit: 250 conversations / 24 h.
- Meta app **hopps**, App-ID `1039530602537165`, use case "Über WhatsApp mit deinen Kunden in Kontakt treten",
  linked to the Hopps portfolio. **Published (live)**, privacy policy URL `https://hopps.app/datenschutz`.
  (The older app "HoppsDev" belongs to another portfolio and is not used.)
- WhatsApp test number **+1 555-639-8172**
  - Phone number ID `1535519846305143`
  - WhatsApp Business Account (WABA) ID `1154826423601954`
  - Three developer numbers added as test recipients (a test number can only message those).
- Webhook: callback `https://<dev-tunnel-host>/webhooks/whatsapp`, verify token from `.env`, verified by Meta.
  Field `messages` is subscribed.
- Template `hopps_bommel_invitation` (ID `1440171554854272`, UTILITY, `de`, buttons *Annehmen* / *Ablehnen*)
  created via the Graph API. **Status: PENDING** (Meta review) as of 19:51.

There is a second WABA in the portfolio with +1 555-931-6837; it is not linked to the app and not used.

### Local

- `.env` in this service: phone number ID, verify token, `HOPPS_CHATBOT_INVITATION_CHANNEL=whatsapp`,
  access token (**temporary, valid 24 h**, created 2026-12-14 ~19:20), app secret, and
  `QUARKUS_HTTP_HOST_VALIDATION_ALLOWED_HOSTS` with the tunnel host.
- Named Cloudflare tunnel with an ingress rule for **only** `^/webhooks/whatsapp$` → `http://localhost:8104`,
  everything else 404. Checked from outside: verify call 200, wrong token 403, `/debug/chat` and `/internal/*` 404.

## Next steps

1. **Template approval.** Check the status:
   ```bash
   set -a; source .env; set +a
   curl -s "https://graph.facebook.com/v21.0/1440171554854272?fields=status,rejected_reason" \
     -H "Authorization: Bearer $HOPPS_WHATSAPP_ACCESS_TOKEN"
   ```
   If rejected: adjust the text per `rejected_reason`, keep placeholders out of the first and last position.
2. **Renew the access token** if more than 24 h have passed: Meta app → WhatsApp → *Schritt 1: Ausprobieren* →
   *Token generieren*, paste into `.env`, restart the chatbot.
3. **Start the stack**: tunnel (`cloudflared tunnel run <tunnel>`), org (`./mvnw quarkus:dev` in
   `app.hopps.org`), chatbot (`./mvnw quarkus:dev` here), SPA (`pnpm dev` in `frontend/spa`). Dev login `alice`/`alice`.
4. **Inbound check** (works without the template): send "Hallo" from a registered phone to +1 555-639-8172 and
   look for the webhook in the chatbot log. Not yet tested.
5. **End-to-end test** once the template is approved: in the SPA invite a registered developer number to a bommel →
   tap *Annehmen* on the phone → contact turns `ACTIVE` in org → send a receipt photo/PDF → it appears in the bommel.

## Before production

- Real phone number (landline, VoIP or prepaid SIM; not registered in the WhatsApp app), display name review,
  payment method on the WABA, re-create the template in that WABA if it changes.
- Permanent token: system user in the Hopps portfolio with `whatsapp_business_messaging` and
  `whatsapp_business_management`.
- Business verification for higher messaging limits.
- `hopps.app/datenschutz` covers the website only; add the WhatsApp processing (Meta as processor, Azure OpenAI).
- Graph API version: the chatbot defaults to `v21.0`, the Meta dashboard is on `v27.0`; check v21's end of life and
  set `HOPPS_WHATSAPP_GRAPH_API_VERSION`.
- Deployment: no chatbot in `charts/hopps` yet and `deploy: false` in `backend.yml`. Needs Deployment, Service,
  Secret, an ingress for `/webhooks/whatsapp` only, `HOPPS_INTERNAL_API_TOKEN` + `HOPPS_CHATBOT_SERVICE_URL` on org,
  then a chart version bump and the pinned version in `hopps.cloud`.

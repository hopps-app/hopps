# @hopps/hoppler-widget

Hoppler, the AI assistant of hopps, as the web component `<hoppler-widget>`. It renders into a shadow root, so the
styles of the host page and of the widget never touch each other.

```html
<hoppler-widget channel="app" lang="de" api-url="https://<chatbot service URL>"></hoppler-widget>
```

Attributes: `channel` (`app` or `website`), `lang` (`de`, `en`), `api-url`, `launcher` (`false` when the host opens it
itself). Methods: `configure({ getToken, clientMeta })`, `open({ type?, starters? })` (`starters: false` leaves the common questions out of the welcome), `close()`.

## Builds

- `pnpm run build` writes the ESM library `dist/index.js` (React is not bundled, the SPA brings its own) and the
  standalone script `dist/standalone/hoppler.js` (React bundled, a classic script for the website).
- `pnpm run test`, `pnpm run typecheck`.

## Playground

`pnpm run dev` serves a page at http://localhost:5174 with the widget and a few controls. It reaches the chatbot service
through a proxy (`/chatbot` to `http://localhost:8104`, or `HOPPLER_SERVICE_URL`), so no CORS settings are needed.

1. Start the service: `./mvnw quarkus:dev` in `backend/app.hopps.chatbot`. Logged-in callers need the dev Keycloak of org
   on port 8554; anonymous calls work without it.
2. Open the page. "Check service" asks `GET /chat/context` and starts a conversation with the generated API client.
3. To chat as a logged-in user, paste an access token of the dev Keycloak into the login field.

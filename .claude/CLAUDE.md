# Hopps - Cloud-basierte Open-Source Buchhaltungssoftware mit KI

## Projektübersicht

Hopps ist eine cloud-basierte Open-Source Buchhaltungssoftware mit KI für gemeinnützige Organisationen (Vereine). Das Projekt wird von der Deutschen Stiftung für Engagement und Ehrenamt gefördert und vom Open Project e.V. Pfaffenhofen an der Ilm entwickelt.

**Architektur:** Monorepo mit Microservices-Architektur

## Projektstruktur

```
/backend          - Java Microservices (Quarkus)
/frontend         - Frontend-Anwendungen (SPA + Mobile)
  /spa            - React Web-Anwendung
  /mobile         - React Native Mobile App
  /api-client     - Shared TypeScript API Client
  /keycloak-theme - Custom Keycloak Theme
/infrastructure   - Docker Compose & Deployment
/charts           - Helm Charts für Kubernetes
/architecture     - Architekturdokumentation
/formatter        - Java Code-Formatter-Konfiguration
```

## Backend

### Tech Stack
- **Framework:** Quarkus 3.37.2
- **Sprache:** Java 21
- **Build:** Maven
- **Datenbank:** PostgreSQL 16 mit Flyway Migrations
- **ORM:** Hibernate mit Panache
- **Auth:** Keycloak (OAuth2/OIDC), Quarkus OIDC + Keycloak Admin Client
- **Storage:** umschaltbar über `hopps.storage.type` — `s3` (AWS S3 / MinIO / LocalStack) oder `local` (Verzeichnis auf einem Volume)
- **Realtime:** Quarkus WebSockets Next (Live-Benachrichtigungen bei Dokumentänderungen)
- **AI/ML:** LangChain4j mit Azure OpenAI (EU-Region, DSGVO), Azure Document AI

### Microservices

#### app.hopps.org (Port 8101)
**Haupt-Service für Organisation und Member Management**

**Domain Models** (Feature-Slices unter `app/hopps/{feature}/domain`):
- `Organization` + `Address` - Hauptentität für Vereine (Name, Slug, Typ, Adresse, Website)
- `Member` - Benutzer mit Verknüpfung zu mehreren Organisationen
- `Bommel` - Hierarchische Baumstruktur für Organisationseinheiten (Abteilungen/Teams)
- `Category` - Kategorisierungssystem für Transaktionen
- `Transaction` - Finanztransaktionen mit Dokumentreferenzen
- `Document` + `TradeParty`, `DocumentTag` - hochgeladene Belege inkl. Analyse-/Extraktionsstatus
- `BankAccount`, `BankImport`, `BankTransaction`, `BankCsvSchema`, `BankCsvColumnMapping`, `BankTransactionMatch` - Bank-CSV-, MT940- und PayPal-Import und Abgleich mit Transaktionen (`bankimport`-Slice). Konto-Art `BANK` (IBAN optional), `PAYPAL` (PayPal-E-Mail, keine IBAN) oder `PLEO` (Pleo-Ausgabenexport mit Belegen und Kategorien, keine IBAN); Umsätze zwischen eigenen Konten haben Status `TRANSFER`
- `Report` + Screenshots, Statusverlauf - Meldungen an das hopps-Team (`report`-Slice, ADR 0009); Fragen, die Hoppler nicht beantworten konnte, bleiben im Chatbot-Service
- `Tag` (shared)

**API Endpoints** (class-level `@Path`):
- Präfix `/v/{slug}` vor jedem dieser Pfade (z. B. `/v/buehnefrei-ev/transactions`) wählt die Organisation des Requests (`shared/security/OrganizationPathPrefix`, der API-Client setzt es hinter die Base-URL); Requests ohne Präfix nutzen die zuletzt gewählte Organisation. Mit `quarkus.http.root-path` steht das Präfix hinter dem Root-Path.
- `/organization`, `/organizations` - Organisation CRUD, Registrierungsworkflow, Bommel-Zuordnung
- `/bommel` - Baumstruktur-Management mit rekursiven Operationen
- `/member` - Member-Verwaltung
- `/category-groups` - Kategoriegruppen und Kategorien; Vorgaben des Besitzers über `PUT /category-groups/{id}/preset` und `PUT /category-groups/{id}/values/{valueId}/preset` (`MANAGE_CATEGORY_PRESETS`), vorgegebene Kategorien nur ausblendbar, Erweiterungsregel `NONE`/`CHILDREN_ONLY`/`FREE`
- `/transactions` - Transaktionsdatensätze
- `/documents` - Dokumenten-Upload und Abruf
- `/statistics` - Auswertungen/Kennzahlen
- `/bankaccounts`, `/imports`, `/bank-transactions`, `/bank-schemas` - Bank-Import-Feature
- `/upload-links/{bommelId}` - Upload-Link eines Bommels verwalten (erzeugen/neu erzeugen, widerrufen)
- `/whatsapp-contacts/{bommelId}` - per WhatsApp eingeladene Nummern eines Bommels (einladen, erneut senden, entfernen)
- `/internal/whatsapp/*` - nur für den Chatbot (Shared Secret, siehe app.hopps.chatbot)
- `/reports`, `/reports/mine`, `/reports/attachments` - Meldungen an das hopps-Team (Fehler, Wunsch, Beschwerde) mit Screenshots; nur eigene Daten (`@Authenticated`), Kontakt aus dem Konto
- `/admin/reports` - Meldungen des Teams über alle Organisationen (Liste, Zusammenfassung, Status, CSV, Screenshots; Realm-Rolle `admin`, Vertrag für ein Portal außerhalb des Repos, ADR 0009; im Single-Tenant-Modus `404`)
- `/internal/reports/*` - nur für den Chatbot (Shared Secret): bestätigte Entwürfe von Hoppler und Meldungen der Website, Screenshots je Konversation
- `/public/upload-links/{token}` - öffentlich (ohne Login): Upload-Seite-Infos und Beleg einreichen; rate-limitiert
- `/verbaende` - Verbände (Übersicht, Organisationen und Unterverbände anlegen, Manager:innen)
- `/verbaende/{slug}/category-groups` - Kategorien-Vorgaben eines Verbands (Vorlagen, als Kopie in jede Organisation darunter synchronisiert, `VerbandPresetService`); `POST .../import` übernimmt eine Exportdatei als neue Vorgabe oder ergänzt die Vorgabe gleicher Herkunft (`sourceKey`)
- `/admin/verbaende` - Verbände verwalten (Betreiber; anlegen, verschieben/umbenennen per PUT, Manager:innen, Organisationen zuordnen/lösen); `POST /admin/verbaende/{slug}/support-access` protokolliert „Verband öffnen“ (Support-Zugriff: Plattform-Admins verwalten jeden Verband über `/verbaende/{slug}` wie seine Manager:innen, `VerbandService.requireManaged`)
- `/organization/my/verband-access` - Verband und Manager:innen der aktuellen Organisation
- `/health` - Health-Check
- `/ws/documents` - WebSocket für Live-Updates zu Dokumentanalysen; nur mit gültigem Token (der Browser schickt ihn als Subprotokoll `quarkus-http-upgrade#Authorization#Bearer%20<token>` neben `bearer-token-carrier`, `quarkus.websockets-next.server.propagate-subprotocol-headers`), die Organisation kommt wie bei REST aus dem Präfix (`/v/{slug}/ws/documents`) bzw. dem Default des Members, und eine Verbindung bekommt nur Änderungen ihrer Organisation (`DocumentEventUpgradeCheck`, `DocumentChangeBroadcaster`)

**Features:**
- Keycloak User Provisioning
- Tenancy-Modus (`hopps.tenancy.mode` / `HOPPS_TENANCY_MODE`, Package `shared/tenancy`): `multi` (SaaS, Default) oder `single` (Self-Hosting, genau eine Organisation: einmalige Ersteinrichtung über `POST /organization`, danach `403 SETUP_COMPLETE`; `POST /organization/my` → `403 SINGLE_TENANT`; `/admin/*` → `404`). Optional `HOPPS_SETUP_OWNER_EMAIL` (`hopps.setup.owner-email`, nur `single`, sonst Startabbruch): nur dieses bereits beim IdP existierende Konto darf die Ersteinrichtung über `POST /organization/my` machen, anonymes `POST /organization` und andere Konten → `403 SETUP_NOT_ALLOWED`. Öffentlicher Endpoint `GET /instance` liefert Modus, `setupRequired`, `setupRestricted`, `setupAllowed` (für den angemeldeten Aufrufer) und Org-Name an das SPA. Eingeloggte Konten ohne Mitgliedschaft bekommen `403 NO_ORGANIZATION_ACCESS` (früher 404).
- Dokumentenspeicherung über `FileStorage` (`shared/infrastructure/storage`), wahlweise S3 oder lokales Verzeichnis
- Bank-CSV-Import mit konfigurierbaren Schemata und Transaktions-Matching
- WebSocket-Live-Benachrichtigungen

#### app.hopps.az-document-ai (Port 8100, root-path `/api/az-document-ai`)
Dokumentenanalyse mit Azure Document Intelligence (OCR, Datenextraktion)

#### app.hopps.zugferd (Port 8103)
ZUGFeRD-Rechnungsverarbeitung (XML aus PDFs extrahieren)

#### app.hopps.chatbot (Port 8104)
WhatsApp-Chatbot (Meta Cloud API), Spec/Stand in Issue #947. Ablauf: Mitglied lädt im SPA eine Person mit Name + Nummer
zu einem Bommel ein → org ruft `POST {chatbot}/internal/invitations` → Chatbot schickt das WhatsApp-Template mit den
Buttons „Annehmen“/„Ablehnen“ (Payload `hopps-accept:<token>` / `hopps-decline:<token>`) → org setzt den Kontakt auf
`ACTIVE`. Kanalunabhängiger Kern `ChatService`: Buttons und STOP vor dem LLM, Fotos/PDFs gehen als Beleg an org,
Freitext an den LangChain4j-Assistenten (Azure OpenAI EU; in dev optional OpenAI-Platform per `HOPPS_LLM_PROVIDER=openai`,
in prod gesperrt). Webhook `/webhooks/whatsapp` (Signaturprüfung). Debug-Chat `/debug/chat` nur dev/test
(`@UnlessBuildProfile("prod")`): simuliert eine Nummer; Einladungen landen in dev statt bei WhatsApp im Debug-Posteingang
(`HOPPS_CHATBOT_INVITATION_CHANNEL=debug`, dev-Default) und erscheinen dort mit Buttons.
Meldungen (Fehler, Wunsch, Beschwerde) speichert org (`/internal/reports`); der Chatbot behält nur weitergeleitete Fragen (mit der FAQ).
org ↔ chatbot nur über `/internal/*` beider Services mit Shared Secret `HOPPS_INTERNAL_API_TOKEN`
(Header `X-Hopps-Internal-Token`; ohne Token antworten beide dort 404; nie über den öffentlichen Ingress routen).
Kontakte liegen in org (Slice `whatsapp`, Tabelle `whatsapp_contact`, Status `INVITED|ACTIVE|DECLINED`).
Hinweis: Quarkus liest in dev **und** in Tests eine `.env` im Service-Verzeichnis; leere Werte dort überschreiben Defaults.

### Datenbank Setup
- **Flyway Migrations:** `/src/main/resources/db/migration`
- **Testdaten:** `/src/main/resources/db/testdata` (dev mode); Beispiel-Verband `landesverband-beispiel` (Kategorien-Vorgabe „Kostenstellen“, `CHILDREN_ONLY`) mit Unterverband `bezirk-nord` (alice als Managerin) nur im Profil `%dev` in `src/main/resources/testdata/testdata-dev.yaml`
- **Multi-Database:** Separate DBs für org, keycloak
- **Schema Version:** aktuell V1.0.60 (Nummerierung mit Lücke: V1.0.0–V1.0.2, dann ab V1.0.13 fortlaufend)

## Frontend

### SPA (Single Page Application)

**Tech Stack:**
- **Framework:** React 19.1
- **Build:** Vite 7
- **Sprache:** TypeScript 5.5
- **Routing:** React Router v7.5
- **State:** Zustand 5.0
- **API:** @tanstack/react-query 5.90
- **UI:** Radix UI + TailwindCSS 3.4
- **Forms:** React Hook Form 7.66 + Zod 4
- **Grid:** AG Grid 32.3
- **Charts:** Recharts 2.15
- **i18n:** i18next 23.16 + react-i18next 15
- **Auth:** oidc-client-ts (Keycloak und Authentik über denselben OIDC-Login)

**Features:**
- Drag-and-drop File Upload (react-dropzone)
- PDF Viewing (pdfjs-dist)
- Bommel-Baum (eigenes Flexbox-Layout ohne Bibliothek: horizontal ab 768px, darunter vertikal eingerückt)
- Emoji Support (emoji-mart)

**Struktur:**
```
src/
├── AppRoutes.tsx              - Zentrale Routen-Definition (von App.tsx eingebunden)
├── i18n.ts                    - i18next-Konfiguration
├── components/
│   ├── ui/                    - Wiederverwendbare UI-Komponenten (shadcn/ui-inspiriert)
│   ├── views/                 - Seiten-Level Komponenten
│   ├── BommelTreeView/        - Bommel-Baumvisualisierung
│   ├── Categories/            - Kategorie-Management
│   ├── Forms/                 - Formular-Komponenten
│   ├── BankAccounts/, Receipts/, Transactions/, ...
│   └── common/, sidebar-navigation/
├── services/                  - ApiService, BommelTreeService, Theme/Language/Connectivity/Emoji, auth/
├── store/                     - Zustand Stores
├── hooks/                     - Custom React Hooks
├── context/, providers/       - React Context & Provider
├── guards/                    - Route Guards (AuthGuard)
├── layouts/                   - Layout-Komponenten
├── lib/, utils/, @types/, assets/, styles/, test/
└── locales/                   - i18n Übersetzungen (de.json, en.json, uk.json)
```

**Hauptrouten** (siehe `src/AppRoutes.tsx`):
- `/` - Landing Page
- `/register` - Organisationsregistrierung
- `/dashboard/*` - Haupt-Dashboard (protected)
- `/structure` - Bommel-Struktur (`views/Bommel/BommelView`, protected)
- `/receipts` - Belege inkl. Upload und Prüfung (protected)
- `/transactions` - Transaktionsübersicht (protected)
- `/bank-accounts`, `/bank-schemas` - Konten, Bank-Import und CSV-Schemata (protected)
- `/admin/categories`, `/admin/ngo-details` - Admin (protected)
- `/verband/:slug` - Verbandsübersicht (protected); Verbände erscheinen im Organisationswechsel
- `/profile` - Benutzereinstellungen (protected)
- `/upload/:token` - öffentliche Upload-Seite eines Bommel-Upload-Links (ohne Login; `App.tsx` überspringt dort den Session-Check)

### Admin-App (`frontend/admin`)
Betreiber-Oberfläche (Rolle `admin`); die Menüpunkte sind Features in `components/sidebar-navigation/shared/menu-config.ts`. Feature `verbaende` (`/verbaende`, `/verbaende/:slug`): Verbände anlegen, benennen/verschieben, Manager:innen, Organisationen zuordnen/lösen über `/admin/verbaende`; „Verband öffnen“ öffnet den Verband per Support-Zugriff in der SPA (`/verband/{slug}`), wie „Verein öffnen“ (`/v/{slug}`).

### Mobile App

**Tech Stack:**
- **Framework:** React Native 0.81.5 via Expo 54, React 19.1
- **Router:** Expo Router 6
- **UI:** NativeWind 4.1 (TailwindCSS für React Native)
- **Icons:** Lucide React Native
- **HTTP:** Axios mit Auth Refresh (axios-auth-refresh)

**Plattformen:** iOS, Android, Web (via Expo)

### API Client (@hopps/api-client)
- Auto-generiert aus OpenAPI Specs mit NSwag
- Type-safe API Calls
- Token Refresh Handling
- Verwendet von SPA und Mobile
- **Lokale Referenz:** SPA und Mobile verwenden `workspace:*` um direkt auf den lokalen API Client zuzugreifen

#### API Client Workflow

**WICHTIG:** Der API Client ist die EINZIGE erlaubte Methode, um Backend-Endpoints aus dem Frontend aufzurufen. Direkte fetch/axios Calls zum Backend sind NICHT erlaubt.

**Workflow bei Backend-Änderungen:**

1. **Swagger-Dokumentation im Backend hinzufügen**

   Jeder Endpoint im org-Service MUSS präzise dokumentiert werden mit:
   - `@Operation(summary = "...", description = "...")` - Beschreibung des Endpoints
   - `@APIResponse(responseCode = "...", description = "...", content = ...)` - Alle möglichen Responses
   - `@Parameter(description = "...")` - Beschreibung der Parameter
   - `@Schema` - Schema-Definitionen für Request/Response Bodies

   **Beispiel:**
   ```java
   @GET
   @Path("/{id}")
   @Operation(summary = "Fetch a bommel by its id", description = "Returns a single bommel entity")
   @APIResponse(responseCode = "200", description = "Bommel found",
       content = @Content(mediaType = MediaType.APPLICATION_JSON,
       schema = @Schema(implementation = Bommel.class)))
   @APIResponse(responseCode = "401", description = "User not logged in")
   @APIResponse(responseCode = "403", description = "User not authorized")
   @APIResponse(responseCode = "404", description = "Bommel not found")
   public Bommel getBommel(@PathParam("id") @Parameter(description = "The bommel ID") Long id) {
       // ...
   }
   ```

2. **Backend bauen um OpenAPI-Spec zu generieren**
   ```bash
   cd backend/app.hopps.org
   ./mvnw compile quarkus:dev
   # oder
   ./mvnw package
   ```
   Dies generiert die OpenAPI-Spec unter `target/openapi/openapi.json`

3. **API Client regenerieren und bauen**
   ```bash
   cd frontend/api-client
   pnpm run generate-local
   pnpm run build
   ```
   Dies generiert TypeScript-Typen und Client-Methoden aus der lokalen OpenAPI-Spec und kompiliert sie zu JavaScript im `dist` Ordner. **WICHTIG:** Der Build-Schritt ist zwingend erforderlich, da SPA und Mobile die kompilierten JavaScript-Dateien aus `dist/` importieren.

4. **Neue Methoden im Frontend verwenden**

   Die generierten Methoden stehen sofort in SPA und Mobile zur Verfügung:
   ```typescript
   import { Client, Bommel } from '@hopps/api-client';

   const client = new Client(baseUrl, httpClient);
   const bommel = await client.bommelGET(bommelId);
   ```

**Verfügbare Scripts:**
- `pnpm run generate` - Generiert API Client von der Remote Dev-API (https://api.dev.hopps.cloud)
- `pnpm run generate-local` - Generiert API Client von der lokalen OpenAPI-Spec
- `pnpm run build` - Kompiliert den TypeScript API Client

**Dateistruktur:**
```
frontend/api-client/
├── src/
│   ├── services/
│   │   └── OrgService.ts      # Auto-generiert von NSwag
│   ├── ApiService.ts          # Service-Wrapper
│   ├── AuthenticatedHttpClient.ts  # HTTP Client mit Auth
│   └── index.ts               # Exports
├── org-service.nswag          # NSwag Config (Remote)
└── org-service-local.nswag    # NSwag Config (Lokal)
```

## Build & Deployment

### Build Tools
- **Backend:** Maven mit Quarkus Plugin
- **Frontend:** pnpm Workspace, Vite (SPA), Expo CLI (Mobile)

### Docker (Lokale Entwicklung)
**Services (`infrastructure/hopps-app/docker-compose.yaml`):**
- `org` - Organization Service (Host **8101** → 8080, Image `ghcr.io/hopps-app/hopps/org`)
- `az-document-ai` - Document Analysis (8100)
- `postgres` - PostgreSQL 16 (`postgres:16-alpine`, 5432)
- `keycloak` - offizielles Keycloak (`quay.io/keycloak/keycloak:26.4.7`, 8092)
- `minio` - S3-kompatibler Objektspeicher (9000/9001, nur localhost)

Hinweis: Der `zugferd`-Service ist nicht Teil dieses Compose-Files. Weitere Compose-Setups: `docker-compose-infra-only.yaml`, `docker-compose.authentik.yaml`, `docker-compose.local-storage.yaml` (ersetzt MinIO durch ein lokales Volume).

**Storage-Backend umschalten:** Im Dev-Mode und in Tests startet Quarkus für S3 automatisch LocalStack
(Dev Services, Testcontainers). Mit `HOPPS_STORAGE_TYPE=local` werden Dateien stattdessen unter
`HOPPS_STORAGE_LOCAL_ROOT` abgelegt; dann zusätzlich `QUARKUS_S3_DEVSERVICES_ENABLED=false` setzen, damit
kein LocalStack-Container mehr hochgefahren wird. Die Testsuite läuft bereits auf `local`; nur
`S3FileStorageTest` schaltet per Profil auf S3 zurück.

**Benötigte Umgebungsvariablen:**
```bash
HOPPS_AZURE_DOCUMENT_AI_ENDPOINT
HOPPS_AZURE_DOCUMENT_AI_KEY
HOPPS_AZURE_OPENAI_RESOURCE_NAME
HOPPS_AZURE_OPENAI_DEPLOYMENT_NAME
HOPPS_AZURE_OPENAI_KEY
```

**hopps' eigener Mailer** (`QUARKUS_MAILER_HOST`, `_PORT`, `_START_TLS`, `_USERNAME`, `_PASSWORD`, `_FROM`): nötig für
Mitglieder-Einladungen. Wer eingeladen wird und schon ein hopps-Konto hat, bekommt den Hinweis von hopps selbst
(`MembershipNotifier`), nicht vom Identity Provider (dessen SMTP ist getrennt konfiguriert). Ohne funktionierenden Mailer
wird jede solche Einladung `INVITATION_FAILED`. Außerdem genutzt für die Registrierungs-Benachrichtigung
(`HOPPS_REGISTRATION_NOTIFICATION_RECIPIENTS`). Im Docker-Compose-Setup mit Keycloak-Overlay standardmäßig `mailpit`.

### Authentik als Identity Provider lokal testen

Der Login läuft über **Keycloak** (via Quarkus Keycloak Dev Services), und Keycloak brokert per OIDC zu **Authentik**. Um die "Log in with Authentik"-Schaltfläche im Custom-Theme (`frontend/keycloak-theme`) end-to-end zu testen, müssen drei Dinge zusammenpassen: das Theme-Image, die Realm-Konfiguration und die laufende Authentik-Instanz.

> **Hinweis:** Die hier beschriebene Verdrahtung (`devservices.image-name`, `loginTheme` im Realm, der `authentik`-IdP-Eintrag, das Custom-`Login.tsx`) ist ggf. noch **nicht committet**. Falls diese Konfiguration im Repo fehlt, muss sie zuerst wie unten beschrieben angelegt werden.

**Wie es verdrahtet ist:**
- Keycloak wird **nicht** aus docker-compose gestartet, sondern von **Quarkus Keycloak Dev Services** (`%dev`), auf **Port 8554** (`quarkus.keycloak.devservices.port`), Realm **`quarkus`** (importiert aus `backend/app.hopps.org/src/main/resources/quarkus-realm.json`).
- Damit das Custom-Login-Theme in Dev Services erscheint, nutzt Quarkus ein eigenes Keycloak-Image statt des Standard-Images:
  `%dev.quarkus.keycloak.devservices.image-name=hopps-keycloak-theme:local`.
  Dieses Image existiert **nur lokal** (kein Registry-Pull) — es muss vorher gebaut werden, sonst schlägt der Dev-Start mit Image-Pull-Fehler fehl (es gibt **kein** Fallback auf das Standard-Keycloak).
- Das Realm braucht `"loginTheme": "hopps-login-theme"` (sonst Standard-Login) und den `identityProviders`-Eintrag mit `alias: authentik`.
- Authentik läuft aus der eigenen Datei `infrastructure/hopps-app/docker-compose.authentik.yaml` (Services `authentik-server`/`-worker`/`-postgres`/`-redis`) auf **Port 9000**. Admin: `akadmin` / `akadmin` (`AUTHENTIK_BOOTSTRAP_PASSWORD`).

**Ablauf zum Testen:**
1. **Theme-Image bauen** (nach jeder Theme-Änderung neu):
   ```bash
   cd frontend/keycloak-theme
   pnpm install --ignore-workspace --ignore-scripts   # standalone: NICHT Teil des frontend-Workspaces
   docker build -t hopps-keycloak-theme:local .
   ```
2. **Dev Services auf das Theme-Image zeigen lassen** — folgende Zeile in `backend/app.hopps.org/src/main/resources/application.properties` eintragen (falls noch nicht vorhanden):
   ```properties
   %dev.quarkus.keycloak.devservices.image-name=hopps-keycloak-theme:local
   ```
   Zusätzlich im Realm `quarkus-realm.json` `"loginTheme": "hopps-login-theme"` setzen und den `authentik`-IdP-Eintrag (`identityProviders`) anlegen.
3. **Authentik hochfahren** (eigene Compose-Datei, lässt die Haupt-`docker-compose.yaml` unberührt):
   ```bash
   cd infrastructure/hopps-app
   docker compose -f docker-compose.authentik.yaml up -d
   ```
   Dann in Authentik (http://localhost:9000, `akadmin`/`akadmin`) einen **OIDC-Provider + Application** für Keycloak anlegen und als Redirect-URI **`http://localhost:8554/realms/quarkus/broker/authentik/endpoint`** hinterlegen. `clientId`/`clientSecret` von dort in den `authentik`-Eintrag in `quarkus-realm.json` übernehmen.
4. **Backend im Dev-Mode starten** (zieht das lokale Theme-Image in den Dev-Services-Keycloak):
   ```bash
   cd backend/app.hopps.org
   ./mvnw quarkus:dev
   ```
5. **Login testen:** SPA auf `http://localhost:5173/` starten und einloggen — oder direkt die Keycloak-Login-Seite über einen gültigen Client öffnen:
   ```
   http://localhost:8554/realms/quarkus/protocol/openid-connect/auth?client_id=quarkus-app&redirect_uri=http://localhost:5173/&response_type=code&scope=openid
   ```
   Der "Authentik"-Button muss erscheinen; Klick → Redirect zu Authentik → zurück über `.../broker/authentik/endpoint` → zurück zur SPA.

**Wichtige Fallstricke (URL-Hosts sind bewusst unterschiedlich):**
- `authorizationUrl` nutzt einen **browser-erreichbaren** Host (`authentik.local:9000` bzw. `localhost:9000`) — muss vom **Browser** auflösbar sein.
- `tokenUrl`/`userInfoUrl`/`issuer` nutzen `host.docker.internal:9000` — muss aus dem **Keycloak-Container** erreichbar sein.
- Der Authentik-`issuer` muss **exakt** (inkl. abschließendem `/`) mit dem Wert unter `.well-known/openid-configuration` übereinstimmen.
- Der Principal wird aus dem `email`-Claim gemappt (`quarkus.oidc.token.principal-claim=email`) — Authentik muss eine (verifizierte) `email` ausliefern.
- **Nur `%dev`:** Der `image-name`-Override und der ganze Authentik-Broker-Flow betreffen ausschließlich den Dev-Mode. In JUnit-Tests spielt das Login-Theme keine Rolle (Tests holen Tokens direkt, rendern nie die Login-Seite).

### CI/CD (GitHub Actions)
- **Backend Workflow (`backend.yml`):** Matrix Build für 4 Services (org, az-document-ai, zugferd, chatbot), Docker Push zu GHCR; `deploy: false` am Chatbot verhindert den hopps.cloud-Deploy-Trigger, bis er dort deploybar ist
- **Frontend Workflow (`frontend.yml`):** Lint, Test, Build, Docker Push; separater `api-client.yml` und `keycloak.yml`
- **Auto-Deployment:** zu dev environment bei main branch
- **Container Registry:** ghcr.io/hopps-app/hopps
- **Weitere Workflows:** SonarQube-, Dependency-Track-Analyse, `helm-release.yaml`, `claude-code-review.yml`

### Releases (release-please)
- Eine Version für die gesamte App: Tag `vX.Y.Z` → alle Images (`org`, `az-document-ai`, `zugferd`, `frontend`, `admin`, `hopps-keycloak`) bekommen den Tag `X.Y.Z`. Wird u. a. vom Co-op-Cloud-Recipe (Kollicloud) konsumiert.
- `release.yml` hält einen PR `chore(main): release X.Y.Z` offen (Changelog aus den Commit-Titeln). **Merge dieses PRs = Release:** Tag + GitHub Release werden erstellt, danach startet `release.yml` die Image-Workflows per `workflow_dispatch` auf dem Tag (ein mit `GITHUB_TOKEN` erstellter Tag triggert keine anderen Workflows).
- PR-Titel müssen Conventional Commits folgen (`feat(scope): ...`, `fix: ...`, `feat!:` für Breaking Changes), geprüft durch `pr-title.yml`. `feat` → Minor, `fix` → Patch.
- Breaking Changes an Konfiguration/Env-Vars im Squash-Commit mit `BREAKING CHANGE: ...` im Body markieren (→ eigener Abschnitt im Changelog, Major-Bump).
- **Upgrade Notes für Betreiber:** Bei jedem Update des Release-PRs entwirft Claude (`claude-code-action`, Secret `CLAUDE_CODE_OAUTH_TOKEN`) Hinweise zu Konfiguration, Migrationen und Deployment und postet sie als Kommentar am Release-PR. Das läuft in `upgrade-notes.yml`, das `release.yml` per `workflow_dispatch` startet (`claude-code-action` unterstützt keine `push`-Events). Der Kommentar kann vor dem Merge bearbeitet werden; beim Release wird der Teil zwischen den Markern oben in die GitHub Release Notes gesetzt. Anweisungen: `.github/release-notes/upgrade-notes.md`. Nutzerseitige Release Notes (i18n, "What's new" im SPA) sind noch nicht umgesetzt; das JSON-Schema im Workflow ist die Stelle, um sie zu ergänzen.
- Builds auf `main` behalten die Run-Number-Tags (Dev-Deployment in `hopps.cloud`). Der Helm-Chart wird weiterhin separat versioniert.
- Der Image-Tag `TAG` in `infrastructure/hopps-app/.env.example` und die Defaults in den Compose-Files werden vom Release-PR mitgezogen (`extra-files`, Marker `x-release-please-version`). Neue Hopps-Images in Compose-Files bekommen denselben Marker und einen Eintrag in `extra-files`.
- Konfiguration: `release-please-config.json`, `.release-please-manifest.json`.

### Kubernetes/Helm
**Chart:** `/charts/hopps` (Version 0.4.1)
**Dependencies:** KeycloakX (codecentric, v7.0.1), PostgreSQL (bitnami, v16.4.5)

#### WICHTIG: Chart-Änderungen für das `hopps.cloud`-Repo verfügbar machen

Das GitOps-Repo **`hopps.cloud`** deployt hopps über eine Flux-`HelmRelease`, die eine
**feste Chart-Version** aus der OCI-Registry `oci://ghcr.io/hopps-app/hopps` pinnt. Der
Publish-Workflow `helm-release.yaml` veröffentlicht den Chart bei Push auf `charts/hopps/**`
unter genau der Version aus `charts/hopps/Chart.yaml` (`version:`) — er bumpt sie **nicht**
automatisch.

**Deshalb wird jede Änderung an `charts/hopps/**` (Templates *oder* `values.yaml`) in
`hopps.cloud` erst sichtbar, wenn die Chart-Version erhöht und dort nachgezogen wird.**
Reihenfolge einhalten (sonst findet Flux den Chart-Tag nicht):

1. **hopps-Repo:** `charts/hopps/Chart.yaml` → `version:` erhöhen (SemVer, z. B. `0.2.9 → 0.2.10`).
2. Nach Merge auf `main` publiziert der Workflow `helm-release.yaml` den neuen Chart-Tag in die OCI-Registry.
3. **hopps.cloud-Repo:** in den betroffenen Overlays
   `infrastructure/hopps/overlays/{prod,demo,dev}/helm-release.yaml` das Feld
   `spec.chart.spec.version` auf die **neue** Version setzen. Flux zieht dann den neuen Chart
   und rendert neue/geänderte `values` (z. B. zusätzliche `frontend.envVars`).

> Reine `values`-Overrides in der `HelmRelease` selbst (ohne Chart-Änderung) greifen zwar auch
> ohne Version-Bump beim nächsten Reconcile — sobald aber der Chart (Template/`values.yaml`)
> selbst geändert wurde, ist der Bump zwingend. Im Zweifel immer bumpen.

## Testing

### Backend
- **Framework:** JUnit 5, REST Assured, Mockito
- **Mocking:** WireMock für HTTP
- **Test Data:** Instancio 5.4.0
- **Contract Testing:** Pact
- **Coverage:** Jacoco → SonarCloud
- **Struktur:** Unit Tests + Integration Tests (IT suffix)

### Frontend
- **SPA:** Vitest 3.2, React Testing Library
- **Mobile:** Jest mit jest-expo
- **Contract Testing:** Pact Foundation
- **Command:** `pnpm run validate` (lint + test)

### Pact Contract Testing
- Consumer-Tests: `frontend/api-client/src/pact/` (z.B. `InvoicesService.pact.test.ts`); Backend nutzt zusätzlich `au.com.dius.pact.consumer` (pact-jvm)
- Generierte Pacts landen in einem `pacts/`-Verzeichnis (nicht im Repo eingecheckt)
- Stub Server für lokale Entwicklung: `pnpm run stubs` in `frontend/spa` (pact-stub-server auf Port 8090)

## Wichtige Konventionen

### Backend Code-Organisation (Vertical Slice — umgesetzt)
Der org-Service ist nach Feature-Slices organisiert (`organization`, `member`, `bommel`, `category`,
`transaction`, `document`, `bankimport`, `statistics`) plus ein `shared`-Paket. Typische Slice-Struktur:
```
src/main/java/app/hopps/{feature}/
├── api/           - REST Endpoints (@Path); DTOs liegen unter api/dto/
├── domain/        - Entities, Domain Models
├── repository/    - Panache Repositories
├── service/       - Business Logic (nicht in jedem Slice vorhanden)
└── model/         - Input-/Value-Typen (z.B. BommelInput, OrganizationInput)
```
Hinweise: DTOs liegen unter `api/dto/` (nicht als Top-Level-`dto/`). `service/` existiert nur in
größeren Slices (organization, document, bankimport, statistics). `shared/` enthält u.a.
`bootstrap`, `infrastructure/storage`, `security`, `validation`.

### API-Entwicklung
- OpenAPI/Swagger verfügbar unter `/q/swagger-ui`
- Specs unter `target/openapi/openapi.json`
- REST Assured für API-Tests
- Keycloak-Integration für Auth

### Frontend-Entwicklung
- Komponenten in `components/ui/` folgen shadcn/ui Patterns
- State Management mit Zustand
- API Calls via React Query
- i18n für alle User-facing Strings
- Route Guards für geschützte Routen

## Dokumentation
- **Main README:** Projekt-Übersicht, Setup
- **Service READMEs:** Spezifische Setup-Anleitungen
- **Architektur:** `/architecture/hopps/architecture.drawio`
- **Hoppler (KI-Assistent):** Architektur in `/architecture/hoppler/architecture.md` (C4, Flow, Sequenzen; Mermaid), ADRs in `/architecture/hoppler/adr/`, Spec in `/specs/hoppler/spec.md`
- **Agent-Skills:** `.agents/skills/` ist der toolübergreifende Ort für Skills; `.claude/skills/<name>` verweist per Symlink darauf (z. B. `c4-architecture`)
- **Frontend:** `frontend/FRONTEND_REFACTORING_PLAN.md`
- **Wissensdatenbank (Produkt/Vertrieb):** `docs/wissensdatenbank/` – siehe nächster Abschnitt

## Wissensdatenbank & Kundenanfragen

**Wenn ein Anforderungsdokument, Fragebogen, eine User-Story-Liste oder Interview-Fragen eines
Vereins/Verbands/Interessenten übergeben werden** (typisch: PDF/Word aus OneDrive
`General - Hopps/01_Produkt/Interviews/`), oder gefragt wird „Kann Hopps X?":

1. Skill **`anforderungen-beantworten`** (`.claude/skills/anforderungen-beantworten/SKILL.md`) nutzen.
2. Fakten aus **`docs/wissensdatenbank/`** nehmen – Einstieg `README.md`:
   - `02-funktionsumfang.md` – Feature-Katalog mit Status (✅ 🟡 🔜 💡 ❌ ❓) und Code-Belegen
   - `03-technik-hosting-datenschutz.md` – Hosting-Orte, Sub-Dienstleister, SSO, Self-Hosting, Aufbewahrung
   - `06-glossar.md` – Kundensprache → Hopps-Begriffe (z. B. Anlass → Bommel, Quittung → Beleg)
   - `07-antwort-leitfaden.md` – Aufbau des Antwortdokuments (docx, Ablage im OneDrive)
3. Wesentliche Aussagen im Code gegenprüfen, offene Punkte (❓: Preise, SLA, Zusagen) beim User klären.
4. Danach Wissensdatenbank anonymisiert ergänzen (FAQ, Glossar, Wunschliste in Roadmap).

**Regeln:**
- Das Repo ist **öffentlich** → keine Kundennamen mit Gesprächsinhalten, Angebote, Personendaten
  in `docs/wissensdatenbank/`. Kundenspezifische Antworten nur im OneDrive.
- **Bei Feature-Änderungen** (neue Endpoints, Rollen, Exporte, Sprachen, Währungen …) die betroffene
  Zeile in `docs/wissensdatenbank/02-funktionsumfang.md` im selben PR aktualisieren (Status + Beleg + Stand-Datum).

## Wichtige Hinweise für AI-Assistenten

### Schreibweise des Produktnamens:
**hopps wird immer klein geschrieben**, auch am Satzanfang und in Überschriften, in allen Sprachen. Das gilt für alles, was
Menschen lesen: UI-Texte und Übersetzungen (`de.json`, `en.json`, `uk.json`), Antworten und Prompts des Chatbots,
Fehlermeldungen, API-Beschreibungen (`@Operation`), Doku, Commit-Messages und PR-Texte.
- Richtig: „hopps schickt eine Einladung“, „in hopps anmelden“, „hopps-Assistent“.
- Unverändert bleiben Code-Bezeichner und feste Namen: Klassen (`HoppsAssistant`), HTTP-Header (`X-Hopps-Internal-Token`),
  Umgebungsvariablen (`HOPPS_*`), Pakete und Repository-/Organisationsnamen (`app.hopps`, `hopps-app/hopps`).

### Bei Backend-Änderungen:
1. Folge dem etablierten Vertical Slice Architecture Pattern (siehe "Backend Code-Organisation")
2. Verwende konsistente Package-Benennung (`api/` statt `endpoint/`)
3. Vermeide Code-Duplikation - extrahiere zu common package
4. DTOs als Records (nicht Classes), in `api/dto/`, benannt nach ihrer Rolle: `…Request` (Eingabe, z. B. `StartConversationRequest`), `…Response` (Ausgabe, z. B. `BankAccountResponse`), im Slice-`model/` `…Input`. Kein `Dto`-Suffix, kein Name ohne Rollenendung
5. Alle DB-Änderungen als Flyway Migrations
6. Tests in entsprechender Struktur anlegen
7. Jeden Endpoint absichern wie unter "Berechtigungen im Backend" beschrieben

### Berechtigungen im Backend (org-Service):
Code prüft **Permissions, nie Rollen**. Eine Rolle (`member/domain/Role`) ist nur ein Bündel von Permissions
(`member/domain/Permission`); eine neue Rolle ändert keine einzige Prüfung. Rollen liegen in der hopps-DB pro
Organisation, nicht beim Identity Provider. 

1. **Jeder Endpoint nennt, was er braucht.** `quarkus.security.jaxrs.deny-unannotated-endpoints=true` sperrt jeden
   Endpoint ohne Annotation.
   - Fachliche Endpoints: `@PermissionsAllowed(Permission.Names.XYZ)` an **jeder Methode**, keine Annotation auf
     Klassenebene. Lesen braucht `VIEW_BOOKKEEPING`, `POST`/`PUT`/`PATCH`/`DELETE` mindestens `EDIT_BOOKKEEPING`.
   - `@Authenticated` nur für Daten des eigenen Kontos, `@PermitAll` nur für öffentliche Endpoints (Upload-Link,
     `/instance`, Health), `@RolesAllowed("admin")` für `/admin/*`.
   - `EndpointSecurityTest` prüft diese Regeln beim Build.
2. **Die Annotation prüft nur die Rolle.** `shared/security/MemberPermissionCheckers` (Quarkus `@PermissionChecker`)
   gewährt eine Permission, wenn die Rolle des Members in seiner Organisation sie enthält (`AccessService`).
   Neue Permission: Enum-Wert plus Konstante in `Permission.Names`, Checker-Methode in `MemberPermissionCheckers`
   (mit `@Blocking` und `@ActivateRequestContext`, sonst gibt es ein stilles 403 ohne Log), Zuordnung in `Role`.
   Beispiel: Kategorien pflegen Besitzer und Admins (`MANAGE_CATEGORIES`), Vorgaben festlegen nur Besitzer
   (`MANAGE_CATEGORY_PRESETS`).
3. **Im Endpoint bzw. Service erneut prüfen, auf welche Daten zugegriffen wird.** Die Annotation weiß nicht, welche
   Organisation oder welcher Bommel betroffen ist.
   - Entities nur über org-gescopte Repository-Methoden laden (z. B. `findByIdScoped`); gehört die Entity zu einer
     anderen Organisation, `404` liefern.
   - Braucht eine Operation eine Permission auf eine bestimmte Organisation (z. B. Members verwalten), zusätzlich
     `accessService.require(member, Permission.X, organization)` aufrufen.
4. **Tests:** Die Rollen-Matrix in `EndpointSecurityTest` ruft jeden `@PermissionsAllowed`-Endpoint einmal pro Rolle
   auf und erwartet `403` genau dort, wo der Rolle die Permission fehlt. Neue Endpoints sind damit automatisch
   abgedeckt, keine eigene Testdatei pro Endpoint. Neue Rolle: Member mit dieser Rolle in Organisation 4 der
   Testdaten (`testdata.yaml`) anlegen und eine Testmethode in der Matrix ergänzen.

### Bei Frontend-Änderungen:
1. Neue UI-Komponenten in `components/ui/`
2. Verwende TypeScript strict mode
3. **Alle Strings via i18next** - siehe Internationalisierung weiter unten
4. State Management mit Zustand
5. Forms mit React Hook Form + Zod Validation
6. Teste mit Vitest + React Testing Library

### Internationalisierung (i18n):
**WICHTIG:** Hopps ist eine mehrsprachige Anwendung mit primärer Unterstützung für Deutsch und Englisch.

**Strikte Regeln:**
1. **Keine Hart-kodierten Texte:** NIEMALS direkte Texte im Code hinterlegen, die vom Benutzer gesehen werden können
2. **Immer i18next verwenden:** Alle User-facing Strings MÜSSEN über `t('translation.key')` geladen werden
3. **Mindestens zwei Sprachen:** Jeder neue Text benötigt SOWOHL deutsche ALS AUCH englische Übersetzung (Ukrainisch/`uk.json` nach Möglichkeit ebenfalls pflegen)
4. **Konsistente Keys:** Verwende aussagekräftige, hierarchische Translation Keys (z.B. `organization.settings.structure`)
5. **Neutrale Ansprache im Deutschen:** Kein „Sie“, kein „du“ und kein Imperativ („Prüfe …“). Anweisungen im Infinitiv formulieren (z.B. „Bitte alle Pflichtfelder ausfüllen“, „Diese Kategorie wirklich löschen?“). `src/locales/__tests__/de-address.test.ts` prüft `de.json` auf Anredepronomen.
6. **Englisch in amerikanischer Schreibweise:** „organization“, „analyze“, „color“. „you“ ist im Englischen in Ordnung.

**Übersetzungs-Dateien** (flache JSON-Dateien, konfiguriert in `src/i18n.ts`, Default `en`):
- Deutsch: `/frontend/spa/src/locales/de.json`
- Englisch: `/frontend/spa/src/locales/en.json`
- Ukrainisch: `/frontend/spa/src/locales/uk.json`

**Beispiel - FALSCH:**
```tsx
<Button>Speichern</Button>
<h3>Organisationsstruktur:</h3>
```

**Beispiel - RICHTIG:**
```tsx
const { t } = useTranslation();
<Button>{t('common.save')}</Button>
<h3>{t('organization.settings.structure')}:</h3>
```

**Bei neuen Features:**
1. Erstelle Translation Keys in beiden Sprachdateien
2. Verwende `useTranslation()` Hook in Komponenten
3. Gruppiere Keys logisch (z.B. alle `organization.*` zusammen)
4. Dokumentiere Kontext bei mehrdeutigen Begriffen

### Bei API-Änderungen:
**WICHTIG:** Folge dem API Client Workflow (siehe "API Client Workflow" oben)

1. **Swagger-Annotationen hinzufügen:** Jeder Endpoint MUSS mit `@Operation`, `@APIResponse`, `@Parameter` dokumentiert werden
2. **Backend bauen:** `./mvnw compile` oder `./mvnw package` um OpenAPI-Spec zu generieren
3. **API Client regenerieren:** `cd frontend/api-client && pnpm run generate-local`
4. **Neue Methoden verwenden:** Importiere die generierten Typen und Methoden aus `@hopps/api-client`
5. **NIEMALS:** Direkte fetch/axios Calls zum Backend - immer den API Client verwenden
6. Pact Tests für Consumer/Provider aktualisieren
7. Berechtigungen beachten (siehe "Berechtigungen im Backend")
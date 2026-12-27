# Vereins-Präfix in der API und Mandantenprüfung – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** (1) Endpoints, die über eine ID im Pfad Daten eines fremden Vereins liefern oder ändern, prüfen den Verein. (2) Der Verein einer Anfrage steht künftig im Pfad (`/v/{slug}/…`) statt im Header `X-Hopps-Organization`.

**Architecture:** Beide Änderungen bauen auf `OrganizationResolver` (Teil 1). (1) Statistik- und Bommel-Endpoints vergleichen Pfad-IDs mit dem Verein der Anfrage (`OrganizationContext`) bzw. laden Bommel über `BommelRepository.findInOrganization`. (2) Ein zentraler Filter auf HTTP-Ebene erkennt das Präfix `/v/{slug}`, merkt sich den Slug für die Anfrage und leitet auf den Pfad ohne Präfix weiter; die Resources bleiben unverändert. `RequestedOrganization.slug()` liest den Slug aus dem Präfix statt aus dem Header. Der API-Client fügt das Präfix zentral in jede URL ein.

**Tech Stack:** Quarkus 3 (Quarkus REST, Vert.x), React 19, NSwag-Client, Vitest, JUnit 5 + REST Assured + Hamcrest.

**Spec:** `docs/superpowers/specs/2026-11-27-verbandsebene-design.md` („Teil 1: Vereinswechsel“: „Wie die Anfrage den Verein nennt (Header mit Slug, URL-Präfix o. ä.) … Bedingung ist nur: Jede vereinsbezogene Anfrage ist eindeutig einem Verein zugeordnet und wird serverseitig gegen den Zugang geprüft.“). Entscheidung des Users am 2026-12-01: URL-Präfix statt Header; Header entfällt.

## Global Constraints

- Präfix exakt `/v/{slug}`, gefolgt vom bisherigen Pfad (z. B. `/v/buehnefrei-ev/transactions`). Kein Header `X-Hopps-Organization` mehr (Backend liest ihn nicht, Client sendet ihn nicht, Konstante `ORGANIZATION_HEADER` entfällt).
- Anfragen ohne Präfix verhalten sich wie bisher ohne Header: zuletzt gewählter Verein, sonst älteste Mitgliedschaft (Mobile-App, öffentliche Endpoints, WebSocket).
- Präfix mit Verein ohne Zugang oder unbekanntem Slug → 403 `ORGANIZATION_NOT_ACCESSIBLE` (wo der Code heute ankommt), nie stiller Rückfall.
- Für Pfade mit Präfix gelten exakt dieselben Sicherheitsregeln wie ohne (`quarkus.http.auth.permission.*`, `@PermissionsAllowed`, `TenancyRequestFilter`, `deny-unannotated-endpoints`).
- Fremde IDs im Pfad antworten 404 wie unbekannte IDs (keine Auskunft, ob es sie gibt).
- Tooling: vor `compile` `./mvnw.cmd formatter:format`; Ergebnisse aus `target/surefire-reports`; Frontend-Tools direkt per `node node_modules/...`; keine AssertJ.

## Review Focus

1. Ein Mitglied von A ruft `GET /statistics/organizations/{id von B}` auf → 404, keine Zahlen von B.
2. `GET/PUT/DELETE /bommel/{id}` und `/bommel/move/...` mit Bommel eines fremden Vereins → 404, nichts geändert.
3. `/v/kaeltekrieger/transactions` für jemanden ohne Zugang → 403, keine Daten des Standardvereins.
4. Öffentliche Endpoints (`/instance`, `/health`, `/public/...`, `POST /organization`) funktionieren weiter ohne Präfix; `/q/*` unverändert.
5. Präfix auf einem Pfad, den es nicht gibt (`/v/buehnefrei-ev/gibtsnicht`) → 404, nicht 500.

---

### Task 1: Mandantenprüfung für Statistik und Bommel

**Files:**
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/statistics/api/StatisticsResource.java` (`/organizations/{orgId}`, `/organizations/{orgId}/bommels`, `/bommels/{bommelId}`), `statistics/service/StatisticsService.java` (Z. ~81 `findById`)
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/bommel/api/BommelResource.java` (`checkUserHasPermission` TODO; alle Endpoints mit Bommel- oder Organisations-ID im Pfad, inkl. `/root/{orgId}`, `/move/{id}/to/{newParentId}`)
- Test: `backend/app.hopps.org/src/test/java/app/hopps/shared/security/CrossOrganizationAccessTests.java`

**Interfaces:**
- Consumes: `OrganizationContext.getCurrentOrganization()`, `BommelRepository.findInOrganization(long, Organization)` (existiert, wirft heute 400 bei fremder/unbekannter ID).
- Produces: für Pfad-IDs eine Variante, die 404 wirft (z. B. `BommelRepository.findInOrganizationOrNotFound(long, Organization)`), damit fremde IDs wie unbekannte aussehen; `findInOrganization` (400, für IDs aus Request-Bodies) bleibt.

- [ ] **Step 1: Failing Tests** (Fixture wie `OrganizationSwitchingTests`: Emanuel, Besitzer in `gruenes-herz-ev`, ohne Mitgliedschaft in `kaeltekrieger`)

```java
@Test void foreignOrganizationStatisticsAreNotFound()      // GET /statistics/organizations/{kaeltekrieger.id} → 404
@Test void foreignOrganizationBommelStatisticsAreNotFound() // GET /statistics/organizations/{kaeltekrieger.id}/bommels → 404
@Test void foreignBommelStatisticsAreNotFound()            // GET /statistics/bommels/{bommel of kaeltekrieger} → 404
@Test void foreignBommelCannotBeReadChangedMovedOrDeleted() // GET/PUT/DELETE /bommel/{id}, /bommel/{id}/children, /bommel/move/{id}/to/{own}, /bommel/move/{own}/to/{foreign} → 404; danach in der DB unverändert
@Test void foreignRootBommelIsNotFound()                   // GET /bommel/root/{kaeltekrieger.id} → 404
@Test void ownOrganizationStillWorks()                     // dieselben Aufrufe mit eigenen IDs → 200/2xx
```

- [ ] **Step 2: Tests laufen lassen, sie schlagen fehl** — `./mvnw.cmd formatter:format; ./mvnw.cmd -q test -Dtest=CrossOrganizationAccessTests` → FAIL (200 mit fremden Daten).
- [ ] **Step 3: Prüfungen umsetzen** (Organisation aus der Anfrage, nicht aus dem Pfad; `orgId` ≠ aktueller Verein → 404).
- [ ] **Step 4: Tests bestehen** — gleicher Befehl → PASS; zusätzlich `-Dtest='*Statistic*,*Bommel*,EndpointSecurityTest,OrganizationSwitchingTests'` grün.
- [ ] **Step 5: Commit** `fix(security): check the organization of ids in statistics and bommel endpoints`

---

### Task 2: Verein im Pfad statt im Header

**Files:**
- Create: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/OrganizationPathPrefix.java` (Filter auf HTTP-Ebene)
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/RequestedOrganization.java` (Slug aus dem Präfix statt aus dem Header)
- Modify: Tests, die den Header setzen (`OrganizationSwitchingTests`, `CrossOrganizationAccessTests`, ggf. weitere: `grep -rn "X-Hopps-Organization\|RequestedOrganization.HEADER" backend/app.hopps.org/src/test`), Swagger-Beschreibungen, die den Header nennen
- Modify: `frontend/api-client/src/AuthenticatedHttpClient.ts`, `ApiService.ts`, `index.ts`
- Modify: SPA-Stellen und Tests, die `ORGANIZATION_HEADER` oder den Header nennen (`grep -rn "ORGANIZATION_HEADER\|X-Hopps-Organization" frontend/spa/src frontend/api-client/src`)
- Modify: `docs/superpowers/specs/2026-11-27-verbandsebene-design.md` (Abschnitt „Dem Builder überlassen“: Entscheidung Präfix dokumentieren), `docs/wissensdatenbank/02-funktionsumfang.md` falls die Zeile den Header nennt
- Test: `backend/app.hopps.org/src/test/java/app/hopps/shared/security/OrganizationPathPrefixTests.java`, `frontend/api-client` bzw. SPA-Test für das URL-Präfix

**Interfaces:**
- Consumes: `OrganizationResolver.resolve(Member, Optional<String>)`.
- Produces: `RequestedOrganization.PREFIX = "/v/"`; `RequestedOrganization.slug()` liefert den Slug aus dem Präfix (leer ohne Präfix oder ohne HTTP-Anfrage). API-Client: `ApiServiceOptions.getOrganizationSlug` bleibt, wirkt aber als URL-Präfix: `fetch` ersetzt den Anfang `orgBaseUrl` durch `orgBaseUrl + '/v/' + encodeURIComponent(slug)`; ohne Slug unverändert.

- [ ] **Step 1: Failing Backend-Tests**

```java
@Test void prefixSelectsOrganization()          // GET /v/buehnefrei-ev/organization/my → 200, slug buehnefrei-ev
@Test void prefixWithoutAccessIsForbidden()     // GET /v/kaeltekrieger/organization/my → 403 ORGANIZATION_NOT_ACCESSIBLE; /v/gibt-es-nicht/... ebenso
@Test void permissionsFollowThePrefix()         // PUT /v/buehnefrei-ev/organization/my (Leser:in dort) → 403, Name unverändert
@Test void prefixedListIsScoped()               // GET /v/buehnefrei-ev/transactions nur Daten von buehnefrei-ev
@Test void headerIsIgnored()                    // Header X-Hopps-Organization: buehnefrei-ev ohne Präfix → Standardverein (gruenes-herz-ev)
@Test void unprefixedPublicEndpointsStillWork() // GET /instance, GET /health ohne Login → 200
@Test void prefixedUnknownPathIsNotFound()      // GET /v/buehnefrei-ev/gibtsnicht → 404
@Test void prefixedRequestNeedsLogin()          // GET /v/buehnefrei-ev/transactions ohne Login → 401
```

- [ ] **Step 2: Tests laufen lassen, sie schlagen fehl.**
- [ ] **Step 3: Filter umsetzen.** Bevorzugt auf Vert.x-Ebene (Route-Filter mit hoher Priorität, `routingContext.reroute(rest)` und Slug in den Routing-Kontext), damit `quarkus.http.auth.permission.*`, `TenancyRequestFilter` und Resource-Matching den Pfad ohne Präfix sehen. Funktioniert das mit Security und Tests nicht, ein `@PreMatching`-JAX-RS-Filter; die Tests entscheiden. `RequestedOrganization` liest nur noch das Präfix; Header-Code und Konstante `HEADER` entfernen.
- [ ] **Step 4: Bestehende Tests auf das Präfix umstellen**, die den Header benutzen; Swagger-Texte („header X-Hopps-Organization“) auf „path prefix /v/{slug}“ ändern.
- [ ] **Step 5: Backend-Tests bestehen** — `-Dtest='OrganizationPathPrefixTests,OrganizationSwitchingTests,CrossOrganizationAccessTests,EndpointSecurityTest,SingleTenantOrganizationResourceTest,RequestedOrganizationWithoutHttpRequestTest'`.
- [ ] **Step 6: API-Client umstellen**, OpenAPI neu erzeugen nicht nötig (Endpoints unverändert); `tsc --build` (tsbuildinfo sichern/zurücklegen).
- [ ] **Step 7: SPA anpassen** (Tests, die den Header prüfen, prüfen jetzt die URL); Test: mit Auswahl `buehnefrei-ev` geht `fetch` an `…/v/buehnefrei-ev/organization/my`, ohne Auswahl an `…/organization/my`. Vitest, ESLint, tsc.
- [ ] **Step 8: Doku** (Spec-Abschnitt, Wissensdatenbank).
- [ ] **Step 9: Commits** `feat(org): name the organization in the path prefix /v/{slug} instead of a header`, `feat(api-client): put the selected organization into the url`.

---

### Task 3: Gesamtlauf

- [ ] Backend `./mvnw.cmd test` (Hintergrund), SPA Vitest, ESLint, tsc. Ergebnis im Report.

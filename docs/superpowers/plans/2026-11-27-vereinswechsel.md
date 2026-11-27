# Vereinswechsel (Teil 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Eine Person kann Mitglied in mehreren Vereinen sein und in der Web-App zwischen ihnen wechseln; jede Anfrage gilt eindeutig für einen Verein, den der Server gegen die Mitgliedschaft prüft.

**Architecture:** Die SPA schickt den Slug des gewählten Vereins im Header `X-Hopps-Organization`. Eine zentrale Klasse `OrganizationResolver` bestimmt daraus (oder ohne Header aus dem zuletzt gewählten Verein) den Verein und wirft 403, wenn kein Zugang besteht. `OrganizationContext`, `SecurityUtils` und `MemberPermissionCheckers` nutzen nur noch diesen Weg; die Repositories bleiben unverändert. Verbandszugang kommt in einem späteren Plan dazu und erweitert genau diese eine Klasse.

**Tech Stack:** Quarkus 3 (Java 21, Hibernate Panache, Quarkus REST, `@PermissionsAllowed`), Flyway, REST Assured + JUnit 5 + Hamcrest (kein AssertJ), React 19 + Zustand + Vitest, NSwag-API-Client.

**Spec:** `docs/superpowers/specs/2026-11-27-verbandsebene-design.md`, Abschnitt „Teil 1: Vereinswechsel“ (plus „Mobile“, „Einzel-Modus“).

**Basis-Branch:** `origin/feat/roles-964-profile` (enthält #963 und aktuelles `main`). Neuer Branch `feat/organization-switch`. Sobald #963/#966 in `feat/roles-and-permissions` gemergt sind, auf diesen Branch rebasen.

## Global Constraints

- Header-Name exakt `X-Hopps-Organization`, Wert = Vereins-Slug.
- Neuer Fehlercode exakt `ORGANIZATION_NOT_ACCESSIBLE` (403, JSON `{"code","message"}` wie `NoOrganizationAccessException`).
- Nennt eine Anfrage einen Verein, gibt es **keinen** stillen Rückfall auf einen anderen Verein: kein Zugang → 403.
- Ohne Header: zuletzt gewählter Verein (`member.last_organization_id`), sonst die älteste Mitgliedschaft (kleinste `member_verein.id`), sonst `NoOrganizationAccessException` wie heute.
- Alle DB-Änderungen als Flyway-Migration; nächste Nummer `V1.0.45`.
- DTOs als Java-Records; jeder neue Endpoint mit `@Operation`, `@APIResponse`, `@Parameter`, `@Schema`.
- Frontend ruft das Backend nur über `@hopps/api-client`.
- Alle sichtbaren Texte über i18next in `de.json`, `en.json`, `uk.json`; Deutsch ohne „Sie“/„du“/Imperativ, Englisch amerikanisch.
- Im Einzel-Modus gibt es nur einen Verein; der Wähler erscheint nur bei mehr als einem Verein, also dort nie.
- Mobile-App bekommt keinen Wähler; sie arbeitet ohne Header im zuletzt gewählten Verein.
- Tooling (siehe Memory „Tooling-Gotchas“): vor `compile` immer `./mvnw.cmd formatter:format`; Testergebnis aus `target/surefire-reports/TEST-*.xml`; Frontend-Tools direkt über `node node_modules/...` aufrufen.

## Review Focus

1. **Veraltete Auswahl im Browser:** Person wurde aus dem gespeicherten Verein entfernt → `myGET` antwortet 403 `ORGANIZATION_NOT_ACCESSIBLE`; die SPA löscht die Auswahl, lädt ohne Header neu und landet im nächsten Verein statt auf dem Fehlerbildschirm. (Test in Task 4.)
2. **Fremder Slug im Header bei Schreibrechten:** Mitglied A (Besitzer:in) mit Header von Verein B (dort Leser:in) → `PUT /organization/my` ist 403, und es wird nichts in A geändert. (Test in Task 1.)
3. **Gespeicherter Verein ist weg:** `last_organization_id` zeigt auf einen Verein ohne Mitgliedschaft mehr → ohne Header älteste Mitgliedschaft, kein 403. (Test in Task 1.)
4. **Header schlägt gespeicherte Auswahl:** zwei Tabs mit verschiedenen Vereinen; jede Anfrage gilt für ihren Header, unabhängig von `last_organization_id`. (Test in Task 1.)
5. **Repositories filtern im richtigen Verein:** Listen (z. B. `GET /transactions`) liefern mit Header B nur Daten von B. (Test in Task 1.)

---

### Task 1: Verein pro Anfrage auflösen (Backend)

**Files:**
- Create: `backend/app.hopps.org/src/main/resources/db/migration/V1.0.45__member_last_organization.sql`
- Create: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/RequestedOrganization.java`
- Create: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/OrganizationResolver.java`
- Create: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/OrganizationNotAccessibleException.java`
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/member/domain/Member.java` (Feld `lastOrganization`)
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/OrganizationContext.java` (`resolveOrganization`)
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/SecurityUtils.java` (`getUserOrganization`)
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/MemberPermissionCheckers.java` (`isGranted`)
- Delete: `backend/app.hopps.org/src/main/java/app/hopps/org/service/UserOrganizationService.java`; Injection in `bommel/api/BommelResource.java:42` entfernen (wird dort nicht benutzt).
- Test: `backend/app.hopps.org/src/test/java/app/hopps/shared/security/OrganizationSwitchingTests.java`

**Interfaces:**
- Produces:
  - `RequestedOrganization` (`@RequestScoped`): `public static final String HEADER = "X-Hopps-Organization";` und `Optional<String> slug()` – liest den Header aus `io.vertx.core.http.HttpServerRequest` (über `Instance<HttpServerRequest>`, leer wenn keine HTTP-Anfrage aktiv ist), getrimmt, leer bei leerem Wert.
  - `OrganizationResolver` (`@ApplicationScoped`): `Organization resolve(Member member, Optional<String> requestedSlug)` – wirft `OrganizationNotAccessibleException` (Slug ohne Zugang oder unbekannt) bzw. `NoOrganizationAccessException` (keine Mitgliedschaft). `List<Organization> accessibleOrganizations(Member member)` – sortiert nach Name. `boolean canAccess(Member member, Organization organization)`.
  - `OrganizationNotAccessibleException extends ForbiddenException` mit `public static final String CODE = "ORGANIZATION_NOT_ACCESSIBLE"`.
  - `Member.getLastOrganization()` / `setLastOrganization(Organization)` (`@ManyToOne(fetch = LAZY)`, `@JoinColumn(name = "last_organization_id")`, `@JsonIgnore`).

- [ ] **Step 1: Testklasse mit Fixture schreiben**

`OrganizationSwitchingTests` als `@QuarkusTest` nach dem Muster von `OrganizationResourceAuthorizedTests` (Flyway clean/migrate + `testdataBootstrapper.loadTestdata()` in `@BeforeEach`). Zusätzlich im `@BeforeEach` in `QuarkusTransaction.requiringNew()`: Member 2 (Emanuel, `sub` `00000000-0000-0000-0000-000000000002`, Besitzer:in in `gruenes-herz-ev`) bekommt `addOrganization(buehnefrei-ev, Role.VIEWER)`. Alle Tests laufen mit `@TestSecurity(user = "emanuel_urban@domain.none")` + `@OidcSecurity(claims = @Claim(key = "sub", value = "00000000-0000-0000-0000-000000000002"))`.

```java
@Test void headerSelectsOrganization() {
    given().header("X-Hopps-Organization", "buehnefrei-ev").get("/organization/my")
        .then().statusCode(200).body("slug", is("buehnefrei-ev"));
}
@Test void withoutHeaderFallsBackToOldestMembership() {
    given().get("/organization/my").then().statusCode(200).body("slug", is("gruenes-herz-ev"));
}
@Test void unknownOrForeignSlugIsForbidden() {
    given().header("X-Hopps-Organization", "kaeltekrieger").get("/organization/my")
        .then().statusCode(403).body("code", is("ORGANIZATION_NOT_ACCESSIBLE"));
    given().header("X-Hopps-Organization", "gibt-es-nicht").get("/organization/my")
        .then().statusCode(403).body("code", is("ORGANIZATION_NOT_ACCESSIBLE"));
}
@Test void permissionsFollowTheRequestedOrganization() {
    // Besitzer:in in gruenes-herz-ev, Leser:in in buehnefrei-ev
    given().header("X-Hopps-Organization", "buehnefrei-ev").contentType(JSON)
        .body("{\"name\":\"Umbenannt\",\"slug\":\"buehnefrei-ev\",\"type\":\"EINGETRAGENER_VEREIN\"}")
        .put("/organization/my").then().statusCode(403);
    assertEquals("Bühnefrei e.V.", organizationRepository.findBySlug("buehnefrei-ev").getName()); // Name aus testdata.yaml übernehmen
    given().header("X-Hopps-Organization", "buehnefrei-ev").get("/organization/my/permissions")
        .then().statusCode(200).body("permissions", not(hasItem("MANAGE_ORGANIZATION")));
}
@Test void headerWinsOverStoredSelection() {
    // last_organization_id = buehnefrei-ev setzen (Repository in requiringNew-Transaktion)
    given().header("X-Hopps-Organization", "gruenes-herz-ev").get("/organization/my")
        .then().statusCode(200).body("slug", is("gruenes-herz-ev"));
    given().get("/organization/my").then().statusCode(200).body("slug", is("buehnefrei-ev"));
}
@Test void storedSelectionWithoutMembershipFallsBack() {
    // last_organization_id = kaeltekrieger (keine Mitgliedschaft)
    given().get("/organization/my").then().statusCode(200).body("slug", is("gruenes-herz-ev"));
}
@Test void repositoriesScopeToRequestedOrganization() {
    // GET /transactions mit Header buehnefrei-ev: jede gelieferte Buchung gehört zu buehnefrei-ev
    // (über die Bommel-IDs aus testdata: 24–27 und deren Kinder), mit Header gruenes-herz-ev keine davon.
}
```

Den genauen Pfad und das JSON-Feld der Permissions-Antwort sowie der Transaktionsliste aus `OrganizationResource#getMyPermissions` bzw. `TransactionResource` übernehmen.

- [ ] **Step 2: Tests laufen lassen, sie schlagen fehl**

Run: `cd backend/app.hopps.org; ./mvnw.cmd formatter:format; ./mvnw.cmd -q test -Dtest=OrganizationSwitchingTests`
Expected: FAIL – `headerSelectsOrganization` liefert `gruenes-herz-ev` oder 500 (`IllegalStateException: More than one organization`).

- [ ] **Step 3: Migration `V1.0.45__member_last_organization.sql`**

```sql
ALTER TABLE member ADD COLUMN last_organization_id BIGINT REFERENCES organization (id) ON DELETE SET NULL;
```
Tabellennamen von `member`/`organization` vorher in einer bestehenden Migration prüfen.

- [ ] **Step 4: `RequestedOrganization`, `OrganizationNotAccessibleException`, `OrganizationResolver` und `Member.lastOrganization` anlegen**

`resolve`: mit Slug → Mitgliedschaft mit diesem Slug suchen (`member.getOrganizations()`), sonst `OrganizationNotAccessibleException`. Ohne Slug → `lastOrganization`, wenn `canAccess`; sonst Mitgliedschaft mit der kleinsten `MemberOrganization.id`; sonst `NoOrganizationAccessException`. Gelöschte Vereine (`deletedAt != null`) zählen nicht als zugänglich.

- [ ] **Step 5: Bestehende Stellen umstellen**

- `OrganizationContext.resolveOrganization`: `cachedOrganization = organizationResolver.resolve(member, requestedOrganization.slug())`. Die Methode gibt heute `null` zurück, wenn es keinen Verein gibt; das bleibt so, d. h. `NoOrganizationAccessException` dort fangen und `null` lassen, `OrganizationNotAccessibleException` aber durchreichen.
- `SecurityUtils.getUserOrganization`: `organizationResolver.resolve(requireMember(ctx), requestedOrganization.slug())`; die `IllegalStateException` entfällt.
- `MemberPermissionCheckers.isGranted`: Verein über `organizationResolver.resolve(member, requestedOrganization.slug())`; bei einer der beiden Exceptions `false`.
- `UserOrganizationService` löschen, Injection in `BommelResource` entfernen.

- [ ] **Step 6: Tests laufen lassen, sie bestehen**

Run: `./mvnw.cmd formatter:format; ./mvnw.cmd -q test -Dtest=OrganizationSwitchingTests`
Expected: PASS (in `target/surefire-reports/TEST-app.hopps.shared.security.OrganizationSwitchingTests.xml`: `failures="0" errors="0"`).

Falls `permissionsFollowTheRequestedOrganization` fehlschlägt, weil der Permission-Checker keinen Zugriff auf die HTTP-Anfrage hat: den Slug stattdessen über das Identity-Attribut `io.vertx.ext.web.RoutingContext` (`identity.getAttribute(RoutingContext.class.getName())`) lesen und `RequestedOrganization.slug(SecurityIdentity)` als zweite Quelle ergänzen. Der Test entscheidet, nicht die Annahme.

- [ ] **Step 7: Bestehende Sicherheits- und Organisationstests laufen lassen**

Run: `./mvnw.cmd -q test -Dtest='EndpointSecurityTest,OrganizationResource*Tests,MemberResourceTests,SingleTenantOrganizationResourceTest'`
Expected: PASS, außer `OrganizationResourceAuthorizedTests.shouldRejectSecondOrganization` (wird in Task 2 umgeschrieben).

- [ ] **Step 8: Commit**

```bash
git add backend/app.hopps.org
git commit -m "feat(org): resolve the organization per request from the X-Hopps-Organization header"
```

---

### Task 2: Endpoints für Vereinsliste und Auswahl (Backend)

**Files:**
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/member/api/MemberResource.java` (zwei Endpoints)
- Create: `backend/app.hopps.org/src/main/java/app/hopps/member/api/dto/MyOrganizationResponse.java`
- Create: `backend/app.hopps.org/src/main/java/app/hopps/member/api/dto/CurrentOrganizationInput.java`
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/organization/service/OrganizationCreationService.java` (`createOrganizationForCurrentUser`)
- Modify: `backend/app.hopps.org/src/main/java/app/hopps/organization/api/OrganizationResource.java` (`getOrganizationBySlug` Z. ~110, `{slug}/members` Z. ~336, Beschreibung von `POST /my`)
- Test: `backend/app.hopps.org/src/test/java/app/hopps/shared/security/OrganizationSwitchingTests.java` (erweitern), `backend/app.hopps.org/src/test/java/app/hopps/organization/api/OrganizationResourceAuthorizedTests.java`

**Interfaces:**
- Consumes: `OrganizationResolver.accessibleOrganizations(Member)`, `OrganizationResolver.canAccess(Member, Organization)`, `Member.setLastOrganization(Organization)` (Task 1).
- Produces:
  - `GET /member/me/organizations` → `List<MyOrganizationResponse>`; `record MyOrganizationResponse(String slug, String name, Role role, boolean current)`; `current` = der Verein, den diese Anfrage auflöst. operationId `getMyOrganizations`.
  - `PUT /member/me/current-organization` mit `record CurrentOrganizationInput(@NotBlank String slug)` → 204; 403 `ORGANIZATION_NOT_ACCESSIBLE` ohne Zugang. operationId `setMyCurrentOrganization`.

- [ ] **Step 1: Failing Tests ergänzen**

```java
@Test void listsAllOrganizationsOfTheMember() {
    given().get("/member/me/organizations").then().statusCode(200)
        .body("slug", contains("buehnefrei-ev", "gruenes-herz-ev"))   // nach Name sortiert
        .body("find { it.slug == 'buehnefrei-ev' }.role", is("VIEWER"))
        .body("find { it.slug == 'gruenes-herz-ev' }.current", is(true));
}
@Test void storesTheCurrentOrganization() {
    given().contentType(JSON).body("{\"slug\":\"buehnefrei-ev\"}").put("/member/me/current-organization")
        .then().statusCode(204);
    given().get("/organization/my").then().body("slug", is("buehnefrei-ev"));
}
@Test void refusesToStoreAForeignOrganization() {
    given().contentType(JSON).body("{\"slug\":\"kaeltekrieger\"}").put("/member/me/current-organization")
        .then().statusCode(403).body("code", is("ORGANIZATION_NOT_ACCESSIBLE"));
}
@Test void showsAnyAccessibleOrganizationBySlug() {
    given().get("/organization/buehnefrei-ev").then().statusCode(200);
    given().get("/organization/kaeltekrieger").then().statusCode(404);
}
```

In `OrganizationResourceAuthorizedTests` wird `shouldRejectSecondOrganization` zu `shouldCreateSecondOrganization`: `POST my` mit `zweiter-verein-ev` → 201; danach `GET my` ohne Header → `slug` `zweiter-verein-ev`; `GET /member/me/organizations` hat 2 Einträge.

- [ ] **Step 2: Tests laufen lassen, sie schlagen fehl**

Run: `./mvnw.cmd formatter:format; ./mvnw.cmd -q test -Dtest='OrganizationSwitchingTests,OrganizationResourceAuthorizedTests'`
Expected: FAIL (404 auf den neuen Pfaden, 409 bei zweitem Verein).

- [ ] **Step 3: Endpoints und Änderungen umsetzen**

- Beide Endpoints in `MemberResource` mit vollständiger Swagger-Doku (401, 403 mit Code). `PUT` ist `@Transactional`.
- `createOrganizationForCurrentUser`: die 409-Prüfung „already assigned to an organization“ entfällt; nach dem Anlegen `member.setLastOrganization(organization)`. `tenancyService.assertSignUpAllowed()` bleibt (Einzel-Modus unverändert).
- `getOrganizationBySlug` und `{slug}/members`: statt Vergleich mit dem eigenen Verein `organizationResolver.canAccess(member, org)`; sonst weiterhin 404.
- `@Operation`-Beschreibungen anpassen, die „the organization the current user is assigned to“ sagen: „the organization this request acts in (header X-Hopps-Organization, otherwise the last selected one)“ – mindestens bei `GET /organization/my`, `GET /organization/my/permissions`, `GET /member/me`.

- [ ] **Step 4: Tests laufen lassen, sie bestehen**

Run: `./mvnw.cmd -q test -Dtest='OrganizationSwitchingTests,OrganizationResourceAuthorizedTests,SingleTenantOrganizationResourceTest,EndpointSecurityTest'`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/app.hopps.org
git commit -m "feat(org): list my organizations, store the current one, allow a further organization"
```

---

### Task 3: API-Client schickt den Vereins-Header

**Files:**
- Modify: `frontend/api-client/src/AuthenticatedHttpClient.ts`
- Modify: `frontend/api-client/src/ApiService.ts`
- Regenerate: `frontend/api-client/src/services/OrgService.ts`

**Interfaces:**
- Consumes: OpenAPI aus Task 2 (`getMyOrganizations`, `setMyCurrentOrganization`).
- Produces: `IConfig.getOrganizationSlug?: () => string | undefined` und `ApiServiceOptions.getOrganizationSlug?: () => string | undefined`; bei gesetztem Wert setzt `fetch` den Header `X-Hopps-Organization`, auch beim Wiederholen nach Token-Refresh. Exportierte Konstante `ORGANIZATION_HEADER = 'X-Hopps-Organization'` aus `index.ts`. Generierte Methoden `getMyOrganizations()` und `setMyCurrentOrganization(body)`, Typ `MyOrganizationResponse`.

- [ ] **Step 1: Header-Unterstützung umsetzen** (keine eigenen Tests im api-client vorhanden; abgedeckt durch Task 4)

- [ ] **Step 2: OpenAPI erzeugen, Client regenerieren und bauen**

Run:
```bash
cd backend/app.hopps.org; ./mvnw.cmd package -DskipTests
cd ../../frontend/api-client; node node_modules/nswag/bin/nswag.js run org-service-local.nswag; node node_modules/typescript/bin/tsc --build
```
Expected: `dist/` enthält `getMyOrganizations`; `tsc` ohne Fehler. Fremde Änderungen im regenerierten `OrgService.ts` (Endpoints anderer Branches) sind erwartbar und bleiben drin.

- [ ] **Step 3: Commit**

```bash
git add frontend/api-client
git commit -m "feat(api-client): send the selected organization as X-Hopps-Organization"
```

---

### Task 4: Vereinswähler in der SPA

**Files:**
- Create: `frontend/spa/src/services/organizationSelection.ts`
- Create: `frontend/spa/src/components/OrganizationSwitcher/OrganizationSwitcher.tsx`, `index.ts`
- Modify: `frontend/spa/src/services/ApiService.ts` (`getOrganizationSlug`)
- Modify: `frontend/spa/src/App.tsx` (`loadUserOrganisation`)
- Modify: `frontend/spa/src/components/sidebar-navigation/desktop-sidebar.tsx` (unter dem Logo-Block, vor `SetupNavItem`), `mobile-sidebar.tsx` (unter dem Logo)
- Modify: `frontend/spa/src/locales/de.json`, `en.json`, `uk.json`
- Test: `frontend/spa/src/services/__tests__/organizationSelection.test.ts`, `frontend/spa/src/components/OrganizationSwitcher/__tests__/OrganizationSwitcher.test.tsx`, `frontend/spa/src/__tests__/App.organization.test.tsx` (oder bestehende App-Tests erweitern, falls vorhanden)

**Interfaces:**
- Consumes: `ApiServiceOptions.getOrganizationSlug`, `orgService.getMyOrganizations()`, `orgService.setMyCurrentOrganization({ slug })`, Fehlercode `ORGANIZATION_NOT_ACCESSIBLE` (Tasks 2–3).
- Produces: `organizationSelection` mit `get(): string | undefined`, `set(slug: string): void`, `clear(): void` (localStorage-Schlüssel `hopps.organization`). `<OrganizationSwitcher collapsed={boolean} />`.

- [ ] **Step 1: Failing Tests schreiben**

```ts
// organizationSelection.test.ts
it('stores, reads and clears the selected slug', () => {
    organizationSelection.set('buehnefrei-ev');
    expect(organizationSelection.get()).toBe('buehnefrei-ev');
    organizationSelection.clear();
    expect(organizationSelection.get()).toBeUndefined();
});

// OrganizationSwitcher.test.tsx (apiService gemockt wie in OrganizationDetailsSettingsView.currency.test.tsx)
it('renders nothing with a single organization', ...);            // getMyOrganizations → 1 Eintrag → container leer
it('lists the organizations and marks the current one', ...);     // 2 Einträge → beide Namen sichtbar, aktueller markiert
it('switches: stores the slug, saves it on the server and reloads to the dashboard', ...);
//   Klick auf "Bühnefrei e.V." → setMyCurrentOrganization({ slug: 'buehnefrei-ev' }) aufgerufen,
//   organizationSelection.get() === 'buehnefrei-ev', window.location.assign('/dashboard') aufgerufen

// App.organization.test.tsx
it('drops a stale selection and loads the fallback organization', ...);
//   organizationSelection.set('weg'); myGET zuerst rejected mit { status: 403, response: '{"code":"ORGANIZATION_NOT_ACCESSIBLE"}' },
//   dann resolved mit Organisation 'gruenes-herz-ev' → selection geleert bzw. auf 'gruenes-herz-ev', organizationError false
```

Wie NSwag-Fehler aussehen (`ApiException` mit `status` und `response`), aus `OrganizationErrorView.tsx` übernehmen.

- [ ] **Step 2: Tests laufen lassen, sie schlagen fehl**

Run: `cd frontend/spa; node node_modules/vitest/vitest.mjs run src/services/__tests__/organizationSelection.test.ts src/components/OrganizationSwitcher src/__tests__/App.organization.test.tsx`
Expected: FAIL (Module fehlen).

- [ ] **Step 3: Umsetzen**

- `ApiService.ts`: `getOrganizationSlug: () => organizationSelection.get()`.
- `App.loadUserOrganisation`: nach erfolgreichem `myGET` `organizationSelection.set(organisation.slug)`; bei 403 mit Code `ORGANIZATION_NOT_ACCESSIBLE` einmal `organizationSelection.clear()` und `myGET` erneut, erst danach Fehlerbildschirm.
- `OrganizationSwitcher`: lädt `getMyOrganizations` per React Query (`queryKey: ['my-organizations']`), rendert `null` bei ≤ 1 Eintrag; sonst Radix-Dropdown mit Vereinsnamen, aktueller mit Häkchen; eingeklappt nur Icon mit Tooltip. Wechsel: `setMyCurrentOrganization`, `organizationSelection.set`, `window.location.assign('/dashboard')` (voller Reload verwirft React-Query- und Zustand-Caches, bewusst so).
- i18n-Schlüssel (de / en / uk):
  - `organizationSwitcher.label`: „Verein wechseln“ / „Switch organization“ / „Змінити організацію“
  - `organizationSwitcher.current`: „Aktueller Verein“ / „Current organization“ / „Поточна організація“

- [ ] **Step 4: Tests, Lint und Typecheck**

Run: `node node_modules/vitest/vitest.mjs run; node node_modules/eslint/bin/eslint.js src; node node_modules/typescript/bin/tsc -b tsconfig.app.json`
Expected: Vitest PASS (inkl. `de-address.test.ts`), ESLint 0 Errors, tsc ohne Fehler.

- [ ] **Step 5: Im Browser prüfen**

Dev-Start laut Memory „Hopps lokal starten“. Als `alice` in einem zweiten Verein Mitglied machen (per SQL in der Dev-DB oder Einladung), einloggen: Wähler erscheint, Wechsel lädt Dashboard mit Daten des anderen Vereins; Netzwerk-Tab zeigt `X-Hopps-Organization` an jeder API-Anfrage; mit nur einem Verein ist kein Wähler zu sehen. Screenshot für die PR-Beschreibung.

- [ ] **Step 6: Commit**

```bash
git add frontend/spa
git commit -m "feat(spa): organization switcher in the sidebar"
```

---

### Task 5: Wissensdatenbank und Gesamtlauf

**Files:**
- Modify: `docs/wissensdatenbank/02-funktionsumfang.md` (Zeile zu Mitgliedschaft/Organisationen: Mehrfach-Mitgliedschaft mit Vereinswechsel ✅, Beleg `shared/security/OrganizationResolver.java`, Stand 2026-11)

- [ ] **Step 1: Zeile aktualisieren**

- [ ] **Step 2: Gesamte Backend-Suite**

Run: `cd backend/app.hopps.org; ./mvnw.cmd formatter:format; ./mvnw.cmd test`
Expected: alle Tests grün (Zahlen aus `target/surefire-reports` zusammenzählen).

- [ ] **Step 3: Gesamte SPA-Suite**

Run: `cd frontend/spa; node node_modules/vitest/vitest.mjs run`
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add docs/wissensdatenbank/02-funktionsumfang.md
git commit -m "docs(wissensdatenbank): membership in several organizations"
```

## Folgepläne (nicht Teil dieses Plans)

1. Teil 1b: Einladen mit bestehendem Konto, Status pro Mitgliedschaft.
2. Teil 3: Kategorien vorgeben im Einzelverein.
3. Teil 2: Verbände, Verbandsmanager:innen, Verbandsübersicht (erweitert `OrganizationResolver.canAccess` / `accessibleOrganizations` um Verbandszugang).
4. Teil 3b: Vorgaben vom Verband und Abgleich.

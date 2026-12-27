# Verbände (Teil 2) – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ein Verband fasst Vereine und Unterverbände zusammen. Verbandsmanager:innen verwalten mit ihrem normalen Login alle Vereine darunter (Besitzer-Rechte), legen Vereine und Unterverbände an und ernennen weitere Manager:innen. Das hopps-Team legt Verbände im Admin-Bereich an.

**Architecture:** Neue Tabellen `verband` (verschachtelt über `parent_id`), `verband_manager` (Person ↔ Verband, mit Einladungsstatus wie bei Mitgliedschaften) und `organization.verband_id`. Ein Dienst `VerbandAccess` ermittelt, welche Verbände (inkl. aller Unterverbände) eine Person managt. `OrganizationResolver.accessibleOrganizations` und `AccessService.permissions` werden um diesen Zugang erweitert – das sind die vorgesehenen Erweiterungspunkte. Neue REST-Ressourcen `/verbaende` (für Manager:innen) und `/admin/verbaende` (hopps-Team). SPA: Verbände im Vereinswähler, Verbandsübersicht. Admin-App: Verbände anlegen, erste Manager:in ernennen, Vereine anhängen/lösen.

**Tech Stack:** Quarkus 3 (Panache, Flyway, `@PermissionsAllowed`, `@RolesAllowed("admin")`), React 19 SPA + Admin-App (`frontend/admin`), NSwag-Client (nur SPA), i18next.

**Spec:** `docs/superpowers/specs/2026-11-27-verbandsebene-design.md`, Abschnitte „Teil 2“, „Verbandsübersicht“, „Transparenz“, „Einzel-Modus“, „Rollen mit Verband“.

**Basis-Branch:** `feat/verband` (PR #992). Nächste Migration: `V1.0.49`.

## Global Constraints

- Verbandsfunktionen nur im Multi-Modus. Im Einzel-Modus antworten `/verbaende…` und `/admin/verbaende…` mit 404 (wie `/admin` heute, `TenancyRequestFilter`).
- Verbandsmanager:in eines Verbands hat in jedem Verein unter diesem Verband und allen Unterverbänden alle Rechte der Rolle `OWNER`, ohne Mitglied zu sein; zusätzlich zu eigenen Mitgliedschaften (Rechte addieren sich).
- In einem Verein mit Verband ist die Rolle `OWNER` nicht vergebbar (400), und die Regel „mindestens eine Besitzer:in“ (`LAST_OWNER`) gilt dort nicht.
- Eine Person ohne Mitgliedschaft wird nur gelöscht, wenn sie auch keinen Verbandszugang hat.
- Ernennen von Manager:innen folgt denselben Regeln wie Teil 1b: bestehende Konten werden wiederverwendet (Hinweis-Mail), nie-angemeldete bekommen die Set-Password-Mail erneut, gleiche Antwort für neue und bestehende Adressen, E-Mails normalisiert (`EmailAddress.normalize`), keine Set-Password-Links an andere (Multi-Modus). Status pro Verbandszugang wie pro Mitgliedschaft.
- Die letzte Manager:in eines Verbands kann sich nicht selbst entfernen (409 `LAST_MANAGER`); das darf nur der Plattform-Admin.
- Ein Verein gehört zu höchstens einem Verband. Verbände dürfen keine Zyklen bilden (Elternverband darf nicht der Verband selbst oder einer seiner Unterverbände sein).
- Anhängen eines bestehenden Vereins (nur Plattform-Admin): bisherige Besitzer:innen werden `ADMIN`. Lösen (nur Plattform-Admin): eine bestehende Mitgliedsperson wird `OWNER` (Pflichtparameter).
- Transparenz: Mitglieder eines Verbandsvereins sehen die Verbandsmanager:innen, die Zugriff haben (Name, Verband), in einem eigenen Abschnitt; sie können sie nicht entfernen.
- Audit: Änderungen durch Verbandsmanager:innen ohne eigene Mitgliedschaft werden mit dem Verband markiert (`via_verband_id`).
- Repo ist öffentlich: Beispieldaten ohne echte Kundennamen („Landesverband Beispiel“).
- Tooling wie in den bisherigen Plänen (Formatter vor compile, surefire-reports, node direkt, keine AssertJ, `tsconfig.tsbuildinfo` nicht committen, i18n de/en/uk mit neutraler deutscher Ansprache).

## Review Focus

1. Manager:in von Verband V sieht und bearbeitet Verein X unter V (auch über Unterverband), aber keinen Verein außerhalb von V – weder über `/v/{slug}` noch über IDs.
2. Ein Admin eines Verbandsvereins kann niemanden zur Besitzer:in machen und die Verbandsmanager:innen nicht entfernen.
3. Manager:in ohne Vereinsmitgliedschaft landet nach dem Login in der Verbandsübersicht statt auf „kein Zugang“.
4. Entfernen der letzten Mitgliedschaft einer Person, die noch Manager:in ist, löscht die Person nicht.
5. Unterverband als eigenen Elternverband setzen → 400, kein Zyklus.

---

### Task 1: Verband-Modell und Zugang

**Files:**
- Create: `backend/app.hopps.org/src/main/resources/db/migration/V1.0.49__verband.sql`
- Create: `verband/domain/Verband.java`, `verband/domain/VerbandManager.java`, `verband/repository/VerbandRepository.java`, `verband/repository/VerbandManagerRepository.java`, `verband/service/VerbandAccess.java`
- Modify: `organization/domain/Organization.java` (`verband`, `@JsonIgnore` auf der Entity-Beziehung, eigenes Feld nur über DTOs)
- Modify: `shared/security/OrganizationResolver.java` (`accessibleOrganizations`, `canAccess`), `shared/security/AccessService.java` (`permissions`)
- Modify: `organization/service/OrganizationMemberService.java` / `PersistMemberDelegate.java` (OWNER nicht vergebbar in Verbandsvereinen; `LAST_OWNER` entfällt dort; Person nicht löschen, wenn Verbandszugang besteht)
- Modify: `member/api/...` `GET /member/me/organizations` (Vereine über Verband mit Rolle `null` und Feld `viaVerband` (Slug) statt Rolle)
- Test: `backend/app.hopps.org/src/test/java/app/hopps/verband/VerbandAccessTests.java`

**Interfaces:**
- Produces: `VerbandAccess.managedVerbandIds(Member): Set<Long>` (inkl. Unterverbände, nur aktive/nicht gelöschte), `VerbandAccess.managesOrganization(Member, Organization): boolean`, `VerbandAccess.managesVerband(Member, Verband): boolean`; `Verband` (id, name, slug, parent, createdAt, deletedAt); `VerbandManager` (verband, member, status `MemberStatus`, invitedFirstName/LastName, createdByInvitation).
- Migration: `verband(id, name not null, slug unique not null, parent_id fk verband null, created_at, deleted_at)`, `verband_manager(id, verband_id fk not null, member_id fk not null on delete cascade, status varchar(32) not null default 'ACTIVE', invited_first_name, invited_last_name, created_by_invitation boolean not null default false, unique(verband_id, member_id))`, `organization.verband_id fk null`, Index auf `organization.verband_id`, `verband.parent_id`.

- [ ] **Step 1: Failing tests** (Fixture per Repository in `requiringNew`: Verband V mit Unterverband U; Verein X unter U, Verein Y ohne Verband; Person M Managerin von V, kein Vereinsmitglied):
  - M: `GET /v/{x}/organization/my` → 200; `GET /v/{y}/organization/my` → 403 `ORGANIZATION_NOT_ACCESSIBLE`; `PUT /v/{x}/organization/my` → 200 (Besitzer-Rechte); `GET /member/me/organizations` enthält X mit `viaVerband`.
  - Admin von X: Rolle `OWNER` vergeben → 400; Besitzer gibt es in X nicht und Entfernen des letzten ADMIN ist erlaubt (kein `LAST_OWNER`).
  - M ist zusätzlich Mitglied in Y (VIEWER) → in Y nur VIEWER-Rechte.
  - Person mit Mitgliedschaft in X und Managerin von V verlässt X → Person bleibt bestehen.
- [ ] **Step 2–4: RED / umsetzen / GREEN** (`-Dtest='VerbandAccessTests,OrganizationSwitchingTests,CrossOrganizationAccessTests,LeaveOrganizationTests,OrganizationMemberServiceTest,EndpointSecurityTest'`).
- [ ] **Step 5: Commit** `feat(verband): associations with managers who act as owners of every organization below`.

### Task 2: API für Verbandsmanager:innen

**Files:**
- Create: `verband/api/VerbandResource.java` (`@Path("/verbaende")`, `@Authenticated`), DTOs unter `verband/api/dto/`, `verband/service/VerbandService.java`, `verband/service/VerbandManagerService.java`
- Modify: `shared/tenancy/TenancyRequestFilter.java` (auch `verbaende` im Einzel-Modus 404)
- Modify: `organization/api/OrganizationResource.java`: `GET /organization/my/verband-access` → Verband (Name, Slug) und Manager:innen-Namen, sichtbar für alle Mitglieder (Transparenz); leer ohne Verband
- Modify: Audit: `audit/domain/AuditLog.java` + Migration-Spalte `via_verband_id` (in `V1.0.49` mit aufnehmen), `AuditService` setzt sie, wenn die handelnde Person im Verein kein Mitglied ist, aber über einen Verband Zugriff hat
- Test: `verband/VerbandResourceTests.java`, Erweiterung `InviteExistingAccountTests`-Muster für Manager:innen

**Interfaces:**
- Consumes: Task 1.
- Produces (alle Antworten als Records, Swagger vollständig):
  - `GET /verbaende/mine` → `List<MyVerbandResponse(slug, name, parentSlug)>` (alle selbst oder über Elternverband gemanagten Verbände).
  - `GET /verbaende/{slug}` → `VerbandOverviewResponse(slug, name, parent (slug,name)|null, unterverbaende[(slug,name)], vereine[(slug, name, admins[String Anzeigename], lastActivityAt)], canManage)`; 404 ohne Zugang (wie unbekannt).
  - `POST /verbaende/{slug}/vereine` (Name, Slug, Typ wie `POST /organization/my`) → 201 Verein unter dem Verband, mit Wurzel-Bommel, ohne Mitglieder; Slug-Konflikt 409 wie bisher.
  - `POST /verbaende/{slug}/unterverbaende` (Name, Slug) → 201.
  - `GET /verbaende/{slug}/managers` → Liste (id, Name, E-Mail, Status – mit denselben Masken wie die Mitgliederliste bei offenen Einladungen).
  - `POST /verbaende/{slug}/managers` (Vorname, Nachname, E-Mail) → 201, Regeln wie Teil 1b (gleiche Antwort; 409 `ALREADY_MANAGER`).
  - `DELETE /verbaende/{slug}/managers/{memberId}` → 204; letzte Manager:in → 409 `LAST_MANAGER`; auch Verlassen durch die Person selbst.
  - `GET /organization/my/verband-access` → `VerbandAccessResponse(verband (slug,name)|null, managers[String Anzeigename])`.
- Verbandszugang aktiv: erster Request, der einen Verein über diesen Verband auflöst, oder ein Aufruf von `/verbaende/{slug}` → Status `ACTIVE`.

- [ ] **Step 1: Failing tests** für jeden Endpoint inkl. Zugriff von außen (404), Einzel-Modus (404), Manager:in einladen (neu / bestehend gleiche Antwort, Hinweis-Mail, 409), letzte Manager:in, Verein anlegen (Manager:in hat danach Besitzer-Rechte, ist aber kein Mitglied), Unterverband anlegen, `verband-access` für ein Vereinsmitglied, Audit-Eintrag mit `via_verband_id`.
- [ ] **Step 2–4**, **Step 5: Commit** `feat(verband): overview, organizations, sub-associations and managers`.

### Task 3: Plattform-Admin und Beispieldaten

**Files:**
- Create: `verband/api/AdminVerbandResource.java` (`@Path("/admin/verbaende")`, `@RolesAllowed("admin")`)
- Modify: `frontend/admin/src` (Feature `verbaende`: Liste, Anlegen-Dialog (Name, Slug, Elternverband), Detail mit Manager:innen (erste ernennen) und Vereinen (anhängen per Verein-Auswahl, lösen mit Pflicht-Auswahl der neuen Besitzer:in), Route und Navigation; eigene API-Funktionen im Stil von `features/organizations/api.ts`)
- Modify: `shared/bootstrap` + `testdata/testdata-dev.yaml`: Dev-Beispiel „Landesverband Beispiel“ (`landesverband-beispiel`) mit Unterverband „Bezirk Nord“ (`bezirk-nord`); `gruenes-herz-ev` hängt am Landesverband, `kaeltekrieger` am Bezirk; `alice` ist Managerin des Landesverbands (bleibt Besitzerin von `buehnefrei-ev`, das ohne Verband bleibt). Nur `%dev`, nicht in `testdata.yaml`.
- Test: `verband/AdminVerbandResourceTests.java`; Admin-App-Tests im vorhandenen Stil (falls vorhanden)

**Interfaces:**
- `GET /admin/verbaende`, `POST /admin/verbaende` (name, slug, parentSlug?), `GET /admin/verbaende/{slug}`, `POST /admin/verbaende/{slug}/managers` (wie Task 2, ohne `LAST_MANAGER`-Sperre für den Admin), `DELETE /admin/verbaende/{slug}/managers/{memberId}`, `POST /admin/verbaende/{slug}/organizations/{orgId}` (anhängen; bisherige OWNER → ADMIN), `DELETE /admin/verbaende/{slug}/organizations/{orgId}?newOwnerMemberId=` (lösen; Person muss Mitglied sein → OWNER).

- [ ] **Step 1: Failing tests** (Anlegen mit/ohne Eltern, Zyklus 400, nur Rolle `admin` (403 sonst), Einzel-Modus 404, anhängen/lösen inkl. Rollenwechsel, Verein schon in anderem Verband → 409).
- [ ] **Step 2–4**, **Step 5: Commits** `feat(admin): manage associations`, `chore(dev): sample association in dev data`.

### Task 4: SPA – Verbände im Wähler und Verbandsübersicht

**Files:**
- Regenerate: `frontend/api-client`
- Modify: `frontend/spa/src/components/OrganizationSwitcher/*` (Abschnitt „Verbände“ aus `GET /verbaende/mine` mit Link zur Übersicht; Vereine über Verband mit Kennzeichnung); Wähler erscheint, sobald es mehr als einen Verein ODER mindestens einen Verband gibt
- Create: `frontend/spa/src/components/views/Verband/VerbandView.tsx` (+ Unterkomponenten): Route `/verband/:slug`; Kopf mit Name, Elternverband, Buttons „Verein anlegen“, „Unterverband anlegen“, „Manager:innen“; Liste der Unterverbände und Vereine (Name, Admins, letzte Aktivität, „öffnen“ = Auswahl setzen und `/dashboard` laden); Dialoge für Anlegen und Manager:innen (einladen, entfernen, Fehlercodes `ALREADY_MANAGER`, `LAST_MANAGER`)
- Modify: `App.tsx`: 403 `NO_ORGANIZATION_ACCESS` → wenn `GET /verbaende/mine` Einträge hat, zur ersten Verbandsübersicht statt Fehlerbildschirm
- Modify: Mitgliederliste (`OrganizationDetailsSettingsView.tsx`): Abschnitt „Zugriff über Verband …“ aus `verband-access`; Rolle `OWNER` im Rollen-Select ausblenden, wenn der Verein einen Verband hat
- Modify: `AppRoutes.tsx`, Navigation; `de.json`, `en.json`, `uk.json`
- Test: Vitest für Wähler, VerbandView, App-Landing, Mitgliederliste

- [ ] **Step 1: Failing tests**, **Step 2–4** (Vitest, ESLint, tsc), **Step 5: Commit** `feat(spa): associations in the switcher and an association overview`.
- [ ] **Step 6: Browser-Check** (Controller): Dev-Daten aus Task 3, `alice` sieht im Wähler „Landesverband Beispiel“, öffnet die Übersicht, legt einen Verein an, öffnet ihn und arbeitet darin; Mitgliederliste zeigt den Verbandsabschnitt.

### Task 5: Doku und Gesamtlauf

- [ ] `docs/wissensdatenbank/02-funktionsumfang.md` (Verbände), `.claude/CLAUDE.md` (Schema-Version V1.0.49, neue Endpoints `/verbaende`, `/admin/verbaende`, Admin-App-Feature), Spec-Abschnitt „Teil 2“ um getroffene Entscheidungen ergänzen falls abweichend.
- [ ] Backend `./mvnw.cmd test`, SPA Vitest + ESLint + tsc, Admin-App Tests/ESLint/tsc (falls eingerichtet). Commit `docs: associations`.

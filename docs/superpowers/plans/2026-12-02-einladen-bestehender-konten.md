# Einladen mit bestehendem Konto (Teil 1b) – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wer eingeladen wird und schon ein hopps-Konto hat, behält es und bekommt einen Hinweis per E-Mail; die einladende Person erfährt nicht, ob es schon ein Konto gab. Jede Mitgliedschaft hat einen eigenen Einladungsstatus. Mitglieder können einen Verein selbst verlassen.

**Architecture:** `MemberOrganization` bekommt Status und Einladungsnamen. `OrganizationMemberService.addMember` verzweigt: neues Konto wie heute über den Identity Provider; bestehende Person bekommt sofort eine Mitgliedschaft und einen Hinweis über den Quarkus-Mailer. Die Antwort ist in beiden Fällen gleich. Aktivität wird pro Mitgliedschaft erfasst, wenn eine Anfrage in diesem Verein arbeitet.

**Tech Stack:** Quarkus 3 (Hibernate Panache, Flyway, Quarkus Mailer mit `MockMailbox` in Tests), React 19 SPA, i18next.

**Spec:** `docs/superpowers/specs/2026-11-27-verbandsebene-design.md`, Abschnitt „Teil 1b: Einladen mit bestehendem Konto“.

**Basis-Branch:** `feat/verband` (auf `feat/organization-switch`, PR #991). Nächste Migration: `V1.0.47`.

## Global Constraints

- Antwort an die einladende Person in allen Fällen außer „schon Mitglied in genau diesem Verein“ gleich: gleicher Statuscode (201), gleiche Felder, gleicher Status (`INVITED` bzw. `INVITATION_FAILED`), gleicher Name (der eingegebene).
- „Schon Mitglied in diesem Verein“ → 409 mit Code `ALREADY_MEMBER`.
- Status pro Mitgliedschaft: `INVITED` / `INVITATION_FAILED` bis die Person zum ersten Mal in genau diesem Verein arbeitet, dann `ACTIVE`. `Member.status` (global) bleibt für die Anmeldung bestehen, wird aber in der Mitgliederliste nicht mehr gezeigt.
- Hinweis-Mail (bestehendes Konto) verschickt hopps selbst, Inhalt: Verein, Rolle, Name der einladenden Person, Link zur App (`hopps.app.url` o. ä. aus der bestehenden Konfiguration; prüfen, welche Property die SPA-URL kennt). Text Deutsch (neutral, ohne „Sie“/„du“/Imperativ) mit englischer Fassung darunter. Schlägt der Versand fehl: Mitgliedschaft `INVITATION_FAILED`.
- E-Mail-Korrektur einer offenen Einladung ändert nie die Adresse an einer bestehenden Person: alte Einladung zurückziehen, neue Adresse einladen. Ein Konto wird nur gelöscht, wenn es für diese Einladung angelegt, nie benutzt wurde und keine andere Mitgliedschaft hat (bestehendes `deleteUnusedUser`).
- Eine Person ohne Mitgliedschaft wird wie heute gelöscht (Teil 2 ergänzt später Verbandszugänge).
- Verlassen: nicht als letzte Besitzer:in (409, gleicher Code wie bei `requireAnotherOwner`).
- Tooling wie in den bisherigen Plänen (Formatter vor compile, surefire-reports, node direkt, keine AssertJ, `tsconfig.tsbuildinfo` nicht committen).

## Review Focus

1. Einladen einer Person, die schon in einem anderen Verein ist → 201, Status `INVITED`, eingegebener Name; Antwort Byte-für-Byte-gleich (bis auf id) wie bei einer neuen Adresse.
2. Gleiche Person erneut einladen → 409 `ALREADY_MEMBER`; anderer Verein der Person bleibt unberührt.
3. Person mit Konto loggt sich ein und arbeitet in Verein B → Mitgliedschaft B wird `ACTIVE`, Mitgliedschaft A bleibt, wie sie war (kein Sprung durch Arbeit in A).
4. E-Mail-Korrektur einer offenen Einladung, deren Adresse zu einem bestehenden Konto gehört → das bestehende Konto bleibt samt Adresse und anderen Mitgliedschaften unverändert.
5. Verlassen des eigenen letzten Vereins → Person wird gelöscht, Konto beim Identity Provider bleibt; letzte Besitzer:in kann nicht verlassen.

---

### Task 1: Status und Einladungsname pro Mitgliedschaft

**Files:**
- Create: `backend/app.hopps.org/src/main/resources/db/migration/V1.0.47__membership_status.sql` (Spalten `status varchar(32) not null`, `invited_first_name`, `invited_last_name` auf `member_verein`; Bestand: `status` = Status der Person)
- Modify: `member/domain/MemberOrganization.java`, `member/domain/Member.java` (Zugriff auf Mitgliedschaft), `organization/api/dto/OrganizationMemberResponse.java` (`of(Member, Organization)` nimmt Status und – solange nicht `ACTIVE` – Einladungsnamen aus der Mitgliedschaft)
- Modify: `shared/security/OrganizationContext.java` / `SecurityUtils.java`: wenn eine Anfrage einen Verein auflöst, Mitgliedschaft dieses Vereins auf `ACTIVE` setzen (eigene Transaktion wie `markActive`, nur wenn nicht schon aktiv)
- Modify: `organization/service/PersistMemberDelegate.java` (Status/Name beim Anlegen der Mitgliedschaft setzen)
- Test: `backend/app.hopps.org/src/test/java/app/hopps/member/MembershipStatusTests.java`

**Interfaces:**
- Produces: `MemberOrganization.getStatus()/setStatus(MemberStatus)`, `getInvitedFirstName()/getInvitedLastName()` + Setter; `Member.membershipIn(Organization)` öffentlich als `Optional<MemberOrganization>`; `MemberRepository.markMembershipActive(Long memberId, Long organizationId): boolean`.

- [ ] **Step 1: Failing tests**: Mitglied in zwei Vereinen, beide `INVITED`; Anfrage im Verein B → B `ACTIVE`, A `INVITED`; Mitgliederliste A zeigt `INVITED` und den Einladungsnamen, B zeigt `ACTIVE` und den Kontonamen; Migration setzt Bestand korrekt (Test im Stil von `ClearForeignResponsibleMembersMigrationTest`).
- [ ] **Step 2: RED**, **Step 3: umsetzen**, **Step 4: GREEN** (`-Dtest='MembershipStatusTests,OrganizationResourceAuthorizedTests,OrganizationSwitchingTests'`), **Step 5: Commit** `feat(member): invitation status and name per membership`.

### Task 2: Bestehendes Konto einladen

**Files:**
- Modify: `organization/service/OrganizationMemberService.java` (`addMember`)
- Create: `organization/service/MembershipNotifier.java` (Quarkus Mailer, nach dem Muster von `RegistrationNotifier`)
- Create: `organization/api/AlreadyMemberException.java` o. ä. (409, Code `ALREADY_MEMBER`, JSON `{code,message}`)
- Modify: `organization/api/OrganizationResource.java` (`POST /organization/my/members`: Swagger-Beschreibung für beide Fälle, 409)
- Test: `backend/app.hopps.org/src/test/java/app/hopps/organization/InviteExistingAccountTests.java` (mit `io.quarkus.mailer.MockMailbox`)

**Interfaces:**
- Consumes: Task 1.
- Produces: `MembershipNotifier.notifyAddedToOrganization(Member invited, Organization organization, Role role, Member invitedBy): boolean` (true = versendet).

- [ ] **Step 1: Failing tests**: (a) Person aus anderem Verein einladen → 201, Status `INVITED`, Name = eingegeben, Mitgliedschaft existiert, Konto unverändert (keycloakId gleich, kein Aufruf `inviteMember`), genau eine Mail an die Adresse mit Vereinsname und Rolle; (b) Antwort-JSON von (a) und von einer neuen Adresse haben dieselben Felder und Werte bis auf `id`/`email`; (c) erneut einladen → 409 `ALREADY_MEMBER`; (d) Mailversand schlägt fehl (MockMailbox/Mailer so konfigurieren oder Notifier mocken) → `INVITATION_FAILED`.
- [ ] **Step 2–4: RED/umsetzen/GREEN**, **Step 5: Commit** `feat(member): invite a person who already has an account`.

### Task 3: Offene Einladung an eine andere Adresse

**Files:**
- Modify: `organization/service/OrganizationMemberService.java` (`updateMember`)
- Test: `InviteExistingAccountTests` erweitern

**Regel (aus dem Review von Task 2, bindend):** Eine Korrektur über `PUT /my/members/{id}` ändert nie E-Mail, `keycloakId` oder Namen einer Person (`Member`), die noch eine andere Mitgliedschaft hat oder deren Konto schon vor dieser Einladung bestand. Ob eine Person „bestehend“ ist, entscheidet NICHT der globale `Member.status`, sondern: andere Mitgliedschaften vorhanden ODER das Konto wurde nicht durch diese Einladung angelegt. Für eine bestehende Person heißt Korrigieren der Adresse immer: Mitgliedschaft in diesem Verein entfernen (inkl. Verantwortliche-Person-Bereinigung) und die neue Adresse über den normalen Einladungsweg einladen. Nur eine Person, deren einzige Mitgliedschaft diese offene Einladung ist und deren Konto für diese Einladung angelegt wurde, darf in-place korrigiert bzw. durch `deleteUnusedUser` ersetzt werden. Die Korrektur des Namens schreibt nie den globalen `Member`-Namen, solange die Mitgliedschaft offen ist (nur den Einladungsnamen); bei aktiven Mitgliedschaften bleibt das heutige Verhalten. Die Zulässigkeit der E-Mail-Korrektur richtet sich nach dem Status der Mitgliedschaft (nicht ACTIVE), nicht nach dem globalen Status.

- [ ] **Step 1: Failing tests**: Übernahme-Szenario: Person X ist in Verein A eingeladen und hat sich nie angemeldet; Admin von B lädt X ein und korrigiert die Adresse auf seine eigene → X samt Adresse, `keycloakId`, Name und Mitgliedschaft in A unverändert, X ist nicht mehr in B, die neue Adresse ist als eigene Einladung in B; offene Einladung an bestehende Person X korrigieren auf neue Adresse → X unverändert (Adresse, Konto, andere Mitgliedschaften), Mitgliedschaft von X in diesem Verein entfernt, neue Einladung an die neue Adresse; offene Einladung an neues (für diese Einladung angelegtes, unbenutztes) Konto korrigieren → altes Konto gelöscht wie heute; Namenskorrektur einer offenen Einladung ändert nur den Einladungsnamen, nicht den Kontonamen.
- [ ] **Step 2–4**, **Step 5: Commit** `fix(member): correcting a pending invitation never changes an existing account`.

### Task 4: Verein selbst verlassen

**Files:**
- Modify: `member/api/MemberResource.java` (`DELETE /member/me/organizations/{slug}`, 204; 404 ohne Mitgliedschaft; 409 als letzte Besitzer:in; Swagger)
- Modify: `organization/service/OrganizationMemberService.java` (gemeinsamer Entfernen-Pfad, inkl. Verantwortliche-Person-Bereinigung aus #991)
- Modify: SPA Profilseite (bestehende Profil-/Einstellungsansicht aus #966): Liste „Meine Vereine“ mit Rolle und Button „Verein verlassen“ (Bestätigungsdialog); nach dem Verlassen des aktuellen Vereins Auswahl löschen und neu laden
- Modify: `frontend/api-client` neu erzeugen
- Modify: `de.json`, `en.json`, `uk.json`
- Test: Backend `LeaveOrganizationTests`; SPA-Test für den Profilbereich

- [ ] **Step 1: Failing tests** (Backend: verlassen in einem von zwei Vereinen → Mitgliedschaft weg, Person bleibt; letzter Verein → Person gelöscht; letzte Besitzer:in → 409; fremder Slug → 404. SPA: Button ruft Endpoint, nach Erfolg Liste aktualisiert bzw. Reload bei aktuellem Verein).
- [ ] **Step 2–4**, **Step 5: Commits** `feat(member): leave an organization`, `feat(spa): leave an organization from the profile`.

### Task 5: Doku und Gesamtlauf

- [ ] `docs/wissensdatenbank/02-funktionsumfang.md` (Einladung bestehender Konten, Verein verlassen), `.claude/CLAUDE.md` (Schema-Version V1.0.47).
- [ ] Backend `./mvnw.cmd test`, SPA Vitest + ESLint + tsc. Commit `docs: invitations of existing accounts`.

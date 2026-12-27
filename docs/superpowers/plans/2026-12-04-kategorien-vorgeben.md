# Kategorien vorgeben (Teil 3 und 3b) – Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Wer Regeln setzt (Besitzer:in im Einzelverein, Verbandsmanager:innen im Verband), gibt Kategoriengruppen mit Ober- und Unterkategorien vor. Vereine können vorgegebene Einträge ausblenden, aber nicht löschen, und je nach Erweiterungsregel eigene Unterkategorien (oder auch Oberkategorien) ergänzen. Verbandsvorgaben werden in alle Vereine darunter übernommen und abgeglichen.

**Architecture:** `CategoryGroup` bekommt `preset` (vorgegeben), `presetSource` (`OWNER` | `VERBAND`) und `extensionRule` (`NONE` | `CHILDREN_ONLY` | `FREE`); `CategoryGroupValue` bekommt `preset`. Eine Regelprüfung im `CategoryGroupService` entscheidet jede Änderung (wer, was, an welchem Eintrag). Neue Berechtigung `MANAGE_CATEGORY_PRESETS` (nur `OWNER`; Verbandsmanager:innen haben sie über die Besitzer-Rechte); `MANAGE_CATEGORIES` bekommen zusätzlich `ADMIN` (Spec: Admins pflegen Kategorien im Rahmen der Vorgabe). Verbandsvorgaben: Vorlage gehört dem Verband (`verband_category_group` + Werte, eigene Tabellen), Kopien in jedem Verein unter dem Verband (über `source_key` verbunden), Abgleich bei jeder Änderung und beim Anlegen/Anhängen eines Vereins.

**Tech Stack:** Quarkus 3 (Panache, Flyway, `@PermissionsAllowed`), React 19 SPA (`components/CategoryGroups/*`, Verbandsübersicht), i18next.

**Spec:** `docs/superpowers/specs/2026-11-27-verbandsebene-design.md`, Abschnitte „Teil 3: Kategorien vorgeben“ und „Teil 3b: Vorgaben vom Verband“.

**Basis-Branch:** `feat/verbaende` (PR #993). Neuer Branch `feat/kategorien-vorgaben`. Nächste Migration: `V1.0.52`.

## Global Constraints

- Vorgegebener Wert: ausblenden/einblenden ja (Admin, Besitzer:in, Manager:in); löschen, verschieben, „buchbar“ ändern, umbenennen nein (409 Code `PRESET_LOCKED`). Unterkategorie darunter anlegen nur, wenn die Erweiterungsregel es erlaubt.
- Eigener Wert: wie heute (anlegen, verschieben im Rahmen der Regel, buchbar, ausblenden, löschen).
- Erweiterungsregel: `NONE` = nur ausblenden; `CHILDREN_ONLY` = eigene Unterkategorien unter vorgegebenen Oberkategorien, keine neuen Oberkategorien; `FREE` = auch eigene Oberkategorien. Verstoß → 409 `EXTENSION_NOT_ALLOWED`.
- Vorgegebene Gruppe: Name, Pflichtfeld, Erweiterungsregel, Bommel-Zuordnung und Löschen nur durch die vorgebende Stelle (Einzelverein: `MANAGE_CATEGORY_PRESETS`; Verbandsgruppe: nur über die Verbandsvorgaben, im Verein nie). Verstoß → 409 `PRESET_LOCKED`.
- Ausblenden gilt pro Verein. Eine ausgeblendete vorgegebene Oberkategorie blendet ihre Unterkategorien mit aus (wie heute).
- Verbandsgruppen gelten ab dem Wurzel-Bommel (alle Bommel des Vereins).
- Verschachtelte Verbände: Vorgaben aller Verbände darüber gelten; ein Unterverband kann eine Vorgabe von oben im Rahmen ihrer Regel ergänzen; seine Ergänzungen sind für die Vereine darunter wieder vorgegeben. Die Regel kann nach unten nur strenger werden.
- Abgleich: neuer Wert erscheint in allen Vereinen; existiert dort ein eigener Wert mit gleichem Text, wird er zum vorgegebenen (unter die vorgegebene Oberkategorie verschoben, falls nötig); verschobener Wert wird überall verschoben; zurückgezogener Wert wird im Verein ein eigener, ausgeblendeter Wert (nie gelöscht); strengere Regel lässt bestehende eigene Werte bestehen. Pflicht/Geltungsbereich-Änderung zeigt vorher die Zahl betroffener bestätigter Buchungen über alle Vereine (bestehender `reopen-impact`-Mechanismus) und braucht eine Bestätigung.
- Anlegen/Anhängen eines Vereins unter einem Verband übernimmt alle Vorgaben der Verbände darüber; gleichnamige bestehende Gruppe bleibt eigene Gruppe mit Zusatz „(alt)“. Lösen vom Verband: Verbandsgruppen werden eigene Gruppen, alle Werte eigen.
- Buchungen speichern Werte als Text: kein Abgleich verändert bestehende Buchungen.
- Einzel-Modus: Verbandsvorgaben gibt es nicht; Vorgaben der Besitzer:in schon.
- i18n de/en/uk, neutrale deutsche Ansprache; Swagger vollständig; Records für DTOs; Tooling wie in den bisherigen Plänen.

## Review Focus

1. Admin eines Vereins löscht/verschiebt einen vorgegebenen Wert per API → 409, nichts geändert.
2. Regel `CHILDREN_ONLY`: neue Oberkategorie → 409; Unterkategorie unter vorgegebener Oberkategorie → 201.
3. Verband ändert seine Vorlage, während ein Verein einen gleichnamigen eigenen Wert mit Buchungen hat → Wert wird vorgegeben, Buchungen unverändert.
4. Verband zieht einen Wert zurück, der in Buchungen steckt → im Verein ausgeblendet und eigen, Buchungen unverändert.
5. Verein unter Unterverband: Vorgaben beider Ebenen vorhanden, Erweiterung des Unterverbands nur im Rahmen der Regel des Oberverbands.

---

### Task 1: Vorgaben im Einzelverein (Backend)

**Files:**
- Create: `backend/app.hopps.org/src/main/resources/db/migration/V1.0.52__category_presets.sql` (Spalten `preset boolean not null default false`, `preset_source varchar(16) null`, `extension_rule varchar(16) not null default 'FREE'` auf `categorygroup`; `preset boolean not null default false` auf `categorygroupvalue` – Tabellennamen aus den bestehenden Migrationen prüfen)
- Modify: `category/domain/CategoryGroup.java`, `CategoryGroupValue.java`, `category/service/CategoryGroupService.java` (Regelprüfung), `category/api/CategoryGroupResource.java` (+ DTOs: Felder `preset`, `presetSource`, `extensionRule` in Antworten; neue Endpoints `PUT /category-groups/{id}/preset` (Gruppe vorgeben/Regel setzen, `MANAGE_CATEGORY_PRESETS`), `PUT /category-groups/{id}/values/{valueId}/preset` (Wert vorgeben/freigeben, `MANAGE_CATEGORY_PRESETS`))
- Modify: `member/domain/Permission.java` (+ `MANAGE_CATEGORY_PRESETS`), `member/domain/Role.java` (`OWNER` bekommt sie; `ADMIN` bekommt `MANAGE_CATEGORIES`), `shared/security/MemberPermissionCheckers.java`
- Test: `backend/app.hopps.org/src/test/java/app/hopps/category/CategoryPresetTests.java`

**Interfaces:**
- Produces: `ExtensionRule { NONE, CHILDREN_ONLY, FREE }`, `PresetSource { OWNER, VERBAND }`; `CategoryGroupService.checkChange(CategoryGroup, ChangeKind, CategoryGroupValue|null, Member)`-artige zentrale Prüfung (Name frei wählbar, eine Stelle); Fehler 409 mit Codes `PRESET_LOCKED`, `EXTENSION_NOT_ALLOWED`.

- [ ] **Step 1: Failing tests**: Besitzer:in setzt Gruppe vorgegeben mit `CHILDREN_ONLY` und markiert Werte; Admin: ausblenden ok, löschen/verschieben/buchbar/umbenennen vorgegebener Werte 409 `PRESET_LOCKED`, neue Oberkategorie 409 `EXTENSION_NOT_ALLOWED`, Unterkategorie unter vorgegebener Oberkategorie 201, eigene Unterkategorie löschen 204; Gruppe löschen/umbenennen/Pflicht/Bommel durch Admin 409; `NONE` → jede Ergänzung 409; Admin hat jetzt `MANAGE_CATEGORIES` (nicht vorgegebene Gruppen wie bisher frei pflegbar); Leser/Kassier:in → 403 wie bisher; Bestand: alle Gruppen `preset=false`, Regel `FREE` → Verhalten unverändert.
- [ ] **Step 2–4: RED / umsetzen / GREEN** (`-Dtest='CategoryPresetTests,*CategoryGroup*,EndpointSecurityTest,OrganizationMemberServiceTest'`).
- [ ] **Step 5: Commit** `feat(categories): owners preset category groups that admins may extend but not shrink`.

### Task 2: Vorgaben im Einzelverein (SPA)

**Files:**
- Regenerate: `frontend/api-client`
- Modify: `frontend/spa/src/components/CategoryGroups/*` (Kennzeichnung „Vorgabe“ an Gruppe und Werten (Schloss-Symbol mit Tooltip), Aktionen ausgeblendet/deaktiviert, die die Regel verbietet; für Berechtigte (`MANAGE_CATEGORY_PRESETS`) Schalter „Als Vorgabe festlegen“ an Gruppe und Werten und Auswahl der Erweiterungsregel; Fehlercodes `PRESET_LOCKED`/`EXTENSION_NOT_ALLOWED` als Text)
- Modify: `de.json`, `en.json`, `uk.json`
- Test: Vitest für Kennzeichnung, ausgeblendete Aktionen je Rolle und Regel, Vorgabe-Schalter

- [ ] **Step 1–4**, **Step 5: Commit** `feat(spa): preset categories with an extension rule`.

### Task 3: Vorgaben vom Verband (Backend)

**Files:**
- Create: `V1.0.53__verband_category_presets.sql` (`verband_category_group(id, verband_id fk, name, required, extension_rule, source_key unique, created_at, updated_at)`, `verband_category_value(id, group_id fk on delete cascade, value text, parent_id fk null, bookable, sort_index, withdrawn boolean default false)`; Unique(group_id, value))
- Create: `verband/domain/VerbandCategoryGroup.java`, `VerbandCategoryValue.java`, Repositories, `verband/service/VerbandPresetService.java` (CRUD + Abgleich), `verband/api/VerbandPresetResource.java` (`/verbaende/{slug}/category-groups…`, nur Manager:innen des Verbands; 404 sonst)
- Modify: `verband/service/VerbandService.java` (Verein anlegen → Vorgaben übernehmen), `verband/service/VerbandAdminService.java` (anhängen → übernehmen inkl. „(alt)“; lösen → Gruppen eigen), `category/service/CategoryGroupService.java` (Verbandsgruppen im Verein: `presetSource=VERBAND`, Gruppe nie im Verein änderbar), `category/api/CategoryGroupResource.java` (Verbandsgruppen in Antworten mit Verband-Name)
- Test: `verband/VerbandPresetTests.java`

**Interfaces:**
- `GET /verbaende/{slug}/category-groups` → Gruppen des Verbands **und** geerbte der Verbände darüber (geerbte schreibgeschützt bis auf Ergänzungen gemäß Regel).
- `POST /verbaende/{slug}/category-groups` (Name, Pflicht, Regel, Werte), `PUT …/{id}` (Name, Pflicht, Regel; Regel nur strenger als die einer geerbten Vorlage → 400), `POST …/{id}/values`, `PUT …/{id}/values/{valueId}` (verschieben, buchbar), `DELETE …/{id}/values/{valueId}` (zurückziehen), `DELETE …/{id}` (Gruppe zurückziehen: in Vereinen werden sie eigene Gruppen), `POST …/{id}/impact` (Zahl betroffener bestätigter Buchungen über alle Vereine für Pflicht/Regel-Änderungen; Änderung mit `confirmReopen=true`).
- Abgleich synchron im Request (30–80 Vereine), in einer Transaktion je Verein; Fehler in einem Verein → 500 mit Rollback des gesamten Abgleichs (atomar) – oder, falls zu teuer, dokumentiert.

- [ ] **Step 1: Failing tests** für jeden Abgleichsfall der Global Constraints, Unterverband-Erweiterung/Regel-Verschärfung, Verein anlegen/anhängen/lösen, Zugriff von außen (404), Einzel-Modus (404), Buchungen unverändert.
- [ ] **Step 2–4**, **Step 5: Commit** `feat(verband): category presets of an association, synced into every organization below`.

### Task 4: Vorgaben vom Verband (SPA)

**Files:**
- Regenerate: `frontend/api-client`
- Modify: `frontend/spa/src/components/views/Verband/*`: Button „Vorgaben“ → Seite `/verband/:slug/vorgaben` mit Gruppenliste (eigene und geerbte), Editor für Werte/Ober-/Unterkategorien, Regel, Pflicht; Rückfrage mit Zahl betroffener Buchungen vor Pflicht-/Regel-Änderung; Wiederverwendung der Komponenten aus `components/CategoryGroups` wo sinnvoll
- Modify: Kategorienseite des Vereins: Verbandsgruppen gekennzeichnet („Vorgabe von Landesverband Beispiel“), keine Gruppenbearbeitung im Verein
- Modify: `de.json`, `en.json`, `uk.json`
- Test: Vitest für die Vorgaben-Seite und die Kennzeichnung im Verein

- [ ] **Step 1–4**, **Step 5: Commit** `feat(spa): association category presets`.
- [ ] **Step 6: Browser-Check** (Controller): als `alice` im Landesverband eine Vorgabe mit Regel „nur Unterkategorien“ anlegen; in „Grünes Herz“ und „Kältekrieger“ sichtbar; im Verein Unterkategorie ergänzen ok, Oberkategorie nicht möglich, vorgegebenen Wert ausblenden ok, löschen nicht möglich.

### Task 5: Doku und Gesamtlauf

- [ ] `docs/wissensdatenbank/02-funktionsumfang.md` (Kategorienvorgaben), `.claude/CLAUDE.md` (Schema-Version, neue Endpoints, Berechtigung `MANAGE_CATEGORY_PRESETS`), Dev-Beispiel in `testdata-dev.yaml`: eine Verbandsvorgabe „Kostenstellen“ mit zwei Oberkategorien im Landesverband (nur `%dev`).
- [ ] Backend `./mvnw.cmd test`, SPA Vitest + ESLint + tsc. Commit `docs: category presets`.

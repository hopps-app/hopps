# Support Access for Platform Admins Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Accounts with the realm role `admin` open any organization from the admin portal and act in it as its owner under their own login, visibly as support.

**Architecture:** The realm role becomes a third source of access next to memberships and association managers, decided in the two places that decide access already (`OrganizationResolver`, `AccessService`). A new admin endpoint records each opening and provides the admin's `Member` row. The member app accepts `/v/{slug}` as an entry link and shows a banner while `supportAccess` holds.

**Tech Stack:** Quarkus (Java 21, Panache, Flyway), React 19 (SPA and admin app), NSwag api-client, Vitest.

**Spec:** `docs/superpowers/specs/2026-12-03-admin-support-access-design.md`

## Global Constraints

- Realm role name: `admin`. Multi-tenant mode only; in single mode nothing changes.
- Migration: `V1.0.55__support_access.sql`.
- UI says "Verein öffnen" (admin portal) and "Support-Zugriff als Plattform-Admin" (member app). German texts use the informal, gender-neutral address already used in each app.
- SPA texts in de, en, uk, fr, it; admin texts in de, en.
- Public repository: no customer names or personal data in code, tests or docs.
- Backend: run `./mvnw.cmd -q formatter:format` before compiling; never `clean` while the dev server runs.
- Every new endpoint and DTO field carries OpenAPI annotations; `frontend/api-client/src/services/OrgService.ts` is regenerated, never edited by hand.

## Review Focus

1. A platform admin's list of organizations must not contain every organization: only their own plus the opened one.
2. A deleted organization, or an unknown slug, stays inaccessible for an admin (403 `ORGANIZATION_NOT_ACCESSIBLE`), and the opening endpoint answers 404.
3. A non-admin whose token names the same e-mail as an admin's member row gains nothing: the decision is by `sub` and role of the current token.
4. Single-tenant mode: the role grants nothing.
5. An admin who is also a member with a lower role is marked as support access; one who is an owner or manages the association is not.

---

### Task 1: Access through the realm role

**Files:**
- Create: `backend/app.hopps.org/src/main/java/app/hopps/shared/security/PlatformAdminAccess.java`
- Modify: `.../shared/security/OrganizationResolver.java`, `.../shared/security/AccessService.java`, `.../document/service/DocumentEventSubscriptions.java`, `.../document/api/DocumentEventUpgradeCheck.java`
- Test: `backend/app.hopps.org/src/test/java/app/hopps/shared/security/PlatformAdminAccessTests.java`

**Interfaces (produces):**
- `PlatformAdminAccess.ROLE = "admin"`; `boolean isPlatformAdmin(Member member)` (current request); `boolean isPlatformAdmin(SecurityIdentity identity)`.
- `OrganizationResolver.resolve(Member, Optional<String> slug, boolean platformAdmin)`; the two-argument form asks `PlatformAdminAccess`.
- `AccessService.actsAsPlatformAdmin(Member, Organization)`.

- [ ] Test (admin token with `sub` of a stored member without memberships): `GET /v/buehnefrei-ev/organization/my` is 200; `GET /v/buehnefrei-ev/organization/my/permissions` contains every owner permission; a `@PermissionsAllowed` endpoint (`GET /v/buehnefrei-ev/bommel/root` or the members list) is 200; `GET /organization/my` without prefix is 403 `NO_ORGANIZATION_ACCESS`; unknown slug and a soft-deleted organization are 403 `ORGANIZATION_NOT_ACCESSIBLE`; the same member with role `user` only is 403. Run, expect failures.
- [ ] Implement `PlatformAdminAccess`, the resolver and `AccessService` changes, pass the flag through the WebSocket upgrade check.
- [ ] Run `PlatformAdminAccessTests`, `VerbandAccessTests`, `CrossOrganizationAccessTests`, `OrganizationSwitchingTests`: pass.

### Task 2: Opening an organization from the admin portal

**Files:**
- Create: `.../db/migration/V1.0.55__support_access.sql`, `.../member/domain/SupportAccessAudit.java`, `.../organization/api/dto/SupportAccessTicket.java`, `.../organization/service/PlatformAdminMembers.java`
- Modify: `.../organization/api/AdminOrganizationResource.java`, `.../audit/domain/AuditLog.java`
- Test: `backend/app.hopps.org/src/test/java/app/hopps/organization/api/AdminSupportAccessTests.java`

**Interfaces (produces):**
- `POST /admin/organizations/{id}/support-access` (operationId `openOrganizationAsSupport`) → 200 `SupportAccessTicket(String slug, String name)`; 401, 403 (not an admin), 404 (unknown or deleted).
- Table `support_access_audit(id, actor_keycloak_id not null, actor_email, organization_id not null, organization_slug not null, created_at not null)`; column `audit_log.via_platform_admin boolean not null default false`.
- `PlatformAdminMembers.ensure(JsonWebToken jwt): Member` — the member with that `sub`, created (status ACTIVE, names from `given_name`/`family_name`, falling back to the e-mail's local part and "Admin") when missing.

- [ ] Test: anonymous 401, non-admin 403 and no audit row, unknown id 404, success returns the slug, writes exactly one audit row with actor and organization, creates the member row once (second call: still one member, two audit rows), and afterwards `GET /v/{slug}/organization/my` is 200 for that token. Run, expect failures.
- [ ] Implement migration, entities, service and endpoint.
- [ ] Run `AdminSupportAccessTests`, `AdminImpersonationTests`, `AdminOrganizationResourceTests`: pass.

### Task 3: Telling support access apart

**Files:**
- Modify: `.../member/api/dto/MyProfileResponse.java`, `.../member/api/dto/MyOrganizationResponse.java`, `.../member/api/MemberResource.java`, `.../audit/service/AuditService.java`
- Test: extend `PlatformAdminAccessTests`

**Interfaces (produces):** `supportAccess: boolean` on both responses.

- [ ] Test: for the admin in `buehnefrei-ev`, `/member/me` has `supportAccess: true`, `role: null`; `/member/me/organizations` is exactly that organization with `supportAccess: true, current: true`; without prefix the list is empty; a change (create a bommel or category) writes an `audit_log` row with `via_platform_admin = true` and the admin's name; the admin is absent from `/organization/my/members`; a bommel cannot name the admin as responsible member; as a VIEWER member of the organization the admin is still support access, as its OWNER not; `PUT /member/me/current-organization` for the opened organization is 403. An ordinary member's audit rows and responses have `false`. Run, expect failures.
- [ ] Implement.
- [ ] Run the whole backend test suite: pass.

### Task 4: API client and admin portal

**Files:**
- Modify: `frontend/api-client/src/services/OrgService.ts` (generated), `frontend/admin/src/features/organizations/OrganizationsTable.tsx`, `frontend/admin/src/components/views/OrganizationDetailView.tsx`, `frontend/admin/src/components/views/OrganizationsView.tsx` (or wherever the table is used), `frontend/admin/src/locales/{de,en}.json`
- Create: `frontend/admin/src/features/organizations/supportAccess.ts`

**Interfaces (produces):** `openOrganization(organizationId: number): Promise<void>` — calls the endpoint, then `window.open(`${SPA_URL}/v/${slug}`, '_blank', 'noopener')`. The tab is opened before the request resolves only if the browser would otherwise block it; a failed request shows `organizations.open.failed`.

- [ ] Regenerate the client, rebuild its `dist`, restore `tsconfig.tsbuildinfo`.
- [ ] Add the button (table: last column, does not trigger the row; detail: next to "Aktionen"), texts, error state.
- [ ] `tsc -b` and eslint on the touched files: clean.

### Task 5: Member app

**Files:**
- Create: `frontend/spa/src/lib/organizationEntryLink.ts` (+ test), `frontend/spa/src/components/SupportAccessBanner/SupportAccessBanner.tsx` (+ test), `frontend/spa/src/lib/adminPortal.ts`
- Modify: `frontend/spa/src/App.tsx`, the authenticated layout, `components/OrganizationSwitcher/OrganizationSwitcher.tsx`, `components/OrganizationErrorView/OrganizationErrorView.tsx` (+ tests), `src/vite-env.d.ts`, `.env.example`, `docker/Dockerfile`, `docker/replaceEnvs.sh`, `.github/workflows/frontend.yml`, locales de/en/uk/fr/it

**Interfaces (produces):**
- `consumeOrganizationEntryLink(location: Location, history: History): string | undefined` — for `/v/{slug}` or `/v/{slug}/rest`, stores the slug via `organizationSelection.set`, replaces the URL by `/rest` (default `/dashboard`, query and hash kept) and returns the slug; anything else is left alone. Called first in `initApp`.
- `adminPortalUrl(): string | undefined` from `VITE_ADMIN_URL` (empty or the unreplaced placeholder counts as unset).
- `isPlatformAdminToken(accessToken: string | undefined): boolean` — `realm_access.roles` of the JWT payload contains `admin`; false on anything unreadable.

- [ ] Tests: entry link (slug only, slug with page and query, other paths untouched); banner shows with `supportAccess`, link only with a portal URL, nothing without; switcher marks a support organization; the no-organization screen shows the admin note instead of the choice for an admin token on a multi-tenant installation. Run, expect failures.
- [ ] Implement.
- [ ] vitest for the touched tests, `tsc -b tsconfig.app.json`, eslint on touched files: clean.

### Task 6: Documentation and check in the browser

- [ ] `docs/wissensdatenbank/02-funktionsumfang.md`: support access (who, entry, banner, log, audit mark, limits).
- [ ] With the local stack: log into the admin portal as the dev admin, "Verein öffnen", see the member app with banner and owner rights, change something, see `support_access_audit` and `audit_log.via_platform_admin`.

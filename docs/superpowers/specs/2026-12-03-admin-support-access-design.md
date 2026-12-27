# Support access: platform admins act in every organization

## Why

Support needs to see and fix what a customer sees. Today the only way is impersonation, which replaces the
administrator's own login in the browser and acts under the member's name. Platform admins should instead reach every
organization under their own login, with all rights, and their changes should be recognisable as support work.

## Goals

- Every account with the realm role `admin` may act in every organization with all of the owner's permissions, without
  a membership. Multi-tenant installations only.
- The entry is the admin portal: "Verein öffnen" opens the member app in a new tab, in that organization. The login
  stays the same.
- The member app shows clearly that this is support access, and offers the way back to the admin portal.
- Each opening from the admin portal is recorded. Changes made through support access are marked in the audit trail.

## Non-goals

- No time-limited or approval-based access (decided: standing access).
- Organizations do not see who opened them (decided: visible in the admin portal only).
- Impersonation stays as it is.
- No history view in the member app: the audit trail has no API yet, so the mark is data for a later view.

## Anti-goals

- A platform admin must never look like a member: not in the member list, not selectable as the responsible person of
  a bommel, never a recipient of an organization's mails.
- The list of "my organizations" must never grow to every organization of the platform.

## Approaches

1. **A further kind of access next to association managers (chosen).** `OrganizationResolver` and `AccessService`
   already decide access for members and association managers in one place each. The realm role becomes a third
   source there. No membership rows, nothing to clean up, the role stays the single source of truth.
2. Temporary membership rows for the admin. Rejected: the admin would appear as a member, receive mails and would have
   to be removed again.
3. Impersonation only. Rejected: replaces the admin's login and hides who acted.

## Design

**Access.** `PlatformAdminAccess` answers whether the person behind the current request is a platform admin: realm role
`admin`, multi-tenant mode, and the token belongs to the member asked about. `OrganizationResolver` grants such a
person any organization that is named in the request (`/v/{slug}`) and not deleted; it is never part of the list of
accessible organizations and never a default. `AccessService.permissions` adds the owner's permissions.
`AccessService.actsAsPlatformAdmin(member, organization)` is true when the admin role is what grants the rights: the
person is a platform admin, their own role there (if any) is not an owner's, and they do not manage the organization's
association. This one answer drives the banner and the audit mark.

**The admin as a person.** Permission checks and the audit trail work on `Member` rows. The admin gets one, without
memberships, when they first open an organization from the admin portal (name and e-mail from the token). A request
with the admin role but without that row is answered like any account without access. hopps tells people apart by their
e-mail address, so an account without one, or with the address of a person under another login, is refused with a 409
and a code the admin portal explains. The dev realm's `admin` user has an address for that reason.

**Opening.** `POST /admin/organizations/{id}/support-access` makes sure the member row exists, writes a row to
`support_access_audit` (who, which organization, when) and returns the slug. The admin portal then opens
`{SPA}/v/{slug}`. The member app takes `/v/{slug}[/page]` as an entry link for anyone: it pins the organization for the
tab and continues on the page (default: dashboard). Opening such a link directly is not recorded.

**Member app.** `GET /member/me` and `GET /member/me/organizations` carry `supportAccess`. With it, a banner on top of
every page says "Support-Zugriff als Plattform-Admin" and links back to the admin portal (`VITE_ADMIN_URL`, optional;
without it the banner has no link). The organization list contains the opened organization, marked as support access,
in addition to the person's own ones. An admin without any organization sees a note pointing to the admin portal
instead of the choice between waiting and creating an organization (recognised by the realm role in the token).

**Audit.** `audit_log.via_platform_admin` is set for changes made while `actsAsPlatformAdmin` holds. The entry carries
the admin's name as for anyone; a later history view adds "hopps-Support" from the mark.

**Live updates.** The document WebSocket decides access outside the HTTP request, so the upgrade check passes on
whether the caller is a platform admin.

## Left to the builder

Names of DTO fields beyond `supportAccess`, layout of the banner and of the button, wording in the other languages.

# hopps — self-hosted deployment

`docker-compose.yaml` runs a complete Hopps installation on a single host. It is
the core (frontend, API, e-invoice reader, database, files on a local volume).
The identity provider is chosen with `HOPPS_AUTH_PROVIDER` in `.env`, see
[Identity provider](#identity-provider).

Optional parts are overlays listed in `COMPOSE_FILE` in `.env`:

| Overlay                        | Adds                                          |
|--------------------------------|-----------------------------------------------|
| `docker-compose.keycloak.yaml` | Hopps's own Keycloak, see [B](#b-the-bundled-keycloak) |
| `docker-compose.s3.yaml`       | MinIO as file storage, see [File storage](#file-storage) |
| `docker-compose.document-ai.yaml` | Reading of non-ZUGFeRD receipts, see [Document AI](#document-ai) |

Every `docker compose` command in this directory then includes them. Don't pass
`-f` by hand: it replaces `COMPOSE_FILE`, so an overlay listed there would
silently drop out.

## Quick start

```bash
cp .env.example .env
# fill in the empty values (passwords, Azure/OpenAI only if wanted)
docker compose up -d
```

This runs the bundled Keycloak, the default. Open the SPA at the
`PUBLIC_SPA_URL` from your `.env` (default <http://localhost:8080>) and click
**Start initial setup**. This creates your association and its first
administrator account in Keycloak. Once that is done the start page only
offers the login; see [Single-tenant mode](#single-tenant-mode).

To use an existing Authentik instead, see [A](#a-an-existing-authentik).

## What runs

| Service          | Purpose                                   | Default published port |
|------------------|-------------------------------------------|------------------------|
| `frontend`       | React SPA                                 | 8080                   |
| `org`            | Main API (organizations, receipts, banking) | 8101                 |
| `zugferd`        | ZUGFeRD/XRechnung extraction              | internal only          |
| `postgres`       | Database (`org`, plus `keycloak` if used) | 5432 (localhost only)  |

With `docker-compose.s3.yaml` added:

| Service          | Purpose                                   | Default published port |
|------------------|-------------------------------------------|------------------------|
| `minio`          | S3-compatible storage for uploaded receipts | 9000/9001 (localhost only) |

With `docker-compose.document-ai.yaml` added (see [Document AI](#document-ai)):

| Service          | Purpose                                   | Default published port |
|------------------|-------------------------------------------|------------------------|
| `az-document-ai` | Receipt OCR via Azure Document Intelligence | internal only        |

With `docker-compose.keycloak.yaml` added:

| Service          | Purpose                                   | Default published port |
|------------------|-------------------------------------------|------------------------|
| `keycloak`       | Login and user management                 | 8092                   |
| `mailpit`        | Catches Keycloak's mail during evaluation | 8025 (localhost only)  |

## Configuration

Everything is driven from `.env`; see `.env.example` for the full list.

The `PUBLIC_*` URLs are the addresses a **browser** uses. They end up in the
SPA bundle, in the expected token issuer, and in redirect URIs, so they have to
be the real externally reachable addresses and not e.g. `keycloak:8080`.
Service-to-service traffic uses the compose network names and is unaffected.

### Putting it behind a reverse proxy

1. Point `PUBLIC_SPA_URL` and `PUBLIC_ORG_URL` (and `PUBLIC_KEYCLOAK_URL` with
   the Keycloak overlay) at the `https://` hostnames.
2. With the Keycloak overlay, uncomment `KC_PROXY_HEADERS=xforwarded` in `.env`
   so Keycloak trusts the `X-Forwarded-*` headers.
3. Recreate the stack: `docker compose up -d`.

### Passwords and keys as files

Passwords and keys can also be loaded from files, for example, Docker secrets mounted under `/run/secrets/`. Set `<NAME>_FILE` to the file path instead of `<NAME>`. Setting both variables causes the container to exit with an error. This feature requires Hopps images newer than 2.3.1.

| Service | Variables that support `_FILE` |
|---|---|
| `postgres` | `POSTGRES_PASSWORD` |
| `org` | `QUARKUS_DATASOURCE_PASSWORD`, `QUARKUS_KEYCLOAK_ADMIN_CLIENT_PASSWORD`, `QUARKUS_S3_AWS_CREDENTIALS_STATIC_PROVIDER_SECRET_ACCESS_KEY`, `HOPPS_AUTHENTIK_API_TOKEN` |
| `zugferd` | `HOPPS_AZURE_OPENAI_KEY` |
| `az-document-ai` | `HOPPS_AZURE_DOCUMENT_AI_KEY`, `HOPPS_AZURE_OPENAI_KEY` |
| `minio` | `MINIO_ROOT_PASSWORD` |

The bundled Keycloak (`docker-compose.keycloak.yaml`) does not support file-based passwords and continues to read them from `.env`.

To load additional variables of the `org`, `zugferd` or `az-document-ai` services from files, add their names to `HOPPS_EXTRA_SECRET_VARS` (space-separated). This extends the list of variables already supported by the image. Then set the corresponding `_FILE` variable:

```yaml
org:
  environment:
    HOPPS_EXTRA_SECRET_VARS: QUARKUS_OIDC_CREDENTIALS_SECRET
    QUARKUS_OIDC_CREDENTIALS_SECRET_FILE: /run/secrets/oidc_client_secret
```

For example, the following configuration can be added through a Compose overlay. The password is stored in `./secrets/postgres_password`, while `POSTGRES_PASSWORD` is left empty in `.env`:

```yaml
services:
  postgres:
    secrets:
      - postgres_password
    environment:
      POSTGRES_PASSWORD_FILE: /run/secrets/postgres_password

  org:
    secrets:
      - postgres_password
    environment:
      QUARKUS_DATASOURCE_PASSWORD_FILE: /run/secrets/postgres_password

secrets:
  postgres_password:
    file: ./secrets/postgres_password
```

Add the overlay file to `COMPOSE_FILE`. Note that `docker-compose.override.yaml` is not loaded automatically when `COMPOSE_FILE` is explicitly set.

## Identity provider

Hopps supports two, selected with `HOPPS_AUTH_PROVIDER` in `.env`. The
`.env.example` ships with `keycloak`.

### A) An existing Authentik

In `.env`, switch the provider and drop the Keycloak overlay, then fill in
block A:

```bash
HOPPS_AUTH_PROVIDER=authentik
COMPOSE_FILE=docker-compose.yaml
```

No Keycloak runs then: the core stack talks to your Authentik directly.

For installations whose accounts live in an Authentik (e.g. Kollicloud). Hopps
keeps no accounts of its own: people log in with their Authentik account, and
inviting someone into an organization links their existing account or creates
one in Authentik.

Registering an organization works like with Keycloak: it creates the founder's
account in Authentik, with the password from the registration form. If
Authentik already has an account for that email, the registration is refused;
that person logs in and creates their organization from there. In
[single-tenant mode](#single-tenant-mode) this works only for the initial setup.

In Authentik:

1. Create an **OAuth2/OpenID provider**:
   - Client type **Public** (the SPA is a browser app and holds no secret).
   - Redirect URI `<PUBLIC_SPA_URL>/`, strict. It serves both login and logout.
   - Subject mode **Based on the User's UUID**. Hopps stores the UUID when it
     invites someone and matches it against the token's `sub`; with the default
     (hashed ID) invited members cannot log in.
   - Scopes `openid`, `email`, `profile` and `offline_access`. Hopps uses the
     email as the user's name and needs `offline_access` for refresh tokens.
2. Create an **Application** for that provider. Its issuer (from
   `.well-known/openid-configuration`, trailing slash included) goes into
   `PUBLIC_OIDC_ISSUER_URL`, the provider's client ID into `OIDC_CLIENT_ID`.
3. Create a **service account** allowed to view, create and delete users and to
   set their passwords, and an API token for it. That goes into `AUTHENTIK_API_TOKEN`, Authentik's base URL
   into `AUTHENTIK_URL`.
4. For invitations of people without an account: give the brand a **recovery
   flow** whose Authentication is *No requirement*. Optionally put the UUID of
   an **Email stage** into `AUTHENTIK_EMAIL_STAGE_ID` so Authentik mails the
   set-password link; without it the inviting admin sees the link and passes it
   on, but only with a single organization (`HOPPS_TENANCY_MODE=single`). With
   several organizations, an invitation that could not be mailed is marked as
   failed and no link is made.

#### Accounts managed in Authentik only

With `AUTHENTIK_PROVISIONING=external`, hopps gets no admin rights in Authentik:
it never creates or deletes an account, and steps 3 and 4 above are not needed.

- **Initial setup:** the anonymous registration is closed. The owner logs in
  with their Authentik account and creates the association (optionally reserved
  with `HOPPS_SETUP_OWNER_EMAIL`).
- **Invitations:** hopps links the Authentik account with the invited email and
  sends its own notice (needs hopps's mailer, `QUARKUS_MAILER_*`). With an
  `AUTHENTIK_API_TOKEN` that may only *view* users, the account is linked right
  away; without one, or if the person has no account yet, the first login links
  it by email. From then on hopps knows the person by the token's `sub` only,
  so a later email change in Authentik keeps them linked.
- **Email trust:** linking by email only uses an email the token marks as
  verified (`email_verified`). Authentik's default *email* scope mapping sends
  `false`. Either use a mapping that returns `true` for addresses you trust, or
  set `AUTHENTIK_TRUST_UNVERIFIED_EMAIL=true` if people cannot change their own
  email address in Authentik (user settings flow without an email field).

#### Roles from Authentik groups

With a single organization (`HOPPS_TENANCY_MODE=single`), each role can be bound
to an Authentik group, e.g. created by a blueprint: `AUTHENTIK_GROUP_OWNER`,
`AUTHENTIK_GROUP_ADMIN` (board), `AUTHENTIK_GROUP_TREASURER` and
`AUTHENTIK_GROUP_VIEWER` (reader). Works with both provisioning modes.

- hopps reads the groups from the token's `groups` claim (scope `profile`).
- At their login, someone in a mapped group joins the association with that
  role; in several groups, the strongest counts (owner, board, treasurer,
  reader). Leaving the group changes or ends the role at the next login. The
  last owner always stays.
- Such roles are marked in the member list and cannot be changed or removed in
  hopps. Roles given in hopps (invitations, the setup) stay untouched by groups.
- Someone in none of the groups and without an invitation gets no access.

If the `org` container cannot reach the issuer under its public address, set `OIDC_INTERNAL_URL` to the same
URL with an internal host. The issuer inside the tokens is still checked
against `PUBLIC_OIDC_ISSUER_URL`.

### B) The bundled Keycloak

The default, for installations without an identity provider. `.env.example`
already contains these lines; fill in block B (add `:docker-compose.s3.yaml` to
combine it with MinIO):

```bash
HOPPS_AUTH_PROVIDER=keycloak
COMPOSE_FILE=docker-compose.yaml:docker-compose.keycloak.yaml
COMPOSE_PATH_SEPARATOR=:
```

The overlay adds Keycloak and mailpit, and points `org` and `frontend` at it.
Both lines are needed: the variable tells the backend where accounts live, the
overlay runs the Keycloak it talks to. People register
organizations themselves, and invitations create Keycloak accounts.

The SPA logs in at Keycloak like at any other OpenID Connect provider. The
overlay sets its issuer (`<PUBLIC_KEYCLOAK_URL>/realms/quarkus`) and client for
you.

> **Upgrading:** the frontend no longer reads `VITE_KEYCLOAK_URL`,
> `VITE_KEYCLOAK_REALM` and `VITE_KEYCLOAK_CLIENT_ID`. If you set them yourself
> (own compose file, Helm values), replace them with
> `VITE_OIDC_PROVIDER_URL=<keycloak url>/realms/<realm>` and
> `VITE_OIDC_CLIENT_ID=<client id>`. Without them the SPA does not start.

The Keycloak realm is imported only on the very first start (existing realms are
left alone). If you change `PUBLIC_SPA_URL` afterwards, update the `quarkus-app`
client's redirect URIs and web origins in the Keycloak admin console as well.

#### Email

`mailpit` catches every mail Keycloak sends and shows it at
<http://localhost:8025>. It exists so invitations can be verified without
sending anything. For production, point the realm at a real SMTP server in
*Keycloak → Realm settings → Email*.

Hopps also sends mail itself, e.g. the notice to an invited person who already
has an account. It goes to mailpit as well until the `QUARKUS_MAILER_*`
variables in `.env` name a real SMTP server (see `.env.example`).

#### Brokering to another provider

Keycloak can in turn broker logins to any OpenID Connect provider — Authentik,
Entra ID, Google Workspace, another Keycloak — so people sign in with an account
they already have. The login page then shows an extra button next to the
password form, and the first sign-in creates the matching Keycloak account
automatically. Unlike option A, the accounts live in Keycloak.

It is off by default. Switch it on with `IDP_ENABLED=true` plus the endpoints of
your provider in `.env`; the realm import applies it on the first start.

**[EXTERNAL-IDP.md](EXTERNAL-IDP.md) has the full walkthrough** — which endpoint
goes where, how to get the provider's logo onto the button, the pitfalls around
issuer and logout, and a throwaway Authentik you can test against locally.

## Single-tenant mode

A self-hosted installation serves exactly one association, so the stack runs
with `HOPPS_TENANCY_MODE=single` by default. Compared to the hosted SaaS
(`multi`) this means:

- **One organization, created once.** There are two ways to do the initial
  setup. **Start initial setup** creates the association and a new
  administrator account. Someone who already has an account, e.g. in an
  existing Authentik, clicks **Login** instead and creates the association
  after logging in; that account becomes its first administrator. As soon as
  the organization exists the setup is closed for good: the start page only
  shows the login, `/register` redirects home, and the API answers `403`
  (`SETUP_COMPLETE`) to further sign-ups.
- **Setup reserved for one account (optional).** Set `HOPPS_SETUP_OWNER_EMAIL`
  to the email of the account that should create the association. The account
  has to exist at the identity provider already.
  The start page then shows only the login, the public sign-up is closed, and
  only that account gets the setup after logging in; everyone else sees *No
  access* (the API answers `403`, `SETUP_NOT_ALLOWED`). Left empty, anyone may
  do the setup as described above. The org service refuses to start with the
  variable set outside single-tenant mode.
- **Access by invitation only.** Someone who can log in - through a password
  account or an [external identity provider](#identity-provider) -
  but is not a member of the organization sees *No access* with a logout
  button. They cannot create an organization of their own. A member with
  administrator rights invites them under *Settings → Association → Add member*;
  Keycloak sends the invitation mail (caught by `mailpit` until you configure
  SMTP). If a Keycloak account for that email already exists (typical for
  identity-provider logins), the invitation links it instead of creating one.
- **The SaaS admin API is off.** Everything under `/admin` (estate overview,
  impersonation) answers `404`. The separate admin app is not part of this stack.

The org service refuses to start with `HOPPS_TENANCY_MODE=single` while the
database holds more than one organization, so a multi-tenant database cannot be
switched over by accident. Switching from `single` to `multi` is always possible.

The SPA reads the mode from the backend (`GET /instance`); there is nothing to
configure on the frontend.

The initial setup, like the public sign-up of the hosted SaaS, is protected by an
[ALTCHA](https://altcha.org) proof of work that the browser solves before the
request is sent: no cookies, no third-party service. Nothing needs configuring for
a single org container. With several replicas, give them one shared
`HOPPS_ALTCHA_HMAC_SECRET`, otherwise a challenge issued by one replica is
rejected by another.

## File storage

Uploaded files (receipts, logos, bank import files) go to the `org_storage`
volume by default. That needs no extra service, but works with a single `org`
container only, since a local directory is not shared between containers.

To keep them in MinIO instead, add `docker-compose.s3.yaml` to `COMPOSE_FILE`
and fill in block C of `.env`. The `org_storage` volume then stays empty.

**Upgrading an installation that already stores files in MinIO:** MinIO used
to be part of the core. Add `docker-compose.s3.yaml` to `COMPOSE_FILE` before
upgrading, or existing receipts will 404: `org` would start fine on an empty
volume. Switching storage never moves files; to move them, copy them out of
MinIO first (`mc mirror`), keeping their paths.

## Document AI

ZUGFeRD/XRechnung e-invoices are always read automatically by `zugferd`. Every
other receipt (photos, scans, plain PDFs) needs `az-document-ai`, which is off
by default because it sends the receipts to Azure Document Intelligence and
Azure OpenAI. Without it those receipts are marked for manual entry.

To enable it, append `:docker-compose.document-ai.yaml` to `COMPOSE_FILE` in
`.env` and fill in block D (`HOPPS_AZURE_DOCUMENT_AI_ENDPOINT`,
`HOPPS_AZURE_DOCUMENT_AI_KEY`) and the Azure OpenAI keys
(`HOPPS_AZURE_OPENAI_RESOURCE_NAME`, `HOPPS_AZURE_OPENAI_DEPLOYMENT_NAME`,
`HOPPS_AZURE_OPENAI_KEY`). These are the operator's own accounts.

`zugferd` also uses the Azure OpenAI keys, to suggest tags for e-invoices. Left
empty, e-invoices are still read, just without tags. Note that `zugferd` still
attempts the Azure OpenAI call in that case, so the invoice data is sent in a
request Azure then rejects.

## Versions

`TAG` pins every Hopps image (`frontend`, `org`, `zugferd`, `az-document-ai`,
`hopps-keycloak`). They are released together as `vX.Y.Z` and all carry the tag
`X.Y.Z`. There is no `latest` tag; always pin explicitly. Before raising `TAG`,
read the upgrade notes of every release in between on the
[releases page](https://github.com/hopps-app/hopps/releases).

## Backups

Two volumes hold all state:

- `hopps-app_postgres_data` — application data, and Keycloak's users with the
  Keycloak overlay
- `hopps-app_org_storage` — uploaded files (`hopps-app_minio_data` with the S3
  overlay)

Back up both together; a receipt row without its file is not recoverable.

## Data retention

The org service deletes some personal data once it is no longer needed. A job
runs every night at 03:15 (container time) and logs per kind of data how many
entries it deleted and up to which point in time.

| What is deleted | Variable | `.env.example` |
|---|---|---|
| Daily time in the app per member, behind the admin activity chart | `HOPPS_RETENTION_MEMBER_ACTIVITY` | `90d` |
| Log of hopps admins who signed in as a member or opened an organization through support access | `HOPPS_RETENTION_ADMIN_ACCESS_LOG` | `365d` |
| Uploaded file of a bank import that failed; the import itself stays in the list | `HOPPS_RETENTION_FAILED_BANK_IMPORT_FILES` | `30d` |
| Bank import files no import points to, older than one day | none, always | |
| Invitation into an organization that was not taken up, with the person if it was all they had in hopps, and the account hopps created for them if it was never used (storage limitation, Art. 5(1)(e) GDPR) | `HOPPS_RETENTION_INVITATIONS` | `30d` |

- Periods are durations with unit: `90d` is 90 days. A number without unit
  means seconds; the org service refuses to start with a period shorter than
  one day, and with a member activity period shorter than `7d`, the window of
  the chart.
- An empty or missing variable switches that deletion off: the data is kept.
  The startup log names each period or says that the data is kept forever.
- Changing a period needs a restart of `org`, no new release. The next nightly
  run deletes with the new period.
- The admin access log is only written in multi-tenant mode; in single-tenant
  mode there is no admin app to act through.
- Undoing a bank import deletes its uploaded file right away. Files of
  successful and partially successful imports are kept.
- Invitations sent before the upgrade count from the day of the upgrade.
  An admin who wants to try again after an invitation was deleted invites the
  person again.
- Removing a person from their last organization (or the person leaving it)
  deletes them, and their account at the identity provider if hopps created
  it (for someone who never worked in hopps, only if the account was never
  used). Accounts that existed before, for example in an Authentik used for
  single sign-on, are never deleted. Founders' accounts from before this
  release count as not created by hopps.
- Backups keep deleted data until the backups themselves are removed.

## Other files

- `docker-compose.keycloak.yaml` — overlay adding Keycloak and mailpit, see
  [The bundled Keycloak](#b-the-bundled-keycloak).
- `docker-compose.s3.yaml` — overlay storing files in MinIO, see
  [File storage](#file-storage).
- `docker-compose.document-ai.yaml` — overlay adding `az-document-ai`, see
  [Document AI](#document-ai).
- `docker-compose-infra-only.yaml` — Postgres and MinIO only, for running the
  backend from an IDE. Development helper, not for deployment.
- `docker-compose.authentik.yaml` — throwaway Authentik for local testing
  only, not part of a deployment. With `HOPPS_AUTH_PROVIDER=authentik` you
  point `.env` at your own Authentik instead.
- `hopps-realm.json` — the Keycloak realm imported on first start.
- `EXTERNAL-IDP.md` — letting Keycloak broker logins to an existing OIDC provider.

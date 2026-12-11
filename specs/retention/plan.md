# Retention implementation plan

How [spec.md](spec.md) is built. Order of work: [tasks.md](tasks.md).

Base branch: `main`. Phase 1 (#974) is one branch and one pull request; each later issue is its own branch.

---

## 1. Decisions

Architecture decisions are ADRs in [architecture/retention/adr/](../../architecture/retention/adr/):

| ADR | Decision |
|---|---|
| [0001](../../architecture/retention/adr/0001-admin-access-logs-deleted-after-12-months.md) | Impersonation and support access logs are deleted after 12 months |

Design decisions:

| # | Decision | Why |
|---|---|---|
| D1 | **One `@ConfigMapping` for all periods**, `RetentionConfig` in `shared/retention`, prefix `hopps.retention` | "One place" from #974; same pattern as `TenancyConfig` and `StorageConfig` |
| D2 | **Defaults only in `RetentionConfig`** (`@WithDefault`), not in Compose, Helm or `application.properties` | One value to change when a default changes; Compose and Helm pass a variable only when the operator sets it |
| D3 | **Each slice keeps its own deletion job**, reading its period from `RetentionConfig` | Vertical slices: the job knows its tables. Only the configuration is shared |
| D4 | **One daily run per job, at night**, as `MemberActivityPruneJob` today (`0 15 3 * * ?`) | Same as Nextcloud, Sentry and Mattermost; one day of delay is fine for periods counted in days |
| D5 | **Durations, not day counts** (`Duration`, written `90d`) | Same format as the chatbot service (`hoppler.retention.*`) and Synapse; Quarkus converts it without code |
| D6 | **Each job logs count and cutoff** on INFO, no personal data | Shows that deletion runs, see quality goal 4 |

---

## 2. Backend: `backend/app.hopps.org`

### 2.1 Configuration

```java
package app.hopps.shared.retention;

@ConfigMapping(prefix = "hopps.retention")
public interface RetentionConfig {

    /** Daily activity of members behind the admin activity chart. */
    @WithDefault("90d")
    Duration memberActivity();

    /** Impersonation and support access logs, see ADR 0001. */
    @WithDefault("365d")
    Duration adminAccessLog();

    // later: bankImportFiles (#972), invitations (#977), deletedOrganizations (#976)
}
```

| Property | Environment variable | Default |
|---|---|---|
| `hopps.retention.member-activity` | `HOPPS_RETENTION_MEMBER_ACTIVITY` | `90d` |
| `hopps.retention.admin-access-log` | `HOPPS_RETENTION_ADMIN_ACCESS_LOG` | `365d` |

Impersonation and support access share one period: both answer "which hopps admin looked into which organization",
and an operator would not want them to differ. Startup fails when a period is shorter than one day (validation in
`RetentionConfig`). A number without unit is read by Quarkus as seconds, so `HOPPS_RETENTION_ADMIN_ACCESS_LOG=365`
would otherwise delete every row older than six minutes.

### 2.2 Member activity

- Remove `MemberActivityRepository.RETENTION_DAYS` and its Javadoc about long-range trends.
- `MemberActivityPruneJob` reads `retentionConfig.memberActivity()`. Cutoff: today minus the period in days plus one,
  as today.
- The admin charts read 7 days (`AdminDashboardResource.ACTIVITY_WINDOW_DAYS`,
  `AdminOrganizationRepository.ACTIVITY_WINDOW_DAYS`), so 90 days does not affect them. A test makes sure the
  configured period is never shorter than the chart window (startup check).

### 2.3 Admin access logs

- New `AdminAccessLogPruneJob` in `member/service` (both entities live in `member/domain`), daily at `0 30 3 * * ?`.
- Deletes rows of `impersonation_audit` and `support_access_audit` with `created_at` before now minus the period,
  with one bulk `delete` per table. The `created_at` indexes already exist (`idx_impersonation_audit_created`,
  `idx_support_access_audit_created`).
- Update the class Javadoc of `ImpersonationAudit` and `SupportAccessAudit` to point at ADR 0001. The migration
  comments stay as they are (Flyway checksum).

### 2.4 Tests

- `RetentionConfigTest`: defaults, override through a test profile, startup fails on `0d` and on `365` (seconds).
- `MemberActivityPruneJobTest`: rows at the cutoff stay, one day older are deleted.
- `AdminAccessLogPruneJobTest`: same for both tables; rows of other tables untouched.
- Check that an empty environment variable (Compose passes `${VAR:-}`) falls back to the default.

---

## 3. Deployment configuration

| Where | Change |
|---|---|
| `infrastructure/hopps-app/docker-compose.yaml` | `HOPPS_RETENTION_MEMBER_ACTIVITY: ${HOPPS_RETENTION_MEMBER_ACTIVITY:-}` and the same for the admin access log on the `org` service |
| `infrastructure/hopps-app/.env.example` | commented block "Retention" with both variables and their defaults |
| `charts/hopps/values.yaml` | `org.retention.memberActivity: ""`, `org.retention.adminAccessLog: ""`, comment with the defaults |
| `charts/hopps/templates/org/deployment.yaml` | set each variable only when the value is not empty |
| `charts/hopps/Chart.yaml` | bump `version`, then in `hopps.cloud` the HelmRelease versions (see CLAUDE.md) |

---

## 4. Documentation

- `infrastructure/hopps-app/README.md`: new section "Data retention" after "Backups", with one table: what is
  deleted, variable, default, when the job runs. The later issues add their rows here. Note that backups keep
  deleted data until they expire themselves.
- `docs/wissensdatenbank/03-technik-hosting-datenschutz.md`, section "Aufbewahrung & Revisionssicherheit": the
  periods and that they are configurable.
- `docs/wissensdatenbank/02-funktionsumfang.md`: row for retention periods (status, evidence, date).
- Release PR upgrade notes: the first run deletes older activity and admin access data (see spec, open questions).

---

## 5. Later phases

Each adds one property to `RetentionConfig`, one row in the README table, the Compose, `.env.example` and Helm
entries, and its own job and tests in its slice.

| Issue | Property | Default | Job in slice |
|---|---|---|---|
| #972 | `hopps.retention.bank-import-files` | `30d` | `bankimport` |
| #977 | `hopps.retention.invitations` | `30d` | `member` |
| #976 | `hopps.retention.deleted-organizations` | `90d` | `organization` |

## 6. Risks

| Risk | Mitigation |
|---|---|
| Wrong period deletes data that is still needed | startup validation (at least one day, activity not shorter than the chart window), defaults in one class, tests at the cutoff |
| Operators are surprised by deleted data after the upgrade | upgrade notes in the release PR, README section |
| Audit logs are deleted although an audit needs them | ADR 0001 states the reason; the period is configurable upwards |
| Job does not run (scheduler off, replica count) | INFO log per run; the chart runs one org replica |

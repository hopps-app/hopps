# Retention implementation plan

How [spec.md](spec.md) is built. Order of work: [tasks.md](tasks.md).

Base branch: `main`. Phase 1 (#974) is one branch and one pull request; each later issue is its own branch.

---

## 1. Decisions

Architecture decisions are ADRs in [architecture/hopps/adr/](../../architecture/hopps/adr/):

| ADR | Decision |
|---|---|
| [0001](../../architecture/hopps/adr/0001-admin-access-logs-deleted-after-12-months.md) | Impersonation and support access logs are deleted after 12 months |

Design decisions:

| # | Decision | Why |
|---|---|---|
| D1 | **One `@ConfigMapping` for all periods**, `RetentionConfig` in `shared/retention`, prefix `hopps.retention` | "One place" from #974; same pattern as `TenancyConfig` and `StorageConfig` |
| D2 | **A period that is not set or empty switches its deletion off.** The recommended periods are in `.env.example` and the Helm `values.yaml`, not in code | The operator decides; SmallRye reads an empty variable (Compose passes `${VAR:-}`) as not set for `Optional`, while it refuses an empty value for a `@WithDefault` property |
| D3 | **One `RetentionJob` in `shared/retention` runs a `RetentionTask` per slice** (`Instance<RetentionTask>`); each task reads its period from `RetentionConfig` | Vertical slices: the task knows its tables, files or IdP accounts. One schedule and one place in the log; a failing task does not stop the others |
| D4 | **One daily run, at night**, at the time of the former `MemberActivityPruneJob` (`0 15 3 * * ?`) | Same as Nextcloud, Sentry and Mattermost; one day of delay is fine for periods counted in days |
| D5 | **Durations, not day counts** (`Duration`, written `90d`) | Same format as the chatbot service (`hoppler.retention.*`) and Synapse; Quarkus converts it without code |
| D6 | **`RetentionJob` logs count and cutoff per task** on INFO, no personal data; a failing task on ERROR | Shows that deletion runs, see quality goal 4 |

---

## 2. Backend: `backend/app.hopps.org`

### 2.1 Configuration

```java
package app.hopps.shared.retention;

@ConfigMapping(prefix = "hopps.retention")
public interface RetentionConfig {

    /** Daily activity of members behind the admin activity chart; empty to keep it. */
    Optional<Duration> memberActivity();

    /** Impersonation and support access logs, see ADR 0001; empty to keep them. */
    Optional<Duration> adminAccessLog();

    // later: failedBankImportFiles (#972), invitations (#977), deletedOrganizations (#976)
}
```

| Property | Environment variable | Recommended |
|---|---|---|
| `hopps.retention.member-activity` | `HOPPS_RETENTION_MEMBER_ACTIVITY` | `90d` |
| `hopps.retention.admin-access-log` | `HOPPS_RETENTION_ADMIN_ACCESS_LOG` | `365d` |

Not set or empty: nothing is deleted. The startup log names each period or says the data is kept forever.

Impersonation and support access share one period: both answer "which hopps admin looked into which organization",
and an operator would not want them to differ. Startup fails when a period is shorter than one day (`RetentionStartupValidator`). A number without unit is read by Quarkus as seconds, so `HOPPS_RETENTION_ADMIN_ACCESS_LOG=365`
would otherwise delete every row older than six minutes.

### 2.2 Member activity

- Remove `MemberActivityRepository.RETENTION_DAYS` and its Javadoc about long-range trends.
- `MemberActivityRetention` (`member/service`, replaces `MemberActivityPruneJob`) reads
  `retentionConfig.memberActivity()`. Cutoff: today minus the period in days plus one, as before.
- The admin charts read 7 days (`AdminDashboardResource.ACTIVITY_WINDOW_DAYS`,
  `AdminOrganizationRepository.ACTIVITY_WINDOW_DAYS`), so 90 days does not affect them. A test makes sure the
  configured period is never shorter than the chart window (startup check).

### 2.3 Admin access logs

- New `AdminAccessLogRetention` in `member/service` (both entities live in `member/domain`).
- Deletes rows of `impersonation_audit` and `support_access_audit` with `created_at` before now minus the period,
  with one bulk `delete` per table. The `created_at` indexes already exist (`idx_impersonation_audit_created`,
  `idx_support_access_audit_created`).
- Update the class Javadoc of `ImpersonationAudit` and `SupportAccessAudit` to point at ADR 0001. The migration
  comments stay as they are (Flyway checksum).

### 2.4 Tests

- `RetentionConfigTest`: not set and empty variables (Compose passes `${VAR:-}`) keep the data, environment
  variables are read, startup fails on `0d`, on `365` (seconds) and on an activity period shorter than the charts.
- `RetentionJobTest`: every task runs; a failing task does not stop the others.
- `RetentionNotSetTest`: without a period neither task deletes anything.
- `MemberActivityRetentionTest`: rows at the cutoff stay, one day older are deleted.
- `AdminAccessLogRetentionTest`: same for both tables.

---

## 3. Deployment configuration

| Where | Change |
|---|---|
| `infrastructure/hopps-app/docker-compose.yaml` | `HOPPS_RETENTION_MEMBER_ACTIVITY: ${HOPPS_RETENTION_MEMBER_ACTIVITY:-}` and the same for the admin access log on the `org` service |
| `infrastructure/hopps-app/.env.example` | block "Retention" with both variables set to the recommended periods; empty keeps the data |
| `charts/hopps/values.yaml` | `org.retention.memberActivity: 90d`, `org.retention.adminAccessLog: 365d`; `""` keeps the data |
| `charts/hopps/templates/org/deployment.yaml` | set each variable only when the value is not empty |
| `charts/hopps/Chart.yaml` | bump `version`, then in `hopps.cloud` the HelmRelease versions (see CLAUDE.md) |

---

## 4. Documentation

- `infrastructure/hopps-app/README.md`: new section "Data retention" after "Backups", with one table: what is
  deleted, variable, recommended period, when the job runs. The later issues add their rows here. Note that backups keep
  deleted data until they expire themselves.
- `docs/wissensdatenbank/03-technik-hosting-datenschutz.md`, section "Aufbewahrung & Revisionssicherheit": the
  periods and that they are configurable.
- `docs/wissensdatenbank/02-funktionsumfang.md`: row for retention periods (status, evidence, date).
- Release PR upgrade notes: with Helm the first run deletes older activity and admin access data; with Compose the
  variables have to be added to `.env` (see spec, open questions).

---

## 5. Later phases

Each adds one property to `RetentionConfig`, one row in the README table, the Compose, `.env.example` and Helm
entries, and its own `RetentionTask` and tests in its slice.

| Issue | Property | Default | Task in slice |
|---|---|---|---|
| #972 | `hopps.retention.failed-bank-import-files` | `30d` | `bankimport` (`FailedBankImportFileRetention`; also `BankImportFileLeftoverCleanup` without a period, and deletion on undo) |
| #977 | `hopps.retention.invitations` | `30d` | `member` (`InvitationRetention`; also deletion of the account hopps created when a person is deleted, `IdentityAccountCleanup`) |
| #976 | `hopps.retention.deleted-organizations` | `90d` | `organization` |

## 6. Risks

| Risk | Mitigation |
|---|---|
| Wrong period deletes data that is still needed | startup validation (at least one day, activity not shorter than the chart window), tests at the cutoff |
| Operators are surprised by deleted data after the upgrade | upgrade notes in the release PR, README section |
| Audit logs are deleted although an audit needs them | ADR 0001 states the reason; the period is configurable upwards |
| Job does not run (scheduler off, replica count) | INFO log per run; the chart runs one org replica |

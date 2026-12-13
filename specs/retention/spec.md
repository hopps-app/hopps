# Retention spec

hopps deletes personal data once it is no longer needed. Every retention period is a setting in one place, and an
operator can change it without a new release.

Status: **phases 1 to 3 done** (#974, #972, #977), phase 4 planned. Epic [#657](https://github.com/hopps-app/hopps/issues/657) (DSGVO). Issues:
[#974](https://github.com/hopps-app/hopps/issues/974) (activity and admin access logs, builds the mechanism),
[#972](https://github.com/hopps-app/hopps/issues/972) (bank import files),
[#977](https://github.com/hopps-app/hopps/issues/977) (invitations and sign-in accounts),
[#976](https://github.com/hopps-app/hopps/issues/976) (deleted organizations).

## Goals and scope

| Phase | What is deleted | Default | Issues |
| --- | --- | --- | --- |
| 1 | Daily activity of members (admin activity chart) | 90 days | #974 |
| 1 | Impersonation log (`impersonation_audit`) | 12 months | #974 |
| 1 | Support access log (`support_access_audit`) | 12 months | #974 |
| 2 | Uploaded file of a failed bank import; on undo the file goes at once, files no import points to after one day | 30 days | #972 |
| 3 | Invitations that were never accepted are deleted (Art. 5(1)(e) GDPR), with the person if it was all they had and the unused account hopps created for them. On removal from the last organization, the account hopps created goes at once | 30 days | #977 |
| 4 | Organizations marked as deleted, with all their data | 90 days | #976 |

Phase 1 also builds the shared parts: the configuration group, the operator documentation and the test pattern. The
later phases each add one entry.

Out of scope for now: the change log (`audit_log`), see [open questions](#open-questions). Retention in the chatbot
service (Hoppler transcripts, question log, reports) is planned on the `hoppler` branch with the same format
(`hoppler.retention.*`, durations like `30d`).

## Quality goals

1. **One place.** All periods of the org service are in one configuration group and in one table in the operator
   README. Nobody has to search the code to find out how long something is kept.
2. **Change without release.** Each period is an environment variable. Changing it needs a restart,
   not a build.
3. **Recommended periods ready to use.** `.env.example` and the Helm `values.yaml` set the periods above. A period
   that is not set or empty switches its deletion off; the startup log says so.
4. **Deletion is provable.** Each job logs how many rows it deleted and up to which date, without personal data.

## Constraints

- Backend: Java 21, Quarkus. Periods are `java.time.Duration` values in the Quarkus format (`90d`, `365d`). Months
  are not a duration unit, so 12 months is written as `365d`.
- Flyway migrations are never edited, also not their comments: the checksum would change. The comments in
  `V1.0.27__impersonation_audit.sql` and `V1.0.55__support_access.sql` ("never pruned") are superseded by
  [ADR 0001](../../architecture/hopps/adr/0001-admin-access-logs-deleted-after-12-months.md).
- Configuration reaches the container through Docker Compose (`infrastructure/hopps-app`) and the Helm chart
  (`charts/hopps`), which list the variables explicitly.

## Architecture and plan

- How it is built: [plan.md](plan.md), order of work: [tasks.md](tasks.md)
- No new tables, so there is no data model document.

## Architecture decision records

| # | Decision | Status |
| --- | --- | --- |
| [0001](../../architecture/hopps/adr/0001-admin-access-logs-deleted-after-12-months.md) | Admin access logs are deleted after 12 months | proposed |

## Open questions

- **Bank statement files of successful imports.** They are kept. The Bavarian state tax office (AO-Kartei § 147,
  Karte 3, 2014) says bank statements received electronically, also as csv, must be kept in that form for the
  retention period of § 147 Abs. 3 AO (8 years for Buchungsbelege since the BEG IV). Still to check: whether this
  applies to associations, and deleting the files at the end of the period. Proposal: own issue under #657.
- **ADR 0001** is proposed and still has to be accepted in the team (T001) before the release.
- **Change log (`audit_log`).** It records who changed or deleted which bookkeeping record. GoBD Rz. 59 requires
  changes and deletions of electronic bookings to be logged, Rz. 111 says the change history must not be changeable
  afterwards, and Rz. 146 requires bookings to stay checkable for the whole retention period (§ 147 AO). So it
  probably has to be kept as long as the records it documents, not 12 months. Still to check: which entries are
  GoBD relevant (confirmed bookings vs. drafts), and the exact § 147 AO periods. Until then it is kept. Proposal:
  own issue under #657.
- **Existing data on upgrade.** What happens depends on the deployment:
  - Helm (hopps.cloud and self-hosted): `values.yaml` sets `90d` and `365d`, so the first run after the upgrade
    deletes activity rows between 90 and 400 days old and admin access logs older than 12 months. Whoever needs the
    admin access history has to export it before the upgrade.
  - Compose: an existing `.env` lacks the variables, so nothing is deleted, and activity is kept forever instead of
    400 days. Deletion starts once the operator adds both variables from `.env.example`.

  Decided: both go into the upgrade notes of the release PR.

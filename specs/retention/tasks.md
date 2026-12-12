# Retention tasks

Ordered work for the [plan](plan.md). `[P]` = can run in parallel with the other `[P]` tasks of the same block.
Each block is one branch from `main` and one pull request back into `main`.

## 1. #974 Activity and admin access logs · `feat/974-retention`

Decisions:
- [ ] T001 Accept ADR 0001 (admin access logs deleted after 12 months) in the team

Backend (`backend/app.hopps.org`):
- [x] T010 `shared/retention/RetentionConfig` with `memberActivity` (`90d`) and `adminAccessLog` (`365d`), startup validation; `RetentionTask` and `RetentionJob`
- [x] T011 `MemberActivityRetention` replaces `MemberActivityPruneJob`, reads the period from `RetentionConfig`; remove `RETENTION_DAYS`
- [x] T012 `AdminAccessLogRetention` for `impersonation_audit` and `support_access_audit`
- [x] T013 Javadoc of `ImpersonationAudit` and `SupportAccessAudit` points at ADR 0001
- [x] T014 Tests: not set and empty keep the data, validation (bare number rejected), job runs all tasks, both tasks at the cutoff

Deployment:
- [x] T020 [P] Compose and `.env.example`: retention variables, recommended periods in `.env.example`
- [x] T021 [P] Helm: `org.retention.*` values with the recommended periods, deployment template, chart version bump

Documentation:
- [x] T030 [P] Operator README: section "Data retention" with the table
- [x] T031 [P] `docs/wissensdatenbank/`: `03-technik-hosting-datenschutz.md` and `02-funktionsumfang.md`
- [x] T032 Spec status to "phase 1 done"; open questions updated

## 2. #972 Bank import files · `feat/972-bank-import-file-retention`

- [x] T100 Undoing an import deletes its file after commit (`ImportFileReleasedEvent`)
- [x] T101 `hopps.retention.failed-bank-import-files` (`30d`) in `RetentionConfig`, `FailedBankImportFileRetention`; files of successful and partial imports are kept
- [x] T102 `FileStorage.list(prefix)` for S3 and local storage; `BankImportFileLeftoverCleanup` deletes files no import points to, older than one day
- [x] T103 Compose, `.env.example`, Helm (chart 0.4.4)
- [x] T104 README rows, `docs/wissensdatenbank/`, spec and plan
- [ ] T105 Update the acceptance criteria of #972 (30 days only for failed imports)

## 3. #977 Invitations · `feat/977-invitation-expiry`

- [ ] T200 `hopps.retention.invitations` (`30d`) in `RetentionConfig`, task in `member`, README row, deployment entries

## 4. #976 Deleted organizations · `feat/976-delete-organizations`

Needs #975.

- [ ] T300 `hopps.retention.deleted-organizations` (`90d`) in `RetentionConfig`, task in `organization`, README row, deployment entries

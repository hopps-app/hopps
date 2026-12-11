# Retention tasks

Ordered work for the [plan](plan.md). `[P]` = can run in parallel with the other `[P]` tasks of the same block.
Each block is one branch from `main` and one pull request back into `main`.

## 1. #974 Activity and admin access logs · `feat/974-retention`

Decisions:
- [ ] T001 Accept ADR 0001 (admin access logs deleted after 12 months) in the team

Backend (`backend/app.hopps.org`):
- [ ] T010 `shared/retention/RetentionConfig` with `memberActivity` (`90d`) and `adminAccessLog` (`365d`), startup validation
- [ ] T011 `MemberActivityPruneJob` reads the period from `RetentionConfig`; remove `RETENTION_DAYS`
- [ ] T012 `AdminAccessLogPruneJob` for `impersonation_audit` and `support_access_audit`
- [ ] T013 Javadoc of `ImpersonationAudit` and `SupportAccessAudit` points at ADR 0001
- [ ] T014 Tests: config defaults and validation (bare number rejected), both jobs at the cutoff, empty variable falls back to the default

Deployment:
- [ ] T020 [P] Compose and `.env.example`: retention variables
- [ ] T021 [P] Helm: `org.retention.*` values, deployment template, chart version bump

Documentation:
- [ ] T030 [P] Operator README: section "Data retention" with the table
- [ ] T031 [P] `docs/wissensdatenbank/`: `03-technik-hosting-datenschutz.md` and `02-funktionsumfang.md`
- [ ] T032 Spec status to "phase 1 done"; open questions updated

Rollout:
- [ ] T040 Check the admin activity chart on dev after the first night
- [ ] T041 Upgrade notes in the release PR mention the deletion of older data
- [ ] T042 `hopps.cloud`: HelmRelease chart versions in the overlays

## 2. #972 Bank import files · `feat/972-bank-import-file-retention`

- [ ] T100 `hopps.retention.bank-import-files` (`30d`) in `RetentionConfig`, job in `bankimport`, README row, deployment entries

## 3. #977 Invitations · `feat/977-invitation-expiry`

- [ ] T200 `hopps.retention.invitations` (`30d`) in `RetentionConfig`, job in `member`, README row, deployment entries

## 4. #976 Deleted organizations · `feat/976-delete-organizations`

Needs #975.

- [ ] T300 `hopps.retention.deleted-organizations` (`90d`) in `RetentionConfig`, job in `organization`, README row, deployment entries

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
- [x] T105 Update the acceptance criteria of #972 (30 days only for failed imports)

## 3. #977 Invitations · `feat/977-invitation-expiry`

Branches from `feat/972-bank-import-file-retention`; rebase onto `main` once #972 is merged.

Decisions:
- Invitations pending before the upgrade count from the day of the upgrade, so none is deleted right away.
- Only accounts hopps created are ever deleted. Existing accounts are marked as created by hopps where a membership or an association appointment says `createdByInvitation`; accounts of existing founders are not marked. New founder accounts are.
- Removal deletes an account hopps created even if it was used, once the person has worked in hopps; for a person who never did (a withdrawn or corrected invitation), only if it was never used. Expiry deletes it only if it was never used.
- An invitation not taken up in time is deleted, not kept as "expired": storage limitation (Art. 5(1)(e) GDPR) for people who never joined. To try again, an admin invites the person again. Its account is deleted first; if the identity provider fails, the invitation stays and the next run tries again.

Backend (`backend/app.hopps.org`):
- [x] T200 Migration: `invited_at` on `member_verein` (pending rows get the upgrade time), `account_created_by_hopps` on `member` (backfilled from memberships and association appointments)
- [x] T201 Inviting sets `invited_at` and the account flag; `createOwner` sets the flag for new founders
- [x] T202 Removing a person's last membership (not an association manager) deletes their account after commit when hopps created it; association managers keep theirs
- [x] T203 `hopps.retention.invitations` (`30d`) in `RetentionConfig`, `InvitationRetention` in `member`: pending invitations older than the period are deleted with `PersistMemberDelegate.removeExpiredInvitation`, the person with them if they have no other membership or appointment, and the account if hopps created it and it was never used
- [x] T204 `IdentityProvisioningService.deleteIfUnused` tells a used account from a failure, so a failed deletion is retried
- [ ] T205 Tests: removal with and without the flag, several memberships, association manager; deletion at the cutoff, taken-up invitation, used account, other membership, failed deletion; inviting again
- [x] T206 Regenerate the API client

Frontend (`frontend/spa`):
- [x] T210 Own email read-only in the edit dialog (de, en, uk)

Deployment and documentation:
- [x] T220 [P] Compose, `.env.example`, Helm (chart version bump)
- [x] T221 [P] README row, `docs/wissensdatenbank/`, spec and plan

## 4. #976 Deleted organizations · `feat/976-delete-organizations`

Needs #975.

- [ ] T300 `hopps.retention.deleted-organizations` (`90d`) in `RetentionConfig`, task in `organization`, README row, deployment entries

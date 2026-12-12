# 0001 Admin access logs are deleted after 12 months

- Status: proposed
- Date: 2026-12-12

## Context
hopps keeps two logs of hopps admins acting in organizations: `impersonation_audit` (an admin signed in as a member)
and `support_access_audit` (an admin opened an organization from the admin app). Each row holds the admin's e-mail,
the target member's e-mail, the organization and the time. The migrations `V1.0.27` and `V1.0.55` decided to never
delete them, because "an audit log that quietly deletes itself is not an audit log".

The e-mail addresses are personal data of admins and members. Under the DSGVO they may only be kept as long as they
serve their purpose (Art. 5(1)(e)). #974 sets 12 months.

## Decision
- Rows of both logs older than a configurable period are deleted once a day. Recommended and set in `.env.example`
  and the Helm chart: 12 months (`HOPPS_RETENTION_ADMIN_ACCESS_LOG=365d`). Not set or empty: the logs are kept.
- Both logs share one period.
- The deletion is not silent: the period is documented in the operator README, and each run logs how many rows it
  deleted.

## Consequences
- The comments "never pruned" in `V1.0.27__impersonation_audit.sql` and `V1.0.55__support_access.sql` are outdated.
  They stay unchanged because Flyway checks the checksum of applied migrations; this ADR supersedes them.
- Questions about admin access more than 12 months back can no longer be answered from hopps. An operator who needs
  longer can raise the period.

## Alternatives considered
- **Keep forever:** the logs stay small, but personal data without a period conflicts with storage limitation.
- **Remove only the e-mail addresses after 12 months, keep the rows:** keeps counts, but without the person the rows
  answer no audit question.

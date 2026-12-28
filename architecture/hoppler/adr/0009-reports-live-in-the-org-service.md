# 0009 Reports live in the org service

- Status: accepted
- Date: 2026-12-28

## Context
Reports to the team (a bug, a feature request, a complaint) and their screenshots are stored by the chatbot service in
the database `hoppler`: the tables `report`, `report_attachment` and `report_status_change`, the endpoints
`/chat/reports`, `/chat/attachments`, `/chat/reports/mine` and `/admin/reports`, the retention job and the form that
works while Hoppler cannot answer. This was decided together with Hoppler ([0001](0001-hoppler-in-chatbot-service.md)).

Two things changed:
- Someone who hosts hopps themselves may not want to run the chatbot service, and still wants reports: a form, "My
  reports" for the people of the organization, and a place where the owner of the instance reads them. Today all of
  that stops with the chatbot.
- The operator interface (the admin app and its `/admin/*` endpoints) is going to leave this repository. It will be an
  ordinary client of a documented API that anyone can build a portal on, not a part of the open product.

A report does not need a language model. A forwarded **question** does: the team answers it with an entry of the FAQ
(`report.faq_entry_id` references `faq_entry`), and it belongs to the question log. Both exist only because Hoppler
could not answer.

## Decision
- **Reports of the types BUG, FEATURE and COMPLAINT, their screenshots, their history and their retention move to the
  org service**, in a slice of their own (`app/hopps/report`). Tables are created by Flyway migrations of the org
  service; the chatbot service drops its copies when the data is moved.
- **Forwarded questions (QUESTION) stay in the chatbot service**, with the FAQ and the question log. They are listed
  and answered next to the FAQ and are not part of the reports of org.
- **Access follows the permission model of org** ([CLAUDE.md](../../../.claude/CLAUDE.md), "Berechtigungen im
  Backend"): the person who sent a report reads their own (`/reports/mine`, `@Authenticated`). `/admin/reports` serves
  the operator of the platform across organizations (realm role `admin`) and stays the contract for a portal outside
  this repository. Because `/admin/*` is off in single-tenant mode, the owner of a self-hosted instance needs a
  permission-based way in (a new permission and a view in the SPA). **That is not built yet**; it is left for whoever
  runs such an instance and wants it.
- **The chatbot service stays the only public door of Hoppler and the website.** Hoppler drafts a report in the
  conversation. The confirmed draft and the anonymous reports of the website go to org through `/internal/*` with the
  shared secret `HOPPS_INTERNAL_API_TOKEN`, like the WhatsApp contacts. Honeypot and rate limits for anonymous callers
  stay in the chatbot service, so the public surface of org does not grow.
- **Logged-in people send a report to org directly** (the drawer "Dem hopps-Team melden" of the SPA), with their normal
  token. Without a chatbot it works the same.
- The language model check of the chatbot (`answersAvailable`) stays in the chatbot service. It is of use only while
  Hoppler is in the picture.

## Implementation
- org: slice `app/hopps/report`, migration `V1.0.60__report.sql`. Endpoints `POST /reports`, `GET /reports/mine[/{id}]`,
  `POST /reports/attachments`, `DELETE /reports/attachments/{id}` (logged-in people), `/admin/reports/*` (role `admin`)
  and `/internal/reports/*` (chatbot, shared secret). Retention: `ReportRetentionJob` (`hopps.report.retention.*`).
- Chatbot: `OrgReportGateway` hands bugs, feature requests and complaints to org. The tables `report_attachment` and the
  screenshot code are gone; because `hoppler` is not released, `V1.0.2` and `V1.0.9` were rewritten instead of adding a
  migration.
- Open: the table `report` of the chatbot still has the columns `type`, `topic` and `client_meta` and its admin API still
  has the filters of the shared model. A separate model for forwarded questions (`ForwardedQuestion`,
  `/admin/questions`) is the next step, before `hoppler` is merged.

## Consequences
- Reports exist without Hoppler; self-hosting without the chatbot keeps the form, "My reports" and the owner's view.
- One permission model and one set of retention rules for reports, in the service that already knows people and
  organizations. The chatbot no longer asks org who someone is for a report.
- The operator interface becomes a client of a documented API. Its contract is the OpenAPI of `/admin/reports`; changes
  to it are breaking changes for portals outside the repository.
- Hoppler and org talk to each other for one more thing. A report sent while org is down is lost for that attempt; the
  chatbot answers with an error and the person tries again. No queue is added.
- The list "My reports" in the app is built from two sources (reports from org, questions from the chatbot). While the
  chatbot is down it shows the reports only.
- Work: tables, endpoints, retention and tests move; the API client, the SPA, the widget and the admin app switch their
  client; the specification (`data-model.md`, `plan.md`, `tasks.md`) and the privacy text (retention periods per
  service) are updated. It is done before `hoppler` is merged into `main` (T094), because after that the data and the
  API are in use.

## Alternatives considered
- **Reports stay in the chatbot service.** Least work, but self-hosting without the chatbot has no reports, and the
  portal of the operator depends on a service that is optional.
- **Reports live in the private operator project.** The owner of a self-hosted instance would lose the form, "My
  reports" and the view, and the data of the organizations would leave the software their privacy text describes.
- **A public endpoint for reports on org.** Anonymous reports with an e-mail address and screenshots would reach the
  service with the accounting; the chatbot already has the rate limits and the honeypot, so it forwards instead.
- **Questions move too.** They would need the FAQ and the question log in org, or a copy of the answers; the coupling
  is the reason they stay.

# Hoppler data model

Database `hoppler` of the chatbot service (user `hoppler`; the name says what is in it, the WhatsApp parts of the service do not use it). Part of the [plan](plan.md).

> **Reports are kept by the org service** ([ADR 0009](../../architecture/hoppler/adr/0009-reports-live-in-the-org-service.md)):
> bugs, feature requests and complaints with their screenshots and status history are in the database of org
> (`V1.0.60__report.sql`, slice `app/hopps/report`). The table `report` below holds only **forwarded questions**
> (`type = QUESTION`); `REPORT_ATTACHMENT` does not exist in this database. A separate model for questions is planned.

```mermaid
erDiagram
    CONVERSATION ||--o{ CHAT_MESSAGE : contains
    CONVERSATION |o--o{ REPORT : "may lead to"
    REPORT ||--o{ REPORT_STATUS_CHANGE : history

    CONVERSATION {
        uuid id PK
        string channel "APP or WEBSITE"
        jsonb contact "website only, given by the person"
        string user_sub "null when anonymous"
        bigint org_id
        string org_name
        string lang
        timestamptz created_at
        timestamptz last_activity_at
    }
    CHAT_MESSAGE {
        bigint id PK
        uuid conversation_id FK
        string role "USER or ASSISTANT"
        text content
        string kind "FAQ EXPLAIN UNKNOWN, assistant only"
        string faq_id
        string article_ids "router selection, assistant only"
        int input_tokens
        int output_tokens
        timestamptz created_at
    }
    REPORT {
        uuid id PK
        string type "QUESTION FEATURE BUG COMPLAINT"
        string topic
        string title
        text description
        string status "NEW IN_PROGRESS DONE"
        string source "LOGIN or WEBSITE"
        string reporter_name
        string reporter_org_name
        bigint reporter_org_id
        string reporter_email
        string user_sub
        uuid conversation_id FK "set null on transcript deletion"
        jsonb client_meta
        text answer_text "QUESTION only, only for an answer that is not in the FAQ"
        string faq_entry_id "QUESTION only, the FAQ entry that answers it"
        string answered_by
        timestamptz answered_at
        timestamptz created_at
        timestamptz updated_at
        timestamptz done_at
    }
    REPORT_STATUS_CHANGE {
        bigint id PK
        uuid report_id FK
        string from_status
        string to_status
        string changed_by
        timestamptz changed_at
    }
    QUESTION_LOG {
        bigint id PK
        string channel
        string topic
        string kind "FAQ EXPLAIN UNKNOWN"
        string faq_id
        string summary "one neutral sentence, no personal data"
        boolean forwarded
        timestamptz created_at
    }
    TOKEN_USAGE_DAILY {
        date day PK
        string channel PK
        bigint input_tokens
        bigint output_tokens
        int requests
    }
```

- Enums are stored as strings.
- Topics (stable codes, labels only in the frontends): `RECEIPTS`, `TRANSACTIONS`, `BANK_ACCOUNTS`, `CATEGORIES`,
  `BOMMEL`, `MEMBERS`, `LOGIN`, `REPORTS`, `SETUP`, `OTHER`. The router, the report writer and the FAQ file use the same
  enum, so none of them can invent topics.
- Reports the team does not want are deleted with their screenshots and status history (in org).
- Retention (plan 2.6): conversations 30 days after the last message, `QUESTION_LOG` 365 days, answered questions 90
  days after the answer, open ones never. Reports of org: done reports 365 days after "erledigt" (`ReportRetentionJob`),
  screenshots no report took after 24 hours. `CHAT_MESSAGE.question_log_id` and `REPORT.conversation_id` lose their link
  when the conversation goes (`on delete set null`).
- `QUESTION_LOG` has no link to a conversation or person on purpose: it is the anonymous statistic for #941.

## Migrations

`backend/app.hopps.chatbot/src/main/resources/db/migration`:

| Version | Content | Issue |
|---|---|---|
| `V1.0.0__conversation_and_messages.sql` | `conversation`, `chat_message`, `token_usage_daily` | Foundation |
| `V1.0.1__question_log.sql` | `question_log`, indexes on `(topic, kind)` and `created_at` | #938 |
| `V1.0.2__reports.sql` | `report` (questions only in practice), `report_status_change`; indexes on `(type, topic)`, `status`, `created_at`; trigram index on `reporter_org_name` | #939 |
| `V1.0.3__report_screenshot_offer.sql` | allows the answer kind `REPORT_SCREENSHOT` in `chat_message` | #939 |
| `V1.0.4__widen_message_kind.sql` | `chat_message.kind` from 16 to 32 characters | #939 |
| `V1.0.5__report_suggestion.sql` | allows the answer kind `REPORT_SUGGESTION` in `chat_message` | #939 |
| `V1.0.6__faq.sql` | `faq_entry`, `faq_entry_change` (who changed what and when) | #940 |
| `V1.0.7__faq_phrase.sql` | `vector` extension if missing, table `faq_phrase` (one `vector(384)` per question and variant of an entry) | #940 |
| `V1.0.8__report_answers.sql` | `answer_text`, `faq_entry_id`, `answered_by`, `answered_at` on `report`; `question_log_id` on `chat_message` | #940 |
| `V1.0.9__retention.sql` | indexes on `report.done_at` and `answered_at` | #940 |

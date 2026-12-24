# Hoppler architecture

Hoppler is the AI assistant in the hopps app and on the website (hopps.app). It answers questions about hopps, takes
feature requests, bug reports, complaints and open questions, and hands them to the hopps team, who work with them in
the admin app. Goals, phases and open questions: [spec](../../specs/hoppler/spec.md). Decisions: [adr/](adr/).

Status: **planned**, nothing is built yet. Hoppler runs in the chatbot service from
[#949](https://github.com/hopps-app/hopps/pull/949) ([ADR 0001](adr/0001-hoppler-in-chatbot-service.md)) and uses
RegioAI ([ADR 0002](adr/0002-regioai-as-llm-provider.md)). It covers #938 to #941; the model gets
no tools.

## Containers

What runs separately, who calls whom, and which outside systems Hoppler needs.

```mermaid
flowchart LR
    subgraph clients["Clients"]
        spa["SPA<br/>React · hoppler-widget, channel app"]
        website["Website hopps.app<br/>hoppler-widget, channel website"]
        admin["Admin app<br/>React · page Meldungen"]
    end
    subgraph hopps["hopps"]
        chatbot["chatbot service<br/>Hoppler, WhatsApp"]
        org["org service<br/>Quarkus · Vereine, roles"]
        db[("Postgres<br/>conversations, reports")]
        files[("S3 or local volume<br/>screenshots")]
    end
    keycloak["Keycloak<br/>external · login, OIDC"]
    regioai["RegioAI<br/>external · LLM API"]
    smtp["SMTP<br/>external · answer e-mails"]

    spa -->|"/chat/* with bearer token"| chatbot
    website -->|"/chat/* anonymous"| chatbot
    admin -->|"/admin/* role admin"| chatbot
    chatbot -->|"validates tokens"| keycloak
    chatbot -->|"GET /organization/my · user token"| org
    chatbot -->|"POST /chat/completions"| regioai
    chatbot -->|"stores · JDBC"| db
    chatbot -->|"stores screenshots"| files
    chatbot -->|"sends answers"| smtp

    style clients stroke-dasharray:2 2
    style hopps stroke-dasharray:2 2
    class spa,website,admin,chatbot,org,db,files own
    class keycloak,regioai,smtp ext
    classDef own stroke-width:1.5px
    classDef ext stroke:#3b82f6,stroke-width:1.5px,stroke-dasharray:5 3
```

| Container | Today (in #949) | New for Hoppler |
| --- | --- | --- |
| chatbot service | WhatsApp webhook, debug chat, `ChatService`, free-text assistant, internal API to org; no database | `/chat/*` and `/admin/*`, Keycloak token validation, own database, storage, mailer, RegioAI instead of Azure OpenAI |
| org service | REST API, roles, `/internal/whatsapp/*` | Nothing new: Hoppler only reads the caller's Verein with the caller's token |
| SPA, website | No chat | One `hoppler-widget` (web component, Shadow DOM) for both hosts; loaded only when its URL is configured |
| Admin app | Admin of Vereine | Page "Meldungen": reports, open questions, answers, CSV export |

The WhatsApp receipt flow stays in the same service but separate from Hoppler. The service owns no business data of
the Vereine: it stores conversations, the anonymous question log and reports. The chat never reads report data.

## Components: answering questions (#938)

Which parts answer a chat message, and what each part may see.

```mermaid
flowchart LR
    subgraph chatbot["chatbot service · Hoppler chat"]
        resource["ChatResource<br/>/chat/conversations/.../messages"]
        chat["Chat steps<br/>limits, budget, runs one turn"]
        router["IntentRouter<br/>AI service · FAQ or explanation"]
        assembler["ContextAssembler<br/>selected articles, topic FAQ"]
        assistant["HopplerAssistant<br/>AI service · explains, streams"]
        knowledge[("Knowledge files<br/>faq.yaml, articles *.md")]
        log["QuestionLogService<br/>anonymous statistics"]
    end
    db[("Postgres<br/>chat memory, question log")]
    regioai["RegioAI<br/>external · LLM API"]

    resource -->|"passes message"| chat
    chat -->|"routes the question"| router
    router -->|"reads indexes only"| knowledge
    chat -->|"articleIds"| assembler
    assembler -->|"reads full text"| knowledge
    chat -->|"material + question"| assistant
    router -->|"structured output"| regioai
    assistant -->|"streams completion"| regioai
    assistant -->|"loads and stores history"| db
    chat -->|"logs topic and kind"| log
    log -->|"stores"| db

    style chatbot stroke-dasharray:2 2
    class resource,chat,router,assembler,assistant,knowledge,log,db own
    class regioai ext
    classDef own stroke-width:1.5px
    classDef ext stroke:#3b82f6,stroke-width:1.5px,stroke-dasharray:5 3
```

| Component | Responsibility |
| --- | --- |
| IntentRouter | One small structured call before every answer ([ADR 0006](adr/0006-intent-router-picks-faq-and-articles.md)). Sees the question, the last messages and two indexes (FAQ questions, article titles and summaries), never answers or article text. Returns `FAQ` or `EXPLAIN`, a FAQ id, up to 3 article ids, a topic and a neutral one-line summary. |
| Chat steps | For `FAQ` with an answer in the person's language: sends the stored text verbatim, no second model call ([ADR 0003](adr/0003-faq-answers-verbatim.md)). Otherwise hands the selected material to the assistant. Enforces message limits and the daily token budget per channel. |
| ContextAssembler | Full text of the selected articles, the articles of the previous answer (at most 5), and the FAQ of the topic. Falls back to all articles when the router selects none. |
| HopplerAssistant | Explains only from that material, streams via SSE, and ends with `[[unknown]]` when the material does not cover the question; the widget then offers to forward it to the team (#940). |
| Knowledge files | `faq.yaml` and small articles, written as user help from `docs/wissensdatenbank/` without internal information. Loaded and checked at startup. |
| Chat memory | Postgres instead of the in-memory window from #949 ([ADR 0004](adr/0004-conversation-memory.md)). |

## Components: reports and team view (#939 to #941)

How a report gets from the chat to the team and how the team answers.

```mermaid
flowchart LR
    subgraph chatbot["chatbot service · Hoppler reports"]
        chatsvc["Hoppler chat service<br/>report mode, marker report"]
        public["PublicReportResource<br/>/chat/attachments, fallback form"]
        adminapi["AdminReportResource<br/>/admin/* · role admin"]
        writer["ReportWriter<br/>AI service · writes the report"]
        reports["ReportService<br/>store, list, status, delete, export"]
        answers["AnswerService<br/>answers to open questions"]
        attachments["AttachmentService<br/>screenshots"]
    end
    regioai["RegioAI<br/>external · LLM API"]
    org["org service<br/>Verein of the caller"]
    db[("Postgres<br/>reports, status history")]
    files[("S3 or local volume<br/>screenshots")]
    smtp["SMTP<br/>external · e-mail"]

    chatsvc -->|"transcript"| writer
    writer -->|"structured output"| regioai
    chatsvc -->|"stores the report"| reports
    public -->|"uploads"| attachments
    adminapi -->|"lists, keeps or deletes"| reports
    adminapi -->|"answers a question"| answers
    reports -->|"GET /organization/my"| org
    reports -->|"stores"| db
    answers -->|"sends answer"| smtp
    attachments -->|"stores"| files

    style chatbot stroke-dasharray:2 2
    class chatsvc,public,adminapi,writer,reports,answers,attachments,org,db,files own
    class regioai,smtp ext
    classDef own stroke-width:1.5px
    classDef ext stroke:#3b82f6,stroke-width:1.5px,stroke-dasharray:5 3
```

In report mode the model writes a draft of the report; the person checks it, can change it and confirms it, and only
then does the service store it. The
team keeps or deletes reports in the admin app. If the LLM is down, the widget offers a plain fallback form. Logged-in
reports take name, e-mail and Verein from the token and from org; anonymous reports from the website carry an
optional contact given in the widget.

## Message flow

What happens to one chat message.

```mermaid
flowchart TD
    msg(["Message from the widget"]) --> limits{"Within limits<br/>and token budget?"}
    limits -- no --> form(["503: widget shows the plain report form"])
    limits -- yes --> mode{"Mode"}
    mode -- "report: bug, feature, complaint" --> ask["Assistant asks follow-up questions"]
    ask --> write["ReportWriter writes a draft, chat shows it"]
    write --> confirm(["Person confirms: stored and sent to the team"])
    mode -- "question" --> router["IntentRouter picks FAQ or articles"]
    router --> kind{"FAQ with answer<br/>in this language?"}
    kind -- yes --> faq(["Stored FAQ text verbatim"])
    kind -- no --> assemble["ContextAssembler collects material"]
    assemble --> explain["Assistant explains from the material"]
    explain --> unknown{"Material covers it?"}
    unknown -- yes --> answer(["Streamed explanation"])
    unknown -- no --> forward(["Says so, offers to forward to the team"])

    class limits,mode,ask,router,kind,assemble,explain,unknown own
    classDef own stroke-width:1.5px
```

## Sequence: question answered from the FAQ

```mermaid
sequenceDiagram
    autonumber
    actor person as Person
    participant widget as hoppler-widget
    participant chatbot as chatbot service
    participant regioai as RegioAI
    participant db as Postgres

    person->>widget: Was sind Kategoriegruppen?
    widget->>chatbot: POST /chat/conversations/{id}/messages
    chatbot->>regioai: IntentRouter: question, FAQ index, article index
    regioai-->>chatbot: FAQ, faqId kategoriegruppen, topic CATEGORIES
    chatbot->>db: Store messages, question log entry
    chatbot-->>widget: Stored FAQ answer
    widget-->>person: Answer
```

The model only chooses the FAQ id; the answer text goes from `faq.yaml` to the person without passing through the model
again. If the material does not cover the question, `done` carries kind `UNKNOWN` and the widget offers to forward
the question to the team (#940).

## Sequence: submitting a report

```mermaid
sequenceDiagram
    autonumber
    actor person as Person
    participant widget as hoppler-widget
    participant chatbot as chatbot service
    participant regioai as RegioAI
    participant org as org service
    participant db as Postgres

    alt Person starts the report
        person->>widget: Bug melden
    else Hoppler offers it
        person->>widget: Message that looks like a bug
        widget->>chatbot: POST .../messages, mode ASK
        chatbot-->>widget: done, kind SUGGEST_REPORT, type BUG
        widget-->>person: Soll das als Bug gemeldet werden?
        person->>widget: Ja, melden
    end
    widget->>chatbot: POST .../messages, mode BUG
    loop at most 3 follow-up questions
        chatbot->>regioai: Assistant
        regioai-->>chatbot: Question, optional choices
        chatbot-->>widget: SSE chunks, done with choices
        person->>widget: Taps a choice or types an answer
        widget->>chatbot: POST .../messages, answer
    end
    opt Screenshot, at any point
        person->>widget: Drops, pastes or picks an image
        widget->>chatbot: POST /chat/attachments
    end
    chatbot->>regioai: Assistant
    regioai-->>chatbot: Enough information, marker report
    chatbot->>regioai: ReportWriter, structured output
    regioai-->>chatbot: Type, topic, title, description
    chatbot-->>widget: done, kind REPORT_DRAFT, with the written content
    widget-->>person: Draft card
    loop until the person is happy
        person->>widget: Ändern, says what should differ
        widget->>chatbot: POST .../messages, correction
        chatbot->>regioai: ReportWriter with the correction
        chatbot-->>widget: done, kind REPORT_DRAFT, new draft
    end
    person->>widget: Senden
    widget->>chatbot: POST /chat/reports with the draft
    chatbot->>org: GET /organization/my with the same token
    org-->>chatbot: Verein id and name
    chatbot->>db: Insert report, bind screenshot
    chatbot-->>widget: 201 ReportSubmitted
    widget-->>person: An das hopps-Team weitergegeben
```

If "Senden" fails, the widget keeps the draft and offers to try again. Nothing is stored before "Senden".

From the website the org call is skipped and the contact the person gave is used. Open questions (#940) are forwarded
with one click and written the same way with type `QUESTION`; the team answers in the admin app and the chatbot service sends the answer by
e-mail.

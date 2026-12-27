# Report flows (#939)

How a person reports something to the hopps team in the Hoppler chat. The bug report is drawn in full; feature
request and complaint share its skeleton and only differ in the questions. Widget texts are the German copy.

Principles:

- The chat leads. Hoppler asks one short question at a time and offers choices wherever the answers are a known set.
  Free text is always still possible.
- No question twice. Anything known from the page, the login or an earlier answer is proposed, not asked.
- The person sees what is sent and confirms it. Nothing reaches the team before that.
- Every step can be left with "Abbrechen" and nothing is stored until "Senden".

## Bug report: conversation

```mermaid
flowchart TD
    start(["Start: tile Bug"]) --> what["Hoppler: Was ist passiert?<br/>free text"]
    offer(["Bug-like message in a normal chat"]) --> ask{"Hoppler offers:<br/>Soll das als Bug gemeldet werden?"}
    ask -- "Ja, melden" --> what
    ask -- "Nein, nur eine Frage" --> normal(["Normal answer"])
    what --> area{"Area clear from the text<br/>and the current page?"}
    area -- "yes, kept for the draft" --> freq
    area -- "no" --> pick["Choices: the 3 likeliest areas<br/>and Etwas anderes"]
    pick --> freq
    freq["Wie oft passiert das?<br/>Immer, Manchmal, Einmal"] --> err{"Gab es eine Fehlermeldung?"}
    err -- "Ja" --> errtext["Text eintippen<br/>or add it in the screenshot"]
    err -- "Nein" --> shot
    errtext --> shot
    shot{"Ein Screenshot hilft.<br/>Screenshot hinzufügen, Ohne Screenshot"}
    shot -- "hinzufügen" --> drop["Text field turns into a drop zone:<br/>drop, paste or pick the image"]
    drop --> preview["Preview of the image<br/>Ersetzen, Entfernen"]
    preview --> who
    shot -- "ohne" --> who
    who{"Logged in?"}
    who -- "yes" --> draft
    who -- "no, website" --> contact["Optional once: Name, Verein, E-Mail<br/>or Überspringen"]
    contact --> draft
    draft["Draft card: Typ, Thema, Titel,<br/>Beschreibung, Screenshot"] --> ok{"Passt das?"}
    ok -- "Ändern" --> edit["Choices: Titel, Beschreibung, Thema, Screenshot<br/>or say what should be different"]
    edit --> draft
    ok -- "Senden" --> send{"Stored?"}
    send -- "yes" --> done(["An das hopps-Team weitergegeben<br/>Weitere Meldung, Zurück zu den Fragen"])
    send -- "no" --> retry["Senden fehlgeschlagen.<br/>Erneut versuchen, draft is kept"]
    retry --> ok
```

Rules:

- Hoppler asks at most three follow-up questions after the first description. If the description already answers one, it
  is skipped. The questions above are the candidates; the assistant picks what is still missing.
- Choices render as the same cards as the starters, so a tap is one action. A typed answer always works instead.
- The area is not a fixed step. Hoppler infers it from the description and the page the widget is on, and it shows up
  as the Thema field of the draft, where "Ändern" corrects it. Only when neither tells, Hoppler asks with at most four
  choices: its three likeliest areas and "Etwas anderes" (free text). The topic stays one of the fixed enum values of
  the data model; the choices are a ranked subset, never the whole list.
- On the website there is no page context, so the area is inferred from the text alone and asked more often. The
  contact step appears once.
- The draft is written by the `ReportWriter` from the whole conversation. "Ändern" regenerates it from the correction,
  the person never edits JSON or form fields.
- If the LLM is unavailable, the widget shows the plain report form instead of the conversation.

## Same skeleton for every kind

All kinds run the same steps: start (tile or Hoppler's offer), first description, at most three follow-up questions,
optional screenshot, contact step on the website, draft card, correction loop, "Senden". Only the follow-up questions
and the draft emphasis differ (see `plan.md` 5.0). The screenshot is optional in all three.

## Feature request: questions

```mermaid
flowchart TD
    start(["Tile Wunsch or offer"]) --> what["Was soll hopps können?<br/>free text"]
    what --> goal{"Goal clear?"}
    goal -- "no" --> goalq["Was soll damit erreicht werden?<br/>free text"]
    goal -- "yes" --> who
    goalq --> who
    who["Wer braucht das?<br/>Nur ich, Mein Verein, Viele Vereine"] --> work["Gibt es heute eine Umgehung?<br/>Ja, Nein"]
    work -- "Ja" --> how["Wie sieht sie aus?<br/>free text"]
    work -- "Nein" --> next(["Screenshot, contact, draft"])
    how --> next
```

- At most three questions: the goal (only if the first text leaves it open), who needs it, and the workaround.
- The draft reads as a short story: who wants what, and why. The title names the wish, not the solution.
- A screenshot here is usually a mockup or a marked-up page.

## Complaint: questions

```mermaid
flowchart TD
    start(["Tile Beschwerde"]) --> what["Was ist schiefgelaufen?<br/>free text"]
    what --> acks["Hoppler acknowledges in one neutral sentence"]
    acks --> effect["Was hat das bewirkt?<br/>Zeit verloren, Falsche Daten, Nur ärgerlich"]
    effect --> wish["Was wäre eine gute Lösung?<br/>Rückmeldung vom Team, Korrektur, Nur zur Info"]
    wish --> next(["Screenshot, contact, draft"])
```

- At most two questions plus the first description. The acknowledgement is one sentence without apology phrases or
  promises: Hoppler is not the team and cannot say what will happen.
- The draft keeps the facts apart from the feelings: what happened, what it caused, what the person wishes. Wording stays
  neutral so the team can read it quickly.
- The wish "Rückmeldung vom Team" matters for follow-up. Logged in, the e-mail is known. On the website the contact step
  becomes more important, and the draft card says whether a reply is possible without contact data.

## Composer states

The composer is the one input of the widget: the text field with its send button. It has three shapes.

```mermaid
stateDiagram-v2
    direction LR
    [*] --> Text
    Text: Text field
    Drop: Drop zone
    Preview: Image preview

    Text --> Drop: file dragged over the widget,<br/>or screenshot step
    Drop --> Text: Abbrechen
    Drop --> Preview: file dropped or picked
    Text --> Preview: image pasted
    Preview --> Drop: Ersetzen
    Preview --> Text: Entfernen or Weiter
```

Two things sit on top of these shapes and are not states of their own:

- **Choices.** When Hoppler offers choices, they are listed inside its answer and the text field folds away. A tap
  sends the option; "Etwas anderes …" brings the text field back.
- **Busy.** While a message is sent or an answer streams, the composer cannot send. Typing still works. This applies in
  every shape.

Rules:

- Pasting an image into the text field attaches it directly (Preview). Dragging a file over the widget at any time turns
  the field into the drop zone, so the person does not have to wait for the screenshot step.
- The drop zone says what is accepted ("Screenshot hier ablegen, einfügen oder auswählen") and shows an error for the
  wrong type or size. Only image formats are accepted (PNG, JPEG, WebP, checked by content, not by file name).
- Up to three screenshots per report (limits in `plan.md` 5.1). Each preview shows the image, "Ersetzen" and "Entfernen".
- The screenshot may show data of a Verein. The drop zone says so once ("Bitte darauf achten, dass keine sensiblen Daten
  zu sehen sind.").
- Keyboard: the drop zone is a button that opens the file picker; Escape returns to the text field.

## Decisions

- **Draft, then send.** The person confirms a draft before anything is stored, as the issue asks. Architecture, plan
  and spec follow this: the report is written as a draft, "Senden" stores it.
- **Hoppler may offer a report by itself.** After a message that looks like a bug, Hoppler asks "Soll das als Bug
  gemeldet werden?" with the choices "Ja, melden" and "Nein, nur eine Frage". "Nein" continues as a normal question and
  Hoppler does not offer again for the same topic in this conversation.
- **Attachments.** Image formats only. Uploads that never get attached to a report (draft discarded) are deleted
  after 24 hours by `UnboundAttachmentCleanup`. Screenshots of a report stay with it; deleting done reports and their
  screenshots comes with the admin view (#941).

## Open points

- **Reply to a complaint.** "Rückmeldung vom Team" is a wish, not a promise. Whether the team replies, and by which way,
  is a team process question. The data model has no field for "reply wanted"; the wish is part of the description.
- **Choice texts.** The wording of the choices above is a first draft and should be read by someone from the team.

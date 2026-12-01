# Design: Verbandsebene

Stand: 27.11.2026 · Status: Entwurf · Baut auf: Rollen-PRD (`docs/prd/rollen-und-rechte.md`), #963, #966

## Warum

Ein großer Landesverband mit vielen Kreisgruppen will, dass jede Kreisgruppe ein eigener Verein in hopps ist, mit eigener Buchhaltung, eigenen Mitgliedern und eigenem Jahresabschluss. Ein einziger großer Verein mit Kreisgruppen als Bommel würde zu unübersichtlich.

Gleichzeitig sollen zwei Personen im Landesverband alle Kreisgruppen verwalten:

- Kreisgruppen anlegen und dort die Admins einladen.
- Einen Kategorienplan vorgeben, den die Kreisgruppen erweitern, aber nicht verkleinern können.
- Bei Bedarf in jeder Kreisgruppe einspringen, mit vollem Zugriff.

Heute geht das nicht: Ein Login gehört zu genau einem Verein (`OrganizationContext` nimmt den ersten, `UserOrganizationService` wirft bei mehr als einem einen Fehler). Kategorievorlagen gibt es nur plattformweit, und eine Kopie ist nach dem Anlegen unabhängig.

## Ziele

- Ein **Verband** fasst mehrere Vereine zusammen. Verbände können ineinander liegen (z. B. Bundesverband → Landesverband → Kreisgruppen).
- **Verbandsmanager:innen** verwalten mit einem normalen Login alle Vereine und Unterverbände unter ihrem Verband.
- Wer Zugang zu mehreren Vereinen hat, kann zwischen ihnen wechseln.
- Ein Verband gibt Kategoriengruppen mit Ober- und Unterkategorien vor. Vereine darunter können vorgegebene Einträge ausblenden, aber nicht löschen, und je nach Regel eigene Unterkategorien (oder auch Oberkategorien) ergänzen. So bleibt der Auswertungsplan auf Ebene der Oberkategorien überall gleich.
- Dasselbe geht im Einzelverein: Die Besitzer:in gibt vor, Admins ergänzen und blenden aus.
- Wer eingeladen wird und schon ein Konto hat (eigener Verein, SSO), behält dieses Konto. Die einladende Person erfährt nicht, ob es schon ein Konto gab.

## Nicht-Ziele (dieses Projekt)

- Auswertungen über alle Vereine eines Verbands (Summen, Vergleiche). Kommt später auf dieser Grundlage.
- Rollen pro Bommel, Vier-Augen-Prinzip und Festschreibung. Das sind eigene Projekte (siehe Reihenfolge). Die Verbandsvorgaben sind hier so gebaut, dass diese Regeln später als weitere Vorgaben dazukommen.
- Eigene Rollen innerhalb des Verbands (z. B. nur lesende Verbandsmitglieder). Es gibt vorerst nur Verbandsmanager:innen.
- Vereinswechsel in der Mobile-App (siehe Mobile).
- Verbände im Einzel-Modus (`tenancy.mode=SINGLE`). Dort sind alle Verbandsfunktionen aus (siehe Einzel-Modus).

## Anti-Ziele

- Kein Verein darf Daten eines anderen Vereins sehen, nur weil beide im selben Verband sind. Zugriff über Vereinsgrenzen haben nur Verbandsmanager:innen.
- Verbandszugriff darf nicht unsichtbar sein. Die Leute im Verein sehen, wer vom Verband Zugriff hat, und das Audit-Log zeigt, wer etwas geändert hat.
- Der hopps-Plattform-Admin (Keycloak-Rolle `admin`) ist nicht der Verbandsmanager. Der Plattform-Admin ist das hopps-Team, Verbandsmanager:innen sind Kund:innen.

## Begriffe

| Begriff | Bedeutung |
|---|---|
| Verein | Wie heute `Organization`: eigene Buchhaltung, eigene Mitglieder, eigener Bommel-Baum. |
| Verband | Neu. Fasst Vereine und Unterverbände zusammen, hat selbst keine Buchhaltung. |
| Verbandsmanager:in | Neu. Person mit vollem Zugriff auf ihren Verband, alle Unterverbände und alle Vereine darunter. |
| Besitzer:in, Admin, Kassier:in, Leser:in, Revisor:in | Rollen im Verein wie im Rollen-PRD bzw. #963. „Vorstand“ heißt in der Oberfläche **Admin** (technisch schon `ADMIN`). |

## Entscheidungen

Getroffen im Brainstorming:

- **Jede Kreisgruppe ist ein eigener Verein.** Ortsgruppen bleiben Bommel innerhalb ihrer Kreisgruppe.
- **Eigene Verbandsebene** (Ansatz A, siehe unten), **mehrstufig**: Ein Verband kann in einem anderen Verband liegen.
- **Voller Zugriff:** Verbandsmanager:innen haben in jedem Verein unter ihrem Verband die Rechte der Besitzer:in, einschließlich Buchhaltung.
- In Vereinen eines Verbands gibt es keine eigene Besitzer:in. Die Leute vor Ort sind Admins. Die Besitzer-Rolle liegt beim Verband.
- **Vorgegebene Kategorien lassen sich ausblenden und erweitern, aber nicht löschen.** Wer vorgibt, legt pro Gruppe fest, ob Vereine nichts, nur Unterkategorien oder auch Oberkategorien ergänzen dürfen. Vorgeben darf die Besitzer:in, im Verbandsverein der Verband.
- **Im Einzel-Modus gibt es keine Verbandsfunktionen.**
- **Bestehende Konten werden bei Einladungen wiederverwendet**, mit einem Hinweis per E-Mail an die eingeladene Person. Die einladende Person bekommt keine Information darüber, ob schon ein Konto existierte.
- **Der Unterschied Admin und Besitzer:in:** Die Besitzer:in setzt die Regeln (Kategorienvorgaben, später Vier-Augen und Festschreibung, Vereinsdaten, Besitzer ernennen). Der Admin organisiert Leute und Struktur in seinem Bereich und hat alle Rechte der Kassier:in (Admin ⊇ Kassier:in, wie in #963).

## Ansätze

| | A) Eigene Verbandsebene (gewählt) | B) Nur Mehrfach-Mitgliedschaft |
|---|---|---|
| Idee | Neues Objekt Verband über den Vereinen. Rechte und Vorgaben gelten für alles darunter. | Die Verbandsleute werden in jedem Verein einzeln als Besitzerinnen eingetragen und wechseln zwischen Vereinen. |
| Vorgaben | Einmal im Verband pflegen, alle Vereine übernehmen sie. | In jedem Verein einzeln pflegen, Abweichungen schleichen sich ein. |
| Neue Managerin | Einmal im Verband eintragen. | In jedem Verein einzeln eintragen. |
| Aufwand | Höher: neue Ebene, Vorgaben-Abgleich. | Gering: nur Vereinswechsel. |

Gewählt: A. Den Vereinswechsel braucht A ebenfalls; er wird zuerst gebaut (Teil 1).

## Design

### Teil 1: Vereinswechsel

Voraussetzung für alles andere und auch ohne Verband nützlich (eine Person ist Kassier:in in zwei Vereinen).

- Eine Person kann in mehreren Vereinen Mitglied sein. Die Datenbank kann das schon (`member_verein` ist eine Verbindungstabelle), der Code nicht.
- Jede vereinsbezogene Anfrage nennt den Verein, in dem sie gilt. Der Server prüft, ob die Person Zugang hat (eigene Mitgliedschaft oder Verbandsmanager:in darüber), sonst 403.
- Nennt eine Anfrage keinen Verein (z. B. ältere App-Versionen), gilt der zuletzt gewählte Verein. Den merkt sich der Server pro Person. Gibt es nur einen, ist es dieser.
- Alle Stellen, die heute „den ersten Verein“ nehmen, gehen über einen gemeinsamen Weg: `OrganizationContext`, `SecurityUtils`, `UserOrganizationService`, `MemberPermissionCheckers`. Die Repositories filtern heute schon über `OrganizationContext`, sie ändern sich nicht.
- `createOrganizationForCurrentUser` lehnt heute ab, wenn die Person schon einen Verein hat (409). Diese Sperre fällt weg.
- Oberfläche: Wer mehr als einen Verein hat, sieht oben einen Vereinswähler. Wer Verbandsmanager:in ist, sieht dort zusätzlich die Verbände.

```
[ KG Nord ▾ ]
  Verband Landesverband Beispiel        ▸ Verbandsübersicht
  ─────────────
  KG Nord              ✓
  KG Süd
  Sportverein Beispielstadt        (eigene Mitgliedschaft)
```

### Teil 1b: Einladen mit bestehendem Konto

Gilt für jede Einladung: in einen Verein (jede Rolle) und als Verbandsmanager:in.

**Heute:** `OrganizationMemberService.addMember` lehnt eine E-Mail-Adresse ab, die schon zu einer Person in hopps gehört (Fehler „E-Mail schon vergeben“). Damit erfährt die einladende Person, dass es ein Konto gibt. Ein Konto, das nur beim Identity Provider existiert (z. B. SSO über Authentik), wird schon heute verknüpft statt neu angelegt.

**Neu:**

| Fall | Was passiert | E-Mail an die eingeladene Person |
|---|---|---|
| Kein Konto | wie heute: Konto ohne Passwort anlegen, Einladung über den Identity Provider | „Einladung zu hopps“, Passwort festlegen |
| Konto beim Identity Provider, noch nicht in hopps | wie heute: Konto verknüpfen | „Einladung zu hopps“ |
| Schon in hopps (anderer Verein oder Verband) | Konto wiederverwenden, Mitgliedschaft bzw. Verbandszugang sofort anlegen | Hinweis von hopps: „Mit dem bestehenden hopps-Konto besteht jetzt Zugriff auf *Verein/Verband* als *Rolle*, eingeladen von *Name*“, mit Link zum Login |
| Schon Mitglied in genau diesem Verein | Fehler „ist schon Mitglied“ | keine |

Der Hinweis wird von hopps selbst verschickt (Quarkus Mailer wie `RegistrationNotifier`), nicht vom Identity Provider. Eine Bestätigung durch die eingeladene Person ist nicht nötig. Wer ungewollt Zugriff bekommen hat, kann den Verein im Profil selbst verlassen (außer als letzte Besitzer:in). *(Verlassen: Entscheidung im Design.)*

**Keine Auskunft an die einladende Person.** Die Antwort ist in allen Fällen außer „schon Mitglied in diesem Verein“ gleich: gleicher Statuscode, gleicher Inhalt, gleicher Status in der Mitgliederliste. Dafür:

- **Status pro Mitgliedschaft statt pro Person.** Heute steht `MemberStatus` (`INVITED`, `ACTIVE` …) an der Person und springt beim ersten Login auf `ACTIVE`. Eine Person mit bestehendem Konto wäre in der neuen Mitgliederliste sofort „aktiv“, und das verrät das Konto. Künftig hat jede Mitgliedschaft (und jeder Verbandszugang) einen eigenen Status. Er wird erst `ACTIVE`, wenn die Person in genau diesem Verein bzw. Verband zum ersten Mal arbeitet. `INVITATION_FAILED` bedeutet in beiden Fällen: Die E-Mail ging nicht raus.
- **Name.** Solange die Mitgliedschaft eingeladen ist, zeigt die Mitgliederliste den Namen, den die einladende Person eingegeben hat, danach den Namen aus dem Konto. *(Entscheidung im Design.)*
- **E-Mail korrigieren.** Heute ändert die Korrektur die Adresse an der Person, und bei angemeldeten Personen gibt es eine 409. Beides verrät das Konto, und bei einem geteilten Konto würde es die Adresse für alle Vereine ändern. Künftig heißt Korrigieren einer offenen Einladung: Einladung an die alte Adresse zurückziehen, neue Adresse einladen. Ein Konto wird nur gelöscht, wenn es für diese Einladung angelegt und nie benutzt wurde (wie heute `deleteUnusedUser`).
- **Antwortzeit.** Beide Wege sollen sich in der Antwortzeit nicht messbar unterscheiden. Wie, bleibt dem Builder überlassen (z. B. E-Mail und Aufrufe beim Identity Provider erst nach der Antwort).
- **Entfernen.** Heute wird eine Person ohne Verein ganz gelöscht. Künftig nur, wenn sie weder einen Verein noch einen Verbandszugang hat. Das Konto beim Identity Provider bleibt wie heute bestehen.

### Teil 2: Verbände und Verbandsmanager:innen

**Aufbau**

- Ein Verband hat Name, Kurzname (Slug), optional einen übergeordneten Verband, Anlage- und Löschdatum.
- Ein Verein gehört zu höchstens einem Verband. Vereine ohne Verband funktionieren wie heute.
- Verbandsmanager:innen sind Personen (`Member`), die einem Verband zugeordnet sind. Sie brauchen keine Mitgliedschaft in einem Verein.
- Ernennen geht per E-Mail wie die Einladung in einen Verein (Teil 1b): Gibt es noch kein Konto, legt hopps eines an; gibt es eines, wird es wiederverwendet.
- Wer nach dem Login keinen Verein, aber einen Verband hat, landet in der Verbandsübersicht statt bei `403 NO_ORGANIZATION_ACCESS`.

**Wer darf was**

| Wer | Darf |
|---|---|
| Plattform-Admin (hopps-Team) | Verbände anlegen, verschachteln, löschen; erste Verbandsmanager:innen ernennen; bestehende Vereine an einen Verband hängen oder lösen. |
| Verbandsmanager:in | Im eigenen Verband und allen Verbänden darunter: Verbandsdaten pflegen, weitere Verbandsmanager:innen ernennen und entfernen, Vereine anlegen, Unterverbände anlegen, Vorgaben pflegen. In jedem Verein darunter: alle Rechte der Besitzer:in. |
| Verbandsmanager:in eines Unterverbands | Dasselbe, aber nur von ihrem Verband abwärts. Vorgaben der Verbände darüber kann sie nicht ändern. |

- Die Rechte im Verein ergeben sich so: Rechte der eigenen Rolle im Verein (falls Mitglied), plus alle Besitzer-Rechte, wenn die Person Verbandsmanager:in in irgendeinem Verband über dem Verein ist. Das gehört in `AccessService.permissions`.
- **Keine eigene Besitzer:in in Verbandsvereinen.** In einem Verein mit Verband ist die Rolle Besitzer:in nicht vergebbar. Die Prüfung „mindestens eine Besitzer:in“ gilt dort nicht; stattdessen muss der Verband mindestens eine Verbandsmanager:in haben. *(Entscheidung im Design.)*
- Die letzte Verbandsmanager:in kann sich nicht selbst entfernen. Das kann nur der Plattform-Admin.
- Wird jemand als Verbandsmanager:in entfernt, verliert die Person den Zugriff auf alle Vereine darunter sofort, sofern sie dort nicht selbst Mitglied ist.

**Verein anlegen durch den Verband**

1. Verbandsmanager:in legt in der Verbandsübersicht einen Verein an (Name, Kurzname, Stammdaten wie beim heutigen Anlegen).
2. Der Verein bekommt seinen Wurzel-Bommel wie heute und hängt am Verband.
3. Alle Vorgaben des Verbands und der Verbände darüber werden sofort übernommen (Kategoriengruppen).
4. Die Verbandsmanager:in lädt die ersten Admins ein (bestehender Einladungsweg).

Die anlegende Person wird nicht Mitglied des Vereins. Sie hat ihren Zugriff über den Verband.

**Bestehenden Verein an einen Verband hängen**

Nur durch den Plattform-Admin, und nur wenn die Besitzer:in des Vereins zugestimmt hat. Die Zustimmung holt das hopps-Team außerhalb der Software ein (für den ersten Verbandskunden gibt es noch keine bestehenden Vereine; eine Zustimmung in der App lohnt sich erst, wenn das häufiger vorkommt). Beim Anhängen:

- Bisherige Besitzer:innen werden Admins.
- Verbandsvorgaben werden als neue Gruppen übernommen. Gibt es schon eine gleichnamige Gruppe, bleibt sie als eigene Gruppe des Vereins bestehen und bekommt den Zusatz „(alt)“. Ein Zusammenführen gibt es in diesem Projekt nicht. *(Entscheidung im Design.)*

**Verein vom Verband lösen**

Nur durch den Plattform-Admin. Vorher muss feststehen, wer im Verein Besitzer:in wird; diese Person muss schon Mitglied sein. Verbandsgruppen bleiben als eigene Gruppen des Vereins erhalten, alle Werte werden zu eigenen Werten.

### Teil 3: Kategorien vorgeben

Ziel: Ein Verband (oder im Einzelverein die Besitzer:in) gibt einen Kategorienplan vor, den Vereine **erweitern, aber nicht verkleinern** können. Auf Ebene der Oberkategorien sehen dann alle Auswertungen gleich aus, und jeder Verein kann trotzdem eigene Unterkategorien führen.

**Was es heute schon gibt (main):** Werte einer Kategoriengruppe haben zwei Ebenen (Ober- und Unterkategorie, `CategoryGroupValue.parent`). Ein Wert kann buchbar sein oder nur sammeln (`bookable`), und er kann ausgeblendet werden (`hidden`): Er taucht dann bei neuen Buchungen nicht mehr auf, bestehende Buchungen behalten ihn. Der Gruppenbericht summiert Unterkategorien zur Oberkategorie auf. Buchungen speichern den Wert als Text.

**Änderung gegenüber #963:** Dort pflegt nur die Besitzer:in Kategorien (`MANAGE_CATEGORIES` nur bei `OWNER`). Hier bekommen auch Admins `MANAGE_CATEGORIES`, eingeschränkt durch die Vorgaben unten. Bestehende Vereine sind kaum betroffen, weil #963 noch nicht veröffentlicht ist.

**Vorgegebene und eigene Einträge**

Jeder Wert einer Gruppe ist entweder *vorgegeben* (vom Verband oder von der Besitzer:in) oder *eigen* (vom Verein angelegt).

| Aktion | Vorgegebener Wert | Eigener Wert |
|---|---|---|
| Ausblenden und wieder einblenden | ja (Admin, Besitzer:in) | ja |
| Löschen | nein | ja, wie heute |
| Verschieben (andere Oberkategorie) | nein | ja, im Rahmen der Erweiterungsregel |
| Buchbar ein/aus | nein | ja |
| Unterkategorie darunter anlegen | ja, wenn die Erweiterungsregel es erlaubt | ja |

Ausblenden ist pro Verein: Blendet eine Kreisgruppe einen vorgegebenen Wert aus, betrifft das nur sie. Blendet sie eine vorgegebene Oberkategorie aus, sind deren Unterkategorien mit ausgeblendet (wie heute).

**Erweiterungsregel pro Gruppe**

Wer die Gruppe vorgibt, legt fest, was Vereine ergänzen dürfen:

| Regel | Vereine dürfen |
|---|---|
| Nichts ergänzen | nur ausblenden |
| Nur Unterkategorien | eigene Unterkategorien unter vorgegebenen Oberkategorien anlegen, aber keine neuen Oberkategorien |
| Frei ergänzen | auch eigene Oberkategorien anlegen |

„Nur Unterkategorien“ ist die Regel für den einheitlichen Auswertungsplan. Eine vorgegebene Oberkategorie, unter der ein Verein Unterkategorien anlegt, behält ihre Einstellung „buchbar“ aus der Vorgabe.

**Gruppe selbst**

Name, Pflichtfeld, Erweiterungsregel und Bommel-Zuordnung einer vorgegebenen Gruppe ändert nur, wer sie vorgibt. Eine vorgegebene Gruppe kann der Verein nicht löschen. Eigene Gruppen des Vereins funktionieren wie heute.

**Wer gibt vor**

- **Einzelverein:** Die Besitzer:in markiert Werte als vorgegeben und setzt die Erweiterungsregel. Admins pflegen den Rest.
- **Verbandsverein:** Der Verband gibt vor (Teil 3b). Die Admins vor Ort können ausblenden und im Rahmen der Regel ergänzen.
- **Verschachtelte Verbände:** Ein Unterverband kann die Vorgabe des Verbands darüber im Rahmen von dessen Regel ergänzen. Seine Ergänzungen sind für die Vereine darunter wieder Vorgabe. Die Regel kann nach unten nur strenger werden, nie lockerer.

**Teil 3b: Vorgaben vom Verband**

- Der Verband pflegt seine Gruppen als Vorlage, die ihm gehört. Das baut auf `CategoryGroupTemplate` auf: Heute gehören Vorlagen der Plattform, künftig kann eine Vorlage auch einem Verband gehören.
- Jeder Verein darunter hat eine eigene Kopie als `CategoryGroup` (wie heute über `templateId`/`sourceKey` verbunden), weil Buchungen nur auf Kategorien im eigenen Verein zeigen. In der Kopie sind die Werte aus der Vorlage als vorgegeben markiert.
- Ändert der Verband seine Vorlage, gleicht hopps alle Kopien sofort an:
  - **Neuer Wert:** erscheint in allen Vereinen. Hat ein Verein schon einen eigenen Wert mit genau diesem Text, wird der eigene Wert zum vorgegebenen (Buchungen speichern Text, es geht also nichts verloren). Lag er unter einer anderen Oberkategorie, wandert er unter die vorgegebene; die Admins sehen dazu einen Hinweis. *(Entscheidung im Design.)*
  - **Verschobener Wert:** wird in allen Vereinen verschoben.
  - **Zurückgezogener Wert:** wird in den Vereinen nicht gelöscht. Er wird zu einem eigenen Wert des Vereins und ausgeblendet. Bestehende Buchungen behalten ihn. *(Entscheidung im Design.)*
  - **Strengere Erweiterungsregel:** Bereits angelegte eigene Werte, die die neue Regel nicht mehr erlauben würde (z. B. eigene Oberkategorien), bleiben bestehen. Neue sind nicht mehr möglich. *(Entscheidung im Design.)*
  - **Pflichtfeld oder Geltungsbereich geändert:** hopps setzt heute betroffene bestätigte Buchungen zurück auf Entwurf. Vor dem Speichern zeigt der Verband, wie viele Buchungen in wie vielen Vereinen das betrifft, und fragt nach.
- Verbandsgruppen gelten im ganzen Verein, also ab dem Wurzel-Bommel. Der Verband kennt die Bommel der einzelnen Vereine nicht.
- Vorgaben stapeln sich: Ein Verein unter einem Unterverband hat die Vorgaben aller Verbände darüber.

### Verbandsübersicht

Die Startseite eines Verbands für Verbandsmanager:innen:

```
Landesverband Beispiel                                  [Vorgaben] [Manager:innen]
Unterverbände: –
Vereine (34)                                         [+ Verein anlegen]
  KG Nord     Admins: A. Muster, B. Muster      zuletzt aktiv: heute      ▸ öffnen
  KG Süd   Admins: C. Muster         zuletzt aktiv: vor 3 Tagen ▸ öffnen
  KG West       noch kein Admin        –                          ▸ öffnen
```

Pro Verein: Name, Admins, letzte Aktivität. Mehr Kennzahlen kommen mit den Verbandsauswertungen.

### Transparenz

- In der Mitgliederliste eines Verbandsvereins steht ein eigener Abschnitt „Zugriff über Verband <Name>“ mit den Verbandsmanager:innen. Admins können sie dort nicht entfernen.
- Das Audit-Log protokolliert Änderungen durch Verbandsmanager:innen wie bisher mit der handelnden Person. In der Anzeige steht dazu „über Verband“.

### Bestehende Daten

Keine Umstellung nötig. Bestehende Vereine haben keinen Verband und verhalten sich wie vorher. Bestehende Kategoriengruppen und Werte sind eigene, also ohne Vorgabe.

### Einzel-Modus

Verbandsfunktionen gibt es nur im Multi-Modus, also auf der SaaS-Installation (hopps.cloud). Dort läuft auch der erste Verbandskunde. Im Einzel-Modus (`tenancy.mode=SINGLE`) sind alle Verbandsfunktionen aus: keine Verbandsendpunkte (404 wie heute `/admin/*`), kein Verbandseintrag im Vereinswähler, keine Vorgaben vom Verband. Teil 1b (bestehende Konten) und Vorgaben der Besitzer:in (Teil 3) gelten auch im Einzel-Modus.

### Mobile

Die Mobile-App bekommt vorerst keinen Vereinswähler. Sie arbeitet im zuletzt in der Web-App gewählten Verein. Ein Wähler in der App ist ein eigenes, späteres Issue.

## Dem Builder überlassen

- Wie die Anfrage den Verein nennt (Header mit Slug, URL-Präfix o. ä.). Bedingung ist nur: Jede vereinsbezogene Anfrage ist eindeutig einem Verein zugeordnet und wird serverseitig gegen den Zugang geprüft.
  **Entschieden (2026-12-01): URL-Präfix `/v/{slug}`** vor dem bisherigen API-Pfad (z. B. `/v/buehnefrei-ev/transactions`); der zunächst umgesetzte Header `X-Hopps-Organization` entfällt. Ein Filter auf HTTP-Ebene (`OrganizationPathPrefix`) nimmt das Präfix vor allen Sicherheitsprüfungen ab und leitet die Anfrage auf den Pfad ohne Präfix um, sodass Pfad-Policies, Permission-Checks und Resources unverändert bleiben. Ohne Präfix gilt der zuletzt gewählte Verein, sonst die älteste Mitgliedschaft (Mobile-App, öffentliche Endpoints, WebSocket). Der API-Client setzt das Präfix zentral; die Routen der SPA bleiben gleich.
- Tabellen- und Spaltennamen, ob die Verbandsrechte als eigene `Permission`-Werte modelliert werden.
- Ob der Vorgaben-Abgleich synchron im Request oder als Hintergrundjob läuft. Bei 30 bis 80 Vereinen pro Verband reicht vermutlich synchron.
- Wie Verbandsrechte im Token oder pro Request ermittelt und zwischengespeichert werden.

## Reihenfolge

1. #963 und #966 in `feat/roles-and-permissions` mergen (Rollenbasis).
2. Teil 1: Vereinswechsel.
3. Teil 1b: Einladen mit bestehendem Konto, Status pro Mitgliedschaft.
4. Teil 3: Kategorien vorgeben im Einzelverein (vorgegebene und eigene Werte, Erweiterungsregel; unabhängig vom Verband, sofort nützlich).
5. Teil 2: Verbände, Verbandsmanager:innen, Vereine anlegen, Verbandsübersicht.
6. Teil 3b: Vorgaben vom Verband und Abgleich.

Danach eigene Projekte: Rollen pro Bommel, Vier-Augen-Prinzip, Festschreibung mit Gegenbuchung (Umbau von #960). Sobald es Vier-Augen und Festschreibung gibt, kommen sie als weitere Verbandsvorgaben dazu.

## Rollen mit Verband: Bewertung

Mit dem Verband ändert sich, wo die Regeln liegen:

| Fähigkeit | Einzelverein | Verbandsverein |
|---|---|---|
| Regeln setzen (Kategorienvorgaben, später Vier-Augen, Festschreibung), Vereinsdaten, Besitz | Besitzer:in | Verbandsmanager:in |
| Leute und Rollen, Bommel-Struktur, Kategorien im Rahmen der Vorgabe | Admin (und Besitzer:in) | Admin (und Verband) |
| Bücher führen, freigeben | Kassier:in (und Admin, Besitzer:in) | Kassier:in (und Admin, Verband) |
| Sehen, Prüfvermerk, Festschreiben nach Regel | Revisor:in | Revisor:in |

- **Besitzer:in und Verbandsmanager:in sind dieselbe Ebene: Sie setzen die Regeln.** Sie unterscheiden sich nur darin, wo sie sitzen. In Verbandsvereinen fällt die Besitzer:in vor Ort weg. Für Einzelvereine bleibt sie nötig, weil Regeln wie Vier-Augen nichts taugen, wenn die Leute, für die sie gelten, sie abschalten können.
- **Admin und Besitzer:in unterscheiden sich nur in Regeln und Besitz.** Das ist schmal, aber genau die Grenze, die zählt.
- **Admin und Kassier:in unterscheiden sich in Leute, Struktur und Kategorien.** Kassier:in bleibt als eigene Rolle, weil es echte Fälle gibt, die buchen, aber nicht über Zugänge entscheiden sollen: externe Buchhaltung oder Steuerbüro, Kassier:in einer einzelnen Veranstaltung (später als Bommel-Rolle).
- **Bekannte Grenze:** Ein Admin kann eine zweite Person oder ein zweites Konto einladen und so das Vier-Augen-Prinzip umgehen. Vier-Augen schützt vor Versehen, nicht vor Absicht. Dagegen helfen Audit-Log, Revisor:in und im Verbandsverein der Verband, der sieht, wer eingeladen wurde.
- **Empfehlung:** Rollen bleiben wie in #963 (mit „Admin“ statt „Vorstand“), keine Zusammenlegung.

## Offene Fragen

Keine.

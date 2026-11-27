# Design: Verbandsebene

Stand: 27.11.2026 · Status: Entwurf · Baut auf: Rollen-PRD (`docs/prd/rollen-und-rechte.md`), #963, #966

## Warum

Ein großer Landesverband mit vielen Kreisgruppen will, dass jede Kreisgruppe ein eigener Verein in hopps ist, mit eigener Buchhaltung, eigenen Mitgliedern und eigenem Jahresabschluss. Ein einziger großer Verein mit Kreisgruppen als Bommel würde zu unübersichtlich.

Gleichzeitig sollen zwei Personen im Landesverband alle Kreisgruppen verwalten:

- Kreisgruppen anlegen und dort die Admins einladen.
- Vorgeben, welche Kategoriengruppen überall gelten und gesperrt sind.
- Bei Bedarf in jeder Kreisgruppe einspringen, mit vollem Zugriff.

Heute geht das nicht: Ein Login gehört zu genau einem Verein (`OrganizationContext` nimmt den ersten, `UserOrganizationService` wirft bei mehr als einem einen Fehler). Kategorievorlagen gibt es nur plattformweit, und eine Kopie ist nach dem Anlegen unabhängig.

## Ziele

- Ein **Verband** fasst mehrere Vereine zusammen. Verbände können ineinander liegen (z. B. Bundesverband → Landesverband → Kreisgruppen).
- **Verbandsmanager:innen** verwalten mit einem normalen Login alle Vereine und Unterverbände unter ihrem Verband.
- Wer Zugang zu mehreren Vereinen hat, kann zwischen ihnen wechseln.
- Ein Verband gibt Kategoriengruppen vor, die in allen Vereinen darunter gelten und dort nicht geändert werden können.
- Auch ein einzelner Verein ohne Verband kann Kategoriengruppen sperren: Die Besitzer:in legt fest, welche Gruppen Admins nicht ändern dürfen.

## Nicht-Ziele (dieses Projekt)

- Auswertungen über alle Vereine eines Verbands (Summen, Vergleiche). Kommt später auf dieser Grundlage.
- Rollen pro Bommel, Vier-Augen-Prinzip und Festschreibung. Das sind eigene Projekte (siehe Reihenfolge). Die Verbandsvorgaben sind hier so gebaut, dass diese Regeln später als weitere Vorgaben dazukommen.
- Eigene Rollen innerhalb des Verbands (z. B. nur lesende Verbandsmitglieder). Es gibt vorerst nur Verbandsmanager:innen.
- Vereinswechsel in der Mobile-App (siehe Mobile).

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
- **Die Besitzer:in legt fest, welche Kategoriengruppen gesperrt sind.** Im Verbandsverein übernimmt das der Verband.
- **Der Unterschied Admin und Besitzer:in:** Die Besitzer:in setzt die Regeln (gesperrte Kategorien, später Vier-Augen und Festschreibung, Vereinsdaten, Besitzer ernennen). Der Admin organisiert Leute und Struktur in seinem Bereich und hat alle Rechte der Kassier:in (Admin ⊇ Kassier:in, wie in #963).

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

### Teil 2: Verbände und Verbandsmanager:innen

**Aufbau**

- Ein Verband hat Name, Kurzname (Slug), optional einen übergeordneten Verband, Anlage- und Löschdatum.
- Ein Verein gehört zu höchstens einem Verband. Vereine ohne Verband funktionieren wie heute.
- Verbandsmanager:innen sind Personen (`Member`), die einem Verband zugeordnet sind. Sie brauchen keine Mitgliedschaft in einem Verein.
- Ernennen geht per E-Mail wie die heutige Einladung in einen Verein: Gibt es noch kein Konto, legt hopps eines an und verschickt die Einladung. *(Entscheidung im Design.)*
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
- Verbandsvorgaben werden als neue Gruppen übernommen. Gibt es schon eine gleichnamige Gruppe, bleibt sie als eigene, ungesperrte Gruppe des Vereins bestehen und bekommt den Zusatz „(alt)“. Ein Zusammenführen mit Umhängen von Buchungen gibt es in diesem Projekt nicht. *(Entscheidung im Design.)*

**Verein vom Verband lösen**

Nur durch den Plattform-Admin. Vorher muss feststehen, wer im Verein Besitzer:in wird; diese Person muss schon Mitglied sein. Gesperrte Verbandsgruppen bleiben als normale Kategoriengruppen erhalten, ihre Sperre fällt weg.

### Teil 3: Gesperrte Kategoriengruppen

Eine Kategoriengruppe bekommt eine Sperrstufe.

**Änderung gegenüber #963:** Dort pflegt nur die Besitzer:in Kategorien (`MANAGE_CATEGORIES` nur bei `OWNER`). Hier bekommen auch Admins `MANAGE_CATEGORIES`, aber nur für ungesperrte Gruppen. Das folgt aus der Anforderung, dass die Besitzer:in festlegt, *welche* Gruppen gesperrt sind. Bestehende Vereine: Admins können danach ungesperrte Gruppen pflegen; das betrifft nur Vereine, in denen schon Admins vergeben sind (#963 ist noch nicht veröffentlicht).

| Sperre | Wer ändert sie | Gilt für |
|---|---|---|
| keine | Admin und Besitzer:in im Verein | heute alle Gruppen |
| Verein | nur Besitzer:in im Verein | Einzelvereine, die Gruppen festlegen wollen |
| Verband | nur Verbandsmanager:innen des Verbands, der sie vorgibt, und zwar in der Verbandsansicht | alle Vereine unter diesem Verband |

„Ändern“ heißt: Name, Pflichtfeld, Werte, Bommel-Zuordnung, Löschen. Gesperrte Gruppen sind für alle wählbar, wenn sie Buchungen kategorisieren.

**Verbandsgruppen**

- Der Verband pflegt seine Gruppen als Vorlage, die ihm gehört. Das baut auf `CategoryGroupTemplate` auf: Heute gehören Vorlagen der Plattform, künftig kann eine Vorlage auch einem Verband gehören.
- Jeder Verein darunter hat eine eigene Kopie als `CategoryGroup` (wie heute über `templateId`/`sourceKey` verbunden), weil Buchungen nur auf Kategorien im eigenen Verein zeigen dürfen.
- Ändert der Verband seine Vorlage, gleicht hopps alle Kopien sofort an.
  - Ein Wert, der in Buchungen verwendet wird, wird nicht gelöscht, sondern deaktiviert.
  - Wird eine Gruppe zur Pflicht oder ändert sich ihr Geltungsbereich, setzt hopps heute betroffene bestätigte Buchungen zurück auf Entwurf. Vor dem Speichern zeigt der Verband, wie viele Buchungen in wie vielen Vereinen das betrifft, und fragt nach.
- Verbandsgruppen gelten im ganzen Verein, also ab dem Wurzel-Bommel. Der Verband kennt die Bommel der einzelnen Vereine nicht.
- Vorgaben stapeln sich: Ein Verein unter einem Unterverband hat die gesperrten Gruppen aller Verbände darüber.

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

Keine Umstellung nötig. Bestehende Vereine haben keinen Verband und verhalten sich wie vorher. Bestehende Kategoriengruppen haben die Sperre „keine“.

### Mobile

Die Mobile-App bekommt vorerst keinen Vereinswähler. Sie arbeitet im zuletzt in der Web-App gewählten Verein. Ein Wähler in der App ist ein eigenes, späteres Issue.

## Dem Builder überlassen

- Wie die Anfrage den Verein nennt (Header mit Slug, URL-Präfix o. ä.). Vorschlag: Header, weil die Routen der SPA dann gleich bleiben. Bedingung ist nur: Jede vereinsbezogene Anfrage ist eindeutig einem Verein zugeordnet und wird serverseitig gegen den Zugang geprüft.
- Tabellen- und Spaltennamen, ob die Verbandsrechte als eigene `Permission`-Werte modelliert werden.
- Ob der Vorgaben-Abgleich synchron im Request oder als Hintergrundjob läuft. Bei 30 bis 80 Vereinen pro Verband reicht vermutlich synchron.
- Wie Verbandsrechte im Token oder pro Request ermittelt und zwischengespeichert werden.

## Reihenfolge

1. #963 und #966 in `feat/roles-and-permissions` mergen (Rollenbasis).
2. Teil 1: Vereinswechsel.
3. Teil 3a: Sperrstufe „Verein“ für Kategoriengruppen (unabhängig vom Verband, sofort nützlich).
4. Teil 2: Verbände, Verbandsmanager:innen, Vereine anlegen, Verbandsübersicht.
5. Teil 3b: Verbandsgruppen und Abgleich.

Danach eigene Projekte: Rollen pro Bommel, Vier-Augen-Prinzip, Festschreibung mit Gegenbuchung (Umbau von #960). Sobald es Vier-Augen und Festschreibung gibt, kommen sie als weitere Verbandsvorgaben dazu.

## Offene Fragen

- Läuft der erste Verbandskunde auf der gemeinsamen Installation (app.hopps.org, mehrere Vereine) oder auf einer eigenen? Im Einzel-Modus (`tenancy.mode=SINGLE`) erlaubt hopps heute genau einen Verein. Dieses Design geht von der gemeinsamen Installation aus.

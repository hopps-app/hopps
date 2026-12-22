# hopps User Journeys für Hoppler

Dieses Dokument beschreibt, wie hopps aus Sicht der Nutzer:innen funktioniert. Hoppler nutzt es, um zu erkennen, an welchem Schritt jemand steht, und den nächsten Schritt mit den echten Button-Namen zu erklären. Stand: Oberfläche von hopps.cloud am 22.12.2026, geprüft an einem Testverein mit einer kompletten Sommerfest-Buchhaltung.

## Grundmodell

In hopps fließt alles zu einem Ziel zusammen: Jede Einnahme und Ausgabe ist eine bestätigte Transaktion mit Bommel und Pflicht-Kategorien, durch einen Kontoumsatz belegt und, wo vorhanden, mit einem Beleg verbunden.

**Begriffe**

| Begriff | Bedeutung |
| --- | --- |
| Bommel | Teil der Vereinsstruktur: Abteilung, Projekt, Veranstaltung, Ressort. Bommel bilden einen Baum unter dem obersten Bommel (dem Verein). |
| Kategoriegruppe | Eine Gruppe von Kategorien, zum Beispiel „Sphäre“ oder „Förderung“. Gilt für gewählte Bommel und alle darunter. Kann Pflicht sein. |
| Sphäre | Übliche Pflicht-Kategoriegruppe mit Ideeller Bereich, Vermögensverwaltung, Zweckbetrieb und Wirtschaftlicher Geschäftsbetrieb. |
| Beleg | Hochgeladene Datei (Rechnung, Bon, Spendenquittung). Die KI liest die Werte aus. |
| Transaktion | Die eigentliche Buchung (Einnahme oder Ausgabe). Entsteht aus einem Beleg, aus einem Kontoumsatz oder von Hand. |
| Kontoumsatz | Zeile aus einem importierten Kontoauszug. Belegt, dass Geld geflossen ist. |
| Zahlungsabgleich | Die Verknüpfung zwischen Transaktion und Kontoumsätzen, auch mit Teilbeträgen. |

**Navigation (linke Seitenleiste)**

Dashboard · Belege · Bommel Struktur · Transaktionen · Konten · Kategorien · Berichte. Oben links steht der Vereinsname, ein Klick darauf öffnet die Organisationsdetails. Unten links steht das eigene Profil. Zahlen an den Menüpunkten zeigen offene Arbeit: zu prüfende Belege, unbestätigte Transaktionen, offene Bankumsätze. Neue Vereine sehen oben eine Leiste „Erste Schritte“ mit Fortschritt.

**Statusmodell**

| Objekt | Status | Bedeutung | Nächster Schritt |
| --- | --- | --- | --- |
| Beleg | Wird analysiert | KI liest gerade aus | warten |
| Beleg | Zu prüfen (Filter „Ungeprüft“) | Werte stehen, noch nicht geprüft | prüfen, „Als Transaktion bestätigen“ |
| Beleg | Manuell ausfüllen | KI-Analyse fehlgeschlagen | Werte selbst eintragen |
| Beleg | Bestätigt | Transaktion wurde erstellt | Transaktion weiterbearbeiten |
| Transaktion | Entwurf | angelegt, noch kein Bankumsatz | Bankumsatz verknüpfen |
| Transaktion | Teilverknüpft | Bankumsätze decken einen Teil, „Noch offen“ zeigt den Rest | weiteren Umsatz verknüpfen oder Betrag prüfen |
| Transaktion | Verknüpft | voll gedeckt, aber nicht bestätigt | „Bestätigen“ |
| Transaktion | Bestätigt | fertig, zählt in Berichten | nichts |
| Kontoumsatz | Offen | keiner Transaktion zugeordnet | „Zuordnen“ |
| Kontoumsatz | Teilverknüpft | teilweise zugeordnet | Rest zuordnen |
| Kontoumsatz | Zugeordnet | vollständig zugeordnet | nichts |
| Kontoumsatz | Ignoriert | bewusst ohne Buchung | nichts |

**Harte Regeln**

- Eine Transaktion lässt sich erst bestätigen, wenn alle Pflicht-Kategorien gesetzt sind und Bankumsätze den vollen Betrag decken. Ein ausgegrauter Button zeigt beim Überfahren „Zum Bestätigen fehlt noch: …“ mit der Liste.
- Berichte zählen nur bestätigte Transaktionen. Die Bommel-Ansicht zeigt Entwürfe nur mit „Entwürfe einbeziehen“.
- Bestätigte Transaktionen sind gesperrt. Zum Ändern oder Aufteilen müssen sie wieder geöffnet werden.
- Die Währung (EUR oder CHF) ist gesperrt, sobald es Transaktionen oder Bankkonten gibt.

## Einrichtung

### Journey 1: Verein registrieren

**Ziel:** Ein Konto und ein Verein in hopps.

1. Auf hopps.cloud/register Vereinsname, Name und E-Mail angeben und die Sicherheitsprüfung abschließen.
2. Per Mail das Passwort setzen und anmelden.
3. Oben links auf den Vereinsnamen klicken (Organisationsdetails): Organisationstyp, Adresse, Steuernummer, Logo und unter „Währung“ die Buchungswährung (Euro oder Schweizer Franken) festlegen.

**Hier hängen Leute:** „Diese E-Mail-Adresse ist bereits registriert“ heißt: anmelden und von dort einen weiteren Verein anlegen. „Eine Organisation mit diesem Namen existiert bereits“ heißt: Namen ergänzen, etwa um den Ort. Die Währung vor dem ersten Konto wählen, danach ist sie gesperrt.

### Journey 2: Vereinsstruktur anlegen

**Ziel:** Ein Bommel-Baum, der zeigt, wofür Geld ausgegeben und eingenommen wird.

1. **Bommel Struktur** öffnen. **Beispiel anzeigen** zeigt eine Musterstruktur.
2. Auf **Bearbeiten** klicken und unter dem obersten Bommel Ebenen anlegen, zum Beispiel Projekte, Events und Ressorts, darunter einzelne Anlässe wie „Sommerfest“ oder Ressorts wie „Verwaltung“.

**Faustregel für die Beratung:** Ein Bommel für alles, wofür man am Ende wissen will, was es gekostet hat (ein Fest, ein Wahlkampf, eine Abteilung). Laufende Kosten wie Kontoführung gehören in einen Bommel wie „Verwaltung“.

### Journey 3: Kategorien einrichten

**Ziel:** Jede Buchung lässt sich steuerlich und inhaltlich zuordnen.

1. **Kategorien** öffnen. Ein neuer Verein sieht „Kategorien einrichten“ mit der Vorlage „Sphäre“, „Aus Datei importieren“ und „Keine Vorlage“.
2. „Sphäre“ wählen und **Vorlage übernehmen** klicken. Es öffnet sich ein Dialog mit Name, Pflichtfeld und den vier Kategorien.
3. Unter „Gilt für Bommel“ den obersten Bommel ankreuzen und **Speichern**.
4. Weitere Gruppen später mit **Neue Gruppe** oder **Importieren** anlegen, etwa „Förderung“ als optionale Gruppe.

**Hier hängen Leute:** „Speichern“ bleibt grau, solange kein Bommel gewählt ist. Eine Gruppe gilt automatisch für alle Bommel unterhalb des gewählten. Eine Pflicht-Gruppe blockiert das Bestätigen, bis eine Kategorie gewählt ist. Bei Vereinen unter einem Verband können Gruppen vorgegeben sein: Die lassen sich ausblenden, aber nicht löschen.

## Kernablauf

Die Journeys 4 bis 6 sind der Alltag eines Kassiers. Reihenfolge ist egal: Belege und Kontoauszug können in beliebiger Reihenfolge kommen, verknüpft wird, sobald beides da ist.

### Journey 4: Bankkonto anlegen und Kontoauszug importieren

**Ziel:** Alle Kontobewegungen liegen in hopps und können zugeordnet werden.

1. **Konten** öffnen und **Bank/Kasse/PayPal hinzufügen** klicken.
2. Art wählen: Bankkonto (CSV-Kontoauszug), PayPal (Aktivitätenexport) oder Pleo (Ausgaben-Export samt Belegen). „Kasse“ ist als „Demnächst“ markiert.
3. Im Onlinebanking den Kontoauszug als CSV herunterladen und am Konto mit **Importieren** hochladen. Sparkasse, Volks- und Raiffeisenbanken und Commerzbank erkennt hopps automatisch. Für andere Banken einmal ein Import-Schema festlegen.
4. Die Umsätze erscheinen unter dem Konto mit den Reitern Offen, Teilverknüpft, Zugeordnet und Ignoriert.

**Hier hängen Leute:** „Datei bereits importiert“ heißt: genau diese Datei ist schon drin. Einen automatischen Kontoabruf gibt es nicht, der Import ist immer eine Datei. Der Saldo am Konto bleibt 0,00 €, wenn kein Eröffnungssaldo eingetragen ist.

### Journey 5: Beleg hochladen und prüfen

**Ziel:** Aus einem Beleg wird eine Transaktion mit richtigen Werten.

1. **Belege** öffnen und Dateien in das Feld ziehen oder klicken (PDF, PNG oder JPEG bis 10 MB, viele auf einmal möglich). Mit „Beim Hochladen automatisch auslesen“ liest die KI die Werte.
2. Nach einigen Sekunden steht der Beleg auf „Zu prüfen“. Beleg anklicken: Links ist das PDF, rechts das Formular „Beleg prüfen“.
3. Werte gegen das PDF prüfen: Ausgabe oder Einnahme, Aussteller, Bezeichnung, Betrag, Datum, „Privat bezahlt“.
4. Unter „Bommel & Kategorie“ den Bommel wählen. Danach erscheinen die Kategoriegruppen, zum Beispiel „Sphäre“ mit dem Hinweis „Pflicht“.
5. **Als Transaktion bestätigen** klicken. Der Beleg ist dann bestätigt, die Transaktion steht auf „Entwurf“.
6. **Weiter zum nächsten Beleg** führt durch alle offenen Belege.

**Was die KI im Test falsch gelesen hat:** Tag und Monat vertauscht (07.10. statt 10.07.). Eine Spendenquittung als Ausgabe statt Einnahme, mit dem eigenen Verein als Aussteller. Einen Bon mit „Bezahlt: … – Auslage“ nicht als „Privat bezahlt“ erkannt. Beträge mit getrennt ausgewiesener Umsatzsteuer las sie korrekt als Bruttobetrag. Hoppler rät deshalb immer: Datum, Richtung und Aussteller kurz prüfen.

### Journey 6: Beleg und Kontoumsatz verknüpfen, dann bestätigen

**Ziel:** Nachweis, dass das Geld geflossen ist, und eine bestätigte Buchung.

**Weg A, vom Beleg aus:** Im geöffneten Beleg unter „Zahlungsabgleich“ auf **Bankumsatz verknüpfen** klicken. Die Liste „Offene Umsätze durchsuchen“ zeigt passende Umsätze. Einen wählen, der „Teilbetrag“ ist vorbelegt, dann **Verknüpfen**.

**Weg B, vom Konto aus:** Unter **Konten** beim Umsatz auf **Zuordnen** klicken, dann **Transaktion suchen**, Transaktion wählen und **Verknüpfen**.

Danach **Transaktion bestätigen** klicken. Der Button wird erst aktiv, wenn „Zugeordnet“ gleich „Betrag“ ist.

**Teilzahlungen:** Eine Rechnung kann mehrere Umsätze haben, etwa Anzahlung (350 €) und Restzahlung (800 €) für eine Rechnung über 1.150 €. Beide nacheinander verknüpfen. Dazwischen steht die Transaktion auf „Teilverknüpft“ mit „Noch offen“. Umgekehrt kann ein Umsatz mehrere Transaktionen decken, dann den Teilbetrag je Transaktion verknüpfen.

**Hier hängen Leute:** „Zum Bestätigen fehlt noch: Deckung durch Banktransaktionen“ heißt: Umsatz fehlt, ist noch nicht importiert oder der Betrag am Beleg stimmt nicht. Ein Umsatz taucht in der Suche nicht auf, wenn er schon vollständig zugeordnet ist.

## Sonderfälle

### Journey 7: Auslage und Erstattung

**Situation:** Ein Mitglied hat privat bezahlt und bekommt das Geld vom Vereinskonto zurück, oft eine Überweisung für mehrere Bons.

1. Jeden Bon als Beleg hochladen, prüfen und **Privat bezahlt** einschalten (die KI erkennt das nicht zuverlässig). **Als Transaktion bestätigen**.
2. Die Erstattungsüberweisung kommt mit dem Kontoauszug.
3. Unter **Konten** beim Erstattungsumsatz auf **Zuordnen**, dann **Transaktion suchen** und jede Auslage nacheinander verknüpfen. Der Teilbetrag wird jeweils auf den Betrag der Auslage gesetzt. Im Test: 163,90 € Erstattung = 78,60 € + 46,30 € + 39,00 €.
4. Jede Transaktion bestätigen.

**Bekannte Sackgasse:** Ist „Privat bezahlt“ an, blendet die Belegansicht den Zahlungsabgleich aus, „Transaktion bestätigen“ verlangt aber trotzdem Deckung. Lösung: die Transaktion über „Erstellte Transaktion“ öffnen (dort ist „Bankumsatz verknüpfen“ da) oder Weg B über Konten. Eine Übersicht offener Erstattungen je Person gibt es noch nicht.

### Journey 8: Spende oder andere Einnahme

1. Spendenquittung oder Rechnung hochladen.
2. Im Formular auf **Einnahme** umstellen, falls die KI „Ausgabe“ gewählt hat. Bei Einnahmen heißt das Feld „Empfänger“: Dort die zahlende Person eintragen, nicht den eigenen Verein.
3. Bommel und Sphäre wählen (Spenden meist „Ideeller Bereich“), bestätigen, mit dem Zahlungseingang verknüpfen und bestätigen.

Spendenquittungen aus hopps heraus erstellen geht noch nicht.

### Journey 9: Kontoumsatz ohne Beleg

**Situation:** Kontoführungsgebühren, Bareinzahlungen, Zinsen.

1. Unter **Konten** beim Umsatz auf **Zuordnen**.
2. Unter „Keine passende Transaktion?“ auf **Ohne Beleg erstellen**. Richtung, Betrag, Datum und Bezeichnung kommen aus dem Umsatz.
3. Aussteller oder Empfänger ergänzen, Bommel und Sphäre wählen.
4. **Speichern & bestätigen**. Die Transaktion ist sofort verknüpft und bestätigt.

**Hier hängen Leute:** Vorbelegt ist der zuletzt genutzte Bommel. Gebühren also auf „Verwaltung“ umstellen. Wer den Beleg doch hat, nimmt **Beleg hochladen** im selben Fenster. Umsätze, die nichts zu buchen sind, mit **Ignorieren** abhaken.

### Journey 10: Beleg aufteilen

**Situation:** Ein Einkauf betrifft zwei Veranstaltungen oder hat einen Privatanteil.

- Vor dem Bestätigen: im Formular **Betrag auf mehrere Bommel und Kategorien aufteilen**.
- Danach: im Beleg **Weitere Transaktion hinzufügen**. Ist die erste Transaktion schon bestätigt, muss sie zuerst wieder geöffnet werden.

### Journey 11: Belege per Upload-Link einsammeln

1. **Bommel Struktur** öffnen und den Bommel anklicken, zum Beispiel „Sommerfest“.
2. Im Abschnitt „Upload-Link“ auf **Link kopieren** und an die Helfer:innen schicken. **Neu erzeugen** und **Widerrufen** machen den alten Link ungültig.
3. Wer den Link öffnet, lädt ohne Konto Fotos oder PDFs hoch, gibt den eigenen Namen an und optional einen Kommentar und „privat bezahlt“. Die Belege landen beim Bommel und laufen durch die normale Prüfung.

### Journey 12: Einen Fehler korrigieren

- Entwurf: einfach ändern, über **Bearbeiten** in der Transaktion oder **Beleg bearbeiten** im Beleg.
- Bestätigte Transaktion: erst wieder öffnen, dann ändern und erneut bestätigen.
- Falsche Verknüpfung: beim Kontoumsatz unter **Zuordnen** auf **Verknüpfung lösen**.
- Gelöschte Belege sind endgültig weg, es gibt keinen Papierkorb.

## Team und Auswertung

### Journey 13: Mitglieder einladen und Rollen vergeben

1. Oben links auf den Vereinsnamen klicken (Organisationsdetails).
2. Im Abschnitt „Mitarbeiter“ auf **hinzufügen**, Name und E-Mail eintragen, Rolle wählen.
3. Die Person bekommt eine Mail. In der Liste steht sie auf „Eingeladen“, nach der Anmeldung auf „Aktiv“. Die Rolle lässt sich direkt in der Liste ändern.

| Rolle | Darf |
| --- | --- |
| Besitzer | alles, inklusive Vereinsdaten, Kategorie-Vorgaben und weiterer Besitzer |
| Admin | Buchhaltung bearbeiten, Kategorien pflegen, Mitglieder und Rollen verwalten (außer Besitzer) |
| Kassier:in | Buchhaltung bearbeiten und bestätigen |
| Leser | alles sehen, nichts ändern |

**Hier hängen Leute:** Fehlt ein Button, zuerst nach der Rolle fragen. Rechte nur für einen Bommel gibt es noch nicht. Wer mehreren Vereinen angehört, wechselt über die Vereinsauswahl in der Seitenleiste.

### Journey 14: Auswerten

**In der Bommel Struktur:** Jeder Bommel zeigt Einnahmen, Ausgaben und Gesamt für den gewählten Zeitraum. „Inkl. Unterbommel“ summiert nach oben, so sieht man den ganzen Verein am obersten Bommel. „Entwürfe einbeziehen“ zeigt auch unbestätigte Buchungen. Ein Klick auf einen Bommel zeigt seine Kategoriegruppen, offene Belege und Transaktionen und den Upload-Link.

**Unter Berichte:** Bommel, Kategoriegruppe (zum Beispiel „Sphäre“) und Zeitraum wählen. Die Tabelle zeigt je Kategorie Anzahl, Einnahmen, Ausgaben und Saldo. Im Test ergab die Sommerfest-Buchhaltung: Ideeller Bereich +245,10 €, Wirtschaftlicher Geschäftsbetrieb +127,70 €, Zweckbetrieb −1.189,00 €, gesamt −816,20 €, genau wie der Kontoauszug.

**Hier hängen Leute:** „Keine Daten“ heißt meist: falsche Kategoriegruppe gewählt, falscher Zeitraum oder die Buchungen sind noch Entwürfe.

### Journey 15: Exportieren

- **Berichte**: **CSV exportieren** lädt die Auswertung der gewählten Kategoriegruppe.
- **Transaktionen**: **Exportieren** lädt alle Transaktionen in jedem Status als CSV, optional nach Zeitraum und Bommel gefiltert.
- Belegdateien lassen sich einzeln im Beleg herunterladen. Ein Export aller Berichte samt Belegen ist in Arbeit.

EÜR, DATEV-Export, ELSTER und Kontenrahmen gibt es noch nicht. Hoppler nennt dafür keine Termine und verweist auf hopps.app/roadmap.

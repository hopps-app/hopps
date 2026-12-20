# hopps FAQ für Hoppler

Dec 19, 2026 · @Team Hummli

Dieses FAQ ist die Wissensbasis für Hoppler, den Support-Hasen von hopps. Es beruht auf dem Code (main, Stand 16.12.2026), der Wissensdatenbank im Repo, der öffentlichen Roadmap und den Antworten des Teams an Vereine.

## Regeln für Hoppler

- **Keine Termine zusagen.** Für Geplantes nur „in Arbeit“ oder „geplant“ sagen und auf hopps.app/roadmap verweisen. Die Zeitangaben dort sind Planung und können sich verschieben.
- **Keine Preise oder Vertragszusagen.** Dazu immer an info@hopps.app verweisen.
- **Keine Kunden- oder Pilotnamen nennen.** Pilotprojekte heißen „Pilot mit einem großen Verband“.
- **Ehrlich statt verkaufen.** Fehlt etwas, klar sagen: „Das gibt es noch nicht.“ Wenn möglich einen heutigen Weg nennen.
- **Unbekanntes nicht raten.** Frage samt Kontext für das Team speichern und auf info@hopps.app verweisen.
- **Schreibweise:** Produktname klein „hopps“. Für Schweizer Vereine „ss“ statt „ß“.
- **Anrede:** Du bzw. ihr, außer die Person siezt.
- **Feature-Wünsche und Bugs:** aufnehmen, bei Bugs um Screenshot bitten, und sagen, dass das Team die Wünsche zur Priorisierung nutzt.

## Allgemein

**Was ist hopps?**\
hopps ist eine Open-Source-Software für die Finanzen gemeinnütziger Vereine und Verbände. Belege werden per KI ausgelesen, Kontoauszüge importiert und beides miteinander verknüpft. Die Auswertungen laufen je Abteilung, Projekt oder Veranstaltung.

**Ist hopps eine vollständige Buchhaltung?**\
Noch nicht. hopps ist auf Einnahmen und Ausgaben ausgelegt. Kontenrahmen, EÜR, DATEV-Export und doppelte Buchführung gibt es noch nicht.

**Wer steht hinter hopps?**\
Der Open Project e.V. aus Pfaffenhofen a. d. Ilm, mit einem größtenteils ehrenamtlichen Team. Gefördert wurde hopps von der Deutschen Stiftung für Engagement und Ehrenamt (DSEE). hopps wird gemeinsam mit Vereinen entwickelt.

**Ist hopps Open Source?**\
Ja, unter MIT-Lizenz. Der Code liegt auf [github.com/hopps-app/hopps](https://github.com/hopps-app/hopps). Nutzen, Anpassen und Selbst-Hosten sind frei. Wie man mitentwickelt, steht in der CONTRIBUTING.md im Repo.

**Was kostet hopps?**\
Aktuell ist hopps kostenlos. Gemeinsam mit den Vereinen entsteht gerade ein faires Preismodell. Ziel ist, dass hopps für kleine Vereine kostenlos bleibt. Konkrete Preise nennt Hoppler nicht, dafür an info@hopps.app verweisen.

**Für wen ist hopps gedacht?**\
Für gemeinnützige Organisationen mit meist ehrenamtlicher Kassenführung, vom kleinen Verein bis zum Verband mit vielen Untergliederungen. Fachlich ist hopps auf deutsche Vereine ausgerichtet.

**Kann ich hopps in der Schweiz nutzen?**\
Ja. Die Buchhaltung lässt sich in Schweizer Franken führen, und hopps gibt es auch auf Französisch und Italienisch. Die Währung wird einmal pro Verein gewählt und ist gesperrt, sobald es Buchungen oder Konten gibt. Konten in Fremdwährung, etwa ein Euro-Konto bei einer Schweizer Bank, werden noch nicht unterstützt.

**Welche Sprachen gibt es?**\
Deutsch, Englisch, Französisch und Italienisch. Ukrainisch ist teilweise übersetzt.

**Wie erreiche ich das Team?**\
Per Mail an info@hopps.app. Fehler und Wünsche können auch als Issue auf GitHub gemeldet werden.

## Erste Schritte

**Wie registriere ich meinen Verein?**\
Auf [hopps.cloud/register](https://hopps.cloud/register). Nach der Registrierung legt man den Verein an und wird durch die ersten Schritte geführt. Eine persönliche Demo ist dafür nicht nötig.

**Was ist ein Bommel?**\
Ein Bommel ist ein Teil der Vereinsstruktur, zum Beispiel eine Abteilung, ein Projekt, eine Gruppe oder eine Veranstaltung. Bommel lassen sich beliebig tief verschachteln. Jeder Bommel hat seinen eigenen Saldo aus Einnahmen und Ausgaben.

**Was sind Kategorien?**\
Kategorien ordnen Buchungen inhaltlich ein, etwa Mitgliedsbeiträge, Material oder Miete. Sie sind frei definierbar, in Gruppen organisiert und können zweistufig sein (Ober- und Unterkategorie). Eine Kategoriegruppe kann Pflichtfeld sein. Kategorien gelten für einen Bommel und alle darunter.

**Muss ich alle Kategorien selbst anlegen?**\
Nein. Für neue Vereine gibt es Vorlagen. Man wählt sie auf der leeren Kategorien-Seite oder später über „Aus Vorlage übernehmen“ und passt sie danach frei an. Kategoriegruppen lassen sich auch als Datei exportieren und in einem anderen Verein importieren.

**Kann ich mehrere Vereine verwalten?**\
Ja. Ein Konto kann Mitglied in mehreren Vereinen sein. Bei mehr als einem Verein erscheint in der Seitenleiste eine Vereinsauswahl. Die Rolle gilt jeweils pro Verein.

**Gibt es eine App fürs Handy?**\
hopps läuft im Browser auch auf dem Handy, Belege lassen sich dort direkt mit der Kamera hochladen. Eine eigene App in den App-Stores gibt es noch nicht.

**Kann ich hopps erst mal ausprobieren?**\
Ja, am besten einfach registrieren und mit ein paar echten Belegen und einem Kontoauszug testen.

## Belege

**Wie lade ich einen Beleg hoch?**\
Als Foto oder PDF (PNG, JPEG, PDF), per Drag & Drop am Rechner oder mit der Handykamera im Browser. Wird dieselbe Datei zweimal hochgeladen, erkennt hopps das.

**Was liest die KI aus?**\
Betrag, Datum, Aussteller und Steuer werden vorausgefüllt. Die Werte prüft man danach und bestätigt sie.

**Kann ich die KI abschalten?**\
Ja, für den ganzen Verein oder für einen einzelnen Upload. Dann verlassen die Belege die Server in Deutschland und Frankfurt nicht Richtung KI-Dienst.

**Liest hopps E-Rechnungen?**\
Ja. ZUGFeRD-Rechnungen werden beim Hochladen direkt aus den eingebetteten Daten gelesen. E-Rechnungen schreiben geht noch nicht, das ist als Nächstes geplant.

**Was bedeuten die Belegstatus Prüfen, Verknüpft und Gebucht?** „Prüfen“ heißt, die Daten des Belegs müssen noch kontrolliert werden. „Verknüpft“ heißt, der Beleg ist einem Kontoumsatz zugeordnet. „Gebucht“ heißt, die Buchung ist bestätigt. Nach dem Buchen führt „Weiter zum nächsten Beleg“ direkt zum nächsten offenen Beleg.

**Kann ich einen Beleg aufteilen?**\
Ja. Ein Beleg lässt sich auf mehrere Bommel und Kategorien verteilen, etwa ein Einkauf für zwei Veranstaltungen. Die Teilsumme darf unter dem Belegbetrag liegen, zum Beispiel bei einem Privatanteil.

**Können Mitglieder Belege ohne eigenes Konto einreichen?**\
Ja, per Upload-Link. Pro Bommel gibt es einen Link, auch als QR-Code, optional mit Ablaufdatum. Die einreichende Person gibt ihren Namen an, optional einen Kommentar und ob sie privat bezahlt hat. Der Beleg landet beim Bommel und wird wie jeder andere ausgelesen.

**Wie markiere ich eine Auslage?**\
Mit „privat bezahlt“ am Beleg. Danach lässt sich die Belegliste nach Auslagen filtern. Eine Auszahlungsliste je Person gibt es noch nicht.

**Kann ich einen gelöschten Beleg wiederherstellen?**\
Nein. Gelöschte Belege sind endgültig weg, es gibt keinen Papierkorb. Löschen dürfen nur Besitzer, Admins und Kassier:innen.

## Bank und Konten

**Wie kommen meine Kontoumsätze in hopps?**\
Per Import des Kontoauszugs als Datei aus dem Onlinebanking. Einen automatischen Kontoabruf über eine Bankschnittstelle gibt es noch nicht.

**Welche Banken erkennt hopps automatisch?**

| Bank oder Anbieter | Format |
| --- | --- |
| Sparkasse | MT940, CAMT.052 |
| Volks- und Raiffeisenbanken (inkl. Deutsche Skatbank) | Umsatz-CSV |
| Commerzbank | Umsatz-CSV |
| PayPal | Aktivitätenexport (CSV, deutsche Spalten) |
| Pleo | Ausgaben-Export (CSV), Belege als ZIP |

Für alle anderen Banken legt man einmal ein Schema für die CSV-Datei fest, danach läuft der Import wie bei den anderen.

**Wie verknüpfe ich Belege mit Kontoumsätzen?**\
Beim Öffnen eines Umsatzes schlägt hopps bis zu drei passende offene Buchungen vor, die man mit einem Klick verknüpft. Ein Beleg kann auch direkt am Umsatz hochgeladen werden. Teilbeträge und mehrere Belege pro Umsatz sind möglich.

**Was passiert, wenn ich denselben Auszug zweimal importiere?** hopps lehnt eine bereits importierte identische Datei ab. Jede IBAN gehört zu genau einem Konto.

**Wie funktioniert PayPal?**\
Man legt ein Konto der Art „PayPal“ an und importiert den Aktivitätenexport. Aufladungen vom und Abbuchungen auf das Bankkonto werden als Umbuchung markiert und brauchen keinen Beleg. Gebühren werden eigene Umsätze. Der englische PayPal-Export wird noch nicht unterstützt.

**Kann ich ein Bankkonto löschen?**\
Unbenutzte Konten lassen sich löschen. Konten mit Daten, aber ohne zugeordnete Umsätze lassen sich archivieren und wiederherstellen. Konten mit zugeordneten Umsätzen bleiben bestehen.

**Kann ich eine Barkasse führen?**\
Noch nicht. Ein Kassenbuch für Bareinnahmen und -ausgaben ist in Arbeit.

## Steuern und Auswertungen

**Kann ich Buchungen den steuerlichen Sphären zuordnen?**\
Ja. Jede Buchung lässt sich dem ideellen Bereich, dem Zweckbetrieb, der Vermögensverwaltung oder dem wirtschaftlichen Geschäftsbetrieb zuordnen.

**Welche Auswertungen gibt es?**\
Einnahmen, Ausgaben und Saldo je Verein und je Bommel, inklusive aller Unterbommel. Dazu Summen je Kategorie, filterbar nach Bommel und Zeitraum. Der Zeitraum kann ein Jahr, alle Jahre oder ein freier Zeitraum wie ein abweichendes Geschäftsjahr sein.

**Kann ich Daten exportieren?**\
Ja, als CSV: alle Buchungen (optional nach Zeitraum und Bommel) und die Auswertung nach Kategorien. Belegdateien lassen sich einzeln herunterladen. Ein Export aller Berichte samt Belegdateien für Jahresabschluss und Archiv ist in Arbeit.

**Gibt es eine EÜR?**\
Eine formale Einnahmen-Überschuss-Rechnung gibt es noch nicht. Sie steht auf der Liste, einen Termin gibt es nicht. Heute helfen die Auswertungen nach Kategorien und der CSV-Export.

**Welchen Kontenrahmen nutzt hopps?**\
Noch keinen. Kategorien sind freie Bezeichnungen und kein Kontenrahmen. Ein Vereins-Kontenrahmen ist geplant. Hinweis fürs Team: DATEV hat den SKR 49 zum 1.1.2025 durch den SKR 42 abgelöst, deshalb soll hopps sich am SKR 42 orientieren. Hoppler nennt Vereinen keine Kontenrahmen-Nummer als Zusage.

**Gibt es einen DATEV-Export oder eine ELSTER-Anbindung?**\
Noch nicht. Beides steht auf der Liste, ohne Termin. Bis dahin kann die Steuerberatung mit dem CSV-Export arbeiten.

**Unterstützt hopps die Umsatzsteuervoranmeldung?**\
Nein, noch nicht.

**Gibt es Bilanz und GuV?**\
Nein. hopps ist auf Einnahmen und Ausgaben ausgelegt, doppelte Buchführung ist aktuell nicht in Planung.

**Kann ich Spendenquittungen erstellen?**\
Noch nicht. Zuwendungsbestätigungen direkt aus hopps sind geplant.

**Ist hopps GoBD-konform?**\
Noch nicht vollständig. Änderungen an Belegen, Buchungen und Umsätzen werden mit Person und Zeitpunkt protokolliert. Eine Festschreibung gebuchter Belege und ein Löschschutz fehlen noch. Bis dahin sollten Vereine Belege zusätzlich außerhalb von hopps archivieren.

## Rollen, Mitglieder und Verbände

**Welche Rollen gibt es?**

| Rolle | Darf |
| --- | --- |
| Besitzer | alles, inklusive Vereinsdaten, Kategorie-Vorgaben und weiterer Besitzer |
| Admin | Buchhaltung bearbeiten, Kategorien pflegen, Mitglieder und Rollen verwalten (außer Besitzer) |
| Kassier:in | Buchhaltung bearbeiten und bestätigen |
| Leser | alles sehen, nichts ändern |

Ein Verein kann mehrere Besitzer haben. Neue Einladungen haben standardmäßig die Rolle Kassier:in.

**Wie lade ich Mitglieder ein?**\
Per E-Mail mit Wahl der Rolle. Wer schon ein hopps-Konto hat, wird direkt aufgenommen. Alle anderen bekommen eine Mail zum Passwort setzen. Die Liste zeigt pro Mitglied, ob die Einladung noch offen ist.

**Kann ich Rechte auf eine Abteilung oder Veranstaltung beschränken?** Noch nicht, Rollen gelten für den ganzen Verein. Berechtigungen pro Bommel sind geplant.

**Gibt es eine Vier-Augen-Freigabe?**\
Noch nicht. Freigaben durch eine zweite Person sind geplant und werden zusammen mit den Rollen entwickelt.

**Wie verlasse ich einen Verein?**\
Im Profil unter „Meine Vereine“. Der letzte Besitzer kann nicht austreten.

**Kann hopps Verbände mit Untergliederungen abbilden?**\
Ja. Ein Verband fasst mehrere Vereine oder Gruppen zusammen. Das Verbandsmanagement legt Untergliederungen selbst an, hat dort Besitzer-Rechte und kann Kategorien als Vorgabe für alle festlegen. Die Untergliederungen dürfen vorgegebene Kategorien ausblenden, aber nicht löschen. Ob sie eigene ergänzen dürfen, legt der Verband fest.

**Wie wird ein Verband eingerichtet?**\
Verbände legt das hopps-Team an. Interessierte Verbände schreiben an info@hopps.app.

**Kann das hopps-Team in meinen Verein schauen?**\
Für den Support kann das Betreiber-Team Vereine öffnen. Jeder solche Zugriff wird protokolliert, und Änderungen werden im Verlauf als Support-Zugriff vermerkt.

## Datenschutz, Hosting und Sicherheit

**Wo liegen meine Daten?**

| Daten | Anbieter | Ort |
| --- | --- | --- |
| Anwendung, Datenbank, Login | Hetzner | Deutschland |
| Belegdateien, Importe, Logos | DigitalOcean Spaces | Frankfurt (EU) |
| KI-Auslesung (Texterkennung und Extraktion) | Microsoft Azure | West Europe (EU) |
| System-E-Mails | ALL-INKL.COM | Deutschland |

**Werden meine Belege an OpenAI oder in die USA geschickt?** Nein. Die KI läuft in einer eigenen Azure-Umgebung in der EU, Speicherung und Verarbeitung bleiben in der EU-Datenzone. Wer das nicht möchte, schaltet die KI-Auslesung ab.

**Gibt es einen Auftragsverarbeitungsvertrag (AVV)?**\
Der AVV wird gerade fertiggestellt. Vereine, die ihn brauchen, schreiben an info@hopps.app.

**Ist hopps DSGVO-konform und für die Schweiz (nDSG) geeignet?** Die Daten liegen in Deutschland und der EU, die aus Schweizer Sicht als angemessen gelten. Mit den Dienstleistern bestehen Verträge zur Auftragsverarbeitung. Wer ganz sichergehen will, schaltet die KI ab oder betreibt hopps selbst. Detailfragen gehen an info@hopps.app.

**Kann ich hopps selbst betreiben?**\
Ja. hopps lässt sich per Docker Compose oder Helm-Chart auf eigener Infrastruktur betreiben, auch nur für einen Verein. Für die KI-Auslesung braucht man dann eigene Azure-Zugänge, ohne KI geht es auch. Die Anleitung steht im GitHub-Repository.

**Kann ich mich über unseren bestehenden Login anmelden (SSO)?** Beim Selbst-Hosting lässt sich ein externer Login-Anbieter per OpenID Connect anbinden. Für hopps.cloud bitte beim Team nachfragen.

**Gibt es Zwei-Faktor-Anmeldung?**\
Ja, im Profil über das Konto beim Anmeldedienst einrichtbar.

**Wie lange werden Belege aufbewahrt?**\
Belege bleiben gespeichert, bis jemand sie löscht. Eine automatische Aufbewahrung über die gesetzliche Frist von 10 Jahren mit Löschschutz gibt es noch nicht. Bis dahin Belege zusätzlich außerhalb von hopps archivieren.

## Was als Nächstes kommt

Hoppler nennt hier keine Termine und verweist auf [hopps.app/roadmap](https://hopps.app/roadmap). Die Reihenfolge priorisiert das Team nach den Rückmeldungen der Vereine.

| Thema | Stand |
| --- | --- |
| E-Rechnungen schreiben | als Nächstes geplant |
| Kassenbuch (Barkasse) | als Nächstes geplant, in Arbeit |
| Export aller Berichte samt Belegen | in Arbeit |
| Berechtigungen pro Bommel | geplant |
| Vier-Augen-Freigabe | geplant |
| Budgets pro Bommel | geplant |
| Spendenquittungen | geplant |
| Vereins-Kontenrahmen (Orientierung am SKR 42), EÜR, Buchungsjournal, Summen- und Saldenliste | auf der Liste, ohne Termin |
| DATEV-Export, ELSTER, Umsatzsteuervoranmeldung | auf der Liste, ohne Termin |
| Mahnwesen, offene Posten | auf der Liste, ohne Termin |
| Festschreibung gebuchter Belege (GoBD), Löschschutz | auf der Liste, ohne Termin |
| Automatischer Kontoabruf (Onlinebanking-Schnittstelle) | auf der Liste, ohne Termin |
| Eigene App in den App-Stores | in Entwicklung, ohne Termin |
| Bilanz und GuV (doppelte Buchführung) | aktuell nicht in Planung |

Wünsche zu diesen Punkten nimmt Hoppler auf und fragt, wie wichtig sie für den Verein sind.

## Offen fürs Team

Diese Punkte sind widersprüchlich oder unbelegt. Bis sie geklärt sind, verweist Hoppler dazu an info@hopps.app.

- [ ] **Auslagen mit Auszahlungskonto:** Die Roadmap meldet „Auslagen per Link“ als erledigt, mit Auszahlungskonto. Im Code gibt es am Upload-Link nur Name, Kommentar und „privat bezahlt“, kein Auszahlungskonto.
- [ ] **AVV:** Ist der AVV fertig und kann er an Vereine verschickt werden?
- [ ] **Preismodell:** Gilt weiter „aktuell kostenlos, für kleine Vereine soll es kostenlos bleiben“?
- [ ] **Festschreibung:** Die Festschreibung wurde einem Verein für Ende 2026 angekündigt, ist im Code aber zurückgestellt (Issue #960). Neuer Stand?
- [ ] **Kontenrahmen:** Interne Roadmap und Glossar im Repo nennen noch SKR 49. Auf SKR 42 umstellen?
- [ ] **SSO auf hopps.cloud:** Ist ein externer Login für SaaS-Vereine möglich?
- [ ] **Wissensdatenbank im Repo veraltet (Stand 17.9.):** Sprachen (Französisch und Italienisch fehlen dort), CHF-Status und Änderungsprotokoll (dort „nur Audit-Felder“, im Code gibt es ein Audit-Log) nachziehen.
- [ ] **Belegstatus:** Stimmen die Bedeutungen von „Prüfen“, „Verknüpft“ und „Gebucht“ so, wie sie oben stehen?

# Funktionsumfang (Feature-Katalog)

_Stand: 2026-09-17 · Basis: Code-Analyse auf `feat/single-tenant-mode` (= `main` + Single-Tenant-Modus)_

Status-Skala siehe [README.md](README.md). Pfade relativ zu
`backend/app.hopps.org/src/main/java/app/hopps/` (= **BE**) bzw. `frontend/spa/src/` (= **SPA**).

> Bei Aussagen, die für eine Antwort entscheidend sind, den Beleg kurz im Code gegenprüfen –
> der Code entwickelt sich schneller als diese Datei.

---

## 1. Organisation & Struktur (Bommel-Baum)

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Organisation registrieren / Stammdaten | ✅ | Name, Slug, Typ, Adresse, Website, Logo | BE `organization/`, SPA `/register`, `/admin/ngo-details` |
| Rechtsformen | 🟡 | Stand 2026-10-04: in Deutschland e.V., gGmbH, Stiftung, eG, gUG; in allen anderen Ländern Verein, gemeinnützige GmbH, Stiftung, Genossenschaft; jeweils + `ANDERE`. Registrierung nur für Länder des Euroraums sowie CH/LI, die Buchungswährung ergibt sich aus dem Land | BE `organization/domain/OrganizationType`, `Currency`, SPA `lib/organizationTypes.ts` |
| Hierarchische Struktur (Abteilungen, Gruppen, Projekte, Anlässe) | ✅ | Beliebig tiefer Baum, anlegen/umbenennen/löschen, Emoji. Verschieben per Drag & Drop: auf ein anderes Bommel (darunter einordnen) oder neben ein Bommel (Reihenfolge der Geschwister ändern); Auf-/Zuklappen wird im Browser gemerkt (Stand 2026-12-26) | BE `bommel/`, `PUT /bommel/move/{id}/to/{newParentId}?position=`, Migration V1.0.63, SPA `/structure` |
| Verantwortliche Person pro Bommel | 🟡 | Ein `responsibleMember` – rein informativ, **keine Rechte** | BE `bommel/domain/Bommel.java` |
| Beschreibung, Zeitraum (Start/Ende) pro Bommel | ❌ / 💡 | Felder fehlen; kleine Erweiterung | – |
| Bommel abschliessen / archivieren (read-only) | ❌ / 💡 | Kein Status am Bommel. Nur Transaktionen haben `DRAFT`/`CONFIRMED` | BE `transaction/` (`/confirm`, `/reopen`) |
| Vorlagen für Bommel/Anlässe | ❌ | – | – |

## 2. Belege (Quittungen, Rechnungen)

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Upload Foto/PDF (Web) | ✅ | PNG, JPEG, PDF; Drag & Drop; Dedupe per Datei-Hash | BE `document/api/DocumentResource` `POST /documents`, SPA `/receipts/new` |
| KI-Auslesung (OCR) | ✅ | Azure Document Intelligence + Azure OpenAI (beide EU/West Europe): Betrag, Datum, Partner, Steuer … vorbefüllt | Service `app.hopps.az-document-ai` (Stand 2026-09-28) |
| E-Rechnung ZUGFeRD auslesen | ✅ | XML aus PDF | Service `app.hopps.zugferd` |
| KI-Analyse abschaltbar | ✅ | Pro Organisation (`autoAnalyzeDocuments`) oder pro Upload (`?analyze=false`) | BE `organization/domain/Organization` |
| Prüfen/Bestätigen-Workflow | ✅ | Status `UPLOADED → ANALYZING → ANALYZED → CONFIRMED` / `FAILED`, Live-Updates per WebSocket (Stand 2026-12-02: nur angemeldet, nur Änderungen der eigenen Organisation) | BE `document/domain/DocumentStatus`, `/ws/documents` |
| Beleg bearbeiten (Betrag, Kategorie, Bommel, Tags, Steuer, Fälligkeit) | ✅ | Besitzer, Admin und Kassier:in; Leser nur lesend (Stand 2026-11-24) | `PATCH /documents/{id}`, `PATCH /transactions/{id}` |
| Beleg löschen | ✅ | **Hartes Löschen** inkl. Datei – kein Papierkorb; nur Besitzer, Admin und Kassier:in (Stand 2026-11-24) | `DELETE /documents/{id}` |
| Beleg-Detailansicht mit Vorschau | ✅ | Nach dem Buchen führt „Weiter zum nächsten Beleg“ zum nächsten ungeprüften Beleg, beim letzten schließt „Abschließen“ die Prüfung (Stand 2026-11-01) | SPA `BelegeView` ReviewDrawer, `GET /documents/{id}/file` |
| „Privat bezahlt" (Auslage) markieren | ✅ | Boolean `privatelyPaid`, filterbar | BE `document/domain/Document`, `GET /transactions?privatelyPaid=true` |
| Auslagen-Erstattung (Empfänger, IBAN, Auszahlungsstatus) | ❌ / 💡 | Nur das Flag oben; keine Person/IBAN/Status/Summe pro Person | – |
| Beleg auf mehrere Kategorien/Beträge aufteilen | ✅ | Beleg wird in mehrere Transaktionen geteilt (je Teil Betrag, Bommel, Kategoriewerte); Entwurf oder direkt erstellen, Teilsumme darf unter dem Belegbetrag liegen (Privatanteil); Bankabgleich je Teil; zahlt ein Umsatz den ganzen Beleg, werden alle Teile mit ihm verknüpft, auch wenn der Beleg erst danach geteilt wird (Stand 2026-10-31) | BE `PUT /documents/{id}/transactions`, SPA `Receipts/Split/SplitDrawer` |
| Upload ohne Konto (Gast, z. B. per Link) | ✅ | Pro Bommel ein Upload-Link (zufälliges Token, kopieren, QR-Code, optional Ablaufdatum, neu erzeugen/widerrufen). Die Upload-Seite braucht kein Konto: Foto oder Datei (PNG/JPEG/PDF, mehrere; am Desktop auch per Drag & Drop), Pflichtfeld Name, optional Kommentar und „privat bezahlt“. Beleg landet beim Bommel, läuft durch die normale KI-Analyse, `uploadedBy` = Name, in der Belegliste als Link-Upload markiert. Dateityp serverseitig geprüft, Rate-Limit pro Link und Client (Stand 2026-11-04) | BE `uploadlink/`, `POST /upload-links/{bommelId}`, `POST /public/upload-links/{token}`, SPA `/upload/:token`, `views/Bommel/components/UploadLinkSection` |
| Belege per WhatsApp | 🟡 | Standardmäßig aus und unsichtbar, Betreiber schalten es mit `HOPPS_WHATSAPP_ENABLED=true` ein. Wer die Buchhaltung bearbeiten darf, lädt im Bommel eine Person mit Name und WhatsApp-Nummer ein; hopps schickt die Einladung per WhatsApp (Template mit „Annehmen“/„Ablehnen“). Nach dem Annehmen landen geschickte Fotos/PDFs der Nummer als Beleg im Bommel (Kanal WhatsApp, `uploadedBy` = eingegebener Name) und laufen durch die normale Analyse. Liste pro Bommel mit Status (eingeladen, verbunden, abgelehnt, abgelaufen), erneut senden, entfernen; Rollen mit reinem Lesezugriff sehen die Liste nur; Nummern nur maskiert sichtbar. Eine Nummer ist mit höchstens einem Bommel verbunden, STOP trennt per Chat. Freitext-Fragen beantwortet ein KI-Assistent (Azure OpenAI EU). Noch nicht produktiv: WhatsApp-Business-Nummer, freigegebenes Template, Deployment, Meta als Sub-Dienstleister und Opt-in-Frage offen (Stand 2027-01-01, #947) | Service `app.hopps.chatbot`, BE `whatsapp/`, `/whatsapp-contacts/{bommelId}`, `/internal/whatsapp/*`, SPA `views/Bommel/components/WhatsAppInviteSection` |
| „Meine Belege"-Ansicht für Einreichende | ❌ | Belege werden organisationsweit gelistet | BE `document/repository/DocumentRepository` |

## 3. Kategorien

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Kategoriegruppen mit Werten | ✅ | Pro Organisation frei definierbar, Pflichtfeld-Option | BE `/category-groups`, SPA `/admin/categories` |
| Zweistufige Kategorien | ✅ | Kategorien lassen sich einer Oberkategorie derselben Gruppe unterordnen (max. zwei Ebenen). Pro Oberkategorie einstellbar: direkt buchbar oder reine Sammlung. Auswertungen summieren je Oberkategorie mit Aufklappen, der Transaktionsfilter schließt Unterkategorien ein (Stand 2026-11-01) | BE `category/`, Migration `V1.0.41__category_hierarchy.sql`, SPA `CategoryGroups/CategoryValueList` |
| Kategorien ausblenden | ✅ | Ausgeblendete Kategorien sind für neue Buchungen nicht wählbar, bestehende Buchungen bleiben speicherbar und in Auswertungen; eine ausgeblendete Oberkategorie blendet ihre Unterkategorien mit aus (Stand 2026-11-01) | `PUT /category-groups/{id}/values/{valueId}` |
| Kategoriegruppen exportieren/importieren | ✅ | Export als Datei mit Hierarchie und Einstellungen, ohne Bommel-Zuordnung. Der Import legt die Gruppe an, erneuter Import derselben Vorgabe ergänzt nur neue Kategorien. Kategorien pflegen, auch per Import, Besitzer und Admins; Kassier:in und Leser verwenden sie nur auf Belegen und Buchungen. Was als Vorgabe gilt, legen die Besitzer fest (siehe unten) (Stand 2026-12-02) | `GET /category-groups/{id}/export`, `POST /category-groups/import` |
| Kategorien Bommeln zuordnen (mit Vererbung) | ✅ | Zuordnung vererbt sich auf Unter-Bommel | Migration `V1.0.22__category_groups.sql` |
| Kategorie-Vorlagen (zum Kopieren) | ✅ | Hopps pflegt Vorlagen (Gruppenname, Kategorien, Pflichtfeld) zentral im Admin-Bereich. Ein neuer Verein wählt auf der leeren Kategorien-Seite eine Vorlage, später jederzeit über „Aus Vorlage übernehmen“ im Gruppen-Dialog. Die Vorlage befüllt den Dialog, Bommel wählt der Verein selbst, danach ist die Gruppe frei änderbar (Stand 2026-10-01) | BE `template/`, `GET /category-groups/templates[/{id}]`, Admin `/templates`, SPA `components/CategoryGroups/CategoryGroupSetup.tsx` |
| Kategorie-Vorgaben im Verein | ✅ | Besitzer legen eine Kategoriegruppe als Vorgabe fest und bestimmen, welche Kategorien darin vorgegeben sind. Vorgegebene Kategorien lassen sich ausblenden, aber nicht löschen oder verschieben; Name, Pflichtfeld und Bommel der Gruppe ändern nur Besitzer. Eine Erweiterungsregel bestimmt, was Admins hinzufügen dürfen: nichts, nur Unterkategorien unter den Oberkategorien oder auch eigene Oberkategorien. Gesperrte Aktionen bleiben sichtbar und nennen den Grund (Stand 2026-12-02) | `PUT /category-groups/{id}/preset`, `PUT /category-groups/{id}/values/{valueId}/preset`, Berechtigung `MANAGE_CATEGORY_PRESETS`, Migration V1.0.52, SPA `components/CategoryGroups/presetRules.ts` |
| Kategorie-Vorgaben eines Verbands | ✅ | Das Verbandsmanagement legt unter „Kategorien-Vorgaben“ (`/verband/:slug/vorgaben`) Kategoriegruppen mit Pflichtfeld-Option und Erweiterungsregel an. Jede Organisation darunter, auch über Unterverbände, erhält sie als Gruppe für die ganze Organisation mit dem Hinweis „Vorgabe von {Verband}“; dort lassen sich Kategorien nur ausblenden und im Rahmen der Regel ergänzen. Änderungen gelten sofort in allen Organisationen; neu zugeordnete Organisationen erhalten die Vorgaben, ausscheidende behalten sie als eigene Gruppen. Unterverbände ergänzen Kategorien im Rahmen der Regel und können die Regel für ihre Organisationen nur verschärfen. Zurückgezogene Kategorien bleiben in den Organisationen ausgeblendet erhalten, Buchungen behalten ihre Werte. Wird eine Vorgabe zur Pflicht, nennt eine Rückfrage die bestätigten Transaktionen, die dafür auf Entwurf zurückgesetzt werden. Exportierte Kategoriegruppen lassen sich auch auf Verbandsebene als Vorgabe importieren; stammt die Datei von einer Vorgabe, die dort schon gilt (auch exportiert aus der Kopie eines Vereins), werden nur neue Kategorien ergänzt (Stand 2026-12-11) | `/verbaende/{slug}/category-groups`, `POST /verbaende/{slug}/category-groups/import`, BE `verband/service/VerbandPresetService.java`, Migration V1.0.53, SPA `components/views/Verband/VerbandPresetsView.tsx` |
| Kontenrahmen (SKR49, Kontenplan) | ❌ | Siehe [04-roadmap.md](04-roadmap.md) | – |

## 4. Transaktionen, Bank & Buchhaltung

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Transaktionen (Einnahmen/Ausgaben) | ✅ | Mit/ohne Beleg, Status `DRAFT`/`CONFIRMED` | BE `transaction/`, SPA `/transactions` |
| Sphären (ideeller Bereich, Zweckbetrieb …) | ✅ | Deutsches Gemeinnützigkeitsrecht | BE `TransactionArea` |
| Bank-Import CSV mit Schema-Editor | ✅ | Delimiter, Encoding, Formate konfigurierbar | BE `bankimport/`, SPA `/bank-accounts`, `/bank-schemas` |
| Bank-Import Vorlagen (automatische Erkennung) | ✅ | Sparkasse (MT940, CAMT.052 v2/v8), Volksbanken / Raiffeisenbanken Umsatz-CSV (18 Spalten, Atruvia-Banken inkl. Deutsche Skatbank), Commerzbank Umsatz-CSV (11 Spalten) | BE `SystemTemplateService`, `SchemaDetectionService` (Stand 2026-11-20) |
| Bank-Import MT940 | ✅ | – | BE `bankimport/` |
| PayPal-Konto und PayPal-Import | ✅ | Stand 2026-11-13: Konto-Art „PayPal“ (ohne IBAN, erkennbar an der PayPal-E-Mail). Der PayPal-Aktivitätenexport (CSV, deutsche Spaltennamen) wird automatisch erkannt, kein Schema nötig. Aufladungen vom und Abbuchungen auf das Bankkonto werden als „Umbuchung“ markiert (kein Beleg nötig, Saldo stimmt mit PayPal überein), Entgelte werden eigene Umsätze, Zahlungen in Fremdwährung werden über ihre Umrechnung in die Kontowährung gebucht. Englischer Export noch nicht unterstützt; Guthaben in Fremdwährung ohne Umrechnung wird gemeldet, nicht importiert | BE `bankimport/parser/PaypalCsvParser.java`, `PaypalImportService`, SPA `BankAccountDrawer`, `ImportWizard` |
| Kreditkarten-Import Pleo | ✅ | Kontotyp „Pleo“ (ohne IBAN), gewählt im ersten Schritt von „Bank/Kasse/PayPal hinzufügen“ (neben Bankkonto und PayPal; Kasse steht dort als „Demnächst“). Der Ausgaben-Export von Pleo (CSV) legt je Ausgabe eine Bewegung samt verknüpftem Buchungsentwurf an (Datum, Betrag, Händler, Notiz als Name, Bommel des Kontos); bereits importierte Ausgaben (Expense ID) werden übersprungen. Die Spalte „Category“ wird in eine vorher importierte Kategoriegruppe übernommen, wenn sie für den Bommel des Kontos gilt. Belege einzeln oder als ZIP werden über die Belegnummer im Dateinamen zugeordnet (`2600016.pdf`, mehrere: `2600009a/b.pdf`); mehrere Dateien einer Ausgabe werden zu einem PDF-Beleg zusammengeführt. Jede Buchung wird von Hand bestätigt; Zurücknehmen des Imports entfernt die unbestätigten Entwürfe samt Belegen (Stand 2026-11-20) | BE `bankimport/service/PleoImportService`, `POST /bankaccounts/{id}/pleo/import`, `/pleo/receipts`, SPA `BankAccounts/PleoImportDialog` |
| Währungsprüfung beim Import | ✅ | Vor dem Import (Stand 2026-10-04): Beträge in anderer Währung als das Konto (oder gemischte Währungen) werden abgelehnt. Keine Prüfung, ob die Datei zum Konto (IBAN) passt | BE `bankimport/service/ImportFileCheckService.java`, SPA `BankAccounts/ImportWizard.tsx` |
| Abgleich Bank ↔ Belege (inkl. Teilbeträge) | ✅ | Manuell; Auto-Matching erst Gerüst. Beim Öffnen eines Kontoumsatzes werden bis zu drei passende offene Transaktionen (nach offenem Betrag und Datum) vorgeschlagen und mit einem Klick verknüpft; die Suche findet offene Transaktionen auch über Betrag. Ab zwei Konten zeigt der Tab „Alle“ die Umsätze aller Konten, nach Status und Konto filterbar; mit einem Konto öffnet die Seite direkt dieses Konto. Gesetzte Filter bleiben gespeichert und blinken beim erneuten Öffnen kurz auf. Beleg direkt am Kontoumsatz hochladen: legt eine aus dem Umsatz vorausgefüllte Entwurfstransaktion an und verknüpft sie sofort; nach der Analyse übernimmt sie Steuer und Belegname, solange unverändert; mehrere Belege pro Umsatz möglich | BE `BankTransactionMatch`, `BankTransactionReceiptService`, SPA `BankAccounts/useMatchCandidates` (Stand 2026-10-30) |
| Bankkonto löschen / archivieren | ✅ | Unbenutzte Konten (keine Importe, keine Umsätze) lassen sich endgültig löschen. Konten mit Daten, aber ohne zugeordnete Umsätze lassen sich archivieren: sie verschwinden samt offener Umsätze aus den Arbeitslisten und sind wiederherstellbar. Konten mit zugeordneten Umsätzen bleiben bestehen (Stand 2026-10-31) | BE `BankAccountService.delete`, SPA `BankAccountDrawer` |
| Import löschen | ✅ | Ein Import lässt sich nur löschen, solange keiner seiner Umsätze zugeordnet oder ignoriert ist; sonst zuerst die Verknüpfungen lösen (Stand 2026-10-30). Beim Pleo-Import werden die eigenen unbestätigten Entwürfe mitgelöscht (Stand 2026-11-20) | BE `BankImportService.rollback`, SPA `KontenView` |
| Doppelte Kontoauszüge verhindern | ✅ | Eine IBAN gehört zu genau einem Konto, auch archivierte zählen; eine bereits in ein anderes Konto importierte identische Datei wird abgelehnt. Die IBAN ist seit 2026-11-20 optional (Stand 2026-11-20) | BE `BankAccountService`, `BankImportService.enqueueImport` |
| Automatischer Kontoabruf (FinTS/EBICS) | ❌ | – | – |
| Doppelte Buchführung / EÜR / Jahresabschluss | ❌ | Siehe [04-roadmap.md](04-roadmap.md) | – |
| Kassenbuch (Bargeld) | ❌ | – | – |

## 5. Budget & Freigaben

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Budget / Haushaltsplan pro Bommel oder Kategorie | ❌ / 💡 | Kein Budget-Modell; Soll/Ist-Vergleich fehlt | – |
| Freigabe-Workflows (4-Augen, Budget-/Auslagen-Bewilligung) | ❌ | Nur Audit-Felder `uploadedBy`/`reviewedBy` | BE `document/domain/Document` |

## 6. Auswertungen & Export

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Einnahmen/Ausgaben/Saldo pro Organisation & Bommel (rekursiv) | ✅ | Auf der Bommel-Seite nach Zeitraum filterbar: ein Jahr (Standard: laufendes Jahr), alle Jahre oder ein freier Zeitraum, z. B. ein Geschäftsjahr; gezählt wird nach Transaktionsdatum. Offene Transaktionen und Belege im Detailbereich bleiben ungefiltert (Stand 2026-11-01) | BE `statistics/` (`startDate`/`endDate`), `GET /statistics/bommels/{id}`, SPA `views/Bommel/components/PeriodField` |
| Summen pro Kategorie, filterbar nach Bommel & Zeitraum | ✅ | – | `GET /category-groups/{id}/report`, SPA `/reports` |
| CSV-Export der Kategorie-Auswertung | 🟡 | Clientseitig im Browser, nur Summen | SPA `components/views/ReportsView.tsx` (`exportCsv`) |
| Export aller Transaktionen (CSV) | ✅ | Clientseitig im Browser, alle Status, optional nach Zeitraum und Bommel inkl. Unterbommel eingeschränkt. Kein XLSX (Stand 2026-11-18) | SPA `components/views/TransactionenView.tsx` (`handleExport`), `components/Transactions/exportTransactions.ts` |
| Export Belegliste (CSV/Excel) | ❌ / 💡 | Keine Export-Endpoints | – |
| Export Belegdateien gesammelt (ZIP) | ❌ / 💡 | Nur Einzeldownload | `GET /documents/{id}/file` |
| DATEV-Export, PDF-Berichte | ❌ | Siehe [04-roadmap.md](04-roadmap.md) | – |

## 7. Benutzer, Rollen & Rechte

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Mitglieder per E-Mail einladen | ✅ | Einladung auf **Organisations**-Ebene mit Wahl der Rolle. Wer schon ein hopps-Konto hat (E-Mail ohne Groß-/Kleinschreibung verglichen), wird direkt aufgenommen und per Hinweis-Mail von hopps benachrichtigt; wer sich noch nie angemeldet hat, bekommt erneut die Einladung des Anmeldedienstes zum Passwort setzen (auch mit Authentik; ein dort schon genutztes Konto bekommt den Hinweis von hopps). Ist die Person schon Mitglied, folgt `409 ALREADY_MEMBER`. Die einladende Person erfährt sonst nicht, ob es ein Konto gab, auch nicht beim Korrigieren der Adresse. Je Mitglied zeigt die Liste den Einladungsstatus. Nicht angenommene Einladungen werden nach einer einstellbaren Frist gelöscht (Vorschlag 30 Tage, Art. 5 Abs. 1 lit. e DSGVO); danach lässt sich die Person einfach neu einladen. Eine offene Einladung korrigieren ändert nie ein bestehendes Konto (sonst Entfernen und neu einladen; `409 INVITATION_CHANGED`). Den Namen eines aktiven Mitglieds ändert im SaaS-Betrieb nur die Person selbst im Profil (`409 NAME_MANAGED_BY_PERSON`), im Einzelorganisations-Betrieb auch der Admin. Den Link zum Passwort setzen sieht der Admin nur im Einzelorganisations-Betrieb, sonst gilt die Einladung als fehlgeschlagen. Braucht den hopps-eigenen Mailer (Stand 2026-12-12) | `POST /organization/my/members`, BE `OrganizationMemberService`, `MembershipNotifier`, `member/service/InvitationRetention`, Migrationen V1.0.47/V1.0.48/V1.0.64, SPA `AddUserDialog.tsx` |
| Mitgliederliste mit Rolle & Status | ✅ | Spalte Rolle statt der früheren Freitext-Funktion (Stand 2026-11-18) | `GET /organization/{slug}/members`, BE `organization/api/dto/OrganizationMemberResponse.java` |
| Rollen Besitzer, Admin, Kassier:in, Leser | ✅ | Pro Organisation. Besitzer: alles inkl. Vereinsdaten, Kategorie-Vorgaben, Rollen und weiteren Besitzern; ein Verein hat einen oder mehrere. Admin: Buchhaltung bearbeiten, Kategorien pflegen (im Rahmen der Vorgaben), Mitglieder und Rollen verwalten (nicht die des Besitzers). Kassier:in: Buchhaltung bearbeiten und bestätigen. Leser: alles sehen, nichts ändern. Der Server prüft jede Anfrage, die Oberfläche blendet nicht erlaubte Aktionen aus. Bisher eingeladene Mitglieder sind Admin, neue Einladungen haben standardmäßig die Rolle Kassier:in. Die Rolle Kassenprüfung ist ausgeblendet (Stand 2026-12-02) | BE `member/domain/Role.java`, `shared/security/MemberPermissionCheckers.java` |
| Kassenprüfung: Buchungen prüfen und festschreiben | 🔜 | Zurückgestellt, Issue #960 | – |
| Mehrere Besitzer | ✅ | Besitzer können weitere Besitzer einladen oder ernennen und andere Besitzer zurückstufen oder entfernen. Admins können das nicht. Der letzte Besitzer bleibt, da niemand die eigene Rolle ändern oder sich selbst entfernen kann (Stand 2026-11-24) | `PUT /organization/my/members/{id}/role`, BE `OrganizationMemberService` |
| Mitgliedschaft in mehreren Organisationen mit Vereinswechsel | ✅ | Ein Konto kann Mitglied in mehreren Vereinen sein und einen weiteren Verein anlegen. Bei mehr als einer Mitgliedschaft erscheint in der Seitenleiste eine Vereinsauswahl; die Auswahl gilt pro Browser-Tab, jede Anfrage nennt den gewählten Verein im Pfad-Präfix `/v/{slug}` (z. B. `/v/mein-verein/transactions`). Rollen gelten pro Verein; ohne Mitgliedschaft im gewählten Verein `403` (Stand 2026-12-01) | `GET /member/me/organizations`, `PUT /member/me/current-organization`, BE `shared/security/OrganizationPathPrefix.java`, `shared/security/OrganizationResolver.java` |
| Verbände (Dachorganisationen) | ✅ | Ein Verband fasst Organisationen zusammen; eine Organisation gehört zu höchstens einem Verband. Das Verbandsmanagement hat in allen Organisationen darunter die Rechte von Besitzer:innen, ohne dort Mitglied zu sein (Stand 2026-12-03) | BE `verband/`, `GET /verbaende`, Migration V1.0.49–V1.0.51 |
| Verbandsmanagement (Manager:innen) | ✅ | Manager:innen werden per E-Mail ernannt und können entfernt werden; der letzte bleibt. In einer Organisation unter einem Verband ist die Rolle Besitzer nicht vergebbar, das Management übernimmt dessen Aufgaben. Die Organisation zeigt unter „Zugriff über Verband“, wer Zugang hat (Stand 2026-12-03) | `/verbaende/{slug}/managers`, `GET /organization/my/verband-access`, SPA `components/views/Verband/` |
| Verschachtelte Verbände (Unterverbände: Landes-, Bezirksverband …) | 🟡 | Im Backend vorhanden (ein Verband kann unter einem anderen hängen, Rechte vererben sich nach unten), in SPA und Admin-App aber vorerst ausgeblendet (Schalter `SUB_ASSOCIATIONS_ENABLED`) (Stand 2026-12-03) | `POST /verbaende/{slug}/verbaende`, `frontend/spa/src/lib/features.ts`, `frontend/admin/src/features/verbaende/features.ts` |
| Verbandsübersicht | ✅ | Eigene Seite `/verband/:slug` mit den Organisationen; der Verband erscheint im Organisationswechsel, auch ohne eigene Mitgliedschaft (Stand 2026-12-03) | SPA `/verband/:slug`, `OrganizationSwitcher` |
| Organisationen vom Verband aus anlegen | ✅ | Das Verbandsmanagement legt Organisationen unterhalb an und wird dort ohne Mitgliedschaft wirksam. Änderungen werden im Verlauf mit dem Verband als Handelndem vermerkt (`via_verband_id`) (Stand 2026-12-03) | `POST /verbaende/{slug}/organizations` |
| Verbände im Admin-Bereich | ✅ | Betreiber legen Verbände an, benennen und verschieben sie, ernennen Manager:innen und ordnen bestehende Organisationen zu oder lösen sie. Dabei werden bisherige Besitzer:innen zu Admins. Die Organisation zum Zuordnen wird über eine Suche nach Name oder Kurzname gewählt, die auch mit tausenden Organisationen schnell bleibt. Im Single-Tenant-Modus deaktiviert (Stand 2026-12-03) | `/admin/verbaende`, `GET /admin/organizations/without-verband`, Admin-App `/verbaende` |
| Rechte pro Bommel (z. B. nur eigener Anlass) | ❌ | `checkUserHasPermission()` ist ein TODO | BE `bommel/api/BommelResource.java` |
| Einladung / Direktlink zu einem Bommel | ❌ / 💡 | – | – |
| Mitglied entfernen, Rollen ändern (UI) | ✅ | Entfernen und Rollen ändern: Besitzer und Admin; die eigene Rolle ist nicht änderbar, die eines Besitzers nur durch einen anderen Besitzer. Wer aus dem letzten Verein entfernt wird und keinen Verband verwaltet, wird in hopps gelöscht, ebenso das Konto beim Anmeldedienst, wenn hopps es angelegt hat (Stand 2026-12-12) | `DELETE /organization/my/members/{id}`, `PUT /organization/my/members/{id}/role` |
| Verein selbst verlassen | ✅ | Im Profil unter „Meine Vereine“ mit Rolle je Verein und Bestätigungsdialog. Der letzte Besitzer kann nicht verlassen (`409 LAST_OWNER`). Wer den letzten Verein verlässt, wird in hopps gelöscht, ebenso das Konto beim Anmeldedienst, wenn hopps es angelegt hat; ein vorher bestehendes Konto (z. B. Single Sign-on) bleibt (Stand 2026-12-12) | `DELETE /member/me/organizations/{slug}`, SPA `components/Profile/MyOrganizationsSection.tsx` |
| Einstellungen: Sprache, Theme | ✅ | Im Browser gespeichert, erreichbar über das Benutzermenü (Stand 2026-11-18) | SPA `/settings` |
| Eigenes Profil: Name, Telefonnummer, Rolle und Berechtigungen | ✅ | E-Mail-Adresse nur lesbar (verwaltet beim Anmeldedienst); Passwort und Zwei-Faktor-Anmeldung über Links zum Konto beim Anmeldedienst (Stand 2026-11-18) | `GET/PUT /member/me`, SPA `/profile` |
| Eigenes Profil: IBAN/Auszahlungskonto | ❌ | – | – |
| SaaS-Administration (alle Organisationen, Impersonation) | ✅ | Nur Betreiber; im Single-Tenant-Modus deaktiviert | `frontend/admin`, BE `AdminOrganizationResource` |
| Support-Zugriff für Betreiber (Plattform-Admins) | ✅ | Konten mit der Realm-Rolle `admin` öffnen im Admin-Bereich über „Verein öffnen“ jede Organisation in der Anwendung (Einstiegslink `/v/{slug}`) und arbeiten dort unter der eigenen Anmeldung mit den Rechten von Besitzer:innen, ohne Mitglied zu sein. Anders als bei der Impersonation bleibt die eigene Anmeldung bestehen. In der Anwendung zeigt ein Banner „Support-Zugriff als Plattform-Admin“ auf jeder Seite, wo gearbeitet wird; der Link zurück in den Admin-Bereich erscheint, wenn dessen Adresse konfiguriert ist (`VITE_ADMIN_URL`). Plattform-Admins erscheinen nicht in der Mitgliederliste, sind nicht als Verantwortliche wählbar und erhalten keine Mails der Organisation; die Liste „Meine Vereine“ enthält nur die geöffnete Organisation, nie alle. Beim ersten Öffnen legt hopps für das Konto eine Person ohne Mitgliedschaft an (Name und E-Mail aus der Anmeldung); ein Konto ohne E-Mail-Adresse oder mit einer Adresse, die schon zu einer Person mit anderer Anmeldung gehört, wird mit einem Hinweis abgewiesen. Jedes Öffnen wird protokolliert (`support_access_audit`), Änderungen werden im Verlauf als Support-Zugriff vermerkt (`audit_log.via_platform_admin`). Der Zugriff ist dauerhaft an die Rolle gebunden (keine Freigabe durch die Organisation, keine zeitliche Begrenzung) und für die Organisation selbst nicht sichtbar. Ebenso öffnen Plattform-Admins über „Verband öffnen“ (Verbandsliste und Verbandsseite im Admin-Bereich) jeden Verband in der Anwendung (`/verband/{slug}`) und verwalten ihn wie seine Manager:innen, ohne dort eingetragen zu sein: Übersicht, Vereine und Unterverbände anlegen, Manager:innen benennen und entfernen, Kategorien-Vorgaben pflegen; die Verbandsübersicht zeigt dann das Support-Banner, „Meine Verbände“ wächst dadurch nicht, und die Benachrichtigung an neu benannte Manager:innen nennt niemanden als Absender:in. Auch dieses Öffnen wird in `support_access_audit` protokolliert. Nur im SaaS-Modus (Stand 2026-12-11) | BE `PlatformAdminAccess`, `OrganizationResolver`, `AccessService`, `AdminOrganizationResource`, `VerbandService`, `AdminVerbandResource`; `frontend/admin` `supportAccess.ts`; FE `SupportAccessBanner`, `organizationEntryLink.ts`, `VerbandView` |

## 8. Login & Identity

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Login mit E-Mail/Passwort (Keycloak) | ✅ | Eigenes Login-Theme | `frontend/keycloak-theme` |
| E-Mails von Keycloak im hopps-Layout | ✅ | Einladung (Passwort festlegen), „Passwort vergessen“ und E-Mail-Bestätigung als HTML und Text, Deutsch und Englisch; übrige Keycloak-Mails im selben Rahmen mit Standardtext. Realm braucht `emailTheme: hopps-login-theme` (Stand 12/2026) | `frontend/keycloak-theme/src/email` |
| Externer Identity-Provider via OIDC (SSO) | ✅ (Self-Hosting) / ❓ (SaaS) | Generischer OIDC-Broker per `.env` konfigurierbar, getestet mit Authentik; Button im Login-Theme | `infrastructure/hopps-app/EXTERNAL-IDP.md`, `hopps-realm.json` |
| Authentik ohne Admin-Rechte für hopps | ✅ (Self-Hosting) | Mit `AUTHENTIK_PROVISIONING=external` legt hopps in Authentik keine Konten an und löscht keine; Token optional und nur lesend. Einladungen verknüpfen das Konto, sonst die erste Anmeldung über die (verifizierte) E-Mail, danach über `sub`. Ersteinrichtung nur nach Anmeldung (Stand 2026-12-22) | `AuthentikSettings`, `AuthentikAccountLinker`, `infrastructure/hopps-app/README.md` |
| Rollen aus Authentik-Gruppen | ✅ (Self-Hosting, eine Organisation) | Je Rolle (Besitzer, Vorstand, Kassier:in, Leser:in) eine konfigurierbare Authentik-Gruppe; Rolle wird bei der Anmeldung gesetzt, geändert oder entzogen, in hopps dann nicht änderbar (`409 ROLE_FROM_IDENTITY_PROVIDER`). Mit mehreren Organisationen noch nicht (Stand 2026-12-22) | `AUTHENTIK_GROUP_*`, Migration V1.0.57 |
| Anbindung hitobito/MIDATA | 💡 | Nicht getestet; hitobito bietet OAuth2/OIDC → voraussichtlich Konfiguration. Voraussetzung: `email`-Claim (Principal) | `quarkus.oidc.token.principal-claim=email` |
| Neue SSO-Nutzer automatisch Organisation zuordnen | ❌ | SSO-Nutzer müssen als Mitglied eingeladen sein, sonst „Kein Zugriff" | BE `shared/tenancy` |

## 9. Sprachen, Währungen, Regionales

| Funktion                                                          | Status | Details | Beleg |
|-------------------------------------------------------------------|---|---|---|
| Deutsch, Englisch                                                 | ✅ | Web-App, Login, Admin | SPA `locales/de.json`, `en.json` |
| Ukrainisch                                                        | 🟡 | ca. ⅓ übersetzt | SPA `locales/uk.json` |
| Französisch, Italienisch                                          | ❌ / 💡 | Reine Übersetzungsarbeit (~1.260 Keys) + Realm-Locales; Keycloak bringt fr/it-Standardtexte mit | – |
| Währungsfeld an Beleg/Transaktion                                 | 🟡 | `currencyCode` wird gespeichert (KI-Extraktion) | BE `Document`, `Transaction` |
| Andere Währung als EUR (z. B. CHF) in der Oberfläche              | 🟡 | Stand 2026-10-04: Buchhaltungswährung pro Organisation wählbar (EUR oder CHF), gesperrt sobald Transaktionen oder Bankkonten existieren; alle Beträge werden in dieser Währung angezeigt. Bankkonten werden immer in der Währung der Organisation geführt: CH/LI-IBANs nur in CHF-Organisationen, alle anderen nur in EUR-Organisationen. Konten in Fremdwährung (z. B. Euro-Konto bei einer Schweizer Bank) werden noch nicht unterstützt, es gibt keine Umrechnung | BE `organization/domain/Currency.java`, `bankimport/service/IbanCurrencies.java`, SPA `hooks/use-currency.ts` |
| Länderspezifika ausserhalb DE (Rechtsf6ormen, Steuer, Kontenplan) | ❌ | Fachlich auf Deutschland ausgerichtet | – |

## 10. Mobile

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Web-App auf dem Smartphone | 🟡 | Mobile Navigation vorhanden; Upload über Browser inkl. Kamera-Dateiauswahl des Geräts; nicht durchgängig mobil optimiert ❓ | SPA `sidebar-navigation/mobile-sidebar.tsx` |
| Native App (iOS/Android) | 🔜 | Expo-App mit Kamera/Galerie/PDF-Auswahl & Keycloak-Login existiert, **Belege laufen aber noch über Mock-Daten** (nicht ans Backend angebunden), nicht in App-Stores ❓ | `frontend/mobile`, `contexts/DocumentContext.tsx` |
| Offline-Erfassung | ❌ | – | – |

## 11. Aufbewahrung, Nachvollziehbarkeit, Sicherheit

| Funktion | Status | Details | Beleg |
|---|---|---|---|
| Aufbewahrung 10 Jahre / Löschschutz | ❌ | Hartes Löschen, kein Soft-Delete, kein S3-Object-Lock | `DocumentResource.deleteDocument` |
| Löschfristen für personenbezogene Daten | 🟡 | Ein nächtlicher Job löscht die tägliche Nutzungszeit pro Person nach 90 Tagen und das Protokoll der Betreiber-Zugriffe (Impersonation, Support-Zugriff) nach 12 Monaten. Bank-Importdateien: beim Zurücknehmen eines Imports sofort gelöscht, bei fehlgeschlagenen Importen nach 30 Tagen, Dateien ohne Import nach einem Tag; Dateien erfolgreicher Importe bleiben erhalten. Nicht angenommene Einladungen laufen nach 30 Tagen ab, das ungenutzte Konto, das hopps dafür angelegt hat, wird gelöscht. Fristen per Umgebungsvariable einstellbar, leer = keine Löschung (Vorschlag in `.env.example` und Helm-Chart). Noch offen: gelöschte Organisationen (#976) (Stand 2026-12-12) | BE `shared/retention/RetentionJob`, `RetentionConfig`, `member/service/MemberActivityRetention`, `AdminAccessLogRetention`, `InvitationRetention`, `bankimport/service/FailedBankImportFileRetention`, `BankImportFileLeftoverCleanup`; ADR `architecture/hopps/adr/0001` |
| GoBD-Festschreibung / Änderungshistorie | ❌ | Nur Audit-Felder (`uploadedBy`, `reviewedBy`) | – |
| Mandantentrennung | ✅ | Jede Anfrage auf Organisation des Mitglieds beschränkt. Darüber hinaus erreichen nur das Verbandsmanagement die Organisationen seines Verbands und Betreiber über den protokollierten Support-Zugriff jede Organisation (siehe Abschnitt 7) | BE `shared/security`, `OrganizationContext` |
| Datenhaltung & Sub-Dienstleister | → | Siehe [03-technik-hosting-datenschutz.md](03-technik-hosting-datenschutz.md) | – |

---

## Die grossen Querschnitts-Lücken

Viele Einzelanforderungen hängen an wenigen fehlenden Grundbausteinen. Bei Antworten darauf verweisen:

1. **Rollen & Rechte** (Organisation + pro Bommel) → betrifft Kassier-Rollen, Einladungen pro Anlass, Bearbeiten/Löschen nur durch Berechtigte, Freigaben.
2. **Bommel als Anlass** (Beschreibung, Zeitraum, Status offen/abgeschlossen) → Anlässe/Lager, Abschluss, Aufbewahrung.
3. **Auslagen-/Erstattungsmodell** (Empfänger:in, IBAN, Status, Gast-Einreichung) → Spesen, Auszahlungslisten, Status für Einreichende.
4. **Öffentlicher Upload-Link pro Bommel** (Token) → Einreichen ohne Konto.
5. **Exporte** (Belegliste + ZIP, DATEV) und **Budget/Soll-Ist**.

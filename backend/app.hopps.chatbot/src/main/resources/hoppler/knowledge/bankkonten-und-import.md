---
title: Bankkonten anlegen und Kontoauszüge importieren
summary: Wie Konten für Bank, PayPal und Pleo angelegt werden, welche Banken automatisch erkannt werden, wie der CSV-Import läuft und was die Status der Kontoumsätze bedeuten.
topic: BANK_ACCOUNTS
updated: 2026-12-22
channels: [APP]
---

# Bankkonten und Kontoauszüge

Kontoumsätze sind der Nachweis, dass Geld geflossen ist. Sie werden als Datei importiert und danach Transaktionen zugeordnet. Einen automatischen Kontoabruf bei der Bank gibt es nicht.

## Konto anlegen

Unter „Konten“ auf „Bank/Kasse/PayPal hinzufügen“ klicken und die Art wählen:

- **Bankkonto:** Import per CSV-Kontoauszug.
- **PayPal:** Import des Aktivitätenexports. Aufladungen vom Bankkonto und Abbuchungen darauf werden als Umbuchung markiert und brauchen keinen Beleg. Gebühren werden eigene Umsätze. Der englische PayPal-Export wird noch nicht unterstützt.
- **Pleo:** Import des Ausgaben-Exports, die Belege kommen als ZIP-Datei dazu.
- **Kasse:** ist als „Demnächst“ markiert. Ein Kassenbuch ist in Arbeit.

Jede IBAN gehört zu genau einem Konto. Der Saldo am Konto bleibt 0,00 Euro, solange kein Eröffnungssaldo eingetragen ist.

## Kontoauszug importieren

Im Onlinebanking den Kontoauszug als CSV herunterladen und am Konto auf „Importieren“ klicken. Automatisch erkannt werden:

- Sparkasse: MT940 und CAMT.052
- Volks- und Raiffeisenbanken (inklusive Deutsche Skatbank): Umsatz-CSV
- Commerzbank: Umsatz-CSV
- PayPal und Pleo wie oben

Für alle anderen Banken legt man einmal ein Schema für die CSV-Datei fest. Danach läuft der Import wie bei den anderen. Die Meldung „Datei bereits importiert“ heißt: genau diese Datei ist schon drin.

## Kontoumsätze bearbeiten

Die Umsätze erscheinen unter dem Konto mit den Reitern Offen, Teilverknüpft, Zugeordnet und Ignoriert.

- **Offen:** noch keiner Transaktion zugeordnet. Mit „Zuordnen“ weiterarbeiten.
- **Teilverknüpft:** teilweise zugeordnet, den Rest zuordnen.
- **Zugeordnet:** vollständig zugeordnet.
- **Ignoriert:** bewusst ohne Buchung.

Wie Umsätze mit Belegen und Transaktionen verknüpft werden, steht im Artikel zu Transaktionen.

## Konto löschen

Unbenutzte Konten lassen sich löschen. Konten mit Daten, aber ohne zugeordnete Umsätze, lassen sich archivieren und wiederherstellen. Konten mit zugeordneten Umsätzen bleiben bestehen.

## Grenzen

Konten in Fremdwährung, etwa ein Euro-Konto bei einer Schweizer Bank, werden noch nicht unterstützt. Die Währung gilt einmal pro Verein.

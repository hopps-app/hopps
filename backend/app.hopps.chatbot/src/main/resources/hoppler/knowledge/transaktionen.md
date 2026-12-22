---
title: Transaktionen, Status und Bestätigen
summary: Was eine Transaktion ist, welche Status sie hat, wie Beleg und Kontoumsatz verknüpft werden, Teilzahlungen, Auslagen, Umsätze ohne Beleg und Korrekturen.
topic: TRANSACTIONS
updated: 2026-12-22
channels: [APP]
---

# Transaktionen

Eine Transaktion ist die eigentliche Buchung, also eine Einnahme oder Ausgabe. Sie entsteht aus einem Beleg, aus einem Kontoumsatz oder von Hand. Nur bestätigte Transaktionen zählen in den Berichten.

## Status

- **Entwurf:** angelegt, noch kein Kontoumsatz verknüpft. Nächster Schritt: Kontoumsatz verknüpfen.
- **Teilverknüpft:** die Kontoumsätze decken nur einen Teil, „Noch offen“ zeigt den Rest.
- **Verknüpft:** voll gedeckt, aber noch nicht bestätigt. Nächster Schritt: „Bestätigen“.
- **Bestätigt:** fertig, gesperrt, zählt in den Berichten.

## Regeln zum Bestätigen

Eine Transaktion lässt sich erst bestätigen, wenn alle Pflicht-Kategorien gesetzt sind und die Kontoumsätze den vollen Betrag decken. Ein ausgegrauter Button zeigt beim Überfahren „Zum Bestätigen fehlt noch: …“ mit der Liste. Die Meldung „Deckung durch Banktransaktionen“ heißt: Es fehlt ein Umsatz, er ist noch nicht importiert, oder der Betrag am Beleg stimmt nicht.

## Beleg und Kontoumsatz verknüpfen

**Vom Beleg aus:** Im geöffneten Beleg unter „Zahlungsabgleich“ auf „Bankumsatz verknüpfen“ klicken. In der Liste „Offene Umsätze durchsuchen“ einen Umsatz wählen. Der „Teilbetrag“ ist vorbelegt. Dann „Verknüpfen“.

**Vom Konto aus:** Unter „Konten“ beim Umsatz auf „Zuordnen“ klicken, „Transaktion suchen“, die Transaktion wählen und „Verknüpfen“. Passende offene Buchungen schlägt hopps dabei vor, bis zu drei, und sie lassen sich mit einem Klick verknüpfen. Im selben Fenster lässt sich auch direkt ein Beleg zum Umsatz hochladen.

Danach „Transaktion bestätigen“ klicken. Der Button wird aktiv, sobald „Zugeordnet“ gleich „Betrag“ ist. Ein Umsatz, der schon vollständig zugeordnet ist, taucht in der Suche nicht mehr auf.

## Teilzahlungen

Eine Rechnung kann mehrere Umsätze haben, etwa Anzahlung und Restzahlung. Beide nacheinander verknüpfen. Dazwischen steht die Transaktion auf „Teilverknüpft“. Umgekehrt kann ein Umsatz mehrere Transaktionen decken, dann den Teilbetrag je Transaktion verknüpfen.

## Auslage und Erstattung

Jeden Bon als Beleg hochladen, prüfen, „Privat bezahlt“ einschalten und bestätigen. Kommt die Erstattungsüberweisung mit dem Kontoauszug, unter „Konten“ beim Umsatz auf „Zuordnen“, „Transaktion suchen“ und jede Auslage nacheinander verknüpfen. Der Teilbetrag entspricht jeweils dem Betrag der Auslage. Danach jede Transaktion bestätigen.

Bei eingeschaltetem „Privat bezahlt“ blendet die Belegansicht den Zahlungsabgleich aus, das Bestätigen verlangt aber trotzdem Deckung. Dann die Transaktion über „Erstellte Transaktion“ öffnen, dort ist „Bankumsatz verknüpfen“ vorhanden, oder den Weg über „Konten“ nehmen.

## Kontoumsatz ohne Beleg

Für Kontoführungsgebühren, Bareinzahlungen oder Zinsen unter „Konten“ beim Umsatz auf „Zuordnen“ klicken und unter „Keine passende Transaktion?“ „Ohne Beleg erstellen“ wählen. Richtung, Betrag, Datum und Bezeichnung kommen aus dem Umsatz. Bommel und Sphäre wählen und „Speichern & bestätigen“. Vorbelegt ist der zuletzt genutzte Bommel, Gebühren also meist auf „Verwaltung“ umstellen. Umsätze, die nichts zu buchen sind, mit „Ignorieren“ abhaken.

## Fehler korrigieren

- Entwurf: über „Bearbeiten“ in der Transaktion oder „Beleg bearbeiten“ im Beleg ändern.
- Bestätigte Transaktion: zuerst wieder öffnen, dann ändern und erneut bestätigen.
- Falsche Verknüpfung: beim Kontoumsatz unter „Zuordnen“ auf „Verknüpfung lösen“.

Die Währung (Euro oder Schweizer Franken) ist gesperrt, sobald es Transaktionen oder Bankkonten gibt.

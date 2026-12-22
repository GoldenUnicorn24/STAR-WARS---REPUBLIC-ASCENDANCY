# Erste Schritte · 0.8.0

**Test-APK installieren.** Datei auf dem Telefon öffnen und die Installation aus dieser Quelle erlauben. Sie heißt **Republic Ascendancy 0.8** und steht neben deiner bisherigen App. Deinstalliere die bisherige App nicht. Eigene Spielstände: in der alten App unter **Speicherstände** sichern, in der neuen importieren.

**In fünfzehn Minuten das Neue sehen:**

1. **Neues Spiel › Jedi-General.** Unter Begleitung eine Rolle wählen und beim Bild ein Gesicht aussuchen. Kampagne starten, Einführung überspringen.
2. **Kommando.** Der Stab steht im ersten Blick. Einen Verband öffnen und **Befehle** und **Verwaltung** ansehen.
3. **Zeit laufen lassen**, etwa vier Spieltage. Auf **Heute** erscheint ein Anliegen. Alle Wege lesen und einen wählen.
4. Auftrag begleiten, nachbesprechen, Ergebnis in der Akte des Anliegens ansehen.
5. **Kontakte.** Frei schreiben, zum Beispiel „erzähl mir von deinem Tag“, „Wer hätte Zeit für eine Patrouille?“ oder „Lass uns morgen Abend was kochen“.
6. Ein Raumgefecht führen und auf die Bewegung achten.
7. **Neues Spiel › Vordefinierte Geschichte › Corellia · Hafenarbeit.** Nach einigen Wochen bittet jemand um Hilfe, ganz ohne Militär.

## Hörprüfung

Bitte einmal mit Lautsprecher und einmal mit Kopfhörer, bei halber Lautstärke:

- [ ] Hauptmenü und **Heute**: Rauscht, brummt oder knackt etwas?
- [ ] **Einstellungen › Ton**: Unterscheiden sich Ruhig, Standard und Kino hörbar?
- [ ] Atmosphäre einschalten, Quartier öffnen: angenehm oder störend?
- [ ] Raumgefecht mit vielen Schiffen: Wird es zu laut oder matschig?
- [ ] Mitten im Gefecht zur Startseite des Telefons: Ist sofort Stille?
- [ ] Anruf oder Musik einer anderen App: Tritt das Spiel zurück?
- [ ] Kopfhörer abziehen, Bluetooth trennen: Läuft Ton über den Lautsprecher weiter?

## Bitte notieren

- **Gefecht:** Wo ruckelt es, und wie viele Schiffe waren es ungefähr?
- **Oberfläche:** Wo musstest du suchen? Ist ein Text abgeschnitten?
- **Figuren:** Welcher Satz wurde falsch verstanden? Am besten wörtlich kopieren.

## Reguläres Update

Diese Test-APK aktualisiert deine App **nicht**. Dafür brauchst du auf deinem eigenen Rechner die PKCS12-Datei der freigegebenen Basis und die signierte APK von Build 20. Danach:

1. Branch `claude/v0.8.0-galactic-immersion-premium` auschecken.
2. `scripts/build_private_release.py` nach dem [Release-Prozess](RELEASE_PROCESS.md) ausführen.
3. Mit `scripts/verify_upgrade_compatibility.py` prüfen, dass App-ID und Zertifikat übereinstimmen und die Buildnummer steigt.

Schlüssel und Passwort gehören weder in einen Chat noch in das Repository.

Rollen und erster Tag: [Anleitung 0.6.0](ANLEITUNG_V0.6.0.md) · Stabsauftrag: [Anleitung 0.7.0](ANLEITUNG_V0.7.0.md) · Flotte, Bau und Gefecht: [Spieltest](ANLEITUNG_FRIENDS_PLAYTEST.md)

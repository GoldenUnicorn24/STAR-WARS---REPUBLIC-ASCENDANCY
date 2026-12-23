# Erste Schritte · 1.0.0

**Test-APK installieren.** Datei auf dem Telefon öffnen und die Installation aus dieser Quelle erlauben. Sie heißt **Republic Ascendancy 1.0** und steht neben deiner bisherigen App. Deinstalliere die bisherige App nicht. Spielstände wandern nicht von selbst hinüber: In der alten App unter **Speicherstände** ausführen, in der neuen einlesen.

**Das Neue in einer halben Stunde:**

1. **Erster Tag.** Neues Spiel, Vordefinierte Geschichte, **Leutnant · Wachdienst**. Unter Begleitung **Gemeinsamer Dienst** wählen, Name, Geschlecht, Alter und Bild. Nach dem Start steht die Zuteilung auf **Heute**.
2. **Laufbahn.** Aufträge sorgfältig erledigen und ablegen. Auf **Person** zeigt **Nächster Schritt**, was zur Beförderung fehlt.
3. **Gespräch.** **Kontakte**, jemanden wählen und frei schreiben, etwa „Na, wie war deine Woche?“, „Was macht der Ausschuss gerade?“ oder „Wäre ein Angriff auf Umbara klug?“. Kein Satz löst ohne Bestätigung etwas aus.
4. **Raumgefecht.** Jedi-General: **Galaxis**, feindliches System, Kurs setzen. An Bord gehen nicht vergessen. Im Gefecht das Kamerasymbol antippen, dann mit dem Finger verschieben: Die Ansicht gehört wieder dir.
5. **Politik.** Neues Spiel, **Coruscant · Ausschussdienst**. **Kommando › Politik und Diplomatie**: Petition einbringen, zwei Mitglieder überzeugen, Abstimmung abwarten. Nach einem Monat steht die Folge in der Akte.
6. **Privat.** Einige Wochen spielen. Auf **Heute** kommen Einladungen, ein Termin, der mit dem Dienst zusammenfällt, oder ein Wiedersehen. Ablehnen ist immer möglich.
7. **Karte.** Ebenen öffnen, **Front** aus- und einschalten, zu einem System eine Notiz schreiben, einen Flug umkehren lassen.

## Hörprüfung

Bitte einmal mit Lautsprecher und einmal mit Kopfhörer, bei halber Lautstärke:

- [ ] Hauptmenü und **Heute**: Rauscht, brummt oder knackt etwas?
- [ ] Raumgefecht: Klingen Torpedos und startende Jäger wie Rauschen? Das sind die Töne mit dem höchsten Rauschanteil.
- [ ] Mitten im Gefecht zur Startseite des Telefons: Ist sofort Stille?
- [ ] Kopfhörer abziehen, Bluetooth trennen: Läuft Ton über den Lautsprecher weiter?

## Bitte notieren

- **Gefecht:** Wo ruckelt es, und wie viele Schiffe waren es ungefähr? Unter **Anzeige › Messwerte** stehen Bilder je Sekunde.
- **Politik und Geschichten:** Wo war unklar, warum etwas passiert ist?
- **Gespräche:** Welcher Satz wurde falsch verstanden? Am besten wörtlich kopieren.

## Reguläres Update

Diese Test-APK aktualisiert deine App **nicht**. Dafür brauchst du auf deinem eigenen Rechner die PKCS12-Datei der freigegebenen Basis und die signierte APK von Build 20. Schlüssel und Passwort bleiben auf deinem Rechner. Danach:

1. Branch `claude/v1.0.0-the-living-galaxy` auschecken.
2. `scripts/build_private_release.py` nach dem [Release-Prozess](RELEASE_PROCESS.md) ausführen.
3. Mit `scripts/verify_upgrade_compatibility.py` prüfen, dass App-ID und Zertifikat übereinstimmen und die Buildnummer steigt.
4. Mit `adb install -r` über die alte App installieren. Fehler beim Zertifikat: abbrechen, nicht deinstallieren.

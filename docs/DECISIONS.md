# Entscheidungen

- **Private Verteilung.** Android-Dateimanager und Paketinstaller sind der Updatepfad. Der Build erfordert das für die jeweilige private Installationsbasis dauerhaft festgelegte PKCS12. Leon hat für Build 20 eine neue Basis freigegeben, weil der frühere Kandidat nicht nutzbar war. Die frühere GitHub-Integration liegt für Regressionsprüfungen im Test-Quellbaum. Ein Dateiprüfer in der App war für diesen Updatepfad optional.
- **Archiv Version 1.** SQLite- und Spielstandschema bleiben bei 1 und 15. Das separate Sicherungsformat hält Slot-IDs, Originaldaten und Einstellungen fest. Die Vorschau bindet die Bestätigung an denselben Dateiinhalt. Vollständige Rücksicherungen benötigen ein leeres Spielstandsarchiv. JSON-Einzelimporte ergänzen bestehende Archive.
- **Spielinhalt.** Vorhandene Manifest-IDs, kanonische Kontakte, Kampagnen und Engine-Regeln bleiben die Referenz. Für v0.4.4 sind private Updates und Spielstandsicherung zuerst zu prüfen.
- **Begleitrolle (0.6.0).** Die Rolle wird nicht gespeichert, sondern aus dem Entwurf gelesen. So kann eine Karte nie etwas anderes versprechen, als die Kampagne beginnt. Rechte entstehen weiter nur aus echten Posten und Ausbildungsverhältnissen.
- **Dienstplan (0.6.0).** Gespeichert werden nur eigene Verabredungen. Reisen, Bau und Einsätze liest der Kalender aus der laufenden Welt. Spielstandformat 16 bleibt, das Feld ist optional.
- **Umgebungsklang (0.6.0).** Keine breitbandigen Rauschspuren als Dauerklang. `tools/audio/analyze_audio.py --check` setzt die Grenze in der CI durch. Atmosphäre ist nur bei neuen Installationen aus. Gespeicherte Regler ändert kein Update.
- **Quartierbilder (0.6.0).** Eigene 3D-Modelle aus `tools/art/render_quarters.py`, damit Herkunft und Rechte eindeutig sind.
- **Stabsauftrag (0.7.0).** Der Auftrag beobachtet nur, was mit dem Verband geschieht. Alle Schritte laufen als gewöhnliche Befehle im Namen der führenden Person, die dafür ein eigenes Mandat braucht.
- **Vorschläge der Offiziere (0.7.0).** Eine Nachricht bereitet den Befehl nur vor. Die Bestätigung prüft alle Regeln neu. Zurückhaltung gilt für den ganzen Stab, nicht je Person.
- **Gewahrsam (0.7.0).** Eine gefangene Person ist Verantwortung und keine Begleitung. Dienst und private Annäherung sind ausgeschlossen.
- **Anliegen (0.8.0).** Ein Anliegen rechnet nichts selbst. Es verweist auf einen Stabsauftrag, einen Termin oder eine Reise und liest deren Ergebnis. Nachrichten dazu halten dieselben Grenzen ein wie jede andere.
- **Gesichter (0.8.0).** Ein Gesicht wird einmal vergeben und bleibt. Bekannte Figuren bekommen nie ein Symbolgesicht.
- **Eigene Bilder (0.8.0).** Porträts und Szenen entstehen aus eigenen 3D-Szenen und dem CC0-Grundkörper von MakeHuman. Kein Bilddienst, keine fremden Vorlagen.
- **Ahsoka Tano ist 16 (0.8.0).** Die Quelle nennt 14. Im Spiel tut niemand unter 16 Dienst.
- **Tonvoreinstellungen (0.7.0).** Sie ändern nie die Gesamtlautstärke. Welche gerade gilt, liest das Spiel aus den Reglern.

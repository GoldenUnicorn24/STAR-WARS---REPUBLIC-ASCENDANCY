# Entscheidungen

- **Private Verteilung.** Android-Dateimanager und Paketinstaller sind der Updatepfad. Der Build erfordert das für die jeweilige private Installationsbasis dauerhaft festgelegte PKCS12. Leon hat für Build 20 eine neue Basis freigegeben, weil der frühere Kandidat nicht nutzbar war. Die frühere GitHub-Integration liegt für Regressionsprüfungen im Test-Quellbaum. Ein Dateiprüfer in der App war für diesen Updatepfad optional.
- **Archiv Version 1.** SQLite- und Spielstandschema bleiben bei 1 und 15. Das separate Sicherungsformat hält Slot-IDs, Originaldaten und Einstellungen fest. Die Vorschau bindet die Bestätigung an denselben Dateiinhalt. Vollständige Rücksicherungen benötigen ein leeres Spielstandsarchiv. JSON-Einzelimporte ergänzen bestehende Archive.
- **Spielinhalt.** Vorhandene Manifest-IDs, kanonische Kontakte, Kampagnen und Engine-Regeln bleiben die Referenz. Für v0.4.4 sind private Updates und Spielstandsicherung zuerst zu prüfen.

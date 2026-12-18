# QA-Matrix · ASCENDANCY 0.4.4

| Anforderung | Nachweis | Stand |
| --- | --- | --- |
| Grok-Basis und CI | Remote-HEAD `edeced4`, ausschließlich Dokumentänderung nach `95c07a0`. GitHub-API bestätigt Run `50392166290` mit `verify` und `emulator` erfolgreich. | Historischer Nachweis |
| Identität und Buildcode | `verify_release_identity.py --expected-version-name 0.4.4 --previous-version-code 19` bestätigt die Gradle-Daten. | Konfiguration geprüft. Verteilungshistorie offen. |
| Private signierte APK | `build_private_release.py --highest-distributed-code 19` in Cloud ohne Signing-Bindung. | Bricht mit `SIGNING BLOCKED` ab. |
| Zwei APKs auf identischer Signatur | Authentische Basis oder zwei legitime QA-Builds, `adb install -r`, Datenvergleich und Neustart. | UPGRADE BLOCKED. |
| Vollsicherung, Integrität, Rollback | `CampaignArchiveTest` prüft Slot-IDs, Einstellungen, Spieler- und NPC-Bilder, Neustart, Korruption und erneute Einspielung. | In Prüfung. |
| Format 14 und Alt-Fix­tures | `ReleaseMigrationTest` prüft Wiederaufnahmepfad und Recovery-Backups. | In Prüfung. |
| Debug, Release und Instrumentierung | Gradle mit vorhandenen Testaufgaben je Variante. | In Prüfung. |
| Striktes Asset-Gate | `python3 scripts/verify_assets.py` und `python3 verify_v03_art.py --source .` auf der Basis | 218 geprüft, 0 ausstehend, 203 Pflichtbilder vollständig. APK-Prüfung folgt. |
| Spieler-/NPC-Akte und Heute | Sichtbare Pronomen entfernt, Wiederholung des Ortsbilds für lokale Dienstangebote unterdrückt. | Emulator- und Accessibility-Abnahme offen. |
| Living Galaxy, Dienstplan, Kommando | Erweiterter NPC-Katalog, vollständige militärische und Jedi-Dienststrecken und neue Autorisierungsabnahme. | Weitere Meilensteine offen. |

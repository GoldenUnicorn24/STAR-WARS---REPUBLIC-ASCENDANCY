# QA-Matrix

Prüfungen und Stand für 1.5.0 stehen in [V1.5_IMPLEMENTATION_REPORT.md](V1.5_IMPLEMENTATION_REPORT.md#prüfungen), für 1.4.0 in [V1.4_IMPLEMENTATION_REPORT.md](V1.4_IMPLEMENTATION_REPORT.md#prüfungen).

Prüfungen und Stand für 1.3.1 stehen in [ASCENDANCY_AI_0.1_REPORT.md](ASCENDANCY_AI_0.1_REPORT.md#tests). Für 1.3.0 stehen sie in [V1.3_IMPLEMENTATION_REPORT.md](V1.3_IMPLEMENTATION_REPORT.md#prüfungen).

Prüfungen und Stand für 1.2.0 stehen in [V1.2_IMPLEMENTATION_REPORT.md](V1.2_IMPLEMENTATION_REPORT.md#prüfungen).

Die Matrix für 1.1.0 (V11-Q01 bis Q19) steht in [V1.1_TEST_REPORT.md](V1.1_TEST_REPORT.md#tore-v11-q01-bis-q19), alle Anforderungen in [V1.1_REQUIREMENTS_MATRIX.md](V1.1_REQUIREMENTS_MATRIX.md).

Die Matrix für 1.0.0 (Q01 bis Q32) steht in [V1.0_TEST_REPORT.md](V1.0_TEST_REPORT.md#matrix-q01-bis-q32), alle Anforderungen in [V1.0_REQUIREMENTS_MATRIX.md](V1.0_REQUIREMENTS_MATRIX.md).

Die Matrix für 0.8.0 (T01 bis T18) steht in [V0.8.0_PROGRESS.md](V0.8.0_PROGRESS.md#testmatrix).

Die Matrix für 0.7.0 (T01 bis T15) steht in [V0.7.0_PROGRESS.md](V0.7.0_PROGRESS.md#testmatrix).

Die Matrix für 0.6.0 mit CI-Läufen, Nachweisen und offenen Punkten steht in [V0.6.0_PROGRESS.md](V0.6.0_PROGRESS.md#abnahmematrix). Darunter der historische Stand von 0.4.4.

## ASCENDANCY 0.4.4

| Anforderung | Nachweis | Stand |
| --- | --- | --- |
| Grok-Basis und CI | Remote-HEAD `edeced4`, Dokumentänderung nach dem getesteten `95c07a0`. Run `50392166290` mit 430 Unit-Tests und 11 Instrumentation-Tests. | Historischer Nachweis aus den CI-Berichten. |
| Identität und Buildcode | `aapt2` und `apksigner` bestätigen Paket, Build 19 und Debug-Zertifikat der historischen APK. Leon bestätigt Build 19 als höchsten verteilten Build. | Build 20 für die neue private Basis. |
| Private signierte APK | `a65c903` gebaut, Launcher-Icon, API 26 bis Ziel-API 35, `apksigner` mit v2/v3, SHA-256 und striktes APK-Grafik-Gate. | Signiert und privat bereitgestellt. [Buildregister](PRIVATE_RELEASES.md) |
| Zwei APKs auf identischer Signatur | Build 20 und privater QA-Build 21 (`34912cb`) mit identischem Zertifikat und streng steigender Nummer. | Android-14-Upgrade, beide Negativtests, identische gespeicherte Daten nach Neustart, erneutes Offline-Speichern und Laden bestanden. [Abnahmebericht](qa/v0.4.4/PRIVATE_UPGRADE.md) |
| Vollsicherung, Integrität, Rollback | `CampaignArchiveTest` prüft Slot-IDs, Einstellungen, Spieler- und NPC-Bilder, Neustart, Korruption und erneute Einspielung. | 2/2 bestanden. |
| Format 14 und Alt-Fixtures | `ReleaseMigrationTest` prüft Wiederaufnahmepfad und Recovery-Backups. | 3/3 bestanden. |
| Release-Robolectric | Auf `edeced4` konnten beide beanstandeten Tests ihre Aktivität nicht starten. Test-Host ausschließlich im Robolectric-Quellteil registriert. | 11/11 fokussierte Release-Tests bestanden. |
| Debug, Release und Instrumentierung | Run `50405200831` auf `a65c903`. 411 Debug-Unit-Tests, 411 Release-Unit-Tests, 22 JVM-Simulationstests und 11 Instrumentation-Tests. | Jeweils 0 fehlgeschlagen und 0 übersprungen. `verify` und `emulator` erfolgreich. Debug-Lint 0 Fehler und 21 Warnungen. |
| Striktes Asset-Gate | `verify_assets.py` und `verify_v03_art.py` auf Quellbaum und in der signierten APK. | 218 WebPs geprüft, 0 ausstehend und sämtliche 203 Pflichtbilder vorhanden. |
| Heute, Spieler-/NPC-Akte und Grafik | Gerätebilder von `95c07a0` und `a65c903` bei 720 × 1600 Pixeln. Heute zeigt Kuat einmal. Pronomen sind aus den Personalakten entfernt. | 13 Screens im Vorher/Nachher-Satz und separate taktische Sichtprüfung. |
| Living Galaxy, Dienstplan, Kommando | Erweiterter NPC-Katalog, vollständige militärische und Jedi-Dienststrecken und neue Autorisierungsabnahme. | Weitere Meilensteine offen. |

[CI-Run 50405200831](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/50405200831) · [Taktische Grafikprüfung](qa/v0.4.4/TACTICAL_ASSET_REVIEW.md)

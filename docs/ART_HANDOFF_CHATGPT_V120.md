# Art-Handoff V1.1 -> V1.2 (23.12.2026)

13 eigenständige ImageGen-Motive gemäß V1.1-Art-Briefing; keine fremden Bildvorlagen. 298 vorhandene Asset-Einträge unverändert, jetzt 311. Neue Daten insgesamt 1.883.762 Bytes.

- scene.council-separatist, scene.council-neutral, scene.treaty, scene.tale-arc
- scene.home-room, scene.home-apartment, scene.home-house, scene.evening-out
- scene.tale-personal, scene.tale-signal, scene.convoy, scene.depot
- ship.freighter (transparente taktische Draufsicht)

Die zwölf Szenen sind 1600×900 WebP aus ca. 830×464 nativen Ausschnitten dreier vierteiliger Originalbilder hochskaliert; Frachter 1024×1024 WebP aus 1254×1254. Manifest und ART_INVENTORY.csv mit Herkunft, Abmessungen, Bytes und SHA-256 ergänzt. Dekodierung, eindeutige IDs/Pfade/Hashes, Alpha des Frachters, bestehender Asset-Lock und WebP-Header lokal geprüft.

Bereits vorhandene Szenenauflösung für Rats-/Story-/Wohnungsansichten verwendet die neuen IDs. Zusätzlich: BattleSprites/BattleCanvas unterscheiden Frachter-Zielgrafik und CR90 nur visuell; Kampfwerte unverändert. BattleBriefing zeigt Konvoi-/Depot-Illustrationen, PersonalQuartersView zeigt Essengehen bei Einladung/Erinnerung. ArtCatalogResolutionTest erweitert. Keine Änderungen an Spielständen, Signierung, APK-Verteilung, Versionsnummer oder Baseline-Assets.

Android-Compilation, Screenshots und Instrumentation der zusätzlichen Codepfade noch in CI beziehungsweise durch den nachfolgenden Entwicklungsauftrag prüfen. Kein lokaler Android-SDK/Gradle-Build verfügbar. Keine Aussage über Gerätefunktion bis diese Tests durchgeführt wurden. Die 24 fehlenden individuellen kanonischen Porträts sind nicht Bestandteil dieses 13-Asset-Auftrags.

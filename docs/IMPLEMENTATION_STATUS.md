# Implementierungsstand · V0.1.1 Premium Visual Experience

Arbeitsbranch `antigravity/v0.1.1-premium`, ausgehend von `codex/v0.1-foundation` (`4d218e9b7d37bdf4ca4a3f4011e00e4ba28b4c22`). Version `0.1.1` (`versionCode = 2`), unveränderte Application-ID `com.goldenunicorn24.republicascendancy`, volle Savegame-Kompatibilität zu Format 1 & 2 (`SaveCodec.VERSION = 2`, `SaveDatabase.VERSION = 1`).

## Done

- **Premium-Grafiken & Asset-Pipeline (16 geprüfte Laufzeit-WebPs · 1,57 MB gesamt):**
  - Cinematische Hauptmenü-Szene (`scene.orbital-dawn`, 1600×900 WebP): republikanischer Flottenverband (Venator mit Doppelbrücke, Arquitens, Eskorte) im Orbit über einer Kernwelt.
  - Vollständige Pilot-Batch-1-Schiffsklassen für alle drei aktiven V0.1-Klassen: `ship.venator`, `ship.arquitens`, `ship.pelta` jeweils in allen vier Varianten (`hero` 1600×900, transparentes `cutout` 1024×576 RGBA mit Chroma-Despill, `thumbnail` 512×288, orthografische Draufsicht `tactical` 512×512 RGBA).
  - Drei Kernwelten-Orbitalrenderings: `system.kuat` (mit Kuat-Drive-Yards-Orbitalwerftring), `system.vulpter` und `system.coruscant` (je 1600×900 WebP).
  - `ArtCatalog` & `Artwork` um einen speicherbegrenzten `LruCache` (max. 36 MB bzw. 1/8 Heap), `ContentScale.Fit` für transparente Cutouts/Taktik-Sprites und reduzierte-Bewegung-konformes Einblenden erweitert.
  - Vollständiges Manifest (`app/src/main/assets/art/manifest.json`) mit 32 Einträgen (16 `reviewed`, 16 ehrlich als `pending` geführte Batch-2-Einträge), SHA-256-Prüfsummen, Kontaktbögen (`docs/qa/contact-sheet-ships.png`, `docs/qa/contact-sheet-scenes-systems.png`) und bestandenem `scripts/verify_assets.py`.
- **RepublicOS 2.0 – Komplette UI-/UX-Überarbeitung:**
  - Zentrales Designsystem (`core/designsystem/RepublicOS.kt`, `Glyphs.kt`): OLED-Tiefschwarz (`#080B11`), abgestufte Dunkelblau-Ebenen (`#101620`, `#182231`, `#1F2D41`), tabellarische Zahlen (`tnum`), `StatusBadge`, `RepublicProgressBar`, `SegmentedTabs`, `RepublicSectionHeader`, `EmptyStatePanel`, erweiterte konsistente 24dp-Vektor-Icons ohne Emojis.
  - Adaptives App-Icon (`mipmap-anydpi-v26/ic_launcher.xml`, `ic_republic_bg.xml`, `ic_republic_fg.xml`) und dunkler Android-12+-Startbildschirm (`ic_republic.xml`) mit 8-strahligem republikanischem Marine-Emblem.
  - **Hauptmenü:** Vollflächige Flottenszene, kontrollierte Bildabdunklung ohne Kontrastfehler, eigenständiger `STAR WARS · REPUBLIC ASCENDANCY`-Schriftzug, Kampagnenvorschau-Karte bei aktivem Spielstand (Name, Datum, Schiffsanzahl, Credits), optional abschaltbare dezente Orbitalbewegung.
  - **Heute (Kommandozentrale):** Strategisches Lagebriefing mit realem System-Hero (`Kuat` bzw. `Vulpter` bei Störung), Dienstkonto-Telemetrie mit täglicher Zuteilung (`+360 Cr / +12 Leg. / +8 Trb.`), Flottenkarte mit freigestelltem 3D-Venator-Cutout & Transitfortschritt, Werftkarte mit Baufortschritt, HoloNet-Kurzmeldungen. Im Querformat zweispaltige Brücke.
  - **Galaxiskarte:** Mehrschichtiger Sternenhintergrund mit Parallax, dezente territoriale Einfluss-Halos, Sektorringe, leuchtende Hyperraumkorridore (gesperrte CIS-Routen gestrichelt), Flotten- und Werftmarker, Richtungs-Chevron im Transit, Krisen-Warnring um Vulpter, Zoom-LOD (Flugstunden ab 1,55×, Regionen ab 2,1×), Pinch-to-Zoom, Pan, Zentrieren-Button und freie Top-End-Steuerung ohne Überdeckung von Systemen.
  - **Flotten- & Schiffsakten:** Individuelle Schiffsakte mit 16:9-Hero, Rumpfintegritätsbalken, Kommandanten- & Verbandsverknüpfung, taktischer 2D-Draufsicht auf Gitter sowie ehrlich als „Noch nicht simuliert (Geplant ab V0.3)“ markierter Architekturvorschau für Schilde/Bewaffnung/Hangar/Besatzung/Antrieb. Verbandsakte mit freigestelltem Flaggschiff-Cutout, Zusammensetzungs-Zusammenfassung und echten 16:9-Schiffsvorschaubildern.
  - **Werften & Produktion:** Orbitalwerft Kuat mit Kuat-Ring-Hero, aktivem Baufortschritt, visuellem Schiffskatalog (Venator, Arquitens, Pelta) mit Erschwinglichkeits-Badges sowie transparenter Kosten-/Restbudget- und Defizitanzeige vor Bestätigung.
  - **HoloNet:** Individuelle reale Absender aus `world.people` (Arun Keth, Dara Tal, Ilyra Vey, Nolan Bex, Mira Oss, Sela Sarn), Militär-/Werft-/Versorgungs-Kategorien, Gelesen-/Ungelesen-Status (persistiert), Live-Suche und Direktlinks zu verknüpften Akten.
  - **Interaktiver Porträt-Import:** `PortraitImporter.decodeForCrop` & `encodeCrop` mit EXIF-Korrektur, verschiebbarem Ausschnitt, Pinch-to-Zoom + Zoom-Regler (`1,0×–3,5×`), Vorschau, EXIF-Entfernung und lokaler 512px-JPEG-Kompression; sowohl beim Charakterstart als auch nachträglich im Profil (Ändern/Entfernen) verfügbar.
  - **Navigation & Zeitsteuerung:** Vollbild-Detailseiten im Hochformat ohne verschachtelte Bottom Sheets; Master-Detail + Navigation Rail (86 dp) + kompakte Inline-Geschwindigkeitsleiste (`Pause | 1× | 5× | 20× | 100×`) im Querformat; dunkles RepublicOS-Snackbar-Theme; expliziter Animations-Schalter in den Einstellungen.
- **Untersuchung der P01-Instrumentierungstests & End-to-End-Verifikation:**
  - Ursachenanalyse dokumentiert (P01-Software-Emulator-Timeouts ohne KVM + realer `LazyColumn`-Scroll-Bug in `CampaignFlowTest.kt` + fehlende explizite `androidx.test:runner`-Abhängigkeit in `:core:data`).
  - `CampaignFlowTest.kt` mit `performScrollToNode` auf `campaign_list` behoben.
  - Neue Robolectric-Native-Graphics-Suite (`PremiumUiQaTest.kt` + `RepositoryAndPortraitTest.kt`) führt den vollständigen 14-Schritte-Spielablauf inkl. SQLite-Persistenz, Autosave-Rotation, Korruptionswiederherstellung, Porträtzuschnitt, 100×-Zeitbeschleunigung, Hochformat (360 dp), Querformat (840 dp) und 1,35× Schriftgröße aus und erzeugt 15 echte gerenderte QA-Screenshots.

## Partial

- **Physische Geräte- / Hardware-Emulator-Abnahme:** Diese Linux-VM besitzt kein `/dev/kvm` und kein installiertes Android-Emulator-Systemimage. Die vollständige End-to-End-Ausführung inkl. realer Compose-/Skia-Pixelrenderings und SQLite lief erfolgreich über Robolectric Native Graphics (SDK 34); beide `androidTest`-APKs (`:app:assembleDebugAndroidTest`, `:core:data:assembleDebugAndroidTest`) bauen fehlerfrei. Eine abschließende Laufzeitprüfung auf einem physischen Android-Gerät (inkl. TalkBack und realer FPS-/Kaltstart-Messung) bleibt offen.
- **Erweiterte Asset-Batches:** Nach 14 Bildgenerierungen wurde das Sitzungskontingent des Bildgenerators (`gemini-nano-banana-3`) erreicht. Alle aktiv spielbaren Schiffsklassen (`Venator`, `Arquitens`, `Pelta`), das Hauptmenü und 3 Kernwelten (`Kuat`, `Vulpter`, `Coruscant`) sind vollständig abgedeckt; NPC-Porträts (`portrait.vey`, `portrait.tal` u. a.), die übrigen 7 Systeme sowie Batch-2–4-Schiffs- und Bodeneinheitenklassen bleiben ehrlich als `pending` im Manifest eingetragen.
- **Lokalisierung:** Deutsche Oberfläche und Szenariodaten vollständig; Auslagerung in Android-String-Ressourcen für Englisch bleibt für eine Folgeversion offen.

## Not started

Sandbox, Kreativmodus, Karriereentwicklung, Beziehungs- und Organisationssimulation, vertiefte Militärlogistik, taktische 2D-Schlachten, Politik, Diplomatie, Markt, Börse, Forschung, Geheimdienst, Jedi und Delegations-KI (geplant ab P04/V0.2 gemäß `AGENTS.md`).

## Blockers

- **Bildgenerator-Kontingent:** Batch-2+-Assets (weitere Schiffsklassen, Bodeneinheiten, 7 Systeme, NPC-Porträts) benötigen das nächste verfügbare Generator-Kontingent oder externe 3D-Renderings.
- **Physisches Testgerät / KVM-Emulator:** Nicht in dieser headless Cloud-VM vorhanden; für finale 60-FPS-/TalkBack-Abnahme erforderlich.
- **IP-/Rechtefreigabe:** Vor öffentlicher oder kommerzieller Verbreitung von Star-Wars-Assets und -Namen eigenständig zu klären.

## Build und Verifikation

```sh
python3 scripts/verify_assets.py
./gradlew :core:simulation:test :core:data:testDebugUnitTest :app:testDebugUnitTest -DcaptureQa=true \
  :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest --no-daemon
```

- **Asset-Prüfung (`verify_assets.py`):** 32 Manifest-Einträge, 16 verifizierte WebP-Dateien (1,57 MB gesamt), 0 Fehler.
- **Automatisierte Tests (20 / 20 bestanden, 0 Fehler):**
  - `:core:simulation:test`: **11 / 11** bestanden (Kosten, Bestände, Vollmachten, doppelte Commands, Reisezeiten, Flottenteilung, Krisenpause & Entsatz, deterministische Ticks, 1/5/20-Jahres-Langzeitsimulation über 3 Seeds, Überlaufschutz).
  - `:core:data:testDebugUnitTest`: **6 / 6** bestanden (5 `SaveCodecTest` inkl. Format-1→2-Migration & Manipulationsschutz + 1 `RepositoryAndPortraitTest` auf realem Robolectric-SQLite mit Autosave-Rotation, Porträtzuschnitt-Persistenz, Korruptions-Recovery und manuellem Slot-Restore).
  - `:app:testDebugUnitTest`: **3 / 3** bestanden (`portraitEndToEndCampaignAndScreenshots` 360 dp, `landscapeMasterDetailAndScreenshots` 840 dp, `largeFontAccessibilityRendersWithoutErrors` 360 dp @ 1,35× Schriftgröße).
- **Android Lint (`:app:lintDebug`):** **0 Fehler**, 13 Warnungen (ausschließlich verfügbare neuere Abhängigkeitsversionen / API-Attribute).
- **Lokale Debug-APK (`app/build/outputs/apk/debug/app-debug.apk`):**
  - Größe: `12 MB` (Debug-signiert, Version `0.1.1`, `versionCode = 2`)
  - SHA-256: `2e78c7e42f0f337f876f5b105df06fd524470a37c120c793ae4f62f97cc50e77`
  - Beide Instrumentierungs-Test-APKs (`:app:assembleDebugAndroidTest`, `:core:data:assembleDebugAndroidTest`) erfolgreich erstellt.
- **Visuelle QA & Kontaktbögen:** [Premium UI Review](PREMIUM_UI_REVIEW.md) · [QA-Screenshot-Protokoll](qa/README.md) · [Asset-Dokumentation](ASSETS.md)

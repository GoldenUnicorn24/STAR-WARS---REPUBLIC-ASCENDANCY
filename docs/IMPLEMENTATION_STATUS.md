# Implementierungsstand 0.2.3

VersionCode 6 · com.goldenunicorn24.republicascendancy · SQLite 1 · Spielstand 4 · Szenario 2

- **A** – Zentraler Portraitpfad, stabile NPC-Zuordnungen und Sicherung bei Migration. [Fehler und Grenzen](V0.2.3_BUG_AUDIT.md)
- **B** – RepublicOS 5 mit vier verglichenen Pilotansichten und weiteren Änderungen. [Vergleich](PREMIUM_UI_REVIEW.md) und [Testumfang](V0.2.3_TEST_REPORT.md). Die vollständige Geräteabnahme bleibt offen.
- **C1 Partial, C2 Partial** – [Flotten, Fertigung, Reise und Wartung](V0.3_MILITARY_FOUNDATION.md). **C3 Not started, C4 Not started** – [Folgeauftrag](V0.3_REMAINING_HANDOVER.md).

Die folgenden Abschnitte dokumentieren ausschließlich den Ausgangsstand.

# Implementierungsstand · V0.2.2 Premium Experience (RepublicOS 4.0)

Stand: 2026-12-14 | Branch: `antigravity/v0.2.2-premium-experience` | Ausgangsbasis: `antigravity/v0.2.1-republic-identity` (`afe0bae1b9a6e747cb42db94129f406a52e1a824`)
Version: **0.2.2** (`versionCode = 5`, `applicationId = com.goldenunicorn24.republicascendancy`, Save-Format `3` voll kompatibel mit V0.2.x & V0.1.x-Migrationen)

## Done

- **88 Laufzeit-Grafiken vollständig integriert (`app/src/main/assets/art/`, `5,6 MB` WebP)**:
  - `manifest.json`: **138 Einträge** (**88 `reviewed`**, **50 `pending`**), 100 % verifiziert via `scripts/verify_assets.py` und `ArtCatalogResolutionTest`.
  - **28 Charakterporträts live**: 16 benannte Schlüsselfiguren (`vey`, `tal`, `keth`, `supreme`, `mon-mothma`, `bex`, `oss`, `sarn`, `sen`, `mere`, `rin`, `patrol`, `reserve`, `thae`, `orr`, `vekk`) + 12 deterministische Pool-Porträts (`army`/`cis`/`civil`/`navy`). Alle **136 NPCs** lösen deterministisch auf echte Porträts auf.
  - **56 Schiffs-WebPs (15 Klassen)**: 3 aktive V0.2-Klassen (`venator`, `arquitens`, `pelta`) + 12 für Codex V0.3 vorbereitete Klassen (44 Dateien — strikt **nicht** als spielbar/baubar in V0.2.2 freigeschaltet).
  - **3 Kernwelten + 1 Orbitalszene**: `coruscant`, `kuat`, `vulpter`, `scene.orbital-dawn`.
- **Authentische Klonkriegs-Vektor-Embleme (`Glyphs.kt`, `IdentityArtwork.kt`, `docs/FACTION_LOGO_SOURCES.md`)**:
  - Eigenständige RepublicOS-4.0-Insignien für Galaktische Republik (**8 Speichen**, niemals 6-speichiges Imperiums-Zahnrad), CIS (6-seitiges Doppel-Hexagon), Jedi-Orden, Republic Navy, GAR, Oberkommando, Geheimdienst, Kuat Drive Yards, Techno-Union, Kamino und Neutrale Systeme.
  - Durchgängig eingesetzt auf Hauptmenü, Kampagnenstart, Kopfzeile, Galaxiskarte-Legende/Vorschau, Systemakten (Eigentümer vs. Kontrolle), Organisationshierarchie, Flotten-/Schiffsakten, Personalakten, HoloNet-Absendern und Universaler Suche.
  - Keine unfreien Fremd-Logos im öffentlichen Repository; automatische Ablösung bei lokalem Import via `ArtCatalog.resolveOrganization()`.
- **RepublicOS 4.0 Premium-Designsystem & 10-teilige Button-Familie (`PremiumControls.kt`, `RepublicOS.kt`, `MilitaryPrep.kt`)**:
  - Alle 10 Button-Komponenten (`PremiumPrimaryButton`, `PremiumSecondaryButton`, `PremiumTertiaryButton`, `PremiumDestructiveButton`, `PremiumIconButton`, `PremiumActionButton`, `PremiumSegmentedControl`, `PremiumFilterChip`, `PremiumNavigationItem`, `PremiumFloatingAction`) mit Press-Scale-Animation, abschaltbarer Haptik (`LocalRepublicHapticsEnabled`), Reduced-Motion-Propagierung (`LocalRepublicMotionEnabled`), Doppelklick-Debounce, `NORMAL`/`LOADING`/`SUCCESS`/`ERROR`-Zuständen und Sperrgrund-Anzeige (`disabledReason`).
  - Einschichtige **Entscheidungs-Sheets (`PremiumDecisionSheet`)** ohne verschachtelte Bottom Sheets für **Schiff bestellen**, **Person ernennen**, **Organisation gründen** und **Persönliche Interaktion**.
  - **Langdruck-Schnellaktionen (`EntityQuickActionSheet` / `LocalQuickActionOpener`)** auf Personen, Schiffen, Flotten, Organisationen und Sternensystemen.
  - Modulare **V0.3-Militär-UI-Vorbereitung** (`ShipSystemsReadinessPanel`, `FormationTierBadge`) ohne erfundene Simulationswerte.
- **AAA-Hauptmenü, 5-Schritte-Kampagnenstart, Custom-Navigation, Steuerzentrale & Universale Suche 4.0**:
  - Hauptmenü mit Parallaxe + Orbital-Drift, 8-Speichen-Crest und AAA-Kampagnenvorschau (Porträt, `RankPlaque`, Datum, Schiffe, Credits).
  - Geführter 5-Schritte-Assistent (*Modus → Startrolle mit Insignien/Rang/Befugnissen → Stammdaten/Herkunft → Optionales Porträt → Zusammenfassung & Dienstantritt*).
  - Eigenständiges RepublicOS-4.0-Obsidian-Bottom-Dock (Hochformat) + scrollbare Landscape Navigation Rail.
  - Kompakte **Steuerzentrale** (`ControlCenterSheet`) mit Zeitsteuerung, echten Schnellschaltern (Krisenpause, Haptik, Animationen) und Live-Grafikstatus (`88 aktiv · 28 Porträts · 15 Kl. · 3 Pl.`).
  - **Universale Suche 4.0** über alle 10 Kategorien mit Live-Porträts, Emblemen und Schiffs-Thumbnails.
  - Organisationshierarchie zeigt direkt per `KOMMANDO`-Badge, welche Organisationen unter eigenem Befehl stehen.
- **Vollständige Dokumentation & Visuelle QA**:
  - Neu erstellt: `docs/REPUBLIC_OS_4_DESIGN_SYSTEM.md`, `docs/V0.2.2_UI_AUDIT.md`, `docs/FACTION_LOGO_SOURCES.md`, `docs/V0.3_HANDOVER.md`.
  - 37 gerenderte V0.2.2-PNGs in `docs/qa/v0.2.2/` inkl. Galaxy-S26-Ultra-Klasse (`412×915 dp`), 360 dp, Querformat Master-Detail, 1,35× Schriftgröße, Vorher/Nachher-Tafel und 88-Grafiken-Kontaktbogen; 6 bei der Sichtung gefundene 360-dp-Detailpunkte direkt behoben und neu verifiziert.
- **Unveränderte Simulationsengine & Save-Kompatibilität**: Alle V0.2.0-Regeln, 8-NPC-Entscheidungen/Tag-Budget, Save-Format 3 und Migrationen bleiben 100 % unverändert und grün.

## Partial

- **Ausstehende externe Grafik-Slots (`50 pending`)**: Weitere 16 Planeten (`kamino`, `anaxes`, `corellia`, `geonosis` usw.), V0.3-Bodeneinheiten (`at-te`, `klonsoldaten`, `kampfdroiden` usw.) sowie optional lokal importierte Organisationswappen-WebPs sind im Manifest vorregistriert und per `scripts/import_art_pack.py` ohne Codeänderung nachrüstbar.
- **Physische Android-Hardware-Messung**: Lokale UI-Rendering- und Flow-Tests laufen via Robolectric Native Graphics (SDK 34); echte Android-14-KVM-Emulator-Instrumentierung (`SaveDatabaseTest` + aktualisierter 5-Schritte-`CampaignFlowTest`) läuft in GitHub Actions (`emulator`-Job). Manuelle Hardware-Messungen (reale 60/120-Hz-Frame-Timings, Kaltstart < 3 s, TalkBack-Hörprobe) folgen auf einem physischen Testgerät.

## Not started (Folge-Meilensteine)

- **V0.3 (Codex)**: Ausgebautes Militärsystem (Freischaltung der 12 vorbereiteten Schiffsklassen, Bodeneinheiten, Logistik, Gefechtssimulation) — Übergabe dokumentiert in [`docs/V0.3_HANDOVER.md`](V0.3_HANDOVER.md).
- **V0.4–V0.9**: Wirtschaft/Börse, Politik/Senat, Jedi/Geheimdienst, taktische 2D-Schlachten, Forschung/Klassenkonfiguration, Szenario-Studio, englische Lokalisierung.

## Blockers

- **Star-Wars-IP- & Rechteklärung**: Vor öffentlicher oder kommerzieller Verbreitung von KI-generierten Star-Wars-Motiven bzw. kanonischen Emblemen ist eine eigenständige Rechtefreigabe durch den Projekteigentümer erforderlich.

## Verifizierte Build- & Testkommandos (Stand V0.2.2)

```sh
python3 scripts/verify_assets.py
# -> 138 manifest entries (88 reviewed, 50 pending), 88 verified WebP file(s)

./gradlew --no-daemon lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest -DcaptureQa=true
```

### Testergebnisse (41 / 41 lokale automatisierte Tests bestanden · 0 Fehler · Lint 0 Fehler)

| Modul / Suite | Tests | Ergebnis | Hinweis |
|---|---:|---|---|
| `:core:simulation` (`SimulationTest`, `LivingGalaxyTest`, `WorldPerformanceTest`) | 20 | **PASS** | Determinismus, Gesellschaft, 20-Jahres-Benchmark |
| `:core:data` (`SaveCodecTest`, `RepositoryAndPortraitTest`) | 12 | **PASS** | Format 1/2/3 Migration, Backup, Portrait-Import |
| `:app` (`ArtCatalogResolutionTest`) | 4 | **PASS** | Inkl. Live-Manifest-Prüfung (88 Assets, 136 NPC-Porträts, strikt 3 aktive V0.2-Hulls) |
| `:app` (`PremiumControlsTest`) | 1 | **PASS** | RepublicOS 4.0 Debounce-Schutz, Disabled-Lock-Grund, Loading- & Destructive-Button |
| `:app` (`PremiumUiQaTest`, Robolectric Native Graphics SDK 34) | 4 | **PASS** | 360 dp, 412×915 dp Flagship, 840×412 dp Querformat, 1,35× Schrift + 35 UI-PNGs |
| `lintDebug` (alle Module) | — | **PASS** | 0 Lint-Fehler |
| `:core:data:connectedDebugAndroidTest` + `:app:connectedDebugAndroidTest` | 2 | **CI Android 14 KVM** | Wird nach Push automatisch im GitHub-Actions-Job `emulator` ausgeführt |

### Lokales Debug-APK-Artefakt

- **Pfad**: `app/build/outputs/apk/debug/app-debug.apk`
- **Version**: `0.2.2` (`versionCode = 5`)
- **Größe**: `16.507.415 Bytes` (~15,74 MB inkl. 88 Laufzeit-WebPs)
- **SHA-256**: `1e6f0270fe58ca8b8982ce595a176be965ac5571309a10b76afcf5196bf78347`
- **CI-Artefakt**: `republic-ascendancy-v0.2.2-debug` (GitHub Actions)

## Nächster Auftrag

1. **PR-Review & Merge** von `antigravity/v0.2.2-premium-experience` nach grünem CI (`verify` + Android 14 `emulator`).
2. **Codex V0.3 (Militär, Produktion, Flotten, Logistik & Gefechtssimulation)** gemäß [`docs/V0.3_HANDOVER.md`](V0.3_HANDOVER.md) auf Basis der 12 bereits eingebundenen V0.3-Schiffsklassen (44 WebPs) und modularen UI-Bausteine (`MilitaryPrep.kt`).

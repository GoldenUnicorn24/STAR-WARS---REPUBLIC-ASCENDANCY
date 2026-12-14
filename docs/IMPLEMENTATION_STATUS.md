# Implementierungsstand · V0.2.1 The Face of the Republic (RepublicOS 3.0)

Stand: 2026-12-14 | Branch: `antigravity/v0.2.1-republic-identity` | Ausgangsbasis: `codex/v0.2-living-galaxy` (`d697c834f7970cd08f12c2ec71ffed9f8d2d54a0`)
Version: **0.2.1** (`versionCode = 4`, `applicationId = com.goldenunicorn24.republicascendancy`, Save-Format `3` voll kompatibel mit V0.2.0 & V0.1.x-Migrationen)

## Done

- **RepublicOS 3.0 Designsystem (`:core:designsystem`)**: Neue wiederverwendbare Komponenten (`ScrollableTabs`, `RankPlaque`, `SkillBarRow`, `VitalGaugeTile`, `RelationshipAxisBar`, `RequirementCheckRow`, `TimelineEntryRow`, `CompactMetricStrip`, `CompactIconPill`) sowie erweiterte Vektor-Glyphs (`Glyphs.kt`). Alle mehrzeiligen Tab-Umbrüche auf 360 dp eliminiert.
- **Premium-Charakterakten (`SocietyFiles.kt`)**: Überarbeiteter Aktenkopf mit Porträt-Resolver, authentischer `RankPlaque`, Kanon-/Fraktionsstatus, einzeiligen Tabs (`Übersicht`, `Fähigkeiten`, `Beziehungen`, `Laufbahn`), 2×2-Vitalitätsanzeigen, in 3 Kompetenzbereiche gruppierten horizontalen Fähigkeitsbalken mit Stärkenmarkierung & Spieler-Vergleich, klar getrennter Persönlichkeit, 6-Achsen-Beziehungsanzeige (*Eigene* vs. *Gegenüber*), eigenem Partnerschaftsbereich, einstufigem Interaktions-Bottom-Sheet mit Sperrgründen/Abklingzeiten, Beförderungs-Checkliste und Karriere-Zeitleiste.
- **Organisationen 2.0 & Hierarchiebaum (`SocietyFiles.kt`, `IdentityArtwork.kt`)**: Interaktiver aufklappbarer Organisationsbaum (`Galaktische Republik` → `Oberkommando` → `Republic Navy` → `Sektorkommando` → `1. Einsatzverband` / `Kernpatrouille` etc.), individuelle Organisations-Farbidentitäten & geometrische Siegel (`OrganizationEmblem`, `OrganizationBanner`), Co-Leitungsunterstützung mit Porträts, überarbeitete Dienstposten- und Organisationsakten.
- **Galaxiskarte 3.0 & Planetenakten (`GalaxyView.kt`, `Details.kt`)**: Kompakte einzeilige Vollbild-Werkzeugleiste + schwebende Zoom-/Zentrierungskontrollen (>90 % nutzbare Kartenfläche), subtile territoriale Einfluss-Auren, schematischer Kartenhinweis, kompakte System-Vorschaukarte im Hochformat, Master-Detail im Querformat; überarbeitete `SystemFile` mit Orbital-Telemetrie-Header, klarer Trennung *Politischer Eigentümer vs. Tatsächliche Kontrolle*, lokaler Himmelskörper-Leiste (`world.bodies`) und Infrastruktur-/Sicherheitsbalken.
- **Rollenadaptive Kommandozentrale, HoloNet 3.0 & Chronik (`CampaignViews.kt`, `SocietyFiles.kt`)**: `Today` passt sich dynamisch an *Marineoffizier*, *Flottenkommandant* und *Sektoradmiral / Oberbefehl* an; `HoloNet` nutzt einzeilige `ScrollableTabs`, Absenderporträts, Organisationskontext und eigene `HoloEventRow`-Karten; `Chronik` zeigt eine vertikale Zeitleiste mit echter Ereignisverteilung ausschließlich aus `world.chronicle`.
- **Zero-Code-Change-Asset-Pipeline & Produktionsdokumentation**:
  - `ArtCatalog` erweitert um deterministischen NPC-Portrait-Pool (`FNV-1a`-Hash, dauerhaft pro `person.id`), Organisationswappen (`emblem`), Organisationsbanner (`hero`) und Planeten-Resolver; verifiziert durch `ArtCatalogResolutionTest`.
  - Neues Importskript `scripts/import_art_pack.py` (EXIF-Entfernung, Mindestauflösungsprüfung, WebP-Konvertierung, Manifest-Update, Kontaktbogen-Erzeugung, `verify_assets.py`-Lauf) — End-to-End verifiziert.
  - `app/src/main/assets/art/manifest.json`: 16 geprüfte Bestands-WebPs unverändert + 90 vorregistrierte `pending`-Slots (gesamt 106 Einträge).
  - Neue Fachdokumente: `docs/CHARACTER_ART_BIBLE.md`, `docs/ORGANIZATION_ART_BIBLE.md`, `docs/MILITARY_ASSET_HANDOVER.md`, `docs/ASSET_PRODUCTION_LIST.md`, `docs/V0.2.1_VISUAL_REVIEW.md`.
- **Echte Android-14-Emulator-Instrumentierung (GitHub Actions Lauf `49250856510`)**: **Beide Jobs (`verify` + `emulator`) 100 % grün!** Sowohl `:core:data:connectedDebugAndroidTest` (`SaveDatabaseTest`) als auch der vollständige End-to-End-Ablauf `:app:connectedDebugAndroidTest` (`CampaignFlowTest`: Neues Spiel → Flotte → Schiff → Flug → Werft → 100× Zeitlauf → Indienststellung & Vulpter-Entsatz → HoloNet → Profil → Speichern → Querformat-Rotation → Activity-`recreate()` → identischer Zustand) wurden ohne Absturz auf einem echten Android-14-KVM-Emulator bestanden. Im Zuge der Prüfung wurde zusätzlich eine echte Querformat-Schwäche behoben (`NavigationRail` auf 360-dp-kurzen Querformat-Bildschirmen vertikal scrollbar gemacht).
- **CI-Stabilisierung**: Google-Maven-Central-Mirror in `settings.gradle.kts` auch in `pluginManagement` ergänzt (behebt HTTP-429-Flakiness); GitHub-Actions-Artifact auf `republic-ascendancy-v0.2.1-debug` aktualisiert und Headless-Emulator auf `-gpu guest -feature -Vulkan` umgestellt (behebt den V0.2.0-SwiftShader-Segfault).
- **Unveränderte Simulationsengine & Speicherstände**: Sämtliche V0.2.0-Regeln, 71 Systeme, 143 Himmelskörper, 136 NPCs, 14 Organisationen, 8-Entscheidungen/Tag-NPC-Budget und Save-Format 3 bleiben 100 % kompatibel.

## Partial

- **Externe Grafikproduktion (ChatGPT)**: Gemäß aktualisiertem Projektauftrag („Änderung der Grafikproduktion“) werden neue Charakterporträts, Organisationswappen, Planeten und V0.3-Schiffe extern über ChatGPT erstellt und per `scripts/import_art_pack.py` ohne Codeänderung eingespielt. Alle 16 geprüften Bestands-WebPs bleiben aktiv; 90 externe Slots sind im Manifest und in `docs/ASSET_PRODUCTION_LIST.md` vollständig vorbereitet.
- **Physische Android-Hardware-Messung**: Die automatisierte Android-14-KVM-Instrumentierung ist vollständig bestanden; ergänzende manuelle Messungen auf physischer Hardware (TalkBack-Hörprobe, reale 60/120-Hz-Frame-Timings, Kaltstart <3 s) stehen für spätere Release-Gates noch aus.

## Not started (geplant für Folge-Meilensteine)

- **V0.3**: Ausgebautes Militärsystem (weitere Schiffsklassen, Bodeneinheiten, taktische Gefechte, Logistik) — Asset-Übergabe in `docs/MILITARY_ASSET_HANDOVER.md` vorbereitet.
- **V0.4–V0.9**: Vollständige Wirtschaft/Börse, Senat/Politik/Gesetzgebung, Jedi/Geheimdienst, taktische 2D-Schlachten, Forschung/Klassenkonfiguration, Szenario-Studio, englische Lokalisierung.

## Blockers

- **Star-Wars-IP-Klärung**: Vor jeder öffentlichen oder kommerziellen Verbreitung von Star-Wars-Motiven ist eine eigenständige Rechtefreigabe durch den Projekteigentümer erforderlich.

## Verifizierte Build- & Testkommandos (Stand V0.2.1)

```sh
python3 scripts/verify_assets.py
# -> 106 manifest entries (16 reviewed, 90 pending), 16 verified WebP file(s)

./gradlew --no-daemon lintDebug testDebugUnitTest :core:simulation:test \
  :app:assembleDebug :app:assembleDebugAndroidTest :core:data:assembleDebugAndroidTest -DcaptureQa=true
```

### Testergebnisse (40 / 40 automatisierte Tests bestanden · 0 Fehler · 0 übersprungen)

| Modul / Suite | Tests | Ergebnis | Hinweis |
|---|---:|---|---|
| `:core:simulation` (`SimulationTest`, `LivingGalaxyTest`, `WorldPerformanceTest`) | 20 | **PASS** | Determinismus, Regeln, Gesellschaft, 20-Jahres-Benchmark |
| `:core:data` (`SaveCodecTest`, `RepositoryAndPortraitTest`) | 12 | **PASS** | Format 1/2/3 Migration, Backup, Portrait-Import |
| `:app` (`ArtCatalogResolutionTest`) | 3 | **PASS** | Named Portraits, deterministischer Pool, Org-Wappen, Planeten |
| `:app` (`PremiumUiQaTest`, Robolectric Native Graphics SDK 34) | 3 | **PASS** | End-to-End Hochformat, Querformat Master-Detail, 1,35× Schrift + 27 PNGs |
| `:core:data:connectedDebugAndroidTest` (Android-14-KVM-Emulator, CI Lauf `49250856510`) | 1 | **PASS** | `SaveDatabaseTest` auf echtem Android 14 |
| `:app:connectedDebugAndroidTest` (Android-14-KVM-Emulator, CI Lauf `49250856510`) | 1 | **PASS** | Vollständiger `CampaignFlowTest` inkl. Rotation & `recreate()` auf echtem Android 14 |
| `scripts/import_art_pack.py` (End-to-End Python-Test) | 1 | **PASS** | Dry-Run + WebP-Konvertierung + Manifest-Update + Kontaktbogen |
| `lintDebug` (alle Module) | — | **PASS** | 0 Lint-Fehler |

### Lokales Debug-APK-Artefakt

- **Pfad**: `app/build/outputs/apk/debug/app-debug.apk`
- **Version**: `0.2.1` (`versionCode = 4`)
- **Größe**: `12.378.136 Bytes` (~11,8 MB)
- **SHA-256**: `50f41bb601db9d4f15d332f5a60eb74af8d00e74bf1f2bd9b0128ba8a51dbd1e`
- **CI-Artefakt**: `republic-ascendancy-v0.2.1-debug` (GitHub Actions)

## Nächster Auftrag

1. **Externes ChatGPT-Grafikpaket (P1)** gemäß [`docs/ASSET_PRODUCTION_LIST.md`](ASSET_PRODUCTION_LIST.md) erstellen und mit einem Befehl über `scripts/import_art_pack.py --review` importieren.
2. **Codex V0.3 (Militär, Produktion, Flotten, Logistik & Gefechtssimulation)** auf dem freigegebenen V0.2.1-Stand starten; neue Schiffs- und Bodeneinheiten-IDs aus [`docs/MILITARY_ASSET_HANDOVER.md`](MILITARY_ASSET_HANDOVER.md) übernehmen.

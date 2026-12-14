# Visuelle QA · 0.2.3

[Aufnahmen der laufenden App](v0.2.3/) · [Pilotvergleich und Flottendialoge](../PREMIUM_UI_REVIEW.md) · [Prüfbericht](../V0.2.3_TEST_REPORT.md)

# Visuelle QA · V0.2.2 Premium Experience (RepublicOS 4.0)

Die V0.2.2-Serie enthält **37 gerenderte PNG-Nachweise** (35 UI-Screenshots + Vorher/Nachher-Vergleichstafel + 88-Grafiken-Kontaktbogen) aus der laufenden `MainActivity` mit Jetpack Compose, Robolectric Native Graphics und Android SDK 34 (`./gradlew :app:testDebugUnitTest -DcaptureQa=true`). Die früheren Referenzserien bleiben unter [`v0.2.1/`](v0.2.1/) und [`v0.2.0/`](v0.2.0/) unverändert erhalten.

## Vergleichstafeln & Audits

- [Vorher/Nachher V0.2.1 vs. V0.2.2 (Hauptmenü, HoloNet, Personalakte, Entscheidungs-Sheet)](v0.2.2/before-after-v0.2.2.png)
- [88-Grafiken-Kontaktbogen (16 benannte Porträts + 15 Schiffsklassen)](v0.2.2/contact-sheet-v0.2.2-assets.png)
- [V0.2.2 UI-Audit & vollständiges Screen-Inventar](../V0.2.2_UI_AUDIT.md)
- [RepublicOS 4.0 Designsystem](../REPUBLIC_OS_4_DESIGN_SYSTEM.md)

| Bereich | Gerenderte V0.2.2-Aufnahmen (`docs/qa/v0.2.2/`) |
| --- | --- |
| **AAA-Hauptmenü & 5-Schritte-Start** | [Hauptmenü](v0.2.2/01-hauptmenue.png), [Fortsetzen-Vorschau](v0.2.2/11-hauptmenue-fortsetzen.png), [Schritt 1: Modus](v0.2.2/02-neues-spiel-modus.png), [Schritt 2: Startrolle](v0.2.2/02b-neues-spiel-rolle.png), [Schritt 5: Zusammenfassung](v0.2.2/02c-neues-spiel-zusammenfassung.png) |
| **Kommandozentrale, Steuerzentrale & Suche 4.0** | [Heute 360 dp](v0.2.2/03-heute.png), [Steuerzentrale](v0.2.2/28-steuerzentrale.png), [Universale Suche 4.0](v0.2.2/29-universale-suche.png), [Heute S26-Ultra-Klasse (412×915 dp)](v0.2.2/31-s26-ultra-heute.png), [Heute Querformat](v0.2.2/12-heute-querformat.png), [Heute 1,35× Schrift](v0.2.2/15-heute-grosse-schrift.png) |
| **Galaxiskarte 4.0 & Systemakten** | [Galaxis](v0.2.2/04-galaxis.png), [Vollbildkarte](v0.2.2/16-vollbildkarte.png), [Systemakte Kamino](v0.2.2/17-systemakte-kamino.png), [Galaxis Querformat](v0.2.2/13-galaxis-querformat.png), [Karte Master-Detail](v0.2.2/26-karte-master-detail.png), [Karte 1,35× Schrift](v0.2.2/27-karte-grosse-schrift.png) |
| **Charakterakten 4.0 (Live-Porträts) & Chronik** | [Ilyra Vey Personalakte](v0.2.2/30-personalakte-vey-portrait.png), [Profil](v0.2.2/10-profil.png), [Eigene Personalakte](v0.2.2/21-personalakte.png), [Fähigkeiten](v0.2.2/22-faehigkeiten.png), [Beziehungen](v0.2.2/23-beziehungen.png), [Laufbahn](v0.2.2/24-laufbahn.png), [Chronik](v0.2.2/25-chronik.png) |
| **Organisationen 4.0** | [Hierarchie + KOMMANDO-Badge](v0.2.2/18-organisationshierarchie.png), [Organisationsakte](v0.2.2/19-organisationsakte.png), [Dienstposten](v0.2.2/20-dienstposten.png) |
| **Flotte, Werft, Entscheidungs-Sheet & HoloNet 4.0** | [Flotte](v0.2.2/05-flotte.png), [Schiffsakte Venator](v0.2.2/06-schiff-venator.png), [V0.3-Systeme-Vorbereitung](v0.2.2/06b-schiff-systeme-v03.png), [Flotte Querformat](v0.2.2/14-flotte-querformat.png), [Werft Kuat](v0.2.2/07-werft-kuat.png), [Entscheidungs-Sheet: Schiff bestellen](v0.2.2/08-entscheidung-schiff-bestellen.png), [HoloNet 4.0](v0.2.2/09-holonet.png), [HoloNet S26-Ultra-Klasse](v0.2.2/32-s26-ultra-holonet.png) |

[Alle V0.2.2-Aufnahmen](v0.2.2/) · [Vorher-Stand V0.2.1](v0.2.1/) · [Vorher-Stand V0.2.0](v0.2.0/)

## Hinweis zur Testumgebung

Die lokale Linux-Umgebung verfügt über kein `/dev/kvm`; daher erfolgen lokale UI-Rendering- und Flow-Tests über **Robolectric Native Graphics (SDK 34)** (klar getrennt von echten Android-Geräte-/Emulatorläufen). Die echte Android-14-KVM-Instrumentierung (`:core:data:connectedDebugAndroidTest` + `:app:connectedDebugAndroidTest`) läuft automatisiert in GitHub Actions (`.github/workflows/android.yml`, Job `emulator` mit `-gpu guest -feature -Vulkan`).

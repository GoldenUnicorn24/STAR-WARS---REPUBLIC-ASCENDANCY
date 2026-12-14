# Visuelle QA · V0.2.1 The Face of the Republic (RepublicOS 3.0)

Die V0.2.1-Serie enthält **27 gerenderte Aufnahmen** aus der laufenden `MainActivity` mit Jetpack Compose, Robolectric Native Graphics und Android SDK 34 (`./gradlew :app:testDebugUnitTest -DcaptureQa=true`). Die V0.2.0-Serie bleibt unter [`v0.2.0/`](v0.2.0/) als unveränderter Vorher-Stand erhalten.

## Vorher / Nachher (V0.2.0 vs. V0.2.1)

- [Vorher-Nachher-Vergleichsbogen (Vollbildkarte, Fähigkeiten, Organisationen, Kamino)](v0.2.1/before-after-v0.2.1.png)
- [Ausführliches visuelles Review & Detailbefunde](../V0.2.1_VISUAL_REVIEW.md)

| Bereich | Gerenderte V0.2.1-Aufnahmen |
| --- | --- |
| **Start & Kommandozentrale** | [Hauptmenü](v0.2.1/01-hauptmenue.png), [Neues Spiel](v0.2.1/02-neues-spiel.png), [Heute (Rollenadaptiv)](v0.2.1/03-heute.png), [Heute Querformat](v0.2.1/12-heute-querformat.png), [Heute 1,35× Schrift](v0.2.1/15-heute-grosse-schrift.png), [Fortsetzen](v0.2.1/11-hauptmenue-fortsetzen.png) |
| **Galaxiskarte 3.0 & Systeme** | [Galaxis](v0.2.1/04-galaxis.png), [Vollbildkarte 3.0](v0.2.1/16-vollbildkarte.png), [Systemakte Kamino](v0.2.1/17-systemakte-kamino.png), [Galaxis Querformat](v0.2.1/13-galaxis-querformat.png), [Karte Master-Detail](v0.2.1/26-karte-master-detail.png), [Karte 1,35× Schrift](v0.2.1/27-karte-grosse-schrift.png) |
| **Personalakten, Beziehungen & Karriere** | [Profil](v0.2.1/10-profil.png), [Personalakte](v0.2.1/21-personalakte.png), [Fähigkeiten & Persönlichkeit](v0.2.1/22-faehigkeiten.png), [Beziehungen](v0.2.1/23-beziehungen.png), [Laufbahn & Rangplakette](v0.2.1/24-laufbahn.png), [Chronik-Zeitleiste](v0.2.1/25-chronik.png) |
| **Organisationen 2.0** | [Organisationshierarchie (Baum)](v0.2.1/18-organisationshierarchie.png), [Organisationsakte](v0.2.1/19-organisationsakte.png), [Dienstposten](v0.2.1/20-dienstposten.png) |
| **Flotte, Werft & HoloNet 3.0** | [Flotte](v0.2.1/05-flotte.png), [Schiffsakte Venator](v0.2.1/06-schiff-venator.png), [Flotte Querformat](v0.2.1/14-flotte-querformat.png), [Werft Kuat](v0.2.1/07-werft-kuat.png), [Bauauftrag Arquitens](v0.2.1/08-bauauftrag-arquitens.png), [HoloNet 3.0](v0.2.1/09-holonet.png) |

[Alle V0.2.1-Aufnahmen](v0.2.1/) · [Vorher-Stand V0.2.0](v0.2.0/) · [Kontaktbogen Schiffe](contact-sheet-ships.png) · [Kontaktbogen Szenen/Systeme](contact-sheet-scenes-systems.png)

## Hinweis zur Testumgebung

Die lokale Linux-Umgebung verfügt über kein `/dev/kvm` und kein Android-Emulator-Image; daher erfolgen Rendering und UI-Flow-Abnahme lokal über **Robolectric Native Graphics (SDK 34)** (klar getrennt von echten Android-Instrumentierungsläufen). Die Android-Instrumentierungspakete (`:app:assembleDebugAndroidTest`, `:core:data:assembleDebugAndroidTest`) bauen fehlerfrei und laufen in GitHub Actions auf KVM-Runnern (dort in V0.2.1 auf `-gpu guest -feature -Vulkan` umgestellt).

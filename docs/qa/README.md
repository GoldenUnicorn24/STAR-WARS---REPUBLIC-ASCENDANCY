# Visuelle QA · The Living Galaxy

Die V0.2.0-Serie enthält 24 gerenderte Aufnahmen aus der laufenden `MainActivity` mit Compose, Robolectric Native Graphics und Android SDK 34. Die Tests legen eine lokale Kampagne an, wählen ein System aus, öffnen Akten, beauftragen Reise und Fertigung, spulen mit 100× vor und speichern den Stand. Die Ansichten wurden im Hochformat bei 360 dp, im Querformat bei 840 dp und bei 1,35× Schriftgröße geprüft.

| Ablauf | Gerenderte Ansichten |
| --- | --- |
| Kampagnenstart und Kommandozentrale | [Hauptmenü](v0.2.0/01-hauptmenue.png), [Neues Spiel](v0.2.0/02-neues-spiel.png), [Heute](v0.2.0/03-heute.png), [Heute bei großer Schrift](v0.2.0/15-heute-grosse-schrift.png) |
| Galaxis | [Karte](v0.2.0/04-galaxis.png), [Vollbildkarte](v0.2.0/16-vollbildkarte.png), [Systemakte Kamino](v0.2.0/17-systemakte-kamino.png), [Karte und Systemakte im Querformat](v0.2.0/23-karte-master-detail.png), [Karte bei großer Schrift](v0.2.0/24-karte-grosse-schrift.png) |
| Karriere und Organisationen | [Organisationsakte](v0.2.0/18-organisationsakte.png), [Dienstposten](v0.2.0/19-dienstposten.png), [Personalakte](v0.2.0/20-personalakte.png), [Fähigkeiten](v0.2.0/21-faehigkeiten.png), [Chronik](v0.2.0/22-chronik.png) |
| Reise, Bau und Speicherstand | [Flotte](v0.2.0/05-flotte.png), [Schiff](v0.2.0/06-schiff-venator.png), [Werft](v0.2.0/07-werft-kuat.png), [Bauauftrag](v0.2.0/08-bauauftrag-arquitens.png), [HoloNet](v0.2.0/09-holonet.png), [Fortsetzen](v0.2.0/11-hauptmenue-fortsetzen.png) |

[Alle V0.2.0-Aufnahmen](v0.2.0/) · [Prüfergebnisse und Geräteabnahme](../IMPLEMENTATION_STATUS.md)

## Referenz · V0.1.1

Alle neuen V0.1.1-Aufnahmen wurden direkt aus der laufenden `MainActivity` mit realen Laufzeit-WebP-Assets, realem SQLite-Speicher und Jetpack Compose über Robolectric Native Graphics (Android SDK 34) gerendert und einzeln visuell geprüft (`./gradlew :app:testDebugUnitTest -DcaptureQa=true`).

## Vorher / Nachher & Asset-Kontaktbögen

- [Vorher (V0.1) vs. Nachher (V0.1.1) · Hauptmenü](before-after-hauptmenue.png)
- [Vorabnahme V0.1 Foundation (Referenz)](01-hauptmenue-vorabnahme.png)
- [Kontaktbogen Pilot-Schiffsklassen (Venator, Arquitens, Pelta)](contact-sheet-ships.png)
- [Kontaktbogen Hauptmenü-Szene & Kernwelten (Kuat, Vulpter, Coruscant)](contact-sheet-scenes-systems.png)

## Gerenderte V0.1.1-Screens · Hochformat (360 × 800 dp)

1. [01 · Hauptmenü (Start)](01-hauptmenue-v0.1.1.png)
2. [02 · Neues Spiel (Charakterstart & Coruscant-Banner)](02-neues-spiel.png)
3. [03 · Heute (Kommandozentrale)](03-heute.png)
4. [04 · Galaxis (Taktische Sternenkarte)](04-galaxis.png)
5. [05 · Verbandsakte (1. Einsatzverband mit Venator-Cutout)](05-flotte.png)
6. [06 · Schiffsakte (RS Vigilanz · Venator Hero + Draufsicht)](06-schiff-venator.png)
7. [07 · Orbitalwerft Kuat (Kuat-Ring-Hero & Schiffskatalog)](07-werft-kuat.png)
8. [08 · Bauauftrag Arquitens (Hero & Budgetvergleich)](08-bauauftrag-arquitens.png)
9. [09 · HoloNet (Absender, Kategorien, Ungelesen-Status)](09-holonet.png)
10. [10 · Profil (Dienstakte nach 100×-Fortschritt & Speichern)](10-profil.png)
11. [11 · Hauptmenü mit aktiver Kampagnenvorschau](11-hauptmenue-fortsetzen.png)

## Adaptives Querformat (840 × 412 dp) & Große Schrift (1,35×)

12. [12 · Heute Querformat (Navigation Rail & 2-Spalten-Brücke)](12-heute-querformat.png)
13. [13 · Galaxis Querformat (Sternenkarte + Systemverzeichnis Master-Detail)](13-galaxis-querformat.png)
14. [14 · Verwalten + Verbandsakte Querformat (Master-Detail)](14-flotte-querformat.png)
15. [15 · Heute bei 1,35× Systemschriftgröße (360 dp Barrierefreiheitsprüfung)](15-heute-grosse-schrift.png)

## Hinweis zur physischen Geräteabnahme

Auf dieser Linux-Umgebung steht kein `/dev/kvm` und kein Android-Emulator-Image zur Verfügung. Beide Instrumentierungs-Testpakete (`:app:assembleDebugAndroidTest`, `:core:data:assembleDebugAndroidTest`) wurden kompiliert und die `LazyColumn`-Scroll-Ursache in `CampaignFlowTest.kt` behoben. Die vollständige End-to-End-Ausführung, SQLite-Wiederherstellung und Pixel-Prüfung erfolgten über Robolectric Native Graphics; ein abschließender Lauf auf physischer Android-Hardware (inkl. TalkBack & FPS-Messung) ist noch offen.

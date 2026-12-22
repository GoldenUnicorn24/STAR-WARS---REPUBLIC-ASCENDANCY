# Grafik- und NPC-Audit · 22.12.2026
Basis: codex/v0.8.0-premium-art (16148e9e3703369df233a71c769e8baa0518209e).

## Ergebnis
- 266 zuvor registrierte WebP-Dateien exakt mit rekursivem Git-Baum abgeglichen: alle vorhanden, Größen identisch, keine unregistrierten WebPs oder doppelten Manifest-Schlüssel/Hashes. 266 reviewed-Einträge. Das ist keine neue Sichtprüfung aller älteren Motive oder Rechtefreigabe.
- 71 Systeme im GalaxyScenario-Katalog mit System-Hero vorhanden; fünf gesonderte Mondmotive. 69 Primärsterne haben keine individuellen WebPs (UI-Fallback); Roche/Polis Massa nutzen vorhandene Systemmotive.
- Alle 10 NavalCatalog-Schiffsklassen, sieben Staffeln und neun GroundCatalog-Einheiten haben ein Art-ID-Motiv. Dedicated Hero fehlt bei clone-p2, arc-trooper, b2, droideka; Thumbnail wird bislang genutzt. Andere optionale Varianten sind ebenfalls nicht universell vorhanden. Keine fremden Ersatzbilder.
- 32 neue originale, visuell gesichtete 512×512-WebPs: 23 Pool- und 9 feste Porträts; neu 298 Assets, 95 Porträts davon 70 Pool und 25 individuelle. Alle 266 früheren Manifest-Einträge unverändert. Neue Bytes 1.237.034. Technischer Delta-Test: alle 32 dekodiert, SHA256, Dateigrößen, Maße, IDs, Pfade, Pool-Mapping, Inventarlänge und unveränderte Lock-Metadaten erfolgreich geprüft.
- Neue feste Originalporträts: Tarek Dron, Kalen Vance, Talia Orin, Doran Krell, Tamsin Roe, Maren Dessik, Torvan Elrik, Skarn Velu, Ysane Kreeg. In Altsaves ersetzt visuell nur das exakte neue feste Porträt einen generischen Pool-Fallback. Eigene Uploads und gespeicherte Identitäten bleiben unangetastet.
- Neue Kampagnen erhalten einen gespeicherten zufälligen Seed. 144 statt 120 simulierte generierte Mitarbeiter, 324 mögliche eindeutige Namenskombinationen, pro Karriere 144 ohne Wiederholung. Vorgänger-Migration behält 120. Rollen, Eigenschaften und Portrait-Pool werden seed-basiert belegt; feste Figuren und Spieler-Uploads nicht zufällig ersetzt. Zukünftige Personen ohne Bild werden beim Speichern und bei Personalzugang assigned. Kein zusätzlicher dynamischer Spawn-Mechanismus behauptet.
- Tests für Seed-Variation, Persistenz, späteren NPC und feste Gesichter ergänzt; Android-Tests noch nicht ausgeführt. Vor Freigabe verify, Emulator und Upgrade-Regression ausführen.
- Keine zusätzlichen kostenpflichtigen externen Dienste.

## Bekannte Figuren: 24 offene Originalporträts
Die offizielle Databank liefert Identitätsreferenzen (Referenzliste aus V0.8.0_LORE_AUDIT; mehrere Kernfiguren erneut per Websuche geprüft). Sie ist keine Freigabe zum Einbetten von Bildern in dieses öffentliche Repository. Siehe https://www.disneystudiolicensing.com/. Keine Bilder kopiert, keine Schauspieler-Likeness erzeugt. Sobald ausdrücklich freigegebene lokale Dateien vorliegen, über bestehende individuelle Bild-Importfunktion zuordnen oder mit Herkunft/Freigabe in den Asset-Pipeline importieren. Die exakten ID-basierten Portraits können nun auch für bestehende Saves ohne Änderung der Person-ID gerendert werden. Das vorhandene Mon-Mothma-Motiv wurde unverändert gelassen, Rechte nicht neu bestätigt.

| Figur | Asset-ID | Referenz | Status |
| --- | --- | --- | --- |
| Obi-Wan Kenobi | portrait.canon.obi-wan | [Offizielle Databank](https://www.starwars.com/databank/obi-wan-kenobi) | BLOCKED: Freigabe fehlt |
| Anakin Skywalker | portrait.canon.anakin | [Offizielle Databank](https://www.starwars.com/databank/anakin-skywalker) | BLOCKED: Freigabe fehlt |
| Ahsoka Tano | portrait.canon.ahsoka | [Offizielle Databank](https://www.starwars.com/databank/ahsoka-tano) | BLOCKED: Freigabe fehlt |
| Yoda | portrait.canon.yoda | [Offizielle Databank](https://www.starwars.com/databank/yoda) | BLOCKED: Freigabe fehlt |
| Mace Windu | portrait.canon.mace-windu | [Offizielle Databank](https://www.starwars.com/databank/mace-windu) | BLOCKED: Freigabe fehlt |
| Plo Koon | portrait.canon.plo-koon | [Offizielle Databank](https://www.starwars.com/databank/plo-koon) | BLOCKED: Freigabe fehlt |
| Kit Fisto | portrait.canon.kit-fisto | [Offizielle Databank](https://www.starwars.com/databank/kit-fisto) | BLOCKED: Freigabe fehlt |
| Shaak Ti | portrait.canon.shaak-ti | [Offizielle Databank](https://www.starwars.com/databank/shaak-ti) | BLOCKED: Freigabe fehlt |
| Luminara Unduli | portrait.canon.luminara-unduli | [Offizielle Databank](https://www.starwars.com/databank/luminara-unduli) | BLOCKED: Freigabe fehlt |
| Barriss Offee | portrait.canon.barriss-offee | [Offizielle Databank](https://www.starwars.com/databank/barriss-offee) | BLOCKED: Freigabe fehlt |
| Aayla Secura | portrait.canon.aayla-secura | [Offizielle Databank](https://www.starwars.com/databank/aayla-secura) | BLOCKED: Freigabe fehlt |
| Jocasta Nu | portrait.canon.jocasta-nu | [Offizielle Databank](https://www.starwars.com/databank/jocasta-nu) | BLOCKED: Freigabe fehlt |
| Captain Rex (CT-7567) | portrait.canon.rex | [Offizielle Databank](https://www.starwars.com/databank/clone-captain-rex) | BLOCKED: Freigabe fehlt |
| Cody | portrait.canon.cody | [Offizielle Databank](https://www.starwars.com/databank/clone-commander-cody) | BLOCKED: Freigabe fehlt |
| Wolffe | portrait.canon.wolffe | [Offizielle Databank](https://www.starwars.com/databank/clone-commander-wolffe) | BLOCKED: Freigabe fehlt |
| Admiral Wullf Yularen | portrait.canon.yularen | [Offizielle Databank](https://www.starwars.com/databank/wullf-yularen) | BLOCKED: Freigabe fehlt |
| Padmé Amidala | portrait.canon.padme | [Offizielle Databank](https://www.starwars.com/databank/padme-amidala) | BLOCKED: Freigabe fehlt |
| Bail Organa | portrait.canon.bail-organa | [Offizielle Databank](https://www.starwars.com/databank/bail-organa) | BLOCKED: Freigabe fehlt |
| Sheev Palpatine | portrait.canon.palpatine | [Offizielle Databank](https://www.starwars.com/databank/palpatine) | BLOCKED: Freigabe fehlt |
| Count Dooku | portrait.canon.dooku | [Offizielle Databank](https://www.starwars.com/databank/count-dooku) | BLOCKED: Freigabe fehlt |
| General Grievous | portrait.canon.grievous | [Offizielle Databank](https://www.starwars.com/databank/general-grievous) | BLOCKED: Freigabe fehlt |
| Nute Gunray | portrait.canon.nute-gunray | [Offizielle Databank](https://www.starwars.com/databank/nute-gunray) | BLOCKED: Freigabe fehlt |
| Poggle der Geringere | portrait.canon.poggle-the-lesser | [Offizielle Databank](https://www.starwars.com/databank/poggle-the-lesser) | BLOCKED: Freigabe fehlt |
| Wat Tambor | portrait.canon.wat-tambor | [Offizielle Databank](https://www.starwars.com/databank/wat-tambor) | BLOCKED: Freigabe fehlt |

Nächster Claude-Branch muss auf diesem Art-/NPC-Update aufbauen oder es konfliktbewusst übernehmen. Nutzergewünschte private APK-Verteilung, keine öffentliche APK-Release-Veröffentlichung.

# GALAXY DEMOGRAPHICS — 22 VSY Demografie- & Lore-Katalog (V0.3.2)

Vollständiger, offline verfügbarer Demografiekatalog für alle **71 Sternensysteme** und sämtliche katalogisierten Planeten, Monde, Gasriesen, Asteroidenkolonien und Stationen in **STAR WARS – REPUBLIC: ASCENDANCY** (Startzeitpunkt **22 VSY**).

- **Maschinenlesbarer Offline-Katalog:** `app/src/main/assets/data/galaxy_demographics.json`
- **Laufzeit-Quelle:** `core/model/src/main/kotlin/ascendancy/model/GalaxyDemographics.kt`
- **Abgedeckte Sternensysteme:** 71 / 71
- **Katalogisierte Nicht-Stern-Himmelskörper:** 76 (zuzüglich 69 unbewohnter Primärsterne = 145 Himmelskörper gesamt)
- **Bekannte Gesamtbevölkerung (71 Systeme, 64-Bit-Summe):** 1,7 Bio. (1.717.088.142.200 Einwohner)

## Methodik & Datenregeln

1. **Keine pauschale Formel:** Die alte V0.2/V0.3.1-Formel `strategicValue * 240_000L` wurde vollständig entfernt. Strategische Bedeutung ist kein Maß für Bevölkerungszahlen.
2. **64-Bit-Ganzzahlen (`Long`) durchgängig:** Alle Bestände, Summen (`Math.addExact`), Serialisierungen und Anzeigen arbeiten überlaufgesichert in 64 Bit (`Bio.`, `Mrd.`, `Mio.`, `Tsd.` sowie exakte Punktgruppierung in Detailakten).
3. **Keine Doppelzählung:** Systembevölkerungen sind exakt die Summe ihrer katalogisierten bewohnten Körper. Gasriesen (**Yavin**, **Endor**) besitzen `0` Einwohner; ihre bewohnten Monde (**Yavin 4**, **Waldmond von Endor**) sind separat erfasst. **Nal Hutta** (`7 Mrd.`) und **Nar Shaddaa** (`85 Mrd.`) addieren sich exakt zu `92 Mrd.` für das System.
4. **Sterne & unbewohnte Welten:** Primärsterne (`BodyKind.STAR`) sind ausnahmslos unbewohnt (`0`). Unbewohnte Welten wie **Ilum**, **Hoth** oder **Atollon** tragen `0 (Unbewohnt)`.
5. **Unbekannt ≠ 0:** Welten ohne verlässliche 22-VSY-Angabe (insbesondere **Tython**) verwenden explizit `population = null` / `known = false` und werden als **Unbekannt** ausgewiesen — niemals still als `0` getarnt.
6. **Quellenhierarchie & Kontinuität:** Jede Welt kennzeichnet explizit `Kanon`, `Legends`, `Szenarioschätzung` oder `Unbekannt` samt Bezugszeitraum `22 VSY`. Coruscant verwendet den dokumentierten Legends-Referenzwert von **1.000.000.000.000 (1 Bio.)** Einwohnern (Referenzen: `starwars.com/news/star-wars-inside-intel-coruscant`, *The Essential Atlas*, `Wookieepedia Coruscant/Legends`).
7. **Entkopplung von Spielbalance:** Die Bevölkerungszahlen steuern NICHT automatisch Steuern, Werftausstoß, Rekrutierung oder Kampfstärke; Produktionskapazität und strategischer Wert bleiben getrennt modelliert.
8. **Idempotente Save-Migration (Format 1–5 → 6):** Beim Laden älterer Spielstände wird einmalig eine Sicherung erstellt (`SaveKind.BACKUP`) und `GalaxyDemographics.normalizeWorld` aktualisiert die alten Platzhalterwerte sowie die Körper `body.roche-asteroids` und `body.polis-massa-station`, ohne Credits, Legierung, Treibstoff, Gebietskontrolle, Flotten oder Karriere zu verändern.

## Sonderfälle & Mehrfachkörper-Systeme

| System | Körper | Bevölkerung | Hinweis |
| --- | --- | ---: | --- |
| Coruscant (`system.coruscant`) | Coruscant (`body.coruscant`) | 1 Bio. (`1.000.000.000.000`) | Legends-Referenzwert (Ökumenopolis, 22 VSY) |
| Nal Hutta (`system.nal-hutta`) | Nal Hutta + Nar Shaddaa | 92 Mrd. (`7 Mrd. + 85 Mrd.`) | Mondstadt Nar Shaddaa separat geführt, Systemsumme ohne Doppelzählung |
| Yavin (`system.yavin`) | Yavin (Gasriese) + Yavin 4 (Mond) | Unbewohnt (`0 + 0`) | 22 VSY: Gasriese unbewohnt; Mond Yavin 4 mit Massassi-Ruinen ohne Zivilbevölkerung |
| Endor (`system.endor`) | Endor (Gasriese) + Waldmond | 30 Mio. (`0 + 30 Mio.`) | Gasriese `0`; gesamte Systembevölkerung liegt auf dem Waldmond |
| Naboo (`system.naboo`) | Naboo + Rori | 4,5005 Mrd. (`4,5 Mrd. + 500 Tsd.`) | Mond Rori separat erfasst |
| Mandalore (`system.mandalore`) | Mandalore + Concordia | 4,4 Mio. (`4 Mio. + 400 Tsd.`) | Mond Concordia (22 VSY Bergbau/Siedlungen) separat erfasst |
| Roche (`system.roche`) | Roche-Asteroiden (`ASTEROID_BELT`) | 12 Mio. | Verpine-Asteroidenkolonie statt Standardplanet |
| Polis Massa (`system.polis-massa`) | Polis-Massa-Station (`STATION`) | 35 Tsd. | Medizinische Asteroidenstation statt Standardplanet |
| Bespin (`system.bespin`) | Bespin (Wolkenstädte) | 6 Mio. | Gasriese mit schwebenden Siedlungen (Wolkenstadt u. a.) |
| Tython (`system.tython`) | Tython | **Unbekannt** (`null`) | 22 VSY nicht gesichert gezählt; explizit als unbekannt markiert |
| Ilum / Hoth / Atollon | Hauptplaneten | Unbewohnt (`0`) | 22 VSY ohne dauerhafte Zivilbevölkerung |

## Vollständiger Katalog (alle 71 Systeme & 76 Nicht-Stern-Körper)

| ID | System | Name | Bevölkerung (kompakt) | Exakt | Scope | Kontinuität | Sicherheit | Quelle | Anmerkung |
| --- | --- | --- | ---: | ---: | --- | --- | --- | --- | --- |
| `body.coruscant` | `system.coruscant` | Coruscant | 1 Bio. | 1.000.000.000.000 | Hauptplanet (Ökumenopolis) | Legends | Hoch | The Essential Atlas; starwars.com Inside Intel: Coruscant; Wookieepedia Coruscant/Legends | Dokumentierter Legends-Referenzwert von ca. 1 Billion (1.000 Mrd.) Einwohnern; Kanon-Quellen nennen teils abweichende Schätzungen. |
| `body.kuat` | `system.kuat` | Kuat | 3,6 Mrd. | 3.600.000.000 | Hauptplanet inkl. Orbitalwerftringe | Legends | Hoch | Coruscant and the Core Worlds; The Essential Atlas | Hauptplanet und Kuat-Drive-Yards-Werftring als kombinierter Bevölkerungsbestand ohne Doppelzählung. |
| `body.anaxes` | `system.anaxes` | Anaxes | 1,2 Mrd. | 1.200.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas; Coruscant and the Core Worlds | Traditionsreicher Marinestandort mit starkem militärischem Dienstleistungsanteil. |
| `body.corellia` | `system.corellia` | Corellia | 3 Mrd. | 3.000.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas; Coruscant and the Core Worlds | Industrie-, Werft- und Handelszentrum des Corellianischen Sektors. |
| `body.alderaan` | `system.alderaan` | Alderaan | 2 Mrd. | 2.000.000.000 | Hauptplanet | Kanon | Hoch | Star Wars: Absolutely Everything You Need to Know; The Essential Atlas | Friedliche Kernwelt mit geringem militärischem Anteil in 22 VSY. |
| `body.chandrila` | `system.chandrila` | Chandrila | 1,2 Mrd. | 1.200.000.000 | Hauptplanet | Legends | Hoch | Coruscant and the Core Worlds; The Essential Atlas | Politisch einflussreiche Agrar- und Verwaltungswelt im Kern. |
| `body.brentaal` | `system.brentaal` | Brentaal IV | 68 Mrd. | 68.000.000.000 | Hauptplanet | Legends | Hoch | Coruscant and the Core Worlds; The Essential Atlas | Hochverdichteter Handelsknoten an der Kreuzung von Hydian Way und Perlemian Trade Route. |
| `body.ralltiir` | `system.ralltiir` | Ralltiir | 8 Mrd. | 8.000.000.000 | Hauptplanet | Legends | Mittel | Coruscant and the Core Worlds | Finanz- und Handelswelt entlang der Perlemian Trade Route. |
| `body.vulpter` | `system.vulpter` | Vulpter | 420 Mio. | 420.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (auf Basis Coruscant and the Core Worlds: stark industrialisierte Welt) | Stark industrialisierte, ökologisch belastete Kernwelt im Transitkorridor. |
| `body.abregado` | `system.abregado` | Abregado-rae | 500 Mio. | 500.000.000 | Hauptplanet | Legends | Mittel | Heir to the Empire Sourcebook; The Essential Atlas | Handels- und Raumhafenwelt am Rand der Kernwelten. |
| `body.aargau` | `system.aargau` | Aargau | 6 Mrd. | 6.000.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas; Legends-Bankenwelt-Referenz | Hochgesicherte Finanz- und Bankenwelt der Bank von Aargau. |
| `body.empress-teta` | `system.empress-teta` | Empress Teta | 310 Mrd. | 310.000.000.000 | Hauptplanet (Ökumenopolis) | Legends | Hoch | Coruscant and the Core Worlds; The Essential Atlas | Dicht besiedelte Tiefkern-Industriewelt (ehem. Koros Major) mit Carbonit-Wirtschaft. |
| `body.tython` | `system.tython` | Tython | Unbekannt | Unbekannt | Hauptplanet | Unbekannt | Unbekannt | Keine verlässlichen 22-VSY-Zensusdaten (Tiefkern-Reliktwelt) | Bevölkerung in 22 VSY unbekannt; wird bewusst nicht als 0 getarnt. |
| `body.cato-neimoidia` | `system.cato-neimoidia` | Cato Neimoidia | 10 Mio. | 10.000.000 | Hauptplanet (Brückenstädte) | Legends | Hoch | The Essential Atlas; Revenge of the Sith Visual Dictionary | Wohlhabende neimoidianische Schatzwelt mit exklusiven Brückenstädten. |
| `body.neimoidia` | `system.neimoidia` | Neimoidia | 4 Mrd. | 4.000.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas | Heimatwelt der Neimoidianer und Zentrum der Handelsföderation. |
| `body.onderon` | `system.onderon` | Onderon | 2 Mrd. | 2.000.000.000 | Hauptplanet (Iziz & Hochland) | Legends | Mittel | The Essential Atlas | Befestigte Metropole Iziz; in 22 VSY politisch umkämpft. |
| `body.thyferra` | `system.thyferra` | Thyferra | 120 Mio. | 120.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas; X-Wing-Quellen | Weltweite Schlüsselproduzentin von Bacta (Vratix und Konzernsiedlungen). |
| `body.jakku` | `system.jakku` | Jakku | 25 Tsd. | 25.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (spärliche Wüstensiedlungen vor der imperialen Ära) | Keine späteren Post-Endor-Zahlen auf 22 VSY übertragen. |
| `body.umbara` | `system.umbara` | Umbara | 850 Mio. | 850.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Star Wars Databank: technologisch hochentwickelte Schattenwelt) | Hochentwickelte Schattenwelt; in 22 VSY separatistischer Frontsektor. |
| `body.mimban` | `system.mimban` | Mimban | 40 Mio. | 40.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas; Splinter of the Mind's Eye-Referenz | Sumpf- und Bergbauwelt der Expansionsregion. |
| `body.naboo` | `system.naboo` | Naboo | 4,5 Mrd. | 4.500.000.000 | Hauptplanet (Menschen & Gungans) | Legends | Hoch | The Essential Atlas; Star Wars Databank | Kombinierte Bevölkerung der Oberflächenstädte und Gungan-Unterwasserstädte; Mond Rori separat erfasst. |
| `body.rori` | `system.naboo` | Rori | 3,5 Mio. | 3.500.000 | Mond von Naboo | Legends | Mittel | Star Wars Galaxies / Legends-Szenarioreferenz | Sumpfiger Mond im Naboo-System; separat zum Hauptplaneten summiert. |
| `body.bothawui` | `system.bothawui` | Bothawui | 2,5 Mrd. | 2.500.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Heimatwelt der Bothaner und zentraler Nachrichten- und Handelsknoten. |
| `body.kothlis` | `system.kothlis` | Kothlis | 180 Mio. | 180.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (bothanische Kolonialwelt) | Bothanische Kolonie nahe Bothawui. |
| `body.kashyyyk` | `system.kashyyyk` | Kashyyyk | 45 Mio. | 45.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas; Heir to the Empire Sourcebook | Heimatwelt der Wookiees in den Wroshyr-Baumstädten. |
| `body.trandosha` | `system.trandosha` | Trandosha | 850 Mio. | 850.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Nachbarwelt im Kashyyyk-Sektor) | Heimatwelt der Trandoshaner im selben Sektor wie Kashyyyk. |
| `body.malastare` | `system.malastare` | Malastare | 2 Mrd. | 2.000.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Treibstoffreiche Welt der Dug und Gran-Protektorate. |
| `body.sullust` | `system.sullust` | Sullust | 18,5 Mrd. | 18.500.000.000 | Hauptplanet (Untergrundstädte) | Legends | Hoch | The Essential Atlas | Vulkanische Industriewelt mit dicht besiedelten unterirdischen Städten und SoroSuub-Werken. |
| `body.druckenwell` | `system.druckenwell` | Druckenwell | 14 Mrd. | 14.000.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas | Stark urbanisierte Werft- und Industriewelt im Mittleren Rand. |
| `body.ord-mantell` | `system.ord-mantell` | Ord Mantell | 4 Mrd. | 4.000.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Historischer Militär- und Handelsstützpunkt am Bright Jewel Corridor. |
| `body.celanon` | `system.celanon` | Celanon | 3,2 Mrd. | 3.200.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Handelsmetropole an der Hydian Way) | Wichtiger Raumhafen zwischen Kernkorridor und Äußerem Rand. |
| `body.wayland` | `system.wayland` | Wayland | 4,5 Mio. | 4.500.000 | Hauptplanet | Legends | Mittel | Heir to the Empire Sourcebook; The Essential Atlas | Waldreiche Welt mit kleinen einheimischen und kolonialen Siedlungen. |
| `body.dathomir` | `system.dathomir` | Dathomir | 5,2 Tsd. | 5.200 | Hauptplanet | Legends | Mittel | The Courtship of Princess Leia / The Essential Atlas | Dünn besiedelte Welt der Nachtschwestern- und Nachtbrüder-Klans. |
| `body.atollon` | `system.atollon` | Atollon | Unbewohnt | 0 (Unbewohnt) | Hauptplanet (Unbewohnt) | Kanon | Hoch | Star Wars Databank (unbewohnte Korallenwüstenwelt) | In 22 VSY unbewohnte Welt ohne ständige Zivilbevölkerung. |
| `body.roche-asteroids` | `system.roche` | Roche-Asteroiden | 80 Mio. | 80.000.000 | Asteroidenfeld (Verpine-Nester) | Legends | Mittel | The Essential Atlas | Asteroidenfeld mit hochentwickelten Verpine-Werkstätten statt eines Hauptplaneten. |
| `body.kamino` | `system.kamino` | Kamino | 1 Mrd. | 1.000.000.000 | Hauptplanet (Kaminoaner & Ausbildungsanlagen) | Legends | Hoch | The Essential Atlas; Star Wars Databank | Ozeanwelt mit Kuppelstädten (Tipoca City); Dienstanteil bildet Klonausbildungs- und Wachpersonal ab. |
| `body.rothana` | `system.rothana` | Rothana | 35 Mio. | 35.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Rothana Heavy Engineering Geheimwerften) | Schwerindustrielle Werft- und Fahrzeugschmiede von Kuat/Rothana im Wilden/Äußeren Rand. |
| `body.geonosis` | `system.geonosis` | Geonosis | 100 Mrd. | 100.000.000.000 | Hauptplanet (Geonosianische Stöcke) | Kanon | Hoch | Star Wars: Complete Locations; The Essential Atlas | Gewaltige unterirdische Stöcke und Droidengießereien in 22 VSY (vor späteren Ereignissen). |
| `body.muunilinst` | `system.muunilinst` | Muunilinst | 5 Mrd. | 5.000.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Sitz des InterGalaktischen Bankenverbands und schwerer Finanz-/Werftinfrastruktur. |
| `body.mygeeto` | `system.mygeeto` | Mygeeto | 120 Mio. | 120.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas | Eisige Kristall- und Bergbauwelt unter Kontrolle des Bankenverbands. |
| `body.ryloth` | `system.ryloth` | Ryloth | 1,5 Mrd. | 1.500.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Heimatwelt der Twi'lek mit unterirdischen und Äquatorstädten. |
| `body.christophsis` | `system.christophsis` | Christophsis | 650 Mio. | 650.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (The Clone Wars: urbane Kristallhandelswelt) | Strategische Kristallwelt mit dicht bebauten Turmstädten. |
| `body.tatooine` | `system.tatooine` | Tatooine | 200 Tsd. | 200.000 | Hauptplanet | Legends | Hoch | Star Wars Sourcebook; The Essential Atlas | Spärlich besiedelte Wüstenwelt mit Raumhäfen Mos Eisley, Mos Espa und Feuchtfarmen. |
| `body.mandalore` | `system.mandalore` | Mandalore | 4 Mio. | 4.000.000 | Hauptplanet (Sundari & Kuppeln) | Legends | Hoch | The Essential Atlas; The Clone Wars | Ökologisch verwüstete Oberfläche mit Kuppelstädten (Sundari); Mond Concordia separat erfasst. |
| `body.concordia` | `system.mandalore` | Concordia | 120 Tsd. | 120.000 | Mond von Mandalore | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (The Clone Wars: bewaldeter Bergbaumond) | Bergbau- und Exilmond im Mandalore-System; separat zum Hauptplaneten erfasst. |
| `body.concord-dawn` | `system.concord-dawn` | Concord Dawn | 9 Mio. | 9.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Agrar- und Grenzwelt im Mandalore-Sektor) | Mandalorianische Agrarwelt im äußeren Sektor. |
| `body.kalevala` | `system.kalevala` | Kalevala | 18 Mio. | 18.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Heimatwelt des Hauses Kryze im Mandalore-Sektor) | Loyale Welt der Neuen Mandalorianer. |
| `body.mon-cala` | `system.mon-cala` | Mon Cala | 27 Mrd. | 27.000.000.000 | Hauptplanet (Mon Calamari & Quarren) | Legends | Hoch | The Essential Atlas | Ozeanwelt mit gewaltigen schwimmenden Städten und Tiefsee-Schiffswerften. |
| `body.ilum` | `system.ilum` | Ilum | Unbewohnt | 0 (Unbewohnt) | Hauptplanet (Unbewohnt) | Kanon | Hoch | Star Wars Databank (heilige, unbewohnte Kyber-Eiswelt) | Keine dauerhafte Bevölkerung in 22 VSY; nur zeitweilige Jedi-Initiationen. |
| `body.felucia` | `system.felucia` | Felucia | 8,5 Mio. | 8.500.000 | Hauptplanet | Legends | Mittel | The Essential Atlas | Pilzdschungelwelt mit verstreuten Agrarkolonien und einheimischen Felucianern. |
| `body.saleucami` | `system.saleucami` | Saleucami | 18 Mio. | 18.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Oasen- und Agrarwelt am Äußeren Rand) | Strategische Versorgungs- und Agrarwelt im Suolriep-Sektor. |
| `body.columex` | `system.columex` | Columex | 90 Mio. | 90.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Transitwelt im Äußeren Rand) | Regionale Handels- und Transitwelt. |
| `body.taris` | `system.taris` | Taris | 6 Mrd. | 6.000.000.000 | Hauptplanet (Wiederaufgebaute Oberstadt) | Legends | Mittel | The Essential Atlas | Nach historischer Zerstörung über Jahrtausende wiederaufgebaute Metropole. |
| `body.dantooine` | `system.dantooine` | Dantooine | 340 Tsd. | 340.000 | Hauptplanet | Legends | Mittel | The Essential Atlas | Ländliche Graslandwelt mit kleinen Farmen und historischer Jedi-Enklave. |
| `body.serenno` | `system.serenno` | Serenno | 450 Mio. | 450.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Adels- und Finanzwelt, Heimat Graf Dookus) | Wohlhabende Adelswelt und politisches Machtzentrum der KUS. |
| `body.yavin` | `system.yavin` | Yavin | Unbewohnt | 0 (Unbewohnt) | Gasriese (Unbewohnt) | Kanon | Hoch | Star Wars Databank (unbewohnter roter Gasriese) | Gasriese ohne eigene Bevölkerung; Mond Yavin 4 separat erfasst. |
| `body.yavin-iv` | `system.yavin` | Yavin 4 | Unbewohnt | 0 (Unbewohnt) | Mond von Yavin (Unbewohnt in 22 VSY) | Kanon | Hoch | Star Wars Databank (verlassene Massassi-Tempel, keine Basis in 22 VSY) | In 22 VSY unbewohnter Dschungelmond; Rebellenbasis existiert erst Jahrzehnte später. |
| `body.ossus` | `system.ossus` | Ossus | 1,8 Mio. | 1.800.000 | Hauptplanet | Legends | Mittel | The Essential Atlas (spärliche Nachkommen der Ysanna & Reliktsiedlungen) | Verwüstete historische Jedi-Bibliothekswelt mit geringer Restbevölkerung. |
| `body.kessel` | `system.kessel` | Kessel | 12 Mio. | 12.000.000 | Hauptplanet (Gewürzminen) | Legends | Mittel | The Essential Atlas | Bergbau- und Gewürzabbauwelt unter Syndikats- und Pyke-Einfluss. |
| `body.formos` | `system.formos` | Formos | 18 Mio. | 18.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Raumhafen am Kessel-Run) | Schmuggel- und Umschlagstation nahe Kessel. |
| `body.nal-hutta` | `system.nal-hutta` | Nal Hutta | 7 Mrd. | 7.000.000.000 | Hauptplanet (Hutt-Raum) | Legends | Hoch | The Essential Atlas | Hauptsitz des Hutt-Kartells; Mond Nar Shaddaa wird separat ohne Doppelzählung summiert. |
| `body.nar-shaddaa` | `system.nal-hutta` | Nar Shaddaa | 85 Mrd. | 85.000.000.000 | Mond von Nal Hutta (Schmugglermond-Ökumenopolis) | Legends | Hoch | The Essential Atlas; Hutt Space | Vollständig überbauter Mond mit gigantischer urbaner Bevölkerung. |
| `body.sarrish` | `system.sarrish` | Sarrish | 65 Mio. | 65.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Klonkriegs-Frontwelt im Äußeren Rand) | Umstrittene KUS-Garnisonswelt im südlichen Rand. |
| `body.subterrel` | `system.subterrel` | Subterrel | 42 Mio. | 42.000.000 | Hauptplanet | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (Bergbausektor nahe Kamino) | Erz- und Prospektorenwelt am Rand des Wilden Raums. |
| `body.utapau` | `system.utapau` | Utapau | 95 Mio. | 95.000.000 | Hauptplanet (Senklöcher) | Legends | Hoch | The Essential Atlas; Revenge of the Sith | Heimat der Pau'aner und Utai in tiefen Senkloch-Städten. |
| `body.polis-massa-station` | `system.polis-massa` | Polis-Massa-Station | 12 Tsd. | 12.000 | Asteroiden-Forschungsstation | Legends | Hoch | The Essential Atlas; Revenge of the Sith Visual Dictionary | Kallidahin-Archäologie- und Medizinstation im Asteroidenfeld ohne Hauptplaneten. |
| `body.mustafar` | `system.mustafar` | Mustafar | 20 Tsd. | 20.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Lavawelt mit Mustafarianern und automatisierten Bergbauanlagen der Techno-Union. |
| `body.eriadu` | `system.eriadu` | Eriadu | 22 Mrd. | 22.000.000.000 | Hauptplanet | Legends | Hoch | The Essential Atlas | Bedeutendste Industriemetropole des Seswenna-Sektors am Rimma Trade Route. |
| `body.jabiim` | `system.jabiim` | Jabiim | 32 Mio. | 32.000.000 | Hauptplanet | Legends | Mittel | The Essential Atlas; Republic-Comic-Referenz | Regen- und Erz-Welt mit unruhiger politischer Lage in den Klonkriegen. |
| `body.rishi` | `system.rishi` | Rishi | 15 Mio. | 15.000.000 | Hauptplanet (inkl. Horchposten-Sektor) | Szenarioschätzung | Schätzung | Szenarioschätzung 22 VSY (The Clone Wars: Rishi-System nahe Kamino) | Tropische Welt am Zugang zum Kamino-Korridor. |
| `body.bespin` | `system.bespin` | Bespin | 6 Mio. | 6.000.000 | Gasriese mit Wolkenstädten (Cloud City & Plattformen) | Legends | Hoch | The Essential Atlas | Bevölkerung lebt ausschließlich in schwebenden Tibanna-Gas-Siedlungen der bewohnbaren Atmosphärenzone. |
| `body.anoat` | `system.anoat` | Anoat | 120 Tsd. | 120.000 | Hauptplanet | Legends | Mittel | The Essential Atlas | Stark verschmutzte Randwelt mit geringer verbliebener Industriebevölkerung. |
| `body.hoth` | `system.hoth` | Hoth | Unbewohnt | 0 (Unbewohnt) | Hauptplanet (Unbewohnt) | Kanon | Hoch | Star Wars Databank (unbewohnte Eiswelt) | In 22 VSY vollständig unbewohnte Eiswelt. |
| `body.endor` | `system.endor` | Endor | Unbewohnt | 0 (Unbewohnt) | Gasriese (Unbewohnt) | Kanon | Hoch | Star Wars Databank (unbewohnter Gasriese) | Gasriese ohne eigene Bevölkerung; Waldmond von Endor separat erfasst. |
| `body.forest-moon` | `system.endor` | Waldmond von Endor | 30 Mio. | 30.000.000 | Mond von Endor (Ewoks & Stämme) | Legends | Hoch | The Essential Atlas | Bewohnter Waldmond; gesamte Systembevölkerung von Endor stammt ausschließlich von diesem Mond. |
| `body.bakura` | `system.bakura` | Bakura | 65 Mio. | 65.000.000 | Hauptplanet | Legends | Hoch | The Truce at Bakura Sourcebook; The Essential Atlas | Entlegene Welt im Wilden Raum mit Repulsorlift-Industrie und Namana-Agrarwirtschaft. |

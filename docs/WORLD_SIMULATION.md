# Weltsimulation · V0.2.0

Das Szenario setzt **22 VSY** ein. Der Katalog definiert 71 verknüpfte Sternensysteme und 143 Himmelskörper, neun Kartensektoren, drei politische Zugehörigkeiten, zwei einsatzfähige Verbände, zwei Werften und drei weitere Einrichtungen. Die V0.1.1-Verbindungen und Reisezeiten bleiben Teil des Graphen. Datei, Orte und Korridore werden über stabile IDs referenziert.

## Herkunft der Daten

Offizielle Databank-Verweise decken die folgenden Orte ab. Der Katalog verwendet die Databank zur Identifikation der Orte und gebräuchlicher Namen. Branchen, Vorräte, Bevölkerungsgrößen und politische Szenarien sind Spielwerte.

- [Coruscant](https://www.starwars.com/databank/coruscant), [Kamino](https://www.starwars.com/databank/kamino), [Geonosis](https://www.starwars.com/databank/geonosis), [Ryloth](https://www.starwars.com/databank/ryloth), [Naboo](https://www.starwars.com/databank/naboo), [Corellia](https://www.starwars.com/databank/corellia)
- [Christophsis](https://www.starwars.com/databank/christophsis), [Tatooine](https://www.starwars.com/databank/tatooine), [Mandalore](https://www.starwars.com/databank/mandalore), [Mon Cala](https://www.starwars.com/databank/mon-cala), [Umbara](https://www.starwars.com/databank/umbara), [Mygeeto](https://www.starwars.com/databank/mygeeto), [Kashyyyk](https://www.starwars.com/databank/kashyyyk), [Ilum](https://www.starwars.com/databank/ilum)

Koordinaten und Verbindungen bilden eine schematische Spielkarte. Die Zuordnung zu neun Kartensektoren beschreibt diese Karte. Unbenannte Primärsterne ergänzen das Datenmodell als Szenarioannahmen. Kuat und Anaxes gehören zum übernommenen Startszenario. Für die übrigen Namen steht die vollständige Quellen- und Epochenprüfung aus. Nar Shaddaa wird als Mond im Nal-Hutta-System geführt. Der politische Eigentümer und die tatsächliche Kontrolle erscheinen getrennt in der Systemakte. Die Kartenmarker kodieren tatsächliche Kontrolle im Spielstand.

## Ablauf

- Die lokale Wirtschaft führt Vorräte, monatlichen Ausstoß und Bedarf je System. Unterschreitet die verfügbare Menge den Bedarf, entsteht einmalig ein Engpassereignis. Bevölkerung wird in zivilen, industriellen und Dienstleistungsgruppen aggregiert.
- Der Hyperraumgraph verwendet bidirektionale Kanten mit unterschiedlichen Reisezeiten. Die Flugplanung berücksichtigt gesperrte Systeme, Treibstoff und den Zuständigkeitsbereich. Ein Schiff erscheint über seine Verbands-ID am aktuellen Standort.
- Die Galaxiskarte zeigt Regionen, stationsgebundene Verbände, Werften, Basen, Krisen und Transit. Priorität und gemessene Labelabmessungen bestimmen, welche Beschriftungen Platz finden. Gruppen in dichtem Kartenraum lassen sich öffnen. Reisedauern erscheinen auf höheren Detailstufen.
- Der Szenariokalender verwendet 24 Stunden pro Tag und zwölf Monate mit insgesamt 365 Tagen. Nach dem 22. verstrichenen Jahr beginnt 0 NSY. Geburtstag, Dienstzeit, Amtszeit und Vertragsfristen beziehen sich auf dieselbe Zeitachse. Pause hält die Fortschreibung an.
- Galaktische Kontrolle, Wirtschaft und Konflikte sind in diesem Stand auf das Startbild, die Vulpter-Operation und monatliche Versorgung beschränkt. Weiterführende Handelsketten, Fronten, detaillierte Sektorgrenzen und Sensorwissen sind Folgeausbau.

## 0.2.3 · Personen

Die Szenarioerstellung weist NPCs vor dem ersten Speichern eine Portrait-ID zu. Karriere, Fraktionswechsel und Ticks behalten sie bei. Die Initialisierung nutzt keine Zufallswerte der Simulation. Das Entscheidungsbudget bleibt bei acht NPC-Befehlen pro Spieltag.

## 0.2.3 · Flotten

[Regeln und Kosten](V0.3_MILITARY_FOUNDATION.md) gelten für die zentrale Simulation. Reform und Maintain durchlaufen dieselbe Command-ID-Prüfung wie Flug und Bestellung. Ein Reparaturauftrag belegt den vorhandenen Werftplatz. Die Simulationsuhr löst den Abschluss an der Fälligkeit aus. NPC-Budget und Tagesrhythmus bleiben unverändert.

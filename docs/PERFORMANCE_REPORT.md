# Performancebericht · V0.2.0

## Messung

JVM-Profil auf der Codex-Cloud-VM, Linux x86-64, Temurin 21.0.5+11, Gradle 8.10.2. Messung im JUnit-Test `WorldPerformanceTest` mit künstlich erweiterter Welt. Der Test plant eine zusammenhängende 529-Kanten-Reise und simuliert danach in täglichen Aufrufen ein Jahr. CPU-Zeit stammt aus der JVM-Threadmessung. Der Heap-Wert ist das Maximum der Stichproben nach den täglichen Aufrufen.

| Eingabe | Messgröße | Gemessener Wert |
| --- | --- | ---: |
| 600 Systeme, 1.001 Personen, 365 Tage | Verstrichene Zeit im Tageslauf | 399 ms |
| Dieselbe Welt | CPU-Zeit des Testthreads | 247 ms |
| Dieselbe Welt | Median je Schritt von 24 Spielstunden | 0,616 ms |
| Dieselbe Welt | 95. Perzentil je Schritt von 24 Spielstunden | 1,015 ms |
| Dieselbe Welt | Beobachtete Heap-Belegung des Testprozesses | 118 MiB |

Der Lauf teilte sich die VM mit dem Android-Build. Je nach Auslastung variieren Laufzeit und Heap-Belegung. Die Messung liefert eine CPU- und Speicherkontrolle für die JVM-Simulation. Metriken für Android-Kaltstart, UI-Framezeiten und dauerhaft erreichbare Bildrate erfordern Geräteprofiling.

## Skalierungsmechanismen

- Lazy Entity-Indizes für Personen, Systeme, Routen, Verbände, Ämter, Mitgliedschaften und Werftaufträge. Die Routenplanung verwendet eine priorisierte Warteschlange auf dem Graphen.
- Zeitfortschritt springt zu relevanten Stunden. Pro Spieltag werden maximal acht NPC-Entscheidungen ausgeführt. Die Auswahl der Tagesgruppen hängt vom Kalender und der stabilen Reihenfolge im Spielstand ab.
- Die jüngsten 512 Weltereignisse und bis zu 384 Einzelmeilensteine stehen für Akten und Suche zur Verfügung. Ältere Ereignisse laufen in Jahreszählern zusammen. Alltägliche Buchungen werden ab 1.024 Einträgen in Blöcken summiert.
- Die Karte berücksichtigt nur projizierte Punkte im Sichtfeld. Ein Gitter begrenzt die Nachbarsuche bei Clustern. Der Textmesscache hält bis zu 128 Einträge. WebP verwendet den bisherigen speicherbegrenzten LRU-Cache.
- Ruhige Zeitschritte bündeln SQLite-Checkpoints. Spielbefehle und wichtige operative Übergänge speichern sofort. Größenabhängige Grenzen bleiben die vollständigen JSON-Checkpoints, lineare Datensatzauswahl beim Tageslauf und ein gemeinsamer begrenzter KI-Planungsrahmen.

## Reproduktion

```sh
./gradlew :core:simulation:test --tests ascendancy.simulation.WorldPerformanceTest
./gradlew :core:simulation:test --tests ascendancy.simulation.SimulationTest.longSimulationsPreserveBalancesAndEntitiesAcrossSeeds
```

Die Langzeitregression prüft drei Seeds nach jeweils 1, 5 und 20 Jahren auf konsistente Bestände, Buchungen, IDs und unveränderte Schiffszuordnung.

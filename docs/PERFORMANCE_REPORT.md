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

## 0.2.3 · JVM-Vergleich

Die beiden Läufe nutzten OpenJDK 21.0.13, zwei virtuelle CPUs und denselben WorldPerformanceTest. 600 Systeme, 1.001 Personen, 365 Tagesaufrufe. Der alte Stand stammt aus einem separaten Archiv von 9055438. Die Messungen liefen unter unterschiedlicher paralleler Buildlast.

| Stand | Gesamt ms | Thread-CPU ms | Median µs | P95 µs | beobachteter Heap MiB |
| --- | ---: | ---: | ---: | ---: | ---: |
| 0.2.2 | 703 | 224 | 542 | 4906 | 117 |
| 0.2.3 erster lokaler Lauf | 413 | 236 | 687 | 1863 | 110 |

Die höhere mediane Laufzeit und niedrigere verstrichene Gesamtzeit erlauben bei je einem Lauf keine belastbare Aussage über einen Geschwindigkeitsgewinn. Der Benchmark beginnt nach der Erzeugung der Welt. Er misst weder die erstmalige Portraitzuweisung noch das Dekodieren, die UI oder Android-Framezeiten. SimulationTest prüft 1, 5 und 20 Jahre mit Seeds 7, 220194 und −80.

## 0.2.3 · Flottenstand b25654d

Nach dem Wiederanlauf der Cloud-Umgebung brauchte derselbe Test während des parallelen Gesamtbuilds 1.940 ms, davon 945 ms Thread-CPU. Median 886 µs, P95 32.307 µs, maximal beobachteter Heap 105 MiB. Diese Einzelmessung ist deutlich langsamer als im ersten Lauf. Der Wechsel der Ausführungsumgebung und die gleichzeitigen Android-Aufgaben lassen keinen Rückschluss auf die Ursache zu.

Für einen Vergleich in der wiederaufgenommenen Umgebung folgten sechs sequenzielle Aufrufe des identischen WorldPerformanceTest mit JUnitCore 4.13.2, je eigener JVM, OpenJDK 21, aktiviertem Assertionsmodus und 512 MiB Heap ohne laufenden Gradle-Build. Reihenfolge alt, neu, neu, alt, alt, neu. Alle sechs Tests bestanden.

| Stand | Gesamt ms | Thread-CPU ms | Median µs | P95 µs | beobachteter Heap MiB |
| --- | ---: | ---: | ---: | ---: | ---: |
| 0.2.2 | 2968 | 2181 | 2980 | 35036 | 76 |
| 0.2.3 | 2277 | 1770 | 1725 | 26463 | 76 |
| 0.2.3 | 2514 | 2051 | 3754 | 23109 | 76 |
| 0.2.2 | 2276 | 1748 | 1950 | 29772 | 76 |
| 0.2.2 | 2891 | 2182 | 4316 | 34212 | 77 |
| 0.2.3 | 3216 | 2418 | 4268 | 34174 | 76 |

Der Median der drei Gesamtzeiten liegt bei 2.891 bzw. 2.514 ms. Der Median der drei Tagesmediane stieg von 2.980 auf 3.754 µs. Die Streuung ist groß. Aus diesen Läufen lässt sich weder ein stabiler Geschwindigkeitsgewinn noch eine garantierte Framerate ableiten.

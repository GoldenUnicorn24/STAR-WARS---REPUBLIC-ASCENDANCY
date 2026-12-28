# Messungen 1.3.1, 1.4.0 und 1.5.0

Alle Werte stammen vom selben Rechner mit zwei Kernen, in der JVM, aus derselben Testdatei in allen drei Fassungen. **Ein Telefon wurde nicht gemessen.** Aussagen über Bildrate, Startzeit, Akku oder Wärme auf einem Gerät stehen deshalb nicht hier.

## Ein Tag der Galaxis

`SpeedV150Test`, je 5 × 90 Tage, dieselben Startwerte:

| Laufbahn | 1.3.1 Median | 1.4.0 | 1.5.0 | 1.3.1 p95 | 1.5.0 p95 |
| --- | --- | --- | --- | --- | --- |
| Flottenkapitän | 5,8 ms | 4,7 ms | 4,2 ms | 19,4 ms | 14,5 ms |
| Jedi-General | 5,4 ms | 4,6 ms | 4,5 ms | 13,9 ms | 14,5 ms |
| Hafenarbeit | 3,7 ms | 2,8 ms | 2,9 ms | 11,7 ms | 9,3 ms |

365 Tage Flottenkapitän in diesem Lauf: 1632, 1451 und 1555 ms. Die einzelnen Läufe schwanken um rund 10 %. 1.5.0 rechnet also mehr als 1.4.0, bleibt aber unter 1.3.1.

Die nächste Handlung der Zentrale: 1,6 ms, 1,5 ms, 1,3 ms (Median). Sie wird im Hintergrund ausgerechnet.

## Ein Takt im Gefecht

`WeaponRulesTest`, Median. Ein Takt steht für 100 ms Spielzeit.

| Einheiten | 1.3.1 | 1.5.0 |
| --- | --- | --- |
| 4 | 11 µs | 10 µs |
| 26 | 97 µs | 57 µs |
| 65 | 163 µs | 175 µs |
| 130 | 346 µs | 387 µs |

Bei großen Gefechten kosten Sicht, Teilsysteme und Energie 7 bis 12 % mehr. Auch 130 Einheiten brauchen unter 1 % der verfügbaren Zeit. Der Wert für 26 Einheiten schwankt stark zwischen Läufen (27 µs in einem früheren Lauf von 1.3.1) und taugt nicht für einen Vergleich.

## Gefecht zeichnen

`BattleGalleryTest`, Zeichnen auf dem Prozessor des Rechners, ohne Grafikchip. Nur als Vergleich brauchbar, nicht als Bildrate.

| Gefecht, volle Qualität | 1.3.1 | 1.5.0 | Speicher 1.3.1 | Speicher 1.5.0 |
| --- | --- | --- | --- | --- |
| 6 Einheiten | 13,1 ms | 12,7 ms | 123 MB | 132 MB |
| 22 Einheiten | 26,4 ms | 27,6 ms | 133 MB | 142 MB |
| 56 Einheiten | 50,6 ms | 52,7 ms | 158 MB | 168 MB |

## Spielstand

| Lage | 1.3.1 | 1.5.0 |
| --- | --- | --- |
| 12 Einheiten im Gefecht | 472 KiB | 478 KiB |
| 66 Einheiten | 622 KiB | 642 KiB |
| 200 Einheiten | 909 KiB | 974 KiB |
| nach 365 Tagen, fünf Laufbahnen, zwei Startwerte | nicht vergleichend gemessen | 1142 bis 1265 KB |

Schreiben 8 bis 41 ms, lesen 21 bis 42 ms auf dem Rechner. Listen in den neuen Teilen haben feste Obergrenzen.

## Gefechtsreihen

`BattleSystemsV150Test`, je 60 Startwerte, beide Seiten vom Stab geführt, gleiche Schussleistung. Links der neue Regelstand, rechts derselbe Aufbau nach den Regeln von 1.3.

| Aufbau | Blau gewinnt | Dauer, Median | Überlebende, die nicht springen können |
| --- | --- | --- | --- |
| 3 gegen 3 gleiche Kreuzer | 58 % · 51 % | 131 s · 113 s | 10 % · 12 % |
| 4 Arquitens gegen 3 Munificent | 100 % · 100 % | 124 s · 122 s | 6 % · 5 % |
| Venator und Arquitens gegen Providence und Munificent | 13 % · 11 % | 196 s · 183 s | 1 % · 0 % |
| 2 Venator, 4 Arquitens gegen Lucrehulk, 4 Munificent | 100 % · 100 % | 119 s · 123 s | 4 % · 9 % |

Mit 400 Startwerten gewinnt bei gleichen Verbänden Blau 195-mal. Kein Gefecht lief in die Zeitgrenze. Zwei Aufbauten gehen immer gleich aus. Sie prüfen Abläufe, keine ausgeglichene Gegnerschaft.

## Berührungen

`CommandCenterTest`, unverändert gegenüber 1.3.1: Auftrag annehmen 1, Verbandszustand prüfen 2, Waffen eines Schiffs 3, Werftplätze 3, Truppen ausbilden 4, mehrere Schiffe reparieren 6. Neu ist die Reparatur im Gefechtsbericht mit einer Berührung.

## Nicht gemessen

Kaltstart, Bildzeiten, Ruckler, Speicher und Wärme auf einem Telefon. Der Emulator in der CI prüft Abläufe, keine Leistung.

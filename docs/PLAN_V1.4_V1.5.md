# Umsetzungsplan 1.4 und 1.5

Ausgangspunkt ist `4b37ef6` (1.3.1, Build 31) auf `claude/ascendancy-ai-0.1`. Dieser Stand enthält 1.3.0 vollständig und war am 28.12.2026 der neueste passende. Gearbeitet wird nur auf `claude/v1.5.0-commanders-legacy`. Am Sprachmodell, an seinen Werkzeugen und an seinem Branch ändert sich nichts.

## Reihenfolge

1. **1.4.0, Zwischenstand:** Altfehler nachprüfen, lange Seiten kürzen, Weltfortschritt messen und beschleunigen, Rauschen eingrenzbar machen.
2. **1.5.0, Endstand:** Gefecht mit funktionierenden Schiffssystemen, Stab, Einsatzfolgen, Übungen, Ausbau, regionale Ereignisketten, ziviles Ressort, Laufbahnen anderer, eigene Szenarien.

## Aufbau

| Schicht | Was dazukommt |
| --- | --- |
| `core:model` | Ein Behälter `Legacy` im Spielstand. Alles darin ist freiwillig, ein alter Stand beginnt mit einem leeren. |
| `core:simulation` | Eine Befehlsfamilie `LegacyOrder` und je ein Baustein: `OfficeDesk`, `TemplateDesk`, `SequenceDesk`, `DrillDesk`, `WorksDesk`, `RegionDesk`, `PortfolioDesk`, `NpcLifeDesk`, `ScenarioDesk`. |
| Gefecht | Regelstand 4. Laufende Gefechte behalten ihren alten Regelstand bis zum Ende. |
| `core:data` | Speicherformat 17, Prüfung aller neuen Angaben, Szenariodatei mit Prüfsumme. |
| `app` | Neue Seiten hängen an den fünf Bereichen, es kommt keiner dazu. |

Grundsatz: Was Schiffe bewegt, baut oder bezahlt, läuft über die Befehle, die es schon gibt. Die neuen Bausteine schlagen vor, reihen auf und berichten.

## Vorrang

P0 sind Stabilität, Verständlichkeit, alte Spielstände, Leistung und ein funktionierendes Gefecht. P1 sind Laufbahn, Personal, Welt, Verbände und Geschichte. P2 ist zusätzlicher Glanz.

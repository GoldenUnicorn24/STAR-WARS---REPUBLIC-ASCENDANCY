# Projektstand ASCENDANCY 1.5.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v1.5.0-commanders-legacy` |
| Ausgangscommit | `4b37ef6` (`claude/ascendancy-ai-0.1`, 1.3.1), Zwischenstand 1.4.0 bei `7b587f6` |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `1.5.0`, Build `33` |
| Spielstand | Datenbankschema 1, Spielstandformat **17**, Transportarchiv 1. Neu ist der Behälter `legacy`, dazu Felder am Gefecht. Ältere Stände laden, eine ältere App liest Format 17 nicht |
| Szenariodatei | `.ascendancy-szenario`, JSON mit SHA-256, enthält nur einen Start und keinen Spielstand |
| Grafik | 311 geprüfte Laufzeitdateien, unverändert |
| Sprachmodell | Unverändert, siehe 1.3.1 |
| Signatur | Nicht Teil von 1.5.0. Konfiguration unverändert, letzte signierte Basis bleibt Build 20 / 0.4.4 |

Wo der neue Code liegt: `Legacy.kt` im Modell; `LegacyDesk.kt` (Stab, Vorlagen, Einsatzfolgen, Übungen, Ausbau), `RegionDesk.kt` und `RegionBook.kt`, `PortfolioDesk.kt`, `ScenarioDesk.kt`, `DossierDesk.kt` und der Regelstand 4 in `BatteryEngine.kt` in der Simulation; `ScenarioFile.kt` in den Daten; `LegacyViews.kt` in der App.

[Umsetzungsbericht mit Restliste](V1.5_IMPLEMENTATION_REPORT.md) · [Messungen](PERFORMANCE_V1.5.md) · [Funktionen und Wege](FUNKTIONEN_UND_WEGE_V1.5.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md)

---

## Vorheriger Stand 1.3.1

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/ascendancy-ai-0.1` |
| Ausgangscommit | `b49d288` (`claude/v1.3.0-player-experience`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `1.3.1`, Build `31` |
| Spielstand | Unverändert: Datenbankschema 1, Spielstandformat 16, Transportarchiv 1 |
| Grafik | 311 geprüfte Laufzeitdateien, unverändert |
| Sprachmodell | ASCENDANCY AI 0.1, freiwillig, privat übergeben. [Bericht](ASCENDANCY_AI_0.1_REPORT.md) · [Werkstatt](../tools/ascendancy-ai/README.md) |
| Signatur | Nicht Teil von 1.3.1. Konfiguration unverändert |

Wo der neue Code liegt: `tools/ascendancy-ai` (Daten, Training, Prüfung), `OpenTalk.kt` (wer antwortet, was darf ein Modell sagen), das Paket `npc` und `NpcModelSection.kt` in der App, `tools/npcmodel/npcmodel.cpp` (mehrere Entwürfe).

---

## Vorheriger Stand 1.3.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v1.3.0-player-experience` |
| Ausgangscommit | `136f92b` (`claude/v1.2.0-living-galaxy-quality`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `1.3.0`, Build `30` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit einem neuen optionalen Feld (`seen` an der Spielhilfe), Transportarchiv 1 |
| Grafik | 311 geprüfte Laufzeitdateien, unverändert. [Inventar](ART_INVENTORY.csv) |
| Native Bibliotheken | `libnpcmodel.so` und `libnpcmodel_dot.so` für arm64, für x86_64 nur in Debug-Builds, aus festem Stand von llama.cpp. [Sprachmodell](SPRACHMODELL_V1.3.md) |
| Signatur | Nicht Teil von 1.3.0. Konfiguration unverändert, letzte signierte Basis bleibt Build 20 / 0.4.4 |

Wo der neue Code liegt: `PlayerJourney.kt` (was jetzt dran ist), `FirstSteps.kt` (Tagesziele, Tagesabschluss, Veränderungen) und `OpenTalk.kt` in der Simulation; `HubView.kt`, `MoreView.kt`, `NpcModelSection.kt` und das Paket `npc` in der App; `tools/npcmodel` für die native Brücke; `.github/workflows/npc-model.yml` für den Nachweis des Modells.

[Umsetzungsbericht mit Restliste](V1.3_IMPLEMENTATION_REPORT.md) · [Funktionen und Wege](FUNKTIONEN_UND_WEGE_V1.3.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md)

---

## Vorheriger Stand 1.2.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v1.2.0-living-galaxy-quality` |
| Ausgangscommit | `ab27abd` (Grafikstand auf 1.1.0 `f24b7cd`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `1.2.0`, Build `29` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit neuen optionalen Feldern (`reaction` am Dienst, `effect` am Ergebnis eines Auftrags), Transportarchiv 1 |
| Grafik | 311 geprüfte Laufzeitdateien, 298 davon unverändert. [Inventar](ART_INVENTORY.csv), [Übergabe](ART_HANDOFF_CHATGPT_V120.md) |
| Signatur | Nicht Teil von 1.2.0. Konfiguration unverändert, letzte signierte Basis bleibt Build 20 / 0.4.4 |

Wo der neue Code liegt: `DayBoard.kt`, `Reactions.kt`, `BattleWatch.kt`, `ai/PersonTalk.kt`, `ai/Spelling.kt` in der Simulation; `DayOffers.kt` in der App; `tools/audio/listen.py` und `.github/workflows/audio-record.yml` für die Tonaufnahme.

[Umsetzungsbericht mit Restliste](V1.2_IMPLEMENTATION_REPORT.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md)

---

## Vorheriger Stand 1.1.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v1.1.0-galactic-immersion` |
| Ausgangscommit | `67675cb` (`claude/v1.0.0-the-living-galaxy`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `1.1.0`, Build `28` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit neuen optionalen Feldern, vor allem `home` und der Aufgabe eines Gefechts, Transportarchiv 1 |
| Grafik | 298 geprüfte Laufzeitdateien, unverändert. [Inventar](ART_INVENTORY.csv), [Bilderliste](V1.1_ART_BRIEFING.md) |
| Signatur | Nicht Teil von 1.1.0. Konfiguration unverändert, letzte signierte Basis bleibt Build 20 / 0.4.4 |

Wo der neue Code liegt: `Home.kt` im Modell; `NpcDay.kt`, `DayWords.kt`, `HomeDesk.kt`, `DayOne.kt`, `Strategy.kt`, `BattleTasks.kt`, `TaleShelf.kt`, `ai/FactTalk.kt`, `ai/FollowUp.kt`, `ai/OrderForm.kt`, `ai/HomeTalk.kt` in der Simulation; `Frames.kt` im Designsystem; `PersonalQuartersView.kt`, `FrontViews.kt`, `ClassStanding.kt`, `CommandView.kt`, `audio/CueMix.kt` in der App; gemeinsame Abläufe für Prüfrechner und Emulator in `app/src/sharedTest`.

[Restliste](V1.1.0_PROGRESS.md#restliste) · [Anforderungen](V1.1_REQUIREMENTS_MATRIX.md) · [Testbericht](V1.1_TEST_REPORT.md) · [Oberfläche](V1.1_UX_AUDIT.md) · [Balance](V1.1_BALANCE_REPORT.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md)

---

## Vorheriger Stand 1.0.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v1.0.0-the-living-galaxy` |
| Ausgangscommit | `0050343` (`codex/v0.8.0-retro-portrait-refresh`, Grafik auf 0.8.0) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `1.0.0`, Build `27` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit neuen optionalen Feldern `council`, `tales`, `visited`, `succession`, `systemNotes`, Transportarchiv 1 |
| Grafik | 298 geprüfte Laufzeitdateien, keine neue in 1.0.0. [Inventar](ART_INVENTORY.csv), [Prüfung der 32 erneuerten](V1.0_ART_CHECK.csv) |
| Letzte signierte Basis | Build 20 / 0.4.4 aus `a65c903`. Für 1.0.0 gibt es keine signierte APK (**SIGNING BLOCKED**). |

Wo der neue Code liegt: `Council.kt`, `Tales.kt`, `Succession.kt` im Modell; `CouncilDesk.kt`, `TaleDesk.kt`, `TaleBook.kt`, `SuccessionDesk.kt`, `Intel.kt`, `ai/Phrasebook.kt` in der Simulation; `CouncilViews.kt`, `TaleViews.kt`, `SuccessionViews.kt`, `battle/CameraGuide.kt` in der App. Abläufe, die auf dem Prüfrechner und auf Android laufen, stehen in `app/src/sharedTest`.

[Restliste](V1.0.0_PROGRESS.md) · [Anforderungen](V1.0_REQUIREMENTS_MATRIX.md) · [Testbericht](V1.0_TEST_REPORT.md) · [Oberfläche](V1.0_UX_AUDIT.md) · [Kanonprüfung](V1.0_LORE_CHECK.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md)

---

## Vorheriger Stand 0.8.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v0.8.0-galactic-immersion-premium` |
| Ausgangscommit | `32d327e` (`claude/v0.7.0-command-living-galaxy`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `0.8.0`, Build `26` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit neuem optionalen Feld `affairs`, Transportarchiv 1 |
| Grafik | 258 geprüfte Laufzeitdateien, davon 35 neu. [Inventar](ART_INVENTORY.csv) |
| Letzte signierte Basis | Build 20 / 0.4.4 aus `a65c903`. Für 0.8.0 gibt es keine signierte APK (**SIGNING BLOCKED**). |

Wo der neue Code liegt: `Affairs.kt` im Modell, `AffairDesk.kt`, `ai/DutyTalk.kt` und `StaffDesk.kt` in der Simulation, `AffairViews.kt`, `GroundCanvas.kt` und `SpaceBackdrop.kt` in der App, `tools/art/` für die Bilder.

[Nachweise und Restplan](V0.8.0_PROGRESS.md) · [Kanonprüfung](V0.8.0_LORE_AUDIT.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md) · [QA](QA_MATRIX.md)

---

## Vorheriger Stand 0.7.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v0.7.0-command-living-galaxy` |
| Ausgangscommit | `5bb41ee` (`claude/v0.6.0-living-galaxy-premium`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `0.7.0`, Build `25` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit optionalen Feldern `servicePlan` und `staffTasks`, Transportarchiv 1 |
| Grafik | 223 geprüfte Laufzeitdateien im Manifest |
| Letzte signierte Basis | Build 20 / 0.4.4 aus `a65c903`. Für 0.7.0 gibt es keine signierte APK (**SIGNING BLOCKED**). |

[Nachweise und Restplan](V0.7.0_PROGRESS.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md) · [QA](QA_MATRIX.md)

---

## Vorheriger Stand 0.6.0

| Merkmal | Stand |
| --- | --- |
| Entwicklungsbranch | `claude/v0.6.0-living-galaxy-premium` |
| Ausgangscommit | `85c3146e1bd456670e74518bdddca695a03c110d` (`codex/v0.5.0-parallel`) |
| App-ID, Gradle-Version | `com.goldenunicorn24.republicascendancy`, `0.6.0`, Build `24` |
| Spielstand | Datenbankschema 1, Spielstandformat 16 mit optionalem Feld `servicePlan`, Transportarchiv 1 |
| Grafik | 223 geprüfte Laufzeitdateien im Manifest |
| Letzte signierte Basis | Build 20 / 0.4.4 aus `a65c903`. Für 0.6.0 gibt es keine signierte APK (**SIGNING BLOCKED**). |

Neu in 0.6.0: tonale Umgebungsklänge nach Ort, Rollenkarten für die Begleitfigur, offizielle Zuteilung in der ersten Stunde, geführter erster Tag, Dienstplan mit Tagesbilanz, Dienstabsprachen im Chat, vier eigene Quartierbilder. Wo der Code liegt: `CompanionRoles.kt`, `assignment/Arrival.kt` und `ServicePlan.kt` im Modell, `ServiceDesk.kt`, `DayPlanner.kt` und `ai/ServiceIntent.kt` in der Simulation, `FirstDayView.kt` und `audio/AudioScenes.kt` in der App.

[Nachweise und offene Punkte](V0.6.0_PROGRESS.md) · [Fahrplan](MASTER_ROADMAP.md) · [Entscheidungen](DECISIONS.md) · [QA](QA_MATRIX.md) · [Designsystem](design-system/README.md)

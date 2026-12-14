# Premium UI & Visual Review · RepublicOS 2.0 -> 5.0 (V0.1.1 – V0.2.3)

> **V0.2.2 Update (RepublicOS 4.0 · Premium Experience):** Das vollständige Screen-Inventar, die 10-teilige Premium-Button-Familie, die 88 integrierten Laufzeit-Grafiken, Klonkriegs-Embleme, Entscheidungs-Sheets, Steuerzentrale und alle 37 gerenderten Aufnahmen sind in [`docs/V0.2.2_UI_AUDIT.md`](V0.2.2_UI_AUDIT.md), [`docs/REPUBLIC_OS_4_DESIGN_SYSTEM.md`](REPUBLIC_OS_4_DESIGN_SYSTEM.md) und [`docs/qa/v0.2.2/`](qa/v0.2.2/) dokumentiert.
>
> **V0.2.1 Update (RepublicOS 3.0 · The Face of the Republic):** Das V0.2.1-Audit bleibt in [`docs/V0.2.1_VISUAL_REVIEW.md`](V0.2.1_VISUAL_REVIEW.md) erhalten. Nachfolgend bleibt die V0.1.1-Referenzdokumentation vollständig erhalten.

Dieser Bericht dokumentiert die visuelle und funktionale Überarbeitung von **STAR WARS – REPUBLIC: ASCENDANCY** von der technisch orientierten V0.1 Foundation zu **V0.1.1 – Premium Visual Experience** auf Basis echter gerenderter Android-Compose-Aufnahmen und Kontaktbögen.

---

## 1. Vorher / Nachher – Hauptmenü & Markenauftritt

![Vorher-Nachher-Vergleich Hauptmenü](qa/before-after-hauptmenue.png)

| Bereich | V0.1 Foundation (Vorabnahme) | V0.1.1 RepublicOS 2.0 |
| --- | --- | --- |
| **Szene** | Generischer Exoplanet ohne Schiffe | Cinematische 3D-Flottenszene (`scene.orbital-dawn`): Venator mit Doppelbrücke, Arquitens & Eskorte im Orbit |
| **Typografie & Kontrast** | „REPUBLIC“ in dunkler Farbe auf dunklem Grund (Kontrastfehler); Settings-Button kaum erkennbar | Eigenständiger `STAR WARS · REPUBLIC ASCENDANCY`-Schriftzug in strahlendem Weiß/Republik-Blau mit rotem Marine-Akzent und mehrstufigem Dunkel-Scrim |
| **Kampagnenvorschau** | Nur reiner Textzeilen-Hinweis unter dem Button | Eigene Vorschaukarte mit Kommandanten-Medaillon, Name, Datum (`22 VSY · Tag 5 · 04:00`), Schiffsanzahl und prominentem `Fortsetzen`-CTA |
| **App-Icon & Splash** | Einfaches dünnes Sechseck mit „R“-Strichzeichnung | Adaptives Launcher-Icon (`ic_launcher`) und dunkler Android-12+-Startbildschirm mit 8-strahligem Republik-Marine-Emblem |

---

## 2. Asset-Qualitätsprüfung (Kontaktbögen)

Alle 16 aktiven Laufzeit-WebP-Assets wurden im Kontaktbogen auf Silhouettentreue, korrekte Klassenmerkmale, konsistenten Dreiviertelwinkel, Lichtführung, Kantenfreistellung (null grüner Chroma-Saum) und Lesbarkeit im Listenmaßstab geprüft:

- **Pilot-Schiffsklassen (`Venator`, `Arquitens`, `Pelta`):** [contact-sheet-ships.png](qa/contact-sheet-ships.png)
  - `ship.venator`: Eindeutige Doppelbrücke, roter Hangarstreifen, seitliche Rumpfeinschnitte, Deck-Turbolaser, Republik-Markierungen.
  - `ship.arquitens`: Eindeutig gegabelter Bug, drei Hecktriebwerke, kompakte Brücke, Republik-Streifen.
  - `ship.pelta`: Erstes Generierungsmodell verworfen und neu gerendert, bis die kanonische kompakte Form (ohne hohen Turm, geschwungene Stabilisatorflügel, seitliche Dockingringe, 3 Triebwerksgondeln) exakt stimmte.
- **Szenen & Kernwelten (`Orbital Dawn`, `Kuat`, `Vulpter`, `Coruscant`):** [contact-sheet-scenes-systems.png](qa/contact-sheet-scenes-systems.png)

---

## 3. Bildschirm-für-Bildschirm-Audit (Hoch- & Querformat)

### Hauptbereiche im Hochformat (360 × 800 dp)

1. **Heute (`03-heute.png`):** Kommandozentrale mit Kuat-Orbitalring-Hero, Korridor-Vulpter-Statusbadge, Dienstkonto-Telemetrie (`14.000 Credits`, `260 Legierung`, `180 Treibstoff` + tägliche Zuteilungsraten), aktiver Flottenkarte mit schwebendem 3D-Venator-Cutout, Werftkarte und HoloNet-Kurzmeldungen.
2. **Galaxis (`04-galaxis.png`):** Strategische Sternenkarte mit mehrschichtigem Sternenhintergrund, dezenten Fraktions-Einfluss-Halos, Sektorringen, leuchtenden Hyperraumkorridoren, gestrichelten CIS-Sperrrouten, Flotten-/Werft-Indikatoren und kollisionsfreien Beschriftungen aller 10 Systeme.
3. **Verbandsakte (`05-flotte.png`):** Vollbild-Detailseite ohne verschachtelte Bottom Sheets; großer 3D-Venator-Cutout im Header, Zusammensetzungs-Pill (`1× Venator · 1× Arquitens · 1× Pelta`), `SegmentedTabs`, Standort-Link und Schiffskarten mit echten 16:9-Vorschaubildern und Rumpfintegritätsbalken.
4. **Schiffsakte (`06-schiff-venator.png`):** Prominenter 16:9-Venator-Hero mit kontrolliertem Scrim, `Einsatzbereit`-Badge, Rumpfintegritäts-Fortschrittsbalken (`98 %`), Standort/Indienststellung, Verbands- und Kommandanten-Verknüpfung (`Ilyra Vey`), orthografische 2D-Taktik-Draufsicht auf taktischem Gitter sowie klar als „Noch nicht simuliert (Geplant ab V0.3)“ markierte Vorbereitung der späteren Schiffssysteme.
5. **Orbitalwerft Kuat (`07-werft-kuat.png`) & Bauauftrag (`08-bauauftrag-arquitens.png`):** Kuat-Ring-Hero, Dienstkonto-Übersicht, Schiffskatalog mit 3D-Illustrationen und Verfügbarkeits-Badges (`Budget fehlt` / `Verfügbar`) sowie übersichtlicher Vorher-/Nachher-Budgetvergleich (`14.000 → 9.200 Cr`, `260 → 170 Leg.`) und Bauzeit vor Bestätigung.
6. **HoloNet (`09-holonet.png`):** Native Kommunikationsansicht mit Suchfeld, Kategorienfiltern, Ungelesen-Zähler und -Indikatorpunkten sowie realen Absendern aus `world.people` (`Dara Tal`, `Ilyra Vey`, `Arun Keth`).
7. **Profil (`10-profil.png`):** Dienstakte mit Porträt-Upload/Ändern-Zugang (interaktiver Pan-/Zoom-Zuschnitt), Vollmachten-Badges, Dienstkonto-Link, Kampagnensteuerung und Personalverzeichnis.

### Adaptives Querformat (840 × 412 dp)

- **Heute Querformat (`12-heute-querformat.png`):** 86-dp-`NavigationRail` mit Republik-Wappen, kompakte Inline-Zeitsteuerung (`Pause | 1× | 5× | 20× | 100×`) ohne doppelte Buttons, zweispaltige Brückenübersicht.
- **Galaxis Querformat (`13-galaxis-querformat.png`):** Große Sternenkarte links mit frei positionierter Top-Right-Zoom-/Zentrierungsleiste (keine Überdeckung von `Ryloth`), `Systemverzeichnis` als rechte Seitenleiste.
- **Verwalten + Verbandsakte Master-Detail (`14-flotte-querformat.png`):** Gleichzeitige Übersicht von Dienstkonto/Raumflotte links und eingebetteter Verbandsakte rechts ohne redundante Kopf-Zeitsteuerung.

### Barrierefreiheit & Große Schrift (360 dp @ 1,35× `fontScale`)

- **Große Schrift (`15-heute-grosse-schrift.png`):** Durch Umstellung des Lagebriefing-Kopfes auf `FlowRow`, kompaktere `ResourceMetric`-Anordnung und sauberes Ellipsis-Handling in der `NavigationBar` bleiben zentrale Inhalte und Buttons auch bei 360 dp Breite und 1,35× Schriftgröße vollständig bedienbar und überlappungsfrei.

---

## 4. Ursachenanalyse der fehlgeschlagenen P01-Instrumentierungstests

In V0.1 brachen beide Instrumentierungsläufe (`:app:connectedDebugAndroidTest`, `:core:data:connectedDebugAndroidTest`) mit `INSTRUMENTATION_RESULT: shortMsg=Process crashed.` ab. Die systematische Analyse identifizierte drei Faktoren:

1. **Umgebungsursache (P01-Software-Emulator ohne KVM):** Systemprotokolle zeigten wiederholte Startzeitüberschreitungen in Android-Systemdiensten, sodass selbst der UI-freie `SaveDatabaseTest` vor Testbeginn abbrach.
2. **Code-Bug in `CampaignFlowTest.kt`:** `compose.onNodeWithText("Orbitalwerft Kuat").performScrollTo()` und `Speicherstände` adressierten Elemente innerhalb einer `LazyColumn` (`CampaignList`). `performScrollTo()` funktioniert jedoch nur für `verticalScroll`, nicht für noch nicht komponierte `LazyColumn`-Einträge. **Behoben** durch `testTag("campaign_list")` + `performScrollToNode(...)`.
3. **Abhängigkeit in `:core:data`:** `core/data/build.gradle.kts` deklarierte `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"` ohne explizit gepinnte `androidx.test:runner`-Abhängigkeit. **Behoben** durch explizite `androidTestImplementation("androidx.test:runner:1.6.2")`.

Zusätzlich verhindert die neue Guard-Logik auf `ValueAnimator.areAnimatorsEnabled()` im Hauptmenü, dass Endlosanimationen `compose.waitForIdle()` in UI-Tests blockieren.

---

## 5. Im Audit gefundene und direkt behobene Detailpunkte

Während der visuellen Kontrolle der ersten gerenderten V0.1.1-Screenshots wurden 9 konkrete Detailmängel entdeckt und vor Abschluss behoben:
- Abschneiden von `Legierung` und `Treibstoff` in `BalanceStrip` bei 360 dp → Icon neben den Zahlenwert verschoben, volle Label-Breite.
- Überlappendes `Systemverzeichnis` + `CIS`-Umbruch auf 360 dp → Legende sauber unter die Überschrift gesetzt.
- Leichte Berührung der Beschriftungen `Coruscant` und `Kuat` bei 1,0× Zoom → gezielter horizontaler Label-Versatz (bei exakt verankerten Stern-Knoten).
- Abschneiden von `Indienststellung` in `ShipFile` → prägnantes `In Dienst seit` mit ausgewogenen Spaltengewichten.
- Standard-Material3-helle Snackbar auf dunklem OLED-Hintergrund → eigenes dunkles RepublicOS-Snackbar-Theme.
- Verdrängung des `Aktiv`-Badges im Karriere-Panel bei `Neues Spiel` → `Modifier.weight(1f)` ergänzt.
- Umbruch von `Speicherständ\ne` im Fortsetzen-Hauptmenü bei 360 dp → Button-Gewichte auf `0.95f` / `1.15f` optimiert.
- Überdeckung von `Ryloth` durch die Zoom-Leiste im Querformat → Zoom-/Zentrierungsleiste in den freien oberen rechten Quadranten (`Alignment.TopEnd`) verlegt.
- Doppelte `Pause`-Schaltfläche im Querformat → kompakte Inline-Geschwindigkeitsleiste + Uhr-Icon ohne Dopplung; eingebettete Master-Detail-Akte blendet redundante Zeit-Pill aus.

---

## 6. Offene Punkte für Folge-Meilensteine

- Ausführung der reparierten `connectedDebugAndroidTest`-Suite auf einem physischen Android-Gerät bzw. KVM-Emulator inkl. TalkBack-Durchgang und realen Frame-Timing-/Kaltstart-Messungen.
- Batch-2+-Grafiken (NPC-Porträts `portrait.vey`/`portrait.tal`, restliche 7 Systeme, weitere republikanische/separatistische Schiffsklassen, Jäger und Bodeneinheiten) nach Erneuerung des Bildgenerierungs-Kontingents.
- Vollständige Auslagerung aller UI-Strings für englische Lokalisierung.

## 0.2.3 · Pilotvergleich

| Ansicht | Referenz | Aktueller Lauf | Beobachtung |
| --- | --- | --- | --- |
| Heute | [0.2.2](qa/v0.2.2/03-heute.png) | [0.2.3](qa/v0.2.3/03-heute.png) | Initialen statt eines fremden Gesichts beim Überspringen. Name und Rang können umbrechen. Dienstkonto ohne drei Unterkarten. |
| Personalakte | [0.2.2](qa/v0.2.2/21-personalakte.png) | [0.2.3](qa/v0.2.3/21-personalakte.png) | Vollständiger Flottenkapitän, sichtbare Herkunft, aktueller Standort und direkte Organisation. |
| Verband | [0.2.2](qa/v0.2.2/05-flotte.png) | [0.2.3](qa/v0.2.3/05-flotte.png) | Freigestelltes Schiff, benannte Führung, Schiffszeilen mit Trennlinien. |
| Bestellung | [0.2.2](qa/v0.2.2/08-entscheidung-schiff-bestellen.png) | [0.2.3](qa/v0.2.3/08-entscheidung-schiff-bestellen.png) | Die erste Pilotaufnahme zeigte unten nur einen Teil der Bestätigung. Das vollständig geöffnete Sheet zeigt Kosten, Restbeträge und beide Aktionen. |

Die Bilder stammen aus Robolectric Native Graphics. Die Dialogaufnahme setzt die echte Dialogansicht über die abgedunkelte Activity. Das ist keine Aufnahme vom Gerät. Der Vergleich erfasst die gezeigten Zustände. Für TalkBack, reduzierte Bewegung, alle Kombinationen aus Größe und Schrift und die Bedienung auf physischer Hardware steht eine vollständige Abnahme aus.

## 0.2.3 · Flottenbefehle auf 360 dp

[Gründung](qa/v0.2.3/33-flottille.png) und [Transfer](qa/v0.2.3/34-transfer.png) verwenden dieselbe Akte. Die horizontal scrollbare Auswahl zeigt auf kleinen Geräten nur einen Teil der letzten Option. Die Transferaufnahme zeigt die ausgewählte Consular, Zielorganisation und verbleibende Anzahl. [Versorgung](qa/v0.2.3/35-versorgung.png) und [Reparatur](qa/v0.2.3/36-reparatur.png) zeigen aufeinanderfolgende Kontostände mit sechs verbrauchten Treibstoffeinheiten. Beim zweiten Schritt ist die Werft vier Stunden gebunden. Der Text des Dienstkontos bricht um, beide Aktionen bleiben sichtbar.

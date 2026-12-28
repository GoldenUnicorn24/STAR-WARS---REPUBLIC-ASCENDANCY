# Changelog

## [1.5.0] · Lebendige Galaxis und Kommando (Build 33, Speicherformat 17)

- **Dienstmappe.** Auftrag, Termine, freie Stunden, offene Entscheidungen und Bestellungen auf einer Seite. Überschneidungen stehen oben.
- **Dein Stab.** Stellvertretung, Operationen, Logistik, Aufklärung und Ausbildung lassen sich besetzen. Jeder Posten berichtet aus dem Spielstand und schlägt etwas vor. Mit Vollmacht erledigt er Nachschub und Reparatur selbst, bis zu einer festen Summe.
- **Einsatzfolgen.** Bis zu fünf Einsätze in einem Befehl. Scheitert eine Stufe, hält die Folge an und du entscheidest.
- **Gefecht mit Teilsystemen.** Schildgenerator, Hangar, Sensoren, Antrieb und Geschütze lassen sich gezielt beschießen und fallen wirklich aus. Schiffe treffen nur, was die eigene Seite sieht. Energie lässt sich verteilen, Schilde laden nach Ruhe wieder.
- **Offiziere sofort entscheiden lassen.** Rechnet dasselbe Gefecht mit denselben Werten bis zum Ende.
- **Nachbesprechung.** Verlauf beider Seiten, wichtige Momente, Schäden je Schiff und Teilsystem, Reparatur mit einer Taste.
- **Flottenakademie und Gefechtslabor.** Üben kostet Zeit und Geld, aber kein Schiff. Im Labor wählst du beide Seiten frei.
- **Verbandsvorlagen.** Zusammenstellung merken, vergleichen, fehlende Schiffe bestellen.
- **Ereignisse der Region.** Zehn Ketten mit mehreren Phasen, von Notruf bis Wiederaufbau, mit Sperrfrist gegen Wiederholung und eigenem Journal.
- **Ausbau.** Docks, Lager, Lazarett, Wohnraum, Wache und Schule mit Bauzeit, Unterhalt und Wirkung.
- **Ressort.** Eine zivile Laufbahn mit eigener Region, eigenem Geld, acht Arten von Vorhaben und regelmäßigem Zeugnis.
- **An Bord.** Brücke, Hangar, Technik, Krankenstation, Kantine und Quartier, mit dem, was dort gerade los ist.
- **Andere machen Karriere.** Beförderung, Versetzung, Ruhestand, Wechsel in andere Dienste, Freundschaften und Rivalitäten.
- **HoloNet.** Unterhaltungen nach Kommando, Kollegen, Freunde und Privat.
- **Schwierigkeit und eigene Szenarien.** Ruhig, Ausgewogen, Fordernd. Einen Start als Datei speichern und wieder öffnen, ohne eine Karriere anzufassen.
- **Dienstkonto.** Anfang, Ein- und Ausgaben nach Grund, Ende und Reichweite der letzten 30 Tage. Darunter, was gerade fehlt.
- **Behoben:** Eigene Entscheidungen standen im Kontoauszug als „Wöchentliche Handelsabgabe“.
- **Behoben:** Ausschussdienst und Admirale bekamen als ersten Dienst eine Brückenwache.
- Spielstände von 0.4.4 bis 1.4.0 laden. Laufende Gefechte enden nach ihren alten Regeln.

[Umsetzungsbericht](docs/V1.5_IMPLEMENTATION_REPORT.md) · [Messungen](docs/PERFORMANCE_V1.5.md) · [Deine ersten zehn Minuten](docs/ANLEITUNG_V1.5.0.md) · [Funktionen und Wege](docs/FUNKTIONEN_UND_WEGE_V1.5.md)

## [1.4.0] · Zwischenstand (Build 32, Speicherformat 16)

- **Kürzere Verwaltung.** Verband in acht Bereichen mit ihrem Stand, Organisationen mit passenden Stellen zuerst.
- **Schnellere Welt.** Ein Tag rechnet je nach Laufbahn 23 bis 28 % kürzer.
- **Rauschen eingrenzen.** Unter Einstellungen, Ton: Stille und ein gerechneter Ton zum Vergleich.
- **Behoben:** Eine Taste kündigte acht Klone an, sechs kamen. Das Verzeichnis bot Posten unter dem eigenen Amt an.

[Umsetzungsbericht](docs/V1.4_IMPLEMENTATION_REPORT.md)

## [1.3.1] · ASCENDANCY AI 0.1 (Build 31, Speicherformat 16)

- **Eigenes Sprachmodell.** ASCENDANCY AI 0.1 beantwortet beiläufige Sätze in Einzelgesprächen. 99 MB, ohne Netz, wird getrennt übergeben und selbst ausgewählt. Es ist ein Feintuning von GerPT2, keine eigene Erfindung von Grund auf.
- **Weniger Antworten am Thema vorbei.** Mit dem Modell gibt das Spiel auch die Sätze ab, bei denen seine Regeln nur geraten haben. Befehle, Dienst, Termine, Nähe und Kummer bleiben bei den Regeln.
- **Keine Wiederholung.** Was unter den letzten zwölf Sätzen des Modells war, zeigt es nicht noch einmal.
- **Einstellungen.** Der Abschnitt heißt ASCENDANCY AI und zeigt Status, Selbsttest mit Probesatz und Löschen. Im Chat steht „KI-Dialog“.
- EuroLLM und Qwen bleiben wählbar. Ohne Modell ist alles wie in 1.3.0.

[Bericht mit allen Messungen](docs/ASCENDANCY_AI_0.1_REPORT.md) · [Einrichten](docs/ANLEITUNG_ASCENDANCY_AI.md)

## [1.3.0] · Klarheit (Build 30, Speicherformat 16)

- **Zentrale.** Oben steht eine Sache: das Wichtigste, das du gerade tun kannst, mit einem Satz und einer großen Taste. Darunter vier Wege, höchstens drei andere Möglichkeiten und dein Tag. Alles Übrige liegt im Lagebild.
- **Fünf feste Bereiche.** Zentrale, Galaxis, Kommando, Karriere, Mehr, für jede Laufbahn gleich. Das HoloNet öffnet sich oben rechts. „Zurück“ führt zuerst zur Zentrale und nicht mehr aus der Kampagne.
- **Geführt oder frei.** Neue Karrieren beginnen mit einer Ankunft, Tageszielen für drei Tage, kurzen Hinweisen und einer Zusammenfassung am Morgen. Abschaltbar, jederzeit. Alte Spielstände werden einmal gefragt.
- **Was sich geändert hat.** Nach jedem Schritt stehen Zeit, Erfahrung, Vertrauen und Bereitschaft da, verglichen und nicht angekündigt.
- **Personal.** Begleitung, Vorgesetzte, Stab und Bekannte an einem Ort. Auf der Personenseite ist „Kontakt aufnehmen“ die Haupttaste, mit Grund und Ausweg, wenn es nicht geht.
- **Kommando ohne Kommando.** Wer nichts führt, sieht Auftrag, Laufbahn, Training und Stellen statt leerer Register.
- **HoloNet.** Was eine Handlung braucht zuerst, dann Neues, dann Gelesenes. Alte Alarme heißen nach drei Tagen nicht mehr dringend.
- **Begriffe.** 32 Fachwörter kurz erklärt.
- **Auftragskarte.** Sagt in Alltagssprache, was zu tun ist. Fehlt dem Verband etwas, führt die Taste dorthin.
- **Offline-Sprachmodell, experimentell.** Ausgeschaltet. Wer selbst eine geprüfte Modelldatei auswählt, bekommt auf beiläufige Fragen eigene Sätze statt „Da bin ich überfragt“. Fakten und Befehle bleiben bei den Regeln. [Einzelheiten](docs/SPRACHMODELL_V1.3.md)
- Nach dem ersten gemeinsamen Dienst stehen Ergebnis und Taste zuerst. Kein gleicher Dienst mehr zweimal am selben Tag, Reiter im HoloNet laufen bei doppelter Schrift nicht mehr über.
- Spielstände aus 0.4.4 bis 1.2.0 laden.

[Umsetzungsbericht](docs/V1.3_IMPLEMENTATION_REPORT.md) · [Deine ersten zehn Minuten](docs/ANLEITUNG_V1.3.0.md) · [Funktionen und Wege](docs/FUNKTIONEN_UND_WEGE_V1.3.md)

## [1.2.0] · Living Galaxy Quality (Build 29, Speicherformat 16)

- **Dein Tag bietet etwas an.** Höchstens zwei Dienste und eine freie Stunde, für jede der vierzehn Laufbahnen, jeweils mit Anlass aus der Welt. Vorschau vor dem Eintragen, Ergebnis danach, und die andere Person sagt etwas dazu.
- **Fünf neue Dienste.** Dienstgespräch, gemeinsame Übung, gemeinsame Schicht, Vorräte durchgehen, Gespräch vor der Sitzung. Alle mit Wirkung und Pause dazwischen.
- **Deine Geschichte.** Zuteilung, erster gemeinsamer Dienst, bestandene Prüfung, beherrschte Fächer und besondere Abende stehen einmal darin, auf der eigenen Seite und als „Euer Weg“ in der Akte.
- **Gespräche.** Figuren beantworten Fragen nach Name, Rang, Schiff, Aufgabe, Alter, Seite und Vorgesetzten aus der Kampagne. Vertippte Wörter werden erkannt, „heute nicht, aber morgen um sechs“ und „geht auch zwei Stunden früher?“ auch. Was es in dieser Galaxis nicht gibt, kennt niemand.
- **Kein Befehl aus einer Meinung.** „Halten Sie einen Angriff für klug?“ und „Der Angriff wird abgeblasen“ bereiteten bisher einen Angriff vor. Jetzt nicht mehr.
- **Einsätze.** Die Lage nennt den Auftrag, nicht nur den Orbit. Ausgang und Bericht beantworten zwei Fragen getrennt: Auftrag erfüllt? Orbit gehalten? Der Bericht nennt, was gebucht wurde.
- **Gefecht.** Frachter fliegen in zwei versetzten Reihen statt übereinander und sind kleiner als ihre Begleitung. Die Zeile im Gefecht zeigt zuerst, was brennt.
- **Träger.** Staffeln sind ihren Preis wert. Gemessen mit gleichem Geld, zwölf Startwerten und gleichem Abstand.
- **Karte und Nachrichten.** Die Zeichen der drei Seiten stehen auf der Karte, die ganze Legende eine Berührung weiter. Die eigene Vorgeschichte ist keine Nachricht mehr.
- **Bilder.** Dreizehn neue Motive aus dem Grafikstand von ChatGPT, jedes auf seiner Seite geprüft.
- Spielstände aus 0.4.4 bis 1.1.0 laden.

[Umsetzungsbericht](docs/V1.2_IMPLEMENTATION_REPORT.md) · [Erste Schritte](docs/ANLEITUNG_V1.2.0.md)

## [1.1.0] · Galactic Immersion (Build 28, Speicherformat 16)

- **Neue Oberfläche.** Graphit und Sand, eine Hauptsache je Seite, der Tag als Linie mit Uhrzeiten. Elf Seiten sind im Aufbau neu. Zwölf gemessene Wege: sechs kürzer, sechs gleich.
- **Begleitung.** Rolle, Begegnung und eine Vorschau des ersten Tages. Was nicht geht, wird erklärt.
- **Menschen.** Alle haben Dienst, freie Zeit und Schlaf, eine Stimmung mit Grund und eigene Vorhaben. Ihre Antworten richten sich danach.
- **Privatleben.** Wohnen, einladen, gemeinsame Abende und Vorhaben, Abstand und Trennung. Ein Nein bleibt ein Nein.
- **Gespräche.** Fragen nach Zahlen und Orten werden nachgeschlagen, kurze Nachfragen behalten ihr Thema, „der andere“ wird gefunden oder nachgefragt, zwei Fragen bekommen zwei Antworten, Zweifel und Berichte sind keine Befehle.
- **Geschichten.** Vier große, acht persönliche und drei Reiseereignisse.
- **Gefechte.** Konvoi decken, Depot räumen, Nachschub abfangen. Kräfteverhältnis, Aufgabe und Leiste aller Schiffe im Bild.
- **Balance.** Schwärme kleiner Kreuzer gewinnen nicht mehr alles, die Separatisten sind ein Gegner. Ein geschlagenes Regiment kommt nach Hause.
- **Politik und Lage.** Drei neue Anträge, ein zweiter Weg nach einer Ablehnung, erkennbare Ziele jeder Seite.
- **Ton.** Torpedo, Start und Überladung ohne Rauschen, lauter gemischt, stumm beendet jeden Spieler. Noch ohne Hörprobe auf einem Telefon.
- **Behoben.** Ton aus und sofort wieder an ließ die Musik für immer still. Ein Wechsel der eigenen Laufbahn machte aus dem Padawan einen Commander. Bei doppelter Schrift lag Text übereinander. Wer unter dir dient, steht nicht mehr als Vorgesetzte in deiner Befehlskette. Alte Spielstände mit laufendem Bauauftrag ließen sich nach einer Preisänderung nicht öffnen.
- Spielstände aus 0.4.4 bis 1.0.0 laden.

[Stand und Restliste](docs/V1.1.0_PROGRESS.md) · [Testbericht](docs/V1.1_TEST_REPORT.md) · [Erste Schritte](docs/ANLEITUNG_V1.1.0.md)

## [1.0.0] · The Living Galaxy (Build 27, Speicherformat 16)

- **Politik und Diplomatie.** Ein Ausschuss mit echten Personen: Petition, Antrag, Gespräche, Abstimmung, Umsetzung und Folgen. Handel, Versorgung und örtliche Waffenruhe werden verhandelt, mit Gegenangebot, Laufzeit und Kündigung.
- **Geschichten.** Achtzehn Handlungen mit mehreren Kapiteln und mindestens zwei Enden: vier große, elf persönliche, drei auf Reisen.
- **Laufbahnen.** Jeder der vierzehn Wege hat einen frühen, mittleren und späten Schritt. Neu ist der Einstieg im Ausschussdienst.
- **Karte.** Frontlinie, eigener Standort, geplanter Weg, Umkehren unterwegs, eigene Notizen, Angaben mit Quelle und Alter, gemerkte Ebenen.
- **Gefecht.** Die Kamera folgt auf Wunsch, eine Handbewegung geht immer vor. Schnelle Auswahl von Schiffsgruppen.
- **Werft und Kontakte.** Schnellauftrag in zwei Berührungen, Kontaktfilter nach Erreichbarkeit, Seite, Beziehung, Rolle und Ort.
- **Gespräche.** Unbekannte Sätze werden über Ähnlichkeit verstanden, alles auf dem Gerät.
- **Bilder.** 40 weitere Bilder und 32 erneuerte Porträts aus dem Grafikstand von ChatGPT, in jeder Laufbahn andere Menschen.
- **Behoben.** Ein Bodenangriff lief bis zu acht Minuten weiter, obwohl alle zurückgerufen waren. Ein Angriff auf einen leeren Orbit blieb für immer offen. Eine zweifelnde Frage konnte einen Befehl vorbereiten. Zwei unaufgeforderte Nachrichten an einem Tag trotz „Selten“. Seitenwechsel holen nachgeladene Bilder jetzt immer auf den Hauptfaden zurück, vorher brachen Gerätetests dabei gelegentlich ab.
- Spielstände aus 0.4.4 bis 0.8.0 laden, geprüft mit Ständen, die diese Versionen selbst geschrieben haben.

[Stand und Restliste](docs/V1.0.0_PROGRESS.md) · [Testbericht](docs/V1.0_TEST_REPORT.md) · [Erste Schritte](docs/ANLEITUNG_V1.0.0.md)

## [0.8.0] · Galactic Immersion (Build 26, Speicherformat 16)

- **Bilder.** 27 neue Porträts und acht neue Szenen, eigene 3D-Arbeit. Höchstens fünf Figuren teilen sich ein Gesicht, vorher bis zu 24. Eigene Gesichter lassen sich beim Anlegen und in der Personalakte wählen.
- **Anliegen.** Personen kommen mit echten Problemen: Sicherheitslücke, Ausbildungsziel, stockende Lieferung, Bitte um Hilfe, Erschöpfung, Funkstille. Jede Entscheidung ändert etwas, und am Ende steht ein Ergebnis.
- **Stab.** Versorgungsflug und Unterstützung der Bodentruppen als neue Aufträge.
- **Gespräche.** Tippfehler, Uhrzeiten, Verneinung und Rückfragen werden besser verstanden. Eine Frage löst nie einen Befehl aus.
- **Oberfläche.** Kommando mit einer Reiterzeile und dem Stab im ersten Blick, Verbandsakte getrennt in Befehle und Verwaltung, mehr Platz auf Karte und Kontakten.
- **Gefecht.** Flüssiger im Raum, ruhigere Bodenkarte, Namen liegen nicht mehr unter Knöpfen oder Balken.
- **Bekannte Figuren.** 25 Akten geprüft, falsche Ränge und Einheiten berichtigt.
- **Behoben.** Ein vertriebenes Schiff in Reparatur konnte das Speichern verhindern. Alte Prüfungen gaben neue Empfehlungen frei. Ein niedrigerer Posten galt als Aufstieg.
- Spielstände aus 0.7.0 und älter laden unverändert.

[Stand, Nachweise und Restplan](docs/V0.8.0_PROGRESS.md) · [Erste Schritte](docs/ANLEITUNG_V0.8.0.md)

## [0.7.0] · Command & Living Galaxy (Build 25, Speicherformat 16)

- **Stab.** Neuer Bereich unter Kommando. Patrouille, Geleitschutz oder Stellung decken: Einschätzung, Auftrag, Rückfragen unterwegs, Bericht und Nachbesprechung mit echten Folgen.
- **Eigeninitiative.** Offiziere schlagen selbst Aufträge vor. Ohne deine Bestätigung passiert nichts.
- **Ziele über mehrere Tage.** Ausbildungsziel für Padawane, Führungsziel für Offiziere, jeweils mit praktischer Aufgabe und Bewertung.
- **Gewahrsam.** Neue Begegnungsrolle: Du bist für eine gefangene Person verantwortlich.
- **Ton.** Ruhig, Standard oder Kino mit einem Tippen.
- **Oberfläche.** Keine abgeschnittenen Reiter in Kommando und Planung, kompakte Startakte, abwechselnde Bilder, erklärte Karte, lesbarere Gefechte.
- Spielstände aus 0.6.0 und älter laden unverändert.

[Stand, Nachweise und Restplan](docs/V0.7.0_PROGRESS.md) · [Erste Schritte](docs/ANLEITUNG_V0.7.0.md)

## [0.6.0] · Living Galaxy, erster Tag (Build 24, Speicherformat 16)

- **Ton.** Die rauschenden Umgebungsspuren sind durch ruhige Klänge aus Tönen ersetzt. Der Ort bestimmt den Raum: Brücke, Tempel, Station, Quartier, Oberfläche. Atmosphäre ist bei neuen Installationen aus, gespeicherte Regler bleiben. Jeder Regler hat eine Probe, „Ton zurücksetzen“ stellt die empfohlenen Werte her.
- **Begleitung.** Eine Rollenkarte setzt Laufbahn, Rang, Posten und erste Begegnung zusammen. Padawan und Commander sind ab der ersten Stunde offiziell zugeteilt. Passt eine Rolle nicht, nennt das Spiel den Grund und eine Alternative.
- **Erster Tag.** Zuteilung, Begrüßung, erster gemeinsamer Dienst und Tagesbilanz, jederzeit überspringbar.
- **Dienstplan.** Lektion, Briefing, Inspektion, Personalgespräch und Meditation mit Ort, Dauer und Bericht. Verschieben, absagen, übertragen.
- **Chat.** Gemeinsame Dienste lassen sich im Gespräch vereinbaren und werden erst nach Bestätigung eingetragen. Begleitfiguren machen selbst Vorschläge.
- **Quartiere.** Eigene Innenräume für Tempel, Kommando, Truppe und Zivilleben statt des Weltraumbilds.
- **Behoben.** Kolleginnen bei Separatisten und Stellvertretungen bei Sektor- und Oberkommando beginnen jetzt am Ort der Spielfigur.
- Spielstände aus 0.5.0 und älter laden ohne nachträglich erfundene Ereignisse.

[Stand, Nachweise und offene Punkte](docs/V0.6.0_PROGRESS.md) · [Erste Schritte](docs/ANLEITUNG_V0.6.0.md)

## [0.5.0] · Lokale Entwicklungsfassung (Build 23, Speicherformat 16)

- Neuer Audiomix mit begrenzten Effektpegeln, separaten Reglern und lokalen deutschen Vorlesestimmen, sofern installiert.
- Begleiteranlage mit drei Ansichten, optionalem Ganzkörperimport und Zuschnitt. Offizielle Startzuteilungen referenzieren tatsächliche Ausbildungs- und Dienstposten.
- HoloNet-Dienstadressen, Kanon-Archiv, kontextbezogene deutsche Texteingaben und bestätigungsgebundene Flottenmissionen mit Spielzeitplanung.
- Persönliche Quartiere mit Erholung, Trainingszugang, Nachrichten und Begleiterakten. Tagesbriefing und Einsatzregister zeigen die relevanten Zuteilungen und geplanten Befehle.
- Optionale neue Save-Felder und Migration ohne rückwirkende Befehle oder Personaländerungen.

## [0.4.4] · Private Testbasis (Build 20)

- Das Updatecenter zeigt die installierte Version und erklärt die Aktualisierung über Android. Die Kampagne bleibt offline spielbar.
- Das Speicherstandsarchiv kann alle Spielstände samt Einstellungen und eigenen Bildern in einer Datei sichern. Der Import zeigt den Inhalt vor der Wiederherstellung an.
- Heute zeigt ein lokales Dienstangebot ohne wiederholtes Titelbild. Die Personalakten zeigen Geschlecht und Laufbahn ohne sichtbares Pronomenfeld.
- Build 20 beginnt die neue freigegebene private Signaturbasis. Bestehende Debug-Installationen benötigen vor einem Wechsel einen geprüften Export. [Privates Buildregister](docs/PRIVATE_RELEASES.md)

## [0.4.3] — Military Command, Character Revolution & Living Companions (`versionCode = 18`, Save-Format `15`, 2026-12-18)

### Phase 1 (P0) — Notfallreparatur & Softlock-Behebung (Anhang A)
- Sprungfähigkeit (`Ship.canJump`) sauber von Kampffähigkeit (`Ship.canFight`) und Hangarbetrieb (`Ship.canOperateHangar`) getrennt; beschädigte Waffen/Hangars blockieren normale Hyperraumreisen nicht.
- Konkrete Blockerliste (`EmergencyRepairDesk.diagnoseFlight`) mit Ist-Wert und Mindestwert pro Schiff und System.
- Persistente, regelbasierte Notfallaufträge (`WorldState.emergencyOrders`, Save-Format 15): Bordtechniker-Notreparatur, Pelta-Notreparatur aus realen Laderaum-Vorräten, Feldreparatur an freundlichen Orten, Flottenteilung, Abschleppen & Bergung ohne Teleportation sowie Evakuieren & Abwracken.
- RepublicOS-7-Notfallpanel („RÜCKREISE BLOCKIERT“ / „ABFLUG BLOCKIERT“) direkt unter blockierten Aktionen und in `ShipMaintenance`.
- Rückwärtskompatible Migration von Format-14-Spielständen (und älter) ohne Reset (`needsBackup = true`).

### Phase 2 — Alle Katalog-Einheiten ab Tag 1
- Epochen-Sperren für Raumschiffe, Staffeln und Bodentruppen aufgehoben (`unlockYear = 0`). Kosten, Werft-/Anlagenbindung, Bauzeiten, Fraktionsgrenzen und Mandate bleiben aktiv.

### Phase 3 — Military Command
- Flottenhierarchie (`parentFleetId` mit Zyklusschutz), Flaggschiff-Benennung (`flagshipId`), 4–12 individuelle Kernklone mit CT-Nummern & Rufnamen, Raumstationen & planetare Schilde, orbitale Unterstützung mit Munitions-/Credits-Kosten, Quartiere und militärische Auszeichnungen.
- In RepublicOS 7 (`FleetFile` → `MilitaryCommandSection`) integriert.

### Phase 4 — Charaktererstellung & Tag-1-Startbegleitung
- Mindestalter auf **16** gesenkt; Geschlechtsauswahl auf **Männlich / Weiblich** mit automatischer deutscher Grammatik vereinheitlicht (kein separates Pronomen-Feld mehr).
- Freiwillige Startbegleitung ab Tag 1 direkt zugeteilt (`directAssignDayOne`). Alte Spielstände mit Pronomen-Feldern bleiben voll kompatibel.

### Phase 5 — Training/Mentoring, Freiwillige Beziehungen, Kanonische NPCs & HoloNet
- Mentoring-Sitzungen (24-h-Abklingzeit, echter Fertigkeitsgewinn), freiwillige Beziehungen strikt vom Militärdienst getrennt (`CircleMode.NONE` & Jugendschutz unter 18), kanonische interaktive NPCs (Obi-Wan Kenobi, Captain Rex, Ahsoka Tano, Admiral Yularen, Padmé Amidala, Anakin Skywalker) und erweiterte HoloNet-Sendungen (`HoloBroadcast`).

### Phase 6 — Integration, Tests, QA & Dokumentation
- Alle 394 automatisierten Tests (272 Core + 122 Robolectric UI) grün; Debug-APK gebaut; 0 Lint-Fehler; 194/194 Basis-Assets verifiziert; 47 frische Robolectric-QA-Screenshots unter `docs/qa/v0.4.3/`; `V0.4.3_IMPLEMENTATION_STATUS.md` & `V0.4.3_TEST_REPORT.md` erstellt.

## [0.4.0] — Premium Galaxy (`versionCode = 17`, Save-Format `14`)

### Neu
- RepublicOS 7: eine Schrift, eine Form, Bilder des Ortes und Akzent nach Rolle in allen Kernansichten ([Designsystem](docs/V0.4.0_REPUBLICOS_7_DESIGN_SYSTEM.md)).
- Garnisonen mit Soll, Gründen und eigener Aufstellung in der Systemakte ([Galaxis](docs/V0.4.0_HOLONET_AND_LIVING_GALAXY.md)).
- Lage an der Front: bedrohte Welten und Routen, mögliche Hilfe, Wiederaufbau. Neue Aufträge für Entsatz, Hilfsgüter, Geleit und Unruhen.
- „Deine Geschichte“: persönliche Chronik aus echten Ereignissen.
- HoloNet versteht 69 Alltagsthemen, Nachrichten haben einen Aufmacher mit Bild.
- Raumgefecht mit gerechnetem Himmel, Planeten, Briefing, sichtbarem Start und Landung, Marken in der Fernansicht ([Gefechte](docs/V0.4.0_COMBAT_AND_AUDIO.md)).
- Bodengefecht mit gemalten Landschaften, Figuren und Fahrzeugen statt Punkten.
- Atmosphäre als vierter Tonregler, zwei neue Klänge.

### Geändert
- Die Schiffsakte zeigt Panzerung, Schilde, Waffen, Antrieb, Munition, Treibstoff, Vorräte und Besatzung einzeln.
- Vertretungen bringen beschädigte Schiffe selbst in die Werft.
- Trupps auf engem Raum rücken im Bild auseinander.
- Auf schmalen Bildschirmen bleiben Datum und Konto in der Kopfzeile vollständig.
- Der Ton verstummt, wenn der Kopfhörer abgezogen wird.

### Behoben
- Auswahl der Vorlagen konnte auf kleinen Bildschirmen endlos rollen.
- Falsche Artikel bei Kommandos in den Nachrichten.

### Offen
- Kein Gerätetest, Ton und Gespräche von keinem Menschen abgenommen, 24 fehlende Bilder, kein orbitales Feuer ([Stand](docs/V0.4.0_IMPLEMENTATION_STATUS.md)).

## [0.3.6] — Integrated Warfare & Living Galaxy (`versionCode = 16`, Save-Format `13`)

### Neu
- Bodengefechte auf eigenen Karten mit Deckung, Sicht, Moral, Wellen und fünf Zielen ([Bodenkrieg](docs/V0.3.6_GROUND_WARFARE.md)).
- Kombinierte Operationen mit Phasen, Stab, Rückfrage und gemeinsamem Bericht ([Operationen](docs/V0.3.6_COMBINED_OPERATIONS.md)).
- Vermisste und Gefangene mit Vertretung, Austausch, Vermittlung, Rettung und Rückkehr ([Personen](docs/V0.3.6_LIVING_CHARACTERS.md)).
- Vollmachten für acht Aufgaben mit Grenzen und Kostenprognose.
- Gespräche mit mehreren Fragen, Bezug auf Vorheriges und Rückfragen. Verabredungen lassen sich verschieben, Freunde reisen an.
- Gemeinsame Erinnerungen und Stimmung in der Personalakte.
- Wiederaufbau nach Bodenkämpfen.
- Zehn Kartenfilter, Zeitsprung bis zur Verabredung und zum Ende einer Operation.
- Automatische Vereinfachung der Effekte, wenn ein Gefecht ruckelt.

### Geändert
- Meldungen stehen über der Knopfleiste und schließen sich mit einem Tipp.
- Das Spiel schweigt bei Anrufen und wird unter Ansagen leiser.
- Häufigkeit der Nachrichten und Ruhezeit sind einstellbar.
- Die APK trägt Baunummer und Commit im Namen.

### Behoben
- Der seltene verlorene Tipp auf „Zur Startakte“.
- Kampagnen mit mehr als 64 Raumgefechten ließen sich nicht mehr speichern.
- Beschriftungen brachen auf schmalen Bildschirmen in einzelne Buchstaben um.

### Offen
- Kein Gerätetest, Ton nicht angehört, wechselnde Debug-Signatur, fünfzehn fehlende Grafiken ([Stand](docs/V0.3.6_EXPANDED_IMPLEMENTATION_STATUS.md)).

## [0.3.6] — Living Galaxy & Combat Overhaul (`versionCode = 15`, Save-Format `12`)

### Neu
- Sieben Kommandos beider Seiten bauen, planen, kämpfen und erobern nach denselben Regeln wie du ([Galaxis](docs/V0.3.6_LIVING_GALAXY.md)).
- Blockaden halten Einkommen, Werften und Ausbildung an und kosten Reisezeit.
- Laufbahnen für Offiziere: Beförderung, Nachfolge, Verwundung, Ruhestand.
- Chats ohne Netz mit Partnerin, Freunden, Stab und Kommandeuren, mit Verabredungen und vorbereiteten Befehlen ([HoloNet](docs/V0.3.6_HOLONET.md)).
- HoloNet in Chats, Einsatzmeldungen und galaktische Nachrichten getrennt, mit Suche, Archiv und stummen Gruppen.
- Automatische Versorgung durch Basen und Peltas ([Versorgung](docs/V0.3.6_LOGISTICS.md)).
- Schadensakte je Schiff.
- Neue Gefechtsdarstellung und eigener, berechneter Ton mit drei Reglern ([Darstellung](docs/V0.3.6_COMBAT_VFX.md)).

### Geändert
- Gewöhnliche Sprünge beschädigen kein Schiff mehr. Schilde laden von selbst.
- Die Pelta ist nur noch Versorgungsschiff und steht nicht auf dem Spielfeld.
- Staffeln führen Treibstoff, Munition, Piloten und beschädigte Maschinen getrennt, kehren von selbst um und starten nach der Versorgung erneut.
- Heute zeigt zuerst, was seit gestern geschehen ist und was drängt.
- Die Uhr hält nur noch für Gefechte, die dich betreffen.

### Behoben
- Mehrere Staffelaufträge im selben Schritt erhielten dieselbe Nummer.

### Offen
- Kein Gerätetest, Ton nicht angehört, wechselnde Debug-Signatur, sechs Draufsichten ([Stand](docs/V0.3.6_IMPLEMENTATION_STATUS.md)).

## [0.3.5.1] — First Playable / Friends Playtest (`versionCode = 14`, Save-Format `11`)

### Neu
- Kurze Einführung vor dem Hauptmenü, überspringbar und unter Einstellungen, Hilfe wieder aufrufbar.
- Empfohlener Einstieg als Jedi-General oder Flottenkapitän mit Aufbau-Regeln ([Werte](docs/V0.3.5.1_ECONOMY.md)).
- Auswahl aus mehreren Aufträgen mit Anflug, Gegner, Risiko und Zuweisung. Einmalige Zuweisungen mit Buchung.
- Freiwillige Starthilfe, die ihre Schritte am echten Spielstand erkennt.
- Zeitsprünge bis Ankunft, Fertigstellung und nächstes Ereignis.
- Waffenpositionen für zehn Großkampfschiffe und sieben Staffeln aus dem Stand von Antigravity ([Hardpoints](docs/TACTICAL_HARDPOINTS.md)).
- [Anleitung für Erstspieler](docs/ANLEITUNG_FRIENDS_PLAYTEST.md) mit Rückmeldevorlage.

### Geändert
- Dienstkonto zeigt Tagesrate, nächste Zuteilung, gebundene Mittel, Grenze je Auftrag und den Weg aus einem Engpass.
- Sammelreparatur nimmt so viele Schiffe, wie die Werft fasst.
- Wer kein Kommando hat, sieht in der Kopfzeile sein eigenes Geld.
- Alte Spielstände können einmalig und mit Sicherung in die Aufbau-Regeln wechseln. Von selbst ändert sich nichts.

### Behoben
- Laufende Gefechte aus Format 10 behalten Nachladezeit, Ausfälle, Vorrat und fliegende Salven.

### Offen
- Kein Gerätetest, wechselnde Debug-Signatur, sechs Draufsichten, kein Ton ([Stand](docs/V0.3.5.1_IMPLEMENTATION_STATUS.md)).

## [0.3.5] — RepublicOS 6 & Naval Warfare (`versionCode = 13`, Save-Format `10`)

### Neu
- Waffenprofile für alle 17 Klassen: Turbolaser, Ionenkanonen, Torpedos mit Vorrat, Nahabwehr und Jägerwaffen mit Reichweite, Sektor und Flugzeit ([Katalog](docs/V0.3.5_WEAPON_CATALOG.md)).
- Formationen, Verhalten, Staffeln starten und zurückrufen, gezieltes Feuer auf Waffen oder Antrieb.
- Register Bewaffnung in der Schiffsakte und Vergleich zweier Klassen.
- Sammelbefehle für Reparatur, Versorgung, Besatzung und Auffrischung. Mengenbestellung für Schiffe, Staffeln und Ausbildung mit Vorschau.
- Dauerhafter Gefechtsbericht mit Wirkung je Waffenart und Einheit.
- Messanzeige für Bildzeiten im Gefecht.

### Geändert
- Schaden wird bei der Ankunft einer Salve verbucht, nicht beim Abfeuern. Gefechte aus älteren Spielständen enden nach den alten Regeln.
- Heute, Person, Kontakte, Galaxis, Kommando, Flotten, Truppen und Werften sind kompakter. Suche, Filter, Sortierung und Stelle bleiben erhalten.
- Bei mehreren Ämtern lässt sich das Kommando nach Amt ansehen.
- Große Schrift schneidet keine Zeilen mehr ab.

### Offen
- Sechs Draufsichten, neun Planetenmotive, kein Ton, Bildrate am Gerät nicht gemessen ([Stand](docs/V0.3.5_IMPLEMENTATION_STATUS.md)).

## [0.3.4.1] — Authentic Warfare & RepublicOS (`versionCode = 12`, Save-Format `9`)

### Neu
- Freie Alterswahl in eigener Geschichte und Vorlagen, mit passender Biografie und eigener Regel für Klone.
- Eigene Figur mit Rang und echtem Posten: Stab, Stellvertretung, Schiff, Bodentruppen oder unabhängig. Posten lassen sich in der Kampagne zuweisen und entziehen.
- Raumgefecht im Hochformat mit elf geprüften Draufsichten, kurzen fliegenden Bolzen, Schild- und Treffereffekten.
- Neues Spiel in Schritten, Heute mit einer Hauptaufgabe, Kommando nach tatsächlichen Mandaten, Kontakte mit getrennten Rollen.

### Geändert
- Das Gefecht dreht das Telefon nicht mehr.
- Das Personalverzeichnis steht unter Kontakte, Register der Flotten und Werften in eigenen Reitern.
- Noch unbekannte Personen erscheinen nicht mehr in Verzeichnissen.

### Offen
- Sechs Maschinen ohne Draufsicht, neun Planetenmotive, kein Ton, keine Messung der Bildrate ([Stand](docs/V0.3.4.1_IMPLEMENTATION_STATUS.md)).

## [0.3.4] — Integrated Foundations (`versionCode = 11`, Save-Format `8`)

### Behoben
- Eingaben der Charaktererstellung gehen beim Feldwechsel nicht mehr verloren ([Ursache und Nachweis](docs/V0.3.4_BUG_AUDIT.md)).
- Strategische Raumgefechte enden nicht mehr fast immer mit gegenseitiger Vernichtung.
- „Team anleiten“ kostet Zeit und braucht ein anwesendes Team.

### Neu
- Gemeinsames Rechtesystem, mehrere Ämter, Generalsposten mit Flotte, Truppen, Werft und Ausbildung.
- Vorlagen Jedi-General, Klonsoldat und Bürger. Eigene Jedi können Ritter und General werden oder ablehnen.
- Mehrstufige Aufträge, persönliche Reisen, zwei übertragbare Routinen.
- Persönliches Umfeld mit eigener Figur, Begegnungen aus der laufenden Welt.
- Selbst geführtes 2D-Raumgefecht mit Speicherung und einmaliger Verbuchung.
- Navigation mit Heute, Person, Galaxis, Dienst oder Kommando, Kontakte.

### Geändert
- Einschiffen braucht Flotten- und Bodenmandat, Landungen brauchen das Bodenmandat.
- Reserve-Staffeln nur noch mit Zuständigkeit am Standort.

## [0.3.2] — Origins & Military Refinement (`versionCode = 9`, Save-Format `6`)

### Erhalten
- Codex' Fix-Basis (`codex/fix-shipyard-squadron-preview`, Commit `1b010680`): `ShipyardOrderDisplay.kt` und `ShipyardOrderDisplayTest.kt` vollständig erhalten; `Details.kt` (`ShipyardFile`) vereinheitlicht auf dieselbe Auftragsanzeigelogik.
- Vollständige V0.3-Militärengine (C1–C4), RepublicOS 5, deterministische Porträtzuordnung, alle 194 verifizierten WebP-Laufzeitgrafiken (`art_lock_v03.json` / `manifest.json`) sowie Save-Migrationen ab Format 1.

### Neu & Verbessert
- **P0-Bug-Audit & Produktionsregeln (`docs/V0.3.2_BUG_AUDIT.md`)**:
  - Truppen- & Schwerlastkapazitätsprüfung beim Lösen einzelner Schiffe sowie bei `SPLIT`/`TRANSFER` (`Rejection.TRANSPORT_REQUIRED`).
  - Feldnachschub, Crew-Ersatz und Staffelauffüllung in feindlich kontrollierten Systemen gesperrt (`Rejection.ORBIT_CONTESTED`).
  - Sofortige Stornierung und regelkonforme Erstattung (100 % / 60 %) von Werft- und Ausbildungsaufträgen bei System-Kontrollverlust; Sperre von Priorisierung, Stornierung und Fertigstellung unter feindlicher Kontrolle.
  - Verbandsverlust & Rückzug im Raumgefecht: eingeschiffte Bodenverbände werden sauber abgekoppelt (50 % Verluste bei Trägerverlust, keine verwaisten Referenzen); Bordstaffeln, eingeschiffte Truppen und Schiffskommandanten folgen beim Rückzug ins sichere Nachbarsystem.
  - No-op-Staffelzuweisung (`INVALID`) und Ausbildung in kampfgebundene Bodenverbände (`IN_BATTLE`) gesperrt; `GameMode.CREATIVE` durchgängig geprüft.
  - KUS-KI um Crew-Ersatz, Staffelauffüllung und Geonosis-Droidenfertigung innerhalb des unveränderten `8/Tag`-Budgets und eigener Konten erweitert; tägliche Fraktionszuteilung ohne Doppelbuchung bei CIS-/Neutral-Starts.
- **P0/P1 Galaxisdemografie & Lore (`docs/GALAXY_DEMOGRAPHICS.md`, `app/src/main/assets/data/galaxy_demographics.json`)**:
  - Pauschale `strategicValue * 240_000L`-Formel durch einzeln recherchierte 22-VSY-Demografiedaten für alle **71 Sternensysteme** und **145 Himmelskörper** ersetzt.
  - Coruscant = **1 Bio. (`1.000.000.000.000`)** (dokumentierter Legends-Referenzwert); Gasriesen (Yavin, Endor) strikt von bewohnten Monden getrennt; Nal Hutta (`7 Mrd.`) + Nar Shaddaa (`85 Mrd.`) = `92 Mrd.` ohne Doppelzählung; Roche (`ASTEROID_BELT`) und Polis Massa (`STATION`) modelliert; Sterne & unbewohnte Welten = `0 (Unbewohnt)`; Tython = `Unbekannt` (`null`, nie als `0` getarnt).
  - Durchgängige 64-Bit-`Long`-Arithmetik (`Math.addExact`), deutsche Kompakt- & Exaktanzeige (`Bio./Mrd./Mio./Tsd.`), Kontinuitäts-/Quellenangabe in System- und Himmelskörperakten, entkoppelt von Spielbalance.
- **P1 Origins — Interaktiver Prolog (`docs/V0.3.2_ORIGINS.md`)**:
  - **„Meine Geschichte beginnen“** neben dem unveränderten **Schnellstart**: 4 Kapitel (`A Kindheit`, `B Jugend`, `C Berufseinstieg`, `D Dienstantritt 22 VSY`), 8 verzweigte Szenen mit bedingten Reaktionen auf frühere Entscheidungen.
  - 5 vollständig spielbare Laufbahnen: **Lokale Miliz** (`org.militia`, keine Gratis-Flotte), **Republic Navy** (Leutnant/Wachoffizier, kein Gratis-Admiral), **GAR-Klon** (Kamino, **10 J. chron. / 20 J. biol.**), **Jedi-Orden** (Padawan unter Meisterin Talia Orin, spielbare Ausbildung/Mentor-Interaktionen/Ritter-Aufstieg), **CIS / Regional & Zivil** (KUS-Sektorflotte, neutrale Korridoraufsicht Vulpter oder KDY).
  - Deterministische Auswertung (`OriginsEngine.evaluate`), begrenzte Deltas, kein Doppel-Delta bei Zurück/Weiter, keine Geschlechts-/Speziesboni, getrennte Entwurfsspeicherung (`origin_draft_v1`), Biografie in Personalakte und Chronik.
- **Save-Format `6`**:
  - Idempotente Demografie-Normalisierung und Bereinigung ungültiger Legacy-Bau-/Ausbildungsaufträge (mit Erstattung & automatischem Backup) für alle Spielstände der Formate 1–5.

## [0.3.1] — Military Core C1–C4 & 194/203 Art Lock (`versionCode = 8`, Save-Format `5`)
- Vollständige Militärengine (10 Großkampfschiffsklassen, Multi-Slot-Werften, 8 Schiffssysteme, 7 Staffelklassen, mehrphasige Raum- & Bodengefechte, GAR/CIS-Ausbildung, KUS-Flotten-KI), RepublicOS 5 und 194/203 verifizierte WebP-Laufzeitgrafiken.

# Design-System Vorher/Nachher – RepublicOS 7

Alle Bilder in diesem Ordner sind **echte Android-Emulator-Screenshots** (Android 14, 720×1600, 320 dpi, Hochformat),
aufgenommen von `DesignSystemQaDeviceTest` in GitHub Actions (`android.yml`). Keine Robolectric-Bilder.

## before/ – gültige Vorher-Baseline, unverändertes UI, Commit `5da8bd1` (nur Test geändert), CI-Lauf 50354707338

| Datei | Inhalt |
| --- | --- |
| `01-main-menu.png` | Hauptmenü mit Artwork |
| `02-today.png` | Heute |
| `03-profile.png` | Person |
| `04-command.png` | Kommando (Beschriftung „Bereitschaft“ abgeschnitten: „Bereitsch…“) |
| `05-fleet-command.png` | Verbandsakte, Abschnitt „Military Command“ (englische Überschrift), Versorgung, Befehle, Stellvertretung |
| `06-holonet-news.png` | HoloNet · Nachrichten |
| `07-companion-dossier.png` | Personalakte Ilyra Vey, Kopf (Tab „Laufba…“ am rechten Rand abgeschnitten) |
| `07b-companion-vitals.png` | Personalakte, „Zustand & Befinden“ mit vier umrahmten Mini-Kacheln, darunter „Dienststatus & Mentorat“ |
| `08-companion-mentoring.png` | Personalakte, „Training & Mentoring“ mit runden Pill-Chips, „Persönlich · abseits des Dienstes“ |

## after/ – aktueller Nachher-Stand, Commit `d6c5251`, CI-Lauf 50382682930 (verify & emulator grün)

| Datei | Inhalt | Vergleich |
| --- | --- | --- |
| `01-main-menu.png` | Hauptmenü mit Artwork | Vorher + Nachher |
| `02-today.png` | Heute, Monogramm mit dezentem Messingring | Vorher + Nachher |
| `03-profile.png` | Person, Monogramm mit dezentem Messingring | Vorher + Nachher |
| `04-command.png` | Kommando: „Bereitschaft“ vollständig einzeilig (360 dp) | Vorher + Nachher |
| `05-fleet-command.png` | Verbandsakte: Überschrift „Militärisches Kommando“ | Vorher + Nachher |
| `06-holonet-news.png` | HoloNet · Nachrichten | Vorher + Nachher |
| `07-companion-dossier.png` | Personalakte Ilyra Vey: alle 4 Tabs vollständig („Übersicht“, „Fähigkeiten“, „Beziehungen“, „Laufbahn“) | Vorher + Nachher |
| `07b-companion-vitals.png` | Personalakte: rahmenlose Zustandswerte in einer gemeinsamen Platte | Vorher + Nachher |
| `08-companion-mentoring.png` | Personalakte: `PlateShape`-Chips im Mentoring | Vorher + Nachher |
| `09-stations.png` | Verbandsakte: echte Stationszeile „Orbital-Verteidigungsplattform Kuat · IM BAU · 48 h“ mit rahmenlosen `GaugeLine`-Balken | **nur Nachher** |
| `10-taskforce-actions.png` | Einsatzverband „Speerspitze Kuat (TF-1)“: „Zusammenführen“ einzeilig mit Schloss-Icon, „Auflösen“ als roter `PremiumDestructiveButton` | **nur Nachher** |
| `11-galaxy.png` | Galaxis mit 12-sp-Clusterzahlen; rechte Filter-Beschriftung „Flo…“ am Rand angeschnitten | **nur Nachher** |
| `12-space-battle.png` | Raumschlacht über Umbara ohne Lagebesprechung mit 12-sp-Schiffslabels „RS Lanze“ und „RS Vigilanz“ | **nur Nachher** |

## before-a96100e/ und before-afc85aa/ – frühere unvollständige Baseline-Versuche

- `before-a96100e/` (CI 50348409026): `01` ohne Artwork, `05` zeigt Verbandsübersicht statt Military Command, `08` = `07`.
- `before-afc85aa/` (CI 50352586082): `05` weiter Übersicht, `07` zeigt Kontaktliste, `07b` nur Überschrift, `08` Kopf der Akte.

Erst ab `5da8bd1` (Scrollen per echtem Wisch, Sichtprüfung des Ziels) zeigen die Bilder die gemeinten Ausschnitte.

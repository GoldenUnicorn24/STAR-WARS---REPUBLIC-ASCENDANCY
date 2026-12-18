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
| `07-companion-dossier.png` | Personalakte Ilyra Vey, Kopf |
| `07b-companion-vitals.png` | Personalakte, „Zustand & Befinden“ mit vier umrahmten Mini-Kacheln, darunter „Dienststatus & Mentorat“ |
| `08-companion-mentoring.png` | Personalakte, „Training & Mentoring“ mit runden Pill-Chips, „Persönlich · abseits des Dienstes“ |

## before-a96100e/ – erster Versuch, UI-Stand `a96100e`, CI-Lauf 50348409026 (teilweise unbrauchbar)

- `01-main-menu.png`: Artwork noch nicht geladen (schwarzer Hintergrund).
- `05-fleet-command.png`: zeigt die Übersicht der Verbandsakte, nicht „Military Command“.
- `08-companion-mentoring.png`: byteweise identisch mit `07-companion-dossier.png`.

## before-afc85aa/ – zweiter Versuch, unverändertes UI, Commit `afc85aa`, CI-Lauf 50352586082 (teilweise unbrauchbar)

- `05-fleet-command.png`: weiterhin die Übersicht der Verbandsakte; die Semantik-Scrollaktion hat die Detailspalte nicht bewegt, obwohl `assertIsDisplayed` bestand.
- `07-companion-dossier.png`: zeigt die Kontaktliste „Menschen“, nicht die Personalakte.
- `07b-companion-vitals.png`: Personalakte, „Zustand & Befinden“ nur als Überschrift am unteren Rand.
- `08-companion-mentoring.png`: Personalakte, Kopf.

Erst mit `5da8bd1` (Scrollen per echtem Wisch, Sichtprüfung des Ziels) zeigen 05, 07, 07b und 08 die gemeinten Ausschnitte.

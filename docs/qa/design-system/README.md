# Design-System Vorher/Nachher – RepublicOS 7

Alle Bilder in diesem Ordner sind **echte Android-Emulator-Screenshots** (Android 14, 720×1600, 320 dpi, Hochformat),
aufgenommen von `DesignSystemQaDeviceTest` in GitHub Actions (`android.yml`). Keine Robolectric-Bilder.

## before/ – UI-Stand `a96100e` (unverändertes RepublicOS 7 vor den Verfeinerungen), CI-Lauf 50348409026

| Datei | Inhalt | Als Vorher-Baseline brauchbar? |
| --- | --- | --- |
| `01-main-menu.png` | Hauptmenü | ja |
| `02-today.png` | Heute | ja |
| `03-profile.png` | Person | ja |
| `04-command.png` | Kommando | ja |
| `05-fleet-command.png` | Übersicht der Verbandsakte (Scrollziel `military_command_section` lag am oberen Rand, der Abschnitt „Military Command“ ist nicht im Bild) | **nein** für „Militärisches Kommando“ |
| `06-holonet-news.png` | HoloNet · Nachrichten | ja |
| `07-companion-dossier.png` | Personalakte, Kopf | ja |
| `08-companion-mentoring.png` | byteweise identisch mit `07-companion-dossier.png` (Scrollziel `living_companion_section` hat nicht gescrollt) | **nein** für Mentorat / Zustand & Befinden |

Die fehlenden Vorher-Ausschnitte (Militärisches Kommando, Zustand & Befinden, Mentorat) werden mit dem verbesserten
Test auf dem unveränderten UI-Stand neu aufgenommen; siehe `SCREEN_AUDIT.md`.

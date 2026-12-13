# Art-Pipeline

`app/src/main/assets/art/manifest.json` ist die Laufzeitschnittstelle. Weltobjekte referenzieren stabile Asset-IDs. `ArtCatalog` löst sie zur Laufzeit auf. Compose-Ansichten verwenden `Artwork` mit der benötigten Variante. Für eine vorhandene Klasse genügt ein passender Manifest-Eintrag, um Hero und Vorschau in Schiffsakte, Werft und Verbandsliste zu aktivieren.

| Feld | Bedeutung |
| --- | --- |
| `id`, `type`, `variant` | Stabile Asset-ID, Typ und Variante. Eine Kombination aus ID und Variante kommt einmal vor. |
| `path`, `width`, `height`, `bytes`, `sha256` | Relativer Pfad zum WebP, exakte Pixelgröße, Dateigröße und SHA-256. |
| `source`, `license`, `status` | Herkunft, dokumentierte Rechte und Freigabe. `pending` beschreibt eine geplante Variante. `reviewed` beschreibt geprüfte, freigegebene Bilder. `development` gilt für projektspezifische P01-Hintergründe. |

## Übergabe an Gemini

1. Rechte und Referenzen je Erscheinungsbild klären. Mit den im Projektvertrag benannten Pilotklassen beginnen. Die Foundation registriert `ship.venator`, `ship.arquitens` und `ship.pelta`.
2. Im Kontaktbogen Geometrie, Proportionen, Klasse, Perspektive, Zuschnitt und Licht prüfen. Die Masters außerhalb der APK ablegen.
3. Hero als WebP im Zielverhältnis 16:9 exportieren. Das Hero-Master hat mindestens 1600 × 900 Pixel. Freisteller und 256- oder 512-Pixel-Vorschau erhalten eigene Varianten. Die taktische Draufsicht kann später als `tactical` bereitgestellt werden.
4. Einträge mit Metadaten und Freigabe ergänzen. `python3 scripts/verify_assets.py` prüft WebP-Format, Dimensionen, Größe, Prüfsummen, Pfade und Duplikate. Danach Schiffsakte und Werft auf dem Gerät visuell abnehmen.
5. Die P01-Hero-Ansichten laden lokal verfügbare und freigegebene Klassenbilder. Systemakten lesen Hero-Bilder über ihre System-ID wie `system.kuat`. Personalakten lesen Miniaturporträts über IDs wie `portrait.vey`. Cutouts und Taktiksprites sind registrierbar. Ihre Nutzung und optionale lokale Asset-Pakete folgen später.

Der auf dem Hauptmenü und im Lagebrief verwendete Exoplaneten-Hintergrund wurde für diesen privaten Entwicklungsbuild generiert und visuell geprüft. Er stellt keinen benannten Star-Wars-Planeten dar. Die P01-Schiffsakten zeigen Klassen, Kommandanten, Zustand und Verlauf als Text. Im Manifest sind die ausstehenden Renderings sichtbar. Nutzungsrechte und öffentliche Freigabe bleiben ein eigenes Gate.

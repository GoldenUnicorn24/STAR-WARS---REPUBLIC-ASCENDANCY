# Private APKs bauen und aktualisieren

Leon erhält die geprüfte APK direkt und leitet sie privat an seine Tester weiter. App und Einstellungen funktionieren offline. Die App-ID `com.goldenunicorn24.republicascendancy` bleibt fest. Android braucht für ein Update dieselbe Signatur und eine höhere Buildnummer. Das Buildregister erfasst bestätigte Verteilungen separat von QA-Builds. [Buildregister](PRIVATE_RELEASES.md)

## Geschützter Build

1. Den freigegebenen Quellstand sauber auschecken. Java 21 und Android SDK 35 mit Build Tools 35.0.0 installieren. `ANDROID_HOME` auf das SDK setzen.
2. Tatsächliche Tester-APKs oder freigegebene Installationsnachweise prüfen. `apksigner verify --verbose --print-certs` zeigt den Zertifikatsfingerabdruck. `aapt2 dump badging` zeigt App-ID, Buildnummer, Versionsname und Android-Anforderungen. Bei Unklarheit über die höchste verteilte Nummer bleibt die Auslieferung gesperrt.
3. Das vorhandene PKCS12 und dessen Passwortschutz aus Leons freigegebener Verwahrung verwenden. Eine verschlüsselte Offline-Sicherung nach einem Wiederherstellungstest bei Leon belassen. Passwörter getrennt davon aufbewahren. In einer geschützten Sitzung die Variablen `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` und `ANDROID_KEY_PASSWORD` injizieren. Den Keystore außerhalb des Checkouts halten, temporäre Kopien nur mit Eigentümerzugriff anlegen und nach dem Build entfernen.
4. In der geschützten Sitzung mit der bestätigten Nummer und einem neuen privaten Ausgabeverzeichnis außerhalb des Checkouts bauen.

```sh
python3 scripts/build_private_release.py \
  --highest-distributed-code "$VERIFIED_HIGHEST_DISTRIBUTED_CODE" \
  --output "$PRIVATE_DELIVERY_DIRECTORY"
```

Das Gradle-Gate prüft das PKCS12-Zertifikat gegen `config/release-identity.json`. Das Python-Skript kontrolliert die Signatur der fertigen APK, Gradle- und Paketmetadaten, Launcher-Icon und das strikte Grafik-Gate. Es legt `republic-ascendancy-v<VERSION>-b<CODE>-<SHA>-signed.apk`, die SHA-256-Datei und `release-manifest.json` mit Commit und APK-Größe geschützt ab. Der Upgrade-Status bleibt `pending`, bis die Datenprüfung unten erfolgt ist. Der Schalter `-PunsignedReleaseQa=true` ist ausschließlich für die unsignierte lokale oder CI-Buildprüfung vorgesehen.

GitHub dient dem Quellcode und der synthetischen Testauswertung. Der historische Veröffentlichungsentwurf unter `docs/workflows/release.yml.disabled` und sein `.diff.disabled`-Patch sind archiviert. Private APKs, Keystores und Passwörter gehören weder in Git noch in öffentliche Releases oder Actions-Artefakte. [Android-App-Signierung](https://developer.android.com/studio/publish/app-signing)

## Anleitung für Tester

- Die von Leon erhaltene APK im Android-Dateimanager öffnen und **Aktualisieren** wählen. Die bisherige App installiert lassen. Falls Android die Installationsfreigabe verlangt, nur für den gewählten Dateiöffner erlauben. Die Freigabe lässt sich danach wieder entziehen.
- Bei „App nicht installiert“ zuerst Absender, Dateihash, App-ID, Zertifikat, Buildnummer, Android-Version und freien Speicher prüfen. Spielstände behalten.
- Bei einer älteren Installation mit abweichender Signatur zuerst **in der alten App** einen Export aller erreichbaren Spielstände anlegen und seine Lesbarkeit prüfen. Ältere Builds bieten gegebenenfalls nur einzelne JSON-Exporte. Dann Einstellungen separat festhalten, falls sie auf dem Altgerät zugänglich sind. Ohne einen nachgewiesen wiederherstellbaren Export bleibt ein Wechsel blockiert. Ein einmaliger Wechsel erfordert Leons ausdrückliche Zustimmung nach der Backup-Prüfung.
- Ab v0.4.4 exportiert **Speicherstände → Alle Spielstände und Einstellungen sichern** ein Archiv über den Android-Dateidialog. Enthalten sind alle lokalen Slot-IDs, Originalspielstände, eingebettete eigene Fotos und Einstellungen. **Vollständige Sicherung öffnen** prüft Integrität und Inhalt auch auf dem bisherigen Gerät und zeigt die Anzahl der Spielstände und Einstellungen. Die Wiederherstellung ist nur in einem leeren Spielstandsarchiv verfügbar und ersetzt nach Bestätigung die Einstellungen. Einzelne JSON-Spielstände lassen sich weiterhin zusätzlich importieren. Sicherungsdateien mit eigenen Bildern privat halten.

## Upgrade-Abnahme auf Testgeräten

1. Eine authentische ältere APK mit demselben Zertifikat auf einem isolierten Emulator installieren. Wenn historische Dateien fehlen, zwei getrennte QA-Builds mit demselben freigegebenen Schlüssel und steigenden, reservierten Codes verwenden. Die Herkunft im Abnahmebericht festhalten.
2. Altstände und eine Testkampagne mit Testporträts anlegen. Slot-IDs, Einstellungen, Credits, Flotten, Beziehungen, Taskforces, aktive Missionen und Notfallaufträge vor dem Update festhalten. Testergebnisse aus diesem Schritt können dem Abnahmebericht beigefügt werden.
3. Das Skript mit dem bereits vorbereiteten Emulator aufrufen. Es prüft die installierten APK-Bytes, aktualisiert per `adb install -r`, testet den Downgrade und akzeptiert optional eine falsche Signatur als zusätzlichen Negativtest.

```sh
python3 scripts/verify_upgrade_compatibility.py \
  --old-apk "$BASE_APK" --new-apk "$NEW_APK" \
  --emulator emulator-5554 --wrong-signature-apk "$WRONG_SIGNER_QA_APK" \
  --evidence-dir "$PRIVATE_QA_DIRECTORY"
```

4. Dieselben Daten nach dem Update und nach einem Prozessneustart vergleichen. Offline spielen, erneut speichern und den gespeicherten Stand laden. Erst dann den Upgrade-Nachweis im Buildregister vermerken. Die Skriptausgabe belegt APK-Identität und Installation. Sie protokolliert die Datenprüfung als offen. Den Ablauf auf einer zweiten unterstützten API wiederholen und Leons Galaxy S26 Ultra separat prüfen, sobald das Gerät zugänglich ist.

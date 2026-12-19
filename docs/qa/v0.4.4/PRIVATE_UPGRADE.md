# Signierte Upgrade-Abnahme · Android 14

Build 20 ist Leons neue private Installationsbasis. Der APK-Quellcommit ist `a65c90389b309420f5fa2f67999bde67e8348433`. Der nur lokal gebaute Prüfbuild `34912cb` erhöht den Buildcode auf 21. Beide APKs enthalten `com.goldenunicorn24.republicascendancy` und Version `0.4.4`. `apksigner` bestätigte v2/v3 und in beiden Dateien das Zertifikat `af17e60c3e4dbbd01a96201809bdc201b5aaaf89380458778df2ee75fef8f1c5`.

| Schritt | Beobachtung auf isoliertem Android-14-x86_64-Emulator |
| --- | --- |
| Frische Installation | `adb install` von Build 20 erfolgreich. Die Hauptaktivität wurde im Flugmodus gestartet. |
| Abnahmebasis | Zwei Altspielstände vorbereitet. Die App migrierte den ursprünglichen Autospeicher auf Format 15 und legte den Wiederherstellungsstand an. Der Ausgangsstand umfasste vier Slots `101` bis `104`. |
| Echtes Update | `adb install -r` von 20 auf 21 erfolgreich. Keine Deinstallation oder Rücksetzung. Die aus Android gelesene installierte APK stimmte bytegenau mit der geprüften Datei überein. |
| Downgrade | Android lehnte den niedrigen Build 20 mit `INSTALL_FAILED_VERSION_DOWNGRADE` ab. |
| Falsche Signatur | Android lehnte den höheren synthetischen Testbuild 22 mit `INSTALL_FAILED_UPDATE_INCOMPATIBLE` ab. |
| Spielstandvergleich | Nach Update, beiden Ablehnungen und Prozessneustart waren IDs, Slot-Metadaten und SHA-256 aller vier gespeicherten Zustände sowie alle Einstellungen identisch. Enthalten waren Spieler- und NPC-Porträts, 10.800 Credits im Ausgangsstand, Flotten, eine Mentorbeziehung, eine Taskforce sowie aktive Missions- und Notfallaufträge. |
| Offline-Fortsetzung | „Bis zur Ankunft“ erhöhte die Spielzeit von Stunde 8 auf 20. Der über die UI erstellte manuelle Slot `106` war nach Prozessende im Archiv lesbar und wurde daraus geladen. Die Heute-Ansicht zeigte Iona QA um 20:00 Uhr. Die vier ursprünglichen Slots und Einstellungen blieben erhalten. Der neue Slot enthielt dieselben Porträts, Credits, Flotten, Beziehungen und Aufträge. |

Die überprüfte Basis ist die erste APK unter der neuen Schlüsselidentität. Der alte Debug-Build 19 hat ein anderes Zertifikat. Ein Wechsel von Build 19 erfordert einen geprüften Export vor jeder Änderung an der bisherigen Installation. Ein Upgrade mit einer später an Tester verteilten APK bleibt der nächste reale Feldnachweis.

Android 8 scheiterte auf diesem softwarebeschleunigten Host vor dem Start der App an der Vendor-Partition. Der signierte Test auf einer zweiten API und der Test auf Leons Galaxy S26 Ultra stehen aus. Die verschlüsselte PKCS12-Sicherung wurde geöffnet und durch eine verifizierte Signatur aus ihrem privaten Schlüssel geprüft. Die getrennte Übergabe des Passworts ist offen.

[Private Build-Metadaten](../../PRIVATE_RELEASES.md) · [CI für den APK-Quellcommit](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/50405200831)

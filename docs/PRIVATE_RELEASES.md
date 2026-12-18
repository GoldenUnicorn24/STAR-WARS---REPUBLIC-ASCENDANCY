# Private Builds und bestätigte Auslieferungen

| Build | Quelle | Nachweis | Verteilung |
| --- | --- | --- | --- |
| 18 / 0.4.3 | Phase-1-Debug laut Grok-Bericht | Bericht nennt das Debug-Zertifikat `b45388fcd0e174b295203c862f345644665e7dbe7f5d617ca57f156d39e752bf` | Testerbestand offen |
| 19 / 0.4.3.1 | `95c07a0911619e9d07b8c0781a38ed8246046a3b`, Actions `50392166290` | APK aus GitHubs Debug-Artefakt mit `aapt2` und `apksigner` geprüft. Eingebettet sind App-ID `com.goldenunicorn24.republicascendancy`, Build 19 und Version 0.4.3.1. Groks Bericht nennt eine separate, lokal signierte APK, die hier nicht vorliegt. | Testerbestand und historische Release-APK offen |
| 20 / 0.4.4 | `codex/v0.4.4-private-premium` | Vorgesehene Gradle-Buildnummer. Authentische Basis-APK und autorisierte PKCS12-Signatur fehlen in dieser Umgebung. | **SIGNING/UPGRADE BLOCKED** |

Die GitHub-API meldete null Releases, einen öffentlichen Repository-Status und grüne Jobs `verify` und `emulator` für den historischen Lauf. Die Cloud meldet keine Secret-Bindungen. Der GitHub-Connector konnte die Secret-Namen nicht abrufen (HTTP 403). Diese Beobachtungen bestätigen weder den Besitz des Schlüssels noch den höchsten an Tester verteilten Build. Der dokumentierte Zertifikatskandidat endet auf `baea8be`. Der vollständige öffentliche Fingerabdruck steht in der Identitätsdatei. [Identitätsdatei](../config/release-identity.json) · [Historischer Abnahmebericht](qa/release-upgrade/UPGRADE_ACCEPTANCE_REPORT.md) · [CI-Lauf](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/50392166290)

Die tatsächliche Debug-APK b19 aus Run `50392166290` hat 44.698.302 Bytes, SHA-256 `21c6034aae1cd2e084c8fb6095383d4bf0ee1d4a2ab75b53a205d66ad32e9f09` und Zertifikat `4474d3d522661b2503e0b7ff151ac883b61c06be12f0ddf2dc04e409ee09e6fc` (v2, Android Debug). Sie passt daher nicht zur dokumentierten permanenten Signatur. Der irreführende Artefaktname nennt v0.4.0, die eingebettete Version ist 0.4.3.1.

## Für die Abnahme erforderlich

Leon stellt in einer geschützten Build-Sitzung den vorhandenen Keystore und die bestätigte höchste Tester-Buildnummer bereit. Eine verfügbare, tatsächlich verteilte Basis-APK oder deren Paketmetadaten dienen als Referenz. Den echten Upgrade-Test samt Spielstandprüfung anschließend nach dem [privaten Release-Prozess](RELEASE_PROCESS.md) durchführen. Eine Übergabe erfolgt erst nach dieser Prüfung.

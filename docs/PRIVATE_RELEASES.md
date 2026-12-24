# Private Builds und bestätigte Auslieferungen

| Build | Quelle | Nachweis | Verteilung |
| --- | --- | --- | --- |
| 18 / 0.4.3 | Phase-1-Debug laut Grok-Bericht | Bericht nennt das Debug-Zertifikat `b45388fcd0e174b295203c862f345644665e7dbe7f5d617ca57f156d39e752bf` | Testerbestand offen |
| 19 / 0.4.3.1 | `95c07a0911619e9d07b8c0781a38ed8246046a3b`, Actions `50392166290` | APK aus GitHubs Debug-Artefakt mit `aapt2` und `apksigner` geprüft. Eingebettet sind App-ID `com.goldenunicorn24.republicascendancy`, Build 19 und Version 0.4.3.1. Groks Bericht nennt eine separate, lokal signierte APK, die hier nicht vorliegt. | Höchste von Leon bestätigte verteilte Nummer. Die Signatur aller individuellen Testerinstallationen ist offen. |
| 20 / 0.4.4 | `a65c90389b309420f5fa2f67999bde67e8348433` | Neue private Installationsbasis mit freigegebenem Schlüssel. APK-Größe 40.841.349 Bytes. SHA-256 `ac99775e0635bd199b431e367686b7a06a23555f7d221044f20397af1a330d31`. | Signiert und zur privaten Übergabe bereit. Upgrade auf QA-Build 21 auf Android 14 abgenommen. |
| 23 / 0.5.0 | `85c3146` | Parallel-Vorschau mit Debug-Signatur und App-ID `.preview`. | Kein Update der regulären App. |
| 24 / 0.6.0 | Branch `claude/v0.6.0-living-galaxy-premium` | Nur unsignierte und Debug-Builds in der CI. **SIGNING BLOCKED**, der dauerhafte Schlüssel lag nicht vor. | Nicht verteilt. Vor der Auslieferung prüfen, dass kein höherer Code verteilt wurde. |
| 24 / 0.6.0 Test | `5bb41ee`, Actions `51040345448` | Debug-Signatur, App-ID `.preview060`, 45.918.872 Bytes, SHA-256 `7c0c318752963d77168525b96b99b71ce6365e00c29377971e95e43419b1d5fb`. | Mit Leons Freigabe als öffentliches Actions-Artefakt bis 21.01.2027. Kein Update der regulären App. |
| 25 / 0.7.0 Test | `32d327e`, lokal gebaut | Debug-Signatur `d467cdfa…6a66`, App-ID `.preview070`, 46.031.522 Bytes, SHA-256 `678693a2bbe3dd9dfcc59d2c1616e0feab96e55aa056ab9bca2a8460f2644d89`. | Nur privat an Leon. Kein Update der regulären App. |
| 25 / 0.7.0 regulär | – | **SIGNING BLOCKED**, der dauerhafte Schlüssel lag nicht vor. | Nicht gebaut. |
| 26 / 0.8.0 Test | `38286a6`, lokal gebaut | Debug-Signatur `d467cdfa…6a66`, App-ID `.preview080`, 47.255.024 Bytes, SHA-256 `3bd97db188a01fb05db3da1e404e4d170773bb7505112615241d607cfa2dc488`. | Nur privat an Leon. Kein Update der regulären App. |
| 26 / 0.8.0 regulär | – | **SIGNING BLOCKED**, der dauerhafte Schlüssel lag nicht vor. | Nicht gebaut. |
| 27 / 1.0.0 Test | `8429630`, lokal gebaut | Debug-Signatur `d467cdfa…6a66`, App-ID `.preview100`, 49.606.638 Bytes, SHA-256 `5895006d62552ef35956b01e7eda77f6a43d21ec98c58d41391498270d056b2f`. | Nur privat an Leon. Kein Update der regulären App. |
| 27 / 1.0.0 regulär | – | **SIGNING BLOCKED**, der dauerhafte Schlüssel lag nicht vor. | Nicht gebaut. |
| 28 / 1.1.0 Test | `5ae0253`, lokal gebaut | Debug-Signatur `d467cdfa…6a66`, App-ID `.preview110`, 50.927.087 Bytes, SHA-256 `a85c69a4520b56bc4618b2abc50a7dd6746b542730b32e6afa710a73a1c4c754`. | Nur privat an Leon. Kein Update der regulären App. |
| 29 / 1.2.0 Test | `43f3bd7`, lokal gebaut | Debug-Signatur `d467cdfa…6a66`, App-ID `.preview120`, 52.942.251 Bytes, SHA-256 `525230a2db7d007cfcd42072bea7e99939254de375ae05f59624e7f567a0e30c`. | Nur privat an den Projekteigentümer. Kein Update der regulären App. |
| 30 / 1.3.0 Test | `b3b574c`, lokal gebaut | Debug-Signatur `d467cdfa…6a66`, App-ID `.preview130`, 70.084.560 Bytes, SHA-256 `f6c48ca1ea95e4d7a788f452ff9e2bfa7ec64ffcb9de50d719507a117322f837`. Enthält die Programmbibliothek für das Sprachmodell, keine Modelldatei. | Nur privat an den Projekteigentümer. Kein Update der regulären App. |

Die GitHub-API meldete null Releases, einen öffentlichen Repository-Status und grüne Jobs `verify` und `emulator` für den historischen Lauf. Die Cloud meldet keine Secret-Bindungen. Der GitHub-Connector konnte die Secret-Namen nicht abrufen (HTTP 403). Diese Beobachtungen betrafen den vorherigen Signaturkandidaten. Die folgenden Abschnitte halten die freigegebene neue Basis und die bestätigte Buildnummer fest. [Identitätsdatei](../config/release-identity.json) · [Historischer Abnahmebericht](qa/release-upgrade/UPGRADE_ACCEPTANCE_REPORT.md) · [CI-Lauf](https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/actions/runs/50392166290)

Die tatsächliche Debug-APK b19 aus Run `50392166290` hat 44.698.302 Bytes, SHA-256 `21c6034aae1cd2e084c8fb6095383d4bf0ee1d4a2ab75b53a205d66ad32e9f09` und Zertifikat `4474d3d522661b2503e0b7ff151ac883b61c06be12f0ddf2dc04e409ee09e6fc` (v2, Android Debug). Sie passt daher nicht zur dokumentierten permanenten Signatur. Der irreführende Artefaktname nennt v0.4.0, die eingebettete Version ist 0.4.3.1.

## Freigegebene neue Installationsbasis

Leon hat die Erstellung einer neuen dauerhaften Signieridentität für die private Basis ausdrücklich freigegeben. Der alte Release-Kandidat `df484d3ca869ca214799ce23d5e6a3fc00482bbbb192f3a140a2e3e40baea8be` war nicht verfügbar. Das Zertifikat der neuen privaten Basis lautet `af17e60c3e4dbbd01a96201809bdc201b5aaaf89380458778df2ee75fef8f1c5`. Die App-ID bleibt erhalten. Android verlangt für den Wechsel von vorhandenen Debug-Installationen einen getrennten Backup- und Migrationsvorgang. Die installierte App und alle Daten bleiben auf den Testgeräten unangetastet, solange die Sicherung nicht geprüft ist.

Die neue Basis wird über den [privaten Release-Prozess](RELEASE_PROCESS.md) gebaut. Signiermaterial und Passwörter bleiben außerhalb des Branches. Die Zwei-APK-Abnahme ist bestanden. Die getrennte Übergabe des Passworts der getesteten Offline-Sicherung ist offen. Build 21 und der Negativtest-Build 22 bleiben für QA reserviert. [Upgrade-Abnahme](qa/v0.4.4/PRIVATE_UPGRADE.md)

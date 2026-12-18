# STAR WARS – REPUBLIC: ASCENDANCY — Dauerhafter Release-, Signierungs- und Update-Prozess

Stand: 18.12.2026 | Verbindlich ab v0.4.3.1 für **alle** Entwicklungsagenten (**Grok, Codex, Claude, Antigravity**) und menschliche Maintainer.

---

## 1. Permanente App-Identität (Vertrag: `config/release-identity.json`)

| Feld | Verbindlicher Wert / Regel |
|---|---|
| `applicationId` | `com.goldenunicorn24.republicascendancy` (**niemals ändern**) |
| `versionCode` | Strikt monoton steigend (Basis ab v0.4.3.1: `19`, jedes Release `> vorheriges Release`) |
| `versionName` | Exakte Release-Version (Format `MAJOR.MINOR.PATCH[.HOTFIX][-pre]`, z. B. `0.4.3.1`) |
| Update-Quelle | Öffentliches GitHub-Repository `GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY` |

### Automatisierte Prüfungen
- **Gradle-Task `verifyReleaseIdentity`** (in `app/build.gradle.kts`, automatisch in `preBuild` und `check` eingebunden): bricht den Build sofort ab, wenn `applicationId`, `minVersionCode` oder `versionName` verletzt werden.
- **CI-/CLI-Skript `scripts/verify_release_identity.py`**: prüft Gradle-Konfiguration, optional eine gebaute APK (`--apk`) via `aapt2` und optional strikten Anstieg gegenüber einer Vorversion (`--previous-apk` / `--previous-version-code`).

---

## 2. Permanente APK-Signierung

### Ausgangsprüfung (18.12.2026)
- Bisherige Releases auf GitHub: **keine (0 Releases)**.
- Bisherige GitHub Actions Secrets: **keine**.
- Frühere Playtest-/Phase-1-APK (`republic-ascendancy-0.4.3-phase1-debug.apk`): signiert mit ephemärem `CN=Android Debug`-Zertifikat (`b45388fcd0e174b295203c862f345644665e7dbe7f5d617ca57f156d39e752bf`). Es existierte kein permanenter Release-Schlüssel.

### Dauerhafter Release-Keystore (einmalig eingerichtet)
- Format: **PKCS12 (`.p12`), RSA 4096 Bit, Gültigkeit 10.000 Tage**
- Alias: `republic-ascendancy-release`
- **Öffentlicher Zertifikats-Fingerprint (SHA-256)** (in `config/release-identity.json` gepinnt):
  `df484d3ca869ca214799ce23d5e6a3fc00482bbbb192f3a140a2e3e40baea8be`
- Signaturverfahren: **APK Signature Scheme v2 + v3** (v1 deaktiviert, `minSdk = 26`).

### Geschützte GitHub Actions Secrets (ausschließlicher Speicherort in CI)
In den Repository-Secrets sind ausschließlich hinterlegt (Werte werden niemals ausgegeben oder committet):
1. `ANDROID_KEYSTORE_BASE64` — Base64-kodierte PKCS12-Keystore-Datei
2. `ANDROID_KEYSTORE_PASSWORD` — Keystore-Passwort
3. `ANDROID_KEY_ALIAS` — Schlüssel-Alias (`republic-ascendancy-release`)
4. `ANDROID_KEY_PASSWORD` — Schlüssel-Passwort

### Unverhandelbare Sicherheitsregeln
- **Niemals** Keystores (`*.p12`, `*.jks`, `*.keystore`), Passwörter, `keystore.properties` oder Tokens committen (`.gitignore` blockiert diese Dateien zusätzlich).
- **Niemals** eigenmächtig einen Ersatzschlüssel für ein späteres Release erzeugen. Ein Schlüsselwechsel bricht Android-In-Place-Updates für alle bestehenden Spieler.
- Für lokale/CI-Release-Builds greift `app/build.gradle.kts` auf die Umgebungsvariablen `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` zu. Mit `REQUIRE_RELEASE_SIGNING=true` bricht der Build sofort ab, wenn Zugangsdaten fehlen.
- Signaturprüfung vor jedem Release: `python3 scripts/verify_apk_signature.py <release.apk>`.

### Sichere Offline-Backup-Strategie (Aktion für Projekteigentümer Leon Stark)
Da GitHub Actions Secrets **write-only** sind (nicht erneut herunterladbar), liegt zur einmaligen Offline-Sicherung eine geschützte Kopie außerhalb des Git-Repositories auf der Box unter:
- `/home/box/.android/republic-ascendancy-release-keystore/republic-ascendancy-release.p12` (`chmod 600`)
- `/home/box/.android/republic-ascendancy-release-keystore/keystore-credentials.txt` (`chmod 600`)

**Verbindliche Backup-Schritte für den Eigentümer:**
1. Beide Dateien auf **mindestens zwei getrennte Offline-Medien** sichern (z. B. verschlüsselter Passwortmanager wie Bitwarden/1Password/KeePassXC + verschlüsselter USB-Stick im Safe).
2. Integrität des Backups durch einen Probelauf von `keytool -list -v -keystore republic-ascendancy-release.p12` prüfen und den öffentlichen SHA-256-Fingerprint `df484d3ca869ca214799ce23d5e6a3fc00482bbbb192f3a140a2e3e40baea8be` bestätigen.
3. Nach erfolgreicher Offline-Verifizierung die temporäre Kopie auf der Box mit `shred -u /home/box/.android/republic-ascendancy-release-keystore/*` sicher löschen.

---

## 3. GitHub Release Pipeline (9 Pflichtschritte)

Die vollständige Release-Pipeline liegt unter `docs/workflows/release.yml` sowie als sofort anwendbarer Git-Patch unter `docs/RELEASE_WORKFLOW_PATCH.diff`.

> **Hinweis zum `workflow`-Scope:** Da das aktuelle CLI-Token nur `gist, read:org, repo` (kein `workflow`-Scope) besitzt, kann `.github/workflows/release.yml` nicht direkt vom Agenten gepusht werden. Nach Freigabe/Einrichtung des `workflow`-Scopes wird der Patch einmalig mit `git apply docs/RELEASE_WORKFLOW_PATCH.diff` eingespielt.

### Verbindliche Pipeline-Schritte
1. **Quellcode & Identität validieren:** `verify_release_identity.py`, `verify_assets.py`, `verify_v03_art.py`, `lintDebug`.
2. **Unit- und Integrationstests:** `testDebugUnitTest`, `:core:simulation:test`, `:core:data:testDebugUnitTest`.
3. **Android-Emulatortests:** `:app:connectedDebugAndroidTest`, `:core:data:connectedDebugAndroidTest` auf API-34-Emulator.
4. **Signierte Release-APK erstellen:** `REQUIRE_RELEASE_SIGNING=true ./gradlew :app:assembleRelease` mit temporär entschlüsseltem Keystore (`trap` löscht nach Build).
5. **Signatur & Paketidentität prüfen:** `verify_release_identity.py --apk ...` und `verify_apk_signature.py ...`.
6. **Update-Kompatibilität mit vorheriger Release-APK testen:** `verify_upgrade_compatibility.py --old-apk ... --new-apk ... --adb` auf dem Android-Emulator.
7. **SHA-256-Prüfsumme & Manifest erzeugen:** `generate_release_checksums.py` erzeugt `.apk.sha256` und `release-manifest.json`.
8. **Release Notes erzeugen:** Versionsdaten, APK-SHA-256, Zertifikats-Fingerprint und bestandene Gates.
9. **GitHub Release veröffentlichen:** Nur bei `publish_release=true` (ausdrückliche Freigabe durch Leon Stark) und nur wenn alle vorherigen Pflichtjobs grün sind.

---

## 4. RepublicOS 7 Update Center (Jetpack Compose)

Implementiert in `app/src/main/kotlin/ascendancy/app/update/` und `app/src/main/kotlin/ascendancy/app/ui/UpdateCenterView.kt`:
- **Automatische Prüfung beim Start:** Non-blocking auf `Dispatchers.IO`; bei fehlender Internetverbindung komplett still (kein Fehlerdialog, kein Spielabbruch).
- **Manuelle Prüfung in den Einstellungen:** Eingebettet im RepublicOS-7-Einstellungsbogen (`REPUBLICOS 7 · UPDATE-CENTER`).
- **Transparenz & Kontrolle:** Zeigt installierte vs. verfügbare Version, Release Notes, Downloadgröße, Fortschrittsbalken, **Download abbrechen** und **Später installieren**.
- **Sicherheitsprüfung vor Installation (`ApkVerifier`):**
  1. Streaming-SHA-256-Prüfsumme gegen Release-`.sha256`-Asset bzw. Release-Metadaten (bei fehlender oder falscher Prüfsumme wird die APK gelöscht und abgelehnt).
  2. Paketidentität (`com.goldenunicorn24.republicascendancy`) und strikt höherer `versionCode`.
  3. Signaturzertifikats-Abgleich gegen die aktuell installierte App via `PackageManager`.
- **Installation:** Offizieller Android-Paketinstaller über `FileProvider` (`${applicationId}.fileprovider`) + `ACTION_VIEW` (`REQUEST_INSTALL_PACKAGES`).
- **Kein Token in der APK:** Verwendet ausschließlich die öffentliche GitHub-Releases-API. Keine erzwungenen Updates, 100 % Offline-Spielbarkeit.

---

## 5. Spielstände, Migration & Export/Import

- **Versioniertes Speicherformat:** `SaveCodec.VERSION = 15` (SHA-256-gesicherter JSON-Umschlag, vollständige Migration von Format 1–14 auf 15).
- **Erhalt aller Spieldaten:** Charaktere, Begleiter, Beziehungen, Flotten, Taskforces, Stationen, Ressourcen, Aufträge und Einstellungen (`preferences`) bleiben bei jedem Update vollständig erhalten.
- **Automatisches lokales Backup vor jeder Migration:** `SaveDatabase.write` legt vor dem Überschreiben automatisch einen `SaveKind.RECOVERY`-Slot (`Sicherung vor Migration (vX → v15)`) mit den unveränderten Original-Bytes an.
- **Manueller Export & Import:** Im Speicherstände-Archiv (`SaveSheet`) jederzeit über Android Storage Access Framework (`CreateDocument` / `OpenDocument`). Auch der Import älterer Spielstände legt vor der Migration automatisch ein Recovery-Backup an.
- **Kein erzwungener Neustart:** Ein Update darf niemals automatisch einen neuen Spielstand erzwingen.

---

## 6. Verbindliche Abnahmetests vor jedem Release

Vor jedem öffentlichen Release nach der Basisversion v0.4.3.1 ist der In-Place-Update-Abnahmetest auf dem Android-Emulator auszuführen:
```bash
python3 scripts/verify_upgrade_compatibility.py \
  --old-apk <vorherige-release.apk> \
  --new-apk <neue-release.apk> \
  --adb \
  --evidence-dir docs/qa/release-upgrade
```
Geprüft und mit Logs + Screenshots dokumentiert werden: identische `applicationId`, identische Signatur, höherer `versionCode`, erfolgreiche Update-Installation ohne Deinstallation (`adb install -r`), vollständiger Spielstanderhalt, erfolgreiche Speichermigration und fehlerfreier Spielstart.

---

## 7. Verbindlichkeit für alle Entwicklungsagenten

Jeder Entwicklungsagent (**Grok, Codex, Claude, Antigravity**) muss vor Release-relevanten Änderungen diese Datei und `config/release-identity.json` einhalten. Abweichungen bedürfen der ausdrücklichen Freigabe von Leon Stark.

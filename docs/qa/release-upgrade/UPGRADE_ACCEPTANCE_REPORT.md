# Release-, Signierungs- und Update-Abnahmebericht (v0.4.3.1)

Stand: 18.12.2026 | Branch: `grok/v0.4.3.1-premium-recovery`

> Historischer Grok-Bericht. Der aktuelle Stand und die private Abnahme stehen in [Private Builds](../../PRIVATE_RELEASES.md).

## 1. Geprüfte Vorversionen & Ausgangslage
- **GitHub Releases:** 0 veröffentlichte Releases vorhanden.
- **Bisherige APK (`republic-ascendancy-0.4.3-phase1-debug.apk`):**
  - `applicationId`: `com.goldenunicorn24.republicascendancy`
  - `versionCode`: `18`, `versionName`: `0.4.3`
  - Signatur: ephemäres `CN=Android Debug`-Zertifikat (`b45388fcd0e174b295203c862f345644665e7dbe7f5d617ca57f156d39e752bf`) — **nicht** kompatibel für ein permanentes Release-In-Place-Update.
- **Dauerhafter Release-Keystore (einmalig eingerichtet):**
  - PKCS12, RSA 4096 Bit, Alias `republic-ascendancy-release`
  - Öffentlicher Zertifikats-SHA-256 (gepinnt in `config/release-identity.json`):
    `df484d3ca869ca214799ce23d5e6a3fc00482bbbb192f3a140a2e3e40baea8be`
  - Hinterlegt ausschließlich in geschützten GitHub Actions Secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`).

## 2. Verifizierte Release-APK (v0.4.3.1, lokal signiert & geprüft)
- Build-Befehl: `REQUIRE_RELEASE_SIGNING=true ./gradlew --no-daemon :app:assembleRelease` -> **BUILD SUCCESSFUL** (inkl. `lintVitalRelease`)
- `scripts/verify_release_identity.py --apk app-release.apk --expected-version-name v0.4.3.1`:
  - `IDENTITY OK: applicationId=com.goldenunicorn24.republicascendancy versionCode=19 versionName=0.4.3.1`
- `scripts/verify_apk_signature.py app-release.apk`:
  - `Schemes: v2=True v3=True`, `Cert SHA256: df484d3ca869ca214799ce23d5e6a3fc00482bbbb192f3a140a2e3e40baea8be`, **SIGNATURE OK**
- `scripts/generate_release_checksums.py`:
  - Größe: `40.858.257` Bytes (39 MB)
  - APK SHA-256: `60fe6d0b20b6341172b2f306d6f9aedf46d7882d6260f350e592444d146ea1d2`

## 3. Automatisierte Tests (Lokal & CI-Emulator)
- `:app:verifyReleaseIdentity` — **PASS**
- `:core:data:testDebugUnitTest --tests "ascendancy.data.ReleaseMigrationTest"` — **PASS**
  - Format-14-Spielstand (Charakter, Begleiter/Personen, Beziehungen, Flotten, Taskforces, Ressourcen, Einstellungen) migriert sauber auf Format 15 mit automatischem `SaveKind.RECOVERY`-Backup (`Sicherung vor Migration (v14 → v15)`), ohne neuen Spielstand zu erzwingen.
  - Legacy-Fixtures (`v011-active.json`, `v022-active.json`) migrieren sauber.
  - Manueller Export & Import inkl. automatischem Recovery-Backup bei Legacy-Import bestanden.
- `:app:testDebugUnitTest --tests "ascendancy.app.update.UpdateCenterTest"` — **PASS**
  - SemVer-Vergleich, GitHub-Releases-Parser, SHA-256-Prüfung, Offline-Start still, manueller Offline-Fehler, Download + Abbruch + Verifikation + „Später installieren“ + Compose-UI bestanden.
- `:app:lintDebug` & `:app:assembleDebugAndroidTest` — **PASS**
- **CI-Lauf `50392166290` (Commit `95c07a0`) — BEIDE Jobs GRÜN (`verify`: success in 1m37s, `emulator`: success in 7m40s)**, inkl. `:app:connectedDebugAndroidTest` (`ReleaseUpgradeQaDeviceTest`) auf GitHub Actions Android-Emulator (API 34):
  - Prüft permanente `applicationId`, `versionCode >= 19`, `versionName == 0.4.3.1`, Signaturzertifikat, echte SQLite-Persistenz und rendert das RepublicOS-7-Update-Center als Emulator-Screenshot (`14-update-center.png`).

## 4. Ehrlicher Status des Zwei-APK-In-Place-Upgrade-Tests (Abschnitt F)
- **Skript & Pipeline fertig:** `scripts/verify_upgrade_compatibility.py` (`--old-apk`, `--new-apk`, `--adb`, Logs + Vorher/Nachher-Screenshots) und Job `6. In-Place Emulator Upgrade Compatibility Test` in `docs/workflows/release.yml.disabled` / `docs/RELEASE_WORKFLOW_PATCH.diff.disabled` sind vollständig implementiert.
- **Aktuell noch BLOCKED / ausstehend für den Live-Zwei-APK-Upgrade-Lauf:**
  1. Es existiert noch keine frühere, mit dem permanenten Release-Schlüssel signierte Release-APK (v0.4.3 war eine ephemäre Debug-APK; v0.4.3.1 wird die erste permanent signierte Basisversion).
  2. Der Release-Workflow (`.github/workflows/release.yml`) kann wegen fehlendem `workflow`-Scope des `gh`-Tokens nur als Entwurf vorliegen. Die Veröffentlichungspipeline ist seit v0.4.4 stillgelegt.

package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ascendancy.app.CampaignViewModel
import ascendancy.app.update.ReleaseInfo
import ascendancy.app.update.UpdateState
import ascendancy.app.update.formatByteSize
import ascendancy.designsystem.*

/**
 * Native RepublicOS 7 Update Center embedded in Settings.
 * Uses only RepublicOS 7 tokens, PlateShape, and German copy; never forces updates.
 */
@Composable
internal fun UpdateCenterSection(model: CampaignViewModel) {
    val state by model.updates.state.collectAsStateWithLifecycle()
    UpdateCenterPanel(
        installedVersion = model.updates.installedVersionName,
        installedVersionCode = model.updates.installedVersionCode,
        state = state,
        onCheck = { model.updates.checkForUpdates(automatic = false) },
        onDownload = { model.updates.startDownload(it) },
        onCancelDownload = { model.updates.cancelDownload() },
        onInstall = { model.installUpdate(it) },
        onInstallLater = { model.updates.dismissForLater() },
    )
}

@Composable
internal fun UpdateCenterPanel(
    installedVersion: String,
    installedVersionCode: Long,
    state: UpdateState,
    onCheck: () -> Unit,
    onDownload: (ReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: (String) -> Unit,
    onInstallLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val availableLabel = when (state) {
        is UpdateState.UpdateAvailable -> "v${state.release.versionName}"
        is UpdateState.Downloading -> "v${state.release.versionName}"
        is UpdateState.Verifying -> "v${state.release.versionName}"
        is UpdateState.ReadyToInstall -> "v${state.release.versionName}"
        is UpdateState.UpToDate -> "Aktuell"
        is UpdateState.Checking -> "Prüfe …"
        is UpdateState.Error -> if (state.offline) "Offline" else "Fehler"
        UpdateState.Idle -> "Nicht geprüft"
    }
    val availableAccent = when (state) {
        is UpdateState.UpdateAvailable, is UpdateState.ReadyToInstall -> Republic.Mint
        is UpdateState.Downloading, is UpdateState.Verifying, is UpdateState.Checking -> Republic.Blue
        is UpdateState.Error -> Republic.Amber
        else -> Republic.Paper
    }

    RepublicPanel(
        modifier = modifier.fillMaxWidth().testTag("update_center_panel"),
        color = Republic.Oled.copy(alpha = 0.45f),
    ) {
        Eyebrow("REPUBLICOS 7 · UPDATE-CENTER", Republic.Blue)
        CompactMetricStrip(
            listOf(
                Triple("INSTALLIERT", "v$installedVersion (b$installedVersionCode)", Republic.Paper),
                Triple("VERFÜGBAR", availableLabel, availableAccent),
            ),
        )

        when (state) {
            UpdateState.Idle -> {
                Caption("Prüft offizielle GitHub Releases auf neue Versionen. Updates sind optional — das Spiel bleibt jederzeit offline spielbar.")
                PremiumSecondaryButton(
                    label = "Nach Updates suchen",
                    onClick = onCheck,
                    modifier = Modifier.fillMaxWidth().testTag("update_check_button"),
                    icon = Glyphs.Sensors,
                )
            }

            UpdateState.Checking -> {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = Republic.Blue,
                    trackColor = Republic.Raised,
                )
                Caption("Suche nach neuen Versionen auf GitHub Releases …")
            }

            is UpdateState.UpToDate -> {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Republic.Mint,
                    modifier = Modifier.testTag("update_status_uptodate"),
                )
                PremiumSecondaryButton(
                    label = "Erneut prüfen",
                    onClick = onCheck,
                    modifier = Modifier.fillMaxWidth().testTag("update_check_button"),
                    icon = Glyphs.Sensors,
                )
            }

            is UpdateState.UpdateAvailable -> {
                ReleaseNotesBlock(state.release)
                PremiumPrimaryButton(
                    label = "Herunterladen (${formatByteSize(state.release.apkSizeBytes)})",
                    onClick = { onDownload(state.release) },
                    modifier = Modifier.fillMaxWidth().testTag("update_download_button"),
                )
                PremiumSecondaryButton(
                    label = "Später installieren",
                    onClick = onInstallLater,
                    modifier = Modifier.fillMaxWidth().testTag("update_later_button"),
                )
            }

            is UpdateState.Downloading -> {
                val pct = state.progress?.let { (it * 100).toInt() }
                Text(
                    text = if (pct != null) {
                        "Lade v${state.release.versionName} … $pct % (${formatByteSize(state.bytesDownloaded)} / ${formatByteSize(state.totalBytes)})"
                    } else {
                        "Lade v${state.release.versionName} … ${formatByteSize(state.bytesDownloaded)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Republic.Paper,
                    modifier = Modifier.testTag("update_download_progress_text"),
                )
                val p = state.progress
                if (p != null) {
                    LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.fillMaxWidth().height(4.dp).testTag("update_download_progress"),
                        color = Republic.Blue,
                        trackColor = Republic.Raised,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(4.dp).testTag("update_download_progress"),
                        color = Republic.Blue,
                        trackColor = Republic.Raised,
                    )
                }
                PremiumSecondaryButton(
                    label = "Download abbrechen",
                    onClick = onCancelDownload,
                    modifier = Modifier.fillMaxWidth().testTag("update_cancel_button"),
                )
            }

            is UpdateState.Verifying -> {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = Republic.Mint,
                    trackColor = Republic.Raised,
                )
                Caption(state.stage)
            }

            is UpdateState.ReadyToInstall -> {
                ReleaseNotesBlock(state.release)
                Text(
                    text = "Prüfsumme (SHA-256) und App-Signatur erfolgreich verifiziert.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Republic.Mint,
                    modifier = Modifier.testTag("update_verified_text"),
                )
                Caption("SHA-256: ${state.verifiedSha256.take(16)}… · Bestehende Spielstände bleiben erhalten.")
                PremiumPrimaryButton(
                    label = "Über Paketinstaller installieren",
                    onClick = { onInstall(state.apkFilePath) },
                    modifier = Modifier.fillMaxWidth().testTag("update_install_button"),
                )
                PremiumSecondaryButton(
                    label = "Später installieren",
                    onClick = onInstallLater,
                    modifier = Modifier.fillMaxWidth().testTag("update_later_button"),
                )
            }

            is UpdateState.Error -> {
                Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Republic.Amber,
                    modifier = Modifier.testTag("update_error_text"),
                )
                if (state.retryable) {
                    PremiumSecondaryButton(
                        label = "Erneut prüfen",
                        onClick = onCheck,
                        modifier = Modifier.fillMaxWidth().testTag("update_retry_button"),
                        icon = Glyphs.Sensors,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseNotesBlock(release: ReleaseInfo) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleMedium,
                color = Republic.Paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Caption(formatByteSize(release.apkSizeBytes))
        }
        Text(
            text = release.releaseNotes,
            style = MaterialTheme.typography.bodySmall,
            color = Republic.Muted,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("update_release_notes"),
        )
    }
}

/**
 * Non-intrusive, dismissible update notice on the main menu.
 * Never shown offline and never blocks launching or continuing a campaign.
 */
@Composable
internal fun UpdateAvailableBanner(
    state: UpdateState,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val available = state as? UpdateState.UpdateAvailable ?: return
    if (available.dismissed) return

    RepublicPanel(
        modifier = Modifier.fillMaxWidth().testTag("menu_update_banner"),
        color = Republic.Base.copy(alpha = 0.92f),
    ) {
        Eyebrow("UPDATE VERFÜGBAR · OPTIONAL", Republic.Mint)
        Text(
            text = "Version ${available.release.versionName} steht bereit (${formatByteSize(available.release.apkSizeBytes)}).",
            style = MaterialTheme.typography.bodyMedium,
            color = Republic.Paper,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PremiumPrimaryButton(
                label = "Update-Center",
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f).testTag("menu_update_open"),
            )
            PremiumSecondaryButton(
                label = "Später",
                onClick = onDismiss,
                modifier = Modifier.weight(1f).testTag("menu_update_dismiss"),
            )
        }
    }
}

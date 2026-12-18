package ascendancy.app.update

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import ascendancy.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * RepublicOS 7 Update Center coordinator.
 * - Non-blocking startup check (silent when offline)
 * - Manual check in Settings
 * - Cancellable download with live progress
 * - SHA-256 + signing certificate verification before handing off to Android package installer
 * - Never forces updates; full offline playability guaranteed
 */
class UpdateManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val transport: UpdateTransport = HttpUpdateTransport(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val installedVersionName: String = BuildConfig.VERSION_NAME,
    val installedVersionCode: Long = BuildConfig.VERSION_CODE.toLong(),
    private val githubOwner: String = "GoldenUnicorn24",
    private val githubRepo: String = "STAR-WARS---REPUBLIC-ASCENDANCY",
    private val verifier: (File, String?) -> ApkVerificationResult = { file, sha ->
        ApkVerifier.verifyDownloadedApk(
            context = context,
            apkFile = file,
            expectedSha256 = sha,
            installedVersionCode = installedVersionCode,
        )
    },
    private val onlineCheck: () -> Boolean = { isNetworkAvailable(context) },
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var dismissedTag: String? = null
    private val userAgent = "RepublicAscendancy/$installedVersionName (Android)"

    fun checkForUpdates(automatic: Boolean = false) {
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Verifying) return
        activeJob?.cancel()
        activeJob = scope.launch(ioDispatcher) {
            if (!onlineCheck()) {
                if (!automatic) {
                    _state.value = UpdateState.Error(
                        message = "Keine Internetverbindung. Republic: Ascendancy bleibt vollständig offline spielbar.",
                        offline = true,
                        retryable = true,
                    )
                }
                return@launch
            }

            if (!automatic) {
                _state.value = UpdateState.Checking
            }

            when (val result = transport.fetchLatestRelease(githubOwner, githubRepo, userAgent)) {
                is ReleaseFetchResult.NoReleasePublished -> {
                    if (!automatic) {
                        _state.value = UpdateState.UpToDate(
                            installedVersion = installedVersionName,
                            message = "Kein neueres öffentliches Release veröffentlicht.",
                        )
                    }
                }
                is ReleaseFetchResult.Failure -> {
                    if (!automatic) {
                        _state.value = UpdateState.Error(
                            message = result.message,
                            offline = result.offline,
                            retryable = true,
                        )
                    }
                }
                is ReleaseFetchResult.Found -> {
                    val release = result.release
                    val newerBySemver = SemanticVersion.isNewer(release.versionName, installedVersionName)
                    val newerByCode = release.versionCode != null && release.versionCode > installedVersionCode
                    if (newerBySemver || newerByCode) {
                        val wasDismissed = automatic && dismissedTag == release.tagName
                        _state.value = UpdateState.UpdateAvailable(release, dismissed = wasDismissed)
                    } else if (!automatic) {
                        _state.value = UpdateState.UpToDate(installedVersion = installedVersionName)
                    }
                }
            }
        }
    }

    fun startDownload(release: ReleaseInfo) {
        if (!onlineCheck()) {
            _state.value = UpdateState.Error(
                message = "Download nicht möglich: Keine Internetverbindung.",
                offline = true,
                retryable = true,
            )
            return
        }

        activeJob?.cancel()
        activeJob = scope.launch(ioDispatcher) {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val safeName = release.apkName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val partFile = File(updatesDir, "$safeName.part")
            val finalFile = File(updatesDir, safeName)

            try {
                partFile.delete()
                _state.value = UpdateState.Downloading(release, 0L, release.apkSizeBytes)

                transport.downloadFile(release.apkDownloadUrl, partFile, userAgent) { downloaded, total ->
                    val effectiveTotal = if (total > 0L) total else release.apkSizeBytes
                    _state.value = UpdateState.Downloading(release, downloaded, effectiveTotal)
                }

                _state.value = UpdateState.Verifying(release, "Prüfe SHA-256-Prüfsumme …")
                val expectedSha = resolveExpectedSha256(release)

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                _state.value = UpdateState.Verifying(release, "Prüfe Paketidentität und Signatur …")
                val verification = verifier(finalFile, expectedSha)
                if (!verification.ok) {
                    finalFile.delete()
                    _state.value = UpdateState.Error(
                        message = verification.errorMessage ?: "Sicherheitsprüfung der APK fehlgeschlagen.",
                        offline = false,
                        retryable = true,
                    )
                    return@launch
                }

                _state.value = UpdateState.ReadyToInstall(
                    release = release,
                    apkFilePath = finalFile.absolutePath,
                    verifiedSha256 = verification.sha256,
                    signatureVerified = verification.signatureMatched,
                )
            } catch (cancelled: CancellationException) {
                partFile.delete()
                _state.value = UpdateState.UpdateAvailable(release, dismissed = false)
                throw cancelled
            } catch (error: Exception) {
                partFile.delete()
                _state.value = UpdateState.Error(
                    message = error.message ?: "Download fehlgeschlagen.",
                    offline = !onlineCheck(),
                    retryable = true,
                )
            }
        }
    }

    fun cancelDownload() {
        val current = _state.value
        activeJob?.cancel()
        activeJob = null
        if (current is UpdateState.Downloading) {
            _state.value = UpdateState.UpdateAvailable(current.release, dismissed = false)
        }
    }

    fun dismissForLater() {
        when (val current = _state.value) {
            is UpdateState.UpdateAvailable -> {
                dismissedTag = current.release.tagName
                _state.value = current.copy(dismissed = true)
            }
            is UpdateState.ReadyToInstall -> {
                dismissedTag = current.release.tagName
                _state.value = UpdateState.UpdateAvailable(current.release, dismissed = true)
            }
            else -> Unit
        }
    }

    fun installDownloadedApk(apkFilePath: String): String? {
        val file = File(apkFilePath)
        if (!file.isFile) return "Die heruntergeladene APK-Datei wurde nicht gefunden."

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return "Bitte erlaube die Installation aus dieser Quelle und tippe anschließend erneut auf Installieren."
        }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return null
    }

    private suspend fun resolveExpectedSha256(release: ReleaseInfo): String? = withContext(ioDispatcher) {
        if (!release.inlineSha256.isNullOrBlank()) return@withContext release.inlineSha256
        val shaUrl = release.sha256AssetUrl ?: return@withContext null
        val text = runCatching { transport.fetchText(shaUrl, userAgent) }.getOrNull() ?: return@withContext null
        GitHubReleaseParser.parseSha256File(text, release.apkName)
    }

    companion object {
        fun isNetworkAvailable(context: Context): Boolean {
            return try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } catch (_: Exception) {
                false
            }
        }
    }
}

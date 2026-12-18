package ascendancy.app.update

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.BuildConfig
import ascendancy.app.registerComposeHost
import ascendancy.app.ui.UpdateAvailableBanner
import ascendancy.app.ui.UpdateCenterPanel
import ascendancy.app.ui.UpdateCenterSection
import ascendancy.designsystem.RepublicTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class UpdateCenterTest {
    @get:Rule(order = 0)
    val composeHost = registerComposeHost()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun privateUpdateCenterShowsInstalledBuildAndAndroidUpdateInstructions() {
        compose.setContent { RepublicTheme { UpdateCenterSection() } }
        compose.onNodeWithTag("update_center_panel").assertIsDisplayed()
        compose.onNodeWithText("Installiert: Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}").assertIsDisplayed()
        compose.onNodeWithText("Android-Dateimanager", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("update_check_button").assertDoesNotExist()
        compose.onNodeWithTag("menu_update_banner").assertDoesNotExist()
    }

    private val sampleReleaseJson = """
        {
          "tag_name": "v0.4.4",
          "name": "Republic: Ascendancy v0.4.4",
          "draft": false,
          "published_at": "2026-12-20T12:00:00Z",
          "html_url": "https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/releases/tag/v0.4.4",
          "body": "Neue Missionen und Stabilitätsverbesserungen. SHA-256: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
          "assets": [
            {
              "name": "republic-ascendancy-v0.4.4-b20-release.apk",
              "size": 45200000,
              "browser_download_url": "https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/releases/download/v0.4.4/republic-ascendancy-v0.4.4-b20-release.apk"
            },
            {
              "name": "republic-ascendancy-v0.4.4-b20-release.apk.sha256",
              "size": 112,
              "browser_download_url": "https://github.com/GoldenUnicorn24/STAR-WARS---REPUBLIC-ASCENDANCY/releases/download/v0.4.4/republic-ascendancy-v0.4.4-b20-release.apk.sha256"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun semanticVersionComparisonHandlesThreeAndFourPartVersions() {
        assertTrue(SemanticVersion.isNewer("0.4.3.1", "0.4.3"))
        assertTrue(SemanticVersion.isNewer("0.4.4", "0.4.3.1"))
        assertTrue(SemanticVersion.isNewer("v1.0.0", "0.9.9.9"))
        assertFalse(SemanticVersion.isNewer("0.4.3.1", "0.4.3.1"))
        assertFalse(SemanticVersion.isNewer("0.4.3", "0.4.3.1"))
        assertTrue(SemanticVersion.isNewer("0.4.4", "0.4.4-rc.1"))
    }

    @Test
    fun parserExtractsReleaseNotesAssetsAndSha256() {
        val release = GitHubReleaseParser.parseLatestRelease(sampleReleaseJson)
        assertNotNull(release)
        release!!
        assertEquals("v0.4.4", release.tagName)
        assertEquals("0.4.4", release.versionName)
        assertEquals(20, release.versionCode)
        assertEquals(45_200_000L, release.apkSizeBytes)
        assertEquals("a".repeat(64), release.inlineSha256)
        assertTrue(release.sha256AssetUrl!!.endsWith(".sha256"))

        val shaFileBody = "b".repeat(64) + "  republic-ascendancy-v0.4.4-b20-release.apk"
        val parsedSha = GitHubReleaseParser.parseSha256File(
            shaFileBody,
            "republic-ascendancy-v0.4.4-b20-release.apk",
        )
        assertEquals("b".repeat(64), parsedSha)
    }

    @Test
    fun apkVerifierComputesAndChecksSha256() {
        val tmp = File.createTempFile("apk-verifier-test", ".apk")
        try {
            tmp.writeText("republic-ascendancy-binary-payload")
            val sha = ApkVerifier.computeSha256(tmp)
            assertEquals(64, sha.length)
            assertTrue(ApkVerifier.sha256Matches(sha, sha.uppercase()))
            assertFalse(ApkVerifier.sha256Matches(sha, "0".repeat(64)))
        } finally {
            tmp.delete()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun managerOfflineStartupIsSilentAndManualCheckShowsOfflineError() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val fakeTransport = object : UpdateTransport {
            override suspend fun fetchLatestRelease(owner: String, repo: String, userAgent: String) =
                ReleaseFetchResult.Failure("Offline", offline = true)
            override suspend fun fetchText(url: String, userAgent: String) = null
            override suspend fun downloadFile(url: String, targetFile: File, userAgent: String, onProgress: (Long, Long) -> Unit) = Unit
        }
        val manager = UpdateManager(
            context = context,
            scope = this,
            transport = fakeTransport,
            ioDispatcher = dispatcher,
            installedVersionName = "0.4.3.1",
            installedVersionCode = 19L,
            onlineCheck = { false },
        )

        manager.checkForUpdates(automatic = true)
        advanceUntilIdle()
        assertEquals(UpdateState.Idle, manager.state.value)

        manager.checkForUpdates(automatic = false)
        advanceUntilIdle()
        val state = manager.state.value
        assertTrue(state is UpdateState.Error && state.offline)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun managerDownloadsVerifiesAndAllowsDismissingForLater() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val release = GitHubReleaseParser.parseLatestRelease(sampleReleaseJson)!!
        val fakeTransport = object : UpdateTransport {
            override suspend fun fetchLatestRelease(owner: String, repo: String, userAgent: String) =
                ReleaseFetchResult.Found(release)
            override suspend fun fetchText(url: String, userAgent: String) = null
            override suspend fun downloadFile(url: String, targetFile: File, userAgent: String, onProgress: (Long, Long) -> Unit) {
                targetFile.writeBytes(ByteArray(1024) { 7 })
                onProgress(512L, 1024L)
                onProgress(1024L, 1024L)
            }
        }
        val manager = UpdateManager(
            context = context,
            scope = this,
            transport = fakeTransport,
            ioDispatcher = dispatcher,
            installedVersionName = "0.4.3.1",
            installedVersionCode = 19L,
            onlineCheck = { true },
            verifier = { file, expected ->
                val sha = ApkVerifier.computeSha256(file)
                assertEquals("a".repeat(64), expected)
                ApkVerificationResult(ok = true, sha256 = sha, signatureMatched = true)
            },
        )

        manager.checkForUpdates(automatic = false)
        advanceUntilIdle()
        assertTrue(manager.state.value is UpdateState.UpdateAvailable)

        manager.startDownload(release)
        advanceUntilIdle()
        val ready = manager.state.value as UpdateState.ReadyToInstall
        assertTrue(ready.signatureVerified)
        assertTrue(File(ready.apkFilePath).isFile)

        manager.dismissForLater()
        val dismissed = manager.state.value as UpdateState.UpdateAvailable
        assertTrue(dismissed.dismissed)
        File(ready.apkFilePath).delete()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun managerCancelsDownloadCleanly() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val release = GitHubReleaseParser.parseLatestRelease(sampleReleaseJson)!!
        val gate = CompletableDeferred<Unit>()
        val fakeTransport = object : UpdateTransport {
            override suspend fun fetchLatestRelease(owner: String, repo: String, userAgent: String) =
                ReleaseFetchResult.Found(release)
            override suspend fun fetchText(url: String, userAgent: String) = null
            override suspend fun downloadFile(url: String, targetFile: File, userAgent: String, onProgress: (Long, Long) -> Unit) {
                targetFile.writeBytes(ByteArray(64))
                onProgress(64L, 1024L)
                gate.await()
            }
        }
        val manager = UpdateManager(
            context = context,
            scope = this,
            transport = fakeTransport,
            ioDispatcher = dispatcher,
            installedVersionName = "0.4.3.1",
            installedVersionCode = 19L,
            onlineCheck = { true },
        )

        manager.startDownload(release)
        testScheduler.runCurrent()
        assertTrue(manager.state.value is UpdateState.Downloading)

        manager.cancelDownload()
        advanceUntilIdle()
        assertTrue(manager.state.value is UpdateState.UpdateAvailable)
    }

    @Test
    fun updateCenterUiDisplaysAvailableUpdateAndAllowsLater() {
        val release = GitHubReleaseParser.parseLatestRelease(sampleReleaseJson)!!
        var laterClicked = false
        var downloadClicked = false

        compose.setContent {
            RepublicTheme {
                UpdateCenterPanel(
                    installedVersion = "0.4.3.1",
                    installedVersionCode = 19L,
                    state = UpdateState.UpdateAvailable(release),
                    onCheck = {},
                    onDownload = { downloadClicked = true },
                    onCancelDownload = {},
                    onInstall = {},
                    onInstallLater = { laterClicked = true },
                )
            }
        }

        compose.onNodeWithTag("update_center_panel").assertIsDisplayed()
        compose.onNodeWithText("v0.4.3.1 (b19)").assertIsDisplayed()
        compose.onNodeWithText("v0.4.4").assertIsDisplayed()
        compose.onNodeWithTag("update_release_notes").assertIsDisplayed()
        compose.onNodeWithTag("update_download_button").performClick()
        compose.onNodeWithTag("update_later_button").performClick()
        assertTrue(downloadClicked)
        assertTrue(laterClicked)
    }

    @Test
    fun mainMenuBannerHidesWhenDismissed() {
        val release = GitHubReleaseParser.parseLatestRelease(sampleReleaseJson)!!
        compose.setContent {
            RepublicTheme {
                UpdateAvailableBanner(
                    state = UpdateState.UpdateAvailable(release, dismissed = true),
                    onOpenSettings = {},
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithTag("menu_update_banner").assertDoesNotExist()
    }
}

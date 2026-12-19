package ascendancy.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.pm.PackageInfoCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.app.update.ApkVerifier
import ascendancy.data.CampaignRepository
import ascendancy.data.SaveKind
import ascendancy.model.CommanderDraft
import ascendancy.model.EntityId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseUpgradeQaDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun verifyPermanentIdentitySignatureAndUpdateCenterOnEmulator() {
        val context: Context = rule.activity.applicationContext
        assertEquals("com.goldenunicorn24.republicascendancy", context.packageName)
        assertTrue("versionCode must be >= 20", BuildConfig.VERSION_CODE >= 20)
        @Suppress("DEPRECATION")
        val installed = context.packageManager.getPackageInfo(context.packageName, 0)
        assertEquals(BuildConfig.VERSION_NAME, installed.versionName)
        assertEquals(BuildConfig.VERSION_CODE.toLong(), PackageInfoCompat.getLongVersionCode(installed))
        assertTrue("Unexpected version format", BuildConfig.VERSION_NAME.matches(Regex("\\d+(\\.\\d+){2,3}(-[a-zA-Z0-9.]+)?")))

        val certs = ApkVerifier.extractInstalledCertSha256(context.packageManager, context.packageName)
        assertTrue("Installed APK must expose at least one signing certificate", certs.isNotEmpty())

        runBlocking {
            val dbName = "emulator-upgrade-qa.db"
            context.deleteDatabase(dbName)
            val repo = CampaignRepository(context, dbName)
            try {
                repo.start(CommanderDraft("Emulator Admiral", EntityId("system.coruscant"), 30, "er/ihm"))
                val created = requireNotNull(repo.world.value)
                val saved = repo.save("Emulator Stand")
                assertEquals(SaveKind.MANUAL, saved.kind)
                val reloaded = requireNotNull(repo.preview(saved.id))
                assertEquals(created.player.name, reloaded.player.name)
                assertEquals(created.fleets.size, reloaded.fleets.size)
            } finally {
                repo.close()
                context.deleteDatabase(dbName)
            }
        }

        rule.waitForIdle()
        rule.onNodeWithContentDescription("Einstellungen").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("update_center_panel").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Installiert: Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}").performScrollTo().assertIsDisplayed()
        rule.waitForIdle()
        captureQaScreenshot(InstrumentationRegistry.getInstrumentation(), "14-update-center")
    }
}

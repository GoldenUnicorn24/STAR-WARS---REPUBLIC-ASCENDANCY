package ascendancy.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import java.io.File

@RunWith(AndroidJUnit4::class)
class ReleaseUpgradeQaDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun verifyPermanentIdentitySignatureAndUpdateCenterOnEmulator() {
        val context: Context = rule.activity.applicationContext
        assertEquals("com.goldenunicorn24.republicascendancy", context.packageName)
        assertTrue("versionCode must be >= 19", BuildConfig.VERSION_CODE >= 19)
        assertEquals("0.4.3.1", BuildConfig.VERSION_NAME)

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
        Thread.sleep(500)

        val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val bmp = requireNotNull(uiAutomation.takeScreenshot()) {
            "uiAutomation.takeScreenshot() returned null"
        }
        val localShot = File(context.cacheDir, "14-update-center.png")
        localShot.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(localShot.isFile && localShot.length() > 1000L)
        uiAutomation.executeShellCommand("mkdir -p /data/local/tmp/design-qa && cp ${localShot.absolutePath} /data/local/tmp/design-qa/14-update-center.png").close()
    }
}

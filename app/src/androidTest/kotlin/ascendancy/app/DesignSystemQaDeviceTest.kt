package ascendancy.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Captures genuine Android Emulator portrait screenshots of the core RepublicOS 7 screens
 * for before/after visual verification. Pulled into build/emulator-qa/design-qa/ by Gradle.
 */
@RunWith(AndroidJUnit4::class)
class DesignSystemQaDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            instrumentation.targetContext.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking {
                ascendancy.data.CampaignRepository(instrumentation.targetContext).apply {
                    writePreference("intro", "done")
                    close()
                }
            }
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private val world get() = checkNotNull(vm.world.value)

    @Test
    fun capturePortraitDesignSystemScreens() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitUntil(30_000) { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT }

        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        capture("01-main-menu")

        tapTag("new_campaign")
        tapTag("templates")
        tapTag("v1.COMMANDER")
        compose.onNode(hasSetTextAction() and hasText("Name")).performScrollTo().performTextInput("Ari Sol")
        Espresso.closeSoftKeyboard()
        tapTag("origins_begin")
        Thread.sleep(400)
        tapTag("origins_launch_campaign")
        compose.waitUntil(45_000) { vm.world.value != null }
        settle()
        capture("02-today")

        tapTag("nav_PROFILE")
        settle()
        capture("03-profile")

        tapTag("nav_MANAGE")
        settle()
        capture("04-command")

        val fleet = world.fleets.first { world.canCommand(world.playerId, it) }
        compose.onAllNodesWithText(fleet.name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()
        scrollToTag("designate_flagship")
        compose.onNodeWithTag("designate_flagship").assertIsDisplayed()
        capture("05-fleet-command")

        Espresso.pressBack()
        settle()

        tapTag("nav_HOLONET")
        settle()
        runCatching { tapTag("contacts_Nachrichten") }
        settle()
        capture("06-holonet-news")

        runCatching { tapTag("contacts_Menschen") }
        settle()
        val companion = world.people.firstOrNull { it.id != world.playerId && it.locationId == world.player.locationId && it.id !in world.unmet }
            ?: world.people.first { it.id != world.playerId }
        val listNodes = compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes()
        if (listNodes.isNotEmpty()) {
            runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(companion.name, substring = true)) }
        }
        compose.onAllNodesWithText(companion.name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()
        capture("07-companion-dossier")

        compose.onAllNodesWithText("Zustand & Befinden").onFirst().performScrollTo()
        compose.waitForIdle()
        compose.onNodeWithText("Zustand & Befinden").assertIsDisplayed()
        capture("07b-companion-vitals")

        scrollToTag("run_mentoring")
        compose.onNodeWithTag("run_mentoring").assertIsDisplayed()
        capture("08-companion-mentoring")
    }

    private fun tapTag(tag: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun scrollToTag(tag: String) {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
        compose.waitForIdle()
    }

    private fun settle() {
        compose.waitUntil(30_000) { !vm.busy }
        compose.waitForIdle()
        Thread.sleep(250)
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "takeScreenshot returned null for $name" }
        val extDir = checkNotNull(instrumentation.targetContext.getExternalFilesDir("design-qa")).apply { mkdirs() }
        val tmp = File(extDir, "$name.png")
        tmp.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
        // executeShellCommand executes binaries directly without sh -c, so run mkdir and cp separately.
        runShell("mkdir -p /data/local/tmp/design-qa")
        runShell("cp ${tmp.absolutePath} /data/local/tmp/design-qa/$name.png")
        // Strict: stat prints only the byte size on success; a missing file yields an error text, which is not a number.
        val size = runShell("stat -c %s /data/local/tmp/design-qa/$name.png").trim().toLongOrNull() ?: -1L
        org.junit.Assert.assertTrue("Screenshot not persisted to /data/local/tmp/design-qa/$name.png (size=$size)", size > 0L)
        tmp.delete()
    }

    private fun runShell(cmd: String): String =
        instrumentation.uiAutomation.executeShellCommand(cmd).use { pfd ->
            android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
        }
}

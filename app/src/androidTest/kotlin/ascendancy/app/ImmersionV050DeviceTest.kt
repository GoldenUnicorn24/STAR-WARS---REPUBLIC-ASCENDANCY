package ascendancy.app

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ImmersionV050DeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val cleanDb = object : ExternalResource() {
        override fun before() {
            val context = instrumentation.targetContext
            context.deleteDatabase("campaign.db")
            val draft = LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(
                name = "Lina Vale", age = 17, career = CompanionCareer.JEDI, rank = "rank.jedi.padawan",
                posting = ServicePosting.SUBORDINATE, meeting = MeetingKind.BRIEFING, directAssignDayOne = true,
            ))
            runBlocking {
                val repo = CampaignRepository(context)
                try {
                    repo.writePreference("intro", "done")
                    repo.writePreference("masterVolume", "0")
                    repo.start(draft.commander())
                } finally {
                    repo.close()
                }
            }
        }
    }

    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    @Test fun assignedCompanionQuartersAndPublicHoloContact() {
        tap("continue_campaign", scroll = true)
        tap("nav_PROFILE")
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("official_assignment"))
        compose.onNodeWithTag("official_assignment").assertIsDisplayed()
        capture("01-profil-zuteilung")

        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("open_quarters"))
        tap("open_quarters")
        compose.onNodeWithTag("quarters").assertExists()
        capture("02-quartier")
        tap("quarters_rest")
        compose.waitUntil(45_000) { vm.world.value?.player?.lastTrainingHour != null }
        Espresso.pressBack()

        tap("nav_HOLONET")
        tap("contacts_Chats")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("chat_new_person.canon.obi-wan"))
        tap("chat_new_person.canon.obi-wan")
        compose.onNodeWithTag("chat_input").performTextInput("Guten Tag, Obi-Wan.")
        Espresso.closeSoftKeyboard()
        tap("chat_send")
        compose.waitUntil(45_000) { vm.world.value?.chats?.any { it.id == Chats.direct(CanonicalNpcCatalog.OBI_WAN) && it.pending.isNotEmpty() } == true }
        compose.onNodeWithTag("chat_waiting").assertIsDisplayed()
        capture("03-holonet-dienstkontakt")
    }

    private fun tap(tag: String, scroll: Boolean = false) {
        val enabled = hasTestTag(tag) and isEnabled()
        try {
            compose.waitUntil(60_000) { compose.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Aktive Schaltfläche fehlt: $tag\n${compose.onRoot().printToString(5)}", error)
        }
        val button = compose.onNode(enabled)
        if (scroll) button.performScrollTo()
        button.assertIsDisplayed().performClick()
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val shot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        val folder = File(instrumentation.targetContext.cacheDir, "qa-v050").apply { mkdirs() }
        try {
            File(folder, "$name.png").outputStream().use { check(shot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            shot.recycle()
        }
    }
}

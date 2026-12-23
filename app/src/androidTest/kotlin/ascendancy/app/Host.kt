package ascendancy.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource

/** A running Android system. Time passes by itself, and somebody with a finger waits a moment between two taps. */
internal object Host {
    const val PATIENCE = 150_000L
    fun fresh(): ExternalResource = object : ExternalResource() {
        override fun before() { val context = InstrumentationRegistry.getInstrumentation().targetContext; context.deleteDatabase("campaign.db")
            runBlocking { ascendancy.data.CampaignRepository(context).apply { writePreference("intro", "done"); close() } } }
    }
    fun idle() = Unit
    fun <A : ComponentActivity> back(compose: AndroidComposeTestRule<*, A>) { compose.waitForIdle(); androidx.test.espresso.Espresso.pressBackUnconditionally(); compose.waitForIdle() }
    fun typed(compose: AndroidComposeTestRule<*, *>) { compose.waitForIdle(); androidx.test.espresso.Espresso.closeSoftKeyboard(); compose.waitForIdle() }
    fun breath(compose: AndroidComposeTestRule<*, *>) { compose.waitForIdle(); Thread.sleep(350) }
    fun <A : ComponentActivity> shot(compose: AndroidComposeTestRule<*, A>, name: String) { compose.waitForIdle(); captureQaScreenshot(InstrumentationRegistry.getInstrumentation(), "v110-$name") }
}

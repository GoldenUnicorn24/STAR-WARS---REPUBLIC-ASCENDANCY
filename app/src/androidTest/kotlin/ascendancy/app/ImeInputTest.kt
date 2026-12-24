package ascendancy.app

import android.net.Uri
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Types with a real keyboard, [TestKeyboard], that Android binds to the focused field. The composing word is still open when the focus moves.
 *
 * Up to 0.3.5 the test asked the view for connections of its own while the system kept another one for its keyboard.
 * Android ends the composition of a field whenever it changes that second connection, which now and then doubled a letter in the test.
 */
@RunWith(AndroidJUnit4::class)
class ImeInputTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val keyboard = "${instrumentation.context.packageName}/ascendancy.app.TestKeyboard"
    private var usual = ""

    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            instrumentation.targetContext.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking { ascendancy.data.CampaignRepository(instrumentation.targetContext).apply { writePreference("intro", "done"); close() } }
            usual = shell("settings get secure default_input_method").trim()
            shell("ime enable $keyboard"); shell("ime set $keyboard")
        }

        override fun after() {
            if ('/' in usual) shell("ime set $usual")
            shell("ime disable $keyboard")
        }
    }

    private fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    @Test fun ownStory() { open("own_story"); typeIdentity(withNote = true) }

    @Test fun template() { open("templates", "v1.PADAWAN"); typeIdentity() }

    /** Slow, quick and as fast as the phone can: no letter is lost, doubled or swapped, whatever was in the field before. */
    @Test fun noLetterIsLostAtAnySpeed() {
        open("own_story")
        for (pause in listOf(120, 30, 0)) repeat(4) { round ->
            enter(NAME, if (round % 2 == 0) "Arian Solveig" else "Mira", pause)
            enter(NOTE, if (round % 2 == 0) "Aus Corellia · 22 VSY" else "Notiz", pause)
        }
    }

    private fun open(vararg path: String) {
        compose.waitUntil(45_000) {
            compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        tag("new_campaign").performScrollTo().performClick()
        path.forEach { tag(it).performScrollTo().performClick() }
    }

    private fun typeIdentity(withNote: Boolean = false) {
        enter(NAME, "Ari")
        tag("gender_female").performScrollTo().performClick()
        tag("gender_female").assertIsSelected()
        if (withNote) {
            enter(NOTE, "Léon-K’ai · Coruscant")
            assertEquals("Léon-K’ai · Coruscant", value(NOTE))
        } else {
            // Move IME focus to the Age field and back to Name so focus switching is exercised on templates too
            tag("identity_more").performScrollTo().performClick(); compose.waitForIdle()
            enter(AGE, "20")
            assertEquals("20", value(AGE))
        }
        assertEquals("Ari", value(NAME))
        enter(NAME, "Ari Sol")
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        assertEquals("Ari Sol", value(NAME))
        tag("gender_female").performScrollTo().assertIsSelected()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertEquals("Ari Sol", value(NAME))
        tag("gender_female").performScrollTo().assertIsSelected()
        if (withNote) assertEquals("Léon-K’ai · Coruscant", value(NOTE))
    }

    /** Replaces the content like a keyboard: select all, grow a composing word, then leave without committing. */
    private fun enter(label: String, text: String, pause: Int = 60) {
        val opened = keyboard().first
        field(label).performClick()
        field(label).assertIsFocused()
        // Android hands the keyboard the new field shortly after the focus moved.
        val before = value(label)
        var seen = keyboard()
        val end = System.currentTimeMillis() + 20_000
        while (seen.first == opened || seen.second != before) {
            assertTrue("The keyboard should open '$label' with '$before' but has $seen after $opened", System.currentTimeMillis() < end)
            Thread.sleep(100); seen = keyboard()
        }
        val written = keyboard("--es word ${Uri.encode(text)} --ei pause $pause")
        compose.waitForIdle()
        assertEquals("app", text, value(label))
        assertEquals("keyboard", text, written.second)
    }

    /** How many fields the keyboard has opened and what it sees, null without a connection. Waits until a word is written. */
    private fun keyboard(order: String = ""): Pair<Int, String?> {
        val answer = shell("am broadcast --receiver-foreground -a ascendancy.test.KEYBOARD -p ${instrumentation.context.packageName} $order".trim())
        val data = Regex("data=\"([^\"]*)\"").find(answer)?.groupValues?.get(1) ?: return -1 to null
        val (starts, text) = data.split('|', limit = 2)
        return starts.toInt() to text.takeIf { it.startsWith('+') }?.let { Uri.decode(it.drop(1)) }
    }

    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and hasText(label)
        compose.waitUntil(30_000) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }

    private fun value(label: String) =
        field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(30_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(value)
    }

    private companion object {
        const val NAME = "Name"
        const val NOTE = "Persönliche Notiz · lokal"
        const val AGE = "Alter beim Dienstantritt"
    }
}

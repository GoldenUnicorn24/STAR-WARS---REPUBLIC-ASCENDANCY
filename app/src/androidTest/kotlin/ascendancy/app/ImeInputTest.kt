package ascendancy.app

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Types through Android's InputConnection, with composing text still open when the focus moves.
 * The test itself is the keyboard. The system's keyboard is switched off meanwhile, because it would edit
 * the same field through a second connection whenever the cursor moves.
 */
@RunWith(AndroidJUnit4::class)
class ImeInputTest {
    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking { ascendancy.data.CampaignRepository(InstrumentationRegistry.getInstrumentation().targetContext).apply { writePreference("intro", "done"); close() } }
            keyboards = shell("ime list -s").lines().map(String::trim).filter(String::isNotEmpty)
            keyboards.forEach { shell("ime disable $it") }
        }

        override fun after() = keyboards.forEach { shell("ime enable $it") }
    }
    private var keyboards = emptyList<String>()

    private fun shell(command: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    @Test fun ownStory() = typeIdentity("own_story")

    @Test fun template() = typeIdentity("templates", "v1.PADAWAN")

    /** A real keyboard keeps the connection it was given for a field. The tests above ask for a new one per letter, which is harder than reality. */
    @Test fun oneConnectionPerField() { steady = true; typeIdentity("own_story") }

    private var steady = false

    /** Measures whether a wrong letter comes from the app or from a second keyboard that edits the same field. */
    @Test fun lettersStayInOrderWithoutASecondKeyboard() {
        steady = true
        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tag("new_campaign").performScrollTo().performClick(); tag("own_story").performScrollTo().performClick()
        fun wrong(rounds: Int) = (1..rounds).count { round -> runCatching { enter(if (round % 2 == 0) NAME else PRONOUNS, "weiblich") }.exceptionOrNull()?.let { android.util.Log.i("RepublicOS", "IME_WRONG ${it.message}") } != null }
        val served = shell("dumpsys input_method").lines().map(String::trim).filter { line -> listOf("mCurMethodId", "mSelectedMethodId", "mCurId", "mServedInputConnection", "mBoundToMethod").any { it in line } }.distinct()
        android.util.Log.i("RepublicOS", "IME_STATE enabled=${shell("ime list -s").lines().filter(String::isNotBlank)} default=${shell("settings get secure default_input_method").trim()} $served")
        val shared = wrong(30)
        compose.runOnUiThread { compose.activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM) }
        Thread.sleep(1500); compose.waitForIdle()
        val alone = wrong(30)
        android.util.Log.i("RepublicOS", "IME_RESULT shared=$shared alone=$alone of 30")
        assertEquals(0, alone)
    }

    private fun typeIdentity(vararg path: String) {
        compose.waitUntil(45_000) {
            compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        tag("new_campaign").performScrollTo().performClick()
        path.forEach { tag(it).performScrollTo().performClick() }

        enter(NAME, "Ari")
        enter(PRONOUNS, "sie/ihr")
        enter(GENDER, "weiblich")
        assertEquals("Ari", value(NAME))
        assertEquals("sie/ihr", value(PRONOUNS))
        enter(NAME, "Ari Sol")
        enter(PRONOUNS, "sie")
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        assertEquals("Ari Sol", value(NAME))
        assertEquals("sie", value(PRONOUNS))
        assertEquals("weiblich", value(GENDER))
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertEquals("Ari Sol", value(NAME))
        assertEquals("weiblich", value(GENDER))
    }

    /** Replaces the content like a keyboard: select all, grow a composing region, then leave without committing. */
    private fun enter(label: String, text: String) {
        val before = value(label)
        field(label).performClick()
        field(label).assertIsFocused()
        var connection: InputConnection? = null
        type(before) {
            connection = it
            // The system keyboard marks the word under the cursor as composing. Replacing must not stop at that word.
            it.finishComposingText()
            it.setSelection(0, before.length)
            it.commitText("", 1)
        }
        if (steady) for (end in 1..text.length) {
            compose.waitForIdle()
            InstrumentationRegistry.getInstrumentation().runOnMainSync { connection!!.setComposingText(text.take(end), 1) }
        } else for (end in 1..text.length) type(text.take(end - 1)) { it.setComposingText(text.take(end), 1) }
        compose.waitForIdle()
        assertEquals(text, value(label))
    }

    /**
     * Android hands the keyboard a new connection shortly after the focus moved. Until then the old field
     * still answers, so wait for the connection that holds the expected content.
     */
    private fun type(content: String, action: (InputConnection) -> Unit) {
        var held = "no connection"
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            var done = false
            compose.waitForIdle()
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                val view = compose.activity.window.decorView.findFocus()
                val ic = view?.onCreateInputConnection(EditorInfo())
                held = if (ic == null) "no connection at $view" else
                    ic.getTextBeforeCursor(200, 0).toString() + (ic.getSelectedText(0) ?: "") + ic.getTextAfterCursor(200, 0)
                if (ic != null && held == content) { action(ic); done = true }
            }
            if (done) return
            Thread.sleep(50)
        }
        throw AssertionError("The keyboard should see '$content' but sees '$held'")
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
        const val PRONOUNS = "Pronomen (optional)"
        const val GENDER = "Geschlecht (optional)"
    }
}

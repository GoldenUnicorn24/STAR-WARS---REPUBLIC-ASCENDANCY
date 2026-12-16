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

/** Types through Android's InputConnection, with composing text still open when the focus moves. */
@RunWith(AndroidJUnit4::class)
class ImeInputTest {
    private val cleanDb = object : org.junit.rules.ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("campaign.db")
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(cleanDb).around(compose)

    @Test fun ownStory() = typeIdentity("own_story")

    @Test fun template() = typeIdentity("templates", "v1.PADAWAN")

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
        field(label).performClick()
        compose.waitForIdle()
        onConnection {
            it.performContextMenuAction(android.R.id.selectAll)
            it.commitText("", 1)
        }
        for (end in 1..text.length) onConnection { it.setComposingText(text.take(end), 1) }
        compose.waitForIdle()
    }

    private fun onConnection(action: (InputConnection) -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val view = checkNotNull(compose.activity.window.decorView.findFocus()) { "No focused view" }
            val ic = checkNotNull(view.onCreateInputConnection(EditorInfo())) { "No input connection" }
            action(ic)
        }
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

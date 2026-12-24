package ascendancy.app

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * P0 regression: V0.3.3 lost the name as soon as a second field of the character form was edited.
 * Updated for V0.4.3 Phase 4: Männlich/Weiblich selector with automatic grammar (no separate Pronomen field).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DraftInputTest {
    private val cleanDb = FreshAppRule()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    @Test
    fun ownStoryKeepsEveryFieldAcrossFocusChanges() {
        openForm(template = false)
        fillInOrder(withNote = true)
    }

    @Test
    fun templateKeepsEveryFieldAcrossFocusChanges() {
        openForm(template = true)
        fillInOrder(withNote = false)
    }

    @Test
    fun editsOfDifferentFieldsWithoutRecompositionDoNotOverwriteEachOther() {
        openForm(template = false)
        val fields = listOf(NAME to "Ari Sol", NOTE to "Kurz notiert")
        val actions = fields.map { (label, text) -> setter(label) to text }
        compose.runOnUiThread { actions.forEach { (set, text) -> set(AnnotatedString(text)) } }
        fields.forEach { (label, text) -> assertField(label, text) }
    }

    @Test
    fun selectReplaceDeleteAndSwitchesOfRulesKeepTheOtherFields() {
        openForm(template = false)
        type(NAME, "Ari Sol")
        click("Weiblich")
        field(NAME).performTextInputSelection(TextRange(4, 7))
        field(NAME).performTextInput("Ren")
        assertField(NAME, "Ari Ren")
        assertEquals("Weiblich", vm.originDraft!!.gender)
        assertEquals("sie/ihr", vm.originDraft!!.pronouns)
        tag("setup_RULES").performClick()
        compose.onNodeWithText("Sandbox").performScrollTo().performClick()
        tag("setup_IDENTITY").performClick()
        compose.waitForIdle()
        assertField(NAME, "Ari Ren")
        assertEquals("Weiblich", vm.originDraft!!.gender)
    }

    @Test
    fun rotationLaterAndSecondDraftKeepSeparateValues() {
        openForm(template = false)
        type(NAME, "Ari Sol")
        click("Weiblich")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertField(NAME, "Ari Sol")
        assertEquals("Weiblich", vm.originDraft!!.gender)
        tag("origins_pause_draft").performClick()
        settle()
        click("Entwurf parken und neu beginnen")
        settle()
        click("Eigene Geschichte")
        type(NAME, "Ina Vale")
        click("Männlich")
        assertField(NAME, "Ina Vale")
        tag("origins_pause_draft").performClick()
        settle()
        click("Entwurf wechseln")
        settle()
        click("Entwurf fortsetzen")
        assertField(NAME, "Ari Sol")
        assertEquals("Weiblich", vm.originDraft!!.gender)
    }

    @Test
    fun cancelledAndConfirmedStoryResetKeepIdentity() {
        openForm(template = false)
        type(NAME, "Ari Sol")
        click("Weiblich")
        tag("origins_begin").performClick()
        tag("origin_choice_0").performScrollTo().performClick()
        compose.onNodeWithTag("origins_back").performClick()
        tag("origins_reset_draft").performScrollTo().performClick()
        click("Abbrechen")
        assertEquals(1, vm.originDraft!!.choices.size)
        tag("origins_reset_draft").performScrollTo().performClick()
        click("Ersetzen")
        assertEquals(0, vm.originDraft!!.choices.size)
        assertField(NAME, "Ari Sol")
        assertEquals("Weiblich", vm.originDraft!!.gender)
        assertEquals("sie/ihr", vm.originDraft!!.pronouns)
    }

    @Test
    fun portraitImportKeepsIdentityAndCampaignReceivesExactValues() {
        openForm(template = true)
        type(NAME, "Ari Sol")
        click("Weiblich")
        val model = vm
        val file = File(compose.activity.cacheDir, "pattern.png")
        Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
            .let { image -> file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        compose.runOnIdle { model.loadPortrait(android.net.Uri.fromFile(file)) }
        settle()
        compose.runOnIdle { model.confirmPortraitCrop(0.5f, 0.5f, 1f) }
        settle()
        file.delete()
        assertField(NAME, "Ari Sol")
        val portrait = model.originDraft!!.portrait
        assertNotNull(portrait)
        compose.onward("origins_begin", "origins_launch_campaign")
        tag("origins_launch_campaign").performClick()
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); model.world.value != null && !model.busy }
        fun check() {
            val world = model.world.value!!
            assertEquals("Ari Sol", world.player.name)
            assertEquals("sie/ihr", world.player.pronouns)
            assertEquals("Weiblich", world.player.gender)
            assertEquals(portrait, world.portrait)
        }
        check()
        compose.runOnIdle { model.save("Identität") {} }
        settle()
        compose.runOnIdle { model.restore(model.slots.first { it.name == "Identität" }) {} }
        settle()
        check()
    }

    @Test
    fun ageStaysEditableAndReachesTheCampaign() {
        for (template in listOf(true, false)) {
            if (template) openForm(template = true) else {
                tag("origins_pause_draft").performClick(); settle()
                click("Entwurf parken und neu beginnen"); settle()
                click("Eigene Geschichte")
            }
            type(NAME, "Ari Sol")
            click("Weiblich")
            // Age and look have a proposal and lie behind one word since 1.3.0.
            tag("identity_more").performScrollTo(); if (compose.onAllNodesWithTag("age_input").fetchSemanticsNodes().isEmpty()) tag("identity_more").performClick(); compose.waitForIdle()
            field(AGE).performTextInput("4")
            assertField(AGE, "4")
            tag("age_input_problem").performScrollTo()
            tag("origins_begin").assertIsNotEnabled()
            field(AGE).performTextInput("7")
            assertField(AGE, "47")
            compose.onAllNodesWithTag("age_input_problem").assertCountEquals(0)
            field(AGE).performTextClearance()
            assertField(AGE, "")
            assertEquals(null, vm.originDraft!!.age)
            tag("origins_begin").assertIsEnabled()
            field(AGE).performTextInput("46")
            tag("age_input_more").performScrollTo().performClick()
            assertField(AGE, "47")
            field(AGE).performTextReplacement("-5x2")
            assertField(AGE, "52")
            tag("setup_RULES").performClick()
            compose.onNodeWithText("Sandbox").performScrollTo().performClick()
            tag("setup_CIRCLE").performClick()
            tag("role_INDEPENDENT").performScrollTo().performClick()
            compose.waitForIdle()
            tag("setup_IDENTITY").performClick()
            assertField(AGE, "52")
            assertField(NAME, "Ari Sol")
            compose.activityRule.scenario.recreate()
            compose.waitForIdle()
            assertField(AGE, "52")
            tag("setup_CIRCLE").performClick()
            tag("role_INDEPENDENT").performScrollTo().performClick()
            compose.waitForIdle()
            tag("role_NONE").performScrollTo().performClick()
            compose.waitForIdle()
        }
        tag("origins_pause_draft").performClick(); settle()
        click("Entwurf wechseln"); settle()
        click("Entwurf fortsetzen")
        compose.onward("origins_begin", "origins_launch_campaign")
        val model = vm
        tag("origins_launch_campaign").performClick()
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); model.world.value != null && !model.busy }
        val world = model.world.value!!
        assertEquals(52, ascendancy.model.GalacticCalendar.age(world.player, world.hour))
        compose.runOnIdle { model.save("Alter") {} }
        settle()
        compose.runOnIdle { model.restore(model.slots.first { it.name == "Alter" }) {} }
        settle()
        assertEquals(52, model.world.value!!.player.age)
    }

    private fun fillInOrder(withNote: Boolean) {
        "Ari".forEach { field(NAME).performTextInput(it.toString()) }
        click("Weiblich")
        assertField(NAME, "Ari")
        assertEquals("Weiblich", vm.originDraft!!.gender)
        assertEquals("sie/ihr", vm.originDraft!!.pronouns)
        if (withNote) type(NOTE, "Kommt aus dem Außenring")
        type(NAME, " Sol")
        assertField(NAME, "Ari Sol")
        assertEquals("Weiblich", vm.originDraft!!.gender)
        if (withNote) assertField(NOTE, "Kommt aus dem Außenring")
    }

    private fun openForm(template: Boolean) {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        tag("new_campaign").performScrollTo().performClick()
        if (template) {
            tag("templates").performScrollTo().performClick()
            tag("v1.COMMANDER").performScrollTo().performClick()
        } else tag("own_story").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun settle() {
        val model = vm
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy }
        compose.waitForIdle()
    }

    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and hasText(label)
        compose.waitUntil(15_000) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }

    private fun type(label: String, text: String) {
        field(label).performClick()
        field(label).performTextInputSelection(TextRange(value(label).length))
        field(label).performTextInput(text)
        compose.waitForIdle()
    }

    private fun value(label: String) =
        field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun assertField(label: String, expected: String) = assertEquals(label, expected, value(label))

    private fun setter(label: String): (AnnotatedString) -> Boolean =
        checkNotNull(field(label).fetchSemanticsNode().config[SemanticsActions.SetText].action)

    private fun click(text: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        val node = compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(value)
    }

    private companion object {
        const val NAME = "Name"
        const val AGE = "Alter beim Dienstantritt"
        const val NOTE = "Persönliche Notiz · lokal"
    }
}

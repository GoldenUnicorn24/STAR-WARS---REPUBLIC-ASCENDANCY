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
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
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
 * Everything here goes through the rendered form, never through the ViewModel setters.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DraftInputTest {
    private val cleanDb = object : ExternalResource() {
        override fun before() {
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase("campaign.db")
        }
    }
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
        val fields = listOf(NAME to "Ari Sol", PRONOUNS to "sie/ihr", GENDER to "weiblich", NOTE to "Kurz notiert")
        val actions = fields.map { (label, text) -> setter(label) to text }
        compose.runOnUiThread { actions.forEach { (set, text) -> set(AnnotatedString(text)) } }
        fields.forEach { (label, text) -> assertField(label, text) }
    }

    @Test
    fun selectReplaceDeleteAndSwitchesOfRulesKeepTheOtherFields() {
        openForm(template = false)
        type(NAME, "Ari Sol")
        type(PRONOUNS, "sie/ihr")
        field(NAME).performTextInputSelection(TextRange(4, 7))
        field(NAME).performTextInput("Ren")
        assertField(NAME, "Ari Ren")
        assertField(PRONOUNS, "sie/ihr")
        field(PRONOUNS).performTextClearance()
        type(GENDER, "offen")
        compose.onNodeWithText("Sandbox").performScrollTo().performClick()
        compose.waitForIdle()
        assertField(NAME, "Ari Ren")
        assertField(PRONOUNS, "")
        assertField(GENDER, "offen")
    }

    @Test
    fun rotationLaterAndSecondDraftKeepSeparateValues() {
        openForm(template = false)
        type(NAME, "Ari Sol")
        type(PRONOUNS, "sie/ihr")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        type(GENDER, "weiblich")
        assertField(NAME, "Ari Sol")
        assertField(PRONOUNS, "sie/ihr")
        tag("origins_pause_draft").performClick()
        settle()
        click("Entwurf parken und neu beginnen")
        settle()
        click("Eigene Geschichte")
        type(NAME, "Ina Vale")
        type(PRONOUNS, "er/ihm")
        assertField(NAME, "Ina Vale")
        tag("origins_pause_draft").performClick()
        settle()
        click("Entwurf wechseln")
        settle()
        click("Entwurf fortsetzen")
        assertField(NAME, "Ari Sol")
        assertField(PRONOUNS, "sie/ihr")
        assertField(GENDER, "weiblich")
    }

    @Test
    fun cancelledAndConfirmedStoryResetKeepIdentity() {
        openForm(template = false)
        type(NAME, "Ari Sol")
        type(PRONOUNS, "sie/ihr")
        tag("origins_begin").performClick()
        tag("origin_choice_0").performScrollTo().performClick()
        compose.onNodeWithTag("origins_back").performClick()
        tag("origins_reset_draft").performScrollTo().performClick()
        click("Abbrechen")
        assertEquals(1, vm.originDraft!!.choices.size)
        type(GENDER, "weiblich")
        tag("origins_reset_draft").performScrollTo().performClick()
        click("Ersetzen")
        assertEquals(0, vm.originDraft!!.choices.size)
        assertField(NAME, "Ari Sol")
        assertField(PRONOUNS, "sie/ihr")
        assertField(GENDER, "weiblich")
    }

    @Test
    fun portraitImportKeepsIdentityAndCampaignReceivesExactValues() {
        openForm(template = true)
        type(NAME, "Ari Sol")
        type(PRONOUNS, "sie/ihr")
        val model = vm
        val file = File(compose.activity.cacheDir, "pattern.png")
        Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
            .let { image -> file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        compose.runOnIdle { model.loadPortrait(android.net.Uri.fromFile(file)) }
        settle()
        compose.runOnIdle { model.confirmPortraitCrop(0.5f, 0.5f, 1f) }
        settle()
        file.delete()
        type(GENDER, "weiblich")
        assertField(NAME, "Ari Sol")
        val portrait = model.originDraft!!.portrait
        assertNotNull(portrait)
        tag("origins_begin").performClick()
        tag("origins_launch_campaign").performClick()
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); model.world.value != null && !model.busy }
        fun check() {
            val world = model.world.value!!
            assertEquals("Ari Sol", world.player.name)
            assertEquals("sie/ihr", world.player.pronouns)
            assertEquals("weiblich", world.player.gender)
            assertEquals(portrait, world.portrait)
        }
        check()
        compose.runOnIdle { model.save("Identität") {} }
        settle()
        compose.runOnIdle { model.restore(model.slots.first { it.name == "Identität" }) {} }
        settle()
        check()
    }

    private fun fillInOrder(withNote: Boolean) {
        "Ari".forEach { field(NAME).performTextInput(it.toString()) }
        type(PRONOUNS, "sie/ihr")
        assertField(NAME, "Ari")
        type(GENDER, "weiblich")
        assertField(NAME, "Ari")
        assertField(PRONOUNS, "sie/ihr")
        if (withNote) type(NOTE, "Kommt aus dem Außenring")
        type(NAME, " Sol")
        assertField(NAME, "Ari Sol")
        assertField(PRONOUNS, "sie/ihr")
        assertField(GENDER, "weiblich")
        if (withNote) assertField(NOTE, "Kommt aus dem Außenring")
    }

    private fun openForm(template: Boolean) {
        try {
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: ComposeTimeoutException) {
            val model = ViewModelProvider(compose.activity)[CampaignViewModel::class.java]
            val stacks = Thread.getAllStackTraces().filterKeys { it.name.contains("Dispatcher") || it.name.contains("ain") }
                .map { (t, s) -> t.name + " " + t.state + "\n" + s.take(14).joinToString("\n") }.joinToString("\n\n")
            throw AssertionError("busy=${model.busy} notice=${model.notice} slots=${model.slots.size} state=${compose.activity.lifecycle.currentState}\n$stacks\n" +
                compose.onAllNodes(isRoot()).onFirst().printToString(4), error)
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
        try {
            compose.waitUntil(15_000) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: ComposeTimeoutException) {
            val model = ViewModelProvider(compose.activity)[CampaignViewModel::class.java]
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            throw AssertionError("DIAG busy=${model.busy} draft=${model.originDraft?.name} other=${model.otherDraft?.name} db=${ctx.getDatabasePath("campaign.db")} " +
                compose.onAllNodes(isRoot()).onLast().printToString(4).replace("\n", " | ").take(1500), error)
        }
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
        const val PRONOUNS = "Pronomen (optional)"
        const val GENDER = "Geschlecht (optional)"
        const val NOTE = "Persönliche Notiz · lokal"
    }
}

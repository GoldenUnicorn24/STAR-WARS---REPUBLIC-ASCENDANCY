package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import ascendancy.model.*
import org.junit.Assert.*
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

/** The staff page from the outside: only what a finger can reach. A deputy leads a patrol, reports on the way and is talked to afterwards. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class StaffUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    private val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    private val world get() = checkNotNull(vm.world.value)
    private val task get() = world.staffTasks.last()

    @Test fun aDeputyCarriesOutATaskFromTheOrderToTheTalk() {
        begin("recommended_JEDI_GENERAL", "COMMANDER", "Mira", "Voss")
        shot("05-heute-zuteilung")
        tap("first_day_skip"); settle { world.servicePlan.firstDay?.step == FirstDayStep.CLOSED }
        shot("06-heute")
        tab("nav_PROFILE"); shot("07-person")
        tab("nav_MANAGE"); shot("08-kommando")
        // All six registers are on the page, none of them is cut off or hidden.
        val width = compose.activity.window.decorView.width
        for (name in listOf("Lage", "Stab", "Einsätze", "Flotten", "Truppen", "Produktion")) {
            val box = compose.onNode(hasText(name) and isSelectable()).fetchSemanticsNode().boundsInRoot
            assertTrue("$name $box", box.left >= 0 && box.right <= width && box.width > 0)
        }
        // At the usual type size they share one line, on the narrow phone as well.
        assertEquals(1, listOf("Lage", "Stab", "Einsätze", "Flotten", "Truppen", "Produktion").map { compose.onNode(hasText(it) and isSelectable()).fetchSemanticsNode().boundsInRoot.top }.distinct().size)
        tap(hasText("Stab") and isSelectable()); shot("09-stab")
        listed("staff_new"); tap("staff_new"); tag("staff_planner"); shot("10-auftrag")
        tag("staff_outlook").performScrollTo(); shot("11-auftrag-einschaetzung")
        tap("staff_confirm"); settle { world.staffTasks.isNotEmpty() }
        assertEquals(Encounters.companion, task.leaderId); assertEquals(StaffPhase.EN_ROUTE, task.phase)
        listed("staff_task"); shot("12-stab-unterwegs"); tap("staff_task"); shot("13-auftragsakte")
        repeat(12) { if (task.running) { if (task.question != null) tap("staff_answer_${task.question!!.answers.first().name}") else tap("staff_skip"); val hour = world.hour; settle { true }; assertTrue(world.hour >= hour) } }
        assertEquals(StaffPhase.DEBRIEF, task.phase)
        tag("staff_report").performScrollTo(); shot("14-bericht")
        compose.onNodeWithTag("staff_comment").performScrollTo().assert(hasText(task.report!!.comment, substring = true))
        tap("staff_debrief_PRAISE"); settle { task.phase == StaffPhase.CLOSED }
        assertEquals(StaffFollowUp.PRAISE, task.followUp)
        compose.onAllNodesWithTag("staff_debrief_PRAISE").assertCountEquals(0)
    }

    @Test fun theStartFileShowsTheEssentialsAndTheSamePictureAsTheGame() {
        open("recommended_JEDI_GENERAL")
        shot("01-rollen")
        person("PADAWAN", "Lina", "Vale"); shot("02-person")
        tap("setup_DOSSIER"); tag("dossier_summary").performScrollTo(); shot("03-startakte")
        tag("dossier_assignment").performScrollTo(); shot("04-startakte-begleitung")
        // The long list is folded. Office, place, command, first task and accounts are not.
        for (label in listOf("Dein Amt", "Beginn", "Du führst", "Erster Auftrag", "Dienstkonto")) compose.onNodeWithText(label).assertExists()
        compose.onAllNodesWithText("Heimatwelt").assertCountEquals(0)
        tap("dossier_details"); compose.onNodeWithText("Heimatwelt").assertExists()
        compose.onAllNodesWithTag("monogram.${Encounters.companion.value}").assertCountEquals(0)
    }

    /** Twice the usual type: the command page still shows every register as a whole word. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f)
    fun largeTypeKeepsEveryRegisterReadable() {
        begin("recommended_JEDI_GENERAL", "COMMANDER", "Mira", "Voss")
        tab("nav_MANAGE"); shot("20-kommando-200")
        val width = compose.activity.window.decorView.width
        for (name in listOf("Lage", "Stab", "Einsätze", "Flotten", "Truppen", "Produktion")) {
            val box = compose.onNode(hasText(name) and isSelectable()).fetchSemanticsNode().boundsInRoot
            assertTrue("$name $box", box.left >= 0 && box.right <= width + 1)
        }
        tap(hasText("Stab") and isSelectable()); shot("21-stab-200")
        listed("staff_new"); tap("staff_new"); tag("staff_confirm").performScrollTo(); shot("22-auftrag-200")
    }

    // ---- the way there ---------------------------------------------------------------------------------------------

    private fun open(story: String) {
        compose.waitUntil(30_000) { idle(); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val model = vm
        compose.waitUntil(60_000) { idle(); model.art.count() >= 88 }
        tap("new_campaign"); tap(story)
        field("Name").performTextInput("Ari Sol")
        tap("setup_CIRCLE")
    }
    private fun person(role: String, first: String, last: String) {
        tap("role_$role"); field("Vorname").performTextInput(first); field("Nachname").performTextInput(last)
        compose.onNodeWithText("Weiblich").performScrollTo().performClick(); compose.waitForIdle()
    }
    private fun begin(story: String, role: String, first: String, last: String) {
        open(story); person(role, first, last)
        tap("setup_DOSSIER"); compose.breath(); tap("origins_launch_campaign"); settle { vm.world.value != null }
    }

    private fun idle() = ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    private fun settle(done: () -> Boolean) { compose.waitUntil(60_000) { idle(); !vm.busy && done() }; compose.waitForIdle() }
    private fun tag(value: String): SemanticsNodeInteraction { compose.waitUntil(20_000) { idle(); compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }; return compose.onNodeWithTag(value) }
    private fun tap(value: String) { val list = compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty(); if (list && compose.onAllNodesWithTag(value).fetchSemanticsNodes().isEmpty()) listed(value)
        val node = tag(value); runCatching { node.performScrollTo() }; compose.breath(); node.performClick(); compose.waitForIdle() }
    private fun tap(match: SemanticsMatcher) { compose.onNode(match).performClick(); compose.waitForIdle() }
    private fun tab(value: String) { tag(value).performClick(); compose.waitForIdle() }
    private fun listed(value: String) { compose.waitForIdle(); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag(value)); compose.waitForIdle() }
    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        compose.waitUntil(15_000) { idle(); compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }
    /** Pictures of the test host, not of a device. They are only written on request and called what they are. */
    private fun shot(name: String) {
        if (System.getProperty("captureQa") != "true") return
        repeat(6) { Thread.sleep(60); idle(); compose.waitForIdle() }
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        val folder = File(System.getProperty("captureQaDir") ?: "build/ui-080").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

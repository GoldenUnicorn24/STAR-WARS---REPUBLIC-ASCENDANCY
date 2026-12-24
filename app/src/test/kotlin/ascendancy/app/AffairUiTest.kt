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

/** The matters from the outside: they appear by themselves, are opened on Today, decided, carried out and closed. Only a finger, and the time that passes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class AffairUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    private val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    private val world get() = checkNotNull(vm.world.value)
    private fun affair(kind: AffairKind) = world.affairs.last { it.kind == kind }

    /** Lets the time run until somebody comes with this matter. */
    private fun await(kind: AffairKind, days: Int) {
        val end = world.hour + days * 24L
        while (world.hour < end && world.affairs.none { it.kind == kind && it.step == AffairStep.ASKED }) { val to = world.hour + 12; compose.runOnIdle { vm.skipTo(to) }; settle { true } }
        assertTrue("${kind.label} kam nicht: ${world.affairs}", world.affairs.any { it.kind == kind && it.step == AffairStep.ASKED })
    }
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }

    @Test fun aGapIsReportedDelegatedCarriedOutAndClosed() {
        begin("recommended_JEDI_GENERAL", "COMMANDER", "Mira", "Voss")
        tap("first_day_skip"); settle { world.servicePlan.firstDay?.step == FirstDayStep.CLOSED }
        await(AffairKind.GAP, 40); tab("nav_TODAY"); listed("affair_card"); shot("01-heute-anliegen")
        tap("affair_open"); tag("affair_file"); shot("02-anliegen-entscheiden")
        // Every way is named with what it means, and a closed one says why.
        for (option in ascendancy.simulation.AffairDesk.options(world, affair(AffairKind.GAP))) { tag("affair_${option.choice.name}").performScrollTo(); compose.onAllNodesWithText(option.choice.text).assertCountEquals(1); option.reason?.let { compose.onAllNodesWithText(it, substring = true).onFirst().assertExists() } }
        shot("03-anliegen-wege")
        tap("affair_DELEGATE"); settle { affair(AffairKind.GAP).step == AffairStep.RUNNING }
        val link = affair(AffairKind.GAP).linkId; assertEquals(link, world.staffTasks.last().id); shot("04-anliegen-laeuft")
        tap("staff_task"); tag("staff_skip"); shot("05-auftragsakte")
        fun task() = world.staffTasks.first { it.id == link }
        repeat(14) { if (task().running) { if (task().question != null) tap("staff_answer_${task().question!!.answers.first().name}") else tap("staff_skip"); settle { true } } }
        assertEquals(StaffPhase.DEBRIEF, task().phase)
        tap("staff_debrief_PRAISE"); settle { task().phase == StaffPhase.CLOSED }
        val hour = world.hour; compose.runOnIdle { vm.skipTo(hour + 2) }; settle { !affair(AffairKind.GAP).open }
        back(); compose.onNodeWithTag("affair_result").performScrollTo().assertExists(); shot("06-anliegen-ergebnis")
        back(); tab("nav_TODAY"); listed("open_overview"); tap("open_overview"); tag("affair_list").performScrollTo(); tap("affairs_closed"); compose.onAllNodesWithTag("affair_row").onFirst().assertExists(); shot("07-heute-erledigt")
        // The person wrote it down as well, and the message leads to the same file.
        assertTrue(world.chats.first { it.id == Chats.direct(affair(AffairKind.GAP).personId) }.messages.any { it.causeId == affair(AffairKind.GAP).id })
    }

    @Test fun aCivilianDecidesOnHelpAndHearsWhatCameOfIt() {
        open("templates"); tap("setup_DOSSIER"); compose.breath(); tap("origins_launch_campaign"); settle { vm.world.value != null }
        if (world.servicePlan.firstDay != null) { tap("first_day_skip"); settle { world.servicePlan.firstDay?.step == FirstDayStep.CLOSED } }
        await(AffairKind.AID, 60); tab("nav_TODAY"); tap("affair_open"); tag("affair_file"); shot("11-hilfe-entscheiden")
        tap("affair_ORGANISE"); settle { affair(AffairKind.AID).step == AffairStep.RUNNING }
        repeat(8) { if (affair(AffairKind.AID).step == AffairStep.RUNNING) { tap("affair_skip"); settle { true } } }
        assertNotEquals(AffairStep.RUNNING, affair(AffairKind.AID).step)
        compose.onNodeWithTag("affair_result").performScrollTo().assert(hasText(affair(AffairKind.AID).result, substring = true)); shot("12-hilfe-ergebnis")
    }

    // ---- the way there ---------------------------------------------------------------------------------------------

    private fun open(story: String) {
        compose.waitUntil(30_000) { idle(); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val model = vm
        compose.waitUntil(60_000) { idle(); model.art.count() >= 88 }
        tap("new_campaign"); tap(story); if (story == "templates") { compose.breath(); tap("v1.CITIZEN") }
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

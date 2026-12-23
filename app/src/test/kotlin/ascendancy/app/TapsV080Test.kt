package ascendancy.app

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
import java.util.concurrent.TimeUnit

/** Ten central tasks, counted from the main navigation to the control that carries the task out. Three taps are the measure. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TapsV080Test {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    private val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    private val world get() = checkNotNull(vm.world.value)
    private fun seen(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    /** Brings the control into view as a finger would and says whether that was necessary. */
    private fun reach(m: SemanticsMatcher, what: String): Boolean {
        compose.waitForIdle()
        // The bars at the top and the bottom always stand still. Only what lies in the page can be out of sight.
        fun visible(): Boolean { val node = compose.onAllNodes(m).fetchSemanticsNodes().firstOrNull() ?: return false; val b = node.boundsInRoot
            return b.height >= node.size.height - 1 && b.height > 0 && b.bottom <= compose.activity.window.decorView.height }
        if (visible()) return false
        if (!seen(m) && seen(hasTestTag("campaign_list"))) compose.onNodeWithTag("campaign_list").performScrollToNode(m)
        compose.waitUntil(20_000) { idle(); seen(m) }
        if (visible()) return false
        runCatching { compose.onAllNodes(m).onFirst().performScrollTo() }; compose.waitForIdle()
        assertTrue("$what fehlt", seen(m)); return true
    }
    private val manage = hasTestTag("nav_MANAGE")
    private fun task(name: String, vararg steps: SemanticsMatcher): Pair<Int, Boolean> {
        var scrolled = false
        // Every count begins on the first register, as after the start of the app.
        if (steps[0] == manage) { compose.onNode(manage).performClick(); compose.waitForIdle(); compose.onNode(hasText("Lage") and isSelectable()).performClick(); compose.onNodeWithTag("nav_TODAY").performClick(); compose.waitForIdle() }
        steps.forEachIndexed { index, m -> if (reach(m, "$name, Schritt ${index + 1}")) scrolled = true
            if (index < steps.lastIndex) { compose.breath(); compose.onAllNodes(m).onFirst().performClick(); settle { true } } }
        // The last one is the control itself: it is counted, not pressed.
        println("TIPPWEG | $name | ${steps.size} | ${if (scrolled) "mit Wischen" else "ohne Wischen"}")
        // While one page gives way to the other, neither the bar nor the way out may be there for a moment. A page is left by its arrow, the large map by its own button.
        val today = hasTestTag("nav_TODAY"); val out = hasContentDescription("Zurück") or hasTestTag("exit_full_map")
        compose.waitUntil(20_000) { idle(); if (!seen(today) && seen(out)) runCatching { compose.onAllNodes(out).onFirst().performClick() }; seen(today) }; compose.waitForIdle()
        return steps.size to scrolled
    }

    @Test fun tenCentralTasksAreWithinReach() {
        begin("recommended_JEDI_GENERAL", "COMMANDER", "Mira", "Voss")
        tap("first_day_skip"); settle { world.servicePlan.firstDay?.step == FirstDayStep.CLOSED }
        val yard = "facility.kuat"
        fun nav(page: String) = hasTestTag("nav_$page")
        fun starts(prefix: String) = SemanticsMatcher("Kennung $prefix") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }
        fun register(name: String) = hasText(name) and isSelectable()
        val taps = listOf(
            task("Zeit weiterlaufen lassen", nav("TODAY"), hasTestTag("clock"), hasTestTag("speed_1")),
            task("Dienstplan öffnen", nav("TODAY"), hasText("Dienstplan") and hasClickAction() or (hasText("Öffnen") and hasClickAction())),
            task("Stabsauftrag erteilen", manage, register("Stab"), hasTestTag("staff_new")),
            task("Kurs setzen", manage, starts("fleet_card_"), hasTestTag("course")),
            task("Schiff bestellen", manage, register("Produktion"), hasTestTag("yard_$yard"), hasText("Beauftragen") and hasClickAction() or starts("quick_order_")),
            task("Schiffszustand ansehen", manage, starts("fleet_card_"), starts("fleet_ship_")),
            task("Nachricht schreiben", nav("HOLONET"), hasTestTag("chat_${Chats.direct(Encounters.companion).value}"), hasTestTag("chat_input")),
            task("Laufbahn ansehen", nav("PROFILE"), hasTestTag("profile_career")),
            task("Front beurteilen", nav("GALAXY"), hasTestTag("open_front")),
            task("System suchen", nav("GALAXY"), hasTestTag("open_full_map"), hasTestTag("map_search_toggle")))
        assertTrue("$taps", taps.count { it.first <= 3 } >= 9); assertTrue("$taps", taps.all { it.first <= 4 })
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
    private fun listed(value: String) { compose.waitForIdle(); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag(value)); compose.waitForIdle() }
    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        compose.waitUntil(15_000) { idle(); compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }
}

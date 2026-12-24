package ascendancy.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import ascendancy.model.LifePath
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Twelve things a player wants to do, counted in touches and swipes from the first page of the app. A swipe moves the page by half a screen, as a thumb does.
 * The same file was put into a checkout of 1.0.0 and run there with the ways of that version, so that both columns come from the same counting.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TapsV110Test : UiFlow(LifePath.JEDI_GENERAL) {
    private class Way(val name: String, val before: List<SemanticsMatcher>, val now: List<SemanticsMatcher>)
    private fun t(value: String) = hasTestTag(value)
    private fun starts(prefix: String) = SemanticsMatcher("Kennung $prefix") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }
    private fun word(value: String) = hasText(value) and hasClickAction()
    private fun part(value: String) = hasText(value, substring = true) and hasClickAction()
    private fun register(value: String) = hasText(value) and isSelectable()
    private val old = BuildConfig.VERSION_NAME.startsWith("1.0")

    private fun visible(m: SemanticsMatcher): Boolean { val node = compose.onAllNodes(m).fetchSemanticsNodes().firstOrNull() ?: return false; val b = node.boundsInRoot; val bar = compose.onAllNodesWithTag("nav_TODAY").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top ?: compose.activity.window.decorView.height.toFloat()
        val fixed = node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("nav_") == true; return b.height > 0 && b.height >= minOf(node.size.height - 1f, 96f) && (fixed || b.bottom <= bar + 1 && b.top >= 0) }
    private fun count(way: Way): Pair<Int, Int> {
        var swipes = 0; val steps = if (old) way.before else way.now
        steps.forEachIndexed { i, m ->
            compose.waitForIdle(); runCatching { compose.waitUntil(1_500) { idle(); visible(m) } }; var tries = 0
            while (!visible(m) && tries++ < 14) { compose.onRoot().performTouchInput { val x = width * 0.5f; down(androidx.compose.ui.geometry.Offset(x, height * 0.72f)); repeat(10) { k -> moveTo(androidx.compose.ui.geometry.Offset(x, height * (0.72f - 0.05f * (k + 1))), 30) }; advanceEventTime(300); up() }; repeat(6) { idle() }; compose.waitForIdle(); swipes++ }
            assertTrue("${way.name}: Schritt ${i + 1} nicht erreicht", visible(m)); if (i < steps.lastIndex) { Host.breath(compose); compose.onAllNodes(m).onFirst().performClick(); settle { true } }
        }
        println("MESSWERT | WEG | ${BuildConfig.VERSION_NAME} | ${way.name} | ${steps.size} | $swipes")
        repeat(6) { if (!seen("nav_TODAY")) { compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; idle(); compose.waitForIdle(); Host.breath(compose) } }
        // The next way begins as after the start of the app: Kommando on its first register, the first page at its top.
        fun top() { compose.onAllNodesWithTag("campaign_list").onFirst().performScrollToIndex(0); compose.waitForIdle() }
        tab("nav_MANAGE"); if (compose.onAllNodes(register("Lage")).fetchSemanticsNodes().isNotEmpty()) compose.onAllNodes(register("Lage")).onFirst().performClick(); compose.waitForIdle(); top(); tab("nav_PROFILE"); top()
        tab("nav_TODAY"); compose.onAllNodesWithTag("campaign_list").onFirst().performScrollToIndex(0); compose.waitForIdle(); return steps.size to swipes
    }

    @Test fun twelveWays() {
        enter(); val near = world.let { w -> w.relationshipsByPerson[w.playerId]!!.maxBy { it.trust + it.sympathy }.to.value }; val manage = t("nav_MANAGE"); val profile = t("nav_PROFILE"); val holo = t("nav_HOLONET")
        val ways = listOf(
            Way("Auftrag an den Stab bestätigen", listOf(manage, register("Stab"), t("staff_new"), t("staff_confirm")), listOf(manage, t("command_task"), t("staff_confirm"))),
            Way("Operation planen", listOf(manage, register("Einsätze"), t("plan_operation")), listOf(manage, t("command_operation"))),
            Way("Schiff bestellen", listOf(manage, register("Produktion"), t("fast_hull.pelta") or t("quick_order_hull.pelta")), listOf(manage, t("command_build"), t("quick_order_hull.pelta"))),
            Way("Front beurteilen", listOf(t("nav_GALAXY"), t("open_front")), listOf(manage, t("command_front"))),
            Way("Privatleben öffnen", listOf(profile, t("open_quarters")), listOf(profile, t("open_quarters"))),
            Way("Training planen", listOf(profile, t("profile_skills")), listOf(profile, t("profile_training"))),
            Way("Politik öffnen", listOf(manage, t("manage_council")), listOf(t("nav_MORE"), t("more_council"))),
            Way("Nahestehender Person schreiben", listOf(holo, t("chat_${ascendancy.model.Chats.direct(ascendancy.model.EntityId(near)).value}") or t("chat_new_$near") or t("person_$near"), t("chat_input")), listOf(holo, t("near_$near"), t("chat_input"))),
            Way("Verband verlegen", listOf(manage, starts("fleet_card_"), t("course")), listOf(manage, t("fleet_course"))),
            Way("Zustand eines Schiffs", listOf(manage, starts("fleet_card_"), starts("fleet_ship_")), listOf(manage, starts("fleet_card_"), starts("fleet_ship_"))),
            Way("Nächster Laufbahnschritt", listOf(profile, t("career_next")), listOf(profile, t("career_next"))),
            Way("Akte einer nahestehenden Person", listOf(holo, t("chat_${ascendancy.model.Chats.direct(ascendancy.model.EntityId(near)).value}") or t("chat_new_$near") or t("person_$near"), t("chat_menu"), part("Akte: ")), listOf(holo, t("near_$near"), t("chat_head"))))
        val found = ways.map { count(it) }; println("MESSWERT | WEG | ${BuildConfig.VERSION_NAME} | Summe | ${found.sumOf { it.first }} | ${found.sumOf { it.second }}")
        if (!old) assertTrue("$found", found.all { it.first <= 3 })
    }
}

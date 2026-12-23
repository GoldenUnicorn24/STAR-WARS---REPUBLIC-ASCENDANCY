package ascendancy.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import ascendancy.model.LifePath
import ascendancy.model.together
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What 1.2.0 set out to shorten, counted in touches and swipes from the first page of the app. A swipe moves the page by half a screen, as a thumb does.
 * The same file was put into a checkout of 1.1.0 and run there with the ways of that version, so that both columns come from the same counting.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TapsV120Test : UiFlow(LifePath.JEDI_GENERAL, { w -> val near = w.relationshipsByPerson[w.playerId]!!.map { it.to }.first { w.together(w.playerId, it) }
    w.copy(relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, near)) it.copy(trust = 60, sympathy = 60) else it }) }) {
    private class Way(val name: String, val before: List<SemanticsMatcher>, val now: List<SemanticsMatcher>)
    private fun t(value: String) = hasTestTag(value)
    private fun starts(prefix: String) = SemanticsMatcher("Kennung $prefix") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }
    private fun word(value: String) = hasText(value) and hasClickAction()
    private fun part(value: String) = hasText(value, substring = true) and hasClickAction()
    private fun register(value: String) = hasText(value) and isSelectable()
    private val old = BuildConfig.VERSION_NAME.startsWith("1.1")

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
        tab("nav_MANAGE"); compose.onAllNodes(register("Lage")).onFirst().performClick(); compose.waitForIdle(); top(); tab("nav_PROFILE"); top()
        tab("nav_TODAY"); compose.onAllNodesWithTag("campaign_list").onFirst().performScrollToIndex(0); compose.waitForIdle(); return steps.size to swipes
    }

    @Test fun threeWays() {
        enter(); val offer = SemanticsMatcher("Angebot") { it.config.getOrNull(SemanticsProperties.TestTag)?.let { tag -> tag.startsWith("offer_") && tag != "offer_PRIVAT" && tag.drop(6).all { c -> c.isUpperCase() } } == true }
        val ways = listOf(
            Way("Gemeinsamen Dienst eintragen", listOf(word("Dienstplan"), t("plan_submit")), listOf(offer, t("offer_take"))),
            Way("Freie Zeit mit jemandem vorschlagen", listOf(t("nav_PROFILE"), t("open_quarters"), t("home_invite"), t("invite_send")), listOf(t("offer_PRIVAT"), t("offer_take"))),
            Way("Wissen, was die Zeichen der Karte bedeuten", listOf(t("nav_GALAXY"), t("map_filter_toggle"), t("map_legend")), listOf(t("nav_GALAXY"), t("map_key"))),
        )
        val found = ways.map { count(it) }; println("MESSWERT | WEG | ${BuildConfig.VERSION_NAME} | Summe | ${found.sumOf { it.first }} | ${found.sumOf { it.second }}")
    }
}

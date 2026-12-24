package ascendancy.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The nine tasks of the assignment for 1.3.0, counted in touches and swipes on a screen of 360 × 800. The same file ran in a checkout of 1.2.0 with the same seed.
 * A swipe moves the page by half a screen, as a thumb does it. Typing is not counted. The last control of a way is pressed as well when [Way.act] says so.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
abstract class TapsV130(path: LifePath?, prepare: (WorldState) -> WorldState = { it }) : UiFlow(path, prepare) {
    protected class Way(val name: String, val before: List<SemanticsMatcher>, val now: List<SemanticsMatcher>, val act: Boolean = false)
    protected fun t(value: String) = hasTestTag(value)
    protected fun starts(prefix: String) = SemanticsMatcher("Kennung $prefix") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true }
    protected fun word(value: String) = hasText(value) and hasClickAction()
    protected fun register(value: String) = hasText(value) and isSelectable()
    protected val old = BuildConfig.VERSION_CODE < 30

    private fun visible(m: SemanticsMatcher): Boolean { val node = compose.onAllNodes(m).fetchSemanticsNodes().firstOrNull() ?: return false; val b = node.boundsInRoot
        val bar = compose.onAllNodesWithTag("nav_TODAY").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top ?: compose.activity.window.decorView.height.toFloat()
        val fixed = node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("nav_") == true; return b.height > 0 && b.height >= minOf(node.size.height - 1f, 96f) && (fixed || b.bottom <= bar + 1 && b.top >= 0) }
    private fun swipe(up: Boolean) { compose.onRoot().performTouchInput { val x = width * 0.5f; val from = if (up) 0.72f else 0.24f; val step = if (up) -0.05f else 0.05f; down(Offset(x, height * from)); repeat(10) { k -> moveTo(Offset(x, height * (from + step * (k + 1))), 30) }; advanceEventTime(300); up() }; repeat(6) { idle() }; compose.waitForIdle() }
    /** Down the page first, and up again if it is not there: whoever does not find something looks further down before looking above. */
    protected fun go(way: Way): Pair<Int, Int> {
        var swipes = 0; val steps = if (old) way.before else way.now
        steps.forEachIndexed { i, m ->
            compose.waitForIdle(); runCatching { compose.waitUntil(2_500) { idle(); visible(m) } }; var tries = 0
            while (!visible(m) && tries < 24) { val known = compose.onAllNodes(m).fetchSemanticsNodes().firstOrNull()?.boundsInRoot; swipe(if (known != null && known.height > 0) known.top > 200 else tries < 12); tries++; swipes++ }
            assertTrue("${way.name}: Schritt ${i + 1} von ${steps.size} nicht erreicht", visible(m)); if (i < steps.lastIndex || way.act) { Host.breath(compose); compose.onAllNodes(m).onFirst().performClick(); settle { true } }
        }
        println("MESSWERT | WEG13 | ${BuildConfig.VERSION_NAME} | ${way.name} | ${steps.size} | $swipes"); return steps.size to swipes
    }
    protected fun home() { repeat(8) { if (!seen("nav_TODAY")) { compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; idle(); compose.waitForIdle(); Host.breath(compose) } }
        // In 1.2.0 one step back from any area left the campaign.
        if (seen("continue_campaign")) { println("MESSWERT | WEG13 | ${BuildConfig.VERSION_NAME} | Zurück verlässt die Kampagne"); enter() }
        // As after the start of the app: every area on its first register and at its top.
        fun top() { compose.onAllNodesWithTag("campaign_list").onFirst().performScrollToIndex(0); compose.waitForIdle() }
        tab("nav_MANAGE"); if (compose.onAllNodes(register("Lage")).fetchSemanticsNodes().isNotEmpty()) compose.onAllNodes(register("Lage")).onFirst().performClick(); compose.waitForIdle(); top(); tab("nav_PROFILE"); top(); tab("nav_TODAY"); top() }
}
private fun withSomebody(role: CompanionRole) = { _: WorldState -> val draft = CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), role).let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = "sie/ihr")) }; CouncilDesk.convene(OpeningScenario.create(draft.commander())) }

/** 1: from the empty main menu to the first task. */
class TapsNewCareerV130Test : TapsV130(null) { @Test fun way() {
    compose.waitUntil(Host.PATIENCE) { idle(); seen("new_campaign") && !vm.busy }
    go(Way("1a Neue Karriere bis zum Namen", listOf(t("new_campaign"), t("recommended_COMMANDER")), listOf(t("new_campaign"), t("recommended_COMMANDER")), act = true)); type("Name", "Ari Sol")
    go(Way("1b Karriere starten und erste Aufgabe sehen", listOf(t("origins_begin"), t("origins_launch_campaign"), t("duty_accept")), listOf(t("origins_begin"), t("origins_launch_campaign"), t("now_go"), t("duty_accept")))) } }
/** 2: the assignment of the commander, up to the first service together. */
class TapsCommanderV130Test : TapsV130(LifePath.JEDI_GENERAL, withSomebody(CompanionRole.COMMANDER)) { @Test fun way() { enter(); val steps = listOf(t("first_day_next"), t("welcome_WARM"), t("first_duty_0"), t("first_day_go")); go(Way("2 Commander empfangen und ersten Dienst antreten", steps, steps, act = true)) } }
/** 3: the first day with a Padawan from the arrival to its end, then the next service from the centre. */
class TapsPadawanV130Test : TapsV130(LifePath.JEDI_GENERAL, withSomebody(CompanionRole.PADAWAN)) { @Test fun way() { enter(); val steps = listOf(t("first_day_next"), t("welcome_WARM"), t("first_duty_0"), t("first_day_go")); go(Way("3a Erste Lektion mit dem Padawan", steps, steps, act = true)); repeat(4) { if (seen("first_day_go")) { tap("first_day_go"); settle { true } } }
    go(Way("3b Auswertung lesen und abschließen", listOf(t("first_day_close")), listOf(t("first_day_close")), act = true)) } }
/** 4 to 7 and 9 in a campaign with a fleet. */
class TapsFleetV130Test : TapsV130(LifePath.JEDI_GENERAL, { w -> val near = w.relationshipsByPerson[w.playerId]!!.map { it.to }.first { w.together(w.playerId, it) }
    w.copy(relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, near)) it.copy(trust = 60, sympathy = 60) else it }) }) {
    @Test fun ways() { enter(); val near = world.let { w -> w.relationshipsByPerson[w.playerId]!!.maxBy { it.trust + it.sympathy }.to.value }; val write = t("near_$near") or t("chat_${Chats.direct(EntityId(near)).value}") or t("chat_new_$near")
        go(Way("4a Vertrauter Person schreiben", listOf(t("nav_HOLONET"), write, t("chat_input")), listOf(t("way_people"), t("write_$near") or t("circle_write_$near"), t("chat_input")))); home()
        go(Way("4b Private Zeit vorschlagen", listOf(t("nav_PROFILE"), t("open_quarters"), t("home_invite"), t("invite_send")), listOf(t("way_private"), t("home_invite"), t("invite_send")))); home()
        go(Way("6 Karte öffnen und Zielsystem finden", listOf(t("nav_GALAXY"), t("map_search_toggle"), t("system_query")), listOf(t("nav_GALAXY"), t("map_search_toggle"), t("system_query")))); home()
        go(Way("9a Politik öffnen", listOf(t("nav_PROFILE"), t("profile_council")), listOf(t("nav_MORE"), t("more_council")))); home()
        go(Way("9b Kanon-Archiv öffnen", listOf(t("nav_HOLONET"), t("contacts_Menschen"), hasText("Kanon-Archiv", substring = true) and hasClickAction()), listOf(t("nav_MORE"), t("more_canon")))); home()
        go(Way("9c Speicherstände öffnen", listOf(t("nav_PROFILE"), t("to_saves")), listOf(t("nav_MORE"), t("to_saves")))); swipeBack(); home()
        go(Way("5 Auftrag annehmen und ersten Schritt ausführen", listOf(t("duty_accept"), t("duty_step") or t("duty_time") or t("duty_board")), listOf(t("duty_accept"), t("duty_step") or t("duty_time") or t("duty_board")), act = true))
        go(Way("7a Bis zum nächsten Ereignis weiter", listOf(t("journey_time") or t("duty_time") or t("time_jump")), listOf(t("journey_time") or t("duty_time") or t("now_go") or t("time_jump")), act = true)); settle { true }
        val before = saveLeaveAndLoad("Neun Wege"); assertTrue(before == world || before.hour == world.hour)
        go(Way("7b Nach dem Laden die nächste Aufgabe sehen", listOf(starts("duty_") or t("journey_time") or t("affair_open")), listOf(starts("duty_") or t("journey_time") or t("now_go") or t("affair_open")))) } }
/** 8: a career without a fleet, from the start to its own training. */
class TapsCitizenV130Test : TapsV130(LifePath.CITIZEN) { @Test fun way() { enter(); go(Way("8a Ohne Kommando: ersten Auftrag annehmen", listOf(t("duty_accept")), listOf(t("duty_accept")))); go(Way("8b Ohne Kommando: Fähigkeit trainieren", listOf(t("nav_PROFILE"), t("profile_training") or t("profile_skills"), t("train_skill")), listOf(t("way_unit"), t("train_skill")))) } }

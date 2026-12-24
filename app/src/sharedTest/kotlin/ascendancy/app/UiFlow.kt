package ascendancy.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

/** A prepared save, the app as it starts, and a finger. What the 1.0.0 page tests share. The same steps run on the test host and on a running Android system; [Host] says how each of them waits. */
abstract class UiFlow(private val path: LifePath?, private val prepare: (WorldState) -> WorldState = { it }) {
    private val campaign = object : ExternalResource() {
        // Without a path nothing is prepared: the player begins at the empty main menu.
        override fun before() { if (path != null) runBlocking {
            val store = CampaignRepository(ApplicationProvider.getApplicationContext())
            val draft = path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander(); store.start(draft)
            // A new career draws its own galaxy. A test needs the same one every time.
            store.desk { prepare(ascendancy.simulation.CouncilDesk.convene(OpeningScenario.create(draft))).also(ascendancy.data.SaveCodec::validate) }; store.close()
        } }
    }
    protected val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(Host.fresh()).around(campaign).around(compose)
    protected val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    protected val world get() = checkNotNull(vm.world.value)

    protected fun enter() {
        compose.waitUntil(Host.PATIENCE) { idle(); compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("continue_campaign").performScrollTo().performClick(); compose.waitUntil(Host.PATIENCE) { idle(); compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty() }; settle { true }
    }
    protected fun idle() = Host.idle()
    protected fun settle(done: () -> Boolean) { runCatching { compose.waitUntil(Host.PATIENCE) { idle(); !vm.busy && done() } }.onFailure { throw AssertionError("Die App wartet noch oder hat abgelehnt: beschäftigt ${vm.busy}, letzte Meldung „${vm.notice}“", it) }; compose.waitForIdle() }
    protected fun seen(value: String) = compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty()
    protected fun tag(value: String): SemanticsNodeInteraction {
        runCatching { compose.waitUntil(Host.PATIENCE / 3) { idle(); seen(value) } }.onFailure { throw AssertionError("$value fehlt. Zu sehen: " + compose.onAllNodes(SemanticsMatcher("Kennung") { n -> n.config.contains(SemanticsProperties.TestTag) }).fetchSemanticsNodes().joinToString { it.config[SemanticsProperties.TestTag] }) }
        return compose.onAllNodesWithTag(value).onFirst() }
    protected fun tap(value: String) { if (seen("campaign_list") && !seen(value)) listed(value)
        val node = tag(value); runCatching { node.performScrollTo() }; Host.breath(compose)
        // A button that is locked while the app loads or saves is waited for. One that stays locked is a finding.
        runCatching { compose.waitUntil(Host.PATIENCE / 3) { idle(); compose.onAllNodes(hasTestTag(value) and isEnabled()).fetchSemanticsNodes().isNotEmpty() } }; node.assertIsEnabled().performClick(); compose.waitForIdle() }
    protected fun words(value: String) { compose.onAllNodes(hasText(value) and hasClickAction()).onFirst().let { runCatching { it.performScrollTo() }; it.performClick() }; compose.waitForIdle() }
    /** Files lie over the main pages. Whoever wants another main page goes back first, as on the phone. */
    protected fun tab(value: String) { repeat(6) { if (!seen(value) && (seen("clock") || seen("campaign_list"))) swipeBack() }; tag(value).performClick(); compose.waitForIdle() }
    protected fun listed(value: String) { compose.waitForIdle(); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag(value)); compose.waitForIdle() }
    protected fun reads(value: String, text: String) { tag(value).performScrollTo(); assertTrue("„$text“ fehlt in $value", compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()) }
    /** Something else may stop the clock on the way. Then it is pressed again, as a player would. */
    protected fun wait(button: String, done: () -> Boolean) { repeat(12) { if (!done()) { tap(button); settle { true } } }; assertTrue("$button führt nicht weiter", done()) }
    protected fun type(label: String, value: String) { compose.waitUntil(Host.PATIENCE / 3) { idle(); compose.onAllNodes(field(label)).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(field(label)).onFirst().performScrollTo().performTextReplacement(value); Host.typed(compose) }
    private fun field(label: String) = hasSetTextAction() and (hasText(label) or hasContentDescription(label) or hasTestTag(label))
    /** Everything that can be read inside a part of the page. */
    protected fun content(value: String): String { val found = StringBuilder()
        fun all(node: androidx.compose.ui.semantics.SemanticsNode) { node.config.getOrNull(SemanticsProperties.Text)?.forEach { found.append(it.text).append(' ') }; node.children.forEach { all(it) } }
        all(tag(value).fetchSemanticsNode()); return found.toString() }
    /** The way out of a sheet that has no arrow of its own: the back gesture of the phone. */
    protected fun swipeBack() { Host.back(compose); compose.waitForIdle(); Host.breath(compose) }

    /** Saves under a name, leaves for the main menu, loads this very save there and comes back to the campaign. Every step is a touch. */
    protected fun saveLeaveAndLoad(name: String): WorldState {
        tab("nav_MORE"); settle { true }; tap("to_saves"); type("save_name", name); tap("save_confirm"); compose.waitUntil(Host.PATIENCE) { idle(); !vm.busy && vm.slots.any { it.name == name } }
        val before = world; swipeBack(); tap("to_menu"); compose.waitUntil(Host.PATIENCE) { idle(); seen("continue_campaign") && !vm.busy }
        tap("slots"); val slot = vm.slots.first { it.name == name }; tap("slot_${slot.id}"); tap("slot_load")
        compose.waitUntil(Host.PATIENCE) { idle(); !vm.busy && seen("campaign_list") }; settle { true }
        return before
    }
    /** Everything that is not the next step lies one touch behind the centre since 1.3.0. */
    protected fun overview() { tab("nav_TODAY"); settle { true }; listed("open_overview"); tap("open_overview"); tag("overview") }
    /** The clock forward by the button of the centre, wherever it stands: in the leading step or in the plan of the day. */
    protected fun onward() { tab("nav_TODAY"); settle { true }; tap(listOf("time_jump", "now_go").first { there(it) }); settle { true } }
    /** The first page after the arrival. */
    protected fun arrive() { if (there("now_arrival") || seen("now_arrival")) { tap("now_go"); settle { !seen("now_arrival") } } }
    protected fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }
    /** Asks somebody for an evening until both agree: a yes counts at once, another suggestion is accepted in the conversation, a no leads to another activity. */
    protected fun agree(person: EntityId, shots: String): Rendezvous {
        val chat = Chats.direct(person)
        for (choice in listOf(null) + Leisure.entries.map { it.label }) {
            if (world.rendezvous.any { it.personId == person }) break
            if (choice != null) { if (!seen("invite_panel")) tap("home_invite"); if (compose.onAllNodes(hasText(choice) and hasClickAction()).fetchSemanticsNodes().isEmpty()) continue; words(choice) }
            if (compose.onAllNodes((hasTestTag("invite_send") or hasAnyAncestor(hasTestTag("invite_send"))) and isNotEnabled()).fetchSemanticsNodes().isNotEmpty()) continue
            tap("invite_send"); settle { world.chats.find { it.id == chat }?.messages?.lastOrNull()?.author == person }
            val open = world.chats.first { it.id == chat }.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN }
            if (open != null) { tap("home_mail"); words(world.peopleById.getValue(person).name); tag("proposal_${open.id}"); shot("$shots-vorschlag"); tap("proposal_yes"); settle { world.rendezvous.any { it.personId == person } }; back(); back() }
        }
        shot("$shots-verabredet"); return world.rendezvous.first { it.personId == person }
    }
    /** Moves the clock by the buttons of the time sheet until something has happened. */
    protected fun until(label: String, done: () -> Boolean) { repeat(16) { if (!done()) { tab("nav_TODAY"); if (!seen("time_target_0")) tap("clock"); tag("time_target_0")
        val aim = compose.onAllNodes(hasText(label, substring = true) and hasClickAction()).fetchSemanticsNodes().isNotEmpty(); if (aim) compose.onAllNodes(hasText(label, substring = true) and hasClickAction()).onFirst().performScrollTo().performClick() else tag("time_target_0").performScrollTo().performClick()
        compose.waitForIdle(); settle { true }; if (seen("time_target_0")) swipeBack() } }; assertTrue("$label führt nicht ans Ziel: ${world.hour}", done()) }
    /** The clock forward to the next thing that happens, whatever it is. */
    protected fun pass() { tab("nav_TODAY"); tap("clock"); tag("time_target_0"); tap("time_target_0"); settle { true }; if (seen("time_target_0")) swipeBack() }
    protected fun there(value: String) = runCatching { listed(value) }.isSuccess && compose.onAllNodes(hasTestTag(value) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    /** Pages that scroll as a whole have no list. Then the node itself is brought into view. */
    protected fun listedIn(value: String) { if (seen("campaign_list")) runCatching { listed(value) }; tag(value).performScrollTo() }
    protected fun shot(name: String) = Host.shot(compose, name)
}

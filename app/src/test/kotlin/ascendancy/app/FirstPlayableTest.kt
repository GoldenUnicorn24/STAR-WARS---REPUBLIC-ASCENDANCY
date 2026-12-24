package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import ascendancy.model.*
import ascendancy.simulation.*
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

/**
 * The whole circle in one campaign, by touch: recommended start, orders in the yard, training, jump to completion, mission, battle,
 * report, repair and the next mission. Nothing is placed into the world from outside.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class FirstPlayableTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private val world get() = vm.world.value!!
    private fun idle() = ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    private fun settle(done: () -> Boolean = { true }) { val model = vm; compose.waitUntil(60_000) { idle(); !model.busy && done() }; compose.waitForIdle() }
    private fun seen() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().joinToString(" | ") { n -> n.config[SemanticsProperties.Text].joinToString { it.text } }.take(1500)
    private fun wait(matcher: SemanticsMatcher, what: String) = try { compose.waitUntil(20_000) { idle(); compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() } }
        catch (error: ComposeTimeoutException) { throw AssertionError("missing $what, on screen: ${seen()}", error) }

    /** A notice lies over the lower edge for some seconds. */
    private fun quiet() { compose.mainClock.advanceTimeBy(5_000); compose.waitForIdle() }

    private fun press(matcher: SemanticsMatcher, what: String) {
        quiet()
        if (compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty() && compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty())
            runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(matcher) }
        wait(matcher, what)
        val node = compose.onAllNodes(matcher).onFirst()
        runCatching { node.performScrollTo() }
        compose.waitForIdle()
        node.performClick()
        settle()
    }
    private fun press(tag: String) = press(hasTestTag(tag), tag)
    private fun text(label: String) = press(hasText(label) and hasClickAction(), label)
    /** Files lie over the main areas. The way back leads out of them one by one. */
    private fun nav(name: String) {
        var depth = 0
        while (compose.onAllNodesWithTag("nav_$name").fetchSemanticsNodes().isEmpty()) { check(depth++ < 6) { "no way back: ${seen()}" }; back() }
        press("nav_$name")
    }
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }

    private fun begin(path: String) {
        compose.waitUntil(20_000) { idle(); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(15_000) { idle(); vm.art.count() >= 88 }
        press("new_campaign"); press("recommended_$path")
        wait(hasTestTag("origins_name_input"), "name")
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        compose.onward("origins_begin", "origins_launch_campaign")
        wait(hasText("Aufbau · 80.000 Credits"), "funding in the dossier")
        press("origins_launch_campaign")
        val model = vm
        settle { model.world.value != null }
        // A new career is guided unless the player chose otherwise, and begins with the arrival.
        assertEquals(GuideMode.ON, world.service.guide.mode); press("now_go"); settle { "arrival" in world.service.guide.seen }
    }
    /** The clock forward with the button of the centre, wherever it stands. */
    private fun onward() { nav("TODAY"); quiet(); val list = compose.onNodeWithTag("campaign_list"); list.performScrollToIndex(0)
        val here = listOf("duty_time", "time_jump", "now_go").first { t -> compose.onAllNodesWithTag(t).fetchSemanticsNodes().isNotEmpty() || runCatching { list.performScrollToNode(hasTestTag(t)) }.isSuccess }; press(here) }
    private fun guide(tag: String) { nav("MORE"); press("more_guide"); press(tag); settle(); back(); nav("TODAY") }

    private fun order(tag: String, label: String, more: Int = 0) {
        press(tag)
        repeat(more) { press("series_more") }
        val before = world.account.balance
        text(label)
        settle { world.account.balance != before }
        assertTrue(before.covers(world.account.balance))
    }

    @Test fun oneCampaignFromTheYardToTheSecondMission() {
        begin("JEDI_GENERAL")
        val start = world
        assertEquals(Funding.BUILDUP, start.rules.funding)
        assertEquals(GameMode.CAREER, start.rules.mode)
        capture("80-heute")
        nav("MORE"); press("more_guide"); wait(hasTestTag("guide_step"), "round of a command"); capture("81-starthilfe"); back(); nav("TODAY")
        assertEquals("the help costs and orders nothing", start.account, world.account)

        // Money, next grant and limits before the first order.
        press("open_overview"); press("today_account"); wait(hasTestTag("account_facts"), "account")
        capture("82-dienstkonto"); back(); back(); nav("MANAGE")

        press("yard_facility.kuat")
        order("quick_order_hull.venator", "Bauauftrag verbindlich erteilen")
        order("quick_order_hull.consular", "Bauauftrag verbindlich erteilen", more = 1)
        press(hasText("Staffeln") and isSelectable(), "Staffeln")
        order("quick_craft_craft.v-19", "Staffelauftrag erteilen", more = 1)
        fun mine() = world.orders.filter { it.accountId == world.account.id }
        assertEquals(5, mine().size)
        quiet(); capture("83-werft-warteschlange"); back()
        nav("MANAGE"); press(hasText("Produktion") and isSelectable(), "Produktion")
        press("school_facility.tipoca")
        press("train_unit_unit.clone-p1"); text("Auftrag erteilen")
        settle { world.trainingOrders.isNotEmpty() }
        back(); nav("TODAY")

        // The clock jumps from one finished order to the next. Everything arrives in the own command.
        var guard = 0
        while (mine().isNotEmpty()) { check(guard++ < 12) { "${world.orders}" }; val hour = world.hour; onward(); settle { world.hour > hour } }
        assertEquals(3, world.ships.count { ".run." in it.id.value && world.attended(world.fleet(it.fleetId)) })
        assertEquals(2, world.squadrons.count { g -> ".run." in g.id.value && g.factionId == world.player.factionId && world.ships.none { it.id == g.carrierShipId && !world.attended(world.fleet(it.fleetId)) } })
        assertTrue("build time is real: ${world.hour}", world.hour >= 120)
        compose.onNodeWithTag("campaign_list").performScrollToIndex(0)
        quiet(); capture("84-heute-nach-bau")

        // Choose the mission with enemy contact from the real offers.
        mission()
        val report = world.battleReports.single()
        assertTrue(report.led)
        capture("86-bericht")
        assertEquals(1, world.ledger.count { it.reason == LedgerReason.DAILY_ALLOCATION && it.hour == 24L })

        // From the report straight to the damaged ship or to the fleet.
        val hurt = world.ships.any { world.canCommand(world.playerId, world.fleet(it.fleetId)) && world.fleet(it.fleetId).id in report.attackerFleetIds && it.damage >= 10 }
        press(if (hurt) "report_repair" else "report_fleet")
        wait(hasText(if (hurt) "Schiffsakte" else "Verbandsakte"), "file behind the report")
        nav("TODAY")
        guard = 0
        while (world.service.active?.phase?.terminal == false) {
            check(guard++ < 30) { world.service.active.toString() }
            val duty = world.service.active!!
            val fleet = world.fleetsById[duty.fleet]
            if (duty.step?.kind == StepKind.RETURN && fleet?.voyage == null) press("duty_step") else onward()
        }
        val paid = world.ledger.filter { it.reason == LedgerReason.MISSION_GRANT }
        assertEquals(if (world.service.active!!.phase == DutyPhase.FAILURE) 0 else 1, paid.size)
        compose.onNodeWithTag("campaign_list").performScrollToIndex(0)
        quiet(); capture("87-auftrag-erledigt")
        press("duty_file")
        settle { world.service.active == null }

        // Repair and supply of the whole fleet with one decision each, paid from the same account.
        for ((care, reason) in listOf("care_REPAIR" to LedgerReason.REPAIR, "care_SUPPLY" to LedgerReason.RESUPPLY)) {
            val need = world.ships.any { it.fleetId.value == "fleet.first" && !world.inRepair(it) && if (reason == LedgerReason.REPAIR) it.damage > 0 else it.systems.supply < 100 }
            if (!need) continue
            nav("MANAGE"); press(hasText("Flotten") and isSelectable(), "Flotten"); press(hasText("Schiffe") and hasClickAction(), "Schiffe")
            if (compose.onAllNodesWithTag("ships_all").fetchSemanticsNodes().isEmpty()) press("ships_choose")
            press("ships_all"); press(care)
            val bookings = world.ledger.count { it.reason == reason }
            text("Für alle anordnen")
            settle { world.ledger.count { it.reason == reason } > bookings }
            if (reason == LedgerReason.REPAIR) { quiet(); capture("87-reparatur") }
        }
        assertTrue(world.ledger.any { it.reason == LedgerReason.REPAIR || it.reason == LedgerReason.RESUPPLY })
        nav("TODAY")
        guard = 0
        while (mine().any { it.repairOf != null }) { check(guard++ < 12); onward() }

        // The second mission is a choice again, not the end of a chain.
        compose.onNodeWithTag("campaign_list").performScrollToIndex(0)
        settle { DutyDesk.offers(world).isNotEmpty() }; find("duty_accept")
        assertTrue("${DutyDesk.offers(world).map { it.title }}", DutyDesk.offers(world).size >= 3)
        press("duty_choices")
        capture("88-auswahl")
        val escort = DutyDesk.offers(world).first { it.kind == DutyKind.ESCORT }
        if (compose.onAllNodesWithTag("offer_ESCORT").fetchSemanticsNodes().isNotEmpty()) press("offer_ESCORT")
        press("duty_accept")
        settle { world.service.active?.kind == DutyKind.ESCORT }
        assertEquals(escort.title, world.service.active!!.title)
        ascendancy.data.SaveCodec.validate(world)
    }

    private fun find(tag: String) { quiet()
        // A matter of somebody else may stand first. Then the assignment is a row below, and one touch opens it.
        if (tag == "duty_accept" && compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() && runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("also_offer")) }.isSuccess) press("also_offer")
        if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag(tag)) }
        wait(hasTestTag(tag), "offer")
    }

    private fun mission() {
        settle { DutyDesk.offers(world).isNotEmpty() }
        // Every campaign has its own seed. With a chance meeting and an affair on the same day the offer lies further down the page.
        find("duty_accept")
        if (DutyDesk.offers(world).first().kind != DutyKind.STRIKE) { press("duty_choices"); press("offer_STRIKE") }
        press("duty_briefing"); runCatching { compose.onNodeWithTag("campaign_list").performScrollToIndex(0) }
        capture("85-briefing")
        press("duty_accept")
        settle { world.service.active?.kind == DutyKind.STRIKE }
        press("duty_board"); press("duty_step")
        var guard = 0
        while (world.battles.none { ascendancy.simulation.WarDesk.concerns(world, it.attackerFleetIds + it.defenderFleetIds) }) { check(guard++ < 20); onward() }
        press("duty_battle"); press("battle_lead")
        val model = vm
        settle { model.battle.value != null }
        press("battle_all"); press("battle_attack")
        compose.onNodeWithTag("battle_expand").performClick(); compose.waitForIdle()
        val enemy = model.battle.value!!.units.first { it.attacker != model.battle.value!!.playerAttacks && !it.squadron }
        compose.onNodeWithTag("unit_${enemy.id.value}").performClick()
        settle { model.battle.value!!.commands >= 1 }
        compose.onNodeWithTag("battle_expand").performClick()
        compose.onNodeWithTag("battle_fast").performClick()
        compose.waitUntil(120_000) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); model.battle.value?.finished == true }
        settle()
        wait(hasTestTag("battle_outcome"), "outcome")
        compose.onNodeWithTag("battle_conclude").performClick()
        settle { model.battle.value == null }
        wait(hasTestTag("report_fleet"), "report")
    }

    @Test fun captainWithoutHelpIsFreeFromTheStart() {
        begin("COMMANDER")
        guide("guide_hide")
        settle { world.service.guide.mode == GuideMode.OFF }
        assertTrue(world.circle != CircleMode.PARTNER)
        nav("MANAGE"); press("yard_facility.kuat"); order("quick_order_hull.arquitens", "Bauauftrag verbindlich erteilen"); back(); nav("TODAY")
        compose.onNodeWithTag("campaign_list").performScrollToIndex(0)
        press("duty_choices")
        press("offer_BUILDUP"); press("duty_accept")
        settle { world.service.active?.kind == DutyKind.BUILDUP }
        capture("89-aufbau-auftrag")
        guide("guide_on"); settle { world.service.guide.mode == GuideMode.ON }
        assertTrue("what was done before counts", GuideDesk.Step.BUILD.name in world.service.guide.done)
    }

    /** A person without a command gets own steps, and no button that could order ships. */
    @Test fun citizenSeesNoCommand() {
        compose.waitUntil(20_000) { idle(); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        press("new_campaign"); press("templates"); press("v1.CITIZEN")
        wait(hasTestTag("origins_name_input"), "name")
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        compose.onward("origins_begin", "origins_launch_campaign"); press("origins_launch_campaign")
        val model = vm
        settle { model.world.value != null }
        for (tag in listOf("today_account", "yard_facility.kuat", "duty_choices")) assertTrue(tag, compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty())
        // The purse in the bar is the own one, not the account of the fleet.
        compose.onNodeWithTag("bar_money", useUnmergedTree = true).assertTextContains("Eigenes Geld", substring = true)
        assertEquals(GuideMode.ON, world.service.guide.mode); nav("MORE"); press("more_guide"); wait(hasTestTag("guide_step"), "own steps")
        compose.onNodeWithText("Dienst annehmen").assertExists()
        capture("90-buerger")
    }

    private fun capture(name: String) {
        repeat(3) { Thread.sleep(80); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
        val image = compose.runOnIdle { compose.activity.window.decorView.rootView.let { root -> Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } } }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

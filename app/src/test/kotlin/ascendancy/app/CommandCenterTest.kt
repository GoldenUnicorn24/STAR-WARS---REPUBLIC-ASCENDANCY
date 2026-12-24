package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.ProvideArt
import ascendancy.app.ui.Manage
import ascendancy.designsystem.RepublicTheme
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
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

/** Daily tasks of a commander, done by touch, with every tap and every scroll counted. The numbers go into the UX audit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class CommandCenterTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private var taps = 0
    private var scrolls = 0

    private fun settle(model: CampaignViewModel, done: () -> Boolean = { true }) {
        compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy && done() }
        compose.waitForIdle()
    }
    private fun wait(matcher: SemanticsMatcher) = compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    private fun visible(node: SemanticsNodeInteraction) = runCatching { node.assertIsDisplayed() }.isSuccess

    /** A row that scrolls sideways inside a page that scrolls down: the first call only moves the inner one. */
    private fun reach(node: SemanticsNodeInteraction) {
        node.performScrollTo()
        compose.waitForIdle()
        fun middle() = node.fetchSemanticsNode().let { it.positionInRoot.y + it.size.height / 2 }
        val height = compose.onRoot().fetchSemanticsNode().size.height
        repeat(20) {
            if (middle() in height * 0.15f..height * 0.8f) return
            val down = middle() > height / 2
            compose.onRoot().performTouchInput { if (down) swipe(center, center.copy(y = center.y - height * 0.25f), 400) else swipe(center, center.copy(y = center.y + height * 0.25f), 400) }
            compose.waitForIdle()
        }
    }
    private fun texts() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().joinToString(" | ") { n -> n.config[SemanticsProperties.Text].joinToString { it.text } }

    /** One tap. If the target is not on the screen, the scroll before it is counted as well. */
    private fun tap(matcher: SemanticsMatcher) {
        wait(hasTestTag("campaign_list") or matcher)
        compose.quiet()
        if (compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()) { compose.onNodeWithTag("campaign_list").performScrollToNode(matcher); scrolls++ }
        val node = compose.onAllNodes(matcher).onFirst()
        val whole = node.fetchSemanticsNode().let { it.boundsInRoot.width >= it.size.width - 1 && it.boundsInRoot.height >= it.size.height / 2 }
        if (!visible(node) || !whole) { reach(node); scrolls++ }
        node.performClick()
        taps++
        compose.waitForIdle()
    }
    private fun tap(tag: String) = tap(hasTestTag(tag))
    private fun tab(name: String) = tap(hasText(name) and isSelectable())
    private fun nav(name: String) = tap("nav_$name")
    private fun task(name: String, steps: () -> Unit) { taps = 0; scrolls = 0; steps(); println("BEDIENUNG | $name | $taps | $scrolls") }
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }

    private fun start(path: String = "JEDI_GENERAL"): CampaignViewModel {
        compose.waitUntil(20_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(15_000) { vm.art.count() >= 88 }
        compose.onNodeWithTag("new_campaign").performScrollTo()
        compose.onward("new_campaign", "templates")
        compose.onNodeWithTag("templates").performScrollTo()
        compose.onward("templates", "v1.$path")
        compose.onNodeWithTag("v1.$path").performScrollTo()
        compose.onward("v1.$path", "origins_name_input")
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        compose.onward("origins_begin", "origins_launch_campaign")
        compose.onward("origins_launch_campaign", "campaign_list")
        val model = vm
        settle(model) { model.world.value != null }
        // Since 1.3.0 a career begins with the arrival: where, as what, and what is waiting.
        compose.onNodeWithTag("now_go").performScrollTo().assertIsDisplayed().performClick(); settle(model) { "arrival" in model.world.value!!.service.guide.seen }
        return model
    }

    @Test fun dailyTasksTakeFewSteps() {
        val model = start()
        fun world() = model.world.value!!
        capture("40-heute")
        // Identity, next action and the beginning of the second area without scrolling.
        val screen = compose.onRoot().fetchSemanticsNode().size.height
        for (tag in listOf("duty_accept", "duty_briefing")) compose.onNodeWithTag(tag).assertIsDisplayed()
        val main = compose.onNodeWithTag("duty_accept").fetchSemanticsNode().boundsInRoot
        assertTrue("main button at ${main.bottom} of $screen", main.bottom < screen * 0.75f)

        task("Auftrag annehmen") { tap("duty_accept") }
        settle(model) { world().service.active != null }
        capture("41-heute-auftrag")
        compose.onNodeWithTag("duty_next").assertExists()
        task("Briefing lesen") { tap("duty_briefing") }
        compose.onNodeWithTag("duty_details").assertExists()
        capture("42-heute-briefing")
        compose.onNodeWithTag("campaign_list").performScrollToIndex(0)

        task("Flottenzustand prüfen") { nav("TODAY"); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("way_unit")); tap("way_unit") }
        compose.onNodeWithTag("fleet_figures").assertIsDisplayed()
        capture("43-verband")
        back()
        task("Waffen eines Schiffs ansehen") { compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("way_unit")); tap("way_unit"); tap(hasText("RS Vigilanz")); tab("Bewaffnung") }
        val hardpoints = WeaponCatalog.ships.getValue(EntityId("hull.venator")).hardpoints
        assertEquals("exactly the hardpoints that fire in battle", hardpoints.map { "battery_${it.id}" }.toSet(), compose.onAllNodes(SemanticsMatcher("battery") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("battery_") == true }).fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag] }.toSet())
        val firstHardpoint = compose.onNodeWithTag("battery_heavy.1.port")
        reach(firstHardpoint)
        firstHardpoint.performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hardpoint_inspector").assertExists()
        capture("44-bewaffnung")
        // A notice from before may still stand at the bottom of the page. It is closed like everywhere, with one tap on it.
        compose.onNodeWithTag("armament_compare").performScrollTo()
        val covered = compose.onAllNodesWithTag("notice").fetchSemanticsNodes().map { it.boundsInRoot }
        if (covered.isNotEmpty()) { compose.onNodeWithTag("notice").performClick(); compose.waitForIdle() }
        compose.onNodeWithTag("armament_compare").performClick()
        runCatching { wait(hasTestTag("compare_hull.providence")) }.onFailure { error ->
            fun at(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().map { "${it.boundsInRoot} ${it.config.getOrNull(SemanticsProperties.Text)} ${it.config.getOrNull(SemanticsProperties.StateDescription)}" }
            throw AssertionError("Vergleich geht nicht auf: ${at("armament_compare")}, Meldung vorher $covered, jetzt ${at("notice")}", error)
        }
        compose.onNodeWithTag("compare_hull.providence").performScrollTo().performClick()
        compose.onAllNodesWithTag("compare_row").onLast().performScrollTo()
        compose.onAllNodesWithTag("compare_row").assertCountEquals(10)
        capture("45-klassenvergleich")
        back()
        // Back in the file of the fleet, at the place where it was left.
        compose.onNodeWithTag("fleet_figures").assertExists()
        back()

        nav("TODAY")
        task("Mehrere Schiffe reparieren") { nav("MANAGE"); tab("Flotten"); tap(hasText("Schiffe") and hasClickAction()); tap("ships_choose"); tap("ships_all"); tap("care_REPAIR") }
        compose.onNodeWithText("Für alle anordnen").assertIsEnabled()
        capture("46-sammelbefehl")
        val before = world()
        val damaged = before.ships.filter { it.fleetId.value == "fleet.first" && it.damage > 0 }
        compose.onNodeWithText("Für alle anordnen").performClick()
        settle(model) { world().orders.count { it.repairOf != null } == damaged.size }
        assertTrue(world().account.balance.credits < before.account.balance.credits)
        capture("47-schiffsliste")

        task("Werftplätze und Kosten finden") { tab("Produktion"); tap("yard_facility.kuat"); tap("quick_order_hull.consular") }
        capture("48-mengenbestellung")
        compose.onNodeWithText("Abbrechen").performClick()
        compose.waitForIdle()
        back()

        nav("TODAY")
        task("Truppen ausbilden") { nav("MANAGE"); tab("Truppen"); tap("school_facility.tipoca"); tap(hasText("Klonsoldaten Phase I", substring = true) and hasClickAction()) }
        val troops = world()
        compose.onNodeWithTag("series_more").performClick()
        compose.onNodeWithTag("series_count").assertTextContains("2")
        capture("49-ausbildung-menge")
        compose.onNodeWithText("Auftrag erteilen").performClick()
        settle(model) { world().trainingOrders.size == troops.trainingOrders.size + 2 }
        back()
    }

    @Test fun mapAndPeopleKeepTheirPlace() {
        val model = start()
        nav("GALAXY")
        compose.onNodeWithContentDescription("Karte vergrößern").performClick()
        compose.onNodeWithContentDescription("Karte vergrößern").performClick()
        capture("50-karte-zoom")
        // The list and back: the zoom is still there, so the map can be made smaller again.
        compose.onNodeWithTag("map_search_toggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("system_query").assertExists()
        compose.onNodeWithTag("map_search_toggle").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Karte verkleinern").assertIsEnabled()
        nav("TODAY"); nav("GALAXY")
        compose.onNodeWithContentDescription("Karte verkleinern").assertIsEnabled()
        compose.onNodeWithContentDescription("Karte verkleinern").performClick()
        compose.onNodeWithContentDescription("Karte verkleinern").performClick()
        // Since 1.0.0 the name read aloud also says who holds the system.
        compose.onNodeWithContentDescription("System Corellia, ", substring = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("system_preview").assertIsDisplayed()
        capture("51-karte-vorschau")
        compose.onNodeWithTag("preview_course").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Flugbefehl").assertExists()
        back()
        compose.onNodeWithTag("map_filter_toggle").performClick()
        compose.waitForIdle()
        capture("52-karte-legende")
        compose.onNodeWithTag("map_filter_toggle").performClick()

        task("Person nach Organisation finden") { nav("HOLONET"); tap(hasTestTag("contacts_Menschen")); tap(hasTestTag("filter_Mein Dienst")) }
        capture("53-kontakte-filter")
        val shown = compose.onAllNodes(SemanticsMatcher("person") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("person_") == true }).fetchSemanticsNodes()
        assertTrue(shown.isNotEmpty())
        nav("PROFILE")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("career_next"))
        capture("54-person")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("profile_skills"))
        task("Training öffnen") { nav("PROFILE"); tap("profile_skills") }
        compose.onNodeWithText("Kommando & Gefecht", substring = true).assertExists()
        assertNotNull(model.world.value)
    }

    /** F by touch: write, get an answer out of the world, confirm a prepared order, then read what a week brings. */
    @Test fun chatsReportsAndNews() {
        val model = start()
        fun world() = model.world.value!!
        val captain = ascendancy.simulation.ChatDesk.staff(world()).first { p -> world().ships.any { it.commanderId == p.id } }
        val chat = Chats.direct(captain.id)
        fun messages() = world().chats.find { it.id == chat }?.messages.orEmpty()
        fun write(text: String, answers: Int = 1) {
            val before = messages().size
            compose.onNodeWithTag("chat_input").performTextInput(text)
            compose.waitForIdle()
            compose.onNodeWithTag("chat_send").performClick()
            settle(model) { messages().size >= before + 1 + answers }
        }
        nav("HOLONET")
        capture("90-chats-anfang")
        tap("chat_new_${captain.id.value}")
        write("Wie ist der Status?")
        assertTrue(texts(), messages().last().text.contains("Hülle"))
        audit("Chat")
        write("Verlege den 1. Einsatzverband nach Naboo")
        val offer = messages().last()
        assertEquals(ProposalKind.MISSION, offer.proposal!!.kind)
        assertNull("nothing has been ordered yet", world().fleet(EntityId("fleet.first")).voyage)
        capture("91-chat-befehl")
        audit("Vorschlag")
        compose.onNodeWithTag("proposal_yes").performClick()
        settle(model) { world().fleet(EntityId("fleet.first")).voyage != null }
        assertEquals(ProposalState.ACCEPTED, messages().first { it.id == offer.id }.proposal!!.state)
        write("Blaue Banane", answers = 0)
        // The captain is in hyperspace now, so the answer may still be on its way.
        capture("92-chat-antwort")
        back()
        repeat(3) { compose.runOnIdle { model.nextDuty(100) }; settle(model) }
        while (ascendancy.simulation.EncounterDesk.open(world()) != null && world().hour < 200) { compose.runOnIdle { model.nextDuty(50) }; settle(model) }
        nav("TODAY")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("open_overview")); compose.onNodeWithTag("open_overview").performClick(); compose.waitForIdle()
        compose.onNodeWithTag("daily_brief").performScrollTo(); capture("93-heute-holonet"); back()
        nav("HOLONET"); capture("94-chats"); audit("Chats")
        tap("contacts_Meldungen"); capture("95-meldungen"); audit("Meldungen")
        val groups = ascendancy.simulation.HoloDesk.service(world()) { it.detail.orEmpty() }.filter { it.lines.isNotEmpty() }
        groups.firstOrNull()?.let { group ->
            compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("holo_${group.id}"))
            compose.onNode(hasClickAction() and hasAnyAncestor(hasTestTag("holo_${group.id}"))).performClick(); compose.waitForIdle()
            capture("96-meldungen-aufgeklappt"); audit("Tagesbericht")
            compose.onNodeWithTag("campaign_list").performScrollToIndex(0)
        }
        tap("holo_settings"); capture("97-meldungen-anpassen"); audit("Kategorien")
        tap("holo_mute_PRODUCTION")
        settle(model) { "PRODUCTION" in world().holonet.muted }
        tap("contacts_Nachrichten"); capture("98-nachrichten"); audit("Nachrichten")
        nav("MANAGE")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("allied_commands")); compose.waitForIdle()
        capture("99-kommandos"); audit("Kommandos")
        tap("command_command.north"); capture("99-kommando-akte"); audit("Kommandoakte")
    }

    /** Sixty ships in one register: found by name, class and state, ordered, and chosen together. */
    @Test fun sixtyShipsStayManageable() {
        val base = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val hulls = listOf("venator", "arquitens", "acclamator", "pelta", "consular", "cr90")
        val ships = List(60) { i ->
            val hull = EntityId("hull.${hulls[i % hulls.size]}")
            Ship(EntityId("ship.list-$i"), "RS Prüfung ${"%02d".format(i)}", hull, EntityId("fleet.first"), null, 100 - i % 7 * 9, 0,
                ShipSystems.initial(hull, 100).copy(crew = NavalCatalog.profiles.getValue(hull).crew, supply = 100 - i % 5 * 20))
        }
        val world = base.copy(ships = base.ships.filter { it.fleetId.value != "fleet.first" } + ships, squadrons = emptyList())
        val model = vm
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) { Manage(world, model) {} } } } }
        compose.waitForIdle()
        tab("Flotten"); tap(hasText("Schiffe") and hasClickAction())
        fun count() = compose.onNodeWithTag("ship_count").fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
        assertTrue(count(), count().startsWith("6"))
        capture("55-sechzig-schiffe")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("list_search"))).performTextInput("Venator")
        compose.waitForIdle()
        assertTrue(count(), count().startsWith("10 von") || count().startsWith("11 von"))
        compose.onNodeWithTag("filter_Vorrat knapp").performScrollTo().performClick()
        compose.waitForIdle()
        val low = ships.count { it.hullId.value == "hull.venator" && it.stock < 40 && !(it.condition < 70) }
        assertTrue("${count()} of $low", count().substringBefore(' ').toInt() in 1..10)
        compose.onNodeWithTag("ships_choose").performClick()
        compose.onNodeWithTag("ships_all").performClick()
        compose.waitForIdle()
        assertTrue(count(), count().endsWith("ausgewählt") && !count().startsWith("0"))
        compose.onNodeWithTag("ships_choose").performClick()
        compose.onNodeWithTag("filter_Alle").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("list_search"))).performTextClearance()
        compose.onNodeWithTag("list_sort").performClick()
        compose.onNodeWithTag("sort_Zustand").performClick()
        compose.waitForIdle()
        val first = compose.onAllNodes(SemanticsMatcher("row") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("ship_row_") == true }).onFirst().fetchSemanticsNode().config[SemanticsProperties.TestTag]
        assertEquals(world.ships.filter { world.fleet(it.fleetId).factionId == world.player.factionId }.minOf { it.condition }, world.ships.single { "ship_row_${it.id.value}" == first }.condition)
    }

    /** A second command beside the first: both are shown, each can be looked at alone, and no right changes. */
    @Test fun severalOfficesAndCollectiveRefit() {
        val base = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val post = EntityId("position.patrol")
        val held = base.appointments.first { it.positionId == post }
        val rank = base.memberships.first { it.personId == held.personId && it.organizationId.value == "org.patrol" }
        val world = base.copy(appointments = base.appointments - held + held.copy(personId = base.playerId),
            memberships = base.memberships + rank.copy(id = EntityId("membership.second"), personId = base.playerId),
            groundFormations = base.groundFormations.map { it.copy(supply = 40, readiness = 60) })
        val model = vm
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) { Manage(world, model) {} } } } }
        compose.waitForIdle()
        fun fleets() = compose.onAllNodes(SemanticsMatcher("fleet") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("fleet_card_") == true }).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.TestTag] }.toSet()
        val both = fleets()
        // The patrol has a second flotilla since 0.3.6. Every fleet of both offices is there, and no other.
        assertEquals(world.fleets.filter { it.organizationId?.value in setOf("org.first", "org.patrol") }.map { "fleet_card_${it.id.value}" }.toSet(), both)
        capture("56-zwei-aemter")
        compose.onNodeWithTag("office_pick_position.patrol").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(world.fleets.count { it.organizationId?.value == "org.patrol" }, fleets().size)
        compose.onNodeWithTag("office_all").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(both, fleets())

        tab("Truppen"); tap("troops_choose"); tap("troops_all"); tap("troops_refit")
        compose.onNodeWithText("Für alle anordnen").assertIsEnabled()
        compose.waitForIdle()
        capture("57-truppen-auffrischen")
    }

    /** Everything that can be touched is large enough and says what it is. Read from the same tree a screen reader uses. */
    private fun audit(screen: String) {
        val density = compose.density.density
        val faults = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.size.width > 0 && it.boundsInRoot.height > 0 }.mapNotNull { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() + node.config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
            val touch = node.touchBoundsInRoot
            val cut = node.boundsInRoot.height < node.size.height
            when {
                text.isBlank() && node.config.getOrNull(SemanticsProperties.TestTag) == null -> "ohne Namen bei ${node.boundsInRoot}"
                !cut && touch.height / density < 47f -> "$text nur ${(touch.height / density).toInt()} dp hoch"
                else -> null
            }
        }
        assertTrue("$screen: $faults", faults.isEmpty())
    }

    private fun walk(prefix: String, check: () -> Unit = {}) {
        capture("$prefix-heute"); check()
        nav("MANAGE"); capture("$prefix-kommando"); check()
        tab("Flotten"); capture("$prefix-flotten"); check()
        tap("fleet_card_fleet.first"); capture("$prefix-verband"); check(); back()
        tab("Produktion"); tap("yard_facility.kuat"); capture("$prefix-werft"); check(); back()
        nav("GALAXY"); capture("$prefix-galaxis")
        nav("PROFILE"); capture("$prefix-person"); check()
        nav("HOLONET"); capture("$prefix-kontakte"); check()
        for (page in listOf("Meldungen", "Nachrichten", "Menschen")) { tap("contacts_$page"); check() }
    }

    @Test fun mainPagesAreNamedAndLargeEnoughToTouch() { start(); walk("60-412dp") { audit("412 dp") } }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
    fun smallPhoneShowsTheNextActionAtOnce() {
        start(); capture("61-360dp-beginn")
        println("MESSWERT | BEDIENUNG | 360 × 740 | " + listOf("duty_accept", "duty_briefing", "next_up", "day_offers", "time_jump", "own_command", "nav_TODAY").joinToString { tag -> "$tag ${compose.onAllNodesWithTag(tag).fetchSemanticsNodes().map { it.boundsInRoot.let { b -> "${(b.top / 2).toInt()}-${(b.bottom / 2).toInt()} dp" } }}" })
        compose.onNodeWithTag("duty_accept").assertIsDisplayed()
        walk("61-360dp")
    }

    @Test @Config(sdk = [34], qualifiers = "w430dp-h932dp-xxhdpi")
    fun largePhone() { start(); compose.onNodeWithTag("duty_accept").assertIsDisplayed(); walk("62-430dp") }

    @Test @Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", fontScale = 1.3f)
    fun largerType() { start(); walk("63-schrift130") }

    /** Twice the type size. Nothing may disappear: every page opens, and the main action can be reached. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f)
    fun doubleTypeKeepsEverythingReachable() {
        val model = start()
        walk("64-schrift200")
        nav("TODAY")
        tap("duty_accept")
        settle(model) { model.world.value!!.service.active != null }
        tap("fleet_card_fleet.first")
        tap(hasText("RS Vigilanz")); tab("Bewaffnung")
        assertTrue(texts(), compose.onAllNodesWithTag("battery_heavy.1.port").fetchSemanticsNodes().isNotEmpty())
        val battery = compose.onNodeWithTag("battery_heavy.1.port")
        reach(battery)
        battery.assertIsDisplayed()
        capture("64-schrift200-bewaffnung")
    }

    private fun capture(name: String) {
        repeat(3) { Thread.sleep(80); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
        val image = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { target ->
                val canvas = Canvas(target)
                root.draw(canvas)
                org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.rootView?.let { sheet ->
                    if (sheet.width == 0 || sheet.height == 0) return@let
                    canvas.drawColor(0x99000000.toInt())
                    canvas.translate(0f, (root.height - sheet.height).coerceAtLeast(0).toFloat())
                    sheet.draw(canvas)
                }
            }
        }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

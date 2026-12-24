package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** From the form to a battle that changes the campaign, using only what is on screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class IntegratedUiTest {
    private val cleanDb = FreshAppRule()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    @Test
    fun bothIdentitiesStayApartWhileTypingAndReachTheCampaign() {
        open("templates", "v1.CITIZEN")
        text("Name", "Ari Sol")
        fun page(name: String) { tag("setup_$name").performClick(); compose.waitForIdle() }
        fun fast(vararg values: Pair<String, String>) {
            // Several fields without a frame in between.
            val sets = values.map { (label, value) -> checkNotNull(field(label).fetchSemanticsNode().config[SemanticsActions.SetText].action) to value }
            compose.runOnUiThread { sets.forEach { (set, value) -> set(AnnotatedString(value)) } }
        }
        page("CIRCLE")
        tag("role_INDEPENDENT").performScrollTo().performClick(); compose.waitForIdle()
        fast("Vorname" to "Mira", "Nachname" to "Vale")
        click("Weiblich")
        tag("companion_advanced").performScrollTo().performClick(); compose.waitForIdle()
        text("Vorgeschichte (optional)", "Mag alte Frachter")
        page("IDENTITY")
        click("Männlich"); tag("identity_more").performScrollTo().performClick(); compose.waitForIdle()
        fast("Name" to "Ari Ren", "Alter beim Dienstantritt" to "31")
        page("CIRCLE")
        fast("Nachname" to "Voss", "Alter" to "29")
        val mineExpected = mapOf("Name" to "Ari Ren", "Alter beim Dienstantritt" to "31")
        val theirsExpected = mapOf("Vorname" to "Mira", "Nachname" to "Voss", "Alter" to "29")
        fun check() {
            page("IDENTITY")
            mineExpected.forEach { (label, value) -> assertEquals(label, value, read(label)) }
            page("CIRCLE")
            theirsExpected.forEach { (label, value) -> assertEquals(label, value, read(label)) }
            assertEquals("Mag alte Frachter", vm.originDraft!!.companion.note)
        }
        check()

        val model = vm
        fun picture(color: Int, companion: Boolean) {
            val file = File(compose.activity.cacheDir, "pattern-$companion.png")
            Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                .let { image -> file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            compose.runOnIdle { model.loadPortrait(android.net.Uri.fromFile(file), companion = companion) }
            settle()
            compose.runOnIdle { model.confirmPortraitCrop(0.5f, 0.5f, 1f) }
            settle()
            file.delete()
        }
        picture(android.graphics.Color.BLUE, companion = false)
        picture(android.graphics.Color.GREEN, companion = true)
        val mine = model.originDraft!!.portrait
        val theirs = model.originDraft!!.companion.portrait
        assertNotNull(mine); assertNotNull(theirs); assertNotEquals(mine, theirs)
        // Away from the own figure and back: nothing that was written is lost.
        fun role(from: String, to: String) { tag("role_$from").performScrollTo().performClick(); compose.waitForIdle(); tag("role_$to").performScrollTo().performClick(); compose.waitForIdle() }
        role("INDEPENDENT", "NONE")
        compose.onAllNodesWithTag("companion_form").assertCountEquals(0)
        role("NONE", "INDEPENDENT")
        check()
        tag("companion_form").performScrollTo()
        capture("01-umfeld")
        page("IDENTITY")
        capture("00-identitaet")
        compose.onward("origins_begin", "origins_launch_campaign")
        capture("02-startakte")
        tag("origins_launch_campaign").performClick()
        settle { model.world.value != null }
        val world = model.world.value!!
        assertEquals("Ari Ren", world.player.name)
        assertEquals("Mira Voss", world.peopleById.getValue(Encounters.companion).name)
        assertEquals("Weiblich", world.peopleById.getValue(Encounters.companion).gender)
        assertEquals("sie/ihr", world.peopleById.getValue(Encounters.companion).pronouns)
        assertEquals(31, world.player.age)
        assertEquals(29, world.peopleById.getValue(Encounters.companion).age)
        assertEquals(mine, world.portrait)
        assertEquals(theirs, world.portraits[Encounters.companion])
        assertTrue(Encounters.companion in world.unmet)
        nav("HOLONET")
        for (page in listOf("Chats", "Meldungen", "Nachrichten", "Menschen")) { tag("contacts_$page").performClick(); compose.waitForIdle(); compose.onAllNodesWithText("Mira Voss", substring = true).assertCountEquals(0) }
        nav("PROFILE")
        compose.onAllNodesWithTag("post_position.harbor-hand").assertCountEquals(1)
        nav("MANAGE")
        wait("Register einsehen")
        capture("03-buerger-dienst")
    }

    @Test
    fun jediGeneralFightsARealBattleFromTheCampaign() {
        open("templates", "v1.JEDI_GENERAL")
        text("Name", "Ari Sol")
        compose.onward("origins_begin", "origins_launch_campaign")
        capture("10-general-startakte")
        tag("origins_launch_campaign").performClick()
        val model = vm
        settle { model.world.value != null }
        capture("11-general-heute")
        nav("PROFILE")
        tag("campaign_list").performScrollToNode(hasTestTag("post_position.joint-general"))
        compose.onNodeWithTag("post_position.jedi-knight").assertExists()
        capture("12-general-aemter")
        nav("TODAY")
        press("now_go")
        press("duty_accept")
        press("duty_board")
        press("duty_step")
        fun world() = model.world.value!!
        assertEquals("fleet.first", world().player.aboard?.value)
        assertEquals("system.umbara", world().fleet(EntityId("fleet.first")).voyage!!.legs.last().value)
        var guard = 0
        while (world().battles.none { ascendancy.simulation.WarDesk.concerns(world(), it.attackerFleetIds + it.defenderFleetIds) }) { check(guard++ < 12); press(ahead()) }
        val before = world()
        press("now_go")
        capture("12b-vor-dem-gefecht")
        wait("AKTIVES RAUMGEFECHT")
        capture("13-feindkontakt")
        tag("battle_lead").performScrollTo().performClick()
        settle { model.battle.value != null }
        val hour = world().hour
        tag("battle_balance").assertExists(); wait("Umbara")
        // The real situation first, one touch and it is gone.
        tag("battle_briefing").assertExists(); wait("Aussicht laut Stab")
        tag("briefing_close").performClick(); compose.waitForIdle(); compose.onNodeWithTag("battle_briefing").assertDoesNotExist()
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
        assertTrue(compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT)
        val screen = compose.onNodeWithTag("tactical_screen").fetchSemanticsNode().size
        val console = compose.onNodeWithTag("battle_expand").fetchSemanticsNode().boundsInRoot.top
        assertTrue("$console of ${screen.height}", console > screen.height * 0.7f)
        tag("battle_all").performClick()
        capture("14-auswahl")
        tag("battle_move").performClick()
        compose.onNodeWithTag("battlefield").performTouchInput { click(Offset(width * 0.5f, height * 0.45f)) }
        settle { model.battle.value!!.commands == 1 }
        assertTrue(model.battle.value!!.units.filter { it.commanded && !it.squadron }.all { it.order == TacticalOrderKind.MOVE })
        run(model, 6)
        capture("15-bewegung")
        capture("15a-flug", settled = false)
        tag("battle_attack").performClick()
        tag("battle_expand").performClick()
        capture("15b-schiffsliste")
        tag("unit_ship.cis-shadow").performClick()
        settle { model.battle.value!!.commands == 2 }
        tag("battle_expand").performClick()
        run(model, 12)
        assertTrue(model.battle.value!!.units.any { it.shields < it.shieldsMax })
        // Consecutive moments of the same exchange of fire.
        repeat(4) { step -> run(model, 0, ticks = 2); capture("16-gefecht-$step") }
        // Group orders: behavior, formation and squadrons, one tap away and valid for exactly the chosen units.
        tag("battle_orders").performClick()
        capture("16-befehle")
        val orders = model.battle.value!!.commands
        tag("stance_DISTANCE").performScrollTo().performClick()
        settle { model.battle.value!!.commands == orders + 1 }
        assertTrue(model.battle.value!!.units.filter { it.commanded && !it.squadron }.all { it.stance == Stance.DISTANCE })
        tag("formation_WEDGE").performScrollTo().performClick()
        tag("aim_WEAPONS").performScrollTo().performClick()
        settle { model.battle.value!!.units.filter { it.commanded && !it.squadron }.all { it.aim == AimPoint.WEAPONS } }
        tag("battle_orders").performClick()
        tag("battle_expand").performClick()
        val wing = model.battle.value!!.units.first { it.commanded && it.squadron && it.active }
        tag("battle_none").performClick()
        tag("roster_own").performScrollToNode(hasTestTag("unit_${wing.id.value}"))
        tag("unit_${wing.id.value}").performClick()
        tag("battle_orders").performClick()
        capture("16-staffel")
        tag("order_recall").performScrollTo().performClick()
        settle { model.battle.value!!.unitsById.getValue(wing.id).order == TacticalOrderKind.RECALL }
        tag("battle_none").performClick()
        tag("battle_all").performClick()
        tag("battle_focus").performClick()
        run(model, 1)
        capture("16-gefecht-nah")
        tag("battle_overview").performClick()
        compose.activityRule.scenario.recreate()
        tag("battle_balance").assertExists(); wait("Umbara")
        val reopened = vm
        assertEquals(hour, reopened.world.value!!.hour)
        tag("battle_leave").performClick()
        // Leaving returns to the file the battle was opened from.
        tag("battle_resume").assertExists()
        compose.onNodeWithContentDescription("Zurück").performClick()
        nav("TODAY")
        tag("campaign_list").performScrollToNode(hasText("Angehalten", substring = true))
        click("Gefecht über Umbara")
        tag("battle_resume").performScrollTo().performClick()
        // Turning the device is allowed and changes nothing but the view.
        turn("w915dp-h412dp-land-xxhdpi")
        tag("battle_balance").assertExists(); wait("Umbara")
        capture("16-gefecht-querformat")
        turn("w412dp-h915dp-xxhdpi")
        tag("battle_balance").assertExists(); wait("Umbara")
        tag("battle_fast").performClick()
        compose.waitUntil(120_000) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); reopened.battle.value?.finished == true }
        settle()
        compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodesWithTag("battle_outcome").fetchSemanticsNodes().isNotEmpty() }
        capture("17-ergebnis")
        tag("battle_conclude").performClick()
        settle { reopened.battle.value == null }
        val after = reopened.world.value!!
        assertEquals(1, after.battleReports.size)
        assertTrue(after.battleReports.single().led)
        assertTrue(after.hour > hour)
        assertNotEquals(before.ships, after.ships)
        wait("Gefechtsbericht")
        capture("18-bericht")
        tag("report_weapons_own").performScrollTo().performClick()
        compose.waitForIdle()
        tag("report_weapons_foe").performScrollTo()
        capture("18-bericht-waffen")
    }

    /** Every area a general is offered opens something. Areas without a mandate are no buttons. */
    @Test
    fun generalWithPartnerInCommandFindsEveryArea() {
        open("templates", "v1.JEDI_GENERAL")
        text("Name", "Ari Sol")
        tag("setup_CIRCLE").performClick()
        tag("role_COMMANDER").performScrollTo().performClick()
        compose.waitForIdle()
        text("Vorname", "Mira")
        text("Nachname", "Vale")
        tag("companion_advanced").performScrollTo().performClick()
        compose.waitForIdle()
        // The role has already set all of this. Touching it again must not break it.
        for (choice in listOf("Republik", "Grand Army", "Commander")) exact(choice)
        assertEquals(ServicePosting.DEPUTY, vm.originDraft!!.companion.posting)
        exact(ServicePosting.FORMATION.label)
        capture("20-partner-zuteilung")
        // To the dossier and back again, right after other touches: no tap may get lost.
        repeat(12) {
            exact(ServicePosting.FORMATION.label)
            tag("origins_begin").performClick()
            tag("origins_launch_campaign").assertIsEnabled()
            tag("origins_back").performClick()
        }
        tag("origins_begin").performClick()
        wait("1. Landungsregiment")
        capture("22-partner-startakte")
        compose.breath()
        tag("origins_launch_campaign").performClick()
        val model = vm
        settle { model.world.value != null }
        val start = model.world.value!!
        assertEquals(Encounters.companion, start.formationsById.getValue(EntityId("gar.expedition-1")).commanderId)
        nav("MANAGE")
        capture("23-kommando")
        // Every area with a mandate is at most two taps away and shows its units. None of them is offered twice.
        val register = mapOf("FLEETS" to ("Flotten" to "fleet_card_"), "GROUND" to ("Truppen" to "formation_"), "TRAINING" to ("Truppen" to "school_"),
            "YARDS" to ("Produktion" to "yard_"), "SQUADRONS" to ("Flotten" to "wing_"), "OPERATIONS" to ("Einsätze" to null), "BATTLES" to ("Einsätze" to null))
        for (area in ascendancy.simulation.CommandDesk.entries(start)) {
            val name = area.area.name
            if (area.missing != null) { compose.onAllNodesWithTag("area_$name").assertCountEquals(0); continue }
            val place = register[name]
            if (place == null) {
                tag("campaign_list").performScrollToNode(hasTestTag("area_$name"))
                tag("area_$name").performScrollTo().performClick()
                compose.waitForIdle()
                assertTrue("$name opens nothing", compose.onAllNodesWithTag("area_$name").fetchSemanticsNodes().isEmpty())
                nav2("MANAGE")
            } else {
                compose.onAllNodesWithTag("area_$name").assertCountEquals(0)
                compose.onNode(hasText(place.first) and isSelectable()).performClick()
                if (name == "SQUADRONS") compose.onNode(hasText("Staffeln") and hasClickAction()).performClick()
                compose.waitForIdle()
                place.second?.let { prefix -> tag("campaign_list").performScrollToNode(SemanticsMatcher("tag $prefix") { node ->
                    node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith(prefix) == true }) }
                compose.onNode(hasText("Lage") and isSelectable()).performClick()
                compose.waitForIdle()
            }
        }
        nav("HOLONET")
        tag("contacts_Menschen").performClick(); compose.waitForIdle()
        tag("close_contact").assertIsDisplayed()
        capture("24-kontakte")
        compose.onAllNodesWithText("Akte").onFirst().performClick()
        tag("posting_open").performScrollTo()
        capture("25-partner-akte")
        tag("posting_open").performClick()
        tag("post_to_INDEPENDENT").performClick()
        capture("26-posten-aendern")
        compose.onNode(hasText("Vom Posten entbinden") and hasClickAction() and !hasTestTag("post_to_INDEPENDENT")).performClick()
        settle { model.world.value!!.formationsById.getValue(EntityId("gar.expedition-1")).commanderId == null }
        assertFalse(model.world.value!!.canCommandGround(Encounters.companion, model.world.value!!.formationsById.getValue(EntityId("gar.expedition-1"))))
    }

    @Test fun citizenSeesWorkAndPeopleInsteadOfCommands() = life("CITIZEN", command = false)
    @Test fun padawanSeesTheOrderInsteadOfCommands() = life("PADAWAN", command = false)
    @Test fun supremeCommanderSeesEveryMandate() = life("SUPREME", command = true)

    private fun life(path: String, command: Boolean) {
        open("templates", "v1.$path")
        text("Name", "Ari Sol")
        capture("30-${path.lowercase()}-identitaet")
        compose.onward("origins_begin", "origins_launch_campaign")
        tag("origins_launch_campaign").performClick()
        val model = vm
        settle { model.world.value != null }
        capture("31-${path.lowercase()}-heute")
        // The arrival says what one is and what one answers for.
        assertEquals(if (command) 0 else 1, compose.onAllNodesWithText("Dein Dienst:", substring = true).fetchSemanticsNodes().size)
        nav("MANAGE")
        wait(if (command) "Befehlskette" else "Register einsehen")
        compose.onAllNodesWithTag("command_figures").assertCountEquals(if (command) 1 else 0)
        capture("32-${path.lowercase()}-dienst")
        nav("PROFILE")
        capture("33-${path.lowercase()}-person")
    }

    @Test fun everyStepOfTheOwnStoryIsReachableAndKeepsItsValues() {
        open("own_story")
        text("Name", "Ari Sol")
        tag("identity_more").performScrollTo().performClick(); compose.waitForIdle()
        text("Alter beim Dienstantritt", "34")
        capture("40-eigene-identitaet")
        for (page in listOf("CAREER", "CIRCLE", "RULES", "DOSSIER")) { tag("origins_next_page").performClick(); compose.waitForIdle(); capture("41-eigene-${page.lowercase()}") }
        compose.onAllNodesWithTag("origins_next_page").assertCountEquals(0)
        // Back walks through the pages and never loses the draft.
        repeat(4) { tag("origins_back").performClick(); compose.waitForIdle() }
        assertEquals("34", read("Alter beim Dienstantritt"))
        assertEquals("Ari Sol", read("Name"))
        text("Alter beim Dienstantritt", "12")
        capture("42-eigene-alter-hinweis")
        tag("origins_begin").assertIsNotEnabled()
        tag("age_input_less").assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f))
        tag("setup_RULES").assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f))
    }

    /** Back to the first page of a tab, whether a file or a register is open. */
    private fun nav2(destination: String) {
        if (compose.onAllNodesWithTag("nav_$destination").fetchSemanticsNodes().isEmpty()) compose.onNodeWithContentDescription("Zurück").performClick()
        compose.waitForIdle()
        val overview = compose.onAllNodes(hasText("Lage") and isSelectable())
        if (overview.fetchSemanticsNodes().isNotEmpty()) overview.onFirst().performClick()
        compose.waitForIdle()
    }

    private fun turn(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    private fun run(model: CampaignViewModel, seconds: Int, ticks: Int = 0) {
        val goal = (model.battle.value!!.tick + seconds * TacticalSession.TICKS_PER_SECOND + ticks)
        tag("battle_pause").performClick()
        compose.waitUntil(60_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            model.battle.value!!.let { it.tick >= goal || it.finished }
        }
        // A running battle draws every frame, so there is no idle moment to wait for.
        compose.runOnUiThread { model.playBattle(0) }
        settle()
    }

    private fun open(vararg path: String) {
        compose.waitUntil(20_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val model = vm
        // The register of pictures arrives through the main thread, which nobody drives while only a number is looked at.
        compose.waitUntil(15_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); model.art.count() >= 88 }
        tag("new_campaign").performScrollTo().performClick()
        path.forEach { tag(it).performScrollTo().performClick() }
        compose.waitForIdle()
    }

    private fun settle(done: () -> Boolean = { true }) {
        val model = vm
        try {
            compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy && done() }
        } catch (error: ComposeTimeoutException) {
            val state = model.battle.value?.let { "tick=${it.tick} commands=${it.commands} speed=${model.battleSpeed} ${it.log}" }
            throw AssertionError("busy=${model.busy} notice=${model.notice} battle=$state\n" +
                compose.onAllNodes(isRoot()).onLast().printToString(3), error)
        }
        compose.waitForIdle()
    }

    /** The button that lets the clock run: of the journey, of the assignment or of the day, whichever leads the centre. */
    private fun ahead() = listOf("journey_time", "duty_time", "now_go", "time_jump").first { key -> runCatching { tag("campaign_list").performScrollToNode(hasTestTag(key)) }.isSuccess }

    private fun press(key: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty() }
        tag("campaign_list").performScrollToNode(hasTestTag(key))
        tag(key).performScrollTo().performClick()
        settle()
    }

    private fun nav(destination: String) { tag("nav_$destination").performClick(); compose.waitForIdle() }

    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        compose.waitUntil(15_000) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }

    private fun text(label: String, value: String) { field(label).performTextReplacement(value); compose.waitForIdle() }

    private fun read(label: String) = field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun wait(text: String) = compose.waitUntil(20_000) {
        ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(text: String) {
        wait(text)
        val node = compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    /** A chip by its whole label. The same word can also be part of a card further up. */
    private fun exact(text: String) {
        val node = compose.onAllNodesWithText(text).filter(hasClickAction()).onFirst()
        node.performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        try {
            compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        } catch (error: ComposeTimeoutException) {
            val seen = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.joinToString(" | ")
            throw AssertionError("Missing '$value', draft step ${vm.originDraft?.stepIndex} page ${vm.originDraft?.page} notice ${vm.notice}. On screen: ${seen.take(900)}", error)
        }
        return compose.onNodeWithTag(value)
    }

    private fun capture(name: String, settled: Boolean = true) {
        if (settled) repeat(3) { Thread.sleep(80); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
        val image = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { target ->
                val canvas = Canvas(target)
                root.draw(canvas)
                // Sheets live in a window of their own.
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

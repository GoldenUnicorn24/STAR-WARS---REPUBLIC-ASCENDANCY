package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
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
 * End-to-end RepublicOS 7 UI & QA verification for V0.4.3 features using real user navigation:
 * - Phase 1: Emergency Flight Panel when a fleet's ship has critical drive/hull damage
 * - Phase 3: Military Command section in FleetFile (flagship, hierarchy, core clones, stations/shields, orbital support, quarters, awards)
 * - Phase 5: Automatic canonical NPCs (Obi-Wan, Rex, Ahsoka, Yularen, Padmé, Anakin), Mentoring, voluntary off-duty Personal Interactions, and HoloNet Broadcasts
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class V043FeaturesUiTest {
    private val cleanDb = FreshAppRule()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    @Test
    fun militaryCommandCanonicalNpcsMentoringAndHoloNetWorkInUi() {
        launchJediGeneral()
        val model = vm
        val startWorld = checkNotNull(model.world.value)

        // Phase 5: Canonical NPCs & opening HoloNet broadcast are automatically present in new campaigns
        assertTrue(CanonicalNpcCatalog.ALL_IDS.all { it in startWorld.peopleById })
        assertTrue(startWorld.holoBroadcasts.isNotEmpty())

        // 1. Navigate via MANAGE -> FleetFile -> Military Command section
        val fleet = startWorld.fleets.first { startWorld.canCommand(startWorld.playerId, it) }
        tag("nav_MANAGE").performClick()
        settle()
        compose.onAllNodesWithText(fleet.name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()

        compose.filePage("Verwaltung")
        scrollToTag("military_command_section")
        compose.fleetOffice("CADRE")
        compose.onNodeWithTag("init_core_clones").performScrollTo().performClick()
        settle()
        assertTrue(model.world.value!!.clones.size >= MilitaryCommandCatalog.MIN_CORE_CLONES)

        compose.fleetOffice("LEAD")
        compose.onNodeWithTag("toggle_fleet_hierarchy").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("fleet_hierarchy_editor").assertExists()
        compose.onNodeWithTag("toggle_fleet_hierarchy").performScrollTo().performClick()
        settle()

        compose.fleetOffice("HONOURS"); compose.onNodeWithTag("toggle_grant_award").assertExists()
        compose.fleetOffice("QUARTERS")
        compose.onNodeWithTag("toggle_assign_quarters").performScrollTo().performClick()
        settle()
        scrollToTag("quarters_editor")
        compose.onNodeWithTag("quarters_editor").assertExists()
        capture("v043-02-military-command")
        compose.onNodeWithTag("toggle_assign_quarters").performScrollTo().performClick()
        settle()

        // 2. Return from FleetFile -> open HoloNet -> Menschen -> Obi-Wan Kenobi -> LivingCompanionSection
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
        // Place player on Coruscant so mentoring & off-duty interaction with Obi-Wan are in the same system
        compose.runOnIdle {
            model.desk { w ->
                w.copy(people = w.people.map { p -> if (p.id == w.playerId) p.copy(locationId = EntityId("system.coruscant"), aboard = null) else p })
            }
        }
        // The change is stored in the background. Going on before it is there would open Obi-Wan's file from another system.
        settle { !model.busy && model.world.value!!.player.locationId == EntityId("system.coruscant") }
        tag("nav_HOLONET").performClick()
        settle()
        tag("contacts_Menschen").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextInput("Obi-Wan")
        settle()
        compose.onAllNodesWithText("Obi-Wan Kenobi", substring = true).filter(hasClickAction()).onFirst().performClick()
        settle()

        scrollToTag("living_companion_section")
        compose.onNodeWithTag("run_mentoring").performScrollTo().assertIsEnabled().performClick()
        settle { !model.busy && model.world.value!!.mentoringLog.isNotEmpty() }
        assertEquals(1, model.world.value!!.mentoringLog.size)
        compose.onNodeWithTag("personal_interaction_OFF_DUTY_DINNER").performScrollTo().performClick()
        settle()
        capture("v043-04-kanonische-npcs")

        // 3. Return from PersonFile -> HoloNet -> Nachrichten -> HoloBroadcastsSection
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle()
        tag("contacts_Nachrichten").performClick()
        settle()
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("holo_broadcasts_section"))
        compose.onNodeWithTag("toggle_holo_broadcast").performClick()
        settle()
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("holo_broadcast_composer"))
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("holo_headline"))).performTextInput("Lagebericht Republik")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("holo_body"))).performTextInput("Alle Kernverbände melden Einsatzbereitschaft.")
        compose.onNodeWithTag("confirm_holo_broadcast").performClick()
        settle()
        assertTrue(model.world.value!!.holoBroadcasts.any { it.headline == "Lagebericht Republik" })
        capture("v043-05-holonet-sendungen")
    }

    @Test
    fun emergencyFlightPanelAppearsInUiWhenShipDriveIsDamaged() {
        launchJediGeneral()
        val model = vm
        val w0 = checkNotNull(model.world.value)
        val fleet = w0.fleets.first { w0.canCommand(w0.playerId, it) }
        val firstShip = w0.shipsByFleet[fleet.id].orEmpty().first()

        // Place fleet at Cato Neimoidia (no Republic shipyard, Anhang A case) with critical drive/hull damage
        compose.runOnIdle {
            model.desk { w ->
                w.copy(
                    fleets = w.fleets.map { f -> if (f.id == fleet.id) f.copy(systemId = EntityId("system.cato-neimoidia")) else f },
                    ships = w.ships.map { s ->
                        if (s.id == firstShip.id) s.copy(
                            condition = 12, systems = s.systems.copy(engines = 10, hyperdrive = 10, supply = 60),
                        ) else s
                    },
                )
            }
        }
        settle()
        tag("nav_MANAGE").performClick()
        settle()
        compose.onAllNodesWithText(fleet.name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()
        compose.onAllNodesWithText(firstShip.name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()
        compose.onAllNodesWithText("Notreparatur", substring = true).onFirst().performScrollTo().assertExists()
        capture("v043-01-notfallpanel")
    }


    @Test
    fun anhangAReturnStepShowsBlockedEmergencyPanelUnderReturnAction() {
        launchJediGeneral()
        val model = vm
        tag("now_go").performScrollTo().performClick(); settle { !model.busy && "arrival" in model.world.value!!.service.guide.seen }
        val w0 = checkNotNull(model.world.value)
        val cato = EntityId("system.cato-neimoidia")
        val kuat = EntityId("system.kuat")
        val fleet = w0.fleets.first { w0.canCommand(w0.playerId, it) }
        val fleetShips = w0.shipsByFleet[fleet.id].orEmpty()
        val flagship = fleetShips.first()
        val issuer = w0.people.first { it.factionId == w0.player.factionId && it.id != w0.playerId }.id
        val orgId = fleet.organizationId ?: EntityId("org.first")

        val duty = Duty(
            serial = w0.service.serial,
            kind = DutyKind.STRIKE,
            title = "Blockade brechen · Cato Neimoidia",
            issuer = issuer,
            organization = orgId,
            system = cato,
            control = w0.system(cato).controllerId,
            skill = Skill.TACTICS,
            phase = DutyPhase.ASSIGNED,
            fleet = fleet.id,
            deadline = w0.hour + 300,
            startHour = w0.hour,
            steps = listOf(
                DutyStep(StepKind.READY, "Verband bereit", kuat),
                DutyStep(StepKind.DEPLOY, "Blockade brechen", cato),
                DutyStep(StepKind.HOLD, "Orbit sichern", cato),
                DutyStep(StepKind.RETURN, "Rückkehr nach Kuat", kuat),
            ),
            done = 3,
        )

        compose.runOnIdle {
            model.desk { w ->
                w.copy(
                    account = w.account.copy(balance = Resources(500_965, 500, 500)),
                    people = w.people.map { p ->
                        if (p.id == w.playerId || p.aboard == fleet.id) p.copy(locationId = cato, aboard = fleet.id) else p
                    },
                    fleets = w.fleets.map { f -> if (f.id == fleet.id) f.copy(systemId = cato, voyage = null) else f },
                    ships = w.ships.map { s ->
                        if (s.id == flagship.id) s.copy(
                            condition = 10,
                            systems = s.systems.copy(engines = 12, hyperdrive = 8, weapons = 20, hangar = s.systems.hangar?.let { 5 }, supply = 80),
                        ) else s
                    },
                    squadrons = w.squadrons.map { sq ->
                        if (sq.carrierShipId in fleetShips.map { it.id }) sq.copy(systemId = cato) else sq
                    },
                    service = w.service.copy(active = duty),
                )
            }
        }
        settle { !vm.busy && vm.world.value?.service?.active?.title == "Blockade brechen · Cato Neimoidia" }

        // Navigate to TODAY tab where the active duty card renders "Rückreise antreten"
        tag("nav_TODAY").performClick()
        settle()

        // Verify "Rückreise antreten" and directly below it the EmergencyFlightPanel with concrete blockers & options
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("duty_step"))
        compose.onNodeWithTag("duty_step").assertExists()
        compose.onNodeWithText("Rückreise antreten", substring = true).assertExists()

        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("emergency_flight_panel"))
        compose.onNodeWithTag("emergency_flight_panel").assertExists()
        compose.onNodeWithText("RÜCKREISE BLOCKIERT", substring = true).assertExists()
        compose.onNodeWithText("Hülle 10 % (Mindestens 15 %)", substring = true).assertExists()
        compose.onNodeWithText("Antrieb 12 % (Mindestens 20 %)", substring = true).assertExists()
        compose.onNodeWithText("Hyperantrieb 8 % (Mindestens 20 %)", substring = true).assertExists()
        compose.onAllNodesWithText("Bordtechniker-Notreparatur", substring = true).onFirst().assertExists()
        capture("v043-01b-rueckreise-blockiert-dienst")
    }

    private fun launchJediGeneral() {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        tag("new_campaign").performScrollTo().performClick()
        tag("templates").performScrollTo().performClick()
        tag("v1.JEDI_GENERAL").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasText("Name")).performScrollTo().performTextInput("Leon Stark")
        compose.waitForIdle()
        compose.onward("origins_begin", "origins_launch_campaign")
        tag("origins_launch_campaign").performClick()
        settle { vm.world.value != null }
    }

    private fun settle(until: () -> Boolean = { !vm.busy }) {
        compose.waitUntil(20_000) {
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            until()
        }
        compose.waitForIdle()
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(value)
    }

    private fun scrollToTag(value: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        runCatching { compose.onNodeWithTag(value).performScrollTo() }
        compose.waitForIdle()
    }

    private fun capture(name: String) {
        repeat(3) { Thread.sleep(80); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.4.3").canonicalFile.apply { mkdirs() }
        val image = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { target ->
                root.draw(Canvas(target))
            }
        }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

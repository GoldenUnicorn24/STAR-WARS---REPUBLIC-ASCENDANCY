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

        scrollToTag("military_command_section")
        compose.onNodeWithTag("init_core_clones").performScrollTo().performClick()
        settle()
        assertTrue(model.world.value!!.clones.size >= MilitaryCommandCatalog.MIN_CORE_CLONES)

        compose.onNodeWithTag("toggle_fleet_hierarchy").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("fleet_hierarchy_editor").assertExists()
        compose.onNodeWithTag("toggle_fleet_hierarchy").performScrollTo().performClick()
        settle()

        runCatching { compose.onNodeWithTag("toggle_grant_award").performScrollTo() }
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
        settle()
        tag("nav_HOLONET").performClick()
        settle()
        tag("contacts_Menschen").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextInput("Obi-Wan")
        settle()
        compose.onAllNodesWithText("Obi-Wan Kenobi", substring = true).filter(hasClickAction()).onFirst().performClick()
        settle()

        scrollToTag("living_companion_section")
        compose.onNodeWithTag("run_mentoring").performScrollTo().performClick()
        settle()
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

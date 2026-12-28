package ascendancy.app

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
import java.util.concurrent.TimeUnit

/**
 * Auftrag 5.2 through the native RepublicOS 7 surface, reached by real navigation
 * (MANAGE -> Flottenakte -> Militärkommando): wish name, designation, motto, emblem, specialization,
 * real core members, rename, reassign and merge. Checks the saved world, not only the engine order.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class V0431TaskForceUiTest {
    private val cleanDb = FreshAppRule()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private val world get() = checkNotNull(vm.world.value)
    private fun active() = world.taskForces.filter { it.status != TaskForceStatus.DISSOLVED && it.factionId == world.player.factionId }

    @Test
    fun playerChoosesNameAndEmblemRenamesAssignsAndMergesTaskForces() {
        launchJediGeneral()
        val fleets = world.fleets.filter { world.canCommand(world.playerId, it) }
        val fleetA = fleets.first()
        openFleetFile(fleetA.name)
        compose.filePage("Verwaltung")
        scrollToTag("military_command_section")
        compose.fleetOffice("CADRE")
        tap("init_core_clones")
        settle { world.clones.isNotEmpty() }
        compose.fleetOffice("FORCE")
        val clones = world.clones.filter { it.factionId == world.player.factionId }

        // Create with a wish name, designation, motto, chosen emblem, specialization and one real clone.
        tap("create_taskforce")
        scrollToTag("taskforce_create_form")
        compose.onNodeWithTag("tf_create_submit").assertIsNotEnabled()
        type("tf_create_name", "Speerspitze Kuat")
        type("tf_create_designation", "TF-7")
        type("tf_create_motto", "Durchbruch ohne Zögern")
        clickText("Sternenlanze")
        clickText("Aufklärung")
        tap("tf_create_member_${clones[0].id.value}")
        scrollToTag("tf_create_submit")
        tap("tf_create_submit")
        val first = active().single { it.name == "Speerspitze Kuat" }
        assertEquals("TF-7", first.designation)
        assertEquals("Durchbruch ohne Zögern", first.motto)
        assertEquals(TaskForceEmblem.STAR_LANCE, first.emblem)
        assertEquals(TaskForceSpecialization.RECON, first.specialization)
        assertEquals(listOf(clones[0].id), first.coreMemberIds)
        assertTrue(fleetA.id in first.fleetIds)
        val key = first.id.value
        scrollToTag("taskforce_card_$key")
        compose.onNodeWithText("Noch kein Kernpersonal zugeteilt").assertDoesNotExist()

        // A name that is too short is refused before sending.
        tap("tf_rename_open_$key")
        scrollToTag("tf_rename_editor_$key")
        field("tf_rename_${key}_name").performTextReplacement("X")
        compose.waitForIdle()
        compose.onNodeWithTag("tf_rename_submit_$key").assertIsNotEnabled()
        compose.onNodeWithTag("tf_rename_problem_$key").assertExists()

        // Rename with new designation, motto and emblem.
        field("tf_rename_${key}_name").performTextReplacement("Wölfe von Christophsis")
        field("tf_rename_${key}_designation").performTextReplacement("TF-W")
        field("tf_rename_${key}_motto").performTextReplacement("Im Rudel stark")
        compose.waitForIdle()
        clickText("Wolfsrudel")
        tap("tf_rename_submit_$key")
        settle { active().single { it.id == first.id }.name == "Wölfe von Christophsis" }
        val renamed = active().single { it.id == first.id }
        assertEquals("TF-W", renamed.designation)
        assertEquals("Im Rudel stark", renamed.motto)
        assertEquals(TaskForceEmblem.WOLF_PACK, renamed.emblem)
        assertEquals(first.id, renamed.id)

        // Assign: add a second real core member and an own ground formation.
        tap("tf_assign_open_$key")
        scrollToTag("tf_assign_editor_$key")
        tap("tf_assign_member_${key}_${clones[1].id.value}")
        val formation = world.groundFormations.firstOrNull { it.factionId == world.player.factionId }
        if (formation != null) tap("tf_assign_formation_${key}_${formation.id.value}")
        tap("tf_assign_submit_$key")
        settle { active().single { it.id == first.id }.coreMemberIds.size == 2 }
        val assigned = active().single { it.id == first.id }
        assertEquals(setOf(clones[0].id, clones[1].id), assigned.coreMemberIds.toSet())
        if (formation != null) assertEquals(listOf(formation.id), assigned.formationIds)

        // Only one fleet is under the player's command, so the second task force is founded from the same file without it.
        tap("create_taskforce")
        scrollToTag("taskforce_create_form")
        compose.onNodeWithTag("tf_create_include_fleet").assertDoesNotExist()
        type("tf_create_name", "Nachhut B")
        clickText("Zitadellenturm")
        tap("tf_create_submit")
        settle { active().any { it.name == "Nachhut B" } }
        val second = active().single { it.name == "Nachhut B" }
        assertEquals(TaskForceEmblem.CITADEL_TOWER, second.emblem)
        assertTrue(second.fleetIds.isEmpty())
        val secondKey = second.id.value
        tap("tf_merge_open_$secondKey")
        scrollToTag("tf_merge_editor_$secondKey")
        tap("tf_merge_target_${secondKey}_$key")
        tap("tf_merge_submit_$secondKey")
        settle { world.taskForces.single { it.id == second.id }.status == TaskForceStatus.DISSOLVED }
        val merged = active().single { it.id == first.id }
        assertTrue(fleetA.id in merged.fleetIds)
        assertEquals(setOf(clones[0].id, clones[1].id), merged.coreMemberIds.toSet())
        assertEquals(1, active().size)
    }

    @Test
    fun engineRefusalIsShownInTheTaskForceSection() {
        launchJediGeneral()
        val fleet = world.fleets.first { world.canCommand(world.playerId, it) }
        openFleetFile(fleet.name)
        compose.filePage("Verwaltung")
        scrollToTag("military_command_section")
        compose.fleetOffice("CADRE")
        tap("init_core_clones")
        settle { world.clones.isNotEmpty() }
        compose.fleetOffice("FORCE")
        tap("create_taskforce")
        type("tf_create_name", "Doppelname")
        tap("tf_create_submit")
        settle { active().any { it.name == "Doppelname" } }
        // Same fleet cannot be attached twice: the next create form no longer offers it.
        tap("create_taskforce")
        scrollToTag("taskforce_create_form")
        compose.onNodeWithTag("tf_create_include_fleet").assertDoesNotExist()
        compose.onNodeWithText("gehört bereits zu einem Einsatzverband", substring = true).assertExists()
        // The engine refuses a stale assignment (a clone that already belongs to the first task force).
        // The refusal must be visible in the section as "Abgelehnt: …", not only in the notice.
        type("tf_create_name", "Zweiter Verband")
        tap("tf_create_submit")
        settle { active().any { it.name == "Zweiter Verband" } }
        val first = active().single { it.name == "Doppelname" }
        val second = active().single { it.name == "Zweiter Verband" }
        val clone = world.clones.first { it.factionId == world.player.factionId }
        vm.submit { id, actor -> MilitaryCommandOrder.ReassignTaskForce(id, actor, first.id, coreMemberIds = listOf(clone.id)) }
        settle { clone.id in active().single { it.id == first.id }.coreMemberIds }
        compose.onNodeWithTag("taskforce_refusal").assertDoesNotExist()
        vm.submit { id, actor -> MilitaryCommandOrder.ReassignTaskForce(id, actor, second.id, coreMemberIds = listOf(clone.id)) }
        settle { compose.onAllNodesWithTag("taskforce_refusal").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("taskforce_refusal").performScrollTo()
        compose.onNodeWithText("Abgelehnt:", substring = true).assertExists()
        assertTrue(active().single { it.id == second.id }.coreMemberIds.isEmpty())

        // Engine refuses a core member outside clone cadre and formation commanders.
        val tf = active().single { it.name == "Doppelname" }
        val eligible = MilitaryCommandDesk.eligibleCoreMembers(world, world.player.factionId)
        val civilian = world.people.first { p -> p.factionId == world.player.factionId && p.id !in eligible }
        val result = Simulation.dispatch(world, MilitaryCommandOrder.ReassignTaskForce(EntityId("cmd.ui-bad-member"), world.playerId, tf.id, coreMemberIds = listOf(civilian.id)))
        assertTrue(result is OrderResult.Refused)
    }

    private fun openFleetFile(name: String) {
        tag("nav_MANAGE").performClick()
        settle()
        openFleetByName(name)
    }

    private fun openFleetByName(name: String) {
        compose.onAllNodesWithText(name, substring = true).filter(hasClickAction()).onFirst().performScrollTo().performClick()
        settle()
    }

    private fun field(tag: String) = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)

    private fun type(tag: String, text: String) {
        scrollToTag(tag)
        field(tag).performTextReplacement(text)
        compose.waitForIdle()
    }

    private fun clickText(text: String) {
        compose.onAllNodesWithText(text).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        scrollToTag(tag)
        // A real pointer click, exactly as a finger tap. No semantics action.
        compose.onNodeWithTag(tag).performClick()
        settle()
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
}

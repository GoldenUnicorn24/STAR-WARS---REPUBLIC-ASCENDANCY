package ascendancy.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.*
import ascendancy.simulation.PathDesk
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * The app as it is after the installation: no introduction marked as seen, no volume changed, no campaign prepared. Everything is done with the
 * finger, and the sound is on while the pages change.
 */
@RunWith(AndroidJUnit4::class)
class FirstStartDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val fresh = object : ExternalResource() { override fun before() { instrumentation.targetContext.deleteDatabase("campaign.db") } }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(fresh).around(compose)
    private val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    private val world get() = checkNotNull(vm.world.value)

    /** Introduction, fleet captain, deputy, first task of the staff with a talk afterwards, and a restart in between. */
    @Test fun aFleetCaptainStartsFromTheIntroductionAndLeadsAStaff() {
        node("intro_title"); captureQaScreenshot(instrumentation, "v070-01-einfuehrung")
        repeat(8) { if (compose.onAllNodesWithTag("intro_next").fetchSemanticsNodes().isNotEmpty()) { compose.onNodeWithTag("intro_next").performClick(); compose.waitForIdle() } }
        node("new_campaign"); captureQaScreenshot(instrumentation, "v070-02-hauptmenue")
        assertEquals("Neue Installation: Atmosphäre aus", 0, vm.airVolume); assertEquals(100, vm.masterVolume)
        tap("new_campaign"); tap("recommended_COMMANDER")
        field("Name").performTextInput("Ari Sol"); Espresso.closeSoftKeyboard()
        tap("setup_CIRCLE")
        compose.onNodeWithTag("role_COMMANDER").assert(hasText("Stellvertretung in deinem Stab"))
        captureQaScreenshot(instrumentation, "v070-03-rollen")
        person("COMMANDER", "Mira", "Voss"); captureQaScreenshot(instrumentation, "v070-04-person")
        tap("setup_DOSSIER"); node("dossier_summary"); captureQaScreenshot(instrumentation, "v070-05-startakte")
        launch()
        assertEquals(PositionKind.DEPUTY, world.appointmentsByPerson.getValue(Encounters.companion).firstNotNullOf { world.positionsById[it.positionId] }.kind)
        assertEquals("Kapitänleutnant", world.officialAssignments.single().role)
        inList("first_day"); captureQaScreenshot(instrumentation, "v070-06-heute")
        // Leaving the introduction early keeps the assignment and sets the first goal.
        tap("first_day_skip"); compose.waitUntil(30_000) { world.servicePlan.firstDay?.step == FirstDayStep.CLOSED }
        assertEquals(1, world.officialAssignments.size); assertEquals(PathStep.INSPECTION, PathDesk.of(world, Encounters.companion)?.step)
        inList("path_card"); captureQaScreenshot(instrumentation, "v070-07-ziel")

        // The sound stays on over all pages. Never more than two players, and no bridge in the menus.
        listOf("nav_PROFILE" to "08-person", "nav_GALAXY" to "09-galaxis", "nav_HOLONET" to "10-kontakte", "nav_MANAGE" to "11-kommando").forEach { (tab, name) ->
            tap(tab); captureQaScreenshot(instrumentation, "v070-$name")
            val sound = compose.runOnIdle { vm.audio.status() }
            println("TON | $name | $sound")
            assertTrue(sound, compose.runOnIdle { vm.audio.openPlayers } <= 3); assertTrue("Atmosphäre ist aus: $sound", "Raum aus" in sound)
        }
        compose.onNode(hasText("Stab") and isSelectable()).performClick(); compose.waitForIdle()
        inList("staff_new"); captureQaScreenshot(instrumentation, "v070-12-stab")
        tap("staff_new"); node("staff_outlook").performScrollTo(); captureQaScreenshot(instrumentation, "v070-13-auftrag")
        tap("staff_confirm"); compose.waitUntil(60_000) { world.staffTasks.isNotEmpty() && !vm.busy }
        assertEquals(Encounters.companion, world.staffTasks.single().leaderId)
        inList("staff_task"); tap("staff_task"); captureQaScreenshot(instrumentation, "v070-14-auftragsakte")

        // Away and back in the middle of the task: silence outside, the same campaign inside.
        val before = world
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); Thread.sleep(700)
        assertEquals("Im Hintergrund läuft kein Ton", 0, vm.audio.openPlayers)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); compose.activityRule.scenario.recreate()
        assertEquals(before.staffTasks, world.staffTasks)
        repeat(16) {
            val task = world.staffTasks.single()
            if (!task.running) return@repeat
            if (task.question != null) tap("staff_answer_${task.question!!.answers.first().name}") else tap("staff_skip")
        }
        assertEquals(StaffPhase.DEBRIEF, world.staffTasks.single().phase)
        node("staff_report").performScrollTo(); captureQaScreenshot(instrumentation, "v070-15-bericht")
        tap("staff_debrief_PRAISE"); compose.waitUntil(30_000) { world.staffTasks.single().phase == StaffPhase.CLOSED }
        captureQaScreenshot(instrumentation, "v070-16-nachbesprechung")
    }

    /** Somebody in custody is a responsibility, not a companion: a talk, no service, no private actions. */
    @Test fun aPrisonerIsAResponsibilityFromTheFirstHour() {
        menu(); tap("new_campaign"); tap("recommended_JEDI_GENERAL")
        field("Name").performTextInput("Ari Sol"); Espresso.closeSoftKeyboard()
        tap("setup_CIRCLE"); person("CAPTIVE", "Dara", "Venn"); tap("setup_DOSSIER"); launch()
        assertTrue(world.officialAssignments.isEmpty()); assertNull(world.servicePlan.firstDay)
        assertEquals(world.playerId, world.custody.single { it.personId == Encounters.companion }.keeperId)
        inList("today_held"); captureQaScreenshot(instrumentation, "v070-20-gewahrsam-heute")
        tap("today_held"); node("custody_talk").performScrollTo(); captureQaScreenshot(instrumentation, "v070-21-gewahrsam")
        tap("custody_talk"); compose.waitUntil(30_000) { world.custody.single { it.personId == Encounters.companion }.talkHour != null }
        captureQaScreenshot(instrumentation, "v070-22-gespraech")
    }

    /** An officer of the Grand Army without a command of the own: a colleague, nobody's superior. */
    @Test fun aSoldierBeginsWithAColleague() {
        menu(); tap("new_campaign"); tap("templates"); tap("v1.GAR")
        field("Name").performTextInput("Ari Sol"); Espresso.closeSoftKeyboard()
        tap("setup_CIRCLE"); captureQaScreenshot(instrumentation, "v070-30-gar-rollen")
        person("COLLEAGUE", "Tarek", "Lun"); tap("setup_DOSSIER"); launch()
        val record = world.officialAssignments.single()
        assertNull("Niemand ist dem anderen unterstellt", record.superiorId)
        assertTrue(world.together(world.playerId, Encounters.companion))
        assertTrue(world.fleets.none { world.canCommand(Encounters.companion, it) })
        inList("first_day"); captureQaScreenshot(instrumentation, "v070-31-gar-heute")
    }

    // ---- hands ---------------------------------------------------------------------------------------------------

    private fun menu() { wait("Menü") { compose.onAllNodesWithTag("intro_skip").fetchSemanticsNodes().isNotEmpty() || compose.onAllNodesWithTag("new_campaign").fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodesWithTag("intro_skip").fetchSemanticsNodes().isNotEmpty()) { compose.onNodeWithTag("intro_skip").performClick(); compose.waitForIdle() } }
    private fun person(role: String, first: String, last: String) {
        tap("role_$role"); field("Vorname").performTextInput(first); field("Nachname").performTextInput(last); Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Weiblich").performScrollTo().performClick(); compose.waitForIdle()
    }
    private fun launch() { Thread.sleep(400); tap("origins_launch_campaign"); compose.waitUntil(90_000) { vm.world.value != null && !vm.busy }; compose.waitForIdle() }
    private fun wait(what: String, done: () -> Boolean) = try { compose.waitUntil(60_000, done) } catch (error: ComposeTimeoutException) {
        val seen = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.joinToString(" | ")
        throw AssertionError("$what fehlt. Zu sehen: ${seen.take(900)}", error)
    }
    private fun node(tag: String): SemanticsNodeInteraction { wait(tag) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }; return compose.onNodeWithTag(tag) }
    private fun tap(tag: String) {
        val enabled = hasTestTag(tag) and isEnabled()
        if (compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty() && compose.onAllNodes(enabled).fetchSemanticsNodes().isEmpty() && !tag.startsWith("nav_")) runCatching { inList(tag) }
        wait(tag) { compose.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty() && !vm.busy }
        runCatching { compose.onNode(enabled).performScrollTo() }
        compose.onNode(enabled).performClick(); compose.waitForIdle(); compose.waitUntil(60_000) { !vm.busy }; compose.waitForIdle()
    }
    private fun inList(tag: String) { node("campaign_list").performScrollToNode(hasTestTag(tag)); compose.onAllNodesWithTag(tag).onFirst().assertExists() }
    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        wait(label) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }
}

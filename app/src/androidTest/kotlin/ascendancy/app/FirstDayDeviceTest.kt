package ascendancy.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * The way a player goes: from the empty app through the role card into the campaign, over the opening day and through a reload.
 * Nothing is seeded. The only preference that is written says that the introduction was seen, and the sound is off.
 */
@RunWith(AndroidJUnit4::class)
class FirstDayDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val cleanDb = object : ExternalResource() {
        override fun before() {
            instrumentation.targetContext.deleteDatabase("campaign.db")
            runBlocking { CampaignRepository(instrumentation.targetContext).apply { writePreference("intro", "done"); writePreference("masterVolume", "0"); close() } }
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)
    /** Survives a new activity, so one look is enough. */
    private val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    private val world get() = checkNotNull(vm.world.value)

    @Test fun theCouncilEntrustsAPadawanAndTheFirstLessonIsHeld() {
        create("PADAWAN", "Lina", "Vale", age = "17", shots = "padawan")
        assertEquals("Jedi-Rat", world.officialAssignments.single().assigningInstitution)
        val mentorship = world.mentorRelationships.single()
        assertEquals(world.playerId, mentorship.mentorId); assertEquals(Encounters.companion, mentorship.studentId); assertEquals(MentorStatus.ACTIVE, mentorship.status)
        tap("first_day_facts"); text("first_day_notice", "Der Jedi-Rat hat Lina Vale Eurer Ausbildung anvertraut")
        playTheDay("padawan")
        // The lesson went through the training plan, or it is honestly noted as failed.
        val lesson = world.servicePlan.dates.single { it.kind == ServiceDateKind.LESSON }
        assertEquals(if (lesson.state == ServiceDateState.FAILURE) 0 else 1, world.mentorRelationships.single().plan.sumOf { it.completedSessions })
        reloadAndCompare()
    }

    @Test fun aCommanderReportsForDutyAndServesUnderThePlayer() {
        create("COMMANDER", "Mira", "Voss", age = null, shots = "commander")
        val record = world.officialAssignments.single()
        val post = checkNotNull(ServicePosts.current(world, Encounters.companion))
        assertEquals(PositionKind.DEPUTY, post.kind); assertEquals(world.playerId, record.superiorId)
        val fleet = world.fleets.first { world.canCommand(world.playerId, it) }
        assertTrue(world.canCommand(Encounters.companion, fleet))
        tap("first_day_facts"); text("first_day_notice", "Mira Voss")
        playTheDay("commander")
        tap("nav_MANAGE")
        inList("official_assignment")
        captureQaScreenshot(instrumentation, "v060-commander-08-kommando")
        reloadAndCompare()
    }

    private fun create(role: String, first: String, last: String, age: String?, shots: String) {
        tap("new_campaign")
        captureQaScreenshot(instrumentation, "v060-$shots-01-neues-spiel")
        tap("recommended_JEDI_GENERAL")
        field("Name").performTextInput("Ari Sol"); Espresso.closeSoftKeyboard()
        tap("setup_CIRCLE")
        captureQaScreenshot(instrumentation, "v060-$shots-02-rollen")
        tap("role_$role")
        field("Vorname").performTextInput(first)
        field("Nachname").performTextInput(last); Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Weiblich").performScrollTo().performClick()
        if (age != null) { node("companion_age").performScrollTo().performTextReplacement(age); Espresso.closeSoftKeyboard() }
        captureQaScreenshot(instrumentation, "v060-$shots-03-person")
        fingers()
        val draft = checkNotNull(vm.originDraft)
        assertEquals("$first $last", draft.companion.name); assertEquals("Weiblich", draft.companion.gender)
        age?.let { assertEquals(it.toInt(), draft.companion.age) }
        tap("setup_DOSSIER")
        node("dossier_assignment").performScrollTo().assertIsDisplayed()
        captureQaScreenshot(instrumentation, "v060-$shots-04-startakte")
        Thread.sleep(400)
        tap("origins_launch_campaign")
        compose.waitUntil(90_000) { vm.world.value != null && !vm.busy }
        assertEquals(0L, world.hour); assertEquals(0, vm.speed)
        assertTrue(world.together(world.playerId, Encounters.companion))
        assertEquals("genau eine Erstmeldung", 1, world.chronicle.recent.count { it.triggerId == world.officialAssignments.single().id })
    }

    private fun playTheDay(shots: String) {
        inList("first_day")
        fingers()
        captureQaScreenshot(instrumentation, "v060-$shots-05-zuteilung")
        tap("first_day_next")
        tap("welcome_WARM")
        assertEquals(Welcome.WARM, world.servicePlan.firstDay?.welcome)
        captureQaScreenshot(instrumentation, "v060-$shots-06-erster-dienst")
        tap("first_duty_0")
        // Something else may call in between. Then the way to the duty is simply pressed again.
        repeat(6) { if (world.servicePlan.firstDay?.step == FirstDayStep.SERVICE) tap("first_day_go") }
        node("first_day_result")
        assertTrue(world.servicePlan.dates.single().let { !it.state.open && !it.report.isNullOrBlank() })
        captureQaScreenshot(instrumentation, "v060-$shots-07-bilanz")
        tap("first_day_close")
        assertEquals(FirstDayStep.CLOSED, world.servicePlan.firstDay?.step)
        assertTrue(compose.onAllNodesWithTag("first_day").fetchSemanticsNodes().isEmpty())
    }

    /** Saved, started anew, loaded: the same campaign, and nobody is announced a second time. */
    private fun reloadAndCompare() {
        val before = world
        compose.runOnIdle { vm.save("Tag 1") {} }
        compose.waitUntil(60_000) { !vm.busy && vm.slots.any { it.name == "Tag 1" } }
        compose.activityRule.scenario.recreate()
        val slot = vm.slots.first { it.name == "Tag 1" }
        compose.runOnIdle { vm.restore(slot) {} }
        compose.waitUntil(60_000) { !vm.busy }
        assertEquals(before.officialAssignments, world.officialAssignments); assertEquals(before.servicePlan, world.servicePlan)
        assertEquals(before.mentorRelationships, world.mentorRelationships); assertEquals(before.chats, world.chats)
        assertEquals(1, world.chronicle.recent.count { it.triggerId == world.officialAssignments.single().id })
        tap("nav_PROFILE")
        inList("official_assignment")
        assertTrue(compose.onAllNodesWithTag("first_day").fetchSemanticsNodes().isEmpty())
    }

    // ---- hands ---------------------------------------------------------------------------------------------------

    private fun wait(what: String, done: () -> Boolean) = try { compose.waitUntil(60_000, done) } catch (error: ComposeTimeoutException) {
        val seen = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }.joinToString(" | ")
        throw AssertionError("$what fehlt. Zu sehen: ${seen.take(900)}", error)
    }

    private fun node(tag: String): SemanticsNodeInteraction { wait(tag) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }; return compose.onNodeWithTag(tag) }

    private fun tap(tag: String) {
        val enabled = hasTestTag(tag) and isEnabled()
        val lists = compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty()
        if (lists && compose.onAllNodes(enabled).fetchSemanticsNodes().isEmpty() && !tag.startsWith("nav_")) runCatching { inList(tag) }
        wait(tag) { compose.onAllNodes(enabled).fetchSemanticsNodes().isNotEmpty() && !vm.busy }
        runCatching { compose.onNode(enabled).performScrollTo() }
        compose.onNode(enabled).performClick()
        compose.waitForIdle()
        compose.waitUntil(60_000) { !vm.busy }
        compose.waitForIdle()
    }

    /** Everything that can be pressed on this page is large enough for a finger. */
    private fun fingers() {
        val small = compose.onAllNodes(hasClickAction() and !hasSetTextAction()).fetchSemanticsNodes().filter { it.touchBoundsInRoot.height > 0 }
            .filter { with(compose.density) { it.touchBoundsInRoot.height.toDp().value } < 47.5f && it.boundsInRoot.height == it.size.height.toFloat() }
        assertTrue("Zu kleine Ziele: ${small.map { it.config }}", small.isEmpty())
    }

    private fun inList(tag: String) {
        node("campaign_list").performScrollToNode(hasTestTag(tag))
        compose.onAllNodesWithTag(tag).onFirst().assertExists()
    }

    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        wait(label) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }

    private fun text(tag: String, part: String) {
        inList(tag)
        val shown = compose.onNodeWithTag(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ").orEmpty()
        assertTrue(shown, part in shown)
    }
}

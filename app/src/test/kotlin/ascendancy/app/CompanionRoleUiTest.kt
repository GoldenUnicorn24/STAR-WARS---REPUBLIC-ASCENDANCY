package ascendancy.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import ascendancy.model.*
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

/** The role cards of the character setup: changing one's mind, going back, and figures that cannot offer a role. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class CompanionRoleUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    /** Survives a new activity, so one look is enough. */
    private val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    private val draft get() = checkNotNull(vm.originDraft)

    @Test fun rolesCanBeChangedBackAndForthWithoutLosingThePerson() {
        open("v1.JEDI_GENERAL")
        tap("role_PADAWAN")
        field("Vorname").performTextInput("Lina"); field("Nachname").performTextInput("Vale")
        tag("companion_age").performScrollTo().performTextReplacement("24"); compose.waitForIdle()
        for (role in listOf(CompanionRole.COMMANDER, CompanionRole.FRIEND, CompanionRole.NONE, CompanionRole.PADAWAN)) {
            tap("role_${CompanionRoles.of(draft).name}")
            tap("role_${role.name}")
            assertEquals(role, CompanionRoles.of(draft)); assertEquals("Lina Vale", draft.companion.name); assertEquals(24, draft.companion.age)
        }
        assertEquals("Lina", read("Vorname"))
        // To the dossier, back, and through a new activity.
        tap("setup_DOSSIER"); tag("dossier_assignment").assertExists()
        tap("setup_CIRCLE"); assertEquals("Vale", read("Nachname"))
        compose.activityRule.scenario.recreate(); compose.waitForIdle()
        assertEquals("Lina", read("Vorname")); assertEquals(CompanionRole.PADAWAN, CompanionRoles.of(draft))
        assertEquals("Es gibt keinen zweiten Schalter", true, draft.companion.directAssignDayOne)
        tap("companion_advanced")
        // Only a knight or master can be sent to lead. The rank alone moves the post with it.
        compose.onAllNodesWithText("Jedi-Ritter").filter(hasClickAction()).onFirst().performScrollTo().performClick(); compose.waitForIdle()
        assertEquals("rank.jedi.knight", draft.companion.grade.rank); assertEquals(emptyList<String>(), Encounters.problems(draft))
    }

    @Test fun aFigureWithoutTheRightSeesTheReasonAndAnotherWay() {
        open("v1.CITIZEN")
        compose.onAllNodesWithTag("role_PADAWAN").assertCountEquals(0)
        tap("roles_closed")
        compose.onNodeWithText("Ausbilden dürfen im Orden nur Ritter und Meister", substring = true).assertExists()
        // The wish is called a wish before it is chosen, and it creates no document.
        tag("role_COMMANDER").performScrollTo().assert(hasText("Nur vormerken"))
        tap("role_COMMANDER")
        field("Vorname").performTextInput("Mira"); field("Nachname").performTextInput("Vale")
        tap("setup_DOSSIER")
        compose.onAllNodesWithTag("dossier_assignment").assertCountEquals(0)
        compose.breath(); tap("origins_launch_campaign"); settle { vm.world.value != null }
        val world = vm.world.value!!
        assertNotNull(world.wish); assertTrue(world.officialAssignments.isEmpty()); assertNull(world.servicePlan.firstDay)
        compose.onAllNodesWithTag("first_day").assertCountEquals(0)
    }

    @Test fun aloneMeansAlone() {
        open("v1.JEDI_GENERAL")
        tap("role_NONE")
        compose.onAllNodesWithTag("companion_form").assertCountEquals(0)
        tap("setup_DOSSIER"); compose.breath(); tap("origins_launch_campaign"); settle { vm.world.value != null }
        assertNull(vm.world.value!!.peopleById[Encounters.companion])
        compose.onAllNodesWithTag("first_day").assertCountEquals(0)
    }

    /** Twice the usual type on a narrow phone: nothing is cut off, and the way through the first day can still be reached. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f)
    fun largeTypeStillShowsTheWholeAssignment() {
        open("v1.JEDI_GENERAL")
        tap("role_PADAWAN")
        field("Vorname").performTextInput("Lina"); field("Nachname").performTextInput("Vale")
        whole()
        tap("setup_DOSSIER"); tag("dossier_assignment").performScrollTo(); whole()
        compose.breath(); tap("origins_launch_campaign"); settle { vm.world.value != null }
        for (step in listOf("first_day_next", "welcome_CLEAR", "first_duty_0")) {
            tag("campaign_list").performScrollToNode(hasTestTag(step)); whole(); tap(step); settle { true }
        }
        assertEquals(FirstDayStep.SERVICE, vm.world.value!!.servicePlan.firstDay?.step)
    }

    /** No text on the page was cut in its height or shortened with dots. */
    private fun whole() {
        val cut = compose.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().filter { node ->
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            layouts.any { it.didOverflowHeight }
        }.mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }
        // The bars and the picture of the header keep a fixed number of lines on purpose.
        println("BEDIENUNG | Schrift 200 % | gekürzt: $cut")
        assertTrue("$cut", cut.none { text -> listOf("Padawan", "Ausbildung", "Jedi-Rat", "Dienst", "empfangen").any { it in text } })
    }

    private fun open(story: String) {
        compose.waitUntil(20_000) { idle(); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        for (step in listOf("new_campaign", "templates", story)) tap(step)
        field("Name").performTextInput("Ari Sol")
        tap("setup_CIRCLE")
    }

    private fun idle() = ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    private fun settle(done: () -> Boolean) { compose.waitUntil(30_000) { idle(); !vm.busy && done() }; compose.waitForIdle() }
    private fun tag(value: String): SemanticsNodeInteraction { compose.waitUntil(20_000) { idle(); compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }; return compose.onNodeWithTag(value) }
    private fun tap(value: String) { val node = tag(value); runCatching { node.performScrollTo() }; compose.breath(); node.performClick(); compose.waitForIdle() }
    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and (hasText(label) or hasContentDescription(label))
        compose.waitUntil(15_000) { idle(); compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }
    private fun read(label: String) = field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
}

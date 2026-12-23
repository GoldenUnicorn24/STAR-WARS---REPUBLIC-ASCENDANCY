package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** Walks through the new pages of a campaign that was played by ordinary orders. With captureQa it also takes the pictures of the report. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ExpandedTourTest {
    private companion object { val stages by lazy { TestTour.play() }; val lost by lazy { TestTour.lost() } }

    /** Most pages show the campaign after three months. The page about prisoners shows the one with a lost landing. */
    private val campaign = TestRule { base, test -> object : Statement() {
        override fun evaluate() {
            if (test.methodName.startsWith("small")) org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
            runBlocking {
                val store = CampaignRepository(ApplicationProvider.getApplicationContext())
                store.writePreference("intro", "done")
                store.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
                store.desk { if (test.methodName.startsWith("missing")) lost else stages.later }
                store.checkpoint(); store.close()
            }
            base.evaluate()
        }
    } }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(campaign).around(compose)
    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    private fun seen(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun wait(m: SemanticsMatcher, what: String) { runCatching { compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); seen(m) } }
        .onFailure { throw AssertionError("$what fehlt. Zu sehen: " + compose.onAllNodes(SemanticsMatcher("Kennung") { n -> n.config.contains(SemanticsProperties.TestTag) }).fetchSemanticsNodes().joinToString { it.config[SemanticsProperties.TestTag] }, it) } }
    private fun wait(tag: String) = wait(hasTestTag(tag), tag)
    private fun settle(done: () -> Boolean = { true }) { val model = vm; compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy && done() }; compose.waitForIdle() }
    /** In a list the target may first have to be scrolled to. */
    private fun tap(m: SemanticsMatcher, what: String) {
        if (!seen(m)) { wait("campaign_list"); compose.onNodeWithTag("campaign_list").performScrollToNode(m) }
        wait(m, what)
        val node = compose.onAllNodes(m).onFirst()
        runCatching { node.performScrollTo() }
        compose.quiet()
        node.performClick(); compose.waitForIdle()
    }
    private fun tap(tag: String) = tap(hasTestTag(tag), tag)
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }
    private fun capture(name: String) {
        if (System.getProperty("captureQa") != "true") return
        repeat(8) { Thread.sleep(60); compose.waitForIdle() }
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        File(File("../docs/qa/v0.3.6-expanded").canonicalFile.apply { mkdirs() }, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun open() {
        runCatching { compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); seen(hasTestTag("continue_campaign") and isEnabled()) } }
            .onFailure { throw AssertionError("Kein Stand zum Fortsetzen: arbeitet ${vm.busy}, Welt ${vm.world.value != null}, Meldung ${vm.notice}, Stände ${vm.slots.map { it.kind }}", it) }
        tap("continue_campaign"); wait("campaign_list"); settle()
    }

    @Test fun peopleAndMessages() {
        open()
        val world = vm.world.value!!
        tap("nav_HOLONET"); wait("chat_settings"); tap("chat_settings"); wait("chat_pace"); capture("20-holonet-nachrichten-einstellen")
        // The settings are stored and take effect for everybody who writes on their own.
        tap("quiet_to_more"); settle { vm.world.value!!.holonet.quietTo == world.holonet.quietTo + 1 }
        tap("chat_settings")
        tap("chat_${TestTour.chat.value}"); wait("chat_input"); settle(); capture("21-holonet-unterhaltung")
        val before = vm.world.value!!.chats.single { it.id == TestTour.chat }.messages.size
        compose.onNodeWithTag("chat_input").performTextInput("Wie geht es dir, und was hast du morgen vor?")
        compose.onNodeWithTag("chat_send").performClick(); settle { vm.world.value!!.chats.single { it.id == TestTour.chat }.messages.size > before }
        capture("22-holonet-zwei-fragen")
        compose.onNodeWithTag("chat_menu").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Akte: Mira Vale").performClick(); compose.waitForIdle()
        tap(hasText("Beziehungen") and isSelectable(), "Beziehungen")
        wait("shared_memories"); compose.onNodeWithTag("shared_memories").performScrollTo(); capture("23-beziehung-und-erinnerungen")
        assertTrue(ChatDesk.shared(vm.world.value!!, TestTour.mira).isNotEmpty())
    }

    @Test fun operationsDelegationAndCareers() {
        open()
        val world = vm.world.value!!
        tap("nav_MANAGE"); wait("command_figures"); capture("24-kommando")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("manage_mandates")); wait("manage_mandates")
        tap("manage_mandates"); settle(); capture("25-delegation"); assertTrue(world.standingOrders.any { it.completed > 0 }); back()
        // The report of the operation, where everything ends that belongs together.
        val op = world.jointOperations.single { it.id == stages.operation }
        tap(hasText("Einsätze") and isSelectable(), "Einsätze"); wait("plan_operation"); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("operation_${op.id.value}")); wait("operation_${op.id.value}"); tap("operation_${op.id.value}"); wait("operation_file"); capture("27-operation-abschluss"); back()
        tap("plan_operation"); wait("operation_planner"); compose.onNodeWithTag("operation_outlook").performScrollTo(); capture("28-operation-planen"); back()
        // Somebody else's career: promoted by their own service, not by the player.
        val officer = world.chronicle.recent.filter { it.kind == EventKind.PROMOTION }.flatMap { it.people }.first { it != world.playerId && it !in world.hidden && world.ships.any { s -> s.commanderId == it } }
        tap("nav_HOLONET"); tap("contacts_Menschen"); wait("campaign_list"); tap("person_${officer.value}")
        tap(hasText("Laufbahn") and isSelectable(), "Laufbahn"); settle(); capture("29-laufbahn-einer-offizierin")
    }

    @Test fun missingAndCapturedAreNamed() {
        open()
        val world = vm.world.value!!
        assertTrue(world.custody.any { it.open && it.factionId == world.player.factionId })
        tap("nav_MANAGE"); tap("manage_custody"); settle(); capture("26-vermisste-und-gefangene"); touchable()
    }

    @Test fun theMapAnswersOneQuestionAtATime() {
        open()
        tap("nav_GALAXY"); tap("map_filter_toggle"); wait("map_lens_all")
        for ((lens, name) in listOf(MapLens.CONTESTED to "30-karte-umkaempft", MapLens.GROUND to "31-karte-bodentruppen")) {
            compose.onNodeWithTag("map_lens_all").performScrollToNodeIfPossible(lens.label)
            compose.onNode(hasText(lens.label) and hasAnyAncestor(hasTestTag("map_lens_all"))).performClick(); compose.waitForIdle()
            assertEquals(lens, vm.galaxyLens); capture(name)
        }
    }

    /** A small phone with large type: every new page still opens, and what can be touched is big enough. */
    @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun smallScreenLargeType() {
        open()
        tap("nav_MANAGE"); wait("command_figures")
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("manage_mandates")); tap("manage_mandates"); settle(); capture("40-klein-delegation"); touchable(); back()
        tap(hasText("Einsätze") and isSelectable(), "Einsätze"); wait("plan_operation"); tap("plan_operation"); wait("operation_planner"); capture("42-klein-operation"); touchable(); back()
        tap("nav_HOLONET"); wait("chat_settings"); tap("chat_settings"); wait("chat_pace"); capture("43-klein-holonet"); touchable()
    }
    private fun touchable() {
        val least = with(compose.density) { 47f * density }
        for (node in compose.onAllNodes(hasClickAction() and isEnabled()).fetchSemanticsNodes()) {
            val r = node.touchBoundsInRoot
            if (r.width <= 0 || r.height <= 0 || node.boundsInRoot.height < node.size.height) continue
            assertTrue("zu klein: ${node.config.getOrNull(SemanticsProperties.TestTag)} ${node.config.getOrNull(SemanticsProperties.Text)} $r", r.height >= least)
        }
    }
    private fun SemanticsNodeInteraction.performScrollToNodeIfPossible(text: String) { runCatching { compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag("map_lens_all"))).performScrollTo() } }
}

package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** From the file of the regiment to the report of the battle, by touch, with one interruption in the middle. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class GroundFlowTest {
    private val campaign = object : ExternalResource() {
        override fun before() = runBlocking {
            val store = CampaignRepository(ApplicationProvider.getApplicationContext())
            store.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
            store.desk { TestGround.orbit(it, units = mapOf("clone-p1" to 6, "arc-trooper" to 1), enemy = mapOf("b1" to 5, "b2" to 2, "droideka" to 1)) }
            store.close()
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(campaign).around(compose)
    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    private fun wait(tag: String) { runCatching { compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() } }
        .onFailure { throw AssertionError("$tag fehlt. Zu sehen: " + compose.onAllNodes(SemanticsMatcher("Kennung") { n -> n.config.contains(SemanticsProperties.TestTag) }).fetchSemanticsNodes().joinToString { "${it.config[SemanticsProperties.TestTag]} ${it.boundsInRoot}" }, it) } }
    private fun settle(done: () -> Boolean = { true }) { val model = vm; compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy && done() }; compose.waitForIdle() }
    private fun tap(tag: String, scroll: Boolean = false) { wait(tag); compose.onNodeWithTag(tag).let { if (scroll) it.performScrollTo(); it.assertIsEnabled().performClick() }; compose.waitForIdle() }
    private fun capture(name: String) {
        if (System.getProperty("captureQa") != "true") return
        repeat(8) { Thread.sleep(60); compose.waitForIdle() }
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        File(File("../docs/qa/v0.3.6-expanded").canonicalFile.apply { mkdirs() }, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun landLeadAndReport() {
        compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tap("continue_campaign", scroll = true); wait("campaign_list"); settle()
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("way_unit")); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("open_overview")); tap("open_overview"); tap("today_troops", scroll = true)
        wait("start_ground_op"); compose.onNodeWithTag("start_ground_op").performScrollTo(); capture("01-landung-planen")
        tap("start_ground_op", scroll = true); settle { vm.world.value!!.groundOperations.isNotEmpty() }
        wait("ground_lead"); capture("02-bodenoperation"); tap("ground_lead", scroll = true); settle { vm.ground.value != null }
        wait("ground_screen"); capture("03-bodengefecht-beginn")
        // Upright: the own troops stand in the lower half.
        assertTrue(vm.ground.value!!.playerAttacks)
        tap("ground_all"); tap("ground_move")
        compose.onNodeWithTag("ground_field").performTouchInput { click(Offset(width * 0.5f, height * 0.42f)) }
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); vm.ground.value!!.commands == 1 }
        assertTrue(vm.ground.value!!.squads.filter { it.attacker && it.active }.all { it.order == SquadOrder.MOVE })
        tap("ground_orders"); wait("formation_WEDGE"); capture("04-bodengefecht-befehle"); tap("ground_orders")
        val model = vm
        compose.runOnIdle { model.playBattle(2) }
        compose.waitUntil(60_000) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); model.ground.value!!.let { s -> s.tick >= 260 || s.squads.any { it.active && it.strength < it.strengthMax * 9 / 10 } } }
        compose.runOnUiThread { model.playBattle(0) }; settle(); capture("05-bodengefecht-kontakt")
        // A pause does not cancel a tick that is already being computed. Wait until the clock coroutine
        // has ended, otherwise that tick can still land and the comparison below depends on timing.
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.battleClockActive }
        // Android rebuilds the page in the middle of the battle. It goes on exactly where it was.
        val before = model.ground.value!!
        assertEquals("die Pause hält das Gefecht angehalten", 0, model.battleSpeed)
        assertFalse("das Gefecht läuft noch", before.finished)
        compose.activityRule.scenario.recreate(); wait("ground_screen"); settle()
        compose.waitUntil(10_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !vm.battleClockActive }
        assertEquals("nach dem Neuaufbau bleibt das Gefecht angehalten", 0, vm.battleSpeed)
        assertEquals(before, vm.ground.value)
        val troops = vm.world.value!!.formationsById.getValue(TestGround.troops)
        // Nothing is booked before the report.
        assertEquals(7, troops.totalElements)
        tap("ground_leave"); wait("ground_resume"); settle()
        // Leaving leads back to the file of the operation, and from there to the page before.
        while (compose.onAllNodes(hasTestTag("campaign_list")).fetchSemanticsNodes().isEmpty() || compose.onAllNodes(hasContentDescription("Zurück")).fetchSemanticsNodes().isNotEmpty()) { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }
        compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag("ground_matter")); capture("06-heute-mit-gefecht")
        compose.onNodeWithText("Zum Gefecht auf Umbara").performClick(); tap("ground_resume", scroll = true); wait("ground_screen")
        tap("ground_orders"); tap("ground_delegate", scroll = true); tap("ground_confirm")
        settle { vm.ground.value!!.finished }
        wait("ground_conclude"); capture("07-bodengefecht-ergebnis")
        val result = vm.ground.value!!.outcome!!
        tap("ground_conclude"); settle { vm.ground.value == null }
        wait("ground_report"); capture("08-bodenbericht")
        val world = vm.world.value!!
        val report = world.groundReports.single { it.led }
        assertEquals(result.grade, report.grade)
        assertTrue(world.groundOperations.none { it.id == report.operationId })
        assertEquals(7 - report.attackerLosses, world.formationsById.getValue(TestGround.troops).totalElements)
    }
}

package ascendancy.app

import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * A combined operation on the running Android system. The way to the landing is played through ordinary orders on the same database,
 * nothing is placed by hand. From the open orbit on every step is a touch: land, lead, leave, come back, hand over, report.
 */
@RunWith(AndroidJUnit4::class)
class GroundDeviceTest {
    private val troops = EntityId("gar.expedition-1")
    private val fleet = EntityId("fleet.first")
    private var operation = EntityId("operation.none")
    private var n = 0
    private fun id() = EntityId("cmd.device-${n++}")

    private val campaign = object : ExternalResource() {
        override fun before() = runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.deleteDatabase("campaign.db")
            val store = CampaignRepository(context)
            store.writePreference("intro", "done")
            store.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
            fun world() = store.world.value!!
            suspend fun run(order: Order) { val result = store.order(order); assertTrue("$order $result", result is OrderResult.Applied) }
            val me = world().playerId
            repeat(4) { run(MilitaryOrder.TrainGroundUnit(id(), me, EntityId("facility.tipoca"), EntityId("unit.clone-p1"), troops)) }
            while (world().trainingOrders.any { it.accountId == world().account.id }) store.advance(24, false, checkpoint = false)
            run(SocietyOrder.Board(id(), me, fleet))
            run(OperationOrder.Plan(id(), me, OperationKind.CONQUEST, EntityId("system.umbara"), setOf(fleet), setOf(troops), false))
            operation = world().jointOperations.last { it.commanderId == me }.id
            var guard = 0
            while (true) {
                check(guard++ < 80)
                val step = OperationDesk.next(world(), world().jointOperations.single { it.id == operation })
                if (step.kind == OperationDesk.StepKind.LAND) break
                if (step.orders.isNotEmpty()) run(OperationOrder.Proceed(id(), me, operation))
                store.advance(12, false, checkpoint = false)
            }
            store.checkpoint(); store.close()
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(campaign).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
    private fun node(tag: String): SemanticsNodeInteraction {
        compose.waitUntil(45_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(tag)
    }
    private fun settle(done: () -> Boolean = { true }) { val model = vm; compose.waitUntil(45_000) { !model.busy && done() }; compose.waitForIdle() }

    @Test fun landLeadLeaveAndReport() {
        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        node("continue_campaign").performScrollTo().performClick()
        // The same file measures 1.2.0, where the operation stood on the first page.
        if (runCatching { node("campaign_list").performScrollToNode(hasTestTag("open_overview")) }.isSuccess) node("open_overview").performClick() else node("campaign_list").performScrollToNode(hasTestTag("operation_${operation.value}"))
        node("operation_${operation.value}").performScrollTo().performClick()
        node("operation_proceed").performScrollTo().performClick()
        settle { vm.world.value!!.groundOperations.any { troops in it.attackerFormationIds } }
        node("operation_landing").performScrollTo().performClick()
        node("ground_lead").performScrollTo().performClick()
        settle { vm.ground.value != null }
        node("ground_screen")
        node("ground_all").performClick(); node("ground_move").performClick()
        node("ground_field").performTouchInput { click(Offset(width * 0.5f, height * 0.42f)) }
        compose.waitUntil(10_000) { vm.ground.value!!.commands == 1 }
        val model = vm
        val frames = mutableListOf<Long>()
        val counter = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(time: Long) { frames += time; if (model.battleSpeed > 0) android.view.Choreographer.getInstance().postFrameCallback(this) }
        }
        val first = model.ground.value!!.tick; val start = System.nanoTime(); val work = android.os.Process.getElapsedCpuTime()
        compose.runOnUiThread { model.playBattle(1); android.view.Choreographer.getInstance().postFrameCallback(counter) }
        compose.waitUntil(60_000) { model.ground.value!!.let { it.finished || it.tick >= first + 120 } }
        val seconds = (System.nanoTime() - start) / 1e9; val cpu = (android.os.Process.getElapsedCpuTime() - work) / 10.0 / seconds
        val taken = compose.runOnUiThread { model.playBattle(0); frames.toList() }
        settle()
        val session = model.ground.value!!
        val gaps = taken.zipWithNext { a, b -> (b - a) / 1e6 }.sorted()
        Log.i("RepublicOS", "GROUND_PROFILE squads=${session.squads.size} ticks=${session.tick - first} seconds=%.1f frames=${taken.size} fps=%.1f p50_ms=%.1f p95_ms=%.1f p99_ms=%.1f cpu_pct=%.0f"
            .format(seconds, taken.size / seconds, gaps.getOrElse(gaps.size / 2) { 0.0 }, gaps.getOrElse(gaps.size * 95 / 100) { 0.0 }, gaps.getOrElse(gaps.size * 99 / 100) { 0.0 }, cpu))
        // The system rebuilds the page in the middle of the fight.
        compose.activityRule.scenario.recreate()
        node("ground_screen"); settle()
        assertEquals(session, vm.ground.value)
        node("ground_leave").performClick()
        node("ground_resume").performScrollTo().performClick()
        node("ground_screen")
        if (!vm.ground.value!!.finished) { node("ground_orders").performClick(); node("ground_delegate").performScrollTo().performClick(); node("ground_confirm").performClick() }
        settle { vm.ground.value!!.finished }
        node("ground_conclude").performClick()
        settle { vm.ground.value == null }
        node("ground_report")
        val world = vm.world.value!!
        assertEquals(1, world.groundReports.count { it.led })
        assertNull(world.ground)
    }
}

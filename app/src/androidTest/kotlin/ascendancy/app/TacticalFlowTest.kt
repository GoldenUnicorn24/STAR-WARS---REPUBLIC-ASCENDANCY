package ascendancy.app

import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** One real battle operated by touch on Android, upright, with gestures and the process-safe checkpoint. */
@RunWith(AndroidJUnit4::class)
class TacticalFlowTest {
    private val cleanDb = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.deleteDatabase("campaign.db")
            kotlinx.coroutines.runBlocking { ascendancy.data.CampaignRepository(context).apply { writePreference("intro", "done"); close() } }
        }
    }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    @Test fun commandRetreatAndReport() {
        compose.waitUntil(45_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tag("new_campaign").performScrollTo().performClick()
        tag("templates").performScrollTo().performClick()
        tag("v1.JEDI_GENERAL").performScrollTo().performClick()
        tag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        // The keyboard slides in and pushes the bar with the button. A finger waits until it stands still.
        androidx.test.espresso.Espresso.closeSoftKeyboard(); compose.waitForIdle(); Thread.sleep(500)
        tag("origins_begin").performClick()
        // The keyboard may still be closing and move the bar with the button. One tap has to be enough all the same.
        compose.waitForIdle()
        tag("origins_launch_campaign"); Thread.sleep(400)
        tag("origins_launch_campaign").performClick()
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
        fun settle(done: () -> Boolean = { true }) { compose.waitUntil(45_000) { !vm.busy && done() }; compose.waitForIdle() }
        settle { vm.world.value != null }
        fun press(key: String) {
            tag("campaign_list").performScrollToNode(hasTestTag(key))
            tag(key).performScrollTo().performClick()
            settle()
        }
        // The same file measures 1.2.0, which has neither an arrival nor a leading button.
        fun there(k: String) = runCatching { tag("campaign_list").performScrollToNode(hasTestTag(k)) }.isSuccess
        if (there("now_arrival")) press("now_go"); press("duty_accept"); press("duty_board"); press("duty_step")
        var guard = 0
        while (vm.world.value!!.battles.isEmpty()) { check(guard++ < 12); press(listOf("journey_time", "duty_time", "now_go", "time_jump").first { k -> runCatching { tag("campaign_list").performScrollToNode(hasTestTag(k)) }.isSuccess }) }
        press(if (there("duty_battle")) "duty_battle" else "now_go")
        tag("battle_lead").performScrollTo().performClick()
        settle { vm.battle.value != null }
        val orientation = compose.activity.resources.configuration.orientation
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
        // Pan and zoom are gestures, not commands.
        compose.onNodeWithTag("battlefield").performTouchInput {
            pinch(Offset(width * 0.45f, height * 0.4f), Offset(width * 0.3f, height * 0.3f), Offset(width * 0.55f, height * 0.5f), Offset(width * 0.7f, height * 0.6f))
            swipe(Offset(width * 0.5f, height * 0.5f), Offset(width * 0.6f, height * 0.4f))
        }
        assertEquals(0, vm.battle.value!!.commands)
        tag("battle_overview").performClick()
        tag("battle_all").performClick()
        tag("battle_move").performClick()
        compose.onNodeWithTag("battlefield").performTouchInput { click(Offset(width * 0.5f, height * 0.45f)) }
        compose.waitUntil(10_000) { vm.battle.value!!.commands == 1 }
        val frames = mutableListOf<Long>()
        val counter = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(time: Long) { frames += time; if (vm.battleSpeed > 0) android.view.Choreographer.getInstance().postFrameCallback(this) }
        }
        tag("battle_pause").performClick()
        compose.runOnUiThread { android.view.Choreographer.getInstance().postFrameCallback(counter) }
        val start = System.nanoTime(); val work = android.os.Process.getElapsedCpuTime()
        val firstTick = vm.battle.value!!.tick
        compose.waitUntil(60_000) { vm.battle.value!!.tick >= firstTick + 150 }
        val seconds = (System.nanoTime() - start) / 1e9; val cpu = (android.os.Process.getElapsedCpuTime() - work) / 10.0 / seconds
        // A running battle draws every frame, so there is no idle moment to wait for.
        // The list of frames belongs to the main thread. It is copied there, while no frame can be added.
        val taken = compose.runOnUiThread { vm.playBattle(0); frames.toList() }
        val session = vm.battle.value!!
        val gaps = taken.zipWithNext { a, b -> (b - a) / 1e6 }.sorted()
        Log.i("RepublicOS", "BATTLE_PROFILE units=${session.units.size} ticks=${session.tick - firstTick} seconds=%.1f frames=${taken.size} fps=%.1f p50_ms=%.1f p95_ms=%.1f p99_ms=%.1f cpu_pct=%.0f"
            .format(seconds, taken.size / seconds, gaps.getOrElse(gaps.size / 2) { 0.0 }, gaps.getOrElse(gaps.size * 95 / 100) { 0.0 }, gaps.getOrElse(gaps.size * 99 / 100) { 0.0 }, cpu))
        assertTrue(session.units.filter { it.commanded && !it.squadron }.any { it.x > 3_000 })
        assertEquals("the battle does not turn the phone", orientation, compose.activity.resources.configuration.orientation)
        // The group is still selected from the first order.
        tag("battle_retreat").performClick()
        tag("battle_confirm").performClick()
        compose.waitUntil(10_000) { vm.battle.value!!.units.any { it.order == TacticalOrderKind.RETREAT } }
        tag("battle_fast").performClick()
        compose.waitUntil(120_000) { vm.battle.value?.finished == true }
        settle()
        // The result appears after the last effect.
        tag("battle_conclude").performClick()
        settle { vm.battle.value == null }
        val world = vm.world.value!!
        assertEquals(1, world.battleReports.size)
        assertTrue(world.battleReports.single().led)
        assertNotEquals("system.umbara", world.player.locationId.value)
        assertNull(world.tactical)
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(45_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(value)
    }
}

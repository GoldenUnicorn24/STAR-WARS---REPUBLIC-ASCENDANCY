package ascendancy.app

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.compose.ui.test.*
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.LifePath
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

// The flows of 1.1.0 on a running Android system, with injected touches. The steps themselves stand in src/sharedTest.

@RunWith(AndroidJUnit4::class) class DayOneDeviceTest : DayOneFlow()
@RunWith(AndroidJUnit4::class) class EveningDeviceTest : EveningFlow()
@RunWith(AndroidJUnit4::class) class RefusalDeviceTest : RefusalFlow()
@RunWith(AndroidJUnit4::class) class CareerDeviceTest : CareerFlow()
@RunWith(AndroidJUnit4::class) class SupplyChainDeviceTest : SupplyChainFlow()
@RunWith(AndroidJUnit4::class) class SecondWayDeviceTest : SecondWayFlow()

/**
 * What Android itself says about the sound: the system lists every player that is really running. Silence has to mean that none is left, not that one plays at volume zero.
 * How it sounds nobody can hear here.
 */
@RunWith(AndroidJUnit4::class)
class SoundDeviceTest : UiFlow(LifePath.JEDI_GENERAL) {
    private val system = InstrumentationRegistry.getInstrumentation().targetContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private fun running() = system.activePlaybackConfigurations.size
    private fun calm(what: String, done: () -> Boolean) { val end = System.currentTimeMillis() + 20_000; while (!done() && System.currentTimeMillis() < end) Thread.sleep(200); assertTrue("$what: ${running()} Spieler, ${compose.runOnIdle { vm.audio.status() }}", done()) }

    @Test fun silenceEndsThePlayers() {
        // The main menu already plays its music. What other apps do is counted while this one is silent.
        val usual = vm.masterVolume; compose.runOnIdle { vm.volumes(master = 0) }
        // Only when our own player is really gone does the count show the others. After a fixed pause a slow machine still counted ours, and "one more than before" could never come true again.
        calm("Titelmusik still") { "Spieler 0" in compose.runOnIdle { vm.audio.status() } }; Thread.sleep(1_000); var before = running(); compose.runOnIdle { vm.volumes(master = usual) }
        enter(); calm("Musik läuft") { running() > before }
        for (page in listOf("nav_TODAY", "nav_PROFILE", "nav_GALAXY", "nav_MANAGE", "nav_HOLONET")) { tab(page); Thread.sleep(1_500); val now = running() - before; Log.i("RepublicOS", "SOUND_PROFILE page=$page players=$now ${compose.runOnIdle { vm.audio.status() }}"); assertTrue("$page: $now Spieler zugleich", now <= 2) }
        // In the background, and back again.
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED); calm("im Hintergrund still") { running() <= before }
        // A sound of the system that was counted at the start may have ended by now. The lower number is the honest one, and it makes every later silence harder to pass.
        Thread.sleep(1_000); before = minOf(before, running())
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED); calm("danach wieder da") { running() > before }
        compose.runOnIdle { vm.volumes(master = 0) }; calm("ausgeschaltet still") { running() <= before }
        repeat(30) { compose.runOnIdle { vm.volumes(master = if (it % 2 == 0) usual else 0) }; Thread.sleep(60) }; calm("nach schnellem Umschalten still") { running() <= before }
        compose.runOnIdle { vm.volumes(master = usual) }; calm("wieder an") { running() > before }; Thread.sleep(1_500); assertTrue("${running() - before}", running() - before <= 2)
        Log.i("RepublicOS", "SOUND_PROFILE end players=${running() - before}")
    }
}

private fun asked() = assumeTrue(InstrumentationRegistry.getArguments().getString("kill") == "1")

/** The process dies in the middle of a running campaign, without a farewell. Called by the pipeline with the argument kill=1; [AfterKillDeviceTest] looks at what is left. */
@RunWith(AndroidJUnit4::class)
class KillDeviceTest : UiFlow(LifePath.COMMANDER) {
    @Test fun diesWhileTimeIsRunning() { asked(); enter(); compose.runOnIdle { vm.changeSpeed(100) }; val end = System.currentTimeMillis() + 60_000; while (world.hour < 60 && System.currentTimeMillis() < end) Thread.sleep(100)
        Log.i("RepublicOS", "KILL_PROFILE hour=${world.hour}"); android.os.Process.killProcess(android.os.Process.myPid()) }
}
@RunWith(AndroidJUnit4::class)
class AfterKillDeviceTest {
    private val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()
    @get:org.junit.Rule val chain: org.junit.rules.RuleChain = org.junit.rules.RuleChain.outerRule(compose)
    @Test fun theCampaignIsStillThere() { asked()
        compose.waitUntil(120_000) { compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("continue_campaign").performScrollTo().performClick(); compose.waitUntil(120_000) { compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty() }
        val vm = compose.runOnIdle { androidx.lifecycle.ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }; val world = checkNotNull(vm.world.value); ascendancy.data.SaveCodec.validate(world)
        Log.i("RepublicOS", "KILL_PROFILE after hour=${world.hour}"); assertTrue("Stunde ${world.hour}", world.hour >= 24); assertEquals("Ari Sol", world.player.name)
    }
}

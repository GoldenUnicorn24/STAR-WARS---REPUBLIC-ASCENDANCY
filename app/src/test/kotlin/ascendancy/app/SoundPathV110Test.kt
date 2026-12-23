package ascendancy.app

import android.media.MediaPlayer
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.audio.*
import ascendancy.app.battle.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import java.io.File
import java.util.Locale

/**
 * What a battle really sends to the speaker. The battles run through the ordinary engine and timeline, the decisions come from [CueMix].
 * With -DcaptureQa=true the lists are written to build/sound, where tools/audio/render_path.py turns them into measured mixes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SoundPathV110Test {
    private val full = 0.7f * 0.7f * CueMix.EFFECTS

    private fun log(name: String, cues: List<Pair<Long, Voiced>>) {
        if (System.getProperty("captureQa") != "true") return
        File("build/sound").apply { mkdirs() }.resolve("$name.csv").writeText("ms;file;left;right;rate;priority\n" + cues.joinToString("\n") { (t, v) -> String.format(Locale.ROOT, "%d;%s;%.5f;%.5f;%.2f;%d", t, v.file, v.left, v.right, v.rate, v.priority) })
    }

    /** Eight ships against eight, led by the officers on their bridges. */
    private fun space(): List<Pair<Long, Voiced>> {
        val world = TestSpace.contact(TestGround.general(), 8, 8); val fight = world.battles.first { b -> b.attackerFleetIds.any { world.canCommand(world.playerId, world.fleet(it)) } }
        var state = TacticalEngine.delegate(checkNotNull(TestGround.apply(world, TacticalOrder.Begin(EntityId("cmd.sound"), world.playerId, fight.id)).tactical))
        val line = BattleTimeline(state); val mix = CueMix(); val out = ArrayList<Pair<Long, Voiced>>(); var frame = 0
        while (frame < 60 * 90 && !state.finished) { state = TacticalEngine.advance(state, 1); line.push(state)
            repeat(6) { line.advance(1 / 6f); val now = frame++ * 1000L / 60
                line.cues.forEach { c -> mix.of(c, (c.x / 6_000f) - 1f, 1f, full, now)?.let { out += now to it } }; line.cues.clear() } }
        return out
    }

    private fun ground(): List<Pair<Long, Voiced>> {
        var state = GroundBattle.delegate(TestGround.battle().second); val line = GroundTimeline(state); val mix = CueMix(); val out = ArrayList<Pair<Long, Voiced>>(); var frame = 0
        while (frame < 60 * 90 && !state.finished) { state = GroundBattle.advance(state, 1); line.push(state)
            repeat(6) { line.advance(1 / 6f); val now = frame++ * 1000L / 60
                line.cues.forEach { c -> mix.of(c, 0f, 1f, full, now)?.let { out += now to it } }; line.cues.clear() } }
        return out
    }

    @Test fun aFleetNeverBecomesOneLongNoise() {
        for ((name, cues) in listOf("raum" to space(), "boden" to ground())) {
            log(name, cues); assertTrue("$name ${cues.size}", cues.size > 10)
            val seconds = (cues.last().first / 1000 + 1).toInt()
            println("MESSWERT | TON | $name | $seconds s | ${cues.size} Klänge | ${cues.groupingBy { it.second.file }.eachCount()}")
            assertTrue(cues.all { it.second.left <= CueMix.LOUDEST && it.second.right <= CueMix.LOUDEST })
            CueKind.entries.forEach { kind -> cues.filter { it.second.file == CueMix.file(kind) }.zipWithNext().forEach { (a, b) -> assertTrue("$kind", b.first - a.first >= CueMix.gap(kind)) } }
        }
    }

    /**
     * Two thousand quick changes in any order: pages, battles, sliders, mute, other apps, screen off and on. There are never two of the same loop,
     * never more than three players, and every player that is not counted any more has really been released.
     */
    @Test fun noPlayerIsEverLeftBehind() {
        val made = ArrayList<MediaPlayer>(); val freed = HashSet<MediaPlayer>()
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(20_000, 5) }
        ShadowMediaPlayer.setCreateListener { player, _ -> made += player }
        try {
            val dice = kotlin.random.Random(110); val audio = GameAudio(ApplicationProvider.getApplicationContext()); audio.foreground(true); audio.volumes(60, 60, 40, 60)
            fun alive() = made.filter { it !in freed }.also { list -> list.filter { shadowOf(it).state == ShadowMediaPlayer.State.END }.forEach { freed += it } }.count { it !in freed }
            var most = 0
            repeat(2_000) {
                when (dice.nextInt(12)) {
                    0, 1 -> audio.music(Track.entries.random(dice)); 2, 3 -> audio.scene((Scene.entries + null).random(dice)); 4 -> audio.engines(dice.nextBoolean())
                    5 -> audio.volumes(dice.nextInt(0, 100), 60, 40, dice.nextInt(0, 100)); 6 -> audio.volumes(0, 60, 40, 0); 7 -> audio.volumes(60, 60, 40, 60)
                    8 -> { audio.foreground(false); assertEquals("im Hintergrund", 0, audio.openPlayers); assertEquals(0, alive()); audio.foreground(true) }
                    9 -> { audio.volumes(50, 60, 40, 50, master = 0); assertEquals("stumm", 0, audio.openPlayers); assertEquals(0, alive()); audio.volumes(50, 60, 40, 50, master = 100) }
                    10 -> audio.music(null); else -> audio.ui(UiSound.TAP)
                }
                shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(dice.nextLong(0, 500)))
                most = maxOf(most, audio.openPlayers); assertTrue(audio.openPlayers <= 3); assertEquals(audio.status(), audio.openPlayers, alive())
            }
            audio.release(); assertEquals(0, alive())
            println("MESSWERT | TON | 2000 Wechsel, ${made.size} Spieler angelegt, alle freigegeben, höchstens $most zugleich")
        } finally { ShadowMediaPlayer.setCreateListener(null) }
    }

    /** Android counts the game's own music for a moment after it has ended. Switching off and on again at once must not end in silence, and another app still comes first. */
    @Test fun offAndOnAgainBringsTheMusicBack() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(20_000, 5) }
        val context = ApplicationProvider.getApplicationContext<android.app.Application>(); val system = shadowOf(context.getSystemService(android.media.AudioManager::class.java))
        fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
        val audio = GameAudio(context); audio.foreground(true); audio.volumes(60, 60, 40, 0); audio.music(Track.CAMPAIGN); pass(500); assertTrue(audio.status(), audio.playing)
        audio.volumes(60, 60, 40, 0, master = 0); assertFalse(audio.playing); system.setIsMusicActive(true)
        audio.volumes(60, 60, 40, 0, master = 100); assertFalse("the system still reports music", audio.playing)
        pass(1_000); assertFalse(audio.playing); system.setIsMusicActive(false); pass(500); assertTrue("back by itself: ${audio.status()}", audio.playing); assertEquals(1, audio.openPlayers)
        // The same from the background, and with another app that really plays: the game stays silent and stops asking.
        audio.foreground(false); system.setIsMusicActive(true); audio.foreground(true); pass(20_000); assertFalse("another app comes first", audio.playing)
        system.setIsMusicActive(false); pass(5_000); assertFalse("nothing starts by itself long after", audio.playing)
        audio.release(); assertEquals(0, audio.openPlayers)
    }
}

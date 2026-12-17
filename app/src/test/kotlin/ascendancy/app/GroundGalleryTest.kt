package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ascendancy.app.battle.BattleQuality
import ascendancy.app.battle.GroundTimeline
import ascendancy.app.ui.GroundField
import ascendancy.app.ui.GroundLayers
import ascendancy.app.ui.GroundView
import ascendancy.designsystem.RepublicTheme
import ascendancy.model.*
import ascendancy.simulation.GroundBattle
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Real battles of the rules, drawn by the canvas of the game, on all four kinds of country. Also measures three sizes of battle. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class GroundGalleryTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    private fun show(session: GroundSession, line: GroundTimeline, view: GroundView, quality: BattleQuality, selected: Set<String> = emptySet(), layers: GroundLayers = GroundLayers()) {
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme {
            GroundField(session, line, view, selected, 0, quality, 0f, 0f, Modifier.fillMaxSize(), true, {}, layers, {}, { _, _, _ -> }, null, { _, _, _ -> })
        } } }
        // The fine map is painted on other threads and takes a moment.
        repeat(60) { Thread.sleep(60); compose.waitForIdle() }
    }
    private fun image() = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
    private fun save(name: String, image: Bitmap) {
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.6-expanded").canonicalFile.apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun fourCountriesAndThreeGoals() {
        val scenes = listOf(Triple("wald-umbara", "system.umbara", GroundGoal.SEIZE), Triple("siedlung", "system.christophsis", GroundGoal.SUPPORT), Triple("ebene", "system.geonosis", GroundGoal.SEIZE), Triple("industrie", "system.sullust", GroundGoal.SEIZE))
        for ((name, place, goal) in scenes) {
            val base = TestGround.general()
            val system = EntityId(place).takeIf { it in base.systemsById } ?: TestGround.umbara
            val world = TestGround.orbit(base, system).let { w -> w.copy(systems = w.systems.map { if (it.id == system) it.copy(controllerId = EntityId("faction.cis"), ownerId = EntityId("faction.cis")) else it }) }
            var session = GroundBattle.delegate(TestGround.battle(world, goal, system).second)
            val line = GroundTimeline(session)
            var steps = 0
            while (session.shots.size < 6 || session.squads.count { it.destroyed } < 2) { check(steps++ < 2_000 && !session.finished) { "$name: no fight" }; session = GroundBattle.advance(session, 1); line.push(session); line.advance(1f) }
            line.advance(0.5f)
            show(session, line, GroundView(), BattleQuality.HIGH, session.squads.filter { it.attacker && it.active }.take(3).map { it.id }.toSet())
            val picture = image()
            // Something is drawn: many colors, not one empty surface.
            val colors = HashSet<Int>(); for (y in 0 until picture.height step 23) for (x in 0 until picture.width step 17) colors += picture.getPixel(x, y)
            assertTrue("$name ${colors.size}", colors.size > 400)
            save("10-boden-$name", picture)
            // The same moment from close up: squads are groups of figures, vehicles can be told apart.
            val near = GroundView()
            show(session, line, near, BattleQuality.HIGH, session.squads.filter { it.attacker && it.active }.take(1).map { it.id }.toSet())
            compose.runOnUiThread { near.focus(false, 0f, 0f, line.poses().filter { p -> session.shots.any { it.from == p.squad.id } }) }; compose.waitForIdle()
            save("11-boden-nah-$name", image())
        }
    }

    @Test fun threeSizesMeasured() {
        val sizes = listOf(Triple("klein", mapOf("clone-p1" to 3), mapOf("b1" to 4)), Triple("mittel", mapOf("clone-p1" to 6, "at-te" to 1, "arc-trooper" to 1), mapOf("b1" to 6, "b2" to 2)),
            Triple("groß", mapOf("clone-p1" to 16, "at-te" to 3, "arc-trooper" to 3, "at-rt" to 2), mapOf("b1" to 14, "b2" to 5, "droideka" to 3, "aat" to 3)))
        for ((name, mine, theirs) in sizes) {
            var session = GroundBattle.delegate(TestGround.battle(TestGround.orbit(units = mine, enemy = theirs)).second)
            val line = GroundTimeline(session)
            val warm = 300; repeat(warm) { session = GroundBattle.advance(session, 1); line.push(session); line.advance(1f) }
            val ticks = ArrayList<Long>(); repeat(200) { val t = System.nanoTime(); session = GroundBattle.advance(session, 1); ticks += (System.nanoTime() - t) / 1_000; line.push(session); line.advance(1f) }
            ticks.sort()
            for (quality in BattleQuality.entries) {
                show(session, line, GroundView(), quality)
                val times = compose.runOnIdle {
                    val root = compose.activity.window.decorView.rootView; val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    List(44) { line.advance(0.02f); root.invalidate(); val t = System.nanoTime(); root.draw(Canvas(bitmap)); (System.nanoTime() - t) / 1_000 }.drop(4).sorted()
                }
                println("MESSWERT | BODENBILD | $name | ${session.squads.size} Trupps, ${session.squads.count { it.active }} auf dem Feld | $quality | Takt p50 ${ticks[100]} µs, p95 ${ticks[190]} µs | Zeichnen am Rechner p50 ${times[20] / 1000.0} ms, p95 ${times[38] / 1000.0} ms")
            }
            // Ten steps a second have to fit many times over, also on a slow phone.
            assertTrue("${ticks[190]}", ticks[190] < 20_000)
        }
    }

    /** Eight seconds of a real battle as the canvas of the game draws it. Only made for the report. */
    @Test fun aShortFilm() {
        if (System.getProperty("captureQa") != "true") return
        val world = TestGround.orbit(units = mapOf("clone-p1" to 10, "at-te" to 2, "at-rt" to 2, "arc-trooper" to 2), enemy = mapOf("b1" to 10, "b2" to 4, "droideka" to 2, "aat" to 2))
        var session = GroundBattle.delegate(TestGround.battle(world).second)
        val line = GroundTimeline(session)
        var steps = 0
        while (session.shots.size < 4) { check(steps++ < 2_000 && !session.finished); session = GroundBattle.advance(session, 1); line.push(session); line.advance(1f) }
        val view = GroundView()
        val shown = androidx.compose.runtime.mutableStateOf(session)
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme {
            GroundField(shown.value, line, view, emptySet(), 0, BattleQuality.HIGH, 0f, 0f, Modifier.fillMaxSize(), true, {}, GroundLayers(), {}, { _, _, _ -> }, null, { _, _, _ -> })
        } } }
        repeat(60) { Thread.sleep(60); compose.waitForIdle() }
        val folder = File("../docs/qa/v0.3.6-expanded/film").canonicalFile.apply { mkdirs() }
        File(folder, "name").writeText("19-bodengefecht-aufzeichnung")
        repeat(160) { frame ->
            if (frame % 2 == 0 && !session.finished) { session = GroundBattle.advance(session, 1); line.push(session) }
            line.advance(0.5f)
            compose.runOnUiThread { shown.value = session.copy(log = listOf("$frame")) }
            compose.waitForIdle()
            val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView
                Bitmap.createBitmap(root.width / 3, root.height / 3, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); c.scale(1 / 3f, 1 / 3f); root.draw(c) } }
            File(folder, "%03d.png".format(frame)).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

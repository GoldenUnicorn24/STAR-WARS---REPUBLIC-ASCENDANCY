package ascendancy.app

import android.graphics.Bitmap
import ascendancy.app.battle.GroundTimeline
import ascendancy.app.ui.GroundField
import ascendancy.app.ui.GroundLayers
import ascendancy.app.ui.GroundView
import ascendancy.simulation.GroundBattle
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.ProvideArt
import ascendancy.app.battle.BattleQuality
import ascendancy.app.battle.BattleTimeline
import ascendancy.app.battle.BattleVfx
import ascendancy.app.battle.BoltTone
import ascendancy.app.battle.VfxPixels
import ascendancy.app.ui.BattleView
import ascendancy.app.ui.Battlefield
import ascendancy.app.ui.Layers
import ascendancy.app.ui.SpaceBackdrop
import ascendancy.designsystem.RepublicTheme
import ascendancy.model.*
import ascendancy.simulation.TacticalEngine
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Three battles in space and two on the ground, each at the beginning, in the middle and at the end. Calculated by the rules of the game, drawn by its canvas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class BattleScenesV080Test {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    private fun picture(name: String) {
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        val colors = HashSet<Int>(); for (y in 0 until image.height step 23) for (x in 0 until image.width step 17) colors += image.getPixel(x, y)
        assertTrue("$name ist leer: ${colors.size}", colors.size > 150)
        if (System.getProperty("captureQa") != "true") return
        File("build/ui-080").apply { mkdirs() }.let { File(it, "$name.png") }.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun side(own: Boolean, count: Int, wings: Int): List<TacticalUnit> {
        val hulls = if (own) listOf("venator", "arquitens", "acclamator", "arquitens") else listOf("providence", "munificent", "recusant", "munificent")
        val rows = 7
        val ships = List(count) { i -> TestFleet.ship(hulls[i % 4], own, if (own) 4_600 - i / rows * 1_500 else 11_200 + i / rows * 1_500, 4_500 + ((i % rows) - (minOf(count, rows) - 1) / 2f).let { (it * 1_250).toInt() }, id = "$own-$i") }
        return ships + List(wings) { i -> TestFleet.ship(if (own) listOf("v-19", "arc-170")[i % 2] else listOf("vulture", "hyena")[i % 2], own, if (own) 6_300 else 9_500, 4_500 + (i - wings / 2) * 900, hull = 1_400, carrier = "$own-${i % count}", id = "$own-w$i") }
    }

    @Test fun threeBattlesInSpaceFromBeginningToEnd() {
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }; BattleVfx.shared
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        for ((name, ships, wings) in listOf(Triple("klein", 2, 1), Triple("mittel", 7, 4), Triple("gross", 18, 8))) {
            // Numbers decide nothing here: the other side is a little weaker, so that the battle comes to an end.
            var session = TacticalEngine.delegate(TestFleet.session(*(side(true, ships, wings) + side(false, (ships * 2 + 2) / 3, wings)).toTypedArray()))
            val timeline = BattleTimeline(session); val begun = session.units.count { !it.squadron }; val foes = session.units.count { !it.squadron && !it.attacker }
            fun show(part: String) {
                val view = BattleView()
                compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) { androidx.compose.foundation.layout.Box { with(this) { SpaceBackdrop(session.systemId, view) }
                    Battlefield(world, session, timeline, view, emptySet(), 0, BattleQuality.HIGH, 0f, 0f, Modifier.fillMaxSize(), {}, Layers(), {}, onTap = { _, _, _ -> }) } } } } }
                repeat(12) { Thread.sleep(60); compose.waitForIdle() }
                // Everybody who fights is in the picture without a finger on the screen.
                compose.runOnIdle { val camera = view.current(session, 0f, 0f)
                    for (unit in session.units.filter { it.active && !it.squadron && it.x in 0..session.width }) { val x = camera.screenX(unit.x.toFloat(), unit.y.toFloat()); val y = camera.screenY(unit.x.toFloat(), unit.y.toFloat())
                        assertTrue("$name $part: ${unit.name} bei $x, $y in ${view.area}", x >= 0 && x <= view.area.width && y >= 0 && y <= view.area.height) } }
                picture("raum-$name-$part")
            }
            fun step() { session = TacticalEngine.advance(session, 1); timeline.push(session); timeline.advance(1f) }
            show("1-beginn")
            var ticks = 0
            while (!(session.units.count { it.destroyed && !it.squadron } >= maxOf(1, foes / 3) && timeline.flights.count { it.progress(timeline.clock) != null } >= 3)) { check(ticks++ < 12_000 && !session.finished) { "$name: keine Mitte" }; step() }
            repeat(3) { timeline.advance(0.2f) }; show("2-mitte")
            while (!session.finished) { check(ticks++ < 30_000) { "$name: kein Ende" }; step() }
            repeat(20) { timeline.advance(1f) }; show("3-ende")
            println("MESSWERT | SZENE RAUM | $name | $begun Schiffe | ${session.tick} Takte | übrig ${session.units.count { !it.squadron && !it.destroyed && it.attacker }} zu ${session.units.count { !it.squadron && !it.destroyed && !it.attacker }}")
            assertTrue(session.units.any { !it.squadron && it.destroyed })
        }
    }

    @Test fun twoBattlesOnTheGroundFromBeginningToEnd() {
        for ((name, mine, theirs) in listOf(Triple("klein", mapOf("clone-p1" to 4, "arc-trooper" to 1), mapOf("b1" to 4)), Triple("mittel", mapOf("clone-p1" to 10, "at-te" to 2, "arc-trooper" to 2, "at-rt" to 1), mapOf("b1" to 7, "b2" to 2, "aat" to 1)))) {
            var session = GroundBattle.delegate(TestGround.battle(TestGround.orbit(units = mine, enemy = theirs)).second); val line = GroundTimeline(session)
            fun show(part: String) {
                compose.runOnUiThread { compose.activity.setContent { RepublicTheme { GroundField(session, line, GroundView(), emptySet(), 0, BattleQuality.HIGH, 0f, 0f, Modifier.fillMaxSize(), true, {}, GroundLayers(), {}, { _, _, _ -> }, null, { _, _, _ -> }) } } }
                repeat(50) { Thread.sleep(60); compose.waitForIdle() }
                picture("boden-$name-$part")
            }
            fun step() { session = GroundBattle.advance(session, 1); line.push(session); line.advance(1f) }
            var ticks = 0
            repeat(20) { step() }; show("1-beginn")
            while (session.squads.count { it.destroyed } < (if (name == "klein") 1 else 2) || session.shots.size < (if (name == "klein") 2 else 4)) { check(ticks++ < 20_000 && !session.finished) { "$name: keine Mitte" }; step() }
            show("2-mitte")
            while (!session.finished) { check(ticks++ < 60_000) { "$name: kein Ende" }; step() }
            show("3-ende")
            println("MESSWERT | SZENE BODEN | $name | ${session.squads.size} Trupps | ${session.tick} Takte | eigene übrig ${session.squads.count { it.attacker && !it.destroyed }}, Gegner ${session.squads.count { !it.attacker && !it.destroyed }}")
        }
    }
}

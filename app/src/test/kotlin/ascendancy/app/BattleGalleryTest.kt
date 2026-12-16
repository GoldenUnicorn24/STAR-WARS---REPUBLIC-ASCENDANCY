package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.ProvideArt
import ascendancy.app.battle.BattleTimeline
import ascendancy.app.ui.BattleView
import ascendancy.app.ui.Battlefield
import ascendancy.app.ui.Layers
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

/** Test scenes for the renderer, drawn by the same canvas and the same rules as in the game. They are not battles of the campaign. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class BattleGalleryTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    private fun flying(timeline: BattleTimeline) = timeline.flights.count { it.progress(timeline.clock) != null }

    /** Runs until [until] holds and draws that very moment. */
    private fun scene(name: String, start: TacticalSession, selected: Set<EntityId> = emptySet(), layers: Layers = Layers(), focus: Set<EntityId> = emptySet(),
        frames: List<Float> = listOf(0f), until: (TacticalSession, BattleTimeline) -> Boolean): TacticalSession {
        var session = start
        val timeline = BattleTimeline(session)
        var steps = 0
        while (!until(session, timeline)) { check(steps++ < 2_500) { "$name never happened" }; session = TacticalEngine.advance(session, 1); timeline.push(session); timeline.advance(1f) }
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        for ((index, skip) in frames.withIndex()) {
            repeat((skip * 10).toInt()) { if (it % 10 == 0) { session = TacticalEngine.advance(session, 1); timeline.push(session) }; timeline.advance(0.1f) }
            val view = BattleView()
            compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) {
                Battlefield(world, session, timeline, view, selected, 0, true, 0f, 0f, Modifier.fillMaxSize(), {}, layers, {}, onTap = { _, _, _ -> })
            } } } }
            repeat(12) { Thread.sleep(60); compose.waitForIdle() }
            if (focus.isNotEmpty()) { compose.runOnUiThread { view.focus(timeline, focus, 1_100f) }; compose.waitForIdle() }
            val image = compose.runOnIdle {
                val root = compose.activity.window.decorView.rootView
                Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            }
            assertTrue(image.height > image.width)
            if (System.getProperty("captureQa") == "true") {
                val folder = File("../docs/qa/v0.3.5.1").canonicalFile.apply { mkdirs() }
                File(folder, "$name${if (frames.size > 1) "-$index" else ""}.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        return session
    }

    @Test fun allClassesInOneUprightScene() {
        val republic = listOf("venator", "acclamator", "arquitens", "pelta", "consular", "cr90")
        val separatists = listOf("lucrehulk", "providence", "munificent", "recusant")
        fun side(attacker: Boolean, classes: List<String>, wings: List<String>): List<TacticalUnit> {
            val ships = classes.mapIndexed { i, kind -> TestFleet.ship(kind, attacker, if (attacker) 4_900 - (i % 2) * 1_500 else 10_600 + (i % 2) * 1_700, 700 + i * 7_600 / (classes.size - 1), id = "$attacker-$kind") }
            return ships + wings.mapIndexed { i, kind -> TestFleet.ship(kind, attacker, if (attacker) 6_700 else 8_900, 1_000 + i * 1_700, hull = 1_400, carrier = ships.first().id.value, id = "$attacker-$kind") }
        }
        val units = side(true, republic, listOf("arc-170", "v-19", "v-wing", "laat-i", "laat-c")) + side(false, separatists, listOf("vulture", "hyena"))
        assertEquals((NavalCatalog.profiles.keys + SquadronCatalog.specs.keys).map { it.value }.toSet(), units.map { it.classId.value }.toSet())
        val end = scene("19-alle-klassen", TestFleet.session(*units.toTypedArray())) { s, line -> flying(line) >= 14 && s.units.any { it.shields < it.shieldsMax } }
        assertTrue(end.units.any { it.shields < it.shieldsMax })
    }

    /** The same ship in four directions. Muzzles, hull and course have to turn together. */
    @Test fun gunsTurnWithTheShip() {
        val units = listOf(0 to (5_000 to 3_000), 900 to (5_000 to 6_500), 1_800 to (9_000 to 6_500), 2_700 to (9_000 to 3_000)).flatMapIndexed { i, (heading, at) ->
            val dx = listOf(1, 0, -1, 0)[i] * 2_900
            val dy = listOf(0, 1, 0, -1)[i] * 2_900
            listOf(TestFleet.ship("venator", true, at.first, at.second, heading, id = "v$i"), TestFleet.ship("munificent", false, at.first + dx, (at.second + dy).coerceIn(700, 8_300), (heading + 1_800) % 3_600, id = "m$i"))
        }
        scene("20-drehung-und-batterien", TestFleet.session(*units.toTypedArray()), selected = setOf(EntityId("v0")), layers = Layers(ranges = true)) { s, line -> s.tick >= 8 && flying(line) >= 8 }
    }

    /** One broadside of two large ships at close view: bolts on their way, then shield and hull hits. */
    @Test fun salvoFromMuzzleToShield() {
        val units = arrayOf(TestFleet.ship("venator", true, 5_500, 4_500, id = "v"), TestFleet.ship("providence", false, 9_600, 4_700, id = "p"))
        scene("21-salve", TestFleet.session(*units), focus = setOf(EntityId("v"), EntityId("p")), frames = listOf(0f, 3f, 3f, 4f)) { s, line -> s.tick > 20 && flying(line) >= 6 }
        scene("22-huellentreffer", TestFleet.session(*units.map { it.copy(shields = 0) }.toTypedArray()), focus = setOf(EntityId("p"))) { _, line -> line.effects.count { it.kind == ascendancy.app.battle.EffectKind.HULL } >= 3 }
        scene("23-zerstoerung", TestFleet.session(units[0], units[1].copy(shields = 0, hull = 1_500, canJump = false)), focus = setOf(EntityId("v"), EntityId("p"))) { _, line -> line.effects.any { it.kind == ascendancy.app.battle.EffectKind.EXPLOSION && (it.age(line.clock) ?: 0f) > 0.2f } }
    }

    /** Fifty against fifty: nothing is left out of the rules, only the glow is reduced. */
    @Test fun hundredShipsStayReadable() {
        val own = listOf("venator", "arquitens", "acclamator", "pelta", "cr90")
        val foe = listOf("providence", "munificent", "recusant", "lucrehulk")
        val units = (0 until 50).flatMap { i -> listOf(
            TestFleet.ship(own[i % 5], true, 6_500 - i / 10 * 1_300, 900 + i % 10 * 1_450, id = "a$i"), TestFleet.ship(foe[i % 4], false, 14_500 + i / 10 * 1_500, 900 + i % 10 * 1_450, id = "b$i")) }
        val session = TestFleet.session(*units.toTypedArray()).copy(width = 24_000, height = 15_000)
        scene("24-hundert-schiffe", session) { _, line -> flying(line) >= 60 }
    }
}

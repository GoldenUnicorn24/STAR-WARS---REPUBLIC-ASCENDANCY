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

/** One exchange of fire with all seventeen classes, drawn by the same canvas as in the game. A test scene, not a battle of the campaign. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class BattleGalleryTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    @Test fun allClassesInOneUprightScene() {
        val republic = listOf("hull.venator", "hull.acclamator", "hull.arquitens", "hull.pelta", "hull.consular", "hull.cr90")
        val separatists = listOf("hull.lucrehulk", "hull.providence", "hull.munificent", "hull.recusant")
        val wings = mapOf(true to listOf("craft.arc-170", "craft.v-19", "craft.v-wing", "craft.laat-i", "craft.laat-c"), false to listOf("craft.vulture", "craft.hyena"))
        fun side(attacker: Boolean, classes: List<String>): List<TacticalUnit> {
            val fleet = EntityId(if (attacker) "fleet.first" else "fleet.cis-raiders")
            val facing = if (attacker) 1 else -1
            val ships = classes.mapIndexed { i, kind ->
                TacticalUnit(EntityId("ship.$kind"), fleet, EntityId(kind), kind.substringAfter('.'), attacker, attacker, null,
                    x = if (attacker) 5_600 - (i % 2) * 1_500 else 8_600 + (i % 2) * 1_900, y = 700 + i * 7_600 / (classes.size - 1), hull = 5_000, hullMax = 5_000, shields = 500, shieldsMax = 500,
                    damage = 60, range = 4_200, speed = 8, reload = 14, canJump = true, headingX = facing)
            }
            return ships + wings.getValue(attacker).mapIndexed { i, kind ->
                TacticalUnit(EntityId("wing.$kind"), fleet, EntityId(kind), kind.substringAfter('.'), attacker, attacker, ships.first().id,
                    x = if (attacker) 6_700 else 7_700, y = 1_000 + i * 1_700, hull = 400, hullMax = 400, shields = 0, shieldsMax = 0, damage = 8, range = 1_400, speed = 14, reload = 9, canJump = true, headingX = facing)
            }
        }
        var session = TacticalSession(EntityId("battle.gallery"), EntityId("system.umbara"), true, 22, units = side(true, republic) + side(false, separatists))
        assertEquals((NavalCatalog.profiles.keys + SquadronCatalog.specs.keys).map { it.value }.toSet(), session.units.map { it.classId.value }.toSet())
        val timeline = BattleTimeline(session)
        fun flying() = timeline.bolts.count { it.progress(timeline.clock) != null }
        // The first moment with several bolts in the air at once.
        var steps = 0
        while (flying() < 5 && steps++ < 300) { session = TacticalEngine.advance(session, 1); timeline.push(session); timeline.advance(1f) }
        assertTrue("${flying()}", flying() >= 3)
        assertTrue(session.units.any { it.shields < it.shieldsMax })
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val view = BattleView()
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) {
            Battlefield(world, session, timeline, view, emptySet(), 0, true, 0f, 0f, Modifier.fillMaxSize(), {}, { _, _, _ -> })
        } } } }
        repeat(12) { Thread.sleep(80); compose.waitForIdle() }
        val image = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        assertTrue(image.height > image.width)
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.4.1").canonicalFile.apply { mkdirs() }
        File(folder, "19-alle-klassen.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

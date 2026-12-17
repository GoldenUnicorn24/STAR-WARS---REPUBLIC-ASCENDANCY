package ascendancy.app

import android.graphics.Bitmap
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
        frames: List<Float> = listOf(0f), quality: BattleQuality = BattleQuality.HIGH, far: Boolean = false, until: (TacticalSession, BattleTimeline) -> Boolean): TacticalSession {
        var session = start
        val timeline = BattleTimeline(session)
        BattleVfx.shared
        var steps = 0
        while (!until(session, timeline)) { check(steps++ < 2_500) { "$name never happened" }; session = TacticalEngine.advance(session, 1); timeline.push(session); timeline.advance(1f) }
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        for ((index, skip) in frames.withIndex()) {
            repeat((skip * 10).toInt()) { if (it % 10 == 0) { session = TacticalEngine.advance(session, 1); timeline.push(session) }; timeline.advance(0.1f) }
            val view = BattleView()
            compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) {
                androidx.compose.foundation.layout.Box { if (quality != BattleQuality.LOW) with(this) { SpaceBackdrop(session.systemId, view) }
                Battlefield(world, session, timeline, view, selected, 0, quality, 0f, 0f, Modifier.fillMaxSize(), {}, layers, {}, onTap = { _, _, _ -> }) }
            } } } }
            repeat(12) { Thread.sleep(60); compose.waitForIdle() }
            if (focus.isNotEmpty()) { compose.runOnUiThread { view.focus(timeline, focus, 1_100f) }; compose.waitForIdle() }
            if (far) { compose.runOnUiThread { val limits = view.range(session); view.camera = view.current(session, 0f, 0f).zoomed(0.01f, view.area.width / 2, view.area.height / 2, limits.start, limits.endInclusive) }; compose.waitForIdle() }
            val image = compose.runOnIdle {
                val root = compose.activity.window.decorView.rootView
                Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            }
            assertTrue(image.height > image.width)
            if (System.getProperty("captureQa") == "true") {
                val folder = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
                File(folder, "$name${if (frames.size > 1) "-$index" else ""}.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        return session
    }

    /**
     * Numbers for three sizes of battle: simulation, timeline and a full software drawing of the page on the test computer.
     * They compare sizes and quality levels with each other. They say nothing about the frame rate of a phone, whose graphics chip draws differently.
     */
    @Test fun threeSizesMeasured() {
        // Calculated here once more. The app does this one time per start and keeps the pictures.
        val start = System.nanoTime(); BoltTone.entries.forEach { VfxPixels.bolt(it.r, it.g, it.b); VfxPixels.glow(it.r, it.g, it.b) }; repeat(VfxPixels.FRAMES) { VfxPixels.fire(it) }; VfxPixels.ripple(); VfxPixels.smoke(); val vfx = (System.nanoTime() - start) / 1_000_000
        val loading = System.nanoTime(); val catalog = runBlocking { ArtCatalog.load(compose.activity) }; val art = (System.nanoTime() - loading) / 1_000_000
        println("MESSWERT | LADEN | Effektbilder $vfx ms | Bildverzeichnis $art ms")
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        fun side(attacker: Boolean, count: Int, wings: Int): List<TacticalUnit> {
            val hulls = if (attacker) listOf("venator", "arquitens", "acclamator", "arquitens") else listOf("providence", "munificent", "recusant", "munificent")
            val ships = List(count) { i -> TestFleet.ship(hulls[i % 4], attacker, if (attacker) 4_600 - (i / 8) * 1_400 else 10_400 + (i / 8) * 1_400, 700 + (i % 8) * 1_080, id = "$attacker-$i") }
            return ships + List(wings) { i -> TestFleet.ship(if (attacker) listOf("v-19", "arc-170")[i % 2] else listOf("vulture", "hyena")[i % 2], attacker, if (attacker) 6_600 else 8_800, 900 + (i % 9) * 930, hull = 1_400, carrier = ships.first().id.value, id = "$attacker-wing-$i") }
        }
        for ((name, ships, wings) in listOf(Triple("klein", 2, 1), Triple("mittel", 7, 4), Triple("groß", 20, 8))) {
            var session = TacticalEngine.delegate(TestFleet.session(*(side(true, ships, wings) + side(false, ships, wings)).toTypedArray()))
            val timeline = BattleTimeline(session)
            val ticking = System.nanoTime()
            repeat(200) { session = TacticalEngine.advance(session, 1); timeline.push(session); timeline.advance(1f) }
            val tick = (System.nanoTime() - ticking) / 200_000
            for (quality in BattleQuality.entries) {
                val view = BattleView()
                compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) { Battlefield(world, session, timeline, view, emptySet(), 0, quality, 0f, 0f, Modifier.fillMaxSize(), {}, Layers(), {}, onTap = { _, _, _ -> }) } } } }
                repeat(6) { Thread.sleep(60); compose.waitForIdle() }
                val times = compose.runOnIdle {
                    val root = compose.activity.window.decorView.rootView
                    val image = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                    List(24) { timeline.advance(0.05f); root.invalidate(); val t = System.nanoTime(); root.draw(Canvas(image)); (System.nanoTime() - t) / 1_000 }.drop(4).sorted()
                }
                val heap = Runtime.getRuntime().let { (it.totalMemory() - it.freeMemory()) / (1024 * 1024) }
                println("MESSWERT | GEFECHT | $name | ${session.units.size} Einheiten | $quality | Takt $tick µs | Zeichnen Mitte ${times[times.size / 2] / 1000.0} ms, langsamste ${times.last() / 1000.0} ms | ${timeline.effects.size} Effekte, ${flying(timeline)} Geschosse | Speicher $heap MB")
            }
        }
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
        scene("23-zerstoerung", TestFleet.session(units[0], units[1].copy(shields = 0, hull = 1_500, canJump = false), TestFleet.ship("arquitens", true, 12_400, 5_600, 1_800, id = "x"),
            // A second enemy far away. Otherwise the battle is over with the first loss and the picture runs on by itself.
            TestFleet.ship("munificent", false, 15_300, 8_200, id = "m")), focus = setOf(EntityId("v"), EntityId("x")), frames = listOf(0f, 5f, 12f)) { _, line -> line.effects.any { it.kind == ascendancy.app.battle.EffectKind.EXPLOSION && (it.age(line.clock) ?: 0f) > 0.2f } }
    }

    /** Fighters meet, bombers launch torpedoes, close defense answers. */
    @Test fun squadronsAndTorpedoes() {
        val units = arrayOf(TestFleet.ship("venator", true, 5_200, 4_500, id = "v"), TestFleet.ship("arquitens", true, 6_100, 6_200, id = "a"), TestFleet.ship("munificent", false, 10_200, 4_300, id = "m"),
            TestFleet.ship("v-19", true, 7_000, 4_200, hull = 1_400, carrier = "v", id = "w1"), TestFleet.ship("arc-170", true, 7_100, 5_000, hull = 1_900, carrier = "v", id = "w2"),
            TestFleet.ship("vulture", false, 8_300, 4_400, hull = 1_700, carrier = "m", id = "w3"), TestFleet.ship("hyena", false, 8_500, 5_100, hull = 1_300, carrier = "m", id = "w4"))
        scene("25-staffeln", TestFleet.session(*units), focus = units.map { it.id }.toSet(), frames = listOf(0f, 4f, 4f)) { s, line -> s.tick > 12 && line.flights.any { it.salvo.type.guided && it.progress(line.clock) != null } }
        scene("26-sparsam", TestFleet.session(*units), focus = units.map { it.id }.toSet(), quality = BattleQuality.LOW) { s, line -> s.tick > 12 && flying(line) >= 5 }
    }

    /** The moment the shield of a ship breaks. */
    @Test fun shieldsBreakDown() {
        val weak = TestFleet.ship("providence", false, 9_200, 4_700, id = "p").let { it.copy(shields = it.shieldsMax / 12, weapons = it.weapons.mapIndexed { i, gun -> gun.copy(out = i % 3 == 0) }) }
        scene("27-schildueberlastung", TestFleet.session(TestFleet.ship("venator", true, 5_500, 4_500, id = "v"), weak), focus = setOf(EntityId("v"), EntityId("p"))) { _, line ->
            line.effects.any { it.kind == ascendancy.app.battle.EffectKind.OVERLOAD && (it.age(line.clock) ?: 0f) > 0.15f } }
    }

    /** A recording: eight seconds of a battle between two small fleets, frame by frame from the running drawing code. */
    @Test fun recordingOfABattle() {
        if (System.getProperty("captureQa") != "true") return
        BattleVfx.shared
        val units = arrayOf(TestFleet.ship("venator", true, 4_900, 3_900, id = "v"), TestFleet.ship("arquitens", true, 6_000, 6_300, id = "a"),
            TestFleet.ship("providence", false, 10_300, 4_300, id = "p").let { it.copy(shields = it.shieldsMax / 3) }, TestFleet.ship("munificent", false, 9_700, 6_600, id = "m").copy(shields = 0, hull = 4_200, canJump = false),
            TestFleet.ship("v-19", true, 6_600, 4_600, hull = 1_400, carrier = "v", id = "w1"), TestFleet.ship("arc-170", true, 6_500, 5_300, hull = 1_900, carrier = "v", id = "w2"),
            TestFleet.ship("vulture", false, 8_700, 4_900, hull = 1_700, carrier = "p", id = "w3"), TestFleet.ship("hyena", false, 8_800, 5_500, hull = 1_300, carrier = "p", id = "w4"))
        var session = TestFleet.session(*units)
        val timeline = BattleTimeline(session)
        repeat(26) { session = TacticalEngine.advance(session, 1); timeline.push(session); timeline.advance(1f) }
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val view = BattleView()
        val shown = androidx.compose.runtime.mutableStateOf(session)
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) {
            androidx.compose.foundation.layout.Box { SpaceBackdrop(shown.value.systemId, view)
            Battlefield(world, shown.value, timeline, view, emptySet(), 0, BattleQuality.HIGH, 0f, 0f, Modifier.fillMaxSize(), {}, Layers(), {}, onTap = { _, _, _ -> }) }
        } } } }
        repeat(14) { Thread.sleep(60); compose.waitForIdle() }
        compose.runOnUiThread { view.focus(timeline, units.map { it.id }.toSet(), 1_100f) }
        val folder = File("../docs/qa/v0.3.6/film").canonicalFile.apply { mkdirs() }
        repeat(160) { frame ->
            if (frame % 2 == 0) { session = TacticalEngine.advance(session, 1); timeline.push(session) }
            timeline.advance(0.5f)
            compose.runOnUiThread { shown.value = session.copy(log = listOf("$frame")) }
            compose.waitForIdle()
            val image = compose.runOnIdle {
                val root = compose.activity.window.decorView.rootView
                Bitmap.createBitmap(root.width / 3, root.height / 3, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); c.scale(1 / 3f, 1 / 3f); root.draw(c) }
            }
            File(folder, "%03d.png".format(frame)).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Fifty against fifty: nothing is left out of the rules, only the glow is reduced. */
    @Test fun hundredShipsStayReadable() {
        val own = listOf("venator", "arquitens", "acclamator", "pelta", "cr90")
        val foe = listOf("providence", "munificent", "recusant", "lucrehulk")
        val units = (0 until 50).flatMap { i -> listOf(
            TestFleet.ship(own[i % 5], true, 6_500 - i / 10 * 1_300, 900 + i % 10 * 1_450, id = "a$i"), TestFleet.ship(foe[i % 4], false, 14_500 + i / 10 * 1_500, 900 + i % 10 * 1_450, id = "b$i")) }
        val session = TestFleet.session(*units.toTypedArray()).copy(width = 24_000, height = 15_000)
        scene("24-hundert-schiffe", session) { _, line -> flying(line) >= 60 }
        scene("28-fernansicht", session, far = true) { _, line -> flying(line) >= 60 }
    }

    /** The card a battle begins with, from a campaign that was really played up to that battle. */
    @Test fun briefingBeforeTheFirstShot() {
        val umbara = EntityId("system.umbara"); var n = 0
        var w = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        fun run(o: ascendancy.simulation.Order) { w = (ascendancy.simulation.Simulation.dispatch(w, o) as ascendancy.simulation.OrderResult.Applied).world }
        val own = w.fleets.first { w.canCommand(w.playerId, it) && w.shipsByFleet[it.id].orEmpty().size > 1 }.id
        // Whoever is on board already stays there.
        if (w.player.aboard != own) (ascendancy.simulation.Simulation.dispatch(w, ascendancy.simulation.SocietyOrder.Board(EntityId("cmd.g${n++}"), w.playerId, own)) as? ascendancy.simulation.OrderResult.Applied)?.let { w = it.world }
        run(ascendancy.simulation.MilitaryOrder.IssueMission(EntityId("cmd.g${n++}"), w.playerId, own, MissionKind.ATTACK, umbara))
        while (w.battles.none { own in it.attackerFleetIds + it.defenderFleetIds }) { check(n++ < 400); w = ascendancy.simulation.Simulation.advance(w, 4, true).world }
        run(ascendancy.simulation.TacticalOrder.Begin(EntityId("cmd.g.begin"), w.playerId, w.battles.first { own in it.attackerFleetIds + it.defenderFleetIds }.id))
        val text = ascendancy.app.ui.briefing(w, w.tactical!!)!!
        assertTrue(text.toString(), "Umbara" in text.aim && Regex("[1-9].*Schiff").containsMatchIn(text.own) && Regex("[1-9].*Schiff").containsMatchIn(text.foe))
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }; val view = BattleView(); val session = w.tactical!!
        compose.runOnUiThread { compose.activity.setContent { RepublicTheme { ProvideArt(catalog) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), androidx.compose.ui.Alignment.Center) {
            with(this) { SpaceBackdrop(umbara, view) }
            Battlefield(w, session, BattleTimeline(session), view, emptySet(), 0, BattleQuality.HIGH, 0f, 0f, Modifier.fillMaxSize(), {}, Layers(), {}, onTap = { _, _, _ -> })
            ascendancy.app.ui.BriefingCard(w, session, Modifier, {}, {})
        } } } } }
        repeat(12) { Thread.sleep(60); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        File(File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }, "41-briefing.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

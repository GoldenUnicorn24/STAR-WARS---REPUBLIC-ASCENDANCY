package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.ProvideArt
import ascendancy.app.battle.BattleTimeline
import ascendancy.app.battle.SpriteCatalog
import ascendancy.app.battle.SpriteLoader
import ascendancy.app.ui.*
import ascendancy.data.SaveCodec
import ascendancy.designsystem.Republic
import ascendancy.designsystem.RepublicTheme
import ascendancy.model.*
import ascendancy.simulation.*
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
import kotlin.math.abs

/**
 * End-to-end verification of the 2D Hardpoint & Weapon System across all 10 capital ship classes:
 * hull alpha-mask placement, firing-sector math, Venator vs. Acclamator differentiation,
 * live combat rules, legacy save migration, and visual QA captures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class HardpointSystemTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)

    @Test fun everyShipHardpointLandsOnOpaqueHullPixels() {
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        for ((classId, profile) in WeaponCatalog.ships) {
            val path = SpriteCatalog.path(catalog, classId)
            assertNotNull("tactical sprite path missing for ${classId.value}", path)
            val sprite = runBlocking { SpriteLoader.load(compose.activity, path!!) }
            assertNotNull("tactical sprite missing for ${classId.value}", sprite)
            val bitmap = sprite!!.image.asAndroidBitmap()
            val measuredAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
            assertEquals("aspect mismatch for ${classId.value}", measuredAspect, profile.aspect, 0.03f)
            for (hp in profile.hardpoints) {
                val px = (hp.normalizedX * (bitmap.width - 1)).toInt().coerceIn(0, bitmap.width - 1)
                val py = (hp.normalizedY * (bitmap.height - 1)).toInt().coerceIn(0, bitmap.height - 1)
                val alpha = android.graphics.Color.alpha(bitmap.getPixel(px, py))
                assertTrue(
                    "${classId.value}/${hp.id} at (${hp.normalizedX}, ${hp.normalizedY}) landed on transparent pixel alpha=$alpha",
                    alpha >= 180,
                )
            }
        }
    }

    @Test fun venatorAndAcclamatorHaveDistinctCredibleArmament() {
        val venator = WeaponCatalog.ships.getValue(EntityId("hull.venator"))
        val acclamator = WeaponCatalog.ships.getValue(EntityId("hull.acclamator"))

        // Venator is visibly heavier and more complex than Acclamator.
        assertTrue("Venator needs substantially more hardpoints", venator.hardpoints.size >= acclamator.hardpoints.size + 6)
        assertEquals("Venator has 8 DBY-827 heavy turbolasers", 8, venator.hardpoints.count { it.category == HardpointCategory.HEAVY_TURBOLASER })
        assertEquals("Acclamator has no heavy capital turbolasers", 0, acclamator.hardpoints.count { it.category == HardpointCategory.HEAVY_TURBOLASER })
        assertTrue("Venator has no centerline row of hardpoints", venator.hardpoints.none { abs(it.normalizedX - 0.5f) < 0.05f })
        assertTrue("Venator outranges Acclamator", venator.mainRange > acclamator.mainRange)

        // Lucrehulk ring geometry: no hardpoint floating inside the hollow ring gap (0.26..0.36 or 0.64..0.74 around mid-ring y=0.35..0.68).
        val lucrehulk = WeaponCatalog.ships.getValue(EntityId("hull.lucrehulk"))
        assertTrue(
            "Lucrehulk hardpoints stay on ring/core, not empty gap",
            lucrehulk.hardpoints.none { hp ->
                hp.normalizedY in 0.32f..0.68f && (hp.normalizedX in 0.26f..0.36f || hp.normalizedX in 0.64f..0.74f)
            },
        )
    }

    @Test fun firingSectorWrapAroundAndTargetTypesWorkAccurately() {
        val bow = Hardpoint("bow", "Bug", WeaponType.HEAVY_TURBOLASER, HardpointCategory.HEAVY_TURBOLASER, MountPosition.FORE, 0.5f, 0.1f, -25, 25, 8_500, 40, 100, 0, TargetType.CAPITAL)
        assertTrue(bow.bears(0) && bow.bears(-25) && bow.bears(25))
        assertFalse(bow.bears(26) || bow.bears(-26) || bow.bears(180))

        val aft = Hardpoint("aft", "Heck", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE, MountPosition.AFT, 0.5f, 0.9f, 110, 250, 1_850, 9, 10, 0, TargetType.FIGHTER)
        assertTrue(aft.bears(180) && aft.bears(-180) && aft.bears(120) && aft.bears(-120))
        assertFalse(aft.bears(0) || aft.bears(90) || aft.bears(-90))

        val portAft = Hardpoint("pa", "Backbord-Achtern", WeaponType.POINT_DEFENSE, HardpointCategory.POINT_DEFENSE, MountPosition.AFT, 0.2f, 0.8f, -215, -65, 1_850, 9, 10, 0, TargetType.FIGHTER)
        assertTrue(portAft.bears(-140) && portAft.bears(180) && portAft.bears(-70))
        assertFalse(portAft.bears(0) || portAft.bears(90))
    }

    @Test fun legacyBatterySaveMigratesCleanlyToHardpoints() {
        var world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        var seq = 1
        fun run(order: Order) {
            val result = Simulation.dispatch(world, order)
            assertTrue("order $order refused: $result", result is OrderResult.Applied)
            world = (result as OrderResult.Applied).world
        }
        val fleet = EntityId("fleet.first")
        if (TravelRules.board(world, world.playerId, fleet) == null) {
            run(SocietyOrder.Board(EntityId("cmd.hp-${seq++}"), world.playerId, fleet))
        }
        run(MilitaryOrder.IssueMission(EntityId("cmd.hp-${seq++}"), world.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara")))
        while (world.battles.none { WarDesk.concerns(world, it.attackerFleetIds + it.defenderFleetIds) }) world = Simulation.advance(world, 100, true).world
        run(TacticalOrder.Begin(EntityId("cmd.hp-${seq++}"), world.playerId, world.battles.single { WarDesk.concerns(world, it.attackerFleetIds + it.defenderFleetIds) }.id))
        val begun = checkNotNull(world.tactical)
        val legacyUnits = begun.units.map { unit ->
            unit.copy(weapons = listOf(BatteryState("legacy.heavy.port", cooldown = 5, ammo = 0, out = false, step = 1), BatteryState("legacy.torpedo", cooldown = 0, ammo = 12, out = false, step = 0)))
        }
        val legacyWorld = world.copy(tactical = begun.copy(units = legacyUnits))
        val decoded = SaveCodec.decode(SaveCodec.encode(legacyWorld))
        assertTrue("legacy save flagged for backup/migration", decoded.needsBackup)
        val migrated = checkNotNull(decoded.world.tactical)
        for (unit in migrated.units) {
            val profile = WeaponCatalog.of(unit.classId)
            assertEquals(profile.hardpoints.map { it.id }, unit.weapons.map { it.id })
        }
        val advanced = TacticalEngine.advance(TacticalEngine.delegate(migrated), 60)
        assertEquals(60, advanced.tick)
    }

    @Test fun renderHardpointQaCaptures() {
        val catalog = runBlocking { ArtCatalog.load(compose.activity) }
        // Pre-warm trimmed tactical sprites in ArtworkMemoryCache so every QA capture renders full ship art on frame 1.
        runBlocking {
            for (classId in WeaponCatalog.ships.keys) {
                SpriteCatalog.path(catalog, classId)?.let { SpriteLoader.load(compose.activity, it) }
            }
        }
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())

        // 1) Venator vs Acclamator side-by-side blueprint with selected hardpoint arc & inspector
        val venator = WeaponCatalog.ships.getValue(EntityId("hull.venator"))
        val acclamator = WeaponCatalog.ships.getValue(EntityId("hull.acclamator"))
        val venatorPick = venator.byId.getValue("heavy.2.starboard")
        val acclamatorPick = acclamator.byId.getValue("quad.1.port")
        captureSurface("25-hardpoints-venator-vs-acclamator") {
            RepublicTheme {
                ProvideArt(catalog) {
                    Column(Modifier.fillMaxSize().background(Republic.Oled).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("VENATOR (18 HARDPOINTS) VS. ACCLAMATOR (9 HARDPOINTS)", style = MaterialTheme.typography.labelLarge, color = Republic.Blue)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Venator-Klasse", style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                                Blueprint(venator, venatorPick)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Acclamator-Klasse", style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                                Blueprint(acclamator, acclamatorPick)
                            }
                        }
                        HardpointInspectorCard(venatorPick, supplyPct = 100)
                        HardpointInspectorCard(acclamatorPick, supplyPct = 100)
                    }
                }
            }
        }

        // 2) Contact sheet of all 10 ship classes
        val allTen = listOf(
            "hull.venator", "hull.acclamator", "hull.arquitens", "hull.pelta", "hull.consular",
            "hull.cr90", "hull.providence", "hull.munificent", "hull.recusant", "hull.lucrehulk",
        ).map { WeaponCatalog.ships.getValue(EntityId(it)) }
        captureSurface("26-hardpoints-alle-10-klassen") {
            RepublicTheme {
                ProvideArt(catalog) {
                    Column(Modifier.fillMaxSize().background(Republic.Oled).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ALLE 10 SCHIFFSKLASSEN · HARDPOINT-LAYOUTS", style = MaterialTheme.typography.labelLarge, color = Republic.Blue)
                        for (pair in allTen.chunked(2)) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (profile in pair) {
                                    Box(Modifier.weight(1f).fillMaxHeight()) {
                                        Blueprint(profile, null)
                                        Text(
                                            "${className(profile.classId)} (${profile.hardpoints.size})",
                                            Modifier.align(Alignment.TopStart).padding(6.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Republic.Paper,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3) Live 2D tactical screen with inspected hardpoint firing sector, range arc, live cooldown, and Star Wars salvos
        var session = TestFleet.session(
            TestFleet.ship("venator", true, 5_200, 4_500, id = "v1"),
            TestFleet.ship("acclamator", true, 4_300, 6_000, id = "a1"),
            TestFleet.ship("providence", false, 9_800, 4_700, id = "p1"),
            TestFleet.ship("munificent", false, 10_200, 6_100, id = "m1"),
            seed = 19,
        )
        val timeline = BattleTimeline(session)
        repeat(80) {
            session = TacticalEngine.advance(session, 1)
            timeline.push(session)
            timeline.advance(1f)
        }
        val selectedVenator = session.unitsById.getValue(EntityId("v1"))
        val inspectedHp = venator.byId.getValue("heavy.2.starboard")
        val liveState = selectedVenator.weapons.first { it.id == inspectedHp.id }
        val targetName = liveState.target?.let { session.unitsById[it]?.name }
        val view = BattleView()
        captureSurface("27-tactical-hardpoint-inspector", afterSettle = {
            view.focus(timeline, setOf(EntityId("v1"), EntityId("p1")), 1_000f)
        }) {
            RepublicTheme {
                ProvideArt(catalog) {
                    Box(Modifier.fillMaxSize().background(Republic.Oled)) {
                        Battlefield(
                            world = world,
                            session = session,
                            timeline = timeline,
                            view = view,
                            selected = setOf(EntityId("v1")),
                            speed = 0,
                            quality = ascendancy.app.battle.BattleQuality.HIGH,
                            top = 0f,
                            bottom = 260f,
                            modifier = Modifier.fillMaxSize(),
                            shown = {},
                            layers = Layers(ranges = false, targets = false, meter = false, hardpoints = true),
                            inspectedHardpoint = inspectedHp.id,
                            onTap = { _, _, _ -> },
                        )
                        Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                            HardpointInspectorCard(
                                hardpoint = inspectedHp,
                                liveState = liveState,
                                targetName = targetName,
                                onClose = {},
                            )
                        }
                    }
                }
            }
        }
    }

    private fun captureSurface(name: String, afterSettle: () -> Unit = {}, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.runOnUiThread { compose.activity.setContent(content = content) }
        repeat(10) { Thread.sleep(50); compose.waitForIdle() }
        compose.runOnUiThread { afterSettle() }
        compose.waitForIdle()
        val image = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        assertTrue(image.width > 0 && image.height > 0)
        if (System.getProperty("captureQa") == "true") {
            val folder = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
            File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

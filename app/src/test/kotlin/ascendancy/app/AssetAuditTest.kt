package ascendancy.app

import androidx.test.core.app.ApplicationProvider
import ascendancy.app.art.ArtCatalog
import ascendancy.app.battle.SpriteCatalog
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Asks for every object of the running game whether it has a picture of its own, and holds on to the exact gaps. Whoever delivers
 * one of the missing pictures takes its line out here. Nothing may be missing without being named in docs/V0.4.0_ASSET_AUDIT.md and in ASCENDANCY_V0.4_Missing_Assets.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AssetAuditTest {
    private val worlds = emptySet<String>()
    // V0.4.3.1: the six craft and nine ground top views were delivered and registered as tactical variants.
    private val topViews = emptySet<String>()
    private val groundViews = emptySet<String>()

    @Test fun theGapsAreExactlyTheKnownOnes() = runBlocking {
        val catalog = ArtCatalog.load(ApplicationProvider.getApplicationContext())
        val world = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        assertEquals(71, world.systems.size); assertEquals(145, world.bodies.size)
        assertEquals(worlds, world.bodies.filter { it.kind in setOf(BodyKind.PLANET, BodyKind.MOON) && catalog.resolveBody(it) == null }.map { it.id.value }.toSet())
        assertEquals(emptySet<String>(), world.systems.filter { catalog.resolvePlanet(it.id) == null }.map { it.id.value }.toSet())
        val classes = NavalCatalog.profiles.keys + SquadronCatalog.specs.keys
        assertEquals(17, classes.size)
        assertEquals(topViews, classes.filter { SpriteCatalog.path(catalog, it) == null }.map { it.value }.toSet())
        // Every unit on the ground has a picture for its card and a mark of its own on the map.
        assertEquals(9, GroundUnitCatalog.specs.size)
        for (unit in GroundUnitCatalog.specs.values) {
            assertNotNull(unit.name, catalog.resolveUnit(unit.artwork, "thumbnail"))
            assertTrue(unit.name, unit.id in SquadCatalog.profiles)
        }
        // On the map drawn figures stand in for nine top views. A delivered one would be used at once, a picture from the side never.
        assertEquals(groundViews, GroundUnitCatalog.specs.keys.filter { SpriteCatalog.path(catalog, it) == null }.map { it.value }.toSet())
        for (file in listOf("../docs/V0.4.0_ASSET_AUDIT.md", "../ASCENDANCY_V0.4_Missing_Assets.txt")) { val text = java.io.File(file).readText()
            for (id in worlds + topViews + groundViews) assertTrue("$id fehlt in $file", text.contains(id.substringAfter('.'))) }
        println("MESSWERT | GRAFIK | ${catalog.count()} Dateien | Welten ohne Bild ${worlds.size} | Draufsichten ${classes.size - topViews.size} von ${classes.size} | Bodeneinheiten ${GroundUnitCatalog.specs.size} mit Bild, ${9 - groundViews.size} mit Draufsicht")
    }
}

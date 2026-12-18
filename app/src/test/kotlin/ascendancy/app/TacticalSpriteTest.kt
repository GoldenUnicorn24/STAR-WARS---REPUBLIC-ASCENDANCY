package ascendancy.app

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.art.ArtCatalog
import ascendancy.app.battle.*
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The reviewed top views through the same loader and draw call as the battle, checked on pixels. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TacticalSpriteTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val expected = listOf("hull.venator", "hull.acclamator", "hull.arquitens", "hull.pelta", "hull.consular", "hull.cr90", "hull.providence",
        "hull.munificent", "hull.recusant", "hull.lucrehulk", "craft.arc-170",
        "craft.v-19", "craft.v-wing", "craft.laat-i", "craft.laat-c", "craft.vulture", "craft.hyena",
        "unit.clone-p1", "unit.clone-p2", "unit.arc-trooper", "unit.at-rt", "unit.at-te", "unit.b1", "unit.b2", "unit.droideka", "unit.aat").map(::EntityId)

    private fun draw(sprite: TacticalSprite, rotation: Float): Bitmap {
        val image = ImageBitmap(400, 400)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(400f, 400f)) { sprite(sprite, Offset(200f, 200f), rotation, 300f) }
        return image.asAndroidBitmap()
    }
    private fun Bitmap.solid(x: Int, y: Int) = getPixel(x, y) ushr 24 > 60
    private fun Bitmap.box(): IntArray { var l = 400; var r = -1; var t = 400; var b = -1
        for (y in 0 until 400) for (x in 0 until 400) if (solid(x, y)) { l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y) }
        return intArrayOf(l, t, r, b) }

    @Test fun everyReviewedTopViewIsDrawnForItsOwnClass() = runBlocking {
        val catalog = ArtCatalog.load(context)
        val classes = NavalCatalog.profiles.keys + SquadronCatalog.specs.keys + GroundUnitCatalog.specs.keys
        assertEquals(expected.toSet(), classes.filter { SpriteCatalog.path(catalog, it) != null }.toSet())
        assertEquals(26, expected.map { SpriteCatalog.path(catalog, it) }.distinct().size)
        for (id in expected) {
            val key = id.value.substringAfter('.')
            val path = SpriteCatalog.path(catalog, id)!!
            val folder = if (id.value.startsWith("unit.")) "units" else "ships"
            assertEquals("art/$folder/$key-tactical.webp", path)
            val sprite = checkNotNull(SpriteLoader.load(context, path)) { key }
            val up = draw(sprite, 0f)
            val (l, t, r, b) = up.box().toList()
            // Proportions survive, the picture is centered on its pivot and has no background of its own.
            assertEquals(key, 300f, (b - t + 1).toFloat(), 4f)
            assertEquals(key, sprite.aspect, (r - l + 1f) / (b - t + 1f), 0.05f)
            assertEquals(key, 200f, (l + r) / 2f, 3f)
            assertEquals(key, 200f, (t + b) / 2f, 3f)
            assertEquals("$key corner", 0, up.getPixel(l, t) ushr 24)
            assertEquals("$key corner", 0, up.getPixel(2, 2) ushr 24)
            // A picture has many shades. A filled outline has two or three.
            val shades = HashSet<Int>()
            for (y in t..b step 2) for (x in l..r step 2) if (up.solid(x, y)) shades += up.getPixel(x, y) and 0xF8F8F8
            assertTrue("$key ${shades.size}", shades.size > 60)
            // Turning by quarters turns the box with it.
            for (angle in listOf(90f, 180f, 270f)) {
                val turned = draw(sprite, angle).box()
                val (w, h) = (turned[2] - turned[0]) to (turned[3] - turned[1])
                val (ew, eh) = if (angle == 180f) (r - l) to (b - t) else (b - t) to (r - l)
                assertEquals("$key $angle", ew.toFloat(), w.toFloat(), 4f); assertEquals("$key $angle", eh.toFloat(), h.toFloat(), 4f)
            }
        }
    }

    @Test fun theNarrowBowPointsWhereTheShipFlies() = runBlocking {
        val catalog = ArtCatalog.load(context)
        // Both have a slim bow and a wide stern: the Consular very clearly, the Venator by half.
        val ships = listOf("hull.consular" to 2f, "hull.venator" to 1.5f).map { (id, factor) -> checkNotNull(SpriteLoader.load(context, SpriteCatalog.path(catalog, EntityId(id))!!)) to factor }
        val camera = BattleCamera.fit(1000f, 2000f, 0f, 0f, true, listOf(0f to 0f, 16_000f to 9_000f), 0f, 1f)
        fun mass(image: Bitmap, dx: Int, dy: Int): Int { var n = 0
            for (y in 0 until 400) for (x in 0 until 400) if (image.solid(x, y) && ((x - 200) * dx + (y - 200) * dy) > 90) n++
            return n }
        // Heading on the field, and the direction it has on an upright screen.
        for ((heading, screen) in listOf((1f to 0f) to (0 to -1), (0f to 1f) to (1 to 0), (-1f to 0f) to (0 to 1), (0f to -1f) to (-1 to 0))) {
            for ((ship, factor) in ships) {
                val image = draw(ship, camera.rotation(heading.first, heading.second))
                assertTrue("$heading", mass(image, screen.first, screen.second) * factor < mass(image, -screen.first, -screen.second))
            }
        }
    }

    @Test fun everyCraftAndGroundUnitHasItsOwnReviewedTopView() = runBlocking {
        val catalog = ArtCatalog.load(context)
        val added = (SquadronCatalog.specs.keys + GroundUnitCatalog.specs.keys) - expected.toSet()
        assertEquals(emptySet<EntityId>(), added)
        val paths = (SquadronCatalog.specs.keys + GroundUnitCatalog.specs.keys).map { SpriteCatalog.path(catalog, it) }
        assertTrue(paths.all { it != null && it.endsWith("-tactical.webp") })
        assertEquals(paths.size, paths.distinct().size)
    }

    @Test fun aClassWithoutATopViewNeverBorrowsAPerspectivePicture() = runBlocking {
        val catalog = ArtCatalog.load(context)
        // Every craft and unit asset that has no tactical variant must resolve to nothing, never to hero or cutout.
        val assets = (SquadronCatalog.specs.values.map { it.artwork } + GroundUnitCatalog.specs.values.map { it.artwork }).distinct()
        for (asset in assets) {
            if (catalog.meta(asset, "tactical") == null) {
                val classIds = (SquadronCatalog.specs.keys + GroundUnitCatalog.specs.keys).filter { SpriteCatalog.asset(it) == asset }
                assertTrue(asset.value, classIds.all { SpriteCatalog.path(catalog, it) == null })
            }
        }
        assertNull(SpriteCatalog.path(catalog, EntityId("craft.does-not-exist")))
    }

    @Test fun sizesFollowTheClasses() {
        val order = listOf("hull.consular", "hull.cr90", "hull.pelta", "hull.arquitens", "hull.acclamator", "hull.munificent", "hull.recusant", "hull.venator", "hull.lucrehulk").map { UnitSize.of(EntityId(it)) }
        assertEquals(order.sorted(), order)
        assertTrue(UnitSize.of(EntityId("craft.arc-170")) < order.first() / 1.5f)
    }
}

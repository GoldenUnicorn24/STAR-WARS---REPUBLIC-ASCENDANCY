package ascendancy.data

import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import ascendancy.model.CommanderDraft
import ascendancy.model.EntityId
import ascendancy.model.commander
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Base64
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RepositoryAndPortraitTest {
    @Test
    fun twoCampaignsSamePlayerIdKeepDistinctPortraitsAfterRestoreAndRemoval() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "identity-${UUID.randomUUID()}.db"
        val repository = CampaignRepository(context, name)
        try {
            val draft = CommanderDraft("Raen Sol", EntityId("system.naboo"), 28, "sie/ihr")
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLUE)
            val first = PortraitImporter.encodeCrop(bitmap)
            bitmap.eraseColor(Color.GREEN)
            val second = PortraitImporter.encodeCrop(bitmap)
            assertNotEquals(first, second)
            val a = ascendancy.model.LifePath.GAR.draft().copy(name = "Ari Sol", portrait = first)
            val b = ascendancy.model.OriginDraft(name = "Ina Sol", portrait = second, catalog = 2)
            repository.saveOriginDraft(a)
            repository.switchDrafts()
            assertNull(repository.loadOriginDraft())
            repository.saveOriginDraft(b)
            repository.switchDrafts()
            assertEquals(a, repository.loadOriginDraft())
            assertEquals(b, repository.loadOriginDraft(other = true))
            repository.start(draft.copy(portrait = first))
            val one = repository.save("Blau")
            repository.start(draft.copy(portrait = second))
            val two = repository.save("Grün")
            assertEquals(first, repository.preview(one.id)?.portrait)
            assertEquals(second, repository.world.value?.portrait)
            repository.updatePortrait(null)
            assertNull(repository.world.value?.portrait)
            val exported = java.io.File(context.cacheDir, "$name.json")
            val uri = android.net.Uri.fromFile(exported)
            repository.export(one.id, uri)
            val imported = repository.import(uri)
            exported.delete()
            assertEquals(first, repository.preview(imported.id)?.portrait)
            repository.restore(one.id)
            assertEquals(first, repository.world.value?.portrait)
            repository.restore(two.id)
            assertEquals(second, repository.world.value?.portrait)
        } finally {
            repository.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun companionPictureStaysWithItsPersonAndCampaign() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "companion-${UUID.randomUUID()}.db"
        val repository = CampaignRepository(context, name)
        try {
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
            val (mine, theirs, replaced) = listOf(Color.BLUE, Color.GREEN, Color.RED).map { bitmap.eraseColor(it); PortraitImporter.encodeCrop(bitmap) }
            val companion = ascendancy.model.CompanionDraft(name = "Mira Vale", portrait = theirs)
            val draft = ascendancy.model.LifePath.CITIZEN.draft().copy(name = "Ari Sol", portrait = mine,
                circle = ascendancy.model.CircleMode.PARTNER, companion = companion)
            val person = ascendancy.model.Encounters.companion
            repository.saveOriginDraft(draft)
            assertEquals(draft, repository.loadOriginDraft())
            repository.start(draft.commander())
            val first = repository.save("Mit Mira")
            repository.updatePortrait(person, replaced)
            assertEquals(mine, repository.world.value?.portrait)
            assertEquals(replaced, repository.world.value?.portraits?.get(person))
            repository.updatePortrait(person, null)
            assertEquals(mine, repository.world.value?.portrait)
            assertNull(repository.world.value?.portraits?.get(person))
            repository.start(ascendancy.model.LifePath.CITIZEN.draft().copy(name = "Ina Sol").commander())
            assertTrue(repository.world.value!!.portraits.isEmpty())
            assertFalse(person in repository.world.value!!.peopleById)
            val exported = java.io.File(context.cacheDir, "$name.json")
            repository.export(first.id, android.net.Uri.fromFile(exported))
            val imported = repository.import(android.net.Uri.fromFile(exported))
            exported.delete()
            repository.restore(imported.id)
            assertEquals(mine, repository.world.value?.portrait)
            assertEquals(theirs, repository.world.value?.portraits?.get(person))
        } finally {
            repository.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migratingAnAutoSlotKeepsItsOriginalBytesAndLoadsTheNewFormat() = runBlocking {
        migrate(legacyFixture())
        migrate(formatThreeFixture())
    }

    private suspend fun migrate(original: ByteArray) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-${UUID.randomUUID()}.db"
        SaveDatabase(context, name).use { db ->
            db.writableDatabase.execSQL(
                "INSERT INTO saves(name, kind, hour, saved_at, data) VALUES (?, ?, ?, ?, ?)",
                arrayOf("Vor Migration", "AUTO", 8L, 1L, original),
            )
        }
        val repository = CampaignRepository(context, name)
        try {
            assertTrue(repository.resumeLatest().loaded)
            assertEquals("Raen Sol", repository.world.value?.player?.name)
            val backup = repository.slots().single { it.kind == SaveKind.RECOVERY }
            val migrated = repository.slots().first { it.kind == SaveKind.AUTO }
            SaveDatabase(context, name).use { db ->
                assertArrayEquals(original, db.read(backup.id)?.bytes)
                assertEquals(SaveCodec.VERSION, SaveCodec.decode(checkNotNull(db.read(migrated.id)).bytes).sourceVersion)
            }
        } finally {
            repository.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun rotatingAutosavesManualSlotsCorruptionRecoveryAndPortraitUpdate() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "robo-${UUID.randomUUID()}.db"
        var repository = CampaignRepository(context, name)
        try {
            repository.start(CommanderDraft("Raen Sol", EntityId("system.naboo"), 28, "sie/ihr"))
            val opening = checkNotNull(repository.world.value)
            val manual = repository.save("Anfang")
            repeat(4) { repository.advance(1, false) }
            val slots = repository.slots().filter { it.kind == SaveKind.AUTO }
            assertEquals(listOf(4L, 3L, 2L), slots.map { it.hour })

            // Update portrait with interactive pan/zoom crop and verify persistence
            val source = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
                Canvas(this).drawColor(Color.rgb(24, 48, 82))
            }
            val cropped = PortraitImporter.encodeCrop(source, centerX = 0.62f, centerY = 0.42f, zoom = 1.8f)
            source.recycle()
            val decodedBytes = Base64.getDecoder().decode(cropped.jpegBase64)
            val decodedBitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
            assertNotNull(decodedBitmap)
            assertEquals(decodedBitmap.width, decodedBitmap.height)
            assertTrue(decodedBitmap.width in 32..512)
            decodedBitmap.recycle()

            repository.updatePortrait(cropped)
            assertEquals(cropped, repository.world.value?.portrait)
            repository.close()

            // Reopen database and verify active portrait and latest autosave survive restart
            repository = CampaignRepository(context, name)
            assertTrue(repository.resumeLatest().loaded)
            assertEquals(4L, repository.world.value?.hour)
            assertEquals(cropped, repository.world.value?.portrait)
            val latestAutoId = repository.slots().first { it.kind == SaveKind.AUTO }.id
            repository.close()

            // Corrupt newest autosave and verify automatic fallback to intact previous autosave
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("UPDATE saves SET data = ? WHERE id = ?", arrayOf(byteArrayOf(0), latestAutoId))
            }
            repository = CampaignRepository(context, name)
            assertTrue(repository.resumeLatest().recovered)
            assertEquals(4L, repository.world.value?.hour)
            assertTrue(repository.slots().single { it.id == latestAutoId }.damaged)

            // Restore manual save slot
            repository.restore(manual.id)
            assertEquals(opening, repository.world.value)
        } finally {
            repository.close()
            context.deleteDatabase(name)
        }
    }
}

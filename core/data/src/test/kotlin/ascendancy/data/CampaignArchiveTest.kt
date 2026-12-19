package ascendancy.data

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import ascendancy.model.CommanderDraft
import ascendancy.model.CommanderPortrait
import ascendancy.model.EntityId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
class CampaignArchiveTest {
    @Test
    fun format15ArchiveRestoresAndContinuesInAnEmptyInstallation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = CampaignRepository(context, "archive-v15-fixture.db")
        source.start(CommanderDraft("Vela Transfer", EntityId("system.kuat"), 29, "sie/ihr"))
        val original = requireNotNull(source.world.value)
        val envelope = Json.decodeFromString<SaveCodec.Envelope>(SaveCodec.encode(original).decodeToString())
        val payload = JsonObject(Json.parseToJsonElement(envelope.payload).jsonObject - setOf("companionFullBody", "scheduledHoloMissions")).toString()
        val legacy = envelope.copy(version = 15, sha256 = SaveCodec.digest(payload), payload = payload)
        val bytes = Json.encodeToString(SaveCodec.Envelope.serializer(), legacy).encodeToByteArray()
        source.close()

        val archive = File(context.cacheDir, "v15-transfer.rasc")
        val autosave = SaveSlot(42, "Autospeicher", SaveKind.AUTO, original.hour, 1_000, false)
        val manual = SaveSlot(43, "Vor dem Wechsel", SaveKind.MANUAL, original.hour, 1_001, false)
        val originalSlots = listOf(manual, autosave)
        archive.outputStream().use { output ->
            CampaignArchive.write(output, originalSlots, mapOf("musicVolume" to "23")) { id ->
                StoredSave(originalSlots.single { it.id == id }, bytes)
            }
        }

        val target = CampaignRepository(context, "archive-v16-fresh.db")
        val uri = Uri.fromFile(archive)
        val preview = target.previewArchive(uri)
        assertEquals(2, preview.slots)
        assertEquals(0, preview.damagedSlots)
        target.restoreArchive(uri, preview)
        assertEquals(originalSlots, target.slots())
        assertEquals("23", target.preference("musicVolume"))
        assertTrue(target.resumeLatest().loaded)
        val restored = requireNotNull(target.world.value)
        assertEquals(original.player, restored.player)
        assertEquals(original.hour, restored.hour)
        assertEquals(original.fleets, restored.fleets)
        assertEquals(original.relationships, restored.relationships)
        assertTrue(target.slots().any { it.kind == SaveKind.RECOVERY })
        val continued = target.save("Nach der Übernahme")
        target.close()

        val reopened = CampaignRepository(context, "archive-v16-fresh.db")
        reopened.restore(continued.id)
        assertEquals(restored, reopened.world.value)
        reopened.close()
    }

    @Test
    fun allSlotsWithIdsSettingsAndEmbeddedPortraitsSurviveRestoreAndReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = CampaignRepository(context, "archive-source.db")
        val output = File(context.cacheDir, "roundtrip.rasc")
        val uri = Uri.fromFile(output)
        val jpeg = ByteArrayOutputStream()
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, jpeg))
        bitmap.recycle()
        val portrait = CommanderPortrait(Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP))
        source.start(CommanderDraft("Vela Test", EntityId("system.kuat"), 29, "sie/ihr"))
        source.updatePortrait(portrait)
        val other = requireNotNull(source.world.value).let { world -> world.people.first { it.id != world.playerId }.id }
        source.updatePortrait(other, portrait)
        val firstSlot = source.save("Kuat · Vor dem Wechsel")
        val first = requireNotNull(source.preview(firstSlot.id))
        source.start(CommanderDraft("Zweiter Test", EntityId("system.coruscant"), 30, "er/ihm"))
        source.writePreference("musicVolume", "23")
        source.writePreference("animationsEnabled", "false")
        source.exportArchive(uri)
        val originalSlots = source.slots()
        val latest = requireNotNull(source.preview(originalSlots.first { it.kind == SaveKind.AUTO }.id))
        assertTrue(originalSlots.any { it.kind == SaveKind.MANUAL })
        assertTrue(originalSlots.any { it.kind == SaveKind.AUTO })
        assertTrue(originalSlots.any { it.kind == SaveKind.RECOVERY })
        source.close()

        val target = CampaignRepository(context, "archive-target.db")
        val preview = target.previewArchive(uri)
        assertEquals(originalSlots.size, preview.slots)
        assertEquals(2, preview.settings)
        assertTrue(target.slots().isEmpty())
        target.restoreArchive(uri, preview)
        assertEquals(originalSlots, target.slots())
        target.close()

        val reopened = CampaignRepository(context, "archive-target.db")
        assertTrue(reopened.resumeLatest().loaded)
        assertEquals(latest, reopened.world.value)
        reopened.restore(firstSlot.id)
        assertEquals(first.player, reopened.world.value?.player)
        assertEquals(first.fleets, reopened.world.value?.fleets)
        assertEquals(portrait, reopened.world.value?.portrait)
        assertEquals(portrait, reopened.world.value?.portraits?.get(other))
        assertEquals("23", reopened.preference("musicVolume"))
        assertEquals("false", reopened.preference("animationsEnabled"))
        reopened.close()
    }

    @Test
    fun tamperedArchiveRollsBackSlotsAndPreferencesAndRepeatedRestoreIsRejected() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = CampaignRepository(context, "archive-integrity-source.db")
        val target = CampaignRepository(context, "archive-integrity-target.db")
        val file = File(context.cacheDir, "integrity.rasc")
        val uri = Uri.fromFile(file)
        source.start(CommanderDraft("Audit Test", EntityId("system.kuat"), 24, "sie/ihr"))
        source.writePreference("musicVolume", "23")
        source.exportArchive(uri)
        target.writePreference("musicVolume", "61")
        val original = file.readBytes()
        val preview = target.previewArchive(uri)
        file.writeBytes(original.copyOf().apply { this[lastIndex] = (last().toInt() xor 1).toByte() })
        expectRejected { target.previewArchive(uri) }
        expectRejected { target.restoreArchive(uri, preview) }
        assertTrue(target.slots().isEmpty())
        assertEquals("61", target.preference("musicVolume"))

        file.writeBytes(original)
        target.restoreArchive(uri, preview)
        val importedSlots = target.slots()
        expectRejected { target.restoreArchive(uri, preview) }
        assertEquals(importedSlots, target.slots())
        assertEquals("23", target.preference("musicVolume"))
        source.close()
        target.close()
    }

    private suspend fun expectRejected(action: suspend () -> Unit) {
        try {
            action()
            fail("Expected repository to reject archive")
        } catch (_: IllegalArgumentException) {
            // Rejected invalid archive.
        } catch (_: IllegalStateException) {
            // Rejected a conflicting local archive.
        }
    }
}

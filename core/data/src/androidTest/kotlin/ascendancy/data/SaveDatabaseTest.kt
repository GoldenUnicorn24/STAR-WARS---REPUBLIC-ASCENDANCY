package ascendancy.data

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.model.CommanderDraft
import ascendancy.model.EntityId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SaveDatabaseTest {
    @Test
    fun rotatingAutosavesAndManualSlotsSurviveDatabaseReopenAndCorruption() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-${UUID.randomUUID()}.db"
        var repository = CampaignRepository(context, name)
        try {
            repository.start(CommanderDraft("Raen Sol", EntityId("system.naboo"), 28, ""))
            val opening = repository.world.value
            val manual = repository.save("Anfang")
            repeat(4) { repository.advance(1, false) }
            val slots = repository.slots().filter { it.kind == SaveKind.AUTO }
            assertEquals(listOf(4L, 3L, 2L), slots.map { it.hour })
            repository.close()

            repository = CampaignRepository(context, name)
            assertTrue(repository.resumeLatest().loaded)
            assertEquals(4L, repository.world.value?.hour)
            repository.close()
            SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
                it.execSQL("UPDATE saves SET data = ? WHERE id = ?", arrayOf(byteArrayOf(0), slots.first().id))
            }
            repository = CampaignRepository(context, name)
            assertTrue(repository.resumeLatest().recovered)
            assertEquals(3L, repository.world.value?.hour)
            assertTrue(repository.slots().single { it.id == slots.first().id }.damaged)
            repository.restore(manual.id)
            assertEquals(opening, repository.world.value)
        } finally {
            repository.close()
            assertTrue(context.deleteDatabase(name))
        }
    }
}

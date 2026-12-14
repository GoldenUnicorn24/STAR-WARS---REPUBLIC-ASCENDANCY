package ascendancy.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import ascendancy.model.CommanderDraft
import ascendancy.model.OpeningScenario
import ascendancy.model.WorldState
import ascendancy.simulation.Order
import ascendancy.simulation.OrderResult
import ascendancy.simulation.Simulation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** UI, simulation and file operations all enter through the same serial writer. */
class CampaignRepository(context: Context, databaseName: String = "campaign.db") {
    private val database = SaveDatabase(context.applicationContext, databaseName)
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val mutex = Mutex()
    private val current = MutableStateFlow<WorldState?>(null)
    val world = current.asStateFlow()

    data class Resume(val loaded: Boolean, val recovered: Boolean, val unavailable: Boolean)

    suspend fun slots(): List<SaveSlot> = serial { database.slots() }

    suspend fun resumeLatest(): Resume = serial {
        val slots = database.slots(SaveKind.AUTO)
        val active = slots.firstOrNull()
        for (slot in slots) {
            if (slot.damaged) continue
            val stored = database.read(slot.id) ?: continue
            val decoded = try {
                SaveCodec.decode(stored.bytes)
            } catch (error: Exception) {
                if (!SaveCodec.isInvalid(error)) throw error
                database.damage(slot.id)
                continue
            }
            val recovered = slot.id != active?.id
            if (decoded.sourceVersion != SaveCodec.VERSION || recovered) {
                database.write(
                    decoded.world, "Autospeicher", SaveKind.AUTO,
                    stored.takeIf { decoded.sourceVersion != SaveCodec.VERSION },
                )
            }
            current.value = decoded.world
            return@serial Resume(loaded = true, recovered = recovered, unavailable = false)
        }
        Resume(loaded = false, recovered = false, unavailable = slots.isNotEmpty())
    }

    suspend fun start(draft: CommanderDraft) = serial {
        val world = OpeningScenario.create(draft)
        SaveCodec.validate(world)
        val previous = database.slots(SaveKind.AUTO).firstOrNull { !it.damaged }?.let { database.read(it.id) }
        database.write(world, "Autospeicher", SaveKind.AUTO, previous, "Sicherung vor Kampagnenwechsel")
        current.value = world
    }

    suspend fun order(order: Order): OrderResult = serial {
        val start = checkNotNull(current.value)
        val result = withContext(Dispatchers.Default) { Simulation.dispatch(start, order) }
        if (result is OrderResult.Applied) commit(result.world)
        result
    }

    suspend fun advance(hours: Int, pauseAtCrisis: Boolean): Boolean = serial {
        val start = current.value ?: return@serial false
        val result = withContext(Dispatchers.Default) { Simulation.advance(start, hours, pauseAtCrisis) }
        if (result.world != start) commit(result.world)
        result.crisis
    }

    suspend fun updatePortrait(portrait: ascendancy.model.CommanderPortrait?) = serial {
        val start = checkNotNull(current.value)
        val updated = start.copy(portrait = portrait)
        SaveCodec.validate(updated)
        commit(updated)
    }

    suspend fun save(name: String): SaveSlot = serial {
        val world = checkNotNull(current.value)
        require(name.trim().length in 1..48 && name.none(Char::isISOControl))
        database.write(world, name.trim(), SaveKind.MANUAL)
    }

    suspend fun restore(id: Long) = serial {
        val stored = checkNotNull(database.read(id)) { "Der Speicherstand fehlt." }
        val decoded = try {
            SaveCodec.decode(stored.bytes)
        } catch (error: Exception) {
            if (SaveCodec.isInvalid(error)) database.damage(id)
            throw error
        }
        database.write(
            decoded.world, "Autospeicher", SaveKind.AUTO,
            stored.takeIf { decoded.sourceVersion != SaveCodec.VERSION },
        )
        current.value = decoded.world
    }

    suspend fun export(id: Long, uri: Uri) = serial {
        val stored = checkNotNull(database.read(id)) { "Der Speicherstand fehlt." }
        checkNotNull(resolver.openOutputStream(uri, "wt")) { "Die Datei konnte nicht geöffnet werden." }
            .use { it.write(stored.bytes) }
    }

    suspend fun import(uri: Uri): SaveSlot = serial {
        val bytes = checkNotNull(resolver.openInputStream(uri)) { "Die Datei konnte nicht geöffnet werden." }
            .use { it.readBounded(SaveCodec.MAX_BYTES) }
        val decoded = SaveCodec.decode(bytes)
        database.import("Import · ${decoded.world.player.name}", decoded.world.hour, bytes)
    }

    suspend fun preference(name: String): String? = serial { database.preference(name) }

    suspend fun writePreference(name: String, value: String) = serial { database.putPreference(name, value) }

    suspend fun close() = serial { database.close() }

    private fun commit(world: WorldState) {
        database.write(world, "Autospeicher", SaveKind.AUTO)
        current.value = world
    }

    private suspend fun <T> serial(task: suspend () -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock { task() }
    }
}

internal fun InputStream.readBounded(limit: Int): ByteArray {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        require(result.size() + count <= limit) { "Die Datei überschreitet das Größenlimit." }
        result.write(buffer, 0, count)
    }
    return result.toByteArray()
}

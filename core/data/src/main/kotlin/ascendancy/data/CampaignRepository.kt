package ascendancy.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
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
    private var persisted: WorldState? = null
    private var checkpointAt = 0L

    data class Resume(val loaded: Boolean, val recovered: Boolean, val unavailable: Boolean)

    suspend fun slots(): List<SaveSlot> = serial { database.slots() }

    /** A slot preview must never publish another campaign or rotate autosaves. */
    suspend fun preview(id: Long): WorldState? = serial {
        val stored = database.read(id) ?: return@serial null
        if (stored.slot.damaged) return@serial null
        try {
            SaveCodec.decode(stored.bytes).world
        } catch (error: Exception) {
            if (!SaveCodec.isInvalid(error)) throw error
            null
        }
    }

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
            if (decoded.needsBackup || recovered) {
                database.write(
                    decoded.world, "Autospeicher", SaveKind.AUTO,
                    stored.takeIf { decoded.needsBackup },
                )
            }
            publishSaved(decoded.world)
            return@serial Resume(loaded = true, recovered = recovered, unavailable = false)
        }
        Resume(loaded = false, recovered = false, unavailable = slots.isNotEmpty())
    }

    suspend fun start(draft: CommanderDraft) = serial {
        val world = OpeningScenario.create(draft)
        SaveCodec.validate(world)
        flushDirty()
        val previous = database.slots(SaveKind.AUTO).firstOrNull { !it.damaged }?.let { database.read(it.id) }
        database.write(world, "Autospeicher", SaveKind.AUTO, previous, "Sicherung vor Kampagnenwechsel",
            clearPreference = ORIGIN_DRAFT_KEY.takeIf { draft.originOutcome != null })
        publishSaved(world)
    }

    suspend fun order(order: Order): OrderResult = serial {
        val start = checkNotNull(current.value)
        val result = withContext(Dispatchers.Default) { Simulation.dispatch(start, order) }
        if (result is OrderResult.Applied) commit(result.world)
        result
    }

    suspend fun advance(hours: Int, pauseAtCrisis: Boolean, checkpoint: Boolean = true): Boolean = serial {
        val start = current.value ?: return@serial false
        val result = withContext(Dispatchers.Default) { Simulation.advance(start, hours, pauseAtCrisis) }
        if (result.world !== start) {
            val majorChange = result.crisis || start.orders != result.world.orders || start.fleets != result.world.fleets
            if (checkpoint || majorChange || SystemClock.elapsedRealtime() - checkpointAt >= CHECKPOINT_MS) {
                commit(result.world)
            } else current.value = result.world
        }
        result.crisis
    }

    suspend fun checkpoint() = serial { flushDirty() }

    suspend fun markRead(report: ascendancy.model.Dispatch) = serial {
        val w = current.value ?: return@serial
        if (w.dispatches.none { it === report }) return@serial
        val keys = (w.service.readReports + report.id.value).intersect(w.dispatches.map { it.id.value }.toSet())
        commit(w.copy(service = w.service.copy(readReports = keys)))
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
        flushDirty()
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
            stored.takeIf { decoded.needsBackup },
        )
        publishSaved(decoded.world)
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

    suspend fun switchDrafts() = serial {
        database.swapPreferences(ORIGIN_DRAFT_KEY, OTHER_DRAFT_KEY)
    }

    suspend fun loadOriginDraft(other: Boolean = false): ascendancy.model.OriginDraft? = serial {
        val raw = database.preference(if (other) OTHER_DRAFT_KEY else ORIGIN_DRAFT_KEY) ?: return@serial null
        if (raw.isBlank()) return@serial null
        try {
            originJson.decodeFromString(ascendancy.model.OriginDraft.serializer(), raw).let { draft ->
                require(draft.catalog in 1..2)
                val preset = draft.template
                if (preset != null) require(ascendancy.model.LifePath.entries.any { it.key == preset })
                val scenes = if (preset == null) ascendancy.model.OriginsEngine.scenesFor(draft) else emptyList()
                val missing = scenes.indexOfFirst { scene -> scene.choices.none { it.id == draft.choices[scene.id] } }
                val limit = if (missing == -1) scenes.size + 1 else missing + 1
                draft.copy(stepIndex = draft.stepIndex.coerceIn(0, limit))
            }
        } catch (_: Exception) {
            database.putPreference("origin_draft_recovery", raw)
            null
        }
    }

    suspend fun saveOriginDraft(draft: ascendancy.model.OriginDraft) = serial {
        database.putPreference(ORIGIN_DRAFT_KEY, originJson.encodeToString(ascendancy.model.OriginDraft.serializer(), draft))
    }

    suspend fun clearOriginDraft() = serial {
        database.putPreference(ORIGIN_DRAFT_KEY, "")
    }

    suspend fun close() = serial {
        try {
            flushDirty()
        } finally {
            database.close()
        }
    }

    private fun flushDirty() {
        val active = current.value ?: return
        if (active !== persisted) commit(active)
    }

    private fun commit(world: WorldState) {
        database.write(world, "Autospeicher", SaveKind.AUTO)
        publishSaved(world)
    }

    private fun publishSaved(world: WorldState) {
        persisted = world
        checkpointAt = SystemClock.elapsedRealtime()
        current.value = world
    }

    private companion object {
        const val CHECKPOINT_MS = 6_000L
        const val OTHER_DRAFT_KEY = "origin_draft_other"
        const val ORIGIN_DRAFT_KEY = "origin_draft_v1"
        val originJson = kotlinx.serialization.json.Json { encodeDefaults = true; ignoreUnknownKeys = true }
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

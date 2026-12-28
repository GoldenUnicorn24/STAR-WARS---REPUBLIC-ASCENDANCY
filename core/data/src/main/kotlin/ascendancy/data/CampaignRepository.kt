package ascendancy.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import ascendancy.model.CommanderDraft
import ascendancy.model.OpeningScenario
import ascendancy.model.PortraitAssignments
import ascendancy.model.WorldState
import ascendancy.model.GroundSession
import ascendancy.model.TacticalSession
import ascendancy.simulation.Order
import ascendancy.simulation.GroundBattle
import ascendancy.simulation.GroundCommand
import ascendancy.simulation.GuideDesk
import ascendancy.simulation.OrderResult
import ascendancy.simulation.Quote
import ascendancy.simulation.Rejection
import ascendancy.simulation.Simulation
import ascendancy.simulation.SocietyOrder
import ascendancy.simulation.TacticalCommand
import ascendancy.simulation.TacticalEngine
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
    private val fighting = MutableStateFlow<TacticalSession?>(null)

    /** The battle being led. It runs ahead of [world], which receives it at every checkpoint. */
    val battle = fighting.asStateFlow()
    private val landing = MutableStateFlow<GroundSession?>(null)

    /** The same for a battle on the ground. Never both at once. */
    val ground = landing.asStateFlow()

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
                    previousName = "Sicherung vor Migration (v${decoded.sourceVersion} → v${SaveCodec.VERSION})",
                )
            }
            publishSaved(decoded.world)
            return@serial Resume(loaded = true, recovered = recovered, unavailable = false)
        }
        Resume(loaded = false, recovered = false, unavailable = slots.isNotEmpty())
    }

    /** [guide] is what the player chose while creating the career. Without it the campaign asks once. */
    suspend fun start(draft: CommanderDraft, guide: ascendancy.model.GuideMode? = null) = serial {
        // A new career is the only place where a fresh seed is chosen; saved worlds retain theirs.
        val world = ascendancy.simulation.CouncilDesk.convene(ascendancy.simulation.ScenarioDesk.prepare(OpeningScenario.create(draft, kotlin.random.Random.Default.nextLong()), draft.setup)).let { w -> guide?.let { GuideDesk.choose(w, it) } ?: w }
        SaveCodec.validate(world)
        flushDirty()
        val previous = database.slots(SaveKind.AUTO).firstOrNull { !it.damaged }?.let { database.read(it.id) }
        database.write(world, "Autospeicher", SaveKind.AUTO, previous, "Sicherung vor Kampagnenwechsel",
            clearPreference = ORIGIN_DRAFT_KEY.takeIf { draft.originOutcome != null })
        publishSaved(world)
    }

    suspend fun order(order: Order): OrderResult = serial {
        val start = merged(checkNotNull(current.value))
        val result = withContext(Dispatchers.Default) {
            val applied = Simulation.dispatch(start, order)
            // Time spent together is time that passes. Same clock, same transaction.
            if (applied is OrderResult.Applied && order is SocietyOrder.Interact && order.actor == start.playerId) {
                OrderResult.Applied(Simulation.advance(applied.world, order.interaction.hours).world)
            } else applied
        }
        if (result is OrderResult.Applied) commit(result.world)
        result
    }

    /** Fixed steps only. Nothing reaches ships, accounts or the clock before the battle is concluded. */
    suspend fun fight(ticks: Int) = serial {
        val session = fighting.value ?: return@serial
        val next = withContext(Dispatchers.Default) { TacticalEngine.advance(session, ticks) }
        fighting.value = next
        if (next.finished || SystemClock.elapsedRealtime() - checkpointAt >= BATTLE_CHECKPOINT_MS) flushDirty()
    }

    suspend fun command(command: TacticalCommand): Rejection? = serial {
        val session = fighting.value ?: return@serial Rejection.INVALID
        when (val result = TacticalEngine.command(checkNotNull(current.value), session, command)) {
            is Quote.Blocked -> result.reason
            is Quote.Available -> { fighting.value = result.value; null }
        }
    }

    /** The officers on the bridge finish the same battle under the same rules. */
    suspend fun delegateBattle() = serial {
        val session = fighting.value ?: return@serial
        fighting.value = withContext(Dispatchers.Default) {
            TacticalEngine.advance(TacticalEngine.delegate(session), TacticalSession.MAX_TICKS)
        }
        flushDirty()
    }

    suspend fun fightGround(ticks: Int) = serial {
        val session = landing.value ?: return@serial
        val next = withContext(Dispatchers.Default) { GroundBattle.advance(session, ticks) }
        landing.value = next
        if (next.finished || SystemClock.elapsedRealtime() - checkpointAt >= BATTLE_CHECKPOINT_MS) flushDirty()
    }

    suspend fun command(command: GroundCommand): Rejection? = serial {
        val session = landing.value ?: return@serial Rejection.INVALID
        when (val result = GroundBattle.command(checkNotNull(current.value), session, command)) {
            is Quote.Blocked -> result.reason
            is Quote.Available -> { landing.value = result.value; null }
        }
    }

    suspend fun land() = serial { landing.value = landing.value?.let(GroundBattle::land) }

    suspend fun delegateGround() = serial {
        val session = landing.value ?: return@serial
        landing.value = withContext(Dispatchers.Default) { GroundBattle.advance(GroundBattle.delegate(session), GroundSession.MAX_TICKS + 1) }
        flushDirty()
    }

    private fun merged(world: WorldState): WorldState {
        val space = fighting.value?.takeIf { it.battleId == world.tactical?.battleId }
        val ground = landing.value?.takeIf { it.operationId == world.ground?.operationId }
        return if (space == null && ground == null) world else world.copy(tactical = space ?: world.tactical, ground = ground ?: world.ground)
    }

    suspend fun advance(hours: Int, pauseAtCrisis: Boolean, checkpoint: Boolean = true): Boolean = serial {
        val start = current.value ?: return@serial false
        val result = withContext(Dispatchers.Default) { Simulation.advance(start, hours, pauseAtCrisis) }
        if (result.world !== start) {
            val majorChange = result.crisis || start.orders != result.world.orders || start.fleets != result.world.fleets ||
                start.people.size != result.world.people.size
            if (checkpoint || majorChange || SystemClock.elapsedRealtime() - checkpointAt >= CHECKPOINT_MS) {
                commit(result.world)
            } else { prepared(result.world); current.value = result.world }
        }
        result.crisis
    }

    /** What the first page asks for is worked out here, before anybody draws it. */
    private fun prepared(world: WorldState) { ascendancy.simulation.PlayerJourney.of(world) }

    /** One step to a known hour. Always saved. True when something stopped it before. */
    suspend fun advanceTo(hour: Long): Boolean = serial {
        val start = current.value ?: return@serial false
        val result = withContext(Dispatchers.Default) { Simulation.advanceTo(start, hour) }
        if (result.world !== start) commit(result.world)
        result.crisis
    }

    suspend fun desk(change: (WorldState) -> WorldState) = serial {
        commit(change(merged(current.value ?: return@serial)))
    }

    /** A remark of the player about a system. An empty one takes it away. */
    suspend fun note(system: ascendancy.model.EntityId, text: String) = desk { w -> val kept = text.trim().filter { !it.isISOControl() || it == '\n' }.take(300); w.copy(systemNotes = if (kept.isEmpty()) w.systemNotes - system else w.systemNotes + (system to kept)) }

    suspend fun guide(mode: ascendancy.model.GuideMode) = serial {
        commit(GuideDesk.choose(merged(current.value ?: return@serial), mode))
    }

    /** The state before the change stays in the archive, so the decision can be taken back by loading it. */
    suspend fun adoptBuildup(id: ascendancy.model.EntityId): OrderResult = serial {
        val start = merged(checkNotNull(current.value))
        val result = Simulation.dispatch(start, Order.AdoptBuildup(id, start.playerId))
        if (result is OrderResult.Applied) {
            flushDirty()
            val before = database.slots(SaveKind.AUTO).firstOrNull { !it.damaged }?.let { database.read(it.id) }
            database.write(result.world, "Autospeicher", SaveKind.AUTO, before, "Sicherung vor Aufbau-Regelsatz")
            publishSaved(result.world)
        }
        result
    }

    suspend fun checkpoint() = serial { flushDirty() }

    suspend fun markRead(report: ascendancy.model.Dispatch) = serial {
        val w = merged(current.value ?: return@serial)
        if (w.dispatches.none { it === report }) return@serial
        val keys = (w.service.readReports + report.id.value).intersect(w.dispatches.map { it.id.value }.toSet())
        commit(w.copy(service = w.service.copy(readReports = keys)))
    }

    suspend fun updatePortrait(portrait: ascendancy.model.CommanderPortrait?) = serial {
        val start = checkNotNull(current.value)
        val updated = merged(start).copy(portrait = portrait)
        SaveCodec.validate(updated)
        commit(updated)
    }

    /** Pictures of other people stay in this campaign and never replace the player's own. */
    suspend fun updatePortrait(person: ascendancy.model.EntityId, portrait: ascendancy.model.CommanderPortrait?) = serial {
        val start = merged(checkNotNull(current.value))
        require(person in start.peopleById && person != start.playerId)
        val updated = start.copy(portraits = if (portrait == null) start.portraits - person else start.portraits + (person to portrait))
        SaveCodec.validate(updated)
        commit(updated)
    }

    suspend fun save(name: String): SaveSlot = serial {
        require(name.trim().length in 1..48 && name.none(Char::isISOControl))
        flushDirty()
        val world = checkNotNull(current.value)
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
            previousName = "Sicherung vor Migration (v${decoded.sourceVersion} → v${SaveCodec.VERSION})",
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
        if (decoded.needsBackup) {
            val backupSlot = SaveSlot(0L, "Import-Sicherung", SaveKind.RECOVERY, decoded.world.hour, System.currentTimeMillis(), false)
            database.write(
                decoded.world,
                "Import · ${decoded.world.player.name}",
                SaveKind.MANUAL,
                previous = StoredSave(backupSlot, bytes),
                previousName = "Sicherung vor Import-Migration (v${decoded.sourceVersion} → v${SaveCodec.VERSION})",
            )
        } else {
            database.import("Import · ${decoded.world.player.name}", decoded.world.hour, bytes)
        }
    }

    suspend fun exportArchive(uri: Uri) = serial {
        flushDirty()
        checkNotNull(resolver.openOutputStream(uri, "wt")) { "Die Datei konnte nicht geöffnet werden." }
            .buffered().use(database::writeArchive)
    }

    suspend fun previewArchive(uri: Uri): ArchivePreview = serial {
        checkNotNull(resolver.openInputStream(uri)) { "Die Datei konnte nicht geöffnet werden." }
            .buffered().use { CampaignArchive.read(it) }
    }

    suspend fun restoreArchive(uri: Uri, preview: ArchivePreview) = serial {
        check(current.value == null) { "Eine Kampagne ist geöffnet." }
        checkNotNull(resolver.openInputStream(uri)) { "Die Datei konnte nicht geöffnet werden." }
            .buffered().use { database.restoreArchive(it, preview) }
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
        val active = merged(current.value ?: return)
        if (active !== persisted && active != persisted) commit(active)
    }

    private fun commit(world: WorldState) {
        // Also assign persistent faces to people introduced by future orders/events.
        val withFaces = PortraitAssignments.initialize(world)
        database.write(withFaces, "Autospeicher", SaveKind.AUTO)
        publishSaved(withFaces)
    }

    private fun publishSaved(world: WorldState) {
        prepared(world)
        persisted = world
        checkpointAt = SystemClock.elapsedRealtime()
        current.value = world
        fighting.value = world.tactical
        landing.value = world.ground
    }

    private companion object {
        const val CHECKPOINT_MS = 6_000L
        const val BATTLE_CHECKPOINT_MS = 4_000L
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

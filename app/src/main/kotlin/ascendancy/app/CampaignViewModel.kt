package ascendancy.app

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ascendancy.app.art.ArtCatalog
import ascendancy.app.ui.rejectionText
import ascendancy.data.CampaignRepository
import ascendancy.data.PortraitImporter
import ascendancy.data.ArchivePreview
import ascendancy.data.SaveSlot
import ascendancy.model.AimPoint
import ascendancy.model.DrillKind
import ascendancy.model.DrillLevel
import ascendancy.model.Energy
import ascendancy.model.TacticalSession
import ascendancy.model.Formation
import ascendancy.model.Stance
import ascendancy.model.CommanderDraft
import ascendancy.model.CommanderPortrait
import ascendancy.model.EntityId
import ascendancy.model.Encounters
import ascendancy.model.SquadFormation
import ascendancy.model.SquadOrder
import ascendancy.model.OriginDraft
import ascendancy.model.StartAge
import ascendancy.model.TacticalOrderKind
import ascendancy.model.WorldState
import ascendancy.model.commander
import ascendancy.simulation.DrillDesk
import ascendancy.simulation.EncounterDesk
import ascendancy.simulation.LegacyOrder
import ascendancy.simulation.Quote
import ascendancy.simulation.TacticalEngine
import ascendancy.simulation.GroundCommand
import ascendancy.simulation.GroundEngine
import ascendancy.simulation.GroundOrder
import ascendancy.simulation.TacticalCommand
import ascendancy.simulation.MapLens
import ascendancy.simulation.WarDesk
import ascendancy.simulation.TacticalOrder
import ascendancy.simulation.FlightPlan
import ascendancy.simulation.Order
import ascendancy.simulation.OrderResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

class CampaignViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CampaignRepository(application)
    val world = repository.world
    var art by mutableStateOf(ArtCatalog.Empty)
        private set
    var slots by mutableStateOf(emptyList<SaveSlot>())
        private set
    var busy by mutableStateOf(true)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var speed by mutableStateOf(0)
        private set
    var haptics by mutableStateOf(true)
        private set
    var crisisPause by mutableStateOf(true)
        private set
    val audio = ascendancy.app.audio.GameAudio(application)
    /** Optional and off: a language model on this phone that finds other words where the rules have no answer. */
    val npc = ascendancy.app.npc.NpcVoice(application, viewModelScope) { name, value -> preference(name, value) }
    var voiceVolume by mutableIntStateOf(audio.voice); private set
    var masterVolume by mutableIntStateOf(audio.master); private set
    var musicVolume by mutableIntStateOf(audio.music); private set
    var effectVolume by mutableIntStateOf(audio.effects); private set
    var uiVolume by mutableIntStateOf(audio.ui); private set
    var airVolume by mutableIntStateOf(audio.atmosphere); private set
    var battleQuality by mutableStateOf(ascendancy.app.battle.BattleQuality.HIGH); private set
    /** Takes light out of a battle that this phone cannot draw smoothly. */
    var autoQuality by mutableStateOf(true); private set
    /** The view of a battle follows by itself. Off until the player wants it. */
    var followBattle by mutableStateOf(false); private set
    fun follow(value: Boolean) { followBattle = value; preference("followBattle", value.toString()) }
    var animationsEnabled by mutableStateOf(true)
        private set
    var favorites by mutableStateOf(emptySet<String>())
        private set
    var recent by mutableStateOf(emptyList<String>())
        private set
    var readDispatches by mutableStateOf(emptySet<String>())
        private set
    var galaxyLens by mutableStateOf(MapLens.ALL); private set
    var galaxyFilter by mutableStateOf("Alle")
        private set
    /** Which layers of the map are switched off. Kept like the filter, so that the map looks the same tomorrow. */
    var hiddenLayers by mutableStateOf(emptySet<String>()); private set
    fun toggleLayer(name: String) { hiddenLayers = if (name in hiddenLayers) hiddenLayers - name else hiddenLayers + name; preference("galaxyHidden", hiddenLayers.joinToString(",")) }
    var reportFilter by mutableStateOf("Alle")
        private set
    var pendingCropBitmap by mutableStateOf<Bitmap?>(null)
        private set
    private var pendingCropDraft: String? = null
    private var pendingCropCompanion = false
    var pendingCropFullBody by mutableStateOf(false); private set
    private var pendingCropPerson: EntityId? = null
    var pendingCropForActiveCampaign by mutableStateOf(false)
        private set
    val draftPortrait: CommanderPortrait? get() = originDraft?.portrait

    /** The only identity source of the open draft. Edits go through [updateOriginDraft]. */
    var originDraft by mutableStateOf<OriginDraft?>(null)
        private set
    private var pendingAdvance: Job? = null

    /** Page of the first introduction, [INTRO_DONE] once it was finished or skipped, null until the setting is read. */
    var intro by mutableStateOf<Int?>(null)
        private set

    /** True on the first start after an update, until the player has seen what is new. Never on a new installation. */
    var updated by mutableStateOf(false); private set
    fun newsSeen() { updated = false; preference("seenVersion", BuildConfig.VERSION_NAME) }

    fun introPage(page: Int) {
        if (intro == INTRO_DONE || page == intro) return
        intro = page.coerceIn(0, INTRO_PAGES - 1)
        preference("intro", "$intro")
    }

    fun finishIntro() {
        if (intro == INTRO_DONE) return
        intro = INTRO_DONE
        preference("intro", "done")
    }

    /** Reads the setting before anything else is shown. Whoever already has campaigns on this device has not just opened the app for the first time. */
    private suspend fun loadIntro() {
        intro = try {
            when (val stored = repository.preference("intro")) {
                "done" -> INTRO_DONE
                null -> if (repository.slots().isEmpty()) 0 else INTRO_DONE.also { repository.writePreference("intro", "done") }
                else -> (stored.toIntOrNull() ?: 0).coerceIn(0, INTRO_PAGES - 1)
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Einführungsstatus nicht lesbar", error)
            INTRO_DONE
        }
        try { if (repository.preference("seenVersion") != BuildConfig.VERSION_NAME) { if (repository.slots().isEmpty()) repository.writePreference("seenVersion", BuildConfig.VERSION_NAME) else updated = true } }
        catch (error: Exception) { if (error is CancellationException) throw error; Log.w(TAG, "Versionsstand nicht lesbar", error) }
    }

    var foreground = false
        set(value) {
            field = value
            audio.foreground(value)
            if (!value) {
                pendingAdvance?.cancel()
                playBattle(0)
            }
        }
    var inCampaign = false

    /** A new battle that concerns the player. The wars of others do not stop the clock. */
    private fun contact(now: WorldState, before: WorldState?) = now.battles.lastOrNull { battle -> before?.battles?.none { it.id == battle.id } != false && WarDesk.concerns(now, battle.attackerFleetIds + battle.defenderFleetIds) }

    private fun stopReason(before: WorldState?, now: WorldState?): String = when {
        now != null && contact(now, before) != null -> "Feindkontakt über ${now.system(contact(now, before)!!.systemId).name}"
        now != null && now.playerId in now.captivity && before?.playerId?.let { it in before.captivity } == false -> "Du bist in Gewahrsam der Gegenseite"
        now != null && now.groundOperations.any { op -> op.startHour == now.hour && op.attackerFactionId != now.player.factionId && GroundEngine.concerns(now, op) } -> "Gegnerische Landung auf ${now.system(now.groundOperations.last { it.startHour == now.hour && it.attackerFactionId != now.player.factionId }.systemId).name}"
        now != null && now.jointOperations.any { op -> op.open && op.question != null && op.commanderId == now.playerId && before?.jointOperations?.find { it.id == op.id }?.question == null } -> "Der Einsatzstab hat eine Rückfrage"
        now != null && now.jointOperations.any { op -> op.commanderId == now.playerId && before?.jointOperations?.find { it.id == op.id }?.phase?.let { it != op.phase } == true } -> now.jointOperations.last { op -> op.commanderId == now.playerId && before?.jointOperations?.find { it.id == op.id }?.phase != op.phase }.let { "${it.name}: ${it.phase.label}" }
        now != null && before != null && now.staffTasks.any { t -> before.staffTasks.find { it.id == t.id }.let { old -> old != null && (t.question != null && old.question == null || old.running && !t.running) } } ->
            now.staffTasks.last { t -> before.staffTasks.find { it.id == t.id }.let { old -> old != null && (t.question != null && old.question == null || old.running && !t.running) } }.let { t -> "${t.kind.label} ${now.system(t.targetId).name}: ${if (t.question != null) "Entscheidung nötig" else t.report?.outcome?.label}" }
        now != null && before != null && now.servicePlan.open.size < before.servicePlan.open.size -> now.servicePlan.dates.filter { d -> !d.state.open && before.servicePlan.open.any { it.id == d.id } }.maxByOrNull { it.end }?.let { "${it.kind.label}: ${it.state.label}" } ?: "Gemeinsamer Dienst beendet"
        now != null && EncounterDesk.open(now) != null && before?.let(EncounterDesk::open) == null -> "Eine Begegnung wartet auf Heute"
        now?.service?.active?.let { it.done != before?.service?.active?.done || it.phase != before.service.active?.phase } == true -> "Neuer Stand im Dienstjournal"
        else -> "Krisenpause · Meldung aus Vulpter"
    }

    /** What the last step has changed, with the hour it belongs to. Compared from two worlds, never announced beforehand. */
    var change by mutableStateOf<Pair<Long, List<ascendancy.simulation.Changes.Line>>?>(null); private set
    private fun compare(before: WorldState?) { val now = world.value ?: return; val lines = before?.let { ascendancy.simulation.Changes.between(it, now) }.orEmpty(); if (lines.isNotEmpty()) change = now.hour to lines }
    fun say(text: String) { notice = text }

    /** Jumps to a known hour. Says what came of it: why it stopped, or what is new. */
    fun skipTo(hour: Long) = perform("Zeit konnte nicht fortgesetzt werden.") {
        speed = 0
        val before = world.value ?: return@perform
        val stopped = repository.advanceTo(hour)
        val now = world.value ?: return@perform; compare(before)
        val ships = now.ships.filter { s -> before.ships.none { it.id == s.id } && now.fleetsById[s.fleetId]?.factionId == now.player.factionId }
        val wings = now.squadrons.filter { s -> before.squadrons.none { it.id == s.id } && s.factionId == now.player.factionId }
        val fresh = (ships.map { it.name } + wings.map { it.name })
        notice = when {
            stopped -> stopReason(before, now)
            fresh.size == 1 -> "${fresh.single()} ist einsatzbereit"
            fresh.isNotEmpty() -> "${fresh.size} Einheiten sind einsatzbereit"
            else -> null
        }
    }

    /** Reading, muting and putting away. Nothing of it changes the campaign. */
    fun desk(change: (WorldState) -> WorldState) {
        viewModelScope.launch { try { repository.desk(change) } catch (error: Exception) { showError(error, "Die Einstellung konnte nicht gespeichert werden.") } }
    }

    /** The same for something the player waits for: the next page comes as soon as it is stored. */
    fun mark(change: (WorldState) -> WorldState) = perform("Das konnte nicht gespeichert werden.") { repository.desk(change) }

    fun note(system: ascendancy.model.EntityId, text: String) = perform("Notiz konnte nicht gespeichert werden.") { repository.note(system, text) }

    fun guide(mode: ascendancy.model.GuideMode) = perform("Starthilfe konnte nicht geändert werden.") { repository.guide(mode) }

    fun adoptBuildup(done: () -> Unit) = perform("Regelsatz konnte nicht gewechselt werden.") {
        when (val result = repository.adoptBuildup(commandId())) {
            is OrderResult.Applied -> { slots = repository.slots(); notice = "Aufbau-Regelsatz aktiv. Der Stand davor liegt im Archiv."; done() }
            is OrderResult.Refused -> notice = rejectionText(result.reason)
            OrderResult.AlreadyApplied -> done()
        }
    }

    override fun onCleared() {
        noiseEnd?.cancel(); noise.end()
        audio.release()
        discardPortraitCrop()
        // The ViewModel scope is already cancelled. Finish the serialized checkpoint and close
        // SQLite off the main thread, without retaining this ViewModel in the closing job.
        val store = repository
        val draft = draftWriter.unsaved
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (draft != null) store.saveOriginDraft(draft)
            } catch (error: Exception) {
                Log.w(TAG, "Letzter Entwurf konnte nicht gesichert werden", error)
            }
            try {
                store.close()
            } catch (error: Exception) {
                Log.w(TAG, "Letzter Speicherpunkt fehlgeschlagen", error)
            }
        }
        super.onCleared()
    }

    fun changeSpeed(value: Int) {
        require(value in SPEEDS)
        speed = value
        if (value == 0) {
            pendingAdvance?.cancel()
            checkpoint()
        }
    }

    fun togglePause() = changeSpeed(if (speed == 0) 1 else 0)

    fun checkpoint() {
        viewModelScope.launch {
            try {
                repository.checkpoint()
            } catch (error: Exception) {
                showError(error, "Autospeicher fehlgeschlagen.")
            }
        }
    }

    fun dismissNotice() { notice = null }

    var otherDraft by mutableStateOf<OriginDraft?>(null)
        private set

    /** Set while a draft is being swapped or turned into a campaign. Ordinary background work never blocks typing. */
    private var draftLocked = false

    private val draftWriter = DraftWriter(viewModelScope, repository::saveOriginDraft) {
        showError(it, "Entwurf konnte nicht gespeichert werden.")
    }

    private suspend fun withDraftLocked(operation: suspend () -> Unit) {
        draftLocked = true
        try { operation() } finally { draftLocked = false }
    }

    fun switchDrafts() = perform("Entwurfswechsel fehlgeschlagen.") {
        withDraftLocked {
            draftWriter.flush()
            repository.switchDrafts()
            val previous = originDraft
            originDraft = otherDraft
            otherDraft = previous
            discardPortraitCrop()
        }
    }

    /**
     * Applies an edit to the newest draft. Callers hand over the change, never a full copy, because a
     * callback held by Compose or the keyboard can be older than the current state.
     */
    fun updateOriginDraft(transform: (OriginDraft) -> OriginDraft) {
        val current = originDraft ?: return
        if (draftLocked) return
        val next = transform(current).copy(id = current.id)
        if (next == current) return
        originDraft = next
        draftWriter.submit(next)
    }

    /** Replaces the whole draft: a new story, or a story the player confirmed to overwrite. */
    fun replaceOriginDraft(draft: OriginDraft) {
        if (draftLocked) return
        val next = draft.identified()
        originDraft = next
        draftWriter.submit(next)
    }

    /** "Später": leaves the editor only after the newest input is on disk. */
    fun parkDraft(done: () -> Unit) = perform("Entwurf konnte nicht gespeichert werden.") {
        draftWriter.flush()
        done()
    }

    /** Starts from the newest input, including edits made since the last recomposition. */
    fun startFromDraft(done: () -> Unit) {
        val draft = originDraft ?: return
        (StartAge.problem(draft) ?: Encounters.problems(draft).firstOrNull())?.let { notice = it; return }
        start(draft.commander(), draft.guided, done)
    }

    fun start(draft: CommanderDraft, guided: Boolean = true, done: () -> Unit) = perform("Kampagne konnte nicht erstellt werden.") {
        withDraftLocked {
            draftWriter.flush()
            repository.start(draft, if (guided) ascendancy.model.GuideMode.ON else ascendancy.model.GuideMode.OFF)
            if (draft.originOutcome != null) {
                draftWriter.discard()
                originDraft = null
            }
        }
        speed = 0; change = null
        discardPortraitCrop()
        recent = emptyList()
        readDispatches = emptySet()
        storeKeys("recent", recent)
        done()
    }

    fun nextDuty(hours: Int) = perform("Zeit konnte nicht fortgesetzt werden.") {
        speed = 0
        val before = world.value
        repository.advance(hours.coerceIn(1, 100), pauseAtCrisis = true)
        compare(before)
    }

    fun move(fleet: EntityId, destination: EntityId, ship: EntityId?, plan: FlightPlan, done: () -> Unit) =
        order(done) { actor -> Order.Move(commandId(), actor, fleet, destination, ship, plan) }

    fun commission(yard: EntityId, hull: EntityId, done: () -> Unit) =
        order(done) { actor -> Order.Commission(commandId(), actor, yard, hull) }

    fun submit(create: (EntityId, EntityId) -> Order) =
        order({}) { actor -> create(commandId(), actor) }

    fun submitNaval(done: () -> Unit, create: (EntityId, EntityId) -> Order) =
        order(done) { actor -> create(commandId(), actor) }

    private fun order(done: () -> Unit, create: (EntityId) -> Order) = perform("Auftrag konnte nicht gespeichert werden.") {
        val actor = checkNotNull(world.value).playerId
        val command = create(actor)
        val before = world.value
        when (val result = repository.order(command)) {
            is OrderResult.Applied -> {
                compare(before)
                val event = result.world.chronicle.recent.lastOrNull()?.takeIf { it.triggerId == command.id }
                notice = when (command) {
                    // The answer stands in the chat. A second notice would only cover it.
                    is ascendancy.simulation.SocietyOrder.Say, is ascendancy.simulation.SocietyOrder.Decide -> notice
                    // Agreed duty shows its new state right where it was changed.
                    is ascendancy.simulation.ServiceOrder -> notice
                    is ascendancy.simulation.StaffOrder -> event?.effect ?: notice
                    is ascendancy.simulation.SocietyOrder -> event?.effect ?: "Gespeichert"
                    is TacticalOrder -> notice
                    // Decisions in a story or a committee are no commands.
                    is ascendancy.simulation.TaleOrder, is ascendancy.simulation.CouncilOrder, is ascendancy.simulation.SuccessionOrder -> "Festgehalten"
                    // Private life gives no orders. Somebody was asked, and somebody has answered.
                    is ascendancy.simulation.HomeOrder.Invite -> { val name = result.world.people.find { it.id == command.person }?.name?.substringBefore(' ').orEmpty()
                        when { result.world.rendezvous.size > checkNotNull(world.value).rendezvous.size -> "$name kommt gern"; result.world.chats.find { it.id == ascendancy.model.Chats.direct(command.person) }?.messages?.lastOrNull()?.proposal != null -> "$name schlägt etwas anderes vor"; else -> "$name hat abgesagt" } }
                    is ascendancy.simulation.HomeOrder -> event?.effect ?: "Festgehalten"
                    is ascendancy.simulation.RouteOrder -> event?.effect ?: "Kurs geändert"
                    else -> "Auftrag erteilt"
                }
                audio.ui(ascendancy.app.audio.UiSound.CONFIRM)
                done()
            }
            is OrderResult.Refused -> { audio.ui(ascendancy.app.audio.UiSound.ALERT); notice = rejectionText(result.reason) }
            OrderResult.AlreadyApplied -> done()
        }
    }

    suspend fun preview(id: Long) = try {
        repository.preview(id)
    } catch (error: Exception) {
        if (error is CancellationException) throw error
        null
    }

    fun refreshSlots() = perform("Speicherstände konnten nicht gelesen werden.") { slots = repository.slots() }

    fun save(name: String, done: () -> Unit) = perform("Spielstand konnte nicht gespeichert werden.") {
        repository.save(name)
        slots = repository.slots()
        notice = "Spielstand gespeichert"
        done()
    }

    fun restore(slot: SaveSlot, done: () -> Unit) = perform("Dieser Spielstand konnte nicht geladen werden.") {
        speed = 0
        try {
            repository.restore(slot.id)
            readDispatches = world.value?.service?.readReports.orEmpty()
            discardPortraitCrop()
        } finally {
            slots = repository.slots()
        }
        done()
    }

    fun exportArchive(uri: Uri) = perform("Das Archiv konnte nicht gesichert werden.") {
        repository.exportArchive(uri)
        notice = "Vollständiges Archiv exportiert"
    }

    fun previewArchive(uri: Uri, show: (ArchivePreview) -> Unit) =
        perform("Die Sicherung konnte nicht gelesen werden. Prüfe Format und Dateiintegrität.") {
            show(repository.previewArchive(uri))
        }

    fun restoreArchive(uri: Uri, preview: ArchivePreview, done: () -> Unit) =
        perform("Die Sicherung konnte nicht importiert werden. Prüfe die Datei und ob das Archiv leer ist.") {
            repository.restoreArchive(uri, preview)
            notice = null
            done()
            loadSession()
            if (notice == null) notice = "Sicherung und Einstellungen wiederhergestellt"
        }

    fun export(slot: SaveSlot, uri: Uri) = perform("Export ist fehlgeschlagen.") {
        repository.export(slot.id, uri)
        notice = "Spielstand exportiert"
    }

    /** An own beginning as a file. It holds the draft and nothing of a running campaign. */
    fun saveScenario(uri: Uri, name: String) = perform("Das Szenario konnte nicht gesichert werden.") { val draft = checkNotNull(originDraft)
        withContext(Dispatchers.IO) { val bytes = ascendancy.data.ScenarioFile.encode(ascendancy.data.Scenario(name.trim(), draft = draft)); checkNotNull(getApplication<Application>().contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) } }; notice = "Szenario „${name.trim()}“ gesichert" }
    fun openScenario(uri: Uri, done: (OriginDraft) -> Unit) { viewModelScope.launch {
        try { val scenario = withContext(Dispatchers.IO) { ascendancy.data.ScenarioFile.decode(checkNotNull(getApplication<Application>().contentResolver.openInputStream(uri)).use { stream -> val out = java.io.ByteArrayOutputStream(); val part = ByteArray(16_384); while (true) { val n = stream.read(part); if (n < 0) break; require(out.size() + n <= ascendancy.data.ScenarioFile.MAX_BYTES) { "Die Datei ist zu groß für ein Szenario." }; out.write(part, 0, n) }; out.toByteArray() }) }
            notice = null; done(scenario.draft) } catch (error: CancellationException) { throw error } catch (error: IllegalArgumentException) { notice = error.message } catch (_: Exception) { notice = "Die Datei konnte nicht gelesen werden." } } }

    fun import(uri: Uri) = perform("Import fehlgeschlagen. Prüfe Dateiformat und Version.") {
        repository.import(uri)
        slots = repository.slots()
        notice = "Spielstand importiert"
    }

    val battle = repository.battle
    val ground = repository.ground

    /** An exercise or a trial battle. It lives on a copy beside the campaign and is gone when the app is closed. [kind] null: the laboratory. */
    class Exercise(val arena: WorldState, val fleet: EntityId?, val kind: DrillKind?, val level: DrillLevel)
    var exercise by mutableStateOf<Exercise?>(null); private set
    val exerciseSession = kotlinx.coroutines.flow.MutableStateFlow<TacticalSession?>(null)
    /** What the last trial battle in the laboratory came to. */
    var trial by mutableStateOf<TacticalSession?>(null); private set

    fun beginExercise(fleet: EntityId, kind: DrillKind, level: DrillLevel) = perform("Die Übung konnte nicht vorbereitet werden.") {
        val now = checkNotNull(world.value); DrillDesk.block(now, fleet, kind)?.let { notice = it; return@perform }; speed = 0
        val arena = withContext(Dispatchers.Default) { DrillDesk.stage(now, fleet, kind, level) }; exerciseSession.value = DrillDesk.session(arena); exercise = Exercise(arena, fleet, kind, level) }
    fun beginTrial(blue: Map<EntityId, Int>, red: Map<EntityId, Int>, watch: Boolean) = perform("Das Probegefecht konnte nicht beginnen.") {
        val now = checkNotNull(world.value); speed = 0; val arena = DrillDesk.laboratory(now, blue, red, kotlin.random.Random.nextLong()) ?: run { notice = "Beide Seiten brauchen mindestens ein Schiff."; return@perform }
        val session = DrillDesk.session(arena)
        if (watch) { exerciseSession.value = session; exercise = Exercise(arena, null, null, DrillLevel.REGULAR) } else trial = withContext(Dispatchers.Default) { TacticalEngine.advance(TacticalEngine.delegate(session), TacticalSession.MAX_TICKS) } }
    fun leaveExercise() { battleSpeed = 0; exercise = null; exerciseSession.value = null }

    /** Ticks per tenth of a second. Zero is the tactical pause. */
    var battleSpeed by mutableStateOf(0)
        private set
    private var battleLoop: Job? = null

    /**
     * True while the tactical clock coroutine is still alive. After a pause the coroutine can still be
     * inside a tick that already started (advance runs on Dispatchers.Default) and writes that tick
     * when it returns. Only once this is false is a paused battle guaranteed not to change any more.
     */
    val battleClockActive: Boolean get() = battleLoop?.isActive == true

    fun playBattle(speed: Int) {
        require(speed in 0..2)
        battleSpeed = speed
        if (exercise != null) { if (speed > 0 && battleLoop?.isActive != true) battleLoop = viewModelScope.launch {
                while (battleSpeed > 0 && exerciseSession.value?.finished == false) { delay(100); val live = exerciseSession.value; if (battleSpeed > 0 && live != null) { val next = withContext(Dispatchers.Default) { TacticalEngine.advance(live, battleSpeed) }
                    // An order that came in during the step wins. The step is done again from there.
                    exerciseSession.compareAndSet(live, next) } }
                battleSpeed = 0 }
            return }
        if (speed == 0 || battleLoop?.isActive == true) {
            if (speed == 0 && (repository.battle.value != null || repository.ground.value != null)) checkpoint()
            return
        }
        battleLoop = viewModelScope.launch {
            try {
                while (battleSpeed > 0 && (repository.battle.value?.finished == false || repository.ground.value?.finished == false)) {
                    delay(100)
                    if (battleSpeed > 0) { if (repository.ground.value != null) repository.fightGround(battleSpeed) else repository.fight(battleSpeed) }
                }
            } catch (error: Exception) {
                showError(error, "Das Gefecht wurde angehalten, weil der Stand nicht gesichert werden konnte.")
            } finally {
                battleSpeed = 0
            }
        }
    }

    fun beginBattle(battleId: EntityId, done: () -> Unit) {
        speed = 0
        order(done) { actor -> TacticalOrder.Begin(commandId(), actor, battleId) }
    }

    /** [kind] null changes only behavior or aim and leaves the current order alone. */
    fun commandBattle(
        units: Set<EntityId>, kind: TacticalOrderKind?, x: Int = 0, y: Int = 0, target: EntityId? = null,
        formation: Formation = Formation.LINE, stance: Stance? = null, aim: AimPoint? = null, energy: Energy? = null,
    ) {
        val actor = world.value?.playerId ?: return
        exercise?.let { drill -> val live = exerciseSession.value ?: return
            when (val result = TacticalEngine.command(drill.arena, live, TacticalCommand(actor, units, kind, x, y, target, formation, stance, aim, energy))) { is Quote.Available -> exerciseSession.value = result.value; is Quote.Blocked -> notice = rejectionText(result.reason) }
            return }
        viewModelScope.launch {
            try {
                repository.command(TacticalCommand(actor, units, kind, x, y, target, formation, stance, aim, energy))?.let { notice = rejectionText(it) }
            } catch (error: Exception) {
                showError(error, "Befehl konnte nicht übermittelt werden.")
            }
        }
    }

    fun delegateBattle() {
        battleSpeed = 0
        if (exercise != null) { val live = exerciseSession.value ?: return; viewModelScope.launch { exerciseSession.value = withContext(Dispatchers.Default) { TacticalEngine.advance(TacticalEngine.delegate(live), TacticalSession.MAX_TICKS) } }; return }
        perform("Das Gefecht konnte nicht übergeben werden.") { repository.delegateBattle() }
    }

    /** The staff leads the whole battle, with the same rules as on the map. */
    fun resolveBattle(battleId: EntityId, done: () -> Unit) { speed = 0; order(done) { actor -> TacticalOrder.Resolve(commandId(), actor, battleId) } }

    fun concludeBattle(battleId: EntityId, done: () -> Unit) {
        battleSpeed = 0
        exercise?.let { drill -> val session = exerciseSession.value ?: return
            if (drill.kind == null) { trial = session; leaveExercise(); done() } else order({ leaveExercise(); done() }) { actor -> LegacyOrder.DrillLed(commandId(), actor, drill.fleet!!, drill.kind, drill.level, session) }
            return }
        order(done) { actor -> TacticalOrder.Conclude(commandId(), actor, battleId) }
    }

    fun beginGround(operation: EntityId, done: () -> Unit) {
        speed = 0
        order(done) { actor -> GroundOrder.Begin(commandId(), actor, operation) }
    }

    fun commandGround(squads: Set<String>, kind: SquadOrder, x: Int = 0, y: Int = 0, target: String? = null, formation: SquadFormation = SquadFormation.LINE) {
        val actor = world.value?.playerId ?: return
        viewModelScope.launch {
            try {
                repository.command(GroundCommand(actor, squads, kind, x, y, target, formation))?.let { notice = rejectionText(it) }
            } catch (error: Exception) {
                showError(error, "Befehl konnte nicht übermittelt werden.")
            }
        }
    }

    fun landWave() {
        viewModelScope.launch { try { repository.land() } catch (error: Exception) { showError(error, "Befehl konnte nicht übermittelt werden.") } }
    }

    fun delegateGround() {
        battleSpeed = 0
        perform("Das Gefecht konnte nicht übergeben werden.") { repository.delegateGround() }
    }

    fun concludeGround(operation: EntityId, done: () -> Unit) {
        battleSpeed = 0
        order(done) { actor -> GroundOrder.Conclude(commandId(), actor, operation) }
    }

    fun loadCompanionPortrait(uri: Uri, fullBody: Boolean = false) = loadPortrait(uri, companion = true, fullBody = fullBody)

    fun clearCompanionFullBody() = updateOriginDraft { it.copy(companion = it.companion.copy(fullBody = null)) }

    fun loadPersonPortrait(uri: Uri, person: EntityId) = loadPortrait(uri, forActiveCampaign = true, person = person)

    fun clearCompanionPortrait() = updateOriginDraft { it.copy(companion = it.companion.copy(portrait = null)) }

    fun clearPersonPortrait(person: EntityId) = perform("Porträt konnte nicht entfernt werden.") {
        repository.updatePortrait(person, null)
        notice = "Porträt entfernt"
    }

    fun loadPortrait(uri: Uri, forActiveCampaign: Boolean = false, companion: Boolean = false, person: EntityId? = null, fullBody: Boolean = false) =
        perform("Das ausgewählte Porträt konnte nicht gelesen werden.") {
            val target = originDraft?.id
            val decoded = PortraitImporter.decodeForCrop(getApplication<Application>().contentResolver, uri)
            pendingCropFullBody = fullBody
            pendingCropBitmap = decoded
            pendingCropForActiveCampaign = forActiveCampaign
            pendingCropDraft = target.takeUnless { forActiveCampaign }
            pendingCropCompanion = companion
            pendingCropPerson = person
        }

    /** Takes one of the pictures that come with the game. It is kept like an imported one, so nothing about saves changes. */
    fun choosePortrait(face: ascendancy.model.AssetId, forActiveCampaign: Boolean = false, companion: Boolean = false) = perform("Das Porträt konnte nicht übernommen werden.") {
        val path = art.path(face, "thumbnail") ?: return@perform
        val target = originDraft?.id
        val source = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { getApplication<Application>().assets.open(path).use { android.graphics.BitmapFactory.decodeStream(it) } } ?: return@perform
        val encoded = try { PortraitImporter.encodeCrop(source) } finally { source.recycle() }
        if (forActiveCampaign && world.value != null) { repository.updatePortrait(encoded); notice = "Porträt aktualisiert" }
        else if (target != null && originDraft?.id == target) updateOriginDraft { if (companion) it.copy(companion = it.companion.copy(portrait = encoded)) else it.copy(portrait = encoded) }
    }

    fun confirmPortraitCrop(centerX: Float, centerY: Float, zoom: Float) =
        perform("Porträtausschnitt konnte nicht gespeichert werden.") {
            val source = pendingCropBitmap ?: return@perform
            val encoded = PortraitImporter.encodeCrop(source, centerX, centerY, zoom, if (pendingCropFullBody) 2f / 3f else 1f)
            if (pendingCropForActiveCampaign && world.value != null) {
                val person = pendingCropPerson
                if (person == null) repository.updatePortrait(encoded) else repository.updatePortrait(person, encoded)
                notice = "Porträt aktualisiert"
            } else if (pendingCropDraft != null && originDraft?.id == pendingCropDraft) {
                val companion = pendingCropCompanion
                updateOriginDraft {
                    when {
                        pendingCropFullBody -> it.copy(companion = it.companion.copy(fullBody = encoded))
                        companion -> it.copy(companion = it.companion.copy(portrait = encoded))
                        else -> it.copy(portrait = encoded)
                    }
                }
            }
            discardPortraitCrop()
        }

    fun clearActivePortrait() = perform("Porträt konnte nicht entfernt werden.") {
        if (world.value != null) {
            repository.updatePortrait(null)
            notice = "Porträt entfernt"
        }
    }

    fun clearDraftPortrait() = updateOriginDraft { it.copy(portrait = null) }

    fun discardPortraitCrop() {
        // Compose may still draw the previous frame. Let Android release it after the last reference.
        pendingCropBitmap = null
        pendingCropForActiveCampaign = false
        pendingCropDraft = null
        pendingCropCompanion = false
        pendingCropFullBody = false
        pendingCropPerson = null
    }

    fun toggleHaptics(value: Boolean) {
        haptics = value
        preference("haptics", value.toString())
    }

    fun toggleCrisisPause(value: Boolean) {
        crisisPause = value
        preference("crisisPause", value.toString())
    }

    fun volumes(music: Int = musicVolume, effects: Int = effectVolume, ui: Int = uiVolume, air: Int = airVolume, master: Int = masterVolume, voice: Int = voiceVolume, store: Boolean = true) {
        voiceVolume = voice; masterVolume = master; musicVolume = music; effectVolume = effects; uiVolume = ui; airVolume = air
        audio.volumes(music, effects, ui, air, master, voice)
        if (store) { preference("voiceVolume", voice.toString()); preference("masterVolume", master.toString()); preference("musicVolume", music.toString()); preference("effectVolume", effects.toString()); preference("uiVolume", ui.toString()); preference("airVolume", air.toString()) }
    }

    /** Back to the volumes of a new installation. Only on request: an update never touches a slider. */
    fun resetSound() {
        val usual = ascendancy.app.audio.GameAudio.USUAL
        volumes(usual.music, usual.effects, usual.ui, usual.atmosphere, usual.master, usual.voice)
    }

    val soundPreset get() = ascendancy.app.audio.SoundPreset.of(musicVolume, airVolume, effectVolume, uiVolume, voiceVolume)
    fun choose(preset: ascendancy.app.audio.SoundPreset) = preset.levels.let { volumes(it.music, it.effects, it.ui, it.atmosphere, masterVolume, it.voice) }

    fun tryOut(channel: ascendancy.app.audio.SoundChannel, report: (String) -> Unit) = audio.tryOut(channel, report)

    private val noise by lazy { ascendancy.app.audio.NoiseCheck(getApplication()) }
    private var noiseEnd: Job? = null
    /** The game itself is silent while the way out of the phone is listened to. It comes back by itself. */
    fun checkNoise(step: ascendancy.app.audio.NoiseCheck.Step) {
        noiseEnd?.cancel(); audio.foreground(false); noise.play(step)
        noiseEnd = viewModelScope.launch { delay(4_400); noise.end(); audio.foreground(foreground) }
    }
    fun noiseReport() = noise.report(audio)

    fun readMessage(text: String, report: (String) -> Unit) = audio.speak(text, report)

    fun toggleAutoQuality(value: Boolean) { autoQuality = value; preference("autoQuality", value.toString()) }

    fun chooseQuality(value: ascendancy.app.battle.BattleQuality) {
        battleQuality = value
        preference("battleQuality", value.name)
    }

    fun toggleAnimations(value: Boolean) {
        animationsEnabled = value
        preference("animationsEnabled", value.toString())
    }

    fun lookFor(value: MapLens) { galaxyLens = value; preference("galaxyLens", value.name) }

    fun filterGalaxy(value: String) {
        galaxyFilter = value
        preference("galaxyFilter", value)
    }

    fun filterReports(value: String) {
        reportFilter = value
        preference("reportFilter", value)
    }

    fun markDispatchRead(id: EntityId) {
        if (id.value in readDispatches) return
        val report = world.value?.dispatches?.find { it.id == id } ?: return
        viewModelScope.launch {
            try { repository.markRead(report) } catch (error: Exception) { showError(error, "Lesestatus konnte nicht gespeichert werden.") }
        }
        readDispatches = readDispatches + id.value
    }

    fun toggleFavorite(key: String) {
        favorites = if (key in favorites) favorites - key else favorites + key
        storeKeys("favorites", favorites)
    }

    fun visit(key: String) {
        if (recent.firstOrNull() == key) return
        recent = (listOf(key) + (recent - key)).take(8)
        storeKeys("recent", recent)
    }

    private suspend fun readKeys(key: String): List<String> =
        repository.preference(key)?.split('|')?.filter { it.isNotBlank() }.orEmpty()

    private fun storeKeys(key: String, values: Collection<String>) = preference(key, values.joinToString("|"))

    private fun preference(name: String, value: String) {
        viewModelScope.launch {
            try {
                repository.writePreference(name, value)
            } catch (error: Exception) {
                showError(error, "Einstellung konnte nicht gespeichert werden.")
            }
        }
    }

    private fun perform(errorMessage: String, operation: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                operation()
            } catch (error: Exception) {
                showError(error, errorMessage)
            } finally {
                busy = false
            }
        }
    }

    private fun showError(error: Exception, message: String) {
        if (error is CancellationException) throw error
        Log.w(TAG, message, error)
        notice = message
    }

    private fun OriginDraft.identified() = if (id.isNotEmpty()) this else copy(id = UUID.randomUUID().toString())

    private fun commandId() = EntityId("cmd.${UUID.randomUUID()}")

    private suspend fun loadSession() {
        loadIntro()
        val resume = repository.resumeLatest()
        slots = repository.slots()
        haptics = repository.preference("haptics") != "false"
        crisisPause = repository.preference("crisisPause") != "false"
        animationsEnabled = repository.preference("animationsEnabled") != "false"
        npc.restore { repository.preference(it) }
        suspend fun volume(name: String, usual: Int) = repository.preference(name)?.toIntOrNull()?.coerceIn(0, 100) ?: usual
        volumes(volume("musicVolume", musicVolume), volume("effectVolume", effectVolume), volume("uiVolume", uiVolume), volume("airVolume", airVolume), master = volume("masterVolume", masterVolume), voice = volume("voiceVolume", voiceVolume), store = false)
        battleQuality = repository.preference("battleQuality")?.let { name -> ascendancy.app.battle.BattleQuality.entries.find { it.name == name } } ?: battleQuality
        autoQuality = repository.preference("autoQuality") != "false"
        followBattle = repository.preference("followBattle") == "true"
        galaxyLens = repository.preference("galaxyLens")?.let { name -> MapLens.entries.find { it.name == name } } ?: MapLens.ALL
        favorites = readKeys("favorites").toSet()
        recent = readKeys("recent")
        readDispatches = world.value?.service?.readReports.orEmpty()
        galaxyFilter = repository.preference("galaxyFilter") ?: "Alle"
        hiddenLayers = repository.preference("galaxyHidden")?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
        reportFilter = repository.preference("reportFilter") ?: "Alle"
        originDraft = repository.loadOriginDraft()?.identified()
        otherDraft = repository.loadOriginDraft(other = true)?.identified()
        if (resume.recovered) notice = "Letzter intakter Autospeicher wiederhergestellt."
        if (resume.unavailable) notice = "Autospeicher nicht lesbar. In den Speicherständen kann ein anderer Stand geladen werden."
    }

    // Stays behind the last property. A fast answer of the disk continues before the constructor is done, and a property
    // declared further down does not exist yet. That broke the first reading of the saves now and then.
    init {
        viewModelScope.launch {
            try {
                art = ArtCatalog.load(application)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                Log.w(TAG, "Asset manifest unavailable", error)
            }
        }
        viewModelScope.launch {
            try {
                loadSession()
            } catch (error: Exception) {
                showError(error, "Spielstände konnten nicht geöffnet werden.")
            } finally {
                busy = false
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(1_200)
                if (!foreground || !inCampaign || speed == 0 || busy) continue
                val step = launch {
                    try {
                        val before = world.value
                        if (repository.advance(speed, crisisPause, checkpoint = false)) {
                            speed = 0
                            notice = stopReason(before, world.value)
                        }
                    } catch (error: Exception) {
                        if (error is CancellationException) throw error
                        speed = 0
                        showError(error, "Autospeicher fehlgeschlagen. Die Zeit wurde angehalten.")
                    }
                }
                pendingAdvance = step
                step.join()
                pendingAdvance = null
            }
        }
    }

    companion object {
        val SPEEDS = listOf(0, 1, 5, 20, 100)
        const val INTRO_PAGES = 5
        const val INTRO_DONE = -1
        private const val TAG = "RepublicOS"
    }
}

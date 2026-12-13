package ascendancy.app

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ascendancy.app.art.ArtCatalog
import ascendancy.app.ui.rejectionText
import ascendancy.data.CampaignRepository
import ascendancy.data.PortraitImporter
import ascendancy.data.SaveSlot
import ascendancy.model.CommanderDraft
import ascendancy.model.CommanderPortrait
import ascendancy.model.EntityId
import ascendancy.simulation.FlightPlan
import ascendancy.simulation.Order
import ascendancy.simulation.OrderResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    var favorites by mutableStateOf(emptySet<String>())
        private set
    var recent by mutableStateOf(emptyList<String>())
        private set
    var galaxyFilter by mutableStateOf("Alle")
        private set
    var reportFilter by mutableStateOf("Alle")
        private set
    var portraitPreview by mutableStateOf<CommanderPortrait?>(null)
        private set
    var draftPortrait by mutableStateOf<CommanderPortrait?>(null)
        private set
    var foreground = false
    var inCampaign = false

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
                val resume = repository.resumeLatest()
                slots = repository.slots()
                haptics = repository.preference("haptics") != "false"
                crisisPause = repository.preference("crisisPause") != "false"
                favorites = readKeys("favorites").toSet()
                recent = readKeys("recent")
                galaxyFilter = repository.preference("galaxyFilter") ?: "Alle"
                reportFilter = repository.preference("reportFilter") ?: "Alle"
                if (resume.recovered) notice = "Letzter intakter Autospeicher wiederhergestellt."
                if (resume.unavailable) notice = "Autospeicher nicht lesbar. In den Speicherständen kann ein anderer Stand geladen werden."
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
                try {
                    if (repository.advance(speed, crisisPause)) {
                        speed = 0
                        notice = "Krisenpause · Meldung aus Vulpter"
                    }
                } catch (error: Exception) {
                    speed = 0
                    showError(error, "Autospeicher fehlgeschlagen. Die Zeit wurde angehalten.")
                }
            }
        }
    }

    fun changeSpeed(value: Int) {
        require(value in SPEEDS)
        speed = value
    }

    fun dismissNotice() { notice = null }

    fun start(draft: CommanderDraft, done: () -> Unit) = perform("Kampagne konnte nicht erstellt werden.") {
        repository.start(draft)
        speed = 0
        draftPortrait = null
        recent = emptyList()
        storeKeys("recent", recent)
        done()
    }

    fun move(fleet: EntityId, destination: EntityId, ship: EntityId?, plan: FlightPlan, done: () -> Unit) =
        order(done) { actor -> Order.Move(commandId(), actor, fleet, destination, ship, plan) }

    fun commission(yard: EntityId, hull: EntityId, done: () -> Unit) =
        order(done) { actor -> Order.Commission(commandId(), actor, yard, hull) }

    private fun order(done: () -> Unit, create: (EntityId) -> Order) = perform("Auftrag konnte nicht gespeichert werden.") {
        val actor = checkNotNull(world.value).playerId
        when (val result = repository.order(create(actor))) {
            is OrderResult.Applied -> {
                notice = "Auftrag erteilt"
                done()
            }
            is OrderResult.Refused -> notice = rejectionText(result.reason)
            OrderResult.AlreadyApplied -> done()
        }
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
        } finally {
            slots = repository.slots()
        }
        done()
    }

    fun export(slot: SaveSlot, uri: Uri) = perform("Export ist fehlgeschlagen.") {
        repository.export(slot.id, uri)
        notice = "Spielstand exportiert"
    }

    fun import(uri: Uri) = perform("Import fehlgeschlagen. Prüfe Dateiformat und Version.") {
        repository.import(uri)
        slots = repository.slots()
        notice = "Spielstand importiert"
    }

    fun loadPortrait(uri: Uri) = perform("Das ausgewählte Porträt konnte nicht gelesen werden.") {
        portraitPreview = PortraitImporter.crop(getApplication<Application>().contentResolver, uri)
    }

    fun usePortraitPreview() {
        draftPortrait = portraitPreview
        portraitPreview = null
    }

    fun clearDraftPortrait() { draftPortrait = null }

    fun discardPortraitPreview() { portraitPreview = null }

    fun toggleHaptics(value: Boolean) {
        haptics = value
        preference("haptics", value.toString())
    }

    fun toggleCrisisPause(value: Boolean) {
        crisisPause = value
        preference("crisisPause", value.toString())
    }

    fun filterGalaxy(value: String) {
        galaxyFilter = value
        preference("galaxyFilter", value)
    }

    fun filterReports(value: String) {
        reportFilter = value
        preference("reportFilter", value)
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

    private fun commandId() = EntityId("cmd.${UUID.randomUUID()}")

    companion object {
        val SPEEDS = listOf(0, 1, 5, 20, 100)
        private const val TAG = "RepublicOS"
    }
}

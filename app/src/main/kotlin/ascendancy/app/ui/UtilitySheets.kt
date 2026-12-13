package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.data.SaveKind
import ascendancy.model.WorldState
import ascendancy.designsystem.*

@Composable
internal fun InlineNotice(model: CampaignViewModel) {
    val notice = model.notice ?: return
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
        Text(notice, style = MaterialTheme.typography.bodyMedium)
        TextButton(model::dismissNotice) { Text("Schließen") }
    }
}

@Composable
internal fun SettingsSheet(model: CampaignViewModel) {
    SheetColumn {
        Eyebrow("REPUBLICOS")
        Text("Einstellungen", style = MaterialTheme.typography.headlineMedium)
        RepublicRow("Haptisches Feedback", "Kurze Rückmeldung bei der Zeitsteuerung.", trailing = {
            Switch(
                checked = model.haptics, onCheckedChange = model::toggleHaptics,
                modifier = Modifier.testTag("haptic_toggle").semantics { contentDescription = "Haptisches Feedback" },
            )
        })
        HorizontalDivider()
        RepublicRow("Automatische Krisenpause", "Hält die Uhr bei einer neuen akuten Versorgungsstörung an.", trailing = {
            Switch(
                checked = model.crisisPause, onCheckedChange = model::toggleCrisisPause,
                modifier = Modifier.testTag("crisis_toggle").semantics { contentDescription = "Automatische Krisenpause" },
            )
        })
        HorizontalDivider()
        Caption("Animationen folgen der Systemeinstellung. Die App speichert ausschließlich lokal.")
        Eyebrow("V0.1 · ENTWICKLUNGSBUILD", Republic.Muted)
        InlineNotice(model)
    }
}

@Composable
internal fun SaveSheet(model: CampaignViewModel, world: WorldState?, loaded: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var exportId by rememberSaveable { mutableStateOf<Long?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.import(uri)
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val slot = model.slots.find { it.id == exportId }
        if (uri != null && slot != null) model.export(slot, uri)
        exportId = null
    }
    SheetColumn {
        Eyebrow("LOKALES ARCHIV")
        Text("Speicherstände", style = MaterialTheme.typography.headlineMedium)
        InlineNotice(model)
        if (world != null) {
            OutlinedTextField(
                name, { name = it.take(48) }, Modifier.fillMaxWidth().testTag("save_name"),
                label = { Text("Name für neuen Spielstand") }, singleLine = true,
            )
            PrimaryAction(
                "Jetzt speichern",
                { model.save(name) { name = "" } },
                Modifier.fillMaxWidth().testTag("save_confirm"),
                Glyphs.Save, enabled = !model.busy && name.trim().isNotEmpty(),
            )
        }
        SecondaryAction(
            "Spielstand importieren", { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            Modifier.fillMaxWidth(), enabled = !model.busy,
        )
        if (model.slots.isEmpty()) Caption("Hier erscheinen Autospeicher und manuelle Spielstände.")
        model.slots.forEach { slot ->
            val kind = when (slot.kind) {
                SaveKind.AUTO -> "Automatisch"
                SaveKind.MANUAL -> "Manuell"
                SaveKind.RECOVERY -> "Sicherung"
            }
            HorizontalDivider()
            RepublicRow(
                slot.name, "$kind · ${timestamp(slot.hour)}" + if (slot.damaged) " · Nicht lesbar" else "",
                icon = if (slot.damaged) Glyphs.WarningAmber else Glyphs.Folder,
                onClick = { selected = if (selected == slot.id) null else slot.id }, trailing = { RowArrow() },
            )
            if (selected == slot.id) {
                Caption(if (slot.damaged) "Die Datei wurde für eine mögliche Wiederherstellung erhalten."
                    else "Der gewählte Stand wird zur aktiven Kampagne.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryAction(
                        "Laden", { model.restore(slot, loaded) }, Modifier.weight(1f),
                        enabled = !slot.damaged && !model.busy,
                    )
                    SecondaryAction("Exportieren", {
                        exportId = slot.id
                        exporter.launch("ascendancy-${slot.id}.json")
                    }, Modifier.weight(1f), enabled = !model.busy)
                }
            }
        }
    }
}

private data class SearchItem(val detail: Detail, val title: String, val category: String)

@Composable
internal fun SearchSheet(world: WorldState, model: CampaignViewModel, select: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val listings = remember(world) {
        buildList {
            add(SearchItem(Detail(DetailKind.LEDGER), "Dienstkonto", "Verwalten"))
            world.shipyards.forEach { add(SearchItem(Detail(DetailKind.YARD, it.id), it.name, "Fertigung")) }
            world.systems.forEach { add(SearchItem(Detail(DetailKind.SYSTEM, it.id), it.name, "System")) }
            world.fleets.forEach { add(SearchItem(Detail(DetailKind.FLEET, it.id), it.name, "Verband")) }
            world.ships.forEach { add(SearchItem(Detail(DetailKind.SHIP, it.id), it.name, world.hull(it.hullId).name)) }
            world.people.forEach { add(SearchItem(Detail(DetailKind.PERSON, it.id), it.name, it.duty)) }
            world.dispatches.asReversed().forEach { add(SearchItem(Detail(DetailKind.REPORT, it.id), world.brief(it).title, "HoloNet")) }
        }
    }
    val favorites = listings.filter { it.detail.key in model.favorites }
    val recent = model.recent.mapNotNull { key -> listings.find { it.detail.key == key } }
    SheetColumn {
        Text("Suche und Befehle", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            query, { query = it.take(70) }, Modifier.fillMaxWidth(),
            label = { Text("System, Schiff, Person oder Meldung") },
            leadingIcon = { Icon(Glyphs.Search, null) }, singleLine = true,
        )
        if (query.isBlank()) {
            if (favorites.isNotEmpty()) {
                Eyebrow("FAVORITEN")
                favorites.forEach { ResultRow(it, select) }
            }
            if (recent.isNotEmpty()) {
                Eyebrow("ZULETZT GEÖFFNET")
                recent.forEach { ResultRow(it, select) }
            }
            Eyebrow("SCHNELLZUGRIFF")
            listings.filter { it.detail.kind in setOf(DetailKind.LEDGER, DetailKind.YARD, DetailKind.FLEET) }
                .take(8).forEach { ResultRow(it, select) }
        } else {
            val matches = listings.filter { it.title.contains(query.trim(), true) || it.category.contains(query.trim(), true) }
            if (matches.isEmpty()) Caption("Keine passenden Einträge.")
            matches.take(30).forEach { ResultRow(it, select) }
            if (matches.size > 30) Caption("30 von ${matches.size} Treffern. Verfeinere die Suche für weitere Einträge.")
        }
    }
}

@Composable
private fun ResultRow(item: SearchItem, select: (Detail) -> Unit) {
    RepublicRow(item.title, item.category, onClick = { select(item.detail) }, trailing = { RowArrow() })
}

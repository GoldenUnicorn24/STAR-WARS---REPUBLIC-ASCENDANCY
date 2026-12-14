package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.BuildConfig
import ascendancy.app.CampaignViewModel
import ascendancy.data.SaveKind
import ascendancy.designsystem.*
import ascendancy.model.WorldState

@Composable
internal fun InlineNotice(model: CampaignViewModel) {
    val notice = model.notice ?: return
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
        Text(notice, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
        TextButton(model::dismissNotice) { Text("Schließen") }
    }
}

@Composable
internal fun SettingsSheet(model: CampaignViewModel) {
    SheetColumn {
        Eyebrow("REPUBLICOS 3.0")
        Text("Einstellungen", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Oled.copy(alpha = 0.45f), padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            RepublicRow("Haptisches Feedback", "Kurze Rückmeldung bei Zeitsteuerung und Aktionen.", trailing = {
                Switch(
                    checked = model.haptics,
                    onCheckedChange = model::toggleHaptics,
                    modifier = Modifier.testTag("haptic_toggle").semantics { contentDescription = "Haptisches Feedback" },
                )
            })
            RepublicHairline()
            RepublicRow("Automatische Krisenpause", "Hält die Spielzeit bei einer akuten Versorgungsstörung an.", trailing = {
                Switch(
                    checked = model.crisisPause,
                    onCheckedChange = model::toggleCrisisPause,
                    modifier = Modifier.testTag("crisis_toggle").semantics { contentDescription = "Automatische Krisenpause" },
                )
            })
            RepublicHairline()
            RepublicRow("Animationen & Bewegung", "Dezente Übergänge und Bewegungseffekte im Hauptmenü.", trailing = {
                Switch(
                    checked = model.animationsEnabled,
                    onCheckedChange = model::toggleAnimations,
                    modifier = Modifier.testTag("animations_toggle").semantics { contentDescription = "Animationen" },
                )
            })
        }
        Caption("Systemweite Einstellungen für reduzierte Bewegung werden stets respektiert. Alle Daten bleiben offline auf diesem Gerät.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Eyebrow("V${BuildConfig.VERSION_NAME} · THE FACE OF THE REPUBLIC", Republic.Muted)
            Eyebrow("${model.art.count()} ASSETS GELADEN", Republic.Blue)
        }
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
        Text("Speicherstände", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
        InlineNotice(model)
        if (world != null) {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Oled.copy(alpha = 0.45f)) {
                Eyebrow("MANUELLE SICHERUNG", Republic.Blue)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(48) },
                    modifier = Modifier.fillMaxWidth().testTag("save_name"),
                    label = { Text("Name für neuen Spielstand") },
                    singleLine = true,
                    shape = Republic.SmallCorner,
                )
                PrimaryAction(
                    label = "Jetzt speichern",
                    onClick = { model.save(name) { name = "" } },
                    modifier = Modifier.fillMaxWidth().testTag("save_confirm"),
                    icon = Glyphs.Save,
                    enabled = !model.busy && name.trim().isNotEmpty(),
                )
            }
        }
        SecondaryAction(
            label = "Spielstand importieren",
            onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            modifier = Modifier.fillMaxWidth(),
            icon = Glyphs.Folder,
            enabled = !model.busy,
        )
        if (model.slots.isEmpty()) {
            EmptyStatePanel(Glyphs.Folder, "Keine Speicherstände", "Hier erscheinen automatische und manuelle Spielstände.")
        } else {
            model.slots.forEach { slot ->
                val kind = when (slot.kind) {
                    SaveKind.AUTO -> "Automatisch"
                    SaveKind.MANUAL -> "Manuell"
                    SaveKind.RECOVERY -> "Sicherung"
                }
                val tint = when {
                    slot.damaged -> Republic.Amber
                    slot.kind == SaveKind.MANUAL -> Republic.Blue
                    slot.kind == SaveKind.AUTO -> Republic.Mint
                    else -> Republic.Neutral
                }
                RepublicHairline()
                RepublicRow(
                    title = slot.name,
                    subtitle = "$kind · ${timestamp(slot.hour)}" + if (slot.damaged) " · Nicht lesbar" else "",
                    icon = if (slot.damaged) Glyphs.WarningAmber else Glyphs.Folder,
                    tint = tint,
                    onClick = { selected = if (selected == slot.id) null else slot.id },
                    trailing = { RowArrow() },
                )
                if (selected == slot.id) {
                    Caption(
                        if (slot.damaged) "Die Datei wurde für eine mögliche Wiederherstellung erhalten."
                        else "Der gewählte Spielstand wird sofort als aktive Kampagne geladen.",
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryAction(
                            label = "Laden",
                            onClick = { model.restore(slot, loaded) },
                            modifier = Modifier.weight(1f),
                            enabled = !slot.damaged && !model.busy,
                        )
                        SecondaryAction(
                            label = "Exportieren",
                            onClick = {
                                exportId = slot.id
                                exporter.launch("ascendancy-${slot.id}.json")
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !model.busy,
                        )
                    }
                }
            }
        }
    }
}

private data class SearchItem(val detail: Detail, val title: String, val category: String, val icon: ImageVector)

@Composable
internal fun SearchSheet(world: WorldState, model: CampaignViewModel, select: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Alle") }
    val listings = remember(world.systems, world.bodies, world.organizations, world.positions,
        world.people, world.fleets, world.ships, world.shipyards, world.dispatches, world.chronicle) {
        buildList {
            add(SearchItem(Detail(DetailKind.LEDGER), "Dienstkonto", "Verwalten", Glyphs.AccountBalance))
            add(SearchItem(Detail(DetailKind.ORGANIZATIONS), "Organisationen verwalten", "Aktionen", Glyphs.Hub))
            add(SearchItem(Detail(DetailKind.CHRONICLE), "Chronik durchsuchen", "Aktionen", Glyphs.Article))
            add(SearchItem(Detail(DetailKind.PERSON, world.playerId), "Eigene Personalakte öffnen", "Aktionen", Glyphs.Badge))
            world.organizations.forEach { add(SearchItem(Detail(DetailKind.ORGANIZATION, it.id), it.name, "Organisation", Glyphs.Hub)) }
            world.positions.forEach {
                val organization = world.organizationsById.getValue(it.organizationId)
                add(SearchItem(Detail(DetailKind.POSITION, it.id), it.name, "Dienstposten · ${organization.name}", Glyphs.Badge))
            }
            world.bodies.filter { it.kind != ascendancy.model.BodyKind.STAR }.forEach {
                add(SearchItem(Detail(DetailKind.BODY, it.id), it.name, "${it.kind.label} · ${world.system(it.systemId).name}", Glyphs.Public))
            }
            world.chronicle.searchable().forEach {
                add(SearchItem(Detail(DetailKind.EVENT, it.id), it.effect, "Ereignis · ${galacticDate(it.hour)}", Glyphs.Article))
            }
            world.shipyards.forEach { add(SearchItem(Detail(DetailKind.YARD, it.id), it.name, "Fertigung", Glyphs.Construction)) }
            world.systems.forEach { add(SearchItem(Detail(DetailKind.SYSTEM, it.id), it.name, "System · ${it.region}", Glyphs.Public)) }
            world.fleets.forEach { add(SearchItem(Detail(DetailKind.FLEET, it.id), it.name, "Verband", Glyphs.Hub)) }
            world.ships.forEach { add(SearchItem(Detail(DetailKind.SHIP, it.id), it.name, "${world.hull(it.hullId).name}-Klasse", Glyphs.Ship)) }
            world.people.forEach { add(SearchItem(Detail(DetailKind.PERSON, it.id), it.name, "Person · ${it.duty}", Glyphs.Badge)) }
            world.dispatches.asReversed().forEach { add(SearchItem(Detail(DetailKind.REPORT, it.id), world.brief(it).title, "HoloNet", Glyphs.Article)) }
        }
    }
    val favorites = listings.filter { it.detail.key in model.favorites }
    val recent = model.recent.mapNotNull { key -> listings.find { it.detail.key == key } }

    SheetColumn {
        Eyebrow("BEFEHLSPALETTE", Republic.Blue)
        Text("Suche und Befehle", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(70) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Name, Akte oder Aktion") },
            leadingIcon = { Icon(Glyphs.Search, null, tint = Republic.Muted) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton({ query = "" }) { Icon(Glyphs.Close, "Leeren", Modifier.size(18.dp)) } }
            } else null,
            singleLine = true,
            shape = Republic.SmallCorner,
        )
        ScrollableTabs(listOf("Alle", "Person", "Organisation", "System", "Dienstposten", "Ereignis", "Aktionen"), category, onSelect = { category = it })
        if (query.isBlank() && category == "Alle") {
            if (favorites.isNotEmpty()) {
                Eyebrow("FAVORITEN", Republic.Blue)
                favorites.forEach { ResultRow(it, select) }
            }
            if (recent.isNotEmpty()) {
                Eyebrow("ZULETZT GEÖFFNET", Republic.Muted)
                recent.forEach { ResultRow(it, select) }
            }
            Eyebrow("SCHNELLZUGRIFF", Republic.Muted)
            listings.filter { it.detail.kind in setOf(DetailKind.LEDGER, DetailKind.YARD, DetailKind.FLEET, DetailKind.ORGANIZATIONS, DetailKind.CHRONICLE) }
                .take(8).forEach { ResultRow(it, select) }
        } else {
            val matches = listings.filter {
                (category == "Alle" || it.category.startsWith(category)) &&
                    (it.title.contains(query.trim(), true) || it.category.contains(query.trim(), true))
            }
            if (matches.isEmpty()) {
                EmptyStatePanel(Glyphs.Search, "Keine Treffer", "Zum aktuellen Suchtext und Filter gibt es keine Einträge.")
            }
            matches.take(30).forEach { ResultRow(it, select) }
            if (matches.size > 30) Caption("30 von ${matches.size} Treffern. Verfeinere die Suche für weitere Einträge.")
        }
    }
}

@Composable
private fun ResultRow(item: SearchItem, select: (Detail) -> Unit) {
    RepublicRow(
        title = item.title,
        subtitle = item.category,
        icon = item.icon,
        onClick = { select(item.detail) },
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

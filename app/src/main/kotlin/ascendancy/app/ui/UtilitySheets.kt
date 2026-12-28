@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ascendancy.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.BuildConfig
import ascendancy.app.CampaignViewModel
import ascendancy.app.audio.SoundChannel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.data.ArchivePreview
import ascendancy.data.SaveKind
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.TimeTargets

/**
 * Global CompositionLocal enabling any list row or card across the app to open
 * the unified single-layer RepublicOS 4.0 Long-Press Quick Action Sheet.
 */
internal sealed interface QuickTarget {
    data class PersonTarget(val personId: EntityId) : QuickTarget
    data class ShipTarget(val shipId: EntityId) : QuickTarget
    data class FleetTarget(val fleetId: EntityId) : QuickTarget
    data class OrganizationTarget(val orgId: EntityId) : QuickTarget
    data class SystemTarget(val systemId: EntityId) : QuickTarget
}

internal val LocalQuickActionOpener = staticCompositionLocalOf<(QuickTarget) -> Unit> { {} }

@Composable
internal fun InlineNotice(model: CampaignViewModel) {
    val notice = model.notice ?: return
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
        Text(notice, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
        PremiumTertiaryButton("Schließen", model::dismissNotice, color = Republic.Blue)
    }
}

/**
 * RepublicOS 4.0 Compact Control Center: Time Speed + Real Working Toggles + Live Runtime Asset Telemetry.
 */
@Composable
internal fun ControlCenterSheet(
    world: WorldState,
    model: CampaignViewModel,
    onSpeed: (Int) -> Unit,
    jumped: () -> Unit = {},
) {
    val portraitCount = model.art.countByType("portrait")
    val shipClasses = model.art.distinctIdsByType("ship")
    val planetCount = model.art.countByType("planet")

    SheetColumn {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Eyebrow("ZEIT UND STEUERUNG", Republic.Blue)
                Text(galacticDate(world.hour), style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
            }
            StatusBadge(
                text = if (model.speed == 0) "Pausiert" else "${model.speed}× Aktiv",
                color = if (model.speed == 0) Republic.Muted else Republic.Mint,
            )
        }
        Caption("Bei 1× dauert eine Spielstunde etwa 1,2 Sekunden. Nichts läuft weiter, solange die App geschlossen ist.")
        InlineNotice(model)
        val targets = remember(world) { TimeTargets.of(world) }
        targets.take(4).forEachIndexed { index, target -> key(world.hour, index) { TimeButton(world, model, target, Modifier.fillMaxWidth().testTag("time_target_$index"), jumped) } }
        if (targets.isNotEmpty()) Caption("Der Sprung endet früher, wenn eine Krise, ein Feindkontakt oder eine Entscheidung dich braucht.")
        ClockOptions(model.speed, onSpeed)

        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Oled.copy(alpha = 0.45f), padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            Eyebrow("SCHNELLSCHALTER", Republic.Muted)
            PremiumSwitchRow(
                title = "Automatische Krisenpause",
                subtitle = "Pausiert bei akuter Versorgungsstörung automatisch.",
                checked = model.crisisPause,
                onCheckedChange = model::toggleCrisisPause,
                icon = Glyphs.WarningAmber,
                accent = Republic.Amber,
            )
            RepublicHairline()
            PremiumSwitchRow(
                title = "Haptisches Feedback",
                subtitle = "Dezente Systemhaptik bei Befehlen und Zeitwechseln.",
                checked = model.haptics,
                onCheckedChange = model::toggleHaptics,
                icon = Glyphs.Bolt,
                accent = Republic.Blue,
            )
            RepublicHairline()
            PremiumSwitchRow(
                title = "Animationen & Übergänge",
                subtitle = "Respektiert zusätzlich Android Reduced Motion.",
                checked = model.animationsEnabled,
                onCheckedChange = model::toggleAnimations,
                icon = Glyphs.Sliders,
                accent = Republic.Mint,
            )
        }

        CompactMetricStrip(
            listOf(
                Triple("GRAFIKEN", "${model.art.count()} WebP", Republic.Blue),
                Triple("FLOTTE/EINH.", "$shipClasses Kl. · ${model.art.distinctIdsByType("unit")} Einh.", Republic.Mint),
                Triple("WELTEN/ORGS", "$planetCount Pl. · ${model.art.distinctIdsByType("organization")} Org.", Republic.Paper),
            ),
        )
    }
}

@Composable
internal fun SettingsSheet(model: CampaignViewModel, replayIntro: () -> Unit = {}) {
    val portraitCount = model.art.countByType("portrait")
    val shipAssets = model.art.countByType("ship")
    val planetCount = model.art.countByType("planet")
    val unitCount = model.art.countByType("unit")
    val orgCount = model.art.countByType("organization")

    SheetColumn {
        Text("Einstellungen", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        OsSection("Bedienung")
        Column(Modifier.fillMaxWidth()) {
            model.world.collectAsState().value?.let { now -> val guided = ascendancy.simulation.FirstSteps.guided(now)
                PremiumSwitchRow(title = "Geführtes Spiel", subtitle = "Tagesziele in den ersten Tagen und kurze Hinweise. Gilt für die laufende Karriere.", checked = guided,
                    onCheckedChange = { on -> model.guide(if (on) ascendancy.model.GuideMode.ON else ascendancy.model.GuideMode.OFF) }, modifier = Modifier.testTag("guided_toggle").semantics { contentDescription = "Geführtes Spiel" })
                RepublicHairline() }
            PremiumSwitchRow(
                title = "Haptisches Feedback",
                subtitle = "Kurze Rückmeldung bei Zeitsteuerung und Aktionen.",
                checked = model.haptics,
                onCheckedChange = model::toggleHaptics,
                modifier = Modifier.testTag("haptic_toggle").semantics { contentDescription = "Haptisches Feedback" },
            )
            RepublicHairline()
            PremiumSwitchRow(
                title = "Automatische Krisenpause",
                subtitle = "Hält die Zeit an, wenn der Nachschub stockt oder ein Gefecht beginnt.",
                checked = model.crisisPause,
                onCheckedChange = model::toggleCrisisPause,
                modifier = Modifier.testTag("crisis_toggle").semantics { contentDescription = "Automatische Krisenpause" },
            )
            RepublicHairline()
            PremiumSwitchRow(
                title = "Animationen & Bewegung",
                subtitle = "Dezente Übergänge und Parallaxe im Hauptmenü.",
                checked = model.animationsEnabled,
                onCheckedChange = model::toggleAnimations,
                modifier = Modifier.testTag("animations_toggle").semantics { contentDescription = "Animationen" },
            )
        }

        SoundSettings(model)
        OsSection("Gefechtsdarstellung")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ascendancy.app.battle.BattleQuality.entries.forEach { level -> PremiumFilterChip(level.label, model.battleQuality == level, { model.chooseQuality(level) }, Modifier.testTag("settings_quality_${level.name}")) }
        }
        Caption(model.battleQuality.note)
        PremiumSwitchRow("Kamera folgt dem Gefecht", if (model.animationsEnabled) "Sie zeigt deine Auswahl und ihr Ziel. Sobald du die Ansicht verschiebst, gehört sie dir." else "Braucht eingeschaltete Animationen.", model.followBattle, model::follow, Modifier.testTag("follow_switch"))
        PremiumSwitchRow("Bei Rucklern vereinfachen", "Nimmt Effekte aus einem Gefecht, das dein Gerät nicht flüssig zeichnet. Regeln und Tempo bleiben gleich.", model.autoQuality, model::toggleAutoQuality, Modifier.testTag("settings_auto_quality"))

        OsSection("ASCENDANCY AI", note = "experimentell")
        NpcModelSection(model.npc)

        OsSection("Updates")
        UpdateCenterSection()

        OsSection("Hilfe")
        OsRow("Einführung erneut ansehen", "Fünf kurze Seiten. Deine Spielstände bleiben unberührt.", Modifier.testTag("intro_replay"),
            lead = { Icon(Glyphs.Article, null, Modifier.size(22.dp), tint = Os.action) }, onClick = replayIntro)

        OsSection("Deine Daten")
        Text("Alles bleibt auf diesem Gerät: Spielstände, Bilder und Einstellungen. Die App hat keinen Internetzugriff, kein Konto und keine Werbung.", Modifier.testTag("privacy_note"), style = Os.body, color = Os.text)
        FactLine("Bilder im Paket", "${model.art.count()}: $shipAssets Schiffe, $unitCount Einheiten, $planetCount Welten, $orgCount Organisationen, $portraitCount Porträts")
        FactLine("Version", "${BuildConfig.VERSION_NAME}, Spielstandformat ${ascendancy.data.SaveCodec.VERSION}")
        InlineNotice(model)
    }
}

@Composable
internal fun SaveSheet(model: CampaignViewModel, world: WorldState?, loaded: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var exportId by rememberSaveable { mutableStateOf<Long?>(null) }
    var archivePreview by remember { mutableStateOf<Pair<Uri, ArchivePreview>?>(null) }
    val archiveExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) model.exportArchive(uri)
    }
    val archiveImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.previewArchive(uri) { archivePreview = uri to it }
    }
    archivePreview?.let { (uri, preview) ->
        val canRestore = model.slots.isEmpty()
        AlertDialog(
            onDismissRequest = { archivePreview = null },
            title = { Text("Sicherung geprüft") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${preview.slots} Spielstände, davon ${preview.damagedSlots} als beschädigt markiert. "+
                        "${preview.settings} gespeicherte Einstellungen.")
                    Text(if (canRestore) "Die Wiederherstellung ersetzt die aktuellen Einstellungen."
                        else "Die Wiederherstellung ist in einem leeren Spielstandsarchiv verfügbar.")
                }
            },
            confirmButton = {
                if (canRestore) {
                    TextButton(onClick = { model.restoreArchive(uri, preview) { archivePreview = null } }, enabled = !model.busy) {
                        Text("Wiederherstellen")
                    }
                } else {
                    TextButton(onClick = { archivePreview = null }) { Text("Schließen") }
                }
            },
            dismissButton = {
                if (canRestore) TextButton(onClick = { archivePreview = null }) { Text("Abbrechen") }
            },
        )
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.import(uri)
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val slot = model.slots.find { it.id == exportId }
        if (uri != null && slot != null) model.export(slot, uri)
        exportId = null
    }
    SheetColumn {
        Text("Speicherstände", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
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
                PremiumPrimaryButton(
                    label = "Jetzt speichern",
                    onClick = { model.save(name) { name = "" } },
                    modifier = Modifier.fillMaxWidth().testTag("save_confirm"),
                    icon = Glyphs.Save,
                    enabled = !model.busy && name.trim().isNotEmpty(),
                )
            }
        }
        if (model.slots.isEmpty()) {
            EmptyStatePanel(Glyphs.Folder, "Keine Speicherstände", "Hier erscheinen automatische und manuelle Spielstände.")
        } else {
            // One save after the other is read in the background. Only the short line of each is kept.
            val lines = remember { mutableStateMapOf<Long, SaveLine>() }
            LaunchedEffect(model.slots) { for (slot in model.slots) if (!slot.damaged && slot.id !in lines) ashore { model.preview(slot.id) }?.let { lines[slot.id] = SaveLine.of(it) } }
            model.slots.forEach { slot ->
                val kind = when (slot.kind) {
                    SaveKind.AUTO -> "Automatisch"
                    SaveKind.MANUAL -> "Manuell"
                    SaveKind.RECOVERY -> "Sicherung"
                }
                val line = lines[slot.id]
                Row(Modifier.fillMaxWidth().plate(if (selected == slot.id) Republic.Raised else Republic.Base, edge = if (selected == slot.id) Republic.Blue else Republic.Edge)
                    .clickable(role = Role.Button) { selected = if (selected == slot.id) null else slot.id }.testTag("slot_${slot.id}").height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.l)) {
                    Box(Modifier.width(104.dp).heightIn(min = 104.dp).fillMaxHeight().background(Republic.Oled), Alignment.Center) {
                        if (line != null) PlaceBackdrop(line.art, Republic.Metal)
                        else Icon(if (slot.damaged) Glyphs.WarningAmber else Glyphs.Folder, null, Modifier.size(20.dp), tint = if (slot.damaged) Republic.Amber else Republic.Subtle)
                    }
                    Column(Modifier.weight(1f).padding(vertical = Os.m).padding(end = Os.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(slot.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                        Text("$kind · ${timestamp(slot.hour)}" + if (slot.damaged) " · Nicht lesbar" else "", style = Os.note, color = if (slot.damaged) Republic.Amber else Republic.Metal)
                        if (line != null) {
                            Text("${line.name} · ${line.rank}", style = Os.note, color = Os.text)
                            Text(listOfNotNull(line.place, line.mission).joinToString(" · "), style = Os.note, color = Os.quiet)
                        }
                    }
                }
                if (selected == slot.id) {
                    if (!slot.damaged) key(slot.id) {
                        var preview by remember { mutableStateOf<WorldState?>(null) }
                        var loading by remember { mutableStateOf(true) }
                        LaunchedEffect(slot.id) {
                            preview = ashore { model.preview(slot.id) }
                            loading = false
                        }
                        val snapshot = preview
                        if (snapshot != null) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PersonPortrait(snapshot, snapshot.playerId, 48)
                                Column {
                                    Text(snapshot.player.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                                    Caption(snapshot.primaryRank(snapshot.playerId)?.name ?: snapshot.player.duty)
                                }
                            }
                        } else Caption(if (loading) "Vorschau wird geladen …" else "Vorschau nicht verfügbar")
                    }
                    Caption(
                        if (slot.damaged) "Die Datei wurde für eine mögliche Wiederherstellung erhalten."
                        else "Der gewählte Spielstand wird sofort als aktive Kampagne geladen.",
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PremiumPrimaryButton(
                            label = "Laden",
                            onClick = { model.restore(slot, loaded) },
                            modifier = Modifier.weight(1f).testTag("slot_load"),
                            enabled = !slot.damaged && !model.busy,
                        )
                        PremiumSecondaryButton(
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
        Disclosure("Sichern und übertragen", "Dateien importieren, alles sichern, Sicherung öffnen", "slots_transfer", open = model.slots.isEmpty()) {
            PremiumSecondaryButton(
                label = "Spielstand importieren",
                onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
                modifier = Modifier.fillMaxWidth(),
                icon = Glyphs.Folder,
                enabled = !model.busy,
            )
            PremiumSecondaryButton(
                label = "Alle Spielstände und Einstellungen sichern",
                onClick = { archiveExporter.launch("republic-ascendancy-sicherung.rasc") },
                modifier = Modifier.fillMaxWidth().testTag("export_archive"),
                enabled = !model.busy,
            )
            PremiumSecondaryButton(
                label = "Vollständige Sicherung öffnen",
                onClick = { archiveImporter.launch(arrayOf("application/octet-stream")) },
                modifier = Modifier.fillMaxWidth().testTag("import_archive"),
                enabled = !model.busy,
            )
        }
    }
}

private enum class SearchGroup(val label: String) {
    ALL("Alle"),
    CHARACTERS("Charaktere"),
    ORGANIZATIONS("Organisationen"),
    FACTIONS("Fraktionen"),
    SYSTEMS("Systeme"),
    PLANETS("Planeten"),
    FLEETS("Flotten"),
    SHIPS("Schiffe"),
    POSITIONS("Dienstposten"),
    EVENTS("Ereignisse"),
    ACTIONS("Aktionen"),
}

private data class SearchItem(
    val detail: Detail,
    val title: String,
    val subtitle: String,
    val group: SearchGroup,
    val icon: ImageVector,
    val tint: Color = Republic.Blue,
    val personId: EntityId? = null,
    val orgId: EntityId? = null,
    val allegiance: Allegiance? = null,
    val hullArtwork: AssetId? = null,
    val planetArtwork: AssetId? = null,
)

/**
 * RepublicOS 4.0 Universal Search covering all 10 categories with live portraits,
 * Clone Wars faction/organization emblems, and ship thumbnails.
 */
@Composable
internal fun SearchSheet(world: WorldState, model: CampaignViewModel, select: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedGroup by rememberSaveable { mutableStateOf(SearchGroup.ALL.label) }
    val listings = remember(
        world.systems, world.bodies, world.factions, world.organizations, world.positions,
        world.people, world.fleets, world.ships, world.shipyards, world.dispatches, world.chronicle,
        world.memberships, world.ranks, world.appointments, world.playerId, world.hulls, model.art,
    ) {
        buildList {
            // Actions
            add(SearchItem(Detail(DetailKind.LEDGER), "Dienstkonto öffnen", "Aktion · Finanzen & Buchungen", SearchGroup.ACTIONS, Glyphs.AccountBalance, Republic.Mint))
            add(SearchItem(Detail(DetailKind.ORGANIZATIONS), "Organisationsstruktur öffnen", "Aktion · Hierarchie & Ämter", SearchGroup.ACTIONS, Glyphs.AccountTree, Republic.Blue))
            add(SearchItem(Detail(DetailKind.CHRONICLE), "Chronik durchsuchen", "Aktion · Weltgeschichte", SearchGroup.ACTIONS, Glyphs.History, Republic.Blue))
            add(SearchItem(Detail(DetailKind.PERSON, world.playerId), "Eigene Personalakte", "Aktion · Rang, Skills & Beziehungen", SearchGroup.ACTIONS, Glyphs.Badge, Republic.Blue, personId = world.playerId))
            world.shipyards.forEach {
                add(SearchItem(Detail(DetailKind.YARD, it.id), it.name, "Aktion · Werft & Produktion (${it.slots} Plätze)", SearchGroup.ACTIONS, Glyphs.Construction, Republic.Amber))
            }
            world.facilities.filter { it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY) }.forEach { fac ->
                add(SearchItem(Detail(DetailKind.TRAINING, fac.id), fac.name, "Aktion · ${fac.kind.label} (${world.system(fac.systemId).name})", SearchGroup.ACTIONS, Glyphs.Shield, Republic.Crimson))
            }
            world.groundFormations.filter { !it.garrison }.forEach { formation ->
                val alg = world.factions.first { it.id == formation.factionId }.allegiance
                add(
                    SearchItem(
                        detail = Detail(DetailKind.FORMATION, formation.id),
                        title = formation.name,
                        subtitle = "${formation.tier.label} · ${number(formation.manpower.toLong())} Personal · ${world.system(formation.systemId).name}",
                        group = SearchGroup.FLEETS,
                        icon = Glyphs.Flag,
                        tint = allegianceColor(alg),
                        allegiance = alg,
                    ),
                )
            }
            // Factions (links to root organization or organizations browser)
            world.factions.forEach { faction ->
                val rootOrg = world.organizations.singleOrNull { it.factionId == faction.id && it.parentId == null }
                val targetDetail = rootOrg?.let { Detail(DetailKind.ORGANIZATION, it.id) } ?: Detail(DetailKind.ORGANIZATIONS)
                val sysCount = world.systems.count { it.controllerId == faction.id }
                add(
                    SearchItem(
                        detail = targetDetail,
                        title = faction.name,
                        subtitle = "Fraktion · ${allegianceLabel(faction.allegiance)} · $sysCount Systeme",
                        group = SearchGroup.FACTIONS,
                        icon = factionEmblemIcon(faction.allegiance),
                        tint = allegianceColor(faction.allegiance),
                        allegiance = faction.allegiance,
                    ),
                )
            }
            // Organizations
            world.organizations.forEach { org ->
                add(
                    SearchItem(
                        detail = Detail(DetailKind.ORGANIZATION, org.id),
                        title = org.name,
                        subtitle = "Organisation · ${organizationCategoryLabel(org)}",
                        group = SearchGroup.ORGANIZATIONS,
                        icon = organizationSealIcon(org),
                        tint = organizationAccent(org, world),
                        orgId = org.id,
                    ),
                )
            }
            // Characters
            world.people.filter { it.id !in world.hidden }.forEach { person ->
                val rank = world.primaryRank(person.id)?.name
                val sub = listOfNotNull(rank, person.duty.takeIf { it.isNotBlank() }).joinToString(" · ")
                add(
                    SearchItem(
                        detail = Detail(DetailKind.PERSON, person.id),
                        title = person.name,
                        subtitle = "Charakter · $sub",
                        group = SearchGroup.CHARACTERS,
                        icon = Glyphs.Badge,
                        tint = allegianceColor(world.allegianceOf(person)),
                        personId = person.id,
                    ),
                )
            }
            // Fleets
            world.fleets.forEach { fleet ->
                val flagship = world.flagshipHull(fleet)
                add(
                    SearchItem(
                        detail = Detail(DetailKind.FLEET, fleet.id),
                        title = fleet.name,
                        subtitle = "Flotte · ${world.shipsByFleet[fleet.id].orEmpty().size} Schiffe · ${world.location(fleet)}",
                        group = SearchGroup.FLEETS,
                        icon = Glyphs.Hub,
                        tint = Republic.Blue,
                        hullArtwork = flagship?.artwork,
                    ),
                )
            }
            // Ships
            world.ships.forEach { ship ->
                val hull = world.hull(ship.hullId)
                add(
                    SearchItem(
                        detail = Detail(DetailKind.SHIP, ship.id),
                        title = ship.name,
                        subtitle = "Schiff · ${hull.name}-Klasse · Zustand ${ship.condition} %",
                        group = SearchGroup.SHIPS,
                        icon = Glyphs.Ship,
                        tint = conditionColor(ship.condition),
                        hullArtwork = hull.artwork,
                    ),
                )
            }
            // Star Systems
            world.systems.forEach { sys ->
                val alg = world.allegiance(sys)
                add(
                    SearchItem(
                        detail = Detail(DetailKind.SYSTEM, sys.id),
                        title = sys.name,
                        subtitle = "System · ${sys.region} · ${allegianceLabel(alg)}",
                        group = SearchGroup.SYSTEMS,
                        icon = Glyphs.Public,
                        tint = allegianceColor(alg),
                        allegiance = alg,
                        planetArtwork = sys.artwork ?: AssetId(sys.id.value),
                    ),
                )
            }
            // Planets & Bodies
            world.bodies.filter { it.kind != BodyKind.STAR }.forEach { body ->
                val bodyArt = model.art.resolveBody(body, variant = "thumbnail")?.id
                add(
                    SearchItem(
                        detail = Detail(DetailKind.BODY, body.id),
                        title = body.name,
                        subtitle = "${body.kind.label} · ${world.system(body.systemId).name}",
                        group = SearchGroup.PLANETS,
                        icon = Glyphs.Orbit,
                        tint = Republic.Blue,
                        planetArtwork = bodyArt,
                    ),
                )
            }
            // Positions
            world.positions.forEach { pos ->
                val org = world.organizationsById[pos.organizationId]
                add(
                    SearchItem(
                        detail = Detail(DetailKind.POSITION, pos.id),
                        title = pos.name,
                        subtitle = "Dienstposten · ${org?.name.orEmpty()}",
                        group = SearchGroup.POSITIONS,
                        icon = Glyphs.Award,
                        tint = Republic.Blue,
                    ),
                )
            }
            // Events & HoloNet
            world.chronicle.searchable().forEach { ev ->
                add(
                    SearchItem(
                        detail = Detail(DetailKind.EVENT, ev.id),
                        title = ev.effect,
                        subtitle = "Ereignis · ${galacticDate(ev.hour)}",
                        group = SearchGroup.EVENTS,
                        icon = Glyphs.History,
                        tint = eventKindColor(ev.kind),
                    ),
                )
            }
            world.dispatches.asReversed().forEach { dispatch ->
                val b = world.brief(dispatch)
                add(
                    SearchItem(
                        detail = Detail(DetailKind.REPORT, dispatch.id),
                        title = b.title,
                        subtitle = "HoloNet · ${b.category}",
                        group = SearchGroup.EVENTS,
                        icon = Glyphs.Sensors,
                        tint = b.color,
                    ),
                )
            }
        }
    }
    val favorites = listings.filter { it.detail.key in model.favorites }.distinctBy { it.detail.key }
    val recent = model.recent.mapNotNull { key -> listings.find { it.detail.key == key } }

    SheetColumn {
        Eyebrow("UNIVERSALE SUCHE & BEFEHLSPALETTE", Republic.Blue)
        Text("Suche und Befehle", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
        PremiumTextField(
            value = query,
            onValueChange = { query = it.take(70) },
            placeholder = "Person, Schiff, Organisation, System …",
            leadingIcon = Glyphs.Search,
        )
        ScrollableTabs(
            options = SearchGroup.entries.map { it.label },
            selected = selectedGroup,
            onSelect = { selectedGroup = it },
        )
        if (query.isBlank() && selectedGroup == SearchGroup.ALL.label) {
            if (favorites.isNotEmpty()) {
                Eyebrow("FAVORITEN", Republic.Blue)
                favorites.forEach { SearchResultRow(world, it, select) }
            }
            if (recent.isNotEmpty()) {
                Eyebrow("ZULETZT GEÖFFNET", Republic.Muted)
                recent.forEach { SearchResultRow(world, it, select) }
            }
            Eyebrow("SCHNELLZUGRIFF", Republic.Muted)
            listings.filter { it.group == SearchGroup.ACTIONS || it.group == SearchGroup.FLEETS || it.group == SearchGroup.FACTIONS }
                .take(8).forEach { SearchResultRow(world, it, select) }
        } else {
            val trimmed = query.trim()
            val matches = listings.filter { item ->
                (selectedGroup == SearchGroup.ALL.label || item.group.label == selectedGroup) &&
                    (trimmed.isEmpty() || item.title.contains(trimmed, true) || item.subtitle.contains(trimmed, true))
            }
            if (matches.isEmpty()) {
                EmptyStatePanel(Glyphs.Search, "Keine Treffer", "Zum aktuellen Suchtext und Filter gibt es keine Einträge.")
            }
            matches.take(30).forEach { SearchResultRow(world, it, select) }
            if (matches.size > 30) Caption("30 von ${matches.size} Treffern angezeigt. Verfeinere die Suche für weitere Einträge.")
        }
    }
}

@Composable
private fun SearchResultRow(world: WorldState, item: SearchItem, select: (Detail) -> Unit) {
    val leadingSlot: (@Composable () -> Unit)? = when {
        item.personId != null -> {
            val person = world.peopleById[item.personId]
            if (person != null) {
                {
                    PersonPortrait(world, person.id, 38)
                }
            } else null
        }
        item.orgId != null -> {
            val org = world.organizationsById[item.orgId]
            if (org != null) {
                { OrganizationEmblem(org, world, size = 38) }
            } else null
        }
        item.hullArtwork != null && hasArtwork(item.hullArtwork, "thumbnail") -> {
            {
                Box(
                    Modifier
                        .size(width = 48.dp, height = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Republic.Oled)
                        .border(0.75.dp, Republic.Hairline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Artwork(item.hullArtwork, Modifier.fillMaxSize().padding(3.dp), variant = "thumbnail", contentScale = ContentScale.Fit)
                }
            }
        }
        item.planetArtwork != null && hasArtwork(item.planetArtwork, "hero") -> {
            {
                Box(
                    Modifier
                        .size(width = 48.dp, height = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Republic.Oled)
                        .border(0.75.dp, Republic.Hairline, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Artwork(item.planetArtwork, Modifier.fillMaxSize(), variant = "hero", contentScale = ContentScale.Crop)
                }
            }
        }
        item.allegiance != null -> {
            { FactionEmblem(item.allegiance, size = 36) }
        }
        else -> null
    }

    RepublicRow(
        title = item.title,
        subtitle = item.subtitle,
        icon = if (leadingSlot == null) item.icon else null,
        tint = item.tint,
        onClick = { select(item.detail) },
        leading = leadingSlot,
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

/**
 * Unified single-layer Long-Press Quick Action Sheet for People, Ships, Fleets, Organizations, and Systems.
 */
@Composable
internal fun EntityQuickActionSheet(
    world: WorldState,
    model: CampaignViewModel,
    target: QuickTarget,
    open: (Detail) -> Unit,
    onDismiss: () -> Unit,
) {
    when (target) {
        is QuickTarget.PersonTarget -> {
            val person = world.peopleById[target.personId] ?: return
            val detail = Detail(DetailKind.PERSON, person.id)
            val saved = detail.key in model.favorites
            val rank = world.primaryRank(person.id)
            PremiumQuickActionSheet(
                eyebrow = "SCHNELLAKTION · PERSONAL",
                title = person.name,
                subtitle = listOfNotNull(rank?.name, person.duty.takeIf { it.isNotBlank() }).joinToString(" · "),
                leading = {
                    PersonPortrait(world, person.id, 44)
                },
                actions = buildList {
                    add(
                        QuickActionOption(
                            label = "Personalakte öffnen",
                            subtitle = "Fähigkeiten, Beziehungen & Laufbahn",
                            icon = Glyphs.Badge,
                            onClick = { open(detail) },
                        ),
                    )
                    val primaryOrg = world.primaryMembership(person.id)?.organizationId?.let { world.organizationsById[it] }
                    if (primaryOrg != null) {
                        add(
                            QuickActionOption(
                                label = "Organisation: ${primaryOrg.name}",
                                subtitle = "Hierarchie & Dienstposten prüfen",
                                icon = organizationSealIcon(primaryOrg),
                                tint = organizationAccent(primaryOrg, world),
                                onClick = { open(Detail(DetailKind.ORGANIZATION, primaryOrg.id)) },
                            ),
                        )
                    }
                    add(
                        QuickActionOption(
                            label = if (saved) "Aus Favoriten entfernen" else "Als Favorit merken",
                            subtitle = "Direktzugriff in der Befehlspalette",
                            icon = if (saved) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                            tint = if (saved) Republic.Amber else Republic.Mint,
                            onClick = { model.toggleFavorite(detail.key) },
                        ),
                    )
                },
                onDismiss = onDismiss,
            )
        }

        is QuickTarget.ShipTarget -> {
            val ship = world.ships.find { it.id == target.shipId } ?: return
            val hull = world.hull(ship.hullId)
            val fleet = world.fleets.find { it.id == ship.fleetId }
            val detail = Detail(DetailKind.SHIP, ship.id)
            val saved = detail.key in model.favorites
            PremiumQuickActionSheet(
                eyebrow = "SCHNELLAKTION · SCHIFF",
                title = ship.name,
                subtitle = "${hull.name}-Klasse · Zustand ${ship.condition} % · ${fleet?.name.orEmpty()}",
                leading = if (hasArtwork(hull.artwork, "thumbnail")) {
                    {
                        Box(
                            Modifier
                                .size(width = 56.dp, height = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Republic.Oled)
                                .border(0.75.dp, Republic.Hairline, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Artwork(hull.artwork, Modifier.fillMaxSize().padding(3.dp), variant = "thumbnail", contentScale = ContentScale.Fit)
                        }
                    }
                } else null,
                actions = buildList {
                    add(
                        QuickActionOption(
                            label = "Schiffsakte öffnen",
                            subtitle = "Kommandant, Zustand & Systeme",
                            icon = Glyphs.Ship,
                            onClick = { open(detail) },
                        ),
                    )
                    if (fleet != null) {
                        add(
                            QuickActionOption(
                                label = "Kurs für dieses Schiff setzen",
                                subtitle = "Verlegung über Hyperraumrouten planen",
                                icon = Glyphs.AltRoute,
                                tint = Republic.Mint,
                                enabled = fleet.voyage == null,
                                onClick = { open(Detail(DetailKind.COURSE, fleet.id, auxiliary = ship.id)) },
                            ),
                        )
                        add(
                            QuickActionOption(
                                label = "Verband öffnen: ${fleet.name}",
                                subtitle = world.location(fleet),
                                icon = Glyphs.Hub,
                                onClick = { open(Detail(DetailKind.FLEET, fleet.id)) },
                            ),
                        )
                    }
                    add(
                        QuickActionOption(
                            label = if (saved) "Aus Favoriten entfernen" else "Als Favorit merken",
                            icon = if (saved) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                            tint = if (saved) Republic.Amber else Republic.Mint,
                            onClick = { model.toggleFavorite(detail.key) },
                        ),
                    )
                },
                onDismiss = onDismiss,
            )
        }

        is QuickTarget.FleetTarget -> {
            val fleet = world.fleets.find { it.id == target.fleetId } ?: return
            val detail = Detail(DetailKind.FLEET, fleet.id)
            val saved = detail.key in model.favorites
            PremiumQuickActionSheet(
                eyebrow = "SCHNELLAKTION · FLOTTE",
                title = fleet.name,
                subtitle = "${world.shipsByFleet[fleet.id].orEmpty().size} Schiffe · ${world.location(fleet)}",
                actions = listOf(
                    QuickActionOption(
                        label = "Flottenakte öffnen",
                        subtitle = "Zusammensetzung & Einzelschiffe",
                        icon = Glyphs.Hub,
                        onClick = { open(detail) },
                    ),
                    QuickActionOption(
                        label = "Flugbefehl erteilen",
                        subtitle = if (fleet.voyage == null) "Zielsystem & Route wählen" else "Verband befindet sich bereits im Transit",
                        icon = Glyphs.AltRoute,
                        tint = Republic.Mint,
                        enabled = fleet.voyage == null,
                        onClick = { open(Detail(DetailKind.COURSE, fleet.id)) },
                    ),
                    QuickActionOption(
                        label = if (saved) "Aus Favoriten entfernen" else "Als Favorit merken",
                        icon = if (saved) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                        tint = if (saved) Republic.Amber else Republic.Mint,
                        onClick = { model.toggleFavorite(detail.key) },
                    ),
                ),
                onDismiss = onDismiss,
            )
        }

        is QuickTarget.OrganizationTarget -> {
            val org = world.organizationsById[target.orgId] ?: return
            val detail = Detail(DetailKind.ORGANIZATION, org.id)
            val saved = detail.key in model.favorites
            val members = world.memberships.count { it.organizationId == org.id }
            PremiumQuickActionSheet(
                eyebrow = "SCHNELLAKTION · ORGANISATION",
                title = org.name,
                subtitle = "${organizationCategoryLabel(org)} · $members Mitglieder",
                leading = { OrganizationEmblem(org, world, size = 44) },
                actions = listOf(
                    QuickActionOption(
                        label = "Organisationsakte öffnen",
                        subtitle = "Führung, Posten & Unterorganisationen",
                        icon = organizationSealIcon(org),
                        tint = organizationAccent(org, world),
                        onClick = { open(detail) },
                    ),
                    QuickActionOption(
                        label = "Gesamte Hierarchie anzeigen",
                        subtitle = "Alle Organisationen der Galaxis",
                        icon = Glyphs.AccountTree,
                        onClick = { open(Detail(DetailKind.ORGANIZATIONS)) },
                    ),
                    QuickActionOption(
                        label = if (saved) "Aus Favoriten entfernen" else "Als Favorit merken",
                        icon = if (saved) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                        tint = if (saved) Republic.Amber else Republic.Mint,
                        onClick = { model.toggleFavorite(detail.key) },
                    ),
                ),
                onDismiss = onDismiss,
            )
        }

        is QuickTarget.SystemTarget -> {
            val sys = world.systemsById[target.systemId] ?: return
            val detail = Detail(DetailKind.SYSTEM, sys.id)
            val saved = detail.key in model.favorites
            val alg = world.allegiance(sys)
            val readyFleet = world.fleets.firstOrNull { it.voyage == null && it.systemId != sys.id }
            PremiumQuickActionSheet(
                eyebrow = "SCHNELLAKTION · STERNENSYSTEM",
                title = sys.name,
                subtitle = "${sys.region} · ${allegianceLabel(alg)}",
                leading = { FactionEmblem(alg, size = 42) },
                actions = buildList {
                    add(
                        QuickActionOption(
                            label = "Systemakte öffnen",
                            subtitle = "Kontrolle, Infrastruktur & Himmelskörper",
                            icon = Glyphs.Public,
                            tint = allegianceColor(alg),
                            onClick = { open(detail) },
                        ),
                    )
                    if (readyFleet != null) {
                        add(
                            QuickActionOption(
                                label = "Verband nach ${sys.name} schicken",
                                subtitle = "Route mit ${readyFleet.name} prüfen",
                                icon = Glyphs.AltRoute,
                                tint = Republic.Mint,
                                onClick = { open(Detail(DetailKind.COURSE, readyFleet.id, target = sys.id)) },
                            ),
                        )
                    }
                    add(
                        QuickActionOption(
                            label = if (saved) "Aus Favoriten entfernen" else "Als Favorit merken",
                            icon = if (saved) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                            tint = if (saved) Republic.Amber else Republic.Mint,
                            onClick = { model.toggleFavorite(detail.key) },
                        ),
                    )
                },
                onDismiss = onDismiss,
            )
        }
    }
}

@Composable
private fun SoundSettings(model: CampaignViewModel) {
    var told by remember { mutableStateOf<String?>(null) }
    fun trial(channel: SoundChannel) { told = null; model.tryOut(channel) { told = it } }
    OsSection("Ton")
    val preset = model.soundPreset
    FilterLine(ascendancy.app.audio.SoundPreset.entries.map { it.label }, preset?.label.orEmpty()) { label -> told = null; model.choose(ascendancy.app.audio.SoundPreset.entries.first { it.label == label }) }
    Caption(preset?.text ?: "Eigene Einstellung.", Modifier.testTag("sound_preset"))
    Column(Modifier.fillMaxWidth().testTag("sound_settings")) {
        VolumeRow("Gesamtlautstärke", "Regelt alle Tonspuren gemeinsam. Aus heißt still, auch für Stimmen.", model.masterVolume, "volume_master") { model.volumes(master = it) }
        VolumeRow("Musik", "Ruhige Begleitung, im Gefecht treibend.", model.musicVolume, "volume_music", { trial(SoundChannel.MUSIC) }) { model.volumes(music = it) }
        VolumeRow("Atmosphäre", "Leise Klänge des Ortes: Schiff, Tempel, Dienststelle, Quartier, Gelände. Anfangs aus.", model.airVolume, "volume_air", { trial(SoundChannel.ATMOSPHERE) }) { model.volumes(air = it) }
        VolumeRow("Gefechtsgeräusche", "Geschütze, Schilde, Explosionen und Triebwerke.", model.effectVolume, "volume_effects", { trial(SoundChannel.EFFECTS) }) { model.volumes(effects = it) }
        VolumeRow("Stimmen", "Liest HoloNet-Nachrichten mit einer installierten deutschen Offline-Stimme vor.", model.voiceVolume, "volume_voice", { trial(SoundChannel.VOICE) }) { model.volumes(voice = it) }
        VolumeRow("Bedienung", "Leise Töne bei Befehlen, Warnungen und Nachrichten.", model.uiVolume, "volume_ui", { trial(SoundChannel.UI) }) { model.volumes(ui = it) }
        told?.let { Caption(it, Modifier.testTag("sound_trial")) }
        // Only in test builds: what really plays, for the search after unwanted noise.
        if (ascendancy.app.BuildConfig.DEBUG) {
            var state by remember { mutableStateOf("") }
            LaunchedEffect(Unit) { while (true) { state = model.audio.status(); kotlinx.coroutines.delay(1_000) } }
            Text("Testanzeige: $state", Modifier.testTag("sound_status"), style = Os.note, color = Os.quiet)
        }
        Disclosure("Rauschen eingrenzen", "Für den Fall, dass du ein Rauschen hörst", "noise_check") {
            Text("Hör dir beide Schritte in einem ruhigen Raum an. Rauscht es schon hier, kommt es vom Ausgang des Telefons oder vom Kopfhörer. Rauscht es erst mit Musik oder im Gefecht, liegt es am Spiel.", style = Os.body, color = Os.quiet)
            Row(horizontalArrangement = Arrangement.spacedBy(Os.s)) { ascendancy.app.audio.NoiseCheck.Step.entries.forEach { step -> PremiumSecondaryButton(step.label, { model.checkNoise(step); told = step.text }, Modifier.weight(1f).testTag("noise_${step.name}")) } }
            var report by remember { mutableStateOf<String?>(null) }; val clip = androidx.compose.ui.platform.LocalClipboardManager.current
            PremiumTertiaryButton(if (report == null) "Angaben zum Ton anzeigen" else "Angaben kopieren", { val now = model.noiseReport(); if (report != null) clip.setText(androidx.compose.ui.text.AnnotatedString(now)); report = now }, Modifier.testTag("noise_report"))
            report?.let { Text(it, Modifier.testTag("noise_text"), style = Os.note, color = Os.quiet) }
        }
        PremiumTertiaryButton("Ton zurücksetzen", { model.resetSound(); told = "Alle Regler stehen wieder auf den empfohlenen Werten." }, Modifier.testTag("sound_reset"))
    }
}

@Composable
private fun VolumeRow(title: String, note: String, value: Int, tag: String, trial: (() -> Unit)? = null, change: (Int) -> Unit) {
    var moving by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall, color = Os.text); Text(note, style = Os.note, color = Os.quiet) }
            Text(if (moving < 1f) "Aus" else "${moving.toInt()} %", style = MaterialTheme.typography.labelLarge, color = if (moving < 1f) Os.quiet else Os.action)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(moving, { moving = it }, Modifier.weight(1f).testTag(tag).semantics { contentDescription = "$title, Lautstärke" }, valueRange = 0f..100f, onValueChangeFinished = { change(moving.toInt()) })
            if (trial != null) TextButton(trial, Modifier.heightIn(min = 48.dp).testTag("${tag}_try").semantics { contentDescription = "$title anhören" }) { Text("Probe", color = Os.action) }
        }
    }
}

package ascendancy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.MapLens
import ascendancy.simulation.MilitaryRules
import ascendancy.simulation.Quote
import ascendancy.simulation.Rejection
import ascendancy.simulation.Rules
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Zoom and position of the map. It belongs to the area, not to the canvas, so list, full screen and files do not reset it. */
internal class MapPlace(zoom: Float = 1f, x: Float = 0f, y: Float = 0f) {
    var zoom by mutableFloatStateOf(zoom)
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)

    companion object { val Saver = androidx.compose.runtime.saveable.listSaver<MapPlace, Float>(save = { listOf(it.zoom, it.x, it.y) }, restore = { MapPlace(it[0], it[1], it[2]) }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Galaxy(
    world: WorldState,
    model: CampaignViewModel,
    wide: Boolean,
    selected: EntityId?,
    open: (Detail) -> Unit,
    fullScreen: Boolean,
    toggleFullMap: () -> Unit,
    openClock: () -> Unit,
    closeSelection: () -> Unit,
) {
    val filter = model.galaxyFilter
    var query by rememberSaveable { mutableStateOf("") }
    var showDirectory by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val showRoutes = "routes" !in model.hiddenLayers; val showSectors = "regions" !in model.hiddenLayers; val showInfluence = "influence" !in model.hiddenLayers; val showFront = "front" !in model.hiddenLayers
    var previewSystemId by rememberSaveable { mutableStateOf<String?>(null) }
    val place = rememberSaveable(saver = MapPlace.Saver) { MapPlace() }

    val lens = model.galaxyLens
    // With large type the symbols speak for themselves, their names go to the screen reader.
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.5f
    val visible = remember(world, filter, lens) {
        val wanted = if (lens == MapLens.ALL) null else lens.systems(world)
        world.systems.filter { (filter == "Alle" || allegianceLabel(world.allegiance(it)) == filter) && (wanted == null || it.id in wanted) }
    }
    val threats = remember(world) { ascendancy.simulation.FrontDesk.of(world).count { it.kind == ascendancy.simulation.FrontDesk.Kind.THREAT } }
    val front: @Composable () -> Unit = { TextButton({ open(Detail(DetailKind.FRONT)) }, Modifier.heightIn(min = 48.dp).testTag("open_front")) { Text(if (threats == 0) "Front" else "Front · $threats", color = if (threats > 0) Os.danger else Os.action, maxLines = 1, softWrap = false) } }
    val lensRow: @Composable () -> Unit = {
        // The four questions asked most, and the one in use. All ten stand under Ebenen, none of them behind a side scroll.
        val usual = listOf(MapLens.ALL, MapLens.CONTESTED, MapLens.MINE, MapLens.ORDERS)
        val shown = if (lens in usual) usual else usual.dropLast(1) + lens
        if (!showFilters) ScrollableTabs(shown.map { it.label }, lens.label, { label -> model.lookFor(MapLens.entries.first { it.label == label }) }, Modifier.testTag("map_lens"))
        // One question at a time, and the answer in words as well. The whole map needs none.
        if (lens != MapLens.ALL) Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (visible.isEmpty()) lens.none else "${visible.size} ${if (visible.size == 1) "System" else "Systeme"} · ${lens.about}", Modifier.weight(1f), style = Os.note, color = Os.quiet)
        }
    }
    val sorted = remember(visible, query) {
        visible.filter { it.name.contains(query.trim(), true) || it.region.contains(query.trim(), true) }.sortedBy { it.name }
    }
    val previewSystem = previewSystemId?.let { id -> world.systemsById[EntityId(id)] }

    val directory: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Systemverzeichnis")
                    Text("${sorted.size} Systeme", style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(55) },
                    modifier = Modifier.fillMaxWidth().testTag("system_query"),
                    label = { Text("System oder Region suchen") },
                    leadingIcon = { Icon(Glyphs.Search, null, Modifier.size(18.dp), tint = Republic.Muted) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton({ query = "" }) { Icon(Glyphs.Close, "Leeren", Modifier.size(18.dp)) } }
                    } else null,
                    singleLine = true,
                    shape = Republic.SmallCorner,
                )
            }
            if (sorted.isEmpty()) item { Caption("Keine passenden Sternensysteme.") }
            items(sorted, key = { it.id.value }) {
                SystemDirectoryRow(world, it, it.id == selected) { id ->
                    previewSystemId = null
                    open(Detail(DetailKind.SYSTEM, id))
                }
            }
        }
    }

    if (fullScreen || !wide) {
        // One work area. Full screen only takes away the bars around it, so nothing has to be learned twice.
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactIconPill(
                    icon = if (fullScreen) Glyphs.FullscreenExit else Glyphs.Fullscreen,
                    contentDescription = if (fullScreen) "Vollbild verlassen" else "Vollbildkarte",
                    label = null,
                    onClick = toggleFullMap,
                    modifier = Modifier.testTag(if (fullScreen) "exit_full_map" else "open_full_map"),
                )
                CompactIconPill(
                    icon = if (showDirectory && selected == null) Glyphs.Public else Glyphs.Search,
                    contentDescription = if (showDirectory && selected == null) "Karte zeigen" else "Systeme suchen",
                    label = if (large) null else if (showDirectory && selected == null) "Karte" else "Liste",
                    active = showDirectory && selected == null,
                    onClick = {
                        previewSystemId = null
                        if (selected != null) { closeSelection(); showDirectory = true } else showDirectory = !showDirectory
                    },
                    modifier = Modifier.testTag("map_search_toggle"),
                )
                CompactIconPill(
                    icon = Glyphs.Layers,
                    contentDescription = "Filter, Ebenen und Legende",
                    label = if (large) null else if (filter != "Alle") filter else "Ebenen",
                    active = showFilters || filter != "Alle",
                    onClick = { showFilters = !showFilters },
                    modifier = Modifier.testTag("map_filter_toggle"),
                )
                Spacer(Modifier.weight(1f))
                if (fullScreen) ClockPill(model.speed, openClock)
                else front()
            }
            if (!showDirectory || selected != null) Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) { lensRow() }
            AnimatedVisibility(showFilters) {
                Column(Modifier.fillMaxWidth().background(Republic.Base).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScrollableTabs(listOf("Alle", "Republik", "Separatisten", "Neutral"), filter, model::filterGalaxy)
                    Box(Modifier.testTag("map_lens_all")) { FilterLine(MapLens.entries.map { it.label }, lens.label) { label -> model.lookFor(MapLens.entries.first { it.label == label }) } }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        MapToggleChip("Routen", showRoutes) { model.toggleLayer("routes") }
                        MapToggleChip("Regionen", showSectors) { model.toggleLayer("regions") }
                        MapToggleChip("Einfluss", showInfluence) { model.toggleLayer("influence") }
                        MapToggleChip("Front", showFront, Modifier.testTag("layer_front")) { model.toggleLayer("front") }
                    }
                    Disclosure("Legende", null, "map_legend") { GalaxyLegend() }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
                val sideBySide = wide && maxWidth >= 610.dp && selected == null && showDirectory
                if (sideBySide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StarChartMap(
                            world = world,
                            visible = visible,
                            selected = previewSystem?.id,
                            showRoutes = showRoutes,
                            showSectors = showSectors, showInfluence = showInfluence, showFront = showFront,
                            place = place,
                            modifier = Modifier.weight(1.7f).fillMaxHeight(),
                            openSystem = { open(Detail(DetailKind.SYSTEM, it)) },
                            openFleet = { open(Detail(DetailKind.FLEET, it)) },
                        )
                        directory(Modifier.weight(1f).fillMaxHeight())
                    }
                } else if (showDirectory && selected == null) directory(Modifier.fillMaxSize())
                else {
                    StarChartMap(
                        world = world,
                        visible = visible,
                        selected = selected ?: previewSystem?.id,
                        showRoutes = showRoutes,
                        showSectors = showSectors, showInfluence = showInfluence, showFront = showFront,
                        place = place,
                        modifier = Modifier.fillMaxSize(),
                        openSystem = { id -> if (wide) open(Detail(DetailKind.SYSTEM, id)) else previewSystemId = id.value },
                        openFleet = { open(Detail(DetailKind.FLEET, it)) },
                    )
                    // The three signs are explained where they stand. Everything else is one touch away and lies over the map, not in a menu.
                    if (wide || previewSystem == null) MapKey(Modifier.align(Alignment.BottomStart).padding(8.dp))
                    if (!wide && previewSystem != null) SystemPreviewOverlay(world, previewSystem, model, open, { previewSystemId = null }, Modifier.align(Alignment.BottomCenter).padding(8.dp))
                }
            }
        }
        return
    }

    // Standard embedded Galaxy screen (Portrait + Landscape Master-Detail)
    Column(
        Modifier.fillMaxSize().padding(horizontal = Republic.Inset, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ViewHeading("Galaxis", "${world.systems.size} Systeme · Hyperraumkorridore")
            CompactIconPill(
                icon = Glyphs.Fullscreen,
                contentDescription = "Vollbildkarte",
                label = "Vollbild",
                onClick = toggleFullMap,
                modifier = Modifier.testTag("open_full_map"),
            )
        }
        ScrollableTabs(
            options = listOf("Alle", "Republik", "Separatisten", "Neutral"),
            selected = filter,
            onSelect = model::filterGalaxy,
        )
        lensRow()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val sideBySide = wide && maxWidth >= 610.dp && selected == null
            if (sideBySide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StarChartMap(
                        world = world,
                        visible = visible,
                        selected = selected,
                        showRoutes = showRoutes,
                        showSectors = showSectors, showInfluence = showInfluence, showFront = showFront,
                        place = place,
                        modifier = Modifier.weight(1.7f).fillMaxHeight(),
                        openSystem = { open(Detail(DetailKind.SYSTEM, it)) },
                        openFleet = { open(Detail(DetailKind.FLEET, it)) },
                    )
                    directory(Modifier.weight(1f).fillMaxHeight())
                }
            } else StarChartMap(
                world = world,
                visible = visible,
                selected = selected,
                showRoutes = showRoutes,
                showSectors = showSectors, showInfluence = showInfluence, showFront = showFront,
                place = place,
                modifier = Modifier.fillMaxSize(),
                openSystem = { open(Detail(DetailKind.SYSTEM, it)) },
                openFleet = { open(Detail(DetailKind.FLEET, it)) },
            )
        }
    }
}

/** Short answer to a tap on the map: who holds it, who is there, and how to get there. The file is one step further. */
@Composable
private fun SystemPreviewOverlay(world: WorldState, system: StarSystem, model: CampaignViewModel, open: (Detail) -> Unit, dismiss: () -> Unit, modifier: Modifier) {
    val faction = world.allegiance(system)
    val accent = allegianceColor(faction)
    val art = system.artwork ?: AssetId(system.id.value)
    val here = world.fleets.filter { it.systemId == system.id && it.voyage == null && world.shipsByFleet[it.id].orEmpty().isNotEmpty() }
    val own = here.filter { world.attended(it) }
    val battle = world.battles.firstOrNull { it.systemId == system.id }
    val mission = world.missions.firstOrNull { it.status == MissionStatus.ACTIVE && it.targetSystemId == system.id && world.fleetsById[it.fleetId]?.let { f -> world.canCommand(world.playerId, f) } == true }
    val mine = world.fleets.filter { world.attended(it) && it.systemId != system.id && world.shipsByFleet[it.id].orEmpty().isNotEmpty() }
    val course = remember(world, system.id) { mine.firstNotNullOfOrNull { fleet -> (Rules.flight(world, world.playerId, fleet.id, system.id) as? Quote.Available)?.let { fleet to it.value } } }
    val blocked = if (course == null && mine.isNotEmpty()) (Rules.flight(world, world.playerId, mine.first().id, system.id) as? Quote.Blocked)?.reason else null
    Box(modifier.fillMaxWidth().plate(Republic.Base, edge = accent.copy(alpha = 0.6f)).testTag("system_preview")) {
        Box(Modifier.fillMaxWidth().height(132.dp)) {
            PlaceBackdrop(art, accent)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Republic.Base.copy(alpha = 0.1f), Republic.Base.copy(alpha = 0.7f), Republic.Base))))
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 44.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                FactionEmblem(faction, size = 34)
                Column(Modifier.weight(1f)) {
                    Text(system.name, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
                    Text("${system.region} · ${allegianceLabel(faction)}" + if (system.ownerId != system.controllerId) " · besetzt, gehört ${world.factions.first { it.id == system.ownerId }.name}" else "", style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
                }
                if (system.id in world.blockades) StateMark("Gesperrt", Os.danger, Glyphs.Lock)
                IconButton(dismiss, Modifier.size(48.dp)) { Icon(Glyphs.Close, "Vorschau schließen", Modifier.size(18.dp), tint = Republic.Muted) }
            }
            val facts = listOfNotNull(
                battle?.let { "Gefecht im Gang" }, mission?.let { "Ziel: ${it.kind.label}" }, own.takeIf { it.isNotEmpty() }?.let { "Eigene Verbände: ${it.joinToString { f -> f.name }}" },
                (here.size - own.size).takeIf { it > 0 }?.let { "$it ${if (it == 1) "weiterer Verband" else "weitere Verbände"}" }, "Werft".takeIf { world.shipyards.any { y -> y.systemId == system.id } })
            system.economy?.let { e -> val known = ascendancy.simulation.Intel.of(world, system.id); Text("Sicherheit ${ascendancy.simulation.Intel.percent(world, system.id, e.security)}, Infrastruktur ${ascendancy.simulation.Intel.percent(world, system.id, e.infrastructure)}. ${known.source.label}, Stand ${timestamp(known.hour).substringBefore(" ·")}", Modifier.testTag("preview_intel"), style = Os.note, color = Os.quiet) }
            if (facts.isNotEmpty()) Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = if (battle != null) Republic.Amber else Republic.Paper)
            if (course != null) {
                val (fleet, plan) = course
                Text("${fleet.name}: ${duration(plan.hours.toLong())} Flug, Ankunft ${timestamp(world.hour + plan.hours)}, ${number(plan.fuel)} Treibstoff", style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
            } else if (blocked != null && blocked != Rejection.ALREADY_THERE) Text("${mine.first().name}: ${rejectionText(blocked)}", style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryAction("Systemakte", { open(Detail(DetailKind.SYSTEM, system.id)) }, Modifier.weight(1f).testTag("preview_file"), Glyphs.Public)
                if (battle != null) PrimaryAction("Zum Gefecht", { open(Detail(DetailKind.BATTLE, battle.id)) }, Modifier.weight(1f), Glyphs.Crosshair)
                else if (course != null) PrimaryAction("Kurs setzen", { open(Detail(DetailKind.COURSE, course.first.id, target = system.id)) }, Modifier.weight(1f).testTag("preview_course"), Glyphs.AltRoute)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GalaxyLegend() = FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    LegendFaction(Allegiance.REPUBLIC, "Republik (rund)")
    LegendFaction(Allegiance.NEUTRAL, "Neutral (Ring)")
    LegendFaction(Allegiance.SEPARATIST, "Separatisten (Raute)")
    Text("Kreis mit Zahl: mehrere Systeme dicht beieinander", style = Os.note, color = Os.quiet)
    LegendMark(Republic.Mint, "eigener Verband")
    LegendMark(Republic.Red, "fremder Verband")
    LegendMark(Republic.Amber, "Werft, ab mittlerem Zoom")
    LegendMark(Republic.Blue, "Stützpunkt, ab mittlerem Zoom")
    LegendLine(Republic.Blue, "Route", false)
    LegendLine(Republic.Red, "gesperrt", true)
    LegendLine(Republic.Mint, "dein Flug", true)
    LegendLine(Republic.Metal, "geplanter Weg", true)
    LegendSign("Front (Balken mit Zähnen)") { val y = size.height / 2; drawLine(Republic.Crimson, Offset(0f, y), Offset(size.width, y), 2.dp.toPx()); for (k in 0..2) { val x = size.width * (0.15f + 0.35f * k); drawLine(Republic.Crimson, Offset(x, y), Offset(x, 0f), 1.4.dp.toPx()) } }
    LegendSign("du (Ring mit Spitze)") { drawCircle(Republic.Mint, size.height * 0.42f, Offset(size.width / 2, size.height * 0.6f), style = Stroke(1.4.dp.toPx())) }
    LegendLine(Republic.Amber, "Krise oder Gefecht", true)
}

/** Shape and word for every side, always on the map. A touch opens the complete legend above it. */
@Composable
private fun MapKey(modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier.widthIn(max = 280.dp).plate(Republic.Base.copy(alpha = 0.9f)).testTag("map_key").animateContentSize()) {
        if (open) Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()).padding(horizontal = Os.m, vertical = Os.s).testTag("map_key_all")) { GalaxyLegend() }
        Row(Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = if (open) "Legende schließen" else "Ganze Legende zeigen") { open = !open }.heightIn(min = 48.dp).padding(horizontal = Os.m).testTag("map_key_toggle"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            // The colours are those of the systems themselves. With very large type three words do not fit side by side; then one word opens them all.
            if (open) Text("Schließen", style = Os.note, color = Os.action) else {
                if (largeType()) Text("Zeichen", style = Os.note, color = Os.text) else {
                KeySign("Republik") { c, r -> drawCircle(allegianceColor(Allegiance.REPUBLIC), r * 0.7f, c) }
                KeySign("Neutral") { c, r -> drawCircle(allegianceColor(Allegiance.NEUTRAL), r * 0.75f, c, style = Stroke(1.6.dp.toPx())) }
                KeySign("KUS") { c, r -> val p = androidx.compose.ui.graphics.Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r, c.y); lineTo(c.x, c.y + r); lineTo(c.x - r, c.y); close() }; drawPath(p, allegianceColor(Allegiance.SEPARATIST)) } }
                Icon(Glyphs.ExpandLess, "Ganze Legende", Modifier.size(16.dp), tint = Os.action)
            }
        }
    }
}
@Composable
private fun KeySign(label: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Offset, Float) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(12.dp)) { draw(center, size.minDimension / 2) }; Text(label, style = Os.note, color = Os.text, maxLines = 1, softWrap = false) }

@Composable
private fun LegendMark(color: Color, label: String) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(7.dp).background(color, CircleShape))
    Text(label, style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
}

@Composable
private fun LegendLine(color: Color, label: String, dashed: Boolean) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(18.dp, 6.dp)) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(), pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())) else null)
    }
    Text(label, style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
}

@Composable
private fun LegendSign(label: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(18.dp, 12.dp), draw); Text(label, style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
}

@Composable
private fun LegendFaction(allegiance: Allegiance, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        FactionEmblem(allegiance, size = 14, showMedallion = false)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Republic.Muted, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun SystemDirectoryRow(
    world: WorldState,
    system: StarSystem,
    isSelected: Boolean,
    open: (EntityId) -> Unit,
) {
    val openQuick = LocalQuickActionOpener.current
    val faction = world.allegiance(system)
    val focus = LocalFocusManager.current
    val style = if (isSelected) Modifier.clip(Republic.SmallCorner).background(Republic.Raised.copy(alpha = 0.6f))
        .padding(horizontal = 8.dp) else Modifier
    val stationedFleets = world.fleets.count { it.systemId == system.id && it.voyage == null }
    val hasYard = world.shipyards.any { it.systemId == system.id }
    val crisis = (world.corridor.systemId == system.id && world.corridor.status == CorridorStatus.DISRUPTED) || system.economy?.shortage == true
    val artId = system.artwork ?: AssetId(system.id.value)

    val subtitleParts = buildList {
        add(system.region)
        add(allegianceLabel(faction))
        if (system.ownerId != system.controllerId) add("Umkämpft")
        if (stationedFleets > 0) add("$stationedFleets Verband")
        if (hasYard) add("Werft")
        if (crisis) add("Engpass/Störung")
    }.joinToString(" · ")

    val leadingThumb: @Composable () -> Unit = if (hasArtwork(artId)) {
        {
            Box(
                Modifier
                    .size(48.dp, 36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .border(
                        width = if (isSelected) 1.25.dp else 0.75.dp,
                        color = if (isSelected) Republic.Blue else allegianceColor(faction).copy(alpha = 0.5f),
                        shape = RoundedCornerShape(9.dp),
                    ),
            ) {
                Artwork(artId, Modifier.fillMaxSize())
            }
        }
    } else {
        { FactionEmblem(faction, size = 36) }
    }

    RepublicRow(
        title = system.name,
        subtitle = subtitleParts,
        modifier = style.testTag("system_result.${system.id.value}"),
        tint = if (crisis) Republic.Amber else allegianceColor(faction),
        leading = leadingThumb,
        onClick = { focus.clearFocus(); open(system.id) },
        onLongClick = { openQuick(QuickTarget.SystemTarget(system.id)) },
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

/** From this zoom on yards and bases are marked, and from [WORLDS_AT] on the worlds show their picture. */
private const val DETAILS_AT = 1.7f
private const val WORLDS_AT = 2.6f

@Composable
private fun produceDisc(): State<androidx.compose.ui.graphics.ImageBitmap?> {
    val disc = remember { mutableStateOf(GalaxyDisc.ready()) }
    LaunchedEffect(Unit) { if (disc.value == null) disc.value = ashore { GalaxyDisc.get() } }
    return disc
}

/** Round for the Republic, a standing square for the Separatists, an open ring for everybody else. The sides differ in shape, not only in color. */
@Composable
private fun WorldMark(side: Allegiance, color: Color) = Canvas(Modifier.size(15.dp)) {
    val c = size.minDimension / 2
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.55f), Color.Transparent), center, c * 1.5f), c * 1.5f)
    when (side) {
        Allegiance.REPUBLIC -> { drawCircle(color, c * 0.5f); drawCircle(Color.White.copy(alpha = 0.85f), c * 0.2f) }
        Allegiance.SEPARATIST -> { val r = c * 0.72f; drawPath(Path().apply { moveTo(center.x, center.y - r); lineTo(center.x + r, center.y); lineTo(center.x, center.y + r); lineTo(center.x - r, center.y); close() }, color); drawCircle(Color.White.copy(alpha = 0.8f), c * 0.18f) }
        else -> drawCircle(color, c * 0.44f, style = Stroke(1.5.dp.toPx()))
    }
}

/** A small arrowhead for warships in orbit. */
@Composable
private fun FleetMark(color: Color, modifier: Modifier) = Canvas(modifier.size(11.dp)) {
    val p = Path().apply { moveTo(size.width, 0f); lineTo(size.width * 0.12f, size.height * 0.42f); lineTo(size.width * 0.46f, size.height * 0.54f); lineTo(size.width * 0.58f, size.height * 0.88f); close() }
    drawPath(p, Republic.Oled, style = Stroke(2.dp.toPx())); drawPath(p, color)
}

private fun sides(world: WorldState) = world.systems.map { it.controllerId }

private data class StarPoint(val system: StarSystem, val at: Offset)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StarChartMap(
    world: WorldState,
    visible: List<StarSystem>,
    selected: EntityId?,
    showRoutes: Boolean,
    showSectors: Boolean,
    showInfluence: Boolean,
    showFront: Boolean,
    place: MapPlace,
    modifier: Modifier,
    openSystem: (EntityId) -> Unit,
    openFleet: (EntityId) -> Unit,
) {
    var zoom by place::zoom
    var panX by place::x
    var panY by place::y
    var clusterMenu by remember { mutableStateOf<EntityId?>(null) }
    var requestFocus by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)
    val starStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val regionStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 1.1.sp)
    val fleetSystems = world.fleets.filter { it.voyage == null }.map { it.systemId }.toSet()
    val ownSystems = world.fleets.filter { it.voyage == null && it.factionId == world.player.factionId }.map { it.systemId }.toSet()
    val yardSystems = world.shipyards.map { it.systemId }.toSet()
    val baseSystems = world.facilities.map { it.systemId }.toSet()
    val conflictSystems = (world.battles.map { it.systemId } + world.groundOperations.map { it.systemId } + world.blockades.keys).toSet()
    val crisisSystems = (world.systems.filter { it.economy?.shortage == true || it.occupied }.map { it.id } + conflictSystems).toMutableSet()
    if (world.corridor.status == CorridorStatus.DISRUPTED) crisisSystems += world.corridor.systemId
    val targetFocus = world.systemsById[selected] ?: world.systemsById[world.player.locationId]
    val moving = world.fleets.filter { it.voyage != null && world.attended(it) }
    val maxZoom = 7f
    val here = world.player.locationId.takeUnless { world.travelling(world.playerId) }
    // The front is where a lane leads from one side of the war straight to the other. It is read from the map, not drawn by hand.
    val front = remember(sides(world)) { world.routes.filter { MilitaryRules.isHostileFaction(world, world.system(it.from).controllerId, world.system(it.to).controllerId) } }
    // The way to the chosen system, before anything is ordered: for the first own fleet that can go, otherwise for the player.
    val planned = remember(world, selected) { if (selected == null) null else world.fleets.filter { world.attended(it) && it.voyage == null && it.systemId != selected }.firstNotNullOfOrNull { f -> (Rules.flight(world, world.playerId, f.id, selected) as? Quote.Available)?.value?.legs } ?: (ascendancy.simulation.TravelRules.quote(world, world.playerId, selected) as? Quote.Available)?.value?.legs }
    val journey = world.journeys.firstOrNull { it.personId == world.playerId }
    val disc by produceDisc()
    val sides = remember(world.systems) { world.systems.map { it.controllerId } }
    var influence by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(sides) { influence = aside(kotlinx.coroutines.Dispatchers.Default) { Influence.image(world) } }

    val hostileFactions = remember(world) {
        world.factions.filter { it.allegiance == Allegiance.SEPARATIST }.map { it.id }.toSet()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (moving.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(moving, key = { it.id.value }) { fleet ->
                    CompactIconPill(
                        icon = Glyphs.AltRoute,
                        contentDescription = fleet.name,
                        label = "${fleet.name} · Transit",
                        active = true,
                        accent = Republic.Mint,
                        onClick = { openFleet(fleet.id) },
                    )
                }
            }
        }

        BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds(),
        ) {
            val width = with(density) { maxWidth.toPx() }
            val height = with(density) { maxHeight.toPx() }
            val boundX = width * (zoom - 1f) / 2f
            val boundY = height * (zoom - 1f) / 2f
            val offset = Offset(panX.coerceIn(-boundX, boundX), panY.coerceIn(-boundY, boundY))
            val center = Offset(width * 0.50f, height * 0.50f)

            fun screen(system: StarSystem): Offset = center + offset + Offset(
                (system.mapX / 1000f - 0.5f) * width * 0.88f * zoom,
                (system.mapY / 1000f - 0.5f) * height * 0.84f * zoom,
            )

            fun focusSystem(system: StarSystem) {
                val targetZoom = maxOf(zoom, 2.45f)
                val dx = (system.mapX / 1000f - 0.5f) * width * 0.88f * targetZoom
                val dy = (system.mapY / 1000f - 0.5f) * height * 0.84f * targetZoom
                val limX = width * (targetZoom - 1f) / 2f
                val limY = height * (targetZoom - 1f) / 2f
                zoom = targetZoom
                panX = (-dx).coerceIn(-limX, limX)
                panY = (-dy).coerceIn(-limY, limY)
            }

            LaunchedEffect(requestFocus) {
                if (requestFocus > 0 && targetFocus != null) focusSystem(targetFocus)
            }

            val transform = rememberTransformableState { zoomChange, panChange, _ ->
                val next = (zoom * zoomChange).coerceIn(1f, maxZoom)
                val limitX = width * (next - 1f) / 2f
                val limitY = height * (next - 1f) / 2f
                panX = (panX + panChange.x).coerceIn(-limitX, limitX)
                panY = (panY + panChange.y).coerceIn(-limitY, limitY)
                zoom = next
            }

            val visibleIds = remember(visible) { visible.map { it.id }.toSet() }
            val joinDistance = with(density) { (30.dp.toPx() / zoom).coerceAtLeast(13.dp.toPx()) }
            val points = visible.map { StarPoint(it, screen(it)) }
                .filter { it.at.x in 0f..width && it.at.y in 0f..height }
                .sortedWith(
                    compareByDescending<StarPoint> { it.system.id == selected }
                        .thenByDescending { it.system.id in crisisSystems }
                        .thenByDescending { it.system.strategicValue }
                        .thenBy { it.system.id.value },
                )
            val clusters = mutableListOf<MutableList<StarPoint>>()
            val buckets = mutableMapOf<Pair<Int, Int>, MutableList<MutableList<StarPoint>>>()
            for (point in points) {
                val x = (point.at.x / joinDistance).toInt()
                val y = (point.at.y / joinDistance).toInt()
                val group = (-1..1).asSequence().flatMap { dx ->
                    (-1..1).asSequence().flatMap { dy -> buckets[x + dx to y + dy].orEmpty().asSequence() }
                }.firstOrNull { (it[0].at - point.at).getDistance() <= joinDistance }
                if (group != null) {
                    group += point
                } else {
                    val new = mutableListOf(point)
                    clusters += new
                    buckets.getOrPut(x to y) { mutableListOf() } += new
                }
            }

            Box(Modifier.fillMaxSize().transformable(state = transform, canPan = { zoom > 1f })) {
                Canvas(Modifier.matchParentSize()) {
                    // The disc moves a little slower than the chart, so that zooming feels like coming closer.
                    val depth = 1f + (zoom - 1f) * 0.45f
                    disc?.let { picture ->
                        val w = size.width * 1.25f * depth; val h = size.height * 1.06f * depth
                        drawImage(picture, dstOffset = IntOffset((center.x + offset.x * 0.45f - w / 2).roundToInt(), (center.y + offset.y * 0.45f - h / 2).roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.Low, alpha = 0.9f)
                    }
                    influence?.takeIf { showInfluence }?.let { held ->
                        val w = width * 0.88f * zoom; val h = height * 0.84f * zoom
                        drawImage(held, dstOffset = IntOffset((center.x + offset.x - w / 2).roundToInt(), (center.y + offset.y - h / 2).roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()), filterQuality = FilterQuality.High)
                    }

                    // Multi-depth starfield with subtle parallax
                    for (i in 0 until 180) {
                        val parallax = if (i % 4 == 0) 0.22f else 0.08f
                        val baseX = ((i * 797 + 41) % 997) / 997f * size.width
                        val baseY = ((i * 353 + 131) % 991) / 991f * size.height
                        val x = (baseX + offset.x * parallax + size.width) % size.width
                        val y = (baseY + offset.y * parallax + size.height) % size.height
                        val tint = when (i % 11) {
                            0 -> Republic.Blue
                            4 -> Republic.Amber
                            else -> Republic.Paper
                        }
                        val alpha = when {
                            i % 13 == 0 -> 0.58f
                            i % 5 == 0 -> 0.26f
                            else -> 0.13f
                        }
                        val radius = if (i % 13 == 0) 1.65f else if (i % 5 == 0) 1.1f else 0.7f
                        drawCircle(tint.copy(alpha = alpha), radius, Offset(x, y))
                    }

                    // Hyperlanes (clean, non-glowing, uncluttered)
                    if (showRoutes) {
                        for (route in world.routes) {
                            if (route.from !in visibleIds || route.to !in visibleIds) continue
                            val fromSys = world.system(route.from)
                            val toSys = world.system(route.to)
                            val a = screen(fromSys)
                            val b = screen(toSys)
                            if (zoom < 1.45f && maxOf(fromSys.strategicValue, toSys.strategicValue) < 82) continue
                            val blocked = fromSys.controllerId in hostileFactions || toSys.controllerId in hostileFactions
                            if (blocked) {
                                drawLine(
                                    color = Republic.Red.copy(alpha = 0.36f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 1.25.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
                                )
                            } else {
                                drawLine(
                                    color = Republic.Blue.copy(alpha = 0.26f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 1.15.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }

                    // The front: a bar with teeth across every lane between the two sides of the war.
                    if (showFront) for (route in front) {
                        val a = screen(world.system(route.from)); val b = screen(world.system(route.to)); val length = (b - a).getDistance(); if (length < 10f) continue
                        val m = (a + b) * 0.5f; val along = (b - a) / length; val across = Offset(-along.y, along.x); val r = (if (zoom < 1.6f) 6.dp else 10.dp).toPx()
                        drawLine(Republic.Oled, m - across * (r + 1.5f), m + across * (r + 1.5f), 4.5.dp.toPx()); drawLine(Republic.Crimson, m - across * r, m + across * r, 2.2.dp.toPx())
                        for (k in -1..1) drawLine(Republic.Crimson, m + across * (r * 0.75f * k), m + across * (r * 0.75f * k) + along * (r * 0.5f), 1.6.dp.toPx())
                    }
                    planned?.zipWithNext { from, to -> drawLine(Republic.Metal, screen(world.system(from)), screen(world.system(to)), 2.4.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx()))) }
                    journey?.legs?.zipWithNext { from, to -> drawLine(Republic.Mint, screen(world.system(from)), screen(world.system(to)), 2.4.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))) }
                    here?.let { id -> val p = screen(world.system(id)); drawCircle(Republic.Mint, 15.dp.toPx(), p, style = Stroke(1.6.dp.toPx())); drawPath(Path().apply { val s = 4.dp.toPx(); val y = p.y - 17.dp.toPx(); moveTo(p.x - s, y - s * 1.4f); lineTo(p.x + s, y - s * 1.4f); lineTo(p.x, y); close() }, Republic.Mint) }

                    // Active fleet transit vectors
                    for (fleet in world.fleets) {
                        val flight = fleet.voyage ?: continue
                        // Enemy courses are only known when they lead into space that the own side holds.
                        if (MilitaryRules.isHostileFaction(world, world.player.factionId, fleet.factionId) && world.system(flight.legs.last()).controllerId != world.player.factionId) continue
                        if (ascendancy.simulation.RouteDesk.back(flight.legs)) {
                            // Turned back: from the point where the course was changed straight home.
                            val home = screen(world.system(flight.legs[0])); val ahead = screen(world.system(flight.legs[1])); val hours = world.routesBySystem[flight.legs[0]].orEmpty().find { it.from == flight.legs[1] || it.to == flight.legs[1] }?.hours ?: 1
                            val from = home + (ahead - home) * ((flight.arrivalHour - flight.departureHour).toFloat() / hours).coerceIn(0f, 1f); val at = from + (home - from) * ((world.hour - flight.departureHour).toFloat() / (flight.arrivalHour - flight.departureHour)).coerceIn(0f, 1f)
                            drawLine(Republic.Mint, at, home, 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))); drawCircle(Republic.Mint.copy(alpha = 0.24f), 11.dp.toPx(), at); drawCircle(Republic.Mint, 4.dp.toPx(), at)
                            continue
                        }
                        val pairs = flight.legs.zipWithNext()
                        // Detours around held orbits are spread over the whole way.
                        val direct = pairs.sumOf { (from, to) -> world.routesBySystem[from].orEmpty().find { it.from == to || it.to == to }?.hours ?: 0 }.toLong()
                        var elapsed = (world.hour - flight.departureHour) * direct / (flight.arrivalHour - flight.departureHour).coerceAtLeast(1)
                        for ((from, to) in pairs) {
                            val leg = world.routesBySystem[from].orEmpty().find { it.from == to || it.to == to } ?: continue
                            val a = screen(world.system(from))
                            val b = screen(world.system(to))
                            if (showRoutes) {
                                drawLine(
                                    color = Republic.Mint.copy(alpha = 0.85f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())),
                                )
                            }
                            if (elapsed in 0 until leg.hours.toLong()) {
                                val t = (elapsed.toFloat() / leg.hours.toFloat()).coerceIn(0f, 1f)
                                val pos = a + (b - a) * t
                                val angle = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble()).toFloat()
                                drawCircle(Republic.Mint.copy(alpha = 0.24f), 11.dp.toPx(), pos)
                                val tipLen = 7.dp.toPx()
                                val wingLen = 5.5.dp.toPx()
                                val tip = Offset(pos.x + cos(angle) * tipLen, pos.y + sin(angle) * tipLen)
                                val left = Offset(pos.x + cos(angle + 2.45f) * wingLen, pos.y + sin(angle + 2.45f) * wingLen)
                                val right = Offset(pos.x + cos(angle - 2.45f) * wingLen, pos.y + sin(angle - 2.45f) * wingLen)
                                val path = Path().apply {
                                    moveTo(tip.x, tip.y); lineTo(left.x, left.y); lineTo(pos.x, pos.y); lineTo(right.x, right.y); close()
                                }
                                drawPath(path, Republic.Mint)
                            }
                            elapsed -= leg.hours
                        }
                    }

                    val leaderPoints = clusters.map { it[0] }
                    val occupied = leaderPoints.map {
                        val radius = 8.dp.toPx()
                        Rect(it.at.x - radius, it.at.y - radius, it.at.x + radius, it.at.y + radius)
                    }.toMutableList()
                    // Keep bottom-right zoom cluster clear of labels
                    occupied += Rect(size.width - 62.dp.toPx(), size.height - 160.dp.toPx(), size.width, size.height)

                    val inset = 4.dp.toPx()
                    fun label(value: String, at: Offset, region: Boolean, tint: Color) {
                        if (size.width < 18.dp.toPx() || size.height < 18.dp.toPx()) return
                        val layout = textMeasurer.measure(
                            value,
                            if (region) regionStyle else starStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false,
                            constraints = Constraints(maxWidth = 134.dp.toPx().toInt()),
                        )
                        val w = layout.size.width + inset * 2
                        val h = layout.size.height + inset
                        val offsetPx = if (region) 3.dp.toPx() else 13.dp.toPx()
                        val candidates = listOf(
                            Offset(at.x - w / 2, at.y + offsetPx),
                            Offset(at.x - w / 2, at.y - h - offsetPx),
                            Offset(at.x + offsetPx, at.y - h / 2),
                            Offset(at.x - w - offsetPx, at.y - h / 2),
                        )
                        val best = candidates.firstOrNull { (x, y) ->
                            x >= 6f && y >= 28.dp.toPx() && x + w <= size.width - 6f && y + h <= size.height - 6f &&
                                occupied.none { it.overlaps(Rect(x, y, x + w, y + h)) }
                        } ?: return
                        occupied += Rect(best.x, best.y, best.x + w, best.y + h)
                        if (!region) {
                            drawRoundRect(Republic.Oled.copy(alpha = 0.82f), best, Size(w, h), CornerRadius(inset))
                        }
                        drawText(layout, color = tint, topLeft = best + Offset(inset, inset / 2))
                    }

                    for (point in leaderPoints) {
                        if (point.system.id in crisisSystems) {
                            drawCircle(
                                Republic.Amber.copy(alpha = 0.82f),
                                13.dp.toPx(),
                                point.at,
                                style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))),
                            )
                        }
                    }

                    if (showSectors && zoom <= 2.4f) {
                        points.groupBy { it.system.region }.forEach { (region, group) ->
                            if (group.size >= 2) {
                                val x = group.map { it.at.x }.average().toFloat()
                                val y = group.map { it.at.y }.average().toFloat()
                                label(region.uppercase(), Offset(x, y), true, Republic.Subtle.copy(alpha = 0.82f))
                            }
                        }
                    }

                    for (group in clusters) {
                        val (system, at) = group[0]
                        if (zoom < 1.5f && system.strategicValue < 80 && system.id != selected &&
                            system.id !in fleetSystems && system.id !in crisisSystems
                        ) continue
                        val tint = if (system.id in crisisSystems) Republic.Amber else Republic.Paper
                        label(if (group.size > 1) "${system.name} +" else system.name, at, false, tint)
                    }

                    if (showRoutes && zoom >= 2.65f) {
                        for (route in world.routes) {
                            if (route.from !in visibleIds || route.to !in visibleIds) continue
                            val a = screen(world.system(route.from))
                            val b = screen(world.system(route.to))
                            if ((a - b).getDistance() >= 58.dp.toPx()) {
                                label("${route.hours} h", (a + b) * 0.5f, true, Republic.Subtle)
                            }
                        }
                    }
                }

                // Interactive Star & Cluster Nodes
                for (group in clusters) {
                    val (system, at) = group[0]
                    val cluster = group.size > 1
                    val isSelected = group.any { it.system.id == selected }
                    val factionColor = if (cluster) Republic.Paper else allegianceColor(world.allegiance(system))
                    val hasFleet = group.any { it.system.id in fleetSystems }
                    val hasYard = group.any { it.system.id in yardSystems }
                    val hasBase = group.any { it.system.id in baseSystems }
                    val hitSize = (joinDistance / density.density).coerceIn(22f, 38f).dp
                    val half = with(density) { hitSize.toPx() / 2f }
                    Box(
                        Modifier
                            .offset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
                            .size(hitSize)
                            .clickable(role = Role.Button) {
                                // Close together: come closer first. Only where that does not help, the names are listed.
                                if (cluster && zoom < maxZoom - 0.2f && group.any { (it.at - at).getDistance() > 2.dp.value }) { val next = (zoom * 1.9f).coerceAtMost(maxZoom)
                                    val mx = group.map { it.system.mapX }.average().toFloat(); val my = group.map { it.system.mapY }.average().toFloat(); val lx = width * (next - 1f) / 2f; val ly = height * (next - 1f) / 2f
                                    panX = (-(mx / 1000f - 0.5f) * width * 0.88f * next).coerceIn(-lx, lx); panY = (-(my / 1000f - 0.5f) * height * 0.84f * next).coerceIn(-ly, ly); zoom = next
                                } else if (cluster) clusterMenu = system.id else openSystem(system.id)
                            }
                            .semantics {
                                contentDescription = if (cluster) "${system.name}, ${group.size} Systeme, näher heran" else "System ${system.name}, ${allegianceLabel(world.allegiance(system))}" + if (system.id == here) ", dein Aufenthaltsort" else ""
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) Box(Modifier.size(34.dp).border(1.5.dp, Republic.Metal, CircleShape))
                        if (cluster) Box(Modifier.size(24.dp).background(Republic.Raised, CircleShape).border(1.dp, Republic.Muted, CircleShape), contentAlignment = Alignment.Center) {
                            Text(group.size.toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp), color = Republic.Paper)
                        } else if (zoom >= WORLDS_AT) Box(Modifier.size(27.dp).border(1.5.dp, factionColor, CircleShape).padding(2.dp), contentAlignment = Alignment.Center) {
                            WorldDisc(system, 24.dp) { WorldMark(world.allegiance(system), factionColor) }
                        } else WorldMark(world.allegiance(system), factionColor)
                        // The plain view shows who is there. Yards and bases appear when there is room for them.
                        if (hasFleet) FleetMark(if (group.any { it.system.id in ownSystems }) Republic.Mint else Republic.Red, Modifier.align(Alignment.TopEnd))
                        if (zoom >= DETAILS_AT) {
                            if (hasYard) Box(Modifier.align(Alignment.BottomEnd).size(7.dp).background(Republic.Amber, RoundedCornerShape(1.dp)))
                            if (hasBase) Box(Modifier.align(Alignment.BottomStart).size(6.dp).background(Republic.Blue, RoundedCornerShape(1.dp)))
                        }
                        DropdownMenu(
                            expanded = clusterMenu == system.id,
                            onDismissRequest = { clusterMenu = null },
                            containerColor = Republic.Raised,
                        ) {
                            group.forEach { point ->
                                DropdownMenuItem(
                                    text = { Text("${point.system.name} · ${allegianceLabel(world.allegiance(point.system))}", color = Republic.Paper) },
                                    onClick = {
                                        clusterMenu = null
                                        openSystem(point.system.id)
                                    },
                                )
                            }
                        }
                    }
                }

                // Floating sleek zoom + center cluster at bottom-right (zero vertical chrome eaten above the map!)
                Surface(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
                    shape = Republic.SmallCorner,
                    color = Republic.Glass,
                    border = BorderStroke(0.75.dp, Republic.Line.copy(alpha = 0.78f)),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { zoom = (zoom + 0.6f).coerceAtMost(maxZoom) },
                            enabled = zoom < maxZoom,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Glyphs.Add, "Karte vergrößern", Modifier.size(18.dp), tint = if (zoom < maxZoom) Republic.Paper else Republic.Subtle)
                        }
                        Box(Modifier.width(24.dp).height(0.75.dp).background(Republic.Hairline))
                        IconButton(
                            onClick = {
                                zoom = (zoom - 0.6f).coerceAtLeast(1f)
                                if (zoom == 1f) { panX = 0f; panY = 0f }
                            },
                            enabled = zoom > 1f,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Glyphs.Remove, "Karte verkleinern", Modifier.size(18.dp), tint = if (zoom > 1f) Republic.Paper else Republic.Subtle)
                        }
                        if (targetFocus != null) {
                            Box(Modifier.width(24.dp).height(0.75.dp).background(Republic.Hairline))
                            IconButton(
                                onClick = { requestFocus++ },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Glyphs.Crosshair, "Auf ${targetFocus.name} zentrieren", Modifier.size(18.dp), tint = Republic.Blue)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapToggleChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = Republic.Pill,
        color = if (selected) Republic.BlueDim.copy(alpha = 0.92f) else Republic.Glass,
        border = BorderStroke(0.75.dp, if (selected) Republic.Blue.copy(alpha = 0.65f) else Republic.Line.copy(alpha = 0.7f)),
        modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected },
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(6.dp).background(if (selected) Republic.Blue else Republic.Subtle, CircleShape))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) Republic.Paper else Republic.Muted)
        }
    }
}

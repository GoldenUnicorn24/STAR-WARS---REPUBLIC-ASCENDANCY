package ascendancy.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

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
    val visible = remember(world.systems, world.factions, filter) {
        world.systems.filter { filter == "Alle" || allegianceLabel(world.allegiance(it)) == filter }
    }
    val sorted = remember(visible, query) {
        visible.filter { it.name.contains(query.trim(), true) || it.region.contains(query.trim(), true) }.sortedBy { it.name }
    }

    val directory: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                SectionTitle("Systemverzeichnis")
                OutlinedTextField(
                    query, { query = it.take(55) }, Modifier.fillMaxWidth().testTag("system_query"), label = { Text("System suchen") }, singleLine = true,
                )
            }
            if (sorted.isEmpty()) item { Caption("Keine passenden Sternensysteme.") }
            items(sorted, key = { it.id.value }) {
                SystemDirectoryRow(world, it, it.id == selected) { id -> open(Detail(DetailKind.SYSTEM, id)) }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = if (fullScreen) 10.dp else Republic.Inset, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (fullScreen) {
                SecondaryAction("Vollbild verlassen", toggleFullMap)
                SecondaryAction(if (showDirectory && selected == null) "Karte" else "Systeme suchen", {
                    if (selected != null) {
                        closeSelection()
                        showDirectory = true
                    } else showDirectory = !showDirectory
                })
                ClockPill(model.speed, openClock)
            } else {
                ViewHeading("Galaxis", "${world.systems.size} Systeme · Hyperraumkorridore")
                SecondaryAction("Vollbildkarte", toggleFullMap)
            }
        }
        FilterLine(listOf("Alle", "Republik", "Separatisten", "Neutral"), filter, model::filterGalaxy)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val sideBySide = wide && maxWidth >= 610.dp && selected == null && (!fullScreen || showDirectory)
            if (sideBySide) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StarChartMap(world, visible, selected, Modifier.weight(1.7f).fillMaxHeight(),
                        { open(Detail(DetailKind.SYSTEM, it)) }, { open(Detail(DetailKind.FLEET, it)) })
                    directory(Modifier.weight(1f).fillMaxHeight())
                }
            } else if (fullScreen && showDirectory && selected == null) {
                directory(Modifier.fillMaxSize())
            } else if (fullScreen || wide) {
                StarChartMap(world, visible, selected, Modifier.fillMaxSize(),
                    { open(Detail(DetailKind.SYSTEM, it)) }, { open(Detail(DetailKind.FLEET, it)) })
            } else {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        StarChartMap(world, visible, selected, Modifier.fillMaxWidth().height(410.dp),
                            { open(Detail(DetailKind.SYSTEM, it)) }, { open(Detail(DetailKind.FLEET, it)) })
                    }
                    item {
                        SectionTitle("Systemverzeichnis")
                        GalaxyLegend()
                        OutlinedTextField(
                            query, { query = it.take(55) }, Modifier.fillMaxWidth().testTag("system_query"), label = { Text("System suchen") }, singleLine = true,
                        )
                    }
                    if (sorted.isEmpty()) item { Caption("Keine passenden Sternensysteme.") }
                    items(sorted, key = { it.id.value }) {
                        SystemDirectoryRow(world, it, it.id == selected) { id -> open(Detail(DetailKind.SYSTEM, id)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalaxyLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendDot("Republik", Republic.Blue)
        LegendDot("Neutral", Republic.Neutral)
        LegendDot("CIS", Republic.Red)
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Republic.Muted)
    }
}

@Composable
private fun SystemDirectoryRow(
    world: WorldState,
    system: StarSystem,
    isSelected: Boolean,
    open: (EntityId) -> Unit,
) {
    val faction = world.allegiance(system)
    val focus = LocalFocusManager.current
    val style = if (isSelected) Modifier.clip(Republic.SmallCorner).background(Republic.Raised.copy(alpha = 0.6f))
        .padding(horizontal = 8.dp) else Modifier
    val stationedFleets = world.fleets.count { it.systemId == system.id && it.voyage == null }
    val hasYard = world.shipyards.any { it.systemId == system.id }
    val crisis = world.corridor.systemId == system.id && world.corridor.status == CorridorStatus.DISRUPTED
    val artId = system.artwork ?: AssetId(system.id.value)

    val subtitleParts = buildList {
        add(system.region)
        add(allegianceLabel(faction))
        if (stationedFleets > 0) add("$stationedFleets Verband")
        if (hasYard) add("Werft")
        if (crisis) add("Störung")
    }.joinToString(" · ")

    val leadingThumb: (@Composable () -> Unit)? = if (hasArtwork(artId)) {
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
    } else null

    RepublicRow(
        title = system.name,
        subtitle = subtitleParts,
        modifier = style.testTag("system_result.${system.id.value}"),
        icon = Glyphs.Adjust,
        tint = if (crisis) Republic.Amber else allegianceColor(faction),
        leading = leadingThumb,
        onClick = { focus.clearFocus(); open(system.id) },
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

private data class StarPoint(val system: StarSystem, val at: Offset)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun StarChartMap(
    world: WorldState,
    visible: List<StarSystem>,
    selected: EntityId?,
    modifier: Modifier,
    openSystem: (EntityId) -> Unit,
    openFleet: (EntityId) -> Unit,
) {
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var panX by rememberSaveable { mutableFloatStateOf(0f) }
    var panY by rememberSaveable { mutableFloatStateOf(0f) }
    var showRoutes by rememberSaveable { mutableStateOf(true) }
    var showSectors by rememberSaveable { mutableStateOf(true) }
    var clusterMenu by remember { mutableStateOf<EntityId?>(null) }
    var requestFocus by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer(cacheSize = 128)
    val starStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
    val regionStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium)
    val fleetSystems = world.fleets.filter { it.voyage == null }.map { it.systemId }.toSet()
    val yardSystems = world.shipyards.map { it.systemId }.toSet()
    val baseSystems = world.facilities.map { it.systemId }.toSet()
    val crisisSystems = world.systems.filter { it.economy?.shortage == true }.map { it.id }.toMutableSet()
    if (world.corridor.status == CorridorStatus.DISRUPTED) crisisSystems += world.corridor.systemId
    val targetFocus = world.systemsById[selected] ?: world.systemsById[world.player.locationId]
    val moving = world.fleets.filter { it.voyage != null }
    val maxZoom = 7f

    val hostileFactions = remember(world) {
        world.factions.filter { it.allegiance == Allegiance.SEPARATIST }.map { it.id }.toSet()
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MapToggleChip("Routen", showRoutes) { showRoutes = !showRoutes }
            MapToggleChip("Regionen", showSectors) { showSectors = !showSectors }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (targetFocus != null) IconButton({ requestFocus++ }, modifier = Modifier.size(48.dp)) {
                    Icon(Glyphs.Crosshair, "Auf ${targetFocus.name} zentrieren", Modifier.size(18.dp), tint = Republic.Blue)
                }
                IconButton(
                    onClick = {
                        zoom = (zoom - 0.6f).coerceAtLeast(1f)
                        if (zoom == 1f) { panX = 0f; panY = 0f }
                    },
                    enabled = zoom > 1f, modifier = Modifier.size(48.dp),
                ) { Icon(Glyphs.Remove, "Karte verkleinern", Modifier.size(18.dp)) }
                IconButton(
                    onClick = { zoom = (zoom + 0.6f).coerceAtMost(maxZoom) },
                    enabled = zoom < maxZoom, modifier = Modifier.size(48.dp),
                ) { Icon(Glyphs.Add, "Karte vergrößern", Modifier.size(18.dp)) }
            }
        }
        if (moving.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(moving, key = { it.id.value }) { fleet ->
                TextButton(onClick = { openFleet(fleet.id) }) {
                    Text("${fleet.name} · Transit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth()
                .clip(Republic.Corner)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFF0E1624), Color(0xFF090E17), Republic.Oled),
                    ),
                )
                .border(0.75.dp, Republic.Line.copy(alpha = 0.8f), Republic.Corner),
        ) {
            val width = with(density) { maxWidth.toPx() }
            val height = with(density) { maxHeight.toPx() }
            val boundX = width * (zoom - 1f) / 2f
            val boundY = height * (zoom - 1f) / 2f
            val offset = Offset(panX.coerceIn(-boundX, boundX), panY.coerceIn(-boundY, boundY))
            val center = Offset(width * 0.50f, height * 0.52f)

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
            val joinDistance = with(density) { (32.dp.toPx() / zoom).coerceAtLeast(13.dp.toPx()) }
            val points = visible.map { StarPoint(it, screen(it)) }
                .filter { it.at.x in 0f..width && it.at.y in 0f..height }
                .sortedWith(compareByDescending<StarPoint> { it.system.id == selected }
                    .thenByDescending { it.system.id in crisisSystems }
                    .thenByDescending { it.system.strategicValue }.thenBy { it.system.id.value })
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
                    // Multi-depth starfield with subtle parallax
                    for (i in 0 until 150) {
                        val parallax = if (i % 4 == 0) 0.25f else 0.10f
                        val baseX = ((i * 797 + 41) % 997) / 997f * size.width
                        val baseY = ((i * 353 + 131) % 991) / 991f * size.height
                        val x = (baseX + offset.x * parallax + size.width) % size.width
                        val y = (baseY + offset.y * parallax + size.height) % size.height
                        val tint = when (i % 9) {
                            0 -> Republic.Blue
                            3 -> Republic.Amber
                            else -> Republic.Paper
                        }
                        val alpha = when {
                            i % 11 == 0 -> 0.55f
                            i % 5 == 0 -> 0.28f
                            else -> 0.14f
                        }
                        val radius = if (i % 11 == 0) 1.7f else if (i % 5 == 0) 1.15f else 0.75f
                        drawCircle(tint.copy(alpha = alpha), radius, Offset(x, y))
                    }

                    // Hyperlanes and access restrictions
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
                                    color = Republic.Red.copy(alpha = 0.38f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 1.4.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())),
                                )
                            } else {
                                // Subtle outer hyperspace glow + crisp core
                                drawLine(
                                    color = Republic.Blue.copy(alpha = 0.12f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = Republic.Line.copy(alpha = 0.85f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 1.25.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }

                    // Active voyages and their positions along the current legs
                    for (fleet in world.fleets) {
                        val flight = fleet.voyage ?: continue
                        val pairs = flight.legs.zipWithNext()
                        var elapsed = world.hour - flight.departureHour
                        for ((from, to) in pairs) {
                            val leg = world.routesBySystem[from].orEmpty().find { it.from == to || it.to == to } ?: continue
                            val a = screen(world.system(from))
                            val b = screen(world.system(to))
                            if (showRoutes) {
                                drawLine(
                                    color = Republic.Blue.copy(alpha = 0.28f),
                                    start = a,
                                    end = b,
                                    strokeWidth = 6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                drawLine(
                                    color = Republic.Mint.copy(alpha = 0.88f),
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
                                drawCircle(Republic.Mint.copy(alpha = 0.22f), 12.dp.toPx(), pos)
                                // Directional tactical chevron pointing along travel vector
                                val tipLen = 7.dp.toPx()
                                val wingLen = 5.5.dp.toPx()
                                val tip = Offset(pos.x + cos(angle) * tipLen, pos.y + sin(angle) * tipLen)
                                val left = Offset(
                                    pos.x + cos(angle + 2.45f) * wingLen,
                                    pos.y + sin(angle + 2.45f) * wingLen,
                                )
                                val right = Offset(
                                    pos.x + cos(angle - 2.45f) * wingLen,
                                    pos.y + sin(angle - 2.45f) * wingLen,
                                )
                                val path = Path().apply {
                                    moveTo(tip.x, tip.y)
                                    lineTo(left.x, left.y)
                                    lineTo(pos.x, pos.y)
                                    lineTo(right.x, right.y)
                                    close()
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
                    val inset = 4.dp.toPx()
                    fun label(value: String, at: Offset, region: Boolean, tint: Color) {
                        if (size.width < 18.dp.toPx() || size.height < 18.dp.toPx()) return
                        val layout = textMeasurer.measure(
                            value, if (region) regionStyle else starStyle,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false,
                            constraints = Constraints(maxWidth = 138.dp.toPx().toInt()),
                        )
                        val w = layout.size.width + inset * 2
                        val h = layout.size.height + inset
                        val offset = if (region) 3.dp.toPx() else 13.dp.toPx()
                        val candidates = listOf(
                            Offset(at.x - w / 2, at.y + offset), Offset(at.x - w / 2, at.y - h - offset),
                            Offset(at.x + offset, at.y - h / 2), Offset(at.x - w - offset, at.y - h / 2),
                        )
                        val best = candidates.firstOrNull { (x, y) ->
                            x >= 0f && y >= 0f && x + w <= size.width && y + h <= size.height &&
                                occupied.none { it.overlaps(Rect(x, y, x + w, y + h)) }
                        } ?: return
                        occupied += Rect(best.x, best.y, best.x + w, best.y + h)
                        drawRoundRect(Republic.Oled.copy(alpha = 0.84f), best, Size(w, h), CornerRadius(inset))
                        drawText(layout, color = tint, topLeft = best + Offset(inset, inset / 2))
                    }

                    for (point in leaderPoints) {
                        if (point.system.id in crisisSystems) drawCircle(
                            Republic.Amber.copy(alpha = 0.75f), 13.dp.toPx(), point.at,
                            style = Stroke(width = 1.4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))),
                        )
                    }
                    if (showSectors && zoom <= 2.4f) {
                        points.groupBy { it.system.region }.forEach { (region, group) ->
                            if (group.size >= 2) {
                                val x = group.map { it.at.x }.average().toFloat()
                                val y = group.map { it.at.y }.average().toFloat()
                                label(region, Offset(x, y), true, Republic.Muted)
                            }
                        }
                    }
                    for (group in clusters) {
                        val (system, at) = group[0]
                        if (zoom < 1.5f && system.strategicValue < 80 && system.id != selected &&
                            system.id !in fleetSystems && system.id !in crisisSystems) continue
                        val tint = if (system.id in crisisSystems) Republic.Amber else Republic.Paper
                        label(if (group.size > 1) "${system.name} +" else system.name, at, false, tint)
                    }
                    if (showRoutes && zoom >= 2.65f) for (route in world.routes) {
                        if (route.from !in visibleIds || route.to !in visibleIds) continue
                        val a = screen(world.system(route.from))
                        val b = screen(world.system(route.to))
                        if ((a - b).getDistance() >= 58.dp.toPx()) {
                            label("${route.hours} h", (a + b) * 0.5f, true, Republic.Subtle)
                        }
                    }
                }

                for (group in clusters) {
                    val (system, at) = group[0]
                    val cluster = group.size > 1
                    val isSelected = group.any { it.system.id == selected }
                    val factionColor = if (cluster) Republic.Paper else allegianceColor(world.allegiance(system))
                    val hasFleet = group.any { it.system.id in fleetSystems }
                    val hasYard = group.any { it.system.id in yardSystems }
                    val hasBase = group.any { it.system.id in baseSystems }
                    val hitSize = (joinDistance / density.density).coerceIn(20f, 38f).dp
                    val half = with(density) { hitSize.toPx() / 2f }
                    Box(
                        Modifier.offset { IntOffset((at.x - half).roundToInt(), (at.y - half).roundToInt()) }
                            .size(hitSize)
                            .clickable(role = Role.Button) {
                                if (cluster) clusterMenu = system.id else openSystem(system.id)
                            }.semantics {
                                contentDescription = if (cluster) "${system.name}, ${group.size} Systeme anzeigen" else "System ${system.name}"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) Box(Modifier.size(24.dp).border(1.3.dp, Republic.Paper, CircleShape))
                        Box(
                            Modifier.size(if (cluster) 18.dp else 12.dp)
                                .background(factionColor.copy(alpha = 0.22f), CircleShape)
                                .border(1.dp, factionColor.copy(alpha = 0.8f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (cluster) Text(group.size.toString(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Republic.Paper)
                            else Box(Modifier.size(5.dp).background(factionColor, CircleShape))
                        }
                        if (hasFleet) Box(Modifier.align(Alignment.TopEnd).size(6.dp).background(Republic.Mint, CircleShape))
                        if (hasYard) Box(Modifier.align(Alignment.BottomEnd).size(6.dp).background(Republic.Amber, CircleShape))
                        if (hasBase) Box(Modifier.align(Alignment.BottomStart).size(5.dp).background(Republic.Blue, Republic.SmallCorner))
                        DropdownMenu(
                            expanded = clusterMenu == system.id, onDismissRequest = { clusterMenu = null }, containerColor = Republic.Raised,
                        ) {
                            group.forEach { point ->
                                DropdownMenuItem(text = { Text(point.system.name, color = Republic.Paper) }, onClick = {
                                    clusterMenu = null
                                    openSystem(point.system.id)
                                })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapToggleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = Republic.Pill,
        color = if (selected) Republic.BlueDim.copy(alpha = 0.92f) else Republic.Glass,
        border = BorderStroke(0.75.dp, if (selected) Republic.Blue.copy(alpha = 0.65f) else Republic.Line.copy(alpha = 0.7f)),
        modifier = Modifier.heightIn(min = 38.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.size(6.dp).background(if (selected) Republic.Blue else Republic.Subtle, CircleShape))
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) Republic.Paper else Republic.Muted)
        }
    }
}

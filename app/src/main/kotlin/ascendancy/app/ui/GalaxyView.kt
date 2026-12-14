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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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

@Composable
internal fun Galaxy(
    world: WorldState,
    model: CampaignViewModel,
    wide: Boolean,
    selected: EntityId?,
    open: (Detail) -> Unit,
) {
    val filter = model.galaxyFilter
    val visible = remember(world, filter) {
        world.systems.filter { filter == "Alle" || allegianceLabel(world.allegiance(it)) == filter }
    }
    val sortedSystems = remember(visible) { visible.sortedBy { it.name } }
    fun openSystem(id: EntityId) = open(Detail(DetailKind.SYSTEM, id))

    val filterStrip: @Composable () -> Unit = {
        FilterLine(listOf("Alle", "Republik", "Separatisten", "Neutral"), filter, model::filterGalaxy)
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (wide && maxWidth >= 520.dp) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = Republic.Inset, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1.75f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        ViewHeading("Galaxis", "${world.systems.size} Systeme · Hyperraumkorridore")
                        GalaxyLegend()
                    }
                    StarChartMap(
                        world = world,
                        visible = visible,
                        selected = selected,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        openSystem = ::openSystem,
                        openFleet = { open(Detail(DetailKind.FLEET, it)) },
                    )
                }
                Surface(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    shape = Republic.Corner,
                    color = Republic.Base,
                    border = BorderStroke(0.75.dp, Republic.Hairline),
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item {
                            Eyebrow("STERNENKATALOG", Republic.Muted)
                            Spacer(Modifier.height(2.dp))
                            SectionTitle("Systemverzeichnis")
                            Spacer(Modifier.height(8.dp))
                            filterStrip()
                            Spacer(Modifier.height(6.dp))
                        }
                        items(sortedSystems, key = { it.id.value }) { sys ->
                            SystemDirectoryRow(world, sys, sys.id == selected, ::openSystem)
                        }
                    }
                }
            }
        } else {
            CampaignList {
                item { ViewHeading("Galaxis", "${world.systems.size} Systeme · Hyperraumkorridore") }
                item { filterStrip() }
                item {
                    StarChartMap(
                        world = world,
                        visible = visible,
                        selected = selected,
                        modifier = Modifier.fillMaxWidth().height(if (wide) 320.dp else 390.dp),
                        openSystem = ::openSystem,
                        openFleet = { open(Detail(DetailKind.FLEET, it)) },
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SectionTitle("Systemverzeichnis")
                        GalaxyLegend()
                    }
                }
                items(sortedSystems, key = { it.id.value }) { sys ->
                    SystemDirectoryRow(world, sys, sys.id == selected, ::openSystem)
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
        modifier = if (isSelected) Modifier.clip(Republic.SmallCorner).background(Republic.Raised.copy(alpha = 0.6f)).padding(horizontal = 8.dp) else Modifier,
        icon = Glyphs.Adjust,
        tint = if (crisis) Republic.Amber else allegianceColor(faction),
        leading = leadingThumb,
        onClick = { open(system.id) },
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

private data class StarPoint(val system: StarSystem, val at: Offset)

@OptIn(ExperimentalFoundationApi::class)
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
    val density = LocalDensity.current

    val hostileFactions = remember(world) {
        world.factions.filter { it.allegiance == Allegiance.SEPARATIST }.map { it.id }.toSet()
    }

    BoxWithConstraints(
        modifier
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
            val targetZoom = maxOf(zoom, 1.85f)
            val dx = (system.mapX / 1000f - 0.5f) * width * 0.88f * targetZoom
            val dy = (system.mapY / 1000f - 0.5f) * height * 0.84f * targetZoom
            val limX = width * (targetZoom - 1f) / 2f
            val limY = height * (targetZoom - 1f) / 2f
            zoom = targetZoom
            panX = (-dx).coerceIn(-limX, limX)
            panY = (-dy).coerceIn(-limY, limY)
        }

        val transform = rememberTransformableState { zoomChange, panChange, _ ->
            val next = (zoom * zoomChange).coerceIn(1f, 3.5f)
            val limitX = width * (next - 1f) / 2f
            val limitY = height * (next - 1f) / 2f
            panX = (panX + panChange.x).coerceIn(-limitX, limitX)
            panY = (panY + panChange.y).coerceIn(-limitY, limitY)
            zoom = next
        }

        val visibleIds = remember(visible) { visible.map { it.id }.toSet() }
        val points = visible.map { StarPoint(it, screen(it)) }
        val clusters = mutableListOf<MutableList<StarPoint>>()
        val joinDistance = with(density) { (36.dp.toPx() / zoom.coerceAtLeast(1f)).coerceAtLeast(22.dp.toPx()) }
        for (point in points) {
            val group = clusters.firstOrNull { (it.first().at - point.at).getDistance() < joinDistance }
            if (group == null) clusters.add(mutableListOf(point)) else group.add(point)
        }

        Box(Modifier.fillMaxSize().transformable(state = transform, canPan = { zoom > 1f })) {
            Canvas(Modifier.matchParentSize()) {
                // 1) Multi-depth natural starfield with subtle parallax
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

                // 2) Subtle territorial influence halos around visible systems
                for (point in points) {
                    val tint = allegianceColor(world.allegiance(point.system))
                    val radius = (54.dp.toPx() * zoom).coerceAtMost(140.dp.toPx())
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(tint.copy(alpha = 0.14f), tint.copy(alpha = 0.04f), Color.Transparent),
                            center = point.at,
                            radius = radius,
                        ),
                        radius = radius,
                        center = point.at,
                    )
                }

                // 3) Strategic concentric galactic sector arcs + cardinal crosshairs
                if (showSectors) {
                    val mapCenter = center + offset
                    for (ring in listOf(0.20f, 0.37f, 0.54f)) {
                        drawCircle(
                            color = Republic.Line.copy(alpha = 0.35f),
                            radius = width * ring * zoom,
                            center = mapCenter,
                            style = Stroke(
                                width = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f)),
                            ),
                        )
                    }
                    drawLine(
                        color = Republic.Hairline.copy(alpha = 0.32f),
                        start = Offset(0f, mapCenter.y),
                        end = Offset(size.width, mapCenter.y),
                        strokeWidth = 0.8f,
                    )
                    drawLine(
                        color = Republic.Hairline.copy(alpha = 0.32f),
                        start = Offset(mapCenter.x, 0f),
                        end = Offset(mapCenter.x, size.height),
                        strokeWidth = 0.8f,
                    )
                }

                // 4) Hyperspace corridors (standard glowing blue-slate vs blocked Separatist hazard lanes)
                if (showRoutes) {
                    for (route in world.routes) {
                        if (route.from !in visibleIds || route.to !in visibleIds) continue
                        val fromSys = world.system(route.from)
                        val toSys = world.system(route.to)
                        val a = screen(fromSys)
                        val b = screen(toSys)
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

                // 5) Active fleet voyages — directional route highlight + tactical heading chevron
                for (fleet in world.fleets) {
                    val flight = fleet.voyage ?: continue
                    val pairs = flight.legs.zipWithNext()
                    var elapsed = world.hour - flight.departureHour
                    for ((from, to) in pairs) {
                        val leg = world.routes.first { (it.from == from && it.to == to) || (it.from == to && it.to == from) }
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

                // 6) Corridor crisis alert ring around Vulpter when disrupted
                if (world.corridor.status == CorridorStatus.DISRUPTED && world.corridor.systemId in visibleIds) {
                    val vPos = screen(world.system(world.corridor.systemId))
                    drawCircle(
                        color = Republic.Amber.copy(alpha = 0.65f),
                        radius = 18.dp.toPx(),
                        center = vPos,
                        style = Stroke(width = 1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))),
                    )
                }
            }

            // Zoom-adaptive travel-hour labels on routes when zoomed in >= 1.55x
            if (showRoutes && zoom >= 1.55f) {
                for (route in world.routes) {
                    if (route.from !in visibleIds || route.to !in visibleIds) continue
                    val mid = (screen(world.system(route.from)) + screen(world.system(route.to))) * 0.5f
                    if (mid.x !in 24f..(width - 24f) || mid.y !in 24f..(height - 24f)) continue
                    Text(
                        text = "${route.hours}h",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Republic.Subtle,
                        modifier = Modifier
                            .offset { IntOffset((mid.x - 14f).roundToInt(), (mid.y - 8f).roundToInt()) }
                            .background(Republic.Oled.copy(alpha = 0.72f), Republic.Pill)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }

            // Interactive system nodes & clusters
            for (group in clusters) {
                val lead = group.first()
                val system = lead.system
                val at = lead.at
                if (at.x !in -20f..(width + 20f) || at.y !in -20f..(height + 20f)) continue
                val isCluster = group.size > 1
                val factionColor = if (isCluster) Republic.Paper else allegianceColor(world.allegiance(system))
                val isSelected = group.any { it.system.id == selected }
                val hasFleet = !isCluster && world.fleets.any { it.systemId == system.id && it.voyage == null }
                val hasYard = !isCluster && world.shipyards.any { it.systemId == system.id }
                val isCrisis = !isCluster && world.corridor.systemId == system.id && world.corridor.status == CorridorStatus.DISRUPTED

                val hitWidth = 96.dp
                val hitHalf = with(density) { hitWidth.toPx() / 2f }
                val centerY = with(density) { 22.dp.toPx() }
                val labelNudgeDp = if (!isCluster && zoom < 1.35f) {
                    when (system.id.value) {
                        "system.coruscant" -> (-12).dp
                        "system.kuat" -> 12.dp
                        else -> 0.dp
                    }
                } else 0.dp

                Box(
                    Modifier
                        .offset { IntOffset((at.x - hitHalf).roundToInt(), (at.y - centerY).roundToInt()) }
                        .width(hitWidth),
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(Republic.SmallCorner)
                            .clickable(role = Role.Button) {
                                if (isCluster) clusterMenu = system.id else openSystem(system.id)
                            }
                            .semantics {
                                contentDescription = if (isCluster) "${group.size} Systeme anzeigen" else "System ${system.name}"
                            }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                            if (isSelected) {
                                Box(
                                    Modifier
                                        .size(26.dp)
                                        .border(1.4.dp, Republic.Paper.copy(alpha = 0.9f), CircleShape),
                                )
                            }
                            Box(
                                Modifier
                                    .size(if (isCluster) 20.dp else if (isSelected) 18.dp else 14.dp)
                                    .background(factionColor.copy(alpha = 0.24f), CircleShape)
                                    .border(1.dp, factionColor.copy(alpha = 0.72f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isCluster) {
                                    Text(
                                        group.size.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Republic.Paper,
                                    )
                                } else {
                                    Box(Modifier.size(6.dp).background(factionColor, CircleShape))
                                }
                            }
                            // Subtle fleet indicator pip at upper-right of node
                            if (hasFleet) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-3).dp, y = 3.dp)
                                        .size(9.dp)
                                        .background(Republic.Mint, CircleShape)
                                        .border(1.dp, Republic.Oled, CircleShape),
                                )
                            }
                            // Shipyard pip at bottom-right
                            if (hasYard) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = (-3).dp, y = (-3).dp)
                                        .size(8.dp)
                                        .background(Republic.Amber, CircleShape)
                                        .border(1.dp, Republic.Oled, CircleShape),
                                )
                            }
                        }

                        // Crisp pill label with dark readability backing
                        Text(
                            text = if (isCluster) "${group.size} Systeme" else system.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected || hasFleet) FontWeight.Bold else FontWeight.SemiBold,
                            ),
                            color = when {
                                isCrisis -> Republic.Amber
                                isSelected -> Republic.Paper
                                else -> Republic.Paper.copy(alpha = 0.92f)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .offset(x = labelNudgeDp)
                                .background(Republic.Oled.copy(alpha = 0.74f), Republic.Pill)
                                .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        )
                        if (!isCluster && zoom >= 2.1f) {
                            Text(
                                text = system.region,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Republic.Muted,
                                maxLines = 1,
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = clusterMenu == system.id,
                        onDismissRequest = { clusterMenu = null },
                        containerColor = Republic.Raised,
                    ) {
                        group.forEach { entry ->
                            DropdownMenuItem(
                                text = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(8.dp).background(allegianceColor(world.allegiance(entry.system)), CircleShape))
                                        Text(entry.system.name, color = Republic.Paper)
                                    }
                                },
                                onClick = { clusterMenu = null; openSystem(entry.system.id) },
                            )
                        }
                    }
                }
            }

            // Floating top-left translucent map layer controls
            Row(
                Modifier.align(Alignment.TopStart).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MapToggleChip("Hyperraumrouten", showRoutes) { showRoutes = !showRoutes }
                MapToggleChip("Sektoren", showSectors) { showSectors = !showSectors }
            }

            // Active fleet transit quick-pill at bottom-left if any fleet is flying
            val movingFleet = world.fleets.firstOrNull { it.voyage != null }
            if (movingFleet != null) {
                Surface(
                    onClick = { openFleet(movingFleet.id) },
                    modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
                    shape = Republic.Pill,
                    color = Republic.Glass,
                    border = BorderStroke(0.75.dp, Republic.Mint.copy(alpha = 0.5f)),
                ) {
                    Row(
                        Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(7.dp).background(Republic.Mint, CircleShape))
                        Text(
                            "${movingFleet.name} · ${world.location(movingFleet)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Republic.Paper,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Floating top-right zoom & center control cluster (clear of southern Outer Rim systems)
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                shape = Republic.SmallCorner,
                color = Republic.Glass,
                border = BorderStroke(0.75.dp, Republic.Line.copy(alpha = 0.7f)),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val targetFocus = selected?.let { id -> world.systems.find { it.id == id } }
                        ?: world.fleets.firstOrNull()?.let { world.system(it.systemId) }
                    if (targetFocus != null) {
                        IconButton(
                            onClick = { focusSystem(targetFocus) },
                            modifier = Modifier.size(42.dp),
                        ) {
                            Icon(Glyphs.Crosshair, "Auf ${targetFocus.name} zentrieren", Modifier.size(18.dp), tint = Republic.Blue)
                        }
                    }
                    IconButton(
                        onClick = {
                            val next = (zoom - 0.45f).coerceAtLeast(1f)
                            zoom = next
                            if (next <= 1.01f) { panX = 0f; panY = 0f }
                        },
                        enabled = zoom > 1.01f,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(Glyphs.Remove, "Karte verkleinern", Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { zoom = (zoom + 0.45f).coerceAtMost(3.5f) },
                        enabled = zoom < 3.49f,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(Glyphs.Add, "Karte vergrößern", Modifier.size(18.dp))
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

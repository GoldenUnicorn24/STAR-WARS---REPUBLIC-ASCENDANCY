package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import kotlin.math.roundToInt

@Composable
internal fun Galaxy(world: WorldState, model: CampaignViewModel, wide: Boolean, selected: EntityId?, open: (Detail) -> Unit) {
    val filter = model.galaxyFilter
    val visible = world.systems.filter { filter == "Alle" || allegianceLabel(world.allegiance(it)) == filter }
    fun system(id: EntityId) = open(Detail(DetailKind.SYSTEM, id))
    val filters: @Composable () -> Unit = {
        FilterLine(listOf("Alle", "Republik", "Separatisten", "Neutral"), filter, model::filterGalaxy)
    }
    val systems = visible.sortedBy { it.name }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (wide && maxWidth >= 520.dp) {
            Row(
                Modifier.fillMaxSize().padding(Republic.Inset),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.weight(1.7f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ViewHeading("Galaxis", "${world.systems.size} Systeme · Hyperraumkorridore")
                    NavigationMap(world, visible, selected, Modifier.weight(1f).fillMaxWidth(), ::system)
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight()) {
                    item { SectionTitle("Systemverzeichnis") }
                    item { filters() }
                    items(systems, key = { it.id.value }) { SystemRow(world, it, ::system) }
                }
            }
        } else {
            CampaignList {
                item { ViewHeading("Galaxis", "${world.systems.size} Systeme · Hyperraumkorridore") }
                item { filters() }
                item {
                    NavigationMap(
                        world, visible, selected, modifier = Modifier.fillMaxWidth().height(if (wide) 288.dp else 354.dp),
                        open = ::system,
                    )
                }
                item { SectionTitle("Systemverzeichnis") }
                items(systems, key = { it.id.value }) { SystemRow(world, it, ::system) }
            }
        }
    }
}

@Composable
private fun SystemRow(world: WorldState, system: StarSystem, open: (EntityId) -> Unit) {
    val faction = world.allegiance(system)
    RepublicRow(
        system.name, "${system.region} · ${allegianceLabel(faction)}",
        icon = Glyphs.Adjust, tint = allegianceColor(faction),
        onClick = { open(system.id) }, trailing = { RowArrow() },
    )
    HorizontalDivider()
}

private data class Point(val system: StarSystem, val at: Offset)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavigationMap(
    world: WorldState,
    visible: List<StarSystem>,
    selected: EntityId?,
    modifier: Modifier,
    open: (EntityId) -> Unit,
) {
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var panX by rememberSaveable { mutableFloatStateOf(0f) }
    var panY by rememberSaveable { mutableFloatStateOf(0f) }
    var routes by rememberSaveable { mutableStateOf(true) }
    var clusterMenu by remember { mutableStateOf<EntityId?>(null) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.clip(Republic.Corner).background(Republic.Base)) {
        val width = with(density) { maxWidth.toPx() }
        val height = with(density) { maxHeight.toPx() }
        val boundX = width * (zoom - 1f) / 2f
        val boundY = height * (zoom - 1f) / 2f
        val offset = Offset(panX.coerceIn(-boundX, boundX), panY.coerceIn(-boundY, boundY))
        val center = Offset(width * .50f, height * .53f)
        fun screen(system: StarSystem): Offset = center + offset + Offset(
            (system.mapX / 1000f - .5f) * width * 1.12f * zoom,
            (system.mapY / 1000f - .5f) * height * 1.04f * zoom,
        )
        val transform = rememberTransformableState { change, shift, _ ->
            val next = (zoom * change).coerceIn(1f, 3.2f)
            val limitX = width * (next - 1f) / 2f
            val limitY = height * (next - 1f) / 2f
            panX = (panX + shift.x).coerceIn(-limitX, limitX)
            panY = (panY + shift.y).coerceIn(-limitY, limitY)
            zoom = next
        }
        val visibleIds = visible.map { it.id }.toSet()
        val points = visible.map { Point(it, screen(it)) }
        val clusters = mutableListOf<MutableList<Point>>()
        val joinDistance = with(density) { 40.dp.toPx() }
        for (point in points) {
            val group = clusters.firstOrNull { (it.first().at - point.at).getDistance() < joinDistance }
            if (group == null) clusters.add(mutableListOf(point)) else group.add(point)
        }
        Box(
            Modifier.fillMaxSize().transformable(state = transform, canPan = { zoom > 1f }),
        ) {
            Canvas(Modifier.matchParentSize()) {
                for (i in 0..103) {
                    val x = ((i * 839 + 53) % 997) / 997f * size.width
                    val y = ((i * 327 + 117) % 991) / 991f * size.height
                    drawCircle(Republic.Muted.copy(alpha = if (i % 7 == 0) .35f else .13f), if (i % 7 == 0) 1.7f else .9f, Offset(x, y))
                }
                for (ring in listOf(.23f, .43f, .63f)) {
                    drawCircle(Republic.Line.copy(alpha = .46f), width * ring * zoom, center + offset, style = Stroke(1f))
                }
                if (routes) for (route in world.routes) {
                    if (route.from in visibleIds && route.to in visibleIds) {
                        drawLine(Republic.Line, screen(world.system(route.from)), screen(world.system(route.to)), 1.1.dp.toPx())
                    }
                }
                for (fleet in world.fleets) {
                    val flight = fleet.voyage ?: continue
                    val pairs = flight.legs.zipWithNext()
                    var elapsed = world.hour - flight.departureHour
                    for ((from, to) in pairs) {
                        val leg = world.routes.first { (it.from == from && it.to == to) || (it.from == to && it.to == from) }
                        val a = screen(world.system(from))
                        val b = screen(world.system(to))
                        if (routes) drawLine(
                            Republic.Blue.copy(alpha = .74f), a, b, 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())),
                        )
                        if (elapsed in 0 until leg.hours.toLong()) {
                            val position = a + (b - a) * (elapsed.toFloat() / leg.hours)
                            drawCircle(Republic.Mint.copy(alpha = .22f), 9.dp.toPx(), position)
                            drawCircle(Republic.Mint, 3.dp.toPx(), position)
                        }
                        elapsed -= leg.hours
                    }
                }
            }
            for (group in clusters) {
                val point = group.first()
                val system = point.system
                val at = point.at
                if (at.x !in 0f..width || at.y !in 0f..height) continue
                val cluster = group.size > 1
                val color = if (cluster) Republic.Muted else allegianceColor(world.allegiance(system))
                val selectedPoint = group.any { it.system.id == selected }
                val hitWidth = 82.dp
                val hitHalf = with(density) { hitWidth.toPx() / 2f }
                val centerOffset = with(density) { 24.dp.toPx() }
                Box(
                    Modifier.offset { IntOffset((at.x - hitHalf).roundToInt(), (at.y - centerOffset).roundToInt()) }
                        .size(hitWidth, 56.dp),
                ) {
                    Column(
                        Modifier.fillMaxSize().clip(Republic.Corner)
                            .clickable(role = Role.Button) {
                                if (cluster) clusterMenu = system.id else open(system.id)
                            }.semantics {
                                contentDescription = if (cluster) "${group.size} Systeme anzeigen" else "System ${system.name}"
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(36.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier.offset(y = (-6).dp).size(if (selectedPoint) 17.dp else 13.dp)
                                    .background(color.copy(alpha = .24f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Box(Modifier.size(6.dp).background(color, CircleShape)) }
                        }
                        Text(
                            if (cluster) "${group.size} Systeme" else system.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selectedPoint) Republic.Paper else color,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    DropdownMenu(clusterMenu == system.id, { clusterMenu = null }) {
                        group.forEach { entry ->
                            DropdownMenuItem(
                                text = { Text(entry.system.name) },
                                onClick = { clusterMenu = null; open(entry.system.id) },
                            )
                        }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 7.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(routes, { routes = !routes }, { Text("Hyperraumrouten") }, modifier = Modifier.heightIn(min = 48.dp))
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(5.dp)) {
            IconButton(onClick = { zoom = (zoom - .35f).coerceAtLeast(1f) }, enabled = zoom > 1f) {
                Icon(Glyphs.Remove, "Karte verkleinern")
            }
            IconButton(onClick = { zoom = (zoom + .35f).coerceAtMost(3.2f) }, enabled = zoom < 3.2f) {
                Icon(Glyphs.Add, "Karte vergrößern")
            }
        }
    }
}

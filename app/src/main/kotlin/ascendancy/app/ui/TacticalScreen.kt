package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.app.battle.*
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.TacticalEngine
import kotlin.math.hypot
import kotlin.math.sin

private enum class Aim(val hint: String) {
    NONE("Schiff antippen zum Auswählen"), MOVE("Ziel auf der Karte antippen"), ATTACK("Gegnerisches Schiff antippen")
}

/**
 * Draws the session and sends commands. It holds no hull points, no damage and no rule of its own.
 * Replacing it with another renderer needs the same two things: a [TacticalSession] and the command call.
 * The screen never asks for an orientation. Upright is the normal case, a turned device gets the same battle.
 */
@Composable
internal fun TacticalScreen(
    world: WorldState, session: TacticalSession, model: CampaignViewModel,
    leave: () -> Unit, concluded: (EntityId) -> Unit,
) {
    var selected by rememberSaveable(session.battleId.value) { mutableStateOf(emptyList<String>()) }
    var aim by rememberSaveable(session.battleId.value) { mutableStateOf(Aim.NONE) }
    var confirm by remember(session.battleId) { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val timeline = remember(session.battleId) { BattleTimeline(session) }
    var shown by remember(session.battleId) { mutableStateOf(session) }
    val view = remember(session.battleId) { BattleView() }
    val own = shown.units.filter { it.commanded && !it.squadron }
    val enemies = shown.units.filter { it.attacker != session.playerAttacks && !it.squadron }
    val chosen = selected.map(::EntityId).filter { id -> session.unitsById[id]?.active == true }.toSet()
    // The result waits until the last bolt has landed and the last explosion has faded.
    val over = session.finished && shown.finished && !view.busy

    fun order(kind: TacticalOrderKind, x: Int = 0, y: Int = 0, target: EntityId? = null) {
        if (chosen.isNotEmpty()) model.commandBattle(chosen, kind, x, y, target)
        aim = Aim.NONE
    }
    fun touch(unit: TacticalUnit) {
        when {
            aim == Aim.ATTACK && unit.attacker != session.playerAttacks -> order(TacticalOrderKind.ATTACK, target = unit.id)
            unit.commanded && unit.active -> {
                val id = unit.id.value
                selected = if (chosen == setOf(unit.id)) emptyList() else if (aim == Aim.NONE) listOf(id) else (selected + id).distinct()
            }
        }
    }
    BackHandler(expanded && !over) { expanded = false }

    val density = LocalDensity.current
    var header by remember { mutableIntStateOf(0) }
    var console by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize().background(Republic.Oled).testTag("tactical_screen")) {
        Backdrop(session.systemId)
        Battlefield(world, session, timeline, view, chosen, model.battleSpeed, model.animationsEnabled, header.toFloat(), console.toFloat(),
            Modifier.fillMaxSize(), { shown = it }) { x, y, unit ->
            when {
                unit != null -> touch(unit)
                aim == Aim.MOVE -> order(TacticalOrderKind.MOVE, x, y)
                else -> Unit
            }
        }
        Surface(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { header = it.height }, color = Republic.Oled.copy(alpha = 0.82f)) {
            Row(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = 4.dp, end = 10.dp).heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(leave, Modifier.size(48.dp).testTag("battle_leave")) { Icon(Glyphs.ArrowBack, "Zurück zur Kampagne", tint = Republic.Paper) }
                Column(Modifier.weight(1f)) {
                    Text("Gefecht über ${world.system(session.systemId).name}", style = MaterialTheme.typography.titleMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${phase(shown, model.battleSpeed, over)} · ${clock(shown)}", style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!session.finished) {
                    Key(if (model.battleSpeed == 2) "2×" else "1×", "battle_fast", active = false, modifier = Modifier.width(52.dp)) { model.playBattle(if (model.battleSpeed == 2) 1 else 2) }
                    Key(if (model.battleSpeed == 0) "Start" else "Pause", "battle_pause", active = model.battleSpeed == 0, modifier = Modifier.width(76.dp)) {
                        model.playBattle(if (model.battleSpeed == 0) 1 else 0) }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { console = it.height }, horizontalAlignment = Alignment.CenterHorizontally) {
            if (!over) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                if (chosen.isNotEmpty()) RoundKey(Glyphs.Crosshair, "Auf Auswahl zentrieren", "battle_focus") { view.focus(timeline, chosen, with(density) { 120.dp.toPx() }) }
                RoundKey(Glyphs.Fullscreen, "Gesamtübersicht", "battle_overview") { view.reset() }
            }
            Surface(color = Republic.Oled.copy(alpha = 0.9f), border = BorderStroke(0.75.dp, Republic.Hairline)) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (over) Outcome(shown, model) { model.concludeBattle(session.battleId) { concluded(session.battleId) } }
                    else {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = if (expanded) "Schiffsliste schließen" else "Schiffsliste öffnen") { expanded = !expanded }.testTag("battle_expand"),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f)) { Selection(shown, own.filter { it.id in chosen }, if (aim == Aim.NONE) null else aim.hint) }
                            Icon(if (expanded) Glyphs.ExpandMore else Glyphs.ExpandLess, null, Modifier.size(20.dp), tint = Republic.Muted)
                        }
                        if (expanded) {
                            Row(Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Eyebrow("EIGENE", Republic.Blue)
                                    own.forEach { UnitChip(it, it.id in chosen, Republic.Blue) { touch(it) } }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Eyebrow("GEGNER", Republic.Red)
                                    enemies.forEach { UnitChip(it, chosen.any { id -> session.unitsById[id]?.target == it.id }, Republic.Red) { touch(it) } }
                                }
                            }
                            Key("Gefecht an die Offiziere übergeben", "battle_delegate", modifier = Modifier.fillMaxWidth()) { model.playBattle(0); confirm = "delegate" }
                        }
                        val ready = chosen.isNotEmpty() && !session.finished
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            val each = Modifier.weight(1f)
                            Key("Alle", "battle_all", modifier = each, enabled = !session.finished) { selected = own.filter { it.active }.map { it.id.value } }
                            Key("Bewegen", "battle_move", aim == Aim.MOVE, ready, modifier = Modifier.weight(1.25f)) { aim = if (aim == Aim.MOVE) Aim.NONE else Aim.MOVE }
                            Key("Angriff", "battle_attack", aim == Aim.ATTACK, ready, modifier = Modifier.weight(1.1f)) { aim = if (aim == Aim.ATTACK) Aim.NONE else Aim.ATTACK }
                            Key("Halten", "battle_hold", false, ready, modifier = each) { order(TacticalOrderKind.HOLD) }
                            Key("Rückzug", "battle_retreat", false, ready, Republic.Amber, Modifier.weight(1.15f)) { confirm = "retreat" }
                        }
                    }
                }
            }
        }
        confirm?.let { kind ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                title = { Text(if (kind == "retreat") "Rückzug anordnen?" else "Gefecht übergeben?") },
                text = { Text(if (kind == "retreat") "${chosen.size} ${if (chosen.size == 1) "Schiff verlässt" else "Schiffe verlassen"} das Gefecht über den eigenen Rand. Verlassen alle das Feld, geht der Orbit verloren."
                    else "Die Offiziere auf den Brücken führen dieses Gefecht sofort zu Ende. Du kannst danach keine Befehle mehr geben.") },
                confirmButton = { TextButton({
                    if (kind == "retreat") order(TacticalOrderKind.RETREAT) else model.delegateBattle()
                    confirm = null
                }, Modifier.testTag("battle_confirm")) { Text("Anordnen") } },
                dismissButton = { TextButton({ confirm = null }) { Text("Abbrechen") } },
            )
        }
        model.notice?.let { text ->
            LaunchedEffect(text) { kotlinx.coroutines.delay(2_600); model.dismissNotice() }
            Box(Modifier.align(Alignment.TopCenter).padding(top = with(density) { header.toDp() } + 8.dp, start = 16.dp, end = 16.dp)) {
                Surface(shape = Republic.SmallCorner, color = Republic.Base.copy(alpha = 0.9f)) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Republic.Amber, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

private fun phase(session: TacticalSession, speed: Int, over: Boolean): String {
    val fighting = session.shots.isNotEmpty() || session.units.any { !it.squadron && it.shields < it.shieldsMax && it.target != null }
    return when {
        over || session.finished -> "Entschieden"
        speed == 0 -> "Angehalten"
        fighting -> "Feuergefecht"
        else -> "Annäherung"
    }
}

private fun clock(session: TacticalSession): String {
    val seconds = session.tick / TacticalSession.TICKS_PER_SECOND
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** The system's own reviewed picture, far away and dimmed. Nothing is shown if there is none. */
@Composable
private fun BoxScope.Backdrop(system: EntityId) {
    val art = AssetId(system.value)
    if (!hasArtwork(art)) return
    Artwork(art, Modifier.fillMaxSize().alpha(0.34f), contentScale = ContentScale.Crop)
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Republic.Oled.copy(alpha = 0.35f), 0.45f to Republic.Oled.copy(alpha = 0.55f), 1f to Republic.Oled.copy(alpha = 0.9f))))
}

@Composable
private fun Key(
    label: String, tag: String, active: Boolean = false, enabled: Boolean = true, tint: Color = Republic.Blue, modifier: Modifier = Modifier, onClick: () -> Unit,
) = Surface(
    onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp).testTag(tag), shape = Republic.SmallCorner,
    color = if (active) tint else Republic.Raised.copy(alpha = if (enabled) 0.95f else 0.45f),
) {
    Box(Modifier.padding(horizontal = 3.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            color = if (active) Republic.Oled else if (!enabled) Republic.Subtle else if (tint == Republic.Amber) tint else Republic.Paper)
    }
}

@Composable
private fun RoundKey(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String, onClick: () -> Unit) = Surface(
    onClick = onClick, modifier = Modifier.size(48.dp).testTag(tag), shape = Republic.Pill, color = Republic.Oled.copy(alpha = 0.72f), border = BorderStroke(0.75.dp, Republic.Hairline),
) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(20.dp), tint = Republic.Paper) } }

@Composable
private fun Selection(session: TacticalSession, chosen: List<TacticalUnit>, hint: String?) {
    val only = chosen.singleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(hint ?: when {
            chosen.isEmpty() -> Aim.NONE.hint
            only != null -> only.name + (only.target?.let { session.unitsById[it] }?.let { " → ${it.name}" }.orEmpty())
            else -> "${chosen.size} Schiffe ausgewählt"
        }, style = MaterialTheme.typography.titleSmall, color = if (hint != null) Republic.Amber else Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (only != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Meter("Schilde", only.shieldPct, Republic.Blue, Modifier.weight(1f))
            Meter("Hülle", only.hullPct, conditionColor(only.hullPct), Modifier.weight(1f))
        } else Text(session.log.lastOrNull().orEmpty(), style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Meter(label: String, value: Int, color: Color, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("$label $value", style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1)
    Box(Modifier.weight(1f)) { Bar(value, color) }
}

@Composable
private fun UnitChip(unit: TacticalUnit, selected: Boolean, tint: Color, onClick: () -> Unit) = Surface(
    onClick = onClick, enabled = unit.active, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("unit_${unit.id.value}"),
    shape = Republic.SmallCorner, color = if (selected) tint.copy(alpha = 0.22f) else Republic.Raised.copy(alpha = if (unit.active) 0.9f else 0.4f),
) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(unit.name, style = MaterialTheme.typography.labelLarge, color = if (unit.active) Republic.Paper else Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!unit.active) Text(if (unit.destroyed) "Zerstört" else "Abgesetzt", style = MaterialTheme.typography.labelSmall, color = if (unit.destroyed) Republic.Red else Republic.Amber)
        else {
            Text("Schilde ${unit.shieldPct} · Hülle ${unit.hullPct}", style = MaterialTheme.typography.labelSmall, color = Republic.Muted, maxLines = 1)
            Bar(unit.shieldPct, Republic.Blue)
            Bar(unit.hullPct, conditionColor(unit.hullPct))
        }
    }
}

@Composable
private fun Bar(value: Int, color: Color) = Box(Modifier.fillMaxWidth().height(3.dp).background(Republic.Elevated)) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0, 100) / 100f).background(color))
}

@Composable
private fun Outcome(session: TacticalSession, model: CampaignViewModel, conclude: () -> Unit) {
    fun left(attacker: Boolean) = session.units.count { it.attacker == attacker && it.active && !it.squadron }
    val ownLeft = left(session.playerAttacks)
    val enemyLeft = left(!session.playerAttacks)
    val title = when {
        ownLeft > 0 && enemyLeft == 0 -> "Der Orbit gehört dir"
        ownLeft == 0 && enemyLeft > 0 -> if (session.units.any { it.commanded && !it.squadron && it.escaped }) "Verband hat sich abgesetzt" else "Gefecht verloren"
        else -> "Keine Entscheidung"
    }
    Column(Modifier.fillMaxWidth().testTag("battle_outcome"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
        Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for ((label, side) in listOf("Eigene Seite" to session.playerAttacks, "Gegner" to !session.playerAttacks)) {
                Eyebrow(label.uppercase(), if (side == session.playerAttacks) Republic.Blue else Republic.Red)
                session.units.filter { it.attacker == side }.forEach { unit ->
                    val state = when {
                        unit.destroyed -> "zerstört"
                        unit.squadron -> "${(unit.hull + 29) / 30} von ${unit.hullMax / 30} Maschinen"
                        unit.escaped -> "abgesetzt · Hülle ${unit.hullPct} %"
                        else -> "Hülle ${unit.hullPct} % · Schilde ${unit.shieldPct} %"
                    }
                    Text("${unit.name} · $state", style = MaterialTheme.typography.bodyMedium, color = if (unit.destroyed) Republic.Red else Republic.Muted)
                }
            }
            Caption("${TacticalEngine.hours(session)} Stunden Einsatzzeit. Mit dem Bericht werden Schäden und Verluste in die Bestände übernommen.")
        }
        PrimaryAction("Bericht übernehmen", conclude, Modifier.fillMaxWidth().testTag("battle_conclude"), Glyphs.Check, !model.busy)
    }
}

/** What the player did to the view. Null camera: the whole battle fits by itself. */
internal class BattleView {
    var camera by mutableStateOf<BattleCamera?>(null)
    var busy by mutableStateOf(false)
    var area by mutableStateOf(Size.Zero)
    private var base: BattleCamera? = null

    /** The view currently in use. Derived from the size of the free area, never stored with stale bars. */
    fun current(session: TacticalSession, top: Float, bottom: Float): BattleCamera {
        val fitted = base?.takeIf { it.width == area.width && it.height == area.height && it.top == top && it.bottom == bottom } ?: run {
            val units = session.units.filter { !it.destroyed && !it.squadron }
            BattleCamera.fit(area.width, area.height, top, bottom, session.playerAttacks, units.map { it.x.coerceIn(0, TacticalSession.WIDTH).toFloat() to it.y.toFloat() }
                .ifEmpty { listOf(0f to 0f, TacticalSession.WIDTH.toFloat() to TacticalSession.HEIGHT.toFloat()) }, MARGIN, area.width / 5_500f).also { base = it }
        }
        return camera?.copy(width = area.width, height = area.height, top = top, bottom = bottom) ?: fitted
    }

    fun range(): ClosedFloatingPointRange<Float> = (minOf(area.width, area.height) / 14_000f).let { it..it * 9 }

    fun reset() { camera = null; base = null }

    fun focus(timeline: BattleTimeline, chosen: Set<EntityId>, room: Float) {
        val view = camera ?: base ?: return
        val poses = timeline.poses().filter { it.unit.id in chosen && it.unit.active }
        if (poses.isEmpty()) return
        camera = BattleCamera.fit(view.width, view.height, view.top, view.bottom, view.playerAttacks, poses.map { it.x to it.y }, 1_700f, minOf(view.width, room * 12) / 4_200f)
    }

    companion object { const val MARGIN = 1_500f }
}

private class Star(val x: Float, val y: Float, val light: Float, val depth: Float)

private val RepublicBolt = Color(0xFF5CB4FF)
private val SeparatistBolt = Color(0xFFFF4B3A)
private val OtherBolt = Color(0xFF7BE38B)
private val Engine = Color(0xFF8FD0FF)
private val Fire = Color(0xFFFFA24A)

@Composable
internal fun Battlefield(
    world: WorldState, session: TacticalSession, timeline: BattleTimeline, view: BattleView, selected: Set<EntityId>, speed: Int, effects: Boolean,
    top: Float, bottom: Float, modifier: Modifier, shown: (TacticalSession) -> Unit, onTap: (Int, Int, TacticalUnit?) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val show by rememberUpdatedState(shown)
    val state by rememberUpdatedState(session)
    val bars by rememberUpdatedState(top to bottom)
    // Read only while drawing. A moving bolt redraws the canvas and recomposes nothing.
    val frame = remember(session.battleId) { mutableLongStateOf(0L) }
    val running = speed > 0 || session.finished
    LaunchedEffect(session, running) {
        timeline.push(session)
        frame.longValue++
        if (!running) show(timeline.shown.withOrders(session))
    }
    LaunchedEffect(session.battleId, running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            timeline.advance(((now - last) / 1e9f).coerceAtMost(0.1f) * TacticalSession.TICKS_PER_SECOND * speed.coerceAtLeast(1))
            last = now
            frame.longValue++
            view.busy = state.finished && timeline.draining
            show(timeline.shown)
            if (state.finished && !timeline.draining) break
        }
        view.busy = false
    }
    val sprites = rememberTacticalSprites(remember(session.battleId) { session.units.map { it.classId }.toSet() })
    val sides = remember(session.battleId) { session.units.associate { it.fleetId to world.fleetsById[it.fleetId]?.factionId?.value } }
    val text = rememberTextMeasurer(cacheSize = 32)
    val stars = remember { kotlin.random.Random(22).let { r -> List(190) { Star(r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.04f + r.nextFloat() * 0.16f) } } }
    val label = "Gefechtskarte. " + session.units.filter { it.active && !it.squadron }.joinToString { "${it.name}: Hülle ${it.hullPct} Prozent" }

    Canvas(
        modifier.testTag("battlefield").onSizeChanged { view.area = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = label }
            .pointerInput(session.battleId) {
                detectTransformGestures { centroid, drag, change, _ ->
                    if (view.area == Size.Zero) return@detectTransformGestures
                    val limits = view.range()
                    view.camera = view.current(state, bars.first, bars.second).dragged(drag.x, drag.y, TacticalSession.WIDTH, TacticalSession.HEIGHT)
                        .let { if (change == 1f) it else it.zoomed(change, centroid.x, centroid.y, limits.start, limits.endInclusive) }
                }
            }
            .pointerInput(session.battleId) {
                detectTapGestures { touch ->
                    if (view.area == Size.Zero) return@detectTapGestures
                    val camera = view.current(state, bars.first, bars.second)
                    val reach = 26.dp.toPx()
                    // Compared on screen, with the places that are visible right now.
                    val unit = timeline.poses().filter { it.unit.active && !it.unit.squadron }
                        .map { it to hypot(camera.screenX(it.x, it.y) - touch.x, camera.screenY(it.x, it.y) - touch.y) }
                        .filter { (pose, distance) -> distance < maxOf(reach, shipLength(pose.unit, camera.scale, 1.dp.toPx()) / 2) }
                        .minByOrNull { it.second }?.first?.unit
                    val (x, y) = camera.world(touch.x, touch.y)
                    tap(x.toInt(), y.toInt(), unit)
                }
            },
    ) {
        frame.longValue
        if (view.area == Size.Zero) return@Canvas
        val camera = view.current(session, top, bottom)
        val px = 1.dp.toPx()
        val clock = timeline.clock
        stars.forEach { star ->
            // Near stars move more than far ones when the view is dragged.
            val x = (((star.x * size.width - camera.centerX * camera.scale * star.depth) % size.width) + size.width) % size.width
            val y = (((star.y * size.height + camera.centerX * camera.scale * star.depth) % size.height) + size.height) % size.height
            drawCircle(Color.White.copy(alpha = 0.12f + star.light * 0.5f), (0.4f + star.light * 0.9f) * px * 0.7f, Offset(x, y))
        }
        val poses = timeline.poses()
        val places = poses.associateBy { it.unit.id }
        fun place(x: Float, y: Float) = Offset(camera.screenX(x, y), camera.screenY(x, y))
        fun tone(fleet: EntityId, attacker: Boolean) = when (sides[fleet]) {
            "faction.republic" -> RepublicBolt
            "faction.cis" -> SeparatistBolt
            else -> if (attacker == session.playerAttacks) RepublicBolt else OtherBolt
        }
        clipRect {
            // Orders: the newest state, so a command is confirmed at once.
            session.units.filter { it.id in selected && it.active }.forEach { unit ->
                val pose = places[unit.id] ?: return@forEach
                val at = place(pose.x, pose.y)
                drawCircle(Republic.Blue.copy(alpha = 0.13f), unit.range * camera.scale, at, style = Stroke(px))
                val goal = when (unit.order) {
                    TacticalOrderKind.MOVE -> place(unit.goalX.toFloat(), unit.goalY.toFloat()) to Republic.Mint
                    TacticalOrderKind.ATTACK -> places[unit.target]?.let { place(it.x, it.y) to Republic.Red }
                    else -> null
                } ?: return@forEach
                drawLine(goal.second.copy(alpha = 0.45f), at, goal.first, px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 7 * px)))
                if (unit.order == TacticalOrderKind.MOVE) drawCircle(goal.second, 5 * px, goal.first, style = Stroke(1.5f * px))
                else reticle(goal.first, 15 * px, goal.second, px)
            }
            session.units.filter { it.destroyed && !it.squadron }.forEach { unit ->
                val pose = places[unit.id]?.takeIf { it.unit.destroyed } ?: return@forEach
                debris(place(pose.x, pose.y), shipLength(unit, camera.scale, px), unit.id.value.hashCode(), px)
            }
            poses.filter { it.unit.active }.sortedBy { it.unit.squadron }.forEach { pose ->
                val unit = pose.unit
                val at = place(pose.x, pose.y)
                val turn = camera.rotation(pose.headingX, pose.headingY)
                val foe = unit.attacker != session.playerAttacks
                val tint = if (foe) Republic.Red else if (unit.commanded) Republic.Blue else Republic.Mint
                val picture = sprites[unit.classId]
                val loading = unit.classId in sprites && picture == null
                if (unit.squadron) squadron(unit, at, turn, tint, picture, loading, camera.scale, px, effects && pose.speed > 1f)
                else {
                    val length = shipLength(unit, camera.scale, px)
                    if (effects && pose.speed > 0.5f) trail(at, turn, length, (pose.speed / unit.speed.coerceAtLeast(1)).coerceAtMost(1f), clock, px)
                    if (loading) drawArc(tint.copy(alpha = 0.7f), clock * 20f, 260f, false, at - Offset(9 * px, 9 * px), Size(18 * px, 18 * px), style = Stroke(1.5f * px))
                    else if (picture != null) sprite(picture, at, turn, length, filter = if (unit.hullPct < 60) charred(unit.hullPct) else null)
                    else mark(unit.classId, at, turn, length, tint)
                    if (effects) wounds(unit, at, turn, length, clock, px)
                    if (unit.id in selected) drawCircle(Republic.Paper.copy(alpha = 0.85f), length * 0.62f, at, style = Stroke(1.25f * px))
                    val bar = maxOf(length * 0.8f, 30 * px)
                    val low = at.y + length * 0.62f + 5 * px
                    if (unit.id in selected || unit.shieldPct < 100 || unit.hullPct < 100) {
                        meter(Offset(at.x - bar / 2, low), bar, unit.shieldPct, Republic.Blue, px)
                        meter(Offset(at.x - bar / 2, low + 4 * px), bar, unit.hullPct, conditionColor(unit.hullPct), px)
                    }
                    drawCircle(tint, 2.2f * px, Offset(at.x - bar / 2 - 6 * px, low + 3.5f * px))
                    if (unit.id in selected || camera.scale * 1_450 > 70 * px) {
                        val name = text.measure(unit.name, TextStyle(color = Republic.Paper.copy(alpha = 0.85f), fontSize = 11.sp), maxLines = 1)
                        drawText(name, topLeft = Offset(at.x - name.size.width / 2, low + 9 * px))
                    }
                }
            }
            timeline.bolts.forEach { bolt ->
                val part = bolt.progress(clock) ?: return@forEach
                drawBolt(bolt, part, tone(bolt.fleetId, bolt.attacker), ::place, px, effects)
            }
            timeline.effects.forEach { effect ->
                val age = effect.age(clock) ?: return@forEach
                val pose = places[effect.unitId]
                // A hit is drawn on the ship it struck, an explosion where the ship was lost.
                val at = if (pose != null && effect.kind in setOf(EffectKind.SHIELD, EffectKind.HULL)) place(pose.x, pose.y) else place(effect.x, effect.y)
                impact(effect, age, at, place(effect.fromX, effect.fromY), pose?.unit?.let { shipLength(it, camera.scale, px) } ?: (24 * px), px, effects)
            }
        }
    }
}

/** The picture lags a little. Orders given while the battle is paused still show at once. */
private fun TacticalSession.withOrders(latest: TacticalSession) = copy(units = units.map { unit ->
    latest.unitsById[unit.id]?.let { unit.copy(order = it.order, target = it.target, goalX = it.goalX, goalY = it.goalY) } ?: unit })

/** Nose to stern in pixels. Small ships keep a readable size when the view is far out. The rules do not know about it. */
private fun shipLength(unit: TacticalUnit, scale: Float, px: Float) = (UnitSize.of(unit.classId) * scale).coerceAtLeast(if (unit.squadron) 11 * px else 25 * px + UnitSize.of(unit.classId) * 0.008f * px)

private fun DrawScope.along(at: Offset, turn: Float, forward: Float, side: Float): Offset {
    val angle = Math.toRadians(turn - 90.0)
    val c = kotlin.math.cos(angle).toFloat()
    val s = sin(angle).toFloat()
    return Offset(at.x + c * forward - s * side, at.y + s * forward + c * side)
}

private fun DrawScope.trail(at: Offset, turn: Float, length: Float, thrust: Float, clock: Float, px: Float) {
    val flicker = 0.9f + 0.1f * sin(clock * 5f)
    for (side in listOf(-0.09f, 0.09f)) {
        val start = along(at, turn, -length * 0.46f, length * side)
        val end = along(at, turn, -length * (0.46f + 0.4f * thrust * flicker), length * side)
        drawLine(Brush.linearGradient(listOf(Engine.copy(alpha = 0.75f), Color.Transparent), start, end), start, end, maxOf(length * 0.06f, 1.5f * px), StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = 0.7f), maxOf(length * 0.025f, 0.8f * px), start)
    }
}

private fun charred(hull: Int): ColorFilter { val light = 0.55f + hull / 60f * 0.45f; return ColorFilter.tint(Color(light, light * 0.97f, light * 0.94f), BlendMode.Modulate) }

/** Fires on the hull, more of them the worse the damage. Their places belong to the ship and do not jump around. */
private fun DrawScope.wounds(unit: TacticalUnit, at: Offset, turn: Float, length: Float, clock: Float, px: Float) {
    val count = when { unit.hullPct >= 70 -> 0; unit.hullPct >= 45 -> 2; unit.hullPct >= 25 -> 4; else -> 6 }
    val seed = unit.id.value.hashCode()
    repeat(count) { i ->
        val forward = (((seed ushr i * 3 and 15) / 15f) - 0.6f) * 0.75f
        val side = (((seed ushr (i * 2 + 5) and 15) / 15f) - 0.5f) * 0.22f
        val spot = along(at, turn, forward * length, side * length)
        val glow = 0.6f + 0.4f * sin(clock * 0.9f + i * 2)
        drawCircle(Fire.copy(alpha = 0.28f * glow), maxOf(length * 0.07f, 2.4f * px), spot)
        drawCircle(Color(0xFFFFD9A0).copy(alpha = 0.8f * glow), maxOf(length * 0.022f, 0.9f * px), spot)
    }
}

private fun DrawScope.squadron(unit: TacticalUnit, at: Offset, turn: Float, tint: Color, picture: TacticalSprite?, loading: Boolean, scale: Float, px: Float, moving: Boolean) {
    // One picture stands for up to four craft.
    val craft = (((unit.hull + 29) / 30 + 3) / 4).coerceIn(1, 5)
    val length = shipLength(unit, scale, px)
    repeat(craft) { i ->
        val row = (i + 1) / 2
        val spot = along(at, turn, -row * length * 0.85f, (if (i % 2 == 0) 1 else -1) * row * length * 0.95f)
        if (moving) { val end = along(spot, turn, -length * 0.95f, 0f); drawLine(Brush.linearGradient(listOf(Engine.copy(alpha = 0.6f), Color.Transparent), spot, end), spot, end, px) }
        if (picture != null) sprite(picture, spot, turn, length) else if (!loading) mark(unit.classId, spot, turn, length * 0.8f, tint)
    }
}

private fun DrawScope.drawBolt(bolt: Bolt, part: Float, color: Color, place: (Float, Float) -> Offset, px: Float, effects: Boolean) {
    val length = when (bolt.caliber) { Caliber.HEAVY -> 15f; Caliber.MEDIUM -> 11f; Caliber.LIGHT -> 6f } * px
    val width = when (bolt.caliber) { Caliber.HEAVY -> 2.6f; Caliber.MEDIUM -> 1.9f; Caliber.LIGHT -> 1.1f } * px
    val start = place(bolt.startX, bolt.startY)
    val end = place(bolt.endX, bolt.endY)
    val distance = (end - start).getDistance().coerceAtLeast(1f)
    val direction = (end - start) / distance
    val head = start + direction * (distance * part)
    // Short even at point-blank range, and never longer than the way it has already flown.
    val tail = head - direction * minOf(length, distance * 0.4f, distance * part)
    val fade = if (part <= 1f) 1f else 1f - (part - 1f) / (Bolt.MISS_END - 1f)
    val aside = Offset(-direction.y, direction.x) * if (bolt.caliber == Caliber.HEAVY) width * 1.1f else 0f
    for (offset in if (bolt.caliber == Caliber.HEAVY) listOf(aside, aside * -1f) else listOf(Offset.Zero)) {
        if (effects) drawLine(color.copy(alpha = 0.28f * fade), tail + offset, head + offset, width * 3f, StrokeCap.Round)
        drawLine(color.copy(alpha = 0.95f * fade), tail + offset, head + offset, width, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.85f * fade), tail + offset + direction * (width * 0.6f), head + offset, width * 0.42f, StrokeCap.Round)
    }
    if (effects && part < 0.22f) drawCircle(color.copy(alpha = 0.5f * (1f - part / 0.22f)), width * 2.6f, start)
}

private fun DrawScope.impact(effect: Effect, age: Float, at: Offset, from: Offset, length: Float, px: Float, rich: Boolean) {
    val fade = 1f - age
    val delta = from - at
    val toward = delta / delta.getDistance().coerceAtLeast(1f)
    when (effect.kind) {
        EffectKind.SHIELD -> {
            val radius = length * 0.6f
            val angle = Math.toDegrees(kotlin.math.atan2(toward.y, toward.x).toDouble()).toFloat()
            val box = Size(radius * 2, radius * 2)
            drawArc(Republic.Blue.copy(alpha = 0.75f * fade), angle - 34, 68f, false, at - Offset(radius, radius), box, style = Stroke(2f * px, cap = StrokeCap.Round))
            if (rich) drawArc(Republic.Blue.copy(alpha = 0.22f * fade), angle - 52, 104f, false, at - Offset(radius, radius), box, style = Stroke(6f * px, cap = StrokeCap.Round))
        }
        EffectKind.HULL -> {
            val spot = at + toward * (length * 0.16f) + Offset((effect.seed * 7 % 11 - 5) * length * 0.02f, (effect.seed * 5 % 9 - 4) * length * 0.02f)
            drawCircle(Fire.copy(alpha = 0.85f * fade), (2f + 3.5f * age) * px, spot)
            drawCircle(Color.White.copy(alpha = 0.9f * fade * fade), 1.8f * px, spot)
            if (rich) repeat(5) { i ->
                val angle = (effect.seed * 37 + i * 73) % 360 * 0.01745f
                val ray = Offset(kotlin.math.cos(angle), sin(angle))
                drawLine(Fire.copy(alpha = fade), spot + ray * (3 * px + 7 * px * age), spot + ray * (5 * px + 10 * px * age), px)
            }
        }
        EffectKind.EXPLOSION -> {
            val radius = length * (0.25f + 0.65f * age)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = fade * fade), Fire.copy(alpha = 0.75f * fade), Color.Transparent), at, radius), radius, at)
            if (rich) drawCircle(Color(0xFFFFE2B8).copy(alpha = 0.5f * fade), length * (0.3f + 1.1f * age), at, style = Stroke(1.5f * px))
        }
        EffectKind.LOSS -> drawCircle(Fire.copy(alpha = fade), (2f + 6f * age) * px, at)
        EffectKind.JUMP -> {
            val ahead = toward * -1f
            drawLine(Brush.linearGradient(listOf(Color.Transparent, Engine.copy(alpha = fade)), at, at + ahead * (length * (1f + 5f * age))), at, at + ahead * (length * (1f + 5f * age)), 2.5f * px * fade + 0.5f * px, StrokeCap.Round)
            drawCircle(Color.White.copy(alpha = fade), 3f * px * fade, at)
        }
    }
}

private fun DrawScope.debris(at: Offset, length: Float, seed: Int, px: Float) = repeat(7) { i ->
    val spot = at + Offset(((seed ushr i and 15) / 15f - 0.5f) * length * 0.8f, ((seed ushr (i + 6) and 15) / 15f - 0.5f) * length * 0.6f)
    drawCircle(Color(0xFF6B7483).copy(alpha = 0.5f), (1f + i % 3 * 0.8f) * px, spot)
}

private fun DrawScope.meter(at: Offset, width: Float, value: Int, color: Color, px: Float) {
    drawRect(Republic.Oled.copy(alpha = 0.75f), at, Size(width, 2.5f * px))
    drawRect(color, at, Size(width * value.coerceIn(0, 100) / 100f, 2.5f * px))
}

private fun DrawScope.reticle(at: Offset, radius: Float, color: Color, px: Float) = repeat(4) { i ->
    drawArc(color, i * 90f + 20f, 50f, false, at - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(1.75f * px))
}

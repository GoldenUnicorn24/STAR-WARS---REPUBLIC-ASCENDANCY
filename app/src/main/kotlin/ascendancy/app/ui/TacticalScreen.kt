package ascendancy.app.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.TacticalEngine

private enum class Aim(val hint: String) {
    NONE("Schiff antippen zum Auswählen"), MOVE("Ziel auf der Karte antippen"), ATTACK("Gegnerisches Schiff antippen")
}

/**
 * Draws the session and sends commands. It holds no hull points, no damage and no clock of its own.
 * Replacing it with another renderer needs the same two things: a [TacticalSession] and the command call.
 */
@Composable
internal fun TacticalScreen(
    world: WorldState, session: TacticalSession, model: CampaignViewModel,
    leave: () -> Unit, concluded: (EntityId) -> Unit,
) {
    Landscape()
    var selected by remember(session.battleId) { mutableStateOf(emptySet<EntityId>()) }
    var aim by remember(session.battleId) { mutableStateOf(Aim.NONE) }
    var confirm by remember(session.battleId) { mutableStateOf<String?>(null) }
    val own = session.units.filter { it.commanded && !it.squadron }
    val enemies = session.units.filter { it.attacker != session.playerAttacks && !it.squadron }
    val chosen = selected.filter { id -> session.unitsById[id]?.active == true }.toSet()

    fun order(kind: TacticalOrderKind, x: Int = 0, y: Int = 0, target: EntityId? = null) {
        if (chosen.isNotEmpty()) model.commandBattle(chosen, kind, x, y, target)
        aim = Aim.NONE
    }
    fun touch(unit: TacticalUnit) {
        when {
            aim == Aim.ATTACK && unit.attacker != session.playerAttacks -> order(TacticalOrderKind.ATTACK, target = unit.id)
            unit.commanded && unit.active -> {
                selected = if (chosen == setOf(unit.id)) emptySet() else if (aim == Aim.NONE) setOf(unit.id) else chosen + unit.id
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Republic.Oled).testTag("tactical_screen")) {
        Battlefield(session, chosen, model.battleSpeed, model.animationsEnabled, Modifier.fillMaxSize()) { x, y, unit ->
            when {
                unit != null -> touch(unit)
                aim == Aim.MOVE -> order(TacticalOrderKind.MOVE, x, y)
                else -> Unit
            }
        }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Plate(Modifier.weight(1f)) {
                    Text("Gefecht über ${world.system(session.systemId).name}", style = MaterialTheme.typography.titleSmall, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${clock(session)} · ${own.count { it.active }} eigene · ${enemies.count { it.active }} gegnerische Schiffe" +
                        if (model.battleSpeed == 0 && !session.finished) " · angehalten" else "",
                        style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (!session.finished) {
                    Command(if (model.battleSpeed == 0) "Start" else "Pause", "battle_pause", model.battleSpeed == 0) { model.playBattle(if (model.battleSpeed == 0) 1 else 0) }
                    Command("2×", "battle_fast", model.battleSpeed == 2) { model.playBattle(if (model.battleSpeed == 2) 1 else 2) }
                }
                Command("Lage", "battle_leave") { leave() }
            }
            Spacer(Modifier.weight(1f))
            if (session.finished) Outcome(world, session, model) { model.concludeBattle(session.battleId) { concluded(session.battleId) } }
            else BoxWithConstraints {
                // Large and foldable screens may ignore the requested orientation.
                val narrow = maxWidth < 600.dp
                val ownChips: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        own.forEach { UnitChip(it, it.id in chosen, Republic.Blue) { touch(it) } }
                    }
                }
                val enemyChips: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        enemies.forEach { UnitChip(it, chosen.any { id -> session.unitsById[id]?.target == it.id }, Republic.Red) { touch(it) } }
                    }
                }
                val orders: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Plate {
                            val target = chosen.singleOrNull()?.let { session.unitsById[it]?.target }?.let { session.unitsById[it] }
                            Text(if (chosen.isEmpty()) Aim.NONE.hint else if (aim != Aim.NONE) aim.hint else
                                "${chosen.size} ausgewählt" + (target?.let { " · Ziel ${it.name} · Hülle ${it.hullPct} %" } ?: ""),
                                style = MaterialTheme.typography.labelMedium, color = Republic.Paper)
                            session.log.lastOrNull()?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Republic.Muted) }
                        }
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Command("Alle", "battle_all") { selected = own.filter { it.active }.map { it.id }.toSet() }
                            Command("Bewegen", "battle_move", aim == Aim.MOVE, chosen.isNotEmpty()) { aim = if (aim == Aim.MOVE) Aim.NONE else Aim.MOVE }
                            Command("Angriff", "battle_attack", aim == Aim.ATTACK, chosen.isNotEmpty()) { aim = if (aim == Aim.ATTACK) Aim.NONE else Aim.ATTACK }
                            Command("Halten", "battle_hold", false, chosen.isNotEmpty()) { order(TacticalOrderKind.HOLD) }
                            Command("Rückzug", "battle_retreat", false, chosen.isNotEmpty(), Republic.Amber) { confirm = "retreat" }
                            Command("Übergeben", "battle_delegate") { model.playBattle(0); confirm = "delegate" }
                        }
                    }
                }
                if (narrow) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    orders(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                        ownChips(Modifier.weight(1f))
                        enemyChips(Modifier.weight(1f))
                    }
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    ownChips(Modifier.width(170.dp))
                    orders(Modifier.weight(1f))
                    enemyChips(Modifier.width(170.dp))
                }
            }
        }
        confirm?.let { kind ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                title = { Text(if (kind == "retreat") "Rückzug anordnen?" else "Gefecht übergeben?") },
                text = { Text(if (kind == "retreat") "${chosen.size} Schiffe verlassen das Gefecht über den eigenen Rand. Verlassen alle das Feld, geht der Orbit verloren."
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
            Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 62.dp)) { Plate { Text(text, color = Republic.Amber, style = MaterialTheme.typography.labelLarge) } }
        }
    }
}

/** The battle is wide. The rest of the app returns to whatever orientation the player prefers. */
@Composable
private fun Landscape() {
    val activity = LocalActivity.current ?: return
    val wide = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    DisposableEffect(activity) {
        if (!wide) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            // A rotation also disposes this. Only leaving the battle may release the orientation.
            if (!activity.isChangingConfigurations) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

private fun clock(session: TacticalSession): String {
    val seconds = session.tick / TacticalSession.TICKS_PER_SECOND
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun Plate(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Surface(
    modifier, shape = Republic.SmallCorner, color = Republic.Base.copy(alpha = 0.86f), border = BorderStroke(0.75.dp, Republic.Hairline),
) { Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), content = content) }

@Composable
private fun Command(label: String, tag: String, active: Boolean = false, enabled: Boolean = true, tint: Color = Republic.Blue, onClick: () -> Unit) = Surface(
    onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp).testTag(tag), shape = Republic.SmallCorner,
    color = if (active) tint else Republic.Base.copy(alpha = 0.9f), border = BorderStroke(0.75.dp, if (enabled) tint.copy(alpha = 0.6f) else Republic.Hairline),
) {
    Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (active) Republic.Oled else if (enabled) Republic.Paper else Republic.Subtle)
    }
}

@Composable
private fun UnitChip(unit: TacticalUnit, selected: Boolean, tint: Color, onClick: () -> Unit) = Surface(
    onClick = onClick, enabled = unit.active, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("unit_${unit.id.value}"),
    shape = Republic.SmallCorner, color = Republic.Base.copy(alpha = if (unit.active) 0.88f else 0.5f),
    border = BorderStroke(if (selected) 1.5.dp else 0.75.dp, if (selected) tint else Republic.Hairline),
) {
    Column(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(unit.name, style = MaterialTheme.typography.labelMedium, color = if (unit.active) Republic.Paper else Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
private fun Outcome(world: WorldState, session: TacticalSession, model: CampaignViewModel, conclude: () -> Unit) {
    fun left(attacker: Boolean) = session.units.count { it.attacker == attacker && it.active && !it.squadron }
    val ownLeft = left(session.playerAttacks)
    val enemyLeft = left(!session.playerAttacks)
    val title = when {
        ownLeft > 0 && enemyLeft == 0 -> "Der Orbit gehört dir"
        ownLeft == 0 && enemyLeft > 0 -> if (session.units.any { it.commanded && !it.squadron && it.escaped }) "Verband hat sich abgesetzt" else "Gefecht verloren"
        else -> "Keine Entscheidung"
    }
    Plate(Modifier.fillMaxWidth().testTag("battle_outcome")) {
        Column(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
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
        Spacer(Modifier.height(8.dp))
        PrimaryAction("Bericht übernehmen", conclude, Modifier.fillMaxWidth().testTag("battle_conclude"), Glyphs.Check, !model.busy)
    }
}

@Composable
private fun Battlefield(
    session: TacticalSession, selected: Set<EntityId>, speed: Int, motion: Boolean, modifier: Modifier, onTap: (Int, Int, TacticalUnit?) -> Unit,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf(Size.Zero) }
    val state by rememberUpdatedState(session)
    val tap by rememberUpdatedState(onTap)

    // Positions arrive ten times a second. In between, the view glides from the last state to the new one.
    var previous by remember(session.battleId) { mutableStateOf(session) }
    var shown by remember(session.battleId) { mutableStateOf(session) }
    var progress by remember(session.battleId) { mutableFloatStateOf(1f) }
    LaunchedEffect(session) {
        if (session.tick == shown.tick || !motion || speed == 0) { previous = session; shown = session; progress = 1f; return@LaunchedEffect }
        previous = shown
        shown = session
        progress = 0f
        val begin = withFrameNanos { it }
        do progress = ((withFrameNanos { it } - begin) / 100_000_000f).coerceAtMost(1f) while (progress < 1f)
    }

    fun scale() = minOf(area.width / TacticalSession.WIDTH, area.height / TacticalSession.HEIGHT) * zoom
    fun origin(): Offset {
        val s = scale()
        return Offset((area.width - TacticalSession.WIDTH * s) / 2, (area.height - TacticalSession.HEIGHT * s) / 2) + pan
    }
    val text = rememberTextMeasurer()
    val stars = remember { kotlin.random.Random(22).let { r -> List(170) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) } } }
    val label = "Gefechtskarte. " + session.units.filter { it.active && !it.squadron }.joinToString { "${it.name}: Hülle ${it.hullPct} Prozent" }

    Canvas(
        modifier.testTag("battlefield").onSizeChanged { area = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = label }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, drag, change, _ ->
                    val before = zoom
                    zoom = (zoom * change).coerceIn(0.8f, 4f)
                    // Keep the point under the fingers where it is.
                    val middle = Offset(area.width / 2, area.height / 2)
                    pan = (pan - (centroid - middle)) * (zoom / before) + (centroid - middle) + drag
                    val limit = Offset(area.width * zoom / 2, area.height * zoom / 2)
                    pan = Offset(pan.x.coerceIn(-limit.x, limit.x), pan.y.coerceIn(-limit.y, limit.y))
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { touch ->
                    val s = scale()
                    val o = origin()
                    val x = ((touch.x - o.x) / s).toInt()
                    val y = ((touch.y - o.y) / s).toInt()
                    val reach = maxOf(30.dp.toPx() / s, 420f)
                    val unit = state.units.filter { it.active && !it.squadron }
                        .minByOrNull { (it.x - x).toFloat() * (it.x - x) + (it.y - y).toFloat() * (it.y - y) }
                        ?.takeIf { (it.x - x).toFloat() * (it.x - x) + (it.y - y).toFloat() * (it.y - y) < reach * reach }
                    tap(x, y, unit)
                }
            },
    ) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF13203A), Republic.Oled), Offset(size.width * 0.72f, size.height * 0.2f), size.width * 0.8f))
        stars.forEach { (x, y, b) -> drawCircle(Color.White.copy(alpha = 0.15f + b * 0.5f), 0.5f + b * 1.3f, Offset(x * size.width, y * size.height)) }
        val s = scale()
        val o = origin()
        val before = previous.unitsById
        fun place(unit: TacticalUnit): Offset {
            val from = before[unit.id] ?: unit
            return Offset(o.x + (from.x + (unit.x - from.x) * progress) * s, o.y + (from.y + (unit.y - from.y) * progress) * s)
        }
        clipRect {
            drawRect(Republic.Line.copy(alpha = 0.35f), o, Size(TacticalSession.WIDTH * s, TacticalSession.HEIGHT * s), style = Stroke(1.dp.toPx()))
            val units = shown.units.filter { it.active }
            units.filter { it.id in selected }.forEach { unit ->
                val at = place(unit)
                drawCircle(Republic.Blue.copy(alpha = 0.16f), unit.range * s, at, style = Stroke(1.dp.toPx()))
                val goal = when (unit.order) {
                    TacticalOrderKind.MOVE -> Offset(o.x + unit.goalX * s, o.y + unit.goalY * s) to Republic.Mint
                    TacticalOrderKind.ATTACK -> shown.unitsById[unit.target]?.let { place(it) to Republic.Red }
                    else -> null
                }
                if (goal != null) {
                    drawLine(goal.second.copy(alpha = 0.7f), at, goal.first, 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    drawCircle(goal.second, 5.dp.toPx(), goal.first, style = Stroke(1.5.dp.toPx()))
                }
            }
            // Every beam and every flash belongs to a shot the simulation has fired.
            shown.shots.forEach { shot ->
                val from = shown.unitsById[shot.from] ?: return@forEach
                val to = shown.unitsById[shot.to] ?: return@forEach
                val fade = 1f - (shown.tick - shot.tick) / 6f
                val start = place(from)
                var end = place(to)
                if (!shot.hit) end += Offset((from.y - to.y) * s * 0.08f + 16f, 22f)
                val beam = if (from.attacker == shown.playerAttacks) Republic.Blue else Republic.Red
                drawLine(beam.copy(alpha = fade.coerceIn(0f, 1f) * 0.85f), start, end, (if (from.squadron) 1f else 2f).dp.toPx(), StrokeCap.Round)
                if (shot.hit) {
                    if (shot.shield) drawCircle(Republic.Blue.copy(alpha = fade * 0.5f), shipLength(to) * s * 0.62f, end, style = Stroke(2.dp.toPx()))
                    else drawCircle(Republic.Amber.copy(alpha = fade * 0.8f), 4.dp.toPx() * (1.6f - fade), end)
                }
            }
            shown.units.filter { it.destroyed && !it.squadron }.forEach { wreck ->
                val at = place(wreck)
                repeat(5) { i -> drawCircle(Republic.Muted.copy(alpha = 0.4f), (2 + i % 3).dp.toPx(), at + Offset((i * 13 - 26) * 1.2f, (i * 29 % 23 - 11) * 1.4f)) }
            }
            units.forEach { unit ->
                val at = place(unit)
                val tint = when {
                    unit.attacker != shown.playerAttacks -> Republic.Red
                    unit.commanded -> Republic.Blue
                    else -> Republic.Mint
                }
                if (unit.squadron) wing(unit, at, tint, s) else {
                    if (unit.id in selected) drawCircle(Republic.Paper, shipLength(unit) * s * 0.7f, at, style = Stroke(1.5.dp.toPx()))
                    ship(unit, at, tint, s)
                    val width = maxOf(shipLength(unit) * s, 34.dp.toPx())
                    val top = at.y + shipLength(unit) * s * 0.5f + 8.dp.toPx()
                    for ((row, value) in listOf(unit.shieldPct to Republic.Blue, unit.hullPct to conditionColor(unit.hullPct)).withIndex()) {
                        val y = top + row * 5.dp.toPx()
                        drawRect(Republic.Oled.copy(alpha = 0.7f), Offset(at.x - width / 2, y), Size(width, 3.dp.toPx()))
                        drawRect(value.second, Offset(at.x - width / 2, y), Size(width * value.first / 100f, 3.dp.toPx()))
                    }
                    // Too tight for names: the list below carries them.
                    if (1_450 * s < 40.dp.toPx()) return@forEach
                    val name = text.measure(unit.name, TextStyle(color = Republic.Paper.copy(alpha = 0.85f), fontSize = 11.sp), maxLines = 1)
                    drawText(name, topLeft = Offset(at.x - name.size.width / 2, top + 11.dp.toPx()))
                }
            }
        }
    }
}

/** Battlefield units, drawn larger than the distances so that classes stay readable on a phone. */
private fun shipLength(unit: TacticalUnit): Float = when (unit.classId.value.removePrefix("hull.")) {
    "lucrehulk" -> 1_500f
    "providence" -> 1_400f
    "venator" -> 1_300f
    "recusant" -> 1_250f
    "munificent" -> 1_050f
    "acclamator" -> 1_000f
    "arquitens" -> 720f
    "pelta" -> 640f
    else -> 460f
}

/**
 * Schematic top views, own drawings. Nose at +1, stern at -1. They are command symbols, not class artwork:
 * the reviewed pictures remain in the ship files.
 */
private val outlines: Map<String, List<List<Pair<Float, Float>>>> = mapOf(
    "venator" to listOf(
        listOf(1f to 0f, 0.2f to 0.2f, -0.62f to 0.46f, -0.9f to 0.46f, -0.82f to 0.16f, -1f to 0.12f, -1f to -0.12f, -0.82f to -0.16f, -0.9f to -0.46f, -0.62f to -0.46f, 0.2f to -0.2f),
        listOf(-0.5f to 0.2f, -0.68f to 0.2f, -0.68f to 0.1f, -0.5f to 0.1f), listOf(-0.5f to -0.2f, -0.68f to -0.2f, -0.68f to -0.1f, -0.5f to -0.1f)),
    "acclamator" to listOf(listOf(1f to 0f, 0.5f to 0.14f, -0.5f to 0.52f, -0.85f to 0.5f, -0.75f to 0.2f, -1f to 0.16f, -1f to -0.16f, -0.75f to -0.2f, -0.85f to -0.5f, -0.5f to -0.52f, 0.5f to -0.14f),
        listOf(-0.45f to 0.09f, -0.72f to 0.09f, -0.72f to -0.09f, -0.45f to -0.09f)),
    "arquitens" to listOf(listOf(1f to 0.16f, 0.35f to 0.1f, 0.35f to -0.1f, 1f to -0.16f, 0.1f to -0.34f, -0.8f to -0.4f, -1f to -0.16f, -1f to 0.16f, -0.8f to 0.4f, 0.1f to 0.34f)),
    "pelta" to listOf(listOf(1f to 0.1f, 0.5f to 0.24f, -0.3f to 0.26f, -0.5f to 0.48f, -1f to 0.48f, -0.9f to 0.2f, -0.9f to -0.2f, -1f to -0.48f, -0.5f to -0.48f, -0.3f to -0.26f, 0.5f to -0.24f, 1f to -0.1f)),
    "consular" to listOf(listOf(1f to 0.12f, 0.72f to 0.2f, 0.6f to 0.08f, -0.4f to 0.1f, -0.6f to 0.34f, -1f to 0.34f, -1f to -0.34f, -0.6f to -0.34f, -0.4f to -0.1f, 0.6f to -0.08f, 0.72f to -0.2f, 1f to -0.12f)),
    "cr90" to listOf(listOf(1f to 0.2f, 0.66f to 0.24f, 0.52f to 0.08f, -0.5f to 0.1f, -0.62f to 0.46f, -1f to 0.46f, -1f to -0.46f, -0.62f to -0.46f, -0.5f to -0.1f, 0.52f to -0.08f, 0.66f to -0.24f, 1f to -0.2f)),
    "providence" to listOf(listOf(1f to 0f, 0.6f to 0.14f, -0.6f to 0.2f, -0.8f to 0.34f, -1f to 0.2f, -1f to -0.2f, -0.8f to -0.34f, -0.6f to -0.2f, 0.6f to -0.14f), listOf(-0.55f to 0.06f, -0.85f to 0.06f, -0.85f to -0.06f, -0.55f to -0.06f)),
    "munificent" to listOf(listOf(1f to 0.06f, 0.55f to 0.2f, 0.1f to 0.1f, -0.2f to 0.1f, -0.35f to 0.3f, -1f to 0.22f, -1f to -0.22f, -0.35f to -0.3f, -0.2f to -0.1f, 0.1f to -0.1f, 0.55f to -0.2f, 1f to -0.06f)),
    "recusant" to listOf(listOf(1f to 0.04f, 0.4f to 0.08f, 0f to 0.24f, -0.15f to 0.08f, -0.55f to 0.1f, -0.7f to 0.34f, -1f to 0.28f, -1f to -0.12f, -0.55f to -0.12f, 0.2f to -0.16f, 1f to -0.04f)),
)

private fun DrawScope.ship(unit: TacticalUnit, at: Offset, tint: Color, s: Float) {
    val half = shipLength(unit) * s / 2
    val key = unit.classId.value.removePrefix("hull.")
    withTransform({
        translate(at.x, at.y)
        rotate(Math.toDegrees(kotlin.math.atan2(unit.headingY.toDouble(), unit.headingX.toDouble())).toFloat(), Offset.Zero)
    }) {
        val fill = lerp(Republic.Elevated, tint, 0.28f)
        if (key == "lucrehulk") {
            // An open ring around a core sphere.
            drawArc(fill, 24f, 312f, false, Offset(-half, -half), Size(half * 2, half * 2), style = Stroke(half * 0.42f))
            drawArc(tint, 24f, 312f, false, Offset(-half, -half), Size(half * 2, half * 2), style = Stroke(1.dp.toPx()))
            drawCircle(fill, half * 0.3f, Offset.Zero)
            drawCircle(tint, half * 0.3f, Offset.Zero, style = Stroke(1.dp.toPx()))
            return@withTransform
        }
        val shapes = outlines[key] ?: outlines.getValue("consular")
        shapes.forEachIndexed { index, points ->
            val path = Path().apply { points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * half, y * half) else lineTo(x * half, y * half) }; close() }
            drawPath(path, if (index == 0) fill else tint.copy(alpha = 0.55f))
            drawPath(path, tint, style = Stroke(1.2.dp.toPx(), join = StrokeJoin.Round))
        }
        drawLine(tint.copy(alpha = 0.8f), Offset(-half, -half * 0.08f), Offset(-half, half * 0.08f), 2.5.dp.toPx())
    }
}

/** One marker per squadron with as many dots as a quarter of its craft. */
private fun DrawScope.wing(unit: TacticalUnit, at: Offset, tint: Color, s: Float) {
    val craft = ((unit.hull + 29) / 30 + 3) / 4
    val r = maxOf(150f * s, 3.dp.toPx())
    withTransform({
        translate(at.x, at.y)
        rotate(Math.toDegrees(kotlin.math.atan2(unit.headingY.toDouble(), unit.headingX.toDouble())).toFloat(), Offset.Zero)
    }) {
        repeat(craft.coerceIn(1, 5)) { i ->
            val x = -i * r * 0.9f
            val y = (if (i % 2 == 0) 1 else -1) * ((i + 1) / 2) * r * 0.8f
            drawPath(Path().apply { moveTo(x + r * 0.6f, y); lineTo(x - r * 0.4f, y + r * 0.4f); lineTo(x - r * 0.4f, y - r * 0.4f); close() }, tint)
        }
    }
}

package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.battle.*
import ascendancy.designsystem.Republic
import ascendancy.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** What the player did to the view. Null camera: the whole map fits by itself. */
internal class GroundView {
    var camera by mutableStateOf<GroundCamera?>(null)
    var busy by mutableStateOf(false)
    var area by mutableStateOf(Size.Zero)
    private val frames = FrameMeter()
    var meter by mutableStateOf<String?>(null)
        private set

    fun frame(nanos: Long, squads: Int, shots: Int) { if (frames.add(nanos)) meter = frames.text(squads, shots) }
    fun stopMeter() { meter = null; frames.clear() }
    fun current(flip: Boolean, top: Float, bottom: Float): GroundCamera =
        camera?.copy(width = area.width, height = area.height, top = top, bottom = bottom, flip = flip) ?: GroundCamera.fit(area.width, area.height, top, bottom, flip)
    fun reset() { camera = null }
    fun focus(flip: Boolean, top: Float, bottom: Float, poses: List<GroundPose>) {
        if (poses.isEmpty() || area == Size.Zero) return
        val fit = GroundCamera.fit(area.width, area.height, top, bottom, flip)
        camera = fit.copy(scale = maxOf(fit.scale * 1.8f, current(flip, top, bottom).scale), centerX = poses.map { it.x }.average().toFloat(), centerY = poses.map { it.y }.average().toFloat())
    }
}

internal data class GroundLayers(val ranges: Boolean = false, val terrain: Boolean = false, val meter: Boolean = false)

private val Flash = Color(0xFFFFD9A0)
private val Dust = Color(0xFF8E8577)

@Composable
internal fun GroundField(
    session: GroundSession, timeline: GroundTimeline, view: GroundView, selected: Set<String>, speed: Int, quality: BattleQuality,
    top: Float, bottom: Float, modifier: Modifier, republic: Boolean, shown: (GroundSession) -> Unit, layers: GroundLayers,
    onHold: (GroundSquad) -> Unit, sound: (Cue, Float, Float) -> Unit, guard: QualityGuard? = null, onTap: (Int, Int, GroundSquad?) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val show by rememberUpdatedState(shown)
    val state by rememberUpdatedState(session)
    val bars by rememberUpdatedState(top to bottom)
    val measure by rememberUpdatedState(layers.meter)
    val hear by rememberUpdatedState(sound)
    val pace by rememberUpdatedState(guard)
    val level by rememberUpdatedState(quality)
    val flip = !session.playerAttacks
    // Read only while drawing. A shot on its way redraws the canvas and recomposes nothing.
    val frame = remember(session.operationId) { mutableLongStateOf(0L) }
    val running = speed > 0 || session.finished
    LaunchedEffect(session, running) {
        timeline.push(session)
        frame.longValue++
        if (!running) show(timeline.shown.copy(squads = withOrders(timeline.shown, session)))
    }
    LaunchedEffect(session.operationId, running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            if (measure) view.frame(now - last, state.squads.count { it.active }, timeline.shots.size)
            pace?.let { it.frame(now - last, level.ordinal + it.steps) }
            timeline.advance(((now - last) / 1e9f).coerceAtMost(0.1f) * GroundSession.TICKS_PER_SECOND * speed.coerceAtLeast(1))
            last = now
            if (timeline.cues.isNotEmpty()) {
                if (view.area != Size.Zero) {
                    val camera = view.current(flip, bars.first, bars.second)
                    for (cue in timeline.cues) {
                        val x = camera.screenX(cue.x) / view.area.width; val y = camera.screenY(cue.y) / view.area.height
                        val off = maxOf(maxOf(-x, x - 1f), maxOf(-y, y - 1f), 0f)
                        hear(cue, x * 2f - 1f, (1f - off * 1.4f).coerceIn(0.12f, 1f))
                    }
                }
                timeline.cues.clear()
            }
            frame.longValue++
            view.busy = state.finished && timeline.draining
            show(timeline.shown)
            if (state.finished && !timeline.draining) break
        }
        view.busy = false
    }
    // The ground is painted once and then only moved. Finer where the device has room for it.
    val tile = when (quality) { BattleQuality.LOW -> 24; BattleQuality.MEDIUM -> 40; BattleQuality.HIGH -> 56 }
    var map by remember(session.operationId) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(session.operationId, tile) { map = withContext(Dispatchers.Default) { GroundMapImage.render(session, tile) } }
    val text = rememberTextMeasurer(cacheSize = 32)
    val own = session.squads.filter { it.attacker == session.playerAttacks && it.active }
    val label = "Gefechtskarte Boden. ${own.size} eigene Trupps auf dem Feld, ${session.visible.size} Gegner in Sicht. " +
        session.points.joinToString { "${it.name}: ${holder(it, session.playerAttacks)}" }

    Canvas(
        modifier.testTag("ground_field").onSizeChanged { view.area = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = label }
            .pointerInput(session.operationId) {
                detectTransformGestures { centroid, drag, change, _ ->
                    if (view.area == Size.Zero) return@detectTransformGestures
                    val fit = GroundCamera.fit(view.area.width, view.area.height, bars.first, bars.second, flip).scale
                    val moved = view.current(flip, bars.first, bars.second).dragged(drag.x, drag.y)
                    view.camera = if (change == 1f) moved else moved.zoomed(change, centroid.x, centroid.y, fit * 0.8f, fit * 5f)
                }
            }
            .pointerInput(session.operationId) {
                fun under(touch: Offset): GroundSquad? {
                    if (view.area == Size.Zero) return null
                    val camera = view.current(flip, bars.first, bars.second)
                    val reach = maxOf(24.dp.toPx(), 70f * camera.scale)
                    return timeline.poses().map { it to hypot(camera.screenX(it.x) - touch.x, camera.screenY(it.y) - touch.y) }.filter { it.second < reach }.minByOrNull { it.second }?.first?.squad
                }
                detectTapGestures(onLongPress = { touch -> under(touch)?.let(hold) }) { touch ->
                    if (view.area == Size.Zero) return@detectTapGestures
                    val (x, y) = view.current(flip, bars.first, bars.second).world(touch.x, touch.y)
                    tap(x.toInt(), y.toInt(), under(touch))
                }
            },
    ) {
        frame.longValue
        if (view.area == Size.Zero) return@Canvas
        val camera = view.current(flip, top, bottom)
        val px = 1.dp.toPx()
        val clock = timeline.clock
        val now = timeline.shown
        fun place(x: Float, y: Float) = Offset(camera.screenX(x), camera.screenY(y))
        fun place(x: Int, y: Int) = place(x.toFloat(), y.toFloat())
        val s = camera.scale
        val poses = timeline.poses()
        fun tone(attacker: Boolean) = if ((attacker == session.playerAttacks) == republic) Color(0xFF6FB6FF) else Color(0xFFFF5B4A)
        clipRect {
            map?.let { picture ->
                val size = Size(GroundCamera.WIDTH * s, GroundCamera.HEIGHT * s)
                val corner = Offset(minOf(camera.screenX(0f), camera.screenX(GroundCamera.WIDTH)), minOf(camera.screenY(0f), camera.screenY(GroundCamera.HEIGHT)))
                rotate(if (flip) 180f else 0f, corner + Offset(size.width / 2, size.height / 2)) {
                    drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset(corner.x.toInt(), corner.y.toInt()), IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
                }
                drawRect(Republic.Line.copy(alpha = 0.7f), corner, size, style = Stroke(px))
            }
            if (layers.terrain) for (y in 0 until GroundSession.HEIGHT) for (x in 0 until GroundSession.WIDTH) {
                val cover = session.terrain(x, y).cover
                if (cover > 0) { val a = place(x * 100f, y * 100f); val b = place(x * 100f + 100f, y * 100f + 100f)
                    drawRect(Republic.Mint.copy(alpha = cover / 180f), Offset(minOf(a.x, b.x), minOf(a.y, b.y)), Size(100 * s, 100 * s)) }
            }
            for (scar in timeline.scars) {
                val at = place(scar.x, scar.y)
                drawCircle(Color.Black.copy(alpha = 0.34f), scar.size * s * 0.7f, at)
                if (scar.wreck) { rotate(scar.x % 360, at) { drawRoundRect(Color(0xFF14100E), at - Offset(scar.size * s * 0.5f, scar.size * s * 0.34f), Size(scar.size * s, scar.size * s * 0.68f), CornerRadius(4 * px)) }
                    if (quality != BattleQuality.LOW) smoke(at, scar.size * s, clock - scar.tick, scar.x.toInt()) }
            }
            for (point in now.points) marker(point, place(point.x, point.y), GroundSession.REACH * s, session.playerAttacks, px)

            // Orders lie under the troops.
            for (pose in poses) if (pose.squad.id in selected) {
                val squad = state.squadsById[pose.squad.id] ?: pose.squad
                val at = place(pose.x, pose.y)
                if (layers.ranges) {
                    val profile = SquadCatalog.of(squad.type)
                    drawCircle(Republic.Amber.copy(alpha = 0.55f), profile.range * 100 * s, at, style = Stroke(px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * px, 5 * px))))
                    drawCircle(Republic.Paper.copy(alpha = 0.2f), profile.sight * 100 * s, at, style = Stroke(px))
                }
                when (squad.order) {
                    SquadOrder.MOVE -> { val goal = place(squad.goalX, squad.goalY)
                        drawLine(Republic.Mint.copy(alpha = 0.5f), at, goal, px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * px, 5 * px)))
                        drawCircle(Republic.Mint, 4 * px, goal, style = Stroke(1.5f * px)) }
                    SquadOrder.ATTACK -> poses.find { it.squad.id == squad.target }?.let { target ->
                        val goal = place(target.x, target.y)
                        drawLine(Republic.Red.copy(alpha = 0.5f), at, goal, px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5 * px, 5 * px)))
                        drawCircle(Republic.Red, 16 * px, goal, style = Stroke(1.5f * px)) }
                    else -> Unit
                }
            }
            poses.sortedBy { SquadCatalog.of(it.squad.type).vehicle }.forEach { pose ->
                val at = place(pose.x, pose.y)
                if (at.x < -60 * px || at.y < -60 * px || at.x > size.width + 60 * px || at.y > size.height + 60 * px) return@forEach
                troops(pose, at, camera.heading(pose.heading), s, px, pose.squad.attacker == session.playerAttacks, pose.squad.id in selected, clock, quality)
            }
            for (shot in timeline.shots) {
                val span = (shot.arrival - shot.launched).coerceAtLeast(1)
                val part = (clock - shot.launched) / span
                if (part < 0f || part > 1f) continue
                val from = place(shot.x, shot.y); val to = place(shot.toX, shot.toY)
                val length = (if (shot.heavy) 15 else 10) * px / hypot(to.x - from.x, to.y - from.y).coerceAtLeast(1f)
                val head = lerp(from, to, part); val tail = lerp(from, to, (part - length).coerceAtLeast(0f))
                val color = tone(shot.attacker)
                if (quality != BattleQuality.LOW) drawLine(color.copy(alpha = 0.35f), tail, head, (if (shot.heavy) 7f else 4.5f) * px, StrokeCap.Round, blendMode = BlendMode.Plus)
                drawLine(color, tail, head, (if (shot.heavy) 3f else 1.75f) * px, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.85f), lerp(tail, head, 0.4f), head, (if (shot.heavy) 1.25f else 0.75f) * px, StrokeCap.Round)
                if (quality != BattleQuality.LOW && part < 0.18f) drawCircle(color.copy(alpha = 0.5f), (if (shot.heavy) 7f else 3.5f) * px, from, blendMode = BlendMode.Plus)
            }
            for (hit in timeline.hits) {
                val age = (clock - hit.tick) / GroundTimeline.HIT_TICKS
                if (age < 0f || age > 1f) continue
                impact(hit, place(hit.x, hit.y), age, px, quality)
            }
            for (point in now.points) {
                val at = place(point.x, point.y)
                val size = text.measure(point.name, TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Republic.Paper))
                val corner = Offset((at.x - size.size.width / 2f).coerceIn(4 * px, maxOf(4 * px, this.size.width - size.size.width - 4 * px)), at.y - 30 * px - size.size.height)
                drawRoundRect(Republic.Oled.copy(alpha = 0.62f), corner - Offset(5 * px, 2 * px), Size(size.size.width + 10 * px, size.size.height + 4 * px), CornerRadius(4 * px))
                drawText(size, topLeft = corner)
            }
        }
    }
}

/** Orders given during a pause show at once, the rest of the picture stays at its step. */
private fun withOrders(shown: GroundSession, latest: GroundSession) = shown.squads.map { s -> latest.squadsById[s.id]?.let { s.copy(order = it.order, goalX = it.goalX, goalY = it.goalY, target = it.target) } ?: s }

internal fun holder(point: GroundPoint, playerAttacks: Boolean) = when {
    point.kind == GroundPointKind.ZONE -> "Zone"
    point.contested -> "umkämpft"
    point.attackers -> if (playerAttacks) "in eigener Hand" else "in gegnerischer Hand"
    point.defenders -> if (playerAttacks) "in gegnerischer Hand" else "in eigener Hand"
    else -> "wird eingenommen"
}

private fun lerp(a: Offset, b: Offset, part: Float) = Offset(a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part)

/** A position: ring for its reach, arc for how far it has been taken, flag in the middle. */
private fun DrawScope.marker(point: GroundPoint, at: Offset, reach: Float, playerAttacks: Boolean, px: Float) {
    val zone = point.kind == GroundPointKind.ZONE
    val mine = if (playerAttacks) point.hold else -point.hold
    val color = if (zone) Republic.Mint else if (point.contested) Republic.Amber else if (mine > 0) Republic.Blue else Republic.Red
    drawCircle(color.copy(alpha = 0.10f), reach, at)
    drawCircle(color.copy(alpha = 0.45f), reach, at, style = Stroke(px, pathEffect = if (zone) PathEffect.dashPathEffect(floatArrayOf(7 * px, 5 * px)) else null))
    if (!zone) drawArc(color, -90f, 360f * kotlin.math.abs(point.hold) / 1_000f, false, at - Offset(reach, reach), Size(reach * 2, reach * 2), style = Stroke(2.5f * px, cap = StrokeCap.Round))
    val pole = at - Offset(0f, 20 * px)
    drawLine(Republic.Paper, at + Offset(0f, 2 * px), pole, 1.75f * px, StrokeCap.Round)
    val flag = Path().apply {
        when (point.kind) {
            GroundPointKind.ZONE -> { moveTo(pole.x, pole.y); lineTo(pole.x + 12 * px, pole.y + 1 * px); lineTo(pole.x + 6 * px, pole.y + 5 * px); lineTo(pole.x + 12 * px, pole.y + 9 * px); lineTo(pole.x, pole.y + 9 * px) }
            else -> { moveTo(pole.x, pole.y); lineTo(pole.x + 14 * px, pole.y + 4.5f * px); lineTo(pole.x, pole.y + 9 * px) }
        }
        close()
    }
    drawPath(flag, color)
}

/**
 * Troops as own, general signs for their kind, seen from above: points for soldiers in file, a hull with a barrel for vehicles. The number
 * of points follows the strength. No uniform and no vehicle of a film is drawn here, see docs/V0.3.6_EXPANDED_ASSET_AUDIT.md.
 */
private fun DrawScope.troops(pose: GroundPose, at: Offset, heading: Float, scale: Float, px: Float, mine: Boolean, chosen: Boolean, clock: Float, quality: BattleQuality) {
    val squad = pose.squad
    val profile = SquadCatalog.of(squad.type)
    val tint = if (!mine) Republic.Red else if (squad.commanded) Republic.Blue else Republic.Mint
    val body = if (mine) Color(0xFFDCE9F7) else Color(0xFFF2C9BD)
    // Never smaller than a fingertip can tell apart, and growing with the map.
    val unit = maxOf(scale * 100f, 17 * px)
    if (chosen) {
        drawCircle(Republic.Paper.copy(alpha = 0.13f), unit * 0.82f, at)
        drawCircle(Republic.Paper, unit * 0.82f, at, style = Stroke(1.75f * px))
    }
    rotate(heading, at) {
        if (profile.vehicle) {
            val l = unit * 0.62f; val w = unit * 0.38f
            drawRoundRect(Color.Black.copy(alpha = 0.4f), at - Offset(l - 2 * px, w - 3 * px), Size(l * 2, w * 2), CornerRadius(w * 0.4f))
            drawRoundRect(tint.copy(alpha = 1f).darker(0.42f), at - Offset(l, w), Size(l * 2, w * 2), CornerRadius(w * 0.4f))
            drawRoundRect(tint, at - Offset(l, w), Size(l * 2, w * 2), CornerRadius(w * 0.4f), style = Stroke(1.5f * px))
            for (side in intArrayOf(-1, 1)) drawLine(Color.Black.copy(alpha = 0.55f), at + Offset(-l * 0.8f, side * w * 0.86f), at + Offset(l * 0.8f, side * w * 0.86f), w * 0.24f, StrokeCap.Round)
            drawLine(body, at, at + Offset(l * 1.35f, 0f), w * 0.2f, StrokeCap.Round)
            drawCircle(body, w * 0.46f, at); drawCircle(tint.darker(0.5f), w * 0.26f, at)
        } else {
            val (rows, files) = when (profile.kind) { SquadClass.RECON -> 2 to 2; SquadClass.SHIELDED -> 1 to 3; SquadClass.HEAVY -> 2 to 3; else -> 3 to 3 }
            val count = rows * files
            val standing = ((count * squad.percent + 99) / 100).coerceIn(1, count)
            val r = unit * when (profile.kind) { SquadClass.HEAVY -> 0.135f; SquadClass.SHIELDED -> 0.15f; SquadClass.RECON -> 0.12f; else -> 0.095f }
            repeat(standing) { i ->
                val row = i / files; val file = i % files
                // Marching file with a small sway, so that a moving squad is recognized at once.
                val sway = if (pose.walking && quality != BattleQuality.LOW) sin(clock * 1.9f + i * 1.7f) * unit * 0.035f else 0f
                val spot = at + Offset(((rows - 1) / 2f - row) * unit * 0.3f + sway, (file - (files - 1) / 2f) * unit * 0.3f + if (row % 2 == 1) unit * 0.05f else 0f)
                drawCircle(Color.Black.copy(alpha = 0.45f), r * 1.1f, spot + Offset(px, 1.5f * px))
                if (profile.kind == SquadClass.HEAVY) drawRect(tint, spot - Offset(r, r), Size(r * 2, r * 2)) else drawCircle(tint, r, spot)
                drawCircle(body, r * 0.55f, spot)
                drawLine(body.copy(alpha = 0.9f), spot, spot + Offset(r * 1.9f, r * 0.5f), maxOf(0.75f * px, r * 0.3f), StrokeCap.Round)
            }
            if (profile.kind == SquadClass.RECON) { val tip = at + Offset(unit * 0.52f, 0f)
                drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(tip.x - unit * 0.16f, tip.y - unit * 0.13f); lineTo(tip.x - unit * 0.16f, tip.y + unit * 0.13f); close() }, tint) }
        }
    }
    if (squad.shield > 0) drawCircle(Color(0xFF9FD4FF).copy(alpha = 0.25f + 0.45f * squad.shield / squad.shieldMax.coerceAtLeast(1)), unit * 0.62f, at, style = Stroke(1.75f * px))
    // Strength below the sign. What needs attention stands above it.
    val wide = unit * 0.95f; val bar = at + Offset(-wide / 2, unit * 0.66f)
    drawRect(Republic.Oled.copy(alpha = 0.75f), bar - Offset(px, px), Size(wide + 2 * px, 4.5f * px))
    drawRect(if (squad.percent > 60) Republic.Mint else if (squad.percent > 30) Republic.Amber else Republic.Red, bar, Size(wide * squad.percent / 100f, 2.5f * px))
    val head = at - Offset(0f, unit * 0.72f)
    if (squad.shaken) { for (i in 0..1) drawPath(Path().apply { val y = head.y - 5 * px + i * 5 * px; moveTo(head.x - 5 * px, y); lineTo(head.x, y + 4 * px); lineTo(head.x + 5 * px, y) }, Republic.Amber, style = Stroke(1.75f * px, cap = StrokeCap.Round)) }
    else if (squad.escort) { drawCircle(Republic.Oled, 7 * px, head); drawCircle(Republic.Mint, 7 * px, head, style = Stroke(1.5f * px)); drawCircle(Republic.Mint, 2.2f * px, head - Offset(0f, 2 * px)); drawArc(Republic.Mint, 180f, 180f, true, head + Offset(-3.5f * px, 0.5f * px), Size(7 * px, 6 * px)) }
    else if (mine && squad.rounds * 100 < squad.roundsMax * 15) for (i in -1..1) drawRoundRect(Republic.Amber, head + Offset(i * 4 * px - px, -3 * px), Size(2 * px, 7 * px), CornerRadius(px))
}

private fun Color.darker(part: Float) = Color(red * part, green * part, blue * part, alpha)

private fun DrawScope.impact(hit: GroundHit, at: Offset, age: Float, px: Float, quality: BattleQuality) {
    val big = if (hit.heavy) 2.1f else 1f
    when (hit.kind) {
        GroundHitKind.SHIELD -> drawCircle(Color(0xFF9FD4FF).copy(alpha = (1 - age) * 0.8f), (9 + 5 * age) * px * big, at, style = Stroke((2.5f - 2 * age) * px))
        GroundHitKind.MISS, GroundHitKind.LOST -> if (quality != BattleQuality.LOW || hit.heavy) drawCircle(Dust.copy(alpha = (1 - age) * 0.4f), (2.5f + 8 * age) * px * big, at)
        GroundHitKind.HIT -> {
            if (age < 0.45f) drawCircle(Flash.copy(alpha = 1 - age / 0.45f), (5 - 5 * age) * px * big, at, blendMode = BlendMode.Plus)
            if (hit.heavy && age < 0.7f) drawCircle(Color(0xFFFF9A3C).copy(alpha = (0.7f - age)), (6 + 22 * age) * px, at, style = Stroke((3 - 3.5f * age).coerceAtLeast(0.5f) * px), blendMode = BlendMode.Plus)
            if (quality == BattleQuality.HIGH) for (i in 0 until if (hit.heavy) 7 else 4) {
                val angle = (hit.x * 13 + hit.y * 7 + i * 97) % 360 * Math.PI.toFloat() / 180; val far = (3 + age * 15) * px * big * (0.6f + i % 3 * 0.25f)
                drawCircle(Flash.copy(alpha = (1 - age) * 0.8f), (1.4f - age) .coerceAtLeast(0.3f) * px, at + Offset(cos(angle) * far, sin(angle) * far))
            }
            if (quality != BattleQuality.LOW) drawCircle(Dust.copy(alpha = (1 - age) * 0.28f), (4 + 10 * age) * px * big, at)
        }
    }
}

private fun DrawScope.smoke(at: Offset, size: Float, since: Float, seed: Int) {
    if (since < 0) return
    val fade = (1 - since / 900f).coerceIn(0.25f, 1f)
    if (since < 8f) drawCircle(Color(0xFFFFB45A).copy(alpha = 1 - since / 8f), size * (0.5f + since / 8f), at, blendMode = BlendMode.Plus)
    repeat(4) { i ->
        val part = ((since * 0.02f + i * 0.25f + seed % 7 * 0.03f) % 1f)
        drawCircle(Color(0xFF2A2725).copy(alpha = (1 - part) * 0.5f * fade), size * (0.25f + part * 0.5f), at + Offset(part * size * 0.9f + sin(part * 5 + i) * size * 0.1f, -part * size * 1.5f))
    }
}

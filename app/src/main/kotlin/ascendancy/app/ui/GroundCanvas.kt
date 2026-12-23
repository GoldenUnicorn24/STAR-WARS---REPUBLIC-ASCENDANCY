package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import kotlin.math.hypot

/** What the player did to the view. Null camera: the whole map fits by itself. */
internal class GroundView {
    var camera by mutableStateOf<GroundCamera?>(null)
    var busy by mutableStateOf(false)
    var area by mutableStateOf(Size.Zero)
    /** As in space: it follows by itself, until a finger moves it. */
    var follow by mutableStateOf(false)
    var hands by mutableStateOf(false); private set
    private val guide = CameraGuide()
    private val frames = FrameMeter()
    var meter by mutableStateOf<String?>(null)
        private set

    fun frame(nanos: Long, squads: Int, shots: Int) { if (frames.add(nanos)) meter = frames.text(squads, shots) }
    fun stopMeter() { meter = null; frames.clear() }
    fun current(flip: Boolean, top: Float, bottom: Float): GroundCamera =
        camera?.copy(width = area.width, height = area.height, top = top, bottom = bottom, flip = flip) ?: GroundCamera.fit(area.width, area.height, top, bottom, flip)
    fun reset() { camera = null; hands = false; guide.clear() }
    fun moveBy(next: GroundCamera) { hands = true; camera = next }
    /** The chosen squads, otherwise whoever fires or is under fire, otherwise all of one's own. Only what the own side can see. */
    fun guide(session: GroundSession, timeline: GroundTimeline, chosen: Set<String>, flip: Boolean, top: Float, bottom: Float, seconds: Float) {
        if (!follow || hands || area == Size.Zero || session.finished) return
        val poses = timeline.poses().filter { it.squad.active && (it.squad.attacker == session.playerAttacks || it.squad.id in session.visible) }; val at = poses.associateBy { it.squad.id }
        val core = poses.filter { it.squad.id in chosen }.ifEmpty { poses.filter { it.squad.attacker == session.playerAttacks && it.squad.target in at } }.ifEmpty { poses.filter { it.squad.attacker == session.playerAttacks } }.ifEmpty { return }
        val points = (core + core.mapNotNull { at[it.squad.target] }).distinctBy { it.squad.id }
        val fit = GroundCamera.fit(area.width, area.height, top, bottom, flip); val now = current(flip, top, bottom); val margin = 260f
        val wide = points.maxOf { it.x } - points.minOf { it.x } + margin * 2; val high = points.maxOf { it.y } - points.minOf { it.y } + margin * 2
        val scale = minOf(area.width / wide, (area.height - top - bottom).coerceAtLeast(1f) / high).coerceIn(fit.scale, fit.scale * 2.4f)
        val best = Sight(scale, (points.maxOf { it.x } + points.minOf { it.x }) / 2, (points.maxOf { it.y } + points.minOf { it.y }) / 2)
        val edge = 24f; val out = points.any { val x = now.screenX(it.x); val y = now.screenY(it.y); x < edge || x > area.width - edge || y < top + edge || y > area.height - bottom - edge }
        val next = guide.step(Sight(now.scale, now.centerX, now.centerY), best, out, seconds)
        if (next.scale != now.scale || next.x != now.centerX || next.y != now.centerY) camera = now.copy(scale = next.scale, centerX = next.x, centerY = next.y)
    }
    fun focus(flip: Boolean, top: Float, bottom: Float, poses: List<GroundPose>) {
        if (poses.isEmpty() || area == Size.Zero) return
        val fit = GroundCamera.fit(area.width, area.height, top, bottom, flip); hands = true
        camera = fit.copy(scale = maxOf(fit.scale * 1.8f, current(flip, top, bottom).scale), centerX = poses.map { it.x }.average().toFloat(), centerY = poses.map { it.y }.average().toFloat())
    }
}

internal data class GroundLayers(val ranges: Boolean = false, val terrain: Boolean = false, val meter: Boolean = false)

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
    val marked by rememberUpdatedState(selected)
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
            view.guide(state, timeline, marked, flip, bars.first, bars.second, ((now - last) / 1e9f).coerceAtMost(0.1f))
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
    val tile = when (quality) { BattleQuality.LOW -> 20; BattleQuality.MEDIUM -> 32; BattleQuality.HIGH -> 44 }
    var map by remember(session.operationId) { mutableStateOf<ImageBitmap?>(null) }
    // The country goes on beyond the field of the rules: the same ground, dark and out of focus. Nobody can go there.
    var around by remember(session.operationId, session.biome) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(session.operationId, session.biome, session.tiles, tile) {
        // First the rough field, which is what everybody looks at, then the country around it.
        if (map == null) map = aside(Dispatchers.Default) { GroundMapImage.render(session, GroundMapImage.FIRST) }
        if (around == null) around = aside(Dispatchers.Default) { GroundMapImage.surroundings(session) }
        map = aside(Dispatchers.Default) { GroundMapImage.render(session, tile) }
    }
    val vfx = BattleVfx.remembered()
    // Reviewed top views of troops are used as soon as they are delivered. Until then there are none and the drawn figures stand in.
    val sprites = rememberTacticalSprites(remember(session.operationId) { session.squads.map { it.type }.toSet() })
    val text = rememberTextMeasurer(cacheSize = 32)
    val own = session.squads.filter { it.attacker == session.playerAttacks && it.active }
    val label = "Gefechtskarte Boden. ${own.size} eigene Trupps auf dem Feld, ${session.visible.size} Gegner in Sicht. " +
        session.points.joinToString { "${it.name}: ${holder(it, session.playerAttacks)}" }

    Box(modifier) {
    val areas = session.points.map { ZoneArea(it.x, it.y, zoneColor(it, session.playerAttacks)) }
    GroundLand(view, flip, top, bottom, map, around, session.biome, session.takeIf { layers.terrain }, remember(areas) { areas })
    Canvas(
        Modifier.fillMaxSize().testTag("ground_field").onSizeChanged { view.area = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = label }
            .pointerInput(session.operationId) {
                detectTransformGestures { centroid, drag, change, _ ->
                    if (view.area == Size.Zero) return@detectTransformGestures
                    val fit = GroundCamera.fit(view.area.width, view.area.height, bars.first, bars.second, flip).scale
                    val moved = view.current(flip, bars.first, bars.second).dragged(drag.x, drag.y)
                    view.moveBy(if (change == 1f) moved else moved.zoomed(change, centroid.x, centroid.y, fit * 0.8f, fit * 5f))
                }
            }
            .pointerInput(session.operationId) {
                fun under(touch: Offset): GroundSquad? {
                    if (view.area == Size.Zero) return null
                    val camera = view.current(flip, bars.first, bars.second)
                    val reach = maxOf(24.dp.toPx(), 70f * camera.scale)
                    return timeline.stands().map { it to hypot(camera.screenX(it.x) - touch.x, camera.screenY(it.y) - touch.y) }.filter { it.second < reach }.minByOrNull { it.second }?.first?.squad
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
        val poses = timeline.stands()
        // Fewer marks when the whole field is in view, all of them close up.
        val near = s * 125f > 25 * px
        clipRect {
            for (scar in timeline.scars) crater(vfx, scar, place(scar.x, scar.y), s, clock, px, quality)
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
                val aim = pose.squad.target?.let { id -> poses.find { it.squad.id == id } }?.let { foe -> val to = place(foe.x, foe.y); Math.toDegrees(kotlin.math.atan2(to.y - at.y, to.x - at.x).toDouble()).toFloat() }
                troops(pose, at, camera.heading(pose.heading), aim, s, px, pose.squad.attacker == session.playerAttacks, pose.squad.id in selected, clock, quality, sprites[pose.squad.type], near)
            }
            for (shot in timeline.shots) {
                val span = (shot.arrival - shot.launched).coerceAtLeast(1)
                val part = (clock - shot.launched) / span
                if (part < 0f || part > 1f) continue
                groundBolt(vfx, shot, part, place(shot.x, shot.y), place(shot.toX, shot.toY), if ((shot.attacker == session.playerAttacks) == republic) BoltTone.BLUE else BoltTone.RED, px, quality)
            }
            for (hit in timeline.hits) {
                val age = (clock - hit.tick) / GroundTimeline.HIT_TICKS
                if (age < 0f || age > 1f) continue
                impact(vfx, hit, place(hit.x, hit.y), age, px, quality)
            }
            for (point in now.points) {
                val at = place(point.x, point.y)
                val size = text.measure(point.name, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Republic.Paper))
                val corner = Offset((at.x - size.size.width / 2f).coerceIn(4 * px, maxOf(4 * px, this.size.width - size.size.width - 4 * px)), at.y - 30 * px - size.size.height)
                drawRoundRect(Republic.Oled.copy(alpha = 0.62f), corner - Offset(5 * px, 2 * px), Size(size.size.width + 10 * px, size.size.height + 4 * px), CornerRadius(4 * px))
                drawText(size, topLeft = corner)
            }
        }
    }
    }
}

/**
 * Land and surroundings in a layer of their own. It takes only what changes when the view moves: anything that changes with the battle would
 * have it painted again for every step of the fight.
 */
@Composable
private fun GroundLand(view: GroundView, flip: Boolean, top: Float, bottom: Float, map: ImageBitmap?, around: ImageBitmap?, biome: ascendancy.model.Biome, cover: GroundSession?, areas: List<ZoneArea>) {
    val ground = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; clip = true }
    Canvas(ground) {
        if (view.area == Size.Zero) return@Canvas
        val camera = view.current(flip, top, bottom); val s = camera.scale; val px = 1.dp.toPx()
        fun place(x: Float, y: Float) = Offset(camera.screenX(x), camera.screenY(y))
        // Until the pictures are painted the field has the colour of its ground and is never black.
        if (around == null) drawRect(Color(GroundMapImage.tone(biome)))
        around?.let { picture ->
            val wide = GroundCamera.WIDTH * s * GroundMapImage.BEYOND; val high = GroundCamera.HEIGHT * s * GroundMapImage.BEYOND
            val middle = place(GroundCamera.WIDTH / 2, GroundCamera.HEIGHT / 2)
            rotate(if (flip) 180f else 0f, middle) { drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset((middle.x - wide / 2).toInt(), (middle.y - high / 2).toInt()), IntSize(wide.toInt(), high.toInt()), filterQuality = FilterQuality.Low) }
        }
        map?.let { picture ->
            val size = Size(GroundCamera.WIDTH * s, GroundCamera.HEIGHT * s)
            val corner = Offset(minOf(camera.screenX(0f), camera.screenX(GroundCamera.WIDTH)), minOf(camera.screenY(0f), camera.screenY(GroundCamera.HEIGHT)))
            rotate(if (flip) 180f else 0f, corner + Offset(size.width / 2, size.height / 2)) {
                drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset(corner.x.toInt(), corner.y.toInt()), IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
            }
            drawRect(Republic.Paper.copy(alpha = 0.22f), corner, size, style = Stroke(px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(9 * px, 7 * px))))
        }
        if (cover != null) for (y in 0 until GroundSession.HEIGHT) for (x in 0 until GroundSession.WIDTH) {
            val value = cover.terrain(x, y).cover
            if (value > 0) { val a = place(x * 100f, y * 100f); val b = place(x * 100f + 100f, y * 100f + 100f)
                drawRect(Republic.Mint.copy(alpha = value / 180f), Offset(minOf(a.x, b.x), minOf(a.y, b.y)), Size(100 * s, 100 * s)) }
        }
        for (area in areas) { val at = place(area.x.toFloat(), area.y.toFloat()); val reach = GroundSession.REACH * s; val color = area.color
            drawCircle(color.copy(alpha = 0.07f), reach, at)
            drawCircle(color.copy(alpha = 0.10f), reach * 0.96f, at, style = Stroke(reach * 0.08f))
            drawCircle(color.copy(alpha = 0.30f), reach, at, style = Stroke(px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * px, 5 * px)))) }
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

/** Reach of a position on the ground. It only changes when the position changes hands. */
private data class ZoneArea(val x: Int, val y: Int, val color: Color)
private fun zoneColor(point: GroundPoint, playerAttacks: Boolean): Color { val mine = if (playerAttacks) point.hold else -point.hold
    return if (point.kind == GroundPointKind.ZONE) Republic.Mint else if (point.contested) Republic.Amber else if (mine > 0) Republic.Navy else Republic.Red }

/** A position: ring for its reach, arc for how far it has been taken, flag in the middle. */
private fun DrawScope.marker(point: GroundPoint, at: Offset, reach: Float, playerAttacks: Boolean, px: Float) {
    val zone = point.kind == GroundPointKind.ZONE
    val color = zoneColor(point, playerAttacks)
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

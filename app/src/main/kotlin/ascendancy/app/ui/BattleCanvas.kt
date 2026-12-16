package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.battle.*
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.TacticalEngine
import kotlin.math.hypot
import kotlin.math.sin

/** What the player did to the view. Null camera: the whole battle fits by itself. */
internal class BattleView {
    var camera by mutableStateOf<BattleCamera?>(null)
    var busy by mutableStateOf(false)
    var area by mutableStateOf(Size.Zero)
    private var base: BattleCamera? = null
    private val frames = FrameMeter()
    var meter by mutableStateOf<String?>(null)
        private set

    fun frame(nanos: Long, session: TacticalSession, flights: Int) {
        if (frames.add(nanos)) meter = frames.text(session.units.count { it.active }, flights)
    }

    fun stopMeter() { meter = null; frames.clear() }

    /** The view currently in use. Derived from the size of the free area, never stored with stale bars. */
    fun current(session: TacticalSession, top: Float, bottom: Float): BattleCamera {
        val fitted = base?.takeIf { it.width == area.width && it.height == area.height && it.top == top && it.bottom == bottom } ?: run {
            val units = session.units.filter { !it.destroyed && !it.squadron }
            BattleCamera.fit(area.width, area.height, top, bottom, session.playerAttacks, units.map { it.x.coerceIn(0, session.width).toFloat() to it.y.toFloat() }
                .ifEmpty { listOf(0f to 0f, session.width.toFloat() to session.height.toFloat()) }, MARGIN, area.width / 5_500f).also { base = it }
        }
        return camera?.copy(width = area.width, height = area.height, top = top, bottom = bottom) ?: fitted
    }

    fun range(session: TacticalSession): ClosedFloatingPointRange<Float> =
        (minOf(area.width, area.height) / maxOf(14_000f, session.height * 1.4f))..(minOf(area.width, area.height) / 14_000f * 9)

    /** True once the player moved the view. Then the small map helps to find the way back. */
    val moved get() = camera != null

    fun center(x: Float, y: Float) { camera = (camera ?: base)?.copy(centerX = x, centerY = y) }

    fun reset() { camera = null; base = null }

    fun focus(timeline: BattleTimeline, chosen: Set<EntityId>, room: Float) {
        val view = camera ?: base ?: return
        val poses = timeline.poses().filter { it.unit.id in chosen && it.unit.active }
        if (poses.isEmpty()) return
        camera = BattleCamera.fit(view.width, view.height, view.top, view.bottom, view.playerAttacks, poses.map { it.x to it.y }, 1_700f, minOf(view.width, room * 12) / 4_200f)
    }

    companion object { const val MARGIN = 1_500f }
}

/** What the player chose to see on top of the battle. */
internal data class Layers(
    val ranges: Boolean = false,
    val targets: Boolean = false,
    val meter: Boolean = false,
    val hardpoints: Boolean = true,
)

private class Star(val x: Float, val y: Float, val light: Float, val depth: Float)

private val RepublicBolt = Color(0xFF5CB4FF)
private val SeparatistBolt = Color(0xFFFF4B3A)
private val OtherBolt = Color(0xFF7BE38B)
private val Engine = Color(0xFF8FD0FF)
private val Fire = Color(0xFFFFA24A)

@Composable
internal fun Battlefield(
    world: WorldState,
    session: TacticalSession,
    timeline: BattleTimeline,
    view: BattleView,
    selected: Set<EntityId>,
    speed: Int,
    effects: Boolean,
    top: Float,
    bottom: Float,
    modifier: Modifier,
    shown: (TacticalSession) -> Unit,
    layers: Layers = Layers(),
    onHold: (TacticalUnit) -> Unit = {},
    inspectedHardpoint: String? = null,
    allowHardpointTap: Boolean = true,
    onHardpointTap: (TacticalUnit, Hardpoint) -> Unit = { _, _ -> },
    onTap: (Int, Int, TacticalUnit?) -> Unit,
) {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val hpTap by rememberUpdatedState(onHardpointTap)
    val show by rememberUpdatedState(shown)
    val state by rememberUpdatedState(session)
    val currentSelected by rememberUpdatedState(selected)
    val currentLayers by rememberUpdatedState(layers)
    val currentAllowHpTap by rememberUpdatedState(allowHardpointTap)
    val bars by rememberUpdatedState(top to bottom)
    val measure by rememberUpdatedState(layers.meter)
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
            if (measure) view.frame(now - last, state, timeline.flights.size)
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
    val currentSprites by rememberUpdatedState(sprites)
    val sides = remember(session.battleId) { session.units.associate { it.fleetId to world.fleetsById[it.fleetId]?.factionId?.value } }
    val text = rememberTextMeasurer(cacheSize = 32)
    val stars = remember { kotlin.random.Random(22).let { r -> List(190) { Star(r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.04f + r.nextFloat() * 0.16f) } } }
    val label = "Gefechtskarte. " + session.units.filter { it.active && !it.squadron }.joinToString { "${it.name}: Hülle ${it.hullPct} Prozent" }

    Canvas(
        modifier.testTag("battlefield").onSizeChanged { view.area = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = label }
            .pointerInput(session.battleId) {
                detectTransformGestures { centroid, drag, change, _ ->
                    if (view.area == Size.Zero) return@detectTransformGestures
                    val limits = view.range(state)
                    view.camera = view.current(state, bars.first, bars.second).dragged(drag.x, drag.y, state.width, state.height)
                        .let { if (change == 1f) it else it.zoomed(change, centroid.x, centroid.y, limits.start, limits.endInclusive) }
                }
            }
            .pointerInput(session.battleId) {
                // Compared on screen, with the places that are visible right now. A ship wins over a squadron next to it.
                fun under(touch: Offset): TacticalUnit? {
                    if (view.area == Size.Zero) return null
                    val camera = view.current(state, bars.first, bars.second)
                    val px = 1.dp.toPx()
                    return timeline.poses().filter { it.unit.active }
                        .map { it to hypot(camera.screenX(it.x, it.y) - touch.x, camera.screenY(it.x, it.y) - touch.y) }
                        .filter { (pose, distance) -> distance < if (pose.unit.squadron) 22 * px else maxOf(26 * px, shipLength(pose.unit, camera.scale, px) / 2) }
                        .minByOrNull { (pose, distance) -> distance + if (pose.unit.squadron) 10 * px else 0f }?.first?.unit
                }
                detectTapGestures(onLongPress = { touch -> under(touch)?.let(hold) }) { touch ->
                    if (view.area == Size.Zero) return@detectTapGestures
                    val camera = view.current(state, bars.first, bars.second)
                    val px = 1.dp.toPx()
                    // Direct tap on a hardpoint of the single selected capital ship opens its firing arc & telemetry.
                    val singleId = currentSelected.singleOrNull()
                    if (singleId != null && currentAllowHpTap && currentLayers.hardpoints) {
                        val pose = timeline.poses().firstOrNull { it.unit.id == singleId && it.unit.active && !it.unit.squadron }
                        if (pose != null) {
                            val length = shipLength(pose.unit, camera.scale, px)
                            if (length >= 34 * px) {
                                val profile = WeaponCatalog.of(pose.unit.classId)
                                val aspect = currentSprites[pose.unit.classId]?.aspect ?: profile.aspect
                                val center = Offset(camera.screenX(pose.x, pose.y), camera.screenY(pose.x, pose.y))
                                val turn = camera.rotation(pose.headingX, pose.headingY)
                                val hit = hitTestHardpoint(touch, center, turn, length, aspect, profile.hardpoints, maxOf(14 * px, length * 0.14f))
                                if (hit != null) {
                                    hpTap(pose.unit, hit)
                                    return@detectTapGestures
                                }
                            }
                        }
                    }
                    val (x, y) = camera.world(touch.x, touch.y)
                    tap(x.toInt(), y.toInt(), under(touch))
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
            // Orders & firing-sector arcs: rendered beneath ships so hulls stay crisp.
            session.units.filter { it.id in selected && it.active }.forEach { unit ->
                val pose = places[unit.id] ?: return@forEach
                val at = place(pose.x, pose.y)
                val turn = camera.rotation(pose.headingX, pose.headingY)
                val singleShip = selected.size == 1 && !unit.squadron
                val profile = WeaponCatalog.of(unit.classId)
                val activeHp = if (singleShip && inspectedHardpoint != null) profile.byId[inspectedHardpoint] else null
                if (activeHp != null) {
                    val length = shipLength(unit, camera.scale, px)
                    val aspect = sprites[unit.classId]?.aspect ?: profile.aspect
                    val origin = hardpointOffset(at, turn, length, aspect, activeHp)
                    drawHardpointSector(origin, turn, activeHp.range * camera.scale, activeHp, px)
                } else if (layers.ranges) {
                    reach(unit, at, turn, camera.scale, px)
                }
                val goal = when (unit.order) {
                    TacticalOrderKind.MOVE -> place(unit.goalX.toFloat(), unit.goalY.toFloat()) to Republic.Mint
                    TacticalOrderKind.ATTACK -> places[unit.target]?.let { place(it.x, it.y) to Republic.Red }
                    else -> null
                } ?: return@forEach
                // One line for one ship. A whole group would draw a fan across the battle, there the mark at the goal is enough.
                if (selected.size == 1 || layers.targets || unit.order == TacticalOrderKind.MOVE) drawLine(goal.second.copy(alpha = 0.4f), at, goal.first, 0.75f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 7 * px)))
                if (unit.order == TacticalOrderKind.MOVE) drawCircle(goal.second, 5 * px, goal.first, style = Stroke(1.5f * px))
                else reticle(goal.first, 15 * px, goal.second, px)
            }
            if (layers.targets) session.units.filter { it.active && !it.docked && it.id !in selected && it.target != null }.forEach { unit ->
                val from = places[unit.id] ?: return@forEach
                val to = places[unit.target] ?: return@forEach
                drawLine((if (unit.attacker == session.playerAttacks) Republic.Blue else Republic.Red).copy(alpha = 0.22f), place(from.x, from.y), place(to.x, to.y), 0.75f * px)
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
                // Outside the picture nothing needs to be drawn. The rules do not care.
                if (at.x < -60 * px || at.y < -60 * px || at.x > size.width + 60 * px || at.y > size.height + 60 * px) return@forEach
                if (unit.squadron) {
                    squadron(unit, at, turn, tint, picture, loading, camera.scale, px, effects && pose.speed > 1f)
                    if (unit.id in selected) drawCircle(Republic.Paper.copy(alpha = 0.8f), 17 * px, at, style = Stroke(1.25f * px))
                } else {
                    val length = shipLength(unit, camera.scale, px)
                    if (effects && pose.speed > 0.5f) trail(at, turn, length, (pose.speed / unit.speed.coerceAtLeast(1)).coerceAtMost(1f), clock, px)
                    if (loading) drawArc(tint.copy(alpha = 0.7f), clock * 20f, 260f, false, at - Offset(9 * px, 9 * px), Size(18 * px, 18 * px), style = Stroke(1.5f * px))
                    else if (picture != null) sprite(picture, at, turn, length, filter = if (unit.hullPct < 60) charred(unit.hullPct) else null)
                    else mark(unit.classId, at, turn, length, tint)
                    if (effects) wounds(unit, at, turn, length, clock, px)
                    if (unit.disrupted > 0) crippled(at, length, unit.id.value.hashCode(), clock, px)
                    if (unit.order == TacticalOrderKind.RETREAT && unit.jump > 0) drawArc(Republic.Amber, -90f, 360f * unit.jump / TacticalSession.JUMP_TICKS, false,
                        at - Offset(length * 0.7f, length * 0.7f), Size(length * 1.4f, length * 1.4f), style = Stroke(2 * px, cap = StrokeCap.Round))
                    if (unit.id in selected) chosenMark(at, length * 0.58f, px)

                    // Precision hull hardpoint markers on the single selected ship (or whenever zoomed in close).
                    val isSingleSelected = selected.size == 1 && unit.id in selected
                    if (isSingleSelected && layers.hardpoints && unit.weapons.isNotEmpty() && length >= 34 * px) {
                        val profile = WeaponCatalog.of(unit.classId)
                        val aspect = picture?.aspect ?: profile.aspect
                        val stateById = unit.weapons.associateBy { it.id }
                        val markerScale = (length / (96f * px)).coerceIn(0.56f, 0.96f)
                        val ordered = profile.hardpoints.sortedBy { it.id == inspectedHardpoint }
                        for (hp in ordered) {
                            val gun = stateById[hp.id]
                            val hpAt = hardpointOffset(at, turn, length, aspect, hp)
                            val isPicked = hp.id == inspectedHardpoint
                            val cdFrac = if (gun != null && gun.cooldown > 0) gun.cooldown.toFloat() / hp.cooldown.coerceAtLeast(1) else 0f
                            drawHardpointMarker(
                                at = hpAt,
                                hardpoint = hp,
                                px = px,
                                scale = markerScale,
                                selected = isPicked,
                                dimmed = inspectedHardpoint != null && !isPicked,
                                out = gun?.out == true,
                                ammoEmpty = hp.ammo > 0 && (gun?.ammo ?: 0) < hp.barrels,
                                cooldownFraction = cdFrac,
                            )
                        }
                    }

                    val bar = maxOf(length * 0.8f, 30 * px)
                    val low = at.y + length * 0.62f + 5 * px
                    if (unit.id in selected || unit.shieldPct < 100 || unit.hullPct < 100) {
                        meter(Offset(at.x - bar / 2, low), bar, unit.shieldPct, Republic.Blue, px)
                        meter(Offset(at.x - bar / 2, low + 4 * px), bar, unit.hullPct, conditionColor(unit.hullPct), px)
                    }
                    side(Offset(at.x - bar / 2 - 6 * px, low + 3.5f * px), foe, tint, px)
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
            val many = timeline.flights.size > 110
            timeline.flights.forEach { flight ->
                val part = flight.progress(clock) ?: return@forEach
                val target = timeline.place(flight.salvo.to) ?: return@forEach
                val from = place(flight.salvo.x.toFloat(), flight.salvo.y.toFloat())
                val to = place(target.first, target.second)
                if (maxOf(from.x, to.x) < 0 || maxOf(from.y, to.y) < 0 || minOf(from.x, to.x) > size.width || minOf(from.y, to.y) > size.height) return@forEach
                // With very many salvos only the glow is left out, never a salvo.
                volley(flight, part, from, to, places[flight.salvo.to]?.unit?.let { shipLength(it, camera.scale, px) } ?: (22 * px), tone(flight.fleetId, flight.attacker), clock, px, effects && !many, effects, (camera.scale * 1_400 / (62 * px)).coerceIn(0.62f, 1.15f))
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
    val craft = ((TacticalEngine.crafts(unit) + 3) / 4).coerceIn(1, 5)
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
        EffectKind.INTERCEPT -> {
            drawCircle(Color.White.copy(alpha = 0.9f * fade), (1.5f + 2f * age) * px, at)
            drawCircle(Republic.Amber.copy(alpha = 0.8f * fade), (3f + 5f * age) * px, at, style = Stroke(1.2f * px))
        }
        EffectKind.SHIELD -> {
            val radius = length * 0.6f
            val angle = Math.toDegrees(kotlin.math.atan2(toward.y, toward.x).toDouble()).toFloat()
            val box = Size(radius * 2, radius * 2)
            drawArc(Republic.Blue.copy(alpha = (0.35f + 0.4f * effect.weight) * fade), angle - 34 * effect.weight, 68f * effect.weight, false, at - Offset(radius, radius), box, style = Stroke((0.8f + 1.2f * effect.weight) * px, cap = StrokeCap.Round))
            if (rich && effect.weight > 0.5f) drawArc(Republic.Blue.copy(alpha = 0.22f * fade), angle - 52, 104f, false, at - Offset(radius, radius), box, style = Stroke(6f * px, cap = StrokeCap.Round))
        }
        EffectKind.HULL -> {
            val spot = at + toward * (length * 0.16f) + Offset((effect.seed * 7 % 11 - 5) * length * 0.02f, (effect.seed * 5 % 9 - 4) * length * 0.02f)
            drawCircle(Fire.copy(alpha = 0.85f * fade), (2f + 3.5f * age) * px * (0.4f + 0.6f * effect.weight), spot)
            drawCircle(Color.White.copy(alpha = 0.9f * fade * fade), 1.8f * px * (0.4f + 0.6f * effect.weight), spot)
            if (rich && effect.weight > 0.5f) repeat(5) { i ->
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

/** Four short arcs. Neighboring ships stay recognizable, and nothing looks like a range. */
private fun DrawScope.chosenMark(at: Offset, radius: Float, px: Float) = repeat(4) { i ->
    drawArc(Republic.Paper.copy(alpha = 0.9f), i * 90f + 25f, 40f, false, at - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(1.25f * px, cap = StrokeCap.Round))
}

/** Friend and foe differ in shape, not only in color. */
private fun DrawScope.side(at: Offset, foe: Boolean, tint: Color, px: Float) {
    if (!foe) { drawCircle(tint, 2.2f * px, at); return }
    val r = 3f * px
    drawLine(tint, at + Offset(0f, -r), at + Offset(r, 0f), 1.4f * px); drawLine(tint, at + Offset(r, 0f), at + Offset(0f, r), 1.4f * px)
    drawLine(tint, at + Offset(0f, r), at + Offset(-r, 0f), 1.4f * px); drawLine(tint, at + Offset(-r, 0f), at + Offset(0f, -r), 1.4f * px)
}

/** Sectors of the primary anti-ship hardpoints and the defensive perimeter ring, read directly from the Hardpoint profile. */
private fun DrawScope.reach(unit: TacticalUnit, at: Offset, turn: Float, scale: Float, px: Float) {
    val profile = WeaponCatalog.of(unit.classId)
    if (unit.weapons.isEmpty()) {
        drawCircle(Republic.Blue.copy(alpha = 0.2f), unit.range * scale, at, style = Stroke(px))
        return
    }
    val outIds = unit.weapons.filter { it.out }.map { it.id }.toSet()
    val heavy = profile.hardpoints.filter { hp ->
        hp.isAntiShip && !hp.weaponType.guided && hp.range >= profile.mainRange * 9 / 10 && hp.id !in outIds
    }
    val radius = profile.mainRange * scale
    val box = Size(radius * 2, radius * 2)
    // Deduplicate identical firing arcs so multi-turret broadsides stay clean instead of over-stacking alpha.
    for ((startDeg, spanDeg) in heavy.map { it.arcStartDeg to it.arcSpanDeg }.distinct()) {
        val start = turn - 90f + startDeg
        val sweep = spanDeg.coerceAtMost(360).toFloat()
        drawArc(Republic.Amber.copy(alpha = 0.045f), start, sweep, sweep < 360f, at - Offset(radius, radius), box)
        drawArc(Republic.Amber.copy(alpha = 0.45f), start, sweep, false, at - Offset(radius, radius), box, style = Stroke(px))
    }
    if (profile.closeRange > 0) {
        drawCircle(
            Republic.Mint.copy(alpha = 0.50f),
            profile.closeRange * scale,
            at,
            style = Stroke(px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * px, 4 * px))),
        )
    }
}

private fun DrawScope.crippled(at: Offset, length: Float, seed: Int, clock: Float, px: Float) = repeat(4) { i ->
    val step = (clock / 2).toInt() + i * 17 + seed
    val from = at + Offset(((step * 37 and 31) / 31f - 0.5f) * length * 0.5f, ((step * 53 and 31) / 31f - 0.5f) * length * 0.7f)
    drawLine(IonBolt.copy(alpha = 0.8f), from, from + Offset(((step * 11 and 15) - 7) * px, ((step * 7 and 15) - 7) * px), px)
}

private val IonBolt = Color(0xFFB7B0FF)
private val TorpedoGlow = Color(0xFFFFD9A8)

/**
 * Crisp Star-Wars-style short laser salvos fired directly from each hardpoint's hull muzzle.
 * Heavy batteries fire slower, thicker, punchy bolts; point defense fires rapid micro-bolts;
 * ion cannons pulse pale violet; torpedoes fly deliberate curved glowing arcs.
 */
private fun DrawScope.volley(flight: Flight, part: Float, from: Offset, to: Offset, size: Float, side: Color, clock: Float, px: Float, glow: Boolean, rich: Boolean, zoom: Float) {
    val type = flight.salvo.type
    val color = if (type.ion) IonBolt else if (type.guided) TorpedoGlow else side
    val length = when (type) {
        WeaponType.HEAVY_TURBOLASER -> 11.5f
        WeaponType.TURBOLASER -> 9.2f
        WeaponType.HEAVY_ION -> 8.2f
        WeaponType.LIGHT_TURBOLASER -> 7.2f
        WeaponType.HEAVY_LASER -> 6.2f
        WeaponType.ION -> 5.4f
        WeaponType.FIGHTER_LASER -> 4.6f
        WeaponType.POINT_DEFENSE -> 4.0f
        WeaponType.TORPEDO -> 4.2f
        WeaponType.MISSILE -> 3.2f
    } * px * zoom
    val width = when (type) {
        WeaponType.HEAVY_TURBOLASER -> 2.65f
        WeaponType.HEAVY_ION -> 3.0f
        WeaponType.TURBOLASER -> 1.95f
        WeaponType.LIGHT_TURBOLASER -> 1.45f
        WeaponType.TORPEDO -> 2.4f
        WeaponType.MISSILE -> 1.65f
        WeaponType.HEAVY_LASER -> 1.2f
        WeaponType.ION -> 1.15f
        else -> 0.85f
    } * px * zoom * if (flight.barrels > 2) 0.76f else 1f
    val delta = to - from
    val distance = delta.getDistance().coerceAtLeast(1f)
    val direction = delta / distance
    val normal = Offset(-direction.y, direction.x)
    val fade = if (part <= 1f) 1f else 1f - (part - 1f) / (Bolt.MISS_END - 1f)
    for (barrel in 0 until flight.barrels) {
        val hit = barrel < flight.hits
        if (hit && part > 1f) continue
        val lane = (barrel - (flight.barrels - 1) / 2f) * maxOf(width * 1.95f, 1.4f * px)
        // A miss drifts past the target; a torpedo follows a deliberate slight curve.
        val drift = if (hit) 0f else (size * 0.6f + 9 * px) * flight.side * part
        val curve = if (type.guided) sin(part.coerceAtMost(1f) * Math.PI.toFloat()) * minOf(distance * 0.075f, 24 * px) * flight.side else 0f
        val head = from + direction * (distance * part) + normal * (lane + drift + curve)
        if (type.guided) {
            val back = (distance * part).coerceAtMost(24 * px)
            val tail = head - direction * back
            if (rich) drawLine(Brush.linearGradient(listOf(Color.Transparent, side.copy(alpha = 0.55f * fade)), tail, head), tail, head, width * 0.7f, StrokeCap.Round)
            if (glow) drawCircle(color.copy(alpha = 0.32f * fade), width * 2.0f, head)
            drawCircle(color.copy(alpha = fade), width * 0.85f, head)
            drawCircle(Color.White.copy(alpha = 0.9f * fade), width * 0.35f, head)
            continue
        }
        // Short, crisp Star Wars blaster/turbolaser bolt — never a continuous arcade beam.
        val tail = head - direction * minOf(length, distance * 0.24f, distance * part)
        if (glow) drawLine(color.copy(alpha = 0.28f * fade), tail, head, width * 2.8f, StrokeCap.Round)
        drawLine(color.copy(alpha = 0.96f * fade), tail, head, width, StrokeCap.Round)
        if (width > 1.25f * px) drawLine(Color.White.copy(alpha = 0.88f * fade), tail + direction * (width * 0.45f), head, width * 0.44f, StrokeCap.Round)
    }
    // Crisp muzzle flash right on the hardpoint when firing.
    val since = clock - flight.salvo.launched
    if (rich && since < 1.6f) {
        val flashRadius = if (type.antiShip) width * 2.4f else width * 1.6f
        drawCircle(color.copy(alpha = 0.55f * (1f - since / 1.6f)), flashRadius, from)
    }
}

/** The whole field in the corner. Shown when the view was moved, a touch leads there. */
@Composable
internal fun MiniMap(session: TacticalSession, timeline: BattleTimeline, view: BattleView, top: Float, bottom: Float, modifier: Modifier) {
    val state by rememberUpdatedState(session)
    Canvas(modifier.testTag("battle_map").semantics { contentDescription = "Übersichtskarte. Antippen verschiebt die Ansicht." }.pointerInput(session.battleId) {
        detectTapGestures { touch ->
            val map = small(state, size.width.toFloat(), size.height.toFloat())
            map.world(touch.x, touch.y).let { (x, y) -> view.center(x, y) }
        }
    }) {
        drawRect(Republic.Oled.copy(alpha = 0.78f))
        drawRect(Republic.Line, style = Stroke(1.dp.toPx()))
        val map = small(session, size.width, size.height)
        for (unit in timeline.shown.units) if (unit.active && !unit.docked) {
            val at = Offset(map.screenX(unit.x.toFloat(), unit.y.toFloat()), map.screenY(unit.x.toFloat(), unit.y.toFloat()))
            val foe = unit.attacker != session.playerAttacks
            if (unit.squadron) drawCircle((if (foe) Republic.Red else Republic.Blue).copy(alpha = 0.6f), 1.dp.toPx(), at) else side(at, foe, if (foe) Republic.Red else Republic.Blue, 1.dp.toPx())
        }
        val camera = view.current(session, top, bottom)
        val (ax, ay) = camera.world(0f, top)
        val (bx, by) = camera.world(camera.width, camera.height - bottom)
        val a = Offset(map.screenX(ax, ay), map.screenY(ax, ay))
        val b = Offset(map.screenX(bx, by), map.screenY(bx, by))
        clipRect { drawRect(Republic.Paper.copy(alpha = 0.7f), Offset(minOf(a.x, b.x), minOf(a.y, b.y)), Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y)), style = Stroke(1.dp.toPx())) }
    }
}

private fun small(session: TacticalSession, width: Float, height: Float) = BattleCamera.fit(width, height, 0f, 0f, session.playerAttacks,
    listOf(0f to 0f, session.width.toFloat() to session.height.toFloat()), 0f, 1f)

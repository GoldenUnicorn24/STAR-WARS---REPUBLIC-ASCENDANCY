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
    /** The view follows the battle by itself, until a finger moves it. Fitting the whole battle hands it back. */
    var follow by mutableStateOf(false)
    var hands by mutableStateOf(false); private set
    private val guide = CameraGuide()
    /** How much larger than usual the ships are drawn, see [grown]. */
    var grow = 1f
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
        (minOf(area.width, area.height) / maxOf(21_000f, session.height * 2.1f))..(minOf(area.width, area.height) / 14_000f * 9)

    /** How far the player has dragged the view away from where it began, in pixels of the screen. Moves the sky behind the ships. */
    fun drift(): Offset { val now = camera ?: return Offset.Zero; val b = base ?: return Offset.Zero
        return Offset(b.screenX(b.centerX, b.centerY) - b.screenX(now.centerX, now.centerY), b.screenY(b.centerX, b.centerY) - b.screenY(now.centerX, now.centerY)) }

    /** True once the player moved the view. Then the small map helps to find the way back. */
    val moved get() = camera != null

    fun center(x: Float, y: Float) { hands = true; camera = (camera ?: base)?.copy(centerX = x, centerY = y) }

    fun reset() { camera = null; base = null; hands = false; guide.clear() }

    fun moveBy(next: BattleCamera) { hands = true; camera = next }

    /** One picture of the guided view: the chosen units and what they aim at, otherwise whoever is in the fight. */
    fun guide(session: TacticalSession, timeline: BattleTimeline, chosen: Set<EntityId>, top: Float, bottom: Float, seconds: Float) {
        if (!follow || hands || area == Size.Zero || session.finished) return
        val poses = timeline.poses().filter { it.unit.active && it.x.toInt() in -2_000..session.width + 2_000 }; val at = poses.associateBy { it.unit.id }
        val core = poses.filter { it.unit.id in chosen }.ifEmpty { poses.filter { !it.unit.squadron && it.unit.target != null } }.ifEmpty { poses.filter { !it.unit.squadron } }.ifEmpty { return }
        val points = (core + core.mapNotNull { at[it.unit.target] }).distinctBy { it.unit.id }
        val now = current(session, top, bottom)
        val best = BattleCamera.fit(area.width, area.height, top, bottom, session.playerAttacks, points.map { it.x to it.y }, 1_900f, area.width / 6_500f)
        val edge = 24f; val out = points.any { val x = now.screenX(it.x, it.y); val y = now.screenY(it.x, it.y); x < edge || x > area.width - edge || y < top + edge || y > area.height - bottom - edge }
        val next = guide.step(Sight(now.scale, now.centerX, now.centerY), Sight(best.scale, best.centerX, best.centerY), out, seconds)
        if (next.scale != now.scale || next.x != now.centerX || next.y != now.centerY) camera = now.copy(scale = next.scale, centerX = next.x, centerY = next.y)
    }

    fun focus(timeline: BattleTimeline, chosen: Set<EntityId>, room: Float) {
        val view = camera ?: base ?: return
        val poses = timeline.poses().filter { it.unit.id in chosen && it.unit.active }
        if (poses.isEmpty()) return
        hands = true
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

private val Fire = Color(0xFFFFA24A)

@Composable
internal fun Battlefield(
    world: WorldState,
    session: TacticalSession,
    timeline: BattleTimeline,
    view: BattleView,
    selected: Set<EntityId>,
    speed: Int,
    quality: BattleQuality,
    top: Float,
    bottom: Float,
    modifier: Modifier,
    shown: (TacticalSession) -> Unit,
    layers: Layers = Layers(),
    onHold: (TacticalUnit) -> Unit = {},
    inspectedHardpoint: String? = null,
    allowHardpointTap: Boolean = true,
    onHardpointTap: (TacticalUnit, Hardpoint) -> Unit = { _, _ -> },
    /** Receives every sound of the battle with its side of the picture and how close it is. */
    sound: (Cue, Float, Float) -> Unit = { _, _, _ -> },
    /** Lowers the level when the pictures come too slowly. Without it the chosen level stays. */
    guard: QualityGuard? = null,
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
    val hear by rememberUpdatedState(sound)
    val pace by rememberUpdatedState(guard)
    val level by rememberUpdatedState(quality)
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
            pace?.let { it.frame(now - last, level.ordinal + it.steps) }
            timeline.advance(((now - last) / 1e9f).coerceAtMost(0.1f) * TacticalSession.TICKS_PER_SECOND * speed.coerceAtLeast(1))
            view.guide(state, timeline, currentSelected, bars.first, bars.second, ((now - last) / 1e9f).coerceAtMost(0.1f))
            last = now
            if (timeline.cues.isNotEmpty()) {
                if (view.area != Size.Zero) {
                    val camera = view.current(state, bars.first, bars.second)
                    for (index in timeline.cues.indices) {
                        val cue = timeline.cues[index]
                        val x = camera.screenX(cue.x, cue.y) / view.area.width; val y = camera.screenY(cue.x, cue.y) / view.area.height
                        // Outside the picture it is still there, only further away.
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
    val vfx = BattleVfx.remembered()
    val sprites = rememberTacticalSprites(remember(session.battleId, session.units.size) { session.units.map { SpriteCatalog.visualClass(it) }.toSet() })
    val currentSprites by rememberUpdatedState(sprites)
    val sides = remember(session.battleId) { session.units.associate { it.fleetId to world.fleetsById[it.fleetId]?.factionId?.value } }
    val text = rememberTextMeasurer(cacheSize = 32)
    val grow = remember(session.tick / 20, session.battleId) { grown(session) }.also { view.grow = it }
    val label = "Gefechtskarte. " + session.units.filter { it.active && it.warship }.joinToString { "${it.name}: Hülle ${it.hullPct} Prozent" }

    Canvas(
        modifier.testTag("battlefield").onSizeChanged { view.area = Size(it.width.toFloat(), it.height.toFloat()) }.semantics { contentDescription = label }
            .pointerInput(session.battleId) {
                detectTransformGestures { centroid, drag, change, _ ->
                    if (view.area == Size.Zero) return@detectTransformGestures
                    val limits = view.range(state)
                    view.moveBy(view.current(state, bars.first, bars.second).dragged(drag.x, drag.y, state.width, state.height)
                        .let { if (change == 1f) it else it.zoomed(change, centroid.x, centroid.y, limits.start, limits.endInclusive) })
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
                        .filter { (pose, distance) -> distance < if (pose.unit.squadron) 22 * px else maxOf(26 * px, shipLength(pose.unit, camera.scale, px, view.grow) / 2) }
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
                            val length = shipLength(pose.unit, camera.scale, px, view.grow)
                            if (length >= 34 * px) {
                                val profile = WeaponCatalog.of(pose.unit.classId)
                                val aspect = currentSprites[SpriteCatalog.visualClass(pose.unit)]?.aspect ?: profile.aspect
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
        val poses = timeline.poses()
        val places = poses.associateBy { it.unit.id }
        // A large ship that goes up shakes the view for a moment. Only with full effects, and never for long.
        val shock = if (quality != BattleQuality.HIGH) 0f else timeline.effects.maxOfOrNull { e -> if (e.kind != EffectKind.EXPLOSION) 0f else (e.age(clock) ?: 1f).let { if (it in 0.15f..0.6f) (0.6f - it) / 0.45f else 0f } } ?: 0f
        val shake = if (shock > 0f) Offset(sin(clock * 2.9f) * shock * 2.4f * px, kotlin.math.cos(clock * 3.7f) * shock * 2.4f * px) else Offset.Zero
        fun place(x: Float, y: Float) = Offset(camera.screenX(x, y) + shake.x, camera.screenY(x, y) + shake.y)
        fun tone(fleet: EntityId, attacker: Boolean) = when (sides[fleet]) {
            "faction.republic" -> BoltTone.BLUE
            "faction.cis" -> BoltTone.RED
            else -> if (attacker == session.playerAttacks) BoltTone.BLUE else BoltTone.GREEN
        }
        // Far out a ship is a mark of its class and side, all of them at once. A picture of a few pixels would only look like the wrong ship.
        val marks = camera.scale * 1_450 < MARKS * px
        // With few ships every one of them carries its name.
        val few = session.units.count { it.active && !it.squadron } <= 8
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
                    val length = shipLength(unit, camera.scale, px, grow)
                    val aspect = sprites[SpriteCatalog.visualClass(unit)]?.aspect ?: profile.aspect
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
            // One ship selected and nothing to attack yet: the nearest enemy, and whether the main guns reach it.
            session.units.singleOrNull { it.id in selected && it.active && !it.squadron }?.takeIf { selected.size == 1 && it.order != TacticalOrderKind.ATTACK && inspectedHardpoint == null }?.let { unit ->
                val from = places[unit.id] ?: return@let
                val foe = poses.filter { it.unit.attacker != unit.attacker && it.unit.active && !it.unit.squadron }.minByOrNull { hypot(it.x - from.x, it.y - from.y) } ?: return@let
                val near = hypot(foe.x - from.x, foe.y - from.y) <= (if (unit.weapons.isEmpty()) unit.range else WeaponCatalog.of(unit.classId).mainRange)
                val a = place(from.x, from.y); val b = place(foe.x, foe.y)
                drawLine((if (near) Republic.Mint else Republic.Amber).copy(alpha = 0.35f), a, b, 0.75f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * px, 8 * px)))
                val note = text.measure(if (near) "In Reichweite" else "Außer Reichweite", TextStyle(color = if (near) Republic.Mint else Republic.Amber, fontSize = 12.sp), maxLines = 1)
                drawText(note, topLeft = Offset(((a.x + b.x) / 2 + 8 * px).coerceIn(4 * px, maxOf(4 * px, size.width - note.size.width - 4 * px)), (a.y + b.y) / 2 - note.size.height / 2))
            }
            if (layers.targets) session.units.filter { it.active && !it.docked && it.id !in selected && it.target != null }.forEach { unit ->
                val from = places[unit.id] ?: return@forEach
                val to = places[unit.target] ?: return@forEach
                drawLine((if (unit.attacker == session.playerAttacks) Republic.Navy else Republic.Red).copy(alpha = 0.22f), place(from.x, from.y), place(to.x, to.y), 0.75f * px)
            }
            session.units.filter { it.destroyed && !it.squadron }.forEach { unit ->
                val pose = places[unit.id]?.takeIf { it.unit.destroyed } ?: return@forEach
                val since = timeline.losses[unit.id]?.let { clock - it } ?: 1_000f
                val at = place(pose.x, pose.y)
                val length = shipLength(unit, camera.scale, px, grow)
                // The hull breaks up inside the explosion instead of vanishing.
                sprites[SpriteCatalog.visualClass(unit)]?.takeIf { since < 9f }?.let { sprite(it, at, camera.rotation(pose.headingX, pose.headingY), length, 1f - since / 9f, charred(8)) }
                wreck(vfx, at, length, unit.id.value.hashCode(), since, clock, px, quality)
            }
            // The gap between the fleets says something: how far it is, and from where the guns reach.
            if (!marks && selected.size != 1 && timeline.flights.isEmpty() && !session.finished) approach(poses, session.playerAttacks)?.let { (mine, foe, gap) ->
                val a = place(mine.x, mine.y); val b = place(foe.x, foe.y); val reach = if (mine.unit.weapons.isEmpty()) mine.unit.range else WeaponCatalog.of(mine.unit.classId).mainRange
                if (gap > reach) {
                    val note = text.measure("Abstand ${distance(gap)} · Feuer ab ${distance(reach.toFloat())}", GapStyle, maxLines = 1)
                    val middle = (a + b) / 2f; val dash = PathEffect.dashPathEffect(floatArrayOf(2 * px, 7 * px))
                    val x = (middle.x - note.size.width / 2).coerceIn(6 * px, maxOf(6 * px, size.width - note.size.width - 6 * px)); val y = middle.y - note.size.height / 2
                    drawLine(Republic.Muted.copy(alpha = 0.35f), a, b, 0.9f * px, pathEffect = dash)
                    drawRoundRect(Republic.Oled.copy(alpha = 0.78f), Offset(x - 8 * px, y - 4 * px), Size(note.size.width + 16 * px, note.size.height + 8 * px), androidx.compose.ui.geometry.CornerRadius(6 * px))
                    drawText(note, topLeft = Offset(x, y))
                }
            }
            val tags = ArrayList<Tag>()
            // The place of every condition bar is taken before the first name is written.
            if (!marks) poses.forEach { pose -> val unit = pose.unit; if (!unit.active || unit.squadron || !unit.seen && unit.attacker != session.playerAttacks) return@forEach
                val at = place(pose.x, pose.y); val length = shipLength(unit, camera.scale, px, grow); val bar = maxOf(length * 0.8f, 30 * px); val low = at.y + length * 0.62f + 5 * px
                tags += Tag(at.x - bar / 2 - 10 * px, low - px, at.x + bar / 2, low + 7 * px) }
            poses.filter { it.unit.active }.sortedWith(compareBy({ it.unit.squadron }, { it.unit.id !in selected })).forEach { pose ->
                val unit = pose.unit
                val at = place(pose.x, pose.y)
                val turn = camera.rotation(pose.headingX, pose.headingY)
                val foe = unit.attacker != session.playerAttacks
                val tint = if (foe) Republic.Red else if (unit.commanded) Republic.Navy else Republic.Mint
                val picture = sprites[SpriteCatalog.visualClass(unit)]
                val loading = SpriteCatalog.visualClass(unit) in sprites && picture == null
                // Outside the picture nothing needs to be drawn. The rules do not care.
                if (at.x < -60 * px || at.y < -60 * px || at.x > size.width + 60 * px || at.y > size.height + 60 * px) return@forEach
                // Out of sight of everybody: a contact without class, name or condition. It can be approached but not hit.
                if (foe && !unit.seen) { val r = (if (unit.squadron) 5 else 11) * px
                    drawCircle(tint.copy(alpha = 0.55f), r, at, style = Stroke(1.25f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 4 * px))))
                    if (!unit.squadron) drawCircle(tint.copy(alpha = 0.7f), 1.75f * px, at)
                    if (unit.id in selected) chosenMark(at, r + 3 * px, px); return@forEach }
                if (unit.squadron) {
                    val prey = unit.target?.let(places::get)
                    val close = prey != null && hypot(prey.x - pose.x, prey.y - pose.y) < 1_900f + UnitSize.of(prey.unit.classId) / 2
                    if (marks) squadronMark(at, turn, tint, px)
                    else wing(vfx, unit, at, turn, tint, picture, loading, camera.scale, px, pose.speed > 1f, close, clock, quality, tone(unit.fleetId, unit.attacker), timeline.launches[unit.id]?.let { clock - it } ?: 1_000f)
                    if (unit.id in selected) drawCircle(Republic.Paper.copy(alpha = 0.8f), 17 * px, at, style = Stroke(1.25f * px))
                } else {
                    val length = shipLength(unit, camera.scale, px, grow)
                    val broad = picture?.aspect ?: WeaponCatalog.of(unit.classId).aspect
                    if (marks) {
                        shipMark(unit.classId, at, turn, tint, unit.hullPct, px)
                        if (unit.id in selected) chosenMark(at, 13 * px, px)
                        return@forEach
                    }
                    // A breath of light around the hull lifts it off the dark sky.
                    if (vfx != null && quality != BattleQuality.LOW) stamp(vfx.glow(tone(unit.fleetId, unit.attacker)), at, length * 1.7f / grow, length * (broad * 1.2f + 0.7f) / grow, turn - 90f, 0.13f)
                    if (vfx != null) {
                        val thrust = (pose.speed / unit.speed.coerceAtLeast(1)).coerceAtMost(1f)
                        val health = if (unit.disrupted > 0) 0f else (100 - unit.engineLoss) / 100f * (0.4f + 0.6f * unit.hullPct / 100f)
                        for (side in if (length > 46 * px) ENGINES else ONE_ENGINE) energyTrail(vfx, along(at, turn, -length * 0.46f, length * broad * 0.2f * side), along(Offset.Zero, turn, -1f, 0f), turn, length, thrust, health, clock, unit.id.value.hashCode(), tone(unit.fleetId, unit.attacker).let { if (it == BoltTone.RED) BoltTone.AMBER else it }, px)
                    }
                    if (loading) drawArc(tint.copy(alpha = 0.7f), clock * 20f, 260f, false, at - Offset(9 * px, 9 * px), Size(18 * px, 18 * px), style = Stroke(1.5f * px))
                    else if (picture != null) sprite(picture, at, turn, length, filter = if (unit.hullPct < 60) charred(unit.hullPct) else null)
                    else mark(unit.classId, at, turn, length, tint)
                    if (vfx != null) wounds(vfx, unit, at, turn, length, broad, clock, px, quality)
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
                        meter(Offset(at.x - bar / 2, low), bar, unit.shieldPct, Republic.Navy, px)
                        meter(Offset(at.x - bar / 2, low + 4 * px), bar, unit.hullPct, conditionColor(unit.hullPct), px)
                    }
                    side(Offset(at.x - bar / 2 - 6 * px, low + 3.5f * px), foe, tint, px)
                    // The closer the view, the more is said: far out only who matters, then every name, close by also class and state.
                    val reach = camera.scale * 1_450 / px; val near = reach > 118
                    if (unit.id in selected || unit.ward || few || reach > 70) {
                        val name = text.measure(if (near && !unit.ward) "${unit.name}\n${className(unit.classId)} · Hülle ${unit.hullPct}" else unit.name, NameStyle, maxLines = 2)
                        // Two ships side by side: the name moves a little to the free side, or one line lower. One that finds no room waits.
                        search@ for (line in 0..1) for (shift in SIDES) {
                            val left = (at.x + (shift - 0.5f) * name.size.width).coerceIn(4 * px, maxOf(4 * px, size.width - name.size.width - 4 * px))
                            val y = low + 9 * px + line * name.size.height
                            // Under the round keys nobody could read it.
                            if (y + name.size.height > size.height - bottom + 22 * px) continue
                            val tag = Tag(left - 3 * px, y, left + name.size.width + 3 * px, y + name.size.height)
                            if (tags.none { it.meets(tag) }) { tags += tag; drawText(name, topLeft = Offset(left, y)); break@search }
                        }
                    }
                }
            }
            if (marks) for ((fleet, group) in poses.filter { it.unit.active && !it.unit.squadron }.groupBy { it.unit.fleetId }) {
                val name = world.fleetsById[fleet]?.name ?: continue
                val points = group.map { place(it.x, it.y) }; val foe = group[0].unit.attacker != session.playerAttacks
                val note = text.measure("$name · ${group.size}", NameStyle, maxLines = 1); val x = (points.map { it.x }.average().toFloat() - note.size.width / 2).coerceIn(4 * px, maxOf(4 * px, size.width - note.size.width - 4 * px))
                val y = if (foe) points.minOf { it.y } - 16 * px - note.size.height else points.maxOf { it.y } + 16 * px
                val tag = Tag(x, y, x + note.size.width, y + note.size.height); if (tags.none { it.meets(tag) }) { tags += tag; drawText(note, topLeft = Offset(x, y)) }
            }
            if (view.moved) outside(poses.filter { it.unit.active && !it.unit.squadron && it.unit.attacker != session.playerAttacks }.map { place(it.x, it.y) }, top, bottom, px)
            timeline.bolts.forEach { bolt ->
                val part = bolt.progress(clock) ?: return@forEach
                if (vfx != null) drawBolt(vfx, bolt, part, tone(bolt.fleetId, bolt.attacker), ::place, px)
            }
            val many = timeline.flights.size > 110
            val zoom = (camera.scale * 1_400 / (62 * px)).coerceIn(0.62f, 1.25f)
            if (vfx != null) timeline.flights.forEach { flight ->
                val part = flight.progress(clock) ?: return@forEach
                val goal = places[flight.salvo.to]
                val target = if (goal != null) null else timeline.place(flight.salvo.to) ?: return@forEach
                val to = if (goal != null) place(goal.x, goal.y) else place(target!!.first, target.second)
                var from = place(flight.salvo.x.toFloat(), flight.salvo.y.toFloat())
                // A squadron fires from several craft, not from its center.
                if (flight.fromSquadron) from += Offset((flight.salvo.id * 7 % 9 - 4) * 2.6f * px * zoom, (flight.salvo.id * 5 % 7 - 3) * 2.6f * px * zoom)
                if (maxOf(from.x, to.x) < 0 || maxOf(from.y, to.y) < 0 || minOf(from.x, to.x) > size.width || minOf(from.y, to.y) > size.height) return@forEach
                // With very many salvos only stray light is left out, never a salvo.
                energyVolley(vfx, flight, part, from, to, goal?.unit?.let { shipLength(it, camera.scale, px, grow) } ?: (22 * px), tone(flight.fleetId, flight.attacker), clock, px, zoom, quality, many)
            }
            if (vfx != null) timeline.effects.forEach { effect ->
                val age = effect.age(clock) ?: return@forEach
                val pose = places[effect.unitId]
                // A hit is drawn on the ship it struck, an explosion where the ship was lost.
                val at = if (pose != null && (effect.kind == EffectKind.SHIELD || effect.kind == EffectKind.HULL || effect.kind == EffectKind.OVERLOAD)) place(pose.x, pose.y) else place(effect.x, effect.y)
                val unit = pose?.unit
                if (effect.kind == EffectKind.DOCK) {
                    // Home again: the craft fly on to their carrier, close up and grow smaller above the hangar.
                    val squad = session.unitsById[effect.unitId] ?: return@forEach
                    if (marks) return@forEach
                    val home = squad.carrierId?.let(places::get)?.let { place(it.x, it.y) } ?: at
                    val from = place(effect.fromX, effect.fromY); val line = home - from
                    val turn = if (line.getDistance() < 1f) 0f else Math.toDegrees(kotlin.math.atan2(line.y, line.x).toDouble()).toFloat() + 90f
                    val reach = shipLength(squad, camera.scale, px, grow)
                    repeat(3) { i ->
                        val p = (age * 1.35f - i * 0.16f).coerceIn(0f, 1f); if (p >= 1f) return@repeat
                        val spot = from + line * p + along(Offset.Zero, turn, 0f, (i - 1) * reach * 0.9f * (1f - p)); val craft = reach * (1f - 0.6f * p)
                        sprites[squad.classId]?.let { sprite(it, spot, turn, craft, 1f - p * p) } ?: mark(squad.classId, spot, turn, craft * 0.8f, if (squad.attacker == session.playerAttacks) Republic.Navy else Republic.Red)
                    }
                    return@forEach
                }
                energyImpact(vfx, effect, age, at, place(effect.fromX, effect.fromY), unit?.let { shipLength(it, camera.scale, px, grow) } ?: (24 * px),
                    unit?.let { sprites[SpriteCatalog.visualClass(it)]?.aspect ?: WeaponCatalog.of(it.classId).aspect } ?: 0.5f, pose?.let { camera.rotation(it.headingX, it.headingY) } ?: 0f, px, quality, unit?.let { tone(it.fleetId, it.attacker) } ?: BoltTone.BLUE)
            }
        }
    }
}

/** The picture lags a little. Orders given while the battle is paused still show at once. */
private fun TacticalSession.withOrders(latest: TacticalSession) = copy(units = units.map { unit ->
    latest.unitsById[unit.id]?.let { unit.copy(order = it.order, target = it.target, goalX = it.goalX, goalY = it.goalY) } ?: unit })

/** Nose to stern in pixels. Small ships keep a readable size when the view is far out; a freighter stays smaller than the warships that guard it. The rules do not know about it. */
private fun shipLength(unit: TacticalUnit, scale: Float, px: Float, grow: Float = 1f) = (UnitSize.of(unit.classId) * scale).coerceAtLeast(if (unit.squadron) 12 * px else if (unit.ward) 22 * px else (32 * px + UnitSize.of(unit.classId) * 0.008f * px) * grow)

/** A few ships are the whole battle and may be large. Many have to stay apart. */
private fun grown(session: TacticalSession) = when (session.units.count { it.active && !it.squadron }) { in 0..4 -> 1.5f; in 5..8 -> 1.25f; else -> 1f }

private val SIDES = floatArrayOf(0f, 0.3f, -0.3f)
private class Tag(val left: Float, val top: Float, val right: Float, val bottom: Float) { fun meets(o: Tag) = left < o.right && o.left < right && top < o.bottom && o.top < bottom }

private val NameStyle = TextStyle(color = Republic.Paper.copy(alpha = 0.85f), fontSize = 12.sp)
private val GapStyle = TextStyle(color = Republic.Paper.copy(alpha = 0.9f), fontSize = 13.sp)

/** One unit of the battlefield is a metre. */
private fun distance(units: Float) = "%.1f km".format(java.util.Locale.GERMAN, units / 1_000f)

/** The two ships of different sides that are closest to each other. */
private fun approach(poses: List<UnitPose>, playerAttacks: Boolean): Triple<UnitPose, UnitPose, Float>? {
    val ships = poses.filter { it.unit.active && !it.unit.squadron }
    var best: Triple<UnitPose, UnitPose, Float>? = null
    for (a in ships) if (a.unit.attacker == playerAttacks) for (b in ships) if (b.unit.attacker != playerAttacks) { val d = hypot(a.x - b.x, a.y - b.y); if (best == null || d < best!!.third) best = Triple(a, b, d) }
    return best
}

/** Small arrows on the edge show where enemies are that the view does not contain. */
private fun DrawScope.outside(foes: List<Offset>, top: Float, bottom: Float, px: Float) {
    val left = 14 * px; val right = size.width - 14 * px; val high = top + 4 * px; val low = size.height - bottom - 14 * px
    val seen = HashSet<Int>()
    for (p in foes) {
        if (p.x in 0f..size.width && p.y in top..size.height - bottom) continue
        val at = Offset(p.x.coerceIn(left, right), p.y.coerceIn(high, maxOf(high, low)))
        // One arrow for a whole group in the same direction.
        if (!seen.add((at.x / (34 * px)).toInt() * 1_000 + (at.y / (34 * px)).toInt())) continue
        val turn = Math.toDegrees(kotlin.math.atan2(p.y - at.y, p.x - at.x).toDouble()).toFloat() + 90f
        val path = Path().apply { along(at, turn, 7 * px, 0f).let { moveTo(it.x, it.y) }; along(at, turn, -5 * px, 6 * px).let { lineTo(it.x, it.y) }; along(at, turn, -2 * px, 0f).let { lineTo(it.x, it.y) }; along(at, turn, -5 * px, -6 * px).let { lineTo(it.x, it.y) }; close() }
        drawPath(path, Republic.Oled.copy(alpha = 0.7f), style = Stroke(3 * px)); drawPath(path, Republic.Red)
    }
}

private fun DrawScope.along(at: Offset, turn: Float, forward: Float, side: Float): Offset {
    val angle = Math.toRadians(turn - 90.0)
    val c = kotlin.math.cos(angle).toFloat()
    val s = sin(angle).toFloat()
    return Offset(at.x + c * forward - s * side, at.y + s * forward + c * side)
}

private fun charred(hull: Int): ColorFilter { val light = 0.55f + hull / 60f * 0.45f; return ColorFilter.tint(Color(light, light * 0.97f, light * 0.94f), BlendMode.Modulate) }

/** Fires on the hull, more of them the worse the damage, and sparks where a gun was lost. Their places belong to the ship and do not jump around. */
private fun DrawScope.wounds(vfx: BattleVfx, unit: TacticalUnit, at: Offset, turn: Float, length: Float, broad: Float, clock: Float, px: Float, quality: BattleQuality) {
    val count = when { unit.hullPct >= 70 -> 0; unit.hullPct >= 45 -> 2; unit.hullPct >= 25 -> 4; else -> 6 }
    val seed = unit.id.value.hashCode()
    repeat(count) { i ->
        val forward = (((seed ushr i * 3 and 15) / 15f) - 0.6f) * 0.75f
        val side = (((seed ushr (i * 2 + 5) and 15) / 15f) - 0.5f) * broad * 0.5f
        val spot = along(at, turn, forward * length, side * length)
        val size = maxOf(length * 0.15f, 7 * px) * (0.85f + 0.15f * sin(clock * 0.9f + i * 2))
        if (quality == BattleQuality.HIGH) repeat(3) { k ->
            val drift = (clock * 0.05f + k / 3f + i * 0.21f) % 1f
            stamp(vfx.smoke, along(spot, turn, -length * 0.38f * drift, 0f), size * (0.8f + 1.3f * drift), size * (0.8f + 1.3f * drift), k * 70f + i * 31f, 0.5f * (1f - drift), add = false)
        }
        // Burning: the bright moments of the fire in a loop that is different for every spot.
        stamp(vfx.fire[2 + ((clock * 0.55f + i * 1.7f).toInt() % 5)], spot, size, size, i * 63f + clock * 2f, 0.9f, add = false)
        stamp(vfx.glow(BoltTone.AMBER), spot, size * 1.4f, size * 1.4f, 0f, 0.45f + 0.2f * sin(clock * 1.3f + i))
    }
    if (length < 40 * px) return
    val profile = WeaponCatalog.of(unit.classId)
    unit.weapons.forEachIndexed { i, gun ->
        if (!gun.out) return@forEachIndexed
        val hp = profile.byId[gun.id] ?: return@forEachIndexed
        val spot = hardpointOffset(at, turn, length, broad, hp)
        val flash = sin(clock * 1.7f + i * 2.1f + seed % 7)
        stamp(vfx.smoke, spot, 7 * px, 7 * px, i * 50f, 0.5f, add = false)
        if (flash > 0.72f) stamp(vfx.glow(BoltTone.AMBER), spot, 9 * px, 9 * px, 0f, (flash - 0.72f) * 3.4f)
    }
}

private val ENGINES = floatArrayOf(-1f, 1f)
private val ONE_ENGINE = floatArrayOf(0f)

/** Below this length of a large ship in dp the view shows marks instead of pictures. */
private const val MARKS = 27f

/** Far view: a wedge whose size tells the class and whose fill tells the hull. Friend and foe differ in shape, the color only repeats it. */
private fun DrawScope.shipMark(classId: EntityId, at: Offset, turn: Float, tint: Color, hull: Int, px: Float) {
    val r = when { UnitSize.of(classId) >= 1_000f -> 9f; UnitSize.of(classId) >= 450f -> 7f; else -> 5f } * px
    val foe = tint == Republic.Red
    val path = Path().apply {
        fun go(f: Float, s: Float, first: Boolean = false) { val p = along(at, turn, f * r, s * r); if (first) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        if (foe) { go(1f, 0f, true); go(0f, 0.72f); go(-1f, 0f); go(0f, -0.72f) } else { go(1f, 0f, true); go(-0.8f, 0.72f); go(-0.45f, 0f); go(-0.8f, -0.72f) }
        close()
    }
    drawPath(path, Republic.Oled.copy(alpha = 0.85f))
    drawPath(path, tint.copy(alpha = 0.2f + 0.7f * hull.coerceIn(0, 100) / 100f))
    drawPath(path, tint, style = Stroke(1.2f * px))
}

private fun DrawScope.squadronMark(at: Offset, turn: Float, tint: Color, px: Float) = repeat(3) { i ->
    drawCircle(tint.copy(alpha = 0.9f), 1.5f * px, along(at, turn, if (i == 0) 3f * px else -2f * px, (i - 1) * 3f * px))
}

/** A squadron in the air. In formation on the way, loose and weaving as soon as it attacks. */
private fun DrawScope.wing(vfx: BattleVfx?, unit: TacticalUnit, at: Offset, turn: Float, tint: Color, picture: TacticalSprite?, loading: Boolean, scale: Float, px: Float, moving: Boolean, close: Boolean, clock: Float, quality: BattleQuality, tone: BoltTone, out: Float = 1_000f) {
    val crafts = TacticalEngine.crafts(unit)
    // One picture stands for two to four craft, depending on the chosen quality.
    val shown = when (quality) { BattleQuality.HIGH -> (crafts + 1) / 2; BattleQuality.MEDIUM -> (crafts + 2) / 3; BattleQuality.LOW -> (crafts + 3) / 4 }.coerceIn(1, 8)
    val length = shipLength(unit, scale, px) * if (shown > 5) 0.86f else 1f
    val seed = unit.id.value.hashCode()
    repeat(shown) { i ->
        val row = (i + 1) / 2
        val hand = if (i % 2 == 0) 1 else -1
        val phase = clock * (if (close) 0.42f else 0.13f) + i * 1.9f + seed % 13
        val loose = if (close) 0.85f else 0.10f
        val spot = along(at, turn, (-row * 0.85f + loose * 0.9f * sin(phase)) * length, (hand * row * 0.95f + loose * sin(phase * 0.73f + 1.3f)) * length)
        // Bank into the turn: the craft turns and shows less of its wing.
        val course = turn + (if (close) 24f else 4f) * kotlin.math.cos(phase)
        val roll = 1f - (if (close) 0.34f else 0.08f) * kotlin.math.abs(kotlin.math.cos(phase))
        // Just launched: one after the other out of the hangar, small at first.
        val born = ((out - i * 1.3f) / 7f).coerceIn(0f, 1f)
        if (born <= 0f) return@repeat
        val grown = length * (0.4f + 0.6f * born)
        if (moving && vfx != null) {
            val stern = along(spot, course, -length * 0.5f, 0f)
            stamp(vfx.bolt(if (tone == BoltTone.RED) BoltTone.AMBER else tone), along(stern, course, -length * 0.28f, 0f), length * 0.95f, length * 0.34f, course - 90f, 0.8f)
        }
        if (vfx != null && born < 1f) stamp(vfx.glow(tone), spot, length * 1.5f * (1f - born), length * 1.5f * (1f - born), 0f, 0.8f)
        if (picture != null) sprite(picture, spot, course, grown, roll = roll) else if (!loading) mark(unit.classId, spot, course, grown * 0.8f, tint)
    }
}

private fun DrawScope.drawBolt(vfx: BattleVfx, bolt: Bolt, part: Float, tone: BoltTone, place: (Float, Float) -> Offset, px: Float) {
    val length = when (bolt.caliber) { Caliber.HEAVY -> 34f; Caliber.MEDIUM -> 25f; Caliber.LIGHT -> 14f } * px
    val width = when (bolt.caliber) { Caliber.HEAVY -> 13f; Caliber.MEDIUM -> 10f; Caliber.LIGHT -> 5.5f } * px
    val start = place(bolt.startX, bolt.startY)
    val delta = place(bolt.endX, bolt.endY) - start
    val distance = delta.getDistance().coerceAtLeast(1f)
    val direction = delta / distance
    val head = start + direction * (distance * part)
    // Short even at point-blank range, and never longer than the way it has already flown.
    val shown = minOf(length, distance * 0.6f, distance * part + width * 0.4f)
    val fade = if (part <= 1f) 1f else 1f - (part - 1f) / (Bolt.MISS_END - 1f)
    val angle = Math.toDegrees(kotlin.math.atan2(direction.y, direction.x).toDouble()).toFloat()
    val aside = Offset(-direction.y, direction.x) * (width * 0.3f)
    if (bolt.caliber == Caliber.HEAVY) for (side in ENGINES) stamp(vfx.bolt(tone), head + aside * side - direction * (shown * 0.36f), shown, width, angle, fade)
    else stamp(vfx.bolt(tone), head - direction * (shown * 0.36f), shown, width, angle, fade)
    if (part < 0.22f) stamp(vfx.glow(tone), start, width * 1.6f, width * 1.6f, 0f, 1f - part / 0.22f)
}

/** What is left of a ship: plates that drift apart, glowing at first, and a thin cloud. */
private fun DrawScope.wreck(vfx: BattleVfx?, at: Offset, length: Float, seed: Int, since: Float, clock: Float, px: Float, quality: BattleQuality) {
    if (since < 4f) return
    val drift = 1f - 1f / (1f + since * 0.02f)
    val hot = (1f - since / 60f).coerceIn(0f, 1f)
    if (vfx != null && quality == BattleQuality.HIGH && since < 150f) stamp(vfx.smoke, at, length * (1.1f + drift), length * (1.1f + drift), seed % 360f, 0.55f * (1f - since / 150f), add = false)
    repeat(if (quality == BattleQuality.LOW) 4 else 9) { i ->
        val (x, y) = scatter(seed, i)
        val spot = at + Offset(x * length * (0.6f + 1.1f * drift), y * length * (0.5f + 1.0f * drift))
        val angle = (seed % 90 + i * 53 + clock * (0.5f + i % 3 * 0.4f)) * 0.01745f
        val half = Offset(kotlin.math.cos(angle), sin(angle)) * ((1.2f + i % 4 * 0.9f) * px)
        drawLine(lerp(Color(0xFF59616E), Fire, hot * 0.7f), spot - half, spot + half, (1f + i % 3 * 0.6f) * px)
    }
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
        drawCircle(Republic.Navy.copy(alpha = 0.2f), unit.range * scale, at, style = Stroke(px))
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
            if (unit.squadron) drawCircle((if (foe) Republic.Red else Republic.Navy).copy(alpha = 0.6f), 1.dp.toPx(), at) else side(at, foe, if (foe) Republic.Red else Republic.Navy, 1.dp.toPx())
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

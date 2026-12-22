package ascendancy.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import ascendancy.app.battle.*
import ascendancy.designsystem.Republic
import ascendancy.model.*
import kotlin.math.cos
import kotlin.math.sin

/**
 * Troops from above as figures of this project: people with shoulders, helmet and rifle, machines with a narrow frame, and vehicles that can be told
 * apart by hull and turret. They are general shapes and stand in for the reviewed top views that are still missing. No uniform, no droid and no
 * vehicle of a film is copied, see docs/V0.4.0_ASSET_AUDIT.md. How many figures stand follows the strength, one figure is several soldiers.
 */
private class Kit(val cloth: Color, val light: Color, val machine: Boolean)
private val Soldier = Kit(Color(0xFFB9C3CF), Color(0xFFF1F5F9), false)
private val Machine = Kit(Color(0xFF9C7F5C), Color(0xFFD9BE94), true)
private val Steel = Kit(Color(0xFF59616C), Color(0xFF98A3B0), true)
private val Iron = Color(0xFF20242B)

internal fun DrawScope.troops(pose: GroundPose, at: Offset, heading: Float, aim: Float?, scale: Float, px: Float, mine: Boolean, chosen: Boolean, clock: Float, quality: BattleQuality, picture: TacticalSprite? = null, near: Boolean = true) {
    val squad = pose.squad
    val profile = SquadCatalog.of(squad.type)
    val name = squad.type.value.substringAfter('.')
    val tint = if (!mine) Republic.Red else if (squad.commanded) Republic.Navy else Republic.Mint
    // Never smaller than a fingertip can tell apart, and growing with the map.
    val unit = maxOf(scale * 125f, 25 * px)
    ground(at, unit, tint, mine, chosen, px)
    if (pose.walking && profile.vehicle && quality != BattleQuality.LOW) repeat(4) { i ->
        val part = (clock * 0.05f + i * 0.25f) % 1f; val back = heading * 0.01745f
        drawCircle(Color(0xFF9A8F7C).copy(alpha = 0.20f * (1 - part)), unit * (0.12f + 0.2f * part), at - Offset(cos(back), sin(back)) * (unit * (0.5f + 0.6f * part)) + Offset(sin(clock + i * 2) * unit * 0.1f, cos(clock + i) * unit * 0.1f))
    }
    if (profile.vehicle && picture != null) sprite(picture, at, heading + 90f, unit * 1.5f)
    else if (profile.vehicle) vehicle(name == "aat", at, heading, aim ?: heading, unit, tint, px)
    else {
        val kit = when (name) { "b1" -> Machine; "b2", "droideka" -> Steel; else -> Soldier }
        val (rows, files) = when { name == "at-rt" -> 1 to 2; profile.kind == SquadClass.RECON -> 1 to 3; profile.kind == SquadClass.SHIELDED -> 1 to 2; profile.kind == SquadClass.HEAVY -> 2 to 2; else -> 2 to 3 }
        val count = rows * files
        val standing = ((count * squad.percent + 99) / 100).coerceIn(1, count)
        val r = unit * when { name == "at-rt" -> 0.22f; profile.kind == SquadClass.SHIELDED -> 0.19f; profile.kind == SquadClass.HEAVY -> 0.17f; else -> 0.145f }
        rotate(heading, at) {
            repeat(standing) { i ->
                val row = i / files; val file = i % files
                val step = if (pose.walking && quality != BattleQuality.LOW) clock * 1.7f + i * 1.9f else 0f
                // A loose line, not a parade: every figure has its own small offset that never changes.
                val loose = Offset(sin(i * 2.7f + squad.id.hashCode() % 7) * unit * 0.05f, cos(i * 3.9f) * unit * 0.03f)
                val spot = at + Offset(((rows - 1) / 2f - row) * unit * 0.44f, (file - (files - 1) / 2f) * unit * (if (files == 2) 0.42f else 0.34f)) + loose
                when { picture != null -> sprite(picture, spot, 90f, r * 2.6f); name == "at-rt" -> walker(spot, r, kit, tint, step, px); profile.kind == SquadClass.SHIELDED -> roller(spot, r, kit, tint, step, pose.walking, px); else -> figure(spot, r, kit, tint, step, profile.kind, px) }
            }
        }
    }
    if (squad.shield > 0) {
        val left = squad.shield / squad.shieldMax.coerceAtLeast(1).toFloat(); val bubble = unit * 0.6f
        drawCircle(Brush.radialGradient(0f to Color.Transparent, 0.62f to Color(0xFF6FB4FF).copy(alpha = 0.05f * left), 1f to Color(0xFF8CCBFF).copy(alpha = 0.34f * left), center = at, radius = bubble), bubble, at)
        val sheen = clock * 4f % 360f
        drawArc(Color(0xFFD6EEFF).copy(alpha = 0.55f * left), sheen, 50f, false, at - Offset(bubble, bubble), Size(bubble * 2, bubble * 2), style = Stroke(1.4f * px, cap = StrokeCap.Round))
        drawCircle(Color(0xFF9FD4FF).copy(alpha = 0.22f + 0.3f * left), bubble, at, style = Stroke(px))
    }
    // Strength below the squad, as soon as it is no longer full. What needs attention stands above it.
    if (chosen || near || squad.percent < 95) {
    val wide = unit * 0.86f; val bar = at + Offset(-wide / 2, unit * 0.66f)
    drawRoundRect(Republic.Oled.copy(alpha = 0.78f), bar - Offset(px, px), Size(wide + 2 * px, 4.5f * px), CornerRadius(2 * px))
    drawRoundRect(if (squad.percent > 60) Republic.Mint else if (squad.percent > 30) Republic.Amber else Republic.Red, bar, Size(wide * squad.percent / 100f, 2.5f * px), CornerRadius(px))
    }
    val head = at - Offset(0f, unit * 0.76f)
    if (squad.shaken) { for (i in 0..1) drawPath(Path().apply { val y = head.y - 5 * px + i * 5 * px; moveTo(head.x - 5 * px, y); lineTo(head.x, y + 4 * px); lineTo(head.x + 5 * px, y) }, Republic.Amber, style = Stroke(1.75f * px, cap = StrokeCap.Round)) }
    else if (squad.escort) { drawCircle(Republic.Oled, 7 * px, head); drawCircle(Republic.Mint, 7 * px, head, style = Stroke(1.5f * px)); drawCircle(Republic.Mint, 2.2f * px, head - Offset(0f, 2 * px)); drawArc(Republic.Mint, 180f, 180f, true, head + Offset(-3.5f * px, 1.5f * px), Size(7 * px, 6 * px)) }
    else if (mine && squad.rounds * 100 < squad.roundsMax * 15) for (i in -1..1) drawRoundRect(Republic.Amber, head + Offset(i * 4 * px - px, -3 * px), Size(2 * px, 7 * px), CornerRadius(px))
}

/** The mark on the ground: whose squad it is, by shape first and by color second, and whether it is chosen. */
private fun DrawScope.ground(at: Offset, unit: Float, tint: Color, mine: Boolean, chosen: Boolean, px: Float) {
    val r = unit * 0.60f
    // A soft plate. Only the chosen squads carry a ring, otherwise a dozen of them become a net of circles.
    if (mine) drawCircle(Brush.radialGradient(0f to tint.copy(alpha = 0.34f), 0.7f to tint.copy(alpha = 0.22f), 1f to tint.copy(alpha = 0f), center = at, radius = r * 1.12f), r * 1.12f, at)
    else { val d = r * 1.16f; val path = Path().apply { moveTo(at.x, at.y - d); lineTo(at.x + d, at.y); lineTo(at.x, at.y + d); lineTo(at.x - d, at.y); close() }
        drawPath(path, tint.copy(alpha = 0.20f)); drawPath(path, tint.copy(alpha = 0.42f), style = Stroke(px)) }
    if (chosen) repeat(4) { i -> drawArc(Republic.Paper, i * 90f + 20f, 50f, false, at - Offset(r * 1.16f, r * 1.16f), Size(r * 2.32f, r * 2.32f), style = Stroke(1.9f * px, cap = StrokeCap.Round)) }
}

private fun DrawScope.oval(color: Color, at: Offset, long: Float, broad: Float) = drawOval(color, at - Offset(long, broad), Size(long * 2, broad * 2))

/** One soldier or one machine that looks to the right: feet, shoulders with the color of the side, weapon in both hands, head. */
private fun DrawScope.figure(at: Offset, r: Float, kit: Kit, tint: Color, step: Float, kind: SquadClass, px: Float) {
    oval(Color.Black.copy(alpha = 0.42f), at + Offset(r * 0.35f, r * 0.42f), r * 0.75f, r * 1.05f)
    if (step != 0f) for (side in intArrayOf(-1, 1)) oval(Iron, at + Offset(sin(step * 2) * side * r * 0.62f, side * r * 0.36f), r * 0.36f, r * 0.2f)
    val heavy = kind == SquadClass.HEAVY
    if (kit.machine) {
        // A narrow frame with square shoulders.
        val broad = if (heavy) 0.95f else 0.66f
        drawRoundRect(kit.cloth.dim(0.72f), at - Offset(r * 0.42f, r * broad), Size(r * 0.84f, r * broad * 2), CornerRadius(r * 0.2f))
        drawRoundRect(kit.light, at - Offset(r * 0.22f, r * broad * 0.78f), Size(r * 0.5f, r * broad * 1.56f), CornerRadius(r * 0.16f))
        for (side in intArrayOf(-1, 1)) drawLine(kit.cloth, at + Offset(0f, side * r * broad), at + Offset(r * 0.75f, side * r * 0.34f), r * 0.26f, StrokeCap.Round)
    } else {
        if (kind == SquadClass.RECON) drawRoundRect(kit.cloth.dim(0.5f), at - Offset(r * 0.95f, r * 0.42f), Size(r * 0.6f, r * 0.84f), CornerRadius(r * 0.15f))
        oval(kit.cloth.dim(0.75f), at, r * 0.56f, r * 1.02f); oval(kit.light, at + Offset(-r * 0.04f, -r * 0.06f), r * 0.44f, r * 0.88f)
        for (side in intArrayOf(-1, 1)) drawLine(kit.cloth, at + Offset(r * 0.1f, side * r * 0.78f), at + Offset(r * 0.8f, side * r * 0.22f + r * 0.1f), r * 0.28f, StrokeCap.Round)
    }
    // The stripe on the shoulder belongs to the side and can be seen at any size.
    for (side in intArrayOf(-1, 1)) drawLine(tint, at + Offset(-r * 0.26f, side * r * 0.74f), at + Offset(r * 0.22f, side * r * 0.74f), maxOf(r * 0.30f, 0.9f * px), StrokeCap.Round)
    drawLine(Iron, at + Offset(r * 0.25f, r * 0.2f), at + Offset(r * if (kind == SquadClass.RECON) 2.15f else 1.75f, r * 0.14f), maxOf(r * if (heavy) 0.34f else 0.22f, 0.8f * px), StrokeCap.Round)
    if (kit.machine) { oval(kit.cloth, at + Offset(r * 0.12f, 0f), r * 0.44f, r * 0.24f); oval(kit.light, at + Offset(r * 0.04f, -r * 0.03f), r * 0.28f, r * 0.15f) }
    else { drawCircle(kit.cloth.dim(0.82f), r * 0.46f, at + Offset(r * 0.06f, 0f)); drawCircle(kit.light, r * 0.36f, at + Offset(r * 0.02f, -r * 0.05f)); drawArc(Iron, -48f, 96f, false, at + Offset(-r * 0.32f, -r * 0.38f), Size(r * 0.76f, r * 0.76f), style = Stroke(maxOf(r * 0.14f, 0.6f * px))) }
}

/** A light two-legged carrier with a rider. */
private fun DrawScope.walker(at: Offset, r: Float, kit: Kit, tint: Color, step: Float, px: Float) {
    oval(Color.Black.copy(alpha = 0.42f), at + Offset(r * 0.35f, r * 0.45f), r * 1.1f, r * 0.8f)
    for (side in intArrayOf(-1, 1)) { val reach = sin(step * 1.6f) * side * r * 0.5f
        drawLine(Iron, at + Offset(-r * 0.2f, side * r * 0.4f), at + Offset(reach, side * r * 0.86f), r * 0.22f, StrokeCap.Round); oval(Iron, at + Offset(reach + r * 0.12f, side * r * 0.88f), r * 0.42f, r * 0.2f) }
    drawRoundRect(kit.cloth.dim(0.55f), at - Offset(r * 0.95f, r * 0.44f), Size(r * 1.9f, r * 0.88f), CornerRadius(r * 0.36f))
    drawRoundRect(tint, at - Offset(r * 0.95f, r * 0.44f), Size(r * 1.9f, r * 0.88f), CornerRadius(r * 0.36f), style = Stroke(maxOf(1.1f * px, r * 0.1f)))
    drawLine(Iron, at + Offset(r * 0.6f, 0f), at + Offset(r * 1.55f, 0f), r * 0.2f, StrokeCap.Round)
    figure(at - Offset(r * 0.2f, 0f), r * 0.56f, kit, tint, 0f, SquadClass.INFANTRY, px)
}

/** A machine that rolls folded up and stands on three legs to fire. */
private fun DrawScope.roller(at: Offset, r: Float, kit: Kit, tint: Color, step: Float, rolling: Boolean, px: Float) {
    oval(Color.Black.copy(alpha = 0.42f), at + Offset(r * 0.3f, r * 0.4f), r, r * 0.9f)
    if (rolling) {
        drawRoundRect(kit.cloth, at - Offset(r, r * 0.42f), Size(r * 2, r * 0.84f), CornerRadius(r * 0.4f))
        repeat(4) { i -> val x = ((step * 0.5f + i * 0.5f) % 2f) - 1f; drawLine(Iron, at + Offset(x * r * 0.9f, -r * 0.36f), at + Offset(x * r * 0.9f, r * 0.36f), r * 0.12f) }
        drawRoundRect(tint, at - Offset(r, r * 0.42f), Size(r * 2, r * 0.84f), CornerRadius(r * 0.4f), style = Stroke(px))
    } else {
        for (angle in intArrayOf(180, 60, 300)) { val a = angle * 0.01745f; drawLine(Iron, at, at + Offset(cos(a), sin(a)) * (r * 1.1f), r * 0.2f, StrokeCap.Round) }
        drawCircle(kit.cloth, r * 0.62f, at); drawCircle(kit.light, r * 0.4f, at - Offset(r * 0.06f, r * 0.08f)); drawCircle(tint, r * 0.62f, at, style = Stroke(maxOf(1.1f * px, r * 0.1f)))
        for (side in intArrayOf(-1, 1)) drawLine(Iron, at + Offset(r * 0.2f, side * r * 0.56f), at + Offset(r * 1.35f, side * r * 0.5f), r * 0.24f, StrokeCap.Round)
    }
}

/** Two general types: a long tracked carrier with the gun on top, and a broad low one that glides. The turret follows the target. */
private fun DrawScope.vehicle(glider: Boolean, at: Offset, heading: Float, aim: Float, unit: Float, tint: Color, px: Float) {
    val l = unit * 0.72f; val w = unit * if (glider) 0.46f else 0.36f
    val plate = if (glider) Color(0xFF8C7C66) else Color(0xFFA8B0BA)
    fun hull(grow: Float) = Path().apply {
        val a = l * grow; val b = w * grow
        if (glider) { moveTo(at.x + a, at.y - b * 0.34f); lineTo(at.x + a, at.y + b * 0.34f); lineTo(at.x + a * 0.5f, at.y + b); lineTo(at.x - a * 0.72f, at.y + b * 0.92f); lineTo(at.x - a, at.y + b * 0.5f); lineTo(at.x - a, at.y - b * 0.5f); lineTo(at.x - a * 0.72f, at.y - b * 0.92f); lineTo(at.x + a * 0.5f, at.y - b) }
        else { moveTo(at.x + a, at.y - b * 0.52f); lineTo(at.x + a, at.y + b * 0.52f); lineTo(at.x + a * 0.78f, at.y + b * 0.8f); lineTo(at.x - a * 0.9f, at.y + b * 0.8f); lineTo(at.x - a, at.y + b * 0.55f); lineTo(at.x - a, at.y - b * 0.55f); lineTo(at.x - a * 0.9f, at.y - b * 0.8f); lineTo(at.x + a * 0.78f, at.y - b * 0.8f) }
        close() }
    val shadow = Offset(unit * 0.08f, unit * 0.10f)
    withTransform({ translate(shadow.x, shadow.y); rotate(heading, at) }) { drawPath(hull(1.06f), Color.Black.copy(alpha = 0.42f)) }
    rotate(heading, at) {
        if (!glider) for (side in intArrayOf(-1, 1)) { drawRoundRect(Iron, Offset(at.x - l * 0.96f, at.y + side * w * 0.86f - w * 0.2f), Size(l * 1.9f, w * 0.4f), CornerRadius(w * 0.16f))
            repeat(9) { i -> drawLine(Color(0xFF4A515C), Offset(at.x - l * 0.86f + i * l * 0.215f, at.y + side * w * 0.86f - w * 0.16f), Offset(at.x - l * 0.86f + i * l * 0.215f, at.y + side * w * 0.86f + w * 0.16f), 0.8f * px) } }
        drawPath(hull(1f), Brush.linearGradient(listOf(plate, plate.dim(0.55f)), at - Offset(l * 0.6f, w), at + Offset(l * 0.6f, w)))
        drawPath(hull(1f), tint, style = Stroke(1.4f * px, join = StrokeJoin.Round))
        for (x in floatArrayOf(-0.62f, 0.42f)) drawLine(plate.dim(0.4f), Offset(at.x + l * x, at.y - w * 0.62f), Offset(at.x + l * x, at.y + w * 0.62f), 0.9f * px)
        drawRoundRect(plate.dim(0.42f), Offset(at.x - l * 0.9f, at.y - w * 0.36f), Size(l * 0.2f, w * 0.72f), CornerRadius(2f * px))
        for (side in intArrayOf(-1, 1)) drawLine(tint, Offset(at.x - l * 0.45f, at.y + side * w * 0.56f), Offset(at.x + l * 0.2f, at.y + side * w * 0.56f), 1.6f * px, StrokeCap.Round)
    }
    rotate(aim, at) {
        drawLine(Iron, at, at + Offset(l * 1.28f, 0f), w * 0.26f, StrokeCap.Round); drawLine(plate.dim(0.8f), at, at + Offset(l * 1.2f, -w * 0.03f), w * 0.10f, StrokeCap.Round)
        drawCircle(Iron, w * 0.50f, at + Offset(px, 1.4f * px)); drawCircle(plate.dim(0.82f), w * 0.46f, at); drawCircle(plate, w * 0.30f, at - Offset(w * 0.06f, w * 0.06f)); drawCircle(Iron.copy(alpha = 0.7f), w * 0.11f, at - Offset(w * 0.14f, 0f))
    }
}

private fun Color.dim(part: Float) = Color(red * part, green * part, blue * part, alpha)

/** A bolt on its way over the ground: the same light as in orbit, smaller. Without the prepared pictures a short bright line. */
internal fun DrawScope.groundBolt(vfx: BattleVfx?, shot: GroundShot, part: Float, from: Offset, to: Offset, tone: BoltTone, px: Float, quality: BattleQuality) {
    val line = to - from; val distance = line.getDistance().coerceAtLeast(1f); val ahead = line / distance
    val length = minOf((if (shot.heavy) 30 else 17) * px, distance * 0.7f + 4 * px); val wide = (if (shot.heavy) 10.5f else 6f) * px
    val head = from + line * part; val angle = Math.toDegrees(kotlin.math.atan2(ahead.y, ahead.x).toDouble()).toFloat()
    if (vfx == null) { drawLine(tone.color, head - ahead * length * 0.5f, head, wide * 0.3f, StrokeCap.Round); return }
    stamp(vfx.bolt(tone), head - ahead * (length * 0.36f), length, wide, angle)
    if (shot.heavy && quality == BattleQuality.HIGH) stamp(vfx.glow(tone), head, wide * 2.4f, wide * 2.4f, 0f, 0.3f)
    if (part < 0.2f) { val rest = 1f - part / 0.2f; stamp(vfx.glow(tone), from + ahead * (3 * px), (if (shot.heavy) 20f else 10f) * px, (if (shot.heavy) 20f else 10f) * px, 0f, rest) }
}

internal fun DrawScope.impact(vfx: BattleVfx?, hit: GroundHit, at: Offset, age: Float, px: Float, quality: BattleQuality) {
    val big = if (hit.heavy) 2.1f else 1f
    val dust = Color(0xFF8E8577)
    when (hit.kind) {
        GroundHitKind.SHIELD -> { val r = (9 + 5 * age) * px * big
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0xFF9FD4FF).copy(alpha = (1 - age) * 0.6f)), at, r), r, at); drawCircle(Color(0xFFD6EEFF).copy(alpha = (1 - age) * 0.8f), r, at, style = Stroke((2.2f - 1.8f * age) * px)) }
        GroundHitKind.MISS, GroundHitKind.LOST -> if (quality != BattleQuality.LOW || hit.heavy) repeat(3) { i -> val a = (hit.x * 7 + hit.y * 3 + i * 120) * 0.01745f
            drawCircle(dust.copy(alpha = (1 - age) * 0.3f), (2f + 6 * age) * px * big, at + Offset(cos(a), sin(a)) * (age * 6 * px * big)) }
        GroundHitKind.HIT -> {
            if (vfx != null) { val size = (if (hit.heavy) 46f else 15f) * px
                stamp(vfx.fire[(age * (VfxPixels.FRAMES - 1)).toInt().coerceIn(0, VfxPixels.FRAMES - 1)], at, size * (0.8f + 0.4f * age), size * (0.8f + 0.4f * age), (hit.x + hit.y) % 360f, 1f, add = false)
                if (age < 0.35f) stamp(vfx.glow(BoltTone.AMBER), at, size * 1.7f, size * 1.7f, 0f, 1f - age / 0.35f)
            } else drawCircle(Color(0xFFFFD9A0).copy(alpha = 1 - age), (5 - 4 * age) * px * big, at)
            if (quality == BattleQuality.HIGH) for (i in 0 until if (hit.heavy) 9 else 4) {
                val angle = (hit.x * 13 + hit.y * 7 + i * 97) % 360 * 0.01745f; val ray = Offset(cos(angle), sin(angle)); val far = (3 + age * 15) * px * big * (0.6f + i % 3 * 0.25f)
                drawLine(Color(0xFFFFC470).copy(alpha = (1 - age) * 0.8f), at + ray * (far * 0.75f), at + ray * far, (1.3f - age).coerceAtLeast(0.3f) * px, StrokeCap.Round)
            }
            if (quality != BattleQuality.LOW) drawCircle(dust.copy(alpha = (1 - age) * 0.22f), (4 + 10 * age) * px * big, at)
        }
    }
}

/** Scorched earth, and where a vehicle was lost its burnt hull with smoke that drifts away. */
internal fun DrawScope.crater(vfx: BattleVfx?, scar: Scar, at: Offset, s: Float, clock: Float, px: Float, quality: BattleQuality) {
    val r = scar.size * s * 0.75f
    drawCircle(Brush.radialGradient(0f to Color(0xFF0B0A09).copy(alpha = 0.62f), 0.55f to Color(0xFF14110E).copy(alpha = 0.38f), 1f to Color.Transparent, center = at, radius = r), r, at)
    if (!scar.wreck) return
    val since = clock - scar.tick
    rotate(scar.x % 360, at) {
        drawRoundRect(Color(0xFF16130F), at - Offset(r * 0.66f, r * 0.42f), Size(r * 1.32f, r * 0.84f), CornerRadius(3 * px)); drawRoundRect(Color(0xFF3A332B), at - Offset(r * 0.5f, r * 0.3f), Size(r * 0.8f, r * 0.5f), CornerRadius(2 * px))
        drawLine(Color(0xFF0E0C0A), at, at + Offset(r * 0.95f, r * 0.2f), r * 0.14f, StrokeCap.Round)
    }
    if (vfx == null || quality == BattleQuality.LOW || since < 0) return
    val rest = (1 - since / 900f).coerceIn(0f, 1f)
    if (rest > 0.3f) { val flame = 0.8f + 0.2f * sin(clock * 0.9f); stamp(vfx.fire[2 + (clock * 0.5f).toInt().mod(5)], at, r * 0.8f * flame, r * 0.8f * flame, clock * 3f, 0.85f * rest, add = false); stamp(vfx.glow(BoltTone.AMBER), at, r * 1.6f, r * 1.6f, 0f, 0.4f * rest) }
    repeat(if (quality == BattleQuality.HIGH) 5 else 3) { i -> val part = ((since * 0.02f + i * 0.2f) % 1f)
        stamp(vfx.smoke, at + Offset(part * r * 1.5f + sin(part * 5 + i) * r * 0.15f, -part * r * 2.2f), r * (0.7f + 1.2f * part), r * (0.7f + 1.2f * part), i * 60f + since, 0.6f * (1 - part) * (0.35f + 0.65f * rest), add = false) }
}

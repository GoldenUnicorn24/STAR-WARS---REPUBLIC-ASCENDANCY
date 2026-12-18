package ascendancy.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.designsystem.*
import ascendancy.model.*
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Distinct, high-contrast tactical palette per hardpoint category (no neon overload). */
internal fun hardpointColor(category: HardpointCategory): Color = when (category) {
    HardpointCategory.HEAVY_TURBOLASER -> Republic.HardpointHeavy
    HardpointCategory.MEDIUM_TURBOLASER -> Republic.HardpointMedium
    HardpointCategory.POINT_DEFENSE -> Republic.HardpointPointDefense
    HardpointCategory.ION -> Republic.HardpointIon
    HardpointCategory.TORPEDO -> Republic.HardpointTorpedo
}

/**
 * Exact screen position of a [hardpoint] on a rendered top-down ship sprite.
 * [turnDeg] is clockwise degrees from bow-up (`0f` = bow points straight up).
 */
internal fun hardpointOffset(
    center: Offset,
    turnDeg: Float,
    lengthPx: Float,
    aspect: Float,
    hardpoint: Hardpoint,
): Offset {
    val localX = (hardpoint.normalizedX - 0.5f) * (lengthPx * aspect)
    val localY = (hardpoint.normalizedY - 0.5f) * lengthPx
    if (turnDeg == 0f) return Offset(center.x + localX, center.y + localY)
    val rad = Math.toRadians(turnDeg.toDouble())
    val c = cos(rad).toFloat()
    val s = sin(rad).toFloat()
    return Offset(center.x + localX * c - localY * s, center.y + localX * s + localY * c)
}

/** Finds the closest hardpoint within [hitRadiusPx] of [touch], or null if none is near. */
internal fun hitTestHardpoint(
    touch: Offset,
    center: Offset,
    turnDeg: Float,
    lengthPx: Float,
    aspect: Float,
    hardpoints: List<Hardpoint>,
    hitRadiusPx: Float,
): Hardpoint? = hardpoints
    .map { hp ->
        val at = hardpointOffset(center, turnDeg, lengthPx, aspect, hp)
        hp to hypot(at.x - touch.x, at.y - touch.y)
    }
    .filter { (_, dist) -> dist <= hitRadiusPx }
    .minByOrNull { (_, dist) -> dist }
    ?.first

/**
 * Draws a precision-styled hardpoint marker scaled cleanly to the hull.
 * Each category has both a distinct hue and a distinct geometric silhouette.
 */
internal fun DrawScope.drawHardpointMarker(
    at: Offset,
    hardpoint: Hardpoint,
    px: Float,
    scale: Float = 1f,
    selected: Boolean = false,
    dimmed: Boolean = false,
    out: Boolean = false,
    ammoEmpty: Boolean = false,
    cooldownFraction: Float = 0f,
) {
    val tint = hardpointColor(hardpoint.category)
    val s = scale.coerceIn(0.55f, 1.25f)
    val alpha = when {
        out -> 0.28f
        ammoEmpty -> 0.4f
        dimmed -> 0.34f
        else -> 1f
    }

    if (selected) {
        drawCircle(tint.copy(alpha = 0.20f), 8.2f * px * s, at)
        drawCircle(tint.copy(alpha = 0.92f), 5.8f * px * s, at, style = Stroke(1.3f * px))
    }

    // Compact dark backing plate ensures crisp readability over bright Republic hull armor.
    val halo = when (hardpoint.category) {
        HardpointCategory.HEAVY_TURBOLASER -> 4.0f
        HardpointCategory.TORPEDO, HardpointCategory.ION -> 3.5f
        else -> 3.2f
    } * px * s
    drawCircle(Republic.Oled.copy(alpha = if (dimmed || out) 0.45f else 0.86f), halo, at)

    // Live reload progress ring during active battle.
    if (!out && !ammoEmpty && cooldownFraction > 0.01f && !dimmed) {
        val r = halo + 1.3f * px * s
        drawArc(
            tint.copy(alpha = 0.72f),
            startAngle = -90f,
            sweepAngle = 360f * (1f - cooldownFraction.coerceIn(0f, 1f)),
            useCenter = false,
            topLeft = at - Offset(r, r),
            size = Size(r * 2, r * 2),
            style = Stroke(1.0f * px, cap = StrokeCap.Round),
        )
    }

    val color = tint.copy(alpha = alpha)
    when (hardpoint.category) {
        HardpointCategory.HEAVY_TURBOLASER -> {
            val r = 2.9f * px * s
            val diamond = Path().apply {
                moveTo(at.x, at.y - r)
                lineTo(at.x + r, at.y)
                lineTo(at.x, at.y + r)
                lineTo(at.x - r, at.y)
                close()
            }
            drawPath(diamond, color, style = Fill)
            if (!out && !dimmed) drawCircle(Color.White.copy(alpha = 0.9f), 0.95f * px * s, at)
        }
        HardpointCategory.MEDIUM_TURBOLASER -> {
            drawCircle(color, 2.2f * px * s, at, style = Fill)
            if (!out && !dimmed) drawCircle(Color.White.copy(alpha = 0.55f), 0.7f * px * s, at)
        }
        HardpointCategory.POINT_DEFENSE -> {
            drawCircle(color, 2.0f * px * s, at, style = Stroke(1.2f * px * s))
        }
        HardpointCategory.ION -> {
            drawCircle(color, 2.35f * px * s, at, style = Stroke(1.15f * px * s))
            drawCircle(Republic.HardpointIonCore.copy(alpha = alpha), 0.95f * px * s, at, style = Fill)
        }
        HardpointCategory.TORPEDO -> {
            val half = 2.05f * px * s
            drawRect(color, at - Offset(half, half), Size(half * 2, half * 2), style = Fill)
            drawRect(Republic.Oled.copy(alpha = alpha * 0.65f), at - Offset(half * 0.42f, half * 0.42f), Size(half * 0.84f, half * 0.84f))
        }
    }

    if (out) {
        val r = 2.6f * px * s
        drawLine(Republic.Red.copy(alpha = 0.9f), at + Offset(-r, -r), at + Offset(r, r), 1.2f * px)
        drawLine(Republic.Red.copy(alpha = 0.9f), at + Offset(r, -r), at + Offset(-r, r), 1.2f * px)
    }
}

/**
 * Draws the firing sector arc and range boundary for a selected [hardpoint], originating from [origin].
 * [turnDeg] is ship clockwise rotation from bow-up (`0f` = bow points straight up).
 */
internal fun DrawScope.drawHardpointSector(
    origin: Offset,
    turnDeg: Float,
    radiusPx: Float,
    hardpoint: Hardpoint,
    px: Float,
) {
    if (radiusPx <= 4f) return
    val tint = hardpointColor(hardpoint.category)
    val startDeg = turnDeg - 90f + hardpoint.arcStartDeg
    val sweepDeg = hardpoint.arcSpanDeg.toFloat()
    val box = Size(radiusPx * 2, radiusPx * 2)
    val topLeft = origin - Offset(radiusPx, radiusPx)

    // Translucent sector wedge fill
    drawArc(tint.copy(alpha = 0.12f), startDeg, sweepDeg, useCenter = sweepDeg < 360f, topLeft = topLeft, size = box)

    // Inner mid-range reference arc (50% reach)
    val mid = radiusPx * 0.5f
    drawArc(
        tint.copy(alpha = 0.24f), startDeg, sweepDeg, useCenter = false,
        topLeft = origin - Offset(mid, mid), size = Size(mid * 2, mid * 2),
        style = Stroke(0.9f * px, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * px, 5 * px))),
    )

    // Outer maximum range arc
    drawArc(
        tint.copy(alpha = 0.80f), startDeg, sweepDeg, useCenter = false,
        topLeft = topLeft, size = box,
        style = Stroke(1.5f * px, cap = StrokeCap.Round),
    )

    // Crisp radial sector boundaries for non-360° emplacements
    if (sweepDeg < 359.5f) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(5 * px, 4 * px))
        for (edge in listOf(startDeg, startDeg + sweepDeg)) {
            val rad = Math.toRadians(edge.toDouble())
            val end = Offset(origin.x + cos(rad).toFloat() * radiusPx, origin.y + sin(rad).toFloat() * radiusPx)
            drawLine(tint.copy(alpha = 0.55f), origin, end, 1.1f * px, pathEffect = dash)
        }
    }
}

/** Tiny vector legend chip matching the exact canvas glyph for a [HardpointCategory]. */
@Composable
internal fun HardpointLegendChip(category: HardpointCategory, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Canvas(Modifier.size(12.dp)) {
            drawHardpointMarker(
                at = Offset(size.width / 2f, size.height / 2f),
                hardpoint = Hardpoint(
                    id = "", name = "", weaponType = WeaponType.HEAVY_TURBOLASER, category = category,
                    mountPosition = MountPosition.DORSAL, normalizedX = 0.5f, normalizedY = 0.5f,
                    arcStartDeg = 0, arcEndDeg = 90, range = 1000, cooldown = 10, targetTypes = TargetType.CAPITAL,
                ),
                px = 1.dp.toPx(),
                scale = 0.95f,
            )
        }
        Text(
            "${category.short} ($count)",
            style = MaterialTheme.typography.labelSmall,
            color = Republic.Muted,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Compact, high-craft telemetry card shown when a hardpoint is tapped in either the
 * 2D ship blueprint (`ShipArmament`) or the live 2D tactical screen (`TacticalScreen`).
 */
@Composable
internal fun HardpointInspectorCard(
    hardpoint: Hardpoint,
    liveState: BatteryState? = null,
    supplyPct: Int = 100,
    targetName: String? = null,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    val tint = hardpointColor(hardpoint.category)
    val cooldownSec = "%.1f".format(Locale.GERMANY, hardpoint.cooldown / 10f)
    val liveRemainingSec = liveState?.let { "%.1f".format(Locale.GERMANY, it.cooldown / 10f) }

    val (statusLabel, statusTint) = when {
        liveState == null -> "Einsatzbereit" to Republic.Mint
        liveState.out -> "Ausgefallen" to Republic.Red
        hardpoint.ammo > 0 && liveState.ammo < hardpoint.barrels -> "Keine Munition" to Republic.Amber
        liveState.cooldown > 0 -> "Lädt $liveRemainingSec s" to Republic.Amber
        else -> "Feuerbereit" to Republic.Mint
    }

    val ammoText = when {
        hardpoint.ammo <= 0 -> "Energie"
        liveState != null -> "${liveState.ammo} / ${hardpoint.ammo}"
        else -> "${hardpoint.ammo * supplyPct / 100} / ${hardpoint.ammo}"
    }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("hardpoint_inspector"),
        shape = Republic.Corner,
        color = Republic.Base.copy(alpha = 0.95f),
        border = BorderStroke(0.85.dp, tint.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Canvas(Modifier.size(16.dp)) {
                    drawHardpointMarker(
                        at = Offset(size.width / 2f, size.height / 2f),
                        hardpoint = hardpoint,
                        px = 1.dp.toPx(),
                        scale = 1.1f,
                        out = liveState?.out == true,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        hardpoint.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Republic.Paper,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${hardpoint.weaponType.label} · ${hardpoint.mountPosition.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Republic.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(shape = Republic.Pill, color = statusTint.copy(alpha = 0.16f)) {
                    Text(
                        statusLabel,
                        Modifier.padding(horizontal = 8.dp, vertical = 3.dp).testTag("hardpoint_status"),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusTint,
                        maxLines = 1,
                    )
                }
                if (onClose != null) {
                    IconButton(onClose, Modifier.size(32.dp).testTag("hardpoint_close")) {
                        Icon(Glyphs.Close, "Hardpoint schließen", Modifier.size(16.dp), tint = Republic.Muted)
                    }
                }
            }

            if (liveState != null && !liveState.out && liveState.cooldown > 0) {
                val progress = 1f - liveState.cooldown.toFloat() / hardpoint.cooldown.coerceAtLeast(1)
                Box(Modifier.fillMaxWidth().height(2.5.dp).background(Republic.Elevated)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).background(tint))
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HardpointStat("Zieltyp", hardpoint.targetTypes.label, Modifier.weight(1.3f))
                HardpointStat("Sektor", hardpoint.sectorLabel(), Modifier.weight(1.25f))
                HardpointStat("Reichweite", number(hardpoint.range.toLong()), Modifier.weight(0.85f))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HardpointStat("Feuertakt", "$cooldownSec s", Modifier.weight(1f))
                HardpointStat("Salve", "${hardpoint.barrels} × ${hardpoint.damage}", Modifier.weight(1f))
                HardpointStat(if (hardpoint.ammo > 0) "Munition" else "Versorgung", ammoText, Modifier.weight(1f))
            }

            if (targetName != null) {
                Text(
                    "Aktives Ziel: $targetName",
                    style = MaterialTheme.typography.labelSmall,
                    color = Republic.Blue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HardpointStat(label: String, value: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.labelMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

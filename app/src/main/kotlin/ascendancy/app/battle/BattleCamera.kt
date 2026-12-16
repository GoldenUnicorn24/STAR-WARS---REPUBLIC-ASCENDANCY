package ascendancy.app.battle

import kotlin.math.atan2

/**
 * The only translation between the battlefield and the screen. Drawing, touching and order markers all use it.
 *
 * The battlefield itself is 16,000 wide and 9,000 high and stays that way. On an upright screen the view is turned by
 * a quarter, with the player's side at the bottom, so ranges, speeds and positions in the rules are not affected.
 */
data class BattleCamera(
    val width: Float, val height: Float, val top: Float, val bottom: Float,
    val playerAttacks: Boolean, val scale: Float, val centerX: Float, val centerY: Float,
) {
    val upright get() = height >= width
    private val middleX get() = width / 2
    private val middleY get() = top + (height - top - bottom) / 2

    private fun turnX(x: Float, y: Float) = if (!upright) (if (playerAttacks) x else -x) else if (playerAttacks) y else -y
    private fun turnY(x: Float, y: Float) = if (!upright) (if (playerAttacks) y else -y) else if (playerAttacks) -x else x

    fun screenX(x: Float, y: Float) = middleX + turnX(x - centerX, y - centerY) * scale
    fun screenY(x: Float, y: Float) = middleY + turnY(x - centerX, y - centerY) * scale

    fun world(screenX: Float, screenY: Float): Pair<Float, Float> {
        val u = (screenX - middleX) / scale
        val v = (screenY - middleY) / scale
        val (x, y) = if (!upright) (if (playerAttacks) u to v else -u to -v) else if (playerAttacks) -v to u else v to -u
        return x + centerX to y + centerY
    }

    /** Degrees to turn a picture whose nose points up, so that it faces along a battlefield heading. */
    fun rotation(headingX: Float, headingY: Float): Float =
        Math.toDegrees(atan2(turnY(headingX, headingY).toDouble(), turnX(headingX, headingY).toDouble())).toFloat() + 90f

    /** Moves the view with the finger and keeps the battlefield in reach. */
    fun dragged(dx: Float, dy: Float, fieldWidth: Int, fieldHeight: Int): BattleCamera {
        val (x, y) = world(middleX - dx, middleY - dy)
        return copy(centerX = x.coerceIn(0f, fieldWidth.toFloat()), centerY = y.coerceIn(0f, fieldHeight.toFloat()))
    }

    /** Zooms around a point: whatever lies under the fingers stays there. */
    fun zoomed(factor: Float, atX: Float, atY: Float, smallest: Float, largest: Float): BattleCamera {
        val (x, y) = world(atX, atY)
        val next = copy(scale = (scale * factor).coerceIn(smallest, largest))
        val (nx, ny) = next.world(atX, atY)
        return next.copy(centerX = centerX + x - nx, centerY = centerY + y - ny)
    }

    companion object {
        /** A view that contains all points with some room around them. */
        fun fit(width: Float, height: Float, top: Float, bottom: Float, playerAttacks: Boolean, points: List<Pair<Float, Float>>, margin: Float, closest: Float): BattleCamera {
            val upright = height >= width
            val minX = points.minOfOrNull { it.first } ?: 0f
            val maxX = points.maxOfOrNull { it.first } ?: 1f
            val minY = points.minOfOrNull { it.second } ?: 0f
            val maxY = points.maxOfOrNull { it.second } ?: 1f
            val along = maxX - minX + margin * 2
            val across = maxY - minY + margin * 2
            val free = (height - top - bottom).coerceAtLeast(1f)
            val scale = minOf(width.coerceAtLeast(1f) / if (upright) across else along, free / if (upright) along else across, closest)
            return BattleCamera(width, height, top, bottom, playerAttacks, scale, (minX + maxX) / 2, (minY + maxY) / 2)
        }
    }
}

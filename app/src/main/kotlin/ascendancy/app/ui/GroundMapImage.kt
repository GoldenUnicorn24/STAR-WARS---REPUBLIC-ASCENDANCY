package ascendancy.app.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import ascendancy.app.battle.GroundPixels
import ascendancy.model.GroundSession

/** The map of one battle as a picture. Painted once when the battle opens, afterwards it is only moved. See [GroundPixels] for how it is made. */
internal object GroundMapImage {
    /** Rough and there at once, so that nobody looks at an empty field while the fine picture is being painted. */
    const val FIRST = 10

    /** [tile] is the width of one field in pixels. */
    fun render(session: GroundSession, tile: Int): ImageBitmap {
        val p = GroundPixels.paint(session.biome, tile) { x, y -> session.terrain(x, y) }
        return Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

package ascendancy.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import ascendancy.model.CommanderPortrait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Base64

object PortraitImporter {
    suspend fun crop(resolver: ContentResolver, uri: Uri): CommanderPortrait = withContext(Dispatchers.IO) {
        val bytes = checkNotNull(resolver.openInputStream(uri)).use { it.readBounded(12 * 1024 * 1024) }
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
        require(info.outWidth in 64..16_384 && info.outHeight in 64..16_384) { "Bildgröße wird nicht unterstützt." }
        var sample = 1
        val longest = maxOf(info.outWidth, info.outHeight)
        while (longest / sample > 1600) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val source = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
            "Das Bild konnte nicht geöffnet werden."
        }
        val exif = ExifInterface(bytes.inputStream())
        val side = minOf(source.width, source.height)
        val transform = Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        val crop = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side, transform, true)
        val pixelSize = minOf(side, 512)
        val scaled = Bitmap.createScaledBitmap(crop, pixelSize, pixelSize, true)
        val output = ByteArrayOutputStream()
        // JPEG encoding writes a pixel copy and discards all original metadata.
        check(scaled.compress(Bitmap.CompressFormat.JPEG, 86, output))
        if (scaled !== crop) scaled.recycle()
        if (crop !== source) crop.recycle()
        source.recycle()
        CommanderPortrait(Base64.getEncoder().encodeToString(output.toByteArray()))
    }
}

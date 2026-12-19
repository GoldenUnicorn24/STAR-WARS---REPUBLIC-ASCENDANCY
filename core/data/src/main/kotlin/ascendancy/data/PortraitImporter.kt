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
import kotlin.math.roundToInt

object PortraitImporter {
    /** Decodes and normalizes EXIF orientation into a memory-safe working bitmap for interactive pan/zoom cropping. */
    suspend fun decodeForCrop(resolver: ContentResolver, uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val bytes = checkNotNull(resolver.openInputStream(uri)).use { it.readBounded(12 * 1024 * 1024) }
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
        require(info.outWidth in 64..16_384 && info.outHeight in 64..16_384) { "Bildgröße wird nicht unterstützt." }
        require(info.outMimeType in setOf("image/jpeg", "image/png", "image/webp", "image/heif", "image/heic", "image/avif")) {
            "Bildformat wird nicht unterstützt."
        }
        var sample = 1
        val longest = maxOf(info.outWidth, info.outHeight)
        while (longest / sample > 1280) sample *= 2
        require(minOf(info.outWidth, info.outHeight) / sample >= 32) { "Bild ist zu schmal für den Zuschnitt." }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val source = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
            "Das Bild konnte nicht geöffnet werden."
        }
        val exif = ExifInterface(bytes.inputStream())
        val needsTransform = exif.isFlipped || exif.rotationDegrees != 0
        if (!needsTransform) return@withContext source
        val transform = Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        val oriented = Bitmap.createBitmap(source, 0, 0, source.width, source.height, transform, true)
        if (oriented !== source) source.recycle()
        oriented
    }

    fun cropBounds(source: Bitmap, centerX: Float, centerY: Float, zoom: Float, aspect: Float = 1f): android.graphics.Rect {
        val clampedZoom = zoom.coerceIn(1f, 4f)
        val cropHeight = (minOf(source.height.toFloat(), source.width / aspect) / clampedZoom)
            .roundToInt().coerceIn(minOf(32, source.height, (source.width / aspect).toInt()), source.height)
        val cropWidth = (cropHeight * aspect).roundToInt().coerceIn(1, source.width)
        val left = (centerX.coerceIn(0f, 1f) * source.width - cropWidth / 2f)
            .roundToInt().coerceIn(0, source.width - cropWidth)
        val top = (centerY.coerceIn(0f, 1f) * source.height - cropHeight / 2f)
            .roundToInt().coerceIn(0, source.height - cropHeight)
        return android.graphics.Rect(left, top, left + cropWidth, top + cropHeight)
    }

    /** Re-encodes a crop at up to 512px per side, without metadata. */
    suspend fun encodeCrop(
        source: Bitmap,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        zoom: Float = 1f,
        aspect: Float = 1f,
    ): CommanderPortrait = withContext(Dispatchers.IO) {
        val bounds = cropBounds(source, centerX, centerY, zoom, aspect)
        val cropped = Bitmap.createBitmap(source, bounds.left, bounds.top, bounds.width(), bounds.height())
        val ratio = minOf(1f, 512f / maxOf(cropped.width, cropped.height))
        val scaled = if (ratio == 1f) cropped else Bitmap.createScaledBitmap(
            cropped, (cropped.width * ratio).roundToInt().coerceAtLeast(1),
            (cropped.height * ratio).roundToInt().coerceAtLeast(1), true,
        )
        try {
            val output = ByteArrayOutputStream()
            check(scaled.compress(Bitmap.CompressFormat.JPEG, 86, output))
            require(output.size() <= 288_000) { "Bild überschreitet das Speicherlimit." }
            CommanderPortrait(Base64.getEncoder().encodeToString(output.toByteArray()))
        } finally {
            if (scaled !== cropped) scaled.recycle()
            if (cropped !== source) cropped.recycle()
        }
    }

    /** Convenience center-crop entry point preserved for direct callers. */
    suspend fun crop(resolver: ContentResolver, uri: Uri): CommanderPortrait {
        val oriented = decodeForCrop(resolver, uri)
        return try {
            encodeCrop(oriented, centerX = 0.5f, centerY = 0.5f, zoom = 1f)
        } finally {
            oriented.recycle()
        }
    }
}

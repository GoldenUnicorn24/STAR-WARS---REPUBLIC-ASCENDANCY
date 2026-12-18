package ascendancy.app.update

/**
 * Comparable semantic version supporting 3- or 4-part numeric versions (e.g. 0.4.3, 0.4.3.1, v0.5.0-rc.1).
 */
data class SemanticVersion(
    val parts: List<Int>,
    val preRelease: String? = null,
) : Comparable<SemanticVersion> {

    override fun compareTo(other: SemanticVersion): Int {
        val maxLen = maxOf(parts.size, other.parts.size)
        for (i in 0 until maxLen) {
            val a = parts.getOrElse(i) { 0 }
            val b = other.parts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return when {
            preRelease == null && other.preRelease == null -> 0
            preRelease == null -> 1
            other.preRelease == null -> -1
            else -> preRelease.compareTo(other.preRelease)
        }
    }

    override fun toString(): String = buildString {
        append(parts.joinToString("."))
        if (!preRelease.isNullOrBlank()) {
            append('-')
            append(preRelease)
        }
    }

    companion object {
        private val PATTERN = Regex("""^v?(\d+(?:\.\d+){1,3})(?:-([0-9A-Za-z.-]+))?$""")

        fun parseOrNull(raw: String?): SemanticVersion? {
            val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val match = PATTERN.matchEntire(trimmed) ?: return null
            val nums = match.groupValues[1].split('.').mapNotNull { it.toIntOrNull() }
            if (nums.size < 2) return null
            val pre = match.groupValues[2].takeIf { it.isNotBlank() }
            return SemanticVersion(nums, pre)
        }

        fun isNewer(candidate: String, installed: String): Boolean {
            val c = parseOrNull(candidate) ?: return false
            val i = parseOrNull(installed) ?: return false
            return c > i
        }
    }
}

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Int?,
    val title: String,
    val releaseNotes: String,
    val publishedAt: String?,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256AssetUrl: String?,
    val inlineSha256: String?,
    val htmlUrl: String?,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(
        val installedVersion: String,
        val message: String = "Deine Installation ist aktuell.",
        val checkedAtMs: Long = System.currentTimeMillis(),
    ) : UpdateState

    data class UpdateAvailable(
        val release: ReleaseInfo,
        val dismissed: Boolean = false,
    ) : UpdateState

    data class Downloading(
        val release: ReleaseInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long,
    ) : UpdateState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class Verifying(
        val release: ReleaseInfo,
        val stage: String,
    ) : UpdateState

    data class ReadyToInstall(
        val release: ReleaseInfo,
        val apkFilePath: String,
        val verifiedSha256: String,
        val signatureVerified: Boolean,
    ) : UpdateState

    data class Error(
        val message: String,
        val offline: Boolean = false,
        val retryable: Boolean = true,
    ) : UpdateState
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "Unbekannt"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(java.util.Locale.GERMAN, "%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format(java.util.Locale.GERMAN, "%.1f MB", mb)
}

package ascendancy.app.update

import org.json.JSONObject

/**
 * Parses public GitHub Releases API JSON without requiring any authentication token.
 */
object GitHubReleaseParser {
    private val SHA256_REGEX = Regex("""\b([0-9a-fA-F]{64})\b""")
    private val VERSION_CODE_REGEX = Regex("""(?:versionCode\s*[:=]?\s*|[-_]b)(\d+)""", RegexOption.IGNORE_CASE)

    fun parseLatestRelease(jsonText: String): ReleaseInfo? {
        val root = JSONObject(jsonText)
        if (root.optBoolean("draft", false)) return null
        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null

        val versionName = tagName.removePrefix("v").removePrefix("V")
        val title = root.optString("name", "").trim().ifEmpty { "Version $versionName" }
        val body = root.optString("body", "").trim()
        val publishedAt = root.optString("published_at", "").trim().ifEmpty { null }
        val htmlUrl = root.optString("html_url", "").trim().ifEmpty { null }

        val assets = root.optJSONArray("assets") ?: return null
        var apkName: String? = null
        var apkUrl: String? = null
        var apkSize = 0L
        var shaAssetUrl: String? = null

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "").trim()
            val url = asset.optString("browser_download_url", "").trim()
            val size = asset.optLong("size", 0L)
            if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                // Prefer release APK over debug APK if multiple exist
                val isRelease = name.contains("release", ignoreCase = true)
                if (apkUrl == null || isRelease) {
                    apkName = name
                    apkUrl = url
                    apkSize = size
                }
            } else if (name.endsWith(".sha256", ignoreCase = true) && url.startsWith("https://")) {
                if (shaAssetUrl == null || name.contains("release", ignoreCase = true)) {
                    shaAssetUrl = url
                }
            }
        }

        val resolvedApkName = apkName ?: return null
        val resolvedApkUrl = apkUrl ?: return null

        val versionCode = VERSION_CODE_REGEX.find(resolvedApkName)?.groupValues?.get(1)?.toIntOrNull()
            ?: VERSION_CODE_REGEX.find(body)?.groupValues?.get(1)?.toIntOrNull()

        val inlineSha = extractSha256FromText(body)

        return ReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            versionCode = versionCode,
            title = title,
            releaseNotes = body.ifEmpty { "Keine Release Notes hinterlegt." },
            publishedAt = publishedAt,
            apkName = resolvedApkName,
            apkDownloadUrl = resolvedApkUrl,
            apkSizeBytes = apkSize,
            sha256AssetUrl = shaAssetUrl,
            inlineSha256 = inlineSha,
            htmlUrl = htmlUrl,
        )
    }

    fun parseSha256File(text: String, expectedFileName: String? = null): String? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (expectedFileName != null) {
            val matchingLine = lines.firstOrNull { it.contains(expectedFileName, ignoreCase = true) }
            if (matchingLine != null) {
                return SHA256_REGEX.find(matchingLine)?.groupValues?.get(1)?.lowercase()
            }
        }
        return lines.firstNotNullOfOrNull { SHA256_REGEX.find(it)?.groupValues?.get(1)?.lowercase() }
    }

    fun extractSha256FromText(text: String): String? {
        val labeled = Regex("""SHA-?256[^0-9a-fA-F]{0,16}([0-9a-fA-F]{64})""", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.lowercase()
        return labeled
    }
}

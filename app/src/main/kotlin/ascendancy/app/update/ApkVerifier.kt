package ascendancy.app.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

data class ApkVerificationResult(
    val ok: Boolean,
    val sha256: String,
    val signatureMatched: Boolean,
    val errorMessage: String? = null,
)

/**
 * Verifies downloaded APK integrity (SHA-256 checksum), package identity,
 * monotonic versionCode, and signing certificate match against the installed app.
 */
object ApkVerifier {

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256Matches(actualHex: String, expectedHex: String): Boolean {
        val a = actualHex.trim().lowercase()
        val b = expectedHex.replace(":", "").trim().lowercase()
        if (a.length != 64 || b.length != 64) return false
        return MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
    }

    fun verifyDownloadedApk(
        context: Context,
        apkFile: File,
        expectedSha256: String?,
        installedVersionCode: Long,
        expectedPackageName: String = context.packageName,
    ): ApkVerificationResult {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerificationResult(false, "", false, "Heruntergeladene APK-Datei fehlt oder ist leer.")
        }

        val actualSha = computeSha256(apkFile)
        if (!expectedSha256.isNullOrBlank()) {
            if (!sha256Matches(actualSha, expectedSha256)) {
                return ApkVerificationResult(
                    ok = false,
                    sha256 = actualSha,
                    signatureMatched = false,
                    errorMessage = "SHA-256-Prüfsumme der APK stimmt nicht mit dem Release überein.",
                )
            }
        } else {
            return ApkVerificationResult(
                ok = false,
                sha256 = actualSha,
                signatureMatched = false,
                errorMessage = "Keine SHA-256-Prüfsumme im Release vorhanden. Installation abgelehnt.",
            )
        }

        val pm = context.packageManager
        val archiveInfo = readArchivePackageInfo(pm, apkFile)
            ?: return ApkVerificationResult(
                ok = false,
                sha256 = actualSha,
                signatureMatched = false,
                errorMessage = "APK-Paket konnte nicht gelesen werden.",
            )

        if (archiveInfo.packageName != expectedPackageName) {
            return ApkVerificationResult(
                ok = false,
                sha256 = actualSha,
                signatureMatched = false,
                errorMessage = "Paketidentität weicht ab (${archiveInfo.packageName} != $expectedPackageName).",
            )
        }

        val archiveVersionCode = readVersionCode(archiveInfo)
        if (archiveVersionCode <= installedVersionCode) {
            return ApkVerificationResult(
                ok = false,
                sha256 = actualSha,
                signatureMatched = false,
                errorMessage = "APK-Buildnummer ($archiveVersionCode) ist nicht neuer als installiert ($installedVersionCode).",
            )
        }

        val installedCerts = extractInstalledCertSha256(pm, expectedPackageName)
        val archiveCerts = extractCertSha256(archiveInfo)
        if (installedCerts.isEmpty() || archiveCerts.isEmpty() || installedCerts.intersect(archiveCerts).isEmpty()) {
            return ApkVerificationResult(
                ok = false,
                sha256 = actualSha,
                signatureMatched = false,
                errorMessage = "APK-Signatur stimmt nicht mit der installierten App überein. Installation blockiert.",
            )
        }

        return ApkVerificationResult(
            ok = true,
            sha256 = actualSha,
            signatureMatched = true,
            errorMessage = null,
        )
    }

    @Suppress("DEPRECATION")
    fun extractInstalledCertSha256(pm: PackageManager, packageName: String): Set<String> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val info = try {
            pm.getPackageInfo(packageName, flags)
        } catch (_: Exception) {
            null
        } ?: return emptySet()
        return extractCertSha256(info)
    }

    @Suppress("DEPRECATION")
    private fun readArchivePackageInfo(pm: PackageManager, apkFile: File): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
    }

    @Suppress("DEPRECATION")
    private fun readVersionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun extractCertSha256(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            if (signingInfo == null) emptyArray()
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            info.signatures ?: emptyArray()
        }
        return signatures.map { sig ->
            val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            digest.joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}

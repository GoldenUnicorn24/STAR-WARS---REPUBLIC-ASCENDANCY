package ascendancy.app

import android.app.Instrumentation
import android.graphics.Bitmap
import android.os.ParcelFileDescriptor
import org.junit.Assert.assertTrue
import java.io.File

internal fun captureQaScreenshot(instrumentation: Instrumentation, name: String) {
    // The picture shows the page after its last transition, not the one before.
    instrumentation.waitForIdleSync()
    android.os.SystemClock.sleep(450)
    val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "takeScreenshot returned null for $name" }
    val extDir = checkNotNull(instrumentation.targetContext.getExternalFilesDir("design-qa")).apply { mkdirs() }
    val tmp = File(extDir, "$name.png")
    tmp.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    image.recycle()
    // executeShellCommand executes binaries directly without sh -c, so run mkdir and cp separately.
    runShell(instrumentation, "mkdir -p /data/local/tmp/design-qa")
    runShell(instrumentation, "cp ${tmp.absolutePath} /data/local/tmp/design-qa/$name.png")
    // Strict: stat prints only the byte size on success; a missing file yields an error text, which is not a number.
    val size = runShell(instrumentation, "stat -c %s /data/local/tmp/design-qa/$name.png").trim().toLongOrNull() ?: -1L
    assertTrue("Screenshot not persisted to /data/local/tmp/design-qa/$name.png (size=$size)", size > 0L)
    tmp.delete()
}

private fun runShell(instrumentation: Instrumentation, cmd: String): String =
    instrumentation.uiAutomation.executeShellCommand(cmd).use { pfd ->
        ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().readText()
    }

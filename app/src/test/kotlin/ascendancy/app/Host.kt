package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.junit.rules.ExternalResource
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** The test host: a JVM without a phone. Time passes when the test says so. */
internal object Host {
    const val PATIENCE = 60_000L
    fun fresh(): ExternalResource = FreshAppRule()
    fun idle() = ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    /** A sheet is a window of its own and gets the gesture first. */
    fun <A : ComponentActivity> back(compose: AndroidComposeTestRule<*, A>) = compose.runOnUiThread { val sheet = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (sheet != null && sheet.isShowing) (sheet as? androidx.activity.ComponentDialog)?.onBackPressedDispatcher?.onBackPressed() ?: sheet.cancel() else compose.activity.onBackPressedDispatcher.onBackPressed() }
    fun typed(compose: AndroidComposeTestRule<*, *>) = compose.waitForIdle()
    fun breath(compose: AndroidComposeTestRule<*, *>) = (compose as androidx.compose.ui.test.junit4.ComposeTestRule).breath()
    /** Pictures of the test host, not of a device. */
    fun <A : ComponentActivity> shot(compose: AndroidComposeTestRule<*, A>, name: String) {
        if (System.getProperty("captureQa") != "true") return
        repeat(6) { Thread.sleep(60); idle(); compose.waitForIdle() }
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { val c = Canvas(it); root.draw(c); org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { d -> d.isShowing }?.window?.decorView?.let { sheet -> c.drawColor(0x99000000.toInt()); sheet.draw(c) } } }
        File(File(System.getProperty("captureQaDir") ?: "build/ui-110").apply { mkdirs() }, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

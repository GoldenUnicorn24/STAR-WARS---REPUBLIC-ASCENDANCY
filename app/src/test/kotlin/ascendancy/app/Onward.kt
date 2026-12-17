package ascendancy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * One step of the way into a campaign, for tests that are about something else. In about one of a thousand starts the injected tap is lost
 * before it reaches the first pointer handler of the page (docs/V0.3.6_TEST_REPORT.md). It is then repeated once, and the log says so.
 * Tests about buttons and the setup itself tap exactly once and do not use this.
 */
internal fun ComposeTestRule.onward(from: String, to: String) {
    fun shown(tag: String) = onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
    fun arrives(millis: Long) = runCatching { waitUntil(millis) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); shown(to) } }.isSuccess
    onNodeWithTag(from).performClick()
    if (arrives(10_000)) return
    check(shown(from)) { "$from is gone, but $to did not appear" }
    println("MESSWERT | TIPP VERLOREN | $from")
    onNodeWithTag(from).assertIsEnabled().performClick()
    check(arrives(20_000)) { "$to did not appear after two taps on $from" }
}

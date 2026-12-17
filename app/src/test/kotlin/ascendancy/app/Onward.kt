package ascendancy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** One step of the way into a campaign, for tests that are about something else. Exactly one tap, then the next page has to appear. */
internal fun ComposeTestRule.onward(from: String, to: String) {
    onNodeWithTag(from).assertIsEnabled().performClick()
    runCatching { waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); onAllNodes(hasTestTag(to)).fetchSemanticsNodes().isNotEmpty() } }
        .onFailure { throw AssertionError("$to did not appear after one tap on $from", it) }
}

package ascendancy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** One step of the way into a campaign, for tests that are about something else. Exactly one tap, then the next page has to appear. */
internal fun ComposeTestRule.onward(from: String, to: String) {
    // A card further down the page has to be brought into view first, as with a finger.
    val node = onNodeWithTag(from).assertIsEnabled()
    runCatching { node.performScrollTo() }
    node.performClick()
    runCatching { waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); onAllNodes(hasTestTag(to)).fetchSemanticsNodes().isNotEmpty() } }
        .onFailure { throw AssertionError("$to did not appear after one tap on $from", it) }
    breath()
}

/** Nobody presses the next button in the same third of a second. The app takes that for the second half of a double tap. */
internal fun ComposeTestRule.breath() { ShadowLooper.idleMainLooper(350, TimeUnit.MILLISECONDS); waitForIdle() }

/** A notice lies over the lower edge for a few seconds. Whoever wants the row below it waits until it is gone, and so does the test. */
internal fun ComposeTestRule.quiet() {
    if (onAllNodesWithTag("notice").fetchSemanticsNodes().isNotEmpty()) { mainClock.advanceTimeBy(6_000); waitForIdle() }
}

/** Since 0.8.0 the file of a fleet has a page for orders and one for administration. A finger opens them first, and so does the test. */
internal fun ComposeTestRule.filePage(name: String) { val page = hasText(name) and isSelectable()
    waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); onAllNodes(page).fetchSemanticsNodes().isNotEmpty() }
    onNode(page).performScrollTo().performClick(); waitForIdle() }

/** Opens one office of the administration page, whichever lies open. */
internal fun ComposeTestRule.fleetOffice(name: String) {
    if (onAllNodesWithTag("office_back").fetchSemanticsNodes().isNotEmpty()) { onNodeWithTag("office_back").performScrollTo().performClick(); waitForIdle() }
    onNodeWithTag("office_$name").performScrollTo().performClick(); waitForIdle() }

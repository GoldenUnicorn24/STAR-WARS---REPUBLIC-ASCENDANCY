package ascendancy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule

/** Since 0.8.0 the file of a fleet has a page for orders and one for administration. A finger opens them first, and so does the test. */
internal fun ComposeTestRule.filePage(name: String) { val page = hasText(name) and isSelectable()
    waitUntil(20_000) { onAllNodes(page).fetchSemanticsNodes().isNotEmpty() }
    onNode(page).performScrollTo().performClick(); waitForIdle() }

package ascendancy.app

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ascendancy.designsystem.ButtonVisualState
import ascendancy.designsystem.PremiumDestructiveButton
import ascendancy.designsystem.PremiumPrimaryButton
import ascendancy.designsystem.RepublicTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PremiumControlsTest {
    @get:Rule(order = 0)
    val composeHost = registerComposeHost()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    @Config(sdk = [34])
    fun primaryButtonDebouncesRapidDoubleTapAndDisplaysLockReason() {
        var clicks = 0
        compose.setContent {
            RepublicTheme {
                Column {
                    PremiumPrimaryButton(
                        label = "Auftrag erteilen",
                        onClick = { clicks += 1 },
                        cooldownMs = 500L,
                        modifier = Modifier.testTag("btn_active"),
                    )
                    PremiumPrimaryButton(
                        label = "Gesperrte Aktion",
                        onClick = { clicks += 100 },
                        enabled = false,
                        disabledReason = "Budget reicht nicht aus.",
                        modifier = Modifier.testTag("btn_locked"),
                    )
                    PremiumPrimaryButton(
                        label = "Wird gespeichert",
                        onClick = { clicks += 100 },
                        state = ButtonVisualState.LOADING,
                        modifier = Modifier.testTag("btn_loading"),
                    )
                    PremiumDestructiveButton(
                        label = "Zurücktreten",
                        onClick = { clicks += 10 },
                        modifier = Modifier.testTag("btn_destructive"),
                    )
                }
            }
        }

        // Rapid double-tap on primary CTA triggers only once due to 500ms debounce guard
        compose.onNodeWithText("Auftrag erteilen").performClick()
        compose.onNodeWithText("Auftrag erteilen").performClick()
        assertEquals(1, clicks)

        // Disabled button renders explicit lock explanation
        compose.onNodeWithText("Budget reicht nicht aus.").assertIsDisplayed()
        compose.onNodeWithText("Gesperrte Aktion").performClick()
        assertEquals(1, clicks)

        // Loading state ignores clicks
        compose.onNodeWithText("Wird gespeichert").performClick()
        assertEquals(1, clicks)

        // Destructive button fires cleanly
        compose.onNodeWithText("Zurücktreten").performClick()
        assertEquals(11, clicks)
    }
}

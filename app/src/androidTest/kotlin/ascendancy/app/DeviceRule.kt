package ascendancy.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher

/**
 * The rule every device test uses. The one of the library runs effects on whichever thread wakes them: a repository that answered from a
 * background thread could let the page be composed and measured there while the screen was being drawn. The process then died with
 * "performMeasureAndLayout called during measure layout" or "Animators may only be run on Looper threads", in a different test each time.
 * With a queue the work waits for the test clock, which runs on the main thread like in the app itself.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
inline fun <reified A : ComponentActivity> deviceRule(): AndroidComposeTestRule<ActivityScenarioRule<A>, A> = createAndroidComposeRule<A>(effectContext = StandardTestDispatcher())

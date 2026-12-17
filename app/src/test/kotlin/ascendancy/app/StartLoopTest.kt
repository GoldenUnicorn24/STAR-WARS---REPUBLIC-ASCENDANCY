package ascendancy.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Temporary: why does reading the saves fail now and then? */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class StartLoopTest(private val round: Int) {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters fun rounds() = (1..900).map { arrayOf<Any>(it) } }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    @Test fun start() {
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
        val log = ShadowLog.getLogs().filter { it.tag == "Campaign" || it.throwable != null || "SQL" in (it.tag ?: "") }
        if (vm.notice != null || log.any { it.throwable != null }) throw AssertionError("ROUND $round notice=${vm.notice}\n" + log.joinToString("\n") { "${it.type} ${it.tag} ${it.msg}\n${it.throwable?.stackTraceToString()}" })
    }
}

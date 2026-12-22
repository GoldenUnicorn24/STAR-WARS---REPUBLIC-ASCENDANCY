package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.CampaignRepository
import ascendancy.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** A prepared save, the app as it starts, and a finger. What the 1.0.0 page tests share. */
abstract class UiFlow(private val path: LifePath, private val prepare: (WorldState) -> WorldState = { it }) {
    private val campaign = object : ExternalResource() {
        override fun before() = runBlocking {
            val store = CampaignRepository(ApplicationProvider.getApplicationContext())
            store.start(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()); store.desk(prepare); store.close()
        }
    }
    protected val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(campaign).around(compose)
    protected val vm by lazy { compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] } }
    protected val world get() = checkNotNull(vm.world.value)

    protected fun enter() {
        compose.waitUntil(60_000) { idle(); compose.onAllNodes(hasTestTag("continue_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("continue_campaign").performScrollTo().performClick(); compose.waitUntil(60_000) { idle(); compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty() }; settle { true }
    }
    protected fun idle() = ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
    protected fun settle(done: () -> Boolean) { compose.waitUntil(60_000) { idle(); !vm.busy && done() }; compose.waitForIdle() }
    protected fun seen(value: String) = compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty()
    protected fun tag(value: String): SemanticsNodeInteraction {
        runCatching { compose.waitUntil(20_000) { idle(); seen(value) } }.onFailure { throw AssertionError("$value fehlt. Zu sehen: " + compose.onAllNodes(SemanticsMatcher("Kennung") { n -> n.config.contains(SemanticsProperties.TestTag) }).fetchSemanticsNodes().joinToString { it.config[SemanticsProperties.TestTag] }) }
        return compose.onAllNodesWithTag(value).onFirst() }
    protected fun tap(value: String) { if (seen("campaign_list") && !seen(value)) listed(value)
        val node = tag(value); runCatching { node.performScrollTo() }; compose.breath(); node.assertIsEnabled().performClick(); compose.waitForIdle() }
    protected fun words(value: String) { compose.onAllNodes(hasText(value) and hasClickAction()).onFirst().let { runCatching { it.performScrollTo() }; it.performClick() }; compose.waitForIdle() }
    protected fun tab(value: String) { tag(value).performClick(); compose.waitForIdle() }
    protected fun listed(value: String) { compose.waitForIdle(); compose.onNodeWithTag("campaign_list").performScrollToNode(hasTestTag(value)); compose.waitForIdle() }
    protected fun reads(value: String, text: String) { tag(value).performScrollTo(); assertTrue("„$text“ fehlt in $value", compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()) }
    /** Something else may stop the clock on the way. Then it is pressed again, as a player would. */
    protected fun wait(button: String, done: () -> Boolean) { repeat(12) { if (!done()) { tap(button); settle { true } } }; assertTrue("$button führt nicht weiter", done()) }
    protected fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }
    /** Pictures of the test host, not of a device. */
    protected fun shot(name: String) {
        if (System.getProperty("captureQa") != "true") return
        repeat(6) { Thread.sleep(60); idle(); compose.waitForIdle() }
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        File(File(System.getProperty("captureQaDir") ?: "build/ui-100").apply { mkdirs() }, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import ascendancy.data.CampaignRepository
import ascendancy.data.SaveCodec
import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * The same walk through all main pages with the same three saves, which version 0.3.6 itself has written (tools/legacy). The first line of
 * docs/qa/v0.4.0/RENDER says whether the pictures show the state before or after the work on 0.4.0.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class PremiumTourTest {
    private companion object {
        val folder = File("../docs/qa/v0.4.0").canonicalFile
        val stage = File(folder, "RENDER").takeIf { it.exists() }?.readLines()?.firstOrNull()?.trim().orEmpty().ifBlank { "nachher" }
        fun save(name: String) = GZIPInputStream(File("../core/data/src/test/resources/legacy/v0361-$name.json.gz").inputStream()).use { SaveCodec.decode(it.readBytes()).world }
    }
    private val campaign = TestRule { base, test -> object : Statement() {
        override fun evaluate() {
            if (test.methodName.startsWith("small")) org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
            runBlocking {
                val store = CampaignRepository(ApplicationProvider.getApplicationContext())
                store.writePreference("intro", "done")
                store.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
                store.desk { save(if (test.methodName.startsWith("space")) "battle" else if (test.methodName.startsWith("ground")) "ground" else "campaign") }
                store.checkpoint(); store.close()
            }
            base.evaluate()
        }
    } }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(campaign).around(compose)
    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    private fun seen(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun wait(m: SemanticsMatcher, what: String) { runCatching { compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); seen(m) } }
        .onFailure { throw AssertionError("$what fehlt. Zu sehen: " + compose.onAllNodes(SemanticsMatcher("Kennung") { n -> n.config.contains(SemanticsProperties.TestTag) }).fetchSemanticsNodes().joinToString { it.config[SemanticsProperties.TestTag] }) } }
    private fun wait(tag: String) = wait(hasTestTag(tag), tag)
    private fun settle(done: () -> Boolean = { true }) { val model = vm; compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy && done() }; compose.waitForIdle() }
    private fun tap(m: SemanticsMatcher, what: String) {
        // The results of a search arrive a moment after the letters. Only a page with a list has something to scroll to.
        if (!seen(m) && !seen(hasTestTag("campaign_list"))) wait(m, what)
        if (!seen(m)) { wait("campaign_list"); compose.onAllNodesWithTag("campaign_list").onFirst().performScrollToNode(m) }
        wait(m, what)
        val node = compose.onAllNodes(m).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick(); compose.waitForIdle()
    }
    private fun tap(tag: String) = tap(hasTestTag(tag), tag)
    private fun tab(name: String) = tap(hasText(name) and isSelectable(), name)
    private fun back() { compose.onNodeWithContentDescription("Zurück").performClick(); compose.waitForIdle() }
    private fun capture(name: String) {
        if (System.getProperty("captureQa") != "true") return
        repeat(10) { Thread.sleep(60); compose.waitForIdle() }
        val image = compose.runOnIdle { val root = compose.activity.window.decorView.rootView; Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) } }
        folder.mkdirs()
        File(folder, "$stage-$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun ready() = compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); seen(hasTestTag("continue_campaign") and isEnabled()) }
    private fun open() { ready(); tap("continue_campaign"); wait("campaign_list"); settle() }

    @Test fun startAndToday() {
        ready(); capture("01-hauptmenue")
        tap("new_campaign"); wait("templates"); capture("02-kampagnenstart")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        open(); capture("03-heute")
        compose.onNodeWithTag("campaign_list").performTouchInput { swipeUp(durationMillis = 400) }; compose.waitForIdle(); capture("04-heute-weiter")
    }

    @Test fun mapAndWorlds() {
        open()
        tap("nav_GALAXY"); wait("open_full_map"); capture("10-galaxis")
        if (stage != "vorher") { tap("open_front"); settle(); capture("14-lage-an-der-front"); back() }
        tap("open_full_map"); wait("exit_full_map"); capture("11-karte")
        tap("map_search_toggle"); wait("system_query")
        compose.onNodeWithTag("system_query").performTextInput("Kamino"); tap("system_result.system.kamino"); settle(); capture("12-system-kamino"); back()
        if (!seen(hasTestTag("system_query"))) tap("map_search_toggle")
        compose.onNodeWithTag("system_query").performTextReplacement("Umbara"); tap("system_result.system.umbara"); settle(); capture("13-system-umbara")
    }

    @Test fun commandAndFleet() {
        open()
        val world = vm.world.value!!
        val fleet = world.fleets.first { it.id == TestTour.fleet }
        tap("nav_MANAGE"); settle(); capture("20-kommando")
        tap("fleet_card_${fleet.id.value}"); settle(); capture("21-verband")
        tap("fleet_ship_${world.ships.first { it.fleetId == fleet.id }.id.value}"); settle(); capture("22-schiff"); back(); back()
        tab("Flotten"); settle(); capture("23-flottenregister")
        tab("Truppen"); settle(); capture("24-truppen")
        tab("Produktion"); settle(); capture("25-produktion"); tap("yard_facility.kuat"); settle(); capture("26-werft"); back()
        tab("Einsätze"); settle(); capture("27-einsaetze")
        tap("operation_${world.jointOperations.last { it.commanderId == world.playerId }.id.value}"); settle(); capture("28-operation"); back()
    }

    @Test fun peopleAndMessages() {
        open()
        tap("nav_HOLONET"); wait("chat_settings"); capture("30-chats")
        tap("chat_${TestTour.chat.value}"); wait("chat_input"); settle(); capture("31-gespraech"); back()
        tap("contacts_Meldungen"); settle(); capture("32-meldungen")
        tap("contacts_Nachrichten"); settle(); capture("33-nachrichten")
        tap("contacts_Menschen"); settle(); capture("34-menschen")
        tap("person_${TestTour.mira.value}"); settle(); capture("35-personalakte"); back()
        tap("nav_PROFILE"); settle(); capture("36-profil")
        if (stage != "vorher") { wait("campaign_list"); compose.onAllNodesWithTag("campaign_list").onFirst().performScrollToNode(hasTestTag("story")); capture("37-deine-geschichte") }
    }

    @Test fun spaceBattle() {
        ready(); tap("continue_campaign"); wait("battlefield"); settle(); capture("40-raumgefecht")
        assertNotNull(vm.battle.value)
    }

    @Test fun groundBattleAndReport() {
        ready(); tap("continue_campaign"); wait("ground_screen"); settle(); Thread.sleep(2_500); settle(); capture("50-bodengefecht")
        val model = vm
        tap("ground_orders"); tap("ground_delegate"); tap("ground_confirm"); settle { model.ground.value!!.finished }
        wait("ground_conclude"); tap("ground_conclude"); settle { model.ground.value == null }
        wait("ground_report"); capture("51-bodenbericht")
    }

    /** A small phone with large type: the five main pages keep their order, and what can be touched is big enough. */
    @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun smallScreenLargeType() {
        open(); capture("60-klein-heute"); touchable()
        tap("nav_GALAXY"); settle(); capture("61-klein-galaxis")
        tap("nav_MANAGE"); settle(); capture("62-klein-kommando"); touchable()
        tap("nav_HOLONET"); settle(); capture("63-klein-holonet"); touchable()
    }
    private fun touchable() {
        val least = with(compose.density) { 47f * density }
        for (node in compose.onAllNodes(hasClickAction() and isEnabled()).fetchSemanticsNodes()) {
            val r = node.touchBoundsInRoot
            if (r.width <= 0 || r.height <= 0 || node.boundsInRoot.height < node.size.height) continue
            assertTrue("zu klein: ${node.config.getOrNull(SemanticsProperties.TestTag)} ${node.config.getOrNull(SemanticsProperties.Text)} $r", r.height >= least)
        }
    }
}

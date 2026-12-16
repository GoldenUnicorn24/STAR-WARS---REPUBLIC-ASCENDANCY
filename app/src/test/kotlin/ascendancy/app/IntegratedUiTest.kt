package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelProvider
import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** From the form to a battle that changes the campaign, using only what is on screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class IntegratedUiTest {
    private val cleanDb = FreshAppRule()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(cleanDb).around(compose)

    private val vm get() = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }

    @Test
    fun bothIdentitiesStayApartWhileTypingAndReachTheCampaign() {
        open("templates", "v1.CITIZEN")
        text("Name", "Ari Sol")
        click("Eigene Figur")
        val person = mapOf("Name der Person" to "Mira Vale", "Pronomen der Person" to "sie/ihr", "Geschlecht der Person" to "weiblich", "Notiz zur Person · lokal" to "Mag alte Frachter")
        val player = mapOf("Pronomen (optional)" to "er/ihm", "Geschlecht (optional)" to "männlich")
        (person + player).forEach { (label, value) -> text(label, value) }
        // The same again without a frame in between, crossing from one person to the other.
        val fast = listOf("Name" to "Ari Ren", "Name der Person" to "Mira Voss", "Pronomen (optional)" to "they", "Geschlecht der Person" to "offen")
            .map { (label, value) -> checkNotNull(field(label).fetchSemanticsNode().config[SemanticsActions.SetText].action) to value }
        compose.runOnUiThread { fast.forEach { (set, value) -> set(AnnotatedString(value)) } }
        val expected = mapOf("Name" to "Ari Ren", "Pronomen (optional)" to "they", "Geschlecht (optional)" to "männlich", "Name der Person" to "Mira Voss",
            "Pronomen der Person" to "sie/ihr", "Geschlecht der Person" to "offen", "Notiz zur Person · lokal" to "Mag alte Frachter")
        expected.forEach { (label, value) -> assertEquals(label, value, read(label)) }

        val model = vm
        fun picture(color: Int, companion: Boolean) {
            val file = File(compose.activity.cacheDir, "pattern-$companion.png")
            Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
                .let { image -> file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            compose.runOnIdle { model.loadPortrait(android.net.Uri.fromFile(file), companion = companion) }
            settle()
            compose.runOnIdle { model.confirmPortraitCrop(0.5f, 0.5f, 1f) }
            settle()
            file.delete()
        }
        picture(android.graphics.Color.BLUE, companion = false)
        picture(android.graphics.Color.GREEN, companion = true)
        val mine = model.originDraft!!.portrait
        val theirs = model.originDraft!!.companion.portrait
        assertNotNull(mine); assertNotNull(theirs); assertNotEquals(mine, theirs)
        click("Dynamische Begegnungen")
        click("Eigene Figur")
        expected.forEach { (label, value) -> assertEquals(label, value, read(label)) }
        tag("companion_form").performScrollTo()
        capture("01-umfeld")
        tag("origins_begin").performClick()
        capture("02-startakte")
        tag("origins_launch_campaign").performClick()
        settle { model.world.value != null }
        val world = model.world.value!!
        assertEquals("Ari Ren", world.player.name)
        assertEquals("Mira Voss", world.peopleById.getValue(Encounters.companion).name)
        assertEquals("offen", world.peopleById.getValue(Encounters.companion).gender)
        assertEquals(mine, world.portrait)
        assertEquals(theirs, world.portraits[Encounters.companion])
        assertTrue(Encounters.companion in world.unmet)
        nav("HOLONET")
        compose.onAllNodesWithText("Mira Voss", substring = true).assertCountEquals(0)
        nav("PROFILE")
        compose.onAllNodesWithTag("post_position.harbor-hand").assertCountEquals(1)
        nav("MANAGE")
        wait("Du hast keine Befehlsgewalt")
        capture("03-buerger-dienst")
    }

    @Test
    fun jediGeneralFightsARealBattleFromTheCampaign() {
        open("templates", "v1.JEDI_GENERAL")
        text("Name", "Ari Sol")
        tag("origins_begin").performClick()
        capture("10-general-startakte")
        tag("origins_launch_campaign").performClick()
        val model = vm
        settle { model.world.value != null }
        capture("11-general-heute")
        nav("PROFILE")
        tag("campaign_list").performScrollToNode(hasTestTag("post_position.joint-general"))
        compose.onNodeWithTag("post_position.jedi-knight").assertExists()
        capture("12-general-aemter")
        nav("TODAY")
        press("duty_accept")
        press("duty_board")
        press("duty_step")
        fun world() = model.world.value!!
        assertEquals("fleet.first", world().player.aboard?.value)
        assertEquals("system.umbara", world().fleet(EntityId("fleet.first")).voyage!!.legs.last().value)
        var guard = 0
        while (world().battles.isEmpty()) { check(guard++ < 12); press("duty_time") }
        val before = world()
        press("duty_battle")
        wait("AKTIVES RAUMGEFECHT")
        capture("13-feindkontakt")
        tag("battle_lead").performScrollTo().performClick()
        settle { model.battle.value != null }
        val hour = world().hour
        wait("Gefecht über Umbara")
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, compose.activity.requestedOrientation)
        assertTrue(compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT)
        val screen = compose.onNodeWithTag("tactical_screen").fetchSemanticsNode().size
        val console = compose.onNodeWithTag("battle_expand").fetchSemanticsNode().boundsInRoot.top
        assertTrue("$console of ${screen.height}", console > screen.height * 0.7f)
        tag("battle_all").performClick()
        capture("14-auswahl")
        tag("battle_move").performClick()
        compose.onNodeWithTag("battlefield").performTouchInput { click(Offset(width * 0.5f, height * 0.45f)) }
        settle { model.battle.value!!.commands == 1 }
        assertTrue(model.battle.value!!.units.filter { it.commanded && !it.squadron }.all { it.order == TacticalOrderKind.MOVE })
        run(model, 6)
        capture("15-bewegung")
        capture("15a-flug", settled = false)
        tag("battle_attack").performClick()
        tag("battle_expand").performClick()
        capture("15b-schiffsliste")
        tag("unit_ship.cis-shadow").performClick()
        settle { model.battle.value!!.commands == 2 }
        tag("battle_expand").performClick()
        run(model, 22)
        assertTrue(model.battle.value!!.units.any { it.shields < it.shieldsMax })
        // Consecutive moments of the same exchange of fire.
        repeat(4) { step -> run(model, 0, ticks = 2); capture("16-gefecht-$step") }
        tag("battle_focus").performClick()
        run(model, 1)
        capture("16-gefecht-nah")
        tag("battle_overview").performClick()
        compose.activityRule.scenario.recreate()
        wait("Gefecht über Umbara")
        val reopened = vm
        assertEquals(hour, reopened.world.value!!.hour)
        tag("battle_leave").performClick()
        // Leaving returns to the file the battle was opened from.
        tag("battle_resume").assertExists()
        compose.onNodeWithContentDescription("Zurück").performClick()
        nav("TODAY")
        tag("campaign_list").performScrollToNode(hasText("Angehalten", substring = true))
        click("Gefecht über Umbara")
        tag("battle_resume").performScrollTo().performClick()
        // Turning the device is allowed and changes nothing but the view.
        turn("w915dp-h412dp-land-xxhdpi")
        wait("Gefecht über Umbara")
        capture("16-gefecht-querformat")
        turn("w412dp-h915dp-xxhdpi")
        wait("Gefecht über Umbara")
        tag("battle_fast").performClick()
        compose.waitUntil(120_000) { ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS); reopened.battle.value?.finished == true }
        settle()
        compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodesWithTag("battle_outcome").fetchSemanticsNodes().isNotEmpty() }
        capture("17-ergebnis")
        tag("battle_conclude").performClick()
        settle { reopened.battle.value == null }
        val after = reopened.world.value!!
        assertEquals(1, after.battleReports.size)
        assertTrue(after.battleReports.single().led)
        assertTrue(after.hour > hour)
        assertNotEquals(before.ships, after.ships)
        wait("GEFECHTSBERICHT")
        capture("18-bericht")
    }

    private fun turn(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    private fun run(model: CampaignViewModel, seconds: Int, ticks: Int = 0) {
        val goal = (model.battle.value!!.tick + seconds * TacticalSession.TICKS_PER_SECOND + ticks)
        tag("battle_pause").performClick()
        compose.waitUntil(60_000) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            model.battle.value!!.let { it.tick >= goal || it.finished }
        }
        compose.runOnIdle { model.playBattle(0) }
        settle()
    }

    private fun open(vararg path: String) {
        compose.waitUntil(20_000) { compose.onAllNodes(hasTestTag("new_campaign") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        val model = vm
        compose.waitUntil(15_000) { model.art.count() >= 88 }
        tag("new_campaign").performScrollTo().performClick()
        path.forEach { tag(it).performScrollTo().performClick() }
        compose.waitForIdle()
    }

    private fun settle(done: () -> Boolean = { true }) {
        val model = vm
        try {
            compose.waitUntil(30_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !model.busy && done() }
        } catch (error: ComposeTimeoutException) {
            val state = model.battle.value?.let { "tick=${it.tick} commands=${it.commands} speed=${model.battleSpeed} ${it.log}" }
            throw AssertionError("busy=${model.busy} notice=${model.notice} battle=$state\n" +
                compose.onAllNodes(isRoot()).onLast().printToString(3), error)
        }
        compose.waitForIdle()
    }

    private fun press(key: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes().isNotEmpty() }
        tag("campaign_list").performScrollToNode(hasTestTag(key))
        tag(key).performScrollTo().performClick()
        settle()
    }

    private fun nav(destination: String) { tag("nav_$destination").performClick(); compose.waitForIdle() }

    private fun field(label: String): SemanticsNodeInteraction {
        val match = hasSetTextAction() and hasText(label)
        compose.waitUntil(15_000) { compose.onAllNodes(match).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(match).performScrollTo()
    }

    private fun text(label: String, value: String) { field(label).performTextReplacement(value); compose.waitForIdle() }

    private fun read(label: String) = field(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    private fun wait(text: String) = compose.waitUntil(20_000) {
        ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(text: String) {
        wait(text)
        val node = compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(20_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(value)
    }

    private fun capture(name: String, settled: Boolean = true) {
        if (settled) repeat(3) { Thread.sleep(80); compose.waitForIdle() }
        if (System.getProperty("captureQa") != "true") return
        val folder = File("../docs/qa/v0.3.4").canonicalFile.apply { mkdirs() }
        val image = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

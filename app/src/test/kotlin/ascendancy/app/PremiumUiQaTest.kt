package ascendancy.app

import ascendancy.model.CanonicalNpcCatalog
import ascendancy.model.Chats
import ascendancy.model.EntityId
import ascendancy.model.damage
import ascendancy.model.stock
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PremiumUiQaTest {
    private val cleanDbRule = FreshAppRule()
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain.outerRule(cleanDbRule).around(compose)

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun syntheticPortraitPixelsFollowCampaignAndRemoval() {
        val activity = compose.activity
        val vm = compose.runOnIdle { androidx.lifecycle.ViewModelProvider(activity)[CampaignViewModel::class.java] }
        val file = File(activity.cacheDir, "synthetic.png")
        val pattern = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
        fun select(color: Int, active: Boolean = true) {
            pattern.eraseColor(color)
            file.outputStream().use { pattern.compress(Bitmap.CompressFormat.PNG, 100, it) }
            compose.runOnIdle { vm.loadPortrait(android.net.Uri.fromFile(file), active) }
            waitFor("Ausschnitt festlegen")
        }
        fun checkColor(expected: Int) {
            fun images() = compose.onAllNodesWithContentDescription("Porträt von Ari Sol", useUnmergedTree = true)
            compose.waitUntil(15_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !vm.busy }
            assertTrue("No saved portrait: ${vm.notice}", vm.world.value?.portrait != null)
            try {
                compose.waitUntil(10_000) { images().fetchSemanticsNodes().isNotEmpty() }
            } catch (error: ComposeTimeoutException) {
                throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(10), error)
            }
            compose.waitForIdle()
            val target = images()[0]
            if (!target.isDisplayed()) target.performScrollTo()
            compose.waitForIdle()
            // PixelCopy callbacks can block under Robolectric. Render the actual activity
            // hierarchy with native graphics and sample the image node in window coordinates.
            target.assertIsDisplayed()
            // The own file shows the picture as wide as the page and darkens it behind the name. There the clear part on the right is looked at.
            val center = target.fetchSemanticsNode().boundsInWindow.let { b -> if (b.width > 600) androidx.compose.ui.geometry.Offset(b.left + b.width * 0.8f, b.top + b.height * 0.35f) else b.center }
            val pixel = compose.runOnIdle {
                val root = activity.window.decorView
                val frame = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                root.draw(Canvas(frame))
                frame.getPixel(center.x.toInt(), center.y.toInt()).also { frame.recycle() }
            }
            for (shift in listOf(0, 8, 16)) {
                assertTrue("Wrong portrait pixel $pixel", kotlin.math.abs(((pixel shr shift) and 255) - ((expected shr shift) and 255)) <= 5)
            }
        }
        val blue = android.graphics.Color.BLUE
        val green = android.graphics.Color.GREEN
        completeNewCampaignWizard("Ari Sol") {
            select(blue, active = false)
            compose.runOnIdle { vm.confirmPortraitCrop(0.7f, 0.5f, 1.5f) }
            compose.waitUntil(15_000) {
                ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
                !vm.busy && vm.draftPortrait != null
            }
        }
        waitFor("Ankunft auf")
        checkColor(blue)
        nav("PROFILE")
        waitFor("Nächster Schritt")
        checkColor(blue)
        select(green)
        compose.runOnIdle { vm.discardPortraitCrop() }
        checkColor(blue)
        select(green)
        compose.runOnIdle { vm.confirmPortraitCrop(0.5f, 0.5f, 1f) }
        compose.waitUntil(15_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !vm.busy }
        checkColor(green)
        nav("TODAY")
        checkColor(green)
        tag("nav_MORE").performClick(); tag("more_search").performClick()
        waitFor("UNIVERSALE SUCHE")
        tap("Eigene Personalakte")
        waitFor("Personalakte")
        checkColor(green)
        pressBackButton()
        nav("MANAGE")
        // At the lower edge a notice can cover the row for a few seconds.
        compose.mainClock.advanceTimeBy(5_000)
        tag("campaign_list").performScrollToNode(hasTestTag("manage_organizations"))
        tag("manage_organizations").performScrollTo().performClick()
        waitFor("Organisationsverzeichnis")
        scrollDetailAndTap("1. Einsatzverband")
        waitFor("Führung & Stellvertretung")
        checkColor(green)
        tap("Dienstposten")
        waitFor("Besetzt: Ari Sol")
        checkColor(green)
        pressBackButton()
        pressBackButton()
        nav("TODAY")
        openFirstFleet()
        waitFor("Stationiert")
        checkColor(green)
        scrollDetailAndTap("RS Vigilanz")
        waitFor("Schiff verlegen")
        checkColor(green)
        pressBackButton()
        tag("course").performScrollTo().performClick()
        tag("pick_destination").performScrollTo().performClick()
        tag("destination_system.vulpter").performScrollTo().performClick()
        tag("confirm_flight").performScrollTo().performClick()
        waitFor("Im Transit")
        pressBackButton()
        nav("HOLONET")
        waitFor("Abflug nach Vulpter")
        checkColor(green)
        nav("TODAY")
        compose.runOnIdle { vm.clearActivePortrait() }
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("monogram.person.commander", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Porträt von Ari Sol").assertDoesNotExist()
        file.delete()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
    fun portraitEndToEndCampaignAndScreenshots() {
        waitForTag("new_campaign")
        waitForArtLoaded()
        capture("01-hauptmenue")

        // Shared template entry
        tag("new_campaign").performScrollTo().performClick()
        waitFor("Vordefinierte Geschichte")
        capture("02-neues-spiel-modus")
        tag("templates").performScrollTo().performClick()
        waitFor("Flottenkapitän · 1. Einsatzverband")
        capture("02b-neues-spiel-rolle")
        tag("v1.COMMANDER").performScrollTo().performClick()
        waitFor("Identität")
        tag("origins_name_input").performScrollTo().performTextInput("Ari Sol")
        compose.onward("origins_begin", "origins_launch_campaign")
        waitFor("Geprägte Fähigkeiten")
        capture("02c-neues-spiel-zusammenfassung")
        tag("origins_launch_campaign").performClick()
        waitFor("Ankunft auf")
        compose.onNodeWithTag("monogram.person.commander", useUnmergedTree = true).assertIsDisplayed()
        capture("03-heute")

        // Compact Control Center Sheet
        tag("clock").performClick()
        waitFor("ZEIT UND STEUERUNG")
        captureSheet("28-steuerzentrale")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()

        // Universal Search 4.0 + Named Portrait NPC (Ilyra Vey)
        tag("nav_MORE").performClick(); tag("more_search").performClick()
        waitFor("UNIVERSALE SUCHE")
        captureSheet("29-universale-suche")
        tap("Charaktere")
        // The duty shortcut behind the search sheet also contains the mentor's name.
        val result = hasText("Ilyra Vey") and hasClickAction()
        compose.waitUntil(15_000) { compose.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(result).onFirst().performClick()
        waitFor("Personalakte")
        capture("30-personalakte-vey-portrait")
        pressBackButton()

        // Galaxy Map 4.0 + Fullscreen + System Dossier
        nav("GALAXY")
        waitForTag("open_full_map")
        capture("04-galaxis")
        tag("open_full_map").performClick()
        waitForTag("exit_full_map")
        compose.onNodeWithContentDescription("Karte vergrößern").performClick()
        capture("16-vollbildkarte")
        tag("map_search_toggle").performClick()
        tag("system_query").performTextInput("Kamino")
        tag("system_result.system.kamino").performClick()
        waitFor("Systemakte")
        capture("17-systemakte-kamino")
        pressBackButton()
        tag("exit_full_map").performClick()

        // Organizations 4.0 + Kommando authority badges
        nav("MANAGE")
        tag("campaign_list").performScrollToNode(hasTestTag("manage_organizations"))
        tag("manage_organizations").performScrollTo().assertIsDisplayed().performClick()
        waitFor("Organisationsverzeichnis")
        capture("18-organisationshierarchie")
        scrollDetailAndTap("1. Einsatzverband")
        waitFor("Organisationsakte")
        capture("19-organisationsakte")
        tap("Dienstposten")
        capture("20-dienstposten")
        pressBackButton()
        pressBackButton()

        // Fleet & Ship 4.0 (incl. V0.3-ready ShipSystemsReadinessPanel)
        nav("TODAY")
        openFirstFleet()
        waitFor("Stationiert")
        capture("05-flotte")

        scrollDetailAndTap("RS Vigilanz")
        waitFor("Schiff verlegen")
        capture("06-schiff-venator")
        tap("Details")
        waitFor("MODULARE SCHIFFSSYSTEME")
        capture("06b-schiff-systeme-v03")

        pressBackButton()
        waitFor("Stationiert")
        tag("course").performScrollTo().performClick()
        tag("pick_destination").performScrollTo().performClick()
        tag("destination_system.vulpter").performClick()
        tag("confirm_flight").performScrollTo().performClick()
        waitFor("Im Transit")

        // Shipyard 4.0 + Premium Decision Sheet ("Schiff bestellen")
        pressBackButton()
        nav("MANAGE")
        scrollListTo("Zuständigkeiten")
        scrollListAndTap("Orbitalwerft Kuat")
        waitFor("Werftplatz frei")
        capture("07-werft-kuat")

        tag("quick_order_hull.arquitens").performScrollTo().performClick()
        waitFor("Bauauftrag verbindlich erteilen")
        captureSheet("08-entscheidung-schiff-bestellen")
        tap("Bauauftrag verbindlich erteilen")
        waitFor("Fertigung läuft")

        // HoloNet 4.0 with real portraits
        pressBackButton()
        waitFor("Lage")
        nav("HOLONET")
        waitFor("Bauauftrag angenommen")
        capture("09-holonet")

        // Advance simulation at 100x via Robolectric MainLooper ticks until commissioning & Vulpter relief complete
        tag("clock").performClick()
        tag("speed_100").performClick()
        advanceSimulationUntil("Schiff in Dienst gestellt")
        advanceSimulationUntil("Korridor wieder offen")
        tag("clock").performClick()
        tag("speed_0").performClick()

        nav("PROFILE")
        waitFor("Nächster Schritt")
        capture("10-profil")
        // At the lower edge a notice can cover the row for a few seconds.
        compose.mainClock.advanceTimeBy(5_000)
        tag("campaign_list").performScrollToNode(hasTestTag("profile_file"))
        tag("profile_file").performScrollTo().assertIsDisplayed().performClick()
        waitFor("Personalakte")
        capture("21-personalakte")
        tap("Fähigkeiten")
        waitFor("Kommando & Gefecht")
        capture("22-faehigkeiten")
        tap("Beziehungen")
        waitFor("Kontakte & Netzwerk")
        capture("23-beziehungen")
        tap("Laufbahn")
        waitFor("Rang, Posten & Befehlsgewalt")
        capture("24-laufbahn")
        pressBackButton()

        scrollListAndTap("Chronik")
        waitForTag("chronicle_search")
        capture("25-chronik")
        pressBackButton()

        nav("MORE")
        scrollListAndTap("Speicherstände")
        tag("save_name").performScrollTo().performTextInput("Vulpter gesichert")
        tag("save_confirm").performScrollTo().performClick()
        waitFor("Vulpter gesichert")

        // Return to AAA Main Menu to capture Continue Campaign preview with RankPlaque & FactionEmblem
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        scrollListAndTap("Hauptmenü")
        waitFor("Fortsetzen")
        capture("11-hauptmenue-fortsetzen")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun flagshipTallDisplayPortraitScreenshots() {
        completeNewCampaignWizard("Ari Sol")
        waitFor("Ankunft auf")
        capture("31-s26-ultra-heute")
        nav("HOLONET")
        scrollListTo("Einsatzverband bereit")
        capture("32-s26-ultra-holonet")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
    fun immersionQuartersAndPublicContact() {
        completeNewCampaignWizard("Ari Sol")
        nav("PROFILE")
        tag("campaign_list").performScrollToNode(hasTestTag("open_quarters"))
        tag("open_quarters").performClick()
        tag("quarters").assertExists()
        capture("01-persoenliches-quartier", "v0.5.0-robolectric")
        tag("quarters_rest").performScrollTo().performClick()
        val vm = compose.runOnIdle { androidx.lifecycle.ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
        compose.waitUntil(20_000) {
            ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
            vm.world.value?.player?.lastTrainingHour != null
        }
        pressBackButton()
        nav("HOLONET")
        tag("contacts_Chats").performClick()
        tag("campaign_list").performScrollToNode(hasTestTag("chat_new_person.canon.obi-wan"))
        tag("chat_new_person.canon.obi-wan").performClick()
        val message = "Guten Tag, Obi-Wan."
        tag("chat_input").performTextInput(message)
        tag("chat_send").assertIsEnabled().performClick()
        fun chat() = vm.world.value?.chats?.find { it.id == Chats.direct(CanonicalNpcCatalog.OBI_WAN) }
        try {
            compose.waitUntil(10_000) {
                ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
                chat()?.messages?.any { it.text == message } == true
            }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Nachricht fehlt. Hinweis: ${vm.notice}. Chat: ${chat()}\n${compose.onRoot().printToString(6)}", error)
        }
        assertTrue("Keine ausstehende Antwort, Spielstunde ${vm.world.value?.hour}: ${chat()}", chat()?.pending?.isNotEmpty() == true)
        tag("chat_waiting").assertExists()
        compose.onAllNodesWithContentDescription("Meldung schließen").fetchSemanticsNodes().firstOrNull()?.let {
            compose.onNodeWithContentDescription("Meldung schließen").performClick()
        }
        capture("02-holonet-dienstkontakt", "v0.5.0-robolectric")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w840dp-h412dp-land-xhdpi")
    fun landscapeMasterDetailAndScreenshots() {
        completeNewCampaignWizard("Ari Sol")
        waitFor("Ankunft auf")
        capture("12-heute-querformat")

        nav("GALAXY")
        waitForTag("open_full_map")
        capture("13-galaxis-querformat")
        tag("open_full_map").performClick()
        tag("map_search_toggle").performClick()
        tag("system_query").performTextInput("Kamino")
        tag("system_result.system.kamino").performClick()
        waitFor("Systemakte")
        capture("26-karte-master-detail")
        tag("exit_full_map").performClick()

        nav("MANAGE")
        scrollListTo("Zuständigkeiten")
        tag("campaign_list").performScrollToNode(hasTestTag("fleet_card_fleet.first"))
        tag("fleet_card_fleet.first").performScrollTo().performClick()
        waitFor("Verbandsakte")
        waitFor("Stationiert")
        capture("14-flotte-querformat")
        compose.activityRule.scenario.recreate()
        waitFor("Verbandsakte")
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        nav("HOLONET")
        scrollListTo("Einsatzverband bereit")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 1.35f)
    fun largeFontAccessibilityRendersWithoutErrors() {
        completeNewCampaignWizard("Ari Sol")
        waitFor("Ankunft auf")
        capture("15-heute-grosse-schrift")
        nav("GALAXY")
        tag("open_full_map").performClick()
        waitForTag("exit_full_map")
        val zoom = compose.onNodeWithContentDescription("Karte vergrößern")
        zoom.assertIsDisplayed()
        val filterToggle = tag("map_filter_toggle")
        filterToggle.assertIsDisplayed()
        assertTrue(
            !zoom.getUnclippedBoundsInRoot().let { a ->
                filterToggle.getUnclippedBoundsInRoot().let { b ->
                    a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top
                }
            },
        )
        capture("27-karte-grosse-schrift")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
    fun navalCampaignThroughServiceAndRestore() {
        completeNewCampaignWizard("Ari Sol")
        waitFor("Ankunft auf")
        val activity = compose.activity
        val vm = compose.runOnIdle { androidx.lifecycle.ViewModelProvider(activity)[CampaignViewModel::class.java] }
        fun world() = requireNotNull(vm.world.value)
        fun settle() {
            compose.waitUntil(15_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); !vm.busy }
            compose.waitForIdle()
        }
        fun runUntil(done: () -> Boolean) {
            compose.waitUntil(20_000) {
                if (!done()) {
                    if (vm.speed == 0) vm.changeSpeed(100)
                    ShadowLooper.idleMainLooper(1_250, TimeUnit.MILLISECONDS)
                }
                done()
            }
            compose.runOnIdle { vm.changeSpeed(0) }
            settle()
        }
        fun clickTag(id: String) {
            waitForTag(id)
            tag(id).performScrollTo()
            compose.quiet()
            tag(id).performClick()
            settle()
        }
        openFirstFleet()
        compose.filePage("Befehle"); clickTag("reform")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("formation_name"))).performTextInput("Aurora")
        captureSheet("33-flottille")
        tap("Gründen bestätigen")
        settle()
        val target = world().fleets.single { it.name == "Aurora" }.id
        pressBackButton()
        nav("MANAGE")
        scrollListTo("Zuständigkeiten")
        scrollListAndTap("Orbitalwerft Kuat")
        waitFor("Werftplatz frei")
        clickTag("quick_order_hull.consular")
        tap("Bauauftrag verbindlich erteilen")
        settle()
        assertTrue(world().orders.any { it.hullId.value == "hull.consular" })
        runUntil { world().orders.none { it.hullId.value == "hull.consular" } }
        val ship = world().ships.single { it.hullId.value == "hull.consular" }
        pressBackButton()
        fun openFleet(id: String) {
            val card = "fleet_card_$id"
            tag("campaign_list").performScrollToNode(hasTestTag(card))
            tag(card).performTouchInput {
                click(androidx.compose.ui.geometry.Offset(width * 0.25f, height * 0.25f))
            }
            settle()
        }
        // The notice about the new ship would cover the lower edge for a moment.
        compose.mainClock.advanceTimeBy(5_000)
        settle()
        openFleet(ship.fleetId.value)
        compose.filePage("Befehle"); clickTag("reform")
        tap("Transfer")
        // The page under the dialog names the same fleet.
        compose.onNode(hasText("Aurora", substring = true) and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        compose.onNode(hasText(ship.name) and hasClickAction() and hasAnyAncestor(isDialog())).performScrollTo().performClick()
        captureSheet("34-transfer")
        // Nobody confirms in the same third of a second. The app takes that for the second half of a double tap.
        compose.breath()
        compose.onNode(hasText("Transfer bestätigen") and hasClickAction()).assertIsEnabled()
        tap("Transfer bestätigen")
        settle()
        assertTrue(world().ships.single { it.id == ship.id }.fleetId == target)
        pressBackButton()
        // The confirmation of the transfer covers the lower edge for a moment, too.
        compose.mainClock.advanceTimeBy(5_000)
        openFleet(target.value)
        compose.breath()
        // The manual order is only offered while the automatic supply is switched off.
        clickTag("supply_auto"); settle()
        assertTrue(!world().fleet(target).autoSupply)
        fun travel(system: String) {
            val fuel = world().account.balance.fuel
            clickTag("course")
            clickTag("pick_destination")
            tag("destination_query").performTextInput(system)
            tag("destination_system.$system").performClick()
            clickTag("confirm_flight")
            assertTrue(world().account.balance.fuel < fuel)
            runUntil { world().fleet(target).voyage == null }
            assertTrue(world().fleet(target).systemId.value == "system.$system")
        }
        travel("anaxes")
        travel("kuat")
        compose.mainClock.advanceTimeBy(5_000)
        compose.onNodeWithText("Schiffe").performScrollTo().performClick()
        clickTag("fleet_ship_${ship.id.value}")
        waitFor("Schiff verlegen")
        assertTrue(world().ships.single { it.id == ship.id }.stock < 100)
        clickTag("supply")
        captureSheet("35-versorgung")
        tap("Vorrat auffüllen")
        settle()
        // Two voyages cost fuel and maintenance, but the hull is as good as new. The flagship still has its old damage.
        world().ships.single { it.id == ship.id }.let { assertTrue("$it", it.damage == 0 && it.condition == ship.condition && it.wear > 0) }
        pressBackButton(); pressBackButton()
        openFleet("fleet.first")
        compose.onNodeWithText("Schiffe").performScrollTo().performClick()
        clickTag("fleet_ship_ship.vigilance")
        waitFor("Schiff verlegen")
        clickTag("repair")
        captureSheet("36-reparatur")
        tap("Reparatur beauftragen")
        settle()
        val flagship = EntityId("ship.vigilance")
        assertTrue(world().orders.any { it.repairOf == flagship })
        runUntil { world().orders.none { it.repairOf == flagship } }
        val saved = world()
        assertTrue(saved.ships.single { it.id == flagship }.let { it.damage == 0 && it.history.last().cause == ascendancy.model.DamageCause.REPAIRED })
        compose.runOnIdle { vm.save("Werfttest") {} }
        settle()
        runUntil { world().hour > saved.hour }
        compose.runOnIdle { vm.restore(vm.slots.single { it.name == "Werfttest" }) {} }
        settle()
        assertTrue(saved == world())
    }

    private fun playDuty(path: String) {
        completeNewCampaignWizard("Ari Sol", path)
        val vm = compose.runOnIdle { androidx.lifecycle.ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
        fun settle() {
            compose.waitUntil(20_000) {
                ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS)
                !vm.busy && vm.world.value != null
            }
            compose.waitForIdle()
        }
        fun listed(key: String) = runCatching { tag("campaign_list").performScrollToNode(hasTestTag(key)) }.isSuccess
        fun press(key: String) {
            // Something of another person may stand first. Then the assignment is one row below and opens on a page of its own.
            val aside = !listed(key); if (aside) { val row = listOf("also_offer", "also_duty").first { listed(it) }; tag(row).performClick(); compose.waitForIdle() }
            tag(key).performScrollTo().performClick()
            settle()
            if (aside) pressBackButton()
        }
        settle(); press("now_go")
        repeat(3) {
            press("duty_accept")
            press("duty_careful")
            repeat(3) {
                if (vm.world.value!!.service.active?.phase?.terminal == false) press("duty_time")
            }
            press("duty_file")
        }
        assertTrue(vm.world.value!!.service.qualified)
        assertTrue(listed("duty_accept") || listed("also_offer"))
        captureV032("dienst-$path")
    }

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun dutyCOMMANDER() = playDuty("COMMANDER")

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun dutyGAR() = playDuty("GAR")

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun dutyPADAWAN() = playDuty("PADAWAN")

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun dutyCIS() = playDuty("CIS")

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun dutyYARD() = playDuty("YARD")

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun dutyTRANSIT() = playDuty("TRANSIT")

    private fun completeNewCampaignWizard(name: String, path: String = "COMMANDER", portrait: () -> Unit = {}) {
        waitForTag("new_campaign")
        waitForArtLoaded()
        tag("new_campaign").performScrollTo().performClick()
        waitFor("Vordefinierte Geschichte")
        tag("templates").performScrollTo().performClick()
        waitFor("Flottenkapitän · 1. Einsatzverband")
        tag("v1.$path").performScrollTo().performClick()
        waitFor("Identität")
        tag("origins_name_input").performScrollTo().performTextInput(name)
        portrait()
        compose.onward("origins_begin", "origins_launch_campaign")
        waitFor("Geprägte Fähigkeiten")
        tag("origins_launch_campaign").performClick()
    }

    private fun advanceSimulationUntil(expectedText: String) {
        var found = false
        for (step in 0 until 20) {
            runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(expectedText, substring = true)) }
            if (compose.onAllNodesWithText(expectedText, substring = true).fetchSemanticsNodes().isNotEmpty()) {
                found = true
                break
            }
            compose.activityRule.scenario.onActivity {
                ShadowLooper.idleMainLooper(1_400, TimeUnit.MILLISECONDS)
            }
            Thread.sleep(150)
            compose.waitForIdle()
        }
        assertTrue("Expected '$expectedText' after advancing simulation at 100x", found)
    }

    private fun waitForArtLoaded() {
        compose.waitUntil(15_000) {
            var count = 0
            compose.activityRule.scenario.onActivity { activity ->
                val vm = androidx.lifecycle.ViewModelProvider(activity)[CampaignViewModel::class.java]
                count = vm.art.count()
            }
            count >= 88
        }
        compose.waitForIdle()
    }

    private fun waitForTag(value: String, timeout: Long = 15_000) {
        try {
            compose.waitUntil(timeout) {
                compose.onAllNodes(hasTestTag(value) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Fehlender Tag: $value\n${compose.onAllNodes(isRoot()).onLast().printToString(3)}", error)
        }
    }

    private fun waitFor(text: String, timeout: Long = 15_000) {
        try {
            compose.waitUntil(timeout) {
                compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (error: ComposeTimeoutException) {
            throw AssertionError("Fehlender Text: $text\n${compose.onAllNodes(isRoot()).onLast().printToString(3)}", error)
        }
    }

    private fun nav(destination: String) {
        tag("nav_$destination").performClick()
        compose.waitForIdle()
        if (destination == "HOLONET") { tag("contacts_Meldungen").performClick(); compose.waitForIdle() }
    }

    private fun tap(text: String) {
        waitFor(text)
        compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst().performClick()
        compose.waitForIdle()
    }

    /** Lists compose only what is near the screen. */
    private fun scrollListTo(text: String) {
        compose.waitUntil(15_000) {
            runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(text, substring = true)) }.isSuccess
        }
        waitFor(text)
    }

    private fun scrollListAndTap(text: String) {
        val listNodes = compose.onAllNodesWithTag("campaign_list").fetchSemanticsNodes()
        if (listNodes.isNotEmpty()) {
            compose.onNodeWithTag("campaign_list").performScrollToNode(hasText(text, substring = true))
        }
        // The list may stop with only the upper edge of the row in view.
        runCatching { compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst().performScrollTo() }
        // At the lower edge a notice can cover the row for a few seconds.
        compose.mainClock.advanceTimeBy(5_000)
        tap(text)
    }

    private fun scrollDetailAndTap(text: String) {
        waitFor(text)
        val node = compose.onAllNodesWithText(text, substring = true).filter(hasClickAction()).onFirst()
        runCatching { node.performScrollTo() }
        // Scrolling stops at the lower edge, where a notice can still cover the row for a few seconds.
        compose.mainClock.advanceTimeBy(5_000)
        node.performClick()
        compose.waitForIdle()
    }

    private fun pressBackButton() {
        compose.onNodeWithContentDescription("Zurück").performClick()
        compose.waitForIdle()
    }

    private fun tag(value: String): SemanticsNodeInteraction {
        compose.waitUntil(15_000) { compose.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(value)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun v031MilitaryAndAssetsEndToEnd() {
        completeNewCampaignWizard("Ari Sol")
        waitFor("Ankunft auf")
        waitForArtLoaded()

        // 1. Fleet + Strategic Mission Sheet with live CombatForecast uncertainty range
        openFirstFleet()
        waitFor("Stationiert")
        capture("v031-01-flotte-412dp")
        compose.filePage("Befehle")
        tag("strategic_mission").performScrollTo().performClick()
        waitFor("EINSATZBEFEHL")
        captureSheet("v031-02-einsatzbefehl-prognose")
        tap("Abbrechen")
        compose.filePage("Übersicht")

        // 2. Venator Ship File with real V-19, LAAT/i, LAAT/c Hangar Squadrons
        scrollDetailAndTap("RS Vigilanz")
        waitFor("Hangar & Luftgruppen")
        capture("v031-03-schiff-hangar-staffeln")
        pressBackButton()
        pressBackButton()

        // 3. Manage -> Multi-Slot Kuat Shipyard (Ships + Staffeln Tab)
        nav("MANAGE")
        scrollListAndTap("Orbitalwerft Kuat")
        waitFor("Werftplatz frei")
        capture("v031-04-werft-kuat-multislot")
        tap("Staffeln")
        waitFor("V-19 Torrent")
        capture("v031-05-werft-staffeln")
        pressBackButton()

        // 4. Manage -> Bodenkräfte (GAR Formations + Tipoca City Clone Academy)
        tap("Truppen")
        waitFor("1. Landungsregiment")
        capture("v031-06-bodenkraefte-gar")
        tap("1. Landungsregiment")
        waitFor("Auf Flotte einschiffen")
        capture("v031-07-gar-formation")
        pressBackButton()
        scrollListAndTap("Ausbildungszentrum Tipoca City")
        waitFor("Klonsoldaten Phase I")
        capture("v031-08-kamino-ausbildung")
        pressBackButton()

        // 5. Real Moon Dossier (body.yavin-iv) via Universal Search
        tag("nav_MORE").performClick(); tag("more_search").performClick()
        waitFor("UNIVERSALE SUCHE")
        tap("Planeten")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Yavin 4")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Yavin 4", substring = true)
                .filter(hasClickAction() and !hasSetTextAction() and hasAnyAncestor(isDialog()))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Yavin 4", substring = true)
            .filter(hasClickAction() and !hasSetTextAction() and hasAnyAncestor(isDialog()))
            .onFirst()
            .performClick()
        compose.waitForIdle()
        waitFor("Himmelskörper")
        capture("v031-09-mond-yavin4")
        pressBackButton()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun v032OriginsDemographicsAndRefinementQa() {
        waitForTag("new_campaign")
        compose.onNodeWithTag("start_origins").assertDoesNotExist()
        compose.onAllNodesWithTag("new_campaign").assertCountEquals(1)
        waitForArtLoaded()
        captureV032("v032-01-hauptmenue")

        // 1. Play full 7-chapter Origins Prologue (Jedi track) -> real playable campaign
        tag("new_campaign").performScrollTo().performClick()
        waitForTag("own_story")
        tag("own_story").performScrollTo().performClick()
        waitFor("Eigene Vorgeschichte prägen")
        tag("origins_name_input").performScrollTo().performTextInput("Lyra Ken")
        tag("setup_CAREER").performClick()
        tag("origin_track_jedi").performScrollTo().performClick()
        captureV032("v032-02-origins-auftakt")

        tag("origins_begin").performClick()
        waitFor("Frühe Entdeckung der Machtsensitivität")
        tag("origin_choice_0").performScrollTo().performClick()
        captureV032("v032-03-origins-kapitel-a")

        for (step in 1..20) {
            waitFor("($step/20)")
            if (step > 1) {
                waitForTag("origin_choice_0")
                tag("origin_choice_0").performScrollTo().performClick()
            }
            waitForTag("origins_next")
            tag("origins_next").performClick()
            compose.waitForIdle()
        }

        // Summary screen before campaign start
        waitFor("Geprägte Fähigkeiten")
        captureV032("v032-04-origins-lebenslauf")

        compose.breath()
        tag("origins_launch_campaign").performClick()
        waitFor("Ankunft auf")
        captureV032("v032-05-origins-heute")
        tag("campaign_list").performScrollToNode(hasTestTag("open_overview")); tag("open_overview").performClick(); waitFor("Laufbahn · Jedi-Orden")

        // Execute live playable Jedi training action on Today, then open Character File
        scrollDetailAndTap("Disziplin trainieren")
        scrollDetailAndTap("Personalakte öffnen")
        waitFor("Vorgeschichte")
        captureV032("v032-06-personalakte-lebenslauf")
        pressBackButton()
        pressBackButton()

        // 2. Open Coruscant via Universal Search -> verify 1 Bio. & 1.000.000.000.000
        tag("nav_MORE").performClick(); tag("more_search").performClick()
        waitFor("UNIVERSALE SUCHE")
        tap("Planeten")
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("Coruscant")
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Coruscant", substring = true)
                .filter(hasClickAction() and !hasSetTextAction() and hasAnyAncestor(isDialog()))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText("Coruscant", substring = true)
            .filter(hasClickAction() and !hasSetTextAction() and hasAnyAncestor(isDialog()))
            .onFirst()
            .performClick()
        waitFor("1 Bio.")
        captureV032("v032-07-coruscant-demografie")
        tap("Wirtschaft & Orbit")
        waitFor("1.000.000.000.000")
        compose.onNodeWithText("1.000.000.000.000", substring = true).performScrollTo()
        captureV032("v032-08-coruscant-exakt")
        pressBackButton()

        // 3. Open Manage -> Flotten, Werft, Bodenkräfte
        nav("MANAGE")
        waitFor("Register einsehen")
        tap("Register einsehen")
        tap("Produktion")
        scrollListAndTap("Orbitalwerft Kuat")
        waitFor("Werftplatz frei")
        captureV032("v032-09-werft-kuat")
        pressBackButton()
        tap("Flotten")
        scrollListAndTap("1. Einsatzverband")
        waitFor("Stationiert")
        captureV032("v032-10-flotte")
        pressBackButton()
        tap("Truppen")
        waitFor("1. Landungsregiment")
        captureV032("v032-11-bodenkraefte")
    }

    private fun openFirstFleet() {
        tag("campaign_list").performScrollToNode(hasTestTag("way_unit"))
        tag("way_unit").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun captureV032(name: String) {
        repeat(4) {
            Thread.sleep(120)
            compose.waitForIdle()
        }
        if (System.getProperty("captureQa") != "true") return
        val qaDir = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
        val bitmap = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        assertTrue("Screenshot $name must have non-zero dimensions", bitmap.width > 0 && bitmap.height > 0)
        File(qaDir, "$name.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun captureSheet(name: String) {
        repeat(4) {
            Thread.sleep(120)
            compose.waitForIdle()
        }
        if (System.getProperty("captureQa") != "true") return
        val qaDir = File("../docs/qa/v0.3.6").canonicalFile.apply { mkdirs() }
        lateinit var drawn: Bitmap
        compose.activityRule.scenario.onActivity { activity ->
            val root = activity.window.decorView.rootView
            val w = root.width.coerceAtLeast(1)
            val h = root.height.coerceAtLeast(1)
            drawn = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(drawn)
            root.draw(canvas)
            val dialogRoot = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView?.rootView
            if (dialogRoot != null && dialogRoot.width > 0 && dialogRoot.height > 0) {
                canvas.drawColor(0x99000000.toInt())
                val dy = (h - dialogRoot.height).coerceAtLeast(0).toFloat()
                canvas.save()
                canvas.translate(0f, dy)
                dialogRoot.draw(canvas)
                canvas.restore()
            }
        }
        assertTrue("Screenshot $name must have non-zero dimensions", drawn.width > 0 && drawn.height > 0)
        File(qaDir, "$name.png").outputStream().use { out ->
            drawn.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun capture(name: String, directory: String = "v0.3.6") {
        repeat(4) {
            Thread.sleep(120)
            compose.waitForIdle()
        }
        if (System.getProperty("captureQa") != "true") return
        val qaDir = File("../docs/qa/$directory").canonicalFile.apply { mkdirs() }
        val bitmap = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        assertTrue("Screenshot $name must have non-zero dimensions", bitmap.width > 0 && bitmap.height > 0)
        File(qaDir, "$name.png").outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}

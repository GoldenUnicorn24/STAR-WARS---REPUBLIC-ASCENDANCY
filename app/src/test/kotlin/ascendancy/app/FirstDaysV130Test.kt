package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A new player with an empty app: a name, a career, and then only what the centre puts first. Three days, with a save in the middle, for very different careers. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
abstract class FirstDaysV130(private val path: String, private val with: CompanionRole?) : UiFlow(null) {
    @Test fun threeDaysWithTheMainButton() {
        compose.waitUntil(Host.PATIENCE) { idle(); seen("new_campaign") && !vm.busy }
        tap("new_campaign"); tag("templates"); if (!seen("v1.$path")) tap("templates"); tap("v1.$path"); type("Name", "Ari Sol"); tap("setup_CIRCLE"); tag("companion_roles")
        if (with != null) { tap("role_$with"); type("Vorname", "Mira"); type("Nachname", "Vale"); words("Weiblich") } else tap("role_NONE")
        tap("setup_RULES"); tag("play_guided"); shot("start-$path-spielweise"); tap("setup_DOSSIER"); Host.breath(compose); tap("origins_launch_campaign")
        compose.waitUntil(Host.PATIENCE) { idle(); vm.world.value != null && !vm.busy && seen("campaign_list") }; settle { true }
        assertEquals("neue Karrieren sind geführt", GuideMode.ON, world.service.guide.mode); shot("start-$path-1-ankunft")
        if (with == null) { tag("now_arrival"); assertEquals("die Ankunft kostet nichts", 0L, world.hour); arrive(); assertTrue(FirstSteps.seen(world, PlayerJourney.ARRIVED) == world) } else assertEquals(1, world.officialAssignments.size)
        shot("start-$path-2-auftrag"); val done = mutableListOf<String>(); var days = 0; var round = 0
        while (world.hour < 72 && round++ < 60) { tab("nav_TODAY"); settle { true }; val step = PlayerJourney.of(world).now; val before = world; val hour = world.hour
            // One look is enough: whatever leads the page has exactly one filled button, and it does something.
            val button = listOf("first_day_next", "welcome_WARM", "first_duty_0", "first_day_go", "first_day_close", "duty_file", "duty_step", "duty_careful", "duty_accept", "duty_time", "meet_OPEN", "journey_time", "affair_open", "commission_decline", "now_go").firstOrNull { there(it) } ?: throw AssertionError("Kein Knopf für ${step.key}")
            tap(button); settle { true }; done += step.key.substringBefore('.')
            if (seen("affair_file")) { val choice = AffairDesk.waiting(world)?.let { a -> AffairDesk.options(world, a).firstOrNull { it.reason == null }?.choice }; if (choice != null && seen("affair_${choice.name}")) { tap("affair_${choice.name}"); settle { true } } }
            if (world == before && button != "now_go") onward()
            if (world == before) { tab("nav_TODAY"); onward() }
            if (world.hour / 24 > hour / 24) { days++; tab("nav_TODAY"); settle { true }; shot("start-$path-morgen$days"); if (DayClose.of(world) != null && FirstSteps.guided(world)) { assertTrue("am Morgen steht, was gestern war", there("morning")); tap("morning_close"); settle { !seen("morning") } }
                if (days == 1) { val saved = saveLeaveAndLoad("Erster Tag"); assertEquals(saved.hour, world.hour); assertEquals(saved.service, world.service); assertEquals(PlayerJourney.of(saved).now.key, PlayerJourney.of(world).now.key) } } }
        println("MESSWERT | DREI TAGE | $path | Stunde ${world.hour} nach $round Schritten | $done"); assertTrue("${world.hour}", world.hour >= 72); assertTrue("Ziele erreicht: ${world.service.guide.seen}", world.service.guide.seen.any { it.startsWith("aim.") })
        assertTrue("Der erste Auftrag bleibt einer", world.officialAssignments.size <= 1); ascendancy.data.SaveCodec.validate(world)
    }
}
class FirstDaysGeneralV130Test : FirstDaysV130("JEDI_GENERAL", CompanionRole.PADAWAN)
class FirstDaysCaptainV130Test : FirstDaysV130("COMMANDER", CompanionRole.COMMANDER)
class FirstDaysCitizenV130Test : FirstDaysV130("CITIZEN", null)
class FirstDaysPadawanV130Test : FirstDaysV130("PADAWAN", null)

/** Switching between guided and free play, the one question to an old campaign, the way back, and every page behind Mehr. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class NavigationV130Test : UiFlow(LifePath.JEDI_GENERAL) {
    @Test fun anOldCampaignIsAskedOnce() { enter(); assertEquals(GuideMode.OFFERED, world.service.guide.mode); listed("guide_offer"); shot("weg-01-angebot"); val before = world; tap("guide_decline"); settle { world.service.guide.mode == GuideMode.OFF }; assertFalse(seen("guide_offer"))
        assertEquals("nur diese Wahl hat sich geändert", before.copy(service = before.service.copy(guide = world.service.guide)), world); assertFalse(there("aim_ACCEPT"))
        tab("nav_MORE"); tap("more_guide"); tap("guide_on"); settle { world.service.guide.mode == GuideMode.ON }; tag("aims"); shot("weg-02-spielhilfe"); back(); tab("nav_TODAY"); assertTrue(FirstSteps.today(world).isNotEmpty()); assertTrue(there("aim_${FirstSteps.next(world)}")) }
    @Test fun backLeadsHomeAndNeverOutByAccident() { enter(); for (area in listOf("GALAXY", "MANAGE", "PROFILE", "MORE", "HOLONET")) { tab("nav_$area"); swipeBack(); assertTrue("$area führt zurück zur Zentrale", seen("campaign_list") && seen("now")); assertFalse(seen("continue_campaign")) } }
    @Test fun everythingBehindMehrOpens() { enter(); for (row in listOf("more_guide", "more_glossary", "more_council", "more_front", "more_organizations", "more_ledger", "more_chronicle", "more_canon")) { tab("nav_MORE"); tap(row); assertFalse("$row", seen("more_guide")); compose.onAllNodesWithText("nicht mehr vorhanden", substring = true).assertCountEquals(0); shot("mehr-$row"); swipeBack(); assertTrue(row, seen("nav_MORE")) }
        tab("nav_MORE"); shot("weg-03-mehr"); tap("more_glossary"); type("Begriff suchen", "Bereitschaft"); tag("glossary"); assertTrue("einsatzfähig" in content("glossary")) }
    @Test fun theOverviewKeepsWhatTheFirstPageHad() { enter(); overview(); shot("weg-04-lagebild"); for (part in listOf("today_account", "daily_brief")) tag(part).performScrollTo(); back(); assertTrue(seen("nav_TODAY")) }
    @Test fun peopleInTheirPlace() { enter(); tap("way_people"); tag("circle"); shot("weg-05-personal"); val somebody = ChatDesk.staff(world).first(); tap("circle_${somebody.id.value}"); tag("person_bond"); shot("weg-06-person"); tap("person_write"); tag("chat_input"); swipeBack(); swipeBack(); tap("circle_all"); tag("campaign_list"); shot("weg-07-alle") }
    @Test fun aStepThatIsGoneDoesNothing() { enter(); val step = PlayerJourney.of(world).now; tap("duty_accept"); settle { world.service.active != null }; assertNull(PlayerJourney.holds(world, step)); assertNotEquals(step.key, PlayerJourney.of(world).now.key); shot("weg-08-danach") }
}

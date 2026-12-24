package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/**
 * From the empty main menu to the second loading, six times: an officer who is sent, an officer who cannot be sent, a Padawan, a Padawan the own figure
 * may not teach, a friend without any office, and nobody. No save is prepared and no order is given behind the back of the page.
 */
abstract class DayOneFlow : UiFlow(null) {
    private val draft get() = checkNotNull(vm.originDraft)
    private val mira = Encounters.companion

    @Test fun commanderIsSentAndServes() {
        figure("JEDI_GENERAL"); choose("COMMANDER"); person("Mira", "Voss"); preview("commander", "Mira"); launch()
        assertEquals(PositionKind.DEPUTY, ServicePosts.current(world, mira)?.kind)
        firstDay("Mira Voss", "commander"); atWork("Mira Voss")
        planned("commander"); val before = saveLeaveAndLoad("Kommandantin"); same(before); atWork("Mira Voss"); shot("tag-commander-geladen"); told(before)
    }

    /** Somebody without an office has nobody to command. The wish is called a wish, and no document claims anything else. */
    @Test fun commanderCannotBeSentToACitizen() {
        figure("CITIZEN"); tag("role_COMMANDER").performScrollTo().assert(hasText("Nur vormerken")); shot("tag-commander-unmoeglich")
        choose("COMMANDER"); person("Mira", "Voss"); preview("commander-wunsch", "Mira"); launch()
        assertNotNull(world.wish); assertTrue(world.officialAssignments.isEmpty()); assertNull(world.servicePlan.firstDay); assertFalse(seen("first_day"))
        firstWork(); tab("nav_MANAGE"); compose.waitForIdle(); assertFalse("keine erfundene Zuteilung", inList("official_assignment"))
        val before = saveLeaveAndLoad("Nur ein Wunsch"); same(before); assertEquals(before.wish, world.wish); assertEquals(before.service, world.service)
    }

    @Test fun padawanIsEntrustedAndTaught() {
        figure("JEDI_GENERAL"); choose("PADAWAN"); person("Lina", "Vale", "17"); preview("padawan", "Lina"); launch()
        assertEquals("Jedi-Rat", world.officialAssignments.single().assigningInstitution)
        firstDay("Lina Vale", "padawan"); atWork("Lina Vale")
        planned("padawan"); val done = world.mentorRelationships.single().plan.sumOf { it.completedSessions }
        val before = saveLeaveAndLoad("Padawan"); same(before); atWork("Lina Vale"); told(before)
        assertEquals(done, world.mentorRelationships.single().plan.sumOf { it.completedSessions })
    }

    /** First an age nobody may be sent into service with, then an own career that does not allow teaching. Both say why, and both have a way out. */
    @Test fun padawanWithWrongDetailsIsExplained() {
        figure("JEDI_GENERAL"); choose("PADAWAN"); person("Lina", "Vale", "12")
        tag("companion_age_problem").performScrollTo().assertIsDisplayed(); shot("tag-padawan-alter"); tap("setup_DOSSIER"); locked("origins_launch_campaign")
        tap("setup_CIRCLE"); type("companion_age", "17"); assertFalse(seen("companion_age_problem"))
        // The own career is changed after the role was chosen. A citizen teaches no Padawan.
        repeat(3) { if (!seen("templates")) { tap("origins_back"); Host.breath(compose) } }; tag("templates"); if (!seen("v1.CITIZEN")) tap("templates"); tap("v1.CITIZEN"); words("Ersetzen"); tap("setup_CIRCLE"); tag("role_problem").performScrollTo().assertIsDisplayed(); shot("tag-padawan-unmoeglich")
        tap("role_instead"); assertNotEquals(CompanionRole.PADAWAN, CompanionRoles.of(draft)); assertFalse(seen("role_problem")); val role = CompanionRoles.of(draft)
        launch(); assertTrue(world.mentorRelationships.none { it.studentId == mira }); assertEquals(role != CompanionRole.NONE, mira in world.peopleById)
        val before = saveLeaveAndLoad("Zu jung"); same(before)
    }

    /** A friend with a life of their own: found under the contacts from the first hour, asked, answered, invited. */
    @Test fun friendWithoutOfficeIsThereFromTheFirstHour() {
        figure("CITIZEN"); choose("FRIEND"); person("Mira", "Vale", "29"); preview("freund", "Mira"); launch()
        assertTrue(world.officialAssignments.isEmpty()); assertFalse(seen("first_day")); assertTrue(world.together(world.playerId, mira))
        tab("nav_HOLONET"); tap("near_${mira.value}"); tag("chat_input"); compose.onNodeWithTag("chat_input").performTextInput("Hallo Mira, wie geht es dir?"); Host.typed(compose); tap("chat_send"); settle { true }
        val chat = Chats.direct(mira); waitFor { world.chats.first { it.id == chat }.messages.any { it.author == mira } }; shot("tag-freund-antwort")
        back(); val before = saveLeaveAndLoad("Freundin"); same(before); tab("nav_HOLONET"); tap("near_${mira.value}"); tag("chat_messages")
        assertEquals(before.chats, world.chats)
    }

    @Test fun nobodyMeansNobody() {
        figure("JEDI_GENERAL"); choose("NONE"); assertFalse(seen("companion_form")); waitFor { seen("day_one_0") }; shot("tag-allein"); launch()
        assertNull(world.peopleById[mira]); assertFalse(seen("first_day")); planned("allein"); firstWork(); assertNull(world.peopleById[mira])
        val before = saveLeaveAndLoad("Allein"); same(before); assertEquals(before.service, world.service)
    }

    // ---- hands -------------------------------------------------------------------------------------------------------

    private fun figure(path: String) { compose.waitUntil(Host.PATIENCE) { idle(); seen("new_campaign") && !vm.busy }; tap("new_campaign"); tag("templates"); if (!seen("v1.$path")) tap("templates"); tap("v1.$path"); type("Name", "Ari Sol"); tap("setup_CIRCLE"); tag("companion_roles") }
    private fun choose(role: String) { tap("role_$role"); assertEquals(CompanionRole.valueOf(role), CompanionRoles.of(draft)) }
    private fun person(first: String, last: String, age: String? = null) { type("Vorname", first); type("Nachname", last); age?.let { type("companion_age", it) }; words("Weiblich"); assertEquals("$first $last", draft.companion.name); age?.let { assertEquals(it.toInt(), draft.companion.age) } }
    /** The page shows the first day before anything is decided, with the names that were typed. */
    private fun preview(name: String, who: String) { waitFor { seen("day_one_0") && who in content("day_one") }; tag("day_one").performScrollTo(); shot("tag-$name-vorschau") }
    /** The button is there, cannot be pressed, and the reason stands beside it. */
    private fun locked(value: String) { tag(value); assertTrue("$value ist nicht gesperrt", compose.onAllNodes((hasTestTag(value) or hasAnyAncestor(hasTestTag(value))) and isNotEnabled()).fetchSemanticsNodes().isNotEmpty()) }
    private fun launch() { tap("setup_DOSSIER"); Host.breath(compose); tap("origins_launch_campaign"); compose.waitUntil(Host.PATIENCE) { idle(); vm.world.value != null && !vm.busy && seen("campaign_list") }; settle { true }; assertEquals(0L, world.hour) }
    private fun waitFor(done: () -> Boolean) = compose.waitUntil(Host.PATIENCE) { idle(); done() }
    private fun inList(value: String) = runCatching { listed(value) }.isSuccess

    /** Arrival, welcome, first duty, result. The post is written on the page and not only in the save. */
    private fun firstDay(name: String, shots: String) {
        listed("first_day"); if (!seen("first_day_notice")) tap("first_day_facts"); assertTrue(name in content("first_day_notice")); shot("tag-$shots-zuteilung"); tap("first_day_next"); settle { true }; tap("welcome_WARM"); settle { world.servicePlan.firstDay?.welcome == Welcome.WARM }
        tap("first_duty_0"); settle { true }; repeat(6) { if (world.servicePlan.firstDay?.step == FirstDayStep.SERVICE) { tap("first_day_go"); settle { true } } }
        tag("first_day_result"); assertTrue(world.servicePlan.dates.single().let { !it.state.open && !it.report.isNullOrBlank() }); shot("tag-$shots-bilanz"); tap("first_day_close"); settle { world.servicePlan.firstDay?.step == FirstDayStep.CLOSED }
        assertFalse(seen("first_day"))
    }
    /** The day after the introduction: something is offered, its preview says what it changes, it is entered, the clock goes there, and the page tells what came of it. */
    private fun planned(shots: String) {
        tab("nav_TODAY"); settle { true }; arrive(); val offer = DayBoard.of(world).duties.firstOrNull() ?: throw AssertionError("Der Tag bietet nichts an: ${DayBoard.of(world)}"); val row = "offer_${offer.kind!!.name}"; val known = world.servicePlan.dates.size
        listed("day_offers"); tag(row).performScrollTo(); shot("tag-$shots-angebote"); tap(row); assertTrue(content("offer_preview"), offer.effects.first() in content("offer_preview")); tag("offer_take").performScrollTo(); shot("tag-$shots-angebot"); tap("offer_take"); settle { world.servicePlan.dates.size == known + 1 }
        val date = world.servicePlan.dates.last(); assertEquals(offer.kind, date.kind); assertEquals(offer.person, date.personId); assertEquals(offer.hour, date.hour)
        repeat(12) { if (world.servicePlan.dates.first { it.id == date.id }.state.open) onward() }
        val held = world.servicePlan.dates.first { it.id == date.id }; assertFalse("$held", held.state.open); assertNotNull("$held", held.reaction); listed("next_up"); tag("day_outcome").performScrollTo(); assertTrue(content("day_outcome"), held.reaction!! in content("day_outcome")); shot("tag-$shots-ergebnis")
        assertEquals("nur einmal", 1, world.servicePlan.dates.count { it.id == date.id }); assertTrue(DayBoard.of(world).duties.none { it.key == offer.key })
    }
    /** The way of the two so far, once, and the same after loading. */
    private fun told(before: WorldState) {
        assertEquals(before.story, world.story); assertEquals(1, world.story.entries.count { it.key == "assigned.${mira.value}" }); assertEquals(1, world.story.entries.count { it.key == "shared.${mira.value}" })
        tab("nav_PROFILE"); settle { true }; listed("story"); assertTrue(content("story"), "tritt an deine Seite" in content("story") || "Der erste Dienst mit" in content("story")); shot("tag-geschichte")
    }
    /** Who was sent stands under Kommando with name and post, exactly once in the chronicle, and can be written to. */
    private fun atWork(name: String) {
        val record = world.officialAssignments.single(); assertEquals(1, world.chronicle.recent.count { it.triggerId == record.id })
        tab("nav_MANAGE"); settle { true }; listed("official_assignment"); assertTrue(name in content("official_assignment"))
    }
    /** The first job without anybody at one's side: read and accepted. Without a fleet it is also carried through to its report. */
    private fun firstWork() {
        tab("nav_TODAY"); settle { true }; arrive(); tap("duty_briefing"); tag("duty_details"); tap("duty_accept"); settle { world.service.active?.phase.let { it != null && it != DutyPhase.OFFER } }
        listed("duty_next"); assertTrue(content("duty_next"), Regex("Schritt \\d von \\d").containsMatchIn(content("duty_next"))); if (world.service.active!!.fleet != null) return
        repeat(20) { if (world.service.last.isBlank()) { listOf("duty_file", "duty_step", "duty_careful", "duty_time").firstOrNull { inList(it) && compose.onAllNodes(hasTestTag(it) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }?.let { tap(it); settle { true } } ?: onward() } }
        assertTrue("Die erste Aufgabe ist nicht fertig geworden: ${world.service.active}", world.service.last.isNotBlank())
    }
    private fun same(before: WorldState) { assertEquals(before.officialAssignments, world.officialAssignments); assertEquals(before.servicePlan, world.servicePlan); assertEquals(before.mentorRelationships, world.mentorRelationships)
        assertEquals(before.people.size, world.people.size); assertEquals(before.hour, world.hour); assertEquals(before.chronicle.recent.size, world.chronicle.recent.size); assertEquals(before.relationships, world.relationships) }
}

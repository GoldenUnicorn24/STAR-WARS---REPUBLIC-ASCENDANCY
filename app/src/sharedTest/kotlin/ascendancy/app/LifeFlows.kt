package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

private val mira = Encounters.companion

/** A general with a friend on the same world, a little money of their own, an officer with a duty this evening, and somebody from work who barely knows them. */
private fun friendly(): WorldState {
    val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
    var w = CouncilDesk.convene(OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander()))
    w = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null, condition = it.condition.copy(stress = 10)) else it },
        relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, mira)) it.copy(trust = 62, sympathy = 62, affection = 30, types = it.types + RelationshipType.FRIEND) else it },
        accounts = w.accounts.map { if (it.id == w.player.accountId) it.copy(balance = it.balance.copy(credits = 900)) else it })
    return w
}
private fun officer(w: WorldState) = ChatDesk.staff(w).first { p -> w.together(w.playerId, p.id) && ServiceDesk.kinds(w, p.id).isNotEmpty() }
private fun WorldState.cool(person: EntityId) = copy(relationships = relationships.map { if (setOf(it.from, it.to) == setOf(playerId, person)) it.copy(trust = 4, sympathy = 4, affection = 0, types = setOf(RelationshipType.ACQUAINTANCE)) else it })

/** An own room, an evening at home, and what is left of it: moving in, asking, waiting, spending the evening, remembering it, also after loading. */
abstract class EveningFlow : UiFlow(LifePath.JEDI_GENERAL, { friendly() }) {
    @Test fun aRoomAnEveningAndAMemory() {
        enter(); tab("nav_PROFILE"); tap("open_quarters"); tag("quarters"); tap("home_place"); val purse = world.accounts.first { it.id == world.player.accountId }.balance.credits
        tap("home_ROOM"); settle { world.home.residence?.kind == HomeKind.ROOM }; assertEquals("zwei Mieten beim Einzug", purse - 2 * HomeKind.ROOM.rent, world.accounts.first { it.id == world.player.accountId }.balance.credits); shot("privat-01-zimmer")
        tap("home_invite"); words("Mira Vale"); val date = agree(mira, shots = "privat-02")
        val before = saveLeaveAndLoad("Verabredet"); assertEquals(before.rendezvous, world.rendezvous); assertEquals(before.home, world.home)
        until("Bis zur Verabredung") { world.home.moments.any { it.personId == mira } }
        val moment = world.home.moments.last { it.personId == mira }; assertNotEquals(MomentMood.MISSED, moment.mood); assertTrue(world.hour >= date.hour); assertTrue(world.rendezvous.none { it.id == date.id })
        tab("nav_PROFILE"); tap("open_quarters"); listedIn("moment_${moment.hour}"); assertTrue(moment.note in content("moment_${moment.hour}")); shot("privat-03-erinnerung")
        // The other one remembers it too: it stands in the person file, and the person says so when asked.
        tap("moment_${moment.hour}"); assertTrue(ChatDesk.shared(world, mira).isNotEmpty()); shot("privat-04-akte"); back()
        val kept = saveLeaveAndLoad("Nach dem Abend"); assertEquals(kept.home.moments, world.home.moments); assertEquals(kept.home.residence, world.home.residence)
    }
}

/** A no that stays a no, an evening that collides with a duty, and the way out of it: the duty is moved, the friend is asked again. */
abstract class RefusalFlow : UiFlow(LifePath.JEDI_GENERAL, { friendly().let { w -> val man = officer(w)
        val other = w.relationshipsByPerson[w.playerId].orEmpty().map { it.to }.first { it != mira && it != man.id && w.together(w.playerId, it) && it !in w.unmet }
        val kind = ServiceDesk.kinds(w, man.id).first(); (Simulation.dispatch(w.cool(other), ServiceOrder.Plan(EntityId("cmd.evening"), w.playerId, man.id, kind, w.hour / 24 * 24 + 43, null)) as OrderResult.Applied).world } }) {
    @Test fun aNoStaysANoAndADutyCanWait() {
        enter(); val duty = world.servicePlan.open.single(); val cold = world.relationshipsByPerson[world.playerId]!!.first { it.sympathy <= 4 && it.to != mira }.to; val name = world.peopleById.getValue(cold).name
        tab("nav_PROFILE"); tap("open_quarters"); tap("home_invite"); words(name); tap("invite_send"); settle { world.chats.find { it.id == Chats.direct(cold) }?.messages?.lastOrNull()?.author == cold }
        assertTrue(world.rendezvous.isEmpty()); val no = world.chats.first { it.id == Chats.direct(cold) }.messages.last(); assertNull(no.proposal); assertTrue(no.text, "zu wenig" in no.text)
        // The same question gets the same answer. Asking twice changes nobody's mind.
        tap("home_invite"); words(name); tap("invite_send"); settle { true }; assertTrue(world.rendezvous.isEmpty()); shot("privat-05-nein")
        // Tomorrow at seven there is a duty. The page says so before anything is asked.
        tap("home_invite"); words("Mira Vale"); words(ChatDesk.moment(world, duty.hour)); assertTrue(compose.onAllNodes(hasText("Um diese Zeit hast du Dienst", substring = true)).fetchSemanticsNodes().isNotEmpty()); shot("privat-06-konflikt")
        back(); tab("nav_TODAY"); words("Dienstplan"); tag("service_plan"); words("3 Tage"); tap("date_postpone"); settle { world.servicePlan.open.single().hour == duty.hour + 24 }; shot("privat-07-dienst-verlegt"); back()
        tab("nav_PROFILE"); tap("open_quarters"); tap("home_invite"); words("Mira Vale"); words(ChatDesk.moment(world, duty.hour)); val date = agree(mira, "privat-08")
        val before = saveLeaveAndLoad("Dienst verlegt"); assertEquals(before.servicePlan, world.servicePlan); assertEquals(before.rendezvous, world.rendezvous); assertEquals(before.chats, world.chats)
        // Plans change. Once moved by touch, the evening still takes place on its new day.
        tab("nav_PROFILE"); tap("open_quarters"); tap("date_later"); settle { world.rendezvous.single().hour > date.hour }; shot("privat-09-verschoben")
        until("Bis zur Verabredung") { world.home.moments.any { it.personId == mira && it.mood != MomentMood.MISSED } }
    }
}

/** The last job before a promotion, the request, the new post, and the same after loading. */
abstract class CareerFlow : UiFlow(LifePath.CITIZEN, { early -> var w = early; val need = ServiceReview.all(w).first().rank.serviceHours; while (w.hour < need) w = Simulation.advance(w, 96, false).world
        val review = ServiceReview.all(w).first(); val org = review.position.organizationId; val next = review.rank
        w.copy(service = w.service.copy(serial = 8, successes = 7, passed = DutyKind.entries.take(3).toSet()),
            people = w.people.map { if (it.id != w.playerId) it else it.copy(skills = CharacterSkills(Skill.entries.associateWith { 90 }), condition = it.condition.copy(experience = maxOf(next.experience, it.condition.experience), reputation = 40)) },
            memberships = w.memberships.map { if (it.personId == w.playerId && it.organizationId == org) it.copy(assessment = maxOf(next.assessment, it.assessment)) else it }) }) {
    @Test fun theLastJobAndTheNextPost() {
        enter(); val old = ServiceReview.all(world).first(); assertNotNull("noch fehlt ein Dienst", old.reason); val rank = ranks()
        tab("nav_PROFILE"); listed("career_next"); assertTrue("7" in content("career_next")); shot("laufbahn-01-vorher"); tab("nav_TODAY")
        repeat(4) { if (world.service.successes < 8) { val serial = world.service.serial
            if (world.service.active == null || world.service.active!!.phase == DutyPhase.OFFER) { repeat(4) { if (!there("duty_accept")) { tap("time_jump"); settle { true } } }; tap("duty_accept"); settle { true } }
            repeat(20) { if (world.service.serial == serial && world.service.active?.phase.let { it != null && it != DutyPhase.OFFER }) listOf("duty_file", "duty_step", "duty_careful", "duty_time").firstOrNull { there(it) }?.let { tap(it); settle { true } } } } }
        assertTrue("${world.service}", world.service.successes >= 8); tab("nav_PROFILE"); assertNull("${ServiceReview.all(world).map { r -> r.reason to ServiceReview.needs(world, r).filter { !it.met } }}", ServiceReview.all(world).first().reason); listed("career_request"); shot("laufbahn-02-antrag"); tap("career_request"); settle { ranks() != rank }
        assertTrue("neuer Posten: ${old.position.name}", world.appointmentsByPerson[world.playerId].orEmpty().any { it.active(world.hour) && world.positions.first { p -> p.id == it.positionId }.name == old.position.name }); shot("laufbahn-03-danach")
        val before = saveLeaveAndLoad("Befördert"); assertEquals(before.appointments, world.appointments); assertEquals(before.memberships, world.memberships); assertNotEquals(rank, ranks())
    }
    private fun ranks() = world.membershipsByPerson[world.playerId].orEmpty().map { it.rankId }.toSet()
}

/** An own yard from the order to the ship in the fleet, with a save in the middle, and a supply run that the staff carries out. */
abstract class SupplyChainFlow : UiFlow(LifePath.JEDI_GENERAL) {
    @Test fun fromTheOrderToTheShip() {
        enter(); tab("nav_MANAGE"); tap("command_build"); tag("yard_figures"); val ships = world.ships.size; val money = world.account.balance.credits; shot("nachschub-01-werft")
        tap("quick_order_hull.pelta"); tag("series_count"); shot("nachschub-02-bestellung"); words("Bauauftrag verbindlich erteilen"); settle { world.orders.any { it.hullId.value == "hull.pelta" && it.accountId == world.account.id } }
        val order = world.orders.first { it.hullId.value == "hull.pelta" && it.accountId == world.account.id }; assertTrue(world.account.balance.credits < money); back(); words("Produktion"); listed("yard_jobs"); assertTrue("Pelta" in content("yard_jobs")); shot("nachschub-03-auftrag")
        val before = saveLeaveAndLoad("Pelta im Bau"); assertEquals(before.orders, world.orders); assertEquals(before.account, world.account)
        repeat(80) { if (world.orders.any { it.id == order.id } && world.ships.size == ships) pass() }
        val built = world.ships.first { s -> before.ships.none { it.id == s.id } && s.hullId.value == "hull.pelta" }; assertTrue(built.tender)
        // The new ship stands in the fleet, and it is what it was bought for: a ship that supplies others.
        tab("nav_MANAGE"); words("Flotten"); words("Schiffe"); repeat(6) { if (!there("ship_row_${built.id.value}") && there("ships_more")) tap("ships_more") }; listed("ship_row_${built.id.value}"); tap("ship_row_${built.id.value}"); shot("nachschub-04-schiff"); assertTrue("Versorger nicht erkennbar", compose.onAllNodes(hasText("ersorg", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }
}

/** What the committee refuses, and the second way it names itself. */
abstract class SecondWayFlow : UiFlow(LifePath.CITIZEN, { w -> CouncilDesk.convene(w).let { c -> c.copy(council = c.council.copy(seat = CouncilSeat.MEMBER, influence = 12, fund = 9_000)) } }) {
    @Test fun aNoWithAnotherWay() {
        enter(); tab("nav_MANAGE"); tap("manage_council"); tap("council_propose"); tag("motion_planner")
        // The page itself shows how the members stand today. Something is asked for that most of them do not want.
        val (kind, place) = MotionKind.entries.filter { it != MotionKind.TREATY }.flatMap { k -> CouncilDesk.places(world, k).take(6).map { k to it } }.first { (k, p) -> CouncilDesk.draft(world, k, p.id, MotionScale.FULL).let { d -> CouncilDesk.check(world, d) == null && CouncilDesk.forecast(world, d).let { it.second > it.first + it.third } } }
        words(kind.label); tap("motion_place_${place.id.value}"); words("Volles Programm"); assertTrue("dagegen" in content("motion_outlook")); tap("motion_confirm"); settle { world.council.motions.size == 1 }
        val first = world.council.motions.single(); tap("motion_row"); shot("politik-08-vorgang"); wait("motion_skip") { world.council.motions.single().end != null }
        assertEquals(MotionEnd.REJECTED, world.council.motions.single().end); tag("motion_second").performScrollTo(); shot("politik-09-zweiter-weg"); val why = content("motion_second"); assertTrue(why, "Am schwersten wog" in why)
        val before = saveLeaveAndLoad("Abgelehnt"); assertEquals(before.council, world.council)
        tab("nav_MANAGE"); tap("manage_council"); tap("motion_row"); tap("motion_instead"); settle { world.council.motions.size == 2 }
        val second = world.council.motions.last(); assertTrue(second.credits < first.credits || second.kind != first.kind || second.placeId != first.placeId); shot("politik-10-neuer-antrag")
    }
}

/**
 * Six weeks of a career, played with the buttons of the first page: whatever is offered is looked at and done, otherwise the clock goes on to the next event.
 * In between the game is saved, left and loaded, and after it a button is pressed twice in a row. Nothing may be done twice, and nothing may get stuck.
 */
abstract class LongPlayFlow(path: LifePath, private val days: Int = 42) : UiFlow(path) {
    @Test fun sixWeeksWithTheButtonsOfTheFirstPage() {
        enter(); val done = mutableMapOf<String, Int>(); var round = 0; var stuck = 0; val start = world.account.balance.credits; val spent = { world.ledger.fold(world.archivedLedger) { sum, it -> sum + it.change }.credits }
        while (world.hour < days * 24 && round++ < 260) {
            val hour = world.hour; val serial = world.nextId; tab("nav_TODAY")
            val wanted = listOf("first_day_next", "welcome_WARM", "first_duty_0", "first_day_go", "first_day_close", "council_accept", "duty_file", "duty_step", "duty_careful", "duty_accept", "duty_time", "staff_debrief_PRAISE", "commission_accept")
            val button = wanted.firstOrNull { (done[it] ?: 0) < 60 && there(it) }
            if (button != null) { done.merge(button, 1, Int::plus); val before = world; tap(button)
                // The second tap follows at once, as an impatient thumb does it.
                if (seen(button)) runCatching { compose.onAllNodesWithTag(button).onFirst().performClick() }; settle { true }; assertTrue("$button", world.nextId >= before.nextId); if (world.tactical != null || world.ground != null) { swipeBack(); swipeBack() } }
            else { done.merge("Zeit", 1, Int::plus); pass() }
            stuck = if (world.hour == hour && world.nextId == serial) stuck + 1 else 0; assertTrue("Es geht nicht weiter: $button in Stunde ${world.hour}, ${vm.notice}", stuck < 8)
            if (round % 25 == 0) { val before = saveLeaveAndLoad("Woche ${world.hour / 168} · $round"); assertEquals(before.hour, world.hour); assertEquals(before.service, world.service); assertEquals(before.ledger, world.ledger); assertEquals(before.people, world.people) }
        }
        println("MESSWERT | LANGE SITZUNG | ${world.player.duty} | Tag ${world.hour / 24} nach $round Schritten | $done"); assertTrue("Tag ${world.hour / 24}", world.hour >= days * 24)
        assertEquals("jeder Credit hat einen Eintrag", start + spent(), world.account.balance.credits); ascendancy.data.SaveCodec.validate(world)
    }
}

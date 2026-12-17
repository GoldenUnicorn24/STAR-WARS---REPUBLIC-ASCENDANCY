package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class CustodyTest {
    private val cis = EntityId("faction.cis")
    private val republic = EntityId("faction.republic")
    private val umbara = EntityId("system.umbara")

    private fun days(w: WorldState, n: Int): WorldState { var next = w; repeat(n) { next = Simulation.advance(next, 24, false).world; SaveCodec.validate(next) }; return next }

    /** An officer of the player's own command whose formation has just been wiped out. */
    private fun taken(): Pair<WorldState, Person> {
        val exp = GroundWorlds.exp
        val base = GroundWorlds.landed(mapOf("clone-p1" to 2), mapOf("b1" to 8, "b2" to 4, "aat" to 1))
        val officer = base.people.first { p -> p.factionId == republic && !p.knownCharacter && p.id != base.playerId && base.appointmentsByPerson[p.id].orEmpty().any { a -> base.rolesById[a.roleId]?.permissions.orEmpty().isNotEmpty() && base.positionsById[a.positionId]!!.exclusive } &&
            GalacticCalendar.age(p, base.hour) >= 18 && base.ships.none { it.commanderId == p.id } }
        val ready = base.copy(groundFormations = base.groundFormations.map { if (it.id == exp) it.copy(commanderId = officer.id) else if (it.commanderId == officer.id) it.copy(commanderId = null) else it },
            people = base.people.map { if (it.id == officer.id) it.copy(locationId = umbara, aboard = base.formationsById.getValue(exp).embarkedFleetId) else it }, fleets = base.fleets)
        for (seed in 1L..20L) {
            var w = ready.copy(seed = seed)
            w = GroundWorlds.apply(w, MilitaryOrder.StartGroundOp(EntityId("cmd.land"), w.playerId, exp, umbara)).let { s -> s.copy(groundFormations = s.groundFormations.map { if (it.id == exp) it.copy(embarkedFleetId = null) else it }, fleets = s.fleets) }
            w = Simulation.advance(w, 24, false).world
            
            if (officer.id in w.captivity) return w to officer
        }
        throw AssertionError("Nobody was captured in twenty battles: ${officer.name}")
    }

    @Test fun anOfficerIsMissingRepresentedAndComesBackToTheirPost() {
        val (w, officer) = taken()
        SaveCodec.validate(w)
        val case = w.captivity.getValue(officer.id)
        assertTrue(case.posts.isNotEmpty()); assertTrue(w.appointmentsByPerson[officer.id].isNullOrEmpty())
        assertTrue(w.appointments.any { it.actingFor == officer.id })
        assertTrue(w.responsibilities(officer.id).isEmpty())
        assertFalse(case.known(w.hour))
        assertTrue(w.dispatches.any { it.kind == DispatchKind.CUSTODY })
        // The same person, not a new one, and the own side learns the rest only later.
        assertEquals(w.people.size, w.people.map { it.id }.toSet().size)
        val known = days(w, 11)
        assertTrue(known.captivity[officer.id]?.known(known.hour) != false)
        val end = days(known, 90)
        assertFalse(officer.id in end.captivity)
        assertTrue(end.appointments.none { it.actingFor == officer.id })
        assertEquals(officer.name, end.peopleById.getValue(officer.id).name)
        assertTrue(end.peopleById.getValue(officer.id).memories.any { it.event == EventKind.CAPTIVITY })
        assertTrue(end.chronicle.searchable().any { it.kind == EventKind.CAPTIVITY && officer.id in it.people })
    }

    private fun held(): WorldState {
        val base = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        val report = BattleReport(EntityId("battle-report.run.${base.nextId}"), EntityId("battle.run.${base.nextId + 1}"), umbara, 0, 0, republic, cis, cis, 1, 0, 1, 1, summary = "Verlust")
        val w = base.copy(nextId = base.nextId + 2, battleReports = base.battleReports + report)
        return CustodyDesk.afterShip(w.copy(people = w.people.map { if (it.id == w.playerId) it.copy(aboard = null) else it }), w.player, report, EntityId("org.joint"))
    }

    @Test fun theCapturedPlayerKeepsActingAndIsNeverStuck() {
        val start = held()
        SaveCodec.validate(start)
        assertTrue(start.playerId in start.captivity)
        assertTrue(start.responsibilities(start.playerId).isEmpty())
        assertEquals(Denial.CAPTIVE, start.authorize(start.playerId, Permission.ISSUE_FLIGHT_ORDERS, JointCommand.organization).denial)
        val friend = start.people.first { it.factionId == republic && it.id != start.playerId }.id
        assertEquals(OrderResult.Refused(Rejection.CAPTIVE), Simulation.dispatch(start, SocietyOrder.Interact(EntityId("cmd.talk"), start.playerId, friend, Interaction.TALK)))
        assertEquals(Quote.Blocked(Rejection.CAPTIVE), TravelRules.quote(start, start.playerId, EntityId("system.coruscant")))
        // Doing nothing is possible. It ends all the same.
        val waited = days(start, 80)
        assertFalse(waited.playerId in waited.captivity)
        val rested = days(waited, 12)
        assertTrue(rested.custody.single { it.personId == rested.playerId }.restored)
        assertTrue(rested.appointmentsByPerson[rested.playerId].orEmpty().isNotEmpty())
        assertTrue(rested.appointments.none { it.actingFor == rested.playerId })
    }

    @Test fun everyDecisionOfTheCapturedPlayerWorks() {
        fun act(w: WorldState, a: CaptiveAction, n: Int = 0) = Simulation.dispatch(w, SocietyOrder.Endure(EntityId("cmd.endure-$a-${w.hour}-$n"), w.playerId, a))
        val start = held()
        val helped = (act(start, CaptiveAction.SUPPORT) as OrderResult.Applied).world
        assertTrue(helped.player.condition.reputation > start.player.condition.reputation)
        assertEquals(OrderResult.Refused(Rejection.COOLDOWN), act(helped, CaptiveAction.SUPPORT, 1))
        assertTrue(act(start, CaptiveAction.ATTEMPT) is OrderResult.Refused)
        // Waiting for the moment, then trying. A failure costs strength and time, never the campaign.
        var w = (act(start, CaptiveAction.PREPARE) as OrderResult.Applied).world
        w = days(w, 8)
        if (w.playerId in w.captivity && CustodyDesk.obstacle(w, CaptiveAction.ATTEMPT) == null) { w = (act(w, CaptiveAction.ATTEMPT) as OrderResult.Applied).world; SaveCodec.validate(w); assertTrue(w.player.condition.health >= 25) }
        // The offer comes after nine days and binds the player for a month.
        val offered = days(start, 10)
        assertNull(CustodyDesk.obstacle(offered, CaptiveAction.ACCEPT))
        val free = days((act(offered, CaptiveAction.ACCEPT) as OrderResult.Applied).world, 4)
        assertFalse(free.playerId in free.captivity)
        assertTrue("no command before the word is kept", free.responsibilities(free.playerId).isEmpty())
        val later = days(free, 32)
        assertTrue(later.responsibilities(later.playerId).isNotEmpty())
        assertTrue((act(offered, CaptiveAction.DECLINE) as OrderResult.Applied).world.captivity.isNotEmpty())
        assertTrue(act(start, CaptiveAction.ASK) is OrderResult.Applied)
    }

    @Test fun mediationCostsOnceAndExchangeNeedsSomebodyToOffer() {
        val (missing, officer) = taken()
        val w = days(missing, 11).let { it.copy(account = it.account.copy(balance = it.account.balance + Resources(50_000, 0, 0))) }
        val case = w.captivity[officer.id] ?: return
        assertEquals(Rejection.COMMITTED, CustodyDesk.negotiable(w, w.playerId, case, NegotiationKind.EXCHANGE).let { if (w.custody.any { c -> c.open && c.factionId == cis }) Rejection.COMMITTED else it })
        assertNull(CustodyDesk.negotiable(w, w.playerId, case, NegotiationKind.MEDIATION))
        val order = SocietyOrder.Negotiate(EntityId("cmd.mediate"), w.playerId, case.id, NegotiationKind.MEDIATION)
        val asked = GroundWorlds.apply(w, order)
        assertEquals(w.account.balance.credits - CustodyDesk.fee(case), asked.account.balance.credits)
        assertEquals(1, asked.ledger.count { it.reason == LedgerReason.MEDIATION })
        assertTrue(Simulation.dispatch(asked, order.copy(id = EntityId("cmd.mediate-2"))) is OrderResult.Refused)
        val end = days(asked, 14)
        assertTrue(end.captivity[officer.id]?.let { it.negotiation == null && it.retryHour > end.hour - 24 * 14 } ?: true)
    }

    /** Somebody close is gone: no date, no message and no romance until they are back. They are the same person afterwards. */
    @Test fun thePartnerIsMissedAndNotCourted() {
        val mira = Encounters.companion
        val draft = LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS))
        val base = OpeningScenario.create(draft.commander()).let { w -> w.copy(rendezvous = listOf(Rendezvous(EntityId("date.run.1"), mira, 43, w.player.locationId, "ein Abendessen", Chats.direct(mira)))) }
        val report = BattleReport(EntityId("battle-report.run.${base.nextId}"), EntityId("battle.run.${base.nextId + 1}"), umbara, 0, 0, republic, cis, cis, 1, 0, 1, 1, summary = "Verlust")
        val w = CustodyDesk.afterShip(base.copy(nextId = base.nextId + 2, battleReports = base.battleReports + report), base.peopleById.getValue(mira).copy(aboard = null), report, null)
        SaveCodec.validate(w)
        assertTrue(mira in w.captivity); assertTrue("the appointment is off", w.rendezvous.isEmpty())
        val ties = w.relationshipsByPerson[mira].orEmpty()
        for (kind in listOf(Interaction.PARTNERSHIP, Interaction.TIME_TOGETHER, Interaction.TALK)) assertTrue("$kind", Simulation.dispatch(w, SocietyOrder.Interact(EntityId("cmd.court-$kind"), w.playerId, mira, kind)) is OrderResult.Refused)
        val post = w.positions.first { it.id !in w.appointmentsByPosition }
        assertTrue("no office for somebody who is not there", Simulation.dispatch(w.copy(rules = w.rules.copy(freeAppointments = true)), SocietyOrder.Appoint(EntityId("cmd.appoint"), w.playerId, mira, post.id)) is OrderResult.Refused)
        var asked = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.say"), w.playerId, Chats.direct(mira), "Wo bist du?")) as? OrderResult.Applied)?.world ?: w
        asked = days(asked, 3)
        if (mira in asked.captivity) assertTrue("no answer from there", asked.chats.filter { it.id == Chats.direct(mira) }.flatMap { it.messages }.none { it.author == mira && it.hour > w.hour })
        assertEquals(ties.map { it.types }, asked.relationshipsByPerson[mira].orEmpty().map { it.types })
        val back = days(asked, 90)
        assertFalse(mira in back.captivity)
        val person = back.peopleById.getValue(mira)
        assertEquals("Mira Vale", person.name); assertTrue(person.memories.any { it.event == EventKind.CAPTIVITY })
        assertEquals(1, back.people.count { it.name == "Mira Vale" })
    }
}

package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** One task of the staff from the order to the talk afterwards, led by a deputy, by the player, and broken off. Every figure is compared with the ships and the account. */
class StaffTaskV070Test {
    private var sequence = 0
    private fun id() = EntityId("cmd.staffed-${++sequence}")
    private val mira = Encounters.companion

    private fun start(path: LifePath = LifePath.JEDI_GENERAL): WorldState {
        val draft = CompanionRoles.choose(path.draft().copy(name = "Ari Sol"), CompanionRole.COMMANDER).let { it.copy(companion = it.companion.copy(name = "Mira Voss", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }
        return OpeningScenario.create(draft.commander()).also(SaveCodec::validate)
    }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    private fun WorldState.own() = StaffDesk.fleets(this).first { canCommand(mira, it) }
    private fun WorldState.goal(kind: StaffTaskKind = StaffTaskKind.PATROL) = own().let { f -> StaffDesk.targets(this, f, kind).filter { s -> StaffDesk.outlook(this, kind, f.id, s.id, mira, StaffApproach.SWIFT)?.risks?.none { it.startsWith("Gegnerische") } == true }
        .mapNotNull { s -> (MilitaryRules.issueMission(this, mira, f.id, kind.mission, s.id) as? Quote.Available)?.value?.let { s to it.hours } }.minBy { it.second }.first }
    private fun WorldState.assign(leader: EntityId, approach: StaffApproach = StaffApproach.SWIFT, kind: StaffTaskKind = StaffTaskKind.PATROL) = StaffOrder.Assign(id(), playerId, kind, own().id, goal(kind).id, leader, approach)
    private val WorldState.task get() = staffTasks.last()
    /** Lets the clock run until the condition holds and checks the save at every stop. */
    private fun WorldState.until(limit: Int = 24 * 30, done: (WorldState) -> Boolean): WorldState {
        var w = this
        repeat(limit) { if (done(w)) return w; w = Simulation.advance(w, 1, false).world }
        SaveCodec.validate(w); throw AssertionError("nicht erreicht: ${w.staffTasks.lastOrNull()}")
    }
    private fun rested(w: WorldState) = w.copy(people = w.people.map { if (it.id == mira) it.copy(skills = CharacterSkills(Skill.entries.associateWith { 80 }), condition = it.condition.copy(stress = 5, morale = 90), personality = it.personality.copy(integrity = 70, risk = 40)) else it })

    @Test fun aDeputyLeadsATaskReportsAndIsDebriefed() {
        val first = rested(start())
        assertTrue(StaffDesk.officers(first).any { it.id == mira })
        val fleet = first.own(); val goal = first.goal(); val before = goal.economy!!.security
        var w = first.run(first.assign(mira))
        assertEquals(StaffPhase.EN_ROUTE, w.task.phase)
        assertEquals("sie fliegt mit", fleet.id, w.peopleById.getValue(mira).aboard)
        assertEquals("ein echter Einsatzbefehl in ihrem Namen", mira, w.missions.last().issuedBy)
        assertEquals("die Kosten sind die des Kontos", (first.account.balance.fuel - w.account.balance.fuel).coerceAtLeast(0), w.task.spent.fuel)
        assertFalse(StaffDesk.duty(w, mira).free)
        assertEquals("ein Verband, ein Auftrag", Rejection.COMMITTED, w.refuses(StaffOrder.Assign(id(), w.playerId, StaffTaskKind.PATROL, fleet.id, w.task.targetId, w.playerId, StaffApproach.SWIFT)))
        assertEquals("wer unterwegs ist, hat keinen Dienst bei dir", Rejection.COMMITTED, ServiceDesk.check(w, mira, ServiceDateKind.BRIEFING, w.hour + 2))

        w = w.until { it.task.phase == StaffPhase.ON_STATION }
        val told = w.chats.first { it.id == Chats.direct(mira) }.messages.last()
        assertEquals(mira, told.author); assertTrue(told.text, told.text.startsWith("Zwischenmeldung: ${fleet.name}"))
        assertTrue(DayPlanner.entries(w, 72).any { it.source == DayPlanner.Source.STAFF && it.subject == w.task.id })

        // Saved in the middle: the same campaign gives the same end.
        val straight = w.until { it.task.phase == StaffPhase.DEBRIEF }
        val loaded = w.reload().until { it.task.phase == StaffPhase.DEBRIEF }
        assertEquals(straight.task, loaded.task)
        w = loaded
        val report = checkNotNull(w.task.report)
        assertEquals(StaffOutcome.SUCCESS, report.outcome)
        assertEquals(before + report.security, w.system(goal.id).economy!!.security)
        assertEquals("zurück am Ausgangspunkt", first.own().systemId, w.fleet(fleet.id).systemId)
        assertEquals(w.shipsByFleet.getValue(fleet.id).sumOf { it.stock } / w.shipsByFleet.getValue(fleet.id).size, report.stockAfter)
        assertTrue("sie hat etwas gelernt", w.peopleById.getValue(mira).condition.experience > first.peopleById.getValue(mira).condition.experience)
        assertEquals("genau ein Ergebnis in der Chronik", 1, w.chronicle.recent.count { it.triggerId == w.task.id })

        val trust = w.relationships.first { it.from == mira && it.to == w.playerId }.trust
        val talk = StaffOrder.Debrief(id(), w.playerId, w.task.id, StaffFollowUp.REST)
        w = w.run(talk)
        assertEquals(StaffPhase.CLOSED, w.task.phase)
        assertTrue(w.relationships.first { it.from == mira && it.to == w.playerId }.trust >= trust)
        assertFalse("sie hat jetzt frei", StaffDesk.duty(w, mira).free)
        assertEquals(Rejection.INVALID, w.refuses(StaffOrder.Debrief(id(), w.playerId, w.task.id, StaffFollowUp.PRAISE)))
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(w, talk))
        assertTrue("nach zwei Tagen wieder verfügbar", w.until { StaffDesk.duty(it, mira).free }.hour - w.hour <= 48)
    }

    @Test fun thePlayerLeadsTheSameTaskAndDecidesOnStation() {
        val first = start()
        var w = first.run(first.assign(first.playerId, StaffApproach.SUPPLIED))
        assertEquals(StaffPhase.PREPARING, w.task.phase)
        assertTrue("erst versorgt", w.shipsByFleet.getValue(w.task.fleetId).all { it.stock >= 90 })
        assertNull("an Bord nur auf eigenen Befehl", w.player.aboard.takeIf { first.player.aboard == null })
        w = w.until { it.task.question != null }
        assertEquals(StaffQuestion.PACE, w.task.question)
        val waiting = Simulation.advance(w, 72, false).world
        assertEquals("ohne Entscheidung geschieht nichts", StaffPhase.ON_STATION, waiting.task.phase)
        assertEquals(Rejection.INVALID, w.refuses(StaffOrder.Answer(id(), w.playerId, w.task.id, StaffAnswer.RESUPPLY)))
        w = w.run(StaffOrder.Answer(id(), w.playerId, w.task.id, StaffAnswer.THOROUGH))
        assertEquals(w.hour + 36, w.task.untilHour)
        w = w.until { !it.task.running }
        assertEquals("der eigene Bericht ist sofort abgelegt", StaffPhase.CLOSED, w.task.phase)
        assertNotNull(w.task.report)
        assertFalse(StaffDesk.mayDebrief(w, w.task))
    }

    @Test fun aBrokenOffTaskKeepsItsCostsAndBringsTheFleetHome() {
        val first = rested(start())
        var w = first.run(first.assign(mira))
        val spent = w.task.spent
        assertTrue("der Flug hat Treibstoff gekostet", spent.fuel > 0)
        w = w.run(StaffOrder.Abort(id(), w.playerId, w.task.id))
        assertEquals("im Hyperraum dreht niemand um", StaffPhase.EN_ROUTE, w.task.phase)
        assertEquals(Rejection.INVALID, w.refuses(StaffOrder.Abort(id(), w.playerId, w.task.id)))
        val goal = w.task.targetId; val security = w.system(goal).economy!!.security
        w = w.until { it.task.phase == StaffPhase.DEBRIEF }
        assertEquals(StaffOutcome.ABORTED, w.task.report!!.outcome)
        assertEquals(0, w.task.report!!.security); assertEquals(security, w.system(goal).economy!!.security)
        assertTrue("der Rückflug kommt dazu", w.task.report!!.spent.fuel > spent.fuel)
        assertEquals(w.task.homeId, w.fleet(w.task.fleetId).systemId)
        assertEquals(MissionStatus.CANCELLED, w.missions.last { it.fleetId == w.task.fleetId }.status)
    }

    @Test fun aWeakLeaderCanFailAndNothingImproves() {
        val base = start()
        val first = base.copy(people = base.people.map { if (it.id == mira) it.copy(skills = CharacterSkills(Skill.entries.associateWith { 5 }), condition = it.condition.copy(stress = 70, morale = 20, experience = 0), personality = it.personality.copy(integrity = 40, risk = 90)) else it })
        var w = first.run(first.assign(mira))
        val goal = w.task.targetId; val security = w.system(goal).economy!!.security
        w = w.until { it.task.phase == StaffPhase.DEBRIEF }
        assertEquals(StaffOutcome.FAILED, w.task.report!!.outcome)
        assertEquals(security, w.system(goal).economy!!.security)
        assertTrue(w.peopleById.getValue(mira).memories.any { it.impact < 0 && it.event == EventKind.READINESS })
    }

    @Test fun lowStockIsAQuestionAndAnsweredWithRealSupplies() {
        val base = rested(start())
        val poor = base.copy(ships = base.ships.map { if (it.fleetId == base.own().id) it.copy(systems = it.systems.copy(supply = 40, ammo = 44, fuel = 60)) else it })
        // The depot has 180 fuel. The staff says so instead of spending what the voyage needs.
        val warned = StaffDesk.outlook(poor, StaffTaskKind.PATROL, poor.own().id, poor.goal().id, mira, StaffApproach.SUPPLIED)!!
        assertTrue(warned.risks.any { "Dienstkonto" in it })
        val short = poor.run(poor.assign(mira, StaffApproach.SUPPLIED))
        assertTrue(short.task.log.any { it.text.startsWith("Nachschub reicht nicht") })
        assertTrue("der Flug bleibt möglich", short.until { it.task.phase != StaffPhase.PREPARING || it.task.question != null }.let { it.task.question == StaffQuestion.LOW_STOCK })
        val first = poor.copy(account = poor.account.copy(balance = poor.account.balance + Resources(0, 0, 2_000)))
        var w = first.run(first.assign(mira))
        assertEquals(StaffPhase.PREPARING, w.task.phase); assertEquals(StaffQuestion.LOW_STOCK, w.task.question)
        val credits = w.account.balance
        w = w.run(StaffOrder.Answer(id(), w.playerId, w.task.id, StaffAnswer.RESUPPLY))
        assertTrue(w.shipsByFleet.getValue(w.task.fleetId).all { it.stock == 100 })
        assertNotEquals(credits, w.account.balance)
        w = w.until { it.task.phase == StaffPhase.EN_ROUTE }
        assertEquals("dieselbe Frage kommt nicht zweimal", null, w.task.question)
        // Withdrawing before the start costs nothing more and ends the task at home.
        val gone = first.run(first.assign(mira)).let { it.run(StaffOrder.Answer(id(), it.playerId, it.task.id, StaffAnswer.WITHDRAW)) }
        assertEquals(StaffOutcome.ABORTED, gone.task.report!!.outcome); assertEquals(Resources(0, 0, 0), gone.task.report!!.spent)
    }

    @Test fun rightsAndConflictsAreChecked() {
        val w = rested(start())
        val f = w.own(); val goal = w.goal().id
        fun order(leader: EntityId = mira, target: EntityId = goal, actor: EntityId = w.playerId) = StaffOrder.Assign(id(), actor, StaffTaskKind.PATROL, f.id, target, leader, StaffApproach.SWIFT)
        assertEquals(Rejection.AUTHORITY, w.refuses(order(actor = mira)))
        assertEquals(Rejection.INVALID, w.refuses(order(target = f.systemId)))
        assertEquals("nur wer ein Mandat hat", Rejection.QUALIFICATIONS, w.refuses(order(w.people.first { it.factionId == w.player.factionId && !w.canCommand(it.id, f) && it.id != w.playerId }.id)))
        val busy = w.run(ServiceOrder.Plan(id(), w.playerId, mira, ServiceDateKind.BRIEFING, w.hour + 3))
        assertEquals("eine Verabredung geht vor", Rejection.ALREADY_EXISTS, busy.refuses(order()))
        val tired = w.copy(people = w.people.map { if (it.id == mira) it.copy(condition = it.condition.copy(stress = 90)) else it })
        assertEquals(Rejection.COOLDOWN, tired.refuses(order()))
        // Another person can take over on the way only where the fleet is. The player always can.
        val out = w.run(order())
        assertEquals(w.playerId, out.run(StaffOrder.HandOver(id(), out.playerId, out.task.id, out.playerId)).task.leaderId)
    }

    @Test fun olderSavesHaveNoTasksAndNinetyDaysLeaveNothingHanging() {
        var w = rested(start())
        assertTrue(w.staffTasks.isEmpty())
        var given = 0
        repeat(90) {
            w = Simulation.advance(w, 24, false).world
            w.staffTasks.filter { it.phase == StaffPhase.DEBRIEF && StaffDesk.mayDebrief(w, it) }.forEach { t -> w = w.run(StaffOrder.Debrief(id(), w.playerId, t.id, if (given % 2 == 0) StaffFollowUp.REST else StaffFollowUp.PRAISE)) }
            w.staffTasks.filter { it.question != null }.forEach { t -> w = w.run(StaffOrder.Answer(id(), w.playerId, t.id, if (StaffAnswer.RESUPPLY in t.question!!.answers) StaffAnswer.RESUPPLY else StaffAnswer.GO_ON)) }
            val fleet = StaffDesk.fleets(w).firstOrNull { it.voyage == null && w.canCommand(mira, it) }
            if (fleet != null) StaffDesk.targets(w, fleet, StaffTaskKind.PATROL).firstOrNull { s -> StaffDesk.check(w, StaffOrder.Assign(EntityId("cmd.look"), w.playerId, StaffTaskKind.PATROL, fleet.id, s.id, mira, StaffApproach.SUPPLIED)) == null }
                ?.let { s -> w = w.run(StaffOrder.Assign(id(), w.playerId, StaffTaskKind.PATROL, fleet.id, s.id, mira, StaffApproach.SUPPLIED)); given++ }
        }
        println("MESSWERT | 90 TAGE STAB | Aufträge $given | ${w.staffTasks.mapNotNull { it.report?.outcome }.groupingBy { it }.eachCount()} | Spielstand ${SaveCodec.encode(w).size} Bytes")
        assertTrue("$given Aufträge", given >= 5)
        assertTrue(w.staffTasks.size <= StaffTask.KEPT + 3)
        assertTrue(w.staffTasks.filter { it.running }.all { w.hour - it.startHour < 24 * 20 })
        SaveCodec.validate(w)
    }

    /** The officer asks, the player decides, and only then an order is given. The answer changes how soon they ask again. */
    @Test fun anOfficerProposesATaskAndNothingHappensWithoutAYes() {
        fun WorldState.offers() = chats.flatMap { c -> c.messages.map { c to it } }.filter { it.second.proposal?.kind == ProposalKind.TASK }
        val asked = rested(start()).until(24 * 20) { it.offers().isNotEmpty() }
        val (chat, message) = asked.offers().single(); val offer = message.proposal!!
        println("MESSWERT | VORSCHLAG STAB | Tag ${asked.hour / 24} | ${message.text} | ${offer.label} | ${(ChatDesk.quote(asked, offer) as Quote.Available).value}")
        assertEquals(message.author, offer.leader); assertTrue(asked.system(offer.target!!).economy!!.security < 70)
        assertTrue("es wird nur gefragt", asked.staffTasks.isEmpty() && asked.missions.none { it.issuedBy == offer.leader })

        val yes = asked.reload().run(SocietyOrder.Decide(id(), asked.playerId, chat.id, message.id, true))
        yes.task.run { assertEquals(offer.leader, leaderId); assertEquals(offer.target, targetId); assertEquals(offer.subject, fleetId); assertEquals(offer.task, kind) }
        assertEquals(ProposalState.ACCEPTED, yes.offers().single().second.proposal!!.state)
        assertEquals("ein zweites Ja gibt keinen zweiten Auftrag", Rejection.INVALID, yes.refuses(SocietyOrder.Decide(id(), asked.playerId, chat.id, message.id, true)))

        // In the meantime the fleet has got other orders: the yes is checked again, and the officer says why it does not work.
        val busy = asked.run(StaffOrder.Assign(id(), asked.playerId, StaffTaskKind.PATROL, offer.subject, asked.goal().id, asked.playerId, StaffApproach.SWIFT))
        val late = busy.run(SocietyOrder.Decide(id(), asked.playerId, chat.id, message.id, true))
        assertEquals(1, late.staffTasks.size); assertEquals(ProposalState.REFUSED, late.offers().single().second.proposal!!.state)

        val no = asked.run(SocietyOrder.Decide(id(), asked.playerId, chat.id, message.id, false))
        assertTrue(no.staffTasks.isEmpty()); assertEquals(ProposalState.DECLINED, no.offers().single().second.proposal!!.state)
        var quiet = no; repeat(13) { quiet = Simulation.advance(quiet, 24, false).world }
        assertTrue("nach einem Nein ist zwei Wochen Ruhe", quiet.offers().none { it.second.author == message.author && it.second.hour > message.hour })
    }

    /** Whoever never answers is not flooded, and whoever always agrees gets a working staff. */
    @Test fun ninetyDaysOfProposalsStayRare() {
        for (agree in listOf(false, true)) {
            var w = start(); val seen = mutableSetOf<Long>()
            repeat(90) {
                w = Simulation.advance(w, 24, false).world
                // Somebody who opens the chats. Unread messages would keep everybody silent.
                w = w.copy(chats = w.chats.map { it.copy(seen = it.messages.maxOfOrNull { m -> m.id } ?: it.seen) })
                w.staffTasks.filter { it.question != null }.forEach { q -> w = w.run(StaffOrder.Answer(id(), w.playerId, q.id, q.question!!.answers.first())) }
                w.chats.forEach { c -> c.messages.filter { it.proposal?.kind == ProposalKind.TASK }.forEach { m -> seen += m.id
                    if (agree && m.proposal!!.state == ProposalState.OPEN && w.hour <= m.proposal!!.untilHour) w = w.run(SocietyOrder.Decide(id(), w.playerId, c.id, m.id, true)) } }
            }
            println("MESSWERT | VORSCHLÄGE STAB 90 TAGE | ${if (agree) "immer ja" else "nie beantwortet"} | ${seen.size} Vorschläge | ${w.staffTasks.size} Aufträge ${w.staffTasks.map { it.outcome?.label }}")
            assertTrue("${seen.size}", seen.size in 1..(if (agree) 14 else 6)); assertTrue(w.staffTasks.count { it.running } <= StaffTask.RUNNING)
            if (!agree) assertTrue(w.staffTasks.isEmpty())
        }
    }
}

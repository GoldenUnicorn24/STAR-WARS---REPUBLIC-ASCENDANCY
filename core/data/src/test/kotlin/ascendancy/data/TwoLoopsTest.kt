package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/**
 * The whole game twice in a row from the ordinary build-up start, through orders alone: build and train, plan an operation, fly, decide
 * the fight in orbit, land, lead the fight on the ground, garrison, report, repair and go again. Meanwhile the galaxy lives on.
 */
class TwoLoopsTest {
    private val kuat = EntityId("facility.kuat")
    private val tipoca = EntityId("facility.tipoca")
    private val none = Resources(0, 0, 0)
    private var led = 0

    /** Leads a landing like a player: forward to the nearest open goal, cover on contact, the second wave as soon as it can land. */
    private fun ground(p: CampaignPilot) {
        val op = p.w.groundOperations.firstOrNull { GroundBattle.obstacle(p.w, p.w.playerId, it) == null } ?: return
        if (!p.order(GroundOrder.Begin(p.id(), p.w.playerId, op.id))) return
        var s = p.w.ground!!
        var turns = 0
        while (!s.finished) {
            val own = s.squads.filter { it.commanded && it.active }
            val goal = s.points.filter { it.kind != GroundPointKind.ZONE && it.attackers != s.playerAttacks }.minByOrNull { g -> own.minOfOrNull { (it.x - g.x) * (it.x - g.x) + (it.y - g.y) * (it.y - g.y) } ?: 0 }
            // On contact everybody fires at the same enemy, the one closest to breaking. Otherwise on to the next open goal.
            val enemy = s.squads.filter { it.active && it.attacker != s.playerAttacks && it.id in s.visible }.minWithOrNull(compareBy({ it.strength }, { it.id }))
            if (own.isNotEmpty() && turns++ % 4 == 0) {
                val command = if (enemy != null) GroundCommand(p.w.playerId, own.map { it.id }.toSet(), SquadOrder.ATTACK, target = enemy.id)
                    else goal?.let { GroundCommand(p.w.playerId, own.map { o -> o.id }.toSet(), SquadOrder.MOVE, it.x, it.y) }
                (command?.let { GroundBattle.command(p.w, s, it) } as? Quote.Available)?.let { s = it.value }
            }
            s = GroundBattle.land(GroundBattle.advance(s, 50))
            // Saved and read in the middle of the fight.
            if (turns % 8 == 0) s = SaveCodec.decode(SaveCodec.encode(p.w.copy(ground = s))).world.ground!!
        }
        p.w = p.w.copy(ground = s)
        assertTrue(p.last, p.order(GroundOrder.Conclude(p.id(), p.w.playerId, op.id)))
        led++
        p.log += "Boden ${p.w.groundReports.last().grade}"
    }

    private fun day(p: CampaignPilot, start: WorldState) {
        repeat(2) { p.advance(12); ground(p) }
        val w = p.w
        assertEquals("every credit is accounted for", start.account.balance + w.ledger.fold(w.archivedLedger) { sum, it -> sum + it.change }, w.account.balance)
        assertTrue(w.account.balance.covers(none))
        if (w.hour % 120 < 12) p.check()
        // Private life goes on beside the service.
        val mira = Encounters.companion
        if (mira !in w.unmet && mira !in w.captivity && w.playerId !in w.captivity && w.hour % (4 * 24) < 24) p.order(SocietyOrder.Say(p.id(), w.playerId, Chats.direct(mira), listOf("Wie war dein Tag?", "Hast du morgen Zeit für mich?", "Was hast du heute noch vor?")[(w.hour / 96 % 3).toInt()]))
        p.w.chats.find { it.id == Chats.direct(mira) }?.messages?.lastOrNull { it.proposal?.state == ProposalState.OPEN && it.proposal?.kind == ProposalKind.MEETING }?.let { p.order(SocietyOrder.Decide(p.id(), p.w.playerId, Chats.direct(mira), it.id, true)) }
    }

    @Test fun buildFightRepairAndGoAgain() {
        val companion = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        val start = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = companion, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        val p = CampaignPilot(start, lead = true) { _, _ -> DutyAction.CAREFUL }
        val exp = GroundWorlds.exp
        val results = mutableListOf<OperationReport>()
        val taken = mutableSetOf<EntityId>()
        repeat(2) { round ->
            // Production in an own yard and an own academy, paid from the service account.
            val ships = p.w.ships.size
            for (hull in listOf("hull.arquitens", "hull.pelta")) p.order(Order.Commission(p.id(), p.w.playerId, kuat, EntityId(hull)))
            repeat(4) { p.order(MilitaryOrder.TrainGroundUnit(p.id(), p.w.playerId, tipoca, EntityId("unit.clone-p1"), exp)) }
            val paid = p.w.orders.filter { it.accountId == p.w.account.id }.size
            var days = 0
            while ((p.w.orders.any { it.accountId == p.w.account.id } || p.w.trainingOrders.any { it.accountId == p.w.account.id }) && days++ < 60) day(p, start)
            assertTrue("$round: built $paid", paid == 0 || p.w.ships.size > ships - 3)
            // The target with the best outlook for the force that is there.
            val fleet = p.w.fleets.first { p.w.canCommand(p.w.playerId, it) && p.w.shipsByFleet[it.id].orEmpty().size > 1 && it.voyage == null }.id
            val options = OperationDesk.targets(p.w, OperationKind.CONQUEST, p.w.player.factionId).filter { it.id !in taken }
                .map { it.id to OperationDesk.outlook(p.w, p.w.playerId, OperationKind.CONQUEST, it.id, setOf(fleet), setOf(exp)) }
                // No walk-over: somebody has to be there to fight, if the map has such a place within reach.
                .filter { (_, o) -> (o.ground == null || o.ground!! >= 110) && o.hours in 1..400 && o.weight <= o.room }
            if (round == 0) println("MESSWERT | ZIELE | ${options.map { (id, o) -> "${id.value.substringAfter('.')} Boden ${o.ground} Raum ${o.space?.attackerPower}/${o.space?.defenderPower} ${o.hours} h" }}")
            val planned = options.sortedWith(compareBy({ it.second.ground == null }, { it.second.risks.size }, { it.second.hours })).firstOrNull { (target, _) -> p.order(OperationOrder.Plan(p.id(), p.w.playerId, OperationKind.CONQUEST, target, setOf(fleet), setOf(exp), false)) }
            assertNotNull("${options.size} Ziele, ${p.last}", planned)
            taken += planned!!.first
            val id = p.w.jointOperations.last { it.commanderId == p.w.playerId }.id
            fun op() = p.w.jointOperations.single { it.id == id }
            val waves = mutableListOf<String>()
            var guard = 0
            while (op().open && guard++ < 160) {
                if (p.w.player.aboard != fleet && p.w.fleetsById[fleet] != null) p.order(SocietyOrder.Board(p.id(), p.w.playerId, fleet))
                val step = OperationDesk.next(p.w, op())
                if (waves.lastOrNull() != step.kind.name) waves += step.kind.name
                if (step.orders.isNotEmpty() || op().question != null) p.order(OperationOrder.Proceed(p.id(), p.w.playerId, id))
                day(p, start)
            }
            val report = checkNotNull(op().report) { "$waves ${op().log} ${p.last}" }
            results += report
            println("MESSWERT | KREISLAUF ${round + 1} | Tag ${p.w.hour / 24} | ${op().name}: ${report.outcome}, ${report.cause} | $waves | Schiffe verloren ${report.shipsLost}, Trupps ${report.elementsLost} | Kosten ${report.spent.credits} Cr, Zuweisung ${report.reward.credits} Cr | Konto ${p.w.account.balance.credits}")
            // Back home: repair, crews and fresh troops, all of it for money and time. After a lost landing the ships really have to fly there first, and the regiment rests.
            if (report.outcome != OperationOutcome.SUCCESS) {
                p.order(Order.Move(p.id(), p.w.playerId, fleet, p.w.facilitiesById.getValue(tipoca).systemId))
                var way = 0
                while (p.w.fleetsById[fleet]?.voyage != null && way++ < 40) day(p, start)
                p.order(MilitaryOrder.DisembarkFormation(p.id(), p.w.playerId, exp))
                repeat(4) { p.order(MilitaryOrder.TrainGroundUnit(p.id(), p.w.playerId, tipoca, EntityId("unit.clone-p1"), exp)) }
                while (p.w.formationsById.getValue(exp).morale < 60 && way++ < 80) day(p, start)
            }
            for (ship in p.w.fleets.filter { p.w.canCommand(p.w.playerId, it) }.flatMap { p.w.shipsByFleet[it.id].orEmpty() }) {
                val place = p.w.fleet(ship.fleetId)
                val yard = p.w.shipyards.firstOrNull { it.systemId == place.systemId && it.factionId == place.factionId }?.id
                if (ship.condition < 100) p.order(Maintain(p.id(), p.w.playerId, ship.id, yard))
                if (ship.missingCrew > 0) p.order(Order.ReplenishCrew(p.id(), p.w.playerId, ship.id))
            }
            p.order(MilitaryOrder.RefitFormation(p.id(), p.w.playerId, exp))
            repeat(6) { day(p, start) }
        }
        p.check()
        val w = p.w
        assertEquals(2, results.size)
        assertTrue("$results", results.any { it.outcome == OperationOutcome.SUCCESS })
        assertTrue("${p.log}", led >= 1 && p.log.any { it.startsWith("led:") })
        // Each result was paid once.
        for (op in w.jointOperations.filter { it.commanderId == w.playerId && it.campaignId == null }) assertTrue(w.ledger.count { it.sourceId == op.id && it.reason == LedgerReason.MISSION_GRANT } <= 1)
        // The others had their own lives.
        assertTrue(w.chronicle.recent.any { it.kind == EventKind.PROMOTION && w.playerId !in it.people })
        assertTrue(w.operations.any { it.commandId !in w.commands.filter { c -> !w.independent(c) }.map { c -> c.id } })
        val chat = w.chats.single { it.id == Chats.direct(Encounters.companion) }
        assertTrue("${chat.messages.size}", chat.messages.count { it.author == Encounters.companion } >= 3)
        println("MESSWERT | KREISLAUF | geführte Bodengefechte $led | ${p.log.filter { it.startsWith("led") || it.startsWith("Boden") }} | Nachrichten ${chat.messages.size} | Treffen ${ChatDesk.shared(w, Encounters.companion).size} Erinnerungen")
    }

    /** Somebody without any rank: work, wages, people, an application if wanted. No fleet, no troops, no money of others. */
    @Test fun aCivilLifeIsALifeToo() {
        val start = OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol").commander())
        val p = CampaignPilot(start) { _, _ -> DutyAction.CAREFUL }
        val done = mutableListOf<DutyPhase>()
        val people = p.w.people.filter { it.id != p.w.playerId && it.id !in p.w.hidden && p.w.together(p.w.playerId, it.id) }.map { it.id }
        var talks = 0
        while (p.w.hour < 120 * 24 && done.size < 12) {
            done += p.play()
            people.firstOrNull { other -> p.order(SocietyOrder.Interact(p.id(), p.w.playerId, other, if (p.w.relationshipsByPerson[p.w.playerId].orEmpty().any { it.to == other }) Interaction.TALK else Interaction.CONTACT)) }?.let { talks++ }
            p.check()
        }
        val w = p.w
        assertTrue("$done", done.count { it == DutyPhase.SUCCESS } >= 4)
        assertTrue(talks >= 3); assertTrue(w.relationshipsByPerson[w.playerId].orEmpty().isNotEmpty())
        assertTrue(w.responsibilities(w.playerId).none { it.military })
        // The same orders as a general gives are refused here, by the rules and not by the screen.
        val fleet = w.fleets.first().id
        for (order in listOf(Order.Commission(p.id(), w.playerId, kuat, EntityId("hull.venator")), MilitaryOrder.IssueMission(p.id(), w.playerId, fleet, MissionKind.PATROL, EntityId("system.kuat")),
            OperationOrder.Plan(p.id(), w.playerId, OperationKind.CONQUEST, GroundWorlds.umbara, setOf(fleet), setOf(GroundWorlds.exp), true))) assertTrue("$order", Simulation.dispatch(w, order) is OrderResult.Refused)
        println("MESSWERT | ZIVILES LEBEN | ${w.hour / 24} Tage | ${done.size} Aufgaben, ${done.count { it == DutyPhase.SUCCESS }} gelungen | $talks Gespräche | Konto ${start.account.balance.credits} → ${w.account.balance.credits}")
    }
}

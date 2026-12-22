package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Chains that run through several parts of the game, each with two endings that leave different worlds behind. Orders and clock only. */
class ChainsV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.chain-${serial++}")
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { assertEquals(this, it) }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.on(hours: Int): WorldState { var w = this; val end = hour + hours; while (w.hour < end) w = Simulation.advance(w, (end - w.hour).coerceAtMost(96).toInt(), false).world; return w.also(SaveCodec::validate) }
    private fun WorldState.reads(kind: EventKind) = chronicle.searchable().count { it.kind == kind && playerId in it.people }

    /** (a) A colleague is assigned on the first day, both serve, the service is judged, and the judgement decides which post comes next. */
    @Test fun careerFromAssignmentToTheNextPost() {
        val draft = CompanionRoles.choose(LifePath.WATCH.draft().copy(name = "Ari Sol"), CompanionRole.COLLEAGUE).let { it.copy(companion = it.companion.copy(name = "Lina Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }
        val lina = Encounters.companion; val start = OpeningScenario.create(draft.commander())
        assertTrue("Zuteilung vom ersten Tag an", start.officialAssignments.isNotEmpty()); assertNotNull(ServicePosts.current(start, lina)); assertTrue(start.together(start.playerId, lina))
        fun top(w: WorldState) = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { w.ranksById[it.rankId] }.maxBy { it.level }
        fun grade(w: WorldState) = w.membershipsByPerson[w.playerId].orEmpty().first().assessment
        // Diligent: every assignment accepted, carried out with care and filed.
        val good = CampaignPilot(start) { _, _ -> DutyAction.CAREFUL }; val posts = start.appointmentsByPerson[start.playerId].orEmpty().map { it.positionId }
        val met = start.relationshipsByPerson[start.playerId].orEmpty().first { it.to == lina }.trust; var done = 0
        while (ServiceReview.next(good.w)?.reason.let { it != null } && good.w.hour < 400 * 24) { if (good.play() == DutyPhase.SUCCESS) done++; good.order(SocietyOrder.Interact(good.id(), good.w.playerId, lina, Interaction.TALK)); good.w = good.w.reload() }
        val review = ServiceReview.next(good.w)!!; assertNull("${review.reason}", review.reason)
        val risen = good.w.run(SocietyOrder.Review(id(), good.w.playerId, review.position.id)).reload(); val now = risen.appointmentsByPerson[risen.playerId].orEmpty().filter { it.active(risen.hour) }.map { it.positionId }
        assertTrue("neuer Posten: $now", now.any { it !in posts }); assertTrue("Rang steigt", top(risen).level > top(start).level)
        val follow = CampaignPilot(risen) { _, _ -> DutyAction.CAREFUL }; follow.sequence = 100_000; follow.play(); assertTrue("Folgedienst wird abgerechnet", follow.w.service.serial > good.w.service.serial)
        assertTrue("die gemeinsame Zeit bleibt", risen.relationshipsByPerson[risen.playerId].orEmpty().first { it.to == lina }.trust > met)
        // Careless: accepted and dropped again. Same person, same start, same number of days.
        val bad = CampaignPilot(start) { _, _ -> DutyAction.CAREFUL }; var dropped = 0
        while (bad.w.hour < good.w.hour && dropped < 12) { while (DutyDesk.current(bad.w) == null) bad.advance(24); if (bad.duty(DutyAction.ACCEPT) && bad.duty(DutyAction.ABORT)) dropped++; if (bad.w.service.active?.phase?.terminal == true) bad.duty(DutyAction.FILE); bad.advance(24) }
        while (bad.w.hour < good.w.hour) bad.advance(24)
        println("KETTE | Laufbahn | $done erfüllt, Beurteilung ${grade(start)} → ${grade(good.w)}, ${top(start).name} → ${top(risen).name} (${review.position.name}) nach ${good.w.hour / 24} Tagen | $dropped abgebrochen: Beurteilung ${grade(bad.w)}, nächster Schritt: ${ServiceReview.next(bad.w)?.reason}")
        assertTrue("$dropped", dropped >= 3); assertTrue("${grade(bad.w)} < ${grade(good.w)}", grade(bad.w) < grade(good.w)); assertNotNull("kein Aufstieg", ServiceReview.next(bad.w)?.reason)
        assertTrue(Simulation.dispatch(bad.w, SocietyOrder.Review(id(), bad.w.playerId, review.position.id)) is OrderResult.Refused)
    }

    /** (b) Need, yard, delivery, fleet, battle, damage, repair. Won or withdrawn, the money and the ships add up. */
    @Test fun logisticsFromTheYardIntoBattleAndBack() {
        val hull = EntityId("hull.arquitens"); val yard = EntityId("facility.kuat"); val fleet = EntityId("fleet.first")
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()); val opening = w.account.balance; val before = w.shipsByFleet.getValue(fleet).map { it.id }.toSet()
        w = w.run(BulkOrder.Ships(id(), w.playerId, yard, hull, 1)).reload(); assertTrue("bezahlt bei der Bestellung", w.account.balance.credits < opening.credits); val job = w.orders.last { it.hullId == hull }
        assertTrue("vor der Zeit kommt nichts", w.on(24).shipsByFleet.getValue(fleet).size == before.size); w = w.on((job.readyHour - w.hour).toInt() + 1).reload()
        val fresh = w.shipsByFleet.getValue(fleet).single { it.id !in before }; assertEquals(hull, fresh.hullId); w = w.run(SocietyOrder.Board(id(), w.playerId, fleet))
        // A place where somebody stands who does not run at once.
        val foes = w.fleets.filter { it.factionId.value == "faction.cis" && it.voyage == null && w.system(it.systemId).controllerId == it.factionId }.groupBy { it.systemId }.mapValues { (_, f) -> f.sumOf { w.shipsByFleet[it.id].orEmpty().size } }.entries.sortedBy { kotlin.math.abs(it.value - 3) }
        val umbara = foes.first { Simulation.dispatch(w, MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, it.key)) is OrderResult.Applied }.key
        w = w.run(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, umbara)); while (w.battles.none { fleet in it.attackerFleetIds }) w = Simulation.advance(w, 24).world
        w = w.reload(); assertTrue("der Neubau fliegt mit", w.battles.any { b -> fleet in b.attackerFleetIds } && w.ships.first { it.id == fresh.id }.fleetId == fleet)
        assertTrue("der Flug hat Treibstoff gekostet", w.account.balance.fuel < opening.fuel || w.ledger.any { it.change.fuel < 0 }); val battle = w.run(TacticalOrder.Begin(id(), w.playerId, w.battles.single { fleet in it.attackerFleetIds }.id))
        fun fight(retreat: Boolean): WorldState { var s = battle.tactical!!; var turn = 0
            while (!s.finished) { val own = s.units.filter { it.commanded && it.active && !it.squadron }.map { it.id }.toSet(); val foe = s.units.filter { it.attacker != s.playerAttacks && it.active && !it.squadron }.minByOrNull { it.hull }
                if (own.isNotEmpty() && (turn == 0 || !retreat)) (TacticalEngine.command(battle, s, if (retreat) TacticalCommand(battle.playerId, own, TacticalOrderKind.RETREAT) else TacticalCommand(battle.playerId, own, TacticalOrderKind.ATTACK, target = foe?.id)) as? Quote.Available)?.let { s = it.value }
                s = TacticalEngine.advance(s, 40); if (turn++ == 3) s = battle.copy(tactical = s).reload().tactical!! }
            return battle.copy(tactical = s).run(TacticalOrder.Conclude(id(), battle.playerId, s.battleId)).reload() }
        val won = fight(false); val left = fight(true)
        for ((name, after) in listOf("gewonnen" to won, "zurückgezogen" to left)) { val r = after.battleReports.last { fleet in it.attackerFleetIds }; val own = w.shipsByFleet.getValue(fleet).size; val kept = after.shipsByFleet[fleet].orEmpty().size
            val (told, said) = if (r.attackerFactionId == w.player.factionId) r.attackerShipsBefore to r.attackerShipsAfter else r.defenderShipsBefore to r.defenderShipsAfter
            assertEquals("$name: der Bericht sagt, was im Inventar steht", own - kept, told - said); assertTrue("eine Meldung an den Spieler", after.dispatches.any { it.causeId == r.battleId && it.kind == DispatchKind.BATTLE }) }
        println("KETTE | Berichte | ${foes.map { it.key.value + " " + it.value }}")
        assertEquals("der Orbit gehört uns", w.player.factionId, won.system(umbara).orbitalControllerId); assertEquals(EntityId("faction.cis"), left.battleReports.last().victorFactionId); assertNotEquals(umbara, left.fleet(fleet).systemId)
        // Home again: damage costs money and time, and afterwards it is gone.
        var home = won; if (home.fleet(fleet).systemId != EntityId("system.kuat")) { home = home.run(Order.Move(id(), home.playerId, fleet, EntityId("system.kuat"))); var guard = 0; while ((home.fleet(fleet).voyage != null || home.fleet(fleet).systemId != EntityId("system.kuat")) && guard++ < 60) home = home.on(24) }
        val hurt = home.shipsByFleet.getValue(fleet).filter { it.condition < 100 }; assertTrue("${home.shipsByFleet.getValue(fleet).map { it.condition }}", hurt.isNotEmpty()); val purse = home.account.balance.credits
        for (s in hurt) home = (Simulation.dispatch(home, Maintain(id(), home.playerId, s.id, yard)) as? OrderResult.Applied)?.world ?: home
        val jobs = home.orders.filter { it.repairOf in hurt.map { s -> s.id } }; assertTrue("Reparatur läuft", jobs.isNotEmpty()); assertTrue("und kostet", home.account.balance.credits < purse || home.ledger.last().change != Resources(0, 0, 0))
        home = home.on((jobs.maxOf { it.readyHour } - home.hour).toInt() + 1).reload(); for (j in jobs) assertEquals(100, home.ships.first { it.id == j.repairOf }.condition)
        assertEquals("jede Buchung ist belegt", opening + home.ledger.fold(home.archivedLedger) { a, b -> a + b.change }, home.account.balance)
        println("KETTE | Logistik | Neubau für ${job.totalHours} h, Angriff: ${won.battleReports.last().summary} | Rückzug: ${left.battleReports.last().summary} | ${jobs.size} Reparaturen")
    }

    /** (c) A petition that finds a majority and one that does not: the money of the committee, the works, and the world afterwards. */
    @Test fun politicsFromThePetitionToThePort() {
        val place = EntityId("system.naboo"); fun poor(w: WorldState, infrastructure: Int) = w.copy(systems = w.systems.map { if (it.id == place) it.copy(economy = it.economy!!.copy(infrastructure = infrastructure, security = 60)) else it })
        val base = CouncilDesk.convene(OpeningScenario.create(LifePath.DELEGATE.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
        fun attempt(start: WorldState, scale: MotionScale, talk: Boolean): Pair<WorldState, Motion> { var w = start.run(CouncilOrder.Propose(id(), start.playerId, MotionKind.INFRASTRUCTURE, place, scale)).reload(); val m = w.council.motions.last()
            if (talk) w.council.members.filter { it.personId != m.sponsorId }.sortedByDescending { CouncilDesk.effect(w, m, it.personId, Appeal.FACTS) }.take(2).forEach { a -> w = w.run(CouncilOrder.Persuade(id(), w.playerId, m.id, a.personId, Appeal.FACTS)) }
            while (w.council.motions.first { it.id == m.id }.step in setOf(MotionStep.PREPARING, MotionStep.RUNNING)) w = w.on(24); return w.reload().let { it to it.council.motions.first { x -> x.id == m.id } } }
        val needy = poor(base, 53); val (won, adopted) = attempt(needy, MotionScale.FULL, true); val idle = needy.on((won.hour - needy.hour).toInt())
        val wide = (74 downTo 40).map { v -> poor(base, v).let { it.copy(council = it.council.copy(fund = 8_000, influence = 0)) } }.first { Simulation.dispatch(it, CouncilOrder.Propose(id(), it.playerId, MotionKind.INFRASTRUCTURE, place, MotionScale.FULL)) is OrderResult.Applied }; val (lost, refused) = attempt(wide, MotionScale.FULL, false); val still = wide.on((lost.hour - wide.hour).toInt())
        fun port(w: WorldState) = w.system(place).economy!!.infrastructure
        println("KETTE | Politik | bewilligt: Infrastruktur ${port(needy)} → ${port(won)} (ohne Antrag ${port(idle)}), ${adopted.end} | abgelehnt: ${port(wide)} → ${port(lost)} (ohne Antrag ${port(still)}), ${refused.end}: ${refused.result}")
        assertTrue("${adopted}", adopted.end in setOf(MotionEnd.DONE, MotionEnd.PARTIAL)); assertTrue("der Hafen ist besser als ohne Antrag", port(won) > port(idle)); assertTrue(won.council.fund < idle.council.fund)
        assertEquals("abgelehnt", MotionEnd.REJECTED, refused.end); assertEquals("kein Geld, kein Bau", port(still), port(lost)); assertEquals(still.council.fund, lost.council.fund)
        assertTrue("nur der Erfolg spricht sich herum", won.council.influence > lost.council.influence); assertTrue(won.reads(EventKind.COUNCIL) > 0)
    }
}

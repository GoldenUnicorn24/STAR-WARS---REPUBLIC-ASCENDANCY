package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The complete circle of the playtest rules: money, yard, training, mission, battle, repair, next mission. Only public orders are used. */
class BuildupEconomyTest {
    private val kuat = EntityId("facility.kuat")
    private val tipoca = EntityId("facility.tipoca")
    private val regiment = EntityId("gar.expedition-1")
    private val venator = EntityId("hull.venator")
    private val none = Resources(0, 0, 0)

    private fun start(path: LifePath = LifePath.JEDI_GENERAL, funding: Funding = Funding.BUILDUP, seed: Long = OpeningScenario.SEED) =
        OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(funding)).commander(), seed).also(SaveCodec::validate)
    private fun pilot(w: WorldState, lead: Boolean = false) = CampaignPilot(w, lead) { _, _ -> DutyAction.CAREFUL }
    private fun CampaignPilot.must(order: Order) = assertTrue("$order -> $last", order(order))
    private fun CampaignPilot.accept(kind: DutyKind) = must(SocietyOrder.Service(id(), w.playerId, w.service.serial, DutyAction.ACCEPT, kind))

    /** Every credit can be traced: the start plus all bookings is what is there. */
    private fun audit(start: WorldState, now: WorldState) {
        val booked = now.ledger.fold(now.archivedLedger) { sum, it -> sum + it.change }
        assertEquals(start.account.balance + booked, now.account.balance)
        assertTrue(now.account.balance.covers(none))
        SaveCodec.validate(now)
    }

    @Test fun theStartPaysForAFleetAndStillFuelsTheFirstMission() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER, LifePath.SUPREME)) {
            val start = start(path)
            val p = pilot(start)
            p.must(Order.Commission(p.id(), p.w.playerId, kuat, venator))
            p.must(Order.Commission(p.id(), p.w.playerId, kuat, EntityId("hull.arquitens")))
            p.must(Order.Commission(p.id(), p.w.playerId, kuat, EntityId("hull.pelta")))
            p.must(BulkOrder.Squadrons(p.id(), p.w.playerId, kuat, EntityId("craft.v-19"), 2))
            val trains = p.w.canTrainAt(p.w.playerId, p.w.facilitiesById.getValue(tipoca))
            if (trains) p.must(BulkOrder.Troops(p.id(), p.w.playerId, tipoca, EntityId("unit.clone-p1"), regiment, 2))
            val rest = p.w.account.balance
            // There and back to the farthest front, one full supply of the fleet and the repair of three badly damaged ships.
            val flight = ((MilitaryRules.issueMission(p.w, p.w.playerId, EntityId("fleet.first"), MissionKind.ATTACK, EntityId("system.umbara")) as Quote.Available).value as FlightPlan).fuel
            val reserve = Resources(3 * 20L * 300, 3 * 75, flight * 3 + 300)
            assertTrue("$path $rest", rest.covers(reserve))
            println("MESSWERT | START | $path | nach allen Aufträgen $rest | nötig $reserve")
            // Building costs real time, and the new ships really belong to the command afterwards.
            val end = p.w.orders.maxOf { it.totalHours } * 3L
            // The independent commands build all the time. Only what the player has ordered counts here.
            fun open() = p.w.orders.any { it.accountId == p.w.account.id } || p.w.trainingOrders.any { it.accountId == p.w.account.id }
            while (open()) { p.advance(24); check(p.w.hour < end + 200) }
            assertTrue(p.w.hour >= 120)
            assertEquals(3, p.w.ships.count { ".run." in it.id.value && p.w.canCommand(p.w.playerId, p.w.fleet(it.fleetId)) && p.w.autonomous(p.w.fleet(it.fleetId).organizationId) == null })
            assertEquals(2, p.w.squadrons.count { g -> ".run." in g.id.value && g.factionId == p.w.player.factionId && p.w.ships.none { s -> s.id == g.carrierShipId && p.w.autonomous(p.w.fleet(s.fleetId).organizationId) != null } })
            if (trains) assertEquals(start.formationsById.getValue(regiment).totalElements + 2, p.w.formationsById.getValue(regiment).totalElements)
            audit(start, p.w)
        }
    }

    @Test fun oneOrderMayCoverSeveralShipsWithinTheMandate() {
        val w = start()
        fun ships(count: Int) = BulkOrder.Ships(EntityId("cmd.bulk-$count"), w.playerId, kuat, venator, count)
        assertTrue(BulkRules.preview(w, ships(3)) is Quote.Available)
        assertEquals(Rejection.MANDATE_LIMIT, (BulkRules.preview(w, ships(4)) as Quote.Blocked).reason)
        val old = start(funding = Funding.STANDARD)
        assertEquals(20_000L, old.orderLimit(old.playerId, Permission.COMMISSION_SHIP, old.yardsById.getValue(kuat).organizationId, kuat))
        assertEquals(Resources(14_000, 260, 180), old.account.balance)
        assertEquals(Resources(360, 12, 8), Finance.daily(old))
        // A citizen sees the account but can never spend from it.
        val citizen = start(LifePath.CITIZEN)
        assertEquals(Rejection.AUTHORITY, (Simulation.dispatch(citizen, ships(1).copy(actor = citizen.playerId)) as OrderResult.Refused).reason)
        assertEquals("no private fortune", start(LifePath.CITIZEN, Funding.STANDARD).accounts.find { it.id == citizen.player.accountId }, citizen.accounts.find { it.id == citizen.player.accountId })
    }

    /** A yard that never stops has to make choices within the first month, and it never spends what is not there. */
    @Test fun theMoneyIsGenerousButNotEndless() {
        for (seed in listOf(OpeningScenario.SEED, 7L)) {
            val start = start(seed = seed)
            val p = pilot(start)
            var short: Long? = null
            while (p.w.hour < 40 * 24) {
                while (p.w.ordersListByYard[kuat].orEmpty().size < 2) if (!p.order(Order.Commission(p.id(), p.w.playerId, kuat, venator))) {
                    if (short == null && Rejection.INSUFFICIENT_RESOURCES in p.refusals) short = p.w.hour / 24
                    break
                }
                p.advance(12)
            }
            println("MESSWERT | DAUERBAU | Startwert $seed | erste Absage Tag $short | Schiffe ${start.ships.size} auf ${p.w.ships.size} | Rest ${p.w.account.balance}")
            assertTrue("$short", short != null && short!! in 14..35)
            audit(start, p.w)
        }
    }

    @Test fun thirtyDaysOfBuildingFightingAndRepairing() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER)) {
            val start = start(path)
            val p = pilot(start, lead = true)
            assertTrue(DutyDesk.offers(p.w).map { it.kind }.containsAll(listOf(DutyKind.BUILDUP, DutyKind.ESCORT, DutyKind.STRIKE)))
            p.must(Order.Commission(p.id(), p.w.playerId, kuat, venator))
            p.must(Order.Commission(p.id(), p.w.playerId, kuat, EntityId("hull.arquitens")))
            val kinds = mutableListOf<DutyKind>()
            while (p.w.hour < 30 * 24 || p.w.battleReports.size < 2) {
                check(p.w.hour < 90 * 24) { "$kinds ${p.log}" }
                val offers = DutyDesk.offers(p.w)
                val pick = offers.find { it.kind == DutyKind.STRIKE } ?: offers.find { it.kind == DutyKind.ESCORT } ?: offers.firstOrNull()
                if (pick == null) { p.advance(12); continue }
                p.accept(pick.kind); kinds += pick.kind
                val balance = p.w.account.balance
                val result = p.playAccepted()
                assertTrue(p.w.service.paid == pick.serial || result == DutyPhase.FAILURE || DutyGrants.full(p.w, pick) == null)
                audit(start, p.w)
                println("MESSWERT | KAMPAGNE | $path | Tag ${p.w.hour / 24} | ${pick.kind} $result | vorher ${balance.credits} Cr, nachher ${p.w.account.balance}")
            }
            assertTrue("$kinds", p.w.battleReports.size >= 2 && p.log.count { it.startsWith("led:") } >= 1)
            p.check()
        }
    }

    /** Every ship is lost. The yard, the account and the daily grant are enough to come back. */
    @Test fun defeatIsNotTheEnd() {
        val start = start()
        val wreck = start.copy(ships = start.ships.map { if (it.fleetId.value == "fleet.first") it.copy(condition = 16, systems = it.systems.copy(shields = 5, weapons = 5, engines = 25, hyperdrive = 25)) else it })
        val p = pilot(wreck)
        p.must(MilitaryOrder.IssueMission(p.id(), p.w.playerId, EntityId("fleet.first"), MissionKind.ATTACK, EntityId("system.geonosis")))
        while (p.w.battleReports.isEmpty()) p.advance(24)
        assertNotEquals(p.w.player.factionId, p.w.battleReports.last().victorFactionId)
        assertTrue("nothing left of the own fleet", p.w.fleets.filter { p.w.canCommand(p.w.playerId, it) }.all { f -> p.w.shipsByFleet[f.id].orEmpty().all { it.condition < 40 } })
        val offers = DutyDesk.offers(p.w)
        assertTrue("$offers", offers.any { it.kind == DutyKind.BUILDUP })
        p.accept(DutyKind.BUILDUP)
        p.must(Order.Commission(p.id(), p.w.playerId, kuat, venator)); p.must(Order.Commission(p.id(), p.w.playerId, kuat, EntityId("hull.arquitens")))
        val money = p.w.ledger.size
        while (p.w.service.active?.phase?.terminal == false) { p.advance(24); check(p.w.hour < 60 * 24) }
        assertNotEquals(DutyPhase.CANCELLED, p.w.service.active!!.phase)
        assertTrue(p.duty(DutyAction.FILE))
        while (p.w.orders.isNotEmpty()) p.advance(24)
        assertTrue(p.w.ledger.size > money)
        assertTrue("a fleet that can fight again", p.w.fleets.any { p.w.canCommand(p.w.playerId, it) && p.w.shipsByFleet[it.id].orEmpty().any { s -> s.hullId == venator && s.condition == 100 } })
        assertTrue("${DutyDesk.offers(p.w).map { it.title }}", DutyDesk.offers(p.w).any { it.kind == DutyKind.STRIKE || it.kind == DutyKind.ESCORT })
        audit(wreck, p.w)
    }

    @Test fun aGrantIsPaidOnceAndOnlyForARealResult() {
        val p = pilot(start())
        p.accept(DutyKind.BUILDUP)
        assertEquals("accepting completes nothing", 0, p.w.service.active!!.done)
        assertFalse(p.duty(DutyAction.STEP))
        val order = BulkOrder.Squadrons(p.id(), p.w.playerId, kuat, EntityId("craft.v-19"), 1)
        p.must(order)
        val spent = p.w.account.balance
        assertTrue(Simulation.dispatch(p.w, order) is OrderResult.AlreadyApplied)
        while (!p.w.service.active!!.phase.terminal) p.advance(6)
        assertEquals(DutyPhase.SUCCESS, p.w.service.active!!.phase)
        fun grants() = p.w.ledger.filter { it.reason == LedgerReason.MISSION_GRANT }
        assertEquals(listOf(Resources(4_000, 100, 60)), grants().map { it.change })
        assertTrue(p.w.account.balance.credits > spent.credits)
        // A restart from the save in between neither repeats the grant nor forgets it.
        val paid = p.w
        p.w = SaveCodec.decode(SaveCodec.encode(p.w)).world
        assertEquals(paid, p.w)
        assertTrue(p.duty(DutyAction.FILE))
        p.advance(48)
        assertEquals(1, grants().size)
        // Giving up brings nothing.
        p.accept(DutyKind.ESCORT); assertTrue(p.duty(DutyAction.ABORT))
        assertEquals(1, grants().size)
        // The old rules stay as they were.
        val old = pilot(start(funding = Funding.STANDARD)); old.accept(DutyKind.BUILDUP); old.must(BulkOrder.Squadrons(old.id(), old.w.playerId, kuat, EntityId("craft.v-19"), 1))
        while (!old.w.service.active!!.phase.terminal) old.advance(6)
        assertTrue(old.w.ledger.none { it.reason == LedgerReason.MISSION_GRANT })
    }

    @Test fun nobodyElseSpendsThePlayersGrant() {
        val w = start().let { it.copy(hour = 48) }
        val officer = w.people.first { it.id != w.playerId && it.factionId == w.player.factionId && w.canCommission(it.id, w.yardsById.getValue(kuat)) }
        val token = java.util.UUID.nameUUIDFromBytes(officer.id.value.encodeToByteArray())
        val order = Order.Commission(EntityId("cmd.ai-2-$token"), officer.id, kuat, EntityId("hull.consular"))
        assertEquals(Rejection.AUTHORITY, (Simulation.dispatch(w, order) as OrderResult.Refused).reason)
        assertTrue("without the rule it would have gone through", Simulation.dispatch(w.copy(rules = RuleProfile()), order) is OrderResult.Applied)
        // Untouched time costs nothing but the one disruption of the scenario.
        val start = start()
        var later = start
        while (later.hour < 30 * 24) later = Simulation.advance(later, 24, false).world
        assertEquals(setOf(LedgerReason.DAILY_ALLOCATION, LedgerReason.TRADE, LedgerReason.DISRUPTION), later.ledger.map { it.reason }.toSet())
        assertEquals(30, later.ledger.count { it.reason == LedgerReason.DAILY_ALLOCATION })
        audit(start, later)
    }

    @Test fun anOlderCampaignChangesOnceAndOnlyWhenAsked() {
        val old = pilot(start(funding = Funding.STANDARD))
        old.advance(24)
        assertEquals(Resources(14_360, 272, 188), old.w.account.balance)
        val before = old.w
        val order = Order.AdoptBuildup(old.id(), old.w.playerId)
        old.must(order)
        assertEquals(before.account.balance + Finance.start(Funding.BUILDUP, Allegiance.REPUBLIC) - Finance.start(Funding.STANDARD, Allegiance.REPUBLIC), old.w.account.balance)
        assertEquals(LedgerReason.BUILDUP_GRANT, old.w.ledger.last().reason)
        assertTrue(Finance.BUILDUP_GRANT in old.w.grants)
        assertTrue(Simulation.dispatch(old.w, order) is OrderResult.AlreadyApplied)
        assertFalse(old.order(Order.AdoptBuildup(old.id(), old.w.playerId)))
        assertEquals("no way around the flag", Rejection.ALREADY_EXISTS, BuildupRules.check(old.w.copy(rules = RuleProfile()), old.w.playerId))
        assertEquals(before.copy(rules = old.w.rules, grants = old.w.grants, account = old.w.account, ledger = old.w.ledger, nextId = old.w.nextId, acceptedCommands = old.w.acceptedCommands, chronicle = old.w.chronicle), old.w)
        for (path in listOf(LifePath.CITIZEN, LifePath.TROOPER, LifePath.PADAWAN)) start(path, Funding.STANDARD).let { assertEquals(Rejection.AUTHORITY, BuildupRules.check(it, it.playerId)) }
    }

    @Test fun theClockStopsWhereThePlayerIsNeeded() {
        val p = pilot(start())
        assertEquals(TimeTargets.Kind.DAY, TimeTargets.next(p.w)!!.kind)
        p.must(Order.Commission(p.id(), p.w.playerId, kuat, EntityId("hull.consular")))
        val build = TimeTargets.next(p.w)!!
        assertEquals(TimeTargets.Kind.COMPLETION to 18L, build.kind to build.hour)
        val done = Simulation.advanceTo(p.w, build.hour)
        assertEquals(18L to false, done.world.hour to done.crisis)
        assertEquals(p.w.ships.size + 1, done.world.ships.size)
        p.w = done.world
        p.must(MilitaryOrder.IssueMission(p.id(), p.w.playerId, EntityId("fleet.first"), MissionKind.ATTACK, EntityId("system.umbara")))
        var guard = 0
        while (p.w.contacts().isEmpty()) {
            val target = TimeTargets.next(p.w)!!
            val next = Simulation.advanceTo(p.w, target.hour)
            assertTrue(next.world.hour > p.w.hour && next.world.hour <= target.hour && guard++ < 20)
            p.w = next.world
        }
        assertTrue("contact stops the clock at the arrival", p.w.fleet(EntityId("fleet.first")).voyage == null)
        assertEquals(listOf(TimeTargets.Kind.BATTLE), TimeTargets.of(p.w).map { it.kind })
        p.must(TacticalOrder.Begin(p.id(), p.w.playerId, p.w.contacts().single().id).takeIf { TacticalEngine.obstacle(p.w, p.w.playerId, p.w.contacts().single()) == null } ?: return)
        assertTrue(TimeTargets.of(p.w).isEmpty())
        assertSame(p.w, Simulation.advanceTo(p.w, p.w.hour + 500).world)
    }

    @Test fun theHelpFollowsTheWorldAndOrdersNothing() {
        val start = start()
        assertEquals(GuideMode.OFFERED, start.service.guide.mode)
        val p = pilot(start, lead = true)
        p.w = GuideDesk.choose(p.w, GuideMode.ON)
        assertEquals(start.account, p.w.account)
        assertEquals(7, GuideDesk.entries(p.w).size)
        assertEquals(GuideDesk.Step.BUILD, GuideDesk.next(p.w)!!.step)
        p.must(BulkOrder.Squadrons(p.id(), p.w.playerId, kuat, EntityId("craft.v-19"), 1))
        assertEquals(GuideDesk.Step.TRAIN, GuideDesk.next(p.w)!!.step)
        p.must(BulkOrder.Troops(p.id(), p.w.playerId, tipoca, EntityId("unit.clone-p1"), regiment, 1))
        assertEquals(GuideDesk.Step.COMPLETE, GuideDesk.next(p.w)!!.step)
        while (p.w.orders.any { it.accountId == p.w.account.id }) p.advance(12)
        assertEquals(GuideDesk.Step.ASSIGNMENT, GuideDesk.next(p.w)!!.step)
        p.accept(DutyKind.STRIKE)
        assertEquals(GuideDesk.Step.BATTLE, GuideDesk.next(p.w)!!.step)
        p.playAccepted()
        val fleet = p.w.fleet(EntityId("fleet.first"))
        // Supply runs by itself. Damage needs a yard.
        if (GuideDesk.next(p.w) != null) {
            while (p.w.fleet(fleet.id).voyage != null) p.advance(12)
            if (p.w.fleet(fleet.id).systemId.value != "system.kuat") p.must(Order.Move(p.id(), p.w.playerId, fleet.id, EntityId("system.kuat")))
            while (p.w.fleet(fleet.id).voyage != null) p.advance(12)
            val hurt = BulkRules.fitting(p.w, p.w.shipsByFleet.getValue(fleet.id).filter { it.damage > 0 }, Care.REPAIR)
            p.must(BulkOrder.Maintenance(p.id(), p.w.playerId, hurt.map { it.id }.toSet(), Care.REPAIR))
        }
        assertNull("${GuideDesk.entries(p.w)}", GuideDesk.next(p.w))
        // A step that was reached stays reached, and a person without a command gets own steps.
        assertEquals(7, p.w.copy(squadrons = start.squadrons, ledger = emptyList()).service.guide.done.size)
        val citizen = start(LifePath.CITIZEN)
        assertEquals(5, GuideDesk.steps(citizen).size)
        assertTrue(GuideDesk.steps(citizen).none { it in setOf(GuideDesk.Step.BUILD, GuideDesk.Step.BATTLE) })
        // Switched off it changes nothing at all.
        val off = GuideDesk.choose(start, GuideMode.OFF)
        assertEquals(off.service.guide, Simulation.advance(off, 48).world.service.guide)
    }

    /** Breaking off a battle keeps the ships. The assignment ends, the next ones are there, and the fleet can be made ready again. */
    @Test fun aRetreatLeavesAFleetAndNewAssignments() {
        val start = start()
        val p = pilot(start)
        p.accept(DutyKind.STRIKE)
        p.must(SocietyOrder.Board(p.id(), p.w.playerId, EntityId("fleet.first")))
        assertTrue(p.duty(DutyAction.STEP))
        while (p.w.contacts().isEmpty()) { p.w = Simulation.advanceTo(p.w, TimeTargets.next(p.w)!!.hour).world; check(p.w.hour < 40 * 24) }
        val battle = p.w.contacts().single()
        p.must(TacticalOrder.Begin(p.id(), p.w.playerId, battle.id))
        var session = p.w.tactical!!
        session = (TacticalEngine.command(p.w, session, TacticalCommand(p.w.playerId, session.units.filter { it.commanded && !it.squadron }.map { it.id }.toSet(), TacticalOrderKind.RETREAT)) as Quote.Available).value
        session = TacticalEngine.advance(session, TacticalSession.MAX_TICKS)
        assertTrue(session.finished)
        p.w = p.w.copy(tactical = session)
        p.must(TacticalOrder.Conclude(p.id(), p.w.playerId, battle.id))
        assertNotEquals(p.w.player.factionId, p.w.battleReports.single { it.battleId == battle.id }.victorFactionId)
        assertEquals("nobody was left behind", 3, p.w.ships.count { it.fleetId.value == "fleet.first" })
        while (!p.w.service.active!!.phase.terminal) { if (p.w.fleet(EntityId("fleet.first")).voyage == null) p.duty(DutyAction.STEP); p.advance(24); check(p.w.hour < 60 * 24) }
        assertTrue(p.w.ledger.none { it.reason == LedgerReason.MISSION_GRANT })
        assertTrue(p.duty(DutyAction.FILE))
        assertTrue(DutyDesk.offers(p.w).map { it.kind }.containsAll(listOf(DutyKind.BUILDUP, DutyKind.STRIKE)))
        audit(start, p.w)
    }

    /** One year under the new rules without any order: the world stays valid, bounded and quick. */
    @Test fun aQuietYearStaysValid() {
        val start = start()
        var w = start
        val begun = System.nanoTime()
        while (w.hour < GalacticCalendar.YEAR) w = Simulation.advance(w, 100, false).world
        println("MESSWERT | JAHR | ${(System.nanoTime() - begun) / 1_000_000} ms | KUS ${w.ships.count { w.fleet(it.fleetId).factionId.value == "faction.cis" }} Schiffe in ${w.fleets.count { it.factionId.value == "faction.cis" }} Verbänden | Konto KUS ${w.accountForFaction(EntityId("faction.cis"))!!.balance}")
        assertTrue(w.ships.count { w.fleet(it.fleetId).factionId.value == "faction.cis" } <= 3 * WarDesk.cap(w))
        assertTrue(w.fleets.size < 40)
        audit(start, w)
    }
}

package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Staff, templates, sequences, exercises, works, regional chains, the civil portfolio, careers of others, difficulty and own scenarios. */
class LegacyV150Test {
    private fun start(path: LifePath, funding: Funding = Funding.BUILDUP, seed: Long = OpeningScenario.SEED, difficulty: Difficulty = Difficulty.STANDARD) =
        CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = RuleProfile(difficulty = difficulty).funded(funding), circle = CircleMode.NONE).commander(), seed))
    private var n = 0
    private fun id() = EntityId("cmd.v150-${n++}")
    private fun WorldState.does(order: Order): WorldState { val r = Simulation.dispatch(this, order); assertTrue("$order → $r", r is OrderResult.Applied); return (r as OrderResult.Applied).world.also(SaveCodec::validate) }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { assertEquals(this, it) }
    private fun WorldState.on(hours: Long): WorldState { var x = this; val goal = hour + hours; while (x.hour < goal) x = Simulation.advance(x, minOf(100, goal - x.hour).toInt(), false).world; return x }
    private fun fleet(w: WorldState) = StaffDesk.fleets(w).first()

    @Test fun aStaffReportsProposesAndActsOnlyWithPermission() { var w = start(LifePath.COMMANDER)
        for (post in OfficePost.entries) { val who = OfficeDesk.candidates(w, post).first(); w = w.does(LegacyOrder.Appoint(id(), w.playerId, post, who.id)); assertTrue(OfficeDesk.report(w, post).isNotBlank()) }
        assertEquals(5, w.legacy.office.map { it.personId }.toSet().size); w.reload()
        // Low stocks: logistics proposes to fill them, with the price of the ordinary order.
        val f = fleet(w); w = w.copy(ships = w.ships.map { if (it.fleetId == f.id) it.copy(systems = it.systems.copy(supply = 40, fuel = 40, ammo = 40)) else it })
        val offer = OfficeDesk.proposals(w, OfficePost.LOGISTICS).first(); assertTrue(offer.title, offer.title.startsWith("Vorräte")); assertTrue(offer.cost!!.covers(Resources(0, 0, 1)) || offer.cost!!.credits > 0)
        val quiet = w.on(48); assertTrue("ohne Vollmacht wird nichts ausgeführt", quiet.legacy.office.all { it.done == 0 })
        val trusted = w.copy(fleets = w.fleets.map { it.copy(autoSupply = false) }).does(LegacyOrder.Entrust(id(), w.playerId, OfficePost.LOGISTICS, true)).on(48)
        val seat = OfficeDesk.seat(trusted, OfficePost.LOGISTICS)!!; assertTrue("${seat.done}", seat.done > 0); assertTrue(seat.spent <= OfficeSeat.BUDGET); assertTrue(trusted.acceptedCommands.none { it.value.startsWith("cmd.office") }); SaveCodec.validate(trusted)
        assertNotNull(LegacyDesk.block(w, LegacyOrder.Entrust(id(), w.playerId, OfficePost.RECON, true))) }

    @Test fun nobodyWithoutACommandHasAStaff() { for (path in listOf(LifePath.CITIZEN, LifePath.DELEGATE, LifePath.PADAWAN, LifePath.TROOPER)) { val w = start(path); if (OfficeDesk.needed(w)) continue
        assertTrue(OfficeDesk.candidates(w, OfficePost.XO).isEmpty()); assertTrue(Simulation.dispatch(w, LegacyOrder.Appoint(id(), w.playerId, OfficePost.XO, w.people.first { it.id != w.playerId }.id)) is OrderResult.Refused) } }

    @Test fun aSequenceRunsStageByStageAndStopsWhenOneFails() { var w = start(LifePath.COMMANDER).on(24); val f = fleet(w); val me = w.playerId
        val near = w.systems.filter { s -> s.controllerId == f.factionId && s.id != f.systemId }.mapNotNull { s -> StaffDesk.outlook(w, StaffTaskKind.PATROL, f.id, s.id, me, StaffApproach.SUPPLIED)?.let { s to it.total } }.sortedBy { it.second }.take(2).map { it.first }
        val plan = LegacyOrder.PlanSequence(id(), me, "Runde", f.id, me, near.map { SequenceStage(StaffTaskKind.PATROL, it.id) }, w.hour + 6)
        assertNull(LegacyDesk.block(w, plan)); w = w.does(plan).reload(); assertNotNull("derselbe Verband zweimal", LegacyDesk.block(w, plan.copy(id = id())))
        var days = 0; while (w.legacy.sequences.single().open && days++ < 60) { w = w.on(24); w.staffTasks.firstOrNull { it.running && it.question != null }?.let { t -> w = w.does(StaffOrder.Answer(id(), me, t.id, t.question!!.answers.first { it != StaffAnswer.WITHDRAW })) }
            if (w.legacy.sequences.single().state == SequenceState.HALTED) w = w.does(LegacyOrder.SteerSequence(id(), me, w.legacy.sequences.single().id, SequenceStep.STOP)); w.battles.forEach { SaveCodec.validate(w) } }
        val s = w.legacy.sequences.single(); assertFalse("${s.state} ${s.reason}", s.open); assertNotNull(s.stages.first().outcome); assertEquals(1, w.staffTasks.count { it.id == s.stages.first().task }); w.reload()
        // Aborting the first stage halts the rest and the player decides.
        var x = start(LifePath.COMMANDER).on(24); x = x.does(plan.copy(id = id(), hour = x.hour)).on(1); val task = x.staffTasks.first { it.running }; x = x.does(StaffOrder.Abort(id(), me, task.id)); var guard = 0
        while (x.legacy.sequences.single().state == SequenceState.RUNNING && guard++ < 60) x = x.on(12); assertEquals(SequenceState.HALTED, x.legacy.sequences.single().state); assertTrue(x.legacy.sequences.single().reason.isNotBlank())
        assertFalse(x.does(LegacyOrder.SteerSequence(id(), me, x.legacy.sequences.single().id, SequenceStep.STOP)).legacy.sequences.single().open) }

    @Test fun anExerciseCostsTimeAndMoneyButNoShip() { val w = start(LifePath.COMMANDER).on(24); val f = fleet(w)
        for (kind in DrillKind.entries) { val before = w.ships.filter { it.fleetId == f.id }; val after = w.does(LegacyOrder.Drill(id(), w.playerId, f.id, kind, DrillLevel.REGULAR))
            assertEquals(w.hour + DrillRecord.HOURS, after.hour); assertEquals(before.map { it.id to it.condition }, after.ships.filter { it.fleetId == f.id }.map { it.id to it.condition }); assertEquals(w.squadrons.map { it.id to it.strength }, after.squadrons.map { it.id to it.strength })
            assertTrue(after.fleets.none { "drill" in it.id.value } && after.ships.none { "drill" in it.id.value } && after.battles == w.battles && after.battleReports == w.battleReports)
            val r = after.legacy.drills.single(); assertTrue(r.lesson.isNotBlank() && r.seconds > 5); after.reload(); assertNotNull("Pause", DrillDesk.block(after, f.id, kind)) }
        // The same exercise led in person ends with the same record when nobody gives an order.
        val arena = DrillDesk.stage(w, f.id, DrillKind.DUEL, DrillLevel.REGULAR); var s = TacticalEngine.delegate(DrillDesk.session(arena)); while (!s.finished) s = TacticalEngine.advance(s, 7)
        val led = w.does(LegacyOrder.DrillLed(id(), w.playerId, f.id, DrillKind.DUEL, DrillLevel.REGULAR, s)).legacy.drills.single(); val auto = w.does(LegacyOrder.Drill(id(), w.playerId, f.id, DrillKind.DUEL, DrillLevel.REGULAR)).legacy.drills.single()
        assertEquals(auto.copy(led = true, gain = led.gain), led); // The laboratory is open to everybody, also to those who command nothing.
        for (x in listOf(w, start(LifePath.CITIZEN))) { val lab = DrillDesk.laboratory(x, mapOf(EntityId("hull.venator") to 1, EntityId("hull.arquitens") to 2), mapOf(EntityId("hull.munificent") to 3), 7)!!; val s0 = DrillDesk.session(lab); assertTrue(s0.units.any { it.squadron && it.attacker })
            val moved = TacticalEngine.command(lab, s0, TacticalCommand(lab.playerId, setOf(s0.units.first { it.commanded }.id), TacticalOrderKind.HOLD, energy = Energy.SHIELDS)); assertTrue("$moved", moved is Quote.Available)
            val end = TacticalEngine.advance(TacticalEngine.delegate(s0), TacticalSession.MAX_TICKS); assertTrue(end.finished && end.curve.size > 5 && end.marks.isNotEmpty()) } }

    @Test fun worksAreBuiltPaidAndLost() { var w = start(LifePath.COMMANDER); val place = WorksDesk.places(w).first(); val me = w.playerId; val slots = w.shipyards.filter { it.systemId == place.id }.sumOf { it.slots }
        val money = w.account.balance; w = w.does(LegacyOrder.Build(id(), me, WorkKind.DOCK, place.id)); assertEquals(money - WorkKind.DOCK.cost, w.account.balance); assertNotNull(WorksDesk.block(w, WorkKind.DOCK, place.id)); w.reload()
        w = w.does(LegacyOrder.Build(id(), me, WorkKind.WATCH, place.id)); assertNotNull("zwei Baustellen", WorksDesk.block(w, WorkKind.HOUSING, place.id))
        w = w.on(WorkKind.DOCK.days * 24L + 24); assertEquals(slots + 1, w.shipyards.filter { it.systemId == place.id }.sumOf { it.slots }); assertTrue(w.legacy.works.all { it.state == WorkState.RUNNING }); w.reload()
        val dock = w.legacy.works.first { it.kind == WorkKind.DOCK }; w = w.does(LegacyOrder.Close(id(), me, dock.id)); assertEquals(slots, w.shipyards.filter { it.systemId == place.id }.sumOf { it.slots })
        assertTrue(WorksDesk.places(start(LifePath.CITIZEN)).isEmpty()); assertTrue(Simulation.dispatch(start(LifePath.CITIZEN), LegacyOrder.Build(id(), me, WorkKind.DOCK, place.id)) is OrderResult.Refused) }

    /** Every chain, every stage, every choice: text without gaps, a way that needs nothing, no dead end. */
    @Test fun everyRegionalChainCanBePlayedToTheEnd() { val base = start(LifePath.COMMANDER).on(24); val place = base.systems.first { it.controllerId == base.player.factionId && (it.economy?.population?.total ?: 0) > 0 && it.id != fleet(base).systemId }; val who = base.people.first { !it.important && it.factionId == base.player.factionId && it.age >= 18 }
        var ends = 0
        for (kind in ChainKind.entries) { val open = ArrayDeque(listOf(RegionDesk.begin(base, kind, place, who))); val seen = mutableSetOf<String>()
            while (open.isNotEmpty()) { val w = open.removeFirst(); val c = RegionDesk.current(w); if (c == null) { ends++; SaveCodec.validate(w); assertNotNull(w.legacy.chains.last().result); continue }
                if (!seen.add(c.stage)) continue
                val options = RegionDesk.options(w, c); assertTrue("$kind ${c.stage}", options.size >= 2); assertTrue("$kind ${c.stage} braucht einen Weg ohne Amt, Geld und Schiffe", options.any { it.reason == null && it.cost == 0L && it.own == 0L && it.fleet == null })
                for (o in options) { assertFalse(o.label + o.text, "{" in o.label + o.text); assertFalse("{" in RegionDesk.stageText(w, c) + RegionDesk.lead(w, c) + RegionDesk.title(w, c)) }
                for (o in options.filter { it.reason == null && it.fleet == null }) { var x = w.does(LegacyOrder.Choose(id(), w.playerId, c.id, o.key)); assertEquals(o.key, RegionDesk.current(x)!!.choice); x = x.on(o.hours + 1); assertTrue("$kind ${o.key}", x.legacy.chains.last().steps.size == c.steps.size + 1); open += x } } }
        assertTrue("$ends", ends >= 15) }

    @Test fun aChainWithShipsTakesTheResultOfTheRealTask() { val base = start(LifePath.COMMANDER).on(24); val me = base.playerId; val f = fleet(base)
        val place = base.systems.filter { s -> s.controllerId == f.factionId && s.id != f.systemId && (s.economy?.population?.total ?: 0) > 0 }.mapNotNull { s -> StaffDesk.outlook(base, StaffTaskKind.ESCORT, f.id, s.id, me, StaffApproach.SUPPLIED)?.let { s to it.total } }.minBy { it.second }.first
        var w = RegionDesk.begin(base, ChainKind.RESCUE, place, base.people.first { !it.important && it.factionId == base.player.factionId && it.age >= 18 }); val c = RegionDesk.current(w)!!; val o = RegionDesk.options(w, c).first { it.key == "verband" }; assertNull(o.reason, o.reason); assertNotNull(o.fleet)
        w = w.does(LegacyOrder.Choose(id(), me, c.id, "verband")); assertTrue(w.staffTasks.any { it.running && it.targetId == place.id }); var d = 0; while (RegionDesk.current(w)?.steps?.isEmpty() == true && d++ < 60) { w = w.on(12); w.staffTasks.firstOrNull { it.running && it.question != null }?.let { t -> w = w.does(StaffOrder.Answer(id(), me, t.id, t.question!!.answers.first { it != StaffAnswer.WITHDRAW })) } }
        assertTrue(w.legacy.chains.last().steps.isNotEmpty()); SaveCodec.validate(w) }

    @Test fun aYearOfEventsRepeatsNothingTooSoon() { for ((path, seed) in listOf(LifePath.CITIZEN to 11L, LifePath.COMMANDER to 12L, LifePath.CIS to 13L, LifePath.DELEGATE to 14L)) { var w = start(path, seed = seed); val dice = Random(seed)
        while (w.hour < 365 * 24) { w = Simulation.advance(w, 24, false).world; RegionDesk.current(w)?.takeIf { it.asks && dice.nextInt(3) > 0 }?.let { c -> val open = RegionDesk.options(w, c).filter { it.reason == null }; if (open.isNotEmpty()) (Simulation.dispatch(w, LegacyOrder.Choose(id(), w.playerId, c.id, open[dice.nextInt(open.size)].key)) as? OrderResult.Applied)?.let { w = it.world } } }
        SaveCodec.validate(w); val l = w.legacy.chains; println("MESSWERT | EREIGNISSE | $path | ${l.size} Ketten in einem Jahr | ${l.groupingBy { it.kind }.eachCount()} | ${l.groupingBy { it.result }.eachCount()} | Laufbahnen anderer ${w.legacy.careers.groupingBy { it.turn }.eachCount()}")
        assertTrue("$path ${l.size}", l.size >= 6); for (kind in l.groupBy { it.kind }.values) kind.sortedBy { it.startHour }.zipWithNext { a, b -> assertTrue(b.startHour - a.startHour >= RegionalChain.REST) }
        assertTrue(w.legacy.careers.isNotEmpty()); assertTrue(w.legacy.careers.none { it.personId == w.playerId }) } }

    @Test fun aCivilOfficeWorksForMonthsWithoutAnyShip() { var w = start(LifePath.DELEGATE); val me = w.playerId; val dice = Random(5); if (PortfolioDesk.block(w) != null) w = w.copy(service = w.service.copy(successes = 2, serial = maxOf(w.service.serial, 3)))
        assertNull(PortfolioDesk.block(w)); val region = PortfolioDesk.regions(w).maxBy { r -> w.systems.count { it.region == r && it.controllerId == w.player.factionId } }; w = w.does(LegacyOrder.TakePortfolio(id(), me, Ressort.TRADE, region)).reload()
        val before = PortfolioDesk.figures(w, w.legacy.portfolio!!); val kinds = mutableSetOf<ProjectKind>()
        // The same months without the office, so that the difference is the work and not the war.
        var idle = w; while (idle.hour < 120 * 24) idle = idle.on(24)
        while (w.hour < 120 * 24) { w = w.on(24); val p = w.legacy.portfolio ?: break; val ways = PortfolioDesk.kinds(p).flatMap { k -> PortfolioDesk.places(w, p).flatMap { s -> (if (k == ProjectKind.ACCESS) PortfolioDesk.partners(w, s.id).map { it.id } else listOf(null)).map { Triple(k, s.id, it) } } }.filter { PortfolioDesk.block(w, it.first, it.second, it.third) == null }
            if (ways.isNotEmpty()) { val (k, s, o) = ways[dice.nextInt(ways.size)]; kinds += k; w = w.does(LegacyOrder.StartProject(id(), me, k, s, o)) } }
        val p = w.legacy.portfolio!!; val after = PortfolioDesk.figures(w, p); val without = PortfolioDesk.figures(idle, idle.legacy.portfolio!!); println("MESSWERT | RESSORT | 120 Tage | ohne Vorhaben $without | Vorhaben ${p.projects.size} | Arten ${kinds.size} | Ausbau ${before.first} auf ${after.first} | Sicherheit ${before.second} auf ${after.second} | Berichte ${p.reviews.map { it.grade }} | Ansehen im Amt ${p.standing}")
        assertTrue(kinds.size >= 3 && p.reviews.size >= 4 && p.projects.count { it.good == true } >= 6); assertTrue("$after statt $without", after.first + after.second > without.first + without.second); w.reload()
        assertNotNull(PortfolioDesk.block(start(LifePath.COMMANDER))) }

    @Test fun difficultyChangesOpponentsAndNotRights() { val (calm, hard) = listOf(Difficulty.CALM, Difficulty.HARD).map { start(LifePath.COMMANDER, difficulty = it) }
        assertTrue(Finance.daily(calm).credits > Finance.daily(hard).credits); val foe = calm.commands.first { calm.organizationsById.getValue(it.organizationId).factionId != calm.player.factionId }; assertTrue(WarDesk.income(calm, foe).credits < WarDesk.income(hard, foe).credits)
        val mine = calm.commands.first { calm.organizationsById.getValue(it.organizationId).factionId == calm.player.factionId }; assertEquals(WarDesk.income(calm, mine), WarDesk.income(hard, mine))
        assertEquals(calm.responsibilities(calm.playerId).map { it.post }, hard.responsibilities(hard.playerId).map { it.post }); val w = calm.does(LegacyOrder.SetDifficulty(id(), calm.playerId, Difficulty.HARD)); assertEquals(Finance.daily(hard), Finance.daily(w)) }

    @Test fun anOwnScenarioIsCheckedAndDoesNotTouchACareer() { val draft = LifePath.COMMANDER.draft().copy(name = "Ari Sol", rules = RuleProfile(mode = GameMode.SANDBOX), setup = StartSetup(mapOf(EntityId("hull.arquitens") to 3), 150, -10, -5, "Die Nordwelten halten"))
        val file = ScenarioFile.encode(Scenario("Nordwacht", "Drei Kreuzer mehr", draft)); val back = ScenarioFile.decode(file); assertEquals(draft.setup, back.draft.setup)
        fun world(d: OriginDraft) = ScenarioDesk.prepare(OpeningScenario.create(d.commander(), 5), d.commander().setup)
        val plain = world(draft.copy(setup = StartSetup())); val own = world(back.draft); SaveCodec.validate(own)
        assertEquals(plain.ships.size + 3, own.ships.size); assertTrue(own.account.balance.credits > plain.account.balance.credits); assertEquals(own.ships.size, own.ships.map { it.id }.toSet().size)
        assertNotNull(ScenarioDesk.problem(draft.copy(rules = RuleProfile()))); assertEquals(StartSetup(), draft.copy(rules = RuleProfile()).commander().setup)
        for (bad in listOf(byteArrayOf(), "{}".encodeToByteArray(), file.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() })) assertThrows(IllegalArgumentException::class.java) { ScenarioFile.decode(bad) }
        assertThrows(IllegalArgumentException::class.java) { ScenarioFile.encode(Scenario("X1", draft = draft.copy(setup = StartSetup(mapOf(EntityId("hull.unbekannt") to 1))))) } }

    @Test fun templatesNameWhatIsMissing() { var w = start(LifePath.COMMANDER); val f = fleet(w); w = w.does(LegacyOrder.KeepTemplate(id(), w.playerId, f.id, "Stammverband")).reload(); val t = w.legacy.templates.single(); assertTrue(TemplateDesk.gaps(w, t, f.id).all { it.have == it.wanted }); assertNull(TemplateDesk.build(w, t, f.id))
        val lost = w.shipsByFleet.getValue(f.id).first { s -> w.shipyards.any { y -> Rules.commission(w, w.playerId, y.id, s.hullId) is Quote.Available } }; val poor = w.copy(ships = w.ships - lost, squadrons = w.squadrons.filterNot { it.carrierShipId == lost.id })
        assertEquals(1, TemplateDesk.gaps(poor, t, f.id).sumOf { it.wanted - it.have }); val (order, _) = TemplateDesk.build(poor, t, f.id)!!; assertEquals(lost.hullId, order.hull); assertTrue(Simulation.dispatch(poor, order.copy(id = id())) is OrderResult.Applied)
        assertNotNull(TemplateDesk.block(w, f.id, "stammverband")); assertTrue(w.does(LegacyOrder.DropTemplate(id(), w.playerId, t.id)).legacy.templates.isEmpty()) }

    @Test fun theAccountOfAMonthAddsUp() { var w = start(LifePath.COMMANDER).on(20 * 24); val f = fleet(w); w = w.copy(ships = w.ships.map { if (it.fleetId == f.id) it.copy(systems = it.systems.copy(supply = 40)) else it })
        w = w.does(BulkOrder.Maintenance(id(), w.playerId, w.shipsByFleet.getValue(f.id).map { it.id }.toSet(), Care.SUPPLY)).on(20 * 24); val p = Finance.period(w)
        assertEquals(30, p.days); assertEquals(w.account.balance, p.lines.fold(p.opening) { a, b -> a + b.second }); assertEquals(w.account.balance, p.closing); assertTrue("${p.lines}", p.lines.any { it.first == LedgerReason.RESUPPLY && it.second.fuel < 0 })
        val folded = w.copy(archivedLedger = Resources(5, 0, 0), ledger = w.ledger.takeLast(3)); assertTrue(Finance.period(folded).from > folded.ledger.first().hour) }

    @Test fun everyContactHasOneGroup() { fun with(kind: MeetingKind) = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = kind)).commander())
        val w = with(MeetingKind.EXISTING); assertEquals("eine Freundschaft ist noch keine Partnerschaft", ChatDesk.Circle.FRIENDS, ChatDesk.circle(with(MeetingKind.FRIENDS), Encounters.companion))
        fun of(p: EntityId) = ChatDesk.circle(w, p)
        assertEquals(ChatDesk.Circle.PRIVATE, of(Encounters.companion)); StaffDesk.staff(w).filter { it.id != Encounters.companion }.also { assertTrue(it.isNotEmpty()) }.forEach { assertEquals(it.name, ChatDesk.Circle.COMMAND, of(it.id)) }
        val officer = OfficeDesk.candidates(w, OfficePost.RECON).first { of(it.id) != ChatDesk.Circle.PRIVATE }; assertEquals(ChatDesk.Circle.COMMAND, ChatDesk.circle(w.does(LegacyOrder.Appoint(id(), w.playerId, OfficePost.RECON, officer.id)), officer.id))
        assertTrue("Fremde sind Kollegen", w.people.any { it.id != w.playerId && of(it.id) == ChatDesk.Circle.COLLEAGUES }) }
}

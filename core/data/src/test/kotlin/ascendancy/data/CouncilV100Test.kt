package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Politics and agreements of 1.0.0 from the request to what is left of it, over the same orders and the same clock the app uses. */
class CouncilV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.council-${serial++}")
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { SaveCodec.validate(it); assertEquals(council, it.council) }
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.to(hour: Long): WorldState { var w = this; while (w.hour < hour) w = Simulation.advance(w, (hour - w.hour).coerceAtMost(96).toInt(), false).world; return w.also(SaveCodec::validate) }
    private fun WorldState.until(days: Int, done: (WorldState) -> Boolean): WorldState { var w = this; val end = hour + days * 24L
        while (!done(w) && w.hour < end) w = Simulation.advance(w, 6, false).world
        assertTrue("nicht erreicht nach $days Tagen: ${w.council.copy(members = emptyList())}", done(w)); return w.also(SaveCodec::validate) }
    private fun start(path: LifePath): WorldState = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
    private fun WorldState.needy(place: String, infrastructure: Int = 48, security: Int = 52, stock: Long = 30, shortage: Boolean = true) = copy(systems = systems.map { s -> if (s.id.value != "system.$place") s else s.copy(economy = s.economy!!.copy(infrastructure = infrastructure, security = security, stock = Resources(0, stock, stock), shortage = shortage)) })
    private fun WorldState.standing(seat: CouncilSeat, influence: Int = 40, passed: Int = 3) = copy(council = council.copy(seat = seat, influence = influence, passed = passed))
    private fun WorldState.skilled(v: Int) = copy(people = people.map { if (it.id == playerId) it.copy(skills = CharacterSkills(it.skills.scores + mapOf(Skill.DIPLOMACY to v, Skill.POLITICS to v, Skill.ADMINISTRATION to v))) else it })
    private fun WorldState.motion() = council.motions.last()
    private fun WorldState.treaty() = council.treaties.last()

    @Test fun theMembersAreRealPeopleWithDifferentFields() {
        for (path in LifePath.entries) {
            val w = start(path); val c = w.council
            assertEquals("$path", Council.SEATS, c.members.size); assertEquals(5, c.members.map { it.focus }.distinct().size)
            c.members.forEach { m -> val p = w.peopleById.getValue(m.personId); assertEquals(w.player.factionId, p.factionId); assertNotEquals(w.playerId, p.id); assertNull("keine bekannte Figur stimmt ab", CanonRegister.forPerson(p.id))
                assertTrue(p.age >= 21 && !p.isClone) }
            assertEquals(c, start(path).council); assertEquals("nur der politische Beginn hat schon einen Platz", if (path == LifePath.DELEGATE) CouncilSeat.ADVISER else CouncilSeat.NONE, c.seat)
        }
    }

    @Test fun aPetitionByADockWorkerBecomesSupplyForAWorld() {
        var w = start(LifePath.CITIZEN).needy("naboo"); val place = EntityId("system.naboo"); val account = w.account.balance
        assertEquals("wer den größten Bedarf hat, steht oben", place, CouncilDesk.places(w, MotionKind.SUPPLY).first().id)
        w = w.run(CouncilOrder.Propose(id(), w.playerId, MotionKind.SUPPLY, place, MotionScale.FULL)).reload()
        val m = w.motion(); assertTrue(m.petition); assertTrue("ein Mitglied trägt sie", w.council.members.any { it.personId == m.sponsorId })
        val stances = w.council.members.map { CouncilDesk.stance(w, m, it) }
        println("RAT | Petition | ${w.council.members.zip(stances).map { (a, s) -> "${a.focus.label}: ${s.score} ${s.label}" }}")
        assertTrue("nicht alle denken gleich", stances.map { it.score }.distinct().size >= 4)
        assertEquals("ohne Amt keine Stimme", Rejection.AUTHORITY, w.refuses(CouncilOrder.Cast(id(), w.playerId, m.id, Ballot.YES)))
        // Two talks, then it is enough. The figure shown before is the one that counts.
        val open = w.council.members.filter { it.personId != m.sponsorId }.sortedBy { CouncilDesk.stance(w, m, it).score }
        for (member in open.take(2)) { val gain = CouncilDesk.effect(w, w.motion(), member.personId, Appeal.FACTS); val before = CouncilDesk.stance(w, w.motion(), member)
            w = w.run(CouncilOrder.Persuade(id(), w.playerId, m.id, member.personId, Appeal.FACTS))
            assertTrue("${before.score} + $gain", CouncilDesk.stance(w, w.motion(), member).score >= before.score + gain - 6) ; assertTrue("jetzt ein Kontakt", w.relationshipsByPerson[w.playerId].orEmpty().any { it.to == member.personId }) }
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(CouncilOrder.Persuade(id(), w.playerId, m.id, open[2].personId, Appeal.FACTS)))
        w = w.until(8) { it.motion().step != MotionStep.PREPARING }.reload()
        println("RAT | Petition | ${w.motion().log.map { it.text }} | ${w.motion().votes.map { v -> w.peopleById[v.personId]?.name + " " + v.ballot.label + ": " + v.reason }}")
        assertEquals(MotionStep.RUNNING, w.motion().step); assertEquals(Council.START - 5_000, w.council.fund)
        w = w.until(12) { it.motion().step == MotionStep.LATER }.reload()
        println("RAT | Petition | ${w.motion().end} ${w.motion().result}")
        assertTrue(w.motion().end in setOf(MotionEnd.DONE, MotionEnd.PARTIAL)); assertTrue("die Lager sind wirklich voller", w.system(place).economy!!.stock.alloy > 60)
        assertTrue("das Dienstkonto bleibt unberührt", w.account.balance.credits >= account.credits)
        assertTrue(w.chronicle.searchable().any { it.kind == EventKind.COUNCIL && w.playerId in it.people })
        w = w.until(32) { !it.council.motions.first { x -> x.id == m.id }.open }; assertTrue(w.council.motions.first { it.id == m.id }.log.last().text.startsWith("Einen Monat später"))
        assertTrue("der Einsatz spricht sich herum", w.council.influence >= 6)
    }

    @Test fun aRequestWithoutNeedIsNotEvenBroughtIn() {
        val w = start(LifePath.CITIZEN); val best = w.systems.filter { it.controllerId == w.player.factionId && it.economy != null }.minBy { CouncilDesk.need(it, MotionKind.INFRASTRUCTURE) }
        val m = CouncilDesk.draft(w, MotionKind.INFRASTRUCTURE, best.id, MotionScale.FULL); println("RAT | ohne Bedarf | ${best.name} ${CouncilDesk.check(w, m)}")
        assertNotNull(CouncilDesk.check(w, m)); assertEquals(Rejection.QUALIFICATIONS, w.refuses(CouncilOrder.Propose(id(), w.playerId, m.kind, best.id, m.scale)))
        assertEquals("fremde Welten gehen den Ausschuss nichts an", Rejection.QUALIFICATIONS, w.refuses(CouncilOrder.Propose(id(), w.playerId, MotionKind.SUPPLY, w.systems.first { it.controllerId != w.player.factionId }.id, MotionScale.SMALL)))
        assertEquals("verhandeln darf nur, wer dort sitzt", Rejection.AUTHORITY, CouncilDesk.pairs(w, TreatyKind.TRADE, EntityId("faction.neutral")).first().let { (a, b) -> w.refuses(CouncilOrder.Offer(id(), w.playerId, TreatyKind.TRADE, EntityId("faction.neutral"), a.id, b.id, 60, 0)) })
    }

    @Test fun aMemberCanLoseAVoteAndHasToWait() {
        var w = start(LifePath.CITIZEN).standing(CouncilSeat.MEMBER, influence = 0, passed = 2)
        val place = w.systems.filter { it.controllerId == w.player.factionId && it.economy != null }.minBy { CouncilDesk.need(it, MotionKind.RELIEF) }.id; val before = w.system(place).economy
        w = w.run(CouncilOrder.Propose(id(), w.playerId, MotionKind.RELIEF, place, MotionScale.FULL)); assertFalse(w.motion().petition)
        w = w.until(8) { !it.motion().open }.reload(); println("RAT | verloren | ${w.motion().result}")
        assertEquals(MotionEnd.REJECTED, w.motion().end); assertEquals("nichts ausgegeben", Council.START, w.council.fund); assertEquals(before!!.security, w.system(place).economy!!.security)
        assertEquals(Rejection.QUALIFICATIONS, w.refuses(CouncilOrder.Propose(id(), w.playerId, MotionKind.RELIEF, place, MotionScale.FULL)))
    }

    /** Request by request from the dock to the chair. Everything is earned over the ordinary orders. */
    @Test fun aWholePoliticalCareer() {
        var w = start(LifePath.CITIZEN).skilled(68); val seats = mutableListOf(w.council.seat)
        val end = w.hour + 700 * 24L
        while (w.council.seat != CouncilSeat.CHAIR && w.hour < end) {
            w.council.offer?.let { w = w.run(CouncilOrder.Answer(id(), w.playerId, true)); seats += w.council.seat; println("RAT | Laufbahn | Tag ${w.hour / 24}: ${w.council.seat.label}, Einfluss ${w.council.influence}, ${w.council.passed} durchgesetzt") }
            if (CouncilDesk.nextSeat(w)?.let { it.first == CouncilSeat.CHAIR && it.second == null } == true) { w = w.run(CouncilOrder.StandForChair(id(), w.playerId)); if (w.council.seat == CouncilSeat.CHAIR) seats += w.council.seat; continue }
            val mine = w.council.motions.firstOrNull { it.step == MotionStep.PREPARING && (it.petition || it.sponsorId == w.playerId) }
            if (mine == null) listOf(MotionKind.RELIEF, MotionKind.SUPPLY, MotionKind.INFRASTRUCTURE).asSequence().flatMap { k -> CouncilDesk.places(w, k).asSequence().map { k to it } }.map { (k, s) -> CouncilDesk.draft(w, k, s.id, MotionScale.SMALL) }.firstOrNull { CouncilDesk.check(w, it) == null && CouncilDesk.forecast(w, it).let { f -> f.first >= f.second } }
                ?.let { w = w.run(CouncilOrder.Propose(id(), w.playerId, it.kind, it.placeId, it.scale)) }
            else w.council.members.map { it to CouncilDesk.stance(w, mine, it) }.filter { it.second.score < 10 }.sortedByDescending { it.second.score }.firstOrNull { CouncilDesk.talkBlock(w, mine, it.first.personId, Appeal.FACTS) == null }?.let { w = w.run(CouncilOrder.Persuade(id(), w.playerId, mine.id, it.first.personId, Appeal.FACTS)) }
            CouncilDesk.waiting(w)?.takeIf { it.first == CouncilDesk.Call.BALLOT }?.let { w = w.run(CouncilOrder.Cast(id(), w.playerId, it.second!!, Ballot.YES)) }
            w = Simulation.advance(w, 24, false).world
        }
        SaveCodec.validate(w); println("RAT | Laufbahn | Tag ${w.hour / 24}: ${seats.map { it.label }}, ${w.council.motions.map { it.end }}")
        assertEquals(listOf(CouncilSeat.NONE, CouncilSeat.ADVISER, CouncilSeat.MEMBER, CouncilSeat.CHAIR), seats)
        assertTrue("ein Sitz gibt kein Kommando", w.responsibilities(w.playerId).none { it.military })
        val down = w.run(CouncilOrder.StepDown(id(), w.playerId)); assertEquals(CouncilSeat.NONE, down.council.seat); assertTrue(down.chronicle.searchable().any { it.kind == EventKind.RESIGNATION })
    }

    @Test fun aCommandAndAVoteDoNotGoTogether() {
        val w = start(LifePath.COMMANDER).standing(CouncilSeat.ADVISER)
        assertNotNull(CouncilDesk.nextSeat(w)!!.second)
        val offered = w.copy(council = w.council.copy(offer = CouncilSeat.MEMBER, offerHour = w.hour))
        assertEquals(Rejection.INCOMPATIBLE_POST, offered.refuses(CouncilOrder.Answer(id(), w.playerId, true))); assertEquals(CouncilSeat.ADVISER, offered.run(CouncilOrder.Answer(id(), w.playerId, false)).council.seat)
        val seated = w.standing(CouncilSeat.MEMBER); assertTrue(CouncilDesk.suspended(seated)); assertFalse(CouncilDesk.voice(seated)); assertNull("die ruhende Stimme wird nicht verlangt", CouncilDesk.waiting(seated))
    }

    private val neutral = EntityId("faction.neutral"); private val cis = EntityId("faction.cis")
    private fun WorldState.offer(kind: TreatyKind, partner: EntityId, gift: Long, days: Int = 30) = CouncilDesk.pairs(this, kind, partner).first().let { (a, b) -> run(CouncilOrder.Offer(id(), playerId, kind, partner, a.id, b.id, days, gift)) }

    @Test fun aTradeAgreementIsNegotiatedConfirmedKeptAndRunsOut() {
        var w = start(LifePath.CITIZEN).standing(CouncilSeat.MEMBER, 60, 5).skilled(75).offer(TreatyKind.TRADE, neutral, 2_500).reload()
        println("RAT | Handel | ${CouncilDesk.prospects(w, w.treaty())}")
        w = w.until(3) { it.treaty().step != TreatyStep.OFFERED }; assertEquals(TreatyStep.RATIFYING, w.treaty().step); assertEquals(w.treaty().motionId, w.motion().id)
        w = w.until(6) { it.treaty().step == TreatyStep.ACTIVE }.reload(); println("RAT | Handel | ${w.motion().result}"); assertEquals(Council.START - 2_500, w.council.fund)
        val t = w.treaty(); val before = w.system(t.placeId).economy!!.stock
        val first = w.to(t.nextHour!!); assertEquals(1, first.treaty().kept); assertEquals("sechs Legierung gehen, neun Treibstoff kommen", before + Resources(0, -6, 9), first.system(t.placeId).economy!!.stock)
        assertEquals("gekündigt", TreatyEnd.TERMINATED, first.run(CouncilOrder.Settle(id(), first.playerId, t.id, TreatyMove.TERMINATE)).treaty().end)
        // An empty store three times in a row breaks it.
        var dry = first; repeat(3) { dry = dry.copy(systems = dry.systems.map { if (it.id == t.placeId) it.copy(economy = it.economy!!.copy(stock = Resources(0, 0, 50))) else it }).to(dry.treaty().nextHour!!) }
        assertEquals(TreatyEnd.BROKEN, dry.treaty().end); println("RAT | Handel | ${dry.treaty().result}")
        val over = w.to(t.untilHour!! + 1).reload(); assertEquals(TreatyEnd.EXPIRED, over.treaty().end); assertTrue(over.treaty().kept >= 4)
    }

    @Test fun aHopelessOfferIsRefusedAndACounterOfferCanBeAnswered() {
        val weak = start(LifePath.CITIZEN).standing(CouncilSeat.MEMBER, 0, 2).skilled(20)
        val refused = weak.offer(TreatyKind.TRUCE, cis, 0, 90).until(3) { !it.treaty().open }.reload(); println("RAT | Absage | ${refused.treaty().result}"); assertEquals(TreatyEnd.REFUSED, refused.treaty().end); assertEquals(Council.START, refused.council.fund)
        assertEquals("erst einmal Ruhe", Rejection.QUALIFICATIONS, CouncilDesk.pairs(refused, TreatyKind.TRUCE, cis).first().let { (a, b) -> refused.refuses(CouncilOrder.Offer(id(), refused.playerId, TreatyKind.TRUCE, cis, a.id, b.id, 30, 2_500)) })
        val fair = start(LifePath.CITIZEN).standing(CouncilSeat.MEMBER, 30, 3).skilled(50).offer(TreatyKind.TRADE, neutral, 0).until(3) { it.treaty().step != TreatyStep.OFFERED }
        println("RAT | Gegenangebot | ${fair.treaty()}"); assertEquals(TreatyStep.COUNTER, fair.treaty().step); assertEquals(CouncilDesk.Call.COUNTER, CouncilDesk.waiting(fair)!!.first)
        val taken = fair.run(CouncilOrder.Settle(id(), fair.playerId, fair.treaty().id, TreatyMove.ACCEPT)); assertEquals(1_000L, taken.treaty().gift); assertEquals(TreatyStep.RATIFYING, taken.treaty().step)
        val firm = fair.run(CouncilOrder.Settle(id(), fair.playerId, fair.treaty().id, TreatyMove.INSIST)).until(3) { it.treaty().step != TreatyStep.OFFERED }; assertTrue(firm.treaty().let { it.step == TreatyStep.RATIFYING && it.gift == 0L || it.end == TreatyEnd.REFUSED })
        assertEquals(TreatyEnd.WITHDRAWN, fair.run(CouncilOrder.Settle(id(), fair.playerId, fair.treaty().id, TreatyMove.WITHDRAW)).treaty().end)
    }

    @Test fun aTruceKeepsTheCommandsAwayAndAnAttackEndsIt() {
        val seated = start(LifePath.CITIZEN).standing(CouncilSeat.CHAIR, 90, 8).skilled(95)
        val (a, b) = CouncilDesk.pairs(seated, TreatyKind.TRUCE, cis).first()
        val t = Treaty(EntityId("treaty.run.1"), TreatyKind.TRUCE, cis, CouncilDesk.envoy(seated, cis)!!.id, a.id, b.id, 60, 0, seated.hour, TreatyStep.ACTIVE, fromHour = seated.hour, untilHour = seated.hour + 60 * 24, nextHour = seated.hour + 120)
        val w = seated.copy(council = seated.council.copy(treaties = listOf(t)))
        println("RAT | Waffenruhe | ${a.name}/${b.name} ${CouncilDesk.prospects(seated, t.copy(step = TreatyStep.OFFERED))}")
        var x = w; val end = w.hour + 59 * 24
        while (x.hour < end && x.treaty().open) { x = Simulation.advance(x, 12, false).world; assertTrue("kein Verband greift dort an", x.commands.none { it.campaign?.let { c -> (c.target == a.id || c.target == b.id) && c.kind in setOf(CampaignKind.OFFENSIVE, CampaignKind.BLOCKADE) } == true }) }
        assertTrue("die Ruhe tut den Welten gut", x.system(a.id).economy!!.security > a.economy!!.security)
        val battle = GroundOperation(EntityId("ground.run.9"), b.id, w.hour + 5, w.hour + 9, GroundOpPhase.entries.first(), w.player.factionId, cis, emptySet(), emptySet(), initialAttackerElements = 0, initialDefenderElements = 0)
        val broken = Simulation.advance(w.copy(hour = w.hour + 6, groundOperations = listOf(battle)), 1, false).world
        assertEquals(TreatyEnd.BROKEN, broken.treaty().end); assertEquals("die eigene Seite war es", 80, broken.council.influence)
    }

    /** Nobody asks for anything for a year: the committee works, the budget holds, nothing piles up. */
    @Test fun aYearWithoutThePlayer() {
        for (path in listOf(LifePath.CITIZEN, LifePath.CIS, LifePath.TRANSIT)) {
            var w = start(path); var stops = 0; val end = w.hour + 365 * 24
            while (w.hour < end) { w = Simulation.advance(w, 96, false).world; assertTrue(w.council.fund in 0..Council.CAP); if (CouncilDesk.waiting(w) != null) stops++ }
            SaveCodec.validate(w); println("RAT | Jahr | $path | ${w.council.motions.map { "${it.kind} ${it.end}" }} | Haushalt ${w.council.fund}")
            assertTrue("$path", w.council.motions.size in 2..18); assertEquals("wer nicht im Ausschuss sitzt, wird nicht gestört", 0, stops)
        }
    }
}

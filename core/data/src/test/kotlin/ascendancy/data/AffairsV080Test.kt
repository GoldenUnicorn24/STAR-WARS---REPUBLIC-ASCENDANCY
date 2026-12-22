package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The matters of 0.8.0 from the first word to the end: why they begin, what each choice really changes, and that nothing gets lost by loading. */
class AffairsV080Test {
    private var serial = 0
    private fun id() = EntityId("cmd.affair-${serial++}")
    private val she = Encounters.companion
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also(SaveCodec::validate)
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.refuses(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Refused)?.reason
    private fun WorldState.to(hour: Long): WorldState { var w = this; while (w.hour < hour) w = Simulation.advance(w, (hour - w.hour).coerceAtMost(96).toInt(), false).world; return w.also(SaveCodec::validate) }
    /** Runs until the condition holds, answering whatever a leading player would be asked on the way. */
    private fun WorldState.until(days: Int, done: (WorldState) -> Boolean): WorldState { var w = this; val end = hour + days * 24L
        while (!done(w) && w.hour < end) {
            w.staffTasks.firstOrNull { it.question != null }?.let { t -> w = w.run(StaffOrder.Answer(id(), w.playerId, t.id, if (StaffAnswer.SHORT in t.question!!.answers) StaffAnswer.SHORT else StaffAnswer.GO_ON)) }
            w = Simulation.advance(w, 6, false).world }
        assertTrue("nicht erreicht nach $days Tagen, Anliegen ${w.affairs}", done(w)); return w.also(SaveCodec::validate) }
    private fun start(path: LifePath): WorldState = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander()).let { w -> if (w.servicePlan.firstDay != null) w.run(ServiceOrder.CloseDay(id(), w.playerId)) else w }
    private fun WorldState.of(kind: AffairKind) = affairs.last { it.kind == kind }
    private fun WorldState.waiting(kind: AffairKind) = affairs.any { it.kind == kind && it.step == AffairStep.ASKED }
    private fun WorldState.choose(a: Affair, choice: AffairChoice) = run(AffairOrder.Choose(id(), playerId, a.id, choice))
    private fun WorldState.review(a: Affair, choice: AffairReview) = run(AffairOrder.Review(id(), playerId, a.id, choice))
    private fun WorldState.economy(place: EntityId) = system(place).economy!!
    private fun WorldState.trust(person: EntityId) = relationships.first { it.from == person && it.to == playerId || it.from == playerId && it.to == person }.trust
    private fun WorldState.assessment() = membershipsByPerson.getValue(playerId).maxBy { ranksById[it.rankId]?.level ?: 0 }.assessment

    // ---- A: Republic, leadership ------------------------------------------------------------------------------------

    @Test fun aGapInTheRepublicLeadsOverARealTaskToItsResult() {
        val w = start(LifePath.JEDI_GENERAL).until(40) { it.waiting(AffairKind.GAP) }
        val a = w.of(AffairKind.GAP); val before = w.economy(a.placeId)
        println("ANLIEGEN | A | Tag ${w.hour / 24} | ${a.reason} | ${AffairDesk.options(w, a).map { it.choice.label + (it.reason?.let { r -> " ($r)" } ?: "") }}")
        assertTrue("der Grund steht in der Welt: $a", before.security < 70 || before.shortage)
        assertTrue("die Person meldet sich selbst", w.chats.first { it.id == Chats.direct(a.personId) }.messages.last().let { it.author == a.personId && it.causeId == a.id })
        // Delegated, with a save in every phase.
        var d = w.reload().choose(a, AffairChoice.DELEGATE).reload()
        assertEquals("ein echter Stabsauftrag trägt es", d.of(AffairKind.GAP).linkId, d.staffTasks.single().id); assertEquals(a.personId, d.staffTasks.single().leaderId)
        assertEquals("nicht zweimal", Rejection.INVALID, d.refuses(AffairOrder.Choose(id(), d.playerId, a.id, AffairChoice.LEAD)))
        d = d.until(30) { it.staffTasks.single().phase == StaffPhase.DEBRIEF }
        assertTrue("erst die Nachbesprechung beendet es", d.of(AffairKind.GAP).open)
        d = d.run(StaffOrder.Debrief(id(), d.playerId, d.staffTasks.single().id, StaffFollowUp.PRAISE)).until(2) { !it.of(AffairKind.GAP).open }.reload()
        val done = d.of(AffairKind.GAP); println("ANLIEGEN | A | delegiert | ${done.outcome} | ${done.result}")
        assertEquals(d.staffTasks.single().report!!.outcome, done.outcome)
        if (done.outcome == StaffOutcome.SUCCESS) assertNotEquals("die Welt hat sich geändert", before, d.economy(a.placeId))
        // Refused: another end, not another sentence.
        val r = w.choose(a, AffairChoice.REFUSE)
        assertEquals((before.security - 2).coerceAtLeast(0), r.economy(a.placeId).security); assertEquals(w.assessment() - 1, r.assessment()); assertTrue(r.staffTasks.isEmpty()); assertFalse(r.of(AffairKind.GAP).open)
        // Led in person the player is asked on station, supplied first it costs time and goods.
        assertEquals(w.playerId, w.choose(a, AffairChoice.LEAD).staffTasks.single().leaderId)
        w.choose(a, AffairChoice.PREPARE).staffTasks.single().let { assertEquals(StaffPhase.PREPARING, it.phase); assertEquals(StaffApproach.SUPPLIED, it.approach) }
        // Unanswered it ends by itself and gets a little worse.
        val late = w.to(a.untilHour + 1); assertEquals("verstrichen", StaffOutcome.ABORTED, late.of(AffairKind.GAP).outcome); assertTrue("Frist" in late.of(AffairKind.GAP).result)
    }

    // ---- B: Jedi, apprentice ----------------------------------------------------------------------------------------

    private fun school(value: Int): WorldState {
        val draft = CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), CompanionRole.PADAWAN).let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }
        var w = OpeningScenario.create(draft.commander()).let { it.run(ServiceOrder.CloseDay(id(), it.playerId)) }.let { it.copy(people = it.people.map { p -> if (p.id == she) p.copy(skills = CharacterSkills(Skill.entries.associateWith { value })) else p }) }
        // The first way together lies behind the two.
        w = w.copy(servicePlan = w.servicePlan.copy(paths = w.servicePlan.paths.map { it.copy(step = PathStep.DONE) }))
        return w.until(30) { it.waiting(AffairKind.GOAL) }
    }

    @Test fun anApprenticeTriesAloneOrTogetherAndIsJudgedAfterwards() {
        val w = school(85); val a = w.of(AffairKind.GOAL)
        println("ANLIEGEN | B | Tag ${w.hour / 24} | ${a.reason}")
        fun file(x: WorldState) = x.peopleById.getValue(she)
        fun rank(x: WorldState) = x.membershipsByPerson.getValue(she).map { it.rankId to it.assessment }
        var alone = w.choose(a, AffairChoice.ALONE).reload().until(4) { it.of(AffairKind.GOAL).step == AffairStep.REVIEW }.reload()
        assertEquals(StaffOutcome.SUCCESS, alone.of(AffairKind.GOAL).outcome); assertTrue(file(alone).condition.experience > file(w).condition.experience)
        val told = alone.review(a, AffairReview.RECOMMEND)
        assertEquals("eine Empfehlung befördert niemanden", rank(alone).map { it.first }, rank(told).map { it.first }); assertTrue(rank(told).sumOf { it.second } > rank(alone).sumOf { it.second })
        assertFalse(told.of(AffairKind.GOAL).open); assertTrue("sie erinnert sich", file(told).memories.any { "Aufgabe" in it.note.orEmpty() })
        // The same task with too little skill fails, and a failure carries no recommendation.
        val weak = school(5).let { x -> x.choose(x.of(AffairKind.GOAL), AffairChoice.ALONE).until(4) { it.of(AffairKind.GOAL).step == AffairStep.REVIEW } }
        assertEquals(StaffOutcome.FAILED, weak.of(AffairKind.GOAL).outcome)
        assertEquals(Rejection.QUALIFICATIONS, weak.refuses(AffairOrder.Review(id(), weak.playerId, weak.of(AffairKind.GOAL).id, AffairReview.RECOMMEND)))
        // Together it is a real date of the service plan.
        val both = w.choose(a, AffairChoice.TOGETHER); val date = both.servicePlan.dates.first { it.id == both.of(AffairKind.GOAL).linkId }
        assertEquals(she, date.personId)
        val held = both.reload().until(8) { it.of(AffairKind.GOAL).step != AffairStep.RUNNING }
        println("ANLIEGEN | B | gemeinsam | ${date.kind.label} | ${held.of(AffairKind.GOAL).outcome} | ${held.of(AffairKind.GOAL).result}")
        assertEquals(AffairStep.REVIEW, held.of(AffairKind.GOAL).step)
        // Rest is a decision of its own.
        val calm = w.choose(a, AffairChoice.RECOVER).until(4) { !it.of(AffairKind.GOAL).open }
        assertTrue(file(calm).condition.stress <= file(w).condition.stress); assertTrue("Ruhe bringt weniger Erfahrung als die Aufgabe", file(calm).condition.experience < file(alone).condition.experience)
        // No second one before its time.
        val later = told.to(told.hour + 9 * 24); assertEquals(1, later.affairs.count { it.kind == AffairKind.GOAL })
    }

    // ---- C: Separatists ---------------------------------------------------------------------------------------------

    @Test fun aStalledDeliveryOfTheConfederacyIsBoughtSeizedOrGuarded() {
        val w = start(LifePath.CIS).until(40) { it.waiting(AffairKind.DEAL) }
        val a = w.of(AffairKind.DEAL); val before = w.economy(a.placeId); val alloy = w.account.balance.alloy; val credits = w.account.balance.credits
        println("ANLIEGEN | C | Tag ${w.hour / 24} | ${a.reason} | ${AffairDesk.options(w, a).map { it.choice.label + (it.reason?.let { r -> " ($r)" } ?: "") }}")
        assertEquals("ein System der eigenen Seite", w.player.factionId, w.system(a.placeId).controllerId); assertEquals(w.player.factionId, w.peopleById.getValue(a.personId).factionId)
        val bought = w.choose(a, AffairChoice.BUY)
        assertEquals(credits - 3_200, bought.account.balance.credits); assertEquals("noch nichts angekommen", alloy, bought.account.balance.alloy)
        val arrived = bought.reload().until(5) { !it.of(AffairKind.DEAL).open }
        assertTrue(arrived.ledger.any { it.sourceId == a.id && it.change.alloy == 80L }); assertEquals(before.security + 1, arrived.economy(a.placeId).security)
        if (AffairDesk.options(w, a).first { it.choice == AffairChoice.SEIZE }.reason == null) {
            val taken = w.choose(a, AffairChoice.SEIZE)
            assertTrue(taken.account.balance.alloy > alloy); assertEquals("was hier ankommt, fehlt dort", before.stock.alloy - (taken.account.balance.alloy - alloy), taken.economy(a.placeId).stock.alloy); assertEquals((before.security - 8).coerceAtLeast(0), taken.economy(a.placeId).security)
            val angry = taken.reload().until(6) { it.of(AffairKind.DEAL).step == AffairStep.REVIEW }
            val paid = angry.review(a, AffairReview.COMPENSATE); val hard = angry.review(a, AffairReview.STAND)
            assertEquals(8, paid.economy(a.placeId).security - hard.economy(a.placeId).security); assertTrue(paid.account.balance.credits < hard.account.balance.credits)
        }
        assertEquals("Auftrag nur mit Verband und Mandat", AffairDesk.options(w, a).first { it.choice == AffairChoice.GUARD }.reason == null, Simulation.dispatch(w, AffairOrder.Choose(id(), w.playerId, a.id, AffairChoice.GUARD)) is OrderResult.Applied)
    }

    // ---- D: civil ---------------------------------------------------------------------------------------------------

    @Test fun aCivilianHelpsByTravellingOrganisingOrPaying() {
        val w = start(LifePath.CITIZEN).until(60) { it.waiting(AffairKind.AID) }
        val a = w.of(AffairKind.AID); val before = w.economy(a.placeId)
        println("ANLIEGEN | D | Tag ${w.hour / 24} | ${w.peopleById[a.personId]?.name} | ${a.reason} | ${AffairDesk.options(w, a).map { it.choice.label + (it.reason?.let { r -> " ($r)" } ?: "") }}")
        assertTrue("kein militärisches Amt", w.responsibilities(w.playerId).none { it.military })
        if (AffairDesk.options(w, a).first { it.choice == AffairChoice.TRAVEL }.reason == null) {
            val away = w.choose(a, AffairChoice.TRAVEL).reload()
            assertTrue("eine echte Reise", away.travelling(away.playerId) || away.player.locationId == a.placeId)
            val there = away.until(20) { it.of(AffairKind.AID).step != AffairStep.RUNNING }
            assertEquals(AffairStep.REVIEW, there.of(AffairKind.AID).step); assertEquals(a.placeId, there.player.locationId)
            assertTrue(there.economy(a.placeId).infrastructure > before.infrastructure); assertTrue(there.trust(a.personId) > w.trust(a.personId))
            assertFalse(there.review(a, AffairReview.KEEP).of(AffairKind.AID).open)
        }
        val calls = w.choose(a, AffairChoice.ORGANISE).reload().until(6) { it.of(AffairKind.AID).step != AffairStep.RUNNING }
        println("ANLIEGEN | D | organisiert | ${calls.of(AffairKind.AID).outcome} | ${calls.of(AffairKind.AID).result}")
        if (AffairDesk.options(w, a).first { it.choice == AffairChoice.GIVE }.reason == null) { val gave = w.choose(a, AffairChoice.GIVE)
            assertEquals(200L, w.accounts.first { it.id == w.player.accountId }.balance.credits - gave.accounts.first { it.id == w.player.accountId }.balance.credits); assertFalse(gave.of(AffairKind.AID).open) }
        assertTrue(w.choose(a, AffairChoice.REFUSE).trust(a.personId) < w.trust(a.personId))
    }

    // ---- personal ---------------------------------------------------------------------------------------------------

    private fun friend(change: (Person) -> Person): WorldState {
        val f = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        val w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = f).commander()).let { if (it.servicePlan.firstDay != null) it.run(ServiceOrder.CloseDay(id(), it.playerId)) else it }
        // The staff would come first. This is about the private side.
        return w.copy(people = w.people.map { if (it.id == she) change(it.copy(locationId = w.player.locationId, aboard = null)) else it })
    }

    @Test fun aFriendWhoIsWornOutIsMetAnsweredOrPutOff() {
        var w = friend { it.copy(condition = it.condition.copy(stress = 95, morale = 20)) }
        w = w.until(20) { it.waiting(AffairKind.WORRY) || it.hour < 4 * 24 }.until(20) { it.waiting(AffairKind.WORRY) }
        val a = w.of(AffairKind.WORRY); assertEquals(she, a.personId); println("ANLIEGEN | P1 | Tag ${w.hour / 24} | ${a.reason}")
        fun stress(x: WorldState) = x.peopleById.getValue(she).condition.stress
        assertTrue(stress(w.choose(a, AffairChoice.WRITE)) < stress(w)); assertTrue(w.choose(a, AffairChoice.LATER).trust(she) < w.trust(she))
        val meet = AffairDesk.options(w, a).first { it.choice == AffairChoice.MEET }
        if (meet.reason == null) { val met = w.choose(a, AffairChoice.MEET); assertEquals(met.of(AffairKind.WORRY).linkId, met.rendezvous.single { it.personId == she }.id)
            val after = met.reload().until(5) { !it.of(AffairKind.WORRY).open }; assertEquals(StaffOutcome.SUCCESS, after.of(AffairKind.WORRY).outcome); assertTrue(stress(after) < stress(w)) } else println("ANLIEGEN | P1 | Treffen: ${meet.reason}")
    }

    @Test fun silenceForThreeWeeksIsNoticed() {
        val w = friend { it }.until(60) { it.waiting(AffairKind.DISTANCE) }
        val a = w.of(AffairKind.DISTANCE); println("ANLIEGEN | P2 | Tag ${w.hour / 24} | ${a.reason}")
        assertTrue(w.hour >= 21 * 24)
        assertTrue(w.choose(a, AffairChoice.HONEST).trust(a.personId) > w.trust(a.personId)); assertTrue(w.choose(a, AffairChoice.LATER).trust(a.personId) < w.trust(a.personId))
    }

    // ---- over time --------------------------------------------------------------------------------------------------

    @Test fun aYearBringsMattersInMeasureAndTheFileStaysSmall() {
        for (path in listOf(LifePath.COMMANDER, LifePath.CIS, LifePath.CITIZEN)) {
            var w = start(path); val seen = mutableMapOf<EntityId, Affair>(); val marks = mutableMapOf<Int, String>(); val begin = System.nanoTime()
            for (day in 1..365) {
                w = w.to(day * 24L); w.affairs.forEach { seen[it.id] = it }
                assertTrue(w.affairs.count { it.open } <= Affair.OPEN)
                w.affairs.firstOrNull { it.step == AffairStep.ASKED }?.let { a -> AffairDesk.options(w, a).filter { it.reason == null }.let { list -> w = w.choose(a, list[day % list.size].choice) } }
                w.affairs.firstOrNull { it.step == AffairStep.REVIEW }?.let { a -> AffairDesk.reviews(w, a).filter { it.second == null }.let { list -> w = w.review(a, list[day % list.size].first) } }
                w.staffTasks.firstOrNull { it.question != null }?.let { t -> w = w.run(StaffOrder.Answer(id(), w.playerId, t.id, t.question!!.answers.first())) }
                w.staffTasks.firstOrNull { StaffDesk.mayDebrief(w, it) }?.let { t -> w = w.run(StaffOrder.Debrief(id(), w.playerId, t.id, StaffFollowUp.entries[day % 3])) }
                if (day in setOf(7, 30, 90, 365)) marks[day] = "${seen.size} Anliegen, ${SaveCodec.encode(w).size / 1024} KB"
            }
            w = w.reload(); assertTrue(w.affairs.size <= Affair.KEPT + Affair.OPEN)
            println("MESSWERT | ANLIEGEN | $path | $marks | ${seen.values.groupingBy { it.kind.name }.eachCount()} | ${seen.values.groupingBy { it.outcome }.eachCount()} | ${(System.nanoTime() - begin) / 1_000_000} ms")
            assertTrue("$path: ${seen.size} in einem Jahr", seen.size in 6..120)
        }
    }
}

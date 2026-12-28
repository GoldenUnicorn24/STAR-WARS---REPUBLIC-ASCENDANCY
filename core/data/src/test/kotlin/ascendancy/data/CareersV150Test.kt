package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Careers played with orders only, never by editing the world: two weeks for every path, then one military and one civil life from the first day on. */
class CareersV150Test {
    private fun start(path: LifePath) = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
    private fun pilot(path: LifePath, lead: Boolean = true) = CampaignPilot(start(path), lead) { _, _ -> DutyAction.CAREFUL }.also { p -> if (p.w.servicePlan.firstDay != null) p.order(ServiceOrder.CloseDay(p.id(), p.w.playerId)) }
    private fun CampaignPilot.reload() { val x = SaveCodec.decode(SaveCodec.encode(w)).world; assertEquals(w, x); SaveCodec.validate(x); w = x }
    /** Something private: writes to the person the player knows best and accepts a date that is offered. */
    private fun CampaignPilot.privately() { val who = w.relationshipsByPerson[w.playerId].orEmpty().filter { it.to !in w.unmet && it.to !in w.captivity && w.peopleById[it.to] != null }.maxByOrNull { it.trust } ?: return; val chat = Chats.direct(who.to)
        order(SocietyOrder.Say(id(), w.playerId, chat, listOf("Wie war dein Tag?", "Hast du morgen Abend Zeit für mich?", "Was hast du heute noch vor?")[(w.hour / 24 % 3).toInt()]))
        w.chats.find { it.id == chat }?.messages?.lastOrNull { it.proposal?.state == ProposalState.OPEN && it.proposal?.kind == ProposalKind.MEETING }?.let { order(SocietyOrder.Decide(id(), w.playerId, chat, it.id, true)) } }

    @Test fun everyCareerForTwoWeeks() { for (path in LifePath.entries) { val p = pilot(path); val begun = p.w; assertTrue("$path hat einen nächsten Schritt", PlayerJourney.of(p.w).now.title.isNotBlank()); var slow = 0L; val steps = mutableSetOf<String>()
        for (day in 1..14) { val t = System.nanoTime(); while (p.w.hour < day * 24L) { p.w.service.active?.let { if (!it.phase.terminal) p.board(it) }; p.advance((day * 24L - p.w.hour).toInt()) }; slow = maxOf(slow, (System.nanoTime() - t) / 1_000_000)
            if (p.w.service.active == null && DutyDesk.current(p.w) != null) p.duty(DutyAction.ACCEPT); p.w.service.active?.let { d -> if (d.phase.terminal) p.duty(DutyAction.FILE) else if (!p.duty(DutyAction.STEP)) p.duty(DutyAction.CAREFUL) }
            p.privately(); steps += PlayerJourney.of(p.w).now.title; p.reload() }
        assertEquals("$path: jede Buchung ist belegt", begun.account.balance + p.w.ledger.fold(p.w.archivedLedger) { a, b -> a + b.change }, p.w.account.balance); assertTrue("$path: am Leben und im Dienst", p.w.appointmentsByPerson[p.w.playerId].orEmpty().isNotEmpty() || p.w.playerId in p.w.captivity)
        println("MESSWERT | LAUFBAHN | $path | 14 Tage, 14-mal gespeichert und geladen | Dienste ${p.w.service.serial} | Nachrichten ${p.w.chats.sumOf { it.messages.size }} | Schritte $steps | langsamster Tag $slow ms") } }

    @Test fun fromTheWatchToTheOwnCommand() { val p = pilot(LifePath.WATCH); val steps = mutableListOf<String>(); fun note(s: String) { steps += "Tag ${p.w.hour / 24}: $s"; println("MESSWERT | LAUFBAHN | WATCH | ${steps.last()}") }
        note("Beginn als ${p.w.appointmentsByPerson.getValue(p.w.playerId).mapNotNull { p.w.positionsById[it.positionId]?.name }}")
        var guard = 0; while (StaffDesk.fleets(p.w).isEmpty() && guard++ < 160) { p.play(); if (guard % 5 == 0) { p.privately(); p.reload() }
            ServiceReview.all(p.w).firstOrNull { it.reason == null }?.let { r -> if (p.order(SocietyOrder.Review(p.id(), p.w.playerId, r.position.id))) note("Beförderung: ${r.position.name}") }
            SuccessionDesk.chances(p.w).firstOrNull { it.open }?.let { c -> if (p.w.succession == null || p.w.succession!!.won != null) if (p.order(SuccessionOrder.Stand(p.id(), p.w.playerId, c.post.id, Pledge.CONTINUITY))) note("Bewerbung: ${c.post.name}") } }
        note("Dienste ${p.w.service.serial}, davon gelungen ${p.w.service.successes}, eigene Verbände ${StaffDesk.fleets(p.w).map { it.name }}"); ServiceReview.all(p.w).forEach { r -> note("offen: ${r.position.name} ${ServiceReview.needs(p.w, r).filter { !it.met }}") }; SuccessionDesk.chances(p.w).forEach { c -> note("Leitung ${c.post.name}: ${c.needs.filter { !it.met }}") }
        assertTrue("eigener Verband", StaffDesk.fleets(p.w).isNotEmpty()); command(p, ::note) }

    /** The own unit: a staff, an exercise, an operation of two stages, home again, repair, and an evening off duty. */
    private fun command(p: CampaignPilot, note: (String) -> Unit) { val me = p.w.playerId; val f = StaffDesk.fleets(p.w).first().id
        if (p.w.service.active != null) while (p.w.service.active != null) { if (p.w.service.active!!.phase.terminal) p.duty(DutyAction.FILE) else p.playAccepted() }
        for (post in OfficePost.entries) OfficeDesk.candidates(p.w, post).firstOrNull()?.let { p.order(LegacyOrder.Appoint(p.id(), me, post, it.id)) }; note("Stab besetzt: ${p.w.legacy.office.size} Posten"); assertTrue(p.w.legacy.office.size >= 3)
        fun ready() { repeat(40) { if (p.w.fleet(f).voyage == null && p.w.warships(f).isNotEmpty() && p.w.warships(f).all { it.canJump && it.condition >= 70 && !p.w.inRepair(it) }) return; for (s in p.w.shipsByFleet[f].orEmpty()) if (!p.w.inRepair(s)) { p.w.shipyards.firstOrNull { y -> y.systemId == p.w.fleet(f).systemId && y.factionId == p.w.fleet(f).factionId }?.let { y -> p.order(Maintain(p.id(), me, s.id, y.id)) }; if (s.systems.supply < 80 || s.systems.fuel < 80) p.order(Maintain(p.id(), me, s.id)) }; p.advance(24) } }
        ready(); assertTrue(p.last, p.order(LegacyOrder.Drill(p.id(), me, f, DrillKind.DUEL, DrillLevel.BASIC))); p.advance(24); p.reload(); note("Übung: ${p.w.legacy.drills.last().lesson}")
        var plan: LegacyOrder.PlanSequence? = null
        val near = p.w.systems.filter { it.controllerId == p.w.fleet(f).factionId && it.id != p.w.fleet(f).systemId }.mapNotNull { s -> StaffDesk.outlook(p.w, StaffTaskKind.PATROL, f, s.id, me, StaffApproach.SUPPLIED)?.let { s to it.total } }.sortedBy { it.second }.map { it.first }
        for (a in near.take(6)) { for (b in near.take(6)) if (a != b && plan == null) { val x = LegacyOrder.PlanSequence(p.id(), me, "Sicherung des Korridors", f, me, listOf(SequenceStage(StaffTaskKind.PATROL, a.id), SequenceStage(StaffTaskKind.ESCORT, b.id)), p.w.hour + 6); if (LegacyDesk.block(p.w, x) == null) plan = x } }
        assertNotNull("ein Einsatz in zwei Stufen lässt sich planen", plan); if (TravelRules.board(p.w, me, f) == null) p.order(SocietyOrder.Board(p.id(), me, f)); assertTrue(p.last, p.order(plan!!)); var days = 0
        while (p.w.legacy.sequences.last().open && days++ < 60) { p.advance(24); p.reload(); p.w.staffTasks.firstOrNull { it.running && it.question != null }?.let { t -> p.order(StaffOrder.Answer(p.id(), me, t.id, t.question!!.answers.first { it != StaffAnswer.WITHDRAW })) }; if (p.w.legacy.sequences.last().state == SequenceState.HALTED) p.order(LegacyOrder.SteerSequence(p.id(), me, p.w.legacy.sequences.last().id, SequenceStep.STOP)) }
        val s = p.w.legacy.sequences.last(); note("Einsatzfolge ${s.name}: ${s.state}, ${s.stages.map { "${it.kind.label} ${it.outcome}" }}"); assertTrue("${s.state} ${s.reason}", !s.open && s.stages.first().outcome != null)
        ready(); note("Verband bereit: Zustand ${p.w.warships(f).map { it.condition }}"); assertTrue(p.w.warships(f).all { it.canJump })
        // An evening with somebody, agreed on in a conversation or as a date in the service plan.
        var tries = 0; while (p.w.rendezvous.isEmpty() && tries++ < 30) { p.privately(); if (p.w.rendezvous.isEmpty()) p.advance(24) }
        val date = p.w.rendezvous.minByOrNull { it.hour }; assertNotNull("eine Verabredung", date); val known = p.w.chats.flatMap { it.messages }.map { it.id }.toSet(); val shared = p.w.player.memories.size
        while (p.w.hour < date!!.hour + 3) p.advance((date.hour + 3 - p.w.hour).toInt()); p.reload(); assertTrue("der Abend ist vorbei", p.w.rendezvous.none { it.id == date.id }); assertTrue("er hinterlässt eine Spur", p.w.player.memories.size > shared || p.w.chats.flatMap { it.messages }.any { it.id !in known })
        note("Privates Treffen: ${date.what} mit ${p.w.peopleById.getValue(date.personId).name}") }

    @Test fun aCivilLifeOverTwelveWeeks() { val p = pilot(LifePath.DELEGATE, false); val me = p.w.playerId; val did = mutableMapOf<String, Int>(); fun did(what: String) { did.merge(what, 1, Int::plus) }; var weeks = 0; var opened = -1L; val dice = kotlin.random.Random(8)
        while (p.w.hour < 84 * 24) { val before = p.w.service.serial; p.play(); if (p.w.service.serial > before) did("Dienst"); p.privately(); did("Gespräch")
            if (PortfolioDesk.block(p.w) == null && p.w.legacy.portfolio == null) { val region = PortfolioDesk.regions(p.w).maxBy { r -> p.w.systems.count { it.region == r && it.controllerId == p.w.player.factionId } }; if (p.order(LegacyOrder.TakePortfolio(p.id(), me, Ressort.TRADE, region))) opened = p.w.hour / 24 }
            p.w.legacy.portfolio?.let { q -> val ways = PortfolioDesk.kinds(q).flatMap { k -> PortfolioDesk.places(p.w, q).flatMap { s -> (if (k == ProjectKind.ACCESS) PortfolioDesk.partners(p.w, s.id).map { it.id } else listOf(null)).map { Triple(k, s.id, it) } } }.filter { PortfolioDesk.block(p.w, it.first, it.second, it.third) == null }
                if (ways.isNotEmpty()) ways[dice.nextInt(ways.size)].let { (k, s, o) -> if (p.order(LegacyOrder.StartProject(p.id(), me, k, s, o))) did("Vorhaben ${k.name}") } }
            RegionDesk.current(p.w)?.let { c -> RegionDesk.options(p.w, c).firstOrNull { RegionDesk.block(p.w, c.id, it.key) == null }?.let { if (p.order(LegacyOrder.Choose(p.id(), me, c.id, it.key))) did("Kette") } }
            if (HomeDesk.block(p.w, HomeKind.ROOM) == null && p.w.home.residence == null && p.order(HomeOrder.Move(p.id(), me, HomeKind.ROOM))) did("Wohnung")
            if (p.w.hour / 168 > weeks) { weeks = (p.w.hour / 168).toInt(); p.reload() } }
        println("MESSWERT | LAUFBAHN | DELEGATE zivil | ${p.w.hour / 24} Tage | Ressort ab Tag $opened | $did"); assertTrue("$did", did.size >= 5 && opened >= 0); assertTrue(StaffDesk.fleets(p.w).isEmpty()) }
}

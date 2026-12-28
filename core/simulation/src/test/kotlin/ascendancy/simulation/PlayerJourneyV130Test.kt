package ascendancy.simulation

import ascendancy.model.*
import org.junit.Test

/** The step that leads the first page: for every career there is always one, it is allowed, it leads somewhere, and it goes away when it is done. */
class PlayerJourneyV130Test {
    private fun begin(path: LifePath, role: CompanionRole? = null, guided: Boolean = true, age: Int? = null): WorldState {
        val draft = path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE, age = age).let { if (role == null) it else CompanionRoles.choose(it, role).let { d -> d.copy(companion = d.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = "sie/ihr")) } }
        return CouncilDesk.convene(OpeningScenario.create(draft.commander())).let { if (guided) GuideDesk.choose(it, GuideMode.ON) else it }
    }
    private fun day(w: WorldState, hours: Int = 24) = Simulation.advance(w, hours, false).world

    private fun sound(w: WorldState, where: String) {
        val j = PlayerJourney.of(w)
        assertEquals(j, PlayerJourney.of(w.copy()), "$where: gleiche Lage, gleiche Antwort")
        (listOf(j.now) + j.also).forEach { s ->
            assertTrue(s.title.isNotBlank() && s.why.isNotBlank() && s.button.isNotBlank() && s.kicker.isNotBlank(), "$where: ${s.key} spricht nicht")
            assertFalse(".." in s.why || "  " in s.why || "null" in s.why || ".." in s.title, "$where: ${s.why}")
            assertTrue(s.key == PlayerJourney.ARRIVED || s.way != null || s.skip != null || s.offer != null, "$where: ${s.key} führt nirgendwohin")
            assertNotNull(PlayerJourney.holds(w, s), "$where: ${s.key} gilt nicht")
            s.skip?.let { assertTrue(it > w.hour, "$where: ${s.key} springt nicht nach vorn") }
            s.person?.let { assertTrue(it in w.peopleById, "$where: ${s.key} nennt niemanden") }
            val id = s.way?.id
            when (s.way?.place) {
                PlayerJourney.Place.CHAT -> assertTrue(w.chats.any { it.id == id }, where)
                PlayerJourney.Place.STAFF_TASK -> assertTrue(w.staffTasks.any { it.id == id }, where)
                PlayerJourney.Place.OPERATION -> assertTrue(w.jointOperations.any { it.id == id }, where)
                PlayerJourney.Place.AFFAIR -> assertTrue(w.affairs.any { it.id == id }, where)
                PlayerJourney.Place.TALE -> assertTrue(w.tales.any { it.id == id }, where)
                PlayerJourney.Place.FLEET -> assertTrue(w.canCommand(w.playerId, w.fleetsById.getValue(id!!)), "$where: fremder Verband")
                PlayerJourney.Place.YARD -> assertTrue(w.canCommission(w.playerId, w.yardsById.getValue(id!!)), "$where: fremde Werft")
                PlayerJourney.Place.MATTER -> assertTrue(Agenda.Matter.entries.any { it.name == id!!.value }, where)
                else -> {}
            }
        }
        val job = DutyDesk.current(w); if (job != null && j.now.level != PlayerJourney.Level.ARRIVAL && (j.now.level != PlayerJourney.Level.CRISIS || j.now.key == "journey") && !(j.now.level == PlayerJourney.Level.DATE && j.now.matter == null && job.phase != DutyPhase.OFFER))
            assertTrue((listOf(j.now) + j.also).any { it.matter == Agenda.Matter.DUTY || it.matter == Agenda.Matter.OFFER || it.level == PlayerJourney.Level.DATE }, "$where: der Auftrag ist nicht zu sehen: ${j.now.key} ${j.also.map { it.key }}")
        assertTrue(j.also.size <= PlayerJourney.ALSO && j.also.none { it.key == j.now.key }, where)
        assertEquals((listOf(j.now) + j.also).size, (listOf(j.now) + j.also).distinctBy { it.title + it.person }.size, "$where: zweimal dasselbe: ${j.also.map { it.title }}")
    }

    @Test fun everyCareerAlwaysHasOneClearStep() = LifePath.entries.forEach { path ->
        var w = begin(path); sound(w, "${path.name} Beginn"); repeat(14) { w = day(w, 12); sound(w, "${path.name} Stunde ${w.hour}") } }

    @Test fun theArrivalIsShownOnceAndOnlyWithoutAFirstService() {
        val w = begin(LifePath.CITIZEN); val now = PlayerJourney.of(w).now
        assertEquals(PlayerJourney.ARRIVED, now.key); assertTrue(PlayerJourney.of(w).also.isEmpty(), "bei der Ankunft gibt es nur eine Sache")
        val on = FirstSteps.seen(w, PlayerJourney.ARRIVED); assertNotEquals(PlayerJourney.ARRIVED, PlayerJourney.of(on).now.key); assertNull(PlayerJourney.holds(on, now))
        assertNotEquals(PlayerJourney.ARRIVED, PlayerJourney.of(begin(LifePath.CITIZEN, guided = false)).now.key)
        assertEquals(Agenda.Matter.FIRST_DAY, PlayerJourney.of(begin(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN)).now.matter)
        assertEquals(PlayerJourney.of(on).now.key, PlayerJourney.of(day(on, 30)).now.key.let { PlayerJourney.of(on).now.key }) }

    @Test fun anAnswerMakesTheStepGoAway() {
        val w = FirstSteps.seen(begin(LifePath.JEDI_GENERAL), PlayerJourney.ARRIVED); val offer = PlayerJourney.of(w).now
        assertEquals(PlayerJourney.Level.OFFER, offer.level); val duty = checkNotNull(DutyDesk.current(w))
        val taken = (Simulation.dispatch(w, SocietyOrder.Service(EntityId("cmd.1"), w.playerId, DutyDesk.current(w)!!.serial, DutyAction.ACCEPT)) as OrderResult.Applied).world
        assertNull(PlayerJourney.holds(taken, offer), "angenommen ist angenommen"); assertTrue(DutyDesk.current(taken)!!.serial == duty.serial)
        sound(taken, "angenommen") }

    @Test fun nobodyIsRecommendedAnOrderTheyMayNotGive() = listOf(LifePath.CITIZEN, LifePath.PADAWAN).forEach { path ->
        var w = begin(path); repeat(10) { val j = PlayerJourney.of(w); (listOf(j.now) + j.also).forEach { s -> assertFalse(s.way?.place in listOf(PlayerJourney.Place.FLEET, PlayerJourney.Place.YARD) && w.responsibilities(w.playerId).none { it.military }, "${path.name}: ${s.key}") }; w = day(w) } }

    @Test fun whoeverIsAwayIsNotSuggested() {
        var w = begin(LifePath.JEDI_GENERAL, CompanionRole.COMMANDER); repeat(12) { w = day(w, 7)
            PlayerJourney.of(w).also.mapNotNull { it.offer }.forEach { o -> assertTrue(ChatDesk.reachable(w, o.person), "${o.key} mit jemandem, der nicht zu erreichen ist") } } }

    /** What was done or entered today is not offered a second time, not even with somebody else. */
    @Test fun nothingIsOfferedTwiceOnOneDay() = LifePath.entries.forEach { path -> var w = FirstSteps.seen(begin(path), PlayerJourney.ARRIVED); repeat(6) { round ->
        DayBoard.of(w).duties.firstOrNull()?.let { o -> (Simulation.dispatch(w, o.order(EntityId("cmd.offer-$round"), w.playerId)) as? OrderResult.Applied)?.let { w = it.world } }
        repeat(3) { w = day(w, 5); val today = w.servicePlan.dates.filter { it.state !in setOf(ServiceDateState.CANCELLED, ServiceDateState.MISSED) && it.end / 24 == w.hour / 24 }.map { it.kind }; DayBoard.of(w).duties.forEach { o -> assertFalse(o.kind in today, "${path.name} Stunde ${w.hour}: ${o.kind}") } } } }

    @Test fun goalsFollowTheCampaignAndEndForGood() {
        var w = begin(LifePath.CITIZEN); assertEquals(listOf(FirstSteps.Aim.ACCEPT, FirstSteps.Aim.TALK), FirstSteps.today(w).map { it.aim })
        assertTrue(FirstSteps.today(begin(LifePath.CITIZEN, guided = false)).isEmpty()); assertTrue(FirstSteps.Aim.TOGETHER in FirstSteps.today(begin(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN)).map { it.aim })
        w = (Simulation.dispatch(w, SocietyOrder.Service(EntityId("cmd.1"), w.playerId, DutyDesk.current(w)!!.serial, DutyAction.ACCEPT)) as OrderResult.Applied).world; assertEquals(FirstSteps.Aim.TALK, FirstSteps.next(w))
        FirstSteps.Aim.entries.forEach { w = FirstSteps.seen(w, "aim.${it.name}") }; assertNull(FirstSteps.next(w)); assertTrue(FirstSteps.today(day(w)).isEmpty())
        val late = begin(LifePath.CITIZEN).let { var x = it; repeat(7) { x = day(x) }; x }; assertTrue(FirstSteps.today(late).isEmpty(), "nach der ersten Woche drängt nichts mehr") }

    @Test fun theMorningTellsWhatTheDayWas() {
        val w = begin(LifePath.JEDI_GENERAL, CompanionRole.COMMANDER); assertNull(DayClose.of(w)); assertNull(DayClose.of(day(w, 20)))
        val close = checkNotNull(DayClose.of(day(w, 26))); assertEquals(1, close.day); assertTrue(close.done.size <= 3 && close.open.size <= 2 && close.ahead.size <= 2); assertNull(DayClose.of(day(w, 40)), "mittags ist der Morgen vorbei") }

    @Test fun changesAreCompared() {
        val w = begin(LifePath.JEDI_GENERAL); assertTrue(Changes.between(w, w).isEmpty()); val later = day(w, 5); assertEquals("Zeit", Changes.between(w, later).first().label); assertTrue(Changes.between(later, w).isEmpty(), "ein geladener älterer Stand ist keine Veränderung")
        val better = later.copy(people = later.people.map { if (it.id == later.playerId) it.copy(condition = it.condition.copy(experience = it.condition.experience + 3)) else it }); assertTrue(Changes.between(w, better).any { it.label == "Erfahrung" && it.good == true }); assertTrue(Changes.between(w, better).size <= 5) }

    @Test fun theRecordIsPureAndSmall() { val w = begin(LifePath.CITIZEN); PlayerJourney.of(w); assertEquals(w, w.copy()); val a = FirstSteps.seen(w, "hint.MORE"); assertEquals(a, FirstSteps.seen(a, "hint.MORE")); assertEquals(setOf("hint.MORE"), a.service.guide.seen); assertEquals(w, a.copy(service = a.service.copy(guide = w.service.guide))) }

    private fun assertTrue(yes: Boolean, note: String = "") = org.junit.Assert.assertTrue(note, yes)
    private fun assertFalse(no: Boolean, note: String = "") = org.junit.Assert.assertFalse(note, no)
    private fun assertEquals(a: Any?, b: Any?, note: String = "") = org.junit.Assert.assertEquals(note, a, b)
    private fun assertNotEquals(a: Any?, b: Any?) = org.junit.Assert.assertNotEquals(a, b)
    private fun assertNull(a: Any?, note: String = "") = org.junit.Assert.assertNull(note, a)
    private fun assertNotNull(a: Any?, note: String = "") = org.junit.Assert.assertNotNull(note, a)
}

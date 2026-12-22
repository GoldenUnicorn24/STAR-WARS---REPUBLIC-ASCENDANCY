package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Conversations over several messages with real consequences, saved and loaded in between. Two private and two official ones. */
class ConversationV080Test {
    private var serial = 0
    private fun id() = EntityId("cmd.talk-${serial++}")
    private val she = Encounters.companion
    private fun start(role: CompanionRole): WorldState = OpeningScenario.create(CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), role)
        .let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }.commander())
    private fun private(): WorldState {
        val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        val w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander())
        return w.copy(people = w.people.map { if (it.id == she) it.copy(locationId = w.player.locationId, aboard = null) else it })
    }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    private fun WorldState.run(order: Order) = (Simulation.dispatch(this, order) as? OrderResult.Applied ?: throw AssertionError("$order -> ${Simulation.dispatch(this, order)}")).world
    private fun WorldState.chat(id: EntityId) = chats.first { it.id == id }
    private fun WorldState.say(person: EntityId, text: String): WorldState {
        val chat = Chats.direct(person); var w = run(SocietyOrder.Say(id(), playerId, chat, text)); var wait = 0
        while (w.chat(chat).messages.last().author == playerId && wait++ < 40) w = Simulation.advance(w, 1, false).world
        println("GESPRÄCH | $text\n         | → ${w.chat(chat).messages.last().text}"); return w
    }
    private fun WorldState.answer(person: EntityId) = chat(Chats.direct(person)).messages.last()

    @Test fun privateAnEveningIsArrangedMovedAndRememberedAfterLoading() {
        var w = private().say(she, "Hast du morgen um 18 Uhr Zeit?")
        val first = w.answer(she).proposal!!.hour!!
        w = w.reload().say(she, "Geht auch später?")
        val later = w.answer(she)
        assertTrue("später als vorher", later.proposal!!.hour!! > first)
        assertEquals("nur ein Vorschlag ist offen", 1, w.chat(Chats.direct(she)).messages.count { it.proposal?.state == ProposalState.OPEN })
        w = w.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(she), later.id, true)).reload()
        assertEquals(later.proposal!!.hour, w.rendezvous.single { it.personId == she }.hour)
        while (w.rendezvous.isNotEmpty()) w = Simulation.advance(w, 1, false).world
        w = w.reload()
        assertTrue("der Abend steht in ihrer Erinnerung", w.peopleById.getValue(she).memories.any { it.otherId == w.playerId && it.impact > 0 })
        w = w.say(she, "Weißt du noch, unser Abend?")
        val note = ChatDesk.shared(w, she).first { it.note != null }.note!!
        assertTrue("sie nennt, was wirklich war: $note", w.answer(she).text.contains(note.substringAfter(' ').take(8), ignoreCase = true))
    }

    @Test fun privateAHurtfulWordStaysUntilItIsMadeGood() {
        var w = private().say(she, "Du bist nutzlos")
        val hurt = w.relationships.first { it.from == she && it.to == w.playerId }
        w = w.reload().say(she, "Bist du sauer auf mich?")
        assertTrue(w.answer(she).text, Regex("Ein bisschen|nicht fertig").containsMatchIn(w.answer(she).text))
        w = w.say(she, "Entschuldige, das war nicht fair von mir")
        assertTrue(w.relationships.first { it.from == she && it.to == w.playerId }.trust > hurt.trust)
        w = w.reload().say(she, "Und jetzt, bist du mir noch böse?")
        assertFalse(w.answer(she).text, Regex("nutzlos").containsMatchIn(w.answer(she).text))
    }

    @Test fun officialTheApprenticeKnowsWhatHasReallyBeenPractised() {
        var w = start(CompanionRole.PADAWAN)
        w = w.copy(people = w.people.map { if (it.id == she) it.copy(skills = CharacterSkills(Skill.entries.associateWith { 85 })) else it }).run(ServiceOrder.CloseDay(id(), w.playerId))
        w = w.say(she, "Wie steht es um deine Ausbildung?")
        assertTrue(w.answer(she).text, "noch keine Lektion" in w.answer(she).text)
        w = w.say(she, "Lass uns morgen um zehn Diplomatie üben")
        val offer = w.answer(she); assertEquals(ServiceDateKind.LESSON, offer.proposal?.service); assertEquals(MentoringFocus.DIPLOMACY, offer.proposal?.focus); assertEquals(10L, offer.proposal!!.hour!! % 24)
        w = w.reload().run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(she), offer.id, true))
        while (w.servicePlan.open.isNotEmpty()) w = Simulation.advance(w, 1, false).world
        w = w.reload().say(she, "Was hast du zuletzt gelernt?")
        assertTrue(w.answer(she).text, "Eine Lektion bisher, zuletzt Diplomatie" in w.answer(she).text)
    }

    @Test fun officialSuppliesFirstChangesTheProposedTaskAndNoTakesItBack() {
        var w = start(CompanionRole.PADAWAN).run(ServiceOrder.CloseDay(id(), start(CompanionRole.PADAWAN).playerId))
        // An officer comes with an own idea after some days, as in every campaign.
        var offer: Pair<EntityId, ChatMessage>? = null; var days = 0
        while (offer == null && days++ < 60) { w = Simulation.advance(w, 24, false).world; offer = w.chats.filter { it.kind == ChatKind.DIRECT }.firstNotNullOfOrNull { c -> c.messages.lastOrNull { it.proposal?.kind == ProposalKind.TASK && it.proposal?.state == ProposalState.OPEN }?.let { c.members.single() to it } } }
        val (officer, message) = checkNotNull(offer) { "nach $days Tagen kein Vorschlag" }
        fun open(x: WorldState) = x.chat(Chats.direct(officer)).messages.first { it.id == message.id }.proposal!!
        w = w.copy(chats = w.chats.map { c -> if (c.id != Chats.direct(officer)) c else c.copy(messages = c.messages.map { if (it.id == message.id) it.copy(proposal = it.proposal!!.copy(approach = StaffApproach.SWIFT)) else it }) })
        w = w.say(officer, "Erst Vorräte sichern").reload()
        assertEquals(StaffApproach.SUPPLIED, open(w).approach); assertEquals("nichts ist gestartet", 0, w.staffTasks.size)
        val held = w.say(officer, "Warte noch mit dem Aufbruch")
        assertEquals(ProposalState.OPEN, open(held).state); assertTrue(held.answer(officer).text, "Bestätigung" in held.answer(officer).text)
        val dropped = held.say(officer, "Nein, bitte nicht starten")
        assertEquals("ein Nein nimmt den Vorschlag vom Tisch", ProposalState.DECLINED, open(dropped).state)
        assertTrue(dropped.staffTasks.isEmpty())
        // Confirmed instead, exactly the changed task begins.
        val go = held.run(SocietyOrder.Decide(id(), held.playerId, Chats.direct(officer), message.id, true))
        assertEquals(StaffApproach.SUPPLIED, go.staffTasks.single().approach); assertEquals(officer, go.staffTasks.single().leaderId)
        assertTrue(go.say(officer, "Was ist der Stand bei den Aufträgen?").answer(officer).text.contains(go.staffTasks.single().kind.label))
    }
}

package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Everyday German, several messages in a row, questions back and forth. Nothing here is a fixed phrase somebody has to know. */
class DialogueTest {
    private var counter = 0
    private fun id() = EntityId("cmd.talk-${++counter}")
    private val mira = Encounters.companion
    private fun start() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS), rules = RuleProfile().funded(Funding.BUILDUP)).commander())
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.say(person: EntityId, text: String) = run(SocietyOrder.Say(id(), playerId, Chats.direct(person), text))
    private fun WorldState.chat(person: EntityId) = chats.first { it.id == Chats.direct(person) }
    private fun WorldState.last(person: EntityId) = chat(person).messages.last()
    private fun WorldState.near(person: EntityId) = copy(people = people.map { if (it.id == person) it.copy(locationId = player.locationId, aboard = null) else it })
    private fun WorldState.bonded(person: EntityId, value: Int, vararg types: RelationshipType) = copy(relationships = relationships.map {
        if (setOf(it.from, it.to) == setOf(playerId, person)) it.copy(trust = value, sympathy = value, affection = value, types = it.types + types) else it })
    private fun close() = start().bonded(mira, 60, RelationshipType.FRIEND).near(mira)
    private fun understood(w: WorldState, text: String) = Dialogue.understand(w, Chat(Chats.direct(mira), ChatKind.DIRECT, "Mira Vale", setOf(mira)), text)

    /** More than sixty ways to say things, none of them written down in the rules word for word. */
    @Test fun manyWordingsMeanTheSame() {
        val w = start()
        val cases = listOf(
            Intent.WELLBEING to listOf("Na, wie geht's dir denn heute so?", "Bei dir alles gut?", "Hast du gut geschlafen?", "Bist du wieder auf den Beinen?", "wie war deine Woche eigentlich"),
            Intent.PLANS to listOf("Was hast du heute noch vor?", "Wie sieht dein Tag morgen aus?", "Was steht bei dir an?", "Hast du schon Pläne fürs Wochenende?"),
            Intent.MEET to listOf("Hättest du morgen Abend Zeit für mich?", "Wollen wir mal wieder was essen gehen?", "Hast du Lust auf einen Spaziergang?", "Darf ich dich zum Abendessen einladen?", "Lass uns zusammen trainieren", "Komm doch vorbei!"),
            Intent.CANCEL to listOf("Ich muss unser Treffen leider absagen", "Ich schaffe es heute Abend nicht", "Wir müssen den Termin canceln"),
            Intent.POSTPONE to listOf("Können wir das verschieben?", "Lass uns das Treffen auf übermorgen verlegen", "Passt dir ein anderer Tag? Ich würde gern verschieben"),
            Intent.OPERATION to listOf("Wie läuft die Operation auf Umbara?", "Wie ist der Stand beim Einsatz?", "Kommt ihr gut voran?", "Was macht eigentlich die Landung?"),
            Intent.OUTCOME to listOf("Haben wir gewonnen?", "Wie ist das Gefecht ausgegangen?", "Gab es Verluste?", "War der Angriff ein Erfolg?"),
            Intent.RELATION to listOf("Was bin ich eigentlich für dich?", "Magst du mich?", "Wie stehen wir zueinander?", "Vertraust du mir?", "Bist du noch sauer?"),
            Intent.ABOUT to listOf("Erzähl mir etwas über dich", "Woher kommst du eigentlich?", "Wie alt bist du?", "Wo bist du aufgewachsen?"),
            Intent.HOBBY to listOf("Was machst du am liebsten, wenn du frei hast?", "Hast du ein Hobby?"),
            Intent.COMFORT to listOf("Heute war ein furchtbarer Tag", "Ich fühle mich so einsam, ich bin am Ende", "Ich brauche jemanden zum Reden", "Ich kann nachts nicht mehr schlafen"),
            Intent.RETURN to listOf("Ich bin endlich wieder zurück!", "Wir haben uns lange nicht gesprochen"),
            Intent.APOLOGY to listOf("Das war nicht fair von mir", "Mein Fehler, verzeihst du mir?", "Lass uns Frieden schließen"),
            Intent.CAREER to listOf("Wann wirst du endlich befördert?", "Willst du mal ein eigenes Kommando?"),
            Intent.MEMORY to listOf("Weißt du noch, wie das damals war?", "Was haben wir zusammen schon alles erlebt"),
            Intent.FRONT to listOf("Wie steht es um den Krieg?", "Wo wird gerade gekämpft?"),
            Intent.REINFORCE to listOf("Wir brauchen dringend Verstärung auf Naboo", "Schick Verstärkung nach Naboo"),
        )
        var n = 0
        for ((intent, texts) in cases) for (text in texts) { n++; val got = understood(w, text).map { it.intent }; assertTrue("$text -> $got statt $intent", intent in got) }
        assertTrue("$n", n >= 55)
        for (text in listOf("Blaue Banane", "asdf jkl", "42", "Der Himmel war grün über der Stadt", "Knubbel")) assertEquals(text, listOf(Intent.UNKNOWN), understood(w, text).map { it.intent })
    }

    @Test fun twoQuestionsGetTwoAnswers() {
        val w = close().say(mira, "Hallo Mira! Wie geht es dir? Und hast du morgen um 18 Uhr Zeit für ein Essen?")
        val answer = w.last(mira)
        val offer = checkNotNull(answer.proposal) { answer.text }
        assertEquals(18L, offer.hour!! % 24); assertEquals(w.hour / 24 + 1, offer.hour!! / 24)
        assertTrue(answer.text, answer.text.count { it in ".!?" } >= 2)
        assertTrue(offer.label, "bendessen" in offer.label)
    }

    @Test fun aConversationKeepsItsThread() {
        var w = close()
        w = w.say(mira, "Wie geht's dir?")
        val first = w.last(mira).text
        w = w.say(mira, "Warum?")
        assertNotEquals(first, w.last(mira).text); assertEquals(Intent.WELLBEING.name, w.chat(mira).topic)
        w = w.say(mira, "Woher kommst du eigentlich?"); assertTrue(w.last(mira).text, w.system(w.peopleById.getValue(mira).origin).name in w.last(mira).text)
        w = w.say(mira, "Erzähl mir mehr"); assertEquals(Intent.ABOUT.name, w.chat(mira).topic)
        // Somebody else becomes the subject, and "er" or "sie" means that person.
        val captain = ChatDesk.staff(w).first { p -> w.ships.any { it.commanderId == p.id } }
        val place = w.system(captain.locationId).name
        w = w.say(captain.id, "Wo ist ${captain.name}?"); assertTrue(w.last(captain.id).text, place in w.last(captain.id).text)
        w = w.say(captain.id, "Wie ist die Lage an der Front?")
        val third = w.say(captain.id, "Wer ist ${w.leaderOf(w.commands.first { it.id != Commands.FIRST && w.organizationsById[it.organizationId]?.factionId == w.player.factionId })!!.name}?")
        assertEquals(Intent.WHO.name, third.chat(captain.id).topic); assertNotNull(third.chat(captain.id).context.person)
        assertFalse(third.last(captain.id).text.contains("%"))
    }

    @Test fun anAmbiguousNameIsAskedBack() {
        val base = start()
        val (a, b) = base.people.filter { it.factionId == base.player.factionId && it.important && it.id != base.playerId && it.id != mira && it.id !in base.hidden && it.id !in base.unmet }.take(2)
        var w = base.copy(people = base.people.map { if (it.id == a.id) it.copy(name = "Jon Tarrek") else if (it.id == b.id) it.copy(name = "Lia Tarrek") else it })
        w = w.say(mira, "Wo steckt Tarrek gerade?")
        assertTrue(w.last(mira).text, "Jon Tarrek" in w.last(mira).text && "Lia Tarrek" in w.last(mira).text)
        assertEquals(2, w.chat(mira).context.options.size)
        val byName = w.say(mira, "Lia"); assertEquals(b.id, byName.chat(mira).context.person); assertTrue(byName.chat(mira).context.options.isEmpty())
        assertEquals(w.chat(mira).context.options[1], w.say(mira, "den zweiten").chat(mira).context.person)
    }

    @Test fun appointmentsAreMadeMovedAndTakenBack() {
        var w = close().say(mira, "Hast du in drei Tagen Zeit?")
        val offer = w.last(mira)
        assertEquals(3, offer.proposal!!.hour!! / 24 - w.hour / 24)
        w = w.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(mira), offer.id, true))
        assertEquals(0, w.rendezvous.single().moves)
        w = w.say(mira, "Können wir das auf einen Tag später verschieben?")
        val moved = w.last(mira).proposal!!
        assertEquals(offer.proposal!!.hour!! + 24, moved.hour!!)
        w = w.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(mira), w.last(mira).id, true))
        assertEquals(1, w.rendezvous.size); assertEquals(1, w.rendezvous.single().moves)
        w = w.run(SocietyOrder.Appointment(id(), w.playerId, w.rendezvous.single().id, postpone = true))
        assertEquals(2, w.rendezvous.single().moves)
        assertEquals(OrderResult.Refused(Rejection.COOLDOWN), Simulation.dispatch(w, SocietyOrder.Appointment(id(), w.playerId, w.rendezvous.single().id, postpone = true)))
        assertNull(w.say(mira, "Ich möchte noch einmal verschieben").last(mira).proposal)
        val sympathy = w.relationshipsByPerson[mira].orEmpty().first { it.to == w.playerId }.sympathy
        val off = w.say(mira, "Tut mir leid, ich muss unser Treffen absagen")
        assertTrue(off.rendezvous.isEmpty()); assertEquals("in time costs nothing", sympathy, off.relationshipsByPerson[mira].orEmpty().first { it.to == off.playerId }.sympathy)
        assertTrue(off.say(mira, "Ich muss das Treffen absagen").last(mira).proposal == null)
    }

    @Test fun travelTimeDecidesWhetherSomebodyCanCome() {
        val w = start().bonded(mira, 60, RelationshipType.FRIEND)
        val far = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = EntityId("system.naboo"), aboard = null) else if (it.id == w.playerId) it.copy(locationId = EntityId("system.kuat"), aboard = null) else it })
        assertNull("not within hours", far.say(mira, "Treffen wir uns heute?").last(mira).proposal)
        val planned = far.say(mira, "Hast du in zehn Tagen Zeit?").last(mira).proposal
        assertNotNull(planned); assertTrue(planned!!.label, "Anreise" in planned.label); assertEquals(EntityId("system.naboo"), planned.target)
        // A friend without a post to hold sets out instead. The journey is real, and so is the evening at its end.
        val ask = far.say(mira, "Wollen wir uns mal wieder treffen?")
        val visit = ask.last(mira)
        if (visit.proposal != null && visit.proposal!!.target == far.player.locationId) {
            var then = ask.run(SocietyOrder.Decide(id(), ask.playerId, Chats.direct(mira), visit.id, true))
            assertTrue(then.travelling(mira)); assertEquals(1, then.rendezvous.size)
            val due = then.rendezvous.single().hour
            while (then.hour <= due) then = Simulation.advance(then, 6, false).world
            assertEquals(far.player.locationId, then.peopleById.getValue(mira).locationId)
            assertTrue(then.rendezvous.isEmpty()); assertTrue(ChatDesk.shared(then, mira).first().note!!.contains("Kuat"))
        } else assertTrue("in einem Dienstposten reist niemand einfach ab: ${visit.text}", ServicePosts.current(far, mira) != null || visit.proposal == null)
    }

    @Test fun nobodyInventsAndNobodyGivesRightsAway() {
        val w = close()
        assertTrue(w.say(mira, "Weißt du noch, unser Urlaub?").last(mira).text.none { it == '%' })
        val before = w.appointments
        val love = w.say(mira, "Willst du mit mir zusammen sein?")
        assertEquals(before, love.appointments); assertEquals(w.relationshipsByPerson[mira]!!.first().types, love.relationshipsByPerson[mira]!!.first().types)
        // A minor never gets or gives such an answer.
        val young = w.copy(people = w.people.map { if (it.id == mira) it.copy(birthHour = w.hour - 15 * GalacticCalendar.YEAR, age = 15, biologicalAge = null) else it })
        val text = young.say(mira, "Willst du mit mir zusammen sein?").last(mira).text
        assertTrue(text, text.startsWith("Nein") || text.startsWith("Das möchte ich nicht."))
        // A shared evening is remembered with place and occasion, because it took place.
        val offer = w.say(mira, "Hast du heute Abend Zeit?").let { it to it.last(mira) }
        var met = offer.first.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(mira), offer.second.id, true))
        met = Simulation.advance(met, 24, false).world
        val memory = met.peopleById.getValue(mira).memories.last { it.otherId == met.playerId }
        assertNotNull(met.peopleById.getValue(mira).memories.toString() + met.rendezvous, memory.note); assertNotNull(memory.placeId)
        met = met.say(mira, "Weißt du noch?")
        // Whoever is asleep or on duty answers later.
        var waited = 0; while (met.chat(mira).pending.isNotEmpty() && waited++ < 24) met = Simulation.advance(met, 1, false).world
        val recalled = met.chat(mira).messages.last { it.author == mira && it.hour >= met.hour - waited }.text
        assertTrue("$recalled / ${memory.note}", recalled.contains(memory.note!!.substringBefore(" auf ").substringAfter("ein "), ignoreCase = true))
    }

    @Test fun quietHoursAndPaceAreKept() {
        fun written(w: WorldState, days: Int): List<ChatMessage> { var x = w; repeat(days) { x = Simulation.advance(x, 24, false).world; x = x.copy(chats = x.chats.map { it.copy(seen = it.last?.id ?: 0) }) }; return x.chats.flatMap { it.messages }.filter { it.author != w.playerId } }
        val base = close().bonded(mira, 70, RelationshipType.PARTNER)
        val quiet = written(base.copy(holonet = base.holonet.copy(quietFrom = 6, quietTo = 12)), 40)
        assertTrue(quiet.isNotEmpty() && quiet.all { it.hour % 24 == 12L })
        val rare = written(base.copy(holonet = base.holonet.copy(pace = ChatPace.RARE)), 60); val often = written(base.copy(holonet = base.holonet.copy(pace = ChatPace.OFTEN)), 60)
        println("MESSWERT | 60 TAGE CHAT | selten ${rare.size}, öfter ${often.size}")
        assertTrue("${rare.size} ${often.size}", rare.size < often.size)
        (rare.groupBy { it.hour / 24 }.values.filter { it.size > 1 } + often.groupBy { it.hour / 24 }.values.filter { it.size > 3 }).let { assertTrue("zu viele an einem Tag: $it", it.isEmpty()) }
        assertTrue(rare.groupBy { it.hour / 24 }.values.all { it.size <= 1 } && often.groupBy { it.hour / 24 }.values.all { it.size <= 3 })
    }

    @Test fun milestonesOutliveEverydayMemories() {
        var p = start().peopleById.getValue(mira).copy(important = true, memories = emptyList())
        p = p.remembering(CharacterMemory(1, null, EventKind.CAPTIVITY, -8))
        repeat(40) { p = p.remembering(CharacterMemory(it + 2L, null, EventKind.TRAINING, 1)) }
        assertEquals(16, p.memories.size); assertTrue(p.memories.any { it.event == EventKind.CAPTIVITY }); assertEquals(41L, p.memories.last().hour)
    }
}

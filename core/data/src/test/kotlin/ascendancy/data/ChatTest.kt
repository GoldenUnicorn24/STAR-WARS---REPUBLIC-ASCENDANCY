package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** F: real conversations without a network. Facts come from the world, actions only after a confirmation. */
class ChatTest {
    private var counter = 0
    private fun id() = EntityId("cmd.chat-${++counter}")
    private val mira = Encounters.companion
    private fun start(path: LifePath = LifePath.JEDI_GENERAL, companion: CompanionDraft? = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)) = OpeningScenario.create(
        path.draft().copy(name = "Ari Sol", circle = if (companion == null) CircleMode.DYNAMIC else CircleMode.PARTNER, companion = companion ?: CompanionDraft(), rules = RuleProfile().funded(Funding.BUILDUP)).commander()).also(SaveCodec::validate)
    private fun WorldState.attempt(order: Order) = Simulation.dispatch(this, order)
    private fun WorldState.run(order: Order): WorldState = when (val r = attempt(order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.say(person: EntityId, text: String) = run(SocietyOrder.Say(id(), playerId, Chats.direct(person), text))
    private fun WorldState.last(person: EntityId) = chats.first { it.id == Chats.direct(person) }.messages.last()
    private fun WorldState.days(days: Int): WorldState { var w = this; repeat(days) { w = Simulation.advance(w, 24, false).world }; SaveCodec.validate(w); return w }
    private fun WorldState.near(person: EntityId) = copy(people = people.map { if (it.id == person) it.copy(locationId = player.locationId, aboard = null) else it })
    private fun WorldState.bonded(person: EntityId, value: Int, vararg types: RelationshipType) = copy(relationships = relationships.map {
        if (setOf(it.from, it.to) == setOf(playerId, person)) it.copy(trust = value, sympathy = value, affection = if (types.any { t -> t == RelationshipType.PARTNER }) value else it.affection, types = it.types + types) else it })

    @Test fun textsAreReadTheSameWayEveryTime() {
        val w = start()
        val cases = mapOf("Hallo Mira!" to Intent.GREETING, "Wie geht es dir?" to Intent.WELLBEING, "Wo bist du gerade" to Intent.LOCATION, "Danke dir" to Intent.THANKS, "Es tut mir leid" to Intent.APOLOGY,
            "Wollen wir uns treffen?" to Intent.MEET, "Hast du Zeit für ein Abendessen?" to Intent.MEET, "Statusbericht bitte" to Intent.STATUS, "Wie ist die Lage an der Front?" to Intent.FRONT, "Was gibt es Neues?" to Intent.NEWS,
            "Was rätst du mir?" to Intent.ADVICE, "Weißt du noch, damals?" to Intent.MEMORY, "Ich vermisse dich" to Intent.AFFECTION, "Du Idiot" to Intent.INSULT, "Ich mache mir Sorgen" to Intent.WORRY, "Versorge die Flotte" to Intent.SUPPLY,
            "Bitte die Vigilanz reparieren" to Intent.REPAIR, "Verlege den 1. Einsatzverband nach Naboo" to Intent.MISSION, "Greif Umbara an" to Intent.MISSION, "Schick Verstärkung nach Naboo" to Intent.REINFORCE, "Was sind deine Ziele?" to Intent.GOALS,
            "Herzlichen Glückwunsch!" to Intent.CONGRATULATE, "Gute Arbeit" to Intent.COMPLIMENT, "Gute Nacht" to Intent.FAREWELL, "ja" to Intent.YES, "nein" to Intent.NO, "Was kannst du?" to Intent.HELP)
        for ((text, intent) in cases) assertEquals(text, intent, Intents.read(w, text).intent)
        // Nonsense, doubt, negation and orders without a target are no orders.
        for (text in listOf("Blaue Banane", "asdf", "42", "Der Himmel über der Stadt war heute grün", "Greif nicht an", "Repariere die Schiffe nicht", "Flieg los")) assertEquals(text, Intent.UNKNOWN, Intents.read(w, text).intent)
        assertEquals(Intent.ADVICE, Intents.read(w, "Soll ich Umbara angreifen?").intent)
        assertEquals(EntityId("system.naboo"), Intents.read(w, "Verlege die Flotte nach NABOO!").system)
        assertEquals(MissionKind.ATTACK, Intents.read(w, "Greif Umbara an").mission)
        assertNull(Intents.read(w, "Nabooanisch ist schwer").system)
    }

    @Test fun everySentenceIsCompleteInBothForms() {
        val person = start().player
        val facts = listOf("home", "name", "place", "duty", "ship", "hull", "stock", "ready", "command", "ships", "fleets", "task", "fleet", "front", "news", "advice", "battle", "outcome", "date", "rank", "next", "what", "when", "order", "reason", "note", "plan", "who", "with", "where", "other", "security").associateWith { "Wert" }
        for (key in Voices.keys) for (p in listOf(person, person.copy(personality = CharacterPersonality(empathy = 80)), person.copy(personality = CharacterPersonality(assertiveness = 80)))) for (familiar in listOf(true, false)) for (seed in 0L..5L) {
            val text = Voices.say(key, p, familiar, seed, facts)
            assertTrue("$key: $text", text.isNotBlank() && text.none { it in "{}|%" } && text.first().let { !it.isLetter() || it.isUpperCase() } && "  " !in text)
            if (!familiar && key !in setOf("greeting.partner", "affection.partner", "affection.friend", "own.away.partner", "own.invite", "own.goal",
                // Only ever said between friends and partners, see ChatDesk.
                "relation.partner", "comfort.friend", "propose.already", "return.partner", "own.back.partner") + Voices.familiarOnly) assertTrue("$key: $text", Regex("\\b([Dd]u|[Dd]ich|[Dd]ir|[Dd]eine?[nrms]?)\\b").find(text) == null)
        }
    }

    /** What is said depends on who says it, on where they are and on what they are to the player. */
    @Test fun answersFollowFromTheWorld() {
        var w = start()
        val place = w.system(w.peopleById.getValue(mira).locationId).name
        w = w.say(mira, "Wo bist du?")
        assertTrue(w.last(mira).text, place in w.last(mira).text)
        val captain = ChatDesk.staff(w).first { p -> w.ships.any { it.commanderId == p.id } }
        w = w.say(captain.id, "Status bitte")
        val ship = w.ships.first { it.commanderId == captain.id }
        assertTrue(w.last(captain.id).text, ship.name in w.last(captain.id).text && "${ship.condition}" in w.last(captain.id).text)
        val worn = w.copy(ships = w.ships.map { if (it.id == ship.id) it.copy(condition = 41) else it }).say(captain.id, "Wie ist der Status?")
        assertTrue(worn.last(captain.id).text, "41" in worn.last(captain.id).text)
        w = w.say(captain.id, "Wie ist die Lage an der Front?")
        assertTrue(w.last(captain.id).text, "Umbara" in w.last(captain.id).text && "Ryloth" !in w.last(captain.id).text)
        val lost = w.copy(systems = w.systems.map { if (it.id.value == "system.ryloth") it.copy(controllerId = EntityId("faction.cis"), occupied = true) else it }).say(captain.id, "Wie ist die Lage an der Front?")
        assertTrue("Ryloth" in lost.last(captain.id).text)
        // The same person is tired or hurt when the world says so.
        val tired = w.copy(people = w.people.map { if (it.id == mira) it.copy(condition = it.condition.copy(health = 50)) else it }).say(mira, "Wie geht es dir?")
        assertTrue(tired.last(mira).text.contains("Verletzung") || tired.last(mira).text.contains("Beinen"))
        // Formal with strangers, familiar with friends.
        val formal = w.say(captain.id, "Hallo")
        assertTrue(formal.last(captain.id).text, "Ari" !in formal.last(captain.id).text)
        // Read, unread and the own message.
        val chat = w.chats.first { it.id == Chats.direct(mira) }
        assertEquals(1, chat.unread)
        assertEquals(w.playerId, chat.messages.first().author)
    }

    @Test fun notUnderstoodMeansNothingHappens() {
        val w = start()
        val captain = ChatDesk.staff(w).first().id
        for (text in listOf("Blaue Banane", "Greif nicht an!", "Flieg los", "Repariere die Schiffe lieber nicht")) {
            val after = w.say(captain, text)
            assertNull(after.last(captain).proposal)
            assertEquals(w.fleets, after.fleets); assertEquals(w.orders, after.orders); assertEquals(w.account, after.account); assertEquals(w.relationships, after.relationships); assertEquals(w.hour, after.hour)
        }
        assertEquals(OrderResult.Refused(Rejection.INVALID), w.attempt(SocietyOrder.Say(id(), w.playerId, Chats.direct(captain), "   ")))
        assertEquals(OrderResult.Refused(Rejection.INVALID), w.attempt(SocietyOrder.Say(id(), w.playerId, Chats.direct(captain), "x".repeat(Chats.TEXT + 1))))
        val stranger = w.people.first { p -> ChatDesk.contacts(w).none { it.id == p.id } && p.id != w.playerId }
        assertEquals(OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED), w.attempt(SocietyOrder.Say(id(), w.playerId, Chats.direct(stranger.id), "Hallo")))
    }

    /** An order in a chat is the regular order: prepared with its price, confirmed once, refused for the same reasons. */
    @Test fun ordersArePreparedAndOnlyThenGiven() {
        val w = start().let { w -> w.copy(ships = w.ships.map { if (it.fleetId.value == "fleet.first") it.copy(systems = it.systems.copy(supply = 50, ammo = 50, fuel = 50)) else it }) }
        val captain = ChatDesk.staff(w).first { p -> w.ships.any { it.commanderId == p.id } }.id
        val asked = w.say(captain, "Bitte die Flotte versorgen")
        val offer = asked.last(captain)
        assertEquals(ProposalKind.SUPPLY, offer.proposal!!.kind)
        assertEquals("nothing is paid yet", w.account, asked.account)
        assertTrue(offer.proposal!!.note!!.contains("Treibstoff"))
        val chat = Chats.direct(captain)
        val done = asked.run(SocietyOrder.Decide(id(), w.playerId, chat, offer.id, true))
        assertTrue(done.ships.filter { it.fleetId.value == "fleet.first" }.all { it.stock == 100 })
        assertTrue(done.account.balance.fuel < w.account.balance.fuel)
        assertEquals(ProposalState.ACCEPTED, done.chats.first { it.id == chat }.messages.first { it.id == offer.id }.proposal!!.state)
        assertEquals("not twice", OrderResult.Refused(Rejection.INVALID), done.attempt(SocietyOrder.Decide(id(), w.playerId, chat, offer.id, true)))
        val dropped = asked.run(SocietyOrder.Decide(id(), w.playerId, chat, offer.id, false))
        assertEquals(w.account, dropped.account)
        // A flight with route, price and time.
        val flight = w.say(captain, "Verlege den 1. Einsatzverband nach Naboo")
        assertEquals(EntityId("system.naboo"), flight.last(captain).proposal!!.target)
        assertNull(flight.fleet(EntityId("fleet.first")).voyage)
        val flown = flight.run(SocietyOrder.Decide(id(), w.playerId, chat, flight.last(captain).id, true))
        assertEquals(EntityId("system.naboo"), flown.fleet(EntityId("fleet.first")).voyage!!.legs.last())
        // The situation may have changed until then. The regular check decides, and the officer says why.
        val broke = flight.copy(account = flight.account.copy(balance = Resources(0, 0, 0)))
        val late = broke.run(SocietyOrder.Decide(id(), w.playerId, chat, flight.last(captain).id, true))
        assertEquals(ProposalState.REFUSED, late.chats.first { it.id == chat }.messages.first { it.id == flight.last(captain).id }.proposal!!.state)
        assertNull(late.fleet(EntityId("fleet.first")).voyage)
        assertTrue("Dienstkonto" in late.last(captain).text)
        // Somebody without an office gets no order through, however close they are.
        assertNull(w.say(mira, "Versorge die Flotte").last(mira).proposal)
        val expired = asked.days(4)
        assertEquals(ProposalState.EXPIRED, expired.chats.first { it.id == chat }.messages.first { it.id == offer.id }.proposal!!.state)
    }

    @Test fun meetingsTakePlaceOrAreMissed() {
        val far = start().bonded(mira, 50, RelationshipType.FRIEND)
        // Apart, the only way is that she comes. She never claims to meet where she is and the player is not.
        if (!far.together(far.playerId, mira)) far.say(mira, "Wollen wir uns treffen?").last(mira).proposal?.let { assertEquals(far.player.locationId, it.target); assertTrue(it.label, "reist an" in it.label) }
        val w = far.near(mira).say(mira, "Wollen wir uns treffen?")
        val offer = w.last(mira)
        assertEquals(ProposalKind.MEETING, offer.proposal!!.kind)
        val agreed = w.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(mira), offer.id, true))
        assertEquals(offer.proposal!!.hour, agreed.rendezvous.single().hour)
        fun trust(x: WorldState) = x.relationshipsByPerson[mira].orEmpty().first { it.to == x.playerId }.trust
        val met = Simulation.advance(agreed, (offer.proposal!!.hour!! - w.hour).toInt(), false).world
        assertTrue(met.rendezvous.isEmpty() && trust(met) > trust(agreed))
        assertTrue(met.chronicle.recent.any { it.kind == EventKind.RELATIONSHIP && mira in it.people })
        val away = agreed.copy(people = agreed.people.map { if (it.id == agreed.playerId) it.copy(locationId = EntityId("system.naboo"), aboard = null) else it })
        val missed = Simulation.advance(away, (offer.proposal!!.hour!! - w.hour).toInt(), false).world
        assertTrue(missed.rendezvous.isEmpty() && trust(missed) < trust(agreed))
        assertTrue(missed.chats.first { it.id == Chats.direct(mira) }.unread > 0)
    }

    @Test fun wordsChangeRelationshipsOnlySlowly() {
        val w = start().bonded(mira, 40)
        fun bond(x: WorldState) = x.relationshipsByPerson[mira].orEmpty().first { it.to == x.playerId }
        var kind = w; repeat(8) { kind = kind.say(mira, "Danke, gute Arbeit!") }
        assertEquals("once a day", bond(w).trust + 1, bond(kind).trust)
        assertEquals("no office and no romance out of words", bond(w).types, bond(kind).types)
        val rude = w.say(mira, "Du bist ein Idiot")
        assertTrue(bond(rude).trust < bond(w).trust)
        val sorry = rude.say(mira, "Es tut mir leid")
        assertTrue(bond(sorry).trust > bond(rude).trust && bond(sorry).trust <= bond(w).trust)
        assertEquals(w.appointments, kind.appointments)
        // Affection is answered kindly and within limits when the two are no couple.
        assertEquals(bond(w).affection, bond(w.say(mira, "Ich liebe dich")).affection)
    }

    @Test fun groupsStayApart() {
        val w = start()
        val groups = ChatDesk.groups(w)
        assertTrue(groups.any { it.kind == ChatKind.STAFF })
        val staff = w.run(SocietyOrder.Say(id(), w.playerId, Chats.STAFF, "Status bitte"))
        val chat = staff.chats.single { it.id == Chats.STAFF }
        assertTrue(chat.messages.size in 2..4 && chat.messages.drop(1).map { it.author }.distinct().size == chat.messages.size - 1)
        assertTrue(chat.messages.drop(1).all { it.author in chat.members })
        val friends = w.bonded(mira, 50, RelationshipType.FRIEND).let { x -> x.relationships.first { it.from == x.playerId && it.to != mira }.to.let { x.bonded(it, 50, RelationshipType.FRIEND) } }
        val circle = ChatDesk.groups(friends).single { it.kind == ChatKind.CIRCLE }
        assertEquals(2, circle.members.size)
        assertNull(friends.run(SocietyOrder.Say(id(), w.playerId, Chats.CIRCLE, "Versorge die Flotte")).chats.single { it.id == Chats.CIRCLE }.messages.last().proposal.takeIf { circle.members.none { m -> ChatDesk.staff(friends).any { it.id == m } } })
    }

    /** Somebody in battle or in hyperspace answers later, and the answer survives a save. */
    @Test fun answersCanTakeTime() {
        val w = start()
        val captain = ChatDesk.staff(w).first { p -> w.ships.any { it.commanderId == p.id } }.id
        val flying = w.run(MilitaryOrder.IssueMission(id(), w.playerId, EntityId("fleet.first"), MissionKind.PATROL, EntityId("system.naboo")))
        val asked = flying.say(captain, "Wie geht es Ihnen?")
        val chat = asked.chats.first { it.id == Chats.direct(captain) }
        assertEquals(1, chat.messages.size); assertEquals(1, chat.pending.size)
        val loaded = SaveCodec.decode(SaveCodec.encode(asked)).world
        val landed = Simulation.advance(loaded, 96, false).world
        val answered = landed.chats.first { it.id == chat.id }
        assertTrue(answered.pending.isEmpty() && answered.messages.any { it.author == captain })
        assertNotNull(ChatDesk.absence(flying, flying.peopleById.getValue(captain)))
    }

    /** People write on their own, because of something real, and never in floods. The partner has a life of her own. */
    @Test fun peopleWriteOnTheirOwnButRarely() {
        val begun = start().bonded(mira, 60, RelationshipType.FRIEND, RelationshipType.PARTNER)
        var w = begun
        val perDay = mutableListOf<Int>()
        repeat(60) { val before = w.chats.sumOf { it.messages.size + it.dropped }; w = w.days(1); perDay += w.chats.sumOf { it.messages.size + it.dropped } - before
            // The player reads what arrives.
            w = w.copy(chats = w.chats.map { it.copy(seen = it.last?.id ?: 0) }) }
        val own = w.chats.first { it.id == Chats.direct(mira) }.messages
        println("MESSWERT | 60 TAGE CHAT | ${perDay.sum()} Nachrichten in ${w.chats.size} Unterhaltungen | höchstens ${perDay.max()} am Tag | Mira ${own.size}")
        for (m in own) println("MESSWERT | MIRA | Tag ${m.hour / 24} | ${m.text}")
        assertTrue(perDay.max() <= ChatDesk.INITIATIVES + 1 && perDay.sum() in 5..60)
        assertTrue(own.size in 3..16 && own.map { it.text }.distinct().size >= 3)
        assertTrue("nobody repeats a sentence while there are others", own.windowed(6, partialWindows = true).all { some -> some.map { it.text }.distinct().size == some.size })
        // Without reading, they stop after a few messages.
        val silent = begun.days(90)
        assertTrue(silent.chats.all { it.unread <= 4 })
        assertEquals("same world, same words", begun.days(30).chats, begun.days(30).chats)
    }

    /** Another commander decides for themselves whether to help. */
    @Test fun reinforcementsAreADecision() {
        var w = start().days(6)
        val rim = w.commands.first { it.id.value == "command.rim" }
        val leader = w.leaderOf(rim)!!
        assertTrue(ChatDesk.leaders(w).any { it.id == leader.id })
        val quiet = w.say(leader.id, "Schicken Sie Verstärkung nach Naboo")
        assertEquals(ProposalKind.REINFORCE, quiet.last(leader.id).proposal!!.kind)
        val refused = quiet.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(leader.id), quiet.last(leader.id).id, true))
        assertTrue(refused.last(leader.id).text, "kein Gegner" in refused.last(leader.id).text)
        assertEquals(w.commands, refused.commands)
        val enemy = w.fleets.first { f -> f.factionId.value == "faction.cis" && w.warships(f.id).size in 1..2 }
        w = w.copy(fleets = w.fleets.map { if (it.id == enemy.id) it.copy(systemId = EntityId("system.naboo"), voyage = null) else it })
        val asked = w.say(leader.id, "Schicken Sie Verstärkung nach Naboo")
        val sent = asked.run(SocietyOrder.Decide(id(), w.playerId, Chats.direct(leader.id), asked.last(leader.id).id, true))
        val plan = sent.commands.first { it.id == rim.id }.campaign
        if ("Angenommen" in sent.last(leader.id).text || "Hilfe" in sent.last(leader.id).text) { assertEquals(CampaignKind.DEFENCE, plan!!.kind); assertEquals(EntityId("system.naboo"), plan.target) }
        else assertEquals(w.commands, sent.commands)
        println("MESSWERT | VERSTÄRKUNG | ${sent.last(leader.id).text}")
    }
}

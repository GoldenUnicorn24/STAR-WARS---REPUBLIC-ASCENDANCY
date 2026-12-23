package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The private life of 1.1.0 through public orders and passing time: a home, evenings, a shared household and its end. */
class HomeV110Test {
    private var serial = 0
    private fun id() = EntityId("cmd.home-${serial++}")
    private val mira = Encounters.companion
    private fun WorldState.does(o: Order): WorldState = when (val r = Simulation.dispatch(this, o)) { is OrderResult.Applied -> r.world; else -> throw AssertionError("$o -> $r") }
    private fun WorldState.refused(o: Order) = (Simulation.dispatch(this, o) as? OrderResult.Refused)?.reason
    private fun WorldState.hours(n: Int): WorldState { var w = this; val end = hour + n; while (w.hour < end) w = Simulation.advance(w, (end - w.hour).coerceAtMost(24).toInt(), false).world; return w }

    private fun world(seed: Long = 0, path: LifePath = LifePath.DELEGATE, trust: Int = 70): WorldState {
        val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander())
        w = w.copy(seed = w.seed + seed, people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null) else it },
            relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, mira)) it.copy(trust = trust, sympathy = trust, affection = 60, types = it.types + RelationshipType.FRIEND + RelationshipType.CLOSE_FRIEND) else it })
        return w
    }
    private fun WorldState.pair() = copy(relationships = relationships.map { if (setOf(it.from, it.to) == setOf(playerId, mira)) it.copy(types = it.types + RelationshipType.PARTNER) else it })

    @Test fun aHomeCostsMoneyAndHelpsToRest() {
        var w = world(); val purse = w.accounts.first { it.id == w.player.accountId }.balance.credits; val service = PersonalQuarters.current(w, w.playerId)!!.recovery
        assertNull(HomeDesk.block(w, HomeKind.APARTMENT)); w = w.does(HomeOrder.Move(id(), w.playerId, HomeKind.APARTMENT))
        assertEquals(purse - 120, w.accounts.first { it.id == w.player.accountId }.balance.credits); assertTrue(PersonalQuarters.current(w, w.playerId)!!.recovery > service)
        assertEquals("zweimal einziehen geht nicht", Rejection.QUALIFICATIONS, w.refused(HomeOrder.Move(id(), w.playerId, HomeKind.APARTMENT)))
        // Rent is due every thirty days, and pay comes in.
        val before = w.accounts.first { it.id == w.player.accountId }.balance.credits; val later = w.hours(31 * 24)
        assertTrue(later.home.residence!!.paidUntil > w.home.residence!!.paidUntil); println("MESSWERT | WOHNUNG | ${purse} → $before → ${later.accounts.first { it.id == later.player.accountId }.balance.credits}, Sold ${HomeDesk.pay(later)}")
        // Without money the flat is gone after two weeks, never the balance below zero.
        var poor = w.copy(accounts = w.accounts.map { if (it.id == w.player.accountId) it.copy(balance = Resources(0, 0, 0)) else it }, home = w.home.copy(residence = w.home.residence!!.copy(paidUntil = w.hour + 1)))
        poor = poor.hours(2 * 24); assertTrue(poor.home.residence!!.owing); poor = poor.hours(16 * 24); assertNull(poor.home.residence)
        assertTrue(poor.accounts.first { it.id == poor.player.accountId }.balance.credits >= 0)
    }

    @Test fun anInvitationIsAnsweredFromTheDayOfTheOther() {
        val w = world(); val p = w.peopleById.getValue(mira); val evening = NpcDay.nextFree(w, p, w.hour + 2)!!; val night = w.hour / 24 * 24 + 27
        assertFalse("nachts schläft man", NpcDay.free(w, p, night))
        val answers = (0L..60L).map { s -> HomeDesk.reply(world(s), mira, Leisure.WALK, evening) }
        val counts = answers.groupingBy { it::class.simpleName }.eachCount(); println("MESSWERT | EINLADUNG | $counts"); assertTrue("Ja, Gegenvorschlag, aber nicht immer dasselbe: $counts", counts.size >= 2 && (counts["Yes"] ?: 0) > 20)
        assertTrue(HomeDesk.reply(w, mira, Leisure.WALK, night) !is HomeDesk.Reply.Yes)
        // At another place nobody is conjured up.
        val far = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = EntityId("system.naboo")) else it })
        assertNotNull(HomeDesk.inviteBlock(far, mira, Leisure.WALK, evening)); assertEquals(Rejection.INVALID, far.refused(HomeOrder.Invite(id(), far.playerId, mira, Leisure.WALK, evening)))
        val stranger = world(trust = 5).let { x -> x.copy(relationships = x.relationships.map { if (setOf(it.from, it.to) == setOf(x.playerId, mira)) it.copy(types = setOf(RelationshipType.ACQUAINTANCE)) else it }) }
        assertTrue(HomeDesk.reply(stranger, mira, Leisure.WALK, evening) is HomeDesk.Reply.No)
    }

    /** Invites until the other one agrees, takes a counter-proposal, and lets the evening take place. */
    private fun evening(start: WorldState, activity: Leisure): WorldState {
        var w = start
        repeat(12) {
            val hour = NpcDay.nextFree(w, w.peopleById.getValue(mira), w.hour + 2)
            if (hour != null && HomeDesk.inviteBlock(w, mira, activity, hour) == null) {
                w = w.does(HomeOrder.Invite(id(), w.playerId, mira, activity, hour))
                val chat = w.chats.first { it.id == Chats.direct(mira) }; val offer = chat.messages.last().takeIf { it.proposal?.state == ProposalState.OPEN && it.proposal?.kind == ProposalKind.MEETING }
                if (w.rendezvous.none { it.personId == mira } && offer != null) w = w.does(SocietyOrder.Decide(id(), w.playerId, chat.id, offer.id, true))
                val date = w.rendezvous.firstOrNull { it.personId == mira }
                if (date != null) { val seen = w.home.moments.size; w = w.hours((date.hour - w.hour + 1).toInt()); assertTrue("der Abend steht in der Erinnerung", w.home.moments.size > seen); return w }
            }
            w = w.hours(24)
        }
        throw AssertionError("kein Abend zustande gekommen")
    }

    @Test fun eveningsLeaveWordsAndNotPoints() {
        var w = world(); val start = w.bondValue(); repeat(4) { w = evening(w, Leisure.WALK) }
        val mine = w.home.moments.filter { it.personId == mira }; println("MESSWERT | ABENDE | " + mine.joinToString(" / ") { "${it.activity} ${it.mood}: ${it.note}" })
        assertTrue(mine.all { it.note.isNotBlank() }); assertTrue(w.bondValue() > start)
        assertTrue("die andere Person weiß noch, was und wo", w.peopleById.getValue(mira).memories.count { it.event == EventKind.RELATIONSHIP && w.system(w.player.locationId).name in it.note.orEmpty() } >= 1)
        // The same thing again and again brings less than something else.
        val one = world().let { x -> x.copy(home = x.home.copy(moments = List(3) { SharedMoment(x.hour, mira, x.player.locationId, Leisure.WALK, MomentMood.GOOD, "x") })) }
        assertTrue(HomeDesk.reply(one, mira, Leisure.WALK, NpcDay.nextFree(one, one.peopleById.getValue(mira), one.hour + 2)!!) is HomeDesk.Reply.Instead)
    }
    private fun WorldState.bondValue() = relationshipsByPerson[mira].orEmpty().first { it.to == playerId }.let { it.trust + it.sympathy }

    @Test fun livingTogetherNeedsTimeConsentAndIndependence() {
        var w = world().pair(); assertNotNull(HomeDesk.togetherBlock(w, mira)); w = w.does(HomeOrder.Move(id(), w.playerId, HomeKind.HOUSE)); assertTrue("erst Zeit miteinander", "Abende" in HomeDesk.togetherBlock(w, mira)!!)
        repeat(3) { w = evening(w, Leisure.GAME) }
        assertNull(HomeDesk.togetherBlock(w, mira))
        // Whoever serves under the player cannot be asked at all.
        val bound = w.copy(mentorRelationships = w.mentorRelationships + MentorRelationship(EntityId("mentor.x"), w.playerId, mira, "Ausbildung", w.hour, currentGoal = "x"))
        assertNotNull(Bonds.dependence(bound, w.playerId, mira)); assertEquals(Rejection.RELATIONSHIP_REQUIRED, bound.refused(HomeOrder.LiveTogether(id(), w.playerId, mira)))
        assertEquals(Rejection.DEPENDENT, bound.copy(relationships = bound.relationships.map { it.copy(cooldownUntil = 0) }).refused(SocietyOrder.Interact(id(), w.playerId, mira, Interaction.PARTNERSHIP)))
        // Two answers are possible, and a no holds for a month.
        val answers = (0L..30L).map { s -> w.copy(seed = s, relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, mira)) it.copy(trust = 50, sympathy = 55, affection = 50) else it }).does(HomeOrder.LiveTogether(id(), w.playerId, mira)) }
        assertTrue(answers.any { it.home.household != null } && answers.any { it.home.household == null })
        assertEquals(Rejection.RELATIONSHIP_REQUIRED, answers.first { it.home.household == null }.refused(HomeOrder.LiveTogether(id(), w.playerId, mira)))
        w = answers.first { it.home.household != null }
        // A plan of the two takes evenings and money, and is finished once.
        assertNull(HomeDesk.planBlock(w, HomePlan.GARDEN)); assertNotNull(HomeDesk.planBlock(w, HomePlan.WARD))
        w = w.does(HomeOrder.Plan(id(), w.playerId, HomePlan.GARDEN)); var guard = 0; while (!w.home.household!!.has(HomePlan.GARDEN) && guard++ < 9) w = evening(w, Leisure.COOK)
        assertTrue(w.home.household!!.has(HomePlan.GARDEN)); assertEquals(1, w.chronicle.recent.count { it.cause == HomePlan.GARDEN.label })
        // Saved and read again, nothing is lost.
        val saved = SaveCodec.decode(SaveCodec.encode(w)).world.also(SaveCodec::validate); assertEquals(w.home, saved.home)
        // The end is one decision, and a no to the past does not come back by itself.
        val end = w.does(HomeOrder.Part(id(), w.playerId, mira, true)); assertNull(end.home.household); assertFalse(end.relationships.any { setOf(it.from, it.to) == setOf(w.playerId, mira) && RelationshipType.PARTNER in it.types })
        assertEquals(Rejection.RELATIONSHIP_REQUIRED, end.refused(HomeOrder.LiveTogether(id(), w.playerId, mira))); assertTrue(HomeDesk.reply(end, mira, Leisure.WALK, NpcDay.nextFree(end, end.peopleById.getValue(mira), end.hour + 2)!!) is HomeDesk.Reply.No)
    }

    @Test fun peopleHavePlansOfTheirOwn() {
        var w = world(); w = w.hours(40 * 24)
        // Where friends live is their own affair. For this look at their plans she is back.
        w = w.copy(journeys = w.journeys.filter { it.personId != mira }, people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null) else it })
        val aims = w.home.aspirations; assertTrue(aims.isNotEmpty()); assertTrue("jede Person höchstens eines zugleich", aims.filter { it.open }.map { it.personId }.let { it.size == it.toSet().size })
        val early = aims.first { it.personId == mira }; assertTrue(early.progress in 1..99)
        val helped = w.does(HomeOrder.Encourage(id(), w.playerId, mira)); assertTrue(HomeDesk.aspiration(helped, mira)!!.progress > early.progress); assertEquals("nicht jeden Tag", Rejection.COOLDOWN, helped.refused(HomeOrder.Encourage(id(), w.playerId, mira)))
        w = w.hours(120 * 24); val done = w.home.aspirations.filter { !it.open }; println("MESSWERT | VORHABEN | " + w.home.aspirations.joinToString { "${it.kind} ${it.progress} ${if (it.open) "läuft" else if (it.given) "aufgegeben" else "geschafft"}" })
        assertTrue(done.isNotEmpty()); assertTrue(w.chronicle.recent.any { it.cause == "Eigenes Vorhaben" })
    }

    @Test fun daysDifferFromPersonToPerson() {
        val w = world().hours(58); val seen = w.people.filter { it.important }.mapNotNull { p -> NpcDay.now(w, p.id)?.let { p.name to it } }
        println("MESSWERT | TAG | " + seen.take(14).joinToString(" / ") { "${it.first} ${it.second.doing}" }); assertTrue(seen.map { it.second.doing }.distinct().size >= 12)
        val interests = w.people.map { NpcDay.interests(it) }; assertTrue(interests.all { it.distinct().size == 3 }); assertTrue(interests.distinct().size > 60)
        val states = w.people.mapNotNull { NpcDay.state(w, it.id) }; assertTrue(states.all { it.why.isNotBlank() })
        // The same campaign gives the same day.
        assertEquals(seen.map { it.second }, w.people.filter { it.important }.mapNotNull { NpcDay.now(w, it.id) })
    }
}

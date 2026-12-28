package ascendancy.simulation

import ascendancy.model.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import ascendancy.simulation.ai.DutyTalk
import ascendancy.simulation.ai.HolocommBridge
import ascendancy.simulation.ai.ContactDecision
import ascendancy.simulation.ai.MemoryEngine

/**
 * Messages between the player and the people of the campaign. Everything happens on the device: [Intents] reads what was typed,
 * this desk looks up the facts in the world, [Voices] puts them into words. An order is only prepared here. It is carried out when
 * the player confirms it, through the same [Simulation.dispatch] and with the same checks as everywhere else.
 */
object ChatDesk {
    /** Messages per day that nobody asked for, in all chats together. */
    const val INITIATIVES = 2
    private const val QUIET = 48L
    private const val VALID = 72L
    /** Nobody travels longer than this for an evening. */
    private const val VISIT = 14 * 24

    // ---- who can be written to -----------------------------------------------------------------------------------

    private fun bond(w: WorldState, person: EntityId) = w.relationshipsByPerson[person].orEmpty().find { it.to == w.playerId }
        // Some acquaintances are only written down on one side. Then that side speaks for both.
        ?: w.relationshipsByPerson[w.playerId].orEmpty().find { it.to == person }?.let { it.copy(from = person, to = w.playerId) }
    private fun ties(w: WorldState) = w.relationshipsByPerson[w.playerId].orEmpty().filter { it.to !in w.unmet }

    /** Officers of the player's own staff: commanders of the attended ships and deputies of the posts. */
    fun staff(w: WorldState): List<Person> {
        if (w.responsibilities(w.playerId).none { it.military }) return emptyList()
        val ships = w.fleets.filter { w.attended(it) }.flatMap { w.shipsByFleet[it.id].orEmpty() }.mapNotNull { it.commanderId }
        val posts = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }.mapNotNull { w.positionsById[it.positionId]?.organizationId }
        val deputies = w.positions.filter { it.organizationId in posts && it.kind == PositionKind.DEPUTY }.mapNotNull { w.appointmentsByPosition[it.id]?.personId }
        val attached = w.officialAssignments.filter { assignment ->
            assignment.appointmentId != null && w.appointmentsByPerson[assignment.companionId].orEmpty().any {
                it.id == assignment.appointmentId && it.active(w.hour) && w.positionsById[it.positionId]?.organizationId in posts
            } && assignment.mentorshipId == null
        }.map { it.companionId }
        return (ships + deputies + attached).distinct().filter { it != w.playerId && it !in w.unmet }.mapNotNull { w.peopleById[it] }
    }

    /** Officers who lead a command of their own on the player's side. */
    fun leaders(w: WorldState): List<Person> = if (w.responsibilities(w.playerId).none { it.military }) emptyList() else
        w.commands.filter { w.independent(it) && w.organizationsById[it.organizationId]?.factionId == w.player.factionId }.mapNotNull { w.leaderOf(it) }.filter { it.id !in w.unmet }

    /** Who gives the player orders. Whoever serves under the player does not, even if they taught them once: then the next office above speaks. */
    fun supervisors(w: WorldState): List<Person> {
        val below = staff(w).map { it.id }.toSet()
        fun leads(orgs: Collection<EntityId>) = orgs.flatMap { org -> w.positions.filter { it.organizationId == org && it.kind == PositionKind.LEAD }.mapNotNull { w.appointmentsByPosition[it.id]?.personId } }
        fun fit(ids: List<EntityId>) = ids.distinct().filter { it != w.playerId && it !in below && it !in w.unmet }.mapNotNull { w.peopleById[it] }
        val own = w.membershipsByPerson[w.playerId].orEmpty().map { it.organizationId }
        val near = fit(ties(w).filter { RelationshipType.SUPERVISOR in it.types }.map { it.to } + leads(own))
        if (near.isNotEmpty() || ties(w).none { RelationshipType.SUPERVISOR in it.types && it.to in below }) return near
        return own.firstNotNullOfOrNull { org -> generateSequence(w.organizationsById[org]?.parentId) { w.organizationsById[it]?.parentId }.take(6).map { fit(leads(listOf(it))) }.firstOrNull { it.isNotEmpty() } }.orEmpty()
    }

    private fun knownContacts(w: WorldState): List<Person> =
        (ties(w).sortedByDescending { it.trust + it.sympathy + it.affection }.mapNotNull { w.peopleById[it.to] } +
            supervisors(w) + staff(w) + leaders(w)).distinctBy { it.id }

    fun contacts(w: WorldState): List<Person> =
        (knownContacts(w) + CanonicalNpcCatalog.PUBLIC_IDS.mapNotNull { w.peopleById[it] }).distinctBy { it.id }

    fun viaDirectory(w: WorldState, person: EntityId) =
        person in CanonicalNpcCatalog.PUBLIC_IDS && knownContacts(w).none { it.id == person }

    fun reachable(w: WorldState, person: EntityId) =
        person !in w.captivity && w.playerId !in w.captivity && contacts(w).any { it.id == person }

    internal val close = setOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE, RelationshipType.FAMILY)
    fun partner(w: WorldState, person: EntityId) =
        GalacticCalendar.age(w.player, w.hour) >= 18 &&
            w.peopleById[person]?.let { GalacticCalendar.age(it, w.hour) >= 18 } == true &&
            bond(w, person)?.types.orEmpty().any { it == RelationshipType.PARTNER || it == RelationshipType.SPOUSE }
    /** Friendship is mutual: what stands in the file of the player counts for the other side as well, unless trust has been lost. */
    internal fun friend(w: WorldState, person: EntityId) = bond(w, person)?.types.orEmpty().any { it in close } ||
        (bond(w, person)?.trust ?: 0) >= 15 && w.relationshipsByPerson[w.playerId].orEmpty().any { it.to == person && it.types.any { t -> t in close } }
    fun familiar(w: WorldState, person: EntityId) = friend(w, person) || (bond(w, person)?.trust ?: 0) >= 45

    /** How this person addresses the player: by first name, or by rank and family name. */
    private fun address(w: WorldState, person: EntityId): String {
        val name = w.player.name
        if (familiar(w, person)) return name.substringBefore(' ')
        val rank = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { w.ranksById[it.rankId] }.filter { it.track in setOf(ServiceTrack.NAVY, ServiceTrack.ARMY, ServiceTrack.COMMAND, ServiceTrack.ENLISTED) }.maxByOrNull { it.level }?.name
        return listOfNotNull(rank, name.substringAfterLast(' ')).joinToString(" ")
    }

    /** Where a contact belongs in the messenger. Private comes before friendship, orders before the shared office. */
    enum class Circle(val label: String) { PRIVATE("Privat"), COMMAND("Kommando"), FRIENDS("Freunde"), COLLEAGUES("Kollegen") }
    fun circle(w: WorldState, person: EntityId): Circle = when {
        bond(w, person)?.types.orEmpty().any { it == RelationshipType.PARTNER || it == RelationshipType.SPOUSE || it == RelationshipType.FAMILY } -> Circle.PRIVATE
        supervisors(w).any { it.id == person } || staff(w).any { it.id == person } || w.legacy.office.any { it.personId == person } || StaffDesk.staff(w).any { it.id == person } -> Circle.COMMAND
        familiar(w, person) -> Circle.FRIENDS
        else -> Circle.COLLEAGUES
    }

    /** The personal circle and the staff exist as soon as there are people for them. Members follow from the world. */
    fun groups(w: WorldState): List<Chat> = listOfNotNull(
        ties(w).filter { it.types.any { t -> t in close } }.map { it.to }.toSet().takeIf { it.size >= 2 }?.let { Chat(Chats.CIRCLE, ChatKind.CIRCLE, "Freundeskreis", it) },
        staff(w).map { it.id }.toSet().takeIf { it.size >= 2 }?.let { Chat(Chats.STAFF, ChatKind.STAFF, "Führungsstab", it) },
    )

    private fun chat(w: WorldState, id: EntityId): Chat? = w.chats.find { it.id == id } ?: groups(w).find { it.id == id }
        ?: contacts(w).find { Chats.direct(it.id) == id }?.let { Chat(id, ChatKind.DIRECT, it.name, setOf(it.id)) }

    private fun WorldState.store(chat: Chat): WorldState = copy(chats = if (chats.any { it.id == chat.id }) chats.map { if (it.id == chat.id) chat else it } else chats + chat)

    private val DATED = setOf(ProposalKind.MEETING, ProposalKind.SERVICE)

    private fun add(w: WorldState, id: EntityId, author: EntityId, text: String, proposal: ChatProposal? = null, cause: EntityId? = null, answers: Long? = null, change: (Chat) -> Chat = { it }): WorldState {
        val chat = change(chat(w, id) ?: return w)
        // A new suggestion for a meeting takes the place of the one before. Two open ones at once would only confuse.
        val before = if (proposal == null || proposal.kind !in DATED) chat.messages else chat.messages.map { if (it.author == author && it.proposal?.kind == proposal.kind && it.proposal!!.state == ProposalState.OPEN) it.copy(proposal = it.proposal!!.copy(state = ProposalState.EXPIRED)) else it }
        val all = before + ChatMessage(w.nextId, w.hour, author, text, proposal, cause, answers)
        val over = (all.size - Chats.MESSAGES).coerceAtLeast(0)
        val discard = all.asSequence().filter { it.proposal?.state != ProposalState.SCHEDULED }
            .take(over).map { it.id }.toSet()
        val kept = if (discard.isEmpty()) all else all.filterNot { it.id in discard }
        return w.copy(nextId = w.nextId + 1).store(chat.copy(messages = kept, dropped = chat.dropped + over, seen = if (author == w.playerId) w.nextId else chat.seen,
            archived = if (author == w.playerId) false else chat.archived))
    }

    private fun speak(w: WorldState, chat: EntityId, person: Person, key: String, facts: Map<String, String> = emptyMap()): String =
        Voices.say(key, person, familiar(w, person.id), w.seed xor person.id.value.hashCode() * 31L xor w.nextId * 7_919L xor key.hashCode().toLong(), facts.mapValues { (k, v) -> if (k == "duty") v.replace(" · ", ", ") else v } + ("name" to address(w, person.id)),
            recent = chat(w, chat)?.messages.orEmpty().filter { it.author == person.id }.takeLast(24).map { it.text })

    /** Somebody reports on a duty they have done alone. */
    /** A line that is written because of something that has just been decided elsewhere, by either side. */
    internal fun written(w: WorldState, person: EntityId, author: EntityId, text: String, proposal: ChatProposal? = null): WorldState = add(w, Chats.direct(person), author, text.take(Chats.TEXT * 2), proposal)
    internal fun reported(w: WorldState, person: EntityId, text: String, cause: EntityId): WorldState = add(w, Chats.direct(person), person, text.take(Chats.TEXT * 2), cause = cause)

    // ---- the player writes -----------------------------------------------------------------------------------------

    internal fun say(start: WorldState, order: SocietyOrder.Say): OrderResult {
        val text = order.text.trim().replace(Regex("\\s+"), " ")
        if (order.actor != start.playerId || text.isEmpty() || text.length > Chats.TEXT || text.any(Char::isISOControl)) return OrderResult.Refused(Rejection.INVALID)
        val chat = chat(start, order.chat) ?: return OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED)
        if (chat.kind == ChatKind.DIRECT && !reachable(start, chat.members.single())) return OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED)
        val readings = AscendancyIntentEngine.read(start, chat, text).let { all -> if (chat.kind == ChatKind.STAFF) all.sortedByDescending { it.intent == Intent.STATUS } else all }
        val reading = readings.first()
        val message = start.nextId
        var w = add(start, chat.id, start.playerId, text)
        val subject = listOf(reading.system?.value, reading.fleet?.value, reading.ship?.value, reading.mission?.name).joinToString("|") { it.orEmpty() }
        val voices = answering(w, chat, reading)
        for (author in voices) {
            val publicAddress = chat.kind == ChatKind.DIRECT && viaDirectory(w, author.id)
            if (publicAddress && ContactDecision.ignores(w, author, reading.intent)) continue
            val due = w.hour + maxOf(delay(w, author), if (publicAddress) ContactDecision.delay(w, author) else 0L)
            w = if (due == w.hour) reply(w, chat.id, author.id, readings, message) else {
                val now = chat(w, chat.id)!!
                w.store(now.copy(pending = (now.pending + PendingReply(author.id, due, reading.intent.name, subject, message, reading.executeHour, reading.actionBlock)).takeLast(6)))
            }
        }
        if (voices.size == 1 && !reading.intent.official && reading.intent !in DATES + ACK_LIKE && delay(w, voices[0]) == 0L) w = echo(w, chat, voices[0].id, message)
        return OrderResult.Applied(w)
    }

    /** In a group the people who have something to say about it answer, not everybody at once. */
    private fun answering(w: WorldState, chat: Chat, reading: Reading): List<Person> {
        val members = chat.members.filter { it !in w.unmet }.mapNotNull { w.peopleById[it] }
        if (chat.kind == ChatKind.DIRECT) return members.take(1)
        members.find { it.id == reading.person }?.let { return listOf(it) }
        val captains = members.filter { p -> w.ships.any { it.commanderId == p.id } }
        return when {
            reading.intent == Intent.STATUS && chat.kind == ChatKind.STAFF -> captains.ifEmpty { members }.take(3)
            reading.ship != null -> members.filter { p -> w.ships.any { it.id == reading.ship && it.commanderId == p.id } }.ifEmpty { members }.take(1)
            reading.intent.official || chat.kind == ChatKind.STAFF -> listOf(members.maxWith(compareBy({ it.skills[Skill.ADMINISTRATION] + it.skills[Skill.LEADERSHIP] }, { it.id.value })))
            // Everybody answers for themselves who has time.
            reading.intent in DATES && chat.topic == Intent.MEET.name && reading.person == null && reading.moment == Moment() -> members.sortedByDescending { w.together(w.playerId, it.id) }.take(1)
            reading.intent in DATES -> members.sortedByDescending { w.together(w.playerId, it.id) }.take(3)
            reading.intent in setOf(Intent.GREETING, Intent.WELLBEING, Intent.WORRY, Intent.COMPLIMENT) -> members.sortedByDescending { (bond(w, it.id)?.sympathy ?: 0) + it.personality.empathy }.take(2)
            else -> members.sortedWith(compareByDescending<Person> { (it.id.value.hashCode() xor w.nextId.toInt()) and 0xff }.thenBy { it.id.value }).take(1)
        }
    }

    /** Hours until this person can answer. Zero for everybody who is free. */
    internal fun delay(w: WorldState, person: Person): Long {
        val ship = w.ships.find { it.commanderId == person.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[person.aboard]
        val battle = ship?.let { w.activeBattleForFleet(it.id) }
        return when {
            battle != null -> (battle.nextPhaseHour - w.hour).coerceAtLeast(1) + 4
            person.condition.health < 40 -> 12
            ship?.voyage != null && w.player.aboard != ship.id -> 3
            w.travelling(person.id) -> 2
            else -> 0
        }
    }

    /** Why somebody does not answer at once, for the screen. */
    fun absence(w: WorldState, person: Person): String? {
        val ship = w.ships.find { it.commanderId == person.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[person.aboard]
        return when { person.id in w.captivity -> "nicht erreichbar"; ship != null && w.inBattle(ship) -> "im Gefecht"; person.condition.health < 40 -> "im Lazarett"; ship?.voyage != null -> "im Hyperraum"; w.travelling(person.id) -> "auf Reisen"; else -> null }
    }

    private fun reply(start: WorldState, chatId: EntityId, author: EntityId, readings: List<Reading>, message: Long): WorldState {
        val person = start.peopleById[author] ?: return start
        if (author in start.captivity) return start
        val chat = chat(start, chatId) ?: return start
        var w = start
        if (chat.kind != ChatKind.DIRECT && readings.first().intent in DATES) {
            // In a group nobody makes a private appointment. Everybody says when it would suit them.
            val place = w.system(person.locationId).name
            val here = w.together(w.playerId, person.id) && person.locationId == w.player.locationId && !w.travelling(w.playerId)
            val hour = appointment(w, readings.first().moment)
            return add(w, chatId, author, speak(w, chatId, person, if (chat.topic == Intent.MEET.name && readings.first().person == null && readings.first().moment == Moment()) (if (here) "group.here" else "group.place") else if (here) "group.free" else "group.busy", mapOf("when" to moment(w, hour), "place" to place))) { it.copy(topic = Intent.MEET.name, context = it.context.copy(hour = w.hour, misses = 0)) }
        }
        val answers = mutableListOf<Answer>()
        // In a group one subject is enough for one person.
        for (reading in if (chat.kind == ChatKind.DIRECT) readings else readings.take(1)) {
            w = weigh(w, chat, person, reading.intent)
            val one = answer(w, chat, person, reading).let { a -> // Who is asked for the same figure twice says so, and does not read the same line again.
                val said = chat.messages.filter { it.author == author }.takeLast(8).map { it.text }
                if (a.proposal != null || said.none { it == a.text }) a else Answer((if (said.any { it.startsWith("Wie gesagt: ") }) "Es bleibt dabei: " else "Wie gesagt: ") + a.text, a.proposal, a.cause, a.change) }
            one.change?.let { w = it(w) }
            if (answers.none { it.text == one.text }) answers += one
        }
        val last = readings.last()
        val kept = chat.context.takeIf { w.hour - it.hour <= 96 } ?: ChatContext()
        // A message that was not understood does not end the subject.
        val lead = if (last.intent in CARRIED || last.intent == Intent.UNKNOWN || last.theme in LIGHT) chat.topic else last.intent.name
        val context = ChatContext(last.system ?: kept.system, last.person ?: kept.person, last.ship ?: if (last.person != null) null else kept.ship, last.fleet ?: kept.fleet, kept.operation,
            asked = if (last.intent == Intent.CLARIFY) (last.about ?: Intent.WHERE).name else null, options = if (last.intent == Intent.CLARIFY) last.options else emptyList(),
            depth = if (last.intent == Intent.MORE) kept.depth + 1 else if (last.intent in CARRIED) kept.depth else 0, hour = w.hour, theme = if (last.intent == Intent.TALK && last.theme !in LIGHT) last.theme else if (lead == Intent.TALK.name) kept.theme else null, misses = if (last.intent == Intent.UNKNOWN) misses(w, chat) + 1 else 0)
        // "Und dir?" is asked at the end and not between two answers.
        val spoken = answers.mapIndexed { i, a -> if (i < answers.lastIndex) a.text.replace(Regex(" (?:Und|Und bei) (?:dir|Ihnen)\\?$"), "") else a.text }
        return add(w, chatId, author, spoken.joinToString(" "), answers.firstNotNullOfOrNull { it.proposal }, answers.firstNotNullOfOrNull { it.cause },
            // Says which message is answered when it is no longer the one right above.
            answers = message.takeIf { id -> chat.messages.find { it.id == id }?.let { q -> w.hour - q.hour >= 2 } == true || chat.messages.any { it.id > id } }) { it.copy(topic = lead, subject = last.system?.value ?: it.subject, context = context) }
    }
    private val ACK_LIKE = setOf(Intent.ACK, Intent.YES, Intent.NO, Intent.THANKS, Intent.UNKNOWN, Intent.FAREWELL)
    private val DATES = setOf(Intent.MEET, Intent.AVAILABLE, Intent.POSTPONE)

    /** A second person in the circle takes up what the first one has said. How they do it follows from how these two stand to each other. */
    private fun echo(w: WorldState, chat: Chat, first: EntityId, message: Long): WorldState {
        if (chat.kind != ChatKind.CIRCLE || (w.nextId xor w.hour) % 3 != 0L) return w
        val second = chat.members.filter { it != first && it !in w.unmet && it !in w.captivity }.mapNotNull { w.peopleById[it] }.filter { delay(w, it) == 0L }.maxByOrNull { it.personality.empathy } ?: return w
        val tie = w.relationshipsByPerson[second.id].orEmpty().find { it.to == first }
        val key = when { tie != null && (tie.rivalry >= 35 || tie.trust < 15) -> "group.cool"; tie != null && tie.sympathy >= 55 -> "group.tease"; else -> "group.agree" }
        return add(w, chat.id, second.id, speak(w, chat.id, second, key, mapOf("other" to w.peopleById.getValue(first).name.substringBefore(' '))), answers = message)
    }

    /** They continue a subject instead of opening a new one. */
    private val LIGHT = setOf("maybe", "right", "hope", "promise", "cheer", "later")
    private val CARRIED = setOf(Intent.WHY, Intent.WHEN, Intent.MORE, Intent.ACK, Intent.YES, Intent.NO, Intent.CLARIFY, Intent.THANKS)

    internal class Answer(val text: String, val proposal: ChatProposal? = null, val cause: EntityId? = null, val change: ((WorldState) -> WorldState)? = null) {
        fun copy(proposal: ChatProposal? = this.proposal, cause: EntityId? = this.cause, change: ((WorldState) -> WorldState)? = this.change) = Answer(text, proposal, cause, change)
    }

    private fun misses(w: WorldState, chat: Chat) = if (w.hour - chat.context.hour <= 24) chat.context.misses else 0
    /** Takes back an order that was only prepared. Nothing that already runs is touched. */
    internal fun drop(w: WorldState, chat: EntityId, message: Long): WorldState = w.chats.find { it.id == chat }?.let { c ->
        w.store(c.copy(messages = c.messages.map { if (it.id == message && it.proposal?.state == ProposalState.OPEN) it.copy(proposal = it.proposal!!.copy(state = ProposalState.DECLINED)) else it })) } ?: w

    /** Changes a proposal that still waits. It is checked again when the player confirms it. */
    internal fun amend(w: WorldState, chat: EntityId, message: Long, change: (ChatProposal) -> ChatProposal): WorldState = w.chats.find { it.id == chat }?.let { c ->
        w.store(c.copy(messages = c.messages.map { m -> if (m.id == message && m.proposal?.state == ProposalState.OPEN) m.copy(proposal = change(m.proposal!!).let { it.copy(note = (quote(w, it) as? Quote.Available)?.value ?: it.note) }) else m })) } ?: w

    private fun answer(w: WorldState, chat: Chat, p: Person, r: Reading): Answer {
        fun say(key: String, vararg facts: Pair<String, String>) = Answer(speak(w, chat.id, p, key, facts.toMap()))
        r.actionBlock?.let { return Answer(it) }
        if (r.fact != null) ascendancy.simulation.ai.FactTalk.answer(w, chat, p, r)?.let { return it }
        if (chat.kind == ChatKind.DIRECT && viaDirectory(w, p.id)) {
            publicAnswer(w, p, r)?.let { return it }
        }
        r.service?.let { return duty(w, p, it, r, ::say) }
        val c = p.condition
        val open = chat.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN }
        return when (r.intent) {
            Intent.TALK -> Talk.answer(w, chat, p, r, ::say)
            Intent.UNKNOWN -> {
                val named = r.person?.let { w.peopleById[it]?.name } ?: r.system?.let { w.system(it).name } ?: r.ship?.let { id -> w.ships.find { it.id == id }?.name } ?: r.fleet?.let { w.fleetsById[it]?.name }
                if (named != null && misses(w, chat) == 0) say("unknown.about", "what" to named) else say(Talk.fallback(chat.messages.lastOrNull { it.author == w.playerId }?.text.orEmpty(), misses(w, chat)))
            }
            Intent.CLARIFY -> if (r.options.isEmpty()) say("clarify.none") else say("clarify", "what" to r.options.mapNotNull { id -> w.peopleById[id]?.let { it.name + " (" + it.duty + ")" } ?: w.ships.find { it.id == id }?.name }.joinToString(" oder "))
            Intent.GREETING -> if (partner(w, p.id)) say("greeting.partner") else say("greeting")
            Intent.FAREWELL -> say("farewell")
            // "Und dir?" stays at the end, whatever is said about the day.
            Intent.WELLBEING -> { val said = DayWords.keys(w, p).map { (key, facts) -> speak(w, chat.id, p, key, facts) }; val back = Regex(" Und (?:dir|Ihnen)\\?$").find(said.first())
                Answer(if (back == null) said.joinToString(" ") else (listOf(said.first().removeRange(back.range)) + said.drop(1)).joinToString(" ") + back.value) }
            Intent.THANKS -> say("thanks")
            Intent.APOLOGY -> say(if (hurt(w, p)) "apology.ok" else "apology.none")
            Intent.COMPLIMENT -> say("compliment")
            Intent.AFFECTION -> say(if (partner(w, p.id)) "affection.partner" else if (friend(w, p.id)) "affection.friend" else "affection.other")
            Intent.INSULT -> say("insult")
            Intent.WORRY -> say("worry")
            Intent.CONGRATULATE -> say(if (promotion(w, p, 21) != null) "congrats" else "congrats.none")
            Intent.MEET -> meeting(w, p, r, say("meet.cold"), ::say)
            Intent.POSTPONE -> postpone(w, p, r, say("meet.cold"), ::say)
            Intent.CANCEL -> if (w.rendezvous.none { it.personId == p.id } && open?.proposal?.kind in DATED) say("meet.declined").copy(change = { x -> drop(x, chat.id, open!!.id) }) else cancel(w, p, ::say)
            Intent.PLANS -> say("plans", "plan" to plans(w, p))
            Intent.AVAILABLE -> available(w, p, ::say)
            Intent.RELATION -> if (r.theme == "angry") Talk.answer(w, chat, p, r, ::say) else relation(w, p, ::say)
            Intent.PROPOSE -> propose(w, p, ::say)
            Intent.ABOUT -> CanonRegister.forPerson(p.id)?.let { Answer(it.opening) }
                ?: say("about", "place" to w.system(p.origin).name, "duty" to p.duty, "note" to (GalacticCalendar.age(p, w.hour)).let { "$it Jahre" })
            Intent.HOBBY -> say("hobby", "what" to hobby(p))
            Intent.COMFORT -> say(if (friend(w, p.id)) "comfort.friend" else "comfort")
            Intent.RETURN -> say(if (partner(w, p.id)) "return.partner" else if (friend(w, p.id)) "return.friend" else "return.other").let { a ->
                if (friend(w, p.id) && w.together(w.playerId, p.id) && w.rendezvous.none { it.personId == p.id }) offer(w, p, Moment(), null)?.let { a.copy(proposal = it) } ?: a else a }
            Intent.SMALLTALK -> say("smalltalk")
            Intent.OPINION -> opinion(w, p, r, ::say)
            Intent.WHO -> who(w, p, r, ::say)
            Intent.WHERE -> whereabouts(w, p, r, ::say)
            Intent.OPERATION -> operation(w, p, r, ::say)
            Intent.OUTCOME -> r.mission?.let { DutyTalk.answer(w, chat, p, r, ::say) } ?: outcome(w, p, ::say)
            Intent.WHY -> why(w, chat, p, ::say)
            Intent.WHEN -> `when`(w, chat, p, ::say)
            Intent.MORE -> more(w, chat, p, ::say)
            Intent.ACK -> say("ack")
            Intent.LOCATION -> location(w, p).let { (key, place) -> say(key, "place" to place) }
            Intent.ACTIVITY -> Answer(listOfNotNull(DayWords.day(w, p), "duty" to mapOf("duty" to p.duty)).joinToString(" ") { (key, facts) -> speak(w, chat.id, p, key, facts) })
            Intent.STATUS -> status(w, p, r, ::say)
            Intent.FRONT -> say("front", "front" to front(w))
            Intent.NEWS -> news(w)?.let { e -> say("news", "news" to sentence(e.effect)).copy(cause = e.id) } ?: say("news.none")
            Intent.ADVICE -> say("advice", "advice" to advice(w, p))
            Intent.MEMORY -> memory(w, p, ::say)
            Intent.CAREER -> career(w, p, ::say)
            Intent.GOALS -> say("goal.${(p.goals.maxByOrNull { it.weight }?.kind ?: GoalKind.TRAIN).name}")
            Intent.HELP -> say(when { leads(w, p) != null -> "help.leader"; staff(w).any { it.id == p.id } -> "help.staff"; else -> "help.friend" })
            Intent.YES -> say(if (open != null) "yes.open" else "yes.none")
            // A no to something that waits takes it off the table. Until now it only sounded like that.
            Intent.NO -> if (open == null) say("no.none") else say(if (open.proposal!!.kind in DATED) "meet.declined" else if (open.proposal!!.kind == ProposalKind.TASK) "staff.task.no" else "order.dropped").copy(change = { x -> drop(x, chat.id, open.id) })
            Intent.TRAINING, Intent.WHO_CAN, Intent.PRIORITY, Intent.HOLD, Intent.REPAIR_STATE, Intent.TASKS, Intent.JUDGE, Intent.EXPECT -> checkNotNull(DutyTalk.answer(w, chat, p, r, ::say))
            Intent.HOUSEHOLD -> ascendancy.simulation.ai.HomeTalk.answer(w, p, r)
            Intent.COUNCIL -> ascendancy.simulation.ai.CouncilTalk.answer(w, p)
            Intent.SUPPLY, Intent.REPAIR, Intent.CREW, Intent.MISSION -> order(w, p, r, ::say)
            Intent.REINFORCE -> reinforce(w, p, r, ::say)
            Intent.ECONOMY -> {
                val system = w.system(r.system ?: p.locationId)
                val economy = system.economy
                val line = if (economy == null) "Für ${system.name} liegt kein Wirtschaftsbericht vor."
                else "${system.name}: ${if (economy.shortage) "Engpässe gemeldet" else "kein gemeldeter Engpass"}. " +
                    "Infrastruktur ${economy.infrastructure} %, Sicherheit ${economy.security} %." +
                    if (system.id in w.blockades) " Der Orbit ist blockiert." else ""
                Answer(line)
            }
            Intent.DIPLOMACY -> if (r.system == null) ascendancy.simulation.ai.CouncilTalk.abroad(w, p) else {
                val system = w.system(r.system)
                val controller = w.factions.firstOrNull { it.id == system.controllerId }?.name ?: "unbekannte Seite"
                val situation = when {
                    system.controllerId == w.player.factionId -> "eigene Seite"
                    MilitaryRules.isHostileFaction(w, w.player.factionId, system.controllerId) -> "gegnerische Seite"
                    else -> "neutrale Seite"
                }
                Answer("${system.name} steht unter Kontrolle von $controller ($situation).")
            }
        }
    }

    private fun publicAnswer(w: WorldState, person: Person, reading: Reading): Answer? {
        val council = person.id == CanonicalNpcCatalog.OBI_WAN && reading.what == COUNCIL_REQUEST
        return when {
            reading.intent in DATES && ContactDecision.canMeet(w, person) -> {
                val subject = if (council) "Vorgespräch zum Jedi-Rat" else "Dienstgespräch"
                val proposal = offer(w, person, reading.moment, subject)
                if (proposal == null) Answer("Für einen Termin fehlen Zeit oder eine erreichbare Anreise. Bitte schlagen Sie einen späteren Zeitpunkt vor.")
                else Answer(if (council) "Ich kann ein Vorgespräch anbieten. Über eine Anhörung entscheidet der Rat." else
                    "Für ein Dienstgespräch kann ich Ihnen folgenden Termin anbieten.", proposal)
            }
            reading.intent in DATES -> Answer(if (council)
                "Für eine Ratsanhörung braucht es ein Anliegen aus dem Ordensdienst. Bitte klären Sie Ihr Anliegen zunächst mit Ihrer Dienststelle."
                else "Meine Dienststelle vergibt Termine nach Auftrag und Dringlichkeit. Derzeit kann ich Ihnen keinen anbieten.")
            reading.intent == Intent.REINFORCE && leads(w, person) == null ->
                Answer("Über diesen Kanal steht kein Verband unter meinem Mandat. Richten Sie die Anfrage an ein zuständiges verbündetes Kommando.")
            reading.intent in setOf(Intent.NEWS, Intent.FRONT, Intent.ECONOMY, Intent.DIPLOMACY, Intent.CAREER, Intent.GREETING, Intent.FAREWELL, Intent.THANKS) -> null
            reading.intent == Intent.HELP -> Answer("Über diesen Dienstkanal sind öffentliche Lageberichte und berufliche Gesprächsanfragen möglich.")
            reading.intent.official -> null // Existing rights and fleet ownership are checked by the order desk.
            else -> Answer("Über die öffentliche Adresse beantworte ich dienstliche Fragen. Was ist Ihr Anliegen?")
        }
    }

    private const val COUNCIL_REQUEST = "Jedi-Rat"

    private fun sentence(text: String) = text.trim().let { if (it.endsWith(".") || it.endsWith("!") || it.endsWith("?")) it else "$it." }
    private fun ships(n: Int) = if (n == 1) "ein Schiff" else "$n Schiffe"
    internal fun leads(w: WorldState, p: Person) = w.commands.firstOrNull { w.independent(it) && w.leaderOf(it)?.id == p.id }
    fun hurt(w: WorldState, p: Person) = p.memories.any { it.otherId == w.playerId && it.impact < 0 && w.hour - it.hour < 14 * 24 }

    /** How somebody feels about the player at the moment and why, in one sentence. Only what has really happened counts. */
    fun mood(w: WorldState, person: EntityId): String? {
        val p = w.peopleById[person] ?: return null
        val recent = p.memories.filter { it.otherId == w.playerId && w.hour - it.hour < 14 * 24 }
        return when {
            p.id in w.captivity -> "In Gefangenschaft. Eine Nachricht kommt nicht an."
            hurt(w, p) -> "Verletzt seit dem ${date(recent.last { it.impact < 0 }.hour)} Eine Entschuldigung oder etwas Zeit hilft."
            p.condition.health < 60 -> "Angeschlagen und in Behandlung."
            p.condition.stress >= 70 -> "Erschöpft. Ein freier Abend würde guttun."
            recent.any { it.impact >= 3 } -> "Gut gestimmt seit dem ${date(recent.last { it.impact >= 3 }.hour)}"
            bond(w, p.id)?.let { it.rivalry >= 40 } == true -> "Auf Abstand. Ihr seht vieles verschieden."
            bond(w, p.id) != null -> "Ausgeglichen."
            else -> null
        }
    }

    /** What both have been through, newest first. */
    fun shared(w: WorldState, person: EntityId): List<CharacterMemory> = MemoryEngine.shared(w, person)

    internal fun date(hour: Long) = GalacticCalendar.date(hour).let { "${it.day}.${it.month}." }

    private fun location(w: WorldState, p: Person): Pair<String, String> {
        val journey = w.journeys.find { it.personId == p.id }
        val fleet = w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[p.aboard]
        return when {
            journey != null -> "place.travel" to w.system(journey.legs.last()).name
            fleet?.voyage != null -> "place.travel" to w.system(fleet.voyage!!.legs.last()).name
            w.together(w.playerId, p.id) -> "place.here" to w.system(p.locationId).name
            else -> "place.away" to w.system(p.locationId).name
        }
    }

    private fun task(w: WorldState, c: SectorCommand): String = c.campaign?.let { "Auftrag: ${it.kind.label} ${w.system(it.target).name}." } ?: if (w.hour < c.restUntil) "Wir frischen gerade auf." else "Zurzeit liegt kein Auftrag vor."

    private fun status(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        fun figures(ship: Ship) = arrayOf("ship" to ship.name, "hull" to "${ship.condition}", "stock" to "${ship.stock}", "ready" to "${ship.readiness}")
        val asked = w.ships.find { it.id == r.ship }?.takeIf { w.fleet(it.fleetId).factionId == p.factionId }
        if (asked != null && (w.attended(w.fleet(asked.fleetId)) || asked.commanderId == p.id)) return say("status.ship", figures(asked))
        val command = leads(w, p)
        if (command != null) {
            val fleets = WarDesk.fleets(w, command)
            return say("status.command", arrayOf("command" to command.name, "ships" to ships(fleets.sumOf { w.shipsByFleet[it.id].orEmpty().size }), "fleets" to if (fleets.size == 1) "einem Verband" else "${fleets.size} Verbänden", "task" to task(w, command)))
        }
        val own = w.ships.find { it.commanderId == p.id }
        if (own != null && r.fleet == null) return say("status.ship", figures(own))
        val fleet = w.fleetsById[r.fleet] ?: w.fleets.firstOrNull { w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() }
        if (fleet != null && staff(w).any { it.id == p.id }) return say("status.staff", fleetFacts(w, fleet))
        return say("status.none", emptyArray())
    }

    private fun fleetFacts(w: WorldState, fleet: Fleet): Array<Pair<String, String>> = w.shipsByFleet[fleet.id].orEmpty().let { list ->
        arrayOf("fleet" to fleet.name, "ships" to ships(list.size), "ready" to "${if (list.isEmpty()) 0 else list.sumOf { it.readiness } / list.size}", "stock" to "${list.minOfOrNull { it.stock } ?: 0}",
            "place" to (fleet.voyage?.let { "unterwegs nach ${w.system(it.legs.last()).name}" } ?: w.system(fleet.systemId).name))
    }

    /** The strategic situation in one or two sentences, from the state of the map. */
    fun front(w: WorldState): String {
        val own = w.player.factionId
        val lost = w.systems.filter { it.ownerId == own && it.controllerId != own }
        val taken = w.systems.filter { it.ownerId != own && it.controllerId == own }
        val shut = w.blockades.keys.filter { w.system(it).controllerId == own }.map { w.system(it).name }
        val parts = listOfNotNull(
            shut.takeIf { it.isNotEmpty() }?.let { "Der Gegner sperrt den Orbit von ${it.joinToString(" und ")}" },
            lost.takeIf { it.isNotEmpty() }?.let { "${it.take(3).joinToString(", ") { s -> s.name }}${if (it.size > 3) " und ${it.size - 3} weitere" else ""} ${if (it.size == 1) "ist" else "sind"} verloren" },
            taken.takeIf { it.isNotEmpty() }?.let { "Wir halten zusätzlich ${it.take(3).joinToString(", ") { s -> s.name }}${if (it.size > 3) " und ${it.size - 3} weitere" else ""}" },
        )
        return if (parts.isEmpty()) "Die Front ist ruhig, keine Seite hat Boden verloren." else parts.joinToString(". ") + "."
    }

    /** Real events of some weight, the newest first. People know what is in the chronicle, nothing more. */
    private fun stories(w: WorldState): List<WorldEvent> = w.chronicle.recent.asReversed().take(120)
        .filter { it.kind in setOf(EventKind.TERRITORY, EventKind.OFFENSIVE, EventKind.BLOCKADE, EventKind.CASUALTY, EventKind.PROMOTION, EventKind.CRISIS) && w.hour - it.hour < 14 * 24 && it.people.none { p -> p in w.hidden || p == w.playerId } }
    private fun news(w: WorldState): WorldEvent? = stories(w).let { list -> list.firstOrNull { it.kind == EventKind.TERRITORY && w.hour - it.hour < 72 } ?: list.firstOrNull() }

    /** Looks for what really is wrong, in the order in which a careful officer would. */
    internal fun advice(w: WorldState, p: Person): String {
        val ships = w.fleets.filter { w.attended(it) }.flatMap { w.shipsByFleet[it.id].orEmpty() }
        val official = staff(w).any { it.id == p.id } || leads(w, p) != null || supervisors(w).any { it.id == p.id }
        if (!official || ships.isEmpty()) return when {
            w.player.condition.stress >= 55 -> "Eine Nacht schlafen, dann weitersehen. Müde Entscheidungen sind selten gut."
            w.service.active?.takeUnless { it.phase.terminal } != null -> "Bring erst „${w.service.active!!.title}“ zu Ende. Danach ist der Kopf frei."
            else -> "Such den nächsten kleinen Schritt, nicht die große Antwort."
        }
        val low = ships.filter { it.stock < 40 }.minByOrNull { it.stock }
        val hurt = ships.filter { it.damage >= 30 && it.condition < 85 }.maxByOrNull { it.damage }
        val shut = w.blockades.keys.map(w::system).filter { it.controllerId == w.player.factionId }.maxByOrNull { it.strategicValue }
        val yard = w.shipyards.firstOrNull { w.canCommission(w.playerId, it) && w.activeOrdersAt(it.id).size < it.slots && w.autonomous(it.organizationId) == null }
        return when {
            low != null -> "Zuerst versorgen. ${low.name} liegt bei ${low.stock} Prozent Vorrat."
            hurt != null -> "${hurt.name} gehört in die Werft, Hülle ${hurt.condition} Prozent. Danach erst der nächste Einsatz."
            shut != null -> "Der Orbit von ${shut.name} ist gesperrt. Solange das so bleibt, steht dort die Versorgung still."
            w.service.active?.phase?.terminal == true -> "Der Bericht zu „${w.service.active!!.title}“ ist noch offen."
            yard != null && w.account.balance.credits > 12_000 -> "${yard.name} hat freie Plätze. Schiffe, die wir heute nicht bauen, fehlen in zwei Wochen."
            else -> "Nichts drängt. Das ist die Zeit für Ausbildung und Wartung."
        }
    }

    private fun memory(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val own = w.fleets.filter { w.attended(it) }.map { it.id }.toSet()
        val ship = w.ships.find { it.commanderId == p.id }
        val battle = w.battleReports.lastOrNull { b -> (b.attackerFleetIds + b.defenderFleetIds).any { it in own } && b.staff.any { it.id == ship?.id } }
        val shared = p.memories.lastOrNull { it.otherId == w.playerId && it.impact > 0 }
        if (battle != null && battle.endHour >= (shared?.hour ?: 0)) return say("memory.battle", arrayOf("battle" to "${w.system(battle.systemId).name}, am ${date(battle.endHour)}",
            "outcome" to if (battle.victorFactionId == w.player.factionId) "Wir haben den Orbit gehalten." else "Wir sind nicht alle zurückgekommen, wie wir losgeflogen sind.")).copy(cause = battle.battleId)
        if (shared?.note != null) return say("memory.note", arrayOf("date" to date(shared.hour), "note" to shared.note!!))
        return if (shared != null) say("memory.shared", arrayOf("date" to date(shared.hour))) else say("memory.none", emptyArray())
    }

    private fun promotion(w: WorldState, p: Person, days: Int) = w.chronicle.recent.lastOrNull { it.kind == EventKind.PROMOTION && p.id in it.people && w.hour - it.hour <= days * 24 }

    private fun career(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val held = w.membershipsByPerson[p.id].orEmpty().mapNotNull { m -> w.ranksById[m.rankId]?.let { m to it } }.maxByOrNull { it.second.level } ?: return say("career.civil", arrayOf("duty" to p.duty))
        val (membership, rank) = held
        if (rank.track == ServiceTrack.WORK || rank.track == ServiceTrack.CIVIL && rank.level == 1) return say("career.civil", arrayOf("duty" to p.duty))
        val next = w.ranks.firstOrNull { it.track == rank.track && it.level == rank.level + 1 }
        val wait = next?.let { (it.serviceHours - (w.hour - membership.joinedHour)) / 24 }
        return say("career", arrayOf("rank" to rank.name, "duty" to p.duty, "next" to when { next == null -> "Höher geht es nicht mehr."; wait!! > 0 -> "Für ${next.name} fehlen mir noch $wait Tage Dienstzeit."
            p.condition.experience < next.experience -> "Für ${next.name} fehlt mir noch Erfahrung."; else -> "${next.name} ist in Reichweite." }))
    }

    // ---- meetings --------------------------------------------------------------------------------------------------

    private val evenings = listOf("ein Abendessen", "ein Spaziergang", "ein Glas in der Offiziersmesse", "eine Stunde ohne Dienstgespräche")
    private val workouts = listOf("eine Trainingsstunde", "ein gemeinsamer Lauf")

    private fun slot(w: WorldState): Long { val evening = w.hour / 24 * 24 + 19; return if (evening - w.hour >= 2) evening else evening + 24 }
    fun moment(w: WorldState, hour: Long): String = when (hour / 24 - w.hour / 24) { 0L -> "heute um ${hour % 24} Uhr"; 1L -> "morgen um ${hour % 24} Uhr"; else -> "am ${date(hour)} um ${hour % 24} Uhr" }

    /** The hour that fits best with what was asked: the wanted day and hour, otherwise the next free evening. */
    private fun appointment(w: WorldState, moment: Moment): Long {
        val today = w.hour / 24 * 24
        val clock = moment.clock ?: 19
        val wanted = today + (moment.day ?: 0) * 24 + clock
        return if (moment.day == null && moment.clock == null) slot(w) else if (wanted - w.hour >= 2) wanted else wanted + 24
    }

    /** Hours the player needs to get there, 0 at the same place, null when there is no way in time. */
    private fun journey(w: WorldState, place: EntityId): Int? = if (w.player.locationId == place && !w.travelling(w.playerId)) 0 else (TravelRules.quote(w, w.playerId, place) as? Quote.Available)?.value?.hours

    /** A proposal this person can keep: they are free at that hour, and the player can be there. */
    private fun offer(w: WorldState, p: Person, moment: Moment, wish: String?): ChatProposal? {
        val hour = appointment(w, moment)
        if (p.id in w.captivity || w.playerId in w.captivity || w.travelling(p.id)) return null
        val fleet = w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[p.aboard]
        if (fleet != null && (fleet.voyage != null || w.inBattle(fleet))) return null
        val way = journey(w, p.locationId) ?: return null
        if (w.hour + way > hour) return null
        val list = if (friend(w, p.id)) evenings else workouts + evenings.take(1)
        // During the day a superior or an officer has a talk to offer, not a run.
        val what = wish ?: if (!friend(w, p.id) && moment.clock in 8..17) "ein Gespräch" else list[Math.floorMod(p.id.value.hashCode() + (w.hour / 24).toInt(), list.size)]
        return ChatProposal(ProposalKind.MEETING, "${what.replaceFirstChar { it.uppercase() }} · ${moment(w, hour)} · ${w.system(p.locationId).name}" + if (way > 0) " · Anreise $way Stunden" else "", p.id, p.locationId, hour = hour, untilHour = hour - way, note = what)
    }

    /** Two people who can meet without a journey agree on a time. Null when that is not possible at the moment. */
    internal fun agree(w: WorldState, person: EntityId, what: String): Pair<WorldState, Rendezvous>? {
        val p = w.peopleById[person] ?: return null
        if (w.rendezvous.any { it.personId == person }) return null
        val offer = offer(w, p, Moment(), what)?.takeIf { p.locationId == w.player.locationId && !w.travelling(w.playerId) } ?: return null
        val date = Rendezvous(EntityId("date.run.${w.nextId}"), person, checkNotNull(offer.hour), checkNotNull(offer.target), what, Chats.direct(person))
        return w.copy(nextId = w.nextId + 1, rendezvous = w.rendezvous + date) to date
    }

    /** Too far apart for an evening. A friend or partner without a post to hold sets out, if the player is somewhere they can reach. */
    private fun visit(w: WorldState, p: Person, wish: String?): Pair<ChatProposal, TravelRules.Trip>? {
        if (!friend(w, p.id) || p.id in w.captivity || w.playerId in w.captivity || w.travelling(w.playerId) || w.ships.any { it.commanderId == p.id } || ServicePosts.current(w, p.id) != null) return null
        if (w.fleetsById[w.player.aboard]?.voyage != null || MilitaryRules.isHostileFaction(w, p.factionId, w.system(w.player.locationId).controllerId)) return null
        val trip = (TravelRules.quote(w, p.id, w.player.locationId) as? Quote.Available)?.value?.takeIf { it.hours <= VISIT } ?: return null
        val there = w.hour + trip.hours
        val hour = (there / 24 * 24 + 19).let { if (it - there >= 3) it else it + 24 }
        val what = wish ?: evenings[Math.floorMod(p.id.value.hashCode() + (w.hour / 24).toInt(), evenings.size)]
        return ChatProposal(ProposalKind.MEETING, "${what.replaceFirstChar { it.uppercase() }} · ${moment(w, hour)} · ${w.system(w.player.locationId).name} · ${p.name.substringBefore(' ')} reist an", p.id, w.player.locationId, hour = hour, untilHour = w.hour + 24, note = what) to trip
    }

    private fun offer(w: WorldState, p: Person): ChatProposal = offer(w, p, Moment(), null) ?: slot(w).let { hour -> ChatProposal(ProposalKind.MEETING, "${evenings[0].replaceFirstChar { it.uppercase() }} · ${moment(w, hour)} · ${w.system(p.locationId).name}", p.id, p.locationId, hour = hour, untilHour = hour, note = evenings[0]) }

    private fun meeting(w: WorldState, p: Person, r: Reading, cold: Answer, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        w.rendezvous.find { it.personId == p.id }?.let { return say("meet.already", arrayOf("when" to moment(w, it.hour))) }
        val bond = bond(w, p.id)
        if (bond == null || bond.sympathy < 12 && !friend(w, p.id) || hurt(w, p) && bond.sympathy < 40) return cold
        val offer = offer(w, p, r.moment, r.what) ?: run {
            val trip = if (r.moment.day == 0) null else visit(w, p, r.what)?.first
            return if (trip == null) say("meet.away", arrayOf("place" to w.system(p.locationId).name))
                else say("meet.visit", arrayOf("place" to w.system(p.locationId).name, "when" to moment(w, trip.hour!!), "where" to w.system(trip.target!!).name)).copy(proposal = trip)
        }
        return say("meet.offer", arrayOf("what" to offer.note!!, "with" to offer.note!!.replace(Regex("^ein "), "einem ").replace(Regex("^eine "), "einer ").replace(Regex("^einem (ruhiges|gemeinsamer) "), "einem \$1 ").replace("ruhiges", "ruhigen").replace("gemeinsamer", "gemeinsamen"), "when" to moment(w, offer.hour!!), "place" to w.system(p.locationId).name)).copy(proposal = offer)
    }

    /** Prepares shared duty for the wanted time, or names the next hour that works. The plan itself decides what is possible. */
    private fun duty(w: WorldState, p: Person, kind: ServiceDateKind, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        if (ServiceDesk.allowed(w, p.id, kind) != null) return say("service.not", arrayOf("what" to kind.label))
        if (p.condition.stress >= 75) return say("service.tired", emptyArray())
        val today = w.hour / 24 * 24
        val clock = r.moment.clock
        val wanted = if (r.moment == Moment()) w.hour + 1 else today + (r.moment.day ?: 0) * 24 + (clock ?: if (r.moment.day == 0) (w.hour % 24).toInt() + 1 else 9)
        // An hour that has already passed today means the next day, as in ordinary speech.
        val asked = if (wanted > w.hour) wanted else wanted + 24
        // Nobody offers a lesson at one in the morning, although the plan would allow it.
        val hour = (asked..asked + 96).firstOrNull { (it == asked || it % 24 in 7..21) && ServiceDesk.check(w, p.id, kind, it) == null } ?: ServiceDesk.slot(w, p.id, kind, asked) ?: return if (!w.together(w.playerId, p.id)) say("service.away", arrayOf("place" to w.system(p.locationId).name)) else say("service.full", emptyArray())
        val focus = r.focus ?: w.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.studentId == p.id }?.plan?.firstOrNull { !it.completed }?.focus
        val lesson = focus.takeIf { kind == ServiceDateKind.LESSON }
        val what = listOfNotNull(kind.label, lesson?.label).joinToString(", ")
        return say(if (hour == asked) "service.offer" else "service.other", arrayOf("what" to what, "when" to moment(w, hour))).copy(proposal = service(w, p, kind, lesson, hour))
    }

    private fun service(w: WorldState, p: Person, kind: ServiceDateKind, focus: MentoringFocus?, hour: Long) = ChatProposal(ProposalKind.SERVICE,
        listOfNotNull(kind.label, focus?.label, moment(w, hour), "${kind.hours} Std.").joinToString(" · "), p.id, hour = hour, untilHour = hour - 1, service = kind, focus = focus)

    private fun postpone(w: WorldState, p: Person, r: Reading, cold: Answer, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        // "Geht auch später?" about a proposal that is still open: the same evening, two hours on.
        val asked = w.chats.firstOrNull { it.id == Chats.direct(p.id) }?.messages?.lastOrNull { it.proposal?.state == ProposalState.OPEN && it.proposal?.kind == ProposalKind.MEETING }?.proposal
        if (asked != null && r.moment == Moment() && w.rendezvous.none { it.personId == p.id }) {
            val shift = r.shift ?: 2; val clock = ((asked.hour!! % 24).toInt() + shift).coerceIn(6, 22)
            offer(w, p, Moment((asked.hour!! / 24 - w.hour / 24).toInt(), clock), asked.note)?.takeIf { if (shift > 0) it.hour!! > asked.hour!! else it.hour!! < asked.hour!! }
                ?.let { return say(if (shift > 0) "meet.offer.later" else "meet.offer.earlier", arrayOf("when" to moment(w, it.hour!!))).copy(proposal = it) }
            if (shift < 0) return say("meet.offer.stays", arrayOf("when" to moment(w, asked.hour!!)))
        }
        val date = w.rendezvous.find { it.personId == p.id } ?: return if (r.moment == Moment()) say("meet.none", emptyArray()) else meeting(w, p, r, cold, say)
        if (date.moves >= 2) return say("meet.move.no", arrayOf("when" to moment(w, date.hour)))
        val wanted = if (r.moment == Moment() && r.shift != null) Moment((date.hour / 24 - w.hour / 24).toInt(), ((date.hour % 24).toInt() + r.shift).coerceIn(6, 22)) else if (r.moment == Moment()) Moment((date.hour / 24 - w.hour / 24).toInt() + 1, (date.hour % 24).toInt()) else if (r.moment.clock == null) r.moment.copy(clock = (date.hour % 24).toInt()) else r.moment
        val offer = offer(w, p, wanted, date.what) ?: return say("meet.away", arrayOf("place" to w.system(p.locationId).name))
        return say("meet.move", arrayOf("when" to moment(w, offer.hour!!), "what" to date.what)).copy(proposal = offer)
    }

    /** Taking back an appointment costs nothing if it happens in time, and a little sympathy if it does not. */
    private fun cancel(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val date = w.rendezvous.find { it.personId == p.id } ?: return say("meet.none", emptyArray())
        val late = date.hour - w.hour < 6
        return say(if (late) "meet.cancel.late" else "meet.cancel", arrayOf("when" to moment(w, date.hour))).copy(change = { called(it, date, late) })
    }
    private fun called(w: WorldState, date: Rendezvous, late: Boolean) = w.copy(rendezvous = w.rendezvous - date, relationships = if (!late) w.relationships else w.relationships.map { b -> if (b.from == date.personId && b.to == w.playerId) b.copy(sympathy = (b.sympathy - 2).coerceAtLeast(0)) else b })
        .recordEvent(EventKind.RELATIONSHIP, date.id, "Verabredung", "${w.player.name} sagt eine Verabredung mit ${w.peopleById.getValue(date.personId).name} ab", setOf(date.personId, w.playerId), systemId = date.systemId)

    /** The same two decisions from the calendar, without writing a message. */
    internal fun change(w: WorldState, order: SocietyOrder.Appointment): OrderResult {
        val date = w.rendezvous.find { it.id == order.date } ?: return OrderResult.Refused(Rejection.INVALID)
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        val p = w.peopleById.getValue(date.personId)
        fun tell(x: WorldState, key: String, vararg facts: Pair<String, String>) = add(x, date.chatId, p.id, speak(x, date.chatId, p, key, facts.toMap()))
        if (!order.postpone) return OrderResult.Applied(tell(called(w, date, date.hour - w.hour < 6), if (date.hour - w.hour < 6) "meet.cancel.late" else "meet.cancel", "when" to moment(w, date.hour)))
        if (date.moves >= 2) return OrderResult.Refused(Rejection.COOLDOWN)
        val offer = offer(w, p, Moment((date.hour / 24 - w.hour / 24).toInt() + 1, (date.hour % 24).toInt()), date.what) ?: return OrderResult.Refused(Rejection.NOT_PRESENT)
        val moved = date.copy(hour = offer.hour!!, systemId = offer.target!!, moves = date.moves + 1)
        return OrderResult.Applied(tell(w.copy(rendezvous = w.rendezvous.map { if (it.id == date.id) moved else it }), "meet.accepted", "when" to moment(w, moved.hour), "place" to w.system(moved.systemId).name))
    }

    // ---- private life ----------------------------------------------------------------------------------------------

    /** What somebody has before them, put together from their real ship, orders, appointments and condition. */
    internal fun plans(w: WorldState, p: Person): String {
        val ship = w.ships.find { it.commanderId == p.id }
        val fleet = ship?.let { w.fleet(it.fleetId) } ?: w.fleetsById[p.aboard]
        val command = leads(w, p)
        return listOfNotNull(
            w.rendezvous.find { it.personId == p.id }?.let { "${moment(w, it.hour).replaceFirstChar { c -> c.uppercase() }} sehen wir uns, darauf freue ich mich" },
            if (p.condition.health < 60) "Erst einmal gesund werden, sagen die Ärzte" else null,
            w.journeys.find { it.personId == p.id }?.let { "Ankunft auf ${w.system(it.legs.last()).name} in ${it.arrivalHour - w.hour} Stunden" },
            fleet?.voyage?.let { "In ${it.arrivalHour - w.hour} Stunden erreichen wir ${w.system(it.legs.last()).name}" },
            ship?.takeIf { w.inRepair(it) }?.let { "Die ${it.name} liegt in der Werft, ich stehe daneben und warte" },
            command?.campaign?.let { "${it.kind.label} ${w.system(it.target).name}, das bestimmt gerade alles" },
            w.groundFormations.find { it.commanderId == p.id }?.let { f -> w.trainingOrders.filter { it.targetFormationId == f.id }.size.takeIf { it > 0 }?.let { n -> "Wir bekommen ${if (n == 1) "einen neuen Trupp" else "$n neue Trupps"}, die wollen eingewiesen werden" } },
        ).take(2).ifEmpty { listOf("Dienst wie immer: ${p.duty}", "Am Abend habe ich nichts vor") }.joinToString(". ") + "."
    }

    private fun available(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val fleet = w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[p.aboard]
        val back = listOfNotNull(fleet?.voyage?.arrivalHour, w.journeys.find { it.personId == p.id }?.arrivalHour).maxOrNull()
        val command = leads(w, p)
        return when {
            command?.campaign != null -> say("free.command", arrayOf("place" to w.system(command.campaign!!.target).name))
            command != null && w.hour < command.restUntil -> say("free.rest", arrayOf("when" to moment(w, command.restUntil)))
            back != null -> say("free.later", arrayOf("when" to moment(w, back)))
            w.rendezvous.any { it.personId == p.id } -> say("meet.already", arrayOf("when" to moment(w, w.rendezvous.first { it.personId == p.id }.hour)))
            else -> say("free.now", arrayOf("when" to moment(w, slot(w))))
        }
    }

    private fun relation(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val b = bond(w, p.id) ?: return say("relation.new", emptyArray())
        val last = p.memories.lastOrNull { it.otherId == w.playerId && it.note != null && it.impact > 0 }
        return when {
            hurt(w, p) -> say("relation.hurt", emptyArray())
            partner(w, p.id) -> say("relation.partner", emptyArray())
            last != null && (friend(w, p.id) || b.trust >= 45) -> say("relation.shared", arrayOf("note" to last.note!!))
            friend(w, p.id) -> say("relation.friend", emptyArray())
            b.rivalry >= 40 -> say("relation.rival", emptyArray())
            b.respect >= 45 || b.trust >= 45 -> say("relation.respect", emptyArray())
            else -> say("relation.new", emptyArray())
        }
    }

    /** Such a question is never settled by a message. It belongs to a meeting, between adults, and either side may say no. */
    private fun propose(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val b = bond(w, p.id)
        val adults = GalacticCalendar.age(p, w.hour) >= 18 && GalacticCalendar.age(w.player, w.hour) >= 18
        return when {
            partner(w, p.id) -> say("propose.already", emptyArray())
            !adults || w.playerId in w.captivity || b == null || RelationshipType.FAMILY in b.types -> say("propose.no", emptyArray())
            b.affection >= 30 && b.trust >= 35 -> say("propose.person", emptyArray())
            else -> say("propose.no", emptyArray())
        }
    }

    /** A taste, not an event. It follows from the character and never changes. */
    internal fun hobby(p: Person): String {
        val list = when (Voices.tone(p)) {
            Tone.WARM -> listOf("kochen, am liebsten für andere", "Briefe von Hand schreiben", "alte Lieder sammeln", "auf Märkten herumlaufen und nichts kaufen")
            Tone.BRISK -> listOf("laufen, bis der Kopf leer ist", "Holoschach, und zwar um zu gewinnen", "Maschinen zerlegen und wieder zusammensetzen", "klettern, wo es geht")
            Tone.CALM -> listOf("lesen, wenn es still ist", "Sternkarten zeichnen", "einen kleinen Garten pflegen, so klein wie eine Kiste", "lange Spaziergänge ohne Ziel")
        }
        return list[Math.floorMod(p.id.value.hashCode(), list.size)]
    }

    // ---- other people and undertakings -----------------------------------------------------------------------------

    private fun knows(w: WorldState, p: Person, other: Person) = other.factionId == p.factionId && (other.important || w.relationshipsByPerson[p.id].orEmpty().any { it.to == other.id } || w.membershipsByPerson[p.id].orEmpty().map { it.organizationId }.intersect(w.membershipsByPerson[other.id].orEmpty().map { it.organizationId }.toSet()).isNotEmpty())

    private fun opinion(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val other = r.person?.let { w.peopleById[it] } ?: return if (r.system != null || chatTopic(r)) say("front", arrayOf("front" to front(w))) else say("about.whom", emptyArray())
        if (other.id == p.id) return relation(w, p, say)
        val b = w.relationshipsByPerson[p.id].orEmpty().find { it.to == other.id }
        val name = arrayOf("who" to other.name)
        return when {
            other.factionId != p.factionId -> say("opinion.enemy", name)
            b == null -> say(if (knows(w, p, other)) "opinion.known" else "opinion.unknown", arrayOf("who" to other.name, "duty" to other.duty))
            b.rivalry >= 35 || b.trust < 20 -> say("opinion.bad", name)
            b.trust >= 45 || b.respect >= 50 -> say("opinion.good", name)
            else -> say("opinion.known", arrayOf("who" to other.name, "duty" to other.duty))
        }
    }
    private fun chatTopic(r: Reading) = r.fleet != null

    private fun who(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val other = r.person?.let { w.peopleById[it] } ?: r.ship?.let { id -> w.ships.find { it.id == id }?.commanderId?.let { w.peopleById[it] } } ?: r.system?.let { s -> w.commands.firstOrNull { it.home == s }?.let { w.leaderOf(it) } } ?: return say("about.whom", emptyArray())
        if (other.factionId != p.factionId || !knows(w, p, other)) return say("opinion.unknown", arrayOf("who" to other.name))
        val post = w.appointmentsByPerson[other.id].orEmpty().firstOrNull { it.active(w.hour) }?.let { w.positionsById[it.positionId]?.name }
        return say("who", arrayOf("who" to other.name, "duty" to (post ?: other.duty)))
    }

    private fun whereabouts(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        r.ship?.let { id -> w.ships.find { it.id == id } }?.let { ship ->
            val fleet = w.fleet(ship.fleetId)
            return if (fleet.factionId != p.factionId) say("where.enemy", arrayOf("who" to "die ${ship.name}")) else say("where.ship", arrayOf("ship" to ship.name, "place" to (fleet.voyage?.let { "auf dem Weg nach ${w.system(it.legs.last()).name}" } ?: "bei ${w.system(fleet.systemId).name}")))
        }
        val other = r.person?.let { w.peopleById[it] } ?: return say("about.whom", emptyArray())
        if (other.id == p.id) return location(w, p).let { (key, place) -> say(key, arrayOf("place" to place)) }
        val case = Custody.of(w, other.id)
        val name = "who" to other.name
        return when {
            case != null && other.factionId == p.factionId -> if (case.known(w.hour)) say("where.held", arrayOf(name, "place" to w.system(case.systemId).name)) else say("where.missing", arrayOf(name))
            other.factionId != p.factionId -> say("where.enemy", arrayOf(name))
            !knows(w, p, other) -> say("where.unknown", arrayOf(name))
            else -> location(w, other).let { (key, place) -> say("where.person", arrayOf(name, "place" to if (key == "place.travel") "unterwegs nach $place" else "auf $place")) }
        }
    }

    private fun official(w: WorldState, p: Person) = staff(w).any { it.id == p.id } || leads(w, p) != null || supervisors(w).any { it.id == p.id }

    private fun undertaking(w: WorldState, p: Person, r: Reading): JointOperation? {
        val all = w.jointOperations.filter { it.factionId == w.player.factionId && (it.open || w.hour - (it.endHour ?: 0) < 30 * 24) }
        val wanted = r.system?.let { s -> all.filter { it.target == s } } ?: all
        return wanted.sortedWith(compareByDescending<JointOperation> { it.open }.thenByDescending { it.commanderId == w.playerId || it.commanderId == p.id }.thenByDescending { it.startHour }).firstOrNull()
    }

    private fun operation(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val op = undertaking(w, p, r)
        if (op == null) {
            val duty = w.service.active?.takeUnless { it.phase.terminal }
            return if (duty != null && r.system == null) say("op.duty", arrayOf("duty" to duty.title)) else say("op.none", emptyArray())
        }
        val facts = arrayOf("battle" to op.name, "place" to w.system(op.target).name)
        if (!official(w, p)) return say(if (op.open) "op.heard" else "op.heard.over", facts + ("outcome" to (op.report?.outcome?.label ?: "")))
        return if (op.open) say("op.running", facts + ("note" to op.phase.label) + ("next" to OperationDesk.next(w, op).text)).copy(cause = op.id) else say("op.closed", facts + ("outcome" to op.report!!.outcome.label) + ("reason" to op.report!!.cause)).copy(cause = op.id)
    }

    private fun outcome(w: WorldState, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val own = w.fleets.filter { w.attended(it) }.map { it.id }.toSet()
        val space = w.battleReports.lastOrNull { (it.attackerFleetIds + it.defenderFleetIds).any { f -> f in own } }
        val ground = w.groundReports.lastOrNull { g -> g.formations.any { id -> w.formationsById[id]?.let { w.canCommandGround(w.playerId, it) } == true } }
        if (space == null && ground == null) return say("outcome.none", emptyArray())
        if (ground != null && ground.endHour >= (space?.endHour ?: 0)) {
            val attacked = ground.attackerFactionId == w.player.factionId
            val won = ground.victorFactionId == w.player.factionId
            return say(if (won) "outcome.won" else if (ground.victorFactionId == null) "outcome.open" else "outcome.lost", arrayOf("place" to w.system(ground.systemId).name, "note" to "${(if (attacked) ground.attackerLosses else ground.defenderLosses).let { if (it == 0) "Kein Trupp ging verloren" else if (it == 1) "Ein Trupp fehlt" else "$it Trupps fehlen" }}, ${if (attacked) ground.attackerWounded else ground.defenderWounded} Verwundete")).copy(cause = ground.operationId)
        }
        val report = checkNotNull(space)
        val lost = if (report.attackerFactionId == w.player.factionId) report.attackerShipsBefore - report.attackerShipsAfter else report.defenderShipsBefore - report.defenderShipsAfter
        return say(if (report.victorFactionId == w.player.factionId) "outcome.won" else if (report.victorFactionId == null) "outcome.open" else "outcome.lost", arrayOf("place" to w.system(report.systemId).name, "note" to if (lost <= 0) "Alle Schiffe sind noch da" else "Wir haben ${ships(lost)} verloren")).copy(cause = report.battleId)
    }

    // ---- what was meant by a short word ----------------------------------------------------------------------------

    private fun why(w: WorldState, chat: Chat, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val topic = Intent.entries.find { it.name == chat.topic }
        if (topic == Intent.TALK) return if (chat.context.theme == "ready") Talk.answer(w, chat, p, Reading(Intent.TALK, theme = "against"), say) else say("talk.why", emptyArray())
        val reason = when (topic) {
            Intent.WELLBEING, Intent.COMFORT -> when {
                p.condition.health < 70 -> w.chronicle.recent.lastOrNull { it.kind == EventKind.CASUALTY && p.id in it.people }?.let { "Mich hat es erwischt, am ${date(it.hour)}" } ?: "Die Verletzung braucht ihre Zeit"
                p.condition.stress >= 50 -> w.battleReports.lastOrNull { b -> w.hour - b.endHour < 20 * 24 && b.staff.any { s -> w.ships.any { it.id == s.id && it.commanderId == p.id } } }?.let { "${w.system(it.systemId).name} steckt mir noch in den Knochen" } ?: "Zu viel Dienst und zu wenig Schlaf"
                p.condition.morale < 40 -> "Es gab in letzter Zeit wenig, worauf man sich freuen konnte"
                else -> p.memories.lastOrNull { it.impact > 0 && it.note != null }?.let { "Ich zehre noch davon: ${it.note}" } ?: "Es gibt keinen besonderen Grund. Auch das ist schön"
            }
            Intent.MEET, Intent.POSTPONE, Intent.AVAILABLE -> when { w.travelling(p.id) || w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId).voyage } != null -> "Ich bin unterwegs und kann vorher nicht weg"; !w.together(w.playerId, p.id) -> "Ich bin auf ${w.system(p.locationId).name}, und bis dahin ist es ein Stück"; (bond(w, p.id)?.sympathy ?: 0) < 12 -> "Wir kennen uns einfach noch nicht gut genug"; else -> "Mein Dienstplan lässt nichts anderes zu" }
            Intent.REINFORCE -> leads(w, p)?.let { task(w, it) } ?: "Ich habe keine Schiffe, über die ich entscheiden könnte"
            Intent.FRONT, Intent.NEWS, Intent.OPERATION -> w.operations.lastOrNull()?.note?.let { "Weil zuletzt Folgendes passiert ist: $it" } ?: "Weil beide Seiten ihre Kräfte sammeln"
            Intent.ADVICE -> "Weil ich in den Meldungen nichts Dringenderes sehe"
            Intent.RELATION -> if (hurt(w, p)) "Weil mir deine Worte nachgehen" else "Weil man so etwas an dem misst, was jemand tut"
            else -> null
        } ?: return say("why.none", emptyArray())
        // The reason for a private feeling is told to friends, not to everybody.
        if (topic == Intent.RELATION && !familiar(w, p.id)) return say("why.none", emptyArray())
        return say("why", arrayOf("reason" to reason.removeSuffix(".")))
    }

    private fun `when`(w: WorldState, chat: Chat, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val topic = Intent.entries.find { it.name == chat.topic }
        val fleet = w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[p.aboard]
        val arrival = fleet?.voyage?.arrivalHour ?: w.journeys.find { it.personId == p.id }?.arrivalHour
        val date = w.rendezvous.find { it.personId == p.id }
        val op = undertaking(w, p, Reading(Intent.OPERATION, system = chat.context.system))?.takeIf { it.open }
        return when {
            topic == Intent.TALK && chat.context.theme == "mycareer" -> Talk.answer(w, chat, p, Reading(Intent.TALK, theme = "travel"), say)
            topic == Intent.TALK && chat.context.theme in setOf("ready", "against", "travel") -> Talk.answer(w, chat, p, Reading(Intent.TALK, theme = "travel"), say)
            topic in setOf(Intent.MEET, Intent.POSTPONE, Intent.PLANS) && date != null -> say("meet.already", arrayOf("when" to moment(w, date.hour)))
            topic in setOf(Intent.OPERATION, Intent.FRONT) && op != null && OperationDesk.next(w, op).until != null -> say("when", arrayOf("when" to moment(w, OperationDesk.next(w, op).until!!)))
            arrival != null -> say("when", arrayOf("when" to moment(w, arrival)))
            topic in setOf(Intent.MEET, Intent.AVAILABLE, Intent.PLANS) -> say("free.now", arrayOf("when" to moment(w, slot(w))))
            else -> say("when.none", emptyArray())
        }
    }

    private fun more(w: WorldState, chat: Chat, p: Person, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        val depth = (if (w.hour - chat.context.hour <= 96) chat.context.depth else 0) + 1
        return when (Intent.entries.find { it.name == chat.topic }) {
            Intent.NEWS -> stories(w).getOrNull(depth)?.let { e -> say("news", arrayOf("news" to sentence(e.effect))).copy(cause = e.id) } ?: say("more.none", emptyArray())
            Intent.MEMORY, Intent.RELATION -> p.memories.filter { it.otherId == w.playerId && it.note != null }.sortedByDescending { it.hour }.getOrNull(depth)?.let { say("memory.note", arrayOf("date" to date(it.hour), "note" to it.note!!)) } ?: say("more.none", emptyArray())
            Intent.STATUS, Intent.OPERATION -> if (official(w, p)) say("advice", arrayOf("advice" to advice(w, p))) else say("more.none", emptyArray())
            Intent.FRONT -> w.jointOperations.lastOrNull { it.factionId == w.player.factionId && it.open }?.let { op -> say("op.heard", arrayOf("battle" to op.name, "place" to w.system(op.target).name)) } ?: stories(w).getOrNull(depth - 1)?.let { say("news", arrayOf("news" to sentence(it.effect))).copy(cause = it.id) } ?: say("more.none", emptyArray())
            Intent.ABOUT, Intent.HOBBY, Intent.WELLBEING, Intent.PLANS, Intent.ACTIVITY, Intent.TALK -> if (depth % 2 == 1) say("hobby", arrayOf("what" to hobby(p))) else say("goal.${(p.goals.maxByOrNull { it.weight }?.kind ?: GoalKind.TRAIN).name}", emptyArray())
            Intent.WHO, Intent.OPINION, Intent.WHERE -> chat.context.person?.let { id -> opinion(w, p, Reading(Intent.OPINION, person = id), say) } ?: say("more.none", emptyArray())
            else -> say("more.none", emptyArray())
        }
    }

    // ---- orders ----------------------------------------------------------------------------------------------------

    internal fun reason(r: Rejection) = when (r) {
        Rejection.AUTHORITY, Rejection.MANDATE_LIMIT -> "Das Mandat deckt diesen Befehl nicht."
        Rejection.IN_TRANSIT -> "Der Verband ist im Hyperraum."
        Rejection.IN_BATTLE -> "Der Verband ist im Gefecht."
        Rejection.NO_ROUTE -> "Dorthin führt keine sichere Route."
        Rejection.ALREADY_THERE -> "Der Verband liegt bereits dort."
        Rejection.INSUFFICIENT_RESOURCES -> "Das Dienstkonto reicht nicht."
        Rejection.YARD_OCCUPIED -> "Die Werft ist belegt oder ein Schiff liegt noch im Dock."
        Rejection.SYSTEM_DAMAGED -> "Ein Antrieb ist zu stark beschädigt."
        Rejection.CREW_SHORTAGE -> "Es fehlt Besatzung."
        Rejection.ORBIT_CONTESTED -> "Feindliche Schiffe halten den Orbit."
        Rejection.SUPPORT_ONLY -> "Versorgungsschiffe führen keine Kampfaufträge."
        Rejection.NOT_PRESENT -> "Dort liegt keines unserer Schiffe."
        Rejection.DEPENDENT -> "Zwischen euch besteht ein Dienst-, Ausbildungs- oder Gewahrsamsverhältnis."
        else -> "Die Voraussetzungen fehlen."
    }

    private fun care(kind: ProposalKind) = when (kind) { ProposalKind.REPAIR -> Care.REPAIR; ProposalKind.CREW -> Care.CREW; else -> Care.SUPPLY }
    private fun days(hours: Int) = if (hours < 48) "$hours Stunden" else "${hours / 24} Tagen" + if (hours % 24 == 0) "" else " ${hours % 24} Stunden"
    private fun cost(r: Resources) = listOfNotNull(r.credits.takeIf { it > 0 }?.let { "$it Credits" }, r.alloy.takeIf { it > 0 }?.let { "$it Legierung" }, r.fuel.takeIf { it > 0 }?.let { "$it Treibstoff" }).joinToString(", ").ifEmpty { "keine Kosten" }

    /** Looks a proposal through with the checks of the regular order. Either what it costs, or why it is not possible. */
    fun quote(w: WorldState, proposal: ChatProposal): Quote<String> {
        val order = HolocommBridge.order(w, proposal, EntityId("cmd.preview")) ?: return Quote.Blocked(Rejection.INVALID)
        return when (val result = Simulation.dispatch(w, order)) {
            is OrderResult.Applied -> Quote.Available(cost(w.account.balance - result.world.account.balance) + if (proposal.kind == ProposalKind.MISSION) result.world.fleetsById[proposal.subject]?.voyage?.let { " · Flugzeit ${it.arrivalHour - w.hour} Stunden" }.orEmpty() else "").let { if (proposal.kind != ProposalKind.TASK) it else StaffDesk.outlook(w, proposal.task!!, proposal.subject, proposal.target!!, proposal.leader!!, proposal.approach ?: StaffApproach.SWIFT)
                    ?.let { o -> Quote.Available("${cost(o.supply + Resources(0, 0, o.fuel))} · zurück in etwa ${days(o.total)}") } ?: it }
            is OrderResult.Refused -> Quote.Blocked(result.reason)
            OrderResult.AlreadyApplied -> Quote.Blocked(Rejection.INVALID)
        }
    }

    internal fun order(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        // Only somebody of the own staff prepares orders. A private bond alone gives nobody this task.
        if (staff(w).none { it.id == p.id }) return say("order.not", emptyArray())
        val fleet = w.fleetsById[r.fleet] ?: w.ships.find { it.id == r.ship || r.ship == null && it.commanderId == p.id }?.let { w.fleet(it.fleetId) }?.takeIf { w.attended(it) } ?: w.fleets.firstOrNull { w.attended(it) && w.warships(it.id).isNotEmpty() }
            ?: return say("order.nothing", emptyArray())
        val kind = when (r.intent) { Intent.SUPPLY -> ProposalKind.SUPPLY; Intent.REPAIR -> ProposalKind.REPAIR; Intent.CREW -> ProposalKind.CREW; else -> ProposalKind.MISSION }
        val proposal = if (kind == ProposalKind.MISSION) {
            val target = r.system ?: if (r.mission == MissionKind.RETREAT) home(w, fleet) else null
            if (target == null) return say("order.where", emptyArray())
            val hostile = MilitaryRules.isHostileFaction(w, fleet.factionId, w.system(target).controllerId)
            val mission = if (hostile && r.mission !in setOf(MissionKind.BLOCKADE, MissionKind.RETREAT)) MissionKind.ATTACK else if (!hostile && r.mission in setOf(MissionKind.ATTACK, MissionKind.BLOCKADE)) MissionKind.DEFEND else r.mission ?: MissionKind.DEFEND
            val execute = r.executeHour
            if (execute != null && (w.scheduledHoloMissions.size >= Chats.MAX_SCHEDULED ||
                    w.scheduledHoloMissions.any { it.fleetId == fleet.id })) {
                return Answer("Für diesen Verband ist bereits ein Einsatz vorgemerkt oder die Planungsliste ist voll.")
            }
            if (execute != null && execute <= w.hour) return Answer("Der gewünschte Zeitpunkt ist bereits erreicht. Bitte nenne eine neue Startzeit.")
            val title = "${mission.label} ${w.system(target).name} · ${fleet.name}"
            ChatProposal(kind, title + (execute?.let { " · ${moment(w, it)}" } ?: ""), fleet.id, target, mission,
                untilHour = minOf(w.hour + VALID, (execute ?: Long.MAX_VALUE) - 1), executeHour = execute)
        } else {
            val ship = r.ship?.takeIf { id -> w.shipsByFleet[fleet.id].orEmpty().any { it.id == id } }
            if (w.shipsByFleet[fleet.id].orEmpty().filter { ship == null || it.id == ship }.none { HolocommBridge.needs(it, care(kind)) }) return say("order.nothing", emptyArray())
            ChatProposal(kind, "${kind.label} · ${ship?.let { id -> w.ships.first { it.id == id }.name } ?: fleet.name}", ship ?: fleet.id, untilHour = w.hour + VALID)
        }
        return when (val quote = quote(w, proposal)) {
            is Quote.Available -> say("order.ready", arrayOf("order" to proposal.label)).copy(proposal = proposal.copy(note = quote.value))
            is Quote.Blocked -> say("order.refused", arrayOf("reason" to reason(quote.reason)))
        }
    }

    private fun home(w: WorldState, fleet: Fleet) = w.shipyards.filter { it.factionId == fleet.factionId && w.system(it.systemId).controllerId == it.factionId }
        .mapNotNull { y -> Rules.shortestPath(w, fleet.factionId, fleet.systemId, y.systemId)?.let { y.systemId to it.hours } }.minWithOrNull(compareBy({ it.second }, { it.first.value }))?.first

    private fun reinforce(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        leads(w, p) ?: return if (staff(w).any { it.id == p.id } && r.system != null) order(w, p, r.copy(intent = Intent.MISSION, mission = MissionKind.DEFEND), say) else say("reinforce.not", emptyArray())
        val place = r.system ?: return say("order.where", emptyArray())
        return say("reinforce.ask", arrayOf("place" to w.system(place).name)).copy(proposal = ChatProposal(ProposalKind.REINFORCE, "Verstärkung für ${w.system(place).name}", p.id, place, untilHour = w.hour + VALID))
    }

    // ---- the player decides ----------------------------------------------------------------------------------------

    internal fun decide(start: WorldState, order: SocietyOrder.Decide): OrderResult {
        val chat = start.chats.find { it.id == order.chat } ?: return OrderResult.Refused(Rejection.INVALID)
        val message = chat.messages.find { it.id == order.message } ?: return OrderResult.Refused(Rejection.INVALID)
        val proposal = message.proposal ?: return OrderResult.Refused(Rejection.INVALID)
        if (order.actor != start.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (proposal.state == ProposalState.SCHEDULED && !order.accept) {
            val scheduled = start.scheduledHoloMissions.find { it.chatId == chat.id && it.messageId == message.id }
                ?: return OrderResult.Refused(Rejection.INVALID)
            val cancelled = start.copy(scheduledHoloMissions = start.scheduledHoloMissions - scheduled)
            return OrderResult.Applied(add(cancelled, chat.id, message.author, "Der geplante Einsatz wurde gestrichen.") {
                it.copy(messages = it.messages.map { m ->
                    if (m.id == message.id) m.copy(proposal = proposal.copy(state = ProposalState.DECLINED)) else m
                })
            })
        }
        if (proposal.state != ProposalState.OPEN) return OrderResult.Refused(Rejection.INVALID)
        val person = start.peopleById[message.author] ?: return OrderResult.Refused(Rejection.INVALID)
        if (start.hour > proposal.untilHour) return OrderResult.Refused(Rejection.INVALID)
        fun WorldState.mark(state: ProposalState) = store(chats.first { it.id == chat.id }.let { c -> c.copy(messages = c.messages.map { if (it.id == message.id) it.copy(proposal = proposal.copy(state = state)) else it }) })
        fun WorldState.tell(key: String, vararg facts: Pair<String, String>) = add(this, chat.id, person.id, speak(this, chat.id, person, key, facts.toMap()))
        if (!order.accept) return OrderResult.Applied(start.mark(ProposalState.DECLINED).tell(if (proposal.kind in DATED) "meet.declined" else if (proposal.kind == ProposalKind.TASK) "staff.task.no" else "order.dropped"))
        return when (proposal.kind) {
            ProposalKind.MEETING -> {
                val place = checkNotNull(proposal.target)
                // Whoever has offered to come sets out now. If the way has become too long in the meantime, they say so.
                val coming = start.peopleById.getValue(person.id).locationId != place && start.player.locationId == place && "reist an" in proposal.label
                val trip = if (coming) (TravelRules.quote(start, person.id, place) as? Quote.Available)?.value?.takeIf { start.hour + it.hours < checkNotNull(proposal.hour) } else null
                if (coming && trip == null) return OrderResult.Applied(start.mark(ProposalState.REFUSED).tell("meet.away", "place" to start.system(person.locationId).name))
                val date = Rendezvous(EntityId("date.run.${start.nextId}"), person.id, checkNotNull(proposal.hour), place, proposal.note ?: "Zeit zu zweit", chat.id, moves = start.rendezvous.find { it.personId == person.id }?.let { it.moves + 1 } ?: 0, activity = proposal.activity)
                OrderResult.Applied(start.copy(nextId = start.nextId + 1, rendezvous = start.rendezvous.filterNot { it.personId == person.id } + date).let { if (trip == null) it else TravelRules.depart(it, person.id, trip) }.mark(ProposalState.ACCEPTED)
                    .tell("meet.accepted", "when" to moment(start, date.hour), "place" to start.system(place).name))
            }
            ProposalKind.REINFORCE -> OrderResult.Applied(request(start.mark(ProposalState.ACCEPTED), person, checkNotNull(proposal.target)).let { (w, key, facts) -> w.tell(key, *facts) })
            else -> {
                val regular = HolocommBridge.order(start, proposal, EntityId("${order.id.value.take(60)}-go")) ?: return OrderResult.Refused(Rejection.INVALID)
                when (val result = Simulation.dispatch(start, regular)) {
                    is OrderResult.Applied -> {
                        val hour = proposal.executeHour
                        if (hour == null) OrderResult.Applied(result.world.mark(ProposalState.ACCEPTED).let { if (proposal.kind == ProposalKind.SERVICE) it.tell("service.accepted", "when" to moment(it, checkNotNull(proposal.hour))) else it.tell(if (proposal.kind == ProposalKind.TASK) "staff.task.go" else "order.done") })
                        else {
                            if (hour <= start.hour || start.scheduledHoloMissions.size >= Chats.MAX_SCHEDULED ||
                                start.scheduledHoloMissions.any { it.fleetId == proposal.subject }
                            ) return OrderResult.Refused(Rejection.INVALID)
                            val mission = ScheduledHoloMission(EntityId("cmd.holo-${message.id}"), chat.id, message.id,
                                proposal.subject, checkNotNull(proposal.target), checkNotNull(proposal.mission), person.id, hour)
                            OrderResult.Applied(add(start.copy(scheduledHoloMissions = start.scheduledHoloMissions + mission)
                                .mark(ProposalState.SCHEDULED), chat.id, person.id,
                                "Vorgemerkt für ${moment(start, hour)}. Die Voraussetzungen werden beim Start erneut geprüft."))
                        }
                    }
                    is OrderResult.Refused -> OrderResult.Applied(start.mark(ProposalState.REFUSED).tell("order.refused", "reason" to reason(result.reason)))
                    OrderResult.AlreadyApplied -> OrderResult.Refused(Rejection.INVALID)
                }
            }
        }
    }

    /** Asks another commander for help. They decide with the same figures they use for their own plans. */
    private fun request(w: WorldState, leader: Person, place: EntityId): Triple<WorldState, String, Array<Pair<String, String>>> {
        val name = "place" to w.system(place).name
        val command = leads(w, leader) ?: return Triple(w, "reinforce.not", emptyArray())
        return when (val answer = WarDesk.request(w, command, place)) {
            is WarDesk.Help.Coming -> Triple(answer.world, "reinforce.yes", arrayOf(name, "ships" to ships(answer.ships).replaceFirstChar { it.uppercase() }))
            WarDesk.Help.Busy -> Triple(w, "reinforce.busy", arrayOf(name, "task" to task(w, command)))
            WarDesk.Help.Weak -> Triple(w, "reinforce.weak", arrayOf(name))
            WarDesk.Help.Quiet -> Triple(w, "reinforce.quiet", arrayOf(name))
        }
    }

    // ---- what words do ---------------------------------------------------------------------------------------------

    /** Friendly words count once a day, hurtful ones every day again. Talking alone makes nobody a friend or a partner. */
    private fun weigh(w: WorldState, chat: Chat, p: Person, intent: Intent): WorldState {
        val bond = bond(w, p.id) ?: return w
        val lastWeight = (w.chats.find { it.id == chat.id } ?: chat).lastWeight
        val day = w.hour / 24
        val change = when (intent) {
            Intent.INSULT -> -4
            Intent.APOLOGY -> if (hurt(w, p)) 3 else 0
            Intent.THANKS, Intent.COMPLIMENT, Intent.WELLBEING, Intent.CONGRATULATE, Intent.AFFECTION -> if (intent == Intent.AFFECTION && !friend(w, p.id)) 0 else 1
            else -> 0
        }
        if (change == 0 || change > 0 && lastWeight == day && intent != Intent.APOLOGY) return w
        val warm = change > 0 && intent == Intent.AFFECTION && partner(w, p.id)
        val stored = (w.chats.find { it.id == chat.id } ?: chat).copy(lastWeight = day)
        return w.store(stored).copy(
            relationships = w.relationships.map { if (it.id != bond.id) it else it.copy(trust = (it.trust + change).coerceIn(0, 100), sympathy = (it.sympathy + change).coerceIn(0, 100),
                affection = (it.affection + if (warm) 1 else if (change < 0) -2 else 0).coerceIn(0, 100), rivalry = (it.rivalry + if (change < 0) 2 else 0).coerceIn(0, 100)) },
            people = if (change in 0..1) w.people else w.people.map { if (it.id != p.id) it else it.copy(
                memories = if (intent == Intent.APOLOGY) it.memories.filterNot { m -> m.otherId == w.playerId && m.impact < 0 } + CharacterMemory(w.hour, w.playerId, EventKind.RELATIONSHIP, change)
                    else it.remembering(CharacterMemory(w.hour, w.playerId, EventKind.CONFLICT, change * 2)).memories) })
            .let { if (change < 0) it.recordEvent(EventKind.CONFLICT, p.id, "Nachricht", "${p.name} ist nach einer Nachricht verärgert", setOf(p.id, w.playerId)) else it }
    }

    // ---- time passes -----------------------------------------------------------------------------------------------

    /** The next hour at which an answer or a meeting is due. */
    internal fun next(w: WorldState): Long? = (w.chats.flatMap { it.pending }.map { it.dueHour } + w.rendezvous.map { it.hour } + w.scheduledHoloMissions.map { it.hour } + (w.hour / 24 * 24 + hour(w)).let { if (it > w.hour) it else it + 24 }).filter { it > w.hour }.minOrNull()

    internal fun tick(start: WorldState): WorldState {
        var w = runScheduled(start)
        for (chat in start.chats) for (due in chat.pending.filter { it.dueHour <= start.hour }) {
            val person = w.peopleById[due.author]
            w = w.store(w.chats.first { it.id == chat.id }.let { it.copy(pending = it.pending - due) })
            if (person == null) continue
            val wait = delay(w, person)
            // A long flight is no reason to stay silent for a week. After half a day somebody relays the message, only a battle has to end first.
            val asked = start.chats.first { it.id == chat.id }.messages.find { it.id == due.messageId }?.hour ?: w.hour
            val fighting = person != null && (w.ships.find { it.commanderId == person.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[person.aboard])?.let { w.activeBattleForFleet(it.id) } != null
            if (wait > 0 && (fighting || w.hour - asked < 12)) { w = w.store(w.chats.first { it.id == chat.id }.let { it.copy(pending = it.pending + due.copy(dueHour = w.hour + wait)) }); continue }
            val parts = due.subject.orEmpty().split('|').map { it.ifEmpty { null } } + List(4) { null }
            val now = w.chats.first { it.id == chat.id }
            // Read again with the whole sentence, as long as the message is still there.
            val intent = Intent.valueOf(due.intent)
            val snapshot = Reading(intent, parts[0]?.let(::EntityId), parts[1]?.let(::EntityId), parts[2]?.let(::EntityId),
                mission = parts[3]?.let(MissionKind::valueOf), executeHour = due.executeHour, actionBlock = due.actionBlock)
            val readings = if (intent.official) listOf(snapshot) else
                now.messages.find { it.id == due.messageId }?.let { AscendancyIntentEngine.read(w, now, it.text) }
                    ?.takeIf { it.first().intent == intent } ?: listOf(snapshot)
            w = reply(w, chat.id, due.author, readings, due.messageId)
        }
        for (date in start.rendezvous.filter { it.hour <= start.hour }) w = held(w, date)
        for (date in w.rendezvous) w = excused(w, date)
        if (w.hour % 24 == 0L && w.hour > start.holonet.since) w = tidy(w)
        if (w.hour % 24 == hour(w).toLong() && w.hour > start.holonet.since) w = day(w)
        return w
    }

    private fun runScheduled(start: WorldState): WorldState {
        val due = start.scheduledHoloMissions.filter { it.hour <= start.hour }
        var world = if (due.isEmpty()) return start else start.copy(scheduledHoloMissions = start.scheduledHoloMissions - due.toSet())
        for (mission in due.sortedWith(compareBy({ it.hour }, { it.messageId }))) {
            val result = HolocommBridge.dispatch(world, mission)
            val speaker = world.peopleById.getValue(mission.authorId)
            val state = if (result is OrderResult.Refused) ProposalState.REFUSED else ProposalState.ACCEPTED
            if (result is OrderResult.Applied) world = result.world
            val reply = if (result is OrderResult.Refused) {
                speak(world, mission.chatId, speaker, "order.refused", mapOf("reason" to reason(result.reason)))
            } else speak(world, mission.chatId, speaker, "order.done")
            world = add(world, mission.chatId, speaker.id, reply, answers = mission.messageId) { chat ->
                chat.copy(messages = chat.messages.map {
                    if (it.id == mission.messageId) it.copy(proposal = it.proposal?.copy(state = state)) else it
                })
            }
        }
        return world
    }

    /** The hour at which people write on their own: in the morning, but never inside the quiet time. */
    fun hour(w: WorldState): Int = (0..23).map { (9 + it) % 24 }.firstOrNull { !quiet(w, it) } ?: 9
    internal fun quiet(w: WorldState, h: Int): Boolean { val s = w.holonet; return if (s.quietFrom == s.quietTo) false else if (s.quietFrom < s.quietTo) h in s.quietFrom until s.quietTo else h >= s.quietFrom || h < s.quietTo }
    private fun allowed(w: WorldState) = when (w.holonet.pace) { ChatPace.RARE -> 1; ChatPace.NORMAL -> INITIATIVES; ChatPace.OFTEN -> INITIATIVES + 1 }
    /** What people have written today without having been asked. */
    private fun today(w: WorldState) = w.chats.sumOf { c -> c.messages.count { it.author != w.playerId && it.replyTo == null && it.hour / 24 == w.hour / 24 } }

    /** Matters keep to the same limits as every other message: quiet time, the pace the player has chosen, and nobody writes into a pile of unread lines. */
    internal fun mayWrite(w: WorldState, person: EntityId): Boolean { val chat = w.chats.find { it.id == Chats.direct(person) }
        return !quiet(w, (w.hour % 24).toInt()) && w.home.distance[person].let { it == null || it <= w.hour } && today(w) < allowed(w) && (chat?.unread ?: 0) < 3 && chat?.muted != true }

    /** Duty comes in between: whoever is sent away tells it in time instead of simply staying away. */
    private fun excused(w: WorldState, date: Rendezvous): WorldState {
        val p = w.peopleById[date.personId] ?: return w
        val fleet = w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId) } ?: w.fleetsById[p.aboard]
        val leaving = fleet?.voyage?.let { it.arrivalHour > date.hour || it.legs.last() != date.systemId } ?: w.journeys.find { it.personId == p.id }?.let { it.arrivalHour > date.hour || it.legs.last() != date.systemId } ?: false
        if (p.id !in w.captivity && !leaving) return w
        val next = w.copy(rendezvous = w.rendezvous - date)
        return if (p.id in w.captivity || w.player.aboard == fleet?.id) next else add(next, date.chatId, p.id, speak(next, date.chatId, p, "meet.excuse", mapOf("when" to moment(w, date.hour))), cause = date.id)
    }

    private fun held(start: WorldState, date: Rendezvous): WorldState {
        val w = start.copy(rendezvous = start.rendezvous - date)
        val person = w.peopleById[date.personId] ?: return w
        val bond = bond(w, person.id)
        val came = w.together(w.playerId, person.id) && w.player.locationId == date.systemId
        val delta = if (came) 4 + w.player.skills[Skill.DIPLOMACY] / 25 else -4
        val warm = friend(w, person.id)
        val changed = w.copy(
            relationships = w.relationships.map { r -> if (bond == null || setOf(r.from, r.to) != setOf(w.playerId, person.id) || !came && r.id != bond.id) r else
                r.copy(trust = (r.trust + delta).coerceIn(0, 100), sympathy = (r.sympathy + delta).coerceIn(0, 100), affection = (r.affection + if (came && warm) 3 else 0).coerceIn(0, 100), lastInteractionHour = w.hour) },
            people = w.people.map { p -> when {
                p.id == person.id -> MemoryEngine.rememberShared(p, w, if (came) EventKind.RELATIONSHIP else EventKind.CONFLICT, delta,
                    date.systemId, "${date.what} auf ${w.system(date.systemId).name}".takeIf { came }).copy(condition = p.condition.copy(stress = (p.condition.stress - if (came) 8 else 0).coerceAtLeast(0)))
                p.id == w.playerId && came -> p.copy(condition = p.condition.copy(stress = (p.condition.stress - 8).coerceAtLeast(0), morale = (p.condition.morale + 3).coerceAtMost(100)))
                else -> p } })
        val lived = HomeDesk.held(changed, date, came)
        val place = w.system(date.systemId).name
        val kind = if (came) EventKind.RELATIONSHIP else EventKind.CONFLICT
        val summary = if (came) "${person.name} und ${w.player.name}: ${date.what} auf $place" else "Verabredung mit ${person.name} auf $place versäumt"
        return add(lived, date.chatId, person.id, speak(lived, date.chatId, person, if (came) "meet.done" else "meet.missed"), cause = date.id)
            .recordEvent(kind, date.id, "Verabredung", summary, setOf(person.id, w.playerId), systemId = date.systemId)
    }

    private class Idea(val weight: Int, val chat: EntityId, val person: Person, val key: String, val facts: Map<String, String> = emptyMap(), val proposal: ChatProposal? = null, val cause: EntityId? = null, val urgent: Boolean = false)

    private fun tidy(start: WorldState): WorldState = start.copy(chats = start.chats.map { chat ->
            val people = groups(start).find { it.id == chat.id }?.members ?: chat.members
            chat.copy(members = people, messages = if (chat.messages.none { it.proposal?.state == ProposalState.OPEN && start.hour > it.proposal!!.untilHour }) chat.messages else chat.messages.map {
                if (it.proposal?.state == ProposalState.OPEN && start.hour > it.proposal!!.untilHour) it.copy(proposal = it.proposal!!.copy(state = ProposalState.EXPIRED)) else it })
        })

    /** Once a day: people write on their own, if something has happened that concerns them. Never more than [INITIATIVES] in all. */
    private fun day(start: WorldState): WorldState {
        var w = start
        if (w.tactical != null || w.ground != null || w.playerId in w.captivity) return w
        val pace = w.holonet.pace
        val rest = when (pace) { ChatPace.RARE -> QUIET * 2; ChatPace.NORMAL -> QUIET; ChatPace.OFTEN -> QUIET / 2 }
        // Matters, stories and reports of this day count as well.
        var left = allowed(w) - today(w)
        val wrote = mutableSetOf<EntityId>()
        for (idea in ideas(w).sortedWith(compareByDescending<Idea> { it.weight }.thenBy { it.chat.value }.thenBy { it.person.id.value })) {
            if (left <= 0) break
            val chat = chat(w, idea.chat) ?: continue
            if (idea.person.id in wrote || delay(w, idea.person) > 0) continue
            if (chat.messages.any { it.causeId != null && it.causeId == idea.cause && it.author == idea.person.id }) continue
            if (chat.unread >= 3 || w.hour - chat.lastInitiative < (if (idea.urgent) 12 else rest) && chat.lastInitiative > 0 || pace == ChatPace.RARE && idea.weight < 45 || chat.muted && !idea.urgent) continue
            w = add(w, chat.id, idea.person.id, speak(w, chat.id, idea.person, idea.key, idea.facts), idea.proposal, idea.cause) { it.copy(lastInitiative = w.hour) }
            wrote += idea.person.id
            left--
        }
        return w
    }

    private fun ideas(w: WorldState): List<Idea> = buildList {
        val day = w.hour / 24
        val fleets = w.fleets.filter { w.attended(it) }
        val ids = fleets.map { it.id }.toSet()
        val recent = w.battleReports.lastOrNull { w.hour - it.endHour <= 24 && ((it.attackerFleetIds + it.defenderFleetIds).any { f -> f in ids || f == w.player.aboard }) }
        // People who are close. They write because of what they know: battles, silence, the same place, their own life.
        for (person in ties(w).filter { r -> (r.types.any { it in close } || r.sympathy >= 40) && r.to !in w.captivity && w.home.distance[r.to].let { it == null || it <= w.hour } }.mapNotNull { w.peopleById[it.to] }) {
            val chat = Chats.direct(person.id)
            val talk = w.chats.find { it.id == chat }
            val silence = w.hour - maxOf(talk?.last?.hour ?: 0L, bond(w, person.id)?.lastInteractionHour ?: 0L)
            val partner = partner(w, person.id)
            if (recent != null) add(Idea(90, chat, person, if (recent.victorFactionId == w.player.factionId) "own.battle.won" else "own.battle.lost", mapOf("place" to w.system(recent.systemId).name), cause = recent.battleId))
            promotion(w, person, 2)?.let { e -> add(Idea(80, chat, person, "own.promotion", mapOf("rank" to e.effect.substringAfterLast(" ist jetzt ").substringAfterLast(" wird ")), cause = e.id)) }
            w.chronicle.recent.lastOrNull { it.kind == EventKind.CASUALTY && person.id in it.people && w.hour - it.hour <= 48 && person.condition.health < 70 }?.let { add(Idea(85, chat, person, "own.hurt", cause = it.id)) }
            if (w.together(w.playerId, person.id) && friend(w, person.id) && silence >= 5 * 24 && w.rendezvous.none { it.personId == person.id } && day % 2 == 0L) HomeDesk.proposal(w, person)?.let { o ->
                add(Idea(60, chat, person, "own.invite", mapOf("place" to w.system(person.locationId).name, "when" to moment(w, o.hour!!), "what" to o.note!!), o)) }
            w.custody.lastOrNull { it.personId == w.playerId && !it.open && w.hour - it.endHour!! in 0..96 }?.let { add(Idea(95, chat, person, if (partner) "own.back.partner" else "own.back", cause = it.id)) }
            w.custody.lastOrNull { it.personId == person.id && !it.open && w.hour - it.endHour!! in 0..96 }?.let { add(Idea(94, chat, person, "own.returned", mapOf("place" to w.system(person.locationId).name), cause = it.id)) }
            if (w.player.condition.stress >= 60 && silence >= 4 * 24) add(Idea(55, chat, person, "own.stress"))
            if (silence >= (if (partner) 6 else 11) * 24) add(Idea(if (partner) 50 else 40, chat, person, if (partner) "own.away.partner" else "own.away", mapOf("place" to w.system(person.locationId).name, "duty" to person.duty)))
            if (partner && day % 17 == 9L && silence >= 3 * 24) add(Idea(35, chat, person, "own.goal"))
            // Their own plans: news when something has worked out, or a sigh when it does not move.
            HomeDesk.aspiration(w, person.id)?.let { a -> val id = "aim.${person.id.value}.${a.kind}"
                when { a.endHour?.let { w.hour - it <= 72 } == true -> add(Idea(56, chat, person, if (a.given) "own.aim.lost" else "own.aim.done", mapOf("what" to a.kind.label, "outcome" to a.kind.done), cause = EntityId("$id.end")))
                    a.open && a.stalled == 3 -> add(Idea(44, chat, person, "own.aim.stuck", mapOf("what" to a.kind.label), cause = EntityId("$id.stuck.${a.progress}")))
                    a.open && a.progress >= 50 && silence >= 48 -> add(Idea(36, chat, person, "own.aim.half", mapOf("what" to a.kind.label), cause = EntityId("$id.half"))) } }
        }
        if (day > 0) for (rel in w.mentorRelationships) {
            if (rel.mentorId != w.playerId || rel.status != MentorStatus.ACTIVE) continue
            val student = w.peopleById[rel.studentId] ?: continue
            if (student.condition.stress >= 65 || !w.together(w.playerId, student.id) ||
                rel.lastSessionHour?.let { w.hour - it < 48 } == true || w.rendezvous.any { it.personId == student.id }) continue
            val step = rel.plan.firstOrNull { !it.completed } ?: continue
            val chat = Chats.direct(student.id)
            if (w.chats.firstOrNull { it.id == chat }?.messages?.any {
                it.author == student.id && it.proposal?.let { offer ->
                    offer.state == ProposalState.OPEN && offer.untilHour >= w.hour
                } == true
            } == true) continue
            if (w.servicePlan.open.any { it.personId == student.id }) continue
            val lesson = ServiceDesk.slot(w, student.id, ServiceDateKind.LESSON, w.hour + 2)
            val proposal = (if (lesson != null) service(w, student, ServiceDateKind.LESSON, step.focus, lesson) else null) ?: offer(w, student, Moment(), "Ausbildungsbesprechung") ?: continue
            add(Idea(62, chat, student, "own.mentor", mapOf("what" to step.focus.label, "when" to moment(w, proposal.hour!!)),
                proposal, EntityId("mentor.invite.${student.id.value}.${day / 3}")))
        }
        // Whoever was posted to the player's staff brings work along when it has been quiet for some days.
        if (day > 1) for (assignment in w.officialAssignments) {
            val officer = w.peopleById[assignment.companionId] ?: continue
            if (assignment.mentorshipId != null || officer.condition.stress >= 65 || w.servicePlan.open.isNotEmpty() || ServiceDesk.partners(w).none { it.id == officer.id }) continue
            if (w.servicePlan.dates.any { it.personId == officer.id && w.hour - it.end < 4 * 24 }) continue
            // What the unit needs decides, then what the person likes to do.
            val troops = w.formationsById[ServiceDesk.unit(w, officer.id)]
            val kind = when {
                troops != null && troops.morale < 70 -> ServiceDateKind.PERSONNEL
                troops != null && troops.readiness < 95 || officer.personality.ambition >= 70 -> ServiceDateKind.INSPECTION
                else -> ServiceDateKind.BRIEFING
            }.takeIf { ServiceDesk.allowed(w, officer.id, it) == null } ?: continue
            val hour = ServiceDesk.slot(w, officer.id, kind, w.hour + 2) ?: continue
            add(Idea(61, Chats.direct(officer.id), officer, "own.service", mapOf("what" to kind.label, "when" to moment(w, hour)), service(w, officer, kind, null, hour), EntityId("service.invite.${officer.id.value}.${day / 4}")))
        }
        // An officer with a free fleet sees where it is needed and asks for the task. The whole staff remembers a refusal, not only the one who asked.
        val asked = w.chats.flatMap { it.messages }.filter { it.proposal?.kind == ProposalKind.TASK }.sortedBy { it.hour }
        val pause = when { asked.isEmpty() -> 0; asked.last().proposal!!.state == ProposalState.ACCEPTED -> 8; asked.takeLast(2).count { it.proposal!!.state != ProposalState.ACCEPTED } == 2 -> 28; else -> 14 } * 24
        if (day > 2 && asked.lastOrNull()?.let { w.hour - it.hour < pause } != true) for (officer in StaffDesk.officers(w)) {
            if (!reachable(w, officer.id)) continue
            // The same gap is not brought up twice, once as a matter and once as a proposal.
            if (w.affairs.any { it.open && it.kind == AffairKind.GAP }) break
            val plan = StaffDesk.suggest(w, officer) ?: continue
            val o = plan.order; val place = w.system(o.target).name; val fleet = w.fleet(o.fleet).name
            val offer = ChatProposal(ProposalKind.TASK, "${o.kind.label} $place · $fleet", o.fleet, o.target, untilHour = w.hour + VALID, task = o.kind, approach = o.approach, leader = officer.id)
            add(Idea(63, Chats.direct(officer.id), officer, "staff.task", mapOf("place" to place, "security" to "${plan.security}", "what" to o.kind.label, "fleet" to fleet), offer, EntityId("task.idea.${officer.id.value}.$day")))
            break
        }
        // The circle has a life of its own: friends congratulate and worry about each other, not only about the player.
        groups(w).find { it.id == Chats.CIRCLE }?.members.orEmpty().mapNotNull { w.peopleById[it] }.filter { it.id !in w.captivity }.let { circle ->
            for (one in circle) {
                val other = circle.filter { it.id != one.id }.maxByOrNull { p -> w.relationshipsByPerson[p.id].orEmpty().find { it.to == one.id }?.let { it.sympathy + it.trust } ?: 0 } ?: continue
                val name = mapOf("other" to one.name.substringBefore(' '))
                promotion(w, one, 3)?.let { add(Idea(58, Chats.CIRCLE, other, "group.congrats", name, cause = EntityId("circle.${it.id.value}"))) }
                w.chronicle.recent.lastOrNull { it.kind == EventKind.CASUALTY && one.id in it.people && w.hour - it.hour <= 72 && one.condition.health < 70 }?.let { add(Idea(59, Chats.CIRCLE, other, "group.getwell", name, cause = EntityId("circle.${it.id.value}"))) }
                // Whoever has been congratulated says thank you.
                w.chats.find { it.id == Chats.CIRCLE }?.messages?.lastOrNull()?.takeIf { m -> m.author != one.id && m.causeId?.value?.startsWith("circle.") == true && one.name.substringBefore(' ') in m.text && w.hour - m.hour <= 72 }
                    ?.let { add(Idea(57, Chats.CIRCLE, one, "group.thanks", cause = EntityId("thanks.${it.id}"), urgent = true)) }
            }
        }
        // The staff reports what needs a decision, and brings the order for it along.
        for (fleet in fleets) {
            val ships = w.shipsByFleet[fleet.id].orEmpty()
            if (fleet.voyage != null || w.inBattle(fleet) || ships.isEmpty()) continue
            val officers = staff(w).filter { p -> ships.any { it.commanderId == p.id } }
            val author = officers.maxByOrNull { it.skills[Skill.LEADERSHIP] } ?: continue
            val chat = Chats.direct(author.id)
            fun prepared(p: ChatProposal) = (quote(w, p) as? Quote.Available)?.let { p.copy(note = it.value) }
            ships.filter { it.stock < 35 && !w.inRepair(it) }.minByOrNull { it.stock }?.let { s -> prepared(ChatProposal(ProposalKind.SUPPLY, "Versorgung · ${fleet.name}", fleet.id, untilHour = w.hour + VALID))?.let {
                add(Idea(75, chat, author, "staff.low", mapOf("ship" to s.name, "stock" to "${s.stock}"), it, urgent = true)) } }
            ships.filter { it.damage >= 40 && !w.inRepair(it) }.maxByOrNull { it.damage }?.let { s -> prepared(ChatProposal(ProposalKind.REPAIR, "Reparatur · ${fleet.name}", fleet.id, untilHour = w.hour + VALID))?.let {
                add(Idea(70, chat, author, "staff.hurt", mapOf("ship" to s.name, "hull" to "${s.condition}"), it)) } }
            w.blockades.filter { (id, since) -> w.system(id).controllerId == w.player.factionId && w.hour - since in 0..48 }.keys.firstOrNull()?.let { place ->
                prepared(ChatProposal(ProposalKind.MISSION, "Verteidigung ${w.system(place).name} · ${fleet.name}", fleet.id, place, MissionKind.DEFEND, untilHour = w.hour + VALID))?.let {
                    add(Idea(72, chat, author, "staff.blockade", mapOf("place" to w.system(place).name), it, cause = EntityId("blockade.${place.value}.${w.blockades[place]}"), urgent = true)) } }
            if (day == 1L) add(Idea(65, chat, author, "staff.ready", fleetFacts(w, fleet).toMap()))
        }
        // Other commanders: a call for help, or the end of an operation.
        for (leader in leaders(w)) {
            val command = leads(w, leader) ?: continue
            val chat = Chats.direct(leader.id)
            command.help?.let { add(Idea(74, chat, leader, "leader.help", mapOf("command" to command.name, "place" to w.system(it).name), cause = EntityId("help.${it.value}.${w.blockades[it] ?: 0}"), urgent = true)) }
            w.operations.lastOrNull { it.commandId == command.id && it.endHour > w.hour - 24 && it.kind == CampaignKind.OFFENSIVE && it.result in setOf(CampaignResult.SUCCESS, CampaignResult.FAILED) }?.let {
                add(Idea(45, chat, leader, if (it.result == CampaignResult.SUCCESS) "leader.won" else "leader.lost", mapOf("command" to command.name, "note" to it.note.removeSuffix(".")), cause = it.id)) }
        }
        // Superiors: results of the last assignment, and work that waits.
        supervisors(w).firstOrNull()?.let { boss ->
            val chat = Chats.direct(boss.id)
            val duty = w.service.active
            w.chronicle.recent.lastOrNull { it.kind == EventKind.READINESS && w.hour - it.hour <= 24 && it.triggerId?.value?.startsWith("duty.") == true && boss.id in it.people }?.let {
                val key = if (it.effect.startsWith(DutyPhase.SUCCESS.label)) "supervisor.good" else if (it.effect.startsWith(DutyPhase.FAILURE.label)) "supervisor.bad" else return@let
                add(Idea(48, chat, boss, key, mapOf("duty" to it.cause), cause = it.id)) }
            if (duty == null && w.hour >= w.service.available && day % 9 == 4L) add(Idea(42, chat, boss, "supervisor.offer"))
        }
    }
}

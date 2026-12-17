package ascendancy.simulation

import ascendancy.model.*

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

    // ---- who can be written to -----------------------------------------------------------------------------------

    private fun bond(w: WorldState, person: EntityId) = w.relationshipsByPerson[person].orEmpty().find { it.to == w.playerId }
    private fun ties(w: WorldState) = w.relationshipsByPerson[w.playerId].orEmpty().filter { it.to !in w.unmet }

    /** Officers of the player's own staff: commanders of the attended ships and deputies of the posts. */
    fun staff(w: WorldState): List<Person> {
        if (w.responsibilities(w.playerId).none { it.military }) return emptyList()
        val ships = w.fleets.filter { w.attended(it) }.flatMap { w.shipsByFleet[it.id].orEmpty() }.mapNotNull { it.commanderId }
        val posts = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }.mapNotNull { w.positionsById[it.positionId]?.organizationId }
        val deputies = w.positions.filter { it.organizationId in posts && it.kind == PositionKind.DEPUTY }.mapNotNull { w.appointmentsByPosition[it.id]?.personId }
        return (ships + deputies).distinct().filter { it != w.playerId && it !in w.unmet }.mapNotNull { w.peopleById[it] }
    }

    /** Officers who lead a command of their own on the player's side. */
    fun leaders(w: WorldState): List<Person> = if (w.responsibilities(w.playerId).none { it.military }) emptyList() else
        w.commands.filter { w.independent(it) && w.organizationsById[it.organizationId]?.factionId == w.player.factionId }.mapNotNull { w.leaderOf(it) }.filter { it.id !in w.unmet }

    fun supervisors(w: WorldState): List<Person> = (ties(w).filter { RelationshipType.SUPERVISOR in it.types }.map { it.to } +
        w.membershipsByPerson[w.playerId].orEmpty().flatMap { m -> w.positions.filter { it.organizationId == m.organizationId && it.kind == PositionKind.LEAD }.mapNotNull { w.appointmentsByPosition[it.id]?.personId } })
        .distinct().filter { it != w.playerId && it !in w.unmet }.mapNotNull { w.peopleById[it] }

    fun contacts(w: WorldState): List<Person> = (ties(w).sortedByDescending { it.trust + it.sympathy + it.affection }.mapNotNull { w.peopleById[it.to] } + supervisors(w) + staff(w) + leaders(w)).distinctBy { it.id }

    fun reachable(w: WorldState, person: EntityId) = contacts(w).any { it.id == person }

    private val close = setOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE, RelationshipType.FAMILY)
    private fun partner(w: WorldState, person: EntityId) = bond(w, person)?.types.orEmpty().any { it == RelationshipType.PARTNER || it == RelationshipType.SPOUSE }
    private fun friend(w: WorldState, person: EntityId) = bond(w, person)?.types.orEmpty().any { it in close }
    fun familiar(w: WorldState, person: EntityId) = friend(w, person) || (bond(w, person)?.trust ?: 0) >= 45

    /** How this person addresses the player: by first name, or by rank and family name. */
    private fun address(w: WorldState, person: EntityId): String {
        val name = w.player.name
        if (familiar(w, person)) return name.substringBefore(' ')
        val rank = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { w.ranksById[it.rankId] }.filter { it.track in setOf(ServiceTrack.NAVY, ServiceTrack.ARMY, ServiceTrack.COMMAND, ServiceTrack.ENLISTED) }.maxByOrNull { it.level }?.name
        return listOfNotNull(rank, name.substringAfterLast(' ')).joinToString(" ")
    }

    /** The personal circle and the staff exist as soon as there are people for them. Members follow from the world. */
    fun groups(w: WorldState): List<Chat> = listOfNotNull(
        ties(w).filter { it.types.any { t -> t in close } }.map { it.to }.toSet().takeIf { it.size >= 2 }?.let { Chat(Chats.CIRCLE, ChatKind.CIRCLE, "Freundeskreis", it) },
        staff(w).map { it.id }.toSet().takeIf { it.size >= 2 }?.let { Chat(Chats.STAFF, ChatKind.STAFF, "Führungsstab", it) },
    )

    private fun chat(w: WorldState, id: EntityId): Chat? = w.chats.find { it.id == id } ?: groups(w).find { it.id == id }
        ?: contacts(w).find { Chats.direct(it.id) == id }?.let { Chat(id, ChatKind.DIRECT, it.name, setOf(it.id)) }

    private fun WorldState.store(chat: Chat): WorldState = copy(chats = if (chats.any { it.id == chat.id }) chats.map { if (it.id == chat.id) chat else it } else chats + chat)

    private fun add(w: WorldState, id: EntityId, author: EntityId, text: String, proposal: ChatProposal? = null, cause: EntityId? = null, change: (Chat) -> Chat = { it }): WorldState {
        val chat = change(chat(w, id) ?: return w)
        val all = chat.messages + ChatMessage(w.nextId, w.hour, author, text, proposal, cause)
        val over = (all.size - Chats.MESSAGES).coerceAtLeast(0)
        return w.copy(nextId = w.nextId + 1).store(chat.copy(messages = all.drop(over), dropped = chat.dropped + over, seen = if (author == w.playerId) w.nextId else chat.seen,
            archived = if (author == w.playerId) false else chat.archived))
    }

    private fun speak(w: WorldState, chat: EntityId, person: Person, key: String, facts: Map<String, String> = emptyMap()): String =
        Voices.say(key, person, familiar(w, person.id), w.seed xor person.id.value.hashCode() * 31L xor w.nextId * 7_919L xor key.hashCode().toLong(), facts + ("name" to address(w, person.id)),
            recent = chat(w, chat)?.messages.orEmpty().filter { it.author == person.id }.takeLast(24).map { it.text })

    // ---- the player writes -----------------------------------------------------------------------------------------

    internal fun say(start: WorldState, order: SocietyOrder.Say): OrderResult {
        val text = order.text.trim().replace(Regex("\\s+"), " ")
        if (order.actor != start.playerId || text.isEmpty() || text.length > Chats.TEXT || text.any(Char::isISOControl)) return OrderResult.Refused(Rejection.INVALID)
        val chat = chat(start, order.chat) ?: return OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED)
        if (chat.kind == ChatKind.DIRECT && !reachable(start, chat.members.single())) return OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED)
        val reading = Intents.read(start, text, chat.topic)
        val message = start.nextId
        var w = add(start, chat.id, start.playerId, text)
        val subject = listOf(reading.system?.value, reading.fleet?.value, reading.ship?.value, reading.mission?.name).joinToString("|") { it.orEmpty() }
        for (author in answering(w, chat, reading)) {
            val due = w.hour + delay(w, author)
            w = if (due == w.hour) reply(w, chat.id, author.id, reading, message) else {
                val now = chat(w, chat.id)!!
                w.store(now.copy(pending = (now.pending + PendingReply(author.id, due, reading.intent.name, subject, message)).takeLast(6)))
            }
        }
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
        return when { ship != null && w.inBattle(ship) -> "im Gefecht"; person.condition.health < 40 -> "im Lazarett"; ship?.voyage != null -> "im Hyperraum"; w.travelling(person.id) -> "auf Reisen"; else -> null }
    }

    private fun reply(start: WorldState, chatId: EntityId, author: EntityId, reading: Reading, message: Long): WorldState {
        val person = start.peopleById[author] ?: return start
        val chat = chat(start, chatId) ?: return start
        var w = weigh(start, chat, person, reading.intent)
        val (text, proposal, cause) = answer(w, chat, person, reading)
        w = add(w, chatId, author, text, proposal, cause) { it.copy(topic = reading.intent.name, subject = reading.system?.value) }
        return w
    }

    private data class Answer(val text: String, val proposal: ChatProposal? = null, val cause: EntityId? = null)

    private fun answer(w: WorldState, chat: Chat, p: Person, r: Reading): Answer {
        fun say(key: String, vararg facts: Pair<String, String>) = Answer(speak(w, chat.id, p, key, facts.toMap()))
        val c = p.condition
        val open = chat.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN }
        return when (r.intent) {
            Intent.UNKNOWN -> say("unknown")
            Intent.GREETING -> if (partner(w, p.id)) say("greeting.partner") else say("greeting")
            Intent.FAREWELL -> say("farewell")
            Intent.WELLBEING -> say(when { c.health < 70 -> "well.hurt"; c.morale < 40 -> "well.low"; c.stress >= 50 -> "well.tired"; else -> "well.good" })
            Intent.THANKS -> say("thanks")
            Intent.APOLOGY -> say(if (hurt(w, p)) "apology.ok" else "apology.none")
            Intent.COMPLIMENT -> say("compliment")
            Intent.AFFECTION -> say(if (partner(w, p.id)) "affection.partner" else if (friend(w, p.id)) "affection.friend" else "affection.other")
            Intent.INSULT -> say("insult")
            Intent.WORRY -> say("worry")
            Intent.CONGRATULATE -> say(if (promotion(w, p, 21) != null) "congrats" else "congrats.none")
            Intent.MEET -> meeting(w, chat, p, say("meet.cold"), ::say)
            Intent.LOCATION -> location(w, p).let { (key, place) -> say(key, "place" to place) }
            Intent.ACTIVITY -> say("duty", "duty" to p.duty)
            Intent.STATUS -> status(w, p, r, ::say)
            Intent.FRONT -> say("front", "front" to front(w))
            Intent.NEWS -> news(w)?.let { e -> say("news", "news" to sentence(e.effect)).copy(cause = e.id) } ?: say("news.none")
            Intent.ADVICE -> say("advice", "advice" to advice(w, p))
            Intent.MEMORY -> memory(w, p, ::say)
            Intent.CAREER -> career(w, p, ::say)
            Intent.GOALS -> say("goal.${(p.goals.maxByOrNull { it.weight }?.kind ?: GoalKind.TRAIN).name}")
            Intent.HELP -> say(when { leads(w, p) != null -> "help.leader"; staff(w).any { it.id == p.id } -> "help.staff"; else -> "help.friend" })
            Intent.YES -> say(if (open != null) "yes.open" else "yes.none")
            Intent.NO -> say("no.none")
            Intent.SUPPLY, Intent.REPAIR, Intent.CREW, Intent.MISSION -> order(w, p, r, ::say)
            Intent.REINFORCE -> reinforce(w, p, r, ::say)
        }
    }

    private fun sentence(text: String) = text.trim().let { if (it.endsWith(".") || it.endsWith("!") || it.endsWith("?")) it else "$it." }
    private fun ships(n: Int) = if (n == 1) "ein Schiff" else "$n Schiffe"
    private fun leads(w: WorldState, p: Person) = w.commands.firstOrNull { w.independent(it) && w.leaderOf(it)?.id == p.id }
    private fun hurt(w: WorldState, p: Person) = p.memories.any { it.otherId == w.playerId && it.impact < 0 && w.hour - it.hour < 14 * 24 }
    private fun date(hour: Long) = GalacticCalendar.date(hour).let { "${it.day}.${it.month}." }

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
            lost.takeIf { it.isNotEmpty() }?.let { "${if (it.size == 1) "Verloren ist" else "Verloren sind"} ${it.take(3).joinToString(", ") { s -> s.name }}${if (it.size > 3) " und ${it.size - 3} weitere" else ""}" },
            taken.takeIf { it.isNotEmpty() }?.let { "Wir halten zusätzlich ${it.take(3).joinToString(", ") { s -> s.name }}${if (it.size > 3) " und ${it.size - 3} weitere" else ""}" },
        )
        return if (parts.isEmpty()) "Die Front ist ruhig, keine Seite hat Boden verloren." else parts.joinToString(". ") + "."
    }

    /** The newest real event of some weight. People know what is in the chronicle, nothing more. */
    private fun news(w: WorldState): WorldEvent? = w.chronicle.recent.asReversed().take(120)
        .filter { it.kind in setOf(EventKind.TERRITORY, EventKind.OFFENSIVE, EventKind.BLOCKADE, EventKind.CASUALTY, EventKind.PROMOTION, EventKind.CRISIS) && w.hour - it.hour < 14 * 24 && it.people.none { p -> p in w.hidden || p == w.playerId } }
        .let { list -> list.firstOrNull { it.kind == EventKind.TERRITORY && w.hour - it.hour < 72 } ?: list.firstOrNull() }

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
        val hurt = ships.filter { it.damage >= 30 }.maxByOrNull { it.damage }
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
        if (battle != null) return say("memory.battle", arrayOf("battle" to "${w.system(battle.systemId).name}, am ${date(battle.endHour)}",
            "outcome" to if (battle.victorFactionId == w.player.factionId) "Wir haben den Orbit gehalten." else "Wir sind nicht alle zurückgekommen, wie wir losgeflogen sind.")).copy(cause = battle.battleId)
        val shared = p.memories.lastOrNull { it.otherId == w.playerId && it.impact > 0 }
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

    private fun offer(w: WorldState, p: Person): ChatProposal {
        val hour = slot(w)
        val list = if (friend(w, p.id)) evenings else workouts + evenings.take(1)
        val what = list[Math.floorMod(p.id.value.hashCode() + (w.hour / 24).toInt(), list.size)]
        return ChatProposal(ProposalKind.MEETING, "${what.replaceFirstChar { it.uppercase() }} · ${moment(w, hour)} · ${w.system(p.locationId).name}", p.id, p.locationId, hour = hour, untilHour = hour, note = what)
    }

    private fun meeting(w: WorldState, chat: Chat, p: Person, cold: Answer, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
        w.rendezvous.find { it.personId == p.id }?.let { return say("meet.already", arrayOf("when" to moment(w, it.hour))) }
        val bond = bond(w, p.id)
        if (bond == null || bond.sympathy < 12 && !friend(w, p.id) || hurt(w, p) && bond.sympathy < 40) return cold
        if (!w.together(w.playerId, p.id)) return say("meet.away", arrayOf("place" to w.system(p.locationId).name))
        val offer = offer(w, p)
        return say("meet.offer", arrayOf("what" to offer.note!!, "when" to moment(w, offer.hour!!), "place" to w.system(p.locationId).name)).copy(proposal = offer)
    }

    // ---- orders ----------------------------------------------------------------------------------------------------

    private fun reason(r: Rejection) = when (r) {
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
        else -> "Die Voraussetzungen fehlen."
    }

    private fun care(kind: ProposalKind) = when (kind) { ProposalKind.REPAIR -> Care.REPAIR; ProposalKind.CREW -> Care.CREW; else -> Care.SUPPLY }
    private fun needs(ship: Ship, care: Care) = when (care) { Care.SUPPLY -> ship.stock < 98; Care.REPAIR -> ship.damage > 0; Care.CREW -> ship.missingCrew > 0 }

    /** The regular order behind a proposal. Built again at the moment of confirmation, so that it fits the world of that moment. */
    private fun build(w: WorldState, proposal: ChatProposal, id: EntityId): Order? = when (proposal.kind) {
        ProposalKind.SUPPLY, ProposalKind.REPAIR, ProposalKind.CREW -> {
            val care = care(proposal.kind)
            val ships = w.shipsByFleet[proposal.subject].orEmpty().ifEmpty { w.ships.filter { it.id == proposal.subject } }.filter { needs(it, care) }
            BulkRules.fitting(w, ships, care).map { it.id }.toSet().takeIf { it.isNotEmpty() }?.let { BulkOrder.Maintenance(id, w.playerId, it, care) }
        }
        ProposalKind.MISSION -> MilitaryOrder.IssueMission(id, w.playerId, proposal.subject, proposal.mission!!, proposal.target!!)
        ProposalKind.MEETING, ProposalKind.REINFORCE -> null
    }

    private fun cost(r: Resources) = listOfNotNull(r.credits.takeIf { it > 0 }?.let { "$it Credits" }, r.alloy.takeIf { it > 0 }?.let { "$it Legierung" }, r.fuel.takeIf { it > 0 }?.let { "$it Treibstoff" }).joinToString(", ").ifEmpty { "keine Kosten" }

    /** Looks a proposal through with the checks of the regular order. Either what it costs, or why it is not possible. */
    fun quote(w: WorldState, proposal: ChatProposal): Quote<String> {
        val order = build(w, proposal, EntityId("cmd.preview")) ?: return Quote.Blocked(Rejection.INVALID)
        return when (val result = Simulation.dispatch(w, order)) {
            is OrderResult.Applied -> Quote.Available(cost(w.account.balance - result.world.account.balance) + if (proposal.kind == ProposalKind.MISSION) result.world.fleetsById[proposal.subject]?.voyage?.let { " · Flugzeit ${it.arrivalHour - w.hour} Stunden" }.orEmpty() else "")
            is OrderResult.Refused -> Quote.Blocked(result.reason)
            OrderResult.AlreadyApplied -> Quote.Blocked(Rejection.INVALID)
        }
    }

    private fun order(w: WorldState, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> Answer): Answer {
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
            ChatProposal(kind, "${mission.label} ${w.system(target).name} · ${fleet.name}", fleet.id, target, mission, untilHour = w.hour + VALID)
        } else {
            val ship = r.ship?.takeIf { id -> w.shipsByFleet[fleet.id].orEmpty().any { it.id == id } }
            if (w.shipsByFleet[fleet.id].orEmpty().filter { ship == null || it.id == ship }.none { needs(it, care(kind)) }) return say("order.nothing", emptyArray())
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
        val proposal = message.proposal?.takeIf { it.state == ProposalState.OPEN } ?: return OrderResult.Refused(Rejection.INVALID)
        val person = start.peopleById[message.author] ?: return OrderResult.Refused(Rejection.INVALID)
        if (order.actor != start.playerId || start.hour > proposal.untilHour) return OrderResult.Refused(Rejection.INVALID)
        fun WorldState.mark(state: ProposalState) = store(chats.first { it.id == chat.id }.let { c -> c.copy(messages = c.messages.map { if (it.id == message.id) it.copy(proposal = proposal.copy(state = state)) else it }) })
        fun WorldState.tell(key: String, vararg facts: Pair<String, String>) = add(this, chat.id, person.id, speak(this, chat.id, person, key, facts.toMap()))
        if (!order.accept) return OrderResult.Applied(start.mark(ProposalState.DECLINED).tell(if (proposal.kind == ProposalKind.MEETING) "meet.declined" else "order.dropped"))
        return when (proposal.kind) {
            ProposalKind.MEETING -> {
                val place = checkNotNull(proposal.target)
                val date = Rendezvous(EntityId("date.run.${start.nextId}"), person.id, checkNotNull(proposal.hour), place, proposal.note ?: "Zeit zu zweit", chat.id)
                OrderResult.Applied(start.copy(nextId = start.nextId + 1, rendezvous = start.rendezvous.filterNot { it.personId == person.id } + date).mark(ProposalState.ACCEPTED)
                    .tell("meet.accepted", "when" to moment(start, date.hour), "place" to start.system(place).name))
            }
            ProposalKind.REINFORCE -> OrderResult.Applied(request(start.mark(ProposalState.ACCEPTED), person, checkNotNull(proposal.target)).let { (w, key, facts) -> w.tell(key, *facts) })
            else -> {
                val regular = build(start, proposal, EntityId("${order.id.value.take(60)}-go")) ?: return OrderResult.Refused(Rejection.INVALID)
                when (val result = Simulation.dispatch(start, regular)) {
                    is OrderResult.Applied -> OrderResult.Applied(result.world.mark(ProposalState.ACCEPTED).tell("order.done"))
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
        val day = w.hour / 24
        val change = when (intent) {
            Intent.INSULT -> -4
            Intent.APOLOGY -> if (hurt(w, p)) 3 else 0
            Intent.THANKS, Intent.COMPLIMENT, Intent.WELLBEING, Intent.CONGRATULATE, Intent.AFFECTION -> if (intent == Intent.AFFECTION && !friend(w, p.id)) 0 else 1
            else -> 0
        }
        if (change == 0 || change > 0 && chat.lastWeight == day && intent != Intent.APOLOGY) return w
        val warm = change > 0 && intent == Intent.AFFECTION && partner(w, p.id)
        val stored = (w.chats.find { it.id == chat.id } ?: chat).copy(lastWeight = day)
        return w.store(stored).copy(
            relationships = w.relationships.map { if (it.id != bond.id) it else it.copy(trust = (it.trust + change).coerceIn(0, 100), sympathy = (it.sympathy + change).coerceIn(0, 100),
                affection = (it.affection + if (warm) 1 else if (change < 0) -2 else 0).coerceIn(0, 100), rivalry = (it.rivalry + if (change < 0) 2 else 0).coerceIn(0, 100)) },
            people = if (change in 0..1) w.people else w.people.map { if (it.id != p.id) it else it.copy(
                memories = if (intent == Intent.APOLOGY) it.memories.filterNot { m -> m.otherId == w.playerId && m.impact < 0 } + CharacterMemory(w.hour, w.playerId, EventKind.RELATIONSHIP, change)
                    else (it.memories + CharacterMemory(w.hour, w.playerId, EventKind.CONFLICT, change * 2)).takeLast(if (it.important) 16 else 4)) })
            .let { if (change < 0) it.recordEvent(EventKind.CONFLICT, p.id, "Nachricht", "${p.name} ist nach einer Nachricht verärgert", setOf(p.id, w.playerId)) else it }
    }

    // ---- time passes -----------------------------------------------------------------------------------------------

    /** The next hour at which an answer or a meeting is due. */
    internal fun next(w: WorldState): Long? = (w.chats.flatMap { it.pending }.map { it.dueHour } + w.rendezvous.map { it.hour }).filter { it > w.hour }.minOrNull()

    internal fun tick(start: WorldState): WorldState {
        var w = start
        for (chat in start.chats) for (due in chat.pending.filter { it.dueHour <= start.hour }) {
            val person = w.peopleById[due.author]
            w = w.store(w.chats.first { it.id == chat.id }.let { it.copy(pending = it.pending - due) })
            if (person == null) continue
            val wait = delay(w, person)
            if (wait > 0) { w = w.store(w.chats.first { it.id == chat.id }.let { it.copy(pending = it.pending + due.copy(dueHour = w.hour + wait)) }); continue }
            val parts = due.subject.orEmpty().split('|').map { it.ifEmpty { null } } + List(4) { null }
            w = reply(w, chat.id, due.author, Reading(Intent.valueOf(due.intent), parts[0]?.let(::EntityId), parts[1]?.let(::EntityId), parts[2]?.let(::EntityId), mission = parts[3]?.let(MissionKind::valueOf)), due.messageId)
        }
        for (date in start.rendezvous.filter { it.hour <= start.hour }) w = held(w, date)
        if (w.hour % 24 == 0L && w.hour > start.holonet.since) w = day(w)
        return w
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
                p.id == person.id -> p.copy(memories = (p.memories + CharacterMemory(w.hour, w.playerId, if (came) EventKind.RELATIONSHIP else EventKind.CONFLICT, delta)).takeLast(if (p.important) 16 else 4), condition = p.condition.copy(stress = (p.condition.stress - if (came) 8 else 0).coerceAtLeast(0)))
                p.id == w.playerId && came -> p.copy(condition = p.condition.copy(stress = (p.condition.stress - 8).coerceAtLeast(0), morale = (p.condition.morale + 3).coerceAtMost(100)))
                else -> p } })
        val place = w.system(date.systemId).name
        return add(changed, date.chatId, person.id, speak(changed, date.chatId, person, if (came) "meet.done" else "meet.missed"), cause = date.id)
            .recordEvent(if (came) EventKind.RELATIONSHIP else EventKind.CONFLICT, date.id, "Verabredung", if (came) "${person.name} und ${w.player.name}: ${date.what} auf $place" else "Verabredung mit ${person.name} auf $place versäumt", setOf(person.id, w.playerId), systemId = date.systemId)
    }

    private class Idea(val weight: Int, val chat: EntityId, val person: Person, val key: String, val facts: Map<String, String> = emptyMap(), val proposal: ChatProposal? = null, val cause: EntityId? = null, val urgent: Boolean = false)

    /** Once a day: people write on their own, if something has happened that concerns them. Never more than [INITIATIVES] in all. */
    private fun day(start: WorldState): WorldState {
        var w = start.copy(chats = start.chats.map { chat ->
            val people = groups(start).find { it.id == chat.id }?.members ?: chat.members
            chat.copy(members = people, messages = if (chat.messages.none { it.proposal?.state == ProposalState.OPEN && start.hour > it.proposal!!.untilHour }) chat.messages else chat.messages.map {
                if (it.proposal?.state == ProposalState.OPEN && start.hour > it.proposal!!.untilHour) it.copy(proposal = it.proposal!!.copy(state = ProposalState.EXPIRED)) else it })
        })
        if (w.tactical != null) return w
        var left = INITIATIVES
        val wrote = mutableSetOf<EntityId>()
        for (idea in ideas(w).sortedWith(compareByDescending<Idea> { it.weight }.thenBy { it.chat.value }.thenBy { it.person.id.value })) {
            if (left == 0) break
            val chat = chat(w, idea.chat) ?: continue
            if (idea.person.id in wrote || delay(w, idea.person) > 0) continue
            if (chat.messages.any { it.causeId != null && it.causeId == idea.cause && it.author == idea.person.id }) continue
            if (chat.unread >= 3 || w.hour - chat.lastInitiative < (if (idea.urgent) 12 else QUIET) && chat.lastInitiative > 0) continue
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
        for (person in ties(w).filter { r -> r.types.any { it in close } || r.sympathy >= 40 }.mapNotNull { w.peopleById[it.to] }) {
            val chat = Chats.direct(person.id)
            val talk = w.chats.find { it.id == chat }
            val silence = w.hour - maxOf(talk?.last?.hour ?: 0L, bond(w, person.id)?.lastInteractionHour ?: 0L)
            val partner = partner(w, person.id)
            if (recent != null) add(Idea(90, chat, person, if (recent.victorFactionId == w.player.factionId) "own.battle.won" else "own.battle.lost", mapOf("place" to w.system(recent.systemId).name), cause = recent.battleId))
            promotion(w, person, 2)?.let { e -> add(Idea(80, chat, person, "own.promotion", mapOf("rank" to e.effect.substringAfterLast(" ist jetzt ").substringAfterLast(" wird ")), cause = e.id)) }
            w.chronicle.recent.lastOrNull { it.kind == EventKind.CASUALTY && person.id in it.people && w.hour - it.hour <= 48 && person.condition.health < 70 }?.let { add(Idea(85, chat, person, "own.hurt", cause = it.id)) }
            if (w.together(w.playerId, person.id) && friend(w, person.id) && silence >= 5 * 24 && w.rendezvous.none { it.personId == person.id } && day % 2 == 0L) offer(w, person).let { o ->
                add(Idea(60, chat, person, "own.invite", mapOf("place" to w.system(person.locationId).name, "when" to moment(w, o.hour!!), "what" to o.note!!), o)) }
            if (w.player.condition.stress >= 60 && silence >= 4 * 24) add(Idea(55, chat, person, "own.stress"))
            if (silence >= (if (partner) 6 else 11) * 24) add(Idea(if (partner) 50 else 40, chat, person, if (partner) "own.away.partner" else "own.away", mapOf("place" to w.system(person.locationId).name, "duty" to person.duty)))
            if (partner && day % 17 == 9L && silence >= 3 * 24) add(Idea(35, chat, person, "own.goal"))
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

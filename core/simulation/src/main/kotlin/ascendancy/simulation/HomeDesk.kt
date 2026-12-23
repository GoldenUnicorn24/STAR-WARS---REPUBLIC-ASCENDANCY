package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

sealed interface HomeOrder : Order {
    data class Move(override val id: EntityId, override val actor: EntityId, val kind: HomeKind) : HomeOrder
    data class Invite(override val id: EntityId, override val actor: EntityId, val person: EntityId, val activity: Leisure, val hour: Long) : HomeOrder
    /** Two hours for what the other one has set their heart on. */
    data class Encourage(override val id: EntityId, override val actor: EntityId, val person: EntityId) : HomeOrder
    data class LiveTogether(override val id: EntityId, override val actor: EntityId, val person: EntityId) : HomeOrder
    data class Plan(override val id: EntityId, override val actor: EntityId, val plan: HomePlan) : HomeOrder
    data class Distance(override val id: EntityId, override val actor: EntityId, val person: EntityId, val weeks: Int) : HomeOrder
    /** Ends a shared home, and with [bond] the partnership as well. */
    data class Part(override val id: EntityId, override val actor: EntityId, val person: EntityId, val bond: Boolean) : HomeOrder
}

/** Whether one of two people depends on the other. Where that is so, a friendship may grow, a romance may not. */
object Bonds {
    fun dependence(w: WorldState, a: EntityId, b: EntityId): String? {
        val other = if (a == w.playerId) b else a; val name = w.peopleById[other]?.name ?: "Die Person"
        fun superior(up: EntityId, down: EntityId) = w.relationshipsByPerson[down].orEmpty().any { it.to == up && RelationshipType.SUPERVISOR in it.types }
        return when {
            w.mentorRelationships.any { setOf(it.mentorId, it.studentId) == setOf(a, b) && it.status in setOf(MentorStatus.ACTIVE, MentorStatus.PAUSED) } -> "Zwischen euch besteht ein Ausbildungsverhältnis."
            w.custody.any { it.open && it.personId != null && (setOf(it.personId, it.keeperId) == setOf(a, b) || it.personId == other && it.holderId == w.player.factionId && w.playerId in setOf(a, b)) } -> "Wer in Gewahrsam ist, kann nicht frei entscheiden."
            w.playerId in setOf(a, b) && ChatDesk.staff(w).any { it.id == other } -> "$name untersteht deinem Kommando."
            w.playerId in setOf(a, b) && ChatDesk.supervisors(w).any { it.id == other } || superior(a, b) || superior(b, a) -> "Eine Person ist der anderen vorgesetzt."
            else -> null
        }
    }
}

/** Home, evenings, a shared household. Everything uses the same calendar, the same money and the same people as the service. */
object HomeDesk {
    private const val GRACE = 15 * 24L
    private const val HELP = 10 * 24L
    private const val REFUSED = 30 * 24L

    // ---- the place ---------------------------------------------------------------------------------------------------

    fun residence(w: WorldState): Residence? = w.home.residence
    /** True while the player is where they live and nobody else needs them. */
    fun atHome(w: WorldState) = w.home.residence?.let { it.systemId == w.player.locationId } == true && !w.travelling(w.playerId) && w.playerId !in w.captivity && w.player.aboard?.let { w.fleetsById[it]?.voyage } == null

    /** What stands against moving in here. Null: it can be done now. */
    fun block(w: WorldState, kind: HomeKind): String? {
        val here = w.system(w.player.locationId); val now = w.home.residence
        return when {
            w.playerId in w.captivity -> "In Gefangenschaft kannst du nirgends einziehen."
            w.travelling(w.playerId) || w.fleetsById[w.player.aboard]?.voyage != null -> "Du bist unterwegs. Umziehen kannst du, wenn du angekommen bist."
            kind == HomeKind.SERVICE -> if (now == null) "Hier wohnst du bereits." else null
            now?.kind == kind && now.systemId == here.id -> "Hier wohnst du bereits."
            GalacticCalendar.age(w.player, w.hour) < 18 -> "Vor dem 18. Geburtstag stellt der Dienst deine Unterkunft."
            w.mentorRelationships.any { it.studentId == w.playerId && it.status == MentorStatus.ACTIVE } -> "Während deiner Ausbildung wohnst du beim Dienst."
            here.controllerId != w.player.factionId -> "${here.name} wird nicht von deiner Seite verwaltet."
            here.id in w.blockades -> "${here.name} ist blockiert. Niemand vermietet jetzt."
            !kind.shared && w.home.household != null -> "Dort ist kein Platz für euch beide."
            !w.rules.unlimitedResources && w.purse() < kind.rent * 2 -> "Miete und Kaution kosten ${kind.rent * 2} Credits, du hast ${w.purse()}."
            else -> null
        }
    }

    // ---- an evening with somebody ------------------------------------------------------------------------------------

    /** What the other one says to an invitation. [hour] and [activity] are what they would like instead. */
    sealed interface Reply {
        data class Yes(val said: String) : Reply
        data class Instead(val hour: Long, val activity: Leisure, val said: String) : Reply
        data class No(val said: String, val reason: String) : Reply
    }

    fun activities(w: WorldState, person: EntityId): List<Leisure> = Leisure.entries.filter { !it.home || residence(w)?.let { r -> r.kind.guests && r.systemId == w.player.locationId } == true }
        .sortedByDescending { a -> w.home.known[person].orEmpty().count { it in a.interests } }

    /** What prevents an invitation from being made at all. */
    fun inviteBlock(w: WorldState, person: EntityId, activity: Leisure, hour: Long): String? {
        val p = w.peopleById[person] ?: return "Diese Person gibt es nicht."
        return when {
            w.playerId in w.captivity || person in w.captivity -> "Gerade nicht möglich."
            !w.together(w.playerId, person) -> "Ihr seid nicht am selben Ort. ${p.name.substringBefore(' ')} ist in ${w.system(p.locationId).name}."
            w.bondWith(person) == null -> "Ihr kennt euch noch nicht."
            hour < w.hour + 1 || hour > w.hour + 7 * 24 -> "Wähle eine Zeit in den nächsten sieben Tagen."
            w.rendezvous.any { it.personId == person } -> "Ihr seid schon verabredet."
            w.rendezvous.any { kotlin.math.abs(it.hour - hour) < 3 } -> "Um diese Zeit bist du schon verabredet."
            w.servicePlan.open.any { hour < it.end && hour + 3 > it.hour } -> "Um diese Zeit hast du Dienst: ${w.servicePlan.open.first { hour < it.end && hour + 3 > it.hour }.kind.label}."
            activity.home && residence(w)?.let { it.kind.guests && it.systemId == w.player.locationId } != true -> "Dafür brauchst du hier eine eigene Wohnung oder ein Zimmer."
            !w.rules.unlimitedResources && w.purse() < activity.cost -> "Das kostet ${activity.cost} Credits, du hast ${w.purse()}."
            else -> null
        }
    }

    private fun dice(w: WorldState, person: EntityId, salt: Long) = Random(w.seed xor (person.value.hashCode() * 7_368_787L) xor (salt * 2_750_159L))

    /** The person decides from their own day, strength, taste and what they think of the player. The same question on the same day gets the same answer. */
    fun reply(w: WorldState, person: EntityId, activity: Leisure, hour: Long): Reply {
        val p = w.peopleById.getValue(person); val b = checkNotNull(w.bondWith(person)); val dice = dice(w, person, w.hour / 24 * 31 + activity.ordinal)
        val liked = NpcDay.interests(p); val friend = ChatDesk.friend(w, person)
        val last = w.home.moments.filter { it.personId == person }.takeLast(3)
        val other = Leisure.entries.filter { a -> !a.home && a != activity && a.interests.any { it in liked } && a.cost <= w.purse() }.let { if (it.isEmpty()) null else it[dice.nextInt(it.size)] }
        fun later(from: Long) = NpcDay.nextFree(w, p, from)?.takeIf { it <= w.hour + 10 * 24 }
        return when {
            w.home.distance[person]?.let { it > w.hour } == true -> Reply.No("Ich brauche noch etwas Abstand. Bitte {gib|geben Sie} mir die Zeit.", "braucht Abstand")
            ChatDesk.hurt(w, p) && b.sympathy < 45 -> Reply.No("Nach dem, was war, gerade lieber nicht.", "ist noch verletzt")
            b.sympathy < 12 && !friend -> Reply.No("Danke, aber dafür kennen wir uns zu wenig.", "kennt dich zu wenig")
            activity.home && b.trust < 32 && !friend -> Reply.No("Bei {dir|Ihnen} zu Hause? Vielleicht später einmal. Ein Spaziergang wäre mir lieber.", "ist das zu früh")
            p.condition.stress >= 75 -> later(w.hour + 60)?.let { Reply.Instead(it, activity, "Ich falle gleich um vor Müdigkeit. ${ChatDesk.moment(w, it).replaceFirstChar(Char::uppercase)}, dann gern.") } ?: Reply.No("Ich kann im Moment einfach nicht mehr. Nicht böse sein.", "ist erschöpft")
            !NpcDay.free(w, p, hour) -> later(w.hour + 2)?.let { Reply.Instead(it, activity, "Da habe ich Dienst. ${ChatDesk.moment(w, it).replaceFirstChar(Char::uppercase)} ginge es.") } ?: Reply.No("In den nächsten Tagen komme ich nicht weg.", "kommt nicht weg")
            other != null && last.count { it.activity == activity } >= 2 -> Reply.Instead(hour, other, "Schon wieder? Wie wäre es mit etwas anderem: ${other.noun}.")
            other != null && activity.interests.none { it in liked } && dice.nextInt(100) < 45 -> Reply.Instead(hour, other, "Ehrlich gesagt liegt mir ${other.noun} mehr. Zur selben Zeit?")
            // People have plans of their own, whatever anybody thinks of them.
            dice.nextInt(100) < (if (friend) 10 else 24) -> later(hour + 20)?.let { Reply.Instead(it, activity, "Da habe ich schon etwas vor. ${ChatDesk.moment(w, it).replaceFirstChar(Char::uppercase)} hätte ich Zeit.") } ?: Reply.No("Die Woche ist schon voll.", "hat eigene Pläne")
            else -> Reply.Yes(listOf("Gern. ${ChatDesk.moment(w, hour).replaceFirstChar(Char::uppercase)}, ich bin da.", "Ja, das passt mir gut.", "Darauf freue ich mich.", "Gut, abgemacht.")[dice.nextInt(4)])
        }
    }

    private val ASK = listOf("Hast du Lust?", "Haben Sie Lust?")
    /** Whom the player has already asked today. The answer stands, asking again the same evening would not change it. */
    fun asked(w: WorldState): List<EntityId> = w.chats.filter { c -> c.kind == ChatKind.DIRECT && c.messages.any { m -> m.author == w.playerId && m.hour / 24 == w.hour / 24 && ASK.any { m.text.endsWith(it) } } }.mapNotNull { c -> c.members.firstOrNull { it != w.playerId } }

    private fun invite(w: WorldState, o: HomeOrder.Invite): OrderResult {
        if (inviteBlock(w, o.person, o.activity, o.hour) != null) return OrderResult.Refused(Rejection.INVALID)
        val asked = ChatDesk.written(w, o.person, w.playerId, "${ChatDesk.moment(w, o.hour).replaceFirstChar(Char::uppercase)}: ${o.activity.noun}. ${if (ChatDesk.familiar(w, o.person)) ASK.first() else ASK.last()}")
        return OrderResult.Applied(when (val r = reply(w, o.person, o.activity, o.hour)) {
            is Reply.Yes -> date(ChatDesk.written(asked, o.person, o.person, polite(w, o.person, r.said)), o.person, o.activity, o.hour)
            is Reply.Instead -> ChatDesk.written(asked, o.person, o.person, polite(w, o.person, r.said), ChatProposal(ProposalKind.MEETING, "${r.activity.label} · ${ChatDesk.moment(w, r.hour)} · ${w.system(w.player.locationId).name}",
                o.person, w.player.locationId, hour = r.hour, untilHour = r.hour, note = r.activity.noun, activity = r.activity))
            is Reply.No -> ChatDesk.written(asked, o.person, o.person, polite(w, o.person, r.said))
        })
    }
    private fun date(w: WorldState, person: EntityId, activity: Leisure, hour: Long) = w.copy(nextId = w.nextId + 1,
        rendezvous = w.rendezvous + Rendezvous(EntityId("date.run.${w.nextId}"), person, hour, w.player.locationId, activity.noun, Chats.direct(person), activity = activity))

    /** What the two would like to do, for people who invite of their own accord. */
    internal fun wish(w: WorldState, p: Person): Leisure = Leisure.entries.filter { a -> !a.home && a.interests.any { it in NpcDay.interests(p) } && w.home.moments.lastOrNull { it.personId == p.id }?.activity != a }.let { it[dice(w, p.id, w.hour / 24).nextInt(it.size)] }

    /** An invitation this person makes of their own accord, in an hour in which they are really free. */
    internal fun proposal(w: WorldState, p: Person): ChatProposal? {
        if (!w.together(w.playerId, p.id)) return null
        val hour = NpcDay.nextFree(w, p, w.hour + 3)?.takeIf { it - w.hour <= 72 && it % 24 in 9..21 } ?: return null
        if (w.servicePlan.open.any { hour < it.end && hour + 3 > it.hour } || w.rendezvous.any { kotlin.math.abs(it.hour - hour) < 3 }) return null
        val a = wish(w, p)
        return ChatProposal(ProposalKind.MEETING, "${a.label} · ${ChatDesk.moment(w, hour)} · ${w.system(p.locationId).name}", p.id, p.locationId, hour = hour, untilHour = hour, note = a.noun, activity = a)
    }

    /** What becomes of an evening that has really taken place. Called with the ordinary effects of a meeting already in the world. */
    internal fun held(start: WorldState, date: Rendezvous, came: Boolean): WorldState {
        val p = start.peopleById[date.personId] ?: return start; val a = date.activity
        if (!came) return start.moment(SharedMoment(start.hour, p.id, date.systemId, a, MomentMood.MISSED, "${date.what.replaceFirstChar(Char::uppercase)} mit ${p.name.substringBefore(' ')} ist ausgefallen."))
        val liked = NpcDay.interests(p); val shared = a?.interests.orEmpty().filter { it in liked }
        val again = start.home.moments.filter { it.personId == p.id }.takeLast(3).count { it.activity == a && a != null }
        val b = start.bondWith(p.id)
        val score = 40 + 16 * shared.size + (b?.sympathy ?: 0) / 5 - p.condition.stress / 6 - 13 * again + (if (a?.home == true) (start.home.residence?.kind?.recovery ?: 0) / 3 else 0) + dice(start, p.id, date.hour).nextInt(-13, 14)
        val mood = when { score >= 72 -> MomentMood.SPECIAL; score >= 42 -> MomentMood.GOOD; else -> MomentMood.PLAIN }
        val note = Evenings.words(a, mood, p.name.substringBefore(' '), dice(start, p.id, date.hour + 1))
        val calm = (a?.calm ?: 6) / if (mood == MomentMood.PLAIN) 3 else 2
        var w = start.moment(SharedMoment(start.hour, p.id, date.systemId, a, mood, note)).pocket(-(a?.cost ?: 0)).formed(p.id, stress = -calm).formed(start.playerId, stress = -calm)
        w = when (mood) { MomentMood.SPECIAL -> w.bound(p.id, trust = 2, sympathy = 4).fond(p.id, 3); MomentMood.PLAIN -> w.bound(p.id, sympathy = -3); else -> w.bound(p.id, sympathy = 1) }
        if (shared.isNotEmpty()) w = w.copy(home = w.home.copy(known = w.home.known + (p.id to w.home.known[p.id].orEmpty() + shared)))
        // The memory of the other one keeps what and where, the words of the evening stay with the moment.
        w = w.copy(people = w.people.map { x -> if (x.id != p.id) x else x.copy(memories = x.memories.map { m -> if (m.hour == w.hour && m.otherId == w.playerId && m.event == EventKind.RELATIONSHIP) m.copy(impact = if (mood == MomentMood.SPECIAL) maxOf(m.impact, 6) else m.impact) else m }) })
        return progress(w, p.id)
    }

    // ---- living together ---------------------------------------------------------------------------------------------

    fun togetherBlock(w: WorldState, person: EntityId): String? {
        val p = w.peopleById[person] ?: return "Diese Person gibt es nicht."; val r = w.home.residence
        return when {
            w.home.household != null -> "Du teilst dein Zuhause bereits."
            !ChatDesk.partner(w, person) -> "Zusammenziehen könnt ihr erst, wenn ihr ein Paar seid."
            GalacticCalendar.age(p, w.hour) < 18 || GalacticCalendar.age(w.player, w.hour) < 18 -> "Das steht nur Erwachsenen offen."
            Bonds.dependence(w, w.playerId, person) != null -> Bonds.dependence(w, w.playerId, person)
            r == null || !r.kind.shared -> "Dafür braucht ihr eine Wohnung oder ein Haus."
            !w.together(w.playerId, person) || w.player.locationId != r.systemId -> "Das besprecht ihr am besten dort, wo ihr wohnen wollt: ${w.system(r.systemId).name}."
            w.home.moments.count { it.personId == person && it.mood != MomentMood.MISSED } < 3 -> "Verbringt erst mehr Zeit miteinander. Drei gemeinsame Abende sollten es sein."
            p.memories.any { it.otherId == w.playerId && it.note == ASKED && w.hour - it.hour < REFUSED } -> "Du hast vor Kurzem gefragt. Lass der Antwort Zeit."
            else -> null
        }
    }
    private const val ASKED = "Die Frage nach einem gemeinsamen Zuhause"

    private fun moveIn(w: WorldState, person: EntityId): OrderResult {
        if (togetherBlock(w, person) != null) return OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED)
        val p = w.peopleById.getValue(person); val b = w.bondWith(person)!!
        val asked = ChatDesk.written(w, person, w.playerId, "Ich habe nachgedacht. Willst du bei mir einziehen?")
        val score = b.trust + b.sympathy + b.affection - p.condition.stress / 2 - (p.personality.assertiveness - 50) / 3 + dice(w, person, w.hour / 24).nextInt(-15, 16)
        return OrderResult.Applied(if (score < 150) ChatDesk.written(asked, person, person, "Das ehrt mich. Aber ich brauche noch meine eigene Tür. Frag mich später noch einmal.")
            .copy(people = asked.people.map { if (it.id == person) it.remembering(CharacterMemory(w.hour, w.playerId, EventKind.PERSONNEL_RECORD, 0, w.player.locationId, ASKED)) else it })
        else ChatDesk.written(asked, person, person, "Ja. Aber die Hälfte vom Regal gehört mir.").copy(home = asked.home.copy(household = Household(person, w.hour))).moment(SharedMoment(w.hour, person, w.player.locationId, null, MomentMood.SPECIAL, "${p.name.substringBefore(' ')} zieht bei dir ein."))
            .recordEvent(EventKind.RELATIONSHIP, person, "Gemeinsames Zuhause", "${p.name} und ${w.player.name} wohnen jetzt zusammen", setOf(person, w.playerId), systemId = w.player.locationId))
    }

    fun planBlock(w: WorldState, plan: HomePlan): String? { val h = w.home.household; val r = w.home.residence
        return when {
            h == null -> "Das ist ein Vorhaben für zwei. Dafür braucht es ein gemeinsames Zuhause."
            h.plan != null -> "Ihr habt schon ein Vorhaben: ${h.plan!!.plan.label}."
            h.has(plan) -> "Das habt ihr bereits geschafft."
            plan == HomePlan.GARDEN && r?.kind != HomeKind.HOUSE -> "Einen Garten gibt es nur am Haus."
            plan == HomePlan.WARD && w.hour - h.sinceHour < 60 * 24 -> "Das entscheidet man nicht nach wenigen Wochen. Wohnt erst zwei Monate zusammen."
            plan == HomePlan.WARD && h.plans.none { it.doneHour != null } -> "Bringt erst ein kleineres Vorhaben zu Ende."
            plan == HomePlan.WARD && (GalacticCalendar.age(w.player, w.hour) < 21 || w.peopleById[h.personId]?.let { GalacticCalendar.age(it, w.hour) < 21 } == true) -> "Dafür müsst ihr beide mindestens 21 sein."
            h.plans.any { it.plan == plan && it.doneHour == null } -> "Daran arbeitet ihr bereits."
            !w.rules.unlimitedResources && w.purse() < plan.credits -> "Das kostet ${plan.credits} Credits, du hast ${w.purse()}."
            else -> null
        } }

    /** The other one has a say in it as well. */
    fun agrees(w: WorldState, plan: HomePlan): String? { val p = w.home.household?.let { w.peopleById[it.personId] } ?: return "Niemand ist da."
        return when { p.condition.stress >= 70 -> "${p.name.substringBefore(' ')} ist zu erschöpft für ein neues Vorhaben."; plan == HomePlan.WARD && p.personality.empathy < 40 -> "${p.name.substringBefore(' ')} möchte diese Verantwortung nicht. Das ist ein Nein, und es gilt."
            plan == HomePlan.TABLE && p.personality.assertiveness < 30 && p.personality.empathy < 45 -> "${p.name.substringBefore(' ')} mag keine vollen Räume."; else -> null } }

    private fun progress(w: WorldState, person: EntityId): WorldState {
        val h = w.home.household?.takeIf { it.personId == person } ?: return w; val now = h.plan ?: return w
        val next = now.copy(evenings = now.evenings + 1); val done = next.evenings >= now.plan.evenings
        val saved = w.copy(home = w.home.copy(household = h.copy(plans = h.plans.map { if (it === now) next.copy(doneHour = if (done) w.hour else null) else it })))
        if (!done) return saved
        return saved.moment(SharedMoment(w.hour, person, w.player.locationId, null, MomentMood.SPECIAL, "${now.plan.done}.")).formed(w.playerId, stress = -8, morale = 6).formed(person, stress = -8, morale = 6).bound(person, trust = 4, sympathy = 4)
            .recordEvent(EventKind.RELATIONSHIP, person, now.plan.label, now.plan.done, setOf(person, w.playerId), systemId = w.player.locationId)
    }

    // ---- distance and parting ----------------------------------------------------------------------------------------

    private fun part(w: WorldState, person: EntityId, bond: Boolean): OrderResult {
        val p = w.peopleById[person] ?: return OrderResult.Refused(Rejection.INVALID)
        val lived = w.home.household?.personId == person
        if (!lived && !(bond && ChatDesk.partner(w, person))) return OrderResult.Refused(Rejection.RELATIONSHIP_REQUIRED)
        return OrderResult.Applied(parted(w, p, bond && ChatDesk.partner(w, person), "Du hast die Entscheidung ausgesprochen."))
    }
    internal fun parted(w: WorldState, p: Person, bond: Boolean, note: String): WorldState {
        val out = setOf(RelationshipType.PARTNER, RelationshipType.SPOUSE)
        val text = if (bond) "${p.name.substringBefore(' ')} und du geht getrennte Wege." else "${p.name.substringBefore(' ')} zieht aus. Ihr bleibt verbunden."
        return w.copy(home = w.home.copy(household = w.home.household?.takeIf { it.personId != p.id }, parted = if (bond) w.home.parted + (p.id to w.hour) else w.home.parted, distance = if (bond) w.home.distance + (p.id to w.hour + 21 * 24) else w.home.distance),
            relationships = w.relationships.map { r -> if (setOf(r.from, r.to) != setOf(w.playerId, p.id)) r else if (bond) r.copy(types = r.types - out + RelationshipType.FRIEND, affection = r.affection / 3, sympathy = (r.sympathy - 14).coerceAtLeast(0), trust = (r.trust - 6).coerceAtLeast(0), lastInteractionHour = w.hour) else r.copy(sympathy = (r.sympathy - 5).coerceAtLeast(0)) },
            people = w.people.map { if (it.id == p.id) it.remembering(CharacterMemory(w.hour, w.playerId, EventKind.CONFLICT, if (bond) -9 else -3, w.player.locationId, if (bond) "Unsere Trennung" else "Der Auszug")) else it })
            .moment(SharedMoment(w.hour, p.id, w.player.locationId, null, MomentMood.PLAIN, "$text $note".trim())).formed(p.id, stress = 8, morale = -6).formed(w.playerId, stress = 8, morale = -6)
            .recordEvent(EventKind.RELATIONSHIP, p.id, if (bond) "Trennung" else "Auszug", if (bond) "${p.name} und ${w.player.name} haben sich getrennt" else "${p.name} und ${w.player.name} wohnen nicht mehr zusammen", setOf(p.id, w.playerId), systemId = w.player.locationId)
    }

    // ---- what other people want for themselves -----------------------------------------------------------------------

    fun aspiration(w: WorldState, person: EntityId): Aspiration? = w.home.aspirations.lastOrNull { it.personId == person }
    fun helpBlock(w: WorldState, person: EntityId): String? { val a = aspiration(w, person)
        return when { a == null || !a.open -> "Gerade gibt es kein eigenes Vorhaben."; !w.together(w.playerId, person) -> "Dafür müsst ihr am selben Ort sein."; a.helpedHour?.let { w.hour - it < HELP } == true -> "Du hast vor Kurzem geholfen. Der Rest ist nicht deine Sache."
            w.home.distance[person]?.let { it > w.hour } == true -> "Braucht gerade Abstand."; else -> null } }

    internal fun handle(w: WorldState, order: HomeOrder): OrderResult {
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (w.playerId in w.captivity) return OrderResult.Refused(Rejection.CAPTIVE)
        if (w.tactical != null || w.ground != null) return OrderResult.Refused(Rejection.IN_BATTLE)
        return when (order) {
            is HomeOrder.Move -> if (block(w, order.kind) != null) OrderResult.Refused(Rejection.QUALIFICATIONS) else OrderResult.Applied(
                if (order.kind == HomeKind.SERVICE) w.copy(home = w.home.copy(residence = null)).let { x -> x.home.household?.let { h -> x.peopleById[h.personId]?.let { parted(x, it, false, "Die gemeinsame Wohnung ist aufgegeben.") } } ?: x }.recordEvent(EventKind.PERSONNEL_RECORD, null, "Unterkunft", "${w.player.name} wohnt wieder in der Dienstunterkunft", setOf(w.playerId), systemId = w.player.locationId)
                else w.pocket(if (w.rules.unlimitedResources) 0 else -order.kind.rent * 2).copy(home = w.home.copy(residence = Residence(order.kind, w.player.locationId, w.hour, w.hour + HomeLife.MONTH)))
                    .recordEvent(EventKind.PERSONNEL_RECORD, null, "Unterkunft", "${w.player.name} zieht um: ${order.kind.label} in ${w.system(w.player.locationId).name}", setOf(w.playerId), systemId = w.player.locationId))
            is HomeOrder.Invite -> invite(w, order)
            is HomeOrder.Encourage -> if (helpBlock(w, order.person) != null) OrderResult.Refused(Rejection.COOLDOWN) else { val a = aspiration(w, order.person)!!; val p = w.peopleById.getValue(order.person)
                OrderResult.Applied(w.copy(home = w.home.copy(aspirations = w.home.aspirations.map { if (it === a) it.copy(progress = (it.progress + 9).coerceAtMost(99), stalled = 0, helpedHour = w.hour) else it }, known = w.home.known + (p.id to w.home.known[p.id].orEmpty() + a.kind.interest)))
                    .bound(p.id, trust = 2, sympathy = 2).formed(p.id, stress = -3).moment(SharedMoment(w.hour, p.id, w.player.locationId, null, MomentMood.GOOD, "Du hilfst ${p.name.substringBefore(' ')}: ${a.kind.label}."))) }
            is HomeOrder.LiveTogether -> moveIn(w, order.person)
            is HomeOrder.Plan -> if (planBlock(w, order.plan) != null || agrees(w, order.plan) != null) OrderResult.Refused(Rejection.QUALIFICATIONS) else w.home.household!!.let { h -> OrderResult.Applied(w.pocket(-order.plan.credits).copy(home = w.home.copy(household = h.copy(plans = h.plans + PlanProgress(order.plan, w.hour))))) }
            is HomeOrder.Distance -> if (order.weeks !in 1..4 || w.bondWith(order.person) == null) OrderResult.Refused(Rejection.INVALID) else
                OrderResult.Applied(ChatDesk.written(w.copy(home = w.home.copy(distance = w.home.distance + (order.person to w.hour + order.weeks * 7 * 24L)), rendezvous = w.rendezvous.filter { it.personId != order.person }), order.person, w.playerId, if (ChatDesk.familiar(w, order.person)) "Ich brauche etwas Abstand. Das liegt nicht nur an dir." else "Ich brauche etwas Abstand."))
            is HomeOrder.Part -> part(w, order.person, order.bond)
        }
    }

    // ---- time --------------------------------------------------------------------------------------------------------

    /** Once a day, in the evening: rent, pay, plans of other people, and the end of a time of distance. */
    internal fun day(start: WorldState): WorldState {
        var w = start; val day = w.hour / 24
        if (w.hour > 0 && w.hour % HomeLife.MONTH == 0L) { val rank = w.membershipsByPerson[w.playerId].orEmpty().maxOfOrNull { w.ranksById[it.rankId]?.level ?: 0 } ?: 0
            if (w.home.residence != null) w = w.pocket(PAY + PAY_RANK * rank) }
        w.home.residence?.let { r -> when {
            w.hour >= r.paidUntil && (w.purse() >= r.kind.rent || w.rules.unlimitedResources) -> w = w.pocket(if (w.rules.unlimitedResources) 0 else -r.kind.rent).copy(home = w.home.copy(residence = r.copy(paidUntil = r.paidUntil + HomeLife.MONTH, owing = false)))
            w.hour >= r.paidUntil + GRACE -> { val out = w.home.household?.let { h -> w.peopleById[h.personId] }
                w = w.copy(home = w.home.copy(residence = null)).recordEvent(EventKind.PERSONNEL_RECORD, null, "Unterkunft", "Die Miete blieb zwei Wochen offen. ${w.player.name} wohnt wieder in der Dienstunterkunft", setOf(w.playerId), systemId = r.systemId)
                if (out != null) w = parted(w, out, false, "Die Wohnung ist weg.") }
            w.hour >= r.paidUntil && !r.owing -> w = w.copy(home = w.home.copy(residence = r.copy(owing = true)))
        } }
        w.home.household?.let { h -> val p = w.peopleById[h.personId]
            if (p == null) w = w.copy(home = w.home.copy(household = null))
            else if (atHome(w) && w.together(w.playerId, p.id)) { w = w.formed(p.id, stress = -1).formed(w.playerId, stress = -1)
                // Side by side is not the same as together.
                val last = w.home.moments.lastOrNull { it.personId == p.id && it.mood != MomentMood.MISSED }?.hour ?: h.sinceHour
                if (w.hour - last >= 21 * 24 && (w.hour - last) / 24 % 7 == 0L) w = w.bound(p.id, sympathy = -2) } }
        w.home.distance.filter { it.value <= w.hour }.keys.forEach { id -> w = w.copy(home = w.home.copy(distance = w.home.distance - id))
            if (ChatDesk.reachable(w, id) && ChatDesk.mayWrite(w, id)) w = ChatDesk.written(w, id, id, polite(w, id, "Die Zeit hat gutgetan. Wenn {du magst|Sie mögen}, können wir wieder reden.")) }
        return if (day % 7 == 3L) aims(w) else w
    }
    private const val PAY = 45L
    private const val PAY_RANK = 12L
    /** What comes in each month besides duty. Shown with the rent. */
    fun pay(w: WorldState) = PAY + PAY_RANK * (w.membershipsByPerson[w.playerId].orEmpty().maxOfOrNull { w.ranksById[it.rankId]?.level ?: 0 } ?: 0)

    /** Once a week the plans of the people around the player move on, or do not. */
    private fun aims(start: WorldState): WorldState {
        var w = start
        val circle = w.relationshipsByPerson[w.playerId].orEmpty().filter { it.to !in w.unmet && it.to !in w.captivity && (it.sympathy >= 18 || it.types.any { t -> t in ChatDesk.close }) }.sortedByDescending { it.sympathy + it.affection }.take(10).mapNotNull { w.peopleById[it.to] }
        for (p in circle) {
            val a = aspiration(w, p.id); val dice = dice(w, p.id, w.hour / 168)
            if (a == null || !a.open && w.hour - a.endHour!! > 60 * 24) {
                val mine = NpcDay.interests(p); val kind = AspirationKind.entries.filter { it.interest in mine && w.home.aspirations.none { old -> old.personId == p.id && old.kind == it } }
                if (kind.isEmpty()) continue
                w = w.copy(home = w.home.copy(aspirations = (w.home.aspirations + Aspiration(p.id, kind[dice.nextInt(kind.size)], w.hour)).let { list -> list.filter { it.open } + list.filter { !it.open }.takeLast(HomeLife.ASPIRATIONS - 10) }.sortedBy { it.startHour }))
            } else if (a.open) {
                val step = if (p.condition.stress >= 60) 0 else (3 + p.skills[Skill.DISCIPLINE] / 22 + p.condition.morale / 40 + dice.nextInt(-2, 5)).coerceAtLeast(0)
                val next = a.copy(progress = a.progress + step, stalled = if (step == 0) a.stalled + 1 else 0)
                val end = when { next.progress >= 100 -> next.copy(progress = 100, endHour = w.hour); next.stalled >= 6 -> next.copy(endHour = w.hour, given = true); else -> next }
                w = w.copy(home = w.home.copy(aspirations = w.home.aspirations.map { if (it === a) end else it }))
                if (!end.open) { w = if (end.given) w.formed(p.id, morale = -5) else w.formed(p.id, morale = 8, stress = -6, experience = 2).skilled(p.id, a.kind.skill, 2)
                    w = w.recordEvent(EventKind.PERSONNEL_RECORD, p.id, "Eigenes Vorhaben", if (end.given) "${p.name} hat aufgegeben: ${a.kind.label}" else "${p.name} hat ${a.kind.done}", setOf(p.id), systemId = p.locationId) }
            }
        }
        return w
    }

    internal fun polite(w: WorldState, person: EntityId, text: String) = TaleDesk.polite(w, person, text)
    private fun WorldState.moment(m: SharedMoment) = copy(home = home.copy(moments = (home.moments + m).takeLast(HomeLife.MOMENTS)))
    private fun WorldState.fond(person: EntityId, change: Int) = copy(relationships = relationships.map { r -> if (setOf(r.from, r.to) != setOf(playerId, person) || Bonds.dependence(this, playerId, person) != null || GalacticCalendar.age(player, hour) < 18 || peopleById[person]?.let { GalacticCalendar.age(it, hour) < 18 } != false) r else r.copy(affection = (r.affection + change).coerceIn(0, 100)) })
}

/** What is left of an evening, in one sentence. */
internal object Evenings {
    private val lines: Map<Leisure?, Triple<List<String>, List<String>, List<String>>> = mapOf(
        Leisure.MEAL to Triple(listOf("Das Lokal schloss, und ihr habt es nicht gemerkt.", "{n} erzählte beim Nachtisch von früher. Zum ersten Mal."), listOf("Ein guter Tisch am Fenster, keine Eile.", "Das Essen war mäßig, das Gespräch nicht."), listOf("Es war laut, und jeder hing den eigenen Gedanken nach.")),
        Leisure.WALK to Triple(listOf("Ihr seid bis zu den alten Docks gelaufen und habt den Rückweg vergessen.", "{n} blieb stehen, sah nach oben und sagte lange nichts. Es war kein leeres Schweigen."), listOf("Eine Runde um den Hafen, dann noch eine.", "Kalte Luft, langsame Schritte."), listOf("Es regnete, und keiner wollte es zuerst sagen.")),
        Leisure.CONCERT to Triple(listOf("Beim letzten Lied standen alle auf. {n} auch, als Erstes.", "Ihr summt die Melodie noch auf dem Heimweg."), listOf("Drei Musiker, ein schiefes Klavier, ein schöner Abend.", "{n} kannte jedes Stück."), listOf("Die Musik war zu laut zum Reden und zu leise zum Vergessen.")),
        Leisure.GAME to Triple(listOf("Vier Partien. {n} gewann drei davon und behauptet, es waren fünf.", "Ein Zug, den keiner von euch kommen sah. Ihr habt das Brett so stehen lassen."), listOf("Eine Revanche steht noch aus.", "{n} denkt beim Spielen laut. Das half dir nicht."), listOf("Die Partie zog sich, und am Ende war es beiden egal.")),
        Leisure.SPORT to Triple(listOf("Auf der letzten Runde wolltet ihr beide aufgeben. Keiner hat es getan.", "{n} lachte, als ihr am Boden lagt. Ansteckend."), listOf("Müde Beine, klarer Kopf.", "{n} gibt das Tempo vor, du hältst mit."), listOf("Heute lief es bei keinem von euch.")),
        Leisure.OUTING to Triple(listOf("Von oben sah die Stadt klein aus, und der Krieg auch.", "Ihr habt den letzten Transport zurück fast verpasst. Fast."), listOf("Brot, Käse und eine Decke im Wind.", "{n} kannte einen Weg, den es auf keiner Karte gibt."), listOf("Die Aussicht lag im Nebel.")),
        Leisure.WORKBENCH to Triple(listOf("Es brummt. Niemand weiß, warum, aber es brummt.", "Ihr habt bis Mitternacht geschraubt und kein Teil übrig behalten."), listOf("Drei Schrauben zu viel, aber es läuft.", "{n} hält die Lampe, du suchst den Fehler."), listOf("Danach war mehr kaputt als vorher.")),
        Leisure.READ to Triple(listOf("Zwei Stunden kein Wort. Beim Gehen sagte {n}: Das war schön.", "{n} las dir eine Seite vor. Nur eine."), listOf("Tee, Papier, Ruhe.", "Ihr habt die Bücher getauscht."), listOf("{n} schlief nach zehn Minuten ein.")),
        Leisure.COOK to Triple(listOf("Es ist angebrannt. Ihr habt trotzdem alles gegessen und nur gelacht.", "{n} rührte, du hast geschnitten. Als hättet ihr es immer so gemacht."), listOf("Zu viel Salz, gute Gesellschaft.", "{n} hat das Rezept verbessert, ohne zu fragen."), listOf("Ihr standet euch in der Küche im Weg.")),
        Leisure.EVENING to Triple(listOf("Das Licht aus, das Fenster offen. {n} blieb länger als geplant.", "Ihr habt über alles geredet, nur nicht über den Krieg."), listOf("Alte Geschichten und eine Decke zu wenig.", "Ein Abend, an dem nichts passierte. Genau das war gut."), listOf("{n} sah oft auf die Uhr.")),
        null to Triple(listOf("Ein Abend, der länger wurde als geplant."), listOf("Ein ruhiger Abend zusammen."), listOf("Ein Abend, an dem nicht viel gesagt wurde.")),
    )
    fun words(a: Leisure?, mood: MomentMood, name: String, dice: Random): String = lines.getValue(a).let { (best, good, plain) -> when (mood) { MomentMood.SPECIAL -> best; MomentMood.GOOD -> good; else -> plain } }.let { it[dice.nextInt(it.size)] }.replace("{n}", name)
}

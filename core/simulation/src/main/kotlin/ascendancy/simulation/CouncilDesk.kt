package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

sealed interface CouncilOrder : Order {
    /** Brings a motion in, or asks a member to do it when the player has no right of their own. */
    data class Propose(override val id: EntityId, override val actor: EntityId, val kind: MotionKind, val place: EntityId, val scale: MotionScale) : CouncilOrder
    data class Persuade(override val id: EntityId, override val actor: EntityId, val motion: EntityId, val member: EntityId, val appeal: Appeal) : CouncilOrder
    data class Cast(override val id: EntityId, override val actor: EntityId, val motion: EntityId, val ballot: Ballot) : CouncilOrder
    data class CallVote(override val id: EntityId, override val actor: EntityId, val motion: EntityId) : CouncilOrder
    data class Withdraw(override val id: EntityId, override val actor: EntityId, val motion: EntityId) : CouncilOrder
    data class Answer(override val id: EntityId, override val actor: EntityId, val accept: Boolean) : CouncilOrder
    data class StandForChair(override val id: EntityId, override val actor: EntityId) : CouncilOrder
    data class StepDown(override val id: EntityId, override val actor: EntityId) : CouncilOrder
    data class Offer(override val id: EntityId, override val actor: EntityId, val kind: TreatyKind, val partner: EntityId, val place: EntityId, val other: EntityId, val days: Int, val gift: Long) : CouncilOrder
    data class Settle(override val id: EntityId, override val actor: EntityId, val treaty: EntityId, val move: TreatyMove) : CouncilOrder
}

enum class TreatyMove(val label: String, val text: String) {
    ACCEPT("Gegenangebot annehmen", "Das Abkommen geht zu diesen Bedingungen in den Ausschuss."),
    INSIST("Auf dem Angebot bestehen", "Einmal möglich. Es kann gelingen oder das Ende der Gespräche sein."),
    WITHDRAW("Angebot zurückziehen", "Die Gespräche enden ohne Ergebnis. Niemand nimmt es übel."),
    TERMINATE("Abkommen kündigen", "Es endet sofort. Beim nächsten Mal wird der Partner vorsichtiger sein."),
}

/**
 * The committee of the player's side and its agreements with others: request, preparation, vote, work on site, result and what is left of it a month later.
 * The members judge by their field, the need on site, the price, the person who asks and what they have been told. Nothing here guarantees a yes.
 */
object CouncilDesk {
    private const val HOUR = 10
    private const val OWN_PAUSE = 21
    private const val OWN_REST = 12
    private const val INFLUENCE_ADVISER = 6
    private const val INFLUENCE_MEMBER = 22
    private const val INFLUENCE_CHAIR = 48
    const val CONCESSION = 4
    val GIFTS = listOf(0L, 1_000L, 2_500L)
    val TERMS = listOf(30, 60, 90)

    fun title(w: WorldState) = when (w.playerFaction.allegiance) { Allegiance.REPUBLIC -> "Versorgungsausschuss der Republik"; Allegiance.SEPARATIST -> "Wirtschaftsrat der Konföderation"; Allegiance.NEUTRAL -> "Rat der freien Häfen" }

    // ---- who sits there and who may do what --------------------------------------------------------------------------

    /** Civilians of the own side who are there and free. Known figures of the saga are left out: the game does not put decisions into their mouths. */
    private fun eligible(w: WorldState): List<Person> {
        val uniform = setOf(ServiceTrack.NAVY, ServiceTrack.ARMY, ServiceTrack.ENLISTED, ServiceTrack.COMMAND, ServiceTrack.JEDI)
        return w.people.filter { p -> p.factionId == w.player.factionId && p.id != w.playerId && p.age >= 21 && !p.isClone && p.id !in w.captivity && p.id !in w.unmet && p.aboard == null && CanonRegister.forPerson(p.id) == null &&
            w.encounters.none { it.personId == p.id } && w.membershipsByPerson[p.id].orEmpty().none { m -> w.ranksById[m.rankId]?.track in uniform } }
    }

    private val seats = listOf(CouncilFocus.BUDGET, CouncilFocus.SECURITY, CouncilFocus.TRAFFIC, CouncilFocus.WELFARE, CouncilFocus.FOREIGN, CouncilFocus.WELFARE, CouncilFocus.TRAFFIC)

    /** Fills empty seats. Whoever has left the side, is held or no longer lives makes room. */
    fun convene(start: WorldState): WorldState {
        val able = eligible(start); val ids = able.map { it.id }.toSet()
        val here = start.council.members.filter { m -> m.personId in ids }
        if (here.size == minOf(Council.SEATS, able.size) && here.size == start.council.members.size) return start
        val left = seats.toMutableList().also { list -> here.forEach { list.remove(it.focus) } }
        val members = here.toMutableList()
        fun house(p: EntityId) = start.membershipsByPerson[p].orEmpty().firstOrNull()?.organizationId
        for (focus in left) {
            val free = able.filter { p -> members.none { it.personId == p.id } }
            val limited = free.filter { p -> members.count { house(it.personId) == house(p.id) } < 3 }.ifEmpty { free }
            // Two members with the same picture in one list would look like a mistake.
            val faces = members.mapNotNull { m -> able.first { it.id == m.personId }.portrait }.toSet()
            val next = limited.filter { it.portrait == null || it.portrait !in faces }.ifEmpty { limited }.maxWithOrNull(compareBy({ it.skills[focus.skill] }, { it.id.value })) ?: break
            members += CouncilMember(next.id, focus, start.hour)
        }
        // Three people are the least that can form a majority.
        return start.copy(council = start.council.copy(members = if (members.size < 3) emptyList() else members.sortedBy { it.focus.ordinal }, grantHour = if (start.council.grantHour == 0L) start.hour else start.council.grantHour,
            lastMotionHour = if (start.council.lastMotionHour == 0L) start.hour else start.council.lastMotionHour))
    }

    /** A command over ships or troops and a vote do not go together. The seat stays, the voice rests. */
    fun suspended(w: WorldState): Boolean = w.council.seat >= CouncilSeat.MEMBER && w.responsibilities(w.playerId).any { it.military }
    fun voice(w: WorldState): Boolean = w.council.seat >= CouncilSeat.MEMBER && !suspended(w) && w.playerId !in w.captivity

    /** What is missing for the next step, in words. Null: the step is open. */
    fun nextSeat(w: WorldState): Pair<CouncilSeat, String?>? = w.council.let { c -> when (c.seat) {
        CouncilSeat.NONE -> CouncilSeat.ADVISER to need(c, INFLUENCE_ADVISER, 1)
        CouncilSeat.ADVISER -> CouncilSeat.MEMBER to (if (w.responsibilities(w.playerId).any { it.military }) "Wer ein militärisches Kommando führt, darf beraten, aber nicht abstimmen." else need(c, INFLUENCE_MEMBER, 3))
        CouncilSeat.MEMBER -> CouncilSeat.CHAIR to (if (suspended(w)) "Deine Stimme ruht, solange du ein militärisches Kommando führst." else need(c, INFLUENCE_CHAIR, 6) ?: c.candidacyHour?.takeIf { w.hour - it < 60 * 24 }?.let { "Nach der letzten Wahl kannst du erst in ${((60 * 24 - (w.hour - it)) + 23) / 24} Tagen wieder antreten." })
        CouncilSeat.CHAIR -> null
    } }
    private fun need(c: Council, influence: Int, passed: Int): String? = listOfNotNull("Einfluss ${c.influence} von $influence".takeIf { c.influence < influence }, "${c.passed} von $passed Anträgen durchgesetzt".takeIf { c.passed < passed }).joinToString(", ").ifEmpty { null }

    // ---- what a member thinks ----------------------------------------------------------------------------------------

    data class Reason(val text: String, val points: Int)
    data class Stance(val score: Int, val reasons: List<Reason>) {
        val label get() = when { score >= 25 -> "Dafür"; score >= 8 -> "Eher dafür"; score > -8 -> "Offen"; score > -25 -> "Eher dagegen"; else -> "Dagegen" }
        val ballot get() = when { score > 6 -> Ballot.YES; score < -6 -> Ballot.NO; else -> Ballot.ABSTAIN }
    }

    /** How much a world needs this, from its own figures. */
    fun need(s: StarSystem, kind: MotionKind): Int { val e = s.economy ?: return 0
        return when (kind) {
            MotionKind.SUPPLY -> if (e.shortage) 34 else (150 - minOf(e.stock.alloy, e.stock.fuel).toInt()) / 6
            MotionKind.INFRASTRUCTURE -> (78 - e.infrastructure) * 9 / 10 + if (e.rebuild != null) 8 else 0
            MotionKind.RELIEF -> (70 - e.security) * 9 / 10 + if (e.rebuild != null) 16 else 0
            MotionKind.TREATY, MotionKind.REGION, MotionKind.CONVOYS, MotionKind.YARD -> 0
        }.coerceIn(-30, 34) }

    /** The same for programmes that look beyond a single world. */
    fun need(w: WorldState, s: StarSystem, kind: MotionKind): Int = when (kind) {
        MotionKind.REGION -> region(w, s).map { (78 - it.economy!!.infrastructure) * 9 / 10 + if (it.economy!!.rebuild != null) 8 else 0 }.let { if (it.isEmpty()) -30 else it.average().toInt() + 4 }.coerceIn(-30, 34)
        MotionKind.CONVOYS -> short(w, s).let { list -> if (donors(w, list).isEmpty()) -30 else list.map { need(it, MotionKind.SUPPLY) }.average().toInt() + 6 }.coerceIn(-30, 34)
        MotionKind.YARD -> yard(w, s)?.let { y -> w.ordersListByYard[y.id].orEmpty().size * 12 - 6 + (if (y.slots <= 1) 12 else 0) + ((s.economy?.infrastructure ?: 0) - 60) / 4 }?.coerceIn(-30, 34) ?: -30
        else -> need(s, kind)
    }
    private fun own(w: WorldState, s: StarSystem) = s.controllerId == w.player.factionId && s.economy != null
    fun region(w: WorldState, s: StarSystem) = w.systems.filter { it.region == s.region && own(w, it) }.sortedWith(compareBy({ it.economy!!.infrastructure }, { it.id.value })).take(6)
    /** The strongest region of the own side that is not the one in question. It has to wait. */
    fun waiting(w: WorldState, s: StarSystem): String? = w.systems.filter { own(w, it) && it.region != s.region }.groupBy { it.region }.filter { it.value.size >= 2 }.maxWithOrNull(compareBy({ g -> g.value.map { it.economy!!.infrastructure }.average() }, { it.key }))?.key
    /** The world itself and two others of the own side that lack most. */
    fun short(w: WorldState, s: StarSystem) = (listOf(s) + w.systems.filter { own(w, it) && it.id != s.id && it.id !in w.blockades }.sortedWith(compareByDescending<StarSystem> { need(it, MotionKind.SUPPLY) }.thenBy { it.id.value }).take(2))
    fun donors(w: WorldState, needy: List<StarSystem>) = w.systems.filter { x -> own(w, x) && needy.none { it.id == x.id } && x.id !in w.blockades && minOf(x.economy!!.stock.alloy, x.economy!!.stock.fuel) >= 260 }.sortedWith(compareByDescending<StarSystem> { minOf(it.economy!!.stock.alloy, it.economy!!.stock.fuel) }.thenBy { it.id.value }).take(3)
    fun yard(w: WorldState, s: StarSystem) = w.shipyards.filter { it.systemId == s.id && it.factionId == w.player.factionId && it.slots < Council.YARD_SLOTS }.minWithOrNull(compareBy({ it.slots }, { it.id.value }))

    private fun interest(focus: CouncilFocus, kind: MotionKind, treaty: TreatyKind?): Int = when (focus) {
        CouncilFocus.BUDGET -> if (treaty == TreatyKind.TRADE) 20 else if (kind == MotionKind.CONVOYS) 8 else if (kind == MotionKind.REGION) -6 else 0
        CouncilFocus.SECURITY -> when { kind == MotionKind.YARD -> 18; kind == MotionKind.CONVOYS -> 4; kind == MotionKind.RELIEF -> 12; treaty == TreatyKind.TRUCE -> -14; else -> 0 }
        CouncilFocus.TRAFFIC -> when { kind == MotionKind.INFRASTRUCTURE || kind == MotionKind.REGION -> 20; kind == MotionKind.YARD -> 16; kind == MotionKind.CONVOYS -> -4; treaty == TreatyKind.TRADE -> 16; kind == MotionKind.RELIEF -> -6; else -> 0 }
        CouncilFocus.WELFARE -> when { kind == MotionKind.CONVOYS -> 20; kind == MotionKind.REGION -> 10; kind == MotionKind.YARD -> -12; kind == MotionKind.SUPPLY -> 16; kind == MotionKind.RELIEF -> 20; treaty == TreatyKind.SUPPLY -> 16; treaty == TreatyKind.TRUCE -> 14; else -> 4 }
        CouncilFocus.FOREIGN -> if (kind == MotionKind.TREATY) 22 else 0
    }

    fun stance(w: WorldState, m: Motion, member: CouncilMember): Stance {
        val p = w.peopleById.getValue(member.personId); val place = w.system(m.placeId); val treaty = m.treatyId?.let { id -> w.council.treaties.find { it.id == id } }
        val asks = if (m.petition) w.playerId else m.sponsorId
        val list = buildList {
            add(Reason("Vorsicht bei neuen Verpflichtungen", -6))
            interest(member.focus, m.kind, treaty?.kind).let { if (it != 0) add(Reason("Fachgebiet ${member.focus.label}", it)) }
            need(w, place, m.kind).let { if (it != 0) add(Reason(if (it > 0) "Bedarf in ${place.name}" else "${place.name} steht besser da als andere", it)) }
            val price = (m.credits + (treaty?.gift ?: 0)).let { cost -> (cost * 100 / w.council.fund.coerceAtLeast(1)).toInt().coerceAtMost(100) / if (member.focus == CouncilFocus.BUDGET) 2 else 5 }
            if (price > 0) add(Reason("Kosten im Verhältnis zum Haushalt", -price))
            if (p.locationId == m.placeId || p.origin == m.placeId) add(Reason("${place.name} ist die eigene Heimat", 18))
            else if (m.kind == MotionKind.REGION) w.systemsById[p.origin]?.let { home -> if (home.region == place.region) add(Reason("Kommt selbst aus dieser Region", 14)) else if (home.region == waiting(w, place)) add(Reason("Die eigene Region ${home.region} müsste warten", -18)) }
            else if (m.kind == MotionKind.CONVOYS && donors(w, short(w, place)).any { it.id == p.origin || it.id == p.locationId }) add(Reason("Die eigene Heimat müsste abgeben", -18))
            // What happened in earlier votes is not forgotten, on either side.
            w.council.motions.lastOrNull { !it.open && it.sponsorId == p.id && it.kind != MotionKind.TREATY && w.hour - (it.endHour ?: 0) < 200 * 24 }?.votes?.firstOrNull { it.personId == w.playerId }?.let { v ->
                if (asks == w.playerId && v.ballot == Ballot.YES) add(Reason("Du hast zuletzt für den eigenen Antrag gestimmt", 8)) else if (asks == w.playerId && v.ballot == Ballot.NO) add(Reason("Du hast zuletzt gegen den eigenen Antrag gestimmt", -9)) }
            if (asks == w.playerId) {
                w.relationshipsByPerson[p.id].orEmpty().firstOrNull { it.to == w.playerId }?.let { r -> ((r.trust + r.respect - 50) / 5).coerceIn(-14, 14).let { if (it != 0) add(Reason(if (it > 0) "Vertrauen zu dir" else "Vorbehalte gegen dich", it)) } }
                ((w.council.influence - 20) / 5).let { if (it != 0) add(Reason(if (it > 0) "Dein Ansehen im Ausschuss" else "Man kennt dich dort noch kaum", it)) }
            }
            if (treaty?.kind == TreatyKind.TRUCE) (w.system(m.placeId).let { if (it.id in w.blockades || it.economy?.rebuild != null) 14 else 0 } + (p.personality.empathy - p.personality.courage) / 5).let { if (it != 0) add(Reason(if (it > 0) "Will das Kämpfen dort beenden" else "Traut der Gegenseite nicht", it)) }
            if (w.council.treaties.any { it.end == TreatyEnd.BROKEN && it.partnerId == treaty?.partnerId }) add(Reason("Der Partner hat schon ein Abkommen gebrochen", -18))
            if (m.kind == MotionKind.RELIEF && w.council.motions.any { it.placeId == m.placeId && it.kind == MotionKind.INFRASTRUCTURE && it.end == MotionEnd.FAILED }) add(Reason("Ohne Sicherheit sind dort schon Bauten gescheitert", 14))
            m.talks.firstOrNull { it.personId == p.id }?.let { add(Reason(if (it.effect >= 0) "Dein Gespräch (${it.appeal.label})" else "Dein Gespräch kam nicht gut an", it.effect)) }
            if (p.id == m.sponsorId) add(Reason("Bringt den Antrag selbst ein", 40))
        }
        return Stance(list.sumOf { it.points }.coerceIn(-100, 100), list.sortedByDescending { kotlin.math.abs(it.points) })
    }

    /** What the player would do with it. Not said is not voted. */
    fun forecast(w: WorldState, m: Motion): Triple<Int, Int, Int> { val all = w.council.members.filter { it.personId !in w.captivity }.map { stance(w, m, it).ballot }
        return Triple(all.count { it == Ballot.YES }, all.count { it == Ballot.NO }, all.count { it == Ballot.ABSTAIN }) }

    // ---- motions: what can be asked for ------------------------------------------------------------------------------

    /** The worlds of the own side that need it most. */
    fun places(w: WorldState, kind: MotionKind): List<StarSystem> = w.systems.filter { own(w, it) && (kind != MotionKind.YARD || yard(w, it) != null) }.let { list -> if (kind == MotionKind.REGION) list.groupBy { it.region }.values.map { g -> g.minWith(compareBy({ it.economy!!.infrastructure }, { it.id.value })) } else list }.map { it to need(w, it, kind) }.sortedWith(compareByDescending<Pair<StarSystem, Int>> { it.second }.thenBy { it.first.name }).take(8).map { it.first }

    fun draft(w: WorldState, kind: MotionKind, place: EntityId, scale: MotionScale, id: EntityId = EntityId("motion.preview")): Motion {
        val own = voice(w); val chair = w.council.seat == CouncilSeat.CHAIR && own
        val s = w.system(place); val e = s.economy
        val base = Motion(id, kind, w.playerId, place, scale, kind.credits * scale.factor, w.hour, voteHour(w, if (chair) 3 else 5),
            when (kind) { MotionKind.REGION -> "${s.region}, ${region(w, s).size} Systeme. "; MotionKind.CONVOYS -> "Abgeben sollen ${donors(w, short(w, s)).joinToString(" und ") { it.name }.ifEmpty { "derzeit niemand" }}. "; MotionKind.YARD -> yard(w, s)?.let { "${it.name}, ${it.slots} ${if (it.slots == 1) "Platz" else "Plätze"}. " }.orEmpty(); else -> "" } + "${s.name}: Infrastruktur ${e?.infrastructure ?: 0} %, Sicherheit ${e?.security ?: 0} %, Vorrat ${e?.stock?.alloy ?: 0} Legierung und ${e?.stock?.fuel ?: 0} Treibstoff" + if (e?.shortage == true) ", Engpass gemeldet." else ".", petition = !own)
        if (own) return base
        // Without a seat somebody else has to put their name to it: the member who is most in favour.
        val sponsor = w.council.members.filter { it.personId !in w.captivity }.maxWithOrNull(compareBy({ stance(w, base, it).score }, { it.personId.value }))
        return if (sponsor == null) base else base.copy(sponsorId = sponsor.personId)
    }
    private fun voteHour(w: WorldState, days: Int) = (w.hour / 24 + days) * 24 + HOUR

    /** Why this cannot be brought in. Null: it can. */
    fun check(w: WorldState, m: Motion): String? {
        val c = w.council
        return when {
            c.members.isEmpty() -> "Der Ausschuss ist zurzeit nicht besetzt."
            w.playerId in w.captivity -> "Du bist in Gefangenschaft."
            w.systemsById[m.placeId]?.controllerId != w.player.factionId -> "Das System wird nicht von deiner Seite verwaltet."
            m.kind == MotionKind.TREATY -> "Ein Abkommen muss zuerst ausgehandelt werden."
            m.kind == MotionKind.REGION && (region(w, w.system(m.placeId)).size < 2 || waiting(w, w.system(m.placeId)) == null) -> "Für ein Programm braucht es mindestens zwei eigene Systeme in der Region und eine andere, die warten kann."
            m.kind == MotionKind.CONVOYS && donors(w, short(w, w.system(m.placeId))).isEmpty() -> "Zurzeit hat kein eigenes System genug übrig, um etwas abzugeben."
            m.kind == MotionKind.YARD && yard(w, w.system(m.placeId)) == null -> "Dort gibt es keine eigene Werft, die noch wachsen kann."
            m.kind == MotionKind.YARD && (w.system(m.placeId).economy?.infrastructure ?: 0) < 50 -> "Ohne 50 % Infrastruktur trägt ${w.system(m.placeId).name} keinen Ausbau."
            c.motions.any { it.open && it.placeId == m.placeId && it.kind == m.kind } -> "Dazu liegt bereits ein Antrag vor."
            c.motions.count { it.step == MotionStep.PREPARING } >= Council.OPEN -> "Die Tagesordnung ist voll."
            c.motions.count { it.step == MotionStep.PREPARING && (it.petition || it.sponsorId == w.playerId) && it.kind != MotionKind.TREATY } >= 1 -> "Du hast bereits einen Antrag in Vorbereitung."
            !changed(w, m) && c.motions.filter { (it.petition || it.sponsorId == w.playerId) && it.kind != MotionKind.TREATY }.maxOfOrNull { it.startHour }?.let { w.hour - it < OWN_REST * 24 } == true -> "Der Ausschuss nimmt von dir alle $OWN_REST Tage einen Antrag an. Der nächste ist in ${(OWN_REST * 24 - (w.hour - c.motions.filter { it.petition || it.sponsorId == w.playerId }.maxOf { it.startHour }) + 23) / 24} Tagen möglich."
            m.credits > c.fund -> "Der Haushalt reicht dafür nicht. Frei sind ${c.fund} Credits."
            c.motions.any { !it.open && it.end == MotionEnd.REJECTED && it.placeId == m.placeId && it.kind == m.kind && (it.scale == MotionScale.SMALL || m.scale == MotionScale.FULL) && w.hour - it.endHour!! < Council.REST * 24L } -> "Der Ausschuss hat das vor Kurzem abgelehnt und nimmt es noch nicht wieder an."
            m.petition && stance(w, m, c.members.firstOrNull { it.personId == m.sponsorId } ?: return "Niemand im Ausschuss will das einbringen.").let { it.score - 40 < 6 } -> "Niemand im Ausschuss will das einbringen. Ein System mit größerem Bedarf hätte bessere Aussichten."
            else -> null
        }
    }

    /** After a no to a full programme the smaller version comes back to the table without waiting. Once. */
    private fun changed(w: WorldState, m: Motion): Boolean = m.scale == MotionScale.SMALL && w.council.motions.filter { (it.petition || it.sponsorId == w.playerId) && it.kind != MotionKind.TREATY }.maxByOrNull { it.startHour }
        ?.let { it.end == MotionEnd.REJECTED && it.scale == MotionScale.FULL } == true

    /** What could be tried after a no: the reason that weighed most, and a proposal that would be allowed now. */
    data class Second(val why: String, val kind: MotionKind, val place: EntityId, val scale: MotionScale, val text: String)
    fun second(w: WorldState, m: Motion): Second? {
        if (m.open || m.end != MotionEnd.REJECTED || m.kind == MotionKind.TREATY) return null
        val why = m.votes.filter { it.ballot == Ballot.NO }.groupingBy { it.reason }.eachCount().maxByOrNull { it.value }?.key ?: "Zu wenige waren überzeugt"
        val options = (if (m.scale == MotionScale.FULL) listOf(Triple(m.kind, m.placeId, MotionScale.SMALL)) else emptyList()) + places(w, m.kind).filter { it.id != m.placeId }.take(3).map { Triple(m.kind, it.id, MotionScale.SMALL) } +
            listOf(MotionKind.RELIEF, MotionKind.SUPPLY, MotionKind.INFRASTRUCTURE).filter { it != m.kind }.map { Triple(it, m.placeId, MotionScale.SMALL) }
        return options.firstOrNull { (k, p, s) -> need(w, w.system(p), k) >= 0 && check(w, draft(w, k, p, s)) == null }?.let { (k, p, s) -> Second(why, k, p, s, "${k.label} für ${w.system(p).name}, ${s.label.lowercase()}") }
    }

    fun talksLeft(w: WorldState, m: Motion) = (w.council.seat.let { if (suspended(w)) CouncilSeat.ADVISER else it }.talks - m.talks.size).coerceAtLeast(0)
    fun talkBlock(w: WorldState, m: Motion, member: EntityId, appeal: Appeal): String? = when {
        m.step != MotionStep.PREPARING -> "Die Abstimmung ist vorbei."
        w.playerId in w.captivity || member in w.captivity -> "Gerade nicht erreichbar."
        m.talks.any { it.personId == member } -> "Ihr habt über diesen Antrag schon gesprochen."
        member == m.sponsorId -> "Bringt den Antrag selbst ein."
        talksLeft(w, m) == 0 -> "Mehr Gespräche sind vor dieser Abstimmung nicht möglich."
        m.talks.count { it.hour / 24 == w.hour / 24 } >= 2 -> "Heute hast du schon zwei Gespräche geführt."
        appeal == Appeal.CONCESSION && w.council.influence < CONCESSION -> "Dafür fehlt dir der Einfluss."
        else -> null
    }

    /** What an approach would bring. The same figure counts when it is used. */
    fun effect(w: WorldState, m: Motion, member: EntityId, appeal: Appeal): Int { val me = w.player; val p = w.peopleById.getValue(member)
        return when (appeal) {
            Appeal.FACTS -> ((me.skills[Skill.ADMINISTRATION] + me.skills[Skill.POLITICS]) / 12 + need(w, w.system(m.placeId), m.kind) / 3 + (p.personality.integrity - 50) / 10 - 4).coerceIn(-8, 22)
            Appeal.PERSONAL -> (w.relationshipsByPerson[p.id].orEmpty().firstOrNull { it.to == w.playerId }?.let { (it.trust + it.sympathy - 36) / 4 } ?: -5).coerceIn(-8, 22)
            Appeal.CONCESSION -> 16
        } }

    // ---- agreements --------------------------------------------------------------------------------------------------

    /** The agreement that keeps both sides away from this world. */
    fun truce(w: WorldState, system: EntityId): Treaty? = if (w.council.treaties.isEmpty()) null else w.council.treaties.firstOrNull { it.kind == TreatyKind.TRUCE && it.step == TreatyStep.ACTIVE && (it.placeId == system || it.otherId == system) }

    fun partners(w: WorldState, kind: TreatyKind): List<Faction> = w.factions.filter { f -> f.id != w.player.factionId && MilitaryRules.isHostileFaction(w, w.player.factionId, f.id) == (kind == TreatyKind.TRUCE) && envoy(w, f.id) != null }
    /** Whoever speaks for the other side: the most able negotiator there who is free. */
    fun envoy(w: WorldState, faction: EntityId): Person? = w.people.filter { it.factionId == faction && it.id != w.playerId && it.id !in w.captivity && it.id !in w.unmet && it.age >= 21 && !it.isClone && CanonRegister.forPerson(it.id) == null }.maxWithOrNull(compareBy({ it.skills[Skill.DIPLOMACY] }, { it.id.value }))

    /** Pairs of worlds that make sense: neighbours, the ones that need it most first. */
    fun pairs(w: WorldState, kind: TreatyKind, partner: EntityId): List<Pair<StarSystem, StarSystem>> = w.routes.mapNotNull { r -> val a = w.system(r.from); val b = w.system(r.to)
        when { a.controllerId == w.player.factionId && b.controllerId == partner -> a to b; b.controllerId == w.player.factionId && a.controllerId == partner -> b to a; else -> null } }.distinct()
        .sortedWith(compareByDescending<Pair<StarSystem, StarSystem>> { (own, _) -> when (kind) { TreatyKind.TRUCE -> (if (own.id in w.blockades) 60 else 0) + own.strategicValue; TreatyKind.SUPPLY -> need(own, MotionKind.SUPPLY) * 4; TreatyKind.TRADE -> own.strategicValue } }.thenBy { it.first.id.value }.thenBy { it.second.id.value }).take(8)

    fun offer(w: WorldState, kind: TreatyKind, partner: EntityId, place: EntityId, other: EntityId, days: Int, gift: Long, id: EntityId = EntityId("treaty.preview")): Treaty? = envoy(w, partner)?.let { Treaty(id, kind, partner, it.id, place, other, days, gift, w.hour) }

    fun check(w: WorldState, t: Treaty): String? { val c = w.council
        return when {
            c.seat < CouncilSeat.MEMBER -> "Verhandeln darf nur, wer im Ausschuss sitzt. Bis dahin kannst du Petitionen einbringen und beraten."
            suspended(w) -> "Dein Sitz ruht, solange du ein militärisches Kommando führst."
            w.playerId in w.captivity -> "Du bist in Gefangenschaft."
            c.treaties.count { it.open } >= Council.TREATIES -> "Mehr als zwei Abkommen zugleich trägt der Ausschuss nicht."
            c.treaties.any { it.open && it.partnerId == t.partnerId && it.kind == t.kind } -> "Darüber gibt es bereits Gespräche oder ein Abkommen."
            w.systemsById[t.placeId]?.controllerId != w.player.factionId || w.systemsById[t.otherId]?.controllerId != t.partnerId -> "Eines der Systeme hat inzwischen den Besitzer gewechselt."
            partners(w, t.kind).none { it.id == t.partnerId } -> "Mit dieser Seite ist ein solches Abkommen nicht möglich."
            t.gift > c.fund -> "Der Haushalt reicht dafür nicht."
            t.gift !in GIFTS || t.days !in TERMS -> "Unbekannte Bedingungen."
            c.treaties.any { !it.open && it.end == TreatyEnd.REFUSED && it.partnerId == t.partnerId && it.kind == t.kind && w.hour - it.endHour!! < Council.REST * 24L } -> "Nach der letzten Absage will die Gegenseite noch nicht wieder reden."
            else -> null
        }
    }

    /** How the other side sees the offer. From 55 on it agrees, below 30 it refuses. */
    fun prospects(w: WorldState, t: Treaty): Stance { val e = w.peopleById.getValue(t.envoyId); val me = w.player; val side = t.partnerId
        val list = buildList {
            add(Reason("Ausgangslage", if (t.kind == TreatyKind.TRUCE) 10 else 22))
            add(Reason("Dein Verhandlungsgeschick", (me.skills[Skill.DIPLOMACY] * 2 + me.skills[Skill.POLITICS]) / 12))
            if (t.gift > 0) add(Reason("Zahlung von ${t.gift} Credits", (t.gift / 160).toInt()))
            ((w.council.influence - 20) / 5).let { if (it != 0) add(Reason(if (it > 0) "Dein Ansehen im Ausschuss" else "Du bist dort kaum bekannt", it)) }
            when (t.kind) {
                TreatyKind.TRUCE -> {
                    add(Reason(if (e.personality.courage + e.personality.risk > 100) "${e.name} setzt lieber auf Stärke" else "${e.name} scheut das Risiko", (100 - e.personality.courage - e.personality.risk) / 5))
                    val pressed = w.system(t.otherId).let { it.id in w.blockades || WarDesk.hostiles(w, side, it.id).isNotEmpty() || it.economy?.rebuild != null }
                    if (pressed) add(Reason("${w.system(t.otherId).name} steht selbst unter Druck", 18))
                    if (w.system(t.placeId).id in w.blockades) add(Reason("Die Gegenseite ist dort im Vorteil", -16))
                    if (t.days >= 90) add(Reason("Drei Monate sind ihnen zu lang", -8))
                }
                TreatyKind.TRADE -> { if (t.days >= 60) add(Reason("Lange Laufzeit gibt Planungssicherheit", 6)); w.system(t.placeId).economy?.stock?.alloy?.let { if (it < 60) add(Reason("Zweifel, ob du liefern kannst", -12)) } }
                TreatyKind.SUPPLY -> { if (t.days >= 60) add(Reason("Die lange Bindung bereitet Sorgen", -6)); w.system(t.otherId).economy?.stock?.let { if (minOf(it.alloy, it.fuel) < 80) add(Reason("Eigene Vorräte sind knapp", -14)) } }
            }
            Strategy.towards(Strategy.of(w, side).aim, t.kind)?.let { add(it) }
            if (w.council.treaties.any { it.partnerId == side && it.end == TreatyEnd.EXPIRED }) add(Reason("Ein früheres Abkommen wurde eingehalten", 12))
            if (w.council.treaties.any { it.partnerId == side && it.end == TreatyEnd.BROKEN }) add(Reason("Ein früheres Abkommen wurde gebrochen", -20))
            if (w.council.treaties.any { it.partnerId == side && it.end == TreatyEnd.TERMINATED }) add(Reason("Ein früheres Abkommen wurde gekündigt", -10))
        }
        return Stance(list.sumOf { it.points }.coerceIn(-100, 100), list.sortedByDescending { kotlin.math.abs(it.points) }) }
    fun outlook(score: Int) = when { score >= 55 -> "Aussichtsreich"; score >= 30 -> "Sie werden mehr verlangen"; else -> "Kaum Aussicht" }

    fun moves(w: WorldState, t: Treaty): List<Pair<TreatyMove, String?>> = when (t.step) {
        TreatyStep.OFFERED -> listOf(TreatyMove.WITHDRAW to null)
        TreatyStep.COUNTER -> listOf(TreatyMove.ACCEPT to if ((t.counterGift ?: t.gift) > w.council.fund) "Der Haushalt reicht dafür nicht." else null, TreatyMove.INSIST to if (t.insisted) "Das hast du schon versucht." else null, TreatyMove.WITHDRAW to null)
        TreatyStep.ACTIVE -> listOf(TreatyMove.TERMINATE to if (!voice(w)) "Kündigen darf nur, wer im Ausschuss eine Stimme hat." else null)
        else -> emptyList()
    }

    // ---- what waits for the player -----------------------------------------------------------------------------------

    enum class Call { SEAT, COUNTER, BALLOT }
    /** The one thing that needs an answer, and what it is about. */
    fun waiting(w: WorldState): Pair<Call, EntityId?>? { val c = w.council
        if (w.playerId in w.captivity) return null
        if (c.offer != null) return Call.SEAT to null
        c.treaties.firstOrNull { it.step == TreatyStep.COUNTER }?.let { return Call.COUNTER to it.id }
        if (voice(w)) c.motions.firstOrNull { it.step == MotionStep.PREPARING && it.ballot == null }?.let { return Call.BALLOT to it.id }
        return null }

    // ---- orders ------------------------------------------------------------------------------------------------------

    internal fun handle(start: WorldState, order: CouncilOrder): OrderResult {
        fun no(reason: Rejection = Rejection.INVALID) = OrderResult.Refused(reason)
        if (order.actor != start.playerId) return no(Rejection.AUTHORITY)
        if (start.playerId in start.captivity) return no(Rejection.CAPTIVE)
        val w = start; val c = w.council
        fun motion(id: EntityId) = c.motions.firstOrNull { it.id == id && it.step == MotionStep.PREPARING }
        return when (order) {
            is CouncilOrder.Propose -> {
                if (order.place !in w.systemsById) return no()
                val m = draft(w, order.kind, order.place, order.scale, EntityId("motion.run.${w.nextId}"))
                if (check(w, m) != null) return no(if (m.credits > c.fund) Rejection.INSUFFICIENT_RESOURCES else Rejection.QUALIFICATIONS)
                val name = w.peopleById.getValue(m.sponsorId).name
                val said = if (m.petition) "$name bringt deine Petition ein." else "Du bringst den Antrag ein."
                OrderResult.Applied(met(w.copy(nextId = w.nextId + 1), m.sponsorId, 1).file(m.copy(ballot = if (m.petition) null else Ballot.YES).noted(w, "$said ${m.reason}")))
            }
            is CouncilOrder.Persuade -> {
                val m = motion(order.motion) ?: return no()
                if (c.members.none { it.personId == order.member } || talkBlock(w, m, order.member, order.appeal) != null) return no(Rejection.QUALIFICATIONS)
                val gain = effect(w, m, order.member, order.appeal); val name = w.peopleById.getValue(order.member).name
                val next = met(w, order.member, if (gain > 0) 2 else -1).let { if (order.appeal == Appeal.CONCESSION) it.influence(-CONCESSION) else it }
                OrderResult.Applied(next.put(m.copy(talks = m.talks + CouncilTalk(order.member, order.appeal, gain, w.hour)).noted(w, "Gespräch mit $name: " + when { gain >= 10 -> "überzeugend"; gain > 0 -> "ein wenig bewegt"; else -> "ohne Erfolg" } + ".")))
            }
            is CouncilOrder.Cast -> { val m = motion(order.motion) ?: return no(); if (!voice(w)) return no(Rejection.AUTHORITY)
                OrderResult.Applied(w.put(m.copy(ballot = order.ballot).noted(w, "Deine Stimme: ${order.ballot.label}."))) }
            is CouncilOrder.CallVote -> { val m = motion(order.motion) ?: return no(); if (!voice(w) || c.seat != CouncilSeat.CHAIR) return no(Rejection.AUTHORITY); if (w.hour - m.startHour < 12) return no(Rejection.COOLDOWN)
                OrderResult.Applied(vote(w, m)) }
            is CouncilOrder.Withdraw -> { val m = motion(order.motion) ?: return no(); if (m.kind == MotionKind.TREATY || !m.petition && m.sponsorId != w.playerId) return no(Rejection.AUTHORITY)
                OrderResult.Applied(w.put(m.copy(step = MotionStep.CLOSED, end = MotionEnd.WITHDRAWN, endHour = w.hour, result = "Der Antrag wurde vor der Abstimmung zurückgezogen").noted(w, "Antrag zurückgezogen."))) }
            is CouncilOrder.Answer -> { val seat = c.offer ?: return no()
                if (order.accept && seat == CouncilSeat.MEMBER && w.responsibilities(w.playerId).any { it.military }) return no(Rejection.INCOMPATIBLE_POST)
                val next = w.with(c.copy(offer = null, offerHour = null, seat = if (order.accept) seat else c.seat))
                OrderResult.Applied(if (order.accept) next.recordEvent(EventKind.APPOINTMENT, null, title(w), "${w.player.name} übernimmt im Ausschuss: ${seat.label}", setOf(w.playerId)) else next) }
            is CouncilOrder.StandForChair -> { val (seat, missing) = nextSeat(w) ?: return no(); if (seat != CouncilSeat.CHAIR || missing != null) return no(Rejection.QUALIFICATIONS)
                val votes = election(w); val yes = votes.count { it.ballot == Ballot.YES } + 1; val all = votes.size + 1; val won = yes * 2 > all
                val next = w.with(c.copy(candidacyHour = w.hour, seat = if (won) CouncilSeat.CHAIR else c.seat, influence = (c.influence + if (won) 4 else -6).coerceIn(0, 100)))
                OrderResult.Applied(next.recordEvent(if (won) EventKind.PROMOTION else EventKind.APPLICATION, null, title(w), if (won) "${w.player.name} wird mit $yes von $all Stimmen in den Vorsitz gewählt" else "${w.player.name} verfehlt den Vorsitz mit $yes von $all Stimmen", setOf(w.playerId))) }
            is CouncilOrder.StepDown -> { if (c.seat == CouncilSeat.NONE) return no()
                OrderResult.Applied(w.with(c.copy(seat = CouncilSeat.NONE, offer = null, offerHour = null)).recordEvent(EventKind.RESIGNATION, null, title(w), "${w.player.name} legt das Amt im Ausschuss nieder (${c.seat.label})", setOf(w.playerId))) }
            is CouncilOrder.Offer -> {
                if (order.place !in w.systemsById || order.other !in w.systemsById || w.factions.none { it.id == order.partner }) return no()
                val t = offer(w, order.kind, order.partner, order.place, order.other, order.days, order.gift, EntityId("treaty.run.${w.nextId}")) ?: return no(Rejection.NOT_PRESENT)
                if (check(w, t) != null) return no(if (!voice(w)) Rejection.AUTHORITY else Rejection.QUALIFICATIONS)
                OrderResult.Applied(met(w.copy(nextId = w.nextId + 1), t.envoyId, 1).let { it.with(it.council.copy(treaties = it.council.treaties.trimmed { x -> x.open } + t.copy(answerHour = w.hour + 36).noted(w, "Angebot an ${w.peopleById.getValue(t.envoyId).name}: ${t.days} Tage, ${if (t.gift == 0L) "ohne Zahlung" else "${t.gift} Credits"}."))) })
            }
            is CouncilOrder.Settle -> { val t = c.treaties.firstOrNull { it.id == order.treaty } ?: return no(); val move = moves(w, t).firstOrNull { it.first == order.move } ?: return no(); if (move.second != null) return no(Rejection.QUALIFICATIONS)
                OrderResult.Applied(when (order.move) {
                    TreatyMove.ACCEPT -> ratify(w, t.copy(days = t.counterDays ?: t.days, gift = t.counterGift ?: t.gift).noted(w, "Gegenangebot angenommen."))
                    TreatyMove.INSIST -> w.put(t.copy(step = TreatyStep.OFFERED, insisted = true, answerHour = w.hour + 24).noted(w, "Du bestehst auf deinem Angebot."))
                    TreatyMove.WITHDRAW -> end(w, t, TreatyEnd.WITHDRAWN, "Die Gespräche endeten ohne Ergebnis")
                    TreatyMove.TERMINATE -> end(w, t, TreatyEnd.TERMINATED, "Das Abkommen wurde nach ${(w.hour - t.fromHour!!) / 24} Tagen gekündigt")
                }) }
        }
    }

    /** Who would vote for the player as chair. */
    fun election(w: WorldState): List<CouncilVote> = w.council.members.filter { it.personId !in w.captivity }.map { m -> val p = w.peopleById.getValue(m.personId); val r = w.relationshipsByPerson[p.id].orEmpty().firstOrNull { it.to == w.playerId }
        val score = (w.council.influence - 40) / 2 + ((r?.trust ?: 0) + (r?.respect ?: 0) - 34) / 2 + w.council.passed.coerceAtMost(8) - (p.personality.ambition - 50) / 4
        CouncilVote(p.id, if (score > 0) Ballot.YES else Ballot.NO, if (score > 0) "Traut dir den Vorsitz zu" else if (r == null) "Kennt dich kaum" else "Hätte ihn lieber selbst oder zweifelt noch") }

    // ---- time passes -------------------------------------------------------------------------------------------------

    internal fun next(w: WorldState): Long? { val c = w.council
        val dates = c.motions.filter { it.open }.map { it.dueHour ?: it.voteHour } + c.treaties.filter { it.open }.mapNotNull { if (it.step == TreatyStep.OFFERED) it.answerHour else it.nextHour }
        return (dates + ((w.hour / 24).let { it * 24 + HOUR }.let { if (it > w.hour) it else it + 24 })).filter { it > w.hour }.minOrNull() }

    /** The second value is true when the player has to be asked. */
    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        var w = start; var stop = false
        if (w.hour % 24 == HOUR.toLong() || w.council.members.isEmpty() && w.hour % 24 == 0L) w = daily(w)
        for (id in w.council.motions.filter { it.open }.map { it.id }) {
            val m = w.council.motions.first { it.id == id }
            val mine = m.petition || m.sponsorId == w.playerId
            when (m.step) {
                MotionStep.PREPARING -> if (w.hour >= m.voteHour) { w = vote(w, m); if (mine || m.kind == MotionKind.TREATY && voice(w)) stop = true }
                MotionStep.RUNNING -> if (w.hour >= m.dueHour!!) { w = finish(w, m); if (mine) stop = true }
                MotionStep.LATER -> if (w.hour >= m.dueHour!!) w = later(w, m)
                MotionStep.CLOSED -> Unit
            }
        }
        for (id in w.council.treaties.filter { it.open }.map { it.id }) {
            val t = w.council.treaties.first { it.id == id }
            if (t.step == TreatyStep.OFFERED && w.hour >= t.answerHour!!) { w = answer(w, t); stop = true }
            else if (t.step == TreatyStep.ACTIVE) { val next = keep(w, t); if (next.council.treaties.first { it.id == id }.let { !it.open && it.end != TreatyEnd.EXPIRED }) stop = true; w = next }
        }
        // The first look at something that needs an answer stops the clock, later ones do not.
        if (waiting(w) != null && waiting(start) == null) stop = true
        return w to stop
    }

    private fun daily(start: WorldState): WorldState {
        var w = convene(start); var c = w.council
        if (c.members.isEmpty()) return w
        if (w.hour - c.grantHour >= 30 * 24) { c = c.copy(fund = (c.fund + Council.GRANT).coerceAtMost(Council.CAP), grantHour = w.hour); w = w.with(c) }
        // Whoever has not answered for two weeks does not want the seat.
        if (c.offerHour != null && w.hour - c.offerHour!! > 14 * 24) { c = c.copy(offer = null, offerHour = null, influence = (c.influence - 2).coerceAtLeast(0)); w = w.with(c) }
        val quiet = w.playerId in w.captivity || w.tactical != null || w.ground != null
        if (!quiet && c.offer == null) nextSeat(w)?.let { (seat, missing) -> if (missing == null && seat != CouncilSeat.CHAIR && c.motions.none { it.step == MotionStep.PREPARING && it.petition }) w = w.with(c.copy(offer = seat, offerHour = w.hour)) }
        c = w.council
        // The others have concerns of their own.
        if (w.hour - c.lastMotionHour >= OWN_PAUSE * 24 && c.motions.none { it.step == MotionStep.PREPARING }) own(w)?.let { w = it }
        return w
    }

    private fun own(w: WorldState): WorldState? {
        val kinds = listOf(MotionKind.SUPPLY, MotionKind.RELIEF, MotionKind.INFRASTRUCTURE, MotionKind.CONVOYS, MotionKind.REGION, MotionKind.YARD)
        val (kind, place) = kinds.flatMap { k -> places(w, k).take(2).map { k to it } }.filter { (k, s) -> need(w, s, k) >= (if (k.ordinal > 2) 12 else 2) && check(w, Motion(EntityId("motion.preview"), k, w.playerId, s.id, MotionScale.SMALL, 0, w.hour, w.hour, "")).let { it == null || k.ordinal <= 2 } && w.council.motions.none { it.placeId == s.id && it.kind == k && (it.open || w.hour - (it.endHour ?: 0) < 60 * 24) } }
            .maxWithOrNull(compareBy({ need(w, it.second, it.first) }, { it.second.id.value })) ?: return w.with(w.council.copy(lastMotionHour = w.hour))
        val scale = if (kind.credits * 2 <= w.council.fund / 2 && need(w, place, kind) >= 14) MotionScale.FULL else MotionScale.SMALL
        if (kind.credits * scale.factor > w.council.fund) return w.with(w.council.copy(lastMotionHour = w.hour))
        val wish = when (kind) { MotionKind.INFRASTRUCTURE, MotionKind.REGION, MotionKind.YARD -> CouncilFocus.TRAFFIC; else -> CouncilFocus.WELFARE }
        val sponsor = w.council.members.filter { it.personId !in w.captivity }.let { list -> list.firstOrNull { it.focus == wish } ?: list.firstOrNull() } ?: return null
        val m = draft(w, kind, place.id, scale, EntityId("motion.run.${w.nextId}")).copy(sponsorId = sponsor.personId, petition = false, voteHour = voteHour(w, 4))
        val next = w.copy(nextId = w.nextId + 1).file(m.noted(w, "${w.peopleById.getValue(sponsor.personId).name} bringt den Antrag ein. ${m.reason}"))
        return next.with(next.council.copy(lastMotionHour = w.hour))
    }

    /** Everybody who is there votes. More than half of the seats have to be present, and more must be in favour than against. */
    private fun vote(w: WorldState, m: Motion): WorldState {
        val dice = Random(w.seed xor m.id.value.hashCode() * 6_700_417L)
        val present = w.council.members.filter { it.personId !in w.captivity && it.personId in w.peopleById }
        val votes = present.map { member -> val s = stance(w, m, member).let { it.copy(score = it.score + dice.nextInt(-7, 8)) }
            CouncilVote(member.personId, if (member.personId == m.sponsorId) Ballot.YES else s.ballot, s.reasons.filter { it.points > 0 == (s.score > 0) }.let { list -> list.firstOrNull { it.points * it.points >= 100 && !it.text.startsWith("Bedarf") } ?: list.firstOrNull() }?.text ?: "Sieht noch zu viele offene Fragen") }
        val mine = if (voice(w)) listOf(CouncilVote(w.playerId, m.ballot ?: Ballot.ABSTAIN, if (m.ballot == null) "Keine Stimme abgegeben" else "Deine Entscheidung")) else emptyList()
        val all = votes + mine; val yes = all.count { it.ballot == Ballot.YES }; val no = all.count { it.ballot == Ballot.NO }
        val quorum = present.size * 2 > w.council.members.size
        val passed = quorum && (yes > no || yes == no && yes > 0 && w.council.seat == CouncilSeat.CHAIR && m.ballot == Ballot.YES && voice(w))
        val count = "$yes dafür, $no dagegen, ${all.size - yes - no} enthalten"
        val counted = m.copy(votes = all).noted(w, "Abstimmung: $count.")
        val involved = m.petition || m.sponsorId == w.playerId
        val place = w.system(m.placeId)
        if (!passed) {
            val end = if (quorum) MotionEnd.REJECTED else MotionEnd.QUORUM
            var next = w.put(counted.copy(step = MotionStep.CLOSED, end = end, endHour = w.hour, result = if (quorum) "Abgelehnt mit $count" else "Es waren nicht genug Mitglieder anwesend"))
            if (involved) next = next.influence(if (quorum) -2 else 0)
            if (m.treatyId != null) next.council.treaties.firstOrNull { it.id == m.treatyId && it.open }?.let { next = end(next, it, TreatyEnd.DENIED, "Der Ausschuss lehnte das Abkommen ab: $count") }
            return next.told(m, "${m.kind.label} für ${place.name} abgelehnt: $count")
        }
        if (m.kind == MotionKind.TREATY) {
            val t = w.council.treaties.first { it.id == m.treatyId }
            var next = w.put(counted.copy(step = MotionStep.CLOSED, end = MotionEnd.ADOPTED, endHour = w.hour, result = "Bestätigt mit $count"))
            next = next.with(next.council.copy(fund = (next.council.fund - t.gift).coerceAtLeast(0), passed = next.council.passed + if (voice(w)) 1 else 0)).influence(6)
            return start(next, t).told(m, "${t.kind.label} mit ${w.factions.first { it.id == t.partnerId }.name} bestätigt: $count")
        }
        val executor = present.filter { it.personId != m.sponsorId }.maxWithOrNull(compareBy({ w.peopleById.getValue(it.personId).skills[Skill.ADMINISTRATION] }, { it.personId.value }))?.personId ?: m.sponsorId
        val due = w.hour + m.kind.days * 24L
        val next = w.put(counted.copy(step = MotionStep.RUNNING, executorId = executor, dueHour = due, before = figures(w, place)).noted(w, "${w.peopleById.getValue(executor).name} setzt den Beschluss um."))
            .let { it.with(it.council.copy(fund = it.council.fund - m.credits, passed = it.council.passed + if (involved) 1 else 0)) }.influence(if (involved) 4 else if (voice(w) && m.ballot == Ballot.YES) 2 else 0)
        return next.told(m, "${m.kind.label} für ${place.name} beschlossen: $count")
    }

    fun figures(s: StarSystem): List<Long> = s.economy.let { listOf(it?.infrastructure?.toLong() ?: 0, it?.security?.toLong() ?: 0, it?.stock?.alloy ?: 0, it?.stock?.fuel ?: 0) }

    /** The figures of the place, the average infrastructure of its region and the slots of its largest yard. */
    fun figures(w: WorldState, s: StarSystem): List<Long> = figures(s) + listOf(region(w, s).map { it.economy!!.infrastructure }.let { if (it.isEmpty()) 0L else it.average().toLong() }, w.shipyards.filter { it.systemId == s.id }.maxOfOrNull { it.slots }?.toLong() ?: 0L)

    /** The work on site is over. It succeeds as far as the person in charge and the state of the place allow. */
    private fun finish(w: WorldState, m: Motion): WorldState {
        val s = w.system(m.placeId); val e = s.economy; val who = w.peopleById[m.executorId]
        if (e == null || s.controllerId != w.player.factionId || s.id in w.blockades) {
            val back = m.credits / 2
            val why = if (s.id in w.blockades) "Der Orbit von ${s.name} ist gesperrt" else "${s.name} wird nicht mehr von eigener Seite verwaltet"
            return w.with(w.council.copy(fund = (w.council.fund + back).coerceAtMost(Council.CAP))).put(m.copy(step = MotionStep.CLOSED, end = MotionEnd.FAILED, endHour = w.hour, dueHour = null, result = "$why. $back Credits flossen in den Haushalt zurück").noted(w, "$why."))
                .let { if (m.petition || m.sponsorId == w.playerId) it.influence(-2) else it }.told(m, "${m.kind.label} für ${s.name} gescheitert. $why")
        }
        val luck = Random(w.seed xor m.id.value.hashCode() * 32_452_843L).nextInt(-10, 11)
        val score = (who?.skills?.get(Skill.ADMINISTRATION) ?: 40) + (e.security - 55) / 2 + luck
        val end = when { score >= 48 -> MotionEnd.DONE; score >= 30 -> MotionEnd.PARTIAL; else -> MotionEnd.FAILED }
        val share = when (end) { MotionEnd.DONE -> 100; MotionEnd.PARTIAL -> 50; else -> 0 } * m.scale.factor
        val next = when (m.kind) {
            MotionKind.SUPPLY -> e.copy(stock = e.stock + Resources(0, 60L * share / 100, 60L * share / 100)).let { it.copy(shortage = it.shortage && !(it.stock + it.output).covers(it.demand)) }
            MotionKind.INFRASTRUCTURE -> e.copy(infrastructure = (e.infrastructure + 5 * share / 100).coerceAtMost(100), output = e.output.copy(alloy = e.output.alloy + share / 100))
            MotionKind.REGION, MotionKind.CONVOYS -> e
            MotionKind.YARD -> if (share == 0) e else e.copy(security = (e.security - 3).coerceAtLeast(0), infrastructure = (e.infrastructure + if (m.scale == MotionScale.FULL) 2 else 0).coerceAtMost(100))
            else -> e.copy(security = (e.security + 5 * share / 100).coerceAtMost(100), infrastructure = (e.infrastructure + share / 100).coerceAtMost(100))
        }
        val built = wider(w.copy(systems = w.systems.map { if (it.id == s.id) it.copy(economy = next) else it }), m, s, share)
        val text = compare(m.before, figures(built, built.system(s.id)), m.kind) + if (end == MotionEnd.FAILED) if (e.security < 50) ". Die Trupps mussten wegen der Sicherheitslage abziehen" else ". Die Mittel versickerten in der Verwaltung" else ""
        val mine = m.petition || m.sponsorId == w.playerId
        return built.put(m.copy(step = MotionStep.LATER, end = end, result = text, dueHour = w.hour + 30 * 24).noted(w, "${end.label}: $text.")).influence(if (!mine) 0 else when (end) { MotionEnd.DONE -> 3; MotionEnd.PARTIAL -> 1; else -> -2 })
            .told(m, "${m.kind.label} für ${s.name}: ${end.label.lowercase()}. $text")
            .let { if (mine && who != null) it.report(who.id, "Bericht aus ${s.name}: ${end.label.lowercase()}. $text.", m.id) else it }
    }

    /** Programmes for more than one world. What one side gets, the other gives: nothing appears from nowhere. */
    private fun wider(w: WorldState, m: Motion, s: StarSystem, share: Int): WorldState = if (share == 0) w else when (m.kind) {
        MotionKind.REGION -> { val ids = region(w, s).map { it.id }.toSet(); val rest = waiting(w, s)
            w.copy(systems = w.systems.map { x -> val e = x.economy; if (e == null || x.controllerId != w.player.factionId) x else if (x.id in ids) x.copy(economy = e.copy(infrastructure = (e.infrastructure + 4 * share / 100).coerceAtMost(100))) else if (x.region == rest) x.copy(economy = e.copy(infrastructure = (e.infrastructure - share / 100).coerceAtLeast(0))) else x }) }
        MotionKind.CONVOYS -> { val needy = short(w, s); val giving = donors(w, needy); val each = 80L * share / 100; var pot = 0L
            var next = w; for (d in giving) { val left = next.system(d.id).economy!!.stock; val part = minOf(each, (minOf(left.alloy, left.fuel) - 160).coerceAtLeast(0)); pot += part; next = next.stocked(d.id, -part, -part) }
            val per = pot / needy.size; needy.forEachIndexed { i, x -> val part = per + if (i == 0) pot - per * needy.size else 0; next = next.stocked(x.id, part, part) }; next }
        MotionKind.YARD -> yard(w, s)?.let { y -> w.copy(shipyards = w.shipyards.map { if (it.id == y.id) it.copy(slots = it.slots + 1, maxQueue = it.maxQueue + if (m.scale == MotionScale.FULL) 2 else 1) else it }) } ?: w
        else -> w
    }

    private fun compare(before: List<Long>, after: List<Long>, kind: MotionKind): String { val b = before.ifEmpty { after }
        return when (kind) { MotionKind.SUPPLY -> "Legierung ${b[2]} → ${after[2]}, Treibstoff ${b[3]} → ${after[3]}"; MotionKind.INFRASTRUCTURE -> "Infrastruktur ${b[0]} → ${after[0]} %"
            MotionKind.REGION -> "Infrastruktur der Region im Mittel ${b.getOrElse(4) { b[0] }} → ${after.getOrElse(4) { after[0] }} %"; MotionKind.CONVOYS -> "Legierung ${b[2]} → ${after[2]}, Treibstoff ${b[3]} → ${after[3]}"; MotionKind.YARD -> "Werftplätze ${b.getOrElse(5) { 0 }} → ${after.getOrElse(5) { 0 }}, Sicherheit ${b[1]} → ${after[1]} %"; else -> "Sicherheit ${b[1]} → ${after[1]} %, Infrastruktur ${b[0]} → ${after[0]} %" } }

    /** A month later: what is left of it, and who remembers. */
    private fun later(w: WorldState, m: Motion): WorldState {
        val s = w.system(m.placeId); val now = figures(w, s); val b = m.before.ifEmpty { now }
        val held = s.controllerId == w.player.factionId && when (m.kind) { MotionKind.SUPPLY -> s.economy?.shortage == false; MotionKind.INFRASTRUCTURE -> now[0] > b[0]; MotionKind.REGION -> now.getOrElse(4) { 0 } > b.getOrElse(4) { 0 }; MotionKind.CONVOYS -> s.economy?.shortage == false; MotionKind.YARD -> now.getOrElse(5) { 0 } > b.getOrElse(5) { 0 }; else -> now[1] > b[1] }
        val mine = m.petition || m.sponsorId == w.playerId
        val text = "Einen Monat später: ${compare(m.before, now, m.kind)}. ${if (held) "Die Hilfe hält" else "Davon ist nichts geblieben"}"
        val next = w.put(m.copy(step = MotionStep.CLOSED, endHour = w.hour, dueHour = null).noted(w, "$text."))
        if (!mine) return next
        // The people of the place notice it as well.
        return next.influence(if (held) 2 else -1).copyRenown(if (held) 1 else 0).recordEvent(EventKind.COUNCIL, m.id, m.kind.label, "${s.name}. $text", setOf(w.playerId), systemId = s.id)
    }

    // ---- agreements in time ------------------------------------------------------------------------------------------

    private fun answer(w: WorldState, t: Treaty): WorldState {
        val name = w.peopleById[t.envoyId]?.name ?: "Die Gegenseite"
        if (check(w.with(w.council.copy(treaties = w.council.treaties.filter { it.id != t.id })), t) != null) return end(w, t, TreatyEnd.WITHDRAWN, "Die Lage hat sich geändert, das Angebot ist hinfällig")
        val score = prospects(w, t).score + Random(w.seed xor (t.id.value.hashCode() + if (t.insisted) 1 else 0) * 49_979_687L).nextInt(-6, 7) + if (t.insisted) 4 else 0
        return when {
            score >= if (t.insisted) 48 else 55 -> ratify(w, t.noted(w, "$name stimmt zu."))
            score < 30 || t.insisted -> end(w, t, TreatyEnd.REFUSED, "$name lehnt ab: ${prospects(w, t).reasons.firstOrNull { it.points < 0 }?.text ?: "Das Angebot reicht nicht"}").report(t.envoyId, "Nach Rücksprache muss ich ablehnen. Vielleicht unter anderen Umständen.", t.id)
            else -> { val gift = GIFTS.firstOrNull { it > t.gift } ?: (t.gift + 1_000); val days = if (t.kind == TreatyKind.TRUCE) TERMS.lastOrNull { it < t.days } ?: t.days else t.days
                w.put(t.copy(step = TreatyStep.COUNTER, counterGift = gift, counterDays = days, answerHour = null).noted(w, "$name verlangt $gift Credits bei $days Tagen Laufzeit.")).report(t.envoyId, "Ihr Angebot ist ein Anfang. Bei $gift Credits und $days Tagen Laufzeit kann ich zustimmen.", t.id) }
        }
    }

    /** Whatever has been agreed needs the vote of the committee. Nobody binds the side alone. */
    private fun ratify(w: WorldState, t: Treaty): WorldState {
        val id = EntityId("motion.run.${w.nextId}")
        val m = Motion(id, MotionKind.TREATY, w.playerId, t.placeId, MotionScale.SMALL, 0, w.hour, voteHour(w, 3), "${t.kind.label} mit ${w.factions.first { it.id == t.partnerId }.name}: ${w.system(t.placeId).name} und ${w.system(t.otherId).name}, ${t.days} Tage, ${if (t.gift == 0L) "ohne Zahlung" else "${t.gift} Credits"}. Pflicht: ${t.kind.duty}.", ballot = Ballot.YES, treatyId = t.id)
        return w.copy(nextId = w.nextId + 1).put(t.copy(step = TreatyStep.RATIFYING, answerHour = null, motionId = id).noted(w, "Zur Abstimmung im Ausschuss.")).file(m.noted(w, "Das Abkommen liegt dem Ausschuss vor."))
    }

    private fun start(w: WorldState, t: Treaty): WorldState = w.put(t.copy(step = TreatyStep.ACTIVE, fromHour = w.hour, untilHour = w.hour + t.days * 24L, nextHour = w.hour + Council.PERIOD).noted(w, "In Kraft bis ${ChatDesk.moment(w, w.hour + t.days * 24L).removePrefix("am ")}."))
        .recordEvent(EventKind.TREATY, t.id, t.kind.label, "${t.kind.label} zwischen ${w.playerFaction.name} und ${w.factions.first { it.id == t.partnerId }.name} für ${t.days} Tage", setOf(w.playerId, t.envoyId), systemId = t.placeId)

    private fun keep(w: WorldState, t: Treaty): WorldState {
        val own = w.system(t.placeId); val other = w.system(t.otherId)
        if (own.controllerId != w.player.factionId || other.controllerId != t.partnerId) return end(w, t, TreatyEnd.BROKEN, "${if (own.controllerId != w.player.factionId) own.name else other.name} hat den Besitzer gewechselt")
        // Only a new attack breaks it. A blockade that was there before may still leave.
        if (t.kind == TreatyKind.TRUCE) (w.battles.firstOrNull { it.startHour > t.fromHour!! && (it.systemId == t.placeId || it.systemId == t.otherId) }?.let { it.systemId to it.attackerFactionId }
            ?: w.groundOperations.firstOrNull { it.startHour > t.fromHour!! && (it.systemId == t.placeId || it.systemId == t.otherId) }?.let { it.systemId to it.attackerFactionId })?.let { (place, side) ->
            val mine = side == w.player.factionId
            return end(w, t, TreatyEnd.BROKEN, "${if (mine) "Die eigene Seite" else w.factions.first { it.id == side }.name} hat in ${w.system(place).name} angegriffen").influence(if (mine) -10 else 0) }
        if (w.hour >= t.untilHour!!) return end(w, t, TreatyEnd.EXPIRED, "Nach ${t.days} Tagen wie vereinbart ausgelaufen").influence(4)
        if (w.hour < t.nextHour!!) return w
        fun local(id: EntityId, alloy: Long, fuel: Long, safe: Int = 0) = { x: WorldState -> x.copy(systems = x.systems.map { s -> val e = s.economy; if (s.id != id || e == null) s else s.copy(economy = e.copy(stock = e.stock + Resources(0, alloy, fuel), security = (e.security + safe).coerceIn(0, 100))) }) }
        val stock = own.economy?.stock ?: Resources(0, 0, 0); val theirs = other.economy?.stock ?: Resources(0, 0, 0)
        val cut = own.id in w.blockades || other.id in w.blockades
        val done: WorldState? = when (t.kind) {
            TreatyKind.TRADE -> if (cut || stock.alloy < 6 || theirs.fuel < 9) null else local(other.id, 6, -9)(local(own.id, -6, 9)(w)).let { it.with(it.council.copy(fund = (it.council.fund + 200).coerceAtMost(Council.CAP))) }
            TreatyKind.SUPPLY -> if (cut || w.council.fund < 300 || minOf(theirs.alloy, theirs.fuel) < 8) null else local(other.id, -8, -8)(local(own.id, 8, 8)(w)).let { it.with(it.council.copy(fund = it.council.fund - 300)) }
            TreatyKind.TRUCE -> local(other.id, 0, 0, 1)(local(own.id, 0, 0, 1)(w))
        }
        val again = w.hour + Council.PERIOD
        if (done != null) return done.put(t.copy(kept = t.kept + 1, nextHour = again))
        val why = when { cut -> "eine Blockade"; t.kind == TreatyKind.TRADE && stock.alloy < 6 -> "leere Lager in ${own.name}"; t.kind == TreatyKind.SUPPLY && w.council.fund < 300 -> "einen leeren Haushalt"; else -> "leere Lager in ${other.name}" }
        val missed = t.copy(missed = t.missed + 1, nextHour = again).noted(w, "Lieferung ausgefallen durch $why.")
        return if (missed.missed < Council.MISSED) w.put(missed) else end(w.put(missed), missed, TreatyEnd.BROKEN, "Drei Lieferungen sind ausgefallen, zuletzt durch $why")
    }

    private fun end(w: WorldState, t: Treaty, end: TreatyEnd, text: String): WorldState {
        val done = w.put(t.copy(step = TreatyStep.CLOSED, end = end, result = text, endHour = w.hour, answerHour = null, nextHour = null).noted(w, "${end.label}: $text."))
        // A vote about something that no longer exists is taken off the agenda.
        val clear = done.council.motions.firstOrNull { it.treatyId == t.id && it.open }?.let { done.put(it.copy(step = MotionStep.CLOSED, end = MotionEnd.WITHDRAWN, endHour = w.hour, result = "Das Abkommen kam nicht zustande")) } ?: done
        return clear.recordEvent(EventKind.TREATY, t.id, t.kind.label, "${t.kind.label} mit ${w.factions.first { it.id == t.partnerId }.name}: ${end.label.lowercase()}. $text", setOf(w.playerId, t.envoyId), systemId = t.placeId)
    }

    // ---- small tools -------------------------------------------------------------------------------------------------

    private fun WorldState.with(c: Council) = copy(council = c)
    private fun WorldState.influence(change: Int) = if (change == 0) this else with(council.copy(influence = (council.influence + change).coerceIn(0, 100)))
    private fun WorldState.put(m: Motion) = with(council.copy(motions = council.motions.map { if (it.id == m.id) m else it }))
    private fun WorldState.put(t: Treaty) = with(council.copy(treaties = council.treaties.map { if (it.id == t.id) t else it }))
    private fun <T> List<T>.trimmed(open: (T) -> Boolean): List<T> { val closed = filterNot(open).takeLast(Council.KEPT - 1); return filter { open(it) || it in closed } }
    private fun WorldState.file(m: Motion) = with(council.copy(motions = council.motions.trimmed { it.open } + m))
    private fun Motion.noted(w: WorldState, text: String) = copy(log = (log + StaffNote(w.hour, text.take(400))).takeLast(Council.LOG))
    private fun Treaty.noted(w: WorldState, text: String) = copy(log = (log + StaffNote(w.hour, text.take(400))).takeLast(Council.LOG))
    private fun WorldState.copyRenown(change: Int) = if (change == 0) this else copy(people = people.map { if (it.id == playerId) it.copy(condition = it.condition.copy(reputation = (it.condition.reputation + change).coerceIn(0, 100))) else it })
    /** Decisions are public. Only the ones the player took part in stand out in the chronicle. */
    private fun WorldState.told(m: Motion, text: String) = recordEvent(EventKind.COUNCIL, m.id, CouncilDesk.title(this), text, setOfNotNull(m.sponsorId, playerId.takeIf { m.petition }), systemId = m.placeId)
    private fun WorldState.report(person: EntityId, text: String, cause: EntityId): WorldState = if (person in captivity || person == playerId || relationshipsByPerson[playerId].orEmpty().none { it.to == person } || !ChatDesk.mayWrite(this, person)) this else ChatDesk.reported(this, person, text, cause)

    /** Working together makes an acquaintance. It counts at the next vote and in every conversation. */
    private fun met(w: WorldState, person: EntityId, trust: Int): WorldState {
        if (person == w.playerId) return w
        if (w.relationshipsByPerson[w.playerId].orEmpty().any { it.to == person }) return w.copy(relationships = w.relationships.map { r -> if (setOf(r.from, r.to) != setOf(w.playerId, person)) r else r.copy(trust = (r.trust + trust).coerceIn(0, 100), respect = (r.respect + 1).coerceIn(0, 100), lastInteractionHour = w.hour) })
        fun bond(n: Long, from: EntityId, to: EntityId) = Relationship(EntityId("relation.run.$n"), from, to, 20 + trust, 18, 26, types = setOf(RelationshipType.ACQUAINTANCE), lastInteractionHour = w.hour)
        return w.copy(nextId = w.nextId + 2, relationships = w.relationships + bond(w.nextId, w.playerId, person) + bond(w.nextId + 1, person, w.playerId))
    }
}

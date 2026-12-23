package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

sealed interface TaleOrder : Order {
    data class Decide(override val id: EntityId, override val actor: EntityId, val tale: EntityId, val option: String) : TaleOrder
}

/** Where a decision or the time leads. */
internal sealed interface Move {
    /** [said] is what the person writes, [link] what carries the next chapter. */
    class Go(val world: WorldState, val chapter: String, val note: String, val said: String? = null, val link: EntityId? = null) : Move
    class End(val world: WorldState, val outcome: StaffOutcome, val ending: String, val text: String, val said: String? = null) : Move
}

internal class Option(val key: String, val label: String, val text: String, val block: (WorldState, Tale) -> String? = { _, _ -> null }, val take: (WorldState, Tale) -> Move)

/**
 * One chapter. With [options] it asks, and [late] says what happens without an answer. Without options something is under way: [due] looks at it whenever time
 * passes and ends the waiting as soon as it returns something, at the latest after [hours].
 */
internal class Chapter(val title: String, val hours: Int, val text: (WorldState, Tale) -> String, val options: List<Option> = emptyList(), val late: ((WorldState, Tale) -> Move)? = null, val due: ((WorldState, Tale, Boolean) -> Move?)? = null)

internal class Draft(val person: EntityId, val place: EntityId, val reason: String, val said: String?, val other: EntityId? = null, val link: EntityId? = null)
internal class Script(val first: String, val chapters: Map<String, Chapter>, val find: (WorldState) -> Draft?)

/**
 * Runs the stories of [TaleBook] beside the matters of [AffairDesk], with the same manners: one development and one personal thing at a time, pauses between
 * them, no message in quiet hours, an end in every case.
 */
object TaleDesk {
    private const val FIRST_DAY = 6L

    fun waiting(w: WorldState): Tale? = w.tales.filter { it.open && it.asks }.minWithOrNull(compareBy({ it.kind.group != TaleGroup.JOURNEY }, { it.kind.group == TaleGroup.PERSONAL }, { it.untilHour }))

    private fun chapter(t: Tale): Chapter = TaleBook.of(t.kind).chapters.getValue(t.chapter)

    /** What the page of a story shows. Read from the script, never stored. */
    data class Choice(val key: String, val label: String, val text: String, val reason: String?)
    data class Page(val title: String, val text: String, val choices: List<Choice>)
    fun page(w: WorldState, t: Tale): Page = chapter(t).let { c -> Page(c.title, polite(w, t.personId, c.text(w, t)), if (!t.open) emptyList() else c.options.map { Choice(it.key, it.label, it.text, it.block(w, t)) }) }
    fun chapters(kind: TaleKind): Int = TaleBook.of(kind).chapters.size
    /** All endings a story can have, for the tests and the documentation. */
    fun keys(kind: TaleKind): Map<String, List<String>> = TaleBook.of(kind).chapters.mapValues { (_, c) -> c.options.map { it.key } }

    /** The same world with this story just begun, or null while its reason is not given. Used by the tests, so that they begin where the campaign would. */
    fun draw(w: WorldState, kind: TaleKind): WorldState? = TaleBook.of(kind).find(w)?.let { begin(w, kind, it) }

    internal fun handle(w: WorldState, order: TaleOrder): OrderResult {
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (w.playerId in w.captivity) return OrderResult.Refused(Rejection.CAPTIVE)
        val o = order as TaleOrder.Decide
        val t = w.tales.firstOrNull { it.id == o.tale && it.open && it.asks } ?: return OrderResult.Refused(Rejection.INVALID)
        val option = chapter(t).options.firstOrNull { it.key == o.option } ?: return OrderResult.Refused(Rejection.INVALID)
        if (option.block(w, t) != null) return OrderResult.Refused(Rejection.QUALIFICATIONS)
        val chosen = t.copy(path = t.path + option.key).noted(w, "Entschieden: ${option.label}.")
        return OrderResult.Applied(apply(w.put(chosen), chosen, option.take(w.put(chosen), chosen)))
    }

    private fun apply(w: WorldState, t: Tale, move: Move): WorldState = when (move) {
        is Move.Go -> { val c = TaleBook.of(t.kind).chapters.getValue(move.chapter)
            val next = t.copy(chapter = move.chapter, sinceHour = w.hour, untilHour = w.hour + c.hours, asks = c.options.isNotEmpty(), linkId = move.link).noted(w, move.note)
            move.world.put(next).let { if (move.said == null) it else said(it, next, move.said) } }
        is Move.End -> close(move.world, t, move)
    }

    private fun close(w: WorldState, t: Tale, end: Move.End): WorldState {
        val done = t.copy(outcome = end.outcome, ending = end.ending, result = end.text, endHour = w.hour, asks = false, linkId = null).noted(w, "${end.ending}: ${end.text}.")
        val personal = t.kind.group == TaleGroup.PERSONAL
        val impact = when (end.outcome) { StaffOutcome.SUCCESS -> 6; StaffOutcome.PARTIAL -> 3; StaffOutcome.FAILED -> -4; StaffOutcome.ABORTED -> -2 }
        val kept = w.put(done).let { x -> if (t.personId == x.playerId) x else x.copy(people = x.people.map { if (it.id == t.personId) it.remembering(CharacterMemory(x.hour, x.playerId, if (personal) EventKind.RELATIONSHIP else EventKind.READINESS, impact, t.placeId, "${t.kind.label}: ${end.text}".take(200))) else it }) }
        val told = kept.recordEvent(when (t.kind.group) { TaleGroup.PERSONAL -> EventKind.RELATIONSHIP; TaleGroup.ARC -> EventKind.CRISIS; TaleGroup.JOURNEY -> EventKind.PERSONNEL_RECORD }, t.id, "${t.kind.label} · ${end.ending}", end.text, setOfNotNull(w.playerId, t.personId.takeIf { it in w.peopleById }, t.otherId?.takeIf { it in w.peopleById }), systemId = t.placeId)
        return if (end.said == null) told else said(told, done, end.said)
    }

    // ---- time --------------------------------------------------------------------------------------------------------

    /** The way the player is on right now: own journey, or the fleet they are aboard of. */
    internal fun trip(w: WorldState): Triple<EntityId, Long, Long>? = w.journeys.firstOrNull { it.personId == w.playerId }?.let { Triple(it.id, it.departureHour, it.arrivalHour) }
        ?: w.player.aboard?.let { w.fleetsById[it]?.voyage }?.let { Triple(it.id, it.departureHour, it.arrivalHour) }
    private fun half(trip: Triple<EntityId, Long, Long>) = (trip.second + trip.third) / 2

    internal fun next(w: WorldState): Long? = (w.tales.filter { it.open }.map { it.untilHour } + listOfNotNull(trip(w)?.let(::half))).filter { it > w.hour }.minOrNull()

    /** The second value is true when a new chapter asks the player or a story has ended. */
    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        var w = start; var stop = false
        for (id in start.tales.filter { it.open }.map { it.id }) {
            val t = w.tales.first { it.id == id }; val c = chapter(t); val over = w.hour >= t.untilHour
            // Whoever is gone or held cannot carry a story on. Journeys do not depend on anybody.
            if (t.kind.group != TaleGroup.JOURNEY && (t.personId !in w.peopleById || t.personId in w.captivity) || w.playerId in w.captivity) {
                w = close(w, t, Move.End(w, StaffOutcome.ABORTED, "Abgebrochen", if (w.playerId in w.captivity) "Deine Gefangenschaft hat alles andere beendet" else "Die Person ist nicht mehr erreichbar")); stop = true; continue }
            val move = if (t.asks) { if (over) checkNotNull(c.late)(w, t) else null } else checkNotNull(c.due)(w, t, over)
            if (move != null) { w = apply(w, t, move); stop = true }
        }
        val (seen, arrived) = arrival(w); w = seen
        if (w.tactical == null && w.ground == null && w.playerId !in w.captivity) {
            val way = trip(w)
            val found = if (arrived) journey(w, listOf(TaleKind.ARCHIVE, TaleKind.BEACON, TaleKind.HARBOUR)) else if (way != null && w.hour == half(way) && way.third - way.second >= 12) journey(w, listOf(TaleKind.PASSENGERS, TaleKind.WRECKS, TaleKind.SIGNAL).let { l -> Math.floorMod(way.first.value.hashCode(), 3).let { n -> l.drop(n) + l.take(n) } }) else null
            if (found != null) { w = found; stop = true }
        }
        return w to stop
    }

    /** Keeps the date of the last stay in every system. The first look at a new one is worth a story. */
    private fun arrival(w: WorldState): Pair<WorldState, Boolean> {
        if (trip(w) != null) return w to false
        // Whole days, so that it does not matter in which steps the time has passed.
        val here = w.player.locationId; val last = w.visited[here]; val day = w.hour / 24 * 24
        if (last == day) return w to false
        return w.copy(visited = w.visited + (here to day)) to (last == null && w.visited.isNotEmpty())
    }

    private fun rested(w: WorldState, kind: TaleKind) = w.tales.none { it.kind == kind && (it.open || w.hour - (it.endHour ?: 0) < kind.pause * 24L) }

    private fun journey(w: WorldState, kinds: List<TaleKind>): WorldState? = if (w.hour < 24 || w.tales.any { it.open && it.kind.group == TaleGroup.JOURNEY } || w.servicePlan.firstDay?.let { it.step != FirstDayStep.CLOSED } == true) null else
        kinds.filter { rested(w, it) }.firstNotNullOfOrNull { k -> TaleBook.of(k).find(w)?.let { begin(w, k, it) } }

    /** Once a day, in the hour matters are brought up, and only when none was. */
    internal fun open(w: WorldState): WorldState? {
        if (w.hour % 24 != ChatDesk.hour(w).toLong() || w.hour < FIRST_DAY * 24 || w.playerId in w.captivity || w.tactical != null || w.ground != null || trip(w) != null || w.servicePlan.firstDay?.let { it.step != FirstDayStep.CLOSED } == true) return null
        val slow = if (w.holonet.pace == ChatPace.RARE) 2 else 1
        val latest = maxOf(w.tales.filter { it.kind.group != TaleGroup.JOURNEY }.maxOfOrNull { it.startHour } ?: -9_999, w.affairs.maxOfOrNull { it.startHour } ?: -9_999)
        if (w.hour - latest < Tale.PAUSE * 24L * slow) return null
        val groups = listOf(TaleGroup.PERSONAL, TaleGroup.ARC).filter { g -> w.tales.none { it.open && it.kind.group == g } && w.affairs.none { it.open && it.kind.personal == (g == TaleGroup.PERSONAL) } }
        // The story whose turn is the longest ago comes first, so that the same few do not repeat.
        val last = w.tales.groupBy { it.kind }.mapValues { (_, l) -> l.maxOf { it.startHour } }
        return TaleKind.entries.filter { it.group in groups && rested(w, it) }.sortedBy { last[it] ?: -(1 + Math.floorMod(it.ordinal * 37 + (w.seed and 0xffff).toInt(), TaleKind.entries.size)).toLong() }
            .firstNotNullOfOrNull { k -> TaleBook.of(k).find(w)?.let { begin(w, k, it) } }
    }

    private fun begin(w: WorldState, kind: TaleKind, d: Draft): WorldState {
        val s = TaleBook.of(kind); val c = s.chapters.getValue(s.first)
        val t = Tale(EntityId("tale.run.${w.nextId}"), kind, d.person, d.place, w.hour, d.reason, s.first, w.hour, w.hour + c.hours, c.options.isNotEmpty(), d.other, d.link).noted(w, d.reason)
        val closed = w.tales.filter { !it.open }.takeLast(Tale.KEPT - 1)
        return w.copy(nextId = w.nextId + 1, tales = w.tales.filter { it.open || it in closed } + t).let { if (d.said == null) it else said(it, t, d.said) }
    }

    // ---- small tools -------------------------------------------------------------------------------------------------

    internal fun polite(w: WorldState, person: EntityId, text: String) = Regex("\\{([^|{}]*)\\|([^{}]*)\\}").replace(text) { if (ChatDesk.familiar(w, person)) it.groupValues[1] else it.groupValues[2] }
    private fun said(w: WorldState, t: Tale, text: String): WorldState = if (t.personId == w.playerId || t.personId in w.captivity || !ChatDesk.mayWrite(w, t.personId)) w else ChatDesk.reported(w, t.personId, polite(w, t.personId, text), t.id)
    private fun WorldState.put(t: Tale) = copy(tales = tales.map { if (it.id == t.id) t else it })
    private fun Tale.noted(w: WorldState, text: String) = copy(log = (log + StaffNote(w.hour, text.take(400))).takeLast(Tale.LOG))
    /** Skill and situation decide, chance only tips the scale. The same save gives the same result. */
    internal fun outcome(w: WorldState, t: Tale, score: Int): StaffOutcome { val s = score + Random(w.seed xor (t.id.value + t.chapter + t.path.joinToString()).hashCode() * 86_028_121L).nextInt(-12, 13)
        return when { s >= 50 -> StaffOutcome.SUCCESS; s >= 34 -> StaffOutcome.PARTIAL; else -> StaffOutcome.FAILED } }
}

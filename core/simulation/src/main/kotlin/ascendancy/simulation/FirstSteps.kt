package ascendancy.simulation

import ascendancy.model.*

/** What the first three days of a guided career are good for. A goal is met when the campaign shows it, whichever way the player took, and nothing is locked behind one. */
object FirstSteps {
    enum class Aim(val day: Int, val title: String, val text: String) {
        TOGETHER(1, "Den ersten Dienst gemeinsam leisten", "Folge oben den Schritten. Danach siehst du, was sich geändert hat."),
        ACCEPT(1, "Einen Auftrag annehmen", "Der Auftrag steht oben auf der Zentrale. „Annehmen“ legt dich fest, ablehnen darfst du auch."),
        TALK(1, "Jemandem schreiben", "Die Menschen um dich stehen unter Personal. Eine kurze Frage genügt."),
        PROGRESS(2, "Den Auftrag voranbringen", "Die Zentrale sagt dir, welcher Schritt jetzt dran ist."),
        TRAIN(2, "Eine Fähigkeit trainieren", "Unter Karriere, einmal am Tag. Bessere Werte helfen bei Prüfungen und Einsätzen."),
        PRIVATE(3, "Etwas Privates vornehmen", "Lade jemanden ein oder nimm einen freien Vorschlag an. Das senkt die Anspannung."),
        MAP(3, "Die Karte ansehen", "Unter Galaxis. Tippe ein System an, dann steht da, wem es gehört und was dort los ist."),
    }
    data class Entry(val aim: Aim, val done: Boolean)

    const val DAYS = 3
    private fun key(aim: Aim) = "aim.${aim.name}"

    fun day(w: WorldState) = (w.hour / GalacticCalendar.DAY).toInt() + 1
    fun guided(w: WorldState) = w.service.guide.mode == GuideMode.ON

    fun entries(w: WorldState): List<Entry> = Aim.entries.filter { it != Aim.TOGETHER || w.servicePlan.firstDay != null }.map { Entry(it, met(w, it)) }

    private fun met(w: WorldState, aim: Aim): Boolean = key(aim) in w.service.guide.seen || when (aim) {
        Aim.TOGETHER -> w.servicePlan.firstDay?.step == FirstDayStep.CLOSED
        Aim.ACCEPT -> w.service.active?.let { it.phase != DutyPhase.OFFER } == true || w.service.last.isNotBlank()
        Aim.TALK -> w.chats.any { c -> c.messages.any { it.author == w.playerId } }
        Aim.PROGRESS -> (w.service.active?.done ?: 0) > 0 || w.service.last.isNotBlank()
        Aim.TRAIN -> w.player.lastTrainingHour != null
        Aim.PRIVATE -> w.rendezvous.isNotEmpty() || w.home.moments.isNotEmpty()
        Aim.MAP -> hint("GALAXY") in w.service.guide.seen
    }

    /** The goals of the day that is running, and those left over from before. Empty in free play, and for good once all of them are met. */
    fun today(w: WorldState): List<Entry> { if (!guided(w)) return emptyList(); val all = entries(w); if (all.all { it.done }) return emptyList()
        val now = day(w); return if (now <= DAYS) all.filter { it.aim.day == now || it.aim.day < now && !it.done } else if (now <= 2 * DAYS) all.filter { !it.done } else emptyList() }

    fun next(w: WorldState): Aim? = today(w).firstOrNull { !it.done }?.aim

    /** Marks something as seen: a page that was opened, the arrival, a hint that was put away. It changes nothing but this record. */
    fun seen(w: WorldState, what: String): WorldState = if (what in w.service.guide.seen) w else w.copy(service = w.service.copy(guide = w.service.guide.copy(seen = w.service.guide.seen + what)))
    fun hint(page: String) = "hint.$page"
    fun needsHint(w: WorldState, page: String) = guided(w) && hint(page) !in w.service.guide.seen

    /** Keeps what was reached, so that a conversation that is cleared later does not reopen a goal. */
    internal fun observe(w: WorldState): WorldState { if (!guided(w)) return w; val new = Aim.entries.filter { key(it) !in w.service.guide.seen && met(w, it) }.map(::key); return if (new.isEmpty()) w else w.copy(service = w.service.copy(guide = w.service.guide.copy(seen = w.service.guide.seen + new))) }
}

/** What a finished day has brought, what is left and what comes. Shown in the morning, read from the records every time. */
object DayClose {
    data class Summary(val day: Int, val done: List<String>, val open: List<String>, val ahead: List<String>)

    /** Null while the first day is running, and later in the day, when the morning is over. */
    fun of(w: WorldState): Summary? {
        val today = w.hour / GalacticCalendar.DAY; if (today == 0L || w.hour % GalacticCalendar.DAY >= 12 || w.tactical != null || w.ground != null || w.playerId in w.captivity) return null
        val from = (today - 1) * GalacticCalendar.DAY; val to = today * GalacticCalendar.DAY
        fun first(id: EntityId) = w.peopleById[id]?.name?.substringBefore(' ').orEmpty()
        val dates = w.servicePlan.dates.filter { !it.state.open && it.state != ServiceDateState.CANCELLED && it.end in from + 1..to }
        val done = dates.map { "${it.kind.label} mit ${first(it.personId)}: ${it.state.label.lowercase()}" } + w.home.moments.filter { it.hour in from until to }.map { "${it.activity?.label ?: "Gemeinsame Zeit"} mit ${first(it.personId)}" } +
            DayReview.of(w, (w.hour - from).toInt().coerceAtLeast(1), 6).filter { it.event.hour < to && it.near.ordinal <= DayReview.Near.UNIT.ordinal && dates.none { d -> it.event.triggerId == d.id } }.map { if (it.event.effect.startsWith("Erfolg · Ruf")) "Auftrag gelungen, dein Ruf steigt" else it.event.effect }
        val duty = w.service.active?.takeIf { it.phase != DutyPhase.OFFER }
        val open = listOfNotNull(duty?.let { d -> "Auftrag „${d.title}“" + (d.deadline?.let { ", noch ${ServiceWords.hours(it - w.hour)}" } ?: "") }) + PlayerJourney.of(w).let { listOf(it.now) + it.also }.filter { it.level == PlayerJourney.Level.DECISION }.map { it.title }
        val ahead = DayPlanner.entries(w, 24).filter { it.state != "Frist" }.map { "${(it.hour % 24).toString().padStart(2, '0')}:00 ${it.title}" }
        return Summary(today.toInt(), done.distinct().take(3), open.distinct().take(2), ahead.take(2))
    }
}

/** What one step has changed for the player: time, experience, bonds, state. Compared before and after, so that no answer of the game is guessed. */
object Changes {
    data class Line(val label: String, val value: String, val good: Boolean?)

    fun between(a: WorldState, b: WorldState): List<Line> {
        if (a.playerId != b.playerId || a.seed != b.seed || b.hour < a.hour) return emptyList()
        fun signed(n: Int) = if (n > 0) "+$n" else "−${-n}"
        val lines = mutableListOf<Line>(); val hours = b.hour - a.hour; val p = a.player; val q = b.player
        (q.condition.experience - p.condition.experience).let { if (it != 0) lines += Line("Erfahrung", signed(it), it > 0) }
        (q.condition.reputation - p.condition.reputation).let { if (it != 0) lines += Line("Ruf", signed(it), it > 0) }
        val old = a.membershipsByPerson[p.id].orEmpty().associateBy { it.id }
        b.membershipsByPerson[q.id].orEmpty().sumOf { m -> old[m.id]?.let { m.assessment - it.assessment } ?: 0 }.let { if (it != 0) lines += Line("Beurteilung", signed(it), it > 0) }
        Skill.entries.forEach { s -> (q.skills[s] - p.skills[s]).let { if (it != 0) lines += Line(s.label, signed(it), it > 0) } }
        // Time alone wears people down a little. Only a clear step is worth a word.
        (q.condition.stress - p.condition.stress).let { if (it <= -4 || it >= 6) lines += Line("Anspannung", signed(it), it < 0) }
        val before = a.relationshipsByPerson[a.playerId].orEmpty().associateBy { it.to }
        b.relationshipsByPerson[b.playerId].orEmpty().filter { it.to !in b.hidden && it.to !in b.unmet }.mapNotNull { r -> val o = before[r.to] ?: return@mapNotNull null; val d = (r.trust - o.trust) to (r.sympathy - o.sympathy); if (d.first == 0 && d.second == 0) null else Triple(r.to, d.first, d.second) }
            .sortedByDescending { kotlin.math.abs(it.second) + kotlin.math.abs(it.third) }.take(1).forEach { (id, trust, sympathy) -> val name = b.peopleById[id]?.name?.substringBefore(' ').orEmpty()
                if (trust != 0) lines += Line("Vertrauen $name", signed(trust), trust > 0) else lines += Line("Sympathie $name", signed(sympathy), sympathy > 0) }
        b.groundFormations.filter { b.canCommandGround(b.playerId, it) }.mapNotNull { u -> a.formationsById[u.id]?.let { o -> Triple(u, u.readiness - o.readiness, u.morale - o.morale) } }.firstOrNull { it.second >= 2 || it.third >= 2 }?.let { (_, ready, morale) ->
            lines += if (ready >= 2) Line("Bereitschaft der Truppe", signed(ready), true) else Line("Moral der Truppe", signed(morale), true) }
        if (lines.isEmpty() && hours < 1) return emptyList()
        return listOfNotNull(Line("Zeit", ServiceWords.hours(hours), null).takeIf { hours >= 1 }) + lines.take(4)
    }
}

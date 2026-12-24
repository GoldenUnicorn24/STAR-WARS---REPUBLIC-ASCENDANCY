package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/**
 * The living duty plan: what this day offers. At most two pieces of duty and one free hour, chosen from what is really going on: who is there, what the own units lack, how long
 * something has been left lying. Nothing is stored and nothing is promised: every offer is an ordinary order that passes the same check, and its preview names the rules that will be applied.
 * The same campaign shows the same offers all day long. Two duties a day are enough, after that the plan says so instead of offering more.
 */
object DayBoard {
    const val DUTIES = 2
    /** [reason] says why today, [effects] what will change, [cost] what it takes. */
    data class Offer(val key: String, val kind: ServiceDateKind?, val leisure: Leisure?, val person: EntityId, val hour: Long, val hours: Int, val title: String, val reason: String, val effects: List<String>, val cost: String, val place: String, val focus: MentoringFocus? = null) {
        fun order(id: EntityId, actor: EntityId): Order = if (kind != null) ServiceOrder.Plan(id, actor, person, kind, hour, focus) else HomeOrder.Invite(id, actor, person, leisure!!, hour)
    }
    /** [hint] takes the place of an offer that cannot be made, and says what helps. [about] is the person it speaks of. */
    data class Board(val duties: List<Offer>, val leisure: Offer?, val hint: String?, val about: EntityId? = null, /** Somebody has answered with an idea of their own, and it still waits. */ val answer: EntityId? = null) { val empty get() = duties.isEmpty() && leisure == null && hint == null }

    private fun day(hour: Long) = hour / GalacticCalendar.DAY
    private fun counted(w: WorldState) = w.servicePlan.dates.count { it.state !in setOf(ServiceDateState.CANCELLED, ServiceDateState.MISSED) && (it.state.open || day(it.end) == day(w.hour)) }

    fun of(w: WorldState): Board {
        val step = w.servicePlan.firstDay?.step
        if (w.playerId in w.captivity || w.travelling(w.playerId) || w.tactical != null || w.ground != null || step != null && step != FirstDayStep.CLOSED) return Board(emptyList(), null, null)
        val full = counted(w) >= DUTIES; val duties = if (full) emptyList() else duties(w).take(DUTIES - counted(w)); val leisure = leisure(w)
        val side = w.officialAssignments.lastOrNull { it.companionId in w.peopleById }?.companionId?.let { w.peopleById.getValue(it) }
        val away = side?.takeIf { !w.together(w.playerId, it.id) }
        val answer = w.chats.filter { it.kind == ChatKind.DIRECT }.firstOrNull { c -> c.messages.lastOrNull { it.proposal != null }?.let { m -> m.author != w.playerId && m.proposal!!.state == ProposalState.OPEN && m.proposal!!.kind == ProposalKind.MEETING && w.hour - m.hour < 24 && (m.proposal!!.hour ?: 0) > w.hour } == true }?.members?.firstOrNull { it != w.playerId }
        return when {
            away != null && duties.none { it.person == away.id } -> Board(duties, leisure, "${away.name} ist ${if (w.travelling(away.id)) "unterwegs" else "auf ${w.system(away.locationId).name}"}. Gemeinsamer Dienst geht wieder, sobald ihr am selben Ort seid.", away.id)
            duties.isEmpty() && counted(w) > 0 && w.servicePlan.open.isEmpty() -> Board(duties, leisure, "Für heute ist genug getan. Morgen steht hier Neues.")
            duties.isEmpty() && counted(w) == 0 && leisure == null -> Board(duties, leisure, "Heute hat hier niemand Zeit für dich. Über den Dienstplan kannst du selbst etwas ansetzen.")
            else -> Board(duties, leisure, null)
        }.copy(answer = answer)
    }

    // ---- duty --------------------------------------------------------------------------------------------------------

    private class Idea(val person: Person, val kind: ServiceDateKind, val weight: Int, val reason: String)

    private fun ideas(w: WorldState): List<Idea> = buildList {
        val dates = w.servicePlan.dates.filter { it.state != ServiceDateState.CANCELLED && it.state != ServiceDateState.MISSED }
        fun since(kind: ServiceDateKind, person: EntityId? = null) = dates.filter { it.kind == kind && (person == null || it.personId == person) }.maxOfOrNull { it.hour }?.let { (w.hour - it).coerceAtLeast(0) / 24 }
        fun ago(days: Long?, never: String, some: (Long) -> String) = if (days == null) never else some(days)
        for (p in ServiceDesk.people(w)) for (kind in ServiceDesk.kinds(w, p.id)) {
            val name = p.name.substringBefore(' '); val last = since(kind, p.id); val rest = (last ?: 9).coerceAtMost(9).toInt() * 4
            val idea: Pair<Int, String>? = when (kind) {
                ServiceDateKind.LESSON -> 62 + rest to ago(last, "Die erste Lektion steht noch aus.") { d -> if (d < 2) "Der Ausbildungsplan ist noch offen." else "Die letzte Lektion liegt $d Tage zurück." }
                ServiceDateKind.TRIAL -> 90 to "$name ist so weit. Die Prüfung ist der nächste Schritt."
                ServiceDateKind.MEDITATION -> maxOf(p.condition.stress, w.player.condition.stress).let { s -> if (s < 35) null else 30 + s / 2 to if (w.player.condition.stress >= p.condition.stress) "Dir steckt die Anspannung in den Schultern." else "$name wirkt angespannt." }
                ServiceDateKind.BRIEFING -> { val news = w.blockades.keys.firstOrNull { w.system(it).controllerId == w.player.factionId }
                    34 + rest + (if (news != null) 12 else 0) to if (news != null) "${w.system(news).name} ist blockiert. Darüber sollte man reden." else ago(last, "Mit $name hast du die Lage noch nie besprochen.") { "Seit ${if (it == 1L) "einem Tag" else "$it Tagen"} keine Besprechung mit $name." } }
                ServiceDateKind.INSPECTION -> w.formationsById[ServiceDesk.unit(w, p.id)]?.let { u -> if (u.readiness >= 97) null else 30 + (100 - u.readiness) + rest / 2 to "${u.name}: Bereitschaft ${u.readiness} %." } ?: (24 + rest / 2 to "Ein Blick vor Ort zeigt mehr als jede Akte.")
                ServiceDateKind.PERSONNEL -> w.formationsById[ServiceDesk.unit(w, p.id)]?.let { u -> if (u.morale >= 92) null else 28 + (100 - u.morale) + rest / 2 to "${u.name}: Moral ${u.morale} %." }
                ServiceDateKind.STORES -> ServiceDesk.needy(w)?.let { f -> w.warships(f.id).minOf { it.stock }.let { s -> 26 + (100 - s) to "${f.name}: niedrigster Vorrat $s %." } }
                ServiceDateKind.COUNSEL -> 36 + rest to ago(last, "$name kennt deine Akte, aber dich noch kaum.") { "Das letzte Dienstgespräch liegt $it Tage zurück." }
                ServiceDateKind.SHIFT -> 31 + rest / 2 - (since(kind)?.let { if (it < 3) 14 else 0 } ?: 0) to "${ServiceDesk.sameHouse(w, p.id)?.name ?: "Deine Dienststelle"} braucht zwei Leute für eine Schicht."
                ServiceDateKind.EXERCISE -> 32 + rest / 2 - (since(kind)?.let { if (it < 3) 14 else 0 } ?: 0) to "$name ist gut darin: ${ServiceDesk.practised(w, p).label}."
                ServiceDateKind.OUTREACH -> w.council.motions.firstOrNull { it.open }?.let { m -> 48 + rest / 2 to "Im Ausschuss liegt ein Antrag: ${m.kind.label}." } ?: (22 + rest / 2 to "Zwischen zwei Sitzungen redet es sich leichter.")
            }
            if (idea != null) add(Idea(p, kind, idea.first + (if (w.officialAssignments.any { it.companionId == p.id }) 14 else 0) + Random(w.seed xor day(w.hour) * 40_503L xor (p.id.value + kind.name).hashCode().toLong()).nextInt(0, 14), idea.second))
        }
    }

    private fun duties(w: WorldState): List<Offer> {
        val found = mutableListOf<Offer>(); val held = w.servicePlan.dates.filter { it.state !in setOf(ServiceDateState.CANCELLED, ServiceDateState.MISSED) && (it.state.open || day(it.end) == day(w.hour)) }.map { it.kind }.toSet()
        // Two different kinds with two different people, if the day has them.
        for (idea in ideas(w).sortedWith(compareByDescending<Idea> { it.weight }.thenBy { it.person.id.value }.thenBy { it.kind.ordinal })) {
            if (found.size == DUTIES) break
            // The same thing twice on one day is no variety, also with somebody else.
            if (idea.kind in held || found.any { it.kind == idea.kind }) continue
            val from = maxOf(w.hour + 1, found.maxOfOrNull { it.hour + it.hours + 1 } ?: 0)
            val hour = (from..w.hour + 36).firstOrNull { h -> h % 24 in 8..18 && ServiceDesk.check(w, idea.person.id, idea.kind, h) == null } ?: continue
            val focus = if (idea.kind != ServiceDateKind.LESSON) null else w.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.studentId == idea.person.id && it.status == MentorStatus.ACTIVE }?.plan?.firstOrNull { !it.completed }?.focus ?: MentoringFocus.DISCIPLINE
            found += Offer("${idea.kind.name}.${idea.person.id.value}", idea.kind, null, idea.person.id, hour, idea.kind.hours, idea.kind.label + (focus?.label ?: ServiceDesk.practised(w, idea.person).label.takeIf { idea.kind == ServiceDateKind.EXERCISE })?.let { " · $it" }.orEmpty(), idea.reason, outlook(w, idea.person, idea.kind, focus), "${idea.kind.hours} Std.",
                if (ServiceDesk.remote(idea.kind) && !w.together(w.playerId, idea.person.id)) "Über das Holonet" else w.system(w.player.locationId).name, focus)
        }
        return found.sortedBy { it.hour }
    }

    /** What the rules will do with it, in the words of the files that change. */
    fun outlook(w: WorldState, p: Person, kind: ServiceDateKind, focus: MentoringFocus? = null): List<String> { val name = p.name.substringBefore(' ')
        return when (kind) {
            ServiceDateKind.LESSON -> { val step = w.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.studentId == p.id }?.plan?.firstOrNull { it.focus == focus }
                listOfNotNull(step?.let { "${it.focus.label}: ${it.completedSessions} von ${it.requiredSessions} Lektionen, gelingt sie, eine mehr" }, "Misslingt sie, wird sie wiederholt und kostet $name Kraft") }
            ServiceDateKind.TRIAL -> listOf("Bestanden bringt sie $name Erfahrung und dein Ziel voran", "Nicht bestanden: neuer Versuch nach einem Tag")
            ServiceDateKind.MEDITATION -> listOf("Weniger Anspannung für euch beide", "Ein wenig mehr Vertrauen")
            ServiceDateKind.BRIEFING -> listOf("Mehr Vertrauen und Respekt zwischen euch", "Ein ehrlicher Überblick über dein Kommando")
            ServiceDateKind.INSPECTION -> listOf(w.formationsById[ServiceDesk.unit(w, p.id)]?.let { "Bereitschaft ${it.readiness} %, bis zu ${(it.readiness + 3).coerceAtMost(100)} %" } ?: "Schäden stehen danach in den Schiffsakten", "Das Ergebnis hängt an $name: Taktik ${p.skills[Skill.TACTICS]}")
            ServiceDateKind.PERSONNEL -> listOf(w.formationsById[ServiceDesk.unit(w, p.id)]?.let { "Moral ${it.morale} %, bis zu ${(it.morale + 3).coerceAtMost(100)} %" } ?: "Moral der Truppe", "Der falsche Ton kann sie auch senken")
            ServiceDateKind.STORES -> ServiceDesk.needy(w)?.let { f -> val fill = ServiceDesk.filling(w, f.id, 18); val place = w.system(f.systemId).name
                if (fill.ships.isEmpty()) listOf("Das Lager von $place ist leer, es bleibt bei der Meldung") else listOf("Bis zu 18 Punkte Vorrat je Schiff", "Aus dem Lager von $place: bis zu ${fill.fuel} Treibstoff und ${fill.alloy} Legierung") }.orEmpty()
            ServiceDateKind.COUNSEL -> listOfNotNull("Eine bessere Beurteilung in deiner Akte", Milestones.missing(w))
            ServiceDateKind.SHIFT -> listOf("Erfahrung für euch beide, ein gelungener Dienst zählt in deiner Akte", "Vier Stunden, die beide spüren")
            ServiceDateKind.EXERCISE -> ServiceDesk.practised(w, p).let { s -> listOf("${s.label} ${w.player.skills[s]}, gelingt sie, einen Punkt mehr", "Kostet euch beide etwas Kraft") }
            ServiceDateKind.OUTREACH -> listOf("Einfluss ${w.council.influence}, bis zu ${(w.council.influence + 2).coerceAtMost(100)}", "$name merkt sich, wie du auftrittst")
        }
    }

    // ---- a free hour -------------------------------------------------------------------------------------------------

    private fun leisure(w: WorldState): Offer? {
        val asked = HomeDesk.asked(w); if (asked.size >= 2 || w.rendezvous.isNotEmpty() || w.home.moments.any { day(it.hour) == day(w.hour) }) return null
        val circle = w.relationshipsByPerson[w.playerId].orEmpty().mapNotNull { r -> w.peopleById[r.to]?.takeIf { it.id !in w.hidden && it.id !in w.unmet && w.home.distance[it.id]?.let { h -> h > w.hour } != true } }.filter { p -> p.id !in asked && w.bondWith(p.id)?.let { it.sympathy >= 14 || ChatDesk.friend(w, p.id) } == true && p.condition.stress < 75 }.distinct()
        val sorted = circle.sortedWith(compareByDescending<Person> { p -> (w.bondWith(p.id)?.sympathy ?: 0) + (if (ChatDesk.partner(w, p.id)) 40 else 0) - (if (w.home.moments.lastOrNull()?.personId == p.id) 30 else 0) }.thenBy { it.id.value })
        for (p in sorted) {
            val activity = HomeDesk.wish(w, p); val hour = NpcDay.nextFree(w, p, w.hour + 2)?.takeIf { it - w.hour <= 40 && it % 24 in 9..21 } ?: continue
            if (HomeDesk.inviteBlock(w, p.id, activity, hour) != null) continue
            val name = p.name.substringBefore(' '); val known = w.home.known[p.id].orEmpty().firstOrNull { it in activity.interests }; val last = w.home.moments.lastOrNull { it.personId == p.id && it.mood != MomentMood.MISSED }
            return Offer("leisure.${p.id.value}", null, activity, p.id, hour, 2, "${activity.label} mit $name", when { p.condition.stress >= 50 -> "$name könnte eine Pause brauchen."; last == null -> "Ihr habt noch nie etwas zusammen unternommen."; else -> "Euer letztes Treffen liegt ${((w.hour - last.hour) / 24).let { if (it <= 1) "nicht lange" else "$it Tage" }} zurück." },
                listOfNotNull(activity.text, "Weniger Anspannung für euch beide", known?.let { "$name mag das: ${it.label}" }, "$name darf auch etwas anderes vorschlagen"), if (activity.cost == 0L) "Kostet nichts" else "${activity.cost} Credits", w.system(w.player.locationId).name)
        }
        return null
    }

    // ---- what came of it ---------------------------------------------------------------------------------------------

    /** The last thing the two did together, as long as it is not a day old. An evening counts as well as a duty. */
    data class Outcome(val person: EntityId, val title: String, val state: String, val good: Int, val text: String, val said: String?, val hour: Long, val leisure: Leisure? = null, val evening: Boolean = false)
    fun outcome(w: WorldState): Outcome? {
        val date = w.servicePlan.dates.filter { !it.state.open && it.state != ServiceDateState.CANCELLED && w.hour - it.end < 24 && it.report != null && it.id != w.servicePlan.firstDay?.takeIf { d -> d.step != FirstDayStep.CLOSED }?.dateId }.maxByOrNull { it.end }
        val moment = w.home.moments.lastOrNull { w.hour - it.hour < 24 }
        return if (moment != null && (date == null || moment.hour >= date.end)) Outcome(moment.personId, moment.activity?.label ?: "Gemeinsame Zeit", moment.mood.label, if (moment.mood == MomentMood.MISSED) 2 else if (moment.mood == MomentMood.PLAIN) 1 else 0, moment.note, null, moment.hour, moment.activity, true)
        else date?.let { Outcome(it.personId, it.kind.label + (it.focus?.let { f -> " · ${f.label}" } ?: ""), it.state.label, when (it.state) { ServiceDateState.SUCCESS -> 0; ServiceDateState.PARTIAL -> 1; else -> 2 }, it.report.orEmpty(), it.reaction, it.end) }
    }
}

/** What still lies between the player and the next step of the own career. */
object Milestones {
    fun missing(w: WorldState): String? {
        val (membership, rank) = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { m -> w.ranksById[m.rankId]?.let { m to it } }.maxByOrNull { it.second.level } ?: return null
        val next = w.ranks.firstOrNull { it.track == rank.track && it.level == rank.level + 1 } ?: return null
        val days = (next.serviceHours - (w.hour - membership.joinedHour) + 23) / 24
        val open = listOfNotNull(days.takeIf { it > 0 }?.let { if (it == 1L) "ein Tag Dienstzeit" else "$it Tage Dienstzeit" }, (next.experience - w.player.condition.experience).takeIf { it > 0 }?.let { "$it Erfahrung" })
        return if (open.isEmpty()) "Für ${next.name} fehlt dir nur noch die Entscheidung der Dienststelle." else "Bis ${next.name} fehlen noch ${open.joinToString(" und ")}."
    }
}

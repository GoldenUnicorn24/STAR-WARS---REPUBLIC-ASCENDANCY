package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/** What people can say about the committee. Members speak for themselves, everybody else knows what is public. */
internal object CouncilTalk {
    fun answer(w: WorldState, p: Person): ChatDesk.Answer {
        val c = w.council; val near = ChatDesk.familiar(w, p.id); fun you(a: String, b: String) = if (near) a else b
        if (c.members.isEmpty()) return ChatDesk.Answer("Der Ausschuss ist zurzeit nicht besetzt.")
        val member = c.members.find { it.personId == p.id }
        val mine = c.motions.lastOrNull { it.open && (it.petition || it.sponsorId == w.playerId) } ?: c.motions.lastOrNull { it.step == MotionStep.PREPARING }
        val treaty = c.treaties.lastOrNull { it.open }
        fun name(m: Motion) = "${m.kind.label} für ${w.system(m.placeId).name}"
        val text = when {
            mine != null && mine.step == MotionStep.PREPARING && member != null -> CouncilDesk.stance(w, mine, member).let { s -> "${name(mine)}: " + when (s.ballot) { Ballot.YES -> "Ich bin dafür"; Ballot.NO -> "Ich bin dagegen"; Ballot.ABSTAIN -> "Ich bin noch unentschieden" } + (s.reasons.firstOrNull { it.points > 0 == (s.score > 0) }?.let { ". Der Grund: ${it.text}." } ?: ".") + " Abgestimmt wird ${ChatDesk.moment(w, mine.voteHour)}." }
            mine != null && mine.step == MotionStep.PREPARING -> "Über ${name(mine)} wird ${ChatDesk.moment(w, mine.voteHour)} abgestimmt. Wie es ausgeht, weiß heute niemand."
            mine != null && mine.step == MotionStep.RUNNING -> "${name(mine)} ist beschlossen. ${w.peopleById[mine.executorId]?.name ?: "Die Verwaltung"} setzt es um, fertig ${ChatDesk.moment(w, mine.dueHour ?: w.hour)}."
            treaty != null -> "${treaty.kind.label} mit ${w.factions.first { it.id == treaty.partnerId }.name}: ${treaty.step.label}." + (treaty.untilHour?.let { " Es läuft bis ${ChatDesk.moment(w, it).removePrefix("am ")}." } ?: "")
            else -> c.motions.lastOrNull { it.votes.isNotEmpty() }?.let { "Zuletzt ging es um ${name(it)}: ${it.end?.label?.lowercase() ?: "beschlossen"} mit ${it.yes()} zu ${it.no()} Stimmen. Gerade liegt nichts vor." } ?: "Zurzeit liegt dort kein Antrag vor. ${you("Du kannst", "Sie können")} einen einbringen."
        }
        val seat = if (c.seat != CouncilSeat.NONE && member != null) " Wir sehen uns ja dort." else ""
        return ChatDesk.Answer(text + seat)
    }
}

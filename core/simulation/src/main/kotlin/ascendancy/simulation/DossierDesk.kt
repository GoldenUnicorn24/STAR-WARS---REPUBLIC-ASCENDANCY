package ascendancy.simulation

import ascendancy.model.*

/** The folder on the desk: what is agreed, what runs, who is missing, what waits for a word. Only lines that apply to the player's own role, all of them read. */
object DossierDesk {
    enum class Kind { DUTY, DATE, MEETING, STAFF_TASK, SEQUENCE, OPERATION, CHAIN, PROJECT, YARD, SCHOOL, PERSON, SHIP, REPORT, WORK, OFFICE }
    class Line(val kind: Kind, val title: String, val note: String, val state: String? = null, val id: EntityId? = null, val urgent: Boolean = false)
    class Folder(val dates: List<Line>, val clashes: List<String>, val waiting: List<Line>, val running: List<Line>, val orders: List<Line>, val missing: List<Line>, val report: Line?, val free: Int)

    fun of(w: WorldState): Folder {
        val me = w.playerId; val end = (w.hour / 24 + 3) * 24
        fun name(id: EntityId) = w.peopleById[id]?.name ?: "Jemand"
        fun left(until: Long) = "noch ${ServiceWords.hours(until - w.hour)}"
        val dates = (w.servicePlan.open.filter { it.end > w.hour && it.hour < end }.map { it.hour to Line(Kind.DATE, "${it.kind.label} mit ${name(it.personId)}", "${ChatDesk.moment(w, it.hour).replaceFirstChar(Char::uppercase)}, ${w.system(it.systemId).name}", if (it.hour <= w.hour) "läuft" else null, it.personId) } +
            w.rendezvous.filter { it.hour in w.hour until end }.map { it.hour to Line(Kind.MEETING, "${it.what.replaceFirstChar(Char::uppercase)} mit ${name(it.personId)}", "${ChatDesk.moment(w, it.hour).replaceFirstChar(Char::uppercase)}, privat, ${w.system(it.systemId).name}", null, it.personId) }).sortedBy { it.first }.map { it.second }
        val waiting = buildList {
            RegionDesk.current(w)?.takeIf { it.asks }?.let { add(Line(Kind.CHAIN, RegionDesk.title(w, it), RegionDesk.stageTitle(w, it), left(it.untilHour), it.id, true)) }
            w.legacy.sequences.filter { it.state == SequenceState.HALTED }.forEach { add(Line(Kind.SEQUENCE, it.name, it.reason, "Entscheiden", it.id, true)) }
            w.staffTasks.filter { it.question != null || it.phase == StaffPhase.DEBRIEF }.forEach { add(Line(Kind.STAFF_TASK, "${it.kind.label} ${w.system(it.targetId).name}", it.question?.text ?: "${name(it.leaderId)} möchte berichten.", if (it.question != null) "Entscheiden" else "Besprechen", it.id, true)) }
            w.jointOperations.filter { it.open && it.question != null && it.commanderId == me }.forEach { add(Line(Kind.OPERATION, it.name, it.question.orEmpty(), "Entscheiden", it.id, true)) }
        }
        val running = buildList {
            w.service.active?.takeIf { it.phase != DutyPhase.OFFER && !it.phase.terminal }?.let { d -> add(Line(Kind.DUTY, d.title, w.system(d.system).name + if (d.steps.isEmpty()) "" else " · Schritt ${(d.done + 1).coerceAtMost(d.steps.size)} von ${d.steps.size}", d.deadline?.let(::left))) }
            w.staffTasks.filter { it.running && it.question == null }.forEach { add(Line(Kind.STAFF_TASK, "${it.kind.label} ${w.system(it.targetId).name}", "${w.fleetsById[it.fleetId]?.name} unter ${if (it.leaderId == me) "dir" else name(it.leaderId)}", it.phase.label, it.id)) }
            w.legacy.sequences.filter { it.state == SequenceState.WAITING || it.state == SequenceState.RUNNING }.forEach { add(Line(Kind.SEQUENCE, it.name, "Schritt ${it.index + 1} von ${it.stages.size}", if (it.state == SequenceState.WAITING && it.startHour > w.hour) "ab ${ChatDesk.moment(w, it.startHour)}" else it.state.label, it.id)) }
            w.jointOperations.filter { it.open && it.question == null && it.commanderId == me }.forEach { add(Line(Kind.OPERATION, it.name, w.system(it.target).name, null, it.id)) }
            RegionDesk.current(w)?.takeIf { !it.asks }?.let { add(Line(Kind.CHAIN, RegionDesk.title(w, it), RegionDesk.running(w, it).orEmpty(), it.dueHour?.let(::left) ?: "Verband im Einsatz", it.id)) }
            w.legacy.portfolio?.projects?.filter { it.good == null }?.forEach { add(Line(Kind.PROJECT, "${it.kind.label}: ${w.system(it.placeId).name}", "Dein Ressort", left(it.readyHour))) }
        }
        val orders = buildList {
            w.shipyards.filter { y -> w.canCommission(me, y) }.forEach { y -> val jobs = w.orders.filter { it.shipyardId == y.id && w.attended(it) }; if (jobs.isNotEmpty()) { val next = jobs.filter { it.status == OrderStatus.ACTIVE }.minOfOrNull { it.readyHour }
                add(Line(Kind.YARD, y.name, "${jobs.size} ${if (jobs.size == 1) "Auftrag" else "Aufträge"}, ${y.slots} ${if (y.slots == 1) "Dock" else "Docks"}", next?.let { "nächster in ${ServiceWords.hours(it - w.hour)}" }, y.id)) } }
            w.facilities.filter { w.canTrainAt(me, it) }.forEach { f -> val jobs = w.trainingOrders.filter { it.facilityId == f.id }; if (jobs.isNotEmpty()) add(Line(Kind.SCHOOL, f.name, "${jobs.size} ${if (jobs.size == 1) "Lehrgang" else "Lehrgänge"}", jobs.filter { it.status == OrderStatus.ACTIVE }.minOfOrNull { it.readyHour }?.let { "nächster in ${ServiceWords.hours(it - w.hour)}" }, f.id)) }
            w.legacy.works.filter { it.state == WorkState.BUILDING }.forEach { add(Line(Kind.WORK, "${it.kind.label}: ${w.system(it.systemId).name}", "Ausbau", left(it.readyHour), it.systemId)) }
        }
        val missing = buildList {
            StaffDesk.staff(w).filter { it.id in w.captivity || it.condition.health < 50 || it.condition.stress >= 75 }.forEach { add(Line(Kind.PERSON, it.name, StaffDesk.duty(w, it.id).text, null, it.id)) }
            StaffDesk.fleets(w).flatMap { w.shipsByFleet[it.id].orEmpty() }.filter { w.inRepair(it) || !it.canJump }.forEach { s -> add(Line(Kind.SHIP, s.name, if (w.inRepair(s)) "in der Werft" else "kann nicht springen", w.orders.firstOrNull { it.repairOf == s.id && it.status == OrderStatus.ACTIVE }?.let { left(it.readyHour) }, s.id)) }
        }
        val fleets = StaffDesk.fleets(w).map { it.id }.toSet()
        val report = w.battleReports.lastOrNull { r -> r.led || (r.attackerFleetIds + r.defenderFleetIds).any { it in fleets } }?.let { Line(Kind.REPORT, "Gefecht über ${w.system(it.systemId).name}", it.summary, "${ChatDesk.date(it.endHour)}", it.id) }
        val today = (w.hour / 24 + 1) * 24
        val busy = w.servicePlan.open.filter { it.end > w.hour && it.hour < today }.sumOf { (minOf(it.end, today) - maxOf(it.hour, w.hour)).toInt() } + w.rendezvous.count { it.hour in w.hour until today } * 3
        return Folder(dates, clashes(w), waiting, running, orders, missing, report, ((today - w.hour).toInt() - busy).coerceAtLeast(0))
    }

    /** Two things at the same hour, or a date the player cannot reach in time. */
    fun clashes(w: WorldState): List<String> = buildList {
        val slots = (w.servicePlan.open.filter { it.end > w.hour }.map { Triple(it.hour, it.end, "${it.kind.label} mit ${w.peopleById[it.personId]?.name}") } + w.rendezvous.filter { it.hour >= w.hour }.map { Triple(it.hour, it.hour + 3, "${it.what} mit ${w.peopleById[it.personId]?.name}") }).sortedBy { it.first }
        slots.zipWithNext { a, b -> if (b.first < a.second) add("${ChatDesk.moment(w, b.first).replaceFirstChar(Char::uppercase)} überschneiden sich: ${a.third} und ${b.third}.") }
        w.journeys.find { it.personId == w.playerId }?.let { j -> (w.servicePlan.open.map { it.hour to it.kind.label } + w.rendezvous.map { it.hour to it.what }).filter { it.first in w.hour until j.arrivalHour }.forEach { add("${it.second} fällt in deine Reise.") } }
        for (s in w.legacy.sequences.filter { it.state == SequenceState.WAITING && it.startHour > w.hour }) SequenceDesk.conflicts(w.legacy { copy(sequences = sequences.filterNot { it.id == s.id }) }, s.fleetId, s.leaderId, s.startHour).firstOrNull()?.let { add("„${s.name}“: $it") }
    }
}

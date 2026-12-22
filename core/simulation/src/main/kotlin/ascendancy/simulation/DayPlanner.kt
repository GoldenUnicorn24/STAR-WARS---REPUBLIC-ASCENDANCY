package ascendancy.simulation

import ascendancy.model.*

/**
 * The calendar: what is already fixed for the coming hours, read from the systems it belongs to. Nothing is stored here and nothing appears twice.
 * Only shared duty and private appointments can be moved here. Everything else leads to its own file.
 */
object DayPlanner {
    enum class Source(val label: String) {
        SERVICE("Dienst"), PRIVATE("Privat"), DUTY("Auftrag"), TRAVEL("Reise"), FLEET("Flotte"), YARD("Werft"), SCHOOL("Ausbildung"), GROUND("Bodentruppen"), COUNCIL("Politik"), TALE("Geschichte"), OPERATION("Operation"), MISSION("Einsatz"), STAFF("Stab"),
    }

    /** [subject] is the file behind the entry: person, chat, fleet, yard, facility or operation, as [source] says. */
    data class Entry(val hour: Long, val end: Long?, val title: String, val note: String, val source: Source, val subject: EntityId?, val date: EntityId? = null, val state: String? = null)

    fun entries(w: WorldState, hours: Long = 24): List<Entry> {
        val until = w.hour + hours
        val own = w.fleets.filter { w.attended(it) }
        fun place(id: EntityId?) = w.systemsById[id]?.name.orEmpty()
        return buildList {
            for (d in w.servicePlan.open) add(Entry(d.hour, d.end, d.kind.label + (d.focus?.let { " · ${it.label}" } ?: ServiceDesk.unitName(w, d.unitId)?.let { " · $it" }).orEmpty(),
                "${w.peopleById[d.personId]?.name.orEmpty()} · ${place(d.systemId)}", Source.SERVICE, d.personId, d.id, if (w.hour >= d.hour) "Läuft" else d.state.label))
            for (d in w.rendezvous) add(Entry(d.hour, null, d.what.replaceFirstChar { it.uppercase() }, "${w.peopleById[d.personId]?.name.orEmpty()} · ${place(d.systemId)}", Source.PRIVATE, d.chatId, d.id))
            w.service.active?.takeIf { !it.phase.terminal }?.let { d ->
                d.ready?.takeIf { it > w.hour }?.let { add(Entry(it, null, d.title, "Auftragsschritt fertig · ${place(d.system)}", Source.DUTY, d.organization)) }
                d.deadline?.let { add(Entry(it, null, d.title, "Frist des Auftrags · ${place(d.system)}", Source.DUTY, d.organization, state = "Frist")) }
            }
            w.journeys.find { it.personId == w.playerId }?.let { add(Entry(it.arrivalHour, null, "Ankunft auf ${place(it.legs.last())}", "Deine Reise", Source.TRAVEL, it.legs.last())) }
            for (f in own) f.voyage?.let { add(Entry(it.arrivalHour, null, "${f.name} erreicht ${place(it.legs.last())}", "Flugbefehl", Source.FLEET, f.id)) }
            for (o in w.orders) if (o.status == OrderStatus.ACTIVE && w.attended(o) && w.yardsById[o.shipyardId]?.let { w.canCommission(w.playerId, it) } == true)
                add(Entry(o.readyHour, null, (o.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: o.repairOf?.let { id -> w.ships.find { it.id == id }?.name } ?: w.hull(o.hullId).name),
                    (if (o.repairOf != null) "Reparatur fertig" else "Fertigstellung") + " · ${place(w.yardsById[o.shipyardId]?.systemId)}", Source.YARD, o.shipyardId))
            for (o in w.trainingOrders) if (o.status == OrderStatus.ACTIVE && w.autonomous(w.formationsById[o.targetFormationId]?.organizationId) == null && w.facilitiesById[o.facilityId]?.let { w.canTrainAt(w.playerId, it) } == true)
                add(Entry(o.readyHour, null, GroundUnitCatalog.specs[o.unitTypeId]?.name ?: "Truppenausbildung", "Ausbildung fertig · ${place(w.facilitiesById[o.facilityId]?.systemId)}", Source.SCHOOL, o.facilityId))
            for (m in w.scheduledHoloMissions) add(Entry(m.hour, null, "${m.mission.label} · ${place(m.systemId)}", "Vorgemerkter Einsatz · ${w.fleetsById[m.fleetId]?.name.orEmpty()}", Source.MISSION, m.fleetId))
            for (t in w.staffTasks) if (t.running && t.outcome == null) t.untilHour?.let { add(Entry(it, null, "${t.kind.label} · ${place(t.targetId)}", "${if (t.phase == StaffPhase.PREPARING) "Aufbruch" else "Abschluss"} · ${w.peopleById[t.leaderId]?.name.orEmpty()}", Source.STAFF, t.id)) }
            for (o in w.groundOperations) if (GroundEngine.concerns(w, o)) add(Entry(o.nextPhaseHour, null, "${o.goal.label} · ${place(o.systemId)}", "Nächste Phase am Boden", Source.GROUND, o.id))
            for (m in w.council.motions) if (m.step == MotionStep.PREPARING && (m.petition || m.sponsorId == w.playerId || CouncilDesk.voice(w))) add(Entry(m.voteHour, null, "Abstimmung: ${m.kind.label}", "Ausschuss · ${place(m.placeId)}", Source.COUNCIL, m.id, state = if (CouncilDesk.voice(w) && m.ballot == null) "Stimme fehlt" else null))
            for (t in w.tales) if (t.open && t.asks) add(Entry(t.untilHour, null, TaleDesk.page(w, t).title, "Deine Antwort fehlt noch · ${t.kind.label}", Source.TALE, t.id, state = "Frist"))
            for (o in w.jointOperations) if (o.open && o.commanderId == w.playerId) o.goalHour?.let { add(Entry(it + JointOperation.HOLD, null, o.name, "Abschluss der Operation", Source.OPERATION, o.id)) }
        }.filter { (it.end ?: it.hour) > w.hour && it.hour <= until }.sortedWith(compareBy<Entry> { it.hour }.thenBy { it.source.ordinal }.thenBy { it.title })
    }

    data class Balance(val events: List<DayReview.Entry>, val dates: List<ServiceDate>) { val quiet get() = events.isEmpty() && dates.isEmpty() }

    /** What really happened since the morning of the current day. Finished duty is listed once, not again as an event. */
    fun balance(w: WorldState): Balance {
        val today = w.hour / GalacticCalendar.DAY * GalacticCalendar.DAY
        val dates = w.servicePlan.dates.filter { !it.state.open && it.state != ServiceDateState.CANCELLED && it.end >= today && it.hour <= w.hour }.sortedBy { it.hour }
        val told = dates.map { it.id }.toSet()
        return Balance(DayReview.of(w, (w.hour - today + 1).toInt(), 6).filter { it.event.triggerId !in told }, dates)
    }
}

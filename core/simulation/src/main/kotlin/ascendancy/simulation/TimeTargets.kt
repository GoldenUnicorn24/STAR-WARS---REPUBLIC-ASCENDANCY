package ascendancy.simulation

import ascendancy.model.*

/**
 * Where the clock can be taken in one step. A target is the hour of something that is already under way, never a promise: the jump ends
 * earlier when a crisis, enemy contact, an encounter or a finished stage needs the player.
 */
object TimeTargets {
    enum class Kind { BATTLE, ARRIVAL, COMPLETION, DUTY, EVENT, DAY }
    data class Target(val kind: Kind, val label: String, val detail: String, val hour: Long)

    private const val FARTHEST = 60 * GalacticCalendar.DAY

    fun of(w: WorldState): List<Target> {
        if (w.tactical != null) return emptyList()
        val fleets = w.fleets.filter { w.attended(it) }
        // A battle of the own ships is decided first. Only its next phase can be reached.
        fleets.firstNotNullOfOrNull { w.activeBattleForFleet(it.id) }?.let { return listOf(Target(Kind.BATTLE, "Bis zur nächsten Gefechtsphase", "Raumgefecht über ${w.system(it.systemId).name}", maxOf(it.nextPhaseHour, w.hour + 1))) }
        val arrival = (fleets.mapNotNull { f -> f.voyage?.let { Target(Kind.ARRIVAL, "Bis zur Ankunft", "${f.name} · ${w.system(it.legs.last()).name}", it.arrivalHour) } } +
            w.journeys.filter { it.personId == w.playerId }.map { Target(Kind.ARRIVAL, "Bis zur Ankunft", "Deine Reise nach ${w.system(it.legs.last()).name}", it.arrivalHour) })
            .filter { it.hour > w.hour }.minByOrNull { it.hour }
        val completion = (w.orders.filter { it.status == OrderStatus.ACTIVE && w.attended(it) && w.yardsById[it.shipyardId]?.let { y -> w.canCommission(w.playerId, y) } == true }
            .map { Target(Kind.COMPLETION, if (it.repairOf != null) "Bis Reparatur fertig" else "Bis Fertigstellung", name(w, it), it.readyHour) } +
            w.trainingOrders.filter { it.status == OrderStatus.ACTIVE && w.autonomous(w.formationsById[it.targetFormationId]?.organizationId) == null && w.facilitiesById[it.facilityId]?.let { f -> w.canTrainAt(w.playerId, f) } == true }
                .map { Target(Kind.COMPLETION, "Bis Ausbildung fertig", GroundUnitCatalog.specs[it.unitTypeId]?.name ?: "Ausbildung", it.readyHour) })
            .filter { it.hour > w.hour }.minByOrNull { it.hour }
        val duty = w.service.active?.takeIf { !it.phase.terminal }?.let { d -> d.ready?.let { Target(Kind.DUTY, "Bis Auftragsschritt fertig", d.title, it) } }?.takeIf { it.hour > w.hour }
        val offer = w.service.takeIf { it.active == null && it.available > w.hour }?.let { Target(Kind.DUTY, "Bis zum nächsten Dienstangebot", "Dienststelle", it.available) }
        val landing = w.groundOperations.filter { op -> op.attackerFormationIds.any { id -> w.formationsById[id]?.let { w.canCommandGround(w.playerId, it) && w.autonomous(it.organizationId) == null } == true } }
            .map { Target(Kind.EVENT, "Bis zur nächsten Bodenphase", w.system(it.systemId).name, it.nextPhaseHour) }.filter { it.hour > w.hour }.minByOrNull { it.hour }
        val date = w.rendezvous.filter { it.hour > w.hour }.minByOrNull { it.hour }?.let { Target(Kind.EVENT, "Bis zur Verabredung", "${w.peopleById[it.personId]?.name ?: "Treffen"} · ${w.system(it.systemId).name}", it.hour) }
        val service = w.servicePlan.open.filter { it.end > w.hour }.minByOrNull { it.end }?.let { Target(Kind.EVENT, if (w.hour >= it.hour) "Bis zum Ende des Dienstes" else "Gemeinsamen Dienst antreten", "${it.kind.label} · ${w.peopleById[it.personId]?.name.orEmpty()}", it.end) }
        val held = w.jointOperations.filter { it.open && it.commanderId == w.playerId && it.goalHour != null && it.phase != OperationPhase.RETURN }
            .map { Target(Kind.EVENT, "Bis zum Abschluss der Operation", it.name, it.goalHour!! + JointOperation.HOLD) }.filter { it.hour > w.hour }.minByOrNull { it.hour }
        val staff = w.staffTasks.filter { it.running && it.question == null }.mapNotNull { t -> t.untilHour?.takeIf { it > w.hour }?.let { Target(Kind.EVENT, if (t.phase == StaffPhase.PREPARING) "Bis zum Aufbruch" else "Bis zum Abschluss", "${t.kind.label} · ${w.system(t.targetId).name}", it) } }.minByOrNull { it.hour }
        val vote = w.council.motions.filter { it.open && (it.petition || it.sponsorId == w.playerId) }.mapNotNull { m -> (if (m.step == MotionStep.PREPARING) m.voteHour else m.dueHour?.takeIf { m.step == MotionStep.RUNNING })?.takeIf { it > w.hour }?.let { Target(Kind.EVENT, if (m.step == MotionStep.PREPARING) "Bis zur Abstimmung" else "Bis zur Umsetzung", "${m.kind.label} · ${w.system(m.placeId).name}", it) } }.minByOrNull { it.hour }
        val known = listOfNotNull(arrival, completion, duty, offer, landing, date, service, held, staff, vote).sortedBy { it.hour }
        if (known.isEmpty()) return listOf(Target(Kind.DAY, "Einen Tag weiter", if (w.responsibilities(w.playerId).any { it.military }) "Bis zur nächsten Zuteilung" else "Bis morgen", Finance.nextAllocation(w)))
        return known.filter { it.hour - w.hour <= FARTHEST }
    }

    /** The nearest thing that is under way. */
    fun next(w: WorldState): Target? = of(w).firstOrNull()

    private fun name(w: WorldState, order: BuildOrder) = order.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: order.repairOf?.let { id -> w.ships.find { it.id == id }?.name } ?: w.hull(order.hullId).name
}

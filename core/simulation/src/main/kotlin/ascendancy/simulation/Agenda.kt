package ascendancy.simulation

import ascendancy.model.*

/** What asks for the player's attention, most pressing first. The first entry is the one task Today puts forward. */
object Agenda {
    enum class Matter { BATTLE, GROUND, CAPTIVITY, JOURNEY, FIRST_DAY, DUTY, ENCOUNTER, AFFAIR, TALE, COUNCIL, COMMISSION, OFFER, SITUATION }

    fun of(world: WorldState): List<Matter> {
        val duty = DutyDesk.current(world)
        return listOfNotNull(
            Matter.BATTLE.takeIf { world.tactical != null },
            Matter.GROUND.takeIf { ground(world) != null },
            Matter.CAPTIVITY.takeIf { world.playerId in world.captivity },
            Matter.JOURNEY.takeIf { world.travelling(world.playerId) && world.journeys.any { it.personId == world.playerId } },
            Matter.FIRST_DAY.takeIf { world.servicePlan.firstDay?.let { it.step != FirstDayStep.CLOSED && it.personId in world.peopleById } == true && world.playerId !in world.captivity },
            Matter.DUTY.takeIf { duty != null && duty.phase != DutyPhase.OFFER },
            Matter.ENCOUNTER.takeIf { EncounterDesk.open(world) != null },
            Matter.AFFAIR.takeIf { AffairDesk.waiting(world) != null },
            Matter.TALE.takeIf { TaleDesk.waiting(world) != null },
            Matter.COUNCIL.takeIf { CouncilDesk.waiting(world) != null },
            Matter.COMMISSION.takeIf { CommissionBoard.offer(world)?.reason == null && CommissionBoard.offer(world) != null },
            Matter.OFFER.takeIf { duty?.phase == DutyPhase.OFFER },
            Matter.SITUATION,
        )
    }
}

/** The battle on the ground that waits for the player: the one being led, or an attack on troops under the player's command. */
fun Agenda.ground(world: WorldState): GroundOperation? = world.ground?.let { s -> world.groundOperations.find { it.id == s.operationId } }
    ?: world.groundOperations.firstOrNull { it.rules >= GroundOperation.MAP && GroundBattle.side(world, it, world.playerId) == false && GroundEngine.concerns(world, it) }

/**
 * The areas of a command and what the player may do in each. Everything is read from the real offices and mandates:
 * an area without authority says which one is missing instead of offering a button that would be refused.
 */
object CommandDesk {
    enum class Area(val label: String) {
        ORDER("Ordensdienst"), FLEETS("Flotten"), GROUND("Bodenkräfte"), YARDS("Schiffbau"), SQUADRONS("Staffeln"), TRAINING("Ausbildung"),
        PERSONNEL("Personal"), SUPPLY("Logistik"), BUDGET("Budget"), OPERATIONS("Operationen"), BATTLES("Gefechte"),
    }

    /** [missing] explains why nothing can be ordered here. [subject] is the only unit, when there is exactly one. */
    data class Entry(val area: Area, val summary: String, val missing: String? = null, val subject: EntityId? = null, val urgent: Boolean = false)

    fun entries(w: WorldState, person: EntityId = w.playerId): List<Entry> {
        val duties = w.responsibilities(person)
        val fleets = duties.flatMap { it.fleets }.distinctBy { it.id }
        val troops = duties.flatMap { it.formations }.distinctBy { it.id }
        val yards = duties.flatMap { it.yards }.distinctBy { it.id }
        val schools = duties.flatMap { it.facilities }.distinctBy { it.id }
        val ships = fleets.flatMap { w.shipsByFleet[it.id].orEmpty() }
        val wings = ships.map { it.id }.toSet().let { own -> w.squadrons.filter { it.carrierShipId in own } }
        val staff = w.organizations.filter { w.hasAuthority(person, it.id, Permission.APPOINT) || w.hasAuthority(person, it.id, Permission.RECOMMEND) }
        val vacant = w.positions.count { p -> p.id !in w.appointmentsByPosition && staff.any { it.id == p.organizationId } }
        val requests = w.applications.count { a -> w.positionsById[a.positionId]?.let { w.hasAuthority(person, it.organizationId, Permission.APPOINT) } == true }
        val battles = w.battles.count { b -> fleets.any { w.activeBattleForFleet(it.id)?.id == b.id } } + troops.count { w.activeGroundOpFor(it.id) != null }
        val missions = w.missions.count { m -> m.status == MissionStatus.ACTIVE && fleets.any { it.id == m.fleetId } }
        val low = ships.minOfOrNull { it.systems.supply }
        val limits = duties.filter { it.yards.isNotEmpty() || it.facilities.isNotEmpty() }.map { Finance.limit(w, it.post) }
        val jedi = w.membershipsByPerson[person].orEmpty().find { it.organizationId == JointCommand.jediOrder }
        fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"
        fun entry(area: Area, open: Boolean, summary: String, missing: String, subject: EntityId? = null, urgent: Boolean = false) =
            if (open) Entry(area, summary, subject = subject, urgent = urgent) else Entry(area, "Kein Mandat", missing)
        return listOfNotNull(
            jedi?.let { Entry(Area.ORDER, w.ranksById[it.rankId]?.name ?: "Mitglied", subject = JointCommand.jediOrder) },
            entry(Area.FLEETS, fleets.isNotEmpty(), count(fleets.size, "Verband", "Verbände") + fleets.count { it.voyage != null }.let { if (it > 0) " · $it unterwegs" else "" },
                "Flugbefehle setzen ein Flottenkommando oder eine Vollmacht voraus.", fleets.singleOrNull()?.id),
            entry(Area.GROUND, troops.isNotEmpty(), count(troops.size, "Verband", "Verbände"), "Bodentruppen führt nur, wem ein Verband unterstellt ist.", troops.singleOrNull()?.id),
            entry(Area.YARDS, yards.isNotEmpty(), yards.sumOf { (it.slots - w.activeOrdersAt(it.id).size).coerceAtLeast(0) }.let { if (it == 0) "ausgelastet" else count(it, "Platz frei", "Plätze frei") },
                "Bauaufträge darf nur ein Amt mit Werftfreigabe erteilen.", yards.singleOrNull()?.id),
            entry(Area.SQUADRONS, wings.isNotEmpty(), count(wings.size, "Staffel an Bord", "Staffeln an Bord"),
                if (fleets.isEmpty()) "Staffeln gehören zu Trägerschiffen eines Verbands." else "Deine Schiffe tragen derzeit keine Staffeln."),
            entry(Area.TRAINING, schools.isNotEmpty(), count(schools.size, "Anlage", "Anlagen"), "Ausbildungsaufträge setzen ein Amt mit Ausbildungsfreigabe voraus.", schools.singleOrNull()?.id),
            entry(Area.PERSONNEL, staff.isNotEmpty(), if (requests > 0) count(requests, "Antrag", "Anträge") else "$vacant offene Stellen",
                "Über Stellen entscheiden die Leitungen der Organisationen.", urgent = requests > 0),
            entry(Area.SUPPLY, ships.isNotEmpty(), "Vorrat ab ${low ?: 0} %", "Versorgt werden nur Schiffe deines Kommandos.", urgent = (low ?: 100) < 40),
            entry(Area.BUDGET, limits.isNotEmpty(), if (limits.any { it == null }) "ohne eigene Grenze" else "bis ${(limits.filterNotNull().maxOrNull() ?: 0) / 1000} Tsd. je Auftrag",
                "Dein Amt bewilligt keine Ausgaben. Das Dienstkonto kannst du einsehen."),
            entry(Area.OPERATIONS, fleets.isNotEmpty(), if (missions == 0) "keine laufend" else "$missions laufend", "Einsätze gibt ein Flottenkommando in Auftrag."),
            Entry(Area.BATTLES, if (battles > 0) "$battles im Gang" else count(w.battleReports.size + w.groundReports.size, "Bericht", "Berichte"), urgent = battles > 0),
        )
    }
}

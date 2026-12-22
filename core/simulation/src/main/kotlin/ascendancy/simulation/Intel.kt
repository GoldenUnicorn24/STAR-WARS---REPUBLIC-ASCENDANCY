package ascendancy.simulation

import ascendancy.model.*

/** What is known about a system, from whom and how old it is. Own and visited places are known exactly, everything else only roughly. */
object Intel {
    enum class Source(val label: String) { OWN("Eigene Verwaltung"), PRESENT("Eigene Kräfte vor Ort"), VISIT("Dein letzter Aufenthalt"), REPORTS("Handelsberichte"), ENEMY("Vermutung des Nachrichtendienstes") }
    data class Known(val source: Source, val hour: Long, val exact: Boolean)

    private const val WEEK = 168L

    fun of(w: WorldState, system: EntityId): Known { val s = w.system(system)
        return when {
            s.controllerId == w.player.factionId -> Known(Source.OWN, w.hour / 24 * 24, true)
            w.fleets.any { it.factionId == w.player.factionId && it.systemId == system && it.voyage == null && !w.shipsByFleet[it.id].isNullOrEmpty() } || w.player.locationId == system && !w.travelling(w.playerId) -> Known(Source.PRESENT, w.hour, true)
            w.visited[system]?.let { w.hour - it < 30 * 24 } == true -> Known(Source.VISIT, w.visited.getValue(system), false)
            MilitaryRules.isHostileFaction(w, w.player.factionId, s.controllerId) -> Known(Source.ENEMY, w.hour / WEEK * WEEK, false)
            else -> Known(Source.REPORTS, w.hour / WEEK * WEEK, false)
        } }

    /** A percentage as it is known: exact, or rounded to tens with a word that says so. */
    fun percent(w: WorldState, system: EntityId, value: Int, short: Boolean = false): String = if (of(w, system).exact) "$value %" else (if (short) "≈ " else "etwa ") + "${((value + 5) / 10 * 10).coerceAtMost(100)} %"
}

sealed interface RouteOrder : Order {
    /** Without [fleet] the own journey. */
    data class TurnBack(override val id: EntityId, override val actor: EntityId, val fleet: EntityId? = null) : RouteOrder
}

/** A flight that is under way can be given up. The way back takes as long as the way so far, and what was paid is gone. */
object RouteDesk {
    fun check(w: WorldState, fleet: EntityId?): String? {
        if (w.playerId in w.captivity) return "Du bist in Gefangenschaft."
        if (fleet == null) return if (w.journeys.none { it.personId == w.playerId }) "Du bist nicht unterwegs." else if (w.journeys.first { it.personId == w.playerId }.let { back(it.legs) }) "Du kehrst bereits um." else null
        val f = w.fleetsById[fleet] ?: return "Diesen Verband gibt es nicht mehr."; val v = f.voyage
        return when {
            v == null -> "Der Verband ist nicht unterwegs."
            !w.canCommand(w.playerId, f) -> "Dir fehlt das Kommando über diesen Verband."
            back(v.legs) -> "Der Verband kehrt bereits um."
            w.staffTaskOf(f.id) != null -> "Der Verband fliegt für einen Stabsauftrag. Brich zuerst den Auftrag ab."
            w.missions.any { it.fleetId == f.id && it.status == MissionStatus.ACTIVE } || w.jointOperations.any { it.open && f.id in it.fleets } || w.commands.any { it.campaign?.fleets?.contains(f.id) == true } -> "Der Verband ist an einen Einsatz gebunden. Brich zuerst den Einsatz ab."
            else -> null
        }
    }
    /** There and back again: the sign of a flight that was given up. */
    fun back(legs: List<EntityId>) = legs.size == 3 && legs.first() == legs.last()

    internal fun handle(w: WorldState, order: RouteOrder.TurnBack): OrderResult {
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (check(w, order.fleet) != null) return OrderResult.Refused(if (order.fleet != null && w.fleetsById[order.fleet]?.let { w.canCommand(w.playerId, it) } == false) Rejection.AUTHORITY else Rejection.COMMITTED)
        if (order.fleet == null) {
            val j = w.journeys.first { it.personId == w.playerId }; val gone = w.hour - j.departureHour
            val next = w.copy(journeys = if (gone <= 0) w.journeys - j else w.journeys.map { if (it.id == j.id) it.copy(legs = listOf(j.legs[0], j.legs[1], j.legs[0]), departureHour = w.hour, arrivalHour = w.hour + gone) else it })
            return OrderResult.Applied(next.recordEvent(EventKind.PERSONNEL_RECORD, order.id, "Reise", "Du kehrst nach ${w.system(j.legs[0]).name} um", setOf(w.playerId), systemId = j.legs[0]))
        }
        val f = w.fleet(order.fleet); val v = f.voyage!!; val gone = w.hour - v.departureHour
        val turned = if (gone <= 0) null else v.copy(legs = listOf(v.legs[0], v.legs[1], v.legs[0]), departureHour = w.hour, arrivalHour = w.hour + gone)
        return OrderResult.Applied(w.copy(fleets = w.fleets.map { if (it.id == f.id) it.copy(voyage = turned) else it })
            .recordEvent(EventKind.FLEET_MOVEMENT, order.id, "Kursänderung", "${f.name} kehrt nach ${w.system(v.legs[0]).name} um", setOf(w.playerId), setOfNotNull(f.organizationId), v.legs[0]))
    }
}

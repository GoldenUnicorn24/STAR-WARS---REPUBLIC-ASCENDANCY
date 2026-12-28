package ascendancy.simulation

import ascendancy.model.*

/** Applies the starting position of an own scenario, once and before the first hour. A career keeps the rules of the career. */
object ScenarioDesk {
    private val names = listOf("Abendstern", "Bernstein", "Courage", "Dämmerung", "Eintracht", "Fernweh", "Geduld", "Horizont", "Ingrid", "Kompass", "Leuchtfeuer", "Mittsommer", "Nordwind", "Obhut", "Passat", "Quellwasser")

    /** Why the setup cannot be used with this draft. */
    fun problem(draft: OriginDraft): String? = when {
        draft.setup.plain -> null
        !draft.setup.valid -> "Die Ausgangslage enthält Werte außerhalb der Grenzen."
        draft.rules.mode == GameMode.CAREER -> "Eine eigene Ausgangslage gibt es in der Sandbox und im Kreativmodus."
        else -> null
    }

    fun leads(path: LifePath?) = path in setOf(LifePath.COMMANDER, LifePath.CIS, LifePath.SECTOR, LifePath.SUPREME, LifePath.JEDI_GENERAL)

    fun prepare(world: WorldState, setup: StartSetup): WorldState {
        if (setup.plain || !setup.valid || world.rules.mode == GameMode.CAREER || world.hour != 0L) return world
        var w = world
        val side = w.playerFaction.allegiance; val fleet = w.fleets.filter { w.attended(it) && it.voyage == null }.minByOrNull { it.id.value }
        val classes = setup.ships.filterKeys { NavalCatalog.profiles.getValue(it).allegiance == side || w.rules.mode == GameMode.CREATIVE }
        if (fleet != null && classes.isNotEmpty()) { var n = 0; val prefix = if (side == Allegiance.SEPARATIST) "CS" else "RS"
            val taken = w.ships.map { it.name }.toSet()
            val list = classes.toSortedMap(compareBy { it.value }).flatMap { (hull, count) -> List(count) { Ship(EntityId("ship.run.${w.nextId + n}"), names.map { "$prefix $it" }.filter { it !in taken }[n], hull, fleet.id, null, 100, 0).also { n++ } } }
            w = w.copy(nextId = w.nextId + n, ships = w.ships + list) }
        if (setup.funds != 100) { val b = w.account.balance; val f = setup.funds; val change = Resources(b.credits * f / 100, b.alloy * f / 100, b.fuel * f / 100) - b
            if (change != Resources(0, 0, 0)) w = w.booked(change, LedgerReason.BUILDUP_GRANT, null) }
        if (setup.prosperity != 0 || setup.order != 0) w = w.copy(systems = w.systems.map { s -> val e = s.economy; if (e == null) s else s.copy(economy = e.copy(infrastructure = (e.infrastructure + setup.prosperity).coerceIn(5, 100), security = (e.security + setup.order).coerceIn(5, 100))) })
        return w.recordEvent(EventKind.READINESS, null, "Eigenes Szenario", setup.goal.ifBlank { "Die Ausgangslage wurde angepasst" }, setOf(w.playerId))
    }
}

package ascendancy.simulation

import ascendancy.model.*

/**
 * What ground fighting leaves behind and how a world gets back on its feet. Damage lowers the monthly output of the system, the
 * means of the command that lives from it and the pace of its yards. Nothing is bought back: order returns with time, with
 * troops of the side in control on the ground and with a free orbit.
 */
object Recovery {
    /** Below this yield yards and academies stand still every second day. */
    const val SLOW = 75
    private const val FLOOR = 10

    /** Percent of its usual output that a system brings. */
    fun yield(s: StarSystem): Int { val e = s.economy ?: return 100; val r = e.rebuild ?: return 100
        return if (r.infrastructure <= 0) 100 else (e.infrastructure * 100 / r.infrastructure).coerceIn(FLOOR, 100) }

    private fun garrison(w: WorldState, s: StarSystem) = w.groundFormations.any { it.systemId == s.id && it.factionId == s.controllerId && it.embarkedFleetId == null && it.totalElements > 0 }
    private fun disturbed(w: WorldState, s: StarSystem) = s.id in w.blockades || w.battles.any { it.systemId == s.id } || w.groundOperations.any { it.systemId == s.id }

    /** After a ground battle. [fallen] are the elements that both sides have lost. */
    internal fun struck(w: WorldState, systemId: EntityId, conquered: Boolean, fallen: Int): WorldState = w.copy(systems = w.systems.map { s ->
        val e = s.economy
        if (s.id != systemId || e == null) s else {
            val aim = e.rebuild ?: Rebuild(w.hour, e.infrastructure, e.security)
            s.copy(economy = e.copy(
                infrastructure = (e.infrastructure - (3 + fallen).coerceAtMost(15) - if (conquered) 6 else 0).coerceAtLeast(minOf(FLOOR, e.infrastructure)),
                security = (e.security - 8 - if (conquered) 22 else 0).coerceAtLeast(minOf(FLOOR, e.security)),
                rebuild = aim.copy(sinceHour = w.hour, battles = aim.battles + 1)))
        }
    })

    /** One day of work. */
    internal fun day(start: WorldState): WorldState {
        val open = start.systems.filter { it.economy?.rebuild != null }
        if (open.isEmpty()) return start
        val done = mutableListOf<StarSystem>()
        val day = start.hour / GalacticCalendar.DAY
        val next = open.associate { s ->
            val e = s.economy!!; val aim = e.rebuild!!
            if (disturbed(start, s)) s.id to s else {
                val held = garrison(start, s)
                val security = maxOf(e.security, minOf(aim.security, e.security + if (held) 2 else 1))
                // Nobody builds where it is not safe.
                val builds = security >= 30 && (held || day % 2 == 0L)
                val infrastructure = maxOf(e.infrastructure, minOf(aim.infrastructure, e.infrastructure + if (builds) 1 else 0))
                val over = security >= aim.security && infrastructure >= aim.infrastructure
                val now = s.copy(economy = e.copy(security = security, infrastructure = infrastructure, rebuild = aim.takeUnless { over }))
                if (over) done += now
                s.id to now
            }
        }
        var w = start.copy(systems = start.systems.map { next[it.id] ?: it })
        // Damaged yards and academies work every second day only.
        if (day % 2 == 1L) {
            val slow = w.systems.filter { yield(it) < SLOW && it.id !in w.blockades }.map { it.id }.toSet()
            if (slow.isNotEmpty()) {
                val yards = w.shipyards.filter { it.systemId in slow }.map { it.id }.toSet()
                val schools = w.facilities.filter { it.systemId in slow }.map { it.id }.toSet()
                fun late(since: Long) = minOf(GalacticCalendar.DAY, w.hour - since)
                w = w.copy(
                    orders = w.orders.map { if (it.shipyardId in yards && it.status == OrderStatus.ACTIVE) it.copy(startHour = it.startHour + late(it.startHour), readyHour = it.readyHour + late(it.startHour)) else it },
                    trainingOrders = w.trainingOrders.map { if (it.facilityId in schools && it.status == OrderStatus.ACTIVE) it.copy(startHour = it.startHour + late(it.startHour), readyHour = it.readyHour + late(it.startHour)) else it })
            }
        }
        for (s in done) w = w.recordEvent(EventKind.REBUILT, s.id, "Wiederaufbau", "${s.name} ist nach den Bodenkämpfen wieder aufgebaut", systemId = s.id)
        return w
    }

    data class Outlook(val percent: Int, val days: Int?, val reason: String)

    /** How far it is, how long it still takes and what holds it up. */
    fun outlook(w: WorldState, s: StarSystem): Outlook? {
        val e = s.economy ?: return null; val aim = e.rebuild ?: return null
        val held = garrison(w, s)
        val safe = (aim.security - e.security).coerceAtLeast(0); val work = (aim.infrastructure - e.infrastructure).coerceAtLeast(0)
        val pace = if (held) 2 else 1
        val before = ((30 - e.security).coerceAtLeast(0) + pace - 1) / pace
        val days = maxOf((safe + pace - 1) / pace, before + work * if (held) 1 else 2)
        return when {
            s.id in w.blockades -> Outlook(yield(s), null, "Die Blockade hält den Wiederaufbau auf.")
            disturbed(w, s) -> Outlook(yield(s), null, "Solange gekämpft wird, baut niemand auf.")
            e.security < 30 && work > 0 -> Outlook(yield(s), days, if (held) "Die Garnison stellt zuerst die Ordnung wieder her." else "Ohne Garnison kehrt die Ordnung nur langsam zurück.")
            held -> Outlook(yield(s), days, "Die Garnison sichert die Arbeiten.")
            else -> Outlook(yield(s), days, "Eine Garnison würde die Arbeiten beschleunigen.")
        }
    }
}

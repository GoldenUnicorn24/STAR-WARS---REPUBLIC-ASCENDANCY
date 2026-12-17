package ascendancy.simulation

import ascendancy.model.*

/**
 * The situation of the war on the player's side, read from the world: what is in danger, who could help, who is already on the way,
 * what is being rebuilt. It decides nothing and stores nothing.
 */
object FrontDesk {
    enum class Kind(val label: String) { THREAT("Bedrohte Welt"), ROUTE("Bedrohte Route"), OFFENSIVE("Eigener Angriff"), WEAK("Schwache Garnison"), REBUILD("Wiederaufbau") }
    /** A fleet that could be there in [hours], or that already is. [mine]: it waits for an order of the player. */
    data class Help(val fleet: EntityId, val name: String, val hours: Int, val strength: Int, val mine: Boolean)
    data class Hotspot(val kind: Kind, val system: EntityId, val title: String, val facts: List<String>, val relief: String? = null, val help: List<Help> = emptyList(), val weight: Int, val other: EntityId? = null)

    private fun days(hours: Long) = if (hours < 24) "seit $hours Std." else (hours / 24).let { if (it == 1L) "seit 1 Tag" else "seit $it Tagen" }
    private fun squads(n: Int) = if (n == 1) "1 Trupp" else "$n Trupps"

    fun of(w: WorldState, side: EntityId = w.player.factionId): List<Hotspot> {
        if (w.factions.find { it.id == side }?.allegiance.let { it == null || it == Allegiance.NEUTRAL }) return emptyList()
        return buildList {
            val threatened = mutableSetOf<EntityId>()
            for (s in w.systems) {
                if (s.controllerId != side) continue
                val enemies = WarDesk.hostiles(w, side, s.id)
                val landed = w.groundOperations.firstOrNull { it.systemId == s.id }
                val since = w.blockades[s.id]
                if (enemies.isEmpty() && landed == null && since == null) continue
                threatened += s.id
                val ships = enemies.sumOf { w.warships(it).size }; val c = SystemControl.of(w, s.id)
                add(Hotspot(Kind.THREAT, s.id, s.name, listOfNotNull(
                    if (landed != null) "Am Boden wird gekämpft" else if (since != null) "Der Orbit ist ${days(w.hour - since)} gesperrt" else "Feindliche Schiffe im Orbit",
                    ships.takeIf { it > 0 }?.let { if (it == 1) "1 feindliches Kriegsschiff" else "$it feindliche Kriegsschiffe" }, "Garnison ${c.squads} von ${squads(c.wanted)}"),
                    relief(w, side, s.id), help(w, side, s.id), 1_000 + s.strategicValue + if (landed != null) 300 else 0))
            }
            for (c in w.commands) {
                val plan = c.campaign ?: continue
                if (w.organizationsById.getValue(c.organizationId).factionId != side || plan.kind !in setOf(CampaignKind.OFFENSIVE, CampaignKind.BLOCKADE)) continue
                val s = w.system(plan.target)
                add(Hotspot(Kind.OFFENSIVE, s.id, s.name, listOf(if (plan.kind == CampaignKind.BLOCKADE) "${c.name} sperrt den Orbit" else "${c.name} greift an", way(w, plan.fleets, s.id) ?: "Der Verband sammelt sich"), weight = 600 + s.strategicValue))
            }
            // Lanes are in danger when an enemy squadron is one jump away from worlds of the own side. One entry for each of these squadrons.
            val lanes = w.routes.mapNotNull { r -> when { w.system(r.from).controllerId == side && w.system(r.to).controllerId != side -> Triple(r.from, r.to, r.hours); w.system(r.to).controllerId == side && w.system(r.from).controllerId != side -> Triple(r.to, r.from, r.hours); else -> null } }
                .filter { it.first !in threatened }.groupBy { it.second }
            for ((foreign, near) in lanes) {
                val ships = WarDesk.hostiles(w, side, foreign).sumOf { w.warships(it).size }
                if (ships == 0) continue
                val worlds = near.sortedWith(compareByDescending<Triple<EntityId, EntityId, Int>> { w.system(it.first).strategicValue }.thenBy { it.first.value }); val first = worlds.first()
                val names = worlds.map { w.system(it.first).name }.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString() + " und " + it.last() }
                add(Hotspot(Kind.ROUTE, first.first, w.system(foreign).name, listOf(if (ships == 1) "1 feindliches Kriegsschiff steht dort" else "$ships feindliche Kriegsschiffe stehen dort", "Eine Etappe von $names, ab ${worlds.minOf { it.third }} Std."), relief(w, side, first.first), help(w, side, first.first), 300 + w.system(first.first).strategicValue, foreign))
            }
            for (s in w.systems) {
                if (s.controllerId != side || s.id in threatened) continue
                val plan = Recovery.outlook(w, s)
                if (plan != null) add(Hotspot(Kind.REBUILD, s.id, s.name, listOfNotNull("Ertrag ${plan.percent} Prozent", plan.days?.let { "Noch etwa $it Tage" }, plan.reason), weight = 200 + s.strategicValue))
                val c = SystemControl.of(w, s.id)
                if (c.wanted > 0 && c.squads * 2 < c.wanted) {
                    val coming = w.trainingOrders.count { o -> w.formationsById[o.targetFormationId]?.let { it.garrison && it.systemId == s.id } == true }
                    add(Hotspot(Kind.WEAK, s.id, s.name, listOfNotNull("${c.squads} von ${squads(c.wanted)}", Defence.reasons(w, s).joinToString { it.label }, if (coming > 0) "${squads(coming)} in Ausbildung" else null), weight = 100 + s.strategicValue))
                }
            }
        }.sortedWith(compareByDescending<Hotspot> { it.weight }.thenBy { it.system.value }).distinctBy { it.kind to it.title }
    }

    private fun way(w: WorldState, fleets: Set<EntityId>, target: EntityId): String? {
        val moving = fleets.mapNotNull { w.fleetsById[it] }.filter { it.systemId != target }.mapNotNull { f -> f.voyage?.let { (it.arrivalHour - w.hour).coerceAtLeast(0) } }
        return when { fleets.any { w.fleetsById[it]?.let { f -> f.systemId == target && f.voyage == null } == true } -> "Der Verband ist vor Ort"; moving.isNotEmpty() -> "Ankunft in ${moving.max()} Std."; else -> null }
    }

    /** Who is already on the way or fighting there. */
    private fun relief(w: WorldState, side: EntityId, place: EntityId): String? {
        w.commands.firstOrNull { it.campaign?.kind == CampaignKind.DEFENCE && it.campaign?.target == place && w.organizationsById.getValue(it.organizationId).factionId == side }?.let { c ->
            return "${c.name} kommt zu Hilfe" + (way(w, c.campaign!!.fleets, place)?.let { ". $it" } ?: "") }
        w.fleets.firstOrNull { f -> w.attended(f) && f.voyage?.legs?.last() == place }?.let { return "${it.name} ist auf dem Weg. Ankunft in ${((it.voyage?.arrivalHour ?: w.hour) - w.hour).coerceAtLeast(0)} Std." }
        w.commands.firstOrNull { it.help == place }?.let { return "${it.name} hat Verstärkung angefordert" }
        return null
    }

    private fun help(w: WorldState, side: EntityId, place: EntityId): List<Help> = w.fleets.asSequence().filter { f ->
        f.factionId == side && f.voyage == null && f.systemId != place && !w.inBattle(f) && w.warships(f.id).any { it.canJump } && w.commands.none { it.campaign?.fleets?.contains(f.id) == true } }
        .mapNotNull { f -> Rules.shortestPath(w, side, f.systemId, place, true)?.let { Help(f.id, f.name, it.hours, w.warships(f.id).size, w.attended(f)) } }
        .filter { it.hours <= 240 }.sortedWith(compareByDescending<Help> { it.mine }.thenBy { it.hours }.thenBy { it.fleet.value }).take(3).toList()
}

package ascendancy.simulation

import ascendancy.model.*

/**
 * Writes the player's own story once a day: the first assignment, offices, friendships, reunions, lost and won battles.
 * It reads what the world has recorded and adds nothing. A campaign of an older version gets the pages its chronicle still knows.
 */
object StoryDesk {
    private const val APART = 30 * 24L
    private val career = setOf(EventKind.APPOINTMENT, EventKind.PROMOTION, EventKind.TRANSFER, EventKind.RESIGNATION, EventKind.DISMISSAL, EventKind.TERM_ENDED)
    private val ladder = listOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE)

    fun day(w: WorldState): WorldState {
        val before = w.story; val me = w.playerId; val first = before.until < 0
        val found = mutableListOf<StoryEntry>(); val known = (before.entries.map { it.key } + before.before).toMutableSet()
        // A prologue may bring experience along. It belongs to the time before.
        val old = if (first && w.hour <= 48) listOfNotNull("duty.first".takeIf { w.service.successes > 1 }, "duty.qualified".takeIf { w.service.qualified }).toSet() else before.before
        known += old
        fun tell(key: String, hour: Long, kind: StoryKind, title: String, text: String, place: EntityId? = null, people: Set<EntityId> = emptySet(), source: EntityId? = null) {
            if (known.add(key)) found += StoryEntry(key, hour, kind, title, text, place, people - me, source)
        }
        if (first) {
            val young = w.hour <= 48
            tell("begin", 0, StoryKind.BEGIN, "Deine Geschichte beginnt", if (young) w.player.duty.ifBlank { w.player.name } else "Was davor in der Chronik stand, ist hier übernommen.", w.player.locationId.takeIf { young && !w.travelling(me) })
        }
        for (e in (if (first) w.chronicle.searchable().distinctBy { it.id }.sortedBy { it.hour } else w.chronicle.recent.filter { it.hour > before.until })) {
            if (me !in e.people || e.hour == 0L) continue
            when (e.kind) {
                in career -> tell("event.${e.id.value}", e.hour, StoryKind.CAREER, when (e.kind) { EventKind.APPOINTMENT -> "Ein neues Amt"; EventKind.DISMISSAL -> "Aus dem Amt entlassen"; else -> e.kind.label }, e.effect, e.systemId, e.people, e.id)
                EventKind.CASUALTY -> tell("event.${e.id.value}", e.hour, StoryKind.LOSS, "Im Gefecht getroffen", e.effect, e.systemId, e.people, e.id)
                EventKind.CAPTIVITY -> tell("event.${e.id.value}", e.hour, StoryKind.CAPTIVITY, "Gefangenschaft", e.effect, e.systemId, e.people, e.id)
                else -> Unit
            }
        }
        // Battles: the first victory, everything the player led on the spot, and every defeat.
        val side = w.player.factionId
        val fleets = w.fleets.filter { w.attended(it) }.map { it.id }.toSet() + setOfNotNull(w.player.aboard)
        for (r in w.battleReports.filter { it.endHour > before.until && (it.led || (it.attackerFleetIds + it.defenderFleetIds).any { f -> f in fleets }) }) {
            val place = w.system(r.systemId).name; val won = r.victorFactionId == side
            val text = r.summary + if (r.destroyedShips.isEmpty()) "" else " Verloren gingen ${r.destroyedShips.take(4).joinToString()}."
            if (won && "battle.victory" !in known) { known += "battle.victory"; tell("battle.victory.${r.battleId.value}", r.endHour, StoryKind.BATTLE, "Dein erster Sieg im All", text, r.systemId, source = r.id) }
            else if (!won && r.victorFactionId != null) tell("battle.${r.battleId.value}", r.endHour, StoryKind.LOSS, "Verlorene Schlacht über $place", text, r.systemId, source = r.id)
            else if (r.led) tell("battle.${r.battleId.value}", r.endHour, StoryKind.BATTLE, if (won) "Sieg über $place" else "Unentschieden über $place", text, r.systemId, source = r.id)
        }
        val units = w.groundFormations.filter { it.commanderId == me || w.canCommandGround(me, it) && w.autonomous(it.organizationId) == null }.map { it.id }.toSet()
        for (r in w.groundReports.filter { it.endHour > before.until && (it.led || it.formations.any { f -> f in units }) }) {
            val place = w.system(r.systemId).name; val won = r.victorFactionId == side
            if (won || r.victorFactionId != null) tell("ground.${r.operationId.value}", r.endHour, if (won) StoryKind.BATTLE else StoryKind.LOSS,
                if (won) (if (r.occupationChanged && r.attackerFactionId == side) "$place ist genommen" else "$place ist gehalten") else if (r.attackerFactionId == side) "Die Landung auf $place scheitert" else "$place ist verloren", r.summary, r.systemId, source = r.id)
        }
        if (w.service.successes > 0) tell("duty.first", w.hour, StoryKind.DUTY, "Dein erster erfüllter Auftrag", if (w.service.successes == 1) w.service.last.ifBlank { w.service.active?.title ?: "Der erste Auftrag ist abgeschlossen." } else "${w.service.successes} Aufträge sind erfüllt.", w.service.active?.system)
        if (w.service.qualified) tell("duty.qualified", w.hour, StoryKind.DUTY, "Bewährt im Dienst", "Nach ${w.service.successes} erfüllten Aufträgen vertraut man dir eigene Einsätze an.")
        // People: what they have become to the player, and seeing them again after a long time.
        val bonds = before.bonds.toMutableMap(); val seen = before.seen.toMutableMap()
        for (r in w.relationshipsByPerson[me].orEmpty()) {
            val person = w.peopleById[r.to]?.takeIf { it.id !in w.hidden } ?: continue
            val now = ladder.lastOrNull { it in r.types }; val was = bonds[r.to]
            if (now != was) {
                if (now == null) bonds -= r.to else bonds[r.to] = now
                if (!first) when {
                    now == RelationshipType.SPOUSE -> tell("bond.${r.to.value}.spouse", w.hour, StoryKind.BOND, "Verheiratet mit ${person.name}", "Aus einer Partnerschaft ist eine Ehe geworden.", null, setOf(r.to))
                    now == RelationshipType.PARTNER -> tell("bond.${r.to.value}.partner.${w.hour}", w.hour, StoryKind.BOND, "${person.name} und du", "Ihr seid ein Paar.", null, setOf(r.to))
                    was in setOf(RelationshipType.PARTNER, RelationshipType.SPOUSE) -> tell("bond.${r.to.value}.end.${w.hour}", w.hour, StoryKind.LOSS, "Trennung von ${person.name}", "Eure Beziehung ist zu Ende.", null, setOf(r.to))
                    now == RelationshipType.CLOSE_FRIEND -> tell("bond.${r.to.value}.close", w.hour, StoryKind.BOND, "Enge Freundschaft mit ${person.name}", "Aus Freundschaft ist Vertrauen geworden.", null, setOf(r.to))
                    now == RelationshipType.FRIEND && was == null -> tell("bond.${r.to.value}.friend", w.hour, StoryKind.BOND, "Freundschaft mit ${person.name}", "${person.name} gehört jetzt zu den Menschen, auf die du zählst.", null, setOf(r.to))
                }
            }
            if (now == null && RelationshipType.FAMILY !in r.types) { seen -= r.to; continue }
            val together = !w.travelling(me) && !w.travelling(r.to) && person.locationId == w.player.locationId && me !in w.captivity && r.to !in w.captivity
            if (together) {
                val last = seen[r.to]
                if (last != null && w.hour - last >= APART) tell("reunion.${r.to.value}.${w.hour}", w.hour, StoryKind.REUNION, "Wiedersehen mit ${person.name}", "Nach ${(w.hour - last) / 24} Tagen seid ihr wieder am selben Ort: ${w.system(person.locationId).name}.", person.locationId, setOf(r.to))
                seen[r.to] = w.hour
            }
        }
        var list = (before.entries + found).sortedBy { it.hour }
        // When the book is full, ordinary victories make room first. Beginnings, people and turning points stay.
        while (list.size > LifeStory.LIMIT) list = list - (list.firstOrNull { it.kind == StoryKind.BATTLE && !it.key.startsWith("battle.victory") } ?: list[1])
        return w.copy(story = LifeStory(list, w.hour, bonds, seen, old))
    }
}

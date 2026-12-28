package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/**
 * Chains of events in the player's region. At most one runs at a time, none repeats within forty-five days and no place is struck twice in a month.
 * The chance of a choice is shown before it is made, and the roll is fixed by the campaign, so loading again changes nothing.
 */
object RegionDesk {
    private const val FIRST = 6L
    private const val PAUSE = 5 * 24L

    fun current(w: WorldState): RegionalChain? = w.legacy.chains.lastOrNull { it.open }
    private fun plot(c: RegionalChain) = RegionBook.byKind.getValue(c.kind)
    internal fun fill(w: WorldState, c: RegionalChain, text: String) = text.replace("{ort}", w.system(c.placeId).name).replace("{person}", w.peopleById[c.contactId]?.name ?: "Die Dienststelle").replace("{region}", w.system(c.placeId).region)
    fun title(w: WorldState, c: RegionalChain) = fill(w, c, plot(c).title)
    fun lead(w: WorldState, c: RegionalChain) = fill(w, c, plot(c).lead)
    fun stageTitle(w: WorldState, c: RegionalChain) = plot(c).byKey[c.stage]?.let { fill(w, c, it.title) } ?: ""
    fun stageText(w: WorldState, c: RegionalChain) = plot(c).byKey[c.stage]?.let { fill(w, c, it.text) } ?: ""
    fun running(w: WorldState, c: RegionalChain): String? = c.choice?.let { key -> plot(c).byKey[c.stage]?.ways?.firstOrNull { it.key == key }?.let { fill(w, c, it.label) } }

    /** [chance] in percent, null when nothing can go wrong or the result comes from real ships. [reason] says why it is closed. */
    data class Option(val key: String, val label: String, val text: String, val hours: Long, val cost: Long, val own: Long, val skill: Skill?, val chance: Int?, val fleet: String?, val reason: String?)

    internal fun chance(w: WorldState, way: Way): Int? = way.skill?.let { (30 + w.player.skills[it] / 2 + way.ease - w.player.condition.stress / 10).coerceIn(15, 95) }

    /** The fleet, the officer and the order behind a choice that sends ships. */
    internal fun assignment(w: WorldState, c: RegionalChain, way: Way, id: EntityId = EntityId("cmd.preview")): StaffOrder.Assign? { val kind = way.task ?: return null
        for (fleet in StaffDesk.fleets(w)) for (leader in StaffDesk.leaders(w, fleet).sortedBy { it.id == w.playerId }) { val order = StaffOrder.Assign(id, w.playerId, kind, fleet.id, c.placeId, leader.id, StaffApproach.SUPPLIED); if (StaffDesk.check(w, order) == null) return order }
        return null }

    fun options(w: WorldState, c: RegionalChain): List<Option> = if (!c.asks) emptyList() else plot(c).byKey.getValue(c.stage).ways.map { way ->
        val order = if (way.task != null) assignment(w, c, way) else null
        Option(way.key, fill(w, c, way.label), fill(w, c, way.text), order?.let { StaffDesk.outlook(w, it.kind, it.fleet, it.target, it.leader, it.approach)?.total?.toLong() } ?: way.hours, way.cost, way.own, way.skill, chance(w, way),
            order?.let { "${w.fleet(it.fleet).name} unter ${w.peopleById.getValue(it.leader).name}" }, closed(w, c, way)) }

    private fun closed(w: WorldState, c: RegionalChain, way: Way): String? = when {
        way.task != null && StaffDesk.fleets(w).isEmpty() -> "Dafür brauchst du einen eigenen Verband."
        way.task != null && assignment(w, c, way) == null -> "Gerade kann keiner deiner Verbände diesen Auftrag übernehmen."
        way.cost > 0 && w.appointmentsByPerson[w.playerId].orEmpty().none { it.active(w.hour) } && w.legacy.portfolio == null -> "Über Dienstgelder entscheidet nur, wer ein Amt hat."
        way.cost > 0 && !w.rules.unlimitedResources && w.account.balance.credits < way.cost -> "Das Dienstkonto reicht nicht."
        way.own > 0 && w.purse() < way.own -> "Auf deinem Privatkonto liegen nur ${w.purse()} Credits."
        else -> null
    }

    fun block(w: WorldState, id: EntityId, option: String): String? { val c = w.legacy.chains.firstOrNull { it.id == id } ?: return "Das ist schon vorbei."
        if (!c.asks) return "Hier wird gerade nichts entschieden."
        if (option == DECLINE) return if (c.accepted) "Du hast bereits zugesagt." else null
        val way = plot(c).byKey[c.stage]?.ways?.firstOrNull { it.key == option } ?: return "Diese Möglichkeit gibt es nicht."
        return closed(w, c, way) }
    const val DECLINE = "ablehnen"

    internal fun choose(w: WorldState, id: EntityId, option: String): OrderResult {
        val c = w.legacy.chains.first { it.id == id }
        if (option == DECLINE) return OrderResult.Applied(w.put(c.copy(result = ChainResult.DECLINED, endHour = w.hour)).bound(c.contactId, trust = -1))
        val way = plot(c).byKey.getValue(c.stage).ways.first { it.key == option }
        if (way.task != null) { val order = assignment(w, c, way, EntityId("cmd.region-${c.id.value.substringAfterLast('.')}-${c.steps.size}")) ?: return OrderResult.Refused(Rejection.INVALID)
            return when (val sent = StaffDesk.handle(w, order)) { is OrderResult.Applied -> OrderResult.Applied(sent.world.put(c.copy(choice = option, dueHour = null, fleetId = order.fleet, accepted = true))); else -> sent } }
        val paid = (if (way.cost > 0) w.spendService(Resources(-way.cost, 0, 0), c.id) else w).let { if (way.own > 0) it.pocket(-way.own) else it }
        return OrderResult.Applied(paid.put(c.copy(choice = option, dueHour = w.hour + way.hours, accepted = true, spent = c.spent + way.cost + way.own)))
    }

    private fun WorldState.put(c: RegionalChain) = legacy { copy(chains = chains.map { if (it.id == c.id) c else it }) }

    internal fun next(w: WorldState): Long? = listOfNotNull(current(w)?.let { it.dueHour ?: it.untilHour.takeIf { _ -> it.asks } }, (w.hour / 24 * 24 + 9).let { if (it > w.hour) it else it + 24 }).minOrNull()

    private fun roll(w: WorldState, c: RegionalChain) = Random(w.seed xor c.id.value.hashCode().toLong() * 7_919 xor c.steps.size * 104_729L).nextInt(100)

    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        val c = current(start)
        if (c == null) return offer(start)
        // A world that has changed hands is no longer the player's business.
        if (start.system(c.placeId).controllerId != start.player.factionId) return start.put(c.copy(result = ChainResult.FAILED, endHour = start.hour, choice = null, dueHour = null, steps = c.steps + ChainStep(start.hour, stageTitle(start, c), "Lage", false, "${start.system(c.placeId).name} hat den Besitzer gewechselt."))) to true
        if (c.asks) return if (start.hour < c.untilHour) start to false else turn(start, c, null, plot(c).missed, false).let { (w, _) -> w.put(current0(w, c.id).copy(result = ChainResult.EXPIRED)) } to true
        val way = plot(c).byKey[c.stage]?.ways?.firstOrNull { it.key == c.choice } ?: return start.put(c.copy(choice = null, dueHour = null, untilHour = start.hour + 72)) to false
        val good = if (way.task != null) { val task = start.staffTasks.lastOrNull { it.fleetId == c.fleetId && it.targetId == c.placeId } ?: return turn(start, c, way, way.bad ?: way.good, false).first to true
            if (task.running) return start to false; task.report?.outcome == StaffOutcome.SUCCESS || task.report?.outcome == StaffOutcome.PARTIAL }
        else { if (start.hour < (c.dueHour ?: 0)) return start to false; chance(start, way)?.let { roll(start, c) < it } ?: true }
        return turn(start, c, way, if (good) way.good else way.bad ?: way.good, good).first to true
    }
    private fun current0(w: WorldState, id: EntityId) = w.legacy.chains.first { it.id == id }

    private fun turn(start: WorldState, c: RegionalChain, way: Way?, t: Turn, good: Boolean): Pair<WorldState, RegionalChain> {
        val text = fill(start, c, t.text); val before = start.system(c.placeId).economy
        var w = start.better(c.placeId, t.infrastructure, t.security).let { if (t.alloy != 0L || t.fuel != 0L) it.stocked(c.placeId, t.alloy, t.fuel) else it }
        if (t.trust != 0) w = w.acquainted(c.contactId).bound(c.contactId, trust = t.trust, sympathy = t.trust / 2)
        if (t.renown != 0) w = w.renowned(t.renown); if (t.influence != 0) w = w.heard(t.influence); if (t.assess != 0) w = w.assessed(t.assess)
        // Practice counts, whatever came of it.
        w = w.formed(w.playerId, stress = t.stress, experience = if (way == null) 0 else 2); way?.skill?.let { if (good && w.player.skills[it] < 70 && c.steps.size % 2 == 0) w = w.skilled(w.playerId, it, 1) }
        val after = w.system(c.placeId).economy
        val step = ChainStep(start.hour, stageTitle(start, c), way?.let { fill(start, c, it.label) } ?: "Keine Entscheidung", good, text)
        val stage = t.next?.let { plot(c).byKey.getValue(it) }
        val next = c.copy(steps = c.steps + step, choice = null, dueHour = null, stage = stage?.key ?: c.stage, untilHour = stage?.let { w.hour + it.days * 24L } ?: c.untilHour, result = if (stage == null) t.result ?: ChainResult.PARTIAL else null, endHour = if (stage == null) w.hour else null,
            infrastructure = c.infrastructure + (after?.infrastructure ?: 0) - (before?.infrastructure ?: 0), security = c.security + (after?.security ?: 0) - (before?.security ?: 0))
        w = w.put(next)
        if (stage == null) w = w.recordEvent(if (next.result == ChainResult.SUCCESS) EventKind.REBUILT else EventKind.CRISIS, c.id, title(start, c), text, setOf(w.playerId, c.contactId), systemId = c.placeId).let { x ->
            // Whoever never answered hears nothing more, and nobody writes in the quiet hours.
            if (!c.accepted || ChatDesk.quiet(x, (x.hour % 24).toInt())) x else ChatDesk.written(x.acquainted(c.contactId), c.contactId, c.contactId, HomeDesk.polite(x, c.contactId, farewell(next.result!!))) }
        return w to next
    }

    private fun farewell(r: ChainResult) = when (r) {
        ChainResult.SUCCESS -> "Ohne {dich|Sie} wäre das anders ausgegangen. Danke."
        ChainResult.PARTIAL -> "Nicht alles ist gelungen, aber genug. Danke, dass {du dich gekümmert hast|Sie sich gekümmert haben}."
        ChainResult.FAILED -> "Es hat nicht gereicht. Ich weiß, dass {du es versucht hast|Sie es versucht haben}."
        ChainResult.EXPIRED -> "Ich hatte auf eine Antwort gehofft."
        ChainResult.DECLINED -> "Verstanden."
    }

    // ---- where the next one begins ----------------------------------------------------------------------------------

    /** Own worlds within three jumps of the player. */
    private fun near(w: WorldState): List<StarSystem> { var reach = setOf(w.player.locationId); repeat(3) { reach = reach + reach.flatMap { id -> w.routesBySystem[id].orEmpty().map { if (it.from == id) it.to else it.from } } }
        return w.systems.filter { it.id in reach && it.controllerId == w.player.factionId && it.economy != null && it.id !in w.blockades && (it.economy?.population?.total ?: 0) > 0 }.sortedBy { it.id.value } }

    private fun contact(w: WorldState, place: StarSystem): Person? = w.people.filter { it.factionId == place.controllerId && it.id != w.playerId && it.id !in w.captivity && it.id !in w.unmet && !it.knownCharacter && it.id != Encounters.companion && (GalacticCalendar.age(it, w.hour) ?: it.age) >= 18 }.let { all ->
        val salt = w.hour / 24 + place.id.value.hashCode(); fun pick(l: List<Person>) = l.sortedBy { it.id.value }.let { if (it.isEmpty()) null else it[Math.floorMod(salt, it.size.toLong()).toInt()] }
        pick(all.filter { it.locationId == place.id && !w.travelling(it.id) }) ?: pick(all.filter { it.origin == place.id }) ?: pick(all.filter { !it.important }) }

    /** Kinds that fit the world as it is and have rested long enough. Used by the desk and by tests. */
    internal fun fitting(w: WorldState): List<Pair<ChainKind, StarSystem>> { val past = w.legacy.chains
        val places = near(w).filter { p -> past.none { it.placeId == p.id && w.hour - it.startHour < RegionalChain.PLACE } }
        return RegionBook.plots.filter { plot -> past.none { it.kind == plot.kind && w.hour - it.startHour < RegionalChain.REST } }.flatMap { plot -> places.filter { plot.fits(w, it) }.map { plot.kind to it } } }

    /** Whoever flies an operation has something else to do. The region asks again when the ship is in port. */
    private fun underway(w: WorldState) = w.player.aboard?.let { w.fleetsById[it] }?.voyage != null

    private fun offer(w: WorldState): Pair<WorldState, Boolean> {
        if (w.hour % 24 != 9L || w.hour / 24 < FIRST || w.playerId in w.captivity || w.travelling(w.playerId) || underway(w) || w.battles.any { b -> WarDesk.concerns(w, b.attackerFleetIds + b.defenderFleetIds) }) return w to false
        val last = w.legacy.chains.lastOrNull()?.let { it.endHour ?: it.startHour }; if (last != null && w.hour - last < PAUSE) return w to false
        val dice = Random(w.seed xor w.hour * 31L); if (dice.nextInt(100) >= 45) return w to false
        val kinds = fitting(w).groupBy({ it.first }, { it.second }); if (kinds.isEmpty()) return w to false
        val kind = kinds.keys.sorted()[dice.nextInt(kinds.size)]; val place = kinds.getValue(kind).let { it[dice.nextInt(it.size)] }; val who = contact(w, place) ?: return w to false
        return begin(w, kind, place, who) to true
    }

    /** Starts one chain. The desk does so by itself; tests and the laboratory name the kind. */
    fun begin(w: WorldState, kind: ChainKind, place: StarSystem, who: Person): WorldState { val plot = RegionBook.byKind.getValue(kind); val first = plot.stages.first()
        val c = RegionalChain(EntityId("chain.run.${w.nextId}"), kind, place.id, who.id, w.hour, first.key, w.hour + first.days * 24L)
        return w.copy(nextId = w.nextId + 1).legacy { copy(chains = (chains + c).takeLast(RegionalChain.KEPT)) }.recordEvent(EventKind.CRISIS, c.id, kind.label, fill(w, c, plot.lead), setOf(who.id), systemId = place.id) }
}

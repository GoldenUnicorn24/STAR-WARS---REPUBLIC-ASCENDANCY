package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Every story of 1.0.0 along every way it can take, and a year in which they come by themselves. */
class TalesV100Test {
    private var serial = 0
    private fun id() = EntityId("cmd.tale-${serial++}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world; else -> throw AssertionError("$order -> $r") }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { SaveCodec.validate(it); assertEquals(tales, it.tales); assertEquals(visited, it.visited) }
    private fun start(path: LifePath): WorldState = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander()).let { w -> if (w.servicePlan.firstDay != null) w.run(ServiceOrder.CloseDay(id(), w.playerId)) else w }.let(CouncilDesk::convene)
    private fun first(kind: TaleKind) = when (kind) { TaleKind.DEPOTS -> "lage"; TaleKind.UNREST -> "unruhe"; TaleKind.RIFT -> "beschwerde"; TaleKind.REBUILD -> "plan"; TaleKind.CONFLICT -> "beides"; TaleKind.OFFER -> "angebot"; TaleKind.SECRET -> "gestaendnis"; TaleKind.SPARRING -> "frage"; TaleKind.REUNION -> "wieder"; TaleKind.INVITATION -> "einladung"
        TaleKind.HOME -> "nachricht"; TaleKind.UNSPOKEN -> "schweigen"; TaleKind.AMBITION -> "wunsch"; TaleKind.BIRTHDAY -> "bald"; TaleKind.LOAN -> "bitte"; TaleKind.SIGNAL -> "ruf"; TaleKind.HARBOUR -> "ankunft"; TaleKind.ARCHIVE -> "station"; else -> error("$kind: TalesV110Test") }

    /** A world in which this story has its real reason, with a friend at the same place. */
    private fun stage(kind: TaleKind, security: Int = 55): WorldState {
        var w = start(if (kind in setOf(TaleKind.DEPOTS, TaleKind.RIFT, TaleKind.AMBITION, TaleKind.UNREST)) LifePath.JEDI_GENERAL else LifePath.CITIZEN)
        while (w.hour < 20 * 24) w = Simulation.advance(w, 24, false).world
        w = w.copy(tales = emptyList(), affairs = emptyList(), rendezvous = emptyList(), journeys = w.journeys.filter { it.personId != w.playerId }, visited = w.systems.associate { it.id to w.hour })
        val friend = w.relationshipsByPerson[w.playerId].orEmpty().map { it.to }.filter { it !in w.unmet && it !in w.captivity }.mapNotNull { w.peopleById[it] }.filter { p -> p.age >= 18 && w.ships.none { it.commanderId == p.id } }.minBy { it.id.value }
        val other = w.relationshipsByPerson[w.playerId].orEmpty().map { it.to }.filter { it != friend.id && it !in w.unmet && it !in w.captivity }.minByOrNull { it.value }
        w = w.copy(relationships = w.relationships.map { r -> if (setOf(r.from, r.to) == setOf(w.playerId, friend.id)) r.copy(trust = 55, sympathy = 55, types = r.types + RelationshipType.FRIEND) else r },
            people = w.people.map { p -> if (p.id == friend.id) p.copy(locationId = w.player.locationId, aboard = null, condition = CharacterCondition(health = 90)) else if (p.id == w.playerId) p.copy(condition = p.condition.copy(health = 90, stress = 10)) else p },
            accounts = w.accounts.map { if (it.id == w.player.accountId) it.copy(balance = Resources(900, 0, 0)) else it }, journeys = w.journeys.filter { it.personId != friend.id })
        val place = when (kind) { TaleKind.OFFER, TaleKind.HOME, TaleKind.SIGNAL, TaleKind.UNREST, TaleKind.DEPOTS, TaleKind.REBUILD -> w.systems.first { it.controllerId == w.player.factionId && it.id != w.player.locationId && it.economy != null && TravelRules.quote(w, friend.id, it.id) is Quote.Available } else -> w.system(w.player.locationId) }
        w = w.copy(systems = w.systems.map { if (it.id != place.id || it.economy == null) it else it.copy(economy = it.economy!!.copy(stock = Resources(0, 60, 60), infrastructure = 55, security = security)) })
        if (kind == TaleKind.SIGNAL) w = w.run(SocietyOrder.Travel(id(), w.playerId, place.id))
        if (kind == TaleKind.CONFLICT) w = w.copy(rendezvous = listOf(Rendezvous(EntityId("date.run.${w.nextId}"), friend.id, w.hour + 30, w.player.locationId, "ein Abend", Chats.direct(friend.id))), nextId = w.nextId + 1)
        val who = if (kind.group == TaleGroup.JOURNEY) w.playerId else friend.id
        return w.copy(nextId = w.nextId + 1, tales = listOf(Tale(EntityId("tale.run.${w.nextId}"), kind, who, place.id, w.hour, "Prüfung", first(kind), w.hour, w.hour + 72, true, otherId = other.takeIf { kind == TaleKind.RIFT })))
    }

    private class End(val path: List<String>, val tale: Tale, val changed: Boolean)

    /** Walks every way: each open option, and once the silence. */
    private fun walk(kind: TaleKind, security: Int = 55): List<End> {
        val begin = stage(kind, security); val ends = mutableListOf<End>(); val own = begin.tales.single().id
        fun go(from: WorldState, depth: Int) {
            var w = from; val limit = w.hour + 70 * 24
            while (w.tales.first { it.id == own }.let { it.open && !it.asks } && w.hour < limit) w = Simulation.advance(w, 12, false).world
            SaveCodec.validate(w)
            val t = w.tales.first { it.id == own }
            if (!t.open) { ends += End(t.path, t, listOf(w.systems.map { it.economy } != begin.systems.map { it.economy }, w.relationships != begin.relationships, w.player.condition != begin.player.condition, w.memberships != begin.memberships).any { it }); return }
            assertTrue("$kind bleibt hängen in ${t.chapter}: $t", t.asks); assertTrue("$kind endet nicht", depth < 7)
            val page = TaleDesk.page(w, t); assertTrue(page.title.isNotBlank() && page.text.length > 20 && page.choices.size >= 2); assertFalse("offene Platzhalter: ${page.text}", "{" in page.text || "|" in page.text)
            assertTrue("$kind/${t.chapter}: kein Weg offen: ${page.choices}", page.choices.any { it.reason == null })
            if (depth == 0) w = w.reload()
            for (c in page.choices.filter { it.reason == null }) go(w.run(TaleOrder.Decide(id(), w.playerId, t.id, c.key)), depth + 1)
            if (depth == 0) { val late = Simulation.advance(w, (t.untilHour - w.hour).coerceIn(1, 100).toInt(), false).world; assertNotEquals("Schweigen führt weiter", t.chapter to true, late.tales.first { it.id == own }.let { it.chapter to it.open }); go(late, 1) }
        }
        go(begin, 0); return ends
    }

    private fun check(kind: TaleKind, transitions: Int, endings: Int) {
        val ends = if (kind == TaleKind.HOME) walk(kind) + walk(kind, 40) else walk(kind); val names = ends.map { it.tale.ending }.distinct()
        println("GESCHICHTE | ${kind.label} | ${ends.size} Wege | Enden: ${ends.groupBy { it.tale.ending }.map { (k, v) -> "$k ${v.size}" }} | längster Weg ${ends.maxOf { it.path.size }} Entscheidungen")
        assertTrue("$kind hat nur $names", names.size >= endings); assertTrue("$kind: ${TaleDesk.chapters(kind)} Abschnitte", TaleDesk.chapters(kind) >= transitions)
        assertTrue("$kind: gute und schlechte Enden", ends.map { it.tale.outcome }.distinct().size >= 2)
        assertTrue("$kind verändert die Welt", ends.count { it.changed } >= 2)
        ends.forEach { assertTrue("${it.tale}", it.tale.result.isNotBlank() && it.tale.log.isNotEmpty() && "null" !in it.tale.result) }
    }

    @Test fun theSupplyCrisis() = check(TaleKind.DEPOTS, 3, 2)
    @Test fun theRestlessWorld() = check(TaleKind.UNREST, 3, 3)
    @Test fun theQuarrel() = check(TaleKind.RIFT, 3, 3)
    @Test fun theRebuilding() = check(TaleKind.REBUILD, 3, 3)
    @Test fun personalStoriesOne() { check(TaleKind.CONFLICT, 3, 3); check(TaleKind.OFFER, 3, 3); check(TaleKind.SECRET, 3, 3); check(TaleKind.SPARRING, 3, 3) }
    @Test fun personalStoriesTwo() { check(TaleKind.REUNION, 3, 3); check(TaleKind.INVITATION, 3, 3); check(TaleKind.HOME, 3, 2); check(TaleKind.UNSPOKEN, 3, 3) }
    @Test fun personalStoriesThree() { check(TaleKind.AMBITION, 3, 3); check(TaleKind.BIRTHDAY, 3, 3); check(TaleKind.LOAN, 3, 3) }
    @Test fun journeyStories() { check(TaleKind.SIGNAL, 3, 4); check(TaleKind.HARBOUR, 3, 3); check(TaleKind.ARCHIVE, 3, 3) }

    /** Nobody arranges anything: which stories come within a year, how often, and does everything end. */
    @Test fun aYearInWhichTheyComeByThemselves() {
        val seen = mutableSetOf<TaleKind>()
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.CITIZEN, LifePath.CIS)) {
            var w = start(path); val counted = mutableMapOf<TaleKind, Int>(); val starts = mutableListOf<Long>(); var known = emptySet<EntityId>(); var turn = 0; var trips = 0; val end = w.hour + 365 * 24
            while (w.hour < end) {
                w.tales.filter { it.id !in known }.forEach { counted.merge(it.kind, 1, Int::plus); if (it.kind.group != TaleGroup.JOURNEY) starts += it.startHour }; known = known + w.tales.map { it.id }
                TaleDesk.waiting(w)?.let { t -> val open = TaleDesk.page(w, t).choices.filter { it.reason == null }; w = w.run(TaleOrder.Decide(id(), w.playerId, t.id, open[turn++ % open.size].key)) }
                AffairDesk.waiting(w)?.let { a -> if (a.step == AffairStep.ASKED) AffairDesk.options(w, a).lastOrNull { it.reason == null }?.let { o -> w = w.run(AffairOrder.Choose(id(), w.playerId, a.id, o.choice)) } else AffairDesk.reviews(w, a).firstOrNull { it.second == null }?.let { r -> w = w.run(AffairOrder.Review(id(), w.playerId, a.id, r.first)) } }
                // A journey to a new place every three weeks, as a player would make one.
                if (w.hour / 24 % 21 == 5L && w.hour % 24 < 12 && !w.travelling(w.playerId) && w.player.aboard == null) w.systems.filter { it.id !in w.visited }.firstOrNull { (TravelRules.quote(w, w.playerId, it.id) as? Quote.Available)?.value?.hours in 1..90 }?.let { s -> w = w.run(SocietyOrder.Travel(id(), w.playerId, s.id)); trips++ }
                w = Simulation.advance(w, 12, false).world
                assertTrue(w.tales.count { it.open } <= 3); w.tales.filter { it.open }.forEach { assertTrue("überfällig: $it", it.untilHour >= w.hour) }
            }
            w = w.reload(); seen += counted.keys
            println("GESCHICHTE | Jahr $path | ${counted.map { "${it.key.label} ${it.value}" }} | Reisen $trips | kleinster Abstand ${starts.sorted().zipWithNext { a, b -> (b - a) / 24 }.minOrNull()} Tage | Enden ${w.tales.filter { !it.open }.groupingBy { it.ending }.eachCount()}")
            assertTrue("$path: $counted", counted.size >= 5); assertTrue(starts.sorted().zipWithNext { a, b -> b - a }.all { it >= Tale.PAUSE * 24 })
        }
        println("GESCHICHTE | in drei Laufbahnen gesehen: ${seen.size} von ${TaleKind.entries.size}, nie: ${TaleKind.entries - seen}")
        assertTrue("${TaleKind.entries - seen}", seen.size >= 13)
    }
}

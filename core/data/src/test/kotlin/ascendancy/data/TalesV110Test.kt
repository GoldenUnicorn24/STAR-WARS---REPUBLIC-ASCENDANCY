package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The fifteen stories of 1.1.0. Each begins with its real reason, is walked along every way, saved on the way, and changes something that exists without it. */
class TalesV110Test {
    private var serial = 0
    private fun id() = EntityId("cmd.shelf-${serial++}")
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world; else -> throw AssertionError("$order -> $r") }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world.also { SaveCodec.validate(it); assertEquals(tales, it.tales); assertEquals(home, it.home) }
    private val large = setOf(TaleKind.CORRIDOR, TaleKind.YARDS, TaleKind.RETURNEES, TaleKind.INQUIRY)

    private val mira = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
    private fun calm(path: LifePath, friend: Boolean): WorldState {
        var w = OpeningScenario.create(path.draft().copy(name = "Ari Sol").let { if (friend) it.copy(circle = CircleMode.PARTNER, companion = mira) else it }.commander()).let { w -> if (w.servicePlan.firstDay != null) w.run(ServiceOrder.CloseDay(id(), w.playerId)) else w }.let(CouncilDesk::convene)
        while (w.hour < 25 * 24) w = Simulation.advance(w, 24, false).world
        w = Simulation.advance(w, 9, false).world
        return w.copy(tales = emptyList(), affairs = emptyList(), rendezvous = emptyList(), servicePlan = w.servicePlan.copy(dates = emptyList()), journeys = w.journeys.filter { it.personId != w.playerId }, visited = w.systems.associate { it.id to w.hour })
    }

    /** What this story needs is brought about, then the story is asked whether it wants to begin. */
    private fun stage(kind: TaleKind): WorldState {
        val near = kind in setOf(TaleKind.QUARREL, TaleKind.DOORS)
        var w = calm(if (kind in large) LifePath.JEDI_GENERAL else if (near) LifePath.DELEGATE else LifePath.CITIZEN, near)
        if (kind in large) w = w.copy(council = w.council.copy(influence = 30, fund = 20_000), account = w.account.copy(balance = Resources(9_000, 900, 900)))
        val friend = w.relationshipsByPerson[w.playerId].orEmpty().map { it.to }.filter { it !in w.unmet && it !in w.captivity }.mapNotNull { w.peopleById[it] }.filter { p -> p.age >= 18 && w.ships.none { it.commanderId == p.id } && ChatDesk.staff(w).none { it.id == p.id } }.sortedWith(compareBy({ it.id != Encounters.companion }, { it.id.value })).let { l -> l.firstOrNull { p -> Bonds.dependence(w, w.playerId, p.id) == null } ?: l.first() }
        w = w.copy(relationships = w.relationships.map { r -> if (setOf(r.from, r.to) != setOf(w.playerId, friend.id)) r else r.copy(trust = 62, sympathy = 60, affection = 50, lastInteractionHour = w.hour, types = r.types - RelationshipType.SUPERVISOR + RelationshipType.FRIEND + RelationshipType.CLOSE_FRIEND + if (near) setOf(RelationshipType.PARTNER) else emptySet()) },
            people = w.people.map { p -> when (p.id) { friend.id -> p.copy(locationId = w.player.locationId, aboard = null, memories = if (kind == TaleKind.QUARREL) listOf(CharacterMemory(w.hour - 30, w.playerId, EventKind.CONFLICT, -5, w.player.locationId, "Ein Abend, zu dem du nicht gekommen bist")) else emptyList(),
                    condition = if (kind == TaleKind.COMEBACK) CharacterCondition(health = 60, stress = 66) else CharacterCondition(health = 95, stress = 10))
                w.playerId -> p.copy(condition = p.condition.copy(health = 90, stress = 10, reputation = 30)); else -> p } },
            accounts = w.accounts.map { if (it.id == w.player.accountId) it.copy(balance = Resources(900, 0, 0)) else it }, journeys = w.journeys.filter { it.personId != friend.id })
        when (kind) {
            TaleKind.ENDEAVOUR -> w = w.copy(home = w.home.copy(aspirations = listOf(Aspiration(friend.id, AspirationKind.INSTRUMENT, w.hour - 400, 55))))
            TaleKind.DUTYCALL -> { val hour = NpcDay.nextFree(w, w.peopleById.getValue(friend.id), w.hour + 12)!!; w = w.copy(nextId = w.nextId + 1, rendezvous = listOf(Rendezvous(EntityId("date.run.${w.nextId}"), friend.id, hour, w.player.locationId, "ein Spaziergang", Chats.direct(friend.id), activity = Leisure.WALK))) }
            TaleKind.INQUIRY -> { val f = w.fleets.first { w.canCommand(w.playerId, it) && it.voyage == null }; val foe = w.factions.first { it.allegiance == Allegiance.SEPARATIST }.id
                w = w.copy(battleReports = w.battleReports + report(EntityId("system.umbara"), w.hour - 60, w.hour - 48, w.player.factionId, foe, foe, "Verloren", setOf(f.id))) }
            TaleKind.RETURNEES -> { val f = w.fleets.first { w.canCommand(w.playerId, it) }; val foe = w.factions.first { it.allegiance == Allegiance.SEPARATIST }.id
                w = w.copy(battleReports = w.battleReports + report(EntityId("system.umbara"), w.hour - 60, w.hour - 48, w.player.factionId, foe, w.player.factionId, "Gewonnen", setOf(f.id))) }
            TaleKind.YARDS -> { val y = w.shipyards.first { w.canCommission(w.playerId, it) && it.supervisorId != w.playerId }; w = w.copy(account = w.account.copy(balance = Resources(90_000, 9_000, 900)))
                while (w.activeOrdersAt(y.id).size < y.slots) w = w.run(Order.Commission(id(), w.playerId, y.id, EntityId("hull.arquitens"))) }
            TaleKind.CORRIDOR -> w = w.copy(systems = w.systems.map { if (it.economy == null || it.controllerId != w.player.factionId) it else it.copy(economy = it.economy!!.copy(security = 58)) })
            else -> Unit
        }
        if (kind.group != TaleGroup.JOURNEY) return checkNotNull(TaleDesk.draw(w, kind)) { "$kind findet keinen Anlass" }
        // Journeys depend on the way itself, so several ways are tried.
        for (s in w.systems.filter { it.controllerId == w.player.factionId && it.id != w.player.locationId }) {
            if (kind == TaleKind.BEACON) { TaleDesk.draw(w.copy(people = w.people.map { if (it.id == w.playerId) it.copy(locationId = s.id, aboard = null) else it }), kind)?.let { return it }; continue }
            val away = (Simulation.dispatch(w, SocietyOrder.Travel(id(), w.playerId, s.id)) as? OrderResult.Applied)?.world ?: continue
            val fought = if (kind == TaleKind.WRECKS) away.copy(battleReports = away.battleReports + report(s.id, 10, 20, w.player.factionId, w.player.factionId, null, "Alt", emptySet())) else away
            TaleDesk.draw(fought, kind)?.let { return it }
        }
        error("$kind findet keinen Weg")
    }

    private fun report(place: EntityId, from: Long, to: Long, a: EntityId, b: EntityId, victor: EntityId?, text: String, fleets: Set<EntityId>) = BattleReport(EntityId("report.test"), EntityId("battle.test"), place, from, to, a, b, victor, 3, 2, 3, 2, summary = text, attackerFleetIds = fleets)
    private class End(val tale: Tale, val changed: Boolean)

    private fun walk(kind: TaleKind): List<End> {
        val begin = stage(kind).copy(holonet = HoloSettings(pace = ChatPace.RARE)); val ends = mutableListOf<End>(); val own = begin.tales.last().id; var steps = 0
        fun state(w: WorldState) = listOf(w.systems.map { it.economy }, w.relationshipsByPerson[w.playerId], w.home.residence, w.home.household, w.routes, w.shipyards.map { it.slots }, w.orders.map { it.readyHour }, w.memberships.filter { it.personId == w.playerId }, w.player.condition.reputation, w.accounts.first { it.id == w.player.accountId }.balance)
        fun go(from: WorldState, depth: Int) {
            var w = from; val limit = w.hour + 90 * 24
            while (w.tales.first { it.id == own }.let { it.open && !it.asks } && w.hour < limit) w = Simulation.advance(w, 12, false).world
            SaveCodec.validate(w); steps++
            val t = w.tales.first { it.id == own }
            if (!t.open) { ends += End(t, state(w).zip(state(begin)).any { (a, b) -> a != b }); return }
            assertTrue("$kind bleibt hängen in ${t.chapter}: $t", t.asks); assertTrue("$kind endet nicht: ${t.path}", depth < 7)
            val page = TaleDesk.page(w, t); assertTrue("$kind ${t.chapter}: $page", page.title.isNotBlank() && page.text.length > 20 && page.choices.size >= 2); assertFalse("offene Platzhalter: ${page.text}", "{" in page.text || "|" in page.text || "null" in page.text)
            assertTrue("$kind/${t.chapter}: kein Weg offen: ${page.choices}", page.choices.any { it.reason == null })
            if (depth == 0) w = w.reload()
            for (c in page.choices.filter { it.reason == null }) go(w.run(TaleOrder.Decide(id(), w.playerId, t.id, c.key)), depth + 1)
            if (depth == 0) { var late = w; while (late.hour < t.untilHour) late = Simulation.advance(late, (t.untilHour - late.hour).coerceIn(1, 100).toInt(), false).world; assertNotEquals("Schweigen führt weiter", t.chapter to true, late.tales.first { it.id == own }.let { it.chapter to it.open }); go(late, 1) }
        }
        go(begin, 0); return ends
    }

    private fun check(kind: TaleKind) {
        val ends = walk(kind); val names = ends.map { it.tale.ending }.distinct()
        println("GESCHICHTE | ${kind.label} | ${kind.group.label} | ${ends.size} Wege | Enden: ${ends.groupBy { it.tale.ending }.map { (k, v) -> "$k ${v.size}" }} | ${TaleDesk.chapters(kind)} Abschnitte, längster Weg ${ends.maxOf { it.tale.path.size }} Entscheidungen")
        assertTrue("$kind hat nur $names", names.size >= 3); assertTrue("$kind: Abschnitte", TaleDesk.chapters(kind) >= (if (kind.group == TaleGroup.ARC) 4 else 3))
        assertTrue("$kind: gute und schlechte Enden", ends.map { it.tale.outcome }.distinct().size >= 2); assertTrue("$kind verändert die Welt", ends.count { it.changed } * 2 >= ends.size)
        ends.forEach { assertTrue("${it.tale}", it.tale.result.isNotBlank() && it.tale.log.isNotEmpty() && "null" !in it.tale.result && "{" !in it.tale.result) }
    }

    @Test fun spontaneous() = check(TaleKind.SPONTANEOUS)
    @Test fun absence() = check(TaleKind.ABSENCE)
    @Test fun comeback() = check(TaleKind.COMEBACK)
    @Test fun endeavour() = check(TaleKind.ENDEAVOUR)
    @Test fun dutyCall() = check(TaleKind.DUTYCALL)
    @Test fun venture() = check(TaleKind.VENTURE)
    @Test fun quarrel() = check(TaleKind.QUARREL)
    @Test fun doors() { check(TaleKind.DOORS); assertTrue("auch der zweite Schlüssel wird gemacht", walk(TaleKind.DOORS).any { it.tale.ending == "Zwei Schlüssel" }) }
    @Test fun corridor() = check(TaleKind.CORRIDOR)
    @Test fun yards() = check(TaleKind.YARDS)
    @Test fun returnees() = check(TaleKind.RETURNEES)
    @Test fun inquiry() = check(TaleKind.INQUIRY)
    @Test fun wrecks() = check(TaleKind.WRECKS)
    @Test fun passengers() = check(TaleKind.PASSENGERS)
    @Test fun beacon() = check(TaleKind.BEACON)
}

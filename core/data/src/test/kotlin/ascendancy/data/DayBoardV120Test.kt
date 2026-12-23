package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The living duty plan from the first hour on: what it offers, what an offer does, what is left of it. Every career, both genders, with loading in between. */
class DayBoardV120Test {
    private var serial = 0
    private fun id() = EntityId("cmd.board-${++serial}")
    private val lina = Encounters.companion
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    private fun WorldState.run(order: Order): WorldState = when (val r = Simulation.dispatch(this, order)) { is OrderResult.Applied -> r.world.also(SaveCodec::validate); else -> throw AssertionError("$order -> $r") }
    private fun WorldState.take(o: DayBoard.Offer) = run(o.order(id(), playerId))
    private fun WorldState.until(hour: Long): WorldState { var w = this; while (w.hour < hour) w = Simulation.advance(w, 1, false).world; return w }
    private fun begin(path: LifePath, role: CompanionRole = CompanionRole.NONE, me: CharacterGender = CharacterGender.FEMALE, other: CharacterGender = CharacterGender.MALE): WorldState {
        val d = CompanionRoles.choose(path.draft().copy(name = "Ari Sol", gender = me.label, pronouns = me.pronouns), role).let { if (role == CompanionRole.NONE) it else it.copy(companion = it.companion.copy(name = "Lina Vale", gender = other.label, pronouns = other.pronouns)) }
        assertEquals("$path $role", emptyList<String>(), Encounters.problems(d)); return OpeningScenario.create(d.commander())
    }

    @Test fun everyCareerIsOfferedSomethingThatCanBeDone() {
        val seen = sortedMapOf<String, Int>(); val poor = mutableListOf<String>()
        for (path in LifePath.entries) {
            var w = begin(path); var days = 0; var offered = 0; val kinds = sortedSetOf<String>()
            repeat(14) { day ->
                w = w.until(day * 24L + 8).reload(); val board = DayBoard.of(w); assertEquals("the same after loading", board, DayBoard.of(w.reload())); assertTrue(board.duties.size <= DayBoard.DUTIES); assertEquals(board.duties.size, board.duties.map { it.kind }.distinct().size)
                val all = board.duties + listOfNotNull(board.leisure); days++; if (all.isNotEmpty()) offered++ else if (w.playerId !in w.captivity && !w.travelling(w.playerId)) assertNotNull("$path $day: no offer and no word", board.hint)
                for (o in all) { assertTrue("$path ${o.key}", o.effects.isNotEmpty() && o.reason.isNotBlank() && o.cost.isNotBlank()); assertTrue("${o.key} ${o.hour}", o.hour > w.hour); w.take(o); kinds += o.kind?.name ?: "PRIVAT"; seen.merge(o.kind?.name ?: "PRIVAT", 1, Int::plus) }
                board.duties.firstOrNull()?.let { w = w.take(it) }
            }
            println("MESSWERT | DIENSTPLAN | $path | $offered von $days Tagen mit Angebot | $kinds"); if (offered < 5) poor += "$path $offered"
        }
        println("MESSWERT | DIENSTPLAN | Angebote $seen"); assertTrue("$poor", poor.isEmpty())
    }

    /** New campaign, assignment on the first day, a fitting duty, the other one answers, something has changed, it stands in the story, and loading keeps it all. */
    @Test fun theWholeWayAndNothingTwice() {
        for ((path, role, me, other) in listOf(listOf(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN, CharacterGender.FEMALE, CharacterGender.MALE), listOf(LifePath.JEDI_GENERAL, CompanionRole.COMMANDER, CharacterGender.MALE, CharacterGender.FEMALE), listOf(LifePath.COMMANDER, CompanionRole.COMMANDER, CharacterGender.FEMALE, CharacterGender.FEMALE), listOf(LifePath.WATCH, CompanionRole.COLLEAGUE, CharacterGender.MALE, CharacterGender.MALE))) {
            val name = "$path $role"; var w = begin(path as LifePath, role as CompanionRole, me as CharacterGender, other as CharacterGender); assertEquals(1, w.officialAssignments.size); assertTrue("the first day comes first", DayBoard.of(w).empty)
            w = w.run(ServiceOrder.Acknowledge(id(), w.playerId)).run(ServiceOrder.Receive(id(), w.playerId, Welcome.WARM)).run(ServiceOrder.CloseDay(id(), w.playerId))
            assertEquals("$name: ${w.story.entries}", 1, w.story.entries.count { it.key == "assigned.${lina.value}" })
            val board = DayBoard.of(w); val offer = board.duties.firstOrNull { it.person == lina } ?: throw AssertionError("$name: $board"); w = w.take(offer).reload()
            assertTrue("$name: not offered again", DayBoard.of(w).duties.none { it.key == offer.key }); val planned = w.servicePlan.open.single(); assertEquals(offer.hour, planned.hour)
            val before = w; w = w.until(planned.end); val held = w.servicePlan.dates.single(); assertFalse("$name: ${held.state}", held.state.open)
            assertNotNull("$name: Lina says something", held.reaction); val outcome = DayBoard.outcome(w)!!; assertEquals(held.reaction, outcome.said); assertTrue(outcome.text.isNotBlank())
            assertEquals("$name: once in the story", 1, w.story.entries.count { it.key == "shared.${lina.value}" }); assertTrue("$name: remembered", held.state == ServiceDateState.FAILURE || w.peopleById.getValue(lina).memories.any { it.note?.startsWith(held.kind.label) == true })
            val changed = before.peopleById.getValue(lina).condition != w.peopleById.getValue(lina).condition || before.relationships != w.relationships || before.groundFormations != w.groundFormations; assertTrue("$name: a consequence", changed)
            val again = w.reload(); assertEquals(w, again); assertTrue("the same duty has to wait", Simulation.dispatch(again, ServiceOrder.Plan(id(), again.playerId, lina, held.kind, again.hour + 2)) is OrderResult.Refused)
            var later = again; repeat(20) { later = Simulation.advance(later, 24, false).world.reload() }
            assertEquals("$name: still once", 1, later.story.entries.count { it.key == "shared.${lina.value}" }); assertEquals(1, later.story.entries.count { it.key == "assigned.${lina.value}" }); assertEquals(held, later.servicePlan.dates.first { it.id == held.id })
            println("MESSWERT | DIENSTPLAN | $name | ${offer.title}: ${held.state.label} | ${held.report} | „${held.reaction}“")
        }
    }

    @Test fun twoDutiesADayAndNoEndlessPractice() {
        var w = begin(LifePath.JEDI_GENERAL, CompanionRole.COMMANDER).let { it.run(ServiceOrder.CloseDay(id(), it.playerId)) }; var most = 0
        repeat(20) { day -> w = w.until(day * 24L + 7); repeat(6) { DayBoard.of(w).duties.firstOrNull()?.let { w = w.take(it) }; w = w.until(w.hour + 3) }
            most = maxOf(most, w.servicePlan.dates.filter { it.state != ServiceDateState.CANCELLED && it.state != ServiceDateState.MISSED }.groupBy { it.hour / 24 }.maxOfOrNull { it.value.size } ?: 0) }
        assertTrue("$most duties on one day", most in 1..3); assertTrue("skills stay human", w.player.skills.scores.values.all { it <= 100 })
    }

    @Test fun storesComeOutOfTheDepot() {
        var w = begin(LifePath.COMMANDER, CompanionRole.COMMANDER).let { it.run(ServiceOrder.CloseDay(id(), it.playerId)) }; val fleet = w.fleets.first { w.attended(it) && w.warships(it.id).isNotEmpty() && it.systemId == w.player.locationId }
        w = w.copy(ships = w.ships.map { if (it.fleetId == fleet.id) it.copy(systems = it.systems.copy(supply = 60, ammo = 55, fuel = 70)) else it }); assertEquals(fleet.id, ServiceDesk.needy(w)?.id); val place = fleet.systemId; val depot = w.system(place).economy!!.stock
        val fill = ServiceDesk.filling(w, fleet.id, 18); assertTrue(fill.ships.isNotEmpty()); assertTrue(fill.fuel <= depot.fuel && fill.alloy <= depot.alloy)
        val hour = (w.hour + 1..w.hour + 30).first { ServiceDesk.check(w, lina, ServiceDateKind.STORES, it) == null }; val start = w.run(ServiceOrder.Plan(id(), w.playerId, lina, ServiceDateKind.STORES, hour)).until(hour + 2); val end = Simulation.advance(start, 1, false).world
        val date = end.servicePlan.dates.last(); assertEquals(ServiceDateKind.STORES, date.kind); println("MESSWERT | DIENSTPLAN | VORRÄTE | ${date.report} | „${date.reaction}“"); assertTrue(end.warships(fleet.id).minOf { it.stock } > start.warships(fleet.id).minOf { it.stock })
        val empty = w.copy(systems = w.systems.map { s -> if (s.id == place) s.copy(economy = s.economy!!.copy(stock = Resources(0, 0, 0))) else s }); assertTrue("an empty depot gives nothing", ServiceDesk.filling(empty, fleet.id, 18).ships.isEmpty())
    }
}

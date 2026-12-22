package ascendancy.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** A fleet of the chosen size on its way to an enemy of the chosen size. The contact itself comes from the ordinary order and the clock. */
internal object TestSpace {
    fun contact(base: WorldState, own: Int, foes: Int): WorldState {
        val fleet = base.fleets.first { base.canCommand(base.playerId, it) && base.shipsByFleet[it.id].orEmpty().size > 1 }; val place = TestGround.umbara
        val enemy = base.fleets.first { it.systemId == place && it.factionId.value == "faction.cis" && !base.shipsByFleet[it.id].isNullOrEmpty() }
        fun more(id: EntityId, count: Int, warships: Boolean): List<Ship> { val there = base.shipsByFleet.getValue(id).filter { !warships || it.hullId != Logistics.TENDER }; val model = there.minBy { s -> base.hulls.first { it.id == s.hullId }.cost.credits }
            return (1..(count - there.size).coerceAtLeast(0)).map { model.copy(id = EntityId("ship.flow-${id.value.substringAfter('.')}-$it"), name = "${if (warships) "RS Probe" else "CS Probe"} $it", commanderId = null, condition = 100) } }
        val drop = base.shipsByFleet.getValue(fleet.id).filter { it.hullId != Logistics.TENDER }.drop(own).map { it.id }.toSet()
        var w = base.copy(ships = base.ships.filterNot { it.id in drop } + more(fleet.id, own, true) + more(enemy.id, foes, false), squadrons = base.squadrons.filterNot { it.carrierShipId in drop })
        w = TestGround.apply(w, SocietyOrder.Board(EntityId("cmd.flow-board"), w.playerId, fleet.id)); w = TestGround.apply(w, MilitaryOrder.IssueMission(EntityId("cmd.flow-attack"), w.playerId, fleet.id, MissionKind.ATTACK, place))
        while (w.battles.none { fleet.id in it.attackerFleetIds }) w = Simulation.advance(w, 24).world
        return w
    }
}

abstract class SpaceFlow(own: Int, foes: Int, private val name: String) : UiFlow(LifePath.JEDI_GENERAL, { TestSpace.contact(it, own, foes) }) {
    private val fleet get() = world.battles.first { b -> b.attackerFleetIds.any { world.canCommand(world.playerId, world.fleet(it)) } }.attackerFleetIds.first { world.canCommand(world.playerId, world.fleet(it)) }
    protected val session get() = vm.battle.value!!
    private var before = 0; private var mine = EntityId("fleet.none")

    /** Register of operations, file of the battle, briefing, the whole group, one order, start and pause. */
    protected fun begin() {
        enter(); mine = fleet; before = world.shipsByFleet.getValue(mine).size
        tab("nav_MANAGE"); compose.onNode(hasText("Einsätze") and hasClickAction()).performClick(); compose.waitForIdle()
        listed("battle_${world.battles.first { mine in it.attackerFleetIds }.id.value}"); tap("battle_${world.battles.first { mine in it.attackerFleetIds }.id.value}"); tap("battle_lead"); settle { vm.battle.value != null }; tag("tactical_screen")
        tag("battle_briefing"); shot("raum-$name-1-lage"); tap("briefing_close")
        tap("battle_all"); tap("battle_move"); compose.onNodeWithTag("battlefield").performTouchInput { click(Offset(width * 0.5f, height * 0.42f)) }; compose.waitUntil(10_000) { idle(); session.commands == 1 }
        val ships = session.units.count { it.commanded && !it.squadron }; assertTrue(session.units.filter { it.commanded && !it.squadron && it.active }.all { it.order == TacticalOrderKind.MOVE }); assertTrue("$ships", ships >= 1)
        assertEquals("angehalten geschieht nichts", 0, session.tick); run(80); shot("raum-$name-2-anflug")
        val held = session.tick; repeat(5) { idle() }; Thread.sleep(300); assertEquals("die Pause hält", held, session.tick)
    }
    /** Lets the battle run for a while and stops it again, with the keys a player has. */
    protected fun run(ticks: Int) { val goal = session.tick + ticks; tag("battle_pause").performClick(); compose.waitUntil(Host.PATIENCE) { step(); session.finished || session.tick >= goal }
        if (!session.finished) compose.runOnUiThread { vm.playBattle(0) }; compose.waitUntil(20_000) { idle(); !vm.battleClockActive } }
    protected fun over() { compose.waitUntil(Host.PATIENCE * 2) { step(); vm.battle.value?.finished == true && seen("battle_conclude") } }
    protected fun step() { idle() }
    protected fun handOver() { tap("battle_orders"); tap("battle_delegate"); tag("battle_confirm").performClick(); over() }
    /** Report and inventory say the same, and the save that is on the disk says it too. */
    protected fun report(check: (BattleReport, Int) -> Unit) {
        shot("raum-$name-4-ausgang"); tag("battle_conclude").performClick(); settle { vm.battle.value == null }; tag("report_figures"); shot("raum-$name-5-bericht")
        val r = world.battleReports.last { mine in it.attackerFleetIds }; val left = world.shipsByFleet[mine].orEmpty().size; assertTrue(r.led); assertEquals("Bericht und Bestand", before - left, r.attackerShipsBefore - r.attackerShipsAfter); assertNull(world.tactical); assertTrue(world.battles.none { it.id == r.battleId })
        check(r, before - left)
    }
    protected fun home(r: BattleReport) = assertNotEquals("der Verband ist nicht mehr dort", r.systemId, world.fleetsById[mine]?.systemId)
}

/** Three ships against one that would rather leave: quick selection, the camera that follows, an attack to the end. */
abstract class SmallSpaceFlow : SpaceFlow(2, 1, "klein") {
    @Test fun attackUntilTheOrbitIsFree() {
        begin(); tap("battle_follow"); assertTrue(vm.followBattle); run(60); shot("raum-klein-3-kamera")
        compose.onNodeWithTag("battlefield").performTouchInput { swipe(Offset(width * 0.5f, height * 0.5f), Offset(width * 0.62f, height * 0.42f)) }; compose.waitForIdle()
        if (session.finished.not()) { compose.onNodeWithContentDescription("Kamera wieder folgen lassen").assertExists(); tap("battle_follow"); tap("battle_overview"); assertFalse(vm.followBattle)
            tap("battle_orders"); tap("pick_ships"); tap("battle_orders"); tap("battle_attack"); tap("battle_expand"); compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag("roster_enemy"))).onFirst().performClick(); compose.waitForIdle()
            compose.waitUntil(10_000) { idle(); session.units.any { it.commanded && it.order == TacticalOrderKind.ATTACK } }; tap("battle_expand"); if (!session.finished) handOver() }
        over(); report { r, lost -> assertEquals(world.player.factionId, r.victorFactionId); assertTrue("$lost", lost <= 1); assertEquals(world.player.factionId, world.system(r.systemId).orbitalControllerId) }
    }
}

/** An even fight that is broken off: the fleet comes home, the orbit stays with the enemy. */
abstract class MediumSpaceFlow : SpaceFlow(4, 4, "mittel") {
    @Test fun retreatInTime() {
        begin(); tag("battle_retreat").performClick(); tag("battle_confirm").performClick(); compose.waitUntil(10_000) { idle(); session.units.any { it.order == TacticalOrderKind.RETREAT } }; shot("raum-mittel-3-rueckzug")
        tag("battle_fast").performClick(); over(); report { r, _ -> assertNotEquals("kein Sieg", world.player.factionId, r.victorFactionId); home(r) }
    }
}

/** Far too many of them. A defeat is a result like any other: ships are gone, the story goes on. */
abstract class LargeSpaceFlow : SpaceFlow(5, 14, "gross") {
    @Test fun aDefeatIsCountedAndTheGameGoesOn() {
        begin(); run(200); shot("raum-gross-3-gefecht"); if (!session.finished) handOver(); over()
        report { r, lost -> assertTrue("Verluste: $lost", lost >= 1); assertNotEquals(world.player.factionId, r.victorFactionId) }
        val hour = world.hour; compose.runOnIdle { vm.skipTo(hour + 24) }; settle { true }; assertTrue(world.hour > hour)
    }
}

/** More room on board: further ships of the class that is built for landings. */
private fun WorldState.withTransports(count: Int): WorldState { val fleet = fleets.first { canCommand(playerId, it) && shipsByFleet[it.id].orEmpty().size > 1 }; 
    return copy(ships = ships + (1..count).map { Ship(EntityId("ship.flow-carrier-$it"), "RS Träger $it", EntityId("hull.acclamator"), fleet.id, null, 100, 0) }) }

abstract class GroundFlow(units: Map<String, Int>, enemy: Map<String, Int>, private val name: String) : UiFlow(LifePath.JEDI_GENERAL, { TestGround.orbit(it.withTransports(units.values.sum() / 3), units = units, enemy = enemy) }) {
    protected val session get() = vm.ground.value!!
    private var before = 0
    protected fun begin() {
        enter(); before = world.formationsById.getValue(TestGround.troops).totalElements; listed("today_troops"); tap("today_troops"); tap("start_ground_op"); settle { world.groundOperations.any { TestGround.troops in it.attackerFormationIds } }; tap("ground_lead"); settle { vm.ground.value != null }
        tag("ground_screen"); shot("boden-$name-1-beginn"); tap("ground_all"); tap("ground_move"); compose.onNodeWithTag("ground_field").performTouchInput { click(Offset(width * 0.5f, height * 0.45f)) }; compose.waitUntil(10_000) { idle(); session.commands == 1 }
        tap("ground_follow"); run(200); shot("boden-$name-2-vormarsch"); val held = session.tick; Thread.sleep(300); idle(); assertEquals("die Pause hält", held, session.tick)
    }
    protected fun run(ticks: Int) { val goal = session.tick + ticks; tag("ground_pause").performClick(); compose.waitUntil(Host.PATIENCE) { idle(); session.finished || session.tick >= goal }; if (!session.finished) compose.runOnUiThread { vm.playBattle(0) }; compose.waitUntil(20_000) { idle(); !vm.battleClockActive } }
    protected fun over() { compose.waitUntil(Host.PATIENCE * 2) { idle(); vm.ground.value?.finished == true && seen("ground_conclude") } }
    protected fun report(check: (GroundReport) -> Unit) { shot("boden-$name-3-ausgang"); tag("ground_conclude").performClick(); settle { vm.ground.value == null }; tag("ground_report"); shot("boden-$name-4-bericht"); val r = world.groundReports.last(); assertTrue(r.led); assertNull(world.ground)
        assertTrue("Bestand: $before → ${world.formationsById[TestGround.troops]?.totalElements}", (world.formationsById[TestGround.troops]?.totalElements ?: 0) <= before); check(r) }
}

/** A platoon against a handful, handed over to the officers after the first contact. */
abstract class SmallGroundFlow : GroundFlow(mapOf("clone-p1" to 4), mapOf("b1" to 2), "klein") {
    @Test fun takeTheGround() { begin(); if (!session.finished) { tap("ground_orders"); tap("ground_delegate"); tag("ground_confirm").performClick() }; over(); report { assertEquals("$it", GroundGrade.SUCCESS, it.grade) } }
}

/** Many troops against more, and the order to come back. */
abstract class LargeGroundFlow : GroundFlow(mapOf("clone-p1" to 12, "arc-trooper" to 3), mapOf("b1" to 12, "b2" to 6, "droideka" to 4), "gross") {
    @Test fun bringThemBack() { begin(); tap("ground_retreat"); tag("ground_confirm").performClick(); compose.waitUntil(10_000) { idle(); session.squads.any { it.order == SquadOrder.RETREAT } }; tag("ground_fast").performClick(); if (vm.battleSpeed == 0) tag("ground_pause").performClick(); over(); report { assertNotEquals("$it", GroundGrade.SUCCESS, it.grade) } }
}

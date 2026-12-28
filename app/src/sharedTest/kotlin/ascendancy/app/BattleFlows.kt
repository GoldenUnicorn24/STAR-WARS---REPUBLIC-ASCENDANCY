package ascendancy.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** A fleet of the chosen size on its way to an enemy of the chosen size. The contact itself comes from the ordinary order and the clock. */
internal object TestSpace {
    /** The enemy above Umbara has brought a second ship, so that the visit costs something. */
    fun weak(w: WorldState): WorldState { val enemy = w.fleets.first { it.systemId == TestGround.umbara && it.factionId.value == "faction.cis" && !w.shipsByFleet[it.id].isNullOrEmpty() }; val model = w.shipsByFleet.getValue(enemy.id).first(); return w.copy(ships = w.ships + model.copy(id = EntityId("ship.flow-second"), name = "CS Zweite", commanderId = null)) }

    fun contact(base: WorldState, own: Int, foes: Int): WorldState {
        val fleet = base.fleets.first { base.canCommand(base.playerId, it) && base.shipsByFleet[it.id].orEmpty().size > 1 }; val place = TestGround.umbara
        val enemy = base.fleets.first { it.systemId == place && it.factionId.value == "faction.cis" && !base.shipsByFleet[it.id].isNullOrEmpty() }
        fun more(id: EntityId, count: Int, warships: Boolean): List<Ship> { val there = base.shipsByFleet.getValue(id).filter { !warships || it.hullId != Logistics.TENDER }; val model = there.minBy { s -> base.hulls.first { it.id == s.hullId }.cost.credits }
            return (1..(count - there.size).coerceAtLeast(0)).map { model.copy(id = EntityId("ship.flow-${id.value.substringAfter('.')}-$it"), name = "${if (warships) "RS Probe" else "CS Probe"} $it", commanderId = null, condition = 100) } }
        val drop = base.shipsByFleet.getValue(fleet.id).filter { it.hullId != Logistics.TENDER }.drop(own).map { it.id }.toSet()
        var w = base.copy(ships = base.ships.filterNot { it.id in drop } + more(fleet.id, own, true) + more(enemy.id, foes, false), squadrons = base.squadrons.filterNot { it.carrierShipId in drop })
        w = TestGround.apply(w, SocietyOrder.Board(EntityId("cmd.flow-board"), w.playerId, fleet.id)); w = TestGround.apply(w, MilitaryOrder.IssueMission(EntityId("cmd.flow-attack"), w.playerId, fleet.id, MissionKind.ATTACK, place))
        while (w.battles.none { fleet.id in it.attackerFleetIds }) { check(w.hour < 2_400) { "The enemy has left and has not come back" }; w = Simulation.advance(w, 24).world }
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
        shot("raum-$name-4-ausgang"); settle { true }; tag("battle_conclude").assertIsEnabled().performClick(); settle { vm.battle.value == null }; tag("report_figures"); shot("raum-$name-5-bericht")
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
        enter(); before = world.formationsById.getValue(TestGround.troops).totalElements; overview(); tap("today_troops"); tap("start_ground_op"); settle { world.groundOperations.any { TestGround.troops in it.attackerFormationIds } }; tap("ground_lead"); settle { vm.ground.value != null }
        tag("ground_screen"); shot("boden-$name-1-beginn"); tap("ground_all"); tap("ground_move"); compose.onNodeWithTag("ground_field").performTouchInput { click(Offset(width * 0.5f, height * 0.45f)) }; compose.waitUntil(10_000) { idle(); session.commands == 1 }
        tap("ground_follow"); run(200); shot("boden-$name-2-vormarsch"); val held = session.tick; Thread.sleep(300); idle(); assertEquals("die Pause hält", held, session.tick)
    }
    protected fun run(ticks: Int) { val goal = session.tick + ticks; tag("ground_pause").performClick(); compose.waitUntil(Host.PATIENCE) { idle(); session.finished || session.tick >= goal }; if (!session.finished) compose.runOnUiThread { vm.playBattle(0) }; compose.waitUntil(20_000) { idle(); !vm.battleClockActive } }
    protected fun over() { compose.waitUntil(Host.PATIENCE * 2) { idle(); vm.ground.value?.finished == true && seen("ground_conclude") } }
    protected fun report(check: (GroundReport) -> Unit) { shot("boden-$name-3-ausgang"); settle { true }; tag("ground_conclude").assertIsEnabled().performClick(); settle { vm.ground.value == null }; tag("ground_report"); shot("boden-$name-4-bericht"); val r = world.groundReports.last(); assertTrue(r.led); assertNull(world.ground)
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

/** From the yard into the fight and back to the yard, by touch, and read from the disk again in between. */
abstract class SupplyFlow : UiFlow(LifePath.JEDI_GENERAL, { TestSpace.weak(it) }) {
    private val fleet = EntityId("fleet.first")
    @Test fun needYardDeliveryBattleRepair() {
        enter(); tab("nav_MANAGE")
        compose.onNode(hasText("Produktion") and isSelectable()).performClick()
        compose.waitForIdle()
        val ships = world.shipsByFleet.getValue(fleet).size
        val credits = world.account.balance.credits
        tap("fast_hull.arquitens")
        compose.onNodeWithText("Bauauftrag verbindlich erteilen").performClick()
        settle { world.orders.any { it.hullId.value == "hull.arquitens" } }
        val job = world.orders.last { it.hullId.value == "hull.arquitens" }
        assertTrue(world.account.balance.credits < credits)
        shot("kette-1-werft")
        repeat(20) { if (world.hour < job.readyHour) { compose.runOnIdle { vm.skipTo(job.readyHour) }
        settle { true } } }
        assertEquals("geliefert", ships + 1, world.shipsByFleet.getValue(fleet).size)
        assertTrue(world.orders.none { it.id == job.id })
        compose.runOnIdle { vm.submit { id, actor -> SocietyOrder.Board(id, actor, fleet) } }
        settle { world.player.aboard == fleet }
        // The enemy moves as well. Whoever finds an orbit empty looks for the next one, as a player would.
        repeat(8) { if (world.battles.none { fleet in it.attackerFleetIds }) {
            val goal = world.fleets.filter { it.factionId.value == "faction.cis" && it.voyage == null && it.systemId != world.fleet(fleet).systemId }.groupBy { it.systemId }.mapValues { (_, f) -> f.sumOf { world.shipsByFleet[it.id].orEmpty().size } }.filterValues { it > 0 }.keys
                .mapNotNull { s -> (MilitaryRules.issueMission(world, world.playerId, fleet, MissionKind.ATTACK, s) as? Quote.Available)?.value?.let { s to it.hours } }.minByOrNull { it.second }?.first ?: TestGround.umbara
            compose.runOnIdle { vm.submit { id, actor -> MilitaryOrder.IssueMission(id, actor, fleet, MissionKind.ATTACK, goal) } }; settle { true }
            repeat(40) { if (world.battles.none { b -> fleet in b.attackerFleetIds } && world.fleet(fleet).voyage != null) { val to = world.hour + 24; compose.runOnIdle { vm.skipTo(to) }; settle { true } } } } }
        val battle = checkNotNull(world.battles.firstOrNull { fleet in it.attackerFleetIds }) { "Tag ${world.hour / 24}, in ${world.fleet(fleet).systemId.value}, Einsätze ${world.missions.filter { it.fleetId == fleet }.map { it.targetSystemId.value + " " + it.status }}, Berichte ${world.battleReports.filter { fleet in it.attackerFleetIds }.map { it.summary }}, Meldung ${vm.notice}" }.id
        compose.onNode(hasText("Einsätze") and isSelectable()).performClick()
        compose.waitForIdle()
        tap("battle_${battle.value}")
        tap("battle_lead")
        settle { vm.battle.value != null }
        tag("briefing_begin").performClick()
        compose.waitUntil(Host.PATIENCE) { idle(); vm.battle.value!!.let { it.tick > 60 || it.finished } }
        compose.runOnUiThread { vm.playBattle(0) }
        compose.waitUntil(20_000) { idle(); !vm.battleClockActive }
        if (!vm.battle.value!!.finished) { tap("battle_orders")
        tap("battle_delegate")
        tag("battle_confirm").performClick() }
        compose.waitUntil(Host.PATIENCE * 2) { idle(); vm.battle.value?.finished == true && seen("battle_conclude") }
        settle { true }
        tag("battle_conclude").assertIsEnabled().performClick()
        settle { vm.battle.value == null }
        tag("report_figures")
        shot("kette-2-bericht")
        val hurt = world.shipsByFleet.getValue(fleet).filter { it.condition < 100 }
        assertTrue("Schaden aus dem Gefecht", hurt.isNotEmpty())
        // Home, then the yard. The link in the report leads to the ship that needs it.
        val kuat = EntityId("system.kuat")
        // A ship that cannot jump is patched up first, with the button in the report.
        repeat(3) { world.warships(fleet).firstOrNull { !it.canJump && world.activeEmergencyOrderFor(it.id) == null }?.let { ship -> tap("aftercare_jump_${ship.id.value}"); settle { world.activeEmergencyOrderFor(ship.id) != null }
            repeat(6) { if (world.activeEmergencyOrderFor(ship.id) != null) { val to = world.hour + 24; compose.runOnIdle { vm.skipTo(to) }; settle { true } } } } }
        compose.runOnIdle { vm.submit { id, actor -> Order.Move(id, actor, fleet, kuat) } }
        settle { true }
        assertNotNull("Heimflug: ${(Rules.flight(world, world.playerId, fleet, kuat) as? Quote.Blocked)?.reason}, ${vm.notice}", world.fleet(fleet).voyage)
        repeat(60) { if (world.fleet(fleet).let { it.voyage != null || it.systemId != kuat }) { val to = world.hour + 24
        compose.runOnIdle { vm.skipTo(to) }
        settle { true } } }
        assertEquals(kuat, world.fleet(fleet).systemId)
        val worst = world.shipsByFleet.getValue(fleet).minBy { it.condition }
        tap("report_repair")
        shot("kette-3-schiff")
        tap("repair")
        compose.onNodeWithText("Reparatur beauftragen").performClick()
        settle { world.orders.any { it.repairOf != null } }
        val repair = world.orders.last { it.repairOf != null }
        repeat(20) { if (world.hour < repair.readyHour) { compose.runOnIdle { vm.skipTo(repair.readyHour) }
        settle { true } } }
        assertEquals("wieder ganz", 100, world.ships.first { it.id == repair.repairOf }.condition)
        shot("kette-4-repariert")
        assertNotNull(worst)
    }
}

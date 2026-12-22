package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** A ship that is driven out of the system while it is being repaired. Up to 0.7.0 the order stayed behind and the campaign could not be saved any more. */
class StrandedRepairV080Test {
    @Test fun aRepairEndsWhenTheShipIsNoLongerAtItsYard() {
        val start = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol").commander())
        val yard = start.shipyards.first { it.factionId == start.player.factionId && start.fleets.any { f -> f.systemId == it.systemId && start.attended(f) } }
        val fleet = start.fleets.first { it.systemId == yard.systemId && start.attended(it) }
        val ships = start.shipsByFleet.getValue(fleet.id).take(2)
        var w = start.copy(ships = start.ships.map { if (it in ships) it.copy(condition = 50) else it })
        for ((i, ship) in ships.withIndex()) w = (Simulation.dispatch(w, Order.Repair(EntityId("cmd.repair-$i"), w.playerId, yard.id, ship.id)) as? OrderResult.Applied)?.world ?: w
        val running = w.orders.filter { it.repairOf != null }; assertTrue("mindestens eine Reparatur läuft", running.isNotEmpty())
        val before = w.account.balance.credits
        // The fleet is somewhere else, as after a lost battle or when an orbit has to be given up.
        val refuge = w.systems.first { it.controllerId == w.player.factionId && it.id != yard.systemId }.id
        val away = w.copy(fleets = w.fleets.map { if (it.id == fleet.id) it.copy(systemId = refuge) else it }, squadrons = w.squadrons.map { if (it.carrierShipId in w.shipsByFleet.getValue(fleet.id).map { s -> s.id }) it.copy(systemId = refuge) else it },
            groundFormations = w.groundFormations.map { if (it.embarkedFleetId == fleet.id) it.copy(systemId = refuge) else it }, people = w.people.map { p -> if (p.aboard == fleet.id || w.ships.any { it.fleetId == fleet.id && it.commanderId == p.id }) p.copy(locationId = refuge) else p })
        val next = Simulation.advance(away, 1, false).world
        SaveCodec.validate(next)
        assertTrue(next.orders.none { it.repairOf != null }); assertTrue("der Rest wird erstattet", next.account.balance.credits > before)
        assertEquals(next, SaveCodec.decode(SaveCodec.encode(next)).world)
    }

    /** Half a year in which the front moves through systems with yards. Every day must be one that can be saved. */
    @Test fun everyDayOfHalfAYearCanBeSaved() {
        var w = OpeningScenario.create(LifePath.SECTOR.draft().copy(name = "Ari Sol").commander())
        for (day in 1..180) { var guard = 0; while (w.hour < day * 24L && guard++ < 60) w = Simulation.advance(w, (day * 24L - w.hour).toInt(), false).world; SaveCodec.validate(w) }
    }
}

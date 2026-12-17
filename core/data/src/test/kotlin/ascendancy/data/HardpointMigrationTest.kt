package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** A running battle that was saved with the batteries of the first 0.3.5 builds. */
class HardpointMigrationTest {
    private var counter = 0
    private fun id() = EntityId("cmd.hardpoint-${++counter}")

    private fun battle(): WorldState {
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander()).withoutCommands()
        fun run(order: Order) { w = (Simulation.dispatch(w, order) as OrderResult.Applied).world }
        run(SocietyOrder.Board(id(), w.playerId, EntityId("fleet.first")))
        run(MilitaryOrder.IssueMission(id(), w.playerId, EntityId("fleet.first"), MissionKind.ATTACK, EntityId("system.umbara")))
        while (w.battles.isEmpty()) w = Simulation.advance(w, 100).world
        run(TacticalOrder.Begin(id(), w.playerId, w.battles.single().id))
        var session = TacticalEngine.delegate(w.tactical!!)
        while (session.salvos.isEmpty()) session = TacticalEngine.advance(session, 1)
        return w.copy(tactical = session)
    }

    private fun old(vararg weapons: BatteryState) = weapons.toList()

    @Test fun nothingIsRepairedReloadedOrLost() {
        val w = battle()
        val session = w.tactical!!
        val venator = session.units.single { it.classId.value == "hull.venator" }
        val before = session.copy(units = session.units.map { if (it.id != venator.id) it else it.copy(ammoAtStart = 32, weapons = old(
            BatteryState("heavy.port", cooldown = 21, out = true), BatteryState("heavy.starboard", cooldown = 7), BatteryState("medium.port"), BatteryState("medium.starboard", cooldown = 4, step = 2),
            BatteryState("torpedo", cooldown = 33, ammo = 16), BatteryState("pd.bow"), BatteryState("pd.port", out = true), BatteryState("pd.starboard"), BatteryState("pd.stern", out = true))) })
        val after = HardpointMigration.apply(w.copy(tactical = before)).tactical!!
        val ship = after.unitsById.getValue(venator.id)
        val profile = WeaponCatalog.of(venator.classId)
        assertEquals(profile.hardpoints.map { it.id }, ship.weapons.map { it.id })
        assertEquals("the silenced side stays silent", setOf("heavy.1.port", "heavy.2.port", "heavy.3.port", "heavy.4.port", "pd.flank.port", "pd.aft.port", "pd.aft.starboard"), ship.weapons.filter { it.out }.map { it.id }.toSet())
        val state = ship.weapons.associateBy { it.id }
        assertEquals(7, state.getValue("heavy.1.starboard").cooldown)
        assertEquals("an interrupted salvo reloads completely", profile.byId.getValue("medium.starboard").cooldown, state.getValue("medium.starboard").cooldown)
        assertEquals("half supplied, half of that fired: a quarter is left", profile.hardpoints.sumOf { it.ammo } / 4, ship.weapons.sumOf { it.ammo })
        assertEquals("salvos in flight still arrive", session.salvos, after.salvos)
        assertEquals("the other ships are untouched", session.units - venator, after.units - ship)
        assertEquals("a second load changes nothing", after, HardpointMigration.apply(w.copy(tactical = after)).tactical)
        SaveCodec.validate(w.copy(tactical = after))
        val ids = session.salvos.map { it.id }.toSet()
        val end = TacticalEngine.advance(after, TacticalSession.MAX_TICKS)
        assertTrue(end.finished && end.salvos.none { it.id in ids })
    }

    @Test fun everyOldClassFindsItsWeapons() {
        val catalogs = mapOf(
            "hull.acclamator" to "turbolaser.port turbolaser.starboard torpedo pd.bow pd.port pd.starboard pd.stern",
            "hull.arquitens" to "turbolaser.port turbolaser.starboard quad.port quad.starboard pd.bow pd.port pd.starboard pd.stern",
            "hull.pelta" to "turbolaser.port turbolaser.starboard pd.bow pd.port pd.starboard pd.stern",
            "hull.consular" to "bow stern pd.top", "hull.cr90" to "dual single.port single.starboard pd.top",
            "hull.providence" to "heavy.port heavy.starboard ion laser.port laser.starboard torpedo.port torpedo.starboard ion.pd.port ion.pd.starboard",
            "hull.munificent" to "prow ion twin.port twin.starboard pd.bow pd.port pd.starboard pd.stern",
            "hull.recusant" to "prow heavy.port heavy.starboard medium laser.port laser.starboard pd.bow pd.port pd.starboard pd.stern",
            "hull.lucrehulk" to "turbolaser.port turbolaser.starboard laser.port laser.starboard pd.bow pd.port pd.starboard pd.stern",
        )
        val w = battle()
        for ((hull, ids) in catalogs) {
            val base = w.tactical!!.units.first { !it.squadron }
            fun load(silent: (String) -> Boolean) = HardpointMigration.apply(w.copy(tactical = w.tactical!!.copy(units = listOf(base.copy(classId = EntityId(hull),
                weapons = ids.split(' ').map { BatteryState(it, out = silent(it)) }))))).tactical!!.units.single().weapons
            assertTrue(hull, load { true }.all { it.out })
            assertTrue(hull, load { false }.none { it.out })
            val port = load { it.endsWith(".port") }
            assertTrue("$hull ${port.filter { it.out }.map { it.id }}", port.none { it.out && it.id.endsWith("starboard") })
            if (ids.contains(".port")) assertTrue(hull, port.any { it.out })
        }
    }

    @Test fun aBattleWithHardpointsIsNotTouched() { val w = battle(); assertSame(w, HardpointMigration.apply(w)) }
}

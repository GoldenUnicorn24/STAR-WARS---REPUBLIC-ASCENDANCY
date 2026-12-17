package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import java.util.zip.GZIPInputStream

/** H: saves that version 0.3.5.1 itself has written (tools/legacy), opened and played on with this version. */
class LegacySavesTest {
    private fun bytes(name: String) = GZIPInputStream(requireNotNull(LegacySavesTest::class.java.getResourceAsStream("/legacy/$name.json.gz")) { name }).use { it.readBytes() }
    private fun load(name: String): WorldState {
        val read = SaveCodec.decode(bytes(name))
        assertEquals(11, read.sourceVersion)
        assertTrue("the original is kept", read.needsBackup)
        SaveCodec.validate(read.world)
        val again = SaveCodec.decode(SaveCodec.encode(read.world))
        assertFalse(again.needsBackup)
        assertEquals(read.world, again.world)
        return read.world
    }
    private fun WorldState.days(days: Int): WorldState { var w = this; repeat(days) { w = Simulation.advance(w, 24, false).world }; SaveCodec.validate(w); return w }

    @Test fun aCampaignOfThreeWeeksGoesOn() {
        val w = load("v0351-campaign")
        assertTrue(w.hour == 24L * 24 && w.ships.count { it.fleetId.value == "fleet.first" } >= 5)
        // Provisions, munition and fuel begin with the one number the old version had. Nothing is refilled, nothing repaired.
        for (ship in w.ships) { assertEquals(ship.systems.supply, ship.systems.ammo); assertEquals(ship.systems.supply, ship.systems.fuel); assertTrue(ship.damage == 0 || ship.history.single().cause == DamageCause.INITIAL) }
        assertEquals(7, w.commands.size)
        for (command in w.commands) assertTrue("no ship out of nothing", w.ships.none { w.fleet(it.fleetId).organizationId == command.organizationId && command.id.value in setOf("command.north", "command.rim", "command.cis-north", "command.cis-west") })
        // The whole history is there, and not one message is new.
        assertTrue(w.chronicle.recent.size > 50 && w.dispatches.size > 20)
        fun news(x: WorldState) = HoloDesk.count(x, HoloDesk.service(x) { it.detail.orEmpty() }) + HoloDesk.count(x, HoloDesk.news(x)) + HoloDesk.unreadChats(x)
        assertEquals(0, news(w))
        val day = w.days(1)
        assertTrue("${news(day)}", news(day) <= 8)
        val later = w.days(45)
        assertTrue(later.commands.filter { later.independent(it) }.sumOf { c -> later.ships.count { later.fleet(it.fleetId).organizationId == c.organizationId } } > 20)
        assertTrue(later.operations.isNotEmpty())
        // The partner is still the same person and can be written to.
        val mira = Encounters.companion
        assertEquals("Mira Vale", later.peopleById.getValue(mira).name)
        val said = (Simulation.dispatch(later, SocietyOrder.Say(EntityId("cmd.hello"), later.playerId, Chats.direct(mira), "Wie geht es dir?")) as OrderResult.Applied).world
        SaveCodec.validate(said)
        println("MESSWERT | MIGRATION 0.3.5.1 | Tag ${w.hour / 24} → ${later.hour / 24} | Schiffe ${w.ships.size} → ${later.ships.size} | Konto ${w.account.balance.credits} → ${later.account.balance.credits}")
    }

    @Test fun aRunningBattleIsFinishedUnderItsOwnRules() {
        val w = load("v0351-battle")
        val session = checkNotNull(w.tactical)
        assertEquals("batteries, but no hangar operations", TacticalSession.BATTERIES, session.rules)
        assertTrue(session.salvos.isNotEmpty())
        var s = TacticalEngine.delegate(session)
        while (!s.finished) s = TacticalEngine.advance(s, 50)
        val conclude = TacticalOrder.Conclude(EntityId("cmd.end"), w.playerId, session.battleId)
        val after = (Simulation.dispatch(w.copy(tactical = s), conclude) as OrderResult.Applied).world
        SaveCodec.validate(after)
        assertTrue(after.battleReports.any { it.battleId == session.battleId } && after.tactical == null)
        after.days(20)
    }

    @Test fun aQuietLifeStaysQuiet() {
        val w = load("v0351-citizen")
        assertTrue(w.responsibilities(w.playerId).none { it.military })
        val later = w.days(30)
        assertEquals(w.account.id, later.account.id)
        assertTrue("${later.dispatches.size - w.dispatches.size}", later.dispatches.size - w.dispatches.size < 40)
    }
}

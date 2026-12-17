package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The galaxy without the player for up to a year, with different starting numbers, and how worlds recover from fighting. */
class LivingYearTest {
    private val umbara = EntityId("system.umbara")
    private val republic = EntityId("faction.republic")
    private val none = Resources(0, 0, 0)

    @Test fun aYearInThreeGalaxiesStaysSound() {
        for ((path, seed) in listOf(LifePath.JEDI_GENERAL to OpeningScenario.SEED, LifePath.CITIZEN to 4_711L, LifePath.COMMANDER to 90_210L)) {
            var w = OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(Funding.BUILDUP)).commander(), seed)
            val ships = w.ships.map { it.id }.toSet(); val held = w.systems.associate { it.id to it.controllerId }
            var written = 0; var simulated = 0L
            for (month in 1..12) {
                val begun = System.nanoTime()
                val until = if (month == 12) 365 * 24L else month * 30 * 24L
                while (w.hour < until) {
                    val before = w.chats.sumOf { c -> c.messages.count { it.author != w.playerId } + c.dropped }
                    w = Simulation.advance(w, minOf(24, (until - w.hour).toInt()), false).world
                    written += w.chats.sumOf { c -> c.messages.count { it.author != w.playerId } + c.dropped } - before
                }
                simulated += System.nanoTime() - begun
                // Every month the world is saved and read again. Nothing may be lost, and the year goes on from the saved world.
                val text = SaveCodec.encode(w); SaveCodec.validate(w); val read = SaveCodec.decode(text).world
                assertEquals(w, read); w = read
                assertTrue(w.accounts.all { it.balance.covers(none) } && w.account.balance.covers(none))
                if (month in setOf(3, 6, 12)) println("MESSWERT | WELT ${w.hour / 24} TAGE | $path Saat $seed | ${simulated / 1_000_000} ms | Speicher ${text.size / 1024} KB | Schiffe ${w.ships.size} (neu ${w.ships.count { it.id !in ships }}, verloren ${ships.count { id -> w.ships.none { it.id == id } }}) | " +
                    "Systeme gewechselt ${w.systems.count { held[it.id] != it.controllerId }} | Im Wiederaufbau ${w.systems.count { it.economy?.rebuild != null }} | Vorhaben ${w.operations.size} | Operationen ${w.jointOperations.size} | " +
                    "Gefangene offen ${w.custody.count { it.open }} | Beförderungen ${w.chronicle.recent.count { it.kind == EventKind.PROMOTION }} | Nachrichten $written | Meldungen ${w.dispatches.size}")
            }
            // Histories are bounded, whatever happens.
            assertTrue(w.battleReports.size <= 64 && w.groundReports.size <= 64 && w.jointOperations.size <= JointOperation.KEPT + 8 && w.custody.size <= Custody.RECORDS)
            assertTrue("${w.dispatches.size}", w.dispatches.size < 4_000)
            // The front moves, ships are built and lost, and neither side has disappeared.
            assertTrue(w.ships.any { it.id !in ships }); assertTrue(ships.any { id -> w.ships.none { it.id == id } })
            for (side in listOf(republic, EntityId("faction.cis"))) assertTrue(w.ships.count { w.fleet(it.fleetId).factionId == side } >= 8)
            // Nobody is flooded with messages.
            assertTrue("$written Nachrichten im Jahr", written <= 365)
        }
    }

    private fun settled(w: WorldState, day: (WorldState) -> Unit = {}): Int { var x = w; var days = 0
        while (x.system(umbara).economy!!.rebuild != null && days < 400) { x = quiet(x); x = Simulation.advance(x, 24, false).world; day(x); days++ }
        return days }
    /** Keeps the war away from the world that is being looked at. */
    private fun quiet(w: WorldState) = w.copy(commands = w.commands.map { it.copy(campaign = null) }, blockades = w.blockades - umbara)

    @Test fun aConqueredWorldHasToBeRebuilt() {
        val base = GroundWorlds.landed(mapOf("clone-p1" to 6), mapOf("b1" to 1))
        val before = base.system(umbara).economy!!
        var w = GroundWorlds.apply(base, MilitaryOrder.StartGroundOp(EntityId("cmd.recover-1"), base.playerId, GroundWorlds.exp, umbara))
        w = GroundWorlds.apply(w, GroundOrder.Begin(EntityId("cmd.recover-2"), w.playerId, w.groundOperations.single { it.systemId == umbara }.id))
        val session = GroundBattle.advance(GroundBattle.delegate(w.ground!!), GroundSession.MAX_TICKS + 1)
        w = GroundWorlds.apply(w.copy(ground = session), GroundOrder.Conclude(EntityId("cmd.recover-3"), w.playerId, session.operationId))
        assertEquals(republic, w.system(umbara).controllerId)
        val after = w.system(umbara).economy!!
        assertTrue("$before $after", after.infrastructure < before.infrastructure && after.security < before.security)
        assertEquals(before.infrastructure, after.rebuild!!.infrastructure); assertEquals(before.security, after.rebuild!!.security)
        assertTrue(Recovery.yield(w.system(umbara)) < 100); assertEquals(100, Recovery.yield(base.system(umbara)))
        SaveCodec.validate(w); assertEquals(w, SaveCodec.decode(SaveCodec.encode(w)).world)
        // With the regiment on the ground it goes faster than without.
        val alone = w.copy(groundFormations = w.groundFormations.map { if (it.systemId == umbara) it.copy(units = emptyMap(), damaged = emptyMap()) else it })
        val plan = Recovery.outlook(w, w.system(umbara))!!
        var last = after
        val held = settled(w) { x -> val e = x.system(umbara).economy!!; assertTrue(e.infrastructure >= last.infrastructure && e.security >= last.security); last = e }
        val empty = settled(alone)
        println("MESSWERT | WIEDERAUFBAU | Infrastruktur ${before.infrastructure}→${after.infrastructure}, Sicherheit ${before.security}→${after.security} | mit Garnison $held Tage (angekündigt ${plan.days}), ohne $empty Tage")
        assertTrue("$held $empty", held in 5..120 && empty > held)
        assertTrue("${plan.days} $held", plan.days!! in held - 2..held + 2)
        assertEquals(before.infrastructure, last.infrastructure); assertEquals(before.security, last.security)
    }

    @Test fun aBlockadeHoldsTheWorkUp() {
        val base = GroundWorlds.general()
        val aim = base.system(umbara).economy!!
        val w = base.copy(systems = base.systems.map { if (it.id == umbara) it.copy(economy = aim.copy(infrastructure = 20, security = 20, rebuild = Rebuild(0, aim.infrastructure, aim.security, 1))) else it }, blockades = mapOf(umbara to 0L))
        assertNull(Recovery.outlook(w, w.system(umbara))!!.days)
    }
}

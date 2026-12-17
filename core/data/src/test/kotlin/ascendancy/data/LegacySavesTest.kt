package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import java.util.zip.GZIPInputStream

/** H: saves that version 0.3.5.1 itself has written (tools/legacy), opened and played on with this version. */
class LegacySavesTest {
    private fun bytes(name: String) = GZIPInputStream(requireNotNull(LegacySavesTest::class.java.getResourceAsStream("/legacy/$name.json.gz")) { name }).use { it.readBytes() }
    private fun load(name: String, version: Int = 11): WorldState {
        val read = SaveCodec.decode(bytes(name))
        assertEquals(version, read.sourceVersion)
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

    // ---- 0.3.6, save format 12 ------------------------------------------------------------------------------------

    @Test fun threeMonthsOfTheLivingGalaxyGoOn() {
        val w = load("v036-campaign", 12)
        val mira = Encounters.companion
        assertEquals(90L * 24, w.hour)
        // Nothing is added to the past: no prisoners, no operations, no mandates, no appointments that nobody made.
        assertTrue(w.custody.isEmpty() && w.jointOperations.isEmpty() && w.ground == null)
        assertTrue(w.systems.all { it.economy?.rebuild == null })
        assertEquals(ChatPace.NORMAL, w.holonet.pace)
        val chat = w.chats.single { it.id == Chats.direct(mira) }
        assertTrue(chat.messages.size >= 8)
        // The conversation goes on where it was, and the new engine answers.
        var next = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.hello"), w.playerId, chat.id, "Na, wie war deine Woche? Und was hast du morgen vor?")) as OrderResult.Applied).world
        var hours = 0; while (next.chats.single { it.id == chat.id }.pending.isNotEmpty() && hours++ < 72) next = Simulation.advance(next, 1, false).world
        assertEquals(mira, next.chats.single { it.id == chat.id }.messages.last().author)
        assertTrue(next.chats.single { it.id == chat.id }.messages.map { it.text }.containsAll(chat.messages.takeLast(5).map { it.text }))
        val later = w.days(120)
        assertTrue(later.jointOperations.isNotEmpty() || later.operations.isNotEmpty())
        println("MESSWERT | MIGRATION 0.3.6 | Tag ${w.hour / 24} → ${later.hour / 24} | Schiffe ${w.ships.size} → ${later.ships.size} | Nachrichten ${chat.messages.size} | Konto ${w.account.balance.credits} → ${later.account.balance.credits}")
    }

    /** A landing of 0.3.6 has no map. It ends by the rules it began with, exactly once. */
    @Test fun aLandingWithoutAMapEndsByItsOwnRules() {
        val w = load("v036-landing", 12)
        val op = w.groundOperations.first { GroundWorlds.exp in it.attackerFormationIds }
        assertTrue(op.rules < GroundOperation.MAP)
        assertTrue(Simulation.dispatch(w, GroundOrder.Begin(EntityId("cmd.begin"), w.playerId, op.id)) is OrderResult.Refused)
        var x = w; var hours = 0
        while (x.groundOperations.any { it.id == op.id } && hours++ < 72) x = Simulation.advance(x, 1, false).world
        assertEquals(1, x.groundReports.count { it.operationId == op.id })
        x.days(10)
    }

    @Test fun aBattleOf036IsFinished() {
        val w = load("v036-battle", 12)
        val session = checkNotNull(w.tactical)
        assertEquals(TacticalSession.HANGARS, session.rules)
        var s = TacticalEngine.delegate(session)
        while (!s.finished) s = TacticalEngine.advance(s, 50)
        val after = (Simulation.dispatch(w.copy(tactical = s), TacticalOrder.Conclude(EntityId("cmd.end"), w.playerId, session.battleId)) as OrderResult.Applied).world
        assertEquals(1, after.battleReports.count { it.battleId == session.battleId })
        after.days(20)
    }

    // ---- expanded 0.3.6, save format 13 ---------------------------------------------------------------------------

    @Test fun aCampaignOfTheExpandedVersionGoesOn() {
        val w = load("v0361-campaign", 13); val mira = Encounters.companion
        // Not one soldier is given away: garrisons are raised later, by training and from the budget of each command.
        assertTrue(w.groundFormations.none { it.garrison })
        // The personal chronicle opens with what really happened, and every page has its source.
        assertTrue(w.story.entries.map { it.title }.toString(), w.story.entries.size >= 2 && w.story.until == w.hour && w.story.entries.all { it.hour <= w.hour })
        val chat = w.chats.single { it.id == Chats.direct(mira) }
        assertTrue(chat.messages.size >= 8 && !chat.pinned && chat.messages.none { it.replyTo != null })
        val day = w.days(1)
        assertTrue("paper first", day.groundFormations.any { it.garrison } && day.groundFormations.filter { it.garrison }.all { it.totalElements == 0 })
        assertTrue("the transition is announced", day.chronicle.recent.any { "Garnison" in it.effect })
        val later = w.days(90)
        val manned = later.groundFormations.filter { it.garrison && it.totalElements > 0 }
        assertTrue("${manned.size}", manned.size >= 6)
        println("MESSWERT | MIGRATION 0.3.6 erweitert | Tag ${w.hour / 24} → ${later.hour / 24} | Garnisonen ${manned.size} mit ${manned.sumOf { it.totalElements }} Trupps | Konto ${w.account.balance.credits} → ${later.account.balance.credits}")
    }

    @Test fun aBattleOfTheExpandedVersionIsFinished() {
        val w = load("v0361-battle", 13); val session = checkNotNull(w.tactical)
        assertTrue(session.salvos.isNotEmpty())
        var s = TacticalEngine.delegate(session); while (!s.finished) s = TacticalEngine.advance(s, 50)
        val after = (Simulation.dispatch(w.copy(tactical = s), TacticalOrder.Conclude(EntityId("cmd.end"), w.playerId, session.battleId)) as OrderResult.Applied).world
        assertEquals(1, after.battleReports.count { it.battleId == session.battleId })
        after.days(10)
    }

    @Test fun aGroundBattleOfTheExpandedVersionIsFinished() {
        val w = load("v0361-ground", 13); val session = checkNotNull(w.ground)
        assertFalse(session.finished)
        val end = GroundBattle.advance(GroundBattle.delegate(session), GroundSession.MAX_TICKS + 1)
        val after = (Simulation.dispatch(w.copy(ground = end), GroundOrder.Conclude(EntityId("cmd.end"), w.playerId, session.operationId)) as OrderResult.Applied).world
        assertEquals(1, after.groundReports.count { it.operationId == session.operationId })
        after.days(10)
    }
}

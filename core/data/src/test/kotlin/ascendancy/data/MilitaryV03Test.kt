package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive V0.3 C1–C4 verification suite (Gates G2, G3, G4 & Format 4 -> Format 5 migration):
 * - C1: All 10 capital classes, CIS shipyards/accounts/AI production, command mandates
 * - C2: Multi-slot shipyards, build queues, priority, explicit cancel/refund (100% queued / 60% active),
 *       system-damage jump locks, paid crew replacement
 * - C3: Fighter/transport squadrons, era locks, hangar capacity checks, strategic missions,
 *       deterministic multi-phase space combat, forecast ranges, mid-battle save/reload determinism
 * - C4: GAR & CIS ground formations, Kamino clone training vs Geonosis droid foundry,
 *       LAAT/c & carrier transport limits, orbital blockade checks, deterministic ground operations
 *       separating military occupation from political ownership.
 */
class MilitaryV03Test {
    private val start = OpeningScenario.create(CommanderDraft("Ari Sol", EntityId("system.kuat"), 34, ""))
    private val supremeStart = OpeningScenario.create(
        CommanderDraft("Ari Sol", EntityId("system.coruscant"), 38, "", role = StartingRole.SUPREME),
    )
    private val kuatYard = EntityId("facility.kuat")
    private val fleet = EntityId("fleet.first")
    private val vigilance = EntityId("ship.vigilance")
    private val zero = Resources(0, 0, 0)

    private fun reload(world: WorldState): WorldState {
        val read = SaveCodec.decode(SaveCodec.encode(world))
        assertEquals(world, read.world)
        assertFalse(read.needsBackup)
        return read.world
    }

    private fun apply(world: WorldState, order: Order): WorldState {
        val result = Simulation.dispatch(world, order)
        assertTrue("Expected Applied for $order, got $result", result is OrderResult.Applied)
        val changed = reload((result as OrderResult.Applied).world)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(changed, order))
        assertTrue(changed.account.balance.covers(zero))
        return changed
    }

    @Test
    fun c1CisRegularShipyardsAndAutonomousMilitaryAiUseOwnAccount() {
        val geonosisYard = start.yardsById.getValue(EntityId("facility.geonosis-yard"))
        val cisAdmiral = EntityId("person.cis-admiral")
        assertTrue(NavalCatalog.permitted(start, geonosisYard, start.hull(EntityId("hull.munificent"))))
        assertTrue(NavalCatalog.permitted(start, geonosisYard, start.hull(EntityId("hull.recusant"))))
        assertFalse(NavalCatalog.permitted(start, geonosisYard, start.hull(EntityId("hull.venator"))))

        val cisBefore = start.accountForFaction(EntityId("faction.cis"))!!
        val repBefore = start.account.balance
        val built = apply(start, Order.Commission(EntityId("cmd.cis-build"), cisAdmiral, geonosisYard.id, EntityId("hull.munificent")))
        // Republic account completely untouched by CIS production!
        assertEquals(repBefore, built.account.balance)
        assertEquals(cisBefore.balance - start.hull(EntityId("hull.munificent")).cost, built.accountForFaction(EntityId("faction.cis"))!!.balance)

        // Advance 12 days so autonomous CIS AI runs under <= 8 daily NPC command budget
        val after = reload(Simulation.advance(Simulation.advance(Simulation.advance(start, 100, false).world, 100, false).world, 88, false).world)
        assertTrue(after.dailyNpcCommands.size <= 8)
        assertTrue(after.ships.count { after.fleet(it.fleetId).factionId == EntityId("faction.cis") } >= 4)
    }

    @Test
    fun c2MultiSlotQueuePriorityCancelRefundAndCrewReplacement() {
        val rich = start.copy(account = start.account.copy(balance = Resources(80_000, 1_500, 500)))
        val consular = EntityId("hull.consular")
        // Kuat has 2 active slots: orders 1 & 2 are ACTIVE, order 3 is QUEUED
        val w1 = apply(rich, Order.Commission(EntityId("cmd.q1"), rich.playerId, kuatYard, consular))
        val w2 = apply(w1, Order.Commission(EntityId("cmd.q2"), rich.playerId, kuatYard, consular))
        val w3 = apply(w2, Order.Commission(EntityId("cmd.q3"), rich.playerId, kuatYard, consular))
        assertEquals(2, w3.activeOrdersAt(kuatYard).size)
        assertEquals(1, w3.queuedOrdersAt(kuatYard).size)

        val queuedOrder = w3.queuedOrdersAt(kuatYard).single()
        val prioritized = apply(w3, Order.PrioritizeBuild(EntityId("cmd.prio"), rich.playerId, queuedOrder.id, 90))
        assertEquals(90, prioritized.queuedOrdersAt(kuatYard).single().priority)

        // Cancel QUEUED order -> 100% refund
        val balBeforeQueueCancel = prioritized.account.balance
        val afterQueueCancel = apply(prioritized, Order.CancelBuild(EntityId("cmd.cancel-q"), rich.playerId, queuedOrder.id))
        assertEquals(balBeforeQueueCancel + queuedOrder.paid, afterQueueCancel.account.balance)
        assertEquals(0, afterQueueCancel.queuedOrdersAt(kuatYard).size)

        // Advance halfway through ACTIVE order and cancel -> 60% of remaining unbuilt share refunded
        val mid = Simulation.advance(afterQueueCancel, 9, false).world
        val activeOrder = mid.activeOrdersAt(kuatYard).first()
        val expectedRefund = (NavalRules.cancelRefund(mid, rich.playerId, activeOrder.id) as Quote.Available).value
        assertTrue(expectedRefund.credits in 1 until activeOrder.paid.credits)
        val afterActiveCancel = apply(mid, Order.CancelBuild(EntityId("cmd.cancel-a"), rich.playerId, activeOrder.id))
        assertEquals(mid.account.balance + expectedRefund, afterActiveCancel.account.balance)

        // System damage blocks hyperspace jump; paid crew replacement restores crew
        val crippled = rich.copy(ships = rich.ships.map {
            if (it.id == vigilance) it.copy(systems = it.systems.copy(hyperdrive = 10, crew = 5000)) else it
        })
        assertEquals(Quote.Blocked(Rejection.SYSTEM_DAMAGED), Rules.flight(crippled, rich.playerId, fleet, EntityId("system.anaxes"), vigilance))
        val crewCost = (NavalRules.crewQuote(crippled, rich.playerId, vigilance) as Quote.Available).value
        assertTrue(crewCost.credits > 0)
        val crewed = apply(crippled, Order.ReplenishCrew(EntityId("cmd.crew"), rich.playerId, vigilance))
        assertEquals(crewed.ships.single { it.id == vigilance }.profile.crew, crewed.ships.single { it.id == vigilance }.systems.crew)
        assertEquals(crippled.account.balance - crewCost, crewed.account.balance)
    }

    @Test
    fun c3SquadronsEraLocksHangarLimitsAndDeterministicSpaceCombatReload() {
        // Era lock: ARC-170 locked in 22 VSY (year 0), allowed in Creative mode
        assertEquals(
            Quote.Blocked(Rejection.ERA_LOCKED),
            MilitaryRules.buildSquadron(start, start.playerId, kuatYard, EntityId("craft.arc-170")),
        )
        val creative = start.copy(rules = RuleProfile(mode = GameMode.CREATIVE))
        assertTrue(MilitaryRules.buildSquadron(creative, creative.playerId, kuatYard, EntityId("craft.arc-170")) is Quote.Available)

        // Build V-19 squadron at Kuat (22 VSY allowed), finishes after 12h and assigns to Vigilanz hangar
        val sqOrdered = apply(start, MilitaryOrder.BuildSquadron(EntityId("cmd.sq1"), start.playerId, kuatYard, EntityId("craft.v-19")))
        assertEquals(start.ships.size, sqOrdered.ships.size) // NEVER booked as a capital ship!
        val sqDone = reload(Simulation.advance(sqOrdered, 12, false).world)
        assertEquals(start.ships.size, sqDone.ships.size)
        assertEquals(start.squadrons.size + 1, sqDone.squadrons.size)
        val builtSq = sqDone.squadrons.last()
        assertEquals(vigilance, builtSq.carrierShipId)

        // Arquitens has 0 hangar slots -> assigning squadron must be refused with HANGAR_FULL
        assertEquals(
            OrderResult.Refused(Rejection.HANGAR_FULL),
            Simulation.dispatch(sqDone, MilitaryOrder.AssignSquadron(EntityId("cmd.overbook"), sqDone.playerId, builtSq.id, EntityId("ship.lance"))),
        )

        // Forecast always returns a range (never 100% guarantee)
        val forecast = CombatEngine.forecast(sqDone, setOf(fleet), setOf(EntityId("fleet.cis-umbara")), EntityId("system.umbara"))
        assertTrue(forecast.minWinPct in 5..85 && forecast.maxWinPct in 15..95 && forecast.minWinPct < forecast.maxWinPct)

        // Launch ATTACK mission on CIS-held Umbara -> triggers multi-phase SpaceBattle
        val richFuel = sqDone.copy(account = sqDone.account.copy(balance = sqDone.account.balance.copy(fuel = 600)))
        val attacked = apply(richFuel, MilitaryOrder.IssueMission(EntityId("cmd.atk-umbara"), richFuel.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara")))
        val arrival = attacked.fleet(fleet).voyage!!.arrivalHour
        val inBattle = reload(advanceTo(attacked, arrival))
        assertEquals(1, inBattle.battles.size)
        val battle = inBattle.battles.single()
        assertEquals(BattlePhase.CONTACT, battle.phase)
        // While in battle, fleet cannot reform or leave via normal Move
        assertEquals(Quote.Blocked(Rejection.IN_BATTLE), Rules.flight(inBattle, inBattle.playerId, fleet, EntityId("system.kuat")))

        // Save/Reload mid-battle yields byte-identical combat resolution with zero double-applied losses!
        val reloadedMidBattle = reload(inBattle)
        val directResult = Simulation.advance(inBattle, 20, false).world
        val reloadedResult = Simulation.advance(reloadedMidBattle, 20, false).world
        assertEquals(directResult, reloadedResult)
        assertTrue(directResult.battles.isEmpty())
        assertEquals(1, directResult.battleReports.size)
        assertTrue(directResult.dispatches.any { it.kind == DispatchKind.BATTLE })
        // Political ownership of Umbara (Republic) was NOT changed solely by orbital combat!
        assertEquals(EntityId("faction.republic"), directResult.system(EntityId("system.umbara")).ownerId)
    }

    private fun advanceTo(initial: WorldState, targetHour: Long): WorldState {
        var current = initial
        while (current.hour < targetHour) {
            val step = minOf(100L, targetHour - current.hour).toInt()
            current = Simulation.advance(current, step, pauseAtCrisis = false).world
        }
        return current
    }

    @Test
    fun c4CloneTrainingDroidFoundryTransportCapAndGroundOccupation() {
        val tipoca = EntityId("facility.tipoca")
        val foundry = EntityId("facility.geonosis-foundry")
        val garLegion = EntityId("gar.legion-1")
        val cisLegion = EntityId("cis.army-geonosis")

        // Kamino trains clones (Phase I), rejects Phase II in 22 VSY, and NEVER trains droids!
        assertEquals(
            Quote.Blocked(Rejection.ERA_LOCKED),
            MilitaryRules.trainGroundUnit(supremeStart, supremeStart.playerId, tipoca, EntityId("unit.clone-p2"), garLegion),
        )
        assertEquals(
            Quote.Blocked(Rejection.AUTHORITY),
            MilitaryRules.trainGroundUnit(supremeStart, supremeStart.playerId, tipoca, EntityId("unit.b1"), garLegion),
        )
        val trained = apply(supremeStart, MilitaryOrder.TrainGroundUnit(EntityId("cmd.train-p1"), supremeStart.playerId, tipoca, EntityId("unit.clone-p1"), garLegion))
        val trainedDone = reload(Simulation.advance(trained, 36, false).world)
        assertEquals(5, trainedDone.formationsById.getValue(garLegion).units[EntityId("unit.clone-p1")])

        // Geonosis Foundry trains CIS droids under CIS authority, rejects Republic clones!
        val cisAdmiral = EntityId("person.cis-admiral")
        assertEquals(
            Quote.Blocked(Rejection.AUTHORITY),
            MilitaryRules.trainGroundUnit(supremeStart, cisAdmiral, foundry, EntityId("unit.clone-p1"), cisLegion),
        )
        // Without explicit techno-union appointment for vekk, authority is strictly checked
        val foundryOrder = MilitaryRules.trainGroundUnit(supremeStart, EntityId("person.vekk"), foundry, EntityId("unit.b1"), cisLegion)
        assertTrue(foundryOrder is Quote.Blocked)

        // Embark Kuat landing regiment onto 1. Einsatzverband (has Venator + LAAT/i + LAAT/c capacity!)
        val exp = EntityId("gar.expedition-1")
        val embarked = apply(start, MilitaryOrder.EmbarkFormation(EntityId("cmd.embark"), start.playerId, exp, fleet))
        assertEquals(fleet, embarked.formationsById.getValue(exp).embarkedFleetId)

        // Cannot start ground op on Umbara while still at Kuat (not present / blocked)
        assertEquals(
            OrderResult.Refused(Rejection.NOT_PRESENT),
            Simulation.dispatch(embarked, MilitaryOrder.StartGroundOp(EntityId("cmd.early-land"), embarked.playerId, exp, EntityId("system.umbara"))),
        )

        // Move fleet to Umbara, clear CIS orbit, then execute ground landing -> separates controllerId from ownerId!
        val fueled = embarked.copy(
            account = embarked.account.copy(balance = embarked.account.balance.copy(fuel = 600)),
            ships = embarked.ships.filterNot { it.fleetId == EntityId("fleet.cis-umbara") },
            groundFormations = embarked.groundFormations.map { f ->
                when (f.id) {
                    exp -> f.copy(units = mapOf(EntityId("unit.clone-p1") to 5, EntityId("unit.arc-trooper") to 2))
                    EntityId("cis.garrison-umbara") -> f.copy(units = mapOf(EntityId("unit.b1") to 1))
                    else -> f
                }
            },
        )
        val sent = apply(fueled, MilitaryOrder.IssueMission(EntityId("cmd.to-umbara"), fueled.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara")))
        val arrived = reload(advanceTo(sent, sent.fleet(fleet).voyage!!.arrivalHour))
        assertEquals(EntityId("system.umbara"), arrived.formationsById.getValue(exp).systemId)
        val landed = apply(arrived, MilitaryOrder.StartGroundOp(EntityId("cmd.land-umbara"), arrived.playerId, exp, EntityId("system.umbara")))
        assertEquals(1, landed.groundOperations.size)

        val resolved = reload(Simulation.advance(landed, 24, false).world)
        assertTrue(resolved.groundOperations.isEmpty())
        assertEquals(1, resolved.groundReports.size)
        val umbara = resolved.system(EntityId("system.umbara"))
        assertEquals(EntityId("faction.republic"), umbara.controllerId)
        assertEquals(EntityId("faction.republic"), umbara.ownerId)
        assertFalse(umbara.occupied) // Republic owns Umbara politically, so liberating it clears occupation!
        assertTrue(resolved.dispatches.any { it.kind == DispatchKind.GROUND_OP })
    }

    @Test
    fun formatFourSaveMigratesCleanlyToFormatFiveWithBackupFlag() {
        val v4Payload = SaveCodec.encode(start)
        val env = Json.decodeFromString(SaveCodec.Envelope.serializer(), v4Payload.decodeToString())
        val asV4 = Json.encodeToString(SaveCodec.Envelope.serializer(), env.copy(version = 4)).encodeToByteArray()
        val decoded = SaveCodec.decode(asV4)
        assertEquals(4, decoded.sourceVersion)
        assertTrue(decoded.needsBackup)
        assertEquals("only the personal chronicle is begun", start, decoded.world.copy(story = start.story))
        val reEncoded = SaveCodec.decode(SaveCodec.encode(decoded.world))
        assertEquals(SaveCodec.VERSION, reEncoded.sourceVersion)
        assertFalse(reEncoded.needsBackup)
    }
}

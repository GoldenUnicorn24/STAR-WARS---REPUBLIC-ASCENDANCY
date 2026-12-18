package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EmergencyRepairPhase1Test {
    private var seq = 1L
    private fun cmdId() = EntityId("cmd.phase1-${seq++}")

    private fun republicStart(): WorldState = OpeningScenario.create(CommanderDraft("Leon Stark", EntityId("system.kuat"), 28, ""), seed = 22_043L).withoutCommands()

    /**
     * Concrete Anhang A softlock scenario:
     * General Leon Stark, 22 VSY 10.06. 19:00, Cato Neimoidia, 1. Einsatzverband,
     * Duty "Blockade brechen" Step 4/4 (Return to Kuat), Service Account 500,965 Cr,
     * no friendly shipyard at Cato Neimoidia, ship with damaged jump systems.
     */
    private fun catoNeimoidiaSoftlockWorld(): Triple<WorldState, EntityId, EntityId> {
        val base = republicStart()
        val cato = EntityId("system.cato-neimoidia")
        val kuat = EntityId("system.kuat")
        val fleetId = EntityId("fleet.first")
        val fleetShips = base.shipsByFleet.getValue(fleetId)
        val flagship = fleetShips.first()
        val issuer = base.people.first { it.factionId == base.player.factionId && it.id != base.playerId }.id
        val orgId = base.fleet(fleetId).organizationId ?: EntityId("org.first")

        val duty = Duty(
            serial = base.service.serial,
            kind = DutyKind.STRIKE,
            title = "Blockade brechen · Cato Neimoidia",
            issuer = issuer,
            organization = orgId,
            system = cato,
            control = base.system(cato).controllerId,
            skill = Skill.TACTICS,
            phase = DutyPhase.ASSIGNED,
            fleet = fleetId,
            deadline = base.hour + 300,
            startHour = base.hour,
            steps = listOf(
                DutyStep(StepKind.READY, "Verband bereit", kuat),
                DutyStep(StepKind.DEPLOY, "Blockade brechen", cato),
                DutyStep(StepKind.HOLD, "Orbit sichern", cato),
                DutyStep(StepKind.RETURN, "Rückkehr nach Kuat", kuat),
            ),
            done = 3,
        )

        val world = base.copy(
            account = base.account.copy(balance = Resources(500_965, 500, 500)),
            people = base.people.map {
                if (it.id == base.playerId) it.copy(name = "Leon Stark", locationId = cato, aboard = fleetId) else it
            },
            fleets = base.fleets.map {
                if (it.id == fleetId) it.copy(systemId = cato, voyage = null) else it
            },
            ships = base.ships.map {
                if (it.id == flagship.id) it.copy(
                    condition = 10,
                    systems = it.systems.copy(engines = 12, hyperdrive = 8, weapons = 20, hangar = it.systems.hangar?.let { 5 }, supply = 80),
                ) else it
            },
            squadrons = base.squadrons.map {
                if (it.carrierShipId in fleetShips.map { s -> s.id }) it.copy(systemId = cato) else it
            },
            service = base.service.copy(active = duty),
        )
        SaveCodec.validate(world)
        return Triple(world, fleetId, flagship.id)
    }

    @Test
    fun anhangAScreenshotSoftlockIsReproducibleAndSolvableViaOnboardRepair() {
        val (start, fleetId, flagshipId) = catoNeimoidiaSoftlockWorld()
        val kuat = EntityId("system.kuat")
        val serial = start.service.serial

        // 1. Reproduce exact softlock: "Rückreise antreten" is blocked by SYSTEM_DAMAGED
        val blocked = Simulation.dispatch(start, SocietyOrder.Service(cmdId(), start.playerId, serial, DutyAction.STEP))
        assertEquals(OrderResult.Refused(Rejection.SYSTEM_DAMAGED), blocked)

        // 2. Concrete blocker list names ship, hull/engines/hyperdrive, current and minimum values
        val diag = EmergencyRepairDesk.diagnoseFlight(start, start.playerId, fleetId, kuat)
        assertFalse(diag.canDepart)
        assertEquals(Rejection.SYSTEM_DAMAGED, diag.rejection)
        assertTrue(flagshipId in diag.blockedShipIds)
        val systems = diag.blockers.map { it.system }.toSet()
        assertTrue(BlockerSystem.HULL in systems)
        assertTrue(BlockerSystem.ENGINES in systems)
        assertTrue(BlockerSystem.HYPERDRIVE in systems)
        assertEquals(10, diag.blockers.first { it.system == BlockerSystem.HULL }.current)
        assertEquals(JumpThresholds.MIN_HULL, diag.blockers.first { it.system == BlockerSystem.HULL }.minimum)

        // 3. No friendly shipyard at Cato Neimoidia -> field repair blocked (hostile), onboard jury-rig available
        assertTrue(EmergencyRepairDesk.quoteFieldRepair(start, start.playerId, flagshipId) is Quote.Blocked)
        val quote = EmergencyRepairDesk.quoteOnboardRepair(start, start.playerId, flagshipId) as Quote.Available
        assertTrue(quote.value.cost.credits > 0)
        assertTrue(quote.value.hours >= 6)
        assertTrue(quote.value.onboardSupplyUsed > 0)

        // 4. Start persistent onboard repair: deducts credits/alloy & onboard supply, NO instant magic healing
        val started = (Simulation.dispatch(
            start,
            EmergencyCommand.StartRepair(cmdId(), start.playerId, flagshipId, EmergencyOrderKind.ONBOARD_JURY_RIG),
        ) as OrderResult.Applied).world
        val shipMid = started.ships.single { it.id == flagshipId }
        assertFalse(shipMid.canJump) // still damaged while repair runs
        assertTrue(started.inRepair(shipMid))
        assertEquals(start.account.balance.credits - quote.value.cost.credits, started.account.balance.credits)
        assertEquals(80 - quote.value.onboardSupplyUsed, shipMid.systems.supply)
        assertEquals(1, started.emergencyOrders.count { it.status == EmergencyOrderStatus.ACTIVE })

        // 5. Advance time to completion: restores ONLY safe jump minimums (20/25/25), NOT 100% and NOT weapons/hangar
        val finished = Simulation.advance(started, quote.value.hours, pauseAtCrisis = false).world
        val shipDone = finished.ships.single { it.id == flagshipId }
        assertTrue(shipDone.canJump)
        assertEquals(JumpThresholds.ONBOARD_TARGET_HULL, shipDone.condition)
        assertEquals(JumpThresholds.ONBOARD_TARGET_ENGINES, shipDone.systems.engines)
        assertEquals(JumpThresholds.ONBOARD_TARGET_HYPERDRIVE, shipDone.systems.hyperdrive)
        assertEquals(20, shipDone.systems.weapons) // weapons NOT magically healed
        assertTrue(shipDone.wear >= 8) // jury-rig adds wear
        assertFalse(finished.inRepair(shipDone))
        assertEquals(EmergencyOrderStatus.COMPLETED, finished.emergencyOrders.single().status)

        // 6. Now "Rückreise antreten" succeeds and fleet departs for Kuat!
        val returned = Simulation.dispatch(finished, SocietyOrder.Service(cmdId(), finished.playerId, serial, DutyAction.STEP))
        assertTrue("Expected return order to succeed, got $returned", returned is OrderResult.Applied)
        val departingWorld = (returned as OrderResult.Applied).world
        assertEquals(kuat, departingWorld.fleet(fleetId).voyage?.legs?.last())
        SaveCodec.validate(departingWorld)
    }

    @Test
    fun damagedHangarAndWeaponsDoNotBlockNormalHyperspaceTravel() {
        val base = republicStart()
        val fleetId = EntityId("fleet.first")
        val carrier = base.shipsByFleet.getValue(fleetId).first { it.profile.hangar > 0 }
        val damagedCombat = base.copy(
            ships = base.ships.map {
                if (it.id == carrier.id) it.copy(
                    condition = 60,
                    systems = it.systems.copy(engines = 80, hyperdrive = 80, weapons = 5, shields = 0, sensors = 10, hangar = 0),
                ) else it
            },
        )
        val ship = damagedCombat.ships.single { it.id == carrier.id }
        assertTrue(ship.canJump)
        assertFalse(ship.canFight)
        assertFalse(ship.canOperateHangar)

        val quote = Rules.flight(damagedCombat, damagedCombat.playerId, fleetId, EntityId("system.anaxes"))
        assertTrue("Damaged hangar/weapons must not block normal travel, got $quote", quote is Quote.Available)
        val diag = EmergencyRepairDesk.diagnoseFlight(damagedCombat, damagedCombat.playerId, fleetId, EntityId("system.anaxes"))
        assertTrue(diag.canDepart)
        assertTrue(diag.blockers.isEmpty())
    }

    @Test
    fun peltaEmergencyRepairUsesRealStoresAndBlocksWhenPeltaIsEmpty() {
        val (base, fleetId, flagshipId) = catoNeimoidiaSoftlockWorld()
        val pelta = base.tenders(fleetId).first()
        val peltaId = pelta.id
        val withStockedPelta = base.copy(
            ships = base.ships.map {
                if (it.id == peltaId) it.copy(stores = Stores(munition = 200, fuel = 500, provisions = 1_000)) else it
            },
        )
        val peltaQuote = EmergencyRepairDesk.quotePeltaRepair(withStockedPelta, withStockedPelta.playerId, flagshipId) as Quote.Available
        assertEquals(peltaId, peltaQuote.value.helperShipId)
        assertTrue(peltaQuote.value.storesUsed.provisions > 0)

        val started = (Simulation.dispatch(
            withStockedPelta,
            EmergencyCommand.StartRepair(cmdId(), withStockedPelta.playerId, flagshipId, EmergencyOrderKind.PELTA_EMERGENCY),
        ) as OrderResult.Applied).world
        val peltaAfter = started.ships.single { it.id == peltaId }
        assertEquals(1_000 - peltaQuote.value.storesUsed.provisions, peltaAfter.hold.provisions)
        assertTrue(started.inRepair(peltaAfter)) // helper Pelta is bound while repairing

        val done = Simulation.advance(started, peltaQuote.value.hours, pauseAtCrisis = false).world
        val mended = done.ships.single { it.id == flagshipId }
        assertEquals(JumpThresholds.PELTA_TARGET_HULL, mended.condition)
        assertEquals(JumpThresholds.PELTA_TARGET_ENGINES, mended.systems.engines)
        assertEquals(JumpThresholds.PELTA_TARGET_HYPERDRIVE, mended.systems.hyperdrive)
        assertFalse(done.inRepair(done.ships.single { it.id == peltaId }))
        SaveCodec.validate(done)

        // Empty Pelta: MUST block with INSUFFICIENT_RESOURCES (no resources from thin air)
        val withEmptyPelta = base.copy(
            ships = base.ships.map {
                if (it.tender) it.copy(stores = Stores(munition = 0, fuel = 0, provisions = 0)) else it
            },
        )
        assertEquals(
            Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES),
            EmergencyRepairDesk.quotePeltaRepair(withEmptyPelta, withEmptyPelta.playerId, flagshipId),
        )
    }

    @Test
    fun fieldRepairWorksAtFriendlyNonYardSystemOnly() {
        val base = republicStart()
        val fleetId = EntityId("fleet.first")
        val flagshipId = base.shipsByFleet.getValue(fleetId).first().id
        val friendlyNoYard = base.systems.first { s ->
            s.controllerId == base.player.factionId && base.shipyards.none { it.systemId == s.id }
        }
        val atFriendly = base.copy(
            fleets = base.fleets.map { if (it.id == fleetId) it.copy(systemId = friendlyNoYard.id, voyage = null) else it },
            ships = base.ships.map {
                if (it.id == flagshipId) it.copy(condition = 12, systems = it.systems.copy(engines = 15, hyperdrive = 15)) else it
            },
            squadrons = base.squadrons.map {
                if (it.carrierShipId in base.shipsByFleet.getValue(fleetId).map { s -> s.id }) it.copy(systemId = friendlyNoYard.id) else it
            },
        )
        val q = EmergencyRepairDesk.quoteFieldRepair(atFriendly, atFriendly.playerId, flagshipId) as Quote.Available
        val started = (Simulation.dispatch(
            atFriendly,
            EmergencyCommand.StartRepair(cmdId(), atFriendly.playerId, flagshipId, EmergencyOrderKind.FIELD_REPAIR),
        ) as OrderResult.Applied).world
        val done = Simulation.advance(started, q.value.hours, pauseAtCrisis = false).world
        val repaired = done.ships.single { it.id == flagshipId }
        assertEquals(JumpThresholds.FIELD_TARGET_HULL, repaired.condition)
        assertEquals(JumpThresholds.FIELD_TARGET_ENGINES, repaired.systems.engines)
        assertEquals(JumpThresholds.FIELD_TARGET_HYPERDRIVE, repaired.systems.hyperdrive)
        SaveCodec.validate(done)
    }

    @Test
    fun splitBlockedShipsAllowsHealthyFleetToReturnImmediately() {
        val (start, fleetId, flagshipId) = catoNeimoidiaSoftlockWorld()
        val kuat = EntityId("system.kuat")
        assertTrue(start.shipsByFleet.getValue(fleetId).size >= 2)

        val splitRes = Simulation.dispatch(start, EmergencyCommand.SplitBlocked(cmdId(), start.playerId, fleetId))
        assertTrue(splitRes is OrderResult.Applied)
        val afterSplit = (splitRes as OrderResult.Applied).world
        assertFalse(afterSplit.shipsByFleet.getValue(fleetId).any { it.id == flagshipId })
        val crippledFleet = afterSplit.fleet(afterSplit.ships.single { it.id == flagshipId }.fleetId)
        assertEquals(EntityId("system.cato-neimoidia"), crippledFleet.systemId)

        // Original fleet can immediately depart for Kuat
        val quote = Rules.flight(afterSplit, afterSplit.playerId, fleetId, kuat)
        assertTrue(quote is Quote.Available)
        SaveCodec.validate(afterSplit)
    }

    @Test
    fun towSalvageTakesRealTimeWithoutTeleportationAndDeliversToFriendlyYard() {
        val (start, _, flagshipId) = catoNeimoidiaSoftlockWorld()
        val towQuote = EmergencyRepairDesk.quoteTowSalvage(start, start.playerId, flagshipId) as Quote.Available
        assertTrue(towQuote.value.hours >= 4)
        assertNotNull(towQuote.value.helperShipId)
        assertNotNull(towQuote.value.targetSystemId)

        val started = (Simulation.dispatch(
            start,
            EmergencyCommand.StartTow(cmdId(), start.playerId, flagshipId),
        ) as OrderResult.Applied).world

        // Halfway through: NO teleportation, still at Cato Neimoidia and still bound
        val mid = Simulation.advance(started, towQuote.value.hours / 2, pauseAtCrisis = false).world
        val midShip = mid.ships.single { it.id == flagshipId }
        assertEquals(EntityId("system.cato-neimoidia"), mid.fleet(midShip.fleetId).systemId)
        assertTrue(mid.inRepair(midShip))

        // After full tow duration: arrived at friendly shipyard system
        val arrived = Simulation.advance(mid, towQuote.value.hours - (towQuote.value.hours / 2) + 1, pauseAtCrisis = false).world
        val arrivedShip = arrived.ships.single { it.id == flagshipId }
        assertEquals(towQuote.value.targetSystemId, arrived.fleet(arrivedShip.fleetId).systemId)
        assertFalse(arrived.inRepair(arrivedShip))
        SaveCodec.validate(arrived)
    }

    @Test
    fun evacuateAndScrapRescuesCrewRefundsSalvageAndPassesValidation() {
        val (start, fleetId, flagshipId) = catoNeimoidiaSoftlockWorld()
        val mate = start.shipsByFleet.getValue(fleetId).first { it.id != flagshipId }
        val reducedMate = start.copy(
            ships = start.ships.map { if (it.id == mate.id) it.copy(systems = it.systems.copy(crew = mate.profile.crew / 2)) else it },
        )
        // Outside a friendly shipyard (Cato Neimoidia): evacuation & abandon grants ZERO salvage refund
        val scrapQuote = EmergencyRepairDesk.quoteEvacuateAndScrap(reducedMate, reducedMate.playerId, flagshipId) as Quote.Available
        assertEquals(Resources(0L, 0L, 0L), scrapQuote.value.salvageRefund)

        val started = (Simulation.dispatch(
            reducedMate,
            EmergencyCommand.StartEvacuateAndScrap(cmdId(), reducedMate.playerId, flagshipId),
        ) as OrderResult.Applied).world
        val balanceBeforeFinish = started.account.balance

        val done = Simulation.advance(started, scrapQuote.value.hours, pauseAtCrisis = false).world
        assertTrue(done.ships.none { it.id == flagshipId })
        val mateAfter = done.ships.single { it.id == mate.id }
        assertEquals(mate.profile.crew, mateAfter.systems.crew) // rescued crew transferred up to cap
        assertEquals(balanceBeforeFinish.alloy, done.account.balance.alloy)
        SaveCodec.validate(done)

        // Inside a friendly shipyard (Kuat): scrapping grants regulated salvage refund > 0
        val atKuat = reducedMate.copy(fleets = reducedMate.fleets.map { if (it.id == fleetId) it.copy(systemId = EntityId("system.kuat")) else it }, people = reducedMate.people.map { if (it.aboard == fleetId) it.copy(locationId = EntityId("system.kuat")) else it }, squadrons = reducedMate.squadrons.map { if (it.carrierShipId in reducedMate.shipsByFleet.getValue(fleetId).map { s -> s.id }) it.copy(systemId = EntityId("system.kuat")) else it })
        val yardQuote = EmergencyRepairDesk.quoteEvacuateAndScrap(atKuat, atKuat.playerId, flagshipId) as Quote.Available
        assertTrue(yardQuote.value.salvageRefund.alloy > 0 && yardQuote.value.salvageRefund.credits > 0)
        val yardStarted = (Simulation.dispatch(atKuat, EmergencyCommand.StartEvacuateAndScrap(cmdId(), atKuat.playerId, flagshipId)) as OrderResult.Applied).world
        val yardBefore = yardStarted.account.balance
        val yardDone = Simulation.advance(yardStarted, yardQuote.value.hours, pauseAtCrisis = false).world
        assertTrue(yardDone.account.balance.alloy >= yardBefore.alloy + yardQuote.value.salvageRefund.alloy)
        SaveCodec.validate(yardDone)
    }

    @Test
    fun saveAndReloadMidEmergencyRepairPreservesOrderAndCompletesCleanly() {
        val (start, _, flagshipId) = catoNeimoidiaSoftlockWorld()
        val q = EmergencyRepairDesk.quoteOnboardRepair(start, start.playerId, flagshipId) as Quote.Available
        val started = (Simulation.dispatch(
            start,
            EmergencyCommand.StartRepair(cmdId(), start.playerId, flagshipId, EmergencyOrderKind.ONBOARD_JURY_RIG),
        ) as OrderResult.Applied).world
        val mid = Simulation.advance(started, q.value.hours / 2, pauseAtCrisis = false).world

        val bytes = SaveCodec.encode(mid)
        val reloaded = SaveCodec.decode(bytes).world
        assertEquals(mid.emergencyOrders, reloaded.emergencyOrders)
        assertEquals(EmergencyOrderStatus.ACTIVE, reloaded.emergencyOrders.single().status)

        val finished = Simulation.advance(reloaded, q.value.hours, pauseAtCrisis = false).world
        assertTrue(finished.ships.single { it.id == flagshipId }.canJump)
        assertEquals(EmergencyOrderStatus.COMPLETED, finished.emergencyOrders.single().status)
        SaveCodec.validate(finished)
    }

    @Test
    fun cancelEmergencyOrderUnlocksShipAndRefundsSixtyPercentOfRemainingTime() {
        val (start, _, flagshipId) = catoNeimoidiaSoftlockWorld()
        val q = EmergencyRepairDesk.quoteOnboardRepair(start, start.playerId, flagshipId) as Quote.Available
        val started = (Simulation.dispatch(
            start,
            EmergencyCommand.StartRepair(cmdId(), start.playerId, flagshipId, EmergencyOrderKind.ONBOARD_JURY_RIG),
        ) as OrderResult.Applied).world
        val activeOrder = started.emergencyOrders.single()
        val expectedRefund = EmergencyRepairDesk.refundAmount(activeOrder, started.hour)

        val cancelled = (Simulation.dispatch(
            started,
            EmergencyCommand.CancelOrder(cmdId(), started.playerId, activeOrder.id),
        ) as OrderResult.Applied).world
        assertFalse(cancelled.inRepair(cancelled.ships.single { it.id == flagshipId }))
        assertEquals(EmergencyOrderStatus.CANCELLED, cancelled.emergencyOrders.single().status)
        assertEquals(started.account.balance.credits + expectedRefund.credits, cancelled.account.balance.credits)
        SaveCodec.validate(cancelled)
    }

    @Test
    fun format14SaveMigratesWithoutResetPreservesIdsAndAllowsEmergencyRepair() {
        val (softlockWorld, fleetId, flagshipId) = catoNeimoidiaSoftlockWorld()
        val json = Json { encodeDefaults = false; ignoreUnknownKeys = true }
        val payload = json.encodeToString(WorldState.serializer(), softlockWorld)
        assertFalse("Format 14 payload must not require emergencyOrders", payload.contains("emergencyOrders"))
        val format14Envelope = SaveCodec.Envelope(version = 14, sha256 = SaveCodec.digest(payload), payload = payload)
        val raw = json.encodeToString(SaveCodec.Envelope.serializer(), format14Envelope).encodeToByteArray()

        val decoded = SaveCodec.decode(raw)
        assertEquals(14, decoded.sourceVersion)
        assertTrue(decoded.needsBackup)
        assertEquals(softlockWorld.ships.map { it.id }, decoded.world.ships.map { it.id })
        assertEquals(softlockWorld.fleets.map { it.id }, decoded.world.fleets.map { it.id })
        assertEquals(500_965L, decoded.world.account.balance.credits)
        assertTrue(decoded.world.emergencyOrders.isEmpty())

        // Migrated Format-14 save can immediately run Phase 1 emergency repair and leave Cato Neimoidia
        val q = EmergencyRepairDesk.quoteOnboardRepair(decoded.world, decoded.world.playerId, flagshipId)
        assertTrue(q is Quote.Available)
        val diag = EmergencyRepairDesk.diagnoseFlight(decoded.world, decoded.world.playerId, fleetId, EntityId("system.kuat"))
        assertFalse(diag.canDepart)
        assertTrue(flagshipId in diag.blockedShipIds)
    }
}

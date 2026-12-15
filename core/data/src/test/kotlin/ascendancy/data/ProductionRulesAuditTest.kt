package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/**
 * V0.3.2 P0 Bug Audit & Production Rules Hardening Regression Suite.
 * Covers faction/era/mode production matrix, captured yards/academies,
 * Format 5->6 invalid order sanitization, hostile-system logistics blocking,
 * transport capacity enforcement during split/detachment, and combat retreat/wipeout invariants.
 */
class ProductionRulesAuditTest {

    private fun startWorld(
        mode: GameMode = GameMode.CAREER,
        role: StartingRole = StartingRole.SUPREME,
        seed: Long = OpeningScenario.SEED,
    ): WorldState = OpeningScenario.create(
        CommanderDraft(
            name = "Audit Test",
            origin = EntityId("system.coruscant"),
            age = 34,
            pronouns = "er/ihm",
            role = role,
            rules = RuleProfile(
                mode = mode,
                freeAppointments = mode == GameMode.CREATIVE,
                unlimitedResources = mode == GameMode.CREATIVE,
            ),
        ),
        seed = seed,
    )

    @Test
    fun productionMatrixEnforcesFactionAndEraInCareerAndAllowsCreative() {
        val career = startWorld(GameMode.CAREER)
        val kuatYard = career.yardsById.getValue(EntityId("facility.kuat"))
        val tipoca = career.facilitiesById.getValue(EntityId("facility.tipoca"))
        val leg = career.formationsById.getValue(EntityId("gar.legion-1"))

        // Republic yard in 22 VSY: Acclamator (11,000 Cr) allowed, CIS Recusant blocked
        assertTrue(Rules.commission(career, career.playerId, kuatYard.id, EntityId("hull.acclamator")) is Quote.Available)
        assertTrue(Rules.commission(career, career.playerId, kuatYard.id, EntityId("hull.recusant")) is Quote.Blocked)

        // Era-locked Republic fighter (ARC-170 = 21 VSY, V-Wing = 20 VSY) blocked in 22 VSY
        assertEquals(
            Quote.Blocked(Rejection.ERA_LOCKED),
            MilitaryRules.buildSquadron(career, career.playerId, kuatYard.id, EntityId("craft.arc-170")),
        )
        assertEquals(
            Quote.Blocked(Rejection.ERA_LOCKED),
            MilitaryRules.buildSquadron(career, career.playerId, kuatYard.id, EntityId("craft.v-wing")),
        )
        // Cross-faction Vulture blocked at Republic yard
        assertTrue(
            MilitaryRules.buildSquadron(career, career.playerId, kuatYard.id, EntityId("craft.vulture")) is Quote.Blocked,
        )

        // Ground training: Clone Phase II era-locked in 22 VSY; B1 cross-faction blocked at Kamino
        assertEquals(
            Quote.Blocked(Rejection.ERA_LOCKED),
            MilitaryRules.trainGroundUnit(career, career.playerId, tipoca.id, EntityId("unit.clone-p2"), leg.id),
        )
        assertTrue(
            MilitaryRules.trainGroundUnit(career, career.playerId, tipoca.id, EntityId("unit.b1"), leg.id) is Quote.Blocked,
        )

        // Creative mode explicitly allows cross-faction & future-era builds/training
        val creative = startWorld(GameMode.CREATIVE)
        assertTrue(Rules.commission(creative, creative.playerId, kuatYard.id, EntityId("hull.recusant")) is Quote.Available)
        assertTrue(MilitaryRules.buildSquadron(creative, creative.playerId, kuatYard.id, EntityId("craft.v-wing")) is Quote.Available)
        assertTrue(MilitaryRules.trainGroundUnit(creative, creative.playerId, tipoca.id, EntityId("unit.clone-p2"), leg.id) is Quote.Available)
        assertTrue(MilitaryRules.trainGroundUnit(creative, creative.playerId, tipoca.id, EntityId("unit.b1"), leg.id) is Quote.Available)
    }

    @Test
    fun capturedShipyardBlocksQueueControlAndLegacySaveSanitizerRefundsInvalidOrders() {
        val initial = startWorld(GameMode.CAREER)
        val yardId = EntityId("facility.kuat")
        val ordered = (Simulation.dispatch(
            initial,
            Order.Commission(EntityId("cmd.build-1"), initial.playerId, yardId, EntityId("hull.arquitens")),
        ) as OrderResult.Applied).world
        val order = ordered.orders.single()

        // Simulate enemy capture of Kuat
        val cisId = EntityId("faction.cis")
        val captured = ordered.copy(
            systems = ordered.systems.map {
                if (it.id == EntityId("system.kuat")) it.copy(controllerId = cisId, occupied = true) else it
            },
        )
        // Prioritizing or cancelling under enemy control is blocked
        assertEquals(
            Quote.Blocked(Rejection.AUTHORITY),
            NavalRules.cancelRefund(captured, captured.playerId, order.id),
        )
        assertTrue(
            Simulation.dispatch(
                captured,
                Order.PrioritizeBuild(EntityId("cmd.prio-1"), captured.playerId, order.id, priority = 1),
            ) is OrderResult.Refused,
        )

        // Legacy Format 5 save containing the invalid order is sanitized & refunded on upgrade to Format 6
        val testJson = kotlinx.serialization.json.Json { encodeDefaults = true }
        val payload = testJson.encodeToString(WorldState.serializer(), captured)
        val legacyBytes = testJson
            .encodeToString(SaveCodec.Envelope.serializer(), SaveCodec.Envelope(5, SaveCodec.digest(payload), payload))
            .encodeToByteArray()

        val decoded = SaveCodec.decode(legacyBytes)
        assertEquals(5, decoded.sourceVersion)
        assertTrue(decoded.needsBackup)
        assertTrue("Invalid build order on captured yard must be cancelled on Format 6 migration", decoded.world.orders.isEmpty())
        assertTrue(
            "60% refund for active cancelled order must be booked",
            decoded.world.account.balance.credits > captured.account.balance.credits,
        )
        // Historical dispatches preserved
        assertEquals(captured.dispatches.size, decoded.world.dispatches.size)

        // Re-encoding and decoding as Format 6 is strictly idempotent
        val roundTrip = SaveCodec.decode(SaveCodec.encode(decoded.world))
        assertFalse(roundTrip.needsBackup)
        assertEquals(decoded.world.account.balance, roundTrip.world.account.balance)
    }

    @Test
    fun hostileSystemBlocksFieldResupplyCrewReplacementAndSquadronReplenishment() {
        val world = startWorld(GameMode.CAREER)
        val ship = world.ships.first { it.id == EntityId("ship.vigilance") }
        val fleet = world.fleet(ship.fleetId)
        val sq = world.squadrons.first { it.carrierShipId == ship.id }
        val hostileWorld = world.copy(
            fleets = world.fleets.map { if (it.id == fleet.id) it.copy(systemId = EntityId("system.geonosis")) else it },
            ships = world.ships.map {
                if (it.id == ship.id) it.copy(systems = it.systems.copy(supply = 40, crew = ship.profile.crew / 2)) else it
            },
            squadrons = world.squadrons.map {
                if (it.id == sq.id) it.copy(systemId = EntityId("system.geonosis"), strength = 4) else it
            },
        )

        assertEquals(
            Quote.Blocked(Rejection.ORBIT_CONTESTED),
            NavalRules.service(hostileWorld, Maintain(EntityId("cmd.resup"), hostileWorld.playerId, ship.id, yard = null)),
        )
        assertEquals(
            Quote.Blocked(Rejection.ORBIT_CONTESTED),
            NavalRules.crewQuote(hostileWorld, hostileWorld.playerId, ship.id),
        )
        assertEquals(
            Quote.Blocked(Rejection.ORBIT_CONTESTED),
            MilitaryRules.replenishSquadron(hostileWorld, hostileWorld.playerId, sq.id),
        )
    }

    @Test
    fun transportCapacityGuardedOnSingleShipDetachmentAndFleetSplit() {
        val base = startWorld(GameMode.CAREER)
        val firstFleetId = EntityId("fleet.first")
        val legionId = EntityId("gar.legion-1")
        // Station GAR Legion (560 transportWeight + AT-TE requiring LAAT/c heavy lift) at Kuat and embark onto 1. Einsatzverband
        val atKuat = base.copy(
            groundFormations = base.groundFormations.map {
                if (it.id == legionId) it.copy(systemId = EntityId("system.kuat")) else it
            },
        )
        val embarked = (Simulation.dispatch(
            atKuat,
            MilitaryOrder.EmbarkFormation(EntityId("cmd.embark"), atKuat.playerId, legionId, firstFleetId),
        ) as OrderResult.Applied).world

        // Detaching the main Venator carrier alone removes LAAT/c heavy lift & drops troop capacity from 850 to 350 (< 560)
        val detachResult = Rules.flight(
            embarked, embarked.playerId, firstFleetId, EntityId("system.coruscant"), EntityId("ship.vigilance"),
        )
        assertEquals(Quote.Blocked(Rejection.TRANSPORT_REQUIRED), detachResult)

        // Splitting out the Venator must also be blocked with TRANSPORT_REQUIRED
        val splitRejection = NavalRules.check(
            embarked,
            Reform(
                EntityId("cmd.split"), embarked.playerId, firstFleetId, ReformKind.SPLIT,
                setOf(EntityId("ship.vigilance")), name = "Abspaltung",
            ),
        )
        assertEquals(Rejection.TRANSPORT_REQUIRED, splitRejection)
    }

    @Test
    fun noOpSquadronAssignmentAndCombatTrainingBlocked() {
        val world = startWorld(GameMode.CAREER)
        val sq = world.squadrons.first { it.carrierShipId == EntityId("ship.vigilance") }
        // Reassigning a squadron to the carrier it is already aboard is a no-op -> INVALID
        assertEquals(
            Rejection.INVALID,
            MilitaryRules.assignSquadron(world, world.playerId, sq.id, EntityId("ship.vigilance")),
        )

        // Ground training into a formation actively engaged in a ground operation is blocked
        val tipoca = world.facilitiesById.getValue(EntityId("facility.tipoca"))
        val legion = world.formationsById.getValue(EntityId("gar.legion-1"))
        val activeOp = GroundOperation(
            id = EntityId("ground-op.test"),
            systemId = EntityId("system.umbara"),
            startHour = world.hour,
            nextPhaseHour = world.hour + 12,
            phase = GroundOpPhase.ASSAULT,
            attackerFactionId = EntityId("faction.republic"),
            defenderFactionId = EntityId("faction.cis"),
            attackerFormationIds = setOf(legion.id),
            defenderFormationIds = setOf(EntityId("cis.garrison-umbara")),
            initialAttackerElements = legion.totalElements,
            initialDefenderElements = 5,
        )
        val inOpWorld = world.copy(groundOperations = listOf(activeOp))
        assertEquals(
            Quote.Blocked(Rejection.IN_BATTLE),
            MilitaryRules.trainGroundUnit(inOpWorld, inOpWorld.playerId, tipoca.id, EntityId("unit.clone-p1"), legion.id),
        )
    }

    @Test
    fun multiYearMultiSeedSimulationPreservesAllInvariants() {
        for (seed in listOf(220194L, 90125L)) {
            var world = startWorld(GameMode.CAREER, StartingRole.COMMANDER, seed = seed)
            // Advance 1 full year (8760 hours) in 100h steps (testing 100x time warp & AI)
            var remaining = GalacticCalendar.YEAR.toInt()
            while (remaining > 0) {
                val step = minOf(100, remaining)
                world = Simulation.advance(world, step, pauseAtCrisis = false).world
                remaining -= step
            }
            SaveCodec.validate(world)
            // No orphaned embarked formations referencing dead fleets
            val fleetIds = world.fleetsById.keys
            assertTrue(world.groundFormations.all { it.embarkedFleetId == null || it.embarkedFleetId in fleetIds })
            // No negative balances
            assertTrue(world.account.balance.covers(Resources(0, 0, 0)))
            assertTrue(world.accounts.all { it.balance.covers(Resources(0, 0, 0)) })
        }
    }
}

package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class V0431AuditClosingTest {
    private var seq = 1
    private fun cmdId() = EntityId("cmd.v0431audit-${seq++}")

    @Test
    fun peltaEmergencyRepairIsFasterAndRestoresHigherReadinessThanOnboard() {
        val base = OpeningScenario.create(
            CommanderDraft("Leon Stark", EntityId("system.kuat"), 28, ""),
            seed = 22_043L,
        ).withoutCommands()
        val fleetId = EntityId("fleet.first")
        val flagship = base.shipsByFleet.getValue(fleetId).first { it.combatant }
        val pelta = base.tenders(fleetId).first()
        val damaged = base.copy(
            account = base.account.copy(balance = Resources(500_965, 500, 500)),
            ships = base.ships.map { s ->
                when (s.id) {
                    flagship.id -> s.copy(condition = 10, systems = s.systems.copy(engines = 10, hyperdrive = 10, supply = 60))
                    pelta.id -> s.copy(stores = Stores(provisions = 800))
                    else -> s
                }
            },
        )
        val onboard = EmergencyRepairDesk.quoteOnboardRepair(damaged, damaged.playerId, flagship.id) as Quote.Available
        val peltaQ = EmergencyRepairDesk.quotePeltaRepair(damaged, damaged.playerId, flagship.id, pelta.id) as Quote.Available
        assertTrue(
            "Pelta (${peltaQ.value.hours}h) must be faster than onboard (${onboard.value.hours}h)",
            peltaQ.value.hours < onboard.value.hours,
        )
        assertTrue(peltaQ.value.targetHull > onboard.value.targetHull)
        assertTrue(peltaQ.value.targetEngines > onboard.value.targetEngines)
        assertTrue(peltaQ.value.targetHyperdrive > onboard.value.targetHyperdrive)
        assertTrue(peltaQ.value.storesUsed.provisions > 0)
    }

    @Test
    fun anhangAEndToEndReturnToKuatCompletesDutyWithExactlyOneRewardAndSaveReloads() {
        val base = OpeningScenario.create(
            CommanderDraft("Leon Stark", EntityId("system.kuat"), 28, ""),
            seed = 22_043L,
        ).withoutCommands()
        val cato = EntityId("system.cato-neimoidia")
        val kuat = EntityId("system.kuat")
        val fleetId = EntityId("fleet.first")
        val flagship = base.shipsByFleet.getValue(fleetId).first { it.combatant }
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
        val start = base.copy(
            account = base.account.copy(balance = Resources(500_965, 500, 500)),
            people = base.people.map { if (it.id == base.playerId) it.copy(name = "Leon Stark", locationId = cato, aboard = fleetId) else it },
            fleets = base.fleets.map { if (it.id == fleetId) it.copy(systemId = cato, voyage = null) else it },
            ships = base.ships.map {
                if (it.id == flagship.id) it.copy(condition = 12, systems = it.systems.copy(engines = 10, hyperdrive = 8, supply = 50)) else it
            },
            squadrons = base.squadrons.map { if (it.carrierShipId in base.shipsByFleet.getValue(fleetId).map { s -> s.id }) it.copy(systemId = cato) else it },
            service = base.service.copy(active = duty),
        )
        val successesBefore = start.service.successes
        // 1. Return is blocked
        assertFalse(EmergencyRepairDesk.diagnoseFlight(start, start.playerId, fleetId, kuat).canDepart)
        // 2. Start onboard emergency repair
        val quote = EmergencyRepairDesk.quoteOnboardRepair(start, start.playerId, flagship.id) as Quote.Available
        val repairing = (Simulation.dispatch(
            start,
            EmergencyCommand.StartRepair(cmdId(), start.playerId, flagship.id, EmergencyOrderKind.ONBOARD_JURY_RIG),
        ) as OrderResult.Applied).world
        // 3. Save/reload mid-emergency
        val midReload = SaveCodec.decode(SaveCodec.encode(Simulation.advance(repairing, quote.value.hours / 2, pauseAtCrisis = false).world)).world
        assertTrue(midReload.emergencyOrders.any { it.status == EmergencyOrderStatus.ACTIVE })
        // 4. Finish repair & depart to Kuat
        val repaired = Simulation.advance(midReload, quote.value.hours - (quote.value.hours / 2) + 1, pauseAtCrisis = false).world
        assertTrue(EmergencyRepairDesk.diagnoseFlight(repaired, repaired.playerId, fleetId, kuat).canDepart)
        val departed = (Simulation.dispatch(repaired, Order.Move(cmdId(), repaired.playerId, fleetId, kuat)) as OrderResult.Applied).world
        val eta = (departed.fleet(fleetId).voyage!!.arrivalHour - departed.hour).toInt()
        // 5. Save/reload just before payout/arrival
        val preArrival = SaveCodec.decode(SaveCodec.encode(Simulation.advance(departed, (eta - 1).coerceAtLeast(1), pauseAtCrisis = false).world)).world
        assertEquals(successesBefore, preArrival.service.successes)
        // 6. Arrive at Kuat -> duty completes with EXACTLY ONE reward
        val arrived = Simulation.advance(preArrival, 4, pauseAtCrisis = false).world
        assertEquals(kuat, arrived.fleet(fleetId).systemId)
        assertEquals(DutyPhase.SUCCESS, arrived.service.active?.phase)
        assertEquals(successesBefore + 1, arrived.service.successes)
        // 7. Extra ticks + save/reload NEVER pay a second reward
        val later = SaveCodec.decode(SaveCodec.encode(Simulation.advance(arrived, 24, pauseAtCrisis = false).world)).world
        assertEquals(successesBefore + 1, later.service.successes)
        SaveCodec.validate(later)
    }

    @Test
    fun missionStaysInReturnPhaseDuringBoundedEmergencyGraceWindow() {
        val base = OpeningScenario.create(CommanderDraft("Leon Stark", EntityId("system.kuat"), 28, ""), seed = 22_043L).withoutCommands()
        val cato = EntityId("system.cato-neimoidia")
        val kuat = EntityId("system.kuat")
        val fleetId = EntityId("fleet.first")
        val flagship = base.shipsByFleet.getValue(fleetId).first { it.combatant }
        val issuer = base.people.first { it.factionId == base.player.factionId && it.id != base.playerId }.id
        val duty = Duty(
            serial = base.service.serial,
            kind = DutyKind.STRIKE,
            title = "Blockade brechen",
            issuer = issuer,
            organization = base.fleet(fleetId).organizationId ?: EntityId("org.first"),
            system = cato,
            control = base.system(cato).controllerId,
            skill = Skill.TACTICS,
            phase = DutyPhase.ASSIGNED,
            fleet = fleetId,
            deadline = base.hour + 10,
            startHour = base.hour,
            steps = listOf(DutyStep(StepKind.RETURN, "Rückkehr nach Kuat", kuat)),
            done = 0,
        )
        val stranded = base.copy(
            people = base.people.map { if (it.id == base.playerId) it.copy(locationId = cato, aboard = fleetId) else it },
            fleets = base.fleets.map { if (it.id == fleetId) it.copy(systemId = cato, voyage = null) else it },
            ships = base.ships.map {
                if (it.id == flagship.id) it.copy(condition = 12, systems = it.systems.copy(engines = 10, hyperdrive = 8, supply = 50)) else it
            },
            squadrons = base.squadrons.map { if (it.carrierShipId in base.shipsByFleet.getValue(fleetId).map { s -> s.id }) it.copy(systemId = cato) else it },
            service = base.service.copy(active = duty),
        )
        val repairing = (Simulation.dispatch(
            stranded,
            EmergencyCommand.StartRepair(cmdId(), stranded.playerId, flagship.id, EmergencyOrderKind.ONBOARD_JURY_RIG),
        ) as OrderResult.Applied).world
        // Advance past original deadline (+10h) while repair (~25h) is still active -> mission MUST remain ASSIGNED (bounded grace!)
        val midGrace = Simulation.advance(repairing, 15, pauseAtCrisis = false).world
        assertEquals(DutyPhase.ASSIGNED, midGrace.service.active?.phase)
        // After grace window expires without returning, it terminates cleanly (no infinite reset)
        val expired = Simulation.advance(midGrace, 80, pauseAtCrisis = false).world
        assertTrue(expired.service.active?.phase?.terminal == true)
    }

    @Test
    fun fleetHierarchyParentFleetGrantsRealCommandAuthorityOverChildTaskForce() {
        val base = OpeningScenario.create(
            CommanderDraft("Leon Stark", EntityId("system.kuat"), 28, "", role = StartingRole.COMMANDER),
        ).withoutCommands()
        val parent = EntityId("fleet.first")
        // Create two custom-named Task Forces
        val w1 = (Simulation.dispatch(base, Reform(cmdId(), base.playerId, parent, ReformKind.CREATE, name = "Task Force Aurek")) as OrderResult.Applied).world
        val w2 = (Simulation.dispatch(w1, Reform(cmdId(), w1.playerId, parent, ReformKind.CREATE, name = "Task Force Besh")) as OrderResult.Applied).world
        val aurek = w2.fleets.single { it.name == "Task Force Aurek" }
        val besh = w2.fleets.single { it.name == "Task Force Besh" }
        // Attach Aurek under parent fleet; even if Aurek's own organizationId is null, parent hierarchy grants command authority!
        val withHierarchy = (Simulation.dispatch(
            w2,
            MilitaryCommandOrder.SetFleetHierarchy(cmdId(), w2.playerId, aurek.id, FormationTier.TASK_FORCE, parent),
        ) as OrderResult.Applied).world
        val detachedOrgChild = withHierarchy.fleet(aurek.id).copy(organizationId = null)
        val probeWorld = withHierarchy.copy(fleets = withHierarchy.fleets.map { if (it.id == aurek.id) detachedOrgChild else it })
        assertTrue(probeWorld.canCommand(probeWorld.playerId, probeWorld.fleet(aurek.id)))
        // Without parentFleetId, a fleet with null organizationId is NOT commanded by player
        val orphan = besh.copy(organizationId = null, parentFleetId = null)
        val orphanWorld = probeWorld.copy(fleets = probeWorld.fleets.map { if (it.id == besh.id) orphan else it })
        assertFalse(orphanWorld.canCommand(orphanWorld.playerId, orphanWorld.fleet(besh.id)))
    }

    @Test
    fun longTermSimulation90_180_365DaysRemainsValidAndBounded() {
        var world = OpeningScenario.create(
            LifePath.JEDI_GENERAL.draft().copy(name = "Leon Stark", age = 22, circle = CircleMode.NONE).commander(),
            seed = 43_001L,
        )
        val t0 = System.nanoTime()
        for (milestoneDays in listOf(90, 180, 365)) {
            val targetHour = milestoneDays * 24L
            while (world.hour < targetHour) {
                val step = minOf(24L, targetHour - world.hour).toInt()
                world = Simulation.advance(world, step, pauseAtCrisis = false).world
            }
            SaveCodec.validate(world)
            val encoded = SaveCodec.encode(world)
            val decoded = SaveCodec.decode(encoded).world
            assertEquals(world.hour, decoded.hour)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            println("MESSWERT | LANGZEIT | Tag $milestoneDays | save_bytes=${encoded.size} | people=${world.people.size} | fleets=${world.fleets.size} | elapsed_ms=$elapsedMs")
        }
    }
}

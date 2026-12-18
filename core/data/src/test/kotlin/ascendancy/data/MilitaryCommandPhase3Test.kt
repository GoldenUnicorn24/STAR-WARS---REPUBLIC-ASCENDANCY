package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class MilitaryCommandPhase3Test {
    private var seq = 1L
    private fun cmdId() = EntityId("cmd.phase3-${seq++}")

    private fun startWorld(): WorldState = OpeningScenario.create(
        CommanderDraft("Leon Stark", EntityId("system.kuat"), 28, "", role = StartingRole.SUPREME),
    ).withoutCommands().let {
        it.copy(account = it.account.copy(balance = Resources(250_000, 2_000, 2_000)))
    }

    private fun apply(world: WorldState, order: Order): WorldState {
        val res = Simulation.dispatch(world, order)
        assertTrue("Expected Applied for $order, got $res", res is OrderResult.Applied)
        return (res as OrderResult.Applied).world
    }

    @Test
    fun flagshipDesignationAndFleetHierarchyPreventCyclesAndPersist() {
        var w = startWorld()
        val fleet1 = EntityId("fleet.first")
        val warship = w.shipsByFleet.getValue(fleet1).first { it.combatant }
        val tender = w.tenders(fleet1).first()

        // Support ship cannot be flagship
        assertEquals(
            OrderResult.Refused(Rejection.SUPPORT_ONLY),
            Simulation.dispatch(w, MilitaryCommandOrder.DesignateFlagship(cmdId(), w.playerId, fleet1, tender.id)),
        )
        w = apply(w, MilitaryCommandOrder.DesignateFlagship(cmdId(), w.playerId, fleet1, warship.id))
        assertEquals(warship.id, w.fleet(fleet1).flagshipId)

        // Create child flotilla and attach under Sector Fleet
        w = apply(w, Reform(cmdId(), w.playerId, fleet1, ReformKind.CREATE, name = "Task Force Aurek"))
        val child = w.fleets.single { it.name == "Task Force Aurek" }
        w = apply(w, MilitaryCommandOrder.SetFleetHierarchy(cmdId(), w.playerId, fleet1, FormationTier.SECTOR_FLEET, null))
        w = apply(w, MilitaryCommandOrder.SetFleetHierarchy(cmdId(), w.playerId, child.id, FormationTier.TASK_FORCE, fleet1))
        assertEquals(FormationTier.SECTOR_FLEET, w.fleet(fleet1).tier)
        assertEquals(fleet1, w.fleet(child.id).parentFleetId)

        // Cycle guard blocks making parent a child of its own child
        assertEquals(
            OrderResult.Refused(Rejection.INVALID),
            Simulation.dispatch(w, MilitaryCommandOrder.SetFleetHierarchy(cmdId(), w.playerId, fleet1, FormationTier.FLOTILLA, child.id)),
        )

        val reloaded = SaveCodec.decode(SaveCodec.encode(w)).world
        assertEquals(w, reloaded)
    }

    @Test
    fun coreClonesRosterCtNumbersRecruitAssignAndAwardsWork() {
        var w = startWorld()
        val fleet1 = EntityId("fleet.first")
        val warship = w.shipsByFleet.getValue(fleet1).first { it.combatant }

        w = apply(w, MilitaryCommandOrder.InitializeCoreClones(cmdId(), w.playerId, null, warship.id))
        assertTrue(w.clones.size in MilitaryCommandCatalog.MIN_CORE_CLONES..MilitaryCommandCatalog.MAX_CORE_CLONES)
        assertTrue(w.clones.any { it.ctNumber == "CT-7567" && it.callsign == "Rex" })

        // Recruit additional core clone with CT number & callsign
        w = apply(w, MilitaryCommandOrder.RecruitCoreClone(cmdId(), w.playerId, "CT-9904", "Crosshair", CloneRole.SCOUT, null, warship.id))
        val recruited = w.clones.single { it.ctNumber == "CT-9904" }
        assertEquals("Crosshair", recruited.callsign)

        // Duplicate CT number refused
        assertEquals(
            OrderResult.Refused(Rejection.ALREADY_EXISTS),
            Simulation.dispatch(w, MilitaryCommandOrder.RecruitCoreClone(cmdId(), w.playerId, "CT-9904", "Dup", CloneRole.SCOUT)),
        )

        // Grant military award boosts clone morale & persists
        val beforeMorale = recruited.morale
        w = apply(w, MilitaryCommandOrder.GrantAward(cmdId(), w.playerId, recruited.id, AwardKind.REPUBLIC_VALOR_CROSS, "Einsatz über Cato Neimoidia"))
        val awarded = w.clones.single { it.id == recruited.id }
        assertTrue(awarded.morale > beforeMorale)
        assertEquals(1, awarded.awards.size)
        assertEquals(1, w.awards.size)

        val reloaded = SaveCodec.decode(SaveCodec.encode(w)).world
        assertEquals(w, reloaded)
    }

    @Test
    fun stationsShieldsOrbitalSupportAndQuartersApplyRealCostsAndEffects() {
        var w = startWorld()
        val kuat = EntityId("system.kuat")
        val fleet1 = EntityId("fleet.first")
        val warship = w.shipsByFleet.getValue(fleet1).first { it.combatant }

        // Build Sector Citadel with planetary shield
        val beforeCredits = w.account.balance.credits
        w = apply(w, MilitaryCommandOrder.BuildStation(cmdId(), w.playerId, kuat, StationKind.SECTOR_CITADEL, "Kuat Zitadelle"))
        val stBuilding = w.stations.single()
        assertTrue("Non-creative station must be under construction, not instant", stBuilding.underConstruction)
        assertFalse("Shield cannot be active while station is under construction", stBuilding.shieldActive)
        assertEquals(beforeCredits - StationKind.SECTOR_CITADEL.credits, w.account.balance.credits)
        // Advance real build time (168h for Sector Citadel)
        val targetH = w.hour + StationKind.SECTOR_CITADEL.buildHours; while (w.hour < targetH) { w = Simulation.advance(w, (targetH - w.hour).coerceAtMost(24L).toInt()).world }
        val st = w.stations.single()
        assertFalse(st.underConstruction)
        assertTrue(st.shieldActive)

        // Damage station shield & repair with real cost
        w = w.copy(stations = w.stations.map { it.copy(hull = 70, shieldGenerator = 20) })
        assertFalse(w.stations.single().shieldActive)
        w = apply(w, MilitaryCommandOrder.RepairStationShields(cmdId(), w.playerId, st.id))
        assertTrue(w.stations.single().shieldActive)

        // Orbital support consumes real warship ammo & credits
        val ammoBefore = w.ships.single { it.id == warship.id }.systems.ammo
        w = apply(w, MilitaryCommandOrder.RequestOrbitalSupport(cmdId(), w.playerId, fleet1, kuat, OrbitalSupportKind.PRECISION_STRIKE))
        assertEquals(ammoBefore - OrbitalSupportKind.PRECISION_STRIKE.ammoCostPct, w.ships.single { it.id == warship.id }.systems.ammo)

        // Quarters assignment reduces stress & persists
        w = w.copy(people = w.people.map { if (it.id == w.playerId) it.copy(condition = it.condition.copy(stress = 40)) else it })
        w = apply(w, MilitaryCommandOrder.AssignQuarters(cmdId(), w.playerId, w.playerId, warship.id, QuartersTier.FLAGSHIP_SUITE))
        assertEquals(QuartersTier.FLAGSHIP_SUITE, w.quarters.single().tier)
        assertTrue(w.player.condition.stress < 40)

        val reloaded = SaveCodec.decode(SaveCodec.encode(w)).world
        assertEquals(w, reloaded)
    }
}

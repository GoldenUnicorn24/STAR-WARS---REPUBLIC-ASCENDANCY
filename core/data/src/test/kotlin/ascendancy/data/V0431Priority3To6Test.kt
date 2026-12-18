package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class V0431Priority3To6Test {
    private var seq = 1
    private fun cmdId() = EntityId("cmd.p36-${seq++}")
    private fun advanceHours(start: WorldState, hours: Long): WorldState {
        var cur = start
        val target = start.hour + hours
        while (cur.hour < target) {
            val step = (target - cur.hour).coerceAtMost(24L).toInt()
            cur = Simulation.advance(cur, step).world
        }
        return cur
    }

    private fun startCommanderWorld(): WorldState {
        val base = OpeningScenario.create(
            LifePath.COMMANDER.draft().copy(name = "Admiral Kaelen", age = 34, circle = CircleMode.NONE).commander(),
        )
        return base.copy(account = base.account.copy(balance = Resources(100_000, 1_500, 1_000)))
    }

    @Test
    fun persistentTaskForcesCrudMergeDissolveNoFreeSoldiersNoDoubleCountingAndCanonicalClonesScoped() {
        var w = startCommanderWorld()
        val me = w.playerId
        val kuat = EntityId("system.kuat")
        val fleet1 = w.fleets.first { it.factionId == w.player.factionId && w.canCommand(me, it) }

        // Initialize unit-scoped core clones: NOT all famous canonical clones (Cody, Bly, Fives, Echo, Kix, Hevy) are dumped onto player
        w = (Simulation.dispatch(w, MilitaryCommandOrder.InitializeCoreClones(cmdId(), me)) as OrderResult.Applied).world
        assertFalse("Cody must not be handed to every player", w.clones.any { it.callsign == "Cody" })
        assertFalse("Bly must not be handed to every player", w.clones.any { it.callsign == "Bly" })
        assertFalse("Fives must not be handed to every player", w.clones.any { it.callsign == "Fives" })
        val clone1 = w.clones[0]
        val clone2 = w.clones[1]

        // Fake non-existent soldier ID rejected (no free soldiers!)
        val fakeRes = Simulation.dispatch(
            w,
            MilitaryCommandOrder.CreateTaskForce(
                id = cmdId(), actor = me, name = "Phantom-Verband",
                homePortSystemId = kuat, commanderId = me,
                coreMemberIds = listOf(EntityId("fake.free.soldier")),
            ),
        )
        assertEquals(OrderResult.Refused(Rejection.INVALID), fakeRes)

        // Create TaskForce 1 with stable ID, emblem, motto, designation, real fleet & real clone
        w = (Simulation.dispatch(
            w,
            MilitaryCommandOrder.CreateTaskForce(
                id = cmdId(), actor = me, name = "Speerspitze Kuat", designation = "TF-01",
                homePortSystemId = kuat, commanderId = me,
                specialization = TaskForceSpecialization.ASSAULT,
                motto = "Durchbruch ohne Zögern",
                emblem = TaskForceEmblem.STAR_LANCE,
                fleetIds = listOf(fleet1.id),
                coreMemberIds = listOf(clone1.id),
            ),
        ) as OrderResult.Applied).world
        val tf1 = w.taskForces.single()
        assertEquals("Speerspitze Kuat", tf1.name)
        assertEquals("TF-01", tf1.designation)
        assertEquals(TaskForceEmblem.STAR_LANCE, tf1.emblem)

        // Double counting fleet1 or clone1 in a second TaskForce MUST be refused
        assertEquals(
            OrderResult.Refused(Rejection.ALREADY_EXISTS),
            Simulation.dispatch(
                w,
                MilitaryCommandOrder.CreateTaskForce(
                    id = cmdId(), actor = me, name = "Doppelverband",
                    homePortSystemId = kuat, commanderId = me,
                    fleetIds = listOf(fleet1.id),
                ),
            ),
        )
        assertEquals(
            OrderResult.Refused(Rejection.ALREADY_EXISTS),
            Simulation.dispatch(
                w,
                MilitaryCommandOrder.CreateTaskForce(
                    id = cmdId(), actor = me, name = "Doppelkader",
                    homePortSystemId = kuat, commanderId = me,
                    coreMemberIds = listOf(clone1.id),
                ),
            ),
        )

        // Create TaskForce 2 with distinct real member clone2
        w = (Simulation.dispatch(
            w,
            MilitaryCommandOrder.CreateTaskForce(
                id = cmdId(), actor = me, name = "Aufklärer Kern", designation = "TF-02",
                homePortSystemId = kuat, commanderId = me,
                specialization = TaskForceSpecialization.RECON,
                emblem = TaskForceEmblem.WOLF_PACK,
                coreMemberIds = listOf(clone2.id),
            ),
        ) as OrderResult.Applied).world
        val tf2 = w.taskForces.single { it.name == "Aufklärer Kern" }

        // Rename TaskForce 1
        w = (Simulation.dispatch(
            w,
            MilitaryCommandOrder.RenameTaskForce(cmdId(), me, tf1.id, "Kern-Stoßgruppe", "TF-01A", "Für die Republik", TaskForceEmblem.REPUBLIC_CREST),
        ) as OrderResult.Applied).world
        assertEquals("Kern-Stoßgruppe", w.taskForces.single { it.id == tf1.id }.name)

        // Merge TF-02 into TF-01: source dissolved with empty lists (zero double counting), target holds both clones
        w = (Simulation.dispatch(w, MilitaryCommandOrder.MergeTaskForces(cmdId(), me, tf2.id, tf1.id)) as OrderResult.Applied).world
        val mergedTarget = w.taskForces.single { it.id == tf1.id }
        val mergedSource = w.taskForces.single { it.id == tf2.id }
        assertEquals(TaskForceStatus.DISSOLVED, mergedSource.status)
        assertTrue(mergedSource.coreMemberIds.isEmpty())
        assertEquals(setOf(clone1.id, clone2.id), mergedTarget.coreMemberIds.toSet())

        // Save/reload preserves exact IDs, emblem, motto, members
        val reloaded = SaveCodec.decode(SaveCodec.encode(w)).world
        assertEquals(mergedTarget, reloaded.taskForces.single { it.id == tf1.id })

        // Dissolve TF-01 cleanly releases fleet1 and clones
        w = (Simulation.dispatch(reloaded, MilitaryCommandOrder.DissolveTaskForce(cmdId(), me, tf1.id)) as OrderResult.Applied).world
        val dissolved = w.taskForces.single { it.id == tf1.id }
        assertEquals(TaskForceStatus.DISSOLVED, dissolved.status)
        assertTrue(dissolved.fleetIds.isEmpty() && dissolved.coreMemberIds.isEmpty())
    }

    @Test
    fun autoEmergencyRepairRespectsOptInDefaultBudgetAndCreditReserve() {
        var w = startCommanderWorld()
        val me = w.playerId
        val fleet = w.fleets.first { it.factionId == w.player.factionId && w.canCommand(me, it) }
        val ship = w.shipsByFleet.getValue(fleet.id).first()

        // Move fleet to Cato Neimoidia (no friendly shipyard) and damage ship so it is immobile
        w = w.copy(fleets = w.fleets.map { if (it.id == fleet.id) it.copy(systemId = EntityId("system.alderaan")) else it })
        w = w.copy(
            ships = w.ships.map {
                if (it.id == ship.id) it.copy(condition = 15, systems = it.systems.copy(engines = 10, hyperdrive = 10, supply = 80)) else it
            },
        )
        // 1. Default / old save (no policy): advancing 24h NEVER starts auto-repair or charges credits!
        val creditsBefore = w.account.balance.credits
        val afterDefault = advanceHours(w, 24L)
        assertTrue("Old saves with disabled auto-repair must not auto-create emergency orders", afterDefault.emergencyOrders.isEmpty())
        assertTrue("Old saves must not be charged unexpectedly (got ${afterDefault.account.balance.credits} vs $creditsBefore)", afterDefault.account.balance.credits >= creditsBefore)

        // 2. Enable policy with reserve higher than available credits -> must NOT trigger
        var withHighReserve = (Simulation.dispatch(
            w,
            EmergencyCommand.ConfigureAutoRepair(
                id = cmdId(), actor = me, fleetId = fleet.id,
                policy = AutoEmergencyRepairPolicy(enabled = true, maxCreditsPerIncident = 5_000, minCreditReserve = 200_000, priority = RepairPriority.MOBILITY_FIRST),
            ),
        ) as OrderResult.Applied).world
        withHighReserve = Simulation.advance(withHighReserve, 2).world
        assertTrue("Reserve protection must prevent auto-repair when credits < reserve", withHighReserve.emergencyOrders.isEmpty())

        // 3. Enable policy with realistic reserve & budget -> triggers real emergency order automatically!
        var withPolicy = (Simulation.dispatch(
            w,
            EmergencyCommand.ConfigureAutoRepair(
                id = cmdId(), actor = me, fleetId = fleet.id,
                policy = AutoEmergencyRepairPolicy(enabled = true, maxCreditsPerIncident = 5_000, minCreditReserve = 1_000, priority = RepairPriority.CHEAPEST),
            ),
        ) as OrderResult.Applied).world
        val q = EmergencyRepairDesk.quoteOnboardRepair(withPolicy, me, ship.id)
        assertTrue("Expected onboard quote available, got $q (inBattle=${withPolicy.inBattle(fleet)})", q is Quote.Available)
        withPolicy = Simulation.advance(withPolicy, 2).world
        val direct = EmergencyRepairDesk.tickAutoRepair(withPolicy); assertTrue("hour=${withPolicy.hour} policies=${withPolicy.autoRepairPolicies} orders=${withPolicy.emergencyOrders} direct=${direct.emergencyOrders} q=${q}", withPolicy.emergencyOrders.any { it.shipId == ship.id })
    }

    @Test
    fun persistentMentorRelationshipTracksPlanHistoryAndPreventsFarming() {
        val draft = LifePath.JEDI_GENERAL.draft().copy(
            name = "Meister Vorn",
            age = 34,
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Lyra Tane",
                age = 17,
                career = CompanionCareer.JEDI,
                rank = "rank.jedi.padawan",
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.BRIEFING,
                directAssignDayOne = true,
            ),
        )
        var w = OpeningScenario.create(draft.commander())
        val me = w.playerId
        val rel0 = w.mentorRelationships.single()
        assertEquals(MentorStatus.ACTIVE, rel0.status)

        // Session 1 succeeds and updates plan & history
        w = (LivingCompanionsDesk.handle(
            w,
            CompanionCommand.RunMentoring(cmdId(), me, Encounters.companion, MentoringFocus.DISCIPLINE, actorIsMentor = true),
        ) as OrderResult.Applied).world
        val rel1 = w.mentorRelationships.single()
        assertEquals(1, rel1.plan.first { it.focus == MentoringFocus.DISCIPLINE }.completedSessions)
        assertTrue(rel1.history.size > rel0.history.size)

        // Immediate repeat MUST be refused (24h anti-farming cooldown!)
        val farmAttempt = LivingCompanionsDesk.handle(
            w,
            CompanionCommand.RunMentoring(cmdId(), me, Encounters.companion, MentoringFocus.DISCIPLINE, actorIsMentor = true),
        )
        assertEquals(OrderResult.Refused(Rejection.COOLDOWN), farmAttempt)

        // Advance 24h game time -> next session succeeds
        w = advanceHours(w, 24L)
        val after24h = LivingCompanionsDesk.handle(
            w,
            CompanionCommand.RunMentoring(cmdId(), me, Encounters.companion, MentoringFocus.DISCIPLINE, actorIsMentor = true),
        )
        assertTrue("Training after 24h game time must succeed: $after24h", after24h is OrderResult.Applied)

        // UpdateMentorPlan changes goal/status and records history
        val updated = (LivingCompanionsDesk.handle(
            (after24h as OrderResult.Applied).world,
            CompanionCommand.UpdateMentorPlan(cmdId(), me, rel0.id, currentGoal = "Lichtschwert-Form III", status = MentorStatus.PAUSED),
        ) as OrderResult.Applied).world
        val relFinal = updated.mentorRelationships.single()
        assertEquals(MentorStatus.PAUSED, relFinal.status)
        assertEquals("Lichtschwert-Form III", relFinal.currentGoal)
    }

    @Test
    fun stationsRequireRealBuildTimeOutsideCreativeAndOrbitalSupportHasCooldownAndQuartersRecoverStress() {
        var w = startCommanderWorld()
        val me = w.playerId
        val kuat = EntityId("system.kuat")
        val fleet = w.fleets.first { it.factionId == w.player.factionId && w.canCommand(me, it) }

        // Non-creative DEFENSE_PLATFORM has 48h build time
        w = (Simulation.dispatch(w, MilitaryCommandOrder.BuildStation(cmdId(), me, kuat, StationKind.DEFENSE_PLATFORM, "Kuat Bastion")) as OrderResult.Applied).world
        val building = w.stations.single()
        assertTrue(building.underConstruction)
        assertFalse(building.operational)
        assertEquals(48L, building.constructionRemainingHours)

        // After 24h still under construction
        w = advanceHours(w, 24L)
        assertTrue(w.stations.single().underConstruction)
        assertEquals(24L, w.stations.single().constructionRemainingHours)

        // After another 24h (48h total) -> operational at 100%
        w = advanceHours(w, 24L)
        val completed = w.stations.single()
        assertFalse(completed.underConstruction)
        assertTrue(completed.operational)
        assertEquals(100, completed.hull)

        // Orbital support 6h per-system cooldown
        w = (Simulation.dispatch(w, MilitaryCommandOrder.RequestOrbitalSupport(cmdId(), me, fleet.id, kuat, OrbitalSupportKind.PRECISION_STRIKE)) as OrderResult.Applied).world
        assertEquals(
            OrderResult.Refused(Rejection.COOLDOWN),
            Simulation.dispatch(w, MilitaryCommandOrder.RequestOrbitalSupport(cmdId(), me, fleet.id, kuat, OrbitalSupportKind.SUPPLY_DROP)),
        )

        // Quarters daily stress recovery
        w = w.copy(people = w.people.map { if (it.id == me) it.copy(condition = it.condition.copy(stress = 50)) else it })
        w = (Simulation.dispatch(w, MilitaryCommandOrder.AssignQuarters(cmdId(), me, me, null, QuartersTier.OFFICER_CABIN)) as OrderResult.Applied).world
        val stressAfterAssign = w.player.condition.stress
        w = advanceHours(w, 24L)
        assertTrue("Quarters must provide ongoing daily stress recovery", w.player.condition.stress < stressAfterAssign)
    }
}

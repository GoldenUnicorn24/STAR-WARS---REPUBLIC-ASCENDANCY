package ascendancy.simulation

import ascendancy.model.*
import ascendancy.simulation.ai.PersonalityEngine

/** Deterministic milestones, with a bounded number of NPC plans per simulated day. */
internal object WorldScheduler {
    private const val DAILY_NPC_BUDGET = 8

    fun expire(start: WorldState): WorldState {
        val expired = start.appointments.filter { it.endsHour != null && !it.active(start.hour) }
        val delegations = start.delegations.filter { it.endsHour <= start.hour }
        val contracts = start.contracts.filter { it.endsHour <= start.hour }
        if (expired.isEmpty() && delegations.isEmpty() && contracts.isEmpty()) return start
        var world = start.copy(
            appointments = start.appointments - expired.toSet(),
            delegations = start.delegations - delegations.toSet(),
            contracts = start.contracts - contracts.toSet(),
        )
        for (appointment in expired) {
            val position = world.positionsById.getValue(checkNotNull(appointment.positionId))
            world = world.recordEvent(
                EventKind.TERM_ENDED, appointment.id, position.name, "Die Amtszeit ist abgelaufen",
                setOf(appointment.personId), setOf(position.organizationId),
            )
        }
        for (contract in contracts) {
            world = world.recordEvent(
                EventKind.CONTRACT_ENDED, contract.id, contract.description, "Die Vertragsfrist ist abgelaufen",
                organizations = setOf(contract.principalId, contract.partnerId),
            )
        }
        return world
    }

    fun birthdays(start: WorldState, previousHour: Long): WorldState {
        var world = start
        val birthdays = start.people.filter {
            it.important && it.birthHour != null && GalacticCalendar.age(it, start.hour) != GalacticCalendar.age(it, previousHour)
        }
        for (person in birthdays) {
            world = world.recordEvent(
                EventKind.BIRTHDAY, person.id, "Kalender", "${person.name} wird ${GalacticCalendar.age(person, world.hour)} Jahre alt",
                setOf(person.id), systemId = person.locationId,
            )
        }
        return world
    }

    /** Troops with supplies on friendly ground train and rest. Without supplies nothing recovers. */
    private fun recover(world: WorldState): WorldState {
        if (world.groundFormations.none { it.readiness < 90 || it.morale < 85 }) return world
        return world.copy(groundFormations = world.groundFormations.map {
            if (it.supply < 50 || it.readiness >= 90 && it.morale >= 85 || it.embarkedFleetId != null || world.activeGroundOpFor(it.id) != null ||
                world.systemsById[it.systemId]?.controllerId != it.factionId) it
            else it.copy(readiness = maxOf(it.readiness, (it.readiness + 1).coerceAtMost(90)), morale = maxOf(it.morale, (it.morale + 1).coerceAtMost(85)))
        })
    }

    fun day(start: WorldState): WorldState {
        var world = RoutineDesk.day(TravelRules.wander(recover(CustodyDesk.day(start))))
        val day = world.hour / GalacticCalendar.DAY
        if (day == 1L) {
            for (fleet in world.fleets) {
                if (world.shipsByFleet[fleet.id].orEmpty().isEmpty()) continue
                world = world.recordEvent(
                    EventKind.READINESS, fleet.id, "Lagemeldung", "${fleet.name} meldet Einsatzbereitschaft",
                    organizations = setOfNotNull(fleet.organizationId), systemId = fleet.systemId,
                )
            }
        }
        if (GalacticCalendar.date(world.hour).day == 1) world = economy(world)
        world = LegacyDesk.day(StoryDesk.day(CareerDesk.day(WarDesk.day(Recovery.day(world)))))
        if (day < 5) return world

        val candidates = start.people.asSequence().filter { it.id != start.playerId }.partition { it.important }
        // Reserve up to 2 of the 8 daily slots for autonomous military commanders (CIS & allied) without exceeding 8/day.
        val militaryActors = if (world.commands.isNotEmpty()) emptyList() else listOfNotNull(
            world.peopleById[EntityId("person.cis-admiral")]?.id?.takeIf { it != start.playerId },
        )
        val militaryBudget = militaryActors.size.coerceAtMost(2)
        val societyImportantBudget = (4 - militaryBudget).coerceAtLeast(2)
        val societyBackgroundBudget = (DAILY_NPC_BUDGET - militaryBudget - societyImportantBudget).coerceAtLeast(2)

        for (id in militaryActors) {
            val command = militaryDecision(world, world.peopleById.getValue(id), day) ?: continue
            val result = Simulation.dispatch(world, command)
            if (result is OrderResult.Applied) world = result.world
        }

        // Important and background cohorts use separate quotas so a large roster cannot crowd out leaders.
        val scheduled = cohort(candidates.first.filterNot { it.id in militaryActors }, day, societyImportantBudget) +
            cohort(candidates.second, day, societyBackgroundBudget)
        for (id in scheduled) {
            val command = decision(world, world.peopleById.getValue(id), day) ?: continue
            val result = Simulation.dispatch(world, command)
            if (result is OrderResult.Applied) world = result.world
        }
        return world
    }

    private fun militaryDecision(world: WorldState, commander: Person, day: Long): Order? {
        // The account belongs to the player's command. Its officers wait for orders instead of spending it.
        if (commander.factionId == world.account.factionId && Finance.guarded(world)) return null
        val buildup = world.rules.funding == Funding.BUILDUP
        val commandId = commandId(day, commander.id)
        val myFleets = world.fleets.filter { it.factionId == commander.factionId && world.canCommand(commander.id, it) }
        val myYards = world.shipyards.filter { it.factionId == commander.factionId && world.canCommission(commander.id, it) }

        // 1. Repair damaged ships at friendly controlled shipyards
        for (fleet in myFleets) {
            if (fleet.voyage != null || world.inBattle(fleet)) continue
            val localYard = myYards.firstOrNull { it.systemId == fleet.systemId } ?: continue
            val damaged = world.shipsByFleet[fleet.id].orEmpty().firstOrNull { it.damage >= 15 && !world.inRepair(it) }
            if (damaged != null) {
                val order = Maintain(commandId, commander.id, damaged.id, localYard.id)
                if (NavalRules.service(world, order) is Quote.Available) return order
            }
        }

        // 2. Resupply low-supply ships & replenish under-strength crews/squadrons
        for (fleet in myFleets) {
            if (fleet.voyage != null || world.inBattle(fleet)) continue
            val lowSupply = world.shipsByFleet[fleet.id].orEmpty().firstOrNull { it.systems.supply < 60 && !world.inRepair(it) }
            if (lowSupply != null) {
                val order = Maintain(commandId, commander.id, lowSupply.id, null)
                if (NavalRules.service(world, order) is Quote.Available) return order
            }
            val lowCrew = world.shipsByFleet[fleet.id].orEmpty().firstOrNull { it.missingCrew > it.profile.crew / 5 && !world.inRepair(it) }
            if (lowCrew != null && NavalRules.crewQuote(world, commander.id, lowCrew.id) is Quote.Available) {
                return Order.ReplenishCrew(commandId, commander.id, lowCrew.id)
            }
        }
        val depletedSquadron = world.squadrons.firstOrNull { sq ->
            sq.factionId == commander.factionId && sq.strength < sq.maxStrength &&
                MilitaryRules.replenishSquadron(world, commander.id, sq.id) is Quote.Available
        }
        if (depletedSquadron != null) {
            return MilitaryOrder.ReplenishSquadron(commandId, commander.id, depletedSquadron.id)
        }

        // 3. Build CIS ships at controlled CIS shipyards using CIS's own account (capped at 6 total CIS ships for long-run balance)
        val factionShipCount = world.ships.count { world.fleet(it.fleetId).factionId == commander.factionId }
        val pendingBuilds = world.orders.count { world.yardsById[it.shipyardId]?.factionId == commander.factionId && it.repairOf == null && it.squadronClassId == null }
        if (factionShipCount + pendingBuilds < if (buildup) 8 else 6) {
            val yard = myYards.firstOrNull { world.ordersListByYard[it.id].orEmpty().size < it.slots }
            if (yard != null) {
                val preferredHull = if (day % 2L == 0L) EntityId("hull.munificent") else EntityId("hull.recusant")
                if (Rules.commission(world, commander.id, yard.id, preferredHull) is Quote.Available) {
                    return Order.Commission(commandId, commander.id, yard.id, preferredHull)
                }
            }
        }

        // 4. Build CIS squadrons when carrier or CIS base has capacity (capped at 4 CIS squadrons)
        val cisSquadrons = world.squadrons.count { it.factionId == commander.factionId }
        val pendingSq = world.orders.count { world.yardsById[it.shipyardId]?.factionId == commander.factionId && it.squadronClassId != null }
        if (cisSquadrons + pendingSq < 4) {
            val yard = myYards.firstOrNull { world.ordersListByYard[it.id].orEmpty().size < it.slots }
            if (yard != null) {
                val craftId = if (day % 2L == 0L) EntityId("craft.vulture") else EntityId("craft.hyena")
                if (MilitaryRules.buildSquadron(world, commander.id, yard.id, craftId) is Quote.Available) {
                    return MilitaryOrder.BuildSquadron(commandId, commander.id, yard.id, craftId)
                }
            }
        }

        // 5. Produce CIS droids at controlled Geonosis Foundry when garrison drops below target (capped at 12 elements)
        val foundry = world.facilities.firstOrNull {
            it.kind == FacilityKind.FOUNDRY && world.organizationsById[it.organizationId]?.factionId == commander.factionId &&
                world.canTrainAt(commander.id, it)
        }
        val homeGarrison = world.groundFormations.firstOrNull {
            !it.garrison && it.factionId == commander.factionId && it.systemId == foundry?.systemId && it.embarkedFleetId == null
        }
        if (foundry != null && homeGarrison != null) {
            val pendingTraining = world.trainingOrders.count { it.facilityId == foundry.id }
            if (homeGarrison.totalElements + pendingTraining < 12) {
                val unitId = if (day % 3L == 0L) EntityId("unit.b2") else EntityId("unit.b1")
                if (MilitaryRules.trainGroundUnit(world, commander.id, foundry.id, unitId, homeGarrison.id) is Quote.Available) {
                    return MilitaryOrder.TrainGroundUnit(commandId, commander.id, foundry.id, unitId, homeGarrison.id)
                }
            }
        }

        // 6. Withdraw severely battered CIS fleets back to nearest safe controlled CIS yard
        val homeYard = myYards.firstOrNull { world.system(it.systemId).controllerId == commander.factionId }?.systemId
        if (homeYard != null) {
            val battered = myFleets.firstOrNull { f ->
                f.voyage == null && !world.inBattle(f) && f.systemId != homeYard &&
                    world.shipsByFleet[f.id].orEmpty().let { s -> s.isNotEmpty() && s.map { it.readiness }.average() < 45 }
            }
            if (battered != null && Rules.flight(world, commander.id, battered.id, homeYard) is Quote.Available) {
                return MilitaryOrder.IssueMission(commandId, commander.id, battered.id, MissionKind.RETREAT, homeYard)
            }
        }

        // 7. Under the build-up rules the front does not stay empty after the first victory. One ship at a time closes another orbit.
        if (buildup && day % 3L == 0L) raid(world, commander, myFleets, commandId)?.let { return it }

        return null
    }

    internal fun raid(world: WorldState, commander: Person, fleets: List<Fleet>, command: EntityId): Order? {
        val out = fleets.count { f -> (f.voyage != null || myHome(world, f) == null) && world.shipsByFleet[f.id].orEmpty().isNotEmpty() }
        if (out >= 3) return null
        val base = fleets.firstOrNull { it.voyage == null && !world.inBattle(it) && myHome(world, it) != null && world.shipsByFleet[it.id].orEmpty().size >= 3 } ?: return null
        val ship = world.shipsByFleet.getValue(base.id).filter { it.readiness >= 70 && !world.inRepair(it) }.minByOrNull { it.profile.strength } ?: return null
        val taken = world.fleets.flatMap { listOfNotNull(it.systemId.takeIf { _ -> it.voyage == null }, it.voyage?.legs?.last()) }.toSet()
        val enemy = world.systems.filter { MilitaryRules.isHostileFaction(world, commander.factionId, it.controllerId) }.map { it.id }.toSet()
        // Orbits next to the enemy first, then the ones that take the least time.
        return world.systems.filter { it.controllerId == commander.factionId && it.id !in taken && world.shipyards.none { y -> y.systemId == it.id } }
            .mapNotNull { target -> (Rules.flight(world, commander.id, base.id, target.id, ship.id) as? Quote.Available)?.let { target to it.value.hours } }
            .minByOrNull { (target, hours) -> hours + if (world.routesBySystem[target.id].orEmpty().any { it.from in enemy || it.to in enemy }) 0 else 1_000 }
            ?.let { (target, _) -> Order.Move(command, commander.id, base.id, target.id, ship.id) }
    }

    private fun myHome(world: WorldState, fleet: Fleet) = world.shipyards.firstOrNull { it.factionId == fleet.factionId && it.systemId == fleet.systemId }

    private fun cohort(people: List<Person>, day: Long, budget: Int): List<EntityId> {
        if (people.isEmpty()) return emptyList()
        val slots = (people.size + budget - 1) / budget
        val first = (day % slots).toInt() * budget
        return people.drop(first).take(budget).map { it.id }
    }

    fun commandId(day: Long, actor: EntityId): EntityId {
        val token = java.util.UUID.nameUUIDFromBytes(actor.value.encodeToByteArray())
        return EntityId("cmd.ai-$day-$token")
    }

    private fun decision(world: WorldState, npc: Person, day: Long): SocietyOrder? {
        val commandId = commandId(day, npc.id)
        val memberships = world.membershipsByPerson[npc.id].orEmpty().map { it.organizationId }.toSet()
        val goals = npc.goals.associate { it.kind to it.weight }
        val vacancies = world.positions.filter { it.id !in world.appointmentsByPosition }
        val authorized = vacancies.filter { world.hasMandate(npc.id, it.organizationId, Permission.APPOINT) }
        val appointment = world.applications.asSequence().mapNotNull { bid ->
            val position = authorized.find { it.id == bid.positionId } ?: return@mapNotNull null
            val candidate = world.peopleById.getValue(bid.personId)
            if (candidate.id == npc.id || CareerRules.qualifications(world, candidate, position) != null) return@mapNotNull null
            if (position.exclusive && world.appointmentsByPerson[candidate.id].orEmpty().any {
                it.active(world.hour) && world.positionsById[it.positionId]?.exclusive == true
            }) return@mapNotNull null
            val trust = world.relationshipsByPerson[npc.id].orEmpty().find { it.to == candidate.id }?.trust ?: 0
            Triple(bid, position, candidate.skills[Skill.LEADERSHIP] + candidate.skills[Skill.ADMINISTRATION] + trust / 3)
        }.maxByOrNull { it.third }
        val target = vacancies.firstOrNull { position ->
            position.organizationId in memberships && CareerRules.qualifications(world, npc, position) == null &&
                world.applications.none { it.personId == npc.id && it.positionId == position.id } &&
                (!position.exclusive || world.appointmentsByPerson[npc.id].orEmpty().none {
                    it.active(world.hour) && world.positionsById[it.positionId]?.exclusive == true
                })
        }
        val relation = world.relationshipsByPerson[npc.id].orEmpty().filter {
            it.to != world.playerId && world.hour >= it.cooldownUntil
        }.minByOrNull { it.lastInteractionHour ?: 0L }
        val colleague = relation?.to ?: world.memberships.firstOrNull {
            it.organizationId in memberships && it.personId != npc.id && it.personId != world.playerId &&
                world.relationshipsByPerson[npc.id].orEmpty().none { existing -> existing.to == it.personId }
        }?.personId

        val options = buildList<Pair<Int, SocietyOrder>> {
            if (appointment != null) {
                add(200 to SocietyOrder.Appoint(commandId, npc.id, appointment.first.personId, appointment.second.id))
            }
            if (target != null) {
                val utility = 30 + (goals[GoalKind.ADVANCE] ?: 0) + npc.personality.ambition / 2 - npc.condition.stress / 3
                add(utility to SocietyOrder.Apply(commandId, npc.id, target.id))
            }
            if (colleague != null && npc.important) {
                val utility = (goals[GoalKind.CONNECTION] ?: 0) + npc.personality.empathy / 2 - (relation?.rivalry ?: 0)
                add(utility to SocietyOrder.Interact(commandId, npc.id, colleague, if (relation == null) Interaction.CONTACT else Interaction.TALK))
            }
            if (npc.condition.stress >= 65 && PersonalQuarters.restBlock(world, npc.id) == null) {
                add(PersonalityEngine.restUtility(npc) to SocietyOrder.Rest(commandId, npc.id))
            }
            if (npc.lastTrainingHour?.let { world.hour - it < 24 } != true && npc.condition.health >= 40) {
                val plan = world.mentorRelationships.firstOrNull {
                    it.studentId == npc.id && it.status in setOf(MentorStatus.ACTIVE, MentorStatus.COMPLETED)
                }
                val needed = plan?.plan?.filter { npc.skills[it.focus.skill] < it.targetSkill }
                    ?.maxByOrNull { it.targetSkill - npc.skills[it.focus.skill] }?.focus?.skill
                val skill = needed ?: listOf(Skill.LEADERSHIP, Skill.ADMINISTRATION, Skill.DIPLOMACY, Skill.DISCIPLINE)
                    .minBy { npc.skills[it] }
                val utility = (goals[GoalKind.TRAIN] ?: 0) + (100 - npc.skills[skill]) / 3 + npc.condition.stress / 3
                // Give sustained training a chance to produce applicants among background officers.
                add(utility to SocietyOrder.Train(commandId, npc.id, skill))
            }
        }
        return options.maxByOrNull { it.first }?.second
    }

    private fun economy(start: WorldState): WorldState {
        val shortages = mutableListOf<StarSystem>()
        val recovered = mutableListOf<StarSystem>()
        val systems = start.systems.map { system ->
            val old = system.economy ?: return@map system
            val yield = Recovery.yield(system)
            val available = old.stock + if (yield == 100) old.output else Resources(old.output.credits * yield / 100, old.output.alloy * yield / 100, old.output.fuel * yield / 100)
            val shortage = !available.covers(old.demand)
            val delta = available - old.demand
            val stock = Resources(delta.credits.coerceIn(0, 10_000), delta.alloy.coerceIn(0, 10_000), delta.fuel.coerceIn(0, 10_000))
            if (shortage && !old.shortage) shortages += system
            if (!shortage && old.shortage) recovered += system
            system.copy(economy = old.copy(stock = stock, shortage = shortage))
        }
        var world = start.copy(systems = systems)
        for (system in shortages + recovered) {
            world = world.recordEvent(
                EventKind.SHORTAGE, system.id, "Monatliche Bestandsprüfung",
                if (system in shortages) "${system.name} meldet Materialmangel" else "${system.name} meldet gesicherte Versorgung",
                systemId = system.id,
            )
        }
        return world
    }
}

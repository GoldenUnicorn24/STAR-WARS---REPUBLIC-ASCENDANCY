package ascendancy.simulation

import ascendancy.model.*
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * V0.3 C3 & C4 Orders, Quotes, Deterministic Space Combat Engine, and Ground Operations Engine.
 * All simulation logic is pure JVM, deterministic by seed + entity ID + phase, with zero Android dependencies.
 */
sealed interface MilitaryOrder : Order {
    // C3: Squadrons & Hangars
    data class BuildSquadron(
        override val id: EntityId,
        override val actor: EntityId,
        val shipyardId: EntityId,
        val craftId: EntityId,
    ) : MilitaryOrder

    data class AssignSquadron(
        override val id: EntityId,
        override val actor: EntityId,
        val squadronId: EntityId,
        val carrierShipId: EntityId?,
    ) : MilitaryOrder

    data class ReplenishSquadron(
        override val id: EntityId,
        override val actor: EntityId,
        val squadronId: EntityId,
    ) : MilitaryOrder

    // C3: Strategic Fleet Orders & Space Combat
    data class IssueMission(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
        val kind: MissionKind,
        val targetSystemId: EntityId,
        val targetFleetId: EntityId? = null,
    ) : MilitaryOrder

    data class CancelMission(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
    ) : MilitaryOrder

    data class BattleDirective(
        override val id: EntityId,
        override val actor: EntityId,
        val battleId: EntityId,
        val directive: TacticalDirective,
    ) : MilitaryOrder

    // C4: GAR & CIS Ground Forces, Training & Ground Operations
    data class TrainGroundUnit(
        override val id: EntityId,
        override val actor: EntityId,
        val facilityId: EntityId,
        val unitTypeId: EntityId,
        val targetFormationId: EntityId,
    ) : MilitaryOrder

    /** Sets up the garrison of a world of the own area. The soldiers are trained afterwards like all others. */
    data class RaiseGarrison(override val id: EntityId, override val actor: EntityId, val systemId: EntityId) : MilitaryOrder

    data class EmbarkFormation(
        override val id: EntityId,
        override val actor: EntityId,
        val formationId: EntityId,
        val fleetId: EntityId,
    ) : MilitaryOrder

    data class DisembarkFormation(
        override val id: EntityId,
        override val actor: EntityId,
        val formationId: EntityId,
    ) : MilitaryOrder

    data class StartGroundOp(
        override val id: EntityId,
        override val actor: EntityId,
        val formationId: EntityId,
        val targetSystemId: EntityId,
        val goal: GroundGoal = GroundGoal.SEIZE,
        /** More formations of the same side that land together. */
        val others: Set<EntityId> = emptySet(),
    ) : MilitaryOrder

    /** Restocks and refits a formation that stands on friendly ground. Paid from the military account. */
    data class RefitFormation(
        override val id: EntityId,
        override val actor: EntityId,
        val formationId: EntityId,
    ) : MilitaryOrder

    data class GroundDirective(
        override val id: EntityId,
        override val actor: EntityId,
        val operationId: EntityId,
        val directive: TacticalDirective,
    ) : MilitaryOrder
}

object MilitaryRules {
    internal fun exceeds(
        world: WorldState, actor: EntityId, permission: Permission, organization: EntityId?, site: EntityId, cost: Resources,
    ) = world.orderLimit(actor, permission, organization, site)?.let { cost.credits > it } == true

    fun buildSquadron(world: WorldState, actor: EntityId, yardId: EntityId, craftId: EntityId): Quote<BuildPlan> {
        val yard = world.yardsById[yardId] ?: return Quote.Blocked(Rejection.INVALID)
        val spec = SquadronCatalog.specs[craftId] ?: return Quote.Blocked(Rejection.INVALID)
        val account = world.accountForFaction(yard.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommission(actor, yard) || world.system(yard.systemId).controllerId != yard.factionId) {
            return Quote.Blocked(Rejection.AUTHORITY)
        }
        val yardAllegiance = world.factions.firstOrNull { it.id == yard.factionId }?.allegiance
        if (world.rules.mode != GameMode.CREATIVE && yardAllegiance != spec.allegiance) {
            return Quote.Blocked(Rejection.AUTHORITY)
        }
        if (!SquadronCatalog.available(world, yard, spec)) return Quote.Blocked(Rejection.ERA_LOCKED)
        val yardOrders = world.ordersListByYard[yardId].orEmpty()
        if (yardOrders.size >= yard.maxQueue) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        val queued = yardOrders.count { it.status == OrderStatus.ACTIVE } >= yard.slots
        val free = world.rules.unlimitedResources && yard.factionId == world.account.factionId
        if (!free && !account.balance.covers(spec.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        if (!free && exceeds(world, actor, Permission.COMMISSION_SHIP, yard.organizationId, yard.id, spec.cost)) return Quote.Blocked(Rejection.MANDATE_LIMIT)
        return Quote.Available(BuildPlan(if (free) Resources(0, 0, 0) else spec.cost, spec.buildHours, queued))
    }

    fun assignSquadron(world: WorldState, actor: EntityId, squadronId: EntityId, carrierShipId: EntityId?): Rejection? {
        val squadron = world.squadronsById[squadronId] ?: return Rejection.INVALID
        if (squadron.carrierShipId == carrierShipId) return Rejection.INVALID
        val currentCarrier = squadron.carrierShipId?.let { cid -> world.ships.singleOrNull { it.id == cid } }
        val currentFleet = currentCarrier?.let { world.fleet(it.fleetId) }
        if (currentFleet != null) {
            if (!world.canCommand(actor, currentFleet)) return Rejection.AUTHORITY
            if (world.inBattle(currentFleet)) return Rejection.IN_BATTLE
            if (currentFleet.voyage != null) return Rejection.IN_TRANSIT
            if (world.inRepair(currentCarrier)) return Rejection.YARD_OCCUPIED
        } else {
            // A base reserve belongs to the place it is stationed at, not to every post of the faction.
            val authorized = world.shipyards.any {
                it.factionId == squadron.factionId && it.systemId == squadron.systemId && world.canCommission(actor, it)
            } || world.fleets.any {
                it.factionId == squadron.factionId && it.systemId == squadron.systemId && it.voyage == null && world.canCommand(actor, it)
            }
            if (!authorized) return Rejection.AUTHORITY
        }
        if (carrierShipId == null) return null
        val targetShip = world.ships.singleOrNull { it.id == carrierShipId } ?: return Rejection.INVALID
        val targetFleet = world.fleet(targetShip.fleetId)
        if (targetFleet.factionId != squadron.factionId || !world.canCommand(actor, targetFleet)) return Rejection.AUTHORITY
        if (world.inBattle(targetFleet)) return Rejection.IN_BATTLE
        if (targetFleet.voyage != null) return Rejection.IN_TRANSIT
        if (world.inRepair(targetShip)) return Rejection.YARD_OCCUPIED
        if (targetFleet.systemId != squadron.systemId) return Rejection.NOT_PRESENT
        if (!targetShip.canOperateHangar) return Rejection.SYSTEM_DAMAGED
        if (targetShip.profile.hangar <= 0) return Rejection.HANGAR_FULL
        val used = world.usedHangarSlots(targetShip.id) - if (squadron.carrierShipId == targetShip.id) squadron.spec.hangarSlots else 0
        if (used + squadron.spec.hangarSlots > targetShip.profile.hangar) return Rejection.HANGAR_FULL
        return null
    }

    /** The yard whose depot serves the squadron where it stands now. */
    fun depot(world: WorldState, squadron: AirGroup): Shipyard? =
        world.shipyards.firstOrNull { it.systemId == squadron.systemId && it.factionId == squadron.factionId && world.system(it.systemId).controllerId == it.factionId }

    /** Craft that neither stand in the depot nor are already on order there. */
    internal fun wanting(world: WorldState, squadron: AirGroup, yard: Shipyard) = (squadron.missing - (yard.spares[squadron.craftId] ?: 0)).coerceAtLeast(0)

    /** Destroyed craft are taken from the depot of a yard or built there. Until then their places stay empty. */
    fun replenishSquadron(world: WorldState, actor: EntityId, squadronId: EntityId): Quote<BuildPlan> {
        val squadron = world.squadronsById[squadronId] ?: return Quote.Blocked(Rejection.INVALID)
        if (squadron.missing <= 0) return Quote.Blocked(Rejection.INVALID)
        val carrier = squadron.carrierShipId?.let { cid -> world.ships.singleOrNull { it.id == cid } }
        val fleet = carrier?.let { world.fleet(it.fleetId) }
        if (fleet != null) {
            if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
            if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
            if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
            if (world.inRepair(carrier)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        } else {
            val authorized = world.shipyards.any {
                it.factionId == squadron.factionId && it.systemId == squadron.systemId && world.canCommission(actor, it)
            }
            if (!authorized) return Quote.Blocked(Rejection.AUTHORITY)
        }
        val sysController = world.system(squadron.systemId).controllerId
        if (isHostileFaction(world, squadron.factionId, sysController)) {
            return Quote.Blocked(Rejection.ORBIT_CONTESTED)
        }
        val yard = depot(world, squadron) ?: return Quote.Blocked(Rejection.NOT_PRESENT)
        val missing = wanting(world, squadron, yard)
        if (missing == 0) return Quote.Available(BuildPlan(Resources(0, 0, 0), 0))
        // Replacements already on order serve everybody at this yard.
        val ordered = world.ordersListByYard[yard.id].orEmpty().filter { it.squadronClassId == squadron.craftId }.sumOf { it.spares }
        val wanted = world.squadrons.filter { it.craftId == squadron.craftId && it.systemId == squadron.systemId && it.factionId == squadron.factionId }.sumOf { it.missing }
        if (ordered >= wanted) return Quote.Blocked(Rejection.COMMITTED)
        val orders = world.ordersListByYard[yard.id].orEmpty()
        if (orders.size >= yard.maxQueue) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        val account = world.accountForFaction(squadron.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        val spec = squadron.spec
        val free = world.rules.unlimitedResources && squadron.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else spareCost(spec, missing)
        if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(BuildPlan(cost, spareHours(spec, missing), orders.count { it.status == OrderStatus.ACTIVE } >= yard.slots))
    }

    /** Cost and time of single craft are their share of a whole squadron. */
    fun spareCost(spec: SquadronSpec, count: Int) = Resources((spec.cost.credits * count + spec.maxStrength - 1) / spec.maxStrength, (spec.cost.alloy * count + spec.maxStrength - 1) / spec.maxStrength, 0)
    fun spareHours(spec: SquadronSpec, count: Int) = ((spec.buildHours * count + spec.maxStrength - 1) / spec.maxStrength).coerceAtLeast(1)

    fun issueMission(
        world: WorldState,
        actor: EntityId,
        fleetId: EntityId,
        kind: MissionKind,
        targetSystemId: EntityId,
    ): Quote<FlightPlan?> {
        val fleet = world.fleetsById[fleetId] ?: return Quote.Blocked(Rejection.INVALID)
        val ships = world.shipsByFleet[fleetId].orEmpty()
        if (ships.isEmpty()) return Quote.Blocked(Rejection.INVALID)
        if (kind !in setOf(MissionKind.RETREAT, MissionKind.TRANSPORT, MissionKind.RESUPPLY) && ships.none { it.combatant }) return Quote.Blocked(Rejection.SUPPORT_ONLY)
        if (targetSystemId !in world.systemsById) return Quote.Blocked(Rejection.INVALID)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (ships.any(world::inRepair)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        if (fleet.systemId == targetSystemId) {
            // Stationary mission at current system (PATROL, DEFEND, BLOCKADE, RESUPPLY)
            return Quote.Available(null)
        }
        val offensive = kind in setOf(MissionKind.ATTACK, MissionKind.BLOCKADE, MissionKind.INTERCEPT)
        return when (val quote = Rules.flight(world, actor, fleetId, targetSystemId, null, allowHostileDestination = offensive)) {
            is Quote.Available -> Quote.Available(quote.value)
            is Quote.Blocked -> quote
        }
    }

    fun trainGroundUnit(
        world: WorldState,
        actor: EntityId,
        facilityId: EntityId,
        unitTypeId: EntityId,
        targetFormationId: EntityId,
    ): Quote<BuildPlan> {
        val facility = world.facilitiesById[facilityId] ?: return Quote.Blocked(Rejection.INVALID)
        if (facility.kind !in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY)) return Quote.Blocked(Rejection.INVALID)
        val spec = GroundUnitCatalog.specs[unitTypeId] ?: return Quote.Blocked(Rejection.INVALID)
        val formation = world.formationsById[targetFormationId] ?: return Quote.Blocked(Rejection.INVALID)
        val org = world.organizationsById[facility.organizationId] ?: return Quote.Blocked(Rejection.INVALID)
        if (formation.factionId != org.factionId) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.activeGroundOpFor(formation.id) != null) return Quote.Blocked(Rejection.IN_BATTLE)
        if (!world.canTrainAt(actor, facility) || !world.canCommandGround(actor, formation)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.system(facility.systemId).controllerId != org.factionId) return Quote.Blocked(Rejection.AUTHORITY)
        // Clones ONLY at Academy (Kamino); Droids ONLY at Foundry (Geonosis), except explicit Creative sandbox!
        if (world.rules.mode != GameMode.CREATIVE) {
            if (facility.kind == FacilityKind.ACADEMY && spec.allegiance != Allegiance.REPUBLIC) return Quote.Blocked(Rejection.AUTHORITY)
            if (facility.kind == FacilityKind.FOUNDRY && spec.allegiance != Allegiance.SEPARATIST) return Quote.Blocked(Rejection.AUTHORITY)
        }
        if (!GroundUnitCatalog.available(world, facility, spec)) return Quote.Blocked(Rejection.ERA_LOCKED)
        val facilityOrders = world.trainingOrders.filter { it.facilityId == facility.id }
        if (facilityOrders.size >= facility.slots + 2) return Quote.Blocked(Rejection.FACILITY_OCCUPIED)
        val queued = facilityOrders.count { it.status == OrderStatus.ACTIVE } >= facility.slots
        val account = world.accountForFaction(org.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        val free = world.rules.unlimitedResources && org.factionId == world.account.factionId
        if (!free && !account.balance.covers(spec.cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        if (!free && exceeds(world, actor, Permission.TRAIN_TROOPS, facility.organizationId, facility.id, spec.cost)) return Quote.Blocked(Rejection.MANDATE_LIMIT)
        // The new unit travels from the academy to its formation. It does not appear there on graduation day.
        val transfer = if (formation.systemId == facility.systemId) 0 else
            Rules.shortestPath(world, org.factionId, facility.systemId, formation.systemId)?.hours ?: return Quote.Blocked(Rejection.NO_ROUTE)
        return Quote.Available(BuildPlan(if (free) Resources(0, 0, 0) else spec.cost, spec.trainingHours + transfer, queued))
    }

    fun raiseGarrison(world: WorldState, actor: EntityId, systemId: EntityId): Rejection? {
        val system = world.systemsById[systemId] ?: return Rejection.INVALID
        val shell = Defence.shell(world, system, EntityId("garrison.preview")) ?: return Rejection.AUTHORITY
        return when {
            system.controllerId != world.peopleById[actor]?.factionId || !world.canCommandGround(actor, shell) -> Rejection.AUTHORITY
            Defence.wanted(world, system) == 0 -> Rejection.INVALID
            Defence.of(world, systemId) != null -> Rejection.ALREADY_EXISTS
            systemId in world.blockades || world.groundOperations.any { it.systemId == systemId } -> Rejection.ORBIT_CONTESTED
            else -> null
        }
    }

    fun embarkFormation(world: WorldState, actor: EntityId, formationId: EntityId, fleetId: EntityId): Rejection? {
        val formation = world.formationsById[formationId] ?: return Rejection.INVALID
        val fleet = world.fleetsById[fleetId] ?: return Rejection.INVALID
        if (formation.garrison) return Rejection.GARRISON
        if (formation.factionId != fleet.factionId) return Rejection.AUTHORITY
        // Both sides have to agree: a fleet captain alone cannot take troops along, nor troops seize a fleet.
        if (!world.canCommand(actor, fleet) || !world.canCommandGround(actor, formation)) return Rejection.AUTHORITY
        if (world.activeGroundOpFor(formation.id) != null || world.inBattle(fleet)) return Rejection.IN_BATTLE
        if (fleet.voyage != null) return Rejection.IN_TRANSIT
        if (formation.embarkedFleetId != null) return Rejection.ALREADY_EXISTS
        if (formation.systemId != fleet.systemId) return Rejection.NOT_PRESENT
        val alreadyEmbarkedWeight = world.groundFormations
            .filter { it.embarkedFleetId == fleet.id }
            .sumOf { it.transportWeight }
        if (alreadyEmbarkedWeight + formation.transportWeight > world.fleetTroopCapacity(fleet.id)) {
            return Rejection.TRANSPORT_REQUIRED
        }
        if (formation.needsHeavyLift && !world.fleetHasHeavyLift(fleet.id)) {
            return Rejection.TRANSPORT_REQUIRED
        }
        return null
    }

    fun disembarkFormation(world: WorldState, actor: EntityId, formationId: EntityId): Rejection? {
        val formation = world.formationsById[formationId] ?: return Rejection.INVALID
        val fleetId = formation.embarkedFleetId ?: return Rejection.INVALID
        val fleet = world.fleetsById[fleetId] ?: return Rejection.INVALID
        if (!world.canCommand(actor, fleet) && !world.canCommandGround(actor, formation)) return Rejection.AUTHORITY
        if (fleet.voyage != null) return Rejection.IN_TRANSIT
        if (world.inBattle(fleet)) return Rejection.IN_BATTLE
        if (world.system(fleet.systemId).controllerId != formation.factionId) return Rejection.ORBIT_CONTESTED
        return null
    }

    fun refitFormation(world: WorldState, actor: EntityId, formationId: EntityId): Quote<Resources> {
        val formation = world.formationsById[formationId] ?: return Quote.Blocked(Rejection.INVALID)
        if (!world.canCommandGround(actor, formation)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.activeGroundOpFor(formation.id) != null) return Quote.Blocked(Rejection.IN_BATTLE)
        if (formation.embarkedFleetId?.let { world.fleetsById[it]?.voyage } != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.system(formation.systemId).controllerId != formation.factionId) return Quote.Blocked(Rejection.ORBIT_CONTESTED)
        val missing = 100L - formation.supply
        val broken = formation.damaged.entries.sumOf { (type, count) -> (GroundUnitCatalog.specs[type]?.cost?.credits ?: 0L) * count * 3 / 10 }
        if (missing == 0L && formation.wounded == 0 && broken == 0L) return Quote.Blocked(Rejection.INVALID)
        val account = world.accountForFaction(formation.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        val free = world.rules.unlimitedResources && formation.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else Resources(missing * 6 + formation.wounded * 2L + broken, missing / 5 + broken / 40, 0)
        return if (!account.balance.covers(cost)) Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES) else Quote.Available(cost)
    }

    fun startGroundOp(world: WorldState, actor: EntityId, formationId: EntityId, targetSystemId: EntityId, goal: GroundGoal = GroundGoal.SEIZE, others: Set<EntityId> = emptySet()): Rejection? {
        val lead = world.formationsById[formationId] ?: return Rejection.INVALID
        val system = world.systemsById[targetSystemId] ?: return Rejection.INVALID
        if (formationId in others) return Rejection.INVALID
        val group = listOf(lead) + others.map { world.formationsById[it] ?: return Rejection.INVALID }
        if (group.any { it.totalElements <= 0 || it.factionId != lead.factionId }) return Rejection.INVALID
        for (formation in group) {
            if (!world.canCommandGround(actor, formation)) return Rejection.AUTHORITY
            if (world.activeGroundOpFor(formation.id) != null) return Rejection.IN_BATTLE
        }
        if (system.controllerId == lead.factionId) return Rejection.ALREADY_THERE
        if (goal == GroundGoal.LIBERATE && system.ownerId != lead.factionId) return Rejection.INVALID
        if (goal == GroundGoal.RESCUE && Custody.heldAt(world, targetSystemId, lead.factionId).isEmpty()) return Rejection.INVALID
        // Landing requires embarked transport at target system OR already present locally.
        for (formation in group) {
            val fleet = formation.embarkedFleetId?.let { world.fleetsById[it] }
            if (fleet != null) {
                if (goal == GroundGoal.EVACUATE) return Rejection.INVALID
                if (fleet.voyage != null) return Rejection.IN_TRANSIT
                if (fleet.systemId != targetSystemId) return Rejection.NOT_PRESENT
                if (world.inBattle(fleet)) return Rejection.IN_BATTLE
                if (world.fleetTroopCapacity(fleet.id) < world.groundFormations.filter { it.embarkedFleetId == fleet.id }.sumOf { it.transportWeight }) return Rejection.TRANSPORT_REQUIRED
                if (formation.needsHeavyLift && !world.fleetHasHeavyLift(fleet.id)) return Rejection.TRANSPORT_REQUIRED
            } else if (formation.systemId != targetSystemId) {
                return Rejection.TRANSPORT_REQUIRED
            }
        }
        // Hostile combat fleets stationary in orbit block unopposed landing!
        val hostileFleetsInOrbit = world.fleets.any { other ->
            other.systemId == targetSystemId && other.voyage == null &&
                other.factionId != lead.factionId &&
                isHostileFaction(world, lead.factionId, other.factionId) &&
                world.shipsByFleet[other.id].orEmpty().isNotEmpty()
        }
        if (hostileFleetsInOrbit) return Rejection.ORBIT_CONTESTED
        if (goal == GroundGoal.EVACUATE) {
            // Somebody has to wait in orbit with enough room for them.
            val room = world.fleets.filter { it.factionId == lead.factionId && it.systemId == targetSystemId && it.voyage == null && !world.inBattle(it) }
                .maxOfOrNull { f -> world.fleetTroopCapacity(f.id) - world.groundFormations.filter { it.embarkedFleetId == f.id }.sumOf { it.transportWeight } } ?: 0
            if (room < group.sumOf { it.transportWeight } || group.any { it.needsHeavyLift } && world.fleets.none { it.factionId == lead.factionId && it.systemId == targetSystemId && it.voyage == null && world.fleetHasHeavyLift(it.id) }) return Rejection.TRANSPORT_REQUIRED
        }
        if (world.groundOperations.any { it.systemId == targetSystemId }) return Rejection.IN_BATTLE
        return null
    }

    fun isHostileFaction(world: WorldState, a: EntityId, b: EntityId): Boolean {
        if (a == b) return false
        val fa = world.factions.firstOrNull { it.id == a }?.allegiance ?: return false
        val fb = world.factions.firstOrNull { it.id == b }?.allegiance ?: return false
        return (fa == Allegiance.REPUBLIC && fb == Allegiance.SEPARATIST) ||
            (fa == Allegiance.SEPARATIST && fb == Allegiance.REPUBLIC)
    }
}

/** Deterministic multi-phase space combat calculator and forecast range estimator. */
object CombatEngine {
    const val PHASE_HOURS = 4L

    fun leadership(person: Person) = 100 + (person.skills[Skill.TACTICS] - 45) / 3 + (person.skills[Skill.LEADERSHIP] - 45) / 4

    fun commandBonus(world: WorldState, fleet: Fleet): Int =
        world.positions.singleOrNull { it.organizationId == fleet.organizationId && it.kind == PositionKind.LEAD }
            ?.let { world.appointmentsByPosition[it.id]?.personId }?.let { world.peopleById[it] }?.let(::leadership) ?: 100

    fun fleetPower(world: WorldState, fleetIds: Set<EntityId>): Int {
        var total = 0
        for (fleetId in fleetIds) {
            val fleet = world.fleetsById[fleetId] ?: continue
            val ships = world.warships(fleetId)
            val cmdBonus = commandBonus(world, fleet)
            for (ship in ships) {
                val p = ship.profile
                val sysFactor = (ship.condition + ship.systems.weapons + ship.systems.shields + minOf(ship.systems.ammo, 100)) / 4
                val crewFactor = (100 * ship.systems.crew / p.crew.coerceAtLeast(1)).coerceIn(25, 100)
                val shipStrength = (p.strength * sysFactor * crewFactor) / 10_000
                total += (shipStrength * cmdBonus) / 100
            }
            for (sq in world.fleetSquadrons(fleetId)) {
                if (!sq.canSortie) continue
                val ratio = (100 * sq.flyable) / sq.maxStrength.coerceAtLeast(1)
                total += ((sq.spec.attack + sq.spec.defense) * ratio * sq.readiness) / 20_000
            }
        }
        return total.coerceAtLeast(1)
    }

    /** Pre-battle prognosis as an honest uncertainty band — NEVER a guaranteed 100% outcome. */
    fun forecast(
        world: WorldState,
        attackerFleetIds: Set<EntityId>,
        defenderFleetIds: Set<EntityId>,
        systemId: EntityId,
    ): CombatForecast {
        val atk = fleetPower(world, attackerFleetIds)
        val def = fleetPower(world, defenderFleetIds)
        val center = ((atk.toDouble() / (atk + def).toDouble()) * 100.0).roundToInt().coerceIn(8, 92)
        val spread = world.rules.difficulty.spread
        val minPct = (center - spread).coerceIn(5, 85)
        val maxPct = (center + spread).coerceIn(15, 95)
        val factors = buildList {
            val atkSq = attackerFleetIds.sumOf { world.fleetSquadrons(it).filter { sq -> sq.canSortie }.sumOf { sq -> sq.flyable } }
            val defSq = defenderFleetIds.sumOf { world.fleetSquadrons(it).filter { sq -> sq.canSortie }.sumOf { sq -> sq.flyable } }
            add("Kampfkraft ${atk} vs. ${def}")
            if (atkSq > 0 || defSq > 0) add("Staffeln $atkSq vs. $defSq Maschinen")
            val sys = world.systemsById[systemId]
            if (sys != null) add("Schauplatz ${sys.name} · Prognose mit Gefechtsstreuung")
        }
        return CombatForecast(minPct, maxPct, atk, def, factors)
    }

    fun stepBattle(world: WorldState, battle: SpaceBattle, nextId: (String) -> EntityId): Triple<WorldState, BattleReport?, List<String>> {
        val atkShips = world.ships.filter { it.fleetId in battle.attackerFleetIds && it.combatant }
        val defShips = world.ships.filter { it.fleetId in battle.defenderFleetIds && it.combatant }
        val rng = Random(world.seed xor battle.id.value.hashCode().toLong() xor (battle.phase.ordinal * 7919L) xor battle.nextPhaseHour)

        val atkPower = fleetPower(world, battle.attackerFleetIds)
        val defPower = fleetPower(world, battle.defenderFleetIds)
        val atkMult = when (battle.attackerDirective) {
            TacticalDirective.PRESS -> 120
            TacticalDirective.HOLD -> 100
            TacticalDirective.WITHDRAW -> 65
        }
        val defMult = when (battle.defenderDirective) {
            TacticalDirective.PRESS -> 120
            TacticalDirective.HOLD -> 100
            TacticalDirective.WITHDRAW -> 65
        }
        val atkRoll = 85 + rng.nextInt(31) // 85..115%
        val defRoll = 85 + rng.nextInt(31)
        val effAtk = (atkPower * atkMult * atkRoll) / 10_000
        val effDef = (defPower * defMult * defRoll) / 10_000

        val destroyedNames = mutableListOf<String>()
        val damagedNames = mutableListOf<String>()
        val destroyedIds = mutableSetOf<EntityId>()
        var sqLosses = 0

        // Damage follows the ratio of the two sides. Before 0.3.4 any fleet power ran into the upper bound,
        // so a single frigate wiped out a task force three times its strength.
        fun applyDamage(targets: List<Ship>, incomingPower: Int, ownPower: Int): List<Ship> {
            if (targets.isEmpty()) return emptyList()
            val perShip = (incomingPower * 30 / ownPower.coerceAtLeast(1)).coerceIn(5, 58)
            return targets.mapNotNull { ship ->
                val variance = perShip + rng.nextInt(-4, 7)
                val shieldHit = (variance * 11 / 10).coerceAtLeast(4)
                val newShields = (ship.systems.shields - shieldHit).coerceAtLeast(0)
                val bleed = if (newShields == 0) (variance * 7 / 10).coerceAtLeast(5) else (variance / 3).coerceAtLeast(2)
                val newHull = (ship.condition - bleed).coerceAtLeast(0)
                if (newHull <= 0) {
                    destroyedIds += ship.id
                    destroyedNames += ship.name
                    null
                } else {
                    if (bleed >= 6) damagedNames += ship.name
                    val crewLoss = (ship.profile.crew * bleed / 260).coerceAtMost(ship.systems.crew / 3)
                    ship.copy(
                        condition = newHull,
                        systems = ship.systems.copy(
                            shields = newShields,
                            weapons = (ship.systems.weapons - bleed / 2).coerceAtLeast(10),
                            engines = (ship.systems.engines - bleed / 3).coerceAtLeast(10),
                            hyperdrive = (ship.systems.hyperdrive - bleed / 4).coerceAtLeast(15),
                            sensors = (ship.systems.sensors - bleed / 3).coerceAtLeast(15),
                            hangar = ship.systems.hangar?.let { (it - bleed / 3).coerceAtLeast(10) },
                            crew = (ship.systems.crew - crewLoss).coerceAtLeast(1),
                            ammo = (ship.systems.ammo - 4).coerceAtLeast(0),
                        ),
                    ).logged(ship, world.hour, DamageCause.BATTLE, "Gefecht über ${world.system(battle.systemId).name}, vom Stab geführt", battle.systemId, battle.id)
                }
            }
        }

        val survivingAtk = applyDamage(atkShips, effDef, atkPower)
        val survivingDef = applyDamage(defShips, effAtk, defPower)
        val updatedById = (survivingAtk + survivingDef).associateBy { it.id }

        val updatedShips = world.ships.mapNotNull { ship ->
            when {
                ship.id in destroyedIds -> null
                ship.id in updatedById -> updatedById.getValue(ship.id)
                else -> ship
            }
        }

        val engagedFleetIds = battle.attackerFleetIds + battle.defenderFleetIds
        val engagedShipIds = (atkShips + defShips).map { it.id }.toSet()
        val attackingShips = atkShips.map { it.id }.toSet()
        // Craft fight craft and guns. Their losses follow the fire the other side can bring against them, not a flat rate.
        fun wings(ids: Set<EntityId>) = world.squadrons.filter { it.carrierShipId in ids && it.canSortie }.sumOf { it.flyable * it.spec.attack * it.readiness / 100 }
        val atkWings = wings(attackingShips); val defWings = wings(defShips.map { it.id }.toSet())
        val updatedSquadrons = world.squadrons.mapNotNull { sq ->
            when {
                sq.carrierShipId in destroyedIds -> {
                    sqLosses += sq.strength
                    null
                }
                sq.carrierShipId in engagedShipIds && sq.canSortie -> {
                    val own = if (sq.carrierShipId in attackingShips) atkWings else defWings
                    val foe = (if (sq.carrierShipId in attackingShips) defWings else atkWings) + (if (sq.carrierShipId in attackingShips) defShips else atkShips).size * 40
                    val pressure = (foe * 22 / (own + foe).coerceAtLeast(1)).coerceIn(1, 20)
                    val shot = ((sq.flyable * pressure + rng.nextInt(100)) / 100).coerceAtMost(sq.flyable)
                    sqLosses += shot - shot / 3
                    flown(sq, shot, fuelUsed = 35, ammoUsed = 40)
                }
                else -> sq
            }
        }

        val updatedFormations = stranded(world, updatedShips, engagedFleetIds)

        val logEntry = "${battle.phase.label}: Feuerwechsel ($effAtk vs. $effDef) · " +
            "Angreifer ${survivingAtk.size} / Verteidiger ${survivingDef.size} Schiffe" +
            if (destroyedNames.isNotEmpty()) " · Verluste: ${destroyedNames.joinToString()}" else ""
        val nextLog = battle.roundLog + logEntry

        val withdrawing = battle.attackerDirective == TacticalDirective.WITHDRAW || battle.defenderDirective == TacticalDirective.WITHDRAW
        val finished = battle.phase == BattlePhase.RESOLUTION || survivingAtk.isEmpty() || survivingDef.isEmpty() || withdrawing

        var nextWorld = world.copy(
            ships = updatedShips,
            squadrons = updatedSquadrons,
            groundFormations = updatedFormations,
            orders = world.orders.filterNot { it.repairOf in destroyedIds },
            emergencyOrders = world.emergencyOrders.filterNot { it.shipId in destroyedIds },
        )

        if (!finished) {
            val nextPhase = if (battle.phase == BattlePhase.CONTACT) BattlePhase.ENGAGEMENT else BattlePhase.RESOLUTION
            val advanced = battle.copy(
                phase = nextPhase,
                nextPhaseHour = world.hour + PHASE_HOURS,
                roundLog = nextLog,
            )
            nextWorld = nextWorld.copy(battles = nextWorld.battles.map { if (it.id == battle.id) advanced else it })
            return Triple(nextWorld, null, listOf(logEntry))
        }

        // Determine victor & orbital control (NEVER changes political ownerId!)
        val victor: EntityId? = when {
            survivingDef.isEmpty() && survivingAtk.isNotEmpty() -> battle.attackerFactionId
            survivingAtk.isEmpty() && survivingDef.isNotEmpty() -> battle.defenderFactionId
            battle.defenderDirective == TacticalDirective.WITHDRAW && survivingAtk.isNotEmpty() -> battle.attackerFactionId
            battle.attackerDirective == TacticalDirective.WITHDRAW && survivingDef.isNotEmpty() -> battle.defenderFactionId
            effAtk > effDef -> battle.attackerFactionId
            effDef > effAtk -> battle.defenderFactionId
            else -> null
        }

        val defeated = when (victor) {
            battle.attackerFactionId -> battle.defenderFleetIds
            battle.defenderFactionId -> battle.attackerFleetIds
            else -> emptySet()
        }
        val (settled, report) = settle(nextWorld, battle, victor, defeated, survivingAtk.size, survivingDef.size,
            destroyedNames, damagedNames, sqLosses, nextLog, nextId)
        val outcome = BattleTasks.result(world, battle, victor)?.let { BattleTasks.told(world, battle, it) } ?: return Triple(settled, report, nextLog)
        val told = report.copy(task = outcome)
        return Triple(BattleTasks.settle(settled, battle, outcome).copy(battleReports = settled.battleReports.map { if (it.id == told.id) told else it }), told, nextLog)
    }

    /** A squadron after a sortie in which [shot] of its craft were hit. A third of them limps home, some pilots are picked up. */
    internal fun flown(group: AirGroup, shot: Int, fuelUsed: Int, ammoUsed: Int): AirGroup {
        val damaged = shot / 3
        val destroyed = shot - damaged
        return group.copy(
            strength = group.strength - shot, damaged = group.damaged + damaged, lost = group.lost + destroyed,
            pilots = if (group.spec.piloted) (group.pilots - (destroyed - destroyed / 3)).coerceAtLeast(0) else group.pilots,
            fuel = (group.fuel - fuelUsed).coerceAtLeast(0), ammo = (group.ammo - ammoUsed).coerceAtLeast(0),
            readiness = (group.readiness - 8).coerceAtLeast(minOf(group.readiness, 30)), experience = (group.experience + 6).coerceAtMost(100))
    }

    /** Everything that takes part, as it is now. Supply ships stay out of it. */
    internal fun roster(world: WorldState, fleet: EntityId, attacker: Boolean): List<UnitRecord> = world.warships(fleet).flatMap { ship ->
        listOf(UnitRecord(ship.id, ship.hullId, ship.name, attacker, null, ship.condition, ship.condition, ship.systems.shields)) +
            world.squadronsOn(ship.id).filter { it.canSortie }.map { UnitRecord(it.id, it.craftId, it.name, attacker, ship.id, it.strength, it.strength) }
    }

    private fun outcome(world: WorldState, battle: SpaceBattle): List<UnitRecord> {
        val ships = world.ships.associateBy { it.id }
        return battle.roster.map { old ->
            if (old.carrier != null) world.squadronsById[old.id].let { old.copy(after = it?.strength ?: 0, damaged = it?.damaged ?: 0, sorties = 1) }
            else ships[old.id].let { ship -> old.copy(after = ship?.condition ?: 0, shields = ship?.systems?.shields ?: 0,
                weaponsLost = ship?.history?.lastOrNull { it.sourceId == battle.id }?.loss?.get(ShipPart.WEAPONS) ?: 0,
                enginesLost = ship?.history?.lastOrNull { it.sourceId == battle.id }?.loss?.get(ShipPart.ENGINES) ?: 0) }
        }
    }

    /** Where a fleet falls back to: a friendly neighbour, else one that is at least not hostile. */
    internal fun refuge(world: WorldState, fleet: Fleet): EntityId? {
        val neighbors = world.routesBySystem[fleet.systemId].orEmpty().map { if (it.from == fleet.systemId) it.to else it.from }
        return neighbors.firstOrNull { world.system(it).controllerId == fleet.factionId }
            ?: neighbors.firstOrNull { !MilitaryRules.isHostileFaction(world, fleet.factionId, world.system(it).controllerId) }
    }

    /** Troops on a fleet that lost every ship: half the elements are saved, scattered and without transport. */
    internal fun stranded(world: WorldState, ships: List<Ship>, engaged: Set<EntityId>): List<GroundFormation> {
        // Troops travel on the warships. A supply ship that got away does not save them.
        val left = ships.filter { it.combatant }.map { it.fleetId }.toSet()
        return world.groundFormations.map { formation ->
            val carrier = formation.embarkedFleetId
            if (carrier == null || carrier !in engaged || carrier in left) formation else formation.copy(
                embarkedFleetId = null,
                units = formation.units.mapValues { (_, count) -> count / 2 }.filterValues { it > 0 },
                morale = (formation.morale - 25).coerceAtLeast(15), readiness = (formation.readiness - 30).coerceAtLeast(15),
                wounded = formation.wounded + 120,
            )
        }
    }

    /** Fleets that leave the orbit after a battle leave the yard as well. */
    internal fun settle(
        initial: WorldState, battle: SpaceBattle, victor: EntityId?, defeatedFleets: Set<EntityId>,
        attackersLeft: Int, defendersLeft: Int, destroyedNames: List<String>, damagedNames: List<String>,
        sqLosses: Int, nextLog: List<String>, nextId: (String) -> EntityId,
    ): Pair<WorldState, BattleReport> = settled(initial, battle, victor, defeatedFleets, attackersLeft, defendersLeft, destroyedNames, damagedNames, sqLosses, nextLog, nextId).let { it.copy(first = it.first.withoutStrandedRepairs()) }

    /** The one place where a finished space battle changes the campaign, however it was fought. */
    private fun settled(
        initial: WorldState, battle: SpaceBattle, victor: EntityId?, defeatedFleets: Set<EntityId>,
        attackersLeft: Int, defendersLeft: Int, destroyedNames: List<String>, damagedNames: List<String>,
        sqLosses: Int, nextLog: List<String>, nextId: (String) -> EntityId,
    ): Pair<WorldState, BattleReport> {
        var nextWorld = initial
        val engagedFleetIds = battle.attackerFleetIds + battle.defenderFleetIds
        val staff = outcome(initial, battle)
        // The rear of a beaten fleet: an orderly retreat covers the supply ships, a destroyed fleet does not.
        val (orderly, broken) = defeatedFleets.partition { nextWorld.warships(it).isNotEmpty() }
        val (first, linesA) = LogisticsDesk.pursuit(nextWorld, orderly.toSet(), battle.id, battle.systemId, 8)
        nextWorld = nextWorld.copy(ships = first)
        val (second, linesB) = LogisticsDesk.pursuit(nextWorld, broken.toSet(), battle.id, battle.systemId, 35)
        nextWorld = nextWorld.copy(ships = second)
        val rear = linesA + linesB
        // Retreating or defeated surviving fleets fall back to nearest friendly system together with onboard squadrons, troops, and commanders
        val retreatDestinationByFleet = mutableMapOf<EntityId, EntityId>()
        val retreatFleets = nextWorld.fleets.map { fleet ->
            if (fleet.id in defeatedFleets && nextWorld.ships.any { it.fleetId == fleet.id }) {
                val safeNeighbor = refuge(nextWorld, fleet)
                if (safeNeighbor != null) {
                    retreatDestinationByFleet[fleet.id] = safeNeighbor
                    fleet.copy(systemId = safeNeighbor, voyage = null)
                } else fleet
            } else fleet
        }
        val retreatingShipDest = nextWorld.ships
            .mapNotNull { s -> retreatDestinationByFleet[s.fleetId]?.let { dest -> s.id to dest } }
            .toMap()
        val retreatingCommanderDest = nextWorld.ships
            .mapNotNull { s ->
                val cmd = s.commanderId ?: return@mapNotNull null
                retreatDestinationByFleet[s.fleetId]?.let { dest -> cmd to dest }
            }.toMap()
        val syncedSquadrons = if (retreatingShipDest.isEmpty()) nextWorld.squadrons else {
            nextWorld.squadrons.map { sq ->
                val dest = sq.carrierShipId?.let { retreatingShipDest[it] }
                if (dest != null) sq.copy(systemId = dest) else sq
            }
        }
        val syncedFormations = if (retreatDestinationByFleet.isEmpty()) nextWorld.groundFormations else {
            nextWorld.groundFormations.map { f ->
                val dest = f.embarkedFleetId?.let { retreatDestinationByFleet[it] }
                if (dest != null) f.copy(systemId = dest) else f
            }
        }
        val lostFleets = engagedFleetIds.filter { id -> nextWorld.ships.none { it.fleetId == id } }.toSet()
        val syncedPeople = nextWorld.people.map { p ->
            val dest = retreatingCommanderDest[p.id] ?: p.aboard?.let { retreatDestinationByFleet[it] }
            when {
                p.aboard in lostFleets -> p.copy(aboard = null)
                dest != null -> p.copy(locationId = dest)
                else -> p
            }
        }

        val currentSystem = nextWorld.system(battle.systemId)
        val orbitalChanged = victor != null && currentSystem.orbitalControllerId != victor
        val updatedSystems = if (victor != null) {
            nextWorld.systems.map {
                if (it.id == battle.systemId) it.copy(orbitalControllerId = victor) else it
            }
        } else nextWorld.systems

        val victorName = victor?.let { id -> nextWorld.factions.firstOrNull { it.id == id }?.name } ?: "Unentschieden"
        val summary = "Raumgefecht über ${currentSystem.name}: $victorName · " +
            "Angreifer ${battle.initialAttackerShips}→${attackersLeft}, Verteidiger ${battle.initialDefenderShips}→${defendersLeft}"

        val report = BattleReport(
            id = nextId("battle-report"),
            battleId = battle.id,
            systemId = battle.systemId,
            startHour = battle.startHour,
            endHour = initial.hour,
            attackerFactionId = battle.attackerFactionId,
            defenderFactionId = battle.defenderFactionId,
            victorFactionId = victor,
            attackerShipsBefore = battle.initialAttackerShips,
            attackerShipsAfter = attackersLeft,
            defenderShipsBefore = battle.initialDefenderShips,
            defenderShipsAfter = defendersLeft,
            destroyedShips = destroyedNames,
            damagedShips = damagedNames.distinct(),
            squadronLosses = sqLosses,
            orbitalControlChanged = orbitalChanged,
            summary = summary,
            roundLog = nextLog,
            attackerFleetIds = battle.attackerFleetIds,
            defenderFleetIds = battle.defenderFleetIds,
            staff = staff,
            rear = rear,
        )

        nextWorld = nextWorld.copy(
            fleets = retreatFleets,
            squadrons = syncedSquadrons,
            groundFormations = syncedFormations,
            people = syncedPeople,
            systems = updatedSystems,
            battles = nextWorld.battles.filterNot { it.id == battle.id },
            battleReports = (nextWorld.battleReports + report).takeLast(64),
            missions = nextWorld.missions.map { m ->
                if (m.fleetId in engagedFleetIds && m.status == MissionStatus.ACTIVE && m.targetSystemId == battle.systemId) {
                    m.copy(status = MissionStatus.COMPLETED)
                } else m
            },
        )
        return nextWorld to report
    }
}

/** Deterministic multi-phase ground operation engine separating military occupation from political ownership. */
object GroundEngine {
    const val PHASE_HOURS = 6L

    /** Fights on the ground the player has to hear about: their own troops, not those of an independent command. */
    fun concerns(world: WorldState, op: GroundOperation) = op.formations.any { id ->
        world.formationsById[id]?.let { f -> f.factionId == world.player.factionId && world.autonomous(f.organizationId) == null } == true }

    fun formationPower(world: WorldState, formationIds: Set<EntityId>): Int {
        var total = 0
        for (id in formationIds) {
            val f = world.formationsById[id] ?: continue
            val base = f.units.entries.sumOf { (unitId, count) ->
                val spec = GroundUnitCatalog.specs[unitId] ?: return@sumOf 0
                (spec.attack + spec.defense) * (count * 2 - (f.damaged[unitId] ?: 0)) / 2
            }
            val factor = (f.readiness + f.morale + f.supply) / 3
            total += (base * factor) / 100
        }
        return total.coerceAtLeast(1)
    }

    /**
     * Operations since format 13. The troops need the first two phases to land and to advance. Whoever wants to lead in person does it in this
     * time. After that the officers fight the same battle on the same map with the same rules.
     */
    private fun stepMap(world: WorldState, op: GroundOperation, nextId: (String) -> EntityId): Pair<WorldState, GroundReport?> {
        fun on(phase: GroundOpPhase, text: String) = world.copy(groundOperations = world.groundOperations.map {
            if (it.id == op.id) op.copy(phase = phase, nextPhaseHour = world.hour + PHASE_HOURS, roundLog = op.roundLog + text) else it }) to null
        val resistance = op.defenderFormationIds.any { (world.formationsById[it]?.totalElements ?: 0) > 0 }
        if (resistance && op.attackerDirective != TacticalDirective.WITHDRAW) when (op.phase) {
            GroundOpPhase.LANDING -> return on(GroundOpPhase.ASSAULT, "Die erste Welle steht am Boden")
            GroundOpPhase.ASSAULT -> return on(GroundOpPhase.RESOLUTION, "Die Truppen rücken auf ihre Ziele vor")
            GroundOpPhase.RESOLUTION -> {}
        }
        val start = GroundBattle.begin(world, op, null)
        val session = if (resistance) GroundBattle.resolve(start) else start.copy(outcome = GroundOutcome(GroundGrade.SUCCESS, "Kein Widerstand am Boden", op.goal.conquers), log = start.log + "Kein Widerstand am Boden",
            squads = if (op.goal == GroundGoal.EVACUATE) start.squads.map { it.copy(gone = true, reserve = false) } else start.squads)
        return GroundSettlement.settle(world, op, session, false, nextId)
    }

    fun stepOperation(world: WorldState, op: GroundOperation, nextId: (String) -> EntityId): Pair<WorldState, GroundReport?> {
        if (op.rules >= GroundOperation.MAP) return stepMap(world, op, nextId)
        val atkFormations = world.groundFormations.filter { it.id in op.attackerFormationIds }
        val defFormations = world.groundFormations.filter { it.id in op.defenderFormationIds }
        val rng = Random(world.seed xor op.id.value.hashCode().toLong() xor (op.phase.ordinal * 6151L) xor op.nextPhaseHour)

        val atkPower = formationPower(world, op.attackerFormationIds)
        val defPower = if (defFormations.isEmpty()) 1 else (formationPower(world, op.defenderFormationIds) * 110) / 100
        val atkMult = when (op.attackerDirective) {
            TacticalDirective.PRESS -> 120
            TacticalDirective.HOLD -> 100
            TacticalDirective.WITHDRAW -> 60
        }
        val effAtk = (atkPower * atkMult * (85 + rng.nextInt(31))) / 10_000
        val effDef = (defPower * (85 + rng.nextInt(31))) / 100

        var atkLostElements = 0
        var atkWounded = 0
        var defLostElements = 0

        fun applyAttrition(formations: List<GroundFormation>, enemyEff: Int, ownEff: Int, isAttacker: Boolean): List<GroundFormation> {
            val pressure = (enemyEff.toDouble() / (enemyEff + ownEff).coerceAtLeast(1).toDouble())
            return formations.map { f ->
                val drop = if (f.totalElements > 0 && pressure > 0.35 && rng.nextDouble() < pressure * 0.75) 1 else 0
                val nextUnits = f.units.toMutableMap()
                if (drop > 0) {
                    val victim = nextUnits.entries.firstOrNull { it.value > 0 }?.key
                    if (victim != null) {
                        val remaining = (nextUnits.getValue(victim) - 1).coerceAtLeast(0)
                        if (remaining == 0) nextUnits.remove(victim) else nextUnits[victim] = remaining
                        if (isAttacker) atkLostElements++ else defLostElements++
                    }
                }
                val newWounded = (if (isAttacker) (pressure * 65).toInt() else (pressure * 45).toInt()).coerceAtLeast(0)
                if (isAttacker) atkWounded += newWounded
                f.copy(
                    units = nextUnits,
                    supply = (f.supply - 8).coerceAtLeast(10),
                    morale = (f.morale - (pressure * 12).toInt()).coerceIn(20, 100),
                    readiness = (f.readiness - 6).coerceIn(25, 100),
                    wounded = f.wounded + newWounded,
                )
            }
        }

        val updatedAtk = applyAttrition(atkFormations, effDef, effAtk, true)
        val updatedDef = applyAttrition(defFormations, effAtk, effDef, false)
        val byId = (updatedAtk + updatedDef).associateBy { it.id }
        val remainingAtkElements = updatedAtk.sumOf { it.totalElements }
        val remainingDefElements = updatedDef.sumOf { it.totalElements }

        val logLine = "${op.phase.label}: Bodenlage ($effAtk vs. $effDef) · Angreifer $remainingAtkElements / Verteidiger $remainingDefElements Einheiten"
        val nextLog = op.roundLog + logLine

        val finished = op.phase == GroundOpPhase.RESOLUTION ||
            op.attackerDirective == TacticalDirective.WITHDRAW ||
            remainingAtkElements == 0 ||
            remainingDefElements == 0

        var nextWorld = world.copy(
            groundFormations = world.groundFormations.map { byId[it.id] ?: it },
        )

        if (!finished) {
            val nextPhase = if (op.phase == GroundOpPhase.LANDING) GroundOpPhase.ASSAULT else GroundOpPhase.RESOLUTION
            val nextOp = op.copy(phase = nextPhase, nextPhaseHour = world.hour + PHASE_HOURS, roundLog = nextLog)
            nextWorld = nextWorld.copy(groundOperations = nextWorld.groundOperations.map { if (it.id == op.id) nextOp else it })
            return nextWorld to null
        }

        val victor: EntityId? = when {
            op.attackerDirective == TacticalDirective.WITHDRAW -> op.defenderFactionId
            remainingDefElements == 0 && remainingAtkElements > 0 -> op.attackerFactionId
            remainingAtkElements == 0 && remainingDefElements > 0 -> op.defenderFactionId
            effAtk >= effDef && remainingAtkElements > 0 -> op.attackerFactionId
            else -> op.defenderFactionId
        }

        val system = nextWorld.system(op.systemId)
        val occupationChanged = victor == op.attackerFactionId && system.controllerId != op.attackerFactionId
        val nextSystems = if (occupationChanged) {
            nextWorld.systems.map { s ->
                if (s.id == op.systemId) {
                    // Military occupation updates controllerId & occupied flag; political ownerId remains strictly separate!
                    s.copy(
                        controllerId = op.attackerFactionId,
                        orbitalControllerId = op.attackerFactionId,
                        occupied = s.ownerId != op.attackerFactionId,
                    )
                } else s
            }
        } else nextWorld.systems

        // Landed attackers stay on the planet if victorious (disembarked as occupation garrison), else remain embarked or pull back
        val nextFormations = nextWorld.groundFormations.map { f ->
            if (f.id in op.attackerFormationIds && victor == op.attackerFactionId) {
                f.copy(systemId = op.systemId, embarkedFleetId = null)
            } else f
        }

        val victorName = victor?.let { id -> nextWorld.factions.firstOrNull { it.id == id }?.name } ?: "Unentschieden"
        val summary = "Bodenoperation auf ${system.name}: $victorName" +
            if (occupationChanged) " · Militärische Kontrolle übernommen (Eigentümer bleibt ${nextWorld.factions.first { it.id == system.ownerId }.name})" else ""

        val report = GroundReport(
            id = nextId("ground-report"),
            operationId = op.id,
            systemId = op.systemId,
            startHour = op.startHour,
            endHour = world.hour,
            attackerFactionId = op.attackerFactionId,
            defenderFactionId = op.defenderFactionId,
            victorFactionId = victor,
            attackerLosses = atkLostElements,
            attackerWounded = atkWounded,
            defenderLosses = defLostElements,
            occupationChanged = occupationChanged,
            summary = summary,
            roundLog = nextLog,
        )

        nextWorld = nextWorld.copy(
            systems = nextSystems,
            groundFormations = nextFormations,
            groundOperations = nextWorld.groundOperations.filterNot { it.id == op.id },
            groundReports = (nextWorld.groundReports + report).takeLast(64),
        )
        return Recovery.struck(nextWorld, op.systemId, occupationChanged, atkLostElements + defLostElements) to report
    }
}

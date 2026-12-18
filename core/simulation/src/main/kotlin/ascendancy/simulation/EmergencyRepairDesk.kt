package ascendancy.simulation

import ascendancy.model.*

enum class BlockerSystem(val label: String) {
    HULL("Hülle"),
    ENGINES("Antrieb"),
    HYPERDRIVE("Hyperantrieb"),
    CREW("Besatzung"),
    FUEL("Treibstoff"),
    IN_REPAIR("Laufende Reparatur"),
    IN_BATTLE("Aktives Gefecht"),
    IN_TRANSIT("Im Transit"),
    NO_ROUTE("Hyperraumroute"),
    TRANSPORT_REQUIRED("Transportkapazität"),
    INSUFFICIENT_RESOURCES("Treibstoffbudget"),
    AUTHORITY("Befehlsgewalt"),
}

data class TravelBlocker(
    val shipId: EntityId?,
    val shipName: String?,
    val hullName: String?,
    val system: BlockerSystem,
    val label: String,
    val current: Int?,
    val minimum: Int?,
    val unit: String = "%",
    val summary: String,
)

data class FleetTravelDiagnosis(
    val canDepart: Boolean,
    val rejection: Rejection?,
    val blockers: List<TravelBlocker>,
    val blockedShipIds: Set<EntityId>,
    val healthyShipIds: Set<EntityId>,
    val activeOrders: List<EmergencyOrder>,
)

data class EmergencyPlan(
    val kind: EmergencyOrderKind,
    val cost: Resources,
    val storesUsed: Stores = Stores(),
    val onboardSupplyUsed: Int = 0,
    val hours: Int,
    val helperShipId: EntityId? = null,
    val helperShipName: String? = null,
    val targetSystemId: EntityId? = null,
    val targetSystemName: String? = null,
    val targetHull: Int = 0,
    val targetEngines: Int = 0,
    val targetHyperdrive: Int = 0,
    val salvageRefund: Resources = Resources(0, 0, 0),
    val detail: String,
)

data class SplitBlockedPlan(
    val blockedShipIds: Set<EntityId>,
    val remainingShipIds: Set<EntityId>,
    val suggestedName: String,
)

sealed interface EmergencyCommand : Order {
    data class StartRepair(
        override val id: EntityId,
        override val actor: EntityId,
        val shipId: EntityId,
        val kind: EmergencyOrderKind,
        val helperShipId: EntityId? = null,
    ) : EmergencyCommand

    data class StartTow(
        override val id: EntityId,
        override val actor: EntityId,
        val shipId: EntityId,
        val helperShipId: EntityId? = null,
        val targetSystemId: EntityId? = null,
    ) : EmergencyCommand

    data class StartEvacuateAndScrap(
        override val id: EntityId,
        override val actor: EntityId,
        val shipId: EntityId,
    ) : EmergencyCommand

    data class SplitBlocked(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
        val name: String? = null,
    ) : EmergencyCommand

    data class ConfigureAutoRepair(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
        val policy: AutoEmergencyRepairPolicy,
    ) : EmergencyCommand

    data class CancelOrder(
        override val id: EntityId,
        override val actor: EntityId,
        val orderId: EntityId,
    ) : EmergencyCommand
}

/**
 * Rule-based emergency repair, towing, fleet splitting, and evacuation/scrapping.
 * No magic healing, no teleportation: every option consumes real time, credits/alloy,
 * onboard spare parts, or real Pelta supply ship stores.
 */
object EmergencyRepairDesk {
    fun diagnoseFlight(
        world: WorldState,
        actor: EntityId,
        fleetId: EntityId,
        destination: EntityId,
        shipId: EntityId? = null,
        allowHostileDestination: Boolean = false,
    ): FleetTravelDiagnosis {
        val fleet = world.fleetsById[fleetId]
            ?: return FleetTravelDiagnosis(false, Rejection.INVALID, emptyList(), emptySet(), emptySet(), emptyList())
        val allShips = world.shipsByFleet[fleetId].orEmpty()
        val moving = allShips.filter { shipId == null || it.id == shipId }
        val movingIds = moving.map { it.id }.toSet()
        val activeOrders = world.emergencyOrders.filter {
            it.status == EmergencyOrderStatus.ACTIVE && (it.fleetId == fleetId || it.shipId in movingIds || it.helperShipId in movingIds)
        }
        val quote = Rules.flight(world, actor, fleetId, destination, shipId, allowHostileDestination)
        if (quote is Quote.Available) {
            return FleetTravelDiagnosis(true, null, emptyList(), emptySet(), movingIds, activeOrders)
        }
        val rejection = (quote as Quote.Blocked).reason
        val blockers = mutableListOf<TravelBlocker>()
        val blockedShips = mutableSetOf<EntityId>()

        if (!world.canCommand(actor, fleet)) {
            blockers += TravelBlocker(null, null, null, BlockerSystem.AUTHORITY, "Befehlsgewalt", null, null, "", "Keine Befehlsgewalt über ${fleet.name}.")
        }
        if (world.inBattle(fleet)) {
            blockers += TravelBlocker(null, null, null, BlockerSystem.IN_BATTLE, "Raumgefecht", null, null, "", "${fleet.name} steht in einem aktiven Gefecht.")
        }
        if (fleet.voyage != null) {
            blockers += TravelBlocker(null, null, null, BlockerSystem.IN_TRANSIT, "Transit", null, null, "", "${fleet.name} ist bereits unterwegs.")
        }
        for (ship in moving) {
            val hullName = world.hull(ship.hullId).name
            var shipBlocked = false
            val activeYardOrder = world.orders.firstOrNull { it.repairOf == ship.id }
            val activeEmergency = world.activeEmergencyOrderFor(ship.id)
            if (activeYardOrder != null) {
                shipBlocked = true
                val rem = (activeYardOrder.readyHour - world.hour).coerceAtLeast(0)
                blockers += TravelBlocker(
                    ship.id, ship.name, hullName, BlockerSystem.IN_REPAIR, "Werftreparatur",
                    null, null, "", "${ship.name} ($hullName) · Werftreparatur läuft (noch $rem h)",
                )
            } else if (activeEmergency != null) {
                shipBlocked = true
                val rem = (activeEmergency.readyHour - world.hour).coerceAtLeast(0)
                blockers += TravelBlocker(
                    ship.id, ship.name, hullName, BlockerSystem.IN_REPAIR, activeEmergency.kind.label,
                    null, null, "", "${ship.name} ($hullName) · ${activeEmergency.kind.label} läuft (noch $rem h)",
                )
            }
            if (ship.condition < JumpThresholds.MIN_HULL) {
                shipBlocked = true
                blockers += TravelBlocker(
                    ship.id, ship.name, hullName, BlockerSystem.HULL, "Hülle",
                    ship.condition, JumpThresholds.MIN_HULL, "%",
                    "${ship.name} ($hullName) · Hülle ${ship.condition} % (Mindestens ${JumpThresholds.MIN_HULL} %)",
                )
            }
            if (ship.systems.engines < JumpThresholds.MIN_ENGINES) {
                shipBlocked = true
                blockers += TravelBlocker(
                    ship.id, ship.name, hullName, BlockerSystem.ENGINES, "Antrieb",
                    ship.systems.engines, JumpThresholds.MIN_ENGINES, "%",
                    "${ship.name} ($hullName) · Antrieb ${ship.systems.engines} % (Mindestens ${JumpThresholds.MIN_ENGINES} %)",
                )
            }
            if (ship.systems.hyperdrive < JumpThresholds.MIN_HYPERDRIVE) {
                shipBlocked = true
                blockers += TravelBlocker(
                    ship.id, ship.name, hullName, BlockerSystem.HYPERDRIVE, "Hyperantrieb",
                    ship.systems.hyperdrive, JumpThresholds.MIN_HYPERDRIVE, "%",
                    "${ship.name} ($hullName) · Hyperantrieb ${ship.systems.hyperdrive} % (Mindestens ${JumpThresholds.MIN_HYPERDRIVE} %)",
                )
            }
            if (!ship.hasJumpCrew) {
                shipBlocked = true
                blockers += TravelBlocker(
                    ship.id, ship.name, hullName, BlockerSystem.CREW, "Besatzung",
                    ship.systems.crew, ship.minJumpCrew, "Mann",
                    "${ship.name} ($hullName) · Besatzung ${ship.systems.crew} / min. ${ship.minJumpCrew} Mann",
                )
            }
            if (shipBlocked) blockedShips += ship.id
        }

        val path = Rules.shortestPath(world, fleet.factionId, fleet.systemId, destination, allowHostileDestination)
        if (path == null && fleet.systemId != destination) {
            blockers += TravelBlocker(
                null, null, null, BlockerSystem.NO_ROUTE, "Hyperraumroute", null, null, "",
                "Keine freigegebene Route von ${world.system(fleet.systemId).name} nach ${world.system(destination).name}.",
            )
        } else if (path != null) {
            val legs = path.legs.size - 1
            val beyond = moving.sumOf { (legs - it.rangeInLegs).coerceAtLeast(0) * it.weight * it.weight }
            val carried = moving.filter { it.tender }.sumOf { it.hold.fuel }
            val fuel = moving.sumOf { it.fuelPerLeg * legs } + if (beyond <= carried) 0 else moving.sumOf { 2L * (legs - it.rangeInLegs).coerceAtLeast(0) }
            val account = world.accountForFaction(fleet.factionId)
            val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
            if (!free && account != null && account.balance.fuel < fuel) {
                blockers += TravelBlocker(
                    null, null, null, BlockerSystem.FUEL, "Treibstoff",
                    account.balance.fuel.toInt(), fuel.toInt(), "Einheiten",
                    "Treibstoffkonto ${account.balance.fuel} (Benötigt $fuel für $legs Etappen)",
                )
            }
        }
        if (rejection == Rejection.TRANSPORT_REQUIRED) {
            blockers += TravelBlocker(
                null, null, null, BlockerSystem.TRANSPORT_REQUIRED, "Transportkapazität", null, null, "",
                "Eingeschiffte Bodentruppen benötigen Transport- oder Schwerlastkapazität.",
            )
        }

        val healthy = movingIds - blockedShips
        return FleetTravelDiagnosis(false, rejection, blockers, blockedShips, healthy, activeOrders)
    }

    internal fun keepsTransportCapacity(world: WorldState, fleetId: EntityId, remainingIds: Set<EntityId>): Boolean {
        val embarked = world.groundFormations.filter { it.embarkedFleetId == fleetId }
        if (embarked.isEmpty()) return true
        val remainingShips = world.shipsByFleet[fleetId].orEmpty().filter { it.id in remainingIds }
        val cap = remainingShips.sumOf { it.profile.cargo * 25 } +
            world.squadrons.filter { it.carrierShipId in remainingIds && it.strength > 0 }
                .sumOf { (it.spec.troopCapacity * it.strength) / it.maxStrength.coerceAtLeast(1) }
        val heavy = remainingShips.any { it.hullId.value in setOf("hull.acclamator", "hull.lucrehulk") } ||
            world.squadrons.any { it.carrierShipId in remainingIds && it.strength > 0 && it.spec.heavyLift }
        return embarked.sumOf { it.transportWeight } <= cap && (!embarked.any { it.needsHeavyLift } || heavy)
    }

    fun quoteOnboardRepair(world: WorldState, actor: EntityId, shipId: EntityId): Quote<EmergencyPlan> {
        val ship = world.ships.singleOrNull { it.id == shipId } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)

        val needHull = (JumpThresholds.ONBOARD_TARGET_HULL - ship.condition).coerceAtLeast(0)
        val needEng = (JumpThresholds.ONBOARD_TARGET_ENGINES - ship.systems.engines).coerceAtLeast(0)
        val needHyp = (JumpThresholds.ONBOARD_TARGET_HYPERDRIVE - ship.systems.hyperdrive).coerceAtLeast(0)
        val points = needHull + needEng + needHyp
        if (points <= 0) return Quote.Blocked(Rejection.INVALID)

        val minCrew = maxOf(1, ship.profile.crew / 10)
        if (ship.systems.crew < minCrew) return Quote.Blocked(Rejection.CREW_SHORTAGE)

        val supplyUse = ((points + 3) / 4).coerceIn(5, 25)
        if (ship.systems.supply < supplyUse) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)

        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else Resources(25L * points, (points + 2L) / 3L, 0L)
        if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)

        val hours = 6 + (points + 1) / 2
        val tHull = maxOf(ship.condition, JumpThresholds.ONBOARD_TARGET_HULL)
        val tEng = maxOf(ship.systems.engines, JumpThresholds.ONBOARD_TARGET_ENGINES)
        val tHyp = maxOf(ship.systems.hyperdrive, JumpThresholds.ONBOARD_TARGET_HYPERDRIVE)
        return Quote.Available(
            EmergencyPlan(
                kind = EmergencyOrderKind.ONBOARD_JURY_RIG,
                cost = cost,
                onboardSupplyUsed = supplyUse,
                hours = hours,
                targetHull = tHull,
                targetEngines = tEng,
                targetHyperdrive = tHyp,
                detail = "Stellt Sprungfähigkeit her (Hülle $tHull %, Antrieb $tEng %, Hyperantrieb $tHyp %) · verbraucht $supplyUse % Bordvorrat · +8 Verschleiß",
            ),
        )
    }

    fun quotePeltaRepair(
        world: WorldState,
        actor: EntityId,
        shipId: EntityId,
        helperShipId: EntityId? = null,
    ): Quote<EmergencyPlan> {
        val ship = world.ships.singleOrNull { it.id == shipId } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)

        val needHull = (JumpThresholds.PELTA_TARGET_HULL - ship.condition).coerceAtLeast(0)
        val needEng = (JumpThresholds.PELTA_TARGET_ENGINES - ship.systems.engines).coerceAtLeast(0)
        val needHyp = (JumpThresholds.PELTA_TARGET_HYPERDRIVE - ship.systems.hyperdrive).coerceAtLeast(0)
        val points = needHull + needEng + needHyp
        if (points <= 0) return Quote.Blocked(Rejection.INVALID)

        val neededStores = Stores(provisions = points * 4)
        val candidates = world.ships.filter { candidate ->
            candidate.tender && candidate.id != ship.id && !world.inRepair(candidate) &&
                world.fleet(candidate.fleetId).let { f ->
                    f.factionId == fleet.factionId && f.systemId == fleet.systemId &&
                        f.voyage == null && !world.inBattle(f) && world.canCommand(actor, f)
                }
        }.sortedWith(compareByDescending<Ship> { it.fleetId == fleet.id }.thenByDescending { it.hold.provisions }.thenBy { it.id.value })

        val chosen = if (helperShipId != null) candidates.firstOrNull { it.id == helperShipId }
        else candidates.firstOrNull { it.hold.provisions >= neededStores.provisions } ?: candidates.firstOrNull()
        if (chosen == null) return Quote.Blocked(Rejection.NOT_PRESENT)
        if (chosen.hold.provisions < neededStores.provisions) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)

        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else Resources(18L * points, (points + 3L) / 4L, 0L)
        if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)

        val hours = 2 + (points + 6) / 7
        val tHull = maxOf(ship.condition, JumpThresholds.PELTA_TARGET_HULL)
        val tEng = maxOf(ship.systems.engines, JumpThresholds.PELTA_TARGET_ENGINES)
        val tHyp = maxOf(ship.systems.hyperdrive, JumpThresholds.PELTA_TARGET_HYPERDRIVE)
        return Quote.Available(
            EmergencyPlan(
                kind = EmergencyOrderKind.PELTA_EMERGENCY,
                cost = cost,
                storesUsed = neededStores,
                hours = hours,
                helperShipId = chosen.id,
                helperShipName = chosen.name,
                targetHull = tHull,
                targetEngines = tEng,
                targetHyperdrive = tHyp,
                detail = "${chosen.name} entnimmt ${neededStores.provisions} Einh. Vorräte aus dem Laderaum · Hülle $tHull %, Antrieb $tEng %, Hyperantrieb $tHyp %",
            ),
        )
    }

    fun quoteFieldRepair(world: WorldState, actor: EntityId, shipId: EntityId): Quote<EmergencyPlan> {
        val ship = world.ships.singleOrNull { it.id == shipId } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        if (world.system(fleet.systemId).controllerId != fleet.factionId) return Quote.Blocked(Rejection.ORBIT_CONTESTED)

        val needHull = (JumpThresholds.FIELD_TARGET_HULL - ship.condition).coerceAtLeast(0)
        val needEng = (JumpThresholds.FIELD_TARGET_ENGINES - ship.systems.engines).coerceAtLeast(0)
        val needHyp = (JumpThresholds.FIELD_TARGET_HYPERDRIVE - ship.systems.hyperdrive).coerceAtLeast(0)
        val points = needHull + needEng + needHyp
        if (points <= 0) return Quote.Blocked(Rejection.INVALID)

        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else Resources(22L * points, (points + 2L) / 3L, 0L)
        if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)

        val hours = 5 + (points + 2) / 3
        val tHull = maxOf(ship.condition, JumpThresholds.FIELD_TARGET_HULL)
        val tEng = maxOf(ship.systems.engines, JumpThresholds.FIELD_TARGET_ENGINES)
        val tHyp = maxOf(ship.systems.hyperdrive, JumpThresholds.FIELD_TARGET_HYPERDRIVE)
        return Quote.Available(
            EmergencyPlan(
                kind = EmergencyOrderKind.FIELD_REPAIR,
                cost = cost,
                hours = hours,
                targetHull = tHull,
                targetEngines = tEng,
                targetHyperdrive = tHyp,
                detail = "Feldinstandsetzung bei ${world.system(fleet.systemId).name} · Hülle $tHull %, Antrieb $tEng %, Hyperantrieb $tHyp %",
            ),
        )
    }

    fun quoteSplitBlocked(
        world: WorldState,
        actor: EntityId,
        fleetId: EntityId,
        name: String? = null,
    ): Quote<SplitBlockedPlan> {
        val fleet = world.fleetsById[fleetId] ?: return Quote.Blocked(Rejection.INVALID)
        if (world.accountForFaction(fleet.factionId) == null || !world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        val ships = world.shipsByFleet[fleetId].orEmpty()
        if (ships.size < 2) return Quote.Blocked(Rejection.INVALID)
        if (ships.any(world::inRepair)) return Quote.Blocked(Rejection.YARD_OCCUPIED)

        val blocked = ships.filter { !it.canJump || !it.hasJumpCrew }.map { it.id }.toSet()
        val remaining = ships.map { it.id }.toSet() - blocked
        if (blocked.isEmpty() || remaining.isEmpty()) return Quote.Blocked(Rejection.INVALID)
        if (!keepsTransportCapacity(world, fleetId, remaining)) return Quote.Blocked(Rejection.TRANSPORT_REQUIRED)

        val suggested = uniqueSplitName(world, fleet.name, name)
        return Quote.Available(SplitBlockedPlan(blocked, remaining, suggested))
    }

    private fun uniqueSplitName(world: WorldState, baseFleetName: String, requested: String?): String {
        val trimmed = requested?.trim().orEmpty()
        if (trimmed.length in 2..40 && trimmed.none(Char::isISOControl) && world.fleets.none { it.name.equals(trimmed, true) }) {
            return trimmed
        }
        val prefix = baseFleetName.take(26).trim()
        val first = "$prefix · Havaristen".take(40)
        if (world.fleets.none { it.name.equals(first, true) }) return first
        for (i in 2..99) {
            val candidate = "$prefix · Hav. $i".take(40)
            if (world.fleets.none { it.name.equals(candidate, true) }) return candidate
        }
        return "Havaristen ${world.nextId}".take(40)
    }

    fun quoteTowSalvage(
        world: WorldState,
        actor: EntityId,
        shipId: EntityId,
        helperShipId: EntityId? = null,
        targetSystemId: EntityId? = null,
    ): Quote<EmergencyPlan> {
        val ship = world.ships.singleOrNull { it.id == shipId } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)
        if (ship.canJump && ship.damage == 0) return Quote.Blocked(Rejection.INVALID)

        val fleetShipIds = world.shipsByFleet[fleet.id].orEmpty().map { it.id }.toSet()
        if (!keepsTransportCapacity(world, fleet.id, fleetShipIds - ship.id)) {
            return Quote.Blocked(Rejection.TRANSPORT_REQUIRED)
        }

        val towCandidates = world.ships.filter { candidate ->
            candidate.id != ship.id && !world.inRepair(candidate) && candidate.canJump && candidate.hasJumpCrew &&
                (candidate.tender || candidate.profile.strength >= ship.profile.strength / 2) &&
                world.fleet(candidate.fleetId).let { f ->
                    f.factionId == fleet.factionId && f.systemId == fleet.systemId &&
                        f.voyage == null && !world.inBattle(f) && world.canCommand(actor, f)
                }
        }.sortedWith(compareByDescending<Ship> { it.fleetId == fleet.id }.thenByDescending { it.tender }.thenByDescending { it.profile.strength }.thenBy { it.id.value })

        val friendlyYardSystems = world.shipyards
            .filter { it.factionId == fleet.factionId && world.system(it.systemId).controllerId == fleet.factionId && it.systemId != fleet.systemId }
            .map { it.systemId }
            .distinct()

        val chosenTargetAndPath = if (targetSystemId != null) {
            if (targetSystemId !in friendlyYardSystems) return Quote.Blocked(Rejection.INVALID)
            Rules.shortestPath(world, fleet.factionId, fleet.systemId, targetSystemId)?.let { targetSystemId to it }
        } else {
            friendlyYardSystems.mapNotNull { sysId ->
                Rules.shortestPath(world, fleet.factionId, fleet.systemId, sysId)?.let { sysId to it }
            }.minWithOrNull(compareBy({ it.second.hours }, { it.first.value }))
        } ?: return Quote.Blocked(Rejection.NO_ROUTE)

        val (destId, path) = chosenTargetAndPath
        val destName = world.system(destId).name
        val legs = (path.legs.size - 1).coerceAtLeast(1)
        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId

        // 1. Local authorized tug
        val localTug = if (helperShipId != null) towCandidates.firstOrNull { it.id == helperShipId } else towCandidates.firstOrNull()
        if (localTug != null) {
            val hours = maxOf(4, path.hours * 2)
            val fuel = 2L * legs * (localTug.fuelPerLeg + ship.fuelPerLeg)
            val cost = if (free) Resources(0, 0, 0) else Resources(400L + path.hours * 15L, 0L, fuel)
            if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
            return Quote.Available(
                EmergencyPlan(
                    kind = EmergencyOrderKind.TOW_SALVAGE,
                    cost = cost,
                    hours = hours,
                    helperShipId = localTug.id,
                    helperShipName = localTug.name,
                    targetSystemId = destId,
                    targetSystemName = destName,
                    detail = "${localTug.name} schleppt ${ship.name} in $hours h nach $destName (Werft) · beide Schiffe gebunden",
                ),
            )
        }

        // 2. Remote authorized faction tug (callable rescue with real approach ETA & fuel, no teleportation)
        val remoteCandidates = world.ships.mapNotNull { candidate ->
            if (candidate.id == ship.id || world.inRepair(candidate) || !candidate.canJump || !candidate.hasJumpCrew) return@mapNotNull null
            if (!candidate.tender && candidate.profile.strength < ship.profile.strength / 2) return@mapNotNull null
            val f = world.fleet(candidate.fleetId)
            if (f.factionId != fleet.factionId || f.systemId == fleet.systemId || f.voyage != null || world.inBattle(f) || !world.canCommand(actor, f)) return@mapNotNull null
            val approach = Rules.shortestPath(world, fleet.factionId, f.systemId, fleet.systemId) ?: return@mapNotNull null
            Triple(candidate, f, approach)
        }.sortedWith(compareBy({ it.third.hours }, { if (it.first.tender) 0 else 1 }, { it.first.id.value }))

        val remoteMatch = if (helperShipId != null) remoteCandidates.firstOrNull { it.first.id == helperShipId } else remoteCandidates.firstOrNull()
        if (remoteMatch != null) {
            val (tug, tugFleet, approach) = remoteMatch
            val approachLegs = (approach.legs.size - 1).coerceAtLeast(1)
            val hours = maxOf(6, approach.hours + path.hours * 2)
            val fuel = approachLegs * tug.fuelPerLeg + 2L * legs * (tug.fuelPerLeg + ship.fuelPerLeg)
            val cost = if (free) Resources(0, 0, 0) else Resources(650L + (approach.hours + path.hours) * 18L, 0L, fuel)
            if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
            val fromName = world.system(tugFleet.systemId).name
            return Quote.Available(
                EmergencyPlan(
                    kind = EmergencyOrderKind.TOW_SALVAGE,
                    cost = cost,
                    hours = hours,
                    helperShipId = tug.id,
                    helperShipName = tug.name,
                    targetSystemId = destId,
                    targetSystemName = destName,
                    detail = "Angeforderter Helfer ${tug.name} (Anmarsch von $fromName ${approach.hours} h) schleppt ${ship.name} in insgesamt $hours h nach $destName (Werft)",
                ),
            )
        }

        // 3. Regulated shipyard recovery mandate (even when no player helper ship is available anywhere)
        if (helperShipId != null) return Quote.Blocked(Rejection.NOT_PRESENT)
        val hours = maxOf(8, path.hours * 3)
        val fuel = 3L * legs * ship.fuelPerLeg.coerceAtLeast(1L)
        val cost = if (free) Resources(0, 0, 0) else Resources(1200L + path.hours * 35L, 0L, fuel)
        if (!free && !account.balance.covers(cost)) return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        return Quote.Available(
            EmergencyPlan(
                kind = EmergencyOrderKind.TOW_SALVAGE,
                cost = cost,
                hours = hours,
                helperShipId = null,
                helperShipName = "Werft-Bergungsschlepper ($destName)",
                targetSystemId = destId,
                targetSystemName = destName,
                detail = "Bergungsmandat: Werft-Schlepper aus $destName (Anmarsch + Schlepp $hours h) · reguläre Bergungsgebühr",
            ),
        )
    }

    fun hasSalvageFacility(world: WorldState, systemId: EntityId, factionId: EntityId): Boolean =
        world.shipyards.any { it.systemId == systemId && it.factionId == factionId && world.system(systemId).controllerId == factionId } ||
            world.stations.any { it.systemId == systemId && it.factionId == factionId && it.operational }

    fun quoteEvacuateAndScrap(world: WorldState, actor: EntityId, shipId: EntityId): Quote<EmergencyPlan> {
        val ship = world.ships.singleOrNull { it.id == shipId } ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleet(ship.fleetId)
        val account = world.accountForFaction(fleet.factionId) ?: return Quote.Blocked(Rejection.AUTHORITY)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        if (world.inBattle(fleet)) return Quote.Blocked(Rejection.IN_BATTLE)
        if (fleet.voyage != null) return Quote.Blocked(Rejection.IN_TRANSIT)
        if (world.inRepair(ship)) return Quote.Blocked(Rejection.YARD_OCCUPIED)

        val fleetShipIds = world.shipsByFleet[fleet.id].orEmpty().map { it.id }.toSet()
        if (!keepsTransportCapacity(world, fleet.id, fleetShipIds - ship.id)) {
            return Quote.Blocked(Rejection.TRANSPORT_REQUIRED)
        }

        val hasFacility = hasSalvageFacility(world, fleet.systemId, fleet.factionId)
        val otherFriendlyShips = world.ships.any { other ->
            other.id != ship.id && world.fleet(other.fleetId).let { f ->
                f.factionId == fleet.factionId && f.systemId == fleet.systemId && f.voyage == null && !world.inBattle(f)
            }
        }
        val hostileSystem = MilitaryRules.isHostileFaction(world, fleet.factionId, world.system(fleet.systemId).controllerId)
        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        val standardCost = if (!free && hostileSystem && !otherFriendlyShips) Resources(300L, 0L, 0L) else Resources(0L, 0L, 0L)
        // Emergency life-pod evacuation remains available at 0 cost when an immobile ship's faction cannot cover extraction fee
        val evacCost = when {
            free -> Resources(0L, 0L, 0L)
            account.balance.covers(standardCost) -> standardCost
            !ship.canJump || !ship.hasJumpCrew -> Resources(0L, 0L, 0L)
            else -> return Quote.Blocked(Rejection.INSUFFICIENT_RESOURCES)
        }

        val hull = world.hull(ship.hullId)
        val factor = ship.condition.coerceAtLeast(10)
        val salvage = if (hasFacility) Resources(
            credits = (hull.cost.credits * factor) / 400L,
            alloy = (hull.cost.alloy * factor) / 200L,
            fuel = 0L,
        ) else Resources(0L, 0L, 0L)

        val detail = if (hasFacility) {
            "Abwracken in Werft/Anlage: Evakuiert Besatzung (${ship.systems.crew} Mann) und verwertet ${ship.name} in 4 h · Bergungswert ${salvage.credits} Cr / ${salvage.alloy} Legierung"
        } else {
            "Evakuieren & Aufgeben (außerhalb Werft): Evakuiert Besatzung (${ship.systems.crew} Mann) und gibt ${ship.name} in 4 h auf · kein Bergungswert"
        }
        return Quote.Available(
            EmergencyPlan(
                kind = EmergencyOrderKind.EVACUATE_AND_SCRAP,
                cost = evacCost,
                hours = 4,
                salvageRefund = salvage,
                detail = detail,
            ),
        )
    }

    fun quoteCancel(world: WorldState, actor: EntityId, orderId: EntityId): Quote<Resources> {
        val order = world.emergencyOrders.singleOrNull { it.id == orderId && it.status == EmergencyOrderStatus.ACTIVE }
            ?: return Quote.Blocked(Rejection.INVALID)
        val fleet = world.fleetsById[order.fleetId] ?: return Quote.Blocked(Rejection.INVALID)
        if (!world.canCommand(actor, fleet)) return Quote.Blocked(Rejection.AUTHORITY)
        return Quote.Available(refundAmount(order, world.hour))
    }

    fun refundAmount(order: EmergencyOrder, hour: Long): Resources {
        val total = order.totalHours.toLong().coerceAtLeast(1L)
        val remaining = (order.readyHour - hour).coerceIn(0L, total)
        fun share(amount: Long) = (amount * remaining * 60L) / (total * 100L)
        return Resources(share(order.paid.credits), share(order.paid.alloy), share(order.paid.fuel))
    }

    fun quoteRepair(
        world: WorldState,
        actor: EntityId,
        shipId: EntityId,
        kind: EmergencyOrderKind,
        helperShipId: EntityId? = null,
    ): Quote<EmergencyPlan> = when (kind) {
        EmergencyOrderKind.ONBOARD_JURY_RIG -> quoteOnboardRepair(world, actor, shipId)
        EmergencyOrderKind.PELTA_EMERGENCY -> quotePeltaRepair(world, actor, shipId, helperShipId)
        EmergencyOrderKind.FIELD_REPAIR -> quoteFieldRepair(world, actor, shipId)
        else -> Quote.Blocked(Rejection.INVALID)
    }

    fun configureAutoRepair(world: WorldState, order: EmergencyCommand.ConfigureAutoRepair): OrderResult {
        val fleet = world.fleetsById[order.fleetId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!world.canCommand(order.actor, fleet)) return OrderResult.Refused(Rejection.AUTHORITY)
        if (order.policy.maxCreditsPerIncident < 0L || order.policy.minCreditReserve < 0L) return OrderResult.Refused(Rejection.INVALID)
        val sanitized = order.policy.copy(
            maxCreditsPerIncident = order.policy.maxCreditsPerIncident.coerceAtMost(500_000L),
            minCreditReserve = order.policy.minCreditReserve.coerceAtMost(500_000L),
        )
        val updated = world.copy(
            autoRepairPolicies = world.autoRepairPolicies + (fleet.id to sanitized),
        ).recordEvent(
            EventKind.READINESS, order.id, fleet.name,
            if (sanitized.enabled) "Auto-Notreparatur aktiviert (Budget ${sanitized.maxCreditsPerIncident} Cr, Reserve ${sanitized.minCreditReserve} Cr, ${sanitized.priority.label})"
            else "Auto-Notreparatur deaktiviert",
            setOf(order.actor), setOfNotNull(fleet.organizationId), fleet.systemId,
        )
        return OrderResult.Applied(updated)
    }

    /**
     * Hourly optional auto emergency repair per fleet.
     * Old saves have an empty policy map (enabled = false by default) and are NEVER charged unexpectedly.
     */
    fun tickAutoRepair(world: WorldState): WorldState {
        if (world.autoRepairPolicies.isEmpty()) return world
        var next = world
        for ((fleetId, policy) in world.autoRepairPolicies) {
            if (!policy.enabled) continue
            val lastH = policy.lastTriggeredHour
            if (lastH != null && next.hour - lastH < 24L) continue
            val fleet = next.fleetsById[fleetId] ?: continue
            if (fleet.voyage != null || next.inBattle(fleet)) continue
            if (next.emergencyOrders.any { it.fleetId == fleet.id && it.status == EmergencyOrderStatus.ACTIVE }) continue
            val actor = next.playerId.takeIf { next.canCommand(it, fleet) } ?: continue
            val blockedShips = next.shipsByFleet[fleet.id].orEmpty().filter {
                it.condition < JumpThresholds.MIN_HULL ||
                    it.systems.engines < JumpThresholds.MIN_ENGINES ||
                    it.systems.hyperdrive < JumpThresholds.MIN_HYPERDRIVE
            }
            if (blockedShips.isEmpty()) continue
            val shipId = blockedShips.first().id

            val candidates = buildList<Pair<EmergencyCommand, EmergencyPlan>> {
                val pelta = quotePeltaRepair(next, actor, shipId)
                val onboard = quoteOnboardRepair(next, actor, shipId)
                val tow = if (policy.allowPaidTow) quoteTowSalvage(next, actor, shipId) else Quote.Blocked(Rejection.AUTHORITY)
                val peltaPair = if (pelta is Quote.Available) EmergencyCommand.StartRepair(EntityId("cmd.autorep-${next.hour}-${next.nextId}"), actor, shipId, EmergencyOrderKind.PELTA_EMERGENCY, pelta.value.helperShipId) to pelta.value else null
                val onboardPair = if (onboard is Quote.Available) EmergencyCommand.StartRepair(EntityId("cmd.autorep-${next.hour}-${next.nextId}"), actor, shipId, EmergencyOrderKind.ONBOARD_JURY_RIG) to onboard.value else null
                val towPair = if (tow is Quote.Available) EmergencyCommand.StartTow(EntityId("cmd.autotow-${next.hour}-${next.nextId}"), actor, shipId, tow.value.helperShipId, tow.value.targetSystemId) to tow.value else null
                when (policy.priority) {
                    RepairPriority.MOBILITY_FIRST, RepairPriority.HULL_FIRST -> {
                        peltaPair?.let(::add)
                        onboardPair?.let(::add)
                        towPair?.let(::add)
                    }
                    RepairPriority.CHEAPEST -> {
                        addAll(listOfNotNull(onboardPair, peltaPair, towPair).sortedBy { it.second.cost.credits })
                    }
                }
            }

            val factionCredits = next.account.balance.credits
            val chosen = candidates.firstOrNull { (_, plan) ->
                plan.cost.credits <= policy.maxCreditsPerIncident &&
                    (factionCredits - plan.cost.credits) >= policy.minCreditReserve
            } ?: continue

            val res = Simulation.dispatch(next, chosen.first)
            if (res is OrderResult.Applied) {
                next = res.world.copy(
                    autoRepairPolicies = res.world.autoRepairPolicies + (fleet.id to policy.copy(lastTriggeredHour = next.hour)),
                )
            }
        }
        return next
    }
}

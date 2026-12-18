package ascendancy.simulation

import ascendancy.model.*

sealed interface MilitaryCommandOrder : Order {
    data class DesignateFlagship(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
        val shipId: EntityId,
    ) : MilitaryCommandOrder

    data class SetFleetHierarchy(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
        val tier: FormationTier,
        val parentFleetId: EntityId? = null,
    ) : MilitaryCommandOrder

    data class InitializeCoreClones(
        override val id: EntityId,
        override val actor: EntityId,
        val formationId: EntityId? = null,
        val flagshipId: EntityId? = null,
    ) : MilitaryCommandOrder

    data class RecruitCoreClone(
        override val id: EntityId,
        override val actor: EntityId,
        val ctNumber: String,
        val callsign: String,
        val role: CloneRole,
        val formationId: EntityId? = null,
        val shipId: EntityId? = null,
    ) : MilitaryCommandOrder

    data class AssignClone(
        override val id: EntityId,
        override val actor: EntityId,
        val cloneId: EntityId,
        val formationId: EntityId? = null,
        val shipId: EntityId? = null,
    ) : MilitaryCommandOrder

    data class BuildStation(
        override val id: EntityId,
        override val actor: EntityId,
        val systemId: EntityId,
        val kind: StationKind,
        val name: String? = null,
    ) : MilitaryCommandOrder

    data class RepairStationShields(
        override val id: EntityId,
        override val actor: EntityId,
        val stationId: EntityId,
    ) : MilitaryCommandOrder

    data class RequestOrbitalSupport(
        override val id: EntityId,
        override val actor: EntityId,
        val fleetId: EntityId,
        val systemId: EntityId,
        val kind: OrbitalSupportKind,
    ) : MilitaryCommandOrder

    data class AssignQuarters(
        override val id: EntityId,
        override val actor: EntityId,
        val personId: EntityId,
        val shipId: EntityId? = null,
        val tier: QuartersTier,
    ) : MilitaryCommandOrder


    data class CreateTaskForce(
        override val id: EntityId,
        override val actor: EntityId,
        val name: String,
        val designation: String? = null,
        val homePortSystemId: EntityId,
        val commanderId: EntityId,
        val deputyId: EntityId? = null,
        val specialization: TaskForceSpecialization = TaskForceSpecialization.ASSAULT,
        val motto: String? = null,
        val emblem: TaskForceEmblem = TaskForceEmblem.REPUBLIC_CREST,
        val fleetIds: List<EntityId> = emptyList(),
        val formationIds: List<EntityId> = emptyList(),
        val coreMemberIds: List<EntityId> = emptyList(),
    ) : MilitaryCommandOrder

    data class RenameTaskForce(
        override val id: EntityId,
        override val actor: EntityId,
        val taskForceId: EntityId,
        val name: String,
        val designation: String? = null,
        val motto: String? = null,
        val emblem: TaskForceEmblem? = null,
    ) : MilitaryCommandOrder

    data class ReassignTaskForce(
        override val id: EntityId,
        override val actor: EntityId,
        val taskForceId: EntityId,
        val commanderId: EntityId? = null,
        val deputyId: EntityId? = null,
        val homePortSystemId: EntityId? = null,
        val status: TaskForceStatus? = null,
        val specialization: TaskForceSpecialization? = null,
        val fleetIds: List<EntityId>? = null,
        val formationIds: List<EntityId>? = null,
        val coreMemberIds: List<EntityId>? = null,
    ) : MilitaryCommandOrder

    data class MergeTaskForces(
        override val id: EntityId,
        override val actor: EntityId,
        val sourceTaskForceId: EntityId,
        val targetTaskForceId: EntityId,
    ) : MilitaryCommandOrder

    data class DissolveTaskForce(
        override val id: EntityId,
        override val actor: EntityId,
        val taskForceId: EntityId,
    ) : MilitaryCommandOrder

    data class GrantAward(
        override val id: EntityId,
        override val actor: EntityId,
        val recipientId: EntityId,
        val kind: AwardKind,
        val citation: String,
    ) : MilitaryCommandOrder
}

/** Real rule-based Military Command engine: fleet hierarchy, flagships, core clones, stations/shields, orbital support, quarters, awards. */
object MilitaryCommandDesk {
    private val CT_REGEX = Regex("^(CT|CC|ARC)-[0-9]{3,5}$")

    private fun hasMilitaryMandate(world: WorldState, actor: EntityId): Boolean =
        world.responsibilities(actor).any { it.military }

    private fun debitFaction(world: WorldState, factionId: EntityId, cost: Resources, reason: LedgerReason, orderId: EntityId): WorldState? {
        val free = world.rules.unlimitedResources && factionId == world.account.factionId
        if (free || cost == Resources(0, 0, 0)) return world
        val account = world.accountForFaction(factionId) ?: return null
        if (!account.balance.covers(cost)) return null
        return if (account.id == world.account.id) {
            world.booked(Resources(0, 0, 0) - cost, reason, orderId)
        } else {
            world.copy(accounts = world.accounts.map { if (it.id == account.id) it.copy(balance = it.balance - cost) else it })
        }
    }

    fun handle(world: WorldState, order: MilitaryCommandOrder): OrderResult = when (order) {
        is MilitaryCommandOrder.DesignateFlagship -> designateFlagship(world, order)
        is MilitaryCommandOrder.SetFleetHierarchy -> setFleetHierarchy(world, order)
        is MilitaryCommandOrder.InitializeCoreClones -> initializeCoreClones(world, order)
        is MilitaryCommandOrder.RecruitCoreClone -> recruitCoreClone(world, order)
        is MilitaryCommandOrder.AssignClone -> assignClone(world, order)
        is MilitaryCommandOrder.BuildStation -> buildStation(world, order)
        is MilitaryCommandOrder.RepairStationShields -> repairStationShields(world, order)
        is MilitaryCommandOrder.RequestOrbitalSupport -> requestOrbitalSupport(world, order)
        is MilitaryCommandOrder.AssignQuarters -> assignQuarters(world, order)
        is MilitaryCommandOrder.CreateTaskForce -> createTaskForce(world, order)
        is MilitaryCommandOrder.RenameTaskForce -> renameTaskForce(world, order)
        is MilitaryCommandOrder.ReassignTaskForce -> reassignTaskForce(world, order)
        is MilitaryCommandOrder.MergeTaskForces -> mergeTaskForces(world, order)
        is MilitaryCommandOrder.DissolveTaskForce -> dissolveTaskForce(world, order)
        is MilitaryCommandOrder.GrantAward -> grantAward(world, order)
    }

    private fun designateFlagship(world: WorldState, order: MilitaryCommandOrder.DesignateFlagship): OrderResult {
        val fleet = world.fleetsById[order.fleetId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!world.canCommand(order.actor, fleet)) return OrderResult.Refused(Rejection.AUTHORITY)
        val ship = world.ships.singleOrNull { it.id == order.shipId && it.fleetId == fleet.id }
            ?: return OrderResult.Refused(Rejection.INVALID)
        if (ship.tender) return OrderResult.Refused(Rejection.SUPPORT_ONLY)
        val updated = world.copy(
            fleets = world.fleets.map { if (it.id == fleet.id) it.copy(flagshipId = ship.id) else it },
        ).recordEvent(
            EventKind.READINESS, order.id, fleet.name, "${ship.name} als Flaggschiff bestimmt",
            setOf(order.actor), setOfNotNull(fleet.organizationId), fleet.systemId,
        )
        return OrderResult.Applied(updated)
    }

    private fun setFleetHierarchy(world: WorldState, order: MilitaryCommandOrder.SetFleetHierarchy): OrderResult {
        val fleet = world.fleetsById[order.fleetId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!world.canCommand(order.actor, fleet)) return OrderResult.Refused(Rejection.AUTHORITY)
        val parent = order.parentFleetId?.let { pid ->
            val pf = world.fleetsById[pid] ?: return OrderResult.Refused(Rejection.INVALID)
            if (pf.id == fleet.id || pf.factionId != fleet.factionId) return OrderResult.Refused(Rejection.INVALID)
            // Cycle guard
            var cur: EntityId? = pf.parentFleetId
            while (cur != null) {
                if (cur == fleet.id) return OrderResult.Refused(Rejection.INVALID)
                cur = world.fleetsById[cur]?.parentFleetId
            }
            pf
        }
        val updated = world.copy(
            fleets = world.fleets.map { if (it.id == fleet.id) it.copy(tier = order.tier, parentFleetId = parent?.id) else it },
        ).recordEvent(
            EventKind.READINESS, order.id, fleet.name,
            if (parent != null) "${fleet.name} (${order.tier.label}) unter ${parent.name} eingegliedert" else "${fleet.name} als ${order.tier.label} geführt",
            setOf(order.actor), setOfNotNull(fleet.organizationId), fleet.systemId,
        )
        return OrderResult.Applied(updated)
    }

    private fun initializeCoreClones(world: WorldState, order: MilitaryCommandOrder.InitializeCoreClones): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        if (world.clones.any { it.factionId == actor.factionId }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        val defaultFormation = order.formationId?.also { fid ->
            val f = world.formationsById[fid] ?: return OrderResult.Refused(Rejection.INVALID)
            if (f.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        } ?: world.groundFormations.firstOrNull { it.factionId == actor.factionId }?.id
        val defaultFlagship = order.flagshipId?.also { sid ->
            val s = world.ships.singleOrNull { it.id == sid } ?: return OrderResult.Refused(Rejection.INVALID)
            if (!world.canCommand(order.actor, world.fleet(s.fleetId))) return OrderResult.Refused(Rejection.AUTHORITY)
        } ?: world.fleets.firstOrNull { it.factionId == actor.factionId && world.canCommand(order.actor, it) }?.let { f ->
            f.flagshipId ?: world.shipsByFleet[f.id].orEmpty().firstOrNull { it.combatant }?.id
        }
        val roster = MilitaryCommandCatalog.defaultCoreClones(actor.factionId, defaultFormation, defaultFlagship)
        val updated = world.copy(clones = world.clones + roster).recordEvent(
            EventKind.READINESS, order.id, "Klonkader", "${roster.size} Kernklone dem Kommando zugeteilt",
            setOf(order.actor), emptySet(), actor.locationId,
        )
        return OrderResult.Applied(updated)
    }

    private fun recruitCoreClone(world: WorldState, order: MilitaryCommandOrder.RecruitCoreClone): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val factionClones = world.clones.filter { it.factionId == actor.factionId && it.status != CloneStatus.KIA }
        if (factionClones.size >= MilitaryCommandCatalog.MAX_CORE_CLONES) return OrderResult.Refused(Rejection.QUEUE_FULL)
        val ct = order.ctNumber.trim().uppercase()
        val callsign = order.callsign.trim()
        if (!CT_REGEX.matches(ct) || callsign.length !in 2..24 || callsign.any(Char::isISOControl)) {
            return OrderResult.Refused(Rejection.INVALID)
        }
        if (world.clones.any { it.ctNumber.equals(ct, true) }) {
            return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        }
        val formationId = order.formationId ?: world.groundFormations.firstOrNull { it.factionId == actor.factionId }?.id
        if (formationId != null) {
            val formation = world.formationsById[formationId] ?: return OrderResult.Refused(Rejection.INVALID)
            if (formation.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        } else if (order.shipId == null) {
            return OrderResult.Refused(Rejection.NOT_PRESENT)
        }
        if (order.shipId != null) {
            val ship = world.ships.singleOrNull { it.id == order.shipId } ?: return OrderResult.Refused(Rejection.INVALID)
            if (!world.canCommand(order.actor, world.fleet(ship.fleetId))) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        val cost = Resources(350, 0, 0)
        val debited = debitFaction(world, actor.factionId, cost, LedgerReason.GROUND_TRAINING, order.id)
            ?: return OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES)
        val cloneId = EntityId("clone.run.${debited.nextId}")
        val trooper = CloneTrooper(cloneId, ct, callsign, order.role, order.role.label, actor.factionId, formationId, order.shipId)
        var next = debited.copy(nextId = debited.nextId + 1, clones = debited.clones + trooper)
        next = next.recordEvent(EventKind.READINESS, order.id, "Klonkader", "$ct „$callsign“ (${order.role.label}) in den Kernkader aufgenommen", setOf(order.actor), emptySet(), actor.locationId)
        return OrderResult.Applied(next)
    }

    private fun assignClone(world: WorldState, order: MilitaryCommandOrder.AssignClone): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val clone = world.clones.singleOrNull { it.id == order.cloneId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (clone.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (clone.status == CloneStatus.KIA) return OrderResult.Refused(Rejection.INVALID)
        if (order.formationId != null) {
            val formation = world.formationsById[order.formationId] ?: return OrderResult.Refused(Rejection.INVALID)
            if (formation.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        if (order.shipId != null) {
            val ship = world.ships.singleOrNull { it.id == order.shipId } ?: return OrderResult.Refused(Rejection.INVALID)
            if (!world.canCommand(order.actor, world.fleet(ship.fleetId))) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        val updated = world.copy(
            clones = world.clones.map { if (it.id == clone.id) it.copy(formationId = order.formationId, shipId = order.shipId) else it },
        ).recordEvent(
            EventKind.READINESS, order.id, "${clone.ctNumber} „${clone.callsign}“", "Neu zugeteilt",
            setOf(order.actor), emptySet(), actor.locationId,
        )
        return OrderResult.Applied(updated)
    }

    private fun buildStation(world: WorldState, order: MilitaryCommandOrder.BuildStation): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val system = world.systemsById[order.systemId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (system.controllerId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (world.stations.count { it.systemId == system.id } >= 3) return OrderResult.Refused(Rejection.QUEUE_FULL)
        val cost = Resources(order.kind.credits, order.kind.alloy, 0)
        val debited = debitFaction(world, actor.factionId, cost, LedgerReason.COMMISSION, order.id)
            ?: return OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES)
        val stationId = EntityId("station.run.${debited.nextId}")
        val stationName = order.name?.trim()?.takeIf { it.length in 2..40 && it.none(Char::isISOControl) } ?: "${order.kind.label} ${system.name}"
        val instant = world.rules.unlimitedResources && actor.factionId == world.account.factionId
        val buildHours = if (instant) 0L else order.kind.buildHours
        val station = OrbitalStation(
            id = stationId,
            name = stationName,
            systemId = system.id,
            factionId = actor.factionId,
            kind = order.kind,
            hull = if (instant) 100 else 30,
            shieldGenerator = if (instant) 100 else 30,
            constructionRemainingHours = buildHours,
            constructionTotalHours = buildHours,
        )
        var next = debited.copy(nextId = debited.nextId + 1, stations = debited.stations + station)
        next = next.recordEvent(
            EventKind.PRODUCTION, order.id, system.name,
            if (instant) "$stationName errichtet" else "$stationName in Bau gegeben (${buildHours}h Bauzeit)",
            setOf(order.actor), emptySet(), system.id,
        )
        return OrderResult.Applied(next)
    }

    private fun repairStationShields(world: WorldState, order: MilitaryCommandOrder.RepairStationShields): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        val station = world.stations.singleOrNull { it.id == order.stationId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor) || station.factionId != actor.factionId || world.system(station.systemId).controllerId != actor.factionId) {
            return OrderResult.Refused(Rejection.AUTHORITY)
        }
        val missing = (100 - station.hull) + (100 - station.shieldGenerator)
        if (missing <= 0) return OrderResult.Refused(Rejection.INVALID)
        val cost = Resources(missing * 30L, (missing + 3L) / 4L, 0L)
        val debited = debitFaction(world, actor.factionId, cost, LedgerReason.REPAIR, order.id)
            ?: return OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES)
        var next = debited.copy(
            stations = debited.stations.map { if (it.id == station.id) it.copy(hull = 100, shieldGenerator = 100) else it },
        )
        next = next.recordEvent(EventKind.READINESS, order.id, station.name, "Stationshülle und Schildgenerator auf 100 % instand gesetzt", setOf(order.actor), emptySet(), station.systemId)
        return OrderResult.Applied(next)
    }

    private fun requestOrbitalSupport(world: WorldState, order: MilitaryCommandOrder.RequestOrbitalSupport): OrderResult {
        val fleet = world.fleetsById[order.fleetId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!world.canCommand(order.actor, fleet)) return OrderResult.Refused(Rejection.AUTHORITY)
        if (fleet.voyage != null) return OrderResult.Refused(Rejection.IN_TRANSIT)
        if (fleet.systemId != order.systemId) return OrderResult.Refused(Rejection.NOT_PRESENT)
        if (world.inBattle(fleet)) return OrderResult.Refused(Rejection.IN_BATTLE)
        val recentSupport = world.chronicle.recent.lastOrNull { ev ->
            ev.kind == EventKind.READINESS && ev.systemId == order.systemId &&
                (ev.effect.contains("Orbital") || ev.effect.contains("Schildunterdrückung")) &&
                world.hour - ev.hour < 6L
        }
        if (recentSupport != null) return OrderResult.Refused(Rejection.COOLDOWN)
        val warships = world.warships(fleet.id).filter { it.systems.weapons >= 30 && it.systems.ammo >= order.kind.ammoCostPct }
        if (warships.isEmpty()) return OrderResult.Refused(Rejection.SYSTEM_DAMAGED)
        val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else Resources(order.kind.credits, 0, 0)
        if (!free && !world.account.balance.covers(cost)) return OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES)

        val shooterIds = warships.map { it.id }.toSet()
        val updatedShips = world.ships.map {
            if (it.id in shooterIds) it.copy(systems = it.systems.copy(ammo = (it.systems.ammo - order.kind.ammoCostPct).coerceAtLeast(0))) else it
        }
        val updatedStations = if (order.kind == OrbitalSupportKind.SHIELD_SUPPRESSION || order.kind == OrbitalSupportKind.PRECISION_STRIKE) {
            world.stations.map {
                if (it.systemId == order.systemId && it.factionId != fleet.factionId) {
                    val dmg = if (order.kind == OrbitalSupportKind.SHIELD_SUPPRESSION) 35 else 20
                    it.copy(shieldGenerator = (it.shieldGenerator - dmg).coerceAtLeast(0), hull = (it.hull - 10).coerceAtLeast(0))
                } else it
            }
        } else world.stations
        val updatedFormations = world.groundFormations.map { f ->
            if (f.systemId != order.systemId || f.embarkedFleetId != null) f else when (order.kind) {
                OrbitalSupportKind.SUPPLY_DROP -> if (f.factionId == fleet.factionId) f.copy(supply = (f.supply + 25).coerceAtMost(100), readiness = (f.readiness + 8).coerceAtMost(100)) else f
                OrbitalSupportKind.MEDEVAC -> if (f.factionId == fleet.factionId) f.copy(morale = (f.morale + 12).coerceAtMost(100), wounded = (f.wounded - 10).coerceAtLeast(0)) else f
                OrbitalSupportKind.PRECISION_STRIKE -> if (f.factionId != fleet.factionId) f.copy(readiness = (f.readiness - 15).coerceAtLeast(10), morale = (f.morale - 10).coerceAtLeast(10)) else f
                OrbitalSupportKind.SHIELD_SUPPRESSION -> f
            }
        }
        var next = world.copy(ships = updatedShips, stations = updatedStations, groundFormations = updatedFormations)
        if (!free) next = next.booked(Resources(0, 0, 0) - cost, LedgerReason.BATTLE_UPKEEP, order.id)
        next = next.recordEvent(EventKind.READINESS, order.id, fleet.name, "${order.kind.label} über ${world.system(order.systemId).name} durchgeführt", setOf(order.actor), setOfNotNull(fleet.organizationId), order.systemId)
        return OrderResult.Applied(next)
    }

    private fun assignQuarters(world: WorldState, order: MilitaryCommandOrder.AssignQuarters): OrderResult {
        val person = world.peopleById[order.personId] ?: return OrderResult.Refused(Rejection.INVALID)
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (person.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (order.tier in setOf(QuartersTier.FLAGSHIP_SUITE, QuartersTier.COMMAND_CITADEL) && !hasMilitaryMandate(world, order.actor)) {
            return OrderResult.Refused(Rejection.AUTHORITY)
        }
        if (order.shipId != null) {
            val ship = world.ships.singleOrNull { it.id == order.shipId } ?: return OrderResult.Refused(Rejection.INVALID)
            if (world.fleet(ship.fleetId).factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        val free = world.rules.unlimitedResources && actor.factionId == world.account.factionId
        val cost = if (free) Resources(0, 0, 0) else Resources(order.tier.costCredits, 0, 0)
        if (!free && !world.account.balance.covers(cost)) return OrderResult.Refused(Rejection.INSUFFICIENT_RESOURCES)
        val assignment = QuartersAssignment(person.id, person.locationId, order.shipId, order.tier, order.tier.comfort)
        val stressDrop = (order.tier.comfort - 50).coerceAtLeast(0) / 5
        var next = world.copy(
            quarters = world.quarters.filterNot { it.personId == person.id } + assignment,
            people = world.people.map { if (it.id == person.id) it.copy(condition = it.condition.copy(stress = (it.condition.stress - stressDrop).coerceAtLeast(0))) else it },
        )
        if (!free && cost != Resources(0, 0, 0)) next = next.booked(Resources(0, 0, 0) - cost, LedgerReason.RESUPPLY, order.id)
        next = next.recordEvent(EventKind.PERSONNEL_RECORD, order.id, person.name, "${order.tier.label} bezogen (Komfort ${order.tier.comfort} %)", setOf(order.actor, person.id), emptySet(), person.locationId)
        return OrderResult.Applied(next)
    }

    private fun grantAward(world: WorldState, order: MilitaryCommandOrder.GrantAward): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        if (order.recipientId == order.actor) return OrderResult.Refused(Rejection.AUTHORITY)
        val citation = order.citation.trim()
        if (citation.length !in 3..160 || citation.any(Char::isISOControl)) return OrderResult.Refused(Rejection.INVALID)
        val clone = world.clones.singleOrNull { it.id == order.recipientId }
        val person = world.peopleById[order.recipientId]
        val recipientName = clone?.let { "${it.ctNumber} „${it.callsign}“" } ?: person?.name ?: return OrderResult.Refused(Rejection.INVALID)
        if (clone != null && clone.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (person != null && person.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (world.awards.any { it.recipientId == order.recipientId && it.kind == order.kind && it.citation.equals(citation, true) }) {
            return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        }
        val awardId = EntityId("award.run.${world.nextId}")
        val award = MilitaryAward(awardId, order.recipientId, recipientName, order.kind, citation, world.hour, order.actor)
        val updatedClones = if (clone != null) world.clones.map {
            if (it.id == clone.id) it.copy(morale = (it.morale + order.kind.moraleBonus).coerceAtMost(100), awards = it.awards + awardId) else it
        } else world.clones
        val next = world.copy(
            nextId = world.nextId + 1,
            clones = updatedClones,
            awards = world.awards + award,
        ).recordEvent(
            EventKind.READINESS, order.id, recipientName, "${order.kind.label} verliehen: $citation",
            setOfNotNull(order.actor, person?.id), emptySet(), actor.locationId,
        )
        return OrderResult.Applied(next)
    }

    /**
     * Auftrag 5.2: a core member marks existing personnel from a GroundFormation or from legal training.
     * Legal training is the clone cadre (InitializeCoreClones / RecruitCoreClone); a GroundFormation
     * contributes its commander, the only individual person the formation model records.
     * Any other person of the faction (civilians, officials) is not eligible.
     */
    fun eligibleCoreMembers(world: WorldState, factionId: EntityId): List<EntityId> {
        val clones = world.clones.filter { it.factionId == factionId && it.status != CloneStatus.KIA }.map { it.id }
        val commanders = world.groundFormations
            .filter { it.factionId == factionId }
            .mapNotNull { it.commanderId }
            .filter { world.peopleById[it]?.factionId == factionId }
        return (clones + commanders).distinct()
    }

    private fun validCoreMember(world: WorldState, factionId: EntityId, memberId: EntityId): Boolean =
        memberId in eligibleCoreMembers(world, factionId)

    private fun activeTaskForcesExcluding(world: WorldState, excludeId: EntityId? = null): List<TaskForce> =
        world.taskForces.filter { it.status != TaskForceStatus.DISSOLVED && it.id != excludeId }

    private fun createTaskForce(world: WorldState, order: MilitaryCommandOrder.CreateTaskForce): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val cleanName = order.name.trim()
        if (cleanName.length !in 2..40 || cleanName.any(Char::isISOControl)) return OrderResult.Refused(Rejection.INVALID)
        val homePort = world.systemsById[order.homePortSystemId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (homePort.controllerId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        val commander = world.peopleById[order.commanderId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (commander.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (order.deputyId != null) {
            val deputy = world.peopleById[order.deputyId] ?: return OrderResult.Refused(Rejection.INVALID)
            if (deputy.factionId != actor.factionId || deputy.id == commander.id) return OrderResult.Refused(Rejection.INVALID)
        }
        val fleets = order.fleetIds.distinct()
        val formations = order.formationIds.distinct()
        val members = order.coreMemberIds.distinct()
        for (fid in fleets) {
            val fl = world.fleetsById[fid] ?: return OrderResult.Refused(Rejection.INVALID)
            if (!world.canCommand(order.actor, fl)) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        for (gid in formations) {
            val fm = world.formationsById[gid] ?: return OrderResult.Refused(Rejection.INVALID)
            if (fm.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        // Core members must be real existing personnel/clones (no free soldiers)
        if (members.any { !validCoreMember(world, actor.factionId, it) }) return OrderResult.Refused(Rejection.INVALID)
        // Exclusive membership: no fleet, formation or core member may be double-counted across active task forces
        val activeOthers = activeTaskForcesExcluding(world)
        if (fleets.any { f -> activeOthers.any { f in it.fleetIds } }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        if (formations.any { g -> activeOthers.any { g in it.formationIds } }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        if (members.any { m -> activeOthers.any { m in it.coreMemberIds } }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)

        val tfId = EntityId("taskforce.run.${world.nextId}")
        val tf = TaskForce(
            id = tfId,
            name = cleanName,
            designation = order.designation?.trim()?.takeIf { it.isNotEmpty() && it.length <= 16 && it.none(Char::isISOControl) },
            factionId = actor.factionId,
            homePortSystemId = homePort.id,
            commanderId = commander.id,
            deputyId = order.deputyId,
            status = TaskForceStatus.ACTIVE,
            specialization = order.specialization,
            motto = order.motto?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 && it.none(Char::isISOControl) },
            emblem = order.emblem,
            fleetIds = fleets,
            formationIds = formations,
            coreMemberIds = members,
            createdHour = world.hour,
        )
        val updatedClones = world.clones.map { if (it.id in members) it.copy(taskForceName = cleanName) else it }
        val next = world.copy(
            nextId = world.nextId + 1,
            taskForces = world.taskForces + tf,
            clones = updatedClones,
        ).recordEvent(
            EventKind.READINESS, order.id, cleanName,
            "Einsatzverband $cleanName (${order.specialization.label}) aufgestellt",
            setOf(order.actor, commander.id), emptySet(), homePort.id,
        )
        return OrderResult.Applied(next)
    }

    private fun renameTaskForce(world: WorldState, order: MilitaryCommandOrder.RenameTaskForce): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val tf = world.taskForces.singleOrNull { it.id == order.taskForceId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (tf.factionId != actor.factionId || tf.status == TaskForceStatus.DISSOLVED) return OrderResult.Refused(Rejection.AUTHORITY)
        val cleanName = order.name.trim()
        if (cleanName.length !in 2..40 || cleanName.any(Char::isISOControl)) return OrderResult.Refused(Rejection.INVALID)
        val updated = tf.copy(
            name = cleanName,
            designation = order.designation?.trim()?.takeIf { it.isNotEmpty() && it.length <= 16 && it.none(Char::isISOControl) } ?: tf.designation,
            motto = order.motto?.trim()?.takeIf { it.isNotEmpty() && it.length <= 80 && it.none(Char::isISOControl) } ?: tf.motto,
            emblem = order.emblem ?: tf.emblem,
        )
        val next = world.copy(
            taskForces = world.taskForces.map { if (it.id == tf.id) updated else it },
            clones = world.clones.map { if (it.id in tf.coreMemberIds) it.copy(taskForceName = cleanName) else it },
        ).recordEvent(
            EventKind.READINESS, order.id, cleanName,
            "Einsatzverband umbenannt (${tf.name} -> $cleanName)",
            setOf(order.actor), emptySet(), tf.homePortSystemId,
        )
        return OrderResult.Applied(next)
    }

    private fun reassignTaskForce(world: WorldState, order: MilitaryCommandOrder.ReassignTaskForce): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val tf = world.taskForces.singleOrNull { it.id == order.taskForceId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (tf.factionId != actor.factionId || tf.status == TaskForceStatus.DISSOLVED) return OrderResult.Refused(Rejection.AUTHORITY)
        val newCmd = order.commanderId ?: tf.commanderId
        if (world.peopleById[newCmd]?.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        val newDep = order.deputyId ?: tf.deputyId
        if (newDep != null && (world.peopleById[newDep]?.factionId != actor.factionId || newDep == newCmd)) return OrderResult.Refused(Rejection.INVALID)
        val newPort = order.homePortSystemId ?: tf.homePortSystemId
        if (world.systemsById[newPort]?.controllerId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        val newFleets = (order.fleetIds ?: tf.fleetIds).distinct()
        val newFormations = (order.formationIds ?: tf.formationIds).distinct()
        val newMembers = (order.coreMemberIds ?: tf.coreMemberIds).distinct()
        for (fid in newFleets) {
            val fl = world.fleetsById[fid] ?: return OrderResult.Refused(Rejection.INVALID)
            if (!world.canCommand(order.actor, fl)) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        for (gid in newFormations) {
            val fm = world.formationsById[gid] ?: return OrderResult.Refused(Rejection.INVALID)
            if (fm.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        if (newMembers.any { !validCoreMember(world, actor.factionId, it) }) return OrderResult.Refused(Rejection.INVALID)
        val activeOthers = activeTaskForcesExcluding(world, tf.id)
        if (newFleets.any { f -> activeOthers.any { f in it.fleetIds } }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        if (newFormations.any { g -> activeOthers.any { g in it.formationIds } }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        if (newMembers.any { m -> activeOthers.any { m in it.coreMemberIds } }) return OrderResult.Refused(Rejection.ALREADY_EXISTS)

        val updated = tf.copy(
            commanderId = newCmd,
            deputyId = newDep,
            homePortSystemId = newPort,
            status = order.status ?: tf.status,
            specialization = order.specialization ?: tf.specialization,
            fleetIds = newFleets,
            formationIds = newFormations,
            coreMemberIds = newMembers,
        )
        val next = world.copy(
            taskForces = world.taskForces.map { if (it.id == tf.id) updated else it },
            clones = world.clones.map { c ->
                when {
                    c.id in newMembers -> c.copy(taskForceName = updated.name)
                    c.id in tf.coreMemberIds && c.id !in newMembers -> c.copy(taskForceName = null)
                    else -> c
                }
            },
        ).recordEvent(
            EventKind.READINESS, order.id, updated.name,
            "Einsatzverband neu gegliedert (${newFleets.size} Flotten, ${newFormations.size} Verbände, ${newMembers.size} Kernpersonal)",
            setOf(order.actor, newCmd), emptySet(), newPort,
        )
        return OrderResult.Applied(next)
    }

    private fun mergeTaskForces(world: WorldState, order: MilitaryCommandOrder.MergeTaskForces): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        if (order.sourceTaskForceId == order.targetTaskForceId) return OrderResult.Refused(Rejection.INVALID)
        val src = world.taskForces.singleOrNull { it.id == order.sourceTaskForceId } ?: return OrderResult.Refused(Rejection.INVALID)
        val dst = world.taskForces.singleOrNull { it.id == order.targetTaskForceId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (src.factionId != actor.factionId || dst.factionId != actor.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (src.status == TaskForceStatus.DISSOLVED || dst.status == TaskForceStatus.DISSOLVED) return OrderResult.Refused(Rejection.INVALID)
        val mergedFleets = (dst.fleetIds + src.fleetIds).distinct()
        val mergedFormations = (dst.formationIds + src.formationIds).distinct()
        val mergedMembers = (dst.coreMemberIds + src.coreMemberIds).distinct()
        val updatedList = world.taskForces.map { tf ->
            when (tf.id) {
                dst.id -> tf.copy(fleetIds = mergedFleets, formationIds = mergedFormations, coreMemberIds = mergedMembers)
                src.id -> tf.copy(status = TaskForceStatus.DISSOLVED, fleetIds = emptyList(), formationIds = emptyList(), coreMemberIds = emptyList())
                else -> tf
            }
        }
        val next = world.copy(
            taskForces = updatedList,
            clones = world.clones.map { if (it.id in mergedMembers) it.copy(taskForceName = dst.name) else it },
        ).recordEvent(
            EventKind.READINESS, order.id, dst.name,
            "Einsatzverband ${src.name} in ${dst.name} eingegliedert",
            setOf(order.actor), emptySet(), dst.homePortSystemId,
        )
        return OrderResult.Applied(next)
    }

    private fun dissolveTaskForce(world: WorldState, order: MilitaryCommandOrder.DissolveTaskForce): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        if (!hasMilitaryMandate(world, order.actor)) return OrderResult.Refused(Rejection.AUTHORITY)
        val tf = world.taskForces.singleOrNull { it.id == order.taskForceId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (tf.factionId != actor.factionId || tf.status == TaskForceStatus.DISSOLVED) return OrderResult.Refused(Rejection.AUTHORITY)
        val next = world.copy(
            taskForces = world.taskForces.map {
                if (it.id == tf.id) it.copy(status = TaskForceStatus.DISSOLVED, fleetIds = emptyList(), formationIds = emptyList(), coreMemberIds = emptyList()) else it
            },
            clones = world.clones.map { if (it.id in tf.coreMemberIds) it.copy(taskForceName = null) else it },
        ).recordEvent(
            EventKind.READINESS, order.id, tf.name,
            "Einsatzverband ${tf.name} aufgelöst — Einheiten und Personal freigegeben",
            setOf(order.actor), emptySet(), tf.homePortSystemId,
        )
        return OrderResult.Applied(next)
    }

    /** Station construction progress (event-driven elapsed hours) + daily Quarters comfort recovery. */
    fun tickStations(world: WorldState, elapsedHours: Long = 1L, previousHour: Long = (world.hour - elapsedHours).coerceAtLeast(0L)): WorldState {
        var next = world
        val dt = elapsedHours.coerceAtLeast(1L)
        if (next.stations.any { it.underConstruction }) {
            val completedNames = mutableListOf<Pair<String, EntityId>>()
            val progressed = next.stations.map { st ->
                if (!st.underConstruction) st
                else {
                    val rem = (st.constructionRemainingHours - dt).coerceAtLeast(0L)
                    if (rem == 0L) {
                        completedNames += st.name to st.systemId
                        st.copy(constructionRemainingHours = 0L, hull = 100, shieldGenerator = 100)
                    } else {
                        val total = st.constructionTotalHours.coerceAtLeast(1L)
                        val pct = ((total - rem) * 70L / total).toInt()
                        st.copy(
                            constructionRemainingHours = rem,
                            hull = (30 + pct).coerceIn(30, 99),
                            shieldGenerator = (30 + pct).coerceIn(30, 99),
                        )
                    }
                }
            }
            next = next.copy(stations = progressed)
            for ((stName, sysId) in completedNames) {
                next = next.recordEvent(
                    EventKind.PRODUCTION, EntityId("sys.station.${next.hour}"), stName,
                    "$stName fertiggestellt und einsatzbereit",
                    emptySet(), emptySet(), sysId,
                )
            }
        }
        // Daily Quarters comfort recovery (real ongoing gameplay effect)
        val crossedDay = next.hour / GalacticCalendar.DAY > previousHour / GalacticCalendar.DAY
        if (crossedDay && next.quarters.isNotEmpty()) {
            val byPerson = next.quarters.associateBy { it.personId }
            val restedPeople = next.people.map { p ->
                val q = byPerson[p.id] ?: return@map p
                if (p.locationId != q.systemId && q.shipId == null) return@map p
                val relief = (q.comfort / 20).coerceAtLeast(1)
                if (p.condition.stress <= 0) p else p.copy(condition = p.condition.copy(stress = (p.condition.stress - relief).coerceAtLeast(0)))
            }
            next = next.copy(people = restedPeople)
        }
        return next
    }
}

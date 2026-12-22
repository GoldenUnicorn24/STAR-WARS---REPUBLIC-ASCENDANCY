package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/** Converts a typed HoloNet proposal to the same order used by the fleet interface. */
internal object HolocommBridge {
    fun order(world: WorldState, proposal: ChatProposal, id: EntityId): Order? = when (proposal.kind) {
        ProposalKind.SUPPLY, ProposalKind.REPAIR, ProposalKind.CREW -> {
            val care = when (proposal.kind) {
                ProposalKind.REPAIR -> Care.REPAIR
                ProposalKind.CREW -> Care.CREW
                else -> Care.SUPPLY
            }
            val ships = world.shipsByFleet[proposal.subject].orEmpty()
                .ifEmpty { world.ships.filter { it.id == proposal.subject } }
                .filter { needs(it, care) }
            BulkRules.fitting(world, ships, care).map { it.id }.toSet().takeIf { it.isNotEmpty() }
                ?.let { BulkOrder.Maintenance(id, world.playerId, it, care) }
        }
        ProposalKind.MISSION -> if (proposal.mission != null && proposal.target != null) {
            MilitaryOrder.IssueMission(id, world.playerId, proposal.subject, proposal.mission!!, proposal.target!!)
        } else null
        ProposalKind.SERVICE -> proposal.service?.let { kind -> proposal.hour?.let { hour -> ServiceOrder.Plan(id, world.playerId, proposal.subject, kind, hour, proposal.focus) } }
        ProposalKind.TASK -> proposal.task?.let { kind -> proposal.target?.let { target -> proposal.leader?.let { leader ->
            StaffOrder.Assign(id, world.playerId, kind, proposal.subject, target, leader, proposal.approach ?: StaffApproach.SWIFT) } } }
        ProposalKind.MEETING, ProposalKind.REINFORCE -> null
    }

    fun needs(ship: Ship, care: Care) = when (care) {
        Care.SUPPLY -> ship.stock < 98
        Care.REPAIR -> ship.damage > 0
        Care.CREW -> ship.missingCrew > 0
    }

    fun dispatch(world: WorldState, planned: ScheduledHoloMission): OrderResult =
        Simulation.dispatch(world, MilitaryOrder.IssueMission(
            planned.id, world.playerId, planned.fleetId, planned.mission, planned.systemId,
        ))
}

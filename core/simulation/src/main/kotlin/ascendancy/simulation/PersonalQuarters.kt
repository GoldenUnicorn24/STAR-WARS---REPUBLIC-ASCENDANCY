package ascendancy.simulation

import ascendancy.model.*

object PersonalQuarters {
    enum class Kind { CABIN, BARRACKS, JEDI, COMMAND, CIVIL }

    data class Room(val name: String, val kind: Kind, val recovery: Int)

    fun current(world: WorldState, id: EntityId): Room? {
        val person = world.peopleById[id] ?: return null
        if (id in world.captivity || world.travelling(id)) return null
        val assigned = world.quarters.firstOrNull { q ->
            q.personId == id && if (q.shipId == null) q.systemId == person.locationId && person.aboard == null
            else world.ships.firstOrNull { it.id == q.shipId }?.fleetId == person.aboard && person.aboard != null
        }
        if (assigned != null) {
            val kind = when (assigned.tier) {
                QuartersTier.BARRACKS -> Kind.BARRACKS
                QuartersTier.OFFICER_CABIN, QuartersTier.FLAGSHIP_SUITE -> Kind.CABIN
                QuartersTier.COMMAND_CITADEL -> Kind.COMMAND
            }
            return Room(assigned.tier.label, kind, 12 + assigned.comfort / 10)
        }

        // The own flat, for the player and for whoever lives there with them.
        world.home.residence?.takeIf { it.systemId == person.locationId && person.aboard == null && (id == world.playerId || world.home.household?.personId == id) }?.let { return Room(it.kind.label, Kind.CIVIL, it.kind.recovery) }

        val rank = ServicePosts.rank(world, id)
        if (person.aboard != null) {
            return if (rank == null || rank.level < 2) Room("Bordunterkunft", Kind.BARRACKS, 12)
            else Room("Schiffskabine", Kind.CABIN, 16)
        }
        val organizations = world.membershipsByPerson[id].orEmpty().mapNotNull { world.organizationsById[it.organizationId] }
        return when {
            organizations.any { it.id.value == "org.jedi" && it.systemId == person.locationId } -> Room("Quartier im Jedi-Tempel", Kind.JEDI, 18)
            world.appointmentsByPerson[id].orEmpty().filter { it.active(world.hour) }
                .mapNotNull { world.positionsById[it.positionId] }
                .any { it.kind == PositionKind.LEAD && world.organizationsById[it.organizationId]?.systemId == person.locationId } ->
                Room("Kommandoquartier", Kind.COMMAND, 18)
            rank != null -> Room("Militärische Unterkunft", Kind.BARRACKS, 12)
            else -> Room(if (person.locationId == person.origin) "Apartment" else "Gästeunterkunft", Kind.CIVIL, 14)
        }
    }

    fun restBlock(world: WorldState, id: EntityId): Rejection? {
        val person = world.peopleById[id] ?: return Rejection.INVALID
        if (current(world, id) == null) return Rejection.NOT_PRESENT
        if (person.aboard?.let { world.fleetsById[it] }?.let(world::inBattle) == true) return Rejection.IN_BATTLE
        if (person.lastTrainingHour?.let { world.hour - it < 24 } == true) return Rejection.COOLDOWN
        return null
    }
}

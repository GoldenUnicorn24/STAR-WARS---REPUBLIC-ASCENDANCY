package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class EntityId(val value: String)

@Serializable
@JvmInline
value class AssetId(val value: String)

@Serializable
enum class Permission {
    ISSUE_FLIGHT_ORDERS, COMMISSION_SHIP, APPOINT, RECOMMEND, ADMIT_MEMBER, ESTABLISH_ORGANIZATION, GRANT_MANDATE,
}

@Serializable
enum class Allegiance { REPUBLIC, SEPARATIST, NEUTRAL }

@Serializable
data class Faction(val id: EntityId, val name: String, val allegiance: Allegiance)

@Serializable
data class Role(val id: EntityId, val name: String, val permissions: Set<Permission>)

@Serializable
data class Appointment(
    val id: EntityId,
    val personId: EntityId,
    val factionId: EntityId,
    val roleId: EntityId,
    val positionId: EntityId? = null,
    val startsHour: Long = 0,
    val endsHour: Long? = null,
) {
    fun active(hour: Long) = startsHour <= hour && (endsHour == null || hour < endsHour)
}

@Serializable
data class Person(
    val id: EntityId,
    val name: String,
    val origin: EntityId,
    val age: Int,
    val pronouns: String,
    val duty: String,
    val factionId: EntityId,
    val portrait: AssetId? = null,
    val gender: String = "",
    val locationId: EntityId = origin,
    val birthHour: Long? = null,
    val knownCharacter: Boolean = false,
    val important: Boolean = false,
    val skills: CharacterSkills = CharacterSkills(),
    val personality: CharacterPersonality = CharacterPersonality(),
    val condition: CharacterCondition = CharacterCondition(),
    val goals: List<CharacterGoal> = emptyList(),
    val memories: List<CharacterMemory> = emptyList(),
    val accountId: EntityId? = null,
    val lastTrainingHour: Long? = null,
)

@Serializable
data class StarSystem(
    val id: EntityId,
    val name: String,
    val region: String,
    val ownerId: EntityId,
    val controllerId: EntityId,
    val mapX: Int,
    val mapY: Int,
    val description: String,
    val artwork: AssetId? = null,
    val sectorId: EntityId? = null,
    val strategicValue: Int = 50,
    val reference: String? = null,
    val economy: LocalEconomy? = null,
)

@Serializable
data class Route(
    val id: EntityId,
    val from: EntityId,
    val to: EntityId,
    val hours: Int,
)

@Serializable
data class Resources(val credits: Long, val alloy: Long, val fuel: Long) {
    operator fun plus(other: Resources) =
        Resources(
            Math.addExact(credits, other.credits),
            Math.addExact(alloy, other.alloy),
            Math.addExact(fuel, other.fuel),
        )

    operator fun minus(other: Resources) =
        Resources(
            Math.subtractExact(credits, other.credits),
            Math.subtractExact(alloy, other.alloy),
            Math.subtractExact(fuel, other.fuel),
        )

    fun covers(other: Resources) =
        credits >= other.credits && alloy >= other.alloy && fuel >= other.fuel
}

@Serializable
data class Account(
    val id: EntityId,
    val factionId: EntityId,
    val balance: Resources,
    val ownerId: EntityId? = null,
)

@Serializable
data class LedgerEntry(
    val id: EntityId,
    val accountId: EntityId,
    val hour: Long,
    val change: Resources,
    val reason: LedgerReason,
    val sourceId: EntityId?,
)

@Serializable
enum class LedgerReason { REPAIR, RESUPPLY, COMMISSION, DEPARTURE, DAILY_ALLOCATION, DISRUPTION, RELIEF }

@Serializable
data class Hull(
    val id: EntityId,
    val name: String,
    val specification: String,
    val cost: Resources,
    val buildHours: Int,
    val artwork: AssetId,
)

@Serializable
data class Ship(
    val id: EntityId,
    val name: String,
    val hullId: EntityId,
    val fleetId: EntityId,
    val commanderId: EntityId?,
    val condition: Int,
    val commissionedHour: Long,
    val systems: ShipSystems = ShipSystems.initial(hullId, condition),
)

@Serializable
data class Voyage(
    val id: EntityId,
    val legs: List<EntityId>,
    val departureHour: Long,
    val arrivalHour: Long,
)

@Serializable
data class Fleet(
    val id: EntityId,
    val name: String,
    val factionId: EntityId,
    val systemId: EntityId,
    val voyage: Voyage? = null,
    val organizationId: EntityId? = null,
    val tier: FormationTier = FormationTier.TASK_FORCE,
)

@Serializable
data class Shipyard(
    val id: EntityId,
    val name: String,
    val systemId: EntityId,
    val factionId: EntityId,
    val supervisorId: EntityId,
    val organizationId: EntityId? = null,
)

@Serializable
data class BuildOrder(
    val id: EntityId,
    val shipyardId: EntityId,
    val hullId: EntityId,
    val paid: Resources,
    val startHour: Long,
    val readyHour: Long,
    val repairOf: EntityId? = null,
)

@Serializable
enum class DispatchKind { NAVAL, BRIEFING, DEPARTURE, ARRIVAL, ORDER, COMMISSIONED, DISRUPTION, RELIEF, COMMERCE }

@Serializable
data class Dispatch(
    val id: EntityId,
    val hour: Long,
    val kind: DispatchKind,
    val subjectId: EntityId,
    val systemId: EntityId? = null,
    val detail: String? = null,
    val causeId: EntityId? = null,
    val participants: Set<EntityId> = emptySet(),
)

@Serializable
enum class CorridorStatus { WATCH, DISRUPTED, SECURED }

@Serializable
data class Corridor(
    val id: EntityId,
    val systemId: EntityId,
    val status: CorridorStatus,
    val disruptionHour: Long,
)

@Serializable
data class CommanderPortrait(val jpegBase64: String)

@Serializable
data class WorldState(
    val contentVersion: Int,
    val seed: Long,
    val hour: Long,
    val nextId: Long,
    val playerId: EntityId,
    val portrait: CommanderPortrait? = null,
    val factions: List<Faction>,
    val roles: List<Role>,
    val people: List<Person>,
    val appointments: List<Appointment>,
    val systems: List<StarSystem>,
    val routes: List<Route>,
    val account: Account,
    val ledger: List<LedgerEntry>,
    val hulls: List<Hull>,
    val fleets: List<Fleet>,
    val ships: List<Ship>,
    val shipyards: List<Shipyard>,
    val orders: List<BuildOrder>,
    val dispatches: List<Dispatch>,
    val corridor: Corridor,
    val acceptedCommands: Set<EntityId> = emptySet(),
    val dailyNpcCommands: Set<EntityId> = emptySet(),
    val rules: RuleProfile = RuleProfile(),
    val organizations: List<Organization> = emptyList(),
    val memberships: List<OrganizationMembership> = emptyList(),
    val ranks: List<Rank> = emptyList(),
    val positions: List<Position> = emptyList(),
    val applications: List<Application> = emptyList(),
    val recommendations: List<Recommendation> = emptyList(),
    val delegations: List<Delegation> = emptyList(),
    val relationships: List<Relationship> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val contracts: List<Contract> = emptyList(),
    val sectors: List<Sector> = emptyList(),
    val bodies: List<CelestialBody> = emptyList(),
    val facilities: List<Facility> = emptyList(),
    val chronicle: Chronicle = Chronicle(),
    val archivedLedger: Resources = Resources(0, 0, 0),
    val archivedCommerceReports: Long = 0,
) {
    val peopleById by lazy { people.associateBy { it.id } }
    val organizationsById by lazy { organizations.associateBy { it.id } }
    val positionsById by lazy { positions.associateBy { it.id } }
    val rolesById by lazy { roles.associateBy { it.id } }
    val ranksById by lazy { ranks.associateBy { it.id } }
    val systemsById by lazy { systems.associateBy { it.id } }
    val fleetsById by lazy { fleets.associateBy { it.id } }
    val yardsById by lazy { shipyards.associateBy { it.id } }
    val hullsById by lazy { hulls.associateBy { it.id } }
    val shipsByFleet by lazy { ships.groupBy { it.fleetId } }
    val membershipsByPerson by lazy { memberships.groupBy { it.personId } }
    val appointmentsByPerson by lazy { appointments.groupBy { it.personId } }
    val appointmentsByPosition by lazy { appointments.filter { it.active(hour) }.associateBy { it.positionId } }
    val relationshipsByPerson by lazy { relationships.groupBy { it.from } }
    val ordersByYard by lazy { orders.associateBy { it.shipyardId } }
    val routesBySystem by lazy { routes.flatMap { listOf(it.from to it, it.to to it) }.groupBy({ it.first }, { it.second }) }

    val player get() = peopleById.getValue(playerId)
    val playerFaction get() = factions.first { it.id == player.factionId }

    fun system(id: EntityId) = systemsById.getValue(id)
    fun fleet(id: EntityId) = fleetsById.getValue(id)
    fun hull(id: EntityId) = hullsById.getValue(id)

    fun withinOrganization(organizationId: EntityId, ancestorId: EntityId): Boolean {
        var current: EntityId? = organizationId
        repeat(organizations.size) {
            val id = current ?: return false
            if (id == ancestorId) return true
            current = organizationsById[id]?.parentId
        }
        return false
    }

    /** Direct authority. A grant cannot extend the authority of the appointment issuing it. */
    fun hasMandate(actorId: EntityId, organizationId: EntityId, permission: Permission): Boolean {
        if (actorId !in peopleById || organizationId !in organizationsById) return false
        return appointmentsByPerson[actorId].orEmpty().any { appointment ->
            val position = positionsById[appointment.positionId] ?: return@any false
            appointment.active(hour) && permission in rolesById[appointment.roleId]?.permissions.orEmpty() &&
                membershipsByPerson[actorId].orEmpty().any { membership ->
                    val required = ranksById[position.requiredRankId]
                    val held = ranksById[membership.rankId]
                    membership.organizationId == position.organizationId &&
                        (required == null || held?.track == required.track && held.level >= required.level)
                } &&
                (position.organizationId == organizationId ||
                    position.coversChildren && withinOrganization(organizationId, position.organizationId))
        }
    }

    fun hasAuthority(actorId: EntityId, organizationId: EntityId, permission: Permission): Boolean =
        hasMandate(actorId, organizationId, permission) || delegations.any {
            it.granteeId == actorId && it.organizationId == organizationId && it.permission == permission &&
                hour in it.startsHour until it.endsHour && hasMandate(it.grantorId, organizationId, permission) &&
                hasMandate(it.grantorId, organizationId, Permission.GRANT_MANDATE) &&
                appointmentsByPerson[actorId].orEmpty().any { assignment ->
                    val position = positionsById[assignment.positionId]
                    assignment.active(hour) && position?.organizationId == organizationId &&
                        position.kind == PositionKind.DEPUTY
                }
        }

    fun canCommand(actorId: EntityId, fleet: Fleet) =
        fleet.organizationId?.let { hasAuthority(actorId, it, Permission.ISSUE_FLIGHT_ORDERS) } == true

    fun canCommission(actorId: EntityId, yard: Shipyard) =
        yard.organizationId?.let { hasAuthority(actorId, it, Permission.COMMISSION_SHIP) } == true

}

data class CommanderDraft(
    val name: String,
    val origin: EntityId,
    val age: Int,
    val pronouns: String,
    val portrait: CommanderPortrait? = null,
    val role: StartingRole = StartingRole.COMMANDER,
    val rules: RuleProfile = RuleProfile(),
    val gender: String = "",
)

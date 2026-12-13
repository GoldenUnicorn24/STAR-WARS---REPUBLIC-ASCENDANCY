package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class EntityId(val value: String)

@Serializable
@JvmInline
value class AssetId(val value: String)

@Serializable
enum class Permission { ISSUE_FLIGHT_ORDERS, COMMISSION_SHIP }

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
)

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
data class Account(val id: EntityId, val factionId: EntityId, val balance: Resources)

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
enum class LedgerReason { COMMISSION, DEPARTURE, DAILY_ALLOCATION, DISRUPTION, RELIEF }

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
)

@Serializable
data class Shipyard(
    val id: EntityId,
    val name: String,
    val systemId: EntityId,
    val factionId: EntityId,
    val supervisorId: EntityId,
)

@Serializable
data class BuildOrder(
    val id: EntityId,
    val shipyardId: EntityId,
    val hullId: EntityId,
    val paid: Resources,
    val startHour: Long,
    val readyHour: Long,
)

@Serializable
enum class DispatchKind { BRIEFING, DEPARTURE, ARRIVAL, ORDER, COMMISSIONED, DISRUPTION, RELIEF, COMMERCE }

@Serializable
data class Dispatch(
    val id: EntityId,
    val hour: Long,
    val kind: DispatchKind,
    val subjectId: EntityId,
    val systemId: EntityId? = null,
    val detail: String? = null,
    val causeId: EntityId? = null,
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
) {
    val player get() = people.first { it.id == playerId }
    val playerFaction get() = factions.first { it.id == player.factionId }

    fun system(id: EntityId) = systems.first { it.id == id }
    fun fleet(id: EntityId) = fleets.first { it.id == id }
    fun hull(id: EntityId) = hulls.first { it.id == id }

    fun hasPermission(actorId: EntityId, factionId: EntityId, permission: Permission): Boolean {
        return appointments.any { appointment ->
            appointment.personId == actorId && appointment.factionId == factionId &&
                roles.any { it.id == appointment.roleId && permission in it.permissions }
        }
    }
}

data class CommanderDraft(
    val name: String,
    val origin: EntityId,
    val age: Int,
    val pronouns: String,
    val portrait: CommanderPortrait? = null,
)

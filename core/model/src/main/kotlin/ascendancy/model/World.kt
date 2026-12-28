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
    COMMAND_GROUND, TRAIN_TROOPS,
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
    /** Looks after the post of somebody who is held by the enemy. Ends when they are back on duty. */
    val actingFor: EntityId? = null,
) {
    fun active(hour: Long) = startsHour <= hour && (endsHour == null || hour < endsHour)
}

@Serializable
data class BiographyEntry(
    val yearLabel: String,
    val ageLabel: String,
    val chapter: String,
    val title: String,
    val summary: String,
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
    val biologicalAge: Int? = null,
    val isClone: Boolean = false,
    val originTrack: String? = null,
    val biography: List<BiographyEntry> = emptyList(),
    /** Fleet the person travels with. Their location follows that fleet. */
    val aboard: EntityId? = null,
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
    val orbitalControllerId: EntityId? = null,
    val occupied: Boolean = false,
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
enum class LedgerReason {
    REPAIR, RESUPPLY, COMMISSION, DEPARTURE, DAILY_ALLOCATION, DISRUPTION, RELIEF,
    REFUND, CREW_REPLACEMENT, SQUADRON, GROUND_TRAINING, BATTLE_UPKEEP,
    MISSION_GRANT, BUILDUP_GRANT, TRADE, MEDIATION,
    /** Since format 17: works and their upkeep, exercises, what the player decided to pay, cargo taken in battle. */
    WORKS, EXERCISE, DECISION, SEIZED,
}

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
    /** Goods for the fleet. Only supply ships have a store. */
    val stores: Stores? = null,
    /** Routine maintenance that has come up, 0 to 100. No damage: it costs some fuel and is worked off at a base or by a supply ship. */
    val wear: Int = 0,
    val history: List<DamageEntry> = emptyList(),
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
    val autoSupply: Boolean = true,
    val supply: SupplyNote? = null,
    val flagshipId: EntityId? = null,
    val parentFleetId: EntityId? = null,
)

@Serializable
data class Shipyard(
    val id: EntityId,
    val name: String,
    val systemId: EntityId,
    val factionId: EntityId,
    val supervisorId: EntityId,
    val organizationId: EntityId? = null,
    val slots: Int = 1,
    val maxQueue: Int = slots + 3,
    /** Finished craft in the depot, by type. The only source for machines that a squadron has lost. */
    val spares: Map<EntityId, Int> = emptyMap(),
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
    val status: OrderStatus = OrderStatus.ACTIVE,
    val priority: Int = 0,
    val totalHours: Int = (readyHour - startHour).toInt().coerceAtLeast(1),
    val squadronClassId: EntityId? = null,
    val accountId: EntityId? = null,
    /** Single craft for the depot instead of a new squadron. */
    val spares: Int = 0,
    /** Organization that ordered the ship at a yard of somebody else and takes it over. */
    val recipient: EntityId? = null,
    /** Hours in which the work stood still: rest days, an accident, a strike. They come on top of the building time. */
    val heldHours: Int = 0,
)

@Serializable
enum class DispatchKind {
    NAVAL, BRIEFING, DEPARTURE, ARRIVAL, ORDER, COMMISSIONED, DISRUPTION, RELIEF, COMMERCE,
    BATTLE, GROUND_OP, SQUADRON, TRAINING, MISSION, ENCOUNTER, ROUTINE, CUSTODY, OPERATION,
}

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
enum class RepairPriority(val label: String) {
    MOBILITY_FIRST("Beweglichkeit zuerst"),
    HULL_FIRST("Hülle zuerst"),
    CHEAPEST("Günstigste Option"),
}

/** Optional per-fleet automatic emergency repair policy. Defaults to disabled so old saves are never charged unexpectedly. */
@Serializable
data class AutoEmergencyRepairPolicy(
    val enabled: Boolean = false,
    val maxCreditsPerIncident: Long = 1_500L,
    val minCreditReserve: Long = 2_000L,
    val priority: RepairPriority = RepairPriority.MOBILITY_FIRST,
    val allowPaidTow: Boolean = false,
    val lastTriggeredHour: Long? = null,
)

@Serializable
data class WorldState(
    val contentVersion: Int,
    val seed: Long,
    val hour: Long,
    val nextId: Long,
    val playerId: EntityId,
    val portrait: CommanderPortrait? = null,
    val service: ServiceRecord = ServiceRecord(),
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
    val squadrons: List<AirGroup> = emptyList(),
    val missions: List<FleetMission> = emptyList(),
    val battles: List<SpaceBattle> = emptyList(),
    val battleReports: List<BattleReport> = emptyList(),
    val groundFormations: List<GroundFormation> = emptyList(),
    val trainingOrders: List<TrainingOrder> = emptyList(),
    val groundOperations: List<GroundOperation> = emptyList(),
    val groundReports: List<GroundReport> = emptyList(),
    val circle: CircleMode = CircleMode.DYNAMIC,
    val encounters: List<Encounter> = emptyList(),
    val journeys: List<Journey> = emptyList(),
    /** Imported pictures of people other than the player. Local to this campaign. */
    val portraits: Map<EntityId, CommanderPortrait> = emptyMap(),
    val standingOrders: List<StandingOrder> = emptyList(),
    val tactical: TacticalSession? = null,
    val ground: GroundSession? = null,
    val custody: List<CustodyRecord> = emptyList(),
    val jointOperations: List<JointOperation> = emptyList(),
    val story: LifeStory = LifeStory(),
    val wish: PostingWish? = null,
    /** One-time grants this campaign has received. They are never paid twice. */
    val grants: Set<String> = emptySet(),
    val commands: List<SectorCommand> = emptyList(),
    /** Orders the independent commands gave today. Counted apart from the decisions of single people. */
    val commandOrders: Set<EntityId> = emptySet(),
    val operations: List<CampaignRecord> = emptyList(),
    /** Systems whose orbit is held by the enemy of their controller, and since when. */
    val blockades: Map<EntityId, Long> = emptyMap(),
    val chats: List<Chat> = emptyList(),
    val rendezvous: List<Rendezvous> = emptyList(),
    val holonet: HoloSettings = HoloSettings(),
    val emergencyOrders: List<EmergencyOrder> = emptyList(),
    val autoRepairPolicies: Map<EntityId, AutoEmergencyRepairPolicy> = emptyMap(),
    val taskForces: List<TaskForce> = emptyList(),
    val clones: List<CloneTrooper> = emptyList(),
    val stations: List<OrbitalStation> = emptyList(),
    val quarters: List<QuartersAssignment> = emptyList(),
    val awards: List<MilitaryAward> = emptyList(),
    val mentoringLog: List<MentoringSession> = emptyList(),
    val mentorRelationships: List<MentorRelationship> = emptyList(),
    /** Official Day-1 (and later) assignments of companions by institutions. */
    val companionFullBody: CommanderPortrait? = null,
    val scheduledHoloMissions: List<ScheduledHoloMission> = emptyList(),
    val officialAssignments: List<ascendancy.model.assignment.OfficialAssignment> = emptyList(),
    val holoBroadcasts: List<HoloBroadcast> = emptyList(),
    /** Agreed duty with other people and the opening day. Everything else of the day is read from the systems it belongs to. */
    val servicePlan: ServicePlan = ServicePlan(),
    /** Tasks the staff carries out with single fleets, running ones and the last finished ones. */
    val staffTasks: List<StaffTask> = emptyList(),
    /** Matters that came up and wait for the player, and the last ones that are settled. */
    val affairs: List<Affair> = emptyList(),
    /** The committee of the player's side: members, motions, agreements and what the player is there. */
    val council: Council = Council(),
    /** Stories with several chapters, running ones and the last finished ones. */
    val tales: List<Tale> = emptyList(),
    /** When the player was last in a system in person. What is known about it is as old as that. */
    val visited: Map<EntityId, Long> = emptyMap(),
    /** Own remarks about systems, written by the player. */
    val systemNotes: Map<EntityId, String> = emptyMap(),
    /** The last or running application for the lead of the own organization. */
    val succession: Succession? = null,
    /** The player's own life beside the service: home, shared evenings, and what the people close to them want for themselves. */
    val home: HomeLife = HomeLife(),
    /** Staff, sequences, exercises, works, regional chains, the civil portfolio and the careers of others. New in 1.5. */
    val legacy: Legacy = Legacy(),
    /** Set only while an independent command acts: its own account pays instead of the one of its faction. Never part of a save. */
    @kotlinx.serialization.Transient val payer: EntityId? = null,
    /** Lookup tables that every copy of this world hands on, see [SharedIndexes]. No content of its own and never part of a save. */
    @kotlinx.serialization.Transient val shared: SharedIndexes = SharedIndexes(),
) {
    val commandsByOrganization by lazy { shared.of(SharedIndexes.Slot.COMMANDS_BY_ORGANIZATION, commands) { list -> list.associateBy { it.organizationId } } }
    /** For every faction: which command answers for which system. */
    val areas by lazy { shared.areas(this) }
    /** Everybody who is held at the moment, by person. */
    val captivity by lazy { shared.of(SharedIndexes.Slot.CAPTIVITY, custody) { list -> list.filter { it.open && it.personId != null }.associateBy { it.personId!! } } }
    val peopleById by lazy { shared.of(SharedIndexes.Slot.PEOPLE_BY_ID, people) { list -> list.associateBy { it.id } } }
    val organizationsById by lazy { shared.of(SharedIndexes.Slot.ORGANIZATIONS_BY_ID, organizations) { list -> list.associateBy { it.id } } }
    val positionsById by lazy { shared.of(SharedIndexes.Slot.POSITIONS_BY_ID, positions) { list -> list.associateBy { it.id } } }
    val rolesById by lazy { shared.of(SharedIndexes.Slot.ROLES_BY_ID, roles) { list -> list.associateBy { it.id } } }
    val ranksById by lazy { shared.of(SharedIndexes.Slot.RANKS_BY_ID, ranks) { list -> list.associateBy { it.id } } }
    val systemsById by lazy { shared.of(SharedIndexes.Slot.SYSTEMS_BY_ID, systems) { list -> list.associateBy { it.id } } }
    val fleetsById by lazy { shared.of(SharedIndexes.Slot.FLEETS_BY_ID, fleets) { list -> list.associateBy { it.id } } }
    val yardsById by lazy { shared.of(SharedIndexes.Slot.YARDS_BY_ID, shipyards) { list -> list.associateBy { it.id } } }
    val hullsById by lazy { shared.of(SharedIndexes.Slot.HULLS_BY_ID, hulls) { list -> list.associateBy { it.id } } }
    val shipsByFleet by lazy { shared.of(SharedIndexes.Slot.SHIPS_BY_FLEET, ships) { list -> list.groupBy { it.fleetId } } }
    val membershipsByPerson by lazy { shared.of(SharedIndexes.Slot.MEMBERSHIPS_BY_PERSON, memberships) { list -> list.groupBy { it.personId } } }
    val appointmentsByPerson by lazy { shared.of(SharedIndexes.Slot.APPOINTMENTS_BY_PERSON, appointments) { list -> list.groupBy { it.personId } } }
    val appointmentsByPosition by lazy { appointments.filter { it.active(hour) }.associateBy { it.positionId } }
    val relationshipsByPerson by lazy { shared.of(SharedIndexes.Slot.RELATIONSHIPS_BY_PERSON, relationships) { list -> list.groupBy { it.from } } }
    val ordersByYard by lazy { orders.filter { it.status == OrderStatus.ACTIVE }.associateBy { it.shipyardId } }
    val ordersListByYard by lazy { shared.of(SharedIndexes.Slot.ORDERS_LIST_BY_YARD, orders) { list -> list.groupBy { it.shipyardId } } }
    val routesBySystem by lazy { shared.of(SharedIndexes.Slot.ROUTES_BY_SYSTEM, routes) { list -> list.flatMap { listOf(it.from to it, it.to to it) }.groupBy({ it.first }, { it.second }) } }
    val formationsById by lazy { shared.of(SharedIndexes.Slot.FORMATIONS_BY_ID, groundFormations) { list -> list.associateBy { it.id } } }
    val facilitiesById by lazy { shared.of(SharedIndexes.Slot.FACILITIES_BY_ID, facilities) { list -> list.associateBy { it.id } } }
    val squadronsById by lazy { shared.of(SharedIndexes.Slot.SQUADRONS_BY_ID, squadrons) { list -> list.associateBy { it.id } } }

    fun activeOrdersAt(yardId: EntityId): List<BuildOrder> =
        ordersListByYard[yardId].orEmpty().filter { it.status == OrderStatus.ACTIVE }

    fun queuedOrdersAt(yardId: EntityId): List<BuildOrder> =
        ordersListByYard[yardId].orEmpty()
            .filter { it.status == OrderStatus.QUEUED }
            .sortedWith(compareByDescending<BuildOrder> { it.priority }.thenBy { it.startHour }.thenBy { it.id.value })

    fun accountForFaction(factionId: EntityId): Account? =
        if (payer != null) accounts.firstOrNull { it.id == payer && it.factionId == factionId }
        else if (factionId == account.factionId) account
        else accounts.firstOrNull {
            (it.id.value == "account.org.cis-fleet" || it.id.value == "account.org.navy") && it.factionId == factionId
        } ?: accounts.firstOrNull { it.factionId == factionId && it.ownerId in organizationsById }

    fun canCommandGround(actorId: EntityId, formation: GroundFormation): Boolean =
        (formation.id.value == "gar.service-company" && formation.commanderId == actorId &&
            formation.factionId == peopleById[actorId]?.factionId &&
            appointmentsByPerson[actorId].orEmpty().any { assignment ->
                assignment.active(hour) && positionsById[assignment.positionId]?.organizationId == formation.organizationId &&
                    assignment.positionId?.value in setOf("position.gar-officer", "position.militia-officer",
                        "position.gar-captain", "position.militia-captain")
            }) || authorize(actorId, Permission.COMMAND_GROUND, formation.organizationId, formation.id).granted

    fun canTrainAt(actorId: EntityId, facility: Facility): Boolean =
        authorize(actorId, Permission.TRAIN_TROOPS, facility.organizationId, facility.id).granted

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
    fun hasMandate(actorId: EntityId, organizationId: EntityId, permission: Permission): Boolean =
        mandate(actorId, permission, organizationId, null).granted

    fun hasAuthority(actorId: EntityId, organizationId: EntityId, permission: Permission): Boolean =
        authorize(actorId, permission, organizationId).granted

    fun canCommand(actorId: EntityId, fleet: Fleet): Boolean {
        if (authorize(actorId, Permission.ISSUE_FLIGHT_ORDERS, fleet.organizationId, fleet.id).granted) return true
        var parentId = fleet.parentFleetId
        val visited = HashSet<EntityId>(4).apply { add(fleet.id) }
        while (parentId != null && visited.add(parentId)) {
            val parent = fleetsById[parentId] ?: break
            if (parent.factionId != fleet.factionId) break
            if (authorize(actorId, Permission.ISSUE_FLIGHT_ORDERS, parent.organizationId, parent.id).granted) return true
            parentId = parent.parentFleetId
        }
        return false
    }

    fun canCommission(actorId: EntityId, yard: Shipyard) =
        authorize(actorId, Permission.COMMISSION_SHIP, yard.organizationId, yard.id).granted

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
    val originOutcome: OriginOutcome? = null,
    val circle: CircleMode = CircleMode.DYNAMIC,
    val companion: CompanionDraft? = null,
    val setup: StartSetup = StartSetup(),
)

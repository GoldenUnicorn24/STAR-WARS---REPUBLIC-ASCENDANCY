package ascendancy.model

import kotlinx.serialization.Serializable

/** Where an officer serves. Chosen for the player's own character at the start, or ordered later by someone with the mandate. */
@Serializable
enum class ServicePosting(val label: String, val description: String) {
    INDEPENDENT("Unabhängige Laufbahn", "Dienst am eigenen Standort, ohne Bezug zu deinem Verband."),
    SAME_UNIT("Gleicher Verband", "Dienst in derselben Einheit wie du. Niemand ist dem anderen unterstellt."),
    SUBORDINATE("Direkt unterstellt", "Stabsposten in deinem Kommando, ohne eigene Befehlsgewalt über Einheiten."),
    DEPUTY("Stellvertretung", "Darf deinen Verband führen, solange das Amt besteht, und Routineaufträge übernehmen."),
    SHIP("Führt ein Schiff", "Übernimmt ein vorhandenes Schiff in deinem Verband."),
    FORMATION("Führt Bodentruppen", "Übernimmt einen vorhandenen Bodenverband in deinem Kommando."),
    OWN_FORCE("Eigene verbündete Truppe", "Führt eine Kompanie außerhalb deines Kommandos. Sie wird aus der Einsatzlegion abgestellt."),
}

/** A posting that waits: for the player's own command, or for the officer to arrive. */
@Serializable
data class PostingWish(
    val personId: EntityId,
    val posting: ServicePosting,
    /** Ordered by this person. Null: only a wish from the character setup, nothing happens by itself. */
    val orderedBy: EntityId? = null,
)

sealed interface PostingResult {
    data class Placed(val world: WorldState) : PostingResult
    /** The combination is sound, but there is nothing to place the person in yet. */
    data class Waiting(val reason: String) : PostingResult
    data class Refused(val reason: String) : PostingResult
}

/**
 * Gives an officer a real post. It uses units that exist, creates no ship and no soldier, and takes no post from anyone.
 * A relationship plays no part here: every right comes from the appointment and ends with it.
 */
object ServicePosts {
    const val PREFIX = "position.service."
    private const val STAFF = "Stab · "
    private val deputyRole = Role(EntityId("role.deputy-command"), "Stellvertretendes Kommando", setOf(Permission.ISSUE_FLIGHT_ORDERS, Permission.COMMAND_GROUND))
    private val fieldRole = EntityId("role.field-command")
    private val staffRole = EntityId("role.staff")
    private val legion = EntityId("gar.legion-1")
    private val regiment = EntityId("gar.expedition-1")
    private val meridian = EntityId("ship.meridian")
    private val operations = EntityId("position.operations")

    /** The office whose holder leads a fleet. Posts limited to single units cannot take others on. */
    fun command(world: WorldState, leader: EntityId): Responsibility? =
        world.responsibilities(leader).filter { it.fleets.isNotEmpty() && it.post.units.isEmpty() && it.post.kind == PositionKind.LEAD }
            .maxByOrNull { it.fleets.size + it.formations.size }

    /** Highest military rank a person holds, whatever the organization. */
    fun rank(world: WorldState, person: EntityId): Rank? = world.membershipsByPerson[person].orEmpty().mapNotNull { world.ranksById[it.rankId] }
        .filter { it.track in setOf(ServiceTrack.NAVY, ServiceTrack.ARMY, ServiceTrack.JEDI) }.maxByOrNull { it.level }

    /** What training a posting needs. The same answer for the form, the start of a campaign and a later order. */
    fun unsuited(posting: ServicePosting, track: ServiceTrack?, level: Int): String? {
        val officer = track == ServiceTrack.NAVY || track == ServiceTrack.ARMY || track == ServiceTrack.JEDI
        val senior = level >= if (track == ServiceTrack.JEDI) 3 else 2
        return when (posting) {
            ServicePosting.INDEPENDENT, ServicePosting.SAME_UNIT -> null
            ServicePosting.SUBORDINATE -> if (officer) null else "Für einen Posten in deinem Stab ist eine militärische Laufbahn oder der Jedi-Orden nötig."
            ServicePosting.DEPUTY -> if (!officer) "Die Stellvertretung setzt eine militärische Laufbahn oder den Jedi-Orden voraus."
                else if (!senior) "Für die Stellvertretung reicht dieser Rang noch nicht." else null
            ServicePosting.SHIP -> if (track != ServiceTrack.NAVY) "Schiffe führen nur Marineoffiziere." else if (!senior) "Für ein eigenes Schiff ist mindestens der zweite Offiziersrang nötig." else null
            ServicePosting.FORMATION -> if (track != ServiceTrack.ARMY && track != ServiceTrack.JEDI) "Bodentruppen führen nur Offiziere der Landstreitkräfte oder Jedi-Ritter."
                else if (!senior) "Für einen Bodenverband reicht dieser Rang noch nicht." else null
            ServicePosting.OWN_FORCE -> if (track != ServiceTrack.ARMY) "22 VSY ist kein Verband ohne Führung frei. Eine eigene Kompanie gibt es nur für die Grand Army und die Miliz." else null
        }
    }

    fun place(world: WorldState, leader: EntityId, person: EntityId, posting: ServicePosting, tag: String, opening: Boolean = false): PostingResult {
        val officer = world.peopleById[person] ?: return PostingResult.Refused("Person ist nicht bekannt.")
        val chief = world.peopleById[leader] ?: return PostingResult.Refused("Person ist nicht bekannt.")
        if (posting == ServicePosting.INDEPENDENT) return PostingResult.Placed(world)
        val rank = rank(world, person)
        unsuited(posting, rank?.track, rank?.level ?: 0)?.let { return PostingResult.Refused(it) }
        if (posting != ServicePosting.OWN_FORCE && officer.factionId != chief.factionId) return PostingResult.Refused("Ihr dient verschiedenen Fraktionen.")
        if (world.appointmentsByPerson[person].orEmpty().any { it.active(world.hour) && world.positionsById[it.positionId]?.kind == PositionKind.LEAD })
            return PostingResult.Refused("${officer.name} leitet bereits eine andere Dienststelle.")
        val command = command(world, leader)
        val fleet = command?.fleets?.maxByOrNull { world.shipsByFleet[it.id].orEmpty().size }
        fun post(organization: EntityId, role: EntityId, name: String, units: Set<EntityId> = emptySet(), kind: PositionKind = PositionKind.STAFF, children: Boolean = false) =
            Position(EntityId("$PREFIX$tag"), organization, role, name, kind, coversChildren = children, exclusive = false, units = units)
        fun WorldState.appoint(position: Position) = copy(
            positions = positions + position,
            memberships = if (memberships.any { it.personId == person && it.organizationId == position.organizationId }) memberships
                else memberships + OrganizationMembership(EntityId("membership.service.$tag"), person, position.organizationId, hour, rank?.id, 45),
            appointments = appointments + Appointment(EntityId("office.service.$tag"), person, officer.factionId, position.roleId, position.id, hour),
        )
        fun WorldState.station(system: EntityId, aboard: EntityId?, duty: String) = copy(people = people.map {
            if (it.id == person) it.copy(locationId = system, aboard = aboard, duty = duty) else it })
        if (posting == ServicePosting.SAME_UNIT && command == null) {
            val own = world.appointmentsByPerson[leader].orEmpty().firstOrNull { it.active(world.hour) }?.let { world.positionsById[it.positionId]?.organizationId }
                ?: return PostingResult.Waiting("Du gehörst derzeit keiner Dienststelle an.")
            val place = post(own, staffRole, "Dienstposten · ${world.organizationsById.getValue(own).name}")
            return PostingResult.Placed(world.appoint(place).station(chief.locationId, null, place.name))
        }
        if (posting == ServicePosting.OWN_FORCE) {
            val source = world.formationsById[legion]
            val element = EntityId("unit.clone-p1")
            val count = source?.units?.get(element) ?: 0
            if (!opening || source == null || count <= 1) return PostingResult.Refused("Aus der Einsatzlegion lässt sich gerade keine Kompanie abstellen.")
            val home = world.membershipsByPerson[person].orEmpty().first { world.ranksById[it.rankId]?.track == ServiceTrack.ARMY }.organizationId
            val company = GroundFormation(EntityId("gar.service.$tag"), "Kompanie ${officer.name.substringAfterLast(' ')}".take(40), officer.factionId, home,
                if (home == source.organizationId) source.id else null, GroundTier.COMPANY, officer.locationId, commanderId = person,
                units = mapOf(element to 1), readiness = 78, morale = source.morale, supply = source.supply)
            // One element changes hands. The republic has exactly as many soldiers as before.
            val changed = world.copy(groundFormations = world.groundFormations.map {
                if (it.id == legion) it.copy(units = it.units + (element to count - 1)) else it } + company)
            val place = post(home, fieldRole, "Kommando · ${company.name}", setOf(company.id))
            return PostingResult.Placed(changed.appoint(place).station(officer.locationId, null, place.name))
        }
        if (command == null || fleet == null) return PostingResult.Waiting("Du führst noch keinen Verband.")
        if (fleet.voyage != null) return PostingResult.Waiting("${fleet.name} ist unterwegs.")
        val unit = world.organizationsById.getValue(fleet.organizationId ?: command.post.organizationId)
        return when (posting) {
            ServicePosting.SAME_UNIT -> {
                val place = post(unit.id, staffRole, "Verbindungsdienst · ${unit.name}")
                PostingResult.Placed(world.appoint(place).station(fleet.systemId, fleet.id, place.name))
            }
            ServicePosting.SUBORDINATE -> {
                val place = post(command.post.organizationId, staffRole, "$STAFF${world.organizationsById.getValue(command.post.organizationId).name}")
                PostingResult.Placed(world.appoint(place).station(fleet.systemId, fleet.id, place.name))
            }
            ServicePosting.DEPUTY -> {
                val place = post(command.post.organizationId, deputyRole.id, "Stellvertretung · ${world.organizationsById.getValue(command.post.organizationId).name}",
                    kind = PositionKind.DEPUTY, children = command.post.coversChildren)
                val roles = if (deputyRole.id in world.rolesById) world.roles else world.roles + deputyRole
                PostingResult.Placed(world.copy(roles = roles).appoint(place).station(fleet.systemId, fleet.id, place.name))
            }
            ServicePosting.SHIP -> {
                val free = command.fleets.filter { it.voyage == null }.flatMap { world.shipsByFleet[it.id].orEmpty() }.firstOrNull { it.commanderId == null }
                // Before the campaign begins, Neris Mere moves to the vacant planning post. Nobody is dismissed.
                val handover = world.ships.find { it.id == meridian && it.fleetId in command.fleets.map { f -> f.id } }?.takeIf { opening && operations !in world.appointmentsByPosition }
                val ship = free ?: handover ?: return PostingResult.Waiting("Alle Schiffe deines Verbands sind besetzt. Ein neu gebautes Schiff braucht eine Führung.")
                val former = ship.commanderId
                val system = world.fleet(ship.fleetId).systemId
                val moved = if (former == null) world else world.copy(
                    people = world.people.map { if (it.id == former) it.copy(duty = "Einsatzplanung · ${unit.name}") else it },
                    memberships = world.memberships.map { if (it.personId == former && it.organizationId == unit.id) it.copy(rankId = world.positionsById.getValue(operations).requiredRankId) else it },
                    appointments = world.appointments + Appointment(EntityId("office.operations.$tag"), former, officer.factionId,
                        world.positionsById.getValue(operations).roleId, operations, world.hour))
                val place = post(world.fleet(ship.fleetId).organizationId ?: unit.id, staffRole, "Schiffsführung · ${ship.name}", setOf(ship.id))
                PostingResult.Placed(moved.copy(ships = moved.ships.map { if (it.id == ship.id) it.copy(commanderId = person) else it })
                    .appoint(place).station(system, null, place.name))
            }
            ServicePosting.FORMATION -> {
                val formation = command.formations.firstOrNull { it.commanderId == null && world.activeGroundOpFor(it.id) == null }
                    ?: return PostingResult.Waiting("Alle Bodenverbände in deinem Kommando sind besetzt oder im Einsatz.")
                val named = world.copy(groundFormations = world.groundFormations.map { if (it.id == formation.id) it.copy(commanderId = person) else it })
                // The regiment already has an established post for its commander.
                val established = world.positionsById[JointCommand.fieldCommander]?.takeIf { formation.id == regiment && it.id !in world.appointmentsByPosition &&
                    (it.organizationId == command.post.organizationId || command.post.coversChildren && world.withinOrganization(it.organizationId, command.post.organizationId)) }
                val placed = if (established != null) named.commissioned(person, established.id, EntityId("office.service.$tag"), EntityId("membership.service.$tag"))
                    else named.appoint(post(formation.organizationId, fieldRole, "Kommando · ${formation.name}", setOf(formation.id)))
                PostingResult.Placed(placed.station(formation.systemId, null, "Kommando · ${formation.name}"))
            }
            else -> PostingResult.Placed(world)
        }
    }

    /** The post a person holds through [place], if any. */
    fun current(world: WorldState, person: EntityId): Position? = world.appointmentsByPerson[person].orEmpty().filter { it.active(world.hour) && it.id.value.startsWith("office.service.") }
        .firstNotNullOfOrNull { world.positionsById[it.positionId] }

    /** The leader a post answers to, if it is a post inside a command. Colleagues of the same unit have none. */
    fun superior(world: WorldState, post: Position, leader: EntityId): EntityId? {
        val command = command(world, leader) ?: return null
        val inside = post.organizationId == command.post.organizationId || command.post.coversChildren && world.withinOrganization(post.organizationId, command.post.organizationId)
        return leader.takeIf { inside && post.id != command.post.id && (post.kind == PositionKind.DEPUTY || post.units.isNotEmpty() || post.name.startsWith(STAFF)) }
    }

    /** Takes rights, ships and troops back. Rank, memberships and the person's own life stay. */
    fun release(world: WorldState, person: EntityId): WorldState {
        val offices = world.appointments.filter { it.personId == person && it.id.value.startsWith("office.service.") }
        if (offices.isEmpty()) return world
        val created = offices.mapNotNull { it.positionId }.filter { it.value.startsWith(PREFIX) }.toSet()
        return world.copy(
            appointments = world.appointments - offices.toSet(),
            positions = world.positions.filterNot { it.id in created },
            applications = world.applications.filterNot { it.positionId in created },
            recommendations = world.recommendations.filterNot { it.positionId in created },
            ships = world.ships.map { if (it.commanderId == person) it.copy(commanderId = null) else it },
            groundFormations = world.groundFormations.map { if (it.commanderId == person) it.copy(commanderId = null) else it },
            people = world.people.map { if (it.id == person) it.copy(aboard = null, duty = "Zur Verfügung des Stabs") else it },
            wish = world.wish?.takeIf { it.personId != person },
        )
    }
}

package ascendancy.model

import kotlinx.serialization.Serializable

/** What an officer with a command of their own is doing at the moment. */
@Serializable
enum class CampaignKind(val label: String) {
    DEFENCE("Verteidigung"), BLOCKADE("Blockade"), OFFENSIVE("Offensive"), PATROL("Patrouille"),
}

@Serializable
data class Campaign(
    val id: EntityId,
    val kind: CampaignKind,
    val target: EntityId,
    val startHour: Long,
    /** Empty until the task force has been formed. */
    val fleets: Set<EntityId> = emptySet(),
    /** Number of warships the task force shall have. */
    val strength: Int = 0,
    val formation: EntityId? = null,
    /** Set once the task force is at its target. */
    val arrived: Long? = null,
)

/**
 * A command that is led by an officer of the world and not by the player. It has a home, an account, ships and troops of its own.
 * Who leads it is decided by the post alone. If the player holds the post, the command does what the player orders and nothing else.
 */
@Serializable
data class SectorCommand(
    val id: EntityId,
    val organizationId: EntityId,
    val positionId: EntityId,
    val accountId: EntityId,
    val name: String,
    val home: EntityId,
    val campaign: Campaign? = null,
    /** System for which this command has asked the others for help. */
    val help: EntityId? = null,
    /** No new operation of its own before this hour. Ships and crews need the time. */
    val restUntil: Long = 0,
)

@Serializable
enum class CampaignResult(val label: String) { SUCCESS("erfolgreich"), FAILED("gescheitert"), ENDED("abgeschlossen"), BROKEN_OFF("abgebrochen") }

@Serializable
data class CampaignRecord(
    val id: EntityId,
    val commandId: EntityId,
    val kind: CampaignKind,
    val target: EntityId,
    val startHour: Long,
    val endHour: Long,
    val result: CampaignResult,
    val note: String,
)

fun WorldState.commandOf(organization: EntityId?): SectorCommand? =
    if (organization == null) null else commandsByOrganization[organization]

fun WorldState.leaderOf(command: SectorCommand): Person? = appointmentsByPosition[command.positionId]?.personId?.let { peopleById[it] }

/** True while the officers of this command decide themselves. */
fun WorldState.independent(command: SectorCommand): Boolean {
    if (appointmentsByPosition[command.positionId]?.personId == playerId) return false
    // The task force in Kuat belongs to the player as soon as any of their posts reaches it.
    return command.id != Commands.FIRST || !mandate(playerId, Permission.ISSUE_FLIGHT_ORDERS, command.organizationId, null).granted
}

/** The command that runs this organization without the player, or null. */
fun WorldState.autonomous(organization: EntityId?): SectorCommand? = commandOf(organization)?.takeIf { independent(it) }

/** True when this fleet waits for the player: their own one, or one they have sent somewhere in person. Subordinate commands lead theirs alone. */
fun WorldState.attended(fleet: Fleet): Boolean = canCommand(playerId, fleet) &&
    (autonomous(fleet.organizationId) == null || missions.any { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE && it.issuedBy == playerId })

/** The same for work in a yard: only what was paid from the player's service account. */
fun WorldState.attended(order: BuildOrder): Boolean = order.accountId == null || commands.none { it.accountId == order.accountId && independent(it) }

/**
 * Which home answers for a system: the nearest one by travel time. Control does not matter, or every lost battle would redraw the map.
 * Key is the allegiance, then the system.
 */
internal fun areas(world: WorldState): Map<EntityId, Map<EntityId, EntityId>> = world.commands.groupBy { command ->
    world.organizationsById.getValue(command.organizationId).factionId
}.mapValues { (_, commands) ->
    val owner = mutableMapOf<EntityId, EntityId>()
    val hours = mutableMapOf<EntityId, Int>()
    val queue = java.util.PriorityQueue(compareBy<Triple<Int, EntityId, EntityId>>({ it.first }, { it.third.value }, { it.second.value }))
    for (command in commands) queue += Triple(0, command.home, command.id)
    while (queue.isNotEmpty()) {
        val (at, system, command) = queue.remove()
        if (system in owner) continue
        owner[system] = command
        hours[system] = at
        for (route in world.routesBySystem[system].orEmpty()) {
            val next = if (route.from == system) route.to else route.from
            if (next !in owner) queue += Triple(at + route.hours, next, command)
        }
    }
    owner
}

/** The commands of both sides. Names, homes and the added yards are assumptions of this game, not canon. */
object Commands {
    val FIRST = EntityId("command.first")
    val VANGUARD = EntityId("command.cis-south")
    const val RECORDS = 96

    private class Seat(
        val key: String, val org: String, val post: String, val home: String, val name: String,
        val faction: String, val parent: String? = null, val officer: Officer? = null,
        val yard: String? = null, val school: String? = null, val sites: List<String> = emptyList(), val cadre: String,
        /** Ships and troops only a new campaign starts with. */
        val ships: List<Pair<String, String>> = emptyList(), val fleet: String? = null, val troops: Map<String, Int> = emptyMap(),
    )
    private class Officer(val key: String, val name: String, val gender: String, val pronouns: String, val age: Int, val tactics: Int, val ambition: Int, val courage: Int)

    private val seats = listOf(
        Seat("first", "org.first", "position.first", "kuat", "1. Einsatzverband", "republic", cadre = "", sites = emptyList()),
        Seat("core", "org.patrol", "position.patrol", "corellia", "Kernpatrouille", "republic", sites = listOf("facility.tipoca"),
            cadre = "Landungsregiment Corellia", fleet = "Kernflottille Corellia", troops = mapOf("clone-p1" to 3, "at-rt" to 2),
            ships = listOf("arquitens" to "RS Beharrlich", "arquitens" to "RS Morgenwacht", "acclamator" to "RS Weitblick")),
        Seat("north", "org.north", "position.north", "anaxes", "Nordkommando", "republic", parent = "org.sector-command",
            officer = Officer("north-commander", "Maren Dessik", "weiblich", "sie/ihr", 47, 68, 46, 62),
            yard = "Reparaturwerft Anaxes", sites = listOf("facility.tipoca"), cadre = "Landungsregiment Anaxes", fleet = "Nordflottille",
            ships = listOf("venator" to "RS Standhaft", "arquitens" to "RS Nordlicht", "arquitens" to "RS Sturmwacht", "pelta" to "RS Fernhilfe"), troops = mapOf("clone-p1" to 4, "at-rt" to 2)),
        Seat("rim", "org.rim", "position.rim", "rothana", "Randkommando", "republic", parent = "org.sector-command",
            officer = Officer("rim-commander", "Torvan Elrik", "männlich", "er/ihm", 52, 72, 58, 70),
            yard = "Bauwerft Rothana", sites = listOf("facility.tipoca"), cadre = "Landungsregiment Rothana", fleet = "Randflottille",
            ships = listOf("acclamator" to "RS Ausdauer", "arquitens" to "RS Grenzfalke", "arquitens" to "RS Lichtung", "pelta" to "RS Zuversicht"), troops = mapOf("clone-p1" to 4, "at-rt" to 2)),
        Seat("cis-south", "org.cis-fleet", "position.cis-fleet", "geonosis", "Separatistische Sektorflotte", "cis", sites = listOf("facility.geonosis-foundry"),
            cadre = "Landungsdivision Geonosis", troops = mapOf("b1" to 4, "b2" to 2)),
        Seat("cis-north", "org.cis-north", "position.cis-north", "muunilinst", "Separatistische Nordflotte", "cis", parent = "org.cis-fleet",
            officer = Officer("cis-north-commander", "Skarn Velu", "männlich", "er/ihm", 55, 70, 66, 48),
            sites = listOf("facility.muunilinst-yard", "facility.muunilinst-foundry"), school = "Droidenfertigung Muunilinst", cadre = "Landungsdivision Muunilinst", fleet = "Nordgeschwader der Separatisten",
            ships = listOf("recusant" to "CS Eisenpfand", "munificent" to "CS Zinslast", "munificent" to "CS Kontor"), troops = mapOf("b1" to 4, "b2" to 2)),
        Seat("cis-west", "org.cis-west", "position.cis-west", "cato-neimoidia", "Separatistische Westflotte", "cis", parent = "org.cis-fleet",
            officer = Officer("cis-west-commander", "Ysane Kreeg", "weiblich", "sie/ihr", 44, 66, 72, 66),
            yard = "Werftring Cato Neimoidia", school = "Droidenfertigung Cato Neimoidia", sites = listOf("facility.cato-neimoidia-foundry"), cadre = "Landungsdivision Cato Neimoidia", fleet = "Westgeschwader der Separatisten",
            ships = listOf("recusant" to "CS Handelsmacht", "munificent" to "CS Schuldschein", "munificent" to "CS Frachtbrief"), troops = mapOf("b1" to 4, "b2" to 2)),
    )

    fun start(funding: Funding) = when (funding) { Funding.BUILDUP -> Resources(14_000, 300, 260); Funding.RESERVE -> Resources(10_000, 220, 180); Funding.STANDARD -> Resources(7_000, 150, 130) }

    /**
     * Safe on every campaign. Old campaigns receive the commands, their yards, accounts and empty cadres, but not a single ship or soldier.
     * A home that the enemy holds gets neither yard nor command.
     */
    fun install(world: WorldState, fresh: Boolean): WorldState {
        if (world.commands.isNotEmpty() || world.positions.isEmpty()) return world
        var w = world
        for (seat in seats) w = add(w, seat, fresh)
        return w
    }

    private fun add(start: WorldState, seat: Seat, fresh: Boolean): WorldState {
        var w = start
        val faction = EntityId("faction.${seat.faction}")
        val home = EntityId("system.${seat.home}")
        val organization = EntityId(seat.org)
        val position = EntityId(seat.post)
        if (w.systemsById[home]?.controllerId != faction) return start
        if (seat.parent == null && (organization !in w.organizationsById || position !in w.positionsById)) return start
        if (seat.parent != null && EntityId(seat.parent) !in w.organizationsById) return start
        val cis = seat.faction == "cis"
        val account = if (seat.parent == null) w.accounts.firstOrNull { it.ownerId == organization }?.id ?: return start else EntityId("account.${seat.org}")
        if (seat.parent != null) {
            w = w.copy(
                organizations = w.organizations + Organization(organization, seat.name, "Führt eigene Schiffe und Truppen rund um ${w.system(home).name}.", faction,
                    EntityId(seat.parent), home, accountId = account, foundedHour = w.hour, artwork = AssetId(if (cis) "org.cis-fleet" else "org.patrol")),
                positions = w.positions + Position(position, organization, EntityId("role.fleet-command"), "Kommando · ${seat.name}", PositionKind.LEAD, EntityId("rank.navy.captain")),
                accounts = w.accounts + Account(account, faction, start(w.rules.funding), organization))
            w = staff(w, seat, organization, position, home, faction)
        } else if (seat.key != "cis-south") {
            // An office that had nothing but petty cash is now trusted with ships.
            w = w.copy(accounts = w.accounts.map { if (it.id == account) it.copy(balance = it.balance + start(w.rules.funding)) else it })
        }
        val officer = w.appointmentsByPosition[position]?.personId
        var sites = seat.sites.map(::EntityId)
        seat.yard?.let { name ->
            val yard = EntityId("facility.${seat.home}-yard")
            if (yard !in w.yardsById && officer != null) w = w.copy(shipyards = w.shipyards + Shipyard(yard, name, home, faction, officer, organizationId = organization, slots = 1, maxQueue = 4))
        }
        seat.school?.let { name ->
            val school = EntityId("facility.${seat.home}-foundry")
            if (school !in w.facilitiesById) w = w.copy(facilities = w.facilities + Facility(school, name, FacilityKind.FOUNDRY, organization, home, 1))
        }
        sites = sites.filter { it in w.yardsById || it in w.facilitiesById }
        if (sites.isNotEmpty()) w = w.copy(positions = w.positions.map { if (it.id == position) it.copy(sites = it.sites + sites) else it })
        if (seat.cadre.isNotEmpty()) w = w.copy(groundFormations = w.groundFormations + GroundFormation(EntityId("cadre.${seat.key}"), seat.cadre, faction, organization,
            systemId = home, units = if (fresh) seat.troops.mapKeys { EntityId("unit.${it.key}") } else emptyMap()))
        if (fresh && seat.ships.isNotEmpty()) {
            val fleet = Fleet(EntityId("fleet.${seat.key}"), checkNotNull(seat.fleet), faction, home, organizationId = organization)
            w = w.copy(fleets = w.fleets + fleet, ships = w.ships + seat.ships.mapIndexed { i, (hull, name) ->
                Ship(EntityId("ship.${seat.key}-${i + 1}"), name, EntityId("hull.$hull"), fleet.id, null, 100, 0)
            })
        }
        return w.copy(commands = w.commands + SectorCommand(EntityId("command.${seat.key}"), organization, position, account, seat.name, home,
            // Nobody strikes on the first days. The player shall see the map before the fronts begin to move.
            restUntil = w.hour + 24L * (9 + 3 * w.commands.size)))
    }

    private fun staff(start: WorldState, seat: Seat, organization: EntityId, position: EntityId, home: EntityId, faction: EntityId): WorldState {
        val officer = checkNotNull(seat.officer)
        val id = EntityId("person.${officer.key}")
        val account = EntityId("account.person.${officer.key}")
        val person = Person(id, officer.name, home, officer.age, officer.pronouns, "Kommando · ${seat.name}", faction, gender = officer.gender,
            birthHour = start.hour - officer.age * GalacticCalendar.YEAR, important = true, accountId = account,
            skills = CharacterSkills(mapOf(Skill.TACTICS to officer.tactics, Skill.LEADERSHIP to officer.tactics - 4, Skill.ADMINISTRATION to 58, Skill.DISCIPLINE to 64)),
            personality = CharacterPersonality().copy(ambition = officer.ambition, courage = officer.courage),
            condition = CharacterCondition(experience = 80, reputation = 20))
        return start.copy(
            people = start.people + person,
            accounts = start.accounts + Account(account, faction, Resources(900, 0, 0), id),
            memberships = start.memberships + OrganizationMembership(EntityId("membership.${id.value}.${organization.value}"), id, organization, start.hour, EntityId("rank.navy.captain"), 78),
            appointments = start.appointments + Appointment(EntityId("office.${seat.key}"), id, faction, EntityId("role.fleet-command"), position, start.hour))
    }
}

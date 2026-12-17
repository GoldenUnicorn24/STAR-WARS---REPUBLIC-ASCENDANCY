package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.WarDesk

/**
 * The same start without the independent commands of 0.3.6: their ships, troops, yards, offices and officers are taken out again.
 * For tests that look at one rule and need a galaxy that stands still around it. LivingCommandsTest looks at the commands themselves.
 */
internal fun WorldState.withoutCommands(): WorldState {
    val seats = commands.map { it.id.value.removePrefix("command.") }.toSet()
    val added = commands.map { it.organizationId }.filter { it.value !in setOf("org.first", "org.patrol", "org.cis-fleet") }.toSet()
    val officers = memberships.filter { it.organizationId in added }.map { it.personId }.toSet()
    val fleets = fleets.filterNot { it.id.value.removePrefix("fleet.") in seats - "first" }
    return copy(commands = emptyList(), organizations = organizations.filterNot { it.id in added }, people = people.filterNot { it.id in officers },
        memberships = memberships.filterNot { it.organizationId in added }, appointments = appointments.filterNot { it.personId in officers },
        positions = positions.filterNot { it.organizationId in added }.map { if (it.id.value in setOf("position.patrol", "position.cis-fleet")) it.copy(sites = emptySet()) else it },
        accounts = accounts.filterNot { it.ownerId in added || it.ownerId in officers }.map { if (it.id.value in setOf("account.org.first", "account.org.patrol")) it.copy(balance = Resources(1_200, 0, 0)) else it },
        shipyards = shipyards.filterNot { it.supervisorId in officers }, facilities = facilities.filterNot { it.organizationId in added },
        groundFormations = groundFormations.filterNot { it.garrison || it.id.value.startsWith("cadre.") }, fleets = fleets, ships = ships.filter { s -> fleets.any { it.id == s.fleetId } })
}

/** A migrated campaign without what 0.3.6 has added to it. What is left has to be the old campaign, to the last credit. */
internal fun WorldState.asBefore(): WorldState = withoutCommands().copy(holonet = HoloSettings(), story = LifeStory())

/** Battles the player takes part in. Others may be fought far away at the same time. */
internal fun WorldState.contacts(): List<SpaceBattle> = battles.filter { WarDesk.concerns(this, it.attackerFleetIds + it.defenderFleetIds) }

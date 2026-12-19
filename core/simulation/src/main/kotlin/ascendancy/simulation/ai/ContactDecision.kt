package ascendancy.simulation.ai

import ascendancy.model.Person
import ascendancy.model.ServicePosts
import ascendancy.model.WorldState
import ascendancy.simulation.Intent
import ascendancy.simulation.MilitaryRules

/** Public addresses permit an approach. Personal access and military authority still come from the campaign. */
internal object ContactDecision {
    private val routine = setOf(Intent.GREETING, Intent.FAREWELL, Intent.THANKS, Intent.HELP, Intent.NEWS, Intent.FRONT, Intent.ECONOMY, Intent.DIPLOMACY, Intent.CAREER, Intent.UNKNOWN)
    private val requests = setOf(Intent.MEET, Intent.AVAILABLE, Intent.POSTPONE, Intent.REINFORCE)

    fun delay(world: WorldState, person: Person): Long =
        (5 - clearance(world, person) / 18).coerceIn(1, 5).toLong()

    fun ignores(world: WorldState, person: Person, intent: Intent): Boolean =
        intent == Intent.INSULT || intent !in routine && intent !in requests &&
            !intent.official && clearance(world, person) < 10

    fun canMeet(world: WorldState, person: Person) =
        !MilitaryRules.isHostileFaction(world, world.player.factionId, person.factionId) && clearance(world, person) >= 35

    private fun clearance(world: WorldState, person: Person): Int {
        val sameFaction = if (world.player.factionId == person.factionId) 14 else 0
        val rank = ServicePosts.rank(world, world.playerId)?.level ?: 0
        return sameFaction + world.player.condition.reputation / 2 + rank * 4 +
            (person.personality.empathy - 50) / 5 - person.condition.stress / 8
    }
}

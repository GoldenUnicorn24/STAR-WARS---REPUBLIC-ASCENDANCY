package ascendancy.simulation.ai

import ascendancy.model.*

/** Uses the same bounded, persistent memories as combat, appointments and the character file. */
internal object MemoryEngine {
    fun shared(world: WorldState, person: EntityId): List<CharacterMemory> =
        world.peopleById[person]?.memories.orEmpty().filter { it.otherId == world.playerId }.sortedByDescending { it.hour }

    fun rememberShared(person: Person, world: WorldState, event: EventKind, impact: Int, place: EntityId, note: String?): Person =
        person.remembering(CharacterMemory(world.hour, world.playerId, event, impact, place, note?.take(180)))
}

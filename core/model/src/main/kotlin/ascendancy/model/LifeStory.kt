package ascendancy.model

import kotlinx.serialization.Serializable

enum class StoryKind(val label: String) { BEGIN("Aufbruch"), DUTY("Dienst"), CAREER("Laufbahn"), BATTLE("Gefecht"), BOND("Beziehung"), REUNION("Wiedersehen"), LOSS("Rückschlag"), CAPTIVITY("Gefangenschaft") }

/** One page of the player's own story. Everything in it has happened in this campaign. [key] keeps a thing from being told twice. */
@Serializable
data class StoryEntry(val key: String, val hour: Long, val kind: StoryKind, val title: String, val text: String, val placeId: EntityId? = null, val people: Set<EntityId> = emptySet(), val source: EntityId? = null)

/**
 * The personal chronicle. The chronicle of the world forgets after a while, this one does not.
 * [until] is the hour up to which the world has been read, [bonds] and [seen] are what is known about the people close to the player.
 */
@Serializable
data class LifeStory(val entries: List<StoryEntry> = emptyList(), val until: Long = -1, val bonds: Map<EntityId, RelationshipType> = emptyMap(), val seen: Map<EntityId, Long> = emptyMap(),
    /** Keys of things that were so before the campaign began. They are never told. */
    val before: Set<String> = emptySet()) {
    companion object { const val LIMIT = 160 }
}

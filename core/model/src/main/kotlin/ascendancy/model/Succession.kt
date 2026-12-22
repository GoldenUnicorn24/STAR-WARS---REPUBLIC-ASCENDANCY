package ascendancy.model

import kotlinx.serialization.Serializable

/** What somebody promises who wants to lead an organization. */
@Serializable
enum class Pledge(val label: String, val text: String) {
    CONTINUITY("Beständigkeit", "Zählt vor allem deine Beurteilung. Die bisherige Leitung geht im Guten."),
    REFORM("Erneuerung", "Zählt vor allem deine Fähigkeiten. Nicht alle werden es mögen."),
    PEOPLE("Zusammenhalt", "Zählt vor allem, wer dir vertraut."),
}

/** The leading post of the own organization is decided anew: the player stands against somebody who works there. */
@Serializable
data class Succession(
    val postId: EntityId, val sourceId: EntityId, val holderId: EntityId?, val rivalId: EntityId?, val pledge: Pledge, val startHour: Long, val decideHour: Long,
    val won: Boolean? = null, val result: String = "",
) {
    companion object { const val DAYS = 10; const val REST = 60 }
}

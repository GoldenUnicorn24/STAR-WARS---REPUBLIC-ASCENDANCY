package ascendancy.simulation.ai

import ascendancy.model.EntityId
import ascendancy.model.WorldState
import ascendancy.simulation.Intent

/**
 * Action Bridge foundation for Holokommunikation and free-text commands.
 * Validates prerequisites centrally; dialogue layer never mutates WorldState.
 * Delays are based on game time, not network.
 */
object HolocommBridge {
    data class ActionRequest(
        val actor: EntityId,
        val target: EntityId?,
        val intent: Intent,
        val parameters: Map<String, String>,
        val relativeTime: String? = null
    )

    data class ActionResult(
        val accepted: Boolean,
        val reason: String,
        val taskCreated: Boolean = false,
        val replyHint: String
    )

    fun validate(world: WorldState, request: ActionRequest): ActionResult {
        if (request.intent == Intent.MISSION && request.target == null) {
            return ActionResult(false, "Kein Zielsystem oder Flotte angegeben", replyHint = "Wohin soll die Flotte vorbereitet werden?")
        }
        // Further checks (rank, resources, location, availability) belong in the simulation command layer.
        return ActionResult(true, "Voraussetzungen grundsätzlich erfüllt", true, "Auftrag wird vorbereitet.")
    }
}

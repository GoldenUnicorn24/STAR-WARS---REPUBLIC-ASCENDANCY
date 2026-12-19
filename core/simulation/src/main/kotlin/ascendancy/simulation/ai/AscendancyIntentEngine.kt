package ascendancy.simulation.ai

import ascendancy.model.EntityId
import ascendancy.simulation.Intent
import ascendancy.simulation.Reading
import ascendancy.simulation.WorldState

/**
 * Structured result of the local Intent Engine (Ascendancy AI Engine 1.0 foundation).
 * Parsing, context, decision, dialogue formulation and execution stay separated.
 * The dialogue layer never mutates WorldState directly.
 */
data class IntentResult(
    val intent: Intent,
    val confidence: Float, // 0.0–1.0
    val entities: Map<String, EntityId> = emptyMap(),
    val missing: List<String> = emptyList(),
    val negated: Boolean = false,
    val relativeTime: String? = null, // e.g. "morgen", "heute"
    val rawText: String
) {
    val isActionable get() = confidence >= 0.55f && !negated && missing.isEmpty()
    val needsClarification get() = confidence < 0.4f || missing.isNotEmpty()
}

/**
 * Modular local Intent Engine – pure Kotlin, no external models, no network.
 * Builds on the existing rule-based Intents/Reading system.
 * Target memory footprint for dialogue data remains small (development budget 5–30 MB including assets).
 */
object AscendancyIntentEngine {

    /**
     * Parse free German text into a structured IntentResult.
     * Handles negations, relative time, and entity extraction via the existing Intents.read.
     */
    fun parse(world: WorldState, text: String, contextTopic: String? = null): IntentResult {
        val reading: Reading = ascendancy.simulation.Intents.read(world, text, contextTopic)
        val lower = text.lowercase()
        val negated = listOf("nicht", "kein", "keine", "keines", "niemals", "nie").any { lower.contains(it) } &&
            !lower.contains("nicht wahr") && !lower.contains("nicht so")

        val relative = when {
            lower.contains("morgen") -> "morgen"
            lower.contains("heute") -> "heute"
            lower.contains("uebermorgen") || lower.contains("übermorgen") -> "übermorgen"
            else -> null
        }

        val entities = buildMap {
            reading.system?.let { put("system", it) }
            reading.fleet?.let { put("fleet", it) }
            reading.ship?.let { put("ship", it) }
            reading.person?.let { put("person", it) }
        }

        val confidence = when (reading.intent) {
            Intent.UNKNOWN -> 0.15f
            Intent.GREETING, Intent.FAREWELL, Intent.THANKS, Intent.YES, Intent.NO -> 0.9f
            Intent.MISSION, Intent.SUPPLY, Intent.REPAIR, Intent.REINFORCE -> 0.75f
            else -> 0.65f
        }.let { if (negated) it * 0.7f else it }

        val missing = mutableListOf<String>()
        if (reading.intent in setOf(Intent.MISSION, Intent.REINFORCE) && reading.system == null && reading.fleet == null) {
            missing += "ziel"
        }
        if (reading.intent == Intent.MISSION && reading.mission == null) {
            missing += "missionsart"
        }

        return IntentResult(
            intent = reading.intent,
            confidence = confidence.coerceIn(0f, 1f),
            entities = entities,
            missing = missing,
            negated = negated,
            relativeTime = relative,
            rawText = text
        )
    }

    /**
     * Example supported action intents for World Awareness / Action Bridge.
     * Validation of prerequisites (rank, resources, location, availability) happens in the simulation layer, not here.
     */
    fun supportedActionIntents(): Set<Intent> = setOf(
        Intent.MISSION, Intent.SUPPLY, Intent.REPAIR, Intent.CREW, Intent.REINFORCE, Intent.MEET, Intent.CAREER
    )
}

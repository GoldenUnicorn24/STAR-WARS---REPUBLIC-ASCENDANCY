package ascendancy.simulation.ai

import ascendancy.model.CharacterPersonality

/**
 * Personality Engine for Ascendancy AI Engine 1.0.
 * Uses existing CharacterPersonality fields (ambition, loyalty, empathy, courage, risk, assertiveness).
 * Speech register and decision weights influence phrasing and choices without altering facts.
 */
object PersonalityEngine {
    fun speechRegister(personality: CharacterPersonality): String = when {
        personality.empathy > 70 && personality.assertiveness < 50 -> "diplomatisch, zurückhaltend"
        personality.assertiveness > 70 && personality.courage > 60 -> "direkt, fordernd"
        personality.integrity > 75 -> "formell, präzise"
        else -> "sachlich"
    }

    fun decisionWeight(personality: CharacterPersonality, riskLevel: Float): Float =
        ((personality.ambition * 0.3f + personality.loyalty * 0.2f + personality.courage * 0.2f) / 100f
            - riskLevel * (personality.risk / 100f)).coerceIn(0f, 1f)
}

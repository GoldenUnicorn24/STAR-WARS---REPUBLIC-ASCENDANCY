package ascendancy.simulation.ai

import ascendancy.model.EntityId

/**
 * Memory Engine foundation: structured memories with importance and summarisation budget.
 * Limits growth; important promises are retained.
 */
data class StructuredMemory(
    val id: String,
    val hour: Long,
    val participants: List<EntityId>,
    val kind: String, // conversation, promise, mission, conflict, order
    val importance: Int, // 1-10
    val summary: String,
    val gameEventRef: String? = null
)

object MemoryEngine {
    private const val MAX_ACTIVE = 40

    fun retain(existing: List<StructuredMemory>, new: StructuredMemory): List<StructuredMemory> {
        val all = (existing + new).sortedByDescending { it.importance }
        return all.take(MAX_ACTIVE)
    }

    fun summariseOld(memories: List<StructuredMemory>): String =
        memories.filter { it.importance < 4 }.joinToString("; ") { it.summary }.take(200)
}

package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class EventKind(val label: String, val prominent: Boolean = false) {
    APPLICATION("Bewerbung"), RECOMMENDATION("Empfehlung"), APPOINTMENT("Ernennung", true),
    PROMOTION("Beförderung", true), TRANSFER("Versetzung", true), RESIGNATION("Rücktritt", true),
    DISMISSAL("Entlassung", true), TERM_ENDED("Amtszeit beendet", true), ORGANIZATION("Organisation", true),
    MEMBERSHIP("Mitgliedschaft", true), DELEGATION("Vollmacht"), TRAINING("Ausbildung"), PERSONNEL_RECORD("Personalakte"),
    RELATIONSHIP("Beziehung", true), CONFLICT("Konflikt", true), BIRTHDAY("Geburtstag"),
    SHORTAGE("Engpass", true), READINESS("Bereitschaft", true), CRISIS("Krise", true),
    FLEET_MOVEMENT("Flottenbewegung", true), PRODUCTION("Produktion", true), CONTRACT_ENDED("Vertrag abgelaufen", true),
    OFFENSIVE("Offensive", true), BLOCKADE("Blockade", true), TERRITORY("Machtwechsel", true), CASUALTY("Verwundung", true), CAPTIVITY("Gefangenschaft", true),
    REBUILT("Wiederaufbau", true),
    COUNCIL("Beschluss", true), TREATY("Abkommen", true),
}

@Serializable
data class WorldEvent(
    val id: EntityId,
    val hour: Long,
    val kind: EventKind,
    val triggerId: EntityId?,
    val people: Set<EntityId> = emptySet(),
    val organizations: Set<EntityId> = emptySet(),
    val systemId: EntityId? = null,
    val cause: String,
    val effect: String,
    val featured: Boolean = false,
)

@Serializable
data class HistoricalRecord(
    val year: Long,
    val kind: EventKind,
    val count: Long,
)

/** Recent full events plus bounded yearly counts for events beyond the retention window. */
@Serializable
data class Chronicle(
    val recent: List<WorldEvent> = emptyList(),
    val archive: List<HistoricalRecord> = emptyList(),
    val milestones: List<WorldEvent> = emptyList(),
) {
    fun searchable() = recent.asReversed() + milestones.asReversed()

    fun append(event: WorldEvent): Chronicle {
        if (recent.size < 512) return copy(recent = recent + event)
        val expired = recent.take(64)
        val counts = archive.associate { (it.year to it.kind) to it.count }.toMutableMap()
        for (old in expired) {
            val year = old.hour / GalacticCalendar.YEAR
            val key = year to old.kind
            counts[key] = (counts[key] ?: 0L) + 1
        }
        val floor = event.hour / GalacticCalendar.YEAR - 49
        val compacted = counts.entries.groupingBy { (key, _) ->
            (if (key.first < floor) -1L else key.first) to key.second
        }.fold(0L) { total, entry -> total + entry.value }
        return Chronicle(
            recent.drop(64) + event, compacted.map { (key, count) -> HistoricalRecord(key.first, key.second, count) },
            (milestones + expired.filter { it.featured }).takeLast(384),
        )
    }
}

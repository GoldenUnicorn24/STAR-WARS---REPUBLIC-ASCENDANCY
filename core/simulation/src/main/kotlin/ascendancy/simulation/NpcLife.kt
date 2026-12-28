package ascendancy.simulation

import ascendancy.model.*

/**
 * The small, fixed life behind every person: family, how they came to the service, what they like to eat, what annoys them, what they fear, what they dream of and one habit.
 * Nothing of it is stored. It follows from the person alone, so it is the same in every conversation and in every version of a save.
 * The words stand in leben.tsv, which tools/ascendancy-ai/leben.py writes from the texts ASCENDANCY AI was trained with.
 */
object NpcLife {
    enum class Field(val key: String) { FAMILY("familie"), PATH("weg"), DISH("essen"), DISLIKE("hasst"), FEAR("angst"), WISH("wunsch"), HABIT("eigen") }
    private const val GROWN = 26

    private val table: Map<Field, List<Pair<String, String>>> by lazy {
        val lines = checkNotNull(NpcLife::class.java.getResourceAsStream("/ascendancy/leben.tsv")) { "Die Lebensläufe fehlen." }.bufferedReader().readLines().filter { it.isNotBlank() }.map { it.split('\t') }
        Field.entries.associateWith { f -> lines.filter { it[0] == f.key }.map { it[1] to it[2] } }
    }

    /** Known characters have a life of their own, and nobody makes one up for them. Somebody whose relatives live in this campaign gets no second family either. */
    fun of(w: WorldState, p: Person): Map<Field, String> {
        if (p.knownCharacter || p.id == w.playerId) return emptyMap()
        // The age at the beginning of the campaign, so that nobody changes their past on a birthday.
        val then = p.birthHour?.let { (-it / (24 * 365)).toInt() } ?: p.age
        val groups = if (p.isClone) setOf("klon") else if (w.membershipsByPerson[p.id].orEmpty().any { it.organizationId == JointCommand.jediOrder }) setOf("jedi") else setOf("alle", if (then >= GROWN) "reif" else "jung")
        val kin = w.relationshipsByPerson[p.id].orEmpty().any { RelationshipType.FAMILY in it.types }
        return table.filterKeys { it != Field.FAMILY || !kin }.mapValues { (field, all) -> val own = all.filter { it.first in groups }.ifEmpty { all.filter { it.first == "alle" } }; own[Math.floorMod(p.id.value.hashCode() * 31 + field.ordinal * 104_729, 1_000_003) % own.size].second }
    }
}

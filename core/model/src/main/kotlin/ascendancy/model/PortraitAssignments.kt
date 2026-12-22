package ascendancy.model

/** Who gets which general face. A face once assigned is stored with the person: new assets and later careers never change it. */
object PortraitAssignments {
    private val named = setOf(
        "vey", "sen", "mere", "tal", "rin", "oss", "keth", "sarn",
        "bex", "thae", "orr", "vekk", "supreme", "reserve", "patrol", "mon-mothma",
        "cis-admiral",
        "gar-general",
        "jedi-mentor",
        "militia-lead",
        "harbor-master",
        "north-commander",
        "rim-commander",
        "cis-north-commander",
        "cis-west-commander",
    ).map { EntityId("person.$it") }.toSet()

    /** A general face: group, gender and number, how old it looks, and whether it was made for this project. */
    data class Face(val key: String, val age: Int, val own: Boolean) {
        val id get() = AssetId("portrait.pool.$key")
        val gender get() = key.substringAfter('.').substringBefore('.')
        val group get() = key.substringBefore('.')
    }

    val faces = listOf(
        Face("navy.female.01", 28, false), Face("navy.female.02", 32, false), Face("navy.female.03", 45, false), Face("navy.female.04", 31, true), Face("navy.female.05", 49, true),
        Face("navy.male.01", 27, false), Face("navy.male.02", 44, false), Face("navy.male.03", 54, false), Face("navy.male.04", 33, true), Face("navy.male.05", 58, true),
        Face("army.female.01", 36, false), Face("army.female.02", 28, true), Face("army.female.03", 41, true),
        Face("army.male.01", 42, false), Face("army.male.02", 36, true), Face("army.male.03", 44, true), Face("army.male.04", 27, true),
        Face("civil.female.01", 35, false), Face("civil.female.02", 37, true), Face("civil.female.03", 26, true), Face("civil.female.04", 63, true), Face("civil.female.05", 44, true),
        Face("civil.male.01", 46, false), Face("civil.male.02", 39, true), Face("civil.male.03", 61, true), Face("civil.male.04", 30, true), Face("civil.male.05", 50, true),
        Face("cis.female.01", 34, false), Face("cis.female.02", 46, true), Face("cis.female.03", 33, true), Face("cis.female.04", 57, true),
        Face("cis.male.01", 52, false), Face("cis.male.02", 54, true), Face("cis.male.03", 42, true), Face("cis.male.04", 35, true),
        Face("jedi.female.01", 24, true), Face("jedi.female.02", 52, true),
        Face("jedi.male.01", 25, true), Face("jedi.male.02", 55, true),
        Face("navy.female.06", 31, true),
        Face("navy.female.07", 49, true),
        Face("navy.male.06", 33, true),
        Face("navy.male.07", 58, true),
        Face("jedi.female.03", 24, true),
        Face("jedi.female.04", 52, true),
        Face("jedi.male.03", 25, true),
        Face("jedi.male.04", 55, true),
        Face("army.female.04", 26, true),
        Face("army.female.05", 51, true),
        Face("army.male.05", 29, true),
        Face("army.male.06", 47, true),
        Face("civil.female.06", 28, true),
        Face("civil.female.07", 60, true),
        Face("civil.male.06", 32, true),
        Face("civil.male.07", 64, true),
        Face("cis.female.05", 30, true),
        Face("cis.female.06", 55, true),
        Face("cis.male.05", 29, true),
        Face("cis.male.06", 60, true),
        Face("jedi.female.05", 19, true),
        Face("jedi.female.06", 39, true),
        Face("jedi.male.05", 20, true),
        Face("jedi.male.06", 41, true),
        Face("navy.female.08", 21, true),
        Face("navy.female.09", 40, true),
        Face("navy.male.08", 22, true),
        Face("navy.male.09", 46, true),
        Face("navy.female.10", 35, true),
        Face("civil.male.08", 31, true),
        Face("civil.male.09", 55, true),
    )

    private fun gender(person: Person) = when (person.gender.ifBlank { person.pronouns }.lowercase()) {
        "weiblich", "female", "sie/ihr", "she/her" -> "female"
        "männlich", "male", "er/ihm", "he/him" -> "male"
        else -> null
    }

    /**
     * The general face for a person without an own picture. [used] says how often each face is already in the campaign: the least used one that fits
     * the age is taken. The same person in the same campaign always gets the same one, and a saved assignment is never touched.
     */
    fun initial(person: Person, allegiance: Allegiance, track: ServiceTrack?, used: Map<String, Int> = emptyMap(), campaignSeed: Long = OpeningScenario.SEED): AssetId? {
        person.portrait?.let { return it }
        if (person.id in named) return AssetId("portrait.${person.id.value.removePrefix("person.")}")
        if (CanonRegister.forPerson(person.id) != null) return null // Never invent a face for a known figure.
        val gender = gender(person) ?: return null
        val group = when {
            track == ServiceTrack.JEDI -> "jedi"
            allegiance == Allegiance.SEPARATIST -> "cis"
            track == ServiceTrack.NAVY -> "navy"
            track == ServiceTrack.ARMY -> "army"
            else -> "civil"
        }
        // The user-designed companion stays tied to its editor identity, not to the random world.
        val identity = if (person.id == Encounters.companion) person.id.value else "${campaignSeed}:${person.id.value}"
        val hash = identity.fold(0x811c9dc5u) { h, c -> (h xor c.code.toUInt()) * 0x01000193u }
        val age = (person.biologicalAge ?: person.age).takeIf { it > 0 }
        val pool = faces.filter { it.group == group && it.gender == gender }
        return pool.withIndex().minByOrNull { (i, face) ->
            val off = age?.let { (kotlin.math.abs(it - face.age) - 7).coerceAtLeast(0) } ?: 0
            // Ten years beside the age weigh as much as one more person with the same face.
            (used[face.id.value] ?: 0) * 100 + off * 10 + ((hash + i.toUInt() * 7u) % 13u).toInt()
        }?.value?.id
    }

    fun initialize(world: WorldState): WorldState {
        fun needsFace(person: Person) = person.id != world.playerId && person.portrait == null &&
            (person.id in named || CanonRegister.forPerson(person.id) == null)
        if (world.people.none(::needsFace)) return world
        val used = world.people.filter { it.id != world.playerId && CanonRegister.forPerson(it.id) == null }.mapNotNull { it.portrait?.value }.groupingBy { it }.eachCount().toMutableMap()
        return world.copy(people = world.people.map { person ->
            if (!needsFace(person)) return@map person
            val allegiance = world.factions.firstOrNull { it.id == person.factionId }?.allegiance ?: Allegiance.NEUTRAL
            val ranks = world.membershipsByPerson[person.id].orEmpty().mapNotNull { world.ranksById[it.rankId] }
            // A Jedi stays one while holding a wartime command. The figure the player designed looks as it did in the editor.
            val track = if (ranks.any { it.track == ServiceTrack.JEDI }) ServiceTrack.JEDI else ranks.maxByOrNull { it.level }?.track
            val face = initial(person, allegiance, track, if (person.id == Encounters.companion) emptyMap() else used, world.seed)
            if (face != null && CanonRegister.forPerson(person.id) == null) used.merge(face.value, 1, Int::plus)
            person.copy(portrait = face)
        })
    }
}

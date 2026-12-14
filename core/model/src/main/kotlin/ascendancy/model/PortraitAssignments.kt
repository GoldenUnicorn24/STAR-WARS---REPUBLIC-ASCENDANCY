package ascendancy.model

/** Frozen scenario-2 IDs. Manifest ordering, new assets and later careers never reroll a face. */
object PortraitAssignments {
    private val named = setOf(
        "vey", "sen", "mere", "tal", "rin", "oss", "keth", "sarn",
        "bex", "thae", "orr", "vekk", "supreme", "reserve", "patrol", "mon-mothma",
    ).map { EntityId("person.$it") }.toSet()

    fun initial(person: Person, allegiance: Allegiance, track: ServiceTrack?): AssetId? {
        person.portrait?.let { return it }
        if (person.id in named) return AssetId("portrait.${person.id.value.removePrefix("person.")}")
        val gender = when (person.gender.ifBlank { person.pronouns }.lowercase()) {
            "weiblich", "female", "sie/ihr", "she/her" -> "female"
            "männlich", "male", "er/ihm", "he/him" -> "male"
            else -> return null
        }
        val group = when {
            allegiance == Allegiance.SEPARATIST -> "cis"
            track == ServiceTrack.NAVY -> "navy"
            track == ServiceTrack.ARMY -> "army"
            else -> "civil"
        }
        val hash = person.id.value.fold(0x811c9dc5u) { h, c -> (h xor c.code.toUInt()) * 0x01000193u }
        val index = if (group == "navy") 1 + (hash % 3u).toInt() else 1
        return AssetId("portrait.pool.$group.$gender.0$index")
    }

    fun initialize(world: WorldState): WorldState {
        if (world.people.none { it.id != world.playerId && it.portrait == null }) return world
        return world.copy(people = world.people.map { person ->
            if (person.id == world.playerId || person.portrait != null) return@map person
            val allegiance = world.factions.firstOrNull { it.id == person.factionId }?.allegiance ?: Allegiance.NEUTRAL
            val rank = world.membershipsByPerson[person.id].orEmpty()
                .mapNotNull { world.ranksById[it.rankId] }.maxByOrNull { it.level }
            person.copy(portrait = initial(person, allegiance, rank?.track))
        })
    }
}

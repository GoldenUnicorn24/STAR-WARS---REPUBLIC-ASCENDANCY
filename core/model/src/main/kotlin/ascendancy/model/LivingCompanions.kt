package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class MentoringFocus(val label: String, val skill: Skill) {
    TACTICS("Taktik & Gefechtsführung", Skill.TACTICS),
    DIPLOMACY("Diplomatie & Vermittlung", Skill.DIPLOMACY),
    DISCIPLINE("Macht & Disziplin", Skill.DISCIPLINE),
    LEADERSHIP("Führung & Moral", Skill.LEADERSHIP),
    STRATEGY("Strategie & Operationen", Skill.STRATEGY),
    ADMINISTRATION("Logistik & Verwaltung", Skill.ADMINISTRATION),
}

@Serializable
enum class MentorStatus(val label: String) {
    ACTIVE("Aktiv"),
    PAUSED("Pausiert"),
    COMPLETED("Abgeschlossen"),
    ENDED("Beendet"),
}

@Serializable
data class MentorPlanStep(
    val focus: MentoringFocus,
    val targetSkill: Int,
    val completedSessions: Int = 0,
    val requiredSessions: Int = 3,
) {
    val completed: Boolean get() = completedSessions >= requiredSessions
}

/** Persistent mentor/student relationship with real responsibility, training plan, history and anti-farming timestamp. */
@Serializable
data class MentorRelationship(
    val id: EntityId,
    val mentorId: EntityId,
    val studentId: EntityId,
    val responsibility: String,
    val startedHour: Long,
    val status: MentorStatus = MentorStatus.ACTIVE,
    val currentGoal: String,
    val plan: List<MentorPlanStep> = emptyList(),
    val history: List<String> = emptyList(),
    val lastSessionHour: Long? = null,
)

@Serializable
data class MentoringSession(
    val id: EntityId,
    val mentorId: EntityId,
    val studentId: EntityId,
    val focus: MentoringFocus,
    val hour: Long,
    val skillGain: Int,
    val note: String,
)

@Serializable
enum class PersonalInteractionKind(val label: String, val romantic: Boolean = false) {
    OFF_DUTY_DINNER("Freizeit-Treffen abseits des Dienstes"),
    COUNSEL("Vertrauliches Gespräch"),
    RECONCILE("Aussprechen & Vertrauen stärken"),
    DEEPEN_BOND("Freiwillige Bindung vertiefen", romantic = true),
}

@Serializable
enum class HoloChannel(val label: String) {
    SENATE("Senatskanal"),
    FRONT_DISPATCH("Frontbericht"),
    JEDI_ARCHIVE("Jedi-Archiv"),
    FLEET_NET("Flotten-HoloNet"),
    CIVIL_WIRE("Galaktische Presse"),
}

@Serializable
data class HoloBroadcast(
    val id: EntityId,
    val hour: Long,
    val channel: HoloChannel,
    val headline: String,
    val body: String,
    val systemId: EntityId? = null,
    val authorId: EntityId? = null,
)

/** Canonical interactive NPCs (Obi-Wan, Rex, Ahsoka, Yularen, Padmé, Anakin) as real People in the simulation. */
object CanonicalNpcCatalog {
    val OBI_WAN = EntityId("person.canon.obi-wan")
    val REX = EntityId("person.canon.rex")
    val AHSOKA = EntityId("person.canon.ahsoka")
    val YULAREN = EntityId("person.canon.yularen")
    val PADME = EntityId("person.canon.padme")
    val ANAKIN = EntityId("person.canon.anakin")

    private data class Posting(
        val key: String, val system: String, val role: String, val faction: String = "faction.republic",
        val gender: CharacterGender = CharacterGender.MALE, val strength: Skill = Skill.LEADERSHIP,
        val nature: CompanionNature = CompanionNature.CALM, val clone: Boolean = false,
    )

    // Locations and numerical simulation values are the scenario's own starting positions.
    private val additional = listOf(
        Posting("yoda", "coruscant", "Großmeister · Jedi-Orden", strength = Skill.DISCIPLINE),
        Posting("mace-windu", "coruscant", "Jedi-Meister · Hoher Rat", strength = Skill.COMBAT, nature = CompanionNature.RESERVED),
        Posting("plo-koon", "coruscant", "Jedi-Meister · Hoher Rat", strength = Skill.STRATEGY),
        Posting("kit-fisto", "coruscant", "Jedi-Meister", strength = Skill.COMBAT, nature = CompanionNature.WARM),
        Posting("shaak-ti", "kamino", "Jedi-Meisterin · Hoher Rat, Klonausbildung", gender = CharacterGender.FEMALE, strength = Skill.DISCIPLINE),
        Posting("luminara-unduli", "coruscant", "Jedi-Meisterin", gender = CharacterGender.FEMALE, strength = Skill.DISCIPLINE),
        Posting("barriss-offee", "coruscant", "Padawan", gender = CharacterGender.FEMALE, strength = Skill.INTELLIGENCE, nature = CompanionNature.RESERVED),
        Posting("aayla-secura", "coruscant", "Jedi-Ritterin", gender = CharacterGender.FEMALE, strength = Skill.TACTICS),
        Posting("jocasta-nu", "coruscant", "Leiterin der Jedi-Archive", gender = CharacterGender.FEMALE, strength = Skill.INTELLIGENCE),
        Posting("bail-organa", "coruscant", "Senator für Alderaan", strength = Skill.DIPLOMACY),
        Posting("palpatine", "coruscant", "Oberster Kanzler · Galaktischer Senat", strength = Skill.POLITICS, nature = CompanionNature.DRIVEN),
        Posting("cody", "kamino", "Klon-Commander · 212. Angriffsbataillon", strength = Skill.TACTICS, clone = true),
        Posting("wolffe", "kamino", "Klon-Commander · 104. Bataillon", strength = Skill.LEADERSHIP, clone = true),
        Posting("dooku", "serenno", "Anführer der Separatisten", "faction.cis", strength = Skill.POLITICS, nature = CompanionNature.DRIVEN),
        Posting("grievous", "geonosis", "Befehlshaber der Droidenarmee", "faction.cis", strength = Skill.TACTICS, nature = CompanionNature.BOLD),
        Posting("nute-gunray", "geonosis", "Vizekönig der Handelsföderation", "faction.cis", strength = Skill.ECONOMICS, nature = CompanionNature.DRIVEN),
        Posting("poggle-the-lesser", "geonosis", "Erzherzog von Geonosis", "faction.cis", strength = Skill.ADMINISTRATION),
        Posting("wat-tambor", "geonosis", "Leitung der Techno-Union", "faction.cis", strength = Skill.ECONOMICS),
    )
    private fun Posting.id() = EntityId("person.canon.$key")
    private val established = setOf(OBI_WAN, REX, AHSOKA, YULAREN, PADME, ANAKIN)
    val ALL_IDS: Set<EntityId> = established + additional.map { it.id() }
    val PUBLIC_IDS: Set<EntityId> = established + additional.filter { it.key in
        setOf("yoda", "mace-windu", "plo-koon", "jocasta-nu", "bail-organa", "palpatine", "cody", "wolffe", "dooku", "nute-gunray")
    }.map { it.id() }

    /** Idempotently installs any missing canonical NPCs without duplicating, altering existing people/IDs, or shifting world.nextId/relationships. */
    fun ensureInstalled(world: WorldState): WorldState {
        val republic = world.factions.firstOrNull { it.allegiance == Allegiance.REPUBLIC } ?: return world
        val missing = createRoster(republic.id, world.systemsById).filter { it.id !in world.peopleById }
        if (missing.isEmpty()) return world
        val updated = world.copy(
            people = world.people + missing,
            holoBroadcasts = if (world.holoBroadcasts.isEmpty()) listOf(
                HoloBroadcast(
                    id = EntityId("holo.canon.intro"),
                    hour = world.hour,
                    channel = HoloChannel.SENATE,
                    headline = "Republikanische Führung meldet Einsatzbereitschaft",
                    body = "General Obi-Wan Kenobi, Captain Rex (CT-7567), Ahsoka Tano, Admiral Yularen, Senatorin Padmé Amidala und General Anakin Skywalker koordinieren die Kern- und Randsektoren.",
                    systemId = EntityId("system.coruscant"),
                ),
            ) else world.holoBroadcasts,
        )
        return PortraitAssignments.initialize(updated)
    }

    fun createRoster(republicId: EntityId, systems: Map<EntityId, StarSystem>): List<Person> {
        val coruscant = EntityId("system.coruscant").takeIf { it in systems } ?: systems.keys.first()
        val kuat = EntityId("system.kuat").takeIf { it in systems } ?: coruscant
        val naboo = EntityId("system.naboo").takeIf { it in systems } ?: coruscant
        val kamino = EntityId("system.kamino").takeIf { it in systems } ?: kuat
        val tatooine = EntityId("system.tatooine").takeIf { it in systems } ?: coruscant
        return listOf(
            Person(
                id = OBI_WAN, name = "Obi-Wan Kenobi", origin = coruscant, age = 35,
                pronouns = CharacterGender.MALE.pronouns, gender = CharacterGender.MALE.label,
                duty = "Jedi-Meister & General · Hoher Rat", factionId = republicId, locationId = coruscant,
                knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(Skill.TACTICS to 82, Skill.STRATEGY to 80, Skill.LEADERSHIP to 84, Skill.DIPLOMACY to 90, Skill.DISCIPLINE to 92, Skill.INTELLIGENCE to 76)),
            ),
            Person(
                id = REX, name = "Captain Rex (CT-7567)", origin = kamino, age = 10, biologicalAge = 20, isClone = true,
                pronouns = CharacterGender.MALE.pronouns, gender = CharacterGender.MALE.label,
                duty = "Clone Captain · 501. Legion", factionId = republicId, locationId = kuat,
                knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(Skill.TACTICS to 86, Skill.STRATEGY to 70, Skill.LEADERSHIP to 88, Skill.DISCIPLINE to 90, Skill.INTELLIGENCE to 72)),
            ),
            Person(
                // The sources say 14 at the beginning of the war. The game shows nobody under 16 in service, this is its own deviation.
                id = AHSOKA, name = "Ahsoka Tano", origin = coruscant, age = 16,
                pronouns = CharacterGender.FEMALE.pronouns, gender = CharacterGender.FEMALE.label,
                duty = "Jedi-Padawan · Jedi-Orden", factionId = republicId, locationId = coruscant,
                knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(Skill.TACTICS to 74, Skill.LEADERSHIP to 70, Skill.DIPLOMACY to 68, Skill.DISCIPLINE to 76, Skill.INTELLIGENCE to 72)),
            ),
            Person(
                id = YULAREN, name = "Admiral Wullf Yularen", origin = coruscant, age = 52,
                pronouns = CharacterGender.MALE.pronouns, gender = CharacterGender.MALE.label,
                duty = "Flottenadmiral · Republikanische Flotte", factionId = republicId, locationId = kuat,
                knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(Skill.TACTICS to 84, Skill.STRATEGY to 90, Skill.LEADERSHIP to 86, Skill.ADMINISTRATION to 85, Skill.DISCIPLINE to 88)),
            ),
            Person(
                id = PADME, name = "Padmé Amidala", origin = naboo, age = 24,
                pronouns = CharacterGender.FEMALE.pronouns, gender = CharacterGender.FEMALE.label,
                duty = "Senatorin von Naboo · Galaktischer Senat", factionId = republicId, locationId = coruscant,
                knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(Skill.DIPLOMACY to 94, Skill.ADMINISTRATION to 82, Skill.LEADERSHIP to 84, Skill.ECONOMICS to 78, Skill.INTELLIGENCE to 76)),
            ),
            Person(
                id = ANAKIN, name = "Anakin Skywalker", origin = tatooine, age = 20,
                pronouns = CharacterGender.MALE.pronouns, gender = CharacterGender.MALE.label,
                duty = "Jedi-Ritter & General · 501. Legion", factionId = republicId, locationId = coruscant,
                knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(Skill.TACTICS to 92, Skill.STRATEGY to 78, Skill.LEADERSHIP to 86, Skill.DISCIPLINE to 66, Skill.INTELLIGENCE to 74)),
            ),
        ) + additional.map { post ->
            val entry = CanonRegister.get(post.key)
            val system = EntityId("system.${post.system}").takeIf { it in systems } ?: coruscant
            val faction = if (post.faction == "faction.republic") republicId else EntityId(post.faction)
            Person(
                id = post.id(), name = entry.name, origin = system, age = if (post.clone) 10 else 0,
                pronouns = post.gender.pronouns, duty = post.role, factionId = faction,
                gender = post.gender.label, locationId = system, biologicalAge = 20.takeIf { post.clone },
                isClone = post.clone, knownCharacter = true, important = true,
                skills = CharacterSkills(mapOf(post.strength to 74)),
                personality = post.nature.personality(), goals = listOf(CharacterGoal(GoalKind.TRAIN, 50)),
            )
        }
    }
}

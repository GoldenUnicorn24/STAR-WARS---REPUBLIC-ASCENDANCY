package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class GameMode(val label: String) { CAREER("Karriere"), SANDBOX("Sandbox"), CREATIVE("Kreativmodus") }

/** How much service money a command is granted. It never touches private accounts. */
@Serializable
enum class Funding(val label: String, val text: String) {
    BUILDUP("Aufbau", "Empfohlen für den Playtest. Große Anfangszuteilung, hohe tägliche Mittel und Zuweisungen für erfüllte Aufträge. Bau, Reisen und Reparatur kosten weiter Zeit und Ressourcen."),
    STANDARD("Standard", "Knappe Mittel wie bisher. Ein Flaggschiff ist erst nach längerem Sparen möglich."),
    RESERVE("Startreserve", "Standard mit etwas mehr Mitteln zu Beginn. Nur in der Sandbox."),
}

@Serializable
data class RuleProfile(
    val mode: GameMode = GameMode.CAREER,
    val freeAppointments: Boolean = false,
    val unlimitedResources: Boolean = false,
    /** Form of the reserve before format 11. Kept so that old saves and drafts keep their rule. */
    val reserveBudget: Boolean = false,
    val funding: Funding = if (reserveBudget) Funding.RESERVE else Funding.STANDARD,
    val difficulty: Difficulty = Difficulty.STANDARD,
) {
    fun funded(value: Funding) = copy(reserveBudget = value == Funding.RESERVE, funding = value)
    val valid get() = (mode == GameMode.CREATIVE || !freeAppointments && !unlimitedResources) &&
        reserveBudget == (funding == Funding.RESERVE) && (!reserveBudget || mode == GameMode.SANDBOX)
}

enum class StartingRole(val label: String, val description: String) {
    OFFICER("Marineoffizier", "Stabsdienst, Ausbildung und Bewerbungen innerhalb der Marine."),
    COMMANDER("Flottenkommandant", "Befehle für den 1. Einsatzverband und Werftaufträge in Kuat."),
    ADMIRAL("Sektoradmiral", "Führt die Verbände und Werften des Sektorkommandos."),
    SUPREME("Oberbefehlshaber", "Übergeordnetes Mandat für die militärischen Organisationen der Republik."),
}

@Serializable
data class Organization(
    val id: EntityId,
    val name: String,
    val description: String,
    val factionId: EntityId,
    val parentId: EntityId? = null,
    val systemId: EntityId? = null,
    val ownerPersonId: EntityId? = null,
    val accountId: EntityId? = null,
    val foundedHour: Long = 0,
    val artwork: AssetId = AssetId(id.value),
)

@Serializable
enum class ServiceTrack {
    NAVY, ARMY, CIVIL, CORPORATE, JEDI,
    /** Wartime command held next to the rank of the person's own service, e.g. a Jedi Knight serving as General. */
    COMMAND,
    ENLISTED, WORK,
}

@Serializable
data class Rank(
    val id: EntityId,
    val name: String,
    val track: ServiceTrack,
    val level: Int,
    val serviceHours: Long = 0,
    val experience: Int = 0,
    val assessment: Int = 0,
    val recommendations: Int = 0,
)

@Serializable
data class OrganizationMembership(
    val id: EntityId,
    val personId: EntityId,
    val organizationId: EntityId,
    val joinedHour: Long,
    val rankId: EntityId? = null,
    val assessment: Int = 0,
)

@Serializable
enum class PositionKind { LEAD, DEPUTY, STAFF }

@Serializable
data class Position(
    val id: EntityId,
    val organizationId: EntityId,
    val roleId: EntityId,
    val name: String,
    val kind: PositionKind = PositionKind.STAFF,
    val requiredRankId: EntityId? = null,
    val coversChildren: Boolean = false,
    val exclusive: Boolean = true,
    /** Limits fleet and ground command to these units. Empty: every unit of the organization. */
    val units: Set<EntityId> = emptySet(),
    /** Shipyards and academies outside the organization that were released to this post. */
    val sites: Set<EntityId> = emptySet(),
    /** Credits a single production order may cost under this mandate. */
    val orderLimit: Long? = null,
)

@Serializable
data class Application(
    val id: EntityId,
    val personId: EntityId,
    val positionId: EntityId,
    val hour: Long,
)

@Serializable
data class Recommendation(
    val id: EntityId,
    val authorId: EntityId,
    val candidateId: EntityId,
    val positionId: EntityId,
    val hour: Long,
)

@Serializable
data class Delegation(
    val id: EntityId,
    val grantorId: EntityId,
    val granteeId: EntityId,
    val organizationId: EntityId,
    val permission: Permission,
    val startsHour: Long,
    val endsHour: Long,
)

@Serializable
enum class Skill(val label: String) {
    LEADERSHIP("Führung"), STRATEGY("Strategie"), TACTICS("Taktik"), DIPLOMACY("Diplomatie"),
    POLITICS("Politik"), ECONOMICS("Wirtschaft"), INTELLIGENCE("Intelligenz"),
    ADMINISTRATION("Verwaltung"), DISCIPLINE("Disziplin"), COMBAT("Kampferfahrung"),
}

@Serializable
data class CharacterSkills(val scores: Map<Skill, Int> = emptyMap()) {
    operator fun get(skill: Skill) = scores[skill] ?: 35

    fun improve(skill: Skill, amount: Int) = copy(scores = scores + (skill to (get(skill) + amount).coerceIn(0, 100)))
}

@Serializable
data class CharacterPersonality(
    val ambition: Int = 50,
    val loyalty: Int = 50,
    val empathy: Int = 50,
    val courage: Int = 50,
    val integrity: Int = 50,
    val risk: Int = 50,
    val assertiveness: Int = 50,
) {
    fun values() = listOf(ambition, loyalty, empathy, courage, integrity, risk, assertiveness)
}

@Serializable
data class CharacterCondition(
    val health: Int = 100,
    val morale: Int = 70,
    val stress: Int = 15,
    val satisfaction: Int = 60,
    val reputation: Int = 0,
    val experience: Int = 0,
)

@Serializable
enum class GoalKind { ADVANCE, TRAIN, CONNECTION }

@Serializable
data class CharacterGoal(val kind: GoalKind, val weight: Int)

@Serializable
data class CharacterMemory(
    val hour: Long,
    val otherId: EntityId?,
    val event: EventKind,
    val impact: Int,
    val placeId: EntityId? = null,
    /** What happened, in a few words. Only for things that are in the chronicle of this campaign. */
    val note: String? = null,
) {
    /** Never pushed out by everyday things. */
    val milestone get() = impact >= 6 || impact <= -8 || event == EventKind.CAPTIVITY || event == EventKind.PROMOTION
}

/** Adds a memory. When there are too many, old everyday ones go first, then similar ones, and milestones last. */
fun Person.remembering(memory: CharacterMemory): Person {
    val limit = if (important) 16 else 4
    var list = memories + memory
    while (list.size > limit) list = list - (list.dropLast(1).firstOrNull { !it.milestone } ?: list.first())
    return copy(memories = list)
}

@Serializable
enum class RelationshipType {
    ACQUAINTANCE, FRIEND, CLOSE_FRIEND, PARTNER, SPOUSE, FAMILY, COLLEAGUE, RIVAL, SUPERVISOR,
}

@Serializable
enum class Interaction(val label: String, val cooldown: Long) {
    CONTACT("Kontakt aufnehmen", 48), TALK("Gespräch führen", 24), FRIENDSHIP("Freundschaft vertiefen", 96),
    TIME_TOGETHER("Gemeinsame Zeit verbringen", 48), SUPPORT("Unterstützung anbieten", 96),
    PARTNERSHIP("Partnerschaft vorschlagen", 168), COOPERATE("Zusammenarbeit vereinbaren", 72),
    TRAIN("Gemeinsam trainieren", 72);

    /** Time the two of you spend on it. The campaign clock moves on by this much. */
    val hours get() = when (this) {
        CONTACT -> 1
        TALK, SUPPORT, PARTNERSHIP -> 2
        FRIENDSHIP, COOPERATE -> 3
        TIME_TOGETHER, TRAIN -> 5
    }
}

@Serializable
data class Relationship(
    val id: EntityId,
    val from: EntityId,
    val to: EntityId,
    val trust: Int = 0,
    val sympathy: Int = 0,
    val respect: Int = 0,
    val loyalty: Int = 0,
    val affection: Int = 0,
    val rivalry: Int = 0,
    val types: Set<RelationshipType> = emptySet(),
    val lastInteractionHour: Long? = null,
    val cooldownUntil: Long = 0,
)

@Serializable
data class Contract(
    val id: EntityId,
    val principalId: EntityId,
    val partnerId: EntityId,
    val description: String,
    val startsHour: Long,
    val endsHour: Long,
)

object GalacticCalendar {
    const val DAY = 24L
    const val YEAR = 365 * DAY
    private val months = listOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)

    data class Date(val elapsedYear: Long, val month: Int, val day: Int, val hour: Int) {
        val eraYear get() = if (elapsedYear < 22) "${22 - elapsedYear} VSY" else "${elapsedYear - 22} NSY"
    }

    fun date(hour: Long): Date {
        var day = (Math.floorMod(hour, YEAR) / DAY).toInt()
        val month = months.indexOfFirst { length ->
            if (day < length) true else {
                day -= length
                false
            }
        }
        return Date(Math.floorDiv(hour, YEAR), month + 1, day + 1, Math.floorMod(hour, DAY).toInt())
    }

    fun age(person: Person, hour: Long): Int =
        person.birthHour?.let { ((hour - it) / YEAR).coerceIn(0, Int.MAX_VALUE.toLong()).toInt() } ?: person.age
}

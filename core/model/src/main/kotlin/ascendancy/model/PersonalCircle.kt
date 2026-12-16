package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class CircleMode(val label: String, val description: String) {
    DYNAMIC("Dynamische Begegnungen", "Bekanntschaften entstehen im Dienst und auf Reisen. Nichts ist vorab festgelegt."),
    PARTNER("Eigene Figur", "Du entwirfst eine Person, die unabhängig von dir in der Galaxis lebt. Ob ihr euch näherkommt, ist offen."),
    NONE("Ohne Romantik", "Freundschaft und Dienst bleiben möglich. Partnerschaften werden nicht angeboten."),
}

@Serializable
enum class CompanionCareer(
    val label: String, val organization: String, val rank: String, val faction: String, val system: String, val duty: String,
) {
    JEDI("Jedi-Ritter", "org.jedi", "rank.jedi.knight", "faction.republic", "system.coruscant", "Jedi · Ordensdienst"),
    NAVY("Marineoffizier", "org.first", "rank.navy.ensign", "faction.republic", "system.kuat", "Brückendienst · 1. Einsatzverband"),
    MILITIA("Planetare Miliz", "org.militia", "rank.army.officer", "faction.republic", "system.corellia", "Milizdienst · Corellia"),
    CIVIL("Zivilberuf", "org.harbor", "rank.work.hand", "faction.republic", "system.corellia", "Frachtdisposition · Corellia"),
    TRANSIT("Neutrale Transitaufsicht", "org.trade", "rank.civil.officer", "faction.neutral", "system.vulpter", "Transitaufsicht · Vulpter"),
    SEPARATIST("Separatistische Flotte", "org.cis-fleet", "rank.navy.ensign", "faction.cis", "system.umbara", "Schiffsführung · Umbara"),
}

@Serializable
enum class CompanionNature(val label: String) {
    WARM("Herzlich"), DRIVEN("Ehrgeizig"), CALM("Besonnen"), BOLD("Wagemutig"), RESERVED("Zurückhaltend");

    fun personality() = when (this) {
        WARM -> CharacterPersonality(45, 60, 78, 52, 66, 40, 44)
        DRIVEN -> CharacterPersonality(82, 48, 46, 62, 52, 58, 74)
        CALM -> CharacterPersonality(48, 66, 62, 50, 74, 26, 46)
        BOLD -> CharacterPersonality(60, 50, 54, 84, 52, 78, 66)
        RESERVED -> CharacterPersonality(50, 64, 50, 48, 70, 32, 30)
    }
}

@Serializable
enum class MeetingKind(val label: String, val description: String) {
    CHILDHOOD("Aus der Kindheit", "Ihr kennt euch als Kinder von derselben Welt und habt euch aus den Augen verloren."),
    EXISTING("Bestehende Beziehung", "Ihr seid zum Kampagnenbeginn bereits ein Paar und beide erwachsen."),
    ACADEMY("Gleiche Dienststelle", "Ihr begegnet euch, wenn beide am Sitz derselben Organisation sind."),
    CHANCE("Zufallsbegegnung", "Ihr begegnet euch, wenn eure Wege euch in dasselbe System führen."),
    SERVICE("Gemeinsamer Dienst", "Ihr begegnet euch, wenn du einen Auftrag dort abschließt, wo die Person gerade ist."),
    ENEMY("Gegenseite im Gefecht", "Die Person führt ein gegnerisches Schiff. Kontakt entsteht nur nach einem Gefecht, das beide überstehen."),
}

@Serializable
data class CompanionDraft(
    val name: String = "",
    val pronouns: String = "",
    val gender: String = "",
    val age: Int = 26,
    val homeworldId: String = "system.corellia",
    val career: CompanionCareer = CompanionCareer.CIVIL,
    val nature: CompanionNature = CompanionNature.WARM,
    val strength: Skill = Skill.DIPLOMACY,
    val goal: GoalKind = GoalKind.CONNECTION,
    val note: String = "",
    val meeting: MeetingKind = MeetingKind.CHANCE,
    val portrait: CommanderPortrait? = null,
)

@Serializable
enum class EncounterPhase { PLANNED, ELIGIBLE, MET, RECALLED, CLOSED }

/**
 * Conditions for one first meeting. The person it names lives in the ordinary world from the first hour.
 * [authored] people stay out of lists and search until the meeting has happened.
 */
@Serializable
data class Encounter(
    val id: EntityId,
    val personId: EntityId,
    val kind: MeetingKind,
    val phase: EncounterPhase = EncounterPhase.PLANNED,
    val opensHour: Long = 0,
    val closesHour: Long = GalacticCalendar.YEAR,
    val systemId: EntityId? = null,
    val causeId: EntityId? = null,
    val eligibleHour: Long? = null,
    val metHour: Long? = null,
    val authored: Boolean = false,
)

/** A person's own trip on civilian transport. Until arrival they are in no system and take part in nothing. */
@Serializable
data class Journey(
    val id: EntityId,
    val personId: EntityId,
    val legs: List<EntityId>,
    val departureHour: Long,
    val arrivalHour: Long,
)

fun WorldState.travelling(person: EntityId) = journeys.any { it.personId == person }

/** In the same system, and neither of them on the way. Crossing paths in hyperspace is not a meeting. */
fun WorldState.together(a: EntityId, b: EntityId): Boolean {
    fun present(id: EntityId) = !travelling(id) && peopleById[id]?.aboard?.let { fleetsById[it]?.voyage } == null
    return peopleById[a]?.locationId == peopleById[b]?.locationId && present(a) && present(b)
}

/** People the player wrote but has not met. Showing them anywhere would spoil that they exist. */
val WorldState.unmet: Set<EntityId>
    get() = encounters.filter { it.authored && it.metHour == null }.map { it.personId }.toSet()

object Encounters {
    val companion = EntityId("person.companion")
    private val separatistShip = EntityId("ship.cis-shadow")

    /** Reasons a setup cannot work as chosen. An empty list means it can be started. */
    fun problems(draft: OriginDraft): List<String> {
        val partner = draft.companion
        if (draft.circle != CircleMode.PARTNER) return emptyList()
        val file = draft.startFile()
        return buildList {
            if (partner.name.trim().length !in 2..40 || partner.name.any(Char::isISOControl)) add("Die Person braucht einen Namen mit 2 bis 40 Zeichen.")
            if (partner.age !in 18..80) add("Die Person muss zum Kampagnenbeginn zwischen 18 und 80 Jahre alt sein.")
            val hostile = setOf(file.factionId.value, partner.career.faction) == setOf("faction.republic", "faction.cis")
            when (partner.meeting) {
                MeetingKind.CHILDHOOD -> {
                    if (file.isClone) add("Ein Klon von Kamino hat keine gemeinsame Kindheit außerhalb der Anlage. Wähle eine spätere Begegnung.")
                    else if (partner.homeworldId != file.homeworldId.value) add("Für eine gemeinsame Kindheit brauchen beide dieselbe Heimatwelt.")
                    else if (kotlin.math.abs(partner.age - file.chronologicalAge) > 5) add("Für eine gemeinsame Kindheit dürfen höchstens fünf Jahre zwischen euch liegen.")
                }
                MeetingKind.EXISTING -> {
                    if (file.chronologicalAge < 18) add("Eine bestehende Beziehung setzt voraus, dass beide nach Lebensjahren erwachsen sind. Für Klone in 22 VSY ist das nicht möglich.")
                    if (hostile) add("Ihr steht auf verfeindeten Seiten. Eine bestehende Beziehung passt dazu nicht. Möglich ist eine Begegnung im Gefecht.")
                }
                MeetingKind.ACADEMY -> if (partner.career.organization != file.organizationId.value)
                    add("Deine Figur gehört einer anderen Dienststelle an. Wähle denselben Werdegang oder eine Zufallsbegegnung.")
                MeetingKind.SERVICE -> if (partner.career.faction != file.factionId.value) add("Gemeinsamer Dienst setzt dieselbe Fraktion voraus.")
                MeetingKind.CHANCE -> if (hostile) add("Verfeindete Gebiete sind für zivile Reisen gesperrt. Möglich ist eine Begegnung im Gefecht.")
                MeetingKind.ENEMY -> if (file.factionId.value != "faction.republic" || partner.career != CompanionCareer.SEPARATIST)
                    add("Diese Begegnung gibt es für republikanische Figuren und eine Person in der separatistischen Flotte.")
            }
        }
    }

    /** Things that work but may take long or cost something. */
    fun hints(draft: OriginDraft): List<String> {
        if (draft.circle != CircleMode.PARTNER) return emptyList()
        val file = draft.startFile()
        val partner = draft.companion
        return buildList {
            val station = OpeningScenario.systems.first { it.id.value == partner.career.system }.name
            add("Lebt zu Beginn auf $station und führt ein eigenes Leben. Eine Versetzung oder Reise ist jederzeit möglich.")
            if (file.isClone) add("Klone gelten im Spiel nach Lebensjahren als nicht volljährig. Freundschaft ist möglich, Romantik nicht.")
            if (partner.career == CompanionCareer.JEDI || file.organizationId.value == "org.jedi")
                add("Der Orden lehnt Bindungen ab. Eine Partnerschaft kostet Vertrauen bei der Mentorin und in der Beurteilung.")
            if (partner.meeting == MeetingKind.ENEMY)
                add("Dafür musst du an Bord eines Verbands sein, der gegen den Umbara-Verband kämpft. Ohne Flottenkommando ist das lange nicht erreichbar.")
        }
    }

    internal fun prepare(world: WorldState, draft: CommanderDraft): WorldState {
        val base = world.copy(circle = draft.circle)
        return when (draft.circle) {
            CircleMode.NONE -> base
            CircleMode.DYNAMIC -> {
                val candidates = base.people.filter {
                    it.id.value.startsWith("person.roster-") && it.factionId == base.player.factionId && it.age in 21..45
                }
                val person = candidates.getOrNull(Math.floorMod(base.seed + base.player.name.hashCode(), candidates.size.coerceAtLeast(1)))
                if (person == null) base else base.copy(encounters = listOf(
                    Encounter(EntityId("encounter.first"), person.id, MeetingKind.CHANCE, opensHour = 120)))
            }
            CircleMode.PARTNER -> addCompanion(base, requireNotNull(draft.companion))
        }
    }

    private fun addCompanion(world: WorldState, draft: CompanionDraft): WorldState {
        require(draft.name.trim().length in 2..40 && draft.name.none(Char::isISOControl) && draft.age in 18..80)
        require(draft.pronouns.length <= 24 && draft.gender.length <= 24 && draft.note.length <= 400)
        val career = draft.career
        val station = EntityId(career.system)
        val faction = EntityId(career.faction)
        val organization = EntityId(career.organization)
        val home = EntityId(draft.homeworldId).also { require(it in world.systemsById) }
        val existing = draft.meeting == MeetingKind.EXISTING
        val childhood = draft.meeting == MeetingKind.CHILDHOOD
        val birth = 22 + draft.age
        val shared = when {
            childhood -> BiographyEntry("${birth - 8} VSY", "8 Jahre", "Kindheit", "Gemeinsame Kindheit",
                "Auf ${world.system(home).name} befreundet mit ${world.player.name}. Danach trennten sich die Wege.")
            existing -> BiographyEntry("24 VSY", "${draft.age - 2} Jahre", "Persönlich", "Partnerschaft",
                "Seit zwei Jahren mit ${world.player.name} zusammen.")
            else -> null
        }
        val skills = Skill.entries.associateWith { if (it == draft.strength) 62 else 42 }
        val person = Person(
            companion, draft.name.trim(), home, draft.age, draft.pronouns.trim(), career.duty, faction,
            gender = draft.gender.trim(), locationId = station, birthHour = -draft.age * GalacticCalendar.YEAR - 90 * GalacticCalendar.DAY,
            important = true, skills = CharacterSkills(skills), personality = draft.nature.personality(),
            condition = CharacterCondition(experience = ((draft.age - 18) * 2).coerceIn(4, 50)),
            goals = GoalKind.entries.map { CharacterGoal(it, if (it == draft.goal) 78 else 45) },
            accountId = EntityId("account.person.companion"),
            biography = listOfNotNull(
                BiographyEntry("$birth VSY", "Geburt", "Herkunft", world.system(home).name, "Geboren auf ${world.system(home).name}."),
                shared,
                BiographyEntry("22 VSY", "${draft.age} Jahre", "Beruf", career.label, career.duty),
                draft.note.trim().takeIf { it.isNotEmpty() }?.let { BiographyEntry("22 VSY", "", "Persönlich", "Notiz", it) },
            ),
        )
        val player = world.playerId
        fun bond(id: String, from: EntityId, to: EntityId) = Relationship(EntityId("rel.companion.$id"), from, to,
            trust = if (existing) 64 else 30, sympathy = if (existing) 66 else 34, respect = if (existing) 55 else 25,
            loyalty = if (existing) 52 else 12, affection = if (existing) 58 else 0,
            types = if (existing) setOf(RelationshipType.ACQUAINTANCE, RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER)
                else setOf(RelationshipType.ACQUAINTANCE))
        val known = existing || childhood
        val encounter = Encounter(EntityId("encounter.first"), companion, draft.meeting,
            if (known) EncounterPhase.MET else EncounterPhase.PLANNED,
            opensHour = if (draft.meeting == MeetingKind.ENEMY) 0 else 24,
            closesHour = 3 * GalacticCalendar.YEAR, systemId = home.takeIf { known }, metHour = 0L.takeIf { known }, authored = true)
        val commands = career == CompanionCareer.SEPARATIST && world.ships.any { it.id == separatistShip && it.commanderId == null }
        return world.copy(
            people = world.people.map { if (it.id == player && shared != null && it.biography.size < 32) it.copy(biography = it.biography +
                shared.copy(title = if (existing) "Partnerschaft mit ${person.name}" else "Freundschaft mit ${person.name}", ageLabel = "",
                    summary = if (existing) "Seit zwei Jahren ein Paar." else "Eine Freundschaft aus Kindertagen auf ${world.system(home).name}.")) else it } + person,
            memberships = world.memberships + OrganizationMembership(EntityId("membership.person.companion"), companion, organization,
                world.hour, EntityId(career.rank), 48),
            accounts = world.accounts + Account(EntityId("account.person.companion"), faction, Resources(1_500, 0, 0), companion),
            relationships = if (known) world.relationships + bond("player", companion, player) + bond("self", player, companion) else world.relationships,
            ships = if (commands) world.ships.map { if (it.id == separatistShip) it.copy(commanderId = companion) else it } else world.ships,
            encounters = listOf(encounter),
            portraits = draft.portrait?.let { mapOf(companion to it) }.orEmpty(),
        )
    }
}

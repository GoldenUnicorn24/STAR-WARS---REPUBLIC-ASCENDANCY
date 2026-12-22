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
    JEDI("Jedi-Orden", "org.jedi", "rank.jedi.knight", "faction.republic", "system.coruscant", "Jedi · Ordensdienst"),
    NAVY("Marineoffizier", "org.first", "rank.navy.ensign", "faction.republic", "system.kuat", "Brückendienst · 1. Einsatzverband"),
    GAR("Grand Army", "org.gar", "rank.army.officer", "faction.republic", "system.kamino", "Offiziersdienst · Grand Army"),
    MILITIA("Planetare Miliz", "org.militia", "rank.army.officer", "faction.republic", "system.corellia", "Milizdienst · Corellia"),
    CIVIL("Zivilberuf", "org.harbor", "rank.work.hand", "faction.republic", "system.corellia", "Frachtdisposition · Corellia"),
    TRANSIT("Neutrale Transitaufsicht", "org.trade", "rank.civil.officer", "faction.neutral", "system.vulpter", "Transitaufsicht · Vulpter"),
    SEPARATIST("Separatistische Flotte", "org.cis-fleet", "rank.navy.ensign", "faction.cis", "system.umbara", "Schiffsführung · Umbara");

    /** Ranks a person can hold at the start, with the youngest age that fits the usual training. */
    val grades: List<CompanionGrade> get() = when (this) {
        JEDI -> listOf(CompanionGrade("rank.jedi.padawan", "Padawan", ServiceTrack.JEDI, 2, 16, 28),
            CompanionGrade("rank.jedi.knight", "Jedi-Ritter", ServiceTrack.JEDI, 3, 20), CompanionGrade("rank.jedi.master", "Jedi-Meister", ServiceTrack.JEDI, 4, 32))
        NAVY, SEPARATIST -> listOf(CompanionGrade("rank.navy.ensign", "Leutnant", ServiceTrack.NAVY, 1, 20),
            CompanionGrade("rank.navy.lieutenant", "Kapitänleutnant", ServiceTrack.NAVY, 2, 22), CompanionGrade("rank.navy.captain", "Flottenkapitän", ServiceTrack.NAVY, 3, 25))
        GAR -> listOf(CompanionGrade("rank.army.officer", "Lieutenant", ServiceTrack.ARMY, 1, 20),
            CompanionGrade("rank.army.captain", "Captain", ServiceTrack.ARMY, 2, 22), CompanionGrade("rank.army.commander", "Commander", ServiceTrack.ARMY, 3, 23))
        MILITIA -> listOf(CompanionGrade("rank.army.officer", "Lieutenant", ServiceTrack.ARMY, 1, 16), CompanionGrade("rank.army.captain", "Captain", ServiceTrack.ARMY, 2, 22))
        CIVIL -> listOf(CompanionGrade("rank.work.hand", "Hafenarbeit", ServiceTrack.WORK, 1, 16), CompanionGrade("rank.work.lead", "Schichtleitung", ServiceTrack.WORK, 2, 22))
        TRANSIT -> listOf(CompanionGrade("rank.civil.officer", "Referent", ServiceTrack.CIVIL, 1, 16), CompanionGrade("rank.civil.envoy", "Gesandter", ServiceTrack.CIVIL, 2, 24))
    }
}

data class CompanionGrade(val rank: String, val label: String, val track: ServiceTrack, val level: Int, val youngest: Int, val oldest: Int = 80)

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
    PROFESSIONAL("Beruflich bekannt", "Ihr habt dienstlich miteinander zu tun gehabt. Mehr ist nicht vorausgesetzt."),
    FRIENDS("Befreundet", "Ihr seid seit einigen Jahren befreundet. Alles Weitere ist offen."),
    BRIEFING("Beim Dienstantritt", "Ihr begegnet euch bei der ersten gemeinsamen Besprechung in eurer Einheit."),
    ENEMY("Gegenseite im Gefecht", "Die Person führt ein gegnerisches Schiff. Kontakt entsteht nur nach einem Gefecht, das beide überstehen."),
    CAPTIVE("In Gewahrsam der Republik", "Die Person wurde vor Kampagnenbeginn gefangen genommen und steht unter deiner Verantwortung."),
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
    /** Rank id. Null keeps the usual starting rank of the career. */
    val rank: String? = null,
    val posting: ServicePosting = ServicePosting.INDEPENDENT,
    val directAssignDayOne: Boolean = false,
    val fullBody: CommanderPortrait? = null,
) {
    val grade get() = career.grades.find { it.rank == rank } ?: career.grades.first { it.rank == career.rank }
}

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
    fun present(id: EntityId) = !travelling(id) && id !in captivity && peopleById[id]?.aboard?.let { fleetsById[it]?.voyage } == null
    return peopleById[a]?.locationId == peopleById[b]?.locationId && present(a) && present(b)
}

/** People the player wrote but has not met. Showing them anywhere would spoil that they exist. */
val WorldState.unmet: Set<EntityId>
    get() = encounters.filter { it.authored && it.metHour == null }.map { it.personId }.toSet()

/**
 * Unmet people who appear nowhere. Someone who serves in the player's own organizations stands in the files of
 * those organizations like any officer. They still are no contact before the two have met.
 */
val WorldState.hidden: Set<EntityId>
    get() = unmet.filterNot { ServicePosts.current(this, it) != null }.toSet()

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
            if (partner.age !in 16..80) add("Die Person muss zum Kampagnenbeginn zwischen 16 und 80 Jahre alt sein.")
            // Alternative gameplay rule (V0.4.3.1): companion career ranks are playable from age 16..80 in Career and Sandbox;
            // strict youth protection (18+) applies to romantic relationships below.
            when (val av = posting(draft, partner.posting)) {
                is Availability.No -> add(av.reason)
                is Availability.Later -> if (partner.directAssignDayOne && partner.posting != ServicePosting.INDEPENDENT) add("Direkte Tag-1-Zuteilung nicht möglich: ${av.reason}")
                is Availability.Yes -> Unit
            }
            val hostile = setOf(file.factionId.value, partner.career.faction) == setOf("faction.republic", "faction.cis")
            when (partner.meeting) {
                MeetingKind.CHILDHOOD -> {
                    if (file.isClone) add("Ein Klon von Kamino hat keine gemeinsame Kindheit außerhalb der Anlage. Wähle eine spätere Begegnung.")
                    else if (partner.homeworldId != file.homeworldId.value) add("Für eine gemeinsame Kindheit brauchen beide dieselbe Heimatwelt.")
                    else if (kotlin.math.abs(partner.age - file.chronologicalAge) > 5) add("Für eine gemeinsame Kindheit dürfen höchstens fünf Jahre zwischen euch liegen.")
                }
                MeetingKind.EXISTING -> {
                    if (!file.isClone && (file.chronologicalAge < 18 || partner.age < 18)) add("Eine bestehende romantische Partnerschaft ist ausschließlich für Erwachsene (beide mindestens 18 Jahre) zulässig.")
                    if (file.isClone) add("Eine bestehende Beziehung setzt voraus, dass beide nach Lebensjahren erwachsen sind. Für Klone in 22 VSY ist das nicht möglich.")
                    if (hostile) add("Ihr steht auf verfeindeten Seiten. Eine bestehende Beziehung passt dazu nicht. Möglich ist eine Begegnung im Gefecht.")
                }
                MeetingKind.PROFESSIONAL -> if (partner.career.faction != file.factionId.value && partner.career != CompanionCareer.TRANSIT)
                    add("Für eine dienstliche Bekanntschaft müsst ihr auf derselben Seite stehen.")
                MeetingKind.FRIENDS -> if (hostile) add("Ihr steht auf verfeindeten Seiten. Möglich ist eine Begegnung im Gefecht.")
                MeetingKind.BRIEFING -> if (posting(draft, partner.posting) !is Availability.Yes || partner.posting in setOf(ServicePosting.INDEPENDENT, ServicePosting.OWN_FORCE))
                    add("Eine Begegnung beim Dienstantritt setzt voraus, dass ihr von Beginn an in derselben Einheit dient.")
                MeetingKind.ACADEMY -> if (partner.career.organization != file.organizationId.value)
                    add("Deine Figur gehört einer anderen Dienststelle an. Wähle denselben Werdegang oder eine Zufallsbegegnung.")
                MeetingKind.SERVICE -> if (partner.career.faction != file.factionId.value) add("Gemeinsamer Dienst setzt dieselbe Fraktion voraus.")
                MeetingKind.CHANCE -> if (hostile) add("Verfeindete Gebiete sind für zivile Reisen gesperrt. Möglich ist eine Begegnung im Gefecht.")
                MeetingKind.ENEMY -> if (file.factionId.value != "faction.republic" || partner.career != CompanionCareer.SEPARATIST)
                    add("Diese Begegnung gibt es für republikanische Figuren und eine Person in der separatistischen Flotte.")
                MeetingKind.CAPTIVE -> if (file.factionId.value != "faction.republic" || partner.career != CompanionCareer.SEPARATIST || !keeps(draft))
                    add("Für Gefangene ist nur zuständig, wer in der Republik ein Kommando führt. Die Person muss zur separatistischen Flotte gehören.")
            }
        }
    }

    /** Whoever leads a command of the Republic answers for the people it holds. */
    fun keeps(draft: OriginDraft) = StartAge.path(draft) in setOf(LifePath.COMMANDER, LifePath.SECTOR, LifePath.SUPREME, LifePath.JEDI_GENERAL)

    /** Things that work but may take long or cost something. */
    fun hints(draft: OriginDraft): List<String> {
        if (draft.circle != CircleMode.PARTNER) return emptyList()
        val file = draft.startFile()
        val partner = draft.companion
        return buildList {
            val station = OpeningScenario.systems.first { it.id.value == partner.career.system }.name
            val post = posting(draft, partner.posting)
            if (post is Availability.Later) add(post.reason)
            if (post is Availability.Yes && partner.posting == ServicePosting.SHIP) add("RS Meridian wird übergeben. Neris Mere wechselt dafür in die freie Einsatzplanung des Verbands.")
            if (post is Availability.Yes && partner.posting == ServicePosting.FORMATION) add("Übernimmt das 1. Landungsregiment bei Kuat. Das Regiment und seine Stärke bleiben unverändert.")
            if (partner.career == CompanionCareer.GAR) add("Regulärer Offiziersdienst, kein Klon von Kamino. Es gelten gewöhnliche Lebensjahre.")
            if (partner.meeting == MeetingKind.EXISTING && partner.posting in setOf(ServicePosting.SUBORDINATE, ServicePosting.DEPUTY, ServicePosting.SHIP, ServicePosting.FORMATION))
                add("Eine Partnerschaft im selben Kommando gilt als Interessenkonflikt. Rechte entstehen nur aus dem Amt, und jede Seite entscheidet für sich.")
            if (partner.meeting != MeetingKind.CAPTIVE && (post !is Availability.Yes || partner.posting in setOf(ServicePosting.INDEPENDENT, ServicePosting.OWN_FORCE)))
                add("Lebt zu Beginn auf $station und führt ein eigenes Leben. Eine Versetzung oder Reise ist jederzeit möglich.")
            if (file.isClone) add("Klone gelten im Spiel nach Lebensjahren als nicht volljährig. Freundschaft ist möglich, Romantik nicht.")
            if (partner.career == CompanionCareer.JEDI || file.organizationId.value == "org.jedi")
                add("Der Orden lehnt Bindungen ab. Eine Partnerschaft kostet Vertrauen bei der Mentorin und in der Beurteilung.")
            if (partner.meeting == MeetingKind.CAPTIVE) add("Es gibt keine Unterstellung und keine private Beziehung, solange der Gewahrsam andauert. Du entscheidest über Gespräche, Überstellung und Freilassung.")
            if (partner.meeting == MeetingKind.ENEMY)
                add("Dafür musst du an Bord eines Verbands sein, der gegen den Umbara-Verband kämpft. Ohne Flottenkommando ist das lange nicht erreichbar.")
        }
    }

    sealed interface Availability {
        data object Yes : Availability
        /** Can be chosen now and takes effect once the player has a command. */
        data class Later(val reason: String) : Availability
        data class No(val reason: String) : Availability
    }

    /** Whether a posting fits both people. Known before any world exists, so the form can say it at once. */
    fun posting(draft: OriginDraft, posting: ServicePosting): Availability {
        val partner = draft.companion
        val path = StartAge.path(draft)
        if (posting == ServicePosting.INDEPENDENT) return Availability.Yes
        val grade = partner.grade
        ServicePosts.unsuited(posting, grade.track, grade.level)?.let { return Availability.No(it) }
        if (posting == ServicePosting.OWN_FORCE) return Availability.Yes
        val file = draft.startFile()
        if (partner.career.faction != file.factionId.value) return Availability.No("Ihr dient verschiedenen Fraktionen. Ein gemeinsamer Dienst wäre nur nach einem echten Seitenwechsel möglich.")
        val commands = path in setOf(LifePath.COMMANDER, LifePath.SECTOR, LifePath.SUPREME, LifePath.JEDI_GENERAL)
        val officer = partner.career in setOf(CompanionCareer.NAVY, CompanionCareer.GAR, CompanionCareer.JEDI)
        if (posting == ServicePosting.SAME_UNIT) {
            val own = file.organizationId.value
            val fits = if (commands) officer else partner.career.organization == own || when (own) {
                "org.first" -> officer
                "org.gar" -> partner.career == CompanionCareer.JEDI
                else -> false
            }
            return if (fits) Availability.Yes else Availability.No("Dieser Werdegang passt nicht zu deiner Dienststelle. Wähle eine unabhängige Laufbahn.")
        }
        if (!officer) return Availability.No("In einem Kommando der Republik dienen hier nur Marine, Grand Army und Jedi-Orden.")
        val jediMentorPadawan = file.organizationId.value == "org.jedi" &&
            (path == LifePath.JEDI_GENERAL || file.rankId.value in setOf("rank.jedi.knight", "rank.jedi.master")) &&
            partner.career == CompanionCareer.JEDI && grade.level <= 2 &&
            posting == ServicePosting.SUBORDINATE
        return if (commands || jediMentorPadawan) Availability.Yes
            else Availability.Later("Du führst zu Beginn keinen Verband. Die gewünschte Zuteilung wird vorgemerkt. Sobald du ein Kommando hast, kannst du sie anordnen. Von selbst geschieht nichts.")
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
        require(draft.name.trim().length in 2..40 && draft.name.none(Char::isISOControl) && draft.age in 16..80)
        require(draft.pronouns.length <= 24 && draft.gender.length <= 24 && draft.note.length <= 400)
        val career = draft.career
        val faction = EntityId(career.faction)
        val captive = draft.meeting == MeetingKind.CAPTIVE
        val station = if (captive || draft.directAssignDayOne && faction == world.player.factionId) world.player.locationId else EntityId(career.system)
        val organization = EntityId(career.organization)
        val home = EntityId(draft.homeworldId).also { require(it in world.systemsById) }
        val existing = draft.meeting == MeetingKind.EXISTING
        require(!existing || (world.player.age >= 18 && draft.age >= 18)) {
            "Eine bestehende romantische Partnerschaft setzt zwei volljährige Personen voraus."
        }
        val directDayOne = draft.directAssignDayOne
        val friends = draft.meeting == MeetingKind.FRIENDS
        val colleagues = draft.meeting == MeetingKind.PROFESSIONAL
        val grade = draft.grade
        val childhood = draft.meeting == MeetingKind.CHILDHOOD
        val birth = 22 + draft.age
        val shared = when {
            childhood -> BiographyEntry("${birth - 8} VSY", "8 Jahre", "Kindheit", "Gemeinsame Kindheit",
                "Auf ${world.system(home).name} befreundet mit ${world.player.name}. Danach trennten sich die Wege.")
            existing -> BiographyEntry("22 VSY", "${draft.age} Jahre", "Persönlich", "Partnerschaft",
                "Mit ${world.player.name} zusammen.")
            friends -> BiographyEntry("25 VSY", "${draft.age - 3} Jahre", "Persönlich", "Freundschaft",
                "Seit drei Jahren mit ${world.player.name} befreundet.")
            colleagues -> BiographyEntry("23 VSY", "${draft.age - 1} Jahre", "Beruf", "Gemeinsamer Lehrgang",
                "Kennt ${world.player.name} aus einem dienstlichen Lehrgang.")
            else -> null
        }
        val skills = Skill.entries.associateWith { if (it == draft.strength) 62 else 42 }
        val person = Person(
            companion, draft.name.trim(), home, draft.age, draft.pronouns.trim(), career.duty, faction,
            gender = draft.gender.trim(), locationId = station, birthHour = -draft.age * GalacticCalendar.YEAR - 90 * GalacticCalendar.DAY,
            important = true, skills = CharacterSkills(skills), personality = draft.nature.personality(),
            condition = CharacterCondition(experience = ((draft.age - 18) * 2).coerceIn(4, 50)),
            biologicalAge = null,
            goals = GoalKind.entries.map { CharacterGoal(it, if (it == draft.goal) 78 else 45) },
            accountId = EntityId("account.person.companion"),
            biography = listOfNotNull(
                BiographyEntry("$birth VSY", "Geburt", "Herkunft", world.system(home).name, "Geboren auf ${world.system(home).name}."),
                shared,
                BiographyEntry("22 VSY", "${draft.age} Jahre", "Beruf", "${career.label} · ${grade.label}", career.duty),
                draft.note.trim().takeIf { it.isNotEmpty() }?.let { BiographyEntry("22 VSY", "", "Persönlich", "Notiz", it) },
            ),
        )
        val player = world.playerId
        fun bond(id: String, from: EntityId, to: EntityId) = Relationship(EntityId("rel.companion.$id"), from, to,
            trust = if (existing) 64 else if (friends) 50 else if (captive) 8 else 30, sympathy = if (existing) 66 else if (friends) 52 else if (captive) 12 else 34, respect = if (existing) 55 else if (friends) 40 else 25,
            loyalty = if (existing) 52 else if (friends) 30 else 12, affection = if (existing) 58 else 0,
            types = if (existing) setOf(RelationshipType.ACQUAINTANCE, RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER)
                else if (friends) setOf(RelationshipType.ACQUAINTANCE, RelationshipType.FRIEND)
                else if (colleagues) setOf(RelationshipType.ACQUAINTANCE, RelationshipType.COLLEAGUE)
                else setOf(RelationshipType.ACQUAINTANCE))
        val known = existing || childhood || friends || colleagues || directDayOne || captive
        val encounter = Encounter(EntityId("encounter.first"), companion, draft.meeting,
            if (known) EncounterPhase.MET else EncounterPhase.PLANNED,
            opensHour = if (directDayOne || draft.meeting in setOf(MeetingKind.ENEMY, MeetingKind.BRIEFING)) 0 else 24,
            closesHour = 3 * GalacticCalendar.YEAR, systemId = home.takeIf { known }, metHour = 0L.takeIf { known }, authored = true)
        // Only someone who lives independently leads the raider. A colleague at the player's own office cannot be aboard a ship elsewhere.
        val commands = career == CompanionCareer.SEPARATIST && draft.posting == ServicePosting.INDEPENDENT && !captive && world.ships.any { it.id == separatistShip && it.commanderId == null }
        val mine = shared?.copy(ageLabel = "", title = when { existing -> "Partnerschaft mit ${person.name}"; colleagues -> "Lehrgang mit ${person.name}"; else -> "Freundschaft mit ${person.name}" },
            summary = when {
                existing -> "Zum Kampagnenbeginn ein Paar."
                friends -> "Seit drei Jahren befreundet."
                colleagues -> "Dienstlich bekannt seit einem gemeinsamen Lehrgang."
                else -> "Eine Freundschaft aus Kindertagen auf ${world.system(home).name}."
            })
        val lived = world.copy(
            people = world.people.map { if (it.id == player && mine != null && it.biography.size < 32) it.copy(biography = (it.biography + mine)
                .sortedByDescending { entry -> entry.yearLabel.substringBefore(' ').toIntOrNull() ?: 0 }) else it } + person,
            memberships = world.memberships + OrganizationMembership(EntityId("membership.person.companion"), companion, organization,
                world.hour, EntityId(grade.rank), 48),
            accounts = world.accounts + Account(EntityId("account.person.companion"), faction, Resources(1_500, 0, 0), companion),
            relationships = if (known) world.relationships + bond("player", companion, player) + bond("self", player, companion) else world.relationships,
            ships = if (commands) world.ships.map { if (it.id == separatistShip) it.copy(commanderId = companion) else it } else world.ships,
            encounters = listOf(encounter),
            portraits = draft.portrait?.let { mapOf(companion to it) }.orEmpty(),
            companionFullBody = draft.fullBody,
        )
        // Held before the campaign begins, under the player's responsibility. The record is the ordinary one, with every rule that belongs to it.
        if (captive) return lived.copy(
            people = lived.people.map { if (it.id == companion) it.copy(condition = it.condition.copy(stress = 45, morale = 45)) else it },
            custody = lived.custody + CustodyRecord(EntityId("custody.companion"), companion, name = person.name, factionId = faction, organizationId = organization, holderId = world.player.factionId, systemId = station,
                cause = CustodyCause.SHIP_LOST, causeId = EntityId("encounter.first"), hour = world.hour, keeperId = player, knownHour = world.hour, log = listOf("Nach dem Verlust des eigenen Schiffs aufgenommen")))
        val playerJediLevel = lived.membershipsByPerson[player].orEmpty()
            .mapNotNull { lived.ranksById[it.rankId] }
            .filter { it.track == ServiceTrack.JEDI }
            .maxOfOrNull { it.level } ?: 0
        val isJediMentorPadawan = playerJediLevel >= 3 &&
            draft.career == CompanionCareer.JEDI &&
            draft.grade.level <= 2 &&
            (draft.posting in setOf(ServicePosting.SUBORDINATE, ServicePosting.SAME_UNIT, ServicePosting.DEPUTY) ||
                draft.directAssignDayOne && draft.posting == ServicePosting.INDEPENDENT)

        fun attachPadawanMentorship(target: WorldState): WorldState {
            if (!isJediMentorPadawan) return target
            val jediOrg = target.organizations.firstOrNull { it.id.value == "org.jedi" }?.id ?: organization
            val hasPost = ServicePosts.current(target, companion) != null
            val padawanPosId = EntityId("position.service.padawan")
            val withPost = if (hasPost) target else target.copy(
                positions = target.positions + Position(
                    id = padawanPosId,
                    organizationId = jediOrg,
                    roleId = EntityId("role.staff"),
                    name = "Padawan-Ausbildung",
                    kind = PositionKind.STAFF,
                    requiredRankId = EntityId(grade.rank),
                ),
                appointments = target.appointments + Appointment(
                    id = EntityId("office.service.padawan"),
                    personId = companion,
                    factionId = faction,
                    roleId = EntityId("role.staff"),
                    positionId = padawanPosId,
                    startsHour = target.hour,
                ),
            )
            val mentorRel = MentorRelationship(
                id = EntityId("mentor.day1.padawan"),
                mentorId = player,
                studentId = companion,
                responsibility = "Padawan-Ausbildung",
                startedHour = target.hour,
                status = MentorStatus.ACTIVE,
                currentGoal = "Grundlagen der Macht & Disziplin",
                plan = listOf(
                    MentorPlanStep(MentoringFocus.DISCIPLINE, 55, 0, 3),
                    MentorPlanStep(MentoringFocus.DIPLOMACY, 50, 0, 2),
                    MentorPlanStep(MentoringFocus.TACTICS, 50, 0, 2),
                ),
                history = listOf("Tag 1 (" + target.hour + "h): Direkte Padawan-Zuteilung (" + target.player.name + " -> " + draft.name.trim() + ")"),
            )
            val hasBond = withPost.relationships.any { it.from == player && it.to == companion }
            val extraBonds = if (hasBond) emptyList() else listOf(
                Relationship(EntityId("rel.mentor.day1.out"), player, companion, trust = 62, sympathy = 65, respect = 58, loyalty = 70, affection = 0, types = setOf(RelationshipType.ACQUAINTANCE, RelationshipType.COLLEAGUE)),
                Relationship(EntityId("rel.mentor.day1.in"), companion, player, trust = 65, sympathy = 72, respect = 60, loyalty = 75, affection = 0, types = setOf(RelationshipType.ACQUAINTANCE, RelationshipType.COLLEAGUE)),
            )
            return withPost.copy(
                people = withPost.people.map { p -> if (p.id == companion) p.copy(locationId = withPost.player.locationId) else p },
                mentorRelationships = withPost.mentorRelationships.filterNot { it.id == mentorRel.id } + mentorRel,
                relationships = withPost.relationships + extraBonds,
                encounters = withPost.encounters.map { e -> if (e.personId == companion && draft.directAssignDayOne) e.copy(phase = EncounterPhase.MET, metHour = target.hour) else e },
            )
        }

        return when (val result = ServicePosts.place(lived, player, companion, draft.posting, "companion", opening = true)) {
            is PostingResult.Placed -> {
                val syncedLoc = if (draft.posting == ServicePosting.INDEPENDENT) null else (
                    result.world.ships.firstOrNull { it.commanderId == companion }?.let { result.world.fleetsById[it.fleetId]?.systemId }
                        ?: result.world.groundFormations.firstOrNull { it.commanderId == companion }?.systemId
                        ?: ServicePosts.command(result.world, player)?.fleets?.firstOrNull()?.systemId
                        ?: result.world.player.locationId
                )
                val located = if (syncedLoc == null) result.world
                    else result.world.copy(people = result.world.people.map { p -> if (p.id == companion) p.copy(locationId = syncedLoc) else p })
                // An admiral does not start aboard the fleet the post belongs to. Whoever serves in the staff reports where the player is, not where the ships are.
                val staff = draft.posting in setOf(ServicePosting.SUBORDINATE, ServicePosting.DEPUTY, ServicePosting.SAME_UNIT)
                val reported = if (!directDayOne || !staff || located.together(player, companion)) located else located.copy(people = located.people.map { p ->
                    if (p.id == companion) p.copy(locationId = located.player.locationId, aboard = null) else p })
                attachPadawanMentorship(reported)
            }
            // Chosen before the player has a command. Approved Jedi mentors still receive their Day-1 Padawan; otherwise only a wish is stored.
            is PostingResult.Waiting -> if (isJediMentorPadawan && draft.directAssignDayOne) attachPadawanMentorship(lived)
                else lived.copy(wish = PostingWish(companion, draft.posting))
            is PostingResult.Refused -> throw IllegalArgumentException(result.reason)
        }
    }
}

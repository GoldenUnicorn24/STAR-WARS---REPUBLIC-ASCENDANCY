package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * V0.3.2 Interactive Origins Prologue ("Meine Geschichte beginnen").
 *
 * Design guarantees:
 * - 4 chapters (A Kindheit, B Jugend, C Berufseinstieg, D Dienstantritt 22 VSY)
 * - 5 full playable career tracks: Lokale Miliz, Republic Navy, GAR-Klon, Jedi-Orden, CIS / Regional & Zivil
 * - Pure deterministic evaluation (`evaluate(draft)`): going Back/Forward or reloading NEVER double-applies deltas.
 * - Zero blanket bonuses for gender, pronouns, or species.
 * - Chronological vs. biological age explicitly separated for Kamino clones (10 chron. / 20 biol. in 22 VSY).
 * - Historical years derived strictly backwards from the 22 VSY campaign start.
 * - Every choice modifies real bounded skills, personality, condition, mentor relations, credits, or flags;
 *   later scenes react conditionally to earlier flags.
 */
@Serializable
enum class OriginChapter(val code: String, val label: String, val ageRange: String) {
    CHILDHOOD("I", "Kindheit", "ca. 5–10 Jahre"),
    YOUTH("II", "Jugend", "ca. 11–17 Jahre"),
    DIRECTION("III", "Richtungswahl", "16–20"),
    ENTRY("IV", "Ausbildung", "18–21"),
    RESPONSIBILITY("V", "Verantwortung", "19–22"),
    TURN("VI", "Bewährung", "19–22"),
    COMMISSION("VII", "Dienstantritt", "22 VSY"),
}

@Serializable
enum class OriginTrack(
    val label: String,
    val subtitle: String,
    val defaultHomeworld: String,
    val allowedHomeworlds: List<String>,
    val isClone: Boolean = false,
) {
    MILITIA(
        label = "Lokale Miliz",
        subtitle = "Zivile Herkunft, freiwillige Ausbildung und planetare Verteidigung — ohne kostenlose Flotte.",
        defaultHomeworld = "system.corellia",
        allowedHomeworlds = listOf("system.corellia", "system.naboo", "system.alderaan", "system.chandrila", "system.kuat", "system.ryloth"),
    ),
    NAVY(
        label = "Republic Navy",
        subtitle = "Offiziersanwärter und Wachdienst in der Republikanischen Marine — Aufstieg nach Leistung.",
        defaultHomeworld = "system.anaxes",
        allowedHomeworlds = listOf("system.anaxes", "system.kuat", "system.coruscant", "system.corellia", "system.chandrila", "system.alderaan"),
    ),
    CLONE(
        label = "GAR-Klon",
        subtitle = "Kamino-Ursprung mit beschleunigter Reifung (10 chron. / 20 biol. Jahre) und GAR-Zuweisung.",
        defaultHomeworld = "system.kamino",
        allowedHomeworlds = listOf("system.kamino"),
        isClone = true,
    ),
    JEDI(
        label = "Jedi-Orden",
        subtitle = "Frühe Machtsensitivität, Tempelausbildung auf Dantooine/Coruscant und Padawan-Dienst unter Mentorin.",
        defaultHomeworld = "system.dantooine",
        allowedHomeworlds = listOf("system.dantooine", "system.coruscant", "system.naboo", "system.alderaan", "system.corellia", "system.chandrila"),
    ),
    CIS_CIVIL(
        label = "CIS / Regional & Zivil",
        subtitle = "Separatistische Sektorflotte, neutrale Korridoraufsicht Vulpter oder Kuat Drive Yards — kein Zwang zur Republik.",
        defaultHomeworld = "system.vulpter",
        allowedHomeworlds = listOf("system.vulpter", "system.geonosis", "system.muunilinst", "system.kuat", "system.bothawui"),
    ),
}

@Serializable
data class OriginDraft(
    val name: String = "",
    val pronouns: String = "",
    val gender: String = "",
    val track: OriginTrack = OriginTrack.NAVY,
    val homeworldId: String = OriginTrack.NAVY.defaultHomeworld,
    val mode: GameMode = GameMode.CAREER,
    val rules: RuleProfile = RuleProfile(),
    val choices: Map<String, String> = emptyMap(),
    val template: String? = null,
    val portrait: CommanderPortrait? = null,
    val note: String = "",
    val practice: Int = 0,
    val catalog: Int = 1,
    val stepIndex: Int = 0, // 0 = setup, 1..8 = scenes, 9 = summary
    val seed: Long = OpeningScenario.SEED,
    /** Stable handle for asynchronous work such as the portrait import. Empty in drafts before 0.3.4. */
    val id: String = "",
    val circle: CircleMode = CircleMode.DYNAMIC,
    /** Kept while another mode is selected, so trying the options never deletes what was written. */
    val companion: CompanionDraft = CompanionDraft(),
    /** Age at the start of the campaign. Null: the story's own suggestion. See [StartAge]. */
    val age: Int? = null,
    /** Page of the setup form that is open, so a parked draft comes back where it was left. */
    val page: SetupPage = SetupPage.IDENTITY,
    /** Goals for the first days and short hints, or none of it. Can be changed at any time in the campaign. */
    val guided: Boolean = true,
    /** Changed starting position of an own scenario. Ignored in the career. */
    val setup: StartSetup = StartSetup(),
)

@Serializable
enum class SetupPage(val label: String) { IDENTITY("Identität"), CAREER("Laufbahn"), CIRCLE("Begleitung"), RULES("Regeln"), DOSSIER("Startakte") }

/** A prepared life already has its career. */
val OriginDraft.pages get() = SetupPage.entries.filter { it != SetupPage.CAREER || template == null }

data class OriginChoice(
    val id: String,
    val label: String,
    val consequenceHint: String,
    val biographyLine: String,
    val skillDeltas: Map<Skill, Int> = emptyMap(),
    val ambitionDelta: Int = 0,
    val loyaltyDelta: Int = 0,
    val empathyDelta: Int = 0,
    val courageDelta: Int = 0,
    val integrityDelta: Int = 0,
    val riskDelta: Int = 0,
    val assertivenessDelta: Int = 0,
    val reputationDelta: Int = 0,
    val experienceDelta: Int = 0,
    val moraleDelta: Int = 0,
    val stressDelta: Int = 0,
    val creditsDelta: Long = 0L,
    val mentorTrustDelta: Int = 0,
    val mentorRespectDelta: Int = 0,
    val setFlag: String? = null,
)

data class OriginScene(
    val id: String,
    val chapter: OriginChapter,
    val chronologicalAge: Int,
    val biologicalAge: Int?,
    val yearBby: Int,
    val title: String,
    val locationSystemId: EntityId,
    val artworkAssetId: AssetId,
    val narrative: String,
    val reactiveNote: String? = null,
    val choices: List<OriginChoice>,
)

data class OriginOutcome(
    val track: OriginTrack,
    val factionId: EntityId,
    val homeworldId: EntityId,
    val startSystemId: EntityId,
    val organizationId: EntityId,
    val positionId: EntityId,
    val rankId: EntityId,
    val dutyLabel: String,
    val chronologicalAge: Int,
    val biologicalAge: Int?,
    val isClone: Boolean,
    val mentorId: EntityId?,
    val mentorTrust: Int,
    val mentorRespect: Int,
    val skills: CharacterSkills,
    val personality: CharacterPersonality,
    val condition: CharacterCondition,
    val personalCredits: Long,
    val flags: Set<String>,
    val biography: List<BiographyEntry>,
    val compatibilityNote: String?,
    val story: String? = null,
    val originChoices: Map<String, String> = emptyMap(),
    val catalog: Int = 1,
)

object OriginsEngine {
    const val TOTAL_SCENES = 8
    const val MIN_SKILL = 20
    const val MAX_SKILL = 82
    const val MIN_TRAIT = 20
    const val MAX_TRAIT = 88

    /**
     * Explains implausible track + homeworld combinations and returns a plausible alternative,
     * or null if the combination is fully plausible.
     */
    fun compatibilityWarning(track: OriginTrack, homeworldId: String): Pair<String, String>? {
        if (homeworldId in track.allowedHomeworlds) return null
        return when (track) {
            OriginTrack.CLONE ->
                "GAR-Klone stammen 22 VSY aus den Klonanlagen auf Kamino. Heimatwelt wurde auf Kamino empfohlen." to "system.kamino"
            OriginTrack.NAVY ->
                "Für die Republic Navy ist ein republikanisches Rekrutierungssystem erforderlich. Empfohlene Alternative: Anaxes." to "system.anaxes"
            OriginTrack.MILITIA ->
                "Die planetare Miliz der Republik rekrutiert auf republikanischen Welten. Empfohlene Alternative: Corellia." to "system.corellia"
            OriginTrack.JEDI ->
                "Für den Jedi-Pfad wird eine republikanische Herkunftswelt nahe der Ordensrouten empfohlen (z. B. Dantooine)." to "system.dantooine"
            OriginTrack.CIS_CIVIL ->
                "Für CIS / Regional & Zivil stehen Vulpter, Geonosis, Muunilinst, Bothawui und Kuat bereit. Empfohlene Alternative: Vulpter." to "system.vulpter"
        }
    }

    fun effectiveHomeworld(draft: OriginDraft): EntityId =
        if (draft.homeworldId in draft.track.allowedHomeworlds) EntityId(draft.homeworldId)
        else EntityId(draft.track.defaultHomeworld)

    /** Builds the 8 interactive scenes for the current draft, reflecting earlier flags in later chapters. */
    fun scenesFor(draft: OriginDraft): List<OriginScene> {
        val scenes = if (draft.catalog == 2) draft.extendedScenes() else baseScenes(draft)
        return draft.age?.let(scenes::startingAt) ?: scenes
    }

    private fun baseScenes(draft: OriginDraft): List<OriginScene> {
        val homeId = effectiveHomeworld(draft)
        val homeSlug = homeId.value.removePrefix("system.")
        val homeName = systemLabel(homeId)
        val homeArt = AssetId(homeId.value)
        val flags = collectFlags(draft)

        return when (draft.track) {
            OriginTrack.MILITIA -> militiaScenes(homeId, homeName, homeArt, flags)
            OriginTrack.NAVY -> navyScenes(homeId, homeName, homeArt, flags)
            OriginTrack.CLONE -> cloneScenes(flags)
            OriginTrack.JEDI -> jediScenes(homeId, homeName, homeArt, flags)
            OriginTrack.CIS_CIVIL -> cisCivilScenes(homeId, homeSlug, homeName, homeArt, flags)
        }
    }

    private fun collectFlags(draft: OriginDraft): Set<String> {
        val base = when (draft.track) {
            OriginTrack.MILITIA -> militiaScenes(effectiveHomeworld(draft), systemLabel(effectiveHomeworld(draft)), AssetId(effectiveHomeworld(draft).value), emptySet())
            OriginTrack.NAVY -> navyScenes(effectiveHomeworld(draft), systemLabel(effectiveHomeworld(draft)), AssetId(effectiveHomeworld(draft).value), emptySet())
            OriginTrack.CLONE -> cloneScenes(emptySet())
            OriginTrack.JEDI -> jediScenes(effectiveHomeworld(draft), systemLabel(effectiveHomeworld(draft)), AssetId(effectiveHomeworld(draft).value), emptySet())
            OriginTrack.CIS_CIVIL -> cisCivilScenes(effectiveHomeworld(draft), effectiveHomeworld(draft).value.removePrefix("system."), systemLabel(effectiveHomeworld(draft)), AssetId(effectiveHomeworld(draft).value), emptySet())
        }
        return base.mapNotNull { scene ->
            val picked = draft.choices[scene.id]
            scene.choices.firstOrNull { it.id == picked }?.setFlag
        }.toSet()
    }

    /**
     * Pure deterministic evaluation of the complete prologue.
     * NEVER inspects gender or pronouns for stat computation (zero gender/species bonuses).
     * Calling evaluate() repeatedly after Back/Forward produces identical, bounded results.
     */
    fun evaluate(source: OriginDraft): OriginOutcome {
        val draft = if (source.catalog == 2) source.copy(track = source.destination()) else source
        val scenes = scenesFor(source)
        val homeId = effectiveHomeworld(draft)
        val warning = compatibilityWarning(draft.track, draft.homeworldId)?.first

        // Deterministic baseline seeded strictly by seed + track + homeworld (never gender!)
        val seedHash = draft.seed xor (draft.track.ordinal.toLong() * 31_337L) xor homeId.value.hashCode().toLong()
        val rng = kotlin.random.Random(seedHash)
        val baseSkills = Skill.entries.associateWith { 34 + rng.nextInt(0, 7) }.toMutableMap()
        // Track baseline specializations (modest, bounded — choices drive the real differentiation)
        when (draft.track) {
            OriginTrack.MILITIA -> {
                baseSkills[Skill.DISCIPLINE] = baseSkills.getValue(Skill.DISCIPLINE) + 5
                baseSkills[Skill.COMBAT] = baseSkills.getValue(Skill.COMBAT) + 4
            }
            OriginTrack.NAVY -> {
                baseSkills[Skill.TACTICS] = baseSkills.getValue(Skill.TACTICS) + 5
                baseSkills[Skill.STRATEGY] = baseSkills.getValue(Skill.STRATEGY) + 4
            }
            OriginTrack.CLONE -> {
                baseSkills[Skill.DISCIPLINE] = baseSkills.getValue(Skill.DISCIPLINE) + 8
                baseSkills[Skill.COMBAT] = baseSkills.getValue(Skill.COMBAT) + 7
                baseSkills[Skill.TACTICS] = baseSkills.getValue(Skill.TACTICS) + 4
            }
            OriginTrack.JEDI -> {
                baseSkills[Skill.DISCIPLINE] = baseSkills.getValue(Skill.DISCIPLINE) + 6
                baseSkills[Skill.DIPLOMACY] = baseSkills.getValue(Skill.DIPLOMACY) + 6
            }
            OriginTrack.CIS_CIVIL -> {
                baseSkills[Skill.ADMINISTRATION] = baseSkills.getValue(Skill.ADMINISTRATION) + 5
                baseSkills[Skill.ECONOMICS] = baseSkills.getValue(Skill.ECONOMICS) + 5
            }
        }

        val deltas = Skill.entries.associateWith { 0 }.toMutableMap()
        var ambition = 48
        var loyalty = 52
        var empathy = 50
        var courage = 50
        var integrity = 52
        var risk = 46
        var assertiveness = 50
        var reputation = 8
        var experience = 12
        var morale = 74
        var stress = 14
        var personalCredits = 2_400L
        var mentorTrust = 26
        var mentorRespect = 24
        val flags = mutableSetOf<String>()
        val biography = mutableListOf<BiographyEntry>()

        var lastYears = 0
        for (scene in scenes) {
            if (scene.chapter == OriginChapter.COMMISSION && biography.none { it.chapter == QUIET_CHAPTER }) draft.age?.let { age ->
                quietYears(draft.track, lastYears, age)?.let(biography::add)
            }
            lastYears = scene.chronologicalAge
            val choiceId = draft.choices[scene.id]
            val choice = scene.choices.firstOrNull { it.id == choiceId } ?: scene.choices.first()
            choice.skillDeltas.forEach { (skill, delta) ->
                deltas[skill] = (deltas.getValue(skill) + delta).coerceIn(-8, 18)
            }
            ambition += choice.ambitionDelta
            loyalty += choice.loyaltyDelta
            empathy += choice.empathyDelta
            courage += choice.courageDelta
            integrity += choice.integrityDelta
            risk += choice.riskDelta
            assertiveness += choice.assertivenessDelta
            reputation += choice.reputationDelta
            experience += choice.experienceDelta
            morale += choice.moraleDelta
            stress += choice.stressDelta
            personalCredits += choice.creditsDelta
            mentorTrust += choice.mentorTrustDelta
            mentorRespect += choice.mentorRespectDelta
            choice.setFlag?.let(flags::add)
            val ageText = if (scene.biologicalAge != null) {
                "${scene.chronologicalAge} J. chron. / ${scene.biologicalAge} J. biol."
            } else {
                "${scene.chronologicalAge} Jahre"
            }
            biography += BiographyEntry(
                yearLabel = "${scene.yearBby} VSY",
                ageLabel = ageText,
                chapter = "Kapitel ${scene.chapter.code} · ${scene.chapter.label}",
                title = scene.title,
                summary = choice.biographyLine,
            )
        }

        val finalSkills = CharacterSkills(
            Skill.entries.associateWith { skill ->
                (baseSkills.getValue(skill) + deltas.getValue(skill)).coerceIn(MIN_SKILL, MAX_SKILL)
            },
        )
        val personality = CharacterPersonality(
            ambition = ambition.coerceIn(MIN_TRAIT, MAX_TRAIT),
            loyalty = loyalty.coerceIn(MIN_TRAIT, MAX_TRAIT),
            empathy = empathy.coerceIn(MIN_TRAIT, MAX_TRAIT),
            courage = courage.coerceIn(MIN_TRAIT, MAX_TRAIT),
            integrity = integrity.coerceIn(MIN_TRAIT, MAX_TRAIT),
            risk = risk.coerceIn(MIN_TRAIT, MAX_TRAIT),
            assertiveness = assertiveness.coerceIn(MIN_TRAIT, MAX_TRAIT),
        )
        val condition = CharacterCondition(
            health = 100,
            morale = morale.coerceIn(45, 95),
            stress = stress.coerceIn(5, 45),
            satisfaction = 66,
            reputation = reputation.coerceIn(0, 60),
            experience = experience.coerceIn(8, 55),
        )

        val republic = EntityId("faction.republic")
        val cis = EntityId("faction.cis")
        val neutral = EntityId("faction.neutral")

        return when (draft.track) {
            OriginTrack.MILITIA -> OriginOutcome(
                track = draft.track,
                factionId = republic,
                homeworldId = homeId,
                startSystemId = homeId,
                organizationId = EntityId("org.militia"),
                positionId = EntityId("position.militia-officer"),
                rankId = EntityId("rank.army.officer"),
                dutyLabel = if ("militia_lead_track" in flags) "Zugführer · Planetares Milizkommando" else "Milizoffizier · Planetare Verteidigung",
                chronologicalAge = draft.age ?: (22 + draft.extraYears()),
                biologicalAge = null,
                isClone = false,
                mentorId = EntityId("person.militia-lead"),
                mentorTrust = mentorTrust.coerceIn(15, 78),
                mentorRespect = mentorRespect.coerceIn(15, 78),
                skills = finalSkills,
                personality = personality,
                condition = condition,
                personalCredits = personalCredits.coerceIn(1_200L, 4_800L),
                flags = flags,
                biography = biography,
                compatibilityNote = warning,
            )

            OriginTrack.NAVY -> OriginOutcome(
                track = draft.track,
                factionId = republic,
                homeworldId = homeId,
                startSystemId = EntityId("system.kuat"),
                organizationId = EntityId("org.first"),
                positionId = EntityId("position.watch"),
                rankId = EntityId("rank.navy.ensign"),
                dutyLabel = if ("navy_tactics_honors" in flags) "Wachoffizier · Taktik · 1. Einsatzverband" else "Wachoffizier · 1. Einsatzverband",
                chronologicalAge = draft.age ?: (22 + draft.extraYears()),
                biologicalAge = null,
                isClone = false,
                mentorId = EntityId("person.vey"),
                mentorTrust = mentorTrust.coerceIn(15, 78),
                mentorRespect = mentorRespect.coerceIn(15, 78),
                skills = finalSkills,
                personality = personality,
                condition = condition,
                personalCredits = personalCredits.coerceIn(1_500L, 5_000L),
                flags = flags,
                biography = biography,
                compatibilityNote = warning,
            )

            OriginTrack.CLONE -> OriginOutcome(
                track = draft.track,
                factionId = republic,
                homeworldId = EntityId("system.kamino"),
                startSystemId = EntityId("system.kamino"),
                organizationId = EntityId("org.gar"),
                positionId = EntityId("position.gar-officer"),
                rankId = EntityId("rank.army.officer"),
                dutyLabel = if ("clone_recon" in flags) "Aufklärungs-Lieutenant · 1. Einsatzlegion" else "Zugführer · 1. Republikanische Einsatzlegion",
                chronologicalAge = draft.age ?: 10,
                biologicalAge = (draft.age ?: 10) * 2,
                isClone = true,
                mentorId = EntityId("person.gar-general"),
                mentorTrust = mentorTrust.coerceIn(20, 82),
                mentorRespect = mentorRespect.coerceIn(20, 82),
                skills = finalSkills,
                personality = personality,
                condition = condition,
                personalCredits = personalCredits.coerceIn(1_000L, 2_800L),
                flags = flags,
                biography = biography,
                compatibilityNote = warning,
            )

            OriginTrack.JEDI -> OriginOutcome(
                track = draft.track,
                factionId = republic,
                homeworldId = homeId,
                startSystemId = EntityId("system.coruscant"),
                organizationId = EntityId("org.jedi"),
                positionId = EntityId("position.jedi-padawan"),
                rankId = EntityId("rank.jedi.padawan"),
                dutyLabel = if ("jedi_diplomat" in flags) "Padawan · Diplomatischer Dienst" else "Padawan · Jedi-Orden",
                chronologicalAge = draft.age ?: (20 + draft.extraYears()),
                biologicalAge = null,
                isClone = false,
                mentorId = EntityId("person.jedi-mentor"),
                mentorTrust = (mentorTrust + 10).coerceIn(25, 85),
                mentorRespect = (mentorRespect + 8).coerceIn(25, 85),
                skills = finalSkills,
                personality = personality,
                condition = condition,
                personalCredits = personalCredits.coerceIn(800L, 2_200L),
                flags = flags,
                biography = biography,
                compatibilityNote = warning,
            )

            OriginTrack.CIS_CIVIL -> {
                val isCis = "allegiance_cis" in flags || homeId.value in setOf("system.geonosis", "system.muunilinst")
                val isKdy = !isCis && ("allegiance_kdy" in flags || homeId.value == "system.kuat")
                when {
                    isCis -> OriginOutcome(
                        track = draft.track,
                        factionId = cis,
                        homeworldId = homeId,
                        startSystemId = EntityId("system.geonosis"),
                        organizationId = EntityId("org.cis-fleet"),
                        positionId = EntityId("position.cis-officer"),
                        rankId = EntityId("rank.navy.ensign"),
                        dutyLabel = "Stabsoffizier · Separatistische Sektorflotte",
                        chronologicalAge = draft.age ?: (24 + draft.extraYears()),
                        biologicalAge = null,
                        isClone = false,
                        mentorId = EntityId("person.cis-admiral"),
                        mentorTrust = mentorTrust.coerceIn(15, 78),
                        mentorRespect = mentorRespect.coerceIn(15, 78),
                        skills = finalSkills,
                        personality = personality,
                        condition = condition,
                        personalCredits = personalCredits.coerceIn(1_800L, 5_500L),
                        flags = flags,
                        biography = biography,
                        compatibilityNote = warning,
                    )
                    isKdy -> OriginOutcome(
                        track = draft.track,
                        factionId = republic,
                        homeworldId = homeId,
                        startSystemId = EntityId("system.kuat"),
                        organizationId = EntityId("org.kdy"),
                        positionId = EntityId("position.kdy-specialist"),
                        rankId = EntityId("rank.corporate.specialist"),
                        dutyLabel = "Werftkoordinator · Kuat Drive Yards",
                        chronologicalAge = draft.age ?: (23 + draft.extraYears()),
                        biologicalAge = null,
                        isClone = false,
                        mentorId = EntityId("person.tal"),
                        mentorTrust = mentorTrust.coerceIn(15, 78),
                        mentorRespect = mentorRespect.coerceIn(15, 78),
                        skills = finalSkills,
                        personality = personality,
                        condition = condition,
                        personalCredits = personalCredits.coerceIn(2_000L, 5_500L),
                        flags = flags,
                        biography = biography,
                        compatibilityNote = warning,
                    )
                    else -> OriginOutcome(
                        track = draft.track,
                        factionId = neutral,
                        homeworldId = homeId,
                        startSystemId = EntityId("system.vulpter"),
                        organizationId = EntityId("org.trade"),
                        positionId = EntityId("position.trade-officer"),
                        rankId = EntityId("rank.civil.officer"),
                        dutyLabel = "Korridorreferent · Korridoraufsicht Vulpter",
                        chronologicalAge = draft.age ?: (23 + draft.extraYears()),
                        biologicalAge = null,
                        isClone = false,
                        mentorId = EntityId("person.bex"),
                        mentorTrust = mentorTrust.coerceIn(18, 80),
                        mentorRespect = mentorRespect.coerceIn(18, 80),
                        skills = finalSkills,
                        personality = personality,
                        condition = condition,
                        personalCredits = personalCredits.coerceIn(1_800L, 5_200L),
                        flags = flags,
                        biography = biography,
                        compatibilityNote = warning,
                    )
                }
            }
        }
    }

    private fun systemLabel(id: EntityId): String = when (id.value) {
        "system.coruscant" -> "Coruscant"
        "system.kuat" -> "Kuat"
        "system.anaxes" -> "Anaxes"
        "system.corellia" -> "Corellia"
        "system.chandrila" -> "Chandrila"
        "system.alderaan" -> "Alderaan"
        "system.naboo" -> "Naboo"
        "system.kamino" -> "Kamino"
        "system.dantooine" -> "Dantooine"
        "system.vulpter" -> "Vulpter"
        "system.geonosis" -> "Geonosis"
        "system.muunilinst" -> "Muunilinst"
        "system.bothawui" -> "Bothawui"
        "system.ryloth" -> "Ryloth"
        else -> id.value.removePrefix("system.").replaceFirstChar { it.uppercase() }
    }

    // -------------------------------------------------------------------------
    // TRACK 1: LOKALE MILIZ (Birth 44 VSY -> 22 VSY, Age 22)
    // -------------------------------------------------------------------------
    private fun militiaScenes(homeId: EntityId, homeName: String, homeArt: AssetId, flags: Set<String>): List<OriginScene> = listOf(
        OriginScene(
            id = "militia.a1",
            chapter = OriginChapter.CHILDHOOD,
            chronologicalAge = 7,
            biologicalAge = null,
            yearBby = 37,
            title = "Versorgungskrise im Wohnsektor",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Ein Ausfall der Energieleitungen legt deinen Heimatbezirk auf $homeName lahm. Während Erwachsene über die Notrationen diskutieren, kannst du auf altersgerechte Weise mit anpacken.",
            choices = listOf(
                OriginChoice(
                    id = "organize",
                    label = "Nachbarn organisieren",
                    consequenceHint = "+Führung · +Durchsetzung · +Vertrauen",
                    biographyLine = "Half mit 7 Jahren auf $homeName, Nachbarn während eines Versorgungsausfalls zu koordinieren.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 5, Skill.ADMINISTRATION to 2),
                    assertivenessDelta = 6,
                    reputationDelta = 3,
                    setFlag = "organized_crisis",
                ),
                OriginChoice(
                    id = "mechanic",
                    label = "Technikern Werkzeuge anreichen",
                    consequenceHint = "+Intelligenz · +Verwaltung · +Disziplin",
                    biographyLine = "Unterstützte lokale Techniker auf $homeName bei der Reparatur der Energieleitungen.",
                    skillDeltas = mapOf(Skill.INTELLIGENCE to 5, Skill.DISCIPLINE to 2),
                    integrityDelta = 4,
                    setFlag = "tech_affinity",
                ),
                OriginChoice(
                    id = "mediate",
                    label = "Streit um Rationen schlichten",
                    consequenceHint = "+Diplomatie · +Empathie · +Integrität",
                    biographyLine = "Beruhigte als Kind auf $homeName einen Konflikt um Notrationen durch besonnenes Vermitteln.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.POLITICS to 2),
                    empathyDelta = 7,
                    integrityDelta = 4,
                    setFlag = "peacemaker",
                ),
            ),
        ),
        OriginScene(
            id = "militia.a2",
            chapter = OriginChapter.CHILDHOOD,
            chronologicalAge = 10,
            biologicalAge = null,
            yearBby = 34,
            title = "Bürgerwache am Raumhafen",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Am Rand des örtlichen Raumhafens von $homeName beobachtest du, wie die planetare Bürgerwache Schmuggler abweist und Frachtlisten prüft.",
            reactiveNote = if ("tech_affinity" in flags) "Durch dein frühes Technikinteresse erkennst du sofort die veralteten Scanner der Wache." else null,
            choices = listOf(
                OriginChoice(
                    id = "discipline",
                    label = "Ordnung & Wachprotokolle studieren",
                    consequenceHint = "+Disziplin · +Loyalität",
                    biographyLine = "Verinnerlichte früh die Dienstordnung der planetaren Bürgerwache von $homeName.",
                    skillDeltas = mapOf(Skill.DISCIPLINE to 5, Skill.ADMINISTRATION to 2),
                    loyaltyDelta = 6,
                ),
                OriginChoice(
                    id = "watch_routes",
                    label = "Zufahrtswege & Gelände kartieren",
                    consequenceHint = "+Taktik · +Intelligenz",
                    biographyLine = "Fertigte als Kind erste Geländeskizzen der Raumhafenzugänge auf $homeName an.",
                    skillDeltas = mapOf(Skill.TACTICS to 5, Skill.INTELLIGENCE to 2),
                    courageDelta = 4,
                ),
            ),
        ),
        OriginScene(
            id = "militia.b1",
            chapter = OriginChapter.YOUTH,
            chronologicalAge = 14,
            biologicalAge = null,
            yearBby = 30,
            title = "Jugendhilfsdienst nach dem Sturm",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Nach schweren Unwettern ruft der Magistrat von $homeName ältere Jugendliche zum zivilen Hilfsdienst auf. Erste Verantwortung prägt deinen Ruf.",
            reactiveNote = if ("organized_crisis" in flags) "Die Nachbarschaft erinnert sich an dein Organisationstalent und vertraut dir eine Helfergruppe an." else null,
            choices = listOf(
                OriginChoice(
                    id = "lead_team",
                    label = "Helfergruppe anführen",
                    consequenceHint = "+Führung · +Mut · +Ruf",
                    biographyLine = "Leitete mit 14 Jahren eine zivile Hilfsgruppe nach den Unwettern auf $homeName.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 5, Skill.TACTICS to 2),
                    courageDelta = 5,
                    reputationDelta = 5,
                    mentorRespectDelta = 6,
                ),
                OriginChoice(
                    id = "logistics",
                    label = "Lager & Verteilung steuern",
                    consequenceHint = "+Verwaltung · +Wirtschaft · +Credits",
                    biographyLine = "Koordinierte die Hilfsgüterbestände des Magistrats von $homeName.",
                    skillDeltas = mapOf(Skill.ADMINISTRATION to 5, Skill.ECONOMICS to 3),
                    creditsDelta = 400L,
                ),
            ),
        ),
        OriginScene(
            id = "militia.b2",
            chapter = OriginChapter.YOUTH,
            chronologicalAge = 17,
            biologicalAge = null,
            yearBby = 27,
            title = "Separatistische Spannungen im Rat",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Handelsstreitigkeiten spalten den Stadtrat von $homeName. Die örtliche Miliz wirbt um freiwillige Rekruten für die kommende Verteidigungsreform.",
            choices = listOf(
                OriginChoice(
                    id = "volunteer_drill",
                    label = "Freiwillige Grundausbildung melden",
                    consequenceHint = "+Kampferfahrung · +Disziplin · +Erfahrung",
                    biographyLine = "Trat mit 17 Jahren freiwillig der Vorbereitungsklasse der planetaren Miliz auf $homeName bei.",
                    skillDeltas = mapOf(Skill.COMBAT to 5, Skill.DISCIPLINE to 4),
                    experienceDelta = 6,
                    mentorTrustDelta = 6,
                ),
                OriginChoice(
                    id = "civic_debate",
                    label = "Für den Zusammenhalt mit der Republik werben",
                    consequenceHint = "+Politik · +Diplomatie · +Ruf",
                    biographyLine = "Engagierte sich in der Jugendversammlung von $homeName für den republikanischen Zusammenhalt.",
                    skillDeltas = mapOf(Skill.POLITICS to 5, Skill.DIPLOMACY to 4),
                    loyaltyDelta = 6,
                    reputationDelta = 4,
                ),
            ),
        ),
        OriginScene(
            id = "militia.c1",
            chapter = OriginChapter.ENTRY,
            chronologicalAge = 19,
            biologicalAge = null,
            yearBby = 25,
            title = "Abschlussprüfung der Milizakademie",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Kommandeur Doran Krell prüft deinen Jahrgang bei einer mehrtägigen Feldübung. Keine Raumflotte wartet auf dich — nur echte Verantwortung für deine Truppe.",
            choices = listOf(
                OriginChoice(
                    id = "field_command",
                    label = "Übungszug im Gelände führen",
                    consequenceHint = "+Führung · +Taktik · Qualifikation Nachwuchsführer",
                    biographyLine = "Überzeugte Kommandeur Doran Krell durch disziplinierte Zugführung im Manöver.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 5, Skill.TACTICS to 5),
                    mentorRespectDelta = 10,
                    experienceDelta = 8,
                    setFlag = "militia_lead_track",
                ),
                OriginChoice(
                    id = "defensive_drill",
                    label = "Befestigung & Objektschutz perfektionieren",
                    consequenceHint = "+Kampferfahrung · +Disziplin · +Moral",
                    biographyLine = "Spezialisierte sich in der Milizausbildung auf planetaren Objektschutz und Gefechtsbereitschaft.",
                    skillDeltas = mapOf(Skill.COMBAT to 5, Skill.DISCIPLINE to 5),
                    moraleDelta = 6,
                    experienceDelta = 6,
                ),
            ),
        ),
        OriginScene(
            id = "militia.c2",
            chapter = OriginChapter.ENTRY,
            chronologicalAge = 21,
            biologicalAge = null,
            yearBby = 23,
            title = "Krise an der Außenstation",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Bewaffnete Piraten bedrohen ein Depot außerhalb der Hauptstadt. Deine Einheit ist als erste vor Ort.",
            reactiveNote = if ("peacemaker" in flags) "Deine frühere Erfahrung im Schlichten eröffnet dir auch eine Verhandlungsoption." else null,
            choices = listOf(
                OriginChoice(
                    id = "tactical_encircle",
                    label = "Depot abschirmen und Gegner abdrängen",
                    consequenceHint = "+Taktik · +Kampferfahrung · +Mut",
                    biographyLine = "Sicherte ein planetarisches Depot auf $homeName ohne Verluste gegen Piraten.",
                    skillDeltas = mapOf(Skill.TACTICS to 4, Skill.COMBAT to 4),
                    courageDelta = 6,
                    reputationDelta = 6,
                ),
                OriginChoice(
                    id = "negotiate_surrender",
                    label = "Abzug unter freiem Geleit aushandeln",
                    consequenceHint = "+Diplomatie · +Integrität · -Stress",
                    biographyLine = "Beendete eine Depot-Belagerung auf $homeName durch geschickte Verhandlung.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.LEADERSHIP to 2),
                    integrityDelta = 5,
                    stressDelta = -4,
                ),
            ),
        ),
        OriginScene(
            id = "militia.d1",
            chapter = OriginChapter.COMMISSION,
            chronologicalAge = 22,
            biologicalAge = null,
            yearBby = 22,
            title = "Mobilmachung 22 VSY",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Mit Ausbruch der Klonkriege wird das Planetare Milizkommando an die Republik angebunden. Kommandeur Krell bestätigt deine Übernahme in den aktiven Dienst.",
            choices = listOf(
                OriginChoice(
                    id = "serve_home",
                    label = "Offiziersposten in der planetaren Miliz antreten",
                    consequenceHint = "+Loyalität · +Vertrauen (Krell) · +Erfahrung",
                    biographyLine = "Trat 22 VSY offiziell seinen Dienst im Planetaren Milizkommando auf $homeName an.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 3, Skill.DISCIPLINE to 3),
                    loyaltyDelta = 6,
                    mentorTrustDelta = 8,
                    experienceDelta = 6,
                ),
                OriginChoice(
                    id = "prepare_transfer",
                    label = "Stabsempfehlung für späteren GAR-/Navy-Wechsel erbitten",
                    consequenceHint = "+Strategie · +Ehrgeiz · +Ruf",
                    biographyLine = "Trat 22 VSY in die Miliz ein und qualifizierte sich zugleich für spätere Bewerbungen bei GAR und Navy.",
                    skillDeltas = mapOf(Skill.STRATEGY to 4, Skill.POLITICS to 3),
                    ambitionDelta = 6,
                    reputationDelta = 5,
                ),
            ),
        ),
        OriginScene(
            id = "militia.d2",
            chapter = OriginChapter.COMMISSION,
            chronologicalAge = 22,
            biologicalAge = null,
            yearBby = 22,
            title = "Erster Dienstbefehl",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Dein erster voller Diensttag beginnt. Ohne eigene Flotte, aber mit klarem Auftrag, persönlichen Mitteln und offener Laufbahn stehst du am Anfang deiner Karriere.",
            choices = listOf(
                OriginChoice(
                    id = "focus_training",
                    label = "Sofortige Truppen- & Stabsfortbildung planen",
                    consequenceHint = "+Disziplin · +Moral · +Startrücklage",
                    biographyLine = "Begann das Jahr 22 VSY mit einem strukturierten Ausbildungsplan im Milizkommando.",
                    skillDeltas = mapOf(Skill.DISCIPLINE to 3, Skill.ADMINISTRATION to 2),
                    moraleDelta = 5,
                    creditsDelta = 300L,
                ),
                OriginChoice(
                    id = "focus_contacts",
                    label = "Verbindung zu regionalen Kommandeuren aufbauen",
                    consequenceHint = "+Diplomatie · +Vertrauen (Krell)",
                    biographyLine = "Knüpfte zum Dienstantritt 22 VSY enge Kontakte im regionalen Führungskreis.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 3, Skill.LEADERSHIP to 2),
                    mentorTrustDelta = 6,
                    mentorRespectDelta = 6,
                ),
            ),
        ),
    )

    // -------------------------------------------------------------------------
    // TRACK 2: REPUBLIC NAVY (Birth 44 VSY -> 22 VSY, Age 22)
    // -------------------------------------------------------------------------
    private fun navyScenes(homeId: EntityId, homeName: String, homeArt: AssetId, flags: Set<String>): List<OriginScene> = listOf(
        OriginScene(
            id = "navy.a1",
            chapter = OriginChapter.CHILDHOOD,
            chronologicalAge = 8,
            biologicalAge = null,
            yearBby = 36,
            title = "Versorgungsengpass im Orbitaldock",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Aufgewachsen nahe den Raumfahrtrouten von $homeName erlebst du als Kind einen Versorgungsengpass nach einer Frachterblockade.",
            choices = listOf(
                OriginChoice(
                    id = "nav_charts",
                    label = "Hyperraumkarten mit dem Vater studieren",
                    consequenceHint = "+Strategie · +Intelligenz",
                    biographyLine = "Lernte mit 8 Jahren auf $homeName, Hyperraumrouten und Transitfenster zu lesen.",
                    skillDeltas = mapOf(Skill.STRATEGY to 5, Skill.INTELLIGENCE to 3),
                    setFlag = "astro_mind",
                ),
                OriginChoice(
                    id = "dock_crew",
                    label = "Der Dockmannschaft bei Inventarlisten helfen",
                    consequenceHint = "+Verwaltung · +Disziplin",
                    biographyLine = "Half als Kind bei der Erfassung von Frachtbeständen im Orbitaldock von $homeName.",
                    skillDeltas = mapOf(Skill.ADMINISTRATION to 5, Skill.DISCIPLINE to 3),
                    integrityDelta = 5,
                    setFlag = "dock_discipline",
                ),
                OriginChoice(
                    id = "organize_kids",
                    label = "Nachbarschaftshilfe im Wohnblock leiten",
                    consequenceHint = "+Führung · +Empathie",
                    biographyLine = "Organisierte als Kind auf $homeName eine kleine Nachbarschaftshilfe während der Frachterkrise.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 5, Skill.DIPLOMACY to 2),
                    empathyDelta = 5,
                    setFlag = "natural_leader",
                ),
            ),
        ),
        OriginScene(
            id = "navy.a2",
            chapter = OriginChapter.CHILDHOOD,
            chronologicalAge = 10,
            biologicalAge = null,
            yearBby = 34,
            title = "Besuch eines Kreuzers der Justizkräfte",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Ein republikanisches Patrouillenschiff legt im Orbit von $homeName an. Die Offiziere gewähren Schulklassen Einblick in den Brückenbetrieb.",
            choices = listOf(
                OriginChoice(
                    id = "bridge_watch",
                    label = "Sensoren- und Kommandostand beobachten",
                    consequenceHint = "+Taktik · +Ehrgeiz",
                    biographyLine = "Entdeckte beim Besuch eines Patrouillenschiffs die Faszination für Taktik und Brückenführung.",
                    skillDeltas = mapOf(Skill.TACTICS to 5, Skill.LEADERSHIP to 2),
                    ambitionDelta = 5,
                ),
                OriginChoice(
                    id = "reactor_deck",
                    label = "Antriebs- und Energiesysteme erfragen",
                    consequenceHint = "+Intelligenz · +Wirtschaft",
                    biographyLine = "Vertiefte sich früh in die technische Versorgung und Schiffslogistik der Republik.",
                    skillDeltas = mapOf(Skill.INTELLIGENCE to 5, Skill.ECONOMICS to 2),
                    loyaltyDelta = 4,
                ),
            ),
        ),
        OriginScene(
            id = "navy.b1",
            chapter = OriginChapter.YOUTH,
            chronologicalAge = 15,
            biologicalAge = null,
            yearBby = 29,
            title = "Vorbereitungsklasse auf Anaxes",
            locationSystemId = EntityId("system.anaxes"),
            artworkAssetId = AssetId("system.anaxes"),
            narrative = "Die Zitadelle von Anaxes prüft junge Bewerber für den Marinenachwuchs in Simulationen und Führungstests.",
            reactiveNote = if ("astro_mind" in flags) "Deine frühen Hyperraumstudien verschaffen dir im Navigationsmodul einen Vorsprung." else null,
            choices = listOf(
                OriginChoice(
                    id = "sim_tactics",
                    label = "Flottensimulation mit kühnem Flankenmanöver",
                    consequenceHint = "+Taktik · +Mut · +Risiko",
                    biographyLine = "Glänzte mit 15 Jahren in der Anaxes-Vorbereitung durch ein mutiges Simulationsmanöver.",
                    skillDeltas = mapOf(Skill.TACTICS to 5, Skill.STRATEGY to 3),
                    courageDelta = 6,
                    riskDelta = 6,
                    setFlag = "navy_tactics_honors",
                ),
                OriginChoice(
                    id = "sim_logistics",
                    label = "Konvoischutz & Treibstoffreserven absichern",
                    consequenceHint = "+Verwaltung · +Disziplin · +Integrität",
                    biographyLine = "Überzeugte die Ausbilder auf Anaxes durch fehlerfreie Konvoi- und Treibstoffplanung.",
                    skillDeltas = mapOf(Skill.ADMINISTRATION to 5, Skill.DISCIPLINE to 4),
                    integrityDelta = 5,
                ),
            ),
        ),
        OriginScene(
            id = "navy.b2",
            chapter = OriginChapter.YOUTH,
            chronologicalAge = 17,
            biologicalAge = null,
            yearBby = 27,
            title = "Konflikt im Kadettenkorps",
            locationSystemId = EntityId("system.anaxes"),
            artworkAssetId = AssetId("system.anaxes"),
            narrative = "Ein einflussreicher Kadett manipuliert ein Übungsprotokoll, um eine Beförderung zu erzwingen. Du bemerkst die Abweichung.",
            choices = listOf(
                OriginChoice(
                    id = "report_truth",
                    label = "Abweichung formell und sachlich melden",
                    consequenceHint = "+Integrität · +Disziplin · +Respekt",
                    biographyLine = "Meldete als Kadett eine Protokollfälschung und gewann das Vertrauen der Ausbilder.",
                    skillDeltas = mapOf(Skill.DISCIPLINE to 4, Skill.POLITICS to 2),
                    integrityDelta = 8,
                    mentorRespectDelta = 8,
                ),
                OriginChoice(
                    id = "resolve_quietly",
                    label = "Unter vier Augen zur Korrektur bewegen",
                    consequenceHint = "+Diplomatie · +Empathie · +Vertrauen",
                    biographyLine = "Klärte einen Vertrauensbruch im Kadettenkorps ohne öffentlichen Skandal.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.LEADERSHIP to 2),
                    empathyDelta = 5,
                    mentorTrustDelta = 6,
                ),
            ),
        ),
        OriginScene(
            id = "navy.c1",
            chapter = OriginChapter.ENTRY,
            chronologicalAge = 19,
            biologicalAge = null,
            yearBby = 25,
            title = "Marineakademie · Fachrichtung",
            locationSystemId = EntityId("system.anaxes"),
            artworkAssetId = AssetId("system.anaxes"),
            narrative = "Auf der Marineakademie wählst du deinen Schwerpunkt für den regulären Offiziersdienst. Admiralsränge liegen noch weit voraus — zuerst zählt der Dienst auf der Brücke.",
            choices = listOf(
                OriginChoice(
                    id = "tactical_branch",
                    label = "Gefechts- & Feuerleitung",
                    consequenceHint = "+Taktik · +Kampferfahrung · +Erfahrung",
                    biographyLine = "Schloss die Marineakademie mit Schwerpunkt Gefechts- und Feuerleitung ab.",
                    skillDeltas = mapOf(Skill.TACTICS to 5, Skill.COMBAT to 5),
                    experienceDelta = 8,
                ),
                OriginChoice(
                    id = "command_branch",
                    label = "Stabsführung & Verbandsplanung",
                    consequenceHint = "+Strategie · +Führung · +Ruf",
                    biographyLine = "Qualifizierte sich auf Anaxes für Stabsführung und operative Verbandsplanung.",
                    skillDeltas = mapOf(Skill.STRATEGY to 5, Skill.LEADERSHIP to 5),
                    reputationDelta = 6,
                ),
                OriginChoice(
                    id = "fleet_logistics",
                    label = "Werft- & Flottenlogistik",
                    consequenceHint = "+Verwaltung · +Wirtschaft · +Credits",
                    biographyLine = "Absolvierte den Logistikzweig der Marineakademie in enger Zusammenarbeit mit Kuat.",
                    skillDeltas = mapOf(Skill.ADMINISTRATION to 5, Skill.ECONOMICS to 5),
                    creditsDelta = 600L,
                ),
            ),
        ),
        OriginScene(
            id = "navy.c2",
            chapter = OriginChapter.ENTRY,
            chronologicalAge = 21,
            biologicalAge = null,
            yearBby = 23,
            title = "Probefahrt bei Kuat",
            locationSystemId = EntityId("system.kuat"),
            artworkAssetId = AssetId("system.kuat"),
            narrative = "Unter Kommandantin Ilyra Vey absolvierst du eine Probefahrt im Orbit von Kuat. Ein Triebwerksalarm zwingt die Brücke zu einer sofortigen Entscheidung.",
            reactiveNote = if ("dock_discipline" in flags) "Deine Erfahrung mit Dockprotokollen lässt dich die Druckabfallwerte blitzschnell deuten." else null,
            choices = listOf(
                OriginChoice(
                    id = "hold_course",
                    label = "Energie ruhig umleiten und Kurs halten",
                    consequenceHint = "+Disziplin · +Respekt (Vey)",
                    biographyLine = "Bewahrte bei einem Triebwerksalarm unter Kommandantin Ilyra Vey ruhiges Urteilsvermögen.",
                    skillDeltas = mapOf(Skill.DISCIPLINE to 4, Skill.INTELLIGENCE to 4),
                    mentorRespectDelta = 10,
                    mentorTrustDelta = 6,
                ),
                OriginChoice(
                    id = "abort_dock",
                    label = "Sicherheit zuerst — sofortiges Andockmanöver",
                    consequenceHint = "+Verwaltung · +Integrität · +Moral",
                    biographyLine = "Verhinderte durch ein besonnenes Sicherheitsmanöver Schäden bei der Kuat-Probefahrt.",
                    skillDeltas = mapOf(Skill.ADMINISTRATION to 4, Skill.LEADERSHIP to 3),
                    integrityDelta = 5,
                    moraleDelta = 5,
                ),
            ),
        ),
        OriginScene(
            id = "navy.d1",
            chapter = OriginChapter.COMMISSION,
            chronologicalAge = 22,
            biologicalAge = null,
            yearBby = 22,
            title = "Offizierspatent · Leutnant der Marine",
            locationSystemId = EntityId("system.kuat"),
            artworkAssetId = AssetId("system.kuat"),
            narrative = "22 VSY wird der 1. Einsatzverband über Kuat in Bereitschaft versetzt. Du erhältst dein Patent als Leutnant und trittst den Posten als Wachoffizier an.",
            choices = listOf(
                OriginChoice(
                    id = "bridge_duty",
                    label = "Verantwortung auf der Brücke annehmen",
                    consequenceHint = "+Führung · +Vertrauen (Vey) · +Erfahrung",
                    biographyLine = "Übernahm 22 VSY als Leutnant den Dienstposten des Wachoffiziers im 1. Einsatzverband.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 3, Skill.TACTICS to 3),
                    mentorTrustDelta = 8,
                    experienceDelta = 6,
                ),
                OriginChoice(
                    id = "staff_ambition",
                    label = "Zugleich für die stellvertretende Leitung empfehlen",
                    consequenceHint = "+Strategie · +Ehrgeiz · +Ruf",
                    biographyLine = "Begann 22 VSY als Wachoffizier mit klarem Ziel auf den Aufstieg in die Verbandsführung.",
                    skillDeltas = mapOf(Skill.STRATEGY to 4, Skill.POLITICS to 2),
                    ambitionDelta = 7,
                    reputationDelta = 5,
                ),
            ),
        ),
        OriginScene(
            id = "navy.d2",
            chapter = OriginChapter.COMMISSION,
            chronologicalAge = 22,
            biologicalAge = null,
            yearBby = 22,
            title = "Bereitschaft über Kuat",
            locationSystemId = EntityId("system.kuat"),
            artworkAssetId = AssetId("system.kuat"),
            narrative = "Die RS Vigilanz liegt startklar am Orbitalring. Die ersten Meldungen aus dem Vulpter-Korridor laufen bereits ein.",
            choices = listOf(
                OriginChoice(
                    id = "inspect_readiness",
                    label = "Crewlisten & Bereitschaft prüfen",
                    consequenceHint = "+Disziplin · +Moral",
                    biographyLine = "Startete die Kampagne 22 VSY mit einer vollständigen Bereitschaftsprüfung auf Kuat.",
                    skillDeltas = mapOf(Skill.DISCIPLINE to 3, Skill.ADMINISTRATION to 2),
                    moraleDelta = 6,
                ),
                OriginChoice(
                    id = "study_vulpter",
                    label = "Lageberichte aus Vulpter auswerten",
                    consequenceHint = "+Intelligenz · +Strategie",
                    biographyLine = "Analysierte zum Dienstantritt 22 VSY die strategische Lage am Vulpter-Korridor.",
                    skillDeltas = mapOf(Skill.INTELLIGENCE to 3, Skill.STRATEGY to 3),
                    reputationDelta = 3,
                ),
            ),
        ),
    )

    // -------------------------------------------------------------------------
    // TRACK 3: GAR-KLON (Kamino Birth 32 VSY -> 22 VSY: 10 J. chron. / 20 J. biol.)
    // -------------------------------------------------------------------------
    private fun cloneScenes(flags: Set<String>): List<OriginScene> {
        val kamino = EntityId("system.kamino")
        val kaminoArt = AssetId("system.kamino")
        return listOf(
            OriginScene(
                id = "clone.a1",
                chapter = OriginChapter.CHILDHOOD,
                chronologicalAge = 3,
                biologicalAge = 6,
                yearBby = 29,
                title = "Frühprägung in Tipoca City",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Regen prasselt gegen die weißen Kuppeln von Tipoca City. Dank beschleunigter Reifung bist du chronologisch 3 Jahre alt, biologisch jedoch 6 — dein Lernblock beginnt.",
                choices = listOf(
                    OriginChoice(
                        id = "squad_focus",
                        label = "Truppsynchronisation perfektionieren",
                        consequenceHint = "+Disziplin · +Führung · +Loyalität",
                        biographyLine = "Zeigte bereits im ersten Lernblock auf Kamino außergewöhnliche Truppdisziplin.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 5, Skill.LEADERSHIP to 3),
                        loyaltyDelta = 6,
                        setFlag = "squad_bond",
                    ),
                    OriginChoice(
                        id = "hardware_focus",
                        label = "Ausrüstung und Taktiktafeln studieren",
                        consequenceHint = "+Intelligenz · +Taktik",
                        biographyLine = "Fiel den Ausbildern auf Kamino durch schnelles technisches und taktisches Verständnis auf.",
                        skillDeltas = mapOf(Skill.INTELLIGENCE to 4, Skill.TACTICS to 4),
                        setFlag = "clone_analytic",
                    ),
                    OriginChoice(
                        id = "help_brother",
                        label = "Einem strauchelnden Bruder helfen",
                        consequenceHint = "+Empathie · +Moral · +Integrität",
                        biographyLine = "Unterstützte einen Kameraden seines Klon-Trupps bei der ersten Leistungsbewertung.",
                        skillDeltas = mapOf(Skill.LEADERSHIP to 3, Skill.DIPLOMACY to 3),
                        empathyDelta = 7,
                        moraleDelta = 5,
                        setFlag = "brotherhood",
                    ),
                ),
            ),
            OriginScene(
                id = "clone.a2",
                chapter = OriginChapter.CHILDHOOD,
                chronologicalAge = 5,
                biologicalAge = 10,
                yearBby = 27,
                title = "Erste Kadetten-Simulation",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Im Alter von 5 chronologischen (10 biologischen) Jahren absolviert dein Kadettentrupp die erste taktische Orientierungsübung ohne scharfe Waffen.",
                choices = listOf(
                    OriginChoice(
                        id = "point_scout",
                        label = "Vorausaufklärung übernehmen",
                        consequenceHint = "+Taktik · +Mut",
                        biographyLine = "Führte als Klon-Kadett die Orientierungsaufklärung in den Übungskorridoren von Tipoca City.",
                        skillDeltas = mapOf(Skill.TACTICS to 5, Skill.COMBAT to 2),
                        courageDelta = 6,
                        setFlag = "clone_recon",
                    ),
                    OriginChoice(
                        id = "anchor_line",
                        label = "Flanke sichern und Trupp zusammenhalten",
                        consequenceHint = "+Disziplin · +Führung",
                        biographyLine = "Hielt seinen Kadettentrupp bei der ersten Kamino-Übung geschlossen unter Kontrolle.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 4, Skill.LEADERSHIP to 4),
                        loyaltyDelta = 5,
                    ),
                ),
            ),
            OriginScene(
                id = "clone.b1",
                chapter = OriginChapter.YOUTH,
                chronologicalAge = 7,
                biologicalAge = 14,
                yearBby = 25,
                title = "Zitadellen-Prüfung · Vorstufe",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Dein Trupp steht vor der vertikalen Zitadellen-Wand. Die kaminoanischen Beobachter werten Zusammenarbeit ebenso streng wie Tempo.",
                reactiveNote = if ("brotherhood" in flags) "Dein Trupp vertraut dir blind, weil du schon im ersten Block für deine Brüder eingestanden bist." else null,
                choices = listOf(
                    OriginChoice(
                        id = "coordinate_ascent",
                        label = "Koordinierten Aufstieg befehligen",
                        consequenceHint = "+Führung · +Taktik · +Respekt",
                        biographyLine = "Koordinierte seinen Trupp erfolgreich durch die Zitadellen-Vorprüfung auf Kamino.",
                        skillDeltas = mapOf(Skill.LEADERSHIP to 5, Skill.TACTICS to 4),
                        mentorRespectDelta = 8,
                    ),
                    OriginChoice(
                        id = "improvise_route",
                        label = "Unkonventionelle Kletterroute wählen",
                        consequenceHint = "+Kampferfahrung · +Risiko · +Mut",
                        biographyLine = "Meisterte die Zitadellen-Übung durch rasche Improvisation unter Zeitdruck.",
                        skillDeltas = mapOf(Skill.COMBAT to 5, Skill.INTELLIGENCE to 3),
                        riskDelta = 6,
                        courageDelta = 5,
                    ),
                ),
            ),
            OriginScene(
                id = "clone.b2",
                chapter = OriginChapter.YOUTH,
                chronologicalAge = 8,
                biologicalAge = 16,
                yearBby = 24,
                title = "Spezialisierungslehrgang",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Mit 8 chronologischen (16 biologischen) Jahren wählen die Ausbilder geeignete Klone für erweiterte Führungs- und Einsatzmodule aus.",
                choices = listOf(
                    OriginChoice(
                        id = "officer_cadre",
                        label = "Zugführer- und Offizierslehrgang",
                        consequenceHint = "+Führung · +Strategie · +Erfahrung",
                        biographyLine = "Wurde auf Kamino in den erweiterten Offiziers- und Zugführerlehrgang berufen.",
                        skillDeltas = mapOf(Skill.LEADERSHIP to 5, Skill.STRATEGY to 4),
                        experienceDelta = 8,
                    ),
                    OriginChoice(
                        id = "heavy_assault",
                        label = "Panzer- & AT-TE-Gefechtsverbund",
                        consequenceHint = "+Kampferfahrung · +Taktik · +Disziplin",
                        biographyLine = "Spezialisierte sich auf das Zusammenspiel von Kloninfanterie und AT-TE-Läuferverbänden.",
                        skillDeltas = mapOf(Skill.COMBAT to 5, Skill.TACTICS to 4),
                        experienceDelta = 6,
                    ),
                ),
            ),
            OriginScene(
                id = "clone.c1",
                chapter = OriginChapter.ENTRY,
                chronologicalAge = 9,
                biologicalAge = 18,
                yearBby = 23,
                title = "Scharfe Abschlussübung",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Mit 9 chronologischen (18 biologischen) Jahren giltst du als einsatzfähig. Bei der Abschlussübung bricht die Funkverbindung zum Kontrollturm ab.",
                reactiveNote = if ("clone_analytic" in flags) "Deine frühere Analyse der Taktiktafeln hilft dir, das Reserveprotokoll ohne Zögern umzusetzen." else null,
                choices = listOf(
                    OriginChoice(
                        id = "initiative",
                        label = "Eigeninitiative ergreifen und Ziel einnehmen",
                        consequenceHint = "+Taktik · +Mut · +Respekt (Vance)",
                        biographyLine = "Schloss die Kamino-Abschlussübung trotz Funkausfall mit entschlossener Eigeninitiative ab.",
                        skillDeltas = mapOf(Skill.TACTICS to 5, Skill.LEADERSHIP to 4),
                        courageDelta = 6,
                        mentorRespectDelta = 10,
                    ),
                    OriginChoice(
                        id = "protect_squad",
                        label = "Ausfälle vermeiden und geordnet sammeln",
                        consequenceHint = "+Disziplin · +Moral · +Vertrauen (Vance)",
                        biographyLine = "Führte seine Einheit bei Funkausfall ohne einen einzigen simulierten Verlust zum Sammelpunkt.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 5, Skill.ADMINISTRATION to 3),
                        moraleDelta = 7,
                        mentorTrustDelta = 10,
                    ),
                ),
            ),
            OriginScene(
                id = "clone.c2",
                chapter = OriginChapter.ENTRY,
                chronologicalAge = 9,
                biologicalAge = 19,
                yearBby = 23,
                title = "Eigener Rufname & Identität",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Unter deinen Brüdern setzt sich dein gewählter Name durch. Wie verstehst du deine Rolle innerhalb der entstehenden Großen Armee der Republik?",
                choices = listOf(
                    OriginChoice(
                        id = "shield_republic",
                        label = "Verlässlicher Schild für Truppe und Republik",
                        consequenceHint = "+Loyalität · +Integrität · +Disziplin",
                        biographyLine = "Bekräftigte vor dem Ausrücken seine unerschütterliche Loyalität gegenüber Kameraden und Republik.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 4, Skill.LEADERSHIP to 3),
                        loyaltyDelta = 8,
                        integrityDelta = 6,
                    ),
                    OriginChoice(
                        id = "adaptable_commander",
                        label = "Eigenständiges Denken auf dem Gefechtsfeld",
                        consequenceHint = "+Strategie · +Intelligenz · +Durchsetzung",
                        biographyLine = "Entwickelte einen eigenständigen Führungsstil, der taktische Flexibilität über starre Muster stellt.",
                        skillDeltas = mapOf(Skill.STRATEGY to 4, Skill.INTELLIGENCE to 4),
                        assertivenessDelta = 7,
                    ),
                ),
            ),
            OriginScene(
                id = "clone.d1",
                chapter = OriginChapter.COMMISSION,
                chronologicalAge = 10,
                biologicalAge = 20,
                yearBby = 22,
                title = "Marschbefehl 22 VSY · 1. Einsatzlegion",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "22 VSY marschieren die ersten Legionen aus Tipoca City auf die Transportschiffe. Kommandant Kalen Vance teilt dich der 1. Republikanischen Einsatzlegion zu.",
                choices = listOf(
                    OriginChoice(
                        id = "join_legion",
                        label = "Dienst als Lieutenant in der 1. Einsatzlegion antreten",
                        consequenceHint = "+Kampferfahrung · +Vertrauen (Vance) · +Erfahrung",
                        biographyLine = "Wurde 22 VSY (10 J. chron. / 20 J. biol.) als Lieutenant der 1. Republikanischen Einsatzlegion zugeteilt.",
                        skillDeltas = mapOf(Skill.COMBAT to 3, Skill.LEADERSHIP to 3),
                        mentorTrustDelta = 8,
                        experienceDelta = 8,
                    ),
                    OriginChoice(
                        id = "coordinate_transport",
                        label = "Verladung und Logistik der Kompanie sichern",
                        consequenceHint = "+Verwaltung · +Disziplin · +Ruf",
                        biographyLine = "Übernahm 22 VSY neben dem Zugkommando die Verladekoordination auf Kamino.",
                        skillDeltas = mapOf(Skill.ADMINISTRATION to 4, Skill.DISCIPLINE to 3),
                        reputationDelta = 6,
                    ),
                ),
            ),
            OriginScene(
                id = "clone.d2",
                chapter = OriginChapter.COMMISSION,
                chronologicalAge = 10,
                biologicalAge = 20,
                yearBby = 22,
                title = "Abschied von den Sturmplattformen",
                locationSystemId = kamino,
                artworkAssetId = kaminoArt,
                narrative = "Die Klonkriege beginnen. Deine Phase-I-Rüstung ist bereit, deine Einheit steht angetreten.",
                choices = listOf(
                    OriginChoice(
                        id = "inspire_platoon",
                        label = "Kurze Ansprache an den eigenen Zug",
                        consequenceHint = "+Moral · +Führung",
                        biographyLine = "Schwor seinen Zug auf Kamino auf Geschlossenheit und Disziplin ein.",
                        skillDeltas = mapOf(Skill.LEADERSHIP to 3),
                        moraleDelta = 8,
                    ),
                    OriginChoice(
                        id = "check_gear",
                        label = "Letzte Ausrüstungs- und Funkkontrolle",
                        consequenceHint = "+Taktik · +Disziplin",
                        biographyLine = "Überprüfte vor dem Ausrücken persönlich jedes Funkgerät und jeden Energiezellensatz.",
                        skillDeltas = mapOf(Skill.TACTICS to 3, Skill.DISCIPLINE to 2),
                        stressDelta = -4,
                    ),
                ),
            ),
        )
    }

    // -------------------------------------------------------------------------
    // TRACK 4: JEDI-ORDEN (Birth 42 VSY -> 22 VSY, Age 20, Padawan)
    // -------------------------------------------------------------------------
    private fun jediScenes(homeId: EntityId, homeName: String, homeArt: AssetId, flags: Set<String>): List<OriginScene> {
        val dantooine = EntityId("system.dantooine")
        val coruscant = EntityId("system.coruscant")
        return listOf(
            OriginScene(
                id = "jedi.a1",
                chapter = OriginChapter.CHILDHOOD,
                chronologicalAge = 6,
                biologicalAge = null,
                yearBby = 36,
                title = "Frühe Entdeckung der Machtsensitivität",
                locationSystemId = homeId,
                artworkAssetId = homeArt,
                narrative = "Im Alter von 6 Jahren (einem möglichen Aufnahmeszenario — keine starre Regel für alle Jedi) besucht eine Gesandte des Ordens deine Familie auf $homeName, nachdem du ungewöhnliche Intuition gezeigt hast.",
                choices = listOf(
                    OriginChoice(
                        id = "calm_acceptance",
                        label = "Ruhige Neugier — den Weg zum Tempel annehmen",
                        consequenceHint = "+Disziplin · +Integrität · +Vertrauen (Orin)",
                        biographyLine = "Wurde mit 6 Jahren auf $homeName als machtsensitiv erkannt und im Einvernehmen der Familie in den Jedi-Orden aufgenommen.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 5, Skill.INTELLIGENCE to 2),
                        integrityDelta = 6,
                        mentorTrustDelta = 8,
                        setFlag = "serene_child",
                    ),
                    OriginChoice(
                        id = "empathic_bond",
                        label = "Die Gefühle der Umgebung aufmerksam erspüren",
                        consequenceHint = "+Diplomatie · +Empathie",
                        biographyLine = "Zeigte bereits bei der Aufnahme mit 6 Jahren ausgeprägte Empathie und Ruhe.",
                        skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.POLITICS to 2),
                        empathyDelta = 8,
                        setFlag = "jedi_diplomat",
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.a2",
                chapter = OriginChapter.CHILDHOOD,
                chronologicalAge = 9,
                biologicalAge = null,
                yearBby = 33,
                title = "Jünglings-Clan in der Enklave",
                locationSystemId = dantooine,
                artworkAssetId = AssetId("system.dantooine"),
                narrative = "Auf Dantooine trainierst du mit anderen Jünglingen Konzentration, Geduld und einfache Übungsformen — fernab von jeder Kriegsführung.",
                choices = listOf(
                    OriginChoice(
                        id = "meditation_focus",
                        label = "Stille Meditation & Selbstbeherrschung vertiefen",
                        consequenceHint = "+Disziplin · -Stress · +Integrität",
                        biographyLine = "Widmete sich als Jüngling auf Dantooine der inneren Sammlung und Selbstbeherrschung.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 5, Skill.STRATEGY to 2),
                        stressDelta = -5,
                        integrityDelta = 5,
                    ),
                    OriginChoice(
                        id = "archive_study",
                        label = "Geschichte & Diplomatie der Republik studieren",
                        consequenceHint = "+Intelligenz · +Diplomatie",
                        biographyLine = "Studierte als Jüngling die Geschichte der Galaktischen Republik und friedliche Konfliktlösung.",
                        skillDeltas = mapOf(Skill.INTELLIGENCE to 5, Skill.DIPLOMACY to 3),
                        setFlag = "scholar_jedi",
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.b1",
                chapter = OriginChapter.YOUTH,
                chronologicalAge = 13,
                biologicalAge = null,
                yearBby = 29,
                title = "Wechsel in den Jedi-Tempel auf Coruscant",
                locationSystemId = coruscant,
                artworkAssetId = AssetId("system.coruscant"),
                narrative = "Im großen Tempel auf Coruscant beobachtet Meisterin Talia Orin deinen Jahrgang bei den Übergangsprüfungen zur Padawan-Ausbildung.",
                reactiveNote = if ("scholar_jedi" in flags) "Meisterin Orin bemerkt deine präzisen Kenntnisse über die republikanischen Verträge." else null,
                choices = listOf(
                    OriginChoice(
                        id = "defensive_form",
                        label = "Defensives Gleichgewicht & Lichtschwert-Grundform",
                        consequenceHint = "+Kampferfahrung · +Disziplin · +Respekt (Orin)",
                        biographyLine = "Überzeugte Meisterin Talia Orin auf Coruscant durch defensive Ruhe und präzise Technik.",
                        skillDeltas = mapOf(Skill.COMBAT to 5, Skill.DISCIPLINE to 4),
                        mentorRespectDelta = 10,
                    ),
                    OriginChoice(
                        id = "council_mediation",
                        label = "Streit zwischen zwei Mitlernenden ausgleichen",
                        consequenceHint = "+Diplomatie · +Führung · +Vertrauen (Orin)",
                        biographyLine = "Schlichtete einen Konflikt im Coruscant-Tempel und gewann das Vertrauen von Meisterin Talia Orin.",
                        skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.LEADERSHIP to 3),
                        mentorTrustDelta = 10,
                        setFlag = "jedi_diplomat",
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.b2",
                chapter = OriginChapter.YOUTH,
                chronologicalAge = 16,
                biologicalAge = null,
                yearBby = 26,
                title = "Erste Begleitmission mit Meisterin Orin",
                locationSystemId = EntityId("system.naboo"),
                artworkAssetId = AssetId("system.naboo"),
                narrative = "Als Padawan begleitest du Meisterin Talia Orin zu einer angespannten Handelsvermittlung im Mittleren Rand.",
                choices = listOf(
                    OriginChoice(
                        id = "listen_deeply",
                        label = "Versteckte Interessen der Delegationen erkennen",
                        consequenceHint = "+Politik · +Intelligenz · +Diplomatie",
                        biographyLine = "Deckte auf einer Begleitmission mit Meisterin Orin die wahren Hintergründe eines Handelsstreits auf.",
                        skillDeltas = mapOf(Skill.POLITICS to 5, Skill.INTELLIGENCE to 4),
                        reputationDelta = 5,
                    ),
                    OriginChoice(
                        id = "protect_delegates",
                        label = "Sicherheit der Delegierten gewährleisten",
                        consequenceHint = "+Taktik · +Mut · +Kampferfahrung",
                        biographyLine = "Sorgte während einer angespannten Vermittlung für die Sicherheit der zivilen Abgesandten.",
                        skillDeltas = mapOf(Skill.TACTICS to 4, Skill.COMBAT to 4),
                        courageDelta = 6,
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.c1",
                chapter = OriginChapter.ENTRY,
                chronologicalAge = 18,
                biologicalAge = null,
                yearBby = 24,
                title = "Prüfung der Selbstbeherrschung",
                locationSystemId = coruscant,
                artworkAssetId = AssetId("system.coruscant"),
                narrative = "Die separatistische Krise wächst. Im Tempel diskutieren ältere Padawane, ob der Orden politische oder militärische Aufgaben übernehmen darf.",
                choices = listOf(
                    OriginChoice(
                        id = "peacekeeper_oath",
                        label = "Dem Frieden und der Vermittlung verpflichtet bleiben",
                        consequenceHint = "+Diplomatie · +Integrität · +Moral",
                        biographyLine = "Bekräftigte im Vorfeld der Krise das Selbstverständnis der Jedi als Friedenshüter.",
                        skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.DISCIPLINE to 3),
                        integrityDelta = 7,
                        moraleDelta = 5,
                    ),
                    OriginChoice(
                        id = "strategic_prep",
                        label = "Strategische Lage der Republik realistisch studieren",
                        consequenceHint = "+Strategie · +Führung · +Erfahrung",
                        biographyLine = "Studierte auf Coruscant die strategischen Risiken der heraufziehenden Konfrontation.",
                        skillDeltas = mapOf(Skill.STRATEGY to 5, Skill.LEADERSHIP to 4),
                        experienceDelta = 7,
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.c2",
                chapter = OriginChapter.ENTRY,
                chronologicalAge = 19,
                biologicalAge = null,
                yearBby = 23,
                title = "Begegnung im Senatsviertel",
                locationSystemId = coruscant,
                artworkAssetId = AssetId("system.coruscant"),
                narrative = "Im Auftrag von Meisterin Orin überbringst du dem Senatsausschuss einen Bericht über Unruhen im Äußeren Rand.",
                choices = listOf(
                    OriginChoice(
                        id = "candid_report",
                        label = "Unverblümt vor Versorgungsnot warnen",
                        consequenceHint = "+Mut · +Politik · +Ruf",
                        biographyLine = "Mahnte im Senatsviertel offen zur Hilfe für bedrohte Randwelten.",
                        skillDeltas = mapOf(Skill.POLITICS to 4, Skill.LEADERSHIP to 3),
                        courageDelta = 5,
                        reputationDelta = 6,
                    ),
                    OriginChoice(
                        id = "measured_briefing",
                        label = "Sachliche Lageanalyse vorlegen",
                        consequenceHint = "+Verwaltung · +Intelligenz · +Respekt (Orin)",
                        biographyLine = "Lieferte dem Senatsausschuss eine präzise und anerkannte Lageanalyse.",
                        skillDeltas = mapOf(Skill.ADMINISTRATION to 4, Skill.INTELLIGENCE to 4),
                        mentorRespectDelta = 8,
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.d1",
                chapter = OriginChapter.COMMISSION,
                chronologicalAge = 20,
                biologicalAge = null,
                yearBby = 22,
                title = "Dienstantritt als Padawan · 22 VSY",
                locationSystemId = coruscant,
                artworkAssetId = AssetId("system.coruscant"),
                narrative = "22 VSY steht der Orden vor einer historischen Zerreißprobe. Du beginnst als erfahrener Padawan im Jedi-Orden — den Ritterrang musst du dir durch echte Bewährung erst verdienen.",
                choices = listOf(
                    OriginChoice(
                        id = "padawan_service",
                        label = "An Meisterin Orins Seite Verantwortung übernehmen",
                        consequenceHint = "+Disziplin · +Vertrauen (Orin) · +Erfahrung",
                        biographyLine = "Trat 22 VSY als Padawan unter Meisterin Talia Orin den aktiven Ordensdienst auf Coruscant an.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 3, Skill.DIPLOMACY to 3),
                        mentorTrustDelta = 8,
                        experienceDelta = 8,
                    ),
                    OriginChoice(
                        id = "prepare_trials",
                        label = "Gezielt auf die Prüfungen zum Jedi-Ritter hinarbeiten",
                        consequenceHint = "+Kampferfahrung · +Führung · +Ehrgeiz",
                        biographyLine = "Begann 22 VSY als Padawan mit dem erklärten Ziel, die Qualifikation zum Jedi-Ritter zu erfüllen.",
                        skillDeltas = mapOf(Skill.COMBAT to 3, Skill.LEADERSHIP to 3),
                        ambitionDelta = 6,
                        experienceDelta = 8,
                    ),
                ),
            ),
            OriginScene(
                id = "jedi.d2",
                chapter = OriginChapter.COMMISSION,
                chronologicalAge = 20,
                biologicalAge = null,
                yearBby = 22,
                title = "Sammlung vor dem Aufbruch",
                locationSystemId = coruscant,
                artworkAssetId = AssetId("system.coruscant"),
                narrative = "Im Tempel stehen dir Ausbildung, Mentor-Gespräche, diplomatische Kontakte und der spätere Aufstieg im Orden offen.",
                choices = listOf(
                    OriginChoice(
                        id = "inner_balance",
                        label = "Abschließende Meditation im Ratsturm",
                        consequenceHint = "+Moral · -Stress · +Disziplin",
                        biographyLine = "Begann das Jahr 22 VSY gefasst und mit klarem Fokus im Jedi-Tempel.",
                        skillDeltas = mapOf(Skill.DISCIPLINE to 3),
                        moraleDelta = 7,
                        stressDelta = -5,
                    ),
                    OriginChoice(
                        id = "archive_prep",
                        label = "Galaktische Krisenkarten im Archiv prüfen",
                        consequenceHint = "+Strategie · +Intelligenz",
                        biographyLine = "Bereitete sich im Jedi-Archiv auf die Lage in den Krisensektoren von 22 VSY vor.",
                        skillDeltas = mapOf(Skill.STRATEGY to 3, Skill.INTELLIGENCE to 2),
                    ),
                ),
            ),
        )
    }

    // -------------------------------------------------------------------------
    // TRACK 5: CIS / REGIONAL & ZIVIL (Birth 45/46 VSY -> 22 VSY, Age 23–24)
    // -------------------------------------------------------------------------
    private fun cisCivilScenes(
        homeId: EntityId,
        homeSlug: String,
        homeName: String,
        homeArt: AssetId,
        flags: Set<String>,
    ): List<OriginScene> = listOf(
        OriginScene(
            id = "regional.a1",
            chapter = OriginChapter.CHILDHOOD,
            chronologicalAge = 8,
            biologicalAge = null,
            yearBby = 37,
            title = "Handelskontor am Rand der Kernrouten",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Auf $homeName erlebst du früh, wie Zölle, Frachtrouten und ferne Senatsbeschlüsse über den Alltag deiner Heimat entscheiden.",
            choices = listOf(
                OriginChoice(
                    id = "trade_books",
                    label = "Bilanzen und Frachtbücher verstehen lernen",
                    consequenceHint = "+Wirtschaft · +Verwaltung · +Credits",
                    biographyLine = "Lernte als Kind auf $homeName den Umgang mit Frachtbilanzen und Handelsrouten.",
                    skillDeltas = mapOf(Skill.ECONOMICS to 5, Skill.ADMINISTRATION to 3),
                    creditsDelta = 400L,
                    setFlag = "merchant_mind",
                ),
                OriginChoice(
                    id = "local_pride",
                    label = "Für regionale Eigenständigkeit eintreten",
                    consequenceHint = "+Politik · +Durchsetzung",
                    biographyLine = "Entwickelte auf $homeName ein starkes Bewusstsein für regionale Selbstbestimmung.",
                    skillDeltas = mapOf(Skill.POLITICS to 5, Skill.LEADERSHIP to 2),
                    assertivenessDelta = 6,
                    setFlag = "regional_pride",
                ),
                OriginChoice(
                    id = "neutral_bridge",
                    label = "Zwischen Händlern verschiedener Welten vermitteln",
                    consequenceHint = "+Diplomatie · +Empathie",
                    biographyLine = "Schlichtete bereits früh Missverständnisse zwischen durchreisenden Händlern auf $homeName.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.INTELLIGENCE to 2),
                    empathyDelta = 6,
                    setFlag = "corridor_broker",
                ),
            ),
        ),
        OriginScene(
            id = "regional.a2",
            chapter = OriginChapter.CHILDHOOD,
            chronologicalAge = 10,
            biologicalAge = null,
            yearBby = 35,
            title = "Steuerstreit der Handelsrouten",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Neue Abgaben auf dem Handelskorridor sorgen auf $homeName für hitzige Debatten über die Zuverlässigkeit des Galaktischen Senats.",
            choices = listOf(
                OriginChoice(
                    id = "pragmatic_view",
                    label = "Nüchterne Analyse statt Parolen",
                    consequenceHint = "+Intelligenz · +Wirtschaft",
                    biographyLine = "Bewahrte im Streit um Handelszölle einen analytischen Blick auf reale Lieferketten.",
                    skillDeltas = mapOf(Skill.INTELLIGENCE to 4, Skill.ECONOMICS to 4),
                ),
                OriginChoice(
                    id = "civic_solidarity",
                    label = "Betroffene Arbeiterfamilien unterstützen",
                    consequenceHint = "+Empathie · +Führung · +Ruf",
                    biographyLine = "Setzte sich auf $homeName früh für betroffene Werft- und Raumhafenfamilien ein.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 4, Skill.DIPLOMACY to 3),
                    empathyDelta = 5,
                    reputationDelta = 4,
                ),
            ),
        ),
        OriginScene(
            id = "regional.b1",
            chapter = OriginChapter.YOUTH,
            chronologicalAge = 15,
            biologicalAge = null,
            yearBby = 30,
            title = "Ausbildung im Raumhafensektor",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Mit 15 Jahren absolvierst du eine technische und kaufmännische Lehre im Raumhafensektor von $homeName.",
            reactiveNote = if ("merchant_mind" in flags) "Deine frühen Kenntnisse im Frachtwesen erlauben dir die eigenständige Prüfung komplexer Routen." else null,
            choices = listOf(
                OriginChoice(
                    id = "dispatch_control",
                    label = "Flugkontrolle & Korridorüberwachung",
                    consequenceHint = "+Verwaltung · +Taktik · +Disziplin",
                    biographyLine = "Qualifizierte sich mit 15 Jahren für die Flug- und Transitüberwachung auf $homeName.",
                    skillDeltas = mapOf(Skill.ADMINISTRATION to 5, Skill.TACTICS to 3),
                    creditsDelta = 300L,
                ),
                OriginChoice(
                    id = "industrial_eng",
                    label = "Industrielle Fertigung & Werftlogistik",
                    consequenceHint = "+Wirtschaft · +Intelligenz · +Credits",
                    biographyLine = "Erlangte fundierte Praxis in der orbitalen Fertigungs- und Zulieferlogistik.",
                    skillDeltas = mapOf(Skill.ECONOMICS to 5, Skill.INTELLIGENCE to 4),
                    creditsDelta = 500L,
                ),
            ),
        ),
        OriginScene(
            id = "regional.b2",
            chapter = OriginChapter.YOUTH,
            chronologicalAge = 17,
            biologicalAge = null,
            yearBby = 28,
            title = "Gesandte der Konföderation & der Republik",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Sowohl Vertreter separatistischer Industriekonsortien als auch neutrale Korridorbehörden und republikanische Werftgruppen suchen fähigen Nachwuchs.",
            choices = listOf(
                OriginChoice(
                    id = "cis_sympathy",
                    label = "Offenheit für die Konföderation unabhängiger Systeme",
                    consequenceHint = "+Politik · +Strategie · Weg zur KUS-Flotte",
                    biographyLine = "Knüpfte mit 17 Jahren erste berufliche Verbindungen zur entstehenden Konföderation.",
                    skillDeltas = mapOf(Skill.POLITICS to 4, Skill.STRATEGY to 4),
                    ambitionDelta = 5,
                    setFlag = "cis_lean",
                ),
                OriginChoice(
                    id = "independent_neutral",
                    label = "Unabhängige Neutralität & offener Handel",
                    consequenceHint = "+Diplomatie · +Integrität · Weg zur Korridoraufsicht",
                    biographyLine = "Vertrat die Neutralität der Transitkorridore gegenüber beiden großen Machtblöcken.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.ADMINISTRATION to 3),
                    integrityDelta = 6,
                ),
            ),
        ),
        OriginScene(
            id = "regional.c1",
            chapter = OriginChapter.ENTRY,
            chronologicalAge = 20,
            biologicalAge = null,
            yearBby = 25,
            title = "Richtungsentscheidung · Organisation & Loyalität",
            locationSystemId = homeId,
            artworkAssetId = homeArt,
            narrative = "Jetzt wählst du deinen tatsächlichen institutionellen Dienstweg für die kommenden Jahre — ohne Zwang zur Republik.",
            choices = listOf(
                OriginChoice(
                    id = "choose_cis",
                    label = "Separatistische Sektorflotte (Geonosis · KUS)",
                    consequenceHint = "Fraktion: Separatisten · +Taktik · +Strategie",
                    biographyLine = "Entschied sich gegen den Senat und trat dem Offiziersstab der Separatistischen Sektorflotte bei.",
                    skillDeltas = mapOf(Skill.TACTICS to 5, Skill.STRATEGY to 5),
                    courageDelta = 5,
                    mentorRespectDelta = 8,
                    setFlag = "allegiance_cis",
                ),
                OriginChoice(
                    id = "choose_neutral",
                    label = "Korridoraufsicht Vulpter (Neutral)",
                    consequenceHint = "Fraktion: Neutral · +Diplomatie · +Verwaltung",
                    biographyLine = "Trat in den Dienst der neutralen Korridoraufsicht Vulpter unter Nolan Bex.",
                    skillDeltas = mapOf(Skill.DIPLOMACY to 5, Skill.ADMINISTRATION to 5),
                    integrityDelta = 5,
                    mentorTrustDelta = 8,
                    setFlag = "allegiance_neutral",
                ),
                OriginChoice(
                    id = "choose_kdy",
                    label = "Kuat Drive Yards (Industrie · Republik)",
                    consequenceHint = "Organisation: KDY · +Wirtschaft · +Credits",
                    biographyLine = "Nahm eine Fachstelle im Werftmanagement der Kuat Drive Yards unter Dara Tal an.",
                    skillDeltas = mapOf(Skill.ECONOMICS to 5, Skill.ADMINISTRATION to 4),
                    creditsDelta = 900L,
                    mentorRespectDelta = 8,
                    setFlag = "allegiance_kdy",
                ),
            ),
        ),
        OriginScene(
            id = "regional.c2",
            chapter = OriginChapter.ENTRY,
            chronologicalAge = 22,
            biologicalAge = null,
            yearBby = 23,
            title = "Bewährungsprobe im Sektorbetrieb",
            locationSystemId = if ("allegiance_cis" in flags || homeSlug in setOf("geonosis", "muunilinst")) EntityId("system.geonosis") else homeId,
            artworkAssetId = if ("allegiance_cis" in flags || homeSlug in setOf("geonosis", "muunilinst")) AssetId("system.geonosis") else homeArt,
            narrative = "Kurz vor Ausbruch des Krieges gerät ein wichtiger Lieferkonvoi in einen Engpass. Deine Entscheidung zeigt, wie du unter Druck arbeitest.",
            choices = listOf(
                OriginChoice(
                    id = "reroute_fast",
                    label = "Mutige Alternativroute freigeben",
                    consequenceHint = "+Strategie · +Risiko · +Erfahrung",
                    biographyLine = "Rettete eine kritische Lieferung durch eine zügig geplante Ausweichroute.",
                    skillDeltas = mapOf(Skill.STRATEGY to 4, Skill.TACTICS to 3),
                    riskDelta = 6,
                    experienceDelta = 7,
                ),
                OriginChoice(
                    id = "audit_contracts",
                    label = "Verträge & Reserven sauber absichern",
                    consequenceHint = "+Wirtschaft · +Verwaltung · +Credits",
                    biographyLine = "Sicherte die Lieferkette durch sorgfältige Vertrags- und Reserveprüfung ab.",
                    skillDeltas = mapOf(Skill.ECONOMICS to 4, Skill.ADMINISTRATION to 4),
                    creditsDelta = 500L,
                ),
            ),
        ),
        OriginScene(
            id = "regional.d1",
            chapter = OriginChapter.COMMISSION,
            chronologicalAge = if ("allegiance_cis" in flags) 24 else 23,
            biologicalAge = null,
            yearBby = 22,
            title = "Ausbruch der Krise · 22 VSY",
            locationSystemId = when {
                "allegiance_cis" in flags -> EntityId("system.geonosis")
                "allegiance_kdy" in flags -> EntityId("system.kuat")
                else -> EntityId("system.vulpter")
            },
            artworkAssetId = when {
                "allegiance_cis" in flags -> AssetId("system.geonosis")
                "allegiance_kdy" in flags -> AssetId("system.kuat")
                else -> AssetId("system.vulpter")
            },
            narrative = "22 VSY eskaliert der Konflikt zwischen Republik und Konföderation. Dein Startposten steht fest — mit echten lokalen Konsequenzen.",
            choices = listOf(
                OriginChoice(
                    id = "step_up",
                    label = "Volle Verantwortung im Stab übernehmen",
                    consequenceHint = "+Führung · +Vertrauen · +Erfahrung",
                    biographyLine = "Trat 22 VSY mit klarer Verantwortung seinen Dienst im gewählten Sektorstab an.",
                    skillDeltas = mapOf(Skill.LEADERSHIP to 4, Skill.DISCIPLINE to 2),
                    mentorTrustDelta = 8,
                    experienceDelta = 7,
                ),
                OriginChoice(
                    id = "build_network",
                    label = "Einfluss und Kontakte im Sektor ausbauen",
                    consequenceHint = "+Politik · +Diplomatie · +Ruf",
                    biographyLine = "Nutze den Krisenbeginn 22 VSY zum Aufbau eines verlässlichen regionalen Netzwerks.",
                    skillDeltas = mapOf(Skill.POLITICS to 4, Skill.DIPLOMACY to 3),
                    reputationDelta = 7,
                ),
            ),
        ),
        OriginScene(
            id = "regional.d2",
            chapter = OriginChapter.COMMISSION,
            chronologicalAge = if ("allegiance_cis" in flags) 24 else 23,
            biologicalAge = null,
            yearBby = 22,
            title = "Start in eine unsichere Galaxis",
            locationSystemId = when {
                "allegiance_cis" in flags -> EntityId("system.geonosis")
                "allegiance_kdy" in flags -> EntityId("system.kuat")
                else -> EntityId("system.vulpter")
            },
            artworkAssetId = when {
                "allegiance_cis" in flags -> AssetId("system.geonosis")
                "allegiance_kdy" in flags -> AssetId("system.kuat")
                else -> AssetId("system.vulpter")
            },
            narrative = "Deine Akte ist vollständig. Deine Herkunft, deine Fähigkeiten und deine Loyalität bestimmen den Auftakt deiner Kampagne.",
            choices = listOf(
                OriginChoice(
                    id = "reserve_funds",
                    label = "Persönliche Rücklage sichern",
                    consequenceHint = "+Wirtschaft · +Credits",
                    biographyLine = "Startete 22 VSY mit einer soliden persönlichen Rücklage in die Krisenjahre.",
                    skillDeltas = mapOf(Skill.ECONOMICS to 3),
                    creditsDelta = 400L,
                ),
                OriginChoice(
                    id = "readiness_brief",
                    label = "Sektordossiers auswerten",
                    consequenceHint = "+Intelligenz · +Moral",
                    biographyLine = "Sichtete zum Auftakt 22 VSY alle aktuellen Sektordossiers und Handelsmeldungen.",
                    skillDeltas = mapOf(Skill.INTELLIGENCE to 3, Skill.DISCIPLINE to 2),
                    moraleDelta = 6,
                ),
            ),
        ),
    )
}

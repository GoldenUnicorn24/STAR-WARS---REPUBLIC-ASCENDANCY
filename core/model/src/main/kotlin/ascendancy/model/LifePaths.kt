package ascendancy.model

enum class LifePath(
    val title: String, val track: OriginTrack, val home: String = track.defaultHomeworld,
    val role: StartingRole = StartingRole.OFFICER, val allegiance: String? = null,
) {
    COMMANDER("Flottenkapitän · 1. Einsatzverband", OriginTrack.NAVY, "system.kuat", StartingRole.COMMANDER),
    WATCH("Leutnant · Wachdienst", OriginTrack.NAVY),
    GAR("GAR · Zugführung", OriginTrack.CLONE),
    MILITIA("Miliz · Heimatschutz", OriginTrack.MILITIA),
    PADAWAN("Padawan · Tempeldienst", OriginTrack.JEDI),
    CIS("KUS · Sektorstab", OriginTrack.CIS_CIVIL, "system.geonosis", allegiance = "allegiance_cis"),
    YARD("Kuat · Werftkoordination", OriginTrack.CIS_CIVIL, "system.kuat", allegiance = "allegiance_kdy"),
    TRANSIT("Vulpter · Korridoraufsicht", OriginTrack.CIS_CIVIL, allegiance = "allegiance_neutral"),
    SECTOR("Sektoradmiral · Kernkorridor", OriginTrack.NAVY, role = StartingRole.ADMIRAL),
    SUPREME("Oberbefehl · Republik", OriginTrack.NAVY, "system.coruscant", StartingRole.SUPREME);

    val key get() = "v1.$name"

    fun draft(): OriginDraft {
        var d = OriginDraft(template = key, track = track, homeworldId = home)
        for (i in 0 until OriginsEngine.TOTAL_SCENES) {
            val scene = OriginsEngine.scenesFor(d)[i]
            val choice = scene.choices.firstOrNull { allegiance != null && it.setFlag == allegiance }
                ?: scene.choices.first()
            d = d.copy(choices = d.choices + (scene.id to choice.id))
        }
        return d
    }
}

fun OriginDraft.startFile(): OriginOutcome {
    val path = template?.let { id -> LifePath.entries.single { it.key == id } }
    val result = OriginsEngine.evaluate(path?.draft() ?: this)
    if (path == null) return if (note.isBlank()) result else result.copy(
        biography = result.biography + BiographyEntry("22 VSY", "", "Persönlich", "Eigene Notiz", note.take(400))
    )
    if (path.role == StartingRole.OFFICER) return result.copy(
        biography = result.biography.filterIndexed { i, _ -> i in listOf(0, 2, 4, 5, 7) }
    )
    val (position, org, age) = when (path) {
        LifePath.COMMANDER -> Triple("first", "first", 36)
        LifePath.SECTOR -> Triple("sector", "sector-command", 46)
        else -> Triple("supreme", "high-command", 53)
    }
    val stations = listOf(
        18 to "Aufnahme an der Akademie von Anaxes. Ilyra Vey begleitet die erste Navigationsprüfung.",
        22 to "Wachdienst über Kuat. Eine falsche Transitmeldung zwingt die Brücke zum Abbruch.",
        27 to "Nach der Aufarbeitung des Vorfalls übernimmt die ehemalige Wache die Ausbildung neuer Crews.",
        32 to "Die Leitung einer Evakuierung im Kernkorridor bringt eine Empfehlung für den Führungsstab.",
        age to path.title,
    )
    return result.copy(
        chronologicalAge = age, dutyLabel = path.title, positionId = EntityId("position.$position"),
        organizationId = EntityId("org.$org"), startSystemId = EntityId(path.home),
        rankId = EntityId(if (age == 36) "rank.navy.captain" else "rank.navy.admiral"),
        skills = result.skills.improve(Skill.LEADERSHIP, 12).let {
            it.copy(scores = it.scores + (Skill.LEADERSHIP to it[Skill.LEADERSHIP].coerceIn(58,82)))
        },
        condition = result.condition.copy(experience = 55, reputation = 35),
        biography = stations.map { (years, line) ->
            BiographyEntry("${22 + age - years} VSY", "$years Jahre", "Marine", path.title, line)
        },
    )
}

fun OriginDraft.commander() = startFile().let {
    CommanderDraft(name.trim(), it.homeworldId, it.chronologicalAge, pronouns.trim(),
        portrait = portrait, gender = gender.trim(), rules = rules,
        role = LifePath.entries.find { p -> p.key == template }?.role ?: StartingRole.OFFICER, originOutcome = it)
}

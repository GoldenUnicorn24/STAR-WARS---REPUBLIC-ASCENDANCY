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
    SUPREME("Oberbefehl · Republik", OriginTrack.NAVY, "system.coruscant", StartingRole.SUPREME),
    JEDI_GENERAL("Jedi-General · Gemeinsames Einsatzkommando", OriginTrack.JEDI, "system.coruscant"),
    TROOPER("Klonsoldat · Einfacher Dienst", OriginTrack.CLONE),
    CITIZEN("Corellia · Hafenarbeit", OriginTrack.MILITIA),
    DELEGATE("Coruscant · Ausschussdienst", OriginTrack.MILITIA, "system.coruscant");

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
    val result = OriginsEngine.evaluate(path?.draft()?.copy(age = age) ?: this)
    if (path == null) return if (note.isBlank()) result else result.copy(
        biography = result.biography + BiographyEntry("22 VSY", "", "Persönlich", "Eigene Notiz", note.take(400))
    )
    val remark = StartAge.remark(this)
    personalFile(path, result, age, remark)?.let { return it }
    if (path.role == StartingRole.OFFICER) {
        val (quiet, scenes) = result.biography.partition { it.chapter == QUIET_CHAPTER }
        val stations = scenes.filterIndexed { i, _ -> i in listOf(0, 2, 4, 5, 7) }
        return result.copy(biography = stations.dropLast(1) + quiet + stations.last().let {
            if (remark == null) it else it.copy(summary = "${it.summary} $remark")
        })
    }
    val (position, org, nominal) = when (path) {
        LifePath.COMMANDER -> Triple("first", "first", 36)
        LifePath.SECTOR -> Triple("sector", "sector-command", 46)
        else -> Triple("supreme", "high-command", 53)
    }
    val age = this.age ?: nominal
    val stations = listOfNotNull(
        minOf(18, age) to "Aufnahme an der Akademie von Anaxes. Ilyra Vey begleitet die erste Navigationsprüfung.",
        StartAge.station(22, nominal, age, training = true) to "Wachdienst über Kuat. Eine falsche Transitmeldung zwingt die Brücke zum Abbruch.",
        // A short career has no room for years as an instructor.
        if (age < 28) null else StartAge.station(27, nominal, age) to "Nach der Aufarbeitung des Vorfalls übernimmt die ehemalige Wache die Ausbildung neuer Crews.",
        StartAge.station(32, nominal, age) to "Die Leitung einer Evakuierung im Kernkorridor bringt eine Empfehlung für den Führungsstab.",
        age to listOfNotNull(path.title, remark).joinToString(". "),
    )
    return result.copy(
        chronologicalAge = age, dutyLabel = path.title, positionId = EntityId("position.$position"),
        organizationId = EntityId("org.$org"), startSystemId = EntityId(path.home),
        rankId = EntityId(if (path == LifePath.COMMANDER) "rank.navy.captain" else "rank.navy.admiral"),
        skills = result.skills.improve(Skill.LEADERSHIP, 12).let {
            it.copy(scores = it.scores + (Skill.LEADERSHIP to it[Skill.LEADERSHIP].coerceIn(58,82)))
        },
        condition = result.condition.copy(experience = served(55, age), reputation = 35),
        biography = stations.map { (years, line) ->
            BiographyEntry("${22 + age - years} VSY", "$years Jahre", "Marine", path.title, line)
        },
    )
}

/** Experience is time served. A young officer brings less of it, an old one no extra. */
private fun served(usual: Int, age: Int) = minOf(usual, 30 + (age - 18).coerceAtLeast(0) * 2)

private data class Station(val years: Int, val title: String, val text: String, val training: Boolean = false)

/** Prepared lives that do not end in one of the five officer careers. */
private fun personalFile(path: LifePath, result: OriginOutcome, chosen: Int?, remark: String?): OriginOutcome? {
    fun life(nominal: Int, age: Int, chapter: String, stations: List<Station>) = stations.mapIndexed { index, it ->
        val years = if (result.isClone) minOf(it.years, age).let { y -> if (index == stations.lastIndex) age else y }
            else StartAge.station(it.years, nominal, age, it.training)
        BiographyEntry("${22 + age - years} VSY", "$years Jahre", chapter, it.title,
            if (index == stations.lastIndex && remark != null) "${it.text} $remark" else it.text)
    }
    return when (path) {
        LifePath.JEDI_GENERAL -> {
            val age = chosen ?: 34
            result.copy(
                chronologicalAge = age, dutyLabel = "Jedi-Ritter · General der Republik",
                positionId = JointCommand.knight, rankId = EntityId("rank.jedi.knight"), startSystemId = EntityId("system.kuat"),
                skills = result.skills.copy(scores = result.skills.scores + mapOf(
                    Skill.LEADERSHIP to 62, Skill.STRATEGY to 58, Skill.TACTICS to 60, Skill.DISCIPLINE to 64, Skill.DIPLOMACY to 56, Skill.COMBAT to 60)),
                condition = result.condition.copy(experience = served(58, age), reputation = 32),
                biography = life(34, age, "Jedi-Orden", listOf(
                    Station(4, "Aufnahme in den Tempel", "Der Orden erkennt die Machtbegabung. Die Kindheit gehört dem Tempel auf Coruscant."),
                    Station(13, "Padawan von Talia Orin", "Erste Reisen mit der Meisterin. Auf Naboo endet ein Schlichtungsversuch ohne Ergebnis."),
                    Station(24, "Ritterprüfung", "Der Rat erkennt die Prüfungen an. Es folgen eigene Aufträge im Mittleren Rand.", training = true),
                    Station(31, "Evakuierung von Bothawui", "Gemeinsam mit Oren Dar bringt der Ritter zwei Frachter durch eine Blockade."),
                    Station(34, "Ernennung zum General", "Nach der Schlacht von Geonosis überträgt das Sektorkommando dem Ritter das Gemeinsame Einsatzkommando bei Kuat."),
                )),
            )
        }
        LifePath.TROOPER -> result.copy(
            dutyLabel = "Klonsoldat · 1. Einsatzlegion", positionId = EntityId("position.gar-trooper"),
            rankId = EntityId("rank.enlisted.trooper"),
            biography = life(10, result.chronologicalAge, "Kamino", listOf(
                Station(0, "Produktionsreihe Kamino", "Beschleunigte Reifung. Die Nummer kommt vor dem Namen."),
                Station(4, "Erste Formationsübung", "Der Trupp besteht die Übung erst im dritten Anlauf und gemeinsam."),
                Station(8, "Waffenausbildung", "Solide Ergebnisse, keine Auswahl für die Offizierslinie."),
                Station(10, "Dienstantritt", "Zuweisung als Soldat zur 1. Republikanischen Einsatzlegion. Kein eigenes Kommando."),
            )),
        )
        LifePath.DELEGATE -> {
            val age = chosen ?: 29
            result.copy(
                chronologicalAge = age, dutyLabel = "Referat · Versorgungsausschuss", positionId = EntityId("position.council-clerk"),
                organizationId = EntityId("org.republic"), rankId = EntityId("rank.civil.officer"), startSystemId = EntityId("system.coruscant"), mentorId = null,
                skills = result.skills.copy(scores = result.skills.scores + mapOf(Skill.POLITICS to 52, Skill.DIPLOMACY to 50, Skill.ADMINISTRATION to 54, Skill.COMBAT to 24)),
                biography = life(29, age, "Verwaltung", listOf(
                    Station(8, "Untere Ebenen von Coruscant", "Licht gibt es dort nur aus Röhren. Die Akten der Eltern liegen nie dort, wo sie liegen sollen."),
                    Station(18, "Ausbildung in der Verwaltung", "Der erste eigene Vermerk rettet eine Lieferung, die niemand vermisst hatte.", training = true),
                    Station(24, "Wahlkreisbüro", "Hunderte Briefe von Menschen, die auf Antwort warten. Einige bekommen sie."),
                    Station(29, "Referat im Versorgungsausschuss", "Du bereitest vor, was andere beschließen. Noch."),
                )),
            )
        }
        LifePath.CITIZEN -> {
            val age = chosen ?: 24
            result.copy(
                chronologicalAge = age, dutyLabel = "Hafenarbeit · Corellia", positionId = EntityId("position.harbor-hand"),
                organizationId = JointCommand.harbor, rankId = EntityId("rank.work.hand"), mentorId = JointCommand.harborMaster,
                biography = life(24, age, "Zivil", listOf(
                    Station(7, "Wohnblock am Frachthafen", "Nachts starten die Frachter, morgens wartet die Schule."),
                    Station(16, "Erste Schicht", "Ein Ferienjob im Lager wird zur festen Stelle."),
                    Station(21, "Der Unfall an Rampe neun", "Eine gelöste Ladung verletzt zwei Kollegen. Seitdem prüft die Schicht jede Klammer doppelt."),
                    Station(24, "Krieg im Außenring", "Die Rekrutierer stehen am Tor. Der eigene Platz bleibt vorerst im Hafen."),
                )),
            )
        }
        else -> null
    }
}

fun OriginDraft.commander() = startFile().let {
    CommanderDraft(name.trim(), it.homeworldId, it.chronologicalAge, pronouns.trim(),
        portrait = portrait, gender = gender.trim(), rules = rules,
        role = LifePath.entries.find { p -> p.key == template }?.role ?: StartingRole.OFFICER, originOutcome = it.copy(story = template, originChoices = choices, catalog = catalog),
        circle = circle, companion = companion.takeIf { circle == CircleMode.PARTNER }, setup = if (rules.mode == GameMode.CAREER) StartSetup() else setup)
}

internal fun OriginDraft.directions() = listOf(track) + OriginTrack.entries.filter {
    !track.isClone && it != track && it != OriginTrack.JEDI && homeworldId in it.allowedHomeworlds
}

internal fun OriginDraft.destination() = directions().find { it.name == choices["v2.direction"] } ?: track

internal fun OriginDraft.extendedScenes(): List<OriginScene> {
    val early = OriginsEngine.scenesFor(copy(catalog = 1))
    val target = destination()
    val later = OriginsEngine.scenesFor(copy(catalog = 1, track = target))
    val clone = track.isClone
    val age = later.last().chronologicalAge + extraYears()
    val workshop = choices["v2.circle"] != "listen"
    val trial = when (target) {
        OriginTrack.JEDI -> "Im Tempel unterbricht ein Jüngling die Meditation. Er hat Angst vor der Prüfung."
        OriginTrack.CLONE -> "Im Kamino-Simulator verliert ein Bruder den Anschluss. Eure Wertung läuft weiter."
        OriginTrack.MILITIA -> "Die Schutzübung am Raumhafen stockt. Zwei Viertel beanspruchen denselben Sammelplatz."
        OriginTrack.NAVY -> "Im Brückensimulator meldet die Navigation eine Abweichung. Der Schichtleiter will den Plan halten."
        OriginTrack.CIS_CIVIL -> "Die Transitstelle erhält zwei widersprüchliche Frachtlisten. Der Rat drängt zur Freigabe."
    }
    fun node(key: String, anchor: OriginScene, chapter: OriginChapter, title: String, text: String,
             first: String, second: String, skill: Skill, other: Skill): OriginScene {
        fun answer(id: String, label: String, focus: Skill, trust: Int) = OriginChoice(
            id, label, focus.label, "$title · $label", mapOf(focus to 2),
            mentorTrustDelta = trust, setFlag = "$key.$id",
        )
        return anchor.copy(id = "v2.$key", chapter = chapter, title = title, narrative = text, reactiveNote = null,
            choices = listOf(answer("act", first, skill, 0), answer("listen", second, other, 1)))
    }
    val direction = node("direction", early[3], OriginChapter.DIRECTION, "Dein Weg",
        if (clone) "Die Ausbilder teilen die nächste Gruppe ein. Welche Aufgabe übernimmst du?"
        else "Welche Ausbildung beantragst du? Der Orden setzt frühe Entdeckung voraus. Lokale Stellen hängen von der Heimat ab.",
        "Lernteam anleiten", "Übungsprotokoll führen", Skill.LEADERSHIP, Skill.DISCIPLINE)
    val choices = directions()
    val failed = choicesOfTrialFailed()
    return listOf(
        early[0],
        node("circle", early[0], OriginChapter.CHILDHOOD, "Freie Stunden",
            "In der Unterkunft wird ein altes Funkgerät herumgereicht. Ein anderes Kind sitzt allein am Fenster.",
            "Gemeinsam den Empfang verbessern", "Nach der Geschichte des Kindes fragen", Skill.INTELLIGENCE, Skill.DIPLOMACY),
        early[1],
        if (workshop) node("radio", early[1], OriginChapter.CHILDHOOD, "Eine Stimme im Rauschen",
            "Euer Funkgerät empfängt einen vermissten Frachter. Die Erwachsenen brauchen Hinweise.",
            "Die Zeiten aufzeichnen", "Die Aufsicht sofort holen", Skill.ADMINISTRATION, Skill.DISCIPLINE)
        else node("friend", early[1], OriginChapter.CHILDHOOD, "Ein gebrochenes Versprechen",
            "Dein neuer Freund hat eine Prüfung versäumt. Die Gruppe will ihn ausschließen.",
            "Für eine zweite Chance sprechen", "Mit ihm nachlernen", Skill.DIPLOMACY, Skill.LEADERSHIP),
        early[2],
        node("school", early[2], OriginChapter.YOUTH, "Die gemeinsame Arbeit",
            "Zwei Gruppen reichen denselben Entwurf ein. Deine Unterschrift steht auf beiden.",
            "Die Entstehung rekonstruieren", "Eine gemeinsame Abgabe aushandeln", Skill.INTELLIGENCE, Skill.DIPLOMACY),
        early[3],
        if (choices.size == 1) direction else direction.copy(choices = choices.map {
            OriginChoice(it.name, it.label, it.subtitle, "Bewerbung · ${it.label}", ambitionDelta = 2)
        }),
        node("sponsor", later[4], OriginChapter.DIRECTION, "Das Stipendium",
            "Für die Ausbildung fehlt ein Platz im Wohnheim. Deine Vertrauensperson bietet Hilfe an.",
            "Einen Platz durch Archivdienst verdienen", "Um eine Empfehlung bitten", Skill.ADMINISTRATION, Skill.DIPLOMACY),
        later[4],
        node("trial.$target", later[4], OriginChapter.ENTRY, "Unter Zeitdruck", trial,
            "Die Prüfung für eine Klärung unterbrechen", "Im Team eine Lösung suchen", Skill.DISCIPLINE, Skill.LEADERSHIP),
        node(if (failed) "retry" else "coach", later[4], OriginChapter.ENTRY,
            if (failed) "Zeitlimit überschritten" else "Nachhilfe",
            if (failed) "Die Prüfung wurde abgebrochen. Du darfst nacharbeiten." else "Ein Mitglied der Gruppe braucht deine Hilfe.",
            "Eine zusätzliche Übung ansetzen", "Den Ablauf mit dem Mentor prüfen", Skill.STRATEGY, Skill.DISCIPLINE),
        later[5].copy(chapter = OriginChapter.RESPONSIBILITY),
        node("shift", later[5], OriginChapter.RESPONSIBILITY, "Doppelte Schicht",
            "Die Ablösung fehlt. Der nächste Dienst beginnt in wenigen Stunden.",
            "Den Plan neu aufteilen", "Selbst einspringen", Skill.LEADERSHIP, Skill.DISCIPLINE),
        node("report", later[5], OriginChapter.RESPONSIBILITY, "Eine Lücke im Bericht",
            "Ein Fehler deiner Gruppe ist unbemerkt geblieben. Eine Korrektur kostet Zeit.",
            "Die Akte neu erstellen", "Die Leitung persönlich informieren", Skill.ADMINISTRATION, Skill.DIPLOMACY),
        node("appeal", later[5], OriginChapter.TURN, "Einspruch",
            "Dein Bericht löst eine Anhörung aus. Ein Kollege macht dich verantwortlich.",
            "Die Daten vorlegen", "Um Vermittlung bitten", Skill.INTELLIGENCE, Skill.DIPLOMACY),
        node("offer", later[5], OriginChapter.TURN, "Das Angebot",
            "Während der Prüfung kannst du eine Aufgabe außerhalb der Gruppe übernehmen.",
            "Im Lagezentrum aushelfen", "Mit der Gruppe die Übergabe üben", Skill.STRATEGY, Skill.LEADERSHIP),
        node("promise", later[5], OriginChapter.TURN, "Vor dem Abschied",
            "Deine Vertrauensperson bittet um eine Zusage für die erste Dienstwoche.",
            "Ein Prüfprotokoll senden", "Ein Gespräch organisieren", Skill.DISCIPLINE, Skill.DIPLOMACY),
        later[6], later[7],
    ).map {
        if (it.chapter == OriginChapter.COMMISSION) it.copy(yearBby = 22, chronologicalAge = age)
        else it.copy(yearBby = 22 + age - it.chronologicalAge)
    }
}

private fun OriginDraft.choicesOfTrialFailed() = choices["v2.trial.${destination()}"] == "act"

internal fun OriginDraft.extraYears() = if (age == null && catalog == 2 && !track.isClone) practice.coerceIn(0, 4) else 0

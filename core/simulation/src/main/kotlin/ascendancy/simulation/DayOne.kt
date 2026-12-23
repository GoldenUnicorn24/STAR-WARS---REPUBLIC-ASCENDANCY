package ascendancy.simulation

import ascendancy.model.*
import ascendancy.model.assignment.Arrival

/**
 * What the first day of a campaign will really bring, told before it begins. The campaign is built once from the draft and read, nothing is described that would not happen.
 * Names stand in for what has not been typed yet, so that the preview does not have to be built anew for every letter.
 */
object DayOne {
    const val FIRST = "Ada"; const val LAST = "Muster"
    data class Scene(val time: String, val title: String, val text: String)
    /** [seen]: the pages on which the person can be found from the first hour. [next]: what can be done at once. */
    data class Preview(val place: String, val scenes: List<Scene>, val seen: List<String>, val next: List<String>) {
        fun named(name: String, own: String): Preview { val whole = name.trim().ifBlank { "Die Person" }; val first = whole.substringBefore(' ').let { if (name.isBlank()) whole else it }; val last = whole.substringAfterLast(' '); val me = own.trim().ifBlank { "Vorschau" }
            fun String.put() = replace("$FIRST $LAST", whole).replace(LAST, last).replace(FIRST, first).replace("Nova Vorschau", me).replace("Vorschau", me.substringAfterLast(' ')).replace("Nova", me.substringBefore(' '))
            return copy(scenes = scenes.map { it.copy(title = it.title.put(), text = it.text.put()) }, next = next.map { it.put() }) }
    }

    /** The part of a draft the preview depends on. Typing a name or choosing a picture does not change it. */
    fun key(draft: OriginDraft): OriginDraft = draft.copy(name = "Nova Vorschau", portrait = null, note = "", stepIndex = 0, page = SetupPage.IDENTITY, companion = draft.companion.copy(name = "$FIRST $LAST", portrait = null, fullBody = null, note = ""))

    /**
     * The ways to have met that fit the chosen role. The role, the rank and what both are to each other stay three separate things.
     * An assignment on the first day excludes meeting by chance later. Whoever trains, leads or holds somebody does not begin as their partner.
     */
    fun meetings(draft: OriginDraft): List<MeetingKind> { val role = CompanionRoles.of(draft); if (role == CompanionRole.NONE) return emptyList(); val base = key(draft); val now = Encounters.problems(base).toSet()
        val fitting = when (role) { CompanionRole.PADAWAN, CompanionRole.COMMANDER -> setOf(MeetingKind.BRIEFING, MeetingKind.PROFESSIONAL, MeetingKind.FRIENDS, MeetingKind.CHILDHOOD); CompanionRole.COLLEAGUE -> setOf(MeetingKind.BRIEFING, MeetingKind.PROFESSIONAL, MeetingKind.FRIENDS, MeetingKind.CHILDHOOD, MeetingKind.EXISTING)
            CompanionRole.FRIEND -> setOf(MeetingKind.FRIENDS, MeetingKind.CHILDHOOD, MeetingKind.PROFESSIONAL, MeetingKind.EXISTING); CompanionRole.INDEPENDENT -> setOf(MeetingKind.CHANCE, MeetingKind.SERVICE, MeetingKind.ACADEMY); CompanionRole.ENEMY -> setOf(MeetingKind.ENEMY); CompanionRole.CAPTIVE -> setOf(MeetingKind.CAPTIVE); else -> emptySet() }
        return MeetingKind.entries.filter { m -> val d = CompanionRoles.settle(base.copy(companion = base.companion.copy(meeting = m))); m == draft.companion.meeting || m in fitting && d.companion.meeting == m && CompanionRoles.of(d) == role && (Encounters.problems(d) - now).isEmpty() } }

    fun of(draft: OriginDraft): Preview? {
        val safe = key(draft).let { if (StartAge.problem(it) == null) it else it.copy(age = StartAge.suggested(it)) }
        if (Encounters.problems(safe).isNotEmpty()) return null
        val w = runCatching { OpeningScenario.create(safe.commander()) }.getOrNull() ?: return null
        val here = w.system(w.player.locationId).name; val p = w.peopleById[Encounters.companion]?.takeIf { safe.circle == CircleMode.PARTNER }
        if (p == null) { val job = DutyDesk.current(w); val known = ChatDesk.contacts(w).filter { !ChatDesk.viaDirectory(w, it.id) }.take(3)
            return Preview(here, listOfNotNull(Scene("Morgens", "Du trittst deinen Dienst an", "${w.player.duty.ifBlank { "Dein Platz" }} auf $here. Niemand wird dir zur Seite gestellt."), job?.let { Scene("Dann", "Ein erstes Angebot: ${it.title}", "Annehmen, ablehnen oder etwas anderes wählen. Es hat Zeit.") },
                if (known.isEmpty()) null else Scene("Unterwegs", "Bekannte Gesichter", "${known.joinToString { it.name }} ${if (known.size == 1) "kennt" else "kennen"} dich schon. Freundschaften entstehen aus dem, was ihr erlebt.")), listOf("Heute", "Kontakte"), listOf("Auftrag ansehen", "Jemandem schreiben"))
        }
        val place = w.system(p.locationId).name; val day = w.servicePlan.firstDay?.takeIf { it.personId == p.id }; val official = w.officialAssignments.firstOrNull { it.companionId == p.id }
        if (day != null && official != null) {
            val student = official.mentorshipId != null; val tasks = ServiceDesk.kinds(w, p.id).map { it.label }.take(3); val mentor = w.mentorRelationships.firstOrNull { it.studentId == p.id }
            return Preview(here, listOfNotNull(
                Scene("Zu Beginn", "Nachricht: ${official.assigningInstitution}", official.notes.orEmpty()),
                Scene("Danach", "${p.name} meldet sich bei dir", "„${Arrival.report(w, p, student)}“ Du entscheidest, wie du ${CharacterGrammar.fromGender(p.gender).let { if (it == CharacterGender.FEMALE) "sie" else "ihn" }} empfängst."),
                if (tasks.isEmpty()) null else Scene("Vormittags", if (student) "Die erste Lektion" else "Die erste gemeinsame Aufgabe", "Zur Wahl: ${tasks.joinToString()}. Der Termin steht danach in deinem Dienstplan."),
                mentor?.let { Scene("In den nächsten Wochen", "Der Ausbildungsplan", "${it.plan.joinToString { s -> s.focus.label }}. Am Ende steht eine Prüfung, die auch misslingen kann.") } ?: Scene("Abends", "Eure erste Bilanz", "Was gelungen ist und was nicht, steht bei euch beiden im Gedächtnis."),
            ), listOfNotNull("Heute", "Stab".takeIf { StaffDesk.staff(w).any { it.id == p.id } }, "Kontakte", "Personalakte", "Dienstplan", "Chronik"), listOf("$FIRST empfangen", if (student) "Lektion ansetzen" else "Dienst ansetzen", "Schreiben"))
        }
        val wish = w.wish?.takeIf { it.personId == p.id }; val held = w.custody.firstOrNull { it.open && it.personId == p.id }; val met = p.id !in w.unmet; val near = w.together(w.playerId, p.id)
        return when {
            held != null -> Preview(here, listOf(Scene("Zu Beginn", "Die Akte ${p.name}", "In Gewahrsam auf ${w.system(held.systemId).name}. Du bist zuständig und entscheidest über Gespräch, Verlegung, Austausch oder Freilassung."),
                Scene("Danach", "Ein erstes Gespräch", "Sachlich oder nicht, aber ohne Zwang. Private Nähe ist ausgeschlossen, solange jemand in Gewahrsam ist.")), listOf("Heute", "Vermisste und Gefangene", "Personalakte"), listOf("Fall ansehen", "Gespräch führen"))
            draft.companion.meeting == MeetingKind.ENEMY -> Preview(here, listOf(Scene("Zu Beginn", "Noch unbekannt", "${p.name} führt ein Schiff der Gegenseite. In deinen Kontakten steht dazu nichts."), Scene("Irgendwann", "Ein Gefecht, das ihr beide übersteht", "Erst danach wisst ihr voneinander. Wann das ist, entscheidet der Krieg.")), listOf("Später: Kontakte, Chronik"), listOf("Deinen Dienst beginnen"))
            wish != null -> Preview(here, listOf(Scene("Zu Beginn", "Keine Zuteilung", "Du führst noch keinen Verband. ${p.name} ist auf $place im Dienst, dein Wunsch ist vorgemerkt."), Scene("Sobald du ein Kommando hast", "Du kannst die Zuteilung anordnen", "Sie steht dann auf Heute unter Entscheidungen.")), listOf("Kontakte", "Personalakte").takeIf { met } ?: listOf("Später: Heute"), if (met) listOf("$FIRST schreiben") else listOf("Deinen Dienst beginnen"))
            !met -> Preview(here, listOf(Scene("Zu Beginn", "Ihr kennt euch noch nicht", "${p.name} lebt auf $place und geht den eigenen Weg."), Scene("Später", draft.companion.meeting.label, draft.companion.meeting.description + " Dann entscheidest du, ob du offen, kurz oder gar nicht antwortest.")), listOf("Später: Heute, Kontakte"), listOf("Deinen Dienst beginnen"))
            else -> Preview(here, listOf(Scene("Zu Beginn", if (near) "${p.name} ist in deiner Nähe" else "${p.name} ist auf $place", draft.companion.meeting.description),
                Scene("Am ersten Tag", if (near) "Zeit für ein Treffen" else "Eine Nachricht genügt", if (near) "Schreib oder lade ein. Ein Nein ist möglich, ein anderer Vorschlag auch." else "Ihr könnt schreiben und euch verabreden. Die Reise dorthin dauert, aber sie ist möglich."),
                Scene("Danach", "Alles Weitere ist offen", "Ihr führt eigene Leben. Kein Dienstverhältnis, keine Pflichten.")), listOf("Kontakte", "Privatleben", "Personalakte"), listOf("$FIRST schreiben", if (near) "Einladen" else "Hinreisen"))
        }
    }
}

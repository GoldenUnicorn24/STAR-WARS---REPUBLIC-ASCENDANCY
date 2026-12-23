package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Questions and remarks about the service itself: how a training goes, who could take a task, what comes first, what must not begin yet.
 * They are read before the general rules, because a single word such as "Reparatur" or "Auftrag" would otherwise be taken for an order.
 * Every answer is looked up in the campaign. Nothing here prepares an order, except the priority, which prepares the ordinary care of the ships.
 */
internal object DutyTalk {
    private val question = Regex("^ (?:und |aber |also |sag mal |sagen sie |weisst du |wissen sie |mal )*(?:wie|wann|wo|was|wer|wen|wem|warum|wieso|weshalb|welche[rsnm]?|bis wann|seit wann|woran|womit) ")
    private val yesNo = Regex("^ (?:und |aber |also )*(?:fuehlst|fuehlen|ist|sind|bist|hast|haben|hat|machst|machen|kommst|kommen|lernst|glaubst|denkst|meinst|laeuft|geht|gibt|kann|kannst|koennen|darf|soll|sollen|sollten|koennten|koennte|wuerden|wuerdest) ")
    private val request = Regex("^ (?:und |bitte |gut |ok |okay )*(?:kannst|koennen|koenntest|koennten|wuerdest|wuerden|[a-z]+(?:en|t|st)) (?:du|sie) ")
    /** With a question mark behind it only these ask for something to be done. "Halten Sie einen Angriff auf Umbara für klug?" wants an opinion. */
    private val favour = Regex("^ (?:und |bitte |gut |ok |okay )*(?:kannst|koennen|koenntest|koennten|wuerdest|wuerden) (?:du|sie) ")
    private val weighing = Regex("\\b(?:empfehlen|verantworten|einschaetzen|beurteilen|erklaeren|begruenden|sagen|vorstellen|nachvollziehen|ausschliessen|rechtfertigen|raten|abraten)\\b")
    private val training = Regex("\\b(?:ausbildung|training|trainings|lektion|lektionen|fortschritt|fortschritte|gelernt|lernst|pruefung|pruefungen|lehrzeit|uebungen)\\b")
    private val whoCan = Regex("\\b(?:wer|wen|wem)\\b.*\\b(?:zeit fuer|kapazitaet|hat luft|uebernehmen|uebernimmt|uebernaehme|fuehren|leiten|schicken|schickst|einsetzen|frei|verfuegbar|geeignet|einteilen|vorschlagen|schlagen|schlaegst|empfehlen|empfiehlst|eingeteilt|betrauen)\\b")
    private val whoNot = Regex("\\b(?:fragen|entscheidet|zustaendig|genehmigt)\\b")
    private val first = Regex("^ (?:nein |ja |gut |ok |okay |also |bitte )*(?:erst|erstmal|zuerst|zunaechst|vorrangig|als erstes|prioritaet hat|prioritaet haben|vorrang hat|vorrang haben) ")
    private val ahead = Regex("\\b(?:geht|gehen) vor $|\\b(?:hat|haben) (?:vorrang|prioritaet)\\b|\\bist jetzt (?:wichtiger|das wichtigste)\\b")
    private val wait = Regex("^ (?:bitte |nein |halt |stopp |ok |okay )*(?:warte|warten sie|wartet|abwarten|noch nicht|haltet|halten sie|halte)\\b.*\\b(?:noch|start|starten|abflug|aufbruch|befehl|angriff|einsatz|verlegung|abwarten)\\b")
    private val command = Regex("\\bohne (?:meine|meinen|ausdrueckliche|ausdruecklichen) (?:befehl|freigabe|zustimmung|genehmigung|ok|okay)\\b|\\b(?:verband|flotte|schiffe|schiff) (?:bleibt|bleiben)\\b|\\b(?:niemand|keiner) (?:startet|bricht auf|fliegt|greift an)\\b")
    private val deny = Regex("\\bnicht (?:starten|losfliegen|aufbrechen|ausfuehren|angreifen|ablegen|anfangen|beginnen)\\b")
    private val repair = Regex("\\b(?:reparatur|reparaturen|repariert|werft|dock|einsatzbereit|einsatzfaehig|startklar|instandsetzung|instandgesetzt)\\b")
    private val howLong = Regex("\\b(?:wie lang|wie lange|wann|bis wann|dauert|dauern|fertig)\\b")
    private val tasks = Regex("\\b(?:irgendein auftrag|ein auftrag|auftraege|auftraegen|stabsauftrag|stabsauftraege|laufende[nr]? (?:einsaetze|auftraege))\\b")
    private val last = Regex("\\b(?:letzte|letzten|letzter|unserer|unsere|der|die)\\b.*\\b(patrouille|geleitschutz|geleit|stellung|versorgungsflug|aufklaerung)\\b")
    private val judged = Regex("\\bmit (?:mir|meiner (?:arbeit|leistung)|meinem dienst|meinen leistungen) (?:so |sehr |eigentlich )?zufrieden\\b|\\bzufrieden mit (?:mir|meiner|meinem)\\b|\\bwie (?:siehst|sehen|bewertest|bewerten|beurteilst|beurteilen|findest|finden) (?:du|sie) meine (?:arbeit|leistung|leistungen|fuehrung)\\b|\\bwie (?:mache ich mich|schlage ich mich|beurteilst du mich|beurteilen sie mich)\\b")
    private val expected = Regex("\\b(?:auftrag|aufgabe|arbeit) fuer mich\\b|\\bwas (?:erwartest|erwarten|verlangst|verlangen|brauchst|brauchen)\\b.*\\bvon mir\\b")

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        val s = " " + Lexicon.tokens(text).joinToString(" ") + " "
        val plain = Intents.plain(text)
        fun has(rule: Regex) = rule.containsMatchIn(plain) || rule.containsMatchIn(s)
        val asks = '?' in text || question.containsMatchIn(s) || yesNo.containsMatchIn(s)
        val direct = chat.members.singleOrNull()?.takeIf { chat.kind == ChatKind.DIRECT }
        val entities by lazy { Intents.read(w, text, chat.topic) }
        // Whoever says "not" to an order that waits takes it back. It is never carried out by such a sentence.
        if (has(deny) && !asks) return Reading(Intent.NO)
        if (!asks && (has(command) || has(wait))) return entities.copy(intent = Intent.HOLD, theme = null, mission = null)
        if (Regex("\\bmelde mich (?:hiermit )?(?:zum dienst|zum rapport|wie befohlen)\\b").containsMatchIn(plain)) return Reading(Intent.EXPECT)
        if (asks && Regex("\\bwann (?:treffen|kommen|landen|erreichen|sind) wir\\b.*\\b(?:ein|an|da|dort|ziel)\\b").containsMatchIn(plain)) return entities.copy(intent = Intent.WHEN, theme = null, mission = null)
        if (has(judged)) return Reading(Intent.JUDGE)
        if (has(expected)) return Reading(Intent.EXPECT)
        if (has(training) && direct != null && asks && (question.containsMatchIn(s) || yesNo.containsMatchIn(s)) && !Regex("\\b(?:wir|uns)\\b").containsMatchIn(s)) return Reading(Intent.TRAINING)
        if (has(whoCan) && !has(whoNot)) return entities.copy(intent = Intent.WHO_CAN, theme = null, mission = null, person = null)
        if (!asks && (first.containsMatchIn(plain) || ahead.containsMatchIn(plain))) return entities.copy(intent = Intent.PRIORITY, theme = null, mission = null, about = matter(plain))
        if (asks && has(repair) && (has(howLong) || Regex("^ (?:und |aber )*(?:ist|sind|laeuft|laufen) ").containsMatchIn(s))) return entities.copy(intent = Intent.REPAIR_STATE, theme = null, mission = null)
        if (asks && has(tasks) && !has(whoCan)) return Reading(Intent.TASKS)
        if (asks && question.containsMatchIn(s)) last.find(plain)?.let { hit -> return entities.copy(intent = Intent.OUTCOME, theme = null, mission = when (hit.groupValues[1]) { "patrouille" -> MissionKind.PATROL; "geleitschutz", "geleit", "versorgungsflug" -> MissionKind.ESCORT; else -> MissionKind.DEFEND }) }
        return null
    }

    fun matter(s: String): Intent? = when {
        Regex("vorrat|vorraet|versorg|munition|torpedo|geschoss|treibstoff|nachschub|proviant").containsMatchIn(s) -> Intent.SUPPLY
        Regex("repar|huelle|schaeden|werft|instand").containsMatchIn(s) -> Intent.REPAIR
        Regex("besatzung|mannschaft|crew|personal").containsMatchIn(s) -> Intent.CREW
        else -> null
    }

    /** "Würden Sie bitte Naboo verteidigen?" is a polite order. */
    fun asksFor(words: String) = favour.containsMatchIn(words) && !weighing.containsMatchIn(words)

    /** A question that contains a word of an order is a question. "Wie", "wann" and "könnten wir" never prepare anything. */
    fun onlyAsks(text: String): Boolean {
        val s = " " + Lexicon.tokens(text).joinToString(" ") + " "
        // A question is a question. Only "können Sie …" and "würdest du …" ask for something to be done.
        if ('?' in text && (!favour.containsMatchIn(s) || weighing.containsMatchIn(s))) return true
        return question.containsMatchIn(s) || listOf(" koennten wir ", " wir koennten ", " koennen wir ", " sollten wir ", " sollen wir ", " duerfen wir ", " theoretisch ", " angenommen ", " was waere wenn ", " waere es ").any { it in s }
    }

    // ---- answers ---------------------------------------------------------------------------------------------------

    fun answer(w: WorldState, chat: Chat, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer? {
        val near = ChatDesk.familiar(w, p.id)
        fun you(a: String, b: String) = if (near) a else b
        val officers = StaffDesk.officers(w)
        val staff = ChatDesk.staff(w).any { it.id == p.id } || officers.any { it.id == p.id }
        return when (r.intent) {
            Intent.TRAINING -> training(w, p, ::you)
            Intent.WHO_CAN -> if (!staff) say("talk.notmine", emptyArray()) else whoCan(w, p, officers)
            Intent.PRIORITY -> priority(w, chat, p, r, staff, say)
            Intent.HOLD -> hold(w, chat, staff, ::you)
            Intent.REPAIR_STATE -> if (!staff) say("talk.notmine", emptyArray()) else repairs(w)
            Intent.TASKS -> if (!staff && ChatDesk.supervisors(w).none { it.id == p.id }) say("talk.notmine", emptyArray()) else tasks(w)
            Intent.JUDGE -> judge(w, p, near)
            Intent.EXPECT -> expect(w, p, ::you)
            Intent.OUTCOME -> r.mission?.let { task(w, p, it, staff, say) }
            else -> null
        }
    }

    private fun lessons(n: Int) = if (n == 1) "eine Lektion" else "$n Lektionen"

    private fun training(w: WorldState, p: Person, you: (String, String) -> String): ChatDesk.Answer {
        val bond = w.mentorRelationships.firstOrNull { it.studentId == p.id && it.status == MentorStatus.ACTIVE }
        if (bond == null) {
            val best = Skill.entries.maxByOrNull { p.skills[it] }
            return ChatDesk.Answer("Meine Ausbildung ist abgeschlossen. " + if (best != null) "Am sichersten bin ich in ${best.label}, der Rest ist Übung im Dienst." else "Was fehlt, lerne ich im Dienst.")
        }
        val path = PathDesk.of(w, p.id); val held = bond.plan.sumOf { it.completedSessions }
        val latest = w.mentoringLog.lastOrNull { it.studentId == p.id }
        val open = bond.plan.firstOrNull { !it.completed }
        val done = when { held == 0 -> "Bis jetzt hatten wir noch keine Lektion."; latest != null -> "${lessons(held).replaceFirstChar { it.uppercase() }} bisher, zuletzt ${latest.focus.label} am ${ChatDesk.date(latest.hour)}"; else -> "${lessons(held).replaceFirstChar { it.uppercase() }} bisher." }
        val next = when (path?.step) {
            PathStep.LESSONS -> (path.base + PathDesk.LESSONS - held).coerceAtLeast(1).let { "Bis zur praktischen Prüfung ${if (it == 1) "fehlt noch eine" else "fehlen noch $it Lektionen"}." }
            PathStep.TRIAL -> "Die Übungen sitzen. Was fehlt, ist die praktische Prüfung."
            PathStep.ASSESSMENT -> "Die Prüfung ist abgelegt, jetzt fehlt ${you("dein", "Ihr")} Urteil."
            PathStep.DONE -> "Dieser Abschnitt der Ausbildung ist abgeschlossen."
            else -> open?.let { "Offen ist noch ${it.focus.label}: ${it.completedSessions} von ${it.requiredSessions}." } ?: "Der Ausbildungsplan ist erfüllt."
        }
        val feeling = if (p.condition.stress >= 60) " Ehrlich gesagt bin ich gerade ziemlich müde." else ""
        return ChatDesk.Answer("$done $next$feeling")
    }

    private fun whoCan(w: WorldState, p: Person, officers: List<Person>): ChatDesk.Answer {
        val (free, bound) = officers.filter { it.id !in w.captivity }.partition { StaffDesk.duty(w, it.id).free }
        fun able(x: Person) = x.skills[Skill.TACTICS] + x.skills[Skill.LEADERSHIP] - x.condition.stress / 2
        val best = free.maxWithOrNull(compareBy({ able(it) }, { it.id.value }))
        val others = bound.firstOrNull()?.let { " ${it.name} ist gebunden: ${StaffDesk.duty(w, it.id).text}." }.orEmpty()
        if (best == null) return ChatDesk.Answer(if (officers.isEmpty()) "Im Stab hat zurzeit niemand ein eigenes Mandat. Du müsstest selbst führen oder jemanden einsetzen.".formal(w, p) else "Im Moment ist niemand frei.$others")
        val self = best.id == p.id
        val second = free.filter { it.id != best.id }.maxByOrNull(::able)?.let { " Als Vertretung wäre ${if (it.id == p.id) "ich" else it.name} frei." }.orEmpty()
        return ChatDesk.Answer((if (self) "Ich bin frei und kann das übernehmen." else "${best.name} ist frei und dafür am besten geeignet.") + (if (best.condition.stress >= 55) " Die Belastung ist allerdings hoch." else "") + second + others)
    }

    /** Sentences that are written for friends, in the form for everybody else. */
    private fun String.formal(w: WorldState, p: Person) = if (ChatDesk.familiar(w, p.id)) this else replace("Du müsstest", "Sie müssten")

    private fun priority(w: WorldState, chat: Chat, p: Person, r: Reading, staff: Boolean, say: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer {
        if (!staff) return say("ack", emptyArray())
        val open = chat.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN && it.proposal?.kind == ProposalKind.TASK }
        // "Supplies first" about a task that waits for a decision changes exactly that task.
        if (r.about == Intent.SUPPLY && open != null) return ChatDesk.Answer("Verstanden. Ich ändere den Vorschlag: erst Vorräte sichern, dann Aufbruch. Er wartet auf die Bestätigung.") .copy(change = { x -> ChatDesk.amend(x, chat.id, open.id) { it.copy(approach = StaffApproach.SUPPLIED) } })
        val about = r.about ?: return ChatDesk.Answer("Verstanden, das kommt zuerst. Sag mir, wenn daraus ein Befehl werden soll.".let { if (ChatDesk.familiar(w, p.id)) it else it.replace("Sag mir", "Sagen Sie mir") })
        val what = when (about) { Intent.SUPPLY -> "Die Vorräte"; Intent.REPAIR -> "Die Reparaturen"; else -> "Die Besatzung" }
        val prepared = ChatDesk.order(w, p, r.copy(intent = about, about = null), say)
        return if (prepared.proposal != null) ChatDesk.Answer("$what zuerst, verstanden. ${prepared.text}", prepared.proposal, prepared.cause, prepared.change)
        else ChatDesk.Answer("$what zuerst, verstanden. ${care(w, about)}")
    }

    private fun own(w: WorldState) = w.fleets.filter { w.attended(it) }.flatMap { w.shipsByFleet[it.id].orEmpty() }
    private fun care(w: WorldState, about: Intent): String = own(w).let { ships -> when {
        ships.isEmpty() -> "Zurzeit untersteht uns kein Schiff."
        about == Intent.SUPPLY -> ships.minBy { it.stock }.let { "Im Moment besteht kein Bedarf, der niedrigste Vorrat liegt bei ${it.stock} Prozent." }
        about == Intent.REPAIR -> ships.minBy { it.condition }.let { "Ein Werftauftrag ist gerade nicht nötig oder läuft schon, niedrigste Hülle ${it.condition} Prozent." }
        else -> "Alle Dienstposten an Bord sind besetzt."
    } }

    /** Nothing starts without a confirmation. What already runs is named, so that nobody relies on a wrong silence. */
    private fun hold(w: WorldState, chat: Chat, staff: Boolean, you: (String, String) -> String): ChatDesk.Answer {
        val waiting = chat.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN && it.proposal?.kind !in setOf(ProposalKind.MEETING, ProposalKind.SERVICE) }?.proposal
        val planned = w.scheduledHoloMissions.minByOrNull { it.hour }
        val leaving = w.staffTasks.firstOrNull { it.phase == StaffPhase.PREPARING }
        val main = when {
            waiting != null -> "Ich warte. „${waiting.label}“ bleibt vorbereitet und beginnt erst mit ${you("deiner", "Ihrer")} Bestätigung."
            staff -> "Verstanden. Ohne ${you("deinen", "Ihren")} Befehl bricht kein Verband auf."
            else -> "Gut, dann warten wir."
        }
        val runs = when {
            planned != null -> " Achtung: Für ${ChatDesk.moment(w, planned.hour)} ist ein Einsatz nach ${w.system(planned.systemId).name} vorgemerkt. Der muss eigens gestrichen werden."
            leaving != null && staff -> " In Vorbereitung ist schon: ${leaving.kind.label} ${w.system(leaving.targetId).name}. Das lässt sich im Stabsauftrag abbrechen."
            else -> ""
        }
        return ChatDesk.Answer(main + runs)
    }

    private fun repairs(w: WorldState): ChatDesk.Answer {
        val ships = own(w)
        if (ships.isEmpty()) return ChatDesk.Answer("Zurzeit untersteht uns kein Schiff.")
        val running = w.orders.filter { o -> o.status == OrderStatus.ACTIVE && ships.any { it.id == o.repairOf } }
        val hurt = ships.filter { it.condition < 85 && running.none { o -> o.repairOf == it.id } }
        val away = w.fleets.filter { w.attended(it) }.mapNotNull { it.voyage }.minByOrNull { it.arrivalHour }
        val first = when {
            running.isNotEmpty() -> running.maxBy { it.readyHour }.let { o -> "${if (running.size == 1) "${ships.first { it.id == o.repairOf }.name} ist" else "${running.size} Schiffe sind"} in der Werft, fertig ${ChatDesk.moment(w, o.readyHour)}." }
            hurt.isNotEmpty() -> hurt.minBy { it.condition }.let { "Eine Reparatur läuft nicht. ${it.name} hätte sie nötig, Hülle ${it.condition} Prozent." }
            else -> "Alle ${ships.size} Schiffe sind einsatzbereit, eine Reparatur steht nicht an."
        }
        val more = if (running.isNotEmpty() && hurt.isNotEmpty()) " ${hurt.size} weitere ${if (hurt.size == 1) "Schiff wartet" else "Schiffe warten"} noch auf einen Platz." else away?.let { " Der Verband trifft ${ChatDesk.moment(w, it.arrivalHour)} ein." }.orEmpty()
        return ChatDesk.Answer(first + more)
    }

    private fun tasks(w: WorldState): ChatDesk.Answer {
        val lines = w.staffTasks.filter { it.open }.map { t -> "${t.kind.label} ${w.system(t.targetId).name}, ${t.phase.label}" + if (t.question != null) ", wartet auf eine Entscheidung" else "" } +
            w.jointOperations.filter { it.open && it.commanderId == w.playerId }.map { "${it.name}, ${it.phase.label}" } +
            listOfNotNull(w.service.active?.takeUnless { it.phase.terminal }?.let { "Dienstauftrag „${it.title}“" })
        if (lines.isEmpty()) return ChatDesk.Answer("Zurzeit läuft kein Auftrag. " + (w.staffTasks.lastOrNull { it.report != null }?.let { "Zuletzt: ${it.kind.label} ${w.system(it.targetId).name}, ${it.report!!.outcome.label.lowercase()}." } ?: "Die Verbände warten."))
        return ChatDesk.Answer((if (lines.size == 1) "Ein Auftrag läuft: " else "${lines.size} Aufträge laufen: ") + lines.take(3).joinToString("; ") + ".").copy(cause = w.staffTasks.firstOrNull { it.open }?.id)
    }

    private fun judge(w: WorldState, p: Person, near: Boolean): ChatDesk.Answer {
        val m = w.membershipsByPerson[w.playerId].orEmpty().maxByOrNull { w.ranksById[it.rankId]?.level ?: 0 }
        if (ChatDesk.supervisors(w).none { it.id == p.id } || m == null) return ChatDesk.Answer(if (near) "Mit deinem Dienst kann ich nichts vergleichen. Mit dir bin ich es." else "Ich arbeite gern unter Ihrer Leistung und Führung, wenn Sie das meinen.".replace("Leistung und ", ""))
        val last = w.service.last.takeIf { it.isNotBlank() }
        val view = when { m.assessment >= 70 -> "Ihre Beurteilung ist sehr gut, ${m.assessment} von 100."; m.assessment >= 45 -> "Ihre Beurteilung liegt bei ${m.assessment} von 100. Solide, mit Luft nach oben."; else -> "Ihre Beurteilung steht bei ${m.assessment} von 100. Das muss besser werden." }
        return ChatDesk.Answer((view + (last?.let { " Zuletzt: ${it.trimEnd('.')}." } ?: " Einen abgeschlossenen Dienstauftrag habe ich noch nicht gesehen.")).let { if (near) it.replace("Ihre Beurteilung", "Deine Beurteilung") else it })
    }

    private fun expect(w: WorldState, p: Person, you: (String, String) -> String): ChatDesk.Answer {
        if (ChatDesk.supervisors(w).none { it.id == p.id }) return ChatDesk.Answer(if (ChatDesk.staff(w).any { it.id == p.id }) "Klare Aufträge und ein offenes Wort, wenn etwas schiefgeht." else you("Dass du ehrlich zu mir bist. Und dass du auf dich achtest.", "Offenheit. Mehr erwarte ich nicht."))
        val job = w.service.active?.takeUnless { it.phase.terminal }
        val low = own(w).filter { it.stock < 50 || it.condition < 60 }
        return ChatDesk.Answer(when {
            job != null -> "Dass „${job.title}“ sauber zu Ende gebracht wird. Alles andere hat Zeit."
            low.isNotEmpty() -> "Einsatzbereite Verbände. ${low.first().name} ist es im Moment nicht."
            DutyDesk.current(w) != null -> "In der Dienststelle liegt ein Auftrag bereit. Den erwarte ich als Nächstes."
            else -> "Verlässliche Berichte und Verbände, auf die im Ernstfall Verlass ist. Einen offenen Auftrag gibt es gerade nicht."
        })
    }

    /** The last real task of this kind, whether the staff led it or the fleet was sent directly. */
    private fun task(w: WorldState, p: Person, mission: MissionKind, staff: Boolean, say: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer? {
        if (!staff) return say("talk.notmine", emptyArray())
        val name = StaffTaskKind.entries.firstOrNull { it.mission == mission }?.label ?: mission.label
        val t = w.staffTasks.lastOrNull { it.kind.mission == mission }
        if (t != null) {
            val place = w.system(t.targetId).name; val report = t.report
            val who = if (t.leaderId == p.id) "Die habe ich geführt. " else ""
            return ChatDesk.Answer(if (report == null) "$name $place läuft noch: ${t.phase.label}." else "$name $place, ${ChatDesk.date(t.endHour ?: t.phaseHour)} ${who}${report.outcome.label}. ${report.cause}." + if (report.shipsLost > 0) " Verluste: ${report.shipsLost}." else " Alle ${report.shipsBefore} Schiffe sind zurück.").copy(cause = t.id)
        }
        val direct = w.missions.lastOrNull { it.kind == mission && w.fleetsById[it.fleetId]?.let(w::attended) == true } ?: return ChatDesk.Answer("$name: Dazu steht bisher nichts in unseren Akten. Auf Wunsch wird das geplant.")
        return ChatDesk.Answer("$name ${w.system(direct.targetSystemId).name}: ${direct.status.label}.")
    }
}

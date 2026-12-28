package ascendancy.simulation

import ascendancy.model.*

/**
 * What the player can do now, in one place. Everything is read from the campaign the moment it is asked: no task of its own, nothing stored, nothing carried out.
 * The first step leads the page, at most three others stand beside it. The same campaign gives the same answer, and [holds] asks again before anybody follows one.
 */
object PlayerJourney {
    /** The order in which things count. */
    enum class Level { CRISIS, ARRIVAL, MISSION, DECISION, DATE, OFFER, IDEA, REST }
    /** Where a step leads. The page behind it is a matter of the app. */
    enum class Place { BATTLE, GROUND_OP, MATTER, AFFAIR, TALE, COUNCIL, TREATY, MOTION, CHAT, STAFF_TASK, OPERATION, PERSON, FLEET, YARD, CHAIN, SEQUENCE }
    data class Way(val place: Place, val id: EntityId? = null)
    /** [why] says in plain words what is going on and what follows. [skip] is the hour the clock goes to, [offer] a proposal of the day that can be entered at once. */
    data class Step(val key: String, val level: Level, val kicker: String, val title: String, val why: String, val button: String, val way: Way? = null, val matter: Agenda.Matter? = null,
        val skip: Long? = null, val cost: String? = null, val offer: DayBoard.Offer? = null, val person: EntityId? = null, val place: EntityId? = null, val due: Long? = null)
    /** [more] counts what waits besides the steps that are shown. */
    data class Journey(val now: Step, val also: List<Step>, val more: Int)

    const val ALSO = 3
    const val ARRIVED = "arrival"

    /** The last answer. The clock asks for it beside the interface, so the page that shows the same world has it at once. */
    @Volatile private var last: Pair<java.lang.ref.WeakReference<WorldState>, Journey>? = null

    fun of(w: WorldState): Journey { last?.let { (world, answer) -> if (world.get() === w) return answer }
        return read(w).also { last = java.lang.ref.WeakReference(w) to it } }

    private fun read(w: WorldState): Journey {
        val all = steps(w); val now = all.first()
        // A step that says the same as the first one in other words is left out.
        val rest = all.drop(1).filter { it.level != Level.REST && (it.level != Level.DATE || it.matter == Agenda.Matter.DUTY) && (now.offer == null || it.offer?.key != now.offer.key) }
        // On a journey there is time for everything else. In a fight and in custody there is not.
        val quiet = now.level == Level.CRISIS && now.key != "journey" || now.level == Level.ARRIVAL
        val shown = if (quiet) emptyList() else { val waiting = rest.filter { it.level != Level.IDEA }
            // The assignment never drops out of sight, however many others want something.
            val urgent = (waiting.filter { it.matter == Agenda.Matter.DUTY || it.matter == Agenda.Matter.OFFER }.take(1) + waiting).distinct().take(2).sortedBy(waiting::indexOf); urgent + rest.filter { it.level == Level.IDEA }.take(ALSO - urgent.size) }
        return Journey(now, shown, if (quiet) 0 else rest.count { it.level != Level.IDEA } - shown.count { it.level != Level.IDEA })
    }

    /** The same step, read once more from the present state. Null if it no longer applies. */
    fun holds(w: WorldState, step: Step): Step? = steps(w).find { it.key == step.key }

    private fun steps(w: WorldState): List<Step> = (crises(w) + arrival(w) + listOfNotNull(mission(w), operation(w)) + decisions(w) + listOfNotNull(date(w)) + listOfNotNull(offer(w)) + ideas(w) + rest(w)).distinctBy { it.key }

    // ---- what cannot wait ----------------------------------------------------------------------------------------------

    private fun crises(w: WorldState): List<Step> = buildList {
        w.tactical?.let { s -> val place = w.system(s.systemId).name
            add(Step("battle", Level.CRISIS, "GEFECHT · ANGEHALTEN", "Gefecht über $place", "Alles steht still, bis das Gefecht entschieden ist. Führe deine Schiffe weiter oder gib den Befehl an den Stab ab.", "Einsatz fortsetzen", Way(Place.BATTLE, s.battleId), Agenda.Matter.BATTLE, place = s.systemId)) }
        if (w.tactical == null) w.fleets.filter { w.attended(it) }.firstNotNullOfOrNull { f -> w.activeBattleForFleet(f.id)?.let { f to it } }?.let { (f, b) -> val place = w.system(b.systemId).name
            add(Step("contact.${b.id.value}", Level.CRISIS, "FEINDKONTAKT", "${f.name} über $place", "Dein Verband steht im Gefecht. Bist du an Bord, führst du selbst. Sonst entscheidet der Stab, sobald die Zeit läuft.", "Zum Gefecht", Way(Place.BATTLE, b.id), place = b.systemId)) }
        Agenda.ground(w)?.let { op -> val place = w.system(op.systemId).name
            add(Step("ground", Level.CRISIS, if (w.ground != null) "BODENGEFECHT · ANGEHALTEN" else "ANGRIFF AUF DEINE TRUPPEN", "${op.goal.label} · $place",
                if (w.ground != null) "Alles steht still, bis das Gefecht entschieden ist." else "Deine Truppen werden angegriffen. Führe selbst, wenn du vor Ort bist, oder überlass es den Offizieren.", if (w.ground != null) "Einsatz fortsetzen" else "Lage ansehen", Way(Place.GROUND_OP, op.id), Agenda.Matter.GROUND, place = op.systemId)) }
        if (w.playerId in w.captivity) add(Step("captivity", Level.CRISIS, "GEFANGEN", "In Gefangenschaft", "Du bist nicht frei. Hier steht, was du trotzdem tun kannst.", "Lage ansehen", Way(Place.MATTER, EntityId("CAPTIVITY")), Agenda.Matter.CAPTIVITY))
        w.journeys.find { it.personId == w.playerId && w.travelling(w.playerId) }?.let { j -> val place = w.system(j.legs.last()).name
            add(Step("journey", Level.CRISIS, "UNTERWEGS", "Nach $place", "Du reist nach $place. Bis zur Ankunft kannst du schreiben und planen, vor Ort geht es weiter.", "Weiterreisen", Way(Place.MATTER, EntityId("JOURNEY")), Agenda.Matter.JOURNEY, skip = j.arrivalHour, place = j.legs.last())) }
    }

    // ---- the first hours -----------------------------------------------------------------------------------------------

    private fun arrival(w: WorldState): List<Step> = buildList {
        val day = w.servicePlan.firstDay
        if (day != null && day.step != FirstDayStep.CLOSED && day.personId in w.peopleById && w.playerId !in w.captivity) {
            val p = w.peopleById.getValue(day.personId); val name = p.name.substringBefore(' '); val date = w.servicePlan.dates.find { it.id == day.dateId }; val pupil = w.officialAssignments.any { it.companionId == p.id && it.mentorshipId != null }
            val (title, why) = when (day.step) {
                FirstDayStep.NOTICE -> (if (pupil) "Dein Padawan ist da" else "${p.name} meldet sich") to "${intro(w)} " + (if (pupil) "$name wurde dir zur Ausbildung anvertraut." else w.officialAssignments.lastOrNull { it.companionId == p.id }?.let { a -> if (a.superiorId == w.playerId) "$name ist dir ab heute offiziell unterstellt." else "$name dient ab heute mit dir in derselben Einheit." } ?: "$name ist ab heute an deiner Seite.")
                FirstDayStep.GREETING -> "$name stellt sich vor" to "Wie du jetzt antwortest, merkt sich $name."
                FirstDayStep.PLANNING -> "Womit beginnt ihr?" to "Such euch die erste gemeinsame Aufgabe aus. Alle drei sind richtig."
                FirstDayStep.SERVICE -> "Euer erster Dienst" to "${date?.kind?.label ?: "Der Dienst"} mit $name ist eingetragen. Tritt ihn an, dann läuft die Zeit bis zu seinem Ende."
                else -> "Euer erster Dienst ist geschafft" to "Hier steht, was daraus geworden ist. Danach wartet deine nächste Aufgabe."
            }
            add(Step("first_day.${day.step.name}", Level.ARRIVAL, "ERSTER TAG · ${listOf(FirstDayStep.NOTICE, FirstDayStep.GREETING, FirstDayStep.PLANNING, FirstDayStep.SERVICE, FirstDayStep.REVIEW).indexOf(day.step) + 1} VON 5", title, why, "Weiter", Way(Place.MATTER, EntityId("FIRST_DAY")), Agenda.Matter.FIRST_DAY, person = p.id, place = p.locationId))
        } else if (day == null && w.service.guide.mode == GuideMode.ON && ARRIVED !in w.service.guide.seen && w.hour < GalacticCalendar.DAY && w.playerId !in w.captivity) {
            val boss = DutyDesk.current(w)?.issuer?.let { w.peopleById[it] }?.takeIf { it.id != w.playerId } ?: ChatDesk.supervisors(w).firstOrNull(); val place = w.system(w.player.locationId).name
            add(Step(ARRIVED, Level.ARRIVAL, "DEIN ERSTER TAG", "Ankunft auf $place", "${intro(w)} ${area(w)}" + (boss?.let { " ${it.name} hat eine erste Aufgabe für dich." } ?: "") + " Die Zeit steht still, bis du sie laufen lässt.", "Zum Briefing", person = boss?.id, place = w.player.locationId))
        }
    }

    /** Posts that are named after the place and not after the person. */
    private val places = setOf("Kommando", "Leitung", "Führung", "Stab")
    private fun rank(w: WorldState) = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { w.ranksById[it.rankId] }.maxByOrNull { it.level }?.name
    /** The office in words that also mean something to somebody who has never played. */
    fun seat(w: WorldState): String = w.responsibilities(w.playerId).firstOrNull { it.military }?.post?.name?.substringBefore(" · ")?.takeIf { it.isNotBlank() && it !in places } ?: rank(w).takeIf { w.responsibilities(w.playerId).any { r -> r.military } } ?: w.player.duty.substringBefore(" · ").ifBlank { "neu im Dienst" }
    /** An office is what somebody is, a place of work is what somebody does. */
    private fun intro(w: WorldState) = if (w.responsibilities(w.playerId).any { it.military }) "Du bist ${seat(w)} auf ${w.system(w.player.locationId).name}." else "Dein Dienst: ${seat(w)}, ${w.system(w.player.locationId).name}."
    fun area(w: WorldState): String {
        val fleets = w.fleets.filter { w.canCommand(w.playerId, it) && w.attended(it) }; val troops = w.groundFormations.filter { w.canCommandGround(w.playerId, it) && w.autonomous(it.organizationId) == null }; val ships = fleets.sumOf { w.shipsByFleet[it.id].orEmpty().size }
        return when {
            fleets.isNotEmpty() -> "Dir unterstehen $ships ${if (ships == 1) "Schiff" else "Schiffe"}" + (if (troops.isNotEmpty()) " und Bodentruppen." else ".")
            troops.isNotEmpty() -> "Du führst ${troops.first().name}."
            w.player.originTrack == OriginTrack.JEDI.label -> "Du lernst, übst und dienst dem Orden."
            w.council.seat != null && w.council.seat != CouncilSeat.NONE -> "Du sprichst für andere und stimmst mit ab."
            else -> "Du hast kein Kommando, aber Kollegen, Aufträge und Aussicht auf mehr."
        }
    }

    // ---- the assignment ------------------------------------------------------------------------------------------------

    /** True while there is nothing to do for the assignment but let the clock run. */
    fun waits(w: WorldState, d: Duty): Boolean {
        val fleet = d.fleet?.let { w.fleetsById[it] }; val step = d.step
        return when {
            d.phase.terminal || d.phase == DutyPhase.OFFER -> false
            d.steps.isEmpty() -> d.phase != DutyPhase.ASSIGNED
            w.travelling(w.playerId) || fleet?.voyage != null || d.ready != null || d.unit?.let { w.activeGroundOpFor(it) } != null -> true
            step?.kind == StepKind.HOLD -> true
            step?.kind == StepKind.READY -> DutyNeeds.of(w, d).isEmpty()
            step?.kind == StepKind.PRODUCE -> w.orders.any { it.repairOf == null && w.yardsById[it.shipyardId]?.let { y -> w.canCommission(w.playerId, y) } == true }
            else -> false
        }
    }

    private fun mission(w: WorldState): Step? {
        val d = DutyDesk.current(w)?.takeIf { it.phase != DutyPhase.OFFER } ?: return null
        val kicker = if (d.phase.terminal) "AUFTRAG · ABSCHLUSS" else if (d.steps.isEmpty()) "DEIN AUFTRAG" else "DEIN AUFTRAG · SCHRITT ${d.done + 1} VON ${d.steps.size}"
        if (waits(w, d)) return null
        return Step("duty.${d.serial}", Level.MISSION, kicker, d.title, PlainWords.now(w, d), "Zum Auftrag", Way(Place.MATTER, EntityId("DUTY")), Agenda.Matter.DUTY, place = d.system, due = d.deadline)
    }

    /** An own operation that cannot go on without an order. Waiting and flying need nobody. */
    private fun operation(w: WorldState): Step? = w.jointOperations.filter { it.open && it.question == null && it.commanderId == w.playerId }.firstNotNullOfOrNull { o -> OperationDesk.next(w, o).takeIf { it.orders.isNotEmpty() && it.obstacle == null }?.let { s ->
        Step("proceed.${o.id.value}.${s.kind.name}", Level.MISSION, "OPERATION · NÄCHSTER SCHRITT", o.name, s.text, "Zur Operation", Way(Place.OPERATION, o.id), place = o.target) } }

    private fun offer(w: WorldState): Step? = DutyDesk.current(w)?.takeIf { it.phase == DutyPhase.OFFER }?.let { d ->
        Step("offer.${d.serial}", Level.OFFER, if (d.required) "BEFEHL" else "NEUER AUFTRAG", d.title, PlainWords.offer(w, d), "Ansehen", Way(Place.MATTER, EntityId("OFFER")), Agenda.Matter.OFFER, place = d.system) }

    // ---- decisions of others that wait for a word -----------------------------------------------------------------------

    private fun decisions(w: WorldState): List<Step> = buildList {
        fun left(until: Long) = "noch ${ServiceWords.hours(until - w.hour)}"
        EncounterDesk.open(w)?.let { e -> val place = w.systemsById[e.systemId]?.name.orEmpty(); add(Step("encounter.${e.id.value}", Level.DECISION, "BEGEGNUNG", "Jemand spricht dich an", "Auf $place kommt jemand auf dich zu. Wie du reagierst, entscheidest du.", "Ansehen", Way(Place.MATTER, EntityId("ENCOUNTER")), Agenda.Matter.ENCOUNTER, place = e.systemId)) }
        AffairDesk.waiting(w)?.let { a -> val p = w.peopleById[a.personId]; add(Step("affair.${a.id.value}", Level.DECISION, if (a.kind.personal) "PERSÖNLICH" else "ANLIEGEN", a.kind.label, if (a.step == AffairStep.REVIEW) "${p?.name}: ${a.result}." else "${p?.name} braucht deine Entscheidung, ${left(a.untilHour).removeSuffix(".")}. ${a.reason}", if (a.step == AffairStep.REVIEW) "Gespräch führen" else "Entscheiden", Way(Place.AFFAIR, a.id), Agenda.Matter.AFFAIR, person = a.personId, due = a.untilHour)) }
        w.chats.filter { it.kind == ChatKind.DIRECT && !it.archived }.forEach { c -> val m = c.messages.lastOrNull { it.proposal != null } ?: return@forEach; val p = m.proposal!!; val from = w.peopleById[m.author] ?: return@forEach
            if (m.author != w.playerId && p.state == ProposalState.OPEN && w.hour - m.hour < 48 && (p.hour ?: (w.hour + 1)) > w.hour) add(Step("answer.${m.id}.${c.id.value}", Level.DECISION, "ANTWORT NÖTIG", "${from.name} hat geantwortet", "„${m.text.take(110)}${if (m.text.length > 110) "…" else ""}“", "Antwort ansehen", Way(Place.CHAT, c.id), person = from.id, due = p.hour)) }
        w.staffTasks.filter { it.question != null || it.phase == StaffPhase.DEBRIEF }.forEach { t -> add(Step("staff.${t.id.value}", Level.DECISION, "DEIN STAB", "${t.kind.label} ${w.system(t.targetId).name}", t.question?.text ?: "${w.peopleById[t.leaderId]?.name} ist zurück und möchte berichten.", if (t.question != null) "Entscheiden" else "Bericht anhören", Way(Place.STAFF_TASK, t.id), person = t.leaderId, place = t.targetId)) }
        w.jointOperations.filter { it.open && it.question != null && it.commanderId == w.playerId }.forEach { o -> add(Step("operation.${o.id.value}", Level.DECISION, "OPERATION", o.name, o.question.orEmpty(), "Entscheiden", Way(Place.OPERATION, o.id))) }
        w.legacy.sequences.filter { it.state == SequenceState.HALTED }.forEach { s -> add(Step("sequence.${s.id.value}.${s.index}", Level.DECISION, "EINSATZFOLGE", s.name, s.reason, "Entscheiden", Way(Place.SEQUENCE, s.id), place = s.stage?.target)) }
        RegionDesk.current(w)?.takeIf { it.asks }?.let { c -> add(Step("chain.${c.id.value}.${c.stage}", Level.DECISION, "${c.kind.label.uppercase()} · ${left(c.untilHour).uppercase()}", if (c.accepted) RegionDesk.stageTitle(w, c) else RegionDesk.title(w, c), if (c.accepted) RegionDesk.stageText(w, c) else RegionDesk.lead(w, c), "Ansehen", Way(Place.CHAIN, c.id), person = c.contactId, place = c.placeId, due = c.untilHour)) }
        TaleDesk.waiting(w)?.let { t -> val page = TaleDesk.page(w, t); add(Step("tale.${t.id.value}", Level.DECISION, t.kind.group.label.uppercase(), page.title, page.text, "Entscheiden", Way(Place.TALE, t.id), Agenda.Matter.TALE, person = t.personId.takeIf { it != w.playerId }, place = t.placeId, due = t.untilHour)) }
        CouncilDesk.waiting(w)?.let { (call, about) -> add(when (call) {
            CouncilDesk.Call.SEAT -> Step("council.seat", Level.DECISION, "AUSSCHUSS", "Berufung: ${w.council.offer?.label}", w.council.offer?.text.orEmpty(), "Berufung ansehen", Way(Place.COUNCIL), Agenda.Matter.COUNCIL)
            CouncilDesk.Call.COUNTER -> Step("council.counter.${about?.value}", Level.DECISION, "VERHANDLUNG", "Gegenangebot", "Die andere Seite will mehr. Nimm an, verhandle weiter oder brich ab.", "Antwort ansehen", Way(Place.TREATY, about), Agenda.Matter.COUNCIL)
            CouncilDesk.Call.BALLOT -> Step("council.ballot.${about?.value}", Level.DECISION, "AUSSCHUSS", "Abstimmung", w.council.motions.find { it.id == about }?.let { "${it.kind.label} für ${w.system(it.placeId).name}. Deine Stimme fehlt noch." }.orEmpty(), "Stimme abgeben", Way(Place.MOTION, about), Agenda.Matter.COUNCIL) }) }
        CommissionBoard.offer(w)?.takeIf { it.reason == null }?.let { c -> add(Step("commission.${c.post.id.value}", Level.DECISION, "ANGEBOT", c.post.name, "Man bietet dir ein militärisches Amt an. Du kannst annehmen oder ablehnen.", "Ansehen", Way(Place.MATTER, EntityId("COMMISSION")), Agenda.Matter.COMMISSION)) }
    }

    // ---- what is already agreed ----------------------------------------------------------------------------------------

    private fun date(w: WorldState): Step? {
        if (w.tactical != null || w.ground != null || w.playerId in w.captivity || w.travelling(w.playerId)) return null
        val duty = DutyDesk.current(w)?.takeIf { it.phase != DutyPhase.OFFER && waits(w, it) }; val service = w.servicePlan.open.filter { it.end > w.hour }.minByOrNull { it.hour }; val meeting = w.rendezvous.filter { it.hour > w.hour }.minByOrNull { it.hour }
        if (duty == null && service == null && meeting == null) return null
        val next = TimeTargets.next(w) ?: return null
        if (duty != null && listOfNotNull(service?.hour, meeting?.hour).none { it < (next.hour) }) return Step("duty.${duty.serial}", Level.DATE, "DEIN AUFTRAG · LÄUFT", duty.title, PlainWords.waiting(w, duty), next.label, Way(Place.MATTER, EntityId("DUTY")), Agenda.Matter.DUTY, skip = next.hour, place = duty.system, due = duty.deadline)
        if (service != null && (meeting == null || service.hour <= meeting.hour)) { val p = w.peopleById[service.personId]; val running = w.hour >= service.hour
            return Step("date.${service.id.value}", Level.DATE, if (running) "LÄUFT GERADE" else "ALS NÄCHSTES", service.kind.label + (p?.let { " mit ${it.name.substringBefore(' ')}" } ?: ""), if (running) "Ihr seid mittendrin. Lass die Zeit bis zum Ende laufen." else "${ChatDesk.moment(w, service.hour).replaceFirstChar(Char::uppercase)} beginnt euer Dienst. Er dauert ${ServiceWords.hours(service.end - service.hour)}. Danach siehst du das Ergebnis.",
                if (running) "Dienst beenden" else "Dienst antreten", skip = service.end, person = service.personId, place = service.systemId) }
        return meeting?.let { m -> val p = w.peopleById[m.personId]; Step("meeting.${m.id.value}", Level.DATE, "ALS NÄCHSTES", "${m.what.replaceFirstChar(Char::uppercase)} mit ${p?.name?.substringBefore(' ')}", "${ChatDesk.moment(w, m.hour).replaceFirstChar(Char::uppercase)} seid ihr verabredet, auf ${w.system(m.systemId).name}.", "Bis zur Verabredung", skip = m.hour, person = m.personId, place = m.systemId) }
    }

    // ---- what the day offers -------------------------------------------------------------------------------------------

    private fun ideas(w: WorldState): List<Step> { val b = DayBoard.of(w); return (b.duties + listOfNotNull(b.leisure)).map { o -> val name = w.peopleById[o.person]?.name?.substringBefore(' ').orEmpty()
        Step("idea.${o.key}", Level.IDEA, if (o.kind == null) "FREIE ZEIT" else "MÖGLICHER DIENST", if (o.kind == null || name in o.title) o.title else "${o.title} mit $name", o.reason, if (o.kind == null) "$name fragen" else "Eintragen", cost = "${ChatDesk.moment(w, o.hour).replaceFirstChar(Char::uppercase)} · ${o.hours} Std.", offer = o, person = o.person, place = w.player.locationId) } }

    private fun rest(w: WorldState): Step {
        val next = TimeTargets.next(w); val done = DayBoard.outcome(w) != null || w.service.last.isNotBlank() && w.service.active == null; val wait = w.service.takeIf { it.active == null && it.available > w.hour }?.available
        return Step("rest", Level.REST, "FEIERABEND", if (done) "Dein Dienst ist erledigt" else "Der Tag gehört dir", listOfNotNull(if (done) "Für heute wartet keine Pflicht mehr." else "Zurzeit verlangt niemand etwas von dir.", wait?.let { "Der nächste Auftrag kommt in ${ServiceWords.hours(it - w.hour)}." } ?: "Du kannst schreiben, trainieren, reisen oder die Zeit laufen lassen.").joinToString(" "), next?.label ?: "Einen Tag weiter", skip = next?.hour ?: (w.hour + 24), place = w.player.locationId)
    }
}

internal object ServiceWords { fun hours(h: Long): String = h.coerceAtLeast(1).let { if (it < 48) "$it Std." else "${it / 24} Tage" } }

/** The assignment in the words of somebody who explains it to a newcomer: what happens, where, how long, what to do first. */
object PlainWords {
    private fun days(h: Long) = ServiceWords.hours(h)

    fun offer(w: WorldState, d: Duty): String {
        val place = w.system(d.system).name; val look = DutyOutlook.of(w, d)
        val what = when (d.kind) {
            DutyKind.STRIKE -> "Der Gegner sperrt den Orbit von $place. Bring deinen Verband dorthin und vertreib ihn."
            DutyKind.LANDING -> "$place soll genommen werden. Dein Verband bringt die Truppen hin, sie landen und halten den Boden."
            DutyKind.ESCORT -> "Eine Route braucht Schutz. Dein Verband fliegt nach $place und hält dort eine Weile Wache."
            DutyKind.PATROL -> "Zeig bei $place Präsenz. Es wird wahrscheinlich ruhig bleiben."
            DutyKind.BUILDUP -> "Dein Verband soll wachsen. Bestell in deiner Werft Schiffe oder Staffeln und bring alles in Schuss."
            DutyKind.TRAINING -> "Deine Dienststelle will sehen, was du kannst. Bereite dich vor oder tritt gleich an."
            DutyKind.MEDIATION -> "Auf $place streiten zwei Seiten. Hör beide an und finde eine Lösung."
            DutyKind.AUDIT -> "Auf $place stimmt etwas in den Büchern nicht. Sieh genau hin."
            DutyKind.REUNION -> "Jemand bittet um ein Gespräch über alte Zeiten. Es dauert nicht lange."
            DutyKind.INQUIRY -> "Auf $place sind Fragen offen. Reise hin, sieh dich um und entscheide."
            DutyKind.SHIFT -> "Deine Dienststelle braucht dich auf $place. Melde dich dort und erledige die Schicht."
        }
        val time = look.travelHours?.let { " Allein der Anflug dauert etwa ${days(it.toLong()).removeSuffix(".")}." } ?: d.steps.sumOf { it.hours }.takeIf { it > 0 }?.let { " Das dauert etwa ${days(it.toLong()).removeSuffix(".")}." }.orEmpty()
        return what + time
    }

    /** What has to be done right now. */
    fun now(w: WorldState, d: Duty): String {
        if (d.phase.terminal) return when (d.phase) { DutyPhase.SUCCESS -> "Geschafft. Gib den Bericht ab, dann zählt der Auftrag in deiner Akte."; DutyPhase.PARTIAL -> "Zum Teil geschafft. Gib den Bericht ab, dann ist der Auftrag abgeschlossen."; DutyPhase.INVALID -> "Die Lage hat sich geändert, der Auftrag ist hinfällig. Gib den Bericht ab, danach kommt ein neuer."; else -> "Es ist nicht gelungen. Gib den Bericht ab, danach kommt ein neuer Auftrag." }
        val s = d.step ?: return "Tritt an, wenn du bereit bist. Mit Vorbereitung dauert es länger, gelingt aber öfter."
        val place = w.system(s.system).name
        return when (s.kind) {
            StepKind.BRIEF -> "Lass dir zuerst sagen, worum es geht. Danach weißt du, was du brauchst."
            StepKind.READY -> DutyNeeds.of(w, d).let { if (it.isEmpty()) "Alles ist bereit." else "Bevor es losgeht, fehlt noch etwas. Versorge oder repariere deine Einheiten, dann geht es weiter." }
            StepKind.EMBARK -> "Deine Truppen müssen an Bord, bevor der Verband ablegt."
            StepKind.DEPLOY -> "Schick den Verband jetzt nach $place."
            StepKind.HOLD -> "Dein Verband hält über $place die Stellung. Lass die Zeit laufen."
            StepKind.LAND -> "Der Weg nach unten ist frei. Gib den Befehl zur Landung auf $place."
            StepKind.TRAVEL -> "Reise nach $place. Erst dort geht es weiter."
            StepKind.DECIDE -> "Du bist vor Ort. Gründlich dauert länger, gelingt aber öfter."
            StepKind.SHIFT -> "Tritt die Schicht an. Sie dauert ${days(s.hours.toLong())}."
            StepKind.RETURN -> "Das Wichtigste ist getan. Bring den Verband zurück nach $place."
            StepKind.PRODUCE -> "Bestell in deiner Werft ein Schiff oder eine Staffel. Der Schritt ist erledigt, sobald sie im Dienst sind."
        }
    }

    fun waiting(w: WorldState, d: Duty): String {
        val fleet = d.fleet?.let { w.fleetsById[it] }; val s = d.step
        return when {
            fleet?.voyage != null -> "${fleet.name} ist unterwegs nach ${w.system(fleet.voyage!!.legs.last()).name}. Bis dahin hast du frei."
            s?.kind == StepKind.PRODUCE -> "In deiner Werft wird gebaut. Sobald es fertig ist, geht der Auftrag weiter."
            s?.kind == StepKind.READY -> "Alles ist bereit. Lass die Zeit kurz laufen, dann folgt der nächste Schritt."
            s?.kind == StepKind.HOLD -> now(w, d)
            else -> "Der laufende Schritt braucht noch Zeit. Lass sie laufen oder nutze sie für etwas anderes."
        }
    }
}

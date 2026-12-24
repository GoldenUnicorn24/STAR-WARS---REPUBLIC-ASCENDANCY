package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.model.assignment.Arrival
import ascendancy.model.assignment.OfficialAssignment
import ascendancy.simulation.*

/** Rank or role with the right ending, for the page only. The record keeps the plain word. */
internal fun WorldState.assignedRole(assignment: OfficialAssignment): String =
    peopleById[assignment.companionId]?.let { CharacterGrammar.title(assignment.role, CharacterGrammar.fromGender(it.gender.ifBlank { it.pronouns })) } ?: assignment.role

/** Who assigned whom to what, with which rights and where they end. Every line is read from the real post and the real mentorship. */
@Composable
internal fun AssignmentFacts(world: WorldState, assignment: OfficialAssignment, modifier: Modifier = Modifier, heading: String? = null) {
    val person = world.peopleById[assignment.companionId] ?: return
    val post = assignment.appointmentId?.let { id -> world.appointmentsByPerson[person.id].orEmpty().find { it.id == id } }?.positionId?.let { world.positionsById[it] }
    val ship = world.ships.find { it.commanderId == person.id }
    val troops = world.groundFormations.find { it.commanderId == person.id }
    val permissions = post?.let { world.rolesById[it.roleId]?.permissions }.orEmpty()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        heading?.let { Eyebrow(it, Republic.Mint) }
        KeyValueRow("Erteilt von", assignment.assigningInstitution)
        KeyValueRow("Rolle", world.assignedRole(assignment))
        post?.let { KeyValueRow("Dienstposten", it.name); KeyValueRow("Dienststelle", world.organizationsById[it.organizationId]?.name.orEmpty()) }
        KeyValueRow("Unterstellt", if (assignment.superiorId != null) world.peopleById[assignment.superiorId]?.name.orEmpty() else "Niemand dem anderen")
        KeyValueRow("Dienstort", listOfNotNull(world.systemsById[person.locationId]?.name, person.aboard?.let { world.fleetsById[it]?.name }).joinToString(" · "))
        KeyValueRow("Darf", listOfNotNull(
            "Verband führen".takeIf { Permission.ISSUE_FLIGHT_ORDERS in permissions }, "Bodentruppen führen".takeIf { Permission.COMMAND_GROUND in permissions },
            ship?.let { "${it.name} führen" }, troops?.let { it.name }.takeIf { Permission.COMMAND_GROUND !in permissions },
        ).joinToString().ifEmpty { "beraten und mitarbeiten" })
        Caption("Kein Zugriff auf dein Konto, keine Ernennungen. Das Dienstverhältnis sagt nichts über euer persönliches Verhältnis.")
    }
}

/** The opening day in five short steps. It can be left at any time, and nothing is lost while the clock runs. */
@Composable
internal fun FirstDayCard(world: WorldState, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val day = world.servicePlan.firstDay ?: return
    val person = world.peopleById[day.personId] ?: return
    val assignment = world.officialAssignments.firstOrNull { it.companionId == person.id }
    val date = world.servicePlan.dates.find { it.id == day.dateId }
    val full = Modifier.fillMaxWidth()
    fun send(create: (EntityId, EntityId) -> ServiceOrder) = model.submit(create)
    val steps = listOf(FirstDayStep.NOTICE, FirstDayStep.GREETING, FirstDayStep.PLANNING, FirstDayStep.SERVICE, FirstDayStep.REVIEW)
    val title = when (day.step) {
        FirstDayStep.NOTICE -> assignment?.let { "${person.name}, ${world.assignedRole(it)}" } ?: person.name
        FirstDayStep.GREETING -> "${person.name} stellt sich vor"
        FirstDayStep.PLANNING -> "Womit beginnt ihr?"
        FirstDayStep.SERVICE -> date?.kind?.label ?: "Gemeinsamer Dienst"
        else -> "Euer erster Tag"
    }
    MatterPanel(leads, person.locationId, if (day.step == FirstDayStep.NOTICE) "${assignment?.assigningInstitution.orEmpty().uppercase()} · ZUTEILUNG" else "ERSTER TAG · ${steps.indexOf(day.step) + 1} VON ${steps.size}",
        title, Republic.Mint, Modifier.testTag("first_day"), scene = SceneArt.Arrival) {
        LocalStep.current?.takeIf { leads }?.let { Text(it.why, Modifier.testTag("now_why"), style = MaterialTheme.typography.bodyLarge, color = Os.text) }
        key(day.step) {
            when (day.step) {
            FirstDayStep.NOTICE -> {
                LeadAction(leads, "${person.name.substringBefore(' ')} empfangen", { send { id, actor -> ServiceOrder.Acknowledge(id, actor) } }, full.testTag("first_day_next"), enabled = !model.busy)
                Row(horizontalArrangement = Arrangement.spacedBy(Os.l)) {
                    QuietAction("Wer ist ${person.name.substringBefore(' ')}?", true, Modifier.testTag("first_day_file")) { open(Detail(DetailKind.PERSON, person.id)) }
                    QuietAction("Überspringen", !model.busy, Modifier.testTag("first_day_skip")) { send { id, actor -> ServiceOrder.CloseDay(id, actor) } }
                }
                if (assignment != null) Disclosure("Der Befehl im Wortlaut", null, "first_day_facts") { assignment.notes?.let { Text(it, Modifier.testTag("first_day_notice"), style = Os.body, color = Os.text) }; AssignmentFacts(world, assignment) }
            }
            FirstDayStep.GREETING -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PersonPortrait(world, person.id, 56)
                    Text("„${Arrival.report(world, person, ServiceDesk.allowed(world, person.id, ServiceDateKind.LESSON) == null)}“", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = Os.text)
                }
                Welcome.entries.forEach { tone ->
                    LeadAction(leads && tone == Welcome.WARM, tone.label, { send { id, actor -> ServiceOrder.Receive(id, actor, tone) } }, full.testTag("welcome_${tone.name}"), enabled = !model.busy)
                }
            }
            FirstDayStep.PLANNING -> {
                day.welcome?.let { Text("„${Arrival.answer(world, person, it)}“", style = MaterialTheme.typography.bodyLarge, color = Os.text) }
                val options = remember(world) { openingOptions(world, person.id) }
                options.forEachIndexed { index, option ->
                    LeadAction(leads && index == 0, option.label, { send { id, actor -> ServiceOrder.Plan(id, actor, person.id, option.kind, option.hour, option.focus) } },
                        full.testTag("first_duty_$index"), enabled = !model.busy)
                    Caption(option.kind.text)
                }
                if (options.isEmpty()) Caption("Ihr seid gerade nicht am selben Ort. Sobald ihr es seid, könnt ihr den ersten gemeinsamen Dienst ansetzen.")
            }
            FirstDayStep.SERVICE -> if (date != null) {
                DateFacts(world, date)
                val left = (date.end - world.hour).coerceIn(1, 100).toInt()
                // A pause on the way is a new hour and needs a new button.
                key(world.hour) { LeadAction(leads, "Dienst antreten · $left Std.", { model.nextDuty(left) }, full.testTag("first_day_go"), Glyphs.FastForward, !model.busy) }
                DateActions(world, date, model)
            }
            else -> {
                date?.let { Text("${it.state.label}. ${it.report.orEmpty()}", Modifier.testTag("first_day_result"), style = MaterialTheme.typography.bodyLarge, color = Os.text) }
                LeadAction(leads, "Ersten Tag abschließen", { send { id, actor -> ServiceOrder.CloseDay(id, actor) } }, full.testTag("first_day_close"), enabled = !model.busy)
                QuietAction("Zum Dienstplan") { open(Detail(DetailKind.PLAN, person.id)) }
                // The result and the next touch come first. What else happened is for those who want to know.
                Disclosure("Was sonst geschah", null, "first_day_else") { BalanceLines(world, open, except = date?.id) }
            }
            }
            Unit
        }
        if (day.step != FirstDayStep.REVIEW && day.step != FirstDayStep.NOTICE) QuietAction("Einführung überspringen", !model.busy, Modifier.testTag("first_day_skip")) { send { id, actor -> ServiceOrder.CloseDay(id, actor) } }
    }
}

private data class Opening(val kind: ServiceDateKind, val focus: MentoringFocus?, val hour: Long, val label: String)

/** At most three real choices for the first task, all of which can start within the next hours. */
private fun openingOptions(world: WorldState, person: EntityId): List<Opening> {
    fun option(kind: ServiceDateKind, focus: MentoringFocus? = null) = ServiceDesk.slot(world, person, kind, world.hour + 1)?.takeIf { it <= world.hour + 24 }?.let { hour ->
        Opening(kind, focus, hour, listOfNotNull(kind.label, focus?.label ?: ServiceDesk.unitName(world, ServiceDesk.unit(world, person)).takeIf { kind == ServiceDateKind.INSPECTION }).joinToString(" · ")) }
    val kinds = ServiceDesk.kinds(world, person)
    val plan = world.mentorRelationships.firstOrNull { it.mentorId == world.playerId && it.studentId == person }?.plan.orEmpty().filter { !it.completed }.map { it.focus }.distinct()
    val lessons = if (ServiceDateKind.LESSON in kinds) plan.take(2).mapNotNull { option(ServiceDateKind.LESSON, it) } else emptyList()
    val others = listOf(ServiceDateKind.INSPECTION, ServiceDateKind.PERSONNEL, ServiceDateKind.BRIEFING, ServiceDateKind.MEDITATION).filter { it in kinds }
        .sortedBy { if (lessons.isNotEmpty()) (if (it == ServiceDateKind.MEDITATION) 0 else 1) else 0 }.mapNotNull { option(it) }
    return (lessons + others).take(3)
}

@Composable
private fun DateFacts(world: WorldState, date: ServiceDate) {
    KeyValueRow("Mit", world.peopleById[date.personId]?.name.orEmpty())
    date.focus?.let { KeyValueRow("Lernziel", it.label) }
    ServiceDesk.unitName(world, date.unitId)?.let { KeyValueRow("Verband", it) }
    KeyValueRow("Beginn", if (world.hour >= date.hour) "läuft" else ChatDesk.moment(world, date.hour))
    KeyValueRow("Dauer", "${date.kind.hours} Std.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DateActions(world: WorldState, date: ServiceDate, model: CampaignViewModel) {
    if (date.state == ServiceDateState.DELEGATED) Caption("Übertragen. ${world.peopleById[date.personId]?.name.orEmpty()} meldet sich danach mit einem Bericht.")
    if (!date.state.open || world.hour >= date.hour) return
    FlowRow(Modifier.fillMaxWidth()) {
        if (ServiceDesk.mayHandOver(world, date)) QuietAction("Übertragen", !model.busy, Modifier.testTag("date_hand_over")) { model.submit { id, actor -> ServiceOrder.HandOver(id, actor, date.id) } }
        if (date.moves < ServicePlan.MOVES) QuietAction("Um einen Tag verschieben", !model.busy, Modifier.testTag("date_postpone")) { model.submit { id, actor -> ServiceOrder.Postpone(id, actor, date.id) } }
        QuietAction("Absagen", !model.busy, Modifier.testTag("date_drop")) { model.submit { id, actor -> ServiceOrder.Cancel(id, actor, date.id) } }
    }
}

// ---- the plan ------------------------------------------------------------------------------------------------------

private fun link(entry: DayPlanner.Entry): Detail = when (entry.source) {
    DayPlanner.Source.SERVICE -> Detail(DetailKind.PLAN)
    DayPlanner.Source.PRIVATE -> Detail(DetailKind.CHAT, entry.subject)
    DayPlanner.Source.TRAVEL -> Detail(DetailKind.SYSTEM, entry.subject)
    DayPlanner.Source.FLEET, DayPlanner.Source.MISSION -> Detail(DetailKind.FLEET, entry.subject)
    DayPlanner.Source.YARD -> Detail(DetailKind.YARD, entry.subject)
    DayPlanner.Source.SCHOOL -> Detail(DetailKind.TRAINING, entry.subject)
    DayPlanner.Source.GROUND -> Detail(DetailKind.GROUND_OP, entry.subject)
    DayPlanner.Source.OPERATION -> Detail(DetailKind.OPERATION, entry.subject)
    DayPlanner.Source.STAFF -> Detail(DetailKind.STAFF_TASK, entry.subject)
    DayPlanner.Source.DUTY -> Detail(DetailKind.ORGANIZATION, entry.subject)
    DayPlanner.Source.COUNCIL -> Detail(DetailKind.MOTION, entry.subject)
    DayPlanner.Source.TALE -> Detail(DetailKind.TALE, entry.subject)
}

@Composable
private fun EntryRow(world: WorldState, entry: DayPlanner.Entry, open: (Detail) -> Unit) = OsRow(entry.title, entry.note, Modifier.testTag("plan_${entry.source.name}"),
    value = "${(entry.hour % 24).toString().padStart(2, '0')}:00", state = entry.state ?: entry.source.label, tint = if (entry.source == DayPlanner.Source.SERVICE) Os.action else Os.quiet) {
    open(link(entry)) }

private fun Long.clock() = "${(this % 24).toString().padStart(2, '0')}:00"

/**
 * The day as a line: what is running, what is fixed, what is only wanted. On the page Today, in the quarters and on the private page.
 * An appointment with somebody can be moved or cancelled right where it stands. The last point of the line takes the clock to the next event.
 */
@Composable
internal fun PlanPreview(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit, count: Int = 4, title: String = "Dein Tag", only: Set<DayPlanner.Source>? = null, offers: Boolean = true, clock: Boolean = true, quiet: Boolean = false) {
    val entries = remember(world, only) { DayPlanner.entries(world, 48).filter { (only == null || it.source in only) && (it.source != DayPlanner.Source.TALE || it.hour - world.hour <= 24) } }
    val shown = entries.take(count); val board = remember(world, only) { if (only == null) DayBoard.of(world) else null }
    Column(Modifier.testTag("plan_preview")) {
        val ideas = if (offers) board?.let { it.duties + listOfNotNull(it.leisure) }.orEmpty() else emptyList()
        OsSection(title, note = when (ideas.size) { 0 -> null; 1 -> "Ein Vorschlag"; else -> "${ideas.size} Vorschläge" }, action = if (only == null) "Dienstplan" else null) { open(Detail(DetailKind.PLAN)) }
        if (only == null) OutcomeCard(world, open)
        if (shown.isEmpty() && ideas.isEmpty() && !quiet) Caption(if (only == null) "Heute und morgen steht nichts Festes an." else "Zurzeit ist nichts verabredet.", Modifier.padding(bottom = Os.s))
        val fixed = shown.map { e ->
            val day = e.hour / 24 - world.hour / 24; val running = e.end != null && world.hour >= e.hour; val date = world.rendezvous.find { it.id == e.date }
            Slot(if (running) "Jetzt" else if (day == 0L) e.hour.clock() else if (day == 1L) "Morgen" else "In ${day} T.", e.title, listOfNotNull(e.hour.clock().takeIf { day > 0 }, e.note).joinToString(" · ") + if (e.state != null && e.state != "Läuft") " · ${e.state}" else "",
                "plan_${e.source.name}", now = running, tint = when { e.state == "Frist" -> Republic.Amber; e.source == DayPlanner.Source.PRIVATE -> Republic.Rose; e.source == DayPlanner.Source.SERVICE -> Republic.Blue; else -> null },
                extra = date?.let { { AppointmentActions(world, it, model) } }) { open(link(e)) }
        }
        DayLine(fixed)
        OfferStrip(world, ideas, model)
        if (offers) board?.answer?.let { id -> world.peopleById[id]?.let { p -> OsRow("${p.name.substringBefore(' ')} hat geantwortet", "Ein eigener Vorschlag wartet auf dein Ja.", Modifier.testTag("day_answer"), state = "Lesen", tint = Os.action, lead = { PersonPortrait(world, p.id, 40) }) { open(Detail(DetailKind.CHAT, Chats.direct(p.id))) } } }
        if (offers) board?.hint?.let { hint -> Column(Modifier.testTag("day_hint")) { Caption(hint, Modifier.padding(vertical = Os.s)); board.about?.let { id -> world.peopleById[id]?.let { p -> QuietAction("Akte von ${p.name.substringBefore(' ')}", true) { open(Detail(DetailKind.PERSON, id)) } } } } }
        if (entries.size > shown.size) Caption("${entries.size - shown.size} weitere Einträge im Dienstplan.")
        if (only == null && clock) TimeJump(world, model)
    }
}

@Composable
private fun BalanceLines(world: WorldState, open: (Detail) -> Unit, except: EntityId? = null) {
    val balance = remember(world) { DayPlanner.balance(world) }
    val dates = balance.dates.filter { it.id != except }
    if (dates.isEmpty() && balance.events.isEmpty()) return Caption("Sonst ist heute in deinem Umfeld nichts Wichtiges geschehen.")
    dates.forEach { date -> Text("${date.kind.label} · ${date.state.label}", style = MaterialTheme.typography.titleSmall, color = Os.text); date.report?.let { Caption(it) }; date.reaction?.let { said -> Caption("${world.peopleById[date.personId]?.name?.substringBefore(' ').orEmpty()}: „$said“") } }
    balance.events.forEachIndexed { index, entry ->
        TimelineEntryRow(timestamp(entry.event.hour), entry.near.label, eventKindColor(entry.event.kind), entry.event.effect,
            entry.event.cause.takeIf { it.isNotBlank() && it != entry.event.effect }, index == balance.events.lastIndex, onClick = { open(Detail(DetailKind.EVENT, entry.event.id)) })
    }
}

/** Calendar, planning and the balance of the day. */
@Composable
internal fun PlanFile(world: WorldState, chosen: EntityId?, model: CampaignViewModel, open: (Detail) -> Unit) {
    val spans = linkedMapOf("24 Stunden" to 24L, "3 Tage" to 72L, "Woche" to 168L)
    var span by rememberSaveable { mutableStateOf("24 Stunden") }
    val entries = remember(world, span) { DayPlanner.entries(world, spans.getValue(span)) }
    Column(Modifier.fillMaxWidth().testTag("service_plan"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubNavigation(spans.keys.toList(), span, { span = it })
        if (entries.isEmpty()) Caption("In diesem Zeitraum steht nichts Festes an.")
        entries.groupBy { it.hour / 24 }.forEach { (day, list) ->
            Column {
                Eyebrow(when (day - world.hour / 24) { 0L -> "HEUTE"; 1L -> "MORGEN"; else -> timestamp(day * 24).substringBefore(" ·") })
                list.forEach { entry ->
                    val date = entry.date?.let { id -> world.servicePlan.dates.find { it.id == id } }
                    if (date == null) EntryRow(world, entry, open) else {
                        OsRow(entry.title, entry.note, Modifier.testTag("plan_SERVICE"), value = "${(entry.hour % 24).toString().padStart(2, '0')}:00", state = entry.state, tint = Os.action,
                            lead = { PersonPortrait(world, date.personId, 40) }) { open(Detail(DetailKind.PERSON, date.personId)) }
                        DateActions(world, date, model)
                    }
                }
            }
        }
        world.servicePlan.open.minByOrNull { it.end }?.let { next ->
            val hours = (next.end - world.hour)
            key(world.hour) { SecondaryAction("Bis nach dem Dienst · ${duration(hours)}", { model.skipTo(next.end) }, Modifier.fillMaxWidth().testTag("plan_go"), Glyphs.FastForward, !model.busy) }
        }
        Planner(world, chosen, model)
        OsSection("Tagesbilanz")
        BalanceLines(world, open)
        val past = world.servicePlan.dates.filter { !it.state.open && it.end < world.hour / 24 * 24 }.takeLast(6).reversed()
        if (past.isNotEmpty()) Disclosure("Frühere Dienste", "${past.size} Einträge", "plan_past") {
            past.forEach { date -> Text("${timestamp(date.hour)} · ${date.kind.label} · ${date.state.label}", style = MaterialTheme.typography.titleSmall, color = Os.text); date.report?.let { Caption(it) } }
        }
    }
}

/** Person, kind, time. The button says what is in the way before it is pressed, with the same check the order goes through. */
@Composable
private fun Planner(world: WorldState, chosen: EntityId?, model: CampaignViewModel) {
    val partners = remember(world) { ServiceDesk.people(world) }
    OsSection("Gemeinsamen Dienst ansetzen")
    if (partners.isEmpty()) return Caption("Hier ist gerade niemand, mit dem du Dienst hättest.")
    var who by rememberSaveable { mutableStateOf(chosen?.value ?: partners.first().id.value) }
    val person = partners.find { it.id.value == who } ?: partners.first()
    // Several people share a first name now and then. The full name keeps every chip unique.
    if (partners.size > 1) FilterLine(partners.take(8).map { it.name }, person.name) { name -> who = partners.first { it.name == name }.id.value }
    else Caption("Mit ${person.name}")
    val kinds = remember(world, person.id) { ServiceDesk.kinds(world, person.id) }
    if (kinds.isEmpty()) return Caption("Mit ${person.name} gibt es zurzeit keine gemeinsame Aufgabe.")
    var what by rememberSaveable { mutableStateOf(kinds.first().name) }
    val kind = kinds.find { it.name == what } ?: kinds.first()
    FilterLine(kinds.map { it.label }, kind.label) { label -> what = kinds.first { it.label == label }.name }
    Caption("${kind.text} Dauer ${kind.hours} Std.")
    val lessons = world.mentorRelationships.firstOrNull { it.mentorId == world.playerId && it.studentId == person.id }?.plan.orEmpty()
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = lessons.filter { !it.completed }.map { it.focus }.distinct().let { open -> open.find { it.name == subject } ?: open.firstOrNull() }
    if (kind == ServiceDateKind.LESSON && focus != null) FilterLine(lessons.filter { !it.completed }.map { it.focus.label }.distinct(), focus.label) { label -> subject = MentoringFocus.entries.first { it.label == label }.name }
    val tomorrow = (world.hour / 24 + 1) * 24
    val times = remember(world, person.id, kind) {
        listOf(world.hour + 1, world.hour + 6, tomorrow + 9, tomorrow + 15, tomorrow + 33).filter { it > world.hour }.distinct() }
    var at by rememberSaveable { mutableStateOf(0) }
    val hour = times.getOrElse(at) { times.first() }
    FilterLine(times.map { ChatDesk.moment(world, it) }, ChatDesk.moment(world, hour)) { label -> at = times.indexOfFirst { ChatDesk.moment(world, it) == label } }
    val problem = remember(world, person.id, kind, hour) { ServiceDesk.check(world, person.id, kind, hour) }
    SecondaryAction("Ansetzen", { model.submit { id, actor -> ServiceOrder.Plan(id, actor, person.id, kind, hour, focus) } }, Modifier.fillMaxWidth().testTag("plan_submit"), Glyphs.Check,
        problem == null && !model.busy, problem?.let(::planText))
}

private fun planText(reason: Rejection) = when (reason) {
    Rejection.COMMITTED -> "Zu dieser Zeit steht schon etwas an."
    Rejection.COOLDOWN -> "Davon gab es am selben Tag schon eine. Wähle einen späteren Termin."
    Rejection.NOT_PRESENT -> "Ihr seid gerade nicht am selben Ort."
    Rejection.QUEUE_FULL -> "Mehr als ${ServicePlan.OPEN} offene Termine sind nicht sinnvoll."
    Rejection.AUTHORITY -> "Dafür fehlt an diesem Ort ein Verband unter deinem Kommando."
    else -> rejectionText(reason)
}

package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** The staff: who is there, what everybody is doing, and the tasks from the order to the debriefing. Every line is read from the campaign. */
internal fun LazyListScope.staffRegister(world: WorldState, open: (Detail) -> Unit) {
    val staff = StaffDesk.staff(world)
    val fleets = StaffDesk.fleets(world)
    val running = world.staffTasks.filter { it.open }
    item(key = "staff_tasks") {
        Column(Modifier.testTag("staff_page")) {
            OsSection("Aufträge", note = if (running.isEmpty()) null else "${running.count { it.running }} von ${StaffTask.RUNNING}")
            running.sortedWith(compareBy({ it.question == null }, { it.phase != StaffPhase.DEBRIEF }, { it.startHour })).forEach { StaffTaskRow(world, it, open) }
            if (running.isEmpty()) Caption(if (fleets.isEmpty()) "Aufträge gehen an Verbände mit Kriegsschiffen, die auf deinen Befehl warten. Im Moment führst du keinen." else "Kein Auftrag läuft. Gib einen Verband an deine Vertretung oder führe ihn selbst.")
            if (fleets.isNotEmpty()) PrimaryAction("Auftrag erteilen", { open(Detail(DetailKind.STAFF_PLAN)) }, Modifier.fillMaxWidth().padding(top = Os.s).testTag("staff_new"), Glyphs.Flag, enabled = world.staffTasks.count { it.running } < StaffTask.RUNNING,
                disabledReason = if (world.staffTasks.count { it.running } < StaffTask.RUNNING) null else "Mehr als ${StaffTask.RUNNING} Aufträge gleichzeitig überblickt der Stab nicht.")
        }
    }
    item(key = "staff_people") {
        Column {
            OsSection("Dein Stab", note = if (staff.isEmpty()) null else "${staff.count { StaffDesk.duty(world, it.id).free }} von ${staff.size} verfügbar")
            OsRow("${world.player.name} · du", world.activePositionsOf(world.playerId).firstOrNull()?.name ?: world.player.duty, state = "Leitung", tint = Os.action, lead = { PersonPortrait(world, world.playerId, 44) }) { open(Detail(DetailKind.PERSON, world.playerId)) }
            staff.forEach { StaffMemberRow(world, it, open) }
            if (staff.isEmpty()) Caption("Dir ist noch niemand zugeteilt. Offene Posten in deinem Kommando besetzt du unter Organisationen.")
        }
    }
    val done = world.staffTasks.filter { !it.open }.sortedByDescending { it.endHour }
    if (done.isNotEmpty()) item(key = "staff_done") {
        Column { Disclosure("Abgeschlossene Aufträge", "${done.size} Berichte", "staff_done") { done.forEach { StaffTaskRow(world, it, open) } } }
    }
}

/** Name, post, what the person is doing, and the three figures that matter for a task. */
@Composable
private fun StaffMemberRow(world: WorldState, person: Person, open: (Detail) -> Unit) {
    val duty = StaffDesk.duty(world, person.id)
    val post = ServicePosts.current(world, person.id)?.name ?: world.mentorRelationships.firstOrNull { it.studentId == person.id && it.mentorId == world.playerId && it.status == MentorStatus.ACTIVE }?.let { "In deiner Ausbildung" } ?: person.duty
    val trust = world.relationshipsByPerson[world.playerId].orEmpty().firstOrNull { it.to == person.id }?.trust
    val place = person.aboard?.let { world.fleetsById[it] }?.let { world.location(it) } ?: world.systemsById[person.locationId]?.name.orEmpty()
    OsRow(person.name, listOf("$post · $place".let { if (it.length > 44) post else it }, "Führung ${person.skills[Skill.LEADERSHIP]} · Taktik ${person.skills[Skill.TACTICS]}" + (trust?.let { " · Vertrauen: ${bondWord(0, it)}" } ?: "")).joinToString("\n"),
        Modifier.testTag("staff_${person.id.value}"), state = duty.text, tint = if (duty.free) Os.good else Os.warning, lead = { PersonPortrait(world, person.id, 44) }) { open(Detail(DetailKind.PERSON, person.id)) }
}

private fun StaffTask.word() = when { question != null -> "Entscheiden"; phase == StaffPhase.DEBRIEF -> "Besprechen"; phase == StaffPhase.CLOSED -> report?.outcome?.label.orEmpty(); else -> phase.label }
private fun StaffTask.tint() = when { question != null -> Os.danger; phase == StaffPhase.DEBRIEF -> Os.warning; report?.outcome == StaffOutcome.SUCCESS -> Os.good; report?.outcome == StaffOutcome.FAILED -> Os.danger; phase == StaffPhase.CLOSED -> Os.quiet; else -> Os.action }

@Composable
internal fun StaffTaskRow(world: WorldState, task: StaffTask, open: (Detail) -> Unit) = OsRow("${task.kind.label} · ${world.system(task.targetId).name}",
    listOfNotNull(if (task.leaderId == world.playerId) "Du führst" else world.peopleById[task.leaderId]?.name, world.fleetsById[task.fleetId]?.name, StaffClock.left(world, task)).joinToString(" · "),
    Modifier.testTag("staff_task"), state = task.word(), tint = task.tint(), lead = { Icon(Glyphs.Flag, null, Modifier.size(22.dp), tint = task.tint()) }) { open(Detail(DetailKind.STAFF_TASK, task.id)) }

/** The goal of the coming days: where the two stand, and the one thing to do now. */
@Composable
internal fun PathCard(world: WorldState, person: Person, model: CampaignViewModel, open: (Detail) -> Unit) {
    val path = PathDesk.of(world, person.id)
    if (path == null || path.step == PathStep.DONE) {
        if (PathDesk.mayBegin(world, person.id)) SecondaryAction(if (path == null) "Gemeinsames Ziel setzen" else "Neues Ziel setzen", { model.submit { id, actor -> ServiceOrder.BeginPath(id, actor, person.id) } }, Modifier.fillMaxWidth().testTag("path_begin"), Glyphs.TrendingUp, !model.busy)
        return
    }
    val steps = path.kind.steps.dropLast(1)
    val full = Modifier.fillMaxWidth()
    Column(full.plate().padding(Os.l).testTag("path_card"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        Eyebrow("${path.kind.label.uppercase()} · ${steps.indexOf(path.step) + 1} VON ${steps.size}")
        Text("${person.name.substringBefore(' ')}: ${path.step.label}", style = Os.title, color = Os.text)
        Row(full, horizontalArrangement = Arrangement.spacedBy(3.dp)) { steps.forEach { Box(Modifier.weight(1f).height(3.dp).background(if (it < path.step) Os.good else if (it == path.step) Os.action else Os.line)) } }
        Text(path.step.text, style = Os.body, color = Os.quiet)
        when (path.step) {
            PathStep.LESSONS, PathStep.TRIAL, PathStep.INSPECTION -> SecondaryAction(if (world.servicePlan.open.any { it.personId == person.id }) "Dienstplan öffnen" else "Termin ansetzen", { open(Detail(DetailKind.PLAN, person.id)) }, full.testTag("path_plan"), Glyphs.Calendar)
            PathStep.SHORTAGE -> {
                PathDesk.shortages(world, person.id).forEach { Text(it, style = Os.body, color = Os.warning) }
                PathDesk.fleetInNeed(world, person.id)?.let { f -> SecondaryAction("${f.name} öffnen", { open(Detail(DetailKind.FLEET, f.id)) }, full.testTag("path_fleet"), Glyphs.Hub) }
                    ?: SecondaryAction("Truppen öffnen", { world.groundFormations.firstOrNull { !it.garrison && world.canCommandGround(world.playerId, it) && (it.supply < 80 || it.wounded > 0) }?.let { open(Detail(DetailKind.FORMATION, it.id)) } }, full, Glyphs.Flag)
            }
            PathStep.TASK -> SecondaryAction("Auftrag erteilen", { open(Detail(DetailKind.STAFF_PLAN)) }, full.testTag("path_task"), Glyphs.Flag, world.staffTaskLed(person.id) == null, if (world.staffTaskLed(person.id) == null) null else "${person.name} führt gerade einen Auftrag.")
            PathStep.ASSESSMENT -> PathVerdict.entries.forEach { verdict ->
                val possible = verdict != PathVerdict.RECOMMEND || PathDesk.recommendable(world, path)
                SecondaryAction(verdict.label, { model.submit { id, actor -> ServiceOrder.Assess(id, actor, person.id, verdict) } }, full.testTag("path_${verdict.name}"), enabled = possible && !model.busy, disabledReason = if (possible) null else "Der Nachweis ist nur teilweise gelungen.")
                Caption(verdict.text)
            }
            PathStep.DONE -> Unit
        }
    }
}

/** The day, and the people at the player's side: where they are, what they are doing at this hour and how they feel about it. */
@Composable
internal fun NextUp(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val people = remember(world) { (listOfNotNull(world.relationshipsByPerson[world.playerId].orEmpty().firstOrNull { RelationshipType.PARTNER in it.types }?.to, Encounters.companion.takeIf { it in world.peopleById }) + world.officialAssignments.map { it.companionId })
        .distinct().filter { it !in world.unmet }.mapNotNull { world.peopleById[it] }.take(3) }
    Column(Modifier.testTag("next_up"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        PlanPreview(world, model, open)
        if (people.isNotEmpty()) Column { OsSection("An deiner Seite", action = "Privatleben") { open(Detail(DetailKind.QUARTERS)) }
            people.forEach { person -> SideRow(world, person, open); PathCard(world, person, model, open) } }
    }
}

/** One person as they are right now. The row opens the file, the button beside it the conversation. */
@Composable
internal fun SideRow(world: WorldState, person: Person, open: (Detail) -> Unit, modifier: Modifier = Modifier) {
    val now = remember(world, person.id) { NpcDay.now(world, person.id) }; val state = remember(world, person.id) { NpcDay.state(world, person.id) }
    val place = if (world.together(world.playerId, person.id)) "bei dir" else person.aboard?.let { world.fleetsById[it] }?.let { world.location(it) } ?: world.systemsById[person.locationId]?.name.orEmpty()
    Row(modifier.fillMaxWidth().padding(vertical = Os.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
        Row(Modifier.weight(1f).clickable(role = androidx.compose.ui.semantics.Role.Button) { open(Detail(DetailKind.PERSON, person.id)) }.testTag("side_${person.id.value}"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            PersonPortrait(world, person.id, 60)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(person.name, style = MaterialTheme.typography.titleMedium, color = Os.text)
                Text(listOf(ServicePosts.current(world, person.id)?.name ?: person.duty, place).filter { it.isNotBlank() }.joinToString(" · "), style = Os.note, color = Os.quiet)
                if (now != null) Presence(now.doing.replaceFirstChar { it.uppercase() } + (state?.takeIf { it.feeling != NpcDay.Feeling.EVEN }?.let { " · ${it.feeling.label.lowercase()}" } ?: ""), now.part.tint())
            }
        }
        if (ChatDesk.reachable(world, person.id)) PremiumIconButton(Glyphs.Article, "${person.name.substringBefore(' ')} schreiben", { open(Detail(DetailKind.CHAT, Chats.direct(person.id))) }, Modifier.testTag("write_${person.id.value}"))
    }
    RepublicHairline()
}
internal fun NpcDay.Part.tint() = when (this) { NpcDay.Part.FREE -> Os.good; NpcDay.Part.DUTY -> Os.quiet; NpcDay.Part.SLEEP -> Os.faint; NpcDay.Part.TRAVEL -> Os.action; else -> Os.danger }

internal object StaffClock {
    /** The next fixed hour of a task: arrival, end of the preparation or of the time on station. */
    fun next(world: WorldState, task: StaffTask): Long? = if (!task.running || task.question != null) null else world.fleetsById[task.fleetId]?.voyage?.arrivalHour ?: task.untilHour
    fun left(world: WorldState, task: StaffTask): String? = next(world, task)?.takeIf { it > world.hour }?.let { "noch ${duration(it - world.hour)}" }
}

/** One task: where it stands, what has to be decided, what was reported. The report compares the ships before and after. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StaffTaskFile(world: WorldState, task: StaffTask, model: CampaignViewModel, open: (Detail) -> Unit) {
    val fleet = world.fleetsById[task.fleetId]
    val leader = world.peopleById[task.leaderId]
    val self = task.leaderId == world.playerId
    val full = Modifier.fillMaxWidth()
    Stage("Stabsauftrag · ${task.phase.label}", "${task.kind.label} ${world.system(task.targetId).name}", Modifier.bleed(top = 16.dp).testTag("staff_task_file"), listOfNotNull(if (self) "Du führst" else leader?.name, fleet?.name).joinToString(" · "), height = 200.dp, tint = task.tint(),
        media = { SceneBackdrop(SceneArt.of(task.kind), world.placeArt(task.targetId), task.tint()) })
    if (task.open) PhaseTrack(task)

    task.question?.let { question ->
        Column(Modifier.fillMaxWidth().plate(Republic.Raised, edge = Os.danger.copy(alpha = 0.6f)).padding(Os.l).testTag("staff_question"), verticalArrangement = Arrangement.spacedBy(Os.m)) {
            Eyebrow(if (self) "DEINE ENTSCHEIDUNG" else "RÜCKFRAGE VON ${leader?.name.orEmpty().uppercase()}", Os.warning)
            Text(question.text, style = MaterialTheme.typography.bodyLarge, color = Os.text)
            question.answers.forEachIndexed { index, answer ->
                LeadAction(index == 0, answer.label, { model.submit { id, actor -> StaffOrder.Answer(id, actor, task.id, answer) } }, full.testTag("staff_answer_${answer.name}"), enabled = !model.busy)
            }
        }
    }
    StaffClock.next(world, task)?.takeIf { it > world.hour }?.let { hour ->
        key(world.hour) { PrimaryAction("${if (fleet?.voyage != null) "Bis zur Ankunft" else if (task.phase == StaffPhase.PREPARING) "Bis zum Aufbruch" else "Bis zum Abschluss"} · ${duration(hour - world.hour)}", { model.skipTo(hour) }, full.testTag("staff_skip"), Glyphs.FastForward, !model.busy) }
    }
    task.report?.let { StaffReportView(it) }
    if (StaffDesk.mayDebrief(world, task)) {
        OsSection("Nachbesprechung")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            PersonPortrait(world, task.leaderId, 52)
            Text("„${task.report?.comment.orEmpty()}“", Modifier.weight(1f).testTag("staff_comment"), style = MaterialTheme.typography.bodyLarge, color = Os.text)
        }
        StaffFollowUp.entries.forEachIndexed { index, choice ->
            LeadAction(index == 0, choice.label, { model.submit { id, actor -> StaffOrder.Debrief(id, actor, task.id, choice) } }, full.testTag("staff_debrief_${choice.name}"), enabled = !model.busy)
            Caption(choice.text)
        }
    }
    task.followUp?.let { FactLine("Nachbesprechung", it.label) }

    OsSection("Auftrag")
    FactLine("Ziel", task.kind.brief)
    FactLine("Führung", (if (self) "Du selbst" else leader?.name.orEmpty()))
    fleet?.let { f -> val ships = world.shipsByFleet[f.id].orEmpty(); if (ships.isNotEmpty()) FactLine(f.name, "Vorrat ${ships.sumOf { it.stock } / ships.size} % · Hülle ${ships.sumOf { it.condition } / ships.size} %") }
    FactLine("Vorgehen", task.approach.label + if (task.thorough) ", gründlich" else "")
    FactLine("Bisherige Kosten", task.spent.label().ifBlank { "keine" })
    fleet?.let { FileLink(it.name, world.location(it), Glyphs.Hub) { open(Detail(DetailKind.FLEET, it.id)) } }
    if (!self && leader != null) FileLink(leader.name, StaffDesk.duty(world, leader.id).text, Glyphs.Badge) { open(Detail(DetailKind.PERSON, leader.id)) }

    if (task.running) {
        val others = if (fleet == null) emptyList() else StaffDesk.leaders(world, fleet).filter { it.id != task.leaderId && (it.id == world.playerId || StaffDesk.duty(world, it.id).free && fleet.voyage == null && it.locationId == fleet.systemId) }
        FlowRow(full) {
            others.take(3).forEach { p -> QuietAction(if (p.id == world.playerId) "Selbst übernehmen" else "An ${p.name} übergeben", !model.busy, Modifier.testTag("staff_hand_${p.id.value}")) { model.submit { id, actor -> StaffOrder.HandOver(id, actor, task.id, p.id) } } }
            if (task.outcome == null) QuietAction("Auftrag abbrechen", !model.busy, Modifier.testTag("staff_abort")) { model.submit { id, actor -> StaffOrder.Abort(id, actor, task.id) } }
        }
        if (task.outcome == null) Caption("Ein Abbruch erstattet nichts. Der Verband kehrt um, im Hyperraum erst nach der Ankunft.")
    }
    OsSection("Verlauf")
    task.log.asReversed().forEach { note -> LogLine(timestamp(note.hour), note.text) }
}

@Composable
private fun PhaseTrack(task: StaffTask) {
    val steps = StaffPhase.entries.dropLast(1)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "Schritt ${steps.indexOf(task.phase) + 1} von ${steps.size}: ${task.phase.label}" }, verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) { steps.forEach { Box(Modifier.weight(1f).height(4.dp).background(if (it < task.phase) Os.good else if (it == task.phase) Os.action else Os.line)) } }
        Text("Schritt ${steps.indexOf(task.phase) + 1} von ${steps.size} · ${task.phase.label}", style = Os.note, color = Os.quiet)
    }
}

@Composable
private fun StaffReportView(report: StaffReport) = Column(Modifier.fillMaxWidth().plate().padding(Os.l).testTag("staff_report"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
    Eyebrow("BERICHT", if (report.outcome == StaffOutcome.SUCCESS) Os.good else if (report.outcome == StaffOutcome.FAILED) Os.danger else Os.warning)
    Text(report.outcome.label, style = Os.title, color = Os.text)
    Text("${report.cause}.", style = Os.body, color = Os.text)
    FactLine("Dauer", duration(report.hours.toLong()))
    FactLine("Schiffe", if (report.shipsLost == 0) "${report.shipsBefore}, keine Verluste" else "${report.shipsLost} von ${report.shipsBefore} verloren", tint = if (report.shipsLost > 0) Os.danger else Os.text)
    FactLine("Hülle", "${report.hullBefore} → ${report.hullAfter} %")
    FactLine("Vorrat", "${report.stockBefore} → ${report.stockAfter} %", tint = if (report.stockAfter < 45) Os.warning else Os.text)
    FactLine("Kosten", report.spent.label().ifBlank { "keine" })
    if (report.security > 0) FactLine("Sicherheit im System", "+${report.security} %", tint = Os.good)
}

/** Four short choices with real consequences, and the staff's own estimate before anything is ordered. */
@Composable
internal fun StaffPlanner(world: WorldState, wanted: EntityId?, model: CampaignViewModel, close: () -> Unit) {
    val fleets = StaffDesk.fleets(world).sortedBy { world.staffTaskOf(it.id) != null || it.voyage != null }
    Stage("Stabsbesprechung", "Auftrag erteilen", Modifier.bleed(top = 16.dp).testTag("staff_planner"), "Aufgabe, Führung, Ziel und Vorgehen", height = 168.dp, media = { SceneBackdrop(SceneArt.Briefing, null, Os.action) })
    if (fleets.isEmpty()) { EmptyStatePanel(Glyphs.Hub, "Kein Verband verfügbar", "Aufträge gehen an Verbände mit Kriegsschiffen, die auf deinen Befehl warten."); return }
    var kindName by rememberSaveable { mutableStateOf(StaffTaskKind.PATROL.name) }
    var fleetId by rememberSaveable { mutableStateOf((fleets.find { it.id == wanted } ?: fleets.first()).id.value) }
    var leaderId by rememberSaveable { mutableStateOf<String?>(null) }
    var targetId by rememberSaveable { mutableStateOf<String?>(null) }
    var approachName by rememberSaveable { mutableStateOf(StaffApproach.SWIFT.name) }
    val kind = StaffTaskKind.valueOf(kindName); val approach = StaffApproach.valueOf(approachName)
    val fleet = fleets.find { it.id.value == fleetId } ?: fleets.first()
    val leaders = remember(world, fleet.id) { StaffDesk.leaders(world, fleet).sortedBy { it.id == world.playerId } }
    val leader = leaders.find { it.id.value == leaderId } ?: leaders.firstOrNull { it.id != world.playerId && StaffDesk.duty(world, it.id).free } ?: world.player
    // The nearest places first, and only those this fleet can really reach.
    val places = remember(world, fleet.id, kind, leader.id) { StaffDesk.targets(world, fleet, kind).mapNotNull { s -> StaffDesk.outlook(world, kind, fleet.id, s.id, leader.id, StaffApproach.SWIFT)?.let { s to it.voyage } }.sortedBy { it.second }.take(5) }
    val target = (places.find { it.first.id.value == targetId } ?: places.firstOrNull())?.first

    Eyebrow("AUFTRAG")
    FilterLine(StaffTaskKind.entries.map { it.label }, kind.label) { label -> kindName = StaffTaskKind.entries.first { it.label == label }.name; targetId = null }
    Caption(kind.brief + if (kind.goods == Resources(0, 0, 0)) "" else " Ladung: ${kind.goods.label()}.")
    if (fleets.size > 1) { Eyebrow("VERBAND"); FilterLine(fleets.map { it.name }, fleet.name) { name -> fleetId = fleets.first { it.name == name }.id.value; targetId = null; leaderId = null } }
    else FactLine("Verband", fleet.name)
    Eyebrow("FÜHRUNG")
    leaders.forEach { p ->
        val duty = StaffDesk.duty(world, p.id)
        val own = p.id == world.playerId
        val active = p.id == leader.id
        Row(Modifier.fillMaxWidth().plate(if (active) Republic.Raised else Republic.Base, edge = if (active) Republic.Blue else Republic.Edge).clickable(role = Role.RadioButton, onClickLabel = "Führung übertragen") { leaderId = p.id.value; targetId = null }
            .semantics { selected = active }.testTag("staff_leader_${if (own) "self" else p.id.value}").heightIn(min = 60.dp).padding(horizontal = Os.m, vertical = Os.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            PersonPortrait(world, p.id, 40)
            Column(Modifier.weight(1f)) {
                Text(if (own) "Du führst selbst" else p.name, style = MaterialTheme.typography.titleSmall, color = Os.text)
                Text(if (own) "Du entscheidest vor Ort über das Vorgehen." else "Führung ${p.skills[Skill.LEADERSHIP]} · Taktik ${p.skills[Skill.TACTICS]} · Stress ${p.condition.stress}", style = Os.note, color = Os.quiet)
            }
            if (!own) Text(duty.text, style = Os.note, color = if (duty.free) Os.good else Os.warning)
        }
    }
    if (leaders.size == 1) Caption("Niemand in deinem Stab darf diesen Verband führen. Besetze eine Stellvertretung, um zu delegieren.")
    Eyebrow("ZIEL")
    if (places.isEmpty()) Caption("Für diese Aufgabe gibt es gerade kein erreichbares Ziel. Der Verband ist unterwegs, gebunden oder ohne Treibstoff.")
    else FilterLine(places.map { "${it.first.name} · ${duration(it.second.toLong())}" }, target?.let { t -> "${t.name} · ${duration(places.first { it.first == t }.second.toLong())}" }.orEmpty()) { label -> targetId = places.first { "${it.first.name} · ${duration(it.second.toLong())}" == label }.first.id.value }
    Eyebrow("VORGEHEN")
    FilterLine(StaffApproach.entries.map { it.label }, approach.label) { label -> approachName = StaffApproach.entries.first { it.label == label }.name }
    Caption(approach.text)

    if (target != null) {
        val order = StaffOrder.Assign(EntityId("cmd.preview"), world.playerId, kind, fleet.id, target.id, leader.id, approach)
        val problem = StaffDesk.check(world, order)
        val outlook = StaffDesk.outlook(world, kind, fleet.id, target.id, leader.id, approach)
        if (outlook != null) Column(Modifier.fillMaxWidth().plate().padding(Os.l).testTag("staff_outlook"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
            Eyebrow("EINSCHÄTZUNG DES STABS")
            FactLine("Dauer mit Rückkehr", "etwa ${duration(outlook.total.toLong())}")
            FactLine("Treibstoff", "${outlook.fuel}")
            if (approach == StaffApproach.SUPPLIED) FactLine("Nachschub", outlook.supply.label().ifBlank { "nicht nötig" })
            target.economy?.let { FactLine("Sicherheit in ${target.name}", "${it.security} %") }
            if (outlook.risks.isEmpty()) Text("Keine besonderen Risiken.", style = Os.body, color = Os.good) else outlook.risks.forEach { Text(it, style = Os.body, color = Os.warning) }
        }
        PrimaryAction(if (leader.id == world.playerId) "Auftrag selbst führen" else "An ${leader.name} übergeben", { model.submitNaval(close) { id, _ -> order.copy(id = id) } }, Modifier.fillMaxWidth().testTag("staff_confirm"), Glyphs.Flag, problem == null && !model.busy,
            problem?.let { staffProblem(it, leader) })
    }
}

private fun staffProblem(problem: Rejection, leader: Person) = when (problem) {
    Rejection.COMMITTED -> "Der Verband ist schon gebunden: durch einen Auftrag, eine Operation oder eine Vollmacht."
    Rejection.ALREADY_EXISTS -> "${leader.name} hat noch einen vereinbarten Dienst mit dir. Verschiebe ihn oder sage ihn ab."
    Rejection.COOLDOWN -> "${leader.name} ist gerade nicht verfügbar."
    Rejection.QUALIFICATIONS -> "${leader.name} hat für diesen Verband kein Mandat."
    Rejection.NOT_PRESENT -> "${leader.name} ist nicht beim Verband."
    Rejection.IN_TRANSIT -> "Der Verband ist unterwegs."
    Rejection.IN_BATTLE -> "Der Verband steht im Gefecht."
    Rejection.INSUFFICIENT_RESOURCES -> "Der Treibstoff auf dem Dienstkonto reicht für den Flug nicht."
    Rejection.QUEUE_FULL -> "Mehr als ${StaffTask.RUNNING} Aufträge gleichzeitig überblickt der Stab nicht."
    else -> rejectionText(problem)
}

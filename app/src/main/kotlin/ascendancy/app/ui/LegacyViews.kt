package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/**
 * The pages of 1.5: folder, staff, sequences, academy, laboratory, works, regional events, civil portfolio and the places aboard. They hang on the five areas that exist.
 * Every figure is read from the campaign, and every closed button says why.
 */
private val full = Modifier.fillMaxWidth()

private fun price(c: Resources?): String? = c?.let { r -> listOfNotNull(r.credits.takeIf { it > 0 }?.let { "${number(it)} Credits" }, r.alloy.takeIf { it > 0 }?.let { "${number(it)} Legierung" }, r.fuel.takeIf { it > 0 }?.let { "${number(it)} Treibstoff" }).joinToString(" · ").ifEmpty { "kostenlos" } }

private fun DossierDesk.Line.detail(): Detail? = when (kind) {
    DossierDesk.Kind.DUTY -> Detail(DetailKind.MATTER, EntityId("DUTY")); DossierDesk.Kind.DATE, DossierDesk.Kind.MEETING -> Detail(DetailKind.PLAN); DossierDesk.Kind.STAFF_TASK -> Detail(DetailKind.STAFF_TASK, id)
    DossierDesk.Kind.SEQUENCE -> Detail(DetailKind.SEQUENCE, id); DossierDesk.Kind.OPERATION -> Detail(DetailKind.OPERATION, id); DossierDesk.Kind.CHAIN -> Detail(DetailKind.CHAIN, id); DossierDesk.Kind.PROJECT -> Detail(DetailKind.PORTFOLIO)
    DossierDesk.Kind.YARD -> Detail(DetailKind.YARD, id); DossierDesk.Kind.SCHOOL -> Detail(DetailKind.TRAINING, id); DossierDesk.Kind.PERSON -> Detail(DetailKind.PERSON, id); DossierDesk.Kind.SHIP -> Detail(DetailKind.SHIP, id)
    DossierDesk.Kind.REPORT -> Detail(DetailKind.BATTLE, id); DossierDesk.Kind.WORK -> Detail(DetailKind.WORKS, id); DossierDesk.Kind.OFFICE -> Detail(DetailKind.OFFICE)
}

// ---- folder ---------------------------------------------------------------------------------------------------------

@Composable
internal fun DossierRow(world: WorldState, open: (Detail) -> Unit) { val f = remember(world) { DossierDesk.of(world) }
    OsRow("Dienstmappe", listOfNotNull(if (f.waiting.isNotEmpty()) "${f.waiting.size} ${if (f.waiting.size == 1) "Entscheidung" else "Entscheidungen"}" else null, if (f.running.isNotEmpty()) "${f.running.size} laufend" else null, if (f.dates.isNotEmpty()) "${f.dates.size} ${if (f.dates.size == 1) "Termin" else "Termine"}" else null).joinToString(" · ").ifEmpty { "Termine, Aufträge, Bestellungen und Ausfälle" },
        Modifier.testTag("open_dossier"), state = if (f.clashes.isNotEmpty()) "Überschneidung" else null, tint = Os.warning, lead = { SignThumb(Glyphs.Folder) }) { open(Detail(DetailKind.DOSSIER)) } }

@Composable
internal fun DossierFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) { val f = remember(world) { DossierDesk.of(world) }
    Column(full.testTag("dossier"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow(galacticDate(world.hour)); Text(if (f.free == 0) "Der Tag ist voll" else "Heute noch ${f.free} Stunden frei", Modifier.testTag("dossier_free"), style = MaterialTheme.typography.headlineMedium, color = Os.text) }
        f.clashes.forEach { Text(it, full.testTag("dossier_clash"), style = Os.body, color = Os.warning) }
        @Composable fun part(title: String, lines: List<DossierDesk.Line>, tint: Color = Os.action, action: String? = null, go: () -> Unit = {}) { if (lines.isNotEmpty() || action != null) Column { OsSection(title, action = action, onAction = go)
            lines.forEach { l -> OsRow(l.title, l.note, Modifier.testTag("dossier_${l.kind.name.lowercase()}"), state = l.state, tint = if (l.urgent) Os.danger else tint, lines = 3) { l.detail()?.let(open) } } } }
        part("Wartet auf dich", f.waiting)
        part("Termine bis übermorgen", f.dates, action = "Dienstplan") { open(Detail(DetailKind.PLAN)) }
        if (f.dates.isEmpty()) Caption("Nichts eingetragen. Im Dienstplan kannst du dich verabreden oder Dienst ansetzen.")
        part("Läuft", f.running)
        part("Bestellt und im Bau", f.orders)
        part("Nicht verfügbar", f.missing, Os.warning)
        f.report?.let { part("Letztes Gefecht", listOf(it), Os.quiet) }
        if (OfficeDesk.needed(world)) OsRow("Vorschläge deines Stabs", "${world.legacy.office.size} von ${OfficePost.entries.size} Posten besetzt", Modifier.testTag("dossier_office"), lead = { SignThumb(Glyphs.Badge) }) { open(Detail(DetailKind.OFFICE)) }
        if (f.running.isEmpty() && f.waiting.isEmpty()) Caption("Kein Auftrag läuft und niemand wartet auf eine Entscheidung.")
    } }

// ---- staff ----------------------------------------------------------------------------------------------------------

private fun OfficePost.sign() = when (this) { OfficePost.XO -> Glyphs.Badge; OfficePost.OPERATIONS -> Glyphs.Crosshair; OfficePost.LOGISTICS -> Glyphs.Fuel; OfficePost.RECON -> Glyphs.Sensors; OfficePost.TRAINING -> Glyphs.Layers }

@Composable
internal fun OfficeFile(world: WorldState, post: OfficePost?, model: CampaignViewModel, open: (Detail) -> Unit) = Column(full.testTag("office_file"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
    if (!OfficeDesk.needed(world)) { Caption("Einen Stab hat nur, wer Schiffe, Truppen oder Werften führt."); return@Column }
    if (post == null) { Text("Fünf Leute, die mitdenken", style = MaterialTheme.typography.headlineMedium, color = Os.text); Caption("Jeder Posten liest seinen Teil der Lage und schlägt echte Befehle vor. Ausgeführt wird nur, was du freigibst.")
        Column { OfficePost.entries.forEach { p -> val seat = OfficeDesk.seat(world, p)
            OsRow(p.label, (seat?.let { world.peopleById[it.personId]?.name } ?: "Unbesetzt") + "\n" + remember(world, p) { OfficeDesk.report(world, p) }, Modifier.testTag("post_${p.name}"), state = if (seat?.delegated == true) "Vollmacht" else null, tint = Os.good, lines = 4,
                lead = { if (seat != null) PersonPortrait(world, seat.personId, 48) else SignThumb(p.sign(), Os.quiet) }) { open(Detail(DetailKind.OFFICE, EntityId(p.name))) } } }
        return@Column }
    val seat = OfficeDesk.seat(world, post); val person = seat?.let { world.peopleById[it.personId] }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
        if (person != null) PersonPortrait(world, person.id, 72) else SignThumb(post.sign(), Os.quiet)
        Column(Modifier.weight(1f)) { Eyebrow(post.label.uppercase()); Text(person?.name ?: "Unbesetzt", style = MaterialTheme.typography.headlineMedium, color = Os.text)
            Caption(if (person != null) "${post.skill.label} ${person.skills[post.skill]}" + (OfficeDesk.absent(world, seat)?.let { " · $it" } ?: "") else post.task) } }
    Text(remember(world, post) { OfficeDesk.report(world, post) }, Modifier.testTag("post_report"), style = MaterialTheme.typography.bodyLarge, color = Os.text)
    val list = remember(world, post) { OfficeDesk.proposals(world, post) }
    Column(verticalArrangement = Arrangement.spacedBy(Os.m)) { OsSection(if (post == OfficePost.RECON) "Was bekannt ist" else "Vorschläge")
        if (list.isEmpty()) Caption(if (post == OfficePost.RECON) "In Reichweite deiner Verbände steht zurzeit kein Gegner." else "Zurzeit ist nichts zu tun.")
        list.forEachIndexed { i, p -> val order = p.order
            if (order == null) OsRow(p.title, p.why, Modifier.testTag("proposal_$i"), lines = 3, lead = { SignThumb(post.sign()) }) { when (p.place) { DeskPlace.FLEET -> open(Detail(DetailKind.FLEET, p.target)); DeskPlace.PERSON -> open(Detail(DetailKind.PERSON, p.target)); DeskPlace.SYSTEM -> open(Detail(DetailKind.SYSTEM, p.target)); DeskPlace.TASK_PLAN -> open(Detail(DetailKind.STAFF_PLAN, p.target)); else -> Unit } }
            else Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.s)) { Text(p.title, style = Os.title, color = Os.text); Text(p.why, style = Os.body, color = Os.quiet); price(p.cost)?.let { Caption(it) }
                val label = if (post == OfficePost.TRAINING) "Übung ansetzen" else "Freigeben"
                key(world.hour, p.title) { if (i == 0) PrimaryAction(label, { if (post == OfficePost.TRAINING) open(Detail(DetailKind.ACADEMY, p.target)) else model.submit { id, _ -> order(id) } }, full.testTag("proposal_$i"), Glyphs.Check, !model.busy)
                    else SecondaryAction(label, { if (post == OfficePost.TRAINING) open(Detail(DetailKind.ACADEMY, p.target)) else model.submit { id, _ -> order(id) } }, full.testTag("proposal_$i"), enabled = !model.busy) } } } }
    if (seat != null && post != OfficePost.RECON && post != OfficePost.TRAINING) Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        OsRow("Selbst entscheiden lassen", "Einmal am Tag der erste Vorschlag, höchstens ${number(OfficeSeat.BUDGET)} Credits in der Woche. Diese Woche ausgegeben: ${number(seat.spent)}.", Modifier.testTag("post_delegate"), value = if (seat.delegated) "An" else "Aus", chosen = seat.delegated, lines = 4) { model.submit { id, actor -> LegacyOrder.Entrust(id, actor, post, !seat.delegated) } }
        seat.log.asReversed().take(4).forEach { FactLine(ChatDesk.moment(world, it.hour).takeIf { _ -> it.hour >= world.hour } ?: timestamp(it.hour), it.text) } }
    val people = remember(world, post) { OfficeDesk.candidates(world, post).take(6) }
    Disclosure(if (seat == null) "Posten besetzen" else "Anders besetzen", if (people.isEmpty()) "Niemand kommt infrage" else "${people.size} kommen infrage", "post_pick", open = seat == null) { people.forEach { p ->
        OsRow(p.name, "${p.duty.substringBefore(" · ")} · ${post.skill.label} ${p.skills[post.skill]}", Modifier.testTag("pick_${p.id.value}"), lead = { PersonPortrait(world, p.id, 44) }) { model.submit { id, actor -> LegacyOrder.Appoint(id, actor, post, p.id) } } }
        if (seat != null) QuietAction("Posten freigeben", !model.busy, Modifier.testTag("post_clear")) { model.submit { id, actor -> LegacyOrder.Appoint(id, actor, post, null) } } }
    if (person != null) FileLink("Akte öffnen", person.duty, Glyphs.Badge) { open(Detail(DetailKind.PERSON, person.id)) }
}

// ---- sequences -----------------------------------------------------------------------------------------------------

@Composable
internal fun SequencePlanner(world: WorldState, chosen: EntityId?, model: CampaignViewModel, close: () -> Unit) {
    val fleets = remember(world) { StaffDesk.fleets(world) }
    if (fleets.isEmpty()) { Caption("Eine Einsatzfolge braucht einen Verband mit Kriegsschiffen, der auf deinen Befehl wartet."); return }
    var fleetId by rememberSaveable { mutableStateOf((fleets.find { it.id == chosen } ?: fleets.first()).id.value) }; val fleet = fleets.find { it.id.value == fleetId } ?: fleets.first()
    val leaders = remember(world, fleet.id) { StaffDesk.leaders(world, fleet) }; var leaderId by rememberSaveable(fleetId) { mutableStateOf((leaders.firstOrNull { it.id != world.playerId } ?: leaders.first()).id.value) }
    var name by rememberSaveable { mutableStateOf("Rundflug ${world.hour / 24 + 1}") }; var stages by rememberSaveable { mutableStateOf(listOf<String>()) }; var kind by rememberSaveable { mutableStateOf(StaffTaskKind.PATROL.name) }; var wait by rememberSaveable { mutableStateOf("Sofort") }
    val list = stages.map { it.split('|').let { (k, t) -> SequenceStage(StaffTaskKind.valueOf(k), EntityId(t)) } }
    val begin = world.hour + when (wait) { "Morgen früh" -> (24 - world.hour % 24) + 6; "In drei Tagen" -> 72L; else -> 0L }
    val order = LegacyOrder.PlanSequence(EntityId("cmd.preview"), world.playerId, name, fleet.id, EntityId(leaderId), list, begin)
    Column(full.testTag("sequence_plan"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        Text("Mehrere Einsätze nacheinander", style = MaterialTheme.typography.headlineMedium, color = Os.text); Caption("Der Verband kehrt nach jedem Schritt heim, füllt auf und bricht wieder auf. Scheitert einer, hält die Folge an und fragt dich.")
        PremiumTextField(name, { name = it.take(40) }, "Name der Folge", full.testTag("sequence_name"))
        if (fleets.size > 1) Column { OsSection("Verband"); FilterLine(fleets.map { it.name }, fleet.name) { n -> fleetId = fleets.first { it.name == n }.id.value; stages = emptyList() } }
        Column { OsSection("Führung"); FilterLine(leaders.take(5).map { if (it.id == world.playerId) "Du selbst" else it.name }, leaders.find { it.id.value == leaderId }?.let { if (it.id == world.playerId) "Du selbst" else it.name }.orEmpty()) { n -> leaderId = (if (n == "Du selbst") world.playerId else leaders.first { it.name == n }.id).value } }
        Column { OsSection("Schritte", note = "${list.size} von ${OperationSequence.STAGES}")
            list.forEachIndexed { i, s -> val view = remember(world, s, leaderId) { StaffDesk.outlook(world, s.kind, fleet.id, s.target, EntityId(leaderId), s.approach) }
                OsRow("${i + 1}. ${s.kind.label}: ${world.system(s.target).name}", view?.let { "Rund ${(it.total + 12) / 24} Tage, ${number(it.fuel)} Treibstoff" } ?: "Zurzeit nicht erreichbar", Modifier.testTag("stage_$i"), state = "Entfernen", tint = Os.quiet) { stages = stages.filterIndexed { n, _ -> n != i } } }
            if (list.isEmpty()) Caption("Noch kein Schritt. Wähle eine Aufgabe und dann das Ziel.") }
        if (list.size < OperationSequence.STAGES) Column { OsSection("Schritt hinzufügen"); FilterLine(StaffTaskKind.entries.map { it.label }, StaffTaskKind.valueOf(kind).label) { l -> kind = StaffTaskKind.entries.first { it.label == l }.name }; Caption(StaffTaskKind.valueOf(kind).brief, Modifier.padding(vertical = Os.s))
            val targets = remember(world, fleet.id, kind) { StaffDesk.targets(world, fleet, StaffTaskKind.valueOf(kind)).mapNotNull { s -> StaffDesk.outlook(world, StaffTaskKind.valueOf(kind), fleet.id, s.id, world.playerId, StaffApproach.SUPPLIED)?.let { s to it.total } }.sortedBy { it.second }.take(8) }
            if (targets.isEmpty()) Caption("Für diese Aufgabe gibt es gerade kein Ziel.")
            targets.forEach { (s, hours) -> OsRow(s.name, "${s.region} · Sicherheit ${s.economy?.security ?: "–"} %", Modifier.testTag("target_${s.id.value}"), value = "${(hours + 12) / 24} Tg.") { stages = stages + "$kind|${s.id.value}" } } }
        Column { OsSection("Beginn"); FilterLine(listOf("Sofort", "Morgen früh", "In drei Tagen"), wait) { wait = it } }
        val block = remember(world, order) { LegacyDesk.block(world, order) }
        PrimaryAction("Einsatzfolge befehlen", { model.submitNaval(close) { id, actor -> order.copy(id = id, actor = actor) } }, full.testTag("sequence_go"), Glyphs.Flag, block == null && !model.busy, block)
    } }

@Composable
internal fun SequenceFile(world: WorldState, s: OperationSequence, model: CampaignViewModel, open: (Detail) -> Unit) = Column(full.testTag("sequence_file"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
    Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow(s.state.label.uppercase(), if (s.state == SequenceState.HALTED) Os.warning else Os.action); Text(s.name, style = MaterialTheme.typography.headlineMedium, color = Os.text); if (s.reason.isNotBlank()) Text(s.reason, style = MaterialTheme.typography.bodyLarge, color = Os.text) }
    if (s.state == SequenceState.HALTED) Column(verticalArrangement = Arrangement.spacedBy(Os.s)) { SequenceStep.entries.forEachIndexed { i, step -> val order = LegacyOrder.SteerSequence(EntityId("cmd.preview"), world.playerId, s.id, step); val block = LegacyDesk.block(world, order)
        if (i == 0) PrimaryAction(step.label, { model.submit { id, actor -> order.copy(id = id, actor = actor) } }, full.testTag("sequence_${step.name}"), enabled = block == null && !model.busy, disabledReason = block)
        else SecondaryAction(step.label, { model.submit { id, actor -> order.copy(id = id, actor = actor) } }, full.testTag("sequence_${step.name}"), enabled = block == null && !model.busy, disabledReason = block) } }
    Column { OsSection("Schritte"); s.stages.forEachIndexed { i, x -> OsRow("${i + 1}. ${x.kind.label}: ${world.system(x.target).name}", x.approach.label, state = x.outcome?.label ?: if (i == s.index && s.open) "Aktuell" else null, tint = when (x.outcome) { StaffOutcome.SUCCESS -> Os.good; StaffOutcome.PARTIAL -> Os.warning; null -> Os.action; else -> Os.danger }) { x.task?.let { open(Detail(DetailKind.STAFF_TASK, it)) } ?: open(Detail(DetailKind.SYSTEM, x.target)) } } }
    world.fleetsById[s.fleetId]?.let { FileLink(it.name, "Unter ${if (s.leaderId == world.playerId) "deiner Führung" else world.peopleById[s.leaderId]?.name}", Glyphs.Hub) { open(Detail(DetailKind.FLEET, it.id)) } }
    if (s.state == SequenceState.WAITING || s.state == SequenceState.RUNNING) QuietAction("Folge nach diesem Schritt beenden", !model.busy, Modifier.testTag("sequence_stop")) { model.submit { id, actor -> LegacyOrder.SteerSequence(id, actor, s.id, SequenceStep.STOP) } }
}

// ---- academy and laboratory ----------------------------------------------------------------------------------------

@Composable
internal fun AcademyFile(world: WorldState, chosen: EntityId?, model: CampaignViewModel, open: (Detail) -> Unit) {
    val fleets = remember(world) { StaffDesk.fleets(world) }
    Column(full.testTag("academy"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        Text("Üben, ohne ein Schiff zu verlieren", style = MaterialTheme.typography.headlineMedium, color = Os.text); Caption("Gekämpft wird nach denselben Regeln wie im Ernstfall, aber auf einer Kopie. In der Kampagne bleiben ${DrillRecord.HOURS} Stunden, ${number(DrillRecord.COST)} Credits und das, was die Besatzungen gelernt haben.")
        if (fleets.isEmpty()) Caption("Du führst zurzeit keinen Verband. Im Gefechtslabor kannst du trotzdem frei ausprobieren.")
        else { var fleetId by rememberSaveable { mutableStateOf((fleets.find { it.id == chosen } ?: fleets.first()).id.value) }; val fleet = fleets.find { it.id.value == fleetId } ?: fleets.first(); var kind by rememberSaveable { mutableStateOf(DrillKind.DUEL) }; var level by rememberSaveable { mutableStateOf(DrillLevel.REGULAR) }
            if (fleets.size > 1) Column { OsSection("Verband"); FilterLine(fleets.map { it.name }, fleet.name) { n -> fleetId = fleets.first { it.name == n }.id.value } }
            Column { OsSection("Übung"); DrillKind.entries.forEach { OsRow(it.label, it.brief, Modifier.testTag("drill_${it.name}"), chosen = kind == it) { kind = it } } }
            Column { OsSection("Schwierigkeit"); FilterLine(DrillLevel.entries.map { it.label }, level.label) { l -> level = DrillLevel.entries.first { it.label == l } }; Caption("Der Übungsgegner ist etwa ${level.strength} % so stark wie dein Verband. Lerngewinn ${level.gain}, bei Erfolg einer mehr.", Modifier.padding(top = Os.s)) }
            val block = remember(world, fleet.id, kind) { DrillDesk.block(world, fleet.id, kind) }
            Column(verticalArrangement = Arrangement.spacedBy(Os.s)) { PrimaryAction("Selbst führen", { model.beginExercise(fleet.id, kind, level) }, full.testTag("drill_lead"), Glyphs.Crosshair, block == null && !model.busy, block)
                if (block == null) SecondaryAction("Vom Stab führen lassen", { model.submit { id, actor -> LegacyOrder.Drill(id, actor, fleet.id, kind, level) } }, full.testTag("drill_staff"), Glyphs.FastForward, !model.busy) } }
        val past = world.legacy.drills.asReversed(); if (past.isNotEmpty()) Column { OsSection("Auswertung")
            past.take(3).forEach { r -> Column(full.padding(vertical = Os.s).testTag("drill_result"), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Row { Text("${r.kind.label} · ${r.fleetName}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Os.text); Text(if (r.won) "Ziel erreicht" else "Ziel verfehlt", style = Os.note, color = if (r.won) Os.good else Os.warning) }
                Text("Rumpf ${r.ownHull} zu ${r.enemyHull} % nach ${r.seconds / 60}:${"%02d".format(r.seconds % 60)} min, ${r.level.label.lowercase()}${if (r.led) ", von dir geführt" else ""}", style = Os.note, color = Os.quiet); Text(r.lesson, style = Os.body, color = Os.text); RepublicHairline() } }
            if (past.size > 3) Disclosure("Frühere Übungen", "${past.size - 3}", "drill_past") { past.drop(3).forEach { FactLine("${it.fleetName}, ${it.kind.label}", if (it.won) "erreicht" else "verfehlt") } } }
        OsRow("Gefechtslabor", "Zwei frei gewählte Seiten, ohne Folgen für die Kampagne", Modifier.testTag("open_laboratory"), lead = { SignThumb(Glyphs.Adjust) }) { open(Detail(DetailKind.LABORATORY)) }
    } }

@Composable
internal fun LaboratoryFile(world: WorldState, model: CampaignViewModel) {
    var blue by rememberSaveable { mutableStateOf(listOf("hull.arquitens", "hull.arquitens")) }; var red by rememberSaveable { mutableStateOf(listOf("hull.munificent", "hull.munificent")) }
    @Composable fun side(title: String, list: List<String>, tag: String, change: (List<String>) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Os.s)) { OsSection(title, note = "${list.size} von ${DrillDesk.LAB}")
        NavalCatalog.profiles.values.filter { it.cargo < 12 || it.hull.id.value in list }.forEach { p -> val n = list.count { it == p.hull.id.value }
            Row(full.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(p.hull.name, Modifier.weight(1f), style = Os.body, color = if (n > 0) Os.text else Os.quiet)
                IconButton({ change(list - p.hull.id.value) }, Modifier.size(48.dp).testTag("${tag}_less_${p.hull.id.value}"), enabled = n > 0) { Icon(Glyphs.Remove, "${p.hull.name} weniger", tint = if (n > 0) Os.action else Os.quiet) }
                Text("$n", style = MaterialTheme.typography.titleMedium, color = Os.text)
                IconButton({ change(list + p.hull.id.value) }, Modifier.size(48.dp).testTag("${tag}_more_${p.hull.id.value}"), enabled = list.size < DrillDesk.LAB) { Icon(Glyphs.Add, "${p.hull.name} mehr", tint = Os.action) } } } }
    fun count(l: List<String>) = l.groupingBy(::EntityId).eachCount()
    Column(full.testTag("laboratory"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        Text("Was wäre, wenn", style = MaterialTheme.typography.headlineMedium, color = Os.text); Caption("Jede Klasse, beide Seiten. Träger bringen ihre Staffeln mit. Jeder Versuch hat einen eigenen Startwert, gleiche Seiten enden also nicht immer gleich.")
        val ready = blue.isNotEmpty() && red.isNotEmpty()
        PrimaryAction("Gefecht führen", { model.beginTrial(count(blue), count(red), true) }, full.testTag("lab_lead"), Glyphs.Crosshair, ready && !model.busy, if (ready) null else "Beide Seiten brauchen mindestens ein Schiff.")
        SecondaryAction("Nur das Ergebnis", { model.beginTrial(count(blue), count(red), false) }, full.testTag("lab_result_only"), Glyphs.FastForward, ready && !model.busy)
        model.trial?.let { s -> Column(full.plate().padding(Os.l).testTag("lab_result"), verticalArrangement = Arrangement.spacedBy(Os.s)) { Eyebrow("ERGEBNIS"); Text(if (DrillDesk.won(s)) "Blau behält den Raum" else "Rot behält den Raum", style = Os.title, color = Os.text); Caption("Rumpf ${DrillDesk.hull(s, true)} zu ${DrillDesk.hull(s, false)} % nach ${s.tick / 600}:${"%02d".format(s.tick / 10 % 60)} min"); Text(DrillDesk.lesson(s), style = Os.body, color = Os.text)
            BattleCurve(s.curve, s.playerAttacks, s.marks) } }
        side("Blau, deine Seite", blue, "blue") { blue = it }; side("Rot, der Gegner", red, "red") { red = it }
    } }

/** Hull of both sides over the length of the battle, and the moments that mattered. Points are the ones the battle has written down itself. */
@Composable
internal fun BattleCurve(curve: List<CurvePoint>, attacker: Boolean, marks: List<BattleMark>) {
    if (curve.size < 2) return
    val last = curve.last().tick.coerceAtLeast(1); val own = curve.map { if (attacker) it.attackerHull else it.defenderHull }; val foe = curve.map { if (attacker) it.defenderHull else it.attackerHull }
    val line = Republic.Hairline; val a = Republic.Navy; val b = Republic.Red
    Column(full.testTag("battle_curve"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Os.l)) { Presence("Eigener Rumpf ${own.last()} %", a); Presence("Gegner ${foe.last()} %", b) }
        Canvas(full.height(112.dp).semantics { contentDescription = "Verlauf: eigener Rumpf von ${own.first()} auf ${own.last()} Prozent, Gegner von ${foe.first()} auf ${foe.last()} Prozent" }) {
            fun at(tick: Int, value: Int) = Offset(size.width * tick / last, size.height * (1f - value.coerceIn(0, 100) / 100f))
            for (share in listOf(0f, 0.5f, 1f)) drawLine(line, Offset(0f, size.height * share), Offset(size.width, size.height * share), 0.75.dp.toPx())
            marks.filter { it.kind == MarkKind.DESTROYED || it.kind == MarkKind.SYSTEM_OUT }.forEach { drawLine(Republic.Amber.copy(alpha = 0.35f), Offset(at(it.tick, 0).x, 0f), Offset(at(it.tick, 0).x, size.height), 1.dp.toPx()) }
            for ((values, tint) in listOf(foe to b, own to a)) { val path = Path(); values.forEachIndexed { i, v -> at(curve[i].tick, v).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }; drawPath(path, tint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        Row { Caption("0:00", Modifier.weight(1f)); Caption("${last / 600}:${"%02d".format(last / 10 % 60)} min") }
    } }

/** What to do after a battle, as orders that can be given at once. The same proposals the logistics officer makes, for the fleets that were there. */
@Composable
internal fun Aftercare(world: WorldState, report: BattleReport, model: CampaignViewModel, open: (Detail) -> Unit) {
    val fleets = (report.attackerFleetIds + report.defenderFleetIds).filter { id -> world.fleetsById[id]?.let { world.attended(it) } == true }.toSet(); if (fleets.isEmpty()) return
    val names = fleets.mapNotNull { world.fleetsById[it]?.name }; val wings = fleets.flatMap { world.fleetSquadrons(it) }.map { it.name }
    val list = remember(world, report.id) { (OfficeDesk.proposals(world, OfficePost.LOGISTICS) + OfficeDesk.proposals(world, OfficePost.XO)).filter { p -> names.any { it in p.title } || wings.any { it in p.title } } }
    val away = fleets.mapNotNull { world.fleetsById[it] }.filter { f -> world.system(f.systemId).controllerId != f.factionId && f.voyage == null }
    // Ships that cannot jump hold the whole fleet. The crew can help itself, so this comes first.
    val stuck = remember(world, report.id) { away.flatMap { world.warships(it.id) }.filter { !it.canJump && !world.inRepair(it) && world.activeEmergencyOrderFor(it.id) == null } }
    if (list.isEmpty() && away.isEmpty()) return
    Column(Modifier.testTag("aftercare"), verticalArrangement = Arrangement.spacedBy(Os.s)) { OsSection("Folgeschritte")
        stuck.forEach { ship -> val quote = remember(world, ship.id) { EmergencyRepairDesk.quoteOnboardRepair(world, world.playerId, ship.id) }; val plan = (quote as? Quote.Available)?.value
            Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) { Text("${ship.name} kann nicht springen und hält den Verband hier fest." + if (plan == null) " An Bord fehlt etwas für eine Notreparatur. In der Schiffsakte stehen die anderen Wege." else "", style = Os.body, color = Os.quiet)
                if (plan != null) SecondaryAction("Notreparatur an Bord · ${plan.hours} Std. · ${price(plan.cost)}", { model.submit { id, actor -> EmergencyCommand.StartRepair(id, actor, ship.id, plan.kind) } }, full.testTag("aftercare_jump_${ship.id.value}"), enabled = !model.busy)
                else SecondaryAction("Schiffsakte öffnen", { open(Detail(DetailKind.SHIP, ship.id)) }, full.testTag("aftercare_ship_${ship.id.value}")) } }
        list.forEachIndexed { i, p -> val order = p.order; if (order == null) OsRow(p.title, p.why, lines = 3) { p.target?.let { open(Detail(DetailKind.FLEET, it)) } } else key(world.hour, p.title) { Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) { Text(p.why, style = Os.body, color = Os.quiet); SecondaryAction("${p.title} · ${price(p.cost)}", { model.submit { id, _ -> order(id) } }, full.testTag("aftercare_$i"), Glyphs.Construction, !model.busy) } } }
        away.forEach { f -> OsRow("${f.name} nach Hause führen", "Über ${world.system(f.systemId).name} gibt es keine eigene Werft.", Modifier.testTag("aftercare_home"), lead = { SignThumb(Glyphs.AltRoute) }) { open(Detail(DetailKind.FLEET, f.id)) } } }
}

// ---- templates ------------------------------------------------------------------------------------------------------

@Composable
internal fun TemplateSection(world: WorldState, fleet: Fleet, model: CampaignViewModel) { var name by rememberSaveable(fleet.id.value) { mutableStateOf(fleet.name.take(FleetTemplate.NAME)) }; var pick by rememberSaveable(fleet.id.value) { mutableStateOf<String?>(null) }
    Column(full.testTag("templates"), verticalArrangement = Arrangement.spacedBy(Os.s)) { OsSection("Vorlagen", note = if (world.legacy.templates.isEmpty()) null else "${world.legacy.templates.size}")
        Caption("Eine Vorlage merkt sich, wie ein Verband aussehen soll. Fehlt später etwas, siehst du es hier und kannst es verlegen oder bestellen.")
        world.legacy.templates.forEach { t -> val here = pick == t.id.value; val gaps = remember(world, t, fleet.id) { TemplateDesk.gaps(world, t, fleet.id) }; val lack = gaps.sumOf { (it.wanted - it.have).coerceAtLeast(0) }
            OsRow(t.name, t.ships.entries.joinToString { "${it.value}× ${world.hull(it.key).name}" }, Modifier.testTag("template_${t.id.value}"), state = if (lack == 0) "Vollständig" else "$lack fehlen", tint = if (lack == 0) Os.good else Os.warning, chosen = here) { pick = if (here) null else t.id.value }
            if (here) Column(Modifier.padding(start = Os.l), verticalArrangement = Arrangement.spacedBy(Os.s)) { gaps.forEach { FactLine(world.hull(it.hull).name, "${it.have} von ${it.wanted}", tint = if (it.have < it.wanted) Os.warning else Os.text) }
                val move = remember(world, t, fleet.id) { TemplateDesk.transfer(world, t, fleet.id) }; val build = remember(world, t, fleet.id) { TemplateDesk.build(world, t, fleet.id) }
                if (move != null) SecondaryAction("${world.ships.first { it.id in move.ships }.name} von ${world.fleet(move.source).name} übernehmen", { model.submit { id, actor -> move.copy(id = id, actor = actor) } }, full.testTag("template_transfer"), Glyphs.AltRoute, !model.busy)
                if (build != null) SecondaryAction("${world.hull(build.first.hull).name} bestellen · ${price(build.second.cost)}, ${duration(build.second.hours.toLong())}", { model.submit { id, actor -> build.first.copy(id = id, actor = actor) } }, full.testTag("template_build"), Glyphs.Construction, !model.busy)
                if (lack > 0 && move == null && build == null) Caption("Zurzeit kann weder verlegt noch gebaut werden. Es fehlen eine passende Werft, Mittel oder ein freier Platz.")
                QuietAction("Vorlage löschen", !model.busy) { model.submit { id, actor -> LegacyOrder.DropTemplate(id, actor, t.id) } } } }
        val order = LegacyOrder.KeepTemplate(EntityId("cmd.preview"), world.playerId, fleet.id, name); val block = LegacyDesk.block(world, order)
        PremiumTextField(name, { name = it.take(FleetTemplate.NAME) }, "Name der Vorlage", full.testTag("template_name"))
        SecondaryAction("${fleet.name} als Vorlage merken", { model.submit { id, actor -> order.copy(id = id, actor = actor) } }, full.testTag("template_keep"), Glyphs.BookmarkBorder, block == null && !model.busy, block)
    } }

// ---- works ----------------------------------------------------------------------------------------------------------

@Composable
internal fun WorksFile(world: WorldState, system: EntityId?, model: CampaignViewModel, open: (Detail) -> Unit) { val places = remember(world) { WorksDesk.places(world) }; var chosen by rememberSaveable { mutableStateOf((places.find { it.id == system } ?: places.firstOrNull())?.id?.value) }; val place = places.find { it.id.value == chosen } ?: places.firstOrNull()
    Column(full.testTag("works"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        if (place == null) { Caption("Ausbauen kannst du Orte, an denen du eine Werft oder Ausbildungsstätte leitest."); return@Column }
        Text("Ausbau ${place.name}", style = MaterialTheme.typography.headlineMedium, color = Os.text)
        if (places.size > 1) FilterLine(places.map { it.name }, place.name) { n -> chosen = places.first { it.name == n }.id.value }
        place.economy?.let { e -> Row(horizontalArrangement = Arrangement.spacedBy(Os.l)) { GaugeLine("Ausbau", e.infrastructure, Modifier.weight(1f)); GaugeLine("Sicherheit", e.security, Modifier.weight(1f)) } }
        val here = WorksDesk.at(world, place.id); if (here.isNotEmpty()) Column { OsSection("Vorhanden", note = "${here.size} von ${BaseWork.PER_SYSTEM}")
            here.forEach { x -> Column(full.padding(vertical = Os.s), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Row { Text(x.kind.label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Os.text); Text(if (x.state == WorkState.BUILDING) "fertig in ${duration(x.readyHour - world.hour)}" else x.state.label, style = Os.note, color = if (x.state == WorkState.RESTING) Os.warning else if (x.state == WorkState.RUNNING) Os.good else Os.action) }
                if (x.state == WorkState.BUILDING) Gauge((100 * (world.hour - x.startHour) / (x.readyHour - x.startHour).coerceAtLeast(1)).toInt().coerceIn(0, 100), full)
                Caption(if (x.state == WorkState.RESTING) "Ruht, weil der Unterhalt von ${number(x.kind.upkeep)} Credits in der Woche nicht bezahlt werden konnte." else "${x.kind.effect} Unterhalt ${number(x.kind.upkeep)} Credits in der Woche.")
                QuietAction(if (x.state == WorkState.BUILDING) "Bau abbrechen, die Hälfte kommt zurück" else "Schließen", !model.busy, Modifier.testTag("work_close_${x.kind.name}")) { model.submit { id, actor -> LegacyOrder.Close(id, actor, x.id) } } } } }
        Column { OsSection("Möglich"); WorkKind.entries.filter { k -> here.none { it.kind == k } }.forEach { k -> val block = remember(world, k, place.id) { WorksDesk.block(world, k, place.id) }; var ask by rememberSaveable(k.name, place.id.value) { mutableStateOf(false) }
            OsRow(k.label, k.effect, Modifier.testTag("work_${k.name}"), value = "${k.days} Tg.", chosen = ask, lines = 3) { ask = !ask }
            if (ask) Column(Modifier.padding(vertical = Os.s), verticalArrangement = Arrangement.spacedBy(Os.xs)) { FactLine("Kosten", price(k.cost).orEmpty()); FactLine("Unterhalt je Woche", "${number(k.upkeep)} Credits"); SecondaryAction("Bauen", { model.submit { id, actor -> LegacyOrder.Build(id, actor, k, place.id) }; ask = false }, full.testTag("work_build_${k.name}"), Glyphs.Construction, block == null && !model.busy, block) } } }
        FileLink(place.name, "Systemakte", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, place.id)) }
    } }

// ---- regional events -----------------------------------------------------------------------------------------------

@Composable
internal fun ChainFile(world: WorldState, c: RegionalChain, model: CampaignViewModel, open: (Detail) -> Unit) = Column(full.testTag("chain_file"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
    val art = AssetId(c.placeId.value).takeIf { ascendancy.app.art.hasArtwork(it) }
    if (art != null) Stage("${c.kind.label} · ${world.system(c.placeId).name}", RegionDesk.title(world, c), Modifier.bleed(top = 16.dp), height = 200.dp, media = { PlaceBackdrop(art, Republic.Metal) }) else { Eyebrow("${c.kind.label.uppercase()} · ${world.system(c.placeId).name.uppercase()}"); Text(RegionDesk.title(world, c), style = MaterialTheme.typography.headlineMedium, color = Os.text) }
    if (c.steps.isEmpty()) Text(RegionDesk.lead(world, c), style = MaterialTheme.typography.bodyLarge, color = Os.text)
    c.steps.forEach { s -> Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow("${timestamp(s.hour)} · ${s.choice}".uppercase(), if (s.good) Os.good else Os.warning); Text(s.text, style = MaterialTheme.typography.bodyLarge, color = Os.text) } }
    if (c.open) Column(verticalArrangement = Arrangement.spacedBy(Os.m)) { OsSection(RegionDesk.stageTitle(world, c), note = if (c.asks) "noch ${duration(c.untilHour - world.hour)}" else null)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) { PersonPortrait(world, c.contactId, 56); Text(RegionDesk.stageText(world, c), Modifier.weight(1f), style = Os.body, color = Os.text) }
        if (!c.asks) { Text("${RegionDesk.running(world, c)}: ${c.dueHour?.let { "Ergebnis in ${duration(it - world.hour)}" } ?: "Der Verband ist im Einsatz."}", Modifier.testTag("chain_running"), style = MaterialTheme.typography.bodyLarge, color = Os.action)
            c.dueHour?.let { due -> PrimaryAction("Bis zum Ergebnis warten", { model.skipTo(due) }, full.testTag("chain_wait"), Glyphs.FastForward, !model.busy) } }
        else { remember(world, c) { RegionDesk.options(world, c) }.forEach { o -> Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Text(o.label, style = Os.title, color = Os.text); Text(o.text, style = Os.body, color = Os.quiet)
                Caption(listOfNotNull("dauert ${duration(o.hours)}", if (o.cost > 0) "${number(o.cost)} Credits vom Dienstkonto" else null, if (o.own > 0) "${number(o.own)} Credits von dir" else null, o.fleet, o.chance?.let { "Aussicht $it %, ${o.skill!!.label}" }).joinToString(" · "))
                SecondaryAction("So machen wir es", { model.submit { id, actor -> LegacyOrder.Choose(id, actor, c.id, o.key) } }, full.testTag("chain_${o.key}"), enabled = o.reason == null && !model.busy, disabledReason = o.reason) } }
            if (!c.accepted) QuietAction("Ablehnen", !model.busy, Modifier.testTag("chain_decline")) { model.submit { id, actor -> LegacyOrder.Choose(id, actor, c.id, RegionDesk.DECLINE) } } } }
    else Column(Modifier.testTag("chain_result")) { OsSection("Was geblieben ist"); FactLine("Ergebnis", c.result!!.label, tint = if (c.result == ChainResult.SUCCESS) Os.good else Os.warning); if (c.infrastructure != 0) FactLine("Ausbau in ${world.system(c.placeId).name}", "${signedNumber(c.infrastructure.toLong())} ${if (kotlin.math.abs(c.infrastructure) == 1) "Punkt" else "Punkte"}"); if (c.security != 0) FactLine("Sicherheit", "${signedNumber(c.security.toLong())} ${if (kotlin.math.abs(c.security) == 1) "Punkt" else "Punkte"}"); if (c.spent > 0) FactLine("Ausgegeben", "${number(c.spent)} Credits") }
    FileLink(world.peopleById[c.contactId]?.name.orEmpty(), "Ansprechpartner", Glyphs.Badge) { open(Detail(DetailKind.PERSON, c.contactId)) }
    FileLink(world.system(c.placeId).name, "Systemakte", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, c.placeId)) }
}

@Composable
internal fun ChainJournal(world: WorldState, open: (Detail) -> Unit) = Column(full.testTag("chain_journal"), verticalArrangement = Arrangement.spacedBy(Os.l)) { val list = world.legacy.chains.asReversed()
    Text("Was in deiner Region geschah", style = MaterialTheme.typography.headlineMedium, color = Os.text)
    if (list.isEmpty()) Caption("Noch nichts. Wenn in der Nähe jemand Hilfe braucht, meldet er sich bei dir, frühestens nach einer Woche.")
    list.forEach { c -> OsRow(RegionDesk.title(world, c), "${c.kind.label} · ${galacticDate(c.startHour)}", Modifier.testTag("journal_${c.id.value}"), state = c.result?.label ?: if (c.asks) "Entscheiden" else "Läuft", tint = when (c.result) { ChainResult.SUCCESS -> Os.good; ChainResult.PARTIAL -> Os.warning; null -> Os.action; else -> Os.quiet }) { open(Detail(DetailKind.CHAIN, c.id)) } }
}

// ---- civil portfolio ----------------------------------------------------------------------------------------------

@Composable
internal fun PortfolioFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) { val p = world.legacy.portfolio
    Column(full.testTag("portfolio"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        if (p == null) { var field by rememberSaveable { mutableStateOf(Ressort.CARE) }; val regions = remember(world) { PortfolioDesk.regions(world) }; var region by rememberSaveable { mutableStateOf(world.system(world.player.locationId).region.takeIf { it in regions } ?: regions.firstOrNull().orEmpty()) }; val block = PortfolioDesk.block(world)
            Text("Ein Ressort übernehmen", style = MaterialTheme.typography.headlineMedium, color = Os.text); Caption("Ein ziviles Amt mit eigenem Gebiet und eigenem Geld. Alle vier Wochen vergleicht der Ausschuss, was aus deiner Region geworden ist.")
            Column { OsSection("Aufgabe"); Ressort.entries.forEach { OsRow(it.label, it.text, Modifier.testTag("ressort_${it.name}"), chosen = field == it) { field = it } } }
            Column { OsSection("Region"); FilterLine(regions, region) { region = it } }
            PrimaryAction("Amt übernehmen", { model.submit { id, actor -> LegacyOrder.TakePortfolio(id, actor, field, region) } }, full.testTag("portfolio_take"), Glyphs.AccountBalance, block == null && !model.busy, block); return@Column }
        val (infra, sec) = remember(world) { PortfolioDesk.figures(world, p) }; var kind by rememberSaveable { mutableStateOf<ProjectKind?>(null) }; var other by rememberSaveable { mutableStateOf<String?>(null) }
        Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow(p.region.uppercase()); Text(p.ressort.label, style = MaterialTheme.typography.headlineMedium, color = Os.text) }
        KeyFigures(listOf(Triple("Mittel", number(p.budget), Os.text), Triple("Ausbau", "$infra %", Os.condition(infra)), Triple("Sicherheit", "$sec %", Os.condition(sec)), Triple("Ansehen", "${p.standing}", Os.text)), Modifier.testTag("portfolio_figures"))
        Caption("In ${duration(p.nextGrant - world.hour)} kommen ${number(PortfolioDesk.GRANT * (60 + p.standing) / 100)} Credits. In ${duration(p.nextReview - world.hour)} liest der Ausschuss deinen Bericht.")
        val running = p.projects.filter { it.good == null }; if (running.isNotEmpty()) Column { OsSection("Läuft", note = "${running.size} von ${Portfolio.RUNNING}"); running.forEach { OsRow("${it.kind.label}: ${world.system(it.placeId).name}", it.kind.text, state = "noch ${duration(it.readyHour - world.hour)}", lines = 3) { open(Detail(DetailKind.SYSTEM, it.placeId)) } } }
        Column { OsSection("Neues Vorhaben"); PortfolioDesk.kinds(p).forEach { k -> val here = kind == k
            OsRow(k.label, k.text, Modifier.testTag("project_${k.name}"), value = number(k.cost), chosen = here, lines = 3) { kind = if (here) null else k; other = null }
            if (here) Column(Modifier.padding(vertical = Os.s, horizontal = Os.s), verticalArrangement = Arrangement.spacedBy(Os.s)) { Caption(listOfNotNull("${k.days} Tage", PortfolioDesk.chance(world, k)?.let { "Aussicht $it %" }).joinToString(" · "))
                PortfolioDesk.places(world, p).take(6).forEach { s -> val partners = if (k == ProjectKind.ACCESS) remember(world, s.id) { PortfolioDesk.partners(world, s.id) } else emptyList(); val partner = partners.firstOrNull(); val block = remember(world, k, s.id) { PortfolioDesk.block(world, k, s.id, partner?.id) }
                    SecondaryAction(s.name + (partner?.let { ", geliefert von ${it.name}" } ?: "") + " · Ausbau ${s.economy!!.infrastructure}, Sicherheit ${s.economy!!.security}", { model.submit { id, actor -> LegacyOrder.StartProject(id, actor, k, s.id, partner?.id) }; kind = null }, full.testTag("project_at_${s.id.value}"), enabled = block == null && !model.busy, disabledReason = block) } } } }
        if (p.accords.isNotEmpty()) Column { OsSection("Lieferverträge"); p.accords.forEach { FactLine("${world.system(it.from).name} an ${world.system(it.to).name}", "${it.alloy} Legierung, ${it.fuel} Treibstoff je Woche, noch ${duration(it.untilHour - world.hour)}") } }
        val done = p.projects.filter { it.good != null }.asReversed(); if (done.isNotEmpty() || p.reviews.isNotEmpty()) Disclosure("Berichte", "${p.reviews.size} vom Ausschuss, ${done.size} abgeschlossene Vorhaben", "portfolio_past") {
            p.reviews.asReversed().forEach { Column(Modifier.padding(vertical = Os.xs)) { Eyebrow("${galacticDate(it.hour)} · NOTE ${it.grade}"); Text(it.text, style = Os.body, color = Os.text) } }; done.take(10).forEach { FactLine("${it.kind.label}, ${world.system(it.placeId).name}", it.text, tint = if (it.good == true) Os.text else Os.warning) } }
        QuietAction("Amt zurückgeben", !model.busy, Modifier.testTag("portfolio_leave")) { model.submit { id, actor -> LegacyOrder.LeavePortfolio(id, actor) } }
    } }

// ---- places aboard -------------------------------------------------------------------------------------------------

/** Six places of one's own ship. Each says what is going on there and leads to the one thing that is done there. */
@Composable
internal fun AboardFile(world: WorldState, fleet: Fleet, model: CampaignViewModel, open: (Detail) -> Unit) { val ships = world.shipsByFleet[fleet.id].orEmpty(); val flag = ships.find { it.id == fleet.flagshipId } ?: ships.maxByOrNull { it.profile.strength }; val here = world.player.aboard == fleet.id
    val wings = world.fleetSquadrons(fleet.id); val hurt = ships.filter { it.damage >= 10 }; val crew = remember(world, fleet.id) { world.people.filter { it.id != world.playerId && it.id !in world.unmet && it.id !in world.captivity && (it.aboard == fleet.id || ships.any { s -> s.commanderId == it.id }) && ChatDesk.reachable(world, it.id) }.take(4) }; val sick = crew.filter { it.condition.health < 80 || it.condition.stress >= 60 }
    var at by rememberSaveable { mutableStateOf("Brücke") }
    Column(full.testTag("aboard"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        if (flag == null) { Caption("Dieser Verband hat zurzeit keine Schiffe."); return@Column }
        val scene = when (at) { "Brücke" -> SceneArt.Bridge; "Hangar" -> SceneArt.Hangar; "Technik" -> SceneArt.Dockyard; "Quartier" -> AssetId("scene.quarters-cabin"); "Kantine" -> AssetId("scene.tale-personal"); else -> SceneArt.Briefing }
        Stage(flag.name, at, Modifier.bleed(top = 16.dp), if (here) "Du bist an Bord" else "Du bist nicht an Bord", height = 210.dp, media = { if (ascendancy.app.art.hasArtwork(scene)) PlaceBackdrop(scene, Republic.Metal) })
        FilterLine(listOf("Brücke", "Hangar", "Technik", "Krankenstation", "Kantine", "Quartier"), at) { at = it }
        when (at) {
            "Brücke" -> { Text(fleet.voyage?.let { "Kurs auf ${world.system(it.legs.last()).name}, Ankunft in ${duration(it.arrivalHour - world.hour)}." } ?: "Der Verband liegt über ${world.system(fleet.systemId).name}. Bereitschaft im Mittel ${ships.sumOf { it.readiness } / ships.size} %.", style = MaterialTheme.typography.bodyLarge, color = Os.text)
                PrimaryAction("Zum Verband", { open(Detail(DetailKind.FLEET, fleet.id)) }, full.testTag("aboard_fleet"), Glyphs.Hub); if (StaffDesk.fleets(world).any { it.id == fleet.id }) SecondaryAction("Übung ansetzen", { open(Detail(DetailKind.ACADEMY, fleet.id)) }, full.testTag("aboard_drill"), Glyphs.Crosshair) }
            "Hangar" -> if (wings.isEmpty()) Caption("Kein Schiff dieses Verbands trägt Staffeln.") else Column { wings.forEach { s -> val quote = remember(world, s.id) { MilitaryRules.replenishSquadron(world, world.playerId, s.id) }
                OsRow(s.name, "${s.strength} von ${s.maxStrength} Maschinen" + (if (s.damaged > 0) ", ${s.damaged} beschädigt" else "") + " · Bereitschaft ${s.readiness} %", value = if (s.missing > 0) "−${s.missing}" else null, tint = Os.warning) { s.carrierShipId?.let { open(Detail(DetailKind.SHIP, it)) } }
                if (s.missing > 0) SecondaryAction("Ersatz anfordern" + ((quote as? Quote.Available)?.value?.cost?.let { " · ${price(it)}" } ?: ""), { model.submit { id, actor -> MilitaryOrder.ReplenishSquadron(id, actor, s.id) } }, full.testTag("aboard_fill_${s.id.value}"), enabled = quote is Quote.Available && !model.busy, disabledReason = (quote as? Quote.Blocked)?.let { rejectionText(it.reason) }) } }
            "Technik" -> { if (hurt.isEmpty()) Text("Alle Decks melden klar. Hülle im Mittel ${ships.sumOf { it.condition } / ships.size} %.", style = MaterialTheme.typography.bodyLarge, color = Os.text) else hurt.sortedBy { it.condition }.forEach { OsRow(it.name, "Hülle ${it.condition} %, Antrieb ${it.systems.engines} %, Schilde ${it.systems.shields} %", state = if (world.inRepair(it)) "In der Werft" else "Ansehen", tint = Os.warning) { open(Detail(DetailKind.SHIP, it.id)) } }
                val fix = remember(world, fleet.id) { OfficeDesk.proposals(world, OfficePost.LOGISTICS).filter { fleet.name in it.title && it.order != null }.let { l -> l.firstOrNull { it.title.startsWith("Schäden") } ?: l.firstOrNull() } }; if (fix != null) PrimaryAction("${fix.title.substringBefore(':')} · ${price(fix.cost)}", { model.submit { id, _ -> fix.order!!(id) } }, full.testTag("aboard_repair"), Glyphs.Construction, !model.busy) }
            "Krankenstation" -> { Text(if (sick.isEmpty()) "Die Betten sind leer. ${number(ships.sumOf { it.systems.crew }.toLong())} von ${number(ships.sumOf { it.profile.crew }.toLong())} Besatzungsmitgliedern sind im Dienst." else "${sick.size} ${if (sick.size == 1) "Person braucht" else "Personen brauchen"} Ruhe oder Behandlung.", style = MaterialTheme.typography.bodyLarge, color = Os.text)
                sick.forEach { OsRow(it.name, "Gesundheit ${it.condition.health} %, Belastung ${it.condition.stress}", lead = { PersonPortrait(world, it.id, 44) }) { open(Detail(DetailKind.PERSON, it.id)) } }
                val block = PersonalQuarters.restBlock(world, world.playerId); SecondaryAction("Selbst ausruhen", { model.submit { id, actor -> SocietyOrder.Rest(id, actor) } }, full.testTag("aboard_rest"), Glyphs.Home, block == null && !model.busy, block?.let(::rejectionText)) }
            "Kantine" -> { val awake = remember(world, fleet.id) { crew.filter { p -> NpcDay.now(world, p.id)?.part.let { it != NpcDay.Part.SLEEP && it != NpcDay.Part.SICK } } }
                if (awake.isEmpty()) Text(if (crew.isEmpty()) "Niemand, den du kennst, ist an Bord." else "Um diese Zeit sitzt hier niemand. Alle, die du kennst, schlafen.", style = MaterialTheme.typography.bodyLarge, color = Os.text) else Column { awake.forEach { p -> val now = remember(world, p.id) { NpcDay.now(world, p.id) }; OsRow(p.name, now?.doing?.replaceFirstChar(Char::uppercase) ?: p.duty, Modifier.testTag("aboard_talk_${p.id.value}"), state = "Ansprechen", lead = { PersonPortrait(world, p.id, 48) }) { open(Detail(DetailKind.CHAT, Chats.direct(p.id))) } } } }
            else -> { Text(if (here) "Eine Tür, die du schließen kannst. Hier fängt der Feierabend an." else "Deine Kajüte wartet, bis du wieder an Bord bist.", style = MaterialTheme.typography.bodyLarge, color = Os.text); PrimaryAction("Privatleben", { open(Detail(DetailKind.QUARTERS)) }, full.testTag("aboard_quarters"), Glyphs.Home) }
        }
    } }

/** The ways to the pages above, in the command. */
@Composable
internal fun CommandTools(world: WorldState, open: (Detail) -> Unit) = Column(Modifier.testTag("command_tools")) { OsSection("Führen und ausbauen")
    val filled = world.legacy.office.size; val ideas = remember(world) { world.legacy.office.sumOf { OfficeDesk.proposals(world, it.post).count { p -> p.order != null } } }
    OsRow("Dein Stab", if (filled == 0) "Fünf Posten, die für dich mitdenken" else "$filled von 5 Posten besetzt" + if (ideas > 0) " · $ideas ${if (ideas == 1) "Vorschlag" else "Vorschläge"}" else "", Modifier.testTag("tool_office"), lead = { SignThumb(Glyphs.Badge) }) { open(Detail(DetailKind.OFFICE)) }
    val open1 = world.legacy.sequences.filter { it.open }
    if (StaffDesk.fleets(world).isNotEmpty()) { OsRow("Einsatzfolge", open1.firstOrNull()?.let { "${it.name}: ${it.state.label}" } ?: "Mehrere Einsätze in einem Befehl", Modifier.testTag("tool_sequence"), lead = { SignThumb(Glyphs.AltRoute) }) { open(open1.firstOrNull()?.let { Detail(DetailKind.SEQUENCE, it.id) } ?: Detail(DetailKind.SEQUENCE_PLAN)) }
        if (open1.isNotEmpty() && open1.size < OperationSequence.OPEN) QuietAction("Weitere Einsatzfolge planen") { open(Detail(DetailKind.SEQUENCE_PLAN)) }
        OsRow("Flottenakademie", world.legacy.drills.lastOrNull()?.let { "Letzte Übung: ${it.fleetName}, ${if (it.won) "Ziel erreicht" else "Ziel verfehlt"}" } ?: "Üben ohne Verluste", Modifier.testTag("tool_academy"), lead = { SignThumb(Glyphs.Crosshair) }) { open(Detail(DetailKind.ACADEMY)) } }
    if (WorksDesk.places(world).isNotEmpty()) OsRow("Ausbau", world.legacy.works.let { l -> if (l.isEmpty()) "Docks, Lager, Lazarett und mehr" else "${l.count { it.state == WorkState.RUNNING }} in Betrieb, ${l.count { it.state == WorkState.BUILDING }} im Bau" }, Modifier.testTag("tool_works"), lead = { SignThumb(Glyphs.Construction) }) { open(Detail(DetailKind.WORKS)) }
}

@Composable
internal fun PortfolioRow(world: WorldState, open: (Detail) -> Unit) { val p = world.legacy.portfolio
    OsRow(if (p == null) "Ein Ressort übernehmen" else p.ressort.label, if (p == null) PortfolioDesk.block(world) ?: "Ziviles Amt mit eigener Region und eigenem Geld" else "${p.region} · ${number(p.budget)} Credits · ${p.projects.count { it.good == null }} Vorhaben laufen", Modifier.testTag("open_portfolio"), lines = 3, lead = { SignThumb(Glyphs.AccountBalance) }) { open(Detail(DetailKind.PORTFOLIO)) } }

/** Thirty days of the service account, and what is running short with the way to solve it. */
@Composable
internal fun AccountPeriod(world: WorldState, open: (Detail) -> Unit) { val p = remember(world) { Finance.period(world) }
    if (p.days > 0 && p.lines.isNotEmpty()) Column(full.testTag("account_period")) { OsSection(if (p.days >= 30) "Die letzten 30 Tage" else "Seit ${galacticDate(p.from)}")
        FactLine("Zu Beginn", p.opening.label().ifBlank { "0 Credits" }); p.lines.take(6).forEach { (reason, sum) -> FactLine(reason.label(), sum.signedLabel(), tint = if (sum.credits > 0) Os.good else Os.text) }
        if (p.lines.size > 6) FactLine("Weitere ${p.lines.size - 6} Posten", p.lines.drop(6).fold(Resources(0, 0, 0)) { a, b -> a + b.second }.signedLabel()); FactLine("Jetzt", p.closing.label().ifBlank { "0 Credits" })
        Caption(if (p.lasts == null) "Im Schnitt kommen ${number(p.income)} Credits am Tag herein, ${number(p.spending)} gehen hinaus." else "Im Schnitt gehen ${number(p.spending)} Credits am Tag hinaus und ${number(p.income)} kommen herein. So reicht das Geld noch ${p.lasts} Tage.") }
    val short = remember(world) { if (OfficeDesk.needed(world)) listOf(OfficePost.LOGISTICS, OfficePost.XO).flatMap { OfficeDesk.proposals(world, it) }.filter { it.cost != null }.take(4) else emptyList() }
    if (short.isNotEmpty()) Column(full.testTag("shortages")) { OsSection("Was gerade fehlt"); short.forEach { x -> OsRow(x.title, x.why, Modifier.testTag("shortage_${x.title}"), value = x.cost?.let { "${number(it.credits)} Cr" }, lines = 3, lead = { SignThumb(x.post.sign()) }) { open(Detail(DetailKind.OFFICE, EntityId(x.post.name))) } } }
}

@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.GroundBattle
import ascendancy.simulation.OperationDesk
import ascendancy.simulation.OperationOrder
import ascendancy.simulation.Rejection
import ascendancy.simulation.TacticalEngine

/** Operations the player may see: their own ones and those of their side. What the enemy plans is not known. */
internal fun WorldState.visibleOperations() = jointOperations.filter { it.factionId == player.factionId }

@Composable
internal fun OperationRow(world: WorldState, op: JointOperation, open: (Detail) -> Unit) {
    val mine = op.commanderId == world.playerId
    val text = if (op.open) OperationDesk.next(world, op).let { step -> op.question ?: if (mine) step.text else "${world.peopleById[op.commanderId]?.name.orEmpty()} führt" } else op.report?.cause.orEmpty()
    val good = op.report?.outcome == OperationOutcome.SUCCESS
    OsRow(op.name, text, Modifier.testTag("operation_${op.id.value}"), state = op.report?.outcome?.label ?: op.phase.label, tint = if (op.question != null) Os.danger else if (op.open) Os.action else if (good) Os.good else Os.warning,
        lead = { Icon(Glyphs.Flag, null, Modifier.size(22.dp), tint = if (op.open) Os.action else Os.quiet) }) { open(Detail(DetailKind.OPERATION, op.id)) }
}

/** Phases, participants, the next decision and the result of one operation on one page. */
@Composable
internal fun OperationFile(world: WorldState, op: JointOperation, model: CampaignViewModel, open: (Detail) -> Unit) {
    val mine = op.campaignId == null && OperationDesk.leader(world, op) == world.playerId
    Stage("Operation · ${op.phase.label}", op.name, Modifier.testTag("operation_file").bleed(top = 16.dp), height = 210.dp, tint = if (op.open) Republic.Blue else Republic.Muted,
        media = { PlaceBackdrop(world.placeArt(op.target), allegianceColor(world.allegiance(world.system(op.target)))) })
    Caption("${op.kind.brief} Leitung: ${world.peopleById[op.commanderId]?.name ?: "unbesetzt"}.")
    Phases(op)
    val report = op.report
    if (report != null) Result(world, op, report, model, open)
    else {
        val step = OperationDesk.next(world, op)
        RepublicSectionHeader("Nächster Schritt")
        RepublicPanel(Modifier.fillMaxWidth().testTag("operation_step"), border = op.question != null) {
            op.question?.let { Eyebrow("RÜCKFRAGE DES STABS", Republic.Amber); Text(it, style = MaterialTheme.typography.bodyLarge, color = Republic.Paper) }
            Text(step.kind.label, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
            Caption(step.text + step.until?.let { " Noch ${duration((it - world.hour).coerceAtLeast(1))}." }.orEmpty())
            step.battle?.let { id ->
                val battle = world.battles.find { it.id == id }
                val here = battle != null && mine && TacticalEngine.obstacle(world, world.playerId, battle) == null
                PremiumSecondaryButton(if (here) "Gefecht selbst führen" else "Gefecht ansehen", { open(Detail(DetailKind.BATTLE, id)) }, Modifier.fillMaxWidth().testTag("operation_battle"), icon = Glyphs.Crosshair)
            }
            step.landing?.let { id ->
                val ground = world.groundOperations.find { it.id == id }
                val here = ground != null && mine && GroundBattle.obstacle(world, world.playerId, ground) == null
                PremiumSecondaryButton(if (here) "Bodengefecht selbst führen" else "Bodengefecht ansehen", { open(Detail(DetailKind.GROUND_OP, id)) }, Modifier.fillMaxWidth().testTag("operation_landing"), icon = Glyphs.Flag)
            }
            if (mine) {
                if (step.orders.isNotEmpty() || step.obstacle != null) PremiumPrimaryButton(if (op.question != null) "Trotzdem weiter: ${step.kind.label}" else step.kind.label,
                    { model.submitNaval({}) { id, actor -> OperationOrder.Proceed(id, actor, op.id) } }, Modifier.fillMaxWidth().testTag("operation_proceed"), icon = Glyphs.Check, enabled = step.obstacle == null && !model.busy, disabledReason = step.obstacle?.let(::rejectionText))
                PremiumSwitchRow("Stab führt die Schritte aus", "Er hält sich an diesen Plan, prüft viermal am Tag und fragt nach, bevor er ein hohes Risiko eingeht.", op.delegated, { on -> model.submitNaval({}) { id, actor -> OperationOrder.Delegate(id, actor, op.id, on) } }, Modifier.testTag("operation_delegate"))
            }
        }
        Caption("Zeitfenster bis zum Ziel: ${galacticDate(op.deadline)}. Bisherige Kosten: ${op.spent.label().ifEmpty { "keine" }}.")
        if (mine) OperationControls(world, op, model)
    }
    RepublicSectionHeader("Beteiligte")
    op.fleets.forEach { id -> world.fleetsById[id]?.let { f -> FileLink(f.name, "${world.shipsByFleet[id].orEmpty().size} Schiffe · ${world.location(f)}", Glyphs.Hub, Republic.Blue) { open(Detail(DetailKind.FLEET, id)) } } ?: Caption("Ein Verband ist nicht mehr vorhanden.") }
    op.formations.mapNotNull { world.formationsById[it] }.forEach { f -> FileLink(f.name, "${f.totalElements} von ${op.elementsBefore[f.id] ?: f.totalElements} Trupps · " + (f.embarkedFleetId?.let { "an Bord von ${world.fleetsById[it]?.name}" } ?: world.system(f.systemId).name), Glyphs.Flag, Republic.Blue) { open(Detail(DetailKind.FORMATION, f.id)) } }
    val target = world.system(op.target)
    FileLink(target.name, control(world, target), Glyphs.Public, allegianceColor(world.allegiance(target))) { open(Detail(DetailKind.SYSTEM, target.id)) }
    if (op.log.isNotEmpty()) {
        RepublicSectionHeader("Einsatztagebuch")
        RepublicPanel(Modifier.fillMaxWidth()) { op.log.asReversed().forEachIndexed { i, line -> if (i > 0) RepublicHairline(); Text(line, Modifier.padding(vertical = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Republic.Muted) } }
    }
}

/** Orbit, ground and title are three different things. The page says all three. */
internal fun control(world: WorldState, s: StarSystem): String {
    fun name(id: EntityId) = world.factions.first { it.id == id }.name
    val ground = "Boden: ${name(s.controllerId)}"
    val orbit = if (s.id in world.blockades) " · Orbit gesperrt" else ""
    return ground + orbit + if (s.ownerId != s.controllerId) " · Eigentum: ${name(s.ownerId)}" else ""
}

@Composable
private fun Phases(op: JointOperation) {
    val list = when (op.kind) {
        OperationKind.RELIEF -> listOf(OperationPhase.BRIEFING, OperationPhase.MARCH, OperationPhase.ORBIT, OperationPhase.SECURE)
        OperationKind.CONQUEST -> listOf(OperationPhase.BRIEFING, OperationPhase.MARCH, OperationPhase.ORBIT, OperationPhase.LANDING, OperationPhase.GROUND, OperationPhase.SECURE)
        else -> listOf(OperationPhase.BRIEFING, OperationPhase.MARCH, OperationPhase.ORBIT, OperationPhase.LANDING, OperationPhase.GROUND, OperationPhase.RETURN)
    }
    Column(Modifier.fillMaxWidth().testTag("operation_phases"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { phase ->
            val done = !op.open && op.report?.outcome == OperationOutcome.SUCCESS || op.open && phase < op.phase
            val now = op.open && phase == op.phase
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (now) Republic.Blue else if (done) Republic.Mint else Republic.Elevated))
                Text(phase.label + if (now) " · jetzt" else "", style = MaterialTheme.typography.bodyMedium, color = if (now) Republic.Paper else if (done) Republic.Muted else Republic.Subtle)
            }
        }
    }
}

@Composable
private fun OperationControls(world: WorldState, op: JointOperation, model: CampaignViewModel) {
    var confirm by remember(op.id) { mutableStateOf(false) }
    // Ships and troops that stand together and have nothing else to do.
    val fleets = world.fleets.filter { f -> f.id !in op.fleets && world.canCommand(world.playerId, f) && f.voyage == null && !world.inBattle(f) && world.operationOf(f.id) == null && !world.shipsByFleet[f.id].isNullOrEmpty() && world.commands.none { f.id in it.campaign?.fleets.orEmpty() } }
    if (op.phase < OperationPhase.SECURE && fleets.isNotEmpty()) {
        Eyebrow("VERSTÄRKUNG", Republic.Subtle)
        fleets.take(4).forEach { f -> PremiumSecondaryButton("${f.name} zuteilen", { model.submitNaval({}) { id, actor -> OperationOrder.Reinforce(id, actor, op.id, setOf(f.id), emptySet()) } }, Modifier.fillMaxWidth(), icon = Glyphs.Add, enabled = !model.busy) }
    }
    if (op.phase <= OperationPhase.MARCH && op.deadline - op.startHour < 2 * JointOperation.WINDOW) PremiumSecondaryButton("Zehn Tage mehr Zeit", { model.submitNaval({}) { id, actor -> OperationOrder.Postpone(id, actor, op.id) } }, Modifier.fillMaxWidth().testTag("operation_postpone"), icon = Glyphs.Clock, enabled = !model.busy)
    val busy = op.formations.any { world.activeGroundOpFor(it) != null } || op.fleets.any { id -> world.fleetsById[id]?.let { world.inBattle(it) } == true }
    PremiumSecondaryButton("Operation abbrechen", { confirm = true }, Modifier.fillMaxWidth().testTag("operation_abort"), icon = Glyphs.Close, accent = Republic.Amber, enabled = !busy && !model.busy, disabledReason = if (busy) "Erst muss das laufende Gefecht entschieden sein." else null)
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Operation abbrechen?") },
        text = { Text("Die Verbände bleiben, wo sie sind, und sind wieder frei. Gelandete Truppen werden nicht von selbst abgeholt. Dafür gibt es die Evakuierung.") },
        confirmButton = { TextButton({ confirm = false; model.submitNaval({}) { id, actor -> OperationOrder.Abort(id, actor, op.id) } }) { Text("Abbrechen") } }, dismissButton = { TextButton({ confirm = false }) { Text("Weiterführen") } })
}

@Composable
private fun Result(world: WorldState, op: JointOperation, r: OperationReport, model: CampaignViewModel, open: (Detail) -> Unit) {
    CompactMetricStrip(listOf(Triple("ERGEBNIS", r.outcome.label, if (r.outcome == OperationOutcome.SUCCESS) Republic.Mint else if (r.outcome == OperationOutcome.FAILED) Republic.Red else Republic.Amber), Triple("DAUER", duration(r.hours.toLong()), Republic.Paper), Triple("SCHIFFE", if (r.shipsLost == 0) "0 verloren" else "${r.shipsLost} verloren", if (r.shipsLost > 0) Republic.Red else Republic.Paper)), Modifier.testTag("operation_report"))
    Caption(r.cause + ".")
    RepublicPanel(Modifier.fillMaxWidth()) {
        Line("Verlorene Trupps", "${r.elementsLost}"); RepublicHairline(); Line("Verwundete", number(r.wounded.toLong())); RepublicHairline(); Line("Vermisste", number(r.missing.toLong()))
        if (r.freed > 0) { RepublicHairline(); Line("Befreite", number(r.freed.toLong())) }
        RepublicHairline(); Line("Kosten", r.spent.label().ifEmpty { "keine" })
        if (r.reward.credits > 0 || r.reputation > 0) { RepublicHairline(); Line("Einmalige Zuweisung", listOfNotNull(r.reward.label().ifEmpty { null }, if (r.reputation > 0) "Ruf +${r.reputation}" else null).joinToString(" · ")) }
        RepublicHairline(); Line("Lage", if (r.controlChanged) "Bodenkontrolle gewechselt" + if (r.ownerKeepsTitle) ", Eigentum unverändert" else "" else "Kontrolle unverändert")
    }
    for (id in op.battles) world.battleReports.find { it.id == id }?.let { b -> FileLink("Raumgefecht", b.summary, Glyphs.Crosshair, Republic.Muted) { open(Detail(DetailKind.BATTLE, b.battleId)) } }
    for (id in op.landings) world.groundReports.find { it.id == id }?.let { b -> FileLink("Bodengefecht", b.summary, Glyphs.Flag, Republic.Muted) { open(Detail(DetailKind.GROUND_OP, b.id)) } }
    if (op.commanderId != world.playerId) return
    val cutOff = op.formations.mapNotNull { world.formationsById[it] }.any { it.totalElements > 0 && it.embarkedFleetId == null && world.system(it.systemId).controllerId != it.factionId }
    if (cutOff) FileLink("Evakuierung planen", "Gelandete Truppen sind auf ${world.system(op.target).name} abgeschnitten.", Glyphs.WarningAmber, Modifier.testTag("operation_rescue"), Republic.Amber) { open(Detail(DetailKind.OPERATION_PLAN, op.target, auxiliary = EntityId(OperationKind.EVACUATION.name))) }
    if (world.custody.any { it.open && it.causeId in op.landings + op.battles }) FileLink("Vermisste und Gefangene", "Offene Fälle aus dieser Operation", Glyphs.Badge, Republic.Amber) { open(Detail(DetailKind.CUSTODY)) }
}

/** Choose what, where and with whom. The forecast is there before anything is ordered. */
@Composable
internal fun OperationPlanner(world: WorldState, target: EntityId?, wanted: OperationKind?, model: CampaignViewModel, open: (Detail) -> Unit, close: () -> Unit) {
    val side = world.player.factionId
    val fleets = world.fleets.filter { world.canCommand(world.playerId, it) && !world.shipsByFleet[it.id].isNullOrEmpty() }.sortedByDescending { world.attended(it) }
    Eyebrow("KOMBINIERTE OPERATION", Republic.Blue)
    Text("Operation planen", Modifier.testTag("operation_planner"), style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    if (fleets.isEmpty()) { EmptyStatePanel(Glyphs.Flag, "Kein Verband unter deinem Kommando", "Operationen plant, wer Schiffe und Truppen führt."); return }
    val kinds = OperationKind.entries.filter { k -> OperationDesk.targets(world, k, side).isNotEmpty() }
    if (kinds.isEmpty()) { EmptyStatePanel(Glyphs.Flag, "Im Moment gibt es kein Ziel", "Sobald sich die Lage ändert, findest du hier Vorschläge."); return }
    var kind by rememberSaveable { mutableStateOf(wanted?.takeIf { it in kinds } ?: kinds.firstOrNull { k -> target != null && OperationDesk.targets(world, k, side).any { it.id == target } } ?: kinds.first()) }
    if (kind !in kinds) kind = kinds.first()
    val places = OperationDesk.targets(world, kind, side).sortedWith(compareBy({ it.id != target }, { it.ownerId != side }, { -it.strategicValue }))
    var place by rememberSaveable { mutableStateOf(target?.value ?: places.first().id.value) }
    if (places.none { it.id.value == place }) place = places.first().id.value
    var force by rememberSaveable { mutableStateOf(listOf(fleets.first().id.value)) }
    var troops by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var staff by rememberSaveable { mutableStateOf(true) }
    var more by rememberSaveable { mutableStateOf(false) }
    val goal = EntityId(place)
    val chosen = fleets.filter { it.id.value in force }
    val candidates = world.groundFormations.filter { t -> world.canCommandGround(world.playerId, t) && t.totalElements > 0 && world.operationOf(t.id) == null &&
        if (kind == OperationKind.EVACUATION) t.systemId == goal && t.embarkedFleetId == null else t.embarkedFleetId?.value in force || t.embarkedFleetId == null && chosen.any { it.systemId == t.systemId } }
    // Until the player chooses, the troops that fit are suggested.
    val picked = (troops ?: candidates.map { it.id.value }).filter { id -> candidates.any { it.id.value == id } }
    Eyebrow("AUFTRAG", Republic.Subtle)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { kinds.forEach { k -> PremiumFilterChip(k.label, k == kind, { kind = k; troops = null }, Modifier.testTag("plan_kind_${k.name}")) } }
    Caption(kind.brief)
    Eyebrow("ZIEL", Republic.Subtle)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { places.take(if (more) 16 else 8).forEach { s -> PremiumFilterChip(s.name, s.id.value == place, { place = s.id.value; troops = null }, Modifier.testTag("plan_target_${s.id.value}")) } }
    if (!more && places.size > 8) TextButton({ more = true }, Modifier.heightIn(min = 48.dp).testTag("more_targets")) { Text("Weitere Ziele (${minOf(16, places.size) - 8})") }
    Caption(control(world, world.system(goal)))
    Eyebrow("VERBÄNDE", Republic.Subtle)
    fleets.take(8).forEach { f -> PremiumSwitchRow(f.name, "${world.shipsByFleet[f.id].orEmpty().size} Schiffe · ${world.location(f)} · Truppenraum ${world.fleetTroopCapacity(f.id)}", f.id.value in force, { on -> force = if (on) force + f.id.value else force - f.id.value; troops = null }, Modifier.testTag("plan_fleet_${f.id.value}")) }
    if (candidates.isNotEmpty() || kind.goal != null) {
        Eyebrow("TRUPPEN", Republic.Subtle)
        if (candidates.isEmpty()) Caption("Am Ort der gewählten Verbände stehen keine Truppen unter deinem Kommando.")
        candidates.forEach { t -> PremiumSwitchRow(t.name, "${t.totalElements} Trupps · Gewicht ${t.transportWeight} · Bereitschaft ${t.readiness} %", t.id.value in picked, { on -> troops = if (on) picked + t.id.value else picked - t.id.value }, Modifier.testTag("plan_troops_${t.id.value}")) }
    }
    val fleetIds = chosen.map { it.id }.toSet(); val troopIds = picked.map(::EntityId).toSet()
    val problem = OperationDesk.check(world, world.playerId, kind, goal, fleetIds, troopIds)
    val view = OperationDesk.outlook(world, world.playerId, kind, goal, fleetIds, troopIds)
    RepublicSectionHeader("Einschätzung des Stabs")
    RepublicPanel(Modifier.fillMaxWidth().testTag("operation_outlook")) {
        Line("Anmarsch", if (view.hours == 0) "bereits vor Ort" else duration(view.hours.toLong())); RepublicHairline()
        Line("Treibstoff", view.cost.label().ifEmpty { "keiner" }); RepublicHairline()
        Line("Truppenraum", "${view.weight} von ${view.room}"); RepublicHairline()
        Line("Orbit", view.space?.let { "${it.minWinPct}–${it.maxWinPct} % Aussicht" } ?: "keine Gegner bekannt"); RepublicHairline()
        Line("Boden", view.ground?.let { if (it >= 160) "deutlich überlegen" else if (it >= 120) "überlegen" else if (it >= 80) "ausgeglichen" else "unterlegen" } ?: if (kind.goal == null) "kein Bodeneinsatz" else "keine Garnison bekannt")
        view.risks.forEach { Caption("· $it", color = Republic.Amber) }
    }
    PremiumSwitchRow("Stab führt die Schritte aus", "Einschiffen, Aufbruch, Landung und Rückkehr laufen ohne weitere Klicks. Bei hohem Risiko fragt der Stab nach. Gefechte kannst du trotzdem selbst führen.", staff, { staff = it }, Modifier.testTag("plan_staff"))
    PremiumPrimaryButton("Operation beginnen", { model.submitNaval({ model.world.value?.jointOperations?.lastOrNull { it.commanderId == world.playerId && it.open }?.let { close(); open(Detail(DetailKind.OPERATION, it.id)) } }) { id, actor -> OperationOrder.Plan(id, actor, kind, goal, fleetIds, troopIds, staff) } },
        Modifier.fillMaxWidth().testTag("operation_start"), icon = Glyphs.Flag, enabled = problem == null && !model.busy,
        disabledReason = when (problem) { null -> null; Rejection.NOT_PRESENT -> "Truppen und Schiffe müssen am selben Ort stehen."; Rejection.INVALID -> "Wähle mindestens einen Verband mit Schiffen."; Rejection.TRANSPORT_REQUIRED -> if (troopIds.isEmpty()) "Für diesen Auftrag brauchst du Truppen." else rejectionText(problem); else -> rejectionText(problem) })
}

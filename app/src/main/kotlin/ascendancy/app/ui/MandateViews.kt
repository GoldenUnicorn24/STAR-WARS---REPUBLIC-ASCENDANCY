@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.MandateDesk
import ascendancy.simulation.Rejection
import ascendancy.simulation.SocietyOrder

/** Everything that others do for the player on standing orders: state, next step, cost, last result, and the way to take it back. */
@Composable
internal fun MandateFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val jobs = world.standingOrders.filter { it.grantorId == world.playerId }
    val (running, closed) = jobs.partition { it.status == RoutineStatus.ACTIVE }
    Eyebrow("VERTRETUNG", Republic.Mint)
    Text("Delegation", Modifier.testTag("mandate_file"), style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    Caption("Vertretungen arbeiten mit echten Befehlen und echtem Geld. Sie dürfen nur, was ihr eigenes Amt erlaubt, und halten sich an Rahmen, Reserve und Risiko.")
    PremiumPrimaryButton("Vollmacht erteilen", { open(Detail(DetailKind.MANDATE_PLAN)) }, Modifier.fillMaxWidth().testTag("mandate_new"), icon = Glyphs.Handshake)
    RepublicSectionHeader("Laufend", "${running.size}")
    if (running.isEmpty()) Caption("Im Moment arbeitet niemand auf Vollmacht.")
    running.forEach { MandateCard(world, it, model, open) }
    if (closed.isNotEmpty()) {
        RepublicSectionHeader("Beendet")
        closed.asReversed().take(10).forEach { job -> RepublicRow("${label(job)} · ${world.peopleById[job.deputyId]?.name.orEmpty()}", "${job.status.label} · ${job.spent.label().ifBlank { "keine Kosten" }}\n${job.report}", icon = Glyphs.Badge, tint = Republic.Muted) }
    }
}

private fun label(job: StandingOrder) = job.scope?.let { if (it.kinds.size == 1) it.kinds.first().label else "Vollmacht für ${it.kinds.size} Aufgaben" } ?: job.kind.label

@Composable
private fun MandateCard(world: WorldState, job: StandingOrder, model: CampaignViewModel, open: (Detail) -> Unit) {
    val scope = job.scope
    RepublicPanel(Modifier.fillMaxWidth().testTag("mandate_${job.id.value}"), border = scope?.question != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PersonPortrait(world, job.deputyId, 40)
            Column(Modifier.weight(1f)) {
                Text(world.peopleById[job.deputyId]?.name.orEmpty(), style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption(label(job) + (scope?.kinds?.takeIf { it.size > 1 }?.joinToString(prefix = ": ") { it.label }.orEmpty()))
            }
            StatusBadge(if (scope?.question != null) "Rückfrage" else if (scope?.paused == true) "Pause" else "Läuft", if (scope?.question != null) Republic.Amber else if (scope?.paused == true) Republic.Muted else Republic.Mint)
        }
        scope?.question?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Republic.Amber) }
        Caption(job.report)
        Line("Maßnahmen", "${job.completed}"); RepublicHairline()
        Line("Verbraucht", "${job.spent.label().ifBlank { "nichts" }}"); RepublicHairline()
        Line("Rahmen", job.limit.label()); RepublicHairline()
        Line("Endet in", duration((job.endsHour - world.hour).coerceAtLeast(1)))
        scope?.log?.takeLast(4)?.asReversed()?.forEach { Caption("· $it") }
        if (scope != null) {
            if (scope.question != null) PremiumPrimaryButton("Weitermachen", { model.submitNaval({}) { id, actor -> SocietyOrder.Instruct(id, actor, job.id, paused = false) } }, Modifier.fillMaxWidth().testTag("mandate_answer"), icon = Glyphs.Check, enabled = !model.busy)
            PremiumSecondaryButton(if (scope.paused) "Fortsetzen" else "Anhalten", { model.submitNaval({}) { id, actor -> SocietyOrder.Instruct(id, actor, job.id, paused = !scope.paused) } }, Modifier.fillMaxWidth().testTag("mandate_pause"), icon = if (scope.paused) Glyphs.PlayCircle else Glyphs.PauseCircle, enabled = !model.busy)
            scope.fleets.mapNotNull { world.fleetsById[it] }.take(3).forEach { f -> FileLink(f.name, world.location(f), Glyphs.Hub, Republic.Muted) { open(Detail(DetailKind.FLEET, f.id)) } }
        }
        PremiumSecondaryButton("Selbst übernehmen", { model.submitNaval({}) { id, actor -> SocietyOrder.Revoke(id, actor, job.id) } }, Modifier.fillMaxWidth().testTag("mandate_revoke"), icon = Glyphs.Close, accent = Republic.Amber, enabled = !model.busy)
    }
}

@Composable
internal fun MandatePlanner(world: WorldState, model: CampaignViewModel, close: () -> Unit) {
    val deputies = remember(world) { MandateDesk.deputies(world) }
    Eyebrow("VERTRETUNG", Republic.Mint)
    Text("Vollmacht erteilen", Modifier.testTag("mandate_planner"), style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    if (deputies.isEmpty()) { EmptyStatePanel(Glyphs.Badge, "Niemand kann dich vertreten", "Eine Vertretung braucht selbst ein Amt oder eine Befugnis für deine Verbände. Besetze einen Posten oder erteile unter Organisationen eine Befugnis."); return }
    var deputy by rememberSaveable { mutableStateOf(deputies.first().id.value) }
    val who = EntityId(deputies.firstOrNull { it.id.value == deputy }?.id?.value ?: deputies.first().id.value)
    val reach = remember(world, who) { MandateDesk.reach(world, world.playerId, who) }
    val possible = RoutineKind.entries.filter { kind -> when (kind) {
        RoutineKind.SUPPLY, RoutineKind.REPAIR, RoutineKind.PATROL, RoutineKind.ESCORT -> reach.fleets.isNotEmpty()
        RoutineKind.TRAINING -> reach.schools.isNotEmpty() && reach.formations.isNotEmpty()
        RoutineKind.PRODUCTION -> reach.yards.isNotEmpty() && reach.fleets.isNotEmpty()
        RoutineKind.GARRISON -> reach.formations.isNotEmpty()
        RoutineKind.REINFORCE -> true
    } }
    var kinds by rememberSaveable { mutableStateOf(listOf(RoutineKind.SUPPLY.name, RoutineKind.REPAIR.name)) }
    var without by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var regions by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var frame by rememberSaveable { mutableIntStateOf(1) }
    var keep by rememberSaveable { mutableIntStateOf(1) }
    var days by rememberSaveable { mutableIntStateOf(30) }
    var risk by rememberSaveable { mutableStateOf(RoutineRisk.LOW) }
    Eyebrow("WER", Republic.Subtle)
    deputies.take(8).forEach { p -> RepublicRow(p.name, p.duty, onClick = { deputy = p.id.value }, leading = { PersonPortrait(world, p.id, 38) }, trailing = { RadioButton(who == p.id, { deputy = p.id.value }) }) }
    Eyebrow("AUFGABEN", Republic.Subtle)
    possible.forEach { kind -> PremiumSwitchRow(kind.label, kind.text, kind.name in kinds, { on -> kinds = if (on) kinds + kind.name else kinds - kind.name }, Modifier.testTag("mandate_kind_${kind.name}")) }
    Eyebrow("EINHEITEN", Republic.Subtle)
    reach.fleets.mapNotNull { world.fleetsById[it] }.forEach { f -> PremiumSwitchRow(f.name, "${world.shipsByFleet[f.id].orEmpty().size} Schiffe · ${world.location(f)}", f.id.value !in without, { on -> without = if (on) without - f.id.value else without + f.id.value }) }
    reach.formations.mapNotNull { world.formationsById[it] }.forEach { f -> PremiumSwitchRow(f.name, "${f.totalElements} Trupps · ${world.system(f.systemId).name}", f.id.value !in without, { on -> without = if (on) without - f.id.value else without + f.id.value }) }
    if (RoutineKind.PATROL.name in kinds || RoutineKind.ESCORT.name in kinds || RoutineKind.REINFORCE.name in kinds) {
        Eyebrow("REGIONEN", Republic.Subtle)
        val known = remember(world.systems) { world.systems.filter { it.controllerId == world.player.factionId }.map { it.region }.distinct().sorted() }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PremiumFilterChip("Alle", regions.isEmpty(), { regions = emptyList() })
            known.forEach { r -> PremiumFilterChip(r, r in regions, { regions = if (r in regions) regions - r else regions + r }) }
        }
    }
    Eyebrow("BUDGETRAHMEN", Republic.Subtle)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { MandateDesk.limits.forEachIndexed { i, l -> PremiumFilterChip(l.label(), i == frame, { frame = i }) } }
    Eyebrow("DIESE RESERVE BLEIBT", Republic.Subtle)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { MandateDesk.reserves.forEachIndexed { i, l -> PremiumFilterChip(l.label().ifBlank { "Keine" }, i == keep, { keep = i }) } }
    Eyebrow("DAUER", Republic.Subtle)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(14, 30, 60).forEach { d -> PremiumFilterChip("$d Tage", d == days, { days = d }) } }
    Eyebrow("RISIKO", Republic.Subtle)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { RoutineRisk.entries.forEach { r -> PremiumFilterChip(r.label, r == risk, { risk = r }) } }
    Caption(risk.text)
    val tasks = possible.filter { it.name in kinds }.toSet()
    fun Set<EntityId>.chosen() = filter { it.value !in without }.toSet()
    val scope = RoutineScope(tasks, reach.fleets.chosen(), reach.formations.chosen(), if (RoutineKind.PRODUCTION in tasks || RoutineKind.REPAIR in tasks) reach.yards else emptySet(), if (RoutineKind.TRAINING in tasks) reach.schools else emptySet(), regions.toSet(), MandateDesk.reserves[keep], risk)
    val order = SocietyOrder.Entrust(EntityId("cmd.preview"), world.playerId, who, scope, MandateDesk.limits[frame], days)
    val problem = MandateDesk.check(world, order)
    if (problem == null) {
        val forecast = remember(world, scope, who) { MandateDesk.forecast(world, who, scope) }
        RepublicSectionHeader("Kostenprognose")
        RepublicPanel(Modifier.fillMaxWidth().testTag("mandate_forecast")) {
            Line("Sofort fällig", forecast.now.label().ifBlank { "nichts" }); RepublicHairline()
            Line("Danach je Woche, etwa", forecast.weekly.label().ifBlank { "nichts" })
            forecast.lines.forEach { Caption("· $it") }
        }
    }
    PremiumPrimaryButton("Vollmacht erteilen", { model.submitNaval(close) { id, _ -> order.copy(id = id) } }, Modifier.fillMaxWidth().testTag("mandate_confirm"), icon = Glyphs.Handshake, enabled = problem == null && !model.busy,
        disabledReason = when (problem) { null -> null; Rejection.ALREADY_EXISTS -> "Einer der Verbände hat schon eine Vertretung."; Rejection.QUEUE_FULL -> "Mehr als ${MandateDesk.ACTIVE} Vollmachten gleichzeitig sind nicht möglich."; Rejection.INVALID -> "Wähle mindestens eine Aufgabe und eine Einheit."; else -> rejectionText(problem) })
}

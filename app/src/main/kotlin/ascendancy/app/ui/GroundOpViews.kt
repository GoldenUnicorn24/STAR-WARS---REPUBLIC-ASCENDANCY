@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ascendancy.app.ui

import ascendancy.app.art.hasArtwork
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.currentArtCatalog
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.GroundBattle
import ascendancy.simulation.GroundEngine
import ascendancy.simulation.MilitaryOrder
import ascendancy.simulation.MilitaryRules
import ascendancy.simulation.Quote
import ascendancy.simulation.Rejection

/** What the troops are to do on a foreign world, and who goes with them. Every goal is checked by the rules before it can be ordered. */
@Composable
internal fun LandingChoice(world: WorldState, formation: GroundFormation, system: StarSystem, model: CampaignViewModel, open: (Detail) -> Unit) {
    val goals = if (formation.embarkedFleetId == null) listOf(GroundGoal.SEIZE, GroundGoal.RESCUE, GroundGoal.SUPPORT, GroundGoal.EVACUATE) else listOf(GroundGoal.SEIZE, GroundGoal.RESCUE, GroundGoal.SUPPORT)
    val offered = goals.map { if (it == GroundGoal.SEIZE && system.ownerId == formation.factionId) GroundGoal.LIBERATE else it }
        .filter { it != GroundGoal.RESCUE || Custody.heldAt(world, system.id, formation.factionId).any { r -> r.known(world.hour) } }
    var goal by rememberSaveable(formation.id.value) { mutableStateOf(offered.first()) }
    if (goal !in offered) goal = offered.first()
    val company = world.groundFormations.filter { it.id != formation.id && it.totalElements > 0 && it.embarkedFleetId == formation.embarkedFleetId && it.systemId == formation.systemId && world.canCommandGround(world.playerId, it) && world.activeGroundOpFor(it.id) == null }
    var left by rememberSaveable(formation.id.value + "/left") { mutableStateOf(emptyList<String>()) }
    val others = company.filter { it.id.value !in left }.map { it.id }.toSet()
    val obstacle = MilitaryRules.startGroundOp(world, world.playerId, formation.id, system.id, goal, others)
    RepublicSectionHeader("Einsatz auf ${system.name}")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        offered.forEach { PremiumFilterChip(it.label, it == goal, { goal = it }, Modifier.testTag("goal_${it.name}")) }
    }
    Caption(goal.brief)
    company.forEach { f -> PremiumSwitchRow(f.name, "${number(f.manpower.toLong())} Personal, geht mit an Land.", f.id.value !in left, { on -> left = if (on) left - f.id.value else left + f.id.value }) }
    val defenders = world.groundFormations.filter { it.systemId == system.id && it.embarkedFleetId == null && it.totalElements > 0 && MilitaryRules.isHostileFaction(world, formation.factionId, it.factionId) }
    val mine = GroundEngine.formationPower(world, others + formation.id); val theirs = GroundEngine.formationPower(world, defenders.map { it.id }.toSet())
    Caption(when {
        defenders.isEmpty() -> "Der Stab kennt keine Garnison vor Ort."
        mine * 10 > theirs * 16 -> "Lage nach Einschätzung des Stabs: deutlich überlegen."
        mine * 10 > theirs * 11 -> "Lage nach Einschätzung des Stabs: überlegen."
        mine * 10 > theirs * 8 -> "Lage nach Einschätzung des Stabs: ausgeglichen. Die Garnison kämpft aus vorbereiteten Stellungen."
        else -> "Lage nach Einschätzung des Stabs: unterlegen."
    })
    PremiumPrimaryButton(
        label = if (goal == GroundGoal.EVACUATE) "Ausbruch befehlen" else "Bodenoperation starten",
        onClick = { model.submitNaval({ model.world.value?.activeGroundOpFor(formation.id)?.let { open(Detail(DetailKind.GROUND_OP, it.id)) } }) { id, actor -> MilitaryOrder.StartGroundOp(id, actor, formation.id, system.id, goal, others) } },
        modifier = Modifier.fillMaxWidth().testTag("start_ground_op"), icon = Glyphs.Flag, enabled = obstacle == null && !model.busy,
        disabledReason = obstacle?.let { if (goal == GroundGoal.EVACUATE && it == Rejection.TRANSPORT_REQUIRED) "Im Orbit wartet kein eigener Verband mit genug Platz." else rejectionText(it) },
    )
}

private fun WorldState.troopName(type: EntityId) = GroundUnitCatalog.specs[type]?.name ?: "Trupp"

@Composable
internal fun GroundOpFile(world: WorldState, id: EntityId, model: CampaignViewModel, open: (Detail) -> Unit, resume: () -> Unit) {
    val active = world.groundOperations.firstOrNull { it.id == id }
    val report = world.groundReports.firstOrNull { it.id == id || it.operationId == id }
    if (active != null) RunningGroundOp(world, active, model, open, resume)
    else if (report != null) FinishedGroundOp(world, report, model, open)
    else EmptyStatePanel(Glyphs.Flag, "Operationsakte nicht verfügbar", "Zu dieser Kennung liegt kein aktiver oder abgeschlossener Bodenbericht vor.")
}

@Composable
private fun RunningGroundOp(world: WorldState, op: GroundOperation, model: CampaignViewModel, open: (Detail) -> Unit, resume: () -> Unit) {
    val sys = world.system(op.systemId)
    val art = currentArtCatalog().resolvePlanet(sys.id)
    val subtitle = "${op.goal.label} · nächste Phase in ${duration(op.nextPhaseHour - world.hour)}"
    if (art != null || hasArtwork(SceneArt.Ground)) HeroArtworkBanner(if (hasArtwork(SceneArt.Ground)) SceneArt.Ground else art!!.id, "BODENOPERATION · ${op.phase.label.uppercase()}", "Einsatz auf ${sys.name}", subtitle, { StatusBadge(op.phase.label, Republic.Crimson) }, Republic.Crimson)
    else {
        Eyebrow("BODENOPERATION · ${op.phase.label.uppercase()}", Republic.Crimson)
        Text("Einsatz auf ${sys.name}", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        Caption(subtitle)
    }
    Caption(op.goal.brief)
    val side = GroundBattle.side(world, op, world.playerId)
    val modern = op.rules >= GroundOperation.MAP
    if (world.ground?.operationId == op.id) PremiumPrimaryButton("Gefecht fortsetzen", resume, Modifier.fillMaxWidth().testTag("ground_resume"), icon = Glyphs.Crosshair)
    else if (side != null && modern) {
        val obstacle = GroundBattle.obstacle(world, world.playerId, op)
        PremiumPrimaryButton("Selbst führen", { model.beginGround(op.id, resume) }, Modifier.fillMaxWidth().testTag("ground_lead"), icon = Glyphs.Crosshair, enabled = obstacle == null && !model.busy,
            disabledReason = when (obstacle) {
                null -> null
                Rejection.NOT_PRESENT -> "Du bist nicht vor Ort. Reise zum System oder gehe vor dem Abflug an Bord. Dieses Gefecht führen die Offiziere."
                Rejection.INVALID -> "Es gibt keine Garnison, gegen die ein Gefecht zu führen wäre."
                else -> rejectionText(obstacle)
            })
        Caption("Oder lass die Zeit weiterlaufen: Dann kämpfen die Offiziere auf derselben Karte nach deiner Direktive.")
    } else if (!modern) Caption("Diese Operation begann vor der Umstellung auf Gefechtskarten. Sie läuft nach den alten Regeln zu Ende.")
    if (side != null && world.ground == null) {
        RepublicSectionHeader("Direktive")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TacticalDirective.entries.forEach { directive ->
                val chosen = (if (side) op.attackerDirective else op.defenderDirective) == directive
                PremiumActionButton(label = directive.label, icon = if (chosen) Glyphs.Check else Glyphs.Flag, accent = if (chosen) Republic.Mint else Republic.Blue,
                    onClick = { model.submitNaval({}) { cmd, actor -> MilitaryOrder.GroundDirective(cmd, actor, op.id, directive) } }, modifier = Modifier.weight(1f))
            }
        }
    }
    RepublicSectionHeader("Beteiligte Verbände")
    op.formations.mapNotNull { world.formationsById[it] }.forEach { f ->
        // The staff reports numbers only for the own side.
        val own = f.factionId == world.player.factionId
        FileLink(f.name, if (own) "${f.totalElements} Trupps · Bereitschaft ${f.readiness} % · Moral ${f.morale} % · Versorgung ${f.supply} %" else "Gegnerischer Verband, Stärke nicht gesichert",
            Glyphs.Flag, if (own) Republic.Blue else Republic.Red) { open(Detail(DetailKind.FORMATION, f.id)) }
    }
    if (op.roundLog.isNotEmpty()) {
        RepublicSectionHeader("Verlauf")
        RepublicPanel(Modifier.fillMaxWidth()) { op.roundLog.forEachIndexed { i, line -> if (i > 0) RepublicHairline(); Text(line, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper) } }
    }
}

@Composable
private fun FinishedGroundOp(world: WorldState, report: GroundReport, model: CampaignViewModel, open: (Detail) -> Unit) {
    val sys = world.system(report.systemId)
    val attacked = report.attackerFactionId == world.player.factionId
    val involved = attacked || report.defenderFactionId == world.player.factionId
    val won = report.victorFactionId?.let { it == world.player.factionId }
    Eyebrow("BODENBERICHT · ${galacticDate(report.endHour)}", Republic.Crimson)
    Text("${report.goal.label} · ${sys.name}", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    Caption(report.summary)
    CompactMetricStrip(listOf(
        Triple("AUSGANG", if (!involved) report.grade?.label ?: "Entschieden" else if (won == null) "Teilweise" else if (won) "Erfolg" else "Niederlage", if (won == true) Republic.Mint else if (won == null) Republic.Amber else Republic.Red),
        Triple("FÜHRUNG", if (report.led) "Persönlich" else "Offiziere", Republic.Blue),
        Triple("DAUER", duration(report.durationHours.toLong()), Republic.Paper),
    ), Modifier.testTag("ground_report"))
    val ours = if (attacked) listOf(report.attackerLosses, report.attackerWounded, report.attackerDamaged, report.attackerMissing) else listOf(report.defenderLosses, report.defenderWounded, report.defenderDamaged, report.defenderMissing)
    if (involved) {
        RepublicSectionHeader("Eigene Bilanz")
        RepublicPanel(Modifier.fillMaxWidth()) {
            Line("Ausgefallene Trupps", "${ours[0]}"); RepublicHairline(); Line("Verwundete", number(ours[1].toLong())); RepublicHairline(); Line("Beschädigte Fahrzeuge", "${ours[2]}"); RepublicHairline(); Line("Vermisste", number(ours[3].toLong()))
            if (report.freed > 0) { RepublicHairline(); Line("Befreite", number(report.freed.toLong())) }
            if (ours[0] > 0) Caption("Stark geschwächte Trupps werden zusammengelegt. Verwundete werden beim Versorgen des Verbands behandelt.")
        }
    }
    report.record?.let { record ->
        RepublicSectionHeader("Trupps im Gefecht")
        RepublicPanel(Modifier.fillMaxWidth()) {
            record.squads.filter { it.attacker == attacked || !involved }.groupBy { it.type }.entries.forEachIndexed { i, (type, list) ->
                if (i > 0) RepublicHairline()
                Line(world.troopName(type), "${list.sumOf { it.before } / list.size} → ${list.sumOf { it.after } / list.size} % · Wirkung ${number(list.sumOf { it.dealt }.toLong())}")
            }
        }
    }
    // What follows from it. Only things that can really be done now.
    val mine = report.formations.mapNotNull { world.formationsById[it] }.filter { it.factionId == world.player.factionId && world.canCommandGround(world.playerId, it) }
    val missing = world.custody.filter { it.causeId == report.id && it.factionId == world.player.factionId }
    if (mine.isNotEmpty() || missing.isNotEmpty()) {
        RepublicSectionHeader("Nächste Schritte")
        mine.forEach { f ->
            val refit = MilitaryRules.refitFormation(world, world.playerId, f.id)
            if (refit is Quote.Available) PremiumSecondaryButton("${f.name} versorgen · ${refit.value.label()}", { model.submitNaval({}) { id, actor -> MilitaryOrder.RefitFormation(id, actor, f.id) } }, Modifier.fillMaxWidth().testTag("report_refit"), icon = Glyphs.Construction, enabled = !model.busy)
            FileLink(f.name, when { f.totalElements == 0 -> "Aufgerieben. Ersatz ausbilden."; f.embarkedFleetId != null -> "Wieder an Bord"; else -> "Hält ${world.system(f.systemId).name}" }, Glyphs.Flag, Republic.Blue) { open(Detail(DetailKind.FORMATION, f.id)) }
        }
        if (missing.isNotEmpty()) FileLink("Vermisste und Gefangene", "${missing.sumOf { it.men }} Personen aus diesem Gefecht", Glyphs.Badge, Modifier.testTag("report_missing"), Republic.Amber) { open(Detail(DetailKind.CUSTODY)) }
    }
    if (report.roundLog.isNotEmpty()) {
        RepublicSectionHeader("Verlauf")
        RepublicPanel(Modifier.fillMaxWidth()) { report.roundLog.forEachIndexed { i, line -> if (i > 0) RepublicHairline(); Text(line, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper) } }
    }
    FileLink(sys.name, "Systemakte öffnen", Glyphs.Public, allegianceColor(world.allegiance(sys))) { open(Detail(DetailKind.SYSTEM, sys.id)) }
}

@Composable
internal fun Line(label: String, value: String) = Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { KeyValueRow(label, value) }

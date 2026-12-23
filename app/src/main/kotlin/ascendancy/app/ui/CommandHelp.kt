package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Takes the clock to something that is already under way. Without [kind] it is the nearest of all. */
@Composable
internal fun TimeJump(world: WorldState, model: CampaignViewModel, kind: TimeTargets.Kind? = null, modifier: Modifier = Modifier.fillMaxWidth()) {
    val target = remember(world, kind) { TimeTargets.of(world).firstOrNull { kind == null || it.kind == kind } } ?: return
    // A new hour is a new button, or the protection against double taps swallows the next jump.
    key(world.hour) { TimeButton(world, model, target, modifier.testTag("time_jump")) }
}

@Composable
internal fun TimeButton(world: WorldState, model: CampaignViewModel, target: TimeTargets.Target, modifier: Modifier = Modifier.fillMaxWidth(), done: () -> Unit = {}) = Column {
    SecondaryAction("${target.label} · ${duration(target.hour - world.hour)}", { model.skipTo(target.hour); done() }, modifier, Glyphs.FastForward, !model.busy)
    // On a short screen the button alone has to do, the clock above says the rest.
    if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 780) Text("${target.detail} · ${timestamp(target.hour)}", Modifier.padding(start = 2.dp, top = 2.dp), style = Os.note, color = Os.quiet)
}

/** One line: what is there, what comes next. The complete account is one touch further. */
@Composable
internal fun ServiceAccount(world: WorldState, open: (Detail) -> Unit) {
    val daily = Finance.daily(world)
    val note = if (world.rules.unlimitedResources) "Unbegrenzte Mittel im Kreativmodus" else
        "${number(world.account.balance.alloy)} Legierung · ${number(world.account.balance.fuel)} Treibstoff\nNächste Zuteilung in ${duration(Finance.nextAllocation(world) - world.hour)}: +${number(daily.credits)} Cr"
    OsRow("Dienstkonto", note, Modifier.testTag("today_account"), value = "${number(world.account.balance.credits)} Cr",
        lead = { SignThumb(Glyphs.AccountBalance) }) { open(Detail(DetailKind.LEDGER)) }
}

/** The help of this campaign. It is offered once, can be put away at any time and never gives an order itself. */
@Composable
internal fun GuideCard(world: WorldState, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    when (world.service.guide.mode) {
        GuideMode.OFF -> QuietAction("Starthilfe einschalten", !model.busy, Modifier.testTag("guide_on")) { model.guide(GuideMode.ON) }
        GuideMode.OFFERED -> Panel("guide_offer") {
            Text("Starthilfe gewünscht?", style = Os.title, color = Os.text)
            Caption("Sie zeigt ${GuideDesk.steps(world).size} Schritte und hakt ab, was wirklich geschehen ist. Du kannst sie jederzeit ausblenden.")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
                SecondaryAction("Einschalten", { model.guide(GuideMode.ON) }, Modifier.weight(1f).testTag("guide_accept"), enabled = !model.busy)
                TextButton({ model.guide(GuideMode.OFF) }, Modifier.heightIn(min = Os.touch).testTag("guide_decline"), enabled = !model.busy) { Text("Nein, danke") }
            }
        }
        GuideMode.ON -> {
            val entries = remember(world) { GuideDesk.entries(world) }
            val next = entries.firstOrNull { !it.done }
            Panel("guide") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Starthilfe · ${entries.count { it.done }} von ${entries.size}", Modifier.weight(1f), style = Os.note, color = Os.action)
                    TextButton({ model.guide(GuideMode.OFF) }, Modifier.heightIn(min = Os.touch).testTag("guide_hide"), enabled = !model.busy) { Text("Ausblenden") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    entries.forEach { Box(Modifier.weight(1f).height(3.dp).background(if (it.done) Os.good else if (it == next) Os.action else Os.line)) }
                }
                if (next == null) Caption("Alles einmal erledigt. Ab jetzt kennst du den ganzen Kreislauf.")
                else {
                    Text(next.step.title, Modifier.testTag("guide_step"), style = Os.title, color = Os.text)
                    Caption(next.step.text)
                    next.missing?.let { Caption(it, color = Os.warning) }
                    val way = remember(world, next) { way(world, next.step) }
                    if (way != null) SecondaryAction(way.first, { when (val to = way.second) { is Detail -> open(to); is Destination -> go(to) } }, Modifier.testTag("guide_show"))
                }
            }
        }
    }
}

@Composable
private fun Panel(tag: String, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().plate()
    .padding(horizontal = 16.dp, vertical = 12.dp).testTag(tag), verticalArrangement = Arrangement.spacedBy(Os.s), content = content)

/** The real page for a step. Steps that happen on this page have none. */
private fun way(world: WorldState, step: GuideDesk.Step): Pair<String, Any>? {
    val yard = world.shipyards.firstOrNull { world.canCommission(world.playerId, it) }
    val fleet = world.fleets.filter { world.canCommand(world.playerId, it) }.let { list -> list.firstOrNull { world.activeBattleForFleet(it.id) != null } ?: list.firstOrNull { it.id == world.service.active?.fleet } ?: list.firstOrNull() }
    val school = world.facilities.firstOrNull { world.canTrainAt(world.playerId, it) }
    val battle = fleet?.let { world.activeBattleForFleet(it.id) }
    return when (step) {
        GuideDesk.Step.BUILD, GuideDesk.Step.COMPLETE -> yard?.let { "Werft öffnen" to Detail(DetailKind.YARD, it.id) }
        GuideDesk.Step.TRAIN -> school?.let { "Ausbildung öffnen" to Detail(DetailKind.TRAINING, it.id) }
        GuideDesk.Step.REINFORCE, GuideDesk.Step.REPAIR -> fleet?.let { "Verband öffnen" to Detail(DetailKind.FLEET, it.id) }
        GuideDesk.Step.BATTLE -> battle?.let { "Zum Gefecht" to Detail(DetailKind.BATTLE, it.id) } ?: fleet?.let { "Verband öffnen" to Detail(DetailKind.FLEET, it.id) }
        GuideDesk.Step.PRACTICE -> "Person öffnen" to Destination.PROFILE
        GuideDesk.Step.MEET -> "Kontakte öffnen" to Destination.HOLONET
        else -> null
    }
}

/** Short line for an offer in the list of choices. */
internal fun offerLine(world: WorldState, offer: Duty): String {
    val outlook = DutyOutlook.of(world, offer)
    return listOfNotNull(
        when (offer.kind) {
            DutyKind.STRIKE -> "Feindkontakt, ${outlook.enemyShips} ${if (outlook.enemyShips == 1) "Schiff" else "Schiffe"}"
            DutyKind.LANDING -> "Bodeneinsatz"
            DutyKind.ESCORT, DutyKind.PATROL -> "Geleit und Patrouille"
            DutyKind.BUILDUP -> "Bauen und versorgen"
            else -> "Dienst am Ort"
        },
        outlook.travelHours?.let { "Anflug ${duration(it.toLong())}" },
        outlook.grant?.let { "+${number(it.credits)} Cr" },
    ).joinToString(" · ")
}

/** Facts of the briefing, all taken from the rules that decide later. */
@Composable
internal fun OutlookLines(world: WorldState, duty: Duty) {
    val outlook = remember(world, duty) { DutyOutlook.of(world, duty) }
    if (outlook.travelHours != null) FactLine("Anflug", "${duration(outlook.travelHours!!.toLong())} · ${outlook.fuel} Treibstoff")
    if (outlook.ownShips > 0) FactLine("Eigene Mittel", "${outlook.ownShips} ${if (outlook.ownShips == 1) "Schiff" else "Schiffe"}")
    if (outlook.contact) FactLine("Gegner, gemeldet", "${outlook.enemyShips} ${if (outlook.enemyShips == 1) "Schiff" else "Schiffe"}")
    outlook.odds?.let { FactLine("Einschätzung des Stabs", "${it.first} bis ${it.last} % Siegaussicht", tint = if (it.first >= 55) Os.good else Os.warning) }
    if (outlook.contact) Caption("Risiko: Schäden und Verluste bleiben. Rückzug ist im Gefecht möglich.")
    outlook.grant?.let { FactLine("Zuweisung bei Erfolg", it.signedLabel(), tint = Os.good); Caption("Teilerfolg bringt die Hälfte. Das Geld geht an das Dienstkonto.") }
}

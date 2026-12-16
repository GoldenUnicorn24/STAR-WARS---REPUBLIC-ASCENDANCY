package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Supply of a fleet at a glance: is it running, how long does it last, where does the next delivery come from. */
@Composable
internal fun FleetSupply(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    if (ships.isEmpty()) return
    val state = remember(world, fleet.id) { LogisticsDesk.state(world, fleet) }
    val note = fleet.supply
    val (headline, tint) = supplyHeadline(state)
    OsSection("Versorgung")
    Column(Modifier.testTag("fleet_supply"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
            Icon(Glyphs.Layers, null, Modifier.size(20.dp), tint = tint)
            Column(Modifier.weight(1f)) {
                Text(headline, style = MaterialTheme.typography.titleSmall, color = Os.text)
                Text(supplyOutlook(world, state), style = Os.body, color = Os.quiet)
            }
        }
        if (state.tenders > 0) {
            StockBar("Vorräte", state.stock.provisions, state.capacity.provisions)
            StockBar("Treibstoff", state.stock.fuel, state.capacity.fuel)
            StockBar("Munition", state.stock.munition, state.capacity.munition)
        }
        Column {
            FactLine("Versorgungsschiffe", if (state.tenders == 0) "keine Pelta im Verband" else "${state.tenders} ${if (state.tenders == 1) "Pelta" else "Peltas"}", tint = if (state.adequate) Os.text else Os.warning)
            FactLine("Verbrauch am Tag", if (state.days == null) "an der Basis gedeckt" else "${number(state.dailyUse.toLong())} Einheiten Vorräte")
            FactLine("Reicht noch", state.days?.let { if (it == 0) "weniger als einen Tag" else "$it ${if (it == 1) "Tag" else "Tage"}" } ?: "unbegrenzt, solange der Verband hier liegt", tint = if ((state.days ?: 99) < 5) Os.danger else Os.text)
            FactLine("Niedrigster Stand an Bord", "${state.lowest} %", tint = Os.condition(state.lowest))
            if (note != null && note.delivered.total > 0) FactLine("Zuletzt verteilt", "${number(note.delivered.total.toLong())} Einheiten" + if (note.cost.credits > 0) " · ${number(note.cost.credits)} Cr" else "")
            if (note != null && note.serviced + note.repaired > 0) FactLine("Automatisch erledigt", listOfNotNull(
                note.serviced.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Staffel" else "Staffeln"} versorgt" }, note.repaired.takeIf { it > 0 }?.let { "$it Punkte Wartung" }).joinToString(" · "))
        }
        if (!state.adequate) Caption("Die Versorgungsschiffe sind für diesen Verband zu klein. Eine weitere Pelta verlängert die Einsatzdauer.", color = Os.warning)
        if (world.canCommand(world.playerId, fleet)) PremiumSwitchRow("Automatische Versorgung", "Werften, Basen und Peltas füllen Schiffe, Hangars und Vorräte jeden Tag auf.", fleet.autoSupply,
            { on -> model.submitNaval({}) { id, actor -> Order.SetSupply(id, actor, fleet.id, on) } }, Modifier.testTag("supply_auto"))
    }
}

internal fun supplyHeadline(state: SupplyState) = when {
    state.source == SupplySource.PAUSED -> "Versorgung ausgesetzt" to Os.warning
    state.lowest < LogisticsDesk.LOW -> "Vorräte knapp" to Os.danger
    state.source == SupplySource.BASE -> "Wird an der Basis versorgt" to Os.good
    state.source == SupplySource.TENDER -> "Läuft über Versorgungsschiffe" to Os.good
    state.source == SupplySource.LOCAL -> "Eingeschränkte Lieferung vor Ort" to Os.action
    else -> "Lebt von eigenen Vorräten" to Os.warning
}

private fun supplyOutlook(world: WorldState, state: SupplyState): String = state.next.let { next ->
    when {
        next == null -> "Keine Basis auf einer freien Route erreichbar."
        next.travel == 0 -> "Nächste Lieferung ${timestamp(next.hour!!)}"
        next.hour != null -> "Nachschub bei Ankunft in ${world.system(next.systemId).name}, ${timestamp(next.hour!!)}"
        else -> "Nächste Basis ${world.system(next.systemId).name}, ${duration(next.travel!!.toLong())} entfernt"
    }
}

@Composable
private fun StockBar(label: String, value: Int, limit: Int) = Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    val share = if (limit == 0) 0 else value * 100 / limit
    Row { Text(label, Modifier.weight(1f), style = Os.note, color = Os.quiet); Text("${number(value.toLong())} von ${number(limit.toLong())}", style = Os.note, color = Os.text) }
    RepublicProgressBar(share / 100f, color = Os.condition(share))
}

/** What the ship has on board. */
@Composable
internal fun ShipStores(ship: Ship) = Column(Modifier.testTag("ship_stores")) {
    with(ship.systems) {
        FactLine("Vorräte", "$supply %", tint = Os.condition(supply)); FactLine("Munition", "$ammo %", tint = Os.condition(ammo)); FactLine("Treibstoff", "$fuel % · ${ship.rangeInLegs} Etappen", tint = Os.condition(fuel))
    }
    FactLine("Wartung", when { ship.wear < 25 -> "in Ordnung"; ship.wear < 50 -> "steht bald an"; else -> "fällig, erhöhter Verbrauch" }, tint = if (ship.wear < 50) Os.text else Os.warning)
    if (ship.tender) FactLine("Ladung für den Verband", ship.hold.let { "${number(it.total.toLong())} von ${number(Logistics.CAPACITY.total.toLong())} Einheiten" })
}

/** Every point of damage has a date and a cause. */
@Composable
internal fun DamageFile(world: WorldState, ship: Ship, open: (Detail) -> Unit) {
    OsSection("Schäden und Instandsetzung")
    if (ship.history.isEmpty()) { Caption("Keine Einträge. Hyperraumflüge beschädigen ein Schiff nicht."); return }
    Column(Modifier.testTag("ship_damage")) {
        ship.history.asReversed().forEach { entry ->
            val mended = entry.cause == DamageCause.REPAIRED
            val report = entry.sourceId?.let { source -> world.battleReports.find { it.battleId == source } }
            OsRow(if (mended) "Instand gesetzt · ${entry.note}" else entry.note.ifBlank { entry.cause.label },
                "${galacticDate(entry.hour)} · ${entry.cause.label}\n" + entry.loss.entries.sortedByDescending { it.value }.joinToString(" · ") { (part, points) -> "${part.label} ${if (mended) "+" else "−"}$points" },
                state = if (report != null) "Bericht" else null, tint = if (mended) Os.good else Os.warning) { if (report != null) open(Detail(DetailKind.BATTLE, report.id)) }
        }
    }
}

/** Craft, pilots, fuel and munition of a squadron, each on its own. */
@Composable
internal fun SquadronState(group: AirGroup) = Column(Modifier.testTag("squadron_${group.id.value}")) {
    FactLine("Einsatzbereit", "${group.flyable} von ${group.maxStrength} Maschinen", tint = Os.condition(group.flyable * 100 / group.maxStrength))
    if (group.damaged > 0) FactLine("In Reparatur", "${group.damaged}", tint = Os.warning)
    if (group.missing > 0) FactLine("Fehlen", "${group.missing} zerstört", tint = Os.danger)
    if (group.spec.piloted) FactLine("Besatzungen", "${group.pilots} von ${group.maxStrength}", tint = if (group.pilots < group.strength) Os.warning else Os.text)
    FactLine("Treibstoff und Munition", "${group.fuel} % · ${group.ammo} %", tint = Os.condition(minOf(group.fuel, group.ammo)))
}

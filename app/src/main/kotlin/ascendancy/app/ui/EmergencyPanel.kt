package ascendancy.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private sealed interface PendingEmergencyAction {
    data class Repair(val ship: Ship, val kind: EmergencyOrderKind, val plan: EmergencyPlan) : PendingEmergencyAction
    data class Tow(val ship: Ship, val plan: EmergencyPlan) : PendingEmergencyAction
    data class Scrap(val ship: Ship, val plan: EmergencyPlan) : PendingEmergencyAction
    data class Split(val fleet: Fleet, val plan: SplitBlockedPlan) : PendingEmergencyAction
    data class Cancel(val order: EmergencyOrder, val refund: Resources) : PendingEmergencyAction
}

/**
 * RepublicOS 7 Emergency Flight Panel displayed directly under a blocked departure/return action.
 * Lists every concrete ship/system blocker (current vs. minimum) and offers real rule-based recovery paths.
 */
@Composable
internal fun EmergencyFlightPanel(
    world: WorldState,
    fleet: Fleet,
    destination: EntityId,
    diagnosis: FleetTravelDiagnosis,
    model: CampaignViewModel,
    heading: String = "RÜCKREISE BLOCKIERT",
) {
    var pending by remember(fleet.id, world.hour) { mutableStateOf<PendingEmergencyAction?>(null) }
    val accent = if (diagnosis.canDepart) Republic.Mint else Republic.Amber

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("emergency_flight_panel"),
        shape = Republic.SmallCorner,
        color = Republic.Base,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Eyebrow(if (diagnosis.canDepart) "NOTFALLAUFTRÄGE AKTIV" else heading, accent)
            if (diagnosis.blockers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (blocker in diagnosis.blockers) {
                        Text(
                            text = "• ${blocker.summary}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Republic.Paper,
                        )
                    }
                }
            }

            if (diagnosis.activeOrders.isNotEmpty()) {
                RepublicHairline()
                Eyebrow("LAUFENDE NOTFALLAUFTRÄGE", Republic.Blue)
                for (order in diagnosis.activeOrders) {
                    val shipName = world.ships.singleOrNull { it.id == order.shipId }?.name ?: order.shipId.value
                    val rem = (order.readyHour - world.hour).coerceAtLeast(0)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "$shipName · ${order.kind.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Republic.Paper,
                        )
                        Caption("Fertig ${timestamp(order.readyHour)} (noch $rem h) · Reserviert: ${order.paid.label().ifBlank { "Kostenfrei" }}")
                        val cancelQuote = EmergencyRepairDesk.quoteCancel(world, world.playerId, order.id)
                        if (cancelQuote is Quote.Available) {
                            PremiumSecondaryButton(
                                label = "Notfallauftrag abbrechen",
                                onClick = { pending = PendingEmergencyAction.Cancel(order, cancelQuote.value) },
                                modifier = Modifier.fillMaxWidth().testTag("emergency_cancel_${order.id.value}"),
                                enabled = !model.busy,
                            )
                        }
                    }
                }
            }

            val splitQuote = EmergencyRepairDesk.quoteSplitBlocked(world, world.playerId, fleet.id)
            if (!diagnosis.canDepart && splitQuote is Quote.Available) {
                RepublicHairline()
                val plan = splitQuote.value
                PremiumSecondaryButton(
                    label = "Flotte teilen · ${plan.blockedShipIds.size} Havaristen zurücklassen",
                    onClick = { pending = PendingEmergencyAction.Split(fleet, plan) },
                    modifier = Modifier.fillMaxWidth().testTag("emergency_split"),
                    enabled = !model.busy,
                )
            }

            val blockedShips = world.shipsByFleet[fleet.id].orEmpty().filter { it.id in diagnosis.blockedShipIds && !world.inRepair(it) }
            for (ship in blockedShips) {
                RepublicHairline()
                Text(
                    text = "${ship.name} · ${world.hull(ship.hullId).name}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Republic.Paper,
                )
                ShipEmergencyButtons(world, ship, model) { pending = it }
            }

            // Optional per-fleet Auto Emergency Repair policy (default OFF on old saves)
            val policy = world.autoRepairPolicies[fleet.id] ?: AutoEmergencyRepairPolicy()
            val canCmdFleet = world.canCommand(world.playerId, fleet)
            RepublicHairline()
            Eyebrow("AUTO-NOTREPARATUR · ${if (policy.enabled) "AKTIV" else "AUS (OPT-IN)"}", if (policy.enabled) Republic.Mint else Republic.Muted)
            KeyValueRow("Budget / Reserve", "${number(policy.maxCreditsPerIncident)} Cr max · ${number(policy.minCreditReserve)} Cr Reserve")
            KeyValueRow("Priorität", "${policy.priority.label} · Bezahltes Abschleppen: ${if (policy.allowPaidTow) "Ja" else "Nein"}")
            if (canCmdFleet) {
                ChoiceLine(
                    options = RepairPriority.entries.map { it to it.label },
                    selected = policy.priority,
                    onSelect = { nextPrio ->
                        model.submit { id, actor ->
                            EmergencyCommand.ConfigureAutoRepair(id, actor, fleet.id, policy.copy(priority = nextPrio))
                        }
                    },
                )
                PremiumSecondaryButton(
                    label = if (policy.enabled) "Auto-Notreparatur deaktivieren" else "Auto-Notreparatur aktivieren (${number(policy.maxCreditsPerIncident)} Cr)",
                    onClick = {
                        model.submit { id, actor ->
                            EmergencyCommand.ConfigureAutoRepair(id, actor, fleet.id, policy.copy(enabled = !policy.enabled))
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("emergency_toggle_auto_repair"),
                    enabled = !model.busy,
                )
            }
        }
    }

    EmergencyConfirmationDialog(world, pending, model) { pending = null }
}

@Composable
internal fun ShipEmergencySection(world: WorldState, ship: Ship, model: CampaignViewModel) {
    var pending by remember(ship.id, world.hour) { mutableStateOf<PendingEmergencyAction?>(null) }
    val active = world.activeEmergencyOrderFor(ship.id)
    if (active != null) {
        val rem = (active.readyHour - world.hour).coerceAtLeast(0)
        Caption("${active.kind.label} bis ${timestamp(active.readyHour)} (noch $rem h)", color = Republic.Blue)
        val cancelQuote = EmergencyRepairDesk.quoteCancel(world, world.playerId, active.id)
        if (cancelQuote is Quote.Available) {
            PremiumSecondaryButton(
                label = "Notfallauftrag abbrechen",
                onClick = { pending = PendingEmergencyAction.Cancel(active, cancelQuote.value) },
                modifier = Modifier.fillMaxWidth().testTag("ship_emergency_cancel"),
                enabled = !model.busy,
            )
        }
    } else if (ship.damage > 0 || !ship.canJump) {
        ShipEmergencyButtons(world, ship, model) { pending = it }
    }
    EmergencyConfirmationDialog(world, pending, model) { pending = null }
}

@Composable
private fun ShipEmergencyButtons(
    world: WorldState,
    ship: Ship,
    model: CampaignViewModel,
    onSelect: (PendingEmergencyAction) -> Unit,
) {
    val peltaQuote = EmergencyRepairDesk.quotePeltaRepair(world, world.playerId, ship.id)
    if (peltaQuote is Quote.Available) {
        val p = peltaQuote.value
        PremiumSecondaryButton(
            label = "Pelta-Notreparatur · ${p.hours} h · ${p.cost.label().ifBlank { "Kostenfrei" }}",
            onClick = { onSelect(PendingEmergencyAction.Repair(ship, EmergencyOrderKind.PELTA_EMERGENCY, p)) },
            modifier = Modifier.fillMaxWidth().testTag("emergency_pelta_${ship.id.value}"),
            enabled = !model.busy,
        )
    }

    val fieldQuote = EmergencyRepairDesk.quoteFieldRepair(world, world.playerId, ship.id)
    if (fieldQuote is Quote.Available) {
        val p = fieldQuote.value
        PremiumSecondaryButton(
            label = "Feldreparatur · ${p.hours} h · ${p.cost.label().ifBlank { "Kostenfrei" }}",
            onClick = { onSelect(PendingEmergencyAction.Repair(ship, EmergencyOrderKind.FIELD_REPAIR, p)) },
            modifier = Modifier.fillMaxWidth().testTag("emergency_field_${ship.id.value}"),
            enabled = !model.busy,
        )
    }

    val onboardQuote = EmergencyRepairDesk.quoteOnboardRepair(world, world.playerId, ship.id)
    if (onboardQuote is Quote.Available) {
        val p = onboardQuote.value
        PremiumSecondaryButton(
            label = "Bordtechniker-Notreparatur · ${p.hours} h · ${p.cost.label().ifBlank { "Kostenfrei" }}",
            onClick = { onSelect(PendingEmergencyAction.Repair(ship, EmergencyOrderKind.ONBOARD_JURY_RIG, p)) },
            modifier = Modifier.fillMaxWidth().testTag("emergency_onboard_${ship.id.value}"),
            enabled = !model.busy,
        )
    } else if (!ship.canJump && onboardQuote is Quote.Blocked) {
        Caption("Bord-Notreparatur gesperrt: ${rejectionText(onboardQuote.reason)}", color = Republic.Subtle)
    }

    val towQuote = EmergencyRepairDesk.quoteTowSalvage(world, world.playerId, ship.id)
    if (towQuote is Quote.Available) {
        val p = towQuote.value
        PremiumSecondaryButton(
            label = "Abschleppen nach ${p.targetSystemName} · ${p.hours} h",
            onClick = { onSelect(PendingEmergencyAction.Tow(ship, p)) },
            modifier = Modifier.fillMaxWidth().testTag("emergency_tow_${ship.id.value}"),
            enabled = !model.busy,
        )
    }

    val scrapQuote = EmergencyRepairDesk.quoteEvacuateAndScrap(world, world.playerId, ship.id)
    if (scrapQuote is Quote.Available) {
        val p = scrapQuote.value
        PremiumSecondaryButton(
            label = if (p.salvageRefund.alloy > 0L) "Werft-Abwracken · ${p.hours} h (+${p.salvageRefund.alloy} Legierung)" else "Notfall-Evakuierung & Aufgabe · ${p.hours} h (0 Schrottwert)",
            onClick = { onSelect(PendingEmergencyAction.Scrap(ship, p)) },
            modifier = Modifier.fillMaxWidth().testTag("emergency_scrap_${ship.id.value}"),
            enabled = !model.busy,
        )
    }
}

@Composable
private fun EmergencyConfirmationDialog(
    world: WorldState,
    pending: PendingEmergencyAction?,
    model: CampaignViewModel,
    onDismiss: () -> Unit,
) {
    if (pending == null) return
    when (pending) {
        is PendingEmergencyAction.Repair -> {
            val p = pending.plan
            PremiumDecisionSheet(
                eyebrow = pending.kind.label,
                title = pending.ship.name,
                onDismiss = onDismiss,
                confirmLabel = "Auftrag starten",
                onConfirm = {
                    model.submitNaval(onDismiss) { id, actor ->
                        EmergencyCommand.StartRepair(id, actor, pending.ship.id, pending.kind, p.helperShipId)
                    }
                },
                confirmEnabled = !model.busy,
                confirmDisabledReason = null,
            ) {
                Caption(p.detail)
                Caption("Dauer · ${p.hours} h (fertig ${timestamp(world.hour + p.hours)})")
                Caption("Kosten · ${p.cost.label().ifBlank { "Kostenfrei" }}")
                Caption("Dienstkonto danach · ${(world.account.balance - p.cost).label().ifBlank { "0" }}")
            }
        }
        is PendingEmergencyAction.Tow -> {
            val p = pending.plan
            PremiumDecisionSheet(
                eyebrow = "Abschleppen & Bergung",
                title = pending.ship.name,
                onDismiss = onDismiss,
                confirmLabel = "Abschleppen starten",
                onConfirm = {
                    model.submitNaval(onDismiss) { id, actor ->
                        EmergencyCommand.StartTow(id, actor, pending.ship.id, p.helperShipId, p.targetSystemId)
                    }
                },
                confirmEnabled = !model.busy,
                confirmDisabledReason = null,
            ) {
                Caption(p.detail)
                Caption("Ankunft · ${timestamp(world.hour + p.hours)} (${p.hours} h)")
                Caption("Kosten · ${p.cost.label().ifBlank { "Kostenfrei" }}")
            }
        }
        is PendingEmergencyAction.Scrap -> {
            val p = pending.plan
            PremiumDecisionSheet(
                eyebrow = "Evakuieren & Abwracken",
                title = pending.ship.name,
                onDismiss = onDismiss,
                confirmLabel = "Evakuierung & Abwracken bestätigen",
                onConfirm = {
                    model.submitNaval(onDismiss) { id, actor ->
                        EmergencyCommand.StartEvacuateAndScrap(id, actor, pending.ship.id)
                    }
                },
                confirmEnabled = !model.busy,
                confirmDisabledReason = null,
            ) {
                Caption(p.detail)
                Caption("Das Schiff wird nach ${p.hours} h dauerhaft aus der Flotte entfernt.", color = Republic.Red)
            }
        }
        is PendingEmergencyAction.Split -> {
            val p = pending.plan
            PremiumDecisionSheet(
                eyebrow = "Flotte teilen",
                title = pending.fleet.name,
                onDismiss = onDismiss,
                confirmLabel = "Havaristen ausgliedern",
                onConfirm = {
                    model.submitNaval(onDismiss) { id, actor ->
                        EmergencyCommand.SplitBlocked(id, actor, pending.fleet.id, p.suggestedName)
                    }
                },
                confirmEnabled = !model.busy,
                confirmDisabledReason = null,
            ) {
                Caption("${p.blockedShipIds.size} blockierte Schiffe wechseln in „${p.suggestedName}“ vor Ort.")
                Caption("${p.remainingShipIds.size} sprungfähige Schiffe verbleiben in ${pending.fleet.name} und können sofort abreisen.")
            }
        }
        is PendingEmergencyAction.Cancel -> {
            PremiumDecisionSheet(
                eyebrow = "Notfallauftrag abbrechen",
                title = pending.order.kind.label,
                onDismiss = onDismiss,
                confirmLabel = "Abbruch bestätigen",
                onConfirm = {
                    model.submitNaval(onDismiss) { id, actor ->
                        EmergencyCommand.CancelOrder(id, actor, pending.order.id)
                    }
                },
                confirmEnabled = !model.busy,
                confirmDisabledReason = null,
            ) {
                Caption("Erstattung (60 % Restzeit): ${pending.refund.label().ifBlank { "Keine" }}")
            }
        }
    }
}

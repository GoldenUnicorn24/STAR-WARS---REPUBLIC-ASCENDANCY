package ascendancy.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private val preview = EntityId("cmd.preview")

@Composable
internal fun FormationActions(world: WorldState, fleet: Fleet, model: CampaignViewModel, close: () -> Unit) {
    var visible by remember(fleet.id) { mutableStateOf(false) }
    PremiumSecondaryButton("Verband organisieren", { visible = true }, Modifier.fillMaxWidth().testTag("reform"), Glyphs.Hub)
    if (!visible) return
    var kind by remember { mutableStateOf(ReformKind.CREATE) }
    var name by remember(kind) { mutableStateOf("") }
    var selected by remember(kind) { mutableStateOf(emptySet<EntityId>()) }
    var target by remember(kind) { mutableStateOf<EntityId?>(null) }
    val assigned = world.shipsByFleet[fleet.id].orEmpty()
    val move = if (kind == ReformKind.MERGE) assigned.map { it.id }.toSet() else selected
    val needsTarget = kind == ReformKind.TRANSFER || kind == ReformKind.MERGE
    val draft = Reform(preview, world.playerId, fleet.id, kind, move, target, name)
    val error = NavalRules.check(world, draft)
    val reason = when {
        needsTarget && target == null -> "Zielverband am selben Standort wählen."
        error == Rejection.INVALID && kind == ReformKind.SPLIT -> "Mindestens ein Schiff wählen und eines zurücklassen. Namen prüfen."
        error == Rejection.INVALID && needsTarget -> "Schiffe auswählen."
        error == Rejection.YARD_OCCUPIED -> "Reparatur im Verband erst abschließen."
        else -> error?.let(::rejectionText)
    }
    PremiumDecisionSheet("VERBAND · ${world.location(fleet)}", fleet.name, { visible = false },
        "${kind.label} bestätigen", {
            model.submitNaval({
                visible = false
                if (kind == ReformKind.MERGE) close()
            }) { id, actor -> draft.copy(id = id, actor = actor) }
        }, error == null && !model.busy, reason,
    ) {
        ScrollableTabs(ReformKind.entries.map { it.label }, kind.label, { label ->
            kind = ReformKind.entries.first { it.label == label }
        })
        Caption("Kostenfrei · ${world.organizationsById[fleet.organizationId]?.name.orEmpty()}")
        if (needsTarget) {
            Eyebrow("ZIELVERBAND")
            val candidates = world.fleets.filter { it.id != fleet.id && world.canCommand(world.playerId, it) }
            if (candidates.isEmpty()) Caption("Zuerst eine Flottille gründen oder den Verband teilen.")
            for (other in candidates) {
                RepublicRow(other.name, "${world.organizationsById[other.organizationId]?.name.orEmpty()} · ${world.location(other)}",
                    onClick = { target = other.id }, trailing = { Checkbox(target == other.id, null) })
            }
        } else {
            PremiumTextField(name, { name = it.take(40) }, "Eindeutiger Name · 2–40 Zeichen", Modifier.testTag("formation_name"))
        }
        if (kind == ReformKind.TRANSFER || kind == ReformKind.SPLIT) {
            for (ship in assigned) {
                RepublicRow(ship.name, world.hull(ship.hullId).name, onClick = {
                    selected = if (ship.id in selected) selected - ship.id else selected + ship.id
                }, trailing = { Checkbox(ship.id in selected, null) })
            }
        }
        Caption(when (kind) {
            ReformKind.CREATE -> "Erstellt eine leere Flottille am aktuellen Standort."
            ReformKind.MERGE -> "Alle ${move.size} Schiffe wechseln. Der bisherige Verband wird aufgelöst."
            ReformKind.RENAME -> "Nur der Name ändert sich."
            else -> "${move.size} wechseln · ${assigned.size - move.size} verbleiben"
        })
    }
}

@Composable
internal fun ShipMaintenance(world: WorldState, ship: Ship, model: CampaignViewModel) {
    val fleet = world.fleet(ship.fleetId)
    if (ship.rangeInLegs < 3 && world.tenders(ship.fleetId).none { it.hold.fuel > 0 }) Caption("Tank fast leer · Nothilfe kostet 2 Treibstoff je zusätzlicher Etappe.", color = Republic.Amber)
    val pending = world.orders.firstOrNull { it.repairOf == ship.id }
    if (pending != null) {
        Caption("Reparatur bis ${timestamp(pending.readyHour)}")
        return
    }
    if (fleet.voyage != null || !world.canCommand(world.playerId, fleet)) return
    val yard = world.shipyards.firstOrNull { it.systemId == fleet.systemId && it.factionId == fleet.factionId }
    var repair by remember(ship.id) { mutableStateOf<Boolean?>(null) }
    if (ship.damage > 0) {
        if (yard != null) PremiumSecondaryButton("Reparatur planen", { repair = true }, Modifier.fillMaxWidth().testTag("repair"))
        else {
            Caption("Keine eigene Werft im System · Notfalloptionen verfügbar.")
            ShipEmergencySection(world, ship, model)
        }
    } else if (world.activeEmergencyOrderFor(ship.id) != null) {
        ShipEmergencySection(world, ship, model)
    }
    if (ship.stock < 100 && !fleet.autoSupply) PremiumSecondaryButton("Nachversorgen", { repair = false }, Modifier.fillMaxWidth().testTag("supply"))
    if (ship.missingCrew > 0) {
        val crewQuote = NavalRules.crewQuote(world, world.playerId, ship.id)
        PremiumSecondaryButton(
            label = if (crewQuote is Quote.Available) "Besatzung ergänzen (+${ship.missingCrew} · ${crewQuote.value.label()})" else "Besatzung ergänzen",
            onClick = {
                model.submitNaval({}) { id, actor -> Order.ReplenishCrew(id, actor, ship.id) }
            },
            modifier = Modifier.fillMaxWidth().testTag("replenish_crew"),
            enabled = crewQuote is Quote.Available && !model.busy,
            disabledReason = (crewQuote as? Quote.Blocked)?.let { rejectionText(it.reason) },
        )
    }
    val fixing = repair ?: return
    if (fixing && yard == null) return
    val draft = Maintain(preview, world.playerId, ship.id, if (fixing) yard?.id else null)
    val quote = NavalRules.service(world, draft)
    PremiumDecisionSheet(yard?.name ?: "Versorgungsschiff", ship.name, { repair = null },
        if (fixing) "Reparatur beauftragen" else "Vorrat auffüllen", {
            model.submitNaval({ repair = null }) { id, actor -> draft.copy(id = id, actor = actor) }
        }, quote is Quote.Available && !model.busy, (quote as? Quote.Blocked)?.let { rejectionText(it.reason) },
    ) {
        Caption("Dienstkonto · ${world.account.balance.label().ifBlank { "0" }}")
        if (quote is Quote.Available) {
            val plan = quote.value
            Caption("Kosten · ${plan.cost.label().ifBlank { "Kostenfrei" }}")
            Caption("Rest · ${(world.account.balance - plan.cost).label().ifBlank { "0" }}")
            Caption(if (fixing) "Systeme auf 100 % · ${plan.hours} h bis ${timestamp(world.hour + plan.hours)} · Werftplatz und Schiff gebunden."
                else "Vorrat sofort auf 100 % · ${ship.profile.supplyPerLeg} Punkte je Etappe.")
        }
    }
}

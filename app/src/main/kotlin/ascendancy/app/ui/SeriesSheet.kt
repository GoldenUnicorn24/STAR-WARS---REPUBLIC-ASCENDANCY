package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private val probe = EntityId("cmd.preview")

/**
 * Order one or several of the same kind. The preview runs the rules of the order itself, so price, queue and the hour of completion are exactly
 * what the confirmation does. [order] gets the command id, the actor and the number.
 */
@Composable
internal fun SeriesSheet(
    world: WorldState, model: CampaignViewModel, eyebrow: String, title: String, confirm: String, unitCost: Resources, dismiss: () -> Unit,
    order: (EntityId, EntityId, Int) -> BulkOrder, content: @Composable () -> Unit = {},
) {
    var count by remember(title) { mutableIntStateOf(1) }
    val most = remember(world, title) { BulkRules.most(world) { order(probe, world.playerId, it) } }
    val quote = remember(world, title, count) { BulkRules.preview(world, order(probe, world.playerId, count)) }
    val plan = (quote as? Quote.Available)?.value
    val reason = (quote as? Quote.Blocked)?.reason
    PremiumDecisionSheet(
        eyebrow, title, dismiss, confirm, {
            model.submitNaval(dismiss) { id, actor -> order(id, actor, count) }
        }, plan != null && !model.busy, reason?.let { if (it == Rejection.INSUFFICIENT_RESOURCES) "Das Dienstkonto reicht dafür nicht." else rejectionText(it) },
        confirmIcon = Glyphs.Construction,
    ) {
        content()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
            Column(Modifier.weight(1f)) {
                Text("Anzahl", style = Os.title, color = Os.text)
                Text(if (most == 0) "Derzeit nicht möglich" else "Höchstens $most mit einem Auftrag", style = Os.note, color = Os.quiet)
            }
            PremiumIconButton(Glyphs.Remove, "Eine weniger", { count-- }, Modifier.testTag("series_less"), enabled = count > 1)
            Text("$count", Modifier.widthIn(min = 34.dp).testTag("series_count").semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Anzahl $count" }, style = MaterialTheme.typography.headlineSmall, color = Os.text, textAlign = TextAlign.Center)
            PremiumIconButton(Glyphs.Add, "Eine mehr", { count++ }, Modifier.testTag("series_more"), enabled = count < most)
        }
        RepublicHairline()
        Budget(world, plan?.cost ?: Resources(unitCost.credits * count, unitCost.alloy * count, unitCost.fuel * count))
        if (plan != null) {
            FactLine("Beginn", when { plan.queued == 0 -> "sofort"; plan.started == 0 -> "Warteschlange"; else -> "${plan.started} sofort, ${plan.queued} warten" })
            if (plan.finish != null) FactLine(if (plan.parts == 1) "Fertig" else "Alle fertig", "${timestamp(plan.finish!!)} · in ${duration(plan.finish!! - world.hour)}")
            if (plan.parts > 1 && plan.firstReady != plan.finish) FactLine("Erste Lieferung", "${timestamp(plan.firstReady!!)}")
        }
    }
}

/** Price, account and what is missing, for every resource that is needed. Never just "not possible". */
@Composable
internal fun Budget(world: WorldState, cost: Resources) {
    val have = world.account.balance
    if (world.rules.unlimitedResources) { FactLine("Kosten", "keine (unbegrenzte Mittel)"); return }
    var days = 0L
    var missing = Resources(0, 0, 0)
    val grant = Finance.daily(world)
    for ((name, price, held, daily) in listOf(
        listOf("Credits", cost.credits, have.credits, grant.credits),
        listOf("Legierung", cost.alloy, have.alloy, grant.alloy),
        listOf("Treibstoff", cost.fuel, have.fuel, grant.fuel))) {
        val need = price as Long
        val balance = held as Long
        if (need == 0L) continue
        val rest = balance - need
        if (rest < 0) missing += when (name) { "Credits" -> Resources(-rest, 0, 0); "Legierung" -> Resources(0, -rest, 0); else -> Resources(0, 0, -rest) }
        if (rest < 0) days = maxOf(days, (-rest + (daily as Long) - 1) / daily)
        FactLine(name as String, "${number(need)} von ${number(balance)}\n" + if (rest >= 0) "danach ${number(rest)}" else "es fehlen ${number(-rest)}", tint = if (rest >= 0) Os.text else Os.warning)
    }
    if (cost == Resources(0, 0, 0)) FactLine("Kosten", "keine")
    if (days > 0) {
        Caption("Die tägliche Zuteilung deckt den Fehlbetrag in ${number(days)} ${if (days == 1L) "Tag" else "Tagen"}, wenn sonst nichts ausgegeben wird.", color = Os.warning)
        // The quickest lawful way: an assignment that is on offer right now and covers what is missing.
        val offer = remember(world) { DutyDesk.offers(world).mapNotNull { d -> DutyGrants.full(world, d)?.let { d to it } } }.let { list -> list.firstOrNull { it.second.covers(missing) } ?: list.maxByOrNull { it.second.credits } }
        if (offer != null) Caption("Schneller geht es mit einem Auftrag: „${offer.first.title}“ bringt ${offer.second.label()}.")
    }
}

package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.CustodyDesk
import ascendancy.simulation.Rejection
import ascendancy.simulation.SocietyOrder

/** People of the own side who are missing or held, people the own side holds, and how the cases ended. */
@Composable
internal fun CustodyFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val side = world.player.factionId
    val ours = world.custody.filter { it.open && it.factionId == side }.sortedWith(compareBy({ it.personId == null }, { it.hour }))
    val theirs = world.custody.filter { it.open && it.holderId == side }
    val ended = world.custody.filter { !it.open && it.factionId == side }.sortedByDescending { it.endHour ?: 0 }
    Eyebrow("PERSONAL", Republic.Amber)
    Text("Vermisste und Gefangene", Modifier.testTag("custody_file"), style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    Caption("Wer nach einem verlorenen Gefecht fehlt, gilt erst als vermisst. Ist der Aufenthalt bestätigt, kannst du verhandeln oder einen Befreiungseinsatz führen. Niemand bleibt für immer: Spätestens nach ${Custody.LONGEST / 24} Tagen tauschen beide Seiten aus, Truppen nach ${Custody.LONGEST_TROOPS / 24}.")
    if (world.playerId in world.captivity) CaptivePanel(world, model)
    RepublicSectionHeader("Eigene Seite", "${ours.sumOf { it.men }}")
    if (ours.none { it.personId != world.playerId }) Caption("Niemand wird vermisst.")
    ours.filter { it.personId != world.playerId }.forEach { CaseCard(world, it, model, open) }
    if (theirs.isNotEmpty()) {
        RepublicSectionHeader("In eigenem Gewahrsam", "${theirs.sumOf { it.men }}")
        theirs.forEach { r ->
            RepublicPanel(Modifier.fillMaxWidth().testTag("held_${r.id.value}")) {
                Text(if (r.personId != null) r.name else "${number(r.men.toLong())} Angehörige · ${r.name}", style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption("${world.system(r.systemId).name} · seit ${duration(world.hour - r.hour)}" + (r.keeperId?.let { world.peopleById[it]?.name }?.let { " · verantwortlich: $it" }.orEmpty()) + if (r.dueHour != null) " · Überstellung läuft" else if (r.negotiation != null) " · Teil eines Austauschs" else "")
                val obstacle = CustodyDesk.releasable(world, world.playerId, r)
                r.log.takeLast(2).forEach { Caption(it) }
                val talk = CustodyDesk.interviewable(world, world.playerId, r)
                if (r.personId != null && r.dueHour == null && talk != Rejection.AUTHORITY) PremiumSecondaryButton("Gespräch führen", { model.submitNaval({}) { id, actor -> SocietyOrder.Interview(id, actor, r.id) } }, Modifier.fillMaxWidth().testTag("custody_talk"), icon = Glyphs.Article, enabled = talk == null && !model.busy,
                    disabledReason = when (talk) { null -> null; Rejection.NOT_PRESENT -> "Dafür musst du auf ${world.system(r.systemId).name} sein."; Rejection.COOLDOWN -> "Das nächste Gespräch ist in ${duration((r.talkHour!! + CustodyDesk.TALK_PAUSE - world.hour).coerceAtLeast(1))} möglich."; else -> rejectionText(talk) })
                if (obstacle == null && r.personId != null) remember(world, r.id) { CustodyDesk.destinations(world, r) }.let { places ->
                    if (places.isNotEmpty()) Disclosure("Überstellen", "Dauert drei Tage", "custody_move_${r.id.value}") { FilterLine(places.take(6).map { it.name }, "") { name -> model.submitNaval({}) { id, actor -> SocietyOrder.Relocate(id, actor, r.id, places.first { it.name == name }.id) } } }
                }
                if (r.personId != null) FileLink("Personenakte", "Werdegang und Befinden", Glyphs.Badge, Republic.Muted) { open(Detail(DetailKind.PERSON, r.personId!!)) }
                if (obstacle == null) PremiumSecondaryButton("Freilassen", { model.submitNaval({}) { id, actor -> SocietyOrder.Free(id, actor, r.id) } }, Modifier.fillMaxWidth(), icon = Glyphs.Handshake, enabled = !model.busy)
                else if (obstacle == Rejection.AUTHORITY) Caption("Über die Freilassung entscheidet die verantwortliche Führung.")
            }
        }
        Caption("Wer hier im Gewahrsam ist, kann gegen eigene Leute ausgetauscht werden.")
    }
    if (ended.isNotEmpty()) {
        RepublicSectionHeader("Abgeschlossen")
        ended.take(20).forEach { r ->
            FileLink(if (r.personId != null) r.name else "${number(r.men.toLong())} Angehörige · ${r.name}",
                "${r.status.label} · ${galacticDate(r.endHour ?: r.hour)}" + if (r.personId != null && !r.restored) " · dienstfähig in ${duration(((r.leaveUntil ?: world.hour) - world.hour).coerceAtLeast(24))}" else "",
                Glyphs.Check, Republic.Mint) { open(r.personId?.let { Detail(DetailKind.PERSON, it) } ?: r.formationId?.let { Detail(DetailKind.FORMATION, it) } ?: Detail(DetailKind.SYSTEM, r.systemId)) }
        }
    }
}

@Composable
private fun CaseCard(world: WorldState, r: CustodyRecord, model: CampaignViewModel, open: (Detail) -> Unit) {
    val known = r.known(world.hour)
    RepublicPanel(Modifier.fillMaxWidth().testTag("case_${r.id.value}")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(if (r.personId != null) r.name else "${number(r.men.toLong())} Angehörige · ${r.name}", style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption("${r.cause.label} · seit ${duration(world.hour - r.hour)}")
            }
            StatusBadge(if (!known) "Vermisst" else r.status.label, if (known) Republic.Amber else Republic.Neutral)
        }
        Caption(when {
            !known -> "Der Verbleib ist ungeklärt. Der Nachrichtendienst fragt nach."
            r.dueHour != null -> "${r.dueStatus?.label}. Rückkehr in ${duration(r.dueHour!! - world.hour)}."
            r.negotiation != null -> "${r.negotiation!!.kind.label}: Ergebnis in ${duration((r.negotiation!!.dueHour - world.hour).coerceIn(0, 10_000))}."
            else -> "Aufenthalt: ${world.system(r.systemId).name}."
        })
        val posts = r.posts.mapNotNull { office -> world.positionsById[office.positionId]?.let { p -> p.name to world.appointments.firstOrNull { it.positionId == p.id }?.let { world.peopleById[it.personId]?.name } } }
        posts.forEach { (post, deputy) -> Caption("$post: ${deputy?.let { "vertreten durch $it" } ?: "unbesetzt"}") }
        if (known && r.dueHour == null && r.negotiation == null) {
            NegotiationKind.entries.forEach { kind ->
                val obstacle = CustodyDesk.negotiable(world, world.playerId, r, kind)
                if (obstacle == Rejection.AUTHORITY) return@forEach
                PremiumSecondaryButton(if (kind == NegotiationKind.MEDIATION) "${kind.label} · ${number(CustodyDesk.fee(r))} Credits" else kind.label,
                    { model.submitNaval({}) { id, actor -> SocietyOrder.Negotiate(id, actor, r.id, kind) } }, Modifier.fillMaxWidth().testTag("negotiate_${kind.name}"), icon = if (kind == NegotiationKind.EXCHANGE) Glyphs.Compare else Glyphs.Handshake,
                    enabled = obstacle == null && !model.busy, disabledReason = when (obstacle) { null -> null; Rejection.COMMITTED -> "Die eigene Seite hat niemanden zum Austauschen."; Rejection.COOLDOWN -> "Neuer Versuch in ${duration(r.retryHour - world.hour)}."; else -> rejectionText(obstacle) })
            }
            FileLink("${world.system(r.systemId).name} ansteuern", "Ein Landeverband kann dort einen Befreiungseinsatz führen.", Glyphs.Public, Republic.Blue) { open(Detail(DetailKind.SYSTEM, r.systemId)) }
        }
        r.personId?.let { person -> FileLink("Personenakte", "Werdegang und Beziehungen", Glyphs.Badge, Republic.Muted) { open(Detail(DetailKind.PERSON, person)) } }
    }
}

/** The player is held. Nothing is blocked for good: waiting is a choice as well. */
@Composable
internal fun CaptivePanel(world: WorldState, model: CampaignViewModel) {
    val r = world.captivity[world.playerId] ?: return
    RepublicPanel(Modifier.fillMaxWidth().testTag("captive_panel"), border = true) {
        Eyebrow("IN GEWAHRSAM", Republic.Amber)
        Text("Auf ${world.system(r.systemId).name} seit ${duration((world.hour - r.hour).coerceAtLeast(1))}", style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
        Caption(when {
            r.dueHour != null -> "${r.dueStatus?.label}. Du bist in ${duration(r.dueHour!! - world.hour)} zurück."
            r.negotiation != null -> "Deine Seite verhandelt. Ergebnis in ${duration((r.negotiation!!.dueHour - world.hour).coerceIn(0, 10_000))}."
            else -> "Deine Ämter werden vertreten. Du kannst etwas tun oder die Zeit laufen lassen."
        })
        if (r.dueHour == null) CaptiveAction.entries.forEach { action ->
            val obstacle = CustodyDesk.obstacle(world, action)
            if ((action == CaptiveAction.ACCEPT || action == CaptiveAction.DECLINE) && obstacle != null) return@forEach
            if (action == CaptiveAction.ATTEMPT && r.preparedHour == null) return@forEach
            if (action == CaptiveAction.PREPARE && r.preparedHour != null) return@forEach
            PremiumSecondaryButton(action.label, { model.submitNaval({}) { id, actor -> SocietyOrder.Endure(id, actor, action) } }, Modifier.fillMaxWidth().testTag("endure_${action.name}"), enabled = obstacle == null && !model.busy,
                disabledReason = when (obstacle) { null -> null; Rejection.COOLDOWN -> "Im Moment nicht möglich. Lass erst etwas Zeit vergehen."; Rejection.QUALIFICATIONS -> "Dafür bist du zu geschwächt."; Rejection.ALREADY_EXISTS -> "Läuft bereits."; else -> rejectionText(obstacle) })
            Caption(action.text)
        }
        r.log.takeLast(4).forEach { Caption("· $it") }
    }
}

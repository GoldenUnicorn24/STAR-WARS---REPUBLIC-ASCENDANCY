package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

internal fun Tale.tint(): Color = when { open && asks -> Os.warning; open -> Os.action; outcome == StaffOutcome.SUCCESS -> Os.good; outcome == StaffOutcome.FAILED -> Os.danger; else -> Os.quiet }
private fun TaleGroup.tint(): Color = when (this) { TaleGroup.ARC -> Republic.Amber; TaleGroup.PERSONAL -> Republic.Mint; TaleGroup.JOURNEY -> Republic.Periwinkle }
private fun Tale.word(world: WorldState) = if (!open) ending else if (asks) "Noch ${duration((untilHour - world.hour).coerceAtLeast(1))}" else "Läuft"
/** The picture of the situation. Private things show the place, never a scene of duty. */
@Composable
private fun art(world: WorldState, t: Tale): AssetId? = usual(world, t).let { usual -> when (t.kind.group) { TaleGroup.JOURNEY -> ordered("scene.tale-signal", usual); TaleGroup.PERSONAL -> ordered("scene.tale-personal", usual)
    TaleGroup.ARC -> if (t.kind == TaleKind.DEPOTS || t.kind == TaleKind.CORRIDOR) ordered("scene.tale-arc", usual) else usual } }
private fun usual(world: WorldState, t: Tale): AssetId? = when (t.kind) { TaleKind.DEPOTS -> SceneArt.Hangar; TaleKind.UNREST -> if (t.chapter == "tisch") SceneArt.Council else world.placeArt(t.placeId); TaleKind.RIFT -> SceneArt.Briefing; TaleKind.REBUILD -> world.placeArt(t.placeId); TaleKind.SIGNAL, TaleKind.BEACON -> SceneArt.Bridge; TaleKind.YARDS -> SceneArt.Dockyard; TaleKind.CORRIDOR, TaleKind.WRECKS -> SceneArt.Orbit; TaleKind.INQUIRY -> SceneArt.Council; TaleKind.PASSENGERS -> SceneArt.Hangar; else -> world.placeArt(if (t.kind == TaleKind.OFFER) t.placeId else world.peopleById[t.personId]?.locationId ?: t.placeId) }

@Composable
internal fun TaleCard(world: WorldState, leads: Boolean, open: (Detail) -> Unit) {
    val t = TaleDesk.waiting(world) ?: return; val page = remember(world, t) { TaleDesk.page(world, t) }
    MatterPanel(leads, t.placeId.takeIf { t.kind.group != TaleGroup.PERSONAL }, "${t.kind.group.label.uppercase()} · NOCH ${duration((t.untilHour - world.hour).coerceAtLeast(1)).uppercase()}", page.title, t.kind.group.tint(), Modifier.testTag("tale_card")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            if (t.personId != world.playerId) PersonPortrait(world, t.personId, 48)
            Column(Modifier.weight(1f)) { if (t.personId != world.playerId) Text(world.peopleById[t.personId]?.name.orEmpty(), style = MaterialTheme.typography.titleSmall, color = Os.text); Text(page.text, style = Os.body, color = Os.quiet) }
        }
        LeadAction(leads, "Entscheiden", { open(Detail(DetailKind.TALE, t.id)) }, Modifier.fillMaxWidth().testTag("tale_open"))
    }
}

@Composable
internal fun TaleRow(world: WorldState, t: Tale, open: (Detail) -> Unit) = OsRow(t.kind.label, listOfNotNull(world.peopleById[t.personId]?.name?.takeIf { t.personId != world.playerId } ?: world.system(t.placeId).name, if (t.open) TaleDesk.page(world, t).title else t.result).joinToString(" · "),
    Modifier.testTag("tale_row"), state = t.word(world), tint = t.tint(), lead = { if (t.personId != world.playerId) PersonPortrait(world, t.personId, 40) else Icon(Glyphs.Orbit, null, Modifier.size(22.dp), tint = t.tint()) }) { open(Detail(DetailKind.TALE, t.id)) }

/** Stories that are under way and the ones that have ended, below the leading matter. */
@Composable
internal fun TaleList(world: WorldState, open: (Detail) -> Unit) {
    val lead = TaleDesk.waiting(world)?.id; val running = world.tales.filter { it.open && it.id != lead }; val closed = world.tales.filter { !it.open }.sortedByDescending { it.endHour }
    if (running.isEmpty() && closed.isEmpty()) return
    Column(Modifier.testTag("tale_list")) {
        if (running.isNotEmpty()) { OsSection("Was sich entwickelt"); running.forEach { TaleRow(world, it, open) } }
        if (closed.isNotEmpty()) Disclosure("Abgeschlossene Geschichten", "${closed.size}", "tales_closed") { closed.take(12).forEach { TaleRow(world, it, open) } }
    }
}

/** One chapter: what is the case, what can be done and what it means. The earlier ones stand below. */
@Composable
internal fun TaleFile(world: WorldState, t: Tale, model: CampaignViewModel, open: (Detail) -> Unit) {
    val full = Modifier.fillMaxWidth(); val page = remember(world, t) { TaleDesk.page(world, t) }; val other = t.personId != world.playerId
    Stage("${t.kind.label} · ${if (!t.open) t.ending else t.kind.group.label}", if (t.open) page.title else t.ending, Modifier.bleed(top = 16.dp).testTag("tale_file"), world.system(t.placeId).name, height = 208.dp, tint = t.tint(), media = { SceneBackdrop(art(world, t), world.placeArt(t.placeId), t.tint()) })
    for (id in listOfNotNull(t.personId.takeIf { other }, t.otherId)) world.peopleById[id]?.let { p -> OsRow(p.name, p.duty, lead = { PersonPortrait(world, p.id, 48) }) { open(Detail(DetailKind.PERSON, p.id)) } }
    if (!t.open) Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow("ERGEBNIS", t.tint()); Text(t.ending, style = Os.title, color = Os.text); Text("${t.result}.", Modifier.testTag("tale_result"), style = Os.body, color = Os.text) }
    else Text(page.text, Modifier.testTag("tale_text"), style = MaterialTheme.typography.bodyLarge, color = Os.text)
    if (t.open && t.asks) {
        OsSection("Was tust du?", note = "noch ${duration((t.untilHour - world.hour).coerceAtLeast(1))}")
        val first = page.choices.indexOfFirst { it.reason == null }
        page.choices.forEachIndexed { index, c -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LeadAction(index == first, c.label, { model.submit { id, actor -> TaleOrder.Decide(id, actor, t.id, c.key) } }, full.testTag("tale_${c.key}"), enabled = c.reason == null && !model.busy, reason = c.reason); Caption(c.text) } }
        Caption("Auch keine Antwort ist eine Antwort. Nach Ablauf der Frist geht es ohne dich weiter.")
    }
    if (t.open && !t.asks) {
        OsSection("Was gerade geschieht")
        world.council.motions.find { it.id == t.linkId }?.let { m -> FileLink("Antrag im Ausschuss", m.step.label, Glyphs.Article) { open(Detail(DetailKind.MOTION, m.id)) } }
        world.staffTasks.find { it.id == t.linkId }?.let { StaffTaskRow(world, it, open) }
        world.rendezvous.find { it.id == t.linkId }?.let { d -> OsRow(d.what, ChatDesk.moment(world, d.hour), lead = { Icon(Glyphs.Calendar, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.CHAT, Chats.direct(d.personId))) } }
        val due = world.rendezvous.find { it.id == t.linkId }?.hour ?: t.untilHour
        if (due > world.hour) key(world.hour) { PrimaryAction("Weiter · höchstens ${duration(due - world.hour)}", { model.skipTo(due) }, full.testTag("tale_skip"), Glyphs.FastForward, !model.busy) }
        Caption("Die Zeit hält an, sobald etwas geschieht.")
    }
    if (other && ChatDesk.reachable(world, t.personId)) FileLink("Unterhaltung mit ${world.peopleById[t.personId]?.name?.substringBefore(' ')}", "Was dazu geschrieben wurde", Glyphs.Article) { open(Detail(DetailKind.CHAT, Chats.direct(t.personId))) }
    OsSection("Verlauf"); t.log.asReversed().forEach { LogLine(timestamp(it.hour), it.text) }
}

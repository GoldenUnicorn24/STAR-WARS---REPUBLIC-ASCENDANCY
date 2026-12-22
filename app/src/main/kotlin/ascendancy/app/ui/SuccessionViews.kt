package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** The late step of a career: the lead of the own organization, what is still missing, and the vote against somebody who works there. */
@Composable
internal fun SuccessionPanel(world: WorldState, model: CampaignViewModel) {
    val full = Modifier.fillMaxWidth(); val s = world.succession
    if (s != null && s.won == null) {
        val post = world.positionsById[s.postId] ?: return
        Column(full.plate(Republic.Raised, edge = Os.action.copy(alpha = 0.5f)).padding(Os.l).testTag("succession_running"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
            Eyebrow("BEWERBUNG LÄUFT", Os.action); Text(post.name, style = Os.title, color = Os.text)
            FactLine("Gegen", world.peopleById[s.rivalId]?.name ?: "niemanden"); FactLine("Dein Versprechen", s.pledge.label); FactLine("Entscheidung", ChatDesk.moment(world, s.decideHour))
            key(world.hour) { PrimaryAction("Bis zur Entscheidung · ${duration(s.decideHour - world.hour)}", { model.skipTo(s.decideHour) }, full.testTag("succession_skip"), Glyphs.FastForward, !model.busy) }
            QuietAction("Bewerbung zurückziehen", !model.busy, Modifier.testTag("succession_back")) { model.submit { id, actor -> SuccessionOrder.StandBack(id, actor) } }
        }
        return
    }
    val chances = remember(world) { SuccessionDesk.chances(world) }
    if (chances.isEmpty() && s?.result.isNullOrBlank()) return
    Column(Modifier.testTag("succession")) {
        OsSection("Die Leitung übernehmen")
        s?.takeIf { it.won != null && world.hour - it.decideHour < 30 * 24 }?.let { Text("${it.result}.", Modifier.testTag("succession_result"), style = Os.body, color = if (it.won == true) Os.good else Os.warning) }
        chances.forEach { c ->
            Text(c.post.name, style = Os.title, color = Os.text)
            Text(c.holder?.let { "Heute: ${it.name}" } ?: "Zurzeit unbesetzt", style = Os.note, color = Os.quiet)
            c.needs.filter { !it.met }.forEach { FactLine(it.label, "${it.have} · nötig ${it.need}", tint = Os.warning) }
            c.needs.filter { it.met }.let { if (it.isNotEmpty()) Text("Erfüllt: ${it.joinToString { n -> n.label }}", style = Os.note, color = Os.good) }
            if (c.open) {
                var pledge by rememberSaveable(c.post.id.value) { mutableStateOf(Pledge.CONTINUITY.name) }; val chosen = Pledge.valueOf(pledge); val (mine, theirs) = SuccessionDesk.outlook(world, c, chosen)
                Eyebrow("WOFÜR DU STEHST"); FilterLine(Pledge.entries.map { it.label }, chosen.label) { label -> pledge = Pledge.entries.first { it.label == label }.name }
                Caption(chosen.text); FactLine("Aussichten", when { mine - theirs >= 8 -> "gut"; mine - theirs > -8 -> "offen"; else -> "schlecht" }, tint = if (mine - theirs >= 8) Os.good else if (mine - theirs > -8) Os.warning else Os.danger)
                SecondaryAction("Bewerben", { model.submit { id, actor -> SuccessionOrder.Stand(id, actor, c.post.id, chosen) } }, full.testTag("succession_stand"), Glyphs.Star, !model.busy)
            }
        }
    }
}

package ascendancy.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** What the day offers, inside the line of the day: an open circle, the hour, why today. A touch shows with whom, where, what it costs and what it changes, and only then the one button. */
internal fun offerSlot(world: WorldState, offer: DayBoard.Offer, opened: Boolean, model: CampaignViewModel, toggle: () -> Unit) = Slot(
    time = (offer.hour / 24 - world.hour / 24).let { if (it == 0L) "${(offer.hour % 24).toString().padStart(2, '0')}:00" else if (it == 1L) "Morgen" else "In $it T." },
    title = offer.title, note = offer.reason, tag = "offer_${offer.kind?.name ?: "PRIVAT"}", tint = if (offer.kind == null) Republic.Rose else Republic.Blue, soft = true, open = toggle,
    extra = { if (opened) OfferPreview(world, offer, model) else Text(if (offer.kind == null) "Vorschlag · Ansehen" else "Möglich · Ansehen", style = Os.note, color = Os.action) })

@Composable
private fun OfferPreview(world: WorldState, offer: DayBoard.Offer, model: CampaignViewModel) = Column(Modifier.fillMaxWidth().padding(top = Os.s).testTag("offer_preview"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
    val person = world.peopleById[offer.person] ?: return@Column
    if (offer.leisure == Leisure.MEAL) ordered("scene.evening-out", null)?.let { Artwork(it, Modifier.fillMaxWidth().height(104.dp).testTag("offer_art")) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
        PersonPortrait(world, person.id, 44)
        Column(Modifier.weight(1f)) { Text(person.name, style = MaterialTheme.typography.titleSmall, color = Os.text); Text("${ChatDesk.moment(world, offer.hour).replaceFirstChar(Char::uppercase)} · ${offer.place} · ${offer.cost}", style = Os.note, color = Os.quiet) }
    }
    offer.effects.forEach { Text(it, style = Os.body, color = Os.text) }
    SecondaryAction(if (offer.kind == null) "${person.name.substringBefore(' ')} fragen" else "Eintragen", { model.submit(offer::order) }, Modifier.fillMaxWidth().testTag("offer_take"), if (offer.kind == null) Glyphs.Article else Glyphs.Check, !model.busy)
}

/** What came of the last thing done together: the result, what has changed, and what the other one says. It stays for a day. */
@Composable
internal fun OutcomeCard(world: WorldState, open: (Detail) -> Unit) {
    val o = remember(world) { DayBoard.outcome(world) } ?: return
    val tint = when (o.good) { 0 -> Os.good; 1 -> Os.warning; else -> Os.danger }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Akte öffnen") { open(Detail(DetailKind.PERSON, o.person)) }.testTag("day_outcome").padding(vertical = Os.s), horizontalArrangement = Arrangement.spacedBy(Os.m)) {
        PersonPortrait(world, o.person, 60)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(o.title, style = MaterialTheme.typography.titleMedium, color = Os.text)
            Presence(o.state, tint)
            o.said?.let { Text("„$it“", Modifier.testTag("outcome_said"), style = MaterialTheme.typography.bodyLarge, color = Os.text) }
            Text(o.text, Modifier.testTag("outcome_text"), style = Os.body, color = Os.quiet)
        }
    }
    RepublicHairline()
}

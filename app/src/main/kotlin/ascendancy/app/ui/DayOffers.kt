package ascendancy.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/**
 * What the day offers, side by side in one short strip: the hour and the matter. The first page has to show the own command without scrolling, so nothing unfolds by itself. A touch opens
 * the preview below: why today, with whom, where, what it costs and what it changes, and only then the one button.
 */
@Composable
internal fun OfferStrip(world: WorldState, offers: List<DayBoard.Offer>, model: CampaignViewModel) {
    if (offers.isEmpty()) return
    var picked by rememberSaveable { mutableStateOf<String?>(null) }; val open = offers.find { it.key == picked }
    fun time(o: DayBoard.Offer) = (o.hour / 24 - world.hour / 24).let { d -> (if (d == 0L) "" else if (d == 1L) "Morgen " else "In $d T. ") + "${(o.hour % 24).toString().padStart(2, '0')}:00" }
    val cell: @Composable (DayBoard.Offer, Modifier) -> Unit = { o, m -> val here = o.key == picked; val tint = if (o.kind == null) Republic.Rose else Republic.Blue
        Column(m.clickable(role = Role.Button, onClickLabel = if (here) "Vorschlag schließen" else "Vorschlag ansehen") { picked = if (here) null else o.key }.semantics { selected = here; stateDescription = "Vorschlag" }.testTag("offer_${o.kind?.name ?: "PRIVAT"}")
            .drawBehind { drawLine(if (here) tint else Republic.Line, Offset(0f, 0f), Offset(size.width, 0f), (if (here) 2.dp else 1.dp).toPx()) }.heightIn(min = 56.dp).padding(top = Os.s, bottom = Os.xs)) {
            Text(time(o), style = MaterialTheme.typography.labelMedium, color = tint)
            Text(short(o), Modifier.semantics { contentDescription = o.title }, style = MaterialTheme.typography.labelLarge, color = Os.text)
        } }
    Column(Modifier.fillMaxWidth().testTag("day_offers").animateContentSize().padding(bottom = if (open != null) Os.m else Os.s)) {
        if (largeType()) offers.forEach { cell(it, Modifier.fillMaxWidth()) } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Os.m)) { offers.forEach { cell(it, Modifier.weight(1f)) } }
        if (open != null) OfferPreview(world, open, model)
    }
}

/** Broken where the word allows it. Three columns on a small phone leave no room for a long German noun. */
private fun short(o: DayBoard.Offer) = when (o.kind) {
    ServiceDateKind.BRIEFING -> "Lage-\nbesprechung"; ServiceDateKind.PERSONNEL -> "Personal-\ngespräche"; ServiceDateKind.LESSON -> "Ausbildungs-\nstunde"; ServiceDateKind.COUNSEL -> "Dienst-\ngespräch"; ServiceDateKind.MEDITATION -> "Gemeinsame\nMeditation"
    ServiceDateKind.INSPECTION -> "Verband\ninspizieren"; ServiceDateKind.EXERCISE -> "Gemeinsame\nÜbung"; ServiceDateKind.SHIFT -> "Gemeinsame\nSchicht"; ServiceDateKind.STORES -> "Vorräte\ndurchgehen"; ServiceDateKind.OUTREACH -> "Vor der\nSitzung"; ServiceDateKind.TRIAL -> "Praktische\nPrüfung"
    null -> when (o.leisure!!) { Leisure.GAME -> "Partie\nspielen"; Leisure.SPORT -> "Zusammen\ntrainieren"; Leisure.WORKBENCH -> "Etwas\nbauen"; Leisure.READ -> "Zusammen\nlesen"; Leisure.WALK -> "Spazieren\ngehen"; else -> o.leisure!!.label }
}

@Composable
internal fun OfferPreview(world: WorldState, offer: DayBoard.Offer, model: CampaignViewModel) = Column(Modifier.fillMaxWidth().padding(top = Os.s).testTag("offer_preview"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
    val person = world.peopleById[offer.person] ?: return@Column
    Text(offer.title, style = MaterialTheme.typography.titleMedium, color = Os.text); Text(offer.reason, style = Os.body, color = Os.quiet)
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

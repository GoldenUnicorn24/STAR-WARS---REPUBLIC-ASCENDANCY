package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Own pictures of duty, each for the situation it shows. */
/** A picture that has been ordered but not delivered. The moment the file is in the package it is shown, until then an existing one that fits. The list is docs/V1.1_ART_BRIEFING.md. */
@Composable
internal fun ordered(id: String, instead: AssetId?): AssetId? = AssetId(id).let { if (ascendancy.app.art.hasArtwork(it)) it else instead }

@Composable
internal fun councilArt(world: WorldState): AssetId? = when (world.playerFaction.allegiance) { Allegiance.SEPARATIST -> ordered("scene.council-separatist", SceneArt.Council); Allegiance.NEUTRAL -> ordered("scene.council-neutral", SceneArt.Council); else -> SceneArt.Council }

internal object SceneArt {
    val Arrival = AssetId("scene.arrival"); val Council = AssetId("scene.council"); val Briefing = AssetId("scene.briefing"); val Bridge = AssetId("scene.bridge")
    val Hangar = AssetId("scene.hangar"); val Dockyard = AssetId("scene.dockyard"); val Ground = AssetId("scene.ground"); val Orbit = AssetId("scene.orbit")

    fun of(kind: StaffTaskKind) = when (kind) { StaffTaskKind.PATROL, StaffTaskKind.ESCORT, StaffTaskKind.GUARD -> Orbit; StaffTaskKind.SUPPLY -> Hangar; StaffTaskKind.SUPPORT -> Ground }
    /** Private matters show the place where the other person is, never a scene of duty. */
    fun of(world: WorldState, affair: Affair): AssetId? = when (affair.kind) {
        AffairKind.GAP -> Briefing
        AffairKind.GOAL -> if (world.membershipsByPerson[affair.personId].orEmpty().any { it.organizationId == JointCommand.jediOrder }) Council else Ground
        AffairKind.DEAL -> Hangar
        AffairKind.AID, AffairKind.WORRY, AffairKind.DISTANCE -> world.placeArt(affair.placeId)
    }
}

@Composable
internal fun BoxScope.SceneBackdrop(art: AssetId?, fallback: AssetId?, tint: Color) =
    if (art != null && hasArtwork(art)) Artwork(art, Modifier.matchParentSize()) else PlaceBackdrop(fallback, tint)

internal fun Affair.tint(): Color = when { step == AffairStep.ASKED || step == AffairStep.REVIEW -> Os.warning; step == AffairStep.RUNNING -> Os.action; outcome == StaffOutcome.SUCCESS -> Os.good; outcome == StaffOutcome.FAILED -> Os.danger; else -> Os.quiet }
internal fun Affair.word(world: WorldState): String = when (step) { AffairStep.ASKED -> "Noch ${duration(untilHour - world.hour)}"; AffairStep.REVIEW -> "Besprechen"; AffairStep.RUNNING -> "Läuft"; AffairStep.CLOSED -> outcome?.label.orEmpty() }

/** On the page Today: who came, with which facts, and the one step to the decision. */
@Composable
internal fun AffairCard(world: WorldState, leads: Boolean, open: (Detail) -> Unit) {
    val affair = AffairDesk.waiting(world) ?: return
    val person = world.peopleById[affair.personId] ?: return
    MatterPanel(leads, affair.placeId.takeIf { !affair.kind.personal }, "${if (affair.kind.personal) "PERSÖNLICH" else "ANLIEGEN"} · ${if (affair.step == AffairStep.ASKED) "NOCH ${duration(affair.untilHour - world.hour).uppercase()}" else affair.step.label.uppercase()}",
        affair.kind.label, if (affair.kind.personal) Republic.Mint else Republic.Amber, Modifier.testTag("affair_card")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            PersonPortrait(world, person.id, 48)
            Column(Modifier.weight(1f)) {
                Text(person.name, style = MaterialTheme.typography.titleSmall, color = Os.text)
                Text(if (affair.step == AffairStep.REVIEW) "${affair.result}." else LocalStep.current?.takeIf { leads }?.why?.substringAfter(" braucht ")?.let { "Braucht $it" } ?: affair.reason, style = Os.body, color = if (leads) Os.text else Os.quiet)
            }
        }
        LeadAction(leads, if (affair.step == AffairStep.REVIEW) "Gespräch führen" else "Entscheiden", { open(Detail(DetailKind.AFFAIR, affair.id)) }, Modifier.fillMaxWidth().testTag("affair_open"))
    }
}

@Composable
internal fun AffairRow(world: WorldState, affair: Affair, open: (Detail) -> Unit) = OsRow(affair.kind.label,
    listOfNotNull(world.peopleById[affair.personId]?.name, if (affair.step == AffairStep.CLOSED) affair.result else affair.choice?.label).joinToString(" · "), Modifier.testTag("affair_row"), state = affair.word(world), tint = affair.tint(),
    lead = { PersonPortrait(world, affair.personId, 40) }) { open(Detail(DetailKind.AFFAIR, affair.id)) }

/** Everything that is under way, and what has become of the earlier ones. */
@Composable
internal fun AffairList(world: WorldState, open: (Detail) -> Unit) {
    val lead = AffairDesk.waiting(world)?.id
    val running = world.affairs.filter { it.open && it.id != lead }; val closed = world.affairs.filter { !it.open }.sortedByDescending { it.endHour }
    if (running.isEmpty() && closed.isEmpty()) return
    Column(Modifier.testTag("affair_list")) {
        if (running.isNotEmpty()) { OsSection("Anliegen"); running.forEach { AffairRow(world, it, open) } }
        if (closed.isNotEmpty()) Disclosure("Erledigte Anliegen", "${closed.size}", "affairs_closed") { closed.take(12).forEach { AffairRow(world, it, open) } }
    }
}

/** The file of one matter: what is the case, what can be done and what it costs, and afterwards what came of it. */
@Composable
internal fun AffairFile(world: WorldState, affair: Affair, model: CampaignViewModel, open: (Detail) -> Unit) {
    val person = world.peopleById[affair.personId]
    val full = Modifier.fillMaxWidth()
    Stage("${if (affair.kind.personal) "Persönlich" else "Anliegen"} · ${affair.step.label}", affair.kind.label, Modifier.bleed(top = 16.dp).testTag("affair_file"), world.system(affair.placeId).name, height = 200.dp, tint = affair.tint(),
        media = { SceneBackdrop(SceneArt.of(world, affair), world.placeArt(affair.placeId), affair.tint()) })
    if (person != null) OsRow(person.name, person.duty, state = StaffDesk.duty(world, person.id).text.takeIf { !affair.kind.personal }, lead = { PersonPortrait(world, person.id, 52) }) { open(Detail(DetailKind.PERSON, person.id)) }
    Text(affair.reason, style = MaterialTheme.typography.bodyLarge, color = Os.text)
    if (affair.step == AffairStep.ASKED) {
        OsSection("Deine Entscheidung", note = "noch ${duration(affair.untilHour - world.hour)}")
        val options = AffairDesk.options(world, affair)
        val first = options.indexOfFirst { it.reason == null }
        options.forEachIndexed { index, option ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LeadAction(index == first, option.choice.label, { model.submit { id, actor -> AffairOrder.Choose(id, actor, affair.id, option.choice) } }, full.testTag("affair_${option.choice.name}"), enabled = option.reason == null && !model.busy, reason = option.reason)
                Caption(option.choice.text)
            }
        }
        Caption("Ohne Antwort geht die Sache nach Ablauf der Frist ihren eigenen Weg.")
    }
    if (affair.step == AffairStep.REVIEW) {
        Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow("ERGEBNIS", affair.tint()); Text(affair.outcome?.label.orEmpty(), style = Os.title, color = Os.text); Text("${affair.result}.", Modifier.testTag("affair_result"), style = Os.body, color = Os.text) }
        OsSection("Was sagst du dazu?")
        val reviews = AffairDesk.reviews(world, affair)
        reviews.forEachIndexed { index, (choice, reason) -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LeadAction(index == 0, choice.label, { model.submit { id, actor -> AffairOrder.Review(id, actor, affair.id, choice) } }, full.testTag("affair_review_${choice.name}"), enabled = reason == null && !model.busy, reason = reason)
            Caption(choice.text) } }
    }
    if (affair.step == AffairStep.CLOSED) Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow("ABGESCHLOSSEN", affair.tint()); Text(affair.outcome?.label.orEmpty(), style = Os.title, color = Os.text); Text("${affair.result}.", Modifier.testTag("affair_result"), style = Os.body, color = Os.text)
        affair.choice?.let { FactLine("Entschieden", it.label) }; affair.review?.let { FactLine("Danach", it.label) } }
    // What carries it on is the ordinary file of the task, the plan or the calendar.
    if (affair.step == AffairStep.RUNNING) {
        OsSection("Was gerade geschieht")
        val task = world.staffTasks.find { it.id == affair.linkId }; val date = world.servicePlan.dates.find { it.id == affair.linkId }; val meeting = world.rendezvous.find { it.id == affair.linkId }
        when {
            task != null -> StaffTaskRow(world, task, open)
            date != null -> OsRow(date.kind.label, moment(world, date.hour), lead = { Icon(Glyphs.Calendar, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.PLAN, date.personId)) }
            meeting != null -> OsRow(meeting.what, moment(world, meeting.hour), lead = { Icon(Glyphs.Calendar, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.CHAT, Chats.direct(meeting.personId))) }
            else -> FactLine(affair.choice?.label.orEmpty(), affair.dueHour?.let { "Ergebnis ${moment(world, it)}" } ?: "Unterwegs nach ${world.system(affair.placeId).name}")
        }
        affair.dueHour?.takeIf { it > world.hour }?.let { due -> androidx.compose.runtime.key(world.hour) { PrimaryAction("Bis zum Ergebnis · ${duration(due - world.hour)}", { model.skipTo(due) }, full.testTag("affair_skip"), Glyphs.FastForward, !model.busy) } }
    }
    if (person != null) FileLink("Unterhaltung mit ${person.name.substringBefore(' ')}", "Was dazu geschrieben wurde", Glyphs.Article) { open(Detail(DetailKind.CHAT, Chats.direct(person.id))) }
    if (affair.log.isNotEmpty()) { OsSection("Verlauf"); affair.log.asReversed().forEach { LogLine(timestamp(it.hour), it.text) } }
}

private fun moment(world: WorldState, hour: Long) = ChatDesk.moment(world, hour)

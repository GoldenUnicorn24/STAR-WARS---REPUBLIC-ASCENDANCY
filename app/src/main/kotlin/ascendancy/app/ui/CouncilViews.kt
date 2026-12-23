package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private fun signed(n: Int) = if (n > 0) "+$n" else "$n"
private fun CouncilDesk.Stance.tint(): Color = when { score >= 8 -> Os.good; score > -8 -> Os.quiet; else -> Os.danger }
private fun Ballot.tint(): Color = when (this) { Ballot.YES -> Os.good; Ballot.NO -> Os.danger; Ballot.ABSTAIN -> Os.quiet }
internal fun Motion.tint(): Color = when { step == MotionStep.PREPARING -> Os.warning; step == MotionStep.RUNNING -> Os.action; end in setOf(MotionEnd.DONE, MotionEnd.ADOPTED) -> Os.good; end in setOf(MotionEnd.FAILED, MotionEnd.REJECTED) -> Os.danger; else -> Os.quiet }
internal fun Treaty.tint(): Color = when { step == TreatyStep.ACTIVE || end == TreatyEnd.EXPIRED -> Os.good; step == TreatyStep.COUNTER -> Os.warning; open -> Os.action; end in setOf(TreatyEnd.BROKEN, TreatyEnd.REFUSED, TreatyEnd.DENIED) -> Os.danger; else -> Os.quiet }
private fun Motion.word(world: WorldState) = when (step) { MotionStep.PREPARING -> "in ${duration(voteHour - world.hour)}"; MotionStep.RUNNING -> "noch ${duration((dueHour ?: world.hour) - world.hour)}"; else -> end?.label.orEmpty() }
private fun Treaty.word(world: WorldState) = when (step) { TreatyStep.OFFERED -> "Antwort in ${duration((answerHour ?: world.hour) - world.hour)}"; TreatyStep.ACTIVE -> "noch ${duration((untilHour ?: world.hour) - world.hour)}"; TreatyStep.CLOSED -> end?.label.orEmpty(); else -> step.label }

@Composable
private fun Reasons(list: List<CouncilDesk.Reason>, limit: Int = 4) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    list.take(limit).forEach { FactLine(it.text, signed(it.points), tint = if (it.points > 0) Os.good else if (it.points < 0) Os.danger else Os.text) } }

/** On Today: the one political thing that needs an answer. */
@Composable
internal fun CouncilCard(world: WorldState, leads: Boolean, open: (Detail) -> Unit) {
    val (call, about) = CouncilDesk.waiting(world) ?: return
    val motion = about?.let { id -> world.council.motions.find { it.id == id } }; val treaty = about?.let { id -> world.council.treaties.find { it.id == id } }
    val (title, text, word) = when (call) {
        CouncilDesk.Call.SEAT -> Triple("Berufung: ${world.council.offer?.label}", world.council.offer?.text.orEmpty(), "Berufung ansehen")
        CouncilDesk.Call.COUNTER -> Triple("Gegenangebot", treaty?.let { "${world.peopleById[it.envoyId]?.name} verlangt ${it.counterGift} Credits bei ${it.counterDays} Tagen Laufzeit." }.orEmpty(), "Antworten")
        CouncilDesk.Call.BALLOT -> Triple("Abstimmung", motion?.let { "${it.kind.label} für ${world.system(it.placeId).name}, ${if (it.voteHour > world.hour) "in ${duration(it.voteHour - world.hour)}" else "jetzt"}." }.orEmpty(), "Stimme abgeben")
    }
    MatterPanel(leads, motion?.placeId ?: treaty?.placeId, "AUSSCHUSS", title, Republic.Metal, Modifier.testTag("council_card"), scene = SceneArt.Council.takeIf { call == CouncilDesk.Call.SEAT }) {
        Text(text, style = Os.body, color = Os.text)
        LeadAction(leads, word, { open(when (call) { CouncilDesk.Call.SEAT -> Detail(DetailKind.COUNCIL); CouncilDesk.Call.COUNTER -> Detail(DetailKind.TREATY, about); CouncilDesk.Call.BALLOT -> Detail(DetailKind.MOTION, about) }) }, Modifier.fillMaxWidth().testTag("council_open"))
    }
}

/** The way into politics, for everybody. Whoever has no office reads what is possible without one. */
@Composable
internal fun CouncilRow(world: WorldState, open: (Detail) -> Unit) {
    val c = world.council; val running = c.motions.count { it.open && (it.petition || it.sponsorId == world.playerId) } + c.treaties.count { it.open }
    OsRow("Politik und Diplomatie", listOf(c.seat.label, if (running == 0) "Anträge, Abstimmungen, Abkommen" else if (running == 1) "ein Vorgang läuft" else "$running Vorgänge laufen").joinToString(" · "), Modifier.testTag("manage_council"),
        state = if (CouncilDesk.waiting(world) != null) "Entscheiden" else null, tint = Os.warning, lead = { Icon(Glyphs.Handshake, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.COUNCIL)) }
}

@Composable
private fun MotionRow(world: WorldState, m: Motion, open: (Detail) -> Unit) = OsRow("${m.kind.label} · ${world.system(m.placeId).name}",
    if (m.step == MotionStep.CLOSED || m.step == MotionStep.LATER) m.result else listOfNotNull(if (m.petition) "Deine Petition" else if (m.sponsorId == world.playerId) "Dein Antrag" else "Antrag von ${world.peopleById[m.sponsorId]?.name}", m.credits.takeIf { it > 0 }?.let { "$it Credits" }).joinToString(" · "),
    Modifier.testTag("motion_row"), state = m.word(world), tint = m.tint(), lead = { Icon(if (m.kind == MotionKind.TREATY) Glyphs.Handshake else if (m.kind == MotionKind.INFRASTRUCTURE) Glyphs.Construction else if (m.kind == MotionKind.SUPPLY) Glyphs.Fuel else Glyphs.Shield, null, Modifier.size(22.dp), tint = m.tint()) }) { open(Detail(DetailKind.MOTION, m.id)) }

@Composable
private fun TreatyRow(world: WorldState, t: Treaty, open: (Detail) -> Unit) = OsRow("${t.kind.label} · ${world.factions.first { it.id == t.partnerId }.name}", if (t.open) "${world.system(t.placeId).name} und ${world.system(t.otherId).name}" else t.result,
    Modifier.testTag("treaty_row"), state = t.word(world), tint = t.tint(), lead = { Icon(Glyphs.Handshake, null, Modifier.size(22.dp), tint = t.tint()) }) { open(Detail(DetailKind.TREATY, t.id)) }

/** The committee: what the player is there, what can be done now, what is under way, who sits there. */
@Composable
internal fun CouncilFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val c = world.council; val full = Modifier.fillMaxWidth()
    Stage(world.playerFaction.name, CouncilDesk.title(world), Modifier.bleed(top = 16.dp).testTag("council_file"), "Du: ${c.seat.label}", height = 200.dp, tint = Republic.Metal, media = { SceneBackdrop(councilArt(world), null, Republic.Metal) })
    if (c.members.isEmpty()) { EmptyStatePanel(Glyphs.Handshake, "Noch nicht zusammengetreten", "Der Ausschuss wird um Mitternacht besetzt. Danach kannst du hier Petitionen einbringen."); return }
    KeyFigures(listOf(Triple("Einfluss", "${c.influence}", Os.text), Triple("Durchgesetzt", "${c.passed}", Os.text), Triple("Haushalt", number(c.fund), Os.text)), Modifier.testTag("council_figures"))
    c.offer?.let { seat ->
        Column(full.plate(Republic.Raised, edge = Os.warning.copy(alpha = 0.6f)).padding(Os.l).testTag("council_offer"), verticalArrangement = Arrangement.spacedBy(Os.m)) {
            Eyebrow("BERUFUNG", Os.warning); Text(seat.label, style = Os.title, color = Os.text); Text(seat.text, style = Os.body, color = Os.text)
            PrimaryAction("Annehmen", { model.submit { id, actor -> CouncilOrder.Answer(id, actor, true) } }, full.testTag("council_accept"), enabled = !model.busy)
            SecondaryAction("Ablehnen", { model.submit { id, actor -> CouncilOrder.Answer(id, actor, false) } }, full.testTag("council_decline"), enabled = !model.busy)
        }
    }
    if (CouncilDesk.suspended(world)) Text("Dein Sitz ruht, solange du ein militärisches Kommando führst. Beraten darfst du weiterhin.", style = Os.body, color = Os.warning) else Caption(c.seat.text)
    LeadAction(c.offer == null, if (CouncilDesk.voice(world)) "Antrag stellen" else "Petition einbringen", { open(Detail(DetailKind.MOTION_PLAN)) }, full.testTag("council_propose"), Glyphs.Article, !model.busy)
    SecondaryAction("Mit einer anderen Seite verhandeln", { open(Detail(DetailKind.TREATY_PLAN)) }, full.testTag("council_negotiate"), Glyphs.Handshake, CouncilDesk.voice(world) && !model.busy, if (CouncilDesk.voice(world)) null else "Verhandeln darf nur, wer im Ausschuss eine Stimme hat.")
    CouncilDesk.nextSeat(world)?.let { (seat, missing) ->
        OsSection("Dein nächster Schritt")
        FactLine(seat.label, missing ?: if (seat == CouncilSeat.CHAIR) "Wahl möglich" else "Die Berufung folgt am nächsten Morgen", tint = if (missing == null) Os.good else Os.text)
        if (seat == CouncilSeat.CHAIR && missing == null) { val votes = remember(world) { CouncilDesk.election(world) }
            SecondaryAction("Für den Vorsitz kandidieren", { model.submit { id, actor -> CouncilOrder.StandForChair(id, actor) } }, full.testTag("council_stand"), Glyphs.Star, !model.busy); Caption("Voraussichtlich ${votes.count { it.ballot == Ballot.YES } + 1} von ${votes.size + 1} Stimmen für dich.") }
    }
    val open1 = c.motions.filter { it.step == MotionStep.PREPARING || it.step == MotionStep.RUNNING }; // An own motion that was refused stays in sight for two weeks, because there may be another way.
    val refused = remember(world) { c.motions.lastOrNull { it.end == MotionEnd.REJECTED && it.sponsorId == world.playerId || it.end == MotionEnd.REJECTED && it.petition }?.takeIf { world.hour - it.voteHour <= 14 * 24 && c.motions.none { n -> n.startHour > it.voteHour && (n.petition || n.sponsorId == world.playerId) } && CouncilDesk.second(world, it) != null } }
    val done = c.motions.filter { it !in open1 && it != refused }.asReversed()
    OsSection("Tagesordnung")
    if (open1.isEmpty() && refused == null) Caption("Gerade liegt kein Antrag vor.") else open1.forEach { MotionRow(world, it, open) }
    refused?.let { m -> Overline("Abgelehnt, ein anderer Weg ist offen"); MotionRow(world, m, open) }
    if (c.treaties.isNotEmpty()) { OsSection("Abkommen"); c.treaties.filter { it.open }.forEach { TreatyRow(world, it, open) }; c.treaties.filter { !it.open }.asReversed().take(6).forEach { TreatyRow(world, it, open) } }
    OsSection("Mitglieder", note = "Mehrheit der Anwesenden")
    c.members.forEach { m -> world.peopleById[m.personId]?.let { p -> val bond = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == p.id }
        OsRow(p.name, m.focus.label, Modifier.testTag("council_member"), state = when { p.id in world.captivity -> "Verhindert"; bond == null -> "Noch nicht bekannt"; else -> "Vertrauen ${bondWord(0, bond.trust)}" }, lead = { PersonPortrait(world, p.id, 44) }) { open(Detail(DetailKind.PERSON, p.id)) } } }
    if (done.isNotEmpty()) Disclosure("Frühere Beschlüsse", "${done.size}", "council_closed") { done.take(12).forEach { MotionRow(world, it, open) } }
    if (c.seat != CouncilSeat.NONE) QuietAction("Amt niederlegen", !model.busy, Modifier.testTag("council_resign")) { model.submit { id, actor -> CouncilOrder.StepDown(id, actor) } }
    Caption("Der Haushalt gehört dem Ausschuss und wächst alle 30 Tage um ${number(Council.GRANT)} Credits. Dein Dienstkonto bleibt davon getrennt. Gremium und Zahlen sind Teil dieses Spiels, keine Kanonangabe.")
}

/** One motion from the preparation to what is left of it a month later. */
@Composable
internal fun MotionFile(world: WorldState, m: Motion, model: CampaignViewModel, open: (Detail) -> Unit) {
    val full = Modifier.fillMaxWidth(); val place = world.system(m.placeId)
    Stage("${if (m.petition) "Petition" else "Antrag"} · ${m.step.label}", m.kind.label, Modifier.bleed(top = 16.dp).testTag("motion_file"), place.name, height = 188.dp, tint = m.tint(), media = { SceneBackdrop(if (m.kind == MotionKind.TREATY) ordered("scene.treaty", SceneArt.Council) else null, world.placeArt(m.placeId), m.tint()) })
    Text(m.reason, style = MaterialTheme.typography.bodyLarge, color = Os.text)
    MotionPath(world, m)
    if (m.kind != MotionKind.TREATY) { FactLine("Umfang", "${m.scale.label}, ${number(m.credits)} Credits"); FactLine("Eingebracht von", if (m.sponsorId == world.playerId) "Dir" else world.peopleById[m.sponsorId]?.name.orEmpty()) }
    else world.council.treaties.find { it.id == m.treatyId }?.let { TreatyRow(world, it, open) }
    if (m.step == MotionStep.PREPARING) {
        val (yes, no, open1) = CouncilDesk.forecast(world, m); val mine = CouncilDesk.voice(world)
        Column(full.plate().padding(Os.l).testTag("motion_forecast"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
            Eyebrow("STAND VOR DER ABSTIMMUNG", if (yes > no) Os.good else Os.warning)
            Text("$yes dafür, $no dagegen, $open1 offen", style = Os.title, color = Os.text)
            Bench(world, m)
            Caption("Abstimmung ${ChatDesk.moment(world, m.voteHour)}. Nötig sind mehr Stimmen dafür als dagegen, und mehr als die Hälfte der Sitze muss anwesend sein. Bis dahin kann sich jede Haltung noch etwas verschieben.")
        }
        if (mine) {
            OsSection("Deine Stimme", note = m.ballot?.label ?: "noch nicht abgegeben")
            FilterLine(Ballot.entries.map { it.label }, m.ballot?.label.orEmpty()) { label -> model.submit { id, actor -> CouncilOrder.Cast(id, actor, m.id, Ballot.entries.first { it.label == label }) } }
        }
        androidx.compose.runtime.key(world.hour) { if (m.voteHour > world.hour) LeadAction(!mine || m.ballot != null, "Bis zur Abstimmung · ${duration(m.voteHour - world.hour)}", { model.skipTo(m.voteHour) }, full.testTag("motion_skip"), Glyphs.FastForward, !model.busy) }
        if (mine && world.council.seat == CouncilSeat.CHAIR) SecondaryAction("Jetzt abstimmen lassen", { model.submit { id, actor -> CouncilOrder.CallVote(id, actor, m.id) } }, full.testTag("motion_call"), Glyphs.Check, world.hour - m.startHour >= 12 && !model.busy, if (world.hour - m.startHour < 12) "Ein Antrag muss mindestens zwölf Stunden ausliegen." else null)
        OsSection("Unterstützung suchen", note = "noch ${CouncilDesk.talksLeft(world, m)} Gespräche")
        world.council.members.forEach { MemberStance(world, m, it, model) }
        if (m.petition || m.sponsorId == world.playerId && m.kind != MotionKind.TREATY) QuietAction("Antrag zurückziehen", !model.busy, Modifier.testTag("motion_withdraw")) { model.submit { id, actor -> CouncilOrder.Withdraw(id, actor, m.id) } }
        return
    }
    if (m.end != null) Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow("ERGEBNIS", m.tint()); Text(m.end!!.label, style = Os.title, color = Os.text); Text("${m.result}.", Modifier.testTag("motion_result"), style = Os.body, color = Os.text) }
    // A no is not the end. What weighed most is said, and what could be tried instead.
    if (m.petition || m.sponsorId == world.playerId) remember(world, m) { CouncilDesk.second(world, m) }?.let { next -> Column(Modifier.testTag("motion_second"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        OsSection("Ein anderer Weg"); Text("Am schwersten wog: ${next.why}.", style = Os.body, color = Os.text)
        val outlook = CouncilDesk.forecast(world, CouncilDesk.draft(world, next.kind, next.place, next.scale)); FactLine("Möglich wäre", next.text); FactLine("Heutiger Stand", "${outlook.first} dafür, ${outlook.second} dagegen, ${outlook.third} offen", tint = if (outlook.first > outlook.second) Os.good else Os.warning)
        PrimaryAction("Stattdessen beantragen", { model.submit { id, actor -> CouncilOrder.Propose(id, actor, next.kind, next.place, next.scale) } }, full.testTag("motion_instead"), Glyphs.Article, !model.busy) } }
    if (m.step == MotionStep.RUNNING) {
        OsSection("Umsetzung")
        world.peopleById[m.executorId]?.let { p -> OsRow(p.name, "Verantwortlich · Verwaltung ${p.skills[Skill.ADMINISTRATION]}", Modifier.testTag("motion_executor"), lead = { PersonPortrait(world, p.id, 44) }) { open(Detail(DetailKind.PERSON, p.id)) } }
        place.economy?.let { FactLine("Sicherheit vor Ort", "${it.security} %", tint = Os.condition(it.security)) }
        m.dueHour?.takeIf { it > world.hour }?.let { due -> androidx.compose.runtime.key(world.hour) { PrimaryAction("Bis zum Abschluss · ${duration(due - world.hour)}", { model.skipTo(due) }, full.testTag("motion_due"), Glyphs.FastForward, !model.busy) } }
    }
    if (m.step == MotionStep.LATER) Caption("Was davon bleibt, zeigt sich ${ChatDesk.moment(world, m.dueHour ?: world.hour)}.")
    if (m.votes.isNotEmpty()) Disclosure("Abstimmung", "${m.yes()} dafür, ${m.no()} dagegen, ${m.votes.size - m.yes() - m.no()} enthalten", "motion_votes") { m.votes.forEach { v ->
        Row(full.padding(vertical = Os.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) { PersonPortrait(world, v.personId, 36)
            Column(Modifier.weight(1f)) { Text(if (v.personId == world.playerId) "Du" else world.peopleById[v.personId]?.name.orEmpty(), style = MaterialTheme.typography.titleSmall, color = Os.text); Text(v.reason, style = Os.note, color = Os.quiet) }
            Text(v.ballot.label, style = Os.note, color = v.ballot.tint()) } } }
    FileLink(place.name, "Systemakte mit den aktuellen Werten", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, m.placeId)) }
    OsSection("Verlauf"); m.log.asReversed().forEach { LogLine(timestamp(it.hour), it.text) }
}

/** Where a motion stands on its way, with the day of every step. */
@Composable
private fun MotionPath(world: WorldState, m: Motion) { val done = m.end != null; val refused = m.end in setOf(MotionEnd.REJECTED, MotionEnd.QUORUM, MotionEnd.WITHDRAWN)
    val steps = listOfNotNull("Eingebracht" to m.startHour, "Abstimmung" to m.voteHour, if (refused || m.kind == MotionKind.TREATY) null else "Abschluss" to (m.endHour ?: m.dueHour?.takeIf { m.step == MotionStep.RUNNING } ?: (m.voteHour + m.kind.days * 24L)))
    val at = when (m.step) { MotionStep.PREPARING -> 0; MotionStep.RUNNING -> 1; else -> if (done) steps.lastIndex else 1 }
    Row(Modifier.fillMaxWidth().testTag("motion_path"), horizontalArrangement = Arrangement.spacedBy(Os.xs)) { steps.forEachIndexed { i, (name, hour) ->
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Box(Modifier.fillMaxWidth().height(3.dp).background(if (refused && i == steps.lastIndex) Os.danger else if (i <= at) Os.good else Republic.Elevated))
            Text(name, style = MaterialTheme.typography.labelLarge, color = if (i <= at) Os.text else Os.quiet); Text(galacticDate(hour).substringAfter("· ").substringBefore(" ·"), style = Os.note, color = Os.quiet) } } }
}

/** The whole committee in one row. The ring says how somebody stands today, the sign below says it without color. */
@Composable
private fun Bench(world: WorldState, m: Motion) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("motion_bench"), horizontalArrangement = Arrangement.spacedBy(Os.s)) {
    world.council.members.forEach { member -> val stance = remember(world, m) { CouncilDesk.stance(world, m, member) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Box(Modifier.border(2.dp, stance.tint(), androidx.compose.foundation.shape.CircleShape).padding(3.dp)) { PersonPortrait(world, member.personId, 38) }
            Text(if (member.personId in world.captivity) "fehlt" else if (stance.ballot == Ballot.YES) "dafür" else if (stance.ballot == Ballot.NO) "dagegen" else "offen", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified), color = stance.tint()) } }
}

/** One member before the vote: the position, why, and what a talk would bring. */
@Composable
private fun MemberStance(world: WorldState, m: Motion, member: CouncilMember, model: CampaignViewModel) {
    val p = world.peopleById[member.personId] ?: return
    val stance = remember(world, m) { CouncilDesk.stance(world, m, member) }
    var shown by rememberSaveable(m.id.value, p.id.value) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        OsRow(p.name, "${member.focus.label} · ${stance.reasons.firstOrNull()?.text.orEmpty()}", Modifier.testTag("stance_${member.focus.name}_${p.id.value}"), state = if (p.id in world.captivity) "Verhindert" else stance.label, tint = stance.tint(), lead = { PersonPortrait(world, p.id, 44) }) { shown = !shown }
        if (shown) Column(Modifier.fillMaxWidth().padding(vertical = Os.s).testTag("stance_open"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
            Reasons(stance.reasons, 6)
            m.talks.find { it.personId == p.id }?.let { Text("Ihr habt gesprochen: ${it.appeal.label} (${signed(it.effect)}).", style = Os.body, color = Os.text); return@Column }
            Appeal.entries.forEach { appeal -> val block = CouncilDesk.talkBlock(world, m, p.id, appeal); val gain = CouncilDesk.effect(world, m, p.id, appeal)
                SecondaryAction("${appeal.label} · ${signed(gain)}", { model.submit { id, actor -> CouncilOrder.Persuade(id, actor, m.id, p.id, appeal) } }, Modifier.fillMaxWidth().testTag("appeal_${appeal.name}"), enabled = block == null && !model.busy, disabledReason = block)
                Caption(appeal.text) }
        }
    }
}

/** What is asked for, where, how much. The outlook is there before anything is filed. */
@Composable
internal fun MotionPlanner(world: WorldState, wanted: EntityId?, model: CampaignViewModel, close: () -> Unit) {
    var kindName by rememberSaveable { mutableStateOf(MotionKind.SUPPLY.name) }; var scaleName by rememberSaveable { mutableStateOf(MotionScale.SMALL.name) }; var placeId by rememberSaveable { mutableStateOf(wanted?.value) }
    val kind = MotionKind.valueOf(kindName); val scale = MotionScale.valueOf(scaleName); val voice = CouncilDesk.voice(world)
    Stage(CouncilDesk.title(world), if (voice) "Antrag stellen" else "Petition einbringen", Modifier.bleed(top = 16.dp).testTag("motion_planner"), "Vorhaben, System und Umfang", height = 168.dp, media = { SceneBackdrop(councilArt(world), null, Republic.Metal) })
    val places = remember(world, kind) { CouncilDesk.places(world, kind) }
    val shown = (listOfNotNull(wanted?.let { world.systemsById[it] }?.takeIf { it.economy != null && it.controllerId == world.player.factionId }) + places).distinct().take(6)
    if (shown.isEmpty() || world.council.members.isEmpty()) { EmptyStatePanel(Glyphs.Handshake, "Zurzeit nicht möglich", "Der Ausschuss ist noch nicht besetzt oder deine Seite verwaltet kein System."); return }
    val place = shown.find { it.id.value == placeId } ?: shown.first()
    Eyebrow("VORHABEN"); FilterLine(MotionKind.entries.filter { it != MotionKind.TREATY }.map { it.label }, kind.label) { label -> kindName = MotionKind.entries.first { it.label == label }.name }
    Caption(kind.text)
    Eyebrow("SYSTEM")
    shown.forEach { s -> val e = s.economy!!; val active = s.id == place.id
        Row(Modifier.fillMaxWidth().plate(if (active) Republic.Raised else Republic.Base, edge = if (active) Republic.Blue else Republic.Edge).clickable(role = Role.RadioButton) { placeId = s.id.value }.semantics { selected = active }.testTag("motion_place_${s.id.value}").heightIn(min = 56.dp).padding(horizontal = Os.m, vertical = Os.s), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(s.name, style = MaterialTheme.typography.titleSmall, color = Os.text)
                Text(when (kind) { MotionKind.SUPPLY -> "Vorrat ${e.stock.alloy} Legierung, ${e.stock.fuel} Treibstoff" + if (e.shortage) ", Engpass" else ""; MotionKind.INFRASTRUCTURE -> "Infrastruktur ${e.infrastructure} %, Sicherheit ${e.security} %"
                    MotionKind.REGION -> "${s.region}: ${CouncilDesk.region(world, s).size} Systeme, im Mittel ${CouncilDesk.region(world, s).map { it.economy!!.infrastructure }.average().toInt()} % Infrastruktur" + (CouncilDesk.waiting(world, s)?.let { ". Warten muss: $it" } ?: "")
                    MotionKind.CONVOYS -> CouncilDesk.short(world, s).let { needy -> "Bekommen: ${needy.joinToString { it.name }}. Abgeben: ${CouncilDesk.donors(world, needy).joinToString { it.name }.ifEmpty { "niemand" }}" }
                    MotionKind.YARD -> CouncilDesk.yard(world, s)?.let { "${it.name}: ${it.slots} ${if (it.slots == 1) "Platz" else "Plätze"}, ${world.ordersListByYard[it.id].orEmpty().size} Aufträge" } ?: "Keine eigene Werft"
                    else -> "Sicherheit ${e.security} %" + if (e.rebuild != null) ", im Wiederaufbau" else "" }, style = Os.note, color = Os.quiet) }
            CouncilDesk.need(world, s, kind).let { Text(when { it >= 14 -> "Dringend"; it >= 3 -> "Bedarf"; else -> "Gut versorgt" }, style = Os.note, color = when { it >= 14 -> Os.danger; it >= 3 -> Os.warning; else -> Os.quiet }) }
        } }
    Eyebrow("UMFANG"); FilterLine(MotionScale.entries.map { it.label }, scale.label) { label -> scaleName = MotionScale.entries.first { it.label == label }.name }
    val draft = CouncilDesk.draft(world, kind, place.id, scale); val problem = CouncilDesk.check(world, draft); val (yes, no, open1) = CouncilDesk.forecast(world, draft)
    Column(Modifier.fillMaxWidth().plate().padding(Os.l).testTag("motion_outlook"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Eyebrow("AUSSICHTEN")
        FactLine("Kosten", "${number(draft.credits)} von ${number(world.council.fund)} Credits"); FactLine("Dauer nach dem Beschluss", "${kind.days} Tage"); FactLine("Abstimmung", ChatDesk.moment(world, draft.voteHour))
        if (draft.petition) FactLine("Bringt es ein", world.peopleById[draft.sponsorId]?.name.orEmpty())
        FactLine("Heutiger Stand", "$yes dafür, $no dagegen, $open1 offen", tint = if (yes > no) Os.good else Os.warning)
    }
    PrimaryAction(if (voice) "Antrag einbringen" else "Petition übergeben", { model.submitNaval(close) { id, actor -> CouncilOrder.Propose(id, actor, kind, place.id, scale) } }, Modifier.fillMaxWidth().testTag("motion_confirm"), Glyphs.Article, problem == null && !model.busy, problem)
}

/** One agreement: the terms, who speaks for the other side, what is owed, and how it stands. */
@Composable
internal fun TreatyFile(world: WorldState, t: Treaty, model: CampaignViewModel, open: (Detail) -> Unit) {
    val full = Modifier.fillMaxWidth(); val partner = world.factions.first { it.id == t.partnerId }
    Stage("Abkommen · ${t.step.label}", t.kind.label, Modifier.bleed(top = 16.dp).testTag("treaty_file"), partner.name, height = 188.dp, tint = t.tint(), media = { SceneBackdrop(ordered("scene.treaty", SceneArt.Council), world.placeArt(t.placeId), t.tint()) })
    Text(t.kind.text, style = MaterialTheme.typography.bodyLarge, color = Os.text)
    world.peopleById[t.envoyId]?.let { p -> OsRow(p.name, "Verhandelt für die Gegenseite: ${partner.name}", Modifier.testTag("treaty_envoy"), lead = { PersonPortrait(world, p.id, 48) }) { open(Detail(DetailKind.PERSON, p.id)) } }
    if (t.end != null) Column(full.plate().padding(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) { Eyebrow("ERGEBNIS", t.tint()); Text(t.end!!.label, style = Os.title, color = Os.text); Text("${t.result}.", Modifier.testTag("treaty_result"), style = Os.body, color = Os.text) }
    if (t.step == TreatyStep.COUNTER) Column(full.plate(Republic.Raised, edge = Os.warning.copy(alpha = 0.6f)).padding(Os.l).testTag("treaty_counter"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Eyebrow("GEGENANGEBOT", Os.warning); FactLine("Zahlung", "${number(t.gift)} → ${number(t.counterGift ?: t.gift)} Credits"); FactLine("Laufzeit", "${t.days} → ${t.counterDays ?: t.days} Tage") }
    CouncilDesk.moves(world, t).filter { it.first != TreatyMove.TERMINATE }.forEachIndexed { i, (move, reason) -> LeadAction(i == 0 && t.step == TreatyStep.COUNTER, move.label, { model.submit { id, actor -> CouncilOrder.Settle(id, actor, t.id, move) } }, full.testTag("treaty_${move.name}"), enabled = reason == null && !model.busy, reason = reason); Caption(move.text) }
    if (t.step == TreatyStep.OFFERED) t.answerHour?.takeIf { it > world.hour }?.let { due -> androidx.compose.runtime.key(world.hour) { PrimaryAction("Bis zur Antwort · ${duration(due - world.hour)}", { model.skipTo(due) }, full.testTag("treaty_skip"), Glyphs.FastForward, !model.busy) } }
    OsSection("Bedingungen")
    FactLine("Eigenes System", world.system(t.placeId).name); FactLine("Ihr System", world.system(t.otherId).name); FactLine("Laufzeit", "${t.days} Tage" + (t.untilHour?.takeIf { t.open }?.let { ", bis ${ChatDesk.moment(world, it).removePrefix("am ")}" } ?: "")); FactLine("Zahlung", if (t.gift == 0L) "keine" else "${number(t.gift)} Credits"); FactLine("Pflicht", t.kind.duty)
    if (t.fromHour != null) FactLine("Eingehalten", if (t.kind == TreatyKind.TRUCE) "${(((t.endHour ?: world.hour) - t.fromHour!!) / 24)} Tage" else "${t.kept} Lieferungen, ${t.missed} ausgefallen", tint = if (t.missed > 0) Os.warning else Os.text)
    if (t.step == TreatyStep.RATIFYING) world.council.motions.find { it.id == t.motionId }?.let { MotionRow(world, it, open) }
    CouncilDesk.moves(world, t).firstOrNull { it.first == TreatyMove.TERMINATE }?.let { (move, reason) -> SecondaryAction(move.label, { model.submit { id, actor -> CouncilOrder.Settle(id, actor, t.id, move) } }, full.testTag("treaty_TERMINATE"), enabled = reason == null && !model.busy, disabledReason = reason); Caption(move.text) }
    OsSection("Verlauf"); t.log.asReversed().forEach { LogLine(timestamp(it.hour), it.text) }
}

@Composable
internal fun TreatyPlanner(world: WorldState, model: CampaignViewModel, close: () -> Unit) {
    val kinds = TreatyKind.entries.filter { k -> CouncilDesk.partners(world, k).any { CouncilDesk.pairs(world, k, it.id).isNotEmpty() } }
    Stage(CouncilDesk.title(world), "Verhandeln", Modifier.bleed(top = 16.dp).testTag("treaty_planner"), "Gegenstand, Partner und Bedingungen", height = 168.dp, media = { SceneBackdrop(councilArt(world), null, Republic.Metal) })
    if (kinds.isEmpty()) { EmptyStatePanel(Glyphs.Handshake, "Keine Verhandlung möglich", "Dafür müssten eigene Systeme an Systeme einer anderen Seite grenzen."); return }
    var kindName by rememberSaveable { mutableStateOf(kinds.first().name) }; var partnerId by rememberSaveable { mutableStateOf<String?>(null) }; var pairName by rememberSaveable { mutableStateOf<String?>(null) }
    var days by rememberSaveable { mutableStateOf(CouncilDesk.TERMS.first()) }; var gift by rememberSaveable { mutableStateOf(0L) }
    val kind = kinds.find { it.name == kindName } ?: kinds.first()
    val partners = CouncilDesk.partners(world, kind).filter { CouncilDesk.pairs(world, kind, it.id).isNotEmpty() }; val partner = partners.find { it.id.value == partnerId } ?: partners.first()
    val pairs = remember(world, kind, partner.id) { CouncilDesk.pairs(world, kind, partner.id).take(5) }; fun name(p: Pair<StarSystem, StarSystem>) = "${p.first.name} – ${p.second.name}"
    val pair = pairs.find { name(it) == pairName } ?: pairs.first()
    Eyebrow("GEGENSTAND"); FilterLine(kinds.map { it.label }, kind.label) { label -> kindName = kinds.first { it.label == label }.name; pairName = null }; Caption("${kind.text} Pflicht: ${kind.duty}.")
    if (partners.size > 1) { Eyebrow("PARTNER"); FilterLine(partners.map { it.name }, partner.name) { label -> partnerId = partners.first { it.name == label }.id.value; pairName = null } } else FactLine("Partner", partner.name)
    Eyebrow("SYSTEME"); FilterLine(pairs.map(::name), name(pair)) { pairName = it }
    Eyebrow("LAUFZEIT"); FilterLine(CouncilDesk.TERMS.map { "$it Tage" }, "$days Tage") { label -> days = label.substringBefore(' ').toInt() }
    Eyebrow("ZAHLUNG"); FilterLine(CouncilDesk.GIFTS.map { if (it == 0L) "Keine" else "${number(it)} Credits" }, if (gift == 0L) "Keine" else "${number(gift)} Credits") { label -> gift = CouncilDesk.GIFTS.first { (if (it == 0L) "Keine" else "${number(it)} Credits") == label } }
    val draft = CouncilDesk.offer(world, kind, partner.id, pair.first.id, pair.second.id, days, gift) ?: return
    val problem = CouncilDesk.check(world, draft); val view = remember(world, draft) { CouncilDesk.prospects(world, draft) }
    Column(Modifier.fillMaxWidth().plate().padding(Os.l).testTag("treaty_outlook"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Eyebrow("EINSCHÄTZUNG"); Text(CouncilDesk.outlook(view.score), style = Os.title, color = if (view.score >= 55) Os.good else if (view.score >= 30) Os.warning else Os.danger)
        FactLine("Gegenüber", world.peopleById[draft.envoyId]?.name.orEmpty()); remember(world, partner.id) { Strategy.of(world, partner.id) }.let { FactLine("Ziel der anderen Seite", it.aim.label) }; Reasons(view.reasons)
        Caption("Die Antwort kommt nach anderthalb Tagen. Danach muss der Ausschuss zustimmen.")
    }
    PrimaryAction("Angebot überbringen", { model.submitNaval(close) { id, actor -> CouncilOrder.Offer(id, actor, kind, partner.id, pair.first.id, pair.second.id, days, gift) } }, Modifier.fillMaxWidth().testTag("treaty_confirm"), Glyphs.Handshake, problem == null && !model.busy, problem)
}

package ascendancy.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** The page behind a step of [PlayerJourney]. One theme has one page, wherever it was touched. */
internal fun PlayerJourney.Way.detail(): Detail = Detail(when (place) {
    PlayerJourney.Place.BATTLE -> DetailKind.BATTLE; PlayerJourney.Place.GROUND_OP -> DetailKind.GROUND_OP; PlayerJourney.Place.MATTER -> DetailKind.MATTER
    PlayerJourney.Place.AFFAIR -> DetailKind.AFFAIR; PlayerJourney.Place.TALE -> DetailKind.TALE; PlayerJourney.Place.COUNCIL -> DetailKind.COUNCIL; PlayerJourney.Place.TREATY -> DetailKind.TREATY
    PlayerJourney.Place.MOTION -> DetailKind.MOTION; PlayerJourney.Place.CHAT -> DetailKind.CHAT; PlayerJourney.Place.STAFF_TASK -> DetailKind.STAFF_TASK; PlayerJourney.Place.OPERATION -> DetailKind.OPERATION
    PlayerJourney.Place.PERSON -> DetailKind.PERSON; PlayerJourney.Place.FLEET -> DetailKind.FLEET; PlayerJourney.Place.YARD -> DetailKind.YARD
    PlayerJourney.Place.CHAIN -> DetailKind.CHAIN; PlayerJourney.Place.SEQUENCE -> DetailKind.SEQUENCE }, id)

/** The step that leads the page. The cards of the matters take their heading and their explanation from it, so that nothing is said in two ways. */
internal val LocalStep = compositionLocalOf<PlayerJourney.Step?> { null }

/**
 * The centre: who am I, where am I, what is next. One step with one main button, at most three other possibilities, the day, four ways to go. Everything else has its place on
 * the page "Lagebild", in the command or under "Mehr" and is not repeated here.
 */
@Composable
internal fun Today(world: WorldState, wide: Boolean, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val journey = remember(world) { PlayerJourney.of(world) }; val now = journey.now
    CompositionLocalProvider(LocalPagePlace provides world.player.locationId.takeUnless { world.travelling(world.playerId) }) {
        val lead: LazyListScope.() -> Unit = {
            if (now.matter == Agenda.Matter.CAPTIVITY) item(key = "head") { PlayerLine(world, open) }
            item(key = "now") { CompositionLocalProvider(LocalStep provides now, LocalFocusTop provides { PlayerLine(world, open) }) { Column(Modifier.testTag("now")) { NowCard(world, now, model, open) } } }
        }
        val rest: LazyListScope.() -> Unit = {
            item(key = "change") { ChangeLine(world, model) }
            if (!wide) item(key = "ways") { Ways(world, open) }
            item(key = "news") { Morning(world, open) }
            if (world.service.guide.mode == GuideMode.OFFERED) item(key = "guide") { GuideOffer(model) }
            if (journey.also.isNotEmpty()) item(key = "also") { Also(world, journey, model, open) }
            // Before the first decision the day is empty and the clock has nothing to say.
            if (now.level != PlayerJourney.Level.ARRIVAL) item(key = "next") { DayStrip(world, now, model, open) }
            FirstSteps.next(world)?.let { aim -> item(key = "aim") { AimRow(world, aim, go, open) } }
        }
        val ways: LazyListScope.() -> Unit = {
            if (wide) item(key = "ways") { Ways(world, open) }
            item(key = "dossier") { DossierRow(world, open) }
            item(key = "overview") { OsRow("Lagebild", overviewLine(world, journey), Modifier.testTag("open_overview"), lead = { SignThumb(Glyphs.Layers) }) { open(Detail(DetailKind.OVERVIEW)) } }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            CampaignList(Modifier.weight(1.15f)) { lead(); rest() }
            VerticalDivider(thickness = 0.75.dp, color = Republic.Hairline)
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(0.85f).fillMaxHeight(), contentPadding = PaddingValues(Republic.Inset), verticalArrangement = Arrangement.spacedBy(Os.l)) { ways() }
        } else CampaignList { lead(); rest(); ways() }
    }
}

private fun overviewLine(world: WorldState, journey: PlayerJourney.Journey): String { val fleets = world.fleets.count { world.attended(it) }; val spots = FrontDesk.of(world).size
    return listOfNotNull(if (journey.more > 0) (if (journey.more == 1) "Noch eine Sache wartet" else "Noch ${journey.more} Sachen warten") else null, if (fleets > 0) "Verbände" else null, if (spots > 0) "$spots Brennpunkte" else null, "die letzten 24 Stunden").joinToString(", ").replaceFirstChar(Char::uppercase) }

/** Matters with choices of their own keep their card. Everything else needs a picture, a sentence and a button. */
@Composable
private fun NowCard(world: WorldState, step: PlayerJourney.Step, model: CampaignViewModel, open: (Detail) -> Unit) {
    val matter = step.matter; if (matter != null && matter != Agenda.Matter.COUNCIL) return MatterCard(world, matter, true, model, open)
    val offer = step.offer; val evening = offer?.leisure == Leisure.MEAL
    MatterPanel(true, step.place, step.kicker, step.title, if (step.level == PlayerJourney.Level.CRISIS) Republic.Red else if (step.level == PlayerJourney.Level.DECISION) Republic.Amber else Republic.Metal, Modifier.testTag("now_${step.key.substringBefore('.')}"),
        scene = if (step.key == PlayerJourney.ARRIVED) SceneArt.Arrival else if (evening) ordered("scene.evening-out", null) else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            step.person?.takeIf { it in world.peopleById }?.let { PersonPortrait(world, it, 56) }
            Text(step.why, Modifier.weight(1f).testTag("now_why"), style = MaterialTheme.typography.bodyLarge, color = Os.text)
        }
        step.cost?.let { Text(it, style = Os.note, color = Os.quiet) }
        // The button is made new for every step and every hour. Otherwise the protection against double taps would swallow the next one.
        key(step.key, world.hour) { PrimaryAction(step.button + (step.skip?.let { " · ${duration(it - world.hour)}" } ?: ""), {
            // Between drawing and touching something may have changed. Then nothing happens but a fresh look.
            val still = model.world.value?.let { PlayerJourney.holds(it, step) }
            when {
                still == null -> model.say("Die Lage hat sich geändert. Hier steht, was jetzt dran ist.")
                step.key == PlayerJourney.ARRIVED -> model.mark { FirstSteps.seen(it, PlayerJourney.ARRIVED) }
                still.skip != null -> model.skipTo(still.skip!!)
                still.offer != null -> model.submit(still.offer!!::order)
                still.way != null -> open(still.way!!.detail())
            }
        }, Modifier.fillMaxWidth().testTag("now_go"), if (step.skip != null) Glyphs.FastForward else null, !model.busy) }
        if (step.level == PlayerJourney.Level.DATE) world.servicePlan.open.minByOrNull { it.hour }?.takeIf { it.personId == step.person }?.let { DateActions(world, it, model) }
        if (step.level == PlayerJourney.Level.DATE) world.rendezvous.minByOrNull { it.hour }?.takeIf { it.personId == step.person }?.let { AppointmentActions(world, it, model) }
    }
}

/** What the last step has changed, in figures that were compared and not guessed. */
@Composable
private fun ChangeLine(world: WorldState, model: CampaignViewModel) {
    val lines = model.change?.takeIf { it.first == world.hour }?.second.orEmpty(); if (lines.isEmpty()) return
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(Modifier.fillMaxWidth().testTag("change_line").semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Os.l), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        lines.forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { Text(l.label, style = Os.note, color = Os.quiet); Text(l.value, style = Os.note, color = when (l.good) { true -> Os.good; false -> Os.warning; null -> Os.text }) } }
    }
}

/** The day that has ended, once in the morning. It can be put away and never blocks anything. */
@Composable
private fun Morning(world: WorldState, open: (Detail) -> Unit) {
    val day = remember(world) { if (FirstSteps.guided(world)) DayClose.of(world) else null } ?: return
    var away by rememberSaveable { mutableStateOf(0) }; if (away == day.day) return
    if (day.done.isEmpty() && day.open.isEmpty() && day.ahead.isEmpty()) return
    Column(Modifier.fillMaxWidth().plate().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp).testTag("morning")) {
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Tag ${day.day} ist vorbei", Modifier.weight(1f).semantics { heading() }, style = Os.title, color = Os.text)
            IconButton({ away = day.day }, Modifier.testTag("morning_close")) { Icon(Glyphs.Close, "Zusammenfassung schließen", Modifier.size(20.dp), tint = Os.quiet) } }
        @Composable fun part(title: String, lines: List<String>) { if (lines.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(end = 12.dp, top = 2.dp)) { Text(title, Modifier.width(72.dp), style = Os.note, color = Os.quiet); Column(Modifier.weight(1f)) { lines.forEach { Text(it, style = Os.body, color = Os.text) } } } }
        part("Geschafft", day.done.ifEmpty { listOf(if (day.open.any { it.startsWith("Auftrag") }) "Dienst für deinen Auftrag" else "Ein ruhiger Tag") }); part("Offen", day.open); part("Heute", day.ahead)
    }
}

/** Old campaigns are asked once. New ones have already chosen. */
@Composable
private fun GuideOffer(model: CampaignViewModel) = Column(Modifier.fillMaxWidth().plate().padding(horizontal = 16.dp, vertical = 12.dp).testTag("guide_offer"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
    Text("Wie möchtest du spielen?", style = Os.title, color = Os.text)
    Caption("Geführt bekommst du Tagesziele und kurze Hinweise. Frei bleibt alles wie bisher. Ändern kannst du es jederzeit unter Mehr.")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
        SecondaryAction("Geführt", { model.guide(GuideMode.ON) }, Modifier.weight(1f).testTag("guide_accept"), enabled = !model.busy)
        SecondaryAction("Frei", { model.guide(GuideMode.OFF) }, Modifier.weight(1f).testTag("guide_decline"), enabled = !model.busy)
    }
}

/** At most three other possibilities, each with its reason and its hour. A proposal opens where it stands, everything else on its own page. */
@Composable
private fun Also(world: WorldState, journey: PlayerJourney.Journey, model: CampaignViewModel, open: (Detail) -> Unit) {
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.testTag("day_offers").animateContentSize()) {
        OsSection("Außerdem möglich")
        journey.also.forEach { step ->
            val offer = step.offer
            if (offer != null) { val here = picked == step.key
                OsRow(step.title, listOfNotNull(step.cost, step.why).joinToString("\n"), Modifier.testTag("offer_${offer.kind?.name ?: "PRIVAT"}").semantics { selected = here; stateDescription = if (here) "Geöffnet" else "Vorschlag" }, state = if (here) "Schließen" else "Ansehen", lines = 4, tint = if (offer.kind == null) Republic.Rose else Os.action,
                    lead = { PersonPortrait(world, offer.person, 44) }) { picked = if (here) null else step.key }
                if (here) OfferPreview(world, offer, model)
            } else OsRow(step.title, step.why, Modifier.testTag("also_${step.key.substringBefore('.')}"), state = step.button, lines = 3, tint = if (step.level == PlayerJourney.Level.DECISION) Os.warning else Os.action,
                lead = { val who = step.person?.takeIf { it in world.peopleById }; if (who != null) PersonPortrait(world, who, 44) else SignThumb(if (step.level == PlayerJourney.Level.OFFER) Glyphs.Flag else Glyphs.WarningAmber) }) { step.way?.let { open(it.detail()) } }
        }
        val board = remember(world) { DayBoard.of(world) }; board.hint?.takeIf { journey.also.none { s -> s.offer != null } }?.let { Caption(it, Modifier.padding(vertical = Os.s).testTag("day_hint")) }
    }
}

/** What is fixed today and what came of the last thing done together. The clock stands here only if the main button does not already move it. */
@Composable
private fun DayStrip(world: WorldState, now: PlayerJourney.Step, model: CampaignViewModel, open: (Detail) -> Unit) = Column(Modifier.testTag("next_up")) {
    PlanPreview(world, model, open, count = 3, offers = false, clock = now.skip == null && now.level != PlayerJourney.Level.CRISIS)
}

/** The goal of the day in guided play. One line, and it leads to the place where it can be met. */
@Composable
private fun AimRow(world: WorldState, aim: FirstSteps.Aim, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val all = remember(world) { FirstSteps.today(world) }
    OsRow("Tagesziel: ${aim.title}", aim.text, Modifier.testTag("aim_${aim.name}"), value = if (FirstSteps.day(world) <= FirstSteps.DAYS) "${all.count { it.done }}/${all.size}" else null, tint = Os.good, lines = 3, lead = { SignThumb(Glyphs.Star) }) { when (aim) {
        FirstSteps.Aim.TALK -> open(Detail(DetailKind.CIRCLE)); FirstSteps.Aim.TRAIN -> open(Detail(DetailKind.PERSON, world.playerId, EntityId("tab.skills"))); FirstSteps.Aim.MAP -> go(Destination.GALAXY)
        FirstSteps.Aim.PRIVATE -> open(Detail(DetailKind.QUARTERS)); else -> open(Detail(DetailKind.GUIDE)) } }
}

/** Four ways to go. Whoever leads a unit gets to it at once, everybody else to their own skills. */
@Composable
private fun Ways(world: WorldState, open: (Detail) -> Unit) {
    val fleet = world.fleets.filter { world.attended(it) }.let { l -> l.firstOrNull { it.id == world.service.active?.fleet } ?: l.firstOrNull() }; val troops = world.groundFormations.firstOrNull { world.canCommandGround(world.playerId, it) && world.autonomous(it.organizationId) == null }
    Deeds(listOf(Deed("Personal", Glyphs.Handshake, "way_people") { open(Detail(DetailKind.CIRCLE)) },
        if (fleet != null) Deed("Dein Verband", Glyphs.Ship, "way_unit") { open(Detail(DetailKind.FLEET, fleet.id)) } else if (troops != null) Deed("Deine Truppe", Glyphs.Flag, "way_unit") { open(Detail(DetailKind.FORMATION, troops.id)) }
        else Deed("Training", Glyphs.TrendingUp, "way_unit") { open(Detail(DetailKind.PERSON, world.playerId, EntityId("tab.skills"))) },
        Deed("Privatleben", Glyphs.Home, "way_private") { open(Detail(DetailKind.QUARTERS)) }, Deed("Dienstplan", Glyphs.Calendar, "way_plan") { open(Detail(DetailKind.PLAN)) }))
}

/** The running assignment as a line: what, where and what is missing now. On the page of a unit only if this unit carries it out. */
@Composable
internal fun MissionRow(world: WorldState, open: (Detail) -> Unit, fleet: Fleet? = null) {
    val job = world.service.active?.takeIf { it.phase != DutyPhase.OFFER && (fleet == null || it.fleet == fleet.id) } ?: return
    OsRow(job.title, world.system(job.system).name + (if (job.steps.isNotEmpty() && !job.phase.terminal) " · Schritt ${job.done + 1} von ${job.steps.size}" else "") + "\n" + if (PlayerJourney.waits(world, job)) PlainWords.waiting(world, job) else PlainWords.now(world, job),
        Modifier.testTag("mission_row"), state = "Zum Auftrag", tint = Os.action, lines = 4, lead = { SignThumb(Glyphs.Flag) }) { open(Detail(DetailKind.MATTER, EntityId("DUTY"))) }
}

/** One matter with all its choices on a page of its own. Rows and messages lead here. */
@Composable
internal fun MatterFile(world: WorldState, name: String?, model: CampaignViewModel, open: (Detail) -> Unit) {
    val matter = Agenda.Matter.entries.find { it.name == name }; val there = remember(world) { Agenda.of(world) }
    val shown = when { matter == null -> null; matter in there -> matter; matter == Agenda.Matter.OFFER && Agenda.Matter.DUTY in there -> Agenda.Matter.DUTY; matter == Agenda.Matter.DUTY && Agenda.Matter.OFFER in there -> Agenda.Matter.OFFER; else -> null }
    if (shown == null) return Column(Modifier.testTag("matter_done"), verticalArrangement = Arrangement.spacedBy(Os.m)) { Text("Das ist erledigt", style = MaterialTheme.typography.headlineMedium, color = Os.text); Caption("Was jetzt dran ist, steht auf der Zentrale.") }
    val step = remember(world, shown) { val j = PlayerJourney.of(world); (listOf(j.now) + j.also).find { it.matter == shown } }
    CompositionLocalProvider(LocalStep provides step, LocalPagePlace provides world.player.locationId) { MatterCard(world, shown, true, model, open) }
}

/** Everything that used to stand on the first page: what else waits, the own units, the front, stories, messages and the last day. */
@Composable
internal fun OverviewFile(world: WorldState, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val first = remember(world) { PlayerJourney.of(world).now.matter }; val matters = remember(world) { Agenda.of(world).filter { it != first } }
    Column(Modifier.fillMaxWidth().testTag("overview"), verticalArrangement = Arrangement.spacedBy(Os.xl)) {
        CompositionLocalProvider(LocalPagePlace provides world.player.locationId.takeUnless { world.travelling(world.playerId) }) {
            matters.forEach { MatterCard(world, it, false, model, open) }
            OwnCommand(world, model, go, open)
            if (world.tales.isNotEmpty()) TaleList(world, open)
            if (world.affairs.isNotEmpty()) AffairList(world, open)
            FrontPanel(world, open)
            Requests(world, open)
            DailyBrief(world, model, go, open)
            DayPanel(world, open)
        }
    }
}

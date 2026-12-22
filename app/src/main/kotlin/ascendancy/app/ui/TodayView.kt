package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Today answers one question first: what is the next thing to do? [Agenda] decides, the leading matter gets the picture
 * and the only filled button. Everything else follows in quieter rows.
 */
@Composable
internal fun Today(world: WorldState, wide: Boolean, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val matters = remember(world) { Agenda.of(world) }
    CompositionLocalProvider(LocalPagePlace provides world.player.locationId.takeUnless { world.travelling(world.playerId) }) {
    val content: LazyListScope.() -> Unit = {
        matters.forEachIndexed { index, matter ->
            // The state of the own fleets follows below in any case. A second card saying the same would only push it down.
            if (index > 0 && matter == Agenda.Matter.SITUATION && world.fleets.any { world.canCommand(world.playerId, it) } && world.corridor.status != CorridorStatus.DISRUPTED) return@forEachIndexed
            item(key = "matter_$matter") { MatterCard(world, matter, index == 0, model, open) }
        }
        item(key = "next") { NextUp(world, model, open) }
        if (world.tales.isNotEmpty()) item(key = "tales") { TaleList(world, open) }
        if (world.affairs.isNotEmpty()) item(key = "affairs") { AffairList(world, open) }
        // Switched on it stands right below the leading matter. Only offered, it waits below the own command.
        val guided = world.service.guide.mode == GuideMode.ON
        if (guided) item(key = "guide") { GuideCard(world, model, go, open) }
        item(key = "own_command") { OwnCommand(world, model, go, open) }
        item(key = "front") { FrontPanel(world, open) }
        if (!guided) item(key = "guide") { GuideCard(world, model, go, open) }
    }
    val aside: LazyListScope.() -> Unit = {
        if (world.rendezvous.isNotEmpty()) item(key = "dates") { Appointments(world, model, open) }
        item { DailyBrief(world, model, go, open) }
        if (world.scheduledHoloMissions.isNotEmpty()) item(key = "planned_missions") { Column { ScheduledMissionRows(world, open) } }
        item(key = "day") { DayPanel(world, open) }
        item { Requests(world, open) }
        item { Condition(world.player) }
    }
    if (wide) Row(Modifier.fillMaxSize()) {
        CampaignList(Modifier.weight(1.15f)) {
            item { Column { PlayerHeader(world, open) } }
            content()
        }
        VerticalDivider(thickness = 0.75.dp, color = Republic.Hairline)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(0.85f).fillMaxHeight(), contentPadding = PaddingValues(Republic.Inset),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = aside)
    } else CampaignList {
        item { Column { PlayerHeader(world, open) } }
        content()
        aside()
    }
    }
}

/** Filled only for the leading matter, so that a page never shows two main buttons. */
@Composable
internal fun LeadAction(leads: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), icon: ImageVector? = null,
    enabled: Boolean = true, reason: String? = null) =
    if (leads) PrimaryAction(label, onClick, modifier, icon, enabled, reason) else SecondaryAction(label, onClick, modifier, icon, enabled, reason)

/** One matter. The leading one gets the picture of its place behind the title and the only filled button, the others stand on a quiet plate. */
@Composable
internal fun MatterPanel(leads: Boolean, place: EntityId?, eyebrow: String, title: String, tint: Color = Republic.Blue, modifier: Modifier = Modifier,
    scene: AssetId? = null, content: @Composable ColumnScope.() -> Unit) {
    val art = scene?.takeIf { leads && hasArtwork(it) } ?: place?.takeUnless { it == LocalPagePlace.current }?.let { AssetId(it.value) }?.takeIf { leads && hasArtwork(it) }
    Box(modifier.fillMaxWidth().plate(if (leads) Republic.Raised else Republic.Base, edge = if (leads) tint.copy(alpha = 0.55f) else Republic.Edge)) {
        if (art != null) Box(Modifier.fillMaxWidth().height(132.dp)) {
            Artwork(art, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Republic.Raised.copy(alpha = 0.25f), Republic.Raised.copy(alpha = 0.72f), Republic.Raised))))
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (art != null) 40.dp else 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Eyebrow(eyebrow, tint)
                Text(title, style = if (leads) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, color = Republic.Paper)
            }
            content()
        }
    }
}

@Composable
private fun MatterCard(world: WorldState, matter: Agenda.Matter, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) = when (matter) {
    Agenda.Matter.BATTLE -> world.tactical?.let { session ->
        MatterPanel(leads, session.systemId, "GEFECHT · ANGEHALTEN", "Gefecht über ${world.system(session.systemId).name}", Republic.Red) {
            Caption("Angehalten. Die Galaxis wartet, bis du es beendest.")
            LeadAction(leads, "Zum Gefecht über ${world.system(session.systemId).name}", { open(Detail(DetailKind.BATTLE, session.battleId)) }, icon = Glyphs.Crosshair)
        }
    } ?: Unit
    Agenda.Matter.GROUND -> Agenda.ground(world)?.let { op ->
        val place = world.system(op.systemId).name
        MatterPanel(leads, op.systemId, if (world.ground != null) "BODENGEFECHT · ANGEHALTEN" else "ANGRIFF AUF DEINE TRUPPEN", "${op.goal.label} · $place", Republic.Crimson, Modifier.testTag("ground_matter")) {
            Caption(if (world.ground != null) "Angehalten. Die Galaxis wartet, bis du es beendest." else "${op.phase.label}, nächste Phase in ${duration(op.nextPhaseHour - world.hour)}. Führe selbst, wenn du vor Ort bist, oder überlass es den Offizieren.")
            LeadAction(leads, if (world.ground != null) "Zum Gefecht auf $place" else "Lage ansehen", { open(Detail(DetailKind.GROUND_OP, op.id)) }, icon = Glyphs.Flag)
        }
    } ?: Unit
    Agenda.Matter.CAPTIVITY -> CaptivePanel(world, model)
    Agenda.Matter.JOURNEY -> world.journeys.find { it.personId == world.playerId }?.let { journey ->
        MatterPanel(leads, journey.legs.last(), "UNTERWEGS", "Nach ${world.system(journey.legs.last()).name}", Republic.Mint) {
            RepublicProgressBar((world.hour - journey.departureHour).toFloat() / (journey.arrivalHour - journey.departureHour).coerceAtLeast(1), color = Republic.Mint)
            val left = (journey.arrivalHour - world.hour).coerceIn(1, 100).toInt()
            QuietAction("Umkehren", RouteDesk.check(world, null) == null && !model.busy, Modifier.testTag("journey_turn")) { model.submit { id, actor -> RouteOrder.TurnBack(id, actor) } }
            key(world.hour) { LeadAction(leads, "Weiterreisen · $left h", { model.nextDuty(left) }, Modifier.fillMaxWidth().testTag("journey_time"), enabled = !model.busy) }
        }
    } ?: Unit
    Agenda.Matter.ENCOUNTER -> EncounterDesk.open(world)?.let { encounter ->
        val place = world.systemsById[encounter.systemId]?.name.orEmpty()
        MatterPanel(leads, encounter.systemId, "BEGEGNUNG · ${place.uppercase()}", "Ein Moment für dich", Republic.Mint, Modifier.testTag("encounter")) {
            Text(EncounterDesk.opening(world, encounter), style = MaterialTheme.typography.bodyLarge, color = Republic.Paper)
            MeetingAnswer.entries.forEach { answer ->
                LeadAction(leads && answer == MeetingAnswer.OPEN, answer.label, { model.submit { id, actor -> SocietyOrder.Meet(id, actor, encounter.id, answer) } },
                    Modifier.fillMaxWidth().testTag("meet_${answer.name}"), enabled = !model.busy)
            }
        }
    } ?: Unit
    Agenda.Matter.AFFAIR -> AffairCard(world, leads, open)
    Agenda.Matter.TALE -> TaleCard(world, leads, open)
    Agenda.Matter.COUNCIL -> CouncilCard(world, leads, open)
    Agenda.Matter.COMMISSION -> CommissionBoard.offer(world)?.let { offer ->
        MatterPanel(leads, null, "ANGEBOT · MILITÄRISCHES MANDAT", offer.post.name, Republic.Amber, Modifier.testTag("commission")) {
            Caption("${world.peopleById[offer.issuer]?.name.orEmpty()} bietet dir den Dienst als ${offer.rank.name} an. Dein Rang im Orden bleibt bestehen. Du kannst ablehnen oder das Amt später niederlegen.")
            LeadAction(leads, "Mandat annehmen", { model.submit { id, actor -> SocietyOrder.Commission(id, actor, offer.post.id, true) } },
                Modifier.fillMaxWidth().testTag("commission_accept"), enabled = !model.busy)
            SecondaryAction("Im Orden bleiben", { model.submit { id, actor -> SocietyOrder.Commission(id, actor, offer.post.id, false) } },
                Modifier.fillMaxWidth(), enabled = !model.busy)
        }
    } ?: Unit
    Agenda.Matter.FIRST_DAY -> FirstDayCard(world, leads, model, open)
    Agenda.Matter.DUTY -> DutyDesk.current(world)?.let { DutyCard(world, it, leads, model, open) } ?: Unit
    Agenda.Matter.OFFER -> Offers(world, leads, model, open)
    Agenda.Matter.SITUATION -> Situation(world, leads, model, open)
}

/** One offer in full, the others as lines. Choosing only turns the page, accepting is the decision. */
@Composable
private fun Offers(world: WorldState, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val offers = remember(world) { DutyDesk.offers(world) }
    var picked by rememberSaveable(world.service.serial) { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable(world.service.serial) { mutableStateOf(false) }
    val shown = offers.find { it.kind.name == picked } ?: offers.firstOrNull() ?: return
    Column(verticalArrangement = Arrangement.spacedBy(Os.s)) {
        key(shown.kind) { DutyCard(world, shown, leads, model, open, offers.size, choosing) { choosing = !choosing } }
        if (choosing) Column {
            offers.filter { it.kind != shown.kind }.forEach { offer ->
                OsRow(offer.title, offerLine(world, offer), Modifier.testTag("offer_${offer.kind.name}"), state = "Ansehen", tint = Os.action) { picked = offer.kind.name; choosing = false } }
        }
    }
}

/** Who, in which offices, where and in what state. Every office keeps its own rank. */
@Composable
private fun PlayerHeader(world: WorldState, open: (Detail) -> Unit) {
    val player = world.player
    val membership = world.primaryMembership(player.id)
    val org = membership?.let { world.organizationsById[it.organizationId] }
    val posts = world.activePositionsOf(player.id)
    val post = posts.firstOrNull { it.organizationId == org?.id }
    val office = post?.name ?: player.duty
    val rank = world.primaryRank(player.id)?.name?.takeUnless { office.startsWith(it, ignoreCase = true) }
    val unit = org?.name?.takeUnless { office.contains(it, ignoreCase = true) }
    val place = if (world.travelling(player.id)) null else player.locationId
    Stage(
        if (world.travelling(player.id)) "Auf Reisen" else listOfNotNull(world.system(player.locationId).name, player.aboard?.let { "an Bord · ${world.fleetsById[it]?.name}" }).joinToString(" · "),
        player.name, Modifier.bleed(top = 16.dp).clickable(role = Role.Button, onClickLabel = "Eigene Akte öffnen") { open(Detail(DetailKind.PERSON, player.id)) }.testTag("today_stage"),
        listOfNotNull(rank, office, unit).distinct().joinToString(" · "), height = 196.dp,
        lead = { PersonPortrait(world, player.id, 60) }, media = { PlaceBackdrop(world.placeArt(place), allegianceColor(world.allegianceOf(player))) },
    ) {
        // A second office is shown with its own rank, never merged into the first.
        posts.filter { it.id != post?.id && post != null }.forEach { second ->
            val other = world.membershipsByPerson[player.id].orEmpty().find { it.organizationId == second.organizationId }?.let { world.ranksById[it.rankId] }
            Text(listOfNotNull(other?.name?.takeUnless { second.name.startsWith(it, true) }, second.name).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = trackAccent(other?.track))
        }
        if (world.fleets.any { world.canCommand(player.id, it) }) Box(Modifier.padding(top = 4.dp)) { when {
            world.tactical != null || world.fleets.any { world.attended(it) && world.activeBattleForFleet(it.id) != null } -> StatusText("Im Gefecht", Republic.Red)
            world.corridor.status == CorridorStatus.DISRUPTED -> StatusText("Versorgung nach Vulpter unterbrochen", Republic.Amber)
            else -> StatusText("Bereit für den Einsatz", Republic.Mint)
        } }
    }
}

/** State of the player's own area when nothing more pressing is waiting, with the actions that always make sense. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Situation(world: WorldState, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val player = world.player
    val corridor = world.corridor
    val fleets = world.fleets.filter { world.attended(it) }
    val yards = world.shipyards.any { world.canCommission(player.id, it) }
    val staff = fleets.isEmpty() && !yards
    val crisis = !staff && corridor.status == CorridorStatus.DISRUPTED
    val flagship = fleets.firstOrNull()
    val place = when {
        crisis -> corridor.systemId
        staff -> player.locationId
        else -> flagship?.systemId ?: player.locationId
    }
    MatterPanel(leads, place,
        when { crisis -> "KRISE · VULPTER"; staff -> player.originTrack?.let { "Laufbahn · $it" } ?: "Persönliche Laufbahn"; else -> "LAGE" },
        when { crisis -> "Versorgung unterbrochen"; staff -> player.duty.ifBlank { "Dienstposten und Aufstieg" }
            corridor.status == CorridorStatus.SECURED -> "Korridor gesichert"; else -> flagship?.name ?: "Deine Werften" },
        if (crisis) Republic.Amber else if (corridor.status == CorridorStatus.SECURED && !staff) Republic.Mint else Republic.Blue) {
        Caption(when {
            crisis -> "Separatistische Störsignale blockieren Vulpter. Ein Verband vor Ort sichert den Transit."
            player.originTrack == "Zivilleben" -> "Deine Schicht, deine Leute und die Reisen dazwischen. Ob du mehr willst, entscheidest du."
            player.originTrack == "Klonsoldat" -> "Dienst im Trupp, ohne eigenes Kommando. Eine Beförderung ist möglich, aber nie Pflicht."
            staff && player.originTrack == OriginTrack.JEDI.label -> "Übe Disziplin und Diplomatie und erfülle die Voraussetzungen für den Ritterrang."
            staff && player.isClone -> "Entwickle Taktik, Führung und Kampferfahrung und qualifiziere dich für höhere Posten."
            staff -> "Baue Fähigkeiten aus, pflege Kontakte und bewirb dich auf offene Stellen deiner Organisation."
            corridor.status == CorridorStatus.SECURED -> "Der Transit nach Vulpter ist wieder offen."
            else -> "${fleets.size} ${if (fleets.size == 1) "Verband" else "Verbände"} unter deinem Kommando. Die zivile Route durch Vulpter steht unter Beobachtung."
        })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (staff) {
                val skill = if (player.originTrack == OriginTrack.JEDI.label) Skill.DISCIPLINE else if (player.isClone) Skill.TACTICS else Skill.LEADERSHIP
                val resting = player.lastTrainingHour?.let { world.hour - it < 24 } == true
                key(resting) {
                    LeadAction(leads, if (resting) "Personalakte öffnen" else "${skill.label} trainieren", {
                        if (resting) open(Detail(DetailKind.PERSON, player.id)) else model.submit { id, actor -> SocietyOrder.Train(id, actor, skill) }
                    }, Modifier, Glyphs.TrendingUp)
                }
                SecondaryAction("Offene Stellen", { open(Detail(DetailKind.ORGANIZATIONS)) }, icon = Glyphs.AccountTree)
            } else {
                val fleet = flagship?.takeIf { !crisis && corridor.status == CorridorStatus.WATCH }
                LeadAction(leads, if (fleet != null) "Einsatzverband öffnen" else "Vulpter öffnen",
                    { open(fleet?.let { Detail(DetailKind.FLEET, it.id) } ?: Detail(DetailKind.SYSTEM, corridor.systemId)) }, Modifier, Glyphs.Hub)
                if (crisis && flagship != null && flagship.voyage == null)
                    SecondaryAction("Kurs setzen", { open(Detail(DetailKind.COURSE, flagship.id, target = corridor.systemId)) }, icon = Glyphs.AltRoute)
            }
        }
        val service = world.service
        if (DutyDesk.current(world) == null) {
            if (service.available > world.hour) SecondaryAction("Bis zum nächsten Dienstangebot", { model.nextDuty((service.available - world.hour).toInt().coerceIn(1, 100)) },
                Modifier.fillMaxWidth(), enabled = !model.busy)
            else Caption("Kein aktiver Dienstposten. Offene Stellen findest du unter Organisationen.")
            Promotions(world, model)
            var shown by rememberSaveable { mutableStateOf(false) }
            QuietAction(if (shown) "Dienstjournal schließen" else "Dienstjournal · ${service.successes} Erfolge", modifier = Modifier.testTag("service_record")) { shown = !shown }
            if (shown) Journal(world, null)
        }
    }
}

/** Fleets and fights the player answers for. The complete overview is one touch further. */
@Composable
private fun OwnCommand(world: WorldState, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val fleets = world.fleets.filter { world.attended(it) }
    val troops = world.groundFormations.filter { world.canCommandGround(world.playerId, it) && world.autonomous(it.organizationId) == null }
    val battles = world.battles.filter { b -> fleets.any { world.activeBattleForFleet(it.id)?.id == b.id } && b.id != world.tactical?.battleId }
    val landings = world.groundOperations.filter { op -> troops.any { it.id in op.attackerFormationIds || it.id in op.defenderFormationIds } }
    val yards = world.shipyards.filter { world.canCommission(world.playerId, it) && world.autonomous(it.organizationId) == null }
    if (fleets.isEmpty() && landings.isEmpty() && yards.isEmpty()) return TimeJump(world, model)
    Column {
        OsSection("Unter deinem Kommando", action = "Kommando") { go(Destination.MANAGE) }
        TimeJump(world, model)
        ServiceAccount(world, open)
        battles.forEach { battle ->
            OsRow("Raumgefecht über ${world.system(battle.systemId).name}", "${battle.phase.label} · nächste Phase in ${duration(battle.nextPhaseHour - world.hour)}", state = "Entscheiden", tint = Os.danger,
                lead = { Icon(Glyphs.Crosshair, null, Modifier.size(22.dp), tint = Os.danger) }) { open(Detail(DetailKind.BATTLE, battle.id)) }
        }
        landings.forEach { op ->
            OsRow("Bodenoperation auf ${world.system(op.systemId).name}", "${op.phase.label} · nächste Phase in ${duration(op.nextPhaseHour - world.hour)}", state = "Läuft", tint = Os.warning,
                lead = { Icon(Glyphs.Flag, null, Modifier.size(22.dp), tint = Os.warning) }) { open(Detail(DetailKind.GROUND_OP, op.id)) }
        }
        world.staffTasks.filter { it.open }.forEach { StaffTaskRow(world, it, open) }
        world.jointOperations.filter { it.open && it.commanderId == world.playerId }.forEach { OperationRow(world, it, open) }
        world.custody.count { it.open && it.personId != world.playerId && it.factionId == world.player.factionId && CustodyDesk.answers(world, world.playerId, it) }.let { n ->
            if (n > 0) OsRow("Vermisste und Gefangene", if (n == 1) "Ein offener Fall" else "$n offene Fälle", Modifier.testTag("today_custody"), state = "Ansehen", tint = Os.warning,
                lead = { Icon(Glyphs.Badge, null, Modifier.size(22.dp), tint = Os.warning) }) { open(Detail(DetailKind.CUSTODY)) }
        }
        world.custody.firstOrNull { it.open && it.personId != null && it.keeperId == world.playerId }?.let { held ->
            OsRow(held.name, "In deinem Gewahrsam · ${world.system(held.systemId).name}", Modifier.testTag("today_held"), state = if (held.dueHour != null) held.status.label else "Zuständig", tint = Os.warning, lead = { PersonPortrait(world, held.personId!!, 44) }) { open(Detail(DetailKind.CUSTODY)) }
        }
        fleets.take(3).forEachIndexed { index, fleet -> if (index == 0) FleetBanner(world, fleet, Modifier.padding(top = Os.s, bottom = Os.xs)) { open(it) } else FleetRow(world, fleet, open) }
        if (fleets.size > 3) Caption("${fleets.size - 3} weitere Verbände im Kommando.")
        yards.take(2).forEach { yard -> YardRow(world, yard, open) }
        troops.firstOrNull()?.let { unit ->
            val training = world.trainingOrders.count { it.targetFormationId == unit.id }
            OsRow(unit.name, "${number(troops.sumOf { it.manpower.toLong() })} Soldaten${if (troops.size > 1) " in ${troops.size} Verbänden" else ""}" + if (training > 0) " · $training in Ausbildung" else "",
                Modifier.testTag("today_troops"), value = "${unit.readiness} %", state = "bereit", tint = Os.condition(unit.readiness),
                lead = { Icon(Glyphs.Flag, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.FORMATION, unit.id)) }
        }
    }
}

/** Decisions other people are waiting for. */
@Composable
private fun Requests(world: WorldState, open: (Detail) -> Unit) {
    val requests = world.applications.filter { app ->
        val post = world.positionsById[app.positionId] ?: return@filter false
        app.personId == world.playerId || world.hasAuthority(world.playerId, post.organizationId, Permission.APPOINT)
    }
    val wish = world.wish?.let { it to world.peopleById[it.personId] }
    val ready = wish != null && ServicePosts.command(world, world.playerId) != null
    if (requests.isEmpty() && !ready) return
    Column {
        RepublicSectionHeader("Entscheidungen")
        if (wish != null && ready) wish.second?.let { person ->
            FileLink("${person.name} · ${wish.first.posting.label}",
                if (wish.first.orderedBy != null) "Angeordnet. Der Posten wird nach der Ankunft übernommen." else "Wunsch aus der Vorgeschichte. Du führst jetzt einen Verband und kannst ihn erfüllen.",
                Glyphs.Badge, Modifier.testTag("posting_wish"), Republic.Mint) { open(Detail(DetailKind.PERSON, person.id)) }
        }
        requests.take(3).forEach { app ->
            val post = world.positionsById.getValue(app.positionId)
            FileLink(post.name, if (app.personId == world.playerId) "Deine Bewerbung läuft" else "Bewerbung von ${world.peopleById[app.personId]?.name.orEmpty()}",
                Glyphs.Badge, Republic.Amber) { open(Detail(DetailKind.POSITION, post.id)) }
        }
    }
}

/** What has really changed in the last day, with the reason the chronicle gives. A quiet day is called quiet. */
@Composable
private fun DayPanel(world: WorldState, open: (Detail) -> Unit) {
    val entries = remember(world) { DayReview.of(world) }
    Column(Modifier.testTag("day_review")) {
        OsSection("Die letzten 24 Stunden", action = "Chronik") { open(Detail(DetailKind.CHRONICLE)) }
        if (entries.isEmpty()) Text("Ein ruhiger Tag. In deinem Umfeld hat sich nichts Wichtiges verändert.", Modifier.padding(vertical = Os.s), style = Os.body, color = Os.quiet)
        entries.forEachIndexed { index, entry ->
            TimelineEntryRow(timestamp(entry.event.hour), entry.near.label, eventKindColor(entry.event.kind), entry.event.effect,
                entry.event.cause.takeIf { it.isNotBlank() && it != entry.event.effect }, index == entries.lastIndex, onClick = { open(Detail(DetailKind.EVENT, entry.event.id)) })
        }
    }
}

@Composable
private fun Condition(person: Person) = Column {
    fun tint(value: Int) = if (value >= 75) Republic.Mint else if (value >= 45) Republic.Amber else Republic.Red
    KeyFigures(listOf(
        Triple("Gesundheit", "${person.condition.health} %", tint(person.condition.health)),
        Triple("Moral", "${person.condition.morale} %", tint(person.condition.morale)),
        Triple("Stress", "${person.condition.stress} %", tint(100 - person.condition.stress)),
    ))
}

/** The current assignment. What has to be decided stands first, service rules and records are folded away below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DutyCard(world: WorldState, job: Duty, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit, choices: Int = 1, choosing: Boolean = false, choose: () -> Unit = {}) {
    val full = Modifier.fillMaxWidth()
    fun act(action: DutyAction) = model.submit { id, actor -> SocietyOrder.Service(id, actor, job.serial, action, job.kind.takeIf { action == DutyAction.ACCEPT }) }
    val military = job.fleet != null && job.steps.isNotEmpty()
    val offerArt = job.system.takeUnless {
        job.phase == DutyPhase.OFFER && it == world.player.locationId && !world.travelling(world.playerId)
    }
    MatterPanel(leads, offerArt, if (job.phase == DutyPhase.OFFER) (if (job.required) "DIENSTBEFEHL" else "DIENSTANGEBOT") else "AKTUELLER AUFTRAG · ${job.phase.label}",
        job.title, if (job.required) Republic.Amber else Republic.Blue) {
        val running = job.phase != DutyPhase.OFFER && !job.phase.terminal
        Text(world.system(job.system).name + " · " + (world.organizationsById[job.organization]?.name ?: "") +
            if (military) "" else " · ${job.skill.label} ${world.player.skills[job.skill]} von ${DutyDesk.difficulty(world, job)}", style = Os.note, color = Os.quiet)
        if (job.steps.isNotEmpty() && !job.phase.terminal) {
            if (running) Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                job.steps.indices.forEach { i -> Box(Modifier.weight(1f).height(3.dp).background(if (i < job.done) Os.good else if (i == job.done) Os.action else Os.line)) }
            }
            Text(if (running) "Schritt ${job.done + 1} von ${job.steps.size}: ${job.step?.title}" else "${job.steps.size} Schritte, zuerst: ${job.steps.first().title}", Modifier.testTag("duty_next"), style = Os.body, color = Os.text)
        }
        if (job.unit != null && running) Caption("Schutzdienst kostet 5 Versorgung. Bereitschaft beeinflusst die Prüfung.")
        if (job.steps.isNotEmpty()) DutyChainView(world, job, model, open, leads) { act(it) }
        if (job.steps.isEmpty() || job.phase.terminal || job.phase == DutyPhase.OFFER) when (job.phase) {
            DutyPhase.OFFER -> LeadAction(leads, "Annehmen", { act(DutyAction.ACCEPT) }, full.testTag("duty_accept"), enabled = !model.busy)
            DutyPhase.ASSIGNED -> {
                Caption("Noch ${(job.deadline ?: world.hour) - world.hour} h · ${if (job.fleet != null) "zzgl. Flugzeit" else "inkl. Auswertung"}")
                val direct = when (job.kind) {
                    DutyKind.TRAINING -> "Prüfung antreten"
                    DutyKind.MEDIATION -> "Direkt vermitteln"
                    DutyKind.AUDIT -> "Stichprobe prüfen"
                    DutyKind.REUNION -> "Direkt antworten"
                    DutyKind.PATROL -> "Patrouille starten"
                    else -> "Auftrag ausführen"
                }
                LeadAction(leads, "Mit Vorbereitung · ${DutyDesk.hours(job, true)} h (+22)", { act(DutyAction.CAREFUL) }, full.testTag("duty_careful"), enabled = !model.busy)
                SecondaryAction("$direct · ${DutyDesk.hours(job, false)} h", { act(DutyAction.DIRECT) }, full, enabled = !model.busy)
                if (DutyDesk.canLeadTeam(world, job)) SecondaryAction("Team anleiten · ${DutyDesk.hours(job, DutyAction.TEACH)} h (+14)", { act(DutyAction.TEACH) }, full, enabled = !model.busy)
                else if (world.service.instructor) Caption("Team anleiten: Vor Ort ist gerade niemand aus deiner Organisation.")
            }
            DutyPhase.WORK, DutyPhase.WAIT -> {
                val left = ((job.ready ?: world.hour) - world.hour).coerceIn(1, 100).toInt()
                key(world.hour) { LeadAction(leads, "Vorspulen · bis zu $left h", { model.nextDuty(left) }, full.testTag("duty_time"), enabled = !model.busy) }
            }
            else -> LeadAction(leads, "Bericht abgeben", { act(DutyAction.FILE) }, full.testTag("duty_file"), enabled = !model.busy)
        }
        Promotions(world, model)
        // Everything that explains the assignment. It opens here, so that nobody has to leave the page for it.
        var briefing by rememberSaveable(job.serial) { mutableStateOf(false) }
        // With large letters the third word moves to the next line as a whole.
        FlowRow(Modifier.fillMaxWidth()) {
            QuietAction(if (briefing) "Briefing schließen" else "Briefing", modifier = Modifier.testTag("duty_briefing")) { briefing = !briefing }
            if (job.phase == DutyPhase.OFFER && choices > 1) QuietAction(if (choosing) "Auswahl schließen" else "Auswahl ($choices)", modifier = Modifier.testTag("duty_choices"), onClick = choose)
            if (job.phase == DutyPhase.OFFER) QuietAction(if (choices > 1) (if (job.required) "Verweigern" else "Ablehnen") else if (job.required) "Verweigern · −2 Ruf, 24 h Pause" else "Ablehnen · 24 h Pause", !model.busy) { act(DutyAction.DECLINE) }
            else if (!job.phase.terminal) QuietAction(if (job.required) "Abbrechen · −2 Ruf" else "Abbrechen · −1 Ruf", !model.busy) { act(DutyAction.ABORT) }
        }
        if (briefing) Column(Modifier.testTag("duty_details"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            job.steps.forEachIndexed { index, step ->
                val done = index < job.done
                Text((if (done) "✓ " else "${index + 1} · ") + step.title, style = Os.body, color = if (done) Os.good else if (index == job.done && running) Os.text else Os.quiet)
            }
            OutlookLines(world, job)
            FactLine(if (job.required) "Dienstbefehl" else "Freiwillig", if (job.steps.isEmpty()) "120 h ab Annahme" else "Frist nach Reiseweg")
            if (job.phase == DutyPhase.OFFER) FactLine("Ablehnen", if (job.required) "−2 Ruf, 24 h Pause" else "24 h Pause, keine Folgen")
            FactLine("Erfolg", "+${if (job.steps.isEmpty() || job.kind == DutyKind.SHIFT) 3 else 4} Ruf")
            FactLine("Teilerfolg, Scheitern", "+1, −2 Ruf")
            FactLine("Dienstjournal", "${world.service.successes} Erfolge")
            Journal(world, job)
            job.fleet?.let { id -> FileLink(world.fleetsById[id]?.name ?: "Verband", "Beteiligter Verband", Glyphs.Hub) { open(Detail(DetailKind.FLEET, id)) } }
            (job.unit?.let { world.formationsById[it] } ?: world.groundFormations.find { it.commanderId == world.playerId && world.canCommandGround(world.playerId, it) })?.let { team ->
                FileLink(team.name, "Bodentruppen · Bereitschaft ${team.readiness} %", Glyphs.Flag) { open(Detail(DetailKind.FORMATION, team.id)) } }
            world.peopleById[job.issuer]?.let { issuer -> FileLink(issuer.name, "Auftraggeber · ${issuer.duty}", Glyphs.Badge) { open(Detail(DetailKind.PERSON, issuer.id)) } }
        }
    }
}

/** Side actions share lines instead of filling the page, aligned with the text above and still 48 dp high. */
@Composable
internal fun QuietAction(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 48.dp), enabled, contentPadding = PaddingValues(end = 18.dp), colors = quietColors()) { Text(label) }

/** A promotion that can be requested now is always visible. Everything else is on the own file. */
@Composable
private fun Promotions(world: WorldState, model: CampaignViewModel) = remember(world) { ServiceReview.all(world) }.filter { it.reason == null }.forEach { review ->
    SecondaryAction("Beförderung beantragen · ${review.rank.name}", { model.submit { id, actor -> SocietyOrder.Review(id, actor, review.position.id) } },
        Modifier.fillMaxWidth(), Glyphs.TrendingUp, !model.busy)
}

@Composable
private fun Journal(world: WorldState, job: Duty?) {
    val service = world.service
    Caption(when {
        job?.kind == DutyKind.SHIFT -> "Persönlicher Dienst ohne Aufstiegszwang"
        service.instructor -> "Ausbilderqualifikation · Team anleiten, wenn Kollegen vor Ort sind"
        service.qualified -> "Fachprüfung bestanden (+5) · Ausbilder ab 8 Erfolgen und Rücksprache"
        else -> "Fachprüfung · ${service.passed.size}/3 verschiedene Aufgaben erfolgreich"
    })
    if (service.last.isNotBlank()) Caption(service.last)
    remember(world) { ServiceReview.all(world) }.filter { it.reason != null }.forEach { Caption("${it.rank.name} · ${it.position.name}: ${it.reason}") }
}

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
    val content: LazyListScope.() -> Unit = {
        matters.forEachIndexed { index, matter ->
            item(key = "matter_$matter") {
                if (index == 1) Eyebrow("AUSSERDEM", Republic.Muted, Modifier.padding(bottom = 8.dp, top = 4.dp))
                MatterCard(world, matter, index == 0, model, open)
            }
        }
        item { OwnCommand(world, go, open) }
    }
    val aside: LazyListScope.() -> Unit = {
        item { Requests(world, open) }
        item { Condition(world.player) }
        item { LatestNews(world, model, go, open) }
    }
    if (wide) Row(Modifier.fillMaxSize()) {
        CampaignList(Modifier.weight(1.15f)) {
            item { PlayerHeader(world, open) }
            content()
        }
        VerticalDivider(thickness = 0.75.dp, color = Republic.Hairline)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(0.85f).fillMaxHeight(), contentPadding = PaddingValues(Republic.Inset),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = aside)
    } else CampaignList {
        item { PlayerHeader(world, open) }
        content()
        aside()
    }
}

/** Filled only for the leading matter, so that a page never shows two main buttons. */
@Composable
internal fun LeadAction(leads: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), icon: ImageVector? = null,
    enabled: Boolean = true, reason: String? = null) =
    if (leads) PrimaryAction(label, onClick, modifier, icon, enabled, reason) else SecondaryAction(label, onClick, modifier, icon, enabled, reason)

/** The leading matter stands on a picture of its place. Others are plain panels. */
@Composable
private fun MatterPanel(leads: Boolean, place: EntityId?, eyebrow: String, title: String, tint: Color = Republic.Blue, modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit) {
    val art = place?.let { AssetId(it.value) }?.takeIf { leads && hasArtwork(it) }
    Box(modifier.fillMaxWidth().clip(Republic.Corner).background(Republic.Base)) {
        if (art != null) {
            Artwork(art, Modifier.matchParentSize(), alignment = Alignment.TopEnd)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Republic.Oled.copy(alpha = 0.10f), 0.22f to Republic.Oled.copy(alpha = 0.82f), 0.5f to Republic.Base)))
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = if (art != null) 64.dp else 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
    Agenda.Matter.JOURNEY -> world.journeys.find { it.personId == world.playerId }?.let { journey ->
        MatterPanel(leads, journey.legs.last(), "UNTERWEGS", "Nach ${world.system(journey.legs.last()).name}", Republic.Mint) {
            RepublicProgressBar((world.hour - journey.departureHour).toFloat() / (journey.arrivalHour - journey.departureHour).coerceAtLeast(1), color = Republic.Mint)
            val left = (journey.arrivalHour - world.hour).coerceIn(1, 100).toInt()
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
    Agenda.Matter.COMMISSION -> CommissionBoard.offer(world)?.let { offer ->
        MatterPanel(leads, null, "ANGEBOT · MILITÄRISCHES MANDAT", offer.post.name, Republic.Amber, Modifier.testTag("commission")) {
            Caption("${world.peopleById[offer.issuer]?.name.orEmpty()} bietet dir den Dienst als ${offer.rank.name} an. Dein Rang im Orden bleibt bestehen. Du kannst ablehnen oder das Amt später niederlegen.")
            LeadAction(leads, "Mandat annehmen", { model.submit { id, actor -> SocietyOrder.Commission(id, actor, offer.post.id, true) } },
                Modifier.fillMaxWidth().testTag("commission_accept"), enabled = !model.busy)
            SecondaryAction("Im Orden bleiben", { model.submit { id, actor -> SocietyOrder.Commission(id, actor, offer.post.id, false) } },
                Modifier.fillMaxWidth(), enabled = !model.busy)
        }
    } ?: Unit
    Agenda.Matter.DUTY, Agenda.Matter.OFFER -> DutyDesk.current(world)?.let { DutyCard(world, it, leads, model, open) } ?: Unit
    Agenda.Matter.SITUATION -> Situation(world, leads, model, open)
}

@Composable
private fun PlayerHeader(world: WorldState, open: (Detail) -> Unit) {
    val player = world.player
    val membership = world.primaryMembership(player.id)
    val org = membership?.let { world.organizationsById[it.organizationId] }
    val posts = world.activePositionsOf(player.id)
    val post = posts.firstOrNull { it.organizationId == org?.id }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Eigene Akte öffnen") { open(Detail(DetailKind.PERSON, player.id)) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonPortrait(world, player.id, 56)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(player.name, style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
            val office = post?.name ?: player.duty
            val rank = world.primaryRank(player.id)?.name?.takeUnless { office.startsWith(it, ignoreCase = true) }
            val unit = org?.name?.takeUnless { office.contains(it, ignoreCase = true) }
            Text(listOfNotNull(rank, office, unit).distinct().joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
            // A second office is shown with its own rank, never merged into the first.
            posts.filter { it.id != post?.id && post != null }.forEach { second ->
                val other = world.membershipsByPerson[player.id].orEmpty().find { it.organizationId == second.organizationId }?.let { world.ranksById[it.rankId] }
                Text(listOfNotNull(other?.name?.takeUnless { second.name.startsWith(it, true) }, second.name).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = trackAccent(other?.track))
            }
            Text(if (world.travelling(player.id)) "Auf Reisen" else listOfNotNull(world.system(player.locationId).name,
                player.aboard?.let { "an Bord · ${world.fleetsById[it]?.name}" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Republic.Subtle)
            if (world.fleets.any { world.canCommand(player.id, it) }) when {
                world.tactical != null || world.fleets.any { world.canCommand(player.id, it) && world.activeBattleForFleet(it.id) != null } -> StatusText("Im Gefecht", Republic.Red)
                world.corridor.status == CorridorStatus.DISRUPTED -> StatusText("Versorgung nach Vulpter unterbrochen", Republic.Amber)
                else -> StatusText("Bereit für den Einsatz", Republic.Mint)
            }
        }
        FactionEmblem(world.allegianceOf(player), size = 24, showMedallion = false)
        RowArrow()
    }
}

/** State of the player's own area when nothing more pressing is waiting, with the actions that always make sense. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Situation(world: WorldState, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val player = world.player
    val corridor = world.corridor
    val fleets = world.fleets.filter { world.canCommand(player.id, it) }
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
            ServiceRecord(world, model)
        }
    }
}

/** Fleets and fights the player answers for. The complete overview is one touch further. */
@Composable
private fun OwnCommand(world: WorldState, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val fleets = world.fleets.filter { world.canCommand(world.playerId, it) }
    val troops = world.groundFormations.filter { world.canCommandGround(world.playerId, it) }
    val battles = world.battles.filter { b -> fleets.any { world.activeBattleForFleet(it.id)?.id == b.id } && b.id != world.tactical?.battleId }
    val landings = world.groundOperations.filter { op -> troops.any { it.id in op.attackerFormationIds || it.id in op.defenderFormationIds } }
    if (fleets.isEmpty() && landings.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RepublicSectionHeader("Unter deinem Kommando", trailing = { TextButton({ go(Destination.MANAGE) }) { Text("Kommando") } })
        battles.forEach { battle ->
            FileLink("Raumgefecht · ${world.system(battle.systemId).name}", "${battle.phase.label} · Nächste Phase ${duration(battle.nextPhaseHour - world.hour)}",
                Glyphs.Shield, Republic.Red) { open(Detail(DetailKind.BATTLE, battle.id)) }
        }
        landings.forEach { op ->
            FileLink("Bodenoperation · ${world.system(op.systemId).name}", "${op.phase.label} · Nächste Phase ${duration(op.nextPhaseHour - world.hour)}",
                Glyphs.Flag, Republic.Crimson) { open(Detail(DetailKind.GROUND_OP, op.id)) }
        }
        fleets.take(2).forEach { FleetCommandCard(world, it, open) }
        if (fleets.size > 2) Caption("${fleets.size - 2} weitere Verbände unter Kommando.")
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

@Composable
private fun Condition(person: Person) = Column {
    fun tint(value: Int) = if (value >= 75) Republic.Mint else if (value >= 45) Republic.Amber else Republic.Red
    CompactMetricStrip(listOf(
        Triple("Gesundheit", "${person.condition.health} %", tint(person.condition.health)),
        Triple("Moral", "${person.condition.morale} %", tint(person.condition.morale)),
        Triple("Stress", "${person.condition.stress} %", tint(100 - person.condition.stress)),
    ))
}

@Composable
private fun LatestNews(world: WorldState, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) = Column {
    RepublicSectionHeader("Meldungen", trailing = { TextButton({ go(Destination.HOLONET) }) { Text("Alle ${world.dispatches.size}") } })
    world.dispatches.asReversed().take(3).forEach { report ->
        ReportRow(world, report, unread = report.id.value !in model.readDispatches) {
            model.markDispatchRead(report.id)
            open(Detail(DetailKind.REPORT, report.id))
        }
        RepublicHairline()
    }
}

/** The current assignment. What has to be decided stands first, service rules and records are folded away below. */
@Composable
private fun DutyCard(world: WorldState, job: Duty, leads: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val full = Modifier.fillMaxWidth()
    fun act(action: DutyAction) = model.submit { id, actor -> SocietyOrder.Service(id, actor, job.serial, action) }
    val military = job.fleet != null && job.steps.isNotEmpty()
    MatterPanel(leads, job.system, if (job.phase == DutyPhase.OFFER) (if (job.required) "DIENSTBEFEHL" else "DIENSTANGEBOT") else "AKTUELLER AUFTRAG · ${job.phase.label}",
        job.title, if (job.required) Republic.Amber else Republic.Blue) {
        Caption(world.system(job.system).name + " · " + (world.organizationsById[job.organization]?.name ?: "") +
            if (military) "" else " · ${job.skill.label} ${world.player.skills[job.skill]} / ${DutyDesk.difficulty(world, job)}")
        world.groundFormations.find { it.commanderId == world.playerId && world.canCommandGround(world.playerId, it) }?.let { team ->
            TextButton({ open(Detail(DetailKind.FORMATION, team.id)) }) { Text("${team.name} · ${team.readiness} %") }
        }
        if (job.unit != null) Caption("Schutzdienst kostet 5 Versorgung. Bereitschaft beeinflusst die Prüfung.")
        if (job.steps.isNotEmpty()) DutyChainView(world, job, model, open, leads) { act(it) }
        if (job.steps.isEmpty() || job.phase.terminal || job.phase == DutyPhase.OFFER) when (job.phase) {
            DutyPhase.OFFER -> {
                Caption((if (job.required) "Dienstbefehl" else "Freiwillig") + " · " + (if (job.steps.isEmpty()) "120 h ab Annahme" else "Frist nach Reiseweg") +
                    " · Erfolg +${if (job.steps.isEmpty() || job.kind == DutyKind.SHIFT) 3 else 4} Ruf, Teilerfolg +1, Scheitern −2")
                LeadAction(leads, "Annehmen", { act(DutyAction.ACCEPT) }, full.testTag("duty_accept"), enabled = !model.busy)
            }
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
        ServiceRecord(world, model, job) {
            if (job.phase == DutyPhase.OFFER) QuietAction(if (job.required) "Verweigern · −2 Ruf, 24 h Pause" else "Ablehnen · 24 h Pause", !model.busy) { act(DutyAction.DECLINE) }
            else if (!job.phase.terminal) QuietAction(if (job.required) "Abbrechen · −2 Ruf" else "Abbrechen · −1 Ruf", !model.busy) { act(DutyAction.ABORT) }
            QuietAction("Kontakt · ${world.peopleById[job.issuer]?.name.orEmpty()}") { open(Detail(DetailKind.PERSON, job.issuer)) }
        }
    }
}

/** Side actions share lines instead of filling the page, aligned with the text above and still 48 dp high. */
@Composable
internal fun QuietAction(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TextButton(onClick, modifier.heightIn(min = 48.dp), enabled, contentPadding = PaddingValues(end = 18.dp)) { Text(label) }

/** Progress of the service. A promotion that can be requested now is always visible, conditions on request. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceRecord(world: WorldState, model: CampaignViewModel, job: Duty? = null, side: @Composable () -> Unit = {}) {
    val service = world.service
    val reviews = remember(world) { ServiceReview.all(world) }
    reviews.filter { it.reason == null }.forEach { review ->
        SecondaryAction("Beförderung beantragen · ${review.rank.name}", { model.submit { id, actor -> SocietyOrder.Review(id, actor, review.position.id) } },
            Modifier.fillMaxWidth(), Glyphs.TrendingUp, !model.busy)
    }
    var shown by rememberSaveable { mutableStateOf(false) }
    FlowRow {
        side()
        QuietAction(if (shown) "Dienstjournal schließen" else "Dienstjournal · ${service.successes} Erfolge", modifier = Modifier.testTag("service_record")) { shown = !shown }
    }
    if (!shown) return
    Caption(when {
        job?.kind == DutyKind.SHIFT -> "Persönlicher Dienst ohne Aufstiegszwang"
        service.instructor -> "Ausbilderqualifikation · Team anleiten, wenn Kollegen vor Ort sind"
        service.qualified -> "Fachprüfung bestanden (+5) · Ausbilder ab 8 Erfolgen und Rücksprache"
        else -> "Fachprüfung · ${service.passed.size}/3 verschiedene Aufgaben erfolgreich"
    })
    if (service.last.isNotBlank()) Caption(service.last)
    reviews.filter { it.reason != null }.forEach { Caption("${it.rank.name} · ${it.position.name}: ${it.reason}") }
}

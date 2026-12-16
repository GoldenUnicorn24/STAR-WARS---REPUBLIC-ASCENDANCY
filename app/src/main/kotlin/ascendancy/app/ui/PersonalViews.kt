package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Optional step of the character setup. Switching modes keeps everything that was written. */
@Composable
internal fun PersonalCircleStep(
    model: CampaignViewModel,
    draft: OriginDraft,
    onUpdate: ((OriginDraft) -> OriginDraft) -> Unit,
) {
    RepublicSectionHeader("Persönliches Umfeld", "FREIWILLIG")
    FilterLine(CircleMode.entries.map { it.label }, draft.circle.label) { label ->
        onUpdate { it.copy(circle = CircleMode.entries.first { mode -> mode.label == label }) }
    }
    Caption(draft.circle.description)
    if (draft.circle != CircleMode.PARTNER) return

    val person = draft.companion
    fun edit(change: (CompanionDraft) -> CompanionDraft) = onUpdate { it.copy(companion = change(it.companion)) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadCompanionPortrait(uri)
    }
    RepublicPanel(Modifier.fillMaxWidth().testTag("companion_form"), color = Republic.Base) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Portrait(person.portrait, person.name.ifBlank { "?" }, 64, Republic.Mint)
            TextButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text(if (person.portrait == null) "Bild der Person wählen" else "Bild der Person ersetzen")
            }
            if (person.portrait != null) TextButton(model::clearCompanionPortrait) { Text("Entfernen") }
        }
        OutlinedTextField(person.name, { value -> edit { it.copy(name = value.take(40)) } },
            Modifier.fillMaxWidth(), label = { Text("Name der Person") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(person.pronouns, { value -> edit { it.copy(pronouns = value.take(24)) } },
                Modifier.weight(1f), label = { Text("Pronomen der Person") }, singleLine = true)
            OutlinedTextField(person.gender, { value -> edit { it.copy(gender = value.take(24)) } },
                Modifier.weight(1f), label = { Text("Geschlecht der Person") }, singleLine = true)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${person.age} Jahre · geboren ${22 + person.age} VSY", Modifier.weight(1f), color = Republic.Paper)
            TextButton({ edit { it.copy(age = (it.age - 1).coerceAtLeast(18)) } }, enabled = person.age > 18) { Text("Jünger") }
            TextButton({ edit { it.copy(age = (it.age + 1).coerceAtMost(80)) } }, enabled = person.age < 80) { Text("Älter") }
        }
        Eyebrow("WERDEGANG")
        FilterLine(CompanionCareer.entries.map { it.label }, person.career.label) { label ->
            edit { it.copy(career = CompanionCareer.entries.first { c -> c.label == label }) } }
        Eyebrow("HEIMATWELT")
        val worlds = remember(draft.homeworldId, draft.template) {
            val own = draft.startFile().homeworldId.value
            (listOf(own) + listOf("corellia", "naboo", "coruscant", "kuat", "chandrila", "alderaan", "ryloth", "vulpter").map { "system.$it" }).distinct()
                .mapNotNull { id -> OpeningScenario.systems.find { it.id.value == id } }
        }
        FilterLine(worlds.map { it.name }, worlds.find { it.id.value == person.homeworldId }?.name.orEmpty()) { name ->
            edit { it.copy(homeworldId = worlds.first { w -> w.name == name }.id.value) } }
        Eyebrow("WESEN")
        FilterLine(CompanionNature.entries.map { it.label }, person.nature.label) { label ->
            edit { it.copy(nature = CompanionNature.entries.first { n -> n.label == label }) } }
        Eyebrow("STÄRKE")
        FilterLine(Skill.entries.map { it.label }, person.strength.label) { label ->
            edit { it.copy(strength = Skill.entries.first { s -> s.label == label }) } }
        Eyebrow("ZIEL")
        val goals = mapOf(GoalKind.CONNECTION to "Menschen nah sein", GoalKind.ADVANCE to "Aufsteigen", GoalKind.TRAIN to "Sich verbessern")
        FilterLine(goals.values.toList(), goals.getValue(person.goal)) { label -> edit { it.copy(goal = goals.entries.first { g -> g.value == label }.key) } }
        Eyebrow("ERSTE BEGEGNUNG")
        FilterLine(MeetingKind.entries.map { it.label }, person.meeting.label) { label ->
            edit { it.copy(meeting = MeetingKind.entries.first { m -> m.label == label }) } }
        Caption(person.meeting.description)
        OutlinedTextField(person.note, { value -> edit { it.copy(note = value.take(400)) } },
            Modifier.fillMaxWidth(), label = { Text("Notiz zur Person · lokal") })
    }
    CompanionNotes(draft)
}

@Composable
internal fun CompanionNotes(draft: OriginDraft) {
    val problems = remember(draft) { Encounters.problems(draft) }
    val hints = remember(draft) { Encounters.hints(draft) }
    if (problems.isEmpty() && hints.isEmpty()) return
    RepublicPanel(Modifier.fillMaxWidth().testTag("companion_notes"), color = Republic.Raised) {
        if (problems.isNotEmpty()) {
            Eyebrow("SO NICHT MÖGLICH", Republic.Amber)
            problems.forEach { Caption(it, color = Republic.Paper) }
        }
        hints.forEach { Caption(it) }
    }
}

/** Things on Today that concern the person, not the service. */
@Composable
internal fun PersonalSection(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val journey = world.journeys.find { it.personId == world.playerId }
    if (journey != null) RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Eyebrow("UNTERWEGS", Republic.Mint)
        Text("Nach ${world.system(journey.legs.last()).name}", style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
        RepublicProgressBar((world.hour - journey.departureHour).toFloat() / (journey.arrivalHour - journey.departureHour).coerceAtLeast(1))
        val left = (journey.arrivalHour - world.hour).coerceIn(1, 100).toInt()
        key(world.hour) { PrimaryAction("Weiterreisen · $left h", { model.nextDuty(left) }, Modifier.fillMaxWidth().testTag("journey_time"), enabled = !model.busy) }
    }
    EncounterDesk.open(world)?.let { encounter ->
        RepublicPanel(Modifier.fillMaxWidth().testTag("encounter"), color = Republic.Base) {
            Eyebrow("BEGEGNUNG · ${world.systemsById[encounter.systemId]?.name?.uppercase().orEmpty()}", Republic.Mint)
            Text(EncounterDesk.opening(world, encounter), style = MaterialTheme.typography.bodyLarge, color = Republic.Paper)
            MeetingAnswer.entries.forEach { answer ->
                val act = { model.submit { id, actor -> SocietyOrder.Meet(id, actor, encounter.id, answer) } }
                val modifier = Modifier.fillMaxWidth().testTag("meet_${answer.name}")
                if (answer == MeetingAnswer.OPEN) PrimaryAction(answer.label, act, modifier, enabled = !model.busy)
                else SecondaryAction(answer.label, act, modifier, enabled = !model.busy)
            }
        }
    }
    CommissionBoard.offer(world)?.let { offer ->
        if (offer.reason != null) return@let
        RepublicPanel(Modifier.fillMaxWidth().testTag("commission"), color = Republic.Base) {
            Eyebrow("ANGEBOT · MILITÄRISCHES MANDAT", Republic.Amber)
            Text(offer.post.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
            Caption("${world.peopleById[offer.issuer]?.name.orEmpty()} bietet dir den Dienst als ${offer.rank.name} an. Dein Rang im Orden bleibt bestehen. Du kannst ablehnen oder das Amt später niederlegen.")
            PrimaryAction("Mandat annehmen", { model.submit { id, actor -> SocietyOrder.Commission(id, actor, offer.post.id, true) } },
                Modifier.fillMaxWidth().testTag("commission_accept"), enabled = !model.busy)
            SecondaryAction("Im Orden bleiben", { model.submit { id, actor -> SocietyOrder.Commission(id, actor, offer.post.id, false) } },
                Modifier.fillMaxWidth(), enabled = !model.busy)
        }
    }
    world.tactical?.let { session ->
        FileLink("Gefecht über ${world.system(session.systemId).name}", "Angehalten. Die Galaxis wartet, bis du es beendest.", Glyphs.Crosshair, Republic.Red) {
            open(Detail(DetailKind.BATTLE, session.battleId)) }
    }
}

/** Civilian passage to a system, and the way on board a fleet. */
@Composable
internal fun TravelCard(world: WorldState, system: StarSystem, model: CampaignViewModel) {
    if (world.player.locationId == system.id && !world.travelling(world.playerId)) {
        Caption("Dein Aufenthaltsort", color = Republic.Mint)
        return
    }
    val quote = remember(world, system.id) { TravelRules.quote(world, world.playerId, system.id) }
    val trip = (quote as? Quote.Available)?.value
    SecondaryAction(
        label = if (trip == null) "Dorthin reisen" else "Dorthin reisen · ${duration(trip.hours.toLong())} · " + if (trip.fare == 0L) "Dienstreise" else "${trip.fare} Credits privat",
        onClick = { model.submit { id, actor -> SocietyOrder.Travel(id, actor, system.id) } },
        modifier = Modifier.fillMaxWidth().testTag("travel"),
        icon = Glyphs.AltRoute, enabled = trip != null && !model.busy,
        disabledReason = (quote as? Quote.Blocked)?.let { travelText(it.reason) },
    )
}

internal fun travelText(reason: Rejection) = when (reason) {
    Rejection.IN_TRANSIT -> "Du bist bereits unterwegs."
    Rejection.NO_ROUTE -> "Für zivile Reisende ist dieses Gebiet gesperrt."
    Rejection.INSUFFICIENT_RESOURCES -> "Dein privates Konto reicht für die Überfahrt nicht."
    Rejection.NOT_PRESENT -> "Du und der Verband seid nicht im selben System."
    else -> rejectionText(reason)
}

/** Boarding and routine work on the fleet page. */
@Composable
internal fun FleetStaffSection(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    if (!world.canCommand(world.playerId, fleet)) return
    val aboard = world.player.aboard == fleet.id
    val obstacle = TravelRules.board(world, world.playerId, if (aboard) null else fleet.id)
    SecondaryAction(if (aboard) "Von Bord gehen" else "An Bord gehen",
        { model.submit { id, actor -> SocietyOrder.Board(id, actor, if (aboard) null else fleet.id) } },
        Modifier.fillMaxWidth().testTag("board"), Glyphs.Ship, obstacle == null && !model.busy, obstacle?.let(::travelText))
    Caption(if (aboard) "Du reist mit diesem Verband und kannst seine Gefechte selbst führen."
        else "Nur an Bord oder im selben System kannst du ein Gefecht selbst führen.")

    var sheet by rememberSaveable(fleet.id.value) { mutableStateOf(false) }
    RepublicSectionHeader("Stellvertretung", "ROUTINE")
    world.standingOrders.filter { it.fleetId == fleet.id }.asReversed().take(3).forEach { job ->
        RepublicRow("${job.kind.label} · ${world.peopleById[job.deputyId]?.name.orEmpty()}",
            "${job.status.label} · ${job.spent.label().ifBlank { "noch keine Kosten" }} von ${job.limit.label()}\n${job.report}",
            icon = Glyphs.Badge, tint = if (job.status == RoutineStatus.ACTIVE) Republic.Mint else Republic.Muted)
        if (job.status == RoutineStatus.ACTIVE) TextButton({ model.submit { id, actor -> SocietyOrder.Revoke(id, actor, job.id) } },
            Modifier.testTag("routine_revoke")) { Text("Widerrufen") }
    }
    val deputies = remember(world, fleet.id) { RoutineDesk.deputies(world, fleet) }
    SecondaryAction("Routine übertragen", { sheet = true }, Modifier.fillMaxWidth().testTag("routine_open"), Glyphs.Handshake,
        deputies.isNotEmpty(), if (deputies.isEmpty()) "Niemand sonst hat ein gültiges Mandat für diesen Verband. Besetze die Stellvertretung und erteile eine Vollmacht." else null)
    if (!sheet) return
    var kind by rememberSaveable { mutableStateOf(RoutineKind.SUPPLY) }
    var frame by rememberSaveable { mutableIntStateOf(1) }
    var deputy by rememberSaveable { mutableStateOf(deputies.firstOrNull()?.id?.value.orEmpty()) }
    val order = SocietyOrder.Assign(EntityId("cmd.preview"), world.playerId, EntityId(deputy), fleet.id, kind, RoutineDesk.limits[frame], 14)
    val problem = RoutineDesk.check(world, order)
    PremiumDecisionSheet(
        eyebrow = "STELLVERTRETUNG", title = fleet.name, onDismiss = { sheet = false }, confirmLabel = "Auftrag übertragen",
        onConfirm = { model.submitNaval({ sheet = false }) { id, _ -> order.copy(id = id) } },
        confirmEnabled = problem == null && !model.busy, confirmDisabledReason = problem?.let(::rejectionText),
    ) {
        FilterLine(RoutineKind.entries.map { it.label }, kind.label) { label -> kind = RoutineKind.entries.first { it.label == label } }
        Eyebrow("ZUSTÄNDIG")
        deputies.forEach { person ->
            RepublicRow(person.name, person.duty, onClick = { deputy = person.id.value }, leading = { PersonPortrait(world, person.id, 38) },
                trailing = { RadioButton(deputy == person.id.value, { deputy = person.id.value }) })
        }
        Eyebrow("BUDGETRAHMEN")
        RoutineDesk.limits.forEachIndexed { index, limit ->
            RepublicRow(limit.label(), null, onClick = { frame = index }, trailing = { RadioButton(frame == index, { frame = index }) })
        }
        Caption("Läuft höchstens 14 Tage. Jede Maßnahme wird einzeln über das Dienstkonto gebucht.")
    }
}

@Composable
internal fun ResponsibilityPanel(world: WorldState, open: (Detail) -> Unit) {
    val duties = remember(world) { world.responsibilities(world.playerId) }
    RepublicSectionHeader("Ränge & Verantwortung", "${duties.size} ${if (duties.size == 1) "AMT" else "ÄMTER"}")
    if (duties.isEmpty()) Caption("Kein aktives Amt. Offene Stellen findest du unter Organisationen.")
    duties.forEach { duty ->
        val rank = world.membershipsByPerson[world.playerId].orEmpty().find { it.organizationId == duty.post.organizationId }?.let { world.ranksById[it.rankId] }
        RepublicPanel(Modifier.fillMaxWidth().testTag("post_${duty.post.id.value}"), color = Republic.Base) {
            Eyebrow((rank?.name ?: "Ohne Rang").uppercase(), trackAccent(rank?.track))
            Text(duty.post.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
            Caption(world.organizationsById[duty.post.organizationId]?.name.orEmpty())
            if (!duty.military) Caption("Persönlicher Dienst ohne Befehlsgewalt über Schiffe, Truppen oder Budgets.")
            if (duty.fleets.isNotEmpty()) Caption("Flotten: " + duty.fleets.joinToString { it.name })
            if (duty.formations.isNotEmpty()) Caption("Bodentruppen: " + duty.formations.joinToString { it.name })
            if (duty.yards.isNotEmpty()) Caption("Werften: " + duty.yards.joinToString { it.name })
            if (duty.facilities.isNotEmpty()) Caption("Ausbildung: " + duty.facilities.joinToString { it.name })
            duty.post.orderLimit?.let { Caption("Bis ${number(it)} Credits je Auftrag") }
            TextButton({ open(Detail(DetailKind.POSITION, duty.post.id)) }) { Text("Amt öffnen") }
        }
    }
    CommissionBoard.offer(world)?.let { offer -> offer.reason?.let { Caption("${offer.rank.name} · ${offer.post.name}: $it") } }
}

/** People the player actually knows, above the message archive. */
@Composable
internal fun ContactList(world: WorldState, open: (Detail) -> Unit) {
    val bonds = remember(world.relationships, world.encounters) {
        world.relationshipsByPerson[world.playerId].orEmpty().filter { it.to !in world.unmet }
            .sortedByDescending { it.trust + it.sympathy + it.affection + if (RelationshipType.PARTNER in it.types) 200 else 0 }
    }
    RepublicSectionHeader("Menschen", "${bonds.size} KONTAKTE")
    if (bonds.isEmpty()) Caption("Du kennst hier noch niemanden näher.")
    bonds.take(6).forEach { bond ->
        val person = world.peopleById[bond.to] ?: return@forEach
        val kind = bond.types.maxByOrNull { listOf(RelationshipType.ACQUAINTANCE, RelationshipType.COLLEAGUE, RelationshipType.SUPERVISOR,
            RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE).indexOf(it) }
        RepublicRow(person.name, listOfNotNull(kind?.let(::relationshipTypeLabel),
            if (world.together(world.playerId, person.id)) "im selben System" else if (world.travelling(person.id)) "auf Reisen" else world.system(person.locationId).name,
            "Vertrauen ${bond.trust}").joinToString(" · "),
            Modifier.testTag("contact_${person.id.value}"),
            leading = { PersonPortrait(world, person.id, 42) }, onClick = { open(Detail(DetailKind.PERSON, person.id)) }, trailing = { RowArrow() })
        RepublicHairline()
    }
}

/** The running assignment: what is done, what is next, and the order that moves it on. */
@Composable
internal fun DutyChainView(world: WorldState, job: Duty, model: CampaignViewModel, open: (Detail) -> Unit, act: (DutyAction) -> Unit) {
    val modifier = Modifier.fillMaxWidth()
    val full = Modifier.fillMaxWidth()
    job.steps.forEachIndexed { index, step ->
        val done = index < job.done
        val current = index == job.done && !job.phase.terminal && job.phase != DutyPhase.OFFER
        Text((if (done) "✓ " else "${index + 1} · ") + step.title, style = MaterialTheme.typography.bodyMedium,
            color = if (done) Republic.Mint else if (current) Republic.Paper else Republic.Subtle)
    }
    job.fleet?.let { id -> TextButton({ open(Detail(DetailKind.FLEET, id)) }) { Text("Verband öffnen") } }
    job.unit?.let { id -> TextButton({ open(Detail(DetailKind.FORMATION, id)) }) { Text("Bodentruppen öffnen") } }
    val step = job.step
    if (job.phase.terminal || job.phase == DutyPhase.OFFER || step == null) return
    Caption("Frist: noch ${duration(((job.deadline ?: world.hour) - world.hour).coerceAtLeast(0))}")
    val fleet = job.fleet?.let { world.fleetsById[it] }
    if (fleet != null && world.player.aboard != fleet.id && TravelRules.board(world, world.playerId, fleet.id) == null) {
        SecondaryAction("Mit dem Verband reisen", { model.submit { id, actor -> SocietyOrder.Board(id, actor, fleet.id) } }, full.testTag("duty_board"), Glyphs.Ship)
    }
    val battle = fleet?.let { world.activeBattleForFleet(it.id) }
    val waiting = world.travelling(world.playerId) || fleet?.voyage != null || battle != null || job.ready != null ||
        job.unit?.let { world.activeGroundOpFor(it) } != null
    if (battle != null) {
        PrimaryAction("Zum Gefecht über ${world.system(battle.systemId).name}", { open(Detail(DetailKind.BATTLE, battle.id)) }, full.testTag("duty_battle"), Glyphs.Crosshair)
    }
    if (!waiting) {
        val here = world.player.locationId == step.system
        when (step.kind) {
            StepKind.READY -> {
                val missing = DutyNeeds.of(world, job)
                missing.take(5).forEach { Caption("• $it", color = Republic.Amber) }
                if (missing.isEmpty()) Caption("Alles bereit. Der Stand wird mit der nächsten Stunde übernommen.")
            }
            StepKind.DECIDE -> {
                for (choice in listOf(DutyAction.DIRECT, DutyAction.CAREFUL, DutyAction.TEACH)) {
                    if (choice == DutyAction.TEACH && !DutyDesk.canLeadTeam(world, job)) continue
                    val label = when (choice) {
                        DutyAction.DIRECT -> "Sofort handeln"
                        DutyAction.CAREFUL -> "Gründlich vorgehen"
                        else -> "Kolleginnen und Kollegen einbeziehen"
                    }
                    val text = "$label · ${DutyDesk.hours(job, choice)} h · ${outlook(DutyDesk.score(world, job, choice))}"
                    if (choice == DutyAction.CAREFUL) PrimaryAction(text, { act(choice) }, full.testTag("duty_careful"), enabled = here)
                    else SecondaryAction(text, { act(choice) }, full, enabled = here)
                }
            }
            StepKind.HOLD -> Caption("Der Verband hält Position. Die Zeit läuft, sobald du vorspulst.")
            else -> PrimaryAction(when (step.kind) {
                StepKind.EMBARK -> "Truppen einschiffen"
                StepKind.DEPLOY -> "Verband entsenden"
                StepKind.LAND -> "Landung befehlen"
                StepKind.RETURN -> "Rückreise antreten"
                StepKind.TRAVEL -> "Dorthin reisen"
                else -> "Beginnen · ${step.hours} h"
            }, { act(DutyAction.STEP) }, full.testTag("duty_step"), enabled = !model.busy)
        }
    }
    if (battle == null && world.tactical == null) {
        val next = listOfNotNull(job.ready, fleet?.voyage?.arrivalHour, world.journeys.find { it.personId == world.playerId }?.arrivalHour,
            job.unit?.let { world.activeGroundOpFor(it)?.nextPhaseHour }).filter { it > world.hour }.minOrNull()
        val hours = ((next ?: (world.hour + 24)) - world.hour).coerceIn(1, 100).toInt()
        if (waiting || step.kind == StepKind.READY || step.kind == StepKind.HOLD)
            key(world.hour) { SecondaryAction("Vorspulen · bis zu $hours h", { model.nextDuty(hours) }, modifier.testTag("duty_time"), enabled = !model.busy) }
    }
}

private fun outlook(score: Int) = when {
    score >= 12 -> "gute Aussicht"
    score >= 0 -> "machbar"
    score >= -8 -> "heikel"
    else -> "riskant"
}

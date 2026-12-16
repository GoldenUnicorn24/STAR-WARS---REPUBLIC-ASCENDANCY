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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("Persönliches Umfeld", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
        Caption("Freiwillig. Du kannst diesen Schritt überspringen.")
    }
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
    CompanionNotes(draft)
    Column(Modifier.fillMaxWidth().testTag("companion_form"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RepublicSectionHeader("Person")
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
        AgeField("Alter der Person", "companion_age", person.age.takeIf { it > 0 }, null, listOf(20, 23, 27, 35, 45), 
            if (person.age in 18..80) null else "Die Person muss zum Kampagnenbeginn zwischen 18 und 80 Jahre alt sein.", null, "geboren ${22 + person.age} VSY") { value ->
            edit { it.copy(age = value ?: 0) } }
        Eyebrow("HEIMATWELT")
        val worlds = remember(draft.homeworldId, draft.template) {
            val own = draft.startFile().homeworldId.value
            (listOf(own) + listOf("corellia", "naboo", "coruscant", "kuat", "chandrila", "alderaan", "ryloth", "vulpter").map { "system.$it" }).distinct()
                .mapNotNull { id -> OpeningScenario.systems.find { it.id.value == id } }
        }
        FilterLine(worlds.map { it.name }, worlds.find { it.id.value == person.homeworldId }?.name.orEmpty()) { name ->
            edit { it.copy(homeworldId = worlds.first { w -> w.name == name }.id.value) } }

        RepublicSectionHeader("Dienst")
        Eyebrow("WERDEGANG")
        FilterLine(CompanionCareer.entries.map { it.label }, person.career.label) { label ->
            edit { it.copy(career = CompanionCareer.entries.first { c -> c.label == label }, rank = null) } }
        Eyebrow("RANG")
        FilterLine(person.career.grades.map { it.label }, person.grade.label) { label ->
            edit { it.copy(rank = it.career.grades.first { g -> g.label == label }.rank) } }
        Eyebrow("ZUTEILUNG ZU BEGINN")
        val options = remember(draft.template, draft.track, draft.homeworldId, draft.choices, person.career, person.rank) {
            ServicePosting.entries.map { it to Encounters.posting(draft, it) } }
        options.filter { (posting, answer) -> answer !is Encounters.Availability.No || posting == person.posting }.forEach { (posting, answer) ->
            val active = posting == person.posting
            Surface(onClick = { edit { it.copy(posting = posting) } }, modifier = Modifier.fillMaxWidth().testTag("posting_${posting.name}"),
                shape = Republic.SmallCorner, color = if (active) Republic.BlueDim else Republic.Base) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(posting.label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                        Text(if (answer is Encounters.Availability.Later) "Vorgemerkt, bis du ein Kommando hast" else posting.description,
                            style = MaterialTheme.typography.bodySmall, color = if (answer is Encounters.Availability.Later) Republic.Amber else Republic.Muted)
                    }
                    if (active) Icon(Glyphs.Check, "Gewählt", Modifier.size(18.dp), tint = Republic.Blue)
                }
            }
        }
        val missing = options.filter { (_, answer) -> answer is Encounters.Availability.No }
        if (missing.isNotEmpty()) {
            var explain by rememberSaveable { mutableStateOf(false) }
            TextButton({ explain = !explain }, Modifier.testTag("posting_reasons")) { Text(if (explain) "Gründe ausblenden" else "${missing.size} weitere passen nicht · Warum?") }
            if (explain) missing.forEach { (posting, answer) -> Caption("${posting.label}: ${(answer as Encounters.Availability.No).reason}") }
        }

        RepublicSectionHeader("Wie ihr euch kennt")
        FilterLine(MeetingKind.entries.map { it.label }, person.meeting.label) { label ->
            edit { it.copy(meeting = MeetingKind.entries.first { m -> m.label == label }) } }
        Caption(person.meeting.description)

        var character by rememberSaveable { mutableStateOf(false) }
        SecondaryAction(if (character) "Wesen und Notiz schließen" else "Wesen, Stärke, Ziel und Notiz", { character = !character }, Modifier.fillMaxWidth().testTag("companion_character"))
        if (character) {
            Eyebrow("WESEN")
            FilterLine(CompanionNature.entries.map { it.label }, person.nature.label) { label ->
                edit { it.copy(nature = CompanionNature.entries.first { n -> n.label == label }) } }
            Eyebrow("STÄRKE")
            FilterLine(Skill.entries.map { it.label }, person.strength.label) { label ->
                edit { it.copy(strength = Skill.entries.first { s -> s.label == label }) } }
            Eyebrow("ZIEL")
            val goals = mapOf(GoalKind.CONNECTION to "Menschen nah sein", GoalKind.ADVANCE to "Aufsteigen", GoalKind.TRAIN to "Sich verbessern")
            FilterLine(goals.values.toList(), goals.getValue(person.goal)) { label -> edit { it.copy(goal = goals.entries.first { g -> g.value == label }.key) } }
            OutlinedTextField(person.note, { value -> edit { it.copy(note = value.take(400)) } },
                Modifier.fillMaxWidth(), label = { Text("Notiz zur Person · lokal") })
        }
    }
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
internal fun ContactList(world: WorldState, open: (Detail) -> Unit, except: EntityId? = null) {
    val bonds = remember(world.relationships, world.encounters, except) {
        world.relationshipsByPerson[world.playerId].orEmpty().filter { it.to !in world.unmet && it.to != except }
            .sortedByDescending { it.trust + it.sympathy + it.affection + if (RelationshipType.PARTNER in it.types) 200 else 0 }
    }
    RepublicSectionHeader("Bekannte", "${bonds.size} ${if (bonds.size == 1) "KONTAKT" else "KONTAKTE"}")
    if (bonds.isEmpty()) Caption("Du kennst hier noch niemanden näher.")
    bonds.take(6).forEach { bond ->
        val person = world.peopleById[bond.to] ?: return@forEach
        val kind = bond.types.maxByOrNull(::closeness)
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
internal fun DutyChainView(world: WorldState, job: Duty, model: CampaignViewModel, open: (Detail) -> Unit, leads: Boolean, act: (DutyAction) -> Unit) {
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
        LeadAction(leads, "Zum Gefecht über ${world.system(battle.systemId).name}", { open(Detail(DetailKind.BATTLE, battle.id)) }, full.testTag("duty_battle"), Glyphs.Crosshair)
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
                    if (choice == DutyAction.CAREFUL) LeadAction(leads, text, { act(choice) }, full.testTag("duty_careful"), enabled = here)
                    else SecondaryAction(text, { act(choice) }, full, enabled = here)
                }
            }
            StepKind.HOLD -> Caption("Der Verband hält Position. Die Zeit läuft, sobald du vorspulst.")
            else -> LeadAction(leads, when (step.kind) {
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

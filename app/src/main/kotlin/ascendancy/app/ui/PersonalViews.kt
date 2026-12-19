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
    val portrait = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadCompanionPortrait(uri)
    }
    val fullBody = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadCompanionPortrait(uri, fullBody = true)
    }
    val steps = listOf("Identität", "Aussehen", "Persönlichkeit")
    var step by rememberSaveable(draft.id) { mutableStateOf(steps.first()) }
    FilterLine(steps, step) { step = it }
    Column(Modifier.fillMaxWidth().testTag("companion_form"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (step) {
            "Identität" -> {
                var firstName by rememberSaveable(draft.id) { mutableStateOf(person.name.substringBefore(' ')) }
                var lastName by rememberSaveable(draft.id) { mutableStateOf(person.name.substringAfter(' ', "")) }
                fun updateName() = edit { it.copy(name = listOf(firstName.trim(), lastName.trim()).filter(String::isNotEmpty).joinToString(" ").take(40)) }
                PremiumTextField(firstName, { firstName = it.take(40); updateName() }, "Vorname")
                PremiumTextField(lastName, { lastName = it.take(40); updateName() }, "Nachname")
                val gender = CharacterGrammar.fromGender(person.gender)
                FilterLine(CharacterGender.entries.map { it.label }, gender.label) { label ->
                    val choice = CharacterGender.entries.first { it.label == label }
                    edit { it.copy(gender = choice.label, pronouns = choice.pronouns) }
                }
                AgeField("Alter", "companion_age", person.age.takeIf { it > 0 }, null, listOf(16, 18, 20, 23, 27, 35, 45),
                    if (person.age in 16..80) null else "Wähle ein Alter zwischen 16 und 80 Jahren.", null, "Zum Kampagnenbeginn") { value ->
                    edit { it.copy(age = value ?: 0) }
                }
                val worlds = remember(draft.homeworldId, draft.template, person.homeworldId) {
                    val own = draft.startFile().homeworldId.value
                    val defaults = listOf("corellia", "naboo", "coruscant", "kuat", "chandrila", "alderaan", "ryloth", "vulpter")
                    (listOf(own, person.homeworldId) + defaults.map { "system.$it" }).distinct()
                        .mapNotNull { id -> OpeningScenario.systems.find { it.id.value == id } }
                }
                Eyebrow("HEIMATWELT")
                FilterLine(worlds.map { it.name }, worlds.find { it.id.value == person.homeworldId }?.name.orEmpty()) { name ->
                    edit { it.copy(homeworldId = worlds.first { w -> w.name == name }.id.value) }
                }

                val factions = mapOf("faction.republic" to "Republik", "faction.neutral" to "Neutral", "faction.cis" to "Separatisten")
                Eyebrow("FRAKTION")
                FilterLine(factions.values.toList(), factions.getValue(person.career.faction)) { label ->
                    val faction = factions.entries.first { it.value == label }.key
                    if (faction != person.career.faction) {
                        val career = CompanionCareer.entries.first { it.faction == faction }
                        edit { it.copy(career = career, rank = null, posting = ServicePosting.INDEPENDENT, directAssignDayOne = false) }
                    }
                }
                val careers = CompanionCareer.entries.filter { it.faction == person.career.faction }
                Eyebrow("LAUFBAHN UND RANG")
                FilterLine(careers.map { it.label }, person.career.label) { label ->
                    val chosen = careers.first { it.label == label }
                    if (chosen != person.career) edit { it.copy(career = chosen, rank = null, posting = ServicePosting.INDEPENDENT, directAssignDayOne = false) }
                }
                FilterLine(person.career.grades.map { it.label }, person.grade.label) { label ->
                    edit { it.copy(rank = person.career.grades.first { g -> g.label == label }.rank) }
                }
                Eyebrow("DIENSTPOSTEN BEIM START")
                val available = remember(draft) { ServicePosting.entries.associateWith { Encounters.posting(draft, it) } }
                val choices = available.filter { (posting, result) -> result !is Encounters.Availability.No || posting == person.posting }.keys
                FilterLine(choices.map { it.label }, person.posting.label) { label ->
                    val posting = choices.first { it.label == label }
                    val immediate = available.getValue(posting) is Encounters.Availability.Yes &&
                        posting !in setOf(ServicePosting.INDEPENDENT, ServicePosting.OWN_FORCE)
                    edit { it.copy(posting = posting, directAssignDayOne = immediate) }
                }
                Caption(when (val result = available.getValue(person.posting)) {
                    is Encounters.Availability.No -> result.reason
                    is Encounters.Availability.Later -> result.reason
                    Encounters.Availability.Yes -> person.posting.description
                })
            }
            "Aussehen" -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Portrait(person.portrait, person.name.ifBlank { "RA" }, 64, Republic.Blue)
                    Column {
                        TextButton({ portrait.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text(if (person.portrait == null) "Porträt importieren" else "Porträt ersetzen")
                        }
                        if (person.portrait != null) TextButton(model::clearCompanionPortrait) { Text("Porträt entfernen") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    person.fullBody?.let { FullBodyImage(it, person.name, Modifier.width(80.dp)) }
                    Column {
                        TextButton({ fullBody.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text(if (person.fullBody == null) "Ganzkörperbild importieren" else "Ganzkörperbild ersetzen")
                        }
                        if (person.fullBody != null) TextButton(model::clearCompanionFullBody) { Text("Ganzkörperbild entfernen") }
                    }
                }
                Caption("Beide Bilder sind optional. Der gewählte Ausschnitt bleibt auf diesem Gerät.")
            }
            else -> {
                Eyebrow("WESEN")
                FilterLine(CompanionNature.entries.map { it.label }, person.nature.label) { label ->
                    edit { it.copy(nature = CompanionNature.entries.first { n -> n.label == label }) }
                }
                Eyebrow("STÄRKE")
                FilterLine(Skill.entries.map { it.label }, person.strength.label) { label ->
                    edit { it.copy(strength = Skill.entries.first { s -> s.label == label }) }
                }
                Eyebrow("ZIEL")
                val goals = mapOf(GoalKind.CONNECTION to "Menschen nah sein", GoalKind.ADVANCE to "Aufsteigen", GoalKind.TRAIN to "Sich verbessern")
                FilterLine(goals.values.toList(), goals.getValue(person.goal)) { label ->
                    edit { it.copy(goal = goals.entries.first { g -> g.value == label }.key) }
                }
                Eyebrow("AUSGANGSBEZIEHUNG")
                val readyForRomance = person.age >= 18 && draft.startFile().chronologicalAge >= 18 && !draft.startFile().isClone
                val meetings = MeetingKind.entries.filter { it != MeetingKind.EXISTING || readyForRomance || it == person.meeting }
                FilterLine(meetings.map { it.label }, person.meeting.label) { label ->
                    edit { it.copy(meeting = meetings.first { m -> m.label == label }) }
                }
                Caption(person.meeting.description)
                OutlinedTextField(person.note, { value -> edit { it.copy(note = value.take(400)) } },
                    Modifier.fillMaxWidth(), label = { Text("Vorgeschichte (optional)") })
                RepublicSectionHeader("Zusammenfassung")
                Text(person.name.ifBlank { "Name fehlt" }, style = Os.title, color = Os.text)
                Caption("${person.age} Jahre · ${person.career.label} · ${person.grade.label}")
                Caption("${person.nature.label} · ${person.posting.label} · ${person.meeting.label}")
            }
        }
        val next = steps.getOrNull(steps.indexOf(step) + 1)
        if (next != null) SecondaryAction("Weiter zu $next", { step = next }, Modifier.fillMaxWidth())
        if (step != "Aussehen") CompanionNotes(draft)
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
        FilterLine(RoutineKind.SINGLE.map { it.label }, kind.label) { label -> kind = RoutineKind.SINGLE.first { it.label == label } }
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
    OsSection(if (duties.size > 1) "Deine Ämter" else "Dein Amt")
    if (duties.isEmpty()) Caption("Kein aktives Amt. Offene Stellen findest du unter Organisationen.")
    duties.forEach { duty ->
        val rank = world.membershipsByPerson[world.playerId].orEmpty().find { it.organizationId == duty.post.organizationId }?.let { world.ranksById[it.rankId] }
        val scope = listOfNotNull(
            duty.fleets.takeIf { it.isNotEmpty() }?.joinToString { it.name }, duty.formations.takeIf { it.isNotEmpty() }?.joinToString { it.name },
            duty.yards.takeIf { it.isNotEmpty() }?.joinToString { it.name }, duty.facilities.takeIf { it.isNotEmpty() }?.joinToString { it.name },
            Finance.limit(world, duty.post)?.let { "bis ${number(it)} Credits je Auftrag" }).joinToString(" · ")
        OsRow(duty.post.name, (world.organizationsById[duty.post.organizationId]?.name.orEmpty()) + "\n" + if (duty.military) scope else "Persönlicher Dienst ohne Befehlsgewalt", Modifier.testTag("post_${duty.post.id.value}"),
            state = rank?.name ?: "Ohne Rang", tint = trackAccent(rank?.track), lead = world.organizationsById[duty.post.organizationId]?.let { { OrganizationEmblem(it, world, size = 36) } }) { open(Detail(DetailKind.POSITION, duty.post.id)) }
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
    OsSection("Bekannte", note = "${bonds.size}")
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
    if (step.kind == StepKind.PRODUCE) {
        val yard = world.shipyards.firstOrNull { it.systemId == step.system && world.canCommission(world.playerId, it) } ?: world.shipyards.firstOrNull { world.canCommission(world.playerId, it) }
        val running = world.orders.any { it.repairOf == null && world.yardsById[it.shipyardId]?.let { y -> world.canCommission(world.playerId, y) } == true }
        if (running) { Caption("In der Werft wird gebaut. Der Schritt ist erledigt, sobald die Einheit im Dienst ist."); TimeJump(world, model, TimeTargets.Kind.COMPLETION) }
        if (yard != null) { val go = { open(Detail(DetailKind.YARD, yard.id)) }
            if (running) SecondaryAction("Zur Werft", go, full.testTag("duty_yard"), Glyphs.Construction) else LeadAction(leads, "Zur Werft", go, full.testTag("duty_yard"), Glyphs.Construction) }
        return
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
            else -> {
                LeadAction(leads, when (step.kind) {
                    StepKind.EMBARK -> "Truppen einschiffen"
                    StepKind.DEPLOY -> "Verband entsenden"
                    StepKind.LAND -> "Landung befehlen"
                    StepKind.RETURN -> "Rückreise antreten"
                    StepKind.TRAVEL -> "Dorthin reisen"
                    else -> "Beginnen · ${step.hours} h"
                }, { act(DutyAction.STEP) }, full.testTag("duty_step"), enabled = !model.busy)
                if (fleet != null && (step.kind == StepKind.RETURN || step.kind == StepKind.DEPLOY)) {
                    val diagnosis = EmergencyRepairDesk.diagnoseFlight(
                        world, world.playerId, fleet.id, step.system,
                        allowHostileDestination = step.kind == StepKind.DEPLOY,
                    )
                    if (!diagnosis.canDepart || diagnosis.activeOrders.isNotEmpty()) {
                        EmergencyFlightPanel(
                            world, fleet, step.system, diagnosis, model,
                            heading = if (step.kind == StepKind.RETURN) "RÜCKREISE BLOCKIERT" else "ABFLUG BLOCKIERT",
                        )
                    }
                }
            }
        }
    }
    val activeEmergencyReady = fleet?.let { f ->
        val shipIds = world.shipsByFleet[f.id].orEmpty().map { it.id }.toSet()
        world.emergencyOrders.filter {
            it.status == EmergencyOrderStatus.ACTIVE && (it.fleetId == f.id || it.shipId in shipIds || it.helperShipId in shipIds)
        }.map { it.readyHour }
    }.orEmpty()
    if (battle == null && world.tactical == null) {
        val next = (listOfNotNull(job.ready, fleet?.voyage?.arrivalHour, world.journeys.find { it.personId == world.playerId }?.arrivalHour,
            job.unit?.let { world.activeGroundOpFor(it)?.nextPhaseHour }) + activeEmergencyReady).filter { it > world.hour }.minOrNull()
        val hours = ((next ?: (world.hour + 24)) - world.hour).coerceIn(1, 100).toInt()
        if (waiting || step.kind == StepKind.READY || step.kind == StepKind.HOLD || activeEmergencyReady.isNotEmpty())
            key(world.hour) { SecondaryAction("Vorspulen · bis zu $hours h", { model.nextDuty(hours) }, modifier.testTag("duty_time"), enabled = !model.busy) }
    }
}

private fun outlook(score: Int) = when {
    score >= 12 -> "gute Aussicht"
    score >= 0 -> "machbar"
    score >= -8 -> "heikel"
    else -> "riskant"
}

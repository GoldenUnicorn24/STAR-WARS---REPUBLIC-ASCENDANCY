package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Optional step of the character setup. The first question is how the story begins. The chosen role brings faction, career, rank, post and first
 * meeting along, name, gender and age are left to fill in, and everything else waits folded away. No change of the role ever touches the person.
 */
@Composable
internal fun PersonalCircleStep(
    model: CampaignViewModel,
    draft: OriginDraft,
    onUpdate: ((OriginDraft) -> OriginDraft) -> Unit,
) {
    val role = remember(draft) { CompanionRoles.of(draft) }
    var choosing by rememberSaveable(draft.id) { mutableStateOf(role == CompanionRole.NONE) }
    // Both parts of the name live here, above everything that appears and disappears with the role.
    var firstName by rememberSaveable(draft.id) { mutableStateOf(draft.companion.name.substringBefore(' ')) }
    var lastName by rememberSaveable(draft.id) { mutableStateOf(draft.companion.name.substringAfter(' ', "")) }
    Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Text("Wer steht an deiner Seite?", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        Caption("Zuerst die Rolle und wie ihr euch begegnet. Daraus folgt der erste Tag. Freiwillig ist alles davon.")
    }
    RoleCards(draft, role, choosing, { choosing = !choosing }) { picked ->
        choosing = false
        onUpdate { CompanionRoles.choose(it, picked) }
    }
    if (draft.circle != CircleMode.PARTNER) {
        val modes = listOf(CircleMode.DYNAMIC, CircleMode.NONE)
        OsSection("Dein Umfeld")
        FilterLine(modes.map { it.label }, draft.circle.label) { label -> onUpdate { it.copy(circle = modes.first { mode -> mode.label == label }) } }
        Caption(draft.circle.description)
        FirstDayPreview(draft)
        return
    }
    val person = draft.companion
    fun edit(change: (CompanionDraft) -> CompanionDraft) = onUpdate { it.copy(companion = change(it.companion)) }
    fun updateName() {
        val name = listOf(firstName.trim(), lastName.trim()).filter(String::isNotEmpty).joinToString(" ").take(40)
        edit { it.copy(name = name) }
    }
    // How both know each other is a choice of its own. It never changes the rank, and the rank never decides what they are to each other.
    val meetings = remember(DayOne.key(draft)) { DayOne.meetings(draft) }
    if (!choosing && meetings.isNotEmpty()) Column(Modifier.testTag("companion_meeting"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        OsSection("Wie ihr euch begegnet")
        if (meetings.size > 1) FilterLine(meetings.map { it.label }, person.meeting.label) { label -> onUpdate { it.copy(companion = it.companion.copy(meeting = meetings.first { m -> m.label == label })) } }
        Text(person.meeting.description, style = Os.body, color = Os.text)
    }
    val portrait = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadCompanionPortrait(uri)
    }
    Column(Modifier.fillMaxWidth().testTag("companion_form"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OsSection("Zur Person")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Os.l), verticalAlignment = Alignment.CenterVertically) {
            DraftPortrait(person, 104)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Os.s)) {
                PremiumTextField(firstName, { firstName = it.take(40); updateName() }, "Vorname")
                PremiumTextField(lastName, { lastName = it.take(40); updateName() }, "Nachname")
            }
        }
        val gender = CharacterGrammar.fromGender(person.gender)
        FilterLine(CharacterGender.entries.map { it.label }, gender.label) { label ->
            val choice = CharacterGender.entries.first { it.label == label }
            edit { it.copy(gender = choice.label, pronouns = choice.pronouns) }
        }
        AgeField("Alter", "companion_age", person.age.takeIf { it > 0 }, null, listOf(16, 19, 24, 30, 45),
            if (person.age in 16..80) null else "Wähle ein Alter zwischen 16 und 80 Jahren.", null, "Zum Kampagnenbeginn") { value ->
            edit { it.copy(age = value ?: 0) }
        }
        FaceChooser(person.gender) { model.choosePortrait(it, companion = true) }
        Row { TextButton({ portrait.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentPadding = PaddingValues(end = Os.l)) { Text(if (person.portrait != null) "Eigenes Bild ersetzen" else "Eigenes Bild importieren") }
            if (person.portrait != null) TextButton(model::clearCompanionPortrait) { Text("Bild entfernen") } }
        CompanionNotes(draft)
    }
    FirstDayPreview(draft)
    Disclosure("Erweitert", "${person.career.label} · ${person.grade.label} · ${person.nature.label}", "companion_advanced") {
        CompanionDetails(model, draft, onUpdate)
    }
}

/** The first day as it will really happen, built from the same rules that will begin it. */
@Composable
internal fun FirstDayPreview(draft: OriginDraft) {
    val key = DayOne.key(draft); var shown by remember { mutableStateOf<DayOne.Preview?>(null) }; var ready by remember { mutableStateOf(false) }
    LaunchedEffect(key) { ready = false; kotlinx.coroutines.delay(220); shown = aside(kotlinx.coroutines.Dispatchers.Default) { DayOne.of(key) }; ready = true }
    Column(Modifier.fillMaxWidth().testTag("day_one"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        OsSection("So beginnt dein erster Tag", note = shown?.place)
        val view = shown?.named(draft.companion.name.takeIf { draft.circle == CircleMode.PARTNER }.orEmpty(), draft.name)
        if (view == null) { Caption(if (ready) "Die Angaben passen noch nicht zusammen. Den Grund findest du oben." else "Der erste Tag wird vorbereitet …"); return@Column }
        DayLine(view.scenes.mapIndexed { i, s -> Slot("${i + 1}", s.title, "${s.time}: ${s.text}", "day_one_$i", tint = if (i == 0) Republic.Blue else null) })
        FactLine("Zu finden unter", view.seen.joinToString())
        FactLine("Sofort möglich", view.next.joinToString())
    }
}

private fun CompanionRole.scene(): AssetId = when (this) { CompanionRole.PADAWAN -> AssetId("scene.quarters-jedi"); CompanionRole.COMMANDER -> SceneArt.Bridge; CompanionRole.COLLEAGUE -> SceneArt.Briefing; CompanionRole.FRIEND -> AssetId("scene.quarters-civil")
    CompanionRole.INDEPENDENT -> SceneArt.Arrival; CompanionRole.ENEMY -> SceneArt.Orbit; CompanionRole.CAPTIVE -> SceneArt.Council; CompanionRole.NONE -> AssetId("scene.quarters-cabin") }
private val roleGroups = listOf("Vom ersten Tag an im Dienst" to listOf(CompanionRole.PADAWAN, CompanionRole.COMMANDER, CompanionRole.COLLEAGUE), "Mit eigenem Leben" to listOf(CompanionRole.FRIEND, CompanionRole.INDEPENDENT),
    "Von der anderen Seite" to listOf(CompanionRole.ENEMY, CompanionRole.CAPTIVE), "Allein" to listOf(CompanionRole.NONE))

/** The central choice. Once made it stands alone with its scene until the player wants to change it. What the own figure cannot offer is explained, never silently missing. */
@Composable
private fun RoleCards(draft: OriginDraft, role: CompanionRole, choosing: Boolean, change: () -> Unit, choose: (CompanionRole) -> Unit) {
    val basis = remember(draft.template, draft.track, draft.choices, draft.age, draft.homeworldId) { CompanionRole.entries.associateWith { CompanionRoles.fit(draft, it) } }
    @Composable fun card(value: CompanionRole, onClick: () -> Unit) {
        val active = value == role; val fit = basis.getValue(value); val (title, text) = CompanionRoles.card(draft, value)
        Path(title, if (fit is CompanionRoles.Fit.Later) fit.reason else text, active, Modifier.testTag("role_${value.name}"),
            state = when { active && !choosing -> "Ändern"; fit is CompanionRoles.Fit.Later -> "Nur vormerken"; value.official -> "Offiziell"; else -> null },
            tint = if (active && !choosing) Republic.Blue else if (fit is CompanionRoles.Fit.Later) Republic.Amber else Republic.Mint, media = { PlaceBackdrop(value.scene(), Republic.Metal) }, onClick = onClick)
    }
    Column(Modifier.testTag("companion_roles"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        if (!choosing) card(role, change)
        else roleGroups.forEach { (name, roles) -> val open = roles.filter { basis.getValue(it) !is CompanionRoles.Fit.No }
            if (open.isNotEmpty()) { Overline(name, modifier = Modifier.padding(top = Os.m)); open.forEach { value -> card(value) { choose(value) } } } }
        // The own figure can still change after the role was chosen. Then the reason and a way out stand right here.
        val broken = basis.getValue(role) as? CompanionRoles.Fit.No
        if (!choosing && broken != null) {
            Caption(broken.reason, Modifier.testTag("role_problem"), color = Republic.Amber)
            SecondaryAction("Stattdessen: ${broken.instead.label}", { choose(broken.instead) }, Modifier.fillMaxWidth().testTag("role_instead"))
        }
        val closed = basis.filterValues { it is CompanionRoles.Fit.No }
        if (choosing && closed.isNotEmpty()) Disclosure("Mit deiner Startfigur nicht möglich", closed.keys.joinToString { it.label }, "roles_closed") {
            closed.forEach { (value, fit) -> Text(value.label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper); Caption((fit as CompanionRoles.Fit.No).reason) }
        }
    }
}

/** The same picture the campaign will show: an own one, or the general one of career and gender. */
@Composable
internal fun DraftPortrait(person: CompanionDraft, size: Int) {
    val rank = person.grade.rank.orEmpty()
    val art = remember(person.gender, person.career, rank) {
        PortraitAssignments.initial(Person(Encounters.companion, person.name.ifBlank { "?" }, EntityId(person.homeworldId), person.age, person.pronouns, "", EntityId(person.career.faction), gender = person.gender),
            when (person.career.faction) { "faction.cis" -> Allegiance.SEPARATIST; "faction.neutral" -> Allegiance.NEUTRAL; else -> Allegiance.REPUBLIC },
            if (rank.startsWith("rank.navy")) ServiceTrack.NAVY else if (rank.startsWith("rank.army")) ServiceTrack.ARMY else null)
    }
    if (person.portrait != null || art == null) Portrait(person.portrait, person.name.ifBlank { "?" }, size, Republic.Blue)
    else ascendancy.app.art.Artwork(art, Modifier.size(size.dp).clip(androidx.compose.foundation.shape.CircleShape).border(1.25.dp, Republic.Blue.copy(alpha = 0.65f), androidx.compose.foundation.shape.CircleShape),
        description = "Symbolbild", variant = "thumbnail", fallback = { Portrait(null, person.name.ifBlank { "?" }, size, Republic.Blue) })
}

/** Pictures of invented people that come with the game. Those that fit the chosen gender come first, all of them can be taken. */
@Composable
internal fun FaceChooser(gender: String, modifier: Modifier = Modifier, choose: (AssetId) -> Unit) {
    val wanted = when (CharacterGrammar.fromGender(gender)) { CharacterGender.FEMALE -> "female"; CharacterGender.MALE -> "male"; else -> null }
    val faces = remember(wanted) { PortraitAssignments.faces.filter { it.own }.sortedBy { if (it.gender == wanted) 0 else 1 } }
    Column(modifier.testTag("face_chooser"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Caption("Vorlagen: erfundene Personen, die zum Spiel gehören.")
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(faces.size, key = { faces[it].key }) { i -> val face = faces[i]
                val look = "${if (face.gender == "female") "Frau" else "Mann"}, etwa ${face.age} Jahre, " + when (face.group) { "navy" -> "Flottenuniform"; "army" -> "Heeresuniform"; "cis" -> "dunkle Uniform"; "jedi" -> "Robe"; else -> "Zivilkleidung" }
                ascendancy.app.art.Artwork(face.id, Modifier.size(72.dp).clip(androidx.compose.foundation.shape.CircleShape).border(1.dp, Republic.Edge, androidx.compose.foundation.shape.CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Übernehmen") { choose(face.id) }
                    // The name stands on the button itself, so that it is there while the picture is still loading.
                    .semantics { contentDescription = look }.testTag("face_${face.key}"), description = null, variant = "thumbnail")
            }
        }
    }
}

@Composable
private fun PictureRow(present: Boolean, name: String, preview: @Composable () -> Unit, pick: () -> Unit, clear: () -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        preview()
        Column {
            TextButton(pick) { Text(if (present) "$name ersetzen" else "$name importieren (optional)") }
            if (present) TextButton(clear) { Text("$name entfernen") }
        }
    }

/** Fine tuning. Every choice goes through [CompanionRoles.settle], so that career, rank, post and meeting always fit together. */
@Composable
private fun CompanionDetails(model: CampaignViewModel, draft: OriginDraft, onUpdate: ((OriginDraft) -> OriginDraft) -> Unit) {
    val person = draft.companion
    fun edit(change: (CompanionDraft) -> CompanionDraft) = onUpdate { CompanionRoles.settle(it.copy(companion = change(it.companion))) }
    val fullBody = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadCompanionPortrait(uri, fullBody = true)
    }
    Eyebrow("WESEN")
    FilterLine(CompanionNature.entries.map { it.label }, person.nature.label) { label -> edit { it.copy(nature = CompanionNature.entries.first { n -> n.label == label }) } }
    Eyebrow("STÄRKE")
    FilterLine(Skill.entries.map { it.label }, person.strength.label) { label -> edit { it.copy(strength = Skill.entries.first { s -> s.label == label }) } }
    Eyebrow("ZIEL")
    val goals = mapOf(GoalKind.CONNECTION to "Menschen nah sein", GoalKind.ADVANCE to "Aufsteigen", GoalKind.TRAIN to "Sich verbessern")
    FilterLine(goals.values.toList(), goals.getValue(person.goal)) { label -> edit { it.copy(goal = goals.entries.first { g -> g.value == label }.key) } }
    val worlds = remember(draft.homeworldId, draft.template, person.homeworldId) {
        val own = draft.startFile().homeworldId.value
        val defaults = listOf("corellia", "naboo", "coruscant", "kuat", "chandrila", "alderaan", "ryloth", "vulpter")
        (listOf(own, person.homeworldId) + defaults.map { "system.$it" }).distinct().mapNotNull { id -> OpeningScenario.systems.find { it.id.value == id } }
    }
    Eyebrow("HEIMATWELT")
    FilterLine(worlds.map { it.name }, worlds.find { it.id.value == person.homeworldId }?.name.orEmpty()) { name -> edit { it.copy(homeworldId = worlds.first { w -> w.name == name }.id.value) } }

    val factions = mapOf("faction.republic" to "Republik", "faction.neutral" to "Neutral", "faction.cis" to "Separatisten")
    Eyebrow("FRAKTION")
    FilterLine(factions.values.toList(), factions.getValue(person.career.faction)) { label ->
        val faction = factions.entries.first { it.value == label }.key
        if (faction != person.career.faction) edit { it.copy(career = CompanionCareer.entries.first { c -> c.faction == faction }, rank = null) }
    }
    val careers = CompanionCareer.entries.filter { it.faction == person.career.faction }
    Eyebrow("LAUFBAHN UND RANG")
    FilterLine(careers.map { it.label }, person.career.label) { label ->
        val chosen = careers.first { it.label == label }
        if (chosen != person.career) edit { it.copy(career = chosen, rank = null) }
    }
    FilterLine(person.career.grades.map { it.label }, person.grade.label) { label -> edit { it.copy(rank = person.career.grades.first { g -> g.label == label }.rank) } }
    Eyebrow("AUFGABE BEIM START")
    val available = remember(draft) { ServicePosting.entries.associateWith { Encounters.posting(draft, it) } }
    val choices = available.filterValues { it !is Encounters.Availability.No }.keys
    FilterLine(choices.map { it.label }, person.posting.label) { label ->
        val posting = choices.first { it.label == label }
        edit { it.copy(posting = posting, meeting = if (it.meeting in setOf(MeetingKind.CHANCE, MeetingKind.ENEMY)) MeetingKind.BRIEFING else it.meeting) }
    }
    Caption((available.getValue(person.posting) as? Encounters.Availability.Later)?.reason ?: person.posting.description)
    PictureRow(person.fullBody != null, "Ganzkörperbild", { person.fullBody?.let { FullBodyImage(it, person.name, Modifier.width(80.dp)) } },
        { fullBody.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, model::clearCompanionFullBody)
    Caption("Bilder bleiben auf diesem Gerät.")
    OutlinedTextField(person.note, { value -> edit { it.copy(note = value.take(400)) } }, Modifier.fillMaxWidth(), label = { Text("Vorgeschichte (optional)") })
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
internal fun BoardAction(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    val aboard = world.player.aboard == fleet.id
    val obstacle = TravelRules.board(world, world.playerId, if (aboard) null else fleet.id)
    SecondaryAction(if (aboard) "Von Bord gehen" else "An Bord gehen",
        { model.submit { id, actor -> SocietyOrder.Board(id, actor, if (aboard) null else fleet.id) } },
        Modifier.fillMaxWidth().testTag("board"), Glyphs.Ship, obstacle == null && !model.busy, obstacle?.let(::travelText))
    Caption(if (aboard) "Du reist mit diesem Verband und kannst seine Gefechte selbst führen."
        else "Nur an Bord oder im selben System kannst du ein Gefecht selbst führen.")
}

@Composable
internal fun FleetStaffSection(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    if (!world.canCommand(world.playerId, fleet)) return
    var sheet by rememberSaveable(fleet.id.value) { mutableStateOf(false) }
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
            "Vertrauen: ${bondWord(0, bond.trust)}").joinToString(" · "),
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
    val boarding = fleet != null && world.player.aboard != fleet.id && TravelRules.board(world, world.playerId, fleet.id) == null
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
                // What is missing is ordered where the unit is looked after, one touch from here.
                else (fleet?.let { "Verband öffnen" to Detail(DetailKind.FLEET, it.id) } ?: job.unit?.let { "Truppe öffnen" to Detail(DetailKind.FORMATION, it) })?.let { (word, page) -> LeadAction(leads, word, { open(page) }, full.testTag("duty_unit"), Glyphs.ChevronRight) }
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
                if (boarding) SecondaryAction("Vorher selbst an Bord gehen", { model.submit { id, actor -> SocietyOrder.Board(id, actor, fleet!!.id) } }, full.testTag("duty_board"), Glyphs.Ship)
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
            key(world.hour) { val ready = step.kind != StepKind.READY || DutyNeeds.of(world, job).isEmpty()
                LeadAction(leads && ready && battle == null, "Zeit weiterlaufen lassen", { model.nextDuty(hours) }, modifier.testTag("duty_time"), Glyphs.FastForward, enabled = !model.busy)
                Caption("Höchstens ${duration(hours.toLong())}. Bei wichtigen Ereignissen hält die Zeit von selbst an.") }
    }
}

private fun outlook(score: Int) = when {
    score >= 12 -> "gute Aussicht"
    score >= 0 -> "machbar"
    score >= -8 -> "heikel"
    else -> "riskant"
}

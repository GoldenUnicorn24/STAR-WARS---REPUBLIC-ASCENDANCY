package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.model.assignment.AssignmentStatus
import ascendancy.model.assignment.statusIn
import ascendancy.simulation.*

@Composable
internal fun AssignmentRows(world: WorldState, subject: EntityId, open: (Detail) -> Unit, document: Boolean = true) {
    val assignments = world.officialAssignments.filter { subject == it.playerId || subject == it.companionId }
    if (assignments.isEmpty()) return
    OsSection("Offizielle Zuteilung")
    assignments.forEach { assignment ->
        val other = if (subject == assignment.playerId) assignment.companionId else assignment.playerId
        val person = world.peopleById[other] ?: return@forEach
        val state = when (assignment.statusIn(world)) {
            AssignmentStatus.ACTIVE -> "Aktiv"
            AssignmentStatus.COMPLETED -> "Abgeschlossen"
            AssignmentStatus.TRANSFERRED -> "Versetzt"
            AssignmentStatus.TERMINATED -> "Beendet"
        }
        OsRow(
            person.name, "${world.assignedRole(assignment)} · ${assignment.assigningInstitution} · Tag ${assignment.assignedDay + 1}",
            Modifier.testTag("official_assignment"), state = state, lead = { PersonPortrait(world, other, 40) },
        ) { open(Detail(DetailKind.PERSON, other)) }
        // The document speaks to the player. In the file of the companion the bare facts are enough.
        if (document && subject == assignment.playerId) assignment.notes?.let { Caption(it) }
    }
}

@Composable
internal fun ScheduledMissionRows(world: WorldState, open: (Detail) -> Unit) {
    if (world.scheduledHoloMissions.isEmpty()) return
    OsSection("Geplante Flotteneinsätze")
    world.scheduledHoloMissions.sortedBy { it.hour }.forEach { mission ->
        OsRow("${mission.mission.label} · ${world.system(mission.systemId).name}",
            "${world.fleetsById[mission.fleetId]?.name ?: "Verband nicht mehr verfügbar"} · ${ChatDesk.moment(world, mission.hour)}",
            Modifier.testTag("planned_holo_mission"), lead = { Icon(Glyphs.Sensors, null, tint = Os.action) }) {
            open(Detail(DetailKind.CHAT, mission.chatId))
        }
    }
}

internal fun roomArt(kind: PersonalQuarters.Kind) = AssetId(when (kind) {
    PersonalQuarters.Kind.CABIN -> "scene.quarters-cabin"
    PersonalQuarters.Kind.JEDI -> "scene.quarters-jedi"
    PersonalQuarters.Kind.COMMAND -> "scene.quarters-command"
    PersonalQuarters.Kind.BARRACKS -> "scene.quarters-barracks"
    PersonalQuarters.Kind.CIVIL -> "scene.quarters-civil"
})

/**
 * The private side of the life: the room, the people one lives with or meets, what is agreed, what was left of the last evenings. No percent anywhere.
 * Everything stands on the same rules the conversations use, so an evening that was arranged here appears in the chat and in the day.
 */
@Composable
internal fun QuartersFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val player = world.player; val room = PersonalQuarters.current(world, player.id); val home = world.home
    var part by rememberSaveable { mutableStateOf("") }
    if (room == null) {
        EmptyStatePanel(Glyphs.Badge, "Quartier nicht erreichbar", "Während einer zivilen Reise oder Gefangenschaft steht kein persönliches Quartier zur Verfügung.")
        return
    }
    val block = PersonalQuarters.restBlock(world, player.id); val partner = world.partnerOf(player.id); val lives = home.household?.let { world.peopleById[it.personId] }
    val mood = NpcDay.state(world, player.id)
    Column(Modifier.fillMaxWidth().testTag("quarters"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
        Focus(if (home.residence != null && HomeDesk.atHome(world)) "Zuhause · ${world.system(player.locationId).name}" else "Unterkunft · ${world.system(player.locationId).name}", room.name, Modifier.bleed(top = Os.l), height = 268.dp,
            // Always a room, never the view from orbit. A cabin without its own picture shows the general one.
            media = { Artwork(home.residence?.takeIf { HomeDesk.atHome(world) }?.let { ordered("scene.home-${it.kind.name.lowercase()}", null) } ?: roomArt(room.kind), Modifier.matchParentSize()) }) {
            Text(listOfNotNull(when { player.condition.stress >= 70 -> "Du bist erschöpft."; player.condition.stress >= 40 -> "Der Dienst steckt dir in den Knochen."; else -> "Du bist ausgeruht." },
                lives?.let { "Du wohnst hier mit ${it.name.substringBefore(' ')}." }, home.residence?.takeIf { it.owing }?.let { "Die Miete ist überfällig." }, mood?.takeIf { it.feeling == NpcDay.Feeling.WORRIED }?.why?.replaceFirstChar { it.uppercase() }).joinToString(" "), style = MaterialTheme.typography.bodyLarge, color = Os.text)
            LeadAction(part.isEmpty(), "Ausruhen", { model.submit { id, actor -> SocietyOrder.Rest(id, actor) } }, Modifier.fillMaxWidth().testTag("quarters_rest"), enabled = !model.busy && block == null)
            Caption(block?.let(::rejectionText) ?: "Nimmt dir einen guten Teil der Müdigkeit. Danach erst nach einem Tag wieder, wie beim Training.")
        }
        Deeds(listOf(
            Deed("Einladen", Glyphs.PersonAdd, "home_invite", true) { part = if (part == "invite") "" else "invite" },
            Deed("Wohnen", Glyphs.Home, "home_place", true) { part = if (part == "place") "" else "place" },
            Deed("Vorhaben", Glyphs.Construction, "home_plans", true) { part = if (part == "plans") "" else "plans" },
            Deed("Nachrichten", Glyphs.Article, "home_mail", true) { open(Detail(DetailKind.QUARTERS_CHATS)) }))
        when (part) { "invite" -> InvitePanel(world, model) { part = "" }; "place" -> PlacePanel(world, model); "plans" -> PlansPanel(world, model) }
        PlanPreview(world, model, open, 4, "Verabredet", setOf(DayPlanner.Source.PRIVATE))
        val near = remember(world) { (listOfNotNull(partner?.id, lives?.id, Encounters.companion.takeIf { it in world.peopleById }) + world.relationshipsByPerson[player.id].orEmpty().filter { it.types.any { t -> t in setOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.FAMILY) } }.sortedByDescending { it.trust + it.sympathy }.map { it.to })
            .distinct().filter { it !in world.unmet }.mapNotNull { world.peopleById[it] }.take(4) }
        if (near.isNotEmpty()) Column { OsSection("Wer dir nahesteht"); near.forEach { SideRow(world, it, open) } }
        val moments = home.moments.asReversed()
        Column(Modifier.testTag("home_moments")) {
            OsSection("Was geblieben ist", note = if (moments.isEmpty()) null else if (moments.size == 1) "1 Abend" else "${moments.size} Abende")
            if (moments.isEmpty()) Caption("Noch nichts. Lade jemanden ein, die Abende sammeln sich hier von selbst.")
            moments.take(6).forEach { m -> MomentRow(world, m, open) }
        }
        ScheduledMissionRows(world, open)
        FileLink("Training planen", "Fähigkeiten und verfügbare Übungen", Glyphs.TrendingUp) { open(Detail(DetailKind.PERSON, player.id, EntityId("tab.skills"))) }
    }
}

internal fun MomentMood.tint() = when (this) { MomentMood.SPECIAL -> Republic.Rose; MomentMood.GOOD -> Os.good; MomentMood.PLAIN -> Os.quiet; MomentMood.MISSED -> Os.warning }

/** One evening: with whom, where, how it was, and the sentence that is left of it. */
@Composable
internal fun MomentRow(world: WorldState, m: SharedMoment, open: (Detail) -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(Detail(DetailKind.PERSON, m.personId)) }.testTag("moment_${m.hour}").padding(vertical = Os.m), horizontalArrangement = Arrangement.spacedBy(Os.m)) {
    // Who was there matters more than the table. The picture of the evening stands behind the face, not in its place.
    val mealArt = if (m.activity == Leisure.MEAL) ordered("scene.evening-out", null) else null
    Box(Modifier.width(if (mealArt != null) 84.dp else 44.dp), contentAlignment = Alignment.BottomStart) {
        if (mealArt != null) Artwork(mealArt, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(Republic.SmallCorner).testTag("moment_meal_art"))
        PersonPortrait(world, m.personId, if (mealArt != null) 32 else 44)
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(m.note, style = MaterialTheme.typography.bodyLarge, color = Os.text)
        Text(listOfNotNull(world.peopleById[m.personId]?.name?.substringBefore(' '), m.activity?.label, world.systemsById[m.systemId]?.name, galacticDate(m.hour)).joinToString(" · "), style = Os.note, color = Os.quiet)
        Presence(m.mood.label, m.mood.tint())
    }
}

/** With whom, what, when. The answer is not known before it is asked, only what stands in the way of asking. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun InvitePanel(world: WorldState, model: CampaignViewModel, person: EntityId? = null, done: () -> Unit = {}) {
    val people = remember(world) { world.relationshipsByPerson[world.playerId].orEmpty().filter { it.to !in world.unmet && world.together(world.playerId, it.to) && it.to !in world.captivity }.sortedByDescending { it.sympathy + it.affection + it.trust }.mapNotNull { world.peopleById[it.to] }.take(8) }
    var who by rememberSaveable { mutableStateOf(person?.value ?: people.firstOrNull()?.id?.value.orEmpty()) }
    val guest = world.peopleById[EntityId(who)]
    // The panel opens below the row of ways. The page moves so that its button is in view as well.
    val whole = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }; LaunchedEffect(Unit) { kotlinx.coroutines.delay(60); whole.bringIntoView() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(whole).testTag("invite_panel"), verticalArrangement = Arrangement.spacedBy(Os.m)) {
        OsSection("Zeit miteinander")
        if (person == null) { if (people.isEmpty()) { Caption("Zurzeit ist niemand hier, den du kennst. Einladen kannst du, wer im selben System ist."); return@Column }
            FilterLine(people.map { it.name }, guest?.name.orEmpty()) { name -> who = people.first { it.name == name }.id.value } }
        if (guest == null) return@Column
        val known = world.home.known[guest.id].orEmpty(); val options = remember(world, guest.id) { HomeDesk.activities(world, guest.id) }
        Caption(if (known.isEmpty()) "Was ${guest.name.substringBefore(' ')} mag, findest du heraus, wenn ihr Zeit miteinander verbringt." else "${guest.name.substringBefore(' ')} mag: ${known.joinToString { it.label }}.")
        var what by rememberSaveable(who) { mutableStateOf(options.first().name) }; val leisure = options.find { it.name == what } ?: options.first()
        FilterLine(options.map { it.label }, leisure.label) { label -> what = options.first { it.label == label }.name }
        val mealArt = if (leisure == Leisure.MEAL) ordered("scene.evening-out", null) else null
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
            if (mealArt != null) Artwork(mealArt, Modifier.width(80.dp).aspectRatio(16f / 9f).testTag("invite_meal_art"))
            Text(leisure.text + if (leisure.cost > 0) " Kostet dich ${leisure.cost} Credits." else " Kostet nichts.", Modifier.weight(1f), style = Os.body, color = Os.quiet)
        }
        val today = world.hour / 24 * 24; val times = remember(world, who) { (listOf(today + 19, today + 24 + 19, today + 48 + 14, today + 72 + 19) + listOfNotNull(NpcDay.nextFree(world, guest, world.hour + 2))).filter { it >= world.hour + 1 }.distinct().sorted().take(4) }
        var at by rememberSaveable(who) { mutableStateOf(0) }; val hour = times.getOrElse(at) { times.first() }
        FilterLine(times.map { ChatDesk.moment(world, it) }, ChatDesk.moment(world, hour)) { label -> at = times.indexOfFirst { ChatDesk.moment(world, it) == label } }
        val stop = remember(world, guest.id, leisure, hour) { HomeDesk.inviteBlock(world, guest.id, leisure, hour) }
        PrimaryAction("${guest.name.substringBefore(' ')} fragen", { model.submit { id, actor -> HomeOrder.Invite(id, actor, guest.id, leisure, hour) }; done() }, Modifier.fillMaxWidth().testTag("invite_send"), Glyphs.Article, stop == null && !model.busy, stop)
        Caption("Die Antwort steht in eurer Unterhaltung. Sie kann auch nein lauten oder etwas anderes vorschlagen.")
    }
}

/** Where one lives, what it costs and with whom. */
@Composable
private fun PlacePanel(world: WorldState, model: CampaignViewModel) = Column(Modifier.fillMaxWidth().testTag("place_panel"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
    val now = world.home.residence; val lives = world.home.household?.let { world.peopleById[it.personId] }; val partner = world.partnerOf(world.playerId)
    OsSection("Wohnen", note = "${number(world.accounts.find { it.id == world.player.accountId }?.balance?.credits ?: 0)} Credits privat")
    Caption(if (now == null) "Der Dienst stellt dir überall eine Unterkunft. Etwas Eigenes bezahlst du selbst, alle dreißig Tage. Beim Einzug sind zwei Mieten fällig." else "${now.kind.label} auf ${world.system(now.systemId).name}, seit ${galacticDate(now.sinceHour).substringBeforeLast(" · ")}. Nächste Miete am ${timestamp(now.paidUntil).substringBefore(" · ")}")
    HomeKind.entries.forEach { kind -> val stop = remember(world, kind) { HomeDesk.block(world, kind) }; val here = (now?.kind ?: HomeKind.SERVICE) == kind && (now == null || now.systemId == world.player.locationId)
        Path(kind.label, if (here) kind.text else stop ?: kind.text, here, Modifier.testTag("home_${kind.name}"), state = if (here) null else if (kind.rent == 0L) "frei" else "${kind.rent} Cr", tint = if (stop == null) Os.quiet else Os.faint, enabled = (here || stop == null) && !model.busy) {
            if (!here) model.submit { id, actor -> HomeOrder.Move(id, actor, kind) } } }
    if (lives != null) { FactLine("Mitbewohner", lives.name); QuietAction("Auszug besprechen", !model.busy, Modifier.testTag("home_part")) { model.submit { id, actor -> HomeOrder.Part(id, actor, lives.id, false) } } }
    else if (partner != null) { val stop = remember(world) { HomeDesk.togetherBlock(world, partner.id) }
        SecondaryAction("${partner.name.substringBefore(' ')} fragen, ob ihr zusammenzieht", { model.submit { id, actor -> HomeOrder.LiveTogether(id, actor, partner.id) } }, Modifier.fillMaxWidth().testTag("home_together"), Glyphs.Heart, stop == null && !model.busy, stop) }
}

/** The plans of a shared home, and what the others want for themselves. */
@Composable
private fun PlansPanel(world: WorldState, model: CampaignViewModel) = Column(Modifier.fillMaxWidth().testTag("plans_panel"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
    val h = world.home.household
    OsSection("Gemeinsame Vorhaben")
    h?.plan?.let { p -> Text(p.plan.label, style = Os.title, color = Os.text); Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(p.plan.evenings) { i -> Box(Modifier.weight(1f).height(3.dp).background(if (i < p.evenings) Republic.Rose else Os.line)) } }
        Caption("${p.evenings} von ${p.plan.evenings} Abenden. Es geht weiter, wenn ihr Zeit miteinander verbringt.") }
    if (h == null) Caption("Ein Vorhaben für zwei braucht ein gemeinsames Zuhause.")
    else HomePlan.entries.filter { it != h.plan?.plan }.forEach { plan -> val stop = remember(world, plan) { if (h.has(plan)) null else HomeDesk.planBlock(world, plan) ?: HomeDesk.agrees(world, plan) }
        if (h.has(plan)) FactLine(plan.label, "Geschafft", tint = Os.good)
        else Path(plan.label, stop ?: "${plan.text} ${plan.evenings} Abende.", false, Modifier.testTag("plan_home_${plan.name}"), state = "${plan.credits} Cr", tint = Os.quiet, enabled = stop == null && !model.busy) { model.submit { id, actor -> HomeOrder.Plan(id, actor, plan) } } }
    val aims = world.home.aspirations.filter { it.open && it.personId !in world.unmet && world.relationshipsByPerson[world.playerId].orEmpty().any { r -> r.to == it.personId } }
    if (aims.isNotEmpty()) { OsSection("Was andere vorhaben"); aims.take(5).forEach { AimRow(world, it, model) } }
}

/** What somebody wants for themselves, how it goes, and whether help would be welcome. */
@Composable
internal fun AimRow(world: WorldState, a: Aspiration, model: CampaignViewModel) { val p = world.peopleById[a.personId] ?: return; val stop = remember(world, a) { HomeDesk.helpBlock(world, a.personId) }
    Row(Modifier.fillMaxWidth().padding(vertical = Os.s).testTag("aim_${a.personId.value}"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
        PersonPortrait(world, p.id, 44)
        Column(Modifier.weight(1f)) { Text("${p.name.substringBefore(' ')} will ${a.kind.label}", style = MaterialTheme.typography.titleSmall, color = Os.text)
            Text(when { a.stalled >= 2 -> "Kommt nicht weiter."; a.progress >= 75 -> "Fast geschafft."; a.progress >= 40 -> "Es geht voran."; else -> "Hat gerade angefangen." } + if (stop != null) " $stop" else "", style = Os.note, color = if (a.stalled >= 2) Os.warning else Os.quiet) }
        if (stop == null) TextButton({ model.submit { id, actor -> HomeOrder.Encourage(id, actor, p.id) } }, Modifier.heightIn(min = 48.dp).testTag("aim_help"), enabled = !model.busy) { Text("Helfen") }
    }
}

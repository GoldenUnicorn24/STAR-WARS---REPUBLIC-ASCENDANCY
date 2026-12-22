@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ascendancy.app.ui

import ascendancy.simulation.StaffDesk
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.DutyDesk
import ascendancy.simulation.DutyAction
import ascendancy.simulation.SocietyOrder
import ascendancy.simulation.CommandDesk

// "Lage" says what the first page answers, and it is short enough for all six on one line.
private val commandTabs = listOf("Lage", "Stab", "Einsätze", "Flotten", "Truppen", "Produktion")

/** Dienst for everyone, Kommando for those with a mandate. One row of registers, and each of them keeps its search, its filter and its place. */
@Composable
internal fun Manage(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var manageTab by rememberSaveable { mutableStateOf("Lage") }
    val duties = remember(world) { world.responsibilities(world.playerId) }
    val military = duties.any { it.military }
    val fleetState = rememberSaveable(saver = RegisterState.Saver) { RegisterState() }
    val troopState = rememberSaveable(saver = RegisterState.Saver) { RegisterState() }
    val places = rememberSaveableStateHolder()
    // Several offices with a command: look at one of them or at all. This filters the view and changes no right.
    var office by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Republic.Inset)) {
            SubNavigation(commandTabs, manageTab, { manageTab = it })
        }
        RepublicHairline()
        places.SaveableStateProvider(manageTab) { CampaignList(Modifier.weight(1f)) {
            when (manageTab) {
                "Stab" -> staffRegister(world, open)
                "Flotten" -> fleetRegister(world, fleetState, model, military, open)
                "Truppen" -> troopRegister(world, troopState, model, open)
                "Produktion" -> productionRegister(world, model, open)
                "Einsätze" -> operationsRegister(world, open)
                else -> overview(world, duties, military, duties.find { it.post.id.value == office && it.military }, { office = it }, open) { tab, what -> if (what != null) fleetState.what = what; manageTab = tab }
            }
        } }
    }
}

/** What the player answers for, what needs attention, and the shortest way to it. */
private fun LazyListScope.overview(world: WorldState, duties: List<Responsibility>, military: Boolean, office: Responsibility?, choose: (String?) -> Unit, open: (Detail) -> Unit, show: (String, String?) -> Unit) {
    val fleets = world.fleets.filter { world.canCommand(world.playerId, it) && (office == null || office.fleets.any { f -> f.id == it.id }) }
    val troops = world.groundFormations.filter { world.canCommandGround(world.playerId, it) && (office == null || office.formations.any { f -> f.id == it.id }) }
    val posts = duties.filter { it.military }
    val ships = fleets.filter { world.attended(it) }.ifEmpty { fleets }.flatMap { world.shipsByFleet[it.id].orEmpty() }
    item(key = "head") {
        Column(verticalArrangement = Arrangement.spacedBy(Os.m)) {
            val seat = posts.firstOrNull()?.post
            Stage(seat?.let { world.organizationsById[it.organizationId]?.name }, if (military) "Kommando" else "Dienst", Modifier.bleed(top = 16.dp),
                seat?.name ?: world.player.duty, height = 132.dp, lead = seat?.let { world.organizationsById[it.organizationId] }?.let { org -> { OrganizationEmblem(org, world, size = 52) } },
                media = { CommandBackdrop(world) })
            if (!military) Caption("Du hast keine Befehlsgewalt. Flotten, Truppen und Werften kannst du in den Registern einsehen.")
            if (posts.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PremiumFilterChip("Alle Ämter", office == null, { choose(null) }, Modifier.testTag("office_all"))
                posts.forEach { PremiumFilterChip(it.post.name, office == it, { choose(it.post.id.value) }, Modifier.testTag("office_pick_${it.post.id.value}")) }
            }
            if (ships.isNotEmpty()) KeyFigures(listOf(
                Triple("Bereitschaft", "${ships.sumOf { it.readiness } / ships.size} %", Os.condition(ships.sumOf { it.readiness } / ships.size)),
                Triple(if (ships.size == 1) "Schiff" else "Schiffe", "${ships.size}", Os.text),
                Triple("Soldaten", number(troops.sumOf { it.manpower.toLong() }), Os.text),
                Triple("Credits", number(world.account.balance.credits), Os.text)), Modifier.testTag("command_figures"))
        }
    }
    val alerts = if (military) world.alerts(fleets.filter { world.attended(it) }, ships) else emptyList()
    if (alerts.isNotEmpty()) item(key = "alerts") {
        Column { alerts.forEach { alert -> OsRow(alert.title, alert.note, state = alert.word, tint = alert.tint, lead = { Icon(alert.icon, null, Modifier.size(20.dp), tint = alert.tint) }) { open(alert.file) } } }
    }
    if (military) item(key = "staff_strip") { StaffStrip(world, open) { show("Stab", null) } }
    if (fleets.isNotEmpty()) {
        item(key = "fleets") { OsSection("Deine Verbände", action = "Alle Flotten") { show("Flotten", "Verbände") } }
        val own = fleets.filter { world.attended(it) }.ifEmpty { fleets }
        items(own, key = { it.id.value }) { fleet -> if (fleet.id == own.first().id) FleetBanner(world, fleet) { open(it) } else FleetRow(world, fleet, open) }
        if (own.size < fleets.size) item(key = "fleets_more") { Caption("${fleets.size - own.size} weitere Verbände führen unterstellte Kommandos selbst.") }
    }
    if (world.officialAssignments.isNotEmpty()) item(key = "command_assignments") { Column { AssignmentRows(world, world.playerId, open, document = false) } }
    if (military || world.standingOrders.any { it.grantorId == world.playerId }) item(key = "mandates") {
        val running = world.standingOrders.filter { it.grantorId == world.playerId && it.status == RoutineStatus.ACTIVE }
        OsRow("Delegation", when { running.any { it.scope?.question != null } -> "Eine Vertretung hat eine Rückfrage"; running.isEmpty() -> "Routine an eine Vertretung übergeben"; else -> "${running.size} laufend · ${running.sumOf { it.completed }} Maßnahmen" },
            Modifier.testTag("manage_mandates"), tint = if (running.any { it.scope?.question != null }) Os.warning else Os.quiet, lead = { Icon(Glyphs.Handshake, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.MANDATES)) }
    }
    if (world.custody.any { it.factionId == world.player.factionId || it.holderId == world.player.factionId }) item(key = "custody") {
        val cases = world.custody.filter { it.open && it.factionId == world.player.factionId }
        OsRow("Vermisste und Gefangene", if (cases.isEmpty()) "Keine offenen Fälle" else "${cases.size} offene Fälle · ${number(cases.sumOf { it.men }.toLong())} Personen",
            Modifier.testTag("manage_custody"), lead = { Icon(Glyphs.Badge, null, Modifier.size(22.dp), tint = if (cases.isEmpty()) Os.quiet else Os.warning) }) { open(Detail(DetailKind.CUSTODY)) }
    }
    item(key = "allied") { AlliedCommands(world, open) }
    if (military || world.membershipsByPerson[world.playerId].orEmpty().any { it.organizationId == JointCommand.jediOrder })
        item(key = "areas") { Areas(world, open, show) }
    val yards = world.shipyards.filter { world.canCommission(world.playerId, it) && (office == null || office.yards.any { y -> y.id == it.id }) }
    if (yards.isNotEmpty()) {
        item(key = "yards") { OsSection("Deine Werften", action = "Produktion") { show("Produktion", null) } }
        items(yards, key = { it.id.value }) { yard -> YardRow(world, yard, open) }
    }
    item(key = "offices") { Column { OsSection(if (duties.size > 1) "Deine Ämter" else "Dein Amt"); Offices(world, duties, open) } }
    item(key = "council") { CouncilRow(world, open) }
    item(key = "organizations") {
        OsRow("Organisationen", "${world.organizations.size} Organisationen · ${world.positions.count { it.id !in world.appointmentsByPosition }} offene Dienstposten",
            Modifier.testTag("manage_organizations"), lead = { Icon(Glyphs.AccountTree, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.ORGANIZATIONS)) }
    }
    if (!military) item(key = "vacancies") { Vacancies(world, open) }
    if (military) item(key = "account") { BalanceStrip(world, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }
}

/** The people of the staff in one line, whoever is free first, and the tasks they are on. The register has the rest. */
@Composable
private fun StaffStrip(world: WorldState, open: (Detail) -> Unit, all: () -> Unit) {
    val staff = remember(world) { StaffDesk.staff(world).sortedBy { !StaffDesk.duty(world, it.id).free } }
    val tasks = world.staffTasks.filter { it.running && it.question == null }
    if (staff.isEmpty() && tasks.isEmpty()) return
    Column(Modifier.testTag("staff_strip")) {
        OsSection("Stab", note = "${staff.count { StaffDesk.duty(world, it.id).free }} von ${staff.size} frei", action = "Öffnen", onAction = all)
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            items(staff.size, key = { staff[it].id.value }) { i -> val p = staff[i]; val duty = StaffDesk.duty(world, p.id)
                Column(Modifier.width(72.dp).clickable(role = Role.Button, onClickLabel = "Akte öffnen") { open(Detail(DetailKind.PERSON, p.id)) }.padding(vertical = Os.xs), horizontalAlignment = Alignment.CenterHorizontally) {
                    PersonPortrait(world, p.id, 52)
                    Text(p.name.substringBefore(' '), style = Os.note, color = Os.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (duty.free) "frei" else "im Dienst", style = Os.note, color = if (duty.free) Os.good else Os.warning, maxLines = 1)
                } }
        }
        tasks.take(3).forEach { StaffTaskRow(world, it, open) }
    }
}

private class Alert(val title: String, val note: String, val word: String, val tint: Color, val icon: ImageVector, val file: Detail)

/** Only what somebody has to decide. At most four, the most urgent first. */
private fun WorldState.alerts(fleets: List<Fleet>, ships: List<Ship>): List<Alert> = buildList {
    staffTasks.filter { it.question != null || it.phase == StaffPhase.DEBRIEF }.forEach { add(Alert("${it.kind.label} ${system(it.targetId).name}", it.question?.text ?: "Der Bericht liegt vor. ${peopleById[it.leaderId]?.name.orEmpty()} wartet auf die Nachbesprechung.",
        if (it.question != null) "Entscheiden" else "Besprechen", if (it.question != null) Os.danger else Os.warning, Glyphs.Flag, Detail(DetailKind.STAFF_TASK, it.id))) }
    jointOperations.filter { it.open && it.question != null && it.commanderId == playerId }.forEach { add(Alert(it.name, it.question.orEmpty(), "Entscheiden", Os.danger, Glyphs.Flag, Detail(DetailKind.OPERATION, it.id))) }
    standingOrders.filter { it.grantorId == playerId && it.status == RoutineStatus.ACTIVE && it.scope?.question != null }.forEach { add(Alert("Rückfrage deiner Vertretung", it.scope?.question.orEmpty(), "Antworten", Os.warning, Glyphs.Handshake, Detail(DetailKind.MANDATES))) }
    affairs.filter { (it.step == AffairStep.ASKED || it.step == AffairStep.REVIEW) && !it.kind.personal }.forEach { add(Alert(it.kind.label, "${peopleById[it.personId]?.name}: ${it.reason}", if (it.step == AffairStep.ASKED) "Entscheiden" else "Besprechen", Os.warning, Glyphs.Flag, Detail(DetailKind.AFFAIR, it.id))) }
    battles.filter { b -> fleets.any { activeBattleForFleet(it.id)?.id == b.id } }.forEach { add(Alert("Gefecht über ${system(it.systemId).name}", "Phase ${it.phase.label}. Du kannst selbst führen oder den Stab entscheiden lassen.", "Jetzt", Os.danger, Glyphs.Crosshair, Detail(DetailKind.BATTLE, it.id))) }
    ships.filter { it.condition < 60 || it.systems.weapons < 50 || it.systems.engines < 50 }.let { hurt -> if (hurt.isNotEmpty()) add(Alert(if (hurt.size == 1) "${hurt[0].name} beschädigt" else "${hurt.size} Schiffe beschädigt",
        hurt.minBy { it.condition }.let { "Am schwersten: ${it.name}, Hülle ${it.condition} %" }, "Reparatur", Os.warning, Glyphs.Construction, if (hurt.size == 1) Detail(DetailKind.SHIP, hurt[0].id) else Detail(DetailKind.FLEET, hurt.minBy { it.condition }.fleetId))) }
    ships.filter { it.stock < 40 }.let { low -> if (low.isNotEmpty()) add(Alert("Vorrat knapp", "${low.size} ${if (low.size == 1) "Schiff" else "Schiffe"} unter 40 %", "Versorgen", Os.warning, Glyphs.Fuel, Detail(DetailKind.FLEET, low[0].fleetId))) }
    val posts = applications.filter { a -> positionsById[a.positionId]?.let { hasAuthority(playerId, it.organizationId, Permission.APPOINT) } == true }
    if (posts.isNotEmpty()) add(Alert("${posts.size} ${if (posts.size == 1) "Bewerbung" else "Bewerbungen"}", "Du entscheidest über die Besetzung.", "Offen", Os.action, Glyphs.Badge, Detail(DetailKind.POSITION, posts[0].positionId)))
}.take(4)

/** One line per office, so that rank and limits of two services stay apart. */
@Composable
private fun Offices(world: WorldState, duties: List<Responsibility>, open: (Detail) -> Unit) = Column {
    if (duties.isEmpty()) Caption("Kein aktives Amt. Offene Stellen findest du unter Organisationen.")
    duties.forEach { duty ->
        val org = world.organizationsById[duty.post.organizationId]
        val rank = world.membershipsByPerson[world.playerId].orEmpty().find { it.organizationId == duty.post.organizationId }?.let { world.ranksById[it.rankId] }
        val scope = listOfNotNull(
            duty.fleets.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Flottenverband" else "Flottenverbände"}" },
            duty.formations.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Bodenverband" else "Bodenverbände"}" },
            duty.yards.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Werft" else "Werften"}" },
            duty.facilities.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Ausbildungsanlage" else "Ausbildungsanlagen"}" },
            Finance.limit(world, duty.post)?.let { "bis ${number(it)} Credits je Auftrag" },
        ).joinToString(" · ").ifBlank { "Persönlicher Dienst ohne Befehlsgewalt" }
        RepublicRow(duty.post.name, listOfNotNull(rank?.name, org?.name).joinToString(" · ") + "\n" + scope, Modifier.testTag("office_${duty.post.id.value}"),
            leading = org?.let { { OrganizationEmblem(it, world, size = 40) } }, icon = Glyphs.Badge,
            onClick = { open(Detail(DetailKind.POSITION, duty.post.id)) }, trailing = { RowArrow() })
        RepublicHairline()
    }
}

/** Posts that are free in the organizations the player already belongs to. */
@Composable
private fun Vacancies(world: WorldState, open: (Detail) -> Unit) {
    val own = world.membershipsByPerson[world.playerId].orEmpty().map { it.organizationId }.toSet()
    val free = world.positions.filter { it.organizationId in own && it.id !in world.appointmentsByPosition }
    Column {
        RepublicSectionHeader("Offene Stellen bei dir")
        if (free.isEmpty()) Caption("In deiner Organisation ist derzeit keine Stelle frei.")
        free.take(4).forEach { post ->
            FileLink(post.name, listOfNotNull(world.organizationsById[post.organizationId]?.name, post.requiredRankId?.let { world.ranksById[it]?.name }?.let { "ab $it" }).joinToString(" · "), Glyphs.Badge) {
                open(Detail(DetailKind.POSITION, post.id)) }
        }
    }
}

/** What has no register of its own: order, personnel, supplies and budget. Everything else is one tap away in the row above and is not repeated here. */
@Composable
private fun Areas(world: WorldState, open: (Detail) -> Unit, show: (String, String?) -> Unit) = Column {
    val entries = remember(world) { CommandDesk.entries(world) }
    val extra = entries.filter { it.missing == null && it.area in setOf(CommandDesk.Area.ORDER, CommandDesk.Area.PERSONNEL, CommandDesk.Area.SUPPLY, CommandDesk.Area.BUDGET) }
    OsSection("Zuständigkeiten")
    extra.forEach { entry ->
        OsRow(entry.area.label, entry.summary, Modifier.testTag("area_${entry.area.name}"), state = if (entry.urgent) "Offen" else null, tint = Os.warning,
            lead = { Icon(icon(entry.area), null, Modifier.size(22.dp), tint = if (entry.urgent) Os.warning else Os.action) }) {
            when (entry.area) {
                CommandDesk.Area.ORDER -> open(Detail(DetailKind.ORGANIZATION, entry.subject))
                CommandDesk.Area.PERSONNEL -> open(Detail(DetailKind.ORGANIZATIONS))
                CommandDesk.Area.BUDGET -> open(Detail(DetailKind.LEDGER))
                else -> show("Flotten", "Schiffe")
            }
        }
    }
    val missing = entries.filter { it.missing != null }
    if (missing.isNotEmpty()) {
        var explain by rememberSaveable { mutableStateOf(false) }
        TextButton({ explain = !explain }, Modifier.testTag("areas_missing")) {
            Text(if (explain) "Gründe ausblenden" else "Ohne Mandat: " + missing.joinToString { it.area.label }) }
        if (explain) missing.forEach { Caption("${it.area.label}: ${it.missing}") }
    }
}

private fun icon(area: CommandDesk.Area): ImageVector = when (area) {
    CommandDesk.Area.ORDER -> Glyphs.Orbit
    CommandDesk.Area.PERSONNEL -> Glyphs.Badge
    CommandDesk.Area.SUPPLY -> Glyphs.Fuel
    else -> Glyphs.AccountBalance
}

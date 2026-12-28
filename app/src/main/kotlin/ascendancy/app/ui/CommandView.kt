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
import ascendancy.simulation.*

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
        // Registers of fleets and troops are of use to those who lead something. Everybody else opens them on demand.
        if (military || manageTab != "Lage") { Box(Modifier.fillMaxWidth().padding(horizontal = Republic.Inset)) {
            SubNavigation(commandTabs, manageTab, { manageTab = it })
        }
        RepublicHairline() }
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

/**
 * The seat of the command. First the one thing that has to be decided, or, if nothing waits, the state in one sentence. Then four ways to act, then the chain:
 * who gives the player orders, who stands beside them, what they lead. Supplies and records close the page.
 */
private fun LazyListScope.overview(world: WorldState, duties: List<Responsibility>, military: Boolean, office: Responsibility?, choose: (String?) -> Unit, open: (Detail) -> Unit, show: (String, String?) -> Unit) {
    val fleets = world.fleets.filter { world.canCommand(world.playerId, it) && (office == null || office.fleets.any { f -> f.id == it.id }) }
    val troops = world.groundFormations.filter { world.canCommandGround(world.playerId, it) && (office == null || office.formations.any { f -> f.id == it.id }) }
    val posts = duties.filter { it.military }
    val led = fleets.filter { world.attended(it) }.ifEmpty { fleets }; val ships = led.flatMap { world.shipsByFleet[it.id].orEmpty() }
    val alerts = if (military) world.alerts(fleets.filter { world.attended(it) }, ships) else emptyList(); val first = alerts.firstOrNull()
    val yards = world.shipyards.filter { world.canCommission(world.playerId, it) && (office == null || office.yards.any { y -> y.id == it.id }) }
    item(key = "head") {
        val seat = posts.firstOrNull()?.post
        Focus(seat?.let { world.organizationsById[it.organizationId]?.name } ?: "Dein Dienst", if (military) (first?.title ?: "Kommando") else "Dienst", Modifier.bleed(top = 16.dp), first?.tint ?: Republic.Metal, height = if (first != null) 200.dp else 160.dp,
            top = { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
                seat?.let { world.organizationsById[it.organizationId] }?.let { OrganizationEmblem(it, world, size = 40) }
                Text(seat?.name ?: world.player.duty, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Os.text) } },
            media = { CommandBackdrop(world) }) {
            if (first != null) { Text(first.note, style = MaterialTheme.typography.bodyLarge, color = Os.text); PrimaryAction(first.word, { open(first.file) }, Modifier.fillMaxWidth().testTag("command_first"), first.icon) }
            else if (!military) Text(PlayerJourney.area(world) + " Mit guten Beurteilungen kannst du dich auf ein Amt bewerben, auch auf eines mit Kommando.", style = MaterialTheme.typography.bodyLarge, color = Os.text)
            if (ships.isNotEmpty()) Text(world.strength(ships, troops), Modifier.testTag("command_figures"), style = if (first == null) MaterialTheme.typography.bodyLarge else Os.body, color = if (first == null) Os.text else Os.quiet)
            if (posts.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PremiumFilterChip("Alle Ämter", office == null, { choose(null) }, Modifier.testTag("office_all"))
                posts.forEach { PremiumFilterChip(it.post.name, office == it, { choose(it.post.id.value) }, Modifier.testTag("office_pick_${it.post.id.value}")) }
            }
        }
    }
    if (world.service.active?.let { it.phase != DutyPhase.OFFER } == true) item(key = "mission") { MissionRow(world, open) }
    if (military) item(key = "deeds") { Deeds(listOf(
        Deed("Auftrag erteilen", Glyphs.Flag, "command_task", led.isNotEmpty()) { open(Detail(DetailKind.STAFF_PLAN, led.firstOrNull()?.id)) },
        Deed("Operation planen", Glyphs.Crosshair, "command_operation", led.isNotEmpty()) { open(Detail(DetailKind.OPERATION_PLAN)) },
        Deed("Bauen", Glyphs.Construction, "command_build", yards.isNotEmpty()) { yards.singleOrNull()?.let { open(Detail(DetailKind.YARD, it.id)) } ?: show("Produktion", null) },
        Deed("Karte der Front", Glyphs.Public, "command_front", true) { open(Detail(DetailKind.FRONT)) })) }
    else { item(key = "deeds") { Deeds(listOf(
        Deed("Auftrag", Glyphs.Flag, "service_task", DutyDesk.current(world) != null) { open(Detail(DetailKind.MATTER, EntityId("DUTY"))) },
        Deed("Laufbahn", Glyphs.Award, "service_career", true) { open(Detail(DetailKind.PERSON, world.playerId, EntityId("tab.career"))) },
        Deed("Training", Glyphs.TrendingUp, "service_training", true) { open(Detail(DetailKind.PERSON, world.playerId, EntityId("tab.skills"))) },
        Deed("Stellen", Glyphs.AccountTree, "service_posts", true) { open(Detail(DetailKind.ORGANIZATIONS)) })) }
        item(key = "registers") { OsRow("Register einsehen", "Einsätze, Flotten, Truppen und Werften der Republik", Modifier.testTag("open_registers"), lead = { SignThumb(Glyphs.Layers) }) { show("Einsätze", null) } } }
    if (!military && PortfolioDesk.open(world)) item(key = "portfolio") { PortfolioRow(world, open) }
    if (alerts.size > 1) item(key = "alerts") {
        Column { OsSection("Wartet auf dich"); alerts.drop(1).forEach { alert -> OsRow(alert.title, alert.note, state = alert.word, tint = alert.tint, lead = { Icon(alert.icon, null, Modifier.size(20.dp), tint = alert.tint) }) { open(alert.file) } } }
    }
    item(key = "chain") { Chain(world, led, fleets.size - led.size, troops, military, open, show) }
    if (military && ships.isNotEmpty()) item(key = "stock") { StockLines(world, open) { show("Produktion", null) } }
    if (military) item(key = "tools") { CommandTools(world, open) }
    if (yards.isNotEmpty()) {
        item(key = "yards") { OsSection("Deine Werften", action = "Produktion") { show("Produktion", null) } }
        items(yards, key = { it.id.value }) { yard -> YardRow(world, yard, open) }
    }
    if (military || world.membershipsByPerson[world.playerId].orEmpty().any { it.organizationId == JointCommand.jediOrder })
        item(key = "areas") { Areas(world, open, show) }
    item(key = "records") { Column { OsSection("Unterlagen"); CouncilRow(world, open) } }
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
    item(key = "organizations") {
        OsRow("Organisationen", "${world.organizations.size} Organisationen · ${world.positions.count { it.id !in world.appointmentsByPosition }} offene Dienstposten",
            Modifier.testTag("manage_organizations"), lead = { Icon(Glyphs.AccountTree, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.ORGANIZATIONS)) }
    }
    if (world.officialAssignments.isNotEmpty()) item(key = "command_assignments") { Column { AssignmentRows(world, world.playerId, open, document = false) } }
    item(key = "offices") { Column { OsSection(if (duties.size > 1) "Deine Ämter" else "Dein Amt"); Offices(world, duties, open) } }
    item(key = "allied") { AlliedCommands(world, open) }
    if (!military) item(key = "vacancies") { Vacancies(world, open) }
}

/** The state of the command in one sentence, with the figures that count. */
private fun WorldState.strength(ships: List<Ship>, troops: List<GroundFormation>): String {
    val ready = ships.count { it.readiness >= 70 }; val low = ships.count { it.stock < 40 }
    return "$ready von ${ships.size} ${if (ships.size == 1) "Schiff" else "Schiffen"} einsatzbereit" + (if (troops.isNotEmpty()) ", ${number(troops.sumOf { it.manpower.toLong() })} Soldaten" else "") + (if (low > 0) ", $low mit knappem Vorrat" else "") + ". ${number(account.balance.credits)} Credits im Dienstkonto."
}

/** From whoever gives the player orders down to the fleets and troops. Every level opens its file, the staff its register. */
@Composable
private fun Chain(world: WorldState, led: List<Fleet>, others: Int, troops: List<GroundFormation>, military: Boolean, open: (Detail) -> Unit, show: (String, String?) -> Unit) {
    val above = remember(world) { ChatDesk.supervisors(world).firstOrNull() }; val staff = remember(world) { StaffDesk.staff(world).sortedBy { !StaffDesk.duty(world, it.id).free } }; val tasks = world.staffTasks.filter { it.running && it.question == null }
    if (above == null && led.isEmpty() && troops.isEmpty() && staff.isEmpty()) return
    val own = if (above == null) 0 else 1
    Column(Modifier.fillMaxWidth().testTag("command_chain")) {
        OsSection("Befehlskette", action = if (military && led.isNotEmpty()) "Alle Flotten" else null) { show("Flotten", "Verbände") }
        if (above != null) Level(0) { ChainRow(world, above, "Gibt dir Aufträge · ${above.duty}", null, Os.quiet) { open(Detail(DetailKind.PERSON, above.id)) } }
        Level(own) { ChainRow(world, world.player, "Du · ${world.activePositionsOf(world.playerId).firstOrNull()?.name ?: world.player.duty}", null, Os.quiet) { open(Detail(DetailKind.PERSON, world.playerId)) } }
        if (staff.isNotEmpty() || tasks.isNotEmpty()) Level(own + 1) { Column(Modifier.testTag("staff_strip")) {
            val free = staff.count { StaffDesk.duty(world, it.id).free }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { show("Stab", null) }.heightIn(min = 64.dp).padding(vertical = Os.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
                Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) { staff.take(4).forEach { PersonPortrait(world, it.id, 44) } }
                Column(Modifier.weight(1f)) { Text("Stab", style = MaterialTheme.typography.titleMedium, color = Os.text); Text("$free von ${staff.size} frei", style = Os.note, color = if (free > 0) Os.good else Os.warning) }
                RowArrow()
            }
            tasks.take(3).forEach { StaffTaskRow(world, it, open) }
        } }
        led.take(4).forEachIndexed { i, fleet -> Level(own + 1, last = troops.isEmpty() && i == minOf(led.size, 4) - 1) { FleetRow(world, fleet, open) } }
        troops.take(3).forEachIndexed { i, unit -> Level(own + 1, last = i == minOf(troops.size, 3) - 1) {
            OsRow(unit.name.removeSuffix(" · ${world.system(unit.systemId).name}"), "${number(unit.manpower.toLong())} Soldaten · ${world.system(unit.systemId).name}, ${unit.readiness} % bereit", Modifier.testTag("chain_${unit.id.value}"), lead = { SignThumb(Glyphs.Flag) }) { open(Detail(DetailKind.FORMATION, unit.id)) } } }
        val hidden = others + (led.size - 4).coerceAtLeast(0) + (troops.size - 3).coerceAtLeast(0)
        if (hidden > 0) Caption("$hidden weitere Verbände in den Registern. Unterstellte Kommandos führen ihre selbst.")
    }
}

@Composable
private fun ChainRow(world: WorldState, person: Person, note: String, state: String?, tint: Color, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(vertical = Os.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
    PersonPortrait(world, person.id, 44)
    Column(Modifier.weight(1f)) { Text(person.name, style = MaterialTheme.typography.titleMedium, color = Os.text); Text(note, style = Os.note, color = Os.quiet) }
    if (state != null) Text(state, style = Os.note, color = tint)
}

/** What is in the store, what goes out every day and when it would be empty. The same lines stand on the page of the yards. */
@Composable
internal fun StockLines(world: WorldState, open: (Detail) -> Unit, yards: (() -> Unit)? = null) {
    val look = remember(world) { Stockroom.of(world) }
    Column(Modifier.testTag("stock")) {
        OsSection("Lager und Nachschub", action = "Buchungen") { open(Detail(DetailKind.LEDGER)) }
        if (world.rules.unlimitedResources) { Caption("Unbegrenzte Mittel im Kreativmodus."); return@Column }
        look.lines.forEach { l -> Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(l.label, Modifier.weight(1f), style = Os.body, color = Os.quiet)
            Text(number(l.have), Modifier.weight(0.8f), style = MaterialTheme.typography.titleMedium, color = Os.text)
            Text(if (l.daily == 0L) "ausgeglichen" else "${if (l.daily > 0) "+" else "−"}${number(kotlin.math.abs(l.daily))} am Tag" + (l.out?.takeIf { it <= 60 }?.let { ", reicht $it T." } ?: ""), Modifier.weight(1.5f), style = Os.note, color = if (l.out != null && l.out!! <= 14) Os.warning else Os.quiet, textAlign = androidx.compose.ui.text.style.TextAlign.End) }
            RepublicHairline() }
        look.warning?.let { Text(it, Modifier.padding(vertical = Os.xs), style = Os.body, color = Os.warning) }
        if (look.slots > 0) { val next = look.jobs.firstOrNull { !it.waiting }
            Row(Modifier.fillMaxWidth().then(if (yards != null) Modifier.clickable(role = Role.Button, onClick = yards) else Modifier).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${look.used} von ${look.slots} Werftplätzen belegt", Modifier.weight(1f), style = Os.body, color = Os.quiet); Text(next?.let { "${it.title} in ${duration(it.hours ?: 0)}" } ?: "nichts im Bau", style = Os.body, color = Os.text) } }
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

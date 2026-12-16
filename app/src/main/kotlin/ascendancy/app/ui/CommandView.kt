package ascendancy.app.ui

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

private val commandTabs = listOf("Übersicht", "Flotten", "Truppen", "Produktion", "Operationen")

/** Dienst for everyone, Kommando for those with a mandate. One row of registers, and each of them keeps its search, its filter and its place. */
@Composable
internal fun Manage(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var manageTab by rememberSaveable { mutableStateOf("Übersicht") }
    val duties = remember(world) { world.responsibilities(world.playerId) }
    val military = duties.any { it.military }
    val fleetState = rememberSaveable(saver = RegisterState.Saver) { RegisterState() }
    val troopState = rememberSaveable(saver = RegisterState.Saver) { RegisterState() }
    val places = rememberSaveableStateHolder()

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(Republic.Oled).padding(horizontal = Republic.Inset, vertical = 2.dp)) {
            SubNavigation(commandTabs, manageTab, { manageTab = it })
        }
        RepublicHairline()
        places.SaveableStateProvider(manageTab) { CampaignList(Modifier.weight(1f)) {
            when (manageTab) {
                "Flotten" -> fleetRegister(world, fleetState, model, military, open)
                "Truppen" -> troopRegister(world, troopState, open)
                "Produktion" -> productionRegister(world, open)
                "Operationen" -> operationsRegister(world, open)
                else -> overview(world, duties, military, open) { tab, what -> if (what != null) fleetState.what = what; manageTab = tab }
            }
        } }
    }
}

/** What the player answers for, what needs attention, and the shortest way to it. */
private fun LazyListScope.overview(world: WorldState, duties: List<Responsibility>, military: Boolean, open: (Detail) -> Unit, show: (String, String?) -> Unit) {
    val fleets = world.fleets.filter { world.canCommand(world.playerId, it) }
    val ships = fleets.flatMap { world.shipsByFleet[it.id].orEmpty() }
    item(key = "head") {
        Column(verticalArrangement = Arrangement.spacedBy(Os.m)) {
            Text(if (military) "Kommando" else "Dienst", style = MaterialTheme.typography.displayMedium, color = Os.text)
            if (!military) Caption("Du hast keine Befehlsgewalt. Flotten, Truppen und Werften kannst du in den Registern einsehen.")
            if (ships.isNotEmpty()) KeyFigures(listOf(
                Triple("Bereitschaft", "${ships.sumOf { it.readiness } / ships.size} %", Os.condition(ships.sumOf { it.readiness } / ships.size)),
                Triple(if (ships.size == 1) "Schiff" else "Schiffe", "${ships.size}", Os.text),
                Triple("Credits", number(world.account.balance.credits), Os.text)), Modifier.testTag("command_figures"))
        }
    }
    val alerts = if (military) world.alerts(fleets, ships) else emptyList()
    if (alerts.isNotEmpty()) item(key = "alerts") {
        Column { alerts.forEach { alert -> OsRow(alert.title, alert.note, state = alert.word, tint = alert.tint, lead = { Icon(alert.icon, null, Modifier.size(20.dp), tint = alert.tint) }) { open(alert.file) } } }
    }
    if (fleets.isNotEmpty()) {
        item(key = "fleets") { OsSection("Deine Verbände", action = "Alle Flotten") { show("Flotten", "Verbände") } }
        items(fleets, key = { it.id.value }) { fleet -> FleetRow(world, fleet, open) }
    }
    if (military || world.membershipsByPerson[world.playerId].orEmpty().any { it.organizationId == JointCommand.jediOrder })
        item(key = "areas") { Areas(world, open, show) }
    val yards = world.shipyards.filter { world.canCommission(world.playerId, it) }
    if (yards.isNotEmpty()) {
        item(key = "yards") { OsSection("Deine Werften", action = "Produktion") { show("Produktion", null) } }
        items(yards, key = { it.id.value }) { yard -> ShipyardSummaryCard(world, yard, world.activeOrdersAt(yard.id).firstOrNull(), open) }
    }
    item(key = "offices") { Column { OsSection(if (duties.size > 1) "Deine Ämter" else "Dein Amt"); Offices(world, duties, open) } }
    item(key = "organizations") {
        OsRow("Organisationen", "${world.organizations.size} Organisationen · ${world.positions.count { it.id !in world.appointmentsByPosition }} offene Dienstposten",
            Modifier.testTag("manage_organizations"), lead = { Icon(Glyphs.AccountTree, null, Modifier.size(22.dp), tint = Os.action) }) { open(Detail(DetailKind.ORGANIZATIONS)) }
    }
    if (!military) item(key = "vacancies") { Vacancies(world, open) }
    if (military) item(key = "account") { BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }
}

private class Alert(val title: String, val note: String, val word: String, val tint: Color, val icon: ImageVector, val file: Detail)

/** Only what somebody has to decide. At most four, the most urgent first. */
private fun WorldState.alerts(fleets: List<Fleet>, ships: List<Ship>): List<Alert> = buildList {
    battles.filter { b -> fleets.any { activeBattleForFleet(it.id)?.id == b.id } }.forEach { add(Alert("Gefecht über ${system(it.systemId).name}", "Phase ${it.phase.label}. Du kannst selbst führen oder den Stab entscheiden lassen.", "Jetzt", Os.danger, Glyphs.Crosshair, Detail(DetailKind.BATTLE, it.id))) }
    ships.filter { it.condition < 60 || it.systems.weapons < 50 || it.systems.engines < 50 }.let { hurt -> if (hurt.isNotEmpty()) add(Alert(if (hurt.size == 1) "${hurt[0].name} beschädigt" else "${hurt.size} Schiffe beschädigt",
        hurt.minBy { it.condition }.let { "Am schwersten: ${it.name}, Hülle ${it.condition} %" }, "Reparatur", Os.warning, Glyphs.Construction, if (hurt.size == 1) Detail(DetailKind.SHIP, hurt[0].id) else Detail(DetailKind.FLEET, hurt.minBy { it.condition }.fleetId))) }
    ships.filter { it.systems.supply < 40 }.let { low -> if (low.isNotEmpty()) add(Alert("Vorrat knapp", "${low.size} ${if (low.size == 1) "Schiff" else "Schiffe"} unter 40 %", "Versorgen", Os.warning, Glyphs.Fuel, Detail(DetailKind.FLEET, low[0].fleetId))) }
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
            duty.post.orderLimit?.let { "bis ${number(it)} Credits je Auftrag" },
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

private fun icon(area: CommandDesk.Area): ImageVector = when (area) {
    CommandDesk.Area.ORDER -> Glyphs.Orbit
    CommandDesk.Area.FLEETS -> Glyphs.Hub
    CommandDesk.Area.GROUND -> Glyphs.Flag
    CommandDesk.Area.YARDS -> Glyphs.Construction
    CommandDesk.Area.SQUADRONS -> Glyphs.Bolt
    CommandDesk.Area.TRAINING -> Glyphs.TrendingUp
    CommandDesk.Area.PERSONNEL -> Glyphs.Badge
    CommandDesk.Area.SUPPLY -> Glyphs.Fuel
    CommandDesk.Area.BUDGET -> Glyphs.AccountBalance
    CommandDesk.Area.OPERATIONS -> Glyphs.Crosshair
    CommandDesk.Area.BATTLES -> Glyphs.Shield
}

/** Quick way into every area the player may direct. Areas without a mandate are named with the reason, not offered as a button. */
@Composable
private fun Areas(world: WorldState, open: (Detail) -> Unit, show: (String, String?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val entries = remember(world) { CommandDesk.entries(world) }
    OsSection("Zuständigkeiten")
    entries.filter { it.missing == null }.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { entry ->
                fun file(kind: DetailKind, register: String) = entry.subject?.let { open(Detail(kind, it)) } ?: show(register, if (register == "Flotten") "Verbände" else null)
                Surface({
                    when (entry.area) {
                        CommandDesk.Area.ORDER -> file(DetailKind.ORGANIZATION, "Übersicht")
                        CommandDesk.Area.FLEETS -> file(DetailKind.FLEET, "Flotten")
                        CommandDesk.Area.GROUND -> file(DetailKind.FORMATION, "Truppen")
                        CommandDesk.Area.YARDS -> file(DetailKind.YARD, "Produktion")
                        CommandDesk.Area.SQUADRONS -> show("Flotten", "Staffeln")
                        CommandDesk.Area.TRAINING -> file(DetailKind.TRAINING, "Truppen")
                        CommandDesk.Area.PERSONNEL -> open(Detail(DetailKind.ORGANIZATIONS))
                        CommandDesk.Area.BUDGET -> open(Detail(DetailKind.LEDGER))
                        CommandDesk.Area.BATTLES -> show("Operationen", null)
                        // Supplies and missions are handled in the file of the fleet.
                        CommandDesk.Area.SUPPLY, CommandDesk.Area.OPERATIONS ->
                            entries.first { it.area == CommandDesk.Area.FLEETS }.subject?.let { open(Detail(DetailKind.FLEET, it)) } ?: show("Flotten", "Verbände")
                    }
                }, Modifier.weight(1f).fillMaxHeight().heightIn(min = 60.dp).testTag("area_${entry.area.name}"), shape = Republic.SmallCorner, color = Republic.Base) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(icon(entry.area), null, Modifier.size(20.dp), tint = if (entry.urgent) Republic.Amber else Republic.Blue)
                        Column(Modifier.weight(1f)) {
                            Text(entry.area.label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                            Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = if (entry.urgent) Republic.Amber else Republic.Muted)
                        }
                    }
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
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

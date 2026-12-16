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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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

private val commandTabs = listOf("Übersicht", "Flotten", "Bodenkräfte", "Staffeln", "Schiffbau", "Gefechte")

/** Dienst for everyone, Kommando for those with a mandate. The first page shows what the player answers for, the others are registers. */
@Composable
internal fun Manage(world: WorldState, wide: Boolean, open: (Detail) -> Unit) {
    var manageTab by rememberSaveable { mutableStateOf("Übersicht") }
    val catalog = ascendancy.app.art.currentArtCatalog()
    val duties = remember(world) { world.responsibilities(world.playerId) }
    val military = duties.any { it.military }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().background(Republic.Oled).padding(horizontal = Republic.Inset, vertical = 4.dp)) {
            ScrollableTabs(options = commandTabs, selected = manageTab, onSelect = { manageTab = it })
        }
        RepublicHairline()
        // A new list for every register: nobody lands in the middle of the next one.
        key(manageTab) { CampaignList(Modifier.weight(1f)) {
            when (manageTab) {
                "Bodenkräfte" -> {
                    val trainers = world.facilities.filter { it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY) }
                if (trainers.isNotEmpty()) {
                    item { RepublicSectionHeader("Ausbildung & Droidenfertigung", "${trainers.size} ANLAGEN") }
                    items(trainers, key = { it.id.value }) { facility ->
                        val org = world.organizationsById[facility.organizationId]
                        val active = world.trainingOrders.count { it.facilityId == facility.id && it.status == OrderStatus.ACTIVE }
                        RepublicRow(
                            title = facility.name,
                            subtitle = "${facility.kind.label} · ${world.system(facility.systemId).name} · $active/${facility.slots} Plätze",
                            leading = org?.let { { OrganizationEmblem(it, world, size = 40) } },
                            icon = Glyphs.Shield,
                            onClick = { open(Detail(DetailKind.TRAINING, facility.id)) },
                            trailing = { RowArrow() },
                        )
                        RepublicHairline()
                    }
                }
                item {
                    RepublicSectionHeader(
                        "GAR & Separatisten-Verbände",
                        "${world.groundFormations.size} VERBÄNDE",
                    )
                }
                if (world.groundFormations.isEmpty()) {
                    item { EmptyStatePanel(Glyphs.Flag, "Keine Bodenverbände", "Im aktuellen Spielstand sind keine Bodentruppen verzeichnet.") }
                } else {
                    items(
                        world.groundFormations.sortedByDescending { it.factionId == world.player.factionId },
                        key = { it.id.value },
                    ) { formation ->
                        val faction = world.factions.first { it.id == formation.factionId }
                        val unitArt = formation.leadUnitArtwork?.let { catalog.resolveUnit(it, variant = "thumbnail") }
                        val embarked = formation.embarkedFleetId?.let { world.fleetsById[it] }
                        RepublicRow(
                            title = formation.name,
                            subtitle = "${formation.tier.label} · ${number(formation.manpower.toLong())} Personal · " +
                                (embarked?.let { "Auf ${it.name}" } ?: world.system(formation.systemId).name),
                            leading = if (unitArt != null) {
                                {
                                    Box(
                                        Modifier
                                            .size(54.dp, 40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Republic.Oled)
                                            .border(0.75.dp, allegianceColor(faction.allegiance).copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                                    ) {
                                        Artwork(unitArt.id, Modifier.fillMaxSize(), variant = unitArt.variant, description = formation.name)
                                    }
                                }
                            } else {
                                { FactionEmblem(faction.allegiance, size = 38) }
                            },
                            onClick = { open(Detail(DetailKind.FORMATION, formation.id)) },
                            trailing = { RowArrow() },
                        )
                        RepublicHairline()
                    }
                }
            }

            "Staffeln" -> {
                item { RepublicSectionHeader("Jäger- & Transporterstaffeln", "${world.squadrons.size} LUFTGRUPPEN") }
                if (world.squadrons.isEmpty()) {
                    item { EmptyStatePanel(Glyphs.Bolt, "Keine Staffeln", "Neue Staffeln können an einer Orbitalwerft im Reiter „Staffeln“ gefertigt werden.") }
                } else {
                    items(world.squadrons.sortedByDescending { it.factionId == world.player.factionId }, key = { it.id.value }) { sq ->
                        val spec = sq.spec
                        val carrier = sq.carrierShipId?.let { cid -> world.ships.find { it.id == cid } }
                        val art = catalog.resolveCraft(spec.artwork, variant = "cutout")
                        RepublicRow(
                            title = sq.name,
                            subtitle = "${spec.role} · ${sq.strength}/${sq.maxStrength} · " +
                                (carrier?.let { "An Bord ${it.name}" } ?: "Basis ${world.system(sq.systemId).name}"),
                            leading = if (art != null) {
                                {
                                    Box(
                                        Modifier
                                            .size(56.dp, 40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Republic.Oled)
                                            .border(0.75.dp, Republic.Hairline, RoundedCornerShape(8.dp))
                                            .padding(3.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Artwork(art.id, Modifier.fillMaxSize(), variant = art.variant, description = spec.name, contentScale = ContentScale.Fit)
                                    }
                                }
                            } else null,
                            icon = if (art == null) Glyphs.Bolt else null,
                            onClick = {
                                if (carrier != null) open(Detail(DetailKind.SHIP, carrier.id))
                                else open(Detail(DetailKind.SYSTEM, sq.systemId))
                            },
                            trailing = { RowArrow() },
                        )
                        RepublicHairline()
                    }
                }
            }

            "Gefechte" -> {
                if (world.battles.isNotEmpty() || world.groundOperations.isNotEmpty()) {
                    item { RepublicSectionHeader("Laufende Kampfhandlungen", "AKTIVE EINSÄTZE") }
                    items(world.battles, key = { it.id.value }) { battle ->
                        FileLink(
                            "Raumgefecht · ${world.system(battle.systemId).name}",
                            "${battle.phase.label} · Nächste Phase ${duration(battle.nextPhaseHour - world.hour)}",
                            Glyphs.Shield,
                            Republic.Red,
                        ) { open(Detail(DetailKind.BATTLE, battle.id)) }
                    }
                    items(world.groundOperations, key = { it.id.value }) { op ->
                        FileLink(
                            "Bodenoperation · ${world.system(op.systemId).name}",
                            "${op.phase.label} · Nächste Phase ${duration(op.nextPhaseHour - world.hour)}",
                            Glyphs.Flag,
                            Republic.Crimson,
                        ) { open(Detail(DetailKind.GROUND_OP, op.id)) }
                    }
                }
                item {
                    RepublicSectionHeader(
                        "Gefechts- & Operationsberichte",
                        "${world.battleReports.size + world.groundReports.size} ARCHIVIERT",
                    )
                }
                if (world.battleReports.isEmpty() && world.groundReports.isEmpty() && world.battles.isEmpty() && world.groundOperations.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            Glyphs.Shield,
                            "Keine Gefechte verzeichnet",
                            "Sobald Flotten einen Angriffsbefehl ausführen oder Bodentruppen landen, erscheinen hier Live-Lage und Gefechtsberichte.",
                        )
                    }
                } else {
                    items(world.battleReports.asReversed(), key = { it.id.value }) { report ->
                        FileLink(
                            "Raumschlacht · ${world.system(report.systemId).name}",
                            report.summary,
                            Glyphs.Shield,
                            Republic.Blue,
                        ) { open(Detail(DetailKind.BATTLE, report.id)) }
                    }
                    items(world.groundReports.asReversed(), key = { it.id.value }) { report ->
                        FileLink(
                            "Bodenoperation · ${world.system(report.systemId).name}",
                            report.summary,
                            Glyphs.Flag,
                            Republic.Crimson,
                        ) { open(Detail(DetailKind.GROUND_OP, report.id)) }
                    }
                }
            }

            "Flotten" -> {
                val fleets = world.fleets.filter { world.rules.mode == GameMode.CREATIVE || it.factionId == world.player.factionId }
                    .sortedByDescending { world.canCommand(world.playerId, it) }
                val ownShips = world.ships.filter { ship -> fleets.any { it.id == ship.fleetId } }
                item { RepublicSectionHeader("Verbände", "${fleets.size} IM DIENST") }
                if (!military) item { NoCommand() }
                if (fleets.isEmpty()) item { Caption("Es sind keine Flotten registriert.") }
                items(fleets, key = { it.id.value }) { fleet -> FleetCommandCard(world, fleet, open) }
                item { RepublicSectionHeader("Schiffsregister", "${ownShips.size} SCHIFFE") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(ownShips, key = { it.id.value }) { ship ->
                            val hull = world.hull(ship.hullId)
                            val fleet = world.fleet(ship.fleetId)
                            Surface(
                                onClick = { open(Detail(DetailKind.SHIP, ship.id)) },
                                modifier = Modifier.width(214.dp),
                                shape = Republic.Corner,
                                color = Republic.Base,
                                border = BorderStroke(0.75.dp, Republic.Hairline),
                            ) {
                                Column {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(106.dp)
                                            .background(Republic.Oled),
                                    ) {
                                        if (hasArtwork(hull.artwork, variant = "thumbnail")) {
                                            Artwork(hull.artwork, Modifier.fillMaxSize(), variant = "thumbnail")
                                        }
                                        Box(
                                            Modifier.matchParentSize().background(
                                                Brush.verticalGradient(0f to Color.Transparent, 1f to Republic.Base.copy(alpha = 0.88f)),
                                            ),
                                        )
                                        Text(
                                            hull.name.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Republic.Blue,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(ship.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Caption(fleet.name, maxLines = 1)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            RepublicProgressBar(
                                                ship.condition / 100f,
                                                modifier = Modifier.weight(1f),
                                                color = conditionColor(ship.condition),
                                                height = 5.dp,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("${ship.condition} %", style = MaterialTheme.typography.labelSmall, color = conditionColor(ship.condition))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

            }

            "Schiffbau" -> {
                val yards = world.shipyards.filter { world.rules.mode == GameMode.CREATIVE || it.factionId == world.player.factionId }
                    .sortedByDescending { world.canCommission(world.playerId, it) }
                item { RepublicSectionHeader("Werften", "${yards.size} ANLAGEN") }
                if (yards.none { world.canCommission(world.playerId, it) }) item { Caption("Bauaufträge darf nur ein Amt mit Werftfreigabe erteilen. Die Akten kannst du einsehen.") }
                if (yards.isEmpty()) item { Caption("Es sind keine Werften registriert.") }
                items(yards, key = { it.id.value }) { yard -> ShipyardSummaryCard(world, yard, world.activeOrdersAt(yard.id).firstOrNull(), open) }
            }

            else -> {
                item {
                    ViewHeading(if (military) "Kommando" else "Dienst", if (military) "Flotten, Fertigung und Dienstkonto" else "Dein Posten, offene Stellen und öffentliche Register")
                }
                if (!military) item { Caption("Du hast keine Befehlsgewalt. Flotten, Truppen und Werften kannst du in den Registern einsehen.") }
                item { Offices(world, duties, open) }
                if (military || world.membershipsByPerson[world.playerId].orEmpty().any { it.organizationId == JointCommand.jediOrder })
                    item { Areas(world, open) { manageTab = it } }
                item {
                    val openVacancies = world.positions.count { it.id !in world.appointmentsByPosition }
                    Surface(
                        onClick = { open(Detail(DetailKind.ORGANIZATIONS)) },
                        modifier = Modifier.fillMaxWidth().testTag("manage_organizations"),
                        shape = Republic.Corner,
                        color = Republic.Base,
                        border = BorderStroke(0.75.dp, Republic.Hairline),
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                Modifier.size(44.dp).clip(Republic.SmallCorner).background(Republic.BlueDim),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Glyphs.AccountTree, null, Modifier.size(22.dp), tint = Republic.Blue)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Organisationen", style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                                Caption("${world.organizations.size} Organisationen · $openVacancies offene Dienstposten")
                            }
                            RowArrow()
                        }
                    }
                }
                if (!military) item { Vacancies(world, open) }
                if (military) item { BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }
                val fleets = world.fleets.filter { world.canCommand(world.playerId, it) }
                if (fleets.isNotEmpty()) {
                    item { RepublicSectionHeader("Raumflotte", trailing = { TextButton({ manageTab = "Flotten" }) { Text("Register") } }) }
                    items(fleets, key = { it.id.value }) { fleet -> FleetCommandCard(world, fleet, open) }
                }
                val yards = world.shipyards.filter { world.canCommission(world.playerId, it) }
                if (yards.isNotEmpty()) {
                    item { RepublicSectionHeader("Fertigung", trailing = { TextButton({ manageTab = "Schiffbau" }) { Text("Werften") } }) }
                    items(yards, key = { it.id.value }) { yard -> ShipyardSummaryCard(world, yard, world.activeOrdersAt(yard.id).firstOrNull(), open) }
                }
            }
        }
        } }
    }
}

@Composable
private fun NoCommand() = Caption("Du hast keine Befehlsgewalt über diese Einheiten. Akten und offene Stellen kannst du einsehen.")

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
private fun Areas(world: WorldState, open: (Detail) -> Unit, show: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val entries = remember(world) { CommandDesk.entries(world) }
    RepublicSectionHeader("Zuständigkeiten")
    entries.filter { it.missing == null }.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { entry ->
                fun file(kind: DetailKind, register: String) = entry.subject?.let { open(Detail(kind, it)) } ?: show(register)
                Surface({
                    when (entry.area) {
                        CommandDesk.Area.ORDER -> file(DetailKind.ORGANIZATION, "Übersicht")
                        CommandDesk.Area.FLEETS -> file(DetailKind.FLEET, "Flotten")
                        CommandDesk.Area.GROUND -> file(DetailKind.FORMATION, "Bodenkräfte")
                        CommandDesk.Area.YARDS -> file(DetailKind.YARD, "Schiffbau")
                        CommandDesk.Area.SQUADRONS -> show("Staffeln")
                        CommandDesk.Area.TRAINING -> file(DetailKind.TRAINING, "Bodenkräfte")
                        CommandDesk.Area.PERSONNEL -> open(Detail(DetailKind.ORGANIZATIONS))
                        CommandDesk.Area.BUDGET -> open(Detail(DetailKind.LEDGER))
                        CommandDesk.Area.BATTLES -> show("Gefechte")
                        // Supplies and missions are handled in the file of the fleet.
                        CommandDesk.Area.SUPPLY, CommandDesk.Area.OPERATIONS ->
                            entries.first { it.area == CommandDesk.Area.FLEETS }.subject?.let { open(Detail(DetailKind.FLEET, it)) } ?: show("Flotten")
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

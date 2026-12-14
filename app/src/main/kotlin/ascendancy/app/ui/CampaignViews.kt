package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

@Composable
internal fun Today(world: WorldState, wide: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val operation = world.corridor
    val phase = operation.status
    val commandFleets = world.fleets.filter { world.canCommand(world.playerId, it) }
    val commandYards = world.shipyards.filter { world.canCommission(world.playerId, it) }
    val flagshipFleet = commandFleets.firstOrNull()
    val destination = Detail(DetailKind.SYSTEM, operation.systemId)

    @OptIn(ExperimentalLayoutApi::class)
    val briefingHero: @Composable () -> Unit = {
        val heroArt = when {
            phase == CorridorStatus.DISRUPTED && hasArtwork(AssetId("system.vulpter")) -> AssetId("system.vulpter")
            hasArtwork(AssetId("system.kuat")) -> AssetId("system.kuat")
            else -> ArtCatalog.Opening
        }
        val statusColor = when (phase) {
            CorridorStatus.WATCH -> Republic.Blue
            CorridorStatus.DISRUPTED -> Republic.Amber
            CorridorStatus.SECURED -> Republic.Mint
        }
        val statusChip = when (phase) {
            CorridorStatus.WATCH -> "Beobachtung"
            CorridorStatus.DISRUPTED -> "Krisenlage"
            CorridorStatus.SECURED -> "Gesichert"
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(Republic.LargeCorner)
                .background(Republic.Base)
                .border(0.75.dp, if (phase == CorridorStatus.DISRUPTED) Republic.Amber.copy(alpha = 0.45f) else Republic.Line.copy(alpha = 0.7f), Republic.LargeCorner),
        ) {
            Artwork(heroArt, Modifier.matchParentSize(), alignment = Alignment.CenterEnd)
            Box(
                Modifier.matchParentSize().background(
                    Brush.horizontalGradient(
                        0.0f to Republic.Oled.copy(alpha = 0.96f),
                        0.55f to Republic.Oled.copy(alpha = 0.84f),
                        1.0f to Republic.Oled.copy(alpha = 0.28f),
                    ),
                ),
            )
            Column(
                Modifier.padding(18.dp).widthIn(max = if (wide) 520.dp else 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Eyebrow("KORRIDOR VULPTER", statusColor, Modifier.align(Alignment.CenterVertically))
                    StatusBadge(statusChip, statusColor)
                }
                Text(
                    when (phase) {
                        CorridorStatus.WATCH -> "Bereit für den Einsatz"
                        CorridorStatus.DISRUPTED -> "Versorgung unterbrochen"
                        CorridorStatus.SECURED -> "Korridor gesichert"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Republic.Paper,
                )
                Caption(
                    when (phase) {
                        CorridorStatus.WATCH -> "Kuat meldet Einsatzbereitschaft. Die zivile Route durch Vulpter steht unter Beobachtung."
                        CorridorStatus.DISRUPTED -> "Separatistische Störsignale blockieren Vulpter. Ein Verband vor Ort sichert den Transit."
                        CorridorStatus.SECURED -> "Der Transit ist wieder offen. Die Orbitalwerft kann den Verband gezielt verstärken."
                    },
                    color = Republic.Paper.copy(alpha = 0.82f),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val showFleet = flagshipFleet?.takeIf { phase == CorridorStatus.WATCH }
                    PrimaryAction(
                        label = if (showFleet != null) "Einsatzverband öffnen" else "Vulpter öffnen",
                        onClick = { open(showFleet?.let { Detail(DetailKind.FLEET, it.id) } ?: destination) },
                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    )
                    if (phase == CorridorStatus.DISRUPTED && flagshipFleet != null && flagshipFleet.voyage == null) {
                        SecondaryAction(
                            label = "Kurs setzen",
                            onClick = { open(Detail(DetailKind.COURSE, flagshipFleet.id, target = operation.systemId)) },
                            icon = Glyphs.AltRoute,
                        )
                    }
                }
            }
        }
    }

    val operationsSection: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RepublicSectionHeader("Aktive Operationen", "FLOTTE & FERTIGUNG")
            if (commandFleets.isEmpty() && commandYards.isEmpty()) Caption("Deinem Dienstposten sind keine Verbände oder Werften zugewiesen.")
            commandFleets.forEach { FleetCommandCard(world, it, open) }
            commandYards.forEach { yard ->
                ShipyardSummaryCard(world, yard, world.ordersByYard[yard.id], open)
            }
        }
    }

    val feedSection: @Composable () -> Unit = {
        val recentDispatches = world.dispatches.asReversed().take(3)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RepublicSectionHeader(
                title = "Aktuelle Meldungen",
                eyebrow = "HOLONET",
                trailing = {
                    Text(
                        "${world.dispatches.size} Einträge",
                        style = MaterialTheme.typography.labelMedium,
                        color = Republic.Muted,
                    )
                },
            )
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                recentDispatches.forEachIndexed { idx, dispatch ->
                    ReportRow(
                        world = world,
                        report = dispatch,
                        unread = dispatch.id.value !in model.readDispatches,
                        onClick = {
                            model.markDispatchRead(dispatch.id)
                            open(Detail(DetailKind.REPORT, dispatch.id))
                        },
                    )
                    if (idx < recentDispatches.lastIndex) RepublicHairline()
                }
            }
        }
    }

    if (wide) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = Republic.Inset, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    ViewHeading("Heute", "${world.player.duty} · ${world.player.name}")
                    StatusBadge(
                        "${commandFleets.sumOf { world.shipsByFleet[it.id].orEmpty().size }} Schiffe · ${commandFleets.size} Verbände",
                        Republic.Blue,
                    )
                }
            }
            item { briefingHero() }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        operationsSection()
                    }
                    Column(Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) }
                        feedSection()
                    }
                }
            }
        }
    } else {
        CampaignList {
            item { ViewHeading("Heute", "${world.player.duty} · ${world.player.name}") }
            item { briefingHero() }
            item { BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }
            item { operationsSection() }
            item { feedSection() }
        }
    }
}

@Composable
internal fun FleetCommandCard(world: WorldState, fleet: Fleet, open: (Detail) -> Unit) {
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val flagship = world.flagshipHull(fleet)
    val transit = fleet.voyage
    val avgCondition = ships.map { it.condition }.average().toInt().coerceIn(0, 100)

    Surface(
        onClick = { open(Detail(DetailKind.FLEET, fleet.id)) },
        modifier = Modifier.fillMaxWidth(),
        shape = Republic.Corner,
        color = Republic.Base,
        border = BorderStroke(0.75.dp, Republic.Hairline),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Real 3D transparent ship cutout staged over deep naval gradient
                if (flagship != null && hasArtwork(flagship.artwork, variant = "cutout")) {
                    Box(
                        Modifier
                            .size(80.dp, 56.dp)
                            .clip(Republic.SmallCorner)
                            .background(
                                Brush.radialGradient(
                                    listOf(Republic.Elevated, Republic.Oled),
                                ),
                            )
                            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
                            .padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Artwork(
                            id = flagship.artwork,
                            modifier = Modifier.fillMaxSize(),
                            variant = "cutout",
                            contentScale = ContentScale.Fit,
                        )
                    }
                } else {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(Republic.SmallCorner)
                            .background(Republic.Blue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Glyphs.Hub, null, Modifier.size(24.dp), tint = Republic.Blue)
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(fleet.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RowArrow()
                    }
                    Text(
                        "${ships.size} Schiffe · ${world.location(fleet)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (transit != null) Republic.Mint else Republic.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        world.compositionSummary(fleet),
                        style = MaterialTheme.typography.labelSmall,
                        color = Republic.Subtle,
                    )
                }
            }

            if (transit != null) {
                val progress = ((world.hour - transit.departureHour).toFloat() /
                    (transit.arrivalHour - transit.departureHour).coerceAtLeast(1L)).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusText("Im Hyperraum nach ${world.system(transit.legs.last()).name}", Republic.Mint)
                        Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.labelMedium, color = Republic.Mint)
                    }
                    RepublicProgressBar(progress, color = Republic.Mint)
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusText("Stationiert · Zustand $avgCondition %", conditionColor(avgCondition))
                    if (ships.isNotEmpty() && world.canCommand(world.playerId, fleet)) TextButton(
                        onClick = { open(Detail(DetailKind.COURSE, fleet.id)) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(Glyphs.AltRoute, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Kurs setzen")
                    }
                }
            }
        }
    }
}

@Composable
internal fun ShipyardSummaryCard(
    world: WorldState,
    yard: Shipyard,
    order: BuildOrder?,
    open: (Detail) -> Unit,
) {
    val activeHull = order?.let { world.hull(it.hullId) }
    Surface(
        onClick = { open(Detail(DetailKind.YARD, yard.id)) },
        modifier = Modifier.fillMaxWidth(),
        shape = Republic.Corner,
        color = Republic.Base,
        border = BorderStroke(0.75.dp, Republic.Hairline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (activeHull != null && hasArtwork(activeHull.artwork, variant = "thumbnail")) {
                    Box(
                        Modifier
                            .size(92.dp, 52.dp)
                            .clip(Republic.SmallCorner)
                            .border(0.75.dp, Republic.Blue.copy(alpha = 0.45f), Republic.SmallCorner),
                    ) {
                        Artwork(activeHull.artwork, Modifier.fillMaxSize(), variant = "thumbnail")
                    }
                } else {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(Republic.SmallCorner)
                            .background(Republic.Amber.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Glyphs.Construction, null, Modifier.size(21.dp), tint = Republic.Amber)
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(yard.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                        RowArrow()
                    }
                    if (order != null && activeHull != null) {
                        Caption("${activeHull.name} · ${duration(order.readyHour - world.hour)} bis Indienststellung", color = Republic.Blue)
                    } else {
                        Caption("1 freier Werftplatz · Bereit für Bauauftrag", color = Republic.Mint)
                    }
                }
            }
            if (order != null) {
                val progress = ((world.hour - order.startHour).toFloat() /
                    (order.readyHour - order.startHour).coerceAtLeast(1L)).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RepublicProgressBar(progress, color = Republic.Blue)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Fertigung läuft", style = MaterialTheme.typography.labelSmall, color = Republic.Muted)
                        Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.labelSmall, color = Republic.Blue)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Manage(world: WorldState, open: (Detail) -> Unit) {
    CampaignList {
        item { ViewHeading("Verwalten", "Flotten, Fertigung und Dienstkonto") }
        item {
            FileLink("Organisationen", "Hierarchien, Mitglieder und Dienstposten", Glyphs.Hub, Modifier.testTag("manage_organizations")) {
                open(Detail(DetailKind.ORGANIZATIONS))
            }
        }
        item { BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }

        item {
            RepublicSectionHeader(
                title = "Raumflotte",
                eyebrow = "EINSATZVERBÄNDE",
                trailing = {
                    Text("${world.fleets.size} aktiv", style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
                },
            )
        }
        if (world.fleets.isEmpty()) item { Caption("Es sind keine Flotten registriert.") }
        items(world.fleets.sortedByDescending { world.canCommand(world.playerId, it) }, key = { it.id.value }) { fleet ->
            FleetCommandCard(world, fleet, open)
        }

        item {
            RepublicSectionHeader(
                title = "Schiffsregister",
                eyebrow = "EINHEITEN IM DIENST",
                trailing = {
                    Text("${world.ships.size} Schiffe", style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
                },
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(world.ships, key = { it.id.value }) { ship ->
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

        item {
            RepublicSectionHeader("Fertigung & Werften", "ORBITALE PRODUKTION")
        }
        if (world.shipyards.isEmpty()) item { Caption("Es sind keine Werften registriert.") }
        items(world.shipyards.sortedByDescending { world.canCommission(world.playerId, it) }, key = { it.id.value }) { yard ->
            val order = world.orders.find { it.shipyardId == yard.id }
            ShipyardSummaryCard(world, yard, order, open)
        }
    }
}

@Composable
internal fun HoloNet(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val reports = remember(world.dispatches, model.reportFilter, query) {
        val q = query.trim()
        world.dispatches.asReversed().filter { dispatch ->
            val categoryMatch = when (model.reportFilter) {
                "Personal", "Lage" -> false
                "Flotte" -> dispatch.kind in setOf(DispatchKind.ARRIVAL, DispatchKind.DEPARTURE, DispatchKind.BRIEFING)
                "Werft" -> dispatch.kind in setOf(DispatchKind.ORDER, DispatchKind.COMMISSIONED)
                "Versorgung" -> dispatch.kind in setOf(DispatchKind.DISRUPTION, DispatchKind.RELIEF, DispatchKind.COMMERCE)
                else -> true
            }
            if (!categoryMatch) return@filter false
            if (q.isEmpty()) return@filter true
            val brief = world.brief(dispatch)
            val sender = world.sender(dispatch)?.name.orEmpty()
            brief.title.contains(q, true) || brief.body.contains(q, true) ||
                brief.category.contains(q, true) || sender.contains(q, true)
        }
    }
    val events = world.chronicle.recent.asReversed().filter {
        val category = model.reportFilter
        val relevant = when (category) {
            "Personal" -> it.people.isNotEmpty() && it.kind !in setOf(EventKind.FLEET_MOVEMENT, EventKind.PRODUCTION)
            "Lage" -> it.people.isEmpty() && it.kind != EventKind.CRISIS
            else -> false
        }
        relevant && listOf(it.kind.label, it.effect, it.cause).any { value -> value.contains(query.trim(), true) }
    }
    val unreadTotal = world.dispatches.count { it.id.value !in model.readDispatches }

    CampaignList {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                ViewHeading("HoloNet", "Lageberichte und Einsatzchronik")
                if (unreadTotal > 0) StatusBadge("$unreadTotal ungelesen", Republic.Blue)
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Bericht, Absender oder System filtern") },
                leadingIcon = { Icon(Glyphs.Search, null, Modifier.size(19.dp), tint = Republic.Muted) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton({ query = "" }) {
                            Icon(Glyphs.Close, "Filter leeren", Modifier.size(18.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = Republic.SmallCorner,
            )
        }
        item {
            FilterLine(listOf("Alle", "Flotte", "Werft", "Versorgung", "Personal", "Lage"), model.reportFilter, model::filterReports)
        }
        if (reports.isEmpty() && events.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Glyphs.Sensors,
                    title = "Keine Meldungen",
                    body = "Zu diesem Filter liegen aktuell keine HoloNet-Einsatzberichte vor.",
                )
            }
        }
        items(reports, key = { it.id.value }) { report ->
            ReportRow(world, report, unread = report.id.value !in model.readDispatches, showPreview = true) {
                model.markDispatchRead(report.id)
                open(Detail(DetailKind.REPORT, report.id))
            }
            RepublicHairline()
        }
        items(events, key = { it.id.value }) { event -> EventLink(event, open) }
        item { FileLink("Chronik öffnen", "Ereignisse und Jahresarchiv durchsuchen", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) } }

    }
}

@Composable
internal fun ReportRow(
    world: WorldState,
    report: Dispatch,
    unread: Boolean = false,
    showPreview: Boolean = false,
    onClick: () -> Unit,
) {
    val brief = world.brief(report)
    val sender = world.sender(report)
    val senderAllegiance = sender?.let { s ->
        world.factions.find { it.id == s.factionId }?.allegiance
    } ?: Allegiance.REPUBLIC

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box {
            if (sender != null) {
                PersonPortrait(sender, null, 42, senderAllegiance)
            } else {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(brief.color.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (report.kind == DispatchKind.DISRUPTION) Glyphs.WarningAmber else Glyphs.Article,
                        null,
                        Modifier.size(19.dp),
                        tint = brief.color,
                    )
                }
            }
            if (unread) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .background(Republic.Blue, CircleShape)
                        .border(1.5.dp, Republic.Base, CircleShape),
                )
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        brief.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = brief.color,
                    )
                    Text("·", style = MaterialTheme.typography.labelSmall, color = Republic.Subtle)
                    Text(
                        brief.channel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Republic.Subtle,
                    )
                }
                Text(timestamp(report.hour), style = MaterialTheme.typography.bodySmall, color = Republic.Subtle)
            }
            Text(
                brief.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = Republic.Paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sender != null) {
                Text(
                    "${sender.name} · ${sender.duty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showPreview) {
                Text(
                    brief.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Republic.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.padding(top = 12.dp)) { RowArrow() }
    }
}

@Composable
internal fun Profile(
    world: WorldState,
    model: CampaignViewModel,
    open: (Detail) -> Unit,
    saves: () -> Unit,
    settings: () -> Unit,
    menu: () -> Unit,
) {
    val person = world.player
    var peopleQuery by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri, forActiveCampaign = true)
    }

    CampaignList {
        item { ViewHeading("Profil", "Dienstakte · ${world.rules.mode.label}") }
        item {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    PersonPortrait(person, world.portrait, 68, Allegiance.REPUBLIC)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Eyebrow(world.playerFaction.name.uppercase(), Republic.Blue)
                        Text(person.name, style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                        Caption("${person.duty} · Herkunft ${world.system(person.origin).name}")
                        Caption(
                            listOfNotNull("${GalacticCalendar.age(person, world.hour)} Jahre", person.pronouns.takeIf { it.isNotBlank() }).joinToString(" · "),
                            color = Republic.Subtle,
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction(
                        label = if (world.portrait == null) "Porträt hinzufügen" else "Porträt ändern",
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f),
                        icon = Glyphs.AddPhotoAlternate,
                    )
                    if (world.portrait != null) {
                        SecondaryAction(
                            label = "Entfernen",
                            onClick = model::clearActivePortrait,
                            icon = Glyphs.Delete,
                        )
                    }
                }
            }
        }

        item {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Eyebrow("VOLLMACHTEN & BUDGET", Republic.Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (world.fleets.any { world.canCommand(person.id, it) }) {
                        StatusBadge("Flottenbefehle", Republic.Blue)
                    }
                    if (world.shipyards.any { world.canCommission(person.id, it) }) {
                        StatusBadge("Werftaufträge", Republic.Mint)
                    }
                }
                RepublicHairline()
                RepublicRow(
                    title = "Dienstkonto",
                    subtitle = "${number(world.account.balance.credits)} Credits · ${number(world.account.balance.alloy)} Leg. · ${number(world.account.balance.fuel)} Trb.",
                    icon = Glyphs.AccountBalance,
                    onClick = { open(Detail(DetailKind.LEDGER)) },
                    trailing = { RowArrow() },
                )
            }
        }

        item {
            RepublicSectionHeader("Kampagne", "SYSTEM & ARCHIV")
            Spacer(Modifier.height(6.dp))
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                RepublicRow("Speicherstände", "Manuell sichern, laden, importieren oder exportieren", icon = Glyphs.Save, onClick = saves, trailing = { RowArrow() })
                RepublicHairline()
                RepublicRow("Einstellungen", "Haptik, Krisenpause und Animationen", icon = Glyphs.Tune, onClick = settings, trailing = { RowArrow() })
                RepublicHairline()
                RepublicRow("Hauptmenü", "Der letzte Simulationsstand ist automatisch gesichert.", icon = Glyphs.Home, onClick = menu, trailing = { RowArrow() })
            }
        }

        item {
            FileLink("Vollständige Personalakte", "Dienstposten, Werte und Beziehungen", Glyphs.Badge, Modifier.testTag("profile_file")) {
                open(Detail(DetailKind.PERSON, person.id))
            }
            FileLink("Chronik", "Laufbahn und galaktische Ereignisse", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) }
            RepublicSectionHeader("Personalverzeichnis", "OFFIZIERE & KONTAKTE")
            OutlinedTextField(
                peopleQuery, { peopleQuery = it.take(60) }, Modifier.fillMaxWidth(),
                label = { Text("Personal suchen") }, singleLine = true,
            )
        }
        val roster = world.people.filter { it.id != person.id && (it.name.contains(peopleQuery.trim(), true) || it.duty.contains(peopleQuery.trim(), true)) }
        if (roster.isEmpty()) item { Caption("Keine passenden Personen.") }
        items(roster, key = { it.id.value }) { npc ->
            val allegiance = world.factions.first { it.id == npc.factionId }.allegiance
            RepublicRow(
                title = npc.name, subtitle = "${npc.duty} · ${allegianceLabel(allegiance)}",
                leading = { PersonPortrait(npc, null, 40, allegiance) },
                onClick = { open(Detail(DetailKind.PERSON, npc.id)) },
                trailing = { RowArrow() },
            )
            RepublicHairline()
        }

    }
}

@Composable
internal fun CampaignList(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("campaign_list"),
        contentPadding = PaddingValues(horizontal = Republic.Inset, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
internal fun ViewHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.displayMedium, color = Republic.Paper)
        Caption(subtitle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterLine(labels: List<String>, selected: String, choose: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEach { label ->
            val active = selected == label
            Surface(
                onClick = { choose(label) },
                shape = Republic.Pill,
                color = if (active) Republic.BlueDim else Republic.Base,
                border = BorderStroke(0.75.dp, if (active) Republic.Blue.copy(alpha = 0.75f) else Republic.Hairline),
                modifier = Modifier.heightIn(min = 40.dp),
            ) {
                Box(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) Republic.Paper else Republic.Muted,
                    )
                }
            }
        }
    }
}

@Composable
internal fun BalanceStrip(
    resources: Resources,
    showDailyAllocation: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().then(
            if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier,
        ),
        color = Republic.Base,
        shape = Republic.Corner,
        border = BorderStroke(0.75.dp, Republic.Hairline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Eyebrow("DIENSTKONTO", if (onClick != null) Republic.Blue else Republic.Muted)
                if (onClick != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Buchungen", style = MaterialTheme.typography.labelMedium, color = Republic.Blue)
                        RowArrow()
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ResourceMetric(
                    value = number(resources.credits),
                    label = "Credits",
                    icon = Glyphs.Credits,
                    tint = Republic.Blue,
                    delta = if (showDailyAllocation) "+360 / Tag" else null,
                    modifier = Modifier.weight(1.1f),
                )
                ResourceMetric(
                    value = number(resources.alloy),
                    label = "Legierung",
                    icon = Glyphs.Alloy,
                    tint = Republic.Neutral,
                    delta = if (showDailyAllocation) "+12 / Tag" else null,
                    modifier = Modifier.weight(0.95f),
                )
                ResourceMetric(
                    value = number(resources.fuel),
                    label = "Treibstoff",
                    icon = Glyphs.Fuel,
                    tint = Republic.Mint,
                    delta = if (showDailyAllocation) "+8 / Tag" else null,
                    modifier = Modifier.weight(0.95f),
                )
            }
        }
    }
}

@Composable
internal fun ResourceMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = Republic.Blue,
    delta: String? = null,
) {
    Column(
        modifier = modifier
            .clip(Republic.SmallCorner)
            .background(Republic.Oled.copy(alpha = 0.55f))
            .padding(horizontal = 9.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (icon != null) Icon(icon, null, Modifier.size(14.dp), tint = tint)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Republic.Paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = Republic.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (delta != null) {
            Text(
                delta,
                style = MaterialTheme.typography.labelSmall,
                color = Republic.Subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun RowArrow() {
    Icon(Glyphs.ChevronRight, null, Modifier.size(18.dp), tint = Republic.Subtle)
}

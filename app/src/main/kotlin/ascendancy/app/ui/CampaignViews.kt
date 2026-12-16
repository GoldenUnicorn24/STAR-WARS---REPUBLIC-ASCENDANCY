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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun FleetCommandCard(world: WorldState, fleet: Fleet, open: (Detail) -> Unit) {
    val openQuick = LocalQuickActionOpener.current
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val flagship = world.flagshipHull(fleet)
    val transit = fleet.voyage
    val avgCondition = ships.map { it.condition }.average().toInt().coerceIn(0, 100)
    val fleetAllegiance = world.factions.find { it.id == fleet.factionId }?.allegiance ?: Allegiance.REPUBLIC

    Surface(
        modifier = Modifier
            .fillMaxWidth().testTag("fleet_card_${fleet.id.value}")
            .clip(Republic.Corner)
            .combinedClickable(
                role = Role.Button,
                onClick = { open(Detail(DetailKind.FLEET, fleet.id)) },
                onLongClick = { openQuick(QuickTarget.FleetTarget(fleet.id)) },
            ),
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
                        Row(
                            Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FactionEmblem(fleetAllegiance, size = 15, showMedallion = false)
                            Text(fleet.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        RowArrow()
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FormationTierBadge(fleet.tier.label, allegianceColor(fleetAllegiance))
                        Text(
                            "${ships.size} Schiffe · ${world.location(fleet)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (transit != null) Republic.Mint else Republic.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
                    if (ships.isEmpty()) StatusText("Keine Schiffe zugewiesen", Republic.Muted)
                    else StatusText("Stationiert · Zustand $avgCondition %", conditionColor(avgCondition))
                    if (ships.isNotEmpty() && world.canCommand(world.playerId, fleet)) {
                        PremiumActionButton(
                            label = "Kurs setzen",
                            icon = Glyphs.AltRoute,
                            onClick = { open(Detail(DetailKind.COURSE, fleet.id)) },
                        )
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
    val activeOrders = world.activeOrdersAt(yard.id)
    val queuedCount = world.queuedOrdersAt(yard.id).size
    val leadOrder = order ?: activeOrders.firstOrNull()
    val orderDisplay = leadOrder?.let { shipyardOrderDisplay(world, it) }
    val orderArtwork = orderDisplay?.artwork
    val freeSlots = (yard.slots - activeOrders.size).coerceAtLeast(0)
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
                if (orderArtwork != null && hasArtwork(orderArtwork, variant = "thumbnail")) {
                    Box(
                        Modifier
                            .size(92.dp, 52.dp)
                            .clip(Republic.SmallCorner)
                            .border(0.75.dp, Republic.Blue.copy(alpha = 0.45f), Republic.SmallCorner),
                    ) {
                        Artwork(orderArtwork, Modifier.fillMaxSize(), variant = "thumbnail")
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
                    if (leadOrder != null && orderDisplay != null) {
                        val queueSuffix = if (queuedCount > 0) " · +$queuedCount wartend" else ""
                        Caption(
                            "${orderDisplay.name} · ${duration(leadOrder.readyHour - world.hour)} bis Abschluss$queueSuffix",
                            color = Republic.Blue,
                        )
                    } else {
                        val slotLabel = if (freeSlots == 1) "1 freier Werftplatz" else "$freeSlots freie Werftplätze"
                        Caption("$slotLabel · Bereit für Bauauftrag", color = Republic.Mint)
                    }
                }
            }
            if (leadOrder != null) {
                val progress = ((world.hour - leadOrder.startHour).toFloat() /
                    (leadOrder.readyHour - leadOrder.startHour).coerceAtLeast(1L)).coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    RepublicProgressBar(progress, color = Republic.Blue)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            if (leadOrder.repairOf == null) "Fertigung läuft · ${activeOrders.size}/${yard.slots}" else "Reparatur läuft",
                            style = MaterialTheme.typography.labelSmall,
                            color = Republic.Muted,
                        )
                        Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.labelSmall, color = Republic.Blue)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HoloEventRow(world: WorldState, event: WorldEvent, onClick: () -> Unit) {
    val leadPerson = event.people.singleOrNull()?.let { world.peopleById[it] }
    val leadOrg = event.organizations.singleOrNull()?.let { world.organizationsById[it] }
    val color = eventKindColor(event.kind)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        when {
            leadPerson != null -> PersonPortrait(world, leadPerson.id, 42)
            leadOrg != null -> OrganizationEmblem(leadOrg, world, size = 42)
            else -> Box(
                Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Glyphs.Article, null, Modifier.size(19.dp), tint = color)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(event.kind.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = color)
                Text(timestamp(event.hour), style = MaterialTheme.typography.bodySmall, color = Republic.Subtle)
            }
            Text(event.effect, style = MaterialTheme.typography.titleMedium, color = Republic.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val contextLine = listOfNotNull(
                event.cause.takeIf { it.isNotBlank() },
                leadOrg?.name,
                event.systemId?.let { world.systemsById[it]?.name },
            ).joinToString(" · ")
            if (contextLine.isNotBlank()) {
                Text(contextLine, style = MaterialTheme.typography.bodySmall, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.padding(top = 12.dp)) { RowArrow() }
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
    val senderOrg = sender?.let { world.primaryMembership(it.id)?.let { m -> world.organizationsById[m.organizationId] } }
    val urgent = report.kind == DispatchKind.DISRUPTION

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (urgent) Modifier
                    .clip(Republic.SmallCorner)
                    .background(Republic.AmberDim.copy(alpha = 0.42f))
                    .border(0.75.dp, Republic.Amber.copy(alpha = 0.45f), Republic.SmallCorner)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                else Modifier.padding(vertical = 10.dp),
            )
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box {
            if (sender != null) {
                PersonPortrait(world, sender.id, 44)
            } else {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(brief.color.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (urgent) Glyphs.WarningAmber else Glyphs.Article,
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
                        .background(if (urgent) Republic.Amber else Republic.Blue, CircleShape)
                        .border(1.5.dp, Republic.Base, CircleShape),
                )
            }
            if (senderOrg != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Republic.Oled)
                        .border(0.75.dp, organizationAccent(senderOrg, world).copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        organizationSealIcon(senderOrg),
                        null,
                        Modifier.size(11.dp),
                        tint = organizationAccent(senderOrg, world),
                    )
                }
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(brief.category, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = brief.color)
                Text(
                    timestamp(report.hour),
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Subtle,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                brief.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = Republic.Paper,
            )
            if (sender != null) {
                Text(
                    "${sender.name} · ${senderOrg?.name ?: sender.duty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Muted,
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
    val playerRank = world.primaryRank(person.id)
    val playerMembership = world.primaryMembership(person.id)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri, forActiveCampaign = true)
    }

    CampaignList {
        item { ViewHeading("Person", "Dienstakte · ${world.rules.mode.label}") }
        item {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(15.dp),
                ) {
                    PersonPortrait(world, person.id, 80)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FactionEmblem(world.allegianceOf(person), size = 16, showMedallion = false)
                            Eyebrow(world.playerFaction.name.uppercase(), Republic.Blue)
                        }
                        Text(person.name, style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                        if (playerRank != null) {
                            Text(playerRank.name, style = MaterialTheme.typography.titleMedium, color = trackAccent(playerRank.track))
                        }
                        Caption(world.activePositionsOf(person.id).joinToString(" · ") { it.name }.ifBlank { person.duty })
                        Caption("Herkunft ${world.system(person.origin).name}")
                        val ageVal = GalacticCalendar.age(person, world.hour)
                        val bioBase = person.biologicalAge
                        val ageLabel = if (person.isClone && bioBase != null) {
                            "$ageVal J. chron. · ${bioBase + ((ageVal - person.age).coerceAtLeast(0) * 2)} J. biol. (Klon)"
                        } else "$ageVal Jahre"
                        Caption(
                            listOfNotNull(ageLabel, person.gender.takeIf { it.isNotBlank() }, person.pronouns.takeIf { it.isNotBlank() }).joinToString(" · "),
                            color = Republic.Subtle,
                        )
                    }
                }
                CompactMetricStrip(
                    listOf(
                        Triple("ERFAHRUNG", person.condition.experience.toString(), Republic.Blue),
                        Triple("LEISTUNG", playerMembership?.assessment?.toString() ?: "—", Republic.Mint),
                        Triple("RUF", person.condition.reputation.toString(), Republic.Paper),
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PremiumSecondaryButton(
                        label = if (world.portrait == null) "Porträt hinzufügen" else "Porträt ändern",
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f),
                        icon = Glyphs.AddPhotoAlternate,
                    )
                    if (world.portrait != null) {
                        PremiumDestructiveButton(
                            label = "Entfernen",
                            onClick = model::clearActivePortrait,
                            modifier = Modifier.weight(0.75f),
                            icon = Glyphs.Delete,
                        )
                    }
                }
            }
        }

        item {
            FileLink("Vollständige Personalakte", "Lebenslauf, Fähigkeiten, Beziehungen und Laufbahn", Glyphs.Badge, Modifier.testTag("profile_file")) {
                open(Detail(DetailKind.PERSON, person.id))
            }
        }

        item {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Eyebrow("DIENSTMITTEL & PRIVATES KONTO", Republic.Muted)
                KeyValueRow("Privat", "${number(world.accounts.find { it.id == person.accountId }?.balance?.credits ?: 0)} Credits")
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

        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { ResponsibilityPanel(world, open) } }

        item {
            RepublicSectionHeader("Kampagne", "SYSTEM & ARCHIV")
            Spacer(Modifier.height(6.dp))
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                RepublicRow("Speicherstände", "Manuell sichern, laden, importieren oder exportieren", icon = Glyphs.Save, onClick = saves, trailing = { RowArrow() })
                RepublicHairline()
                RepublicRow("Einstellungen", "Haptik, Krisenpause, Animationen & Grafikbestand", icon = Glyphs.Tune, onClick = settings, trailing = { RowArrow() })
                RepublicHairline()
                RepublicRow("Hauptmenü", "Der letzte Simulationsstand ist automatisch gesichert.", icon = Glyphs.Home, onClick = menu, trailing = { RowArrow() })
            }
        }

        item {
            FileLink("Chronik", "Laufbahn und galaktische Ereignisse", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) }
        }
    }
}

@Composable
internal fun CampaignList(
    modifier: Modifier = Modifier,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.fillMaxSize().testTag("campaign_list"),
        // Room below, so that the last row can be moved clear of a notice.
        contentPadding = PaddingValues(start = Republic.Inset, end = Republic.Inset, top = 16.dp, bottom = 88.dp),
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
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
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
    Column(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Dienstkonto", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
            if (onClick != null) {
                Text("Buchungen", style = MaterialTheme.typography.labelLarge, color = Republic.Blue)
                RowArrow()
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable
            fun RowScope.balance(label: String, amount: Long, daily: Long) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
                    Text(number(amount), style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
                    if (showDailyAllocation) Text("+${number(daily)} / Tag", style = MaterialTheme.typography.bodySmall, color = Republic.Mint)
                }
            }
            val daily = ascendancy.simulation.Simulation.dailyAllocation
            balance("Credits", resources.credits, daily.credits)
            balance("Legierung", resources.alloy, daily.alloy)
            balance("Treibstoff", resources.fuel, daily.fuel)
        }
        RepublicHairline()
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
            .padding(vertical = 4.dp),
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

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

@Composable
internal fun Today(world: WorldState, wide: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    val operation = world.corridor
    val phase = operation.status
    val player = world.player
    val playerRank = world.primaryRank(player.id)
    val playerMembership = world.primaryMembership(player.id)
    val playerOrg = playerMembership?.let { world.organizationsById[it.organizationId] }
    val activePositions = world.activePositionsOf(player.id)
    val commandFleets = world.fleets.filter { world.canCommand(player.id, it) }
    val commandYards = world.shipyards.filter { world.canCommission(player.id, it) }
    val flagshipFleet = commandFleets.firstOrNull()
    val destination = Detail(DetailKind.SYSTEM, operation.systemId)
    val managedOrgs = world.organizations.filter {
        world.hasAuthority(player.id, it.id, Permission.APPOINT) ||
            world.hasAuthority(player.id, it.id, Permission.RECOMMEND)
    }
    val pendingApplications = world.applications.filter { app ->
        val pos = world.positionsById[app.positionId] ?: return@filter false
        world.hasAuthority(player.id, pos.organizationId, Permission.APPOINT) || app.personId == player.id
    }
    val openVacanciesInScope = world.positions.count { pos ->
        pos.id !in world.appointmentsByPosition &&
            (managedOrgs.any { it.id == pos.organizationId } || pos.organizationId == playerOrg?.id)
    }
    val shortageSystems = world.systems.filter { it.economy?.shortage == true }
    val isHighCommand = managedOrgs.size >= 2 || commandFleets.size > 1
    val isStaffOfficer = commandFleets.isEmpty() && commandYards.isEmpty()

    val openQuick = LocalQuickActionOpener.current

    val commanderHeader: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { open(Detail(DetailKind.PERSON, player.id)) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PersonPortrait(world, player.id, 56)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(player.name, style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                val post = activePositions.firstOrNull { it.organizationId == playerOrg?.id }
                val office = post?.name ?: player.duty
                val rankPart = playerRank?.name?.takeUnless { office.startsWith(it, ignoreCase = true) }
                val org = playerOrg?.name?.takeUnless { office.contains(it, ignoreCase = true) }
                Text(listOfNotNull(rankPart, office, org).distinct().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
                // A second office is shown with its own rank, never merged into the first.
                activePositions.filter { it.id != post?.id && post != null }.forEach { second ->
                    val rank = world.membershipsByPerson[player.id].orEmpty().find { it.organizationId == second.organizationId }?.let { world.ranksById[it.rankId] }
                    Text(listOfNotNull(rank?.name?.takeUnless { second.name.startsWith(it, true) }, second.name).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = trackAccent(rank?.track))
                }
                Text(if (world.travelling(player.id)) "Auf Reisen" else listOfNotNull(world.system(player.locationId).name,
                    player.aboard?.let { "an Bord · ${world.fleetsById[it]?.name}" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = Republic.Subtle)
            }
            FactionEmblem(world.allegianceOf(player), size = 24, showMedallion = false)
            RowArrow()
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    val briefingHero: @Composable () -> Unit = {
        val heroArt = when {
            !isStaffOfficer && phase == CorridorStatus.DISRUPTED && hasArtwork(AssetId("system.vulpter")) -> AssetId("system.vulpter")
            isStaffOfficer && hasArtwork(AssetId("system.coruscant")) -> AssetId("system.coruscant")
            hasArtwork(AssetId("system.kuat")) -> AssetId("system.kuat")
            else -> ArtCatalog.Opening
        }
        val statusColor = when {
            !isStaffOfficer && phase == CorridorStatus.DISRUPTED -> Republic.Amber
            isStaffOfficer -> Republic.Blue
            phase == CorridorStatus.SECURED -> Republic.Mint
            else -> Republic.Blue
        }
        Box(Modifier.fillMaxWidth().clip(Republic.SmallCorner).background(Republic.Base)) {
            Artwork(heroArt, Modifier.matchParentSize(), alignment = Alignment.TopEnd)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, 0.32f to Republic.Oled.copy(alpha = 0.68f), 0.72f to Republic.Base,
            )))
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 72.dp, bottom = 16.dp)
                    .widthIn(max = if (wide) 520.dp else 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    when {
                        !isStaffOfficer && phase == CorridorStatus.DISRUPTED -> "Krise · Vulpter"
                        isStaffOfficer -> player.originTrack?.let { "Laufbahn · $it" } ?: "Persönliche Laufbahn"
                        isHighCommand -> "Sektorlage · Oberkommando"
                        else -> "Korridor Vulpter"
                    },
                    style = MaterialTheme.typography.labelLarge, color = statusColor,
                )
                Text(
                    when {
                        !isStaffOfficer && phase == CorridorStatus.DISRUPTED -> "Versorgung unterbrochen"
                        isStaffOfficer -> player.duty.ifBlank { "Dienstposten & Aufstieg" }
                        phase == CorridorStatus.SECURED -> "Korridor gesichert"
                        isHighCommand -> "Bereit für den Einsatz"
                        else -> "Bereit für den Einsatz"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Republic.Paper,
                )
                Caption(
                    when {
                        !isStaffOfficer && phase == CorridorStatus.DISRUPTED -> "Separatistische Störsignale blockieren Vulpter. Ein Verband vor Ort sichert den Transit."
                        player.originTrack == "Zivilleben" -> "Deine Schicht, deine Leute und die Reisen dazwischen. Ob du mehr willst, entscheidest du."
                        player.originTrack == "Klonsoldat" -> "Dienst im Trupp, ohne eigenes Kommando. Eine Beförderung ist möglich, aber nie Pflicht."
                        isStaffOfficer && player.originTrack == OriginTrack.JEDI.label ->
                            "Trainiere Disziplin und Diplomatie, pflege die Verbindung zu deiner Mentorin und erfülle die Voraussetzungen für den Ritterrang."
                        isStaffOfficer && player.isClone ->
                            "Entwickle Taktik, Führung und Kampferfahrung innerhalb der 1. Einsatzlegion und qualifiziere dich für höhere Kommandoposten."
                        isStaffOfficer ->
                            "Baue Fähigkeiten aus, pflege Kontakte zu Mentoren und bewirb dich auf offene Stellen deiner Organisation."
                        phase == CorridorStatus.SECURED -> "Der Transit ist wieder offen. Die Orbitalwerft kann den Verband gezielt verstärken."
                        isHighCommand -> "${commandFleets.size} Verbände, ${managedOrgs.size} geführte Organisationen und ${shortageSystems.size} Engpässe im Blick."
                        else -> "Kuat meldet Einsatzbereitschaft. Die zivile Route durch Vulpter steht unter Beobachtung."
                    },
                    color = Republic.Paper.copy(alpha = 0.85f),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isStaffOfficer) {
                        val trainSkill = when {
                            player.originTrack == OriginTrack.JEDI.label -> Skill.DISCIPLINE
                            player.isClone -> Skill.TACTICS
                            else -> Skill.LEADERSHIP
                        }
                        val trainCooldown = player.lastTrainingHour?.let { world.hour - it < 24 } == true
                        key(trainCooldown) {
                            PrimaryAction(
                                label = if (trainCooldown) "Personalakte öffnen" else "${trainSkill.label} trainieren",
                                onClick = {
                                    if (trainCooldown) open(Detail(DetailKind.PERSON, player.id))
                                    else model.submit { id, actor -> ascendancy.simulation.SocietyOrder.Train(id, actor, trainSkill) }
                                },
                                icon = Glyphs.TrendingUp,
                            )
                        }
                        SecondaryAction(
                            label = "Offene Stellen",
                            onClick = { open(Detail(DetailKind.ORGANIZATIONS)) },
                            icon = Glyphs.AccountTree,
                        )
                    } else {
                        val showFleet = flagshipFleet?.takeIf { phase == CorridorStatus.WATCH }
                        PrimaryAction(
                            label = if (showFleet != null) "Einsatzverband öffnen" else "Vulpter öffnen",
                            onClick = { open(showFleet?.let { Detail(DetailKind.FLEET, it.id) } ?: destination) },
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                        )
                        if (!isStaffOfficer && phase == CorridorStatus.DISRUPTED && flagshipFleet != null && flagshipFleet.voyage == null) {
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
    }

    // Role-Adaptive Priority Strip (High Command / Officer / Commander)
    val rolePrioritySection: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isStaffOfficer) {
                RepublicSectionHeader("Verfassung & Kontakte", "PERSÖNLICHER STATUS")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VitalGaugeTile("Gesundheit", player.condition.health, Modifier.weight(1f), suffix = "%")
                    VitalGaugeTile("Moral", player.condition.morale, Modifier.weight(1f), suffix = "%")
                    VitalGaugeTile("Stress", player.condition.stress, Modifier.weight(1f), inverted = true, suffix = "%")
                }
                val topContacts = world.relationshipsByPerson[player.id].orEmpty().take(3)
                if (topContacts.isNotEmpty()) {
                    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                        topContacts.forEachIndexed { idx, rel ->
                            val other = world.peopleById[rel.to] ?: return@forEachIndexed
                            if (idx > 0) RepublicHairline()
                            RepublicRow(
                                title = other.name,
                                subtitle = "${other.duty} · Vertrauen ${rel.trust} · Respekt ${rel.respect}",
                                leading = { PersonPortrait(world, other.id, 38) },
                                onClick = { open(Detail(DetailKind.PERSON, other.id)) },
                                trailing = { RowArrow() },
                            )
                        }
                    }
                }
            } else if (isHighCommand || pendingApplications.isNotEmpty() || openVacanciesInScope > 0) {
                SectionTitle("Führung & Personal")
                CompactMetricStrip(
                    listOf(
                        Triple("ORGS", managedOrgs.size.toString(), Republic.Blue),
                        Triple("OFFEN", openVacanciesInScope.toString(), if (openVacanciesInScope > 0) Republic.Amber else Republic.Mint),
                        Triple("ANTRÄGE", pendingApplications.size.toString(), if (pendingApplications.isNotEmpty()) Republic.Mint else Republic.Muted),
                    ),
                )
                if (pendingApplications.isNotEmpty()) {
                    pendingApplications.take(2).forEach { app ->
                        val pos = world.positionsById[app.positionId] ?: return@forEach
                        val cand = world.peopleById[app.personId] ?: return@forEach
                        FileLink("${pos.name} · ${cand.name}", "Bewerbung prüfen oder empfehlen", Glyphs.Badge, tint = Republic.Amber) {
                            open(Detail(DetailKind.POSITION, pos.id))
                        }
                    }
                }
            }
        }
    }

    val operationsSection: @Composable () -> Unit = {
        if (!isStaffOfficer) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (world.battles.isNotEmpty() || world.groundOperations.isNotEmpty()) {
                    SectionTitle("Aktive Gefechte")
                    world.battles.forEach { battle ->
                        FileLink(
                            "Raumgefecht · ${world.system(battle.systemId).name}",
                            "${battle.phase.label} · Nächste Phase ${duration(battle.nextPhaseHour - world.hour)}",
                            Glyphs.Shield,
                            Republic.Red,
                        ) { open(Detail(DetailKind.BATTLE, battle.id)) }
                    }
                    world.groundOperations.forEach { op ->
                        FileLink(
                            "Bodenoperation · ${world.system(op.systemId).name}",
                            "${op.phase.label} · Nächste Phase ${duration(op.nextPhaseHour - world.hour)}",
                            Glyphs.Flag,
                            Republic.Crimson,
                        ) { open(Detail(DetailKind.GROUND_OP, op.id)) }
                    }
                }
                SectionTitle("Aktive Operationen")
                commandFleets.forEach { FleetCommandCard(world, it, open) }
                commandYards.forEach { yard ->
                    ShipyardSummaryCard(world, yard, world.activeOrdersAt(yard.id).firstOrNull(), open)
                }
            }
        }
    }

    val feedSection: @Composable () -> Unit = {
        val recentDispatches = world.dispatches.asReversed().take(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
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
            contentPadding = PaddingValues(horizontal = Republic.Inset, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { commanderHeader() }
            item { briefingHero() }
            item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { PersonalSection(world, model, open) } }
            item { DutyPanel(world, model, open) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        rolePrioritySection()
                        operationsSection()
                    }
                    Column(Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) }
                        feedSection()
                    }
                }
            }
        }
    } else {
        CampaignList {
            item { commanderHeader() }
            item { briefingHero() }
            item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { PersonalSection(world, model, open) } }
            item { DutyPanel(world, model, open) }
            item { BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }
            if (isHighCommand || pendingApplications.isNotEmpty() || isStaffOfficer) {
                item { rolePrioritySection() }
                item { operationsSection() }
            } else {
                item { operationsSection() }
                item { rolePrioritySection() }
            }
            item { feedSection() }
        }
    }
}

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
internal fun Manage(world: WorldState, wide: Boolean, open: (Detail) -> Unit) {
    var manageTab by rememberSaveable { mutableStateOf("Übersicht") }
    val catalog = ascendancy.app.art.currentArtCatalog()

    Column(Modifier.fillMaxSize()) {
        if (!wide) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Republic.Oled)
                    .padding(horizontal = Republic.Inset, vertical = 4.dp),
            ) {
                ScrollableTabs(
                    options = listOf("Übersicht", "Bodenkräfte", "Staffeln", "Gefechte"),
                    selected = manageTab,
                    onSelect = { manageTab = it },
                )
            }
            RepublicHairline()
        }

        CampaignList(Modifier.weight(1f)) {
            item {
                val military = world.responsibilities(world.playerId).any { it.military }
                ViewHeading(if (military) "Kommando" else "Dienst", "Flotten, Fertigung und Dienstkonto")
                if (!military) Caption("Du hast keine Befehlsgewalt über diese Einheiten. Akten und offene Stellen kannst du einsehen.")
            }
            if (wide) {
                item {
                    ScrollableTabs(
                        options = listOf("Übersicht", "Bodenkräfte", "Staffeln", "Gefechte"),
                        selected = manageTab,
                        onSelect = { manageTab = it },
                    )
                }
            }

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

            else -> {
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
                item { BalanceStrip(world.account.balance, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }

                val ownFleets = world.fleets.filter { world.rules.mode == GameMode.CREATIVE || it.factionId == world.player.factionId }
                val ownShips = world.ships.filter { ship -> ownFleets.any { it.id == ship.fleetId } }
                val ownYards = world.shipyards.filter { world.rules.mode == GameMode.CREATIVE || it.factionId == world.player.factionId }

                item {
                    RepublicSectionHeader(
                        title = "Raumflotte",
                        eyebrow = "EINSATZVERBÄNDE",
                        trailing = {
                            Text("${ownFleets.size} aktiv", style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
                        },
                    )
                }
                if (ownFleets.isEmpty()) item { Caption("Es sind keine Flotten registriert.") }
                items(ownFleets.sortedByDescending { world.canCommand(world.playerId, it) }, key = { it.id.value }) { fleet ->
                    FleetCommandCard(world, fleet, open)
                }

                item {
                    RepublicSectionHeader(
                        title = "Schiffsregister",
                        eyebrow = "EINHEITEN IM DIENST",
                        trailing = {
                            Text("${ownShips.size} Schiffe", style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
                        },
                    )
                }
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

                item {
                    RepublicSectionHeader("Fertigung & Werften", "ORBITALE PRODUKTION")
                }
                if (ownYards.isEmpty()) item { Caption("Es sind keine Werften registriert.") }
                items(ownYards.sortedByDescending { world.canCommission(world.playerId, it) }, key = { it.id.value }) { yard ->
                    val order = world.activeOrdersAt(yard.id).firstOrNull()
                    ShipyardSummaryCard(world, yard, order, open)
                }
            }
        }
        }
    }
}

@Composable
internal fun HoloNet(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val reports = remember(world.dispatches, world.people, world.appointments, world.fleets, world.shipyards, model.reportFilter, query) {
        val q = query.trim()
        world.dispatches.asReversed().filter { dispatch ->
            val categoryMatch = when (model.reportFilter) {
                "Personal", "Lage" -> false
                "Flotte" -> dispatch.kind in setOf(
                    DispatchKind.NAVAL, DispatchKind.ARRIVAL, DispatchKind.DEPARTURE, DispatchKind.BRIEFING,
                    DispatchKind.BATTLE, DispatchKind.GROUND_OP, DispatchKind.SQUADRON, DispatchKind.TRAINING, DispatchKind.MISSION,
                )
                "Werft" -> dispatch.kind in setOf(DispatchKind.ORDER, DispatchKind.COMMISSIONED, DispatchKind.SQUADRON)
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
            ViewHeading("Kontakte", "Menschen, HoloNet-Berichte und Chronik · $unreadTotal ungelesen")
        }
        item { Column { ContactList(world, open) } }
        item { RepublicSectionHeader("HoloNet", "MELDUNGEN") }
        item {
            PremiumTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                placeholder = "Bericht, Absender oder System filtern",
                leadingIcon = Glyphs.Search,
            )
        }
        item {
            ScrollableTabs(
                options = listOf("Alle", "Flotte", "Werft", "Versorgung", "Personal", "Lage"),
                selected = model.reportFilter,
                onSelect = model::filterReports,
            )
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
        items(events, key = { it.id.value }) { event ->
            HoloEventRow(world, event) { open(Detail(DetailKind.EVENT, event.id)) }
            RepublicHairline()
        }
        item { FileLink("Chronik öffnen", "Ereignisse und Jahresarchiv durchsuchen", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) } }

    }
}

@Composable
private fun HoloEventRow(world: WorldState, event: WorldEvent, onClick: () -> Unit) {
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
    val openQuick = LocalQuickActionOpener.current
    val person = world.player
    val playerRank = world.primaryRank(person.id)
    val playerMembership = world.primaryMembership(person.id)
    val partner = world.partnerOf(person.id)
    var peopleQuery by rememberSaveable { mutableStateOf("") }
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

        if (partner != null) {
            item {
                val rel = world.relationshipsByPerson[person.id].orEmpty().find { it.to == partner.id }
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow("PARTNERSCHAFT", Color(0xFFE09CC0))
                        Icon(Glyphs.Heart, "Partnerschaft", Modifier.size(16.dp), tint = Color(0xFFE09CC0))
                    }
                    RepublicRow(
                        title = partner.name,
                        subtitle = "${partner.duty}" + (rel?.let { " · Zuneigung ${it.affection} · Vertrauen ${it.trust}" }.orEmpty()),
                        leading = { PersonPortrait(world, partner.id, 44) },
                        onClick = { open(Detail(DetailKind.PERSON, partner.id)) },
                        onLongClick = { openQuick(QuickTarget.PersonTarget(partner.id)) },
                        trailing = { RowArrow() },
                    )
                }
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
            FileLink("Vollständige Personalakte", "Fähigkeiten, Beziehungen und Karriere-Zeitleiste", Glyphs.Badge, Modifier.testTag("profile_file")) {
                open(Detail(DetailKind.PERSON, person.id))
            }
            FileLink("Chronik", "Laufbahn und galaktische Ereignisse", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) }
            RepublicSectionHeader("Personalverzeichnis", "OFFIZIERE & KONTAKTE · LANGDRUCK FÜR AKTIONEN")
            PremiumTextField(
                value = peopleQuery,
                onValueChange = { peopleQuery = it.take(60) },
                placeholder = "Personal suchen (${world.people.size - 1 - world.unmet.size})",
                leadingIcon = Glyphs.Search,
            )
        }
        val roster = world.people.filter { it.id != person.id && it.id !in world.unmet && (it.name.contains(peopleQuery.trim(), true) || it.duty.contains(peopleQuery.trim(), true)) }
        if (roster.isEmpty()) item { Caption("Keine passenden Personen.") }
        items(roster, key = { it.id.value }) { npc ->
            val allegiance = world.allegianceOf(npc)
            val rank = world.primaryRank(npc.id)
            RepublicRow(
                title = npc.name,
                subtitle = listOfNotNull(rank?.name, npc.duty, allegianceLabel(allegiance)).distinct().joinToString(" · "),
                leading = { PersonPortrait(world, npc.id, 40) },
                onClick = { open(Detail(DetailKind.PERSON, npc.id)) },
                onLongClick = { openQuick(QuickTarget.PersonTarget(npc.id)) },
                trailing = { RowArrow() },
            )
            RepublicHairline()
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
        contentPadding = PaddingValues(start = Republic.Inset, end = Republic.Inset, top = 16.dp, bottom = 24.dp),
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

@Composable
private fun DutyPanel(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val service = world.service
    val job = remember(world) { DutyDesk.current(world) }
    val modifier = Modifier.fillMaxWidth()
    RepublicPanel(modifier, color = Republic.Base) {
        Eyebrow("DIENSTJOURNAL · ${job?.phase?.label ?: "Pause"}", Republic.Blue)
        if (job == null) {
            if (service.available > world.hour) SecondaryAction("Bis zum nächsten Angebot", {
                model.nextDuty((service.available - world.hour).toInt())
            }, modifier)
            else Caption("Kein aktiver Dienstposten. Im Profil findest du offene Stellen.")
            return@RepublicPanel
        }
        Text(job.title, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
        val military = job.fleet != null && job.steps.isNotEmpty()
        Caption(world.system(job.system).name + " · " + (world.organizationsById[job.organization]?.name ?: "") +
            if (military) "" else " · ${job.skill.label} ${world.player.skills[job.skill]} / ${DutyDesk.difficulty(world, job)}")
        world.groundFormations.find { it.commanderId == world.playerId && world.canCommandGround(world.playerId, it) }?.let { team ->
            TextButton({ open(Detail(DetailKind.FORMATION, team.id)) }) { Text("${team.name} · ${team.readiness} %") }
        }
        if (job.unit != null) Caption("Schutzdienst kostet 5 Versorgung. Bereitschaft beeinflusst die Prüfung.")
        fun act(action: DutyAction) = model.submit { id, actor -> SocietyOrder.Service(id, actor, job.serial, action) }
        if (job.steps.isNotEmpty()) DutyChainView(world, job, model, open) { act(it) }
        if (job.steps.isEmpty() || job.phase.terminal || job.phase == DutyPhase.OFFER) when (job.phase) {
            DutyPhase.OFFER -> {
                Caption((if (job.required) "Dienstbefehl" else "Freiwillig") + " · " + (if (job.steps.isEmpty()) "120 h ab Annahme" else "Frist nach Reiseweg") +
                    " · Erfolg +${if (job.steps.isEmpty() || job.kind == DutyKind.SHIFT) 3 else 4} Ruf, Teilerfolg +1, Scheitern −2")
                PrimaryAction("Annehmen", { act(DutyAction.ACCEPT) }, modifier.testTag("duty_accept"))
                TextButton({ act(DutyAction.DECLINE) }) { Text(if (job.required) "Verweigern · −2 Ruf, 24 h Pause" else "Ablehnen · 24 h Pause") }
            }
            DutyPhase.ASSIGNED -> {
                Caption("Noch ${(job.deadline ?: world.hour) - world.hour} h · ${if (job.fleet != null) "zzgl. Flugzeit" else "inkl. Auswertung"}")
                val direct = when (job.kind) {
                    DutyKind.TRAINING -> "Prüfung antreten"
                    DutyKind.MEDIATION -> "Direkt vermitteln"
                    DutyKind.AUDIT -> "Stichprobe prüfen"
                    DutyKind.REUNION -> "Direkt antworten"
                    DutyKind.PATROL -> "Patrouille starten"
                    else -> "Auftrag ausführen"
                }
                SecondaryAction("$direct · ${DutyDesk.hours(job, false)} h", { act(DutyAction.DIRECT) }, modifier)
                PrimaryAction("Mit Vorbereitung · ${DutyDesk.hours(job, true)} h (+22)", { act(DutyAction.CAREFUL) },
                    modifier.testTag("duty_careful"))
                if (DutyDesk.canLeadTeam(world, job)) SecondaryAction("Team anleiten · ${DutyDesk.hours(job, DutyAction.TEACH)} h (+14)", { act(DutyAction.TEACH) }, modifier)
                else if (service.instructor) Caption("Team anleiten: Vor Ort ist gerade niemand aus deiner Organisation.")
            }
            DutyPhase.WORK, DutyPhase.WAIT -> {
                val left = ((job.ready ?: world.hour) - world.hour).coerceIn(1,100).toInt()
                key(world.hour) { PrimaryAction("Vorspulen · bis zu $left h", { model.nextDuty(left) }, modifier.testTag("duty_time")) }
            }
            else -> PrimaryAction("Bericht abgeben", { act(DutyAction.FILE) }, modifier.testTag("duty_file"))
        }
        if (!job.phase.terminal && job.phase != DutyPhase.OFFER)
            TextButton({ act(DutyAction.ABORT) }) { Text(if (job.required) "Abbrechen · −2 Ruf" else "Abbrechen · −1 Ruf") }
        Caption(when {
            job.kind == DutyKind.SHIFT -> "Persönlicher Dienst ohne Aufstiegszwang"
            service.instructor -> "Ausbilderqualifikation · Team anleiten, wenn Kollegen vor Ort sind"
            service.qualified -> "Fachprüfung bestanden (+5) · Ausbilder ab 8 Erfolgen und Rücksprache"
            else -> "Fachprüfung · ${service.passed.size}/3 verschiedene Aufgaben erfolgreich"
        })
        Caption("${service.successes} Erfolge · ${service.last}")
        ascendancy.simulation.ServiceReview.all(world).forEach { review ->
            Caption("${review.rank.name} · ${review.position.name}")
            if (review.reason == null) SecondaryAction("Beförderung beantragen", {
                model.submit { id, actor -> SocietyOrder.Review(id, actor, review.position.id) }
            }, modifier) else Caption(review.reason.orEmpty())
        }
        TextButton({ open(Detail(DetailKind.PERSON, job.issuer)) }) {
            Text("Kontakt · ${world.peopleById[job.issuer]?.name}")
        }
    }
}

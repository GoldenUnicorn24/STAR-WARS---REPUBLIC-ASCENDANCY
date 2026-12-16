package ascendancy.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.Order
import ascendancy.simulation.Quote
import ascendancy.simulation.Rules

@Composable
internal fun DetailContent(
    world: WorldState,
    detail: Detail,
    model: CampaignViewModel,
    open: (Detail) -> Unit,
    close: () -> Unit,
    clock: () -> Unit,
    embedded: Boolean = false,
    resumeBattle: () -> Unit = {},
) {
    val subject = detail.id
    val isFavorite = detail.key in model.favorites
    val canBookmark = detail.canBookmark

    Column(Modifier.fillMaxSize().background(if (embedded) Republic.Base else Republic.Oled)) {
        // Dedicated crisp Detail AppBar
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(close) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück", tint = Republic.Paper)
            }
            Text(
                text = when (detail.kind) {
                    DetailKind.FLEET -> "Verbandsakte"
                    DetailKind.SHIP -> "Schiffsakte"
                    DetailKind.SYSTEM -> "Systemakte"
                    DetailKind.PERSON -> "Personalakte"
                    DetailKind.YARD -> "Orbitalwerft"
                    DetailKind.REPORT -> "HoloNet-Bericht"
                    DetailKind.COURSE -> "Flugbefehl"
                    DetailKind.BUILD -> "Bauauftrag"
                    DetailKind.LEDGER -> "Dienstkonto"
                    DetailKind.BODY -> "Himmelskörper"
                    DetailKind.ORGANIZATION -> "Organisationsakte"
                    DetailKind.ORGANIZATIONS -> "Organisationsverzeichnis"
                    DetailKind.POSITION -> "Dienstposten"
                    DetailKind.CHRONICLE -> "Chronik"
                    DetailKind.EVENT -> "Ereignisakte"
                    DetailKind.FORMATION -> "Bodenverband"
                    DetailKind.TRAINING -> "Ausbildungsstätte"
                    DetailKind.BATTLE -> "Raumgefecht"
                    DetailKind.GROUND_OP -> "Bodenoperation"
                },
                style = MaterialTheme.typography.titleMedium,
                color = Republic.Paper,
                modifier = Modifier.weight(1f),
            )
            if (canBookmark) {
                IconButton({ model.toggleFavorite(detail.key) }) {
                    Icon(
                        if (isFavorite) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                        if (isFavorite) "Aus Favoriten entfernen" else "Zu Favoriten hinzufügen",
                        tint = if (isFavorite) Republic.Blue else Republic.Muted,
                    )
                }
            }
            if (!embedded) {
                ClockPill(model.speed, clock)
            }
        }
        RepublicHairline()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Republic.Inset, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (detail.kind) {
                DetailKind.FLEET -> world.fleets.find { it.id == subject }?.let { FleetFile(world, it, open, model, close) } ?: Missing()
                DetailKind.SHIP -> world.ships.find { it.id == subject }?.let { ShipFile(world, it, open, model) } ?: Missing()
                DetailKind.SYSTEM -> world.systems.find { it.id == subject }?.let { SystemFile(world, it, model, open) } ?: Missing()
                DetailKind.PERSON -> world.peopleById[subject]?.let { CharacterFile(world, it, model, open) } ?: Missing()
                DetailKind.YARD -> world.shipyards.find { it.id == subject }?.let { ShipyardFile(world, it, model, open) } ?: Missing()
                DetailKind.REPORT -> world.dispatches.find { it.id == subject }?.let { ReportFile(world, it, open) } ?: Missing()
                DetailKind.COURSE -> world.fleets.find { it.id == subject }?.let { CourseFile(world, it, detail, model, close) } ?: Missing()
                DetailKind.BUILD -> {
                    val yard = world.shipyards.find { it.id == subject }
                    val hull = world.hulls.find { it.id == detail.auxiliary }
                    if (yard != null && hull != null) BuildFile(world, yard, hull, model, close) else Missing()
                }
                DetailKind.LEDGER -> LedgerFile(world)
                DetailKind.BODY -> world.bodies.find { it.id == subject }?.let { BodyFile(world, it, open) } ?: Missing()
                DetailKind.ORGANIZATION -> world.organizationsById[subject]?.let { OrganizationFile(world, it, model, open) } ?: Missing()
                DetailKind.ORGANIZATIONS -> OrganizationDirectory(world, model, open)
                DetailKind.POSITION -> world.positionsById[subject]?.let { PositionFile(world, it, model, open) } ?: Missing()
                DetailKind.CHRONICLE -> ChronicleFile(world, open)
                DetailKind.EVENT -> world.chronicle.searchable().find { it.id == subject }?.let { EventFile(world, it, open) } ?: Missing()
                DetailKind.FORMATION -> world.groundFormations.find { it.id == subject }?.let { GroundFormationFile(world, it, model, open) } ?: Missing()
                DetailKind.TRAINING -> world.facilities.find { it.id == subject }?.let { TrainingFacilityFile(world, it, model, open) } ?: Missing()
                DetailKind.BATTLE -> if (subject != null) BattleFile(world, subject, model, open, resumeBattle) else Missing()
                DetailKind.GROUND_OP -> if (subject != null) GroundOpFile(world, subject, model, open) else Missing()
            }
            InlineNotice(model)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Missing() {
    EmptyStatePanel(
        icon = Glyphs.WarningAmber,
        title = "Eintrag nicht verfügbar",
        body = "Dieser Eintrag ist im aktuell geladenen Spielstand nicht vorhanden.",
    )
}

@Composable
internal fun HeroArtworkBanner(
    assetId: AssetId,
    eyebrow: String,
    title: String,
    subtitle: String,
    badge: (@Composable () -> Unit)? = null,
    eyebrowColor: Color = Republic.Blue,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(Republic.LargeCorner)
            .background(Republic.Oled)
            .border(0.75.dp, Republic.Line.copy(alpha = 0.7f), Republic.LargeCorner),
    ) {
        Artwork(assetId, Modifier.matchParentSize())
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0.0f to Republic.Oled.copy(alpha = 0.16f),
                    0.38f to Color.Transparent,
                    0.62f to Republic.Oled.copy(alpha = 0.68f),
                    0.84f to Republic.Oled.copy(alpha = 0.92f),
                    1.0f to Republic.Oled.copy(alpha = 0.98f),
                ),
            ),
        )
        if (badge != null) {
            Box(Modifier.align(Alignment.TopEnd).padding(12.dp)) { badge() }
        }
        Column(
            Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Eyebrow(eyebrow, eyebrowColor)
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper.copy(alpha = 0.82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FleetFile(world: WorldState, fleet: Fleet, open: (Detail) -> Unit, model: CampaignViewModel, close: () -> Unit) {
    val openQuick = LocalQuickActionOpener.current
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val flagship = world.flagshipHull(fleet)
    val transit = fleet.voyage
    val canMove = world.canCommand(world.playerId, fleet)
    val avgCondition = ships.map { it.condition }.average().toInt().coerceIn(0, 100)
    val fleetAllegiance = world.factions.find { it.id == fleet.factionId }?.allegiance ?: Allegiance.REPUBLIC
    var tab by rememberSaveable { mutableStateOf("Übersicht") }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FactionEmblem(fleetAllegiance, size = 24, showMedallion = false)
            Text(if (transit == null) "Stationiert" else "Im Transit", style = MaterialTheme.typography.labelLarge,
                color = if (transit == null) Republic.Mint else Republic.Blue)
            Text(world.location(fleet), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
        }
        Text(fleet.name, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        if (flagship != null && hasArtwork(flagship.artwork, variant = "cutout")) {
            Artwork(flagship.artwork, Modifier.fillMaxWidth().height(132.dp), variant = "cutout", contentScale = ContentScale.Fit)
        }
        Text(world.compositionSummary(fleet), style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
        Caption(if (ships.isEmpty()) "Keine Schiffe zugewiesen" else "${ships.size} Schiffe · Mittlerer Zustand $avgCondition %")
    }
    val commander = world.fleetCommander(fleet)
    if (commander != null) {
        RepublicRow(
            title = commander.name, subtitle = "Verbandskommando",
            leading = { PersonPortrait(world, commander.id, 44) },
            onClick = { open(Detail(DetailKind.PERSON, commander.id)) }, trailing = { RowArrow() },
        )
    }

    if (transit != null) {
        val progress = ((world.hour - transit.departureHour).toFloat() /
            (transit.arrivalHour - transit.departureHour).coerceAtLeast(1L)).coerceIn(0f, 1f)
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("HYPERRAUMTRANSIT", Republic.Mint)
                Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.labelLarge, color = Republic.Mint)
            }
            Text(
                transit.legs.joinToString(" → ") { world.system(it).name },
                style = MaterialTheme.typography.titleMedium,
                color = Republic.Paper,
            )
            RepublicProgressBar(progress, color = Republic.Mint)
            Caption("Ankunft ${timestamp(transit.arrivalHour)} (${duration(transit.arrivalHour - world.hour)} verbleibend)")
        }
    }

    PremiumPrimaryButton(
        label = "Kurs setzen",
        onClick = { open(Detail(DetailKind.COURSE, fleet.id)) },
        modifier = Modifier.fillMaxWidth().testTag("course"),
        icon = Glyphs.AltRoute,
        enabled = ships.isNotEmpty() && transit == null && canMove && ships.none(world::inRepair),
        disabledReason = when {
            ships.any(world::inRepair) -> "Reparatur läuft."
            ships.isEmpty() -> "Dieser Verband hat keine Schiffe."
            transit != null -> "Neuer Kurs erst nach Ankunft in ${world.system(transit.legs.last()).name} verfügbar."
            !canMove -> "Für diesen Verband fehlt die Befehlsvollmacht."
            else -> null
        },
    )
    FleetStaffSection(world, fleet, model)

    val activeBattle = world.activeBattleForFleet(fleet.id)
    if (activeBattle != null) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.RedDim) {
            Eyebrow("AKTIVES RAUMGEFECHT · ${activeBattle.phase.label.uppercase()}", Republic.Red)
            Text("Im Gefecht über ${world.system(activeBattle.systemId).name}", style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
            PremiumPrimaryButton(
                label = "Gefechtsführung öffnen",
                onClick = { open(Detail(DetailKind.BATTLE, activeBattle.id)) },
                icon = Glyphs.Shield,
            )
        }
    }

    if (ships.isNotEmpty()) {
        val troopCap = world.fleetTroopCapacity(fleet.id)
        val sqCount = world.fleetSquadrons(fleet.id).size
        Caption(
            "${fleet.tier.label} · Bereitschaft ${ships.map { it.readiness }.average().toInt()} % · " +
                "Vorrat ${ships.map { it.systems.supply }.average().toInt()} % · " +
                "$sqCount Staffeln · Transport $troopCap" + if (world.fleetHasHeavyLift(fleet.id)) " (Schwerlast)" else "",
        )
    }
    val embarked = world.groundFormations.filter { it.embarkedFleetId == fleet.id }
    if (embarked.isNotEmpty()) {
        embarked.forEach { formation ->
            FileLink(formation.name, "Eingeschifft · ${formation.totalElements} Elemente", Glyphs.Flag, Republic.Crimson) {
                open(Detail(DetailKind.FORMATION, formation.id))
            }
        }
    }
    StrategicMissionControl(world, fleet, model)
    if (canMove && transit == null && activeBattle == null) FormationActions(world, fleet, model, close)
    SegmentedTabs(listOf("Übersicht", "Schiffe", "Verlauf"), tab, onSelect = { tab = it })

    when (tab) {
        "Verlauf" -> {
            val reports = world.dispatches.filter { it.subjectId == fleet.id }.asReversed()
            if (reports.isEmpty()) {
                EmptyStatePanel(Glyphs.History, "Noch keine Verbandsmeldungen", "Sobald der Verband Befehle ausführt, erscheint hier die Einsatzchronik.")
            } else {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    reports.take(15).forEachIndexed { idx, dispatch ->
                        ReportRow(world, dispatch) { open(Detail(DetailKind.REPORT, dispatch.id)) }
                        if (idx < minOf(reports.size, 15) - 1) RepublicHairline()
                    }
                }
            }
        }
        else -> {
            if (tab == "Übersicht") {
                val place = world.system(fleet.systemId)
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    RepublicRow(
                        title = if (transit == null) "Standort · ${place.name}" else "Abflugort · ${place.name}",
                        subtitle = "${place.region} · ${allegianceLabel(world.allegiance(place))}",
                        leading = { FactionEmblem(world.allegiance(place), size = 36) },
                        onClick = { open(Detail(DetailKind.SYSTEM, place.id)) },
                        onLongClick = { openQuick(QuickTarget.SystemTarget(place.id)) },
                        trailing = { RowArrow() },
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ships.forEach { ship ->
                    RepublicHairline()
                    val hull = world.hull(ship.hullId)
                    val officer = world.people.find { it.id == ship.commanderId }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth().testTag("fleet_ship_${ship.id.value}")
                            .clip(Republic.Corner)
                            .combinedClickable(
                                onClick = { open(Detail(DetailKind.SHIP, ship.id)) },
                                onLongClick = { openQuick(QuickTarget.ShipTarget(ship.id)) },
                            ),
                        shape = Republic.Corner,
                        color = Color.Transparent,
                    ) {
                        Row(
                            Modifier.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasArtwork(hull.artwork, variant = "thumbnail")) {
                                Box(
                                    Modifier
                                        .size(96.dp, 54.dp)
                                        .clip(Republic.SmallCorner),
                                ) {
                                    Artwork(hull.artwork, Modifier.fillMaxSize(), variant = "thumbnail")
                                }
                            } else {
                                Box(
                                    Modifier.size(54.dp).clip(Republic.SmallCorner).background(Republic.Raised),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Glyphs.Ship, null, Modifier.size(22.dp), tint = Republic.Blue)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(ship.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                                Text(
                                    "${hull.name} · ${officer?.name ?: "Kein Kommandant"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Republic.Muted,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RepublicProgressBar(
                                        ship.condition / 100f,
                                        modifier = Modifier.weight(1f),
                                        color = conditionColor(ship.condition),
                                        height = 5.dp,
                                    )
                                    Text("${ship.condition} %", style = MaterialTheme.typography.labelSmall, color = conditionColor(ship.condition))
                                }
                            }
                            RowArrow()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShipFile(world: WorldState, ship: Ship, open: (Detail) -> Unit, model: CampaignViewModel) {
    val openQuick = LocalQuickActionOpener.current
    val hull = world.hull(ship.hullId)
    val fleet = world.fleet(ship.fleetId)
    val fleetAllegiance = world.factions.find { it.id == fleet.factionId }?.allegiance ?: Allegiance.REPUBLIC
    val officer = world.people.find { it.id == ship.commanderId }
    val canMove = !world.inRepair(ship) && fleet.voyage == null && world.canCommand(world.playerId, fleet)
    var tab by rememberSaveable { mutableStateOf("Übersicht") }

    if (hasArtwork(hull.artwork)) {
        HeroArtworkBanner(
            assetId = hull.artwork,
            eyebrow = "${hull.name.uppercase()}-KLASSE",
            title = ship.name,
            subtitle = hull.specification,
            badge = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    FactionBadge(fleetAllegiance)
                    StatusBadge(
                        text = when { world.inRepair(ship) -> "Reparatur"
                            fleet.voyage != null -> "Im Transit"
                            else -> "${ship.readiness} % bereit" },
                        color = if (fleet.voyage == null) Republic.Mint else Republic.Blue,
                    )
                }
            },
        )
    } else {
        DetailHeading("${hull.name.uppercase()}-KLASSE", ship.name, hull.specification)
    }

    // Core simulated ship metrics
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Eyebrow("RUMPFINTEGRITÄT", conditionColor(ship.condition))
            Text(
                "${ship.condition} %",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = conditionColor(ship.condition),
            )
        }
        RepublicProgressBar(ship.condition / 100f, color = conditionColor(ship.condition), height = 8.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResourceMetric(world.location(fleet), "Standort", Modifier.weight(1.1f), Glyphs.Public, Republic.Blue)
            ResourceMetric("Tag ${ship.commissionedHour / 24 + 1}", "In Dienst seit", Modifier.weight(0.95f), Glyphs.Clock, Republic.Muted)
        }
    }

    PremiumPrimaryButton(
        label = "Schiff verlegen",
        onClick = { open(Detail(DetailKind.COURSE, fleet.id, ship.id)) },
        modifier = Modifier.fillMaxWidth(),
        icon = Glyphs.AltRoute,
        enabled = canMove,
        disabledReason = if (!canMove) {
            if (world.inRepair(ship)) "Reparatur läuft."
            else if (fleet.voyage != null) "Das Schiff befindet sich im Hyperraumtransit."
            else "Für dieses Schiff fehlt die Befehlsvollmacht."
        } else null,
    )

    ShipMaintenance(world, ship, model)
    SegmentedTabs(listOf("Übersicht", "Details", "Verlauf"), tab, onSelect = { tab = it })

    when (tab) {
        "Übersicht" -> {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                RepublicRow(
                    title = fleet.name,
                    subtitle = "Zugehöriger Verband · ${world.location(fleet)}",
                    icon = Glyphs.Hub,
                    onClick = { open(Detail(DetailKind.FLEET, fleet.id)) },
                    onLongClick = { openQuick(QuickTarget.FleetTarget(fleet.id)) },
                    trailing = { RowArrow() },
                )
                world.fleetCommander(fleet)?.let { leader ->
                    RepublicHairline()
                    RepublicRow(leader.name, "Verbandskommando",
                        leading = { PersonPortrait(world, leader.id, 42) },
                        onClick = { open(Detail(DetailKind.PERSON, leader.id)) }, trailing = { RowArrow() })
                }
                RepublicHairline()
                RepublicRow(
                    title = officer?.name ?: "Dienstposten unbesetzt",
                    subtitle = officer?.duty ?: "Kommando noch nicht zugewiesen",
                    leading = officer?.let {
                        { PersonPortrait(world, it.id, 42) }
                    },
                    icon = Glyphs.Badge,
                    onClick = officer?.let { { open(Detail(DetailKind.PERSON, officer.id)) } },
                    onLongClick = officer?.let { { openQuick(QuickTarget.PersonTarget(officer.id)) } },
                    trailing = officer?.let { { RowArrow() } },
                )
            }

            SquadronRosterSection(world, ship, model)

            // Orthographic tactical blueprint preview when tactical sprite exists
            if (hasArtwork(hull.artwork, variant = "tactical")) {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow("TAKTISCHE DRAUFSICHT", Republic.Blue)
                        Text("2D-Schlacht-Asset", style = MaterialTheme.typography.labelSmall, color = Republic.Subtle)
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(176.dp)
                            .clip(Republic.SmallCorner)
                            .background(Republic.Oled)
                            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            val step = 28.dp.toPx()
                            var x = step
                            while (x < size.width) {
                                drawLine(Republic.Hairline.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 0.75f)
                                x += step
                            }
                            var y = step
                            while (y < size.height) {
                                drawLine(Republic.Hairline.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 0.75f)
                                y += step
                            }
                        }
                        Artwork(
                            id = hull.artwork,
                            modifier = Modifier.fillMaxHeight().padding(14.dp),
                            variant = "tactical",
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
            }
        }

        "Details" -> {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Eyebrow("REGISTRIERTE STAMMDATEN", Republic.Blue)
                KeyValueRow("Schiffsklasse", hull.name)
                RepublicHairline()
                KeyValueRow("Aufgabenprofil", hull.specification)
                RepublicHairline()
                KeyValueRow("Eigentümer", world.factions.first { it.id == fleet.factionId }.name)
                RepublicHairline()
                KeyValueRow("Kennung", ship.id.value)
                RepublicHairline()
                KeyValueRow("Baukosten Klasse", hull.cost.label())
            }

            with(ship.systems) {
                ShipSystemsReadinessPanel(hull.name, listOf(
                    "Hülle" to ship.condition, "Schilde" to shields, "Antrieb" to engines,
                    "Hyperantrieb" to hyperdrive, "Bewaffnung" to weapons, "Sensoren" to sensors,
                    "Hangar" to hangar, "Vorrat" to supply,
                ))
                Caption("Besatzung $crew / ${ship.profile.crew} · Bereitschaft ist der Mittelwert aus Systemen, Besetzung und Vorrat.")
            }
        }

        "Verlauf" -> {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                RepublicRow("Indienststellung", galacticDate(ship.commissionedHour), icon = Glyphs.History)
                val shipReports = world.dispatches.filter { it.subjectId == ship.id || ship.id in it.participants }.asReversed()
                shipReports.take(15).forEach { dispatch ->
                    RepublicHairline()
                    ReportRow(world, dispatch) { open(Detail(DetailKind.REPORT, dispatch.id)) }
                }
            }
        }
    }
}

@Composable
internal fun KeyValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
    }
}

@Composable
private fun SystemFile(world: WorldState, system: StarSystem, model: CampaignViewModel, open: (Detail) -> Unit) {
    val faction = world.allegiance(system)
    val accent = allegianceColor(faction)
    val ownerFaction = world.factions.first { it.id == system.ownerId }
    val controllerFaction = world.factions.first { it.id == system.controllerId }
    val contested = system.ownerId != system.controllerId
    val operation = world.corridor.takeIf { it.systemId == system.id }
    val bodies = remember(world.bodies, system.id) { world.bodies.filter { it.systemId == system.id } }
    var tab by rememberSaveable(system.id.value) { mutableStateOf("Übersicht") }
    val artwork = system.artwork ?: AssetId(system.id.value)

    if (hasArtwork(artwork)) {
        HeroArtworkBanner(
            assetId = artwork,
            eyebrow = system.region.uppercase(),
            title = system.name,
            subtitle = system.description,
            eyebrowColor = accent,
            badge = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (contested) StatusBadge("Umkämpft", Republic.Amber)
                    StatusBadge(allegianceLabel(faction), accent)
                }
            },
        )
    } else {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(Republic.Corner)
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.20f), Republic.Base, Republic.Oled),
                    ),
                )
                .border(0.75.dp, accent.copy(alpha = 0.38f), Republic.Corner)
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow(system.region.uppercase(), accent)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (contested) StatusBadge("Umkämpft", Republic.Amber)
                        StatusBadge(allegianceLabel(faction), accent)
                    }
                }
                Text(system.name, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
                if (system.description.isNotBlank()) {
                    Caption(system.description, color = Republic.Paper.copy(alpha = 0.85f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge("Besitz: ${ownerFaction.name}", Republic.Muted)
                    if (contested) StatusBadge("Kontrolle: ${controllerFaction.name}", Republic.Red)
                }
            }
        }
    }

    TravelCard(world, system, model)
    system.economy?.let { econ ->
        CompactMetricStrip(
            listOf(
                Triple("STRATEGIE", "${system.strategicValue}/100", accent),
                Triple("SICHERHEIT", "${econ.security}%", conditionColor(econ.security)),
                Triple("EINWOHNER", GalaxyDemographics.formatCompact(econ.population), Republic.Paper),
            ),
        )
        if (econ.shortage) {
            StatusBadge("Aktiver Materialengpass im System", Republic.Amber)
        }
    }

    if (operation != null) {
        val statusColor = when (operation.status) {
            CorridorStatus.WATCH -> Republic.Blue
            CorridorStatus.DISRUPTED -> Republic.Amber
            CorridorStatus.SECURED -> Republic.Mint
        }
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
            Eyebrow("KORRIDORSTATUS", statusColor)
            Text(
                when (operation.status) {
                    CorridorStatus.WATCH -> "Ziviler Transit unter Beobachtung."
                    CorridorStatus.DISRUPTED -> "Versorgung durch separatistische Störsignale unterbrochen."
                    CorridorStatus.SECURED -> "Transitkorridor durch republikanische Präsenz gesichert."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Republic.Paper,
            )
        }
    }

    val commanded = world.fleets.filter { world.canCommand(world.playerId, it) }
    if (commanded.isEmpty()) {
        Caption("Kein Verband im eigenen Befehlsbereich.")
    } else {
        commanded.forEach { fleet ->
            when (val quote = Rules.flight(world, world.playerId, fleet.id, system.id)) {
                is Quote.Available -> SecondaryAction(
                    label = if (commanded.size == 1) "Verband hierher beordern" else "${fleet.name} hierher beordern",
                    onClick = { open(Detail(DetailKind.COURSE, fleet.id, target = system.id)) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Glyphs.AltRoute,
                )
                is Quote.Blocked -> Caption("${fleet.name} · ${rejectionText(quote.reason)}")
            }
        }
    }

    ScrollableTabs(listOf("Übersicht", "Wirtschaft & Orbit", "Verlauf"), tab, onSelect = { tab = it })

    when (tab) {
        "Übersicht" -> {
            if (bodies.isNotEmpty()) {
                val artCatalog = ascendancy.app.art.currentArtCatalog()
                RepublicSectionHeader("Lokales Sternensystem", "SCHEMATISCHE HIMMELSKÖRPER (${bodies.size})")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    bodies.take(4).forEach { body ->
                        val bodyTint = when (body.kind) {
                            BodyKind.STAR -> Republic.Amber
                            BodyKind.PLANET -> accent
                            BodyKind.MOON -> Republic.Blue
                            BodyKind.STATION -> Republic.Mint
                            BodyKind.ASTEROID_BELT -> Republic.Subtle
                        }
                        val bodyArt = artCatalog.resolveBody(body, variant = "thumbnail")
                        Surface(
                            onClick = { open(Detail(DetailKind.BODY, body.id)) },
                            modifier = Modifier.weight(1f),
                            shape = Republic.SmallCorner,
                            color = Republic.Base,
                            border = BorderStroke(0.75.dp, bodyTint.copy(alpha = 0.4f)),
                        ) {
                            Column(
                                Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (bodyArt != null) {
                                    Box(
                                        Modifier.size(40.dp, 28.dp).clip(RoundedCornerShape(6.dp))
                                            .border(0.75.dp, bodyTint.copy(alpha = 0.45f), RoundedCornerShape(6.dp)),
                                    ) {
                                        Artwork(bodyArt.id, Modifier.fillMaxSize(), variant = bodyArt.variant, description = body.name)
                                    }
                                } else {
                                    Box(
                                        Modifier.size(28.dp).clip(CircleShape).background(bodyTint.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Glyphs.Orbit, null, Modifier.size(15.dp), tint = bodyTint)
                                    }
                                }
                                Text(body.name, style = MaterialTheme.typography.labelMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(body.kind.label, style = MaterialTheme.typography.labelSmall, color = Republic.Subtle)
                            }
                        }
                    }
                }
            }

            val stationed = world.fleets.filter { it.systemId == system.id && it.voyage == null }
            val yards = world.shipyards.filter { it.systemId == system.id }
            val installations = world.facilities.filter { it.systemId == system.id }
            val localGround = world.groundFormations.filter { it.systemId == system.id && it.embarkedFleetId == null }
            val localBattles = world.battles.filter { it.systemId == system.id }
            val localOps = world.groundOperations.filter { it.systemId == system.id }

            localBattles.forEach { battle ->
                FileLink("Aktives Raumgefecht · ${battle.phase.label}", "Gefechtsführung & Direktiven öffnen", Glyphs.Shield, Republic.Red) {
                    open(Detail(DetailKind.BATTLE, battle.id))
                }
            }
            localOps.forEach { op ->
                FileLink("Aktive Bodenoperation · ${op.phase.label}", "Bodenlage & Direktiven öffnen", Glyphs.Flag, Republic.Crimson) {
                    open(Detail(DetailKind.GROUND_OP, op.id))
                }
            }

            RepublicSectionHeader("Präsenz & Einrichtungen", "STATIONIERUNG")
            if (stationed.isEmpty() && yards.isEmpty() && installations.isEmpty() && localGround.isEmpty()) {
                EmptyStatePanel(Glyphs.Public, "Keine stationierten Einheiten", "Für ${system.name} sind derzeit keine Verbände oder Einrichtungen verzeichnet.")
            } else {
                stationed.forEach { fleet -> FleetCommandCard(world, fleet, open) }
                yards.forEach { yard -> ShipyardSummaryCard(world, yard, world.ordersByYard[yard.id], open) }
                localGround.forEach { formation ->
                    FileLink(
                        formation.name,
                        "${formation.tier.label} · ${number(formation.manpower.toLong())} Personal",
                        Glyphs.Flag,
                        allegianceColor(world.factions.first { it.id == formation.factionId }.allegiance),
                    ) { open(Detail(DetailKind.FORMATION, formation.id)) }
                }
                installations.forEach { facility ->
                    val org = world.organizationsById[facility.organizationId]
                    val isTrainer = facility.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY)
                    RepublicRow(
                        title = facility.name,
                        subtitle = "${facility.kind.label} · ${org?.name.orEmpty()}" + if (isTrainer) " · ${facility.slots} Ausbildungsplätze" else "",
                        leading = org?.let { { OrganizationEmblem(it, world, size = 38) } },
                        icon = Glyphs.Construction,
                        tint = Republic.Mint,
                        onClick = {
                            if (isTrainer) open(Detail(DetailKind.TRAINING, facility.id))
                            else open(Detail(DetailKind.ORGANIZATION, facility.organizationId))
                        },
                        trailing = { RowArrow() },
                    )
                    RepublicHairline()
                }
            }
        }
        "Wirtschaft & Orbit" -> {
            RepublicSectionHeader("Politische Lage", "BESITZ & KONTROLLE")
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Politischer Eigentümer", style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FactionEmblem(ownerFaction.allegiance, size = 16, showMedallion = false)
                        Text(ownerFaction.name, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                    }
                }
                RepublicHairline()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tatsächliche Kontrolle", style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FactionEmblem(controllerFaction.allegiance, size = 16, showMedallion = false)
                        Text(controllerFaction.name, style = MaterialTheme.typography.titleSmall, color = if (contested) Republic.Amber else Republic.Paper)
                    }
                }
                RepublicHairline()
                KeyValueRow("Region", system.region)
                world.sectors.find { it.id == system.sectorId }?.let {
                    RepublicHairline()
                    KeyValueRow("Sektor", it.name)
                }
                RepublicHairline()
                SkillBarRow("Strategische Bedeutung", system.strategicValue, accent = accent)
                Caption("Politische Lage, Bestände und Orbitalstruktur sind spielmechanische Szenariowerte.")
                system.reference?.let { Caption("Databank · $it") }
            }
            system.economy?.let { economy ->
                val demoEntries = GalaxyDemographics.forSystem(system.id)
                RepublicSectionHeader("Infrastruktur & Versorgung", "LOKALE WIRTSCHAFT")
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    SkillBarRow("Sicherheitslage", economy.security, accent = conditionColor(economy.security))
                    RepublicHairline()
                    SkillBarRow("Infrastruktur", economy.infrastructure, accent = Republic.Blue)
                    RepublicHairline()
                    Eyebrow("DEMOGRAFIE (22 VSY)", Republic.Muted)
                    KeyValueRow("Gesamtbevölkerung", GalaxyDemographics.formatCompact(economy.population))
                    KeyValueRow("Exakte Angabe", GalaxyDemographics.formatExact(economy.population))
                    if (economy.population.known && economy.population.total > 0L) {
                        KeyValueRow("Zivilbevölkerung", number(economy.population.civilian))
                        KeyValueRow("Industrie", number(economy.population.industrial))
                        KeyValueRow("Dienstleistung", number(economy.population.service))
                    } else if (!economy.population.known) {
                        Caption("Keine verlässliche Volkszählung für 22 VSY überliefert.")
                    } else {
                        Caption("System ohne dauerhafte Zivilbevölkerung.")
                    }
                    if (demoEntries.isNotEmpty()) {
                        val primary = demoEntries.first()
                        RepublicHairline()
                        KeyValueRow("Kontinuität", primary.continuity.label)
                        KeyValueRow("Verlässlichkeit", primary.confidence.label)
                        Caption("${primary.source} · ${primary.note}")
                        if (demoEntries.size > 1) {
                            demoEntries.drop(1).forEach { sub ->
                                Caption("${sub.name} (${sub.scope}): ${GalaxyDemographics.formatCompact(sub.population, sub.population != null)} — ${sub.note}")
                            }
                        }
                    }
                    RepublicHairline()
                    KeyValueRow("Lagervorräte", economy.stock.label().ifBlank { "Erschöpft" })
                    KeyValueRow("Monatsausstoß", economy.output.label().ifBlank { "—" })
                    KeyValueRow("Monatsbedarf", economy.demand.label().ifBlank { "—" })
                }
            }
            if (bodies.isNotEmpty()) {
                RepublicSectionHeader("Himmelskörper", "${bodies.size} OBJEKTE")
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                    bodies.forEachIndexed { idx, body ->
                        if (idx > 0) RepublicHairline()
                        val popTag = when {
                            body.kind == BodyKind.STAR -> "Unbewohnt"
                            body.population == null -> "Unbekannt"
                            else -> GalaxyDemographics.formatCompact(body.population, known = true)
                        }
                        RepublicRow(
                            title = body.name,
                            subtitle = body.kind.label +
                                (body.parentId?.let { pid -> world.bodies.find { it.id == pid }?.let { " · umkreist ${it.name}" } }.orEmpty()) +
                                " · $popTag",
                            icon = Glyphs.Orbit,
                            tint = if (body.kind == BodyKind.STAR) Republic.Amber else accent,
                            onClick = { open(Detail(DetailKind.BODY, body.id)) },
                            trailing = { RowArrow() },
                        )
                    }
                }
            }
            RepublicSectionHeader("Direkte Hyperraumrouten", "VERBINDUNGEN")
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                val connected = world.routesBySystem[system.id].orEmpty()
                connected.forEachIndexed { idx, route ->
                    val neighbor = world.system(if (route.from == system.id) route.to else route.from)
                    RepublicRow(
                        title = neighbor.name,
                        subtitle = "${duration(route.hours.toLong())} · ${allegianceLabel(world.allegiance(neighbor))}",
                        leading = { FactionEmblem(world.allegiance(neighbor), size = 34) },
                        onClick = { open(Detail(DetailKind.SYSTEM, neighbor.id)) },
                        trailing = { RowArrow() },
                    )
                    if (idx < connected.lastIndex) RepublicHairline()
                }
            }
        }
        "Verlauf" -> {
            val reports = world.dispatches.filter { it.systemId == system.id }.asReversed()
            val events = world.chronicle.searchable().filter { it.systemId == system.id }.take(15)
            if (reports.isEmpty() && events.isEmpty()) {
                EmptyStatePanel(Glyphs.Article, "Keine Systemberichte", "Zu ${system.name} liegen im HoloNet noch keine Meldungen vor.")
            } else {
                if (reports.isNotEmpty()) {
                    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                        reports.take(12).forEachIndexed { idx, dispatch ->
                            ReportRow(world, dispatch) { open(Detail(DetailKind.REPORT, dispatch.id)) }
                            if (idx < minOf(reports.size, 12) - 1) RepublicHairline()
                        }
                    }
                }
                if (events.isNotEmpty()) {
                    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                        events.forEachIndexed { idx, event ->
                            TimelineEntryRow(
                                date = galacticDate(event.hour),
                                category = event.kind.label,
                                categoryColor = eventKindColor(event.kind),
                                title = event.effect,
                                subtitle = event.cause,
                                isLast = idx == events.lastIndex,
                                onClick = { open(Detail(DetailKind.EVENT, event.id)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShipyardFile(world: WorldState, yard: Shipyard, model: CampaignViewModel, open: (Detail) -> Unit) {
    val activeOrders = world.activeOrdersAt(yard.id)
    val queuedOrders = world.queuedOrdersAt(yard.id)
    val totalOrders = activeOrders.size + queuedOrders.size
    val supervisor = world.people.first { it.id == yard.supervisorId }
    val yardArt = AssetId(yard.systemId.value)
    val catalog = ascendancy.app.art.currentArtCatalog()
    var quickOrderHull by remember { mutableStateOf<Hull?>(null) }
    var quickOrderCraft by remember { mutableStateOf<SquadronSpec?>(null) }
    var cancelTarget by remember { mutableStateOf<BuildOrder?>(null) }
    var catalogTab by rememberSaveable(yard.id.value) { mutableStateOf("Schiffe") }
    var filterQuery by rememberSaveable(yard.id.value) { mutableStateOf("") }

    val badgeText = when {
        totalOrders == 0 -> "Werftplatz frei"
        activeOrders.any { it.repairOf != null } -> "Reparatur läuft"
        else -> "Fertigung läuft · ${activeOrders.size}/${yard.slots}"
    }
    val badgeColor = if (activeOrders.size < yard.slots) Republic.Mint else Republic.Blue

    if (hasArtwork(yardArt)) {
        HeroArtworkBanner(
            assetId = yardArt,
            eyebrow = "ORBITALE FERTIGUNG · ${yard.slots} PLÄTZE",
            title = yard.name,
            subtitle = "Werftleitung · ${supervisor.name}",
            badge = { StatusBadge(text = badgeText, color = badgeColor) },
        )
    } else {
        DetailHeading("FERTIGUNG", yard.name, "Werftleitung · ${supervisor.name}")
        StatusBadge(badgeText, badgeColor)
    }

    BalanceStrip(world.account.balance) { open(Detail(DetailKind.LEDGER)) }

    if (activeOrders.isNotEmpty() || queuedOrders.isNotEmpty()) {
        RepublicSectionHeader("Werftbelegung & Warteschlange", "${activeOrders.size}/${yard.slots} AKTIV · ${queuedOrders.size} WARTEND")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (activeOrders + queuedOrders).forEach { order ->
                val craftSpec = order.squadronClassId?.let { SquadronCatalog.specs[it] }
                val display = shipyardOrderDisplay(world, order)
                val title = if (craftSpec != null) display.name else "${display.name}-Klasse"
                val artId = display.artwork ?: world.hull(order.hullId).artwork
                val isActive = order.status == OrderStatus.ACTIVE
                val progress = if (isActive) {
                    ((world.hour - order.startHour).toFloat() / (order.readyHour - order.startHour).coerceAtLeast(1L)).coerceIn(0f, 1f)
                } else 0f
                RepublicPanel(Modifier.fillMaxWidth(), color = if (isActive) Republic.Raised else Republic.Base) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow(
                            when {
                                !isActive -> "WARTESCHLANGE · PRIO ${order.priority}"
                                order.repairOf != null -> "REPARATUR"
                                craftSpec != null -> "STAFFELFERTIGUNG"
                                else -> "AKTIVER BAUAUFTRAG"
                            },
                            if (isActive) Republic.Blue else Republic.Muted,
                        )
                        Text(
                            if (isActive) "${(progress * 100).toInt()} %" else duration(order.totalHours.toLong()),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isActive) Republic.Blue else Republic.Muted,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (hasArtwork(artId, variant = "thumbnail")) {
                            Box(Modifier.size(86.dp, 48.dp).clip(Republic.SmallCorner)) {
                                Artwork(artId, Modifier.fillMaxSize(), variant = "thumbnail")
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                            Caption(
                                if (isActive) "Fertig in ${duration(order.readyHour - world.hour)} (${timestamp(order.readyHour)})"
                                else "Wartet auf freien Werftplatz · ${order.paid.label()}",
                            )
                        }
                    }
                    if (isActive) RepublicProgressBar(progress, color = Republic.Blue, height = 6.dp)
                    if (world.canCommission(world.playerId, yard)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isActive) {
                                PremiumTertiaryButton(
                                    label = "Priorität +10",
                                    onClick = {
                                        model.submitNaval({}) { id, actor ->
                                            Order.PrioritizeBuild(id, actor, order.id, (order.priority + 10).coerceAtMost(100))
                                        }
                                    },
                                    color = Republic.Blue,
                                )
                            }
                            PremiumTertiaryButton(
                                label = "Stornieren",
                                onClick = { cancelTarget = order },
                                color = Republic.Amber,
                            )
                        }
                    }
                }
            }
        }
    }

    SegmentedTabs(listOf("Schiffe", "Staffeln"), catalogTab, onSelect = { catalogTab = it })

    if (catalogTab == "Schiffe") {
        PremiumTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it.take(40) },
            placeholder = "Schiffsklasse oder Rolle filtern",
            leadingIcon = Glyphs.Search,
        )
        val hulls = NavalCatalog.filter(world, yard, query = filterQuery, onlyPermitted = true)
        RepublicSectionHeader("Schiffskatalog", "${hulls.size} FREIGEGEBENE BAUPLÄNE")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            for (hull in hulls) {
                val quote = Rules.commission(world, world.playerId, yard.id, hull.id)
                val affordable = world.account.balance.covers(hull.cost)
                Surface(
                    onClick = { open(Detail(DetailKind.BUILD, yard.id, hull.id)) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = Republic.Corner,
                    color = Republic.Base,
                    border = BorderStroke(0.75.dp, if (quote is Quote.Available) Republic.Line else Republic.Hairline),
                ) {
                    Column {
                        if (hasArtwork(hull.artwork, variant = "hero")) {
                            Box(Modifier.fillMaxWidth().height(138.dp).background(Republic.Oled)) {
                                Artwork(hull.artwork, Modifier.fillMaxSize())
                                Box(
                                    Modifier.matchParentSize().background(
                                        Brush.verticalGradient(0f to Color.Transparent, 0.6f to Color.Transparent, 1f to Republic.Base),
                                    ),
                                )
                                Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                                    StatusBadge(
                                        text = when {
                                            totalOrders >= yard.maxQueue -> "Warteschlange voll"
                                            quote is Quote.Available && quote.value.queued -> "Warteschlange"
                                            affordable -> "Verfügbar"
                                            else -> "Budget fehlt"
                                        },
                                        color = when {
                                            totalOrders >= yard.maxQueue -> Republic.Muted
                                            quote is Quote.Available && quote.value.queued -> Republic.Blue
                                            affordable -> Republic.Mint
                                            else -> Republic.Amber
                                        },
                                    )
                                }
                            }
                        }
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(hull.name, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
                                    Caption(hull.specification)
                                }
                                PremiumActionButton(
                                    label = "Bestellen",
                                    icon = Glyphs.Construction,
                                    accent = if (quote is Quote.Available) Republic.Mint else Republic.Muted,
                                    onClick = { quickOrderHull = hull },
                                    modifier = Modifier.testTag("quick_order_${hull.id.value}"),
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CostPill("${number(hull.cost.credits)} Cr", world.account.balance.credits >= hull.cost.credits)
                                CostPill("${number(hull.cost.alloy)} Leg.", world.account.balance.alloy >= hull.cost.alloy)
                                CostPill(duration(hull.buildHours.toLong()), true)
                            }
                        }
                    }
                }
            }
        }
    } else {
        val yardAllegiance = world.factions.firstOrNull { it.id == yard.factionId }?.allegiance
        val crafts = SquadronCatalog.specs.values.filter {
            world.rules.mode == GameMode.CREATIVE || it.allegiance == yardAllegiance
        }
        RepublicSectionHeader("Jäger & Transporter", "${crafts.size} STAFFELKLASSEN")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            crafts.forEach { spec ->
                val quote = ascendancy.simulation.MilitaryRules.buildSquadron(world, world.playerId, yard.id, spec.id)
                val art = catalog.resolveCraft(spec.artwork, variant = "hero")
                Surface(
                    onClick = { quickOrderCraft = spec },
                    modifier = Modifier.fillMaxWidth().testTag("quick_craft_${spec.id.value}"),
                    shape = Republic.Corner,
                    color = Republic.Base,
                    border = BorderStroke(0.75.dp, if (quote is Quote.Available) Republic.Line else Republic.Hairline),
                ) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (art != null) {
                            Box(Modifier.size(86.dp, 54.dp).clip(Republic.SmallCorner).background(Republic.Oled)) {
                                Artwork(art.id, Modifier.fillMaxSize(), variant = art.variant, description = spec.name)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(spec.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                            Caption("${spec.role} · ${spec.maxStrength} Maschinen · ${spec.hangarSlots} Hangarplatz")
                            Caption("${spec.cost.label()} · ${duration(spec.buildHours.toLong())} · ${spec.eraLabel}")
                        }
                        StatusBadge(
                            text = if (quote is Quote.Available) "Fertigen" else spec.eraLabel,
                            color = if (quote is Quote.Available) Republic.Mint else Republic.Amber,
                        )
                    }
                }
            }
        }
    }

    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
        RepublicRow(
            title = "Werftleitung · ${supervisor.name}",
            subtitle = supervisor.duty,
            leading = { PersonPortrait(world, supervisor.id, 42) },
            onClick = { open(Detail(DetailKind.PERSON, supervisor.id)) },
            trailing = { RowArrow() },
        )
    }
    Caption("Fertige Schiffe gehen an einen stationierten Verband vor Ort. Staffeln belegen freie Hangarplätze oder die lokale Basisreserve.")

    // Cancel & Refund Confirmation Sheet
    val toCancel = cancelTarget
    if (toCancel != null) {
        val refundQuote = ascendancy.simulation.NavalRules.cancelRefund(world, world.playerId, toCancel.id)
        val label = toCancel.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: world.hull(toCancel.hullId).name
        PremiumDecisionSheet(
            eyebrow = "STORNIERUNG · ${yard.name.uppercase()}",
            title = "$label stornieren",
            onDismiss = { cancelTarget = null },
            confirmLabel = "Auftrag stornieren",
            confirmIcon = Glyphs.Close,
            confirmEnabled = refundQuote is Quote.Available && !model.busy,
            confirmDisabledReason = (refundQuote as? Quote.Blocked)?.let { rejectionText(it.reason) },
            onConfirm = {
                model.submitNaval({ cancelTarget = null }) { id, actor -> Order.CancelBuild(id, actor, toCancel.id) }
            },
        ) {
            Caption(
                if (toCancel.status == OrderStatus.QUEUED) "Auftrag in Warteschlange: 100 % Erstattung der reservierten Mittel."
                else "Laufender Auftrag: 60 % Erstattung des noch nicht verbauten Zeitanteils.",
            )
            if (refundQuote is Quote.Available) {
                Text("Erstattung: ${refundQuote.value.label().ifBlank { "0 Credits" }}", style = MaterialTheme.typography.titleMedium, color = Republic.Mint)
            }
        }
    }

    // Squadron Commission Decision Sheet
    val chosenCraft = quickOrderCraft
    if (chosenCraft != null) {
        val quote = ascendancy.simulation.MilitaryRules.buildSquadron(world, world.playerId, yard.id, chosenCraft.id)
        PremiumDecisionSheet(
            eyebrow = "STAFFELFERTIGUNG · ${yard.name.uppercase()}",
            title = "${chosenCraft.name} bestellen",
            onDismiss = { quickOrderCraft = null },
            confirmLabel = "Staffelauftrag erteilen",
            confirmIcon = Glyphs.Construction,
            confirmEnabled = quote is Quote.Available && !model.busy,
            confirmDisabledReason = (quote as? Quote.Blocked)?.let { rejectionText(it.reason) },
            onConfirm = {
                model.submitNaval({ quickOrderCraft = null }) { id, actor ->
                    ascendancy.simulation.MilitaryOrder.BuildSquadron(id, actor, yard.id, chosenCraft.id)
                }
            },
        ) {
            Caption("${chosenCraft.role} · ${chosenCraft.maxStrength} Maschinen · ${chosenCraft.hangarSlots} Hangarplatz")
            Caption("Bauzeit ${duration(chosenCraft.buildHours.toLong())} · Epoche ${chosenCraft.eraLabel}")
            Caption("Kosten: ${chosenCraft.cost.label()}")
        }
    }

    // RepublicOS 5 Premium Decision Sheet: Schiff bestellen
    val chosenHull = quickOrderHull
    if (chosenHull != null) {
        val quote = Rules.commission(world, world.playerId, yard.id, chosenHull.id)
        val balance = world.account.balance
        val cost = if (quote is Quote.Available) quote.value.cost else chosenHull.cost
        val creditsAfter = balance.credits - cost.credits
        val alloyAfter = balance.alloy - cost.alloy

        PremiumDecisionSheet(
            eyebrow = "ENTSCHEIDUNG · ${yard.name.uppercase()}",
            title = "${chosenHull.name}-Klasse bestellen",
            onDismiss = { quickOrderHull = null },
            confirmLabel = "Bauauftrag verbindlich erteilen",
            confirmIcon = Glyphs.Construction,
            confirmEnabled = quote is Quote.Available && !model.busy,
            confirmDisabledReason = (quote as? Quote.Blocked)?.let { rejectionText(it.reason) },
            onConfirm = {
                model.commission(yard.id, chosenHull.id) { quickOrderHull = null }
            },
        ) {
            if (hasArtwork(chosenHull.artwork, variant = "cutout")) {
                Artwork(chosenHull.artwork, Modifier.fillMaxWidth().height(104.dp), variant = "cutout")
            }
            Caption(chosenHull.specification)
            Text("Bauzeit ${duration(chosenHull.buildHours.toLong())} · Fertig ${timestamp(world.hour + chosenHull.buildHours)}",
                style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            RepublicHairline()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetComparisonRow("Credits", balance.credits, cost.credits, creditsAfter)
                RepublicHairline()
                BudgetComparisonRow("Legierung", balance.alloy, cost.alloy, alloyAfter)
            }
        }
    }
}

@Composable
private fun CostPill(text: String, covered: Boolean) {
    val tint = if (covered) Republic.Paper else Republic.Amber
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = tint,
        modifier = Modifier
            .clip(Republic.Pill)
            .background(if (covered) Republic.Raised else Republic.AmberDim)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun BuildFile(world: WorldState, yard: Shipyard, hull: Hull, model: CampaignViewModel, close: () -> Unit) {
    if (hasArtwork(hull.artwork)) {
        HeroArtworkBanner(
            assetId = hull.artwork,
            eyebrow = "BAUAUFTRAG · ${yard.name.uppercase()}",
            title = "${hull.name}-Klasse",
            subtitle = hull.specification,
        )
    } else {
        DetailHeading("BAUAUFTRAG", hull.name, hull.specification)
    }

    val quote = Rules.commission(world, world.playerId, yard.id, hull.id)
    val balance = world.account.balance
    val cost = if (quote is Quote.Available) quote.value.cost else hull.cost
    val creditsAfter = balance.credits - cost.credits
    val alloyAfter = balance.alloy - cost.alloy

    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Eyebrow("KOSTEN- & ZEITÜBERSICHT", Republic.Blue)
        KeyValueRow("Bauzeit", "${duration(hull.buildHours.toLong())} · Fertig ${timestamp(world.hour + hull.buildHours)}")
        RepublicHairline()
        BudgetComparisonRow("Credits", balance.credits, cost.credits, creditsAfter)
        RepublicHairline()
        BudgetComparisonRow("Legierung", balance.alloy, cost.alloy, alloyAfter)
    }

    if (quote is Quote.Blocked) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.AmberDim) {
            StatusText(rejectionText(quote.reason), Republic.Amber)
            if (quote.reason == ascendancy.simulation.Rejection.INSUFFICIENT_RESOURCES) {
                val missing = buildList {
                    if (creditsAfter < 0) add("${number(-creditsAfter)} Credits")
                    if (alloyAfter < 0) add("${number(-alloyAfter)} Legierung")
                }.joinToString(" und ")
                if (missing.isNotEmpty()) Caption("Es fehlen $missing auf dem Dienstkonto.", color = Republic.Paper)
            }
        }
    }

    PrimaryAction(
        label = "Bau beauftragen",
        onClick = { model.commission(yard.id, hull.id, close) },
        modifier = Modifier.fillMaxWidth().testTag("confirm_build"),
        icon = Glyphs.Construction,
        enabled = quote is Quote.Available && !model.busy,
    )
}

@Composable
private fun BudgetComparisonRow(label: String, current: Long, cost: Long, remaining: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text(label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            Text("Verfügbar: ${number(current)}", style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("-${number(cost)}", style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            Text(
                text = if (remaining >= 0) "Danach: ${number(remaining)}" else "Defizit: ${number(-remaining)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (remaining >= 0) Republic.Mint else Republic.Amber,
            )
        }
    }
}

@Composable
private fun CourseFile(world: WorldState, fleet: Fleet, detail: Detail, model: CampaignViewModel, close: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(detail.target?.value) }
    var expanded by remember { mutableStateOf(false) }
    val ship = world.ships.find { it.id == detail.auxiliary }
    if (detail.auxiliary != null && ship?.fleetId != fleet.id) {
        Missing()
        return
    }
    val destination = selected?.let(::EntityId)
    val quote = destination?.let { Rules.flight(world, world.playerId, fleet.id, it, ship?.id) }
    val start = world.system(fleet.systemId)

    DetailHeading("FLUGBEFEHL", ship?.name ?: fleet.name, "Abflug aus ${start.name} · Treibstoffbestand ${number(world.account.balance.fuel)}")

    var query by rememberSaveable { mutableStateOf("") }
    var limit by rememberSaveable { mutableIntStateOf(8) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    SecondaryAction(
        label = destination?.let { "Ziel · ${world.system(it).name}" } ?: "Zielsystem auswählen",
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().testTag("pick_destination"),
        icon = Glyphs.Crosshair,
    )
    if (expanded) {
        OutlinedTextField(
            query, { query = it.take(55); limit = 8 }, Modifier.fillMaxWidth().testTag("destination_query"),
            label = { Text("Zielsystem suchen") }, singleLine = true,
        )
        val candidates = remember(world.systems, world.corridor, start.id, query) {
            val text = query.trim()
            world.systems.filter { it.id != start.id && (it.name.contains(text, true) || it.region.contains(text, true)) }
                .sortedWith(compareByDescending<StarSystem> {
                    text.isBlank() && it.id == world.corridor.systemId && world.corridor.status != CorridorStatus.SECURED
                }.thenByDescending { if (text.isBlank()) it.strategicValue else 0 }.thenBy { it.name })
        }
        if (candidates.isEmpty()) Caption("Keine passenden Zielsysteme.")
        candidates.take(limit).forEach { system ->
            RepublicRow(
                title = system.name,
                subtitle = if (system.id == world.corridor.systemId && world.corridor.status != CorridorStatus.SECURED) {
                    "${system.region} · Korridoroperation"
                } else system.region,
                modifier = Modifier.testTag("destination_${system.id.value}"),
                icon = Glyphs.Public,
                onClick = {
                    selected = system.id.value
                    focus.clearFocus()
                    expanded = false
                },
                trailing = { RowArrow() },
            )
        }
        if (candidates.size > limit) SecondaryAction("Weitere Ziele", { limit += 12 })
    }

    when (quote) {
        is Quote.Available -> {
            val plan = quote.value
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
                Eyebrow("ROUTENVORSCHAU", Republic.Blue)
                Text(
                    plan.legs.joinToString(" → ") { world.system(it).name },
                    style = MaterialTheme.typography.titleMedium,
                    color = Republic.Paper,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ResourceMetric(duration(plan.hours.toLong()), "Flugdauer", Modifier.weight(1f), Glyphs.Clock, Republic.Blue)
                    ResourceMetric("${plan.fuel} Trb.", "Verbrauch", Modifier.weight(1f), Glyphs.Fuel, Republic.Mint)
                }
                val travelers = if (ship == null) world.shipsByFleet[fleet.id].orEmpty() else listOf(ship)
                val range = travelers.minOf { it.rangeInLegs }
                Caption("Vorrat für $range Etappen · Route mit ${plan.legs.size - 1} Etappen")
                if (range < plan.legs.size - 1 && !world.rules.unlimitedResources) {
                    Caption("Nothilfe eingerechnet · je fehlender Schiffsetappe 2 Treibstoff zusätzlich.", color = Republic.Amber)
                }
                Caption("Ankunft ${timestamp(world.hour + plan.hours)} · Restbestand ${number(world.account.balance.fuel - plan.fuel)} Treibstoff")
                if (ship != null && world.ships.count { it.fleetId == fleet.id } > 1) {
                    StatusText("Das Schiff wird für diesen Flug als eigenes Detachement geführt.", Republic.Blue)
                }
                if (destination == world.corridor.systemId && world.corridor.status != CorridorStatus.SECURED) {
                    StatusText("Ein stationierter Verband sichert den Korridor Vulpter.", Republic.Mint)
                }
            }
            PrimaryAction(
                label = "Flugbefehl bestätigen",
                onClick = { model.move(fleet.id, destination, ship?.id, plan, close) },
                modifier = Modifier.fillMaxWidth().testTag("confirm_flight"),
                icon = Glyphs.AltRoute,
                enabled = !model.busy,
            )
        }
        is Quote.Blocked -> {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.AmberDim) {
                StatusText(rejectionText(quote.reason), Republic.Amber)
            }
        }
        null -> Caption("Wähle ein Zielsystem aus, um Hyperraumroute, Flugdauer und Treibstoffbedarf vor der Bestätigung zu prüfen.")
    }
}

@Composable
private fun ReportFile(world: WorldState, report: Dispatch, open: (Detail) -> Unit) {
    val brief = world.brief(report)
    val sender = world.sender(report)

    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StatusBadge("${brief.category} · ${brief.channel}", brief.color)
            Text(timestamp(report.hour), style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
        }
        Text(brief.title, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        if (sender != null) {
            RepublicRow(
                title = sender.name,
                subtitle = sender.duty,
                leading = { PersonPortrait(world, sender.id, 42) },
                onClick = { open(Detail(DetailKind.PERSON, sender.id)) },
                trailing = { RowArrow() },
            )
            RepublicHairline()
        }
        Text(brief.body, style = MaterialTheme.typography.bodyLarge, color = Republic.Paper.copy(alpha = 0.92f))
    }

    RepublicSectionHeader("Verknüpfte Akten", "DIREKTZUGRIFF")
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
        var added = false
        report.systemId?.let { id ->
            val sys = world.system(id)
            RepublicRow(
                title = sys.name,
                subtitle = "Systemakte · ${sys.region}",
                icon = Glyphs.Public,
                onClick = { open(Detail(DetailKind.SYSTEM, id)) },
                trailing = { RowArrow() },
            )
            added = true
        }
        world.fleets.find { it.id == report.subjectId }?.let { fleet ->
            if (added) RepublicHairline()
            RepublicRow(
                title = fleet.name,
                subtitle = "Verbandsakte · ${world.location(fleet)}",
                icon = Glyphs.Hub,
                onClick = { open(Detail(DetailKind.FLEET, fleet.id)) },
                trailing = { RowArrow() },
            )
            added = true
        }
        world.ships.find { it.id == report.subjectId }?.let { ship ->
            if (added) RepublicHairline()
            val hull = world.hull(ship.hullId)
            RepublicRow(
                title = ship.name,
                subtitle = "Schiffsakte · ${hull.name}-Klasse",
                leading = if (hasArtwork(hull.artwork, variant = "thumbnail")) {
                    {
                        Box(Modifier.size(64.dp, 36.dp).clip(RoundedCornerShape(8.dp))) {
                            Artwork(hull.artwork, Modifier.fillMaxSize(), variant = "thumbnail")
                        }
                    }
                } else null,
                icon = Glyphs.Ship,
                onClick = { open(Detail(DetailKind.SHIP, ship.id)) },
                trailing = { RowArrow() },
            )
        }
    }
}

@Composable
private fun LedgerFile(world: WorldState) {
    DetailHeading("FLOTTENLOGISTIK", "Dienstkonto", "${world.playerFaction.name} · Tägliche Zuteilung +360 Cr / +12 Leg. / +8 Trb.")
    BalanceStrip(world.account.balance, showDailyAllocation = true)
    RepublicSectionHeader("Letzte Buchungen", "KONTOAUSZUG")
    if (world.ledger.isEmpty()) {
        EmptyStatePanel(Glyphs.ReceiptLong, "Noch keine Buchungen", "Die Startbestände sind verfügbar. Alle Aufträge und Zuteilungen werden hier protokolliert.")
    } else {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            val entries = world.ledger.asReversed().take(25)
            entries.forEachIndexed { idx, entry ->
                val isPositive = entry.change.credits >= 0 && entry.change.alloy >= 0 && entry.change.fuel >= 0
                RepublicRow(
                    title = entry.reason.label(),
                    subtitle = timestamp(entry.hour),
                    icon = Glyphs.ReceiptLong,
                    tint = if (isPositive) Republic.Mint else Republic.Amber,
                    trailing = {
                        Text(
                            entry.change.signedLabel(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isPositive) Republic.Mint else Republic.Paper,
                        )
                    },
                )
                if (idx < entries.lastIndex) RepublicHairline()
            }
        }
    }
}

@Composable
private fun DetailHeading(label: String, title: String, body: String, tint: Color = Republic.Blue) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Eyebrow(label, tint)
        Text(title, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        Caption(body)
    }
}

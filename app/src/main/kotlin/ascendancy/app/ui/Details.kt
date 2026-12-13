package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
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
) {
    val subject = detail.id
    val isFavorite = detail.key in model.favorites
    SheetColumn {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(close) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
            Spacer(Modifier.weight(1f))
            if (detail.kind in setOf(DetailKind.FLEET, DetailKind.SHIP, DetailKind.SYSTEM, DetailKind.PERSON, DetailKind.REPORT)) {
                IconButton({ model.toggleFavorite(detail.key) }) {
                    Icon(
                        if (isFavorite) Glyphs.BookmarkAdded else Glyphs.BookmarkBorder,
                        if (isFavorite) "Aus Favoriten entfernen" else "Zu Favoriten hinzufügen",
                    )
                }
            }
            TextButton(clock, Modifier.heightIn(min = 48.dp)) {
                Icon(if (model.speed == 0) Glyphs.PauseCircle else Glyphs.PlayCircle, null, Modifier.size(19.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (model.speed == 0) "Pause" else "${model.speed}×")
            }
        }
        when (detail.kind) {
            DetailKind.FLEET -> world.fleets.find { it.id == subject }?.let { FleetFile(world, it, open) } ?: Missing()
            DetailKind.SHIP -> world.ships.find { it.id == subject }?.let { ShipFile(world, it, open) } ?: Missing()
            DetailKind.SYSTEM -> world.systems.find { it.id == subject }?.let { SystemFile(world, it, open) } ?: Missing()
            DetailKind.PERSON -> world.people.find { it.id == subject }?.let { PersonFile(world, it, open) } ?: Missing()
            DetailKind.YARD -> world.shipyards.find { it.id == subject }?.let { ShipyardFile(world, it, open) } ?: Missing()
            DetailKind.REPORT -> world.dispatches.find { it.id == subject }?.let { ReportFile(world, it, open) } ?: Missing()
            DetailKind.COURSE -> world.fleets.find { it.id == subject }?.let { CourseFile(world, it, detail, model, close) } ?: Missing()
            DetailKind.BUILD -> {
                val yard = world.shipyards.find { it.id == subject }
                val hull = world.hulls.find { it.id == detail.auxiliary }
                if (yard != null && hull != null) BuildFile(world, yard, hull, model, close) else Missing()
            }
            DetailKind.LEDGER -> LedgerFile(world)
        }
        InlineNotice(model)
    }
}

@Composable
private fun Missing() {
    SectionTitle("Eintrag nicht verfügbar")
    Caption("Dieser Eintrag ist im geladenen Spielstand nicht vorhanden.")
}

@Composable
private fun FleetFile(world: WorldState, fleet: Fleet, open: (Detail) -> Unit) {
    val ships = world.ships.filter { it.fleetId == fleet.id }
    val transit = fleet.voyage
    val canMove = world.hasPermission(world.playerId, fleet.factionId, Permission.ISSUE_FLIGHT_ORDERS)
    var tab by rememberSaveable { mutableStateOf("Übersicht") }
    DetailHeading("EINSATZVERBAND", fleet.name, world.location(fleet))
    StatusText(if (transit == null) "Stationiert" else "Im Transit", if (transit == null) Republic.Mint else Republic.Blue)
    Row(horizontalArrangement = Arrangement.spacedBy(25.dp)) {
        ResourceMetric(ships.size.toString(), "Schiffe")
        ResourceMetric("${ships.map { it.condition }.average().toInt()} %", "Mittlerer Zustand")
    }
    PrimaryAction(
        "Kurs setzen", { open(Detail(DetailKind.COURSE, fleet.id)) },
        Modifier.fillMaxWidth().testTag("course"), Glyphs.AltRoute,
        enabled = transit == null && canMove,
    )
    if (transit != null) {
        val fraction = (world.hour - transit.departureHour).toFloat() / (transit.arrivalHour - transit.departureHour)
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        Caption("Neuer Kurs nach Ankunft verfügbar. Ziel: ${world.system(transit.legs.last()).name}.")
    } else if (!canMove) Caption("Für diesen Verband fehlt die Befehlsvollmacht.")
    FilterLine(listOf("Übersicht", "Schiffe", "Verlauf"), tab) { tab = it }
    when (tab) {
        "Verlauf" -> {
            val reports = world.dispatches.filter { it.subjectId == fleet.id }.asReversed()
            if (reports.isEmpty()) Caption("Für diesen Verband sind noch keine Meldungen eingegangen.")
            reports.take(15).forEach {
                ReportRow(world, it) { open(Detail(DetailKind.REPORT, it.id)) }
            }
        }
        else -> {
            if (tab == "Übersicht") {
                val place = world.system(fleet.systemId)
                RepublicRow(if (transit == null) "Standort" else "Abflugort", place.name, icon = Glyphs.Public,
                    onClick = { open(Detail(DetailKind.SYSTEM, place.id)) }, trailing = { RowArrow() })
            }
            ships.forEach { ship ->
                val hull = world.hull(ship.hullId)
                val thumbnail: (@Composable () -> Unit)? = if (hasArtwork(hull.artwork, variant = "thumbnail")) {
                    { Artwork(hull.artwork, Modifier.size(44.dp).clip(Republic.Corner), variant = "thumbnail") }
                } else null
                RepublicRow(
                    ship.name, "${hull.name} · ${ship.condition} %",
                    icon = Glyphs.Description, leading = thumbnail,
                    onClick = { open(Detail(DetailKind.SHIP, ship.id)) }, trailing = { RowArrow() },
                )
            }
        }
    }
}

@Composable
private fun ShipFile(world: WorldState, ship: Ship, open: (Detail) -> Unit) {
    val hull = world.hull(ship.hullId)
    val fleet = world.fleet(ship.fleetId)
    val officer = world.people.find { it.id == ship.commanderId }
    val canMove = fleet.voyage == null && world.hasPermission(world.playerId, fleet.factionId, Permission.ISSUE_FLIGHT_ORDERS)
    var tab by rememberSaveable { mutableStateOf("Übersicht") }
    if (hasArtwork(hull.artwork)) Artwork(hull.artwork, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Republic.Corner))
    DetailHeading(hull.name.uppercase(), ship.name, hull.specification)
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        ResourceMetric("${ship.condition} %", "Zustand")
        ResourceMetric("${ship.commissionedHour / 24 + 1}", "Tag der Indienststellung")
    }
    PrimaryAction(
        "Schiff verlegen", { open(Detail(DetailKind.COURSE, fleet.id, ship.id)) },
        Modifier.fillMaxWidth(), Glyphs.AltRoute, enabled = canMove,
    )
    if (!canMove) Caption(if (fleet.voyage != null) "Das Schiff befindet sich im Transit." else "Für dieses Schiff fehlt die Befehlsvollmacht.")
    FilterLine(listOf("Übersicht", "Details", "Verlauf"), tab) { tab = it }
    when (tab) {
        "Übersicht" -> {
            RepublicRow(fleet.name, world.location(fleet), icon = Glyphs.Hub,
                onClick = { open(Detail(DetailKind.FLEET, fleet.id)) }, trailing = { RowArrow() })
            RepublicRow("Kommando", officer?.name ?: "Dienstposten unbesetzt", icon = Glyphs.Badge,
                onClick = officer?.let { { open(Detail(DetailKind.PERSON, officer.id)) } })
        }
        "Details" -> {
            Caption("Klasse · ${hull.name}")
            Caption("Eigentümer · ${world.factions.first { it.id == fleet.factionId }.name}")
            Caption("Kennung · ${ship.id.value}")
        }
        "Verlauf" -> {
            RepublicRow("Indienststellung", timestamp(ship.commissionedHour), icon = Glyphs.History)
            world.dispatches.filter { it.subjectId == ship.id }.asReversed().take(15).forEach {
                ReportRow(world, it) { open(Detail(DetailKind.REPORT, it.id)) }
            }
        }
    }
}

@Composable
private fun SystemFile(world: WorldState, system: StarSystem, open: (Detail) -> Unit) {
    val faction = world.allegiance(system)
    val operation = world.corridor.takeIf { it.systemId == system.id }
    var tab by rememberSaveable { mutableStateOf("Übersicht") }
    val artwork = system.artwork ?: AssetId(system.id.value)
    if (hasArtwork(artwork)) Artwork(artwork, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Republic.Corner))
    DetailHeading(system.region.uppercase(), system.name, system.description)
    StatusText(allegianceLabel(faction), allegianceColor(faction))
    if (operation != null) {
        when (operation.status) {
            CorridorStatus.WATCH -> Caption("Ziviler Transit unter Beobachtung.")
            CorridorStatus.DISRUPTED -> StatusText("Versorgung unterbrochen", Republic.Amber)
            CorridorStatus.SECURED -> StatusText("Transit gesichert", Republic.Mint)
        }
    }
    val candidate = world.fleets.firstOrNull {
        Rules.flight(world, world.playerId, it.id, system.id) is Quote.Available
    }
    if (candidate != null) {
        PrimaryAction(
            "Verband hierher beordern",
            { open(Detail(DetailKind.COURSE, candidate.id, target = system.id)) },
            Modifier.fillMaxWidth(), Glyphs.AltRoute,
        )
    } else {
        val firstFleet = world.fleets.first()
        val quote = Rules.flight(world, world.playerId, firstFleet.id, system.id)
        if (quote is Quote.Blocked) Caption(rejectionText(quote.reason))
    }
    FilterLine(listOf("Übersicht", "Details", "Verlauf"), tab) { tab = it }
    when (tab) {
        "Übersicht" -> {
            world.fleets.filter { it.systemId == system.id && it.voyage == null }.forEach {
                RepublicRow(it.name, "Stationiert", icon = Glyphs.Hub,
                    onClick = { open(Detail(DetailKind.FLEET, it.id)) }, trailing = { RowArrow() })
            }
            world.shipyards.filter { it.systemId == system.id }.forEach {
                RepublicRow(it.name, "Orbitale Fertigung", icon = Glyphs.Construction,
                    onClick = { open(Detail(DetailKind.YARD, it.id)) }, trailing = { RowArrow() })
            }
        }
        "Details" -> {
            Caption("Besitz · ${world.factions.first { it.id == system.ownerId }.name}")
            Caption("Kontrolle · ${world.factions.first { it.id == system.controllerId }.name}")
            for (route in world.routes.filter { it.from == system.id || it.to == system.id }) {
                val neighbor = world.system(if (route.from == system.id) route.to else route.from)
                RepublicRow(neighbor.name, duration(route.hours.toLong()), icon = Glyphs.AltRoute,
                    onClick = { open(Detail(DetailKind.SYSTEM, neighbor.id)) }, trailing = { RowArrow() })
            }
        }
        "Verlauf" -> {
            val reports = world.dispatches.filter { it.systemId == system.id }.asReversed()
            if (reports.isEmpty()) Caption("Zu diesem System liegen noch keine Berichte vor.")
            reports.take(15).forEach { ReportRow(world, it) { open(Detail(DetailKind.REPORT, it.id)) } }
        }
    }
}

@Composable
private fun PersonFile(world: WorldState, person: Person, open: (Detail) -> Unit) {
    PersonPortrait(person, if (person.id == world.playerId) world.portrait else null, 68)
    DetailHeading("PERSONALAKTE", person.name, person.duty)
    Caption(listOfNotNull("${person.age} Jahre", person.pronouns.takeIf { it.isNotBlank() },
        world.factions.first { it.id == person.factionId }.name).joinToString(" · "))
    RepublicRow("Herkunft", world.system(person.origin).name, icon = Glyphs.Public,
        onClick = { open(Detail(DetailKind.SYSTEM, person.origin)) }, trailing = { RowArrow() })
}

@Composable
private fun ShipyardFile(world: WorldState, yard: Shipyard, open: (Detail) -> Unit) {
    val order = world.orders.find { it.shipyardId == yard.id }
    val supervisor = world.people.first { it.id == yard.supervisorId }
    DetailHeading("FERTIGUNG", yard.name, "Werftleitung · ${supervisor.name}")
    StatusText(if (order == null) "Werftplatz frei" else "Fertigung läuft", if (order == null) Republic.Mint else Republic.Blue)
    if (order != null) {
        val name = world.hull(order.hullId).name
        val progress = (world.hour - order.startHour).toFloat() / (order.readyHour - order.startHour)
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
            SectionTitle(name)
            Caption("Indienststellung in ${duration(order.readyHour - world.hour)}")
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Caption("Gebucht · ${order.paid.label()}")
        }
    }
    SectionTitle("Schiffsklassen")
    for (hull in world.hulls) {
        RepublicRow(hull.name, "${hull.cost.label()} · ${duration(hull.buildHours.toLong())}",
            icon = Glyphs.Description, onClick = { open(Detail(DetailKind.BUILD, yard.id, hull.id)) },
            trailing = { RowArrow() })
        HorizontalDivider()
    }
    Caption("Fertige Schiffe werden einem Verband in Kuat zugeteilt. Ist keiner stationiert, entsteht die Werftreserve.")
}

@Composable
private fun BuildFile(world: WorldState, yard: Shipyard, hull: Hull, model: CampaignViewModel, close: () -> Unit) {
    if (hasArtwork(hull.artwork)) Artwork(hull.artwork, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Republic.Corner))
    DetailHeading("BAUAUFTRAG", hull.name, hull.specification)
    val quote = Rules.commission(world, world.playerId, yard.id, hull.id)
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
        Eyebrow("KOSTEN UND FERTIGUNG")
        Text(hull.cost.label(), style = MaterialTheme.typography.titleLarge)
        Caption("${duration(hull.buildHours.toLong())} · 1 Werftplatz in Kuat")
        if (quote is Quote.Available) {
            Caption("Budget danach · ${number(world.account.balance.credits - hull.cost.credits)} Credits")
        }
    }
    if (quote is Quote.Blocked) Caption(rejectionText(quote.reason))
    PrimaryAction(
        "Bau beauftragen", { model.commission(yard.id, hull.id, close) },
        Modifier.fillMaxWidth().testTag("confirm_build"), Glyphs.Construction,
        enabled = quote is Quote.Available && !model.busy,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseFile(world: WorldState, fleet: Fleet, detail: Detail, model: CampaignViewModel, close: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(detail.target?.value) }
    var expanded by remember { mutableStateOf(false) }
    val ship = world.ships.find { it.id == detail.auxiliary }
    val destination = selected?.let(::EntityId)
    val quote = destination?.let { Rules.flight(world, world.playerId, fleet.id, it, ship?.id) }
    val start = world.system(fleet.systemId)
    DetailHeading("FLUGBEFEHL", ship?.name ?: fleet.name, "Abflug aus ${start.name}")
    Box {
        SecondaryAction(
            destination?.let { world.system(it).name } ?: "Zielsystem auswählen",
            { expanded = true }, Modifier.fillMaxWidth().testTag("pick_destination"),
        )
        DropdownMenu(expanded, { expanded = false }) {
            world.systems.filter { it.id != start.id }.sortedBy { it.name }.forEach { system ->
                val candidate = Rules.flight(world, world.playerId, fleet.id, system.id, ship?.id)
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(system.name)
                            Caption(when (candidate) {
                                is Quote.Available -> duration(candidate.value.hours.toLong())
                                is Quote.Blocked -> rejectionText(candidate.reason)
                            })
                        }
                    },
                    onClick = { selected = system.id.value; expanded = false },
                    modifier = Modifier.testTag("destination_${system.id.value}"),
                )
            }
        }
    }
    when (quote) {
        is Quote.Available -> {
            val plan = quote.value
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
                Eyebrow("ROUTENVORSCHAU")
                Text(plan.legs.joinToString(" → ") { world.system(it).name }, style = MaterialTheme.typography.titleMedium)
                Caption("${duration(plan.hours.toLong())} · ${plan.fuel} Treibstoff · Ankunft ${timestamp(world.hour + plan.hours)}")
                if (ship != null && world.ships.count { it.fleetId == fleet.id } > 1) {
                    Caption("Das Schiff wird für den Flug als eigener Verband geführt.")
                }
                if (destination == world.corridor.systemId && world.corridor.status != CorridorStatus.SECURED) {
                    Caption("Ein stationierter Verband sichert den Korridor bei einer Versorgungsstörung.")
                }
            }
            PrimaryAction(
                "Flugbefehl bestätigen",
                { model.move(fleet.id, destination, ship?.id, plan, close) },
                Modifier.fillMaxWidth().testTag("confirm_flight"), Glyphs.AltRoute, enabled = !model.busy,
            )
        }
        is Quote.Blocked -> Caption(rejectionText(quote.reason))
        null -> Caption("Die Vorschau zeigt Route, Dauer und Treibstoff vor der Bestätigung.")
    }
}

@Composable
private fun ReportFile(world: WorldState, report: Dispatch, open: (Detail) -> Unit) {
    val brief = world.brief(report)
    DetailHeading(brief.category, brief.title, timestamp(report.hour), brief.color)
    Text(brief.body, style = MaterialTheme.typography.bodyLarge)
    report.systemId?.let { id ->
        RepublicRow(world.system(id).name, "Systemakte", icon = Glyphs.Public,
            onClick = { open(Detail(DetailKind.SYSTEM, id)) }, trailing = { RowArrow() })
    }
    world.fleets.find { it.id == report.subjectId }?.let { fleet ->
        RepublicRow(fleet.name, "Verbandsakte", icon = Glyphs.Hub,
            onClick = { open(Detail(DetailKind.FLEET, fleet.id)) }, trailing = { RowArrow() })
    }
    world.ships.find { it.id == report.subjectId }?.let { ship ->
        RepublicRow(ship.name, "Schiffsakte", icon = Glyphs.Description,
            onClick = { open(Detail(DetailKind.SHIP, ship.id)) }, trailing = { RowArrow() })
    }
}

@Composable
private fun LedgerFile(world: WorldState) {
    DetailHeading("FLOTTENLOGISTIK", "Dienstkonto", world.playerFaction.name)
    BalanceStrip(world.account.balance)
    SectionTitle("Letzte Buchungen")
    if (world.ledger.isEmpty()) Caption("Die Startbestände sind verfügbar. Es gab noch keine Buchungen.")
    for (entry in world.ledger.asReversed().take(20)) {
        RepublicRow(entry.reason.label(), "${entry.change.label()} · ${timestamp(entry.hour)}", icon = Glyphs.ReceiptLong)
        HorizontalDivider()
    }
}

@Composable
private fun DetailHeading(label: String, title: String, body: String, tint: Color = Republic.Blue) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Eyebrow(label, tint)
        Text(title, style = MaterialTheme.typography.headlineLarge)
        Caption(body)
    }
}

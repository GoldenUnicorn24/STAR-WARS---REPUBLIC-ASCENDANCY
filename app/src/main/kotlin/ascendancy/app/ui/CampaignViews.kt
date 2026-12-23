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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
    val playerMembership = world.primaryMembership(person.id)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri, forActiveCampaign = true)
    }

    val reviews = remember(world) { ascendancy.simulation.ServiceReview.all(world) }
    val ageVal = GalacticCalendar.age(person, world.hour)
    val bioBase = person.biologicalAge
    val ageLabel = if (person.isClone && bioBase != null) "$ageVal J. chron. · ${bioBase + ((ageVal - person.age).coerceAtLeast(0) * 2)} J. biol. (Klon)" else "$ageVal Jahre"
    var photo by remember { mutableStateOf(false) }
    CampaignList {
        item(key = "identity") {
            Column(verticalArrangement = Arrangement.spacedBy(Os.m)) {
                val posts = world.activePositionsOf(person.id)
                PersonCover(world, person, listOfNotNull(world.primaryRank(person.id)?.name, if (world.travelling(person.id)) "Auf Reisen" else world.system(person.locationId).name).joinToString(" · "), posts.joinToString(" · ") { it.name }.ifBlank { person.duty },
                    Modifier.bleed(top = 16.dp), tag = "profile_portrait", onPicture = { photo = !photo }) {
                    Text(listOfNotNull(ageLabel, person.gender.takeIf { it.isNotBlank() }, "aus ${world.system(person.origin).name}", world.playerFaction.name).joinToString(" · "), style = Os.note, color = Os.quiet)
                }
                if (photo) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Os.s)) {
                    PremiumSecondaryButton(if (world.portrait == null) "Porträt hinzufügen" else "Porträt ändern", { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f), Glyphs.AddPhotoAlternate)
                    if (world.portrait != null) PremiumDestructiveButton("Entfernen", model::clearActivePortrait, Modifier.weight(0.75f), Glyphs.Delete)
                }
                if (photo) FaceChooser(person.gender) { model.choosePortrait(it, forActiveCampaign = true) }
                KeyFigures(listOf(Triple("Erfahrung", number(person.condition.experience.toLong()), Os.text), Triple("Beurteilung", playerMembership?.assessment?.toString() ?: "–", Os.text), Triple("Ruf", "${person.condition.reputation}", Os.text)))
            }
        }
        item(key = "deeds") { Deeds(listOf(
            Deed("Privatleben", Glyphs.Home, "open_quarters") { open(Detail(DetailKind.QUARTERS)) },
            Deed("Training", Glyphs.TrendingUp, "profile_training") { open(Detail(DetailKind.PERSON, person.id, EntityId("tab.skills"))) },
            Deed("Politik", Glyphs.AccountBalance, "profile_council") { open(Detail(DetailKind.COUNCIL)) },
            Deed("Geschichte", Glyphs.History, "profile_story") { open(Detail(DetailKind.STORY)) })) }
        // What comes next is what this page is opened for. The offices one already holds follow after it.
        if (reviews.isEmpty()) item(key = "career_none") {
            Column(Modifier.testTag("career_next")) {
                OsSection("Nächster Schritt")
                val ways = remember(world) { ascendancy.simulation.CareerMoves.ways(world) }
                val up = ways.any { it.move == ascendancy.simulation.PostMove.UP }
                Caption(when {
                    ways.isEmpty() -> "Auf deiner Seite ist gerade kein anderer Posten frei. Sobald einer frei wird, steht er hier."
                    up -> "Diese Posten sind frei und liegen über deinem heutigen Amt:"
                    ways.all { it.move == ascendancy.simulation.PostMove.DOWN } -> "Über deinem Amt ist gerade kein Posten frei. Frei sind nur niedrigere, ein Wechsel wäre eine Rückstufung."
                    else -> "Über deinem Amt ist gerade kein Posten frei. Möglich ist ein Wechsel:"
                })
                ways.forEach { way ->
                    val need = when (way.problem) {
                        null -> "Du erfüllst die Voraussetzungen."
                        ascendancy.simulation.Rejection.MEMBERSHIP_REQUIRED -> "Setzt die Aufnahme in diese Organisation voraus."
                        else -> way.rank?.let { "Nötig: ${it.name}, Erfahrung ${it.experience}, Beurteilung ${it.assessment}" + if (it.recommendations > 0) ", ${it.recommendations} ${if (it.recommendations == 1) "Empfehlung" else "Empfehlungen"}" else "" }
                    }
                    OsRow(way.post.name, listOfNotNull("${way.move.label} · ${world.organizationsById[way.post.organizationId]?.name}", need).joinToString("\n"), Modifier.testTag("career_other"),
                        state = if (way.open) "Bewerben" else null, tint = if (way.move == ascendancy.simulation.PostMove.DOWN) Os.warning else Os.good) { open(Detail(DetailKind.POSITION, way.post.id)) }
                }
                FileLink("Alle offenen Stellen", "${world.positions.count { it.id !in world.appointmentsByPosition }} Dienstposten sind frei", Glyphs.AccountTree) { open(Detail(DetailKind.ORGANIZATIONS)) }
            }
        }
        reviews.forEach { review ->
            item(key = "career_${review.position.id.value}") {
                val needs = ascendancy.simulation.ServiceReview.needs(world, review)
                Column(Modifier.testTag("career_next")) {
                    OsSection("Nächster Schritt")
                    Text("${review.rank.name} · ${review.position.name}", style = Os.title, color = Os.text)
                    Text(world.organizationsById[review.position.organizationId]?.name.orEmpty(), style = Os.note, color = Os.quiet)
                    Spacer(Modifier.height(Os.xs))
                    // What is missing first. What is met needs no line of its own.
                    needs.filter { !it.met }.forEach { FactLine(it.label, "${it.have} · nötig ${it.need}", tint = Os.warning) }
                    val met = needs.filter { it.met }
                    if (met.isNotEmpty()) Text("Erfüllt: ${met.joinToString { it.label }}", style = Os.note, color = Os.good)
                    if (review.reason == null) PrimaryAction("Beförderung beantragen", { model.submit { id, actor -> ascendancy.simulation.SocietyOrder.Review(id, actor, review.position.id) } }, Modifier.fillMaxWidth().testTag("career_request"), Glyphs.TrendingUp, !model.busy)
                }
            }
        }
        if (world.officialAssignments.isNotEmpty()) item(key = "opening_assignment") { Column { AssignmentRows(world, world.playerId, open, document = false) } }
        item(key = "offices") { Column { ResponsibilityPanel(world, open) } }
        item(key = "succession") { SuccessionPanel(world, model) }
        item(key = "politics") { Column { OsSection("Politik"); CouncilRow(world, open) } }
        item(key = "story") { StoryPanel(world, open) }
        item(key = "files") {
            Column {
                OsSection("Akte")
                FileLink("Fähigkeiten und Training", person.skills.let { skills -> Skill.entries.sortedByDescending { skills[it] }.take(3).joinToString { "${it.label} ${skills[it]}" } }, Glyphs.TrendingUp, Modifier.testTag("profile_skills")) { open(Detail(DetailKind.PERSON, person.id, EntityId("tab.skills"))) }
                FileLink("Vorgeschichte und Lebenslauf", "Herkunft, Entscheidungen, Befinden", Glyphs.Badge, Modifier.testTag("profile_file")) { open(Detail(DetailKind.PERSON, person.id)) }
                FileLink("Laufbahn", "Ämter, Bewerbungen und Voraussetzungen", Glyphs.Award, Modifier.testTag("profile_career")) { open(Detail(DetailKind.PERSON, person.id, EntityId("tab.career"))) }
                FileLink("Beziehungen", "${world.relationshipsByPerson[person.id].orEmpty().count { it.to !in world.unmet }} Verbindungen", Glyphs.Handshake, Modifier.testTag("profile_bonds")) { open(Detail(DetailKind.PERSON, person.id, EntityId("tab.bonds"))) }
                FileLink("Chronik", "Laufbahn und galaktische Ereignisse", Glyphs.History) { open(Detail(DetailKind.CHRONICLE)) }
            }
        }
        item(key = "money") {
            Column {
                OsSection("Konten")
                FactLine("Privat", "${number(world.accounts.find { it.id == person.accountId }?.balance?.credits ?: 0)} Credits")
                FileLink("Dienstkonto", "${number(world.account.balance.credits)} Credits · ${number(world.account.balance.alloy)} Legierung · ${number(world.account.balance.fuel)} Treibstoff", Glyphs.AccountBalance) { open(Detail(DetailKind.LEDGER)) }
            }
        }

        item {
            RepublicSectionHeader("Kampagne", "SYSTEM & ARCHIV")
            Spacer(Modifier.height(6.dp))
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                RepublicRow("Speicherstände", "Manuell sichern, laden, importieren oder exportieren", Modifier.testTag("to_saves"), icon = Glyphs.Save, onClick = saves, trailing = { RowArrow() })
                RepublicHairline()
                RepublicRow("Einstellungen", "Haptik, Krisenpause, Animationen & Grafikbestand", icon = Glyphs.Tune, onClick = settings, trailing = { RowArrow() })
                RepublicHairline()
                RepublicRow("Hauptmenü", "Der letzte Simulationsstand ist automatisch gesichert.", Modifier.testTag("to_menu"), icon = Glyphs.Home, onClick = menu, trailing = { RowArrow() })
            }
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
    val chipShape = remember { PlateShape(cut = 6.dp, radius = 4.dp) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { label ->
            val active = selected == label
            Surface(
                onClick = { choose(label) },
                shape = chipShape,
                color = if (active) Republic.BlueDim else Republic.Raised.copy(alpha = 0.65f),
                border = BorderStroke(0.75.dp, if (active) Republic.Blue.copy(alpha = 0.85f) else Republic.Hairline),
                // The color is not the only sign: a screen reader hears which one is chosen.
                modifier = Modifier.heightIn(min = 48.dp).semantics { this.selected = active },
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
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
    world: WorldState,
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
            val daily = Finance.daily(world)
            val resources = world.account.balance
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


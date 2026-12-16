package ascendancy.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.currentArtCatalog
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private val previewCmd = EntityId("cmd.preview")

// ---------------------------------------------------------------------------
// C3: Carrier Hangar & Squadron Roster Section (inside ShipFile / FleetFile)
// ---------------------------------------------------------------------------

@Composable
internal fun SquadronRosterSection(
    world: WorldState,
    ship: Ship,
    model: CampaignViewModel,
) {
    val catalog = currentArtCatalog()
    val fleet = world.fleet(ship.fleetId)
    val canCommand = world.canCommand(world.playerId, fleet) && fleet.voyage == null && !world.inBattle(fleet)
    val onboard = world.squadronsOn(ship.id)
    val used = world.usedHangarSlots(ship.id)
    val capacity = ship.profile.hangar
    if (capacity <= 0) return

    val reserveHere = world.squadrons.filter {
        it.carrierShipId == null && it.factionId == fleet.factionId && it.systemId == fleet.systemId
    }

    RepublicSectionHeader(
        title = "Hangar & Luftgruppen",
        eyebrow = "$used / $capacity PLÄTZE BELEGT",
    )

    if (onboard.isEmpty()) {
        Caption("Keine Jäger- oder Transporterstaffeln an Bord. Neue Staffeln können an einer Werft gefertigt werden.")
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            onboard.forEach { group ->
                val spec = group.spec
                val art = catalog.resolveCraft(spec.artwork, variant = "cutout")
                val replenishQuote = if (group.strength < group.maxStrength) {
                    MilitaryRules.replenishSquadron(world, world.playerId, group.id)
                } else null
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (art != null) {
                            Box(
                                Modifier
                                    .size(72.dp, 46.dp)
                                    .clip(Republic.SmallCorner)
                                    .background(Republic.Oled)
                                    .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
                                    .padding(4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Artwork(art.id, Modifier.fillMaxSize(), variant = art.variant, description = spec.name, contentScale = ContentScale.Fit)
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(group.name, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                            Caption("${spec.role} · ${group.strength}/${group.maxStrength} Maschinen · ${spec.hangarSlots} Hangarplatz")
                            if (spec.troopCapacity > 0) {
                                Caption(
                                    "Transport +${spec.troopCapacity}" + if (spec.heavyLift) " · Schwerlast (AT-TE)" else "",
                                    color = Republic.Mint,
                                )
                            }
                        }
                        StatusBadge("${group.readiness} %", conditionColor(group.readiness))
                    }
                    if (canCommand && (replenishQuote != null)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PremiumSecondaryButton(
                                label = if (replenishQuote is Quote.Available) "Auffüllen (${replenishQuote.value.label()})" else "Auffüllen",
                                onClick = {
                                    model.submitNaval({}) { id, actor ->
                                        MilitaryOrder.ReplenishSquadron(id, actor, group.id)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = replenishQuote is Quote.Available && !model.busy,
                                disabledReason = (replenishQuote as? Quote.Blocked)?.let { rejectionText(it.reason) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (canCommand && reserveHere.isNotEmpty()) {
        RepublicSectionHeader("Verfügbare Staffeln vor Ort", "${reserveHere.size} RESERVE")
        reserveHere.forEach { group ->
            val err = MilitaryRules.assignSquadron(world, world.playerId, group.id, ship.id)
            RepublicRow(
                title = group.name,
                subtitle = "${group.spec.role} · ${group.spec.hangarSlots} Plätze",
                icon = Glyphs.Bolt,
                trailing = {
                    PremiumActionButton(
                        label = "Zuweisen",
                        icon = Glyphs.Add,
                        accent = if (err == null) Republic.Mint else Republic.Muted,
                        onClick = {
                            if (err == null) {
                                model.submitNaval({}) { id, actor ->
                                    MilitaryOrder.AssignSquadron(id, actor, group.id, ship.id)
                                }
                            }
                        },
                    )
                },
            )
            if (err != null) Caption(rejectionText(err), color = Republic.Amber)
            RepublicHairline()
        }
    }
}

// ---------------------------------------------------------------------------
// C3: Strategic Fleet Mission Sheet (inside FleetFile)
// ---------------------------------------------------------------------------

@Composable
internal fun StrategicMissionControl(
    world: WorldState,
    fleet: Fleet,
    model: CampaignViewModel,
) {
    val activeMission = world.missions.firstOrNull { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE }
    val canCommand = world.canCommand(world.playerId, fleet) && !world.inBattle(fleet)
    var showSheet by remember(fleet.id) { mutableStateOf(false) }

    if (activeMission != null) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("AKTIVER EINSATZBEFEHL", Republic.Blue)
                StatusBadge(activeMission.kind.label, Republic.Mint)
            }
            Text(activeMission.notes.ifBlank { "${activeMission.kind.label} · ${world.system(activeMission.targetSystemId).name}" },
                style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            if (canCommand) {
                PremiumTertiaryButton(
                    label = "Einsatzbefehl abbrechen",
                    onClick = {
                        model.submitNaval({}) { id, actor -> MilitaryOrder.CancelMission(id, actor, fleet.id) }
                    },
                    color = Republic.Amber,
                )
            }
        }
    }

    if (canCommand && fleet.voyage == null) {
        PremiumSecondaryButton(
            label = "Einsatzbefehl erteilen",
            onClick = { showSheet = true },
            modifier = Modifier.fillMaxWidth().testTag("strategic_mission"),
            icon = Glyphs.Crosshair,
        )
    }

    if (!showSheet) return

    var selectedKind by remember { mutableStateOf(MissionKind.ATTACK) }
    var targetId by remember {
        val umbara = world.systemsById[EntityId("system.umbara")]?.id
        mutableStateOf(umbara ?: world.systems.first { it.id != fleet.systemId }.id)
    }
    val quote = MilitaryRules.issueMission(world, world.playerId, fleet.id, selectedKind, targetId)
    val hostileHere = world.fleets.filter {
        it.systemId == targetId && it.voyage == null &&
            MilitaryRules.isHostileFaction(world, fleet.factionId, it.factionId) &&
            world.shipsByFleet[it.id].orEmpty().isNotEmpty()
    }
    val forecast = if (hostileHere.isNotEmpty()) {
        CombatEngine.forecast(world, setOf(fleet.id), hostileHere.map { it.id }.toSet(), targetId)
    } else null

    PremiumDecisionSheet(
        eyebrow = "EINSATZBEFEHL · ${fleet.name.uppercase()}",
        title = "${selectedKind.label} · ${world.system(targetId).name}",
        onDismiss = { showSheet = false },
        confirmLabel = "Befehl bestätigen",
        confirmIcon = Glyphs.Crosshair,
        confirmEnabled = quote is Quote.Available && !model.busy,
        confirmDisabledReason = (quote as? Quote.Blocked)?.let { rejectionText(it.reason) },
        onConfirm = {
            model.submitNaval({ showSheet = false }) { id, actor ->
                MilitaryOrder.IssueMission(id, actor, fleet.id, selectedKind, targetId)
            }
        },
    ) {
        ScrollableTabs(
            options = MissionKind.entries.map { it.label },
            selected = selectedKind.label,
            onSelect = { label -> selectedKind = MissionKind.entries.first { it.label == label } },
        )
        Eyebrow("ZIELSYSTEM", Republic.Muted)
        val candidates = remember(world.systems, selectedKind) {
            val hostileFirst = selectedKind in setOf(MissionKind.ATTACK, MissionKind.BLOCKADE, MissionKind.INTERCEPT)
            world.systems.sortedWith(
                compareByDescending<StarSystem> { hostileFirst && it.controllerId != fleet.factionId && it.ownerId != it.controllerId }
                    .thenByDescending { hostileFirst && it.controllerId != fleet.factionId }
                    .thenByDescending { it.strategicValue },
            ).take(10)
        }
        candidates.forEach { sys ->
            val alg = world.allegiance(sys)
            RepublicRow(
                title = sys.name,
                subtitle = "${sys.region} · ${allegianceLabel(alg)}" + if (sys.ownerId != sys.controllerId) " · Umkämpft" else "",
                leading = { FactionEmblem(alg, size = 26, showMedallion = false) },
                onClick = { targetId = sys.id },
                trailing = { RadioButton(selected = targetId == sys.id, onClick = { targetId = sys.id }) },
            )
        }
        val plan = (quote as? Quote.Available)?.value
        if (plan != null) {
            RepublicHairline()
            Caption("Route: ${plan.legs.joinToString(" → ") { world.system(it).name }}")
            Caption("Dauer ${duration(plan.hours.toLong())} · Treibstoff ${plan.fuel} Trb.")
        }
        if (forecast != null) {
            RepublicHairline()
            Eyebrow("GEFECHTSPROGNOSE (UNSICHERHEITSSPANNE)", Republic.Amber)
            Text(
                "Erfolgsaussicht: ${forecast.minWinPct}–${forecast.maxWinPct} %",
                style = MaterialTheme.typography.titleMedium,
                color = Republic.Amber,
            )
            forecast.factors.forEach { Caption(it) }
        }
    }
}

// ---------------------------------------------------------------------------
// C3: Space Battle & After-Action Report Dossier
// ---------------------------------------------------------------------------

@Composable
internal fun BattleFile(
    world: WorldState,
    id: EntityId,
    model: CampaignViewModel,
    open: (Detail) -> Unit,
    resume: () -> Unit,
) {
    val active = world.battles.firstOrNull { it.id == id }
    val report = world.battleReports.firstOrNull { it.id == id || it.battleId == id }
    val catalog = currentArtCatalog()

    if (active != null) {
        val sys = world.system(active.systemId)
        val sysArt = catalog.resolvePlanet(sys.id)
        if (sysArt != null) {
            HeroArtworkBanner(
                assetId = sysArt.id,
                eyebrow = "AKTIVES RAUMGEFECHT · ${active.phase.label.uppercase()}",
                title = "Schlacht über ${sys.name}",
                subtitle = "Nächste Phase in ${duration(active.nextPhaseHour - world.hour)}",
                eyebrowColor = Republic.Red,
                badge = { StatusBadge(active.phase.label, Republic.Red) },
            )
        } else {
            Eyebrow("AKTIVES RAUMGEFECHT · ${active.phase.label.uppercase()}", Republic.Red)
            Text("Schlacht über ${sys.name}", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        }

        val forecast = CombatEngine.forecast(world, active.attackerFleetIds, active.defenderFleetIds, active.systemId)
        val atkShips = world.ships.count { it.fleetId in active.attackerFleetIds }
        val defShips = world.ships.count { it.fleetId in active.defenderFleetIds }
        val atkFaction = world.factions.first { it.id == active.attackerFactionId }
        val defFaction = world.factions.first { it.id == active.defenderFactionId }

        CompactMetricStrip(
            listOf(
                Triple("ANGREIFER", "$atkShips Schiffe", allegianceColor(atkFaction.allegiance)),
                Triple("PROGNOSE", "${forecast.minWinPct}–${forecast.maxWinPct} %", Republic.Amber),
                Triple("VERTEIDIGER", "$defShips Schiffe", allegianceColor(defFaction.allegiance)),
            ),
        )

        val playerCanDirect = (active.attackerFleetIds + active.defenderFleetIds).any { fid ->
            world.fleetsById[fid]?.let { world.canCommand(world.playerId, it) } == true
        }
        if (world.tactical?.battleId == active.id) {
            PremiumPrimaryButton("Gefecht fortsetzen", resume, Modifier.fillMaxWidth().testTag("battle_resume"), icon = Glyphs.Crosshair)
        } else if (playerCanDirect) {
            val obstacle = ascendancy.simulation.TacticalEngine.obstacle(world, world.playerId, active)
            PremiumPrimaryButton("Selbst führen", { model.beginBattle(active.id, resume) }, Modifier.fillMaxWidth().testTag("battle_lead"),
                icon = Glyphs.Crosshair, enabled = obstacle == null && !model.busy,
                disabledReason = when (obstacle) {
                    ascendancy.simulation.Rejection.NOT_PRESENT -> "Du bist nicht vor Ort. Gehe vor dem Abflug an Bord. Dieses Gefecht führt der Stab."
                    null -> null
                    else -> rejectionText(obstacle)
                })
            Caption("Oder lass die Zeit weiterlaufen: Dann entscheidet der Stab nach deiner Direktive. Beides zugleich geht nicht.")
        }
        if (playerCanDirect && world.tactical == null) {
            RepublicSectionHeader("Taktische Direktive", "GEFECHTSFÜHRUNG")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalDirective.entries.forEach { directive ->
                    val current = if (active.attackerFleetIds.any { fid -> world.fleetsById[fid]?.let { world.canCommand(world.playerId, it) } == true }) {
                        active.attackerDirective
                    } else active.defenderDirective
                    val selected = current == directive
                    PremiumActionButton(
                        label = directive.label,
                        icon = if (selected) Glyphs.Check else Glyphs.Shield,
                        accent = if (selected) Republic.Mint else Republic.Blue,
                        onClick = {
                            model.submitNaval({}) { cmdId, actor ->
                                MilitaryOrder.BattleDirective(cmdId, actor, active.id, directive)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        RepublicSectionHeader("Gefechtsverlauf", "${active.roundLog.size} PHASEN")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            active.roundLog.forEachIndexed { idx, line ->
                if (idx > 0) RepublicHairline()
                Text(line, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
            }
        }
        FileLink(sys.name, "Systemakte öffnen", Glyphs.Public, allegianceColor(world.allegiance(sys))) {
            open(Detail(DetailKind.SYSTEM, sys.id))
        }
        return
    }

    if (report != null) {
        val sys = world.system(report.systemId)
        val victor = report.victorFactionId?.let { vid -> world.factions.firstOrNull { it.id == vid } }
        val sysArt = catalog.resolvePlanet(sys.id)
        if (sysArt != null) {
            HeroArtworkBanner(
                assetId = sysArt.id,
                eyebrow = "GEFECHTSBERICHT · ${galacticDate(report.endHour)}",
                title = "Schlacht über ${sys.name}",
                subtitle = report.summary,
                eyebrowColor = victor?.let { allegianceColor(it.allegiance) } ?: Republic.Amber,
                badge = { StatusBadge(victor?.name ?: "Unentschieden", victor?.let { allegianceColor(it.allegiance) } ?: Republic.Amber) },
            )
        } else {
            Eyebrow("GEFECHTSBERICHT · ${galacticDate(report.endHour)}", Republic.Blue)
            Text("Schlacht über ${sys.name}", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
            Caption(report.summary)
        }

        CompactMetricStrip(
            listOf(
                Triple("ANGREIFER", "${report.attackerShipsBefore} → ${report.attackerShipsAfter}", Republic.Blue),
                Triple("VERTEIDIGER", "${report.defenderShipsBefore} → ${report.defenderShipsAfter}", Republic.Red),
                Triple("STAFFELN", "-${report.squadronLosses}", Republic.Amber),
            ),
        )

        if (report.led) Caption("Persönlich geführt · ${duration(report.durationHours.toLong())} Einsatzzeit", color = Republic.Mint)
        if (report.destroyedShips.isNotEmpty() || report.damagedShips.isNotEmpty()) {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                if (report.destroyedShips.isNotEmpty()) {
                    Eyebrow("VERLUSTE", Republic.Red)
                    Text(report.destroyedShips.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
                }
                if (report.damagedShips.isNotEmpty()) {
                    if (report.destroyedShips.isNotEmpty()) RepublicHairline()
                    Eyebrow("BESCHÄDIGTE EINHEITEN", Republic.Amber)
                    Text(report.damagedShips.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
                }
            }
        }

        if (report.orbitalControlChanged) {
            Caption("Orbitalkontrolle gewechselt. Politische Zugehörigkeit und Bodenbesetzung bleiben getrennt von der Raumschlacht.", color = Republic.Mint)
        }

        RepublicSectionHeader("Gefechtsprotokoll", "${report.roundLog.size} EINTRÄGE")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            report.roundLog.forEachIndexed { idx, line ->
                if (idx > 0) RepublicHairline()
                Text(line, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
            }
        }
        FileLink(sys.name, "Systemakte öffnen", Glyphs.Public, allegianceColor(world.allegiance(sys))) {
            open(Detail(DetailKind.SYSTEM, sys.id))
        }
        return
    }

    EmptyStatePanel(Glyphs.Shield, "Gefechtsakte nicht verfügbar", "Zu dieser Kennung liegt kein aktiver oder archivierter Gefechtsbericht vor.")
}

// ---------------------------------------------------------------------------
// C4: GAR & CIS Ground Formation File
// ---------------------------------------------------------------------------

@Composable
internal fun GroundFormationFile(
    world: WorldState,
    formation: GroundFormation,
    model: CampaignViewModel,
    open: (Detail) -> Unit,
) {
    val catalog = currentArtCatalog()
    val system = world.system(formation.systemId)
    val faction = world.factions.first { it.id == formation.factionId }
    val accent = allegianceColor(faction.allegiance)
    val embarkedFleet = formation.embarkedFleetId?.let { world.fleetsById[it] }
    val leadArt = formation.leadUnitArtwork?.let { catalog.resolveUnit(it, variant = "hero") }
    var showEmbarkSheet by remember(formation.id) { mutableStateOf(false) }

    if (leadArt != null) {
        HeroArtworkBanner(
            assetId = leadArt.id,
            eyebrow = "${formation.tier.label.uppercase()} · ${faction.name.uppercase()}",
            title = formation.name,
            subtitle = embarkedFleet?.let { "Eingeschifft auf ${it.name} (${world.location(it)})" } ?: "Stationiert auf ${system.name}",
            eyebrowColor = accent,
            badge = { FactionBadge(faction.allegiance) },
        )
    } else {
        Eyebrow("${formation.tier.label.uppercase()} · ${faction.name.uppercase()}", accent)
        Text(formation.name, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    }

    CompactMetricStrip(
        listOf(
            Triple("STÄRKE", "${number(formation.manpower.toLong())}", Republic.Paper),
            Triple("BEREIT", "${formation.readiness} %", conditionColor(formation.readiness)),
            Triple("VORRAT", "${formation.supply} %", conditionColor(formation.supply)),
        ),
    )

    if (formation.wounded > 0) {
        Caption("Verwundete in Lazarettbehandlung: ${formation.wounded}", color = Republic.Amber)
    }
    Caption("Transportgewicht ${formation.transportWeight}" + if (formation.needsHeavyLift) " · Erfordert Schwerlast (LAAT/c oder Angriffstransporter)" else "")

    val leader = formation.commanderId?.let { world.peopleById[it] }
    RepublicRow(leader?.name ?: "Kommando unbesetzt",
        if (leader == null) "Derzeit führt niemand diesen Verband vor Ort." else "Kommando · " + (ServicePosts.rank(world, leader.id)?.name ?: leader.duty),
        Modifier.testTag("formation_commander"), icon = Glyphs.Badge, leading = leader?.let { { PersonPortrait(world, it.id, 40) } },
        onClick = leader?.takeIf { it.id !in world.hidden }?.let { { open(Detail(DetailKind.PERSON, it.id)) } }, trailing = leader?.let { { RowArrow() } })

    if (world.canCommandGround(world.playerId, formation)) {
        val refit = MilitaryRules.refitFormation(world, world.playerId, formation.id)
        PremiumSecondaryButton(
            label = "Versorgen und auffrischen" + ((refit as? Quote.Available)?.let { " · ${it.value.label()}" } ?: ""),
            onClick = { model.submitNaval({}) { id, actor -> MilitaryOrder.RefitFormation(id, actor, formation.id) } },
            modifier = Modifier.fillMaxWidth().testTag("refit"), icon = Glyphs.Construction,
            enabled = refit is Quote.Available && !model.busy,
            disabledReason = (refit as? Quote.Blocked)?.let { if (it.reason == Rejection.INVALID) "Voll versorgt." else rejectionText(it.reason) },
        )
    }
    val canCommand = world.canCommandGround(world.playerId, formation) ||
        (embarkedFleet != null && world.canCommand(world.playerId, embarkedFleet))

    if (canCommand) {
        if (embarkedFleet == null) {
            PremiumPrimaryButton(
                label = "Auf Flotte einschiffen",
                onClick = { showEmbarkSheet = true },
                modifier = Modifier.fillMaxWidth().testTag("embark_formation"),
                icon = Glyphs.Ship,
            )
        } else {
            val canLand = MilitaryRules.startGroundOp(world, world.playerId, formation.id, embarkedFleet.systemId)
            val canDisembark = MilitaryRules.disembarkFormation(world, world.playerId, formation.id)
            if (system.controllerId != formation.factionId) {
                PremiumPrimaryButton(
                    label = "Bodenoperation auf ${system.name} starten",
                    onClick = {
                        model.submitNaval({}) { id, actor ->
                            MilitaryOrder.StartGroundOp(id, actor, formation.id, system.id)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("start_ground_op"),
                    icon = Glyphs.Flag,
                    enabled = canLand == null && !model.busy,
                    disabledReason = canLand?.let(::rejectionText),
                )
            } else {
                PremiumSecondaryButton(
                    label = "Auf ${system.name} ausschiffen",
                    onClick = {
                        model.submitNaval({}) { id, actor ->
                            MilitaryOrder.DisembarkFormation(id, actor, formation.id)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Glyphs.Public,
                    enabled = canDisembark == null && !model.busy,
                    disabledReason = canDisembark?.let(::rejectionText),
                )
            }
        }
    }

    RepublicSectionHeader("Truppenzusammensetzung", "${formation.totalElements} ELEMENTE")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        formation.units.entries.filter { it.value > 0 }.forEach { (unitId, count) ->
            val spec = GroundUnitCatalog.specs[unitId] ?: return@forEach
            val unitArt = catalog.resolveUnit(spec.artwork, variant = "thumbnail")
            RepublicRow(
                title = "${count}× ${spec.name}",
                subtitle = "${spec.role} · ${number((spec.manpower * count).toLong())} Personal · Angriff ${spec.attack} / Vert. ${spec.defense}",
                leading = if (unitArt != null) {
                    {
                        Box(
                            Modifier
                                .size(56.dp, 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Republic.Oled)
                                .border(0.75.dp, Republic.Hairline, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Artwork(unitArt.id, Modifier.fillMaxSize(), variant = unitArt.variant, description = spec.name, contentScale = ContentScale.Crop)
                        }
                    }
                } else null,
                icon = if (unitArt == null) Glyphs.Shield else null,
            )
            RepublicHairline()
        }
    }

    FileLink(system.name, "Standortsystem · ${system.region}", Glyphs.Public, allegianceColor(world.allegiance(system))) {
        open(Detail(DetailKind.SYSTEM, system.id))
    }
    embarkedFleet?.let { fl ->
        FileLink(fl.name, "Trägerverband öffnen", Glyphs.Hub, Republic.Blue) {
            open(Detail(DetailKind.FLEET, fl.id))
        }
    }

    if (showEmbarkSheet) {
        val localFleets = world.fleets.filter {
            it.factionId == formation.factionId && it.systemId == formation.systemId && it.voyage == null
        }
        var chosenFleet by remember { mutableStateOf(localFleets.firstOrNull()?.id) }
        val selectedFleet = chosenFleet
        val check = selectedFleet?.let { MilitaryRules.embarkFormation(world, world.playerId, formation.id, it) }

        PremiumDecisionSheet(
            eyebrow = "TRANSPORT · ${system.name.uppercase()}",
            title = "${formation.name} einschiffen",
            onDismiss = { showEmbarkSheet = false },
            confirmLabel = "Einschiffung bestätigen",
            confirmIcon = Glyphs.Ship,
            confirmEnabled = selectedFleet != null && check == null && !model.busy,
            confirmDisabledReason = if (selectedFleet == null) "Kein stationierter Verband vor Ort." else check?.let(::rejectionText),
            onConfirm = {
                val fid = chosenFleet ?: return@PremiumDecisionSheet
                model.submitNaval({ showEmbarkSheet = false }) { id, actor ->
                    MilitaryOrder.EmbarkFormation(id, actor, formation.id, fid)
                }
            },
        ) {
            Caption("Benötigte Kapazität: ${formation.transportWeight}" + if (formation.needsHeavyLift) " + Schwerlast (LAAT/c / Acclamator)" else "")
            if (localFleets.isEmpty()) {
                Caption("Kein stationierter Verband in ${system.name} verfügbar.", color = Republic.Amber)
            } else {
                localFleets.forEach { fl ->
                    val cap = world.fleetTroopCapacity(fl.id)
                    val heavy = world.fleetHasHeavyLift(fl.id)
                    RepublicRow(
                        title = fl.name,
                        subtitle = "Kapazität $cap" + if (heavy) " · Schwerlast bereit" else " · Ohne Schwerlast",
                        onClick = { chosenFleet = fl.id },
                        trailing = { RadioButton(selected = chosenFleet == fl.id, onClick = { chosenFleet = fl.id }) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// C4: Training Academy (Kamino) & Droid Foundry (Geonosis)
// ---------------------------------------------------------------------------

@Composable
internal fun TrainingFacilityFile(
    world: WorldState,
    facility: Facility,
    model: CampaignViewModel,
    open: (Detail) -> Unit,
) {
    val catalog = currentArtCatalog()
    val system = world.system(facility.systemId)
    val org = world.organizationsById[facility.organizationId]
    val sysArt = catalog.resolvePlanet(system.id)
    val activeJobs = world.trainingOrders.filter { it.facilityId == facility.id && it.status == OrderStatus.ACTIVE }
    val queuedJobs = world.trainingOrders.filter { it.facilityId == facility.id && it.status == OrderStatus.QUEUED }
    val factionFormations = world.groundFormations.filter { it.factionId == org?.factionId }
    var chosenUnit by remember { mutableStateOf<GroundUnitSpec?>(null) }

    if (sysArt != null) {
        HeroArtworkBanner(
            assetId = sysArt.id,
            eyebrow = "${facility.kind.label.uppercase()} · ${system.name.uppercase()}",
            title = facility.name,
            subtitle = "${org?.name.orEmpty()} · ${activeJobs.size}/${facility.slots} Plätze aktiv",
            badge = { StatusBadge("${facility.slots - activeJobs.size} frei", if (activeJobs.size < facility.slots) Republic.Mint else Republic.Amber) },
        )
    } else {
        Eyebrow(facility.kind.label.uppercase(), Republic.Blue)
        Text(facility.name, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
    }

    if (activeJobs.isNotEmpty() || queuedJobs.isNotEmpty()) {
        RepublicSectionHeader("Laufende Ausbildung & Fertigung", "${activeJobs.size} AKTIV · ${queuedJobs.size} WARTESCHLANGE")
        (activeJobs + queuedJobs).forEach { job ->
            val spec = GroundUnitCatalog.specs[job.unitTypeId]
            val target = world.formationsById[job.targetFormationId]
            RepublicRow(
                title = spec?.name ?: job.unitTypeId.value,
                subtitle = "${job.status.label} · Ziel: ${target?.name.orEmpty()} · Fertig ${timestamp(job.readyHour)}",
                icon = Glyphs.Shield,
                tint = if (job.status == OrderStatus.ACTIVE) Republic.Blue else Republic.Muted,
            )
            RepublicHairline()
        }
    }

    val expectedAllegiance = if (facility.kind == FacilityKind.FOUNDRY) Allegiance.SEPARATIST else Allegiance.REPUBLIC
    val catalogUnits = GroundUnitCatalog.specs.values.filter { it.allegiance == expectedAllegiance }
    RepublicSectionHeader(
        title = if (facility.kind == FacilityKind.FOUNDRY) "Droidenfertigung" else "Klonausbildung",
        eyebrow = "${catalogUnits.size} EINHEITENTYPEN",
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        catalogUnits.forEach { spec ->
            val unitArt = catalog.resolveUnit(spec.artwork, variant = "hero")
            val unlocked = GroundUnitCatalog.available(world, facility, spec)
            Surface(
                onClick = { chosenUnit = spec },
                modifier = Modifier.fillMaxWidth().testTag("train_unit_${spec.id.value}"),
                shape = Republic.Corner,
                color = Republic.Base,
                border = BorderStroke(0.75.dp, if (unlocked) Republic.Line else Republic.Hairline),
            ) {
                Row(
                    Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (unitArt != null) {
                        Box(
                            Modifier
                                .size(82.dp, 54.dp)
                                .clip(Republic.SmallCorner)
                                .background(Republic.Oled),
                        ) {
                            Artwork(unitArt.id, Modifier.fillMaxSize(), variant = unitArt.variant, description = spec.name, contentScale = ContentScale.Crop)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(spec.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                        Caption("${spec.role} · ${spec.eraLabel}")
                        Caption("${spec.cost.label()} · ${duration(spec.trainingHours.toLong())}")
                    }
                    StatusBadge(if (unlocked) "Bereit" else spec.eraLabel, if (unlocked) Republic.Mint else Republic.Amber)
                }
            }
        }
    }

    val spec = chosenUnit
    if (spec != null) {
        var targetId by remember(spec.id) { mutableStateOf(factionFormations.firstOrNull()?.id) }
        val quote = targetId?.let { MilitaryRules.trainGroundUnit(world, world.playerId, facility.id, spec.id, it) }
            ?: Quote.Blocked(Rejection.INVALID)
        PremiumDecisionSheet(
            eyebrow = facility.name.uppercase(),
            title = "${spec.name} ausbilden",
            onDismiss = { chosenUnit = null },
            confirmLabel = "Auftrag erteilen",
            confirmIcon = Glyphs.Shield,
            confirmEnabled = quote is Quote.Available && !model.busy,
            confirmDisabledReason = (quote as? Quote.Blocked)?.let { rejectionText(it.reason) },
            onConfirm = {
                val tid = targetId ?: return@PremiumDecisionSheet
                model.submitNaval({ chosenUnit = null }) { id, actor ->
                    MilitaryOrder.TrainGroundUnit(id, actor, facility.id, spec.id, tid)
                }
            },
        ) {
            Caption("${spec.role} · Personal +${spec.manpower} · Dauer ${duration(spec.trainingHours.toLong())}")
            Caption("Kosten: ${spec.cost.label()} · Epoche: ${spec.eraLabel}")
            Eyebrow("ZIELVERBAND", Republic.Muted)
            factionFormations.forEach { f ->
                RepublicRow(
                    title = f.name,
                    subtitle = "${f.tier.label} · ${world.system(f.systemId).name}",
                    onClick = { targetId = f.id },
                    trailing = { RadioButton(selected = targetId == f.id, onClick = { targetId = f.id }) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// C4: Ground Operation & Report File
// ---------------------------------------------------------------------------

@Composable
internal fun GroundOpFile(
    world: WorldState,
    id: EntityId,
    model: CampaignViewModel,
    open: (Detail) -> Unit,
) {
    val active = world.groundOperations.firstOrNull { it.id == id }
    val report = world.groundReports.firstOrNull { it.id == id || it.operationId == id }
    val catalog = currentArtCatalog()

    if (active != null) {
        val sys = world.system(active.systemId)
        val sysArt = catalog.resolvePlanet(sys.id)
        if (sysArt != null) {
            HeroArtworkBanner(
                assetId = sysArt.id,
                eyebrow = "BODENOPERATION · ${active.phase.label.uppercase()}",
                title = "Einsatz auf ${sys.name}",
                subtitle = "Nächste Phase in ${duration(active.nextPhaseHour - world.hour)}",
                eyebrowColor = Republic.Crimson,
                badge = { StatusBadge(active.phase.label, Republic.Crimson) },
            )
        } else {
            Eyebrow("BODENOPERATION · ${active.phase.label.uppercase()}", Republic.Crimson)
            Text("Einsatz auf ${sys.name}", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TacticalDirective.entries.forEach { directive ->
                val selected = active.attackerDirective == directive
                PremiumActionButton(
                    label = directive.label,
                    icon = if (selected) Glyphs.Check else Glyphs.Flag,
                    accent = if (selected) Republic.Mint else Republic.Blue,
                    onClick = {
                        model.submitNaval({}) { cmdId, actor ->
                            MilitaryOrder.GroundDirective(cmdId, actor, active.id, directive)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        RepublicSectionHeader("Operationsverlauf", "${active.roundLog.size} PHASEN")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            active.roundLog.forEachIndexed { idx, line ->
                if (idx > 0) RepublicHairline()
                Text(line, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
            }
        }
        return
    }

    if (report != null) {
        val sys = world.system(report.systemId)
        val victor = report.victorFactionId?.let { vid -> world.factions.firstOrNull { it.id == vid } }
        Eyebrow("BODENBERICHT · ${galacticDate(report.endHour)}", Republic.Crimson)
        Text("Operation ${sys.name}", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        Caption(report.summary)
        CompactMetricStrip(
            listOf(
                Triple("AUSGANG", victor?.name ?: "Offen", victor?.let { allegianceColor(it.allegiance) } ?: Republic.Amber),
                Triple("VERLUSTE", "${report.attackerLosses} / ${report.defenderLosses}", Republic.Red),
                Triple("VERWUNDETE", "${report.attackerWounded}", Republic.Amber),
            ),
        )
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            report.roundLog.forEachIndexed { idx, line ->
                if (idx > 0) RepublicHairline()
                Text(line, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
            }
        }
        FileLink(sys.name, "Systemakte öffnen", Glyphs.Public, allegianceColor(world.allegiance(sys))) {
            open(Detail(DetailKind.SYSTEM, sys.id))
        }
        return
    }

    EmptyStatePanel(Glyphs.Flag, "Operationsakte nicht verfügbar", "Zu dieser Kennung liegt kein aktiver oder abgeschlossener Bodenbericht vor.")
}

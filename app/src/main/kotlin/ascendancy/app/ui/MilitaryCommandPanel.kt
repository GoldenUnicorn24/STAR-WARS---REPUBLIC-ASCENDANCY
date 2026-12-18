package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private sealed interface PendingCommandAction {
    data class BuildStation(val system: StarSystem, val kind: StationKind, val name: String) : PendingCommandAction
    data class RepairStation(val station: OrbitalStation, val credits: Long, val alloy: Long) : PendingCommandAction
    data class OrbitalSupport(val fleet: Fleet, val kind: OrbitalSupportKind) : PendingCommandAction
    data class Quarters(val person: Person, val ship: Ship?, val tier: QuartersTier) : PendingCommandAction
}

/**
 * RepublicOS 7 Military Command section in the Fleet File:
 * Exposes all 10 MilitaryCommandOrder actions with previews, costs, disabled reasons, and confirmation dialogs:
 * DesignateFlagship, SetFleetHierarchy, InitializeCoreClones, RecruitCoreClone, AssignClone,
 * BuildStation, RepairStationShields, RequestOrbitalSupport, AssignQuarters, GrantAward.
 */
@Composable
internal fun MilitaryCommandSection(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val flagship = fleet.flagshipId?.let { id -> ships.singleOrNull { it.id == id } }
    val system = world.system(fleet.systemId)
    val systemStations = world.stations.filter { it.systemId == fleet.systemId }
    val canCmd = world.canCommand(world.playerId, fleet)
    val free = world.rules.unlimitedResources && fleet.factionId == world.account.factionId
    val balance = world.account.balance
    var pending by remember(fleet.id, world.hour) { mutableStateOf<PendingCommandAction?>(null) }

    // Expandable drawers for complex inputs
    var showHierarchy by remember(fleet.id) { mutableStateOf(false) }
    var showRecruit by remember(fleet.id) { mutableStateOf(false) }
    var showStationBuilder by remember(fleet.id) { mutableStateOf(false) }
    var showOrbital by remember(fleet.id) { mutableStateOf(false) }
    var showQuarters by remember(fleet.id) { mutableStateOf(false) }
    var showAwards by remember(fleet.id) { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("military_command_section")) {
        RepublicSectionHeader("Military Command", "${fleet.tier.label.uppercase()} · FÜHRUNG")

        // 1. Flagship & 2. Fleet Hierarchy
        val parentFleet = fleet.parentFleetId?.let { world.fleetsById[it] }
        val childFleets = world.fleets.filter { it.parentFleetId == fleet.id }
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                KeyValueRow("Flaggschiff", flagship?.name ?: "Noch nicht bestimmt")
                KeyValueRow("Verbandsebene", fleet.tier.label)
                KeyValueRow("Übergeordnet", parentFleet?.name ?: "Eigenständig")
                if (childFleets.isNotEmpty()) {
                    KeyValueRow("Unterstellt", childFleets.joinToString(", ") { it.name })
                }
                if (canCmd) {
                    val candidate = ships.firstOrNull { it.combatant && it.id != fleet.flagshipId }
                    PremiumSecondaryButton(
                        label = candidate?.let { "${it.name} als Flaggschiff bestimmen" } ?: "Kein anderes Kampfschiff verfügbar",
                        onClick = {
                            if (candidate != null) model.submit { id, actor ->
                                MilitaryCommandOrder.DesignateFlagship(id, actor, fleet.id, candidate.id)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("designate_flagship"),
                        enabled = !model.busy && candidate != null,
                        disabledReason = if (candidate == null) "Kein weiteres Kampfschiff in diesem Verband." else null,
                    )
                    PremiumSecondaryButton(
                        label = if (showHierarchy) "Flottenhierarchie schließen" else "Flottenhierarchie & Task Force anpassen",
                        onClick = { showHierarchy = !showHierarchy },
                        modifier = Modifier.fillMaxWidth().testTag("toggle_fleet_hierarchy"),
                    )
                    if (showHierarchy) {
                        FleetHierarchyEditor(world, fleet, model) { showHierarchy = false }
                    }
                }
            }
        }

        // 3. Orbital Support (all 4 kinds)
        if (canCmd) {
            RepublicHairline()
            PremiumSecondaryButton(
                label = if (showOrbital) "Orbitale Unterstützung schließen" else "Orbitale Unterstützung anfordern",
                onClick = { showOrbital = !showOrbital },
                modifier = Modifier.fillMaxWidth().testTag("toggle_orbital_support"),
            )
            if (showOrbital) {
                OrbitalSupportBlock(world, fleet, free, balance, model) { kind ->
                    pending = PendingCommandAction.OrbitalSupport(fleet, kind)
                }
            }
        }

        // 3b. Persistent Task Forces (Einsatzverbände)
        val factionTaskForces = world.taskForces.filter { it.factionId == fleet.factionId && it.status != TaskForceStatus.DISSOLVED }
        RepublicHairline()
        Eyebrow("EINSATZVERBÄNDE · TASKFORCES (${factionTaskForces.size})", Republic.Blue)
        if (factionTaskForces.isEmpty()) {
            Caption("Noch kein persistenter Einsatzverband aufgestellt.")
        } else {
            for (tf in factionTaskForces) {
                val cmdName = world.peopleById[tf.commanderId]?.name ?: tf.commanderId.value
                val depName = tf.deputyId?.let { world.peopleById[it]?.name } ?: "–"
                val portName = world.systemsById[tf.homePortSystemId]?.name ?: tf.homePortSystemId.value
                val memberNames = tf.coreMemberIds.mapNotNull { mid ->
                    world.peopleById[mid]?.name ?: world.clones.find { it.id == mid }?.let { "${it.ctNumber} „${it.callsign}“" }
                }
                RepublicPanel(Modifier.fillMaxWidth().testTag("taskforce_card_${tf.id.value}"), color = Republic.Base) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${tf.name}${tf.designation?.let { " ($it)" } ?: ""} · ${tf.status.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Republic.Paper,
                        )
                        Caption("Wappen: ${tf.emblem.label} · ${tf.specialization.label}${tf.motto?.let { " · „$it“" } ?: ""}")
                        KeyValueRow("Heimathafen", portName)
                        KeyValueRow("Führung", "$cmdName · Stv.: $depName")
                        KeyValueRow("Einheiten", "${tf.fleetIds.size} Flotten · ${tf.formationIds.size} Bodenverbände")
                        KeyValueRow("Kernpersonal", memberNames.ifEmpty { listOf("Noch kein Kernpersonal zugeteilt") }.joinToString(", "))
                        if (canCmd) {
                            PremiumSecondaryButton(
                                label = "Einsatzverband auflösen",
                                onClick = {
                                    model.submit { id, actor ->
                                        MilitaryCommandOrder.DissolveTaskForce(id, actor, tf.id)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("dissolve_tf_${tf.id.value}"),
                                enabled = !model.busy,
                            )
                        }
                    }
                }
            }
        }
        if (canCmd && factionTaskForces.none { fleet.id in it.fleetIds }) {
            PremiumSecondaryButton(
                label = "Neuen Einsatzverband mit ${fleet.name} aufstellen",
                onClick = {
                    model.submit { id, actor ->
                        MilitaryCommandOrder.CreateTaskForce(
                            id = id,
                            actor = actor,
                            name = "Einsatzverband ${system.name}",
                            designation = "TF-${factionTaskForces.size + 1}",
                            homePortSystemId = system.id,
                            commanderId = world.playerId,
                            specialization = TaskForceSpecialization.ASSAULT,
                            motto = "Bereit für die Republik",
                            emblem = TaskForceEmblem.REPUBLIC_CREST,
                            fleetIds = listOf(fleet.id),
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("create_taskforce"),
                enabled = !model.busy && system.controllerId == fleet.factionId,
                disabledReason = if (system.controllerId != fleet.factionId) "Heimathafen muss unter eigener Kontrolle stehen." else null,
            )
        }

        // 4. Orbital Stations & Planetary Shields (BuildStation + RepairStationShields)
        RepublicHairline()
        Eyebrow("RAUMSTATIONEN & SCHILDE · ${system.name.uppercase()} (${systemStations.size}/3)", Republic.Blue)
        if (systemStations.isEmpty()) {
            Caption("Keine Raumstation im System ${system.name}.")
        } else {
            for (st in systemStations) {
                val missing = (100 - st.hull) + (100 - st.shieldGenerator)
                val repairCredits = if (free) 0L else missing * 30L
                val repairAlloy = if (free) 0L else (missing + 3L) / 4L
                val repairCost = Resources(repairCredits, repairAlloy, 0)
                val canRepair = canCmd && st.factionId == world.player.factionId && system.controllerId == world.player.factionId && missing > 0 && (free || balance.covers(repairCost))
                val repairReason = when {
                    missing <= 0 -> "Hülle und Schilde bei 100 %."
                    system.controllerId != world.player.factionId -> "System nicht unter eigener Kontrolle."
                    !free && !balance.covers(repairCost) -> "Benötigt ${number(repairCredits)} Cr, $repairAlloy Legierung."
                    else -> null
                }
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (st.underConstruction) "${st.name} · IM BAU (noch ${st.constructionRemainingHours} h · ${st.hull} %)" else "${st.name} · Hülle ${st.hull} % · Schild ${st.shieldGenerator} %${if (st.shieldActive) " · Schild aktiv" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Republic.Paper,
                        )
                        if (canCmd && st.factionId == world.player.factionId) {
                            PremiumSecondaryButton(
                                label = if (missing > 0) "Station & Schilde instand setzen (${number(repairCredits)} Cr · $repairAlloy Leg.)" else "Station einsatzbereit (100 %)",
                                onClick = { pending = PendingCommandAction.RepairStation(st, repairCredits, repairAlloy) },
                                modifier = Modifier.fillMaxWidth().testTag("repair_station_${st.id.value}"),
                                enabled = !model.busy && canRepair,
                                disabledReason = repairReason,
                            )
                        }
                    }
                }
            }
        }
        if (canCmd) {
            PremiumSecondaryButton(
                label = if (showStationBuilder) "Stationsbau schließen" else "Raumstation / Schildgenerator errichten",
                onClick = { showStationBuilder = !showStationBuilder },
                modifier = Modifier.fillMaxWidth().testTag("toggle_build_station"),
            )
            if (showStationBuilder) {
                StationBuilderBlock(world, system, systemStations.size, free, balance, model) { kind, name ->
                    pending = PendingCommandAction.BuildStation(system, kind, name)
                }
            }
        }

        // 5. Core Clones (InitializeCoreClones, RecruitCoreClone, AssignClone)
        val myClones = world.clones.filter { it.factionId == fleet.factionId }
        val activeClones = myClones.filter { it.status != CloneStatus.KIA }
        RepublicHairline()
        Eyebrow("KERNKLONE (${activeClones.size}/${MilitaryCommandCatalog.MAX_CORE_CLONES})", Republic.Blue)
        if (myClones.isEmpty() && canCmd) {
            PremiumSecondaryButton(
                label = "Kernkader (8 Klone mit CT-Nummern) zuteilen",
                onClick = {
                    model.submit { id, actor ->
                        MilitaryCommandOrder.InitializeCoreClones(id, actor, null, flagship?.id ?: ships.firstOrNull { it.combatant }?.id)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("init_core_clones"),
                enabled = !model.busy,
            )
        } else {
            val systemFormations = world.groundFormations.filter { it.factionId == fleet.factionId }
            var assignCloneId by remember(fleet.id) { mutableStateOf<EntityId?>(null) }
            for (clone in myClones.take(12)) {
                val shipName = clone.shipId?.let { id -> world.ships.find { it.id == id }?.name }
                val formName = clone.formationId?.let { world.formationsById[it]?.name }
                val assigned = listOfNotNull(shipName, formName).joinToString(" · ").ifBlank { "Frei verfügbar" }
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${clone.ctNumber} „${clone.callsign}“ · ${clone.role.label} · ${clone.status.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Republic.Paper,
                        )
                        Caption("Zuteilung: $assigned · Moral ${clone.morale} % · Auszeichnungen: ${clone.awards.size}")
                        if (canCmd && clone.status != CloneStatus.KIA) {
                            PremiumSecondaryButton(
                                label = if (assignCloneId == clone.id) "Zuteilung schließen" else "Zuteilung ändern",
                                onClick = { assignCloneId = if (assignCloneId == clone.id) null else clone.id },
                                modifier = Modifier.fillMaxWidth().testTag("assign_clone_${clone.id.value}"),
                                enabled = !model.busy,
                            )
                            if (assignCloneId == clone.id) {
                                CloneAssignEditor(clone, ships, systemFormations, model) { assignCloneId = null }
                            }
                        }
                    }
                }
            }
            if (canCmd) {
                val atCap = activeClones.size >= MilitaryCommandCatalog.MAX_CORE_CLONES
                PremiumSecondaryButton(
                    label = if (showRecruit) "Rekrutierung schließen" else "Neuen Kernklon rekrutieren (350 Cr)",
                    onClick = { showRecruit = !showRecruit },
                    modifier = Modifier.fillMaxWidth().testTag("toggle_recruit_clone"),
                    enabled = !model.busy && !atCap,
                    disabledReason = if (atCap) "Kernkader voll (${MilitaryCommandCatalog.MAX_CORE_CLONES}/${MilitaryCommandCatalog.MAX_CORE_CLONES})." else null,
                )
                if (showRecruit && !atCap) {
                    RecruitCloneEditor(world, ships, flagship, free, balance, model) { showRecruit = false }
                }
            }
        }

        // 6. Quarters (visible display + AssignQuarters)
        val factionPeople = world.people.filter { it.factionId == fleet.factionId }
        val relevantQuarters = world.quarters.filter { q -> q.personId == world.playerId || q.shipId in ships.map { it.id } || q.systemId == fleet.systemId }
        RepublicHairline()
        Eyebrow("QUARTIERE (${relevantQuarters.size})", Republic.Blue)
        if (relevantQuarters.isEmpty()) {
            Caption("Noch keine Quartiere im Verband oder System zugewiesen.")
        } else {
            for (q in relevantQuarters) {
                val pName = world.peopleById[q.personId]?.name ?: q.personId.value
                val sName = q.shipId?.let { id -> world.ships.find { it.id == id }?.name } ?: world.systemsById[q.systemId]?.name.orEmpty()
                Text(
                    text = "$pName · ${q.tier.label} (Komfort ${q.comfort} %) · $sName",
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Paper,
                )
            }
        }
        if (canCmd) {
            PremiumSecondaryButton(
                label = if (showQuarters) "Quartiervergabe schließen" else "Quartier zuweisen",
                onClick = { showQuarters = !showQuarters },
                modifier = Modifier.fillMaxWidth().testTag("toggle_assign_quarters"),
            )
            if (showQuarters) {
                QuartersEditor(world, fleet, ships, factionPeople, free, balance, model) { person, ship, tier ->
                    pending = PendingCommandAction.Quarters(person, ship, tier)
                }
            }
        }

        // 7. Military Awards (visible display + GrantAward)
        RepublicHairline()
        Eyebrow("AUSZEICHNUNGEN (${world.awards.size})", Republic.Blue)
        if (world.awards.isEmpty()) {
            Caption("Noch keine Auszeichnungen verliehen.")
        } else {
            for (award in world.awards.takeLast(6).asReversed()) {
                Text(
                    text = "${award.recipientName} — ${award.kind.label} („${award.citation}“)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Paper,
                )
            }
        }
        if (canCmd) {
            PremiumSecondaryButton(
                label = if (showAwards) "Verleihung schließen" else "Auszeichnung verleihen",
                onClick = { showAwards = !showAwards },
                modifier = Modifier.fillMaxWidth().testTag("toggle_grant_award"),
            )
            if (showAwards) {
                GrantAwardEditor(myClones, factionPeople, model) { showAwards = false }
            }
        }
    }

    MilitaryCommandConfirmDialog(pending, model) { pending = null }
}

@Composable
private fun FleetHierarchyEditor(world: WorldState, fleet: Fleet, model: CampaignViewModel, onDone: () -> Unit) {
    var selectedTier by remember(fleet.id) { mutableStateOf(fleet.tier) }
    var selectedParentId by remember(fleet.id) { mutableStateOf(fleet.parentFleetId) }
    val validParents = world.fleets.filter { candidate ->
        if (candidate.id == fleet.id || candidate.factionId != fleet.factionId) return@filter false
        var cur: EntityId? = candidate.parentFleetId
        while (cur != null) {
            if (cur == fleet.id) return@filter false
            cur = world.fleetsById[cur]?.parentFleetId
        }
        true
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("fleet_hierarchy_editor")) {
        Caption("Verbandsebene wählen:")
        ChoiceLine(
            options = FormationTier.entries.map { it to it.label },
            selected = selectedTier,
            onSelect = { selectedTier = it },
        )
        Caption("Übergeordneter Verband:")
        val parentOptions = listOf(null to "Eigenständig") + validParents.map { it.id to it.name }
        ChoiceLine(
            options = parentOptions,
            selected = selectedParentId,
            onSelect = { selectedParentId = it },
        )
        PremiumPrimaryButton(
            label = "Hierarchie speichern",
            onClick = {
                model.submit { id, actor ->
                    MilitaryCommandOrder.SetFleetHierarchy(id, actor, fleet.id, selectedTier, selectedParentId)
                }
                onDone()
            },
            modifier = Modifier.fillMaxWidth().testTag("confirm_fleet_hierarchy"),
            enabled = !model.busy && (selectedTier != fleet.tier || selectedParentId != fleet.parentFleetId),
            disabledReason = if (selectedTier == fleet.tier && selectedParentId == fleet.parentFleetId) "Keine Änderung gewählt." else null,
        )
    }
}

@Composable
private fun OrbitalSupportBlock(
    world: WorldState,
    fleet: Fleet,
    free: Boolean,
    balance: Resources,
    model: CampaignViewModel,
    onRequest: (OrbitalSupportKind) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("orbital_support_block")) {
        val inTransit = fleet.voyage != null
        val inBattle = world.inBattle(fleet)
        for (kind in OrbitalSupportKind.entries) {
            val readyShips = world.warships(fleet.id).count { it.systems.weapons >= 30 && it.systems.ammo >= kind.ammoCostPct }
            val cost = if (free) Resources(0, 0, 0) else Resources(kind.credits, 0, 0)
            val reason = when {
                inTransit -> "Verband befindet sich im Hyperraumtransit."
                inBattle -> "Während eines Raumgefechts nicht verfügbar."
                readyShips == 0 -> "Kein Kampfschiff mit Waffen ≥ 30 % und Munition ≥ ${kind.ammoCostPct} %."
                !free && !balance.covers(cost) -> "Benötigt ${number(kind.credits)} Cr."
                else -> null
            }
            PremiumSecondaryButton(
                label = "${kind.label} (${kind.ammoCostPct} % Mun. · ${if (free) "0" else number(kind.credits)} Cr)",
                onClick = { onRequest(kind) },
                modifier = Modifier.fillMaxWidth().testTag("orbital_support_${kind.name}"),
                enabled = !model.busy && reason == null,
                disabledReason = reason,
            )
        }
    }
}

@Composable
private fun StationBuilderBlock(
    world: WorldState,
    system: StarSystem,
    existingCount: Int,
    free: Boolean,
    balance: Resources,
    model: CampaignViewModel,
    onBuild: (StationKind, String) -> Unit,
) {
    var selectedKind by remember { mutableStateOf(StationKind.DEFENSE_PLATFORM) }
    var customName by remember { mutableStateOf("") }
    val cost = if (free) Resources(0, 0, 0) else Resources(selectedKind.credits, selectedKind.alloy, 0)
    val reason = when {
        system.controllerId != world.player.factionId -> "System ${system.name} steht nicht unter eigener Kontrolle."
        existingCount >= 3 -> "Maximal 3 Raumstationen pro System erreicht."
        !free && !balance.covers(cost) -> "Benötigt ${number(selectedKind.credits)} Cr und ${selectedKind.alloy} Legierung."
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("station_builder_block")) {
        ChoiceLine(
            options = StationKind.entries.map { it to it.label },
            selected = selectedKind,
            onSelect = { selectedKind = it },
        )
        Caption("Verteidigung: +${selectedKind.defenseRating}${if (selectedKind.hasPlanetaryShield) " · Planetarer Schild" else ""} · Kosten: ${if (free) "0" else number(selectedKind.credits)} Cr, ${if (free) 0 else selectedKind.alloy} Legierung")
        PremiumTextField(customName, { customName = it.take(40) }, "Stationsname (optional)")
        PremiumPrimaryButton(
            label = "${selectedKind.label} errichten",
            onClick = { onBuild(selectedKind, customName.trim()) },
            modifier = Modifier.fillMaxWidth().testTag("confirm_build_station"),
            enabled = !model.busy && reason == null,
            disabledReason = reason,
        )
    }
}

@Composable
private fun CloneAssignEditor(
    clone: CloneTrooper,
    ships: List<Ship>,
    formations: List<GroundFormation>,
    model: CampaignViewModel,
    onDone: () -> Unit,
) {
    var shipId by remember(clone.id) { mutableStateOf(clone.shipId) }
    var formId by remember(clone.id) { mutableStateOf(clone.formationId) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("clone_assign_editor")) {
        Caption("Schiff im Verband:")
        ChoiceLine(
            options = listOf(null to "Kein Schiff") + ships.take(6).map { it.id to it.name },
            selected = shipId,
            onSelect = { shipId = it },
        )
        if (formations.isNotEmpty()) {
            Caption("Bodeneinheit:")
            ChoiceLine(
                options = listOf(null to "Keine Bodeneinheit") + formations.take(6).map { it.id to it.name },
                selected = formId,
                onSelect = { formId = it },
            )
        }
        PremiumPrimaryButton(
            label = "Klon zuteilen",
            onClick = {
                model.submit { id, actor ->
                    MilitaryCommandOrder.AssignClone(id, actor, clone.id, formId, shipId)
                }
                onDone()
            },
            modifier = Modifier.fillMaxWidth().testTag("confirm_assign_clone"),
            enabled = !model.busy,
        )
    }
}

@Composable
private fun RecruitCloneEditor(
    world: WorldState,
    ships: List<Ship>,
    flagship: Ship?,
    free: Boolean,
    balance: Resources,
    model: CampaignViewModel,
    onDone: () -> Unit,
) {
    val nextNum = 5000 + world.clones.size * 17
    var ctNumber by remember { mutableStateOf("CT-$nextNum") }
    var callsign by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(CloneRole.ARC) }
    val ctValid = Regex("^(CT|CC|ARC)-[0-9]{3,5}$").matches(ctNumber.trim().uppercase())
    val callsignValid = callsign.trim().length in 2..24
    val duplicate = world.clones.any { it.ctNumber.equals(ctNumber.trim(), true) || it.callsign.equals(callsign.trim(), true) }
    val cost = Resources(350, 0, 0)
    val reason = when {
        !ctValid -> "CT-Nummer im Format CT-1234, CC-1234 oder ARC-1234 angeben."
        !callsignValid -> "Rufname benötigt 2–24 Zeichen."
        duplicate -> "CT-Nummer oder Rufname bereits vergeben."
        !free && !balance.covers(cost) -> "Benötigt 350 Credits."
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("recruit_clone_editor")) {
        PremiumTextField(ctNumber, { ctNumber = it.take(12) }, "CT-Nummer (z. B. CT-5555)")
        PremiumTextField(callsign, { callsign = it.take(24) }, "Rufname (z. B. Fives)")
        ChoiceLine(
            options = CloneRole.entries.map { it to it.label },
            selected = role,
            onSelect = { role = it },
        )
        PremiumPrimaryButton(
            label = "Kernklon aufnehmen (${if (free) "0" else "350"} Cr)",
            onClick = {
                model.submit { id, actor ->
                    MilitaryCommandOrder.RecruitCoreClone(
                        id, actor, ctNumber.trim().uppercase(), callsign.trim(), role,
                        formationId = null, shipId = flagship?.id ?: ships.firstOrNull { it.combatant }?.id,
                    )
                }
                onDone()
            },
            modifier = Modifier.fillMaxWidth().testTag("confirm_recruit_clone"),
            enabled = !model.busy && reason == null,
            disabledReason = reason,
        )
    }
}

@Composable
private fun QuartersEditor(
    world: WorldState,
    fleet: Fleet,
    ships: List<Ship>,
    factionPeople: List<Person>,
    free: Boolean,
    balance: Resources,
    model: CampaignViewModel,
    onAssign: (Person, Ship?, QuartersTier) -> Unit,
) {
    val candidates = (listOfNotNull(world.peopleById[world.playerId]) + factionPeople.filter { it.id != world.playerId }).take(6)
    var selectedPerson by remember(fleet.id) { mutableStateOf(candidates.firstOrNull()) }
    var selectedShip by remember(fleet.id) { mutableStateOf<Ship?>(ships.firstOrNull { it.id == fleet.flagshipId } ?: ships.firstOrNull()) }
    var selectedTier by remember(fleet.id) { mutableStateOf(QuartersTier.OFFICER_CABIN) }
    val cost = if (free) Resources(0, 0, 0) else Resources(selectedTier.costCredits, 0, 0)
    val reason = when {
        selectedPerson == null -> "Keine Person verfügbar."
        !free && !balance.covers(cost) -> "Benötigt ${number(selectedTier.costCredits)} Credits."
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("quarters_editor")) {
        Caption("Person:")
        ChoiceLine(
            options = candidates.map { it to it.name },
            selected = selectedPerson,
            onSelect = { selectedPerson = it },
        )
        Caption("Schiff / Standort:")
        ChoiceLine(
            options = listOf(null to "Systemquartier (${world.system(fleet.systemId).name})") + ships.take(5).map { it to it.name },
            selected = selectedShip,
            onSelect = { selectedShip = it },
        )
        Caption("Quartierstufe:")
        ChoiceLine(
            options = QuartersTier.entries.map { it to "${it.label} (${it.comfort} %)" },
            selected = selectedTier,
            onSelect = { selectedTier = it },
        )
        PremiumPrimaryButton(
            label = "Quartier zuweisen (${if (free) "0" else number(selectedTier.costCredits)} Cr)",
            onClick = { selectedPerson?.let { onAssign(it, selectedShip, selectedTier) } },
            modifier = Modifier.fillMaxWidth().testTag("confirm_assign_quarters"),
            enabled = !model.busy && reason == null,
            disabledReason = reason,
        )
    }
}

@Composable
private fun GrantAwardEditor(
    clones: List<CloneTrooper>,
    factionPeople: List<Person>,
    model: CampaignViewModel,
    onDone: () -> Unit,
) {
    val recipients = clones.take(6).map { it.id to "${it.ctNumber} „${it.callsign}“" } +
        factionPeople.take(6).map { it.id to it.name }
    var recipientId by remember(recipients) { mutableStateOf(recipients.firstOrNull()?.first) }
    var kind by remember { mutableStateOf(AwardKind.REPUBLIC_VALOR_CROSS) }
    var citation by remember { mutableStateOf("Tapferkeit im Einsatz für die Republik") }
    val reason = when {
        recipientId == null -> "Kein Empfänger verfügbar."
        citation.trim().length !in 3..160 -> "Begründung benötigt 3–160 Zeichen."
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("grant_award_editor")) {
        Caption("Empfänger:")
        ChoiceLine(
            options = recipients,
            selected = recipientId,
            onSelect = { recipientId = it },
        )
        Caption("Auszeichnung:")
        ChoiceLine(
            options = AwardKind.entries.map { it to "${it.label} (+${it.moraleBonus} Moral)" },
            selected = kind,
            onSelect = { kind = it },
        )
        PremiumTextField(citation, { citation = it.take(160) }, "Begründung (3–160 Zeichen)")
        PremiumPrimaryButton(
            label = "Auszeichnung verleihen",
            onClick = {
                recipientId?.let { rec ->
                    model.submit { id, actor ->
                        MilitaryCommandOrder.GrantAward(id, actor, rec, kind, citation.trim())
                    }
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("confirm_grant_award"),
            enabled = !model.busy && reason == null,
            disabledReason = reason,
        )
    }
}

@Composable
private fun MilitaryCommandConfirmDialog(
    pending: PendingCommandAction?,
    model: CampaignViewModel,
    onDismiss: () -> Unit,
) {
    if (pending == null) return
    val (title, body, confirmLabel, onConfirm) = when (pending) {
        is PendingCommandAction.BuildStation -> Quad(
            "Raumstation errichten",
            "${pending.kind.label} im System ${pending.system.name} bauen? Verteidigung +${pending.kind.defenseRating}${if (pending.kind.hasPlanetaryShield) ", inkl. planetarer Schild" else ""}. Kosten: ${number(pending.kind.credits)} Cr, ${pending.kind.alloy} Legierung.",
            "Errichten",
            {
                model.submit { id, actor ->
                    MilitaryCommandOrder.BuildStation(id, actor, pending.system.id, pending.kind, pending.name.takeIf { it.length >= 2 })
                }
            },
        )
        is PendingCommandAction.RepairStation -> Quad(
            "Station & Schilde instand setzen",
            "${pending.station.name} auf 100 % Hülle und 100 % Schildgenerator instand setzen? Kosten: ${number(pending.credits)} Cr, ${pending.alloy} Legierung.",
            "Instand setzen",
            {
                model.submit { id, actor ->
                    MilitaryCommandOrder.RepairStationShields(id, actor, pending.station.id)
                }
            },
        )
        is PendingCommandAction.OrbitalSupport -> Quad(
            "Orbitale Unterstützung bestätigen",
            "${pending.kind.label} durch ${pending.fleet.name} ausführen? Verbrauch: ${pending.kind.ammoCostPct} % Munition und ${number(pending.kind.credits)} Cr.",
            "Ausführen",
            {
                model.submit { id, actor ->
                    MilitaryCommandOrder.RequestOrbitalSupport(id, actor, pending.fleet.id, pending.fleet.systemId, pending.kind)
                }
            },
        )
        is PendingCommandAction.Quarters -> Quad(
            "Quartier zuweisen",
            "${pending.person.name} erhält ${pending.tier.label} (Komfort ${pending.tier.comfort} %)${pending.ship?.let { " auf ${it.name}" } ?: ""}. Kosten: ${number(pending.tier.costCredits)} Cr.",
            "Zuweisen",
            {
                model.submit { id, actor ->
                    MilitaryCommandOrder.AssignQuarters(id, actor, pending.person.id, pending.ship?.id, pending.tier)
                }
            },
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }, modifier = Modifier.testTag("military_confirm_ok")) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        },
    )
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
internal fun <T> ChoiceLine(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val selectedLabel = options.firstOrNull { it.first == selected }?.second ?: options.firstOrNull()?.second.orEmpty()
    FilterLine(
        labels = options.map { it.second },
        selected = selectedLabel,
        choose = { label -> options.firstOrNull { it.second == label }?.let { onSelect(it.first) } },
    )
}

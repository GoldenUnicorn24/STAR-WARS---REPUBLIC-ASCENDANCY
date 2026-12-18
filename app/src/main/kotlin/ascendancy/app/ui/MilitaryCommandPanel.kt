package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** RepublicOS 7 Military Command section: flagship, hierarchy, core clones (CT-numbers), stations/shields, orbital support, quarters & awards. */
@Composable
internal fun MilitaryCommandSection(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val flagship = fleet.flagshipId?.let { id -> ships.singleOrNull { it.id == id } }
    val systemStations = world.stations.filter { it.systemId == fleet.systemId }
    val canCmd = world.canCommand(world.playerId, fleet)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("military_command_section")) {
        RepublicSectionHeader("Military Command", "${fleet.tier.label.uppercase()} · FÜHRUNG")
        Caption("Flaggschiff: ${flagship?.name ?: "Noch nicht bestimmt"}")
        if (canCmd) {
            val candidate = ships.firstOrNull { it.combatant && it.id != fleet.flagshipId }
            if (candidate != null) {
                PremiumSecondaryButton(
                    label = "${candidate.name} als Flaggschiff bestimmen",
                    onClick = {
                        model.submit { id, actor ->
                            MilitaryCommandOrder.DesignateFlagship(id, actor, fleet.id, candidate.id)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("designate_flagship"),
                    enabled = !model.busy,
                )
            }
            if (fleet.voyage == null && !world.inBattle(fleet) && world.warships(fleet.id).any { it.systems.weapons >= 30 && it.systems.ammo >= 15 }) {
                PremiumSecondaryButton(
                    label = "Orbitale Unterstützung · Präzisionsbeschuss (350 Cr)",
                    onClick = {
                        model.submit { id, actor ->
                            MilitaryCommandOrder.RequestOrbitalSupport(id, actor, fleet.id, fleet.systemId, OrbitalSupportKind.PRECISION_STRIKE)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("orbital_support_strike"),
                    enabled = !model.busy,
                )
            }
        }

        if (systemStations.isNotEmpty()) {
            RepublicHairline()
            Eyebrow("RAUMSTATIONEN & SCHILDE (${systemStations.size})", Republic.Blue)
            for (st in systemStations) {
                Text(
                    text = "${st.name} · Hülle ${st.hull} % · Schild ${st.shieldGenerator} %${if (st.shieldActive) " (Aktiv)" else ""}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Republic.Paper,
                )
            }
        }

        val myClones = world.clones.filter { it.factionId == fleet.factionId }
        RepublicHairline()
        Eyebrow("KERNKLONE (${myClones.size}/${MilitaryCommandCatalog.MAX_CORE_CLONES})", Republic.Blue)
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
            for (clone in myClones.take(6)) {
                Caption("${clone.ctNumber} „${clone.callsign}“ · ${clone.role.label} · Moral ${clone.morale} % · ${clone.status.label}")
            }
        }

        val playerAwards = world.awards.takeLast(3)
        if (playerAwards.isNotEmpty()) {
            RepublicHairline()
            Eyebrow("AUSZEICHNUNGEN (${world.awards.size})", Republic.Amber)
            for (award in playerAwards) {
                Caption("${award.recipientName} · ${award.kind.label} — ${award.citation}")
            }
        }
    }
}

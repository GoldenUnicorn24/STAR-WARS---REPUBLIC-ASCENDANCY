package ascendancy.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Modular RepublicOS 4.0 V0.3 military readiness components.
 * Prepared for Codex V0.3 (tactical systems, echelons, combat readiness) WITHOUT displaying
 * fake simulated numbers before the simulation engine computes them.
 */
data class PlannedSubsystemSlot(
    val name: String,
    val icon: ImageVector,
    val scope: String,
)

@Composable
fun ShipSystemsReadinessPanel(
    shipClassName: String,
    hullCondition: Int,
    modifier: Modifier = Modifier,
) {
    val slots = listOf(
        PlannedSubsystemSlot("Schilde", Glyphs.Shield, "Deflektor- & Sektorbelastung"),
        PlannedSubsystemSlot("Bewaffnung", Glyphs.Crosshair, "Turbolaser- & Torpedobatterien"),
        PlannedSubsystemSlot("Hangar", Glyphs.Hub, "Staffelplätze & Landungsboote"),
        PlannedSubsystemSlot("Besatzung", Glyphs.Badge, "Offiziere, Klonkontingent & Moral"),
    )
    RepublicPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Eyebrow("MODULARE SCHIFFSSYSTEME", Republic.Blue)
                Text(
                    "Architektur · $shipClassName",
                    style = MaterialTheme.typography.titleMedium,
                    color = Republic.Paper,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusBadge("V0.3 BEREIT", Republic.Subtle)
        }
        Caption("Aktuell wird der Rumpfzustand ($hullCondition %) simuliert. Die folgenden Subsystem-Module sind für den Ausbau in V0.3 vorbereitet und zeigen bewusst noch keine simulierten Einzelwerte.")
        slots.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { slot ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Republic.SmallCorner)
                            .background(Republic.Oled.copy(alpha = 0.62f))
                            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Republic.Raised),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(slot.icon, null, Modifier.size(15.dp), tint = Republic.Muted)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(slot.name, style = MaterialTheme.typography.labelLarge, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(slot.scope, style = MaterialTheme.typography.bodySmall, color = Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Displays an authentic Republic Navy echelon tier badge derived strictly from actual fleet ship count.
 */
@Composable
fun FormationTierBadge(
    shipCount: Int,
    accent: Color = Republic.Blue,
    modifier: Modifier = Modifier,
) {
    val tierLabel = when {
        shipCount >= 8 -> "SEKTORFLOTTE"
        shipCount >= 4 -> "KAMPFVERBAND"
        shipCount >= 2 -> "FLOTTILLE"
        shipCount == 1 -> "EINZELSCHIFF"
        else -> "RESERVE"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(0.75.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(Glyphs.Hub, null, Modifier.size(12.dp), tint = accent)
        Text(
            text = tierLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = accent,
            maxLines = 1,
            softWrap = false,
        )
    }
}

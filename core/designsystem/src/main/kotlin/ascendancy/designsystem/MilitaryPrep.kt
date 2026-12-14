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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun ShipSystemsReadinessPanel(
    shipClassName: String,
    values: List<Pair<String, Int?>>,
    modifier: Modifier = Modifier,
) {
    RepublicPanel(modifier = modifier.fillMaxWidth()) {
        Eyebrow("MODULARE SCHIFFSSYSTEME", Republic.Blue)
        Text(shipClassName, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
        for ((label, value) in values) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
                Text(value?.let { "$it %" } ?: "Entfällt", color = Republic.Paper)
            }
            if (value != null) RepublicProgressBar(value / 100f, color = if (value < 70) Republic.Amber else Republic.Blue)
        }
    }
}

@Composable
fun FormationTierBadge(
    tierLabel: String,
    accent: Color = Republic.Blue,
    modifier: Modifier = Modifier,
) {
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

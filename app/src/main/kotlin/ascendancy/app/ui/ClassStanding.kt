package ascendancy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import ascendancy.designsystem.*
import ascendancy.model.*

/** What a class is good at, seen beside the ten others that sail in this war. Every word comes from the same figures the battle uses. */
@Composable
internal fun ClassStanding(world: WorldState, hullId: EntityId, modifier: Modifier = Modifier) {
    val own = NavalCatalog.profiles[hullId] ?: return; val all = NavalCatalog.profiles.values
    fun step(value: (ClassProfile) -> Int): Int { val mine = value(own); val top = all.maxOf(value).coerceAtLeast(1); return if (mine <= 0) 0 else (1 + 4 * mine / top).coerceIn(1, 5) }
    val traits = listOf(
        Triple("Feuerkraft", step { it.strength }, listOf("keine", "gering", "mäßig", "gut", "stark", "überragend")),
        Triple("Schilde", step { it.shields }, listOf("keine", "dünn", "mäßig", "gut", "stark", "überragend")),
        Triple("Sensoren", step { it.sensors }, listOf("keine", "kurz", "mäßig", "gut", "weit", "sehr weit")),
        Triple("Jäger", step { it.hangar }, listOf("keine", "wenige", "einige", "viele", "sehr viele", "ein Schwarm")),
        Triple("Laderaum", step { it.cargo }, listOf("keiner", "klein", "mäßig", "groß", "sehr groß", "riesig")),
        Triple("Sparsamkeit", (6 - step { it.supplyPerLeg }).coerceIn(1, 5), listOf("", "hungrig", "durstig", "mäßig", "genügsam", "sehr genügsam")))
    Column(modifier.fillMaxWidth().testTag("class_standing"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        OsSection("Die Klasse im Vergleich", note = "${all.size} Klassen")
        traits.forEach { (label, step, words) -> Word(label, words[step], step) }
        // The nearest ship of the other side, so that a figure becomes something one may meet.
        all.filter { it.allegiance != own.allegiance }.minWithOrNull(compareBy({ kotlin.math.abs(it.strength - own.strength) }, { it.hull.name }))?.let { other ->
            val gap = own.strength - other.strength
            Text("Auf der anderen Seite steht ihr am nächsten die ${other.hull.name}-Klasse. " + when { gap >= 8 -> "In der Feuerkraft ist sie schwächer."; gap <= -8 -> "In der Feuerkraft ist sie stärker."; else -> "In der Feuerkraft sind beide etwa gleich." } +
                " Ein Neubau kostet ${number(own.hull.cost.credits)} gegen ${number(other.hull.cost.credits)} Credits.", style = Os.body, color = Os.quiet)
        }
        val count = world.ships.count { it.hullId == hullId }; Caption(if (count == 1) "Zurzeit ist eines dieser Schiffe im Dienst." else "Zurzeit sind $count dieser Schiffe im Dienst.")
    }
}

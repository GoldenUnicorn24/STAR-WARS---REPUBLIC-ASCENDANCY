package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.AssetId

private class IntroPage(val art: AssetId, val eyebrow: String, val title: String, val text: String, val points: List<Pair<String, String>>)

private val introPages = listOf(
    IntroPage(ArtCatalog.Opening, "WILLKOMMEN", "Dein Leben in der Galaxis",
        "Du spielst eine Person in einer Welt, die auch ohne dich weiterläuft.", listOf(
            "Dein Einstieg" to "Eine eigene Geschichte oder eine vorbereitete Karriere.",
            "Deine Entscheidung" to "Aufstieg, Freundschaft und Beziehung sind freiwillig.")),
    IntroPage(AssetId("ship.venator"), "DEIN KOMMANDO", "Flotten und Truppen führen",
        "Wer ein Kommando hat, baut Schiffe, bildet Truppen aus und schickt Verbände in den Einsatz.", listOf(
            "Für den Anfang empfohlen" to "Jedi-General oder Flottenkapitän mit den Aufbau-Regeln. Gut für alle, die HEGA kennen.",
            "Andere Leben" to "Bürger und einfache Soldaten haben eigene Aufgaben, aber keine Befehlsgewalt.")),
    IntroPage(AssetId("system.kuat"), "RESSOURCEN", "Bauen und ausbilden",
        "Credits, Legierung und Treibstoff liegen auf dem Dienstkonto. Jeden Tag kommt eine Zuteilung dazu.", listOf(
            "Produktion" to "Werften bauen Schiffe und Staffeln, Anlagen bilden Truppen aus. Beides braucht Zeit.",
            "Dienstgeld" to "gehört deinem Kommando, nicht dir privat.")),
    IntroPage(AssetId("system.umbara"), "ZEIT UND EINSÄTZE", "Vom Befehl zur Schlacht",
        "Die Zeit steht, bis du sie laufen lässt. Du kannst direkt bis zur Ankunft oder Fertigstellung springen.", listOf(
            "Gefecht" to "Bist du an Bord, führst du deine Schiffe selbst.",
            "Danach" to "Bericht lesen, reparieren, verstärken, nächster Auftrag.")),
    IntroPage(AssetId("org.republic"), "DEIN REPUBLICOS", "Fünf Bereiche",
        "Unten wechselst du zwischen ihnen. Oben rechts stehen Uhr und Suche.", listOf(
            "Heute" to "was als Nächstes ansteht", "Person" to "deine Laufbahn", "Galaxis" to "Orte und Reisen",
            "Dienst oder Kommando" to "was du anordnen darfst", "Kontakte" to "Menschen und Nachrichten")),
)

/**
 * The short introduction. It only explains: no campaign, no resource and no setting besides its own progress is touched.
 * [page] and [onPage] belong to the caller, so the first run can continue after the app was closed and a repetition starts fresh.
 */
@Composable
internal fun IntroScreen(page: Int, repeated: Boolean, onPage: (Int) -> Unit, onDone: () -> Unit) {
    val current = introPages[page.coerceIn(introPages.indices)]
    val last = page >= introPages.lastIndex
    val latest by rememberUpdatedState(page)
    BackHandler(page > 0 || repeated) { if (page > 0) onPage(page - 1) else onDone() }
    Column(Modifier.fillMaxSize().background(Republic.Oled).testTag("intro").pointerInput(Unit) {
        var moved = 0f
        detectHorizontalDragGestures(onDragStart = { moved = 0f }, onDragEnd = {
            if (moved < -size.width * 0.18f && latest < introPages.lastIndex) onPage(latest + 1) else if (moved > size.width * 0.18f && latest > 0) onPage(latest - 1)
        }) { _, amount -> moved += amount }
    }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val picture = (maxHeight * (if (maxHeight < 660.dp) 0.3f else 0.46f)).coerceIn(140.dp, 420.dp)
            val scroll = rememberScrollState()
            LaunchedEffect(page) { scroll.scrollTo(0) }
            Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(picture)) {
                    Artwork(current.art, Modifier.fillMaxSize())
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Republic.Oled.copy(alpha = 0.45f), 0.3f to Color.Transparent, 0.62f to Color.Transparent, 1f to Republic.Oled)))
                }
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Eyebrow(current.eyebrow, Republic.Blue)
                    Text(current.title, Modifier.semantics { heading() }.testTag("intro_title"), style = MaterialTheme.typography.displayMedium, color = Republic.Paper)
                    Text(current.text, style = MaterialTheme.typography.bodyLarge, color = Republic.Paper)
                    current.points.forEach { (name, text) ->
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                            Text(text, style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
                        }
                    }
                }
            }
            if (!last) TextButton(onDone, Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(end = 8.dp).heightIn(min = 48.dp).testTag("intro_skip")) {
                Text(if (repeated) "Schließen" else "Überspringen", color = Republic.Paper)
            }
        }
        BarType { Row(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (page > 0) TextButton({ onPage(page - 1) }, Modifier.heightIn(min = 48.dp).testTag("intro_back")) { Text("Zurück") }
            }
            Row(Modifier.testTag("intro_progress").semantics(mergeDescendants = true) { contentDescription = "Seite ${page + 1} von ${introPages.size}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                introPages.indices.forEach { Box(Modifier.size(if (it == page) 18.dp else 6.dp, 6.dp).clip(Republic.Pill).background(if (it == page) Republic.Blue else Republic.Line)) }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                // A new button for every page, or the protection against double taps swallows the next one.
                key(page) {
                    PremiumPrimaryButton(if (last) (if (repeated) "Fertig" else "Loslegen") else "Weiter", { if (last) onDone() else onPage(page + 1) }, Modifier.testTag("intro_next"),
                        if (last) null else Icons.AutoMirrored.Outlined.ArrowForward)
                }
            }
        } }
    }
}

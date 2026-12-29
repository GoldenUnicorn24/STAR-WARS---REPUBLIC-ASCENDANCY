package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.npc.KnownModel
import ascendancy.app.npc.NpcVoice
import ascendancy.designsystem.*

/** Everything about the optional model in one place: what it is good for, what it costs, how to bring it in and how to get rid of it. */
@Composable
internal fun NpcModelSection(voice: NpcVoice) = Column(Modifier.fillMaxWidth().testTag("npc_section"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) voice.import(uris) }
    val model = voice.model
    Text("Ein kleines Sprachmodell auf deinem Gerät. Es führt in Einzelgesprächen das persönliche Gespräch und kennt dafür den Lebenslauf der Figur. Befehle, Termine und Berichte kommen weiter vom Spiel. Nicht jeder Satz wird passen.", style = Os.body, color = Os.quiet)
    FactLine("Status", when { voice.testing -> "Wird geprüft"; model == null -> "Kein Modell eingerichtet"; voice.on -> "Eingerichtet und aktiv"; else -> "Eingerichtet, nicht aktiv" })
    if (model != null) { PremiumSwitchRow("KI-Dialog in Gesprächen", if (voice.on) "Solche Sätze tragen im Chat den Hinweis „KI-Dialog“." else "Beim Einschalten wird geprüft, ob das Modell hier läuft.", voice.on, voice::turn, Modifier.testTag("npc_toggle"))
        FactLine("Modell", model.title); FactLine("Speicherplatz", "${model.bytes / 1_000_000} MB"); FactLine("Lizenz", model.licence)
        voice.sample?.let { Caption("Probefrage: „Magst du eigentlich Regen?“"); Text("„$it“", Modifier.testTag("npc_sample"), style = Os.body, color = Os.text) }
        QuietAction("Selbsttest starten", !voice.testing, Modifier.testTag("npc_test")) { voice.selfTest() }
        QuietAction("Modell löschen", !voice.testing, Modifier.testTag("npc_remove")) { voice.remove() } }
    val done = voice.progress
    if (done != null) { LinearProgressIndicator({ done }, Modifier.fillMaxWidth().padding(vertical = Os.s), color = Republic.Blue, trackColor = Republic.Raised); QuietAction("Import abbrechen", true, Modifier.testTag("npc_import_stop")) { voice.cancelImport() } }
    else if (model == null) { SecondaryAction("Modelldatei auswählen", { picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth().testTag("npc_import"), Glyphs.Folder)
        Caption("ASCENDANCY AI kommt in zwei Teilen. Halte den ersten gedrückt, tippe den zweiten an und bestätige beide zusammen.") }
    voice.note?.let { Text(it, Modifier.testTag("npc_note"), style = Os.body, color = Os.text) }
    Disclosure("Welche Datei?", "Das Spiel lädt nichts herunter", "npc_help") {
        Caption("Lege eine der geprüften Dateien auf das Gerät und wähle sie hier aus. ASCENDANCY AI hast du getrennt von der App bekommen, die anderen Modelle gibt es an der genannten Adresse. Es ist immer nur ein Modell eingerichtet. Danach läuft alles ohne Internet, in einem abgetrennten Prozess ohne Zugriff auf Spielstände, Dateien und Netz.")
        KnownModel.entries.forEach { m -> Column { Text(m.file, style = Os.body, color = Os.text); Caption("${m.title}, ${m.bytes / 1_000_000} MB, ${m.licence}. ${m.source}") } }
        Caption("Ausgeführt mit llama.cpp (MIT-Lizenz, Copyright the ggml authors).")
    }
}

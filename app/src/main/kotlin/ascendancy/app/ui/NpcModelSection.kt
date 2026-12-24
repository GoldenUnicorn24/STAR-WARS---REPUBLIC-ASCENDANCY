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
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) voice.import(uri) }
    val model = voice.model
    Text("Versteht jemand eine beiläufige Frage nicht, kann ein kleines Sprachmodell auf deinem Gerät einen eigenen Satz versuchen. Fakten, Befehle, Termine und Gefühle beantwortet weiter das Spiel. Der Text kann holprig sein.", style = Os.body, color = Os.quiet)
    if (model != null) { PremiumSwitchRow("Sprachmodell verwenden", when { voice.testing -> "Wird geprüft …"; voice.on -> "Eingeschaltet"; else -> "Aus. Beim Einschalten wird geprüft, ob es hier läuft." }, voice.on, voice::turn, Modifier.testTag("npc_toggle"))
        FactLine("Modell", model.title); FactLine("Speicherplatz", "${model.bytes / 1_000_000} MB"); FactLine("Lizenz", model.licence)
        QuietAction("Modell löschen", !voice.testing, Modifier.testTag("npc_remove")) { voice.remove() } }
    val done = voice.progress
    if (done != null) { LinearProgressIndicator({ done }, Modifier.fillMaxWidth().padding(vertical = Os.s), color = Republic.Blue, trackColor = Republic.Raised); QuietAction("Import abbrechen", true, Modifier.testTag("npc_import_stop")) { voice.cancelImport() } }
    else if (model == null) SecondaryAction("Modelldatei auswählen", { picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth().testTag("npc_import"), Glyphs.Folder)
    voice.note?.let { Text(it, Modifier.testTag("npc_note"), style = Os.body, color = Os.text) }
    Disclosure("Welche Datei?", "Das Spiel lädt nichts herunter", "npc_help") {
        Caption("Lade eine der geprüften Dateien mit dem Browser auf das Gerät und wähle sie hier aus. Danach läuft alles ohne Internet, in einem abgetrennten Prozess ohne Zugriff auf Spielstände, Dateien und Netz.")
        KnownModel.entries.forEach { m -> Column { Text(m.file, style = Os.body, color = Os.text); Caption("${m.title}, ${m.bytes / 1_000_000} MB, ${m.licence}. ${m.source}") } }
        Caption("Ausgeführt mit llama.cpp (MIT-Lizenz, Copyright the ggml authors).")
    }
}

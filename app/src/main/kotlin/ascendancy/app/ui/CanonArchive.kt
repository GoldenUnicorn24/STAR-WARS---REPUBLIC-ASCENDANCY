package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.designsystem.*
import ascendancy.model.*

@Composable
internal fun CanonArchive(world: WorldState, entry: String?, open: (Detail) -> Unit) {
    var query by rememberSaveable(entry) { mutableStateOf("") }
    val groupLabels = remember { listOf("Alle") + CanonRegister.records.map { it.group }.distinct() }
    var group by rememberSaveable(entry) { mutableStateOf(groupLabels.first()) }
    val results = remember(entry, query, group) {
        CanonRegister.records.filter {
            (entry == null || it.key == entry) &&
                (query.isBlank() || it.name.contains(query.trim(), true)) &&
                (group == "Alle" || it.group == group)
        }.sortedBy { it.name }
    }
    val installed = remember(world.people) { world.people.mapNotNull { person ->
        CanonRegister.forPerson(person.id)?.key?.let { it to person.id }
    }.toMap() }
    CampaignList {
        if (entry == null) item(key = "canon_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PremiumTextField(query, { query = it.take(60) }, "Name im Kanon-Archiv suchen", leadingIcon = Glyphs.Search)
                FilterLine(groupLabels, group) { group = it }
            }
        }
        if (results.isEmpty()) item(key = "canon_empty") { Caption("Keine Quellenakte passt zur Suche.") }
        items(results, key = { it.key }) { record ->
            Column(Modifier.fillMaxWidth().testTag("canon_${record.key}"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(record.name, style = Os.title, color = Os.text)
                Caption(record.group + (record.confirmedHome?.let { " · $it" } ?: ""))
                Text(record.opening, style = Os.body, color = Os.text)
                if (entry == null) {
                    QuietAction("Quellenakte öffnen") { open(Detail(DetailKind.CANON_REGISTER, EntityId(record.key))) }
                } else {
                    SelectionContainer { Caption(record.source) }
                    Caption("Geburtsjahre und exakte Altersangaben bleiben offen, wenn die Quelle sie nicht belegt.")
                    installed[record.key]?.let { id ->
                        FileLink("Zur Personalakte", "Status in dieser Kampagne", Glyphs.Badge) { open(Detail(DetailKind.PERSON, id)) }
                    } ?: Caption("Im Startspielstand als Archivreferenz geführt.")
                }
                RepublicHairline()
            }
        }
    }
}

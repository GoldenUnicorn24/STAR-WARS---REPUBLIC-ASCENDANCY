package ascendancy.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.ChatDesk
import ascendancy.simulation.DutyDesk
import ascendancy.simulation.DutyAction
import ascendancy.simulation.SocietyOrder
import ascendancy.simulation.PostingDesk

@Composable
internal fun People(world: WorldState, open: (Detail) -> Unit) {
    val openQuick = LocalQuickActionOpener.current
    val me = world.player
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("Alle") }
    var sort by rememberSaveable { mutableStateOf("Nähe") }
    val close = world.partnerOf(me.id) ?: Encounters.companion.takeIf { it !in world.hidden }?.let { world.peopleById[it] }
    val bonds = remember(world.relationships) { world.relationshipsByPerson[world.playerId].orEmpty().filter { it.to !in world.unmet }.associateBy { it.to } }
    val offices = remember(world) { world.membershipsByPerson[me.id].orEmpty().map { it.organizationId }.toSet() }
    fun organizations(id: EntityId) = world.membershipsByPerson[id].orEmpty().map { it.organizationId }
    val shown = remember(world, query, filter, sort) {
        val text = query.trim()
        world.people.filter { it.id != me.id && it.id !in world.hidden }
            .filter { p -> text.isEmpty() || (listOf(p.name, p.duty, world.primaryRank(p.id)?.name.orEmpty()) + organizations(p.id).mapNotNull { world.organizationsById[it]?.name }).any { it.contains(text, true) } }
            .filter { p -> when (filter) {
                "Bekannte" -> p.id in bonds
                "Mein Dienst" -> organizations(p.id).any { it in offices }
                "Vorgesetzte" -> bonds[p.id]?.types?.contains(RelationshipType.SUPERVISOR) == true || organizations(p.id).any { it in offices } && world.activePositionsOf(p.id).any { it.kind == PositionKind.LEAD }
                "Vor Ort" -> world.together(me.id, p.id)
                else -> true
            } }
            .let { list -> when (sort) {
                "Name" -> list.sortedBy { it.name }
                "Rang" -> list.sortedWith(compareByDescending<Person> { world.primaryRank(it.id)?.level ?: -1 }.thenBy { it.name })
                "Organisation" -> list.sortedWith(compareBy<Person> { organizations(it.id).firstOrNull()?.let { o -> world.organizationsById[o]?.name } ?: "~" }.thenBy { it.name })
                else -> list.sortedWith(compareByDescending<Person> { bonds[it.id]?.let { b -> b.trust + b.sympathy + b.affection + 100 } ?: 0 }.thenByDescending { organizations(it.id).any { o -> o in offices } }.thenBy { it.name })
            } }
    }
    CampaignList {
        if (world.officialAssignments.isNotEmpty() && query.isBlank()) item(key = "people_assignments") {
            Column { AssignmentRows(world, world.playerId, open, document = false) }
        }
        if (close != null) item(key = "close") { CloseContact(world, close, open) }
        if (filter == "Alle" && query.isBlank()) item(key = "canon_archive") {
            FileLink("Kanon-Archiv", "${CanonRegister.records.size} Quellenakten mit Hinweisen zur Epoche", Glyphs.Article) {
                open(Detail(DetailKind.CANON_REGISTER))
            }
        }
        if (filter == "Alle" && query.isBlank()) item(key = "known") { Column { ContactList(world, open, except = close?.id) } }
        item(key = "tools") {
            Column {
                OsSection("Alle Personen", note = if (shown.size == world.people.size - 1 - world.hidden.size) "${shown.size}" else "${shown.size} von ${world.people.size - 1 - world.hidden.size}")
                ListTools(query, { query = it.take(60) }, "Name, Rang oder Organisation", listOf("Alle", "Bekannte", "Mein Dienst", "Vorgesetzte", "Vor Ort"), filter, { filter = it }, listOf("Nähe", "Name", "Rang", "Organisation"), sort, { sort = it })
            }
        }
        if (shown.isEmpty()) item(key = "none") { Caption("Niemand passt zu Suche und Filter.") }
        items(shown, key = { it.id.value }) { npc ->
            OsRow(npc.name, listOfNotNull(world.primaryRank(npc.id)?.name, npc.duty).distinct().joinToString(" · ") + "\n" + (organizations(npc.id).firstOrNull()?.let { world.organizationsById[it]?.name } ?: allegianceLabel(world.allegianceOf(npc))),
                Modifier.testTag("person_${npc.id.value}"), state = bonds[npc.id]?.let { "Vertrauen ${it.trust}" }, lead = { PersonPortrait(world, npc.id, 40) },
                onHold = { openQuick(QuickTarget.PersonTarget(npc.id)) }) { open(Detail(DetailKind.PERSON, npc.id)) }
        }
    }
}

/** The person closest to the player. What they are to each other and what they do in service are two separate things. */
@Composable
internal fun CloseContact(world: WorldState, person: Person, open: (Detail) -> Unit) {
    val bond = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == person.id }
    val rank = ServicePosts.rank(world, person.id) ?: world.primaryRank(person.id)
    val post = world.activePositionsOf(person.id).firstOrNull()
    val kind = bond?.types?.maxByOrNull { closeness(it) }
    RepublicPanel(Modifier.fillMaxWidth().testTag("close_contact"), color = Republic.Base) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(Detail(DetailKind.PERSON, person.id)) }, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            PersonPortrait(world, person.id, 64)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(person.name, style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
                Caption(listOfNotNull("${GalacticCalendar.age(person, world.hour)} Jahre", if (world.travelling(person.id)) "auf Reisen" else if (world.together(world.playerId, person.id)) "bei dir" else world.system(person.locationId).name).joinToString(" · "))
            }
            RowArrow()
        }
        FactLine("Persönlich", (kind?.let(::relationshipTypeLabel) ?: if (person.id in world.unmet) "noch nicht begegnet" else "Bekanntschaft aus dem Dienst") + (bond?.let { " · Vertrauen ${it.trust}" } ?: ""))
        FactLine("Dienst", listOfNotNull(rank?.name, post?.name ?: person.duty, post?.let { world.organizationsById[it.organizationId]?.name }).distinct().joinToString(" · "))
        val ship = world.ships.find { it.commanderId == person.id }
        val troops = world.groundFormations.find { it.commanderId == person.id }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (ChatDesk.reachable(world, person.id)) SecondaryAction("Schreiben", { open(Detail(DetailKind.CHAT, Chats.direct(person.id))) }, Modifier.weight(1f).testTag("close_write"), Glyphs.Article)
            SecondaryAction("Akte", { open(Detail(DetailKind.PERSON, person.id)) }, Modifier.weight(1f), Glyphs.Handshake)
            if (ship != null) SecondaryAction(ship.name, { open(Detail(DetailKind.SHIP, ship.id)) }, Modifier.weight(1f), Glyphs.Ship)
            else if (troops != null) SecondaryAction("Verband", { open(Detail(DetailKind.FORMATION, troops.id)) }, Modifier.weight(1f), Glyphs.Flag)
        }
    }
}

internal fun closeness(type: RelationshipType) = listOf(RelationshipType.ACQUAINTANCE, RelationshipType.COLLEAGUE, RelationshipType.SUPERVISOR,
    RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE).indexOf(type)

/**
 * Service posting of another person, on their file. Shown only to someone who leads a command.
 * Rights come from the office alone: for a partner the same conditions apply as for everyone else.
 */
@Composable
internal fun PostingSection(world: WorldState, person: Person, model: CampaignViewModel) {
    if (person.id == world.playerId || ServicePosts.command(world, world.playerId) == null) return
    val current = ServicePosts.current(world, person.id)
    val wish = world.wish?.takeIf { it.personId == person.id }
    val closeBond = world.relationshipsByPerson[world.playerId].orEmpty().any { it.to == person.id && it.trust >= 20 }
    val post = world.activePositionsOf(person.id).firstOrNull()
    if (current == null && wish == null && (!closeBond || person.factionId != world.player.factionId)) return
    var sheet by rememberSaveable(person.id.value) { mutableStateOf(false) }
    RepublicSectionHeader("Dienst in deinem Kommando")
    KeyValueRow("Derzeit", current?.name ?: post?.name ?: person.duty)
    if (wish != null) Caption(if (wish.orderedBy != null) "Angeordnet: ${wish.posting.label}. Die Übernahme folgt nach der Ankunft." else "Wunsch: ${wish.posting.label}", color = Republic.Mint)
    SecondaryAction(if (current == null) "Posten zuweisen" else "Posten ändern", { sheet = true }, Modifier.fillMaxWidth().testTag("posting_open"), Glyphs.Badge, !model.busy)
    if (!sheet) return
    val answers = remember(world, person.id) { ServicePosting.entries.filter { it != ServicePosting.OWN_FORCE && (it != ServicePosting.INDEPENDENT || current != null) }
        .map { it to PostingDesk.check(world, world.playerId, person.id, it) } }
    val possible = answers.filter { it.second is PostingDesk.Answer.Ready }
    var chosen by rememberSaveable(person.id.value) { mutableStateOf((possible.find { it.first == wish?.posting } ?: possible.firstOrNull())?.first?.name) }
    val selected = possible.find { it.first.name == chosen }
    PremiumDecisionSheet(
        eyebrow = "POSTEN", title = person.name, onDismiss = { sheet = false }, confirmLabel = if (selected?.first == ServicePosting.INDEPENDENT) "Vom Posten entbinden" else "Posten zuweisen",
        onConfirm = { selected?.let { (posting, _) -> model.submitNaval({ sheet = false }) { id, actor -> SocietyOrder.Post(id, actor, person.id, posting) } } },
        confirmEnabled = selected != null && !model.busy, confirmDisabledReason = if (selected == null) "Derzeit ist kein Posten möglich. Die Gründe stehen oben." else null,
    ) {
        possible.forEach { (posting, answer) ->
            val ready = answer as PostingDesk.Answer.Ready
            RepublicRow(if (posting == ServicePosting.INDEPENDENT) "Vom Posten entbinden" else posting.label,
                if (posting == ServicePosting.INDEPENDENT) "Rang und Laufbahn bleiben." else ready.name + if (ready.travel > 0) " · Anreise ${duration(ready.travel.toLong())}" else " · sofort",
                Modifier.testTag("post_to_${posting.name}"), onClick = { chosen = posting.name }, trailing = { RadioButton(chosen == posting.name, { chosen = posting.name }) })
        }
        answers.filter { it.second is PostingDesk.Answer.Blocked }.forEach { (posting, answer) ->
            Caption("${if (posting == ServicePosting.INDEPENDENT) "Entbinden" else posting.label}: ${(answer as PostingDesk.Answer.Blocked).reason}") }
        Caption("Die Rechte kommen nur aus dem Posten und enden mit ihm.")
    }
}

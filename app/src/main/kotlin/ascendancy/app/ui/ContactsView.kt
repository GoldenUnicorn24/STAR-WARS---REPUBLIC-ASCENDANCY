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
import ascendancy.simulation.DutyDesk
import ascendancy.simulation.DutyAction
import ascendancy.simulation.SocietyOrder
import ascendancy.simulation.PostingDesk

/** People first, messages second. Both were one long page before. */
@Composable
internal fun Contacts(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var page by rememberSaveable { mutableStateOf("Menschen") }
    val unread = world.dispatches.count { it.id.value !in model.readDispatches }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Republic.Oled).padding(horizontal = Republic.Inset, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Menschen", "HoloNet").forEach { name ->
                val active = page == name
                Surface({ page = name }, Modifier.weight(1f).heightIn(min = 48.dp).testTag("contacts_$name"), shape = Republic.SmallCorner, color = if (active) Republic.BlueDim else Color.Transparent) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(if (name == "HoloNet" && unread > 0) "$name · $unread neu" else name, style = MaterialTheme.typography.labelLarge, color = if (active) Republic.Paper else Republic.Muted)
                    }
                }
            }
        }
        RepublicHairline()
        Box(Modifier.weight(1f)) { if (page == "Menschen") People(world, open) else HoloNet(world, model, open) }
    }
}

@Composable
private fun People(world: WorldState, open: (Detail) -> Unit) {
    val openQuick = LocalQuickActionOpener.current
    val person = world.player
    var peopleQuery by rememberSaveable { mutableStateOf("") }
    val partner = world.partnerOf(person.id)
    val close = partner ?: Encounters.companion.takeIf { it !in world.hidden }?.let { world.peopleById[it] }
    CampaignList {
        if (close != null) item { CloseContact(world, close, open) }
        item { Column { ContactList(world, open, except = close?.id) } }
        item {
            RepublicSectionHeader("Personalverzeichnis")
            Spacer(Modifier.height(8.dp))
            PremiumTextField(value = peopleQuery, onValueChange = { peopleQuery = it.take(60) },
                placeholder = "Personal suchen (${world.people.size - 1 - world.hidden.size})", leadingIcon = Glyphs.Search)
        }
        val roster = world.people.filter { it.id != person.id && it.id !in world.hidden && (it.name.contains(peopleQuery.trim(), true) || it.duty.contains(peopleQuery.trim(), true)) }
        if (roster.isEmpty()) item { Caption("Keine passenden Personen.") }
        items(roster, key = { it.id.value }) { npc ->
            val allegiance = world.allegianceOf(npc)
            val rank = world.primaryRank(npc.id)
            RepublicRow(
                title = npc.name,
                subtitle = listOfNotNull(rank?.name, npc.duty, allegianceLabel(allegiance)).distinct().joinToString(" · "),
                leading = { PersonPortrait(world, npc.id, 40) },
                onClick = { open(Detail(DetailKind.PERSON, npc.id)) },
                onLongClick = { openQuick(QuickTarget.PersonTarget(npc.id)) },
                trailing = { RowArrow() },
            )
            RepublicHairline()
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
        KeyValueRow("Persönlich", kind?.let(::relationshipTypeLabel) ?: if (person.id in world.unmet) "noch nicht begegnet" else "Bekanntschaft aus dem Dienst")
        if (bond != null) CompactMetricStrip(listOf(
            Triple("Vertrauen", "${bond.trust}", Republic.Paper), Triple("Zuneigung", "${bond.affection}", Republic.Paper), Triple("Respekt", "${bond.respect}", Republic.Paper)))
        RepublicHairline()
        KeyValueRow("Dienstrang", rank?.name ?: "ohne Rang")
        Text(post?.name ?: person.duty, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
        post?.let { Caption(world.organizationsById[it.organizationId]?.name.orEmpty()) }
        val ship = world.ships.find { it.commanderId == person.id }
        val troops = world.groundFormations.find { it.commanderId == person.id }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryAction("Akte und Treffen", { open(Detail(DetailKind.PERSON, person.id)) }, Modifier.weight(1f), Glyphs.Handshake)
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

@Composable
internal fun HoloNet(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val reports = remember(world.dispatches, world.people, world.appointments, world.fleets, world.shipyards, model.reportFilter, query) {
        val q = query.trim()
        world.dispatches.asReversed().filter { dispatch ->
            val categoryMatch = when (model.reportFilter) {
                "Personal", "Lage" -> false
                "Flotte" -> dispatch.kind in setOf(
                    DispatchKind.NAVAL, DispatchKind.ARRIVAL, DispatchKind.DEPARTURE, DispatchKind.BRIEFING,
                    DispatchKind.BATTLE, DispatchKind.GROUND_OP, DispatchKind.SQUADRON, DispatchKind.TRAINING, DispatchKind.MISSION,
                )
                "Werft" -> dispatch.kind in setOf(DispatchKind.ORDER, DispatchKind.COMMISSIONED, DispatchKind.SQUADRON)
                "Versorgung" -> dispatch.kind in setOf(DispatchKind.DISRUPTION, DispatchKind.RELIEF, DispatchKind.COMMERCE)
                else -> true
            }
            if (!categoryMatch) return@filter false
            if (q.isEmpty()) return@filter true
            val brief = world.brief(dispatch)
            val sender = world.sender(dispatch)?.name.orEmpty()
            brief.title.contains(q, true) || brief.body.contains(q, true) ||
                brief.category.contains(q, true) || sender.contains(q, true)
        }
    }
    val events = world.chronicle.recent.asReversed().filter {
        val category = model.reportFilter
        val relevant = when (category) {
            "Personal" -> it.people.isNotEmpty() && it.kind !in setOf(EventKind.FLEET_MOVEMENT, EventKind.PRODUCTION)
            "Lage" -> it.people.isEmpty() && it.kind != EventKind.CRISIS
            else -> false
        }
        relevant && listOf(it.kind.label, it.effect, it.cause).any { value -> value.contains(query.trim(), true) }
    }
    CampaignList {
        item {
            PremiumTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                placeholder = "Bericht, Absender oder System filtern",
                leadingIcon = Glyphs.Search,
            )
        }
        item {
            ScrollableTabs(
                options = listOf("Alle", "Flotte", "Werft", "Versorgung", "Personal", "Lage"),
                selected = model.reportFilter,
                onSelect = model::filterReports,
            )
        }
        if (reports.isEmpty() && events.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Glyphs.Sensors,
                    title = "Keine Meldungen",
                    body = "Zu diesem Filter liegen aktuell keine HoloNet-Einsatzberichte vor.",
                )
            }
        }
        items(reports, key = { it.id.value }) { report ->
            ReportRow(world, report, unread = report.id.value !in model.readDispatches, showPreview = true) {
                model.markDispatchRead(report.id)
                open(Detail(DetailKind.REPORT, report.id))
            }
            RepublicHairline()
        }
        items(events, key = { it.id.value }) { event ->
            HoloEventRow(world, event) { open(Detail(DetailKind.EVENT, event.id)) }
            RepublicHairline()
        }
        item { FileLink("Chronik öffnen", "Ereignisse und Jahresarchiv durchsuchen", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) } }

    }
}

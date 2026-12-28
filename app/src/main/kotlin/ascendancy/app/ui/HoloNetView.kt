package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import ascendancy.simulation.NewsDesk
import ascendancy.simulation.NpcDay
import ascendancy.simulation.DayPlanner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.ChatDesk
import ascendancy.simulation.HoloArea
import ascendancy.simulation.HoloCategory
import ascendancy.simulation.HoloDesk
import ascendancy.simulation.PlayerJourney
import ascendancy.simulation.HoloItem
import ascendancy.simulation.SocietyOrder

/** One report as one line of a daily summary. */
internal fun WorldState.reportLine(report: Dispatch): String {
    val brief = brief(report)
    if (report.kind == DispatchKind.NAVAL) return brief.body
    val about = report.detail?.takeIf { it.toLongOrNull() == null } ?: fleetsById[report.subjectId]?.name ?: ships.find { it.id == report.subjectId }?.name
    return listOfNotNull(brief.title, about?.takeUnless { brief.title.contains(it, true) }).joinToString(" · ")
}

/** The three areas of the HoloNet with what is new in each of them. */
internal class HoloState(val service: List<HoloItem>, val news: List<HoloItem>, val chats: Int, val reports: Int, val headlines: Int) { val badge get() = chats + reports }

@Composable
internal fun holoState(world: WorldState): HoloState {
    val service = remember(world.dispatches, world.ships, world.fleets) { HoloDesk.service(world, world::reportLine) }
    val news = remember(world.chronicle) { HoloDesk.news(world) }
    return remember(service, news, world.holonet, world.chats, world.service.readReports) { HoloState(service, news, HoloDesk.unreadChats(world), HoloDesk.count(world, service), HoloDesk.count(world, news)) }
}

internal val contactPages = listOf("Chats", "Menschen", "Meldungen", "Nachrichten")

@Composable
internal fun Contacts(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var page by rememberSaveable { mutableStateOf("Chats") }
    val state = holoState(world)
    val fresh = mapOf("Chats" to state.chats, "Meldungen" to state.reports, "Nachrichten" to state.headlines)
    Column(Modifier.fillMaxSize()) {
        // Words are enough for four places. What is new stands as a figure beside the word.
        val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f
        // Large letters need their room. Then the words stand one behind the other and the row can be moved.
        BarType { Row(if (large) Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Os.s) else Modifier.fillMaxWidth().padding(horizontal = Os.s)) {
            contactPages.forEach { name ->
                val active = page == name
                val count = fresh[name] ?: 0
                Row((if (large) Modifier.padding(horizontal = Os.m) else Modifier.weight(if (name == "Nachrichten") 1.25f else 1f)).heightIn(min = 48.dp).drawBehind { if (active) drawRect(Republic.Blue, Offset(size.width * 0.14f, size.height - 2.dp.toPx()), Size(size.width * 0.72f, 2.dp.toPx())) }
                    .selectable(active, role = Role.Tab) { page = name }.testTag("contacts_$name").semantics { if (count > 0) stateDescription = "$count neu" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
                    Text(name, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = if (active) Republic.Paper else Republic.Muted, maxLines = 1, softWrap = false)
                    if (count > 0) Text(if (count > 99) "99+" else "$count", style = MaterialTheme.typography.labelMedium, color = Republic.Blue, maxLines = 1)
                }
            }
        } }
        RepublicHairline()
        Box(Modifier.weight(1f)) {
            when (page) {
                "Chats" -> ChatList(world, model, open)
                "Meldungen" -> HoloFeed(world, HoloArea.SERVICE, state.service, model, open)
                "Nachrichten" -> HoloFeed(world, HoloArea.NEWS, state.news, model, open)
                else -> People(world, open)
            }
        }
    }
}

@Composable
private fun NewCount(count: Int, strong: Boolean) = Box(Modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).clip(Republic.Pill).background(if (strong) Republic.Blue else Republic.Raised), contentAlignment = Alignment.Center) {
    Text(if (count > 99) "99+" else "$count", Modifier.padding(horizontal = 5.dp), style = MaterialTheme.typography.labelSmall, color = if (strong) Republic.Oled else Republic.Paper)
}

// ------------------------------------------------------------------ Meldungen und Nachrichten

private fun icon(category: HoloCategory): ImageVector = when (category) {
    HoloCategory.BATTLE -> Glyphs.Crosshair; HoloCategory.FLEET -> Glyphs.Ship; HoloCategory.PRODUCTION -> Glyphs.Construction; HoloCategory.SUPPLY -> Glyphs.Fuel; HoloCategory.STAFF -> Glyphs.Badge
    HoloCategory.FRONT -> Glyphs.Flag; HoloCategory.BLOCKADES -> Glyphs.Lock; HoloCategory.PEOPLE -> Glyphs.PersonAdd; HoloCategory.ECONOMY -> Glyphs.AccountBalance
}

@Composable
internal fun HoloFeed(world: WorldState, area: HoloArea, items: List<HoloItem>, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable(area.name) { mutableStateOf("") }
    var filter by rememberSaveable(area.name) { mutableStateOf("Alle") }
    var archive by rememberSaveable(area.name) { mutableStateOf(false) }
    var settings by rememberSaveable(area.name) { mutableStateOf(false) }
    val categories = HoloCategory.entries.filter { it.area == area }
    val shown = remember(items, world.holonet, query, filter, archive) {
        val q = query.trim()
        HoloDesk.visible(world, items, archive).filter { filter == "Alle" || filter == "Dringend" && it.urgent || it.category.label == filter }
            .filter { q.isEmpty() || it.title.contains(q, true) || it.lines.any { line -> line.contains(q, true) } || it.systemId?.let { id -> world.system(id).name.contains(q, true) } == true }
    }
    val fresh = HoloDesk.count(world, items)
    CampaignList {
        item(key = "tools") {
            Column(verticalArrangement = Arrangement.spacedBy(Os.s)) {
                PremiumTextField(query, { query = it.take(60) }, if (area == HoloArea.SERVICE) "Meldung oder Ort suchen" else "Nachricht oder Ort suchen", leadingIcon = Glyphs.Search)
                ScrollableTabs(listOf("Alle", "Dringend") + categories.map { it.label }, filter, { filter = it })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (archive) "Archiv" else if (fresh == 0) "Alles gelesen" else "$fresh neu", Modifier.weight(1f).testTag("holo_count"), style = Os.note, color = Os.quiet)
                    if (fresh > 0 && !archive) TextButton({ model.desk { HoloDesk.readAll(it, area) } }, Modifier.heightIn(min = 48.dp).testTag("holo_read_all")) { Text("Alle gelesen") }
                    TextButton({ settings = !settings }, Modifier.heightIn(min = 48.dp).testTag("holo_settings")) { Text(if (settings) "Fertig" else "Anpassen") }
                }
                if (settings) Column(Modifier.testTag("holo_categories")) {
                    categories.forEach { category ->
                        PremiumSwitchRow(category.label, if (category.name in world.holonet.muted) "Stumm. Dringendes erscheint trotzdem." else "Wird angezeigt", category.name !in world.holonet.muted,
                            { on -> model.desk { HoloDesk.mute(it, category, !on) } }, Modifier.testTag("holo_mute_${category.name}"), icon(category))
                    }
                    TextButton({ archive = !archive; settings = false }, Modifier.heightIn(min = 48.dp).testTag("holo_archive")) { Text(if (archive) "Archiv verlassen" else "Archiv öffnen") }
                }
            }
        }
        if (shown.isEmpty()) item(key = "none") {
            EmptyStatePanel(Glyphs.Sensors, if (archive) "Das Archiv ist leer" else "Nichts Neues", if (query.isNotBlank() || filter != "Alle") "Zu Suche und Filter passt kein Eintrag." else if (area == HoloArea.SERVICE) "Routine fasst dein Stab täglich zusammen. Dringendes erscheint einzeln." else "Sobald sich in der Galaxis etwas verändert, steht es hier.")
        }
        // The news page opens with its most important report of the last days, with a picture of the place and what it means there today.
        val cover = if (area == HoloArea.NEWS && !archive && filter == "Alle" && query.isBlank()) shown.filter { world.hour - it.hour <= 5 * 24 && it.systemId != null }.maxWithOrNull(compareBy<HoloItem> { it.urgent }.thenBy { it.hour }) else null
        if (cover != null) item(key = "cover") { Cover(world, cover, model, open) }
        // What has not been read comes first and under its own heading, urgent matters before everything else.
        val open0 = if (archive) emptyList() else shown.filter { it != cover && HoloDesk.unread(world, it) }; val urgent = open0.filter { it.urgent }; val news = open0 - urgent.toSet()
        for ((label, list) in listOf("Braucht eine Handlung" to urgent, "Neu" to news)) if (list.isNotEmpty()) { item(key = "group_$label") { OsSection(label, Modifier.testTag("holo_${if (list === urgent) "act" else "new"}"), note = "${list.size}") }
            for (item in list) item(key = item.id) { if (area == HoloArea.NEWS && item.systemId != null) Story(world, item, model, open) else HoloRow(world, item, false, model, open) } }
        if (open0.isNotEmpty() && shown.size > open0.size + (if (cover != null) 1 else 0)) item(key = "group_read") { OsSection("Schon gelesen") }
        var day = -1L
        for (item in shown) {
            if (item == cover || item in open0) continue
            if (item.hour / 24 != day) { day = item.hour / 24; val label = dayLabel(world, item.hour); item(key = "day_${item.hour / 24}") { Text(label, Modifier.padding(top = 6.dp), style = Os.note, color = Os.faint) } }
            item(key = item.id) { if (area == HoloArea.NEWS && item.systemId != null && !archive) Story(world, item, model, open) else HoloRow(world, item, archive, model, open) }
        }
        if (area == HoloArea.NEWS) item(key = "holo_broadcasts") { HoloBroadcastsSection(world, model) }
        item(key = "archive") { FileLink(if (archive) "Archiv verlassen" else "Archiv", if (archive) "Zurück zu den aktuellen Meldungen" else "Was du weggelegt hast", Glyphs.Folder, Modifier.testTag("holo_archive_row")) { archive = !archive } }
        item(key = "chronicle") { FileLink("Chronik öffnen", "Vollständiges Verzeichnis aller Ereignisse und Jahresarchiv", Glyphs.Article) { open(Detail(DetailKind.CHRONICLE)) } }
    }
}

private fun read(world: WorldState, item: HoloItem, model: CampaignViewModel) { if (HoloDesk.unread(world, item)) model.desk { HoloDesk.read(it, item) } }

/** The opening story: the world it happened on, the headline, what the chronicle says, and the state of the place today. */
@Composable
private fun Cover(world: WorldState, item: HoloItem, model: CampaignViewModel, open: (Detail) -> Unit) {
    val place = world.system(checkNotNull(item.systemId))
    val tint = if (item.urgent) Os.warning else Republic.Metal
    Column(Modifier.fillMaxWidth().plate(Republic.Base, edge = tint.copy(alpha = 0.5f)).testTag("news_cover")) {
        Box(Modifier.fillMaxWidth().heightIn(min = 200.dp).clickable(role = Role.Button) { read(world, item, model); item.events.lastOrNull()?.let { open(Detail(DetailKind.EVENT, it)) } }) {
            Box(Modifier.matchParentSize()) { PlaceBackdrop(world.placeArt(place.id), allegianceColor(world.allegiance(place))) }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Republic.Base.copy(alpha = 0.2f), 0.5f to Republic.Base.copy(alpha = 0.62f), 1f to Republic.Base)))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, top = 84.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Overline("${place.name} · ${timestamp(item.hour)}", tint)
                Text(item.title, style = MaterialTheme.typography.headlineMedium, color = Os.text)
                item.lines.filter { it != item.title }.take(3).forEach { Text(if (it.last() in ".!?") it else "$it.", style = Os.body, color = Os.quiet) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            NewsDesk.impact(world, item).take(4).forEach { FactLine(it.label, it.value, tint = if (it.bad) Os.warning else Os.text) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${NewsDesk.service(world)} · ${item.category.label}", Modifier.weight(1f), style = Os.note, color = Os.faint)
                TextButton({ read(world, item, model); open(Detail(DetailKind.SYSTEM, place.id)) }, Modifier.heightIn(min = 48.dp)) { Text("Akte ${place.name}") }
            }
        }
    }
}

/** A report with the picture of its place. A touch opens it in the list, from there the files are one touch further. */
@Composable
private fun Story(world: WorldState, item: HoloItem, model: CampaignViewModel, open: (Detail) -> Unit) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val place = world.system(checkNotNull(item.systemId))
    val unread = HoloDesk.unread(world, item)
    Column(Modifier.testTag("holo_${item.id}")) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { read(world, item, model); expanded = !expanded }.semantics(mergeDescendants = true) { stateDescription = listOfNotNull("ungelesen".takeIf { unread }, if (expanded) "aufgeklappt" else "eingeklappt").joinToString(", ") }
            .padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(84.dp, 62.dp).plate(Republic.Raised, Republic.SmallPlate)) { PlaceBackdrop(world.placeArt(place.id), allegianceColor(world.allegiance(place))) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${place.name} · ${item.category.label} · ${clockTime(item.hour)}", style = Os.note, color = if (item.urgent) Os.warning else Republic.Metal)
                Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, color = if (unread) Os.text else Os.quiet)
                if (!expanded && item.lines.size > 1) Text("${item.lines.size} Berichte", style = Os.note, color = Os.quiet)
            }
            if (unread) Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(if (item.urgent) Os.warning else Os.action))
        }
        if (expanded) Column(Modifier.padding(start = 98.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item.lines.forEach { Text(if (it.last() in ".!?") it else "$it.", style = Os.body, color = Os.text) }
            NewsDesk.impact(world, item).take(3).forEach { FactLine(it.label, it.value, tint = if (it.bad) Os.warning else Os.text) }
            Text("Quelle: ${NewsDesk.service(world)}", style = Os.note, color = Os.faint)
            Row {
                item.events.lastOrNull()?.let { id -> TextButton({ open(Detail(DetailKind.EVENT, id)) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(end = 14.dp)) { Text("Bericht") } }
                TextButton({ open(Detail(DetailKind.SYSTEM, place.id)) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(end = 14.dp)) { Text("${place.name} öffnen") }
                TextButton({ model.desk { HoloDesk.archive(it, item.id, true) } }, Modifier.heightIn(min = 48.dp).testTag("holo_put_${item.id}"), contentPadding = PaddingValues(0.dp)) { Text("Ablegen") }
            }
        }
        RepublicHairline()
    }
}

private fun dayLabel(world: WorldState, hour: Long) = when (world.hour / 24 - hour / 24) { 0L -> "Heute"; 1L -> "Gestern"; else -> timestamp(hour).substringBefore(" ·") }

/** A summary opens in place, a single report opens its file. Both count as read afterwards. */
@Composable
private fun HoloRow(world: WorldState, item: HoloItem, archived: Boolean, model: CampaignViewModel, open: (Detail) -> Unit) {
    var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
    val unread = HoloDesk.unread(world, item)
    val tint = if (item.urgent) (if (item.category == HoloCategory.BATTLE) Os.danger else Os.warning) else Os.action
    val single = item.lines.isEmpty()
    Column(Modifier.testTag("holo_${item.id}")) {
        Row(Modifier.fillMaxWidth().clickable {
            if (unread) model.desk { HoloDesk.read(it, item) }
            item.reports.singleOrNull()?.let(model::markDispatchRead)
            if (!single) expanded = !expanded
            else item.reports.firstOrNull()?.let { open(Detail(DetailKind.REPORT, it)) } ?: item.events.firstOrNull()?.let { open(Detail(DetailKind.EVENT, it)) }
        }.semantics(mergeDescendants = true) { stateDescription = listOfNotNull("ungelesen".takeIf { unread }, "dringend".takeIf { item.urgent }, if (single) null else if (expanded) "aufgeklappt" else "eingeklappt").joinToString() }
            .heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // A single report shows who has sent it, a summary and the news show what it is about.
            val sender = if (single) item.reports.singleOrNull()?.let { id -> world.dispatches.find { it.id == id } }?.let(world::sender) else null
            if (sender != null) PersonPortrait(world, sender.id, 36)
            else Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = if (unread) 0.20f else 0.08f)), contentAlignment = Alignment.Center) { Icon(icon(item.category), null, Modifier.size(18.dp), tint = if (unread) tint else Os.quiet) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, color = if (unread) Os.text else Os.quiet)
                Text(if (single) "${item.category.label} · ${clockTime(item.hour)}" else "${item.lines.size} Meldungen · ${item.lines.joinToString(" · ")}", style = Os.note, color = Os.quiet, maxLines = if (expanded) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
            if (unread) Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(tint))
        }
        if (expanded) Column(Modifier.padding(start = 48.dp, bottom = 6.dp)) {
            item.lines.forEachIndexed { index, line ->
                val report = item.reports.getOrNull(index)?.takeIf { item.reports.size == item.lines.size }
                val event = item.events.getOrNull(index)?.takeIf { item.events.size == item.lines.size }
                Text(line, Modifier.fillMaxWidth().then(if (report != null || event != null) Modifier.clickable { open(if (report != null) Detail(DetailKind.REPORT, report) else Detail(DetailKind.EVENT, event!!)) }.heightIn(min = 48.dp).wrapContentHeight() else Modifier.padding(vertical = 6.dp)),
                    style = Os.body, color = Os.text)
            }
            item.systemId?.let { id -> TextButton({ open(Detail(DetailKind.SYSTEM, id)) }, Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(end = 12.dp)) { Text("${world.system(id).name} öffnen") } }
        }
        if (expanded || archived || single && item.urgent && !unread) Row(Modifier.padding(start = 48.dp)) {
            TextButton({ model.desk { HoloDesk.archive(it, item.id, !archived) } }, Modifier.heightIn(min = 48.dp).testTag("holo_put_${item.id}"), contentPadding = PaddingValues(end = 12.dp)) { Text(if (archived) "Zurückholen" else "Archivieren") }
        }
        RepublicHairline()
    }
}

internal fun clockTime(hour: Long) = "${"%02d".format(hour % 24)}:00"

// ------------------------------------------------------------------ Chats

private fun WorldState.chatMembers(chat: Chat) = chat.members.filter { it !in unmet }.mapNotNull { peopleById[it] }

/** Two overlapping pictures stand for a group. */
@Composable
private fun ChatPicture(world: WorldState, chat: Chat, size: Int) {
    val people = world.chatMembers(chat)
    if (people.size <= 1) { people.firstOrNull()?.let { PersonPortrait(world, it.id, size) }; return }
    Box(Modifier.size(size.dp)) {
        Box(Modifier.align(Alignment.TopStart)) { PersonPortrait(world, people[0].id, size * 2 / 3) }
        Box(Modifier.align(Alignment.BottomEnd)) { PersonPortrait(world, people[1].id, size * 2 / 3) }
    }
}

/** The people one writes to most, as faces: partner, companions, whoever was pinned, then the last conversations. One touch leads into the conversation. */
@Composable
private fun NearPeople(world: WorldState, open: (Detail) -> Unit) {
    val people = remember(world) {
        val pinned = world.chats.filter { it.pinned && it.kind == ChatKind.DIRECT }.flatMap { it.members }; val recent = world.chats.filter { it.kind == ChatKind.DIRECT && it.last != null && !it.archived }.sortedByDescending { it.last!!.hour }.flatMap { it.members }
        val close = world.relationshipsByPerson[world.playerId].orEmpty().sortedByDescending { it.trust + it.sympathy + it.affection + if (RelationshipType.PARTNER in it.types) 300 else 0 }.map { it.to }
        (listOfNotNull(world.partnerOf(world.playerId)?.id) + pinned + world.officialAssignments.map { it.companionId } + recent + close).distinct().filter { it != world.playerId && it !in world.unmet && ChatDesk.reachable(world, it) }.mapNotNull { world.peopleById[it] }.take(8) }
    if (people.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("near_people"), horizontalArrangement = Arrangement.spacedBy(Os.m)) {
        people.forEach { p -> val now = remember(world, p.id) { NpcDay.now(world, p.id) }
            Column(Modifier.width(72.dp).clickable(role = Role.Button, onClickLabel = "Schreiben") { open(Detail(DetailKind.CHAT, Chats.direct(p.id))) }.testTag("near_${p.id.value}"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Os.xs)) {
                Box { PersonPortrait(world, p.id, 60); if (now != null) Box(Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(Republic.Ground).padding(3.dp).clip(CircleShape).background(now.part.tint())) }
                Text(p.name.substringBefore(' '), style = MaterialTheme.typography.labelMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (now != null) Text(now.part.label.removePrefix("Im ").removePrefix("In "), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatList(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var archive by rememberSaveable { mutableStateOf(false) }
    var directory by rememberSaveable { mutableStateOf("Alle") }
    var settings by rememberSaveable { mutableStateOf(false) }
    val groups = remember(world) { ChatDesk.groups(world) }
    val contacts = remember(world) { ChatDesk.contacts(world) }
    val text = query.trim()
    // A group is shown as soon as it has members, a direct chat as soon as somebody has written.
    val all = world.chats.map { chat -> groups.find { it.id == chat.id }?.let { chat.copy(members = it.members) } ?: chat } + groups.filter { g -> world.chats.none { it.id == g.id } }
    fun fits(chat: Chat) = directory == "Alle" || if (chat.kind == ChatKind.STAFF) directory == ChatDesk.Circle.COMMAND.label else if (chat.kind == ChatKind.CIRCLE) directory == ChatDesk.Circle.FRIENDS.label else chat.members.firstOrNull()?.let { ChatDesk.circle(world, it).label } == directory
    val shown = all.filter { it.archived == archive && fits(it) && (text.isEmpty() || it.name.contains(text, true) || it.messages.any { m -> m.text.contains(text, true) }) }.sortedWith(compareByDescending<Chat> { it.pinned }.thenByDescending { it.last?.hour ?: -1L }.thenByDescending { it.last?.id ?: 0L })
    val others = contacts.filter { person ->
        world.chats.none { it.id == Chats.direct(person.id) } &&
            (text.isEmpty() || person.name.contains(text, true) || person.duty.contains(text, true)) &&
            (directory == "Alle" || ChatDesk.circle(world, person.id).label == directory)
    }
    CampaignList {
        item(key = "chat_search") {
            Column(verticalArrangement = Arrangement.spacedBy(Os.s)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { PremiumTextField(query, { query = it.take(60) }, "Name oder Nachricht suchen", leadingIcon = Glyphs.Search) }
                    IconButton({ settings = !settings }, Modifier.size(48.dp).testTag("chat_settings")) { Icon(if (settings) Glyphs.Check else Glyphs.Tune, if (settings) "Fertig" else "Häufigkeit und Ruhezeit einstellen", tint = Os.action) }
                }
                if (settings) { Caption("Nachrichten an dich: ${world.holonet.pace.label.lowercase()} · ${quietLabel(world.holonet)}"); ChatSettings(world, model) }
            }
        }
        val asked = if (text.isEmpty() && !archive) PlayerJourney.of(world).let { listOf(it.now) + it.also }.filter { it.way?.place == PlayerJourney.Place.CHAT && it.level == PlayerJourney.Level.DECISION } else emptyList()
        if (asked.isNotEmpty()) item(key = "asked") { Column(Modifier.testTag("chat_asked")) { OsSection("Antwort nötig"); asked.forEach { s -> OsRow(s.title, s.why, state = "Ansehen", tint = Os.warning, lead = { s.person?.let { PersonPortrait(world, it, 44) } }) { s.way?.let { open(it.detail()) } } } } }
        if (text.isEmpty() && !archive) item(key = "near") { NearPeople(world, open) }
        if (world.rendezvous.isNotEmpty() && text.isEmpty() && !archive) item(key = "dates") { PlanPreview(world, model, open, 3, "Verabredet", setOf(DayPlanner.Source.PRIVATE)) }
        if (!archive && contacts.isNotEmpty()) item(key = "directory_filter") {
            ScrollableTabs(listOf("Alle", "Kommando", "Kollegen", "Freunde", "Privat"), directory, { directory = it })
        }
        if (shown.isEmpty()) item(key = "chat_none") { Caption(if (archive) "Keine archivierten Unterhaltungen." else if (text.isEmpty()) "Noch keine Unterhaltungen. Schreib jemandem aus der Liste unten." else "Keine Unterhaltung passt zur Suche.") }
        items(shown, key = { it.id.value }) { chat ->
            val last = chat.last
            val unread = if (chat.muted) 0 else chat.unread
            Column(Modifier.testTag("chat_${chat.id.value}")) {
                var menu by remember { mutableStateOf(false) }
                Row(Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onLongClickLabel = "Optionen", onLongClick = { if (world.chats.any { it.id == chat.id }) menu = true }) { open(Detail(DetailKind.CHAT, chat.id)) }.semantics(mergeDescendants = true) { if (unread > 0) stateDescription = "$unread ungelesen" }.heightIn(min = 64.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ChatPicture(world, chat, 48)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (chat.pinned) Icon(Glyphs.BookmarkAdded, "Angeheftet", Modifier.size(14.dp), tint = Republic.Metal)
                            Text(chat.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = if (unread > 0) FontWeight.SemiBold else FontWeight.Normal, color = Os.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (last != null) Text(if (last.hour / 24 == world.hour / 24) clockTime(last.hour) else dayLabel(world, last.hour), style = Os.note, color = Os.faint)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Private, official and shared conversations are told apart by a word, not by color.
                            world.chatWord(chat)?.let { Text(it, Modifier.border(0.75.dp, Republic.Line, Republic.SmallCorner).padding(horizontal = 5.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall, color = Republic.Muted) }
                            Text(if (last == null) (if (chat.kind == ChatKind.DIRECT) "" else world.chatMembers(chat).joinToString { it.name.substringBefore(' ') })
                                else (if (last.author == world.playerId) "Du: " else if (chat.kind != ChatKind.DIRECT) world.peopleById[last.author]?.name?.substringBefore(' ')?.plus(": ").orEmpty() else "") + last.text,
                                Modifier.weight(1f), style = Os.note, color = if (unread > 0) Os.text else Os.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (last?.proposal?.state == ProposalState.OPEN) Text("Offen", style = Os.note, color = Os.warning)
                            if (unread > 0) NewCount(unread, true) else if (chat.muted) Text("stumm", style = Os.note, color = Os.faint)
                        }
                    }
                }
                ChatMenu(world, chat, menu, { menu = false }, model, open)
                RepublicHairline()
            }
        }
        if (all.any { it.archived } || archive) item(key = "chat_archive") { TextButton({ archive = !archive }, Modifier.heightIn(min = 48.dp).testTag("chat_archive"), contentPadding = PaddingValues(end = 12.dp)) { Text(if (archive) "Archiv verlassen" else "Archivierte Unterhaltungen") } }
        if (!archive && others.isNotEmpty()) {
            item(key = "chat_new") { OsSection("Neue Unterhaltung", note = "${others.size}") }
            items(others, key = { "new_${it.id.value}" }) { person ->
                OsRow(person.name, person.duty.let { duty -> world.primaryRank(person.id)?.name?.takeIf { it.take(8) !in duty }?.let { "$it · $duty" } ?: duty }, Modifier.testTag("chat_new_${person.id.value}"), state = ChatDesk.absence(world, person) ?: "Dienstadresse".takeIf { ChatDesk.viaDirectory(world, person.id) }, lead = { PersonPortrait(world, person.id, 40) }) {
                    open(Detail(DetailKind.CHAT, Chats.direct(person.id))) }
            }
        }
        item(key = "chat_note") { Caption("Alle Antworten entstehen auf diesem Gerät aus der Lage deiner Kampagne. Es werden keine Nachrichten verschickt.") }
    }
}

private fun quietLabel(s: HoloSettings) = if (s.quietFrom == s.quietTo) "keine Ruhezeit" else "Ruhe von ${s.quietFrom} bis ${s.quietTo} Uhr"

/** How often people write on their own and when they leave the player alone. Answers and urgent reports are not affected. */
@Composable
private fun ChatSettings(world: WorldState, model: CampaignViewModel) {
    val s = world.holonet
    Column(Modifier.fillMaxWidth().clip(Republic.SmallCorner).background(Republic.Base).padding(12.dp).testTag("chat_pace"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Wie oft schreiben dir andere von sich aus?", style = MaterialTheme.typography.titleSmall, color = Os.text)
        SegmentedTabs(ChatPace.entries.map { it.label }, s.pace.label, { label -> model.desk { w -> HoloDesk.pace(w, ChatPace.entries.first { it.label == label }) } })
        Caption(s.pace.note)
        for ((title, hour, tag) in listOf(Triple("Ruhe ab", s.quietFrom, "from"), Triple("Ruhe bis", s.quietTo, "to"))) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = Os.body, color = Os.text)
            fun set(value: Int) = model.desk { w -> if (tag == "from") HoloDesk.quiet(w, value, w.holonet.quietTo) else HoloDesk.quiet(w, w.holonet.quietFrom, value) }
            TextButton({ set(hour - 1) }, Modifier.size(48.dp).testTag("quiet_${tag}_less").semantics { contentDescription = "$title eine Stunde früher" }, contentPadding = PaddingValues(0.dp)) { Text("−", style = MaterialTheme.typography.titleLarge) }
            Text("$hour Uhr", Modifier.widthIn(min = 64.dp).testTag("quiet_$tag"), style = MaterialTheme.typography.titleSmall, color = Os.text, textAlign = TextAlign.Center)
            TextButton({ set(hour + 1) }, Modifier.size(48.dp).testTag("quiet_${tag}_more").semantics { contentDescription = "$title eine Stunde später" }, contentPadding = PaddingValues(0.dp)) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }
        Caption(if (s.quietFrom == s.quietTo) "Ohne Ruhezeit kann zu jeder Stunde jemand schreiben." else "In der Ruhezeit schreibt niemand von sich aus. Antworten und dringende Meldungen kommen trotzdem.")
    }
}

/** What can still be done about an appointment: a warning if the player will not be there, and both ways out. */
@Composable
internal fun AppointmentActions(world: WorldState, date: Rendezvous, model: CampaignViewModel) = Column {
    val there = world.player.locationId == date.systemId && !world.travelling(world.playerId) && world.fleetsById[world.player.aboard]?.voyage == null
    if (!there) Text("Du bist noch nicht auf ${world.system(date.systemId).name}.", style = Os.note, color = Os.warning)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        fun change(later: Boolean) = model.submit { id, actor -> SocietyOrder.Appointment(id, actor, date.id, later) }
        TextButton({ change(true) }, Modifier.heightIn(min = 48.dp).testTag("date_later"), enabled = !model.busy && date.moves < 2, contentPadding = PaddingValues(end = 12.dp)) { Text(if (date.moves < 2) "Verschieben" else "Schon zweimal verschoben") }
        TextButton({ change(false) }, Modifier.heightIn(min = 48.dp).testTag("date_cancel"), enabled = !model.busy, contentPadding = PaddingValues(end = 12.dp)) { Text("Absagen", color = Os.danger) }
    }
}

internal fun WorldState.chatFile(id: EntityId?): Chat? = chats.find { it.id == id }?.let { chat -> ChatDesk.groups(this).find { it.id == chat.id }?.let { chat.copy(members = it.members) } ?: chat }
    ?: ChatDesk.groups(this).find { it.id == id } ?: ChatDesk.contacts(this).find { Chats.direct(it.id) == id }?.let { Chat(Chats.direct(it.id), ChatKind.DIRECT, it.name, setOf(it.id)) }

/** Sentences that fit the person and the moment. They are only a shortcut, everything can be typed. */
private fun hints(world: WorldState, chat: Chat): List<String> {
    val person = world.chatMembers(chat).singleOrNull()
    val familiar = person == null && chat.kind == ChatKind.CIRCLE || person != null && ChatDesk.familiar(world, person.id)
    val staff = chat.kind == ChatKind.STAFF || person != null && ChatDesk.staff(world).any { it.id == person.id }
    val leader = person != null && ChatDesk.leaders(world).any { it.id == person.id }
    val shut = world.blockades.keys.map(world::system).firstOrNull { it.controllerId == world.player.factionId }
    val own = world.fleets.filter { world.attended(it) }.flatMap { world.shipsByFleet[it.id].orEmpty() }
    val duties = person?.takeIf { p -> ascendancy.simulation.ServiceDesk.partners(world).any { it.id == p.id } }?.let { ascendancy.simulation.ServiceDesk.kinds(world, it.id) }.orEmpty()
    return listOfNotNull(
        if (ServiceDateKind.LESSON in duties) (if (familiar) "Lass uns morgen um 9 Uhr trainieren" else "Lassen Sie uns morgen um 9 Uhr trainieren") else null,
        if (ServiceDateKind.LESSON !in duties && ServiceDateKind.INSPECTION in duties) (if (familiar) "Lass uns morgen den Verband inspizieren" else "Lassen Sie uns morgen den Verband inspizieren") else null,
        if (leader && shut != null) (if (familiar) "Schick Verstärkung nach ${shut.name}" else "Schicken Sie Verstärkung nach ${shut.name}") else null,
        if (staff || leader) "Statusbericht bitte" else null,
        if (staff && own.any { it.stock < 90 }) "Bitte die Flotte versorgen" else null,
        if (staff && own.any { it.damage > 0 }) "Bitte die Flotte reparieren" else null,
        if (familiar) "Wie geht es dir?" else "Wie geht es Ihnen?",
        if (staff || leader) "Wie ist die Lage an der Front?" else if (familiar) "Wo bist du gerade?" else "Wo sind Sie gerade?",
        if (familiar) "Was rätst du mir?" else "Was raten Sie mir?",
        if (person != null && !leader) (if (familiar) "Wollen wir uns treffen?" else "Haben Sie Zeit für ein Treffen?") else null,
        "Was gibt es Neues?",
    )
}

/** "Dienst" for people the player works with and has no private bond to, "Gruppe" for everybody with more than one member. */
private fun WorldState.chatWord(chat: Chat): String? = when (chat.kind) {
    ChatKind.CIRCLE -> "Gruppe"; ChatKind.STAFF -> "Stab"
    ChatKind.DIRECT -> chat.members.firstOrNull()?.takeIf { p -> relationshipsByPerson[playerId].orEmpty().none { it.to == p && it.types.any { t -> t in setOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE, RelationshipType.FAMILY) } } }?.let { "Dienst" }
}

@Composable
private fun ChatMenu(world: WorldState, chat: Chat, shown: Boolean, close: () -> Unit, model: CampaignViewModel, open: (Detail) -> Unit) {
    val stored = world.chats.any { it.id == chat.id }
    DropdownMenu(shown, close, containerColor = Republic.Raised) {
        world.chatMembers(chat).take(6).forEach { person -> DropdownMenuItem({ Text("Akte: ${person.name}") }, { close(); open(Detail(DetailKind.PERSON, person.id)) }) }
        if (stored) {
            DropdownMenuItem({ Text(if (chat.pinned) "Nicht mehr anheften" else "Oben anheften") }, { close(); model.desk { HoloDesk.chat(it, chat.id, pinned = !chat.pinned) } }, Modifier.testTag("chat_pin"))
            DropdownMenuItem({ Text(if (chat.muted) "Ton einschalten" else "Stummschalten") }, { close(); model.desk { HoloDesk.chat(it, chat.id, muted = !chat.muted) } }, Modifier.testTag("chat_mute"))
            DropdownMenuItem({ Text(if (chat.archived) "Aus dem Archiv holen" else "Archivieren") }, { close(); model.desk { HoloDesk.chat(it, chat.id, archived = !chat.archived) } }, Modifier.testTag("chat_put"))
        }
    }
}

@Composable
internal fun ChatActions(world: WorldState, chat: Chat, model: CampaignViewModel, open: (Detail) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton({ menu = true }, Modifier.testTag("chat_menu")) { Icon(Glyphs.MoreHoriz, "Optionen der Unterhaltung", tint = Republic.Muted) }
        ChatMenu(world, chat, menu, { menu = false }, model, open)
    }
}

@Composable
internal fun ChatRoom(world: WorldState, chat: Chat, model: CampaignViewModel, open: (Detail) -> Unit) {
    var draft by rememberSaveable(chat.id.value) { mutableStateOf("") }
    var voiceNotice by remember(chat.id) { mutableStateOf<String?>(null) }
    DisposableEffect(chat.id) { onDispose { model.audio.stopSpeech(); model.npc.quiet() } }
    LaunchedEffect(chat.last?.id, model.npc.on) { if (model.npc.on) chat.last?.let { last -> val own = model.npc.model?.own == true; kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ascendancy.simulation.OpenTalk.of(world, chat, last, doubt = own) { id -> model.npc.said["${world.seed}.${chat.id.value}.$id"] } } }?.let { model.npc.answer("${world.seed}", it) } }
    val list = rememberLazyListState()
    val messages = chat.messages.asReversed()
    // The table that helps to understand messages is read before the first one is sent.
    LaunchedEffect(Unit) { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ascendancy.simulation.ai.AscendancyIntentEngine.prepare() } }
    LaunchedEffect(chat.last?.id) {
        if (chat.unread > 0) model.desk { HoloDesk.seen(it, chat.id) }
        list.scrollToItem(0)
    }
    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || model.busy) return
        model.submit { id, actor -> SocietyOrder.Say(id, actor, chat.id, clean) }
        if (clean == draft.trim()) draft = ""
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        ChatHead(world, chat, open)
        voiceNotice?.let { Caption(it, color = Os.warning, modifier = Modifier.padding(horizontal = Republic.Inset)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("chat_messages"), state = list, reverseLayout = true, contentPadding = PaddingValues(horizontal = Republic.Inset, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom)) {
            val waiting = chat.pending.mapNotNull { world.peopleById[it.author] }.distinct()
            if (waiting.isNotEmpty()) item(key = "waiting") {
                val names = waiting.joinToString { it.name.substringBefore(' ') }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
                    PersonPortrait(world, waiting.first().id, 30)
                    Bubble(false) { Text("Antwort ausstehend · $names", Modifier.testTag("chat_waiting"), style = Os.note, color = Os.quiet) }
                }
            }
            itemsWithNext(messages) { message, older ->
                val newDay = older == null || older.hour / 24 != message.hour / 24
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (newDay) DayMark(dayLabel(world, message.hour))
                    Message(world, chat, message, newDay || older?.author != message.author, model, open) {
                        voiceNotice = null
                        model.readMessage(model.npc.said["${world.seed}.${chat.id.value}.${message.id}"] ?: message.text) { voiceNotice = it }
                    }
                }
            }
            if (chat.dropped > 0) item(key = "dropped") { Text("${chat.dropped} ältere Nachrichten sind nicht mehr gespeichert.", Modifier.fillMaxWidth(), style = Os.note, color = Os.faint, textAlign = TextAlign.Center) }
            if (messages.isEmpty()) item(key = "empty") { Caption("Noch keine Nachrichten. ${if (chat.kind == ChatKind.STAFF) "Hier sprichst du mit deinen Offizieren. Befehle bereiten sie vor, du bestätigst." else "Frag nach dem Befinden, der Lage oder verabrede dich."}") }
        }
        RepublicHairline()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Republic.Inset, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            hints(world, chat).forEachIndexed { i, hint -> PremiumFilterChip(hint, false, { send(hint) }, Modifier.testTag("chat_hint_$i")) }
        }
        Row(Modifier.fillMaxWidth().noticesAbove().padding(start = Republic.Inset, end = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(Republic.Base).border(0.85.dp, Republic.Line, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) Text("Nachricht", style = MaterialTheme.typography.bodyLarge, color = Republic.Subtle)
                BasicTextField(draft, { draft = it.take(Chats.TEXT).replace('\n', ' ') }, Modifier.fillMaxWidth().testTag("chat_input").semantics { contentDescription = "Nachricht schreiben" }, textStyle = MaterialTheme.typography.bodyLarge.copy(color = Republic.Paper),
                    cursorBrush = SolidColor(Republic.Blue), maxLines = 4, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { send(draft) }))
            }
            IconButton({ send(draft) }, Modifier.size(48.dp).testTag("chat_send"), enabled = draft.isNotBlank() && !model.busy) { Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Senden", tint = if (draft.isNotBlank()) Republic.Blue else Republic.Subtle) }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.itemsWithNext(messages: List<ChatMessage>, content: @Composable (ChatMessage, ChatMessage?) -> Unit) =
    items(messages.size, key = { messages[it].id }) { i -> content(messages[i], messages.getOrNull(i + 1)) }

/** Who is on the other side, what they are doing and how they are. Everything in game time, and the face opens the file. */
@Composable
private fun ChatHead(world: WorldState, chat: Chat, open: (Detail) -> Unit) {
    val person = world.chatMembers(chat).singleOrNull()
    Row(Modifier.fillMaxWidth().then(if (person != null) Modifier.clickable(role = Role.Button, onClickLabel = "Akte öffnen") { open(Detail(DetailKind.PERSON, person.id)) } else Modifier).testTag("chat_head").padding(horizontal = Republic.Inset, vertical = Os.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.l)) {
        ChatPicture(world, chat, 60)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(person?.let { listOfNotNull(world.primaryRank(it.id)?.name, it.duty).distinct().joinToString(" · ") } ?: world.chatMembers(chat).joinToString { it.name.substringBefore(' ') }, style = MaterialTheme.typography.titleSmall, color = Os.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (person != null) {
                val now = remember(world, person.id) { NpcDay.now(world, person.id) }; val state = remember(world, person.id) { NpcDay.state(world, person.id) }
                val away = ChatDesk.absence(world, person)
                Presence(away?.let { "Zurzeit $it" } ?: now?.doing?.replaceFirstChar { it.uppercase() } ?: "Erreichbar", if (away != null) Os.warning else now?.part?.tint() ?: Os.good)
                Text(listOfNotNull("Auf ${world.system(person.locationId).name}", "Dienstadresse".takeIf { ChatDesk.viaDirectory(world, person.id) }, state?.takeIf { it.feeling != NpcDay.Feeling.EVEN && !ChatDesk.viaDirectory(world, person.id) }?.feeling?.label).joinToString(" · "), style = Os.note, color = Os.quiet, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else Text(if (chat.kind == ChatKind.STAFF) "Dienstlicher Kanal" else "Private Gruppe", style = Os.note, color = Os.quiet)
        }
    }
    RepublicHairline()
}

/** One message. The face stands beside the first of a row, a touch on the words shows what can be done with them, a prepared order hangs below as its own card. */
@Composable
private fun Message(world: WorldState, chat: Chat, message: ChatMessage, first: Boolean, model: CampaignViewModel, open: (Detail) -> Unit, read: () -> Unit) {
    val mine = message.author == world.playerId
    val author = world.peopleById[message.author]
    val latest = message.id == chat.messages.lastOrNull { it.author != world.playerId }?.id
    var tools by rememberSaveable(chat.id.value, message.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
        if (!mine) Box(Modifier.width(44.dp)) { if (first && author != null) PersonPortrait(world, author.id, 36) }
        Column(Modifier.widthIn(max = 316.dp).padding(start = if (mine) 40.dp else 0.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(Os.xs)) {
            if (first && !mine && chat.kind != ChatKind.DIRECT) Text(author?.name.orEmpty(), style = MaterialTheme.typography.labelMedium, color = Republic.Metal)
            Bubble(mine, Modifier.clickable(onClickLabel = "Möglichkeiten zeigen") { tools = !tools }.testTag("message_${message.id}"), first) {
                // Which message is meant, when others came in between or the answer took its time.
                message.replyTo?.let { id -> chat.messages.find { it.id == id } }?.let { q ->
                    Row(Modifier.padding(bottom = 2.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.width(2.dp).fillMaxHeight().background(Republic.Metal))
                        Text(q.text, style = Os.note, color = Os.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                val key = "${world.seed}.${chat.id.value}.${message.id}"; val other = if (mine) null else model.npc.said[key]
                Text(other ?: message.text, style = MaterialTheme.typography.bodyLarge, color = Republic.Paper)
                if (other != null) Text("KI-Dialog", Modifier.testTag("npc_free"), style = Os.note, color = Os.faint)
                if (model.npc.writing == key) Row(verticalAlignment = Alignment.CenterVertically) { Text("Antwort wird formuliert", Modifier.testTag("npc_writing"), style = Os.note, color = Os.quiet)
                    TextButton({ model.npc.cancel() }, Modifier.heightIn(min = 48.dp).testTag("npc_cancel")) { Text("Abbrechen") } }
            }
            message.proposal?.let { Proposal(world, chat, message, it, model) }
            // The message leads to the file it is about, as long as there is one.
            val affair = world.affairs.find { it.id == message.causeId }; val task = world.staffTasks.find { it.id == message.causeId }
            val tale = world.tales.find { it.id == message.causeId }; val motion = world.council.motions.find { it.id == message.causeId }; val treaty = world.council.treaties.find { it.id == message.causeId }
            if (tale != null) TextButton({ open(Detail(DetailKind.TALE, tale.id)) }, Modifier.heightIn(min = 48.dp).testTag("message_tale")) { Text(if (tale.open && tale.asks) "Entscheiden" else "Ansehen") }
            else if (motion != null) TextButton({ open(Detail(DetailKind.MOTION, motion.id)) }, Modifier.heightIn(min = 48.dp)) { Text("Antrag öffnen") }
            else if (treaty != null) TextButton({ open(Detail(DetailKind.TREATY, treaty.id)) }, Modifier.heightIn(min = 48.dp)) { Text("Abkommen öffnen") }
            else if (affair != null) TextButton({ open(Detail(DetailKind.AFFAIR, affair.id)) }, Modifier.heightIn(min = 48.dp).testTag("message_affair")) { Text(if (affair.step == AffairStep.ASKED) "Entscheiden" else if (affair.step == AffairStep.REVIEW) "Besprechen" else "Anliegen öffnen") }
            else if (task != null) TextButton({ open(Detail(DetailKind.STAFF_TASK, task.id)) }, Modifier.heightIn(min = 48.dp).testTag("message_task")) { Text("Auftrag öffnen") }
            // Delivery is a state of the campaign: delivered at once, read when the other side has answered or written again.
            val state = if (!mine || message.id != chat.messages.lastOrNull { it.author == world.playerId }?.id) null else if (chat.pending.any { it.messageId == message.id }) "zugestellt" else if (chat.messages.any { it.id > message.id }) "gelesen" else "zugestellt"
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
                Text(listOfNotNull(clockTime(message.hour), state).joinToString(" · "), Modifier.padding(horizontal = Os.xs), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = Os.faint)
                if (!mine && (latest || tools)) TextButton(read, Modifier.heightIn(min = 48.dp).testTag("chat_read_${message.id}"), contentPadding = PaddingValues(horizontal = Os.s)) { Text("Vorlesen", style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

/** What has been prepared, what it costs and the two ways to answer. Only the confirmation carries it out. */
@Composable
private fun Proposal(world: WorldState, chat: Chat, message: ChatMessage, proposal: ChatProposal, model: CampaignViewModel) {
    val open = proposal.state == ProposalState.OPEN && world.hour <= proposal.untilHour
    // The price is looked up again, because the world goes on while the message waits.
    val quote = if (!open || proposal.kind in setOf(ProposalKind.MEETING, ProposalKind.REINFORCE, ProposalKind.SERVICE)) null else remember(world, proposal) { ChatDesk.quote(world, proposal) }
    Column(Modifier.fillMaxWidth().plate(Republic.Base, edge = if (open) Republic.Amber.copy(alpha = 0.6f) else Republic.Edge).padding(Os.m).testTag("proposal_${message.id}"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        Eyebrow(proposal.kind.label.uppercase(), if (open) Republic.Amber else Republic.Muted)
        Text(proposal.label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
        when {
            quote is ascendancy.simulation.Quote.Available -> Text(quote.value, style = Os.note, color = Os.quiet)
            quote is ascendancy.simulation.Quote.Blocked -> Text(rejectionText(quote.reason), style = Os.note, color = Os.warning)
            !open -> Text(if (proposal.state == ProposalState.OPEN) ProposalState.EXPIRED.label else proposal.state.label, style = Os.note, color = if (proposal.state == ProposalState.ACCEPTED) Os.good else Os.quiet)
        }
        if (proposal.state == ProposalState.SCHEDULED) TextButton({
            model.submit { id, actor -> SocietyOrder.Decide(id, actor, chat.id, message.id, false) }
        }, Modifier.heightIn(min = 48.dp), enabled = !model.busy) { Text("Planung streichen") }
        if (open) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun decide(yes: Boolean) = model.submit { id, actor -> SocietyOrder.Decide(id, actor, chat.id, message.id, yes) }
            PrimaryAction(if (proposal.kind == ProposalKind.SERVICE) "Eintragen" else if (proposal.kind == ProposalKind.MEETING) "Zusagen" else if (proposal.kind == ProposalKind.REINFORCE) "Anfordern" else if (proposal.kind == ProposalKind.TASK) "Auftrag geben" else if (proposal.executeHour != null) "Einplanen" else "Befehl geben", { decide(true) }, Modifier.weight(1.3f).testTag("proposal_yes"), enabled = !model.busy && quote !is ascendancy.simulation.Quote.Blocked)
            SecondaryAction(if (proposal.kind == ProposalKind.MEETING || proposal.kind == ProposalKind.SERVICE) "Absagen" else "Verwerfen", { decide(false) }, Modifier.weight(1f).testTag("proposal_no"), enabled = !model.busy)
        }
    }
}

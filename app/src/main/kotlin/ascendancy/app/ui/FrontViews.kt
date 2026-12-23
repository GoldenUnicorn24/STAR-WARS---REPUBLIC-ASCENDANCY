package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.FrontDesk

private fun tint(kind: FrontDesk.Kind) = when (kind) {
    FrontDesk.Kind.THREAT -> Os.danger; FrontDesk.Kind.ROUTE, FrontDesk.Kind.WEAK -> Os.warning; FrontDesk.Kind.OFFENSIVE -> Os.action; FrontDesk.Kind.REBUILD -> Os.good }

/** The worst places of the front on the first page. Who has no command and lives in peace does not need it there. */
@Composable
internal fun FrontPanel(world: WorldState, open: (Detail) -> Unit) {
    val spots = remember(world) { FrontDesk.of(world) }
    val serves = remember(world.appointments, world.delegations, world.fleets) { world.responsibilities(world.playerId).any { it.military } }
    val shown = if (serves) spots.take(2) else spots.filter { it.system == world.player.locationId && !world.travelling(world.playerId) }.take(1)
    if (shown.isEmpty()) return
    Column(Modifier.testTag("front")) {
        OsSection("Lage an der Front", action = "Alle ${spots.size}") { open(Detail(DetailKind.FRONT)) }
        shown.forEach { spot -> OsRow(spot.title, spot.facts.firstOrNull() ?: spot.relief.orEmpty(), Modifier.testTag("front_${spot.system.value}"), state = spot.kind.label, tint = tint(spot.kind), lead = { PlaceThumb(world, spot.other ?: spot.system) }) {
            open(Detail(DetailKind.SYSTEM, spot.other ?: spot.system)) } }
    }
}

/** One place of the front: what is wrong there, who is on the way and who could help. */
@Composable
internal fun HotspotCard(world: WorldState, spot: FrontDesk.Hotspot, open: (Detail) -> Unit) {
    val color = tint(spot.kind)
    Box(Modifier.fillMaxWidth().plate(Republic.Base, edge = color.copy(alpha = 0.4f)).clickable(role = Role.Button, onClickLabel = "System öffnen") { open(Detail(DetailKind.SYSTEM, spot.other ?: spot.system)) }.testTag("hotspot.${spot.kind.name}.${spot.system.value}")) {
        Box(Modifier.matchParentSize()) {
            PlaceBackdrop(world.placeArt(spot.other ?: spot.system), color)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Republic.Base, Republic.Base.copy(alpha = 0.9f), Republic.Base.copy(alpha = 0.35f)))))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = Os.l, vertical = Os.m), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Overline(spot.kind.label, color)
            Text(spot.title, style = MaterialTheme.typography.titleLarge, color = Os.text)
            spot.facts.forEach { Text(it, style = Os.body, color = Os.text) }
            spot.relief?.let { Text(it, style = Os.body, color = Os.good) }
            val mine = spot.help.firstOrNull { it.mine }; val others = spot.help.filter { !it.mine }
            if (spot.relief == null && others.isNotEmpty()) Text("In Reichweite: " + others.joinToString { "${it.name}, ${it.hours} Std." }, style = Os.note, color = Os.quiet)
            if (spot.relief == null && spot.help.isEmpty() && spot.kind == FrontDesk.Kind.THREAT) Text("Zurzeit ist keine Flotte frei, die helfen könnte.", style = Os.note, color = Os.warning)
            if (mine != null && spot.kind == FrontDesk.Kind.THREAT) SecondaryAction("${mine.name} entsenden · ${mine.hours} Std.", { open(Detail(DetailKind.COURSE, mine.fleet, target = spot.system)) }, Modifier.fillMaxWidth().padding(top = Os.s), Glyphs.AltRoute)
        }
    }
}

@Composable
internal fun FrontFile(world: WorldState, open: (Detail) -> Unit) {
    val spots = remember(world) { FrontDesk.of(world) }
    Text("Was auf der eigenen Seite in Gefahr ist, angegriffen oder wieder aufgebaut wird. Alles stammt aus der Karte dieser Stunde.", style = Os.body, color = Os.quiet)
    if (spots.isEmpty()) EmptyStatePanel(Glyphs.Public, "Keine gefährdete Welt", "Zurzeit meldet kein Kommando deiner Seite einen Angriff, eine Sperre oder Schäden.")
    for (kind in FrontDesk.Kind.entries) {
        val list = spots.filter { it.kind == kind }
        if (list.isEmpty()) continue
        OsSection(when (kind) { FrontDesk.Kind.THREAT -> "Bedrohte Welten"; FrontDesk.Kind.ROUTE -> "Bedrohte Routen"; FrontDesk.Kind.OFFENSIVE -> "Eigene Angriffe"; FrontDesk.Kind.WEAK -> "Schwache Garnisonen"; else -> "Wiederaufbau" }, note = "${list.size}")
        list.take(12).forEach { HotspotCard(world, it, open) }
        if (list.size > 12) Caption("${list.size - 12} weitere Orte auf der Karte.")
    }
}

private fun storyTint(kind: StoryKind): Color = when (kind) {
    StoryKind.BEGIN, StoryKind.CAREER -> Republic.Metal; StoryKind.DUTY -> Os.action; StoryKind.BATTLE -> Os.warning; StoryKind.LOSS, StoryKind.CAPTIVITY -> Os.danger; StoryKind.BOND, StoryKind.REUNION -> Os.good }

/** Opens what the page of the story is about, if that still exists. */
private fun WorldState.source(entry: StoryEntry): Detail? = when {
    entry.source != null && battleReports.any { it.id == entry.source } -> Detail(DetailKind.BATTLE, entry.source)
    entry.source != null && groundReports.any { it.id == entry.source } -> Detail(DetailKind.GROUND_OP, groundReports.first { it.id == entry.source }.operationId)
    entry.people.size == 1 -> Detail(DetailKind.PERSON, entry.people.first())
    entry.placeId != null -> Detail(DetailKind.SYSTEM, entry.placeId)
    else -> null
}

@Composable
private fun StoryLines(world: WorldState, entries: List<StoryEntry>, open: (Detail) -> Unit) = entries.forEachIndexed { index, e ->
    val target = remember(world, e.key) { world.source(e) }
    TimelineEntryRow(listOfNotNull(galacticDate(e.hour), e.placeId?.let { world.systemsById[it]?.name }).joinToString(" · "), e.kind.label, storyTint(e.kind), e.title, e.text.ifBlank { null }, index == entries.lastIndex,
        Modifier.testTag("story_$index"), onClick = target?.let { { open(it) } })
}

/** The last pages of the player's own story on the profile. */
@Composable
internal fun StoryPanel(world: WorldState, open: (Detail) -> Unit) {
    val entries = world.story.entries.asReversed()
    if (entries.isEmpty()) return
    Column(Modifier.testTag("story")) {
        OsSection("Deine Geschichte", action = if (entries.size > 3) "Alles" else null) { open(Detail(DetailKind.STORY)) }
        StoryLines(world, entries.take(3), open)
    }
}

@Composable
internal fun StoryFile(world: WorldState, open: (Detail) -> Unit) {
    var kind by remember { mutableStateOf<StoryKind?>(null) }
    val all = world.story.entries.asReversed()
    Text("Was dir in dieser Kampagne widerfahren ist, in der Reihenfolge, in der es geschah.", style = Os.body, color = Os.quiet)
    val kinds = StoryKind.entries.filter { k -> all.any { it.kind == k } }
    if (kinds.size > 2) ScrollableTabs(listOf("Alles") + kinds.map { it.label }, kind?.label ?: "Alles", { label -> kind = StoryKind.entries.find { it.label == label } })
    StoryLines(world, all.filter { kind == null || it.kind == kind }, open)
}

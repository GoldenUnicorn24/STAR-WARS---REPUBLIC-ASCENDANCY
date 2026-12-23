package ascendancy.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * RepublicOS 4.0, the frames of 1.1.0. A page has one thing it is about, and that thing has no box: a picture to the edges, a light headline, one filled button.
 * Everything after it is a line with a hairline below. Plates are left for forms and for a single file that can be opened.
 * Rules: docs/design-system/COMPONENTS_AND_PATTERNS.md.
 */
@Composable
fun Focus(
    overline: String, title: String, modifier: Modifier = Modifier, tint: Color = Republic.Metal, height: Dp = 320.dp, side: Dp = Republic.Inset,
    top: (@Composable BoxScope.() -> Unit)? = null, media: (@Composable BoxScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    // The picture never takes more than a third of the screen, so that the next action stands on the first page of a small phone as well.
    val screen = LocalConfiguration.current.screenHeightDp
    val room = if (media == null) 0.dp else if (screen < 480) 168.dp else minOf(height, (screen * 0.33f).dp)
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().heightIn(min = room)) {
            if (media != null) {
                Box(Modifier.matchParentSize().clipToBounds(), content = media)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Republic.Ground.copy(alpha = if (top == null) 0.5f else 0.9f), 0.24f to Republic.Ground.copy(alpha = if (top == null) 0.2f else 0.74f), 0.46f to Republic.Ground.copy(alpha = 0.06f), 0.62f to Republic.Ground.copy(alpha = 0.55f), 0.86f to Republic.Ground.copy(alpha = 0.95f), 1f to Republic.Ground)))
            }
            // Head and title share one column. Whatever the head needs with large type, the title moves down and never lies under it.
            Column(Modifier.fillMaxWidth().heightIn(min = room), verticalArrangement = Arrangement.SpaceBetween) {
                if (top != null) Box(Modifier.fillMaxWidth().padding(horizontal = side, vertical = Os.m), content = top) else Spacer(Modifier.height(Os.l))
                Column(Modifier.fillMaxWidth().padding(start = side, end = side, bottom = Os.s), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
                    Overline(overline, tint)
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(Os.m), content = content)
    }
}

/** A matter that waits behind the first one. No plate, only a stroke in the color of its meaning. */
@Composable
fun Waiting(overline: String, title: String, modifier: Modifier = Modifier, tint: Color = Republic.Metal, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().drawBehind { drawLine(tint, Offset(1.dp.toPx(), 6.dp.toPx()), Offset(1.dp.toPx(), size.height - 6.dp.toPx()), 2.dp.toPx()) }.padding(start = Os.l, top = Os.xs, bottom = Os.xs),
    verticalArrangement = Arrangement.spacedBy(Os.s)) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Overline(overline, tint); Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = Republic.Paper) }
    content()
}

/** One entry of a day. [now] is running, [soft] is a proposal and not yet fixed. */
data class Slot(val time: String, val title: String, val note: String?, val tag: String, val tint: Color? = null, val now: Boolean = false, val soft: Boolean = false, val extra: (@Composable () -> Unit)? = null, val open: (() -> Unit)? = null)

/** A day from top to bottom: the hour on the left, a line that connects everything, the matter on the right. Replaces lists in which every entry looked alike. */
@Composable
fun DayLine(slots: List<Slot>, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) = Column(modifier.fillMaxWidth()) {
    val large = largeType()
    slots.forEachIndexed { i, s ->
        val tint = s.tint ?: if (s.now) Republic.Blue else Republic.Subtle; val last = i == slots.lastIndex && end == null
        // What unfolds below an entry has buttons of its own. Then only the entry itself is a button, or everything would be read out as one.
        val touch = (if (s.open != null) Modifier.clickable(role = Role.Button, onClick = s.open) else Modifier).testTag(s.tag); val apart = s.extra != null
        Row(Modifier.fillMaxWidth().then(if (apart) Modifier else touch).heightIn(min = 56.dp).drawBehind {
            val x = (if (large) 6.dp else 60.dp).toPx(); val y = 18.dp.toPx()
            if (i > 0) drawLine(Republic.Line, Offset(x, 0f), Offset(x, y - 8.dp.toPx()), 1.dp.toPx())
            if (!last) drawLine(Republic.Line, Offset(x, y + 8.dp.toPx()), Offset(x, size.height), 1.dp.toPx())
            if (s.soft) drawCircle(tint, 4.dp.toPx(), Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())) else drawCircle(tint, (if (s.now) 5.dp else 4.dp).toPx(), Offset(x, y))
        }.padding(vertical = Os.s)) {
            if (!large) Text(s.time, Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge, color = if (s.now) Republic.Blue else Republic.Muted, maxLines = 1)
            Column(Modifier.weight(1f).padding(start = Os.xl)) {
                Column(Modifier.fillMaxWidth().then(if (apart) touch.heightIn(min = 48.dp) else Modifier)) {
                    if (large) Text(s.time, style = MaterialTheme.typography.labelLarge, color = if (s.now) Republic.Blue else Republic.Muted)
                    Text(s.title, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                    if (s.note != null) Text(s.note, style = Os.note, color = Os.quiet)
                }
                s.extra?.invoke()
            }
        }
    }
    if (end != null) end()
}

/** What can be done here at once. Three or four at most, side by side, without boxes. The last one may be [more]. */
data class Deed(val label: String, val icon: ImageVector, val tag: String, val enabled: Boolean = true, val act: () -> Unit)

@Composable
fun Deeds(deeds: List<Deed>, modifier: Modifier = Modifier) = if (largeType() && deeds.size > 2) Column(modifier.fillMaxWidth()) { deeds.chunked(2).forEach { DeedRow(it, Modifier) } } else DeedRow(deeds, modifier)

@Composable
private fun DeedRow(deeds: List<Deed>, modifier: Modifier) = BarType { Row(modifier.fillMaxWidth().drawBehind {
    drawLine(Republic.Hairline, Offset(0f, 0f), Offset(size.width, 0f), 0.75.dp.toPx()); drawLine(Republic.Hairline, Offset(0f, size.height), Offset(size.width, size.height), 0.75.dp.toPx()) }) {
    deeds.forEach { d ->
        val tint = if (d.enabled) Republic.Blue else Republic.Subtle
        Column(Modifier.weight(1f).clickable(enabled = d.enabled, role = Role.Button, onClick = d.act).testTag(d.tag).heightIn(min = 68.dp).padding(vertical = Os.m, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Os.xs + 2.dp)) {
            Icon(d.icon, null, Modifier.size(22.dp), tint = tint)
            Text(d.label, style = MaterialTheme.typography.labelMedium, color = if (d.enabled) Republic.Paper else Republic.Subtle, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
} }

/** A state in words. Five short strokes show where the word stands on its scale, the number itself stays inside the simulation. */
@Composable
fun Word(label: String, word: String, step: Int, modifier: Modifier = Modifier, tint: Color = Republic.Metal) {
    val strokes: @Composable () -> Unit = { Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { repeat(5) { i -> Box(Modifier.size(width = 10.dp, height = 3.dp).background(if (i < step) tint else Republic.Elevated, RoundedCornerShape(1.dp))) } } }
    val line = modifier.fillMaxWidth().heightIn(min = 40.dp).semantics(mergeDescendants = true) {}
    // With large type the name gets a line of its own, so that no word is broken in the middle.
    if (largeType()) Column(line.padding(vertical = Os.xs)) { Text(label, style = Os.body, color = Os.quiet)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) { strokes(); Text(word, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Os.text) } }
    else Row(line, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) { Text(label, Modifier.weight(0.9f), style = Os.body, color = Os.quiet); strokes(); Text(word, Modifier.weight(1.1f), style = MaterialTheme.typography.titleSmall, color = Os.text) }
}

/** A choice that decides what the rest of the page is about. The chosen one shows its scene, the others stay one line. */
@Composable
fun Path(title: String, line: String, chosen: Boolean, modifier: Modifier = Modifier, state: String? = null, tint: Color = Republic.Mint, enabled: Boolean = true, media: (@Composable BoxScope.() -> Unit)? = null, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().then(if (chosen) Modifier.plate(Republic.Raised, edge = Republic.Blue) else Modifier).clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick).semantics { selected = chosen }) {
        if (chosen && media != null) { Box(Modifier.matchParentSize().clipToBounds(), content = media); Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Republic.Raised.copy(alpha = 0.97f), 0.55f to Republic.Raised.copy(alpha = 0.88f), 1f to Republic.Raised.copy(alpha = 0.35f)))) }
        Row(Modifier.fillMaxWidth().heightIn(min = if (chosen) 84.dp else 56.dp).padding(horizontal = if (chosen) Os.l else 0.dp, vertical = Os.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            Box(Modifier.size(20.dp).drawBehind { drawCircle(if (chosen) Republic.Blue else Republic.Subtle, size.minDimension / 2 - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx())); if (chosen) drawCircle(Republic.Blue, size.minDimension / 4) })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) Republic.Paper else Republic.Subtle)
                Text(line, style = Os.note, color = if (chosen) Republic.Paper else Os.quiet)
            }
            if (state != null) Text(state, Modifier.widthIn(max = 96.dp), style = MaterialTheme.typography.labelMedium, color = tint)
        }
    }
    if (!chosen) RepublicHairline()
}

/** One level of a chain of command. [depth] moves it to the right, a thin line shows to whom it belongs. */
@Composable
fun Level(depth: Int, modifier: Modifier = Modifier, last: Boolean = false, content: @Composable () -> Unit) = Box(modifier.fillMaxWidth().drawBehind {
    if (depth > 0) { val x = ((depth - 1) * 20 + 10).dp.toPx(); val y = 32.dp.toPx(); drawLine(Republic.Line, Offset(x, 0f), Offset(x, if (last) y else size.height), 1.dp.toPx()); drawLine(Republic.Line, Offset(x, y), Offset(x + 8.dp.toPx(), y), 1.dp.toPx()) }
}.padding(start = (depth * 20).dp)) { content() }

/** What somebody wrote. The own words stand on the right on a warm ground, the others on the left on graphite, with one corner that points to the writer. */
@Composable
fun Bubble(mine: Boolean, modifier: Modifier = Modifier, first: Boolean = true, color: Color = if (mine) Republic.BlueDim else Republic.Raised, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.clip(RoundedCornerShape(topStart = if (!mine && first) 3.dp else 14.dp, topEnd = if (mine && first) 3.dp else 14.dp, bottomEnd = 14.dp, bottomStart = 14.dp)).background(color).padding(horizontal = 14.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(Os.xs), content = content)

/** The day between two messages. */
@Composable
fun DayMark(text: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(vertical = Os.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
    Box(Modifier.weight(1f).height(0.75.dp).background(Republic.Hairline)); Text(text, style = MaterialTheme.typography.labelMedium, color = Republic.Metal); Box(Modifier.weight(1f).height(0.75.dp).background(Republic.Hairline)) }

/** A small dot with a word beside a name: here, busy, away. */
@Composable
fun Presence(text: String, tint: Color, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(7.dp).background(tint, CircleShape)); Text(text, style = Os.note, color = tint, maxLines = 2, overflow = TextOverflow.Ellipsis) }

package ascendancy.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * RepublicOS 6. The names say what something means, not what it looks like. A screen asks for [Os.warning], never for amber.
 * The values come from [Republic], so one change reaches the whole game. See docs/REPUBLICOS_6_DESIGN_SYSTEM.md.
 */
object Os {
    // Surfaces, from the back to the front
    val ground = Republic.Oled
    val panel = Republic.Base
    val raised = Republic.Raised
    val line = Republic.Hairline

    // Text
    val text = Republic.Paper
    val quiet = Republic.Muted
    val faint = Republic.Subtle

    // Meaning
    val action: Color get() = Republic.Blue
    val metal = Republic.Metal
    val good = Republic.Mint
    val warning = Republic.Amber
    val danger = Republic.Red
    val locked = Republic.Subtle

    // Distances. Nothing in between.
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val edge = Republic.Inset

    /** Smallest size of anything that can be touched. */
    val touch = 48.dp

    // Motion in milliseconds. Everything goes through republicMotion, which honors the system and the game setting.
    const val QUICK = 120
    const val NORMAL = 180
    const val CALM = 240

    /** Upper case is reserved for the small label above a section. */
    val label: TextStyle @Composable get() = MaterialTheme.typography.labelSmall
    val title: TextStyle @Composable get() = MaterialTheme.typography.titleMedium
    val body: TextStyle @Composable get() = MaterialTheme.typography.bodyMedium
    val note: TextStyle @Composable get() = MaterialTheme.typography.bodySmall

    /** Percent values of the simulation in three steps. Always shown together with the number. */
    fun condition(value: Int): Color = when { value >= 70 -> good; value >= 40 -> warning; else -> danger }
}

/** One sub navigation per area. Never two rows of tabs above each other. */
@Composable
fun SubNavigation(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) =
    ScrollableTabs(options, selected, onSelect, modifier)

/**
 * Bars with a fixed number of places. Their labels grow with the type size up to a quarter, like the bars of Android itself.
 * Beyond that five words no longer fit side by side and would break in the middle. The pages below grow without a limit.
 */
@Composable
fun BarType(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f)), content = content)
}

/** With very large type, things that usually stand side by side are placed below each other. */
@Composable
fun largeType() = LocalDensity.current.fontScale > 1.45f

/** Heading of a section, with at most one action on the right. */
@Composable
fun OsSection(title: String, modifier: Modifier = Modifier, note: String? = null, action: String? = null, onAction: () -> Unit = {}) = Row(
    modifier.fillMaxWidth().padding(top = Os.xs).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s),
) {
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
    SectionMark()
    Column(Modifier.weight(1f)) { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = Os.text); if (large && note != null) Text(note, style = Os.note, color = Os.quiet) }
    if (!large && note != null) Text(note, style = Os.note, color = Os.quiet)
    if (action != null) TextButton(onAction, Modifier.heightIn(min = Os.touch)) { Text(action) }
}

/** Three or four figures without boxes around them. */
@Composable
fun KeyFigures(figures: List<Triple<String, String, Color>>, modifier: Modifier = Modifier) = Instruments(figures, modifier)

/**
 * A line in a list of many. [lead] is a picture or an emblem, [value] the one figure that matters, [state] a short word with a meaning color.
 * Lists use lines and hairlines. Cards are for single things that stand on their own.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OsRow(
    title: String, note: String, modifier: Modifier = Modifier, value: String? = null, state: String? = null, tint: Color = Os.quiet, lines: Int = 2,
    chosen: Boolean? = null, onHold: (() -> Unit)? = null, lead: @Composable (() -> Unit)? = null, onClick: () -> Unit,
) {
    val large = largeType()
    Row(
        modifier.fillMaxWidth().background(if (chosen == true) Republic.BlueDim else Color.Transparent)
            .drawBehind { if (chosen == true) drawRect(Republic.Blue, size = Size(2.5.dp.toPx(), size.height)) }
            .combinedClickable(role = if (chosen == null) Role.Button else Role.Checkbox, onLongClick = onHold, onClick = onClick)
            .semantics { if (chosen != null) { selected = chosen; stateDescription = if (chosen) "Ausgewählt" else "Nicht ausgewählt" } }
            .heightIn(min = 60.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m),
    ) {
        if (chosen != null) Icon(if (chosen) Glyphs.Check else Glyphs.Add, null, Modifier.size(20.dp), tint = if (chosen) Os.action else Os.faint)
        lead?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Os.text, maxLines = if (large) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            Text(note, style = Os.note, color = Os.quiet, maxLines = if (large) Int.MAX_VALUE else lines, overflow = TextOverflow.Ellipsis)
            if (large && value != null) Text(value, style = MaterialTheme.typography.titleSmall, color = Os.text)
            if (large && state != null) Text(state, style = Os.note, color = tint)
        }
        if (!large && (value != null || state != null)) Column(Modifier.widthIn(max = 132.dp), horizontalAlignment = Alignment.End) {
            if (value != null) Text(value, style = MaterialTheme.typography.titleMedium, color = Os.text, textAlign = TextAlign.End)
            if (state != null) Text(state, style = Os.note, color = tint, textAlign = TextAlign.End)
        }
    }
    RepublicHairline()
}

/** Progressive disclosure: the summary is always visible, the rest on demand. The state survives tab changes and rotation. */
@Composable
fun Disclosure(title: String, summary: String?, tag: String, modifier: Modifier = Modifier, open: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(tag) { mutableStateOf(open) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.semantics { stateDescription = if (expanded) "Aufgeklappt" else "Eingeklappt" }
                .testTag(tag).heightIn(min = 52.dp).padding(vertical = Os.s),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Os.title, color = Os.text)
                if (summary != null) Text(summary, style = Os.note, color = Os.quiet, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Glyphs.ExpandMore, null, Modifier.size(20.dp).rotate(if (expanded) 180f else 0f), tint = Os.quiet)
        }
        AnimatedVisibility(expanded, enter = expandVertically(republicMotion(Os.NORMAL)) + fadeIn(republicMotion(Os.QUICK)), exit = shrinkVertically(republicMotion(Os.NORMAL)) + fadeOut(republicMotion(Os.QUICK))) {
            Column(Modifier.fillMaxWidth().padding(bottom = Os.m), verticalArrangement = Arrangement.spacedBy(Os.s), content = content)
        }
        RepublicHairline()
    }
}

/** Search, filter and order of a long list in one compact block. */
@Composable
fun ListTools(
    query: String, onQuery: (String) -> Unit, placeholder: String, filters: List<String>, filter: String, onFilter: (String) -> Unit,
    sorts: List<String> = emptyList(), sort: String = "", onSort: (String) -> Unit = {}, modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Os.s), verticalAlignment = Alignment.CenterVertically) {
            PremiumTextField(query, onQuery, placeholder, Modifier.weight(1f).testTag("list_search"), Glyphs.Search)
            if (sorts.isNotEmpty()) Box {
                TextButton({ menu = true }, Modifier.heightIn(min = Os.touch).testTag("list_sort")) { Icon(Glyphs.Filter, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(sort) }
                DropdownMenu(menu, { menu = false }, containerColor = Os.raised) {
                    sorts.forEach { DropdownMenuItem({ Text(it, color = if (it == sort) Os.action else Os.text) }, { onSort(it); menu = false }, Modifier.testTag("sort_$it")) }
                }
            }
        }
        if (filters.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            filters.forEach { PremiumFilterChip(it, it == filter, { onFilter(it) }, Modifier.testTag("filter_$it")) }
        }
    }
}

/** A short word with a shape. Color alone never carries the meaning. */
@Composable
fun StateMark(text: String, tint: Color, icon: ImageVector, modifier: Modifier = Modifier) = Row(
    modifier.clip(Republic.SmallCorner).background(tint.copy(alpha = 0.12f)).padding(horizontal = Os.s, vertical = Os.xs),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    Icon(icon, null, Modifier.size(14.dp), tint = tint)
    Text(text, style = MaterialTheme.typography.labelMedium, color = tint)
}

/** An entry of a log: when, and what. Reads from the left like any other sentence. */
@Composable
fun LogLine(time: String, text: String, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().padding(vertical = Os.xs)) {
    Text(time, style = Os.note, color = Os.quiet)
    Text(text, style = Os.body, color = Os.text)
}

/** Label on the left, value on the right. Wraps instead of cutting either of them. */
@Composable
fun FactLine(label: String, value: String, modifier: Modifier = Modifier, tint: Color = Os.text) = Row(
    modifier.fillMaxWidth().heightIn(min = 30.dp), horizontalArrangement = Arrangement.spacedBy(Os.l), verticalAlignment = Alignment.CenterVertically,
) {
    Text(label, Modifier.weight(1f), style = Os.body, color = Os.quiet)
    Text(value, Modifier.weight(1.3f), style = Os.body, color = tint, textAlign = TextAlign.End)
}

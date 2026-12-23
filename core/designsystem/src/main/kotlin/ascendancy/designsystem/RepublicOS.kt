package ascendancy.designsystem

import android.animation.ValueAnimator
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Central tokens. Since 1.1.0: graphite with a trace of blue, warm white, sand for everything that can be touched, bronze for rank and sections. */
object Republic {
    // Surfaces & Depth
    val Oled = Color(0xFF0B0D10)
    /** The room behind the pages. Pictures fade into it. */
    val Ground = Color(0xFF101318)
    val Base = Color(0xFF181C22)
    val Raised = Color(0xFF22272F)
    val Elevated = Color(0xFF303741)
    val Glass = Color(0xE6111419)
    val Hairline = Color(0xFF272D36)
    val Line = Color(0xFF3D4550)
    /** Upper edge of a raised surface, where the light falls. */
    val Edge = Color(0xFF48515D)

    // Ink & Contrast
    val Paper = Color(0xFFF5F2EB)
    val Muted = Color(0xFFBFC0BD)
    val Subtle = Color(0xFFA0A4A6)

    // Accents & Status (WCAG-AA verified on OLED & Base)
    /** Everything that can be touched or is selected. Follows [Accent], sand for the Republic. The name is from the time when it was blue. */
    val Blue: Color get() = accentState.value.color
    val BlueDim: Color get() = accentState.value.dim
    /** The Republic on the map and the own units in a battle. Never changes with the player's side and never means that something can be touched. */
    val Navy = Color(0xFF86B2E6)
    /** Brass. Rank, office, section marks. Never a state and never the only sign of anything. */
    val Metal = Color(0xFFB99D74)
    val MetalDim = Color(0xFF2B251C)
    val Crimson = Color(0xFFD97078)
    val Mint = Color(0xFF93CFA9)
    val MintDim = Color(0xFF1D3227)
    val Amber = Color(0xFFF29C5E)
    val AmberDim = Color(0xFF3A2616)
    val Red = Color(0xFFF2A2A2)
    val RedDim = Color(0xFF3A2024)
    val Neutral = Color(0xFFCBBCA7)
    /** Warm personal/partnership accent — never a combat or system state. */
    val Rose = Color(0xFFE09CC0)
    /** Periwinkle used for intelligence, personnel records and the respect axis. Same value as before, now a token. */
    val Periwinkle = Color(0xFF9FAFE0)
    /** Violet used for creative-mode marks and the Techno Union. Same value as before, now a token. */
    val Violet = Color(0xFFC5A3E8)
    /** Brass used for the High Command organisation accent. Same value as before, now a token. */
    val HighCommandBrass = Color(0xFFE6C27A)
    /** Teal used for the Jedi service track. Same value as before, now a token. */
    val JediTeal = Color(0xFF7AD7C6)
    /** Tactical hardpoint category colours. Same values as before, now tokens. */
    val HardpointHeavy = Color(0xFFF2B857)
    val HardpointMedium = Color(0xFFE68A4A)
    val HardpointPointDefense = Color(0xFF5EE0A8)
    val HardpointIon = Color(0xFFA99CFF)
    val HardpointTorpedo = Color(0xFFFF6E6E)
    val HardpointIonCore = Color(0xFFE0DCFF)

    // Geometry & Rhythm (4/8dp grid)
    val Inset = 18.dp
    val Gap = 16.dp
    val SmallGap = 8.dp
    val Corner = RoundedCornerShape(6.dp)
    val LargeCorner = RoundedCornerShape(12.dp)
    val SmallCorner = RoundedCornerShape(5.dp)
    /** The shape of this game: one cut corner. Only for [plate] and the buttons, which draw it without changing the area that can be touched. */
    val Plate: Shape = PlateShape(14.dp, 6.dp)
    val SmallPlate: Shape = PlateShape(9.dp, 5.dp)
    val Pill = RoundedCornerShape(50)

    val TimeStyle = TextStyle(fontFamily = RepublicFont, fontFeatureSettings = "tnum")
}

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
    TextStyle(
        fontFamily = RepublicFont,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = tracking.sp,
        fontFeatureSettings = "tnum",
        // Long German words are divided where a dictionary would do it, not wherever the line happens to end.
        hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
        localeList = androidx.compose.ui.text.intl.LocaleList("de"),
    )

private val republicType = Typography(
    displayLarge = type(46, 48, FontWeight.Light, -1.4),
    displayMedium = type(34, 39, FontWeight.Light, -0.6),
    headlineLarge = type(30, 35, FontWeight.Light, -0.3),
    headlineMedium = type(24, 29, FontWeight.Normal, -0.2),
    headlineSmall = type(20, 25, FontWeight.SemiBold, -0.1),
    titleLarge = type(19, 24, FontWeight.SemiBold),
    titleMedium = type(16, 22, FontWeight.SemiBold),
    titleSmall = type(14, 19, FontWeight.SemiBold),
    bodyLarge = type(16, 24),
    bodyMedium = type(14, 21),
    bodySmall = type(12, 18),
    labelLarge = type(14, 19, FontWeight.SemiBold),
    labelMedium = type(12, 17, FontWeight.Medium),
    labelSmall = type(12, 16, FontWeight.SemiBold, 0.6),
)

private fun republicColors() = darkColorScheme(
    primary = Republic.Blue,
    onPrimary = Republic.Oled,
    primaryContainer = Republic.BlueDim,
    onPrimaryContainer = Republic.Paper,
    secondary = Republic.Mint,
    onSecondary = Republic.Oled,
    secondaryContainer = Republic.Raised,
    onSecondaryContainer = Republic.Paper,
    tertiary = Republic.Amber,
    onTertiary = Republic.Oled,
    background = Republic.Oled,
    onBackground = Republic.Paper,
    surface = Republic.Base,
    onSurface = Republic.Paper,
    surfaceVariant = Republic.Raised,
    onSurfaceVariant = Republic.Muted,
    surfaceContainer = Republic.Base,
    surfaceContainerHigh = Republic.Raised,
    outline = Republic.Line,
    outlineVariant = Republic.Hairline,
    error = Republic.Red,
    onError = Republic.Oled,
)

/** With large type long German words no longer fit a line. They are then divided by syllables and not somewhere in the middle. */
private val largeType = republicType.run {
    fun androidx.compose.ui.text.TextStyle.divided() = copy(hyphens = androidx.compose.ui.text.style.Hyphens.Auto, localeList = androidx.compose.ui.text.intl.LocaleList("de-DE"))
    copy(displayLarge.divided(), displayMedium.divided(), displaySmall.divided(), headlineLarge.divided(), headlineMedium.divided(), headlineSmall.divided(), titleLarge.divided(), titleMedium.divided(), titleSmall.divided(),
        bodyLarge.divided(), bodyMedium.divided(), bodySmall.divided(), labelLarge.divided(), labelMedium.divided(), labelSmall.divided())
}

@Composable
fun RepublicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = remember(accentState.value) { republicColors() },
        typography = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.25f) largeType else republicType,
        shapes = Shapes(
            small = Republic.Corner,
            medium = Republic.Corner,
            large = Republic.LargeCorner,
            extraLarge = RoundedCornerShape(24.dp),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Republic.Paper, content = content)
    }
}

@Composable
fun Eyebrow(text: String, color: Color = Republic.Blue, modifier: Modifier = Modifier) {
    Overline(text, color, modifier)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
}

@Composable
fun Caption(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Republic.Muted,
    maxLines: Int = Int.MAX_VALUE,
) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun RepublicHairline(modifier: Modifier = Modifier, color: Color = Republic.Hairline) {
    HorizontalDivider(modifier = modifier, thickness = 0.75.dp, color = color)
}

@Composable
fun StatusText(text: String, color: Color = Republic.Mint, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            Modifier.size(8.dp).background(color.copy(alpha = 0.24f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(5.dp).background(color, CircleShape))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
fun StatusBadge(
    text: String,
    color: Color = Republic.Mint,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(Republic.Pill)
            .background(Republic.Oled.copy(alpha = 0.78f))
            .background(color.copy(alpha = 0.16f))
            .border(0.75.dp, color.copy(alpha = 0.45f), Republic.Pill)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun RepublicSectionHeader(
    title: String,
    eyebrow: String? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    // A second title above the first says nothing new. Only a count is worth the space, and it stands on the right.
    val note = eyebrow?.takeIf { text -> text.any(Char::isDigit) }?.let(::calm)
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionMark()
        SectionTitle(title, Modifier.weight(1f))
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
        trailing?.invoke()
    }
}

/** "3 STATIONEN" was written in capitals for the old label. As a note it reads like ordinary text. */
private fun calm(text: String) = text.split(' ').joinToString(" ") { word ->
    if (word.length < 4 || word != word.uppercase()) word else word.lowercase().let { if (it in setOf("aktiv", "direkte", "schematische")) it else it.replaceFirstChar(Char::uppercase) }
}

@Composable
fun RepublicProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = Republic.Blue,
    trackColor: Color = Republic.Elevated,
    height: Dp = 6.dp,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = republicMotion(240),
        label = "RepublicProgress",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(Republic.Pill)
            .background(trackColor),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated)
                .clip(Republic.Pill)
                .background(
                    Brush.horizontalGradient(
                        listOf(color.copy(alpha = 0.82f), color),
                    ),
                ),
        )
    }
}

@Composable
fun SegmentedTabs(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(Republic.SmallCorner)
            .background(Republic.Oled)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) Republic.Raised else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) Republic.Paper else Republic.Muted,

                )
            }
        }
    }
}

@Composable
fun PrimaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    PremiumPrimaryButton(
        label = label,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        disabledReason = disabledReason,
    )
}

@Composable
fun SecondaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    disabledReason: String? = null,
) {
    PremiumSecondaryButton(
        label = label,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        disabledReason = disabledReason,
    )
}

@Composable
fun RepublicPanel(
    modifier: Modifier = Modifier,
    color: Color = Republic.Base,
    shape: Shape = Republic.Plate,
    border: Boolean = false,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides Republic.Paper) {
        Column(
            modifier = modifier.plate(color, shape, if (border) Republic.Line else Republic.Edge).padding(padding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RepublicRow(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = Republic.Blue,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
) {
    val interactive = when {
        onClick != null && onLongClick != null -> Modifier.combinedClickable(
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        )
        onClick != null -> Modifier.clickable(role = Role.Button, onClick = onClick)
        onLongClick != null -> Modifier.combinedClickable(
            role = Role.Button,
            onClick = {},
            onLongClick = onLongClick,
        )
        else -> Modifier
    }
    Row(
        modifier
            .fillMaxWidth()
            .then(interactive)
            .heightIn(min = 54.dp)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        } else if (icon != null) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(Republic.SmallCorner)
                    .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.2f), tint.copy(alpha = 0.07f)))),
                Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(19.dp), tint)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
            if (subtitle != null) Caption(subtitle)
        }
        trailing?.invoke()
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    RepublicPanel(modifier.fillMaxWidth(), color = Republic.Base) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Republic.Raised),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(21.dp), tint = Republic.Muted)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption(body)
            }
        }
        action?.invoke()
    }
}

@Composable
fun <T> republicMotion(duration: Int = 220): FiniteAnimationSpec<T> =
    if (!ValueAnimator.areAnimatorsEnabled() || !LocalRepublicMotionEnabled.current) snap() else tween(duration)

/**
 * Tabs that are always readable as a whole. One line where the words fit, two or three equal columns where they do not.
 * Only lists with more than six entries, such as filters, still scroll sideways.
 */
@Composable
fun ScrollableTabs(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Share the width equally so that every tab is fully visible instead of being cut at the screen edge. */
    fit: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val large = MaterialTheme.typography.labelLarge
    // One line is worth a slightly smaller word. Below twelve it would no longer be easy to read, then a second row is better.
    val tries = remember(large, fit) { listOf(large to if (fit) 4.dp else 8.dp, large.copy(fontSize = 13.sp, letterSpacing = 0.sp) to 4.dp, large.copy(fontSize = 12.sp, letterSpacing = 0.sp) to 3.dp) }
    @Composable fun tab(option: String, slot: Modifier, labelStyle: TextStyle, pad: androidx.compose.ui.unit.Dp) {
        val active = option == selected
        Box(
            modifier = slot
                .heightIn(min = 48.dp)
                .drawBehind {
                    if (active) {
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Republic.Blue.copy(alpha = 0.13f))))
                        drawRect(Republic.Blue, Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
                    }
                }
                .selectable(selected = active, role = Role.Tab) { onSelect(option) }
                .padding(horizontal = pad, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = option, style = labelStyle, color = if (active) Republic.Paper else Republic.Muted, maxLines = 1, softWrap = false)
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = with(density) { 2.dp.toPx() }
        // A short word still gets a finger's width.
        val least = with(density) { 40.dp.toPx() }
        val room = with(density) { maxWidth.toPx() }
        fun widths(style: TextStyle, pad: androidx.compose.ui.unit.Dp) = options.map { (measurer.measure(it, style, softWrap = false, maxLines = 1).size.width + with(density) { (pad * 2).toPx() }).coerceAtLeast(least) }
        val (labelStyle, pad) = remember(options, tries, density, room) { tries.firstOrNull { (style, pad) -> widths(style, pad).sum() + gap * (options.size - 1) <= room } ?: tries[0] }
        val widths = remember(options, labelStyle, pad, density) { widths(labelStyle, pad) }
        val single = widths.sum() + gap * (options.size - 1) <= room
        val columns = if (single || options.size > 6) options.size else ((options.size + 1) / 2 downTo 2).firstOrNull { widths.max() * it + gap * (it - 1) <= room } ?: 1
        when {
            // Few words are not stretched across the page.
            single -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) { options.forEachIndexed { i, option -> tab(option, if (fit || options.size > 3) Modifier.weight(widths[i]) else Modifier, labelStyle, pad) } }
            // Rows of one word each would push the page away. Then it is better to swipe.
            options.size > 6 || columns == 1 -> Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) { options.forEach { tab(it, Modifier, labelStyle, pad) } }
            else -> Column(Modifier.fillMaxWidth()) {
                options.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        row.forEach { tab(it, Modifier.weight(1f), labelStyle, pad) }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/**
 * Borderless high-density metric strip with vertical hairline separators — reduces nested card noise.
 */
@Composable
fun CompactMetricStrip(
    items: List<Triple<String, String, Color>>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, (label, value, tint) ->
            if (index > 0) {
                Box(
                    Modifier
                        .width(0.75.dp)
                        .height(30.dp)
                        .background(Republic.Hairline),
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp),
                    color = Republic.Muted,

                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = tint,

                )
            }
        }
    }
}

/**
 * Authentic Galactic Republic officer rank plaque displaying rank pips by career track & level.
 */
@Composable
fun RankPlaque(
    level: Int,
    trackColor: Color,
    rankLabel: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val pips = level.coerceIn(1, 6)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Republic.Oled.copy(alpha = 0.85f))
            .border(0.75.dp, trackColor.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .padding(horizontal = if (compact) 7.dp else 9.dp, vertical = if (compact) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(pips) { idx ->
                val pipColor = if (idx < 3) trackColor else Republic.Amber
                Box(
                    Modifier
                        .size(width = if (compact) 4.dp else 5.dp, height = if (compact) 9.dp else 11.dp)
                        .clip(RoundedCornerShape(1.5.dp))
                        .background(pipColor),
                )
            }
        }
        Text(
            text = rankLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Republic.Paper,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Horizontal skill bar with tabular numeric readout, strength highlight, mechanical subtitle,
 * and optional comparison delta against the player character.
 */
@Composable
fun SkillBarRow(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    maxValue: Int = 100,
    detail: String? = null,
    comparisonValue: Int? = null,
    accent: Color = Republic.Blue,
    highlightThreshold: Int = 70,
) {
    val strong = value >= highlightThreshold
    val barColor = when {
        value >= 80 -> Republic.Mint
        strong -> accent
        value >= 45 -> Republic.Blue.copy(alpha = 0.82f)
        else -> Republic.Muted
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                if (strong) {
                    Icon(Glyphs.Star, "Stärke", Modifier.size(13.dp), tint = barColor)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (comparisonValue != null) {
                    val delta = value - comparisonValue
                    val deltaColor = when {
                        delta > 0 -> Republic.Mint
                        delta < 0 -> Republic.Amber
                        else -> Republic.Subtle
                    }
                    Text(
                        text = if (delta > 0) "+$delta" else "$delta",
                        style = MaterialTheme.typography.labelSmall,
                        color = deltaColor,
                    )
                }
                Text(
                    text = "$value",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (strong) barColor else Republic.Paper,
                )
                Text(
                    text = "/ $maxValue",
                    style = MaterialTheme.typography.labelSmall,
                    color = Republic.Subtle,
                )
            }
        }
        Box(Modifier.fillMaxWidth()) {
            RepublicProgressBar(
                progress = value.toFloat() / maxValue.coerceAtLeast(1).toFloat(),
                color = barColor,
                trackColor = Republic.Raised,
                height = 6.dp,
            )
            if (comparisonValue != null) {
                val fraction = (comparisonValue.toFloat() / maxValue.coerceAtLeast(1).toFloat()).coerceIn(0.02f, 0.98f)
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(Modifier.width(2.dp).height(8.dp).background(Republic.Paper.copy(alpha = 0.85f)))
                }
            }
        }
        if (detail != null) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Republic.Subtle)
        }
    }
}

/** Compact dynamic vital/state indicator for character condition (health, morale, stress, etc.). */
@Composable
fun VitalGaugeTile(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    inverted: Boolean = false,
    suffix: String = "",
) {
    val quality = if (inverted) 100 - value else value
    val tint = when {
        quality >= 75 -> Republic.Mint
        quality >= 45 -> Republic.Amber
        else -> Republic.Red
    }
    Column(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$value$suffix", style = MaterialTheme.typography.labelLarge, color = tint)
        }
        RepublicProgressBar(progress = value / 100f, color = tint, trackColor = Republic.Raised, height = 4.dp)
    }
}

/** Dual-direction relationship metric bar separating player attitude from NPC attitude. */
@Composable
fun RelationshipAxisBar(
    label: String,
    ownValue: Int,
    incomingValue: Int,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = Republic.Paper)
            Text(
                "→ $ownValue   ← $incomingValue",
                style = MaterialTheme.typography.labelSmall,
                color = Republic.Muted,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RepublicProgressBar(
                progress = ownValue / 100f,
                modifier = Modifier.weight(1f),
                color = accent,
                trackColor = Republic.Raised,
                height = 5.dp,
            )
            RepublicProgressBar(
                progress = incomingValue / 100f,
                modifier = Modifier.weight(1f),
                color = accent.copy(alpha = 0.62f),
                trackColor = Republic.Raised,
                height = 5.dp,
            )
        }
    }
}

/** Visual checklist item for promotion & appointment prerequisites. */
@Composable
fun RequirementCheckRow(
    label: String,
    detail: String,
    met: Boolean,
    modifier: Modifier = Modifier,
) {
    val tint = if (met) Republic.Mint else Republic.Amber
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f))
                .border(0.75.dp, tint.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (met) Glyphs.Check else Glyphs.WarningAmber,
                if (met) "Erfüllt" else "Offen",
                Modifier.size(13.dp),
                tint = tint,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (met) Republic.Muted else Republic.Amber)
        }
    }
}

/** Interactive vertical timeline row for career progression and galaxy chronicle. */
@Composable
fun TimelineEntryRow(
    date: String,
    category: String,
    categoryColor: Color,
    title: String,
    subtitle: String?,
    isLast: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interactive = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
    Row(
        modifier = modifier.fillMaxWidth().then(interactive).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.width(16.dp).padding(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(categoryColor.copy(alpha = 0.25f))
                    .border(1.5.dp, categoryColor, CircleShape),
            )
            if (!isLast) {
                Box(
                    Modifier
                        .padding(top = 4.dp)
                        .width(1.5.dp)
                        .height(44.dp)
                        .background(Republic.Hairline),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f).padding(bottom = if (isLast) 2.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    category.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                    color = categoryColor,
                )
                Text(date, style = MaterialTheme.typography.bodySmall, color = Republic.Subtle)
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
            if (!subtitle.isNullOrBlank()) {
                Caption(subtitle, maxLines = 2)
            }
            trailing?.invoke()
        }
    }
}

/** Compact toolbar pill for Galaxy Map 3.0 fullscreen controls & contextual actions. */
@Composable
fun CompactIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    active: Boolean = false,
    accent: Color = Republic.Blue,
) {
    Surface(
        onClick = onClick,
        shape = Republic.Pill,
        color = if (active) accent.copy(alpha = 0.22f) else Republic.Glass,
        border = BorderStroke(0.75.dp, if (active) accent.copy(alpha = 0.72f) else Republic.Line.copy(alpha = 0.8f)),
        modifier = modifier.heightIn(min = 40.dp),
    ) {
        Row(
            Modifier.padding(horizontal = if (label == null) 10.dp else 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription, Modifier.size(17.dp), tint = if (active) accent else Republic.Paper)
            if (label != null) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (active) accent else Republic.Paper,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}


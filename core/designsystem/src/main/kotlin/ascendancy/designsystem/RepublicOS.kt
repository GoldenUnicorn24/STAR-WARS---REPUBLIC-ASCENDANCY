package ascendancy.designsystem

import android.animation.ValueAnimator
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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

/** RepublicOS 2.0 central design tokens — OLED obsidian depth, refined titanium typography, controlled contrast. */
object Republic {
    // Surfaces & Depth
    val Oled = Color(0xFF080B11)
    val Base = Color(0xFF101620)
    val Raised = Color(0xFF182231)
    val Elevated = Color(0xFF1F2D41)
    val Glass = Color(0xD90E141E)
    val Hairline = Color(0xFF202C3D)
    val Line = Color(0xFF2C394C)

    // Ink & Contrast
    val Paper = Color(0xFFF2F5FA)
    val Muted = Color(0xFFAAB7CA)
    val Subtle = Color(0xFF7B8BA3)

    // Accents & Status (WCAG-AA verified on OLED & Base)
    val Blue = Color(0xFF79A9E9)
    val BlueDim = Color(0xFF1A2D46)
    val Crimson = Color(0xFFD97078)
    val Mint = Color(0xFF8FD2B1)
    val MintDim = Color(0xFF18312B)
    val Amber = Color(0xFFF1BC80)
    val AmberDim = Color(0xFF332619)
    val Red = Color(0xFFF2A2A2)
    val RedDim = Color(0xFF361D22)
    val Neutral = Color(0xFFCBBCA7)

    // Geometry & Rhythm (4/8dp grid)
    val Inset = 18.dp
    val Gap = 16.dp
    val SmallGap = 8.dp
    val Corner = RoundedCornerShape(16.dp)
    val LargeCorner = RoundedCornerShape(20.dp)
    val SmallCorner = RoundedCornerShape(12.dp)
    val Pill = RoundedCornerShape(50)

    val TimeStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontFeatureSettings = "tnum")
}

private fun type(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
    TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = tracking.sp,
        fontFeatureSettings = "tnum",
    )

private val republicType = Typography(
    displayLarge = type(46, 48, FontWeight.Light, -1.4),
    displayMedium = type(32, 37, FontWeight.SemiBold, -0.7),
    headlineLarge = type(26, 31, FontWeight.SemiBold, -0.4),
    headlineMedium = type(22, 27, FontWeight.SemiBold, -0.25),
    headlineSmall = type(19, 24, FontWeight.SemiBold, -0.15),
    titleLarge = type(19, 24, FontWeight.Medium),
    titleMedium = type(16, 22, FontWeight.SemiBold),
    titleSmall = type(14, 19, FontWeight.SemiBold),
    bodyLarge = type(16, 24),
    bodyMedium = type(14, 21),
    bodySmall = type(12, 18),
    labelLarge = type(14, 19, FontWeight.SemiBold),
    labelMedium = type(12, 17, FontWeight.Medium),
    labelSmall = type(11, 15, FontWeight.SemiBold, 0.9),
)

private val republicColors = darkColorScheme(
    primary = Republic.Blue,
    onPrimary = Republic.Oled,
    primaryContainer = Color(0xFF1D3350),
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

@Composable
fun RepublicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = republicColors,
        typography = republicType,
        shapes = Shapes(
            small = Republic.SmallCorner,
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
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.75.sp),
        color = color,
    )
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
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (eyebrow != null) Eyebrow(eyebrow, Republic.Muted)
            SectionTitle(title)
        }
        trailing?.invoke()
    }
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
            .background(Republic.Oled.copy(alpha = 0.65f))
            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 50.dp),
        enabled = enabled,
        shape = Republic.SmallCorner,
        colors = ButtonDefaults.buttonColors(
            containerColor = Republic.Blue,
            contentColor = Republic.Oled,
            disabledContainerColor = Republic.Raised,
            disabledContentColor = Republic.Subtle,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
    ) {
        icon?.let {
            Icon(it, null, Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 50.dp),
        enabled = enabled,
        shape = Republic.SmallCorner,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Republic.Base.copy(alpha = 0.72f),
            contentColor = Republic.Paper,
            disabledContentColor = Republic.Subtle,
        ),
        border = BorderStroke(1.dp, if (enabled) Republic.Line else Republic.Hairline),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        icon?.let {
            Icon(it, null, Modifier.size(18.dp), tint = if (enabled) Republic.Blue else Republic.Subtle)
            Spacer(Modifier.width(9.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun RepublicPanel(
    modifier: Modifier = Modifier,
    color: Color = Republic.Base,
    shape: Shape = Republic.Corner,
    border: Boolean = true,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = color,
        border = if (border) BorderStroke(0.75.dp, Republic.Hairline) else null,
    ) {
        Column(
            modifier = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun RepublicRow(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color = Republic.Blue,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
) {
    val interactive = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)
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
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint.copy(alpha = 0.12f)),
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
    if (!ValueAnimator.areAnimatorsEnabled()) snap() else tween(duration)

/**
 * Single-row horizontally scrollable tab strip — eliminates multi-row wrapping on 360dp displays
 * and elevated system font sizes while preserving 44dp+ touch targets.
 */
@Composable
fun ScrollableTabs(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .clip(Republic.SmallCorner)
            .background(Republic.Oled.copy(alpha = 0.72f))
            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) Republic.Raised else Color.Transparent)
                    .border(
                        width = if (active) 0.75.dp else 0.dp,
                        color = if (active) Republic.Blue.copy(alpha = 0.45f) else Color.Transparent,
                        shape = RoundedCornerShape(9.dp),
                    )
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .padding(horizontal = 13.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) Republic.Paper else Republic.Muted,
                    maxLines = 1,
                    softWrap = false,
                )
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
            .clip(Republic.SmallCorner)
            .background(Republic.Base)
            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
            .padding(vertical = 11.dp, horizontal = 8.dp),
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
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp),
                    color = Republic.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
            .clip(Republic.SmallCorner)
            .background(Republic.Oled.copy(alpha = 0.6f))
            .border(0.75.dp, Republic.Hairline, Republic.SmallCorner)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                "Eigene $ownValue · Gegenüber $incomingValue",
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


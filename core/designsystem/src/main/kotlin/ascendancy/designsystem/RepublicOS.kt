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
import androidx.compose.foundation.layout.*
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

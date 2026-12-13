package ascendancy.designsystem

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.animation.ValueAnimator
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Republic {
    val Oled = Color(0xFF080B11)
    val Base = Color(0xFF101620)
    val Raised = Color(0xFF182231)
    val Line = Color(0xFF2C394C)
    val Paper = Color(0xFFF2F5FA)
    val Muted = Color(0xFFAAB7CA)
    val Blue = Color(0xFF79A9E9)
    val Mint = Color(0xFF8FD2B1)
    val Amber = Color(0xFFF1BC80)
    val Red = Color(0xFFF2A2A2)
    val Neutral = Color(0xFFCBBCA7)
    val Inset = 20.dp
    val Gap = 16.dp
    val SmallGap = 8.dp
    val Corner = RoundedCornerShape(16.dp)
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
    displayLarge = type(48, 48, FontWeight.Light, -1.6),
    displayMedium = type(34, 39, FontWeight.SemiBold, -0.8),
    headlineLarge = type(28, 33, FontWeight.SemiBold, -0.4),
    headlineMedium = type(24, 29, FontWeight.SemiBold, -0.3),
    headlineSmall = type(20, 25, FontWeight.SemiBold),
    titleLarge = type(20, 25, FontWeight.Medium),
    titleMedium = type(16, 22, FontWeight.SemiBold),
    titleSmall = type(14, 20, FontWeight.SemiBold),
    bodyLarge = type(16, 24),
    bodyMedium = type(14, 21),
    bodySmall = type(12, 18),
    labelLarge = type(14, 19, FontWeight.SemiBold),
    labelMedium = type(12, 17, FontWeight.Medium),
    labelSmall = type(11, 15, FontWeight.SemiBold, 0.8),
)

private val republicColors = darkColorScheme(
    primary = Republic.Blue,
    onPrimary = Republic.Oled,
    primaryContainer = Color(0xFF203755),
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
    outlineVariant = Republic.Line,
    error = Republic.Red,
    onError = Republic.Oled,
)

@Composable
fun RepublicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = republicColors,
        typography = republicType,
        shapes = Shapes(medium = Republic.Corner, large = Republic.Corner, extraLarge = RoundedCornerShape(24.dp)),
    ) {
        CompositionLocalProvider(LocalContentColor provides Republic.Paper, content = content)
    }
}

@Composable
fun Eyebrow(text: String, color: Color = Republic.Blue, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.65.sp), color = color)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.headlineSmall)
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = Republic.Muted) {
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
fun StatusText(text: String, color: Color = Republic.Mint, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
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
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = Republic.Corner,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
    ) {
        icon?.let { Icon(it, null, Modifier.size(19.dp)); Spacer(Modifier.width(10.dp)) }
        Text(label)
    }
}

@Composable
fun SecondaryAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick,
        modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = Republic.Corner,
        border = BorderStroke(1.dp, Republic.Line),
    ) { Text(label) }
}

@Composable
fun RepublicPanel(
    modifier: Modifier = Modifier,
    color: Color = Republic.Base,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier, shape = Republic.Corner, color = color) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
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
        modifier.fillMaxWidth().then(interactive).heightIn(min = 52.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        } else if (icon != null) {
            Box(Modifier.size(36.dp).background(Republic.Raised, RoundedCornerShape(10.dp)), Alignment.Center) {
                Icon(icon, null, Modifier.size(19.dp), tint)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Caption(subtitle)
        }
        trailing?.invoke()
    }
}

@Composable
fun <T> republicMotion(duration: Int = 200): FiniteAnimationSpec<T> =
    if (!ValueAnimator.areAnimatorsEnabled()) snap() else tween(duration)

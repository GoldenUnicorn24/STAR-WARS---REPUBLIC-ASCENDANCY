package ascendancy.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * RepublicOS 7. One typeface, one shape and one metal run through the whole game:
 * the typeface is Fira Sans (SIL Open Font License, see assets/licenses), the shape is the [PlateShape] with one cut corner,
 * the metal is a warm brass that marks rank, office and the beginning of a section, never a state.
 * Rules and examples: docs/V0.4.0_REPUBLICOS_7_DESIGN_SYSTEM.md.
 */
val RepublicFont = FontFamily(
    Font(R.font.fira_light, FontWeight.Light),
    Font(R.font.fira_regular, FontWeight.Normal),
    Font(R.font.fira_medium, FontWeight.Medium),
    Font(R.font.fira_semibold, FontWeight.SemiBold),
    Font(R.font.fira_bold, FontWeight.Bold),
)

/** The color of everything that can be touched. It follows the side the player lives on, states keep their own colors. */
enum class Accent(val color: Color, val dim: Color) {
    REPUBLIC(Color(0xFFE3BE8A), Color(0xFF362B1C)),
    SEPARATIST(Color(0xFF9DBBD4), Color(0xFF1F2C38)),
    JEDI(Color(0xFF95CDBB), Color(0xFF1B302B)),
    CIVIL(Color(0xFFD3C8B3), Color(0xFF2E2A22)),
}

internal val accentState = mutableStateOf(Accent.REPUBLIC)

/** Sets the accent for the running campaign. The menu before a campaign always shows the Republic. */
@Composable
fun ProvideAccent(accent: Accent) = LaunchedEffect(accent) { accentState.value = accent }

/** A rectangle with one cut corner at the lower right and soft remaining corners. The one shape of buttons, panels and pictures. */
class PlateShape(private val cut: Dp = 12.dp, private val radius: Dp = 5.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val c = cut.toPx().coerceAtMost(size.minDimension / 2); val r = radius.toPx().coerceAtMost(size.minDimension / 2)
        Outline.Generic(Path().apply {
            moveTo(r, 0f); lineTo(size.width - r, 0f)
            arcTo(Rect(size.width - 2 * r, 0f, size.width, 2 * r), -90f, 90f, false)
            lineTo(size.width, size.height - c); lineTo(size.width - c, size.height); lineTo(r, size.height)
            arcTo(Rect(0f, size.height - 2 * r, 2 * r, size.height), 90f, 90f, false)
            lineTo(0f, r); arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false); close()
        })
    }
    override fun equals(other: Any?) = other is PlateShape && cut == other.cut && radius == other.radius
    override fun hashCode() = cut.hashCode() * 31 + radius.hashCode()
}

/** The room behind every page: graphite that gets darker towards the hand, and one thin bronze horizon far above. Drawn once per size. */
fun Modifier.deck(): Modifier = drawWithCache {
    val room = Brush.verticalGradient(0f to Color(0xFF191D24), 0.2f to Republic.Ground, 0.7f to Republic.Ground, 1f to Republic.Oled)
    val warmth = Brush.radialGradient(listOf(Color(0x14C9A06A), Color.Transparent), Offset(size.width * 0.9f, 0f), size.width)
    val horizon = Stroke(0.75.dp.toPx())
    onDrawBehind {
        drawRect(room); drawRect(warmth)
        drawCircle(Republic.Metal.copy(alpha = 0.13f), size.width * 1.5f, Offset(size.width * 0.72f, -size.width * 1.16f), style = horizon)
    }
}

/** Cuts the drawing to a shape. Unlike clip it leaves the touch area a rectangle, so that no tap is lost on a cut corner. */
fun Modifier.cut(shape: Shape): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { when (outline) { is Outline.Generic -> addPath(outline.path); is Outline.Rounded -> addRoundRect(outline.roundRect); is Outline.Rectangle -> addRect(outline.rect) } }
    onDrawWithContent { clipPath(path) { this@onDrawWithContent.drawContent() } }
}

/** A raised surface: light falls from above, the upper edge catches it. */
fun Modifier.plate(color: Color = Republic.Base, shape: Shape = Republic.Plate, edge: Color = Republic.Edge): Modifier = cut(shape)
    .background(Brush.verticalGradient(listOf(lerp(color, Color(0xFF565D68), 0.12f), color)))
    .border(0.75.dp, Brush.verticalGradient(listOf(edge, Republic.Hairline.copy(alpha = 0.35f))), shape)

/** The short brass stroke in front of a section. */
@Composable
fun SectionMark(modifier: Modifier = Modifier) = Box(modifier.size(width = 3.dp, height = 17.dp).background(Republic.Metal, RoundedStroke))
private val RoundedStroke = androidx.compose.foundation.shape.RoundedCornerShape(1.dp)

/** Small caps line above a title. The only place for upper case. */
@Composable
fun Overline(text: String, color: Color = Republic.Metal, modifier: Modifier = Modifier) =
    // Shown in capitals, but read aloud and found as it was written.
    Text(text.uppercase(), modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = if (largeType()) 0.4.sp else 1.4.sp, hyphens = androidx.compose.ui.text.style.Hyphens.Auto), color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)

/** Lets a child of a padded list or column run to the edges of the screen. [top] is the padding above the first child. */
fun Modifier.bleed(side: Dp = Republic.Inset, top: Dp = 0.dp): Modifier = layout { child, limits ->
    val s = side.roundToPx(); val t = top.roundToPx()
    val placed = child.measure(limits.copy(minWidth = limits.maxWidth + 2 * s, maxWidth = limits.maxWidth + 2 * s))
    layout(limits.maxWidth, (placed.height - t).coerceAtLeast(0)) { placed.place(-s, -t) }
}

/** Darkens a picture just enough for text on its lower part and for marks on its upper edge. */
fun Modifier.veil(strength: Float = 1f): Modifier = background(Brush.verticalGradient(
    0f to Republic.Ground.copy(alpha = 0.38f * strength), 0.28f to Color.Transparent, 0.55f to Republic.Ground.copy(alpha = 0.5f * strength),
    0.82f to Republic.Ground.copy(alpha = 0.92f * strength), 1f to Republic.Ground.copy(alpha = strength)))

/**
 * The opening picture of a page. It runs to the edges of the screen and fades into the page, the name stands on the dark part.
 * [media] fills the stage, [lead] is a portrait or an emblem beside the name. Without a picture the stage is only as high as its text.
 */
@Composable
fun Stage(
    overline: String?, title: String, modifier: Modifier = Modifier, subtitle: String? = null, height: Dp = 248.dp, tint: Color = Republic.Metal,
    marks: @Composable (RowScope.() -> Unit)? = null, lead: (@Composable () -> Unit)? = null, media: @Composable (BoxScope.() -> Unit)? = null, below: @Composable (ColumnScope.() -> Unit)? = null,
) {
    // On a phone held sideways the picture must not push the page out of sight.
    val low = LocalConfiguration.current.screenHeightDp < 480
    Box(modifier.fillMaxWidth().heightIn(min = if (media == null) 0.dp else if (low) minOf(height, 128.dp) else height)) {
    if (media != null) {
        Box(Modifier.matchParentSize().clipToBounds(), content = media)
        Box(Modifier.matchParentSize().veil())
    }
    if (marks != null) Row(Modifier.align(Alignment.TopEnd).padding(top = Os.m, end = Republic.Inset), horizontalArrangement = Arrangement.spacedBy(Os.s), verticalAlignment = Alignment.CenterVertically, content = marks)
    Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = Republic.Inset, end = Republic.Inset, top = if (media == null) Os.m else if (low) 44.dp else 84.dp, bottom = Os.xs),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Os.m + 2.dp)) {
        lead?.invoke()
        // Large type climbs far up the picture. Then the words bring their own dark ground.
        Column(Modifier.weight(1f).then(if (media != null && largeType()) Modifier.background(Brush.verticalGradient(0f to Republic.Oled.copy(alpha = 0.72f), 1f to Republic.Oled.copy(alpha = 0.2f)), RoundedCornerShape(4.dp)).padding(horizontal = Os.xs) else Modifier), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (overline != null) Overline(overline, tint)
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
            below?.invoke(this)
        }
    }
}
}

/** Figures on an instrument: value above, name below, a thin tick between them. Breaks into two rows with large type. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Instruments(figures: List<Triple<String, String, Color>>, modifier: Modifier = Modifier) {
    val columns = if (largeType()) 2 else figures.size.coerceIn(1, 4)
    FlowRow(modifier.fillMaxWidth(), maxItemsInEachRow = columns, horizontalArrangement = Arrangement.spacedBy(Os.s), verticalArrangement = Arrangement.spacedBy(Os.m)) {
        figures.forEach { (label, value, tint) ->
            Column(Modifier.weight(1f).drawBehind {
                drawRoundRect(Brush.verticalGradient(listOf(Republic.Metal.copy(alpha = 0.7f), Republic.Metal.copy(alpha = 0.08f))), Offset(0f, 3.dp.toPx()), Size(1.5.dp.toPx(), size.height - 6.dp.toPx()), CornerRadius(1.dp.toPx()))
            }.padding(start = 6.dp)) {
                Text(value, style = MaterialTheme.typography.headlineSmall, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, style = Os.note, color = Os.quiet, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        repeat((columns - figures.size % columns) % columns) { Spacer(Modifier.weight(1f)) }
    }
}

/** A thin gauge with its value. For stocks, hull and progress inside a row. */
@Composable
fun Gauge(value: Int, modifier: Modifier = Modifier, tint: Color = Os.condition(value)) = Box(modifier.height(3.dp).background(Republic.Elevated, RoundedStroke)) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0, 100) / 100f).background(tint, RoundedStroke))
}

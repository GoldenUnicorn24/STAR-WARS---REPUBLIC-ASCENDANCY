package ascendancy.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.BuildConfig
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.CharacterIdentityResolver
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import kotlinx.coroutines.Dispatchers
import java.util.Base64

@Composable
internal fun MainMenu(
    wide: Boolean,
    snapshot: WorldState?,
    loading: Boolean,
    animationsEnabled: Boolean,
    onNew: () -> Unit,
    onContinue: () -> Unit,
    onSlots: () -> Unit,
    onSettings: () -> Unit,
    news: Boolean = false,
    newsSeen: () -> Unit = {},
) {
    val motionActive = animationsEnabled && LocalRepublicMotionEnabled.current && android.animation.ValueAnimator.areAnimatorsEnabled()
    // The two values are read while drawing only. Read here, the whole menu would be composed anew for every frame.
    val driftScale: State<Float>? = if (motionActive) {
        val transition = rememberInfiniteTransition(label = "OrbitalDrift")
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.045f,
            animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "Scale",
        )
    } else null
    val driftShiftX: State<Float>? = if (motionActive) {
        val transition = rememberInfiniteTransition(label = "OrbitalPan")
        transition.animateFloat(
            initialValue = -8f,
            targetValue = 8f,
            animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "ShiftX",
        )
    } else null

    val scrollState = rememberScrollState()

    Box(Modifier.fillMaxSize().background(Republic.Oled)) {
        // Full-bleed cinematic Republic Fleet orbital backdrop with subtle parallax & ambient motion
        val backdropModifier = if (wide) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxWidth().fillMaxHeight(0.66f)
        }
        Box(backdropModifier.clip(RoundedCornerShape(0.dp))) {
            Artwork(
                id = ArtCatalog.Opening,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val scale = driftScale?.value ?: 1f
                    scaleX = scale
                    scaleY = scale
                    translationX = driftShiftX?.value ?: 0f
                    translationY = if (motionActive) (-scrollState.value * 0.16f).coerceIn(-48f, 0f) else 0f
                },
                alignment = if (wide) Alignment.CenterEnd else Alignment.TopCenter,
            )
            // Controlled multi-stop optical scrim — zero contrast failures, keeps Venator fleet radiant
            val scrim = if (wide) {
                Brush.horizontalGradient(
                    0.0f to Republic.Oled.copy(alpha = 0.96f),
                    0.36f to Republic.Oled.copy(alpha = 0.88f),
                    0.60f to Republic.Oled.copy(alpha = 0.30f),
                    1.0f to Color.Transparent,
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Republic.Oled.copy(alpha = 0.55f),
                    0.24f to Republic.Oled.copy(alpha = 0.18f),
                    0.56f to Republic.Oled.copy(alpha = 0.30f),
                    0.86f to Republic.Oled.copy(alpha = 0.94f),
                    1.0f to Republic.Oled,
                )
            }
            Box(Modifier.matchParentSize().background(scrim))
            if (wide) {
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.74f to Color.Transparent,
                            1.0f to Republic.Oled.copy(alpha = 0.78f),
                        ),
                    ),
                )
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val screenHeight = maxHeight
            val contentWidth = if (wide) 476.dp else 540.dp
            Column(
                modifier = Modifier
                    .widthIn(max = contentWidth)
                    .verticalScroll(scrollState)
                    .heightIn(min = screenHeight)
                    .padding(horizontal = if (wide) 36.dp else 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Box(Modifier.weight(1f)) { Wordmark(wide) }
                    PremiumIconButton(Glyphs.Tune, "Einstellungen", onSettings)
                }
                Column(Modifier.padding(top = 120.dp), verticalArrangement = Arrangement.spacedBy(Os.l)) {
                    // One thing only: going on where the last campaign stopped. A first start has nothing to go on with, then the new one leads.
                    if (snapshot != null) LastCampaign(snapshot, loading, onContinue)
                    else Column(verticalArrangement = Arrangement.spacedBy(Os.m)) {
                        Text("Ein Leben in den Klonkriegen", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
                        Text("Vierzehn Wege, von der Werft bis zum Oberkommando. Du entscheidest, wer du bist und wer an deiner Seite steht.", style = MaterialTheme.typography.bodyLarge, color = Republic.Muted)
                        PremiumPrimaryButton("Neue Karriere", onNew, Modifier.fillMaxWidth().testTag("new_campaign"), Icons.AutoMirrored.Outlined.ArrowForward, !loading)
                    }
                    Deeds(listOfNotNull(
                        if (snapshot != null) Deed("Neue Karriere", Glyphs.Add, "new_campaign", !loading, onNew) else null,
                        Deed("Speicherstände", Glyphs.Folder, "slots", !loading, onSlots), Deed("Hilfe und Ton", Glyphs.Sliders, "menu_help", true, onSettings)))
                    if (news) NewsLine(newsSeen)
                    if (loading) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(2.dp),
                                color = Republic.Metal,
                                trackColor = Republic.Raised,
                            )
                            Caption("Die Kampagne wird aus dem Archiv auf diesem Gerät geladen.")
                        }
                    }

                    Text("Version ${BuildConfig.VERSION_NAME} · spielt ohne Internet", style = MaterialTheme.typography.labelMedium, color = Republic.Subtle)
                }
            }
        }
    }
}

/** What an update brings, once and in one line. Afterwards it stands in the settings. */
@Composable
private fun NewsLine(seen: () -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().testTag("news"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Neu in ${BuildConfig.VERSION_NAME}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = Republic.Metal)
            if (!open) PremiumTertiaryButton("Ansehen", { open = true }, Modifier.testTag("news_open"))
            PremiumTertiaryButton("Verstanden", seen, Modifier.testTag("news_seen"))
        }
        if (open) NewsList()
    }
}

@Composable
internal fun NewsList() = Column(Modifier.testTag("news_list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    for ((title, text) in news) Column { Text(title, style = MaterialTheme.typography.titleSmall, color = Republic.Metal); Text(text, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper) }
}

private val news = listOf(
    "ASCENDANCY AI 0.2" to "Ein neues, deutlich größeres Sprachmodell führt persönliche Gespräche. Freiwillig und experimentell, einzurichten unter Mehr, Einstellungen.",
    "Figuren mit Lebenslauf" to "Jede Figur hat jetzt eine Familie, einen Werdegang, Vorlieben, Ängste und Macken, und das Sprachmodell kennt sie.",
    "Zentrale" to "Oben steht immer eine Sache: das Wichtigste, das du gerade tun kannst, mit einem Satz dazu und einer großen Taste.",
    "Fünf feste Bereiche" to "Zentrale, Galaxis, Kommando, Karriere und Mehr. Das HoloNet öffnest du oben rechts. „Zurück“ führt immer erst zur Zentrale.",
    "Geführt oder frei" to "Auf Wunsch mit Tageszielen für die ersten drei Tage, kurzen Hinweisen und einer Zusammenfassung am Morgen. Umschalten kannst du unter Mehr.",
    "Was sich geändert hat" to "Nach jedem Schritt stehen Zeit, Erfahrung und Vertrauen da, so wie sie sich wirklich verändert haben.",
    "Personal" to "Die Menschen um dich an einem Ort: wer an deiner Seite ist, wer über dir steht, wer für dich arbeitet und wer gerade erreichbar ist.",
    "Lagebild und Begriffe" to "Alles, was früher auf der ersten Seite stand, liegt im Lagebild. Unter Begriffe ist jedes Fachwort kurz erklärt.",
)

@Composable
private fun Wordmark(wide: Boolean) = Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Star Wars, Republic Ascendancy" }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text("STAR WARS", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 6.sp), color = Republic.Metal)
    BarType {
        Text("REPUBLIC", style = MaterialTheme.typography.displayLarge.copy(fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Light, letterSpacing = 5.sp), color = Republic.Paper, maxLines = 1, softWrap = false)
        Text("ASCENDANCY", style = MaterialTheme.typography.displayMedium.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.4.sp), color = Republic.Paper, maxLines = 1, softWrap = false)
    }
    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Republic.Metal, Republic.Metal.copy(alpha = 0.25f), Color.Transparent))))
}

/** The save that "Fortsetzen" opens: the person, the place, the day, and what is waiting there. No box, the picture behind it belongs to the whole page. */
@Composable
private fun LastCampaign(world: WorldState, loading: Boolean, onContinue: () -> Unit) {
    val line = remember(world) { SaveLine.of(world) }
    val waiting = remember(world) { world.situationLine() }
    Column(Modifier.fillMaxWidth().testTag("last_campaign"), verticalArrangement = Arrangement.spacedBy(Os.m)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.l)) {
            PersonPortrait(world, world.playerId, 88)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Overline(line.place)
                Text(line.name, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(line.rank, style = MaterialTheme.typography.bodyMedium, color = Republic.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("Tag ${world.hour / 24 + 1} · ${galacticDate(world.hour)}", style = MaterialTheme.typography.labelLarge, color = Republic.Metal)
        Text(waiting, Modifier.testTag("menu_situation"), style = MaterialTheme.typography.bodyLarge, color = Republic.Paper)
        PremiumPrimaryButton("Fortsetzen", onContinue, Modifier.fillMaxWidth().testTag("continue_campaign"), Icons.AutoMirrored.Outlined.ArrowForward, !loading)
    }
}

internal fun modeDescription(mode: GameMode): String = when (mode) {
    GameMode.CAREER -> "Authentische Regeln, echte Dienstgrade, Voraussetzungen und Ressourcenbuchung."
    GameMode.SANDBOX -> "Freieres Experimentieren mit abweichenden Geschichten und optionaler Startreserve."
    GameMode.CREATIVE -> "Explizit markierter Szenario- und Testmodus mit konfigurierbaren Regelausnahmen."
}

/** Interactive pan & zoom portrait crop sheet — strips EXIF and writes bounded 512px JPEG locally. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PortraitCropSheet(
    bitmap: Bitmap,
    fullBody: Boolean = false,
    busy: Boolean,
    onConfirm: (centerX: Float, centerY: Float, zoom: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(bitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(bitmap) { mutableFloatStateOf(0f) }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val aspect = if (fullBody) 2f / 3f else 1f
    val cropHeight = minOf(bitmap.height.toFloat(), bitmap.width / aspect)
    val scaleXFactor = bitmap.width / (cropHeight * aspect)
    val scaleYFactor = bitmap.height / cropHeight
    fun adjust(nextZoom: Float, dx: Float = 0f, dy: Float = 0f) {
        zoom = nextZoom.coerceIn(1f, 3.5f)
        fun shift(value: Float, delta: Float, factor: Float): Float {
            val limit = (0.5f - 0.5f / (factor * zoom)).coerceAtLeast(0f)
            return (value - delta / (factor * zoom)).coerceIn(-limit, limit)
        }
        offsetX = shift(offsetX, dx, scaleXFactor)
        offsetY = shift(offsetY, dy, scaleYFactor)
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheetState,
        containerColor = Republic.Base,
    ) {
        SheetColumn {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Eyebrow(if (fullBody) "GANZKÖRPERBILD" else "PORTRÄTZUSCHNITT", Republic.Blue)
                    Text("Ausschnitt festlegen", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                }
                PremiumTertiaryButton(
                    label = "Zurücksetzen",
                    onClick = { zoom = 1f; offsetX = 0f; offsetY = 0f },
                    enabled = zoom > 1.01f || offsetX != 0f || offsetY != 0f,
                )
            }
            Caption("Verschiebe und zoome das Bild. Es wird lokal komprimiert und ohne Metadaten gespeichert.")

            Box(
                modifier = Modifier.widthIn(max = if (fullBody) 200.dp else 300.dp).fillMaxWidth().aspectRatio(aspect)
                    .clip(Republic.Corner)
                    .background(Republic.Oled)
                    .border(1.dp, Republic.Line, Republic.Corner)
                    .pointerInput(bitmap) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            adjust(zoom * gestureZoom, pan.x / size.width, pan.y / size.height)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Draw the same source rectangle as the encoder, even at the edges of a panorama.
                Canvas(Modifier.matchParentSize().semantics { contentDescription = "Bildvorschau zum Zuschneiden" }) {
                    val crop = ascendancy.data.PortraitImporter.cropBounds(bitmap, 0.5f + offsetX, 0.5f + offsetY, zoom, aspect)
                    drawImage(
                        imageBitmap,
                        srcOffset = IntOffset(crop.left, crop.top),
                        srcSize = IntSize(crop.width(), crop.height()),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    )
                }
                if (!fullBody) Canvas(Modifier.matchParentSize()) {
                    val radius = size.minDimension * 0.5f - 2.dp.toPx()
                    drawCircle(
                        color = Republic.Blue.copy(alpha = 0.85f),
                        radius = radius,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(
                        color = Republic.Paper.copy(alpha = 0.32f),
                        radius = radius - 6.dp.toPx(),
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                        ),
                    )
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    drawLine(Republic.Paper.copy(alpha = 0.22f), Offset(cx - 14f, cy), Offset(cx + 14f, cy), 1.5f)
                    drawLine(Republic.Paper.copy(alpha = 0.22f), Offset(cx, cy - 14f), Offset(cx, cy + 14f), 1.5f)
                }
            }

            PremiumSliderRow(
                label = "Vergrößerung",
                value = zoom,
                valueText = "${"%.1f".format(zoom)}×",
                valueRange = 1f..3.5f,
                onValueChange = { adjust(it) },
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PremiumSecondaryButton("Abbrechen", onDismiss, Modifier.weight(0.9f), enabled = !busy)
                PremiumPrimaryButton(
                    label = "Übernehmen",
                    onClick = {
                        onConfirm((0.5f + offsetX).coerceIn(0f, 1f), (0.5f + offsetY).coerceIn(0f, 1f), zoom)
                    },
                    modifier = Modifier.weight(1.3f),
                    icon = Glyphs.Check,
                    enabled = !busy,
                )
            }
        }
    }
}

// A campaign load and every crop create a new upload instance, even for equal bytes.
// Simulation snapshots retain the instance. Never store private images in the public asset cache.
private class UploadKey(val personId: EntityId?, val image: CommanderPortrait) {
    override fun equals(other: Any?) = other is UploadKey && personId == other.personId && image === other.image
    override fun hashCode() = 31 * personId.hashCode() + System.identityHashCode(image)
}

private val uploads = android.util.LruCache<UploadKey, ImageBitmap>(3)

private fun decodeUpload(key: UploadKey): ImageBitmap? {
    uploads.get(key)?.let { return it }
    val encoded = key.image.jpegBase64
    if (encoded.length !in 4..384_000) return null
    val bytes = try {
        Base64.getDecoder().decode(encoded)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
    if (info.outMimeType != "image/jpeg" || info.outWidth !in 1..512 || info.outHeight !in 1..512) return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { uploads.put(key, it) }
}

@Composable
internal fun Portrait(
    portrait: CommanderPortrait?,
    name: String,
    size: Int,
    accent: Color,
    personId: EntityId? = null,
) {
    val key = portrait?.let { UploadKey(personId, it) }
    var bitmap by remember(key) { mutableStateOf(key?.let { uploads.get(it) }) }
    LaunchedEffect(key) {
        if (key != null && bitmap == null) bitmap = aside(Dispatchers.IO) { decodeUpload(key) }
    }
    val ringModifier = Modifier
        .size(size.dp)
        .clip(CircleShape)
        .border(1.25.dp, accent.copy(alpha = 0.55f), CircleShape)
    val pixels = bitmap
    if (pixels != null) {
        Image(pixels, "Porträt von $name", ringModifier, contentScale = ContentScale.Crop)
    } else {
        Box(
            ringModifier.testTag("monogram.${personId?.value ?: "draft"}").background(
                Brush.radialGradient(
                    listOf(Republic.Elevated, Republic.Raised, Republic.Base),
                ),
            ).then(
                if (size >= 60) Modifier.padding(4.dp).border(0.75.dp, Republic.Metal.copy(alpha = 0.42f), CircleShape) else Modifier
            ),
            contentAlignment = Alignment.Center,
        ) {
            val initials = name.trim()
                .split(Regex("\\s+"))
                .take(2)
                .mapNotNull { it.firstOrNull() }
                .joinToString("")
                .uppercase()
                .ifBlank { "RA" }
            val textStyle = when {
                size >= 60 -> MaterialTheme.typography.headlineSmall
                size >= 44 -> MaterialTheme.typography.titleMedium
                else -> MaterialTheme.typography.labelLarge
            }
            Text(initials, style = textStyle, color = accent)
        }
    }
}

@Composable
internal fun FullBodyImage(image: CommanderPortrait, name: String, modifier: Modifier = Modifier) {
    val key = remember(image) { UploadKey(null, image) }
    var pixels by remember(key) { mutableStateOf(uploads.get(key)) }
    LaunchedEffect(key) {
        if (pixels == null) pixels = aside(Dispatchers.IO) { decodeUpload(key) }
    }
    pixels?.let { Image(it, "Ganzkörperbild von $name", modifier.aspectRatio(2f / 3f).clip(Republic.Corner), contentScale = ContentScale.Fit) }
}

@Composable
internal fun PersonPortrait(world: WorldState, personId: EntityId, size: Int) {
    val identity = CharacterIdentityResolver.resolve(world, personId, ascendancy.app.art.currentArtCatalog(), size >= 72)
        ?: return
    val person = identity.person
    val accent = allegianceColor(world.allegianceOf(person))
    val art = identity.art
    if (art == null) {
        Portrait(identity.upload, person.name, size, accent, personId)
    } else {
        Artwork(
            id = art.id,
            modifier = Modifier.size(size.dp).clip(CircleShape)
                .border(1.25.dp, accent.copy(alpha = 0.65f), CircleShape),
            description = "Porträt von ${person.name}",
            variant = art.variant,
            fallback = { Portrait(null, person.name, size, accent, personId) },
        )
    }
}

/** True when the person has a picture of their own. Known figures without a released one keep their initials. */
@Composable
internal fun hasPicture(world: WorldState, personId: EntityId): Boolean = CharacterIdentityResolver.resolve(world, personId, ascendancy.app.art.currentArtCatalog(), true)?.let { it.art != null || it.upload != null } == true

/** The same picture as in the lists, not cut to a circle. For the head of a file, where a face may be as large as the page is wide. */
@Composable
internal fun PersonPicture(world: WorldState, personId: EntityId, modifier: Modifier) {
    val identity = CharacterIdentityResolver.resolve(world, personId, ascendancy.app.art.currentArtCatalog(), true) ?: return
    val art = identity.art; val upload = identity.upload
    if (art != null) Artwork(id = art.id, modifier = modifier, description = "Porträt von ${identity.person.name}", variant = art.variant, alignment = Alignment.TopCenter)
    else if (upload != null) { val key = UploadKey(personId, upload); var pixels by remember(key) { mutableStateOf(uploads.get(key)) }
        LaunchedEffect(key) { if (pixels == null) pixels = aside(Dispatchers.IO) { decodeUpload(key) } }
        pixels?.let { Image(it, "Porträt von ${identity.person.name}", modifier, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) } }
}

/** A person as the opening of a page: the face on the right, fading into the page, name and post on the left below. Without a picture the world behind them takes its place. */
@Composable
internal fun PersonCover(world: WorldState, person: Person, overline: String, line: String, modifier: Modifier = Modifier, tint: Color = Republic.Metal, tag: String = "person_cover", onPicture: (() -> Unit)? = null, below: @Composable ColumnScope.() -> Unit = {}) {
    val pictured = hasPicture(world, person.id); val low = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = if (low) 184.dp else 332.dp).testTag(tag)) {
        val face = if (low) 184.dp else minOf(maxWidth * 0.86f, 340.dp)
        if (!pictured) Box(Modifier.matchParentSize()) { if (person.id == world.playerId) OwnBackdrop(world) else PersonBackdrop(world, person, person.locationId.takeIf { Custody.of(world, person.id)?.known(world.hour) != false }) }
        Box(Modifier.matchParentSize().background(Republic.Ground.copy(alpha = if (pictured) 1f else 0.2f)))
        if (pictured) Box(Modifier.align(Alignment.TopEnd).size(face).then(if (onPicture != null) Modifier.clickable(onClickLabel = "Porträt ändern", onClick = onPicture) else Modifier)) {
            PersonPicture(world, person.id, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Republic.Ground, 0.12f to Republic.Ground.copy(alpha = 0.72f), 0.42f to Color.Transparent)))
        } else Box(Modifier.align(Alignment.TopEnd).padding(top = Os.xl, end = Republic.Inset).then(if (onPicture != null) Modifier.clickable(onClickLabel = "Porträt ändern", onClick = onPicture) else Modifier)) { PersonPortrait(world, person.id, 112) }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to Color.Transparent, 0.68f to Republic.Ground.copy(alpha = 0.8f), 0.9f to Republic.Ground)))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = Republic.Inset, end = Republic.Inset, top = if (low) 60.dp else 168.dp, bottom = Os.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Overline(overline, tint)
            Text(person.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium, color = Republic.Paper)
            Text(line, style = MaterialTheme.typography.bodyLarge, color = Republic.Paper)
            below()
        }
    }
}

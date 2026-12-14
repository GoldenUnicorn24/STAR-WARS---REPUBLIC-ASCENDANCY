package ascendancy.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.BuildConfig
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.GameMode
import ascendancy.model.RuleProfile
import ascendancy.model.StartingRole
import ascendancy.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
) {
    // Ultra-subtle ambient orbital drift when animations are enabled
    val driftScale = if (animationsEnabled && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        val transition = rememberInfiniteTransition(label = "OrbitalDrift")
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.045f,
            animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "Scale",
        ).value
    } else 1.0f

    Box(Modifier.fillMaxSize().background(Republic.Oled)) {
        // Full-bleed cinematic Republic Fleet orbital backdrop
        val backdropModifier = if (wide) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxWidth().fillMaxHeight(0.66f)
        }
        Box(backdropModifier.clip(RoundedCornerShape(0.dp))) {
            Artwork(
                id = ArtCatalog.Opening,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = driftScale
                    scaleY = driftScale
                },
                alignment = if (wide) Alignment.CenterEnd else Alignment.TopCenter,
            )
            // Controlled multi-stop optical scrim — zero contrast failures, keeps ships glowing cleanly
            val scrim = if (wide) {
                Brush.horizontalGradient(
                    0.0f to Republic.Oled.copy(alpha = 0.96f),
                    0.34f to Republic.Oled.copy(alpha = 0.88f),
                    0.58f to Republic.Oled.copy(alpha = 0.34f),
                    1.0f to Color.Transparent,
                )
            } else {
                Brush.verticalGradient(
                    0.0f to Republic.Oled.copy(alpha = 0.28f),
                    0.22f to Color.Transparent,
                    0.56f to Republic.Oled.copy(alpha = 0.38f),
                    0.82f to Republic.Oled.copy(alpha = 0.90f),
                    1.0f to Republic.Oled,
                )
            }
            Box(Modifier.matchParentSize().background(scrim))
            if (wide) {
                // Subtle bottom vignette for version metadata
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.75f to Color.Transparent,
                            1.0f to Republic.Oled.copy(alpha = 0.72f),
                        ),
                    ),
                )
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val screenHeight = maxHeight
            val contentWidth = if (wide) 460.dp else 540.dp
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = contentWidth)
                    .verticalScroll(scrollState)
                    .padding(horizontal = if (wide) 36.dp else 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top naval crest header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(Republic.Pill)
                            .background(Republic.Oled.copy(alpha = 0.68f))
                            .border(0.75.dp, Republic.Line.copy(alpha = 0.7f), Republic.Pill)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Glyphs.Crest, null, Modifier.size(16.dp), tint = Republic.Blue)
                        Text(
                            "22 VSY · GALAKTISCHE REPUBLIK",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                            color = Republic.Paper,
                        )
                    }
                    if (!wide) {
                        Surface(
                            onClick = onSettings,
                            shape = CircleShape,
                            color = Republic.Oled.copy(alpha = 0.68f),
                            border = BorderStroke(0.75.dp, Republic.Line.copy(alpha = 0.7f)),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Glyphs.Tune, "Einstellungen", Modifier.size(19.dp), tint = Republic.Paper)
                            }
                        }
                    }
                }

                // Vertical breathing space over orbital artwork in portrait
                if (!wide) {
                    Spacer(Modifier.height(minOf(210.dp, screenHeight * 0.27f)))
                } else {
                    Spacer(Modifier.height(20.dp))
                }

                // Bespoke Star Wars Republic Ascendancy Wordmark + Command Actions
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "STAR WARS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 4.4.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Republic.Muted,
                        )
                        Text(
                            "REPUBLIC",
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = if (wide) 46.sp else 44.sp,
                                lineHeight = if (wide) 48.sp else 46.sp,
                                fontWeight = FontWeight.Light,
                                letterSpacing = 2.6.sp,
                            ),
                            color = Republic.Paper,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .width(26.dp)
                                    .height(2.dp)
                                    .background(Republic.Crimson, Republic.Pill),
                            )
                            Text(
                                "ASCENDANCY",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = if (wide) 32.sp else 30.sp,
                                    lineHeight = if (wide) 36.sp else 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.6.sp,
                                ),
                                color = Republic.Blue,
                            )
                        }
                    }

                    Text(
                        "Übernimm das strategische Kommando im Kern der Galaxis.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Republic.Muted,
                    )

                    Spacer(Modifier.height(2.dp))

                    if (snapshot != null) {
                        // Active Campaign Preview Card
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = Republic.Corner,
                            color = Republic.Base.copy(alpha = 0.90f),
                            border = BorderStroke(0.75.dp, Republic.Line.copy(alpha = 0.85f)),
                        ) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    PersonPortrait(snapshot.player, snapshot.portrait, 46, Allegiance.REPUBLIC)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Eyebrow("AKTIVE KAMPAGNE", Republic.Mint)
                                        Text(
                                            snapshot.player.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Republic.Paper,
                                        )
                                        Caption(
                                            "${galacticDate(snapshot.hour)} · ${snapshot.ships.size} Schiffe · ${number(snapshot.account.balance.credits)} Cr",
                                            maxLines = 1,
                                        )
                                    }
                                }
                                PrimaryAction(
                                    label = "Fortsetzen",
                                    onClick = onContinue,
                                    modifier = Modifier.fillMaxWidth().testTag("continue_campaign"),
                                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                                    enabled = !loading,
                                )
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryAction(
                                label = "Neues Spiel",
                                onClick = onNew,
                                modifier = Modifier.weight(0.95f).testTag("new_campaign"),
                                enabled = !loading,
                            )
                            SecondaryAction(
                                label = "Speicherstände",
                                onClick = onSlots,
                                modifier = Modifier.weight(1.15f),
                                icon = if (wide) Glyphs.Folder else null,
                                enabled = !loading,
                            )
                            if (wide) {
                                OutlinedIconButton(
                                    onClick = onSettings,
                                    modifier = Modifier.size(50.dp),
                                    shape = Republic.SmallCorner,
                                    border = BorderStroke(1.dp, Republic.Line),
                                ) {
                                    Icon(Glyphs.Tune, "Einstellungen", tint = Republic.Paper)
                                }
                            }
                        }
                    } else {
                        PrimaryAction(
                            label = "Neues Spiel",
                            onClick = onNew,
                            modifier = Modifier.fillMaxWidth().testTag("new_campaign"),
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                            enabled = !loading,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SecondaryAction(
                                label = "Speicherstände",
                                onClick = onSlots,
                                modifier = Modifier.weight(1f),
                                icon = Glyphs.Folder,
                                enabled = !loading,
                            )
                            if (wide) {
                                SecondaryAction(
                                    label = "Einstellungen",
                                    onClick = onSettings,
                                    icon = Glyphs.Tune,
                                )
                            }
                        }
                    }

                    if (loading) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().clip(Republic.Pill),
                                color = Republic.Blue,
                                trackColor = Republic.Raised,
                            )
                            Caption("Lokales Kampagnenarchiv wird geladen …")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Eyebrow("V${BuildConfig.VERSION_NAME} · REPUBLICOS 3.0", Republic.Subtle)
                        Text(
                            "OFFLINE · LOKAL",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                            color = Republic.Subtle,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewCampaign(model: CampaignViewModel, wide: Boolean, back: () -> Unit, done: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf("34") }
    var pronouns by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(GameMode.CAREER) }
    var role by rememberSaveable { mutableStateOf(StartingRole.COMMANDER) }
    var showModes by remember { mutableStateOf(false) }
    var showRoles by remember { mutableStateOf(false) }
    var freeAppointments by rememberSaveable { mutableStateOf(false) }
    var unlimitedResources by rememberSaveable { mutableStateOf(false) }
    var reserveBudget by rememberSaveable { mutableStateOf(false) }
    var origin by rememberSaveable { mutableStateOf("system.coruscant") }
    var originOptions by remember { mutableStateOf(false) }
    val portrait = model.draftPortrait
    val startSystems = remember { OpeningScenario.systems.filter { it.ownerId.value == "faction.republic" } }
    val selectedSystem = startSystems.first { it.id.value == origin }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri, forActiveCampaign = false)
    }

    Column(Modifier.fillMaxSize().background(Republic.Oled).safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = Republic.Inset, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zum Hauptmenü", tint = Republic.Paper) }
            Column(Modifier.weight(1f)) {
                Text("Neues Spiel", style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
                Text("22 VSY · Kernsektor-Kommando", style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
            }
        }
        RepublicHairline()

        val dossier: @Composable ColumnScope.() -> Unit = {
            // Origin planet cinematic banner when artwork exists
            val originArt = AssetId(selectedSystem.id.value)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (wide) 186.dp else 156.dp)
                    .clip(Republic.Corner)
                    .background(Republic.Base)
                    .border(0.75.dp, Republic.Hairline, Republic.Corner),
            ) {
                val bannerId = if (hasArtwork(originArt)) originArt else ArtCatalog.Opening
                Artwork(bannerId, Modifier.matchParentSize(), alignment = Alignment.Center)
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(
                            0f to Republic.Oled.copy(alpha = 0.25f),
                            0.45f to Republic.Oled.copy(alpha = 0.55f),
                            1f to Republic.Oled.copy(alpha = 0.94f),
                        ),
                    ),
                )
                Column(
                    Modifier.align(Alignment.BottomStart).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Eyebrow("KAMPAGNENSTART · 22 VSY", Republic.Blue)
                    Text("Dein Kommando", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
                    Caption(role.description)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    SecondaryAction("Spielmodus · ${mode.label}", { showModes = true }, Modifier.fillMaxWidth())
                    DropdownMenu(showModes, { showModes = false }) {
                        GameMode.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = { mode = option; showModes = false })
                        }
                    }
                }
                Box {
                    SecondaryAction("Startrolle · ${role.label}", { showRoles = true }, Modifier.fillMaxWidth())
                    DropdownMenu(showRoles, { showRoles = false }) {
                        StartingRole.entries.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) }, onClick = { role = option; showRoles = false })
                        }
                    }
                }
                when (mode) {
                    GameMode.CAREER -> Unit
                    GameMode.SANDBOX -> {
                        androidx.compose.material3.FilterChip(
                            reserveBudget, { reserveBudget = !reserveBudget }, label = { Text("Erhöhte Startreserven") },
                        )
                    }
                    GameMode.CREATIVE -> {
                        androidx.compose.material3.FilterChip(
                            freeAppointments, { freeAppointments = !freeAppointments }, label = { Text("Freie Ernennungen") },
                        )
                        androidx.compose.material3.FilterChip(
                            unlimitedResources, { unlimitedResources = !unlimitedResources }, label = { Text("Unbegrenzte Ressourcen") },
                        )
                    }
                }
            }
        }

        val fields: @Composable ColumnScope.() -> Unit = {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Eyebrow("DIENSTAKTE ANLEGEN", Republic.Muted)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    modifier = Modifier.fillMaxWidth().testTag("commander_name"),
                    label = { Text("Name") },
                    placeholder = { Text("z. B. Ari Sol") },
                    singleLine = true,
                    shape = Republic.SmallCorner,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = age,
                        onValueChange = { age = it.filter(Char::isDigit).take(3) },
                        modifier = Modifier.weight(0.40f),
                        label = { Text("Alter") },
                        singleLine = true,
                        shape = Republic.SmallCorner,
                        isError = age.toIntOrNull()?.let { it !in 18..100 } ?: false,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = pronouns,
                        onValueChange = { pronouns = it.take(24) },
                        modifier = Modifier.weight(0.60f),
                        label = { Text("Pronomen (optional)") },
                        placeholder = { Text("sie/ihr · er/ihm") },
                        singleLine = true,
                        shape = Republic.SmallCorner,
                    )
                }
                OutlinedTextField(
                    value = gender, onValueChange = { gender = it.take(24) },
                    modifier = Modifier.fillMaxWidth(), label = { Text("Geschlecht (optional)") }, singleLine = true,
                )
                Box {
                    SecondaryAction(
                        label = "Herkunft · ${selectedSystem.name} (${selectedSystem.region})",
                        onClick = { originOptions = true },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Glyphs.Public,
                    )
                    DropdownMenu(
                        expanded = originOptions,
                        onDismissRequest = { originOptions = false },
                        containerColor = Republic.Raised,
                    ) {
                        for (system in startSystems) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(system.name, color = Republic.Paper)
                                        Text(system.region, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
                                    }
                                },
                                onClick = { origin = system.id.value; originOptions = false },
                            )
                        }
                    }
                }
            }

            // Optional Portrait Upload (no face/avatar editor)
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Portrait(portrait, name.ifBlank { "RA" }, 56)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (portrait == null) "Optionales Dienstporträt" else "Porträt hinterlegt",
                            style = MaterialTheme.typography.titleMedium,
                            color = Republic.Paper,
                        )
                        Caption("Lokale Bildauswahl mit Zoom & Zuschnitt · EXIF wird entfernt.")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction(
                        label = if (portrait == null) "Bild auswählen" else "Ersetzen",
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f),
                        icon = Glyphs.AddPhotoAlternate,
                    )
                    if (portrait != null) {
                        SecondaryAction(
                            label = "Entfernen",
                            onClick = model::clearDraftPortrait,
                            icon = Glyphs.Delete,
                        )
                    }
                }
            }

            val playerAge = age.toIntOrNull()
            val validName = name.trim().length >= 2
            val validAge = playerAge != null && playerAge in 18..100
            PrimaryAction(
                label = "Dienst antreten",
                onClick = {
                    if (validName && playerAge != null && playerAge in 18..100) {
                        val rules = RuleProfile(
                            mode, mode == GameMode.CREATIVE && freeAppointments,
                            mode == GameMode.CREATIVE && unlimitedResources, mode == GameMode.SANDBOX && reserveBudget,
                        )
                        model.start(CommanderDraft(name, EntityId(origin), playerAge, pronouns, portrait, role, rules, gender), done)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("start_campaign"),
                icon = Icons.AutoMirrored.Outlined.ArrowForward,
                enabled = !model.busy && validName && validAge,
            )
            if (!validName) Caption("Gib mindestens zwei Zeichen für deinen Namen ein.", color = Republic.Muted)
            if (!validAge) Caption("Das Alter muss zwischen 18 und 100 Jahren liegen.", color = Republic.Amber)
        }

        if (wide) {
            Row(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp), content = dossier)
                Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(14.dp), content = fields)
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Republic.Inset),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                dossier()
                fields()
            }
        }
    }
}

/** Interactive pan & zoom portrait crop sheet — strips EXIF and writes bounded 512px JPEG locally. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PortraitCropSheet(
    bitmap: Bitmap,
    busy: Boolean,
    onConfirm: (centerX: Float, centerY: Float, zoom: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(bitmap) { mutableFloatStateOf(0f) } // normalized shift -0.5..0.5
    var offsetY by remember(bitmap) { mutableFloatStateOf(0f) }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Republic.Base,
    ) {
        SheetColumn {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Eyebrow("PORTRÄTZUSCHNITT", Republic.Blue)
                    Text("Ausschnitt festlegen", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                }
                TextButton(
                    onClick = { zoom = 1f; offsetX = 0f; offsetY = 0f },
                    enabled = zoom > 1.01f || offsetX != 0f || offsetY != 0f,
                ) {
                    Text("Zurücksetzen")
                }
            }
            Caption("Verschiebe und zoome das Bild. Es wird lokal komprimiert und ohne Metadaten gespeichert.")

            // Interactive crop stage
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .heightIn(max = 300.dp)
                    .clip(Republic.Corner)
                    .background(Republic.Oled)
                    .border(1.dp, Republic.Line, Republic.Corner)
                    .pointerInput(bitmap) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 3.5f)
                            val maxShift = (nextZoom - 1f) / (2f * nextZoom)
                            val scaleFactor = maxOf(size.width, size.height).toFloat().coerceAtLeast(1f)
                            val nextX = (offsetX - pan.x / (scaleFactor * nextZoom)).coerceIn(-maxShift - 0.35f, maxShift + 0.35f)
                            val nextY = (offsetY - pan.y / (scaleFactor * nextZoom)).coerceIn(-maxShift - 0.35f, maxShift + 0.35f)
                            zoom = nextZoom
                            offsetX = nextX
                            offsetY = nextY
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                val aspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
                val maxW = maxWidth
                val maxH = maxHeight
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Porträtvorschau zum Zuschneiden",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(maxW, maxH)
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = -offsetX * size.width * zoom * if (aspect > 1f) aspect else 1f
                            translationY = -offsetY * size.height * zoom * if (aspect < 1f) 1f / aspect else 1f
                        },
                )
                // Circular Republic guide reticle
                Canvas(Modifier.matchParentSize()) {
                    val radius = size.minDimension * 0.44f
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

            // Precision zoom slider
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Glyphs.Remove, "Verkleinern", Modifier.size(18.dp), tint = Republic.Muted)
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..3.5f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Republic.Blue,
                        activeTrackColor = Republic.Blue,
                        inactiveTrackColor = Republic.Raised,
                    ),
                )
                Icon(Glyphs.Add, "Vergrößern", Modifier.size(18.dp), tint = Republic.Muted)
                Text(
                    "${"%.1f".format(zoom)}×",
                    style = MaterialTheme.typography.labelLarge,
                    color = Republic.Paper,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryAction("Abbrechen", onDismiss, Modifier.weight(1f), enabled = !busy)
                PrimaryAction(
                    label = "Ausschnitt übernehmen",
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

@Composable
internal fun Portrait(
    portrait: CommanderPortrait?,
    name: String,
    size: Int,
    accent: Color = Republic.Blue,
) {
    var bitmap by remember(portrait) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(portrait) {
        bitmap = portrait?.let {
            withContext(Dispatchers.IO) {
                val bytes = Base64.getDecoder().decode(it.jpegBase64)
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                if (options.outWidth in 1..512 && options.outHeight in 1..512) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } else null
            }
        }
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
            ringModifier.background(
                Brush.radialGradient(
                    listOf(Republic.Elevated, Republic.Raised, Republic.Base),
                ),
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
internal fun PersonPortrait(
    person: Person,
    uploaded: CommanderPortrait?,
    size: Int,
    allegiance: Allegiance = Allegiance.REPUBLIC,
    track: ServiceTrack? = null,
) {
    val accent = allegianceColor(allegiance)
    val catalog = ascendancy.app.art.currentArtCatalog()
    val resolved = if (uploaded == null) {
        catalog.resolvePortrait(person, allegiance, track = track, preferHero = size >= 72)
    } else null

    if (resolved != null) {
        Artwork(
            id = resolved.id,
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .border(1.25.dp, accent.copy(alpha = 0.65f), CircleShape),
            description = "Porträt von ${person.name}",
            variant = resolved.variant,
        )
    } else {
        Portrait(uploaded, person.name, size, accent)
    }
}

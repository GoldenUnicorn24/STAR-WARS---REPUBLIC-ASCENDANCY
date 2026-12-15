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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import kotlinx.coroutines.withContext
import java.util.Base64

@Composable
internal fun MainMenu(
    wide: Boolean,
    snapshot: WorldState?,
    loading: Boolean,
    animationsEnabled: Boolean,
    hasOriginDraft: Boolean = false,
    onNew: () -> Unit,
    onStartOrigins: () -> Unit = {},
    onContinue: () -> Unit,
    onSlots: () -> Unit,
    onSettings: () -> Unit,
) {
    val motionActive = animationsEnabled && LocalRepublicMotionEnabled.current && android.animation.ValueAnimator.areAnimatorsEnabled()
    val driftScale = if (motionActive) {
        val transition = rememberInfiniteTransition(label = "OrbitalDrift")
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.045f,
            animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "Scale",
        ).value
    } else 1.0f
    val driftShiftX = if (motionActive) {
        val transition = rememberInfiniteTransition(label = "OrbitalPan")
        transition.animateFloat(
            initialValue = -8f,
            targetValue = 8f,
            animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "ShiftX",
        ).value
    } else 0f

    val scrollState = rememberScrollState()
    val parallaxY = if (motionActive) (-scrollState.value * 0.16f).coerceIn(-48f, 0f) else 0f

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
                    scaleX = driftScale
                    scaleY = driftScale
                    translationX = driftShiftX
                    translationY = parallaxY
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
                    0.0f to Republic.Oled.copy(alpha = 0.32f),
                    0.22f to Color.Transparent,
                    0.54f to Republic.Oled.copy(alpha = 0.36f),
                    0.80f to Republic.Oled.copy(alpha = 0.92f),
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
                    .fillMaxHeight()
                    .widthIn(max = contentWidth)
                    .verticalScroll(scrollState)
                    .padding(horizontal = if (wide) 36.dp else 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Galactic Republic 8-spoke crest bar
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
                            .background(Republic.Oled.copy(alpha = 0.72f))
                            .border(0.75.dp, Republic.Line.copy(alpha = 0.72f), Republic.Pill)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        FactionEmblem(Allegiance.REPUBLIC, size = 16, showMedallion = false)
                        Text(
                            "22 VSY · GALAKTISCHE REPUBLIK",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                            color = Republic.Paper,
                        )
                    }
                    if (!wide) {
                        PremiumIconButton(
                            icon = Glyphs.Tune,
                            contentDescription = "Einstellungen",
                            onClick = onSettings,
                            size = 42.dp,
                        )
                    }
                }

                // Vertical breathing room over orbital artwork in portrait
                if (!wide) {
                    Spacer(Modifier.height(minOf(200.dp, screenHeight * 0.25f)))
                } else {
                    Spacer(Modifier.height(18.dp))
                }

                // Sculpted Star Wars · Republic Ascendancy Wordmark + Command Deck
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "STAR WARS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                letterSpacing = 4.6.sp,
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
                                letterSpacing = 2.8.sp,
                            ),
                            color = Republic.Paper,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                Modifier
                                    .width(28.dp)
                                    .height(2.5.dp)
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

                    if (snapshot != null) {
                        val playerRank = snapshot.primaryRank(snapshot.playerId)
                        val playerMembership = snapshot.primaryMembership(snapshot.playerId)
                        val playerAllegiance = snapshot.allegianceOf(snapshot.player)
                        // AAA Active Campaign Preview Card
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = Republic.Corner,
                            color = Republic.Base.copy(alpha = 0.92f),

                        ) {
                            Column(
                                Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    PersonPortrait(snapshot, snapshot.player.id, 52)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Eyebrow("AKTIVE KAMPAGNE", Republic.Mint)
                                            FactionEmblem(playerAllegiance, size = 14, showMedallion = false)
                                        }
                                        Text(
                                            snapshot.player.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Republic.Paper,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (playerRank != null) {
                                            RankPlaque(
                                                level = playerRank.level,
                                                trackColor = trackAccent(playerRank.track),
                                                rankLabel = playerRank.name,
                                                compact = true,
                                            )
                                        }
                                    }
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(Republic.SmallCorner)
                                        .background(Republic.Oled.copy(alpha = 0.58f))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(galacticDate(snapshot.hour), style = MaterialTheme.typography.labelMedium, color = Republic.Paper)
                                    Text(
                                        "${snapshot.ships.size} Schiffe · ${number(snapshot.account.balance.credits)} Cr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Republic.Muted,
                                    )
                                }
                                PremiumPrimaryButton(
                                    label = "Fortsetzen",
                                    onClick = onContinue,
                                    modifier = Modifier.fillMaxWidth().testTag("continue_campaign"),
                                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                                    enabled = !loading,
                                )
                            }
                        }

                        PremiumSecondaryButton(
                            label = if (hasOriginDraft) "Prolog fortsetzen" else "Meine Geschichte beginnen",
                            onClick = onStartOrigins,
                            modifier = Modifier.fillMaxWidth().testTag("start_origins"),
                            icon = Glyphs.Article,
                            enabled = !loading,
                        )

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PremiumSecondaryButton(
                                label = "Neues Spiel",
                                onClick = onNew,
                                modifier = Modifier.weight(0.95f).testTag("new_campaign"),
                                enabled = !loading,
                            )
                            PremiumSecondaryButton(
                                label = "Speicherstände",
                                onClick = onSlots,
                                modifier = Modifier.weight(1.15f),
                                icon = if (wide) Glyphs.Folder else null,
                                enabled = !loading,
                            )
                            if (wide) {
                                PremiumIconButton(
                                    icon = Glyphs.Tune,
                                    contentDescription = "Einstellungen",
                                    onClick = onSettings,
                                    size = 48.dp,
                                )
                            }
                        }
                    } else {
                        PremiumPrimaryButton(
                            label = "Neues Spiel",
                            onClick = onNew,
                            modifier = Modifier.fillMaxWidth().testTag("new_campaign"),
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                            enabled = !loading,
                        )
                        PremiumSecondaryButton(
                            label = if (hasOriginDraft) "Prolog fortsetzen" else "Meine Geschichte beginnen",
                            onClick = onStartOrigins,
                            modifier = Modifier.fillMaxWidth().testTag("start_origins"),
                            icon = Glyphs.Article,
                            enabled = !loading,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PremiumSecondaryButton(
                                label = "Speicherstände",
                                onClick = onSlots,
                                modifier = Modifier.weight(1f),
                                icon = Glyphs.Folder,
                                enabled = !loading,
                            )
                            if (wide) {
                                PremiumSecondaryButton(
                                    label = "Einstellungen",
                                    onClick = onSettings,
                                    modifier = Modifier.weight(1f),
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
                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Eyebrow("V${BuildConfig.VERSION_NAME} · REPUBLICOS 5.0 · PILOT", Republic.Subtle)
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

private data class StartRoleVisual(
    val rankLevel: Int,
    val rankLabel: String,
    val badgeIcon: ImageVector,
    val accent: Color,
    val scope: String,
    val authorities: List<String>,
)

private fun startRoleVisual(role: StartingRole): StartRoleVisual = when (role) {
    StartingRole.OFFICER -> StartRoleVisual(
        rankLevel = 2,
        rankLabel = "Lieutenant",
        badgeIcon = Glyphs.EmblemNavy,
        accent = Republic.Blue,
        scope = "Stabsdienst · 1. Einsatzverband · Kuat",
        authorities = listOf("Ausbildung & Stabsdienst", "Stellenbewerbungen", "Karriereaufstieg"),
    )
    StartingRole.COMMANDER -> StartRoleVisual(
        rankLevel = 4,
        rankLabel = "Commander",
        badgeIcon = Glyphs.EmblemNavy,
        accent = Republic.Blue,
        scope = "1. Einsatzverband · Orbitalwerft Kuat",
        authorities = listOf("Flottenbefehle", "Schiffbauaufträge", "Empfehlungen"),
    )
    StartingRole.ADMIRAL -> StartRoleVisual(
        rankLevel = 5,
        rankLabel = "Sektoradmiral",
        badgeIcon = Glyphs.EmblemHighCommand,
        accent = Color(0xFFE6C27A),
        scope = "Sektorkommando Kern · Flotten & Werften",
        authorities = listOf("Flottenbefehle", "Ernennungen", "Vollmachtsvergabe"),
    )
    StartingRole.SUPREME -> StartRoleVisual(
        rankLevel = 6,
        rankLabel = "Oberbefehlshaber",
        badgeIcon = Glyphs.EmblemRepublic,
        accent = Republic.Crimson,
        scope = "Oberkommando der Galaktischen Republik",
        authorities = listOf("Strategisches Mandat", "Organisationsgründung", "Höchste Befehlsgewalt"),
    )
}

private fun modeDescription(mode: GameMode): String = when (mode) {
    GameMode.CAREER -> "Authentische Regeln, echte Dienstgrade, Voraussetzungen und Ressourcenbuchung."
    GameMode.SANDBOX -> "Freieres Experimentieren mit optional erhöhten Startreserven der Republik."
    GameMode.CREATIVE -> "Explizit markierter Szenario- und Testmodus mit konfigurierbaren Regelausnahmen."
}

private fun modeIcon(mode: GameMode): ImageVector = when (mode) {
    GameMode.CAREER -> Glyphs.EmblemRepublic
    GameMode.SANDBOX -> Glyphs.Public
    GameMode.CREATIVE -> Glyphs.Sliders
}

private val WizardStepTitles = listOf("Modus", "Rolle", "Akte", "Porträt", "Start")

/**
 * RepublicOS 4.0 5-Step Guided New Campaign Flow:
 * 1. Spielmodus · 2. Startrolle · 3. Persönliche Stammdaten · 4. Optionales Porträt · 5. Zusammenfassung & Start.
 */
@Composable
internal fun NewCampaign(
    model: CampaignViewModel,
    wide: Boolean,
    back: () -> Unit,
    onStartOrigins: () -> Unit = {},
    done: () -> Unit,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf("34") }
    var pronouns by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(GameMode.CAREER) }
    var role by rememberSaveable { mutableStateOf(StartingRole.COMMANDER) }
    var freeAppointments by rememberSaveable { mutableStateOf(false) }
    var unlimitedResources by rememberSaveable { mutableStateOf(false) }
    var reserveBudget by rememberSaveable { mutableStateOf(false) }
    var origin by rememberSaveable { mutableStateOf("system.coruscant") }
    var originOptions by remember { mutableStateOf(false) }
    val portrait = model.draftPortrait
    val startSystems = remember { OpeningScenario.systems.filter { it.ownerId.value == "faction.republic" } }
    val selectedSystem = startSystems.firstOrNull { it.id.value == origin } ?: startSystems.first()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri, forActiveCampaign = false)
    }

    val playerAge = age.toIntOrNull()
    val validName = name.trim().length >= 2
    val validAge = playerAge != null && playerAge in 18..100
    val roleVisual = startRoleVisual(role)

    val canAdvance = when (step) {
        2 -> validName && validAge
        4 -> !model.busy && validName && validAge
        else -> true
    }

    fun launchCampaign() {
        if (validName && playerAge != null && playerAge in 18..100) {
            val rules = RuleProfile(
                mode = mode,
                freeAppointments = mode == GameMode.CREATIVE && freeAppointments,
                unlimitedResources = mode == GameMode.CREATIVE && unlimitedResources,
                reserveBudget = mode == GameMode.SANDBOX && reserveBudget,
            )
            model.start(
                CommanderDraft(name, EntityId(origin), playerAge, pronouns, portrait, role, rules, gender),
                done,
            )
        }
    }

    Column(Modifier.fillMaxSize().background(Republic.Oled).safeDrawingPadding()) {
        // Header with Back button and step title
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = Republic.Inset, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(onClick = { if (step > 0) step -= 1 else back() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück", tint = Republic.Paper)
            }
            Column(Modifier.weight(1f)) {
                Text("Neue Kampagne", style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
                Text(
                    "Schritt ${step + 1} von 5 · ${WizardStepTitles[step]}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Muted,
                )
            }
            FactionBadge(Allegiance.REPUBLIC, label = "22 VSY")
        }

        // 5-Step Progress Indicator Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Republic.Inset, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WizardStepTitles.forEachIndexed { idx, label ->
                val reached = idx <= step
                val current = idx == step
                val clickableStep = idx < step || (idx <= 2) || (validName && validAge)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = clickableStep) { step = idx }
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(Republic.Pill)
                            .background(
                                when {
                                    current -> Republic.Blue
                                    reached -> Republic.Mint.copy(alpha = 0.78f)
                                    else -> Republic.Raised
                                },
                            ),
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.4.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = when {
                            current -> Republic.Paper
                            reached -> Republic.Blue
                            else -> Republic.Subtle
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        RepublicHairline()

        // Step Body with smooth AnimatedContent transition
        val stepEnterSpec = republicMotion<Float>(180)
        val stepExitSpec = republicMotion<Float>(140)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    fadeIn(stepEnterSpec) togetherWith fadeOut(stepExitSpec)
                },
                label = "NewCampaignStep",
            ) { currentStep ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = if (wide) 28.dp else Republic.Inset, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (currentStep) {
                        0 -> {
                            // Step 1: Spielmodus (Schnellstart) + optionaler Einstieg in den interaktiven Prolog
                            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Eyebrow("INTERAKTIVER PROLOG · ORIGINS", Republic.Mint)
                                        Text(
                                            if (model.originDraft != null) "Vorgeschichte fortsetzen" else "Meine Geschichte beginnen",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Republic.Paper,
                                        )
                                        Caption("4 Kapitel (Kindheit bis 22 VSY) · Miliz, Navy, Klon, Jedi oder CIS/Regional.")
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(onClick = onStartOrigins) {
                                        Text("Starten", color = Republic.Blue)
                                    }
                                }
                            }
                            Eyebrow("SCHNELLSTART · SCHRITT 1 · REGELWERK", Republic.Blue)
                            Text("Wähle deinen Spielmodus", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                            Caption("Der gewählte Modus legt fest, wie streng Ressourcen, Beförderungen und Vollmachten geprüft werden.")
                            GameMode.entries.forEach { option ->
                                val selected = mode == option
                                val accent = when (option) {
                                    GameMode.CAREER -> Republic.Blue
                                    GameMode.SANDBOX -> Republic.Mint
                                    GameMode.CREATIVE -> Republic.Amber
                                }
                                Surface(
                                    onClick = { mode = option },
                                    shape = Republic.Corner,
                                    color = if (selected) accent.copy(alpha = 0.14f) else Republic.Base,
                                    border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, if (selected) accent else Republic.Hairline),
                                    modifier = Modifier.fillMaxWidth().testTag("mode_${option.name.lowercase()}"),
                                ) {
                                    Row(
                                        Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(accent.copy(alpha = 0.16f))
                                                .border(0.75.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(modeIcon(option), null, Modifier.size(22.dp), tint = accent)
                                        }
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(option.label, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                                                if (option == GameMode.CAREER) StatusBadge("Empfohlen", Republic.Blue)
                                            }
                                            Caption(modeDescription(option))
                                        }
                                        if (selected) {
                                            Icon(Glyphs.Check, "Ausgewählt", Modifier.size(20.dp), tint = accent)
                                        }
                                    }
                                }
                            }
                            if (mode == GameMode.SANDBOX) {
                                RepublicPanel(Modifier.fillMaxWidth()) {
                                    Eyebrow("SANDBOX-OPTIONEN", Republic.Mint)
                                    PremiumSwitchRow(
                                        title = "Erhöhte Startreserven",
                                        subtitle = "Erweitert Credits, Legierung und Treibstoff zum Kampagnenstart.",
                                        checked = reserveBudget,
                                        onCheckedChange = { reserveBudget = it },
                                        icon = Glyphs.Credits,
                                        accent = Republic.Mint,
                                    )
                                }
                            } else if (mode == GameMode.CREATIVE) {
                                RepublicPanel(Modifier.fillMaxWidth()) {
                                    Eyebrow("KREATIVMODUS-REGELN", Republic.Amber)
                                    PremiumSwitchRow(
                                        title = "Freie Ernennungen",
                                        subtitle = "Umgeht Rang- und Dienstzeitvoraussetzungen bei Postenvergaben.",
                                        checked = freeAppointments,
                                        onCheckedChange = { freeAppointments = it },
                                        icon = Glyphs.PersonAdd,
                                        accent = Republic.Amber,
                                    )
                                    RepublicHairline()
                                    PremiumSwitchRow(
                                        title = "Unbegrenzte Ressourcen",
                                        subtitle = "Ermöglicht Werft- und Bewegungsaufträge ohne Kontolimit.",
                                        checked = unlimitedResources,
                                        onCheckedChange = { unlimitedResources = it },
                                        icon = Glyphs.Construction,
                                        accent = Republic.Amber,
                                    )
                                }
                            }
                        }

                        1 -> {
                            // Step 2: Startrolle
                            Eyebrow("SCHRITT 2 · KOMMANDOEINSTIEG", Republic.Blue)
                            Text("Wähle deine Startrolle", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                            Caption("Deine Startrolle bestimmt Dienstgrad, erste Befehlsgewalt und deinen Platz in der Hierarchie der Republik.")
                            StartingRole.entries.forEach { option ->
                                val selected = role == option
                                val visual = startRoleVisual(option)
                                Surface(
                                    onClick = { role = option },
                                    shape = Republic.Corner,
                                    color = if (selected) visual.accent.copy(alpha = 0.14f) else Republic.Base,
                                    border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, if (selected) visual.accent else Republic.Hairline),
                                    modifier = Modifier.fillMaxWidth().testTag("role_${option.name.lowercase()}"),
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(visual.accent.copy(alpha = 0.18f))
                                                    .border(0.85.dp, visual.accent.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(visual.badgeIcon, null, Modifier.size(24.dp), tint = visual.accent)
                                            }
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    option.label,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = Republic.Paper,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                RankPlaque(visual.rankLevel, visual.accent, visual.rankLabel, compact = true)
                                            }
                                            if (selected) {
                                                Icon(Glyphs.Check, "Ausgewählt", Modifier.size(20.dp), tint = visual.accent)
                                            }
                                        }
                                        Text(visual.scope, style = MaterialTheme.typography.labelMedium, color = visual.accent)
                                        Caption(option.description)
                                        @OptIn(ExperimentalLayoutApi::class)
                                        FlowRow(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            visual.authorities.forEach { auth ->
                                                Text(
                                                    text = auth,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) Republic.Paper else Republic.Muted,
                                                    modifier = Modifier
                                                        .clip(Republic.Pill)
                                                        .background(Republic.Oled.copy(alpha = 0.65f))
                                                        .border(0.65.dp, Republic.Hairline, Republic.Pill)
                                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            // Step 3: Stammdaten + Herkunftswelt
                            val originArt = AssetId(selectedSystem.id.value)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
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
                                            0.5f to Republic.Oled.copy(alpha = 0.6f),
                                            1f to Republic.Oled.copy(alpha = 0.94f),
                                        ),
                                    ),
                                )
                                Column(
                                    Modifier.align(Alignment.BottomStart).padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Eyebrow("SCHRITT 3 · DIENSTAKTE", Republic.Blue)
                                    Text("Persönliche Stammdaten", style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
                                    Text("Herkunft: ${selectedSystem.name} · ${selectedSystem.region}", style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
                                }
                            }

                            RepublicPanel(Modifier.fillMaxWidth()) {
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
                                        modifier = Modifier.weight(0.38f),
                                        label = { Text("Alter") },
                                        singleLine = true,
                                        shape = Republic.SmallCorner,
                                        isError = age.toIntOrNull()?.let { it !in 18..100 } ?: false,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    )
                                    OutlinedTextField(
                                        value = pronouns,
                                        onValueChange = { pronouns = it.take(24) },
                                        modifier = Modifier.weight(0.62f),
                                        label = { Text("Pronomen (optional)") },
                                        placeholder = { Text("sie/ihr · er/ihm") },
                                        singleLine = true,
                                        shape = Republic.SmallCorner,
                                    )
                                }
                                OutlinedTextField(
                                    value = gender,
                                    onValueChange = { gender = it.take(24) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Geschlecht (optional)") },
                                    singleLine = true,
                                    shape = Republic.SmallCorner,
                                )
                                Box {
                                    PremiumSecondaryButton(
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
                                if (!validName) Caption("Gib mindestens zwei Zeichen für deinen Namen ein.", color = Republic.Amber)
                                if (!validAge) Caption("Das Alter muss zwischen 18 und 100 Jahren liegen.", color = Republic.Amber)
                            }
                        }

                        3 -> {
                            // Step 4: Optionales Porträt
                            Eyebrow("SCHRITT 4 · IDENTITÄT", Republic.Blue)
                            Text("Optionales Dienstporträt", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                            Caption("Du kannst ein lokales Bild mit Zoom und Zuschnitt hinterlegen oder diesen Schritt direkt überspringen. Alle Metadaten (EXIF) werden entfernt.")
                            RepublicPanel(Modifier.fillMaxWidth()) {
                                Column(
                                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Portrait(portrait, name.ifBlank { "RA" }, 104, roleVisual.accent)
                                    Text(
                                        if (portrait == null) "Noch kein eigenes Porträt gewählt" else "Eigenes Porträt bereit",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Republic.Paper,
                                    )
                                    Caption(
                                        if (portrait == null) "Ohne Upload nutzt deine Akte ein klares Dienstmonogramm. Ein Bild kann jederzeit später im Profil ergänzt werden."
                                        else "Das zugeschnittene Bild wird ausschließlich lokal im Spielstand gespeichert.",
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    PremiumSecondaryButton(
                                        label = if (portrait == null) "Bild auswählen" else "Ersetzen",
                                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                        modifier = Modifier.weight(1f),
                                        icon = Glyphs.AddPhotoAlternate,
                                    )
                                    if (portrait != null) {
                                        PremiumDestructiveButton(
                                            label = "Entfernen",
                                            onClick = model::clearDraftPortrait,
                                            modifier = Modifier.weight(0.75f),
                                            icon = Glyphs.Delete,
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            // Step 5: Zusammenfassung & Dienstantritt
                            Eyebrow("SCHRITT 5 · DIENSTANTRITT", Republic.Mint)
                            Text("Kommandoakte prüfen", style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                            Caption("Überprüfe deine Angaben vor dem Start der Kampagne im Jahr 22 VSY.")

                            RepublicPanel(Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Portrait(portrait, name.ifBlank { "RA" }, 64, roleVisual.accent)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(name.trim().ifBlank { "Unbenannt" }, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
                                        RankPlaque(roleVisual.rankLevel, roleVisual.accent, roleVisual.rankLabel, compact = true)
                                        Caption(
                                            buildList {
                                                add(role.label)
                                                add("${age.ifBlank { "34" }} Jahre")
                                                if (pronouns.isNotBlank()) add(pronouns.trim())
                                                if (gender.isNotBlank()) add(gender.trim())
                                            }.joinToString(" · "),
                                        )
                                    }
                                    FactionEmblem(Allegiance.REPUBLIC, size = 34)
                                }
                                RepublicHairline()
                                CompactMetricStrip(
                                    listOf(
                                        Triple("MODUS", mode.label, Republic.Blue),
                                        Triple("HERKUNFT", selectedSystem.name, Republic.Paper),
                                        Triple("STARTJAHR", "22 VSY", Republic.Mint),
                                    ),
                                )
                                Text(roleVisual.scope, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                                Caption(role.description)
                                val ruleBadges = buildList {
                                    if (mode == GameMode.SANDBOX && reserveBudget) add("Erhöhte Startreserven")
                                    if (mode == GameMode.CREATIVE && freeAppointments) add("Freie Ernennungen")
                                    if (mode == GameMode.CREATIVE && unlimitedResources) add("Unbegrenzte Ressourcen")
                                }
                                if (ruleBadges.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ruleBadges.forEach { StatusBadge(it, Republic.Amber) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Persistent Bottom Wizard Bar
        RepublicHairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Republic.Base)
                .padding(horizontal = Republic.Inset, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) {
                PremiumSecondaryButton(
                    label = "Zurück",
                    onClick = { step -= 1 },
                    modifier = Modifier.weight(0.72f).testTag("step_back"),
                    icon = Glyphs.ArrowBack,
                    cooldownMs = 0L,
                )
            }
            if (step < 4) {
                PremiumPrimaryButton(
                    label = if (step == 3 && portrait == null) "Überspringen" else "Weiter",
                    onClick = { step += 1 },
                    modifier = Modifier.weight(1.28f).testTag("step_next"),
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    enabled = canAdvance,
                    disabledReason = if (!canAdvance && step == 2) "Name (mind. 2 Zeichen) und Alter (18–100) erforderlich." else null,
                    cooldownMs = 0L,
                )
            } else {
                PremiumPrimaryButton(
                    label = "Dienst antreten",
                    onClick = ::launchCampaign,
                    modifier = Modifier.weight(1.28f).testTag("start_campaign"),
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    enabled = canAdvance,
                )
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
    var offsetX by remember(bitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(bitmap) { mutableFloatStateOf(0f) }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val shortSide = minOf(bitmap.width, bitmap.height).toFloat()
    val scaleXFactor = bitmap.width / shortSide
    val scaleYFactor = bitmap.height / shortSide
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
                    Eyebrow("PORTRÄTZUSCHNITT", Republic.Blue)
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
                modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f)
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
                Canvas(Modifier.matchParentSize().semantics { contentDescription = "Porträtvorschau zum Zuschneiden" }) {
                    val crop = ascendancy.data.PortraitImporter.cropBounds(bitmap, 0.5f + offsetX, 0.5f + offsetY, zoom)
                    drawImage(
                        imageBitmap,
                        srcOffset = IntOffset(crop.left, crop.top),
                        srcSize = IntSize(crop.width(), crop.height()),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    )
                }
                Canvas(Modifier.matchParentSize()) {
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
private fun Portrait(
    portrait: CommanderPortrait?,
    name: String,
    size: Int,
    accent: Color,
    personId: EntityId? = null,
) {
    val key = portrait?.let { UploadKey(personId, it) }
    var bitmap by remember(key) { mutableStateOf(key?.let { uploads.get(it) }) }
    LaunchedEffect(key) {
        if (key != null && bitmap == null) bitmap = withContext(Dispatchers.IO) { decodeUpload(key) }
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

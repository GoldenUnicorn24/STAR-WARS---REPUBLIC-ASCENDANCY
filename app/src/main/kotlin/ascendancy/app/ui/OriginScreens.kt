package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*

/**
 * RepublicOS 5.0 Interactive Origins Prologue ("Meine Geschichte beginnen").
 *
 * Step 0: Identity, Career Track (5 playable tracks), Homeworld & Rules
 * Steps 1..8: Chapters A (Kindheit), B (Jugend), C (Berufseinstieg), D (Dienstantritt 22 VSY)
 * Step 9: Complete Dossier & Biography Summary before deterministic campaign creation
 */
@Composable
internal fun OriginsPrologueScreen(
    model: CampaignViewModel,
    wide: Boolean,
    onCancel: () -> Unit,
    onComplete: () -> Unit,
) {
    var draft by remember {
        mutableStateOf(model.originDraft ?: OriginDraft())
    }
    val scenes = remember(draft.track, draft.homeworldId, draft.choices, draft.seed) {
        OriginsEngine.scenesFor(draft)
    }
    val totalSteps = OriginsEngine.TOTAL_SCENES + 2 // 0 = setup, 1..8 = scenes, 9 = summary
    val scroll = rememberScrollState()

    fun updateDraft(transform: (OriginDraft) -> OriginDraft) {
        val next = transform(draft)
        draft = next
        model.saveOriginDraft(next)
    }

    LaunchedEffect(draft.stepIndex) {
        scroll.scrollTo(0)
    }

    BackHandler {
        if (draft.stepIndex > 0) {
            updateDraft { it.copy(stepIndex = it.stepIndex - 1) }
        } else {
            onCancel()
        }
    }

    val validName = draft.name.trim().length in 2..40 && draft.name.none(Char::isISOControl)
    val currentScene = if (draft.stepIndex in 1..scenes.size) scenes[draft.stepIndex - 1] else null
    val selectedChoiceId = currentScene?.let { draft.choices[it.id] }
    val allSystemsById = remember { OpeningScenario.systems.associateBy { it.id.value } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Republic.Oled)
            .safeDrawingPadding()
            .testTag("origins_screen"),
    ) {
        // Compact Top Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = Republic.Inset, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = {
                    if (draft.stepIndex > 0) updateDraft { it.copy(stepIndex = it.stepIndex - 1) }
                    else onCancel()
                },
                modifier = Modifier.testTag("origins_back"),
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück", tint = Republic.Paper)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Meine Geschichte",
                    style = MaterialTheme.typography.titleLarge,
                    color = Republic.Paper,
                )
                val subtitle = when {
                    draft.stepIndex == 0 -> "Prolog-Auftakt · Herkunft & Laufbahn"
                    currentScene != null -> "Kapitel ${currentScene.chapter.code} · ${currentScene.chapter.label} (${draft.stepIndex}/${scenes.size})"
                    else -> "Abschluss · Dienstantritt 22 VSY"
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
            }
            TextButton(
                onClick = {
                    model.saveOriginDraft(draft)
                    onCancel()
                },
                modifier = Modifier.testTag("origins_pause_draft"),
            ) {
                Text("Später", color = Republic.Blue)
            }
        }

        // Chapter Progress Strip (A / B / C / D)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Republic.Inset, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OriginChapter.entries.forEachIndexed { idx, chapter ->
                val activeChapter = currentScene?.chapter == chapter
                val passed = when {
                    draft.stepIndex == 0 -> false
                    draft.stepIndex > scenes.size -> true
                    else -> idx < OriginChapter.entries.indexOf(currentScene?.chapter)
                }
                val barColor = when {
                    activeChapter -> Republic.Blue
                    passed -> Republic.Mint
                    else -> Republic.Raised
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(Republic.Pill)
                            .background(barColor),
                    )
                    val shortLabel = when (chapter) {
                        OriginChapter.CHILDHOOD -> "Kindheit"
                        OriginChapter.YOUTH -> "Jugend"
                        OriginChapter.ENTRY -> "Einstieg"
                        OriginChapter.COMMISSION -> "Antritt"
                    }
                    Text(
                        "${chapter.code} · $shortLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activeChapter) Republic.Paper else Republic.Subtle,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Scrollable Body
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = if (wide) 740.dp else 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = Republic.Inset, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when {
                    draft.stepIndex == 0 -> OriginsSetupStep(
                        draft = draft,
                        allSystemsById = allSystemsById,
                        onUpdate = ::updateDraft,
                        onResetDraft = {
                            model.clearOriginDraft()
                            draft = OriginDraft()
                        },
                    )

                    currentScene != null -> OriginsSceneStep(
                        scene = currentScene,
                        selectedChoiceId = selectedChoiceId,
                        onSelect = { choiceId ->
                            updateDraft {
                                it.copy(choices = it.choices + (currentScene.id to choiceId))
                            }
                        },
                    )

                    else -> OriginsSummaryStep(
                        draft = draft,
                        outcome = OriginsEngine.evaluate(draft),
                        allSystemsById = allSystemsById,
                    )
                }
            }
        }

        // Bottom Action Footer
        Surface(
            color = Republic.Base,
            border = BorderStroke(0.75.dp, Republic.Line.copy(alpha = 0.7f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Republic.Inset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (draft.stepIndex == 0) {
                    PrimaryAction(
                        label = "Prolog beginnen",
                        onClick = {
                            if (validName) {
                                val normalizedHome = OriginsEngine.effectiveHomeworld(draft).value
                                updateDraft { it.copy(homeworldId = normalizedHome, stepIndex = 1) }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("origins_begin"),
                        enabled = validName,
                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    )
                } else if (currentScene != null) {
                    SecondaryAction(
                        label = "Zurück",
                        onClick = { updateDraft { it.copy(stepIndex = it.stepIndex - 1) } },
                        modifier = Modifier.weight(0.42f),
                    )
                    key(draft.stepIndex) {
                        PrimaryAction(
                            label = if (draft.stepIndex == scenes.size) "Zum Lebenslauf" else "Weiter",
                            onClick = {
                                if (selectedChoiceId != null) {
                                    updateDraft { it.copy(stepIndex = it.stepIndex + 1) }
                                }
                            },
                            modifier = Modifier.weight(0.58f).testTag("origins_next"),
                            enabled = selectedChoiceId != null,
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                        )
                    }
                } else {
                    SecondaryAction(
                        label = "Überarbeiten",
                        onClick = { updateDraft { it.copy(stepIndex = scenes.size) } },
                        modifier = Modifier.weight(0.42f),
                    )
                    PrimaryAction(
                        label = if (model.busy) "Erstelle Welt …" else "Kampagne starten",
                        onClick = {
                            if (!model.busy && validName) {
                                val outcome = OriginsEngine.evaluate(draft)
                                val rules = draft.rules.takeIf { it.valid } ?: RuleProfile(mode = draft.mode)
                                val commanderDraft = CommanderDraft(
                                    name = draft.name.trim(),
                                    origin = outcome.homeworldId,
                                    age = outcome.chronologicalAge,
                                    pronouns = draft.pronouns.trim(),
                                    portrait = model.draftPortrait,
                                    role = StartingRole.OFFICER,
                                    rules = rules,
                                    gender = draft.gender.trim(),
                                    originOutcome = outcome,
                                )
                                model.start(commanderDraft, onComplete)
                            }
                        },
                        modifier = Modifier.weight(0.58f).testTag("origins_launch_campaign"),
                        enabled = !model.busy && validName,
                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    )
                }
            }
        }
    }
}

@Composable
private fun OriginsSetupStep(
    draft: OriginDraft,
    allSystemsById: Map<String, StarSystem>,
    onUpdate: ((OriginDraft) -> OriginDraft) -> Unit,
    onResetDraft: () -> Unit,
) {
    val homeArt = AssetId(OriginsEngine.effectiveHomeworld(draft).value)
    HeroArtworkBanner(
        assetId = if (hasArtwork(homeArt)) homeArt else ArtCatalog.Opening,
        eyebrow = "INTERAKTIVER PROLOG · 4 KAPITEL BIS 22 VSY",
        title = "Eigene Vorgeschichte prägen",
        subtitle = "Deine Entscheidungen in Kindheit, Jugend und Berufseinstieg bestimmen Startwerte, Mentor, Dienstposten und Biografie.",
        eyebrowColor = Republic.Blue,
    )

    if (draft.choices.isNotEmpty()) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Eyebrow("GESPEICHERTER ENTWURF", Republic.Mint)
                    Caption("${draft.choices.size} von ${OriginsEngine.TOTAL_SCENES} Kapitelszenen bereits beantwortet.")
                }
                TextButton(onClick = onResetDraft, modifier = Modifier.testTag("origins_reset_draft")) {
                    Text("Neu starten", color = Republic.Amber)
                }
            }
        }
    }

    RepublicSectionHeader("Identität", "STAMMDATEN")
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { value -> onUpdate { it.copy(name = value.take(40)) } },
            label = { Text("Name") },
            placeholder = { Text("z. B. Kaelen Ordo oder Mira Vale") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("origins_name_input"),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = draft.pronouns,
                onValueChange = { value -> onUpdate { it.copy(pronouns = value.take(24)) } },
                label = { Text("Pronomen (optional)") },
                placeholder = { Text("er/ihm, sie/ihr") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = draft.gender,
                onValueChange = { value -> onUpdate { it.copy(gender = value.take(24)) } },
                label = { Text("Geschlecht (optional)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
        }
        Caption("Keine pauschalen Boni nach Geschlecht, Pronomen oder Spezies. Alle Startwerte entstehen ausschließlich durch deine Entscheidungen.")
    }

    RepublicSectionHeader("Laufbahn wählen", "5 SPIELBARE WEGE")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OriginTrack.entries.forEach { track ->
            val selected = draft.track == track
            val borderColor = if (selected) Republic.Blue else Republic.Line.copy(alpha = 0.65f)
            Surface(
                onClick = {
                    onUpdate { cur ->
                        val nextHome = if (cur.homeworldId in track.allowedHomeworlds) cur.homeworldId else track.defaultHomeworld
                        val resetChoices = if (cur.track == track) cur.choices else emptyMap()
                        cur.copy(track = track, homeworldId = nextHome, choices = resetChoices)
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("origin_track_${track.name.lowercase()}"),
                shape = Republic.Corner,
                color = if (selected) Republic.Raised else Republic.Base,
                border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, borderColor),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(track.label, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                        if (selected) StatusBadge("Gewählt", Republic.Blue)
                    }
                    Caption(track.subtitle)
                }
            }
        }
    }

    RepublicSectionHeader("Heimatwelt", "PLAUSIBLE HERKUNFT")
    val warning = OriginsEngine.compatibilityWarning(draft.track, draft.homeworldId)
    if (warning != null) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Raised) {
            Eyebrow("HINWEIS ZUR HERKUNFT", Republic.Amber)
            Caption(warning.first)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        draft.track.allowedHomeworlds.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { sysId ->
                    val sys = allSystemsById[sysId]
                    val selected = draft.homeworldId == sysId
                    Surface(
                        onClick = { onUpdate { it.copy(homeworldId = sysId) } },
                        modifier = Modifier.weight(1f),
                        shape = Republic.SmallCorner,
                        color = if (selected) Republic.Raised else Republic.Base,
                        border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, if (selected) Republic.Blue else Republic.Line),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(sys?.name ?: sysId, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                            Text(sys?.region.orEmpty(), style = MaterialTheme.typography.labelSmall, color = Republic.Subtle)
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    RepublicSectionHeader("Spielmodus", "REGELWERK")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GameMode.entries.forEach { gameMode ->
            val selected = draft.mode == gameMode
            Surface(
                onClick = {
                    onUpdate {
                        it.copy(
                            mode = gameMode,
                            rules = RuleProfile(
                                mode = gameMode,
                                reserveBudget = gameMode == GameMode.SANDBOX,
                            ),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                shape = Republic.SmallCorner,
                color = if (selected) Republic.Raised else Republic.Base,
                border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, if (selected) Republic.Blue else Republic.Line),
            ) {
                Box(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(gameMode.label, style = MaterialTheme.typography.labelLarge, color = if (selected) Republic.Paper else Republic.Muted)
                }
            }
        }
    }
}

@Composable
private fun OriginsSceneStep(
    scene: OriginScene,
    selectedChoiceId: String?,
    onSelect: (String) -> Unit,
) {
    val ageBadge = if (scene.biologicalAge != null) {
        "${scene.chronologicalAge} J. chron. · ${scene.biologicalAge} J. biol."
    } else {
        "${scene.chronologicalAge} Jahre"
    }
    HeroArtworkBanner(
        assetId = if (hasArtwork(scene.artworkAssetId)) scene.artworkAssetId else ArtCatalog.Opening,
        eyebrow = "KAPITEL ${scene.chapter.code} · ${scene.yearBby} VSY · $ageBadge",
        title = scene.title,
        subtitle = scene.chapter.label,
        eyebrowColor = Republic.Blue,
    )

    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Text(
            scene.narrative,
            style = MaterialTheme.typography.bodyLarge,
            color = Republic.Paper,
        )
        val reactive = scene.reactiveNote
        if (!reactive.isNullOrBlank()) {
            RepublicHairline()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusBadge("Folge", Republic.Mint)
                Text(
                    reactive,
                    style = MaterialTheme.typography.bodySmall,
                    color = Republic.Mint,
                )
            }
        }
    }

    RepublicSectionHeader("Entscheidung", "${scene.choices.size} OPTIONEN")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        scene.choices.forEachIndexed { idx, choice ->
            val selected = selectedChoiceId == choice.id
            Surface(
                onClick = { onSelect(choice.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("origin_choice_$idx"),
                shape = Republic.Corner,
                color = if (selected) Republic.Raised else Republic.Base,
                border = BorderStroke(
                    if (selected) 1.5.dp else 0.75.dp,
                    if (selected) Republic.Blue else Republic.Line.copy(alpha = 0.7f),
                ),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            choice.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Republic.Paper,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) StatusBadge("Gewählt", Republic.Blue)
                    }
                    Text(
                        choice.consequenceHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = Republic.Blue,
                    )
                }
            }
        }
    }
}

@Composable
private fun OriginsSummaryStep(
    draft: OriginDraft,
    outcome: OriginOutcome,
    allSystemsById: Map<String, StarSystem>,
) {
    val startArt = AssetId(outcome.startSystemId.value)
    val ageText = if (outcome.biologicalAge != null) {
        "${outcome.chronologicalAge} Jahre chronologisch · ${outcome.biologicalAge} Jahre biologisch (Kamino-Reifung)"
    } else {
        "${outcome.chronologicalAge} Jahre (Geboren ${22 + outcome.chronologicalAge} VSY)"
    }
    HeroArtworkBanner(
        assetId = if (hasArtwork(startArt)) startArt else ArtCatalog.Opening,
        eyebrow = "DIENSTANTRITT 22 VSY · ${outcome.track.label.uppercase()}",
        title = draft.name.trim(),
        subtitle = outcome.dutyLabel,
        eyebrowColor = Republic.Mint,
        badge = { StatusBadge(draft.mode.label, Republic.Blue) },
    )

    RepublicSectionHeader("Startakte & Einsatzort", "22 VSY")
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        KeyValueRow("Laufbahn", outcome.track.label)
        KeyValueRow("Alter", ageText)
        KeyValueRow("Heimatwelt", allSystemsById[outcome.homeworldId.value]?.name ?: outcome.homeworldId.value)
        KeyValueRow("Startsystem", allSystemsById[outcome.startSystemId.value]?.name ?: outcome.startSystemId.value)
        KeyValueRow("Persönliches Konto", "${number(outcome.personalCredits)} Credits")
        KeyValueRow("Startruf / Erfahrung", "${outcome.condition.reputation} Ruf · ${outcome.condition.experience} EP")
    }

    RepublicSectionHeader("Geprägte Fähigkeiten", "STARTWERTE")
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Skill.entries.forEachIndexed { idx, skill ->
            if (idx > 0) RepublicHairline()
            val value = outcome.skills[skill]
            SkillBarRow(skill.label, value, accent = if (value >= 55) Republic.Mint else Republic.Blue)
        }
    }

    RepublicSectionHeader("Lebenslauf bis 22 VSY", "${outcome.biography.size} STATIONEN")
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        outcome.biography.forEachIndexed { idx, entry ->
            TimelineEntryRow(
                date = "${entry.yearLabel} · ${entry.ageLabel}",
                category = entry.chapter,
                categoryColor = Republic.Blue,
                title = entry.title,
                subtitle = entry.summary,
                isLast = idx == outcome.biography.lastIndex,
                onClick = null,
            )
        }
    }
}

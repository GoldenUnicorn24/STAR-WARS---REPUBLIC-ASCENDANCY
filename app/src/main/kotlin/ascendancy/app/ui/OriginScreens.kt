package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import ascendancy.app.art.Artwork
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
 * Step 0: the setup form with its pages identity, career (own story only), personal circle and rules.
 * Following steps: the scenes of the own story. Last step: the dossier before the campaign is created.
 */
@Composable
internal fun OriginsPrologueScreen(
    model: CampaignViewModel,
    wide: Boolean,
    onCancel: () -> Unit,
    onComplete: () -> Unit,
) {
    val draft = model.originDraft ?: return
    val preset = draft.template != null
    val scenes = remember(draft) { if (preset) emptyList() else OriginsEngine.scenesFor(draft) }
    val scroll = rememberScrollState()
    // What is unfolded on a page stays unfolded on the way to the dossier and back.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // Holds the change, not a finished copy: identity edits made while the dialog is open survive.
    var replacement by remember { mutableStateOf<((OriginDraft) -> OriginDraft)?>(null) }
    // A reference to a local function (::updateDraft) must not be used here. Kotlin compares such references
    // without their captured variables, so Compose kept the first one together with the first, empty draft.
    val updateDraft: ((OriginDraft) -> OriginDraft) -> Unit = remember(model) {
        { transform ->
            val current = model.originDraft
            if (current != null) {
                if (transform(current).choices.size < current.choices.size) replacement = transform
                else model.updateOriginDraft(transform)
            }
        }
    }
    replacement?.let { change ->
        ConfirmReset({ replacement = null }) { model.updateOriginDraft(change); replacement = null }
    }

    val page = draft.page.takeIf { it in draft.pages } ?: SetupPage.IDENTITY
    val pageIndex = draft.pages.indexOf(page)
    LaunchedEffect(draft.stepIndex, page) {
        scroll.scrollTo(0)
    }
    val back = {
        when {
            draft.stepIndex > 0 -> updateDraft { it.copy(stepIndex = draft.stepIndex - 1) }
            pageIndex > 0 -> updateDraft { it.copy(page = draft.pages[pageIndex - 1]) }
            else -> onCancel()
        }
    }

    BackHandler(onBack = back)

    val validName = draft.name.trim().length in 2..40 && draft.name.none(Char::isISOControl)
    val circleReady = remember(draft) { Encounters.problems(draft).isEmpty() }
    val ageProblem = remember(draft) { StartAge.problem(draft) }
    val blocked = when {
        !validName -> "Gib deiner Figur einen Namen mit 2 bis 40 Zeichen."
        ageProblem != null -> "Das Alter passt noch nicht. Den Grund findest du unter Identität."
        else -> null
    }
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
                onClick = back,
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
                    draft.stepIndex == 0 -> LifePath.entries.find { it.key == draft.template }?.title ?: "Eigene Geschichte"
                    currentScene != null -> "Kapitel ${currentScene.chapter.code} · ${currentScene.chapter.label} (${draft.stepIndex}/${scenes.size})"
                    else -> "Abschluss · Dienstantritt 22 VSY"
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
            }
            TextButton(
                onClick = { model.parkDraft(onCancel) },
                modifier = Modifier.testTag("origins_pause_draft"),
            ) {
                Text("Später", color = Republic.Blue)
            }
        }

        if (draft.stepIndex == 0) SetupSteps(draft.pages, page, validName && ageProblem == null, circleReady) { next -> updateDraft { it.copy(page = next) } }
        else if (!preset) Row(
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
                    Text(
                        chapter.code,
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
                    draft.stepIndex == 0 -> {
                        when (page) {
                            SetupPage.IDENTITY -> IdentityPage(model, draft, updateDraft) { replacement = { it.copy(choices = emptyMap()) } }
                            SetupPage.CAREER -> CareerPage(draft, allSystemsById, updateDraft)
                            SetupPage.CIRCLE -> pages.SaveableStateProvider("circle.${draft.id}") {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { PersonalCircleStep(model, draft, updateDraft) }
                            }
                            SetupPage.RULES -> RulesPage(model, draft, updateDraft)
                            SetupPage.DOSSIER -> OriginsSummaryStep(draft = draft, outcome = draft.startFile(), allSystemsById = allSystemsById)
                        }
                    }

                    currentScene != null -> OriginsSceneStep(
                        scene = currentScene,
                        selectedChoiceId = selectedChoiceId,
                        onSelect = { choiceId ->
                            updateDraft {
                                if (it.choices[currentScene.id] == choiceId) it else it.copy(choices = it.choices.filterKeys { id -> scenes.take(draft.stepIndex).any { s -> s.id == id } } + (currentScene.id to choiceId))
                            }
                        },
                    )

                    else -> OriginsSummaryStep(
                        draft = draft,
                        outcome = draft.startFile(),
                        allSystemsById = allSystemsById,
                    )
                }
            }
        }

        // Two fast taps on the button that turns the page must not press whatever appears under the finger: the second one belongs to the first.
        var turned by remember { mutableLongStateOf(0L) }
        fun settled() = android.os.SystemClock.uptimeMillis() - turned > 300
        // Bottom Action Footer
        Surface(
            color = Republic.Base,
            border = BorderStroke(0.75.dp, Republic.Line.copy(alpha = 0.7f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .noticesAbove()
                    .padding(horizontal = Republic.Inset, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (draft.stepIndex == 0) {
                    val last = page == draft.pages.last()
                    val begin = {
                        turned = android.os.SystemClock.uptimeMillis()
                        if (blocked == null) updateDraft { it.copy(homeworldId = OriginsEngine.effectiveHomeworld(it).value, stepIndex = 1) }
                    }
                    val label = if (preset) "Zur Startakte" else "Zum Prolog"
                    if (last && preset) {
                        SecondaryAction(
                            label = "Zurück",
                            onClick = { if (pageIndex > 0) updateDraft { it.copy(page = draft.pages[pageIndex - 1]) } },
                            modifier = Modifier.weight(0.42f).testTag("origins_prev_page"),
                        )
                        PrimaryAction(
                            label = if (model.busy) "Erstelle Welt …" else "Kampagne starten",
                            onClick = {
                                if (settled() && !model.busy && blocked == null && circleReady) {
                                    model.startFromDraft(onComplete)
                                }
                            },
                            modifier = Modifier.weight(0.58f).testTag("origins_launch_campaign"),
                            enabled = !model.busy && blocked == null && circleReady,
                            disabledReason = blocked ?: if (circleReady) null else "Die Angaben zur eigenen Figur passen noch nicht zusammen.",
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                        )
                    } else if (last) {
                        SecondaryAction(
                            label = "Zurück",
                            onClick = { if (pageIndex > 0) updateDraft { it.copy(page = draft.pages[pageIndex - 1]) } },
                            modifier = Modifier.weight(0.42f).testTag("origins_prev_page"),
                        )
                        PrimaryAction(label, begin, Modifier.weight(0.58f).testTag("origins_begin"), Icons.AutoMirrored.Outlined.ArrowForward, blocked == null, blocked)
                    } else {
                        SecondaryAction(label, begin, Modifier.weight(0.5f).testTag("origins_begin"), enabled = blocked == null)
                        // A new button for every page, or the protection against double taps swallows the next one.
                        key(page) {
                            PrimaryAction("Weiter", { updateDraft { it.copy(page = draft.pages[pageIndex + 1]) } }, Modifier.weight(0.5f).testTag("origins_next_page"),
                                Icons.AutoMirrored.Outlined.ArrowForward)
                        }
                    }
                } else if (currentScene != null) {
                    SecondaryAction(
                        label = "Zurück",
                        onClick = { updateDraft { it.copy(stepIndex = draft.stepIndex - 1) } },
                        modifier = Modifier.weight(0.42f),
                    )
                    key(draft.stepIndex) {
                        PrimaryAction(
                            label = if (draft.stepIndex == scenes.size) "Zum Lebenslauf" else "Weiter",
                            onClick = {
                                if (selectedChoiceId != null) {
                                    updateDraft { it.copy(stepIndex = draft.stepIndex + 1) }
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
                        onClick = { if (settled()) updateDraft { it.copy(stepIndex = scenes.size) } },
                        modifier = Modifier.weight(0.42f),
                    )
                    PrimaryAction(
                        label = if (model.busy) "Erstelle Welt …" else "Kampagne starten",
                        onClick = {
                            if (settled() && !model.busy && blocked == null && circleReady) {
                                model.startFromDraft(onComplete)
                            }
                        },
                        modifier = Modifier.weight(0.58f).testTag("origins_launch_campaign"),
                        enabled = !model.busy && blocked == null && circleReady,
                        disabledReason = blocked ?: if (circleReady) null else "Die Angaben zur eigenen Figur passen noch nicht zusammen. Unter Überarbeiten kannst du sie ändern.",
                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    )
                }
            }
        }
    }
}

/** Where the player is in the form. Every page can be opened directly; amber marks a page with an open question. */
@Composable
private fun SetupSteps(pages: List<SetupPage>, current: SetupPage, identity: Boolean, circle: Boolean, open: (SetupPage) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = Republic.Inset), horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    pages.forEach { page ->
        val active = page == current
        val fine = when (page) { SetupPage.IDENTITY -> identity; SetupPage.CIRCLE -> circle; else -> true }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(Republic.SmallCorner).clickable(onClickLabel = "Seite ${page.label} öffnen") { open(page) }.testTag("setup_${page.name}"),
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(Republic.Pill).background(if (active) Republic.Blue else if (fine) Republic.Elevated else Republic.Amber))
            Spacer(Modifier.height(7.dp))
            // Four names do not fit side by side in very large type. Then the number stands for the name, which the screen reader still says.
            val large = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
            Text(if (large) "${pages.indexOf(page) + 1}" else page.label, if (large) Modifier.semantics { contentDescription = page.label } else Modifier, style = MaterialTheme.typography.labelMedium, color = if (active) Republic.Paper else if (fine) Republic.Subtle else Republic.Amber,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun IdentityPage(model: CampaignViewModel, draft: OriginDraft, onUpdate: ((OriginDraft) -> OriginDraft) -> Unit, onResetDraft: () -> Unit) {
    if (draft.template == null && draft.choices.isNotEmpty()) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Caption("${draft.choices.size} von ${OriginsEngine.scenesFor(draft).size} Szenen beantwortet", Modifier.weight(1f))
        TextButton(onClick = onResetDraft, modifier = Modifier.testTag("origins_reset_draft")) { Text("Neu starten", color = Republic.Amber) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Text("Wer bist du?", style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        Caption(if (draft.template == null) "Eigene Vorgeschichte prägen" else "Ein Name genügt. Alles Weitere hat einen Vorschlag, den du ändern kannst.")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Os.l), verticalAlignment = Alignment.CenterVertically) {
        Portrait(draft.portrait, draft.name.ifBlank { "?" }, 104, Republic.Blue)
        OutlinedTextField(
            value = draft.name,
            onValueChange = { value -> onUpdate { it.copy(name = value.take(40)) } },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("origins_name_input"),
        )
    }
    val selectedGender = CharacterGrammar.fromGender(draft.gender)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CharacterGender.entries.forEach { chosen -> PremiumFilterChip(chosen.label, selectedGender == chosen, { onUpdate { it.copy(gender = chosen.label, pronouns = chosen.pronouns) } }, Modifier.testTag("gender_${chosen.name.lowercase()}").semantics { selected = selectedGender == chosen }) }
    }
    val stated = remember(draft) { StartAge.problem(draft) } != null
    // A name is enough to begin. Everything with a proposal lies one touch deeper, and opens by itself when something does not fit.
    Disclosure("Alter und Aussehen", "Optional. Beides hat einen passenden Vorschlag.", "identity_more", open = stated || draft.age != null) {
    val suggestion = remember(draft.template, draft.track, draft.homeworldId, draft.choices, draft.practice) { StartAge.suggested(draft) }
    val limits = remember(draft.template, draft.track) { StartAge.limits(draft) }
    val problem = remember(draft) { StartAge.problem(draft) }
    val age = draft.age ?: suggestion
    AgeField(
        label = "Alter beim Dienstantritt", tag = "age_input", value = draft.age, suggestion = suggestion,
        quick = if (limits.clone) limits.career.toList() else listOf(16, 18, 20, 23, 30, 40, 55, 70).filter { it in limits.career },
        problem = problem, remark = remember(draft) { StartAge.remark(draft) },
        detail = if (limits.clone) "$age Lebensjahre, körperlich etwa ${age * 2} · Kamino ${22 + age} VSY" else "geboren ${22 + age} VSY",
    ) { value -> onUpdate { it.copy(age = value) } }
    OsSection("Aussehen")
    PortraitEditor(model, draft)
    }
    if (draft.template == null) OutlinedTextField(draft.note, { value -> onUpdate { it.copy(note = value.take(400)) } },
        Modifier.fillMaxWidth().testTag("origins_note_input"), label = { Text("Persönliche Notiz · lokal") })
    Caption("Geschlecht bestimmt die automatische deutsche Grammatik. Alter und Geschlecht bringen keine Spielwerte-Nachteile.", color = Republic.Subtle)
}

/**
 * A number the player can type, step or pick. While it is being typed it may be empty or out of range:
 * nothing is corrected under the keyboard, the reason stands below the field instead.
 */
@Composable
internal fun AgeField(
    label: String, tag: String, value: Int?, suggestion: Int?, quick: List<Int>, problem: String?, remark: String?, detail: String, change: (Int?) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val age = value ?: suggestion ?: 0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value?.toString().orEmpty(),
            onValueChange = { text -> change(text.filter(Char::isDigit).take(3).toIntOrNull()) },
            label = { Text(label) },
            placeholder = suggestion?.let { { Text("$it") } },
            suffix = { Text("Jahre") },
            singleLine = true, isError = problem != null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            modifier = Modifier.weight(1f).testTag(tag),
        )
        Stepper(Glyphs.Remove, "Ein Jahr jünger", "${tag}_less", age > 1) { change(age - 1) }
        Stepper(Glyphs.Add, "Ein Jahr älter", "${tag}_more", age < 120) { change(age + 1) }
    }
    FilterLine(quick.map { "$it" } + listOfNotNull(suggestion?.let { "Vorschlag · $it" }), if (value == null && suggestion != null) "Vorschlag · $suggestion" else "$value") { label ->
        change(if (label.startsWith("Vorschlag")) null else label.toInt()) }
    when {
        problem != null -> Caption(problem, Modifier.testTag("${tag}_problem"), color = Republic.Amber)
        remark != null -> Caption("$detail. $remark")
        else -> Caption(detail)
    }
}

@Composable
private fun Stepper(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String, enabled: Boolean, onClick: () -> Unit) = Surface(
    onClick = onClick, enabled = enabled, modifier = Modifier.size(52.dp).testTag(tag), shape = Republic.SmallCorner, color = Republic.Raised,
) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(20.dp), tint = if (enabled) Republic.Paper else Republic.Subtle) } }

@Composable
private fun CareerPage(draft: OriginDraft, allSystemsById: Map<String, StarSystem>, onUpdate: ((OriginDraft) -> OriginDraft) -> Unit) {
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
                        onClick = { onUpdate { if (sysId == it.homeworldId) it else it.copy(homeworldId = sysId, choices = emptyMap()) } },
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

}

@Composable
private fun RulesPage(model: CampaignViewModel, draft: OriginDraft, onUpdate: ((OriginDraft) -> OriginDraft) -> Unit) {
    OsSection("Spielweise")
    Column {
        OsRow("Geführtes Spiel", "Tagesziele für die ersten drei Tage und kurze Hinweise. Empfohlen.", Modifier.testTag("play_guided"), chosen = draft.guided) { onUpdate { it.copy(guided = true) } }
        OsRow("Freies Spiel", "Ohne Ziele und Hinweise. Alle Funktionen sind dieselben, und du kannst später wechseln.", Modifier.testTag("play_free"), chosen = !draft.guided) { onUpdate { it.copy(guided = false) } }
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
                            // The reserve belongs to the sandbox. Every other funding is valid everywhere.
                            rules = RuleProfile(gameMode).funded(it.rules.funding.takeIf { f -> f != Funding.RESERVE || gameMode == GameMode.SANDBOX } ?: Funding.STANDARD).copy(difficulty = it.rules.difficulty),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
                shape = Republic.SmallCorner,
                color = if (selected) Republic.Raised else Republic.Base,
                border = BorderStroke(if (selected) 1.25.dp else 0.75.dp, if (selected) Republic.Blue else Republic.Line),
            ) {
                Box(Modifier.padding(vertical = 12.dp, horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(if (gameMode == GameMode.CREATIVE) "Kreativ" else gameMode.label, style = MaterialTheme.typography.labelLarge, color = if (selected) Republic.Paper else Republic.Muted)
                }
            }
        }
    }
    Caption(modeDescription(draft.mode))
    fun rule(update: (RuleProfile) -> RuleProfile) = onUpdate { it.copy(rules = update(it.rules)) }
    val rules = draft.rules
    if (draft.mode == GameMode.CREATIVE) {
        TextButton({ rule { it.copy(freeAppointments = !it.freeAppointments) } }) {
            Text("Freie Ernennungen · " + if (rules.freeAppointments) "an" else "aus")
        }
        TextButton({ rule { it.copy(unlimitedResources = !it.unlimitedResources) } }) {
            Text("Unbegrenzte Ressourcen · " + if (rules.unlimitedResources) "an" else "aus")
        }
    }
    RepublicSectionHeader("Dienstmittel")
    Column {
        Funding.entries.filter { it != Funding.RESERVE || draft.mode == GameMode.SANDBOX }.forEach { funding ->
            val start = Finance.start(funding, Allegiance.REPUBLIC)
            OsRow(funding.label + if (funding == Funding.BUILDUP) " · empfohlen" else "", "${number(start.credits)} Credits, ${number(start.alloy)} Legierung, ${number(start.fuel)} Treibstoff für ein republikanisches Kommando",
                Modifier.testTag("funding_${funding.name}"), chosen = rules.funding == funding) { rule { it.funded(funding) } }
        }
    }
    Caption(rules.funding.text)
    OsSection("Schwierigkeit")
    FilterLine(Difficulty.entries.map { it.label }, rules.difficulty.label) { l -> rule { it.copy(difficulty = Difficulty.entries.first { d -> d.label == l }) } }
    Caption(rules.difficulty.text + " Später jederzeit unter Mehr, Spielweise und Tagesziele zu ändern.", Modifier.testTag("difficulty_text"))
    ScenarioSection(model, draft, onUpdate)
}

/** The starting position of an own scenario and the file it can be kept in. A career has none of it. */
@Composable
private fun ScenarioSection(model: CampaignViewModel, draft: OriginDraft, onUpdate: ((OriginDraft) -> OriginDraft) -> Unit) = Disclosure("Eigenes Szenario", if (draft.setup.plain) "Ausgangslage ändern, als Datei sichern" else "Ausgangslage geändert", "scenario") {
    val setup = draft.setup; val career = draft.mode == GameMode.CAREER; val path = LifePath.entries.find { it.key == draft.template }
    fun change(next: (StartSetup) -> StartSetup) = onUpdate { it.copy(setup = next(it.setup)) }
    if (career) Caption("Eine eigene Ausgangslage gibt es in der Sandbox und im Kreativmodus. Sichern kannst du deinen Entwurf in jedem Modus.")
    else Column(verticalArrangement = Arrangement.spacedBy(Os.m)) {
        if (ascendancy.simulation.ScenarioDesk.leads(path)) { val side = if (path == LifePath.CIS) Allegiance.SEPARATIST else Allegiance.REPUBLIC
            OsSection("Zusätzliche Schiffe", note = "${setup.ships.values.sum()} von ${StartSetup.MOST}")
            NavalCatalog.profiles.values.filter { it.allegiance == side }.forEach { p -> val n = setup.ships[p.hull.id] ?: 0
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { Text(p.hull.name, Modifier.weight(1f), style = Os.body, color = if (n > 0) Os.text else Os.quiet)
                    IconButton({ change { it.copy(ships = if (n <= 1) it.ships - p.hull.id else it.ships + (p.hull.id to n - 1)) } }, Modifier.size(48.dp).testTag("setup_less_${p.hull.id.value}"), enabled = n > 0) { Icon(Glyphs.Remove, "${p.hull.name} weniger", tint = if (n > 0) Os.action else Os.quiet) }
                    Text("$n", style = MaterialTheme.typography.titleMedium, color = Os.text)
                    IconButton({ change { it.copy(ships = it.ships + (p.hull.id to n + 1)) } }, Modifier.size(48.dp).testTag("setup_more_${p.hull.id.value}"), enabled = n < 6 && setup.ships.values.sum() < StartSetup.MOST) { Icon(Glyphs.Add, "${p.hull.name} mehr", tint = Os.action) } } } }
        OsSection("Startmittel"); FilterLine(listOf("50 %", "100 %", "150 %", "300 %"), "${setup.funds} %") { l -> change { it.copy(funds = l.removeSuffix(" %").toInt()) } }
        OsSection("Zustand der Welten"); FilterLine(listOf("Verwüstet", "Wie üblich", "Blühend"), when { setup.prosperity < 0 -> "Verwüstet"; setup.prosperity > 0 -> "Blühend"; else -> "Wie üblich" }) { l -> change { it.copy(prosperity = when (l) { "Verwüstet" -> -25; "Blühend" -> 15; else -> 0 }) } }
        OsSection("Sicherheit"); FilterLine(listOf("Unruhig", "Wie üblich", "Ruhig"), when { setup.order < 0 -> "Unruhig"; setup.order > 0 -> "Ruhig"; else -> "Wie üblich" }) { l -> change { it.copy(order = when (l) { "Unruhig" -> -25; "Ruhig" -> 15; else -> 0 }) } }
        PremiumTextField(setup.goal, { t -> change { it.copy(goal = t.take(StartSetup.GOAL)) } }, "Dein Ziel, es steht am Anfang der Chronik", Modifier.fillMaxWidth().testTag("setup_goal"), singleLine = false) }
    var name by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) model.saveScenario(uri, name) }
    PremiumTextField(name, { name = it.take(40) }, "Name des Szenarios", Modifier.fillMaxWidth().padding(top = Os.m).testTag("scenario_name"))
    val problem = remember(draft, name) { ascendancy.data.ScenarioFile.problem(ascendancy.data.Scenario(name, draft = draft)) }
    SecondaryAction("Als Datei sichern", { saver.launch(name.trim().replace(Regex("[^A-Za-zÄÖÜäöüß0-9 _-]"), "").ifBlank { "Szenario" } + ".${ascendancy.data.ScenarioFile.EXTENSION}") }, Modifier.fillMaxWidth().padding(top = Os.s).testTag("scenario_save"), Glyphs.Save, problem == null && !model.busy, problem)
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
    // The dossier stays readable and NEVER crashes even when name, age, or companion fields are still incomplete.
    val draftIssues = remember(draft) {
        buildList {
            if (draft.name.trim().length !in 2..40 || draft.name.any(Char::isISOControl)) add("Name fehlt oder ungültig (2–40 Zeichen).")
            StartAge.problem(draft)?.let(::add)
            addAll(Encounters.problems(draft))
        }
    }
    val preview = remember(draft) {
        val validNameDraft = if (draft.name.trim().length in 2..40 && draft.name.none(Char::isISOControl)) draft else draft.copy(name = "Vorschau")
        val validAgeDraft = if (StartAge.problem(validNameDraft) == null) validNameDraft else validNameDraft.copy(age = StartAge.suggested(validNameDraft))
        val safe = if (Encounters.problems(validAgeDraft).isEmpty()) validAgeDraft else validAgeDraft.copy(circle = CircleMode.NONE)
        runCatching { OpeningScenario.create(safe.commander()) }.getOrNull()
    }
    if (draftIssues.isNotEmpty()) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            Text("Startakte-Vorschau · noch offene Angaben", style = MaterialTheme.typography.titleSmall, color = Republic.Amber)
            draftIssues.forEach { issue -> Caption("• " + issue) }
        }
    }
    if (preview == null) return
    val career = preview.player.originTrack ?: outcome.track.label
    HeroArtworkBanner(
        assetId = if (hasArtwork(startArt)) startArt else ArtCatalog.Opening,
        eyebrow = "DIENSTANTRITT 22 VSY · ${career.uppercase()}",
        title = draft.name.trim(),
        subtitle = outcome.dutyLabel,
        eyebrowColor = Republic.Mint,
        badge = { StatusBadge(draft.mode.label, Republic.Blue) },
    )

    // First what the player needs to know to begin. Every number behind it is one touch further.
    val seat = preview.responsibilities(preview.playerId).firstOrNull { it.military }?.post ?: preview.activePositionsOf(preview.playerId).firstOrNull()
    RepublicPanel(Modifier.fillMaxWidth().testTag("dossier_summary"), color = Republic.Base) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Portrait(draft.portrait, draft.name, 56, Republic.Blue)
            Column {
                Text(draft.name.trim(), style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption(listOfNotNull(preview.primaryRank(preview.playerId)?.name, preview.playerFaction.name).joinToString(" · "))
            }
        }
        KeyValueRow("Dein Amt", seat?.name ?: preview.player.duty)
        KeyValueRow("Beginn", (allSystemsById[outcome.startSystemId.value]?.name ?: outcome.startSystemId.value) + ", 22 VSY")
        val led = preview.fleets.filter { preview.attended(it) }.map { it.name } + preview.groundFormations.filter { preview.canCommandGround(preview.playerId, it) && !it.garrison && preview.autonomous(it.organizationId) == null }.map { it.name }
        if (led.isNotEmpty()) KeyValueRow("Du führst", if (led.size <= 3) led.joinToString() else "${led.take(2).joinToString()} und ${led.size - 2} weitere")
        ascendancy.simulation.DutyDesk.current(preview)?.let { KeyValueRow("Erster Auftrag", it.title) }
        if (preview.responsibilities(preview.playerId).any { it.military }) KeyValueRow("Dienstkonto", "${preview.rules.funding.label} · ${number(preview.account.balance.credits)} Credits")
        KeyValueRow("Privat", "${number(outcome.personalCredits)} Credits")
    }

    RepublicSectionHeader("Deine Begleitung")
    if (draft.circle == CircleMode.PARTNER) RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (Encounters.companion in preview.peopleById) PersonPortrait(preview, Encounters.companion, 56) else DraftPortrait(draft.companion, 56)
            Column {
                Text(draft.companion.name.trim(), style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption("${draft.companion.grade.label} · ${draft.companion.career.label} · ${draft.companion.age} Jahre")
            }
        }
        val official = preview.officialAssignments.firstOrNull()
        val post = ServicePosts.current(preview, Encounters.companion)
        if (official != null) {
            KeyValueRow("Ab dem ersten Tag", if (official.mentorshipId != null) "in deiner Ausbildung" else if (official.superiorId == preview.playerId) "dir unterstellt" else "im selben Dienst")
            KeyValueRow("Erteilt von", official.assigningInstitution)
            Disclosure("Dienststellung und Rechte", post?.name, "dossier_assignment") { AssignmentFacts(preview, official) }
        } else {
            KeyValueRow("Zu Beginn", if (Encounters.companion in preview.unmet) "noch unbekannt · " + draft.companion.meeting.label else draft.companion.meeting.label)
            KeyValueRow("Zuteilung", when { post != null -> post.name; preview.wish != null -> "Wunsch, wartet auf dein Kommando"; else -> "keine, lebt unabhängig" })
            preview.peopleById[Encounters.companion]?.let { KeyValueRow("Standort", allSystemsById[it.locationId.value]?.name ?: it.locationId.value) }
        }
    } else Caption(draft.circle.description)
    CompanionNotes(draft)

    Disclosure("Laufbahn im Einzelnen", "$career · ${outcome.chronologicalAge} Jahre", "dossier_details") {
        KeyValueRow("Fraktion", preview.playerFaction.name)
        KeyValueRow("Organisation", preview.organizationsById.getValue(outcome.organizationId).name)
        KeyValueRow("Mandat", when {
            preview.fleets.any { preview.canCommand(preview.playerId, it) } ->
                preview.fleets.filter { preview.canCommand(preview.playerId, it) }.joinToString { it.name }
            preview.groundFormations.any { preview.canCommandGround(preview.playerId, it) } ->
                preview.groundFormations.filter { preview.canCommandGround(preview.playerId, it) }.joinToString { it.name }
            else -> "Persönlicher Dienst · kein Verbandskommando"
        })
        preview.responsibilities(preview.playerId).forEach { duty ->
            val rank = preview.membershipsByPerson[preview.playerId].orEmpty().find { it.organizationId == duty.post.organizationId }
            KeyValueRow(preview.ranksById[rank?.rankId]?.name ?: "Amt", duty.post.name)
        }
        if (preview.responsibilities(preview.playerId).any { it.military }) KeyValueRow("Dienstmittel", "${preview.rules.funding.label} · ${number(preview.account.balance.credits)} Credits")
        KeyValueRow("Mentor", preview.peopleById[outcome.mentorId]?.name ?: "–")
        preview.relationships.filter { it.from == preview.playerId && it.to != outcome.mentorId }.forEach {
            KeyValueRow(if (RelationshipType.FRIEND in it.types) "Freundschaft" else "Dienstkontakt",
                preview.peopleById.getValue(it.to).name)
        }
        KeyValueRow("Vertrauen / Respekt", "${outcome.mentorTrust} / ${outcome.mentorRespect}")
        KeyValueRow("Laufbahn", career)
        KeyValueRow("Alter", ageText)
        KeyValueRow("Heimatwelt", allSystemsById[outcome.homeworldId.value]?.name ?: outcome.homeworldId.value)
        val commandMandate = ServicePosts.command(preview, preview.playerId)
        val mandateSummary = when {
            commandMandate != null -> commandMandate.post.name + " (" + commandMandate.fleets.size + " Flotten, " + commandMandate.formations.size + " Verbände)"
            preview.responsibilities(preview.playerId).any { it.military } -> "Dienstposten ohne eigenes Flottenmandat"
            else -> "Kein militärisches Kommandomandat"
        }
        KeyValueRow("Mandat", mandateSummary)
        val startFleet = commandMandate?.fleets?.firstOrNull()
        val startShip = startFleet?.let { fl -> preview.ships.find { it.id == fl.flagshipId } ?: preview.ships.firstOrNull { it.fleetId == fl.id } }
            ?: preview.ships.firstOrNull { it.commanderId == preview.playerId }
        val startFormation = commandMandate?.formations?.firstOrNull() ?: preview.groundFormations.firstOrNull { it.commanderId == preview.playerId }
        startShip?.let { KeyValueRow("Schiff", it.name) }
        startFleet?.let { KeyValueRow("Flotte", it.name) }
        startFormation?.let { KeyValueRow("Verband", it.name) }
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

@Composable
private fun PortraitEditor(model: CampaignViewModel, draft: OriginDraft) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri)
    }
    FaceChooser(draft.gender) { model.choosePortrait(it) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }, contentPadding = PaddingValues(end = Os.l)) { Text(if (draft.portrait == null) "Profilbild wählen (optional)" else "Bild ersetzen") }
        if (draft.portrait != null) TextButton(model::clearDraftPortrait) { Text("Entfernen") }
    }
}

@Composable
private fun ConfirmReset(cancel: () -> Unit, proceed: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text("Entscheidungen ersetzen?") },
        text = { Text("Die bisherigen Entscheidungen werden überschrieben. Name, Bilder und die Angaben zu deinem Umfeld bleiben erhalten.") },
        confirmButton = { TextButton(proceed) { Text("Ersetzen") } },
        dismissButton = { TextButton(cancel) { Text("Abbrechen") } })
}

/** New campaigns of the playtest start with the build-up rules. The page with the rules shows and changes it. */
private fun OriginDraft.recommended() = copy(rules = rules.funded(Funding.BUILDUP))

@Composable
internal fun StoryPicker(model: CampaignViewModel, back: () -> Unit, onStartOrigins: () -> Unit) {
    // Turning the phone must not lead back from the prepared stories to the first page.
    var templates by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<OriginDraft?>(null) }
    // This page stays touchable while the next one fades in. A second tap must not ask to replace the new draft.
    var leaving by remember { mutableStateOf(false) }
    val previous = model.originDraft
    // A tap while something is still being loaded is kept and carried out right after. It used to be dropped without a word.
    var wanted by remember { mutableStateOf<OriginDraft?>(null) }
    fun choose(draft: OriginDraft) {
        if (leaving) return
        if (model.busy) { wanted = draft; return }
        val previous = model.originDraft
        if (previous != null) pending = draft.copy(id = previous.id, name = previous.name, portrait = previous.portrait,
            pronouns = previous.pronouns, gender = previous.gender, rules = previous.rules, mode = previous.mode,
            note = previous.note, circle = previous.circle, companion = previous.companion, age = previous.age)
        else { leaving = true; model.replaceOriginDraft(draft); onStartOrigins() }
    }
    LaunchedEffect(model.busy, wanted) { val draft = wanted; if (draft != null && !model.busy) { wanted = null; choose(draft) } }
    // Whoever comes back before the next page has faded in finds this one working again.
    LaunchedEffect(leaving) { if (leaving) { kotlinx.coroutines.delay(800); leaving = false } }
    pending?.let { next ->
        ConfirmReset({ pending = null }) { leaving = true; model.replaceOriginDraft(next); pending = null; onStartOrigins() }
    }
    Column(Modifier.fillMaxSize().deck().safeDrawingPadding()
        .verticalScroll(rememberScrollState()).padding(horizontal = Republic.Inset, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box {
            Stage("22 VSY", "Neue Karriere", Modifier.bleed(top = 16.dp), "Vierzehn Wege in denselben Krieg. Alle führen in dieselbe Galaxis.", height = 208.dp, media = { Artwork(ArtCatalog.Opening, Modifier.matchParentSize()) })
            PremiumTertiaryButton("Zurück", back, Modifier, color = Republic.Paper)
        }
        if (previous != null) {
            Caption(previous.name.ifBlank { "Unbenannt" } + " · " + previous.track.label)
            PrimaryAction("Entwurf fortsetzen", onStartOrigins, Modifier.fillMaxWidth(), enabled = !model.busy)
        }
        if (previous != null || model.otherDraft != null) {
            val alternate = model.otherDraft
            TextButton({ model.switchDrafts() }, enabled = !model.busy) {
                Text(if (alternate == null) "Entwurf parken und neu beginnen"
                    else "Entwurf wechseln · " + alternate.name.ifBlank { alternate.track.label })
            }
        }
        OsSection("Sofort im Geschehen")
        Caption("Vordefinierte Geschichte: mit Verband, Werft und Aufbau-Regeln. Name, Alter, Bild und Umfeld legst du selbst fest, einen langen Prolog gibt es nicht.")
        for ((path, art, text) in listOf(
            Triple(LifePath.JEDI_GENERAL, "ship.venator", "Flotte, Landungsregiment, Werft und Ausbildung"),
            Triple(LifePath.COMMANDER, "ship.arquitens", "Einsatzverband, Landungsregiment und Werft")))
            PathCard(path, path.title, text, AssetId(art), Modifier.testTag("recommended_${path.name}")) { choose(path.draft().recommended()) }
        OsSection("Deine eigene Geschichte")
        Caption("Acht Kapitel von der Kindheit bis zum Dienstantritt. Was du entscheidest, prägt Fähigkeiten, Freundschaften und den ersten Posten.")
        LeadAction(previous == null, "Eigene Geschichte erzählen", { choose(OriginDraft(catalog = 2).recommended()) }, Modifier.fillMaxWidth().testTag("own_story"))
        QuietAction(if (templates) "Weniger zeigen" else "Alle ${LifePath.entries.size} Wege zeigen", true, Modifier.testTag("templates")) { templates = !templates }
        val opener = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) model.openScenario(uri) { draft -> if (model.originDraft != null) pending = draft else { leaving = true; model.replaceOriginDraft(draft); onStartOrigins() } } }
        QuietAction("Szenario aus Datei öffnen", !model.busy, Modifier.testTag("scenario_open")) { opener.launch(arrayOf("*/*")) }
        model.notice?.let { Text(it, Modifier.testTag("picker_notice"), style = Os.body, color = Os.warning) }
        if (templates) LifePath.entries.groupBy { path -> when (path.draft().startFile().factionId.value) { "faction.cis" -> Allegiance.SEPARATIST; "faction.neutral" -> Allegiance.NEUTRAL; else -> Allegiance.REPUBLIC } }.toSortedMap().forEach { (side, paths) ->
            Overline(when (side) { Allegiance.SEPARATIST -> "Konföderation"; Allegiance.NEUTRAL -> "Neutrale Welten"; else -> "Republik" }, allegianceColor(side), Modifier.padding(top = Os.s))
            Column { paths.forEach { path -> val file = remember(path) { path.draft().startFile() }; val start = remember(path) { OpeningScenario.systems.first { it.id == file.startSystemId } }
                OsRow(path.title, (if (path.track == OriginTrack.NAVY) path.role.description else file.dutyLabel) + "\nBeginn auf ${start.name}", Modifier.testTag(path.key), lead = { Box(Modifier.size(72.dp, 56.dp).plate(Republic.Raised, Republic.SmallPlate)) { PlaceBackdrop(start.artwork ?: AssetId(start.id.value), allegianceColor(side)) } }) { choose(path.draft().recommended()) } } }
        }
    }
}

/** One way into the game: the world where it begins, and for a command also the ship. */
@Composable
private fun PathCard(path: LifePath, title: String, text: String, ship: AssetId?, modifier: Modifier = Modifier, note: String? = null, tint: Color = Republic.Metal, choose: () -> Unit) {
    val start = remember(path) { path.draft().startFile().startSystemId }
    val place = remember(start) { OpeningScenario.systems.first { it.id == start } }
    Box(modifier.fillMaxWidth().plate(Republic.Base).clickable(role = Role.Button, onClickLabel = "Wählen", onClick = choose)) {
        Box(Modifier.matchParentSize()) {
            PlaceBackdrop(place.artwork ?: AssetId(place.id.value), tint)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Republic.Base.copy(alpha = 0.96f), Republic.Base.copy(alpha = 0.72f), Republic.Base.copy(alpha = 0.2f)))))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = if (ship != null) 132.dp else 104.dp).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Overline(note ?: "Beginn auf ${place.name}", tint)
                Text(title, style = MaterialTheme.typography.titleLarge, color = Os.text)
                Text(text, style = Os.body, color = Os.quiet)
            }
            if (ship != null && hasArtwork(ship, variant = "cutout") && !largeType()) Artwork(ship, Modifier.size(132.dp, 92.dp), variant = "cutout", contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        }
    }
}

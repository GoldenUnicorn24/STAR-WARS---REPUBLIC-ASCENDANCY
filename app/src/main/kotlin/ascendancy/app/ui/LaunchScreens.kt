package ascendancy.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.AssetId
import ascendancy.model.CommanderDraft
import ascendancy.model.CommanderPortrait
import ascendancy.model.EntityId
import ascendancy.model.OpeningScenario
import ascendancy.model.Person
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

@Composable
internal fun MainMenu(
    wide: Boolean,
    commander: String?,
    hour: Long?,
    loading: Boolean,
    onNew: () -> Unit,
    onContinue: () -> Unit,
    onSlots: () -> Unit,
    onSettings: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        val backdrop = if (wide) Modifier.fillMaxSize() else Modifier.fillMaxWidth().fillMaxHeight(.68f)
        Box(backdrop) {
            Artwork(ArtCatalog.Opening, Modifier.fillMaxSize(), alignment = Alignment.TopEnd)
            val shade = if (wide) Brush.horizontalGradient(
                0f to Republic.Oled, 0.39f to Republic.Oled.copy(alpha = 0.90f), 1f to Color.Transparent,
            ) else Brush.verticalGradient(
                0f to Republic.Oled.copy(alpha = .14f), .33f to Color.Transparent,
                .52f to Republic.Oled.copy(alpha = .52f), .79f to Republic.Oled.copy(alpha = .79f),
                1f to Republic.Oled,
            )
            Box(Modifier.matchParentSize().background(shade))
        }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val opening = if (wide) 16.dp else minOf(248.dp, maxHeight * .33f)
            Column(
                Modifier.fillMaxHeight().widthIn(max = if (wide) 500.dp else 550.dp)
                    .verticalScroll(rememberScrollState()).padding(horizontal = if (wide) 38.dp else 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Spacer(Modifier.height(opening))
                StatusText("22 VSY · REPUBLIKANISCHER DIENST", Republic.Blue)
                Column {
                    Text("REPUBLIC", style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.Light,
                    ))
                    Text("ASCENDANCY", style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold,
                    ), color = Republic.Paper)
                }
                Text("Übernimm das Kommando im Kern der Galaxis.", style = MaterialTheme.typography.bodyLarge, color = Republic.Muted)
                Spacer(Modifier.height(8.dp))
                if (commander != null && hour != null) {
                    PrimaryAction("Fortsetzen", onContinue, Modifier.fillMaxWidth(), Icons.AutoMirrored.Outlined.ArrowForward)
                    Caption("$commander · ${timestamp(hour)}")
                    SecondaryAction("Neues Spiel", onNew, Modifier.fillMaxWidth(), enabled = !loading)
                } else {
                    PrimaryAction(
                        "Neues Spiel", onNew, Modifier.fillMaxWidth().testTag("new_campaign"),
                        Icons.AutoMirrored.Outlined.ArrowForward, enabled = !loading,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryAction("Speicherstände", onSlots, Modifier.weight(1f), enabled = !loading)
                    OutlinedIconButton(onSettings, Modifier.size(48.dp)) {
                        Icon(Glyphs.Tune, "Einstellungen")
                    }
                }
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Caption("Lokales Archiv wird geladen …")
                }
                Eyebrow("V0.1 · ENTWICKLUNGSBUILD", Republic.Muted)
                Spacer(Modifier.height(8.dp))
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
    var origin by rememberSaveable { mutableStateOf("system.coruscant") }
    var originOptions by remember { mutableStateOf(false) }
    val portrait = model.draftPortrait
    val startSystems = remember { OpeningScenario.systems.filter { it.ownerId.value == "faction.republic" } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.loadPortrait(uri)
    }
    val preview = model.portraitPreview

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.padding(start = 4.dp, end = Republic.Inset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zum Hauptmenü") }
            Text("Neues Spiel", style = MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider()
        val dossier: @Composable ColumnScope.() -> Unit = {
            Eyebrow("KAMPAGNENSTART · 22 VSY")
            Text("Dein Kommando", style = MaterialTheme.typography.displayMedium)
            Caption("Führe den 1. Einsatzverband. Die Republik überträgt dir Flotten- und Werftvollmacht im Kernsektor.")
            RepublicPanel(Modifier.fillMaxWidth()) {
                StatusText("Karriere", Republic.Blue)
                Caption("Starte als Flottenkommandant mit einem republikanischen Dienstkonto.")
            }
            Caption("Sandbox und Kreativmodus folgen in späteren Versionen.")
        }
        val fields: @Composable ColumnScope.() -> Unit = {
            OutlinedTextField(
                name, { name = it.take(40) }, Modifier.fillMaxWidth().testTag("commander_name"),
                label = { Text("Name") }, singleLine = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    age, { age = it.filter(Char::isDigit).take(3) }, Modifier.weight(.42f),
                    label = { Text("Alter") }, singleLine = true,
                    isError = age.toIntOrNull()?.let { it !in 18..100 } ?: false,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    pronouns, { pronouns = it.take(24) }, Modifier.weight(.58f),
                    label = { Text("Pronomen (optional)") }, singleLine = true,
                )
            }
            Box {
                SecondaryAction("Herkunft · ${startSystems.first { it.id.value == origin }.name}",
                    { originOptions = true }, Modifier.fillMaxWidth())
                DropdownMenu(originOptions, { originOptions = false }) {
                    for (system in startSystems) DropdownMenuItem(
                        text = { Text(system.name) },
                        onClick = { origin = system.id.value; originOptions = false },
                    )
                }
            }
            RepublicRow(
                if (portrait == null) "Porträt hinzufügen" else "Porträt ändern",
                "Optional · lokal auf diesem Gerät",
                icon = Glyphs.AddPhotoAlternate,
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                trailing = if (portrait != null) ({ Portrait(portrait, name, 44) }) else null,
            )
            if (portrait != null) TextButton(onClick = model::clearDraftPortrait) { Text("Porträt entfernen") }
            val playerAge = age.toIntOrNull()
            PrimaryAction(
                "Dienst antreten",
                { if (playerAge != null) model.start(CommanderDraft(name, EntityId(origin), playerAge, pronouns, portrait), done) },
                Modifier.fillMaxWidth().testTag("start_campaign"),
                Icons.AutoMirrored.Outlined.ArrowForward,
                enabled = !model.busy && name.trim().length >= 2 && playerAge != null && playerAge in 18..100,
            )
            if (name.trim().length < 2) Caption("Gib mindestens zwei Zeichen für deinen Namen ein.")
            if (playerAge == null || playerAge !in 18..100) Caption("Das Alter muss zwischen 18 und 100 Jahren liegen.")
        }
        if (wide) {
            Row(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), content = dossier)
                Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(12.dp), content = fields)
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Republic.Inset),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                dossier()
                fields()
            }
        }
    }

    if (preview != null) {
        ModalBottomSheet(onDismissRequest = model::discardPortraitPreview, containerColor = Republic.Base) {
            SheetColumn {
                SectionTitle("Porträtvorschau")
                Caption("Der quadratische Mittelausschnitt wird lokal gespeichert.")
                Portrait(preview, name, 144)
                PrimaryAction("Ausschnitt übernehmen", model::usePortraitPreview, Modifier.fillMaxWidth())
                SecondaryAction("Abbrechen", model::discardPortraitPreview, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun Portrait(portrait: CommanderPortrait?, name: String, size: Int) {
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
    val modifier = Modifier.size(size.dp).clip(CircleShape)
    val pixels = bitmap
    if (pixels != null) {
        Image(pixels, "Porträt von $name", modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(Republic.Raised), contentAlignment = Alignment.Center) {
            val initials = name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull() }.joinToString("").uppercase()
            Text(initials, style = MaterialTheme.typography.titleLarge, color = Republic.Blue)
        }
    }
}

@Composable
internal fun PersonPortrait(person: Person, uploaded: CommanderPortrait?, size: Int) {
    val id = person.portrait ?: AssetId("portrait.${person.id.value.removePrefix("person.")}")
    if (uploaded == null && hasArtwork(id, variant = "thumbnail")) {
        Artwork(
            id, Modifier.size(size.dp).clip(CircleShape),
            description = "Porträt von ${person.name}", variant = "thumbnail",
        )
    } else {
        Portrait(uploaded, person.name, size)
    }
}

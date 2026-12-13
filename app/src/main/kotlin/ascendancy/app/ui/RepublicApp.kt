package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ProvideArt
import ascendancy.designsystem.*
import ascendancy.model.EntityId
import ascendancy.model.WorldState

internal enum class Destination(val title: String, val icon: ImageVector) {
    TODAY("Heute", Glyphs.SpaceDashboard),
    GALAXY("Galaxis", Glyphs.Public),
    MANAGE("Verwalten", Glyphs.AccountTree),
    HOLONET("HoloNet", Glyphs.Sensors),
    PROFILE("Profil", Glyphs.Badge),
}

internal enum class DetailKind { FLEET, SHIP, SYSTEM, PERSON, YARD, REPORT, COURSE, BUILD, LEDGER }
internal data class Detail(
    val kind: DetailKind,
    val id: EntityId? = null,
    val auxiliary: EntityId? = null,
    val target: EntityId? = null,
) {
    val key get() = listOf(kind.name, id?.value.orEmpty(), auxiliary?.value.orEmpty(), target?.value.orEmpty()).joinToString(":")

    companion object {
        fun from(key: String): Detail {
            val parts = key.split(':')
            return Detail(
                DetailKind.valueOf(parts[0]),
                parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let(::EntityId),
                parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let(::EntityId),
                parts.getOrNull(3)?.takeIf { it.isNotBlank() }?.let(::EntityId),
            )
        }
    }
}

private val detailKeysSaver = listSaver<List<String>, String>(save = { it }, restore = { it.toList() })

private enum class Page { MENU, START, CAMPAIGN }
private enum class Overlay { SLOTS, SETTINGS, SEARCH, CLOCK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepublicApp(model: CampaignViewModel) {
    val world by model.world.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.MENU) }
    var tab by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var overlay by rememberSaveable { mutableStateOf<Overlay?>(null) }
    var detailStack by rememberSaveable(stateSaver = detailKeysSaver) { mutableStateOf(emptyList()) }
    var sheetEpoch by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    val haptic = LocalHapticFeedback.current
    val isCampaign = page == Page.CAMPAIGN && world != null
    val detail = detailStack.lastOrNull()?.let(Detail::from)

    fun open(value: Detail) {
        if (detailStack.lastOrNull() != value.key) detailStack = detailStack + value.key
        if (value.kind in setOf(DetailKind.FLEET, DetailKind.SHIP, DetailKind.SYSTEM, DetailKind.PERSON, DetailKind.REPORT)) {
            model.visit(value.key)
        }
    }

    fun closeDetail() {
        detailStack = detailStack.dropLast(1)
    }

    fun returnToMenu() {
        model.changeSpeed(0)
        detailStack = emptyList()
        page = Page.MENU
    }

    fun enterCampaign(resetTab: Boolean) {
        overlay = null
        detailStack = emptyList()
        if (resetTab) tab = Destination.TODAY
        page = Page.CAMPAIGN
    }

    fun saves() {
        model.refreshSlots()
        overlay = Overlay.SLOTS
    }

    LaunchedEffect(isCampaign) { model.inCampaign = isCampaign }
    val inModal = overlay != null || (detail != null && isCampaign)
    LaunchedEffect(model.notice, inModal) {
        model.notice?.takeUnless { inModal }?.let {
            snackbar.showSnackbar(it, withDismissAction = true)
            model.dismissNotice()
        }
    }

    BackHandler(page != Page.MENU && overlay == null) {
        if (detailStack.isNotEmpty()) closeDetail() else returnToMenu()
    }

    ProvideArt(model.art) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Republic.Oled)) {
            val wide = maxWidth >= 600.dp
            val snapshot = world
            Crossfade(page, animationSpec = republicMotion(), label = "RepublicOS") { screen ->
                when (screen) {
                    Page.MENU -> MainMenu(
                        wide, snapshot?.player?.name, snapshot?.hour, model.busy,
                        onNew = { page = Page.START },
                        onContinue = { enterCampaign(resetTab = false) },
                        onSlots = ::saves,
                        onSettings = { overlay = Overlay.SETTINGS },
                    )
                    Page.START -> NewCampaign(model, wide, ::returnToMenu) { enterCampaign(resetTab = true) }
                    Page.CAMPAIGN -> if (snapshot != null) {
                        CampaignFrame(
                            world = snapshot,
                            tab = tab,
                            wide = wide,
                            model = model,
                            select = { value ->
                                if (tab != value) {
                                    detailStack = emptyList()
                                    tab = value
                                }
                            },
                            search = { overlay = Overlay.SEARCH },
                            clock = { overlay = Overlay.CLOCK },
                            detail = detail,
                            detailContent = {
                                if (detail != null) {
                                    key(detail.key) {
                                        DetailContent(snapshot, detail, model, ::open, ::closeDetail) { overlay = Overlay.CLOCK }
                                    }
                                }
                            },
                        ) {
                            stateHolder.SaveableStateProvider(tab) {
                                when (tab) {
                                    Destination.TODAY -> Today(snapshot, wide, ::open)
                                    Destination.GALAXY -> Galaxy(snapshot, model, wide, detail?.id, ::open)
                                    Destination.MANAGE -> Manage(snapshot, ::open)
                                    Destination.HOLONET -> HoloNet(snapshot, model, ::open)
                                    Destination.PROFILE -> Profile(snapshot, ::open, ::saves,
                                        { overlay = Overlay.SETTINGS }, ::returnToMenu)
                                }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (model.busy) CircularProgressIndicator()
                            else SecondaryAction("Zum Hauptmenü", ::returnToMenu)
                        }
                    }
                }
            }

            val activeOverlay = overlay
            if (activeOverlay != null) {
                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(onDismissRequest = { overlay = null }, sheetState = sheet, containerColor = Republic.Base) {
                    when (activeOverlay) {
                        Overlay.SLOTS -> SaveSheet(model, snapshot) { enterCampaign(resetTab = true) }
                        Overlay.SETTINGS -> SettingsSheet(model)
                        Overlay.SEARCH -> if (snapshot != null) {
                            SearchSheet(snapshot, model) {
                                overlay = null
                                open(it)
                            }
                        }
                        Overlay.CLOCK -> if (snapshot != null) {
                            SheetColumn {
                                Eyebrow("ZEITSTEUERUNG")
                                Text(timestamp(snapshot.hour), style = MaterialTheme.typography.headlineMedium)
                                Caption("22 VSY · Eine Spielstunde entspricht bei 1× etwa 1,2 Sekunden.")
                                InlineNotice(model)
                                ClockOptions(model.speed) { speed ->
                                    if (model.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    model.changeSpeed(speed)
                                    overlay = null
                                }
                            }
                        }
                    }
                }
            } else if (isCampaign && !wide && detail != null && snapshot != null) {
                key(sheetEpoch) {
                    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = {
                            sheetEpoch++
                            closeDetail()
                        },
                        sheetState = sheet,
                        containerColor = Republic.Base,
                    ) {
                        key(detail.key) { DetailContent(snapshot, detail, model, ::open, ::closeDetail) { overlay = Overlay.CLOCK } }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (isCampaign && !wide) 72.dp else 12.dp))
        }
    }
}

@Composable
private fun CampaignFrame(
    world: WorldState,
    tab: Destination,
    wide: Boolean,
    model: CampaignViewModel,
    select: (Destination) -> Unit,
    search: () -> Unit,
    clock: () -> Unit,
    detail: Detail?,
    detailContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (wide) {
            NavigationRail(
                containerColor = Republic.Base,
                modifier = Modifier.fillMaxHeight().width(92.dp),
                windowInsets = WindowInsets(0, 0, 0, 0),
            ) {
                Spacer(Modifier.height(6.dp))
                for (destination in Destination.entries) {
                    NavigationRailItem(
                        selected = tab == destination, onClick = { select(destination) },
                        icon = { Icon(destination.icon, null) }, label = { Text(destination.title) },
                    )
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            CampaignBar(world, model.speed, search, clock)
            HorizontalDivider()
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.weight(1f).fillMaxHeight()) { content() }
                if (wide && detail != null) {
                    VerticalDivider()
                    Surface(Modifier.weight(1.05f).fillMaxHeight(), color = Republic.Base) {
                        detailContent()
                    }
                }
            }
            if (!wide) {
                HorizontalDivider()
                NavigationBar(
                    modifier = Modifier.heightIn(min = 60.dp),
                    containerColor = Republic.Base,
                    tonalElevation = 0.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                ) {
                    for (destination in Destination.entries) {
                        NavigationBarItem(
                            selected = tab == destination,
                            onClick = { select(destination) },
                            icon = { Icon(destination.icon, null, Modifier.size(21.dp)) },
                            label = { Text(destination.title, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CampaignBar(world: WorldState, speed: Int, search: () -> Unit, clock: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Republic.Inset, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Eyebrow("FLOTTENKOMMANDO")
            Text(timestamp(world.hour), color = Republic.Muted, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = clock, modifier = Modifier.heightIn(min = 48.dp).testTag("clock")) {
            Icon(if (speed == 0) Glyphs.PauseCircle else Glyphs.PlayCircle, null, Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (speed == 0) "Pause" else "${speed}×")
        }
        IconButton(onClick = search) { Icon(Glyphs.Search, "Suche und Befehle") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClockOptions(speed: Int, choose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (rate in CampaignViewModel.SPEEDS) {
            FilterChip(rate == speed, { choose(rate) }, {
                Text(if (rate == 0) "Pause" else "${rate}×")
            }, modifier = Modifier.heightIn(min = 48.dp).testTag("speed_$rate"))
        }
    }
}

@Composable
internal fun SheetColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(
            start = Republic.Inset, end = Republic.Inset, top = 4.dp, bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

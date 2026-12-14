package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

internal enum class DetailKind {
    FLEET, SHIP, SYSTEM, PERSON, YARD, REPORT, COURSE, BUILD, LEDGER,
    BODY, ORGANIZATION, ORGANIZATIONS, POSITION, CHRONICLE, EVENT,
}

private val recordKinds = setOf(
    DetailKind.FLEET, DetailKind.SHIP, DetailKind.SYSTEM, DetailKind.PERSON, DetailKind.REPORT,
    DetailKind.YARD, DetailKind.BODY, DetailKind.ORGANIZATION, DetailKind.POSITION, DetailKind.EVENT,
)

internal data class Detail(
    val kind: DetailKind,
    val id: EntityId? = null,
    val auxiliary: EntityId? = null,
    val target: EntityId? = null,
) {
    val canBookmark get() = kind in recordKinds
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
    var fullMap by rememberSaveable { mutableStateOf(false) }
    var overlay by rememberSaveable { mutableStateOf<Overlay?>(null) }
    var detailStack by rememberSaveable(stateSaver = detailKeysSaver) { mutableStateOf(emptyList()) }
    val snackbar = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    val haptic = LocalHapticFeedback.current
    val isCampaign = page == Page.CAMPAIGN && world != null
    val detail = detailStack.lastOrNull()?.let(Detail::from)

    fun open(value: Detail) {
        if (detailStack.lastOrNull() != value.key) detailStack = detailStack + value.key
        if (value.canBookmark) {
            model.visit(value.key)
        }
        if (value.kind == DetailKind.REPORT && value.id != null) {
            model.markDispatchRead(value.id)
        }
    }

    fun closeDetail() {
        detailStack = detailStack.dropLast(1)
    }

    fun returnToMenu() {
        model.changeSpeed(0)
        fullMap = false
        detailStack = emptyList()
        page = Page.MENU
    }

    fun enterCampaign(resetTab: Boolean) {
        overlay = null
        fullMap = false
        detailStack = emptyList()
        if (resetTab) tab = Destination.TODAY
        page = Page.CAMPAIGN
    }

    fun saves() {
        model.refreshSlots()
        overlay = Overlay.SLOTS
    }

    fun setSpeed(value: Int) {
        if (model.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        model.changeSpeed(value)
    }

    LaunchedEffect(isCampaign) { model.inCampaign = isCampaign }
    val inOverlay = overlay != null
    LaunchedEffect(model.notice, inOverlay) {
        model.notice?.takeUnless { inOverlay }?.let {
            snackbar.showSnackbar(it, withDismissAction = true)
            model.dismissNotice()
        }
    }

    BackHandler(page != Page.MENU && overlay == null && model.pendingCropBitmap == null) {
        when {
            detailStack.isNotEmpty() -> closeDetail()
            fullMap -> fullMap = false
            else -> returnToMenu()
        }
    }

    ProvideArt(model.art) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Republic.Oled)) {
            val wide = maxWidth >= 600.dp
            val snapshot = world
            val unreadCount = snapshot?.dispatches?.count { it.id.value !in model.readDispatches } ?: 0

            Crossfade(
                targetState = page,
                animationSpec = republicMotion(if (model.animationsEnabled) 220 else 0),
                label = "RepublicOS",
            ) { screen ->
                when (screen) {
                    Page.MENU -> MainMenu(
                        wide = wide,
                        snapshot = snapshot,
                        loading = model.busy,
                        animationsEnabled = model.animationsEnabled,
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
                            unreadCount = unreadCount,
                            fullMap = tab == Destination.GALAXY && fullMap,
                            model = model,
                            select = { value ->
                                if (tab != value) {
                                    detailStack = emptyList()
                                    fullMap = false
                                    tab = value
                                } else if (detailStack.isNotEmpty()) {
                                    detailStack = emptyList()
                                }
                            },
                            search = { overlay = Overlay.SEARCH },
                            clock = { overlay = Overlay.CLOCK },
                            onSpeed = ::setSpeed,
                            detail = detail,
                            detailContent = {
                                if (detail != null) {
                                    key(detail.key) {
                                        DetailContent(
                                            world = snapshot,
                                            detail = detail,
                                            model = model,
                                            open = ::open,
                                            close = ::closeDetail,
                                            clock = { overlay = Overlay.CLOCK },
                                            embedded = wide,
                                        )
                                    }
                                }
                            },
                        ) {
                            stateHolder.SaveableStateProvider(tab) {
                                when (tab) {
                                    Destination.TODAY -> Today(snapshot, wide, model, ::open)
                                    Destination.GALAXY -> Galaxy(
                                        snapshot, model, wide, detail?.id, ::open, fullMap,
                                        toggleFullMap = { fullMap = !fullMap },
                                        openClock = { overlay = Overlay.CLOCK },
                                        closeSelection = { detailStack = emptyList() },
                                    )
                                    Destination.MANAGE -> Manage(snapshot, ::open)
                                    Destination.HOLONET -> HoloNet(snapshot, model, ::open)
                                    Destination.PROFILE -> Profile(
                                        world = snapshot,
                                        model = model,
                                        open = ::open,
                                        saves = ::saves,
                                        settings = { overlay = Overlay.SETTINGS },
                                        menu = ::returnToMenu,
                                    )
                                }
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (model.busy) CircularProgressIndicator(color = Republic.Blue)
                            else SecondaryAction("Zum Hauptmenü", ::returnToMenu)
                        }
                    }
                }
            }

            // Single-layer native ModalBottomSheet for quick overlays (ZERO nested bottom sheets!)
            val activeOverlay = overlay
            if (activeOverlay != null) {
                val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { overlay = null },
                    sheetState = sheet,
                    containerColor = Republic.Base,
                ) {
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
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Eyebrow("ZEITSTEUERUNG", Republic.Blue)
                                        Text(galacticDate(snapshot.hour), style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
                                    }
                                    StatusBadge(
                                        text = if (model.speed == 0) "Pausiert" else "${model.speed}× Aktiv",
                                        color = if (model.speed == 0) Republic.Muted else Republic.Mint,
                                    )
                                }
                                Caption("Bei 1× entspricht eine Spielstunde etwa 1,2 Sekunden. Automatische Krisenpause: ${if (model.crisisPause) "Aktiv" else "Aus"}.")
                                InlineNotice(model)
                                ClockOptions(model.speed) { speed ->
                                    setSpeed(speed)
                                    overlay = null
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Portrait Crop Sheet (accessible from NewCampaign & Profile)
            val cropBitmap = model.pendingCropBitmap
            if (cropBitmap != null) {
                PortraitCropSheet(
                    bitmap = cropBitmap,
                    busy = model.busy,
                    onConfirm = model::confirmPortraitCrop,
                    onDismiss = model::discardPortraitCrop,
                )
            }

            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (isCampaign && !wide && detail == null) 76.dp else 14.dp),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Republic.Raised,
                    contentColor = Republic.Paper,
                    actionColor = Republic.Blue,
                    dismissActionContentColor = Republic.Muted,
                    shape = Republic.SmallCorner,
                )
            }
        }
    }
}

@Composable
private fun CampaignFrame(
    world: WorldState,
    tab: Destination,
    wide: Boolean,
    unreadCount: Int,
    fullMap: Boolean,
    model: CampaignViewModel,
    select: (Destination) -> Unit,
    search: () -> Unit,
    clock: () -> Unit,
    onSpeed: (Int) -> Unit,
    detail: Detail?,
    detailContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (wide && !fullMap) {
            NavigationRail(
                containerColor = Republic.Base,
                modifier = Modifier.fillMaxHeight().width(84.dp),
                windowInsets = WindowInsets(0, 0, 0, 0),
                header = {
                    Box(
                        Modifier
                            .padding(top = 4.dp, bottom = 2.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Republic.Oled)
                            .border(0.75.dp, Republic.Blue.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Glyphs.Crest, "Republik", Modifier.size(18.dp), tint = Republic.Blue)
                    }
                },
            ) {
                Column(
                    modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    for (destination in Destination.entries) {
                        NavigationRailItem(
                            selected = tab == destination,
                            onClick = { select(destination) },
                            icon = {
                                DestinationIcon(
                                    icon = destination.icon,
                                    badge = destination == Destination.HOLONET && unreadCount > 0,
                                )
                            },
                            label = {
                                Text(
                                    destination.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = Republic.Blue,
                                selectedTextColor = Republic.Paper,
                                indicatorColor = Republic.BlueDim,
                                unselectedIconColor = Republic.Muted,
                                unselectedTextColor = Republic.Muted,
                            ),
                        )
                    }
                }
            }
            VerticalDivider(thickness = 0.75.dp, color = Republic.Hairline)
        }

        Column(Modifier.weight(1f).fillMaxHeight()) {
            // In portrait, full-screen Detail replaces the top/bottom bars cleanly (zero nested sheets!)
            if (!wide && detail != null) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    detailContent()
                }
            } else {
                if (!fullMap) {
                    CampaignBar(world, wide, model.speed, search, clock, onSpeed)
                    RepublicHairline()
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { content() }
                    if (wide && detail != null) {
                        VerticalDivider(thickness = 0.75.dp, color = Republic.Hairline)
                        Surface(Modifier.weight(1.05f).fillMaxHeight(), color = Republic.Base) {
                            detailContent()
                        }
                    }
                }
                if (!wide && !fullMap) {
                    RepublicHairline()
                    NavigationBar(
                        modifier = Modifier.heightIn(min = 62.dp),
                        containerColor = Republic.Base,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                    ) {
                        for (destination in Destination.entries) {
                            NavigationBarItem(
                                selected = tab == destination,
                                onClick = { select(destination) },
                                icon = {
                                    DestinationIcon(
                                        icon = destination.icon,
                                        badge = destination == Destination.HOLONET && unreadCount > 0,
                                    )
                                },
                                label = {
                                    Text(
                                        destination.title,
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Republic.Blue,
                                    selectedTextColor = Republic.Paper,
                                    indicatorColor = Republic.BlueDim,
                                    unselectedIconColor = Republic.Muted,
                                    unselectedTextColor = Republic.Muted,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(icon: ImageVector, badge: Boolean) {
    Box {
        Icon(icon, null, Modifier.size(21.dp))
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 3.dp, y = (-2).dp)
                    .size(7.dp)
                    .background(Republic.Blue, CircleShape),
            )
        }
    }
}

@Composable
private fun CampaignBar(
    world: WorldState,
    wide: Boolean,
    speed: Int,
    search: () -> Unit,
    clock: () -> Unit,
    onSpeed: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Republic.Oled)
            .padding(start = Republic.Inset, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    galacticDate(world.hour),
                    style = MaterialTheme.typography.labelLarge,
                    color = Republic.Paper,
                )
                if (world.corridor.status == ascendancy.model.CorridorStatus.DISRUPTED) {
                    Box(Modifier.size(7.dp).background(Republic.Amber, CircleShape))
                }
            }
            Text(
                "${world.player.duty} · ${number(world.account.balance.credits)} Cr",
                style = MaterialTheme.typography.bodySmall,
                color = Republic.Muted,
                maxLines = 1,
            )
        }

        if (wide) {
            Surface(
                shape = Republic.Pill,
                color = Republic.Base,
                border = BorderStroke(0.75.dp, Republic.Hairline),
            ) {
                Row(Modifier.padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (rate in CampaignViewModel.SPEEDS) {
                        val active = speed == rate
                        Surface(
                            onClick = { onSpeed(rate) },
                            shape = Republic.Pill,
                            color = if (active) (if (rate == 0) Republic.Raised else Republic.BlueDim) else Republic.Base,
                            modifier = Modifier.heightIn(min = 34.dp).testTag("inline_speed_$rate"),
                        ) {
                            Box(Modifier.padding(horizontal = 9.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    if (rate == 0) "Pause" else "${rate}×",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) (if (rate == 0) Republic.Paper else Republic.Blue) else Republic.Muted,
                                )
                            }
                        }
                    }
                }
            }
            IconButton(onClick = clock, modifier = Modifier.size(40.dp).testTag("clock")) {
                Icon(Glyphs.Clock, "Zeitsteuerung öffnen", Modifier.size(19.dp), tint = Republic.Muted)
            }
        } else {
            ClockPill(speed, clock)
        }
        IconButton(onClick = search, modifier = Modifier.size(44.dp)) {
            Icon(Glyphs.Search, "Suche und Befehle", Modifier.size(20.dp), tint = Republic.Paper)
        }
    }
}

@Composable
internal fun ClockPill(speed: Int, onClick: () -> Unit) {
    val active = speed > 0
    Surface(
        onClick = onClick,
        shape = Republic.Pill,
        color = if (active) Republic.BlueDim else Republic.Base,
        border = BorderStroke(0.75.dp, if (active) Republic.Blue.copy(alpha = 0.7f) else Republic.Line),
        modifier = Modifier.heightIn(min = 40.dp).testTag("clock"),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                if (active) Glyphs.PlayCircle else Glyphs.PauseCircle,
                null,
                Modifier.size(17.dp),
                tint = if (active) Republic.Mint else Republic.Blue,
            )
            Text(
                if (active) "${speed}×" else "Pause",
                style = MaterialTheme.typography.labelLarge,
                color = Republic.Paper,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClockOptions(speed: Int, choose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (rate in CampaignViewModel.SPEEDS) {
            val active = rate == speed
            Surface(
                onClick = { choose(rate) },
                shape = Republic.SmallCorner,
                color = if (active) Republic.Blue else Republic.Raised,
                border = BorderStroke(0.75.dp, if (active) Republic.Blue else Republic.Line),
                modifier = Modifier.heightIn(min = 48.dp).testTag("speed_$rate"),
            ) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (rate == 0) "Pause" else "${rate}×",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) Republic.Oled else Republic.Paper,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SheetColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Republic.Inset, end = Republic.Inset, top = 4.dp, bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

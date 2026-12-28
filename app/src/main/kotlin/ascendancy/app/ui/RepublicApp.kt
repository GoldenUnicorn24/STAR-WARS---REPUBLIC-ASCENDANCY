package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ProvideArt
import ascendancy.designsystem.*
import ascendancy.model.Allegiance
import ascendancy.model.EntityId
import ascendancy.model.WorldState
import ascendancy.model.responsibilities

internal enum class Destination(val title: String, val icon: ImageVector) {
    TODAY("Zentrale", Glyphs.SpaceDashboard),
    GALAXY("Galaxis", Glyphs.Public),
    MANAGE("Kommando", Glyphs.AccountTree),
    PROFILE("Karriere", Glyphs.Badge),
    MORE("Mehr", Glyphs.MoreHoriz),
    /** Reached by the letter at the upper edge, from every area. */
    HOLONET("HoloNet", Glyphs.Sensors);

    companion object {
        /** Five areas in one order for every career. Neither names nor places change. */
        val bar = listOf(TODAY, GALAXY, MANAGE, PROFILE, MORE)
    }
}

internal enum class DetailKind {
    FLEET, SHIP, SYSTEM, PERSON, YARD, REPORT, COURSE, BUILD, LEDGER,
    BODY, ORGANIZATION, ORGANIZATIONS, POSITION, CHRONICLE, EVENT,
    FORMATION, TRAINING, BATTLE, GROUND_OP, CHAT, CUSTODY, OPERATION, OPERATION_PLAN, MANDATES, MANDATE_PLAN, FRONT, STORY, QUARTERS, QUARTERS_CHATS, CANON_REGISTER, PLAN, STAFF_TASK, STAFF_PLAN, AFFAIR,
    COUNCIL, MOTION, MOTION_PLAN, TREATY, TREATY_PLAN, TALE, MATTER, OVERVIEW, CIRCLE, PEOPLE, GLOSSARY, GUIDE,
    DOSSIER, OFFICE, ACADEMY, LABORATORY, WORKS, CHAIN, CHAINS, PORTFOLIO, SEQUENCE, SEQUENCE_PLAN, ABOARD,
}

private val recordKinds = setOf(
    DetailKind.FLEET, DetailKind.SHIP, DetailKind.SYSTEM, DetailKind.PERSON, DetailKind.REPORT,
    DetailKind.YARD, DetailKind.BODY, DetailKind.ORGANIZATION, DetailKind.POSITION, DetailKind.EVENT,
    DetailKind.FORMATION, DetailKind.TRAINING, DetailKind.BATTLE, DetailKind.GROUND_OP, DetailKind.OPERATION,
)

internal data class Detail(
    val kind: DetailKind,
    val id: EntityId? = null,
    val auxiliary: EntityId? = null,
    val target: EntityId? = null,
) {
    val canBookmark get() = kind in recordKinds
    /** The file itself, whatever page of it was opened. Bookmarks and history use this. */
    val record get() = if (kind == DetailKind.PERSON) copy(auxiliary = null).key else key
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

private enum class Page { MENU, START, ORIGINS, CAMPAIGN }
private enum class Overlay { SLOTS, SETTINGS, SEARCH, CLOCK }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepublicApp(model: CampaignViewModel) {
    // The repository answers from a background thread. The pages take it on the main one, so that nothing is composed anywhere else.
    val world by model.world.collectAsStateWithLifecycle(context = kotlinx.coroutines.Dispatchers.Main.immediate)
    val battle by model.battle.collectAsStateWithLifecycle(context = kotlinx.coroutines.Dispatchers.Main.immediate)
    var showBattle by rememberSaveable { mutableStateOf(true) }
    // Only a battle that has just begun opens by itself. Turning the phone must not reopen one the player left.
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val drilled by model.exerciseSession.collectAsStateWithLifecycle(context = kotlinx.coroutines.Dispatchers.Main.immediate)
    val ground by model.ground.collectAsStateWithLifecycle(context = kotlinx.coroutines.Dispatchers.Main.immediate)
    val led = battle?.battleId?.value ?: ground?.operationId?.value
    LaunchedEffect(led) {
        val id = led ?: return@LaunchedEffect
        if (id != opened) { opened = id; showBattle = true }
    }
    var page by rememberSaveable { mutableStateOf(Page.MENU) }
    var tab by rememberSaveable { mutableStateOf(Destination.TODAY) }
    var fullMap by rememberSaveable { mutableStateOf(false) }
    var overlay by rememberSaveable { mutableStateOf<Overlay?>(null) }
    /** Page of a repetition the player asked for. It never changes the state of the first introduction. */
    var replay by rememberSaveable { mutableIntStateOf(-1) }
    var quickTarget by remember { mutableStateOf<QuickTarget?>(null) }
    var detailStack by rememberSaveable(stateSaver = detailKeysSaver) { mutableStateOf(emptyList()) }
    val snackbar = remember { SnackbarHostState() }
    val stateHolder = rememberSaveableStateHolder()
    // A file keeps its tab, filter and place while another one is open on top of it.
    val fileHolder = rememberSaveableStateHolder()
    val haptic = LocalHapticFeedback.current
    val isCampaign = page == Page.CAMPAIGN && world != null
    val detail = detailStack.lastOrNull()?.let(Detail::from)

    fun open(value: Detail) {
        if (detailStack.lastOrNull() != value.key) detailStack = detailStack + value.key
        if (value.canBookmark) {
            model.visit(value.record)
        }
        if (value.kind == DetailKind.REPORT && value.id != null) {
            model.markDispatchRead(value.id)
        }
    }

    fun closeDetail() {
        val closed = detailStack.lastOrNull()
        detailStack = detailStack.dropLast(1)
        if (closed != null && closed !in detailStack) fileHolder.removeState(closed)
    }

    fun returnToMenu() {
        model.changeSpeed(0)
        fullMap = false
        detailStack = emptyList()
        quickTarget = null
        page = Page.MENU
    }

    fun enterCampaign(resetTab: Boolean) {
        overlay = null
        fullMap = false
        detailStack = emptyList()
        quickTarget = null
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
    // The battle shows its own notices at the top. A snackbar would cover the ships and the order buttons.
    val inBattle = isCampaign && led != null && showBattle
    val inOverlay = overlay != null || quickTarget != null || inBattle
    LaunchedEffect(model.notice, inOverlay) {
        model.notice?.takeUnless { inOverlay }?.let {
            snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Short)
            model.dismissNotice()
        }
    }

    LaunchedEffect(inBattle) {
        model.audio.music(if (inBattle) ascendancy.app.audio.Track.BATTLE else ascendancy.app.audio.Track.CAMPAIGN)
        if (inBattle) model.audio.prepare()
    }
    val onGround = ground != null
    val sceneOfPlace = ascendancy.app.audio.AudioScenes.of(world, isCampaign, inBattle, onGround, detail?.kind == DetailKind.QUARTERS)
    LaunchedEffect(sceneOfPlace) { model.audio.scene(sceneOfPlace) }

    BackHandler(replay < 0 && page != Page.MENU && page != Page.ORIGINS && overlay == null && quickTarget == null && model.pendingCropBitmap == null) {
        when {
            led != null && showBattle -> { model.playBattle(0); showBattle = false }
            detailStack.isNotEmpty() -> closeDetail()
            fullMap -> fullMap = false
            // Back leads home first. Only from there does it leave the campaign.
            tab != Destination.TODAY -> tab = Destination.TODAY
            else -> returnToMenu()
        }
    }

    CompositionLocalProvider(
        LocalRepublicMotionEnabled provides model.animationsEnabled,
        LocalRepublicHapticsEnabled provides model.haptics,
        LocalWorking provides model.busy,
        LocalPressSound provides { model.audio.ui(ascendancy.app.audio.UiSound.TAP) },
        LocalQuickActionOpener provides { target ->
            if (model.haptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            quickTarget = target
        },
    ) {
        ProvideArt(model.art) {
            BoxWithConstraints(Modifier.fillMaxSize().background(Republic.Oled)) {
                val wide = maxWidth >= 600.dp
                val snapshot = world
                // Nothing else is drawn before it is known whether this is the first start. The menu must not flash up behind the introduction.
                val intro = model.intro
                if (intro == null) return@BoxWithConstraints
                if (intro != CampaignViewModel.INTRO_DONE) {
                    IntroScreen(intro, repeated = false, model::introPage, model::finishIntro)
                    return@BoxWithConstraints
                }
                if (replay >= 0) {
                    IntroScreen(replay, repeated = true, { replay = it }, { replay = -1 })
                    return@BoxWithConstraints
                }
                // Personal messages and reports count. News of the galaxy wait quietly in their own area.
                val unreadCount = snapshot?.let { holoState(it).badge } ?: 0

                Crossfade(
                    targetState = page,
                    animationSpec = republicMotion(if (model.animationsEnabled) 220 else 0),
                    label = "RepublicOS",
                ) { screen ->
                    when (screen) {
                        Page.MENU -> { ProvideAccent(Accent.REPUBLIC); MainMenu(
                            wide = wide,
                            snapshot = snapshot,
                            loading = model.busy,
                            animationsEnabled = model.animationsEnabled,
                            onNew = { page = Page.START },
                            onContinue = { enterCampaign(resetTab = false) },
                            onSlots = ::saves,
                            onSettings = { overlay = Overlay.SETTINGS },
                            news = model.updated, newsSeen = model::newsSeen,
                        ) }
                        Page.START -> StoryPicker(
                            model = model,
                            back = ::returnToMenu,
                            onStartOrigins = { page = Page.ORIGINS },
                        )
                        Page.ORIGINS -> OriginsPrologueScreen(
                            model = model,
                            wide = wide,
                            onCancel = { page = Page.START },
                            onComplete = { enterCampaign(resetTab = true) },
                        )
                        Page.CAMPAIGN -> if (snapshot != null && model.exercise != null && drilled != null) {
                            // The copy has its own ships and its own battle. Nothing of it is ever written into the campaign.
                            TacticalScreen(world = model.exercise!!.arena, session = drilled!!, model = model, leave = model::leaveExercise, concluded = { })
                        } else if (snapshot != null && battle != null && showBattle) {
                            TacticalScreen(
                                world = snapshot, session = battle!!, model = model,
                                leave = { model.playBattle(0); showBattle = false },
                                concluded = { id -> detailStack = listOf(Detail(DetailKind.BATTLE, id).key) },
                            )
                        } else if (snapshot != null && ground != null && showBattle) {
                            GroundScreen(
                                world = snapshot, session = ground!!, model = model,
                                leave = { model.playBattle(0); showBattle = false },
                                concluded = { id -> detailStack = listOf(Detail(DetailKind.GROUND_OP, id).key) },
                            )
                        } else if (snapshot != null) {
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
                                clock = { overlay = Overlay.CLOCK },
                                onSpeed = ::setSpeed,
                                detail = detail,
                                detailContent = {
                                    if (detail != null) {
                                        fileHolder.SaveableStateProvider(detail.key) {
                                            DetailContent(
                                                world = snapshot,
                                                detail = detail,
                                                model = model,
                                                resumeBattle = { showBattle = true },
                                                open = ::open,
                                                close = ::closeDetail,
                                                clock = { overlay = Overlay.CLOCK },
                                                embedded = wide,
                                                go = { detailStack = emptyList(); fullMap = false; tab = it },
                                            )
                                        }
                                    }
                                },
                            ) {
                                stateHolder.SaveableStateProvider(tab) { Column {
                                    if (tab != Destination.TODAY && !fullMap) Box(Modifier.padding(start = Republic.Inset, end = Republic.Inset, bottom = Os.xs)) { PageHint(snapshot, model, tab.name) }
                                    Box(Modifier.weight(1f)) { when (tab) {
                                        Destination.TODAY -> Today(snapshot, wide, model, { detailStack = emptyList(); tab = it }, ::open)
                                        Destination.GALAXY -> Galaxy(
                                            snapshot, model, wide, detail?.id, ::open, fullMap,
                                            toggleFullMap = { fullMap = !fullMap },
                                            openClock = { overlay = Overlay.CLOCK },
                                            closeSelection = { detailStack = emptyList() },
                                        )
                                        Destination.MANAGE -> Manage(snapshot, model, ::open)
                                        Destination.HOLONET -> Contacts(snapshot, model, ::open)
                                        Destination.PROFILE -> Profile(
                                            world = snapshot,
                                            model = model,
                                            open = ::open,
                                        )
                                        Destination.MORE -> More(snapshot, model, ::open, { detailStack = emptyList(); tab = it }, { overlay = Overlay.SEARCH }, ::saves, { overlay = Overlay.SETTINGS }, ::returnToMenu)
                                    } }
                                } }
                            }
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (model.busy) CircularProgressIndicator(color = Republic.Blue)
                                else PremiumSecondaryButton("Zum Hauptmenü", ::returnToMenu)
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
                        dragHandle = {
                            Box(
                                Modifier
                                    .padding(top = 10.dp, bottom = 6.dp)
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(Republic.Pill)
                                    .background(Republic.Line),
                            )
                        },
                    ) {
                        when (activeOverlay) {
                            Overlay.SLOTS -> SaveSheet(model, snapshot) { enterCampaign(resetTab = true) }
                            Overlay.SETTINGS -> SettingsSheet(model) { model.changeSpeed(0); overlay = null; replay = 0 }
                            Overlay.SEARCH -> if (snapshot != null) {
                                SearchSheet(snapshot, model) {
                                    overlay = null
                                    open(it)
                                }
                            }
                            Overlay.CLOCK -> if (snapshot != null) {
                                ControlCenterSheet(
                                    world = snapshot,
                                    model = model,
                                    onSpeed = { speed ->
                                        setSpeed(speed)
                                        overlay = null
                                    },
                                    jumped = { overlay = null },
                                )
                            }
                        }
                    }
                }

                // Unified Long-Press Quick Action Sheet (single-layer)
                val activeQuick = quickTarget
                if (activeQuick != null && snapshot != null && overlay == null) {
                    EntityQuickActionSheet(
                        world = snapshot,
                        model = model,
                        target = activeQuick,
                        open = { targetDetail ->
                            quickTarget = null
                            open(targetDetail)
                        },
                        onDismiss = { quickTarget = null },
                    )
                }

                // Interactive Portrait Crop Sheet (accessible from NewCampaign & Profile)
                val cropBitmap = model.pendingCropBitmap
                if (cropBitmap != null) {
                    PortraitCropSheet(
                        bitmap = cropBitmap,
                        fullBody = model.pendingCropFullBody,
                        busy = model.busy,
                        onConfirm = model::confirmPortraitCrop,
                        onDismiss = model::discardPortraitCrop,
                    )
                }

                NoticeHost(snackbar, if (isCampaign && !wide && detail == null) 76 else 14)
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
    clock: () -> Unit,
    onSpeed: (Int) -> Unit,
    detail: Detail?,
    detailContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    ProvideAccent(remember(world.memberships, world.player.factionId, world.appointments) { world.accent() })
    Row(Modifier.fillMaxSize().deck().safeDrawingPadding()) {
        if (wide && !fullMap) {
            // Custom RepublicOS 4.0 Scrollable Landscape Navigation Rail
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(82.dp)
                    .background(Republic.Base)
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FactionEmblem(world.allegianceOf(world.player), size = 32)
                Spacer(Modifier.height(2.dp))
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (destination in Destination.bar) {
                        PremiumNavigationItem(
                            label = destination.title,
                            icon = destination.icon,
                            selected = tab == destination,
                            onClick = { select(destination) },
                                                        compact = true,
                            modifier = Modifier.width(72.dp).testTag("nav_${destination.name}"),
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
                    CampaignBar(world, wide, model.speed, unreadCount, tab == Destination.HOLONET, { select(Destination.HOLONET) }, clock, onSpeed)
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { content() }
                    if (wide && detail != null) {
                        VerticalDivider(thickness = 0.75.dp, color = Republic.Hairline)
                        Box(Modifier.weight(1.05f).fillMaxHeight()) { detailContent() }
                    }
                }
                if (!wide && !fullMap) {
                    // Custom RepublicOS 4.0 Obsidian Navigation Dock
                    RepublicHairline()
                    BarType { Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Republic.Raised, Republic.Base)))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (destination in Destination.bar) {
                            PremiumNavigationItem(
                                label = destination.title,
                                icon = destination.icon,
                                selected = tab == destination,
                                onClick = { select(destination) },
                                                                modifier = Modifier.weight(if (destination == Destination.MANAGE) 1.25f else 1f).testTag("nav_${destination.name}"),
                            )
                        }
                    } }
                }
            }
        }
    }
}

@Composable
private fun CampaignBar(
    world: WorldState,
    wide: Boolean,
    speed: Int,
    unread: Int,
    reading: Boolean,
    mail: () -> Unit,
    clock: () -> Unit,
    onSpeed: (Int) -> Unit,
) {
    BarType { Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Republic.Inset, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FactionEmblem(world.allegianceOf(world.player), size = 26)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Tag ${world.hour / 24 + 1} · ${(world.hour % 24).toString().padStart(2, '0')}:00 Uhr",
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                    color = Republic.Paper,
                )
                if (world.corridor.status == ascendancy.model.CorridorStatus.DISRUPTED) {
                    Box(Modifier.size(7.dp).background(Republic.Amber, CircleShape))
                }
            }
            // Who answers for units sees the service account. Everybody else sees the own purse, never money that is not theirs to spend.
            val command = remember(world.appointments, world.delegations, world.fleets) { world.responsibilities(world.playerId).any { it.military } }
            Text(
                if (command) "Dienstkonto ${number(world.account.balance.credits)} Cr" else "Eigenes Geld ${number(world.accounts.find { it.id == world.player.accountId }?.balance?.credits ?: 0)} Cr",
                modifier = Modifier.testTag("bar_money"),
                style = MaterialTheme.typography.bodySmall,
                color = Republic.Muted,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }

        if (wide) {
            Surface(
                shape = Republic.SmallCorner,
                color = Republic.Base,
                border = BorderStroke(0.75.dp, Republic.Hairline),
            ) {
                Row(Modifier.padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (rate in CampaignViewModel.SPEEDS) {
                        val active = speed == rate
                        Surface(
                            onClick = { onSpeed(rate) },
                            shape = Republic.SmallCorner,
                            color = if (active) (if (rate == 0) Republic.Raised else Republic.BlueDim) else Republic.Base,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("inline_speed_$rate"),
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
            PremiumIconButton(
                icon = Glyphs.Sliders,
                contentDescription = "Steuerzentrale öffnen",
                onClick = clock,
                size = 38.dp,
                modifier = Modifier.testTag("clock"),
            )
        } else {
            // On a narrow screen or with large letters date and money need the room. The clock keeps its picture and its full touch area.
            val narrow = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 340
            ClockPill(speed, clock, brief = narrow)
        }
        Mail(unread, reading, mail)
    } }
}

/** Messages from people and about the service. The figure counts only what is addressed to the player and not yet read. */
@Composable
private fun Mail(unread: Int, reading: Boolean, onClick: () -> Unit) = Box(Modifier.size(48.dp).clip(Republic.SmallCorner).clickable(role = androidx.compose.ui.semantics.Role.Tab, onClick = onClick).testTag("nav_HOLONET")
    .semantics(mergeDescendants = true) { contentDescription = if (unread > 0) "HoloNet, $unread neu" else "HoloNet"; selected = reading }, contentAlignment = Alignment.Center) {
    Icon(Glyphs.Sensors, null, Modifier.size(24.dp), tint = if (reading) Republic.Blue else Republic.Paper)
    if (unread > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp).heightIn(min = 18.dp).widthIn(min = 18.dp).clip(CircleShape).background(Republic.Blue), contentAlignment = Alignment.Center) {
        Text(if (unread > 99) "99+" else "$unread", Modifier.padding(horizontal = 4.dp).clearAndSetSemantics {}, style = MaterialTheme.typography.labelSmall, color = Republic.Oled) }
}

@Composable
internal fun ClockPill(speed: Int, onClick: () -> Unit, brief: Boolean = false) {
    val active = speed > 0
    Surface(
        onClick = onClick,
        shape = Republic.SmallCorner,
        color = if (active) Republic.BlueDim else Republic.Raised.copy(alpha = 0.7f),
        border = BorderStroke(0.75.dp, if (active) Republic.Blue.copy(alpha = 0.6f) else Republic.Line),
        modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).testTag("clock"),
    ) {
        Row(
            Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                if (active) Glyphs.PlayCircle else Glyphs.PauseCircle,
                if (brief) (if (active) "Zeit läuft, ${speed}×" else "Zeit steht. Tempo wählen") else null,
                Modifier.size(if (brief) 20.dp else 16.dp),
                tint = if (active) Republic.Mint else Republic.Blue,
            )
            if (!brief) Text(
                if (active) "${speed}×" else "Zeit",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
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

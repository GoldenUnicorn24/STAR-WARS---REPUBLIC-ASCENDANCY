package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.battle.BattleTimeline
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.BattleTasks
import ascendancy.simulation.BattleWatch
import ascendancy.simulation.TacticalEngine

private enum class Aim(val hint: String) {
    NONE("Schiff antippen zum Auswählen"), MOVE("Ziel auf der Karte antippen"), ATTACK("Gegnerisches Schiff antippen")
}

/** What lies over the lower part of the battle. Only one at a time, and nothing of it stays open by itself. */
private enum class Drawer { NONE, SHIPS, ORDERS, LAYERS, WEAPONS }

/**
 * Draws the session and sends commands. It holds no hull points, no damage and no rule of its own.
 * Replacing it with another renderer needs the same two things: a [TacticalSession] and the command call.
 * The screen never asks for an orientation. Upright is the normal case, a turned device gets the same battle.
 */
@Composable
internal fun TacticalScreen(
    world: WorldState, session: TacticalSession, model: CampaignViewModel,
    leave: () -> Unit, concluded: (EntityId) -> Unit,
) {
    val key = session.battleId.value
    var selected by rememberSaveable(key) { mutableStateOf(emptyList<String>()) }
    var aim by rememberSaveable(key) { mutableStateOf(Aim.NONE) }
    var formation by rememberSaveable(key) { mutableStateOf(Formation.LINE) }
    var drawer by rememberSaveable(key) { mutableStateOf(Drawer.NONE) }
    var ranges by rememberSaveable(key) { mutableStateOf(false) }
    var hardpointsLayer by rememberSaveable(key) { mutableStateOf(true) }
    var inspectedHardpoint by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var targets by rememberSaveable(key) { mutableStateOf(false) }
    var map by rememberSaveable { mutableStateOf(true) }
    var meter by rememberSaveable { mutableStateOf(false) }
    var briefed by rememberSaveable(key) { mutableStateOf(session.tick > 0) }
    var confirm by remember(session.battleId) { mutableStateOf<String?>(null) }
    val timeline = remember(session.battleId) { BattleTimeline(session) }
    var shown by remember(session.battleId) { mutableStateOf(session) }
    val view = remember(session.battleId) { BattleView() }
    LaunchedEffect(model.followBattle, model.animationsEnabled) { view.follow = model.followBattle && model.animationsEnabled }
    val own = shown.units.filter { it.commanded && it.warship }
    val chosen = selected.map(::EntityId).filter { id -> session.unitsById[id]?.active == true }.toSet()
    val group = session.units.filter { it.id in chosen }
    val ships = group.filter { !it.squadron }.map { it.id }.toSet()
    val singleShip = chosen.singleOrNull()?.let { shown.unitsById[it] }?.takeIf { it.active && !it.squadron }
    val singleProfile = singleShip?.let { WeaponCatalog.of(it.classId) }
    val activeHardpoint = if (singleProfile != null && inspectedHardpoint != null) singleProfile.byId[inspectedHardpoint] else null
    val modern = session.rules >= TacticalSession.BATTERIES
    // The result waits until the last bolt has landed and the last explosion has faded.
    val over = session.finished && shown.finished && !view.busy

    LaunchedEffect(singleShip?.id) {
        if (singleShip == null) {
            inspectedHardpoint = null
            if (drawer == Drawer.WEAPONS) drawer = Drawer.NONE
        } else if (inspectedHardpoint != null && WeaponCatalog.of(singleShip.classId).byId[inspectedHardpoint] == null) {
            inspectedHardpoint = null
        }
    }

    fun order(kind: TacticalOrderKind?, x: Int = 0, y: Int = 0, target: EntityId? = null, units: Set<EntityId> = chosen, stance: Stance? = null, point: AimPoint? = null, power: Energy? = null) {
        if (units.isNotEmpty()) model.commandBattle(units, kind, x, y, target, formation, stance, point, power)
        if (kind != null) aim = Aim.NONE
    }
    fun toggle(unit: TacticalUnit) {
        if (!unit.commanded || !unit.active || unit.ward) return
        val id = unit.id.value
        selected = if (id in selected) selected - id else selected + id
        inspectedHardpoint = null
    }
    fun touch(unit: TacticalUnit) {
        when {
            aim == Aim.ATTACK && unit.attacker != session.playerAttacks -> if (!unit.docked) order(TacticalOrderKind.ATTACK, target = unit.id)
            unit.commanded && unit.active && !unit.ward -> {
                val id = unit.id.value
                selected = if (chosen == setOf(unit.id)) emptyList() else if (aim == Aim.NONE) listOf(id) else (selected + id).distinct()
                inspectedHardpoint = null
            }
        }
    }
    BackHandler(!over && (drawer != Drawer.NONE || inspectedHardpoint != null || aim != Aim.NONE)) {
        when {
            drawer != Drawer.NONE -> drawer = Drawer.NONE
            inspectedHardpoint != null -> inspectedHardpoint = null
            else -> aim = Aim.NONE
        }
    }

    DisposableEffect(model.battleSpeed > 0) { model.audio.engines(model.battleSpeed > 0); onDispose { model.audio.engines(false) } }
    val density = LocalDensity.current
    var header by remember { mutableIntStateOf(0) }
    var console by remember { mutableIntStateOf(0) }
    // The round keys float above the console. Ships must not begin under them, and neither must their names.
    val keys = with(density) { if (over) 0f else 82.dp.toPx() }

    val guard = remember(session.battleId, model.battleQuality) { ascendancy.app.battle.QualityGuard() }
    Box(Modifier.fillMaxSize().background(Republic.Oled).testTag("tactical_screen")) {
        SpaceBackdrop(session.systemId, view)
        Battlefield(
            world = world,
            session = session,
            timeline = timeline,
            view = view,
            selected = chosen,
            speed = model.battleSpeed,
            quality = if (model.animationsEnabled) guard.level(model.battleQuality) else ascendancy.app.battle.BattleQuality.LOW,
            guard = guard.takeIf { model.autoQuality && model.animationsEnabled },
            sound = model.audio::battle,
            // Notices appear right below the header. Ships must not begin under them.
            top = header + with(density) { 34.dp.toPx() },
            bottom = console + keys,
            modifier = Modifier.fillMaxSize(),
            shown = { shown = it },
            layers = Layers(ranges || aim == Aim.ATTACK && chosen.size == 1, targets, meter, hardpointsLayer),
            onHold = ::toggle,
            inspectedHardpoint = activeHardpoint?.id,
            allowHardpointTap = aim == Aim.NONE,
            onHardpointTap = { _, hp ->
                inspectedHardpoint = if (inspectedHardpoint == hp.id) null else hp.id
            },
        ) { x, y, unit ->
            when {
                unit != null -> touch(unit)
                aim == Aim.MOVE -> order(TacticalOrderKind.MOVE, x, y)
                inspectedHardpoint != null -> inspectedHardpoint = null
                drawer != Drawer.NONE -> drawer = Drawer.NONE
                else -> Unit
            }
        }
        Surface(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { header = it.height }, color = Republic.Oled.copy(alpha = 0.86f)) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(bottom = Os.s)) {
                Row(Modifier.padding(start = 2.dp, end = Os.s).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(leave, Modifier.size(48.dp).testTag("battle_leave")) { Icon(Glyphs.ArrowBack, "Zurück zur Kampagne", tint = Republic.Paper) }
                    Column(Modifier.weight(1f)) {
                        Text(world.system(session.systemId).name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${phase(shown, model.battleSpeed, over)} · ${clock(shown)}", style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!session.finished) {
                        Key(if (model.battleSpeed == 2) "2×" else "1×", "battle_fast", active = false, modifier = Modifier.width(48.dp)) { model.playBattle(if (model.battleSpeed == 2) 1 else 2) }
                        Key(if (model.battleSpeed == 0) "Start" else "Pause", "battle_pause", active = model.battleSpeed == 0, modifier = Modifier.width(76.dp)) {
                            model.playBattle(if (model.battleSpeed == 0) 1 else 0) }
                    }
                }
                Balance(shown, Modifier.padding(horizontal = Os.m))
                TaskLine(shown, Modifier.padding(horizontal = Os.m))
            }
        }
        if (meter) view.meter?.let { text ->
            Text(text, Modifier.align(Alignment.TopEnd).padding(top = with(density) { header.toDp() } + 6.dp, end = 8.dp).background(Republic.Oled.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 4.dp).testTag("battle_meter"),
                style = MaterialTheme.typography.labelMedium, color = Republic.Paper, textAlign = TextAlign.End)
        }
        // Gone with the first order, the first step or a touch. It never holds anybody up.
        if (!briefed && session.tick == 0 && model.battleSpeed == 0 && chosen.isEmpty() && drawer == Drawer.NONE && !over) Box(Modifier.fillMaxSize().padding(top = with(density) { header.toDp() } + 12.dp, bottom = with(density) { (console + keys).toDp() } + 8.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.Center) {
            BriefingCard(world, session, Modifier, { briefed = true; model.playBattle(1) }, { briefed = true }) }
        if (map && view.moved && !over) MiniMap(session, timeline, view, header.toFloat(), console + keys,
            Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = with(density) { header.toDp() } + 10.dp).size(64.dp, 106.dp))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(!over && activeHardpoint != null && singleShip != null && drawer == Drawer.NONE,
                enter = expandVertically(republicMotion(160)) + fadeIn(republicMotion(130)),
                exit = shrinkVertically(republicMotion(140)) + fadeOut(republicMotion(110)),
            ) {
                val hp = activeHardpoint
                val shipUnit = singleShip
                if (hp != null && shipUnit != null) {
                    val liveState = shipUnit.weapons.firstOrNull { it.id == hp.id }
                    val targetName = liveState?.target?.let { shown.unitsById[it]?.name }
                    Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        HardpointInspectorCard(
                            hardpoint = hp,
                            liveState = liveState,
                            targetName = targetName,
                            onClose = { inspectedHardpoint = null },
                        )
                    }
                }
            }
            if (!over) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                if (modern && singleShip != null) {
                    RoundKey(Glyphs.Adjust, "Hardpoints & Bewaffnung", "battle_hardpoints", drawer == Drawer.WEAPONS || activeHardpoint != null) {
                        drawer = if (drawer == Drawer.WEAPONS) Drawer.NONE else Drawer.WEAPONS
                    }
                }
                if (chosen.isNotEmpty()) RoundKey(Glyphs.Crosshair, "Auf Auswahl zentrieren", "battle_focus") { view.focus(timeline, chosen, with(density) { 120.dp.toPx() }) }
                if (model.animationsEnabled) RoundKey(Glyphs.Camera, if (view.follow && !view.hands) "Kamera folgt. Ausschalten" else if (view.follow) "Kamera wieder folgen lassen" else "Kamera folgen lassen", "battle_follow", view.follow && !view.hands) {
                    if (view.follow && !view.hands) model.follow(false) else { view.reset(); model.follow(true) } }
                RoundKey(Glyphs.Fullscreen, "Gesamtübersicht", "battle_overview") { if (view.follow) model.follow(false); view.reset() }
                RoundKey(Glyphs.Layers, "Anzeige", "battle_layers", drawer == Drawer.LAYERS) { drawer = if (drawer == Drawer.LAYERS) Drawer.NONE else Drawer.LAYERS }
                RoundKey(Glyphs.AccountTree, "Schiffsliste", "battle_expand", drawer == Drawer.SHIPS) { drawer = if (drawer == Drawer.SHIPS) Drawer.NONE else Drawer.SHIPS }
            }
            AnimatedVisibility(!over && drawer != Drawer.NONE, enter = expandVertically(republicMotion(180)) + fadeIn(republicMotion(140)), exit = shrinkVertically(republicMotion(160)) + fadeOut(republicMotion(120))) {
                Surface(Modifier.fillMaxWidth().testTag("battle_drawer"), color = Republic.Base.copy(alpha = 0.95f), border = BorderStroke(0.75.dp, Republic.Hairline)) {
                    Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).heightIn(max = 330.dp)) {
                        when (drawer) {
                            Drawer.SHIPS -> Roster(session, shown, chosen, aim == Aim.ATTACK, ::touch, ::toggle)
                            Drawer.ORDERS -> Orders(session, group, modern, formation, { formation = it },
                                { kind -> order(kind, units = when (kind) { TacticalOrderKind.RECALL -> chosen - ships; else -> chosen }); drawer = Drawer.NONE },
                                { order(null, stance = it) }, { order(null, point = it) }, { order(null, units = ships, power = it) },
                                { ward -> order(TacticalOrderKind.ESCORT, target = ward, units = chosen - ships); drawer = Drawer.NONE },
                                { list -> selected = list.map { it.id.value }; inspectedHardpoint = null },
                                { model.playBattle(0); confirm = "delegate" })
                            Drawer.WEAPONS -> singleShip?.let { unit ->
                                HardpointDrawerList(
                                    unit = unit,
                                    shown = shown,
                                    selectedId = inspectedHardpoint,
                                    onPick = { hp ->
                                        inspectedHardpoint = if (inspectedHardpoint == hp.id) null else hp.id
                                        drawer = Drawer.NONE
                                        view.focus(timeline, setOf(unit.id), with(density) { 140.dp.toPx() })
                                    },
                                )
                            }
                            Drawer.LAYERS -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                PremiumSwitchRow("Hardpoints der Auswahl", "Zeigt Geschützstände direkt auf dem Rumpf. Antippen öffnet Feuersektor und Status.", hardpointsLayer, { hardpointsLayer = it; if (!it) inspectedHardpoint = null }, Modifier.testTag("layer_hardpoints"))
                                PremiumSwitchRow("Reichweiten der Auswahl", "Gelb: Sektoren der schwersten Batterien. Grün gestrichelt: Nahabwehr.", ranges, { ranges = it }, Modifier.testTag("layer_ranges"))
                                PremiumSwitchRow("Ziellinien aller Schiffe", "Wer gerade auf wen feuert oder zufliegt.", targets, { targets = it }, Modifier.testTag("layer_targets"))
                                PremiumSwitchRow("Übersichtskarte", "Erscheint, sobald du die Ansicht verschiebst.", map, { map = it }, Modifier.testTag("layer_map"))
                                Eyebrow("EFFEKTE", Republic.Subtle)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ascendancy.app.battle.BattleQuality.entries.forEach { level -> PremiumFilterChip(level.label, model.battleQuality == level, { model.chooseQuality(level) }, Modifier.testTag("quality_${level.name}")) } }
                                Caption(if (guard.steps == 0) model.battleQuality.note else "Für dieses Gefecht auf „${guard.level(model.battleQuality).label}“ vereinfacht, weil das Bild stockte.")
                                PremiumSwitchRow("Messwerte", "Bilder je Sekunde, Bildzeiten und Speicher, während das Gefecht läuft.", meter, { meter = it; if (!it) view.stopMeter() }, Modifier.testTag("layer_meter"))
                            }
                            Drawer.NONE -> Unit
                        }
                    }
                }
            }
            Surface(Modifier.onSizeChanged { console = it.height }, color = Republic.Oled.copy(alpha = 0.92f), border = BorderStroke(0.75.dp, Republic.Hairline)) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (over) Box(Modifier.padding(horizontal = 10.dp)) { Outcome(shown, model) { model.concludeBattle(session.battleId) { concluded(session.battleId) } } }
                    else {
                        // The own ships stand here all the time, with their state. One touch chooses, holding adds. Nobody has to hunt them on the map.
                        ShipStrip(shown, chosen, aim, { touch(it) }, { toggle(it) }) {
                            Key(if (chosen.isEmpty()) "Alle" else "Keine", if (chosen.isEmpty()) "battle_all" else "battle_none", modifier = Modifier.width(64.dp).height(56.dp), enabled = !session.finished) {
                                if (chosen.isEmpty()) selected = own.filter { it.active }.map { it.id.value } else { selected = emptyList(); aim = Aim.NONE }; inspectedHardpoint = null } }
                        Box(Modifier.padding(horizontal = 10.dp).heightIn(min = 34.dp)) { Selection(shown, shown.units.filter { it.id in chosen }, if (aim == Aim.NONE) null else aim.hint) }
                        val ready = chosen.isNotEmpty() && !session.finished
                        // With very large type the keys keep their full words and scroll instead.
                        val large = density.fontScale > 1.25f
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).then(if (large) Modifier.horizontalScroll(rememberScrollState()) else Modifier), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            fun each(share: Float) = if (large) Modifier.widthIn(min = 96.dp) else Modifier.weight(share)
                            Command("Bewegen", Glyphs.AltRoute, "battle_move", aim == Aim.MOVE, ready, modifier = each(1.15f)) { aim = if (aim == Aim.MOVE) Aim.NONE else Aim.MOVE }
                            Command("Angriff", Glyphs.Crosshair, "battle_attack", aim == Aim.ATTACK, ready, modifier = each(1f)) { aim = if (aim == Aim.ATTACK) Aim.NONE else Aim.ATTACK }
                            Command("Halten", Glyphs.Shield, "battle_hold", false, ready, modifier = each(1f)) { order(TacticalOrderKind.HOLD) }
                            Command("Rückzug", Glyphs.Orbit, "battle_retreat", false, ships.isNotEmpty() && !session.finished, Republic.Amber, each(1.1f)) { confirm = "retreat" }
                            Command("Mehr", Glyphs.MoreHoriz, "battle_orders", drawer == Drawer.ORDERS, !session.finished, modifier = each(0.9f)) { drawer = if (drawer == Drawer.ORDERS) Drawer.NONE else Drawer.ORDERS }
                        }
                    }
                }
            }
        }
        confirm?.let { kind ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                title = { Text(if (kind == "retreat") "Rückzug anordnen?" else "Gefecht übergeben?") },
                text = { Text(if (kind == "retreat") "${ships.size} ${if (ships.size == 1) "Schiff dreht" else "Schiffe drehen"} ab und ${if (ships.size == 1) "springt" else "springen"} nach ${if (modern) "15 Sekunden" else "Erreichen des eigenen Randes"} aus dem Gefecht. Bis dahin ${if (ships.size == 1) "kann es" else "können sie"} getroffen werden. Verlassen alle das Feld, geht der Orbit verloren."
                    else "Die Offiziere auf den Brücken führen dieses Gefecht sofort zu Ende. Du kannst danach keine Befehle mehr geben.") },
                confirmButton = { TextButton({
                    if (kind == "retreat") order(TacticalOrderKind.RETREAT, units = ships) else { drawer = Drawer.NONE; model.delegateBattle() }
                    confirm = null
                }, Modifier.testTag("battle_confirm")) { Text("Anordnen") } },
                dismissButton = { TextButton({ confirm = null }) { Text("Abbrechen") } },
            )
        }
        model.notice?.let { text ->
            LaunchedEffect(text) { kotlinx.coroutines.delay(2_600); model.dismissNotice() }
            Box(Modifier.align(Alignment.TopCenter).padding(top = with(density) { header.toDp() } + 8.dp, start = 16.dp, end = 16.dp)) {
                Surface(shape = Republic.SmallCorner, color = Republic.Base.copy(alpha = 0.9f)) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Republic.Amber, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

/** Both sides in one bar: how much hull and shield is left on each of them. Freighters do not count, they do not fight. */
@Composable
private fun Balance(s: TacticalSession, modifier: Modifier) { fun sum(side: Boolean) = s.units.filter { it.attacker == side && it.warship && it.active }.sumOf { (it.hull + it.shields).toLong() }
    fun count(side: Boolean) = s.units.count { it.attacker == side && it.warship && it.active }
    val own = sum(s.playerAttacks); val foe = sum(!s.playerAttacks); val share = if (own + foe == 0L) 0.5f else own.toFloat() / (own + foe)
    Row(modifier.fillMaxWidth().testTag("battle_balance").semantics(mergeDescendants = true) { contentDescription = "Eigene Kräfte ${(share * 100).toInt()} Prozent" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) {
        Text("${count(s.playerAttacks)}", style = MaterialTheme.typography.titleSmall, color = Republic.Navy)
        Row(Modifier.weight(1f).height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) { Box(Modifier.weight(share.coerceIn(0.02f, 0.98f)).fillMaxHeight().background(Republic.Navy)); Box(Modifier.weight((1f - share).coerceIn(0.02f, 0.98f)).fillMaxHeight().background(Republic.Red)) }
        Text("${count(!s.playerAttacks)}", style = MaterialTheme.typography.titleSmall, color = Republic.Red)
    } }

/** What this battle is about besides the orbit, how far it has come and how long it still takes. */
@Composable
private fun TaskLine(s: TacticalSession, modifier: Modifier) { val t = s.task ?: return; val wards = s.units.filter { it.ward }; val away = wards.count { it.escaped }; val lost = wards.count { it.destroyed }
    val left = ((t.ticks - s.tick) / TacticalSession.TICKS_PER_SECOND).coerceAtLeast(0); val clock = "%d:%02d".format(left / 60, left % 60)
    val text = when (t.kind) {
        BattleTaskKind.CONVOY -> "$away von ${t.ships} Frachtern gesprungen" + if (lost > 0) ", $lost verloren" else ""
        BattleTaskKind.INTERCEPT -> (if (away + lost == t.ships) "Kein Frachter mehr da" else "${t.ships - away - lost} von ${t.ships} Frachtern noch zu holen") + if (lost > 0) ", $lost zerstört" else ""
        BattleTaskKind.HOLD -> if (s.held) "Das Depot ist geräumt. Du darfst dich absetzen." else "Halten, bis das Depot geräumt ist" }
    val tint = when (t.kind) { BattleTaskKind.CONVOY -> if (lost * 2 >= t.ships) Republic.Red else if (lost > 0) Republic.Amber else Republic.Mint; BattleTaskKind.INTERCEPT -> if (away * 2 >= t.ships) Republic.Red else Republic.Amber; BattleTaskKind.HOLD -> if (s.held) Republic.Mint else Republic.Amber }
    Column(modifier.fillMaxWidth().padding(top = Os.s).testTag("battle_task")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.s)) { Text(t.kind.label, style = MaterialTheme.typography.labelLarge, color = Republic.Metal); Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 2)
            if (left > 0 && !s.held && away + lost < t.ships) Text(clock, style = MaterialTheme.typography.labelLarge, color = Republic.Paper) }
        if (t.kind == BattleTaskKind.HOLD && !s.held) Gauge(s.tick * 100 / t.ticks, Modifier.fillMaxWidth().padding(top = Os.xs), Republic.Amber)
    } }

/** Every own ship with its shields, its hull and what it is doing. Wings follow the ships they fly from. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ShipStrip(s: TacticalSession, chosen: Set<EntityId>, aim: Aim, touch: (TacticalUnit) -> Unit, hold: (TacticalUnit) -> Unit, lead: @Composable () -> Unit) {
    val ships = s.units.filter { it.commanded && it.warship }; val wings = s.units.filter { it.commanded && it.squadron }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp).testTag("ship_strip"), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        lead()
        (ships + wings).forEach { u -> val on = u.id in chosen
            Column(Modifier.width(if (u.squadron) 84.dp else 104.dp).height(56.dp).clip(Republic.SmallCorner).background(if (on) Republic.BlueDim else Republic.Raised.copy(alpha = if (u.active) 0.9f else 0.35f))
                .drawBehind { if (on) drawRect(Republic.Blue, size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())) }
                .combinedClickable(enabled = u.active, onLongClickLabel = "Zur Gruppe hinzufügen", onLongClick = { hold(u) }) { touch(u) }.semantics { selected = on }.testTag("strip_${u.id.value}").padding(horizontal = Os.s, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                Text(u.name.removePrefix("RS ").removePrefix("CS ").removePrefix("Staffel "), style = MaterialTheme.typography.labelMedium, color = if (u.active) Republic.Paper else Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!u.active) Text(if (u.destroyed) "zerstört" else "abgesetzt", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = if (u.destroyed) Republic.Red else Republic.Amber)
                else if (u.squadron) Text("${TacticalEngine.crafts(u)} · ${if (u.docked) "Hangar" else "fliegt"}", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = Republic.Muted, maxLines = 1)
                else { Bar(u.shieldPct, Republic.Navy); Bar(u.hullPct, conditionColor(u.hullPct))
                    Text(condition(u) ?: when (u.order) { TacticalOrderKind.ATTACK -> "greift an"; TacticalOrderKind.MOVE -> "in Fahrt"; TacticalOrderKind.HOLD -> "hält"; TacticalOrderKind.RETREAT -> "setzt sich ab"; else -> "frei" }, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            } }
    }
}

/** An order with its sign. High enough for a thumb that does not look. */
@Composable
internal fun Command(label: String, icon: ImageVector, tag: String, active: Boolean = false, enabled: Boolean = true, tint: Color = Republic.Blue, modifier: Modifier = Modifier, onClick: () -> Unit) = Surface(
    onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 58.dp).semantics { selected = active }.testTag(tag), shape = Republic.SmallCorner, color = if (active) tint else Republic.Raised.copy(alpha = if (enabled) 0.95f else 0.4f)) {
    val ink = if (active) Republic.Oled else if (!enabled) Republic.Subtle else if (tint == Republic.Amber) tint else Republic.Paper
    Column(Modifier.padding(horizontal = 2.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (active) Republic.Oled else if (enabled) tint else Republic.Subtle)
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, color = ink) }
}

private fun phase(session: TacticalSession, speed: Int, over: Boolean): String {
    val fighting = session.shots.isNotEmpty() || session.salvos.isNotEmpty() || session.units.any { !it.squadron && it.shields < it.shieldsMax && it.target != null }
    return when {
        over || session.finished -> "Entschieden"
        speed == 0 -> "Angehalten"
        fighting -> "Feuergefecht"
        else -> "Annäherung"
    }
}

private fun clock(session: TacticalSession): String {
    val seconds = session.tick / TacticalSession.TICKS_PER_SECOND
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** Both sides next to each other. A tap selects or gives the target, holding adds to the group. */
@Composable
private fun Roster(session: TacticalSession, shown: TacticalSession, chosen: Set<EntityId>, aiming: Boolean, touch: (TacticalUnit) -> Unit, toggle: (TacticalUnit) -> Unit) {
    fun part(attacker: Boolean) = shown.units.filter { it.attacker == attacker }.let { all -> all.filter { it.warship } + all.filter { it.ward } + all.filter { it.squadron } }
    val targets = chosen.mapNotNull { session.unitsById[it]?.target }.toSet()
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((title, side, tint) in listOf(Triple("EIGENE", session.playerAttacks, Republic.Blue), Triple("GEGNER", !session.playerAttacks, Republic.Red))) {
            val units = part(side)
            LazyColumn(Modifier.weight(1f).testTag(if (side == session.playerAttacks) "roster_own" else "roster_enemy"), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item { Eyebrow("$title · ${units.count { it.active && it.warship }}", tint) }
                items(units, key = { it.id.value }) { unit ->
                    val mine = side == session.playerAttacks
                    UnitChip(unit, if (mine) unit.id in chosen else unit.id in targets, tint, if (mine) unit.commanded else aiming && !unit.docked, { touch(unit) }, { toggle(unit) })
                }
            }
        }
    }
}

@Composable
private fun QuickPick(session: TacticalSession, group: List<TacticalUnit>, pick: (List<TacticalUnit>) -> Unit) {
    val ready = session.units.filter { it.commanded && it.active && !it.ward }
    Eyebrow("SCHNELLE AUSWAHL", Republic.Subtle)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((word, tag, list) in listOf(Triple("Alle Schiffe", "ships", ready.filter { !it.squadron }), Triple("Schwere Schiffe", "heavy", ready.filter { !it.squadron }.let { all -> all.filter { it.hullMax * 2 >= all.maxOf { s -> s.hullMax } } }), Triple("Geleitschiffe", "escorts", ready.filter { !it.squadron }.let { all -> all.filter { it.hullMax * 2 < all.maxOf { s -> s.hullMax } } }),
            Triple("Beschädigte", "hurt", ready.filter { !it.squadron && it.hullPct < 60 }), Triple("Staffeln", "wings", ready.filter { it.squadron })))
            if (list.isNotEmpty()) PremiumFilterChip("$word · ${list.size}", group.map { it.id }.toSet() == list.map { it.id }.toSet(), { pick(list) }, Modifier.testTag("pick_$tag")) }
}

/** Everything that is not needed every few seconds. One tap away, and explained in one line each. */
@Composable
private fun Orders(
    session: TacticalSession, group: List<TacticalUnit>, modern: Boolean, formation: Formation, form: (Formation) -> Unit,
    order: (TacticalOrderKind) -> Unit, behave: (Stance) -> Unit, aim: (AimPoint) -> Unit, power: (Energy) -> Unit, escort: (EntityId) -> Unit, pick: (List<TacticalUnit>) -> Unit, delegate: () -> Unit,
) {
    val ships = group.filter { !it.squadron }
    val wings = group.filter { it.squadron }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Who has chosen nobody yet needs this first. Afterwards the orders come first and it waits below them.
        if (group.isEmpty()) QuickPick(session, group, pick)
        if (group.isEmpty()) Caption("Wähle zuerst Schiffe oder Staffeln aus. Gedrückt halten fügt eine Einheit zur Gruppe hinzu.")
        if (modern && group.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Key(if (ships.isEmpty()) "Starten und jagen" else "Feuer frei", "order_free", modifier = Modifier.weight(1f)) { order(TacticalOrderKind.FREE) }
                if (wings.isNotEmpty() && ships.isEmpty() && session.rules >= TacticalSession.HANGARS) Key("Abfangen", "order_intercept", modifier = Modifier.weight(1f)) { order(TacticalOrderKind.INTERCEPT) }
                if (wings.isNotEmpty()) Key("Zurückrufen", "order_recall", modifier = Modifier.weight(1f)) { order(TacticalOrderKind.RECALL) }
            }
            if (ships.isNotEmpty()) {
                Choice("FORMATION BEIM BEWEGEN", Formation.entries, formation, { it.label }, "formation", form)
                val stance = ships.map { it.stance }.distinct().singleOrNull()
                Choice("VERHALTEN", Stance.entries, stance, { it.label }, "stance", behave)
                Caption(stance?.note ?: "Die gewählten Schiffe verhalten sich unterschiedlich.")
                val point = ships.map { it.aim }.distinct().singleOrNull()
                Choice("ZIELPUNKT", if (session.rules >= TacticalSession.SYSTEMS) AimPoint.entries else AimPoint.entries.take(3), point, { it.label }, "aim", aim)
                if (point != null && point != AimPoint.HULL) Caption("Weniger Schaden am Rumpf. ${point.effect}")
                if (session.rules >= TacticalSession.SYSTEMS) { val energy = ships.map { it.energy }.distinct().singleOrNull()
                    Choice("REAKTORLEISTUNG", Energy.entries, energy, { it.label }, "energy", power)
                    Caption(energy?.note ?: "Die gewählten Schiffe verteilen ihre Leistung unterschiedlich.")
                    ships.singleOrNull()?.let { ship -> val broken = AimPoint.entries.drop(1).filter { ship.loss(it) > 0 }
                        Caption(if (broken.isEmpty()) "Alle Systeme arbeiten." else "Schäden: " + broken.joinToString { "${it.label} ${ship.loss(it)} %" }, Modifier.testTag("battle_systems")) } }
            }
            if (wings.isNotEmpty()) Caption(wings.joinToString(" · ") { "${it.name}: ${TacticalEngine.crafts(it)} Maschinen, ${errand(it)}" })
            if (wings.isNotEmpty() && ships.isEmpty() && session.rules >= TacticalSession.HANGARS) {
                Eyebrow("BEGLEITSCHUTZ FÜR", Republic.Subtle)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    session.units.filter { it.attacker == session.playerAttacks && it.active && it !in group }.sortedBy { it.squadron }.forEach { ward ->
                        PremiumFilterChip(ward.name, wings.all { it.order == TacticalOrderKind.ESCORT && it.target == ward.id }, { escort(ward.id) }, Modifier.testTag("escort_${ward.id.value}")) }
                }
                Caption("Staffeln kehren von selbst zum Tanken und Aufmunitionieren zurück. Danach setzen sie ihren Auftrag fort.")
            }
        }
        if (!modern) Caption("Dieses Gefecht begann vor der Umstellung auf Batterien. Es läuft nach den alten Regeln zu Ende.")
        if (group.isNotEmpty()) QuickPick(session, group, pick)
        Key("Gefecht an die Offiziere übergeben", "battle_delegate", enabled = !session.finished, modifier = Modifier.fillMaxWidth(), onClick = delegate)
    }
}

@Composable
private fun <T : Enum<T>> Choice(title: String, options: List<T>, current: T?, label: (T) -> String, tag: String, pick: (T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Eyebrow(title, Republic.Subtle)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option -> PremiumFilterChip(label(option), option == current, { pick(option) }, Modifier.testTag("${tag}_${option.name}")) }
    }
}

@Composable
private fun Key(
    label: String, tag: String, active: Boolean = false, enabled: Boolean = true, tint: Color = Republic.Blue, modifier: Modifier = Modifier, onClick: () -> Unit,
) = Surface(
    onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp).semantics { selected = active }.testTag(tag), shape = Republic.SmallCorner,
    color = if (active) tint else Republic.Raised.copy(alpha = if (enabled) 0.95f else 0.45f),
) {
    Box(Modifier.padding(horizontal = 4.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
            color = if (active) Republic.Oled else if (!enabled) Republic.Subtle else if (tint == Republic.Amber) tint else Republic.Paper)
    }
}

/** The same keys for the battle on the ground. */
@Composable
internal fun BattleKey(label: String, tag: String, active: Boolean = false, enabled: Boolean = true, tint: Color = Republic.Blue, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Key(label, tag, active, enabled, tint, modifier, onClick)

@Composable
internal fun BattleRoundKey(icon: ImageVector, label: String, tag: String, active: Boolean = false, onClick: () -> Unit) = RoundKey(icon, label, tag, active, onClick)

@Composable
internal fun BattleBar(value: Int, color: Color) = Bar(value, color)

@Composable
private fun RoundKey(icon: ImageVector, label: String, tag: String, active: Boolean = false, onClick: () -> Unit) = Surface(
    onClick = onClick, modifier = Modifier.size(48.dp).semantics { selected = active }.testTag(tag), shape = Republic.Pill,
    color = if (active) Republic.BlueDim else Republic.Oled.copy(alpha = 0.72f), border = BorderStroke(0.75.dp, if (active) Republic.Blue else Republic.Hairline),
) { Box(contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(20.dp), tint = Republic.Paper) } }

@Composable
private fun Selection(session: TacticalSession, chosen: List<TacticalUnit>, hint: String?) {
    val only = chosen.singleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(hint ?: when {
            chosen.isEmpty() -> Aim.NONE.hint
            only != null -> only.name + (only.target?.let { session.unitsById[it] }?.let { " → ${it.name}" }.orEmpty())
            chosen.any { it.squadron } -> "${chosen.count { !it.squadron }} Schiffe, ${chosen.count { it.squadron }} Staffeln ausgewählt"
            else -> "${chosen.size} Schiffe ausgewählt"
        }, style = MaterialTheme.typography.titleSmall, color = if (hint != null) Republic.Amber else Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            only != null && only.squadron -> Text("${TacticalEngine.crafts(only)} von ${TacticalEngine.craftsMax(only)} Maschinen · ${errand(only)}", style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            only != null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Meter("Schilde", only.shieldPct, Republic.Blue, Modifier.weight(1f))
                Meter("Hülle", only.hullPct, conditionColor(only.hullPct), Modifier.weight(1f))
                condition(only)?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Republic.Amber, maxLines = 1) }
            }
            else -> { val now = BattleWatch.top(session)
                Text(now.text, Modifier.testTag("battle_watch"), style = MaterialTheme.typography.labelMedium, color = when (now.level) { BattleWatch.Level.DANGER -> Republic.Red; BattleWatch.Level.CAUTION -> Republic.Amber; else -> Republic.Muted }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The one thing about a ship that matters most right now. */
private fun condition(unit: TacticalUnit): String? = when {
    unit.order == TacticalOrderKind.RETREAT && unit.weapons.isNotEmpty() -> "Sprung ${((TacticalSession.JUMP_TICKS - unit.jump) / TacticalSession.TICKS_PER_SECOND).coerceAtLeast(0)} s"
    unit.disrupted > 0 -> "Ionenstörung"
    unit.weapons.any { it.out } -> "${unit.weapons.count { it.out }} Batt. aus"
    else -> null
}

private fun errand(unit: TacticalUnit) = when {
    unit.docked && unit.service > 0 -> "wird versorgt, noch ${unit.service / TacticalSession.TICKS_PER_SECOND + 1} s"
    unit.docked -> "im Hangar"
    unit.resume != null -> "kehrt zum Versorgen zurück"
    unit.order == TacticalOrderKind.INTERCEPT -> "fängt ab"
    unit.order == TacticalOrderKind.ESCORT -> "deckt"
    unit.order == TacticalOrderKind.RECALL -> "auf dem Rückweg"
    unit.target != null -> "im Angriff"
    else -> "in der Luft"
}

@Composable
private fun Meter(label: String, value: Int, color: Color, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text("$label $value", style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1)
    Box(Modifier.weight(1f)) { Bar(value, color) }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun UnitChip(unit: TacticalUnit, marked: Boolean, tint: Color, usable: Boolean, onClick: () -> Unit, onHold: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Republic.SmallCorner)
        .background(if (marked) tint.copy(alpha = 0.22f) else Republic.Raised.copy(alpha = if (unit.active) 0.9f else 0.4f))
        .combinedClickable(enabled = unit.active && usable, onLongClickLabel = "Zur Gruppe hinzufügen", onLongClick = onHold, onClick = onClick)
        .semantics { selected = marked }.testTag("unit_${unit.id.value}"),
) {
    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val hidden = unit.active && !unit.seen && !unit.commanded && !unit.docked && tint == Republic.Red
        Text(if (hidden) (if (unit.squadron) "Kleiner Kontakt" else "Kontakt") else unit.name, style = MaterialTheme.typography.labelLarge, color = if (unit.active) Republic.Paper else Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            hidden -> Text("Noch nicht erkannt", style = MaterialTheme.typography.labelSmall, color = Republic.Muted, maxLines = 1)
            !unit.active -> Text(if (unit.destroyed) "Zerstört" else "Abgesetzt", style = MaterialTheme.typography.labelSmall, color = if (unit.destroyed) Republic.Red else Republic.Amber)
            unit.squadron -> Text("${TacticalEngine.crafts(unit)} Maschinen · ${errand(unit)}", style = MaterialTheme.typography.labelSmall, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else -> {
                Text("Schilde ${unit.shieldPct} · Hülle ${unit.hullPct}", style = MaterialTheme.typography.labelSmall, color = Republic.Muted, maxLines = 1)
                Bar(unit.shieldPct, Republic.Blue)
                Bar(unit.hullPct, conditionColor(unit.hullPct))
            }
        }
    }
}

@Composable
private fun Bar(value: Int, color: Color) = Box(Modifier.fillMaxWidth().height(3.dp).background(Republic.Elevated)) {
    Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0, 100) / 100f).background(color))
}

@Composable
private fun Outcome(session: TacticalSession, model: CampaignViewModel, conclude: () -> Unit) {
    fun left(attacker: Boolean) = session.units.count { it.attacker == attacker && it.active && it.warship }
    val ownLeft = left(session.playerAttacks)
    val enemyLeft = left(!session.playerAttacks)
    val title = when {
        ownLeft > 0 && enemyLeft == 0 -> "Der Orbit gehört dir"
        ownLeft == 0 && enemyLeft > 0 -> if (session.units.any { it.commanded && it.warship && it.escaped }) "Verband hat sich abgesetzt" else "Gefecht verloren"
        else -> "Keine Entscheidung"
    }
    // The task has its own answer. It can be yes under a headline that says no.
    val task = remember(session.tick, session.finished) { BattleTasks.verdict(session) }?.success
    Column(Modifier.fillMaxWidth().testTag("battle_outcome"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = Republic.Paper)
        if (task != null) Presence(if (task) "Auftrag erfüllt" else "Auftrag nicht erfüllt", if (task) Republic.Mint else Republic.Amber, Modifier.testTag("outcome_verdict"))
        BattleTasks.outcome(session)?.let { Text(it, Modifier.testTag("outcome_task"), style = MaterialTheme.typography.bodyLarge, color = Republic.Metal) }
        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            for ((label, side) in listOf("Eigene Seite" to session.playerAttacks, "Gegner" to !session.playerAttacks)) {
                Eyebrow(label.uppercase(), if (side == session.playerAttacks) Republic.Blue else Republic.Red)
                session.units.filter { it.attacker == side }.forEach { unit ->
                    val state = when {
                        unit.destroyed -> "zerstört"
                        unit.squadron -> "${TacticalEngine.crafts(unit)} von ${TacticalEngine.craftsMax(unit)} Maschinen"
                        unit.escaped -> "abgesetzt · Hülle ${unit.hullPct} %"
                        else -> "Hülle ${unit.hullPct} % · Schilde ${unit.shieldPct} %"
                    }
                    Text("${unit.name} · $state", style = MaterialTheme.typography.bodyMedium, color = if (unit.destroyed) Republic.Red else Republic.Muted)
                }
            }
            Caption("${TacticalEngine.hours(session)} Stunden Einsatzzeit. Mit dem Bericht werden Schäden und Verluste in die Bestände übernommen.")
        }
        PrimaryAction("Bericht übernehmen", conclude, Modifier.fillMaxWidth().testTag("battle_conclude"), Glyphs.Check, !model.busy)
    }
}

/** Scrollable live hardpoint status list for the currently selected ship in the 2D tactical screen. */
@Composable
private fun HardpointDrawerList(
    unit: TacticalUnit,
    shown: TacticalSession,
    selectedId: String?,
    onPick: (Hardpoint) -> Unit,
) {
    val profile = WeaponCatalog.of(unit.classId)
    val stateById = unit.weapons.associateBy { it.id }
    LazyColumn(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("battle_hardpoints_list"),
        contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("HARDPOINTS · ${unit.name.uppercase()}", Republic.Blue)
                Text(
                    "${unit.weapons.count { !it.out }} / ${profile.hardpoints.size} aktiv",
                    style = MaterialTheme.typography.labelSmall,
                    color = Republic.Muted,
                )
            }
        }
        items(profile.hardpoints, key = { it.id }) { hp ->
            val state = stateById[hp.id]
            val tint = hardpointColor(hp.category)
            val isPicked = hp.id == selectedId
            val statusText = when {
                state == null -> "Bereit"
                state.out -> "Ausgefallen"
                hp.ammo > 0 && state.ammo < hp.barrels -> "Leer"
                state.cooldown > 0 -> "Lädt ${"%.1f".format(java.util.Locale.GERMANY, state.cooldown / 10f)} s"
                else -> "Bereit"
            }
            val statusTint = when {
                state?.out == true -> Republic.Red
                hp.ammo > 0 && (state?.ammo ?: 0) < hp.barrels -> Republic.Amber
                (state?.cooldown ?: 0) > 0 -> Republic.Amber
                else -> Republic.Mint
            }
            val targetName = state?.target?.let { shown.unitsById[it]?.name }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Republic.SmallCorner)
                    .background(if (isPicked) tint.copy(alpha = 0.16f) else Republic.Raised.copy(alpha = if (state?.out == true) 0.45f else 0.9f))
                    .clickable { onPick(hp) }
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .testTag("battle_hp_${hp.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Canvas(Modifier.size(14.dp)) {
                    drawHardpointMarker(
                        at = Offset(size.width / 2f, size.height / 2f),
                        hardpoint = hp,
                        px = 1.dp.toPx(),
                        scale = 0.95f,
                        out = state?.out == true,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(hp.name, style = MaterialTheme.typography.labelLarge, color = if (state?.out == true) Republic.Subtle else Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${hp.weaponType.short} · ${hp.mountPosition.label} · ${hp.sectorLabel()} · ${hp.targetTypes.label}" +
                            (targetName?.let { " · → $it" }.orEmpty()),
                        style = MaterialTheme.typography.labelSmall,
                        color = Republic.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(statusText, style = MaterialTheme.typography.labelSmall, color = statusTint, maxLines = 1)
                    if (hp.ammo > 0) {
                        Text("${state?.ammo ?: 0}/${hp.ammo}", style = MaterialTheme.typography.labelSmall, color = Republic.Subtle, maxLines = 1)
                    } else {
                        Text(number(hp.range.toLong()), style = MaterialTheme.typography.labelSmall, color = Republic.Subtle, maxLines = 1)
                    }
                }
            }
        }
    }
}

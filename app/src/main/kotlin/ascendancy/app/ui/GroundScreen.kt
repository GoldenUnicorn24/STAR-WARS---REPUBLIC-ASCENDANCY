package ascendancy.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.battle.BattleQuality
import ascendancy.app.battle.QualityGuard
import ascendancy.app.battle.GroundTimeline
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.GroundBattle

private enum class GroundAim(val hint: String) { NONE("Trupp antippen zum Auswählen"), MOVE("Ziel auf der Karte antippen"), ATTACK("Sichtbaren Gegner antippen") }
private enum class GroundDrawer { NONE, TROOPS, ORDERS, LAYERS }

/** Draws the session and sends commands, nothing else. Upright, with the own side always at the lower edge. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroundScreen(world: WorldState, session: GroundSession, model: CampaignViewModel, leave: () -> Unit, concluded: (EntityId) -> Unit) {
    val key = session.operationId.value
    var selected by rememberSaveable(key) { mutableStateOf(emptyList<String>()) }
    var aim by rememberSaveable(key) { mutableStateOf(GroundAim.NONE) }
    var formation by rememberSaveable(key) { mutableStateOf(SquadFormation.LINE) }
    var drawer by rememberSaveable(key) { mutableStateOf(GroundDrawer.NONE) }
    var ranges by rememberSaveable { mutableStateOf(false) }
    var terrain by rememberSaveable { mutableStateOf(false) }
    var meter by rememberSaveable { mutableStateOf(false) }
    var confirm by remember(key) { mutableStateOf<String?>(null) }
    val timeline = remember(key) { GroundTimeline(session) }
    var shown by remember(key) { mutableStateOf(session) }
    val view = remember(key) { GroundView() }
    LaunchedEffect(model.followBattle, model.animationsEnabled) { view.follow = model.followBattle && model.animationsEnabled }
    val chosen = selected.filter { session.squadsById[it]?.let { s -> s.active && s.commanded } == true }.toSet()
    val own = shown.squads.filter { it.attacker == session.playerAttacks }
    val over = session.finished && shown.finished && !view.busy
    val wave = if (session.playerAttacks && session.squads.any { it.attacker && it.reserve }) GroundBattle.waveObstacle(session) ?: "" else null

    fun order(kind: SquadOrder, x: Int = 0, y: Int = 0, target: String? = null, squads: Set<String> = chosen) {
        if (squads.isNotEmpty()) model.commandGround(squads, kind, x, y, target, formation)
        aim = GroundAim.NONE
    }
    fun toggle(squad: GroundSquad) { if (squad.commanded && squad.active) selected = if (squad.id in selected) selected - squad.id else selected + squad.id }
    fun touch(squad: GroundSquad) {
        when {
            squad.attacker != session.playerAttacks -> if (aim == GroundAim.ATTACK) order(SquadOrder.ATTACK, target = squad.id)
            squad.commanded && squad.active && aim == GroundAim.NONE -> selected = if (chosen == setOf(squad.id)) emptyList() else listOf(squad.id)
        }
    }
    BackHandler(!over && (drawer != GroundDrawer.NONE || aim != GroundAim.NONE)) { if (drawer != GroundDrawer.NONE) drawer = GroundDrawer.NONE else aim = GroundAim.NONE }

    val density = LocalDensity.current
    var header by remember { mutableIntStateOf(0) }
    var console by remember { mutableIntStateOf(0) }
    val keys = with(density) { if (over) 0f else 58.dp.toPx() }
    val guard = remember(session.operationId, model.battleQuality) { QualityGuard() }
    Box(Modifier.fillMaxSize().background(Republic.Oled).testTag("ground_screen")) {
        GroundField(
            session, timeline, view, chosen, model.battleSpeed, if (model.animationsEnabled) guard.level(model.battleQuality) else BattleQuality.LOW,
            header.toFloat(), console + keys, Modifier.fillMaxSize(), republic = world.factions.first { it.id == world.player.factionId }.allegiance != Allegiance.SEPARATIST, shown = { shown = it },
            layers = GroundLayers(ranges || aim == GroundAim.ATTACK && chosen.size == 1, terrain, meter), onHold = ::toggle, sound = model.audio::battle, guard = guard.takeIf { model.autoQuality && model.animationsEnabled },
        ) { x, y, squad ->
            when {
                aim == GroundAim.MOVE -> order(SquadOrder.MOVE, x, y)
                squad != null -> touch(squad)
                drawer != GroundDrawer.NONE -> drawer = GroundDrawer.NONE
                else -> Unit
            }
        }
        Surface(Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { header = it.height }, color = Republic.Oled.copy(alpha = 0.86f)) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(start = 2.dp, end = 8.dp)) {
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(leave, Modifier.size(48.dp).testTag("ground_leave")) { Icon(Glyphs.ArrowBack, "Zurück zur Kampagne", tint = Republic.Paper) }
                    Column(Modifier.weight(1f)) {
                        Text("${session.goal.label} · ${world.system(session.systemId).name}", style = MaterialTheme.typography.titleSmall, color = Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${if (over) "Entschieden" else if (model.battleSpeed == 0) "Angehalten" else if (shown.shots.isNotEmpty()) "Feuergefecht" else "Vormarsch"} · ${clock(shown)} · ${session.biome.label}",
                            style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (!session.finished) {
                        BattleKey(if (model.battleSpeed == 2) "2×" else "1×", "ground_fast", modifier = Modifier.width(48.dp)) { model.playBattle(if (model.battleSpeed == 2) 1 else 2) }
                        BattleKey(if (model.battleSpeed == 0) "Start" else "Pause", "ground_pause", active = model.battleSpeed == 0, modifier = Modifier.width(72.dp)) { model.playBattle(if (model.battleSpeed == 0) 1 else 0) }
                    }
                }
                Text(if (over) session.outcome?.cause ?: progress(shown) else progress(shown), Modifier.padding(start = 12.dp, bottom = 6.dp).testTag("ground_goal"), style = MaterialTheme.typography.labelMedium, color = Republic.Mint, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (meter) view.meter?.let { text ->
            Text(text, Modifier.align(Alignment.TopEnd).padding(top = with(density) { header.toDp() } + 6.dp, end = 8.dp).background(Republic.Oled.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 4.dp).testTag("ground_meter"),
                style = MaterialTheme.typography.labelMedium, color = Republic.Paper, textAlign = TextAlign.End)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!over) FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (wave != null) { BattleKey("Welle landen", "ground_wave", enabled = wave.isEmpty() && !session.finished, tint = Republic.Mint, active = wave.isEmpty(), modifier = Modifier.width(118.dp)) { model.landWave() }; Spacer(Modifier.weight(1f)) }
                if (chosen.isNotEmpty() && !(view.follow && !view.hands)) BattleRoundKey(Glyphs.Crosshair, "Auf Auswahl zentrieren", "ground_focus") { view.focus(!session.playerAttacks, header.toFloat(), console + keys, timeline.poses().filter { it.squad.id in chosen }) }
                if (model.animationsEnabled) BattleRoundKey(Glyphs.Camera, if (view.follow && !view.hands) "Kamera folgt. Ausschalten" else if (view.follow) "Kamera wieder folgen lassen" else "Kamera folgen lassen", "ground_follow", view.follow && !view.hands) {
                    if (view.follow && !view.hands) model.follow(false) else { view.reset(); model.follow(true) } }
                BattleRoundKey(Glyphs.Fullscreen, "Ganze Karte", "ground_overview") { if (view.follow) model.follow(false); view.reset() }
                BattleRoundKey(Glyphs.Layers, "Anzeige", "ground_layers", drawer == GroundDrawer.LAYERS) { drawer = if (drawer == GroundDrawer.LAYERS) GroundDrawer.NONE else GroundDrawer.LAYERS }
                BattleRoundKey(Glyphs.AccountTree, "Truppenliste", "ground_troops", drawer == GroundDrawer.TROOPS) { drawer = if (drawer == GroundDrawer.TROOPS) GroundDrawer.NONE else GroundDrawer.TROOPS }
            }
            AnimatedVisibility(!over && drawer != GroundDrawer.NONE, enter = expandVertically(republicMotion(180)) + fadeIn(republicMotion(140)), exit = shrinkVertically(republicMotion(160)) + fadeOut(republicMotion(120))) {
                Surface(Modifier.fillMaxWidth().testTag("ground_drawer"), color = Republic.Base.copy(alpha = 0.95f), border = BorderStroke(0.75.dp, Republic.Hairline)) {
                    Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).heightIn(max = 330.dp)) {
                        when (drawer) {
                            GroundDrawer.TROOPS -> Roster(shown, chosen, aim == GroundAim.ATTACK, ::touch, ::toggle)
                            GroundDrawer.ORDERS -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Eyebrow("FORMATION BEIM BEWEGEN", Republic.Subtle)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SquadFormation.entries.forEach { f -> PremiumFilterChip(f.label, f == formation, { formation = f }, Modifier.testTag("formation_${f.name}")) } }
                                Eyebrow("SCHNELLE AUSWAHL", Republic.Subtle)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    own.filter { it.active && it.commanded }.groupBy { it.type }.forEach { (type, list) ->
                                        PremiumFilterChip("${GroundUnitCatalog.specs.getValue(type).name} · ${list.size}", list.all { it.id in chosen }, { selected = list.map { it.id } }, Modifier.testTag("pick_${type.value}")) } }
                                Caption(session.goal.brief + " Wer stillsteht und Deckung hat, wird schlechter getroffen. Wer in Bewegung ist, schießt ungenauer und wird früher gesehen.")
                                if (session.playerAttacks) Caption(if (session.squads.none { it.reserve && it.attacker }) "Alle Trupps sind am Boden." else "${session.squads.count { it.reserve && it.attacker }} Trupps warten an Bord." + wave?.takeIf { it.isNotEmpty() }?.let { " $it" }.orEmpty())
                                BattleKey("Gefecht an die Offiziere übergeben", "ground_delegate", enabled = !session.finished, modifier = Modifier.fillMaxWidth()) { model.playBattle(0); confirm = "delegate" }
                            }
                            GroundDrawer.LAYERS -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp)) {
                                PremiumSwitchRow("Reichweite und Sicht", "Gelb: Feuerreichweite der Auswahl. Hell: wie weit sie sieht.", ranges, { ranges = it }, Modifier.testTag("ground_layer_ranges"))
                                PremiumSwitchRow("Deckung", "Je heller das Feld, desto mehr Schutz.", terrain, { terrain = it }, Modifier.testTag("ground_layer_cover"))
                                Eyebrow("EFFEKTE", Republic.Subtle)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    BattleQuality.entries.forEach { level -> PremiumFilterChip(level.label, model.battleQuality == level, { model.chooseQuality(level) }, Modifier.testTag("ground_quality_${level.name}")) } }
                                Caption(if (guard.steps == 0) model.battleQuality.note else "Für dieses Gefecht auf „${guard.level(model.battleQuality).label}“ vereinfacht, weil das Bild stockte.")
                                PremiumSwitchRow("Messwerte", "Bilder je Sekunde, Bildzeiten und Speicher, während das Gefecht läuft.", meter, { meter = it; if (!it) view.stopMeter() }, Modifier.testTag("ground_layer_meter"))
                            }
                            GroundDrawer.NONE -> Unit
                        }
                    }
                }
            }
            Surface(Modifier.onSizeChanged { console = it.height }, color = Republic.Oled.copy(alpha = 0.92f), border = BorderStroke(0.75.dp, Republic.Hairline)) {
                Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = 10.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (over) Outcome(session, model) { model.concludeGround(session.operationId) { concluded(session.operationId) } }
                    else {
                        SquadStrip(shown, chosen, { touch(it) }, { toggle(it) }) {
                            BattleKey(if (chosen.isEmpty()) "Alle" else "Keine", if (chosen.isEmpty()) "ground_all" else "ground_none", modifier = Modifier.width(64.dp).height(52.dp), enabled = !session.finished) {
                                if (chosen.isEmpty()) selected = session.squads.filter { it.commanded && it.active }.map { it.id } else { selected = emptyList(); aim = GroundAim.NONE } } }
                        Box(Modifier.heightIn(min = 34.dp)) { Selection(shown, shown.squads.filter { it.id in chosen }, if (aim == GroundAim.NONE) null else aim.hint) }
                        val ready = chosen.isNotEmpty() && !session.finished
                        val large = density.fontScale > 1.25f
                        Row(Modifier.fillMaxWidth().then(if (large) Modifier.horizontalScroll(rememberScrollState()) else Modifier), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            fun each(share: Float) = if (large) Modifier.widthIn(min = 96.dp) else Modifier.weight(share)
                            Command("Bewegen", Glyphs.AltRoute, "ground_move", aim == GroundAim.MOVE, ready, modifier = each(1.2f)) { aim = if (aim == GroundAim.MOVE) GroundAim.NONE else GroundAim.MOVE }
                            Command("Angriff", Glyphs.Crosshair, "ground_attack", aim == GroundAim.ATTACK, ready, modifier = each(1.1f)) { aim = if (aim == GroundAim.ATTACK) GroundAim.NONE else GroundAim.ATTACK }
                            Command("Halten", Glyphs.Shield, "ground_hold", false, ready, modifier = each(1f)) { order(SquadOrder.HOLD) }
                            Command("Rückzug", Glyphs.Orbit, "ground_retreat", false, ready, Republic.Amber, each(1.15f)) { confirm = "retreat" }
                            Command("Mehr", Glyphs.MoreHoriz, "ground_orders", drawer == GroundDrawer.ORDERS, !session.finished, modifier = each(0.9f)) { drawer = if (drawer == GroundDrawer.ORDERS) GroundDrawer.NONE else GroundDrawer.ORDERS }
                        }
                    }
                }
            }
        }
        confirm?.let { kind ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                title = { Text(if (kind == "retreat") "Rückzug anordnen?" else "Gefecht übergeben?") },
                text = { Text(when {
                    kind != "retreat" -> "Die Offiziere vor Ort führen dieses Gefecht sofort zu Ende, mit denselben Regeln. Du kannst danach keine Befehle mehr geben."
                    session.goal == GroundGoal.EVACUATE && session.playerAttacks -> "Hinter euch ist kein Weg mehr frei. ${chosen.size} Trupps gehen zum Ausgangspunkt zurück und halten dort."
                    session.playerAttacks && session.lift == 0 -> "Der Orbit ist gesperrt. Die Trupps sammeln sich an der Landezone, niemand holt sie ab."
                    else -> "${chosen.size} ${if (chosen.size == 1) "Trupp löst sich" else "Trupps lösen sich"} vom Gegner. Wer ankommt, ist in Sicherheit und kehrt nicht in dieses Gefecht zurück. Sind alle zurück, ist der Angriff beendet."
                }) },
                confirmButton = { TextButton({ if (kind == "retreat") order(SquadOrder.RETREAT) else { drawer = GroundDrawer.NONE; model.delegateGround() }; confirm = null }, Modifier.testTag("ground_confirm")) { Text("Anordnen") } },
                dismissButton = { TextButton({ confirm = null }) { Text("Abbrechen") } },
            )
        }
        model.notice?.let { text ->
            LaunchedEffect(text) { kotlinx.coroutines.delay(2_600); model.dismissNotice() }
            Box(Modifier.align(Alignment.TopCenter).padding(top = with(density) { header.toDp() } + 8.dp, start = 16.dp, end = 16.dp)) {
                Surface(shape = Republic.SmallCorner, color = Republic.Base.copy(alpha = 0.9f)) { Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Republic.Amber, style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

/** The own squads with their strength and their nerves, always in sight. Those still on board stand at the end. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SquadStrip(s: GroundSession, chosen: Set<String>, touch: (GroundSquad) -> Unit, hold: (GroundSquad) -> Unit, lead: @Composable () -> Unit) {
    val own = s.squads.filter { it.attacker == s.playerAttacks && it.commanded }.sortedBy { it.reserve }
    // Several squads of one kind are told apart by their number.
    val labels = remember(s.operationId, own.size) { own.groupBy { it.type }.values.flatMap { same -> same.sortedBy { it.id }.mapIndexed { i, q -> q.id to if (same.size == 1) short(q) else "${i + 1} · ${short(q)}" } }.toMap() }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("squad_strip"), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        lead()
        own.forEach { q -> val on = q.id in chosen
            Column(Modifier.width(96.dp).height(52.dp).clip(Republic.SmallCorner).background(if (on) Republic.BlueDim else Republic.Raised.copy(alpha = if (q.active) 0.9f else 0.35f))
                .combinedClickable(enabled = q.active, onLongClickLabel = "Zur Gruppe hinzufügen", onLongClick = { hold(q) }) { touch(q) }.semantics { selected = on }.testTag("strip_${q.id}").padding(horizontal = Os.s, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
                Text(labels[q.id] ?: short(q), style = MaterialTheme.typography.labelMedium, color = if (q.active) Republic.Paper else Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (q.active) BattleBar(q.percent, if (q.percent > 60) Republic.Mint else if (q.percent > 30) Republic.Amber else Republic.Red)
                Text(when { q.destroyed -> "ausgefallen"; q.gone -> "in Sicherheit"; q.reserve -> "an Bord"; q.shaken -> "weicht zurück"; else -> "Moral ${mood(q.morale)}" }, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified), color = if (q.destroyed) Republic.Red else if (q.shaken) Republic.Amber else Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } }
    }
}

private fun clock(session: GroundSession): String { val seconds = session.tick / GroundSession.TICKS_PER_SECOND; return "%d:%02d".format(seconds / 60, seconds % 60) }

/** What still has to happen, in one line. */
internal fun progress(session: GroundSession): String {
    fun seconds(ticks: Int) = ticks / GroundSession.TICKS_PER_SECOND
    val attack = session.playerAttacks
    val taken = session.points.count { it.kind != GroundPointKind.ZONE && it.attackers }
    return when (session.goal) {
        GroundGoal.SEIZE, GroundGoal.LIBERATE -> (if (attack) "$taken von 3 Stellungen genommen, 2 nötig" else "${session.points.count { it.defenders }} von 3 Stellungen gehalten, 2 nötig") +
            if (session.held > 0) " · Sicherung ${seconds(session.held)}/${seconds(GroundSession.HOLD_SEIZE)} s" else ""
        GroundGoal.SUPPORT -> (if (attack) "Relais besetzen" else "Relais schützen") + " · ${seconds(session.held)}/${seconds(GroundSession.HOLD_RELAY)} s"
        GroundGoal.RESCUE -> if (session.freed) (if (attack) "Begleittrupp zur Landezone bringen" else "Begleittrupp aufhalten") else if (attack) "Lager erreichen und einnehmen" else "Lager halten"
        GroundGoal.EVACUATE -> session.squads.filter { it.attacker }.let { all -> "${all.count { it.gone }} von ${all.size} Trupps abgeholt" + if (attack) " · Platz in den Transportern: ${if (session.berths > 0) "ja" else "nächster Flug"}" else "" }
    }
}

/** Fits a narrow key: "Klone II", "B1", "ARC-Trooper". */
private fun short(squad: GroundSquad) = name(squad).replace("Klonsoldaten Phase", "Klone").replace(Regex("(?:-(?:Super|K)ampfdroiden|-Superkampfdroiden| (?:Kampfl|L)äufer| Kampfpanzer)$"), "")
private fun name(squad: GroundSquad) = GroundUnitCatalog.specs.getValue(squad.type).name
private fun mood(morale: Int) = when { morale >= 700 -> "gut"; morale >= 450 -> "fest"; morale >= 250 -> "angespannt"; else -> "gebrochen" }

@Composable
private fun Selection(session: GroundSession, chosen: List<GroundSquad>, hint: String?) {
    val only = chosen.singleOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(hint ?: when {
            chosen.isEmpty() -> GroundAim.NONE.hint
            only != null -> "${name(only)} ${only.id.substringAfterLast('/').toInt() + 1}" + only.target?.let { session.squadsById[it] }?.let { " → ${name(it)}" }.orEmpty()
            else -> "${chosen.size} Trupps ausgewählt"
        }, style = MaterialTheme.typography.titleSmall, color = if (hint != null) Republic.Amber else Republic.Paper, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(when {
            chosen.isEmpty() -> session.log.lastOrNull().orEmpty()
            only != null -> {
                val place = session.terrain(only.x / GroundSession.FIELD, only.y / GroundSession.FIELD)
                "Stärke ${only.percent} · Moral ${mood(only.morale)} · Munition ${100 * only.rounds / only.roundsMax.coerceAtLeast(1)}" + (if (only.shieldMax > 0) " · Schild ${100 * only.shield / only.shieldMax}" else "") + if (only.shaken) " · weicht" else if (place.cover > 0) " · ${place.label}" else ""
            }
            else -> "Stärke ${chosen.map { it.percent }.average().toInt()} · Moral ${mood(chosen.map { it.morale }.average().toInt())} · Munition ${chosen.map { 100 * it.rounds / it.roundsMax.coerceAtLeast(1) }.average().toInt()}"
        }, style = MaterialTheme.typography.labelMedium, color = Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Roster(session: GroundSession, chosen: Set<String>, aiming: Boolean, touch: (GroundSquad) -> Unit, toggle: (GroundSquad) -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val own = session.squads.filter { it.attacker == session.playerAttacks }
    // Only what can be seen. The list must not know more than the map.
    val enemy = session.squads.filter { it.attacker != session.playerAttacks && it.active && it.id in session.visible }
    for ((title, list, tint) in listOf(Triple("EIGENE · ${own.count { it.active }}", own, Republic.Blue), Triple("IN SICHT · ${enemy.size}", enemy, Republic.Red))) {
        val mine = list === own
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Eyebrow(title, tint) }
            items(list, key = { it.id }) { squad ->
                val marked = squad.id in chosen
                Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Republic.SmallCorner).background(if (marked) tint.copy(alpha = 0.22f) else Republic.Raised.copy(alpha = if (squad.active) 0.9f else 0.4f))
                    .combinedClickable(enabled = squad.active && if (mine) squad.commanded else aiming, onLongClickLabel = "Zur Gruppe hinzufügen", onLongClick = { toggle(squad) }, onClick = { touch(squad) })
                    .semantics { selected = marked }.testTag("squad_${squad.id}").padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(name(squad), style = MaterialTheme.typography.labelLarge, color = if (squad.active) Republic.Paper else Republic.Subtle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(when { squad.destroyed -> "Ausgefallen"; squad.gone -> "In Sicherheit"; squad.reserve -> "Wartet an Bord"; squad.shaken -> "Weicht zurück"; else -> "Stärke ${squad.percent} · Moral ${mood(squad.morale)}" },
                        style = MaterialTheme.typography.labelSmall, color = if (squad.destroyed) Republic.Red else if (squad.shaken) Republic.Amber else Republic.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (squad.active) BattleBar(squad.percent, if (squad.percent > 60) Republic.Mint else if (squad.percent > 30) Republic.Amber else Republic.Red)
                }
            }
        }
    }
}

@Composable
private fun Outcome(session: GroundSession, model: CampaignViewModel, conclude: () -> Unit) {
    val result = session.outcome ?: return
    val title = when (result.grade) {
        GroundGrade.PARTIAL -> "Teilerfolg"
        GroundGrade.SUCCESS -> if (session.playerAttacks) "Ziel erreicht" else "Stellung verloren"
        GroundGrade.FAILED -> if (session.playerAttacks) "Angriff gescheitert" else "Stellung gehalten"
    }
    Column(Modifier.fillMaxWidth().testTag("ground_outcome"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
        Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(result.cause, style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
            for ((label, side, tint) in listOf(Triple("EIGENE SEITE", session.playerAttacks, Republic.Blue), Triple("GEGNER", !session.playerAttacks, Republic.Red))) {
                Eyebrow(label, tint)
                session.squads.filter { it.attacker == side }.groupBy { it.type }.forEach { (type, list) ->
                    val left = list.filter { !it.destroyed }
                    Text("${GroundUnitCatalog.specs.getValue(type).name} · ${left.size} von ${list.size} Trupps" + if (left.isEmpty()) "" else ", Stärke ${left.map { it.percent }.average().toInt()} %",
                        style = MaterialTheme.typography.bodyMedium, color = if (left.isEmpty()) Republic.Red else Republic.Muted)
                }
            }
            Caption("${GroundBattle.hours(session)} Stunden Einsatzzeit. Mit dem Bericht werden Verluste, Verwundete und Vermisste in die Bestände übernommen.")
        }
        PrimaryAction("Bericht übernehmen", conclude, Modifier.fillMaxWidth().testTag("ground_conclude"), Glyphs.Check, !model.busy)
    }
}

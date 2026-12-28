package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** What a battle is about, said once before it begins. Every line comes from the campaign, there is no scene to sit through. */
internal data class Briefing(val aim: String, val own: String, val foe: String, val odds: String, val risks: List<String>, val task: String? = null)

internal fun briefing(w: WorldState, session: TacticalSession): Briefing? {
    val battle = w.battles.find { it.id == session.battleId } ?: return null
    val mine = if (session.playerAttacks) battle.attackerFleetIds else battle.defenderFleetIds
    val theirs = if (session.playerAttacks) battle.defenderFleetIds else battle.attackerFleetIds
    val place = w.system(session.systemId); val side = w.player.factionId
    val operation = w.jointOperations.firstOrNull { it.open && it.target == place.id && it.factionId == side }
    val duty = w.service.active?.takeIf { !it.phase.terminal && it.system == place.id }
    val aim = when (session.task?.kind) {
        BattleTaskKind.CONVOY -> "Den Konvoi für ${w.system(session.task!!.toId).name} durchbringen."
        BattleTaskKind.HOLD -> "Über ${place.name} aushalten, bis das Depot geräumt ist."
        BattleTaskKind.INTERCEPT -> "Den Nachschub von ${place.name} aufbringen."
        null -> null
    } ?: when {
        session.battleId.value == "battle.drill" -> "Eine Übung. Gewonnen hat, wer am Ende mehr Rumpf behält. In der Kampagne geht dabei nichts verloren."
        operation != null -> "${operation.name}: den Orbit von ${place.name} freikämpfen."
        duty != null -> "${duty.title}. Die feindlichen Schiffe müssen den Orbit verlassen."
        place.controllerId == side && place.id in w.blockades -> "Die Sperre über ${place.name} brechen."
        place.controllerId == side -> "${place.name} halten. Der Gegner darf den Orbit nicht bekommen."
        else -> "Den Orbit von ${place.name} gewinnen. Der Boden wird davon getrennt entschieden."
    }
    fun count(attacker: Boolean): String {
        val units = session.units.filter { it.attacker == attacker }; val ships = units.filter { it.warship }
        val classes = ships.groupBy { className(it.classId) }.entries.sortedByDescending { e -> UnitWeight.of(e.value.first().classId) }.take(3).joinToString { (name, list) -> if (list.size == 1) name else "${list.size} $name" }
        val craft = units.filter { it.squadron }.sumOf { TacticalEngine.crafts(it) }
        return "${ships.size} ${if (ships.size == 1) "Schiff" else "Schiffe"}: $classes" + if (craft > 0) " · $craft Jäger" else ""
    }
    val forecast = CombatEngine.forecast(w, mine, theirs, place.id)
    val weak = session.units.filter { it.commanded && !it.squadron }
    val risks = buildList {
        weak.filter { it.hullPct < 70 }.let { l -> if (l.isNotEmpty()) add("Schon beschädigt: ${l.joinToString { it.name }}.") }
        mine.flatMap { w.warships(it) }.filter { it.stock < 50 }.let { l -> if (l.isNotEmpty()) add("Wenig Vorräte: ${l.joinToString { it.name }}.") }
        weak.filter { !it.canJump }.let { l -> if (l.isNotEmpty()) add("Kann nicht springen: ${l.joinToString { it.name }}.") }
        mine.flatMap { w.tenders(it) }.let { l -> if (l.isNotEmpty()) add("${l.joinToString { it.name }} ${if (l.size == 1) "wartet" else "warten"} hinter der Linie.") }
        if (w.player.aboard in mine) add("Du bist selbst an Bord.")
    }
    val orbit = if (session.task == null) "" else if (place.controllerId == side) " Getrennt davon zählt, wer den Orbit behält." else " Getrennt davon zählt, wer den Orbit gewinnt."
    return Briefing(aim, count(session.playerAttacks), count(!session.playerAttacks), "${forecast.minWinPct}–${forecast.maxWinPct} %", risks, session.task?.let { "${it.kind.brief} Ladung: ${it.cargo.alloy} Legierung, ${it.cargo.fuel} Treibstoff.$orbit" })
}

private object UnitWeight { fun of(id: EntityId) = WeaponCatalog.of(id).length }

internal fun taskScene(kind: BattleTaskKind): String = when (kind) {
    BattleTaskKind.HOLD -> "scene.depot"
    BattleTaskKind.CONVOY, BattleTaskKind.INTERCEPT -> "scene.convoy"
}

/** The part of the picture that shows what the task is about: the freighters fly in its upper half, the depot lies on its lower edge. */
internal fun taskAim(kind: BattleTaskKind) = if (kind == BattleTaskKind.HOLD) androidx.compose.ui.BiasAlignment(0f, 0.35f) else androidx.compose.ui.BiasAlignment(0f, -0.45f)

@Composable
internal fun BriefingCard(world: WorldState, session: TacticalSession, modifier: Modifier, begin: () -> Unit, close: () -> Unit) {
    val text = remember(session.battleId) { briefing(world, session) } ?: return
    Column(modifier.widthIn(max = 380.dp).plate(Republic.Base.copy(alpha = 0.94f), edge = Republic.Metal.copy(alpha = 0.5f)).padding(horizontal = Os.l, vertical = Os.m).testTag("battle_briefing"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Os.s)) {
            Overline("Lage über ${world.system(session.systemId).name}")
            Text(text.aim, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal), color = Os.text)
            session.task?.let { t -> Column(Modifier.testTag("briefing_task"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
                ordered(taskScene(t.kind), null)?.let { Artwork(it, Modifier.fillMaxWidth().height(96.dp).testTag("briefing_task_art"), alignment = taskAim(t.kind)) }
                Text(t.kind.label, style = MaterialTheme.typography.titleSmall, color = Republic.Metal)
                Text(text.task.orEmpty(), style = Os.body, color = Os.text)
            } }
            FactLine("Eigene Seite", text.own); FactLine("Gegner", text.foe); FactLine("Aussicht laut Stab", text.odds)
            text.risks.forEach { Text(it, style = Os.body, color = Os.warning) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Os.s), verticalAlignment = Alignment.CenterVertically) {
            PremiumTertiaryButton("Erst ansehen", close, Modifier.testTag("briefing_close"))
            PremiumPrimaryButton("Gefecht beginnen", begin, Modifier.weight(1f).testTag("briefing_begin"))
        }
    }
}

/** True for the freighters of a task. They use the numbers of a small hull and are drawn as what they are. */
internal fun hasFreighterLook(unit: TacticalUnit) = ascendancy.app.battle.SpriteCatalog.asset(ascendancy.app.battle.SpriteCatalog.visualClass(unit)) == AssetId("ship.freighter")

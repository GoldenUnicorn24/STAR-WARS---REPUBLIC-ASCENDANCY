package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.battle.rememberTacticalSprites
import ascendancy.app.battle.sprite
import ascendancy.designsystem.*
import ascendancy.model.*

/** Reach in words. The number is a value of this game, not a distance from any source. */
private fun reachWord(range: Int) = when { range >= 7_000 -> "sehr weit"; range >= 5_000 -> "weit"; range >= 2_600 -> "mittel"; else -> "nah" }

private fun targets(type: WeaponType) = when {
    type.versusCraft == 0 -> "nur Schiffe"
    type.versusCraft < 8 -> "Schiffe"
    type.antiShip -> "Schiffe, Staffeln"
    else -> "Staffeln, Torpedos"
}

private fun sector(b: Battery) = when {
    b.width >= 360 -> "rundum"
    b.arc == 0 -> "Bug"
    kotlin.math.abs(b.arc) == 180 -> "Heck"
    b.arc < 0 -> "Backbord"
    else -> "Steuerbord"
} + if (b.width < 360) ", ${b.width}°" else ""

/** The same profile the battle uses. Nothing is listed here that does not fire there. */
@Composable
internal fun ShipArmament(world: WorldState, ship: Ship) {
    val profile = WeaponCatalog.of(ship.hullId)
    var picked by rememberSaveable(ship.id.value) { mutableStateOf<String?>(null) }
    KeyFigures(listOf(
        Triple("Waffenzustand", "${ship.systems.weapons} %", Os.condition(ship.systems.weapons)),
        Triple("Reichweite", number(profile.mainRange.toLong()), Os.text),
        Triple("Munition", if (profile.batteries.any { it.ammo > 0 }) "${ship.systems.supply} %" else "–", if (profile.batteries.any { it.ammo > 0 }) Os.condition(ship.systems.supply) else Os.quiet),
    ))
    Caption("${profile.role.label} · ${profile.variant}. Tippe auf eine Batterie, um ihren Feuersektor zu sehen.")
    Blueprint(profile, picked?.let(profile.byId::get))
    Column {
        profile.batteries.forEach { battery ->
            val load = battery.ammo * ship.systems.supply / 100
            OsRow(
                battery.name,
                "${battery.type.label} · ${sector(battery)}\n" +
                    "${battery.mounts.size} × ${battery.barrels} Schuss alle ${"%.1f".format(java.util.Locale.GERMANY, (battery.reload + Battery.STAGGER * (battery.mounts.size - 1)) / 10f)} s · gegen ${targets(battery.type)}",
                Modifier.testTag("battery_${battery.id}"),
                value = reachWord(battery.range), state = if (battery.ammo > 0) "$load von ${battery.ammo} Schuss" else number(battery.range.toLong()),
                tint = if (battery.ammo > 0 && load * 2 < battery.ammo) Os.warning else Os.quiet, chosen = battery.id == picked,
            ) { picked = if (picked == battery.id) null else battery.id }
        }
    }
    Disclosure("Was bedeuten diese Werte?", "Vorbild und Spielwert sind getrennt", "armament_note") {
        Caption("Jede Batterie steht für mehrere Geschütze des Vorbilds: hier ${profile.batteries.filter { it.type.antiShip }.sumOf { it.represents }} gegen Schiffe und ${profile.batteries.filter { !it.type.antiShip }.sumOf { it.represents }} zur Nahabwehr. " +
            "Anzahl und Art stammen aus den im Waffenkatalog genannten Quellen. Reichweite, Feuertakt und Schaden sind Werte dieses Spiels.")
        Caption("Die Wirkung im Gefecht hängt vom Waffenzustand, der Besatzung und der Führung ab. Torpedos kommen aus dem Vorrat des Schiffs.")
    }
    Comparison(world, profile)
}

/** The reviewed top view with every muzzle. The positions are those the battle fires from. */
@Composable
private fun Blueprint(profile: WarshipProfile, chosen: Battery?) {
    val sprites = rememberTacticalSprites(remember(profile.classId) { setOf(profile.classId) })
    val picture = sprites[profile.classId]
    Canvas(Modifier.fillMaxWidth().height(230.dp).semantics { contentDescription = "Draufsicht ${className(profile.classId)}, Bug oben. " + (chosen?.let { "${it.name}, ${sector(it)}" } ?: "${profile.batteries.size} Batterien") }) {
        val length = size.height * 0.82f
        val center = Offset(size.width / 2, size.height / 2)
        clipRect {
            if (chosen != null) {
                val radius = length * 0.62f
                drawArc(Os.action.copy(alpha = 0.16f), chosen.arc - chosen.width / 2f - 90f, chosen.width.toFloat().coerceAtMost(360f), true, center - Offset(radius, radius), Size(radius * 2, radius * 2))
            }
            if (picture != null) sprite(picture, center, 0f, length)
            for (battery in profile.batteries) for (mount in battery.mounts) {
                val at = center + Offset(mount.across * length / 200, -mount.along * length / 200)
                val on = chosen == null || chosen.id == battery.id
                val tint = if (battery.type.ion) Color(0xFFB7B0FF) else if (battery.type.antiShip) Os.warning else Os.good
                drawCircle(Os.ground.copy(alpha = if (on) 0.9f else 0.3f), 4.4.dp.toPx(), at)
                if (battery.type.guided) drawRect(tint.copy(alpha = if (on) 1f else 0.25f), at - Offset(2.4.dp.toPx(), 2.4.dp.toPx()), Size(4.8.dp.toPx(), 4.8.dp.toPx()))
                else drawCircle(tint.copy(alpha = if (on) 1f else 0.25f), 2.8.dp.toPx(), at, style = if (battery.type.antiShip) androidx.compose.ui.graphics.drawscope.Fill else Stroke(1.4.dp.toPx()))
            }
        }
    }
    Text("Gelb gefüllt: gegen Schiffe · Viereck: Torpedos · Grüner Ring: Nahabwehr · Violett: Ionen", style = Os.note, color = Os.faint)
}

/** Two classes next to each other, read from the same catalogs. */
@Composable
private fun Comparison(world: WorldState, mine: WarshipProfile) = Disclosure("Mit anderer Klasse vergleichen", null, "armament_compare") {
    val others = NavalCatalog.profiles.keys.filter { it != mine.classId }
    var key by rememberSaveable(mine.classId.value) { mutableStateOf(others.first().value) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        others.forEach { PremiumFilterChip(className(it), it.value == key, { key = it.value }, Modifier.testTag("compare_${it.value}")) }
    }
    val other = WeaponCatalog.of(EntityId(key))
    val a = NavalCatalog.profiles.getValue(mine.classId)
    val b = NavalCatalog.profiles.getValue(other.classId)
    fun output(p: WarshipProfile) = p.output(p.bestBearing) / 10
    fun flak(p: WarshipProfile) = p.batteries.filter { !it.type.antiShip }.sumOf { it.damage * it.rate() } / 10
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.weight(1.2f))
        Text(className(mine.classId), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Os.action)
        Text(className(other.classId), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Os.text)
    }
    for ((label, x, y) in listOf(
        Triple("Kampfkraft", a.strength, b.strength), Triple("Feuerkraft je 10 s", output(mine), output(other)), Triple("Nahabwehr je 10 s", flak(mine), flak(other)),
        Triple("Reichweite", mine.mainRange, other.mainRange), Triple("Schilde", a.shields, b.shields), Triple("Tempo", mine.speed, other.speed), Triple("Wendigkeit", mine.turn, other.turn),
        Triple("Hangarplätze", a.hangar, b.hangar), Triple("Besatzung", a.crew, b.crew), Triple("Baukosten", world.hull(mine.classId).cost.credits.toInt(), world.hull(other.classId).cost.credits.toInt()))) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("compare_row")) {
            Text(label, Modifier.weight(1.2f), style = Os.body, color = Os.quiet)
            Text(number(x.toLong()), Modifier.weight(1f), style = Os.body, color = Os.text)
            Text(number(y.toLong()), Modifier.weight(1f), style = Os.body, color = Os.text)
        }
    }
    Text("${mine.role.label} gegen ${other.role.label}. Höher ist nicht immer besser: Träger wirken über ihre Staffeln.", style = Os.note, color = Os.quiet)
}

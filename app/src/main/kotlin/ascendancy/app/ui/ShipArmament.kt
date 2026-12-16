package ascendancy.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.battle.rememberTacticalSprites
import ascendancy.app.battle.sprite
import ascendancy.designsystem.*
import ascendancy.model.*
import java.util.Locale

/** Reach in words. The number is a value of this game, not a distance from any source. */
private fun reachWord(range: Int) = when {
    range >= 7_000 -> "sehr weit"
    range >= 5_000 -> "weit"
    range >= 2_600 -> "mittel"
    else -> "nah"
}

/** The same Hardpoint profile the tactical battle simulates. Nothing is listed here that does not fire there. */
@Composable
internal fun ShipArmament(world: WorldState, ship: Ship) {
    val profile = WeaponCatalog.of(ship.hullId)
    var picked by rememberSaveable(ship.id.value) { mutableStateOf<String?>(null) }
    var filter by rememberSaveable(ship.id.value) { mutableStateOf<String?>(null) }
    val selectedCategory = filter?.let { id -> HardpointCategory.entries.firstOrNull { it.id == id } }
    val activeHardpoint = picked?.let(profile.byId::get)
    val categoriesPresent = remember(profile.classId) {
        HardpointCategory.entries.mapNotNull { cat ->
            val count = profile.hardpoints.count { it.category == cat }
            if (count > 0) cat to count else null
        }
    }

    if (ship.tender) Caption("Versorgungsschiff. Die Pelta bleibt im Spiel hinter der Linie und nimmt an keinem Raumgefecht teil. Die Bewaffnung ist nur zur Einordnung der Klasse aufgeführt.", color = Os.action)
    KeyFigures(listOf(
        Triple("Waffenzustand", "${ship.systems.weapons} %", Os.condition(ship.systems.weapons)),
        Triple("Hardpoints", "${profile.hardpoints.size}", Os.text),
        Triple("Reichweite", number(profile.mainRange.toLong()), Os.text),
        Triple(
            "Munition",
            if (profile.hardpoints.any { it.ammo > 0 }) "${ship.systems.ammo} %" else "Energie",
            if (profile.hardpoints.any { it.ammo > 0 }) Os.condition(ship.systems.ammo) else Os.quiet,
        ),
    ))
    Caption("${profile.role.label} · ${profile.variant}. Tippe direkt auf einen Hardpoint am Rumpf oder in der Liste, um Feuersektor und Reichweite zu prüfen.")

    Blueprint(
        profile = profile,
        chosen = activeHardpoint,
        categoryFilter = selectedCategory,
        onPick = { hp -> picked = if (picked == hp?.id) null else hp?.id },
    )

    // Compact category legend with true canvas glyphs matching the blueprint
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        categoriesPresent.forEach { (cat, count) -> HardpointLegendChip(cat, count) }
    }

    if (activeHardpoint != null) {
        HardpointInspectorCard(
            hardpoint = activeHardpoint,
            supplyPct = ship.systems.ammo,
            onClose = { picked = null },
        )
    }

    // Category filter bar when multiple categories exist
    if (categoriesPresent.size > 1) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PremiumFilterChip("Alle (${profile.hardpoints.size})", selectedCategory == null, { filter = null }, Modifier.testTag("hp_filter_all"))
            categoriesPresent.forEach { (cat, count) ->
                PremiumFilterChip(
                    "${cat.short} ($count)",
                    selectedCategory == cat,
                    { filter = if (selectedCategory == cat) null else cat.id },
                    Modifier.testTag("hp_filter_${cat.id}"),
                )
            }
        }
    }

    val visibleHardpoints = if (selectedCategory == null) profile.hardpoints else profile.hardpoints.filter { it.category == selectedCategory }
    Column {
        visibleHardpoints.forEach { hp ->
            val load = hp.ammo * ship.systems.ammo / 100
            val cadence = "%.1f".format(Locale.GERMANY, hp.cooldown / 10f)
            val placement = if (hp.sectorLabel().startsWith(hp.mountPosition.label)) hp.sectorLabel() else "${hp.mountPosition.label} · ${hp.sectorLabel()}"
            OsRow(
                hp.name,
                "${hp.weaponType.label} · $placement\n" +
                    "${hp.barrels} Schuss alle $cadence s · Ziel: ${hp.targetTypes.label}",
                Modifier.testTag("battery_${hp.id}"),
                value = reachWord(hp.range),
                state = if (hp.ammo > 0) "$load / ${hp.ammo} Schuss" else number(hp.range.toLong()),
                tint = if (hp.ammo > 0 && load * 2 < hp.ammo) Os.warning else hardpointColor(hp.category),
                chosen = hp.id == picked,
            ) { picked = if (picked == hp.id) null else hp.id }
        }
    }

    Disclosure("Was bedeuten diese Werte?", "Vorbild, Hardpoints und Spielwerte", "armament_note") {
        Caption(
            "Jeder Hardpoint ist ein fest verbauter Geschützstand auf dem Rumpf und steht für reale Waffen des Vorbilds: " +
                "hier ${profile.hardpoints.filter { it.isAntiShip }.sumOf { it.represents }} gegen Schiffe und " +
                "${profile.hardpoints.filter { !it.isAntiShip }.sumOf { it.represents }} zur Nahabwehr.",
        )
        Caption("Im 2D-Gefecht werden Reichweite, Feuersektor, Zieltyp, Nachladezeit und Munition pro Hardpoint ausgewertet. Torpedos stammen aus dem Vorrat des Schiffs.")
    }
    Comparison(world, profile)
}

/**
 * Interactive 2D top-down ship blueprint with silhouette-aligned hardpoints.
 * Tapping any hardpoint directly on the hull renders its true firing sector arc and proportional range ring.
 */
@Composable
internal fun Blueprint(
    profile: WarshipProfile,
    chosen: Hardpoint?,
    categoryFilter: HardpointCategory? = null,
    onPick: (Hardpoint?) -> Unit = {},
) {
    val sprites = rememberTacticalSprites(remember(profile.classId) { setOf(profile.classId) })
    val picture = sprites[profile.classId]
    val aspect = picture?.aspect ?: profile.aspect
    val currentProfile by rememberUpdatedState(profile)
    val currentAspect by rememberUpdatedState(aspect)
    val currentFilter by rememberUpdatedState(categoryFilter)
    val pickCallback by rememberUpdatedState(onPick)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(268.dp)
            .clip(Republic.Corner)
            .background(Republic.Oled)
            .testTag("ship_blueprint")
            .semantics {
                contentDescription = "Draufsicht ${className(profile.classId)}, Bug oben. " +
                    (chosen?.let { "${it.name}, ${it.sectorLabel()}, Reichweite ${it.range}" } ?: "${profile.hardpoints.size} Hardpoints")
            }
            .pointerInput(profile.classId) {
                detectTapGestures { touch ->
                    val length = size.height * 0.80f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val candidates = currentFilter?.let { cat -> currentProfile.hardpoints.filter { it.category == cat } } ?: currentProfile.hardpoints
                    val hit = hitTestHardpoint(touch, center, 0f, length, currentAspect, candidates, 24.dp.toPx())
                    pickCallback(hit)
                }
            },
    ) {
        val px = 1.dp.toPx()
        val length = size.height * 0.80f
        val center = Offset(size.width / 2f, size.height / 2f)

        clipRect {
            // Subtle tactical reference crosshairs and range grid
            val gridColor = Republic.Line.copy(alpha = 0.22f)
            drawLine(gridColor, Offset(center.x, 0f), Offset(center.x, size.height), 0.75f * px)
            drawLine(gridColor, Offset(0f, center.y), Offset(size.width, center.y), 0.75f * px)
            drawCircle(gridColor, length * 0.32f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(0.75f * px))
            drawCircle(gridColor, length * 0.56f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(0.75f * px))

            // Draw ship sprite first so hardpoints and firing sector read cleanly above hull plating
            if (picture != null) sprite(picture, center, 0f, length)

            // Firing sector arc & proportional range indicator originating from the selected hardpoint
            if (chosen != null) {
                val origin = hardpointOffset(center, 0f, length, aspect, chosen)
                val maxRange = profile.hardpoints.maxOfOrNull { it.range }?.coerceAtLeast(2_000) ?: 8_500
                val ratio = (chosen.range.toFloat() / maxRange).coerceIn(0.32f, 1f)
                val radius = minOf(size.width, size.height) * 0.48f * ratio
                drawHardpointSector(origin, 0f, radius, chosen, px)
            }

            // Draw all hardpoints; selected hardpoint drawn last so its reticle always sits on top
            val markerScale = (size.height / (248f * px)).coerceIn(0.64f, 0.96f)
            val sorted = profile.hardpoints.sortedBy { it.id == chosen?.id }
            for (hp in sorted) {
                val at = hardpointOffset(center, 0f, length, aspect, hp)
                val isSelected = chosen?.id == hp.id
                val dimmed = (chosen != null && !isSelected) || (categoryFilter != null && hp.category != categoryFilter)
                drawHardpointMarker(
                    at = at,
                    hardpoint = hp,
                    px = px,
                    scale = markerScale,
                    selected = isSelected,
                    dimmed = dimmed,
                )
            }
        }
    }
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
    fun flak(p: WarshipProfile) = p.hardpoints.filter { !it.isAntiShip }.sumOf { it.damage * it.rate() } / 10
    Row(Modifier.fillMaxWidth()) {
        Spacer(Modifier.weight(1.2f))
        Text(className(mine.classId), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Os.action)
        Text(className(other.classId), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Os.text)
    }
    for ((label, x, y) in listOf(
        Triple("Kampfkraft", a.strength, b.strength),
        Triple("Feuerkraft je 10 s", output(mine), output(other)),
        Triple("Nahabwehr je 10 s", flak(mine), flak(other)),
        Triple("Reichweite", mine.mainRange, other.mainRange),
        Triple("Schilde", a.shields, b.shields),
        Triple("Tempo", mine.speed, other.speed),
        Triple("Wendigkeit", mine.turn, other.turn),
        Triple("Hangarplätze", a.hangar, b.hangar),
        Triple("Besatzung", a.crew, b.crew),
        Triple("Baukosten", world.hull(mine.classId).cost.credits.toInt(), world.hull(other.classId).cost.credits.toInt()),
    )) {
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).testTag("compare_row")) {
            Text(label, Modifier.weight(1.2f), style = Os.body, color = Os.quiet)
            Text(number(x.toLong()), Modifier.weight(1f), style = Os.body, color = Os.text)
            Text(number(y.toLong()), Modifier.weight(1f), style = Os.body, color = Os.text)
        }
    }
    Text("${mine.role.label} gegen ${other.role.label}. Höher ist nicht immer besser: Träger wirken über ihre Staffeln.", style = Os.note, color = Os.quiet)
}

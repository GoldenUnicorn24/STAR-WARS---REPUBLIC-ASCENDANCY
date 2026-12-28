package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.currentArtCatalog
import ascendancy.designsystem.*
import ascendancy.model.*

private enum class Verdict(val label: String, val tint: Color) {
    VICTORY("Sieg", Os.good), DEFEAT("Niederlage", Os.danger), RETREAT("Rückzug", Os.warning), OPEN("Unentschieden", Os.warning), FOREIGN("Fremdes Gefecht", Os.quiet)
}

/** Result first, then what to do about it, then the details. Every figure was booked by the battle, none is estimated. */
@Composable
internal fun BattleReportFile(world: WorldState, report: BattleReport, open: (Detail) -> Unit, model: CampaignViewModel? = null) {
    val system = world.system(report.systemId)
    val mine = world.player.factionId
    val attacked = report.record?.playerAttacked ?: (report.attackerFactionId == mine)
    val fleets = if (attacked) report.attackerFleetIds else report.defenderFleetIds
    val record = report.record
    val own = record?.units.orEmpty().filter { it.attacker == attacked }
    val foes = record?.units.orEmpty().filter { it.attacker != attacked }
    val ownAfter = if (attacked) report.attackerShipsAfter else report.defenderShipsAfter
    val ownBefore = if (attacked) report.attackerShipsBefore else report.defenderShipsBefore
    val foeAfter = if (attacked) report.defenderShipsAfter else report.attackerShipsAfter
    val foeBefore = if (attacked) report.defenderShipsBefore else report.attackerShipsBefore
    val verdict = when {
        report.attackerFactionId != mine && report.defenderFactionId != mine -> Verdict.FOREIGN
        report.victorFactionId == mine -> Verdict.VICTORY
        report.victorFactionId == null -> Verdict.OPEN
        ownAfter > 0 -> Verdict.RETREAT
        else -> Verdict.DEFEAT
    }

    val art = currentArtCatalog().resolvePlanet(system.id)
    if (art != null) Stage("Gefechtsbericht · ${galacticDate(report.endHour)}", verdict.label, Modifier.bleed(top = 16.dp), "Raumschlacht über ${system.name}", height = 230.dp, tint = verdict.tint,
        media = { PlaceBackdrop(art.id, verdict.tint) }) else {
        Eyebrow("GEFECHTSBERICHT · ${galacticDate(report.endHour)}", verdict.tint)
        Text(verdict.label, style = MaterialTheme.typography.headlineLarge, color = Os.text)
        Caption("Raumschlacht über ${system.name}")
    }
    KeyFigures(listOf(
        Triple("Eigene Schiffe", "$ownBefore → $ownAfter", if (ownAfter < ownBefore) Os.warning else Os.text),
        Triple("Gegner", "$foeBefore → $foeAfter", Os.text),
        Triple("Einsatzzeit", if (report.led) "${report.durationHours} h" else duration(report.endHour - report.startHour), Os.text),
    ), Modifier.testTag("report_figures"))
    val holds = system.orbitalControllerId == mine
    // The task comes first: a battle can be lost and its task fulfilled, and the other way round.
    val task = report.task?.takeIf { verdict != Verdict.FOREIGN }
    if (task != null) Column(Modifier.testTag("report_task"), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
        Eyebrow("AUFTRAG", if (task.success) Os.good else if (task.saved > 0) Os.warning else Os.danger)
        Text(task.kind.label, style = MaterialTheme.typography.titleMedium, color = Os.text)
        Text("${task.text}.", style = MaterialTheme.typography.bodyLarge, color = Os.text)
        task.effect?.let { Text(it, style = Os.body, color = Os.quiet) }
    }
    if (verdict != Verdict.FOREIGN) Text(when {
        task != null -> when (report.victorFactionId) { mine -> "Dazu kontrolliert deine Seite den Orbit von ${system.name}."; null -> "Der Orbit von ${system.name} bleibt umkämpft."
            else -> "Den Orbit von ${system.name} hat der Gegner${if (holds) ". Inzwischen ist er wieder in eigener Hand" else ""}." }
        report.victorFactionId == mine -> "Ziel erreicht. Deine Seite kontrolliert den Orbit von ${system.name}."
        report.victorFactionId == null -> "Ziel offen. Beide Seiten halten noch Schiffe über ${system.name}."
        else -> "Ziel nicht erreicht. Der Gegner hält den Orbit von ${system.name}${if (holds) ", inzwischen ist er wieder in eigener Hand" else ""}."
    } + if (report.orbitalControlChanged) " Boden und politische Zugehörigkeit bleiben davon getrennt." else "", style = MaterialTheme.typography.bodyLarge, color = Os.text)

    if (model != null) Aftercare(world, report, model, open)
    Next(world, report, fleets, own, open)
    if (record != null && record.curve.size > 1) Column(verticalArrangement = Arrangement.spacedBy(Os.s)) { OsSection("Verlauf"); BattleCurve(record.curve, attacked, record.marks)
        val told = record.marks.filter { it.kind != MarkKind.SEEN && it.kind != MarkKind.LAUNCH }
        if (told.isNotEmpty()) Disclosure("Entscheidende Momente", "${told.size}", "report_marks") { told.forEach { FactLine("${it.tick / 600}:${"%02d".format(it.tick / 10 % 60)}", it.text, tint = if (own.any { u -> u.id == it.unit }) Os.warning else Os.text) } } }

    if (record != null) {
        Costs(report, record, own)
        Units("Eigene Einheiten", own, "report_own", true, world, open)
        Units("Gegnerische Einheiten", foes, "report_foes", false, world, open)
        for ((title, side, tag) in listOf(Triple("Wirkung der eigenen Waffen", attacked, "report_weapons_own"), Triple("Wirkung der gegnerischen Waffen", !attacked, "report_weapons_foe")))
            Weapons(title, record.tallies.filter { it.attacker == side && (it.bolts > 0 || it.hits > 0) }, tag)
    } else {
        if (report.destroyedShips.isNotEmpty()) FactLine("Verloren", report.destroyedShips.joinToString(), tint = Os.danger)
        if (report.damagedShips.isNotEmpty()) FactLine("Beschädigt", report.damagedShips.joinToString(), tint = Os.warning)
        if (report.squadronLosses > 0) FactLine("Verlorene Maschinen", "${report.squadronLosses}", tint = Os.warning)
        Caption(if (report.led) "Dieses Gefecht wurde nach den Regeln vor 0.3.5 geführt. Trefferwerte je Waffe gab es dort nicht." else "Vom Stab nach deiner Direktive entschieden. Einzelne Schüsse werden dabei nicht erfasst.")
        if (report.staff.isNotEmpty()) for (side in listOf(true, false)) Units(if (side) "Angreifer im Einzelnen" else "Verteidiger im Einzelnen", report.staff.filter { it.attacker == side }, if (side) "report_staff_attacker" else "report_staff_defender",
            report.staff.any { unit -> unit.attacker == side && world.ships.any { it.id == unit.id && world.fleet(it.fleetId).factionId == world.player.factionId } }, world, open)
    }
    if (report.rear.isNotEmpty()) { OsSection("Versorgungsschiffe hinter der Linie"); report.rear.forEach { Text(it, style = Os.body, color = Os.quiet) } }
    Disclosure("Gefechtsprotokoll", "${report.roundLog.size} Einträge", "report_log") {
        report.roundLog.forEach { Text(it, style = Os.body, color = Os.quiet) }
    }
}

/** The two or three files that matter now. A link is only offered if there is something to do. */
@Composable
private fun Next(world: WorldState, report: BattleReport, fleets: Set<EntityId>, own: List<UnitRecord>, open: (Detail) -> Unit) = Column {
    val hurt = world.ships.filter { it.fleetId in fleets && world.canCommand(world.playerId, world.fleet(it.fleetId)) }
        .filter { ship -> ship.damage >= 10 || ship.stock < 70 }.minByOrNull { it.condition + it.systems.weapons + it.systems.engines + it.stock }
    val fleet = world.fleets.firstOrNull { it.id in fleets && world.canCommand(world.playerId, it) }
    val mission = world.missions.lastOrNull { it.fleetId in fleets && it.targetSystemId == report.systemId }
    if (hurt != null || fleet != null) Eyebrow("NÄCHSTER SCHRITT", Os.action)
    if (hurt != null) FileLink("${hurt.name} instand setzen", "Hülle ${hurt.condition} % · Waffen ${hurt.systems.weapons} % · Antrieb ${hurt.systems.engines} % · Vorrat ${hurt.stock} %",
        Glyphs.Construction, Modifier.testTag("report_repair"), Os.warning) { open(Detail(DetailKind.SHIP, hurt.id)) }
    if (fleet != null) FileLink(fleet.name, (mission?.let { "${it.kind.label}: ${it.status.label} · " } ?: "") + "Versorgung, Kurs und neue Befehle", Glyphs.Hub, Modifier.testTag("report_fleet")) { open(Detail(DetailKind.FLEET, fleet.id)) }
    FileLink(world.system(report.systemId).name, "Kontrolle und Einrichtungen des Systems", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, report.systemId)) }
    world.chronicle.searchable().firstOrNull { it.triggerId == report.battleId }?.let { event ->
        FileLink("Eintrag in der Chronik", galacticDate(event.hour), Glyphs.History) { open(Detail(DetailKind.EVENT, event.id)) } }
}

@Composable
private fun Costs(report: BattleReport, record: BattleRecord, own: List<UnitRecord>) = Column {
    val ships = own.filter { it.carrier == null }
    val craft = own.filter { it.carrier != null }
    OsSection("Preis des Gefechts")
    FactLine("Besatzung verloren", number(ships.sumOf { it.crewLost }.toLong()))
    FactLine("Maschinen verloren", "${craft.sumOf { it.before - it.after - it.damaged }} von ${craft.sumOf { it.before }}")
    ships.filter { !it.lost }.let { left -> if (left.isNotEmpty()) FactLine("Munition verbraucht", "im Schnitt ${left.sumOf { it.supplySpent } / left.size} Punkte je Schiff") }
    FactLine("Deine Erfahrung", "+${record.experience}", tint = Os.good)
    FactLine("Deine Belastung", "+${record.stress}", tint = Os.warning)
    FactLine("Befehle", "${record.commands} in ${record.seconds / 60}:${"%02d".format(record.seconds % 60)} min")
}

@Composable
private fun Units(title: String, units: List<UnitRecord>, tag: String, files: Boolean, world: WorldState, open: (Detail) -> Unit) {
    val ships = units.filter { it.carrier == null }
    val lost = ships.count { it.lost }
    val away = ships.count { it.escaped && !it.lost }
    Disclosure(title, "${ships.size} ${if (ships.size == 1) "Schiff" else "Schiffe"}" + (if (lost > 0) " · $lost verloren" else "") + (if (away > 0) " · $away abgesetzt" else "") + units.count { it.carrier != null }.let { if (it > 0) " · $it ${if (it == 1) "Staffel" else "Staffeln"}" else "" }, tag, open = files) {
        units.forEach { unit ->
            val wing = unit.carrier != null
            val damage = listOfNotNull(
                unit.silenced.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Batterie" else "Batterien"} ausgefallen" },
                unit.enginesLost.takeIf { it > 0 }?.let { "Antrieb −$it %" }, unit.shieldsLost.takeIf { it > 0 }?.let { "Schildgenerator −$it %" }, unit.hangarLost.takeIf { it > 0 }?.let { "Hangar −$it %" }, unit.sensorsLost.takeIf { it > 0 }?.let { "Sensoren −$it %" }, unit.weaponsLost.takeIf { it > 0 }?.let { "Waffen −$it %" })
            val status = when { unit.lost -> if (wing) "aufgerieben" else "zerstört"; unit.escaped -> "abgesetzt"; else -> null }
            val note = if (wing) "${SquadronCatalog.specs[unit.classId]?.name ?: "Staffel"} · ${unit.before} → ${unit.after} Maschinen" + (if (unit.damaged > 0) " · ${unit.damaged} beschädigt" else "") + (if (unit.sorties > 1) " · ${unit.sorties} Einsätze" else "")
                else listOf("Hülle ${unit.before} → ${unit.after} %", "Schilde ${unit.shields} %").plus(damage).joinToString(" · ")
            val known = files && !wing && world.ships.any { it.id == unit.id }
            OsRow(unit.name, note, state = status, tint = if (unit.lost) Os.danger else Os.warning) { if (known) open(Detail(DetailKind.SHIP, unit.id)) }
        }
    }
}

/** One line per kind of weapon, and the same by class. Damage is shown as what it did to shields and hulls. */
@Composable
private fun Weapons(title: String, tallies: List<WeaponTally>, tag: String) {
    val kinds = remember(tallies) { tallies.groupBy { it.type }.map { (type, list) -> type to list }.sortedByDescending { (_, list) -> list.sumOf { it.shieldDamage + it.hullDamage } } }
    val bolts = tallies.sumOf { it.bolts }
    if (bolts == 0) return
    Disclosure(title, "${number(bolts.toLong())} Schüsse · ${tallies.sumOf { it.hits } * 100 / bolts} % Treffer", tag) {
        kinds.forEach { (type, list) ->
            val fired = list.sumOf { it.bolts }
            val hits = list.sumOf { it.hits }
            val stopped = list.sumOf { it.intercepted }
            Column(Modifier.fillMaxWidth().padding(vertical = Os.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                FactLine(type.label, if (fired == 0) "–" else "${number(hits.toLong())} von ${number(fired.toLong())} · ${hits * 100 / fired} %")
                Text("Schilde ${number(list.sumOf { it.shieldDamage } / 10)} · Hülle ${number(list.sumOf { it.hullDamage } / 10)}" + if (stopped > 0) " · $stopped Torpedos abgefangen" else "", style = Os.note, color = Os.quiet)
                Text(list.filter { it.shieldDamage + it.hullDamage > 0 }.sortedByDescending { it.shieldDamage + it.hullDamage }
                    .joinToString(" · ") { "${className(it.classId)} ${number((it.shieldDamage + it.hullDamage) / 10)}" }, style = Os.note, color = Os.faint)
            }
        }
    }
}

internal fun className(id: EntityId): String = NavalCatalog.profiles[id]?.hull?.name ?: SquadronCatalog.specs[id]?.name ?: id.value

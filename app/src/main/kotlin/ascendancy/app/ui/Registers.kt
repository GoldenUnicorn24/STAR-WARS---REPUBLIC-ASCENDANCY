package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Search, filter, order and selection of one register. Kept when the player opens a file and comes back. */
internal class RegisterState(what: String = "Verbände", query: String = "", filter: String = ALL, sort: String = "Name", chosen: List<String> = emptyList(), choosing: Boolean = false) {
    var what by mutableStateOf(what)
    var query by mutableStateOf(query)
    var filter by mutableStateOf(filter)
    var sort by mutableStateOf(sort)
    var chosen by mutableStateOf(chosen)
    var choosing by mutableStateOf(choosing)
    /** Ships of other commands of the own side. Off as long as the player has ships of their own. */
    var allied by mutableStateOf(false)

    fun toggle(id: String) { chosen = if (id in chosen) chosen - id else chosen + id }
    fun stop() { chosen = emptyList(); choosing = false }

    companion object {
        const val ALL = "Alle"
        val Saver = listSaver<RegisterState, String>(
            save = { listOf(it.what, it.query, it.filter, it.sort, it.choosing.toString()) + it.chosen },
            restore = { RegisterState(it[0], it[1], it[2], it[3], it.drop(5), it[4].toBoolean()) })
    }
}

private val shipSorts = listOf("Name", "Klasse", "Zustand", "Vorrat", "Kampfkraft")
private val shipFilters = listOf(RegisterState.ALL, "Einsatzbereit", "Beschädigt", "Vorrat knapp", "Unterwegs", "In Reparatur")

internal fun WorldState.shipState(ship: Ship): Pair<String, androidx.compose.ui.graphics.Color> {
    val fleet = fleet(ship.fleetId)
    return when {
        inBattle(fleet) -> "Im Gefecht" to Os.danger
        inRepair(ship) -> "In Reparatur" to Os.action
        fleet.voyage != null -> "Unterwegs" to Os.action
        ship.condition < 70 || ship.systems.weapons < 60 || ship.systems.engines < 60 -> "Beschädigt" to Os.condition(minOf(ship.condition, ship.systems.weapons, ship.systems.engines))
        ship.stock < 40 -> "Vorrat knapp" to Os.warning
        else -> "Einsatzbereit" to Os.good
    }
}

internal fun WorldState.filterShips(ships: List<Ship>, state: RegisterState): List<Ship> {
    val text = state.query.trim()
    return ships.filter { ship -> text.isEmpty() || "${ship.name} ${hull(ship.hullId).name} ${fleet(ship.fleetId).name}".contains(text, true) }
        .filter { ship -> when (state.filter) { RegisterState.ALL -> true; "Vorrat knapp" -> ship.stock < 40; else -> shipState(ship).first == state.filter } }
        .let { list -> when (state.sort) {
            "Klasse" -> list.sortedWith(compareByDescending<Ship> { it.profile.strength }.thenBy { it.name })
            "Zustand" -> list.sortedBy { it.condition }
            "Vorrat" -> list.sortedBy { it.stock }
            "Kampfkraft" -> list.sortedByDescending { it.profile.strength * it.condition * it.systems.weapons }
            else -> list.sortedBy { it.name }
        } }
}

/** Tools, rows and the collective orders for a list of ships. Used by the register and by the file of a fleet. */
internal fun LazyListScope.shipList(world: WorldState, ships: List<Ship>, state: RegisterState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val shown = world.filterShips(ships, state)
    item(key = "ship_tools") { ShipTools(state) }
    item(key = "ship_count") { ShipCount(world, shown, ships, state) }
    if (state.choosing) item(key = "ship_care") { ShipCare(world, ships, state, model) }
    if (shown.isEmpty()) item(key = "ship_none") { Caption(if (ships.isEmpty()) "Keine Schiffe verzeichnet." else "Kein Schiff passt zu Suche und Filter.") }
    items(shown, key = { "ship_${it.id.value}" }) { ship -> ShipRow(world, ship, state, open) }
}

/** The same tools outside of a lazy list. */
@Composable
internal fun ShipTools(world: WorldState, ships: List<Ship>, state: RegisterState, model: CampaignViewModel) {
    ShipTools(state)
    ShipCount(world, world.filterShips(ships, state), ships, state)
    if (state.choosing) ShipCare(world, ships, state, model)
}

@Composable
private fun ShipTools(state: RegisterState) = ListTools(state.query, { state.query = it.take(40) }, "Name, Klasse oder Verband", shipFilters, state.filter, { state.filter = it }, shipSorts, state.sort, { state.sort = it })

@Composable
private fun ShipCount(world: WorldState, shown: List<Ship>, all: List<Ship>, state: RegisterState) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(if (state.choosing) "${state.chosen.size} ausgewählt" else if (shown.size == all.size) "${all.size} Schiffe" else "${shown.size} von ${all.size} Schiffen", Modifier.weight(1f).testTag("ship_count"), style = Os.title, color = Os.text)
    // Only ships that obey the player. Others stay visible and can be opened, but no order can reach them.
    val mine = shown.filter { world.canCommand(world.playerId, world.fleet(it.fleetId)) }
    if (state.choosing) TextButton({ state.chosen = if (state.chosen.size == mine.size) emptyList() else mine.map { it.id.value } }, Modifier.heightIn(min = Os.touch).testTag("ships_all")) { Text(if (state.chosen.size == mine.size) "Keine" else "Alle") }
    if (all.any { world.canCommand(world.playerId, world.fleet(it.fleetId)) })
        TextButton({ if (state.choosing) state.stop() else state.choosing = true }, Modifier.heightIn(min = Os.touch).testTag("ships_choose")) { Text(if (state.choosing) "Fertig" else "Auswählen") }
}

@Composable
internal fun ShipRow(world: WorldState, ship: Ship, state: RegisterState, open: (Detail) -> Unit) {
    val (word, tint) = world.shipState(ship)
    val mine = world.canCommand(world.playerId, world.fleet(ship.fleetId))
    OsRow(
        ship.name, "${world.hull(ship.hullId).name} · ${world.fleet(ship.fleetId).name}\nHülle ${ship.condition} · Waffen ${ship.systems.weapons} · Vorrat ${ship.stock}",
        Modifier.testTag("ship_row_${ship.id.value}"), state = word, tint = tint, chosen = if (state.choosing && mine) ship.id.value in state.chosen else null,
        onHold = if (mine) ({ state.choosing = true; state.toggle(ship.id.value) }) else null, lead = if (state.choosing) null else ({ ClassThumb(world.hull(ship.hullId).artwork) }),
    ) { if (state.choosing && mine) state.toggle(ship.id.value) else open(Detail(DetailKind.SHIP, ship.id)) }
}

/** Collective orders. What cannot take part is named, and left out only after the player has seen it. */
@Composable
private fun ShipCare(world: WorldState, ships: List<Ship>, state: RegisterState, model: CampaignViewModel) {
    var care by remember { mutableStateOf<Care?>(null) }
    var transfer by remember { mutableStateOf(false) }
    val chosen = ships.filter { it.id.value in state.chosen }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((label, kind) in listOf("Versorgen" to Care.SUPPLY, "Reparieren" to Care.REPAIR, "Besatzung" to Care.CREW))
            PremiumFilterChip(label, false, { if (chosen.isNotEmpty()) care = kind }, Modifier.testTag("care_${kind.name}"))
        PremiumFilterChip("Verlegen", false, { if (chosen.isNotEmpty()) transfer = true }, Modifier.testTag("care_MOVE"))
    }
    if (chosen.isEmpty()) Caption("Wähle Schiffe aus. Danach gilt ein Befehl für alle zugleich.")
    care?.let { kind ->
        fun needs(ship: Ship) = when (kind) { Care.SUPPLY -> ship.stock < 100; Care.REPAIR -> ship.damage > 0; Care.CREW -> ship.missingCrew > 0 }
        val single = chosen.associateWith { ship -> if (!needs(ship)) null else BulkRules.preview(world, BulkOrder.Maintenance(EntityId("cmd.preview"), world.playerId, setOf(ship.id), kind)) }
        val able = single.filterValues { it is Quote.Available }.keys
        val fine = remember(world, chosen.map { it.id }, kind) { BulkRules.fitting(world, able, kind) }
        val later = able.filter { ship -> fine.none { it.id == ship.id } }
        val order = BulkOrder.Maintenance(EntityId("cmd.preview"), world.playerId, fine.map { it.id }.toSet(), kind)
        val quote = if (fine.isEmpty()) Quote.Blocked(Rejection.INVALID) else BulkRules.preview(world, order)
        val plan = (quote as? Quote.Available)?.value
        PremiumDecisionSheet("SAMMELBEFEHL", "${fine.size} ${if (fine.size == 1) "Schiff" else "Schiffe"} ${kind.label.lowercase()}", { care = null }, "Für alle anordnen",
            { model.submitNaval({ care = null; state.stop() }) { id, actor -> order.copy(id = id, actor = actor) } }, plan != null && !model.busy,
            (quote as? Quote.Blocked)?.let { if (fine.isEmpty()) "Keines der gewählten Schiffe braucht das oder kann es gerade erhalten." else rejectionText(it.reason) }) {
            if (plan != null) {
                Budget(world, plan.cost)
                if (kind == Care.REPAIR) {
                    FactLine("Werftplätze", "${plan.started} sofort, ${plan.queued} warten")
                    plan.finish?.let { FactLine("Alle fertig", timestamp(it)) }
                }
            }
            if (later.isNotEmpty()) Caption((if (kind == Care.REPAIR) "Werft oder Dienstkonto reichen gerade nicht für alle. Später an der Reihe: " else "Das Dienstkonto reicht gerade nicht für alle. Später an der Reihe: ") + later.joinToString { it.name }, color = Os.warning)
            single.filterValues { it == null }.keys.let { if (it.isNotEmpty()) Caption("Nicht nötig bei: ${it.joinToString { s -> s.name }}") }
            single.filterValues { it is Quote.Blocked }.forEach { (ship, why) -> Caption("${ship.name}: ${rejectionText((why as Quote.Blocked).reason)}", color = Os.warning) }
        }
    }
    if (transfer) {
        val source = chosen.map { it.fleetId }.distinct().singleOrNull()?.let(world::fleet)
        val places = source?.let { from -> world.fleets.filter { it.id != from.id && it.systemId == from.systemId && world.canCommand(world.playerId, it) } }.orEmpty()
        var target by remember { mutableStateOf(places.firstOrNull()?.id) }
        val draft = source?.let { Reform(EntityId("cmd.preview"), world.playerId, it.id, ReformKind.TRANSFER, chosen.map { s -> s.id }.toSet(), target) }
        val error = draft?.let { NavalRules.check(world, it) }
        PremiumDecisionSheet("SAMMELBEFEHL", "${chosen.size} ${if (chosen.size == 1) "Schiff" else "Schiffe"} verlegen", { transfer = false }, "Verlegung anordnen",
            { model.submitNaval({ transfer = false; state.stop() }) { id, actor -> draft!!.copy(id = id, actor = actor) } }, draft != null && target != null && error == null && !model.busy,
            when { source == null -> "Die gewählten Schiffe gehören zu verschiedenen Verbänden. Wähle Schiffe aus einem Verband."; places.isEmpty() -> "Kein zweiter eigener Verband am selben Ort."; else -> error?.let(::rejectionText) }) {
            places.forEach { fleet -> RepublicRow(fleet.name, "${fleet.tier.label} · ${world.shipsByFleet[fleet.id].orEmpty().size} Schiffe", onClick = { target = fleet.id }, trailing = { RadioButton(target == fleet.id, { target = fleet.id }) }) }
            if (source != null) Caption("Kostenfrei. Beide Verbände müssen am selben Ort liegen, ${source.name} behält ${world.shipsByFleet[source.id].orEmpty().size - chosen.size} Schiffe.")
        }
    }
}

// ------------------------------------------------------------------ Flotten

internal fun LazyListScope.fleetRegister(world: WorldState, state: RegisterState, model: CampaignViewModel, military: Boolean, open: (Detail) -> Unit) {
    val all = world.rules.mode == GameMode.CREATIVE
    val fleets = world.fleets.filter { all || it.factionId == world.player.factionId }.sortedWith(compareByDescending<Fleet> { world.attended(it) }.thenByDescending { world.canCommand(world.playerId, it) }.thenBy { it.name })
    item(key = "fleet_what") {
        Column(verticalArrangement = Arrangement.spacedBy(Os.s)) {
            PremiumSegmentedControl(listOf("Verbände", "Schiffe", "Staffeln"), state.what, { it }, { state.what = it; state.query = ""; state.filter = RegisterState.ALL; state.sort = "Name"; state.stop() })
            if (!military) Caption("Du hast keine Befehlsgewalt über diese Einheiten. Akten und offene Stellen kannst du einsehen.")
        }
    }
    when (state.what) {
        "Schiffe" -> {
            val everyone = world.ships.filter { ship -> fleets.any { it.id == ship.fleetId } }
            val own = everyone.filter { world.attended(world.fleet(it.fleetId)) }
            if (own.isNotEmpty() && own.size < everyone.size) item(key = "ships_scope") {
                PremiumFilterChip("Auch andere Kommandos (${everyone.size - own.size})", state.allied, { state.allied = !state.allied; state.stop() }, Modifier.testTag("ships_allied")) }
            shipList(world, if (state.allied || own.isEmpty()) everyone else own, state, model, open)
        }
        "Staffeln" -> {
            val wings = world.squadrons.filter { all || it.factionId == world.player.factionId }
            val text = state.query.trim()
            val shown = wings.filter { text.isEmpty() || "${it.name} ${it.spec.name} ${it.spec.role}".contains(text, true) }
                .filter { when (state.filter) { "An Bord" -> it.carrierShipId != null; "Basisreserve" -> it.carrierShipId == null; "Unvollständig" -> it.strength < it.maxStrength; else -> true } }.sortedBy { it.name }
            item(key = "wing_tools") { ListTools(state.query, { state.query = it.take(40) }, "Staffel oder Typ", listOf(RegisterState.ALL, "An Bord", "Basisreserve", "Unvollständig"), state.filter, { state.filter = it }) }
            item(key = "wing_count") { Text(if (shown.size == wings.size) "${wings.size} Staffeln" else "${shown.size} von ${wings.size} Staffeln", style = Os.title, color = Os.text) }
            if (wings.isEmpty()) item(key = "wing_none") { Caption("Noch keine Staffeln. Werften fertigen sie im Register Staffeln.") }
            items(shown, key = { it.id.value }) { wing ->
                val carrier = wing.carrierShipId?.let { id -> world.ships.find { it.id == id } }
                OsRow(wing.name, "${wing.spec.name} · ${wing.spec.role}\n${carrier?.let { "An Bord ${it.name}" } ?: "Basisreserve ${world.system(wing.systemId).name}"}", Modifier.testTag("wing_${wing.id.value}"),
                    value = "${wing.strength}/${wing.maxStrength}", state = "${wing.readiness} % bereit", tint = Os.condition(wing.readiness), lead = { ClassThumb(wing.spec.artwork, craft = true) }) {
                    if (carrier != null) open(Detail(DetailKind.SHIP, carrier.id)) else open(Detail(DetailKind.SYSTEM, wing.systemId)) }
            }
        }
        else -> {
            fun ready(fleet: Fleet) = world.shipsByFleet[fleet.id].orEmpty().let { list -> if (list.isEmpty()) -1 else list.sumOf { it.readiness } / list.size }
            fun busy(fleet: Fleet) = world.missions.any { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE } || world.inBattle(fleet)
            if (fleets.size > 3) item(key = "fleet_tools") {
                ListTools(state.query, { state.query = it.take(40) }, "Verband oder Ort", listOf(RegisterState.ALL, "Mein Kommando", "Unterwegs", "Im Einsatz", "Ohne Auftrag"), state.filter, { state.filter = it },
                    listOf("Name", "Standort", "Bereitschaft", "Schiffe"), state.sort.takeIf { it in setOf("Name", "Standort", "Bereitschaft", "Schiffe") } ?: "Name", { state.sort = it })
            }
            val shown = fleets.filter { state.query.isBlank() || "${it.name} ${world.location(it)}".contains(state.query.trim(), true) }
                .filter { when (state.filter) { "Mein Kommando" -> world.canCommand(world.playerId, it); "Unterwegs" -> it.voyage != null; "Im Einsatz" -> busy(it); "Ohne Auftrag" -> !busy(it); else -> true } }
                .let { list -> when (state.sort) { "Standort" -> list.sortedBy { world.location(it) }; "Bereitschaft" -> list.sortedBy(::ready); "Schiffe" -> list.sortedByDescending { world.shipsByFleet[it.id].orEmpty().size }; else -> list } }
            if (shown.isEmpty()) item(key = "fleet_none") { Caption(if (fleets.isEmpty()) "Es sind keine Flotten registriert." else "Kein Verband passt zur Suche.") }
            items(shown, key = { it.id.value }) { fleet -> FleetRow(world, fleet, open) }
        }
    }
}

@Composable
internal fun FleetRow(world: WorldState, fleet: Fleet, open: (Detail) -> Unit) {
    val quick = LocalQuickActionOpener.current
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val hull = world.flagshipHull(fleet)
    val fighting = world.inBattle(fleet)
    val mission = world.missions.lastOrNull { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE }
    val supply = ships.minOfOrNull { it.stock } ?: 0
    val ready = if (ships.isEmpty()) 0 else ships.sumOf { it.readiness } / ships.size
    // The most frequent wish with an idle fleet has its own button. It opens the same course page as the file, one step earlier.
    val idle = !fighting && fleet.voyage == null && ships.isNotEmpty() && ships.none(world::inRepair) && world.canCommand(world.playerId, fleet)
    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { OsRow(
        fleet.name, "${ships.size} ${if (ships.size == 1) "Schiff" else "Schiffe"} · ${world.location(fleet)}${if (idle) ", $ready % bereit" else ""}\n" + (mission?.let { "${it.kind.label} ${world.system(it.targetSystemId).name}" } ?: if (fighting) "Im Gefecht" else "Kein Einsatzbefehl") + if (supply < 40 && ships.isNotEmpty()) " · Vorrat knapp" else "",
        Modifier.testTag("fleet_card_${fleet.id.value}"), value = if (ships.isEmpty()) "leer" else if (idle) null else "$ready %",
        state = when { fighting -> "Gefecht"; fleet.voyage != null -> "unterwegs"; idle -> null; else -> "bereit" }, tint = if (fighting) Os.danger else if (fleet.voyage != null) Os.action else Os.quiet,
        onHold = { quick(QuickTarget.FleetTarget(fleet.id)) }, lead = { ClassThumb(hull?.artwork) },
    ) { open(Detail(DetailKind.FLEET, fleet.id)) } }
        if (idle) IconButton({ open(Detail(DetailKind.COURSE, fleet.id)) }, Modifier.size(Os.touch).testTag("fleet_course")) { Icon(Glyphs.AltRoute, "Kurs setzen für ${fleet.name}", Modifier.size(22.dp), tint = Os.action) }
    }
}

// ------------------------------------------------------------------ Truppen

internal fun LazyListScope.troopRegister(world: WorldState, state: RegisterState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val mine = world.player.factionId
    val all = world.groundFormations.filter { world.rules.mode == GameMode.CREATIVE || it.factionId == mine }
    fun work(f: GroundFormation) = when {
        world.activeGroundOpFor(f.id) != null -> "Einsatz"
        f.garrison -> "Garnison"
        world.trainingOrders.any { it.targetFormationId == f.id && it.status in setOf(OrderStatus.ACTIVE, OrderStatus.QUEUED) } -> "Ausbildung"
        f.embarkedFleetId != null -> "Eingeschifft"
        else -> "Reserve"
    }
    val text = state.query.trim()
    val shown = all.filter { f -> text.isEmpty() || "${f.name} ${f.tier.label} ${world.system(f.systemId).name}".contains(text, true) }
        .filter { if (state.filter == RegisterState.ALL) !it.garrison || text.isNotEmpty() else work(it) == state.filter }
        .sortedWith(compareByDescending<GroundFormation> { world.canCommandGround(world.playerId, it) }.thenBy { it.tier.ordinal }.thenBy { it.name })
    item(key = "troop_figures") {
        KeyFigures(listOf(
            Triple("Soldaten", number(all.sumOf { it.manpower.toLong() }), Os.text),
            Triple("verwundet", number(all.sumOf { it.wounded.toLong() }), if (all.any { it.wounded > 0 }) Os.warning else Os.text),
            Triple("in Ausbildung", number(world.trainingOrders.filter { it.factionId == mine && it.status in setOf(OrderStatus.ACTIVE, OrderStatus.QUEUED) }.sumOf { (GroundUnitCatalog.specs[it.unitTypeId]?.manpower ?: 0).toLong() }), Os.text)))
    }
    item(key = "troop_tools") { ListTools(state.query, { state.query = it.take(40) }, "Verband oder Ort", listOf(RegisterState.ALL, "Einsatz", "Eingeschifft", "Ausbildung", "Reserve", "Garnison"), state.filter, { state.filter = it }) }
    if (all.any { world.canCommandGround(world.playerId, it) }) item(key = "troop_count") { TroopCare(world, shown, state, model) }
    if (shown.isEmpty()) item(key = "troop_none") { Caption(if (all.isEmpty()) "Im aktuellen Spielstand sind keine Bodentruppen verzeichnet." else "Kein Verband passt zu Suche und Filter.") }
    items(shown, key = { it.id.value }) { f ->
        val task = work(f)
        val coming = world.trainingOrders.filter { it.targetFormationId == f.id && it.status in setOf(OrderStatus.ACTIVE, OrderStatus.QUEUED) }.sumOf { GroundUnitCatalog.specs[it.unitTypeId]?.manpower ?: 0 }
        val place = f.embarkedFleetId?.let { world.fleetsById[it]?.name } ?: world.system(f.systemId).name
        OsRow(f.name, "${f.tier.label} · $place · ${f.commanderId?.let { world.peopleById[it]?.name } ?: "Kommando frei"}\nMoral ${f.morale} · Vorrat ${f.supply}" + (if (f.wounded > 0) " · ${number(f.wounded.toLong())} verwundet" else "") + if (coming > 0) " · +${number(coming.toLong())} Zugang" else "",
            Modifier.testTag("formation_${f.id.value}"), value = number((f.manpower - f.wounded).coerceAtLeast(0).toLong()) + if (f.wounded > 0) " von ${number(f.manpower.toLong())}" else "", state = "$task · ${f.readiness} %", tint = Os.condition(f.readiness),
            chosen = if (state.choosing && world.canCommandGround(world.playerId, f)) f.id.value in state.chosen else null,
            onHold = if (world.canCommandGround(world.playerId, f)) ({ state.choosing = true; state.toggle(f.id.value) }) else null,
            lead = { f.leadUnitArtwork?.let { UnitThumb(it, f.name) } ?: FactionEmblem(world.factions.first { x -> x.id == f.factionId }.allegiance, size = 38) }) { if (state.choosing && world.canCommandGround(world.playerId, f)) state.toggle(f.id.value) else open(Detail(DetailKind.FORMATION, f.id)) }
    }
    val schools = world.facilities.filter { it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY) && (world.rules.mode == GameMode.CREATIVE || world.organizationsById[it.organizationId]?.factionId == mine) }
    if (schools.isNotEmpty()) {
        item(key = "school_head") { OsSection("Ausbildung") }
        items(schools, key = { it.id.value }) { SchoolRow(world, it, open) }
    }
}

/** Selection of ground units and the refit for all of them at once. */
@Composable
private fun TroopCare(world: WorldState, shown: List<GroundFormation>, state: RegisterState, model: CampaignViewModel) {
    val mine = shown.filter { world.canCommandGround(world.playerId, it) }
    var sheet by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (state.choosing) "${state.chosen.size} ausgewählt" else "${shown.size} ${if (shown.size == 1) "Verband" else "Verbände"}", Modifier.weight(1f), style = Os.title, color = Os.text)
        if (state.choosing) {
            TextButton({ state.chosen = if (state.chosen.size == mine.size) emptyList() else mine.map { it.id.value } }, Modifier.heightIn(min = Os.touch).testTag("troops_all")) { Text(if (state.chosen.size == mine.size) "Keine" else "Alle") }
            TextButton({ sheet = true }, Modifier.heightIn(min = Os.touch).testTag("troops_refit"), enabled = state.chosen.isNotEmpty()) { Text("Auffrischen") }
        }
        TextButton({ if (state.choosing) state.stop() else state.choosing = true }, Modifier.heightIn(min = Os.touch).testTag("troops_choose")) { Text(if (state.choosing) "Fertig" else "Auswählen") }
    }
    if (!sheet) return
    val chosen = mine.filter { it.id.value in state.chosen }
    val single = chosen.associateWith { BulkRules.preview(world, BulkOrder.Refit(EntityId("cmd.preview"), world.playerId, setOf(it.id))) }
    val fine = single.filterValues { it is Quote.Available }.keys
    val order = BulkOrder.Refit(EntityId("cmd.preview"), world.playerId, fine.map { it.id }.toSet())
    val quote = if (fine.isEmpty()) Quote.Blocked(Rejection.INVALID) else BulkRules.preview(world, order)
    PremiumDecisionSheet("SAMMELBEFEHL", "${fine.size} ${if (fine.size == 1) "Verband" else "Verbände"} auffrischen", { sheet = false }, "Für alle anordnen",
        { model.submitNaval({ sheet = false; state.stop() }) { id, actor -> order.copy(id = id, actor = actor) } }, quote is Quote.Available && !model.busy,
        (quote as? Quote.Blocked)?.let { if (fine.isEmpty()) "Keiner der gewählten Verbände kann gerade aufgefrischt werden." else rejectionText(it.reason) }) {
        (quote as? Quote.Available)?.let { Budget(world, it.value.cost) }
        single.filterValues { it is Quote.Blocked }.forEach { (unit, why) -> Caption("${unit.name}: ${rejectionText((why as Quote.Blocked).reason)}", color = Os.warning) }
    }
}

@Composable
private fun UnitThumb(art: AssetId, name: String) {
    val found = ascendancy.app.art.currentArtCatalog().resolveUnit(art, variant = "thumbnail")
    if (found == null) ClassThumb(null) else androidx.compose.foundation.layout.Box(Modifier.size(64.dp, 42.dp)) { ascendancy.app.art.Artwork(found.id, Modifier.fillMaxSize(), variant = found.variant, description = name) }
}

@Composable
private fun SchoolRow(world: WorldState, facility: Facility, open: (Detail) -> Unit) {
    val jobs = world.trainingOrders.filter { it.facilityId == facility.id }
    val busy = jobs.count { it.status == OrderStatus.ACTIVE }
    val free = (facility.slots - busy).coerceAtLeast(0)
    OsRow(facility.name, "${facility.kind.label} · ${world.system(facility.systemId).name}\n" + (jobs.filter { it.status == OrderStatus.ACTIVE }.minByOrNull { it.readyHour }?.let { "Nächster Abschluss ${timestamp(it.readyHour)}" } ?: "Keine Ausbildung im Gang"),
        Modifier.testTag("school_${facility.id.value}"), value = "$free frei", state = "${jobs.count { it.status == OrderStatus.QUEUED }} warten", tint = Os.quiet,
        lead = world.organizationsById[facility.organizationId]?.let { { OrganizationEmblem(it, world, size = 40) } }) { open(Detail(DetailKind.TRAINING, facility.id)) }
}

// ------------------------------------------------------------------ Produktion

@Composable
internal fun YardRow(world: WorldState, yard: Shipyard, open: (Detail) -> Unit) {
    val jobs = world.activeOrdersAt(yard.id)
    val next = jobs.minByOrNull { it.readyHour }
    OsRow(yard.name, world.system(yard.systemId).name + "\n" + (next?.let { "${shipyardOrderDisplay(world, it).name} bis ${timestamp(it.readyHour)}" } ?: "Kein Auftrag in Arbeit"), Modifier.testTag("yard_${yard.id.value}"),
        value = "${(yard.slots - jobs.size).coerceAtLeast(0)} frei", state = if (yard.systemId in world.blockades) "gesperrt" else "${world.queuedOrdersAt(yard.id).size} warten", tint = if (yard.systemId in world.blockades) Os.danger else Os.quiet,
        lead = { if (next != null) ClassThumb(shipyardOrderDisplay(world, next).artwork, craft = next.squadronClassId != null) else SignThumb(Glyphs.Construction) }) { open(Detail(DetailKind.YARD, yard.id)) }
}

/** The classes ordered last, and what the account can pay for. One tap for the preview, one to confirm. Everything else stands in the file of the yard. */
@Composable
private fun QuickBuild(world: WorldState, yard: Shipyard, model: ascendancy.app.CampaignViewModel) {
    var chosen by remember { mutableStateOf<Hull?>(null) }
    val hulls = remember(world, yard.id) { val open = NavalCatalog.filter(world, yard, query = "", onlyPermitted = true); val last = world.orders.filter { it.squadronClassId == null && it.repairOf == null && it.shipyardId == yard.id }.sortedByDescending { it.startHour }.mapNotNull { o -> open.find { it.id == o.hullId } }
        (last + open.filter { Rules.commission(world, world.playerId, yard.id, it.id) is Quote.Available }.sortedByDescending { it.cost.credits } + open).distinctBy { it.id }.take(3) }
    if (hulls.isEmpty()) return
    Column { OsSection("Schnell beauftragen", note = yard.name)
        hulls.forEach { hull -> val quote = Rules.commission(world, world.playerId, yard.id, hull.id)
            OsRow(hull.name, "${duration(hull.buildHours.toLong())} · ${number(hull.cost.credits)} Credits", Modifier.testTag("fast_${hull.id.value}"), state = when (quote) { is Quote.Available -> if (quote.value.queued) "Warteschlange" else "sofort"; is Quote.Blocked -> rejectionText(quote.reason) },
                tint = if (quote is Quote.Available) Os.good else Os.warning, lead = { ClassThumb(hull.artwork) }) { chosen = hull } } }
    chosen?.let { hull -> SeriesSheet(world, model, "BAUAUFTRAG · ${yard.name.uppercase()}", "${hull.name}-Klasse", "Bauauftrag verbindlich erteilen", hull.cost, { chosen = null }, { id, actor, count -> ascendancy.simulation.BulkOrder.Ships(id, actor, yard.id, hull.id, count) }) }
}

/** Everything that is being built or repaired in the yards the player answers for, in the order in which it will be ready. */
@Composable
private fun YardJobs(world: WorldState, open: (Detail) -> Unit) { val jobs = remember(world) { ascendancy.simulation.Stockroom.of(world).jobs }; if (jobs.isEmpty()) return
    Column(Modifier.testTag("yard_jobs")) { OsSection("Im Bau", note = "${jobs.count { !it.waiting }} in Arbeit, ${jobs.count { it.waiting }} wartend")
        DayLine(jobs.take(6).map { j -> Slot(if (j.waiting) "Danach" else j.hours!!.let { if (it < 48) "$it Std." else "${it / 24} Tg." }, j.title, j.place, "job_${j.order.value}", now = !j.waiting && j.hours!! <= 24, soft = j.waiting) { open(Detail(DetailKind.YARD, j.yard)) } })
        if (jobs.size > 6) Caption("${jobs.size - 6} weitere in den Akten der Werften.") } }

internal fun LazyListScope.productionRegister(world: WorldState, model: ascendancy.app.CampaignViewModel, open: (Detail) -> Unit) {
    val all = world.rules.mode == GameMode.CREATIVE
    val yards = world.shipyards.filter { all || it.factionId == world.player.factionId }.sortedByDescending { world.canCommission(world.playerId, it) }
    val active = yards.flatMap { world.activeOrdersAt(it.id) }
    val queued = yards.flatMap { world.queuedOrdersAt(it.id) }
    item(key = "yard_total") {
        KeyFigures(listOf(
            Triple("Werftplätze frei", "${yards.sumOf { (it.slots - world.activeOrdersAt(it.id).size).coerceAtLeast(0) }} von ${yards.sumOf { it.slots }}", Os.text),
            Triple("in Arbeit", "${active.size}", Os.text), Triple("wartend", "${queued.size}", Os.text)))
    }
    if (yards.none { world.canCommission(world.playerId, it) }) item(key = "yard_no") { Caption("Bauaufträge darf nur ein Amt mit Werftfreigabe erteilen. Die Akten kannst du einsehen.") }
    yards.filter { world.canCommission(world.playerId, it) }.minWithOrNull(compareBy({ world.activeOrdersAt(it.id).size >= it.slots }, { world.queuedOrdersAt(it.id).size }))?.let { yard -> item(key = "yard_quick") { QuickBuild(world, yard, model) }; item(key = "yard_stock") { StockLines(world, open) }; item(key = "yard_jobs") { YardJobs(world, open) } }
    item(key = "yard_head") { OsSection("Werften") }
    if (yards.isEmpty()) item(key = "yard_none") { Caption("Es sind keine Werften registriert.") }
    items(yards, key = { it.id.value }) { yard -> YardRow(world, yard, open) }
    val schools = world.facilities.filter { it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY) && (all || world.organizationsById[it.organizationId]?.factionId == world.player.factionId) }
    if (schools.isNotEmpty()) {
        item(key = "school_head") { OsSection("Ausbildungsanlagen") }
        items(schools, key = { it.id.value }) { SchoolRow(world, it, open) }
    }
    item(key = "yard_account") { BalanceStrip(world, showDailyAllocation = true) { open(Detail(DetailKind.LEDGER)) } }
}

// ------------------------------------------------------------------ Operationen

internal fun LazyListScope.operationsRegister(world: WorldState, open: (Detail) -> Unit) {
    if (world.scheduledHoloMissions.isNotEmpty()) item(key = "scheduled_holo") { Column { ScheduledMissionRows(world, open) } }
    val plans = world.visibleOperations()
    val (mine, allied) = plans.filter { it.open }.partition { it.commanderId == world.playerId }
    val command = world.fleets.any { world.canCommand(world.playerId, it) }
    if (command || plans.isNotEmpty()) {
        item(key = "joint_head") { OsSection("Operationen", note = if (mine.isEmpty()) null else "${mine.size} eigene") }
        if (command) item(key = "joint_plan") { SecondaryAction("Operation planen", { open(Detail(DetailKind.OPERATION_PLAN)) }, Modifier.fillMaxWidth().testTag("plan_operation"), Glyphs.Flag) }
        items(mine, key = { it.id.value }) { OperationRow(world, it, open) }
        if (allied.isNotEmpty()) item(key = "joint_allied") { OsSection("Verbündete Kommandos") }
        items(allied, key = { it.id.value }) { OperationRow(world, it, open) }
    }
    val missions = world.missions.filter { it.status == MissionStatus.ACTIVE && world.fleetsById[it.fleetId]?.factionId == world.player.factionId }
    if (world.battles.isNotEmpty() || world.groundOperations.isNotEmpty() || missions.isNotEmpty()) {
        item(key = "op_head") { OsSection("Laufend") }
        items(world.battles, key = { it.id.value }) { battle ->
            OsRow("Raumgefecht über ${world.system(battle.systemId).name}", "${battle.phase.label} · nächste Phase in ${duration(battle.nextPhaseHour - world.hour)}", Modifier.testTag("battle_${battle.id.value}"),
                state = if (world.tactical?.battleId == battle.id) "von dir geführt" else "Stab führt", tint = Os.danger, lead = { Icon(Glyphs.Crosshair, null, tint = Os.danger) }) { open(Detail(DetailKind.BATTLE, battle.id)) } }
        items(world.groundOperations, key = { it.id.value }) { op ->
            OsRow("Bodenoperation auf ${world.system(op.systemId).name}", "${op.phase.label} · nächste Phase in ${duration(op.nextPhaseHour - world.hour)}", lead = { Icon(Glyphs.Flag, null, tint = Os.warning) }) { open(Detail(DetailKind.GROUND_OP, op.id)) } }
        items(missions, key = { it.id.value }) { mission ->
            val fleet = world.fleet(mission.fleetId)
            OsRow("${mission.kind.label} · ${world.system(mission.targetSystemId).name}", fleet.name + (fleet.voyage?.let { " · Ankunft ${timestamp(it.arrivalHour)}" } ?: " · vor Ort"), lead = { Icon(Glyphs.AltRoute, null, tint = Os.action) }) { open(Detail(DetailKind.FLEET, fleet.id)) } }
    }
    // What is over comes after what is going on.
    val closed = world.visibleOperations().filter { !it.open }.sortedByDescending { it.endHour }
    if (closed.isNotEmpty()) item(key = "joint_closed") { OsSection("Abgeschlossene Operationen") }
    items(closed.take(12), key = { it.id.value }) { OperationRow(world, it, open) }
    val reports = world.battleReports.map { Triple(it.endHour, it.id, it) } .sortedByDescending { it.first }
    item(key = "report_head") { OsSection("Berichte", note = "${world.battleReports.size + world.groundReports.size}") }
    if (reports.isEmpty() && world.groundReports.isEmpty()) item(key = "report_none") { Caption("Noch keine Gefechte. Sobald Flotten angreifen oder Truppen landen, stehen die Berichte hier dauerhaft.") }
    items(reports, key = { it.second.value }) { (hour, id, report) ->
        val won = report.victorFactionId == world.player.factionId
        OsRow("Raumschlacht über ${world.system(report.systemId).name}", "${galacticDate(hour)} · ${report.attackerShipsBefore + report.defenderShipsBefore} Schiffe", Modifier.testTag("report_${id.value}"),
            state = if (won) "Sieg" else if (report.victorFactionId == null) "Offen" else "Verloren", tint = if (won) Os.good else Os.warning, lead = { Icon(Glyphs.Shield, null, tint = Os.quiet) }) { open(Detail(DetailKind.BATTLE, id)) } }
    items(world.groundReports.asReversed(), key = { it.id.value }) { report ->
        OsRow("Bodenoperation auf ${world.system(report.systemId).name}", report.summary, lead = { Icon(Glyphs.Flag, null, tint = Os.quiet) }) { open(Detail(DetailKind.GROUND_OP, report.id)) } }
}

package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.app.art.currentArtCatalog
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Small picture of a class. A missing picture is a neutral sign, never the picture of another class. */
@Composable
internal fun ClassThumb(art: AssetId?, craft: Boolean = false) {
    val craftArt = if (craft && art != null) currentArtCatalog().resolveCraft(art, variant = "cutout") else null
    Box(Modifier.size(72.dp, 48.dp).plate(Republic.Raised, Republic.SmallPlate), contentAlignment = Alignment.Center) {
        when {
            craftArt != null -> Artwork(craftArt.id, Modifier.fillMaxSize().padding(3.dp), variant = craftArt.variant, contentScale = ContentScale.Fit)
            !craft && art != null && hasArtwork(art, variant = "thumbnail") -> Artwork(art, Modifier.fillMaxSize(), variant = "thumbnail")
            else -> Icon(if (craft) Glyphs.Bolt else Glyphs.Ship, null, Modifier.size(20.dp), tint = Os.quiet)
        }
    }
}

/** The world a line is about, small and with the same cut corner. */
@Composable
internal fun PlaceThumb(world: WorldState, place: EntityId?) = Box(Modifier.size(72.dp, 48.dp).plate(Republic.Raised, Republic.SmallPlate), contentAlignment = Alignment.Center) { PlaceBackdrop(world.placeArt(place), Republic.Metal) }

/** A sign on the same ground and in the same width as the pictures beside which it stands. */
@Composable
internal fun SignThumb(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color = Os.action) = Box(Modifier.size(72.dp, 48.dp).plate(Republic.Raised, Republic.SmallPlate), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), tint = tint) }

/** Queue and free slips first, then the catalog. One list for ships, one for squadrons, never mixed. */
@Composable
internal fun ShipyardFile(world: WorldState, yard: Shipyard, model: CampaignViewModel, open: (Detail) -> Unit) {
    val active = world.activeOrdersAt(yard.id)
    val queued = world.queuedOrdersAt(yard.id)
    val mandate = world.canCommission(world.playerId, yard)
    val supervisor = world.people.first { it.id == yard.supervisorId }
    var shipOrder by remember { mutableStateOf<Hull?>(null) }
    var craftOrder by remember { mutableStateOf<SquadronSpec?>(null) }
    var cancel by remember { mutableStateOf<BuildOrder?>(null) }
    var kind by rememberSaveable(yard.id.value) { mutableStateOf("Schiffe") }
    var query by rememberSaveable(yard.id.value) { mutableStateOf("") }
    var sort by rememberSaveable(yard.id.value) { mutableStateOf("Preis") }
    val free = (yard.slots - active.size).coerceAtLeast(0)

    val showpiece = active.firstOrNull { it.squadronClassId == null }?.let { shipyardOrderDisplay(world, it).artwork }
    Stage("Orbitalwerft · ${world.system(yard.systemId).name}", yard.name, Modifier.bleed(top = 16.dp), "Leitung ${supervisor.name}", height = 196.dp,
        marks = world.factions.firstOrNull { it.id == yard.factionId }?.let { side -> { FactionBadge(side.allegiance) } },
        media = { if (active.any { it.repairOf != null }) SceneBackdrop(SceneArt.Dockyard, world.placeArt(yard.systemId), Republic.Metal) else if (showpiece != null) ShipBackdrop(world, yard.systemId, showpiece) else PlaceBackdrop(world.placeArt(yard.systemId), Republic.Metal) })
    when {
        active.isEmpty() && queued.isEmpty() -> StateMark("Werftplatz frei", Os.good, Glyphs.Check)
        active.any { it.repairOf != null } -> StateMark("Reparatur läuft", Os.action, Glyphs.Construction)
        else -> StateMark(if (free > 0) "Fertigung läuft, noch Platz frei" else "Fertigung läuft, alle Plätze belegt", if (free > 0) Os.good else Os.action, Glyphs.Construction)
    }
    KeyFigures(listOf(
        Triple(if (free == 1) "Platz frei" else "Plätze frei", "$free von ${yard.slots}", if (free > 0) Os.good else Os.warning),
        Triple("in Warteschlange", "${queued.size} von ${(yard.maxQueue - yard.slots).coerceAtLeast(0)}", Os.text),
        Triple("Credits", number(world.account.balance.credits), Os.text),
    ), Modifier.testTag("yard_figures"))
    if (!mandate) Caption("Dein Amt darf hier keine Aufträge erteilen. Die Akte ist zur Einsicht offen.")

    if (active.isEmpty() && queued.isEmpty()) Caption("Kein Auftrag in Arbeit.")
    else Column { (active + queued).forEach { job -> JobRow(world, job, mandate, model) { cancel = job } } }

    if (mandate && active.isNotEmpty()) TimeJump(world, model, TimeTargets.Kind.COMPLETION)

    SubNavigation(listOf("Schiffe", "Staffeln"), kind, { kind = it; query = "" })
    val allegiance = world.factions.firstOrNull { it.id == yard.factionId }?.allegiance
    ListTools(query, { query = it.take(40) }, if (kind == "Schiffe") "Klasse oder Rolle" else "Staffel oder Rolle", emptyList(), "", {}, listOf("Preis", "Bauzeit", "Name"), sort, { sort = it })
    if (kind == "Schiffe") {
        val hulls = NavalCatalog.filter(world, yard, query = query, onlyPermitted = true).let { list ->
            when (sort) { "Bauzeit" -> list.sortedBy { it.buildHours }; "Name" -> list.sortedBy { it.name }; else -> list.sortedBy { it.cost.credits } } }
        if (hulls.isEmpty()) Caption("Keine freigegebene Klasse passt zu „$query“.")
        Column {
            hulls.forEach { hull ->
                val quote = Rules.commission(world, world.playerId, yard.id, hull.id)
                val fleetCount = world.ships.count { it.hullId == hull.id && world.fleet(it.fleetId).factionId == yard.factionId }
                OsRow(hull.name, "${WeaponCatalog.of(hull.id).role.label} · $fleetCount im Dienst\n${duration(hull.buildHours.toLong())} · ${number(hull.cost.alloy)} Legierung",
                    Modifier.testTag("quick_order_${hull.id.value}"), value = "${number(hull.cost.credits)} Cr", state = quote.word(), tint = quote.tint(), lead = { ClassThumb(hull.artwork) }) { shipOrder = hull }
            }
        }
    } else {
        val crafts = SquadronCatalog.specs.values.filter { (world.rules.mode == GameMode.CREATIVE || it.allegiance == allegiance) && (query.isBlank() || "${it.name} ${it.role}".contains(query.trim(), true)) }
            .let { list -> when (sort) { "Bauzeit" -> list.sortedBy { it.buildHours }; "Name" -> list.sortedBy { it.name }; else -> list.sortedBy { it.cost.credits } } }
        if (crafts.isEmpty()) Caption("Keine Staffel passt zu „$query“.")
        Column {
            crafts.forEach { spec ->
                val quote = MilitaryRules.buildSquadron(world, world.playerId, yard.id, spec.id)
                OsRow(spec.name, "${spec.role}\n${spec.maxStrength} Maschinen · ${duration(spec.buildHours.toLong())} · ${number(spec.cost.alloy)} Leg.",
                    Modifier.testTag("quick_craft_${spec.id.value}"), value = "${number(spec.cost.credits)} Cr", state = if (quote is Quote.Blocked && quote.reason == Rejection.ERA_LOCKED) spec.eraLabel else quote.word(), tint = quote.tint(),
                    lead = { ClassThumb(spec.artwork, craft = true) }) { craftOrder = spec }
            }
        }
    }
    FileLink("Dienstkonto", "Bestand, Zuweisungen und Buchungen", Glyphs.AccountBalance) { open(Detail(DetailKind.LEDGER)) }
    RepublicRow("Werftleitung · ${supervisor.name}", supervisor.duty, leading = { PersonPortrait(world, supervisor.id, 42) },
        onClick = { open(Detail(DetailKind.PERSON, supervisor.id)) }, trailing = { RowArrow() })
    Caption("Fertige Schiffe gehen an einen stationierten Verband vor Ort. Staffeln belegen freie Hangarplätze oder die lokale Basisreserve.")

    shipOrder?.let { hull ->
        SeriesSheet(world, model, "BAUAUFTRAG · ${yard.name.uppercase()}", "${hull.name}-Klasse", "Bauauftrag verbindlich erteilen", hull.cost, { shipOrder = null },
            { id, actor, count -> BulkOrder.Ships(id, actor, yard.id, hull.id, count) }) {
            if (hasArtwork(hull.artwork, variant = "cutout")) Artwork(hull.artwork, Modifier.fillMaxWidth().height(96.dp), variant = "cutout")
            Caption("${hull.specification} · Bauzeit ${duration(hull.buildHours.toLong())} je Schiff")
            TextButton({ shipOrder = null; open(Detail(DetailKind.BUILD, yard.id, hull.id)) }, Modifier.testTag("series_file")) { Text("Datenblatt öffnen") }
        }
    }
    craftOrder?.let { spec ->
        SeriesSheet(world, model, "STAFFELFERTIGUNG · ${yard.name.uppercase()}", spec.name, "Staffelauftrag erteilen", spec.cost, { craftOrder = null },
            { id, actor, count -> BulkOrder.Squadrons(id, actor, yard.id, spec.id, count) }) {
            Caption("${spec.role} · ${spec.maxStrength} Maschinen · ${spec.hangarSlots} ${if (spec.hangarSlots == 1) "Hangarplatz" else "Hangarplätze"} je Staffel · ${spec.eraLabel}")
        }
    }
    cancel?.let { job ->
        val refund = NavalRules.cancelRefund(world, world.playerId, job.id)
        PremiumDecisionSheet("STORNIERUNG · ${yard.name.uppercase()}", "${shipyardOrderDisplay(world, job).name} stornieren", { cancel = null }, "Auftrag stornieren",
            { model.submitNaval({ cancel = null }) { id, actor -> Order.CancelBuild(id, actor, job.id) } },
            refund is Quote.Available && !model.busy, (refund as? Quote.Blocked)?.let { rejectionText(it.reason) }, confirmIcon = Glyphs.Close, destructive = true) {
            Caption(if (job.status == OrderStatus.QUEUED) "Noch nicht begonnen: Die reservierten Mittel kommen vollständig zurück." else "Bereits begonnen: 60 % der Mittel für die verbleibende Bauzeit kommen zurück.")
            if (refund is Quote.Available) FactLine("Erstattung", refund.value.label().ifBlank { "keine" }, tint = Os.good)
        }
    }
}

private fun Quote<BuildPlan>.word() = when (this) {
    is Quote.Available -> if (value.queued) "Warteschlange" else "Sofort"
    is Quote.Blocked -> when (reason) {
        Rejection.INSUFFICIENT_RESOURCES -> "Mittel fehlen"; Rejection.QUEUE_FULL, Rejection.YARD_OCCUPIED -> "Werft voll"; Rejection.AUTHORITY -> "Kein Mandat"
        Rejection.MANDATE_LIMIT -> "Über Limit"; Rejection.ERA_LOCKED -> "Noch nicht"; else -> "Gesperrt"
    }
}

private fun Quote<BuildPlan>.tint() = if (this is Quote.Available) Os.good else if ((this as Quote.Blocked).reason in setOf(Rejection.AUTHORITY, Rejection.ERA_LOCKED)) Os.locked else Os.warning

@Composable
private fun JobRow(world: WorldState, job: BuildOrder, mandate: Boolean, model: CampaignViewModel, cancel: () -> Unit) {
    val display = shipyardOrderDisplay(world, job)
    val working = job.status == OrderStatus.ACTIVE
    val progress = if (working) ((world.hour - job.startHour).toFloat() / (job.readyHour - job.startHour).coerceAtLeast(1L)).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth().testTag("job_${job.id.value}").padding(vertical = Os.s), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
            ClassThumb(display.artwork, craft = job.squadronClassId != null)
            Column(Modifier.weight(1f)) {
                Text(display.name, style = MaterialTheme.typography.titleSmall, color = Os.text)
                Text(when {
                    !working -> "Wartet · Bauzeit ${duration(job.totalHours.toLong())}" + if (job.priority > 0) " · Vorrang ${job.priority}" else ""
                    job.repairOf != null -> "Reparatur bis ${timestamp(job.readyHour)}"
                    else -> "Fertig ${timestamp(job.readyHour)} · noch ${duration(job.readyHour - world.hour)}"
                }, style = Os.note, color = Os.quiet)
            }
            if (working) Text("${(progress * 100).toInt()} %", style = MaterialTheme.typography.titleSmall, color = Os.action)
            if (mandate && !working) PremiumIconButton(Glyphs.ExpandLess, "Vorziehen", { model.submitNaval({}) { id, actor -> Order.PrioritizeBuild(id, actor, job.id, (job.priority + 10).coerceAtMost(100)) } })
            if (mandate) PremiumIconButton(Glyphs.Close, "Stornieren", cancel)
        }
        if (working) RepublicProgressBar(progress, color = Os.action, height = 4.dp)
    }
    RepublicHairline()
}

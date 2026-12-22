package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.app.art.hasArtwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** The picture of a system, if the game has one. */
internal fun WorldState.placeArt(id: EntityId?): AssetId? = id?.let { systemsById[it]?.artwork ?: AssetId(it.value) }

/** The side the player lives on decides the color of everything that can be touched. Jedi and civilians keep their own quiet tone. */
internal fun WorldState.accent(): Accent {
    val track = primaryRank(playerId)?.track
    return when {
        allegianceOf(player) == Allegiance.SEPARATIST -> Accent.SEPARATIST
        allegianceOf(player) == Allegiance.NEUTRAL -> Accent.CIVIL
        track == ServiceTrack.JEDI && responsibilities(playerId).none { it.military } -> Accent.JEDI
        track == ServiceTrack.CIVIL || track == ServiceTrack.CORPORATE || track == ServiceTrack.WORK -> Accent.CIVIL
        else -> Accent.REPUBLIC
    }
}

/** What is waiting in this campaign, in one sentence. Read from the same agenda that orders the page Today, nothing is made up for the menu. */
internal fun WorldState.situationLine(): String {
    val letters = chats.count { !it.muted && !it.archived && it.unread > 0 }
    val main = when (Agenda.of(this).first()) {
        Agenda.Matter.BATTLE -> "Raumgefecht über ${tactical?.let { system(it.systemId).name }}, angehalten."
        Agenda.Matter.GROUND -> Agenda.ground(this)?.let { if (ground != null) "Bodengefecht auf ${system(it.systemId).name}, angehalten." else "Deine Truppen auf ${system(it.systemId).name} werden angegriffen." }.orEmpty()
        Agenda.Matter.CAPTIVITY -> "In Gefangenschaft."
        Agenda.Matter.JOURNEY -> journeys.find { it.personId == playerId }?.let { "Unterwegs nach ${system(it.legs.last()).name}, noch ${duration(it.arrivalHour - hour)}." }.orEmpty()
        Agenda.Matter.FIRST_DAY -> servicePlan.firstDay?.let { peopleById[it.personId] }?.let { "Erster Diensttag mit ${it.name}." }.orEmpty()
        Agenda.Matter.DUTY -> DutyDesk.current(this)?.let { job -> "Auftrag läuft: ${job.title}" + (job.step?.let { ", Schritt ${job.done + 1} von ${job.steps.size}." } ?: ".") }.orEmpty()
        Agenda.Matter.ENCOUNTER -> "Jemand möchte dich sprechen."
        Agenda.Matter.AFFAIR -> AffairDesk.waiting(this)?.let { "${it.kind.label}: ${peopleById[it.personId]?.name} wartet auf eine Antwort." }.orEmpty()
        Agenda.Matter.TALE -> TaleDesk.waiting(this)?.let { "${it.kind.label}: ${TaleDesk.page(this, it).title}." }.orEmpty()
        Agenda.Matter.COUNCIL -> "Der Ausschuss wartet auf deine Entscheidung."
        Agenda.Matter.COMMISSION -> "Dir liegt ein militärisches Mandat vor."
        Agenda.Matter.OFFER -> DutyDesk.current(this)?.let { "Neues Dienstangebot: ${it.title}." }.orEmpty()
        Agenda.Matter.SITUATION -> jointOperations.firstOrNull { it.open && it.commanderId == playerId }?.let { "${it.name}: ${it.phase.label}." } ?: "Nichts Dringendes wartet."
    }
    return listOfNotNull(main.ifBlank { null }, when (letters) { 0 -> null; 1 -> "Eine Unterhaltung ist ungelesen."; else -> "$letters Unterhaltungen sind ungelesen." }).joinToString(" ")
}

/** The line of a save: who, with which rank and post, where, and the last mission that was really carried out. */
internal class SaveLine(val name: String, val rank: String, val place: String, val mission: String?, val art: AssetId?) {
    companion object {
        fun of(w: WorldState): SaveLine {
            val post = w.activePositionsOf(w.playerId).firstOrNull()?.name ?: w.player.duty
            val rank = w.primaryRank(w.playerId)?.name?.takeUnless { post.startsWith(it, true) }
            val operation = w.jointOperations.filter { it.commanderId == w.playerId }.maxByOrNull { it.startHour }
            return SaveLine(w.player.name, listOfNotNull(rank, post.ifBlank { null }).joinToString(" · "),
                if (w.travelling(w.playerId)) "Auf Reisen" else w.system(w.player.locationId).name,
                operation?.let { if (it.open) "Läuft: ${it.name}" else "Zuletzt: ${it.name}" } ?: w.service.active?.let { "Auftrag: ${it.title}" }, w.placeArt(w.player.locationId))
        }
    }
}

/** Picture of a world behind a title. Without a picture a quiet horizon in the color of the side takes its place, never somebody else's world. */
@Composable
internal fun BoxScope.PlaceBackdrop(art: AssetId?, accent: Color, alignment: Alignment = Alignment.Center) {
    if (art != null && hasArtwork(art)) Artwork(art, Modifier.matchParentSize(), alignment = alignment)
    else Box(Modifier.matchParentSize().drawWithCache {
        val dusk = Brush.radialGradient(listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.06f), Color.Transparent), Offset(size.width * 0.7f, size.height * 1.25f), size.width * 0.85f)
        onDrawBehind { drawRect(Republic.Base); drawRect(dusk); drawCircle(accent.copy(alpha = 0.28f), size.width * 0.8f, Offset(size.width * 0.7f, size.height * 1.25f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) }
    })
}

/** The world a page already shows in its header. Cards below do not repeat it. */
internal val LocalPagePlace = compositionLocalOf<EntityId?> { null }

/** The own page shows where the person comes from, or the own room while they are at home. Never the same picture as the page Today. */
private fun WorldState.ownArt(): AssetId? = placeArt(player.origin.takeIf { it != player.locationId })?.takeIf { it.value != "" && player.origin != player.locationId }
    ?: PersonalQuarters.current(this, playerId)?.let { roomArt(it.kind) } ?: placeArt(player.locationId)

@Composable
internal fun BoxScope.OwnBackdrop(world: WorldState) {
    val home = world.ownArt()?.takeIf { hasArtwork(it) }
    PlaceBackdrop(home ?: PersonalQuarters.current(world, world.playerId)?.let { roomArt(it.kind) }, allegianceColor(world.allegianceOf(world.player)))
}

/** Behind another person: the ship they lead, the world they come from, or the one where they are. The own whereabouts are not shown a second time. */
@Composable
internal fun BoxScope.PersonBackdrop(world: WorldState, person: Person, place: EntityId?) {
    val ship = world.ships.firstOrNull { it.commanderId == person.id }?.let { world.hull(it.hullId).artwork }?.takeIf { hasArtwork(it) }
    val art = ship ?: world.placeArt(person.origin.takeIf { it != world.player.locationId })?.takeIf { hasArtwork(it) } ?: world.placeArt(place.takeIf { it != world.player.locationId || person.id == world.playerId })
    PlaceBackdrop(art, allegianceColor(world.allegianceOf(person)))
}

/** The command shows its situation room, a separatist one its flagship. The world of the fleet belongs to the page Today. */
@Composable
internal fun BoxScope.CommandBackdrop(world: WorldState) {
    val tint = allegianceColor(world.allegianceOf(world.player))
    val room = AssetId("scene.quarters-command")
    val ship = world.fleets.firstOrNull { world.attended(it) }?.let { world.flagshipHull(it)?.artwork }
    // A naval officer commands from the bridge. The room with the map belongs to everybody else, and separatists see their own ship.
    val navy = world.primaryRank(world.playerId)?.track == ServiceTrack.NAVY && hasArtwork(SceneArt.Bridge)
    val art = if (world.allegianceOf(world.player) != Allegiance.REPUBLIC) ship else if (navy) SceneArt.Bridge else if (world.ownArt() != room) room else ship
    // Bright lamps stay behind the title.
    Box(Modifier.matchParentSize().alpha(0.72f)) { PlaceBackdrop(art, tint) }
}

/** A ship above the world where it is. Both pictures are the ones of the game, nothing is drawn over them. */
@Composable
internal fun BoxScope.ShipBackdrop(world: WorldState, place: EntityId?, ship: AssetId?) {
    val art = world.placeArt(place.takeUnless { it != null && it == LocalPagePlace.current })
    if (art != null && hasArtwork(art)) Artwork(art, Modifier.matchParentSize().alpha(0.5f), alignment = Alignment.TopCenter)
    else PlaceBackdrop(null, Republic.Blue)
    if (ship != null && hasArtwork(ship, variant = "cutout"))
        Artwork(ship, Modifier.matchParentSize().padding(start = 54.dp, end = 12.dp, top = 18.dp, bottom = 92.dp), variant = "cutout", contentScale = ContentScale.Fit, alignment = Alignment.CenterEnd)
}

/** The fleet that matters on a page: where it is, who leads it, what it is doing and in which state. The whole card opens the file. */
@Composable
internal fun FleetBanner(world: WorldState, fleet: Fleet, modifier: Modifier = Modifier, height: Dp = 176.dp, open: (Detail) -> Unit) {
    val ships = world.shipsByFleet[fleet.id].orEmpty()
    val mission = world.missions.lastOrNull { it.fleetId == fleet.id && it.status == MissionStatus.ACTIVE }
    val fighting = world.inBattle(fleet)
    val ready = if (ships.isEmpty()) 0 else ships.sumOf { it.readiness } / ships.size
    Box(modifier.fillMaxWidth().plate(Republic.Base).clickable(role = Role.Button) { open(Detail(DetailKind.FLEET, fleet.id)) }.testTag("fleet_card_${fleet.id.value}")) {
        Box(Modifier.matchParentSize()) { ShipBackdrop(world, fleet.systemId, world.flagshipHull(fleet)?.artwork) }
        Box(Modifier.matchParentSize().veil(0.92f))
        Column(Modifier.heightIn(min = height).padding(Os.l), verticalArrangement = Arrangement.Bottom) {
            Spacer(Modifier.height(64.dp))
            Overline(if (fighting) "Im Gefecht · ${world.system(fleet.systemId).name}" else world.location(fleet), if (fighting) Os.danger else Republic.Metal)
            Text(fleet.name, style = MaterialTheme.typography.headlineSmall, color = Os.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(world.fleetCommander(fleet)?.name?.takeIf { world.fleetCommander(fleet)?.id != world.playerId }, if (ships.size == 1) "1 Schiff" else "${ships.size} Schiffe",
                mission?.let { "${it.kind.label} ${world.system(it.targetSystemId).name}, seit ${duration((world.hour - it.startHour).coerceAtLeast(1))}" } ?: fleet.voyage?.let { "Ankunft in ${duration(it.arrivalHour - world.hour)}" } ?: if (fighting) null else "Kein Auftrag").joinToString(" · "),
                style = Os.body, color = Os.quiet)
            if (ships.isNotEmpty()) Row(Modifier.padding(top = Os.s), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.l)) {
                GaugeLine("bereit", ready, Modifier.weight(1f)); GaugeLine("Hülle", ships.sumOf { it.condition } / ships.size, Modifier.weight(1f)); GaugeLine("Vorrat", ships.minOf { it.stock }, Modifier.weight(1f))
            }
        }
    }
}

/** Name, number and a thin bar. The number always stands beside the bar. */
@Composable
internal fun GaugeLine(label: String, value: Int, modifier: Modifier = Modifier) = Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row { Text(label, Modifier.weight(1f), style = Os.note, color = Os.quiet, maxLines = 1); Text("$value %", style = MaterialTheme.typography.labelMedium, color = Os.condition(value)) }
    Gauge(value, Modifier.fillMaxWidth())
}

/** Who has the say here. Property, troops, orbit and blockade are four different things and stand on four lines. */
@Composable
internal fun Control(world: WorldState, system: StarSystem, model: ascendancy.app.CampaignViewModel? = null, open: (Detail) -> Unit = {}) {
    val control = remember(world, system.id) { SystemControl.of(world, system.id) }
    fun side(id: EntityId?) = world.factions.find { it.id == id }
    Column(Modifier.fillMaxWidth().plate().padding(horizontal = Os.l, vertical = Os.s).testTag("control")) {
        ControlLine("Gehört zu", side(control.owner)?.name ?: "niemandem", allegianceColor(side(control.owner)?.allegiance ?: Allegiance.NEUTRAL))
        ControlLine("Am Boden", (side(control.ground)?.name ?: "niemand") + if (control.occupied) " · besetzt" else "", allegianceColor(side(control.ground)?.allegiance ?: Allegiance.NEUTRAL))
        ControlLine("Im Orbit", when (control.orbit) { SystemControl.Orbit.NOBODY -> "keine Kriegsschiffe"; SystemControl.Orbit.CONTESTED -> "umkämpft"; else -> side(control.orbitSide)?.name.orEmpty() },
            when (control.orbit) { SystemControl.Orbit.NOBODY -> Os.quiet; SystemControl.Orbit.CONTESTED -> Os.danger; else -> allegianceColor(side(control.orbitSide)?.allegiance ?: Allegiance.NEUTRAL) })
        ControlLine("Verkehr", control.blockedSince?.let { "gesperrt seit ${galacticDate(it)}" } ?: "frei", if (control.blockedSince != null) Os.danger else Os.good)
        ControlLine("Garnison", if (control.garrison == 0) (if (control.wanted == 0) "keine" else "keine, Soll ${control.wanted} Trupps") else "${number(control.garrison.toLong())} Personen" + if (control.wanted > 0) " · ${control.squads} von ${control.wanted} Trupps" else "",
            if (control.wanted == 0) Os.quiet else if (control.squads * 2 < control.wanted) Os.danger else if (control.squads < control.wanted) Os.warning else Os.good)
        if (control.invaders > 0) ControlLine("Gegner am Boden", "${number(control.invaders.toLong())} Personen", Os.danger)
        // Why this number, so that nobody has to guess what the world needs.
        val reasons = remember(world, system.id) { Defence.reasons(world, system) }
        if (reasons.isNotEmpty()) Text("Soll: " + reasons.joinToString { "${it.label} ${if (it.squads > 0 && it != reasons.first()) "+" else ""}${it.squads}".replace("-", "−") }, Modifier.padding(vertical = Os.xs), style = Os.note, color = Os.quiet)
        if (model != null) {
            val garrison = Defence.of(world, system.id)
            when {
                garrison != null && world.canCommandGround(world.playerId, garrison) -> SecondaryAction("Garnison öffnen und ausbilden", { open(Detail(DetailKind.FORMATION, garrison.id)) }, Modifier.fillMaxWidth().testTag("garrison_open"), Glyphs.Flag)
                MilitaryRules.raiseGarrison(world, world.playerId, system.id) == null -> SecondaryAction("Garnison aufstellen", { model.submit { id, actor -> MilitaryOrder.RaiseGarrison(id, actor, system.id) } }, Modifier.fillMaxWidth().testTag("garrison_raise"), Glyphs.Flag, enabled = !model.busy)
            }
        }
    }
}

@Composable
private fun ControlLine(label: String, value: String, tint: Color) = Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Os.m)) {
    Text(label, Modifier.weight(0.8f), style = Os.body, color = Os.quiet)
    Box(Modifier.size(width = 3.dp, height = 14.dp).background(tint))
    Text(value, Modifier.weight(1.4f), style = MaterialTheme.typography.titleSmall, color = Os.text)
}

package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

private fun WorldState.task(command: SectorCommand): Pair<String, androidx.compose.ui.graphics.Color> = when {
    command.help != null -> "Hilfe nötig" to Os.warning
    command.campaign != null -> command.campaign!!.kind.label to if (command.campaign!!.kind == CampaignKind.PATROL) Os.quiet else Os.action
    hour < command.restUntil -> "frischt auf" to Os.quiet
    else -> "bereit" to Os.good
}

/** The officers of the own side who lead a command themselves. What they are doing, not what they should do. */
@Composable
internal fun AlliedCommands(world: WorldState, open: (Detail) -> Unit) {
    val commands = world.commands.filter { world.independent(it) && world.organizationsById[it.organizationId]?.factionId == world.player.factionId }
    if (commands.isEmpty()) return
    val mine = commands.any { c -> world.fleets.any { it.organizationId == c.organizationId && world.canCommand(world.playerId, it) } }
    Column(Modifier.testTag("allied_commands")) {
        OsSection(if (mine) "Unterstellte Kommandos" else "Verbündete Kommandos", note = "${commands.size}")
        Caption(ChatDesk.front(world))
        commands.forEach { command ->
            val fleets = world.fleets.filter { it.organizationId == command.organizationId }
            val ships = fleets.sumOf { world.shipsByFleet[it.id].orEmpty().size }
            val leader = world.leaderOf(command)
            val (word, tint) = world.task(command)
            OsRow(command.name, (leader?.name ?: "Kommando unbesetzt") + "\n" + (command.campaign?.let { "${it.kind.label} ${world.system(it.target).name}" } ?: "Basis ${world.system(command.home).name}"),
                Modifier.testTag("command_${command.id.value}"), value = if (ships == 1) "1 Schiff" else "$ships Schiffe", state = word, tint = tint,
                lead = { if (leader != null) PersonPortrait(world, leader.id, 40) else Icon(Glyphs.Flag, null, tint = Os.quiet) }) { open(Detail(DetailKind.ORGANIZATION, command.organizationId)) }
        }
    }
}

/** On the file of an organization: the command behind it, its operation and what became of the last ones. */
@Composable
internal fun CommandFacts(world: WorldState, organization: Organization, open: (Detail) -> Unit) {
    val command = world.commandOf(organization.id)?.takeIf { world.independent(it) } ?: return
    val own = organization.factionId == world.player.factionId
    val leader = world.leaderOf(command)
    Column(Modifier.testTag("command_facts")) {
        RepublicSectionHeader("Eigenes Kommando")
        // Nobody knows the books and plans of the enemy. What they did is known to everybody.
        if (own) {
            FactLine("Lage", world.task(command).first, tint = world.task(command).second)
            FactLine("Einsatz", command.campaign?.let { "${it.kind.label} ${world.system(it.target).name}, seit ${timestamp(it.startHour)}" } ?: "keiner")
            FactLine("Tageszuweisung", "${number(WarDesk.income(world, command).credits)} Cr")
        }
        FactLine("Basis", world.system(command.home).name)
        val last = world.operations.filter { it.commandId == command.id && it.kind != CampaignKind.PATROL }.takeLast(4).asReversed()
        last.forEach { record -> FileLink(record.note, "${record.kind.label} · ${timestamp(record.startHour).substringBefore(" ·")} bis ${timestamp(record.endHour).substringBefore(" ·")}", Glyphs.Flag) { open(Detail(DetailKind.SYSTEM, record.target)) } }
        if (own && leader != null && ChatDesk.reachable(world, leader.id)) SecondaryAction("${leader.name} schreiben", { open(Detail(DetailKind.CHAT, Chats.direct(leader.id))) }, Modifier.fillMaxWidth().testTag("command_write"), Glyphs.Article)
        Caption(if (own) "Dieses Kommando entscheidet selbst. Ein Befehl von dir an einen seiner Verbände gilt, bis du ihn aufhebst." else "Nach Meldungen des HoloNet. Pläne und Bestände des Gegners sind nicht bekannt.")
    }
}

/** A blocked orbit and what it means for this world. */
@Composable
internal fun BlockadeNote(world: WorldState, system: StarSystem) {
    val since = world.blockades[system.id] ?: return
    val yard = world.shipyards.any { it.systemId == system.id }
    Caption("Orbit gesperrt seit ${timestamp(since)}. ${if (yard) "Die Werft arbeitet nicht, " else ""}${if (yard) "" else "Es "}kommt kein Nachschub, und das System bringt keine Einnahmen.", color = Os.danger, modifier = Modifier.testTag("blockade_note"))
}

/**
 * The short briefing of the day: the situation, what presses, what was done without the player, and what comes next.
 * It only repeats what can be read elsewhere, one touch away.
 */
@Composable
internal fun DailyBrief(world: WorldState, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) {
    val state = holoState(world)
    val fleets = world.fleets.filter { world.attended(it) && world.shipsByFleet[it.id].orEmpty().isNotEmpty() }
    val urgent = HoloDesk.visible(world, state.service).filter { it.urgent && HoloDesk.unread(world, it) }.take(2)
    val letters = world.chats.filter { !it.muted && !it.archived && it.unread > 0 }.sortedByDescending { it.last?.hour ?: 0L }
    val done = remember(world.fleets, world.hour / 24) { buildList {
        for (fleet in fleets) fleet.supply?.takeIf { world.hour - it.hour < 24 && it.delivered.total + it.serviced + it.repaired > 0 }?.let { note ->
            add("${fleet.name}: " + listOfNotNull(note.delivered.total.takeIf { it > 0 }?.let { "${number(it.toLong())} Einheiten Nachschub" }, note.serviced.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Staffel" else "Staffeln"} versorgt" },
                note.repaired.takeIf { it > 0 }?.let { "$it Punkte Wartung" }).joinToString(", ")) }
    } }
    Column(Modifier.testTag("daily_brief")) {
        RepublicSectionHeader("Tagesbriefing", trailing = { TextButton({ go(Destination.HOLONET) }, Modifier.testTag("brief_all")) { Text(if (state.badge == 0) "Öffnen" else "${state.badge} neu") } })
        if (world.hour < GalacticCalendar.DAY) AssignmentRows(world, world.playerId, open)
        letters.take(2).forEach { chat ->
            val author = chat.last?.author?.let { world.peopleById[it] }
            OsRow(chat.name, chat.last?.text.orEmpty(), Modifier.testTag("brief_chat_${chat.id.value}"), state = if (chat.last?.proposal?.state == ProposalState.OPEN) "Antwort nötig" else "${chat.unread} neu", tint = Os.action,
                lead = { author?.let { PersonPortrait(world, it.id, 40) } }) { open(Detail(DetailKind.CHAT, chat.id)) }
        }
        urgent.forEach { item -> OsRow(item.title, "${item.category.label} · ${timestamp(item.hour)}", state = "Dringend", tint = Os.danger, lead = { Icon(Glyphs.WarningAmber, null, tint = Os.danger) }) {
            model.desk { HoloDesk.read(it, item) }; item.reports.firstOrNull()?.let { id -> model.markDispatchRead(id); open(Detail(DetailKind.REPORT, id)) } } }
        state.news.firstOrNull()?.let { item -> OsRow(item.title, item.lines.lastOrNull() ?: "${item.category.label} · ${timestamp(item.hour)}", Modifier.testTag("brief_news"), lead = { Icon(Glyphs.Public, null, tint = Os.quiet) }) {
            item.events.lastOrNull()?.let { open(Detail(DetailKind.EVENT, it)) } } }
        if (done.isNotEmpty()) Column(Modifier.padding(top = 10.dp).testTag("brief_done")) {
            Text("Heute ohne dich erledigt", style = Os.note, color = Os.faint)
            done.take(3).forEach { Text(it, Modifier.padding(vertical = 2.dp), style = Os.body, color = Os.quiet) }
        }
    }
}

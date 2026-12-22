package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.model.assignment.AssignmentStatus
import ascendancy.model.assignment.statusIn
import ascendancy.simulation.ChatDesk
import ascendancy.simulation.PersonalQuarters
import ascendancy.simulation.SocietyOrder

@Composable
internal fun AssignmentRows(world: WorldState, subject: EntityId, open: (Detail) -> Unit, document: Boolean = true) {
    val assignments = world.officialAssignments.filter { subject == it.playerId || subject == it.companionId }
    if (assignments.isEmpty()) return
    OsSection("Offizielle Zuteilung")
    assignments.forEach { assignment ->
        val other = if (subject == assignment.playerId) assignment.companionId else assignment.playerId
        val person = world.peopleById[other] ?: return@forEach
        val state = when (assignment.statusIn(world)) {
            AssignmentStatus.ACTIVE -> "Aktiv"
            AssignmentStatus.COMPLETED -> "Abgeschlossen"
            AssignmentStatus.TRANSFERRED -> "Versetzt"
            AssignmentStatus.TERMINATED -> "Beendet"
        }
        OsRow(
            person.name, "${world.assignedRole(assignment)} · ${assignment.assigningInstitution} · Tag ${assignment.assignedDay + 1}",
            Modifier.testTag("official_assignment"), state = state, lead = { PersonPortrait(world, other, 40) },
        ) { open(Detail(DetailKind.PERSON, other)) }
        // The document speaks to the player. In the file of the companion the bare facts are enough.
        if (document && subject == assignment.playerId) assignment.notes?.let { Caption(it) }
    }
}

@Composable
internal fun ScheduledMissionRows(world: WorldState, open: (Detail) -> Unit) {
    if (world.scheduledHoloMissions.isEmpty()) return
    OsSection("Geplante Flotteneinsätze")
    world.scheduledHoloMissions.sortedBy { it.hour }.forEach { mission ->
        OsRow("${mission.mission.label} · ${world.system(mission.systemId).name}",
            "${world.fleetsById[mission.fleetId]?.name ?: "Verband nicht mehr verfügbar"} · ${ChatDesk.moment(world, mission.hour)}",
            Modifier.testTag("planned_holo_mission"), lead = { Icon(Glyphs.Sensors, null, tint = Os.action) }) {
            open(Detail(DetailKind.CHAT, mission.chatId))
        }
    }
}

internal fun roomArt(kind: PersonalQuarters.Kind) = AssetId(when (kind) {
    PersonalQuarters.Kind.CABIN -> "scene.quarters-cabin"
    PersonalQuarters.Kind.JEDI -> "scene.quarters-jedi"
    PersonalQuarters.Kind.COMMAND -> "scene.quarters-command"
    PersonalQuarters.Kind.BARRACKS -> "scene.quarters-barracks"
    PersonalQuarters.Kind.CIVIL -> "scene.quarters-civil"
})

@Composable
internal fun QuartersFile(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val player = world.player
    val room = PersonalQuarters.current(world, player.id)
    if (room == null) {
        EmptyStatePanel(Glyphs.Badge, "Quartier nicht erreichbar", "Während einer zivilen Reise oder Gefangenschaft steht kein persönliches Quartier zur Verfügung.")
        return
    }
    val block = PersonalQuarters.restBlock(world, player.id)
    Column(Modifier.fillMaxWidth().testTag("quarters"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Stage(null, room.name, Modifier.fillMaxWidth(), world.system(player.locationId).name,
            height = 224.dp, media = {
                // Always a room, never the view from orbit. A cabin without its own picture shows the general one.
                Artwork(roomArt(room.kind), Modifier.matchParentSize())
            })
        KeyFigures(listOf(
            Triple("Stress", "${player.condition.stress} %", Os.text),
            Triple("Moral", "${player.condition.morale} %", Os.text),
        ))
        PrimaryAction("Ausruhen", { model.submit { id, actor -> SocietyOrder.Rest(id, actor) } },
            Modifier.fillMaxWidth().testTag("quarters_rest"), enabled = !model.busy && block == null)
        Caption(block?.let(::rejectionText) ?: "Erholung senkt den Stress um bis zu ${room.recovery} Punkte und hebt die Moral. Training und Erholung teilen sich eine Sperrfrist von 24 Spielstunden.")
        PlanPreview(world, open, 2)
        FileLink("Persönliche Nachrichten", "${world.chats.count { it.unread > 0 }} Unterhaltungen mit neuen Nachrichten", Glyphs.Article) {
            open(Detail(DetailKind.QUARTERS_CHATS))
        }
        FileLink("Training planen", "Fähigkeiten und verfügbare Übungen", Glyphs.TrendingUp) {
            open(Detail(DetailKind.PERSON, player.id, EntityId("tab.skills")))
        }
        val companion = world.peopleById[Encounters.companion]?.takeIf { it.id !in world.unmet }
        if (companion != null) {
            val present = world.together(player.id, companion.id)
            FileLink(companion.name, if (present) "Vor Ort · gemeinsame Aktivitäten" else "Personenakte und Möglichkeiten zur Kontaktaufnahme", Glyphs.Badge) {
                open(Detail(DetailKind.PERSON, companion.id, EntityId("tab.bonds")))
            }
        }
        ScheduledMissionRows(world, open)
    }
}

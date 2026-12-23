package ascendancy.model

import kotlinx.serialization.Serializable

/** Two people, the personal circle, or the staff of a command. Private and official conversations never share a chat. */
@Serializable
enum class ChatKind(val label: String) { DIRECT("Direkt"), CIRCLE("Freundeskreis"), STAFF("Führungsstab") }

/** What a message can ask the player to decide. Nothing happens before the player has confirmed it. */
@Serializable
enum class ProposalKind(val label: String) {
    MEETING("Verabredung"), SUPPLY("Versorgung"), REPAIR("Reparatur"), CREW("Besatzung"), MISSION("Einsatzbefehl"), REINFORCE("Bitte um Verstärkung"),
    /** Shared duty. Confirmed, it becomes an entry of the service plan through the same check as in the plan itself. */
    SERVICE("Gemeinsamer Dienst"),
    /** A task an officer wants to lead. Confirmed, it becomes the same order the staff page would give. */
    TASK("Vorschlag für einen Auftrag"),
}

@Serializable
enum class ProposalState(val label: String) { OPEN("Offen"), SCHEDULED("Eingeplant"), ACCEPTED("Bestätigt"), DECLINED("Abgelehnt"), EXPIRED("Verfallen"), REFUSED("Nicht möglich") }

@Serializable
data class ChatProposal(
    val kind: ProposalKind,
    val label: String,
    /** Fleet of a military proposal, person of a meeting. */
    val subject: EntityId,
    val target: EntityId? = null,
    val mission: MissionKind? = null,
    /** When a meeting takes place. */
    val hour: Long? = null,
    val state: ProposalState = ProposalState.OPEN,
    val untilHour: Long,
    val note: String? = null,
    val executeHour: Long? = null,
    val service: ServiceDateKind? = null,
    val focus: MentoringFocus? = null,
    val task: StaffTaskKind? = null,
    val approach: StaffApproach? = null,
    val leader: EntityId? = null,
    val activity: Leisure? = null,
)

@Serializable
data class ChatMessage(
    val id: Long,
    val hour: Long,
    val author: EntityId,
    val text: String,
    val proposal: ChatProposal? = null,
    /** The event, report or order this message refers to. Never a made-up one. */
    val causeId: EntityId? = null,
    /** The message this one answers, when others came in between or when it took some time. */
    val replyTo: Long? = null,
)

/** An answer on its way. The person writes it when they are able to, not at once. */
@Serializable
data class PendingReply(
    val author: EntityId, val dueHour: Long, val intent: String, val subject: String? = null, val messageId: Long,
    val executeHour: Long? = null, val actionBlock: String? = null,
)

/** A confirmed, time-bound mission, stored independently of the bounded chat history. */
@Serializable
data class ScheduledHoloMission(
    val id: EntityId,
    val chatId: EntityId,
    val messageId: Long,
    val fleetId: EntityId,
    val systemId: EntityId,
    val mission: MissionKind,
    val authorId: EntityId,
    val hour: Long,
)

@Serializable
data class Chat(
    val id: EntityId,
    val kind: ChatKind,
    val name: String,
    /** Everybody except the player. */
    val members: Set<EntityId>,
    val messages: List<ChatMessage> = emptyList(),
    val pending: List<PendingReply> = emptyList(),
    /** Id of the last message the player has seen. */
    val seen: Long = 0,
    val muted: Boolean = false,
    val archived: Boolean = false,
    /** Last time somebody wrote without being asked. Keeps the chat quiet. */
    val lastInitiative: Long = 0,
    /** Last day on which friendly or hurtful words changed the relationship. */
    val lastWeight: Long = -1,
    /** Last subject of the conversation, so that a short answer is understood. */
    val topic: String? = null,
    val subject: String? = null,
    val context: ChatContext = ChatContext(),
    /** Stays at the top of the list. */
    val pinned: Boolean = false,
    /** Older messages that are no longer kept. */
    val dropped: Int = 0,
) {
    val unread get() = messages.count { it.id > seen }
    val last get() = messages.lastOrNull()
}

/** What a conversation is about at the moment, so that "und dort?", "warum?" or "den zweiten" can be understood. */
@Serializable
data class ChatContext(
    val system: EntityId? = null, val person: EntityId? = null, val ship: EntityId? = null, val fleet: EntityId? = null, val operation: EntityId? = null,
    /** The other side has asked which of [options] was meant. The answer belongs to this intent. */
    val asked: String? = null, val options: List<EntityId> = emptyList(),
    /** How often somebody has asked to hear more about the same subject. */
    val depth: Int = 0, val hour: Long = 0,
    /** How many messages in a row have not been understood. */
    val misses: Int = 0,
    /** The small subject that is being talked about. */
    val theme: String? = null,
)

/** A private appointment both have agreed to. */
@Serializable
data class Rendezvous(val id: EntityId, val personId: EntityId, val hour: Long, val systemId: EntityId, val what: String, val chatId: EntityId,
    /** How often it has been put off. */
    val moves: Int = 0,
    /** What the two want to do. Null for an evening that was agreed on in a chat without saying more. */
    val activity: Leisure? = null)

/** How often people write without being asked. Urgent messages of the staff always arrive. */
@Serializable
enum class ChatPace(val label: String, val note: String) { RARE("Selten", "Höchstens eine Nachricht am Tag, nur aus gutem Grund."), NORMAL("Normal", "Höchstens zwei Nachrichten am Tag."), OFTEN("Öfter", "Bis zu drei Nachrichten am Tag.") }

/** How the player wants to be informed. Nothing here hides anything from the chronicle. */
@Serializable
data class HoloSettings(
    /** Everything before this hour counts as known. Set when an older campaign changes over, so that nothing floods in. */
    val since: Long = 0,
    val muted: Set<String> = emptySet(),
    val archived: Set<String> = emptySet(),
    val read: Set<String> = emptySet(),
    /** For each area: everything up to this hour has been read. */
    val readUntil: Map<String, Long> = emptyMap(),
    val pace: ChatPace = ChatPace.NORMAL,
    /** Between these hours nobody writes without being asked. Equal: no quiet time. */
    val quietFrom: Int = 22, val quietTo: Int = 7,
)

object Chats {
    const val MESSAGES = 120
    const val TEXT = 240
    const val MAX_SCHEDULED = 12
    val CIRCLE = EntityId("chat.group.circle")
    val STAFF = EntityId("chat.group.staff")
    fun direct(person: EntityId) = EntityId("chat.direct.${person.value.removePrefix("person.")}")
}

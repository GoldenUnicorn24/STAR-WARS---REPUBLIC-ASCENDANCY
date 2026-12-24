package ascendancy.simulation

import ascendancy.model.*

/** The two official areas of the HoloNet. The third one, the chats, has its own store. */
enum class HoloArea(val label: String) { SERVICE("Einsatzmeldungen"), NEWS("Galaktische Nachrichten") }

enum class HoloCategory(val label: String, val area: HoloArea) {
    BATTLE("Gefechte", HoloArea.SERVICE), FLEET("Flotte", HoloArea.SERVICE), PRODUCTION("Produktion", HoloArea.SERVICE), SUPPLY("Versorgung", HoloArea.SERVICE), STAFF("Dienst", HoloArea.SERVICE),
    FRONT("Front", HoloArea.NEWS), BLOCKADES("Blockaden", HoloArea.NEWS), PEOPLE("Personen", HoloArea.NEWS), ECONOMY("Wirtschaft", HoloArea.NEWS),
}

/**
 * One entry on the screen. Routine reports of one day are one entry with several [lines], urgent ones stand alone.
 * [sources] are the reports or events behind it, so nothing is lost by the grouping.
 */
data class HoloItem(
    val id: String, val hour: Long, val category: HoloCategory, val title: String, val lines: List<String>, val urgent: Boolean,
    val reports: List<EntityId> = emptyList(), val events: List<EntityId> = emptyList(), val systemId: EntityId? = null,
)

/** Sorts what has happened for the reader. It never changes anything and never adds anything: every line stands for a real report or event. */
object HoloDesk {
    private val ALARM = setOf(DispatchKind.BATTLE, DispatchKind.DISRUPTION, DispatchKind.GROUND_OP, DispatchKind.ENCOUNTER, DispatchKind.CUSTODY, DispatchKind.OPERATION)
    private fun DispatchKind.category() = when (this) {
        DispatchKind.BATTLE, DispatchKind.GROUND_OP, DispatchKind.DISRUPTION, DispatchKind.OPERATION -> HoloCategory.BATTLE
        DispatchKind.ORDER, DispatchKind.COMMISSIONED, DispatchKind.SQUADRON, DispatchKind.TRAINING -> HoloCategory.PRODUCTION
        DispatchKind.COMMERCE, DispatchKind.RELIEF -> HoloCategory.SUPPLY
        DispatchKind.BRIEFING, DispatchKind.ENCOUNTER, DispatchKind.ROUTINE, DispatchKind.CUSTODY -> HoloCategory.STAFF
        DispatchKind.NAVAL, DispatchKind.ARRIVAL, DispatchKind.DEPARTURE, DispatchKind.MISSION -> HoloCategory.FLEET
    }

    /** After three days an alarm is history. It keeps its own line but asks for nothing any more. */
    private const val FRESH = 72L
    private fun urgent(d: Dispatch) = d.kind in ALARM && d.detail?.let { "Gefechtsbefehl" in it || "Bodenbefehl" in it || "eingeschifft" in it || "ausgeschifft" in it || "versorgt" in it } != true ||
        d.detail?.let { "Versorgungsmangel" in it || "ohne Geleit" in it || "Kontrollverlust" in it } == true

    /** [text] turns a report into one line. The screen already knows how. */
    fun service(w: WorldState, text: (Dispatch) -> String): List<HoloItem> {
        val (single, routine) = w.dispatches.partition(::urgent)
        val alarms = single.map { HoloItem("report:${it.id.value}", it.hour, it.kind.category(), text(it), emptyList(), w.hour - it.hour <= FRESH, listOf(it.id), systemId = it.systemId) }
        val daily = routine.groupBy { it.hour / 24 to it.kind.category() }.map { (key, list) ->
            val (day, category) = key
            if (list.size == 1) return@map HoloItem("report:${list[0].id.value}", list[0].hour, category, text(list[0]), emptyList(), false, listOf(list[0].id), systemId = list[0].systemId)
            // The same sentence twice is one line with a count.
            val lines = list.map(text).groupingBy { it }.eachCount().map { (line, n) -> if (n == 1) line else "$line ($n-mal)" }
            HoloItem("day:$day:${category.name}", list.maxOf { it.hour }, category, when (category) {
                HoloCategory.FLEET -> "Flottenbericht"; HoloCategory.PRODUCTION -> "Produktionsbericht"; HoloCategory.SUPPLY -> "Versorgungsbericht"; else -> "Dienstbericht" }, lines, false, list.map { it.id })
        }
        return (alarms + daily).sortedWith(compareByDescending<HoloItem> { it.hour }.thenBy { it.id })
    }

    private fun EventKind.category(): HoloCategory? = when (this) {
        EventKind.TERRITORY, EventKind.OFFENSIVE, EventKind.CONFLICT, EventKind.CRISIS -> HoloCategory.FRONT
        EventKind.BLOCKADE -> HoloCategory.BLOCKADES
        EventKind.PROMOTION, EventKind.APPOINTMENT, EventKind.CASUALTY, EventKind.RESIGNATION, EventKind.DISMISSAL, EventKind.TRANSFER, EventKind.CAPTIVITY -> HoloCategory.PEOPLE
        EventKind.SHORTAGE, EventKind.REBUILT, EventKind.ORGANIZATION, EventKind.CONTRACT_ENDED -> HoloCategory.ECONOMY
        else -> null
    }

    /** News for everybody. Events of one operation on one day are one story, and careers of one day are one list. */
    fun news(w: WorldState): List<HoloItem> {
        val hidden = w.hidden
        // The careers of strangers are in the chronicle. News are the known ones, the leaders and whoever serves with the player.
        val circle = w.relationshipsByPerson[w.playerId].orEmpty().map { it.to }.toSet() + w.membershipsByPerson[w.playerId].orEmpty().map { it.organizationId }.toSet().let { own -> w.memberships.filter { it.organizationId in own }.map { it.personId } }
        fun known(e: WorldEvent) = e.kind.category() != HoloCategory.PEOPLE || e.kind == EventKind.CASUALTY || e.people.any { it in circle || it == w.playerId || w.peopleById[it]?.important == true }
        val events = w.chronicle.recent.filter { e -> e.kind.category() != null && known(e) && !(e.hour == 0L && w.playerId in e.people && e.cause.startsWith("Vorgeschichte")) /* The own prologue stands in the own file. */ && e.people.none { it in hidden } &&
            // Quarrels and small postings are private or belong to the files, not to the news.
            !(e.kind == EventKind.CONFLICT && e.systemId == null) && !(e.kind in setOf(EventKind.CONFLICT, EventKind.RELATIONSHIP) && e.cause in setOf("Nachricht", "Verabredung")) }
        return events.groupBy { e -> val category = e.kind.category()!!
            when (category) {
                HoloCategory.FRONT, HoloCategory.BLOCKADES -> "${e.hour / 24}:${category.name}:${e.systemId?.value}"
                else -> "${e.hour / 24}:${category.name}"
            } }.map { (key, list) ->
            val category = list[0].kind.category()!!
            val top = list.maxWith(compareBy<WorldEvent>({ when (it.kind) { EventKind.TERRITORY -> 3; EventKind.CRISIS -> 2; EventKind.OFFENSIVE, EventKind.CASUALTY -> 1; else -> 0 } }, { it.hour }))
            val lines = list.sortedBy { it.hour }.map { it.effect }.distinct()
            val place = top.systemId?.let { w.system(it).name }
            if (lines.size == 1) HoloItem("news:$key", list.maxOf { it.hour }, category, lines[0], emptyList(), top.kind in setOf(EventKind.TERRITORY, EventKind.CRISIS), events = list.map { it.id }, systemId = top.systemId)
            else HoloItem("news:$key", list.maxOf { it.hour }, category, when (category) { HoloCategory.FRONT -> "Kämpfe um $place"; HoloCategory.BLOCKADES -> "Blockade von $place"; HoloCategory.PEOPLE -> "Personalien"; else -> "Wirtschaft und Verwaltung" },
                lines, top.kind in setOf(EventKind.TERRITORY, EventKind.CRISIS), events = list.map { it.id }, systemId = top.systemId.takeIf { category == HoloCategory.FRONT || category == HoloCategory.BLOCKADES })
        }.sortedWith(compareByDescending<HoloItem> { it.hour }.thenBy { it.id })
    }

    fun unread(w: WorldState, item: HoloItem): Boolean = item.hour > maxOf(w.holonet.since, w.holonet.readUntil[item.category.area.name] ?: -1) && item.id !in w.holonet.read &&
        item.reports.let { it.isEmpty() || it.any { id -> id.value !in w.service.readReports } }
    fun visible(w: WorldState, items: List<HoloItem>, archive: Boolean = false) = items.filter { (it.id in w.holonet.archived) == archive && (archive || it.urgent || it.category.name !in w.holonet.muted) }

    /** Number on the badge: what is new, wanted and not put away. Muted categories only count when something is urgent. */
    fun count(w: WorldState, items: List<HoloItem>) = visible(w, items).count { unread(w, it) }

    // ---- settings ------------------------------------------------------------------------------------------------

    fun read(w: WorldState, item: HoloItem) = w.copy(holonet = w.holonet.copy(read = (w.holonet.read + item.id).toList().takeLast(512).toSet()))
    fun readAll(w: WorldState, area: HoloArea) = w.copy(holonet = w.holonet.copy(readUntil = w.holonet.readUntil + (area.name to w.hour)))
    fun archive(w: WorldState, id: String, away: Boolean) = w.copy(holonet = w.holonet.copy(archived = if (away) (w.holonet.archived + id).toList().takeLast(512).toSet() else w.holonet.archived - id))
    fun mute(w: WorldState, category: HoloCategory, quiet: Boolean) = w.copy(holonet = w.holonet.copy(muted = if (quiet) w.holonet.muted + category.name else w.holonet.muted - category.name))
    fun pace(w: WorldState, pace: ChatPace) = w.copy(holonet = w.holonet.copy(pace = pace))
    /** Between these hours nobody writes without being asked. The same hour twice means no quiet time. */
    fun quiet(w: WorldState, from: Int, to: Int) = w.copy(holonet = w.holonet.copy(quietFrom = from.mod(24), quietTo = to.mod(24)))
    fun seen(w: WorldState, chat: EntityId) = w.copy(chats = w.chats.map { if (it.id == chat) it.copy(seen = it.last?.id ?: it.seen) else it })
    fun chat(w: WorldState, chat: EntityId, muted: Boolean? = null, archived: Boolean? = null, pinned: Boolean? = null) = w.copy(chats = w.chats.map { if (it.id == chat) it.copy(muted = muted ?: it.muted, archived = archived ?: it.archived, pinned = pinned ?: it.pinned) else it })
    fun unreadChats(w: WorldState) = w.chats.filter { !it.muted && !it.archived }.sumOf { it.unread }
}

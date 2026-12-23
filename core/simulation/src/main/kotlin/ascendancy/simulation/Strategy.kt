package ascendancy.simulation

import ascendancy.model.*

/**
 * What each side wants at the moment, read from its own worlds, depots and last battles. The officers of a side act on it, and envoys negotiate with it in mind.
 * Nothing is stored: when the situation changes, so does the aim.
 */
object Strategy {
    enum class Aim(val label: String, val text: String, val drive: Int) {
        SUPPLY("Versorgung sichern", "Erst müssen die Lager voll werden. Große Angriffe warten.", -14),
        HOLD("Stellung halten", "Nach den letzten Rückschlägen geht Verteidigung vor.", -12),
        RECOVER("Verlorenes zurückholen", "Eigene Welten sind besetzt. Dorthin richtet sich alles.", 8),
        REBUILD("Wieder aufbauen", "Die eigenen Welten brauchen Zeit und Material.", -6),
        PRESS("Den Druck erhöhen", "Die Kräfte reichen für mehr. Neue Angriffe sind wahrscheinlich.", 8),
        TRADE("Handel treiben", "Wer nicht kämpft, verkauft. Abkommen sind willkommen.", 0),
        CAUTION("Abstand wahren", "Der Krieg kommt näher. Man legt sich mit niemandem an.", 0),
    }
    /** [facts] are the figures behind it, for the player to check. */
    data class Picture(val faction: EntityId, val aim: Aim, val facts: List<String>, val worlds: Int, val lost: Int, val blockaded: Int, val short: Int)

    fun of(w: WorldState, faction: EntityId): Picture {
        val own = w.systems.filter { it.controllerId == faction }; val lost = w.systems.count { it.ownerId == faction && it.controllerId != faction }; val taken = w.systems.count { it.ownerId != faction && it.controllerId == faction }
        val blockaded = own.count { it.id in w.blockades }; val economies = own.mapNotNull { it.economy }; val short = economies.count { it.shortage || minOf(it.stock.alloy, it.stock.fuel) < 40 }
        val works = if (economies.isEmpty()) 100 else economies.sumOf { it.infrastructure } / economies.size
        val fights = w.battleReports.filter { w.hour - it.endHour <= 45 * 24 && (it.attackerFactionId == faction || it.defenderFactionId == faction) && it.victorFactionId != null }.takeLast(5); val won = fights.count { it.victorFactionId == faction }
        val commands = w.commands.filter { w.organizationsById[it.organizationId]?.factionId == faction }; val fuel = commands.mapNotNull { c -> w.accounts.find { it.id == c.accountId }?.balance?.fuel }
        val dry = fuel.isNotEmpty() && fuel.average() < 120; val side = w.factions.firstOrNull { it.id == faction }?.allegiance
        val aim = if (side == Allegiance.NEUTRAL) (if (own.any { it.id in w.blockades } || own.any { s -> w.routesBySystem[s.id].orEmpty().any { r -> (if (r.from == s.id) r.to else r.from) in w.blockades } }) Aim.CAUTION else Aim.TRADE)
        else when {
            dry || economies.isNotEmpty() && short * 100 / economies.size >= 25 -> Aim.SUPPLY
            fights.size >= 2 && won * 2 < fights.size || blockaded >= 3 -> Aim.HOLD
            lost > 0 -> Aim.RECOVER
            works < 66 -> Aim.REBUILD
            else -> Aim.PRESS
        }
        val facts = listOfNotNull("${own.size} Welten" + (if (lost > 0) ", $lost verloren" else "") + if (taken > 0) ", $taken besetzt" else "", if (blockaded > 0) "$blockaded blockiert" else null, if (short > 0) "$short mit knappen Lagern" else "Lager gefüllt",
            if (fights.isEmpty()) null else "$won von ${fights.size} Gefechten gewonnen", if (aim == Aim.REBUILD) "Infrastruktur im Mittel $works %" else null)
        return Picture(faction, aim, facts, own.size, lost, blockaded, short)
    }

    /** How the aim of the other side changes its view of an offer. */
    internal fun towards(aim: Aim, kind: TreatyKind): CouncilDesk.Reason? = when (kind) {
        TreatyKind.TRUCE -> when (aim) { Aim.PRESS -> CouncilDesk.Reason("Die Gegenseite will gerade angreifen", -14); Aim.RECOVER -> CouncilDesk.Reason("Sie will verlorene Welten zurück", -8); Aim.SUPPLY, Aim.REBUILD -> CouncilDesk.Reason("Eine Pause käme ihr gelegen", 12); Aim.HOLD -> CouncilDesk.Reason("Nach den Verlusten braucht sie Zeit", 10); else -> null }
        TreatyKind.TRADE -> when (aim) { Aim.TRADE -> CouncilDesk.Reason("Handel ist gerade ihr Ziel", 8); Aim.CAUTION -> CouncilDesk.Reason("Sie will in nichts hineingezogen werden", -8); else -> null }
        TreatyKind.SUPPLY -> when (aim) { Aim.CAUTION -> CouncilDesk.Reason("Sie will in nichts hineingezogen werden", -8); else -> null }
    }

    /** What has changed on the map, newest first, and why. Read from the chronicle, so it says the same as the messages. */
    data class Change(val hour: Long, val system: EntityId, val text: String, val because: String, val mine: Boolean)
    private val KINDS = setOf(EventKind.TERRITORY, EventKind.BLOCKADE, EventKind.OFFENSIVE, EventKind.SHORTAGE, EventKind.REBUILT, EventKind.TREATY, EventKind.COUNCIL)
    fun changes(w: WorldState, days: Int = 14): List<Change> = w.chronicle.recent.asReversed().asSequence().takeWhile { w.hour - it.hour <= days * 24L }.filter { it.kind in KINDS && it.systemId != null && it.systemId in w.systemsById }
        .distinctBy { Triple(it.systemId, it.kind, it.effect) }.map { Change(it.hour, it.systemId!!, it.effect, it.cause, w.system(it.systemId!!).controllerId == w.player.factionId) }.take(24).toList()
}

/** The service account as a store: what is there, what comes and goes, what is already promised and when something runs out. */
object Stockroom {
    /** [daily] is the average of the last week. [out]: days until nothing is left, if it goes on like this. */
    data class Line(val label: String, val have: Long, val daily: Long, val promised: Long, val out: Int?)
    data class Job(val title: String, val place: String, val hours: Long?, val waiting: Boolean, val order: EntityId, val yard: EntityId)
    data class Look(val lines: List<Line>, val jobs: List<Job>, val slots: Int, val used: Int, val warning: String?)

    fun of(w: WorldState): Look {
        val since = (w.hour - 7 * 24).coerceAtLeast(0); val days = ((w.hour - since) / 24).coerceAtLeast(1)
        val single = setOf(LedgerReason.COMMISSION, LedgerReason.SQUADRON, LedgerReason.GROUND_TRAINING, LedgerReason.BUILDUP_GRANT, LedgerReason.MISSION_GRANT, LedgerReason.REFUND)
        val flow = w.ledger.asReversed().asSequence().takeWhile { it.hour >= since }.filter { it.accountId == w.account.id && it.reason !in single }.fold(Resources(0, 0, 0)) { sum, e -> sum + e.change }
        // Money that a deputy may still spend belongs to nobody else.
        val promised = w.standingOrders.filter { it.status == RoutineStatus.ACTIVE && it.grantorId == w.playerId }.fold(Resources(0, 0, 0)) { sum, o -> sum + (o.limit - o.spent) }
        fun line(label: String, have: Long, change: Long, kept: Long): Line { val d = change / days; return Line(label, have, d, kept.coerceAtMost(have), if (d < 0) (have / -d).coerceAtMost(999).toInt() else null) }
        val lines = listOf(line("Credits", w.account.balance.credits, flow.credits, promised.credits), line("Legierung", w.account.balance.alloy, flow.alloy, promised.alloy), line("Treibstoff", w.account.balance.fuel, flow.fuel, promised.fuel))
        val yards = w.shipyards.filter { w.canCommission(w.playerId, it) }; val ids = yards.map { it.id }.toSet()
        val jobs = w.orders.filter { it.shipyardId in ids }.sortedWith(compareBy({ it.status != OrderStatus.ACTIVE }, { it.readyHour }, { it.id.value })).map { o -> val y = w.yardsById.getValue(o.shipyardId)
            Job(if (o.repairOf != null) "Reparatur: ${w.ships.find { it.id == o.repairOf }?.name ?: "Schiff"}" else o.squadronClassId?.let { SquadronCatalog.specs[it]?.name } ?: w.hull(o.hullId).name, y.name, if (o.status == OrderStatus.ACTIVE) (o.readyHour - w.hour).coerceAtLeast(0) else null, o.status != OrderStatus.ACTIVE, o.id, y.id) }
        val slots = yards.sumOf { it.slots }; val used = yards.sumOf { w.activeOrdersAt(it.id).size }
        val soon = lines.filter { it.out != null && it.out <= 30 }.minByOrNull { it.out!! }
        return Look(lines, jobs, slots, used, soon?.let { "${it.label} ${if (it.out == 0) "ist aufgebraucht" else "reicht noch etwa ${it.out} ${if (it.out == 1) "Tag" else "Tage"}"}" })
    }
}

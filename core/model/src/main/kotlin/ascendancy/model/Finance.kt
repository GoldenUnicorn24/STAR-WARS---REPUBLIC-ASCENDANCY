package ascendancy.model

/**
 * Service money: what a command starts with, what it receives every day and how much one decision may cost.
 * All of it is game balance. The numbers for [Funding.BUILDUP] are checked by BuildupEconomyTest.
 */
object Finance {
    /** Marks the one-time transfer of a campaign that changes to the build-up rules later. */
    const val BUILDUP_GRANT = "grant.buildup"
    private const val LIMIT_FACTOR = 3

    private val sector = EntityId("position.sector")
    private val supreme = EntityId("position.supreme")

    fun start(funding: Funding, allegiance: Allegiance): Resources = when (allegiance) {
        Allegiance.REPUBLIC -> when (funding) {
            Funding.STANDARD -> Resources(14_000, 260, 180); Funding.RESERVE -> Resources(24_000, 380, 260); Funding.BUILDUP -> Resources(80_000, 1_600, 1_200) }
        Allegiance.SEPARATIST -> when (funding) {
            Funding.STANDARD -> Resources(22_000, 380, 240); Funding.RESERVE -> Resources(32_000, 500, 320); Funding.BUILDUP -> Resources(88_000, 1_750, 1_250) }
        Allegiance.NEUTRAL -> when (funding) {
            Funding.STANDARD -> Resources(8_000, 120, 120); Funding.RESERVE -> Resources(18_000, 220, 180); Funding.BUILDUP -> Resources(40_000, 700, 700) }
    }

    /** The other side of a build-up campaign can replace its losses too, or the war would end after the first week. */
    fun opponentStart(funding: Funding) = if (funding == Funding.BUILDUP) Resources(40_000, 700, 400) else Resources(22_000, 380, 240)

    fun daily(world: WorldState, faction: Faction): Resources {
        val own = faction.id == world.account.factionId
        if (world.rules.funding != Funding.BUILDUP) return when (faction.allegiance) {
            Allegiance.REPUBLIC -> Resources(360, 12, 8); Allegiance.SEPARATIST -> Resources(320, 10, 8); Allegiance.NEUTRAL -> Resources(240, 6, 6) }
        if (!own) return when (faction.allegiance) {
            Allegiance.REPUBLIC -> Resources(360, 12, 8); Allegiance.SEPARATIST -> Resources(1_500, 30, 25); Allegiance.NEUTRAL -> Resources(240, 6, 6) }
        val base = if (faction.allegiance == Allegiance.NEUTRAL) Resources(1_750, 35, 40) else Resources(3_500, 70, 60)
        val tenths = level(world)
        return Resources(base.credits * tenths / 10, base.alloy * tenths / 10, base.fuel * tenths / 10)
    }

    private fun Resources.percent(p: Int) = if (p == 100) this else Resources(credits * p / 100, alloy * p / 100, fuel * p / 100)

    /** What the player's service account receives at the next midnight. */
    fun daily(world: WorldState) = daily(world, world.playerFaction).percent(world.rules.difficulty.ownIncome)

    fun nextAllocation(world: WorldState) = (world.hour / GalacticCalendar.DAY + 1) * GalacticCalendar.DAY

    /** A higher office answers for more and is granted more. In tenths. */
    private fun level(world: WorldState): Int {
        val posts = world.appointmentsByPerson[world.playerId].orEmpty().filter { it.active(world.hour) }.map { it.positionId }
        return when { supreme in posts -> 20; sector in posts -> 15; else -> 10 }
    }

    /** Largest sum one decision may cost under this post. Several units in one order count as one decision. */
    fun limit(world: WorldState, post: Position): Long? = post.orderLimit?.let { if (world.rules.funding == Funding.BUILDUP) it * LIMIT_FACTOR else it }

    /** Money that is already spent on work in progress. Cancelling returns a part of it. */
    fun committed(world: WorldState): Resources = world.orders.filter { world.yardsById[it.shipyardId]?.factionId == world.account.factionId }.fold(Resources(0, 0, 0)) { sum, it -> sum + it.paid } +
        world.trainingOrders.filter { it.factionId == world.account.factionId }.fold(Resources(0, 0, 0)) { sum, it -> sum + it.paid }

    /** The service account over the last days: what was there, what came and went for which reason, what is left. Only from bookings. */
    data class Period(val from: Long, val opening: Resources, val closing: Resources, val lines: List<Pair<LedgerReason, Resources>>, val days: Int) {
        /** What a day costs on average without the daily allocation and other grants. */
        val spending get() = lines.filter { it.second.credits < 0 }.sumOf { -it.second.credits } / days.coerceAtLeast(1)
        val income get() = lines.filter { it.second.credits > 0 }.sumOf { it.second.credits } / days.coerceAtLeast(1)
        /** Days until the money is gone if everything goes on as before. Null while more comes in than goes out. */
        val lasts get() = if (spending <= income) null else closing.credits / (spending - income)
    }

    fun period(world: WorldState, days: Int = 30): Period {
        // Folded entries have no date. The period never begins before the first entry that is still kept.
        val kept = if (world.archivedLedger == Resources(0, 0, 0)) 0L else world.ledger.firstOrNull()?.hour?.plus(1) ?: world.hour
        val from = maxOf(world.hour - days * GalacticCalendar.DAY, kept, 0L); val list = world.ledger.filter { it.hour >= from }
        val lines = list.groupBy { it.reason }.map { (reason, all) -> reason to all.fold(Resources(0, 0, 0)) { a, b -> a + b.change } }.filter { it.second != Resources(0, 0, 0) }.sortedByDescending { kotlin.math.abs(it.second.credits) }
        return Period(from, list.fold(world.account.balance) { a, b -> a - b.change }, world.account.balance, lines, ((world.hour - from + GalacticCalendar.DAY - 1) / GalacticCalendar.DAY).toInt())
    }

    /** True when the player decides about the account. Then nobody else of the faction may spend from it unasked. */
    fun guarded(world: WorldState) = world.rules.funding == Funding.BUILDUP && world.responsibilities(world.playerId).any { it.military }
}

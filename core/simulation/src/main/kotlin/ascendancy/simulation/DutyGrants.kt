package ascendancy.simulation

import ascendancy.model.*

/**
 * Money for finished assignments under the build-up rules. It goes to the service account of a command, never to a private one.
 * Every assignment has its own number, and only a number higher than the last paid one is paid.
 */
object DutyGrants {
    /** What a success brings. The sum is known before the assignment is accepted. */
    fun full(w: WorldState, d: Duty): Resources? {
        if (!Finance.guarded(w)) return null
        return when (d.kind) {
            DutyKind.STRIKE -> Resources(9_000, 220, 160)
            DutyKind.LANDING -> Resources(9_000, 200, 160)
            DutyKind.ESCORT -> Resources(4_000, 80, 120)
            DutyKind.PATROL -> Resources(2_500, 50, 70)
            DutyKind.BUILDUP -> Resources(4_000, 100, 60)
            DutyKind.SHIFT -> null
            else -> Resources(1_200, 20, 20)
        }
    }

    fun of(w: WorldState, d: Duty): Resources? = full(w, d)?.let {
        when (d.phase) { DutyPhase.SUCCESS -> it; DutyPhase.PARTIAL -> Resources(it.credits / 2, it.alloy / 2, it.fuel / 2); else -> null }
    }

    internal fun pay(w: WorldState, d: Duty): WorldState {
        val sum = of(w, d) ?: return w
        if (d.serial <= w.service.paid) return w
        return w.booked(sum, LedgerReason.MISSION_GRANT, EntityId("duty.${d.serial}")).let { it.copy(service = it.service.copy(paid = d.serial)) }
    }
}

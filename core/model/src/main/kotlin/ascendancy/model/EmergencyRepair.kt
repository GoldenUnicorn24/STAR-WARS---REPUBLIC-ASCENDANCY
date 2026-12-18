package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * Thresholds separating hyperspace jump capability from combat readiness.
 * Damaged weapons, shields, sensors or hangars reduce combat capability but do NOT block normal hyperspace travel.
 */
object JumpThresholds {
    const val MIN_HULL = 15
    const val MIN_ENGINES = 20
    const val MIN_HYPERDRIVE = 20
    /** Minimum crew as fraction denominator (1/4 = 25% of full complement). */
    const val MIN_CREW_DIVISOR = 4

    /** Safe jury-rigged minimums restored by onboard technicians (never full shipyard overhaul). */
    const val ONBOARD_TARGET_HULL = 20
    const val ONBOARD_TARGET_ENGINES = 25
    const val ONBOARD_TARGET_HYPERDRIVE = 25

    /** Improved field emergency minimums restored with a Pelta supply ship from its real stores. */
    const val PELTA_TARGET_HULL = 45
    const val PELTA_TARGET_ENGINES = 50
    const val PELTA_TARGET_HYPERDRIVE = 50

    /** Field repair targets at a friendly-controlled system without a shipyard. */
    const val FIELD_TARGET_HULL = 65
    const val FIELD_TARGET_ENGINES = 70
    const val FIELD_TARGET_HYPERDRIVE = 70

    /** Combat capability minimums (separate from jump capability). */
    const val COMBAT_MIN_HULL = 25
    const val COMBAT_MIN_WEAPONS = 25
    const val COMBAT_MIN_ENGINES = 20

    const val MAX_HISTORY_ORDERS = 24
    const val MAX_TOTAL_ORDERS = 64
}

@Serializable
enum class EmergencyOrderKind(val label: String) {
    ONBOARD_JURY_RIG("Bordtechniker-Notreparatur"),
    PELTA_EMERGENCY("Pelta-Notreparatur"),
    FIELD_REPAIR("Feldreparatur"),
    TOW_SALVAGE("Abschleppen & Bergung"),
    EVACUATE_AND_SCRAP("Evakuieren & Abwracken"),
}

@Serializable
enum class EmergencyOrderStatus(val label: String) {
    ACTIVE("Läuft"),
    COMPLETED("Abgeschlossen"),
    CANCELLED("Abgebrochen"),
}

/**
 * Persistent emergency repair, towing, or evacuation/scrapping order.
 * Survives save/reload with reserved costs, consumed stores, timestamps, and explicit status.
 */
@Serializable
data class EmergencyOrder(
    val id: EntityId,
    val kind: EmergencyOrderKind,
    val fleetId: EntityId,
    val shipId: EntityId,
    val systemId: EntityId,
    val targetSystemId: EntityId? = null,
    val helperShipId: EntityId? = null,
    val towFleetId: EntityId? = null,
    val paid: Resources,
    val storesUsed: Stores = Stores(),
    val startHour: Long,
    val readyHour: Long,
    val status: EmergencyOrderStatus = EmergencyOrderStatus.ACTIVE,
    val targetHull: Int = 0,
    val targetEngines: Int = 0,
    val targetHyperdrive: Int = 0,
    val accountId: EntityId? = null,
) {
    val totalHours: Int get() = (readyHour - startHour).toInt().coerceAtLeast(1)
}

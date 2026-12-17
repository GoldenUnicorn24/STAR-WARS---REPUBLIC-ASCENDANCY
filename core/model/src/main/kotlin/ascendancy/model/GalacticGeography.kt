package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
data class Sector(val id: EntityId, val name: String, val region: String)

@Serializable
enum class BodyKind(val label: String) {
    PLANET("Planet"),
    MOON("Mond"),
    STAR("Stern"),
    STATION("Station"),
    ASTEROID_BELT("Asteroidenfeld"),
}

@Serializable
data class CelestialBody(
    val id: EntityId,
    val systemId: EntityId,
    val name: String,
    val kind: BodyKind,
    val parentId: EntityId? = null,
    val reference: String? = null,
    val artwork: AssetId = AssetId(id.value),
    val population: Long? = null,
    val inhabited: Boolean = false,
    val demographicsNote: String = "",
)

@Serializable
enum class FacilityKind(val label: String) {
    BASE("Militärstützpunkt"),
    ACADEMY("Ausbildungsstätte"),
    FOUNDRY("Droidenfabrik"),
    RELAY("Relais"),
}

@Serializable
data class Facility(
    val id: EntityId,
    val name: String,
    val kind: FacilityKind,
    val organizationId: EntityId,
    val systemId: EntityId,
    val slots: Int = 2,
)

@Serializable
data class Population(
    val civilian: Long,
    val industrial: Long,
    val service: Long,
    val known: Boolean = true,
) {
    val total: Long
        get() = Math.addExact(Math.addExact(civilian, industrial), service)
}

@Serializable
data class LocalEconomy(
    val population: Population,
    val stock: Resources,
    val output: Resources,
    val demand: Resources,
    val infrastructure: Int,
    val security: Int,
    val shortage: Boolean = false,
    val demographicsVersion: Int = 0,
    /** Set after ground fighting, until the world is as before. */
    val rebuild: Rebuild? = null,
)

/** What the world had before the fighting and is being rebuilt to. */
@Serializable
data class Rebuild(val sinceHour: Long, val infrastructure: Int, val security: Int, val battles: Int = 0)

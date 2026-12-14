package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
data class Sector(val id: EntityId, val name: String, val region: String)

@Serializable
enum class BodyKind(val label: String) { PLANET("Planet"), MOON("Mond"), STAR("Stern") }

@Serializable
data class CelestialBody(
    val id: EntityId,
    val systemId: EntityId,
    val name: String,
    val kind: BodyKind,
    val parentId: EntityId? = null,
    val reference: String? = null,
    val artwork: AssetId = AssetId(id.value),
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
data class Population(val civilian: Long, val industrial: Long, val service: Long)

@Serializable
data class LocalEconomy(
    val population: Population,
    val stock: Resources,
    val output: Resources,
    val demand: Resources,
    val infrastructure: Int,
    val security: Int,
    val shortage: Boolean = false,
)

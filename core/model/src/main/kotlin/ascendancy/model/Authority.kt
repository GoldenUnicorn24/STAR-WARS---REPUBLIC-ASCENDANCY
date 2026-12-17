package ascendancy.model

/**
 * One answer to "may X do Y to Z now?", used by the interface and by every order.
 *
 * Person, organization membership, rank, post and mandate are separate records. Only an active post can
 * carry a permission. Where it reaches is the post's mandate: its organization, that organization's
 * children if it leads them, the units it is limited to and the production sites released to it.
 * A second post never widens the first one, because each post is checked on its own.
 */
enum class CommandAction(val label: String, val permission: Permission) {
    FLEET("Flottenkommando", Permission.ISSUE_FLIGHT_ORDERS),
    GROUND("Bodenkommando", Permission.COMMAND_GROUND),
    BUILD("Werftaufträge", Permission.COMMISSION_SHIP),
    TRAIN("Truppenausbildung", Permission.TRAIN_TROOPS),
    APPOINT("Ernennungen", Permission.APPOINT),
}

enum class Denial(val text: String) {
    UNKNOWN("Ziel oder Person ist nicht bekannt."),
    NO_POST("Du hast kein aktives Amt."),
    FOREIGN("Das Ziel gehört einer anderen Fraktion."),
    NO_PERMISSION("Dein Amt umfasst diese Befugnis nicht."),
    OUT_OF_SCOPE("Das Ziel liegt außerhalb deines Verantwortungsbereichs."),
    CAPTIVE("Du bist in Gewahrsam der Gegenseite. Deine Ämter werden vertreten."),
    RANK("Dein Rang reicht für die Befugnisse dieses Amts nicht aus."),
}

data class Verdict(val post: Position? = null, val delegation: Delegation? = null, val denial: Denial? = null) {
    val granted get() = denial == null
}

private val UNIT_BOUND = setOf(Permission.ISSUE_FLIGHT_ORDERS, Permission.COMMAND_GROUND)

/** [target] is the fleet, formation, shipyard or facility. Without it, only organization-wide rights count. */
fun WorldState.authorize(
    actorId: EntityId, permission: Permission, organizationId: EntityId?, target: EntityId? = null,
): Verdict {
    val direct = mandate(actorId, permission, organizationId, target)
    if (direct.granted || organizationId == null) return direct
    val grant = delegations.firstOrNull {
        it.granteeId == actorId && it.organizationId == organizationId && it.permission == permission &&
            hour in it.startsHour until it.endsHour &&
            mandate(it.grantorId, permission, organizationId, target).granted &&
            mandate(it.grantorId, Permission.GRANT_MANDATE, organizationId, null).granted &&
            appointmentsByPerson[actorId].orEmpty().any { assignment ->
                val position = positionsById[assignment.positionId]
                assignment.active(hour) && position?.organizationId == organizationId && position.kind == PositionKind.DEPUTY
            }
    } ?: return direct
    return Verdict(delegation = grant)
}

internal fun WorldState.mandate(
    actorId: EntityId, permission: Permission, organizationId: EntityId?, target: EntityId?,
): Verdict {
    val organization = organizationsById[organizationId]
    if (actorId !in peopleById || organization == null) return Verdict(denial = Denial.UNKNOWN)
    if (actorId in captivity) return Verdict(denial = Denial.CAPTIVE)
    var denial = Denial.NO_POST
    for (appointment in appointmentsByPerson[actorId].orEmpty()) {
        if (!appointment.active(hour)) continue
        val post = positionsById[appointment.positionId] ?: continue
        val reason = when {
            appointment.factionId != organization.factionId -> Denial.FOREIGN
            permission !in rolesById[appointment.roleId]?.permissions.orEmpty() -> Denial.NO_PERMISSION
            appointment.actingFor == null && !holdsRank(actorId, post) -> Denial.RANK
            !post.reaches(this, organization.id, permission, target) -> Denial.OUT_OF_SCOPE
            else -> return Verdict(post)
        }
        if (reason.ordinal > denial.ordinal) denial = reason
    }
    return Verdict(denial = denial)
}

private fun WorldState.holdsRank(person: EntityId, post: Position): Boolean {
    val required = ranksById[post.requiredRankId]
    return membershipsByPerson[person].orEmpty().any {
        val held = ranksById[it.rankId]
        it.organizationId == post.organizationId && (required == null || held?.track == required.track && held.level >= required.level)
    }
}

private fun Position.reaches(world: WorldState, organization: EntityId, permission: Permission, target: EntityId?): Boolean {
    if (target != null && target in sites) return true
    val inside = organizationId == organization || coversChildren && world.withinOrganization(organization, organizationId)
    return inside && (units.isEmpty() || permission !in UNIT_BOUND || target in units)
}

/** Everything a person currently answers for, per post. */
data class Responsibility(val post: Position, val fleets: List<Fleet>, val formations: List<GroundFormation>,
    val yards: List<Shipyard>, val facilities: List<Facility>) {
    val military get() = fleets.isNotEmpty() || formations.isNotEmpty() || yards.isNotEmpty() || facilities.isNotEmpty()
}

fun WorldState.responsibilities(person: EntityId): List<Responsibility> {
    val posts = appointmentsByPerson[person].orEmpty().filter { it.active(hour) }.mapNotNull { positionsById[it.positionId] }
    fun via(post: Position, permission: Permission, organization: EntityId?, target: EntityId) =
        mandate(person, permission, organization, target).post == post
    return posts.map { post ->
        Responsibility(post,
            fleets.filter { via(post, Permission.ISSUE_FLIGHT_ORDERS, it.organizationId, it.id) },
            groundFormations.filter { it.commanderId == person && canCommandGround(person, it) && it.organizationId == post.organizationId ||
                via(post, Permission.COMMAND_GROUND, it.organizationId, it.id) },
            shipyards.filter { via(post, Permission.COMMISSION_SHIP, it.organizationId, it.id) },
            facilities.filter { it.kind in setOf(FacilityKind.ACADEMY, FacilityKind.FOUNDRY) &&
                via(post, Permission.TRAIN_TROOPS, it.organizationId, it.id) })
    }
}

/** Largest single order the post behind [permission] may sign. Null means no limit of its own. */
fun WorldState.orderLimit(actor: EntityId, permission: Permission, organization: EntityId?, target: EntityId): Long? =
    authorize(actor, permission, organization, target).let { verdict ->
        verdict.post?.let { Finance.limit(this, it) } ?: verdict.delegation?.let { orderLimit(it.grantorId, permission, organization, target) }
    }

package ascendancy.model

/**
 * The joint command above the 1st Task Force and its landing regiment, plus the enlisted and civilian posts.
 * Nothing here creates ships or troops: the general answers for units that already exist.
 */
object JointCommand {
    val organization = EntityId("org.joint")
    val general = EntityId("position.joint-general")
    val fieldCommander = EntityId("position.joint-commander")
    val knight = EntityId("position.jedi-knight")
    val jediOrder = EntityId("org.jedi")
    val harbor = EntityId("org.harbor")
    val harborMaster = EntityId("person.harbor-master")
    private val taskForce = EntityId("org.first")
    private val sectorCommand = EntityId("org.sector-command")
    private val landingRegiment = EntityId("gar.expedition-1")

    private val generalRole = Role(EntityId("role.joint-command"), "Gemeinsames Kommando", setOf(
        Permission.ISSUE_FLIGHT_ORDERS, Permission.COMMAND_GROUND, Permission.COMMISSION_SHIP, Permission.TRAIN_TROOPS,
        Permission.APPOINT, Permission.RECOMMEND, Permission.GRANT_MANDATE,
    ))
    private val fieldRole = Role(EntityId("role.field-command"), "Feldkommando", setOf(Permission.COMMAND_GROUND))

    val ranks = listOf(
        Rank(EntityId("rank.command.commander"), "Commander", ServiceTrack.COMMAND, 1),
        Rank(EntityId("rank.command.general"), "General", ServiceTrack.COMMAND, 2, 1440, 45, 60, 1),
        Rank(EntityId("rank.enlisted.trooper"), "Klonsoldat", ServiceTrack.ENLISTED, 1),
        Rank(EntityId("rank.enlisted.sergeant"), "Sergeant", ServiceTrack.ENLISTED, 2, 240, 10, 50),
        Rank(EntityId("rank.work.hand"), "Hafenarbeit", ServiceTrack.WORK, 1),
        Rank(EntityId("rank.work.lead"), "Schichtleitung", ServiceTrack.WORK, 2, 240, 10, 50),
    )

    private fun org(id: EntityId, name: String, text: String, parent: EntityId?, system: String, art: String) = Organization(
        id, name, text, EntityId("faction.republic"), parent, EntityId("system.$system"),
        accountId = EntityId("account.${id.value}"), artwork = AssetId(art),
    )

    /** Adds the rights that used to be implied by flight and shipyard orders. Existing holders lose nothing. */
    private fun permissions(role: Role): Role = when (role.id.value) {
        "role.fleet-command", "role.sector-command" ->
            role.copy(permissions = role.permissions + Permission.COMMAND_GROUND + Permission.TRAIN_TROOPS)
        "role.director" -> role.copy(permissions = role.permissions + Permission.COMMAND_GROUND)
        else -> role
    }

    /** Safe to run on any campaign. The general's post starts vacant; old campaigns receive no appointment. */
    fun install(world: WorldState): WorldState {
        if (world.positions.isEmpty() || taskForce !in world.organizationsById || organization in world.organizationsById) return world
        val positions = listOf(
            Position(general, organization, generalRole.id, "General · Gemeinsames Einsatzkommando", PositionKind.LEAD,
                ranks[1].id, coversChildren = true, sites = setOf(EntityId("facility.tipoca")), orderLimit = 20_000),
            Position(fieldCommander, organization, fieldRole.id, "Commander · 1. Landungsregiment", PositionKind.DEPUTY,
                ranks[0].id, coversChildren = true, exclusive = false, units = setOf(landingRegiment)),
            Position(EntityId("position.gar-trooper"), EntityId("org.gar"), EntityId("role.staff"), "Klonsoldat · 1. Einsatzlegion",
                requiredRankId = ranks[2].id, exclusive = false),
            Position(EntityId("position.gar-sergeant"), EntityId("org.gar"), EntityId("role.staff"), "Truppführung · 1. Einsatzlegion",
                requiredRankId = ranks[3].id, exclusive = false),
            Position(EntityId("position.harbor-hand"), harbor, EntityId("role.staff"), "Hafenarbeit · Corellia",
                requiredRankId = ranks[4].id, exclusive = false),
            Position(EntityId("position.harbor-lead"), harbor, EntityId("role.staff"), "Schichtleitung · Corellia",
                requiredRankId = ranks[5].id, exclusive = false),
            Position(EntityId("position.harbor-master"), harbor, EntityId("role.director"), "Hafenleitung · Corellia",
                PositionKind.LEAD),
        )
        val organizations = listOf(
            org(organization, "Gemeinsames Einsatzkommando", "Führt Flotte und Landungstruppen im Kuat-Korridor unter einem General.",
                sectorCommand, "kuat", "org.first"),
            org(harbor, "Hafengemeinschaft Corellia", "Zivile Beschäftigte der Frachthäfen von Corellia.", null, "corellia", "org.republic"),
        )
        val master = Person(harborMaster, "Tamsin Roe", EntityId("system.corellia"), 49, "sie/ihr", "Hafenmeisterin", EntityId("faction.republic"),
            gender = "weiblich", birthHour = world.hour - 49 * GalacticCalendar.YEAR, important = true,
            condition = CharacterCondition(experience = 60), accountId = EntityId("account.person.harbor-master"),
            skills = CharacterSkills(mapOf(Skill.ADMINISTRATION to 66, Skill.DIPLOMACY to 58, Skill.LEADERSHIP to 61)))
        val people = world.people + master
        return world.copy(
            roles = world.roles.map(::permissions) + generalRole + fieldRole,
            ranks = world.ranks + ranks,
            organizations = world.organizations.map {
                if (it.id == taskForce && it.parentId == sectorCommand) it.copy(parentId = organization) else it
            } + organizations,
            positions = world.positions + positions,
            people = people,
            memberships = world.memberships + OrganizationMembership(EntityId("membership.person.harbor-master.org.harbor"),
                harborMaster, harbor, world.hour, assessment = 76),
            appointments = world.appointments + Appointment(EntityId("office.harbor-master"), harborMaster, master.factionId,
                EntityId("role.director"), EntityId("position.harbor-master"), world.hour),
            accounts = world.accounts + organizations.map { Account(it.accountId!!, it.factionId, Resources(1_200, 0, 0), it.id) } +
                Account(master.accountId!!, master.factionId, Resources(900, 0, 0), master.id),
        )
    }

    /** Second, compatible office next to the holder's own service. Used by the prepared file and by a later commission. */
    fun commission(world: WorldState, person: EntityId, post: EntityId, office: EntityId, membership: EntityId): WorldState {
        val position = world.positionsById.getValue(post)
        val existing = world.membershipsByPerson[person].orEmpty().find { it.organizationId == position.organizationId }
        return world.copy(
            memberships = if (existing != null) world.memberships.map { if (it.id == existing.id) it.copy(rankId = position.requiredRankId) else it }
                else world.memberships + OrganizationMembership(membership, person, position.organizationId, world.hour, position.requiredRankId, 50),
            appointments = world.appointments + Appointment(office, person, world.peopleById.getValue(person).factionId,
                position.roleId, position.id, world.hour),
        )
    }

    internal fun simpleLife(world: WorldState, story: String?): WorldState {
        val label = when (story) {
            LifePath.TROOPER.key -> "Klonsoldat"
            LifePath.CITIZEN.key -> "Zivilleben"
            LifePath.DELEGATE.key -> "Politischer Dienst"
            LifePath.JEDI_GENERAL.key -> "Jedi-Orden · Republik"
            else -> return world
        }
        val named = world.copy(people = world.people.map { if (it.id == world.playerId) it.copy(originTrack = label) else it })
        // A place among the advisers comes with the job. Everything beyond it has to be earned.
        if (story == LifePath.DELEGATE.key) return named.copy(council = Council(seat = CouncilSeat.ADVISER, influence = 8),
            positions = named.positions + Position(EntityId("position.council-clerk"), EntityId("org.republic"), EntityId("role.staff"), "Referat · Versorgungsausschuss", requiredRankId = EntityId("rank.civil.officer"), exclusive = false))
        if (story != LifePath.CITIZEN.key) return named
        return named.copy(relationships = named.relationships + listOf(
            Relationship(EntityId("rel.origin.player-mentor"), named.playerId, harborMaster, 38, 34, 40,
                types = setOf(RelationshipType.SUPERVISOR, RelationshipType.ACQUAINTANCE)),
            Relationship(EntityId("rel.origin.mentor-player"), harborMaster, named.playerId, 36, 34, 38,
                types = setOf(RelationshipType.COLLEAGUE, RelationshipType.ACQUAINTANCE)),
        ))
    }

    /** The prepared Jedi General starts with both offices. Their task force was handed over, not duplicated. */
    internal fun preparedGeneral(world: WorldState): WorldState {
        val player = world.playerId
        val deputy = EntityId("person.reserve")
        return commission(world, player, general, EntityId("office.joint-general"), EntityId("membership.person.commander.org.joint")).let {
            it.copy(
                service = it.service.copy(serial = 10, successes = 8,
                    passed = setOf(DutyKind.TRAINING, DutyKind.MEDIATION, DutyKind.AUDIT, DutyKind.REUNION)),
                relationships = it.relationships.filterNot { r -> setOf(r.from, r.to) == setOf(player, deputy) } + listOf(
                    Relationship(EntityId("rel.general.deputy"), player, deputy, 46, 30, 52, types = setOf(RelationshipType.COLLEAGUE)),
                    Relationship(EntityId("rel.deputy.general"), deputy, player, 44, 28, 50, types = setOf(RelationshipType.COLLEAGUE)),
                ),
            )
        }
    }
}

fun WorldState.commissioned(person: EntityId, post: EntityId, office: EntityId, membership: EntityId) =
    JointCommand.commission(this, person, post, office, membership)

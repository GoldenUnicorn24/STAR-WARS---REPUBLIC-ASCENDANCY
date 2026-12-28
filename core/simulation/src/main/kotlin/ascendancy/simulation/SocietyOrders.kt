package ascendancy.simulation

import ascendancy.model.*

sealed interface SocietyOrder : Order {
    data class Review(override val id: EntityId, override val actor: EntityId, val position: EntityId) : SocietyOrder
    data class Service(override val id: EntityId, override val actor: EntityId, val serial: Long, val action: DutyAction, val kind: DutyKind? = null) : SocietyOrder
    data class Rest(override val id: EntityId, override val actor: EntityId) : SocietyOrder
    data class Train(override val id: EntityId, override val actor: EntityId, val skill: Skill) : SocietyOrder
    data class Apply(override val id: EntityId, override val actor: EntityId, val position: EntityId) : SocietyOrder
    data class Recommend(override val id: EntityId, override val actor: EntityId, val candidate: EntityId, val position: EntityId) : SocietyOrder
    data class Appoint(
        override val id: EntityId, override val actor: EntityId, val candidate: EntityId, val position: EntityId,
        val endsHour: Long? = null, val transferFrom: EntityId? = null,
    ) : SocietyOrder
    data class EndAppointment(override val id: EntityId, override val actor: EntityId, val appointment: EntityId) : SocietyOrder
    data class Found(override val id: EntityId, override val actor: EntityId, val name: String) : SocietyOrder
    data class CreatePosition(
        override val id: EntityId, override val actor: EntityId, val organization: EntityId,
        val name: String, val kind: PositionKind,
    ) : SocietyOrder
    data class Admit(override val id: EntityId, override val actor: EntityId, val candidate: EntityId, val organization: EntityId) : SocietyOrder
    data class Grant(
        override val id: EntityId, override val actor: EntityId, val deputy: EntityId,
        val organization: EntityId, val permission: Permission, val hours: Long,
    ) : SocietyOrder
    data class EditPerson(
        override val id: EntityId, override val actor: EntityId, val subject: EntityId,
        val name: String, val pronouns: String, val gender: String,
    ) : SocietyOrder
    data class RenameOrganization(
        override val id: EntityId, override val actor: EntityId, val organization: EntityId, val name: String,
    ) : SocietyOrder
    data class Travel(override val id: EntityId, override val actor: EntityId, val destination: EntityId) : SocietyOrder
    data class Board(override val id: EntityId, override val actor: EntityId, val fleet: EntityId?) : SocietyOrder
    data class Meet(override val id: EntityId, override val actor: EntityId, val encounter: EntityId, val answer: MeetingAnswer) : SocietyOrder
    data class Commission(override val id: EntityId, override val actor: EntityId, val position: EntityId, val accept: Boolean) : SocietyOrder
    data class Assign(
        override val id: EntityId, override val actor: EntityId, val deputy: EntityId, val fleet: EntityId,
        val kind: RoutineKind, val limit: Resources, val days: Int,
    ) : SocietyOrder
    /** Several tasks for chosen units. The checks are the same as if the deputy had ordered everything alone. */
    data class Entrust(override val id: EntityId, override val actor: EntityId, val deputy: EntityId, val scope: RoutineScope, val limit: Resources, val days: Int) : SocietyOrder
    /** Pause, go on, or answer a question of the deputy. Null leaves that part alone. */
    data class Instruct(override val id: EntityId, override val actor: EntityId, val routine: EntityId, val paused: Boolean? = null, val deputy: EntityId? = null) : SocietyOrder
    /** Puts off or takes back something that was arranged. */
    data class Appointment(override val id: EntityId, override val actor: EntityId, val date: EntityId, val postpone: Boolean) : SocietyOrder
    data class Post(override val id: EntityId, override val actor: EntityId, val person: EntityId, val posting: ServicePosting) : SocietyOrder
    data class Revoke(override val id: EntityId, override val actor: EntityId, val routine: EntityId) : SocietyOrder
    /** Writes a message. [chat] may be the id of a direct chat that does not exist yet. */
    data class Say(override val id: EntityId, override val actor: EntityId, val chat: EntityId, val text: String) : SocietyOrder
    /** Answers a proposal in a chat. Only this carries out what the message has prepared. */
    data class Decide(override val id: EntityId, override val actor: EntityId, val chat: EntityId, val message: Long, val accept: Boolean) : SocietyOrder
    /** A captured player decides what to do. */
    data class Endure(override val id: EntityId, override val actor: EntityId, val action: CaptiveAction) : SocietyOrder
    /** Talks about somebody of the own side who is held. */
    data class Negotiate(override val id: EntityId, override val actor: EntityId, val record: EntityId, val kind: NegotiationKind) : SocietyOrder
    /** Lets somebody go who is held by the own side. */
    data class Free(override val id: EntityId, override val actor: EntityId, val record: EntityId) : SocietyOrder
    /** A formal talk with somebody the own side holds. Nobody has to answer. */
    data class Interview(override val id: EntityId, override val actor: EntityId, val record: EntityId) : SocietyOrder
    data class Relocate(override val id: EntityId, override val actor: EntityId, val record: EntityId, val system: EntityId) : SocietyOrder
    data class Interact(override val id: EntityId, override val actor: EntityId, val other: EntityId, val interaction: Interaction) : SocietyOrder
}

object CareerRules {
    const val FOUNDING_CREDITS = 1_500L

    fun membership(world: WorldState, personId: EntityId, organization: EntityId) =
        world.membershipsByPerson[personId].orEmpty().find { it.organizationId == organization }

    fun qualifications(world: WorldState, candidate: Person, position: Position): Rejection? {
        val membership = membership(world, candidate.id, position.organizationId) ?: return Rejection.MEMBERSHIP_REQUIRED
        if (world.rules.freeAppointments) return null
        val required = world.ranksById[position.requiredRankId] ?: return null
        val rank = world.ranksById[membership.rankId]
        if (rank?.track == required.track && rank.level >= required.level) return null
        if (rank?.track != required.track || rank.level + 1 != required.level) return Rejection.QUALIFICATIONS
        val recommendations = world.recommendations.count {
            it.candidateId == candidate.id && it.positionId == position.id
        }
        return if (world.hour - membership.joinedHour >= required.serviceHours &&
            candidate.condition.experience >= required.experience && membership.assessment >= required.assessment &&
            recommendations >= required.recommendations
        ) null else Rejection.QUALIFICATIONS
    }

    /** Free posts the player could apply for today and that would be a step, not a step down: nothing below an office already held, and nobody applies in the staff they lead. */
    fun openings(world: WorldState, organization: EntityId? = null): List<Position> {
        val held = world.appointmentsByPerson[world.playerId].orEmpty().filter { it.active(world.hour) }.mapNotNull { world.positionsById[it.positionId] }
        fun level(p: Position) = world.ranksById[p.requiredRankId]?.level ?: 0
        return world.positions.filter { p -> (organization == null || p.organizationId == organization) && p.id !in world.appointmentsByPosition && world.organizationsById[p.organizationId]?.factionId == world.player.factionId &&
            held.none { h -> h.organizationId == p.organizationId && h.kind == PositionKind.LEAD || world.ranksById[h.requiredRankId]?.track == world.ranksById[p.requiredRankId]?.track && level(h) > level(p) } && qualifications(world, world.player, p) == null }
    }

    fun canFound(world: WorldState, actor: EntityId) = world.organizations.any {
        world.hasMandate(actor, it.id, Permission.ESTABLISH_ORGANIZATION)
    }
}

internal fun WorldState.recordEvent(
    kind: EventKind,
    triggerId: EntityId?,
    cause: String,
    effect: String,
    people: Set<EntityId> = emptySet(),
    organizations: Set<EntityId> = emptySet(),
    systemId: EntityId? = null,
): WorldState {
    val featured = kind.prominent && (playerId in people || kind in setOf(EventKind.CRISIS, EventKind.ORGANIZATION))
    val event = WorldEvent(
        EntityId("event.run.$nextId"), hour, kind, triggerId, people, organizations, systemId, cause, effect, featured,
    )
    return copy(chronicle = chronicle.append(event), nextId = nextId + 1)
}

val DELEGABLE = setOf(Permission.ISSUE_FLIGHT_ORDERS, Permission.COMMAND_GROUND, Permission.COMMISSION_SHIP,
    Permission.TRAIN_TROOPS, Permission.RECOMMEND)

internal class SocietyChange(private val initial: WorldState, private val order: SocietyOrder) {
    private var world = initial
    private val now = world.hour
    private val actor = world.peopleById[order.actor]

    fun apply(): OrderResult {
        val actor = actor ?: return OrderResult.Refused(Rejection.INVALID)
        if (actor.id in world.captivity && order !is SocietyOrder.Endure && order !is SocietyOrder.EditPerson && (order as? SocietyOrder.Service)?.action != DutyAction.FILE) return OrderResult.Refused(Rejection.CAPTIVE)
        val rejection = when (order) {
            is SocietyOrder.Review -> return ServiceReview.apply(world, order)
            is SocietyOrder.Say -> return ChatDesk.say(world, order)
            is SocietyOrder.Decide -> return ChatDesk.decide(world, order)
            is SocietyOrder.Service -> return DutyDesk.execute(world, order)
            is SocietyOrder.Meet -> return EncounterDesk.answer(world, order)
            is SocietyOrder.Commission -> return CommissionBoard.answer(world, order)
            is SocietyOrder.Assign -> return RoutineDesk.assign(world, order)
            is SocietyOrder.Post -> return PostingDesk.apply(world, order)
            is SocietyOrder.Entrust -> return MandateDesk.entrust(world, order)
            is SocietyOrder.Instruct -> return MandateDesk.instruct(world, order)
            is SocietyOrder.Appointment -> return ChatDesk.change(world, order)
            is SocietyOrder.Endure -> return CustodyDesk.endure(world, order)
            is SocietyOrder.Negotiate -> return CustodyDesk.negotiate(world, order)
            is SocietyOrder.Free -> return CustodyDesk.free(world, order)
            is SocietyOrder.Interview -> return CustodyDesk.interview(world, order)
            is SocietyOrder.Relocate -> return CustodyDesk.relocate(world, order)
            is SocietyOrder.Revoke -> return RoutineDesk.revoke(world, order)
            is SocietyOrder.Travel -> when (val trip = TravelRules.quote(world, actor.id, order.destination)) {
                is Quote.Blocked -> trip.reason
                is Quote.Available -> {
                    world = TravelRules.depart(world, actor.id, trip.value)
                    event(EventKind.PERSONNEL_RECORD, "Reise", "Abreise nach ${world.system(order.destination).name}", listOf(actor))
                    null
                }
            }
            is SocietyOrder.Board -> board(actor, order.fleet)
            is SocietyOrder.Rest -> rest(actor)
            is SocietyOrder.Train -> train(actor, order.skill)
            is SocietyOrder.Apply -> applyFor(actor, order.position)
            is SocietyOrder.Recommend -> recommend(actor, order.candidate, order.position)
            is SocietyOrder.Appoint -> appoint(actor, order)
            is SocietyOrder.EndAppointment -> end(actor, order.appointment)
            is SocietyOrder.Found -> found(actor, order.name.trim())
            is SocietyOrder.CreatePosition -> createPosition(actor, order)
            is SocietyOrder.Admit -> admit(actor, order.organization, order.candidate)
            is SocietyOrder.Grant -> grant(actor, order)
            is SocietyOrder.Interact -> interact(actor, order.other, order.interaction)
            is SocietyOrder.EditPerson -> editPerson(actor, order)
            is SocietyOrder.RenameOrganization -> renameOrganization(actor, order)
        }
        return if (rejection == null) OrderResult.Applied(world) else OrderResult.Refused(rejection)
    }

    private fun id(prefix: String): EntityId {
        val next = world.nextId
        world = world.copy(nextId = next + 1)
        return EntityId("$prefix.run.$next")
    }

    private fun event(
        kind: EventKind, cause: String, effect: String, participants: List<Person>,
        organization: EntityId? = null, location: EntityId? = actor?.locationId,
    ) {
        world = world.recordEvent(
            kind, order.id, cause, effect, participants.map { it.id }.toSet(), setOfNotNull(organization), location,
        )
    }

    private fun board(actor: Person, fleet: EntityId?): Rejection? {
        TravelRules.board(world, actor.id, fleet)?.let { return it }
        world = world.copy(people = world.people.map { if (it.id == actor.id) it.copy(aboard = fleet) else it })
        val text = if (fleet == null) "Von Bord gegangen" else "An Bord: ${world.fleet(fleet).name}"
        event(EventKind.PERSONNEL_RECORD, "Dienstort", text, listOf(actor))
        return null
    }

    private fun rest(actor: Person): Rejection? {
        PersonalQuarters.restBlock(world, actor.id)?.let { return it }
        val room = PersonalQuarters.current(world, actor.id) ?: return Rejection.NOT_PRESENT
        val updated = actor.copy(
            condition = actor.condition.copy(
                stress = (actor.condition.stress - room.recovery).coerceAtLeast(0),
                morale = (actor.condition.morale + 3).coerceAtMost(100),
            ),
            lastTrainingHour = now,
        )
        world = world.copy(people = world.people.map { if (it.id == actor.id) updated else it })
        event(EventKind.PERSONNEL_RECORD, room.name, "${actor.name} nimmt sich Zeit zur Erholung", listOf(actor))
        return null
    }

    private fun train(actor: Person, skill: Skill): Rejection? {
        if (actor.lastTrainingHour?.let { now - it < 24 } == true) return Rejection.COOLDOWN
        if (actor.condition.health < 40) return Rejection.QUALIFICATIONS
        val effort = if (actor.skills[Skill.DISCIPLINE] >= 60) 2 else 1
        val rest = actor.condition.stress > 60 || actor.skills[skill] == 100
        val condition = if (rest) actor.condition.copy(stress = (actor.condition.stress - 16).coerceAtLeast(0))
        else actor.condition.copy(
            experience = (actor.condition.experience + effort).coerceAtMost(10_000),
            stress = (actor.condition.stress + 4).coerceAtMost(100),
        )
        val updated = actor.copy(
            skills = if (rest) actor.skills else actor.skills.improve(skill, effort),
            condition = condition, lastTrainingHour = now,
        )
        world = world.copy(
            people = world.people.map { if (it.id == actor.id) updated else it },
            memberships = if (rest) world.memberships else world.memberships.map {
                if (it.personId == actor.id) it.copy(assessment = (it.assessment + effort).coerceAtMost(100)) else it
            },
        )
        if (actor.id == world.playerId) event(
            EventKind.TRAINING, "Dienstentwicklung", if (rest) "Erholungszeit genommen" else "${skill.label} trainiert", listOf(actor),
        )
        return null
    }

    private fun applyFor(actor: Person, positionId: EntityId): Rejection? {
        val position = world.positionsById[positionId] ?: return Rejection.INVALID
        if (positionId in world.appointmentsByPosition) return Rejection.POSITION_OCCUPIED
        if (world.applications.any { it.positionId == positionId && it.personId == actor.id }) return Rejection.ALREADY_EXISTS
        CareerRules.qualifications(world, actor, position)?.let { return it }
        val application = Application(id("application"), actor.id, positionId, now)
        world = world.copy(applications = world.applications + application)
        event(EventKind.APPLICATION, position.name, "${actor.name} hat sich beworben", listOf(actor), position.organizationId)
        return null
    }

    private fun recommend(actor: Person, candidateId: EntityId, positionId: EntityId): Rejection? {
        val position = world.positionsById[positionId] ?: return Rejection.INVALID
        val candidate = world.peopleById[candidateId] ?: return Rejection.INVALID
        if (candidate == actor) return Rejection.INVALID
        if (!world.hasAuthority(actor.id, position.organizationId, Permission.RECOMMEND)) return Rejection.AUTHORITY
        if (CareerRules.membership(world, candidate.id, position.organizationId) == null) return Rejection.MEMBERSHIP_REQUIRED
        if (world.recommendations.any { it.authorId == actor.id && it.candidateId == candidateId && it.positionId == positionId }) {
            return Rejection.ALREADY_EXISTS
        }
        val entry = Recommendation(id("recommendation"), actor.id, candidateId, positionId, now)
        world = world.copy(recommendations = world.recommendations + entry)
        event(EventKind.RECOMMENDATION, position.name, "${actor.name} empfiehlt ${candidate.name}", listOf(actor, candidate), position.organizationId)
        return null
    }

    private fun appoint(actor: Person, command: SocietyOrder.Appoint): Rejection? {
        val position = world.positionsById[command.position] ?: return Rejection.INVALID
        val candidate = world.peopleById[command.candidate] ?: return Rejection.INVALID
        if (!world.hasAuthority(actor.id, position.organizationId, Permission.APPOINT)) return Rejection.AUTHORITY
        if (candidate.id in world.captivity) return Rejection.CAPTIVE
        if (position.id in world.appointmentsByPosition) return Rejection.POSITION_OCCUPIED
        CareerRules.qualifications(world, candidate, position)?.let { return it }
        if (command.endsHour != null && command.endsHour !in now + 24..now + 5 * GalacticCalendar.YEAR) return Rejection.INVALID
        if (!world.rules.freeAppointments && world.applications.none { it.personId == candidate.id && it.positionId == position.id }) {
            return Rejection.APPLICATION_REQUIRED
        }
        val replaced = command.transferFrom?.let { id ->
            world.appointments.find { it.id == id && it.personId == candidate.id && it.active(now) } ?: return Rejection.INVALID
        }
        if (replaced != null) {
            val source = world.positionsById.getValue(checkNotNull(replaced.positionId))
            if (!world.hasAuthority(actor.id, source.organizationId, Permission.APPOINT)) return Rejection.AUTHORITY
        }
        if (position.exclusive && world.appointmentsByPerson[candidate.id].orEmpty().any {
            it.id != replaced?.id && it.active(now) && world.positionsById[it.positionId]?.exclusive == true
        }) return Rejection.INCOMPATIBLE_POST

        val appointment = Appointment(id("office"), candidate.id, candidate.factionId, position.roleId, position.id, now, command.endsHour)
        val rank = world.ranksById[position.requiredRankId]
        val membership = checkNotNull(CareerRules.membership(world, candidate.id, position.organizationId))
        val previousRank = world.ranksById[membership.rankId]
        val promotion = rank != null && (previousRank?.track != rank.track || previousRank.level < rank.level)
        world = world.copy(
            appointments = world.appointments.filterNot { it.id == replaced?.id } + appointment,
            applications = world.applications.filterNot { it.positionId == position.id },
            recommendations = world.recommendations.filterNot { it.positionId == position.id },
            memberships = if (promotion) world.memberships.map { if (it.id == membership.id) it.copy(rankId = rank.id) else it } else world.memberships,
        )
        event(if (replaced == null) EventKind.APPOINTMENT else EventKind.TRANSFER, position.name,
            "${candidate.name} übernimmt ${position.name}", listOf(actor, candidate), position.organizationId)
        if (promotion) event(EventKind.PROMOTION, position.name, "${candidate.name} wird ${rank.name}", listOf(actor, candidate), position.organizationId)
        return null
    }

    private fun end(actor: Person, appointmentId: EntityId): Rejection? {
        val appointment = world.appointments.find { it.id == appointmentId && it.active(now) } ?: return Rejection.INVALID
        val candidate = world.peopleById.getValue(appointment.personId)
        val position = world.positionsById.getValue(checkNotNull(appointment.positionId))
        val resign = actor.id == candidate.id
        if (!resign && !world.hasAuthority(actor.id, position.organizationId, Permission.APPOINT)) return Rejection.AUTHORITY
        // A post in someone's command also carries a ship or troops. They are handed back together.
        world = if (appointment.id.value.startsWith("office.service.")) ServicePosts.release(world, candidate.id)
            else world.copy(appointments = world.appointments - appointment)
        event(if (resign) EventKind.RESIGNATION else EventKind.DISMISSAL, position.name,
            "${candidate.name} scheidet aus ${position.name} aus", listOf(actor, candidate), position.organizationId)
        return null
    }

    private fun found(actor: Person, name: String): Rejection? {
        if (!validName(name)) return Rejection.INVALID
        if (!CareerRules.canFound(world, actor.id)) return Rejection.AUTHORITY
        if (world.organizations.any { it.name.equals(name, true) }) return Rejection.ALREADY_EXISTS
        val personal = world.accounts.find { it.id == actor.accountId && it.ownerId == actor.id } ?: return Rejection.INVALID
        val payment = Resources(CareerRules.FOUNDING_CREDITS, 0, 0)
        if (!world.rules.unlimitedResources && !personal.balance.covers(payment)) return Rejection.INSUFFICIENT_RESOURCES
        val organization = Organization(
            id("org"), name, "Gegründet von ${actor.name}.", actor.factionId,
            systemId = actor.locationId, ownerPersonId = actor.id, accountId = id("account"), foundedHour = now,
        )
        val director = world.rolesById.getValue(EntityId("role.director"))
        val position = Position(id("position"), organization.id, director.id, "Gründungsleitung", PositionKind.LEAD, exclusive = false)
        val membership = OrganizationMembership(id("membership"), actor.id, organization.id, now)
        val appointment = Appointment(id("office"), actor.id, actor.factionId, director.id, position.id, now)
        val account = Account(checkNotNull(organization.accountId), actor.factionId, Resources(0, 0, 0), organization.id)
        world = world.copy(
            organizations = world.organizations + organization, positions = world.positions + position,
            memberships = world.memberships + membership, appointments = world.appointments + appointment,
            accounts = world.accounts.map {
                if (it.id == personal.id && !world.rules.unlimitedResources) it.copy(balance = it.balance - payment) else it
            } + account,
        )
        event(EventKind.ORGANIZATION, "Gründungsantrag", "${actor.name} gründet $name", listOf(actor), organization.id)
        return null
    }

    private fun createPosition(actor: Person, command: SocietyOrder.CreatePosition): Rejection? {
        val organization = world.organizationsById[command.organization] ?: return Rejection.INVALID
        val name = command.name.trim()
        if (!validName(name)) return Rejection.INVALID
        if (organization.ownerPersonId != actor.id || !world.hasMandate(actor.id, organization.id, Permission.APPOINT)) {
            return Rejection.AUTHORITY
        }
        if (world.positions.any { it.organizationId == organization.id && it.name.equals(name, true) }) return Rejection.ALREADY_EXISTS
        val role = if (command.kind == PositionKind.LEAD) EntityId("role.director") else EntityId("role.staff")
        val position = Position(id("position"), organization.id, role, name, command.kind, exclusive = false)
        world = world.copy(positions = world.positions + position)
        event(EventKind.ORGANIZATION, organization.name, "Dienstposten $name eingerichtet", listOf(actor), organization.id)
        return null
    }

    private fun admit(actor: Person, organizationId: EntityId, candidateId: EntityId): Rejection? {
        val candidate = world.peopleById[candidateId] ?: return Rejection.INVALID
        val organization = world.organizationsById[organizationId] ?: return Rejection.INVALID
        if (!world.hasAuthority(actor.id, organizationId, Permission.ADMIT_MEMBER)) return Rejection.AUTHORITY
        if (CareerRules.membership(world, candidateId, organizationId) != null) return Rejection.ALREADY_EXISTS
        val trust = world.relationshipsByPerson[candidateId].orEmpty().find { it.to == actor.id }?.trust ?: 0
        if (candidate.factionId != organization.factionId ||
            candidate.id != world.playerId && !world.rules.freeAppointments && trust + candidate.personality.empathy < 65
        ) return Rejection.RELATIONSHIP_REQUIRED
        val membership = OrganizationMembership(id("membership"), candidate.id, organizationId, now, assessment = 30)
        world = world.copy(memberships = world.memberships + membership)
        event(EventKind.MEMBERSHIP, organization.name, "${candidate.name} tritt der Organisation bei", listOf(actor, candidate), organizationId)
        return null
    }

    private fun grant(actor: Person, command: SocietyOrder.Grant): Rejection? {
        val organization = world.organizationsById[command.organization] ?: return Rejection.INVALID
        val deputy = world.peopleById[command.deputy] ?: return Rejection.INVALID
        if (deputy == actor || command.hours !in 24..720 ||
            command.permission !in DELEGABLE
        ) return Rejection.INVALID
        if (!world.hasMandate(actor.id, command.organization, Permission.GRANT_MANDATE) ||
            !world.hasMandate(actor.id, command.organization, command.permission)
        ) return Rejection.AUTHORITY
        if (world.appointmentsByPerson[deputy.id].orEmpty().none {
            val position = world.positionsById[it.positionId]
            it.active(now) && position?.organizationId == command.organization && position.kind == PositionKind.DEPUTY
        }) return Rejection.QUALIFICATIONS
        if (world.delegations.any {
            it.granteeId == deputy.id && it.organizationId == command.organization &&
                it.permission == command.permission && it.endsHour > now
        }) return Rejection.ALREADY_EXISTS
        val delegation = Delegation(id("delegation"), actor.id, deputy.id, organization.id, command.permission, now, now + command.hours)
        world = world.copy(delegations = world.delegations + delegation)
        event(EventKind.DELEGATION, organization.name, "Befristete Vollmacht für ${deputy.name}", listOf(actor, deputy), organization.id)
        return null
    }

    private fun interact(actor: Person, otherId: EntityId, interaction: Interaction): Rejection? {
        val other = world.peopleById[otherId] ?: return Rejection.INVALID
        if (actor.id == otherId) return Rejection.INVALID
        // Nobody is visited, courted or trained with while the other side holds them.
        if (otherId in world.captivity) return Rejection.CAPTIVE
        val outgoing = world.relationshipsByPerson[actor.id].orEmpty().find { it.to == otherId }
        val incoming = world.relationshipsByPerson[otherId].orEmpty().find { it.to == actor.id }
        if (maxOf(outgoing?.cooldownUntil ?: 0, incoming?.cooldownUntil ?: 0) > now) return Rejection.COOLDOWN
        val shared = world.membershipsByPerson[actor.id].orEmpty().any { membership ->
            CareerRules.membership(world, other.id, membership.organizationId) != null
        }
        val together = world.together(actor.id, other.id)
        if (other.id in world.unmet || actor.id in world.unmet) return Rejection.RELATIONSHIP_REQUIRED
        if (interaction == Interaction.PARTNERSHIP) {
            if (world.circle == CircleMode.NONE && world.playerId in setOf(actor.id, otherId)) return Rejection.INVALID
            // Years lived, for clones too. Accelerated growth is not adulthood.
            if (GalacticCalendar.age(actor, now) < 18 || GalacticCalendar.age(other, now) < 18) return Rejection.NOT_ADULT
            // Command, training and custody take away the freedom to say no.
            if (Bonds.dependence(world, actor.id, other.id) != null) return Rejection.DEPENDENT
            if (world.home.distance[otherId]?.let { it > now } == true || world.home.parted[otherId]?.let { now - it < 60 * 24 } == true) return Rejection.COOLDOWN
        }
        if (interaction in setOf(Interaction.TIME_TOGETHER, Interaction.PARTNERSHIP, Interaction.TRAIN) && !together) return Rejection.NOT_PRESENT
        if (!together && !shared && outgoing == null) return Rejection.NOT_PRESENT
        if (interaction !in setOf(Interaction.CONTACT, Interaction.TALK) && outgoing == null) return Rejection.RELATIONSHIP_REQUIRED
        val types = incoming?.types.orEmpty()
        val trust = incoming?.trust ?: 0
        val sympathy = incoming?.sympathy ?: 0
        val negativeMemory = other.memories.lastOrNull { it.otherId == actor.id && now - it.hour < 336 }?.impact ?: 0
        val response = trust + sympathy + other.personality.empathy / 2 + actor.skills[Skill.DIPLOMACY] / 5 -
            other.condition.stress / 2 + negativeMemory
        val change = when (interaction) {
            Interaction.CONTACT, Interaction.TALK -> RelationshipType.ACQUAINTANCE
            Interaction.FRIENDSHIP -> if (RelationshipType.FRIEND in types) RelationshipType.CLOSE_FRIEND else RelationshipType.FRIEND
            Interaction.TIME_TOGETHER, Interaction.SUPPORT, Interaction.TRAIN -> null
            Interaction.PARTNERSHIP -> RelationshipType.PARTNER
            Interaction.COOPERATE -> RelationshipType.COLLEAGUE
        }
        val threshold = when (interaction) {
            Interaction.CONTACT, Interaction.TALK -> 4
            Interaction.FRIENDSHIP -> if (RelationshipType.FRIEND in types) 108 else 65
            Interaction.PARTNERSHIP -> 142
            Interaction.COOPERATE -> if (shared) 45 else 83
            Interaction.TIME_TOGETHER, Interaction.SUPPORT, Interaction.TRAIN -> 29
        }
        if (change in types) {
            if (interaction != Interaction.CONTACT && interaction != Interaction.TALK) return Rejection.ALREADY_EXISTS
        }
        val accepted = response >= threshold && (interaction != Interaction.PARTNERSHIP ||
            (incoming?.affection ?: 0) >= 30 && RelationshipType.CLOSE_FRIEND in types &&
                GalacticCalendar.age(actor, now) >= 18 && GalacticCalendar.age(other, now) >= 18)
        val delta = if (accepted) 4 + actor.skills[Skill.DIPLOMACY] / 18 else -2
        fun update(record: Relationship?, from: EntityId, to: EntityId): Relationship {
            val base = record ?: Relationship(id("relation"), from, to)
            return base.copy(
                trust = (base.trust + delta).coerceIn(0, 100),
                sympathy = (base.sympathy + delta).coerceIn(0, 100),
                respect = (base.respect + if (accepted && interaction in setOf(Interaction.COOPERATE, Interaction.SUPPORT, Interaction.TRAIN)) delta else 0).coerceAtMost(100),
                loyalty = (base.loyalty + if (accepted && interaction == Interaction.SUPPORT) delta else 0).coerceAtMost(100),
                affection = (base.affection + if (accepted && interaction in setOf(Interaction.TIME_TOGETHER, Interaction.FRIENDSHIP, Interaction.PARTNERSHIP)) delta else 0).coerceAtMost(100),
                rivalry = (base.rivalry + if (accepted) -1 else 2).coerceIn(0, 100),
                types = base.types + if (accepted && change != null) setOf(change) else emptySet(),
                lastInteractionHour = now, cooldownUntil = now + interaction.cooldown,
            )
        }
        val first = update(outgoing, actor.id, other.id)
        val second = update(incoming, other.id, actor.id)
        val kind = if (accepted) EventKind.RELATIONSHIP else EventKind.CONFLICT
        world = world.copy(
            relationships = world.relationships.filterNot { it.id == first.id || it.id == second.id } + listOf(first, second),
            people = world.people.map {
                val partner = when (it.id) { actor.id -> other.id; other.id -> actor.id; else -> return@map it }
                val memory = CharacterMemory(now, partner, kind, delta)
                it.copy(
                    memories = it.remembering(memory).memories,
                    skills = if (accepted && interaction == Interaction.TRAIN) it.skills.improve(Skill.COMBAT, 1) else it.skills,
                    condition = if (accepted && interaction == Interaction.SUPPORT && it.id == otherId) {
                        it.condition.copy(stress = (it.condition.stress - 8).coerceAtLeast(0))
                    } else it.condition,
                )
            },
        )
        if (accepted && interaction == Interaction.PARTNERSHIP) bondConsequences(actor, other)
        if (actor.id == world.playerId || other.id == world.playerId || change != null && change !in types) {
            event(kind, interaction.label, if (accepted) "${other.name} stimmt zu" else "${other.name} lehnt ab", listOf(actor, other))
        }
        return null
    }

    /** Nobody is separated by the rules. But the Order and a service at war do take notice. */
    private fun bondConsequences(actor: Person, other: Person) {
        val player = listOf(actor, other).find { it.id == world.playerId } ?: return
        val jedi = CareerRules.membership(world, player.id, JointCommand.jediOrder)
        if (jedi != null) {
            world = world.copy(
                memberships = world.memberships.map { if (it.id == jedi.id) it.copy(assessment = (it.assessment - 8).coerceAtLeast(0)) else it },
                relationships = world.relationships.map {
                    if (it.to == player.id && it.id.value == "rel.origin.mentor-player") it.copy(trust = (it.trust - 10).coerceAtLeast(0)) else it
                },
            )
            event(EventKind.CONFLICT, "Jedi-Orden", "Der Orden missbilligt die Bindung von ${player.name}.", listOf(player), JointCommand.jediOrder)
        }
        val partner = if (player.id == actor.id) other else actor
        val reports = ServicePosts.current(world, partner.id)?.let { post -> world.responsibilities(player.id).any { duty ->
            duty.post.kind == PositionKind.LEAD && (duty.post.organizationId == post.organizationId || world.withinOrganization(post.organizationId, duty.post.organizationId)) } } == true
        if (reports) {
            world = world.copy(people = world.people.map {
                if (it.id == player.id) it.copy(condition = it.condition.copy(reputation = (it.condition.reputation - 5).coerceAtLeast(0))) else it
            })
            event(EventKind.CONFLICT, "Interessenkonflikt", "Eine Partnerschaft im eigenen Kommando wirft Fragen auf. ${partner.name} behält Amt und Entscheidungen unabhängig davon.", listOf(player))
        }
        if (MilitaryRules.isHostileFaction(world, actor.factionId, other.factionId)) {
            world = world.copy(people = world.people.map {
                if (it.id == player.id) it.copy(condition = it.condition.copy(reputation = (it.condition.reputation - 8).coerceAtLeast(0))) else it
            })
            event(EventKind.CONFLICT, "Loyalität", "Die Verbindung über die Front hinweg kostet ${player.name} Ansehen.", listOf(player))
        }
    }

    private fun editPerson(actor: Person, command: SocietyOrder.EditPerson): Rejection? {
        if (world.rules.mode != GameMode.CREATIVE || actor.id != world.playerId) return Rejection.AUTHORITY
        val subject = world.peopleById[command.subject] ?: return Rejection.INVALID
        val name = command.name.trim()
        val pronouns = command.pronouns.trim()
        val gender = command.gender.trim()
        if (name.length !in 2..40 || pronouns.length > 24 || gender.length > 24 ||
            listOf(name, pronouns, gender).any { it.any(Char::isISOControl) }
        ) return Rejection.INVALID
        val updated = subject.copy(name = name, pronouns = pronouns, gender = gender)
        if (updated == subject) return Rejection.ALREADY_EXISTS
        world = world.copy(people = world.people.map { if (it.id == subject.id) updated else it })
        event(EventKind.PERSONNEL_RECORD, "Kreativmodus", "${updated.name}: Stammdaten angepasst", listOf(actor, subject))
        return null
    }

    private fun renameOrganization(actor: Person, command: SocietyOrder.RenameOrganization): Rejection? {
        if (world.rules.mode != GameMode.CREATIVE || actor.id != world.playerId) return Rejection.AUTHORITY
        val organization = world.organizationsById[command.organization] ?: return Rejection.INVALID
        if (!world.hasMandate(actor.id, organization.id, Permission.APPOINT)) return Rejection.AUTHORITY
        val name = command.name.trim()
        if (!validName(name)) return Rejection.INVALID
        if (world.organizations.any { it.name.equals(name, true) }) return Rejection.ALREADY_EXISTS
        world = world.copy(organizations = world.organizations.map {
            if (it.id == organization.id) it.copy(name = name) else it
        })
        event(EventKind.ORGANIZATION, "Kreativmodus", "${organization.name} heißt jetzt $name", listOf(actor), organization.id)
        return null
    }

    private fun validName(name: String) = name.length in 3..48 && name.none(Char::isISOControl)
}

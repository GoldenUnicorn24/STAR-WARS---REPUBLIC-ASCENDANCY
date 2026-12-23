package ascendancy.simulation

import ascendancy.model.*

sealed interface CompanionCommand : Order {
    data class InstallCanonicalNpcs(
        override val id: EntityId,
        override val actor: EntityId,
    ) : CompanionCommand

    data class StartMentorship(
        override val id: EntityId,
        override val actor: EntityId,
        val studentId: EntityId,
        val responsibility: String,
        val currentGoal: String,
        val plan: List<MentorPlanStep> = listOf(
            MentorPlanStep(MentoringFocus.DISCIPLINE, 55, 0, 3),
            MentorPlanStep(MentoringFocus.TACTICS, 50, 0, 2),
        ),
    ) : CompanionCommand

    data class UpdateMentorPlan(
        override val id: EntityId,
        override val actor: EntityId,
        val relationshipId: EntityId,
        val currentGoal: String? = null,
        val plan: List<MentorPlanStep>? = null,
        val status: MentorStatus? = null,
    ) : CompanionCommand

    data class RunMentoring(
        override val id: EntityId,
        override val actor: EntityId,
        val partnerId: EntityId,
        val focus: MentoringFocus,
        val actorIsMentor: Boolean = true,
    ) : CompanionCommand

    data class PersonalInteraction(
        override val id: EntityId,
        override val actor: EntityId,
        val partnerId: EntityId,
        val kind: PersonalInteractionKind,
    ) : CompanionCommand

    data class PublishHoloBroadcast(
        override val id: EntityId,
        override val actor: EntityId,
        val channel: HoloChannel,
        val headline: String,
        val body: String,
        val systemId: EntityId? = null,
    ) : CompanionCommand
}

/**
 * Real rules for Training/Mentoring, voluntary off-duty relationships (strictly separated from military rank/service),
 * canonical interactive NPCs (Obi-Wan, Rex, Ahsoka, Yularen, Padmé, Anakin), and HoloNet expansion.
 */
object LivingCompanionsDesk {
    const val MENTORING_COOLDOWN_HOURS = 24L
    const val MAX_BROADCASTS = 64

    fun handle(world: WorldState, order: CompanionCommand): OrderResult = when (order) {
        is CompanionCommand.InstallCanonicalNpcs -> installCanonicalNpcs(world, order)
        is CompanionCommand.StartMentorship -> startMentorship(world, order)
        is CompanionCommand.UpdateMentorPlan -> updateMentorPlan(world, order)
        is CompanionCommand.RunMentoring -> runMentoring(world, order)
        is CompanionCommand.PersonalInteraction -> personalInteraction(world, order)
        is CompanionCommand.PublishHoloBroadcast -> publishBroadcast(world, order)
    }

    private fun installCanonicalNpcs(world: WorldState, order: CompanionCommand.InstallCanonicalNpcs): OrderResult {
        val republic = world.factions.firstOrNull { it.allegiance == Allegiance.REPUBLIC } ?: return OrderResult.Refused(Rejection.INVALID)
        val roster = CanonicalNpcCatalog.createRoster(republic.id, world.systemsById)
        val missing = roster.filter { it.id !in world.peopleById }
        if (missing.isEmpty()) return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        val newRels = mutableListOf<Relationship>()
        var nextSeq = world.nextId
        for (npc in missing) {
            if (world.relationships.none { it.from == world.playerId && it.to == npc.id }) {
                newRels += Relationship(EntityId("rel.run.${nextSeq++}"), world.playerId, npc.id, trust = 35, sympathy = 35, respect = 45, types = setOf(RelationshipType.ACQUAINTANCE))
                newRels += Relationship(EntityId("rel.run.${nextSeq++}"), npc.id, world.playerId, trust = 35, sympathy = 35, respect = 40, types = setOf(RelationshipType.ACQUAINTANCE))
            }
        }
        val broadcast = HoloBroadcast(
            id = EntityId("holo.run.${nextSeq++}"),
            hour = world.hour,
            channel = HoloChannel.FLEET_NET,
            headline = "Schlüsselfiguren der Republik im aktiven Dienst",
            body = "${missing.joinToString(", ") { it.name }} sind über das HoloNet und im System erreichbar.",
            systemId = world.player.locationId,
            authorId = order.actor,
        )
        val updated = PortraitAssignments.initialize(world.copy(
            nextId = nextSeq,
            people = world.people + missing,
            relationships = world.relationships + newRels,
            holoBroadcasts = (world.holoBroadcasts + broadcast).takeLast(MAX_BROADCASTS),
        )).recordEvent(
            EventKind.PERSONNEL_RECORD, order.id, "Kanonische Kontakte",
            "${missing.size} bekannte Persönlichkeiten im HoloNet registriert",
            setOf(order.actor), emptySet(), world.player.locationId,
        )
        return OrderResult.Applied(updated)
    }

    private fun bumpSkill(skills: CharacterSkills, skill: Skill, delta: Int): CharacterSkills = skills.copy(scores = skills.scores + (skill to (skills[skill] + delta).coerceAtMost(100)))

    private fun runMentoring(world: WorldState, order: CompanionCommand.RunMentoring): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        val partner = world.peopleById[order.partnerId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (actor.id == partner.id) return OrderResult.Refused(Rejection.INVALID)
        if (!world.together(actor.id, partner.id)) return OrderResult.Refused(Rejection.NOT_PRESENT)
        val mentor = if (order.actorIsMentor) actor else partner
        val student = if (order.actorIsMentor) partner else actor
        val mentorRank = ServicePosts.rank(world, mentor.id)?.level ?: 0
        val studentRank = ServicePosts.rank(world, student.id)?.level ?: 0
        val skillGap = mentor.skills[order.focus.skill] - student.skills[order.focus.skill]
        if (skillGap <= 0 && mentorRank <= studentRank) return OrderResult.Refused(Rejection.AUTHORITY)
        if (order.focus == MentoringFocus.DISCIPLINE) {
            val studentIsJedi = world.membershipsByPerson[student.id].orEmpty().any { it.organizationId == EntityId("org.jedi") }
            val mentorIsJedi = world.membershipsByPerson[mentor.id].orEmpty().any { it.organizationId == EntityId("org.jedi") }
            if (studentIsJedi && !mentorIsJedi && skillGap < 10) return OrderResult.Refused(Rejection.AUTHORITY)
        }
        if (mentor.condition.stress >= 90 || student.condition.stress >= 90) return OrderResult.Refused(Rejection.COOLDOWN)
        val recent = world.mentoringLog.lastOrNull { (it.mentorId == mentor.id && it.studentId == student.id) || (it.mentorId == student.id && it.studentId == mentor.id) }
        if (recent != null && world.hour - recent.hour < MENTORING_COOLDOWN_HOURS) return OrderResult.Refused(Rejection.COOLDOWN)
        val gap = skillGap.coerceAtLeast(0)
        val gain = if (gap >= 15) 2 else 1
        var nextSeq = world.nextId
        val session = MentoringSession(
            id = EntityId("mentor.run.${nextSeq++}"),
            mentorId = mentor.id,
            studentId = student.id,
            focus = order.focus,
            hour = world.hour,
            skillGain = gain,
            note = "${mentor.name} schult ${student.name} in ${order.focus.label} (+$gain)",
        )
        val activeRel = world.mentorRelationships.firstOrNull {
            it.mentorId == mentor.id && it.studentId == student.id && it.status == MentorStatus.ACTIVE
        }
        val recentLog = world.mentoringLog.lastOrNull { it.mentorId == mentor.id && it.studentId == student.id && world.hour - it.hour < 24L }
        val recentRel = activeRel?.lastSessionHour?.let { world.hour - it < 24L } == true
        if (recentLog != null || recentRel) return OrderResult.Refused(Rejection.COOLDOWN)
        val updatedPeople = world.people.map {
            when (it.id) {
                student.id -> it.copy(skills = bumpSkill(it.skills, order.focus.skill, gain), lastTrainingHour = world.hour, condition = it.condition.copy(stress = (it.condition.stress + 6).coerceAtMost(100)))
                mentor.id -> it.copy(condition = it.condition.copy(stress = (it.condition.stress + 4).coerceAtMost(100)))
                else -> it
            }
        }
        val (updatedRels, seqAfter) = adjustMutualBond(world.relationships, actor.id, partner.id, nextSeq, trustDelta = 4, respectDelta = 5, sympathyDelta = 2, affectionDelta = 0, addType = null)
        val updatedMentorRels = if (activeRel == null) world.mentorRelationships else world.mentorRelationships.map { rel ->
            if (rel.id != activeRel.id) rel else {
                val nextPlan = rel.plan.map { step ->
                    if (step.focus == order.focus && !step.completed) step.copy(completedSessions = step.completedSessions + 1) else step
                }
                val allDone = nextPlan.isNotEmpty() && nextPlan.all { it.completed }
                val nextGoal = if (allDone) "Ausbildungsplan abgeschlossen" else nextPlan.firstOrNull { !it.completed }?.let { "Ziel: ${it.focus.label} (${it.completedSessions}/${it.requiredSessions})" } ?: rel.currentGoal
                rel.copy(
                    status = if (allDone) MentorStatus.COMPLETED else rel.status,
                    currentGoal = nextGoal,
                    plan = nextPlan,
                    history = (rel.history + "Stunde ${world.hour}h: ${order.focus.label} (+$gain)").takeLast(32),
                    lastSessionHour = world.hour,
                )
            }
        }
        val next = world.copy(
            nextId = seqAfter,
            people = updatedPeople,
            relationships = updatedRels,
            mentoringLog = (world.mentoringLog + session).takeLast(64),
            mentorRelationships = updatedMentorRels,
        ).recordEvent(
            EventKind.TRAINING, order.id, "${mentor.name} & ${student.name}", session.note,
            setOf(mentor.id, student.id), emptySet(), actor.locationId,
        )
        return OrderResult.Applied(next)
    }

    /** Voluntary off-duty relationships: strictly separated from military rank, command or service orders. */
    private fun personalInteraction(world: WorldState, order: CompanionCommand.PersonalInteraction): OrderResult {
        val actor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        val partner = world.peopleById[order.partnerId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (actor.id == partner.id) return OrderResult.Refused(Rejection.INVALID)
        if (!world.together(actor.id, partner.id)) return OrderResult.Refused(Rejection.NOT_PRESENT)
        // CircleMode.NONE means no starting companion, NOT an eternal ban on later voluntary adult relationships.
        // Youth protection remains absolute: romantic interactions strictly require both parties >= 18.
        if (order.kind.romantic && (GalacticCalendar.age(actor, world.hour) < 18 || GalacticCalendar.age(partner, world.hour) < 18)) {
            return OrderResult.Refused(Rejection.NOT_ADULT)
        }
        if (order.kind.romantic && Bonds.dependence(world, actor.id, partner.id) != null) return OrderResult.Refused(Rejection.DEPENDENT)
        val recentInteraction = world.chronicle.recent.lastOrNull { ev ->
            ev.kind == EventKind.RELATIONSHIP && actor.id in ev.people && partner.id in ev.people && world.hour - ev.hour < 12L
        }
        if (recentInteraction != null) return OrderResult.Refused(Rejection.COOLDOWN)

        val partnerRel = world.relationships.firstOrNull { it.from == partner.id && it.to == actor.id }
        val currentTrust = partnerRel?.trust ?: 30
        val currentSympathy = partnerRel?.sympathy ?: 30
        // Real NPC agency: overloaded partner politely defers; unready partner declines romantic proposal without any service penalty
        if (partner.condition.stress >= 85) {
            val deferred = world.recordEvent(
                EventKind.RELATIONSHIP, order.id, "${actor.name} & ${partner.name}",
                "${partner.name} verschiebt das Treffen wegen hoher Dienstlast (kein Dienstnachteil)",
                setOf(actor.id, partner.id), emptySet(), actor.locationId,
            )
            return OrderResult.Applied(deferred)
        }
        if (order.kind.romantic && (currentTrust < 45 || currentSympathy < 50)) {
            val declined = world.recordEvent(
                EventKind.RELATIONSHIP, order.id, "${actor.name} & ${partner.name}",
                "${partner.name} lehnt eine romantische Vertiefung derzeit höflich ab — kein Einfluss auf Dienst oder Rechte",
                setOf(actor.id, partner.id), emptySet(), actor.locationId,
            )
            return OrderResult.Applied(declined)
        }

        val (t, s, r, a, type) = when (order.kind) {
            PersonalInteractionKind.OFF_DUTY_DINNER -> Tuple5(3, 6, 2, 0, RelationshipType.FRIEND)
            PersonalInteractionKind.COUNSEL -> Tuple5(6, 4, 4, 0, null)
            PersonalInteractionKind.RECONCILE -> Tuple5(8, 5, 3, 0, null)
            PersonalInteractionKind.DEEPEN_BOND -> Tuple5(5, 7, 3, 10, RelationshipType.CLOSE_FRIEND)
        }
        val (updatedRels, nextSeq) = adjustMutualBond(world.relationships, actor.id, partner.id, world.nextId, t, r, s, a, type)
        val updatedPeople = world.people.map {
            if (it.id == actor.id || it.id == partner.id) it.copy(condition = it.condition.copy(stress = (it.condition.stress - 5).coerceAtLeast(0))) else it
        }
        val next = world.copy(
            nextId = nextSeq,
            people = updatedPeople,
            relationships = updatedRels,
        ).recordEvent(
            EventKind.RELATIONSHIP, order.id, "${actor.name} & ${partner.name}",
            "${order.kind.label} (einvernehmlich außerhalb des Dienstes)",
            setOf(actor.id, partner.id), emptySet(), actor.locationId,
        )
        return OrderResult.Applied(next)
    }

    private data class Tuple5(val t: Int, val s: Int, val r: Int, val a: Int, val type: RelationshipType?)

    private fun adjustMutualBond(
        existing: List<Relationship>,
        a: EntityId,
        b: EntityId,
        startSeq: Long,
        trustDelta: Int,
        respectDelta: Int,
        sympathyDelta: Int,
        affectionDelta: Int,
        addType: RelationshipType?,
    ): Pair<List<Relationship>, Long> {
        var seq = startSeq
        val list = existing.toMutableList()
        for ((from, to) in listOf(a to b, b to a)) {
            val idx = list.indexOfFirst { it.from == from && it.to == to }
            if (idx >= 0) {
                val cur = list[idx]
                list[idx] = cur.copy(
                    trust = (cur.trust + trustDelta).coerceIn(0, 100),
                    respect = (cur.respect + respectDelta).coerceIn(0, 100),
                    sympathy = (cur.sympathy + sympathyDelta).coerceIn(0, 100),
                    affection = (cur.affection + affectionDelta).coerceIn(0, 100),
                    types = if (addType != null) cur.types + addType else cur.types,
                )
            } else {
                list += Relationship(
                    id = EntityId("rel.run.${seq++}"),
                    from = from,
                    to = to,
                    trust = (30 + trustDelta).coerceIn(0, 100),
                    respect = (30 + respectDelta).coerceIn(0, 100),
                    sympathy = (30 + sympathyDelta).coerceIn(0, 100),
                    affection = affectionDelta.coerceIn(0, 100),
                    types = setOfNotNull(RelationshipType.ACQUAINTANCE, addType),
                )
            }
        }
        return list to seq
    }

    private fun publishBroadcast(world: WorldState, order: CompanionCommand.PublishHoloBroadcast): OrderResult {
        val headline = order.headline.trim()
        val body = order.body.trim()
        if (headline.length !in 3..120 || body.length !in 3..600 || headline.any(Char::isISOControl) || body.any(Char::isISOControl)) {
            return OrderResult.Refused(Rejection.INVALID)
        }
        if (order.systemId != null && order.systemId !in world.systemsById) return OrderResult.Refused(Rejection.INVALID)
        val hasOfficialRole = world.responsibilities(order.actor).any { it.military || it.post.kind == PositionKind.LEAD }
        val isJedi = world.membershipsByPerson[order.actor].orEmpty().any { it.organizationId == EntityId("org.jedi") }
        val authorized = when (order.channel) {
            HoloChannel.CIVIL_WIRE -> true
            HoloChannel.JEDI_ARCHIVE -> isJedi
            HoloChannel.SENATE, HoloChannel.FRONT_DISPATCH, HoloChannel.FLEET_NET -> hasOfficialRole
        }
        if (!authorized) return OrderResult.Refused(Rejection.AUTHORITY)
        val recentPost = world.holoBroadcasts.lastOrNull { it.authorId == order.actor && world.hour - it.hour < 6L }
        if (recentPost != null) return OrderResult.Refused(Rejection.COOLDOWN)
        val id = EntityId("holo.run.${world.nextId}")
        val entry = HoloBroadcast(id, world.hour, order.channel, headline, body, order.systemId, order.actor)
        val next = world.copy(
            nextId = world.nextId + 1,
            holoBroadcasts = (world.holoBroadcasts + entry).takeLast(MAX_BROADCASTS),
        ).recordEvent(
            EventKind.PERSONNEL_RECORD, order.id, order.channel.label, headline,
            setOf(order.actor), emptySet(), order.systemId,
        )
        return OrderResult.Applied(next)
    }

    private fun startMentorship(world: WorldState, order: CompanionCommand.StartMentorship): OrderResult {
        val mentor = world.peopleById[order.actor] ?: return OrderResult.Refused(Rejection.INVALID)
        val student = world.peopleById[order.studentId] ?: return OrderResult.Refused(Rejection.INVALID)
        if (mentor.id == student.id || mentor.factionId != student.factionId) return OrderResult.Refused(Rejection.AUTHORITY)
        if (!world.together(mentor.id, student.id)) return OrderResult.Refused(Rejection.NOT_PRESENT)
        val mentorRank = ServicePosts.rank(world, mentor.id)?.level ?: 0
        val studentRank = ServicePosts.rank(world, student.id)?.level ?: 0
        if (mentorRank <= studentRank && mentor.skills.scores.values.average() <= student.skills.scores.values.average()) {
            return OrderResult.Refused(Rejection.AUTHORITY)
        }
        if (world.mentorRelationships.any { it.mentorId == mentor.id && it.studentId == student.id && it.status == MentorStatus.ACTIVE }) {
            return OrderResult.Refused(Rejection.ALREADY_EXISTS)
        }
        val resp = order.responsibility.trim().takeIf { it.length in 2..60 && it.none(Char::isISOControl) }
            ?: return OrderResult.Refused(Rejection.INVALID)
        val goal = order.currentGoal.trim().takeIf { it.length in 2..80 && it.none(Char::isISOControl) }
            ?: return OrderResult.Refused(Rejection.INVALID)
        val relId = EntityId("mentor.run.${world.nextId}")
        val rel = MentorRelationship(
            id = relId,
            mentorId = mentor.id,
            studentId = student.id,
            responsibility = resp,
            startedHour = world.hour,
            status = MentorStatus.ACTIVE,
            currentGoal = goal,
            plan = order.plan.ifEmpty { listOf(MentorPlanStep(MentoringFocus.TACTICS, 50, 0, 2)) },
            history = listOf("Stunde ${world.hour}h: Mentorat begonnen ($resp)"),
        )
        val next = world.copy(
            nextId = world.nextId + 1,
            mentorRelationships = world.mentorRelationships + rel,
        ).recordEvent(
            EventKind.TRAINING, order.id, "${mentor.name} & ${student.name}",
            "Mentorat begonnen: $resp (Ziel: $goal)",
            setOf(mentor.id, student.id), emptySet(), mentor.locationId,
        )
        return OrderResult.Applied(next)
    }

    private fun updateMentorPlan(world: WorldState, order: CompanionCommand.UpdateMentorPlan): OrderResult {
        val rel = world.mentorRelationships.singleOrNull { it.id == order.relationshipId } ?: return OrderResult.Refused(Rejection.INVALID)
        if (order.actor != rel.mentorId) return OrderResult.Refused(Rejection.AUTHORITY)
        val newGoal = order.currentGoal?.trim()?.takeIf { it.length in 2..80 && it.none(Char::isISOControl) } ?: rel.currentGoal
        val newStatus = order.status ?: rel.status
        val newPlan = order.plan ?: rel.plan
        val updated = rel.copy(
            currentGoal = newGoal,
            plan = newPlan,
            status = newStatus,
            history = (rel.history + "Stunde ${world.hour}h: Plan/Status aktualisiert (${newStatus.label} · $newGoal)").takeLast(32),
        )
        val next = world.copy(
            mentorRelationships = world.mentorRelationships.map { if (it.id == rel.id) updated else it },
        ).recordEvent(
            EventKind.TRAINING, order.id, rel.responsibility,
            "Ausbildungsplan aktualisiert (${newStatus.label})",
            setOf(rel.mentorId, rel.studentId), emptySet(), world.peopleById[rel.mentorId]?.locationId ?: world.player.locationId,
        )
        return OrderResult.Applied(next)
    }
}

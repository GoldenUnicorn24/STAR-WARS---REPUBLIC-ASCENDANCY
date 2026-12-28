package ascendancy.simulation

import ascendancy.model.*

enum class DutyAction { ACCEPT, DECLINE, DIRECT, CAREFUL, TEACH, ABORT, FILE, STEP }

object DutyDesk {
    private data class Brief(val skill: Skill, val drill: String, val dispute: String, val review: String)

    /** The office decides, not only the organization: a clerk of the committee stands no bridge watch, and neither does an admiral. */
    private fun brief(post: Position, org: EntityId) = if (post.id.value == "position.council-clerk") Brief(Skill.ADMINISTRATION, "Vorlage für den Ausschuss", "Zwischen zwei Ressorts vermitteln", "Versorgungszahlen prüfen") else when (org.value) {
        "org.gar" -> Brief(Skill.TACTICS, "Kamino · Zugsimulation", "Plätze im Transporter verteilen", "Landemanifest prüfen")
        "org.militia" -> Brief(Skill.LEADERSHIP, "Evakuierungsübung", "Gemeinden am Sammelpunkt vermitteln", "Schutzräume abgleichen")
        "org.jedi" -> Brief(Skill.DISCIPLINE, "Tempel · Konzentrationsprüfung", "Asylgesuch vermitteln", "Zeugenaussagen vergleichen")
        "org.cis-fleet" -> Brief(Skill.STRATEGY, "Droidenstaffeln koordinieren", "Gilden über Geleitschutz einigen", "Fertigungslose kontrollieren")
        "org.kdy" -> Brief(Skill.ADMINISTRATION, "Abnahme am Orbitalring", "Liegezeiten verhandeln", "Werftkapazität prüfen")
        "org.trade" -> Brief(Skill.ECONOMICS, "Transitplanung", "Zivile Durchfahrt vermitteln", "Frachtlisten prüfen")
        else -> Brief(Skill.STRATEGY, if (post.kind == PositionKind.LEAD) "Lagevortrag · Führungsstab" else "Brückenwache · Navigation", "Geleitfenster aushandeln", "Korridorlage auswerten")
    }

    fun current(w: WorldState): Duty? {
        val record = w.service
        record.active?.let { return it }
        if (w.playerId in w.captivity) return null
        if (w.hour < record.available) return null
        // Several offices take turns, so neither the Order nor the command disappears behind the other.
        val posts = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }
            .mapNotNull { w.positionsById[it.positionId] }.filter { w.organizationsById[it.organizationId]?.factionId == w.player.factionId }
        val commands = posts.filter { post -> w.responsibilities(w.playerId).any { it.post == post && it.fleets.isNotEmpty() } }
        val post = when {
            posts.isEmpty() -> return null
            posts.size > 1 && commands.isNotEmpty() && posts.size > commands.size ->
                if (record.serial % 3 != 0L) commands[(record.serial % commands.size).toInt()] else (posts - commands.toSet()).first()
            else -> posts[(record.serial % posts.size).toInt()]
        }
        val org = post.organizationId
        val issuer = w.relationships.find { it.from == w.playerId && RelationshipType.SUPERVISOR in it.types &&
            w.peopleById[it.to]?.factionId == w.player.factionId }?.to
            ?: w.memberships.firstOrNull { it.organizationId == org && it.personId != w.playerId }?.personId
            ?: w.people.firstOrNull { it.factionId == w.player.factionId && it.id != w.playerId }?.id ?: return null
        if (post.id.value in SIMPLE) return DutyChains.shift(w, org, issuer)
        if (record.qualified && post in commands && (record.serial % 4 != 2L || posts.size > 1)) DutyChains.military(w, org, issuer)?.let { return it }
        if (record.qualified && org == JointCommand.jediOrder && (record.serial % 2 == 1L || posts.size > 1)) DutyChains.inquiry(w, org, issuer)?.let { return it }
        val b = brief(post, org)
        val systems = w.systems.filter { it.controllerId == w.player.factionId }
        val remote = systems.getOrNull((record.serial % systems.size.coerceAtLeast(1)).toInt())
        val local = w.system(w.player.locationId)
        val index = ((record.serial - 1) % 4).toInt()
        val fleet = w.fleets.firstOrNull { w.canCommand(w.playerId, it) && it.factionId == w.player.factionId &&
            w.missions.none { m -> m.fleetId == it.id && m.status == MissionStatus.ACTIVE } }
        val team = w.groundFormations.firstOrNull {
            !it.garrison && it.commanderId == w.playerId && it.organizationId == org && w.canCommandGround(w.playerId, it) &&
                it.embarkedFleetId == null && it.totalElements > 0 && w.activeGroundOpFor(it.id) == null
        }
        val port = fleet?.let { f -> systems.firstOrNull { it.id != f.systemId &&
            MilitaryRules.issueMission(w, w.playerId, f.id, MissionKind.PATROL, it.id) is Quote.Available } }
        fun job(kind: DutyKind, name: String, skill: Skill, place: StarSystem = remote ?: local) =
            Duty(record.serial, org, issuer, place.id, place.controllerId, kind, name, skill,
                required = record.qualified && kind == DutyKind.TRAINING && org.value in
                    setOf("org.first", "org.cis-fleet", "org.gar", "org.militia"),
                fleet = if (kind == DutyKind.PATROL) fleet?.id else null)
        return when {
            index == 3 && DutyKind.REUNION !in record.passed -> if (record.promise == "promise.listen" ||
                record.promise == null && w.player.skills[Skill.DIPLOMACY] >= 45)
                job(DutyKind.REUNION, "Wiedersehen · ein vertrauliches Gespräch", Skill.DIPLOMACY, local)
            else job(DutyKind.REUNION, "Rückfrage zum Prüfprotokoll", Skill.DISCIPLINE, local)
            index == 3 && team != null && team.supply >= 5 && w.system(team.systemId).controllerId == team.factionId ->
                job(DutyKind.TRAINING, "Schutzdienst · ${team.name}", Skill.LEADERSHIP, w.system(team.systemId)).copy(unit = team.id)
            index == 3 && port != null -> job(DutyKind.PATROL, "Patrouille · ${fleet.name}", Skill.TACTICS, port)
            index == 0 -> job(DutyKind.TRAINING, b.drill, b.skill, local)
            index == 1 -> systems.filter { (it.economy?.security ?: 100) < 45 }.let { list -> list.getOrNull((record.serial % list.size.coerceAtLeast(1)).toInt()) }?.takeIf { record.serial > 4 }
                ?.let { job(DutyKind.MEDIATION, "Unruhen auf ${it.name} schlichten", Skill.DIPLOMACY, it) } ?: job(DutyKind.MEDIATION, b.dispute, Skill.DIPLOMACY)
            else -> systems.filter { it.economy?.rebuild != null }.let { list -> list.getOrNull((record.serial % list.size.coerceAtLeast(1)).toInt()) }?.takeIf { record.serial > 4 }
                ?.let { job(DutyKind.AUDIT, "Kriegsschäden auf ${it.name} aufnehmen", Skill.INTELLIGENCE, it) } ?: job(DutyKind.AUDIT, b.review, Skill.INTELLIGENCE)
        }
    }

    /**
     * The offers a command can choose from. The first one is [current]. The others are further real tasks of the same command, so that
     * building, escorting and fighting are always a choice and never the links of a single chain.
     */
    fun offers(w: WorldState): List<Duty> {
        val lead = current(w) ?: return emptyList()
        if (w.service.active != null) return emptyList()
        val post = w.responsibilities(w.playerId).firstOrNull { it.fleets.isNotEmpty() || it.yards.isNotEmpty() }?.post ?: return listOf(lead)
        return (listOf(lead) + DutyChains.options(w, post.organizationId, lead.issuer)).distinctBy { it.kind }
    }

    private val SIMPLE = setOf("position.gar-trooper", "position.gar-sergeant", "position.harbor-hand", "position.harbor-lead")

    private fun valid(w: WorldState, d: Duty): Boolean {
        val chain = d.steps.isNotEmpty()
        val controller = w.systemsById[d.system]?.controllerId ?: return false
        // A front may move during a campaign. A civil destination that falls to the enemy can no longer be entered.
        val open = if (chain) d.fleet != null || !MilitaryRules.isHostileFaction(w, w.player.factionId, controller) else controller == d.control
        if (!open ||
            w.peopleById[d.issuer]?.factionId != w.player.factionId ||
            w.organizationsById[d.organization]?.factionId != w.player.factionId ||
            w.appointmentsByPerson[w.playerId].orEmpty().none {
                it.active(w.hour) && w.positionsById[it.positionId]?.organizationId == d.organization
            }) return false
        if (chain && d.fleet != null) {
            val fleet = w.fleetsById[d.fleet] ?: return false
            return w.canCommand(w.playerId, fleet) && (d.unit == null || w.formationsById[d.unit]?.let { w.canCommandGround(w.playerId, it) } == true)
        }
        if (d.unit != null) {
            val team = w.formationsById[d.unit] ?: return false
            return team.systemId == d.system && team.supply >= 5 && team.totalElements > 0 &&
                team.embarkedFleetId == null && w.activeGroundOpFor(team.id) == null && w.canCommandGround(w.playerId, team)
        }
        val fleet = d.fleet ?: return true
        return w.fleetsById[fleet]?.let { w.canCommand(w.playerId, it) && !w.shipsByFleet[fleet].isNullOrEmpty() } == true &&
            (d.mission == null || w.missions.any { it.id == d.mission && it.status != MissionStatus.CANCELLED })
    }

    fun hours(d: Duty, careful: Boolean) = when (d.kind) {
        DutyKind.TRAINING -> 36
        DutyKind.REUNION -> 12
        DutyKind.PATROL -> 24
        DutyKind.AUDIT -> 48
        DutyKind.MEDIATION -> 24
        else -> d.steps.sumOf { it.hours }
    } + if (careful) 24 else 0

    /** Preparation costs a day. Leading a team costs half a day and needs a team. */
    internal fun extraHours(choice: DutyAction) = when (choice) { DutyAction.CAREFUL -> 24; DutyAction.TEACH -> 12; else -> 0 }

    fun hours(d: Duty, choice: DutyAction) = hours(d, false) + extraHours(choice)

    /** An instructor still needs someone to instruct: a unit on this job or colleagues on site. */
    fun canLeadTeam(w: WorldState, d: Duty) = w.service.instructor && (d.unit != null || d.fleet != null ||
        w.memberships.any { m -> m.organizationId == d.organization && m.personId != w.playerId && m.personId != d.issuer && m.personId !in w.unmet &&
            w.together(w.playerId, m.personId) })

    /** People with a name for solving problems are sent the harder ones. Circumstances differ per assignment and are known beforehand. */
    fun difficulty(w: WorldState, d: Duty): Int {
        val local = w.system(d.system).economy
        val experience = if (d.serial <= 8) 0 else (w.service.successes / 3).coerceAtMost(16)
        val circumstances = if (d.serial <= 8) 0 else kotlin.random.Random(w.seed xor d.serial * 7919L).nextInt(-8, 13)
        return 48 + (d.serial % 5).toInt() * 2 + (if (local?.shortage == true) 4 else 0) + experience + circumstances +
            if (d.serial > 8 && (local?.security ?: 100) < 45) 4 else 0
    }

    fun score(w: WorldState, d: Duty, choice: DutyAction): Int {
        val readiness = w.formationsById[d.unit]?.let { (it.readiness - 75) / 5 } ?: 0
        val strain = if (d.serial <= 8) 0 else (w.player.condition.stress - 50).coerceAtLeast(0) / 5
        return readiness + w.player.skills[d.skill] - strain + (if (w.service.qualified) 5 else 0) - difficulty(w, d) +
            when (choice) {
                // Real assignments offer less room to prepare away every risk than the introductory exercises.
                DutyAction.CAREFUL -> if (d.steps.isEmpty()) 22 else 14
                DutyAction.TEACH -> if (d.steps.isEmpty()) 14 else 10
                else -> 0
            }
    }

    internal fun judge(w: WorldState, d: Duty): DutyPhase {
        val choice = DutyAction.entries.find { it.name == d.approach } ?: if (d.thorough) DutyAction.CAREFUL else DutyAction.DIRECT
        val score = score(w, d, choice)
        return when { score >= 0 -> DutyPhase.SUCCESS; score >= -8 -> DutyPhase.PARTIAL; else -> DutyPhase.FAILURE }
    }

    internal fun execute(w: WorldState, cmd: SocietyOrder.Service): OrderResult {
        val invalid = OrderResult.Refused(Rejection.INVALID)
        val d = (if (cmd.action == DutyAction.ACCEPT && cmd.kind != null) offers(w).find { it.kind == cmd.kind } else current(w)) ?: return invalid
        val record = w.service
        if (cmd.actor != w.playerId || cmd.serial != d.serial) return invalid
        fun save(next: Duty, base: WorldState = w) = OrderResult.Applied(base.copy(service = record.copy(active = next)))
        return when (cmd.action) {
            DutyAction.FILE -> if (!d.phase.terminal) invalid else OrderResult.Applied(w.copy(service = record.copy(
                active = null, serial = record.serial + 1, last = "${d.title} · ${d.phase.label}",
                available = if (d.phase == DutyPhase.CANCELLED) w.hour + 24 else w.hour)))
            DutyAction.ACCEPT -> if (d.phase != DutyPhase.OFFER || !valid(w, d)) invalid else if (d.steps.isEmpty()) save(
                d.copy(phase = DutyPhase.ASSIGNED, deadline = w.hour + 120, startHour = w.hour)) else {
                val accepted = d.copy(phase = DutyPhase.ASSIGNED, deadline = DutyChains.deadline(w, d), startHour = w.hour, mark = w.nextId)
                OrderResult.Applied(DutyChains.progress(w.copy(service = record.copy(active = accepted))))
            }
            DutyAction.DECLINE, DutyAction.ABORT -> {
                if (d.phase.terminal || (cmd.action == DutyAction.DECLINE) != (d.phase == DutyPhase.OFFER)) invalid
                else OrderResult.Applied(finish(w, d, DutyPhase.CANCELLED))
            }
            else -> {
                if (d.phase.terminal || d.phase == DutyPhase.OFFER || !valid(w, d)) return invalid
                if (d.steps.isNotEmpty()) return when (val result = DutyChains.act(w, d, cmd.id, cmd.action)) {
                    is OrderResult.Applied -> OrderResult.Applied(DutyChains.progress(result.world))
                    else -> result
                }
                if (d.phase != DutyPhase.ASSIGNED || cmd.action == DutyAction.STEP) return invalid
                val teach = cmd.action == DutyAction.TEACH
                if (teach && !canLeadTeam(w, d)) return OrderResult.Refused(Rejection.QUALIFICATIONS)
                val careful = cmd.action != DutyAction.DIRECT
                var base = w
                var ready = w.hour + hours(d, cmd.action)
                var mission: EntityId? = null
                if (d.fleet != null) {
                    val fleet = requireNotNull(d.fleet)
                    val order = MilitaryOrder.IssueMission(cmd.id, cmd.actor, fleet, MissionKind.PATROL, d.system)
                    val issued = Simulation.dispatch(w, order)
                    if (issued !is OrderResult.Applied) return issued
                    base = issued.world
                    mission = base.missions.last().id
                    ready += (base.fleet(fleet).voyage?.arrivalHour ?: w.hour) - w.hour
                }
                save(d.copy(phase = if (mission == null) DutyPhase.WORK else DutyPhase.WAIT,
                    ready = ready, thorough = careful, approach = cmd.action.name, mission = mission), base)
            }
        }
    }

    internal fun observe(w: WorldState): WorldState =
        if (w.service.active?.let { it.steps.isNotEmpty() && !it.phase.terminal && valid(w, it) } == true) DutyChains.progress(w) else w

    internal fun tick(w: WorldState): WorldState {
        val d = w.service.active ?: return w
        if (d.phase.terminal) return w
        if (!valid(w, d)) return finish(w, d, DutyPhase.INVALID)
        val activeEmergency = d.fleet != null && d.steps.getOrNull(d.done)?.kind == StepKind.RETURN &&
            w.emergencyOrders.any { it.status == EmergencyOrderStatus.ACTIVE && it.fleetId == d.fleet }
        val effectiveDeadline = (d.deadline ?: Long.MAX_VALUE).let { base ->
            if (activeEmergency && base < Long.MAX_VALUE - 72L) base + 72L else base
        }
        if (w.hour > effectiveDeadline) return finish(w, d, if (d.outcome == DutyPhase.SUCCESS || d.outcome == DutyPhase.PARTIAL) DutyPhase.PARTIAL else DutyPhase.FAILURE)
        if (d.steps.isNotEmpty()) return DutyChains.progress(w)
        if (w.hour < (d.ready ?: Long.MAX_VALUE)) return w
        if (d.fleet != null && w.fleetsById[d.fleet]?.let {
                it.voyage != null || it.systemId != d.system || w.inBattle(it)
            } != false) return finish(w, d, DutyPhase.FAILURE)
        return finish(w, d, judge(w, d))
    }

    internal fun finish(w: WorldState, d: Duty, result: DutyPhase): WorldState {
        val chain = d.steps.isNotEmpty()
        val gain = when (result) {
            DutyPhase.SUCCESS -> if (chain && d.kind != DutyKind.SHIFT) 4 else 3
            DutyPhase.PARTIAL -> 1
            DutyPhase.FAILURE -> -2
            DutyPhase.CANCELLED -> if (d.required) -2 else if (d.phase == DutyPhase.OFFER) 0 else -1
            else -> 0
        }
        val success = result == DutyPhase.SUCCESS
        val learned = gain > 0 && (d.kind == DutyKind.TRAINING || chain)
        val record = w.service
        val condition = w.player.condition
        val updated = w.player.copy(
            skills = if (learned) w.player.skills.improve(d.skill,
                // Routine teaches less and less. Past 70 only the demanding assignments still do.
                if (!chain) gain else if (w.player.skills[d.skill] < 60 || w.player.skills[d.skill] < 85 && d.serial % 3 == 0L) 1 else 0) else w.player.skills,
            condition = condition.copy(experience = (condition.experience + gain.coerceAtLeast(0)).coerceAtMost(10000),
                reputation = (condition.reputation + gain).coerceIn(0,100)))
        val report = Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.MISSION,
            d.issuer, d.system, "${d.title} · ${result.label} · Ruf $gain", EntityId("duty.${d.serial}"))
        val history = w.dispatches + report
        val old = history.filter { it.causeId?.value?.startsWith("duty.") == true }.dropLast(32).toSet()
        return w.copy(
            nextId = w.nextId + 1, dispatches = history.filterNot { it in old },
            service = record.copy(active = d.copy(phase = result), successes = record.successes + if (success) 1 else 0,
                passed = if (success) record.passed + d.kind else record.passed),
            people = w.people.map { if (it.id == w.playerId) updated else it },
            memberships = w.memberships.map { if (it.personId == w.playerId && it.organizationId == d.organization)
                it.copy(assessment = (it.assessment + gain).coerceIn(0,100)) else it },
            relationships = w.relationships.map { if (it.from == d.issuer && it.to == w.playerId)
                it.copy(trust = (it.trust + gain).coerceIn(0,100)) else it },
            groundFormations = w.groundFormations.map { unit ->
                if (chain) unit else if (d.unit == unit.id && result in setOf(DutyPhase.SUCCESS, DutyPhase.PARTIAL, DutyPhase.FAILURE))
                    unit.copy(supply = (unit.supply - 5).coerceAtLeast(0), morale = (unit.morale + gain).coerceIn(0,100))
                else if (learned && unit.commanderId == w.playerId && unit.organizationId == d.organization && unit.systemId == d.system &&
                    unit.embarkedFleetId == null && w.activeGroundOpFor(unit.id) == null)
                    unit.copy(readiness = (unit.readiness + 3).coerceAtMost(100)) else unit
            },
            systems = w.systems.map { s ->
                val economy = s.economy
                if (s.id != d.system || !success || economy == null || d.control != w.player.factionId) s
                else when (d.kind) {
                    DutyKind.MEDIATION -> s.copy(economy = economy.copy(security = (economy.security + 1).coerceAtMost(100)))
                    DutyKind.TRAINING -> if (d.unit == null) s else s.copy(economy = economy.copy(security = (economy.security + 2).coerceAtMost(100)))
                    DutyKind.AUDIT -> s.copy(economy = economy.copy(infrastructure = (economy.infrastructure + 1).coerceAtMost(100)))
                    DutyKind.INQUIRY, DutyKind.ESCORT, DutyKind.STRIKE -> s.copy(economy = economy.copy(security = (economy.security + 2).coerceAtMost(100)))
                    DutyKind.SHIFT -> s.copy(economy = economy.copy(infrastructure = (economy.infrastructure + if (d.serial % 4 == 0L) 1 else 0).coerceAtMost(100)))
                    else -> s
                }
            },
            accounts = if (d.kind != DutyKind.SHIFT || gain <= 0) w.accounts else w.accounts.map {
                // Wages are private money and never touch the military account.
                if (it.id == w.player.accountId) it.copy(balance = it.balance + Resources(if (success) 60 else 30, 0, 0)) else it
            },
            missions = w.missions.map { if (it.id == d.mission && it.status == MissionStatus.ACTIVE)
                it.copy(status = if (gain > 0) MissionStatus.COMPLETED else MissionStatus.CANCELLED) else it },
        ).let { DutyGrants.pay(it, d.copy(phase = result)) }.recordEvent(EventKind.READINESS, EntityId("duty.${d.serial}"), d.title, "${result.label} · Ruf $gain",
            setOf(w.playerId, d.issuer), setOf(d.organization), d.system).let { EncounterDesk.afterDuty(it, d.copy(phase = result)) }
    }
}

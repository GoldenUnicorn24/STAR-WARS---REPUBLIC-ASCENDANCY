package ascendancy.simulation

import ascendancy.model.*

enum class DutyAction { ACCEPT, DECLINE, DIRECT, CAREFUL, TEACH, ABORT, FILE }

object DutyDesk {
    private data class Brief(val skill: Skill, val drill: String, val dispute: String, val review: String)

    private fun brief(org: EntityId) = when (org.value) {
        "org.gar" -> Brief(Skill.TACTICS, "Kamino · Zugsimulation", "Plätze im Transporter verteilen", "Landemanifest prüfen")
        "org.militia" -> Brief(Skill.LEADERSHIP, "Evakuierungsübung", "Gemeinden am Sammelpunkt vermitteln", "Schutzräume abgleichen")
        "org.jedi" -> Brief(Skill.DISCIPLINE, "Tempel · Konzentrationsprüfung", "Asylgesuch vermitteln", "Zeugenaussagen vergleichen")
        "org.cis-fleet" -> Brief(Skill.STRATEGY, "Droidenstaffeln koordinieren", "Gilden über Geleitschutz einigen", "Fertigungslose kontrollieren")
        "org.kdy" -> Brief(Skill.ADMINISTRATION, "Abnahme am Orbitalring", "Liegezeiten verhandeln", "Werftkapazität prüfen")
        "org.trade" -> Brief(Skill.ECONOMICS, "Transitplanung", "Zivile Durchfahrt vermitteln", "Frachtlisten prüfen")
        else -> Brief(Skill.STRATEGY, "Brückenwache · Navigation", "Geleitfenster aushandeln", "Korridorlage auswerten")
    }

    fun current(w: WorldState): Duty? {
        val record = w.service
        record.active?.let { return it }
        if (w.hour < record.available) return null
        val org = w.appointmentsByPerson[w.playerId].orEmpty().filter { it.active(w.hour) }
            .mapNotNull { w.positionsById[it.positionId]?.organizationId }
            .firstOrNull { w.organizationsById[it]?.factionId == w.player.factionId } ?: return null
        val issuer = w.relationships.find { it.from == w.playerId && RelationshipType.SUPERVISOR in it.types &&
            w.peopleById[it.to]?.factionId == w.player.factionId }?.to
            ?: w.memberships.firstOrNull { it.organizationId == org && it.personId != w.playerId }?.personId
            ?: w.people.firstOrNull { it.factionId == w.player.factionId && it.id != w.playerId }?.id ?: return null
        val b = brief(org)
        val systems = w.systems.filter { it.controllerId == w.player.factionId }
        val remote = systems.getOrNull((record.serial % systems.size.coerceAtLeast(1)).toInt())
        val local = w.system(w.player.locationId)
        val index = ((record.serial - 1) % 4).toInt()
        val fleet = w.fleets.firstOrNull { w.canCommand(w.playerId, it) && it.factionId == w.player.factionId &&
            w.missions.none { m -> m.fleetId == it.id && m.status == MissionStatus.ACTIVE } }
        val team = w.groundFormations.firstOrNull {
            it.commanderId == w.playerId && it.organizationId == org && w.canCommandGround(w.playerId, it) &&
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
            index == 1 -> job(DutyKind.MEDIATION, b.dispute, Skill.DIPLOMACY)
            else -> job(DutyKind.AUDIT, b.review, Skill.INTELLIGENCE)
        }
    }

    private fun valid(w: WorldState, d: Duty): Boolean {
        if (w.systemsById[d.system]?.controllerId != d.control ||
            w.peopleById[d.issuer]?.factionId != w.player.factionId ||
            w.organizationsById[d.organization]?.factionId != w.player.factionId ||
            w.appointmentsByPerson[w.playerId].orEmpty().none {
                it.active(w.hour) && w.positionsById[it.positionId]?.organizationId == d.organization
            }) return false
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
    } + if (careful) 24 else 0

    fun difficulty(w: WorldState, d: Duty) = 48 + (d.serial % 5).toInt() * 2 +
        if (w.system(d.system).economy?.shortage == true) 4 else 0

    internal fun execute(w: WorldState, cmd: SocietyOrder.Service): OrderResult {
        val invalid = OrderResult.Refused(Rejection.INVALID)
        val d = current(w) ?: return invalid
        val record = w.service
        if (cmd.actor != w.playerId || cmd.serial != d.serial) return invalid
        fun save(next: Duty, base: WorldState = w) = OrderResult.Applied(base.copy(service = record.copy(active = next)))
        return when (cmd.action) {
            DutyAction.FILE -> if (!d.phase.terminal) invalid else OrderResult.Applied(w.copy(service = record.copy(
                active = null, serial = record.serial + 1, last = "${d.title} · ${d.phase.label}",
                available = if (d.phase == DutyPhase.CANCELLED) w.hour + 24 else w.hour)))
            DutyAction.ACCEPT -> if (d.phase != DutyPhase.OFFER || !valid(w, d)) invalid else save(
                d.copy(phase = DutyPhase.ASSIGNED, deadline = w.hour + 120))
            DutyAction.DECLINE, DutyAction.ABORT -> {
                if (d.phase.terminal || (cmd.action == DutyAction.DECLINE) != (d.phase == DutyPhase.OFFER)) invalid
                else OrderResult.Applied(finish(w, d, DutyPhase.CANCELLED))
            }
            else -> {
                if (d.phase != DutyPhase.ASSIGNED || !valid(w, d)) return invalid
                val teach = cmd.action == DutyAction.TEACH
                if (teach && !record.instructor) return invalid
                val careful = cmd.action != DutyAction.DIRECT
                var base = w
                var ready = w.hour + hours(d, careful && !teach)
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
                    ready = ready, thorough = careful, mission = mission), base)
            }
        }
    }

    internal fun tick(w: WorldState): WorldState {
        val d = w.service.active ?: return w
        if (d.phase.terminal) return w
        if (!valid(w, d)) return finish(w, d, DutyPhase.INVALID)
        if (w.hour > (d.deadline ?: Long.MAX_VALUE)) return finish(w, d, DutyPhase.FAILURE)
        if (w.hour < (d.ready ?: Long.MAX_VALUE)) return w
        if (d.fleet != null && w.fleetsById[d.fleet]?.let {
                it.voyage != null || it.systemId != d.system || w.inBattle(it)
            } != false) return finish(w, d, DutyPhase.FAILURE)
        val readiness = w.formationsById[d.unit]?.let { (it.readiness - 75) / 5 } ?: 0
        val score = readiness + w.player.skills[d.skill] + (if (d.thorough) 22 else 0) +
            (if (w.service.qualified) 5 else 0) - difficulty(w, d)
        return finish(w, d, when {
            score >= 0 -> DutyPhase.SUCCESS
            score >= -8 -> DutyPhase.PARTIAL
            else -> DutyPhase.FAILURE
        })
    }

    private fun finish(w: WorldState, d: Duty, result: DutyPhase): WorldState {
        val gain = when (result) {
            DutyPhase.SUCCESS -> 3
            DutyPhase.PARTIAL -> 1
            DutyPhase.FAILURE -> -2
            DutyPhase.CANCELLED -> if (d.required) -2 else if (d.phase == DutyPhase.OFFER) 0 else -1
            else -> 0
        }
        val success = result == DutyPhase.SUCCESS
        val learned = gain > 0 && d.kind == DutyKind.TRAINING
        val record = w.service
        val condition = w.player.condition
        val updated = w.player.copy(
            skills = if (learned) w.player.skills.improve(d.skill, gain) else w.player.skills,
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
                if (d.unit == unit.id && result in setOf(DutyPhase.SUCCESS, DutyPhase.PARTIAL, DutyPhase.FAILURE))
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
                    else -> s
                }
            },
            missions = w.missions.map { if (it.id == d.mission && it.status == MissionStatus.ACTIVE)
                it.copy(status = if (gain > 0) MissionStatus.COMPLETED else MissionStatus.CANCELLED) else it },
        ).recordEvent(EventKind.READINESS, EntityId("duty.${d.serial}"), d.title, "${result.label} · Ruf $gain",
            setOf(w.playerId, d.issuer), setOf(d.organization), d.system)
    }
}

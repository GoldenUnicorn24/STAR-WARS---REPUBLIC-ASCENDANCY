package ascendancy.simulation

import ascendancy.model.*

/**
 * Who is missing after a battle, what the own side learns about it and how people return. Only a lost battle leads here, never an
 * ordinary voyage. Known characters of the setting are always rescued. Every case ends: by exchange, mediation, rescue or the general
 * exchange after [Custody.LONGEST].
 */
object CustodyDesk {
    private const val DAY = GalacticCalendar.DAY
    const val MEDIATION_FEE = 1_500L

    private fun dice(w: WorldState, key: String, salt: Int) = Dice(w.seed xor key.hashCode() * 2_654_435_761L xor salt * 7_919L)

    private fun WorldState.record(r: CustodyRecord) = copy(custody = custody.map { if (it.id == r.id) r else it })
    private fun WorldState.person(p: Person) = copy(people = people.map { if (it.id == p.id) p else it })
    private fun CustodyRecord.noted(text: String) = copy(log = (log + text).takeLast(12))

    private fun post(w: WorldState, r: CustodyRecord, text: String): WorldState {
        // Only the own side gets a report, and only about people the player answers for, knows, or is.
        val own = r.factionId == w.player.factionId && (r.personId == w.playerId || answers(w, w.playerId, r) || r.personId != null && w.relationshipsByPerson[w.playerId].orEmpty().any { it.to == r.personId })
        if (!own) return w
        return w.copy(nextId = w.nextId + 1, dispatches = w.dispatches + Dispatch(EntityId("dispatch.run.${w.nextId}"), w.hour, DispatchKind.CUSTODY, r.personId ?: r.formationId ?: w.playerId, r.systemId, text, r.id))
    }

    private fun event(w: WorldState, r: CustodyRecord, text: String) =
        w.recordEvent(EventKind.CAPTIVITY, r.id, "Gefangenschaft", text, setOfNotNull(r.personId), setOfNotNull(r.organizationId), r.systemId)

    /** Whose job it is to look after these people: whoever commands or staffs the organization they come from. */
    fun answers(w: WorldState, actor: EntityId, r: CustodyRecord): Boolean = listOf(Permission.COMMAND_GROUND, Permission.ISSUE_FLIGHT_ORDERS, Permission.APPOINT).any {
        w.authorize(actor, it, r.organizationId, r.formationId).granted } || r.formationId?.let { w.formationsById[it] }?.let { w.canCommandGround(actor, it) } == true

    /** Whose job it is to decide about people the own side holds: a commander with troops or ships of that side in the same area. */
    fun keeps(w: WorldState, actor: EntityId, r: CustodyRecord): Boolean = w.peopleById[actor]?.factionId == r.holderId && actor !in w.captivity &&
        (r.keeperId == actor || w.responsibilities(actor).any { d -> d.formations.isNotEmpty() || d.fleets.isNotEmpty() })

    // ---- somebody is missing -------------------------------------------------------------------------------------

    private fun prison(w: WorldState, holder: EntityId, from: EntityId): EntityId {
        if (w.system(from).controllerId == holder) return from
        return w.systems.filter { it.controllerId == holder }.minWithOrNull(compareBy({ s -> w.system(from).let { (it.mapX - s.mapX) * (it.mapX - s.mapX) + (it.mapY - s.mapY) * (it.mapY - s.mapY) } }, { it.id.value }))?.id ?: from
    }

    private fun keeper(w: WorldState, holder: EntityId, system: EntityId): EntityId? =
        w.areas[holder]?.get(system)?.let { id -> w.commands.first { it.id == id } }?.let { w.leaderOf(it)?.id }
            ?: w.people.filter { it.factionId == holder && it.important && it.id != w.playerId }.minByOrNull { it.id.value }?.id

    private fun open(w: WorldState, draft: CustodyRecord): WorldState {
        val closed = w.custody.filterNot { it.open || !it.restored && it.personId != null }
        val trimmed = if (w.custody.size < Custody.RECORDS) w.custody else w.custody - closed.take(w.custody.size - Custody.RECORDS + 1).toSet()
        return event(w.copy(custody = trimmed + draft), draft, if (draft.personId != null) "${draft.name} wird nach dem Gefecht bei ${w.system(draft.causeSystem(w)).name} vermisst"
            else "${draft.men} Angehörige von ${draft.name} werden vermisst")
    }
    private fun CustodyRecord.causeSystem(w: WorldState) = w.groundReports.firstOrNull { it.id == causeId }?.systemId ?: w.battleReports.firstOrNull { it.id == causeId }?.systemId ?: systemId

    /** Somebody looks after the offices of a person who is gone. They keep their rank and get the post back afterwards. */
    private fun standIn(start: WorldState, person: Person): Pair<WorldState, List<Appointment>> {
        var w = start
        val posts = w.appointmentsByPerson[person.id].orEmpty().filter { it.active(w.hour) && it.actingFor == null }
        for (office in w.appointmentsByPerson[person.id].orEmpty().filter { it.actingFor != null }) w = w.copy(appointments = w.appointments - office)
        for (office in posts) {
            val position = w.positionsById[office.positionId] ?: continue
            w = w.copy(appointments = w.appointments - office)
            val duties = w.rolesById[position.roleId]?.permissions.orEmpty()
            if (duties.isEmpty() && position.kind != PositionKind.LEAD) continue
            val deputy = w.people.filter { p -> p.id != w.playerId && p.id != person.id && p.factionId == person.factionId && p.id !in w.captivity && p.id !in w.unmet && p.condition.health >= 50 && GalacticCalendar.age(p, w.hour) >= 18 &&
                w.appointmentsByPerson[p.id].orEmpty().none { it.active(w.hour) && w.positionsById[it.positionId]?.exclusive == true } &&
                w.membershipsByPerson[p.id].orEmpty().any { m -> m.organizationId == position.organizationId || w.ranksById[m.rankId]?.track in setOf(ServiceTrack.NAVY, ServiceTrack.ARMY) } }
                .maxWithOrNull(compareBy<Person>({ p -> if (w.membershipsByPerson[p.id].orEmpty().any { it.organizationId == position.organizationId }) 1 else 0 },
                    { p -> w.membershipsByPerson[p.id].orEmpty().maxOfOrNull { w.ranksById[it.rankId]?.level ?: 0 } ?: 0 }, { it.condition.experience + it.skills[Skill.LEADERSHIP] }, { it.id.value })) ?: continue
            val member = w.membershipsByPerson[deputy.id].orEmpty().any { it.organizationId == position.organizationId }
            val id = w.nextId
            w = w.copy(nextId = id + 2,
                memberships = if (member) w.memberships else w.memberships + OrganizationMembership(EntityId("membership.run.$id"), deputy.id, position.organizationId, w.hour, null, 50),
                appointments = w.appointments + Appointment(EntityId("office.run.${id + 1}"), deputy.id, deputy.factionId, position.roleId, position.id, w.hour, actingFor = person.id))
                .recordEvent(EventKind.APPOINTMENT, office.id, position.name, "${deputy.name} vertritt ${person.name}: ${position.name}", setOf(deputy.id, person.id), setOf(position.organizationId), w.system(person.locationId).id)
        }
        return w to posts
    }

    private fun capture(start: WorldState, person: Person, holder: EntityId, system: EntityId, cause: CustodyCause, causeId: EntityId, organization: EntityId?): WorldState {
        if (person.id in start.captivity || person.knownCharacter) return start
        val (covered, posts) = standIn(start, person)
        var w = covered
        val place = prison(w, holder, system)
        val d = dice(w, person.id.value + causeId.value, 3)
        val id = EntityId("custody.run.${w.nextId}")
        w = w.copy(nextId = w.nextId + 1, journeys = w.journeys.filterNot { it.personId == person.id },
            ships = w.ships.map { if (it.commanderId == person.id) it.copy(commanderId = null) else it },
            groundFormations = w.groundFormations.map { if (it.commanderId == person.id) it.copy(commanderId = null) else it },
            rendezvous = w.rendezvous.filterNot { it.personId == person.id || person.id == w.playerId })
        val now = w.peopleById.getValue(person.id)
        w = w.person(now.copy(aboard = null, locationId = place, condition = now.condition.copy(stress = (now.condition.stress + 25).coerceAtMost(100), morale = (now.condition.morale - 20).coerceAtLeast(10)),
            memories = now.remembering(CharacterMemory(w.hour, null, EventKind.CAPTIVITY, -8)).memories))
        // A running assignment of a captured player lapses without blame.
        val duty = w.service.active?.takeIf { person.id == w.playerId && !it.phase.terminal }
        if (duty != null) w = DutyDesk.finish(w, duty, DutyPhase.INVALID)
        val record = CustodyRecord(id, person.id, name = person.name, factionId = person.factionId, organizationId = organization, holderId = holder, systemId = place, cause = cause, causeId = causeId, hour = w.hour,
            keeperId = keeper(w, holder, place), knownHour = if (person.id == w.playerId) w.hour else w.hour + (2 + d.next(8)) * DAY, posts = posts, log = listOf("Vermisst nach: ${cause.label}"))
        w = open(w, record)
        return post(w, record, if (person.id == w.playerId) "Du bist in Gewahrsam der Gegenseite auf ${w.system(place).name}. Deine Ämter werden vertreten." else "${person.name} ist nach dem Gefecht nicht zurückgekehrt. Der Verbleib ist unklar.")
    }

    /** Called once for every ground battle, right after its result has been booked. */
    internal fun afterGround(before: WorldState, start: WorldState, report: GroundReport): WorldState {
        var w = freeAt(start, report)
        for ((formationId, type, men) in report.missing) {
            val f = w.formationsById[formationId] ?: continue
            val attacker = f.factionId == report.attackerFactionId
            val d = dice(w, report.id.value + formationId.value + type.value, 1)
            // Some make their way back on their own, the fate of others stays unknown for weeks.
            val held = men * d.between(60, 80) / 100
            if (held < 5) continue
            val holder = if (attacker) report.defenderFactionId else report.attackerFactionId
            val place = prison(w, holder, report.systemId)
            val record = CustodyRecord(EntityId("custody.run.${w.nextId}"), null, f.id, type, held, f.name, f.factionId, f.organizationId, holder, place,
                if (report.goal == GroundGoal.EVACUATE) CustodyCause.LEFT_BEHIND else if (attacker) CustodyCause.GROUND_DEFEAT else CustodyCause.SURRENDER, report.id, w.hour,
                keeper(w, holder, place), knownHour = w.hour + (if (d.chance(25)) d.between(18, 30) else d.between(2, 7)) * DAY, restored = true, log = listOf("Vermisst nach: ${report.goal.label} auf ${w.system(report.systemId).name}"))
            w = open(w.copy(nextId = w.nextId + 1), record)
            w = post(w, record, "${f.name}: $held Angehörige werden nach dem Bodengefecht vermisst.")
        }
        // Officers share the fate of their troops.
        val defeated = if (report.grade == GroundGrade.SUCCESS) report.defenderFactionId else if (report.grade == GroundGrade.FAILED) report.attackerFactionId else null
        for (id in report.formations) {
            val old = before.formationsById[id] ?: continue
            val now = w.formationsById[id] ?: continue
            val officer = old.commanderId?.let { w.peopleById[it] } ?: continue
            if (old.factionId != defeated || now.totalElements > 0 || officer.id == w.playerId) continue
            if (dice(w, report.id.value + officer.id.value, 2).chance(60)) w = capture(w, officer, if (old.factionId == report.attackerFactionId) report.defenderFactionId else report.attackerFactionId, report.systemId, CustodyCause.GROUND_DEFEAT, report.id, old.organizationId)
        }
        // The player is taken only as a soldier on the ground of a place that has just fallen.
        val player = w.player
        if (report.occupationChanged && report.defenderFactionId == player.factionId && player.locationId == report.systemId && player.aboard == null && !w.travelling(player.id) && before.responsibilities(player.id).any { it.military })
            w = capture(w, player, report.attackerFactionId, report.systemId, CustodyCause.SURRENDER, report.id, before.responsibilities(player.id).first { it.military }.post.organizationId)
        return w
    }

    /** True: this officer does not come back from the lost ship. */
    internal fun takenWithShip(w: WorldState, person: Person, report: BattleReport): Boolean = !person.knownCharacter && report.victorFactionId != null && report.victorFactionId != person.factionId &&
        w.commands.isNotEmpty() && dice(w, report.id.value + person.id.value, 4).chance(22)

    fun afterShip(w: WorldState, person: Person, report: BattleReport, organization: EntityId?): WorldState =
        capture(w, person, checkNotNull(report.victorFactionId), report.systemId, CustodyCause.SHIP_LOST, report.id, organization)

    /** The player was on board of a fleet that no longer exists. */
    internal fun afterBattle(before: WorldState, w: WorldState, report: BattleReport): WorldState {
        val fleet = before.player.aboard ?: return w
        if (fleet !in report.attackerFleetIds && fleet !in report.defenderFleetIds || w.ships.any { it.fleetId == fleet }) return w
        val enemy = report.victorFactionId?.takeIf { it != w.player.factionId } ?: return w
        val organization = before.fleetsById[fleet]?.organizationId
        if (w.rules.mode != GameMode.CREATIVE && dice(w, report.id.value, 5).chance(45)) return capture(w, w.player.copy(aboard = null), enemy, report.systemId, CustodyCause.SHIP_LOST, report.id, organization)
        // Picked up by the last courier: the nearest own base, shaken but free.
        val refuge = w.systems.filter { LogisticsDesk.base(w, it.id, w.player.factionId) }.minWithOrNull(compareBy({ s -> w.system(report.systemId).let { (it.mapX - s.mapX) * (it.mapX - s.mapX) + (it.mapY - s.mapY) * (it.mapY - s.mapY) } }, { it.id.value }))?.id ?: return w
        return w.person(w.player.copy(aboard = null, locationId = refuge)).recordEvent(EventKind.CASUALTY, report.battleId, "Gefecht über ${w.system(report.systemId).name}",
            "${w.player.name} entkommt in einer Rettungskapsel und erreicht ${w.system(refuge).name}", setOf(w.playerId), setOfNotNull(organization), refuge)
    }

    // ---- the way back --------------------------------------------------------------------------------------------

    private fun freeAt(start: WorldState, report: GroundReport): WorldState {
        var w = start
        val freeing = report.grade == GroundGrade.SUCCESS && (report.occupationChanged || report.goal == GroundGoal.RESCUE)
        if (!freeing) return w
        val held = w.custody.filter { it.open && it.systemId == report.systemId && it.factionId == report.attackerFactionId }
        for (r in held) w = home(w, r, CustodyStatus.RESCUED)
        return w.copy(groundReports = w.groundReports.map { if (it.id == report.id) it.copy(freed = held.sumOf { r -> r.men }) else it })
    }

    /** Ends a case. The person is back under the same name, with the same history, and reports for duty after a few days of rest. */
    private fun home(start: WorldState, r: CustodyRecord, status: CustodyStatus): WorldState {
        var w = start
        val text: String
        var done = r.copy(status = status, endHour = w.hour, negotiation = null, dueHour = null).noted(status.label)
        if (r.personId != null) {
            val person = w.peopleById.getValue(r.personId!!)
            val own = w.system(r.systemId).controllerId == person.factionId
            val place = if (own) r.systemId else w.systems.filter { LogisticsDesk.base(w, it.id, person.factionId) }.minWithOrNull(compareBy({ s -> w.system(r.systemId).let { (it.mapX - s.mapX) * (it.mapX - s.mapX) + (it.mapY - s.mapY) * (it.mapY - s.mapY) } }, { it.id.value }))?.id ?: person.origin
            val days = (if (person.condition.health < 60) 8 else 4) + ((w.hour - r.hour) / (20 * DAY)).coerceAtMost(6)
            w = w.person(person.copy(locationId = place, condition = person.condition.copy(morale = (person.condition.morale + 15).coerceAtMost(100), stress = (person.condition.stress - 10).coerceAtLeast(0)),
                memories = person.remembering(CharacterMemory(w.hour, null, EventKind.CAPTIVITY, 6)).memories))
            done = done.copy(leaveUntil = maxOf(r.leaveUntil ?: 0, w.hour + days * DAY))
            text = "${person.name} ist zurück auf ${w.system(place).name}: ${status.label.lowercase()} nach ${(w.hour - r.hour) / DAY} Tagen"
        } else {
            text = "${r.men} Angehörige von ${r.name} sind zurück: ${status.label.lowercase()}"
            val spec = GroundUnitCatalog.specs[r.unitType]
            if (spec != null) w = w.copy(groundFormations = w.groundFormations.map { f ->
                if (f.id != r.formationId) return@map f
                val men = (f.returned[spec.id] ?: 0) + r.men
                val whole = if (w.activeGroundOpFor(f.id) == null) men / spec.manpower else 0
                f.copy(units = if (whole > 0) f.units + (spec.id to (f.units[spec.id] ?: 0) + whole) else f.units, returned = (f.returned + (spec.id to men - whole * spec.manpower)).filterValues { it > 0 }, morale = (f.morale + 6).coerceAtMost(100))
            })
        }
        w = w.record(done)
        return post(event(w, done, text), done, text)
    }

    /** Gives back the offices once somebody is fit for duty. Whoever has been replaced for good has to apply again. */
    private fun reinstate(start: WorldState, r: CustodyRecord): WorldState {
        var w = start
        val person = w.peopleById.getValue(checkNotNull(r.personId))
        val back = mutableListOf<String>(); val gone = mutableListOf<String>()
        for (office in r.posts) {
            val position = w.positionsById[office.positionId] ?: continue
            val holder = w.appointments.firstOrNull { it.positionId == position.id }
            val free = holder == null || holder.actingFor == person.id
            val member = w.membershipsByPerson[person.id].orEmpty().any { it.organizationId == position.organizationId }
            if (!free || !member || office.endsHour?.let { it <= w.hour } == true || position.exclusive && w.appointmentsByPerson[person.id].orEmpty().any { it.active(w.hour) && w.positionsById[it.positionId]?.exclusive == true }) { gone += position.name; continue }
            w = w.copy(appointments = w.appointments - listOfNotNull(holder).toSet() + office, applications = w.applications.filterNot { it.positionId == position.id })
            back += position.name
        }
        w = w.copy(appointments = w.appointments.filterNot { it.actingFor == person.id }).record(r.copy(restored = true).noted("Wieder im Dienst"))
        if (back.isEmpty() && gone.isEmpty()) return w
        val text = "${person.name} ist wieder dienstfähig" + (if (back.isNotEmpty()) " und übernimmt: ${back.joinToString()}" else "") + if (gone.isNotEmpty()) ". Inzwischen anders besetzt: ${gone.joinToString()}" else ""
        return post(event(w, r, text), r, text)
    }

    internal fun day(start: WorldState): WorldState {
        if (start.custody.isEmpty()) return start
        var w = start
        for (id in start.custody.map { it.id }) {
            var r = w.custody.first { it.id == id }
            if (!r.open) { if (!r.restored && r.personId != null && w.hour >= (r.leaveUntil ?: 0)) w = reinstate(w, r); continue }
            if (w.system(r.systemId).controllerId == r.factionId) { w = home(w, r, CustodyStatus.RESCUED); continue }
            if (r.dueHour != null) { if (w.hour >= r.dueHour!!) w = if (r.dueStatus == CustodyStatus.HELD) arrive(w, r) else home(w, r, checkNotNull(r.dueStatus)); continue }
            if (r.known(w.hour) && !r.known(w.hour - DAY) && r.personId != w.playerId) {
                r = r.noted("Aufenthalt bestätigt: ${w.system(r.systemId).name}")
                w = post(w.record(r), r, "${if (r.personId != null) "${r.name} ist" else "${r.men} Angehörige von ${r.name} sind"} auf ${w.system(r.systemId).name} in Gewahrsam. Das ist jetzt bestätigt.")
            }
            r.negotiation?.takeIf { w.hour >= it.dueHour }?.let { w = conclude(w, r, it); r = w.custody.first { c -> c.id == id } }
            if (!r.open || r.dueHour != null) continue
            if (r.personId == w.playerId && r.offerHour == null && w.hour - r.hour >= 9 * DAY) {
                r = r.copy(offerHour = w.hour).noted("Die Gegenseite bietet Freilassung gegen Ehrenwort an")
                w = post(w.record(r), r, "Die Gegenseite bietet dir die Freilassung an, wenn du dreißig Tage kein Kommando führst.")
            }
            val age = w.hour - r.hour
            val limit = if (r.personId == null) Custody.LONGEST_TROOPS else Custody.LONGEST
            // Officers of both sides arrange exchanges without the player as well, about once a month.
            val routine = w.hour / DAY % 30 == 20L && r.negotiation == null && age >= 25 * DAY && r.factionId != w.player.factionId || r.personId != w.playerId && w.hour / DAY % 30 == 20L && age >= 40 * DAY
            if (age >= limit) w = transfer(w, r, CustodyStatus.RELEASED, 3, "Beide Seiten vereinbaren einen allgemeinen Austausch")
            else if (routine) partner(w, r)?.let { other -> w = transfer(transfer(w, r, CustodyStatus.EXCHANGED, 5, "Die Stäbe haben einen Austausch vereinbart"), other, CustodyStatus.EXCHANGED, 5, "Die Stäbe haben einen Austausch vereinbart") }
        }
        return w
    }

    private fun transfer(w: WorldState, r: CustodyRecord, how: CustodyStatus, days: Int, note: String): WorldState {
        val next = r.copy(status = CustodyStatus.TRANSFER, dueHour = w.hour + days * DAY, dueStatus = how, negotiation = null).noted(note)
        return post(w.record(next), next, "$note: ${if (r.personId == w.playerId) "du" else if (r.personId != null) r.name else "${r.men} Angehörige von ${r.name}"}. Rückkehr in etwa $days Tagen.")
    }

    /** Somebody the other side wants back, held long enough to be known to them. */
    private fun partner(w: WorldState, r: CustodyRecord): CustodyRecord? = w.custody.filter { it.open && it.status == CustodyStatus.HELD && it.negotiation == null && it.factionId == r.holderId && it.holderId == r.factionId && it.known(w.hour) && it.personId != w.playerId }
        .minWithOrNull(compareBy({ if ((it.personId != null) == (r.personId != null)) 0 else 1 }, { it.hour }, { it.id.value }))

    // ---- decisions -----------------------------------------------------------------------------------------------

    fun negotiable(w: WorldState, actor: EntityId, r: CustodyRecord, kind: NegotiationKind): Rejection? = when {
        !r.open || r.factionId != w.peopleById[actor]?.factionId || r.personId == actor -> Rejection.INVALID
        actor in w.captivity -> Rejection.CAPTIVE
        !answers(w, actor, r) -> Rejection.AUTHORITY
        !r.known(w.hour) -> Rejection.NOT_PRESENT
        r.negotiation != null || r.dueHour != null -> Rejection.ALREADY_EXISTS
        w.hour < r.retryHour -> Rejection.COOLDOWN
        kind == NegotiationKind.EXCHANGE && partner(w, r) == null -> Rejection.COMMITTED
        kind == NegotiationKind.MEDIATION && !w.rules.unlimitedResources && w.accountForFaction(r.factionId)?.balance?.covers(Resources(fee(r), 0, 0)) != true -> Rejection.INSUFFICIENT_RESOURCES
        else -> null
    }
    fun fee(r: CustodyRecord) = MEDIATION_FEE + if (r.personId == null) r.men * 2L else 0L

    internal fun negotiate(w: WorldState, order: SocietyOrder.Negotiate): OrderResult {
        val r = w.custody.find { it.id == order.record } ?: return OrderResult.Refused(Rejection.INVALID)
        negotiable(w, order.actor, r, order.kind)?.let { return OrderResult.Refused(it) }
        var next = w
        val other = if (order.kind == NegotiationKind.EXCHANGE) partner(w, r) else null
        if (order.kind == NegotiationKind.MEDIATION && !w.rules.unlimitedResources) {
            val cost = Resources(0, 0, 0) - Resources(fee(r), 0, 0)
            next = if (r.factionId == w.account.factionId) w.booked(cost, LedgerReason.MEDIATION, r.id) else w.accountForFaction(r.factionId)!!.let { a -> w.copy(accounts = w.accounts.map { if (it.id == a.id) it.copy(balance = it.balance + cost) else it }) }
        }
        val talk = Negotiation(order.kind, order.actor, w.hour, w.hour + (if (order.kind == NegotiationKind.EXCHANGE) 3 else 8) * DAY, other?.id)
        next = next.record(r.copy(negotiation = talk).noted("${order.kind.label} durch ${w.peopleById.getValue(order.actor).name}"))
        // The counterpart is set aside, so that one person is not promised twice.
        if (other != null) next = next.record(other.copy(negotiation = Negotiation(order.kind, order.actor, w.hour, Long.MAX_VALUE / 4, r.id)))
        return OrderResult.Applied(next.recordEvent(EventKind.CAPTIVITY, order.id, "Verhandlung", "${order.kind.label}: ${r.name}", setOfNotNull(order.actor, r.personId), setOfNotNull(r.organizationId), r.systemId))
    }

    private fun conclude(start: WorldState, r: CustodyRecord, talk: Negotiation): WorldState {
        var w = start
        if (talk.kind == NegotiationKind.EXCHANGE) {
            val other = talk.counterpart?.let { id -> w.custody.find { it.id == id && it.open } }
            if (other == null) return w.record(r.copy(negotiation = null, retryHour = w.hour + 5 * DAY).noted("Der Austausch kam nicht zustande"))
            w = transfer(w, r, CustodyStatus.EXCHANGED, 3, "Der Austausch ist vereinbart")
            return transfer(w, other, CustodyStatus.EXCHANGED, 3, "Der Austausch ist vereinbart")
        }
        val skill = w.peopleById[talk.actor]?.skills?.get(Skill.DIPLOMACY) ?: 35
        if (dice(w, r.id.value + talk.hour, 6).chance((50 + skill / 2).coerceAtMost(92))) return transfer(w, r, CustodyStatus.RELEASED, 4, "Die Vermittlung war erfolgreich")
        val next = r.copy(negotiation = null, retryHour = w.hour + 10 * DAY).noted("Die Vermittlung ist gescheitert")
        return post(w.record(next), next, "Die Vermittlung für ${r.name} ist gescheitert. In zehn Tagen ist ein neuer Versuch möglich.")
    }

    fun releasable(w: WorldState, actor: EntityId, r: CustodyRecord): Rejection? = when {
        !r.open || r.dueHour != null || r.holderId != w.peopleById[actor]?.factionId -> Rejection.INVALID
        !keeps(w, actor, r) -> Rejection.AUTHORITY
        r.negotiation != null -> Rejection.ALREADY_EXISTS
        else -> null
    }

    internal fun free(w: WorldState, order: SocietyOrder.Free): OrderResult {
        val r = w.custody.find { it.id == order.record } ?: return OrderResult.Refused(Rejection.INVALID)
        releasable(w, order.actor, r)?.let { return OrderResult.Refused(it) }
        val actor = w.peopleById.getValue(order.actor)
        var next = transfer(w, r, CustodyStatus.RELEASED, 3, "Freilassung ohne Gegenleistung")
        next = next.person(next.peopleById.getValue(actor.id).let { it.copy(condition = it.condition.copy(reputation = (it.condition.reputation + 2).coerceAtMost(100))) })
        return OrderResult.Applied(next.recordEvent(EventKind.CAPTIVITY, order.id, "Freilassung", "${actor.name} lässt ${r.name} frei", setOfNotNull(actor.id, r.personId), setOfNotNull(r.organizationId), r.systemId))
    }

    // ---- people in the own custody -------------------------------------------------------------------------------

    const val TALK_PAUSE = 2 * DAY

    fun interviewable(w: WorldState, actor: EntityId, r: CustodyRecord): Rejection? = releasable(w, actor, r).takeIf { it != Rejection.ALREADY_EXISTS } ?: when {
        r.personId == null -> Rejection.INVALID
        w.peopleById[actor]?.locationId != r.systemId || w.travelling(actor) || w.peopleById[actor]?.aboard?.let { w.fleetsById[it]?.voyage } != null -> Rejection.NOT_PRESENT
        r.talkHour != null && w.hour - r.talkHour!! < TALK_PAUSE -> Rejection.COOLDOWN
        else -> null
    }

    /** Respect grows by decent treatment, never friendship. What somebody says is the real situation at the front, and only if they want to say it. */
    internal fun interview(w: WorldState, order: SocietyOrder.Interview): OrderResult {
        val r = w.custody.find { it.id == order.record } ?: return OrderResult.Refused(Rejection.INVALID)
        interviewable(w, order.actor, r)?.let { return OrderResult.Refused(it) }
        val actor = w.peopleById.getValue(order.actor); val person = w.peopleById.getValue(checkNotNull(r.personId))
        val respect = w.relationships.firstOrNull { it.from == person.id && it.to == actor.id }?.respect ?: 0
        val open = dice(w, r.id.value + w.hour, 9).chance((8 + actor.skills[Skill.DIPLOMACY] / 3 + respect / 2 - person.personality.loyalty / 4).coerceIn(5, 60))
        val front = w.systems.filter { it.controllerId == r.factionId && w.routesBySystem[it.id].orEmpty().any { route -> w.system(if (route.from == it.id) route.to else route.from).controllerId == r.holderId } }
            .map { it to w.fleets.count { f -> f.systemId == it.id && f.voyage == null && f.factionId == r.factionId && w.warships(f.id).isNotEmpty() } }.maxWithOrNull(compareBy({ it.second }, { it.first.id.value }))
        val text = if (open && front != null) "${person.name} bestätigt: Bei ${front.first.name} ${if (front.second == 0) "steht kein Verband" else if (front.second == 1) "steht ein Verband" else "stehen ${front.second} Verbände"} der Separatisten."
            else "${person.name} nennt Namen und Dienstgrad und schweigt sonst."
        val next = w.copy(relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(actor.id, person.id)) it.copy(respect = (it.respect + 2).coerceAtMost(60), lastInteractionHour = w.hour) else it })
            .person(person.copy(condition = person.condition.copy(stress = (person.condition.stress - 3).coerceAtLeast(20))))
        return OrderResult.Applied(next.record(r.copy(talkHour = w.hour).noted("Gespräch mit ${actor.name}. $text"))
            .recordEvent(EventKind.CAPTIVITY, order.id, "Gespräch im Gewahrsam", text, setOf(actor.id, person.id), setOfNotNull(r.organizationId), r.systemId))
    }

    /** Own worlds with a base, away from the place where somebody is held now. */
    fun destinations(w: WorldState, r: CustodyRecord): List<StarSystem> = w.systems.filter { it.id != r.systemId && it.controllerId == r.holderId && it.id !in w.blockades && LogisticsDesk.base(w, it.id, r.holderId) }

    internal fun relocate(w: WorldState, order: SocietyOrder.Relocate): OrderResult {
        val r = w.custody.find { it.id == order.record } ?: return OrderResult.Refused(Rejection.INVALID)
        releasable(w, order.actor, r)?.let { return OrderResult.Refused(it) }
        val target = destinations(w, r).firstOrNull { it.id == order.system } ?: return OrderResult.Refused(Rejection.INVALID)
        val next = r.copy(status = CustodyStatus.TRANSFER, dueHour = w.hour + 3 * DAY, dueStatus = CustodyStatus.HELD, transferTo = target.id).noted("Überstellung nach ${target.name} angeordnet")
        return OrderResult.Applied(w.record(next).recordEvent(EventKind.CAPTIVITY, order.id, "Überstellung", "${r.name} wird nach ${target.name} gebracht", setOfNotNull(order.actor, r.personId), setOfNotNull(r.organizationId), target.id))
    }

    private fun arrive(w: WorldState, r: CustodyRecord): WorldState {
        val target = r.transferTo?.takeIf { w.systemsById[it]?.controllerId == r.holderId } ?: r.systemId
        val officer = if (target == r.systemId) r.keeperId else keeper(w, r.holderId, target)
        val moved = r.personId?.let { id -> w.person(w.peopleById.getValue(id).copy(locationId = target, aboard = null)) } ?: w
        val next = r.copy(status = CustodyStatus.HELD, dueHour = null, dueStatus = null, transferTo = null, systemId = target, keeperId = officer).noted("Angekommen: ${w.system(target).name}")
        return event(moved.record(next), next, "${r.name} ist jetzt auf ${w.system(target).name} in Gewahrsam")
    }

    fun obstacle(w: WorldState, action: CaptiveAction): Rejection? {
        val r = Custody.of(w, w.playerId) ?: return Rejection.INVALID
        if (r.dueHour != null) return Rejection.ALREADY_EXISTS
        val offered = r.offerHour?.let { w.hour - it < 10 * DAY } == true
        return when (action) {
            CaptiveAction.ASK -> if (r.negotiation != null) Rejection.ALREADY_EXISTS else if (w.hour < r.retryHour) Rejection.COOLDOWN else null
            CaptiveAction.SUPPORT -> if (r.supportHour?.let { w.hour - it < 3 * DAY } == true) Rejection.COOLDOWN else null
            CaptiveAction.PREPARE -> if (r.preparedHour != null) Rejection.ALREADY_EXISTS else null
            CaptiveAction.ATTEMPT -> if (r.preparedHour == null) Rejection.INVALID else if (w.hour - r.preparedHour!! < 7 * DAY) Rejection.COOLDOWN else if (w.player.condition.health < 40) Rejection.QUALIFICATIONS else null
            CaptiveAction.ACCEPT, CaptiveAction.DECLINE -> if (offered) null else Rejection.INVALID
        }
    }

    internal fun endure(w: WorldState, order: SocietyOrder.Endure): OrderResult {
        if (order.actor != w.playerId) return OrderResult.Refused(Rejection.INVALID)
        obstacle(w, order.action)?.let { return OrderResult.Refused(it) }
        val r = checkNotNull(Custody.of(w, w.playerId))
        val p = w.player
        fun condition(change: (CharacterCondition) -> CharacterCondition) = w.person(p.copy(condition = change(p.condition)))
        return OrderResult.Applied(when (order.action) {
            CaptiveAction.ASK -> {
                // The own side decides on its own. Somebody to offer in return helps, a good name does too.
                val other = partner(w, r)
                val chance = (if (other != null) 62 else 18) + p.condition.reputation / 3
                if (dice(w, r.id.value + w.hour, 7).chance(chance.coerceAtMost(90))) {
                    val talk = Negotiation(if (other != null) NegotiationKind.EXCHANGE else NegotiationKind.MEDIATION, w.peopleById.values.firstOrNull { it.id != p.id && answers(w, it.id, r) }?.id ?: p.id, w.hour, w.hour + 4 * DAY, other?.id)
                    val next = w.record(r.copy(negotiation = talk).noted("Deine Seite verhandelt"))
                    if (other == null) next else next.record(other.copy(negotiation = talk.copy(dueHour = Long.MAX_VALUE / 4, counterpart = r.id)))
                } else w.record(r.copy(retryHour = w.hour + 6 * DAY).noted("Deine Seite sieht im Moment keine Möglichkeit"))
            }
            CaptiveAction.SUPPORT -> condition { it.copy(morale = (it.morale + 3).coerceAtMost(100), reputation = (it.reputation + 1).coerceAtMost(100), stress = (it.stress + 2).coerceAtMost(100)) }
                .record(r.copy(supportHour = w.hour).noted("Du kümmerst dich um die anderen"))
            CaptiveAction.PREPARE -> w.record(r.copy(preparedHour = w.hour).noted("Du beobachtest Abläufe und Wege"))
            CaptiveAction.ATTEMPT -> {
                val chance = 12 + p.skills[Skill.INTELLIGENCE] / 3 + p.personality.courage / 5 + p.condition.health / 10 + ((w.hour - r.preparedHour!!) / DAY).toInt().coerceAtMost(20) / 2
                if (dice(w, r.id.value + w.hour, 8).chance(chance.coerceIn(15, 75))) home(w, r, CustodyStatus.ESCAPED)
                else condition { it.copy(health = (it.health - 10).coerceAtLeast(25), stress = (it.stress + 10).coerceAtMost(100)) }.record(r.copy(preparedHour = null, retryHour = maxOf(r.retryHour, w.hour + 5 * DAY)).noted("Der Versuch ist gescheitert"))
            }
            CaptiveAction.ACCEPT -> transfer(w.record(r), r.copy(leaveUntil = w.hour + 33 * DAY), CustodyStatus.RELEASED, 3, "Freilassung gegen Ehrenwort")
            CaptiveAction.DECLINE -> condition { it.copy(reputation = (it.reputation + 4).coerceAtMost(100), morale = (it.morale + 2).coerceAtMost(100)) }.record(r.copy(offerHour = -1_000_000).noted("Du lehnst das Angebot ab"))
        })
    }
}

package ascendancy.simulation

import ascendancy.model.*

/**
 * Careers of everybody but the player: commands of ships, promotions, wounds, recovery and retirement. Few changes at a time, on fixed
 * days, always with a reason that can be read in the file of the person. Only campaigns with independent commands use it.
 */
object CareerDesk {
    private const val WEEK = 7L
    private const val MONTH = 30L

    fun day(start: WorldState): WorldState {
        if (start.commands.isEmpty()) return start
        val day = start.hour / GalacticCalendar.DAY
        var w = start
        if (day % WEEK == 2L) w = crews(succession(recover(w)))
        if (day % MONTH == 12L) w = promotions(w)
        if (day % MONTH == 24L) w = retirement(w)
        return w
    }

    private fun WorldState.person(p: Person) = copy(people = people.map { if (it.id == p.id) p else it })
    private fun commanded(w: WorldState) = w.ships.mapNotNull { it.commanderId }.toSet()
    private fun companion(w: WorldState) = Encounters.companion.takeIf { it in w.peopleById }

    /** Service leaves its marks: experience for everybody who commands something, and time to heal. */
    private fun recover(w: WorldState): WorldState {
        val active = commanded(w) + w.commands.mapNotNull { w.leaderOf(it)?.id } + listOfNotNull(companion(w))
        return w.copy(people = w.people.map { p ->
            if (p.id == w.playerId || p.condition.health >= 100 && p.condition.stress <= 15 && p.id !in active) p
            else p.copy(condition = p.condition.copy(health = (p.condition.health + 12).coerceAtMost(100), stress = if (p.condition.stress > 15) (p.condition.stress - 4).coerceAtLeast(15) else p.condition.stress,
                experience = if (p.id in active) (p.condition.experience + 2).coerceAtMost(10_000) else p.condition.experience))
        })
    }

    private fun navy(w: WorldState, p: Person) = w.membershipsByPerson[p.id].orEmpty().mapNotNull { w.ranksById[it.rankId] }.filter { it.track == ServiceTrack.NAVY }.maxByOrNull { it.level }

    /** Ships of the independent commands get a commander from the officers who have no office and no ship yet. */
    private fun crews(start: WorldState): WorldState {
        var w = start
        val taken = commanded(w)
        val free = w.people.filter { p -> p.id != w.playerId && !p.important && p.id !in taken && p.aboard == null && !Custody.absent(w, p.id) && p.condition.health >= 70 && !w.travelling(p.id) && navy(w, p) != null && w.appointmentsByPerson[p.id].isNullOrEmpty() }
            .sortedWith(compareByDescending<Person> { navy(w, it)!!.level }.thenByDescending { it.condition.experience + it.skills[Skill.TACTICS] }.thenBy { it.id.value }).toMutableList()
        for (faction in w.factions) {
            var open = 2
            for (ship in w.ships.filter { it.commanderId == null && it.combatant }.sortedWith(compareByDescending<Ship> { it.profile.strength }.thenBy { it.id.value })) {
                val fleet = w.fleet(ship.fleetId)
                if (open == 0 || fleet.factionId != faction.id || fleet.voyage != null || w.inBattle(fleet) || w.autonomous(fleet.organizationId) == null) continue
                val officer = free.firstOrNull { it.factionId == faction.id } ?: break
                free -= officer
                open--
                w = w.copy(ships = w.ships.map { if (it.id == ship.id) it.copy(commanderId = officer.id) else it })
                    .person(officer.copy(duty = "Kommando · ${ship.name}", locationId = fleet.systemId))
                    .recordEvent(EventKind.TRANSFER, ship.id, "Versetzung", "${officer.name} übernimmt ${ship.name}", setOf(officer.id), setOfNotNull(fleet.organizationId), fleet.systemId)
            }
        }
        return w
    }

    /** A command whose post has become vacant gets the most experienced officer of its own ships, or of its faction. */
    private fun succession(start: WorldState): WorldState {
        var w = start
        val captain = w.ranks.firstOrNull { it.track == ServiceTrack.NAVY && it.level == 3 } ?: return w
        for (command in w.commands) {
            if (w.appointmentsByPosition[command.positionId] != null) continue
            val post = w.positionsById[command.positionId] ?: continue
            val faction = w.organizationsById.getValue(command.organizationId).factionId
            val held = w.ships.filter { w.fleet(it.fleetId).organizationId == command.organizationId }.mapNotNull { it.commanderId }.toSet()
            val next = w.people.filter { p -> p.id != w.playerId && p.id != companion(w) && p.factionId == faction && p.condition.health >= 60 && !Custody.absent(w, p.id) && navy(w, p) != null &&
                w.appointmentsByPerson[p.id].orEmpty().none { it.active(w.hour) && w.positionsById[it.positionId]?.exclusive == true } }
                .maxWithOrNull(compareBy<Person>({ if (it.id in held) 1 else 0 }, { navy(w, it)!!.level }, { it.condition.experience + it.skills[Skill.LEADERSHIP] }, { it.id.value })) ?: continue
            val rank = w.ranksById[post.requiredRankId] ?: captain
            val membership = w.membershipsByPerson[next.id].orEmpty().find { it.organizationId == command.organizationId }
            val id = w.nextId
            w = w.copy(nextId = id + 2,
                memberships = if (membership != null) w.memberships.map { if (it.id == membership.id) it.copy(rankId = rank.id) else it }
                    else w.memberships + OrganizationMembership(EntityId("membership.run.$id"), next.id, command.organizationId, w.hour, rank.id, 60),
                applications = w.applications.filterNot { it.positionId == post.id },
                appointments = w.appointments.filterNot { it.positionId == post.id } + Appointment(EntityId("office.run.${id + 1}"), next.id, faction, post.roleId, post.id, w.hour))
                .person(next.copy(duty = post.name, important = true))
                .recordEvent(EventKind.APPOINTMENT, command.id, "Nachfolge", "${next.name} übernimmt ${command.name}", setOf(next.id), setOf(command.organizationId), command.home)
        }
        return w
    }

    /** Every promotion needs time in the rank, experience and a good record. At most two a month, the partner is looked at like everybody else. */
    private fun promotions(start: WorldState): WorldState {
        var w = start
        val ships = commanded(w)
        val due = w.memberships.mapNotNull { m ->
            val person = w.peopleById.getValue(m.personId)
            if (person.id == w.playerId || person.id in w.unmet || person.condition.health < 60 || person.id in w.captivity) return@mapNotNull null
            if (person.id !in ships && person.id != companion(w) && w.appointmentsByPerson[person.id].isNullOrEmpty()) return@mapNotNull null
            val rank = w.ranksById[m.rankId] ?: return@mapNotNull null
            val next = w.ranks.firstOrNull { it.track == rank.track && it.level == rank.level + 1 } ?: return@mapNotNull null
            // The highest ranks belong to the great commands. They come with the post, not with time.
            if (next.track == ServiceTrack.NAVY && next.level >= 4 || next.track == ServiceTrack.COMMAND) return@mapNotNull null
            if (next.track == ServiceTrack.JEDI) {
                if (m.organizationId.value != "org.jedi") return@mapNotNull null
                val mentor = w.mentorRelationships.firstOrNull { it.studentId == person.id && it.status == MentorStatus.COMPLETED }
                if (rank.level != 2 || mentor == null || m.assessment < next.assessment || mentor.plan.isEmpty() ||
                    mentor.plan.any { !it.completed || person.skills[it.focus.skill] < it.targetSkill }
                ) return@mapNotNull null
            }
            if (w.hour - m.joinedHour < next.serviceHours || person.condition.experience < next.experience) return@mapNotNull null
            Triple(m, person, next)
        }.sortedWith(compareByDescending<Triple<OrganizationMembership, Person, Rank>> { it.second.condition.experience }.thenBy { it.second.id.value })
        val chosen = due.take(2) + due.drop(2).filter { it.second.id == companion(w) }
        for ((membership, person, rank) in chosen) {
            val jedi = rank.track == ServiceTrack.JEDI
            w = w.copy(memberships = w.memberships.map {
                if (it.id == membership.id || jedi && it.personId == person.id && it.rankId?.value == "rank.jedi.padawan")
                    it.copy(rankId = rank.id, joinedHour = w.hour, assessment = (it.assessment + 4).coerceAtMost(100))
                else it
            })
                .person(person.copy(duty = if (jedi) "Jedi-Ritter · Ordensdienst" else person.duty, condition = person.condition.copy(morale = (person.condition.morale + 8).coerceAtMost(100), reputation = person.condition.reputation + 3)))
                .recordEvent(EventKind.PROMOTION, membership.id, "Beförderung", "${person.name} ist jetzt ${rank.name}", setOf(person.id), setOf(membership.organizationId), person.locationId)
        }
        return w
    }

    /** One officer a month at most leaves the service: those who are old enough, or who have been wounded too often. */
    private fun retirement(w: WorldState): WorldState {
        val ships = commanded(w)
        val person = w.people.filter { p -> p.id in ships && !p.important && p.id != w.playerId && p.id != companion(w) && !p.knownCharacter &&
            (GalacticCalendar.age(p, w.hour) ?: p.age) >= 58 || p.id in ships && !p.important && !p.knownCharacter && p.condition.morale <= 25 }.minByOrNull { it.id.value } ?: return w
        val ship = w.ships.first { it.commanderId == person.id }
        return w.copy(ships = w.ships.map { if (it.id == ship.id) it.copy(commanderId = null) else it })
            .person(person.copy(duty = "Aus dem aktiven Dienst ausgeschieden", condition = person.condition.copy(health = minOf(person.condition.health, 69))))
            .recordEvent(EventKind.RESIGNATION, ship.id, "Abschied", "${person.name} gibt ${ship.name} ab und scheidet aus dem aktiven Dienst aus", setOf(person.id), setOfNotNull(w.fleet(ship.fleetId).organizationId), person.locationId)
    }

    /** What a battle did to the people who commanded the ships. Nobody is declared dead: rescued, or rescued and wounded. */
    internal fun afterBattle(before: WorldState, start: WorldState, report: BattleReport): WorldState {
        if (start.commands.isEmpty()) return start
        var w = start
        val fleets = report.attackerFleetIds + report.defenderFleetIds
        val now = w.ships.associateBy { it.id }
        for (ship in before.ships.filter { it.fleetId in fleets && it.commanderId != null && it.commanderId != w.playerId }) {
            val person = w.peopleById[ship.commanderId] ?: continue
            val left = now[ship.id]
            val lost = left == null
            val hit = ship.condition - (left?.condition ?: 0)
            val fate = kotlin.random.Random(w.seed xor person.id.value.hashCode() * 2_654_435_761L xor report.id.value.hashCode().toLong()).nextInt(100)
            val wounded = fate < if (lost) 45 else if (hit >= 30) 12 else 0
            val faction = person.factionId
            if (lost && CustodyDesk.takenWithShip(w, person, report)) { w = CustodyDesk.afterShip(w, person, report, before.fleetsById[ship.fleetId]?.organizationId); continue }
            val refuge = if (!lost) person.locationId else fleets.mapNotNull { w.fleetsById[it] }.firstOrNull { it.factionId == faction && w.shipsByFleet[it.id].orEmpty().isNotEmpty() }?.systemId
                ?: w.systems.filter { LogisticsDesk.base(w, it.id, faction) }.minByOrNull { it.id.value }?.id ?: person.locationId
            val c = person.condition
            val moved = person.copy(locationId = refuge, aboard = if (lost) null else person.aboard, duty = if (lost && person.duty.startsWith("Kommando · ${ship.name}")) "Ohne Kommando" else person.duty,
                condition = c.copy(experience = (c.experience + 5).coerceAtMost(10_000), stress = (c.stress + if (lost) 30 else 10).coerceAtMost(100), morale = (c.morale - if (lost) 18 else 0).coerceAtLeast(10),
                    health = if (wounded) (c.health - 45).coerceAtLeast(20) else c.health))
            w = w.person(moved)
            if (lost || wounded) w = w.recordEvent(EventKind.CASUALTY, report.battleId, "Gefecht über ${w.system(report.systemId).name}",
                when { lost && wounded -> "${person.name} überlebt den Verlust von ${ship.name} verwundet"; lost -> "${person.name} wird nach dem Verlust von ${ship.name} gerettet"; else -> "${person.name} wird an Bord von ${ship.name} verwundet" },
                setOf(person.id), setOfNotNull(before.fleetsById[ship.fleetId]?.organizationId), report.systemId)
        }
        return w
    }
}

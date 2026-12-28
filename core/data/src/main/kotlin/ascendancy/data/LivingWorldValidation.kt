package ascendancy.data

import ascendancy.model.*

internal fun validateLivingWorld(world: WorldState) {
    val now = world.hour
    val organizations = world.organizationsById
    val positions = world.positionsById
    val people = world.peopleById
    val systems = world.systemsById
    val factions = world.factions.map { it.id }.toSet()
    val accounts = world.accounts.associateBy { it.id }
    val sectors = world.sectors.associateBy { it.id }
    val bodies = world.bodies.associateBy { it.id }
    val zero = Resources(0, 0, 0)
    require(world.rules.valid) { "Der Spielmodus erlaubt dieses Regelprofil nicht." }
    require(world.account.ownerId in organizations)
    require(world.organizations.all {
        it.name.isNotBlank() && it.factionId in factions && it.foundedHour in 0..now &&
            (it.systemId == null || it.systemId in systems) &&
            (it.ownerPersonId == null || it.ownerPersonId in people) &&
            (it.accountId == null || accounts[it.accountId]?.ownerId == it.id)
    })
    for (organization in world.organizations) {
        val visited = mutableSetOf(organization.id)
        var parent = organization.parentId
        while (parent != null) {
            require(visited.add(parent) && parent in organizations) { "Ungültige Organisationshierarchie." }
            parent = organizations.getValue(parent).parentId
        }
    }
    require(world.accounts.all {
        it.balance.covers(zero) && it.ownerId != null &&
            (people[it.ownerId]?.factionId ?: organizations[it.ownerId]?.factionId) == it.factionId
    })
    require(world.accounts.map { it.ownerId }.distinct().size == world.accounts.size)
    require(world.people.all {
        val condition = it.condition
        it.locationId in systems && it.gender.length <= 24 &&
            (it.birthHour == null || it.birthHour in -200 * GalacticCalendar.YEAR..now) &&
            (it.accountId == null || accounts[it.accountId]?.ownerId == it.id) &&
            it.skills.scores.values.all { score -> score in 0..100 } &&
            it.personality.values().all { score -> score in 0..100 } &&
            listOf(condition.health, condition.morale, condition.stress, condition.satisfaction).all { score -> score in 0..100 } &&
            condition.experience in 0..10_000 && it.goals.all { goal -> goal.weight in 0..100 } &&
            it.memories.size <= 16 && it.memories.all { memory -> memory.hour in 0..now && (memory.otherId == null || memory.otherId in people) } &&
            (it.lastTrainingHour == null || it.lastTrainingHour in 0..now) &&
            (it.biologicalAge == null || it.biologicalAge in 0..200) &&
            it.biography.size <= 32
    }) { "Eine Personalakte enthält ungültige Daten." }
    require(world.ranks.distinctBy { it.track to it.level }.size == world.ranks.size)
    require(world.ranks.all {
        it.name.isNotBlank() && it.level > 0 && it.serviceHours >= 0 && it.experience >= 0 &&
            it.assessment in 0..100 && it.recommendations >= 0
    })
    require(world.memberships.distinctBy { it.personId to it.organizationId }.size == world.memberships.size)
    require(world.memberships.all {
        it.personId in people && it.organizationId in organizations && it.joinedHour in -200 * GalacticCalendar.YEAR..now &&
            (it.rankId == null || it.rankId in world.ranksById) && it.assessment in 0..100
    })
    require(world.positions.all {
        it.organizationId in organizations && it.roleId in world.rolesById && it.name.isNotBlank() &&
            (it.requiredRankId == null || it.requiredRankId in world.ranksById)
    })
    require(world.appointments.distinctBy { it.positionId }.size == world.appointments.size)
    require(world.appointments.all {
        val position = positions[it.positionId] ?: return@all false
        it.roleId == position.roleId && it.startsHour in 0..now && (it.endsHour?.let { end -> end > now } ?: true) &&
            world.membershipsByPerson[it.personId].orEmpty().any { member -> member.organizationId == position.organizationId }
    })
    val exclusive = world.appointments.filter { positions[it.positionId]?.exclusive == true }
    require(exclusive.distinctBy { it.personId }.size == exclusive.size)
    require(world.applications.distinctBy { it.personId to it.positionId }.size == world.applications.size)
    require(world.applications.all {
        val position = positions[it.positionId] ?: return@all false
        it.personId in people && it.hour in 0..now && it.positionId !in world.appointmentsByPosition &&
            world.membershipsByPerson[it.personId].orEmpty().any { member -> member.organizationId == position.organizationId }
    })
    require(world.recommendations.distinctBy { Triple(it.authorId, it.candidateId, it.positionId) }.size == world.recommendations.size)
    require(world.recommendations.all {
        val position = positions[it.positionId] ?: return@all false
        it.authorId != it.candidateId && it.authorId in people && it.candidateId in people && it.hour in 0..now &&
            world.membershipsByPerson[it.candidateId].orEmpty().any { member -> member.organizationId == position.organizationId }
    })
    require(world.delegations.all {
        it.grantorId in people && it.granteeId in people && it.grantorId != it.granteeId &&
            it.organizationId in organizations && it.startsHour in 0..now && it.endsHour > now &&
            it.endsHour - it.startsHour in 24..720 &&
            it.permission in ascendancy.simulation.DELEGABLE
    })
    require(world.relationships.distinctBy { it.from to it.to }.size == world.relationships.size)
    require(world.relationships.all {
        it.from != it.to && it.from in people && it.to in people &&
            listOf(it.trust, it.sympathy, it.respect, it.loyalty, it.affection, it.rivalry).all { score -> score in 0..100 } &&
            (it.lastInteractionHour == null || it.lastInteractionHour in 0..now) && it.cooldownUntil >= 0
    })
    require(world.contracts.all {
        it.principalId in organizations && it.partnerId in organizations && it.startsHour in 0..now && it.endsHour > now
    })
    require(world.systems.all {
        (it.sectorId == null || sectors[it.sectorId]?.region == it.region) && it.strategicValue in 0..100 &&
            (it.economy?.let { economy ->
                economy.stock.covers(zero) && economy.output.covers(zero) && economy.demand.covers(zero) &&
                    economy.infrastructure in 0..100 && economy.security in 0..100 &&
                    listOf(economy.population.civilian, economy.population.industrial, economy.population.service).all { count -> count >= 0 } &&
                    runCatching { economy.population.total }.isSuccess
            } ?: true)
    })
    require(world.bodies.all {
        it.systemId in systems && (it.parentId == null ||
            (bodies[it.parentId]?.systemId == it.systemId &&
                bodies[it.parentId]?.kind == if (it.kind == BodyKind.MOON) BodyKind.PLANET else BodyKind.STAR)) &&
            (it.kind != BodyKind.STAR || it.parentId == null)
    })
    require(world.facilities.all { it.systemId in systems && it.organizationId in organizations })
    require(world.fleets.all { organizations[it.organizationId]?.factionId == it.factionId })
    require(world.shipyards.all { organizations[it.organizationId]?.factionId == it.factionId })
    require(world.chronicle.recent.size <= 512 && world.chronicle.recent.zipWithNext().all { (a, b) -> a.hour <= b.hour })
    require(world.chronicle.milestones.size <= 384 && world.chronicle.milestones.all { it.featured })
    require(world.chronicle.searchable().all {
        it.hour in 0..now && people.keys.containsAll(it.people) && organizations.keys.containsAll(it.organizations) &&
            (it.systemId == null || it.systemId in systems)
    })
    val history = world.chronicle.archive
    require(history.distinctBy { it.year to it.kind }.size == history.size &&
        history.all { it.year in -1..now / GalacticCalendar.YEAR && it.count > 0 } && world.archivedCommerceReports >= 0)

    // V0.3 military referential and capacity invariants (C3 & C4)
    val shipIds = world.ships.associateBy { it.id }
    require(world.squadrons.all { sq ->
        sq.craftId in SquadronCatalog.specs && sq.factionId in factions && sq.systemId in systems &&
            sq.strength in 0..sq.maxStrength && sq.maxStrength > 0 && sq.readiness in 0..100 &&
            sq.damaged >= 0 && sq.strength + sq.damaged <= sq.maxStrength && sq.pilots in 0..sq.maxStrength && sq.fuel in 0..100 && sq.ammo in 0..100 && sq.lost >= 0 &&
            (sq.carrierShipId == null || sq.carrierShipId in shipIds)
    }) { "Ungültige Staffeldaten." }
    require(world.shipyards.all { yard -> yard.spares.all { (craft, count) -> craft in SquadronCatalog.specs && count > 0 } }) { "Ungültiges Depot." }
    for (ship in world.ships) {
        require(world.usedHangarSlots(ship.id) <= ship.profile.hangar) { "Hangarkapazität überschritten." }
    }
    require(world.missions.all {
        it.fleetId in world.fleetsById && it.targetSystemId in systems && it.issuedBy in people && it.startHour in 0..now
    }) { "Ungültiger Einsatzbefehl." }
    require(world.battles.all {
        it.systemId in systems && it.attackerFactionId in factions && it.defenderFactionId in factions &&
            it.startHour in 0..now && it.nextPhaseHour > now
    }) { "Ungültiges Raumgefecht." }
    require(world.groundFormations.all { f ->
        f.factionId in factions && f.organizationId in organizations && f.systemId in systems &&
            (f.embarkedFleetId == null || f.embarkedFleetId in world.fleetsById) &&
            (f.commanderId == null || f.commanderId in people) &&
            f.units.all { (u, count) -> u in GroundUnitCatalog.specs && count >= 0 } &&
            (!f.garrison || f.embarkedFleetId == null) && f.readiness in 0..100 && f.morale in 0..100 && f.supply in 0..100 && f.wounded >= 0 && f.experience in 0..100 &&
            f.damaged.all { (u, count) -> count > 0 && count <= (f.units[u] ?: 0) } && f.returned.all { (u, men) -> u in GroundUnitCatalog.specs && men > 0 }
    }) { "Ungültiger Bodenverband." }
    require(world.story.entries.let { list -> list.size <= LifeStory.LIMIT && list.map { it.key }.toSet().size == list.size && list.all { e -> e.hour in 0..now && e.title.isNotBlank() && e.people.all { it in people } && (e.placeId == null || e.placeId in systems) } }) { "Ungültige persönliche Chronik." }
    require(world.trainingOrders.all { t ->
        t.facilityId in world.facilitiesById && t.unitTypeId in GroundUnitCatalog.specs &&
            t.targetFormationId in world.formationsById && t.factionId in factions &&
            t.startHour in 0..now && (t.status == OrderStatus.QUEUED || t.readyHour > now)
    }) { "Ungültiger Ausbildungsauftrag." }
    require(world.groundOperations.all { op ->
        op.systemId in systems && op.attackerFactionId in factions && op.defenderFactionId in factions &&
            op.startHour in 0..now && op.nextPhaseHour > now
    }) { "Ungültige Bodenoperation." }
    world.ground?.let { session ->
        val op = world.groundOperations.singleOrNull { it.id == session.operationId }
        require(op != null && op.rules == GroundOperation.MAP && op.systemId == session.systemId && world.tactical == null && session.tick in 0..GroundSession.MAX_TICKS &&
            session.tiles.length == GroundSession.WIDTH * GroundSession.HEIGHT && session.points.isNotEmpty()) { "Ungültiges Bodengefecht." }
        val edgeX = GroundSession.WIDTH * GroundSession.FIELD; val edgeY = GroundSession.HEIGHT * GroundSession.FIELD
        require(session.squads.distinctBy { it.id }.size == session.squads.size && session.squads.all { s ->
            s.formationId in (if (s.attacker) op!!.attackerFormationIds else op!!.defenderFormationIds) && s.type in GroundUnitCatalog.specs && s.strength in 0..s.strengthMax && s.strengthMax > 0 &&
                s.shield in 0..s.shieldMax && s.morale in 0..1_000 && s.rounds in 0..s.roundsMax && s.x in 0 until edgeX && s.y in 0 until edgeY
        }) { "Ungültige Trupps." }
        require(session.squads.groupBy { it.formationId to it.type }.all { (key, list) -> world.formationsById[key.first]?.units?.get(key.second) == list.size }) { "Ein Trupp fehlt oder ist doppelt." }
        require(session.points.all { it.hold in -1_000..1_000 } && session.shots.distinctBy { it.id }.size == session.shots.size && session.shots.all { it.id < session.serial && it.damage >= 0 && it.arrival > session.tick })
    }

    require(world.jointOperations.count { it.open } <= JointOperation.OPEN && world.jointOperations.count { !it.open } <= JointOperation.KEPT && world.jointOperations.all { op ->
        op.target in systems && op.home in systems && op.factionId in factions && op.commanderId in people && op.startHour in 0..now && op.phaseHour in 0..now && op.log.size <= JointOperation.LOG && op.spent.covers(zero) &&
            op.open == (op.report == null) && op.open == (op.endHour == null) && (op.goalHour == null || op.goalHour in op.startHour..now)
    }) { "Ungültige Operation." }
    // One force serves one operation at a time.
    world.jointOperations.filter { it.open && it.campaignId == null }.let { open ->
        require(open.flatMap { it.fleets }.let { it.size == it.toSet().size } && open.flatMap { it.formations }.let { it.size == it.toSet().size }) { "Ein Verband ist doppelt verplant." }
    }

    // Nobody is in two places: whoever is held has no office, no command, no journey and no ship.
    require(world.custody.size <= Custody.RECORDS && world.custody.all { r ->
        r.factionId in factions && r.holderId in factions && r.factionId != r.holderId && r.systemId in systems && r.hour in 0..now && r.men > 0 && (r.personId == null || r.personId in people) &&
            (r.formationId == null || r.personId == null && r.unitType in GroundUnitCatalog.specs) && (r.keeperId == null || r.keeperId in people) && r.log.size <= 12 && r.open == (r.endHour == null) && (r.status == CustodyStatus.TRANSFER) == (r.dueHour != null)
    } && world.custody.filter { it.open && it.personId != null }.let { open -> open.distinctBy { it.personId }.size == open.size }) { "Ungültige Gefangenenakte." }
    require(world.captivity.all { (id, r) -> people.getValue(id).let { it.aboard == null && it.locationId == r.systemId } && world.appointmentsByPerson[id].isNullOrEmpty() && world.journeys.none { it.personId == id } &&
        world.ships.none { it.commanderId == id } && world.groundFormations.none { it.commanderId == id } }) { "Eine gefangene Person hat noch Aufgaben." }
    require(world.appointments.all { it.actingFor == null || it.actingFor in people }) { "Ungültige Vertretung." }

    // V0.3.6: independent commands
    require(world.commands.distinctBy { it.id }.size == world.commands.size && world.commands.distinctBy { it.organizationId }.size == world.commands.size && world.commands.all { c ->
        c.organizationId in organizations && c.positionId in positions && accounts[c.accountId]?.ownerId == c.organizationId && c.home in systems && (c.help == null || c.help in systems) &&
            c.campaign.let { it == null || it.target in systems && it.startHour in 0..now && (it.formation == null || it.formation in world.formationsById) }
    }) { "Ungültiges Kommando." }
    require(world.operations.size <= Commands.RECORDS && world.operations.all { it.target in systems && it.startHour <= it.endHour && it.endHour <= now })
    require(world.blockades.all { (system, since) -> system in systems && since in 0..now })

    require(world.chats.distinctBy { it.id }.size == world.chats.size && world.chats.all { c ->
        c.members.isNotEmpty() && c.members.all { it in people && it != world.playerId } && c.messages.size <= Chats.MESSAGES && c.pending.size <= 6 &&
            c.messages.zipWithNext().all { (a, b) -> a.id < b.id && a.hour <= b.hour } && c.messages.all { it.author in people && it.hour in 0..now && it.text.length <= 1_000 }
    }) { "Ungültige Unterhaltung." }
    require(world.scheduledHoloMissions.size <= Chats.MAX_SCHEDULED &&
        world.scheduledHoloMissions.map { it.fleetId }.distinct().size == world.scheduledHoloMissions.size &&
        world.scheduledHoloMissions.all { mission ->
            mission.hour > now && mission.authorId in people && mission.systemId in systems &&
                world.chats.any { it.id == mission.chatId && mission.authorId in it.members }
        }) { "Ungültiger geplanter Flotteneinsatz." }
    require(world.rendezvous.all { it.personId in people && it.systemId in systems && it.hour > now })
    require(world.servicePlan.let { plan ->
        plan.open.size <= ServicePlan.OPEN && plan.dates.size <= ServicePlan.KEEP + ServicePlan.OPEN * 2 && plan.dates.all { d ->
            d.personId in people && d.personId != world.playerId && d.systemId in systems && d.moves in 0..ServicePlan.MOVES && (d.report?.length ?: 0) <= 400 && (d.reaction?.length ?: 0) <= 240 && (!d.state.open || d.end > now)
        } && plan.firstDay.let { it == null || it.personId in people && (it.step == FirstDayStep.SERVICE) == (it.dateId != null && it.step != FirstDayStep.REVIEW && it.step != FirstDayStep.CLOSED) }
    }) { "Ungültiger Dienstplan." }
    require(world.servicePlan.paths.let { list -> list.size <= ServicePlan.PATHS && list.distinctBy { it.personId }.size == list.size && list.all { it.personId in people && it.step in it.kind.steps && it.startHour in 0..now && it.stepHour in it.startHour..now && it.log.size <= 12 } }) { "Ungültiges Ausbildungsziel." }
    require(world.staffTasks.size <= StaffTask.KEPT + StaffTask.RUNNING * 8 && world.staffTasks.count { it.running } <= StaffTask.RUNNING &&
        world.staffTasks.filter { it.running }.let { list -> list.map { it.fleetId }.distinct().size == list.size } && world.staffTasks.all { t ->
            t.targetId in systems && t.homeId in systems && t.startHour in 0..now && t.phaseHour in t.startHour..now && t.log.size <= StaffTask.LOG && t.spent.covers(zero) &&
                (!t.running || t.leaderId in people && t.report == null) && (t.running || t.report != null) && t.open == (t.endHour == null)
        }) { "Ungültiger Stabsauftrag." }
    require(world.affairs.size <= Affair.KEPT + Affair.OPEN && world.affairs.count { it.open } <= Affair.OPEN && world.affairs.all { a ->
        a.personId in people && a.personId != world.playerId && a.placeId in systems && a.startHour in 0..now && a.log.size <= Affair.LOG && a.reason.length <= 400 && a.result.length <= 400 &&
            (a.step == AffairStep.ASKED) == (a.choice == null && a.open) && a.open == (a.endHour == null) && (a.step != AffairStep.REVIEW || a.outcome != null)
    }) { "Ungültiges Anliegen." }
    require(world.tales.size <= Tale.KEPT + 3 && TaleGroup.entries.all { g -> world.tales.count { it.open && it.kind.group == g } <= 1 } && world.tales.all { t ->
        t.personId in people && t.placeId in systems && (t.otherId == null || t.otherId in people) && t.startHour in 0..now && t.sinceHour in t.startHour..now && t.untilHour >= t.sinceHour && t.log.size <= Tale.LOG && t.reason.length <= 400 && t.result.length <= 400 &&
            t.open == (t.endHour == null) && (!t.asks || t.open) && t.path.size <= 8
    }) { "Ungültige Geschichte." }
    require(world.succession?.let { s -> s.postId in world.positionsById && s.startHour in 0..now && s.decideHour >= s.startHour && s.result.length <= 400 && (s.rivalId == null || s.rivalId in people) } != false) { "Ungültige Nachfolge." }
    require(world.systemNotes.all { (system, text) -> system in systems && text.isNotBlank() && text.length <= 300 }) { "Ungültige Systemnotiz." }
    require(world.visited.all { (system, hour) -> system in systems && hour in 0..now })
    require(world.home.let { h ->
        h.moments.size <= HomeLife.MOMENTS && h.moments.all { it.personId in people && it.systemId in systems && it.hour in 0..now && it.note.length <= 300 } && h.aspirations.size <= HomeLife.ASPIRATIONS + 10 &&
            h.aspirations.all { it.personId in people && it.progress in 0..100 && it.startHour in 0..now && (it.endHour == null || it.endHour in it.startHour..now) } && h.aspirations.filter { it.open }.let { l -> l.distinctBy { it.personId }.size == l.size } &&
            (h.residence == null || h.residence!!.systemId in systems && h.residence!!.kind != HomeKind.SERVICE) && (h.household == null || h.household!!.personId in people && h.household!!.personId != world.playerId && h.residence != null) &&
            h.known.keys.all { it in people } && h.distance.keys.all { it in people } && h.parted.keys.all { it in people }
    }) { "Ungültiges Privatleben." }
    require(world.council.let { c ->
        c.members.size <= Council.SEATS && c.members.map { it.personId }.distinct().size == c.members.size && c.members.all { it.personId in people && it.personId != world.playerId } &&
            c.fund in 0..Council.CAP && c.influence in 0..100 && c.passed >= 0 && (c.offer == null) == (c.offerHour == null) && c.motions.size <= Council.KEPT + Council.OPEN * 2 && c.treaties.size <= Council.KEPT + Council.TREATIES
    }) { "Ungültiger Ausschuss." }
    require(world.council.motions.all { m ->
        m.sponsorId in people && m.placeId in systems && m.credits >= 0 && m.startHour in 0..now && m.log.size <= Council.LOG && m.reason.length <= 400 && m.result.length <= 400 &&
            m.open == (m.endHour == null) && (m.open || m.end != null) && m.talks.map { it.personId }.distinct().size == m.talks.size && m.votes.map { it.personId }.distinct().size == m.votes.size &&
            (m.kind == MotionKind.TREATY) == (m.treatyId != null)
    }) { "Ungültiger Antrag." }
    require(world.council.treaties.all { t ->
        t.envoyId in people && t.placeId in systems && t.otherId in systems && t.days in 1..180 && t.gift >= 0 && t.startHour in 0..now && t.log.size <= Council.LOG && t.result.length <= 400 &&
            t.open == (t.endHour == null) && (t.open || t.end != null) && (t.step != TreatyStep.ACTIVE || t.untilHour != null && t.nextHour != null) && world.factions.any { it.id == t.partnerId }
    }) { "Ungültiges Abkommen." }
    require(world.holonet.archived.size <= 512 && world.holonet.read.size <= 512)

    // V0.3.4: personal movement, first meetings, routine jobs and the battle being led
    require(world.people.all { it.aboard == null || world.fleetsById[it.aboard]?.let { fleet -> fleet.systemId == it.locationId } == true }) {
        "Eine Person ist an zwei Orten gemeldet."
    }
    require(world.journeys.distinctBy { it.personId }.size == world.journeys.size && world.journeys.all {
        val traveller = people[it.personId] ?: return@all false
        it.legs.size >= 2 && it.legs.all { leg -> leg in systems } && it.legs.first() == traveller.locationId &&
            traveller.aboard == null && it.departureHour in 0..now && it.arrivalHour > now
    }) { "Ungültige Reise." }
    require(world.encounters.size <= 8 && world.encounters.all {
        it.personId in people && it.personId != world.playerId && it.opensHour >= 0 && (it.systemId == null || it.systemId in systems) &&
            (it.phase != EncounterPhase.ELIGIBLE || it.systemId != null) && (it.metHour == null || it.metHour in 0..now)
    }) { "Ungültige Begegnung." }
    require(world.unmet.none { hidden -> world.relationships.any { it.from == world.playerId && it.to == hidden } }) {
        "Eine unbekannte Person ist bereits als Kontakt geführt."
    }
    require(world.wish == null || world.wish!!.personId in people && world.wish!!.personId != world.playerId) { "Ungültige Zuteilung." }
    require(world.standingOrders.size <= 64 && world.standingOrders.all {
        it.grantorId in people && it.deputyId in people && it.limit.covers(it.spent) && it.spent.covers(zero) && it.startHour in 0..now &&
            it.scope.let { s -> s == null || s.kinds.isNotEmpty() && s.reserve.covers(zero) && s.log.size <= 16 && s.homes.values.all { home -> home in systems } && s.trips.values.all { hour -> hour in 0..now } }
    }) { "Ungültiger Routineauftrag." }
    world.tactical?.let { session ->
        val battle = world.battles.singleOrNull { it.id == session.battleId }
        require(battle != null && battle.systemId == session.systemId && session.tick in 0..TacticalSession.MAX_TICKS) { "Ungültiges Gefecht." }
        val fleets = battle.attackerFleetIds + battle.defenderFleetIds
        require(session.units.distinctBy { it.id }.size == session.units.size && session.units.all {
            it.fleetId in fleets && it.hull in 0..it.hullMax && it.shields in 0..it.shieldsMax && it.hullMax > 0 &&
                (if (it.ward) session.task != null && it.weapons.isEmpty() && !it.commanded else if (it.squadron) it.id in world.squadronsById else it.id in shipIds)
        }) { "Ungültige Gefechtsteilnehmer." }
        require(session.rules in 1..TacticalSession.SYSTEMS && session.marks.size <= TacticalSession.MARKS && session.curve.size <= TacticalSession.MAX_TICKS / 50 + 2 && session.width in 8_000..200_000 && session.height in 8_000..200_000) { "Unbekannte Gefechtsregeln." }
        val present = session.units.map { it.id }.toSet()
        require(session.units.all { unit ->
            val profile = WeaponCatalog.of(unit.classId)
            unit.weapons.distinctBy { it.id }.size == unit.weapons.size && unit.weapons.all { gun ->
                val hardpoint = profile.byId[gun.id]
                hardpoint != null && gun.ammo in 0..hardpoint.ammo && gun.cooldown in 0..hardpoint.cooldown * 2 && gun.step == 0
            } && unit.weaponLoss in 0..100 && unit.engineLoss in 0..100 && unit.shieldLoss in 0..100 && unit.hangarLoss in 0..100 && unit.sensorLoss in 0..100 && unit.jump in 0..TacticalSession.JUMP_TICKS && unit.disrupted >= 0 && unit.fuel in 0..unit.fuelMax && unit.service >= 0 && unit.magazine >= 0
        }) { "Ungültiger Waffenzustand." }
        require(session.salvos.distinctBy { it.id }.size == session.salvos.size && session.salvos.all {
            it.from in present && it.to in present && it.launched <= session.tick && it.arrival > session.tick && it.hits in 0..it.bolts && it.damage >= 0 && it.id <= session.serial
        }) { "Ungültige Salve." }
    }
}

/** The systems of 1.5. Every reference has to exist, every list keeps its limit. */
internal fun validateLegacy(world: WorldState) = with(world.legacy) {
    val people = world.peopleById; val systems = world.systemsById; val now = world.hour
    require(office.distinctBy { it.post }.size == office.size && office.distinctBy { it.personId }.size == office.size && office.all { it.personId in people && it.personId != world.playerId && it.sinceHour in 0..now && it.spent in 0..OfficeSeat.BUDGET && it.log.size <= OfficeSeat.LOG }) { "Ungültiger Stab." }
    require(templates.size <= FleetTemplate.KEPT && templates.all { t -> t.name.length in 2..FleetTemplate.NAME && t.ships.all { it.key in world.hullsById && it.value > 0 } && t.squadrons.all { it.key in SquadronCatalog.specs && it.value > 0 } }) { "Ungültige Vorlage." }
    require(sequences.count { it.open } <= OperationSequence.OPEN && sequences.size <= OperationSequence.OPEN + OperationSequence.KEPT && sequences.all { s -> s.leaderId in people && s.stages.size in 2..OperationSequence.STAGES && s.index in s.stages.indices && s.stages.all { it.target in systems } }) { "Ungültige Einsatzfolge." }
    require(sequences.filter { it.open }.let { l -> l.distinctBy { it.fleetId }.size == l.size }) { "Ein Verband steht in zwei Einsatzfolgen." }
    require(drills.size <= DrillRecord.KEPT && drills.all { it.hour in 0..now && it.ownHull in 0..100 && it.enemyHull in 0..100 }) { "Ungültige Übung." }
    require(works.all { it.systemId in systems && it.startHour in 0..now && (it.state != WorkState.BUILDING || it.readyHour > now) } && works.groupBy { it.systemId }.values.all { it.size <= BaseWork.PER_SYSTEM && it.distinctBy { w -> w.kind }.size == it.size }) { "Ungültiger Ausbau." }
    require(chains.count { it.open } <= 1 && chains.size <= RegionalChain.KEPT && chains.all { it.placeId in systems && it.contactId in people && it.startHour in 0..now && it.steps.size <= 8 && (it.open || it.endHour != null) }) { "Ungültige Ereigniskette." }
    portfolio?.let { p -> require(p.budget >= 0 && p.standing in 0..100 && p.projects.count { it.good == null } <= Portfolio.RUNNING && p.projects.all { it.placeId in systems } && p.accords.all { it.from in systems && it.to in systems } && p.reviews.size <= 13) { "Ungültiges Ressort." } }
    require(careers.size <= CareerNote.KEPT && careers.all { it.personId in people && (it.otherId == null || it.otherId in people) && it.hour in 0..now }) { "Ungültige Laufbahnnotiz." }
}

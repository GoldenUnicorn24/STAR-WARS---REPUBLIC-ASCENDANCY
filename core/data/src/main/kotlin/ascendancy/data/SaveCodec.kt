package ascendancy.data

import ascendancy.model.*
import ascendancy.model.assignment.DayOneAssignments
import ascendancy.simulation.StoryDesk
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Base64

object SaveCodec {
    /** 17 adds [Legacy], the difficulty and the record of functional ship systems. All of it is optional: a campaign of format 16 opens unchanged, with an empty staff and standard difficulty. */
    const val VERSION = 17
    const val MAX_BYTES = 16 * 1024 * 1024
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Serializable
    internal data class Envelope(val version: Int, val sha256: String, val payload: String)

    data class Decoded(val world: WorldState, val sourceVersion: Int, val needsBackup: Boolean)

    fun encode(world: WorldState): ByteArray {
        val payload = json.encodeToString(WorldState.serializer(), world)
        val versioned = Envelope(VERSION, digest(payload), payload)
        return json.encodeToString(Envelope.serializer(), versioned).encodeToByteArray().also {
            check(it.size <= MAX_BYTES) { "Spielstand überschreitet das Größenlimit." }
        }
    }

    fun decode(bytes: ByteArray): Decoded {
        require(bytes.size in 1..MAX_BYTES) { "Spielstand hat eine ungültige Größe." }
        val envelope = json.decodeFromString(Envelope.serializer(), bytes.decodeToString(throwOnInvalidSequence = true))
        require(envelope.version in 1..VERSION) { "Diese Spielstandversion wird nicht unterstützt." }
        require(envelope.sha256 == digest(envelope.payload)) { "Die Prüfsumme des Spielstands stimmt nicht." }
        val original = json.decodeFromString(WorldState.serializer(), envelope.payload)
        // Only recover optional image data after authenticating the complete envelope.
        val world = original.copy(
            portrait = original.portrait?.takeIf(::validPortrait),
            companionFullBody = original.companionFullBody?.takeIf { validPortrait(it) && Encounters.companion in original.peopleById },
            portraits = original.portraits.filterValues(::validPortrait),
        )
        val upgraded = if (envelope.version < 3) {
            require(world.contentVersion == 1) { "Das alte Speicherformat enthält eine unbekannte Szenarioversion." }
            validateCore(world)
            OpeningScenario.migrateLegacy(world)
        } else world
        val roster = PortraitAssignments.initialize(upgraded)
        val naval = NavalCatalog.reprice(if (envelope.version < 5) NavalCatalog.upgrade(roster) else roster)
        // Format 8: command rights became explicit, the joint command exists as a vacant post. Nobody is appointed.
        val joint = if (envelope.version < 8) PortraitAssignments.initialize(JointCommand.install(naval)) else naval
        // Format 9 only adds fields: ages in drafts, postings of officers. Nothing in an older campaign is changed.
        // Format 10 adds batteries, salvos in flight and measured battle records. A battle that is already running keeps its old rules to the end.
        val demographic = GalaxyDemographics.normalizeWorld(joint)
        val sanitized = if (envelope.version < 6) sanitizeLegacyOrders(demographic) else demographic
        // Format 11 adds the funding rule, one-time grants, the help and the number of the last paid assignment. Accounts stay as they are.
        val armed = HardpointMigration.apply(sanitized)
        // Format 13 only adds fields: battles on the ground map, people who are held, joint operations. A ground operation that is already running ends under its old rules.
        // Format 12: supply ships get their store, ships their file, munition and fuel are counted on their own. Nothing is repaired, refilled or announced.
        val hardpoints = if (envelope.version < 12) PortraitAssignments.initialize(Commands.install(LogisticsSetup.migrate(armed), fresh = false)).let { it.copy(holonet = HoloSettings(since = it.hour)) } else armed
        validate(hardpoints)
        // The personal chronicle begins with what the chronicle of an older campaign still knows about the player.
        val told = if (envelope.version < 14) StoryDesk.day(hardpoints) else hardpoints
        val withCanon = CanonicalNpcCatalog.ensureInstalled(told)
        val assigned = if (envelope.version < 16) DayOneAssignments.install(withCanon, announce = false) else withCanon
        return Decoded(assigned, envelope.version, envelope.version != VERSION || assigned != original)
    }

    /**
     * Cleanly cancels & refunds any saved BuildOrder or TrainingOrder from older formats (< 6)
     * that violates current faction/era/control rules (e.g. a yard captured by an enemy or a
     * non-creative cross-faction/future-era order), without deleting historical dispatches.
     */
    private fun sanitizeLegacyOrders(initial: WorldState): WorldState {
        var world = initial
        var changed = false

        fun refundAmount(paid: Resources, status: OrderStatus): Resources =
            if (status == OrderStatus.QUEUED) paid
            else Resources((paid.credits * 60L) / 100L, (paid.alloy * 60L) / 100L, (paid.fuel * 60L) / 100L)

        fun creditRefund(factionId: EntityId, refund: Resources, sourceId: EntityId) {
            if (refund == ZERO) return
            if (factionId == world.account.factionId) {
                val seq = world.nextId
                val entry = LedgerEntry(EntityId("ledger.run.$seq"), world.account.id, world.hour, refund, LedgerReason.REFUND, sourceId)
                world = world.copy(
                    nextId = seq + 1,
                    account = world.account.copy(balance = world.account.balance + refund),
                    ledger = world.ledger + entry,
                )
            } else {
                val target = world.accountForFaction(factionId) ?: return
                val updated = target.copy(balance = target.balance + refund)
                world = world.copy(accounts = world.accounts.map { if (it.id == target.id) updated else it })
            }
        }

        val invalidBuildOrders = world.orders.filter { order ->
            val yard = world.yardsById[order.shipyardId] ?: return@filter true
            val controlled = world.systemsById[yard.systemId]?.controllerId == yard.factionId
            if (!controlled) return@filter true
            if (order.repairOf != null) return@filter false
            val sqId = order.squadronClassId
            if (sqId != null) {
                val spec = SquadronCatalog.specs[sqId] ?: return@filter true
                !SquadronCatalog.available(world, yard, spec)
            } else {
                val hull = world.hullsById[order.hullId] ?: return@filter true
                !NavalCatalog.permitted(world, yard, hull)
            }
        }
        if (invalidBuildOrders.isNotEmpty()) {
            changed = true
            val invalidIds = invalidBuildOrders.map { it.id }.toSet()
            world = world.copy(orders = world.orders.filterNot { it.id in invalidIds })
            for (order in invalidBuildOrders) {
                val yard = world.yardsById[order.shipyardId] ?: continue
                creditRefund(yard.factionId, refundAmount(order.paid, order.status), order.id)
            }
        }

        val invalidTraining = world.trainingOrders.filter { order ->
            val facility = world.facilitiesById[order.facilityId] ?: return@filter true
            val controlled = world.systemsById[facility.systemId]?.controllerId == order.factionId
            if (!controlled) return@filter true
            val spec = GroundUnitCatalog.specs[order.unitTypeId] ?: return@filter true
            !GroundUnitCatalog.available(world, facility, spec)
        }
        if (invalidTraining.isNotEmpty()) {
            changed = true
            val invalidIds = invalidTraining.map { it.id }.toSet()
            world = world.copy(trainingOrders = world.trainingOrders.filterNot { it.id in invalidIds })
            for (order in invalidTraining) {
                creditRefund(order.factionId, refundAmount(order.paid, order.status), order.id)
            }
        }

        return if (changed) world else initial
    }

    internal fun isInvalid(error: Exception): Boolean =
        error is IllegalArgumentException || error is SerializationException || error is java.nio.charset.CharacterCodingException

    internal fun digest(payload: String): String = MessageDigest.getInstance("SHA-256")
        .digest(payload.encodeToByteArray()).joinToString("") { "%02x".format(it) }

    fun validate(world: WorldState) {
        val service = world.service
        require(service.serial > 0 && service.successes in 0 until service.serial + 1 && service.available >= 0)
        service.active?.let { job ->
            require(job.serial == service.serial && job.system in world.systemsById && job.issuer in world.peopleById)
            require(job.organization in world.organizationsById && job.title.length <= 160)
            require(job.phase != DutyPhase.OFFER && (job.phase.terminal || job.deadline != null))
            if (job.steps.isEmpty() && (job.phase == DutyPhase.WAIT || job.phase == DutyPhase.WORK)) require(job.ready != null)
            require(job.done in 0..job.steps.size && job.steps.size <= 12 && job.log.size <= 24)
            require(job.steps.all { it.system in world.systemsById && it.title.length <= 200 && it.hours in 0..1000 })
        }
        require(world.contentVersion == OpeningScenario.CONTENT_VERSION) { "Unbekannte Szenarioversion." }
        validateCore(world)
        validateLivingWorld(world)
        validateLegacy(world)
        require(world.officialAssignments.all {
            it.playerId == world.playerId && it.companionId in world.peopleById && it.companionId != it.playerId &&
                it.assignedDay.toLong() in 0..(world.hour / GalacticCalendar.DAY) &&
                it.role.isNotBlank() && it.assigningInstitution.isNotBlank()
        }) { "Ungültige Zuteilung." }
        require(world.hulls.associateBy { it.id } == NavalCatalog.profiles.mapValues { it.value.hull })
        val activeEmerg = world.emergencyOrders.filter { it.status == EmergencyOrderStatus.ACTIVE }
        val emergShipRefs = activeEmerg.flatMap { listOfNotNull(it.shipId, it.helperShipId) }
        require(world.emergencyOrders.size <= JumpThresholds.MAX_TOTAL_ORDERS && emergShipRefs.size == emergShipRefs.toSet().size) { "Ungültige Notfallaufträge." }
        require(world.emergencyOrders.all { e ->
            e.systemId in world.systemsById &&
                (e.targetSystemId == null || e.targetSystemId in world.systemsById) &&
                e.startHour in 0..world.hour && e.readyHour >= e.startHour &&
                e.paid.covers(ZERO) && e.storesUsed.valid &&
                (e.status != EmergencyOrderStatus.ACTIVE || (
                    e.readyHour > world.hour &&
                        e.fleetId in world.fleetsById &&
                        world.ships.any { it.id == e.shipId } &&
                        (e.helperShipId == null || world.ships.any { it.id == e.helperShipId })
                ))
        }) { "Ungültige Notfallauftragsdaten." }
        require(world.ships.all { ship ->
            with(ship.systems) {
                listOfNotNull(engines, hyperdrive, shields, weapons, sensors, hangar, supply, ammo, fuel, ship.wear).all { it in 0..100 } &&
                    ship.history.size <= Logistics.HISTORY && ship.history.all { entry -> entry.hour in 0..world.hour && entry.loss.values.all { it >= 0 } } &&
                    (ship.stores == null || ship.tender && ship.stores!!.valid && ship.stores!!.within(Logistics.CAPACITY)) &&
                    (hangar != null) == (ship.profile.hangar > 0) && crew in 0..ship.profile.crew
            }
        })
    }

    private fun validateCore(world: WorldState) {
        require(world.hour in 0..10_000 * GalacticCalendar.YEAR && world.nextId in 1 until Long.MAX_VALUE / 2) {
            "Spielzeit oder ID-Zähler ist ungültig."
        }
        val ids = buildList {
            addAll(world.factions.map { it.id })
            addAll(world.roles.map { it.id })
            addAll(world.people.map { it.id })
            addAll(world.appointments.map { it.id })
            addAll(world.systems.map { it.id })
            addAll(world.routes.map { it.id })
            add(world.account.id)
            addAll(world.ledger.map { it.id })
            addAll(world.hulls.map { it.id })
            addAll(world.fleets.map { it.id })
            addAll(world.fleets.mapNotNull { it.voyage?.id })
            addAll(world.ships.map { it.id })
            addAll(world.shipyards.map { it.id })
            addAll(world.orders.map { it.id })
            addAll(world.emergencyOrders.map { it.id })
            addAll(world.clones.map { it.id })
            addAll(world.stations.map { it.id })
            addAll(world.awards.map { it.id })
            addAll(world.mentoringLog.map { it.id })
            addAll(world.holoBroadcasts.map { it.id })
            addAll(world.officialAssignments.map { it.id })
            addAll(world.scheduledHoloMissions.map { it.id })
            addAll(world.servicePlan.dates.map { it.id })
            addAll(world.staffTasks.map { it.id })
            addAll(world.affairs.map { it.id })
            addAll(world.council.motions.map { it.id })
            addAll(world.tales.map { it.id })
            addAll(world.council.treaties.map { it.id })
            addAll(world.dispatches.map { it.id })
            add(world.corridor.id)
            addAll(world.acceptedCommands)
            addAll(world.dailyNpcCommands)
            addAll(world.commandOrders)
            addAll(world.organizations.map { it.id })
            addAll(world.memberships.map { it.id })
            addAll(world.ranks.map { it.id })
            addAll(world.positions.map { it.id })
            addAll(world.applications.map { it.id })
            addAll(world.recommendations.map { it.id })
            addAll(world.delegations.map { it.id })
            addAll(world.relationships.map { it.id })
            addAll(world.accounts.map { it.id })
            addAll(world.contracts.map { it.id })
            addAll(world.sectors.map { it.id })
            addAll(world.bodies.map { it.id })
            addAll(world.facilities.map { it.id })
            addAll(world.chronicle.searchable().map { it.id })
            addAll(world.squadrons.map { it.id })
            addAll(world.missions.map { it.id })
            addAll(world.battles.map { it.id })
            addAll(world.battleReports.map { it.id })
            addAll(world.groundFormations.map { it.id })
            addAll(world.trainingOrders.map { it.id })
            addAll(world.groundOperations.map { it.id })
            addAll(world.groundReports.map { it.id })
            addAll(world.encounters.map { it.id })
            addAll(world.journeys.map { it.id })
            addAll(world.standingOrders.map { it.id })
            addAll(world.custody.map { it.id })
            addAll(world.jointOperations.map { it.id })
            with(world.legacy) { addAll(templates.map { it.id }); addAll(sequences.map { it.id }); addAll(drills.map { it.id }); addAll(works.map { it.id }); addAll(chains.map { it.id }); portfolio?.let { p -> addAll(p.projects.map { it.id }); addAll(p.accords.map { it.id }) } }
        }
        require(ids.all { it.value.matches(ID) } && ids.toSet().size == ids.size) { "Entitäts-IDs sind ungültig: " + ids.groupingBy { it.value }.eachCount().filter { it.value > 1 || !it.key.matches(ID) }.keys.take(3) }
        require(ids.all {
            val suffix = it.value.substringAfter(".run.", "")
            suffix.isEmpty() || (suffix.toLongOrNull() ?: 0L) in 1 until world.nextId
        })
        require(world.playerId in world.people.map { it.id })
        val factions = world.factions.map { it.id }.toSet()
        val systems = world.systems.map { it.id }.toSet()
        val hulls = world.hulls.associateBy { it.id }
        val people = world.people.associateBy { it.id }
        val roles = world.roles.map { it.id }.toSet()
        val fleets = world.fleets.associateBy { it.id }
        val yards = world.shipyards.associateBy { it.id }
        require(world.account.factionId == world.player.factionId && world.account.balance.covers(ZERO))
        require(world.people.all { it.factionId in factions && it.origin in systems && it.name.isNotBlank() && it.age in 0..150 })
        require(world.appointments.all {
            people[it.personId]?.factionId == it.factionId && it.roleId in roles
        })
        require(world.factions.count { it.allegiance == Allegiance.REPUBLIC } == 1)
        require(world.systems.all {
            it.ownerId in factions && it.controllerId in factions &&
                (it.orbitalControllerId == null || it.orbitalControllerId in factions) &&
                it.mapX in 0..1000 && it.mapY in 0..1000
        })
        val routeHours = world.routes.associate { setOf(it.from, it.to) to it.hours }
        require(routeHours.size == world.routes.size && world.routes.all {
            it.from in systems && it.to in systems && it.from != it.to && it.hours in 1..100_000
        })
        require(world.fleets.all {
            it.factionId in factions && it.systemId in systems &&
                (it.voyage?.let { voyage ->
                    val legs = voyage.legs.zipWithNext().map { (from, to) -> routeHours[setOf(from, to)] }
                    voyage.legs.firstOrNull() == it.systemId && legs.isNotEmpty() &&
                        legs.all { duration -> duration != null } &&
                        voyage.departureHour in 0..world.hour && voyage.arrivalHour > world.hour &&
                        // Whoever has turned back is home after the time already flown, which is never longer than there and back.
                        (ascendancy.simulation.RouteDesk.back(voyage.legs) && voyage.arrivalHour - voyage.departureHour in 1..10_000 || (voyage.arrivalHour - voyage.departureHour - legs.sumOf { duration -> duration?.toLong() ?: 0L }).let { detour -> detour >= 0 && detour % ascendancy.simulation.Rules.DETOUR == 0L && detour / ascendancy.simulation.Rules.DETOUR < legs.size })
                } ?: true)
        })
        require(world.ships.all {
            it.fleetId in fleets && it.hullId in hulls && it.condition in 0..100 &&
                it.commissionedHour in 0..world.hour && (it.commanderId == null || it.commanderId in people)
        })
        require(world.fleets.all { it.voyage == null || world.shipsByFleet[it.id].orEmpty().isNotEmpty() })
        require(world.hulls.all { it.cost.covers(ZERO) && it.buildHours > 0 })
        require(world.shipyards.all {
            it.systemId in systems && it.factionId in factions && it.supervisorId in people &&
                it.slots >= 1 && it.maxQueue >= it.slots
        })
        require(world.orders.mapNotNull { it.repairOf }.let { it.size == it.toSet().size })
        val ordersByYard = world.orders.groupBy { it.shipyardId }
        require(ordersByYard.all { (yardId, list) ->
            val yard = yards[yardId] ?: return@all false
            list.size <= yard.maxQueue && list.count { it.status == OrderStatus.ACTIVE } <= yard.slots
        })
        require(world.orders.all { order ->
            val yard = yards[order.shipyardId] ?: return@all false
            val hull = hulls[order.hullId] ?: return@all false
            val squadronSpec = order.squadronClassId?.let { SquadronCatalog.specs[it] ?: return@all false }
            val ship = order.repairOf?.let { target -> world.ships.singleOrNull { it.id == target } ?: return@all false }
            if (ship != null) {
                val fleet = fleets.getValue(ship.fleetId)
                if (ship.hullId != hull.id || fleet.voyage != null ||
                    fleet.systemId != yard.systemId || fleet.factionId != yard.factionId
                ) return@all false
            }
            if (order.spares < 0 || order.spares > 0 && (squadronSpec == null || order.spares > squadronSpec.maxStrength)) return@all false
            if (order.repairOf != null && (order.paid.credits < 0 || order.paid.alloy < 0 || order.totalHours !in 1..400)) return@all false
            // Before format 12 the price of a repair included the shields, so an order that was running then keeps its own price.
            val expectedCost = if (order.spares > 0) ascendancy.simulation.MilitaryRules.spareCost(squadronSpec!!, order.spares) else squadronSpec?.cost ?: if (ship != null) order.paid else hull.cost
            val expectedHours = (if (order.spares > 0) ascendancy.simulation.MilitaryRules.spareHours(squadronSpec!!, order.spares) else squadronSpec?.buildHours ?: if (ship != null) order.totalHours else hull.buildHours).toLong()
            val timingOk = if (order.status == OrderStatus.ACTIVE) {
                order.startHour in 0..world.hour && order.readyHour > world.hour &&
                    order.readyHour - order.startHour == expectedHours + order.heldHours && order.heldHours in 0..400
            } else {
                order.startHour in 0..world.hour && order.totalHours.toLong() == expectedHours
            }
            timingOk && (order.paid == expectedCost || order.repairOf == null && order.squadronClassId == null && NavalCatalog.wasPrice(hull.id, order.paid) || (world.rules.unlimitedResources && order.paid == ZERO))
        })
        require(world.ledger.all { it.accountId == world.account.id && it.hour in 0..world.hour })
        val subjects = (ids + world.battleReports.map { it.battleId } + world.groundReports.map { it.operationId }).toSet()
        require(world.dispatches.all {
            it.participants.all { id -> id.value.matches(ID) } &&
                it.hour in 0..world.hour && it.subjectId in subjects && (it.systemId == null || it.systemId in systems)
        })
        require(world.corridor.systemId in systems && world.corridor.disruptionHour > 0)
        require((world.corridor.status == CorridorStatus.WATCH) == (world.hour < world.corridor.disruptionHour))
        require(world.acceptedCommands.all { it.value.startsWith("cmd.") && !it.value.startsWith("cmd.ai-") })
        require(world.dailyNpcCommands.size <= 8 && world.dailyNpcCommands.all {
            it.value.startsWith("cmd.ai-${world.hour / GalacticCalendar.DAY}-")
        })
        require(world.commandOrders.size <= ascendancy.simulation.WarDesk.DAILY_LIMIT && world.commandOrders.all { it.value.startsWith("cmd.ai-${world.hour / GalacticCalendar.DAY}-") })
        world.portrait?.let { require(validPortrait(it)) }
        world.companionFullBody?.let { require(Encounters.companion in people && validPortrait(it)) }
        require(world.portraits.all { (id, picture) -> id in people && validPortrait(picture) })
    }

    internal fun validPortrait(portrait: CommanderPortrait): Boolean {
        if (portrait.jpegBase64.length !in 4..384_000) return false
        val bytes = try {
            Base64.getDecoder().decode(portrait.jpegBase64)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
    }

    private val ZERO = Resources(0, 0, 0)
    private val ID = Regex("[a-zA-Z0-9][a-zA-Z0-9.-]{0,95}")
}

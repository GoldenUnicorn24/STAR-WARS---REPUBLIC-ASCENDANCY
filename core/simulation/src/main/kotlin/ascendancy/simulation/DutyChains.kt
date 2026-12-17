package ascendancy.simulation

import ascendancy.model.*

/**
 * Assignments with several stages. A stage is complete when the world shows it: the ships are supplied, the fleet
 * is in orbit, the report of the battle exists. The ordinary screens count just as much as the shortcut on Today.
 */
internal object DutyChains {
    private fun WorldState.flight(fleet: EntityId, kind: MissionKind, target: EntityId): FlightPlan? =
        (MilitaryRules.issueMission(this, playerId, fleet, kind, target) as? Quote.Available)?.value

    private fun ready(ship: Ship, w: WorldState) = ship.canJump && ship.systems.supply >= 50 && ship.condition >= 50 &&
        ship.systems.crew * 2 >= ship.profile.crew && !w.inRepair(ship)

    private fun fit(unit: GroundFormation) = unit.totalElements >= 2 && unit.supply >= 40 && unit.readiness >= 50

    /** What still has to be done before the READY stage counts. */
    fun deficits(w: WorldState, d: Duty): List<String> = buildList {
        w.shipsByFleet[d.fleet].orEmpty().forEach { ship ->
            when {
                w.inRepair(ship) -> add("${ship.name}: in der Werft")
                !ship.canJump || ship.condition < 50 -> add("${ship.name}: Reparatur nötig")
                ship.systems.supply < 50 -> add("${ship.name}: Vorrat ${ship.systems.supply} von 50")
                ship.systems.crew * 2 < ship.profile.crew -> add("${ship.name}: Besatzung unter der Hälfte")
            }
        }
        w.formationsById[d.unit]?.let { unit ->
            if (unit.totalElements < 2) add("${unit.name}: mindestens zwei Einheiten, Ausbildung beauftragen")
            if (unit.supply < 40) add("${unit.name}: Versorgung ${unit.supply} von 40")
            if (unit.readiness < 50) add("${unit.name}: Bereitschaft ${unit.readiness} von 50")
        }
    }

    private fun chain(w: WorldState, org: EntityId, issuer: EntityId, kind: DutyKind, title: String, skill: Skill, target: EntityId,
                      steps: List<DutyStep>, fleet: EntityId? = null, unit: EntityId? = null) =
        Duty(w.service.serial, org, issuer, target, w.system(target).controllerId, kind, title, skill, fleet, unit, steps = steps)

    /** Blockades and landings come from the actual front, not from a list. */
    fun military(w: WorldState, org: EntityId, issuer: EntityId): Duty? {
        val faction = w.player.factionId
        val fleets = w.fleets.filter { w.canCommand(w.playerId, it) && it.voyage == null && !w.inBattle(it) && !w.shipsByFleet[it.id].isNullOrEmpty() }
        val fleet = fleets.maxByOrNull { f -> w.shipsByFleet.getValue(f.id).sumOf { it.profile.strength } } ?: return null
        val home = fleet.systemId
        // Headquarters does not send ships it cannot fuel. Until stocks recover there is other work.
        val missing = w.shipsByFleet.getValue(fleet.id).filter { it.systems.supply < 50 }.sumOf { 100L - it.systems.supply }
        if (missing > (w.accountForFaction(fleet.factionId)?.balance?.fuel ?: 0) && !w.rules.unlimitedResources) return null
        val hostile = w.systems.filter { MilitaryRules.isHostileFaction(w, faction, it.controllerId) }
        fun enemyOrbit(system: EntityId) = w.fleets.filter { it.systemId == system && it.voyage == null &&
            MilitaryRules.isHostileFaction(w, faction, it.factionId) && !w.shipsByFleet[it.id].isNullOrEmpty() }
        val unit = w.groundFormations.filter { !it.garrison && w.canCommandGround(w.playerId, it) && w.activeGroundOpFor(it.id) == null &&
            (it.embarkedFleetId == fleet.id || it.embarkedFleetId == null && it.systemId == home) && it.totalElements > 0 }
            .maxByOrNull { it.totalElements }
        val blockade = hostile.filter { it.ownerId == faction }.firstNotNullOfOrNull { system ->
            val enemy = enemyOrbit(system.id)
            if (enemy.isEmpty() || w.flight(fleet.id, MissionKind.ATTACK, system.id) == null) null
            else system.takeIf { CombatEngine.forecast(w, setOf(fleet.id), enemy.map { it.id }.toSet(), system.id).maxWinPct >= 45 }
        }
        // A world of the own side that is cut off comes before everything else, if the fleet can win there.
        relief(w, fleet)?.let { return strike(w, org, issuer, fleet, it) }
        val strike = blockade?.takeIf { w.service.serial % 2 == 0L }
        if (strike == null && unit != null && (unit.embarkedFleetId == fleet.id || MilitaryRules.embarkFormation(w, w.playerId, unit.id, fleet.id) == null)) {
            fun promising(system: EntityId): Boolean {
                val defenders = w.groundFormations.filter { it.systemId == system && it.embarkedFleetId == null && it.factionId != faction && it.totalElements > 0 }
                return defenders.isEmpty() || GroundEngine.formationPower(w, setOf(unit.id)) * 4 >= GroundEngine.formationPower(w, defenders.map { it.id }.toSet()) * 3
            }
            val landing = hostile.filter { enemyOrbit(it.id).isEmpty() && promising(it.id) && (it.id == home || w.flight(fleet.id, MissionKind.ATTACK, it.id) != null) }
                .maxByOrNull { (if (it.ownerId == faction) 1000 else 0) + it.strategicValue }
            if (landing != null) return landing(w, org, issuer, fleet, unit, landing)
        }
        if (strike != null) return strike(w, org, issuer, fleet, strike)
        return escort(w, org, issuer, fleet)
    }

    private fun relief(w: WorldState, fleet: Fleet): StarSystem? = w.systems.filter { it.controllerId == fleet.factionId && it.id != fleet.systemId }.filter { s ->
        val enemy = WarDesk.hostiles(w, fleet.factionId, s.id)
        // Who is already under way there needs no second order.
        enemy.isNotEmpty() && w.commands.none { it.campaign?.kind == CampaignKind.DEFENCE && it.campaign?.target == s.id } && w.flight(fleet.id, MissionKind.ATTACK, s.id) != null &&
            CombatEngine.forecast(w, setOf(fleet.id), enemy, s.id).maxWinPct >= 45
    }.maxWithOrNull(compareBy({ it.strategicValue }, { it.id.value }))

    private fun strike(w: WorldState, org: EntityId, issuer: EntityId, fleet: Fleet, target: StarSystem) =
        chain(w, org, issuer, DutyKind.STRIKE, (if (target.controllerId == fleet.factionId) "Entsatz für " else "Blockade brechen · ") + target.name, Skill.STRATEGY, target.id, listOf(
            DutyStep(StepKind.READY, "${fleet.name} versorgt und einsatzbereit", fleet.systemId),
            DutyStep(StepKind.DEPLOY, "Anflug auf ${target.name}", target.id),
            DutyStep(StepKind.HOLD, "Orbit freikämpfen", target.id),
            DutyStep(StepKind.RETURN, "Rückkehr nach ${w.system(fleet.systemId).name}", fleet.systemId)), fleet.id)

    private fun landing(w: WorldState, org: EntityId, issuer: EntityId, fleet: Fleet, unit: GroundFormation, target: StarSystem) =
        chain(w, org, issuer, DutyKind.LANDING, "Landung auf ${target.name}", Skill.TACTICS, target.id, listOf(
            DutyStep(StepKind.READY, "Regiment und Transportverband einsatzbereit", fleet.systemId),
            DutyStep(StepKind.EMBARK, "${unit.name} einschiffen", fleet.systemId),
            DutyStep(StepKind.DEPLOY, "Orbit von ${target.name} erreichen", target.id),
            DutyStep(StepKind.LAND, "Bodenoperation bis zur Entscheidung", target.id),
            DutyStep(StepKind.RETURN, "Verband zurück nach ${w.system(fleet.systemId).name}", fleet.systemId)), fleet.id, unit.id)

    private fun escort(w: WorldState, org: EntityId, issuer: EntityId, fleet: Fleet): Duty? {
        val home = fleet.systemId
        val friendly = w.systems.filter { it.controllerId == w.player.factionId && it.id != home }
        fun near(s: StarSystem) = (w.flight(fleet.id, MissionKind.ESCORT, s.id)?.hours ?: Int.MAX_VALUE) <= 96
        // Two of three convoys go where the war has left a reason for them. The third keeps the ordinary traffic going.
        val rebuilding = friendly.filter { it.economy?.rebuild != null }.sortedByDescending { it.strategicValue }
        val exposed = friendly.filter { s -> w.routesBySystem[s.id].orEmpty().any { r -> WarDesk.hostiles(w, fleet.factionId, if (r.from == s.id) r.to else r.from).isNotEmpty() } }.sortedByDescending { it.strategicValue }
        val reason = when ((w.service.serial % 3).toInt()) { 0 -> rebuilding + exposed; 1 -> exposed + rebuilding; else -> emptyList() }.firstOrNull(::near)
        val port = reason ?: (friendly.drop((w.service.serial % friendly.size.coerceAtLeast(1)).toInt()) + friendly).firstOrNull(::near) ?: return null
        val title = when { reason == null -> "Geleitschutz nach "; port.economy?.rebuild != null -> "Hilfsgüter nach "; else -> "Bedrohte Route nach " } + port.name
        return chain(w, org, issuer, DutyKind.ESCORT, title, Skill.TACTICS, port.id, listOf(
            DutyStep(StepKind.READY, "${fleet.name} versorgt und einsatzbereit", home),
            DutyStep(StepKind.DEPLOY, "Geleit nach ${port.name}", port.id),
            DutyStep(StepKind.HOLD, "Korridor über ${port.name} sichern", port.id, 24),
            DutyStep(StepKind.RETURN, "Rückkehr nach ${w.system(home).name}", home)), fleet.id)
    }

    /**
     * Everything a command can be asked to do right now, one entry per kind. They all come from the real situation:
     * enemy ships in an orbit that can be reached, an own port within four days, a shipyard that may be used.
     */
    fun options(w: WorldState, org: EntityId, issuer: EntityId): List<Duty> {
        val faction = w.player.factionId
        val fleet = w.fleets.filter { w.canCommand(w.playerId, it) && it.voyage == null && !w.inBattle(it) && !w.shipsByFleet[it.id].isNullOrEmpty() }
            .maxByOrNull { f -> w.shipsByFleet.getValue(f.id).sumOf { it.profile.strength } }
        val yard = w.shipyards.firstOrNull { w.canCommission(w.playerId, it) && w.system(it.systemId).controllerId == it.factionId }
        return buildList {
            if (yard != null) add(chain(w, org, issuer, DutyKind.BUILDUP, "Aufbau · ${yard.name}", Skill.ADMINISTRATION, yard.systemId, listOfNotNull(
                DutyStep(StepKind.PRODUCE, "Ein neues Schiff oder eine neue Staffel in Dienst stellen", yard.systemId, 240),
                fleet?.let { DutyStep(StepKind.READY, "${it.name} versorgt und einsatzbereit", it.systemId) }), fleet?.id))
            if (fleet == null) return@buildList
            escort(w, org, issuer, fleet)?.let(::add)
            val contact = w.systems.filter { MilitaryRules.isHostileFaction(w, faction, it.controllerId) || it.controllerId == faction && it.id != fleet.systemId }.mapNotNull { system ->
                val enemy = w.fleets.filter { it.systemId == system.id && it.voyage == null && MilitaryRules.isHostileFaction(w, faction, it.factionId) && !w.shipsByFleet[it.id].isNullOrEmpty() }
                val plan = if (enemy.isEmpty()) null else w.flight(fleet.id, MissionKind.ATTACK, system.id)
                val chance = if (plan == null) 0 else CombatEngine.forecast(w, setOf(fleet.id), enemy.map { it.id }.toSet(), system.id).maxWinPct
                // Own systems first, then fights with fair odds, then the short way.
                if (plan == null || chance < 45) null else system to plan.hours - (if (system.ownerId == faction) 1_000 else 0) + if (chance < 70) 500 else 0
            }.minByOrNull { it.second }
            contact?.let { add(strike(w, org, issuer, fleet, it.first)) }
        }
    }

    private fun serial(id: EntityId) = id.value.substringAfterLast(".run.", "").toLongOrNull() ?: -1

    /** New objects only. What was ordered earlier counts if it enters service during the assignment. */
    private fun produced(w: WorldState, d: Duty): Boolean {
        val yards = w.shipyards.filter { w.canCommission(w.playerId, it) }
        return w.ships.any { serial(it.id) >= d.mark && w.fleetsById[it.fleetId]?.factionId == w.player.factionId && yards.any { y -> y.organizationId == w.fleet(it.fleetId).organizationId } } ||
            w.squadrons.any { serial(it.id) >= d.mark && it.factionId == w.player.factionId && yards.any { y -> y.systemId == it.systemId } }
    }

    fun inquiry(w: WorldState, org: EntityId, issuer: EntityId): Duty? {
        val base = w.organizationsById[org]?.systemId ?: return null
        val here = w.player.locationId
        val targets = w.systems.filter { it.controllerId == w.player.factionId && it.id != base && it.id != here }
        val place = (targets.drop((w.service.serial * 3 % targets.size.coerceAtLeast(1)).toInt()) + targets)
            .firstOrNull { (Rules.shortestPath(w, w.player.factionId, base, it.id)?.hours ?: Int.MAX_VALUE) <= 60 } ?: return null
        val cases = listOf("Verschwundene Zeugin", "Streit um ein Flüchtlingslager", "Sabotage am Verteilerknoten", "Ein Kind mit Begabung")
        val case = cases[(w.service.serial % cases.size).toInt()]
        return chain(w, org, issuer, DutyKind.INQUIRY, "$case · ${place.name}", if (w.service.serial % 2 == 0L) Skill.DIPLOMACY else Skill.INTELLIGENCE, place.id, listOf(
            DutyStep(StepKind.TRAVEL, "Im Tempel auf ${w.system(base).name} melden", base),
            DutyStep(StepKind.BRIEF, "Einweisung im Tempel", base, 8),
            DutyStep(StepKind.TRAVEL, "Reise nach ${place.name}", place.id),
            DutyStep(StepKind.DECIDE, "Vor Ort entscheiden, wie du vorgehst", place.id, 18),
            DutyStep(StepKind.RETURN, "Rückkehr nach ${w.system(base).name}", base)))
    }

    fun shift(w: WorldState, org: EntityId, issuer: EntityId): Duty {
        val here = w.organizationsById[org]?.systemId ?: w.player.locationId
        val soldier = org.value == "org.gar"
        val titles = if (soldier) listOf("Wache am Landefeld", "Waffenkammer inventarisieren", "Neue Rekruten einweisen", "Nachtübung im Regen")
            else listOf("Frachtklammern an Rampe neun prüfen", "Medizinische Lieferung umladen", "Sicherheitsrunde im Ringlager", "Sonderschicht für ein Hilfsschiff")
        val round = w.service.serial
        val errand = round % 3 == 0L
        val neighbor = if (!errand) null else w.routesBySystem[here].orEmpty().map { if (it.from == here) it.to else it.from }
            .filter { w.system(it).controllerId == w.player.factionId }.minByOrNull { id -> w.routesBySystem[here].orEmpty().first { it.from == id || it.to == id }.hours }
        val title = if (neighbor != null) (if (soldier) "Kurierdienst nach " else "Fracht begleiten nach ") + w.system(neighbor).name
            else titles[(round % titles.size).toInt()]
        val steps = if (neighbor == null) listOf(
            DutyStep(StepKind.TRAVEL, "Am Dienstort melden", here),
            DutyStep(StepKind.DECIDE, "Schicht einteilen und durchziehen", here, 10))
        else listOf(DutyStep(StepKind.TRAVEL, "Reise nach ${w.system(neighbor).name}", neighbor),
            DutyStep(StepKind.DECIDE, "Übergabe abwickeln", neighbor, 6), DutyStep(StepKind.RETURN, "Zurück zum Dienstort", here))
        return chain(w, org, issuer, DutyKind.SHIFT, title, if (soldier) Skill.DISCIPLINE else Skill.ADMINISTRATION, neighbor ?: here, steps)
    }

    fun deadline(w: WorldState, d: Duty): Long {
        val travel = when {
            d.fleet != null -> 3L * (Rules.shortestPath(w, w.player.factionId, w.fleet(d.fleet!!).systemId, d.system, true)?.hours ?: 72)
            else -> d.steps.zipWithNext().sumOf { (a, b) -> (Rules.shortestPath(w, w.player.factionId, a.system, b.system)?.hours ?: 0).toLong() } +
                (Rules.shortestPath(w, w.player.factionId, w.player.locationId, d.steps.first().system)?.hours ?: 0)
        }
        return w.hour + 96 + travel * 2 + d.steps.sumOf { it.hours } + if (d.fleet != null) 120 else 0
    }

    /** Runs the game order behind the current stage. Every check is the one of that order. */
    fun act(w: WorldState, d: Duty, id: EntityId, choice: DutyAction): OrderResult {
        val step = d.step ?: return OrderResult.Refused(Rejection.INVALID)
        val invalid = OrderResult.Refused(Rejection.INVALID)
        fun personal() = w.player.locationId == step.system && !w.travelling(w.playerId)
        fun running(next: Duty, base: WorldState = w) = OrderResult.Applied(base.copy(service = base.service.copy(active = next)))
        val deciding = choice in setOf(DutyAction.DIRECT, DutyAction.CAREFUL, DutyAction.TEACH)
        return when (step.kind) {
            StepKind.BRIEF, StepKind.SHIFT -> when {
                choice != DutyAction.STEP || d.ready != null -> invalid
                !personal() -> OrderResult.Refused(Rejection.NOT_PRESENT)
                else -> running(d.copy(ready = w.hour + step.hours, phase = DutyPhase.WORK))
            }
            StepKind.DECIDE -> when {
                !deciding || d.ready != null -> invalid
                !personal() -> OrderResult.Refused(Rejection.NOT_PRESENT)
                choice == DutyAction.TEACH && !DutyDesk.canLeadTeam(w, d) -> OrderResult.Refused(Rejection.QUALIFICATIONS)
                else -> running(d.copy(approach = choice.name, thorough = choice != DutyAction.DIRECT, phase = DutyPhase.WORK,
                    ready = w.hour + step.hours + DutyDesk.extraHours(choice)))
            }
            else -> {
                if (choice != DutyAction.STEP) return invalid
                val fleet = d.fleet
                val order: Order = when (step.kind) {
                    StepKind.TRAVEL -> SocietyOrder.Travel(id, w.playerId, step.system)
                    StepKind.EMBARK -> MilitaryOrder.EmbarkFormation(id, w.playerId, d.unit ?: return invalid, fleet ?: return invalid)
                    StepKind.DEPLOY -> MilitaryOrder.IssueMission(id, w.playerId, fleet ?: return invalid, when (d.kind) {
                        DutyKind.ESCORT -> MissionKind.ESCORT
                        else -> MissionKind.ATTACK
                    }, step.system)
                    StepKind.LAND -> MilitaryOrder.StartGroundOp(id, w.playerId, d.unit ?: return invalid, step.system)
                    StepKind.RETURN -> if (fleet != null) Order.Move(id, w.playerId, fleet, step.system) else SocietyOrder.Travel(id, w.playerId, step.system)
                    else -> return invalid
                }
                val result = Simulation.dispatch(w, order)
                if (result !is OrderResult.Applied) return result
                // The wrapping order keeps the command id. Booking it twice would mark it as already done.
                val world = result.world.copy(acceptedCommands = result.world.acceptedCommands - id)
                val mission = if (step.kind == StepKind.DEPLOY) world.missions.lastOrNull { it.fleetId == fleet }?.id ?: d.mission else d.mission
                // Some stages are complete the moment the order is given. Then the next one is already open.
                val active = checkNotNull(world.service.active)
                running(active.copy(phase = if (active.done == d.done) DutyPhase.WAIT else active.phase, mission = mission), world)
            }
        }
    }

    private fun battleReport(w: WorldState, d: Duty) = w.battleReports.lastOrNull {
        it.endHour >= d.startHour && it.systemId == d.system && (d.fleet in it.attackerFleetIds || d.fleet in it.defenderFleetIds)
    }

    private fun groundReport(w: WorldState, d: Duty) = w.groundReports.lastOrNull { it.startHour >= d.startHour && it.systemId == d.system &&
        it.attackerFactionId == w.player.factionId }

    /** Moves through all stages the world already fulfils. */
    fun progress(start: WorldState): WorldState {
        var w = start
        while (true) {
            val d = w.service.active ?: return w
            if (d.phase.terminal || d.phase == DutyPhase.OFFER) return w
            val step = d.step ?: return DutyDesk.finish(w, d, d.outcome ?: DutyPhase.SUCCESS)
            val fleet = d.fleet?.let { w.fleetsById[it] }
            val due = d.ready?.let { w.hour >= it } == true
            val stationed = fleet != null && fleet.voyage == null && fleet.systemId == step.system && !w.inBattle(fleet)
            fun advance(next: Duty) { w = w.copy(service = w.service.copy(active = next.copy(done = d.done + 1, ready = null, phase = DutyPhase.ASSIGNED,
                log = (next.log + "${stamp(w.hour)} · ${step.title}").takeLast(12)))) }
            when (step.kind) {
                StepKind.READY -> if (w.shipsByFleet[d.fleet].orEmpty().let { it.isNotEmpty() && it.all { ship -> ready(ship, w) } } &&
                    (d.unit == null || w.formationsById[d.unit]?.let(::fit) == true)) advance(d) else return w
                StepKind.PRODUCE -> if (produced(w, d)) advance(d) else return w
                StepKind.EMBARK -> if (w.formationsById[d.unit]?.embarkedFleetId == d.fleet) advance(d) else return w
                StepKind.DEPLOY -> {
                    // Arriving can mean a battle. It belongs to the next stage.
                    if (fleet == null || fleet.voyage != null || fleet.systemId != step.system && battleReport(w, d) == null) return w
                    advance(d)
                }
                StepKind.HOLD -> {
                    if (fleet != null && w.inBattle(fleet)) return w
                    val report = battleReport(w, d)
                    if (report != null) {
                        val own = w.player.factionId
                        val lost = d.fleet?.let { id -> w.shipsByFleet[id].isNullOrEmpty() } == true
                        val result = when {
                            lost || report.victorFactionId != null && report.victorFactionId != own -> DutyPhase.FAILURE
                            report.victorFactionId == own && report.destroyedShips.none { it.startsWith("RS") == (w.playerFaction.allegiance == Allegiance.REPUBLIC) } -> DutyPhase.SUCCESS
                            else -> DutyPhase.PARTIAL
                        }
                        advance(d.copy(outcome = result, log = d.log + report.summary))
                    } else if (d.kind == DutyKind.STRIKE) {
                        if (!stationed) return w
                        // Nobody was there any more. The orbit is free, but nobody was beaten either.
                        advance(d.copy(outcome = DutyPhase.PARTIAL, log = d.log + "Der Gegner hat den Orbit vor dem Eintreffen verlassen."))
                    } else {
                        if (!stationed) return w
                        if (d.ready == null) { w = w.copy(service = w.service.copy(active = d.copy(ready = w.hour + step.hours, phase = DutyPhase.WORK))); return w }
                        if (!due) return w
                        val condition = w.shipsByFleet[d.fleet].orEmpty().map { it.readiness }.average()
                        advance(d.copy(outcome = if (condition >= 65) DutyPhase.SUCCESS else DutyPhase.PARTIAL))
                    }
                }
                StepKind.LAND -> {
                    val report = groundReport(w, d) ?: return if (w.system(d.system).controllerId == w.player.factionId && w.activeGroundOpFor(d.unit ?: return w) == null) {
                        advance(d.copy(outcome = DutyPhase.PARTIAL, log = d.log + "Das Ziel war bereits unter eigener Kontrolle.")); progress(w)
                    } else w
                    advance(d.copy(log = d.log + report.summary, outcome = when {
                        report.victorFactionId != w.player.factionId -> DutyPhase.FAILURE
                        report.attackerLosses >= 2 -> DutyPhase.PARTIAL
                        else -> DutyPhase.SUCCESS
                    }))
                }
                StepKind.TRAVEL -> if (w.player.locationId == step.system && !w.travelling(w.playerId)) advance(d) else return w
                StepKind.BRIEF, StepKind.SHIFT -> if (due) advance(d) else return w
                StepKind.DECIDE -> {
                    if (!due) return w
                    advance(d.copy(outcome = DutyDesk.judge(w, d)))
                }
                StepKind.RETURN -> {
                    val back = if (d.fleet != null) fleet != null && fleet.voyage == null && fleet.systemId == step.system && !w.inBattle(fleet)
                        else w.player.locationId == step.system && !w.travelling(w.playerId)
                    if (!back) {
                        if (d.fleet != null && w.shipsByFleet[d.fleet].isNullOrEmpty()) return DutyDesk.finish(w, d, DutyPhase.FAILURE)
                        return w
                    }
                    advance(d)
                }
            }
        }
    }

    private fun stamp(hour: Long) = GalacticCalendar.date(hour).let { "${it.day}.${it.month}. ${it.hour} Uhr" }
}

/** Open points of the current assignment, for display. */
object DutyNeeds {
    fun of(world: WorldState, duty: Duty): List<String> = DutyChains.deficits(world, duty)
}

package ascendancy.simulation

import ascendancy.model.*

/** Begin and end of a ground battle that is led in person. The battle itself runs through [GroundBattle]. */
sealed interface GroundOrder : Order {
    data class Begin(override val id: EntityId, override val actor: EntityId, val operationId: EntityId) : GroundOrder

    /** Writes the finished session into the campaign exactly once and then moves campaign time on. */
    data class Conclude(override val id: EntityId, override val actor: EntityId, val operationId: EntityId) : GroundOrder
}

/** The one place where a ground battle on the map changes the campaign, whether the player led it or the officers did. */
internal object GroundSettlement {
    private fun GroundSquad.safe(session: GroundSession, outcome: GroundOutcome, local: Boolean): Boolean = when {
        destroyed -> false
        gone || reserve && attacker -> true
        attacker && session.goal == GroundGoal.EVACUATE -> false
        // Transports bring back who is still standing. Without an orbit they stay behind, unless the place is in own hands.
        attacker -> outcome.fieldToAttackers || session.lift > 0 || local
        else -> !outcome.fieldToAttackers
    }

    fun settle(world: WorldState, op: GroundOperation, session: GroundSession, led: Boolean, nextId: (String) -> EntityId): Pair<WorldState, GroundReport> {
        val outcome = checkNotNull(session.outcome)
        val system = world.system(op.systemId)
        val won = outcome.grade == GroundGrade.SUCCESS
        val conquered = won && op.goal.conquers && system.controllerId != op.attackerFactionId
        val groups = session.squads.groupBy { it.formationId }
        var lostA = 0; var lostD = 0; var hurtA = 0; var hurtD = 0; var damagedA = 0; var damagedD = 0; var missingA = 0; var missingD = 0
        val missingTroops = mutableListOf<MissingTroops>()
        val carrier = op.attackerFormationIds.firstNotNullOfOrNull { world.formationsById[it]?.embarkedFleetId }
            ?: if (op.goal != GroundGoal.EVACUATE) null else world.fleets.filter { it.factionId == op.attackerFactionId && it.systemId == op.systemId && it.voyage == null }
                .maxWithOrNull(compareBy({ world.fleetTroopCapacity(it.id) }, { it.id.value }))?.id

        val formations = world.groundFormations.map { f ->
            val squads = groups[f.id] ?: return@map f
            val attacker = f.id in op.attackerFormationIds
            val local = attacker && f.embarkedFleetId == null && op.goal != GroundGoal.EVACUATE
            val field = attacker == outcome.fieldToAttackers
            val kept = squads.filter { it.safe(session, outcome, local) }
            val units = mutableMapOf<EntityId, Int>(); val damaged = mutableMapOf<EntityId, Int>()
            var wounded = 0; var missing = 0
            for ((type, list) in squads.groupBy { it.type }.toSortedMap(compareBy { it.value })) {
                val spec = GroundUnitCatalog.specs.getValue(type); val profile = SquadCatalog.of(type)
                val safe = list.filter { it in kept }
                val strength = safe.sumOf { it.percent }
                // Weakened companies are put together, damaged vehicles come back one by one.
                val left = if (safe.isEmpty()) 0 else if (profile.vehicle) safe.size else ((strength + 35) / 100).coerceIn(1, safe.size)
                if (left > 0) units[type] = left
                if (profile.vehicle) safe.count { it.percent < 55 }.takeIf { it > 0 }?.let { damaged[type] = it }
                if (spec.allegiance != Allegiance.SEPARATIST) {
                    val start = list.sumOf { GroundBattleStart.percent(it, f) }
                    val fallen = spec.manpower * (start - strength).coerceAtLeast(0) / 100
                    val caught = list.filter { !it.destroyed && it !in safe }.sumOf { it.percent } * spec.manpower / 100
                    wounded += (fallen - caught).coerceAtLeast(0) * (if (field || session.lift > 0 && attacker) 55 else 30) / 100
                    val away = caught + if (field || session.lift > 0 && attacker) 0 else (fallen - caught).coerceAtLeast(0) / 5
                    missing += away
                    if (away > 0) missingTroops += MissingTroops(f.id, type, away)
                }
                val gone = list.size - left
                if (attacker) lostA += gone else lostD += gone
            }
            if (attacker) { hurtA += wounded; damagedA += damaged.values.sum(); missingA += missing } else { hurtD += wounded; damagedD += damaged.values.sum(); missingD += missing }
            val share = 100 * squads.sumOf { it.percent } / squads.sumOf { GroundBattleStart.percent(it, f) }.coerceAtLeast(1)
            val mood = if (kept.isEmpty()) 30 else kept.sumOf { it.morale } / kept.size / 10
            val stock = if (kept.isEmpty()) 5 else kept.sumOf { 100 * it.rounds / it.roundsMax.coerceAtLeast(1) } / kept.size
            val victory = attacker == won
            val support = !attacker && won && op.goal == GroundGoal.SUPPORT
            f.copy(
                units = units, damaged = damaged, wounded = f.wounded + wounded,
                morale = (minOf(f.morale, mood) + if (victory) 5 else -5).coerceIn(10, 100),
                readiness = (f.readiness - 6 - (100 - share).coerceAtLeast(0) / 4 - (if (support) 15 else 0) - if (!field && !attacker) 20 else 0).coerceIn(minOf(f.readiness, 20), 100),
                supply = (minOf(f.supply, stock) - if (support) 25 else 0).coerceIn(minOf(f.supply, 5), 100),
                experience = (f.experience + if (victory) 6 else 3).coerceAtMost(100),
                systemId = op.systemId,
                embarkedFleetId = when {
                    !attacker -> f.embarkedFleetId
                    conquered -> null
                    op.goal == GroundGoal.EVACUATE -> carrier
                    // The fleet that brought them is gone. They hold out somewhere on the ground.
                    session.lift == 0 -> null
                    // Staff and wounded of a regiment that has lost everything go back aboard. Until 1.0 they stayed on the enemy world and could never be filled up again.
                    else -> f.embarkedFleetId
                },
            )
        }
        val attackers = world.factions.first { it.id == op.attackerFactionId }.name
        val summary = when {
            conquered -> "${op.goal.label} auf ${system.name}: Die militärische Kontrolle liegt jetzt bei: $attackers" + if (system.ownerId != op.attackerFactionId) " (Eigentümer bleibt ${world.factions.first { it.id == system.ownerId }.name})" else ""
            else -> "${op.goal.label} auf ${system.name}: ${outcome.grade.label}. ${outcome.cause}"
        }
        val report = GroundReport(
            id = nextId("ground-report"), operationId = op.id, systemId = op.systemId, startHour = op.startHour, endHour = world.hour,
            attackerFactionId = op.attackerFactionId, defenderFactionId = op.defenderFactionId, victorFactionId = if (won) op.attackerFactionId else if (outcome.grade == GroundGrade.FAILED) op.defenderFactionId else null,
            attackerLosses = lostA, attackerWounded = hurtA, defenderLosses = lostD, occupationChanged = conquered, summary = summary,
            roundLog = op.roundLog + session.log + if (led) "Persönlich geführt · ${session.tick / GroundSession.TICKS_PER_SECOND} s Gefecht · ${GroundBattle.hours(session)} h Einsatzzeit · ${session.commands} Befehle" else "Geführt von den Offizieren vor Ort",
            goal = op.goal, grade = outcome.grade, led = led, cause = outcome.cause, formations = op.formations, defenderWounded = hurtD,
            attackerDamaged = damagedA, defenderDamaged = damagedD, attackerMissing = missingA, defenderMissing = missingD, missing = missingTroops, durationHours = if (led) GroundBattle.hours(session) else (world.hour - op.startHour).toInt(),
            record = GroundRecord(session.tick / GroundSession.TICKS_PER_SECOND, session.commands, session.playerAttacks, session.biome, session.squads.map {
                SquadRecord(it.id, it.formationId, it.type, it.attacker, GroundBattleStart.percent(it, world.formationsById.getValue(it.formationId)), if (it.safe(session, outcome, it.attacker && world.formationsById.getValue(it.formationId).embarkedFleetId == null && op.goal != GroundGoal.EVACUATE)) it.percent else 0, it.dealt, it.gone)
            }),
        )
        val next = world.copy(
            ground = null,
            systems = if (!conquered) world.systems else world.systems.map { if (it.id != op.systemId) it else it.copy(controllerId = op.attackerFactionId, orbitalControllerId = op.attackerFactionId, occupied = it.ownerId != op.attackerFactionId) },
            groundFormations = formations,
            groundOperations = world.groundOperations.filterNot { it.id == op.id },
            // The exact record of old battles is dropped, their result stays.
            groundReports = (world.groundReports + report).takeLast(64).let { list -> val edge = list.size - RECORDS; list.mapIndexed { i, r -> if (i < edge && r.record != null) r.copy(record = null) else r } },
        )
        return Recovery.struck(next, op.systemId, conquered, lostA + lostD) to report
    }

    private const val RECORDS = 12
}

/** Strength with which a squad entered the battle. Damaged elements start at half. */
internal object GroundBattleStart {
    fun percent(squad: GroundSquad, formation: GroundFormation): Int {
        val number = squad.id.substringAfterLast('/').toInt()
        return if (number < (formation.damaged[squad.type] ?: 0)) 50 else 100
    }
}

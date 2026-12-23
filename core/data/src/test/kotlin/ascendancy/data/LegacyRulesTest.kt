package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Builds a battle exactly as 0.3.4.1 did. Used to prove that a battle already running ends under the rules it began with. */
internal object LegacyBattle {
    /** The figures of the classes at that time. 1.1.0 changed them for new battles; the units of a battle that is running carry their own. */
    private val old = mapOf("hull.venator" to (86 to 90), "hull.arquitens" to (40 to 40), "hull.cr90" to (23 to 25))
    fun begin(world: WorldState, battle: SpaceBattle, actor: EntityId): TacticalSession {
        val playerAttacks = battle.attackerFactionId == world.player.factionId
        val units = buildList {
            for ((attacker, fleetIds) in listOf(true to battle.attackerFleetIds, false to battle.defenderFleetIds)) {
                val ships = world.ships.filter { it.fleetId in fleetIds }.sortedWith(compareByDescending<Ship> { old[it.hullId.value]?.first ?: it.profile.strength }.thenBy { it.id.value })
                ships.forEachIndexed { index, ship ->
                    val fleet = world.fleet(ship.fleetId)
                    val tactics = TacticalCatalog.ship(ship.hullId)
                    val profile = old[ship.hullId.value]?.let { (strength, shields) -> ship.profile.copy(strength = strength, shields = shields) } ?: ship.profile
                    val hullMax = 400 + profile.strength * 22
                    val shieldsMax = profile.shields * 12
                    val row = (index + 1) / 2 * if (index % 2 == 0) 1 else -1
                    val x = if (attacker) 2_200 - (index / 5) * 900 else 13_800 + (index / 5) * 900
                    val y = (9_000 / 2 + (row % 5) * 1_450).coerceIn(700, 8_300)
                    add(TacticalUnit(ship.id, fleet.id, ship.hullId, ship.name, attacker, attacker == playerAttacks && world.canCommand(actor, fleet), x = x, y = y,
                        hull = (hullMax * ship.condition / 100).coerceAtLeast(1), hullMax = hullMax, shields = shieldsMax * ship.systems.shields / 100, shieldsMax = shieldsMax,
                        damage = (profile.strength * ship.systems.weapons / 200).coerceAtLeast(2), range = tactics.range, speed = tactics.speed,
                        reload = tactics.reload, canJump = ship.canJump, headingX = if (attacker) 1 else -1))
                    if (ship.canOperateHangar) world.squadronsOn(ship.id).filter { it.strength > 0 && it.spec.troopCapacity == 0 }.forEachIndexed { wing, group ->
                        add(TacticalUnit(group.id, fleet.id, group.craftId, group.name, attacker, attacker == playerAttacks && world.canCommand(actor, fleet), carrierId = ship.id,
                            x = x + if (attacker) 500 else -500, y = (y + 380 * (wing + 1)).coerceAtMost(8_800),
                            hull = group.strength * 30, hullMax = group.maxStrength * 30, shields = 0, shieldsMax = 0, damage = (group.spec.attack * group.readiness / 300).coerceAtLeast(1),
                            range = TacticalCatalog.squadron.range, speed = TacticalCatalog.squadron.speed, reload = TacticalCatalog.squadron.reload, canJump = true, headingX = if (attacker) 1 else -1))
                    }
                }
            }
        }
        return TacticalSession(battle.id, battle.systemId, playerAttacks, 4_711, units = units, log = listOf("Feindkontakt"))
    }

    fun world(): WorldState {
        var n = 0
        fun id() = EntityId("cmd.legacy-${++n}")
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander()).withoutCommands()
        fun run(order: Order) { w = (Simulation.dispatch(w, order) as OrderResult.Applied).world }
        val fleet = EntityId("fleet.first")
        run(SocietyOrder.Board(id(), w.playerId, fleet))
        run(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara")))
        val fresh = w.ships.associate { it.id to it.condition }
        val legs = w.fleet(fleet).voyage!!.legs.size - 1
        while (w.battles.isEmpty()) w = Simulation.advance(w, 100).world
        // Arrival as it was before 0.3.6, when every jump cost the drives and the hull a point and shields did not charge.
        return w.copy(ships = w.ships.map { ship -> val old = fresh.getValue(ship.id); val worn = old - if (ship.fleetId == fleet) legs else 0
            ship.copy(condition = worn, systems = ShipSystems.initial(ship.hullId, old).copy(engines = worn, hyperdrive = worn, crew = ship.systems.crew)) })
    }

    /** Everything a 0.3.4.1 battle consisted of. */
    fun trace(s: TacticalSession) = s.units.joinToString("|") { "${it.id.value}:${it.x},${it.y},${it.hull},${it.shields},${it.cooldown},${it.order},${it.escaped}" } + "#${s.tick}#${s.shots.size}"
}

class LegacyRulesTest {
    private fun hash(text: String) = text.fold(1_125_899_906_842_597L) { h, c -> h * 31 + c.code }

    @Test fun aRunningBattleEndsUnderTheRulesItBeganWith() {
        val w = LegacyBattle.world()
        var s = TacticalEngine.delegate(LegacyBattle.begin(w, w.battles.single(), w.playerId))
        val values = mutableListOf<Long>()
        repeat(4) { s = TacticalEngine.advance(s, 130); values += hash(LegacyBattle.trace(s)) }
        while (!s.finished) s = TacticalEngine.advance(s, 50)
        values += hash(LegacyBattle.trace(s))
        println("ALTREGEL $values")
        assertEquals(GOLDEN, values)
    }

    private companion object {
        /** Measured with the engine of commit f605b490 (0.3.4.1), not with this one. */
        val GOLDEN = listOf(6888367947334562889L, 739140264417352336L, 96758323378172188L, -3415431294065164096L, -4762174232471903318L)
    }
}

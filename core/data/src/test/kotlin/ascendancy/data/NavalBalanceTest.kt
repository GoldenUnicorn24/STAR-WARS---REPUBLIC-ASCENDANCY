package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Builds battles of any size out of real ships and runs them through the rules of the game. Nothing in here decides a result. */
internal object Skirmish {
    private val republic = EntityId("fleet.first")
    private val system = EntityId("system.umbara")

    data class Side(val hulls: List<String>, val crafts: List<String> = emptyList())

    fun world(own: Side, foe: Side, seed: Long): Pair<WorldState, SpaceBattle> {
        val base = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val enemy = base.fleets.first { it.factionId.value == "faction.cis" }.id
        fun ships(side: Side, fleet: EntityId, tag: String) = side.hulls.mapIndexed { i, hull ->
            val id = EntityId("hull.$hull")
            val crew = NavalCatalog.profiles.getValue(id).crew
            Ship(EntityId("ship.$tag-$i"), "${if (tag == "r") "RS" else "CS"} ${NavalCatalog.profiles.getValue(id).hull.name} ${i + 1}", id, fleet, null, 100, 0, systems = ShipSystems.initial(id, 100).copy(crew = crew, supply = 100))
        }
        val a = ships(own, republic, "r")
        val b = ships(foe, enemy, "c")
        fun wings(side: Side, ships: List<Ship>, tag: String, faction: EntityId) = side.crafts.mapIndexed { i, craft ->
            val spec = SquadronCatalog.specs.getValue(EntityId("craft.$craft"))
            val carriers = ships.filter { it.profile.hangar > 0 }
            base.squadrons.first().copy(id = EntityId("squadron.$tag-$i"), name = "Staffel $tag$i", craftId = spec.id, factionId = faction, systemId = system,
                carrierShipId = carriers[i % carriers.size].id, strength = spec.maxStrength, maxStrength = spec.maxStrength, readiness = 100)
        }
        val battle = SpaceBattle(EntityId("battle.test-$seed"), system, 0, 4, BattlePhase.entries.first(), EntityId("faction.republic"), EntityId("faction.cis"), setOf(republic), setOf(enemy),
            initialAttackerShips = a.size, initialDefenderShips = b.size)
        val world = base.copy(seed = seed, ships = a + b, squadrons = wings(own, a, "r", EntityId("faction.republic")) + wings(foe, b, "c", EntityId("faction.cis")),
            fleets = base.fleets.map { if (it.id == republic || it.id == enemy) it.copy(systemId = system, voyage = null) else it },
            people = base.people.map { if (it.id == base.playerId) it.copy(aboard = republic, locationId = system) else it }, battles = listOf(battle))
        return world to battle
    }

    fun session(own: Side, foe: Side, seed: Long): Pair<WorldState, TacticalSession> {
        val (world, battle) = world(own, foe, seed)
        val begun = Simulation.dispatch(world, TacticalOrder.Begin(EntityId("cmd.begin-$seed"), world.playerId, battle.id))
        return (begun as OrderResult.Applied).world.let { it to it.tactical!! }
    }

    data class Result(val ticks: Int, val firstHeavy: Int, val firstHit: Int, val ownLeft: Int, val foeLeft: Int, val ownLost: Int, val foeLost: Int, val hits: Int, val bolts: Int,
        val ownHull: Int, val foeHull: Int, val end: TacticalSession) {
        val won get() = ownLeft > 0 && foeLeft == 0
        val lost get() = foeLeft > 0 && ownLeft == 0
    }

    fun fight(own: Side, foe: Side, seed: Long, lead: (WorldState, TacticalSession) -> TacticalSession = { _, s -> TacticalEngine.delegate(s) }): Result {
        val (world, start) = session(own, foe, seed)
        var s = start
        var heavy = -1
        var hit = -1
        while (!s.finished) {
            s = TacticalEngine.advance(lead(world, s), 5)
            if (heavy < 0 && s.tallies.any { it.bolts > 0 && it.type == WeaponType.HEAVY_TURBOLASER }) heavy = s.tick
            if (hit < 0 && s.tallies.any { it.hits > 0 }) hit = s.tick
        }
        fun ships(attacker: Boolean) = s.units.filter { it.attacker == attacker && !it.squadron }
        return Result(s.tick, heavy, hit, ships(true).count { it.active }, ships(false).count { it.active }, ships(true).count { it.destroyed }, ships(false).count { it.destroyed },
            s.tallies.sumOf { it.hits }, s.tallies.sumOf { it.bolts }, ships(true).sumOf { it.hullPct } / ships(true).size, ships(false).sumOf { it.hullPct } / ships(false).size, s)
    }

    /** What an attentive player does every three seconds: guns on one ship in reach, torn ships out of the line, the rest to the officers' free fire. */
    fun focused(world: WorldState, s: TacticalSession): TacticalSession {
        if (s.tick % 30 != 0) return s
        var state = s
        fun order(units: Collection<TacticalUnit>, kind: TacticalOrderKind, target: EntityId? = null) {
            if (units.isEmpty()) return
            (TacticalEngine.command(world, state, TacticalCommand(world.playerId, units.map { it.id }.toSet(), kind, target = target)) as? Quote.Available)?.let { state = it.value }
        }
        val own = s.units.filter { it.commanded && it.active && !it.squadron && it.order != TacticalOrderKind.RETREAT }
        val torn = own.filter { it.hullPct < 35 && it.canJump && it.engineLoss < 70 }
        order(torn, TacticalOrderKind.RETREAT)
        val line = own - torn.toSet()
        fun gap(a: TacticalUnit, b: TacticalUnit) = StrictMath.hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toInt()
        fun inReach(prey: TacticalUnit) = line.filter { gap(it, prey) <= it.range * 95 / 100 }
        val prey = s.units.filter { it.attacker != s.playerAttacks && it.active && !it.squadron }
            .minWithOrNull(compareBy<TacticalUnit> { (it.hull + it.shields) / (1 + inReach(it).size) }.thenBy { it.id.value })
        // Escorts keep to their work. Pulled out of the screen they are the first to go.
        val guns = prey?.let(::inReach).orEmpty().filter { WeaponCatalog.of(it.classId).role != CombatRole.ESCORT || line.size < 4 }
        order(line - guns.toSet(), TacticalOrderKind.FREE)
        if (prey != null) order(guns, TacticalOrderKind.ATTACK, prey.id)
        return state
    }
}

class NavalBalanceTest {
    private val scenarios = listOf(
        Triple("Venator gegen Providence", Skirmish.Side(listOf("venator"), listOf("v-19", "v-19", "arc-170", "arc-170")), Skirmish.Side(listOf("providence"), listOf("vulture", "vulture", "vulture", "hyena", "hyena"))),
        Triple("Geleitschutz gegen Jäger", Skirmish.Side(listOf("arquitens", "arquitens", "cr90")), Skirmish.Side(listOf("munificent", "lucrehulk"), List(4) { "vulture" } + List(2) { "hyena" })),
        Triple("Träger mit Geleit gegen Verband", Skirmish.Side(listOf("venator", "arquitens", "arquitens", "acclamator", "pelta"), listOf("v-19", "v-19", "arc-170", "v-19")), Skirmish.Side(listOf("providence", "munificent", "munificent", "recusant"), listOf("vulture", "vulture", "hyena"))),
        Triple("Kleine Flotte in Unterzahl", Skirmish.Side(listOf("consular", "cr90", "pelta")), Skirmish.Side(listOf("munificent", "recusant"))),
        Triple("Ausgeglichene Linie", Skirmish.Side(listOf("venator", "venator", "arquitens", "arquitens", "acclamator"), List(4) { "v-19" }), Skirmish.Side(listOf("providence", "recusant", "recusant", "munificent"), List(4) { "vulture" })),
    )

    @Test fun measuredScenarios() {
        val extra = listOf("venator" to "providence", "venator" to "recusant", "acclamator" to "munificent", "venator" to "lucrehulk").map { Triple("${it.first} – ${it.second} ohne Staffeln", Skirmish.Side(listOf(it.first)), Skirmish.Side(listOf(it.second))) }
        for ((name, own, foe) in scenarios + extra) {
            val (w, b) = Skirmish.world(own, foe, 1)
            println("KRAFT | $name | ${CombatEngine.fleetPower(w, b.attackerFleetIds)} gegen ${CombatEngine.fleetPower(w, b.defenderFleetIds)}")
        for ((mode, lead) in listOf<Pair<String, (WorldState, TacticalSession) -> TacticalSession>>(
            "Offiziere" to { _, s -> TacticalEngine.delegate(s) }, "gebündelt" to { w, s -> Skirmish.focused(w, s) })) {
            val runs = (1L..5L).map { Skirmish.fight(own, foe, it * 7_919, lead) }
            val seconds = runs.map { it.ticks / 10 }
            println("BALANCE | $name | $mode | ${runs.count { it.won }}/${runs.count { it.lost }}/${runs.count { !it.won && !it.lost }} | ${seconds.min()}–${seconds.max()} s | " +
                "${runs.filter { it.firstHeavy >= 0 }.map { it.firstHeavy / 10.0 }.let { if (it.isEmpty()) "–" else "${it.min()}–${it.max()}" }} | ${runs.sumOf { it.hits } * 100 / runs.sumOf { it.bolts }.coerceAtLeast(1)} % | " +
                "${runs.sumOf { it.ownLost }} / ${runs.sumOf { it.foeLost }} | ${runs.map { it.ownHull }.average().toInt()} / ${runs.map { it.foeHull }.average().toInt()}")
        } }
    }
}

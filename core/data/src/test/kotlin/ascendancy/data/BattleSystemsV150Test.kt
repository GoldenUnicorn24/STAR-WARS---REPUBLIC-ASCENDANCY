package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Rules 4: systems that fail and mean something, sight, power, shields that recover, and a record that agrees with the end. */
class BattleSystemsV150Test {
    private val world = CouncilDesk.convene(OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
    private fun h(name: String) = EntityId("hull.$name")
    private fun lab(blue: Map<String, Int>, red: Map<String, Int>, seed: Long) = DrillDesk.laboratory(world, blue.mapKeys { h(it.key) }, red.mapKeys { h(it.key) }, seed)!!
    private fun play(s: TacticalSession) = TacticalEngine.advance(TacticalEngine.delegate(s), TacticalSession.MAX_TICKS)
    private fun List<Int>.median() = sorted()[size / 2]

    @Test fun sixtySeedsPerKind() { val kinds = listOf("Spiegel" to (mapOf("arquitens" to 3) to mapOf("arquitens" to 3)), "Kreuzer" to (mapOf("arquitens" to 4) to mapOf("munificent" to 3)), "Träger" to (mapOf("venator" to 1, "arquitens" to 1) to mapOf("providence" to 1, "munificent" to 1)), "Schwer" to (mapOf("venator" to 2, "arquitens" to 4) to mapOf("lucrehulk" to 1, "munificent" to 4)))
        for ((name, sides) in kinds) { val ends = (1L..60L).map { play(DrillDesk.session(lab(sides.first, sides.second, it * 7_919))) }
            // The same ships and seeds under the rules of 1.3, for comparison.
            val old = (1L..60L).map { play(DrillDesk.session(lab(sides.first, sides.second, it * 7_919)).let { s -> s.copy(rules = TacticalSession.HANGARS, units = s.units.map { u -> u.copy(sight = 0, seen = true) }) }) }
            // What is left has to get home. The same formula as in the settlement of a battle.
            fun stranded(l: List<TacticalSession>) = l.flatMap { x -> x.units.filter { it.warship && it.active } }.let { left -> left.count { u -> u.hullPct < JumpThresholds.MIN_HULL || 100 - (100 - u.hullPct) / 3 - u.engineLoss * 2 / 3 < JumpThresholds.MIN_ENGINES } * 100 / left.size.coerceAtLeast(1) }
            fun line(l: List<TacticalSession>) = "Blau gewinnt ${l.count(DrillDesk::won) * 100 / l.size} %, Dauer ${l.map { it.tick / 10 }.median()} s (längste ${l.maxOf { it.tick / 10 }}), offen ${l.count { it.tick >= TacticalSession.MAX_TICKS }}, nicht sprungfähig ${stranded(l)} % der Überlebenden"
            println("MESSWERT | GEFECHTE | $name | 60 Startwerte | 1.5: ${line(ends)} | 1.3: ${line(old)} | Ausfälle ${ends.sumOf { s -> s.marks.count { it.kind == MarkKind.SYSTEM_OUT } }}")
            assertTrue(name, ends.all { it.finished }); assertTrue("$name hängt", ends.count { it.tick >= TacticalSession.MAX_TICKS } <= 6)
            for (s in ends) { val last = s.curve.last(); assertEquals(s.tick, last.tick); assertEquals(DrillDesk.hull(s, s.playerAttacks), last.attackerHull); assertEquals(DrillDesk.hull(s, !s.playerAttacks), last.defenderHull); assertTrue(s.marks.size <= TacticalSession.MARKS); for (u in s.units) assertTrue(u.shields in 0..u.shieldsMax && u.hull in 0..u.hullMax) }
            if (name == "Spiegel") assertTrue("gleiche Seiten, ungleiche Chancen", ends.count(DrillDesk::won) in 15..45) } }

    /** The laboratory compares ships, not commanders. Equal fleets win equally often. */
    @Test fun equalFleetsWinEquallyOften() { val won = (1L..400L).count { DrillDesk.won(play(DrillDesk.session(lab(mapOf("arquitens" to 3), mapOf("arquitens" to 3), it * 104_729)))) }
        println("MESSWERT | GEFECHTE | Gleiche Verbände | 400 Startwerte | Blau gewinnt $won"); assertTrue("$won von 400", won in 160..240) }

    @Test fun tenStepsAreTenSingleStepsAndASaveChangesNothing() { val s = TacticalEngine.delegate(DrillDesk.session(lab(mapOf("venator" to 1), mapOf("munificent" to 2), 5))); var one = s; repeat(300) { one = TacticalEngine.advance(one, 1) }
        assertEquals(TacticalEngine.advance(s, 300), one); val again = kotlinx.serialization.json.Json { encodeDefaults = true }.let { it.decodeFromString(TacticalSession.serializer(), it.encodeToString(TacticalSession.serializer(), one)) }; assertEquals(TacticalEngine.advance(one, 400), TacticalEngine.advance(again, 400)) }

    /** Fire on one part hurts this part more than any other, and the hull less than fire on the hull. */
    @Test fun aimedFireBreaksWhatItIsAimedAt() { for (part in listOf(AimPoint.SHIELDS, AimPoint.SENSORS, AimPoint.HANGAR, AimPoint.ENGINES)) { val w = lab(mapOf("arquitens" to 6), mapOf("providence" to 1), 11); var s = DrillDesk.session(w); val target = s.units.first { it.warship && !it.attacker }; val mine = s.units.filter { it.commanded && it.warship }.map { it.id }.toSet()
        s = (TacticalEngine.command(w, s, TacticalCommand(w.playerId, mine, TacticalOrderKind.ATTACK, target = target.id, aim = part)) as Quote.Available).value; val start = s.unitsById.getValue(target.id).loss(part)
        var t = s; while (!t.finished && t.unitsById.getValue(target.id).let { it.active && it.loss(part) < 60 }) t = TacticalEngine.advance(t, 20)
        val hit = t.unitsById.getValue(target.id); val others = listOf(AimPoint.SHIELDS, AimPoint.SENSORS, AimPoint.HANGAR, AimPoint.ENGINES) - part
        assertTrue("$part: ${hit.loss(part)} von $start, andere ${others.map(hit::loss)}", hit.loss(part) >= 40 && others.all { hit.loss(it) <= hit.loss(part) }) } }

    @Test fun aBrokenHangarStartsNothingAndBrokenSensorsSeeLess() { val w = lab(mapOf("venator" to 1), mapOf("munificent" to 1), 3); val s = DrillDesk.session(w); val ship = s.units.first { it.warship && it.commanded }
        fun started(x: TacticalSession) = TacticalEngine.advance(TacticalEngine.delegate(x), 900).units.count { it.squadron && it.attacker == ship.attacker && it.sorties > 0 }
        assertTrue(started(s) > 0); assertEquals(0, started(s.copy(units = s.units.map { if (it.id == ship.id) it.copy(hangarLoss = 80) else it }))); assertTrue(ship.copy(sensorLoss = 100).view < ship.view / 2) }

    @Test fun nobodyHitsWhatNobodySees() { var s = TacticalEngine.delegate(DrillDesk.session(lab(mapOf("arquitens" to 2), mapOf("munificent" to 2), 9))); assertTrue(s.units.none { it.seen }); var first = 0
        while (first == 0 && !s.finished) { s = TacticalEngine.advance(s, 1); if (s.units.any { !it.attacker && it.shields < it.shieldsMax }) first = s.tick; if (first == 0) continue; assertTrue(s.units.any { !it.attacker && it.seen }) }; assertTrue(first > 50) }

    @Test fun shieldsRecoverInQuietAndPowerDecidesHowFast() { val s = DrillDesk.session(lab(mapOf("arquitens" to 1), mapOf("munificent" to 1), 2)); val id = s.units.first { it.warship && it.commanded }.id
        fun after(energy: Energy, loss: Int = 0) = TacticalEngine.advance(s.copy(tick = 200, units = s.units.map { if (it.id == id) it.copy(shields = it.shieldsMax / 5, energy = energy, shieldLoss = loss, order = TacticalOrderKind.HOLD) else it.copy(x = it.x, order = TacticalOrderKind.HOLD) }), 100).unitsById.getValue(id).shieldPct
        val (plain, strong) = after(Energy.BALANCED) to after(Energy.SHIELDS); assertTrue("$plain $strong", strong > plain && plain > 20); assertTrue(after(Energy.SHIELDS, 100) <= 20) }

    /** The staff and the map use one engine: led without orders, a battle ends like the one the officers lead. */
    @Test fun theStaffLeadsTheSameBattle() { val base = GroundWorldsOrBattle.space(world) ?: return; val battle = base.battles.first { TacticalEngine.obstacle(base, base.playerId, it) == null }
        val auto = (Simulation.dispatch(base, TacticalOrder.Resolve(EntityId("cmd.auto"), base.playerId, battle.id)) as OrderResult.Applied).world; SaveCodec.validate(auto)
        val live = (Simulation.dispatch(base, TacticalOrder.Begin(EntityId("cmd.live"), base.playerId, battle.id)) as OrderResult.Applied).world.let { it.copy(tactical = play(it.tactical!!)) }; val done = (Simulation.dispatch(live, TacticalOrder.Conclude(EntityId("cmd.done"), base.playerId, battle.id)) as OrderResult.Applied).world
        val a = auto.battleReports.last { it.record != null }; val b = done.battleReports.last { it.record != null }; assertEquals(b.record!!.units, a.record!!.units); assertFalse(a.led); assertTrue(b.led); assertEquals(done.ships.map { it.id to it.condition }, auto.ships.map { it.id to it.condition })
        assertEquals("kein Schiff doppelt", auto.ships.size, auto.ships.map { it.id }.distinct().size); assertTrue(a.record!!.curve.size in 2..40) }
}

/** The opening campaign with a hostile fleet above the player's own. */
internal object GroundWorldsOrBattle {
    fun space(w: WorldState): WorldState? { val mine = StaffDesk.fleets(w).first(); val foe = w.fleets.filter { MilitaryRules.isHostileFaction(w, w.player.factionId, it.factionId) && w.warships(it.id).isNotEmpty() }.minBy { w.warships(it.id).size }
        val near = w.copy(fleets = w.fleets.map { if (it.id == foe.id) it.copy(systemId = mine.systemId, voyage = null) else it }, squadrons = w.squadrons.map { s -> if (w.ships.any { x -> x.id == s.carrierShipId && x.fleetId == foe.id }) s.copy(systemId = mine.systemId) else s }, people = w.people.map { if (it.id == w.playerId) it.copy(aboard = mine.id, locationId = mine.systemId) else it })
        var x = near; repeat(6) { if (x.battles.none { b -> TacticalEngine.obstacle(x, x.playerId, b) == null }) x = Simulation.advance(x, 1, false).world }; return x.takeIf { it.battles.any { b -> TacticalEngine.obstacle(x, x.playerId, b) == null } } }
}

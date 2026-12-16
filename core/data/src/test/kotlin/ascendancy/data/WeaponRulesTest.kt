package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

/** Rules of batteries, projectiles and squadrons, checked on running battles rather than on single functions. */
class WeaponRulesTest {
    private val mixed = Skirmish.Side(listOf("venator", "arquitens", "acclamator", "pelta", "consular", "cr90"), listOf("v-19", "arc-170", "v-wing"))
    private val hostile = Skirmish.Side(listOf("providence", "munificent", "recusant", "lucrehulk"), listOf("vulture", "vulture", "hyena", "hyena"))
    private fun distance(a: TacticalUnit, x: Int, y: Int) = StrictMath.hypot((a.x - x).toDouble(), (a.y - y).toDouble()).toInt()
    private fun TacticalSession.auto() = TacticalEngine.delegate(this)
    private fun battery(unit: TacticalUnit, id: String) = WeaponCatalog.of(unit.classId).byId.getValue(id)
    private fun WorldState.order(s: TacticalSession, units: Collection<TacticalUnit>, kind: TacticalOrderKind?, target: EntityId? = null, x: Int = 0, y: Int = 0,
        formation: Formation = Formation.LINE, stance: Stance? = null, aim: AimPoint? = null) =
        TacticalEngine.command(this, s, TacticalCommand(playerId, units.map { it.id }.toSet(), kind, x, y, target, formation, stance, aim))
    private fun ok(quote: Quote<TacticalSession>) = (quote as Quote.Available).value

    @Test fun everyClassHasAValidProfileOfItsOwn() {
        assertEquals(NavalCatalog.profiles.keys, WeaponCatalog.ships.keys)
        assertEquals(SquadronCatalog.specs.keys, WeaponCatalog.crafts.keys)
        for (profile in WeaponCatalog.ships.values + WeaponCatalog.crafts.values) {
            assertTrue(profile.classId.value, profile.hardpoints.isNotEmpty() && profile.hardpoints.distinctBy { it.id }.size == profile.hardpoints.size)
            assertTrue("${profile.classId.value} aspect=${profile.aspect}", profile.aspect in 0.15f..1.6f)
            for (hp in profile.hardpoints) {
                assertTrue("${profile.classId.value}/${hp.id}",
                    hp.damage > 0 && hp.barrels in 1..8 && hp.cooldown > 0 && hp.represents > 0 &&
                        hp.range in 500..9_500 && hp.arcEndDeg > hp.arcStartDeg && hp.arcSpanDeg in 30..360 && hp.ammo >= 0)
                assertTrue("${profile.classId.value}/${hp.id} pos", hp.normalizedX in 0f..1f && hp.normalizedY in 0f..1f)
                assertEquals("only guided weapons run dry", hp.weaponType.guided, hp.ammo > 0)
            }
        }
        // Port and starboard are mirrored, so no ship has a better side.
        for (profile in WeaponCatalog.ships.values) for (bearing in 0..180 step 15) assertEquals(profile.output(bearing).toDouble(), profile.output(-bearing).toDouble(), profile.output(bearing) * .1 + 8)
        // Staff and tactical battle share the strength of the class.
        for (profile in WeaponCatalog.ships.values) {
            val expected = NavalCatalog.profiles.getValue(profile.classId).strength * WeaponCatalog.OUTPUT
            // Lasers count for a third, because they only reach ships that come very close.
            val held = profile.hardpoints.filter { it.isAntiShip && it.bears(profile.bestBearing) }.sumOf { it.damage * it.rate() / if (it.weaponType == WeaponType.HEAVY_LASER) 3 else 1 }
            assertEquals(profile.classId.value, expected.toDouble(), held.toDouble(), expected * .1)
        }
        assertEquals("no two classes fight alike", 10, WeaponCatalog.ships.values.map { p -> p.hardpoints.map { listOf(it.id, it.weaponType, it.range, it.damage) } }.distinct().size)
        assertTrue(WeaponCatalog.ships.values.map { it.mainRange }.distinct().size >= 6)
    }

    @Test fun nothingFiresOutOfReachOrPastItsSector() {
        var s = Skirmish.session(mixed, hostile, 11).second.auto()
        var checked = 0
        val seen = mutableSetOf<WeaponType>()
        while (!s.finished && s.tick < 3_000) {
            val before = s
            s = TacticalEngine.advance(s, 1)
            for (salvo in s.salvos.filter { it.launched == s.tick }) {
                val from = s.unitsById.getValue(salvo.from)
                val to = s.unitsById.getValue(salvo.to)
                val hp = battery(from, salvo.battery)
                assertTrue("${from.name} ${hp.id}: ${distance(from, to.x, to.y)} > ${hp.range}", distance(from, to.x, to.y) <= hp.range + 1)
                val bearing = StrictMath.toDegrees(StrictMath.atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())) - from.heading / 10.0
                assertTrue("${from.name} ${hp.id} at $bearing", (-2..2).any { hp.bears(bearing.toInt() + it) })
                assertTrue("target doctrine enforced", when (hp.targetTypes) {
                    TargetType.CAPITAL -> !to.squadron
                    TargetType.FIGHTER -> to.squadron
                    TargetType.MIXED -> !to.squadron || hp.weaponType.versusCraft >= 8
                })
                assertNotEquals(from.attacker, to.attacker)
                // It may be silenced by a hit of the same step, after its own shot.
                assertFalse(before.unitsById.getValue(salvo.from).weapons.single { it.id == hp.id }.out)
                assertTrue("muzzle on the hull", distance(from, salvo.x, salvo.y) <= WeaponCatalog.of(from.classId).length * 3 / 4)
                seen += hp.weaponType
                checked++
            }
        }
        assertTrue("$checked salvos", checked > 500)
        // Weapons that only exist on supply ships and transports never appear in the line of battle.
        val rear = setOf("hull.pelta", "craft.laat-i", "craft.laat-c")
        val carried = (WeaponCatalog.ships + WeaponCatalog.crafts).filterKeys { it.value !in rear }.values.flatMap { p -> p.hardpoints.map { it.weaponType } }.toSet()
        assertEquals("every kind of weapon is used", emptySet<WeaponType>(), carried - seen)
        assertTrue(s.units.none { it.classId == Logistics.TENDER })
    }

    @Test fun damageIsBookedOnceAndOnlyOnArrival() {
        var s = Skirmish.session(Skirmish.Side(listOf("venator")), Skirmish.Side(listOf("providence")), 3).second.auto()
        val start = s.units.sumOf { it.hull + it.shields }.toLong()
        val booked = mutableSetOf<Int>()
        val launched = mutableMapOf<Int, Salvo>()
        while (!s.finished) {
            val next = TacticalEngine.advance(s, 1)
            next.salvos.forEach { launched[it.id] = it }
            val due = next.impacts.filter { it.tick == next.tick }
            for (impact in due) {
                assertTrue("salvo ${impact.salvo.id} twice", booked.add(impact.salvo.id))
                if (impact.kind != ImpactKind.INTERCEPTED) assertEquals(impact.salvo.arrival, next.tick)
                assertTrue(impact.salvo.arrival > impact.salvo.launched)
            }
            if (due.none { it.kind == ImpactKind.HULL || it.kind == ImpactKind.SHIELD })
                assertEquals("health changed without a hit", s.units.map { it.hull to it.shields }, next.units.map { it.hull to it.shields })
            s = next
        }
        val lost = start - s.units.sumOf { it.hull + it.shields }
        assertEquals("the statistics are the damage", lost, s.tallies.sumOf { it.shieldDamage + it.hullDamage })
        assertTrue(launched.size > 100 && s.salvos.isEmpty())
        assertEquals("a finished battle stands still", s, TacticalEngine.advance(s, 100))
    }

    @Test fun stepsAndSpeedDoNotChangeTheBattle() {
        val start = Skirmish.session(mixed, hostile, 5).second.auto()
        val whole = TacticalEngine.advance(start, 900)
        var single = start
        repeat(900) { single = TacticalEngine.advance(single, 1) }
        assertEquals(whole, single)
        var uneven = start
        var left = 900
        var n = 1
        while (left > 0) { val part = minOf(n, left); uneven = TacticalEngine.advance(uneven, part); left -= part; n = n % 13 + 1 }
        assertEquals(whole, uneven)
        assertNotEquals(whole, TacticalEngine.advance(Skirmish.session(mixed, hostile, 6).second.auto(), 900))
    }

    @Test fun torpedoesRunOutAndCloseDefenseStopsSome() {
        var s = Skirmish.session(Skirmish.Side(listOf("venator", "venator", "arquitens")), Skirmish.Side(listOf("providence", "munificent", "recusant"), listOf("hyena", "hyena")), 21).second.auto()
        val start = s.units.associate { it.id to it.weapons.sumOf { gun -> gun.ammo } }
        while (!s.finished) {
            s = TacticalEngine.advance(s, 10)
            for (unit in s.units) {
                assertTrue(unit.weapons.all { it.ammo >= 0 })
                assertTrue(unit.weapons.sumOf { it.ammo } <= start.getValue(unit.id))
            }
        }
        val spent = s.units.sumOf { start.getValue(it.id) - it.weapons.sumOf { gun -> gun.ammo } }
        val guided = s.tallies.filter { it.type.guided }.sumOf { it.bolts }
        assertTrue("$spent", spent > 20)
        assertEquals("every torpedo is paid for", spent, guided)
        val stopped = s.tallies.sumOf { it.intercepted }
        assertTrue("$stopped of $guided", stopped in 1 until guided)
        // Without ammunition the tubes stay silent.
        val (_, fresh) = Skirmish.session(Skirmish.Side(listOf("venator")), Skirmish.Side(listOf("providence")), 2)
        var dry = fresh.copy(units = fresh.units.map { it.copy(weapons = it.weapons.map { gun -> gun.copy(ammo = 0) }) }).auto()
        while (!dry.finished) dry = TacticalEngine.advance(dry, 50)
        assertEquals(0, dry.tallies.filter { it.type.guided }.sumOf { it.bolts })
    }

    @Test fun ionFireCripplesAndHeavyGunsMissSmallShips() {
        val (_, s) = Skirmish.session(Skirmish.Side(listOf("arquitens", "cr90")), Skirmish.Side(listOf("munificent", "munificent", "providence")), 4)
        var run = s.auto()
        var crippled = false
        while (!run.finished) { run = TacticalEngine.advance(run, 10); crippled = crippled || run.units.any { it.attacker && it.disrupted > 0 } }
        assertTrue(crippled)
        val ion = run.tallies.filter { it.type == WeaponType.HEAVY_ION }
        assertTrue("ion works on shields first", ion.sumOf { it.shieldDamage } > ion.sumOf { it.hullDamage })
        fun rate(side: Skirmish.Side): Int {
            val tallies = (1L..4L).flatMap { Skirmish.fight(side, Skirmish.Side(listOf("munificent", "recusant")), it).end.tallies }.filter { !it.attacker && it.type == WeaponType.HEAVY_TURBOLASER }
            return tallies.sumOf { it.hits } * 100 / tallies.sumOf { it.bolts }
        }
        val small = rate(Skirmish.Side(listOf("cr90", "consular", "cr90")))
        val large = rate(Skirmish.Side(listOf("venator")))
        assertTrue("small $small %, large $large %", small + 15 <= large)
    }

    @Test fun silencedBatteriesStaySilentAndAimedFireCausesThem() {
        val own = Skirmish.Side(listOf("venator", "venator"))
        val foe = Skirmish.Side(listOf("providence"))
        fun outcome(aim: AimPoint): TacticalUnit {
            val (w, start) = Skirmish.session(own, foe, 8)
            val guns = start.units.filter { it.attacker }
            var s = ok(w.order(start, guns, TacticalOrderKind.ATTACK, target = start.units.first { !it.attacker }.id, aim = aim))
            val out = mutableSetOf<String>()
            var last = s.units.first { !it.attacker }
            while (!s.finished && last.hullPct > 45) {
                s = TacticalEngine.advance(s, 1)
                val unit = s.units.first { !it.attacker }
                assertTrue("a battery recovers in battle", unit.weapons.filter { it.id in out }.all { it.out })
                assertTrue(s.salvos.none { it.launched == s.tick && it.from == unit.id && it.battery in out })
                out += unit.weapons.filter { it.out }.map { it.id }
                last = unit
            }
            return last
        }
        val plain = outcome(AimPoint.HULL)
        val weapons = outcome(AimPoint.WEAPONS)
        val engines = outcome(AimPoint.ENGINES)
        assertEquals(0, plain.weaponLoss + plain.engineLoss)
        println("ZIELFEUER Rumpf ${plain.weapons.count { it.out }}, Waffen ${weapons.weaponLoss} %/${weapons.weapons.count { it.out }}, Antrieb ${engines.engineLoss} %")
        assertTrue(weapons.weaponLoss > 20 && weapons.weapons.count { it.out } > plain.weapons.count { it.out })
        assertTrue(engines.engineLoss > 20 && engines.weaponLoss == 0)
    }

    @Test fun squadronsWaitInTheHangarAndReturnOnOrder() {
        val (w, start) = Skirmish.session(mixed, hostile, 9)
        val own = start.units.filter { it.squadron && it.commanded }
        assertTrue(own.size == 3 && start.units.filter { it.squadron }.all { it.docked })
        assertEquals("a target in the hangar cannot be chosen", Quote.Blocked(Rejection.INVALID),
            w.order(start, start.units.filter { it.commanded && !it.squadron }, TacticalOrderKind.ATTACK, target = start.units.first { it.squadron && !it.attacker }.id))
        assertEquals(Quote.Blocked(Rejection.INVALID), w.order(start, start.units.filter { it.commanded && !it.squadron }, TacticalOrderKind.RECALL))
        var s = TacticalEngine.advance(ok(w.order(start, own, TacticalOrderKind.FREE)), 20)
        assertTrue(s.units.filter { it.squadron && it.commanded }.all { !it.docked })
        s = TacticalEngine.advance(ok(w.order(s, own, TacticalOrderKind.RECALL)), 90)
        assertTrue(s.units.filter { it.squadron && it.commanded && it.active }.all { it.docked })
        val back = s.units.filter { it.squadron && it.commanded }.map { it.hull }
        s = TacticalEngine.advance(s, 60)
        assertTrue("recalled wings stay aboard and nobody is replaced", s.units.filter { it.squadron && it.commanded }.all { it.docked } &&
            s.units.filter { it.squadron && it.commanded }.map { it.hull } == back)
        // The carrier jumps and takes them along.
        s = ok(w.order(s, s.units.filter { it.commanded && !it.squadron }, TacticalOrderKind.RETREAT))
        s = TacticalEngine.advance(s, 6_000)
        val carrier = s.units.single { it.name.contains("Venator") }
        if (carrier.escaped) assertTrue(s.units.filter { it.carrierId == carrier.id && !it.destroyed }.all { it.escaped })
    }

    @Test fun formationsGiveEveryShipRoom() {
        for (count in listOf(1, 2, 5, 11, 24)) for (formation in Formation.entries) for ((x, y) in listOf(6_000 to 4_000, 0 to 0, 99_000 to 99_000)) {
            val hulls = List(count) { listOf("venator", "arquitens", "cr90", "acclamator", "pelta")[it % 5] }
            val (w, s) = Skirmish.session(Skirmish.Side(hulls), Skirmish.Side(listOf("munificent")), 1)
            val set = ok(w.order(s, s.units.filter { it.attacker }, TacticalOrderKind.MOVE, x = x, y = y, formation = formation)).units.filter { it.attacker }
            assertTrue(set.all { it.goalX in 100..s.width - 100 && it.goalY in 100..s.height - 100 })
            for (i in set.indices) for (j in i + 1 until set.size) {
                val gap = StrictMath.hypot((set[i].goalX - set[j].goalX).toDouble(), (set[i].goalY - set[j].goalY).toDouble())
                assertTrue("$formation $count: $gap", gap >= 600)
            }
        }
        val (w, s) = Skirmish.session(Skirmish.Side(listOf("venator", "arquitens", "arquitens")), Skirmish.Side(listOf("munificent")), 1)
        val screen = ok(w.order(s, s.units.filter { it.attacker }, TacticalOrderKind.MOVE, x = 7_000, y = 5_000, formation = Formation.SCREEN)).units.filter { it.attacker }
        assertTrue("escorts in front of the carrier", screen.filter { it.classId.value == "hull.arquitens" }.all { it.goalX > screen.single { v -> v.classId.value == "hull.venator" }.goalX })
    }

    @Test fun stanceSetsTheDistance() {
        fun gap(stance: Stance): Int {
            val (w, start) = Skirmish.session(Skirmish.Side(listOf("venator")), Skirmish.Side(listOf("lucrehulk")), 12)
            var s = ok(w.order(start, start.units.filter { it.attacker }, TacticalOrderKind.FREE, stance = stance))
            s = TacticalEngine.advance(s, 420)
            return s.units.let { distance(it.first { u -> u.attacker }, it.first { u -> !u.attacker }.x, it.first { u -> !u.attacker }.y) }
        }
        val gaps = listOf(Stance.AGGRESSIVE, Stance.BALANCED, Stance.DISTANCE).map(::gap)
        println("ABSTAND $gaps")
        assertTrue("$gaps", gaps[0] + 600 < gaps[1] && gaps[1] + 250 < gaps[2])
    }

    @Test fun theReportIsWhatHappened() {
        val (w, start) = Skirmish.session(mixed, hostile, 31)
        var s = start.auto()
        while (!s.finished) s = TacticalEngine.advance(s, 100)
        val done = w.copy(tactical = s)
        val after = (Simulation.dispatch(done, TacticalOrder.Conclude(EntityId("cmd.end"), w.playerId, s.battleId)) as OrderResult.Applied).world
        SaveCodec.validate(done)
        SaveCodec.validate(after)
        val report = after.battleReports.single()
        val record = checkNotNull(report.record)
        assertEquals(s.units.size, record.units.size)
        assertEquals(s.tallies, record.tallies)
        for (entry in record.units.filter { it.carrier == null }) {
            val ship = after.ships.find { it.id == entry.id }
            assertEquals(ship?.condition ?: 0, entry.after)
            assertTrue(entry.after <= entry.before && entry.crewLost >= 0 && entry.supplySpent >= 0)
        }
        assertEquals(report.squadronLosses, record.units.filter { it.carrier != null }.sumOf { it.before - it.after - it.damaged })
        assertEquals(report.destroyedShips.size, record.units.count { it.carrier == null && it.lost })
        assertEquals(w.player.condition.experience + record.experience, after.player.condition.experience)
    }

    /** The staff resolves battles from the same class strength. A clear superiority must show in both. */
    @Test fun clearSuperiorityWinsInBothResolutions() {
        val pairs = listOf(
            Skirmish.Side(listOf("venator", "venator", "acclamator")) to Skirmish.Side(listOf("providence")),
            Skirmish.Side(listOf("arquitens", "pelta")) to Skirmish.Side(listOf("munificent", "recusant", "providence")),
            Skirmish.Side(listOf("venator", "arquitens")) to Skirmish.Side(listOf("lucrehulk", "providence", "munificent")),
        )
        for ((own, foe) in pairs) for (seed in 1L..3L) {
            val (w, b) = Skirmish.world(own, foe, seed)
            val ratio = CombatEngine.fleetPower(w, b.attackerFleetIds) * 100 / CombatEngine.fleetPower(w, b.defenderFleetIds)
            assertTrue("$ratio", ratio > 160 || ratio < 62)
            val result = Skirmish.fight(own, foe, seed)
            assertEquals("$own $foe $ratio", ratio > 100, result.won)
        }
    }

    @Test fun hugeFleetsStayOnTheField() {
        val hulls = listOf("venator", "arquitens", "acclamator", "pelta", "cr90")
        val foes = listOf("providence", "munificent", "recusant", "lucrehulk")
        for (count in listOf(2, 10, 25, 50)) {
            val own = Skirmish.Side(List(count) { hulls[it % hulls.size] }, List(count / 5 * 2) { "v-19" })
            val foe = Skirmish.Side(List(count) { foes[it % foes.size] }, List(count / 5 * 2) { "vulture" })
            val start = Skirmish.session(own, foe, 2).second.auto()
            assertTrue(start.units.all { it.x in 0..start.width && it.y in 0..start.height })
            val ships = start.units.filter { !it.squadron }
            for (i in ships.indices) for (j in i + 1 until ships.size) assertTrue(distance(ships[i], ships[j].x, ships[j].y) > 900)
            TacticalEngine.advance(start, 400) // warm up
            val times = LongArray(600)
            var s = start
            for (i in times.indices) { val t = System.nanoTime(); s = TacticalEngine.advance(s, 1); times[i] = System.nanoTime() - t }
            times.sort()
            println("TAKT | ${s.units.size} Einheiten | Median ${times[300] / 1_000} µs | p95 ${times[570] / 1_000} µs | p99 ${times[594] / 1_000} µs | Salven ${s.salvos.size} | Spielfeld ${s.width}×${s.height}")
            assertTrue(s.units.all { it.x in 0..s.width && it.y in 0..s.height })
            var whole = s
            while (!whole.finished) whole = TacticalEngine.advance(whole, 200)
            assertTrue(whole.tick <= TacticalSession.MAX_TICKS)
        }
    }
}

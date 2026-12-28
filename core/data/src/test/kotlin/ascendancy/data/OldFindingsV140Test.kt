package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** What players had reported in earlier versions, looked at once more in every career: wrong ships on a side, rights without an office, worlds without a difference, and campaigns that could not go on. */
class OldFindingsV140Test {
    private fun start(path: LifePath, funding: Funding = Funding.BUILDUP, seed: Long = OpeningScenario.SEED) = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(funding), circle = CircleMode.NONE).commander(), seed))
    private fun days(w: WorldState, n: Int): WorldState { var x = w; repeat(n) { val goal = x.hour + 24; while (x.hour < goal) x = Simulation.advance(x, (goal - x.hour).toInt(), false).world }; return x }

    private fun sides(w: WorldState, where: String) {
        for (ship in w.ships) { val fleet = w.fleet(ship.fleetId); val side = w.factions.first { it.id == fleet.factionId }.allegiance; val hull = NavalCatalog.profiles.getValue(ship.hullId)
            assertTrue("$where: ${ship.name} (${hull.hull.name}, ${hull.allegiance}) fährt für $side", side in hull.allegiances())
            assertEquals("$where: ${ship.name} zeigt das Bild einer anderen Klasse", hull.hull.artwork, w.hull(ship.hullId).artwork) }
        for (wing in w.squadrons) { val side = w.factions.first { it.id == wing.factionId }.allegiance; assertEquals("$where: ${wing.name}", side, wing.spec.allegiance); wing.carrierShipId?.let { id -> assertEquals("$where: ${wing.name} an Bord der Gegenseite", wing.factionId, w.fleet(w.ships.first { it.id == id }.fleetId).factionId) } }
        for (unit in w.groundFormations) for (type in unit.units.keys) assertEquals("$where: ${unit.name} mit ${type.value}", w.factions.first { it.id == unit.factionId }.allegiance, GroundUnitCatalog.specs.getValue(type).allegiance)
        for (yard in w.shipyards) assertTrue("$where: ${yard.name} ohne Leitung", yard.supervisorId in w.peopleById)
    }
    private fun ClassProfile.allegiances() = if (allegiance == Allegiance.NEUTRAL) Allegiance.entries.toSet() else setOf(allegiance, Allegiance.NEUTRAL)

    @Test fun everyShipBelongsToItsSideAtTheStartAndAfterAQuarter() { for (path in LifePath.entries) sides(start(path), path.name); for (path in listOf(LifePath.COMMANDER, LifePath.CIS, LifePath.TRANSIT)) sides(days(start(path), 90), "${path.name} Tag 90") }

    @Test fun noOfficeNoCommand() { for (path in LifePath.entries) { val w = start(path); val posts = w.responsibilities(w.playerId)
        for (f in w.fleets) if (w.canCommand(w.playerId, f)) assertTrue("${path.name} befiehlt ${f.name} ohne Amt", posts.any { it.military })
        if (path in setOf(LifePath.CITIZEN, LifePath.TROOPER, LifePath.DELEGATE, LifePath.PADAWAN, LifePath.WATCH)) { assertTrue("${path.name} führt Schiffe", w.fleets.none { w.canCommand(w.playerId, it) }); assertTrue(w.shipyards.none { w.canCommission(w.playerId, it) }) } } }

    @Test fun worldsDiffer() { val w = start(LifePath.CITIZEN); val known = w.systems.mapNotNull { s -> s.economy?.population?.total?.let { s.name to it } }
        assertTrue("${known.size} Welten, ${known.map { it.second }.distinct().size} verschiedene Werte", known.map { it.second }.distinct().size * 100 >= known.size * 60)
        assertTrue(known.first { it.first == "Coruscant" }.second > 100 * known.first { it.first == "Ryloth" }.second) }

    /** All ships gone, nothing in the account: the command still gets money, may build, and is given something to do. */
    @Test fun aLostFleetIsNotTheEnd() { for (path in listOf(LifePath.COMMANDER, LifePath.CIS, LifePath.JEDI_GENERAL)) { val begun = start(path)
        val mine = begun.fleets.filter { begun.canCommand(begun.playerId, it) && begun.attended(it) }.map { it.id }.toSet(); if (mine.isEmpty()) continue
        val gone = begun.ships.filter { it.fleetId in mine }.map { it.id }.toSet()
        var w = begun.copy(ships = begun.ships.filterNot { it.id in gone }, squadrons = begun.squadrons.filterNot { it.carrierShipId in gone }, account = begun.account.copy(balance = Resources(0, 0, 0)), orders = begun.orders.filterNot { it.repairOf in gone })
        SaveCodec.validate(w); var built = false; var asked = false; var n = 0
        repeat(40) { w = days(w, 1); asked = asked || DutyDesk.current(w) != null
            if (!built) w.shipyards.filter { w.canCommission(w.playerId, it) }.forEach { y -> if (!built) for (hull in listOf("arquitens", "munificent", "consular")) { val r = Simulation.dispatch(w, Order.Commission(EntityId("cmd.lost-${path.ordinal}-${n++}"), w.playerId, y.id, EntityId("hull.$hull"))); if (r is OrderResult.Applied) { w = r.world; built = true; break } } } }
        assertTrue("${path.name} bekommt keine Aufgabe mehr", asked); assertTrue("${path.name} kann kein Schiff mehr bauen, Konto ${w.account.balance}", built)
        w = days(w, 40); assertTrue("${path.name} bleibt ohne Schiff", w.fleets.any { w.canCommand(w.playerId, it) && w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() }); SaveCodec.validate(w) } }

    /** Craft that were shot down can be replaced aboard, and nothing appears that no depot and no yard has made. */
    @Test fun aSquadronIsFilledUpAndPaidFor() { val begun = start(LifePath.COMMANDER); val wing = begun.squadrons.first { s -> begun.ships.any { it.id == s.carrierShipId && begun.canCommand(begun.playerId, begun.fleet(it.fleetId)) } }
        val hurt = begun.copy(squadrons = begun.squadrons.map { if (it.id == wing.id) it.copy(strength = 5, pilots = 5) else it }); val quote = MilitaryRules.replenishSquadron(hurt, hurt.playerId, wing.id)
        assertTrue("$quote", quote is Quote.Available); val after = (Simulation.dispatch(hurt, MilitaryOrder.ReplenishSquadron(EntityId("cmd.fill"), hurt.playerId, wing.id)) as OrderResult.Applied).world
        // The yard builds the craft first. Nobody has to order twice: once they are finished the hangar takes them aboard.
        assertTrue(after.orders.any { it.spares > 0 }); val full = days(after, 8).squadronsById.getValue(wing.id); assertEquals("nach acht Tagen", full.maxStrength, full.strength + full.damaged)
        assertTrue(after.account.balance.credits < hurt.account.balance.credits || after.shipyards.sumOf { it.spares.values.sum() } < hurt.shipyards.sumOf { it.spares.values.sum() }) }
}

package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPOutputStream

/** Runs inside a checkout of 0.3.6 (save format 12) and writes saves exactly as that version did. Only synthetic names. */
class WriteV036Saves {
    private var counter = 0
    private fun id() = EntityId("cmd.v036-${++counter}")
    private fun write(name: String, world: WorldState) {
        SaveCodec.validate(world)
        GZIPOutputStream(File(System.getenv("LEGACY_OUT"), "$name.json.gz").outputStream()).use { it.write(SaveCodec.encode(world)) }
    }

    @Test fun write() {
        val mira = Encounters.companion; val direct = Chats.direct(mira)
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        fun attempt(order: Order) { (Simulation.dispatch(w, order) as? OrderResult.Applied)?.let { w = it.world } }
        fun run(order: Order) { w = (Simulation.dispatch(w, order) as OrderResult.Applied).world }
        val fleet = EntityId("fleet.first"); val yard = EntityId("facility.kuat"); val umbara = EntityId("system.umbara")
        // Three months in the living galaxy, with building, messages and whatever has been agreed in them.
        repeat(90) { day ->
            if (day % 9 == 0) attempt(Order.Commission(id(), w.playerId, yard, EntityId("hull.arquitens")))
            if (day == 2) attempt(MilitaryOrder.TrainGroundUnit(id(), w.playerId, EntityId("facility.tipoca"), EntityId("unit.clone-p1"), EntityId("gar.expedition-1")))
            if (day % 6 == 1) attempt(SocietyOrder.Say(id(), w.playerId, direct, listOf("Wie geht es dir?", "Wollen wir uns treffen?", "Was gibt es Neues?", "Was rätst du mir?")[day / 6 % 4]))
            w.chats.find { it.id == direct }?.messages?.lastOrNull { it.proposal?.state == ProposalState.OPEN }?.let { attempt(SocietyOrder.Decide(id(), w.playerId, direct, it.id, true)) }
            w = Simulation.advance(w, 24, false).world
        }
        attempt(SocietyOrder.Say(id(), w.playerId, direct, "Hast du morgen Abend Zeit?"))
        write("v036-campaign", w)
        // A landing as that version knew it: by phases, without a map, stopped in the middle.
        w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        val exp = EntityId("gar.expedition-1")
        val gone = w.fleets.filter { it.systemId == umbara && it.factionId.value == "faction.cis" }.map { it.id }.toSet()
        val ships = w.ships.filter { it.fleetId == fleet }.map { it.id }.toSet()
        w = w.copy(fleets = w.fleets.map { if (it.id == fleet) it.copy(systemId = umbara, voyage = null) else it }, ships = w.ships.filterNot { it.fleetId in gone },
            squadrons = w.squadrons.map { if (it.carrierShipId in ships) it.copy(systemId = umbara) else it },
            people = w.people.map { p -> if (p.id == w.playerId) p.copy(aboard = fleet, locationId = umbara) else if (p.aboard == fleet || w.ships.any { it.id in ships && it.commanderId == p.id }) p.copy(locationId = umbara) else p },
            groundFormations = w.groundFormations.map { f -> if (f.id == exp) f.copy(units = mapOf(EntityId("unit.clone-p1") to 6), embarkedFleetId = fleet, systemId = umbara) else f })
        run(MilitaryOrder.StartGroundOp(id(), w.playerId, exp, umbara))
        w = Simulation.advance(w, 7, false).world
        check(w.groundOperations.isNotEmpty())
        write("v036-landing", w)
        // A battle of that version with ships whose groups are in the air.
        w = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        val own = w.fleets.first { w.canCommand(w.playerId, it) && w.shipsByFleet[it.id].orEmpty().size > 1 }.id
        attempt(SocietyOrder.Board(id(), w.playerId, own))
        run(MilitaryOrder.IssueMission(id(), w.playerId, own, MissionKind.ATTACK, umbara))
        var guard = 0
        while (w.battles.none { own in it.attackerFleetIds + it.defenderFleetIds }) { check(guard++ < 400); w = Simulation.advance(w, 4, true).world }
        run(TacticalOrder.Begin(id(), w.playerId, w.battles.first { own in it.attackerFleetIds + it.defenderFleetIds }.id))
        var session = TacticalEngine.delegate(w.tactical!!)
        repeat(900) { if (session.salvos.size < 3) session = TacticalEngine.advance(session, 1) }
        write("v036-battle", w.copy(tactical = session))
    }
}

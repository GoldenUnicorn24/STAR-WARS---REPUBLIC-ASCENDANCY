package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPOutputStream

/** Runs inside a checkout of 0.3.5.1 and writes saves exactly as that version did. Only synthetic names. */
class WriteLegacySaves {
    private var counter = 0
    private fun id() = EntityId("cmd.old-${++counter}")
    private fun write(name: String, world: WorldState) {
        SaveCodec.validate(world)
        GZIPOutputStream(File(System.getenv("LEGACY_OUT"), "$name.json.gz").outputStream()).use { it.write(SaveCodec.encode(world)) }
    }

    @Test fun write() {
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        fun attempt(order: Order) { (Simulation.dispatch(w, order) as? OrderResult.Applied)?.let { w = it.world } }
        fun run(order: Order) { w = (Simulation.dispatch(w, order) as OrderResult.Applied).world }
        val fleet = EntityId("fleet.first"); val yard = EntityId("facility.kuat")
        repeat(24) { day ->
            if (day % 5 == 0) { attempt(Order.Commission(id(), w.playerId, yard, EntityId("hull.arquitens"))); attempt(MilitaryOrder.BuildSquadron(id(), w.playerId, yard, EntityId("craft.v-19"))) }
            if (day == 2) attempt(MilitaryOrder.TrainGroundUnit(id(), w.playerId, EntityId("facility.tipoca"), EntityId("unit.clone-p1"), EntityId("gar.expedition-1")))
            if (day == 6) attempt(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.PATROL, EntityId("system.coruscant")))
            if (day == 10) attempt(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.PATROL, EntityId("system.kuat")))
            w = Simulation.advance(w, 24, false).world
        }
        write("v0351-campaign", w)
        // The first battle of the recommended start, stopped while the first salvo is in flight.
        w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        run(SocietyOrder.Board(id(), w.playerId, fleet))
        run(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara")))
        var guard = 0
        while (w.battles.isEmpty()) { check(guard++ < 40); w = Simulation.advance(w, 24, false).world }
        run(TacticalOrder.Begin(id(), w.playerId, w.battles.first().id))
        var session = TacticalEngine.delegate(w.tactical!!)
        repeat(600) { if (session.salvos.isEmpty()) session = TacticalEngine.advance(session, 1) }
        write("v0351-battle", w.copy(tactical = session))
        val citizen = OpeningScenario.create(LifePath.CITIZEN.draft().copy(name = "Ari Sol").commander())
        var c = citizen; repeat(12) { c = Simulation.advance(c, 100, false).world }
        write("v0351-citizen", c)
    }
}

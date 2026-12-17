package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPOutputStream

/** Runs inside a checkout of the expanded 0.3.6 (save format 13) and writes saves exactly as that version did. Only synthetic names. */
class WriteV0361Saves {
    private fun write(name: String, world: WorldState) {
        SaveCodec.validate(world)
        GZIPOutputStream(File(System.getenv("LEGACY_OUT"), "$name.json.gz").outputStream()).use { it.write(SaveCodec.encode(world)) }
    }

    /** Training, a planned conquest with both battles led on the spot, a deputy, six weeks of messages with the partner. */
    @Test fun write() {
        val troops = EntityId("gar.expedition-1"); val fleet = EntityId("fleet.first"); val umbara = EntityId("system.umbara")
        val mira = Encounters.companion; val chat = Chats.direct(mira)
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        var n = 0; var ground: WorldState? = null
        fun id() = EntityId("cmd.v0361-${n++}")
        fun run(o: Order): Boolean = (Simulation.dispatch(w, o) as? OrderResult.Applied)?.let { w = it.world; true } ?: false
        fun fight() {
            w.battles.firstOrNull { TacticalEngine.obstacle(w, w.playerId, it) == null }?.let { b -> check(run(TacticalOrder.Begin(id(), w.playerId, b.id)))
                var s = TacticalEngine.delegate(w.tactical!!)
                while (!s.finished) s = TacticalEngine.advance(s, 50)
                w = w.copy(tactical = s); check(run(TacticalOrder.Conclude(id(), w.playerId, b.id))) }
            w.groundOperations.firstOrNull { GroundBattle.obstacle(w, w.playerId, it) == null }?.let { g -> check(run(GroundOrder.Begin(id(), w.playerId, g.id)))
                var f = GroundBattle.delegate(w.ground!!); while (!f.finished && (f.shots.size < 5 || f.squads.count { it.destroyed } < 2)) f = GroundBattle.advance(f, 1)
                if (ground == null && !f.finished) ground = w.copy(ground = f.copy(autopilot = false))
                w = w.copy(ground = GroundBattle.advance(GroundBattle.delegate(w.ground!!), GroundSession.MAX_TICKS + 1)); check(run(GroundOrder.Conclude(id(), w.playerId, g.id))) }
        }
        fun days(count: Int) = repeat(count * 2) {
            w = Simulation.advance(w, 12, false).world; fight()
            EncounterDesk.open(w)?.let { run(SocietyOrder.Meet(id(), w.playerId, it.id, MeetingAnswer.OPEN)) }
        }
        repeat(4) { check(run(MilitaryOrder.TrainGroundUnit(id(), w.playerId, EntityId("facility.tipoca"), EntityId("unit.clone-p1"), troops))) }
        var guard = 0
        while (w.trainingOrders.any { it.accountId == w.account.id }) { check(guard++ < 60); days(1) }
        run(SocietyOrder.Say(id(), w.playerId, chat, "Wie geht es dir?"))
        check(run(SocietyOrder.Board(id(), w.playerId, fleet)))
        check(run(OperationOrder.Plan(id(), w.playerId, OperationKind.CONQUEST, umbara, setOf(fleet), setOf(troops), false)))
        val op = w.jointOperations.last { it.commanderId == w.playerId }.id
        fun operation() = w.jointOperations.single { it.id == op }
        while (operation().open) {
            check(guard++ < 260) { operation().log.toString() }
            val step = OperationDesk.next(w, operation())
            if (step.orders.isNotEmpty() || operation().question != null) run(OperationOrder.Proceed(id(), w.playerId, op))
            days(1)
        }
        // Back home a deputy takes over the routine, within limits.
        val deputy = w.people.firstOrNull { p -> p.id != w.playerId && MandateDesk.reach(w, w.playerId, p.id).fleets.isNotEmpty() }?.id
        if (deputy != null) { val reach = MandateDesk.reach(w, w.playerId, deputy)
            run(SocietyOrder.Entrust(id(), w.playerId, deputy, reach.copy(kinds = reach.kinds intersect setOf(RoutineKind.SUPPLY, RoutineKind.REPAIR, RoutineKind.TRAINING, RoutineKind.PATROL), reserve = MandateDesk.reserves[1]), MandateDesk.limits[1], 60)) }
        val text = listOf("Na, wie war deine Woche?", "Hast du morgen Abend Zeit für mich?", "Was hast du heute noch vor?", "Weißt du noch, unser Abend?")
        repeat(14) { i ->
            run(SocietyOrder.Say(id(), w.playerId, chat, text[i % text.size]))
            w.chats.find { it.id == chat }?.messages?.lastOrNull { it.proposal?.state == ProposalState.OPEN }?.let { run(SocietyOrder.Decide(id(), w.playerId, chat, it.id, true)) }
            days(3)
        }
        write("v0361-ground", checkNotNull(ground) { "kein Bodengefecht" })
        write("v0361-campaign", w)
        // A large battle in space, led on the spot, stopped with salvos in flight and groups in the air.
        w = OpeningScenario.create(LifePath.COMMANDER.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        val own = w.fleets.first { w.canCommand(w.playerId, it) && w.shipsByFleet[it.id].orEmpty().size > 1 }.id
        run(SocietyOrder.Board(id(), w.playerId, own))
        check(run(MilitaryOrder.IssueMission(id(), w.playerId, own, MissionKind.ATTACK, umbara)))
        guard = 0
        while (w.battles.none { own in it.attackerFleetIds + it.defenderFleetIds }) { check(guard++ < 400); w = Simulation.advance(w, 4, true).world }
        check(run(TacticalOrder.Begin(id(), w.playerId, w.battles.first { own in it.attackerFleetIds + it.defenderFleetIds }.id)))
        var session = TacticalEngine.delegate(w.tactical!!)
        while (!session.finished && (session.tick < 420 || session.salvos.size < 4)) session = TacticalEngine.advance(session, 1)
        check(!session.finished)
        write("v0361-battle", w.copy(tactical = session.copy(autopilot = false)))
    }
}

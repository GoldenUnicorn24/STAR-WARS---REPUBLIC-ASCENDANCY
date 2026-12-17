package ascendancy.app

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * A campaign of some months for the pictures and for a walk through all pages. Every step is an ordinary order: training, a planned
 * operation with both battles led on the spot, a deputy with limits, messages and appointments with the partner.
 */
internal object TestTour {
    val troops = EntityId("gar.expedition-1")
    val fleet = EntityId("fleet.first")
    val umbara = EntityId("system.umbara")
    val mira = Encounters.companion
    val chat = Chats.direct(mira)

    class Stages(val landing: WorldState, val operation: EntityId, val after: WorldState, val later: WorldState)

    fun play(): Stages {
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        var n = 0
        fun id() = EntityId("cmd.tour-${n++}")
        fun run(o: Order): Boolean = (Simulation.dispatch(w, o) as? OrderResult.Applied)?.let { w = it.world; true } ?: false
        fun fight() {
            w.battles.firstOrNull { TacticalEngine.obstacle(w, w.playerId, it) == null }?.let { b -> check(run(TacticalOrder.Begin(id(), w.playerId, b.id)))
                var s = TacticalEngine.delegate(w.tactical!!); while (!s.finished) s = TacticalEngine.advance(s, 50)
                w = w.copy(tactical = s); check(run(TacticalOrder.Conclude(id(), w.playerId, b.id))) }
            w.groundOperations.firstOrNull { GroundBattle.obstacle(w, w.playerId, it) == null }?.let { g -> check(run(GroundOrder.Begin(id(), w.playerId, g.id)))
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
        var landing: WorldState? = null
        while (operation().open) {
            check(guard++ < 260) { operation().log.toString() }
            val step = OperationDesk.next(w, operation())
            if (step.kind == OperationDesk.StepKind.LAND && landing == null) landing = w
            if (step.orders.isNotEmpty() || operation().question != null) run(OperationOrder.Proceed(id(), w.playerId, op))
            days(1)
        }
        val after = w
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
        return Stages(checkNotNull(landing) { "keine Landung" }, op, after, w)
    }

    /** A landing that should not have been tried: three squads against a full garrison. Two weeks later some names are known. */
    fun lost(): WorldState {
        var w = TestGround.orbit(units = mapOf("clone-p1" to 5), enemy = mapOf("b1" to 8, "b2" to 5, "droideka" to 2, "aat" to 2))
        w = TestGround.apply(w, MilitaryOrder.StartGroundOp(EntityId("cmd.lost-1"), w.playerId, troops, umbara))
        // The fleet has to leave, the general with it. The officers on the ground fight on, and nobody picks up whoever is still down there.
        val home = EntityId("system.kuat")
        val ships = w.ships.filter { it.fleetId == fleet }.map { it.id }.toSet()
        w = w.copy(fleets = w.fleets.map { if (it.id == fleet) it.copy(systemId = home) else it }, squadrons = w.squadrons.map { if (it.carrierShipId in ships) it.copy(systemId = home) else it },
            people = w.people.map { p -> if (p.aboard == fleet || w.ships.any { it.id in ships && it.commanderId == p.id }) p.copy(locationId = home) else p },
            groundFormations = w.groundFormations.map { if (it.id == troops) it.copy(embarkedFleetId = null) else it })
        repeat(14) { w = Simulation.advance(w, 24, false).world }
        return w
    }
}

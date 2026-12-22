package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*

/** Plays a campaign through the public orders only. It never edits the world. */
internal class CampaignPilot(var w: WorldState, private val lead: Boolean = false, private val choose: (Duty, WorldState) -> DutyAction) {
    var sequence = 0
    val log = mutableListOf<String>()
    var last = ""
    val refusals = mutableMapOf<Rejection, Int>()

    fun id() = EntityId("cmd.pilot-${++sequence}")

    fun order(order: Order): Boolean = when (val result = Simulation.dispatch(w, order)) {
        is OrderResult.Applied -> { w = result.world; true }
        is OrderResult.Refused -> { refusals.merge(result.reason, 1, Int::plus); last = "$order -> ${result.reason}"; false }
        OrderResult.AlreadyApplied -> fail("duplicate id").let { false }
    }

    fun duty(action: DutyAction) = order(SocietyOrder.Service(id(), w.playerId, w.service.serial, action))

    fun advance(hours: Int) {
        val before = w.hour
        // Whoever is captured does what a player would do: ask for an exchange and look for a way out.
        if (w.playerId in w.captivity) for (action in listOf(CaptiveAction.ATTEMPT, CaptiveAction.ASK, CaptiveAction.PREPARE))
            if (CustodyDesk.obstacle(w, action) == null) order(SocietyOrder.Endure(id(), w.playerId, action))
        w = Simulation.advance(w, hours).world
        check(w.hour > before || w.tactical != null)
        EncounterDesk.open(w)?.let { order(SocietyOrder.Meet(id(), w.playerId, it.id, MeetingAnswer.OPEN)) }
        if (lead) w.battles.firstOrNull { TacticalEngine.obstacle(w, w.playerId, it) == null }?.let(::fight)
    }

    private fun fight(battle: SpaceBattle) {
        assertTrue(order(TacticalOrder.Begin(id(), w.playerId, battle.id)))
        var session = checkNotNull(w.tactical)
        while (!session.finished) {
            val own = session.units.filter { it.commanded && it.active && !it.squadron }
            val enemy = session.units.filter { !it.commanded && it.attacker != session.playerAttacks && it.active && !it.squadron }.minByOrNull { it.hull }
            if (own.isNotEmpty() && enemy != null) session = (TacticalEngine.command(w, session,
                TacticalCommand(w.playerId, own.map { it.id }.toSet(), TacticalOrderKind.ATTACK, target = enemy.id)) as Quote.Available).value
            session = TacticalEngine.advance(session, 50)
        }
        w = w.copy(tactical = session)
        assertTrue(order(TacticalOrder.Conclude(id(), w.playerId, battle.id)))
        log += "led:${w.battleReports.last().victorFactionId?.value}"
    }

    private fun prepare(d: Duty) {
        for (ship in w.shipsByFleet[d.fleet].orEmpty()) {
            val fleet = w.fleet(ship.fleetId)
            val yard = w.shipyards.firstOrNull { it.systemId == fleet.systemId && it.factionId == fleet.factionId }?.id
            if (w.inRepair(ship)) continue
            if ((ship.condition < 70 || !ship.canJump) && yard != null && order(Maintain(id(), w.playerId, ship.id, yard))) continue
            if (ship.systems.supply < 80) order(Maintain(id(), w.playerId, ship.id))
            if (ship.missingCrew > 0) order(Order.ReplenishCrew(id(), w.playerId, ship.id))
        }
        val unit = w.formationsById[d.unit] ?: return
        if (unit.supply < 80) order(MilitaryOrder.RefitFormation(id(), w.playerId, unit.id))
        if (unit.totalElements < 3 && w.trainingOrders.none { it.targetFormationId == unit.id }) {
            order(MilitaryOrder.TrainGroundUnit(id(), w.playerId, EntityId("facility.tipoca"), EntityId("unit.clone-p1"), unit.id))
        }
    }

    fun play(): DutyPhase {
        while (DutyDesk.current(w) == null) advance(24)
        val offer = DutyDesk.current(w)!!
        assertTrue("$offer", duty(DutyAction.ACCEPT))
        return playAccepted()
    }

    /** Carries out the assignment that is already accepted. */
    fun playAccepted(): DutyPhase {
        while (w.service.active?.phase?.terminal == false) {
            val d = w.service.active!!
            val step = d.step
            board(d)
            if (d.steps.isEmpty()) {
                if (d.phase == DutyPhase.ASSIGNED) assertTrue("$d", duty(choose(d, w)) || duty(DutyAction.CAREFUL))
                if (!w.service.active!!.phase.terminal) advance(100)
                continue
            }
            if (step != null && d.ready == null && d.phase != DutyPhase.WAIT || step?.kind in setOf(StepKind.READY, StepKind.LAND, StepKind.RETURN)) when (step?.kind) {
                StepKind.READY -> prepare(d)
                StepKind.PRODUCE -> Unit
                StepKind.DECIDE -> { val wish = choose(d, w); if (!duty(wish)) duty(DutyAction.CAREFUL) }
                StepKind.HOLD -> Unit
                null -> Unit
                else -> duty(DutyAction.STEP)
            }
            if (w.service.active?.phase?.terminal == false && w.service.active?.done == d.done) advance(24)
        }
        val done = w.service.active!!
        log += "${done.serial}:${done.kind}:${done.phase}@${w.hour}"
        if (done.phase != DutyPhase.SUCCESS) log += "  ${done.title} step=${done.step?.kind} ${done.log.lastOrNull().orEmpty()} $last"
        assertTrue(duty(DutyAction.FILE))
        return done.phase
    }

    /** Travels with the fleet when it is in the same port. */
    fun board(d: Duty) {
        val fleet = w.fleetsById[d.fleet] ?: return
        if (w.player.aboard != fleet.id && TravelRules.board(w, w.playerId, fleet.id) == null) order(SocietyOrder.Board(id(), w.playerId, fleet.id))
    }

    fun check() {
        SaveCodec.validate(w)
        assertEquals(w, SaveCodec.decode(SaveCodec.encode(w)).world)
    }
}

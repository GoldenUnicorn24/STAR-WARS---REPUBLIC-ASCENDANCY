package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPOutputStream

/**
 * Runs inside a checkout of 0.4.4, 0.5.0, 0.6.0, 0.7.0, 0.8.0, 1.0.0, 1.1.0, 1.2.0, 1.3.1 or 1.4.0 and writes a save exactly as that version did: seven weeks of a general with a partner,
 * a ship from an own yard, a battle, conversations with a date, and a fleet that is on its way at the moment of saving. Only synthetic names.
 */
class WriteReleaseSaves {
    @Test fun write() {
        val fleet = EntityId("fleet.first"); val umbara = EntityId("system.umbara"); val mira = Encounters.companion; val chat = Chats.direct(mira)
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner, rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        var n = 0
        fun id() = EntityId("cmd.release-${n++}")
        fun run(o: Order): Boolean = (Simulation.dispatch(w, o) as? OrderResult.Applied)?.let { w = it.world; true } ?: false
        fun days(count: Int) = repeat(count * 2) {
            w = Simulation.advance(w, 12, false).world
            w.battles.firstOrNull { TacticalEngine.obstacle(w, w.playerId, it) == null }?.let { b -> check(run(TacticalOrder.Begin(id(), w.playerId, b.id))); var s = TacticalEngine.delegate(w.tactical!!); while (!s.finished) s = TacticalEngine.advance(s, 50)
                w = w.copy(tactical = s); check(run(TacticalOrder.Conclude(id(), w.playerId, b.id))) }
            EncounterDesk.open(w)?.let { run(SocietyOrder.Meet(id(), w.playerId, it.id, MeetingAnswer.OPEN)) }
        }
        check(run(Order.Commission(id(), w.playerId, EntityId("facility.kuat"), EntityId("hull.arquitens")))); days(4)
        run(SocietyOrder.Say(id(), w.playerId, chat, "Wie geht es dir?")); check(run(SocietyOrder.Board(id(), w.playerId, fleet)))
        check(run(MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.ATTACK, umbara)))
        var guard = 0; while (w.battleReports.none { fleet in it.attackerFleetIds + it.defenderFleetIds }) { check(guard++ < 80); days(1) }
        val text = listOf("Na, wie war deine Woche?", "Hast du morgen Abend Zeit für mich?", "Was hast du heute noch vor?", "Weißt du noch, unser Abend?")
        repeat(8) { i -> run(SocietyOrder.Say(id(), w.playerId, chat, text[i % text.size])); w.chats.find { it.id == chat }?.messages?.lastOrNull { it.proposal?.state == ProposalState.OPEN }?.let { run(SocietyOrder.Decide(id(), w.playerId, chat, it.id, true)) }; days(3) }
        // Something is always open when somebody puts the phone away: here a flight home and a new hull on the slip.
        run(Order.Commission(id(), w.playerId, EntityId("facility.kuat"), EntityId("hull.arquitens")))
        val here = w.fleet(fleet); if (here.voyage == null) w.systems.filter { it.controllerId == w.player.factionId && it.id != here.systemId }.firstOrNull { run(Order.Move(id(), w.playerId, fleet, it.id)) }
        w = Simulation.advance(w, 5, false).world; SaveCodec.validate(w)
        val name = System.getenv("LEGACY_NAME"); GZIPOutputStream(File(System.getenv("LEGACY_OUT"), "$name-campaign.json.gz").outputStream()).use { it.write(SaveCodec.encode(w)) }
        println("SPIELSTAND $name | Tag ${w.hour / 24} | Schiffe ${w.shipsByFleet[fleet]?.size} | unterwegs ${w.fleet(fleet).voyage != null} | Nachrichten ${w.chats.find { it.id == chat }?.messages?.size} | Berichte ${w.battleReports.size}")
    }
}

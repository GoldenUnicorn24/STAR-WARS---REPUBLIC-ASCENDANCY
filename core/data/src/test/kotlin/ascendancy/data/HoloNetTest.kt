package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** E: thirty days of messages stay readable, and the chronicle keeps everything. */
class HoloNetTest {
    private var counter = 0
    private fun id() = EntityId("cmd.holo-${++counter}")
    private fun start() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(Funding.BUILDUP)).commander()).also(SaveCodec::validate)
    private fun text(d: Dispatch) = "${d.kind} ${d.detail.orEmpty()}"
    private fun WorldState.run(order: Order) = (Simulation.dispatch(this, order) as OrderResult.Applied).world

    /** A busy month: building all the time, training, one patrol after the other. */
    private fun month(): WorldState {
        var w = start()
        val fleet = EntityId("fleet.first"); val places = listOf("system.coruscant", "system.kuat", "system.anaxes", "system.kuat")
        repeat(30) { day ->
            val yard = w.shipyards.first { it.id.value == "facility.kuat" }
            for (order in listOf(Order.Commission(id(), w.playerId, yard.id, EntityId("hull.consular")), MilitaryOrder.BuildSquadron(id(), w.playerId, yard.id, EntityId("craft.v-19")),
                MilitaryOrder.IssueMission(id(), w.playerId, fleet, MissionKind.PATROL, EntityId(places[day % 4])), MilitaryOrder.TrainGroundUnit(id(), w.playerId, EntityId("facility.tipoca"), EntityId("unit.clone-p1"), EntityId("gar.expedition-1"))))
                (Simulation.dispatch(w, order) as? OrderResult.Applied)?.let { w = it.world }
            w = Simulation.advance(w, 24, false).world
        }
        SaveCodec.validate(w)
        return w
    }

    @Test fun aMonthIsReadableAndNothingIsLost() {
        val w = month()
        val service = HoloDesk.service(w, ::text); val news = HoloDesk.news(w)
        println("MESSWERT | 30 TAGE HOLONET | ${w.dispatches.size} Berichte → ${service.size} Einträge, davon ${service.count { it.urgent }} dringend | ${w.chronicle.recent.size} Ereignisse in der Chronik → ${news.size} Nachrichten | Chats ${w.chats.sumOf { it.messages.size }}")
        // Every report is behind exactly one entry.
        assertEquals(w.dispatches.map { it.id }.sortedBy { it.value }, service.flatMap { it.reports }.sortedBy { it.value })
        assertTrue("at least halved", service.size * 2 < w.dispatches.size)
        val days = service.groupBy { it.hour / 24 }
        assertTrue("a handful a day", days.values.all { list -> list.count { !it.urgent } <= 4 })
        assertTrue(news.groupBy { it.hour / 24 }.values.average() <= 8)
        assertEquals(service.size, service.map { it.id }.distinct().size); assertEquals(news.size, news.map { it.id }.distinct().size)
        // News are events of the chronicle in their own words.
        val effects = w.chronicle.recent.associateBy { it.id }
        for (item in news) for (line in item.lines.ifEmpty { listOf(item.title) }) assertTrue(line, item.events.any { effects.getValue(it).effect == line })
    }
    private fun Collection<List<HoloItem>>.average() = sumOf { it.size }.toDouble() / size.coerceAtLeast(1)

    @Test fun readMuteArchiveAndFilterKeepTheSource() {
        val w = month()
        val items = HoloDesk.service(w, ::text)
        val all = HoloDesk.count(w, items)
        assertTrue(all > 5)
        val one = HoloDesk.read(w, items.first())
        assertEquals(all - 1, HoloDesk.count(one, items))
        assertEquals(0, HoloDesk.count(HoloDesk.readAll(w, HoloArea.SERVICE), items))
        assertTrue("the other area is separate", HoloDesk.count(HoloDesk.readAll(w, HoloArea.SERVICE), HoloDesk.news(w)) > 0)
        val quiet = HoloDesk.mute(w, HoloCategory.PRODUCTION, true)
        assertTrue(HoloDesk.visible(quiet, items).none { it.category == HoloCategory.PRODUCTION && !it.urgent })
        assertEquals(HoloDesk.visible(w, items), HoloDesk.visible(HoloDesk.mute(quiet, HoloCategory.PRODUCTION, false), items))
        val away = HoloDesk.archive(w, items[0].id, true)
        assertTrue(HoloDesk.visible(away, items).none { it.id == items[0].id } && HoloDesk.visible(away, items, archive = true).single().id == items[0].id)
        for (changed in listOf(one, quiet, away)) { SaveCodec.validate(changed); assertEquals(w.chronicle, changed.chronicle); assertEquals(w.dispatches, changed.dispatches) }
        assertEquals(away, SaveCodec.decode(SaveCodec.encode(away)).world)
    }

    /** An older campaign comes over with its whole history, but without a single new message. */
    @Test fun noFloodAfterTheChange() {
        val old = month().copy(chats = emptyList())
        val w = old.copy(holonet = HoloSettings(since = old.hour))
        assertEquals(0, HoloDesk.count(w, HoloDesk.service(w, ::text)) + HoloDesk.count(w, HoloDesk.news(w)) + HoloDesk.unreadChats(w))
        assertEquals(old.chronicle, w.chronicle)
        val next = Simulation.advance(w, 24, false).world
        assertTrue(HoloDesk.count(next, HoloDesk.service(next, ::text)) <= 5 && HoloDesk.unreadChats(next) <= ChatDesk.INITIATIVES)
    }
}

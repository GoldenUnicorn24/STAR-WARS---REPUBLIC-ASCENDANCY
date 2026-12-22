package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Five roles in two galaxies each, a whole year without a single order: what happens to accounts, borders, messages and the size of the save. */
class LongRunV100Test {
    @Test fun aYearForFiveRolesInTwoGalaxies() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.CIS, LifePath.CITIZEN, LifePath.TRANSIT, LifePath.DELEGATE)) for (seed in listOf(OpeningScenario.SEED, 77_031L)) {
            val start = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander(), seed)); var w = start; val marks = mutableListOf<String>(); var slowest = 0L
            for (day in 1..365) { val t = System.nanoTime(); var guard = 0; while (w.hour < day * 24L) { check(guard++ < 60); w = Simulation.advance(w, (day * 24L - w.hour).toInt(), false).world }; slowest = maxOf(slowest, (System.nanoTime() - t) / 1_000_000)
                if (day % 30 == 0 || day in setOf(7, 365)) { SaveCodec.validate(w); assertTrue("$path $seed Tag $day: ${w.accounts.filter { !it.balance.covers(Resources(0, 0, 0)) }}", w.accounts.all { it.balance.covers(Resources(0, 0, 0)) } && w.account.balance.covers(Resources(0, 0, 0))) }
                if (day in setOf(7, 30, 90, 365)) { val bytes = SaveCodec.encode(w); assertEquals(w, SaveCodec.decode(bytes).world); marks += "Tag $day: ${bytes.size / 1024} KB, offen ${w.tales.count { it.open } + w.affairs.count { it.open }}, Meldungen ${w.dispatches.size}, Gebiete gewechselt ${w.systems.count { s -> start.system(s.id).controllerId != s.controllerId }}" } }
            assertEquals("jede Buchung ist belegt", start.account.balance + w.ledger.fold(w.archivedLedger) { a, b -> a + b.change }, w.account.balance)
            assertTrue("$path: ${w.dispatches.size} Meldungen", w.dispatches.size <= 600); assertTrue("offene Geschichten und Anliegen", w.tales.count { it.open } + w.affairs.count { it.open } <= 6)
            assertTrue("die Welt bleibt nicht stehen", w.battleReports.isNotEmpty() || w.systems.any { s -> start.system(s.id).controllerId != s.controllerId }); assertTrue("niemand gewinnt nebenbei den Krieg", w.systems.map { it.controllerId }.distinct().size >= 3)
            println("MESSWERT | LANGZEIT | $path $seed | ${marks.joinToString(" · ")} | langsamster Tag $slowest ms")
        }
    }
}

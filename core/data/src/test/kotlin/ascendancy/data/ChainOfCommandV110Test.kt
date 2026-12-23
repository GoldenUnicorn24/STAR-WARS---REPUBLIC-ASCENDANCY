package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Nobody gives orders to the person they serve under. The captain once learned from an officer who now commands a ship of the captain's own fleet. */
class ChainOfCommandV110Test {
    @Test fun superiorsAreNeverInTheOwnStaff() {
        for (path in LifePath.entries) {
            val w = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander()); val above = ChatDesk.supervisors(w); val staff = ChatDesk.staff(w)
            if (path == LifePath.COMMANDER) { assertEquals(listOf("Arun Keth"), above.map { it.name }); assertTrue(StaffDesk.officers(w).isNotEmpty()) }
            println("MESSWERT | BEFEHLSKETTE | ${path.title} | über dir: ${above.joinToString { it.name + ", " + it.duty }} | Stab: ${staff.joinToString { it.name }}")
            assertTrue("$path", above.none { a -> staff.any { it.id == a.id } }); assertTrue("$path", above.none { it.id == w.playerId })
            assertTrue("$path: the staff page agrees", StaffDesk.staff(w).none { p -> above.any { it.id == p.id } })
        }
    }
}

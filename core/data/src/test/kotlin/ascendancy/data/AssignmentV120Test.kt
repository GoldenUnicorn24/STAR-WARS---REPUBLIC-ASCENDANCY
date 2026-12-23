package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** An assignment is a state of the game and happens once: for both genders, every official role, after loading every day, after the change of the day, and through a later step of the own career. */
class AssignmentV120Test {
    private var serial = 0
    private fun id() = EntityId("cmd.assign-${++serial}")
    private val lina = Encounters.companion
    private fun begin(path: LifePath, role: CompanionRole, me: CharacterGender, other: CharacterGender): WorldState {
        val d = CompanionRoles.choose(path.draft().copy(name = "Ari Sol", gender = me.label, pronouns = me.pronouns), role).let { it.copy(companion = it.companion.copy(name = "Lina Vale", gender = other.label, pronouns = other.pronouns)) }
        assertEquals("$path $role", emptyList<String>(), Encounters.problems(d)); return OpeningScenario.create(d.commander())
    }
    private fun WorldState.reload() = SaveCodec.decode(SaveCodec.encode(this)).world
    /** Everything that would show a second assignment. */
    private fun WorldState.traces() = listOf(officialAssignments.count { it.companionId == lina }, mentorRelationships.count { it.studentId == lina && it.status == MentorStatus.ACTIVE }, appointmentsByPerson[lina].orEmpty().count { it.active(hour) },
        chronicle.searchable().count { lina in it.people && it.kind == EventKind.APPOINTMENT }, chronicle.searchable().count { lina in it.people && it.cause == "Dienstantritt" })

    @Test fun assignedOnceAndForGood() {
        var checked = 0
        for ((path, role) in listOf(LifePath.JEDI_GENERAL to CompanionRole.PADAWAN, LifePath.JEDI_GENERAL to CompanionRole.COMMANDER, LifePath.COMMANDER to CompanionRole.COMMANDER, LifePath.WATCH to CompanionRole.COLLEAGUE)) for ((me, other) in listOf(CharacterGender.FEMALE to CharacterGender.MALE, CharacterGender.MALE to CharacterGender.FEMALE)) {
            var w = begin(path, role, me, other); val name = "$path $role $me"; val first = w.traces(); assertEquals(name, 1, first[0]); assertEquals("$name: visible from the first hour", FirstDayStep.NOTICE, w.servicePlan.firstDay?.step)
            assertTrue("$name: in the lists", lina in ServiceDesk.partners(w).map { it.id } || lina in StaffDesk.staff(w).map { it.id }); assertTrue("$name: a post", ServicePosts.current(w, lina) != null || w.mentorRelationships.any { it.studentId == lina })
            assertTrue("$name: no romance out of an office", w.relationshipsByPerson[w.playerId].orEmpty().filter { it.to == lina }.none { RelationshipType.PARTNER in it.types || it.affection > 20 })
            val bond = w.relationships.filter { setOf(it.from, it.to) == setOf(w.playerId, lina) }.map { it.id to it.trust }
            repeat(3) { w = w.reload() }; assertEquals("$name: loading changes nothing", first, w.traces()); assertEquals(bond, w.relationships.filter { setOf(it.from, it.to) == setOf(w.playerId, lina) }.map { it.id to it.trust })
            for (day in 1..30) { w = Simulation.advance(w, 24, false).world.reload(); assertEquals("$name day $day", 1, w.officialAssignments.count { it.companionId == lina }); assertTrue("$name day $day: ${w.traces()} after $first", w.traces()[3] <= first[3] && w.traces()[1] <= 1) }
            SaveCodec.validate(w); checked++
        }
        println("MESSWERT | ZUTEILUNG | $checked Laufbahnen und Rollen, je 30 Tage mit täglichem Laden, immer genau eine")
    }

    @Test fun aRoleThatDoesNotFitGivesNoPostAndSaysSo() {
        for ((path, role) in listOf(LifePath.CITIZEN to CompanionRole.PADAWAN, LifePath.CITIZEN to CompanionRole.COMMANDER, LifePath.TROOPER to CompanionRole.PADAWAN)) { val fit = CompanionRoles.fit(path.draft(), role); assertTrue("$path $role", fit !is CompanionRoles.Fit.Yes)
            if (fit is CompanionRoles.Fit.No) { assertTrue(fit.reason.isNotBlank()); assertEquals(CompanionRoles.Fit.Yes, CompanionRoles.fit(path.draft(), fit.instead)) } else { val w = begin(path, role, CharacterGender.MALE, CharacterGender.FEMALE); assertTrue(w.officialAssignments.isEmpty()); assertNotNull(w.wish) } }
    }
}

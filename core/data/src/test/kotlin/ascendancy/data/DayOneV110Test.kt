package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The preview of the first day promises only what the campaign then does. Every role, every way to have met, several careers. */
class DayOneV110Test {
    private fun draft(path: LifePath, role: CompanionRole) = CompanionRoles.choose(path.draft().copy(name = "Ari Sol", companion = CompanionDraft(name = "Lina Vale", gender = "Weiblich", pronouns = "sie/ihr")), role)

    @Test fun thePreviewIsWhatHappens() {
        var checked = 0
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER, LifePath.CITIZEN, LifePath.CIS, LifePath.PADAWAN, LifePath.DELEGATE)) for (role in CompanionRole.entries) {
            val base = draft(path, role); if (CompanionRoles.fit(base, role) is CompanionRoles.Fit.No) continue
            val ways = DayOne.meetings(base); if (role != CompanionRole.NONE) assertTrue("$path $role", ways.isNotEmpty())
            if (role == CompanionRole.PADAWAN || role == CompanionRole.COMMANDER || role == CompanionRole.CAPTIVE) assertFalse("keine fertige Beziehung in einem Abhängigkeitsverhältnis", MeetingKind.EXISTING in ways)
            for (way in ways.ifEmpty { listOf(null) }) { val d = if (way == null) base else base.copy(companion = base.companion.copy(meeting = way)); checked++
                val p = checkNotNull(DayOne.of(d)) { "$path $role $way" }.named(d.companion.name, d.name); val w = OpeningScenario.create(d.commander()); val text = p.scenes.joinToString(" ") { it.title + " " + it.text }
                assertTrue(p.scenes.size in 2..4); assertTrue("$path $role $way: $text", DayOne.LAST !in text && "${DayOne.FIRST} " !in text && "Vorschau" !in text); assertTrue(p.scenes.all { it.text.isNotBlank() })
                val official = w.officialAssignments.any { it.companionId == Encounters.companion }; val first = w.servicePlan.firstDay != null
                assertEquals("$path $role $way: die Nachricht am ersten Tag", first && official, p.scenes[0].title.startsWith("Nachricht: ")); if (official) assertEquals(w.officialAssignments.first().notes, p.scenes[0].text)
                if (role != CompanionRole.NONE) { assertEquals("$path $role $way", Encounters.companion !in w.unmet, "Kontakte" in p.seen || "Personalakte" in p.seen); assertEquals(StaffDesk.staff(w).any { it.id == Encounters.companion }, "Stab" in p.seen) }
                if (role.official && CompanionRoles.fit(d, role) is CompanionRoles.Fit.Yes) assertTrue("$path $role $way: offiziell heißt ab dem ersten Tag", official && first)
            } }
        println("MESSWERT | ERSTER TAG | $checked Kombinationen aus Laufbahn, Rolle und Begegnung"); assertTrue("$checked", checked >= 60)
    }

    @Test fun namesAndPicturesDoNotRebuildThePreview() {
        val d = draft(LifePath.JEDI_GENERAL, CompanionRole.PADAWAN); assertEquals(DayOne.key(d), DayOne.key(d.copy(name = "Tove Lund", companion = d.companion.copy(name = "Mira Ost"))))
        assertNotEquals(DayOne.key(d), DayOne.key(CompanionRoles.choose(d, CompanionRole.COMMANDER)))
    }
}

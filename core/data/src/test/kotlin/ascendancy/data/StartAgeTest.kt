package ascendancy.data

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test

/** The chosen age reaches form, biography, start file and world from one value, and nothing is dated before it can have happened. */
class StartAgeTest {
    private fun own(track: OriginTrack, age: Int?) = OriginDraft(name = "Ari Sol", track = track, homeworldId = track.defaultHomeworld, catalog = 2, age = age)

    private fun check(draft: OriginDraft, age: Int) {
        val label = "${draft.template ?: draft.track} $age"
        assertNull(label, StartAge.problem(draft))
        val file = draft.startFile()
        assertEquals(label, age, file.chronologicalAge)
        val world = OpeningScenario.create(draft.commander())
        SaveCodec.validate(world)
        val loaded = SaveCodec.decode(SaveCodec.encode(world)).world
        for (w in listOf(world, loaded)) {
            assertEquals(label, age, w.player.age)
            assertEquals(label, age.toInt(), GalacticCalendar.age(w.player, w.hour))
            assertEquals(label, if (file.isClone) age * 2 else null, w.player.biologicalAge)
        }
        val years = world.player.biography.filter { it.ageLabel.isNotBlank() }.map { it.yearLabel.substringBefore(' ').toInt() to it.ageLabel.substringBefore(' ').toInt() }
        assertTrue("$label $years", years.size >= 4)
        assertTrue("$label $years", years.all { (year, then) -> year == 22 + age - then && then in 0..age })
        assertEquals("$label $years", years.map { it.first }.sortedDescending(), years.map { it.first })
        assertEquals("$label $years", 22, years.last().first)
    }

    @Test fun everyStoryAcceptsItsCareerRange() {
        for (path in LifePath.entries) {
            val limits = StartAge.limits(path.draft()).career
            for (age in listOf(limits.first, limits.first + 1, 23, (limits.first + limits.last) / 2, limits.last).filter { it in limits }.distinct())
                check(path.draft().copy(name = "Ari Sol", age = age), age)
        }
        for (track in OriginTrack.entries) {
            val limits = StartAge.limits(own(track, null)).career
            for (age in listOf(limits.first, 23, 41, limits.last).filter { it in limits }.distinct()) check(own(track, age), age)
        }
    }

    @Test fun youngLeadersKeepTheirPostAndGetNoBonus() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.COMMANDER)) {
            val usual = path.draft().copy(name = "Ari Sol")
            val young = usual.copy(age = 23)
            val old = usual.copy(age = 60)
            check(young, 23)
            val worlds = listOf(usual, young, old).map { OpeningScenario.create(it.commander()) }
            assertEquals(1, worlds.map { w -> w.appointmentsByPerson.getValue(w.playerId).map { it.positionId } }.distinct().size)
            assertEquals(1, worlds.map { it.player.skills }.distinct().size)
            assertEquals(worlds[0].player.condition, worlds[2].player.condition)
            assertTrue(worlds[1].player.condition.experience < worlds[0].player.condition.experience)
            assertTrue(worlds[1].player.biography.last().summary.contains("23 Jahren eine Ausnahme"))
            assertEquals(45, worlds[1].player.let { 22 + it.age })
        }
    }

    @Test fun suggestionStaysWhatItWas() {
        val ages = LifePath.entries.associateWith { StartAge.of(it.draft()) }
        assertEquals(listOf(36, 22, 10, 22, 20, 24, 23, 23, 46, 53, 34, 10, 24, 29), LifePath.entries.map { ages.getValue(it) })
        assertEquals(24, StartAge.of(own(OriginTrack.NAVY, null).copy(practice = 2)))
        assertEquals(30, StartAge.of(own(OriginTrack.NAVY, 30).copy(practice = 2)))
    }

    @Test fun unusualAgesAreExplainedAndBelongToTheSandbox() {
        fun problem(path: LifePath, age: Int, mode: GameMode = GameMode.CAREER) =
            StartAge.problem(path.draft().copy(age = age, mode = mode, rules = RuleProfile(mode)))
        // V0.4.3.1: non-clone paths allow ages 16..80 in Career and Sandbox; clones still keep biological Kamino range in Career
        for ((path, age) in listOf(LifePath.SUPREME to 16, LifePath.SUPREME to 23, LifePath.SECTOR to 16, LifePath.JEDI_GENERAL to 16, LifePath.PADAWAN to 50)) {
            assertNull("$path career $age", problem(path, age, GameMode.CAREER))
            check(path.draft().copy(name = "Ari Sol", age = age, mode = GameMode.CAREER, rules = RuleProfile(GameMode.CAREER)), age)
        }
        assertNotNull("TROOPER 12 career", problem(LifePath.TROOPER, 12, GameMode.CAREER))
        assertNull("TROOPER 12 sandbox", problem(LifePath.TROOPER, 12, GameMode.SANDBOX))
        check(LifePath.TROOPER.draft().copy(name = "Ari Sol", age = 12, mode = GameMode.SANDBOX, rules = RuleProfile(GameMode.SANDBOX)), 12)
        for ((path, age) in listOf(LifePath.TROOPER to 25, LifePath.TROOPER to 6, LifePath.CITIZEN to 15, LifePath.CITIZEN to 120, LifePath.JEDI_GENERAL to 2))
            for (mode in GameMode.entries) assertNotNull("$path $age $mode", problem(path, age, mode))
    }

    @Test fun changingTheAgeTouchesNothingElse() {
        var draft = own(OriginTrack.NAVY, null).copy(pronouns = "sie/ihr", gender = "weiblich", note = "Notiz", circle = CircleMode.PARTNER,
            companion = CompanionDraft(name = "Mira Vale"))
        for (index in 0 until 20) draft = draft.copy(choices = draft.choices + OriginsEngine.scenesFor(draft)[index].let { it.id to it.choices.last().id })
        val later = draft.copy(age = 48)
        assertEquals(OriginsEngine.scenesFor(draft).map { it.id to it.choices.map(OriginChoice::id) }, OriginsEngine.scenesFor(later).map { it.id to it.choices.map(OriginChoice::id) })
        assertEquals(draft.startFile().skills, later.startFile().skills)
        assertEquals(draft.startFile().flags, later.startFile().flags)
        assertEquals(draft, later.copy(age = null))
        check(later, 48)
    }
}

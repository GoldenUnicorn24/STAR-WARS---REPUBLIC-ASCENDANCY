package ascendancy.data

import ascendancy.model.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CharacterCreationPhase4Test {
    @Test
    fun ageSixteenIsAllowedAndAgeFifteenIsBlocked() {
        val padawan16 = LifePath.PADAWAN.draft().copy(name = "Leon Stark", age = 16)
        assertNull(StartAge.problem(padawan16))
        val world16 = OpeningScenario.create(padawan16.commander())
        assertEquals(16, world16.player.age)
        SaveCodec.validate(world16)

        val padawan15 = LifePath.PADAWAN.draft().copy(name = "Leon Stark", age = 15)
        assertNotNull(StartAge.problem(padawan15))

        val sandbox16 = LifePath.COMMANDER.draft().copy(name = "Leon Stark", age = 16, mode = GameMode.SANDBOX)
        assertNull(StartAge.problem(sandbox16))
    }

    @Test
    fun automaticGermanGrammarSupportsMaleAndFemaleWithoutSeparatePronounPicker() {
        assertEquals(CharacterGender.MALE, CharacterGrammar.fromGender("Männlich"))
        assertEquals(CharacterGender.FEMALE, CharacterGrammar.fromGender("Weiblich"))
        assertEquals("er", CharacterGrammar.subject(CharacterGender.MALE))
        assertEquals("sie", CharacterGrammar.subject(CharacterGender.FEMALE))
        assertEquals("ihm", CharacterGrammar.objectDat(CharacterGender.MALE))
        assertEquals("ihr", CharacterGrammar.objectDat(CharacterGender.FEMALE))
        assertEquals("Offizier", CharacterGrammar.title("Offizier", CharacterGender.MALE))
        assertEquals("Offizierin", CharacterGrammar.title("Offizier", CharacterGender.FEMALE))
        assertEquals("Kommandantin", CharacterGrammar.title("Kommandant", CharacterGender.FEMALE))
    }

    @Test
    fun voluntaryDayOneCompanionWithDirectAssignmentStartsMet() {
        val companion = CompanionDraft(
            name = "Ahsoka Tano",
            gender = CharacterGender.FEMALE.label,
            pronouns = CharacterGender.FEMALE.pronouns,
            age = 16,
            career = CompanionCareer.JEDI,
            rank = "rank.jedi.padawan",
            meeting = MeetingKind.FRIENDS,
            directAssignDayOne = true,
        )
        val draft = LifePath.JEDI_GENERAL.draft().copy(
            name = "Leon Stark",
            gender = CharacterGender.MALE.label,
            pronouns = CharacterGender.MALE.pronouns,
            circle = CircleMode.PARTNER,
            companion = companion,
        )
        assertTrue(Encounters.problems(draft).isEmpty())
        val world = OpeningScenario.create(draft.commander())
        val comp = world.peopleById[Encounters.companion]
        assertNotNull(comp)
        assertEquals(16, comp!!.age)
        assertEquals(EncounterPhase.MET, world.encounters.first { it.personId == Encounters.companion }.phase)
        SaveCodec.validate(world)
    }

    @Test
    fun legacySaveWithCustomPronounsStillLoadsCleanly() {
        val base = OpeningScenario.create(CommanderDraft("Ari Sol", EntityId("system.kuat"), 28, "dey/deren", gender = "divers"))
        val encoded = SaveCodec.encode(base)
        val decoded = SaveCodec.decode(encoded).world
        assertEquals("dey/deren", decoded.player.pronouns)
        assertEquals("divers", decoded.player.gender)
    }
}

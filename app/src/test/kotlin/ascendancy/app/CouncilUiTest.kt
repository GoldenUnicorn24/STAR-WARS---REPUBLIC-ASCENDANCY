package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.CouncilDesk
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun WorldState.needy(place: String) = copy(systems = systems.map { s -> if (s.id.value != "system.$place") s else s.copy(economy = s.economy!!.copy(stock = Resources(0, 30, 30), shortage = true)) })

/** Somebody without an office gets help for a world, by touch: petition, two talks, vote, work on site, result, call to the committee. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class PetitionUiTest : UiFlow(LifePath.CITIZEN, { it.needy("naboo") }) {
    @Test fun aPetitionFromTheFirstTapToTheCall() {
        enter(); tab("nav_MANAGE"); tap("manage_council"); tag("council_file"); shot("politik-01-ausschuss")
        reads("council_negotiate", "Verhandeln darf nur, wer im Ausschuss eine Stimme hat.")
        tap("council_propose"); tag("motion_planner"); tap("motion_place_system.naboo"); words("Volles Programm"); shot("politik-02-petition")
        tap("motion_confirm"); settle { world.council.motions.size == 1 }
        val m = world.council.motions.single(); assertEquals("system.naboo", m.placeId.value); assertEquals(5_000L, m.credits); assertTrue(m.petition)
        tap("motion_row"); tag("motion_forecast"); shot("politik-03-vorbereitung")
        for (member in world.council.members.filter { it.personId != m.sponsorId }.take(2)) { tap("stance_${member.focus.name}_${member.personId.value}"); tag("stance_open"); if (world.council.motions.single().talks.isEmpty()) shot("politik-04-gespraech"); tap("appeal_FACTS"); settle { world.council.motions.single().talks.any { it.personId == member.personId } }; tap("stance_${member.focus.name}_${member.personId.value}") }
        wait("motion_skip") { world.council.motions.single().step != MotionStep.PREPARING }
        assertEquals(MotionStep.RUNNING, world.council.motions.single().step); tag("motion_executor"); tap("motion_votes"); shot("politik-05-umsetzung")
        val before = world.system(m.placeId).economy!!.stock.alloy
        repeat(12) { if (world.council.motions.first { it.id == m.id }.step == MotionStep.RUNNING) { tap("motion_due"); settle { true } } }
        assertTrue(world.system(m.placeId).economy!!.stock.alloy > before); tag("motion_result").performScrollTo().assert(hasText(world.council.motions.first { it.id == m.id }.result, substring = true)); shot("politik-06-ergebnis")
        // Help that has worked opens the door. Nobody is appointed without having agreed.
        repeat(20) { if (world.council.offer == null) { val to = world.hour + 24; compose.runOnIdle { vm.skipTo(to) }; settle { true } } }
        assertEquals(CouncilSeat.ADVISER, world.council.offer); back(); tag("council_offer"); shot("politik-07-berufung"); assertEquals(CouncilSeat.NONE, world.council.seat)
        tap("council_accept"); settle { world.council.seat == CouncilSeat.ADVISER }; tag("council_file")
    }
}

/** A member negotiates: one offer that is refused, one that becomes an agreement after a counter-offer or at once. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class TreatyUiTest : UiFlow(LifePath.CITIZEN, { w -> w.copy(council = CouncilDesk.convene(w).council.copy(seat = CouncilSeat.MEMBER, influence = 44, passed = 4), people = w.people.map { if (it.id != w.playerId) it else it.copy(skills = CharacterSkills(it.skills.scores + mapOf(Skill.DIPLOMACY to 62, Skill.POLITICS to 60))) }) }) {
    private fun treaty() = world.council.treaties.last()
    @Test fun oneRefusalAndOneAgreement() {
        enter(); tab("nav_MANAGE"); tap("manage_council"); tap("council_negotiate"); tag("treaty_planner")
        words("Örtliche Waffenruhe"); words("90 Tage"); shot("diplomatie-01-waffenruhe"); tap("treaty_confirm"); settle { world.council.treaties.size == 1 }
        tap("treaty_row"); tag("treaty_file"); wait("treaty_skip") { treaty().step != TreatyStep.OFFERED }
        if (treaty().step == TreatyStep.COUNTER) { tag("treaty_counter"); shot("diplomatie-02-gegenangebot"); tap("treaty_INSIST"); settle { treaty().insisted }; wait("treaty_skip") { treaty().step != TreatyStep.OFFERED } }
        assertEquals("eine Absage ist ein Ergebnis", TreatyEnd.REFUSED, treaty().end); tag("treaty_result"); shot("diplomatie-03-absage")
        back(); tap("council_negotiate"); words("Handelsabkommen"); words("60 Tage"); shot("diplomatie-04-handel"); tap("treaty_confirm"); settle { world.council.treaties.size == 2 }
        compose.onAllNodes(hasTestTag("treaty_row")).onFirst().performScrollTo().performClick(); compose.waitForIdle(); tag("treaty_file"); assertTrue(treaty().open)
        wait("treaty_skip") { treaty().step != TreatyStep.OFFERED }
        if (treaty().step == TreatyStep.COUNTER) { tap("treaty_ACCEPT"); settle { treaty().step == TreatyStep.RATIFYING } }
        tap("motion_row"); tag("motion_file"); wait("motion_skip") { treaty().step != TreatyStep.RATIFYING }
        assertEquals("${world.council.motions.last()}", TreatyStep.ACTIVE, treaty().step); back(); tag("treaty_file"); shot("diplomatie-05-in-kraft")
        val day = treaty().nextHour!!; repeat(6) { if (world.hour < day) { compose.runOnIdle { vm.skipTo(day) }; settle { true } } }
        assertEquals(1, treaty().kept); tap("treaty_TERMINATE"); settle { !treaty().open }; assertEquals(TreatyEnd.TERMINATED, treaty().end)
    }
}

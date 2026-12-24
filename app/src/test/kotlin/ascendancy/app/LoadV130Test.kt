package ascendancy.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * How much the first page asks of somebody who has just arrived: what stands on the first screen, how long the page is, how many things can be touched.
 * The same file ran in a checkout of 1.2.0. Four situations: with a commander, with a Padawan, without any command, and a campaign that has been running for weeks.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
abstract class LoadV130(private val name: String, path: LifePath, prepare: (WorldState) -> WorldState = { it }) : UiFlow(path, prepare) {
    private fun visible(): Pair<Set<String>, Set<String>> { val texts = linkedSetOf<String>(); val keys = linkedSetOf<String>()
        fun all(n: androidx.compose.ui.semantics.SemanticsNode) { val b = n.boundsInRoot; val seen = b.height > 0 && b.top < 800 * 2 && b.bottom > 0
            if (seen) { n.config.getOrNull(SemanticsProperties.Text)?.forEach { texts += it.text }; if (n.config.contains(SemanticsActions.OnClick) && b.height >= n.size.height - 2) keys += "${n.config.getOrNull(SemanticsProperties.TestTag)}|${n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text}|${n.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()}" }
            n.children.forEach { all(it) } }
        all(compose.onAllNodesWithTag("campaign_list").onFirst().fetchSemanticsNode()); return texts to keys }

    @Test fun firstPage() {
        enter(); val texts = linkedSetOf<String>(); val keys = linkedSetOf<String>(); var screens = 1; val (t, k) = visible(); texts += t; keys += k; shot("last-$name-1")
        println("MESSWERT | LAST | ${BuildConfig.VERSION_NAME} | $name | erster Bildschirm | ${t.sumOf { it.split(' ').size }} Wörter | ${k.size} Tasten")
        var end = false
        while (!end && screens < 20) { val before = visible().first
            compose.onRoot().performTouchInput { down(Offset(width * 0.03f, height * 0.8f)); repeat(12) { moveTo(Offset(width * 0.03f, height * (0.8f - 0.055f * (it + 1)))) }; up() }; compose.waitForIdle(); idle()
            val (a, b) = visible(); if (a == before) end = true else { screens++; texts += a; keys += b; shot("last-$name-$screens") } }
        println("MESSWERT | LAST | ${BuildConfig.VERSION_NAME} | $name | ganze Seite | ${texts.sumOf { it.split(' ').size }} Wörter | ${keys.size} Tasten | $screens Bildschirme")
        println("MESSWERT | TASTEN | ${BuildConfig.VERSION_NAME} | $name | " + k.joinToString(" ; "))
    }
}
private fun beside(role: CompanionRole) = { _: WorldState -> val draft = CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), role).let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = "sie/ihr")) }; begun(CouncilDesk.convene(OpeningScenario.create(draft.commander()))) }
/** Since 1.3.0 a new career begins in guided play. Before, everybody was asked on the page. */
private fun begun(w: WorldState) = if (BuildConfig.VERSION_CODE >= 30) GuideDesk.choose(w, GuideMode.ON) else w
class LoadCommanderV130Test : LoadV130("commander", LifePath.JEDI_GENERAL, beside(CompanionRole.COMMANDER))
class LoadPadawanV130Test : LoadV130("padawan", LifePath.JEDI_GENERAL, beside(CompanionRole.PADAWAN))
class LoadCitizenV130Test : LoadV130("zivil", LifePath.CITIZEN, ::begun)
class LoadLongV130Test : LoadV130("fortgeschritten", LifePath.JEDI_GENERAL, { w -> var x = w; repeat(40) { x = Simulation.advance(x, 24, false).world }; x })

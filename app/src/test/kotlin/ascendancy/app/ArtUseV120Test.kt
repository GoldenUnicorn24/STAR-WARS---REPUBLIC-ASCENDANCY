package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.app.art.DrawnArt
import ascendancy.app.ui.hasFreighterLook
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The thirteen pictures of the art handoff on the pages they were made for. Not the register is asked, but what the page has really drawn. */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
abstract class ArtFlow(path: LifePath, prepare: (WorldState) -> WorldState) : UiFlow(path, prepare) {
    protected fun art() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(DrawnArt), useUnmergedTree = true).fetchSemanticsNodes().map { it.config[DrawnArt] }
    protected fun drawn(id: String, name: String) { val file = checkNotNull(vm.art.path(AssetId(id), "hero")) { "$id has no file" }
        runCatching { compose.waitUntil(20_000) { idle(); art().any { it == file } } }.onFailure { throw AssertionError("$id is not on the page, but ${art()}") }; repeat(12) { idle() }; shot("bild-$name"); println("MESSWERT | BILD | $id | $file | zu sehen auf $name") }
}
private val mira = Encounters.companion
private fun friendly(): WorldState {
    val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
    var w = CouncilDesk.convene(OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander()))
    w = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null, condition = it.condition.copy(stress = 10)) else it },
        accounts = w.accounts.map { if (it.id == w.player.accountId) it.copy(balance = it.balance.copy(credits = 5_000)) else it }, home = w.home.copy(moments = listOf(SharedMoment(0, mira, w.player.locationId, Leisure.MEAL, MomentMood.GOOD, "Ein guter Tisch am Fenster, keine Eile."))))
    return w
}

class HomeArtV120Test : ArtFlow(LifePath.JEDI_GENERAL, { friendly() }) {
    @Test fun roomFlatHouseAndAnEveningOut() {
        enter(); tab("nav_PROFILE"); tap("open_quarters"); tag("quarters"); drawn("scene.quarters-command", "unterkunft")
        for ((kind, id) in listOf(HomeKind.ROOM to "room", HomeKind.APARTMENT to "apartment", HomeKind.HOUSE to "house")) { if (!seen("home_${kind.name}")) tap("home_place"); tap("home_${kind.name}"); settle { world.home.residence?.kind == kind }; tag("quarters").performScrollTo(); drawn("scene.home-$id", "wohnen-$id") }
        tap("home_invite"); words("Mira Vale"); words(Leisure.MEAL.label); tag("invite_meal_art").performScrollTo(); drawn("scene.evening-out", "essen-einladung"); tap("home_invite")
        listedIn("moment_0"); drawn("scene.evening-out", "essen-erinnerung"); assertTrue("the face stays", compose.onAllNodes(hasAnyAncestor(hasTestTag("moment_0")) and SemanticsMatcher.keyIsDefined(DrawnArt), useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
    }
}
class SeparatistCouncilArtV120Test : ArtFlow(LifePath.CIS, { it }) { @Test fun council() { enter(); tab("nav_MANAGE"); tap("manage_council"); tag("council_file"); drawn("scene.council-separatist", "ausschuss-separatisten") } }
class NeutralCouncilArtV120Test : ArtFlow(LifePath.TRANSIT, { it }) { @Test fun council() { enter(); tab("nav_MANAGE"); tap("manage_council"); tag("council_file"); drawn("scene.council-neutral", "ausschuss-neutral") } }
class TreatyArtV120Test : ArtFlow(LifePath.CITIZEN, { w -> w.copy(council = CouncilDesk.convene(w).council.copy(seat = CouncilSeat.MEMBER, influence = 44, passed = 4)) }) {
    @Test fun treaty() { enter(); tab("nav_MANAGE"); tap("manage_council"); tap("council_negotiate"); tag("treaty_planner"); words("Handelsabkommen"); words("60 Tage"); tap("treaty_confirm"); settle { world.council.treaties.size == 1 }; tap("treaty_row"); tag("treaty_file"); drawn("scene.treaty", "abkommen") } }

private fun WorldState.told(kind: TaleKind, first: String): WorldState { val who = people.first { it.factionId == player.factionId && it.id != playerId && it.age >= 21 && !it.isClone && CanonRegister.forPerson(it.id) == null && it.id !in unmet && it.portrait != null }.id
    return copy(nextId = nextId + 1, visited = systems.associate { it.id to hour }, tales = listOf(Tale(EntityId("tale.run.$nextId"), kind, who, EntityId("system.naboo"), hour, "Ein Anlass aus der Prüfung.", first, hour, hour + 96, true))) }
abstract class TaleArt(private val kind: TaleKind, first: String, private val art: String) : ArtFlow(LifePath.CITIZEN, { it.told(kind, first) }) { @Test fun tale() { enter(); listed("tale_card"); tap("tale_open"); tag("tale_file"); drawn(art, "geschichte-${kind.name.lowercase()}") } }
class ArcArtV120Test : TaleArt(TaleKind.CORRIDOR, "reeder", "scene.tale-arc")
class PersonalArtV120Test : TaleArt(TaleKind.ABSENCE, "bescheid", "scene.tale-personal")
class SignalArtV120Test : TaleArt(TaleKind.SIGNAL, "ruf", "scene.tale-signal")

private fun WorldState.tasked(kind: BattleTaskKind): WorldState { val w = TestSpace.contact(this, 2, 1); val b = w.battles.first(); val home = w.player.locationId
    return w.copy(battles = w.battles.map { if (it.id == b.id) it.copy(task = BattleTask(kind, Resources(0, 80, 80), 4, home, b.systemId, 900)) else it }) }
abstract class BriefingArt(kind: BattleTaskKind, private val art: String, private val name: String) : ArtFlow(LifePath.JEDI_GENERAL, { it.tasked(kind) }) {
    @Test fun briefing() { enter(); val fleet = world.battles.first().id; tab("nav_MANAGE"); compose.onNode(hasText("Einsätze") and hasClickAction()).performClick(); compose.waitForIdle(); listed("battle_${fleet.value}"); tap("battle_${fleet.value}"); tap("battle_lead"); settle { vm.battle.value != null }
        tag("battle_briefing"); tag("briefing_task_art"); drawn(art, "briefing-$name"); tap("briefing_close")
        val s = vm.battle.value!!; val wards = s.units.filter { it.ward }; assertEquals("an evacuation counts its transports on the ground", if (s.task!!.kind == BattleTaskKind.HOLD) 0 else 4, wards.size); assertTrue("cargo has its own look, warships keep theirs", wards.all(::hasFreighterLook) && s.units.filter { !it.ward }.none(::hasFreighterLook)); assertTrue(wards.all { it.classId.value == "hull.cr90" })
        repeat(20) { idle(); Thread.sleep(20) }; shot("bild-gefecht-$name") }
}
class ConvoyArtV120Test : BriefingArt(BattleTaskKind.CONVOY, "scene.convoy", "konvoi")
class InterceptArtV120Test : BriefingArt(BattleTaskKind.INTERCEPT, "scene.convoy", "abfangen")
class DepotArtV120Test : BriefingArt(BattleTaskKind.HOLD, "scene.depot", "depot")

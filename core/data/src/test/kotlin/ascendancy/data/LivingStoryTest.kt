package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** Fronts, assignments that come from the real situation, the personal chronicle, and nobody in two places. */
class LivingStoryTest {
    private val buildup = RuleProfile().funded(Funding.BUILDUP)
    private fun start(path: LifePath, seed: Long = OpeningScenario.SEED) = OpeningScenario.create(path.draft().copy(name = "Ari Sol", rules = buildup).commander(), seed)
    private fun WorldState.next() = Simulation.advance(this, 24, false).world

    @Test fun theSituationIsTheRealOne() {
        val kinds = mutableMapOf<FrontDesk.Kind, Int>(); var reliefs = 0; var helpers = 0
        for (seed in listOf(OpeningScenario.SEED, 4_711L)) {
            var w = start(LifePath.COMMANDER, seed)
            repeat(120) {
                w = w.next(); val side = w.player.factionId; val spots = FrontDesk.of(w)
                assertEquals(spots, FrontDesk.of(w))
                for (s in spots) {
                    kinds.merge(s.kind, 1, Int::plus); if (s.relief != null) reliefs++; helpers += s.help.size
                    assertTrue(s.facts.isNotEmpty() && s.facts.none { it.isBlank() || "null" in it })
                    when (s.kind) {
                        FrontDesk.Kind.THREAT -> assertTrue(w.system(s.system).controllerId == side && (s.system in w.blockades || w.fleets.any { it.systemId == s.system && it.voyage == null && it.factionId != side && w.warships(it.id).isNotEmpty() } || w.groundOperations.any { it.systemId == s.system }))
                        FrontDesk.Kind.ROUTE -> assertTrue(w.routes.any { setOf(it.from, it.to) == setOf(s.system, s.other) })
                        FrontDesk.Kind.REBUILD -> assertNotNull(w.system(s.system).economy?.rebuild)
                        FrontDesk.Kind.WEAK -> assertTrue(SystemControl.of(w, s.system).let { it.squads < it.wanted })
                        FrontDesk.Kind.OFFENSIVE -> assertTrue(w.commands.any { it.campaign?.target == s.system })
                    }
                    for (h in s.help) assertTrue(w.fleetsById.getValue(h.fleet).let { it.factionId == side && it.voyage == null && it.systemId != s.system })
                }
                // Every cut off world of the own side is on the list.
                assertTrue(w.blockades.keys.filter { w.system(it).controllerId == side }.all { id -> spots.any { it.kind == FrontDesk.Kind.THREAT && it.system == id } })
            }
        }
        println("MESSWERT | LAGE | 240 Tage | $kinds | Entsatz $reliefs | mögliche Hilfe $helpers")
        assertTrue("$kinds", kinds.keys.containsAll(listOf(FrontDesk.Kind.THREAT, FrontDesk.Kind.OFFENSIVE, FrontDesk.Kind.REBUILD)) && reliefs > 0 && helpers > 0)
        assertTrue(FrontDesk.of(w = start(LifePath.CITIZEN), side = EntityId("faction.neutral")).isEmpty())
    }

    @Test fun nobodyIsInTwoPlacesAndTheStoryIsTrue() {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.CITIZEN)) {
            var w = start(path); val old = w.story.entries.size; var made = 0
            repeat(180) {
                w = w.next()
                val fleets = w.fleetsById
                for (p in w.people) {
                    val journey = w.journeys.filter { it.personId == p.id }; assertTrue(p.name, journey.size <= 1)
                    p.aboard?.let { f -> fleets[f]?.let { if (it.voyage == null && journey.isEmpty()) assertEquals(p.name, it.systemId, p.locationId) } }
                }
                // The player makes appointments with everybody who answers. They never overlap at different places.
                if (it % 6 == 0) for (chat in w.chats.filter { c -> c.kind == ChatKind.DIRECT }.take(4)) { (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.date-$it-${chat.id}"), w.playerId, chat.id, "Hast du morgen Abend Zeit für mich?")) as? OrderResult.Applied)?.let { r -> w = r.world } }
                for (chat in w.chats) chat.messages.filter { m -> m.proposal?.state == ProposalState.OPEN && m.proposal?.kind == ProposalKind.MEETING }.forEach { m -> (Simulation.dispatch(w, SocietyOrder.Decide(EntityId("cmd.yes-${m.id}"), w.playerId, chat.id, m.id, true)) as? OrderResult.Applied)?.let { r -> w = r.world } }
                made = maxOf(made, w.rendezvous.size)
                for (a in w.rendezvous) for (b in w.rendezvous) if (a.id != b.id && a.systemId != b.systemId) assertTrue("${a.hour} ${b.hour}", kotlin.math.abs(a.hour - b.hour) >= 2)
                assertEquals("read once", w.story.entries.size, w.story.entries.map { it.key }.toSet().size)
            }
            SaveCodec.validate(w); assertEquals(w, SaveCodec.decode(SaveCodec.encode(w)).world)
            assertTrue(w.story.entries.size > old)
            for (e in w.story.entries.filter { it.source != null }) assertTrue(e.title, w.chronicle.searchable().any { it.id == e.source } || w.battleReports.any { it.id == e.source } || w.groundReports.any { it.id == e.source })
            println("MESSWERT | PERSÖNLICHE CHRONIK | $path | ${w.story.entries.size} Einträge, höchstens $made Verabredungen zugleich | " + w.story.entries.joinToString(" | ") { "Tag ${it.hour / 24} ${it.title}" }.take(900))
        }
    }

    @Test fun friendshipPartingAndReunionAreRemembered() {
        var w = start(LifePath.JEDI_GENERAL).next()
        val friend = w.relationships.first { it.from == w.playerId && it.to !in w.hidden && it.types.none { t -> t in setOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE) } }.to
        fun type(vararg t: RelationshipType) { w = w.copy(relationships = w.relationships.map { if (it.from == w.playerId && it.to == friend) it.copy(types = t.toSet()) else it }) }
        fun at(place: EntityId) { w = w.copy(people = w.people.map { if (it.id == friend) it.copy(locationId = place, aboard = null) else it }, journeys = w.journeys.filterNot { it.personId == friend }) }
        val name = w.peopleById.getValue(friend).name
        type(RelationshipType.FRIEND); at(w.player.locationId); w = StoryDesk.day(w)
        assertEquals(1, w.story.entries.count { it.title == "Freundschaft mit $name" })
        w = StoryDesk.day(w.copy(hour = w.hour + 24)); assertEquals(1, w.story.entries.count { it.title == "Freundschaft mit $name" })
        at(w.systems.first { it.id != w.player.locationId }.id); w = StoryDesk.day(w.copy(hour = w.hour + 40 * 24))
        assertTrue(w.story.entries.none { it.kind == StoryKind.REUNION && friend in it.people })
        at(w.player.locationId); w = StoryDesk.day(w.copy(hour = w.hour + 24))
        assertTrue(w.story.entries.single { it.kind == StoryKind.REUNION && friend in it.people }.text.startsWith("Nach 41 Tagen"))
    }

    @Test fun assignmentsFollowTheSituation() {
        val titles = mutableMapOf<String, Int>()
        for (seed in listOf(OpeningScenario.SEED, 90_210L)) {
            var w = start(LifePath.COMMANDER, seed); w = w.copy(service = w.service.copy(successes = 4, passed = setOf(DutyKind.TRAINING, DutyKind.AUDIT, DutyKind.MEDIATION), serial = 9))
            repeat(120) { day -> w = w.next().let { it.copy(service = it.service.copy(active = null, available = 0, serial = 9L + day)) }
                for (d in DutyDesk.offers(w)) { titles.merge(d.title.substringBefore(" nach ").substringBefore(" für ").substringBefore(" · ").substringBefore(" auf "), 1, Int::plus)
                    if (d.title.startsWith("Entsatz")) assertTrue(w.system(d.system).controllerId == w.player.factionId && d.system in FrontDesk.of(w).filter { it.kind == FrontDesk.Kind.THREAT }.map { it.system })
                    if (d.title.startsWith("Hilfsgüter") || d.title.startsWith("Kriegsschäden")) assertNotNull(w.system(d.system).economy?.rebuild) } }
        }
        println("MESSWERT | AUFTRÄGE | $titles")
        assertTrue("$titles", titles.size >= 6)
    }
}

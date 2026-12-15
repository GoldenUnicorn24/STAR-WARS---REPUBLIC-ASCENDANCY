package ascendancy.data

import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * V0.3.2 Galaxy Demographics & Lore Verification Suite.
 * Verifies all 71 systems, 145 celestial bodies, Coruscant 1 Bio. Legends ref,
 * gas giant vs. moon separation, no double counting, stars = 0, unknown != 0,
 * 64-bit overflow protection, Format 5->6 idempotent migration, and JSON catalog parity.
 */
class GalaxyDemographicsTest {

    private fun freshWorld(): WorldState = OpeningScenario.create(
        CommanderDraft("Demografie-Prüfung", EntityId("system.coruscant"), 32, "sie/ihr"),
    )

    @Test
    fun all71SystemsAnd145BodiesHaveResearched22BbyDemographics() {
        val world = freshWorld()
        assertEquals(71, world.systems.size)
        assertEquals(145, world.bodies.size) // 69 stars + 69 planets + 5 moons + 1 asteroid belt + 1 station

        // Coruscant = 1 Bio. (1.000.000.000.000) Legends reference, NOT 23/24 million
        val coruscant = world.system(EntityId("system.coruscant"))
        val coruscantPop = checkNotNull(coruscant.economy).population
        assertTrue(coruscantPop.known)
        assertEquals(1_000_000_000_000L, coruscantPop.total)
        assertEquals("1 Bio.", GalaxyDemographics.formatCompact(coruscantPop))
        assertEquals("1.000.000.000.000", GalaxyDemographics.formatExact(coruscantPop))

        // Stars are ALWAYS uninhabited (population = 0)
        val stars = world.bodies.filter { it.kind == BodyKind.STAR }
        assertEquals(69, stars.size)
        assertTrue(stars.all { it.population == 0L && !it.inhabited })

        // Gas giants separated from moons
        val yavin = world.bodies.single { it.id == EntityId("body.yavin") }
        val yavin4 = world.bodies.single { it.id == EntityId("body.yavin-iv") }
        assertEquals(0L, yavin.population)
        assertEquals(0L, yavin4.population)
        assertEquals(0L, checkNotNull(world.system(EntityId("system.yavin")).economy).population.total)

        val endor = world.bodies.single { it.id == EntityId("body.endor") }
        val forestMoon = world.bodies.single { it.id == EntityId("body.forest-moon") }
        assertEquals(0L, endor.population)
        assertEquals(30_000_000L, forestMoon.population)
        assertEquals(30_000_000L, checkNotNull(world.system(EntityId("system.endor")).economy).population.total)

        // Nal Hutta + Nar Shaddaa = 7 Mrd. + 85 Mrd. = 92 Mrd. without double counting
        val nalHutta = world.bodies.single { it.id == EntityId("body.nal-hutta") }
        val narShaddaa = world.bodies.single { it.id == EntityId("body.nar-shaddaa") }
        assertEquals(7_000_000_000L, nalHutta.population)
        assertEquals(85_000_000_000L, narShaddaa.population)
        assertEquals(92_000_000_000L, checkNotNull(world.system(EntityId("system.nal-hutta")).economy).population.total)
        assertEquals("92 Mrd.", GalaxyDemographics.formatCompact(checkNotNull(world.system(EntityId("system.nal-hutta")).economy).population))

        // Roche asteroid colony & Polis Massa station modeled as ASTEROID_BELT and STATION
        val roche = world.bodies.single { it.id == EntityId("body.roche-asteroids") }
        val polis = world.bodies.single { it.id == EntityId("body.polis-massa-station") }
        assertEquals(BodyKind.ASTEROID_BELT, roche.kind)
        assertEquals(BodyKind.STATION, polis.kind)
        assertTrue(roche.inhabited && (roche.population ?: 0L) > 0L)
        assertTrue(polis.inhabited && (polis.population ?: 0L) > 0L)

        // Uninhabited worlds explicitly 0 (Unbewohnt)
        for (id in listOf("system.ilum", "system.hoth", "system.atollon")) {
            val pop = checkNotNull(world.system(EntityId(id)).economy).population
            assertTrue(pop.known)
            assertEquals(0L, pop.total)
            assertEquals("Unbewohnt", GalaxyDemographics.formatCompact(pop))
        }

        // Unknown world (Tython) is NEVER disguised as 0
        val tythonPop = checkNotNull(world.system(EntityId("system.tython")).economy).population
        val tythonBody = world.bodies.single { it.id == EntityId("body.tython") }
        assertFalse(tythonPop.known)
        assertNull(tythonBody.population)
        assertEquals("Unbekannt", GalaxyDemographics.formatCompact(tythonPop))
        assertEquals("Unbekannt", GalaxyDemographics.formatExact(tythonPop))

        // Every single system is covered in GalaxyDemographics
        for (sys in world.systems) {
            assertTrue("Missing demographic entry for ${sys.id.value}", GalaxyDemographics.forSystem(sys.id).isNotEmpty())
        }
    }

    @Test
    fun int64OverflowProtectionRejectsOverflowingPopulation() {
        val huge = Population(Long.MAX_VALUE - 10L, 100L, 0L, known = true)
        var threw = false
        try {
            huge.total
        } catch (_: ArithmeticException) {
            threw = true
        }
        assertTrue("64-bit population sum must throw ArithmeticException on overflow", threw)
    }

    @Test
    fun legacyFormat5SaveNormalizesDemographicsIdempotentlyWithoutAlteringBalanceOrCareer() {
        val base = freshWorld()
        // Simulate old Format 5 placeholder population on Coruscant (23.5 Mio.) and missing station/asteroid bodies
        val legacyWorld = base.copy(
            systems = base.systems.map { s ->
                if (s.id == EntityId("system.coruscant")) {
                    s.copy(
                        economy = checkNotNull(s.economy).copy(
                            population = Population(23_520_000L, 4_900_000L, 245_000L, known = true),
                            demographicsVersion = 0,
                        ),
                    )
                } else s.copy(economy = s.economy?.copy(demographicsVersion = 0))
            },
            bodies = base.bodies.filterNot {
                it.id.value in setOf("body.roche-asteroids", "body.polis-massa-station")
            },
        )
        val testJson = kotlinx.serialization.json.Json { encodeDefaults = true }
        val payload = testJson.encodeToString(WorldState.serializer(), legacyWorld)
        val legacyBytes = testJson
            .encodeToString(SaveCodec.Envelope.serializer(), SaveCodec.Envelope(5, SaveCodec.digest(payload), payload))
            .encodeToByteArray()

        val upgraded = SaveCodec.decode(legacyBytes)
        assertTrue(upgraded.needsBackup)
        assertEquals(1_000_000_000_000L, checkNotNull(upgraded.world.system(EntityId("system.coruscant")).economy).population.total)
        assertEquals(145, upgraded.world.bodies.size)
        // Balance, fleets, and career completely untouched
        assertEquals(legacyWorld.account.balance, upgraded.world.account.balance)
        assertEquals(legacyWorld.fleets.size, upgraded.world.fleets.size)
        assertEquals(legacyWorld.appointments, upgraded.world.appointments)

        // Second load of Format 6 save is strictly idempotent
        val second = SaveCodec.decode(SaveCodec.encode(upgraded.world))
        assertFalse(second.needsBackup)
        assertEquals(upgraded.world, second.world)
    }

    @Test
    fun offlineDemographicsJsonCatalogExistsAndMatchesRuntimeCount() {
        val candidates = listOf(
            File("app/src/main/assets/data/galaxy_demographics.json"),
            File("../app/src/main/assets/data/galaxy_demographics.json"),
            File("../../app/src/main/assets/data/galaxy_demographics.json"),
        )
        val file = candidates.firstOrNull { it.isFile }
        assertNotNull("Offline galaxy_demographics.json catalog must exist", file)
        val text = checkNotNull(file).readText()
        assertTrue(text.contains("\"systemCount\": 71"))
        assertTrue(text.contains("\"bodyEntryCount\": ${GalaxyDemographics.bodies.size}"))
        assertTrue(text.contains("\"id\": \"body.coruscant\""))
        assertTrue(text.contains("1000000000000"))
    }
}

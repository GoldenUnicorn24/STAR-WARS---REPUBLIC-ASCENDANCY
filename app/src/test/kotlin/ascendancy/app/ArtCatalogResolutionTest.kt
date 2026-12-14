package ascendancy.app

import ascendancy.app.art.ArtCatalog
import ascendancy.model.Allegiance
import ascendancy.model.AssetId
import ascendancy.model.EntityId
import ascendancy.model.Person
import ascendancy.model.ServiceTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArtCatalogResolutionTest {

    private val sampleManifest = """
        {
          "schema": 1,
          "entries": [
            {"id":"portrait.vey","type":"portrait","variant":"thumbnail","path":"portraits/vey-thumbnail.webp","width":512,"height":512,"bytes":1234,"sha256":"a","source":"test","license":"test","status":"reviewed"},
            {"id":"portrait.pool.navy.female.01","type":"portrait","variant":"thumbnail","path":"portraits/pool/navy.female.01-thumbnail.webp","width":512,"height":512,"bytes":1234,"sha256":"b","source":"test","license":"test","status":"reviewed"},
            {"id":"portrait.pool.navy.female.02","type":"portrait","variant":"thumbnail","path":"portraits/pool/navy.female.02-thumbnail.webp","width":512,"height":512,"bytes":1234,"sha256":"c","source":"test","license":"test","status":"reviewed"},
            {"id":"portrait.pool.navy.male.01","type":"portrait","variant":"thumbnail","path":"portraits/pool/navy.male.01-thumbnail.webp","width":512,"height":512,"bytes":1234,"sha256":"d","source":"test","license":"test","status":"reviewed"},
            {"id":"org.navy","type":"organization","variant":"emblem","path":"organizations/navy-emblem.webp","width":512,"height":512,"bytes":1234,"sha256":"e","source":"test","license":"test","status":"reviewed"},
            {"id":"org.pool.01","type":"organization","variant":"emblem","path":"organizations/pool.01-emblem.webp","width":512,"height":512,"bytes":1234,"sha256":"f","source":"test","license":"test","status":"reviewed"},
            {"id":"system.kamino","type":"planet","variant":"hero","path":"systems/kamino-hero.webp","width":1600,"height":900,"bytes":1234,"sha256":"g","source":"test","license":"test","status":"reviewed"},
            {"id":"portrait.tal","type":"portrait","variant":"thumbnail","source":"pending","license":"pending","status":"pending"}
          ]
        }
    """.trimIndent()

    @Test
    fun resolvesNamedPortraitBeforePoolAndIgnoresPending() {
        val catalog = ArtCatalog.fromManifestJson(sampleManifest)
        val vey = Person(
            id = EntityId("person.vey"),
            name = "Ilyra Vey",
            origin = EntityId("system.anaxes"),
            age = 46,
            pronouns = "sie/ihr",
            duty = "Flottenleitung",
            factionId = EntityId("faction.republic"),
        )
        val resolved = catalog.resolvePortrait(vey, Allegiance.REPUBLIC, ServiceTrack.NAVY)
        assertNotNull(resolved)
        assertEquals(AssetId("portrait.vey"), resolved!!.id)
        assertEquals("thumbnail", resolved.variant)
        assertNull(catalog.path(AssetId("portrait.tal"), "thumbnail"))
    }

    @Test
    fun resolvesDeterministicStablePortraitPoolForRosterNpcs() {
        val catalog = ArtCatalog.fromManifestJson(sampleManifest)
        val officerFemale = Person(
            id = EntityId("person.roster-42"),
            name = "Kera Sol",
            origin = EntityId("system.coruscant"),
            age = 31,
            pronouns = "sie/ihr",
            duty = "Stabsoffizierin",
            factionId = EntityId("faction.republic"),
        )
        val first = catalog.resolvePortrait(officerFemale, Allegiance.REPUBLIC, ServiceTrack.NAVY)
        val second = catalog.resolvePortrait(officerFemale, Allegiance.REPUBLIC, ServiceTrack.NAVY)
        assertNotNull(first)
        assertEquals(first, second)
        assertTrue(first!!.id.value.startsWith("portrait.pool.navy.female."))

        val officerMale = officerFemale.copy(id = EntityId("person.roster-43"), pronouns = "er/ihm")
        val maleResolved = catalog.resolvePortrait(officerMale, Allegiance.REPUBLIC, ServiceTrack.NAVY)
        assertEquals(AssetId("portrait.pool.navy.male.01"), maleResolved?.id)
    }

    @Test
    fun resolvesOrganizationEmblemsCustomOrgPoolAndPlanets() {
        val catalog = ArtCatalog.fromManifestJson(sampleManifest)
        val navy = catalog.resolveOrganization(EntityId("org.navy"), variant = "emblem")
        assertEquals(AssetId("org.navy"), navy?.id)

        val custom = catalog.resolveOrganization(EntityId("org.custom.run.99"), variant = "emblem")
        assertEquals(AssetId("org.pool.01"), custom?.id)

        val kamino = catalog.resolvePlanet(EntityId("system.kamino"))
        assertEquals(AssetId("system.kamino"), kamino?.id)
    }

    @Test
    fun loadsRealV022RuntimeManifestWith88ReviewedAssets() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val json = ctx.assets.open("art/manifest.json").bufferedReader().use { it.readText() }
        val catalog = ArtCatalog.fromManifestJson(json)
        assertEquals(88, catalog.count())
        assertEquals(28, catalog.countByType("portrait"))
        assertEquals(56, catalog.countByType("ship"))
        assertEquals(3, catalog.countByType("planet"))
        assertEquals(15, catalog.distinctIdsByType("ship"))

        val world = ascendancy.model.OpeningScenario.create(
            ascendancy.model.CommanderDraft(
                name = "Ari Sol",
                origin = EntityId("system.coruscant"),
                age = 34,
                pronouns = "",
            ),
        )
        // Every single NPC in the living galaxy resolves to a real portrait (named or deterministic pool)
        for (person in world.people) {
            if (person.id == world.playerId) continue
            val alg = world.factions.first { it.id == person.factionId }.allegiance
            val track = world.membershipsByPerson[person.id].orEmpty().firstOrNull()?.let { world.ranksById[it.rankId]?.track }
            val resolved = catalog.resolvePortrait(person, alg, track)
            assertNotNull("Expected reviewed portrait for ${person.id.value} (${person.name})", resolved)
        }
        // Verify active V0.2.2 shipyard hulls remain strictly the 3 playable Republic classes (not V0.3 prep assets)
        assertEquals(3, world.hulls.size)
    }
}

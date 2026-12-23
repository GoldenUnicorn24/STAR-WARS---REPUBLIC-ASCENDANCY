package ascendancy.app

import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.CharacterIdentityResolver
import ascendancy.app.ui.brief
import ascendancy.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ArtCatalogResolutionTest {

    private val start = OpeningScenario.create(CommanderDraft("Ari Sol", EntityId("system.naboo"), 28, ""))

    private fun ArtCatalog.resolvePortrait(person: Person, allegiance: Allegiance, track: ServiceTrack?): ascendancy.app.art.ResolvedArt? {
        val assigned = person.copy(portrait = PortraitAssignments.initial(person, allegiance, track))
        val world = start.copy(people = listOf(start.player, assigned))
        return CharacterIdentityResolver.resolve(world, person.id, this)?.art
    }

    @Test
    fun playerNeverUsesAssetsEvenWithSameIdAndNameAcrossCampaigns() {
        val catalog = ArtCatalog.fromManifestJson(sampleManifest)
        val id = EntityId("person.vey")
        val world = start.copy(playerId = id)
        for (upload in listOf(null, CommanderPortrait("one"), CommanderPortrait("two"), null)) {
            val result = checkNotNull(CharacterIdentityResolver.resolve(world.copy(portrait = upload), id, catalog))
            assertNull(result.art)
            assertEquals(upload, result.upload)
        }
        assertNull(CharacterIdentityResolver.resolve(world, EntityId("person.unknown"), catalog))
    }

    @Test
    fun missingAssetNeverFallsThroughAndNewPoolMembersDoNotReplaceAnAssignment() {
        val id = EntityId("person.roster-42")
        val original = start.peopleById.getValue(id)
        val fixed = AssetId("portrait.pool.navy.female.02")
        val person = original.copy(portrait = fixed, duty = "Leitung", factionId = EntityId("faction.cis"))
        val world = start.copy(people = listOf(start.player, person), memberships = emptyList())
        val expanded = sampleManifest.replace("portrait.vey", "portrait.pool.navy.female.03")
        for (manifest in listOf(sampleManifest, expanded)) {
            val catalog = ArtCatalog.fromManifestJson(manifest)
            assertEquals(fixed, CharacterIdentityResolver.resolve(world, id, catalog, true)?.art?.id)
        }
        val missing = ArtCatalog.fromManifestJson(sampleManifest.replace(fixed.value, "portrait.removed"))
        assertNull(CharacterIdentityResolver.resolve(world, id, missing)?.art)
        assertEquals(fixed, world.peopleById.getValue(id).portrait)
    }

    @Test
    fun movementReportsDoNotPromoteTheFirstShipCaptainToFleetCommander() {
        val fleet = start.fleet(EntityId("fleet.first"))
        val report = Dispatch(EntityId("dispatch.test"), 0L, DispatchKind.DEPARTURE, fleet.id, fleet.systemId)
        for (ships in listOf(start.ships, start.ships.reversed(), emptyList())) {
            assertEquals(start.playerId, start.copy(ships = ships).brief(report).senderId)
        }
        assertNull(start.copy(appointments = emptyList()).brief(report).senderId)
    }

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
        val fullCatalog = ArtCatalog.fromManifestJson(sampleManifest.replace("portrait.vey", "portrait.pool.navy.female.03").replace("portrait.tal", "portrait.unused"))
        val first = fullCatalog.resolvePortrait(officerFemale, Allegiance.REPUBLIC, ServiceTrack.NAVY)
        val second = fullCatalog.resolvePortrait(officerFemale, Allegiance.REPUBLIC, ServiceTrack.NAVY)
        assertNotNull(first)
        assertEquals(first, second)
        assertTrue(first!!.id.value.startsWith("portrait.pool.navy.female."))

        val officerMale = officerFemale.copy(id = EntityId("person.roster-43"), pronouns = "er/ihm")
        val maleId = checkNotNull(PortraitAssignments.initial(officerMale, Allegiance.REPUBLIC, ServiceTrack.NAVY))
        assertTrue(maleId.value.startsWith("portrait.pool.navy.male."))
        val maleResolved = catalog.resolvePortrait(officerMale.copy(portrait = AssetId("portrait.pool.navy.male.01")), Allegiance.REPUBLIC, ServiceTrack.NAVY)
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
    fun v110ArtHandoffContainsAllNewScenesAndDistinctFreighterSprite() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val catalog = ArtCatalog.fromManifestJson(ctx.assets.open("art/manifest.json").bufferedReader().use { it.readText() })
        val scenes = listOf("council-separatist", "council-neutral", "treaty", "tale-arc", "tale-personal", "tale-signal",
            "home-room", "home-apartment", "home-house", "evening-out", "convoy", "depot")
        for (scene in scenes) {
            val meta = checkNotNull(catalog.meta(AssetId("scene.$scene"), "hero"))
            assertEquals(1600, meta.width)
            assertEquals(900, meta.height)
        }
        val classId = EntityId("hull.cr90")
        val freighter = ascendancy.app.battle.SpriteCatalog.visualClass(classId, true)
        val regular = ascendancy.app.battle.SpriteCatalog.visualClass(classId, false)
        assertEquals(classId, regular)
        assertEquals(AssetId("ship.freighter"), ascendancy.app.battle.SpriteCatalog.asset(freighter))
        assertEquals(AssetId("ship.cr90"), ascendancy.app.battle.SpriteCatalog.asset(regular))
        assertEquals("art/ships/freighter-tactical.webp", ascendancy.app.battle.SpriteCatalog.path(catalog, freighter))
        assertEquals("art/ships/cr90-tactical.webp", ascendancy.app.battle.SpriteCatalog.path(catalog, regular))
        assertEquals("scene.convoy", ascendancy.app.ui.taskScene(BattleTaskKind.CONVOY))
        assertEquals("scene.convoy", ascendancy.app.ui.taskScene(BattleTaskKind.INTERCEPT))
        assertEquals("scene.depot", ascendancy.app.ui.taskScene(BattleTaskKind.HOLD))
    }

    @Test
    fun loadsRealV031RuntimeManifestAndResolvesMoonsUnitsAndOrganizations() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val json = ctx.assets.open("art/manifest.json").bufferedReader().use { it.readText() }
        val catalog = ArtCatalog.fromManifestJson(json)
        assertTrue("Expected at least 194 reviewed runtime assets, got ${catalog.count()}", catalog.count() >= 194)
        // 55 in 0.8.0, then 40 more from the two art branches of 22 December.
        assertEquals(95, catalog.countByType("portrait"))
        assertTrue(catalog.countByType("ship") >= 62)
        assertTrue(catalog.distinctIdsByType("ship") >= 17)
        assertTrue(catalog.countByType("planet") >= 67)
        assertTrue(catalog.countByType("organization") >= 23)
        assertTrue(catalog.countByType("unit") >= 13)

        val world = ascendancy.model.OpeningScenario.create(
            ascendancy.model.CommanderDraft(
                name = "Ari Sol",
                origin = EntityId("system.coruscant"),
                age = 34,
                pronouns = "",
            ),
        )
        // Confirm that the runtime renders the assigned portraits and keeps generic likenesses out of canon profiles.
        for (person in world.people) {
            val result = checkNotNull(CharacterIdentityResolver.resolve(world, person.id, catalog))
            if (person.id == world.playerId) {
                assertNull(result.art)
                assertNull(result.upload)
                continue
            }
            val resolved = result.art
            if (CanonRegister.forPerson(person.id) != null && (person.portrait == null || person.portrait?.value?.startsWith("portrait.pool.") == true)) {
                assertNull("Generic portrait on canon profile ${person.id.value}", resolved)
                continue
            }
            assertEquals(person.portrait, resolved?.id)
            assertNotNull("Expected reviewed portrait for ${person.id.value} (${person.name})", resolved)
        }
        assertEquals(10, world.hulls.size)
        assertTrue(world.hulls.all { catalog.path(it.artwork, "hero") != null })
        assertTrue(world.hulls.all { catalog.path(it.artwork, "cutout") != null })
        assertTrue(world.hulls.all { catalog.path(it.artwork, "thumbnail") != null })
        assertTrue(world.hulls.all { catalog.path(it.artwork, "tactical") != null })

        // Real moon resolution by body.id: Yavin 4 resolves to body.yavin-iv; undelivered moons NEVER fall back to parent planet!
        val yavinMoon = world.bodies.single { it.id == EntityId("body.yavin-iv") }
        assertEquals(AssetId("body.yavin-iv"), catalog.resolveBody(yavinMoon)?.id)
        val narShaddaa = world.bodies.single { it.id == EntityId("body.nar-shaddaa") }
        assertEquals(AssetId("body.nar-shaddaa"), catalog.resolveBody(narShaddaa)?.id)
        val undeliveredMoon = narShaddaa.copy(id = EntityId("body.undelivered-test-moon"))
        assertNull("Undelivered moon must not fall back to parent planet hero", catalog.resolveBody(undeliveredMoon))
        val kuatPlanet = world.bodies.single { it.id == EntityId("body.kuat") }
        assertEquals(AssetId("system.kuat"), catalog.resolveBody(kuatPlanet)?.id)

        // All 14 base organizations resolve to real reviewed WebP emblems
        for (org in world.organizations) {
            val emblem = catalog.resolveOrganization(org.id, org.artwork, variant = "emblem")
            assertNotNull("Expected reviewed WebP emblem for ${org.id.value}", emblem)
        }
        // Core 7 organizations have dedicated hero banners
        for (orgId in listOf("org.republic", "org.high-command", "org.navy", "org.gar", "org.jedi", "org.kdy", "org.confederacy")) {
            assertNotNull("Expected hero banner for $orgId", catalog.resolveOrganization(EntityId(orgId), variant = "hero"))
        }
        // Fighters and ground units resolve cleanly
        for (craft in listOf("ship.arc-170", "ship.v-19", "ship.v-wing", "ship.laat-i", "ship.laat-c", "ship.vulture", "ship.hyena")) {
            assertNotNull("Expected craft art for $craft", catalog.resolveCraft(AssetId(craft), "hero"))
            assertNotNull("Expected craft cutout for $craft", catalog.resolveCraft(AssetId(craft), "cutout"))
        }
        for (unit in listOf("unit.clone-p1", "unit.clone-p2", "unit.arc-trooper", "unit.at-te", "unit.at-rt", "unit.b1", "unit.b2", "unit.droideka", "unit.aat")) {
            assertNotNull("Expected unit art for $unit", catalog.resolveUnit(AssetId(unit), "hero"))
        }
    }
}

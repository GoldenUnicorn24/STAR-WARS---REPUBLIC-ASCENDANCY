package ascendancy.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.CharacterIdentityResolver
import ascendancy.data.SaveCodec
import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FacesV080Test {
    private val catalog = ArtCatalog.fromManifestJson(ApplicationProvider.getApplicationContext<Application>().assets.open("art/manifest.json").bufferedReader().use { it.readText() })
    private fun world() = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())

    @Test fun everyFaceOfTheListExistsAndEveryPoolPictureIsInTheList() {
        for (face in PortraitAssignments.faces) assertNotNull(face.key, catalog.path(face.id, "thumbnail"))
        assertEquals(catalog.idsWithPrefix("portrait.pool.", "thumbnail").map { it.value }.toSet(), PortraitAssignments.faces.map { it.id.value }.toSet())
        assertTrue("mindestens 20 neue eigene Gesichter", PortraitAssignments.faces.count { it.own } >= 20)
    }

    @Test fun faceIsSharedByFewPeopleOfAPlausibleAge() {
        val w = world()
        val shown = w.people.filter { it.id != w.playerId }.mapNotNull { p -> CharacterIdentityResolver.resolve(w, p.id, catalog)?.art?.id?.value?.takeIf { it.startsWith("portrait.pool.") }?.let { p to it } }
        val counts = shown.groupingBy { it.second }.eachCount()
        println("MESSWERT | GESICHTER | ${shown.size} Figuren auf ${counts.size} Gesichter, höchstens ${counts.values.max()} je Gesicht | $counts")
        assertTrue("0.7.0: 24 Figuren mit demselben Gesicht, jetzt ${counts.values.max()}", counts.values.max() <= 12)
        for ((p, face) in shown) assertEquals("${p.name}: ${p.gender}", if (p.gender.ifBlank { p.pronouns }.lowercase() in setOf("weiblich", "female", "sie/ihr", "she/her")) "female" else "male", face.split('.')[3])
    }

    @Test fun savedFacesStayAndTheSameCampaignGivesTheSameFaces() {
        val w = world()
        assertEquals(w.people.map { it.portrait }, world().people.map { it.portrait })
        val old = w.copy(people = w.people.map { if (it.portrait?.value?.startsWith("portrait.pool.civil.female") == true) it.copy(portrait = AssetId("portrait.pool.civil.female.01")) else it })
        val loaded = SaveCodec.decode(SaveCodec.encode(old)).world
        assertEquals(old.people.map { it.portrait }, loaded.people.map { it.portrait })
    }

    @Test fun differentCareerSeedsGenerateDifferentRosterButKeepFixedPeople() {
        val draft = LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander()
        val a = OpeningScenario.create(draft, 2001L)
        val b = OpeningScenario.create(draft, 2002L)
        fun roster(w: WorldState) = w.people.filter { it.id.value.startsWith("person.roster-") }
        assertEquals(144, roster(a).size)
        assertEquals(144, roster(a).map { it.name }.toSet().size)
        assertEquals(roster(a), roster(OpeningScenario.create(draft, 2001L)))
        assertNotEquals(roster(a).map { it.name }.toSet(), roster(b).map { it.name }.toSet())
        assertNotEquals(roster(a).map { it.portrait }, roster(b).map { it.portrait })
        for (person in a.people.filter { CanonRegister.forPerson(it.id) != null }) {
            assertEquals(person.name, b.peopleById[person.id]?.name)
        }
        val loaded = SaveCodec.decode(SaveCodec.encode(a)).world
        assertEquals(a.seed, loaded.seed)
        assertEquals(roster(a).map { it.name to it.portrait }, roster(loaded).map { it.name to it.portrait })
    }

    @Test fun fixedOriginalCharactersUseExactArtInsteadOfGenericPool() {
        val w = world()
        for (key in listOf("cis-admiral", "gar-general", "jedi-mentor", "militia-lead", "harbor-master", "north-commander", "rim-commander", "cis-north-commander", "cis-west-commander")) {
            val id = EntityId("person.$key")
            val person = w.peopleById[id] ?: error("Missing original character $key")
            assertEquals(AssetId("portrait.$key"), person.portrait)
            val old = w.copy(people = w.people.map { if (it.id == id) it.copy(portrait = AssetId("portrait.pool.civil.male.01")) else it })
            assertEquals(AssetId("portrait.$key"), CharacterIdentityResolver.resolve(old, id, catalog)?.art?.id)
        }
    }

    @Test fun laterNpcReceivesAnAvailableFaceAndExistingFacesAreStable() {
        val w = world()
        val source = w.people.first { it.id.value.startsWith("person.roster-") && it.portrait != null }
        val newcomer = source.copy(id = EntityId("person.test-new-arrival"), name = "Test Arrival", portrait = null)
        val updated = PortraitAssignments.initialize(w.copy(people = w.people + newcomer))
        val face = checkNotNull(updated.peopleById[newcomer.id]?.portrait)
        assertNotNull(catalog.path(face, "thumbnail"))
        assertEquals(w.people.map { it.portrait }, updated.people.take(w.people.size).map { it.portrait })
        assertEquals(updated, PortraitAssignments.initialize(updated))
    }

    @Test fun jediWearRobesAndNoKnownFigureGetsAnInventedFace() {
        val w = world()
        val jedi = w.people.filter { p -> p.id != w.playerId && CanonRegister.forPerson(p.id) == null && w.membershipsByPerson[p.id].orEmpty().any { w.ranksById[it.rankId]?.track == ServiceTrack.JEDI } }
        for (p in jedi) assertTrue("${p.name} ${p.portrait}", p.portrait == null || !p.portrait!!.value.startsWith("portrait.pool.") || p.portrait!!.value.contains(".jedi."))
        for (p in w.people.filter { CanonRegister.forPerson(it.id) != null }) assertFalse(p.name, CharacterIdentityResolver.resolve(w, p.id, catalog)?.art?.id?.value.orEmpty().startsWith("portrait.pool."))
    }
}

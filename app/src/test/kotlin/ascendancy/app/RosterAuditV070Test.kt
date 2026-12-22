package ascendancy.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.CharacterIdentityResolver
import ascendancy.model.*
import ascendancy.app.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Counts who really lives in the campaign, who only stands in the register, and whose face exists. A stranger's face on a known figure is an error. */
@RunWith(RobolectricTestRunner::class)
class RosterAuditV070Test {
    @Test fun livingFiguresRegisterAndFacesAreCountedApart() {
        val catalog = ArtCatalog.fromManifestJson(ApplicationProvider.getApplicationContext<Application>().assets.open("art/manifest.json").bufferedReader().use { it.readText() })
        val w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val others = w.people.filter { it.id != w.playerId }
        val living = CanonRegister.records.filter { r -> others.any { CanonRegister.forPerson(it.id)?.key == r.key } }
        val known = others.filter { CanonRegister.forPerson(it.id) != null }
        fun face(p: Person) = CharacterIdentityResolver.resolve(w, p.id, catalog)?.art?.id?.value
        val own = others.count { face(it)?.startsWith("portrait.pool.") == false }; val shared = others.count { face(it)?.startsWith("portrait.pool.") == true }
        println("MESSWERT | FIGUREN | ${others.size} aktiv | bekannte Figuren im Register ${CanonRegister.records.size}, davon in der Kampagne ${living.size} | eigenes Porträt $own, gemeinsames Porträt $shared, nur Initialen ${others.size - own - shared}")
        println("MESSWERT | FIGUREN | nach Seite ${others.groupingBy { p -> w.factions.first { it.id == p.factionId }.name }.eachCount()}")
        println("MESSWERT | FIGUREN | bekannte Figuren mit eigenem Porträt ${known.mapNotNull { p -> face(p)?.let { p.name } }}")
        println("MESSWERT | FIGUREN | je Symbolbild ${others.mapNotNull(::face).filter { it.startsWith("portrait.pool.") }.groupingBy { it.removePrefix("portrait.pool.") }.eachCount().toSortedMap()}")
        println("MESSWERT | BEKANNT | " + known.joinToString("; ") { p -> "${p.id.value.substringAfterLast('.')}/${p.name}/${w.primaryRank(p.id)?.name}/${p.duty}/${w.systemsById[p.locationId]?.name}/${p.age}/${p.factionId.value.substringAfter('.')}/${w.activePositionsOf(p.id).joinToString("+") { it.name }}" })
        println("MESSWERT | FIGUREN | nur im Register: ${(CanonRegister.records - living.toSet()).joinToString { it.name }}")
        for (p in known) {
            assertFalse("${p.name} trägt ein fremdes Gesicht", face(p).orEmpty().startsWith("portrait.pool."))
            assertTrue("${p.name} ohne Ort", w.systems.any { it.id == p.locationId }); assertTrue("${p.name} ohne Aufgabe", p.duty.isNotBlank())
        }
        assertEquals("niemand steht doppelt in der Kampagne", known.size, known.map { CanonRegister.forPerson(it.id)!!.key }.distinct().size)
        assertTrue("wer vor 22 VSY gestorben ist, lebt nicht", living.none { it.key == "qui-gon-jinn" })
    }
}

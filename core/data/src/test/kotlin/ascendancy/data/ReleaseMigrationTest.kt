package ascendancy.data

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import ascendancy.model.*
import ascendancy.simulation.Simulation
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
class ReleaseMigrationTest {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private fun encodeAtVersion(world: WorldState, formatVersion: Int): ByteArray {
        val payload = json.encodeToString(WorldState.serializer(), world)
        val sha = MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val env = SaveCodec.Envelope(formatVersion, sha, payload)
        return json.encodeToString(SaveCodec.Envelope.serializer(), env).encodeToByteArray()
    }

    @Test
    fun format14SaveMigratesToCurrentWithAutomaticBackupAndPreservesAllState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-v14-test-${System.nanoTime()}.db"
        val db = SaveDatabase(context, dbName)

        val base = OpeningScenario.create(
            CommanderDraft("Kaelen Voss", EntityId("system.coruscant"), 29, "er/ihm"),
        )
        val advanced = Simulation.advance(base, 48, false).world
        val customTaskForce = TaskForce(
            id = EntityId("tf.alpha"),
            name = "Einsatzverband Speerspitze",
            factionId = advanced.player.factionId,
            homePortSystemId = advanced.fleets.first().systemId,
            commanderId = advanced.playerId,
        )
        val richWorld = advanced.copy(taskForces = advanced.taskForces + customTaskForce)
        val v14Bytes = encodeAtVersion(richWorld, 14)

        db.writableDatabase.execSQL(
            "INSERT INTO saves(name, kind, hour, saved_at, damaged, data) VALUES (?, ?, ?, ?, 0, ?)",
            arrayOf("Autospeicher", SaveKind.AUTO.name, richWorld.hour, System.currentTimeMillis(), v14Bytes),
        )
        db.putPreference("haptics", "false")
        db.putPreference("crisisPause", "true")
        db.putPreference("musicVolume", "42")
        db.close()

        val repo = CampaignRepository(context, dbName)
        try {
            val resume = repo.resumeLatest()
            assertTrue("Existing save must resume without forcing a new game", resume.loaded)
            assertFalse(resume.unavailable)

            val migrated = requireNotNull(repo.world.value)
            assertEquals("Kaelen Voss", migrated.player.name)
            assertTrue(migrated.people.size >= richWorld.people.size)
            assertEquals(richWorld.relationships, migrated.relationships)
            assertEquals(richWorld.fleets.map { it.id }, migrated.fleets.map { it.id })
            assertTrue(migrated.taskForces.any { it.id == customTaskForce.id && it.name == customTaskForce.name })
            assertEquals(richWorld.account.balance, migrated.account.balance)
            assertEquals("false", repo.preference("haptics"))
            assertEquals("true", repo.preference("crisisPause"))
            assertEquals("42", repo.preference("musicVolume"))

            val recoverySlots = repo.slots().filter { it.kind == SaveKind.RECOVERY }
            assertEquals("Automatic pre-migration backup must exist", 1, recoverySlots.size)
            assertTrue(recoverySlots.single().name.contains("v14"))
        } finally {
            repo.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun legacyFixturesMigrateCleanlyWithoutForcingNewSave() {
        for (fixtureName in listOf("legacy/v011-active.json", "legacy/v022-active.json")) {
            val bytes = requireNotNull(javaClass.classLoader?.getResourceAsStream(fixtureName)) { "Missing $fixtureName" }
                .use { it.readBytes() }
            val decoded = SaveCodec.decode(bytes)
            assertTrue("Legacy fixture $fixtureName should require backup", decoded.needsBackup)
            assertTrue(decoded.sourceVersion < SaveCodec.VERSION)
            assertTrue(decoded.world.people.isNotEmpty())
            assertTrue(decoded.world.fleets.isNotEmpty())
            SaveCodec.validate(decoded.world)
        }
    }

    @Test
    fun manualExportAndImportRoundTripPreservesStateAndCreatesBackupOnLegacyImport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "export-import-test-${System.nanoTime()}.db"
        val repo = CampaignRepository(context, dbName)
        val exportFile = File.createTempFile("republic-export", ".json")
        val legacyFile = File.createTempFile("republic-legacy-import", ".json")
        try {
            repo.start(CommanderDraft("Tarkin Test", EntityId("system.coruscant"), 32, "er/ihm"))
            val created = requireNotNull(repo.world.value)
            val manualSlot = repo.save("Vor Update")

            repo.export(manualSlot.id, Uri.fromFile(exportFile))
            assertTrue(exportFile.length() > 100L)

            val imported = repo.import(Uri.fromFile(exportFile))
            assertEquals(SaveKind.MANUAL, imported.kind)
            val previewed = requireNotNull(repo.preview(imported.id))
            assertEquals(created.player.name, previewed.player.name)
            assertEquals(created.account.balance, previewed.account.balance)

            legacyFile.writeBytes(encodeAtVersion(created, 14))
            val legacyImported = repo.import(Uri.fromFile(legacyFile))
            assertEquals(SaveKind.MANUAL, legacyImported.kind)
            val backups = repo.slots().filter { it.kind == SaveKind.RECOVERY }
            assertTrue("Legacy import must create pre-migration recovery backup", backups.any { it.name.contains("Import-Migration") })
        } finally {
            repo.close()
            exportFile.delete()
            legacyFile.delete()
            context.deleteDatabase(dbName)
        }
    }
}

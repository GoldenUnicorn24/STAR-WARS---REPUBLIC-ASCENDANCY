package ascendancy.app

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.app.npc.*
import ascendancy.simulation.NpcLife
import ascendancy.simulation.OpenTalk
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The model on Android without a single picture: import with the checksum, loading in the process without rights, ten answers, stop, removal.
 * For a machine that is too slow for the whole game. It is how the real weights of ASCENDANCY AI were tried, on an emulator that never left the workshop.
 */
@RunWith(AndroidJUnit4::class)
class OwnModelBareDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun shell(command: String) = instrumentation.uiAutomation.executeShellCommand(command).use { ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().readText() }
    private fun log(line: String) = Log.i("RepublicOS", "OWN_MODEL $line")

    @Test fun importsSpeaksStopsAndLeaves(): Unit = runBlocking {
        val path = InstrumentationRegistry.getArguments().getString("baremodel"); assumeTrue("kein Modell beigelegt", path != null)
        NpcModelClient.patience = 600_000; val context = instrumentation.targetContext; val copy = File(context.cacheDir, "auswahl.gguf"); val store = NpcModelStore(context); store.remove()
        instrumentation.uiAutomation.executeShellCommand("cat $path").use { from -> ParcelFileDescriptor.AutoCloseInputStream(from).use { i -> copy.outputStream().use { i.copyTo(it, 1 shl 20) } } }
        val start = System.currentTimeMillis(); val problem = store.import(listOf(Uri.fromFile(copy))) {}; assertNull(problem, problem); val model = checkNotNull(store.installed()); assertTrue("das eigene Modell", model.own); log("import=${model.title} bytes=${model.bytes} millis=${System.currentTimeMillis() - start}"); copy.delete()
        val client = NpcModelClient(context); val load = checkNotNull(client.start(store.file)) { "nicht geladen" }; val owner = shell("ps -A -o USER,NAME").lines().find { ":npc" in it }; log("load_ms=$load threads=${Runtime.getRuntime().availableProcessors()} process=$owner"); assertTrue("$owner", owner != null && "_i" in owner)
        var shown = 0
        for ((i, asked) in listOf("Magst du enge Räume?", "Hast du Geschwister?", "Mein Hut ist weggeflogen.", "Was machst du gern?", "Kannst du schwimmen?", "Warum lachst du?", "Ich habe heute einen Regenbogen gesehen.", "Darf ich dich etwas fragen?", "Hast du gut geschlafen?", "Magst du Käse?").withIndex()) {
            val q = OpenTalk.Question("nackt$i", "Mira Solen", "Pilotin", "direkt", "Corellia", "macht Pause", false, emptyList(), asked, "Da bin ich überfragt.", setOf("mira", "solen", "corellia"), mood = "ausgeglichen, nichts Besonderes", likes = "Musik, Kochen, Sternkarten", age = 31, home = "Naboo", time = "Abend", other = "Ari Sol, Leutnant; ihr seid befreundet",
                life = mapOf(NpcLife.Field.FAMILY to "zwei ältere Schwestern, der Vater war Koch in einer Hafenküche", NpcLife.Field.DISH to "Nusskuchen", NpcLife.Field.FEAR to "enge Räume", NpcLife.Field.WISH to "ein kleines Haus am Wasser"))
            val r = checkNotNull(client.write(LocalModelRenderer.prompt(q, model), seed = i, drafts = LocalModelRenderer.DRAFTS)) { "keine Antwort" }; val text = LocalModelRenderer.pick(r.drafts.orEmpty(), q, emptyList()); if (text != null) shown++
            log("read=${r.read} written=${r.written} first_ms=${r.first} total_ms=${r.total} pss_mb=${r.memory / 1024} | $asked | ${text ?: "abgelehnt: ${r.drafts}"}") }
        log("shown=$shown of=10"); assertTrue("$shown", shown >= 8)
        val q = OpenTalk.Question("halt", "Mira Solen", "Pilotin", "direkt", "Corellia", "", false, emptyList(), "Erzählst du mir etwas?", "", emptySet()); val running = async { client.write(LocalModelRenderer.prompt(q, model), limit = 500, drafts = 40) }; delay(1_000); client.stop(); assertNull("angehalten", running.await()?.drafts)
        assertNotNull("danach wieder da", client.write(LocalModelRenderer.prompt(q, model))?.text); client.close(); store.remove(); assertNull(store.installed()); assertFalse(store.file.exists()); log("ende=gut"); Unit
    }
}

package ascendancy.app

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.app.npc.*
import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * A real language model inside the real app on a running Android system: import with its checksum, loading in the process without rights, sentences, the conversation in the game, removal.
 * With npctwin the file is the untrained twin of our own model (same shape, same number of bytes, see the workflow). It must be refused at the import, because its checksum is another,
 * and is then laid into place by hand. That shows loading, speed, memory and the way back to the rules, and nothing about what our model says.
 * Runs only where somebody has laid a model beside it (argument npcmodel), see .github/workflows/npc-model.yml. The file itself is part of nothing that is published.
 */
class NpcModelDeviceTest : UiFlow(LifePath.CITIZEN) {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun shell(command: String) = instrumentation.uiAutomation.executeShellCommand(command).use { ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().readText() }
    private fun log(line: String) = Log.i("RepublicOS", "NPC_MODEL $line")

    @Test fun aModelIsImportedSpeaksAndLeavesAgain() {
        val path = InstrumentationRegistry.getArguments().getString("npcmodel"); assumeTrue("kein Modell beigelegt", path != null)
        NpcModelClient.patience = 120_000; enter(); val context = instrumentation.targetContext; val copy = File(context.cacheDir, "auswahl.gguf")
        instrumentation.uiAutomation.executeShellCommand("cat $path").use { from -> ParcelFileDescriptor.AutoCloseInputStream(from).use { i -> copy.outputStream().use { i.copyTo(it, 1 shl 20) } } }
        // Our own model is handed over in two halves. The twin is cut the same way and picked the wrong way round.
        val halves = if (InstrumentationRegistry.getArguments().getString("npctwin") == null) listOf(copy) else copy.inputStream().use { from -> listOf(copy.length() / 2, Long.MAX_VALUE).mapIndexed { i, most -> File(context.cacheDir, "teil$i").also { f -> f.outputStream().use { to -> val block = ByteArray(1 shl 20); var left = most; while (left > 0) { val n = from.read(block, 0, minOf(left, block.size.toLong()).toInt()); if (n < 0) break; to.write(block, 0, n); left -= n } } } } }.reversed()
        val start = System.currentTimeMillis(); compose.runOnIdle { vm.npc.import(halves.map(Uri::fromFile)) }; compose.waitUntil(600_000) { vm.npc.progress == null && vm.npc.note != null }
        val twin = InstrumentationRegistry.getArguments().getString("npctwin") != null
        if (twin) { assertNull("ein fremdes Modell wurde genommen", vm.npc.model); log("refused=${vm.npc.note}"); assertTrue("${vm.npc.note}", "Prüfsumme" in vm.npc.note!!)
            val own = KnownModel.entries.single { it.own }; assertEquals("gleiche Bauart, gleiche Größe", own.bytes, copy.length()); halves.forEach { it.delete() }; val folder = File(context.filesDir, "npcmodel").apply { mkdirs() }; copy.copyTo(File(folder, "model.gguf"), true); File(folder, "model.txt").writeText(own.name)
            runBlocking(Dispatchers.Main) { vm.npc.restore { null } } }
        val model = checkNotNull(vm.npc.model) { "${vm.npc.note}" }; log("import=${model.name} twin=$twin bytes=${model.bytes} millis=${System.currentTimeMillis() - start}"); copy.delete(); assertFalse("ein neues Modell ist aus", vm.npc.on)

        // The sentences, without the game around them.
        val client = NpcModelClient(context); val store = NpcModelStore(context); val questions = questions(); var shown = 0
        runBlocking { val load = checkNotNull(client.start(store.file)) { "nicht geladen" }; log("load_ms=$load threads=${Runtime.getRuntime().availableProcessors()} cpu=${shell("getprop ro.product.cpu.abi").trim()}")
            val owner = shell("ps -A -o USER,NAME").lines().find { ":npc" in it }; log("process=$owner"); assertTrue("$owner", owner != null && "_i" in owner)
            val drafts = if (model.own) LocalModelRenderer.DRAFTS else 1
            for (q in questions) { val r = client.write(LocalModelRenderer.prompt(q, model), seed = q.key.hashCode(), drafts = drafts); val ok = r?.drafts?.firstNotNullOfOrNull { OpenTalk.accept(it, q) }; if (ok != null) shown++
                log("drafts=$drafts read=${r?.read} written=${r?.written} first_ms=${r?.first} total_ms=${r?.total} pss_mb=${(r?.memory ?: 0) / 1024} | ${q.asked} | ${if (ok != null) "gezeigt: $ok" else "abgelehnt: ${r?.text?.trim()?.replace('\n', '/')?.take(120)}"}") }
            // Stopping in the middle gives nothing and breaks nothing.
            val running = async { client.write(LocalModelRenderer.prompt(questions.first(), model), limit = 500, drafts = if (model.own) 40 else 1) }; delay(if (model.own) 300 else 1_500); client.stop(); assertNull(running.await()?.text); assertNotNull(client.write(LocalModelRenderer.prompt(questions.first(), model))?.text); client.close() }
        log("shown=$shown of=${questions.size}"); if (!twin) assertTrue("$shown", shown >= 5)

        // In the game, by touch: switch it on, talk, and look at what the campaign keeps.
        tab("nav_MORE"); tap("to_settings"); tag("npc_toggle").performScrollTo(); shot("modell-1-einstellung"); tag("npc_toggle").performClick(); compose.waitUntil(300_000) { !vm.npc.testing }; log("selftest=${vm.npc.note} sample=${vm.npc.sample}"); if (twin && !vm.npc.on) { tap("npc_remove"); compose.waitUntil(30_000) { vm.npc.model == null }; assertFalse(store.file.exists()); return }; assertTrue("${vm.npc.note}", vm.npc.on); tag("npc_note").performScrollTo(); shot("modell-2-eingeschaltet"); swipeBack()
        val friend = world.relationshipsByPerson[world.playerId]!!.first { it.to !in world.unmet }.to; tab("nav_TODAY"); arrive(); tap("way_people"); tap("circle_write_${friend.value}"); var free = false
        for (asked in listOf("Hast du Höhenangst?", "Welche Musik hörst du gern?", "Findest du Stille angenehm?", "Glaubst du an Glück?")) { if (free) break; val before = world.chats.find { it.id == Chats.direct(friend) }?.messages?.size ?: 0
            tag("chat_input").performTextInput(asked); androidx.test.espresso.Espresso.closeSoftKeyboard(); compose.waitForIdle(); tap("chat_send"); compose.waitUntil(60_000) { (world.chats.find { it.id == Chats.direct(friend) }?.messages?.size ?: 0) >= before + 2 }
            val answer = world.chats.first { it.id == Chats.direct(friend) }.messages.last(); compose.waitForIdle(); if (vm.npc.writing != null) shot("modell-3-wird-formuliert"); compose.waitUntil(180_000) { vm.npc.writing == null }
            free = compose.onAllNodesWithTag("npc_free", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(); log("chat=$asked rule=${answer.text} shown=${vm.npc.said.values.lastOrNull()}"); assertEquals("die Kampagne behält die Antwort der Regeln", answer, world.chats.first { it.id == Chats.direct(friend) }.messages.last()) }
        if (!twin) assertTrue("keine freie Antwort", free); shot("modell-4-gespraech"); swipeBack(); swipeBack()
        val saved = saveLeaveAndLoad("Mit Modell"); assertEquals(saved.chats, world.chats)
        tab("nav_MORE"); tap("to_settings"); tap("npc_remove"); compose.waitUntil(30_000) { vm.npc.model == null }; assertFalse(store.file.exists()); assertFalse(vm.npc.on); shot("modell-5-geloescht")
    }

    private fun questions(): List<OpenTalk.Question> { val w = world; val people = w.relationshipsByPerson[w.playerId]!!.filter { it.to !in w.unmet }.map { it.to }
        return listOf("Magst du eigentlich Regen?", "Hast du als Kind gern gemalt?", "Was hältst du von Droiden als Kollegen?", "Welche Musik hörst du gern?", "Findest du Stille angenehm?", "Was bringt dich zum Lachen?", "Der Kaffee hier schmeckt nach Maschinenöl.", "Was würdest du auf eine einsame Insel mitnehmen?", "Hast du Höhenangst?", "Mein Nachbar singt jede Nacht.")
            .mapIndexedNotNull { i, asked -> val who = people[i % people.size]; val chat = Chat(Chats.direct(who), ChatKind.DIRECT, "x", setOf(who), listOf(ChatMessage(1, 5, w.playerId, asked), ChatMessage(2, 5, who, "Da bin ich überfragt. Sagen Sie es mir noch einmal mit anderen Worten?"))); OpenTalk.of(w, chat, chat.messages.last()) } }
}

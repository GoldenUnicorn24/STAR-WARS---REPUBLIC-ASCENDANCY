package ascendancy.app.npc

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.*
import ascendancy.simulation.OpenTalk
import kotlinx.coroutines.*

/** Puts an answer into words. It gets what the rules have decided and may only choose the words. */
fun interface NpcLanguageRenderer { suspend fun render(question: OpenTalk.Question): String? }

/** Always there, at once, and the only voice of a game without a model. */
object RuleBasedRenderer : NpcLanguageRenderer { override suspend fun render(question: OpenTalk.Question): String = question.rule }

/** Asks the local model and takes its words only if they pass [OpenTalk.accept]. */
class LocalModelRenderer(private val client: NpcModelClient, private val store: NpcModelStore, private val lately: () -> Collection<String> = { emptyList() }, private val told: (NpcModelClient.Reply) -> Unit = {}) : NpcLanguageRenderer {
    override suspend fun render(question: OpenTalk.Question): String? { val model = store.installed() ?: return null; client.start(store.file) ?: return null
        // Our own model writes several drafts to the same question, and the first one that passes is taken. The others have a single try.
        val reply = client.write(prompt(question, model), seed = question.key.hashCode(), drafts = if (model.own) DRAFTS else 1) ?: return null; told(reply)
        return pick(reply.drafts.orEmpty(), question, lately()) }

    companion object {
        const val DRAFTS = 3; const val HISTORY = 6
        /** The first draft that may be shown. A sentence that has just been said somewhere sounds like a recording: then the next one has its turn, or the rules. */
        fun pick(drafts: List<String>, q: OpenTalk.Question, lately: Collection<String>): String? = drafts.firstNotNullOfOrNull { draft -> OpenTalk.accept(draft, q)?.let { fresh(it, lately) } }
        /** Without the sentences that were said a moment ago. "Ich nähe einen Knopf an. Es ist aufregender, als es klingt." loses its second half the second time. */
        private fun fresh(text: String, lately: Collection<String>): String? { val sentences = Regex("[^.!?…]+[.!?…]+[“\"]?").findAll(text).map { it.value.trim() }.toList()
            return sentences.filter { s -> lately.none { s in it } }.takeIf { it.isNotEmpty() }?.joinToString(" ")?.takeIf { it.length >= 6 } }
        /** What was said before, in turns: the player begins, nobody speaks twice in a row, and the line before the question is the figure's. Two messages of the same person become one. */
        internal fun talk(q: OpenTalk.Question): List<Pair<Boolean, String>> { val rows = mutableListOf<Pair<Boolean, String>>()
            for ((mine, text) in q.said.takeLast(HISTORY)) if (rows.lastOrNull()?.first == mine) rows[rows.lastIndex] = mine to rows.last().second + " " + text else rows += mine to text
            return rows.dropWhile { !it.first }.let { if (it.lastOrNull()?.first == true) it.dropLast(1) else it } }
        /** Marks and words in turns. What somebody typed is always a word and never a mark, so it cannot end its own line and speak for somebody else. */
        fun prompt(q: OpenTalk.Question, model: KnownModel): List<String> { val out = mutableListOf<String>()
            fun turn(who: String, text: String) { out += (if (out.isEmpty()) "" else "<|im_end|>\n") + "<|im_start|>$who\n"; out += text.replace("<|", " ").take(700) }
            // Our own model was trained on the bare facts of a person, in the form of the model it comes from. It needs neither rules nor an example.
            if (model.own) { fun say(who: String, text: String) { out += (if (out.isEmpty()) "" else "<|endoftext|>") + "<|$who|>\n"; out += text.replace("<|", " ").take(1_200) }
                say("system", OpenTalk.portrait(q)); talk(q).forEach { (mine, text) -> say(if (mine) "user" else "assistant", text) }
                say("user", q.asked); out += "<|endoftext|><|assistant|>\n"; return out }
            turn("system", "Du bist ${q.name}, ${q.role}, ${q.manner}, in einer Weltraumgeschichte. Ort: ${q.place}. ${if (q.doing.isBlank()) "" else "Gerade: ${q.doing}. "}Sprich Deutsch und rede dein Gegenüber mit „${if (q.formal) "Sie" else "du"}“ an. " +
                "Antworte in einem kurzen, natürlichen Satz, so wie diese Person reden würde. Nenne keine Zahlen, keine Namen, keine neuen Ereignisse und versprich nichts.")
            turn("user", if (q.formal) "Wie war die Schicht?" else "Wie war deine Schicht?"); turn("assistant", "Lang. Aber es ist nichts kaputtgegangen, das zählt.")
            q.said.takeLast(2).forEach { (mine, text) -> turn(if (mine) "user" else "assistant", text) }
            turn("user", q.asked); out += "<|im_end|>\n<|im_start|>assistant\n" + if (model.muted) "<think>\n\n</think>\n\n" else ""
            return out }
    }
}

/** The switch, the import and the answers that were put into other words. Off until a model is there and has shown that it runs on this phone. */
class NpcVoice(private val context: Context, private val scope: CoroutineScope, private val keep: (String, String) -> Unit) {
    val store = NpcModelStore(context); private val client = NpcModelClient(context)
    var model by mutableStateOf<KnownModel?>(null); private set
    var on by mutableStateOf(false); private set
    var progress by mutableStateOf<Float?>(null); private set
    var testing by mutableStateOf(false); private set
    var note by mutableStateOf<String?>(null); private set
    /** What the model said in the last self-test, exactly as it came. */
    var sample by mutableStateOf<String?>(null); private set
    /** The message that is being put into words right now. Its line is not shown before that is done. */
    var writing by mutableStateOf<String?>(null); private set
    /** What was accepted, by message. Kept beside the campaign and never inside it. */
    val said = mutableStateMapOf<String, String>()
    /** The last sentences that were shown, newest last. */
    private val lately = ArrayDeque<String>()
    private val tried = mutableSetOf<String>(); private var job: Job? = null; private var failures = 0

    suspend fun restore(read: suspend (String) -> String?) { model = withContext(Dispatchers.IO) { store.tidy(); store.installed() }; on = model != null && read("npcVoice") == "true"
        read("npcSaid")?.split('\u001e')?.forEach { line -> val at = line.indexOf('\u001f'); if (at > 0) said[line.take(at)] = line.drop(at + 1) } }

    fun import(uris: List<Uri>) { if (progress != null) return; progress = 0f; note = null; val before = on; if (before) turn(false)
        job = scope.launch { val problem = try { store.import(uris) { p -> scope.launch { if (progress != null) progress = p } } } finally { progress = null }
            model = store.installed(); note = problem ?: "Das Modell ist da. Schalte es ein, dann wird geprüft, ob es hier läuft." } }
    fun cancelImport() { job?.cancel(); progress = null }

    /** Turning it on is a real test: load, write one sentence, take the time. */
    fun turn(value: Boolean) { if (!value) { on = false; keep("npcVoice", "false"); quiet(); return }
        if (model == null || testing) return; testing = true; note = null; sample = null
        job = scope.launch { try { val start = SystemClock.elapsedRealtime(); val loaded = client.start(store.file); val reply = if (loaded == null) null else client.write(LocalModelRenderer.prompt(TEST, model!!), drafts = if (model!!.own) LocalModelRenderer.DRAFTS else 1); val took = SystemClock.elapsedRealtime() - start
                val said = reply?.drafts?.let { d -> LocalModelRenderer.pick(d, TEST, emptyList()) ?: d.firstOrNull { it.isNotBlank() } }?.substringBefore("<|")?.trim()
                if (said.isNullOrBlank()) { note = when { loaded == null -> "Das Modell lässt sich auf diesem Gerät nicht laden. Die Gespräche laufen wie gewohnt weiter."; reply?.drafts == null -> "Das Modell ist für dieses Gerät zu langsam. Es bleibt ausgeschaltet."; else -> "Das Modell hat keinen Satz geschrieben. Es bleibt ausgeschaltet." }; quiet() }
                else { on = true; failures = 0; keep("npcVoice", "true"); sample = said; note = "Läuft. Laden und erster Satz: ${(took + 500) / 1000} Sekunden, Speicher ${reply!!.memory / 1024} MB." } } finally { testing = false } } }

    /** The same test again for somebody who wants to see it. A fresh start, so the time is the time of a first answer. */
    fun selfTest() { if (model == null || testing) return; quiet(); turn(true) }

    fun remove() { turn(false); store.remove(); model = null; sample = null; note = "Das Modell ist gelöscht." }

    /** Called when a conversation is on the screen. The answer of the rules is already there and stays if nothing better comes. */
    fun answer(world: String, q: OpenTalk.Question) { val key = "$world.${q.key}"; if (!on || writing != null || key in said || !tried.add(key)) return; writing = key
        job = scope.launch { try { val start = client.loaded; val text = LocalModelRenderer(client, store, { lately }).render(q)
                if (text != null) { failures = 0; if (said.size >= 60) said.keys.firstOrNull()?.let(said::remove); said[key] = text; lately += text; while (lately.size > 12) lately.removeFirst(); keep("npcSaid", said.entries.joinToString("\u001e") { it.key + "\u001f" + it.value }) }
                // A model that is gone twice in a row is not asked a third time.
                else if (!client.loaded) { if (++failures >= 2) { turn(false); note = "Das Modell wurde ausgeschaltet, weil es zweimal nicht antworten konnte." } } else if (!start) failures = 0
            } finally { writing = null } } }
    fun cancel() { client.stop(); job?.cancel(); writing = null }
    /** The conversation is over or the game is in the background: the process of the model ends and gives its memory back. */
    fun quiet() { cancel(); client.close() }

    companion object { val TEST = OpenTalk.Question("probe", "Oren Dar", "Händler", "ruhig", "Corellia", "", false, emptyList(), "Magst du eigentlich Regen?", "Da bin ich überfragt.", emptySet()) }
}

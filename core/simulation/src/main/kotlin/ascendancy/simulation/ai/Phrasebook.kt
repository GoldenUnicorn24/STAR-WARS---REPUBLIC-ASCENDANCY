package ascendancy.simulation.ai

import ascendancy.simulation.Intents
import ascendancy.model.attended
import kotlin.math.sqrt

/**
 * How people say things, for sentences the fixed rules do not know. A message is taken apart into words, word stems, pairs of words, letter groups and
 * [Concepts], rare ones counting more than common ones. A table says for every part which subjects it speaks for and which against: a plain weighted vote, the same
 * on every device. The table is worked out before the game is built, from almost five thousand own sentences (PhraseTrainer in the tests), and only read here.
 * Nothing is learned from the player and nothing leaves the game.
 */
internal object Phrasebook {
    /** [score] is above 0 when the parts speak clearly for the subject, about -1 when nothing does. */
    class Hit(val label: String, val score: Double, val lead: Double)

    private val fill = setOf("mal", "denn", "eigentlich", "bitte", "so", "ja", "doch", "halt", "eben", "schon", "nur", "einfach", "auch", "ganz", "sehr", "also", "aber", "und", "na", "hm", "ach", "oh", "gerade", "grad", "etwa", "wohl")
    /** Both forms of address mean the same here. */
    private val same = mapOf("sie" to "du", "ihnen" to "dir", "ihr" to "dein", "ihre" to "dein", "ihren" to "dein", "ihrer" to "dein", "ihrem" to "dein", "deine" to "dein", "deinen" to "dein", "deiner" to "dein", "deinem" to "dein", "dich" to "dir",
        "haben" to "hast", "habt" to "hast", "sind" to "bist", "koennen" to "kannst", "wollen" to "willst", "moechten" to "willst", "moechtest" to "willst", "ne" to "nein", "nee" to "nein", "nich" to "nicht", "net" to "nicht", "hab" to "habe", "is" to "ist", "keine" to "kein", "keinen" to "kein", "keiner" to "kein", "bisschen" to "wenig",
        "meine" to "mein", "meiner" to "mein", "meinem" to "mein", "unsere" to "unser", "unseren" to "unser", "unserer" to "unser", "eine" to "ein", "schlagen" to "schlaegst", "schlagt" to "schlaegst", "wissen" to "weisst", "geben" to "gibst", "gib" to "gibst", "sehen" to "siehst", "essen" to "isst", "schlafen" to "schlaefst", "machen" to "machst", "halten" to "haeltst", "brauchen" to "brauchst", "denken" to "denkst", "glauben" to "glaubst", "meinen" to "meinst", "fuehlen" to "fuehlst",
        "montag" to "wochentag", "dienstag" to "wochentag", "mittwoch" to "wochentag", "donnerstag" to "wochentag", "freitag" to "wochentag", "samstag" to "wochentag", "sonntag" to "wochentag", "einen" to "ein", "einer" to "ein", "einem" to "ein", "die" to "der", "das" to "der", "den" to "der", "dem" to "der", "des" to "der")

    private val persons = mapOf("ich" to "ich", "mich" to "ich", "mir" to "ich", "mein" to "ich", "du" to "du", "dir" to "du", "dein" to "du", "wir" to "wir", "uns" to "wir", "unser" to "wir")
    private val questions = listOf("wer", "wen", "wem", "wessen", "wohin", "woher", "wo ", "wann", "warum", "wieso", "weshalb", "wozu", "wie viele", "wie viel", "wie lange", "wie weit", "wie", "was", "welch", "worueber", "woran", "wovor", "womit")

    private fun words(text: String) = Intents.plain(text).trim().split(' ').filter { it.isNotEmpty() }.map { same[it] ?: it }
    private fun stem(w: String) = if (w.length <= 5) w else w.take(maxOf(5, w.length * 2 / 3))

    internal fun raw(text: String): Map<String, Double> {
        val all = words(text); val core = all.filter { it !in fill }.ifEmpty { all }; val out = HashMap<String, Double>()
        fun add(key: String, weight: Double) { out[key] = maxOf(out[key] ?: 0.0, weight) }
        core.forEach { add("w:$it", 1.0); add("s:${stem(it)}", 1.1) }
        core.flatMap(Concepts::of).toSet().forEach { add("c:$it", 1.15) }
        // Who speaks about whom, and what is asked for: "ich bin müde" is a worry, "du siehst müde aus" a kind question.
        val things = all.flatMap(Concepts::of).toSet(); val who = all.mapNotNull { persons[it] }.toSet(); val line = " " + all.joinToString(" ") + " "
        questions.firstOrNull { " $it" in line }?.let { q -> add("qw:$q", 0.8); things.forEach { add("qc:$q+$it", 0.9) } }
        for (p in who) { things.forEach { add("pc:$p+$it", 0.9) }; all.forEach { w -> if (w !in fill && w !in persons && w.length > 3) add("pw:$p+${stem(w)}", 0.7) } }
        if (all.size > 1) add("st:${stem(all[0])} ${stem(all[1])}", 0.6)
        core.zipWithNext { a, b -> add("p:${stem(a)} ${stem(b)}", 1.2) }
        core.forEach { w -> "<$w>".windowed(3).forEach { add("3:$it", 0.35) } }
        core.filter { it.length >= 5 }.forEach { w -> w.windowed(4).forEach { add("g:$it", 0.45) } }
        core.firstOrNull()?.let { add("a:${stem(it)}", 0.5) }
        if ('?' in text) add("q", 0.7) else add("n", 0.25)
        return out
    }

    /** For one part of a sentence the subjects it says something about, and how much. */
    internal class Vote(val label: ByteArray, val weight: FloatArray)
    /** What the trainer writes and the game reads. [number] gives every known part its place in [rarity] and [votes], the last vote belongs to every sentence. */
    internal class Table(val labels: List<String>, val number: Map<String, Int>, val rarity: FloatArray, val votes: Array<Vote?>, val sentences: Int)

    private val table: Table by lazy { read(java.util.zip.GZIPInputStream(checkNotNull(Phrasebook::class.java.getResourceAsStream(FILE)) { "Die Satztabelle fehlt." })) }
    const val FILE = "/talk/phrases.bin"
    /** Reads the table ahead of time, so that the first message of a session does not wait for it. */
    fun prepare() { table }

    internal fun read(source: java.io.InputStream): Table = java.io.DataInputStream(source.buffered()).use { d ->
        val sentences = d.readInt(); val labels = List(d.readShort().toInt()) { d.readUTF() }; val size = d.readInt(); val number = HashMap<String, Int>(size * 2); val rarity = FloatArray(size)
        for (i in 0 until size) { number[d.readUTF()] = i; rarity[i] = d.readFloat() }
        val votes = Array(size + 1) { val n = d.readUnsignedByte(); if (n == 0) null else Vote(ByteArray(n).also(d::readFully), FloatArray(n) { d.readShort() / SCALE }) }
        Table(labels, number, rarity, votes, sentences)
    }
    internal fun write(t: Table, out: java.io.OutputStream) = java.io.DataOutputStream(out).let { d ->
        d.writeInt(t.sentences); d.writeShort(t.labels.size); t.labels.forEach(d::writeUTF); d.writeInt(t.rarity.size)
        val names = arrayOfNulls<String>(t.rarity.size); for ((k, i) in t.number) names[i] = k
        for (i in names.indices) { d.writeUTF(names[i]!!); d.writeFloat(t.rarity[i]) }
        for (v in t.votes) { d.writeByte(v?.label?.size ?: 0); v?.let { x -> d.write(x.label); x.weight.forEach { d.writeShort((it * SCALE).toInt()) } } }
        d.flush()
    }
    internal const val SCALE = 4096f

    internal class Vector(val at: IntArray, val x: FloatArray)
    /** Letter groups and combinations nobody has seen say nothing, unknown words lower the certainty. The last place always counts one. */
    internal fun vector(f: Map<String, Double>, number: Map<String, Int>, rarity: FloatArray): Vector {
        var sum = 0.0; val at = IntArray(f.size + 1); val x = FloatArray(f.size + 1); var n = 0
        for ((k, v) in f) { val i = number[k]; val y = v * (if (i != null) rarity[i].toDouble() else if (k.startsWith("w:") || k.startsWith("s:")) 3.2 else 0.0); sum += y * y; if (i != null) { at[n] = i; x[n++] = y.toFloat() } }
        val length = sqrt(sum).coerceAtLeast(1e-9).toFloat(); for (i in 0 until n) x[i] /= length
        at[n] = rarity.size; x[n++] = 1f
        return Vector(at.copyOf(n), x.copyOf(n))
    }

    /** Every subject with its score, the best first. [favourite] lets the finding of a rule vote as well. */
    fun ranked(text: String, favourite: Map<String, Double> = emptyMap()): List<Pair<String, Double>> {
        val f = raw(text); if (f.isEmpty()) return emptyList()
        val t = table; val labels = t.labels; val v = vector(f, t.number, t.rarity); val sum = DoubleArray(labels.size)
        for (k in v.at.indices) t.votes[v.at[k]]?.let { vote -> for (n in vote.label.indices) sum[vote.label[n].toInt() and 0xff] += (vote.weight[n] * v.x[k]).toDouble() }
        for ((label, extra) in favourite) labels.binarySearch(label).takeIf { it >= 0 }?.let { sum[it] += extra }
        return labels.indices.map { labels[it] to sum[it] }.sortedByDescending { it.second }
    }
    fun find(text: String, favourite: Map<String, Double> = emptyMap()): Hit? { val all = ranked(text, favourite); val best = all.firstOrNull() ?: return null; return Hit(best.first, best.second, best.second - (all.getOrNull(1)?.second ?: -1.0)) }
    internal fun top(text: String): String = ranked(text).take(4).joinToString(" ") { "%s=%.2f".format(java.util.Locale.ROOT, it.first, it.second) }

    private val small = ("der ein kein mein dein unser ich du dir mir mich wir uns es er man ist war sind bist hast habe hat haben wird werden wurde kann kannst will willst soll sollen sollte muss musst darf wie was wer wo wann warum " +
        "welche welcher welches wieso nicht nie und oder aber auf aus mit von zu zum zur nach bei fuer an am im in um ueber unter vor seit bis als wenn dass ob sich noch mehr sehr heute morgen gestern leider jetzt hier dort da dann alles etwas nichts diese dieser dieses weg").split(' ').toSet() + fill
    /** Nothing of what the sentence is about has ever been heard of: a banana, a towel, a green sky. Then it is better to say so than to guess. */
    fun strange(text: String): Boolean { val content = content(text); return content.isNotEmpty() && content.none(::heard) }
    /** The words a sentence is about that nobody has ever used in the sentences the table was made from. */
    fun unheard(text: String): List<String> = content(text).filterNot(::heard)
    private fun content(text: String) = words(text).filter { it !in small && it.length > 2 }
    private fun heard(word: String) = "w:$word" in table.number || word.length > 5 && "s:${stem(word)}" in table.number || Concepts.of(word).isNotEmpty()

    /** "Wie weit ist es nach Ryloth?" and the same question about Naboo are one sentence. */
    fun unnamed(w: ascendancy.model.WorldState, text: String): String {
        var s = Intents.plain(text)
        fun swap(name: String, by: String) { val n = Intents.plain(name); if (n.length > 4 && n in s) s = s.replace(n, " $by ") }
        w.fleets.forEach { if (w.attended(it)) swap(it.name, "Verbandsname") }
        w.people.forEach { if (it.id != w.playerId) swap(it.name, "Personenname") }
        w.systems.forEach { swap(it.name, "Ortsname"); swap(it.name.substringBefore(' '), "Ortsname") }
        w.ships.forEach { if (it.fleetId in w.fleetsById && w.attended(w.fleet(it.fleetId))) { swap(it.name, "Schiffsname"); swap(it.name.substringAfter(' ', ""), "Schiffsname") } }
        return s.trim() + if (text.trimEnd().endsWith('?')) "?" else ""
    }

    /** Whether the word occurs in the sentences the table was made from, or in the small words of the language. */
    fun knows(word: String): Boolean { val x = same[word] ?: word; return "w:$x" in table.number || word in small || word in same }
    private val threes: Set<String> by lazy { table.number.keys.filter { it.startsWith("w:") }.flatMapTo(HashSet()) { "<${it.drop(2)}>".windowed(3) } }
    /** Three letters in a row that no known word has: "abned" has "bne". Real words that merely never came up seldom have any. */
    fun odd(word: String): Boolean = "<$word>".windowed(3).any { it !in threes }
    /** Low for a common word. */
    fun rarity(word: String): Float = table.number["w:${same[word] ?: word}"]?.let { table.rarity[it] } ?: if (word in small) 0f else 9f

    val size get() = table.sentences
    val labels get() = table.labels
}

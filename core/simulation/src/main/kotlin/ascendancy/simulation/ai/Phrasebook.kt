package ascendancy.simulation.ai

import ascendancy.simulation.Intents
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * A small memory of how people say things, for sentences the fixed rules do not know. A message is compared with [examples]: whole words, word stems, pairs
 * of words and letter groups, rare ones counting more than common ones. The closest examples decide together. Everything runs on the device, nothing is
 * learned from the player and nothing leaves the game. What it finds is only ever a subject to talk about: orders to ships and troops are not in here.
 */
internal object Phrasebook {
    class Hit(val label: String, val score: Double, val lead: Double)

    private class Example(val label: String, val features: Map<String, Double>)
    private val fill = setOf("mal", "denn", "eigentlich", "bitte", "so", "ja", "doch", "halt", "eben", "schon", "nur", "einfach", "auch", "ganz", "sehr", "also", "aber", "und", "na", "hm", "ach", "oh", "gerade", "grad", "etwa", "wohl")
    /** Both forms of address mean the same here. */
    private val same = mapOf("sie" to "du", "ihnen" to "dir", "ihr" to "dein", "ihre" to "dein", "ihren" to "dein", "ihrer" to "dein", "ihrem" to "dein", "deine" to "dein", "deinen" to "dein", "deiner" to "dein", "deinem" to "dein", "dich" to "dir",
        "haben" to "hast", "habt" to "hast", "sind" to "bist", "koennen" to "kannst", "wollen" to "willst", "moechten" to "willst", "moechtest" to "willst", "ne" to "nein", "nee" to "nein", "nich" to "nicht", "net" to "nicht", "hab" to "habe", "is" to "ist", "keine" to "kein", "keinen" to "kein", "keiner" to "kein", "bisschen" to "wenig",
        "meine" to "mein", "meiner" to "mein", "meinem" to "mein", "unsere" to "unser", "unseren" to "unser", "unserer" to "unser", "eine" to "ein", "schlagen" to "schlaegst", "schlagt" to "schlaegst", "wissen" to "weisst", "geben" to "gibst", "gib" to "gibst", "sehen" to "siehst", "essen" to "isst", "schlafen" to "schlaefst", "machen" to "machst", "halten" to "haeltst", "brauchen" to "brauchst", "denken" to "denkst", "glauben" to "glaubst", "meinen" to "meinst", "fuehlen" to "fuehlst",
        "montag" to "wochentag", "dienstag" to "wochentag", "mittwoch" to "wochentag", "donnerstag" to "wochentag", "freitag" to "wochentag", "samstag" to "wochentag", "sonntag" to "wochentag", "einen" to "ein", "einer" to "ein", "einem" to "ein", "die" to "der", "das" to "der", "den" to "der", "dem" to "der", "des" to "der")

    private fun words(text: String) = Intents.plain(text).trim().split(' ').filter { it.isNotEmpty() }.map { same[it] ?: it }
    private fun stem(w: String) = if (w.length <= 5) w else w.take(maxOf(5, w.length * 2 / 3))

    private fun raw(text: String): Map<String, Double> {
        val all = words(text); val core = all.filter { it !in fill }.ifEmpty { all }; val out = HashMap<String, Double>()
        fun add(key: String, weight: Double) { out[key] = maxOf(out[key] ?: 0.0, weight) }
        core.forEach { add("w:$it", 1.0); add("s:${stem(it)}", 1.1) }
        core.zipWithNext { a, b -> add("p:${stem(a)} ${stem(b)}", 1.2) }
        core.filter { it.length >= 5 }.forEach { w -> w.windowed(4).forEach { add("g:$it", 0.45) } }
        core.firstOrNull()?.let { add("a:${stem(it)}", 0.5) }
        if ('?' in text) add("q", 0.7) else add("n", 0.25)
        return out
    }

    private val weight: Map<String, Double>
    private val bank: List<Example>
    init {
        val pairs = examples.flatMap { (label, lines) -> lines.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { label to raw(it) } }
        val seen = HashMap<String, Int>(); pairs.forEach { (_, f) -> f.keys.forEach { seen.merge(it, 1, Int::plus) } }
        weight = seen.mapValues { ln((pairs.size + 1.0) / it.value) }
        bank = pairs.map { (label, f) -> Example(label, norm(f)) }
    }
    private val unknown by lazy { ln(bank.size + 1.0) }

    private fun norm(f: Map<String, Double>): Map<String, Double> { val v = f.mapValues { (k, x) -> x * (weight[k] ?: unknownWeight(k)) }; val len = sqrt(v.values.sumOf { it * it }).coerceAtLeast(1e-9); return v.mapValues { it.value / len } }
    /** Letter groups nobody has seen say nothing, unknown words lower the certainty. */
    private fun unknownWeight(k: String) = if (k.startsWith("g:") || k.startsWith("p:")) 0.0 else 3.2

    /** The best subject, how close it is (0 to 1) and how far ahead of the next one. */
    fun find(text: String): Hit? {
        val v = norm(raw(text)); if (v.isEmpty()) return null
        val by = HashMap<String, MutableList<Double>>()
        for (e in bank) { var dot = 0.0; val (small, large) = if (v.size < e.features.size) v to e.features else e.features to v; for ((k, x) in small) large[k]?.let { dot += x * it }; if (dot > 0.08) by.getOrPut(e.label) { mutableListOf() } += dot }
        val ranked = by.map { (label, list) -> label to list.sortedDescending().let { it[0] * 0.72 + (it.getOrNull(1) ?: 0.0) * 0.2 + (it.getOrNull(2) ?: 0.0) * 0.08 } }.sortedByDescending { it.second }
        val best = ranked.firstOrNull() ?: return null
        return Hit(best.first, best.second, best.second - (ranked.getOrNull(1)?.second ?: 0.0))
    }

    val size get() = bank.size
    internal fun sentences(): List<String> = examples.values.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotEmpty() }
}

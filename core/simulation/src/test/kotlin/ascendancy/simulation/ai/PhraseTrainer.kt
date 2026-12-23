package ascendancy.simulation.ai

import ascendancy.simulation.Intents
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.math.abs
import kotlin.math.ln

/**
 * Works out the table of [Phrasebook] from the own sentences in [examples], [moreExamples] and [examplesV120]. For every subject one line is laid through the space of sentence
 * parts with the widest margin to all others (dual coordinate descent, squared loss). Fixed order, no chance: the same sentences always give the same table.
 * After a change of the sentences or of the parts: ./gradlew :core:simulation:test --tests '*PhraseTrainer' -DlearnTalk=true
 */
class PhraseTrainer {
    private val sentences = (examples.toList() + moreExamples.toList() + examplesV120.toList()).flatMap { (label, lines) -> lines.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { label to it } }.distinctBy { Intents.plain(it.second) }

    private fun learn(): Phrasebook.Table {
        val raw = sentences.map { Phrasebook.raw(it.second) }; val seen = LinkedHashMap<String, Int>(); for (f in raw) for (k in f.keys) seen.merge(k, 1, Int::plus)
        val names = seen.keys.sorted(); val number = names.withIndex().associate { it.value to it.index }; val rarity = FloatArray(names.size) { ln((raw.size + 1.0) / seen.getValue(names[it])).toFloat() }
        val labels = sentences.map { it.first }.distinct().sorted(); val own = IntArray(sentences.size) { labels.binarySearch(sentences[it].first) }; val all = raw.map { Phrasebook.vector(it.toSortedMap(), number, rarity) }
        val size = names.size + 1; val square = FloatArray(all.size) { i -> all[i].x.fold(0f) { s, v -> s + v * v } + SOFT }; val order = all.indices.shuffled(kotlin.random.Random(110)).toIntArray()
        val kept = Array(size) { ArrayList<Pair<Byte, Float>>(4) }; val w = FloatArray(size); val alpha = FloatArray(all.size); val rest = IntArray(all.size)
        for (label in labels.indices) {
            w.fill(0f); alpha.fill(0f); order.copyInto(rest); var left = rest.size
            repeat(ROUNDS) { round ->
                var next = 0
                for (r in 0 until left) { val i = rest[r]; val v = all[i]; val y = if (own[i] == label) 1f else -1f
                    var dot = 0f; for (k in v.at.indices) dot += w[v.at[k]] * v.x[k]
                    val slope = y * dot - 1f + alpha[i] * SOFT; val was = alpha[i]; val now = maxOf(was - slope / square[i], 0f)
                    if (now != was) { alpha[i] = now; val step = (now - was) * y; for (k in v.at.indices) w[v.at[k]] += step * v.x[k] }
                    // Whoever stands clearly on the right side is not asked again.
                    if (round < 2 || now > 0f || slope < 0.3f) rest[next++] = i }
                left = next
            }
            for (k in 0 until size) if (abs(w[k]) > SMALL) kept[k] += label.toByte() to w[k]
        }
        // A combination that speaks for nothing need not be known at all. Words stay, because a known word is less strange than an unknown one.
        val stay = names.indices.filter { kept[it].isNotEmpty() || names[it].startsWith("w:") || names[it].startsWith("s:") }
        fun vote(list: List<Pair<Byte, Float>>) = list.takeIf { it.isNotEmpty() }?.let { Phrasebook.Vote(ByteArray(it.size) { n -> it[n].first }, FloatArray(it.size) { n -> it[n].second }) }
        return Phrasebook.Table(labels, stay.withIndex().associate { names[it.value] to it.index }, FloatArray(stay.size) { rarity[stay[it]] }, Array(stay.size + 1) { vote(if (it < stay.size) kept[stay[it]] else kept[size - 1]) }, sentences.size)
    }

    @Test fun theTableBelongsToTheSentences() {
        val start = System.nanoTime(); val table = learn(); val fresh = ByteArrayOutputStream().also { Phrasebook.write(table, it) }.toByteArray()
        val file = File("src/main/resources${Phrasebook.FILE}")
        if (System.getProperty("learnTalk") == "true") { file.parentFile.mkdirs(); file.outputStream().use { f -> GZIPOutputStream(f).use { it.write(fresh) } } }
        val shipped = java.util.zip.GZIPInputStream(file.inputStream()).use { it.readBytes() }
        println("MESSWERT | SATZTABELLE | ${sentences.size} Sätze, ${table.labels.size} Themen, ${table.rarity.size} Merkmale, ${table.votes.sumOf { it?.label?.size ?: 0 }} Gewichte, ${file.length() / 1024} KB, gelernt in ${(System.nanoTime() - start) / 1_000_000} ms")
        assertArrayEquals("Sätze oder Merkmale sind neuer als die Tabelle. Neu lernen mit -DlearnTalk=true.", fresh, shipped)
        assertTrue(table.labels.size < 256)
        val hits = sentences.count { (label, text) -> Phrasebook.find(text)!!.label == label }
        assertTrue("$hits von ${sentences.size}", hits * 100 >= sentences.size * 93)
        val again = System.nanoTime(); repeat(200) { Phrasebook.find(sentences[it * 7].second) }; println("MESSWERT | SATZTABELLE | ${(System.nanoTime() - again) / 200_000} µs je Satz")
    }
    private companion object { const val SOFT = 0.5f; const val ROUNDS = 10; const val SMALL = 0.03f }
}

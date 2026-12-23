package ascendancy.simulation.ai

import ascendancy.model.WorldState
import ascendancy.simulation.Intents

/**
 * Slips of the keys, mended before anything is read: "abned", "nachschbu", "gehtsdir". Only a word that is neither known nor a name is touched, and only when one slip of
 * the kind fingers make leads to a known word. Real words that merely look alike ("Tisch" and "Fisch") stay as they are. The message itself is stored as it was written.
 */
internal object Spelling {
    private const val KEYS = "qwertzuiop|asdfghjkl|yxcvbnm"
    private val beside: Map<Char, Set<Char>> = KEYS.split('|').let { rows -> buildMap { rows.forEachIndexed { r, row -> row.forEachIndexed { i, c -> put(c, (listOfNotNull(row.getOrNull(i - 1), row.getOrNull(i + 1)) + listOf(-1, 1).flatMap { d -> rows.getOrNull(r + d)?.let { o -> listOfNotNull(o.getOrNull(i), o.getOrNull(i - d)) }.orEmpty() }).toSet()) } } } }
    /** Short words that are often glued to the one before. */
    private val tails = listOf("dir", "du", "mir", "ihnen", "sie", "es", "ihr", "dich", "mich", "heute", "morgen")
    private val umlauts = listOf("ae" to "a", "oe" to "o", "ue" to "u")

    fun mend(w: WorldState, text: String): String {
        val names by lazy { (w.people.flatMap { it.name.split(' ') } + w.systems.flatMap { it.name.split(' ') } + w.ships.flatMap { it.name.split(' ') } + w.fleets.flatMap { it.name.split(' ') } + w.organizations.flatMap { it.name.split(' ') } + w.factions.flatMap { it.name.split(' ') }).mapTo(HashSet()) { Intents.plain(it).trim() } }
        return Regex("\\p{L}+").replace(text) { m -> val word = Intents.plain(m.value).trim()
            if (word.length < 4 || Phrasebook.knows(word) || Concepts.of(word).isNotEmpty() || Intents.covers(word) || word in names) m.value else (known(word) ?: glued(word) ?: m.value) }
    }

    private fun known(word: String): String? {
        val near = LinkedHashSet<String>()
        // Two letters in the wrong order come first, then a letter too many or too few, then the key beside the right one.
        for (i in 0 until word.length - 1) if (word[i] != word[i + 1]) near += word.substring(0, i) + word[i + 1] + word[i] + word.substring(i + 2)
        best(near)?.let { return it }
        if (word.length < 5) return null
        near.clear(); for (i in word.indices) near += word.removeRange(i, i + 1)
        for (i in 0..word.length) for (c in 'a'..'z') near += word.substring(0, i) + c + word.substring(i)
        best(near.filterTo(LinkedHashSet()) { slip(word, it) })?.let { return it }
        if (word.length < 6) return null
        near.clear(); for (i in word.indices) for (c in beside[word[i]].orEmpty()) near += word.replaceRange(i, i + 1, c.toString())
        return best(near)
    }
    /** An ending is grammar and no slip: "Schiffs" and "Schiffe", "gute" and "guten" are left alone. Letters in the middle and doubled ones are slips. */
    private fun slip(word: String, other: String): Boolean { val short = minOf(word.length, other.length); val same = word.commonPrefixWith(other).length; return same < short - 1 || other.length > word.length && other.last() == other[other.length - 2] || word.last() == word[word.length - 2] && same >= short }
    private fun best(all: Set<String>) = all.filter { Phrasebook.knows(it) }.minByOrNull { Phrasebook.rarity(it) }
    private fun glued(word: String): String? = tails.firstNotNullOfOrNull { t -> word.removeSuffix(t).takeIf { it != word && it.length >= 3 && Phrasebook.knows(it) }?.let { "$it $t" } }
}

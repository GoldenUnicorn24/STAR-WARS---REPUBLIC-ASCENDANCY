package ascendancy.simulation.ai

import ascendancy.model.WorldState
import ascendancy.simulation.Intents

/**
 * Slips of the keys, mended before anything is read: "abned", "nachschbu", "gehtsdir". Only a word that is neither known nor a name is touched, and only when one slip of
 * the kind fingers make leads to a known word. It also has to look wrong, see [Phrasebook.odd]: "Frauen" and "trauen" are both words. The message itself is stored as it was written.
 */
internal object Spelling {
    /** Real words the rule would take for a slip. Checked once against the thirty thousand most frequent words of the language, see docs/V1.2_IMPLEMENTATION_REPORT.md. */
    private val real = ("aachen abfangen abgeschossen abheben absicht absprechen aktivisten asche assen atome aufheben bebaut becher beilagen beschossen biber biden biker bohne bohren busch " +
        "daenen dehnen einzige erlaubten erlebten faber fichten ficken fische fischen flachen freude freuden fuhren gaebe galaxie ganzem gassen geboten gelungen genre genua gewagt " +
        "geweiht gezeugt glaubten gluck gruss hacken halfen handle hecht hecke heer hetzen hofer hoher hohle hohlen homer horst jeher jochen junger kantone kevin kittel knochen " +
        "knopf kurzem lagune lebten leiht lesben lumpen mahnung meter meyer milch mochte mochten netzes osten peine pfosten pisst problems reiht rhein riechen riecht robert rohren " +
        "ruth sahen saugt schach schacht scham schimmer schiss schmutz schrott schultz schweden schwule seuche siebten socken stephen streben stuck systems taschen tassen taugt " +
        "toben trust ueberlebten uebten ufer ufern unsre vaeter verfolgten walten walter warnen warnte weder widder wimmer wirfst wolken yacht zarten zoelle zucken").split(' ').toSet()
    private const val KEYS = "qwertzuiop|asdfghjkl|yxcvbnm"
    private val beside: Map<Char, Set<Char>> = KEYS.split('|').let { rows -> buildMap { rows.forEachIndexed { r, row -> row.forEachIndexed { i, c -> put(c, (listOfNotNull(row.getOrNull(i - 1), row.getOrNull(i + 1)) + listOf(-1, 1).flatMap { d -> rows.getOrNull(r + d)?.let { o -> listOfNotNull(o.getOrNull(i), o.getOrNull(i - d)) }.orEmpty() }).toSet()) } } } }
    /** Short words that are often glued to the one before. */
    private val tails = listOf("dir", "du", "mir", "ihnen", "sie", "es", "ihr", "dich", "mich", "heute", "morgen")
    private val shortened = mapOf("gehts" to "geht es", "laeufts" to "laeuft es", "gibts" to "gibt es", "passts" to "passt es", "klappts" to "klappt es", "stehts" to "steht es")
    /** The h that is not heard: "füren", "wonen". Only these verbs; elsewhere the missing letter could be another word. */
    private val unheard = Regex("^(ver|er|an|aus|mit|aufge|ange)?(fuer|far|won|nem|fel|zael)(en|e|st|t|te|ten)$")
    private val spoken = mapOf("heut" to "heute", "morgn" to "morgen", "nochma" to "nochmal", "vllt" to "vielleicht", "bisschn" to "bisschen")

    fun mend(w: WorldState, text: String): String {
        val names by lazy { (w.people.flatMap { it.name.split(' ') } + w.systems.flatMap { it.name.split(' ') } + w.ships.flatMap { it.name.split(' ') } + w.fleets.flatMap { it.name.split(' ') } + w.organizations.flatMap { it.name.split(' ') } + w.factions.flatMap { it.name.split(' ') }).mapTo(HashSet()) { Intents.plain(it).trim() } }
        return Regex("\\p{L}+").replace(text) { m -> val word = Intents.plain(m.value).trim()
            val short = tails.firstNotNullOfOrNull { t -> word.removeSuffix(t).takeIf { it != word }?.let { shortened[it] }?.let { "$it $t" } } ?: spoken[word]
            val h = if (Phrasebook.knows(word)) null else unheard.find(word)?.let { m -> m.groupValues[1] + m.groupValues[2].dropLast(1) + "h" + m.groupValues[2].last() + m.groupValues[3] }?.takeIf { Phrasebook.knows(it) }
            if (short != null) short else if (h != null) h else if (word.length < 4 || Phrasebook.knows(word) || word in shortened || Concepts.of(word).isNotEmpty() || Intents.covers(word) || !Phrasebook.odd(word) || word in real || word in names) m.value else (known(word) ?: glued(word) ?: m.value) }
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
    private fun slip(word: String, other: String): Boolean { val short = minOf(word.length, other.length); val same = word.commonPrefixWith(other).length; return same < short - 1 || other.length > word.length && same == word.length - 1 && other[same] == 'e' && word.last() in "nrlm" || other.length > word.length && other.last() == other[other.length - 2] || word.last() == word[word.length - 2] && same >= short }
    private fun best(all: Set<String>) = all.filter { Phrasebook.knows(it) }.minByOrNull { Phrasebook.rarity(it) }
    private fun glued(word: String): String? = tails.firstNotNullOfOrNull { t -> word.removeSuffix(t).takeIf { it != word && it.length >= 3 && Phrasebook.knows(it) }?.let { "$it $t" } }
}

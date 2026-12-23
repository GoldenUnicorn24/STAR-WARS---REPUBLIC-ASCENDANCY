package ascendancy.simulation

import ascendancy.model.*

/**
 * What somebody says after shared duty. The way of speaking comes from the character, the matter from the duty and its result, the colour from how the day has been:
 * tired people say so, and nobody says the same sentence twice in a row. Nothing is invented: no line claims anything the report does not hold.
 */
object Reactions {
    private enum class Matter { LEARNING, QUIET, TROOPS, TALK, PRACTICE, LISTS }
    private fun matter(kind: ServiceDateKind) = when (kind) {
        ServiceDateKind.LESSON, ServiceDateKind.TRIAL -> Matter.LEARNING; ServiceDateKind.MEDITATION -> Matter.QUIET; ServiceDateKind.INSPECTION, ServiceDateKind.PERSONNEL -> Matter.TROOPS
        ServiceDateKind.BRIEFING, ServiceDateKind.COUNSEL, ServiceDateKind.OUTREACH -> Matter.TALK; ServiceDateKind.EXERCISE, ServiceDateKind.SHIFT -> Matter.PRACTICE; ServiceDateKind.STORES -> Matter.LISTS }

    /** For every matter: what warm, brisk and calm people say when it went well, half well and badly. */
    private val bank: Map<Matter, List<List<List<String>>>> = mapOf(
        Matter.LEARNING to listOf(
            listOf(listOf("Es hat gehalten! {Hast du|Haben Sie} das gesehen?", "Danke für {deine|Ihre} Geduld. Heute hat sie sich gelohnt."), listOf("Fast. Beim nächsten Mal ohne Hilfe, versprochen.", "Ich war nervös. Aber nur am Anfang."), listOf("Das war nichts. Es tut mir leid um die Zeit.", "Ich wollte es zu sehr. Noch einmal?")),
            listOf(listOf("Sitzt. Was kommt als Nächstes?", "Geht doch. Und morgen schneller."), listOf("Zwei Anläufe sind einer zu viel.", "Halb gut. Das ärgert mich mehr als schlecht."), listOf("Schlecht. Ich weiß es selbst.", "Nochmal. Und zwar bald.")),
            listOf(listOf("Ich glaube, ich habe verstanden, worum es geht.", "Es wurde ruhig, und dann ging es von allein."), listOf("Ein Teil davon ist angekommen. Der Rest braucht Zeit.", "Ich sehe den Fehler jetzt. Das ist auch etwas."), listOf("Heute war mein Kopf woanders.", "Ich werde darüber nachdenken."))),
        Matter.QUIET to listOf(
            listOf(listOf("Das hat gutgetan. {Dir|Ihnen} auch?", "Eine Stunde, in der niemand etwas wollte. Schön."), listOf("Ich habe mehr gedacht als geruht."), listOf("Es wollte nicht still werden.")),
            listOf(listOf("Gut. Weiter.", "Ich gebe es ungern zu: Das half."), listOf("Stillsitzen liegt mir nicht."), listOf("Verlorene Zeit. Nichts gegen {dich|Sie}.")),
            listOf(listOf("Danke. Ich hatte vergessen, wie sich das anfühlt.", "Es ist leiser geworden. Hier drin, meine ich."), listOf("Beim nächsten Mal bleibe ich länger."), listOf("Manchmal bleibt es laut."))),
        Matter.TROOPS to listOf(
            listOf(listOf("Die Leute haben gemerkt, dass jemand hinsieht.", "Man merkt, wenn sich jemand Zeit nimmt. Die Leute haben es gemerkt."), listOf("Sie sagen noch nicht alles. Ich gehe morgen wieder hin."), listOf("Ich habe die falschen Worte gewählt. Das tut mir leid.")),
            listOf(listOf("Mängel gefunden, Mängel weg. So mag ich das.", "Die Truppe steht. Wer etwas anderes sagt, war nicht dabei."), listOf("Die Hälfte ist erledigt. Die andere steht auf der Liste."), listOf("Das lief schief. Ich nehme es auf mich.")),
            listOf(listOf("Es war besser, als ich befürchtet hatte.", "Zuhören dauert länger. Heute hat es gereicht."), listOf("Es bleibt etwas offen. Ich habe es notiert."), listOf("Heute hat niemand geredet. Ich hätte früher gehen sollen."))),
        Matter.TALK to listOf(
            listOf(listOf("Gut, dass wir geredet haben.", "Danke für {deine|Ihre} Offenheit. Das ist nicht selbstverständlich."), listOf("Wir sind nicht fertig. Aber wir haben angefangen."), listOf("Das war kein leichtes Gespräch. Für {dich|Sie} auch nicht, nehme ich an.")),
            listOf(listOf("Klare Worte. Damit kann ich arbeiten.", "Kurz und brauchbar. Bitte öfter so."), listOf("Das meiste ist klar. Der Rest schriftlich."), listOf("So kommen wir nicht weiter.")),
            listOf(listOf("Ich sehe jetzt, worauf es ankommt.", "Es ist gut zu wissen, woran man ist."), listOf("Ich denke darüber nach und melde mich."), listOf("Lassen wir es für heute."))),
        Matter.PRACTICE to listOf(
            listOf(listOf("Wir sind ein gutes Gespann.", "So macht Üben Freude."), listOf("Das Ende war gut. Über den Anfang reden wir nicht."), listOf("Heute waren wir zwei Anfänger. Macht nichts.")),
            listOf(listOf("Endlich jemand, der mithält.", "Noch eine Runde? Nein? Schade."), listOf("Zu langsam. Ich meine uns beide."), listOf("Das vergessen wir. Übermorgen wieder.")),
            listOf(listOf("Man merkt, dass {du zuhörst|Sie zuhören}, auch mit den Händen.", "Ruhig, sauber, ohne Eile. Genau so."), listOf("Es fehlt nicht viel."), listOf("An manchen Tagen lernt man nur Geduld."))),
        Matter.LISTS to listOf(
            listOf(listOf("Drei Stunden Kisten zählen, und wir haben trotzdem gelacht.", "Jetzt schlafe ich besser. Die an Bord auch."), listOf("Ein Anfang. Für mehr reicht das Lager nicht."), listOf("Ich habe mich zweimal verzählt. Verzeihung.")),
            listOf(listOf("Voll ist voll. Weiter.", "Wer die Listen kennt, verliert keine Schlacht an leere Rohre."), listOf("Besser als vorher. Gut ist etwas anderes."), listOf("Papierkrieg verloren.")),
            listOf(listOf("Ordnung beruhigt. Mich jedenfalls.", "Was an Bord ist, muss niemand mehr suchen."), listOf("Es reicht für die nächsten Tage."), listOf("Die Zahlen stimmten nicht. Ich gehe sie noch einmal durch."))),
    )

    fun after(w: WorldState, date: ServiceDate, result: ServiceDateState): String? {
        val p = w.peopleById[date.personId] ?: return null; if (result == ServiceDateState.MISSED || result == ServiceDateState.CANCELLED) return null
        val grade = when (result) { ServiceDateState.SUCCESS -> 0; ServiceDateState.PARTIAL -> 1; else -> 2 }; val last = w.servicePlan.dates.lastOrNull { it.personId == p.id && it.reaction != null }?.reaction
        val lines = bank.getValue(matter(date.kind))[Voices.tone(p).ordinal][grade].map { HomeDesk.polite(w, p.id, it) }
        val start = Math.floorMod(w.seed.toInt() xor date.id.value.hashCode() xor (date.hour * 31).toInt(), lines.size); val said = lines.indices.map { lines[(start + it) % lines.size] }.firstOrNull { it != last } ?: lines[start]
        return if (p.condition.stress >= 72 && date.kind != ServiceDateKind.MEDITATION) "$said Und jetzt brauche ich Schlaf." else said
    }
}

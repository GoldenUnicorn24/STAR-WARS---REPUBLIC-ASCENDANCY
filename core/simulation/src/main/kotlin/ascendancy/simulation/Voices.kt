package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/** How somebody speaks. It follows from their character and from the state they are in. */
enum class Tone { WARM, BRISK, CALM }

/**
 * The sentences of the dialogue engine. "{dir|Ihnen}" is the familiar and the formal form, "%x%" is filled with facts of the world.
 * A sentence never contains a fact that was not passed to it.
 */
object Voices {
    fun tone(p: Person): Tone = when {
        p.personality.empathy >= 60 -> Tone.WARM
        p.personality.assertiveness >= 60 || p.skills[Skill.DISCIPLINE] >= 62 && p.personality.empathy < 45 -> Tone.BRISK
        else -> Tone.CALM
    }

    private class Lines(val warm: List<String> = emptyList(), val brisk: List<String> = emptyList(), val calm: List<String> = emptyList(), val all: List<String> = emptyList())

    private val bank: Map<String, Lines> = mapOf(
        "greeting" to Lines(listOf("%name%! Schön, von {dir|Ihnen} zu hören.", "Hallo %name%. Gerade habe ich an {dich|Sie} gedacht."), listOf("%name%. Was liegt an?", "Ich höre, %name%."), listOf("Hallo %name%.", "Guten Tag, %name%. Worum geht es?")),
        "greeting.partner" to Lines(all = listOf("Da bist du ja. Ich habe auf deine Nachricht gewartet.", "Hallo du. Schön, dass du dich meldest.", "%name%. Deine Nachricht ist das Beste an diesem Tag.")),
        "farewell" to Lines(listOf("Pass auf {dich|sich} auf, %name%.", "Bis bald. Und {schlaf|schlafen Sie} zwischendurch auch mal."), listOf("Verstanden. Ende.", "Bis dann."), listOf("Bis bald, %name%.", "Auf bald. {Melde dich|Melden Sie sich}, wenn etwas ist.")),
        "well.good" to Lines(listOf("Gut, danke der Nachfrage. Und {dir|Ihnen}?", "Mir geht es wirklich gut gerade. Es tut gut, dass {du fragst|Sie fragen}."), listOf("Einsatzbereit. {Dir|Ihnen} auch einen guten Tag.", "Keine Klagen."), listOf("Ganz ordentlich. Die Tage sind voll, aber es geht.", "Gut. Nichts, was eine Nacht Schlaf nicht richtet.")),
        "well.tired" to Lines(listOf("Ehrlich? Ich bin müde. Aber es hilft, dass {du fragst|Sie fragen}.", "Die letzten Tage haben an mir gezerrt. Es wird schon wieder."), listOf("Viel Dienst, wenig Schlaf. Es geht weiter.", "Angespannt. Das gehört dazu."), listOf("Etwas erschöpft. Ich nehme mir heute Abend eine Stunde.", "Der Stress hinterlässt Spuren, aber ich halte das aus.")),
        "well.hurt" to Lines(all = listOf("Die Verletzung heilt langsam. Die Ärzte sind zufriedener als ich.", "Ich bin noch nicht wieder ganz auf den Beinen. Aber ich bin da.")),
        "well.low" to Lines(all = listOf("Nicht besonders. Im Moment fällt mir alles schwer.", "Es waren keine guten Wochen. Danke, dass {du fragst|Sie fragen}.")),
        "thanks" to Lines(listOf("Gern geschehen. Immer.", "Dafür nicht, %name%. Wirklich gern."), listOf("Das ist mein Dienst.", "Selbstverständlich."), listOf("Gern.", "Schon gut. {Du hättest|Sie hätten} dasselbe getan.")),
        "apology.ok" to Lines(listOf("Danke, dass {du das sagst|Sie das sagen}. Vergessen wir es.", "Es hat wehgetan. Aber ich glaube {dir|Ihnen}, dass es {dir|Ihnen} leidtut."), listOf("Angenommen. Weiter.", "Gut. Damit ist es erledigt."), listOf("Angenommen. Reden wir über etwas anderes.", "Schon in Ordnung. Danke.")),
        "apology.none" to Lines(all = listOf("Wofür denn? Zwischen uns ist alles in Ordnung.", "Da gibt es nichts zu entschuldigen.")),
        "compliment" to Lines(listOf("Das bedeutet mir viel, %name%.", "Danke. Das gebe ich an alle weiter, die daran beteiligt waren."), listOf("Danke. Ich nehme {dich|Sie} beim Wort.", "Zur Kenntnis genommen. Und danke."), listOf("Danke, %name%. Das hört man gern.", "Freut mich, dass es aufgefallen ist.")),
        "affection.partner" to Lines(all = listOf("Du mir auch. Jeden Tag ein bisschen mehr.", "Ich zähle die Tage, bis wir uns wiedersehen.", "Sag das noch einmal, wenn du vor mir stehst.")),
        "affection.friend" to Lines(all = listOf("Das ist lieb von dir. Ich freue mich auch, dich zu sehen.", "Du bist mir auch wichtig, %name%.")),
        "affection.other" to Lines(all = listOf("Ich weiß das zu schätzen. Lassen {wir|Sie uns} es dabei belassen.", "Danke. Ich möchte, dass unser Umgang so bleibt, wie er ist.")),
        "insult" to Lines(listOf("Das hat gesessen. So {redest du|reden Sie} nicht mit mir.", "Ich hätte das nicht von {dir|Ihnen} erwartet."), listOf("Mäßigung, %name%. Das bleibt in Erinnerung.", "Wir sind hier fertig, solange dieser Ton bleibt."), listOf("Das war unnötig.", "Ich antworte darauf, wenn {du dich|Sie sich} beruhigt {hast|haben}.")),
        "worry" to Lines(listOf("Das klingt schwer. {Du musst|Sie müssen} das nicht allein tragen.", "Danke, dass {du mir das sagst|Sie mir das sagen}. Was würde {dir|Ihnen} jetzt helfen?"), listOf("{Setz dich|Setzen Sie sich}, {atme|atmen Sie} durch, dann der nächste Schritt. Einer nach dem anderen.", "Zweifel sind erlaubt. Stillstand nicht. {Du schaffst|Sie schaffen} das."), listOf("Das kenne ich. Eine ruhige Nacht und ein klarer Plan helfen mehr, als man glaubt.", "Dann {teile|teilen Sie} es auf. Nicht alles muss heute entschieden werden.")),
        "congrats" to Lines(all = listOf("Danke! Das freut mich sehr.", "Vielen Dank, %name%. Es war ein langer Weg dorthin.")),
        "congrats.none" to Lines(all = listOf("Danke, aber wozu? Bei mir ist gerade nichts Neues.", "Das ist nett. {Verrätst du|Verraten Sie} mir auch, wofür?")),
        "place.here" to Lines(all = listOf("Ganz in {deiner|Ihrer} Nähe. Ich bin auch auf %place%.", "Auf %place%, wie {du|Sie}.")),
        "place.away" to Lines(all = listOf("Auf %place%.", "Zurzeit auf %place%. Bis zu {dir|Ihnen} ist es ein Stück.")),
        "place.travel" to Lines(all = listOf("Unterwegs nach %place%.", "Im Hyperraum, Kurs %place%.")),
        "duty" to Lines(all = listOf("Mein Dienst heute: %duty%.", "Das Übliche: %duty%. Langweilig wird es nicht.")),
        "status.ship" to Lines(listOf("Der %ship% geht es so weit: Hülle %hull% Prozent, Vorrat %stock% Prozent, Bereitschaft %ready% Prozent."), listOf("%ship%. Hülle %hull%, Vorrat %stock%, Bereitschaft %ready% Prozent. Ende der Meldung."), listOf("%ship%: Hülle %hull% Prozent, Vorrat %stock% Prozent, Bereitschaft %ready% Prozent.")),
        "status.command" to Lines(all = listOf("%command%: %ships% in %fleets%. %task%", "Wir führen derzeit %ships% in %fleets%. %task%")),
        "status.staff" to Lines(all = listOf("%fleet%: %ships%, Bereitschaft %ready% Prozent, Vorrat ab %stock% Prozent. Standort %place%.")),
        "status.none" to Lines(all = listOf("Ich führe nichts, worüber ich Meldung machen könnte. {Frag|Fragen Sie} lieber {deinen|Ihren} Stab.", "Von Schiffen verstehe ich nur, was im HoloNet steht.")),
        "front" to Lines(all = listOf("%front%", "Was ich weiß: %front%")),
        "news" to Lines(all = listOf("{Hast du|Haben Sie} es gehört? %news%", "Es heißt: %news%", "Die letzte Meldung, die bei uns ankam: %news%")),
        "news.none" to Lines(all = listOf("Nichts, was {du nicht schon wüsstest|Sie nicht schon wüssten}. Ausnahmsweise ist es ruhig.", "Keine Neuigkeiten. Genießen wir es.")),
        "advice" to Lines(listOf("Wenn {du mich fragst|Sie mich fragen}: %advice%"), listOf("Mein Rat: %advice%"), listOf("Ich würde so anfangen: %advice%")),
        "memory.battle" to Lines(all = listOf("%battle%. Daran denke ich oft. %outcome%", "%battle%. Das vergisst man nicht. %outcome%")),
        "memory.shared" to Lines(all = listOf("Wir haben uns zuletzt am %date% Zeit füreinander genommen. Das war gut.", "Ich denke noch an den %date%. Das sollten wir wiederholen.")),
        "memory.none" to Lines(all = listOf("Viel gemeinsam erlebt haben wir noch nicht. Das kann ja noch kommen.", "Dafür kennen wir uns noch nicht lange genug.")),
        "career" to Lines(all = listOf("%rank%, zurzeit %duty%. %next%", "Rang: %rank%. Aufgabe: %duty%. %next%")),
        "career.civil" to Lines(all = listOf("Ich mache weiter, was ich mache: %duty%. Einen Rang brauche ich dafür nicht.", "%duty%. Mehr Titel habe ich nicht, und mir fehlt keiner.")),
        "goal.ADVANCE" to Lines(all = listOf("Ich will mehr Verantwortung. Nicht des Titels wegen, sondern weil ich weiß, was ich anders machen würde.", "Irgendwann ein eigenes Kommando. Daran arbeite ich jeden Tag.")),
        "goal.TRAIN" to Lines(all = listOf("Besser werden. Jeden Monat ein Stück, sonst bleibt man stehen.", "Ich will meinen Beruf wirklich beherrschen. Der Rest kommt dann schon.")),
        "goal.CONNECTION" to Lines(all = listOf("Menschen um mich haben, auf die ich mich verlassen kann. Das klingt klein, ist es aber nicht.", "Nach dem Krieg ein Ort, an dem jemand auf mich wartet. Mehr brauche ich nicht.")),
        "help.friend" to Lines(all = listOf("{Frag|Fragen Sie} mich, wie es mir geht, wo ich bin oder was es Neues gibt. Und wenn wir am selben Ort sind, können wir uns verabreden.")),
        "help.staff" to Lines(all = listOf("{Du kannst|Sie können} nach Status, Front oder einem Rat fragen. Befehle bereite ich vor: versorgen, reparieren, Besatzung ergänzen oder einen Verband verlegen. Ausgeführt wird nur, was {du bestätigst|Sie bestätigen}.")),
        "help.leader" to Lines(all = listOf("{Frag|Fragen Sie} nach der Lage, nach meinem Kommando oder nach Verstärkung für ein bestimmtes System. Über meine Schiffe entscheide ich selbst.")),
        "unknown" to Lines(listOf("Das habe ich nicht verstanden. {Magst du|Mögen Sie} es anders sagen?", "Ich bin nicht sicher, was {du meinst|Sie meinen}. Geht es um mich, um die Lage oder um ein Treffen?"), listOf("Nicht verstanden. Bitte klarer.", "Unklar. Ich unternehme nichts, bis ich weiß, was gemeint ist."), listOf("Das kann ich nicht einordnen. Es passiert deshalb auch nichts.", "Ich verstehe nicht ganz. {Frag|Fragen Sie} gern nach Lage, Status oder einem Rat.")),
        "yes.open" to Lines(all = listOf("Gut. {Bestätige|Bestätigen Sie} es bitte direkt an der Nachricht, dann ist es verbindlich.")),
        "yes.none" to Lines(all = listOf("Gut.", "Freut mich.")),
        "no.none" to Lines(all = listOf("Verstanden.", "In Ordnung. Dann nicht.")),
        "meet.offer" to Lines(listOf("Sehr gern. Wie wäre es mit %what%, %when% auf %place%?", "Das wäre schön. %when%, %what%?"), listOf("Passt. %when%, %what%.", "Einverstanden. %when% auf %place%."), listOf("Gern. %when% hätte ich Zeit: %what%.", "Warum nicht. %what%, %when%?")),
        "meet.away" to Lines(all = listOf("Gern, aber ich bin auf %place%. Sobald wir am selben Ort sind, holen wir das nach.", "Zwischen uns liegt gerade eine Reise: Ich bin auf %place%. {Komm|Kommen Sie} vorbei, dann gern.")),
        "meet.cold" to Lines(all = listOf("Dafür kennen wir uns zu wenig. Bleiben wir beim Dienstlichen.", "Lieber nicht. Noch nicht jedenfalls.")),
        "meet.already" to Lines(all = listOf("Wir sind doch schon verabredet: %when%.", "Steht schon im Kalender. %when%.")),
        "meet.accepted" to Lines(all = listOf("Abgemacht. %when% auf %place%.", "Ich freue mich. %when%, %place%.")),
        "meet.declined" to Lines(all = listOf("Schade. Dann ein andermal.", "Kein Problem. Es läuft nicht weg.")),
        "meet.done" to Lines(all = listOf("Das war ein guter Abend. Danke, %name%.", "Danke für die Zeit. Das hat mir gefehlt.")),
        "meet.missed" to Lines(all = listOf("Ich habe auf {dich|Sie} gewartet. Schade.", "{Du warst|Sie waren} nicht da. Ein Wort vorher hätte gereicht.")),
        "order.not" to Lines(all = listOf("Das ist nicht meine Aufgabe. Dafür {hast du|haben Sie} {deinen|Ihren} Stab.", "Da {fragst du|fragen Sie} die falsche Person. Militärische Befehle gehen über den Dienstweg.")),
        "order.ready" to Lines(listOf("Ist vorbereitet. {Schau|Schauen Sie} bitte noch einmal darüber: %order%."), listOf("Vorbereitet: %order%. Warte auf Bestätigung."), listOf("Ich habe das vorbereitet: %order%. {Bestätige|Bestätigen Sie}, dann läuft es.")),
        "order.refused" to Lines(all = listOf("Das geht gerade nicht: %reason%", "Dafür fehlt die Voraussetzung. %reason%")),
        "order.nothing" to Lines(all = listOf("Dafür besteht kein Anlass. Alles ist auf Stand.", "Nicht nötig. Es fehlt nichts.")),
        "order.where" to Lines(all = listOf("Wohin genau? {Nenn|Nennen Sie} mir ein System.", "Dafür brauche ich ein Ziel.")),
        "order.done" to Lines(listOf("Ist veranlasst."), listOf("Ausgeführt.", "Befehl läuft."), listOf("Erledigt, es läuft.")),
        "order.dropped" to Lines(all = listOf("Verstanden, der Befehl ist verworfen.", "Gut, dann bleibt es beim Alten.")),
        "reinforce.ask" to Lines(all = listOf("Verstärkung für %place%? Das müsste ich gegen meine eigenen Aufgaben abwägen. Soll ich es als offizielle Anforderung behandeln?")),
        "reinforce.yes" to Lines(all = listOf("Angenommen. %ships% machen sich auf den Weg nach %place%.", "{Du bekommst|Sie bekommen} Hilfe: %ships% brechen nach %place% auf.")),
        "reinforce.busy" to Lines(all = listOf("Nicht möglich. %task%", "Ich kann nichts abgeben. %task%")),
        "reinforce.weak" to Lines(all = listOf("Was ich frei habe, reicht gegen den Gegner über %place% nicht. Ich schicke niemanden in eine sichere Niederlage.")),
        "reinforce.quiet" to Lines(all = listOf("Über %place% steht kein Gegner. Ich lasse meine Schiffe, wo sie gebraucht werden.")),
        "reinforce.not" to Lines(all = listOf("Ich führe keine Flotte, die ich schicken könnte.")),
        // Messages nobody asked for.
        "own.battle.won" to Lines(listOf("Ich habe von %place% gehört. Geht es {dir|Ihnen} gut?", "Alle reden über %place%. Ich bin vor allem froh, dass {du|Sie} heil da raus {bist|sind}."), listOf("%place%: gute Arbeit. Verluste?", "Sieg über %place%. Verdient."), listOf("Die Nachricht von %place% ist hier angekommen. Glückwunsch, und {erhol dich|erholen Sie sich} gut.", "%place% ist entschieden. Ich hoffe, {du hast|Sie haben} es gut überstanden.")),
        "own.battle.lost" to Lines(listOf("Ich habe von %place% gehört. Es tut mir leid. {Melde dich|Melden Sie sich}, wenn {du reden willst|Sie reden wollen}.", "%place% … {Du hast|Sie haben} getan, was möglich war."), listOf("%place% ist verloren. Nicht das Ende. Die nächste Entscheidung zählt.", "Eine Niederlage. Wir werten sie aus und machen weiter."), listOf("Die Meldung von %place% ist bitter. Ich hoffe, {du bist|Sie sind} unverletzt.", "Manchmal reicht es nicht. {Pass|Passen Sie} auf {dich|sich} auf.")),
        "own.away" to Lines(listOf("Es ist still geworden um {dich|Sie}. Ist alles in Ordnung?", "Ich wollte nur hören, wie es {dir|Ihnen} geht."), listOf("Lange nichts gehört. Lebenszeichen genügt.", "Kurze Frage: alles in Ordnung bei {dir|Ihnen}?"), listOf("Wir haben länger nicht gesprochen. Wie läuft es?", "Auf %place% nichts Neues. Und bei {dir|Ihnen}?", "Nur ein Gruß zwischendurch. Wie geht es {dir|Ihnen}?")),
        "own.away.partner" to Lines(all = listOf("Du fehlst mir. Schreib mir, wenn du Zeit hast, ja?", "Auf %place% ist es zu ruhig ohne dich. Wie geht es dir?", "Ich denke an dich. Mehr wollte ich gar nicht sagen.",
            "Langer Tag. %duty%, und in jeder Pause der gleiche Gedanke: was du wohl gerade machst.", "Isst du ordentlich? Schläfst du? Ich frage nur einmal, versprochen.", "Ich habe heute jemanden lachen hören, der klang wie du. Seitdem warte ich auf eine Nachricht.",
            "Bei mir ist alles in Ordnung. Und bei dir? Ehrliche Antwort, bitte.", "Wenn du wieder in meiner Nähe bist, sag Bescheid. Ich nehme mir frei.")),
        "own.invite" to Lines(all = listOf("Wir sind beide auf %place%. Hast du Zeit? %when%, %what%.", "Wenn du schon hier bist: %what%, %when%?")),
        "own.promotion" to Lines(all = listOf("Ich wollte, dass {du|Sie} es von mir {hörst|hören}: Ich bin befördert worden. %rank%.", "Große Neuigkeit: Ich bin jetzt %rank%!")),
        "own.hurt" to Lines(all = listOf("Erschrick nicht: Ich bin verwundet, aber es wird wieder. Mir geht es den Umständen entsprechend.", "Bevor {du es|Sie es} aus den Meldungen {erfährst|erfahren}: Mich hat es erwischt. Nichts, was nicht heilt.")),
        "own.leave" to Lines(all = listOf("Gute Reise, und {komm|kommen Sie} heil zurück.", "{Du bist|Sie sind} also wieder unterwegs. {Pass|Passen Sie} auf {dich|sich} auf.")),
        "own.goal" to Lines(all = listOf("Darf ich dich etwas fragen? Ich überlege, ob ich mehr Verantwortung übernehmen will. Was meinst du?", "Ich überlege gerade, was ich eigentlich will, wenn das alles vorbei ist. Und du?")),
        "own.stress" to Lines(all = listOf("Man merkt {dir|Ihnen} an, dass es viel ist. {Nimm|Nehmen Sie} {dir|sich} einen Abend. Das ist kein Vorwurf.", "{Du klingst|Sie klingen} erschöpft in den Meldungen. {Achte|Achten Sie} auf {dich|sich}.")),
        "staff.ready" to Lines(all = listOf("%fleet% meldet Bereitschaft: %ships%, Vorrat ab %stock% Prozent. Wir warten auf {deine|Ihre} Befehle.")),
        "staff.low" to Lines(all = listOf("%ship% meldet knappe Vorräte: noch %stock% Prozent. Ich habe die Versorgung vorbereitet.", "Der Vorrat der %ship% ist auf %stock% Prozent gefallen. Die Anforderung liegt bereit.")),
        "staff.hurt" to Lines(all = listOf("%ship% ist angeschlagen, Hülle %hull% Prozent. Ich habe den Werftauftrag vorbereitet.", "Wir sollten %ship% ins Dock bringen: Hülle %hull% Prozent. Der Auftrag ist vorbereitet.")),
        "staff.blockade" to Lines(all = listOf("Der Orbit von %place% ist gesperrt. Wir könnten eingreifen, die Entscheidung liegt bei {dir|Ihnen}.", "%place% wird blockiert. Der Einsatzbefehl ist vorbereitet, falls {du ihn willst|Sie ihn wollen}.")),
        "leader.help" to Lines(all = listOf("%command% an {dich|Sie}: Der Gegner hält den Orbit von %place%, und meine Kräfte reichen nicht. Jedes Schiff hilft.")),
        "leader.won" to Lines(all = listOf("Zur Kenntnis: %note%.", "%command% meldet: %note%.")),
        "leader.lost" to Lines(all = listOf("Keine gute Nachricht: %note%.", "%command% meldet einen Rückschlag: %note%.")),
        "supervisor.offer" to Lines(all = listOf("In der Dienststelle liegt ein Auftrag bereit. Ich würde mich freuen, wenn {du ihn übernimmst|Sie ihn übernehmen}.", "Es gibt Arbeit für {dich|Sie}. Der Auftrag liegt im Dienstjournal.")),
        "supervisor.good" to Lines(all = listOf("Der Abschluss von „%duty%“ ist hier positiv aufgefallen. Weiter so.", "„%duty%“ ist sauber erledigt. Danke.")),
        "supervisor.bad" to Lines(all = listOf("„%duty%“ lief nicht, wie wir gehofft hatten. Wir sprechen über die Ursachen, nicht über Schuld.")),
    )

    /** A sentence is only said again when all others of its kind have been used. [recent] is what this person wrote last, the newest at the end. */
    fun say(key: String, person: Person, familiar: Boolean, seed: Long, facts: Map<String, String> = emptyMap(), recent: List<String> = emptyList()): String {
        val lines = bank.getValue(key)
        val own = when (tone(person)) { Tone.WARM -> lines.warm; Tone.BRISK -> lines.brisk; Tone.CALM -> lines.calm }.ifEmpty { lines.all }.ifEmpty { lines.calm + lines.warm + lines.brisk }
        fun fill(raw: String): String {
            val formed = Regex("\\{([^|{}]*)\\|([^{}]*)\\}").replace(raw) { if (familiar) it.groupValues[1] else it.groupValues[2] }
            return facts.entries.fold(formed) { text, (name, value) -> text.replace("%$name%", value) }.replaceFirstChar { it.uppercase() }
        }
        // The same sentence about another place is still the same sentence.
        fun used(raw: String): Int { val shape = Regex(fill(FACT.replace(raw, MARK)).split(MARK).joinToString(".*") { Regex.escape(it) }, RegexOption.IGNORE_CASE); return recent.indexOfLast(shape::matches) }
        val last = own.map(::used)
        val choice = own.filterIndexed { i, _ -> last[i] == last.min() }
        return fill(choice[Random(seed).nextInt(choice.size)])
    }

    private val FACT = Regex("%[a-z]+%")
    private const val MARK = "\u0000"
    val keys get() = bank.keys
    /** Every sentence in both forms, for the check that no placeholder is ever left over. */
    internal fun raw(key: String) = bank.getValue(key).let { it.warm + it.brisk + it.calm + it.all }
}

package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Talk about living somewhere and living together. Everything rests on what is really rented, shared and planned. Nothing is decided in a sentence: moving in, moving
 * out and a new home are steps the player takes on the private page, and the other one may still say no there.
 */
internal object HomeTalk {
    private val place = Regex("\\b(?:wohnung|quartier|quartiers|zimmer|unterkunft|kabine|haushalt|vier waende\\w*)\\b")
    private val rules = listOf(
        "together" to Regex("\\b(?:zusammenzieh\\w*|zusammen ziehen|zusammengezogen|zusammenwohn\\w*|zusammen wohnen|zusammenleb\\w*|zusammen leben|einziehen|ziehst du (?:bei mir )?ein|bei mir wohnen|bei dir wohnen|gemeinsame\\w* (?:wohnung|zuhause|haus|quartier))\\b|\\bzu (?:mir|dir) zieh\\w*|\\bzieh\\w* .*\\bzu (?:mir|dir)\\b|\\b(?:wohnung|haus|quartier) .*\\b(?:zusammen|gemeinsam|teilen)\\b|\\b(?:zusammen|gemeinsam) .*\\b(?:wohnung|haus|quartier) (?:nehmen|suchen|mieten)\\b"),
        "leave" to Regex("\\bzieh\\w* .*\\baus\\b|\\b(?:ausziehen|auszug|wieder allein wohnen|allein wohnen|getrennt wohnen)\\b"),
        "rent" to Regex("\\b(?:miete|mietvertrag|nebenkosten)\\b|\\b(?:kostet|zahlen|bezahlen|zahlst)\\b.*\\b(?:wohnung|quartier|zimmer|haus)\\b"),
        "size" to Regex("\\b(?:groessere\\w*|kleiner\\w*|andere\\w*|neue\\w*) (?:wohnung|quartier|zimmer|haus|unterkunft)\\b|\\b(?:umziehen|umzug|mehr platz|zu klein|zu eng|zu gross)\\b"),
        "chores" to Regex("\\b(?:aufraeum\\w*|aufgeraeumt|raeumt|raeumst|umgeraeumt|putz\\w*|geputzt|abwasch\\w*|spuelen|waesche|moebel|eingerichtet|einrichten|gestrichen)\\b"),
        "stuff" to Regex("\\b(?:sachen|kiste|kisten|gepaeck)\\b.*\\b(?:bei dir|bei mir|lassen|unterstellen|abstellen|lagern)\\b|\\bbei dir (?:uebernachten|schlafen|bleiben)\\b"),
        "guests" to Regex("\\b(?:besuch|gaeste|freunde|leute)\\b.*\\b(?:zu uns|nach hause|bei uns|einladen|eingeladen)\\b|\\bzu uns einladen\\b"),
        "late" to Regex("\\b(?:spaeter?|spaet|frueher|gleich|bald) (?:nach hause|heim)\\b|\\bnach hause (?:mitbringen|bringen)\\b|\\bwartest du .*\\bzu hause\\b"),
        "like" to Regex("\\b(?:gefaellt|gefallen|wohl|eingelebt|zurecht|schoen|gemuetlich|gern)\\b.*(?:\\b(?:wohnung|quartier|zimmer|haus|unterkunft)\\b|\\bbei (?:mir|uns) zu hause\\b)|\\b(?:wohnung|quartier|zimmer|haus)\\b.*\\b(?:gefaellt|gefallen|wohl|eingelebt|zurecht|schoen|gemuetlich)\\b"),
        "where" to Regex("\\b(?:wohnst|wohnen sie|wohnt ihr|haust du)\\b|\\b(?:hast du|haben sie) (?:eine |ein )?(?:eigene |eigenes )?(?:wohnung|quartier|zimmer)\\b|\\bbei dir zu hause aus\\b"),
    )

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        if (chat.kind != ChatKind.DIRECT) return null
        val s = Intents.plain(text); val theme = rules.firstOrNull { it.second.containsMatchIn(s) }?.first
        val moment = Lexicon.moment(text, w.hour)
        // "Morgen Abend um acht im Quartier?" is an invitation, not a question about the rent.
        if (moment != Moment() && theme in setOf(null, "like", "guests")) return if (place.containsMatchIn(s) && theme == null && moment.day != null) Reading(Intent.MEET, moment = moment, what = Lexicon.activity(text)) else null
        if (theme == null && !place.containsMatchIn(s)) return null
        val shared = w.home.household != null || w.home.residence != null
        // Guests and washing up need a home of one's own, otherwise somebody speaks about the mess or a barracks.
        if (theme == "guests" && !shared || theme == null && !shared) return null
        return Reading(Intent.HOUSEHOLD, theme = theme ?: "like")
    }

    fun answer(w: WorldState, p: Person, r: Reading): ChatDesk.Answer {
        val near = ChatDesk.familiar(w, p.id); val home = w.home.residence; val house = w.home.household; val here = house?.personId == p.id
        val salt = ((w.hour / 24 + p.id.value.hashCode()) and 0x7fffffff).toInt(); fun one(vararg lines: String) = lines[salt % lines.size]
        val text = when {
            !near -> "Wie ich wohne, gehört nicht in den Dienst. Aber danke der Nachfrage."
            r.theme == "together" -> if (here) one("Tun wir doch längst. Seit dem ${ChatDesk.date(house!!.sinceHour)}, und ich habe immer noch zu wenig Regal.", "Wir wohnen schon zusammen. Oder war das eine Beschwerde?") else HomeDesk.togetherBlock(w, p.id).let { why ->
                if (why == null) "Ich denke seit einer Weile darüber nach. Frag mich richtig, dann bekommst du eine richtige Antwort. (Privatleben, „Zusammenziehen“)"
                else if (!ChatDesk.partner(w, p.id)) one("Zusammenwohnen? Wir sind kein Paar. Fangen wir mit einem Abend an.", "Das wäre mir zu schnell. Ich mag dich, aber ich mag auch meine eigene Tür.")
                else if (home == null || !home.kind.shared) "Schöner Gedanke. Nur brauchten wir erst etwas, wo zwei hineinpassen."
                else if (w.home.moments.count { it.personId == p.id && it.mood != MomentMood.MISSED } < 3) "Lass uns erst noch ein paar Abende haben. Dann reden wir darüber."
                else "Gern, aber nicht jetzt. ${why.substringBefore('.')}." }
            r.theme == "leave" -> if (here) "Das kommt überraschend. Wenn du es so meinst, dann in Ruhe und nicht zwischen zwei Diensten. Entscheiden kannst du es unter Privatleben." else "Wir wohnen doch gar nicht zusammen. Meinst du deine eigene Unterkunft?"
            r.theme == "rent" -> if (home == null) "Du wohnst doch in der Dienstunterkunft. Die kostet nichts." else if (home.kind.rent == 0L) "Miete? ${home.kind.label} kostet nichts." else "${home.kind.rent} Credits für dreißig Tage. " + if (home.owing) "Und die letzte ist noch offen, das solltest du heute regeln." else "Bezahlt ist bis zum ${ChatDesk.date(home.paidUntil)}."
            r.theme == "size" -> HomeKind.entries.getOrNull((home?.kind?.ordinal ?: 0) + 1).let { next -> if (next == null) "Größer als ein Haus mit Garten wird es nicht. Und wer soll das alles putzen?" else (if (here) "Eng ist es schon. " else if (home == null) "Aus der Dienstunterkunft herauskommen wäre ein Anfang. " else "Mir reicht es. Aber wenn du mehr willst: ") + "${next.label} kostet ${next.rent} Credits im Monat." }
            r.theme == "chores" -> if (here) one("Du bist dran. Ich habe letzte Woche.", "Hab ich gesehen. Es sieht gut aus, ich finde nur nichts mehr.", "Teilen wir. Du die Küche, ich den Rest.") else if (home != null) "Deine Wohnung, deine Regeln. Ich bringe höchstens Unordnung mit." else "In einer Dienstunterkunft gibt es nicht viel aufzuräumen."
            r.theme == "stuff" -> if (ChatDesk.partner(w, p.id) || here) one("Klar. Eine Schublade ist frei, die untere.", "Natürlich. Dann hast du wenigstens einen Grund wiederzukommen.") else "Eine Kiste geht. Aber kein ganzer Umzug."
            r.theme == "guests" -> if (here) (if (house!!.has(HomePlan.TABLE)) "Der offene Tisch ist doch genau dafür da. Ich koche, du redest." else "Von mir aus gern. Ein paar Leute, kein Rang am Tisch.") else if (home?.kind?.guests == true) "Bei dir ist Platz genug. Sag mir wann, dann komme ich auch." else "In der Dienstunterkunft wird das eng."
            r.theme == "late" -> if (here) one("Ist gut. Ich lasse Licht an.", "Dann esse ich schon. Etwas bleibt übrig.") else "Komm gut heim. Und melde dich, wenn du da bist."
            r.theme == "where" -> (p.aboard?.let { w.fleetsById[it] }?.let { "An Bord, ${it.name}. Eine Kabine, eine Lampe, ein Bett." } ?: "Auf ${w.system(p.locationId).name}. Nichts Besonderes, aber die Tür schließt.") + if (here) " Und sonst bei uns." else ""
            here -> (house!!.plan?.let { "Ja. Und wenn „${it.plan.label}“ fertig ist, noch mehr." } ?: one("Ja. Es ist das erste Mal seit Langem, dass ich irgendwo ankomme.", "Sehr. Bis auf den Lärm morgens. Der bist du."))
            home != null -> "Ich mag es bei dir. ${if (home.kind == HomeKind.HOUSE) "Vor allem den Garten." else "Es ist ruhig."}"
            else -> "Eine Dienstunterkunft bleibt eine Dienstunterkunft. Aber man schläft."
        }
        return ChatDesk.Answer(text)
    }
}

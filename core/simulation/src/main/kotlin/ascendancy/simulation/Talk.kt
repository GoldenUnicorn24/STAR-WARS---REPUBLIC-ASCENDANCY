package ascendancy.simulation

import ascendancy.model.*

/**
 * The many small subjects of a conversation that need no office and no order: food, family, worries, plans, the state of the ammunition.
 * Every subject has its own patterns and its own sentences. Whatever is said about the world is looked up in the world. What nobody knows is not invented.
 */
internal object Talk {
    private class Theme(val id: String, vararg rules: Pair<String, Int>) { val rules = rules.map { Lexicon.Rule(it.first, it.second) } }

    private val themes = listOf(
        // ---- everyday life
        Theme("help.offer", "schicke|sende * dir|ihnen * schiffe|hilfe|verstaerkung" to 11, "kann|koennte|soll * ich * dir|ihnen|dich * helfen|tun|abnehmen|beistehen" to 12, "brauchst|brauchen * du|sie * hilfe|etwas|was" to 10),
        Theme("rest", "ruh|ruhen * aus" to 11, "schlaf|schlafen * dich|sich * aus" to 11, "goenn|goennen * dir|sich * pause|ruhe" to 11, "erhol|erholen * dich|sich" to 10),
        Theme("miss", "vermisst|vermissen * mich!" to 11, "fehlst|fehlen * mir" to 10),
        Theme("angry", "bist|sind * verstimmt|nachtragend|beleidigt" to 11),
        Theme("vent", "mir * alles|heute|gerade * zu viel" to 10, "bin|fuehle * genervt|gereizt|frustriert|verstimmt" to 12, "frisst|zermuerbt|nervt|stresst|schlaucht * mich" to 11, "schei|mist|verdammt|verflucht" to 8, "keine lust|bock * mehr" to 10, "reicht es * mir|langsam" to 8, "zu viel * mich|gerade" to 8),
        Theme("unheard", "hoert|hoeren|versteht|verstehen|glaubt|glauben * nie!|nicht!|niemand|keiner * mich|mir|zu!" to 12, "niemand|keiner * versteht|hoert|glaubt" to 12),
        Theme("means", "bedeutest|bedeutet|bedeuten * mir * viel" to 12),
        Theme("family", "eltern|mutter|vater|familie|mama|papa" to 11),
        Theme("siblings", "geschwister|bruder|brueder|schwester" to 11),
        Theme("childhood", "kindheit|jugend" to 11, "als * kind!|klein * warst|waren" to 11),
        Theme("children", "willst|wollen|moechtest|wuenschst|haettest|magst|planst * kinder!|nachwuchs" to 12, "kinder! * haben|wollen|kriegen" to 11),
        Theme("eaten", "was|hast|haben * gegessen" to 11, "hunger|mittagessen|fruehstueck" to 8),
        Theme("rations", "rationen|kantinenfrass|einheitsbrei" to 10, "essen * schmeckt|schrecklich|furchtbar|eklig" to 9),
        Theme("dish", "lieblingsessen|lieblingsgericht|leibgericht" to 13, "was * isst|essen * liebsten|gern" to 11),
        Theme("fear", "angst|sorgen|sorge * um mich" to 13, "hast|haben * angst" to 10),
        Theme("careful", "pass|passe|achte * auf mich|uns * auf" to 11, "bin|sind * vorsichtig" to 10, "mir passiert * nichts" to 11),
        Theme("ifworst", "was|wenn * mir|uns * passiert|zustoesst|stirb|sterbe|faell|falle" to 12, "nicht! * zurueck * komme|kommen" to 9),
        Theme("promise", "versprochen|versprech|verspreche|ehrenwort|schwoere" to 9),
        Theme("work", "wie * laeuft|war|ist|geht * arbeit|job|dienst|schicht" to 11, "viel zu tun" to 9),
        Theme("boss", "chef|vorgesetzter|vorgesetzte|vorgesetzten|kollegen|kollege * nervt|streng|schlimm|anstrengend|nett|drauf" to 12, "nervt|stresst|aergert * dein|deine|ihr|ihre" to 12),
        Theme("newjob", "aufhoeren|kuendigen|aussteigen * gedacht|ueberlegt" to 12, "willst|wollen|moechtest * nicht! * anderes|anders|wechseln|aufhoeren|kuendigen" to 12, "warum * wechselst|kuendigst" to 11),
        Theme("cheer", "schaffst|schaffen|packst|packen * das!|es!" to 10, "wird * gut|besser|schon" to 9, "kopf hoch" to 11, "halt|halte|halten * durch" to 12, "glaub|glaube * an dich|sie" to 11, "gib|geben * nicht! * auf" to 11),
        Theme("myplace", "an meiner stelle" to 13, "was haettest|haetten * du|sie * gemacht|getan" to 12),
        Theme("maybe", "vielleicht" to 4, "mal sehen|schauen" to 8, "weiss|wissen * noch nicht" to 8, "kann sein" to 8, "ueberleg|ueberlege * es|mir|noch" to 9, "denk|denke * drueber|darueber|nach" to 8),
        Theme("right", "hast|haben * recht" to 10, "stimmt!|genau!|richtig!|eben!" to 5),
        Theme("lost", "weiss * nicht! * weiter" to 12, "weiss * nicht! * was ich * tun|soll" to 12, "wie * soll * weitergehen" to 10),
        Theme("quit", "hinschmeiss|hinschmeisse|hinschmeissen|hinwerfen|hinwerfe|quittieren|kuendigen" to 13, "alles aufgeben" to 13),
        Theme("nice", "was|etwas|irgendwas * schoenes|gutes|lustiges|nettes|positives" to 12, "heiter|muntere|bring * mich * auf|lachen" to 10, "lenk * mich * ab" to 12),
        Theme("alive", "lebst|leben * noch" to 10, "lebenszeichen" to 9),
        Theme("warend", "krieg * vorbei|ende|endet|dauert|aufhoert|lange" to 13, "wann * frieden|ende" to 10),
        Theme("hope", "hoff|hoffe|hoffentlich|daumen" to 7, "wird|wuerde * schoen|toll" to 7),
        Theme("sleep", "schlaefst|schlafen|getraeumt|traeumst * du|sie|gut|schlecht" to 9),
        Theme("believe", "glaubst|glauben * an mich" to 13, "traust|trauen * mir * zu" to 12),
        Theme("likeme", "was * magst|gefaellt|liebst * mir!" to 12, "warum * magst|liebst * mich" to 12),
        Theme("loveme", "liebst|liebt * mich" to 12, "hast * mich * lieb!" to 12),
        Theme("force", "macht! * glaubst|glauben|existiert|spuerst|spueren" to 12, "glaubst|glauben|spuerst * macht!|schicksal|jenseits" to 12),
        Theme("home", "heimweh" to 12, "vermisst|fehlt * zuhause|heimat|daheim" to 12),
        Theme("holiday", "urlaub|verreisen|wegfahren|ferien|flitterwochen" to 11, "wohin * reisen|fliegen * wuerdest|willst" to 11),
        Theme("money", "leih|leihen|geld|credits * mir|brauchst|hast|haben|geben" to 9),
        Theme("birthday", "geburtstag" to 11, "wann * geboren" to 11),
        Theme("secret", "geheimnis|verrat|verraet" to 9),
        Theme("kiss", "kuess|kuss|umarm|kuschel" to 10),
        Theme("decline", "sex|nackt|ausziehen|geil" to 14),
        Theme("later", "melde|melden|schreib|schreiben * dich|sich|mir * dann!|spaeter|wenn|sobald|bald" to 10, "sag|sagen|gib|geben * bescheid" to 10, "bis auf weiteres" to 7),
        Theme("others", "wie * geht * anderen|allen|freunden|familie" to 11),
        Theme("thinking", "was|woran * denkst|denken * gerade|du!|sie!|jetzt" to 8, "worueber * denkst|denken * nach" to 10),
        Theme("bored", "langweil|langweile|langweilig" to 9),
        Theme("joke", "witz" to 10),
        Theme("sorryhear", "tut mir leid * fuer dich|sie|ihn" to 13, "tut mir leid zu hoeren" to 13, "oje|ojemine" to 8, "oh nein" to 8),
        Theme("talkmore", "lass uns * reden|sprechen" to 7, "koennen wir * reden|sprechen" to 9),
        // ---- duty
        Theme("ammo", "munition|torpedos|geschosse" to 9), Theme("fuel", "treibstoff|tank|tanks|tankfuellung" to 8), Theme("stores", "vorraete|proviant|vorrat|lebensmittel" to 8, "voll|leer * lager|laderaeume" to 10, "lager|laderaeume * voll|leer" to 10),
        Theme("hull", "huelle|panzerung|schilde|schild" to 8),
        Theme("morale", "stimmung|moral|laune * bord|mannschaft|truppe|besatzung|crew|leute|leuten|allen" to 12, "wie * stimmung|moral" to 11),
        Theme("crewtrouble", "irgendwelche|gab es|gibt es * ausfaelle|krankmeldungen|unfaelle" to 11, "probleme|aerger|schwierigkeiten|beschwerden * mannschaft|besatzung|crew|truppe|leuten|bord" to 12, "gibt es * probleme|aerger|schwierigkeiten" to 10),
        Theme("needs", "was * brauchen|brauchst|fehlt|benoetigen * wir|uns|dringend|dringendsten|sie" to 11, "was * wichtigsten|zuerst" to 8),
        Theme("handle", "kuemmer|kuemmern * darum|drum" to 12, "erledig|erledige|erledigen|regeln|veranlassen * das|es|alles" to 11, "machen sie das" to 10),
        Theme("dismiss", "wegtreten|weitermachen|ruehren" to 11, "das war|waere * alles!" to 10),
        Theme("avoid", "haetten|haette|konnten * verhindern|vermeiden|anders" to 12, "was * schief" to 10, "unser|mein * fehler" to 9),
        Theme("blame", "meine kappe" to 13, "trage|uebernehme * verantwortung" to 12, "liegt an mir" to 10),
        Theme("ready", "verlegen|bleiben|halten * wir * oder * nicht!" to 13, "sollen|sollten|koennten|koennen|wollen * wir * angreifen|blockieren|einnehmen|erobern|stuermen|landen" to 13, "sind|waeren|ist * bereit|stark|startklar|vorbereitet|imstande" to 12, "koennen|schaffen|wuerden * angreifen|angriff|landen|landung|einnehmen|erobern|halten" to 11, "chancen|aussichten|erfolgsaussichten" to 11),
        Theme("against", "was * dagegen|risiko|risiken|haken|gefahr" to 12, "wie * gefaehrlich|riskant" to 11),
        Theme("travel", "wie * lange|weit|schnell * bis|nach|dahin|dorthin|brauchen|hin" to 11, "flugzeit|reisezeit|anflug" to 11, "wie lange * dauert" to 8),
        Theme("abort", "brechen|brich|abbrechen|abbruch|stoppen|stopp|halt! * ab|das|es|befehl" to 11, "doch nicht!" to 9, "befehl * zurueck|aufgehoben" to 12),
        Theme("strongest", "welches|welche|was * schiff|schiffe|kreuzer * staerkste|staerksten|kampfstaerkste|kampfstaerksten" to 14, "staerkstes|kampfstaerkstes * schiff" to 13),
        Theme("worst", "welches|welche|was * sorgen|kummer|probleme" to 13, "welches|welche|wer|was * schlechtesten|schlimmsten|schwersten|schwaechste|meisten * dran|beschaedigt|getroffen|schiff" to 13, "schwaechste|sorgenkind" to 11),
        Theme("ships", "brauche|brauchen|benoetige|will|mehr * schiffe|truppen|soldaten|staffeln" to 9, "flotte * vergroessern|verstaerken|ausbauen" to 11),
        Theme("whom", "wen|wer|wem * fragen|wenden|zustaendig|entscheidet|ansprechen|genehmigt" to 11),
        Theme("doing", "brauchst|brauchen * du|sie * unterstuetzung|verstaerkung|hilfe|schiffe|entsatz" to 14, "kommen|kommst * zurecht|klar" to 11, "wie * steht|laeuft|sieht * bei ihnen|dir * front|kommando|aus!" to 12),
        Theme("hardest", "wo * drueckt|brennt|hakt|klemmt" to 11, "was * groesste|schlimmste|dringendste * problem|sorge" to 11),
        Theme("mycareer", "meine|meiner|meinen * befoerderung|rang|laufbahn|karriere|aufstieg" to 13, "was fehlt * mir" to 12, "wann * ich * befoerdert" to 13),
    )

    /** The subject with the heaviest matching pattern, and how heavy it is. */
    fun find(core: List<String>, full: List<String>): Pair<String, Int>? = themes.filter { it.id !in short || full.size <= 4 }.mapNotNull { t -> t.rules.filter { it.matches(core) || it.matches(full) }.maxOfOrNull { it.weight }?.let { t.id to it } }.maxByOrNull { it.second }
    /** "Genau." agrees, "was war da genau?" does not. */
    private val short = setOf("right", "maybe")
    val ids get() = themes.map { it.id }

    // ---- answers to a question of the other side ------------------------------------------------------------------

    private val good = setOf("gut", "super", "prima", "bestens", "toll", "ordentlich", "okay", "ok", "passt", "zufrieden", "gluecklich", "bestens", "wunderbar", "fit")
    private val bad = setOf("schlecht", "mies", "muede", "bescheiden", "furchtbar", "beschissen", "schlimm", "einsam", "traurig", "elend", "kaputt", "leer", "nervoes", "ausgelaugt")
    private val mixed = setOf("geht", "naja", "na", "muss", "durchwachsen", "mittelmaessig", "irgendwie", "soso", "ueblich", "unveraendert")
    /** "Und dir?" was the last thing said. A short sentence behind it is the answer to that. */
    fun self(text: String): String? {
        val words = Intents.plain(text).trim().split(' ').filter { it.isNotEmpty() }
        if (words.size > 9 || '?' in text && words.size > 5) return null
        val no = "nicht" in words || "kein" in words || "keine" in words || "wenig" in words
        return when { words.any { it in bad } -> if (no) "self.mixed" else "self.bad"; words.any { it in good } -> if (no) "self.bad" else "self.good"; words.any { it in mixed } -> "self.mixed"; else -> null }
    }

    // ---- when nothing fits -----------------------------------------------------------------------------------------

    private val light = setOf("freu", "gluecklich", "super", "toll", "schoen", "geschafft", "endlich", "gewonnen", "gut", "lieb", "wunderbar", "lustig", "haha", "lol", "geil")
    private val heavy = setOf("traurig", "schlimm", "angst", "allein", "schwer", "verloren", "tot", "gestorben", "streit", "weh", "schlecht", "muede", "wuetend", "enttaeuscht", "krank", "vermiss", "weine", "nie", "leider", "schade")
    private val asking = setOf("wer", "wie", "was", "wo", "wann", "warum", "wieso", "weshalb", "welche", "welcher", "welches", "wem", "wen", "hast", "haben", "bist", "sind", "kannst", "koennen", "willst", "wollen", "magst", "darf", "soll", "ist", "hat", "gibt", "wirst", "wuerdest", "glaubst", "denkst", "findest")

    /** Nobody pretends to have understood. A question is answered honestly, a remark is heard and taken up. An order that is not clear is never carried out. */
    fun fallback(text: String, misses: Int): String {
        val words = Intents.plain(text).trim().split(' ')
        val order = Regex("\\b[A-ZÄÖÜ]?[a-zäöü]+(en|n) Sie\\b").containsMatchIn(text) && '?' !in text
        return when {
            misses >= 2 -> "unknown.again"
            order -> "unknown.order"
            '?' in text || words.first() in asking -> "unknown.question"
            words.any { w -> heavy.any { w.startsWith(it) } } -> "unknown.heavy"
            words.any { w -> light.any { w.startsWith(it) } } -> "unknown.light"
            else -> "unknown.remark"
        }
    }

    // ---- what is said ----------------------------------------------------------------------------------------------

    private val dishes = listOf("Eintopf, der am zweiten Tag besser schmeckt als am ersten", "frisches Brot, noch warm", "alles, was scharf ist", "etwas Süßes, und zwar zuerst")
    private val force = listOf("force.yes", "force.no", "force.open")
    private fun <T> Person.own(list: List<T>, salt: Int): T = list[((id.value.hashCode() xor salt) and 0x7fffffff) % list.size]

    fun answer(w: WorldState, chat: Chat, p: Person, r: Reading, say: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer {
        fun plain(key: String, vararg facts: Pair<String, String>) = say("talk.$key", facts)
        val familiar = ChatDesk.familiar(w, p.id); val partner = ChatDesk.partner(w, p.id); val friend = ChatDesk.friend(w, p.id)
        val staff = ChatDesk.staff(w).any { it.id == p.id }
        val fleet = r.fleet?.let { w.fleetsById[it] } ?: w.ships.find { it.commanderId == p.id }?.let { w.fleet(it.fleetId) }?.takeIf { w.attended(it) } ?: w.fleets.firstOrNull { w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() }
        val ships = fleet?.let { w.shipsByFleet[it.id] }.orEmpty()
        val command = ChatDesk.leads(w, p)
        val place = r.system ?: chat.context.system
        return when (val id = r.theme) {
            // Private matters are told to people who are close. Everybody else gets a polite answer.
            "family", "siblings", "childhood", "children", "likeme", "kiss", "miss" -> when {
                id == "miss" -> plain(if (partner) "miss.partner" else if (friend) "miss.friend" else "miss.other")
                id == "kiss" -> plain(if (partner) "kiss.partner" else "kiss.other")
                !familiar -> plain("private")
                id == "children" -> if (GalacticCalendar.age(p, w.hour) < 18) plain("private") else plain(p.own(listOf("children.later", "children.open", "children.no"), 3))
                id == "likeme" -> ChatDesk.shared(w, p.id).firstOrNull { it.note != null && it.impact > 0 }?.let { plain("likeme.shared", "note" to it.note!!) } ?: plain("likeme")
                else -> plain(id!!, "place" to w.system(p.origin).name)
            }
            "loveme" -> plain(if (partner) "loveme.yes" else "loveme.no")
            "angry" -> if (ChatDesk.hurt(w, p)) plain("angry.yes") else plain("angry.no")
            "dish" -> plain("dish", "what" to p.own(dishes, 11))
            "fear" -> plain(if (partner) "fear.partner" else if (friend) "fear.friend" else "fear.other")
            "ifworst" -> plain(if (friend) "ifworst.friend" else "ifworst")
            "work" -> plain(if (p.condition.stress >= 50) "work.hard" else "work", "duty" to p.duty)
            "boss" -> w.relationshipsByPerson[p.id].orEmpty().filter { it.to != w.playerId && it.to !in w.hidden && (RelationshipType.RIVAL in it.types || it.rivalry >= 35) }.maxByOrNull { it.rivalry }?.let { w.peopleById[it.to] }
                ?.let { plain("boss.rival", "who" to it.name) } ?: plain("boss")
            "newjob" -> say("goal.${(p.goals.maxByOrNull { it.weight }?.kind ?: GoalKind.TRAIN).name}", emptyArray())
            "myplace" -> plain("myplace", "advice" to ChatDesk.advice(w, p))
            "nice" -> ChatDesk.shared(w, p.id).firstOrNull { it.note != null && it.impact > 0 }?.let { plain("nice.shared", "note" to it.note!!, "date" to ChatDesk.date(it.hour)) } ?: plain("nice", "what" to ChatDesk.hobby(p))
            "alive" -> plain(if (p.condition.health < 70) "alive.hurt" else "alive")
            "warend" -> plain("warend", "front" to balance(w))
            "sleep" -> plain(if (p.condition.stress >= 50) "sleep.bad" else "sleep")
            "believe" -> plain(if (familiar) "believe" else "believe.duty")
            "force" -> plain(p.own(force, 7))
            "home" -> plain(if (p.locationId == p.origin) "home.here" else "home", "place" to w.system(p.origin).name)
            "holiday" -> plain(if (familiar) "holiday" else "holiday.duty", "place" to w.system(p.origin).name)
            "birthday" -> p.birthHour?.let { plain("birthday", "date" to ChatDesk.date(it), "note" to "${GalacticCalendar.age(p, w.hour)}") } ?: plain("birthday.none")
            "others" -> w.relationshipsByPerson[p.id].orEmpty().filter { it.to != w.playerId && it.to !in w.hidden && it.to !in w.unmet && it.trust + it.sympathy >= 60 }.maxByOrNull { it.trust + it.sympathy }?.let { w.peopleById[it.to] }
                ?.let { plain(if (it.id in w.captivity) "others.missing" else if (it.condition.health < 70) "others.hurt" else "others", "who" to it.name) } ?: plain("others.none")
            "thinking" -> w.rendezvous.find { it.personId == p.id }?.let { plain("thinking.date", "when" to ChatDesk.moment(w, it.hour)) } ?: plain(if (partner) "thinking.partner" else "thinking", "duty" to p.duty)
            "lost", "vent", "unheard", "quit", "sorryhear" -> plain("$id${if (friend) ".friend" else ""}")
            "rest", "help.offer", "cheer", "careful" -> plain(id, "duty" to p.duty)
            // ---- duty: figures of the real ships, or an honest "not my task"
            "ammo", "fuel", "stores", "hull" -> if (id == "fuel" && r.system != null && staff) answer(w, chat, p, r.copy(theme = "travel"), say) else when {
                command != null -> WarDesk.fleets(w, command).flatMap { w.shipsByFleet[it.id].orEmpty() }.takeIf { it.isNotEmpty() }?.let { figures(id, it, plain = ::plain) } ?: plain("nofleet")
                (staff || ChatDesk.supervisors(w).any { it.id == p.id }) && ships.isNotEmpty() -> figures(id, ships, ::plain)
                else -> plain("notmine")
            }
            "morale" -> if (ships.isEmpty() || !staff) plain("notmine") else {
                val missing = ships.sumOf { it.missingCrew }
                val lost = w.battleReports.lastOrNull { b -> w.hour - b.endHour < 10 * 24 && fleet!!.id in b.attackerFleetIds + b.defenderFleetIds }
                plain(when { lost != null && lost.victorFactionId != w.player.factionId -> "morale.low"; missing > ships.sumOf { it.profile.crew } / 12 -> "morale.thin"; lost != null -> "morale.high"; else -> "morale" },
                    "place" to (lost?.let { w.system(it.systemId).name } ?: ""), "stock" to "$missing")
            }
            "crewtrouble" -> if (ships.isEmpty() || !staff) plain("notmine") else ships.sumOf { it.missingCrew }.let { n -> if (n == 0) plain("crew.fine") else plain("crew.missing", "stock" to "$n", "ship" to ships.maxBy { it.missingCrew }.name) }
            "needs", "hardest" -> if (command != null) (if (id == "hardest" && command.help == null) say("front", arrayOf("front" to ChatDesk.front(w))) else need(w, command, ::plain)) else say("advice", arrayOf("advice" to ChatDesk.advice(w, p)))
            "doing" -> if (command != null) need(w, command, ::plain) else plain(if (p.condition.stress >= 50) "doing.hard" else "doing")
            "handle" -> {
                // What is needed most and can be ordered here and now comes first.
                val kinds = listOfNotNull(Intent.SUPPLY.takeIf { ships.any { it.stock < 60 } }, Intent.REPAIR.takeIf { ships.any { it.damage >= 10 } }, Intent.SUPPLY.takeIf { ships.any { it.stock < 98 } }, Intent.CREW.takeIf { ships.any { it.missingCrew > 0 } }).distinct()
                if (!staff) plain("handle.private") else if (kinds.isEmpty()) plain("handle.none") else kinds.map { ChatDesk.order(w, p, r.copy(intent = it, theme = null), say) }.let { all -> all.firstOrNull { it.proposal != null } ?: all.first() }
            }
            "avoid" -> {
                val own = w.fleets.filter { w.attended(it) }.map { it.id }.toSet()
                w.battleReports.lastOrNull { (it.attackerFleetIds + it.defenderFleetIds).any { f -> f in own } }?.let { plain("avoid", "place" to w.system(it.systemId).name) } ?: plain("avoid.none")
            }
            "ready", "against" -> if (!staff && command == null) plain("notmine") else if (place == null) say("order.where", emptyArray()) else attack(w, p, fleet, place, id == "against", ::plain)
            "travel" -> if (place == null && chat.context.theme == "mycareer") mine(w, say, ::plain, soon = true) else if (fleet == null || place == null) say("when.none", emptyArray()) else if (fleet.systemId == place && fleet.voyage == null) plain("travel.here", "place" to w.system(place).name)
                else Rules.flight(w, w.playerId, fleet.id, place, allowHostileDestination = true).let { q -> (q as? Quote.Available)?.value?.let { plain("travel", "place" to w.system(place).name, "fleet" to fleet.name, "when" to span(it.hours), "stock" to "${it.fuel}") }
                    ?: say("order.refused", arrayOf("reason" to ChatDesk.reason((q as Quote.Blocked).reason))) }
            "abort" -> {
                val open = chat.messages.lastOrNull { it.proposal?.state == ProposalState.OPEN }
                if (open == null) plain("abort.none") else say("order.dropped", emptyArray()).copy(change = { x -> ChatDesk.drop(x, chat.id, open.id) })
            }
            "strongest" -> ships.maxByOrNull { WeaponCatalog.of(it.hullId).length.toLong() * it.condition }?.takeIf { staff }?.let { s -> plain("strongest", "ship" to s.name, "class" to (w.hullsById[s.hullId]?.name ?: "Kriegsschiff"), "hull" to "${s.condition}") } ?: plain("notmine")
            "worst" -> ships.minByOrNull { minOf(it.condition, it.stock) }?.takeIf { staff }?.let { s -> plain(if (s.condition > 90 && s.stock > 90) "worst.fine" else "worst", "ship" to s.name, "hull" to "${s.condition}", "stock" to "${s.stock}") } ?: plain("notmine")
            "ships" -> w.shipyards.filter { w.canCommission(w.playerId, it) && w.autonomous(it.organizationId) == null }.maxByOrNull { it.slots - w.activeOrdersAt(it.id).size }?.let { y ->
                plain("ships", "place" to y.name, "stock" to "${(y.slots - w.activeOrdersAt(y.id).size).coerceAtLeast(0)}", "note" to "${w.account.balance.credits}") } ?: plain("ships.none")
            "whom" -> ChatDesk.leaders(w).filter { it.id != p.id }.take(2).map { it.name }.let { if (it.isEmpty()) plain("whom.none") else plain("whom", "who" to it.joinToString(" oder ")) }
            "mycareer" -> mine(w, say, ::plain)
            else -> plain(id!!)
        }
    }

    private fun span(hours: Int) = if (hours < 48) "$hours Stunden" else "${(hours + 12) / 24} Tage"

    private fun figures(id: String, ships: List<Ship>, plain: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer {
        fun value(s: Ship) = when (id) { "ammo" -> s.systems.ammo; "fuel" -> s.systems.fuel; "hull" -> s.condition; else -> s.systems.supply }
        val low = ships.minBy(::value)
        return plain(if (value(low) >= 90) "figures.full" else if (value(low) < 40) "figures.low" else "figures", arrayOf("what" to when (id) { "ammo" -> "Munition"; "fuel" -> "Treibstoff"; "hull" -> "Hülle"; else -> "Vorräte" },
            "ship" to low.name, "stock" to "${value(low)}", "ready" to "${ships.sumOf(::value) / ships.size}"))
    }

    private fun need(w: WorldState, c: SectorCommand, plain: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer {
        val place = c.help?.let { w.system(it).name }
        val ships = WarDesk.fleets(w, c).flatMap { w.shipsByFleet[it.id].orEmpty() }
        return when {
            place != null -> plain("need.help", arrayOf("place" to place))
            ships.isEmpty() -> plain("need.ships", emptyArray())
            ships.sumOf { it.condition } / ships.size < 75 -> plain("need.repair", arrayOf("hull" to "${ships.sumOf { it.condition } / ships.size}"))
            c.campaign != null -> plain("need.busy", arrayOf("place" to w.system(c.campaign!!.target).name))
            else -> plain("need.none", arrayOf("ships" to if (ships.size == 1) "ein Schiff" else "${ships.size} Schiffe"))
        }
    }

    /** The same forecast as on the planning page, put into words. */
    private fun attack(w: WorldState, p: Person, fleet: Fleet?, place: EntityId, doubts: Boolean, plain: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer): ChatDesk.Answer {
        val name = "place" to w.system(place).name
        if (fleet == null) return plain("nofleet", emptyArray())
        if (!MilitaryRules.isHostileFaction(w, w.player.factionId, w.system(place).controllerId)) return plain("ready.own", arrayOf(name))
        val troops = w.groundFormations.filter { it.embarkedFleetId == fleet.id && w.canCommandGround(w.playerId, it) }.map { it.id }.toSet()
        val view = OperationDesk.outlook(w, w.playerId, OperationKind.CONQUEST, place, setOf(fleet.id), troops)
        val odds = view.space
        val space = if (odds == null) "Im Orbit ist kein Gegner gemeldet" else "Im Orbit sehe ich ${odds.minWinPct} bis ${odds.maxWinPct} Prozent"
        val risk = view.risks.firstOrNull()?.removeSuffix(".")
        return if (doubts) (if (risk == null) plain("against.none", arrayOf(name)) else plain("against", arrayOf(name, "reason" to view.risks.take(2).joinToString(" ") { if (it.endsWith(".")) it else "$it." })))
            else plain(if (odds != null && odds.maxWinPct < 50) "ready.no" else if (troops.isEmpty()) "ready.orbit" else "ready.yes", arrayOf(name, "note" to space, "when" to span(view.hours)))
    }

    private fun mine(w: WorldState, say: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer, plain: (String, Array<out Pair<String, String>>) -> ChatDesk.Answer, soon: Boolean = false): ChatDesk.Answer {
        val (membership, rank) = w.membershipsByPerson[w.playerId].orEmpty().mapNotNull { m -> w.ranksById[m.rankId]?.let { m to it } }.maxByOrNull { it.second.level } ?: return plain("mycareer.none", emptyArray())
        val next = w.ranks.firstOrNull { it.track == rank.track && it.level == rank.level + 1 } ?: return plain("mycareer.top", arrayOf("rank" to rank.name))
        val days = (next.serviceHours - (w.hour - membership.joinedHour) + 23) / 24
        val missing = listOfNotNull(days.takeIf { it > 0 }?.let { "noch $it Tage Dienstzeit" }, (next.experience - w.player.condition.experience).takeIf { it > 0 }?.let { "$it Erfahrung" })
        if (soon && days > 0) return plain("mycareer.when", arrayOf("when" to if (days == 1L) "einem Tag" else "$days Tagen"))
        return plain(if (missing.isEmpty()) "mycareer.ready" else "mycareer", arrayOf("rank" to next.name, "note" to missing.joinToString(" und ")))
    }

    private fun balance(w: WorldState): String {
        val own = w.player.factionId
        val lost = w.systems.count { it.ownerId == own && it.controllerId != own }; val taken = w.systems.count { it.ownerId != own && it.controllerId == own }
        fun count(n: Int) = if (n == 1) "ein System" else "$n Systeme"
        return when { lost == 0 && taken == 0 -> "Die Linien stehen, wo sie standen"; lost == 0 -> "Wir haben ${count(taken)} dazugewonnen"; taken == 0 -> "Wir haben ${count(lost)} verloren"
            taken > lost -> "Wir haben ${count(taken)} gewonnen und ${count(lost)} verloren"; else -> "Wir haben ${count(lost)} verloren und ${count(taken)} gewonnen" }
    }
}

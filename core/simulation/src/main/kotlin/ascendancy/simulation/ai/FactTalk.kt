package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Questions with one right answer: how many ships, whose world, what day, what lies in the yard. They are recognised by the thing that is asked for and
 * answered with figures of this hour. What the asked person cannot know is left to the ordinary answers.
 */
internal object FactTalk {
    private const val ASK = "(?:und |also |aber |sag mal |sagen sie |sagen sie mir |sag mir |weisst du |wissen sie |koennen sie mir sagen |kannst du mir sagen |mal |bitte |hey |gut |ok |okay )*"
    private fun ask(rest: String) = Regex("^ $ASK$rest")
    private val rules: List<Triple<Fact, Intent, Regex>> = listOf(
        Triple(Fact.CLOCK, Intent.WHEN, Regex("\\b(?:welcher tag|welchen tag|welches datum|den wievielten|der wievielte|wie spaet|wie viel uhr|wieviel uhr)\\b.*\\b(?:ist|haben|heute|es)\\b")),
        Triple(Fact.LOST, Intent.FRONT, Regex("\\b(?:welche|wie viele) (?:systeme|welten|planeten|gebiete)\\b.*\\b(?:verloren|gewonnen|erobert|zurueckerobert|zurueckgewonnen|zurueckgeholt|eingebuesst)\\b")),
        Triple(Fact.FIGHTS, Intent.FRONT, Regex("\\bwo (?:greift|schlaegt|wird|steht|kaempft) (?:der feind|der gegner|die konfoederation)\\b|\\bwo (?:wird|werden|toben|laufen|gibt es|sind|finden)\\b.*\\b(?:gekaempft|kaempfe|gefechte|schlachten|angegriffen|gefochten)\\b|\\b(?:welche|wie viele) (?:systeme|welten|planeten|gebiete)\\b.*\\b(?:bedroht|gefahr|umkaempft|blockiert|belagert|gefaehrdet|angegriffen)\\b|\\bwo (?:brennt es|ist es) (?:gerade |zurzeit )?(?:am gefaehrlichsten|an der front|am schlimmsten)\\b")),
        Triple(Fact.OWNER, Intent.FRONT, Regex("\\bwem gehoert\\b|\\bwer (?:haelt|kontrolliert|beherrscht|besitzt|regiert|hat die kontrolle ueber|sitzt auf|hat)\\b|\\b(?:gehoert|ist|bleibt|haben wir)\\b.*\\b(?:zu uns|uns|in unserer hand|noch frei|republikanisch|unter unserer kontrolle|verloren|gefallen)\\b")),
        Triple(Fact.CHIEF, Intent.WHO, Regex("\\bwer (?:fuehrt|kommandiert|befehligt|leitet|hat das kommando|hat das sagen)\\b.*\\b(?:regiment|truppen?|verband|flotte|schiffe?|geschwader|garnison|einheit)\\b|\\bwer (?:ist|war) (?:der |die )?(?:kommandant|kommandantin|kapitaen|befehlshaber|befehlshaberin)\\b")),
        Triple(Fact.STAFF, Intent.WHO, Regex("\\bwer (?:sitzt|ist|gehoert|arbeitet|dient|ist alles|gehoert alles)\\b.*\\b(?:im stab|zum stab|in meinem stab|meinem stab|zu meinem stab)\\b|\\bwen habe? ich im stab\\b")),
        Triple(Fact.TROOPS, Intent.STATUS, Regex("\\bwie viele? (?:soldaten|truppen|mann|klone|kaempfer|leute)\\b(?!.*\\b(?:gefallen|verloren|tot|gestorben|verwundet)\\b)|\\bwie stark (?:ist|sind) (?:das regiment|die truppen|unsere truppen|unser regiment|die bodentruppen)\\b")),
        Triple(Fact.WINGS, Intent.STATUS, Regex("\\bwie viele? (?:jaeger|staffeln|bomber|jagdmaschinen|maschinen|jagdstaffeln)\\b")),
        Triple(Fact.SHIPS, Intent.STATUS, Regex("\\bwie viele? (?:schiffe|kreuzer|einheiten)\\b(?!.*\\b(?:verloren|zerstoert|gesunken|vernichtet)\\b)|\\bwie (?:gross|stark) ist (?:unser|der|die|unsere|ihr|dein|deine|ihre) (?:verband|flotte|geschwader)\\b|\\b(?:aus )?welche[nrs]? schiffe[n]? (?:besteht|haben wir|gehoeren|unterstehen|fuehren|sind|zaehlen)\\b|\\b(?:zaehl\\w*|nenn\\w*|list\\w*)\\b.*\\bschiffe\\b")),
        Triple(Fact.YARD, Intent.REPAIR_STATE, Regex("\\bwas (?:wird|baut|bauen|liegt|ist|haben wir)\\b.*\\b(?:werft|im bau|gebaut|auf kiel)\\b|\\bwann (?:ist|wird|kommt|sind)\\b.*\\b(?:neubau|neue schiff|neuen schiffe|neue kreuzer|neue fregatte|naechste schiff)\\b|\\bworan (?:baut|arbeitet) die werft\\b|\\bsind .*\\bwerftplaetze\\b|\\bfreie werftplaetze\\b")),
        Triple(Fact.AFFORD, Intent.TALK, Regex("\\b(?:schiff|schiffe|kreuzer|fregatte|korvette|zerstoerer|neubau|staffel|venator|arquitens|acclamator)\\b.*\\b(?:leisten|bezahlen|bezahlbar|drin|finanzieren)\\b|\\b(?:reicht|reichen) (?:das geld|die credits|unsere mittel|die mittel|unser guthaben) fuer\\b")),
        Triple(Fact.ACCOUNT, Intent.ECONOMY, Regex("\\bwie viele? (?:geld|credits|mittel|guthaben|legierung)\\b|\\b(?:kontostand|dienstkonto|finanzen|guthaben|kassenstand)\\b|\\b(?:in der kasse|auf dem konto)\\b")),
        Triple(Fact.ENEMY, Intent.FRONT, Regex("\\bwas (?:hat|haben|plant|planen|macht|machen|tut|tun|will|wollen|treibt|unternimmt)\\b.*\\b(?:feind|gegner|separatisten|konfoederation|andere seite|gegenseite|dooku)\\b")),
        Triple(Fact.AIM, Intent.FRONT, Regex("\\b(?:welches|was ist|was sind|wie lautet)\\b.*\\b(?:unser|unsere|wir|das) ?(?:ziel|ziele|strategie|verfolgen)?\\b.*\\b(?:ziel|ziele|strategie|verfolgen)\\b|\\bwelche strategie\\b|\\bwelches ziel (?:verfolgen|haben)\\b")),
    )
    private val look = Regex("\\b(?:lage|lagebericht|aussieht|sieht es|steht es|ist los|passiert|zustand)\\b")
    private val fleets = Regex("\\bwo (?:liegt|steht|ist|befindet sich|bleibt|haengt|kreuzt) (?:gerade |zurzeit |eigentlich )?(?:der|unser|die|unsere|mein|meine) (?:verband|flotte|geschwader|kampfgruppe)\\b|\\bwo (?:liegen|stehen|sind) (?:gerade |zurzeit )?(?:unsere|die|meine) schiffe\\b")
    private val here = Regex("\\bin welchem (?:system|sektor|orbit)\\b.*\\bwir\\b|\\bwo (?:sind|befinden|liegen|stehen|stecken) wir\\b|\\bueber welchem planeten\\b.*\\bwir\\b|\\b(?:unsere|eure|ihre) (?:aktuelle )?position\\b")

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        // One sentence, or a greeting and one sentence.
        val parts = text.split(Regex("[.!?;\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }
        val main = parts.filter { Intents.read(w, it, null).intent !in setOf(Intent.GREETING, Intent.ACK, Intent.THANKS) || parts.size == 1 }
        val one = main.singleOrNull() ?: return null
        val s = Intents.plain(one); val named by lazy { Intents.read(w, one, chat.topic) }
        if (here.containsMatchIn(s)) return named.copy(intent = Intent.LOCATION, theme = null, mission = null, fact = Fact.PLACE)
        if (fleets.containsMatchIn(s)) return named.copy(intent = Intent.WHERE, theme = null, mission = null, fact = Fact.PLACE)
        if (Regex("\\bwie viele?\\b.*\\b(?:verloren|gefallen|zerstoert|gestorben|umgekommen|eingebuesst|draufgegangen)\\b").containsMatchIn(s) && !Regex("\\b(?:systeme|welten|planeten)\\b").containsMatchIn(s)) return named.copy(intent = Intent.OUTCOME, theme = null, mission = null)
        for ((fact, intent, rule) in rules) if (rule.containsMatchIn(s)) {
            if (fact == Fact.OWNER && named.system == null) continue
            if (fact == Fact.CHIEF && named.person != null) continue
            // "Wie viel Geld hast du?" is about somebody's own pocket.
            if (fact == Fact.ACCOUNT && Regex("\\b(?:hast du|haben sie|dein|deine|brauchst|leihen|leihst)\\b").containsMatchIn(s)) continue
            return named.copy(intent = intent, theme = if (fact == Fact.AFFORD) "ships" else null, mission = null, fact = fact)
        }
        // "Wie ist die Lage bei Kuat?" is about Kuat and not about the whole war.
        if (named.system != null && named.person == null && named.ship == null && look.containsMatchIn(s) && ask("(?:wie|was|gib|geben sie|bitte|status|lage)\\b").containsMatchIn(s)) return named.copy(intent = Intent.FRONT, theme = null, mission = null, fact = Fact.WORLD)
        return null
    }

    /** The meaning is clear, but not yet which figure answers it: a place that was named, or the word "wo", decides. */
    fun complete(r: Reading, text: String): Reading {
        if (r.fact != null || r.actionBlock != null) return r
        val s = Intents.plain(text); val asks = text.trimEnd().endsWith('?') || Regex("^ (?:wo|welche|wer|was|wie|gibt es|wird|ist|sind)\\b").containsMatchIn(s)
        return when (r.intent) {
            Intent.FRONT -> if (r.system != null) r.copy(fact = Fact.WORLD) else if (asks && Regex("\\b(?:wo|welche|welcher|welches|kaempfe|gekaempft|umkaempft|bedroht|besetzt)\\b").containsMatchIn(s)) r.copy(fact = Fact.FIGHTS) else r
            Intent.WHERE -> if (r.person == null && r.ship == null) r.copy(fact = Fact.PLACE) else r
            Intent.WHO -> if (r.person == null && r.ship == null && r.system == null) r.copy(fact = if (Regex("\\b(?:stab|zusammen|arbeite|team|offiziere|leute)\\b").containsMatchIn(s)) Fact.STAFF else Fact.CHIEF) else r
            Intent.ECONOMY -> if (r.system == null && Regex("\\b(?:geld|credits|konto\\w*|mittel|kasse|budget|finanz\\w*|leisten|fluessig|einnahmen|ausgaben|kostet|zuteilung|legierung)\\b").containsMatchIn(s)) r.copy(fact = Fact.ACCOUNT) else r
            Intent.STATUS -> if (r.ship == null && Regex("\\b(?:ueberblick|verband|flotte|schiffe|aufgestellt)\\b").containsMatchIn(s)) r.copy(fact = Fact.SHIPS) else r
            else -> r
        }
    }

    // ---- answers ---------------------------------------------------------------------------------------------------

    private val words = listOf("Kein", "Ein", "Zwei", "Drei", "Vier", "Fünf", "Sechs", "Sieben", "Acht", "Neun", "Zehn")
    private fun list(names: List<String>, max: Int = 4) = if (names.size <= max) names.dropLast(1).joinToString(", ").let { if (it.isEmpty()) names.last() else "$it und ${names.last()}" } else names.take(max).joinToString(", ") + " und ${names.size - max} weitere"
    private fun n(value: Long) = "%,d".format(java.util.Locale.GERMANY, value)

    fun answer(w: WorldState, chat: Chat, p: Person, r: Reading): ChatDesk.Answer? {
        val near = ChatDesk.familiar(w, p.id); fun you(a: String, b: String) = if (near) a else b
        val command = ChatDesk.leads(w, p); val staff = ChatDesk.staff(w).any { it.id == p.id } || StaffDesk.officers(w).any { it.id == p.id }
        val own = if (command != null) WarDesk.fleets(w, command) else if (staff) w.fleets.filter { w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() } else emptyList()
        val ships = own.flatMap { w.shipsByFleet[it.id].orEmpty() }
        val text: String? = when (r.fact) {
            null -> null
            Fact.CLOCK -> GalacticCalendar.date(w.hour).let { d -> "Heute ist der ${d.day}.${d.month}., ${listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")[(w.hour / 24 % 7).toInt()]}, ${w.hour % 24} Uhr Bordzeit. Tag ${w.hour / 24 + 1} seit ${you("deinem", "Ihrem")} Dienstantritt." }
            Fact.SHIPS -> if (ships.isEmpty()) null else "${words.getOrElse(ships.size) { "${ships.size}" }} ${if (ships.size == 1) "Schiff" else "Schiffe"}${if (own.size > 1) " in ${own.size} Verbänden" else ""}: ${list(ships.sortedByDescending { it.profile.strength }.map { it.name })}. " + ships.count { it.readiness < 60 }.let { if (it == 0) "Alle sind einsatzbereit, im Mittel ${ships.sumOf { it.readiness } / ships.size} Prozent." else "Davon ${if (it == 1) "ist eins" else "sind $it"} nicht einsatzbereit." }
            Fact.TROOPS -> troops(w, p, command, staff)
            Fact.WINGS -> { val ids = ships.map { it.id }.toSet(); val wings = w.squadrons.filter { it.carrierShipId in ids }; if (ships.isEmpty()) null else if (wings.isEmpty()) "Keine. Unsere Schiffe haben im Moment 0 Staffeln an Bord." else "${wings.size} ${if (wings.size == 1) "Staffel" else "Staffeln"} mit zusammen ${wings.sumOf { it.strength }} Maschinen." }
            Fact.PLACE -> place(w, p, own)
            Fact.OWNER -> r.system?.let { owner(w, it) }
            Fact.WORLD -> r.system?.let { world(w, it) }
            Fact.NAME, Fact.RANK, Fact.SHIP, Fact.DUTY, Fact.AGE, Fact.SIDE, Fact.SUPERIOR, Fact.SELF, Fact.DONE, Fact.REAL, Fact.FOREIGN, Fact.ALONE, Fact.AWAY, Fact.RELIEF, Fact.DISLIKE -> PersonTalk.answer(w, chat, p, r)
            Fact.CHANCE -> r.system?.let { FollowUp.chance(w, it, own) }
            Fact.MEANT -> Pointers.answer(w, chat, p, r)
            Fact.FIGHTS -> fights(w)
            Fact.LOST -> lost(w)
            Fact.ACCOUNT -> if (!staff && ChatDesk.supervisors(w).none { it.id == p.id }) null else Stockroom.of(w).let { s -> "${n(w.account.balance.credits)} Credits, ${n(w.account.balance.alloy)} Legierung und ${n(w.account.balance.fuel)} Treibstoff im Dienstkonto." + (s.warning?.let { " Achtung: $it." } ?: s.lines.first().daily.let { if (it >= 0) " Es kommt mehr herein, als hinausgeht." else " Pro Tag gehen etwa ${n(-it)} Credits hinaus." }) }
            Fact.AFFORD -> if (!staff) null else afford(w)
            Fact.YARD -> if (!staff) null else yard(w)
            Fact.STAFF -> (ChatDesk.staff(w) + StaffDesk.officers(w)).distinctBy { it.id }.let { all -> if (all.isEmpty()) "Zurzeit niemand. ${you("Du hast", "Sie haben")} noch keinen Stab." else "Im Stab sind ${list(all.map { it.name }, 6)}." }
            Fact.CHIEF -> chief(w, r, chat)
            Fact.AIM -> Strategy.of(w, p.factionId).let { v -> "${v.aim.label}. ${v.aim.text} ${v.facts.first()}." }
            // Only what can be seen from outside.
            Fact.ENEMY -> w.factions.firstOrNull { MilitaryRules.isHostileFaction(w, p.factionId, it.id) && it.allegiance != Allegiance.NEUTRAL }?.let { f -> val v = Strategy.of(w, f.id); val fight = w.battles.firstOrNull { b -> (b.attackerFleetIds).any { id -> w.fleetsById[id]?.factionId == f.id } }
                "In die Karten sieht uns dort keiner hinein. Was ich sehe: ${v.worlds} Welten" + (if (v.lost > 0) ", ${v.lost} eigene verloren" else "") + "." + (fight?.let { " Gerade greifen sie bei ${w.system(it.systemId).name} an." } ?: if (v.blockaded > 0) " ${v.blockaded} ihrer Welten sind blockiert." else " Im Moment sehe ich keinen laufenden Angriff.") }
        }
        return text?.let { ChatDesk.Answer(it) }
    }

    private fun troops(w: WorldState, p: Person, command: SectorCommand?, staff: Boolean): String? {
        val own = w.groundFormations.filter { f -> if (command != null) f.factionId == p.factionId && f.commanderId == p.id else staff && w.canCommandGround(w.playerId, f) }
        if (own.isEmpty()) return if (staff) "0 Soldaten unter eigenem Befehl. Zurzeit untersteht uns kein Regiment." else null
        val men = own.sumOf { it.manpower }
        return "${n(men.toLong())} Soldaten in ${own.size} ${if (own.size == 1) "Regiment" else "Regimentern"}: ${list(own.map { it.name }, 2)}, Bereitschaft ${own.sumOf { it.readiness } / own.size} Prozent."
    }

    private fun place(w: WorldState, p: Person, own: List<Fleet>): String? {
        val fleet = w.ships.find { it.commanderId == p.id }?.let { w.fleetsById[it.fleetId] } ?: p.aboard?.let { w.fleetsById[it] } ?: own.firstOrNull() ?: return "Ich bin auf ${w.system(p.locationId).name}."
        val v = fleet.voyage ?: return "${fleet.name} liegt bei ${w.system(fleet.systemId).name}." + (w.activeBattleForFleet(fleet.id)?.let { " Wir stehen im Gefecht." } ?: "")
        return "${fleet.name} ist unterwegs nach ${w.system(v.legs.last()).name}, Ankunft ${ChatDesk.moment(w, v.arrivalHour)}."
    }

    private fun side(w: WorldState, faction: EntityId) = w.factions.firstOrNull { it.id == faction }?.name ?: "niemand"
    private fun owner(w: WorldState, id: EntityId): String { val s = w.system(id)
        val sky = s.orbitalControllerId?.takeIf { it != s.controllerId }?.let { " Den Orbit hält ${side(w, it)}." }.orEmpty()
        return "${s.name} wird von ${side(w, s.controllerId)} gehalten." + (if (s.ownerId != s.controllerId) " Vor der Besetzung gehörte die Welt zu ${side(w, s.ownerId)}." else "") + sky }

    private fun world(w: WorldState, id: EntityId): String { val s = w.system(id); val e = s.economy; val mine = s.controllerId == w.player.factionId
        val fleets = w.fleets.count { it.systemId == id && it.voyage == null && it.factionId == w.player.factionId && w.shipsByFleet[it.id].orEmpty().isNotEmpty() }
        val now = when { w.battles.any { it.systemId == id } -> "Über ${s.name} wird gerade gekämpft."; w.groundOperations.any { it.systemId == id } -> "Auf ${s.name} wird am Boden gekämpft."; id in w.blockades -> "${s.name} ist blockiert."; !mine -> "${s.name} wird von ${side(w, s.controllerId)} gehalten."; else -> "${s.name} ist in unserer Hand und ruhig." }
        val more = if (mine) listOfNotNull(if (fleets == 0) "Eigene Schiffe stehen dort keine" else "Dort ${if (fleets == 1) "steht ein eigener Verband" else "stehen $fleets eigene Verbände"}", e?.let { if (it.shortage) "es fehlt an Nachschub" else "Sicherheit ${it.security} Prozent" }).joinToString(", ") + "." else "Was dort steht, ist von hier aus nicht sicher zu sagen."
        return "$now $more" }

    private fun hot(w: WorldState) = w.systems.filter { s -> w.battles.any { it.systemId == s.id } || w.groundOperations.any { it.systemId == s.id } || s.id in w.blockades || s.occupied }
    private fun fights(w: WorldState): String { val battles = w.systems.filter { s -> w.battles.any { it.systemId == s.id } || w.groundOperations.any { it.systemId == s.id } }; val closed = w.systems.filter { it.id in w.blockades && it !in battles }; val held = hot(w).filter { it !in battles && it !in closed }
        return listOfNotNull(if (battles.isEmpty()) "Im Moment wird nirgends offen gekämpft." else "Gekämpft wird bei ${list(battles.map { it.name })}.", if (closed.isEmpty()) null else "Blockiert ${if (closed.size == 1) "ist" else "sind"} ${list(closed.map { it.name })}.", if (held.isEmpty()) null else "Besetzt ${if (held.size == 1) "ist" else "sind"} ${list(held.map { it.name })}.").joinToString(" ") }

    private fun lost(w: WorldState): String { val mine = w.player.factionId; val gone = w.systems.filter { it.ownerId == mine && it.controllerId != mine }; val won = w.systems.filter { it.ownerId != mine && it.controllerId == mine }
        return (if (gone.isEmpty()) "Verloren haben wir keine Welt." else "Verloren: ${list(gone.map { it.name })}.") + if (won.isEmpty()) "" else " Gewonnen: ${list(won.map { it.name })}." }

    private fun afford(w: WorldState): String { val money = w.account.balance
        val open = w.hulls.filter { h -> money.covers(h.cost) && w.shipyards.any { y -> w.canCommission(w.playerId, y) && NavalCatalog.permitted(w, y, h) } }.sortedByDescending { it.cost.credits }
        val slots = w.shipyards.filter { w.canCommission(w.playerId, it) }.sumOf { (it.slots - w.activeOrdersAt(it.id).size).coerceAtLeast(0) }
        return (if (open.isEmpty()) "Mit ${n(money.credits)} Credits im Dienstkonto reicht es im Moment für keinen Neubau." else "Mit ${n(money.credits)} Credits reicht es bis zur Klasse ${open.first().name} für ${n(open.first().cost.credits)}.") + (if (slots == 0) " Frei ist aber kein Werftplatz." else " Freie Werftplätze: $slots.") }

    private fun yard(w: WorldState): String { val s = Stockroom.of(w); if (s.slots == 0) return "Uns untersteht keine Werft."
        val first = s.jobs.firstOrNull { !it.waiting } ?: return "In den Werften liegt gerade nichts. Frei sind ${s.slots - s.used} von ${s.slots} Plätzen."
        return "${s.jobs.count { !it.waiting }} in Arbeit, ${s.jobs.count { it.waiting }} wartend. Als Nächstes fertig: ${first.title}, ${first.place}, in ${first.hours!!.let { if (it < 48) "$it Stunden" else "${it / 24} Tagen" }}." }

    private fun chief(w: WorldState, r: Reading, chat: Chat): String? {
        val s = Intents.plain(chat.messages.lastOrNull { it.author == w.playerId }?.text.orEmpty())
        val ground = Regex("\\b(?:regiment|truppen?|garnison|einheit)\\b").containsMatchIn(s)
        if (ground) { val f = w.groundFormations.firstOrNull { w.canCommandGround(w.playerId, it) } ?: return null; val c = f.commanderId?.let { w.peopleById[it] }; return "${f.name}: " + if (f.commanderId == w.playerId) "das Kommando liegt bei Ihnen selbst.".let { if (chat.members.any { m -> ChatDesk.familiar(w, m) }) it.replace("Ihnen", "dir") else it } else if (c != null) "geführt von ${c.name}." else "zurzeit ohne eigenen Kommandeur." }
        val ship = r.ship?.let { id -> w.ships.find { it.id == id } }
        if (ship != null) return ship.commanderId?.let { w.peopleById[it] }?.let { "Die ${ship.name} führt ${it.name}." } ?: "Auf der ${ship.name} ist der Posten zurzeit nicht besetzt."
        val fleet = w.fleets.firstOrNull { w.attended(it) && w.shipsByFleet[it.id].orEmpty().isNotEmpty() } ?: return null
        val named = w.shipsByFleet.getValue(fleet.id).mapNotNull { x -> x.commanderId?.let { w.peopleById[it] }?.let { "${it.name} die ${x.name}" } }
        return "Den Befehl über ${fleet.name} ${if (w.canCommand(w.playerId, fleet)) if (chat.members.any { ChatDesk.familiar(w, it) }) "hast du" else "haben Sie" else "führt das Oberkommando"}." + if (named.isEmpty()) "" else " Auf den Brücken führt ${list(named, 3)}."
    }
}

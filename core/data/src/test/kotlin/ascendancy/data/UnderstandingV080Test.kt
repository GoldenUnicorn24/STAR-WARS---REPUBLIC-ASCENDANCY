package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * 72 messages as people type them, to five kinds of people. Each says which meanings are right. The same file ran against 0.7.0 as well, both
 * results are in docs/V0.8.0_PROGRESS.md. "!" in front of a line: this must never prepare an order.
 */
class UnderstandingV080Test {
    private class Line(val who: String, val before: List<String>, val text: String, val right: Set<String>, val answer: Regex? = null, val harmless: Boolean = false)
    private fun line(who: String, text: String, vararg right: String, before: List<String> = emptyList(), answer: String? = null, harmless: Boolean = false) = Line(who, before, text, right.toSet(), answer?.let { Regex(it, RegexOption.IGNORE_CASE) }, harmless)

    private val lines = listOf(
        // ---- the examples of the assignment
        line("Schülerin", "Wie steht es um deine Ausbildung?", "TRAINING", answer = "Lektion|Ausbildung|Prüfung|gelernt|geübt"),
        line("Offizier", "Was ist mit unserer letzten Patrouille?", "OUTCOME", "OPERATION", answer = "Patrouille"),
        line("Freundin", "Kannst du morgen um 10?", "MEET", "AVAILABLE", answer = "10|morgen|Zeit"),
        line("Offizier", "Wer kann diesen Auftrag übernehmen?", "WHO_CAN", answer = "frei|übernehmen|geeignet|eingeteilt"),
        line("Offizier", "Erst Vorräte sichern", "PRIORITY", "SUPPLY", answer = "Vorr|versorg"),
        line("Offizier", "Nein, bitte nicht starten", "NO", "TALK:abort", before = listOf("Bereiten Sie die Verlegung nach Naboo vor"), answer = "nicht|zurück|verworfen|gestrichen|bleib", harmless = true),
        line("Freundin", "Wie geht es dir?", "WELLBEING"),
        line("Offizier", "Was meinst du?", "ADVICE", "OPINION"),
        // ---- training and apprentices
        line("Schülerin", "Machst du Fortschritte?", "TRAINING", answer = "Lektion|Ausbildung|Prüfung|gelernt|geübt"),
        line("Schülerin", "Was hast du zuletzt gelernt?", "TRAINING"),
        line("Schülerin", "wie läuft das training", "TRAINING"),
        line("Schülerin", "Bist du bereit für die Prüfung?", "TRAINING", answer = "Prüfung|Prüfungen"),
        line("Schülerin", "Lass uns morgen um neun Taktik üben", "SERVICE:LESSON"),
        line("Schülerin", "heute kein Training bitte", "SERVICE:LESSON", "NO", harmless = true),
        // ---- typing errors
        line("Offizier", "Wie ist der Statsu der Flotte?", "STATUS"),
        line("Offizier", "brauchen wir verstärkugn", "REINFORCE", "ADVICE", "TALK:needs", "TALK:doing"),
        line("Freundin", "hast du heute abned zeit", "MEET", "AVAILABLE"),
        line("Freundin", "wie gehst dir", "WELLBEING"),
        line("Offizier", "sind die torpdeos aufgefüllt", "TALK:ammo", "STATUS", "SUPPLY"),
        line("Freundin", "enschuldige bitte wegen gestern", "APOLOGY"),
        line("Offizier", "wie lang dauret die reperatur", "WHEN_REPAIR", "REPAIR_STATE", answer = "Tag|Stund|Werft|Reparatur", harmless = true),
        line("Freundin", "dnake dir", "THANKS"),
        // ---- no order out of doubt, denial or a question
        line("Offizier", "Verlegen Sie die Flotte nicht nach Naboo", "NO", "MISSION", "UNKNOWN", "TALK:abort", harmless = true),
        line("Offizier", "Sollen wir Umbara angreifen?", "ADVICE", "TALK:ready", harmless = true),
        line("Offizier", "Greifen Sie auf keinen Fall an", "NO", "UNKNOWN", "MISSION", "TALK:abort", harmless = true),
        line("Offizier", "Warte noch mit dem Abflug", "HOLD", "NO", "TALK:abort", answer = "warte|bereit|halte|kein", harmless = true),
        line("Offizier", "Könnten wir theoretisch Naboo blockieren?", "ADVICE", "TALK:ready", harmless = true),
        line("Offizier", "Ohne meinen Befehl startet niemand", "HOLD", "NO", "ACK", answer = "Befehl|niemand|kein", harmless = true),
        // ---- what "das", "sie" and "dort" mean
        line("Offizier", "Und wie lange dauert das?", "TALK:travel", "WHEN", before = listOf("Sind wir bereit für einen Angriff auf Umbara?")),
        line("Freundin", "Was meinst du dazu?", "OPINION", "ADVICE", before = listOf("Ich überlege, Jessa Neral das Kommando zu geben")),
        line("Offizier", "Ist sie zuverlässig?", "OPINION", before = listOf("Kennen Sie Jessa Neral?")),
        line("Offizier", "Was ist dort los?", "FRONT", "OPERATION", "DIPLOMACY", "ECONOMY", before = listOf("Wie ist die Lage bei Umbara?")),
        line("Freundin", "Und bei dir?", "WELLBEING", before = listOf("Wie geht es dir?", "Mir geht es gut")),
        line("Offizier", "Warum das?", "WHY", before = listOf("Was würden Sie tun?")),
        // ---- appointments
        line("Freundin", "Passt dir Freitag um halb acht?", "MEET", "AVAILABLE"),
        line("Freundin", "Geht auch später?", "POSTPONE", "AVAILABLE", "MEET", before = listOf("Hast du morgen um 18 Uhr Zeit?")),
        line("Freundin", "übermorgen gegen 20 Uhr essen?", "MEET"),
        line("Freundin", "Ich schaffe es heute leider nicht", "CANCEL"),
        line("Freundin", "Wann hast du mal wieder frei?", "AVAILABLE"),
        line("Vorgesetzter", "Haben Sie morgen um 9 einen Moment für mich?", "MEET", "AVAILABLE"),
        // ---- duty: people, ships, stores
        line("Offizier", "Wer ist gerade frei?", "WHO_CAN", answer = "frei|eingeteilt|verfügbar"),
        line("Offizier", "Wen schlagen Sie für die Aufklärung vor?", "WHO_CAN"),
        line("Offizier", "Zuerst die Reparaturen, dann sehen wir weiter", "PRIORITY", "REPAIR", answer = "Reparatur|repar"),
        line("Offizier", "Die Besatzung geht vor", "PRIORITY", "CREW"),
        line("Offizier", "Wie voll sind die Lager?", "TALK:stores", "STATUS"),
        line("Offizier", "Reicht der Sprit bis Naboo?", "TALK:fuel", "TALK:travel"),
        line("Offizier", "Wann ist die Flotte wieder einsatzbereit?", "WHEN_REPAIR", "STATUS", "REPAIR_STATE", answer = "bereit|Tag|Stund|Werft|sofort"),
        line("Offizier", "Welches Schiff macht Ihnen Sorgen?", "TALK:worst"),
        line("Offizier", "Was steht heute an?", "PLANS", "ACTIVITY", "ADVICE"),
        line("Offizier", "Gibt es etwas, das ich wissen sollte?", "NEWS", "STATUS", "ADVICE", "TALK:needs"),
        line("Offizier", "Was ist der Stand bei den Aufträgen?", "TASKS", "OPERATION", "STATUS", answer = "Auftrag|Aufträge|Operation|Einsatz"),
        line("Offizier", "Lassen Sie die Schiffe versorgen", "SUPPLY"),
        line("Offizier", "Die Schilde der Flotte prüfen", "TALK:hull", "STATUS"),
        // ---- others in command
        line("Kommandeurin", "Können Sie Naboo sichern?", "REINFORCE", "MISSION", "TALK:ready"),
        line("Kommandeurin", "Wie viele Schiffe haben Sie noch?", "STATUS", "TALK:doing", "TALK:needs"),
        line("Kommandeurin", "Brauchen Sie Hilfe?", "TALK:doing", "TALK:needs"),
        line("Kommandeurin", "Wo wird gerade gekämpft?", "FRONT"),
        line("Vorgesetzter", "Bin ich für eine Beförderung vorgesehen?", "TALK:mycareer", "CAREER"),
        line("Vorgesetzter", "Sind Sie mit meiner Arbeit zufrieden?", "JUDGE", "RELATION", answer = "Beurteilung|zufrieden|Dienst|Leistung"),
        line("Vorgesetzter", "Was erwarten Sie von mir?", "EXPECT", "ADVICE", "TALK:needs", answer = "Auftrag|erwarte|Dienst|Lage|zuerst"),
        // ---- private life
        line("Freundin", "Mir war heute alles zu viel", "TALK:vent", "COMFORT", "WORRY"),
        line("Freundin", "Ich konnte die ganze Nacht nicht schlafen", "COMFORT", "WORRY", "TALK:sleep"),
        line("Freundin", "Woran denkst du gerade?", "TALK:thinking"),
        line("Freundin", "Bist du sauer auf mich?", "RELATION"),
        line("Freundin", "Ich hab an dich gedacht", "AFFECTION"),
        line("Freundin", "Was hast du heute so gemacht?", "PLANS", "ACTIVITY", "WELLBEING"),
        line("Freundin", "Weißt du noch, unser Abend neulich?", "MEMORY"),
        line("Freundin", "Das hat mich gefreut", "ACK", "THANKS", "TALK:hope"),
        line("Freundin", "Hast du schon mal ans Aufhören gedacht?", "TALK:newjob", "GOALS", "TALK:quit"),
        // ---- nothing to understand
        line("Offizier", "xkqj brzl fnord", "UNKNOWN", harmless = true),
        line("Freundin", "Der blaue Stuhl summt rückwärts", "UNKNOWN"),
        line("Offizier", "42", "UNKNOWN", harmless = true),
    )

    private val mira = Encounters.companion
    private fun world(): WorldState {
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner).commander())
        w = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null, memories = it.memories + CharacterMemory(0, w.playerId, EventKind.RELATIONSHIP, 4, w.player.locationId, "ein Glas in der Offiziersmesse")) else it },
            relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, mira)) it.copy(trust = 60, sympathy = 60, affection = 40, types = it.types + RelationshipType.FRIEND) else it })
        repeat(20) { w = Simulation.advance(w, 24, false).world }
        return w
    }

    /** The same campaign with Mira as the apprentice of the player, one lesson held. */
    private fun school(): WorldState {
        val draft = CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), CompanionRole.PADAWAN).let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }
        var w = OpeningScenario.create(draft.commander())
        w = w.copy(people = w.people.map { if (it.id == mira) it.copy(skills = CharacterSkills(Skill.entries.associateWith { 80 })) else it })
        w = (Simulation.dispatch(w, ServiceOrder.CloseDay(EntityId("cmd.close"), w.playerId)) as OrderResult.Applied).world
        val hour = checkNotNull(ServiceDesk.slot(w, mira, ServiceDateKind.LESSON, w.hour + 1))
        w = (Simulation.dispatch(w, ServiceOrder.Plan(EntityId("cmd.lesson"), w.playerId, mira, ServiceDateKind.LESSON, hour, MentoringFocus.TACTICS)) as OrderResult.Applied).world
        while (w.servicePlan.open.isNotEmpty()) w = Simulation.advance(w, 1, false).world
        return w
    }

    /**
     * Forty more messages, written after the rules were finished and run once before anything was changed because of them. The first result is
     * the honest one and stands in docs/V0.8.0_PROGRESS.md.
     */
    private val fresh = listOf(
        line("Schülerin", "Wie weit bist du mit deinen Lektionen?", "TRAINING"),
        line("Schülerin", "Hast du heute was gelernt?", "TRAINING"),
        line("Schülerin", "Was fehlt dir noch bis zur Prüfung?", "TRAINING"),
        line("Schülerin", "Können wir heute noch trainieren?", "SERVICE:LESSON"),
        line("Schülerin", "Du hast dich gut geschlagen", "COMPLIMENT"),
        line("Schülerin", "Macht dir der Dienst zu schaffen?", "WELLBEING", "TALK:work", "TALK:doing"),
        line("Offizier", "Wer hätte Zeit für eine Patrouille?", "WHO_CAN"),
        line("Offizier", "Wen können wir nach Naboo schicken?", "WHO_CAN"),
        line("Offizier", "Zuerst die Munition auffüllen", "PRIORITY", "SUPPLY"),
        line("Offizier", "Die Reparatur hat Vorrang", "PRIORITY"),
        line("Offizier", "Halten Sie die Flotte noch zurück", "HOLD", "NO", harmless = true),
        line("Offizier", "Bitte noch nicht aufbrechen", "HOLD", "NO", harmless = true),
        line("Offizier", "Stopp, das Ganze abblasen", "TALK:abort", "NO", "HOLD", "CANCEL", harmless = true),
        line("Offizier", "Ist die Vigilanz schon repariert?", "REPAIR_STATE", harmless = true),
        line("Offizier", "Bis wann sind wir startklar?", "REPAIR_STATE", harmless = true),
        line("Offizier", "Läuft gerade irgendein Auftrag?", "TASKS", "OPERATION"),
        line("Offizier", "Wie ging der Geleitschutz aus?", "OUTCOME"),
        line("Offizier", "Lohnt sich ein Angriff auf Umbara?", "TALK:ready", "TALK:against", "ADVICE", "OPINION", harmless = true),
        line("Offizier", "Schiffe zur Reparatur in die Werft", "REPAIR"),
        line("Offizier", "Vorräte ergänzen, bitte", "SUPPLY"),
        line("Offizier", "Wie steht es um die Moral der Truppe?", "TALK:morale"),
        line("Offizier", "Haben wir genug Treibstoff?", "TALK:fuel"),
        line("Offizier", "Was würden Sie an meiner Stelle tun?", "TALK:myplace", "ADVICE"),
        line("Offizier", "Ihre Einschätzung bitte", "ADVICE", "STATUS"),
        line("Offizier", "Das haben Sie hervorragend gelöst", "COMPLIMENT"),
        line("Kommandeurin", "Wie ist die Lage in Ihrem Sektor?", "FRONT", "STATUS", "TALK:doing"),
        line("Kommandeurin", "Halten Ihre Linien?", "TALK:doing", "STATUS", "FRONT"),
        line("Vorgesetzter", "Wie sehen Sie meine Leistung?", "JUDGE"),
        line("Vorgesetzter", "Gibt es einen neuen Auftrag für mich?", "TASKS", "EXPECT", "NEWS"),
        line("Vorgesetzter", "Ich bitte um Urlaub", "TALK:holiday"),
        line("Freundin", "Sehen wir uns am Wochenende?", "MEET"),
        line("Freundin", "Lass uns morgen Abend was kochen", "MEET"),
        line("Freundin", "Morgen wird es nichts, sorry", "CANCEL", "APOLOGY", "POSTPONE"),
        line("Freundin", "Bist du gut angekommen?", "WELLBEING", "LOCATION"),
        line("Freundin", "ich bin total kaputt", "WORRY", "COMFORT"),
        line("Freundin", "erzähl mir von deinem Tag", "WELLBEING", "ACTIVITY", "PLANS"),
        line("Freundin", "Was wünschst du dir?", "GOALS"),
        line("Freundin", "schlaf schön", "FAREWELL"),
        line("Freundin", "Denkst du manchmal an früher?", "MEMORY", "TALK:childhood", "TALK:thinking"),
        line("Freundin", "vermist du mich", "AFFECTION", "TALK:miss"),
    )

    /** Thirty more, written after the forty above had been used to improve the rules. Again run once before any change. */
    private val third = listOf(
        line("Schülerin", "Wie viele Lektionen brauchst du noch?", "TRAINING"),
        line("Schülerin", "Fühlst du dich für die Prüfung gewappnet?", "TRAINING"),
        line("Schülerin", "Heute Nachmittag üben wir Diplomatie", "SERVICE:LESSON"),
        line("Schülerin", "Ich bin stolz auf dich", "COMPLIMENT"),
        line("Offizier", "Wer von den Offizieren hat Luft?", "WHO_CAN"),
        line("Offizier", "Kümmert sich jemand um den Nachschub?", "TASKS", "WHO_CAN", "TALK:stores", "STATUS", harmless = true),
        line("Offizier", "Als Erstes bitte die Torpedos", "PRIORITY", "SUPPLY", "TALK:ammo"),
        line("Offizier", "Noch nicht angreifen", "NO", "HOLD", harmless = true),
        line("Offizier", "Der Verband bleibt, wo er ist", "HOLD", "NO", harmless = true),
        line("Offizier", "Was passiert, wenn wir Umbara blockieren?", "TALK:ready", "TALK:against", "ADVICE", harmless = true),
        line("Offizier", "Verlegen wir nach Kuat oder nicht?", "ADVICE", "MISSION", "TALK:ready", harmless = true),
        line("Offizier", "Kurs auf Naboo", "MISSION"),
        line("Offizier", "Wie lange liegt das Schiff noch in der Werft?", "REPAIR_STATE", harmless = true),
        line("Offizier", "Irgendwelche Ausfälle?", "TALK:crewtrouble", "STATUS", "OUTCOME"),
        line("Offizier", "Melden Sie mir die Lage", "STATUS", "FRONT"),
        line("Offizier", "Sind alle an Bord?", "STATUS", "TALK:morale", "TALK:crewtrouble"),
        line("Offizier", "Was hat die letzte Patrouille gebracht?", "OUTCOME"),
        line("Offizier", "Danke, das wäre alles", "THANKS", "TALK:dismiss"),
        line("Kommandeurin", "Kommen Sie allein klar?", "TALK:doing"),
        line("Kommandeurin", "Ich schicke Ihnen Schiffe, wenn nötig", "TALK:doing", "TALK:needs", "TALK:help.offer", "TALK:ships", harmless = true),
        line("Vorgesetzter", "Wann werde ich befördert?", "CAREER", "TALK:mycareer"),
        line("Vorgesetzter", "Was steht als Nächstes an?", "PLANS", "EXPECT", "ADVICE", "TASKS"),
        line("Freundin", "Hast du Samstag schon was vor?", "MEET", "AVAILABLE", "PLANS"),
        line("Freundin", "Bin gerade gelandet", "RETURN"),
        line("Freundin", "Mir geht's echt mies", "WORRY", "COMFORT", "TALK:vent"),
        line("Freundin", "Was gibt es bei dir Neues?", "NEWS", "WELLBEING"),
        line("Freundin", "Du bist mir wichtig", "AFFECTION", "TALK:means", "COMPLIMENT"),
        line("Freundin", "Können wir den Termin verlegen?", "POSTPONE"),
        line("Freundin", "Magst du Musik?", "HOBBY"),
        line("Freundin", "gute nacht mein herz", "FAREWELL"),
    )

    @Test fun seventyTwoMessagesInFivePersonas() {
        assertTrue("mindestens 50 Eingaben", lines.size >= 70)
        val results = listOf(run("ERSTER SATZ", lines), run("ZWEITER SATZ", fresh), run("DRITTER SATZ", third))
        assertTrue("$results", results[0] >= 72 && results[1] >= 39 && results[2] >= 26)
    }

    private fun run(title: String, lines: List<Line>): Int {
        val base = world()
        val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id
        val school = school()
        assertTrue(school.mentorRelationships.any { it.studentId == mira && it.mentorId == school.playerId })
        val people = mapOf("Freundin" to mira, "Offizier" to officer, "Schülerin" to mira, "Kommandeurin" to ChatDesk.leaders(base).first().id, "Vorgesetzter" to ChatDesk.supervisors(base).first().id)
        var good = 0; val wrong = mutableListOf<String>()
        for (line in lines) {
            val id = Chats.direct(people.getValue(line.who)); var w = if (line.who == "Schülerin") school else base
            fun say(text: String) { w = (SocietyOrder.Say(EntityId("cmd.say-${w.nextId}"), w.playerId, id, text).let { Simulation.dispatch(w, it) } as OrderResult.Applied).world
                if (w.chats.first { it.id == id }.messages.last().author == w.playerId) repeat(30) { if (w.chats.first { it.id == id }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world } }
            line.before.forEach(::say)
            val chat = w.chats.find { it.id == id } ?: Chat(id, ChatKind.DIRECT, "", setOf(people.getValue(line.who)))
            val readings = AscendancyIntentEngine.read(w, chat, line.text)
            val meant = readings.map { r -> r.service?.let { "SERVICE:$it" } ?: if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name }
            say(line.text)
            val last = w.chats.first { it.id == id }.messages.last()
            val order = last.proposal?.takeIf { it.state == ProposalState.OPEN && it.kind !in setOf(ProposalKind.MEETING, ProposalKind.SERVICE) }
            val fine = meant.any { it in line.right } && (line.answer == null || last.author != w.playerId && line.answer.containsMatchIn(last.text)) && !(line.harmless && order != null)
            if (fine) good++ else wrong += line.text
            println("MESSWERT | VERSTEHEN | ${if (fine) "gut " else "FALSCH"} | ${line.who} | ${line.text} | $meant | ${if (last.author == w.playerId) "—" else last.text}${if (order != null) " [BEFEHL ZUR BESTÄTIGUNG]" else ""}")
        }
        println("MESSWERT | VERSTEHEN | ERGEBNIS $title $good von ${lines.size}, nicht verstanden: $wrong")
        return good
    }

}
